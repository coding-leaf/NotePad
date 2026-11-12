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
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.android.notepad.R;
import com.example.android.notepad.data.NoteStatsHelper;

/**
 * Secondary-menu dialog hosting the 4 knowledge statistics cards and the 16x7 Canvas Heatmap
 * with one-tap day filtering.
 */
public final class InsightsHeatmapDialog {

    public interface OnInsightsActionListener {
        void onApplyDateFilter(long dayStartMs, long dayEndMs, String dateKey, int count);
        void onClearDateFilter();
    }

    private InsightsHeatmapDialog() {}

    public static void show(final Activity activity,
                            final long activeDayStartMs,
                            final OnInsightsActionListener listener) {
        final NoteStatsHelper.StatsResult stats =
                NoteStatsHelper.computeStats(activity.getContentResolver());

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        final float density = activity.getResources().getDisplayMetrics().density;

        // Root card sheet
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable rootBg = new GradientDrawable();
        rootBg.setShape(GradientDrawable.RECTANGLE);
        rootBg.setCornerRadius(18 * density);
        rootBg.setColor(0xFFF8FAFC);
        root.setBackgroundDrawable(rootBg);
        int pad = (int) (16 * density);
        root.setPadding(pad, (int) (14 * density), pad, pad);

        // 1. Header bar
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, 0, 0, (int) (12 * density));

