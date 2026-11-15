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
import android.view.Gravity;
import android.view.View;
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

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Flomo-inspired serendipitous "Random Walk" (随机漫步) review card dialog.
 */
public final class RandomWalkDialog {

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

    private RandomWalkDialog() {}

    public static void show(final Activity activity) {
        showRandomNote(activity, -1);
    }

    private static void showRandomNote(final Activity activity, final long excludeId) {
        String selection = "(status IS NULL OR status = 0 OR status = 1)";
        String[] selectionArgs = null;
        if (excludeId > 0) {
            selection += " AND _id != ?";
            selectionArgs = new String[] { String.valueOf(excludeId) };
        }

        // Query a random note from active or archived database
        Cursor cursor = activity.getContentResolver().query(
                NotePad.Notes.CONTENT_URI,
                PROJECTION,
                selection,
                selectionArgs,
                "RANDOM() LIMIT 1"
        );

        if (cursor == null || !cursor.moveToFirst()) {
            if (cursor != null) cursor.close();
            // Try again without exclusion if possible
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

        // Calculate days ago
        long now = System.currentTimeMillis();
        long diffMs = Math.max(0, now - created);
        long daysAgo = diffMs / (1000L * 60 * 60 * 24);

        float density = activity.getResources().getDisplayMetrics().density;

        // Build Dialog View
        LinearLayout cardContainer = new LinearLayout(activity);
        cardContainer.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * density);
        cardContainer.setPadding(pad, pad, pad, pad);

        // Tint background matching note color
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setCornerRadius(16 * density);
        cardBg.setColor(CardColorHelper.getFillColor(color));
        cardBg.setStroke(Math.max(1, (int) (1 * density)), CardColorHelper.getStrokeColor(color));
        cardContainer.setBackgroundDrawable(cardBg);

        // Header: Days ago badge
        TextView metaView = new TextView(activity);
        String daysAgoStr = (daysAgo == 0)
                ? activity.getString(R.string.random_walk_today)
                : activity.getString(R.string.random_walk_days_ago_format, daysAgo);
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy.MM.dd", Locale.getDefault());
        metaView.setText(activity.getString(R.string.random_walk_meta_format,
                daysAgoStr, sdf.format(new Date(created))));
        metaView.setTextColor(0xFF64748B);
        metaView.setTextSize(12);
        cardContainer.addView(metaView);

        // Title
        TextView titleView = new TextView(activity);
        titleView.setText(!TextUtils.isEmpty(title)
                ? title
                : activity.getString(R.string.live_folder_name));
        titleView.setTextColor(0xFF0F172A);
        titleView.setTextSize(18);
        titleView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        titleView.setPadding(0, (int) (8 * density), 0, (int) (4 * density));
        cardContainer.addView(titleView);

        // Category Tag if present
        if (!TextUtils.isEmpty(category)) {
            TextView catView = new TextView(activity);
            catView.setText(activity.getString(R.string.random_walk_tag_format, category));
            catView.setTextColor(0xFF2563EB);
            catView.setTextSize(12);
            catView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            catView.setPadding(0, 0, 0, (int) (4 * density));
            cardContainer.addView(catView);
        }

        // Structured #tags if present
        String formattedTags = TagHelper.formatTagsForDisplay(tagsCsv, 0);
        if (!TextUtils.isEmpty(formattedTags)) {
            TextView tagsView = new TextView(activity);
            tagsView.setText(formattedTags);
            tagsView.setTextColor(0xFF0F766E);
            tagsView.setTextSize(12);
            tagsView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            tagsView.setPadding(0, 0, 0, (int) (6 * density));
            cardContainer.addView(tagsView);
        }

        // Divider
        View div = new View(activity);
        div.setBackgroundColor(0xFFE2E8F0);
        cardContainer.addView(div, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (int) (1 * density)));

        // Body ScrollView with WYSIWYG rich-text and todo completed spans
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
        bodyView.setTextColor(0xFF334155);
        bodyView.setTextSize(14);
        bodyView.setLineSpacing(4 * density, 1.2f);
        bodyView.setPadding(0, (int) (10 * density), 0, (int) (10 * density));
        scrollView.addView(bodyView);

        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (int) (180 * density));
        cardContainer.addView(scrollView, scrollLp);

        // Outer wrapper with padding
        LinearLayout dialogWrapper = new LinearLayout(activity);
        dialogWrapper.setOrientation(LinearLayout.VERTICAL);
        int outerPad = (int) (16 * density);
        dialogWrapper.setPadding(outerPad, outerPad, outerPad, 0);
        dialogWrapper.addView(cardContainer);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.random_walk_dialog_title)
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
                .setNeutralButton(R.string.random_walk_next, null) // Overridden below to prevent auto-dismiss
                .setNegativeButton(R.string.random_walk_close, null)
                .create();

        dialog.show();

        // Override Neutral button to re-fetch without dismissing dialog
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                showRandomNote(activity, noteId);
            }
        });
    }
}
