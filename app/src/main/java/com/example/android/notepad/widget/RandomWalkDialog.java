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

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentUris;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.example.android.notepad.NoteEditor;
import com.example.android.notepad.NotePad;
import com.example.android.notepad.R;
import com.example.android.notepad.util.CardColorHelper;
import com.example.android.notepad.util.RichTextSpanHelper;
import com.example.android.notepad.util.TagHelper;
import com.example.android.notepad.util.TodoHelper;
import com.example.android.notepad.util.UiInsetsHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * “随机漫步”历史笔记回顾卡片弹窗。
 * <p>
 * 从全部笔记及已归档笔记中随机抽取一条记录，按原纸张配色、分类、结构化标签与富文本样式渲染回顾卡片，
 * 支持一键直达编辑、换一篇继续漫步，以及基于 {@link UiInsetsHelper} 的横竖屏与大屏窗口自适应。
 */
public final class RandomWalkDialog {

    /** 随机抽取单条笔记所需的数据库查询投影列。 */
    private static final String[] PROJECTION = new String[] {
            NotePad.Notes._ID,                          // 0
            NotePad.Notes.COLUMN_NAME_TITLE,            // 1
            NotePad.Notes.COLUMN_NAME_NOTE,             // 2
            NotePad.Notes.COLUMN_NAME_CREATE_DATE,      // 3
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,// 4
            NotePad.Notes.COLUMN_NAME_CATEGORY,         // 5
            NotePad.Notes.COLUMN_NAME_COLOR,            // 6
            NotePad.Notes.COLUMN_NAME_TAGS,             // 7
            NotePad.Notes.COLUMN_NAME_STYLE_SPANS       // 8
    };

    private RandomWalkDialog() {
    }

    /**
     * 打开随机漫步回顾弹窗（不排除任何笔记 ID）。
     *
     * @param activity 宿主 Activity，用于发起查询、构建视图与跳转编辑页
     */
    public static void show(final Activity activity) {
        showRandomNote(activity, -1);
    }

    /**
     * 查询一条随机历史笔记并弹出渲染卡片，尽量避开上一次展示的笔记。
     *
     * @param activity  宿主 Activity
     * @param excludeId 需要尽量避开的笔记 ID；传 {@code -1} 表示不排除
     */
    private static void showRandomNote(final Activity activity, final long excludeId) {
        String selection = "(status IS NULL OR status = 0 OR status = 1)";
        String[] selectionArgs = null;
        if (excludeId > 0) {
            selection += " AND _id != ?";
            selectionArgs = new String[] { String.valueOf(excludeId) };
        }

        Cursor cursor = activity.getContentResolver().query(
                NotePad.Notes.CONTENT_URI,
                PROJECTION,
                selection,
                selectionArgs,
                "RANDOM() LIMIT 1"
        );

        if (cursor == null || !cursor.moveToFirst()) {
            if (cursor != null) {
                cursor.close();
            }
            // 若排除当前笔记后无其余结果，则回退为允许重复抽取自身
            if (excludeId > 0) {
                showRandomNote(activity, -1);
                return;
            }
            Toast.makeText(activity, R.string.random_walk_empty, Toast.LENGTH_SHORT).show();
            return;
        }

        final long noteId = cursor.getLong(0);
        final String title = cursor.isNull(1) ? "" : cursor.getString(1);
        final String note = cursor.isNull(2) ? "" : cursor.getString(2);
        final long created = cursor.isNull(3) ? System.currentTimeMillis() : cursor.getLong(3);
        final String category = cursor.isNull(5) ? "" : cursor.getString(5);
        final int color = cursor.isNull(6) ? NotePad.Notes.COLOR_DEFAULT_WHITE : cursor.getInt(6);
        final String tagsCsv = cursor.isNull(7) ? "" : cursor.getString(7);
        final String styleSpansJson = cursor.isNull(8) ? "" : cursor.getString(8);
        cursor.close();

        long now = System.currentTimeMillis();
        long diffMs = Math.max(0, now - created);
        long daysAgo = diffMs / (1000L * 60 * 60 * 24);

        // 构建利落圆角纸感卡片外壳（10dp 圆角 + 顶部主题强调色条 + 极细描边）
        CardColorHelper.CardTheme theme = CardColorHelper.getTheme(color);
        LinearLayout cardShell = new LinearLayout(activity);
        cardShell.setOrientation(LinearLayout.VERTICAL);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setCornerRadius(UiInsetsHelper.dpToPx(activity, 10f));
        cardBg.setColor(theme.fillColor);
        cardBg.setStroke(Math.max(1, UiInsetsHelper.dpToPx(activity, 1f)), theme.strokeColor);
        cardShell.setBackground(cardBg);
        cardShell.setElevation(UiInsetsHelper.dpToPx(activity, 1.5f));
        cardShell.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        cardShell.setClipToOutline(true);

        View topAccentStrip = new View(activity);
        topAccentStrip.setBackgroundColor(theme.accentColor);
        cardShell.addView(topAccentStrip, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiInsetsHelper.dpToPx(activity, 4f)));

