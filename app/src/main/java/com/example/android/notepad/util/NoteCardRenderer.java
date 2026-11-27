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

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.Log;

import com.example.android.notepad.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 仿锤子便签风格的离屏长图卡片渲染器。
 * <p>
 * 负责将便签标题、分类、结构化标签、富文本样式正文、已完成待办删除线与纸张背景色
 * 离屏绘制为杂志排版风格的 PNG 长图，并写入应用缓存供 {@link NoteShareHelper} 分享。
 * 内置 8000px 最大高度保护与 {@code ARGB_8888 -> RGB_565} OOM 自动降级机制。
 * <p>
 * 主要协作模块：{@link CardColorHelper}、{@link TagHelper}、
 * {@link RichTextSpanHelper}、{@link TodoHelper}、{@link NoteShareHelper}。
 */
public final class NoteCardRenderer {

    /** 日志输出标签。 */
    private static final String TAG = "NoteCardRenderer";

    /** 导出长图的固定宽度（像素）。 */
    public static final int EXPORT_WIDTH = 720;

    /** 导出长图的最大安全高度上限（像素），防止超长文本触发内存溢出。 */
    public static final int MAX_HEIGHT = 8000;

    /** 卡片内容区左右内边距（像素）。 */
    private static final int HORIZONTAL_PADDING = 48;

    /** 卡片内容区上下内边距（像素）。 */
    private static final int VERTICAL_PADDING = 48;

    /** 纯静态工具类禁止实例化。 */
    private NoteCardRenderer() {}

    /**
     * 将基础便签数据渲染为高质量长图 {@link Bitmap}（不含标签与富文本样式）。
     *
     * @param context 用于获取资源字符串与颜色的上下文
     * @param title 便签标题
     * @param body 便签正文
     * @param category 便签分类名称
     * @param color 信纸背景色值（ARGB 整型）
     * @param modifiedTime 最后修改时间戳（毫秒）
     * @return 渲染完成的 {@link Bitmap}；若极端内存不足降级后仍失败则返回 {@code null}
     */
    public static Bitmap renderCard(Context context, String title, String body,
                                    String category, int color, long modifiedTime) {
        return renderCard(context, title, body, category, color, modifiedTime, "", "");
    }

    /**
     * 将包含结构化标签与所见即所得（WYSIWYG）富文本样式的便签渲染为长图 {@link Bitmap}。
     *
     * @param context 用于获取资源字符串与颜色的上下文
     * @param title 便签标题
     * @param body 便签正文
     * @param category 便签分类名称
     * @param color 信纸背景色值（ARGB 整型）
     * @param modifiedTime 最后修改时间戳（毫秒）
     * @param tagsCsv 逗号分隔的结构化标签字符串
     * @param styleSpansJson JSON 序列化的富文本 Span 数据
     * @return 渲染完成的 {@link Bitmap}；若内存溢出降级后仍失败则返回 {@code null}
     */
    public static Bitmap renderCard(Context context, String title, String body,
                                    String category, int color, long modifiedTime,
                                    String tagsCsv, String styleSpansJson) {
        return renderCardInternal(context, title, body, category, color, modifiedTime,
                tagsCsv, styleSpansJson, Bitmap.Config.ARGB_8888);
    }

