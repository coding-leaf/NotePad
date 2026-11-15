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
 * Smartisan Notes-inspired offscreen long-image card renderer.
 * Renders notes with magazine-quality typography, paper color styling, and strikethroughs,
 * backed by memory safeguards (8000px height cap & RGB_565 OOM fallback).
 */
public final class NoteCardRenderer {

    private static final String TAG = "NoteCardRenderer";

    public static final int EXPORT_WIDTH = 720;
    public static final int MAX_HEIGHT = 8000;
    private static final int HORIZONTAL_PADDING = 48;
    private static final int VERTICAL_PADDING = 48;

    private NoteCardRenderer() {}

    /**
     * Renders note data to a high-quality Bitmap card.
     */
    public static Bitmap renderCard(Context context, String title, String body,
                                    String category, int color, long modifiedTime) {
        return renderCard(context, title, body, category, color, modifiedTime, "", "");
    }

    /**
     * Renders note data with structured tags and WYSIWYG style spans to a high-quality Bitmap card.
     */
    public static Bitmap renderCard(Context context, String title, String body,
                                    String category, int color, long modifiedTime,
                                    String tagsCsv, String styleSpansJson) {
        return renderCardInternal(context, title, body, category, color, modifiedTime,
                tagsCsv, styleSpansJson, Bitmap.Config.ARGB_8888);
    }

    private static Bitmap renderCardInternal(Context context, String title, String body,
                                             String category, int color, long modifiedTime,
                                             String tagsCsv, String styleSpansJson,
                                             Bitmap.Config config) {
        int contentWidth = EXPORT_WIDTH - (HORIZONTAL_PADDING * 2);

        // 1. Paints
        TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(0xFF1D2129);
        titlePaint.setTextSize(32f);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        TextPaint metaPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        metaPaint.setColor(0xFF86909C);
        metaPaint.setTextSize(20f);

        TextPaint bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(0xFF334155);
        bodyPaint.setTextSize(24f);

        Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dividerPaint.setColor(0xFFE2E8F0);
        dividerPaint.setStrokeWidth(2f);

        Paint cardBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardBgPaint.setColor(CardColorHelper.getFillColor(color));

        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(3f);
        strokePaint.setColor(CardColorHelper.getStrokeColor(color));

        Paint brandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        brandPaint.setColor(0xFF2563EB);
        brandPaint.setTextSize(18f);
        brandPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        // 2. Prepare title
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

        // 3. Prepare styled body and formatted tags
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

        // 4. Measure total height
        int headerHeight = 40; // Brand header
        int titleHeight = titleLayout.getHeight();
        int metaHeight = 36 + tagLineHeight;   // Category, date, and optional tags
        int divider1Height = 24;
        int bodyHeight = bodyLayout.getHeight();
        int divider2Height = 24;
        int footerHeight = 44; // Timestamp stamp and char count

        int totalHeight = VERTICAL_PADDING + headerHeight + titleHeight
                + metaHeight + divider1Height + bodyHeight + divider2Height
                + footerHeight + VERTICAL_PADDING;

        boolean truncated = false;
        if (totalHeight > MAX_HEIGHT) {
            totalHeight = MAX_HEIGHT;
            truncated = true;
        }

        // 5. Allocate Bitmap with OOM guard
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

        // 6. Draw outer rounded card
        RectF cardRect = new RectF(16f, 16f, EXPORT_WIDTH - 16f, totalHeight - 16f);
        canvas.drawRoundRect(cardRect, 24f, 24f, cardBgPaint);
        canvas.drawRoundRect(cardRect, 24f, 24f, strokePaint);

        // 7. Render components
        float currentY = VERTICAL_PADDING + 8f;

        // Top brand bar
        canvas.drawText(context.getString(R.string.card_brand_header),
                HORIZONTAL_PADDING, currentY + 16f, brandPaint);
        currentY += headerHeight;

        // Title
        canvas.save();
        canvas.translate(HORIZONTAL_PADDING, currentY);
        titleLayout.draw(canvas);
        canvas.restore();
        currentY += titleHeight + 12f;

        // Meta (Category & Date)
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault());
        String dateStr = (modifiedTime > 0) ? sdf.format(new Date(modifiedTime)) : "";
        String metaText;
        if (category != null && category.trim().length() > 0) {
            metaText = "🏷️ " + category + "  ·  " + dateStr;
        } else {
            metaText = "📅 " + dateStr;
        }
        canvas.drawText(metaText, HORIZONTAL_PADDING, currentY + 18f, metaPaint);
        if (formattedTags.length() > 0) {
            TextPaint tagPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            tagPaint.setColor(0xFF2563EB);
            tagPaint.setTextSize(18f);
            canvas.drawText(formattedTags, HORIZONTAL_PADDING, currentY + 46f, tagPaint);
        }
        currentY += metaHeight;

        // Top Divider
        canvas.drawLine(HORIZONTAL_PADDING, currentY, EXPORT_WIDTH - HORIZONTAL_PADDING, currentY, dividerPaint);
        currentY += divider1Height;

        // Body
        canvas.save();
        canvas.translate(HORIZONTAL_PADDING, currentY);
        if (truncated) {
            canvas.clipRect(0, 0, contentWidth, totalHeight - currentY - footerHeight - divider2Height - VERTICAL_PADDING);
        }
        bodyLayout.draw(canvas);
        canvas.restore();
        currentY += (truncated ? (totalHeight - currentY - footerHeight - divider2Height - VERTICAL_PADDING) : bodyHeight);

        // Bottom Divider
        currentY += 12f;
        canvas.drawLine(HORIZONTAL_PADDING, currentY, EXPORT_WIDTH - HORIZONTAL_PADDING, currentY, dividerPaint);
        currentY += divider2Height;

        // Footer Stamp
        int charCount = (body != null ? body.length() : 0) + displayTitle.length();
        String footerText = context.getString(R.string.card_footer_format, charCount)
                + (truncated ? context.getString(R.string.card_footer_truncated_suffix) : "");
        canvas.drawText(footerText, HORIZONTAL_PADDING, currentY + 16f, metaPaint);

        return bitmap;
    }

    /**
     * Formats note body text with WYSIWYG rich-text spans and strikethroughs on completed todo items (☑).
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
     * Renders note and saves it to app cache directory: cache/shared_note_<noteId>.png.
     *
     * @return File instance of saved PNG, or null on error.
     */
    public static File saveNoteCardToCache(Context context, long noteId, String title,
                                           String body, String category, int color,
                                           long modifiedTime) {
        return saveNoteCardToCache(context, noteId, title, body, category, color,
                modifiedTime, "", "");
    }

    /**
     * Renders note with structured tags and rich-text spans and saves it to app cache directory.
     *
     * @return File instance of saved PNG, or null on error.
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
