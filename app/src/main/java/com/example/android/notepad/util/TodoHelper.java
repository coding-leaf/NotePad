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
 * Encapsulates todo checklist, bullet list, and numbered list parsing, prefix toggling,
 * auto-continuation on Enter, and isolated strikethrough styling.
 */
public final class TodoHelper {

    public static final String TODO_UNCHECKED_PREFIX = "\u2610 "; // ☐ 
    public static final String TODO_CHECKED_PREFIX = "\u2611 ";   // ☑ 
    public static final String BULLET_PREFIX = "\u2022 ";         // • 
    private static final String DEFAULT_NUMBER_PREFIX = "1. ";
    private static final Pattern NUMBERED_PREFIX_PATTERN = Pattern.compile("^(\\d+)\\. ");

    /** Dedicated strikethrough span for completed todos so user spans are never cleared. */
    public static class TodoStrikethroughSpan extends StrikethroughSpan {}

    /** Dedicated foreground color span for completed todos so user spans are never cleared. */
    public static class TodoForegroundColorSpan extends ForegroundColorSpan {
        public TodoForegroundColorSpan(int color) {
            super(color);
        }
    }

    private TodoHelper() {}

    /**
     * Counts checked (☑) and total (☐ + ☑) todo items in a note body.
     *
     * @param noteText The note body text.
     * @return An int[2] array where [0] is checkedCount and [1] is totalCount.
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
     * Toggles the todo checkbox prefix ("☐ " <-> "☑ ") on the current cursor line,
     * or inserts "☐ " if the line does not yet have a todo prefix.
     *
     * @param editText The target EditText.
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
        applyTodoCompletedSpans(editable);
    }

    /**
     * Toggles the bullet list prefix ("• ") on the current cursor line, cleanly replacing
     * any existing todo or numbered list prefix instead of stacking prefixes.
     *
     * @param editText The target EditText.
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
        applyTodoCompletedSpans(editable);
    }

    /**
     * Toggles the numbered list prefix ("1. ") on the current cursor line, cleanly replacing
     * any existing todo or bullet list prefix instead of stacking prefixes.
     *
     * @param editText The target EditText.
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
        applyTodoCompletedSpans(editable);
    }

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
     * Returns true if the line containing {@code cursorPos} starts with a todo checkbox prefix
     * ("☐ " or "☑ ").
     */
    public static boolean isLineTodo(CharSequence text, int cursorPos) {
        String line = extractCurrentLine(text, cursorPos);
        return line.startsWith(TODO_UNCHECKED_PREFIX) || line.startsWith(TODO_CHECKED_PREFIX);
    }

    /**
     * Returns true if the line containing {@code cursorPos} starts with a bullet list prefix
     * ("• ").
     */
    public static boolean isLineBullet(CharSequence text, int cursorPos) {
        String line = extractCurrentLine(text, cursorPos);
        return line.startsWith(BULLET_PREFIX);
    }

    /**
     * Returns true if the line containing {@code cursorPos} starts with a numbered list prefix
     * matching {@code ^\d+\. }.
     */
    public static boolean isLineNumbered(CharSequence text, int cursorPos) {
        String line = extractCurrentLine(text, cursorPos);
        return NUMBERED_PREFIX_PATTERN.matcher(line).find();
    }

    private static String extractCurrentLine(CharSequence text, int cursorPos) {
        if (text == null || text.length() == 0) {
            return "";
        }
        String str = text.toString();
        int clampedPos = Math.max(0, Math.min(cursorPos, str.length()));
        int lineStart = (clampedPos == 0) ? 0 : (str.lastIndexOf('\n', clampedPos - 1) + 1);
        int lineEnd = str.indexOf('\n', clampedPos);
        if (lineEnd < 0) {
            lineEnd = str.length();
        }
        return str.substring(lineStart, lineEnd);
    }

    /**
     * Checks if the user tapped directly on the leading ☐ or ☑ character of a line,
     * and toggles its completion state if so.
     *
     * @param editText The target EditText.
     * @return true if a toggle was performed.
     */
    public static boolean handleEditorBodyTapForTodo(EditText editText) {
        if (editText == null || editText.getText() == null) {
            return false;
        }
        int selStart = editText.getSelectionStart();
        int selEnd = editText.getSelectionEnd();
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
     * Handles smart Enter key continuation for todo checklist, bullet list, and numbered list lines.
     *
     * @param editText The target EditText (may be null in unit tests).
     * @param s The current editable.
     * @param newlinePos The position where the newline character was inserted.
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
            // Empty todo line: clear the empty prefix and the extra newline to exit checklist mode
            s.delete(prevLineStart, newlinePos + 1);
            if (editText != null) {
                editText.setSelection(Math.min(prevLineStart, s.length()));
            }
        } else if (prevLine.startsWith(TODO_UNCHECKED_PREFIX)
                || prevLine.startsWith(TODO_CHECKED_PREFIX)) {
            // Non-empty todo line: insert "☐ " at the start of the new line
            int insertPos = newlinePos + 1;
            s.insert(insertPos, TODO_UNCHECKED_PREFIX);
            if (editText != null) {
                editText.setSelection(Math.min(insertPos + TODO_UNCHECKED_PREFIX.length(), s.length()));
            }
        } else if (prevLine.equals(BULLET_PREFIX) || prevLine.equals("\u2022")) {
            // Empty bullet line: clear the prefix and exit bullet list mode
            s.delete(prevLineStart, newlinePos + 1);
            if (editText != null) {
                editText.setSelection(Math.min(prevLineStart, s.length()));
            }
        } else if (prevLine.startsWith(BULLET_PREFIX)) {
            // Non-empty bullet line: insert "• " on the new line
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
                    // Empty numbered line: clear the prefix and exit numbered list mode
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
     * Applies {@link TodoStrikethroughSpan} and {@link TodoForegroundColorSpan} to completed todo
     * lines ("☑ ..."), removing only Todo*Span instances so user rich-text spans are preserved.
     */
    public static void applyTodoCompletedSpans(Editable editable) {
        if (editable == null) {
            return;
        }
        TodoStrikethroughSpan[] oldStrikes = editable.getSpans(0, editable.length(),
                TodoStrikethroughSpan.class);
        for (int i = 0; i < oldStrikes.length; i++) {
            editable.removeSpan(oldStrikes[i]);
        }
        TodoForegroundColorSpan[] oldColors = editable.getSpans(0, editable.length(),
                TodoForegroundColorSpan.class);
        for (int i = 0; i < oldColors.length; i++) {
            editable.removeSpan(oldColors[i]);
        }

        String text = editable.toString();
        int len = text.length();
        int lineStart = 0;
        while (lineStart < len) {
            int lineEnd = text.indexOf('\n', lineStart);
            if (lineEnd < 0) {
                lineEnd = len;
            }
            if (lineEnd > lineStart && text.charAt(lineStart) == '\u2611') {
                editable.setSpan(new TodoStrikethroughSpan(),
                        lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                editable.setSpan(new TodoForegroundColorSpan(0xFF94A3B8),
                        lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            lineStart = lineEnd + 1;
        }
    }
}
