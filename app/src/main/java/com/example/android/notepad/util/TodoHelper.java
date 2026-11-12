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

/**
 * Encapsulates todo checklist parsing, prefix toggling, auto-continuation on Enter,
 * and strikethrough styling.
 */
public final class TodoHelper {

    public static final String TODO_UNCHECKED_PREFIX = "\u2610 "; // ☐ 
    public static final String TODO_CHECKED_PREFIX = "\u2611 ";   // ☑ 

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
            editable.insert(lineStart, TODO_UNCHECKED_PREFIX);
            int newCursor = Math.min(editable.length(),
                    selStart + TODO_UNCHECKED_PREFIX.length());
            editText.setSelection(newCursor);
        }
        applyTodoCompletedSpans(editable);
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
     * Handles smart Enter key continuation for todo checklist lines.
     *
     * @param editText The target EditText.
     * @param s The current editable.
     * @param newlinePos The position where the newline character was inserted.
     */
    public static void handleTodoAutoContinuationOnNewline(EditText editText, Editable s, int newlinePos) {
        if (editText == null || s == null) {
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
            editText.setSelection(Math.min(prevLineStart, s.length()));
        } else if (prevLine.startsWith(TODO_UNCHECKED_PREFIX)
                || prevLine.startsWith(TODO_CHECKED_PREFIX)) {
            // Non-empty todo line: insert "☐ " at the start of the new line
            int insertPos = newlinePos + 1;
            s.insert(insertPos, TODO_UNCHECKED_PREFIX);
            editText.setSelection(Math.min(insertPos + TODO_UNCHECKED_PREFIX.length(), s.length()));
        }
    }

    /**
     * Applies StrikethroughSpan and muted gray color to completed todo lines ("☑ ..."),
     * and removes those spans from unchecked or normal lines.
     */
    public static void applyTodoCompletedSpans(Editable editable) {
        if (editable == null) {
            return;
        }
        StrikethroughSpan[] oldStrikes = editable.getSpans(0, editable.length(),
                StrikethroughSpan.class);
        for (int i = 0; i < oldStrikes.length; i++) {
            editable.removeSpan(oldStrikes[i]);
        }
        ForegroundColorSpan[] oldColors = editable.getSpans(0, editable.length(),
                ForegroundColorSpan.class);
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
                editable.setSpan(new StrikethroughSpan(),
                        lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                editable.setSpan(new ForegroundColorSpan(0xFF94A3B8),
                        lineStart, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            lineStart = lineEnd + 1;
        }
    }
}
