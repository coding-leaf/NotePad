/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.example.android.notepad.util;

import android.os.Handler;
import android.os.Looper;
import android.text.Spannable;
import android.text.Spanned;
import android.view.inputmethod.BaseInputConnection;

import java.util.ArrayDeque;

/**
 * 编辑器步进式撤销（Undo）/ 重做（Redo）历史栈管理器。
 * <p>
 * 采用不可变快照 {@link EditorSnapshot} 记录标题、正文、富文本 {@code style_spans} JSON、
 * 光标选区及焦点归属，维护最大深度为 {@value #MAX_HISTORY_DEPTH} 的双栈，支持：
 * <ul>
 *   <li>连续打字 600ms 防抖合并，避免每输入单个字符就占用一步历史；</li>
 *   <li>结构化操作（格式切换、待办、列表、分割线、换行）立即成对提交，确保单步精准回滚；</li>
 *   <li>中文/英文输入法 {@link Spanned#SPAN_COMPOSING} 组合输入态屏蔽入栈；</li>
 *   <li>快照回放期提供静音标志 {@link #isReplaying()} 防止 {@code TextWatcher} 循环压栈。</li>
 * </ul>
 */
public final class EditorUndoManager {

    /** 撤销栈与重做栈的最大历史深度。 */
    public static final int MAX_HISTORY_DEPTH = 50;

    /** 连续打字防抖合并窗口时长（毫秒）。 */
    public static final long TYPING_DEBOUNCE_MS = 600L;

    /**
     * 不可变编辑器快照值对象，保存一次可撤销/重做的完整文本与富文本状态。
     */
    public static final class EditorSnapshot {
        /** 笔记标题文本。 */
        public final String title;
        /** 笔记正文纯文本（含列表与待办前缀）。 */
        public final String body;
        /** 序列化后的富文本 {@code style_spans} JSON 字符串。 */
        public final String styleSpansJson;
        /** 当前选区起点。 */
        public final int selStart;
        /** 当前选区终点。 */
        public final int selEnd;
        /** 焦点是否位于标题输入框。 */
        public final boolean focusOnTitle;

        /**
         * 构造不可变编辑器快照。
         *
         * @param title          标题文本
         * @param body           正文文本
         * @param styleSpansJson 富文本 Span JSON 字符串
         * @param selStart       选区起点
         * @param selEnd         选区终点
         * @param focusOnTitle   焦点是否在标题框
         */
        public EditorSnapshot(String title, String body, String styleSpansJson,
                              int selStart, int selEnd, boolean focusOnTitle) {
            this.title = (title != null) ? title : "";
            this.body = (body != null) ? body : "";
            this.styleSpansJson = (styleSpansJson != null) ? styleSpansJson : "";
            this.selStart = Math.max(0, selStart);
            this.selEnd = Math.max(0, selEnd);
            this.focusOnTitle = focusOnTitle;
        }

        /**
         * 比较两个快照的文本与富文本内容是否完全等价（忽略光标位置差异）。
         *
         * @param other 待比较的另一快照
         * @return 标题、正文与样式 JSON 全部一致时返回 {@code true}
         */
        public boolean contentEquals(EditorSnapshot other) {
            if (other == null) {
                return false;
            }
            return title.equals(other.title)
                    && body.equals(other.body)
                    && styleSpansJson.equals(other.styleSpansJson);
        }
    }

    /**
     * 懒加载快照提供接口，使连续打字防抖窗口内无需逐字序列化全部富文本 Span，
     * 仅在防抖到期或显式刷盘时才按需采样快照。
     */
    public interface SnapshotProvider {
        /**
         * 捕获当前编辑器的最新快照。
         *
         * @return 当前编辑器不可变快照，允许在控件不可用时返回 {@code null}
         */
        EditorSnapshot capture();
    }

    /**
     * 撤销/重做可用状态变更监听接口，供顶栏刷新按钮可点态与透明度。
     */
    public interface HistoryStateListener {
        /**
         * 当撤销或重做可用状态发生变化时触发。
         *
         * @param canUndo 当前是否可执行上一步（撤销）
         * @param canRedo 当前是否可执行下一步（重做）
         */
        void onHistoryStateChanged(boolean canUndo, boolean canRedo);
    }

    private final ArrayDeque<EditorSnapshot> mUndoStack = new ArrayDeque<EditorSnapshot>();
    private final ArrayDeque<EditorSnapshot> mRedoStack = new ArrayDeque<EditorSnapshot>();
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private EditorSnapshot mCurrentSnapshot;
    private EditorSnapshot mPendingSnapshot;
    private SnapshotProvider mPendingSnapshotProvider;
    private boolean mIsReplaying = false;
    private HistoryStateListener mListener;

