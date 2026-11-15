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

import android.graphics.Typeface;
import android.text.Editable;
import android.text.Spannable;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.BackgroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Symbol-free WYSIWYG rich-text span manager.
 * Uses dedicated marker span subclasses so Android IME composing UnderlineSpans
 * and TodoHelper spans are never serialized or inadvertently cleared.
 */
public final class RichTextSpanHelper {

    private static final String TAG = "RichTextSpanHelper";

    public static final String TYPE_BOLD = "B";
    public static final String TYPE_ITALIC = "I";
    public static final String TYPE_UNDERLINE = "U";
    public static final String TYPE_HIGHLIGHT = "HL";
    public static final String TYPE_HEADING = "H1";

    public static final int HIGHLIGHT_COLOR = 0x66FFE58F;
    public static final float HEADING_SCALE = 1.28f;

    private static final String[] ORDERED_TYPES = new String[] {
            TYPE_HEADING, TYPE_BOLD, TYPE_ITALIC, TYPE_UNDERLINE, TYPE_HIGHLIGHT
    };

    private RichTextSpanHelper() {}

    /** Marker span for bold text. */
    public static class RichBoldSpan extends StyleSpan {
        public RichBoldSpan() {
            super(Typeface.BOLD);
        }
    }

    /** Marker span for italic text. */
    public static class RichItalicSpan extends StyleSpan {
        public RichItalicSpan() {
            super(Typeface.ITALIC);
        }
    }

    /** Marker span for user-applied underline (distinct from IME composing UnderlineSpan). */
    public static class RichUnderlineSpan extends UnderlineSpan {
        public RichUnderlineSpan() {
            super();
        }
    }

    /** Marker span for highlighter background color. */
    public static class RichHighlightSpan extends BackgroundColorSpan {
        public RichHighlightSpan() {
            super(HIGHLIGHT_COLOR);
        }
    }

    /** Marker span for heading lines (scaled 1.28x with fake bold). */
    public static class RichHeadingSpan extends RelativeSizeSpan {
        public RichHeadingSpan() {
            super(HEADING_SCALE);
        }

        @Override
        public void updateDrawState(TextPaint ds) {
            super.updateDrawState(ds);
            ds.setFakeBoldText(true);
        }

        @Override
        public void updateMeasureState(TextPaint ds) {
            super.updateMeasureState(ds);
            ds.setFakeBoldText(true);
        }
    }

    private static final class SpanRange {
        int start;
        int end;

        SpanRange(int start, int end) {
            this.start = start;
            this.end = end;
        }
    }

    /**
     * Serializes all rich-text marker spans in {@code text} into a compact JSON array string.
     * Overlapping/adjacent same-type spans are merged; zero-length and SPAN_COMPOSING spans
     * are omitted. Returns "" if there are no rich-text spans.
     */
    public static String serializeSpans(Spanned text) {
        if (text == null || text.length() == 0) {
            return "";
        }
        int len = text.length();
        JSONArray array = new JSONArray();

        for (int t = 0; t < ORDERED_TYPES.length; t++) {
            String type = ORDERED_TYPES[t];
            Class<?> spanClass = getSpanClassForType(type);
            Object[] spans = text.getSpans(0, len, spanClass);
            if (spans == null || spans.length == 0) {
                continue;
            }

            List<SpanRange> ranges = new ArrayList<SpanRange>();
            for (int i = 0; i < spans.length; i++) {
                Object span = spans[i];
                int flags = text.getSpanFlags(span);
                if ((flags & Spanned.SPAN_COMPOSING) != 0) {
                    continue;
                }
                int s = text.getSpanStart(span);
                int e = text.getSpanEnd(span);
                if (s >= 0 && e <= len && s < e) {
                    ranges.add(new SpanRange(s, e));
                }
            }
            if (ranges.isEmpty()) {
                continue;
            }

            List<SpanRange> merged = mergeRanges(ranges);
            for (int i = 0; i < merged.size(); i++) {
                SpanRange r = merged.get(i);
                try {
                    JSONObject obj = new JSONObject();
                    obj.put("s", r.start);
                    obj.put("e", r.end);
                    obj.put("t", type);
                    array.put(obj);
                } catch (JSONException e) {
                    Log.w(TAG, "Failed to encode span JSON", e);
                }
            }
        }

        return array.length() == 0 ? "" : array.toString();
    }