    /**
     * 执行离屏排版测量与 {@link Canvas} 绘制的内部实现，支持 OOM 时递归降级为 {@link Bitmap.Config#RGB_565}。
     *
     * @param context 上下文对象
     * @param title 便签标题
     * @param body 便签正文
     * @param category 分类名称
     * @param color 信纸背景色值
     * @param modifiedTime 修改时间戳
     * @param tagsCsv 标签 CSV 字符串
     * @param styleSpansJson 富文本 Span JSON 字符串
     * @param config 目标位图色彩配置（首次为 {@code ARGB_8888}，OOM 时降级为 {@code RGB_565}）
     * @return 绘制完成的位图；若在 {@code RGB_565} 下仍 OOM 则返回 {@code null}
     */
    private static Bitmap renderCardInternal(Context context, String title, String body,
                                             String category, int color, long modifiedTime,
                                             String tagsCsv, String styleSpansJson,
                                             Bitmap.Config config) {
        int contentWidth = EXPORT_WIDTH - (HORIZONTAL_PADDING * 2);

        // 1. 初始化标题、元信息、正文、分割线、卡片底色/边框及品牌栏画笔
        TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(0xFF1A1A1A);
        titlePaint.setTextSize(32f);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        TextPaint metaPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        metaPaint.setColor(0xFF999EA8);
        metaPaint.setTextSize(20f);

        TextPaint bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(0xFF555B66);
        bodyPaint.setTextSize(24f);

        CardColorHelper.CardTheme theme = CardColorHelper.getTheme(color);

        Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dividerPaint.setColor(theme.strokeColor);
        dividerPaint.setStrokeWidth(2f);

        Paint cardBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardBgPaint.setColor(theme.fillColor);

        Paint accentBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        accentBarPaint.setColor(theme.accentColor);

        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(2.5f);
        strokePaint.setColor(theme.strokeColor);

        Paint brandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        brandPaint.setColor(theme.badgeTextColor);
        brandPaint.setTextSize(18f);
        brandPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        // 2. 构建标题 StaticLayout（空标题回退为默认名称）
        String displayTitle = (title != null && title.trim().length() > 0)
                ? title
                : context.getString(R.string.live_folder_name);
        StaticLayout titleLayout = new StaticLayout(
                displayTitle,
                titlePaint,
                contentWidth,
                Layout.Alignment.ALIGN_NORMAL,
                1.2f,
                0f,
                false
        );

        // 3. 构建带富文本样式与待办完成态删除线的正文布局，以及最多 5 个展示标签
        SpannableStringBuilder bodySpannable = formatBodySpannable(context, body, styleSpansJson);
        StaticLayout bodyLayout = new StaticLayout(
                bodySpannable,
                bodyPaint,
                contentWidth,
                Layout.Alignment.ALIGN_NORMAL,
                1.35f,
                4f,
                false
        );

        String formattedTags = TagHelper.formatTagsForDisplay(tagsCsv, 5);
        int tagLineHeight = (formattedTags.length() > 0) ? 28 : 0;

        // 4. 测量总高度并应用 MAX_HEIGHT 截断保护
        int headerHeight = 40;
        int titleHeight = titleLayout.getHeight();
        int metaHeight = 36 + tagLineHeight;
        int divider1Height = 24;
        int bodyHeight = bodyLayout.getHeight();
        int divider2Height = 24;
        int footerHeight = 44;

        int totalHeight = VERTICAL_PADDING + headerHeight + titleHeight
                + metaHeight + divider1Height + bodyHeight + divider2Height
                + footerHeight + VERTICAL_PADDING;

        boolean truncated = false;
        if (totalHeight > MAX_HEIGHT) {
            totalHeight = MAX_HEIGHT;
            truncated = true;
        }

        // 5. 分配目标位图，若 ARGB_8888 发生 OOM 则自动降级为内存减半的 RGB_565
        Bitmap bitmap;
        try {
            bitmap = Bitmap.createBitmap(EXPORT_WIDTH, totalHeight, config);
        } catch (OutOfMemoryError oom) {
            Log.w(TAG, "OOM in ARGB_8888, falling back to RGB_565", oom);
            if (config != Bitmap.Config.RGB_565) {
                return renderCardInternal(context, title, body, category, color, modifiedTime,
                        tagsCsv, styleSpansJson, Bitmap.Config.RGB_565);
            }
            return null;
        }

        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(0xFFF7F7F8);

        // 6. 绘制圆角纸感卡片底色、顶部强调色条与精致细描边
        RectF cardRect = new RectF(16f, 16f, EXPORT_WIDTH - 16f, totalHeight - 16f);
        canvas.drawRoundRect(cardRect, 24f, 24f, cardBgPaint);

        Path cardClipPath = new Path();
        cardClipPath.addRoundRect(cardRect, 24f, 24f, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(cardClipPath);
        canvas.drawRect(cardRect.left, cardRect.top, cardRect.right, cardRect.top + 8f, accentBarPaint);
        canvas.restore();

        canvas.drawRoundRect(cardRect, 24f, 24f, strokePaint);

        // 7. 自上而下依次绘制品牌头、标题、元信息/标签、分割线、正文及页脚字数戳
        float currentY = VERTICAL_PADDING + 8f;

        // 顶部品牌标识
        canvas.drawText(context.getString(R.string.card_brand_header),
                HORIZONTAL_PADDING, currentY + 16f, brandPaint);
        currentY += headerHeight;

        // 标题区域
        canvas.save();
        canvas.translate(HORIZONTAL_PADDING, currentY);
        titleLayout.draw(canvas);
        canvas.restore();
        currentY += titleHeight + 12f;

        // 元信息行（分类、时间与可选标签行）
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault());
        String dateStr = (modifiedTime > 0) ? sdf.format(new Date(modifiedTime)) : "";
        String metaText;
        if (category != null && category.trim().length() > 0) {
            metaText = (dateStr.length() > 0)
                    ? ("#" + category.trim() + "  ·  " + dateStr)
                    : ("#" + category.trim());
        } else {
            metaText = dateStr;
        }
        canvas.drawText(metaText, HORIZONTAL_PADDING, currentY + 18f, metaPaint);
        if (formattedTags.length() > 0) {
            TextPaint tagPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            tagPaint.setColor(theme.badgeTextColor);
            tagPaint.setTextSize(18f);
            canvas.drawText(formattedTags, HORIZONTAL_PADDING, currentY + 46f, tagPaint);
        }
        currentY += metaHeight;

        // 上分割线
        canvas.drawLine(HORIZONTAL_PADDING, currentY, EXPORT_WIDTH - HORIZONTAL_PADDING, currentY, dividerPaint);
        currentY += divider1Height;

        // 正文区域（超长时按可用高度裁剪，确保底部页脚完整可见）
        canvas.save();
        canvas.translate(HORIZONTAL_PADDING, currentY);
        if (truncated) {
            canvas.clipRect(0, 0, contentWidth, totalHeight - currentY - footerHeight - divider2Height - VERTICAL_PADDING);
        }
        bodyLayout.draw(canvas);
        canvas.restore();
        currentY += (truncated ? (totalHeight - currentY - footerHeight - divider2Height - VERTICAL_PADDING) : bodyHeight);

        // 下分割线
        currentY += 12f;
        canvas.drawLine(HORIZONTAL_PADDING, currentY, EXPORT_WIDTH - HORIZONTAL_PADDING, currentY, dividerPaint);
        currentY += divider2Height;

        // 页脚字数统计与截断提示
        int charCount = (body != null ? body.length() : 0) + displayTitle.length();
        String footerText = context.getString(R.string.card_footer_format, charCount)
                + (truncated ? context.getString(R.string.card_footer_truncated_suffix) : "");
        canvas.drawText(footerText, HORIZONTAL_PADDING, currentY + 16f, metaPaint);

        return bitmap;
    }

