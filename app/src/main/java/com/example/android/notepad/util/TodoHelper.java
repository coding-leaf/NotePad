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

import android.text.Editable;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.widget.EditText;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 待办清单（Checklist）、无序项目符号列表（Bullet）与有序编号列表（Numbered）辅助工具类。
 * <p>
 * 负责行前缀切换（互斥替换而非叠加）、回车智能续行与退格退出列表、正文点击复选框快捷切换，
 * 以及为已完成待办行（{@code ☑}）隔离式绑定删除线与灰化前景色。
 * <p>
 * 重要架构约束：已完成待办样式必须使用专属标记子类 {@link TodoStrikethroughSpan} 与
 * {@link TodoForegroundColorSpan}，绝不按平台基类清理 Span，以免误删用户在编辑器中添加的富文本样式。
 * <p>
 * 主要协作模块：{@link com.example.android.notepad.NoteEditor}、
 * {@link NoteCardRenderer}、{@link com.example.android.notepad.data.NoteStatsHelper}。
 */
public final class TodoHelper {

    /** 未完成待办行前缀（{@code "☐ "}）。 */
    public static final String TODO_UNCHECKED_PREFIX = "\u2610 "; // ☐ 

    /** 已完成待办行前缀（{@code "☑ "}）。 */
    public static final String TODO_CHECKED_PREFIX = "\u2611 ";   // ☑ 

    /** 无序项目符号列表行前缀（{@code "• "}）。 */
    public static final String BULLET_PREFIX = "\u2022 ";         // • 

    /** 有序列表默认起始前缀。 */
    private static final String DEFAULT_NUMBER_PREFIX = "1. ";

    /** 匹配行首有序编号前缀（如 {@code "1. "}、{@code "12. "}）的正则表达式。 */
    private static final Pattern NUMBERED_PREFIX_PATTERN = Pattern.compile("^(\\d+)\\. ");

    /**
     * 已完成待办专用的删除线 Span 标记子类，与用户手动设置的富文本删除线隔离。
     */
    public static class TodoStrikethroughSpan extends StrikethroughSpan {}

    /**
     * 已完成待办专用的文字前景色 Span 标记子类，与用户手动设置的富文本颜色隔离。
     */
    public static class TodoForegroundColorSpan extends ForegroundColorSpan {
        /**
         * 构造待办已完成前景色 Span。
         *
         * @param color ARGB 前景色值
         */
        public TodoForegroundColorSpan(int color) {
            super(color);
        }
    }

    /** 纯静态工具类禁止实例化。 */
    private TodoHelper() {}