    /**
     * Clears existing rich-text marker spans and applies spans decoded from {@code json}.
     * Safely clamps out-of-bounds indices and ignores malformed JSON.
     */
    public static void applySpans(Spannable text, String json) {
        if (text == null) {
            return;
        }
        clearRichSpans(text);
        if (json == null || json.trim().length() == 0) {
            return;
        }
        int len = text.length();
        if (len == 0) {
            return;
        }

        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                int rawStart = obj.optInt("s", -1);
                int rawEnd = obj.optInt("e", -1);
                String type = obj.optString("t", "");
                int start = Math.max(0, Math.min(rawStart, len));
                int end = Math.max(0, Math.min(rawEnd, len));
                if (start >= end) {
                    continue;
                }
                Object span = createSpanForType(type);
                if (span == null) {
                    continue;
                }
                int flags = TYPE_HEADING.equals(type)
                        ? Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        : Spanned.SPAN_EXCLUSIVE_INCLUSIVE;
                text.setSpan(span, start, end, flags);
            }
        } catch (JSONException e) {
            Log.w(TAG, "Ignoring malformed style_spans JSON", e);
        }
    }

    /**
     * Removes all RichTextSpanHelper marker spans from {@code text} without touching
     * IME composing spans or TodoHelper spans.
     */
    public static void clearRichSpans(Spannable text) {
        if (text == null) {
            return;
        }
        int len = text.length();
        for (int t = 0; t < ORDERED_TYPES.length; t++) {
            Class<?> spanClass = getSpanClassForType(ORDERED_TYPES[t]);
            Object[] spans = text.getSpans(0, len, spanClass);
            if (spans != null) {
                for (int i = 0; i < spans.length; i++) {
                    text.removeSpan(spans[i]);
                }
            }
        }
    }

    /**
     * Checks whether the specified style type is active for the given selection or cursor.
     */
    public static boolean isStyleActive(Spanned text, int selStart, int selEnd, String type) {
        if (text == null || type == null) {
            return false;
        }
        Class<?> spanClass = getSpanClassForType(type);
        if (spanClass == null) {
            return false;
        }
        int len = text.length();
        int start = Math.max(0, Math.min(Math.min(selStart, selEnd), len));
        int end = Math.max(0, Math.min(Math.max(selStart, selEnd), len));

        if (TYPE_HEADING.equals(type)) {
            int[] bounds = findLineBoundsForSelection(text, start, end);
            if (bounds[0] >= bounds[1]) {
                return false;
            }
            return isRangeCovered(text, bounds[0], bounds[1], RichHeadingSpan.class);
        }

        if (start == end) {
            Object[] spans = text.getSpans(0, len, spanClass);
            if (spans == null) {
                return false;
            }
            for (int i = 0; i < spans.length; i++) {
                int flags = text.getSpanFlags(spans[i]);
                if ((flags & Spanned.SPAN_COMPOSING) != 0) {
                    continue;
                }
                int s = text.getSpanStart(spans[i]);
                int e = text.getSpanEnd(spans[i]);
                if (s < start && start < e) {
                    return true;
                }
                if (s < start && start == e && isEndInclusive(flags)) {
                    return true;
                }
            }
            return false;
        }

        return isRangeCovered(text, start, end, spanClass);
    }

    /**
     * Toggles an inline style (B, I, U, HL) over the selected range, splitting any enclosing
     * span cleanly when un-toggling a sub-range. For a collapsed cursor, stops any continuing
     * span if active and returns the new desired typing state.
     *
     * @return true if the style is active after toggling, false otherwise.
     */
    public static boolean toggleInlineStyle(Editable editable, int selStart, int selEnd, String type) {
        if (editable == null || type == null) {
            return false;
        }
        if (TYPE_HEADING.equals(type)) {
            return toggleHeadingOnLines(editable, selStart, selEnd);
        }
        Class<?> spanClass = getSpanClassForType(type);
        if (spanClass == null) {
            return false;
        }

        int len = editable.length();
        int start = Math.max(0, Math.min(Math.min(selStart, selEnd), len));
        int end = Math.max(0, Math.min(Math.max(selStart, selEnd), len));

        if (start == end) {
            if (isStyleActive(editable, start, start, type)) {
                stopContinuingSpanAtCursor(editable, start, type);
                return false;
            }
            return true;
        }

        boolean covered = isRangeCovered(editable, start, end, spanClass);
        Object[] existing = editable.getSpans(start, end, spanClass);

        if (covered) {
            stripInlineStyleFromRange(editable, start, end, type);
            return false;
        } else {
            // Apply: merge overlapping or adjacent spans into a single normalized span
            int mergedStart = start;
            int mergedEnd = end;
            if (existing != null) {
                for (int i = 0; i < existing.length; i++) {
                    Object span = existing[i];
                    if ((editable.getSpanFlags(span) & Spanned.SPAN_COMPOSING) != 0) {
                        continue;
                    }
                    int s = editable.getSpanStart(span);
                    int e = editable.getSpanEnd(span);
                    if (e < start || s > end) {
                        continue;
                    }
                    if (s < mergedStart) {
                        mergedStart = s;
                    }
                    if (e > mergedEnd) {
                        mergedEnd = e;
                    }
                    editable.removeSpan(span);
                }
            }
            editable.setSpan(createSpanForType(type), mergedStart, mergedEnd,
                    Spanned.SPAN_EXCLUSIVE_INCLUSIVE);
            return true;
        }
    }

    /**
     * Toggles {@link RichHeadingSpan} across all whole lines intersecting [selStart, selEnd].
     *
     * @return true if heading is now applied to the lines, false if removed.
     */
    public static boolean toggleHeadingOnLines(Editable editable, int selStart, int selEnd) {
        if (editable == null) {
            return false;
        }
        int len = editable.length();
        int start = Math.max(0, Math.min(Math.min(selStart, selEnd), len));
        int end = Math.max(0, Math.min(Math.max(selStart, selEnd), len));

        int[] bounds = findLineBoundsForSelection(editable, start, end);
        int lineStart = bounds[0];
        int lineEnd = bounds[1];
        if (lineStart >= lineEnd) {
            return false;
        }

        boolean covered = isRangeCovered(editable, lineStart, lineEnd, RichHeadingSpan.class);
        RichHeadingSpan[] existing = editable.getSpans(lineStart, lineEnd, RichHeadingSpan.class);

        if (covered) {
            if (existing != null) {
                for (int i = 0; i < existing.length; i++) {
                    RichHeadingSpan span = existing[i];
                    int s = editable.getSpanStart(span);
                    int e = editable.getSpanEnd(span);
                    if (e <= lineStart || s >= lineEnd) {
                        continue;
                    }
                    editable.removeSpan(span);
                    if (s < lineStart) {
                        editable.setSpan(new RichHeadingSpan(), s, lineStart,
                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    if (e > lineEnd) {
                        editable.setSpan(new RichHeadingSpan(), lineEnd, e,
                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
            }
            return false;
        } else {
            applyNormalizedHeadingSpan(editable, lineStart, lineEnd);
            return true;
        }
    }

    /**
     * Returns true if the line(s) intersecting {@code [selStart, selEnd]} are empty.
     */
    public static boolean isLineEmptyForSelection(CharSequence text, int selStart, int selEnd) {
        if (text == null) {
            return true;
        }
        int len = text.length();
        int start = Math.max(0, Math.min(Math.min(selStart, selEnd), len));
        int end = Math.max(0, Math.min(Math.max(selStart, selEnd), len));
        int[] bounds = findLineBoundsForSelection(text, start, end);
        return bounds[0] >= bounds[1];
    }

    /**
     * Snapshots all non-composing Rich*Span types overlapping {@code [start, end)} so IME
     * {@code Editable.replace()} calls do not lose active styles when zero-length collapsing occurs.
     */
    public static Set<String> getActiveStylesInRange(Spanned text, int start, int end) {
        Set<String> active = new LinkedHashSet<String>();
        if (text == null) {
            return active;
        }
        int len = text.length();
        int safeStart = Math.max(0, Math.min(start, len));
        int safeEnd = Math.max(safeStart, Math.min(end, len));
        if (safeStart >= safeEnd) {
            return active;
        }
        for (int t = 0; t < ORDERED_TYPES.length; t++) {
            String type = ORDERED_TYPES[t];
            Class<?> spanClass = getSpanClassForType(type);
            if (spanClass == null) {
                continue;
            }
            Object[] spans = text.getSpans(safeStart, safeEnd, spanClass);
            if (spans == null) {
                continue;
            }
            for (int i = 0; i < spans.length; i++) {
                Object span = spans[i];
                if ((text.getSpanFlags(span) & Spanned.SPAN_COMPOSING) != 0) {
                    continue;
                }
                int s = text.getSpanStart(span);
                int e = text.getSpanEnd(span);
                if (s < safeEnd && e > safeStart) {
                    active.add(type);
                    break;
                }
            }
        }
        return active;
    }

    /**
     * Strips an inline style {@code type} from {@code [start, end)}, splitting any enclosing
     * spans cleanly into left ({@code SPAN_EXCLUSIVE_EXCLUSIVE}) and right remainders.
     */
    public static void stripInlineStyleFromRange(Editable editable, int start, int end, String type) {
        if (editable == null || type == null || TYPE_HEADING.equals(type)) {
            return;
        }
        Class<?> spanClass = getSpanClassForType(type);
        if (spanClass == null) {
            return;
        }
        int len = editable.length();
        int safeStart = Math.max(0, Math.min(Math.min(start, end), len));
        int safeEnd = Math.max(0, Math.min(Math.max(start, end), len));
        if (safeStart >= safeEnd) {
            return;
        }
        Object[] existing = editable.getSpans(safeStart, safeEnd, spanClass);
        if (existing == null) {
            return;
        }
        for (int i = 0; i < existing.length; i++) {
            Object span = existing[i];
            if ((editable.getSpanFlags(span) & Spanned.SPAN_COMPOSING) != 0) {
                continue;
            }
            int s = editable.getSpanStart(span);
            int e = editable.getSpanEnd(span);
            if (e <= safeStart || s >= safeEnd) {
                continue;
            }
            editable.removeSpan(span);
            if (s < safeStart) {
                editable.setSpan(createSpanForType(type), s, safeStart,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (e > safeEnd) {
                editable.setSpan(createSpanForType(type), safeEnd, e,
                        Spanned.SPAN_EXCLUSIVE_INCLUSIVE);
            }
        }
    }

    /**
     * Ensures no {@link RichHeadingSpan} crosses or includes the newline at {@code newlinePos}.
     */
    public static void stopHeadingAtNewline(Editable editable, int newlinePos) {
        if (editable == null || newlinePos < 0 || newlinePos >= editable.length()) {
            return;
        }
        RichHeadingSpan[] spans = editable.getSpans(0, editable.length(), RichHeadingSpan.class);
        if (spans == null) {
            return;
        }
        for (int i = 0; i < spans.length; i++) {
            RichHeadingSpan span = spans[i];
            if ((editable.getSpanFlags(span) & Spanned.SPAN_COMPOSING) != 0) {
                continue;
            }
            int s = editable.getSpanStart(span);
            int e = editable.getSpanEnd(span);
            if (s <= newlinePos && e > newlinePos) {
                editable.removeSpan(span);
                if (s < newlinePos) {
                    editable.setSpan(new RichHeadingSpan(), s, newlinePos,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }
    }

    /**
     * Applies or extends {@link RichHeadingSpan} across the full edited line when either
     * {@code forceHeading} is true (e.g. pending empty-line heading or preserved replace) or
     * the existing portion of the line already carries {@link RichHeadingSpan}.
     */
    public static void applyOrExtendHeadingOnEditedLine(Editable editable, int insertStart,
                                                        int insertCount, boolean forceHeading) {
        if (editable == null || insertCount <= 0) {
            return;
        }
        int len = editable.length();
        int safeStart = Math.max(0, Math.min(insertStart, len));
        int safeEnd = Math.max(safeStart, Math.min(insertStart + insertCount, len));
        if (safeStart >= safeEnd) {
            return;
        }
        for (int i = safeStart; i < safeEnd; i++) {
            if (editable.charAt(i) == '\n') {
                return;
            }
        }
        int[] bounds = findLineBoundsForSelection(editable, safeStart, safeEnd);
        int lineStart = bounds[0];
        int lineEnd = bounds[1];
        if (lineStart >= lineEnd) {
            return;
        }
        boolean shouldApply = forceHeading;
        if (!shouldApply) {
            if (safeStart > lineStart
                    && isRangeCovered(editable, lineStart, safeStart, RichHeadingSpan.class)) {
                shouldApply = true;
            } else if (safeEnd < lineEnd
                    && isRangeCovered(editable, safeEnd, lineEnd, RichHeadingSpan.class)) {
                shouldApply = true;
            }
        }
        if (shouldApply && !isRangeCovered(editable, lineStart, lineEnd, RichHeadingSpan.class)) {
            applyNormalizedHeadingSpan(editable, lineStart, lineEnd);
        }
    }

    private static void applyNormalizedHeadingSpan(Editable editable, int lineStart, int lineEnd) {
        RichHeadingSpan[] existing = editable.getSpans(lineStart, lineEnd, RichHeadingSpan.class);
        int mergedStart = lineStart;
        int mergedEnd = lineEnd;
        if (existing != null) {
            for (int i = 0; i < existing.length; i++) {
                RichHeadingSpan span = existing[i];
                int s = editable.getSpanStart(span);
                int e = editable.getSpanEnd(span);
                if (e < lineStart || s > lineEnd) {
                    continue;
                }
                if (s < mergedStart) {
                    mergedStart = s;
                }
                if (e > mergedEnd) {
                    mergedEnd = e;
                }
                editable.removeSpan(span);
            }
        }
        editable.setSpan(new RichHeadingSpan(), mergedStart, mergedEnd,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    /**
     * Stops an inline span of {@code type} from continuing to expand as the user types at
     * {@code cursorPos}.
     */
    public static void stopContinuingSpanAtCursor(Editable editable, int cursorPos, String type) {
        if (editable == null || type == null || TYPE_HEADING.equals(type)) {
            return;
        }
        Class<?> spanClass = getSpanClassForType(type);
        if (spanClass == null) {
            return;
        }
        int len = editable.length();
        int pos = Math.max(0, Math.min(cursorPos, len));
        Object[] spans = editable.getSpans(pos, pos, spanClass);
        if (spans == null) {
            return;
        }
        for (int i = 0; i < spans.length; i++) {
            Object span = spans[i];
            int flags = editable.getSpanFlags(span);
            if ((flags & Spanned.SPAN_COMPOSING) != 0) {
                continue;
            }
            int s = editable.getSpanStart(span);
            int e = editable.getSpanEnd(span);
            if (s < pos && pos == e) {
                editable.removeSpan(span);
                editable.setSpan(createSpanForType(type), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (s < pos && pos < e) {
                editable.removeSpan(span);
                editable.setSpan(createSpanForType(type), s, pos, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                editable.setSpan(createSpanForType(type), pos, e, Spanned.SPAN_EXCLUSIVE_INCLUSIVE);
            }
        }
    }

    /**
     * Applies pending collapsed-cursor typing styles onto a newly inserted character range
     * {@code [start, start + count)}.
     */
    public static void applyPendingTypingStyles(Editable editable, int start, int count,
                                                Collection<String> activeTypes) {
        if (editable == null || count <= 0 || activeTypes == null || activeTypes.isEmpty()) {
            return;
        }
        int end = Math.min(editable.length(), start + count);
        int safeStart = Math.max(0, start);
        if (safeStart >= end) {
            return;
        }
        for (String type : activeTypes) {
            if (TYPE_HEADING.equals(type)) {
                continue;
            }
            Class<?> spanClass = getSpanClassForType(type);
            if (spanClass == null) {
                continue;
            }
            if (!isRangeCovered(editable, safeStart, end, spanClass)) {
                int mergedStart = safeStart;
                int mergedEnd = end;
                Object[] adjacent = editable.getSpans(safeStart, end, spanClass);
                if (adjacent != null) {
                    for (int i = 0; i < adjacent.length; i++) {
                        Object span = adjacent[i];
                        if ((editable.getSpanFlags(span) & Spanned.SPAN_COMPOSING) != 0) {
                            continue;
                        }
                        int s = editable.getSpanStart(span);
                        int e = editable.getSpanEnd(span);
                        if (e < safeStart || s > end) {
                            continue;
                        }
                        if (s < mergedStart) {
                            mergedStart = s;
                        }
                        if (e > mergedEnd) {
                            mergedEnd = e;
                        }
                        editable.removeSpan(span);
                    }
                }
                editable.setSpan(createSpanForType(type), mergedStart, mergedEnd,
                        Spanned.SPAN_EXCLUSIVE_INCLUSIVE);
            }
        }
    }

    private static Class<?> getSpanClassForType(String type) {
        if (TYPE_BOLD.equals(type)) {
            return RichBoldSpan.class;
        } else if (TYPE_ITALIC.equals(type)) {
            return RichItalicSpan.class;
        } else if (TYPE_UNDERLINE.equals(type)) {
            return RichUnderlineSpan.class;
        } else if (TYPE_HIGHLIGHT.equals(type)) {
            return RichHighlightSpan.class;
        } else if (TYPE_HEADING.equals(type)) {
            return RichHeadingSpan.class;
        }
        return null;
    }

    private static Object createSpanForType(String type) {
        if (TYPE_BOLD.equals(type)) {
            return new RichBoldSpan();
        } else if (TYPE_ITALIC.equals(type)) {
            return new RichItalicSpan();
        } else if (TYPE_UNDERLINE.equals(type)) {
            return new RichUnderlineSpan();
        } else if (TYPE_HIGHLIGHT.equals(type)) {
            return new RichHighlightSpan();
        } else if (TYPE_HEADING.equals(type)) {
            return new RichHeadingSpan();
        }
        return null;
    }

    private static boolean isEndInclusive(int flags) {
        int mode = flags & Spanned.SPAN_POINT_MARK_MASK;
        return mode == Spanned.SPAN_EXCLUSIVE_INCLUSIVE || mode == Spanned.SPAN_INCLUSIVE_INCLUSIVE;
    }

    private static boolean isRangeCovered(Spanned text, int start, int end, Class<?> spanClass) {
        if (start >= end) {
            return false;
        }
        Object[] spans = text.getSpans(start, end, spanClass);
        if (spans == null || spans.length == 0) {
            return false;
        }
        List<SpanRange> ranges = new ArrayList<SpanRange>();
        for (int i = 0; i < spans.length; i++) {
            Object span = spans[i];
            if ((text.getSpanFlags(span) & Spanned.SPAN_COMPOSING) != 0) {
                continue;
            }
            int s = Math.max(start, text.getSpanStart(span));
            int e = Math.min(end, text.getSpanEnd(span));
            if (s < e) {
                ranges.add(new SpanRange(s, e));
            }
        }
        if (ranges.isEmpty()) {
            return false;
        }
        List<SpanRange> merged = mergeRanges(ranges);
        return merged.size() == 1 && merged.get(0).start <= start && merged.get(0).end >= end;
    }

    private static List<SpanRange> mergeRanges(List<SpanRange> ranges) {
        Collections.sort(ranges, new Comparator<SpanRange>() {
            @Override
            public int compare(SpanRange a, SpanRange b) {
                if (a.start != b.start) {
                    return a.start - b.start;
                }
                return a.end - b.end;
            }
        });
        List<SpanRange> merged = new ArrayList<SpanRange>();
        SpanRange current = ranges.get(0);
        for (int i = 1; i < ranges.size(); i++) {
            SpanRange next = ranges.get(i);
            if (next.start <= current.end) {
                current = new SpanRange(current.start, Math.max(current.end, next.end));
            } else {
                merged.add(current);
                current = next;
            }
        }
        merged.add(current);
        return merged;
    }

    private static int[] findLineBoundsForSelection(CharSequence text, int start, int end) {
        int len = text.length();
        String str = text.toString();
        int lineStart = (start == 0) ? 0 : (str.lastIndexOf('\n', start - 1) + 1);
        int effectiveEnd = (end > start && end > 0 && str.charAt(end - 1) == '\n') ? (end - 1) : end;
        int lineEnd = str.indexOf('\n', effectiveEnd);
        if (lineEnd < 0) {
            lineEnd = len;
        }
        return new int[] { lineStart, lineEnd };
    }
}