        LinearLayout cardContainer = new LinearLayout(activity);
        cardContainer.setOrientation(LinearLayout.VERTICAL);
        int pad = UiInsetsHelper.dpToPx(activity, 16f);
        cardContainer.setPadding(pad, pad, pad, pad);
        cardShell.addView(cardContainer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        // 顶部时间距今标识
        TextView metaView = new TextView(activity);
        String daysAgoStr = (daysAgo == 0)
                ? activity.getString(R.string.random_walk_today)
                : activity.getString(R.string.random_walk_days_ago_format, daysAgo);
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy.MM.dd", Locale.getDefault());
        metaView.setText(activity.getString(R.string.random_walk_meta_format,
                daysAgoStr, sdf.format(new Date(created))));
        metaView.setTextColor(0xFF999EA8);
        metaView.setTextSize(12);
        cardContainer.addView(metaView);

        // 笔记标题
        TextView titleView = new TextView(activity);
        titleView.setText(!TextUtils.isEmpty(title)
                ? title
                : activity.getString(R.string.live_folder_name));
        titleView.setTextColor(0xFF1A1A1A);
        titleView.setTextSize(17);
        titleView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        titleView.setPadding(0, UiInsetsHelper.dpToPx(activity, 8f),
                0, UiInsetsHelper.dpToPx(activity, 4f));
        cardContainer.addView(titleView);

        // 所属笔记本分类（使用卡片协调徽章配色）
        if (!TextUtils.isEmpty(category)) {
            TextView catView = new TextView(activity);
            catView.setText(activity.getString(R.string.random_walk_tag_format, category));
            catView.setTextSize(12);
            catView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            int badgePadH = UiInsetsHelper.dpToPx(activity, 8f);
            int badgePadV = UiInsetsHelper.dpToPx(activity, 3f);
            catView.setPadding(badgePadH, badgePadV, badgePadH, badgePadV);
            CardColorHelper.applyChipBadgeStyle(catView, color);
            LinearLayout.LayoutParams catLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            catLp.bottomMargin = UiInsetsHelper.dpToPx(activity, 6f);
            cardContainer.addView(catView, catLp);
        }

        // 结构化多标签
        String formattedTags = TagHelper.formatTagsForDisplay(tagsCsv, 0);
        if (!TextUtils.isEmpty(formattedTags)) {
            TextView tagsView = new TextView(activity);
            tagsView.setText(formattedTags);
            tagsView.setTextColor(theme.badgeTextColor);
            tagsView.setTextSize(12);
            tagsView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            tagsView.setPadding(0, 0, 0, UiInsetsHelper.dpToPx(activity, 6f));
            cardContainer.addView(tagsView);
        }

        // 分割线
        View div = new View(activity);
        div.setBackgroundColor(theme.strokeColor);
        cardContainer.addView(div, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.max(1, UiInsetsHelper.dpToPx(activity, 1f))));