    /**
     * 统计便签正文中的已完成待办数（{@code ☑}）与待办总数（{@code ☐ + ☑}）。
     *
     * @param noteText 便签正文文本，允许为 {@code null} 或空串
     * @return 长度为 2 的整型数组：{@code [0]} 为已完成数，{@code [1]} 为待办总条数
     */
    public static int[] countTodos(String noteText) {
        int checked = 0;
        int total = 0;
        if (noteText == null || noteText.length() == 0) {
            return new int[] { 0, 0 };
        }
        String[] lines = noteText.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("\u2610")) { // ☐
                total++;
            } else if (line.startsWith("\u2611")) { // ☑
                checked++;
                total++;
            }
        }
        return new int[] { checked, total };
    }

    /**
     * 切换当前光标所在行的待办复选框状态（{@code "☐ " <-> "☑ "}）；
     * 若当前行尚无待办前缀，则在行首插入 {@code "☐ "}（若存在项目符号/编号前缀则先互斥替换）。
     *
     * @param editText 目标正文编辑器控件，为 {@code null} 时安全忽略
     */
    public static void toggleCurrentLineTodo(EditText editText) {
        if (editText == null || editText.getText() == null) {
            return;
        }
        Editable editable = editText.getText();
        int selStart = Math.max(0, editText.getSelectionStart());
        String text = editable.toString();
        int lineStart = text.lastIndexOf('\n', Math.max(0, selStart - 1)) + 1;
        int lineEnd = text.indexOf('\n', selStart);
        if (lineEnd < 0) {
            lineEnd = text.length();
        }
        String line = text.substring(lineStart, lineEnd);

        if (line.startsWith(TODO_UNCHECKED_PREFIX)) {
            editable.replace(lineStart, lineStart + TODO_UNCHECKED_PREFIX.length(),
                    TODO_CHECKED_PREFIX);
        } else if (line.startsWith(TODO_CHECKED_PREFIX)) {
            editable.replace(lineStart, lineStart + TODO_CHECKED_PREFIX.length(),
                    TODO_UNCHECKED_PREFIX);
        } else if (line.startsWith("\u2610")) {
            editable.replace(lineStart, lineStart + 1, "\u2611");
        } else if (line.startsWith("\u2611")) {
            editable.replace(lineStart, lineStart + 1, "\u2610");
        } else {
            int existingPrefixLen = getListPrefixLength(line);
            if (existingPrefixLen > 0) {
                editable.replace(lineStart, lineStart + existingPrefixLen, TODO_UNCHECKED_PREFIX);
                int delta = TODO_UNCHECKED_PREFIX.length() - existingPrefixLen;
                int newCursor = Math.max(lineStart, Math.min(editable.length(), selStart + delta));
                editText.setSelection(newCursor);
            } else {
                editable.insert(lineStart, TODO_UNCHECKED_PREFIX);
                int newCursor = Math.min(editable.length(),
                        selStart + TODO_UNCHECKED_PREFIX.length());
                editText.setSelection(newCursor);
            }
        }
        applyTodoCompletedSpans(editable, lineStart, lineStart);
    }

    /**
     * 切换当前光标所在行的无序项目符号列表前缀（{@code "• "}）；
     * 若当前行已有待办或编号前缀，则互斥替换而非叠加前缀。
     *
     * @param editText 目标正文编辑器控件，为 {@code null} 时安全忽略
     */
    public static void toggleCurrentLineBullet(EditText editText) {
        if (editText == null || editText.getText() == null) {
            return;
        }
        Editable editable = editText.getText();
        int selStart = Math.max(0, editText.getSelectionStart());
        String text = editable.toString();
        int lineStart = text.lastIndexOf('\n', Math.max(0, selStart - 1)) + 1;
        int lineEnd = text.indexOf('\n', selStart);
        if (lineEnd < 0) {
            lineEnd = text.length();
        }
        String line = text.substring(lineStart, lineEnd);

        if (line.startsWith(BULLET_PREFIX)) {
            editable.delete(lineStart, lineStart + BULLET_PREFIX.length());
            int newCursor = Math.max(lineStart, Math.min(editable.length(),
                    selStart - BULLET_PREFIX.length()));
            editText.setSelection(newCursor);
        } else {
            int existingPrefixLen = getAnyBlockPrefixLength(line);
            if (existingPrefixLen > 0) {
                editable.replace(lineStart, lineStart + existingPrefixLen, BULLET_PREFIX);
                int delta = BULLET_PREFIX.length() - existingPrefixLen;
                int newCursor = Math.max(lineStart, Math.min(editable.length(), selStart + delta));
                editText.setSelection(newCursor);
            } else {
                editable.insert(lineStart, BULLET_PREFIX);
                int newCursor = Math.min(editable.length(), selStart + BULLET_PREFIX.length());
                editText.setSelection(newCursor);
            }
        }
        applyTodoCompletedSpans(editable, lineStart, lineStart);
    }

    /**
     * 切换当前光标所在行的有序编号列表前缀（{@code "1. "}）；
     * 若当前行已有待办或项目符号前缀，则互斥替换而非叠加前缀。
     *
     * @param editText 目标正文编辑器控件，为 {@code null} 时安全忽略
     */
    public static void toggleCurrentLineNumbered(EditText editText) {
        if (editText == null || editText.getText() == null) {
            return;
        }
        Editable editable = editText.getText();
        int selStart = Math.max(0, editText.getSelectionStart());
        String text = editable.toString();
        int lineStart = text.lastIndexOf('\n', Math.max(0, selStart - 1)) + 1;
        int lineEnd = text.indexOf('\n', selStart);
        if (lineEnd < 0) {
            lineEnd = text.length();
        }
        String line = text.substring(lineStart, lineEnd);

        Matcher m = NUMBERED_PREFIX_PATTERN.matcher(line);
        if (m.find()) {
            int prefixLen = m.end();
            editable.delete(lineStart, lineStart + prefixLen);
            int newCursor = Math.max(lineStart, Math.min(editable.length(), selStart - prefixLen));
            editText.setSelection(newCursor);
        } else {
            int existingPrefixLen = getAnyBlockPrefixLength(line);
            if (existingPrefixLen > 0) {
                editable.replace(lineStart, lineStart + existingPrefixLen, DEFAULT_NUMBER_PREFIX);
                int delta = DEFAULT_NUMBER_PREFIX.length() - existingPrefixLen;
                int newCursor = Math.max(lineStart, Math.min(editable.length(), selStart + delta));
                editText.setSelection(newCursor);
            } else {
                editable.insert(lineStart, DEFAULT_NUMBER_PREFIX);
                int newCursor = Math.min(editable.length(),
                        selStart + DEFAULT_NUMBER_PREFIX.length());
                editText.setSelection(newCursor);
            }
        }
        applyTodoCompletedSpans(editable, lineStart, lineStart);
    }

    /**
     * 获取行首无序符号（{@code •}）或有序编号（{@code N. }）前缀长度，用于切换列表互斥替换。
     *
     * @param line 单行文本
     * @return 前缀字符长度；无列表前缀时返回 {@code 0}
     */
    private static int getListPrefixLength(String line) {
        if (line.startsWith(BULLET_PREFIX)) {
            return BULLET_PREFIX.length();
        }
        if (line.startsWith("\u2022")) {
            return 1;
        }
        Matcher m = NUMBERED_PREFIX_PATTERN.matcher(line);
        if (m.find()) {
            return m.end();
        }
        return 0;
    }

    /**
     * 获取行首任意块级前缀（待办复选框、无序符号或有序编号）的字符长度。
     *
     * @param line 单行文本
     * @return 块级前缀字符长度；无前缀时返回 {@code 0}
     */
    private static int getAnyBlockPrefixLength(String line) {
        if (line.startsWith(TODO_UNCHECKED_PREFIX)) {
            return TODO_UNCHECKED_PREFIX.length();
        }
        if (line.startsWith(TODO_CHECKED_PREFIX)) {
            return TODO_CHECKED_PREFIX.length();
        }
        if (line.startsWith("\u2610") || line.startsWith("\u2611")) {
            return 1;
        }
        return getListPrefixLength(line);
    }

    /**
     * 判断指定光标位置所在行是否以待办复选框前缀（{@code "☐ "} 或 {@code "☑ "}）开头。
     *
     * @param text      完整正文字符序列
     * @param cursorPos 光标字符索引位置
     * @return 若为待办行返回 {@code true}，否则返回 {@code false}
     */
    public static boolean isLineTodo(CharSequence text, int cursorPos) {
        String line = extractCurrentLine(text, cursorPos);
        return line.startsWith(TODO_UNCHECKED_PREFIX) || line.startsWith(TODO_CHECKED_PREFIX);
    }

    /**
     * 判断选区 {@code [selStart, selEnd]} 覆盖的所有非空行是否均为待办行（折叠光标时检测当前行）。
     *
     * @param text     完整正文字符序列
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     * @return 选区覆盖的全部非空行均为待办行时返回 {@code true}
     */
    public static boolean isLineTodo(CharSequence text, int selStart, int selEnd) {
        return isSelectionMatchingListType(text, selStart, selEnd, 0);
    }

    /**
     * 判断指定光标位置所在行是否以无序项目符号前缀（{@code "• "}）开头。
     *
     * @param text      完整正文字符序列
     * @param cursorPos 光标字符索引位置
     * @return 若为无序列表行返回 {@code true}，否则返回 {@code false}
     */
    public static boolean isLineBullet(CharSequence text, int cursorPos) {
        String line = extractCurrentLine(text, cursorPos);
        return line.startsWith(BULLET_PREFIX);
    }

    /**
     * 判断选区 {@code [selStart, selEnd]} 覆盖的所有非空行是否均为无序项目符号行（折叠光标时检测当前行）。
     *
     * @param text     完整正文字符序列
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     * @return 选区覆盖的全部非空行均为无序列表行时返回 {@code true}
     */
    public static boolean isLineBullet(CharSequence text, int selStart, int selEnd) {
        return isSelectionMatchingListType(text, selStart, selEnd, 1);
    }

    /**
     * 判断指定光标位置所在行是否匹配有序编号前缀（{@code ^\d+\. }）。
     *
     * @param text      完整正文字符序列
     * @param cursorPos 光标字符索引位置
     * @return 若为有序列表行返回 {@code true}，否则返回 {@code false}
     */
    public static boolean isLineNumbered(CharSequence text, int cursorPos) {
        String line = extractCurrentLine(text, cursorPos);
        return NUMBERED_PREFIX_PATTERN.matcher(line).find();
    }

    /**
     * 判断选区 {@code [selStart, selEnd]} 覆盖的所有非空行是否均为有序编号行（折叠光标时检测当前行）。
     *
     * @param text     完整正文字符序列
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     * @return 选区覆盖的全部非空行均为有序列表行时返回 {@code true}
     */
    public static boolean isLineNumbered(CharSequence text, int selStart, int selEnd) {
        return isSelectionMatchingListType(text, selStart, selEnd, 2);
    }

    /**
     * 检测选区 {@code [selStart, selEnd]} 覆盖的所有非空行是否一致满足指定列表类型。
     *
     * @param text     完整正文字符序列
     * @param selStart 选区起点
     * @param selEnd   选区终点
     * @param listMode {@code 0}=待办，{@code 1}=无序符号，{@code 2}=有序编号
     * @return 所有非空行均匹配目标列表类型时返回 {@code true}
     */
    private static boolean isSelectionMatchingListType(CharSequence text, int selStart, int selEnd,
                                                       int listMode) {
        if (text == null || text.length() == 0) {
            return false;
        }
        int len = text.length();
        int start = Math.max(0, Math.min(Math.min(selStart, selEnd), len));
        int end = Math.max(0, Math.min(Math.max(selStart, selEnd), len));
        if (start == end) {
            if (listMode == 0) {
                return isLineTodo(text, start);
            } else if (listMode == 1) {
                return isLineBullet(text, start);
            } else {
                return isLineNumbered(text, start);
            }
        }
        int blockStart = start;
        while (blockStart > 0 && text.charAt(blockStart - 1) != '\n') {
            blockStart--;
        }
        int effectiveEnd = (end > start && end > 0 && text.charAt(end - 1) == '\n') ? (end - 1) : end;
        int blockEnd = effectiveEnd;
        while (blockEnd < len && text.charAt(blockEnd) != '\n') {
            blockEnd++;
        }

        boolean foundNonEmpty = false;
        int cursor = blockStart;
        while (cursor <= blockEnd) {
            int lineEnd = cursor;
            while (lineEnd < blockEnd && text.charAt(lineEnd) != '\n') {
                lineEnd++;
            }
            if (lineEnd > cursor) {
                foundNonEmpty = true;
                String line = text.subSequence(cursor, lineEnd).toString();
                boolean matched;
                if (listMode == 0) {
                    matched = line.startsWith(TODO_UNCHECKED_PREFIX) || line.startsWith(TODO_CHECKED_PREFIX);
                } else if (listMode == 1) {
                    matched = line.startsWith(BULLET_PREFIX);
                } else {
                    matched = NUMBERED_PREFIX_PATTERN.matcher(line).find();
                }
                if (!matched) {
                    return false;
                }
            }
            if (lineEnd >= blockEnd) {
                break;
            }
            cursor = lineEnd + 1;
        }
        return foundNonEmpty;
    }

    /**
     * 截取包含给定光标位置的那一整行文本（不含换行符），直接扫描字符避免全篇 {@code toString()} 分配。
     *
     * @param text      完整文本序列
     * @param cursorPos 光标位置（越界时会自动钳位）
     * @return 当前行文本；输入为空时返回空串 {@code ""}
     */
    private static String extractCurrentLine(CharSequence text, int cursorPos) {
        if (text == null || text.length() == 0) {
            return "";
        }
        int len = text.length();
        int clampedPos = Math.max(0, Math.min(cursorPos, len));
        int lineStart = clampedPos;
        while (lineStart > 0 && text.charAt(lineStart - 1) != '\n') {
            lineStart--;
        }
        int lineEnd = clampedPos;
        while (lineEnd < len && text.charAt(lineEnd) != '\n') {
            lineEnd++;
        }
        return text.subSequence(lineStart, lineEnd).toString();
    }

    /**
     * 检测用户点击正文后光标是否落在了某行开头的 {@code ☐} 或 {@code ☑} 复选框热区内（行首 0~2 字符偏移），
     * 若命中则直接切换该待办项的完成状态。
     *
     * @param editText 目标正文编辑器控件
     * @return 若成功触发并执行了状态切换返回 {@code true}，否则返回 {@code false}
     */
    public static boolean handleEditorBodyTapForTodo(EditText editText) {
        if (editText == null || editText.getText() == null) {
            return false;
        }
        int selStart = editText.getSelectionStart();
        int selEnd = editText.getSelectionEnd();
        // 存在范围选区时不触发复选框点击切换，避免干扰文本选择
        if (selStart < 0 || selStart != selEnd) {
            return false;
        }
        Editable editable = editText.getText();
        String text = editable.toString();
        int lineStart = text.lastIndexOf('\n', Math.max(0, selStart - 1)) + 1;
        int offsetInLine = selStart - lineStart;
        if (offsetInLine >= 0 && offsetInLine <= 2 && lineStart < text.length()) {
            char firstChar = text.charAt(lineStart);
            if (firstChar == '\u2610' || firstChar == '\u2611') {
                toggleCurrentLineTodo(editText);
                return true;
            }
        }
        return false;
    }

    /**
     * 在用户在编辑器按下回车换行后，为待办清单、无序列表与有序列表执行智能续行或空行自动退出。
     * <ul>
     *   <li>若上一行仅包含空前缀：清除该前缀与多余换行符，退出列表模式；</li>
     *   <li>若上一行包含有效内容：在换行后的新行行首自动插入下一个前缀（有序列表自动递增编号）。</li>
     * </ul>
     *
     * @param editText 目标编辑器控件（单元测试场景下允许为 {@code null}）
     * @param s 当前可编辑文本对象
     * @param newlinePos 新插入的换行符 {@code '\n'} 所在字符索引
     */
    public static void handleTodoAutoContinuationOnNewline(EditText editText, Editable s, int newlinePos) {
        if (s == null || newlinePos < 0 || newlinePos >= s.length()) {
            return;
        }
        String text = s.toString();
        int prevLineStart = text.lastIndexOf('\n', Math.max(0, newlinePos - 1)) + 1;
        if (newlinePos == 0) {
            prevLineStart = 0;
        }
        String prevLine = text.substring(prevLineStart, newlinePos);

        if (prevLine.equals(TODO_UNCHECKED_PREFIX) || prevLine.equals("\u2610")
                || prevLine.equals(TODO_CHECKED_PREFIX) || prevLine.equals("\u2611")) {
            // 空待办行回车：删除空前缀和本次换行，退出待办列表模式
            s.delete(prevLineStart, newlinePos + 1);
            if (editText != null) {
                editText.setSelection(Math.min(prevLineStart, s.length()));
            }
        } else if (prevLine.startsWith(TODO_UNCHECKED_PREFIX)
                || prevLine.startsWith(TODO_CHECKED_PREFIX)) {
            // 非空待办行回车：在新行自动续接未完成复选框 "☐ "
            int insertPos = newlinePos + 1;
            s.insert(insertPos, TODO_UNCHECKED_PREFIX);
            if (editText != null) {
                editText.setSelection(Math.min(insertPos + TODO_UNCHECKED_PREFIX.length(), s.length()));
            }
        } else if (prevLine.equals(BULLET_PREFIX) || prevLine.equals("\u2022")) {
            // 空无序列表行回车：清除前缀并退出列表模式
            s.delete(prevLineStart, newlinePos + 1);
            if (editText != null) {
                editText.setSelection(Math.min(prevLineStart, s.length()));
            }
        } else if (prevLine.startsWith(BULLET_PREFIX)) {
            // 非空无序列表行回车：在新行续接 "• "
            int insertPos = newlinePos + 1;
            s.insert(insertPos, BULLET_PREFIX);
            if (editText != null) {
                editText.setSelection(Math.min(insertPos + BULLET_PREFIX.length(), s.length()));
            }
        } else {
            Matcher m = NUMBERED_PREFIX_PATTERN.matcher(prevLine);
            if (m.find()) {
                String remainder = prevLine.substring(m.end());
                if (remainder.trim().length() == 0) {
                    // 空编号行回车：清除前缀并退出有序列表模式
                    s.delete(prevLineStart, newlinePos + 1);
                    if (editText != null) {
                        editText.setSelection(Math.min(prevLineStart, s.length()));
                    }
                } else {
                    int nextNum = 1;
                    try {
                        nextNum = Integer.parseInt(m.group(1)) + 1;
                    } catch (NumberFormatException ignored) {
                        nextNum = 2;
                    }
                    String nextPrefix = nextNum + ". ";
                    int insertPos = newlinePos + 1;
                    s.insert(insertPos, nextPrefix);
                    if (editText != null) {
                        editText.setSelection(Math.min(insertPos + nextPrefix.length(), s.length()));
                    }
                }
            }
        }
    }

    /**
     * 刷新所有已完成待办行（以 {@code ☑} 开头）的视觉删除线与灰化前景色（全篇扫描重载，用于初始加载/回滚/粘贴）。
     * <p>
     * 仅清理专属的 {@link TodoStrikethroughSpan} 与 {@link TodoForegroundColorSpan}，
     * 确保不会破坏用户对正文施加的富文本颜色或删除线样式。
     *
     * @param editable 待刷新的可编辑文本对象，为 {@code null} 时安全返回
     */
    public static void applyTodoCompletedSpans(Editable editable) {
        if (editable == null) {
            return;
        }
        applyTodoCompletedSpans(editable, 0, editable.length());
    }

    /**
     * 局部刷新指定编辑区间 {@code [rangeStart, rangeEnd]} 所覆盖整行范围内的已完成待办样式 Span，
     * 避免连续打字时逐字执行全篇 {@code toString()} 与全量删建 Span。
     *
     * @param editable   待刷新的可编辑文本对象，为 {@code null} 时安全返回
     * @param rangeStart 受影响区间的起始字符下标
     * @param rangeEnd   受影响区间的结束字符下标
     */
    public static void applyTodoCompletedSpans(Editable editable, int rangeStart, int rangeEnd) {
        if (editable == null) {
            return;
        }
        int len = editable.length();
        if (len == 0) {
            removeTodoSpansInRange(editable, 0, 0);
            return;
        }
        int safeStart = Math.max(0, Math.min(Math.min(rangeStart, rangeEnd), len));
        int safeEnd = Math.max(0, Math.min(Math.max(rangeStart, rangeEnd), len));

        // 向外扩展至完整行边界 [lineStart, lineEnd]
        int lineStart = safeStart;
        while (lineStart > 0 && editable.charAt(lineStart - 1) != '\n') {
            lineStart--;
        }
        int lineEnd = safeEnd;
        while (lineEnd < len && editable.charAt(lineEnd) != '\n') {
            lineEnd++;
        }

        removeTodoSpansInRange(editable, lineStart, lineEnd);

        int cursor = lineStart;
        while (cursor < lineEnd) {
            int nextNl = cursor;
            while (nextNl < lineEnd && editable.charAt(nextNl) != '\n') {
                nextNl++;
            }
            if (nextNl > cursor && editable.charAt(cursor) == '\u2611') {
                editable.setSpan(new TodoStrikethroughSpan(),
                        cursor, nextNl, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                editable.setSpan(new TodoForegroundColorSpan(0xFF94A3B8),
                        cursor, nextNl, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            cursor = nextNl + 1;
        }
    }

    /**
     * 仅移除与 {@code [rangeStart, rangeEnd]} 区间相交的专属待办 Span。
     *
     * @param editable   可编辑文本对象
     * @param rangeStart 区间起点
     * @param rangeEnd   区间终点
     */
    private static void removeTodoSpansInRange(Editable editable, int rangeStart, int rangeEnd) {
        TodoStrikethroughSpan[] oldStrikes = editable.getSpans(rangeStart, rangeEnd,
                TodoStrikethroughSpan.class);
        if (oldStrikes != null) {
            for (int i = 0; i < oldStrikes.length; i++) {
                int s = editable.getSpanStart(oldStrikes[i]);
                int e = editable.getSpanEnd(oldStrikes[i]);
                if (s < 0 || (e > rangeStart && s < rangeEnd)
                        || (s == e && s >= rangeStart && s <= rangeEnd)) {
                    editable.removeSpan(oldStrikes[i]);
                }
            }
        }
        TodoForegroundColorSpan[] oldColors = editable.getSpans(rangeStart, rangeEnd,
                TodoForegroundColorSpan.class);
        if (oldColors != null) {
            for (int i = 0; i < oldColors.length; i++) {
                int s = editable.getSpanStart(oldColors[i]);
                int e = editable.getSpanEnd(oldColors[i]);
                if (s < 0 || (e > rangeStart && s < rangeEnd)
                        || (s == e && s >= rangeStart && s <= rangeEnd)) {
                    editable.removeSpan(oldColors[i]);
                }
            }
        }
    }
}
