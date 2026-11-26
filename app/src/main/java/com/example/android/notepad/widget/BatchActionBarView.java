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

package com.example.android.notepad.widget;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.android.notepad.R;
import com.example.android.notepad.util.UiInsetsHelper;

/**
 * 列表底部悬浮多选批量操作胶囊栏视图。
 * <p>
 * 在长按进入批量多选模式时展示于列表底部，提供“全选/全不选”、“归档/恢复”、
 * “批量改配色”、“移至删除/彻底删除”与“退出批量模式”五个高频操作按钮，
 * 所有可点击按钮均保证现代 48dp 最小触控高度与简洁视觉布局。
 */
public class BatchActionBarView extends LinearLayout {

    /**
     * 批量操作栏交互事件回调接口，由宿主 {@link com.example.android.notepad.NotesList} 实现。
     */
    public interface OnBatchActionListener {
        /** 点击“全选 / 全不选”按钮时触发。 */
        void onSelectAllClicked();

        /** 点击“归档 / 取消归档 / 恢复笔记”按钮时触发。 */
        void onArchiveClicked();

        /** 点击“配色”按钮时触发。 */
        void onColorClicked();

        /** 点击“删除 / 彻底删除”按钮时触发。 */
        void onDeleteClicked();

        /** 点击右上角关闭按钮退出批量模式时触发。 */
        void onCloseClicked();
    }

    private TextView mCountText;
    private TextView mBtnSelectAll;
    private TextView mBtnArchive;
    private TextView mBtnColor;
    private TextView mBtnDelete;
    private TextView mBtnClose;

    private OnBatchActionListener mListener;
    private boolean mAllSelected = false;

    /**
     * 通过代码动态创建批量操作胶囊栏。
     *
     * @param context 上下文对象
     */
    public BatchActionBarView(Context context) {
        super(context);
        init(context);
    }

    /**
     * 从 XML 布局文件充气创建批量操作胶囊栏。
     *
     * @param context 上下文对象
     * @param attrs   XML 属性集
     */
    public BatchActionBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    /**
     * 从 XML 布局文件并应用默认样式属性创建批量操作胶囊栏。
     *
     * @param context      上下文对象
     * @param attrs        XML 属性集
     * @param defStyleAttr 默认样式属性资源 ID
     */
    public BatchActionBarView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    /**
     * 初始化深色半透明胶囊背景、已选计数文本以及各批量操作按钮。
     *
     * @param context 上下文对象
     */
    private void init(Context context) {
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        int padH = UiInsetsHelper.dpToPx(context, 14f);
        int padV = UiInsetsHelper.dpToPx(context, 4f);
        setPadding(padH, padV, padH, padV);

        // 深墨色悬浮工具条背景与极细高光描边
        GradientDrawable capsuleBg = new GradientDrawable();
        capsuleBg.setShape(GradientDrawable.RECTANGLE);
        capsuleBg.setCornerRadius(UiInsetsHelper.dpToPx(context, 12f));
        capsuleBg.setColor(0xF51F1F23);
        capsuleBg.setStroke(Math.max(1, UiInsetsHelper.dpToPx(context, 1f)), 0x22FFFFFF);
        setBackground(capsuleBg);

        // 已选数量展示文本
        mCountText = new TextView(context);
        mCountText.setTextColor(Color.WHITE);
        mCountText.setTextSize(13);
        mCountText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        mCountText.setText(context.getString(R.string.batch_selected_count_format, 0));
        LayoutParams countLp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f);
        mCountText.setLayoutParams(countLp);
        addView(mCountText);