        // 可滚动的富文本正文区（按屏幕安全高度自适应封顶）
        ScrollView scrollView = new ScrollView(activity);
        TextView bodyView = new TextView(activity);
        if (!TextUtils.isEmpty(note)) {
            SpannableStringBuilder ssb = new SpannableStringBuilder(note);
            RichTextSpanHelper.applySpans(ssb, styleSpansJson);
            TodoHelper.applyTodoCompletedSpans(ssb);
            bodyView.setText(ssb);
        } else {
            bodyView.setText(R.string.empty_note_content);
        }
        bodyView.setTextColor(0xFF4B5563);
        bodyView.setTextSize(14);
        bodyView.setLineSpacing(UiInsetsHelper.dpToPx(activity, 4f), 1.2f);
        int bodyPadV = UiInsetsHelper.dpToPx(activity, 10f);
        bodyView.setPadding(0, bodyPadV, 0, bodyPadV);
        scrollView.addView(bodyView);

        int adaptiveBodyHeight = Math.min(
                UiInsetsHelper.dpToPx(activity, 200f),
                Math.max(UiInsetsHelper.dpToPx(activity, 96f),
                        UiInsetsHelper.getSafeViewportHeightPx(activity) / 3));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, adaptiveBodyHeight);
        cardContainer.addView(scrollView, scrollLp);

        LinearLayout dialogWrapper = new LinearLayout(activity);
        dialogWrapper.setOrientation(LinearLayout.VERTICAL);
        dialogWrapper.setClipChildren(false);
        dialogWrapper.setClipToPadding(false);
        int outerPad = UiInsetsHelper.dpToPx(activity, 16f);
        dialogWrapper.setPadding(outerPad, UiInsetsHelper.dpToPx(activity, 16f),
                outerPad, UiInsetsHelper.dpToPx(activity, 4f));

        // 极简纸墨标题（去除系统 Emoji）
        TextView dialogTitleView = new TextView(activity);
        dialogTitleView.setText(stripLeadingEmoji(activity.getString(R.string.random_walk_dialog_title)));
        dialogTitleView.setTextColor(0xFF1A1A1A);
        dialogTitleView.setTextSize(17);
        dialogTitleView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        LinearLayout.LayoutParams dialogTitleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dialogTitleLp.bottomMargin = UiInsetsHelper.dpToPx(activity, 12f);
        dialogWrapper.addView(dialogTitleView, dialogTitleLp);
        dialogWrapper.addView(cardShell);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(dialogWrapper)
                .setPositiveButton(R.string.random_walk_edit, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Uri noteUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, noteId);
                        Intent editIntent = new Intent(Intent.ACTION_EDIT, noteUri);
                        editIntent.setClass(activity, NoteEditor.class);
                        activity.startActivity(editIntent);
                    }
                })
                .setNeutralButton(R.string.random_walk_next, null)
                .setNegativeButton(R.string.random_walk_close, null)
                .create();

        if (dialog.getWindow() != null) {
            GradientDrawable dialogBg = new GradientDrawable();
            dialogBg.setShape(GradientDrawable.RECTANGLE);
            dialogBg.setCornerRadius(UiInsetsHelper.dpToPx(activity, 12f));
            dialogBg.setColor(0xFFF7F7F8);
            dialogBg.setStroke(Math.max(1, UiInsetsHelper.dpToPx(activity, 1f)), 0xFFECEEF2);
            dialog.getWindow().setBackgroundDrawable(dialogBg);
        }

        dialog.show();
        UiInsetsHelper.applyResponsiveDialogWindow(dialog, 0.92f, 0, 0.85f);

        if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xFF1F1F23);
        }
        if (dialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null) {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(0xFF1A1A1A);
            // 接管“换一篇”按钮点击事件，切换随机笔记而不留多余弹窗栈
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    showRandomNote(activity, noteId);
                }
            });
        }
        if (dialog.getButton(AlertDialog.BUTTON_NEGATIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(0xFF666B75);
        }
    }

    /**
     * 去除字符串资源开头的系统 Emoji 与空白前缀，保持极简纸墨排版。
     *
     * @param raw 原始标题文案
     * @return 去除前导 Emoji 后的纯文本标题
     */
    private static String stripLeadingEmoji(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        int idx = 0;
        while (idx < trimmed.length()) {
            int cp = trimmed.codePointAt(idx);
            if (Character.isLetterOrDigit(cp)) {
                break;
            }
            idx += Character.charCount(cp);
        }
        return (idx < trimmed.length()) ? trimmed.substring(idx).trim() : trimmed;
    }
}