    /**
     * 将正文文本构造为 {@link SpannableStringBuilder}，依次还原富文本 Span 与已完成待办项（☑）删除线。
     *
     * @param context 用于获取空正文占位提示的上下文
     * @param body 便签正文原文
     * @param styleSpansJson JSON 序列化的富文本 Span 数据
     * @return 带有富文本与待办样式的可绘制文本构建器
     */
    private static SpannableStringBuilder formatBodySpannable(Context context, String body,
                                                                String styleSpansJson) {
        if (body == null || body.length() == 0) {
            return new SpannableStringBuilder(context.getString(R.string.empty_note_content));
        }
        SpannableStringBuilder ssb = new SpannableStringBuilder(body);
        RichTextSpanHelper.applySpans(ssb, styleSpansJson);
        TodoHelper.applyTodoCompletedSpans(ssb);
        return ssb;
    }

    /**
     * 将便签渲染为长图 PNG 并保存至应用缓存目录（{@code cache/shared_note_<noteId>.png}）。
     *
     * @param context 用于获取缓存目录与资源的上下文
     * @param noteId 便签主键 ID，用于生成唯一缓存文件名
     * @param title 便签标题
     * @param body 便签正文
     * @param category 分类名称
     * @param color 信纸背景色值
     * @param modifiedTime 最后修改时间戳（毫秒）
     * @return 保存成功的 PNG {@link File}；渲染或磁盘写入失败时返回 {@code null}
     */
    public static File saveNoteCardToCache(Context context, long noteId, String title,
                                           String body, String category, int color,
                                           long modifiedTime) {
        return saveNoteCardToCache(context, noteId, title, body, category, color,
                modifiedTime, "", "");
    }

    /**
     * 将包含结构化标签与富文本样式的便签渲染为长图 PNG 并保存至应用缓存目录。
     *
     * @param context 用于获取缓存目录与资源的上下文
     * @param noteId 便签主键 ID
     * @param title 便签标题
     * @param body 便签正文
     * @param category 分类名称
     * @param color 信纸背景色值
     * @param modifiedTime 最后修改时间戳（毫秒）
     * @param tagsCsv 逗号分隔的结构化标签串
     * @param styleSpansJson JSON 序列化的富文本样式 Span 数据
     * @return 保存成功的 PNG {@link File}；渲染或写入失败时返回 {@code null}（会在 {@code finally} 中回收 Bitmap）
     */
    public static File saveNoteCardToCache(Context context, long noteId, String title,
                                           String body, String category, int color,
                                           long modifiedTime, String tagsCsv,
                                           String styleSpansJson) {
        Bitmap bitmap = renderCard(context, title, body, category, color, modifiedTime,
                tagsCsv, styleSpansJson);
        if (bitmap == null) {
            return null;
        }

        File cacheDir = context.getCacheDir();
        File imageFile = new File(cacheDir, "shared_note_" + noteId + ".png");
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(imageFile);
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.flush();
            return imageFile;
        } catch (IOException e) {
            Log.e(TAG, "Failed to save long-image card to cache", e);
            return null;
        } finally {
            if (fos != null) {
                try {
                    fos.close();
                } catch (IOException ignored) {}
            }
            bitmap.recycle();
        }
    }
}