        TextView titleView = new TextView(activity);
        titleView.setText(R.string.insights_dialog_title);
        titleView.setTextColor(0xFF0F172A);
        titleView.setTextSize(17);
        titleView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        headerRow.addView(titleView, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView btnClose = new TextView(activity);
        btnClose.setText(R.string.batch_action_close);
        btnClose.setTextColor(0xFF475569);
        btnClose.setTextSize(16);
        btnClose.setGravity(Gravity.CENTER);
        int closeSize = (int) (30 * density);
        GradientDrawable closeBg = new GradientDrawable();
        closeBg.setShape(GradientDrawable.OVAL);
        closeBg.setColor(0xFFE2E8F0);
        btnClose.setBackgroundDrawable(closeBg);
        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        headerRow.addView(btnClose, new LinearLayout.LayoutParams(closeSize, closeSize));
        root.addView(headerRow);

        // 2. Four Metrics Card
        LinearLayout metricsCard = new LinearLayout(activity);
        metricsCard.setOrientation(LinearLayout.HORIZONTAL);
        metricsCard.setBaselineAligned(false);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setCornerRadius(14 * density);
        cardBg.setColor(0xFFFFFFFF);
        cardBg.setStroke(Math.max(1, (int) (1 * density)), 0xFFE2E8F0);
        metricsCard.setBackgroundDrawable(cardBg);
        int mPad = (int) (12 * density);
        metricsCard.setPadding(mPad / 2, mPad, mPad / 2, mPad);

        metricsCard.addView(createMetricItem(activity,
                String.valueOf(stats.totalNotes),
                activity.getString(R.string.insights_notes_count),
                0xFF0F172A));
        metricsCard.addView(createMetricItem(activity,
                String.valueOf(stats.totalChars),
                activity.getString(R.string.insights_char_count),
                0xFF0F172A));
        metricsCard.addView(createMetricItem(activity,
                activity.getString(R.string.insights_streak_value_format, stats.currentStreak),
                activity.getString(R.string.insights_streak_days),
                0xFF2563EB));
        metricsCard.addView(createMetricItem(activity,
                activity.getString(R.string.insights_todo_rate_format, stats.todoRate),
                activity.getString(R.string.insights_todo_rate),
                0xFF16A34A));

        LinearLayout.LayoutParams metricsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        metricsLp.bottomMargin = (int) (12 * density);
        root.addView(metricsCard, metricsLp);

        // 3. Heatmap Card Container
        LinearLayout heatmapCard = new LinearLayout(activity);
        heatmapCard.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable hmBg = new GradientDrawable();
        hmBg.setShape(GradientDrawable.RECTANGLE);
        hmBg.setCornerRadius(14 * density);
        hmBg.setColor(0xFFFFFFFF);
        hmBg.setStroke(Math.max(1, (int) (1 * density)), 0xFFE2E8F0);
        heatmapCard.setBackgroundDrawable(hmBg);
        int hmPadH = (int) (10 * density);
        int hmPadV = (int) (10 * density);
        heatmapCard.setPadding(hmPadH, hmPadV, hmPadH, hmPadV);

        final HeatmapView heatmapView = new HeatmapView(activity);
        heatmapView.setPadding((int) (4 * density), (int) (4 * density),
                (int) (4 * density), (int) (4 * density));
        heatmapView.setDayCells(stats.cells);
        heatmapCard.addView(heatmapView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams hmCardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hmCardLp.bottomMargin = (int) (12 * density);
        root.addView(heatmapCard, hmCardLp);

        // 4. Interactive Selected Date Row + Filter Action
        LinearLayout actionRow = new LinearLayout(activity);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);

        final TextView statusText = new TextView(activity);
        statusText.setTextSize(12);
        statusText.setTextColor(0xFF64748B);
        actionRow.addView(statusText, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        final TextView btnAction = new TextView(activity);
        btnAction.setTextSize(12);
        btnAction.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        btnAction.setPadding((int) (12 * density), (int) (6 * density),
                (int) (12 * density), (int) (6 * density));
        GradientDrawable actionBg = new GradientDrawable();
        actionBg.setShape(GradientDrawable.RECTANGLE);
        actionBg.setCornerRadius(12 * density);
        actionBg.setColor(0xFF2563EB);
        btnAction.setBackgroundDrawable(actionBg);
        btnAction.setTextColor(Color.WHITE);
        btnAction.setVisibility(View.GONE);
        actionRow.addView(btnAction);

        root.addView(actionRow);

        // Track currently selected day inside dialog
        final long[] selectedRange = new long[] { 0L, 0L };
        final String[] selectedDateKey = new String[] { null };
        final int[] selectedCount = new int[] { 0 };

        // Sync existing active date filter if any
        if (activeDayStartMs > 0 && stats.cells != null) {
            for (int i = 0; i < stats.cells.length; i++) {
                if (stats.cells[i].startMs == activeDayStartMs) {
                    heatmapView.setSelectedCellIndexSilently(i);
                    selectedRange[0] = stats.cells[i].startMs;
                    selectedRange[1] = stats.cells[i].endMs;
                    selectedDateKey[0] = stats.cells[i].dateKey;
                    selectedCount[0] = stats.cells[i].count;
                    break;
                }
            }
        }

        if (selectedDateKey[0] != null) {
            statusText.setText(activity.getString(R.string.insights_selected_day_format,
                    selectedDateKey[0], selectedCount[0]));
            statusText.setTextColor(0xFF2563EB);
            btnAction.setText(R.string.insights_clear_this_day);
            btnAction.setVisibility(View.VISIBLE);
        } else {
            statusText.setText(R.string.insights_selected_day_hint);
            btnAction.setVisibility(View.GONE);
        }

        heatmapView.setOnHeatmapDayClickListener(new HeatmapView.OnHeatmapDayClickListener() {
            @Override
            public void onDaySelected(long dayStartMs, long dayEndMs, String dateKey, int count) {
                selectedRange[0] = dayStartMs;
                selectedRange[1] = dayEndMs;
                selectedDateKey[0] = dateKey;
                selectedCount[0] = count;
                statusText.setText(activity.getString(R.string.insights_selected_day_format,
                        dateKey, count));
                statusText.setTextColor(0xFF2563EB);
                btnAction.setText(R.string.insights_filter_this_day);
                btnAction.setVisibility(View.VISIBLE);
            }

            @Override
            public void onSelectionCleared() {
                selectedRange[0] = 0L;
                selectedRange[1] = 0L;
                selectedDateKey[0] = null;
                selectedCount[0] = 0;
                statusText.setText(R.string.insights_selected_day_hint);
                statusText.setTextColor(0xFF64748B);
                if (activeDayStartMs > 0) {
                    btnAction.setText(R.string.insights_clear_this_day);
                    btnAction.setVisibility(View.VISIBLE);
                } else {
                    btnAction.setVisibility(View.GONE);
                }
            }
        });

        btnAction.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                if (selectedDateKey[0] != null && selectedRange[0] != activeDayStartMs) {
                    if (listener != null) {
                        listener.onApplyDateFilter(selectedRange[0], selectedRange[1],
                                selectedDateKey[0], selectedCount[0]);
                    }
                } else if (activeDayStartMs > 0) {
                    if (listener != null) {
                        listener.onClearDateFilter();
                    }
                }
            }
        });

        dialog.setContentView(root);
        if (dialog.getWindow() != null) {
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            WindowManager.LayoutParams wlp = dialog.getWindow().getAttributes();
            wlp.width = (int) (dm.widthPixels * 0.94f);
            wlp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            dialog.getWindow().setAttributes(wlp);
        }
        dialog.show();
    }

    private static LinearLayout createMetricItem(Context context, String value, String label, int valueColor) {
        LinearLayout item = new LinearLayout(context);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView tvVal = new TextView(context);
        tvVal.setText(value);
        tvVal.setTextColor(valueColor);
        tvVal.setTextSize(15);
        tvVal.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        item.addView(tvVal);

        TextView tvLbl = new TextView(context);
        tvLbl.setText(label);
        tvLbl.setTextColor(0xFF64748B);
        tvLbl.setTextSize(11);
        item.addView(tvLbl);

        return item;
    }
}