    private final Runnable mDebounceCommitRunnable = new Runnable() {
        @Override
        public void run() {
            flushPendingTypingCommit();
        }
    };

    /**
     * 注册历史栈状态监听器，并在注册后立即同步一次当前状态。
     *
     * @param listener 状态变化回调，允许传 {@code null} 解除监听
     */
    public void setHistoryStateListener(HistoryStateListener listener) {
        mListener = listener;
        notifyStateChanged();
    }

    /**
     * 检测给定字符序列是否正处于输入法组合态（{@link Spanned#SPAN_COMPOSING}）。
     *
     * @param text 待检测文本
     * @return 若存在组合态 Span 返回 {@code true}，此时不应将中间态压入历史栈
     */
    public static boolean hasComposingSpan(CharSequence text) {
        if (!(text instanceof Spanned)) {
            return false;
        }
        if (text instanceof Spannable) {
            if (BaseInputConnection.getComposingSpanStart((Spannable) text) >= 0) {
                return true;
            }
        }
        Spanned spanned = (Spanned) text;
        Object[] spans = spanned.getSpans(0, spanned.length(), Object.class);
        if (spans != null) {
            for (int i = 0; i < spans.length; i++) {
                if ((spanned.getSpanFlags(spans[i]) & Spanned.SPAN_COMPOSING) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 判断当前是否正处于撤销/重做快照回放期（调用方 {@code TextWatcher} 应据此静音）。
     *
     * @return 正在回放快照时返回 {@code true}
     */
    public boolean isReplaying() {
        return mIsReplaying;
    }

    /**
     * 设置快照回放静音状态标志。
     *
     * @param replaying {@code true} 表示进入回放静音期，{@code false} 表示退出
     */
    public void setReplaying(boolean replaying) {
        mIsReplaying = replaying;
    }

    /**
     * 重置全部历史栈并设置初始基线快照（通常在打开笔记加载完毕后调用）。
     *
     * @param initialSnapshot 初始基线快照
     */
    public void reset(EditorSnapshot initialSnapshot) {
        cancelPendingDebounce();
        mUndoStack.clear();
        mRedoStack.clear();
        mCurrentSnapshot = initialSnapshot;
        mPendingSnapshot = null;
        mPendingSnapshotProvider = null;
        notifyStateChanged();
    }

    /**
     * 调度一次懒快照防抖提交（{@value #TYPING_DEBOUNCE_MS} 毫秒内连续打字仅记录回调，
     * 直到防抖到期或显式刷盘时才调用 {@link SnapshotProvider#capture()} 序列化富文本）。
     *
     * @param provider 按需生成最新编辑器快照的提供器
     */
    public void scheduleTypingCommit(SnapshotProvider provider) {
        if (mIsReplaying || provider == null) {
            return;
        }
        if (mCurrentSnapshot == null) {
            mCurrentSnapshot = provider.capture();
            notifyStateChanged();
            return;
        }
        mHandler.removeCallbacks(mDebounceCommitRunnable);
        // 新输入使重做分支失效，延迟到防抖到期时再真正捕获快照与序列化 Span
        mRedoStack.clear();
        mPendingSnapshot = null;
        mPendingSnapshotProvider = provider;
        mHandler.postDelayed(mDebounceCommitRunnable, TYPING_DEBOUNCE_MS);
        notifyStateChanged();
    }

    /**
     * 调度一次普通文本输入的防抖提交（{@value #TYPING_DEBOUNCE_MS} 毫秒内连续打字合并为单步历史）。
     *
     * @param snapshot 最新编辑器快照
     */
    public void scheduleTypingCommit(EditorSnapshot snapshot) {
        if (mIsReplaying || snapshot == null) {
            return;
        }
        if (mCurrentSnapshot == null) {
            mCurrentSnapshot = snapshot;
            notifyStateChanged();
            return;
        }
        mHandler.removeCallbacks(mDebounceCommitRunnable);
        mPendingSnapshotProvider = null;
        if (mCurrentSnapshot.contentEquals(snapshot)) {
            mPendingSnapshot = null;
            mCurrentSnapshot = snapshot;
            notifyStateChanged();
            return;
        }
        // 新输入使重做分支失效，并暂存待防抖落盘快照
        mRedoStack.clear();
        mPendingSnapshot = snapshot;
        mHandler.postDelayed(mDebounceCommitRunnable, TYPING_DEBOUNCE_MS);
        notifyStateChanged();
    }

    /**
     * 立即提交一个历史快照（用于格式切换、列表、待办、分割线、换行等结构化操作前后）。
     *
     * @param snapshot 待立即入栈的快照
     */
    public void commitImmediate(EditorSnapshot snapshot) {
        if (mIsReplaying || snapshot == null) {
            return;
        }
        cancelPendingDebounce();
        mPendingSnapshot = null;
        mPendingSnapshotProvider = null;
        commitSnapshotInternal(snapshot);
    }

    /**
     * 将尚未落盘的防抖输入快照（含懒快照提供器）立即采样并提交进撤销栈。
     */
    public void flushPendingTypingCommit() {
        mHandler.removeCallbacks(mDebounceCommitRunnable);
        if (mPendingSnapshotProvider != null) {
            SnapshotProvider provider = mPendingSnapshotProvider;
            mPendingSnapshotProvider = null;
            mPendingSnapshot = null;
            EditorSnapshot captured = provider.capture();
            if (captured != null) {
                commitSnapshotInternal(captured);
            } else {
                notifyStateChanged();
            }
            return;
        }
        if (mPendingSnapshot != null) {
            EditorSnapshot pending = mPendingSnapshot;
            mPendingSnapshot = null;
            commitSnapshotInternal(pending);
        }
    }

    /**
     * 将尚未落盘的防抖输入快照立即提交进撤销栈（委托至 {@link #flushPendingTypingCommit()}）。
     */
    public void flushPending() {
        flushPendingTypingCommit();
    }

    /**
     * 当前是否允许执行上一步（撤销）操作。
     *
     * @return 撤销栈非空或存在尚未落盘的新改动时返回 {@code true}
     */
    public boolean canUndo() {
        return !mUndoStack.isEmpty() || hasPendingChange();
    }

    /**
     * 当前是否允许执行下一步（重做）操作。
     *
     * @return 重做栈非空时返回 {@code true}
     */
    public boolean canRedo() {
        return !mRedoStack.isEmpty();
    }

    /**
     * 执行一步撤销，将当前状态压入重做栈并返回上一个历史快照。
     *
     * @return 需要回放的历史快照；若无可撤销历史或正在回放则返回 {@code null}
     */
    public EditorSnapshot undo() {
        if (mIsReplaying) {
            return null;
        }
        flushPending();
        if (mUndoStack.isEmpty()) {
            notifyStateChanged();
            return null;
        }
        EditorSnapshot previous = mUndoStack.removeLast();
        if (mCurrentSnapshot != null) {
            pushBounded(mRedoStack, mCurrentSnapshot);
        }
        mCurrentSnapshot = previous;
        notifyStateChanged();
        return previous;
    }

    /**
     * 执行一步重做，将当前状态压回撤销栈并返回下一个历史快照。
     *
     * @return 需要回放的重做快照；若无可重做历史或正在回放则返回 {@code null}
     */
    public EditorSnapshot redo() {
        if (mIsReplaying) {
            return null;
        }
        flushPendingTypingCommit();
        if (mRedoStack.isEmpty()) {
            notifyStateChanged();
            return null;
        }
        EditorSnapshot next = mRedoStack.removeLast();
        if (mCurrentSnapshot != null) {
            pushBounded(mUndoStack, mCurrentSnapshot);
        }
        mCurrentSnapshot = next;
        notifyStateChanged();
        return next;
    }

    /**
     * 页面销毁时清理未执行的防抖任务与监听引用，防止内存泄漏。
     */
    public void release() {
        cancelPendingDebounce();
        mPendingSnapshot = null;
        mPendingSnapshotProvider = null;
        mListener = null;
    }

    private boolean hasPendingChange() {
        if (mPendingSnapshotProvider != null && mCurrentSnapshot != null) {
            return true;
        }
        return mPendingSnapshot != null
                && mCurrentSnapshot != null
                && !mCurrentSnapshot.contentEquals(mPendingSnapshot);
    }

    private void commitSnapshotInternal(EditorSnapshot snapshot) {
        if (mCurrentSnapshot == null) {
            mCurrentSnapshot = snapshot;
            notifyStateChanged();
            return;
        }
        if (mCurrentSnapshot.contentEquals(snapshot)) {
            mCurrentSnapshot = snapshot;
            notifyStateChanged();
            return;
        }
        pushBounded(mUndoStack, mCurrentSnapshot);
        mRedoStack.clear();
        mCurrentSnapshot = snapshot;
        notifyStateChanged();
    }

    private void pushBounded(ArrayDeque<EditorSnapshot> stack, EditorSnapshot snapshot) {
        while (stack.size() >= MAX_HISTORY_DEPTH) {
            stack.removeFirst();
        }
        stack.addLast(snapshot);
    }

    private void cancelPendingDebounce() {
        mHandler.removeCallbacks(mDebounceCommitRunnable);
    }

    private void notifyStateChanged() {
        if (mListener != null) {
            mListener.onHistoryStateChanged(canUndo(), canRedo());
        }
    }
}
