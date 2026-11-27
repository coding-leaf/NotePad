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

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.Layout;
import android.text.Spannable;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.AlignmentSpan;
import android.text.style.BackgroundColorSpan;
import android.text.style.CharacterStyle;
import android.text.style.LeadingMarginSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.util.DisplayMetrics;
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
 * 无标记符（Symbol-free）的所见即所得（WYSIWYG）富文本样式 Span 管理器。
 * <p>
 * 支持七种收敛核心富文本样式：一级标题（H1）、二级副标题（H2）、加粗（B）、斜体（I）、
 * 下划线（U）、删除线（S）与荧光高亮（HL）。
 * <p>
 * 核心架构与 IME 兼容设计：
 * <ul>
 *   <li>通过专属的 {@code Rich*Span} 标记子类与 Android 平台原生 Span 隔离，确保中文/英文输入法
 *   组合输入期挂载的 {@code SPAN_COMPOSING} 原生 {@link UnderlineSpan} 及 {@link TodoHelper}
 *   的待办删除线 Span（{@code TodoStrikethroughSpan}）不会被误序列化或误清理；</li>
 *   <li>行内样式采用 {@link Spanned#SPAN_EXCLUSIVE_INCLUSIVE} 支持光标顺延输入，当取消子区间样式或在
 *   光标处截断样式时，精确拆分为左右互补区间；</li>
 *   <li>标题样式（{@link RichHeadingSpan} 与 {@link RichSubheadingSpan}）按整行作用域管理、彼此互斥，
 *   采用 {@link Spanned#SPAN_EXCLUSIVE_EXCLUSIVE} 配合换行截断避免回车后污染下一行。</li>
 * </ul>
 * <p>
 * 主要协作模块：{@link com.example.android.notepad.NoteEditor}、{@link NoteCardRenderer}。
 */
public final class RichTextSpanHelper {

    /** 日志输出标签。 */
    private static final String TAG = "RichTextSpanHelper";

    /*
     * 富文本样式类型标识常量（同时作为 JSON 序列化字段 "t" 的枚举值）
     */
    /** 加粗样式类型标识。 */
    public static final String TYPE_BOLD = "B";
    /** 斜体样式类型标识。 */
    public static final String TYPE_ITALIC = "I";
    /** 下划线样式类型标识。 */
    public static final String TYPE_UNDERLINE = "U";
    /** 手控删除线样式类型标识（与已完成待办删除线严格隔离）。 */
    public static final String TYPE_STRIKETHROUGH = "S";
    /** 荧光高亮背景样式类型标识。 */
    public static final String TYPE_HIGHLIGHT = "HL";
    /** 整行一级标题样式类型标识。 */
    public static final String TYPE_HEADING = "H1";
    /** 整行二级副标题样式类型标识（与 H1/H3/QT 互斥）。 */
    public static final String TYPE_SUBHEADING = "H2";
    /** 整行三级小标题样式类型标识（与 H1/H2/QT 互斥）。 */
    public static final String TYPE_SMALL_HEADING = "H3";
    /** 整行注释引用块样式类型标识（与 H1/H2/H3 互斥）。 */
    public static final String TYPE_QUOTE = "QT";
    /** 整行居中对齐样式类型标识（与 AR 互斥）。 */
    public static final String TYPE_ALIGN_CENTER = "AC";
    /** 整行右对齐样式类型标识（与 AC 互斥）。 */
    public static final String TYPE_ALIGN_RIGHT = "AR";

    /** 荧光笔高亮默认背景色（半透明暖黄 ARGB）。 */
    public static final int HIGHLIGHT_COLOR = 0x66FFE58F;

    /** 一级标题相对正文的字号放大倍率。 */
    public static final float HEADING_SCALE = 1.28f;

    /** 二级副标题相对正文的字号放大倍率。 */
    public static final float SUBHEADING_SCALE = 1.14f;

    /** 三级小标题相对正文的字号放大倍率。 */
    public static final float SMALL_HEADING_SCALE = 1.06f;

    /** 注释块柔和灰文字色。 */
    public static final int QUOTE_TEXT_COLOR = 0xFF6B7280;

    /** 注释块左侧暖琥珀灰竖线色。 */
    public static final int QUOTE_BAR_COLOR = 0xFFD4A55D;

    /** 互斥块级段落样式集合（H1 / H2 / H3 / QT）。 */
    private static final String[] BLOCK_STYLE_TYPES = new String[] {
            TYPE_HEADING, TYPE_SUBHEADING, TYPE_SMALL_HEADING, TYPE_QUOTE
    };

    /** 互斥段落对齐样式集合（AC / AR）。 */
    private static final String[] ALIGN_TYPES = new String[] {
            TYPE_ALIGN_CENTER, TYPE_ALIGN_RIGHT
    };

    /** 序列化与全量清理时遍历样式的固定顺序。 */
    private static final String[] ORDERED_TYPES = new String[] {
            TYPE_HEADING, TYPE_SUBHEADING, TYPE_SMALL_HEADING, TYPE_QUOTE,
            TYPE_ALIGN_CENTER, TYPE_ALIGN_RIGHT,
            TYPE_BOLD, TYPE_ITALIC, TYPE_UNDERLINE, TYPE_STRIKETHROUGH, TYPE_HIGHLIGHT
    };

    /** 行内样式类型集合（不含块级段落样式与对齐样式）。 */
    private static final String[] INLINE_TYPES = new String[] {
            TYPE_BOLD, TYPE_ITALIC, TYPE_UNDERLINE, TYPE_STRIKETHROUGH, TYPE_HIGHLIGHT
    };

    /** 纯静态工具类禁止实例化。 */
    private RichTextSpanHelper() {}

    /** 加粗富文本专属标记 Span。 */
    public static class RichBoldSpan extends StyleSpan {
        /** 构造加粗样式 Span。 */
        public RichBoldSpan() {
            super(Typeface.BOLD);
        }
    }

    /** 斜体富文本专属标记 Span。 */
    public static class RichItalicSpan extends StyleSpan {
        /** 构造斜体样式 Span。 */
        public RichItalicSpan() {
            super(Typeface.ITALIC);
        }
    }

    /** 用户手动设置的下划线专属标记 Span（与输入法组合态原生 {@link UnderlineSpan} 严格隔离）。 */
    public static class RichUnderlineSpan extends UnderlineSpan {
        /** 构造下划线样式 Span。 */
        public RichUnderlineSpan() {
            super();
        }
    }

    /** 用户手动设置的删除线专属标记 Span（与 {@link TodoHelper} 待办删除线严格隔离）。 */
    public static class RichStrikethroughSpan extends StrikethroughSpan {
        /** 构造删除线样式 Span。 */
        public RichStrikethroughSpan() {
            super();
        }
    }

    /** 荧光高亮背景专属标记 Span。 */
    public static class RichHighlightSpan extends BackgroundColorSpan {
        /** 构造默认高亮背景色 Span。 */
        public RichHighlightSpan() {
            super(HIGHLIGHT_COLOR);
        }
    }

    /** 整行一级标题专属标记 Span（字号放大 {@link #HEADING_SCALE} 倍并叠加伪粗体）。 */
    public static class RichHeadingSpan extends RelativeSizeSpan {
        /** 构造一级标题样式 Span。 */
        public RichHeadingSpan() {
            super(HEADING_SCALE);
        }

        /**
         * 更新文本绘制状态，开启伪粗体以增强标题层级对比度。
         *
         * @param ds 目标绘制画笔状态
         */
        @Override
        public void updateDrawState(TextPaint ds) {
            super.updateDrawState(ds);
            ds.setFakeBoldText(true);
        }

        /**
         * 更新文本测量状态，确保伪粗体下的换行与光标定位宽度计算一致。
         *
         * @param ds 目标测量画笔状态
         */
        @Override
        public void updateMeasureState(TextPaint ds) {
            super.updateMeasureState(ds);
            ds.setFakeBoldText(true);
        }
    }

    /** 整行二级副标题专属标记 Span（字号放大 {@link #SUBHEADING_SCALE} 倍并叠加伪粗体）。 */
    public static class RichSubheadingSpan extends RelativeSizeSpan {
        /** 构造二级副标题样式 Span。 */
        public RichSubheadingSpan() {
            super(SUBHEADING_SCALE);
        }

        /**
         * 更新文本绘制状态，开启伪粗体以区分正文层级。
         *
         * @param ds 目标绘制画笔状态
         */
        @Override
        public void updateDrawState(TextPaint ds) {
            super.updateDrawState(ds);
            ds.setFakeBoldText(true);
        }

        /**
         * 更新文本测量状态，保持测量与绘制一致。
         *
         * @param ds 目标测量画笔状态
         */
        @Override
        public void updateMeasureState(TextPaint ds) {
            super.updateMeasureState(ds);
            ds.setFakeBoldText(true);
        }
    }

    /** 整行三级小标题专属标记 Span（字号放大 {@link #SMALL_HEADING_SCALE} 倍并叠加伪粗体）。 */
    public static class RichSmallHeadingSpan extends RelativeSizeSpan {
        /** 构造三级小标题样式 Span。 */
        public RichSmallHeadingSpan() {
            super(SMALL_HEADING_SCALE);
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

    /**
     * 整行注释块专属标记 Span：绘制 3dp 暖琥珀灰左竖线 + 12dp 缩进，并将文字设为柔和灰 {@link #QUOTE_TEXT_COLOR}。
     */
    public static class RichQuoteSpan extends CharacterStyle implements LeadingMarginSpan {
        private final int mStripeWidthPx;
        private final int mLeadingMarginPx;
        private final float mCornerRadiusPx;

        /** 构造注释块样式 Span。 */
        public RichQuoteSpan() {
            mStripeWidthPx = dpToPx(3f);
            mLeadingMarginPx = dpToPx(12f);
            mCornerRadiusPx = dpToPx(1.5f);
        }

        @Override
        public int getLeadingMargin(boolean first) {
            return mLeadingMarginPx;
        }

        @Override
        public void drawLeadingMargin(Canvas c, Paint p, int x, int dir, int top, int baseline,
                                      int bottom, CharSequence text, int start, int end,
                                      boolean first, Layout layout) {
            Paint.Style oldStyle = p.getStyle();
            int oldColor = p.getColor();
            p.setStyle(Paint.Style.FILL);
            p.setColor(QUOTE_BAR_COLOR);
            float left = Math.min(x, x + dir * mStripeWidthPx);
            float right = Math.max(x, x + dir * mStripeWidthPx);
            float insetV = Math.min(dpToPx(2f), Math.max(0f, (bottom - top) * 0.1f));
            c.drawRoundRect(left, top + insetV, right, bottom - insetV,
                    mCornerRadiusPx, mCornerRadiusPx, p);
            p.setStyle(oldStyle);
            p.setColor(oldColor);
        }

        @Override
        public void updateDrawState(TextPaint tp) {
            tp.setColor(QUOTE_TEXT_COLOR);
        }
    }

    /** 整行居中对齐专属标记 Span（严格使用 {@link Spanned#SPAN_EXCLUSIVE_EXCLUSIVE} 绑定行区间）。 */
    public static class RichAlignCenterSpan extends AlignmentSpan.Standard {
        /** 构造居中对齐 Span。 */
        public RichAlignCenterSpan() {
            super(Layout.Alignment.ALIGN_CENTER);
        }
    }

    /** 整行右对齐专属标记 Span（严格使用 {@link Spanned#SPAN_EXCLUSIVE_EXCLUSIVE} 绑定行区间）。 */
    public static class RichAlignRightSpan extends AlignmentSpan.Standard {
        /** 构造右对齐 Span。 */
        public RichAlignRightSpan() {
            super(Layout.Alignment.ALIGN_OPPOSITE);
        }
    }

    private static int dpToPx(float dp) {
        float density = 2.5f;
        try {
            DisplayMetrics dm = Resources.getSystem().getDisplayMetrics();
            if (dm != null && dm.density > 0f) {
                density = dm.density;
            }
        } catch (Throwable ignored) {
        }
        return Math.max(1, Math.round(dp * density));
    }

    /** 表示单个闭开字符区间 {@code [start, end)} 的轻量内部值对象。 */
    private static final class SpanRange {
        int start;
        int end;

        SpanRange(int start, int end) {
            this.start = start;
            this.end = end;
        }
    }

    /**
     * 判断样式类型是否为互斥块级段落样式（H1 / H2 / H3 / QT）。
     *
     * @param type 样式类型标识
     * @return 若为 {@code H1}/{@code H2}/{@code H3}/{@code QT} 返回 {@code true}
     */
    public static boolean isBlockStyleType(String type) {
        return TYPE_HEADING.equals(type)
                || TYPE_SUBHEADING.equals(type)
                || TYPE_SMALL_HEADING.equals(type)
                || TYPE_QUOTE.equals(type);
    }

    /**
     * 判断样式类型是否为整行级段落样式（兼容别名，等价于 {@link #isBlockStyleType(String)}）。
     *
     * @param type 样式类型标识
     * @return 若为块级段落样式则返回 {@code true}
     */
    public static boolean isBlockHeadingType(String type) {
        return isBlockStyleType(type);
    }

    /**
     * 判断样式类型是否为段落对齐类型（居中 AC 或右对齐 AR）。
     *
     * @param type 样式类型标识
     * @return 若为 {@link #TYPE_ALIGN_CENTER} 或 {@link #TYPE_ALIGN_RIGHT} 返回 {@code true}
     */
    public static boolean isAlignmentType(String type) {
        return TYPE_ALIGN_CENTER.equals(type) || TYPE_ALIGN_RIGHT.equals(type);
    }

    /**
     * 判断样式类型是否为整行作用域 Span（块级段落样式或段落对齐样式）。
     *
     * @param type 样式类型标识
     * @return 若按整行绑定（使用 {@link Spanned#SPAN_EXCLUSIVE_EXCLUSIVE}）返回 {@code true}
     */
    public static boolean isBlockSpanType(String type) {
        return isBlockStyleType(type) || isAlignmentType(type);
    }

    /**
     * 将 {@link Spanned} 文本中的所有富文本标记 Span 序列化为紧凑的 JSON 数组字符串（供持久化至数据库）。
     * <p>
     * 序列化前会过滤 {@link Spanned#SPAN_COMPOSING} 组合态临时 Span 与零长度/越界 Span，
     * 并对同类型重叠或相邻的区间进行合并压缩。
     *
     * @param text 待序列化的富文本对象，允许为 {@code null} 或空串
     * @return 形如 {@code [{"s":0,"e":5,"t":"B"}]} 的 JSON 字符串；无任何有效富文本 Span 时返回空串 {@code ""}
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
                // 严禁把输入法组合态 SPAN_COMPOSING 写入持久化 JSON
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

            // 合并同类型重叠与相邻区间，减小数据库字段体积并避免重复叠加绘制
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
     * 先清空既有富文本标记 Span，再解析 {@code json} 字符串并把对应样式还原到 {@link Spannable} 上。
     * <p>
     * 具备边界防护：自动钳位越界索引、跳过无效区间、忽略未知样式类型或损坏的 JSON 数据。
     *
     * @param text 目标可加样式文本对象，为 {@code null} 时安全返回
     * @param json 由 {@link #serializeSpans(Spanned)} 生成的 JSON 数组字符串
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
                // 块级段落样式与对齐样式一律采用两端排他（严禁 SPAN_PARAGRAPH，避免边界崩溃与回车延伸），
                // 行内样式采用右闭合（允许光标在末尾继续输入）
                int flags = isBlockSpanType(type)
                        ? Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        : Spanned.SPAN_EXCLUSIVE_INCLUSIVE;
                text.setSpan(span, start, end, flags);
            }
        } catch (JSONException e) {
            Log.w(TAG, "Ignoring malformed style_spans JSON", e);
        }
    }

    /**
     * 移除文本中所有 {@link RichTextSpanHelper} 管理的专属标记 Span，
     * 绝不触碰输入法组合态 Span 或 {@link TodoHelper} 待办 Span。
     *
     * @param text 目标可加样式文本对象，为 {@code null} 时安全返回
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
     * 清除指定选区或当前光标所在行的全部富文本格式。
     * <ul>
     *   <li>若存在非折叠选区（{@code selStart != selEnd}），移除选区内所有行内富文本 Span（B/I/U/S/HL），
     *       并移除所涉及整行的标题 Span（H1/H2）；</li>
     *   <li>若光标处于折叠态（{@code selStart == selEnd}），移除当前行的标题 Span（H1/H2），
     *       并在光标处截断所有行内样式的向后延续，确保继续输入时为纯净正文。</li>
     * </ul>
     * 绝不触碰输入法 {@link Spanned#SPAN_COMPOSING} Span 或 {@link TodoHelper} 待办删除线 Span。
     *
     * @param editable 目标可编辑文本对象
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     */
    public static void clearFormattingInSelectionOrLine(Editable editable, int selStart, int selEnd) {
        if (editable == null) {
            return;
        }
        int len = editable.length();
        int start = Math.max(0, Math.min(Math.min(selStart, selEnd), len));
        int end = Math.max(0, Math.min(Math.max(selStart, selEnd), len));

        // 无论选区是否折叠，均清除所涉及整行的块级段落样式（H1/H2/H3/QT）与对齐样式（AC/AR）
        clearHeadingOnLines(editable, start, end);
        clearAlignmentOnLines(editable, start, end);

        if (start < end) {
            for (int i = 0; i < INLINE_TYPES.length; i++) {
                stripInlineStyleFromRange(editable, start, end, INLINE_TYPES[i]);
            }
        } else {
            for (int i = 0; i < INLINE_TYPES.length; i++) {
                stopContinuingSpanAtCursor(editable, start, INLINE_TYPES[i]);
            }
        }
    }

    /**
     * 判断指定块级段落样式（H1/H2/H3/QT）或对齐样式（AC/AR）是否覆盖当前选区/光标所在的整行区间。
     *
     * @param text     待检测的富文本字符序列
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     * @param type     块级或对齐样式类型常量
     * @return 若对应 Span 完整覆盖该整行区间则返回 {@code true}
     */
    public static boolean isBlockStyleOnLine(Spanned text, int selStart, int selEnd, String type) {
        if (text == null || !isBlockSpanType(type)) {
            return false;
        }
        Class<?> spanClass = getSpanClassForType(type);
        if (spanClass == null) {
            return false;
        }
        int len = text.length();
        int start = Math.max(0, Math.min(Math.min(selStart, selEnd), len));
        int end = Math.max(0, Math.min(Math.max(selStart, selEnd), len));
        int[] bounds = findLineBoundsForSelection(text, start, end);
        if (bounds[0] >= bounds[1]) {
            return false;
        }
        return isBlockRangeCoveredByLines(text, bounds[0], bounds[1], spanClass);
    }

    /**
     * 逐行检查 {@code [blockStart, blockEnd)} 区间内所有非空行是否均被指定块级 Span 覆盖，
     * 自动跳过行间 {@code '\n'} 换行符间隙，避免跨多行选区被误判为未覆盖。
     *
     * @param text       源富文本字符序列
     * @param blockStart 首行起点
     * @param blockEnd   末行终点（不含末尾换行符）
     * @param spanClass  目标块级标记 Span 类
     * @return 区间内至少存在一行非空文本且所有非空行均被覆盖时返回 {@code true}
     */
    private static boolean isBlockRangeCoveredByLines(Spanned text, int blockStart, int blockEnd,
                                                      Class<?> spanClass) {
        if (blockStart >= blockEnd) {
            return false;
        }
        boolean foundNonEmptyLine = false;
        int cursor = blockStart;
        while (cursor <= blockEnd) {
            int lineEnd = cursor;
            while (lineEnd < blockEnd && text.charAt(lineEnd) != '\n') {
                lineEnd++;
            }
            if (lineEnd > cursor) {
                foundNonEmptyLine = true;
                if (!isRangeCovered(text, cursor, lineEnd, spanClass)) {
                    return false;
                }
            }
            if (lineEnd >= blockEnd) {
                break;
            }
            cursor = lineEnd + 1;
        }
        return foundNonEmptyLine;
    }

    /**
     * 判断单个光标位置处指定富文本样式是否处于激活状态（{@link #isStyleActive} 的单点便捷重载）。
     *
     * @param text  待检测的富文本字符序列
     * @param index 光标字符索引
     * @param type  样式类型常量
     * @return 若样式处于激活状态则返回 {@code true}
     */
    public static boolean hasStyleAt(Spanned text, int index, String type) {
        return isStyleActive(text, index, index, type);
    }

    /**
     * 判断指定样式类型在当前选区或折叠光标位置是否处于激活状态。
     * <p>
     * 对块级段落样式（H1/H2/H3/QT）与对齐样式（AC/AR）会扩展检查所涉及的整行区间；
     * 对折叠光标位置下的行内样式，仅当光标位于 Span 内部或紧邻 {@code SPAN_*_INCLUSIVE} 右边界时视为激活。
     *
     * @param text     待检测的富文本字符序列
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点（允许与 {@code selStart} 倒置，内部自动归一化）
     * @param type     样式类型常量（{@link #TYPE_BOLD} 等）
     * @return 若样式在目标范围完整覆盖或当前输入点处于延续态则返回 {@code true}，否则返回 {@code false}
     */
    public static boolean isStyleActive(Spanned text, int selStart, int selEnd, String type) {
        if (text == null || type == null) {
            return false;
        }
        if (isBlockSpanType(type)) {
            return isBlockStyleOnLine(text, selStart, selEnd, type);
        }
        Class<?> spanClass = getSpanClassForType(type);
        if (spanClass == null) {
            return false;
        }
        int len = text.length();
        int start = Math.max(0, Math.min(Math.min(selStart, selEnd), len));
        int end = Math.max(0, Math.min(Math.max(selStart, selEnd), len));

        if (start == end) {
            if (start <= 0) {
                return false;
            }
            int queryStart = Math.max(0, start - 1);
            int queryEnd = Math.min(len, start + 1);
            Object[] spans = text.getSpans(queryStart, queryEnd, spanClass);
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
     * 对选区或光标位置切换指定富文本样式（支持所有 7 种样式类型，若为 H1/H2 则委托给整行处理）。
     * <p>
     * 选区已完整覆盖该样式时执行拆分剥离；未完整覆盖时自动合并重叠/相邻区间并施加统一样式。
     * 折叠光标状态下若当前正处于该样式延续中则截断延续并返回 {@code false}，否则返回 {@code true} 供调用方记录待输入态。
     *
     * @param editable 目标可编辑文本对象
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     * @param type     样式类型常量（{@code B}/{@code I}/{@code U}/{@code S}/{@code HL}/{@code H1}/{@code H2}）
     * @return 切换操作完成后该样式是否处于激活状态
     */
    public static boolean toggleInlineStyle(Editable editable, int selStart, int selEnd, String type) {
        if (editable == null || type == null) {
            return false;
        }
        if (isBlockStyleType(type)) {
            return toggleBlockStyle(editable, selStart, selEnd, type);
        }
        if (isAlignmentType(type)) {
            return toggleAlignStyle(editable, selStart, selEnd, type);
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
            // 施加样式：把与 [start, end] 相交或相邻的同类型 Span 合并为一个规范区间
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
     * 对与选区 {@code [selStart, selEnd]} 相交的所有整行切换 {@link RichHeadingSpan} 一级标题样式。
     * <p>
     * 与二级副标题（H2）严格互斥：启用 H1 时会自动剥离同行的 H2 Span。
     *
     * @param editable 目标可编辑文本对象
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     * @return 切换后目标行是否启用了一级标题样式（空行返回 {@code false}）
     */
    public static boolean toggleHeadingOnLines(Editable editable, int selStart, int selEnd) {
        return toggleBlockStyle(editable, selStart, selEnd, TYPE_HEADING);
    }

    /**
     * 对与选区 {@code [selStart, selEnd]} 相交的所有整行切换 {@link RichSubheadingSpan} 二级副标题样式。
     * <p>
     * 与 H1/H3/QT 严格互斥。
     *
     * @param editable 目标可编辑文本对象
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     * @return 切换后目标行是否启用了二级副标题样式（空行返回 {@code false}）
     */
    public static boolean toggleSubheadingOnLines(Editable editable, int selStart, int selEnd) {
        return toggleBlockStyle(editable, selStart, selEnd, TYPE_SUBHEADING);
    }

    /**
     * 对与选区 {@code [selStart, selEnd]} 相交的所有整行切换 {@link RichSmallHeadingSpan} 三级小标题样式。
     *
     * @param editable 目标可编辑文本对象
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     * @return 切换后目标行是否启用了三级小标题样式（空行返回 {@code false}）
     */
    public static boolean toggleSmallHeadingOnLines(Editable editable, int selStart, int selEnd) {
        return toggleBlockStyle(editable, selStart, selEnd, TYPE_SMALL_HEADING);
    }

    /**
     * 对与选区 {@code [selStart, selEnd]} 相交的所有整行切换 {@link RichQuoteSpan} 注释块样式。
     *
     * @param editable 目标可编辑文本对象
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     * @return 切换后目标行是否启用了注释块样式（空行返回 {@code false}）
     */
    public static boolean toggleQuoteOnLines(Editable editable, int selStart, int selEnd) {
        return toggleBlockStyle(editable, selStart, selEnd, TYPE_QUOTE);
    }

    /**
     * 对与选区 {@code [selStart, selEnd]} 相交的整行切换互斥块级样式（{@code H1}/{@code H2}/{@code H3}/{@code QT}）。
     * <p>
     * 若目标行已完整覆盖该样式则取消（恢复正文）；否则清除其他三种互斥块级样式并绑定目标 Span
     * （统一采用 {@link Spanned#SPAN_EXCLUSIVE_EXCLUSIVE}）。
     *
     * @param editable   目标可编辑文本对象
     * @param selStart   选区起点（或光标位置）
     * @param selEnd     选区终点
     * @param targetType 目标块级样式类型（{@code H1}/{@code H2}/{@code H3}/{@code QT}）
     * @return 切换后目标行是否处于该样式激活态（空行返回 {@code false}）
     */
    public static boolean toggleBlockStyle(Editable editable, int selStart,
                                           int selEnd, String targetType) {
        if (editable == null || !isBlockStyleType(targetType)) {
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

        Class<?> targetClass = getSpanClassForType(targetType);
        boolean covered = isBlockRangeCoveredByLines(editable, lineStart, lineEnd, targetClass);
        if (covered) {
            stripBlockHeadingSpanInRange(editable, lineStart, lineEnd, targetType);
            return false;
        } else {
            for (int i = 0; i < BLOCK_STYLE_TYPES.length; i++) {
                String other = BLOCK_STYLE_TYPES[i];
                if (!other.equals(targetType)) {
                    stripBlockHeadingSpanInRange(editable, lineStart, lineEnd, other);
                }
            }
            applyNormalizedBlockHeadingSpan(editable, lineStart, lineEnd, targetType);
            return true;
        }
    }

    /**
     * 对与选区 {@code [selStart, selEnd]} 相交的整行切换段落对齐方式（{@code AC} 居中 / {@code AR} 右对齐 / {@code null} 左对齐）。
     * <p>
     * 居中与右对齐严格互斥；传入 {@code null} 或空串时同时清除 {@code AC}/{@code AR} 恢复默认左对齐；
     * 一律使用 {@link Spanned#SPAN_EXCLUSIVE_EXCLUSIVE} 绑定到完整行区间 {@code [lineStart, lineEnd]}。
     *
     * @param editable  目标可编辑文本对象
     * @param selStart  选区起点（或光标位置）
     * @param selEnd    选区终点
     * @param alignType 目标对齐类型（{@link #TYPE_ALIGN_CENTER}、{@link #TYPE_ALIGN_RIGHT} 或 {@code null} 表示左对齐）
     * @return 切换后目标对齐样式是否激活（左对齐恒返回 {@code false}）
     */
    public static boolean toggleAlignStyle(Editable editable, int selStart,
                                           int selEnd, String alignType) {
        if (editable == null) {
            return false;
        }
        if (alignType == null || alignType.length() == 0) {
            clearAlignmentOnLines(editable, selStart, selEnd);
            return false;
        }
        if (!isAlignmentType(alignType)) {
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

        Class<?> targetClass = getSpanClassForType(alignType);
        boolean covered = isBlockRangeCoveredByLines(editable, lineStart, lineEnd, targetClass);
        if (covered) {
            stripBlockHeadingSpanInRange(editable, lineStart, lineEnd, alignType);
            return false;
        } else {
            String opposite = TYPE_ALIGN_CENTER.equals(alignType) ? TYPE_ALIGN_RIGHT : TYPE_ALIGN_CENTER;
            stripBlockHeadingSpanInRange(editable, lineStart, lineEnd, opposite);
            applyNormalizedBlockHeadingSpan(editable, lineStart, lineEnd, alignType);
            return true;
        }
    }

    /**
     * 清除与选区 {@code [selStart, selEnd]} 相交的所有整行的块级段落样式（H1 / H2 / H3 / QT，恢复正文）。
     *
     * @param editable 目标可编辑文本对象
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     */
    public static void clearHeadingOnLines(Editable editable, int selStart, int selEnd) {
        if (editable == null) {
            return;
        }
        int len = editable.length();
        int start = Math.max(0, Math.min(Math.min(selStart, selEnd), len));
        int end = Math.max(0, Math.min(Math.max(selStart, selEnd), len));
        int[] bounds = findLineBoundsForSelection(editable, start, end);
        if (bounds[0] >= bounds[1]) {
            return;
        }
        for (int i = 0; i < BLOCK_STYLE_TYPES.length; i++) {
            stripBlockHeadingSpanInRange(editable, bounds[0], bounds[1], BLOCK_STYLE_TYPES[i]);
        }
    }

    /**
     * 清除与选区 {@code [selStart, selEnd]} 相交的所有整行的对齐样式（AC / AR，恢复默认左对齐）。
     *
     * @param editable 目标可编辑文本对象
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     */
    public static void clearAlignmentOnLines(Editable editable, int selStart, int selEnd) {
        if (editable == null) {
            return;
        }
        int len = editable.length();
        int start = Math.max(0, Math.min(Math.min(selStart, selEnd), len));
        int end = Math.max(0, Math.min(Math.max(selStart, selEnd), len));
        int[] bounds = findLineBoundsForSelection(editable, start, end);
        if (bounds[0] >= bounds[1]) {
            return;
        }
        for (int i = 0; i < ALIGN_TYPES.length; i++) {
            stripBlockHeadingSpanInRange(editable, bounds[0], bounds[1], ALIGN_TYPES[i]);
        }
    }

    /**
     * 从区间 {@code [lineStart, lineEnd)} 精确剥离指定类型的整行标题 Span，并保留区间外侧的剩余段。
     */
    private static void stripBlockHeadingSpanInRange(Editable editable, int lineStart,
                                                     int lineEnd, String headingType) {
        Class<?> spanClass = getSpanClassForType(headingType);
        if (spanClass == null) {
            return;
        }
        Object[] existing = editable.getSpans(lineStart, lineEnd, spanClass);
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
            if (e <= lineStart || s >= lineEnd) {
                continue;
            }
            editable.removeSpan(span);
            if (s < lineStart) {
                editable.setSpan(createSpanForType(headingType), s, lineStart,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (e > lineEnd) {
                editable.setSpan(createSpanForType(headingType), lineEnd, e,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }

    /**
     * 判断与选区 {@code [selStart, selEnd]} 相交的文本行是否为空行。
     *
     * @param text     完整字符序列
     * @param selStart 选区起点（或光标位置）
     * @param selEnd   选区终点
     * @return 若对应行起止索引相等（为空行）或 {@code text} 为 {@code null} 则返回 {@code true}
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
     * 抓取与 {@code [start, end)} 重叠的所有非组合态 {@code Rich*Span} 类型集合。
     * <p>
     * 专用于输入法调用 {@code Editable.replace()} 替换字符前拍摄样式快照，防止
     * {@code SPAN_EXCLUSIVE_INCLUSIVE} 在替换瞬间坍缩为零长度 {@code [end, end)} 而丢失格式。
     *
     * @param text  待检测的富文本序列
     * @param start 即将被替换区间的起始索引
     * @param end   即将被替换区间的结束索引
     * @return 命中该区间的样式类型标识集合（永不为 {@code null}）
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
     * 从区间 {@code [start, end)} 中剥离指定的行内样式 {@code type}，
     * 并将跨越该区间边界的原 Span 精确拆分为左剩余段（{@link Spanned#SPAN_EXCLUSIVE_EXCLUSIVE}）
     * 与右剩余段（{@link Spanned#SPAN_EXCLUSIVE_INCLUSIVE}）。
     *
     * @param editable 目标可编辑文本对象
     * @param start    剥离区间的起始索引
     * @param end      剥离区间的结束索引
     * @param type     行内样式类型（不处理块级标题 H1/H2）
     */
    public static void stripInlineStyleFromRange(Editable editable, int start, int end, String type) {
        if (editable == null || type == null || isBlockSpanType(type)) {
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
            // 左侧剩余段采用两端排他，避免在剥离边界继续输入时重新粘连旧样式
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
     * 截断跨越指定换行符 {@code newlinePos} 的任何标题 Span（同时处理 H1 与 H2），
     * 确保标题样式严格停留在换行符之前而不会跨行蔓延。
     *
     * @param editable   目标可编辑文本对象
     * @param newlinePos 换行符 {@code '\n'} 所在字符索引
     */
    public static void stopHeadingAtNewline(Editable editable, int newlinePos) {
        for (int i = 0; i < BLOCK_STYLE_TYPES.length; i++) {
            stopBlockHeadingAtNewline(editable, newlinePos, BLOCK_STYLE_TYPES[i]);
        }
        for (int i = 0; i < ALIGN_TYPES.length; i++) {
            stopBlockHeadingAtNewline(editable, newlinePos, ALIGN_TYPES[i]);
        }
    }

    /**
     * 截断跨越换行符的单个块级标题类型 Span。
     */
    private static void stopBlockHeadingAtNewline(Editable editable, int newlinePos, String headingType) {
        if (editable == null || newlinePos < 0 || newlinePos >= editable.length()) {
            return;
        }
        Class<?> spanClass = getSpanClassForType(headingType);
        if (spanClass == null) {
            return;
        }
        Object[] spans = editable.getSpans(0, editable.length(), spanClass);
        if (spans == null) {
            return;
        }
        for (int i = 0; i < spans.length; i++) {
            Object span = spans[i];
            if ((editable.getSpanFlags(span) & Spanned.SPAN_COMPOSING) != 0) {
                continue;
            }
            int s = editable.getSpanStart(span);
            int e = editable.getSpanEnd(span);
            if (s <= newlinePos && e > newlinePos) {
                editable.removeSpan(span);
                if (s < newlinePos) {
                    editable.setSpan(createSpanForType(headingType), s, newlinePos,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }
    }

    /**
     * 在用户向某行插入文本后，若 {@code forceHeading} 为 {@code true}（如空行预激活标题或替换还原）
     * 或该行其余部分已具备 {@link RichHeadingSpan}，则将一级标题 Span 扩展覆盖至整行。
     *
     * @param editable     目标可编辑文本对象
     * @param insertStart  本次插入的起始索引
     * @param insertCount  本次插入的字符数（{@code <= 0} 或插入内容含换行符时不扩展）
     * @param forceHeading 是否强制对当前整行启用一级标题样式
     */
    public static void applyOrExtendHeadingOnEditedLine(Editable editable, int insertStart,
                                                        int insertCount, boolean forceHeading) {
        applyOrExtendBlockStyleOnEditedLine(editable, insertStart, insertCount,
                TYPE_HEADING, forceHeading);
    }

    /**
     * 在用户向某行插入文本后，若 {@code forceSubheading} 为 {@code true} 或该行其余部分已具备
     * {@link RichSubheadingSpan}，则将二级副标题 Span 扩展覆盖至整行。
     *
     * @param editable        目标可编辑文本对象
     * @param insertStart     本次插入的起始索引
     * @param insertCount     本次插入的字符数（{@code <= 0} 或插入内容含换行符时不扩展）
     * @param forceSubheading 是否强制对当前整行启用二级副标题样式
     */
    public static void applyOrExtendSubheadingOnEditedLine(Editable editable, int insertStart,
                                                           int insertCount, boolean forceSubheading) {
        applyOrExtendBlockStyleOnEditedLine(editable, insertStart, insertCount,
                TYPE_SUBHEADING, forceSubheading);
    }

    /**
     * 向当前编辑行扩展或强制应用指定的块级段落样式（{@code H1}/{@code H2}/{@code H3}/{@code QT}），
     * 并自动剥离同行中其他互斥块级样式。
     *
     * @param editable    目标可编辑文本对象
     * @param insertStart 本次插入的起始索引
     * @param insertCount 本次插入的字符数
     * @param blockType   目标块级样式类型
     * @param forceApply  是否强制应用（如空行预激活或替换还原）
     */
    public static void applyOrExtendBlockStyleOnEditedLine(Editable editable, int insertStart,
                                                           int insertCount, String blockType,
                                                           boolean forceApply) {
        if (editable == null || insertCount <= 0 || !isBlockStyleType(blockType)) {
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
        Class<?> spanClass = getSpanClassForType(blockType);
        boolean shouldApply = forceApply;
        if (!shouldApply) {
            if (safeStart > lineStart
                    && isRangeCovered(editable, lineStart, safeStart, spanClass)) {
                shouldApply = true;
            } else if (safeEnd < lineEnd
                    && isRangeCovered(editable, safeEnd, lineEnd, spanClass)) {
                shouldApply = true;
            }
        }
        if (shouldApply && !isRangeCovered(editable, lineStart, lineEnd, spanClass)) {
            for (int i = 0; i < BLOCK_STYLE_TYPES.length; i++) {
                String other = BLOCK_STYLE_TYPES[i];
                if (!other.equals(blockType)) {
                    stripBlockHeadingSpanInRange(editable, lineStart, lineEnd, other);
                }
            }
            applyNormalizedBlockHeadingSpan(editable, lineStart, lineEnd, blockType);
        }
    }

    /**
     * 向当前编辑行扩展或强制应用指定的段落对齐样式（{@code AC}/{@code AR}），并自动剥离互斥对齐。
     *
     * @param editable    目标可编辑文本对象
     * @param insertStart 本次插入的起始索引
     * @param insertCount 本次插入的字符数
     * @param alignType   目标对齐类型（{@code AC} 或 {@code AR}）
     * @param forceApply  是否强制应用
     */
    public static void applyOrExtendAlignmentOnEditedLine(Editable editable, int insertStart,
                                                          int insertCount, String alignType,
                                                          boolean forceApply) {
        if (editable == null || insertCount <= 0 || !isAlignmentType(alignType)) {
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
        Class<?> spanClass = getSpanClassForType(alignType);
        boolean shouldApply = forceApply;
        if (!shouldApply) {
            if (safeStart > lineStart
                    && isRangeCovered(editable, lineStart, safeStart, spanClass)) {
                shouldApply = true;
            } else if (safeEnd < lineEnd
                    && isRangeCovered(editable, safeEnd, lineEnd, spanClass)) {
                shouldApply = true;
            }
        }
        if (shouldApply && !isRangeCovered(editable, lineStart, lineEnd, spanClass)) {
            String opposite = TYPE_ALIGN_CENTER.equals(alignType) ? TYPE_ALIGN_RIGHT : TYPE_ALIGN_CENTER;
            stripBlockHeadingSpanInRange(editable, lineStart, lineEnd, opposite);
            applyNormalizedBlockHeadingSpan(editable, lineStart, lineEnd, alignType);
        }
    }

    /**
     * 将 {@code [lineStart, lineEnd]} 范围内重叠或相邻的指定标题 Span 合并为单个规范 Span。
     */
    private static void applyNormalizedBlockHeadingSpan(Editable editable, int lineStart,
                                                        int lineEnd, String headingType) {
        Class<?> spanClass = getSpanClassForType(headingType);
        if (spanClass == null) {
            return;
        }
        Object[] existing = editable.getSpans(lineStart, lineEnd, spanClass);
        int mergedStart = lineStart;
        int mergedEnd = lineEnd;
        if (existing != null) {
            for (int i = 0; i < existing.length; i++) {
                Object span = existing[i];
                if ((editable.getSpanFlags(span) & Spanned.SPAN_COMPOSING) != 0) {
                    continue;
                }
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
        editable.setSpan(createSpanForType(headingType), mergedStart, mergedEnd,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    /**
     * 在折叠光标位置 {@code cursorPos} 处截断指定行内样式的继续扩展能力。
     * <p>
     * 若光标位于 Span 右端点，将其标志从 {@code SPAN_EXCLUSIVE_INCLUSIVE} 改为 {@code SPAN_EXCLUSIVE_EXCLUSIVE}；
     * 若光标位于 Span 中部，则拆分为左段（排他）与右段（右包含）。
     *
     * @param editable  目标可编辑文本对象
     * @param cursorPos 当前折叠光标索引
     * @param type      需要停止延续的行内样式类型（不处理块级标题 H1/H2）
     */
    public static void stopContinuingSpanAtCursor(Editable editable, int cursorPos, String type) {
        if (editable == null || type == null || isBlockSpanType(type)) {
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
     * 将折叠光标下预先开启的待输入样式集合施加到新插入字符区间 {@code [start, start + count)}，
     * 并自动与相邻或重叠的同类 Span 合并。
     *
     * @param editable    目标可编辑文本对象
     * @param start       新插入文本的起始索引
     * @param count       新插入文本的字符长度（{@code <= 0} 时安全忽略）
     * @param activeTypes 需要施加的样式类型集合（会跳过块级标题 H1/H2）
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
            if (isBlockSpanType(type)) {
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

    /**
     * 根据样式类型标识返回对应的专属标记 Span {@link Class}。
     *
     * @param type 样式类型常量
     * @return 对应的 {@code Rich*Span} 类对象；未知类型返回 {@code null}
     */
    private static Class<?> getSpanClassForType(String type) {
        if (TYPE_BOLD.equals(type)) {
            return RichBoldSpan.class;
        } else if (TYPE_ITALIC.equals(type)) {
            return RichItalicSpan.class;
        } else if (TYPE_UNDERLINE.equals(type)) {
            return RichUnderlineSpan.class;
        } else if (TYPE_STRIKETHROUGH.equals(type)) {
            return RichStrikethroughSpan.class;
        } else if (TYPE_HIGHLIGHT.equals(type)) {
            return RichHighlightSpan.class;
        } else if (TYPE_HEADING.equals(type)) {
            return RichHeadingSpan.class;
        } else if (TYPE_SUBHEADING.equals(type)) {
            return RichSubheadingSpan.class;
        } else if (TYPE_SMALL_HEADING.equals(type)) {
            return RichSmallHeadingSpan.class;
        } else if (TYPE_QUOTE.equals(type)) {
            return RichQuoteSpan.class;
        } else if (TYPE_ALIGN_CENTER.equals(type)) {
            return RichAlignCenterSpan.class;
        } else if (TYPE_ALIGN_RIGHT.equals(type)) {
            return RichAlignRightSpan.class;
        }
        return null;
    }

    /**
     * 根据样式类型标识实例化一个新的专属标记 Span 对象。
     *
     * @param type 样式类型常量
     * @return 新建的 {@code Rich*Span} 实例；未知类型返回 {@code null}
     */
    private static Object createSpanForType(String type) {
        if (TYPE_BOLD.equals(type)) {
            return new RichBoldSpan();
        } else if (TYPE_ITALIC.equals(type)) {
            return new RichItalicSpan();
        } else if (TYPE_UNDERLINE.equals(type)) {
            return new RichUnderlineSpan();
        } else if (TYPE_STRIKETHROUGH.equals(type)) {
            return new RichStrikethroughSpan();
        } else if (TYPE_HIGHLIGHT.equals(type)) {
            return new RichHighlightSpan();
        } else if (TYPE_HEADING.equals(type)) {
            return new RichHeadingSpan();
        } else if (TYPE_SUBHEADING.equals(type)) {
            return new RichSubheadingSpan();
        } else if (TYPE_SMALL_HEADING.equals(type)) {
            return new RichSmallHeadingSpan();
        } else if (TYPE_QUOTE.equals(type)) {
            return new RichQuoteSpan();
        } else if (TYPE_ALIGN_CENTER.equals(type)) {
            return new RichAlignCenterSpan();
        } else if (TYPE_ALIGN_RIGHT.equals(type)) {
            return new RichAlignRightSpan();
        }
        return null;
    }

    /**
     * 判断 Span 标志位是否允许在其结束端点处继续向后扩展新输入字符。
     *
     * @param flags {@link Spanned#getSpanFlags(Object)} 返回的标志位
     * @return 若为 {@code SPAN_EXCLUSIVE_INCLUSIVE} 或 {@code SPAN_INCLUSIVE_INCLUSIVE} 返回 {@code true}
     */
    private static boolean isEndInclusive(int flags) {
        int mode = flags & Spanned.SPAN_POINT_MARK_MASK;
        return mode == Spanned.SPAN_EXCLUSIVE_INCLUSIVE || mode == Spanned.SPAN_INCLUSIVE_INCLUSIVE;
    }

    /**
     * 检测给定区间 {@code [start, end)} 是否被指定类型的非组合态 Span 连续完整覆盖。
     *
     * @param text      源富文本序列
     * @param start     区间起点
     * @param end       区间终点
     * @param spanClass 目标标记 Span 类型
     * @return 合并重叠区间后若恰好覆盖整个 {@code [start, end)} 返回 {@code true}
     */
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

    /**
     * 将非空的字符区间列表按起点排序并合并所有重叠或首尾相接的区间。
     *
     * @param ranges 待合并的区间列表（调用方需保证非空）
     * @return 排序且互不相交的合并后区间列表
     */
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

    /**
     * 计算覆盖选区 {@code [start, end]} 所涉及的整行起止边界 {@code [lineStart, lineEnd]}。
     * <p>
     * 当选区末尾恰好包含换行符 {@code '\n'} 时，终点回退一格以避免误把下一空行纳入当前行范围。
     *
     * @param text  完整字符序列
     * @param start 选区起点
     * @param end   选区终点
     * @return 长度为 2 的数组：{@code [0]} 为首行起点，{@code [1]} 为末行终点（不含换行符）
     */
    private static int[] findLineBoundsForSelection(CharSequence text, int start, int end) {
        int len = text.length();
        int lineStart = start;
        while (lineStart > 0 && text.charAt(lineStart - 1) != '\n') {
            lineStart--;
        }
        int effectiveEnd = (end > start && end > 0 && text.charAt(end - 1) == '\n') ? (end - 1) : end;
        int lineEnd = effectiveEnd;
        while (lineEnd < len && text.charAt(lineEnd) != '\n') {
            lineEnd++;
        }
        return new int[] { lineStart, lineEnd };
    }
}