        // 批量操作按钮组（去宝蓝，改用暖浅金与纸墨中性色）
        mBtnSelectAll = createActionButton(context, context.getString(R.string.batch_select_all), 0xFFFFF4D9);
        mBtnSelectAll.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mListener != null) {
                    mListener.onSelectAllClicked();
                }
            }
        });
        addView(mBtnSelectAll);

        mBtnArchive = createActionButton(context, context.getString(R.string.batch_action_archive), 0xFFE5E7EB);
        mBtnArchive.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mListener != null) {
                    mListener.onArchiveClicked();
                }
            }
        });
        addView(mBtnArchive);

        mBtnColor = createActionButton(context, context.getString(R.string.batch_action_color), 0xFFE5E7EB);
        mBtnColor.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mListener != null) {
                    mListener.onColorClicked();
                }
            }
        });
        addView(mBtnColor);

        mBtnDelete = createActionButton(context, context.getString(R.string.batch_action_trash_short), 0xFFFCA5A5);
        mBtnDelete.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mListener != null) {
                    mListener.onDeleteClicked();
                }
            }
        });
        addView(mBtnDelete);

        // 关闭按钮
        mBtnClose = createActionButton(context, context.getString(R.string.batch_action_close), 0xFF9CA3AF);
        mBtnClose.setTextSize(15);
        mBtnClose.setMinWidth(UiInsetsHelper.dpToPx(context, 44f));
        mBtnClose.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        mBtnClose.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mListener != null) {
                    mListener.onCloseClicked();
                }
            }
        });
        addView(mBtnClose);
    }

    /**
     * 创建符合 48dp 无障碍触控热区的胶囊操作按钮。
     *
     * @param context   上下文对象
     * @param label     按钮显示文案
     * @param textColor 文字颜色（ARGB）
     * @return 构建完成的按钮视图
     */
    private TextView createActionButton(Context context, String label, int textColor) {
        TextView btn = new TextView(context);
        btn.setText(label);
        btn.setTextColor(textColor);
        btn.setTextSize(12);
        btn.setGravity(Gravity.CENTER);
        btn.setMinHeight(UiInsetsHelper.dpToPx(context, 48f));
        btn.setMinWidth(UiInsetsHelper.dpToPx(context, 40f));
        int padH = UiInsetsHelper.dpToPx(context, 8f);
        int padV = UiInsetsHelper.dpToPx(context, 6f);
        btn.setPadding(padH, padV, padH, padV);
        btn.setClickable(true);
        btn.setFocusable(false);
        return btn;
    }

    /**
     * 注册批量操作栏回调监听器。
     *
     * @param listener 回调监听实例，传 {@code null} 可解绑
     */
    public void setOnBatchActionListener(OnBatchActionListener listener) {
        mListener = listener;
    }

    /**
     * 刷新已选条数显示以及“全选 / 全不选”按钮文案。
     *
     * @param selectedCount 当前已勾选项数量
     * @param totalCount    当前列表总项数
     */
    public void updateSelectionState(int selectedCount, int totalCount) {
        mCountText.setText(getContext().getString(R.string.batch_selected_count_format, selectedCount));
        mAllSelected = (totalCount > 0 && selectedCount >= totalCount);
        mBtnSelectAll.setText(mAllSelected
                ? R.string.batch_deselect_all
                : R.string.batch_select_all);
    }

    /**
     * 根据当前所在工作区调整按钮文案与可见性。
     *
     * @param workspaceMode 工作区模式：{@code 0} 为全部笔记，{@code 1} 为已归档，{@code 2} 为最近删除
     */
    public void setWorkspaceMode(int workspaceMode) {
        if (workspaceMode == 1) {
            mBtnArchive.setText(R.string.menu_unarchive);
            mBtnDelete.setText(R.string.batch_action_trash_short);
            mBtnColor.setVisibility(VISIBLE);
        } else if (workspaceMode == 2) {
            mBtnArchive.setText(R.string.batch_action_restore_long);
            mBtnDelete.setText(R.string.batch_action_delete_permanent);
            mBtnColor.setVisibility(GONE);
        } else {
            mBtnArchive.setText(R.string.batch_action_archive);
            mBtnDelete.setText(R.string.batch_action_trash_short);
            mBtnColor.setVisibility(VISIBLE);
        }
    }
}
