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
import android.graphics.drawable.InsetDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.example.android.notepad.R;
import com.example.android.notepad.data.NoteStatsHelper;
import com.example.android.notepad.util.UiInsetsHelper;

/**
 * “数据统计与记录热力图”二级弹窗。
 * <p>
 * 汇总展示累计笔记数、累计字数、连续记录天数与待办完成率 4 项知识指标，
 * 并内嵌 {@link HeatmapView} 16×7 活跃度网格，支持点按任意日期格即时反向筛选对应日笔记。
 * 弹窗主体使用 {@link ScrollView} 配合 {@link UiInsetsHelper#applyResponsiveDialogWindow}，
 * 确保在横屏、小屏或平板设备上均不裁切且具备 48dp 无障碍触控热区。
 */
public final class InsightsHeatmapDialog {

    /**
     * 统计弹窗的日期筛选交互回调接口，由 {@link com.example.android.notepad.NotesList} 实现。
     */
    public interface OnInsightsActionListener {
        /**
         * 用户确认按热力图选中的某一天筛选主列表笔记时触发。
         *
         * @param dayStartMs 该日零点起始时间戳（毫秒）
         * @param dayEndMs   该日末尾结束时间戳（毫秒）
         * @param dateKey    日期文本键（如 {@code 2026-11-23}）
         * @param count      该日记录条数
         */
        void onApplyDateFilter(long dayStartMs, long dayEndMs, String dateKey, int count);

        /**
         * 用户点击清除当前已激活的日期筛选时触发。
         */
        void onClearDateFilter();
    }

    private InsightsHeatmapDialog() {
    }

    /**
     * 计算最新统计指标并展示热力图分析弹窗。
     *
     * @param activity         宿主 Activity
     * @param activeDayStartMs 当前列表已激活的筛选日零点时间戳（未激活时传 {@code 0}）
     * @param listener         日期筛选操作回调监听器
     */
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

        // 外层利落纸墨圆角卡片容器（12dp 圆角）
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable rootBg = new GradientDrawable();
        rootBg.setShape(GradientDrawable.RECTANGLE);
        rootBg.setCornerRadius(UiInsetsHelper.dpToPx(activity, 12f));
        rootBg.setColor(0xFFF7F7F8);
        rootBg.setStroke(Math.max(1, UiInsetsHelper.dpToPx(activity, 1f)), 0xFFECEEF2);
        root.setBackground(rootBg);
        int pad = UiInsetsHelper.dpToPx(activity, 16f);
        root.setPadding(pad, UiInsetsHelper.dpToPx(activity, 12f), pad, pad);

        // 1. 顶部标题栏与紧凑圆角关闭按钮（去 Emoji，保证 48dp 触控热区 + 32dp 视觉按钮）
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, 0, 0, UiInsetsHelper.dpToPx(activity, 8f));

        TextView titleView = new TextView(activity);
        titleView.setText(stripLeadingEmoji(activity.getString(R.string.insights_dialog_title)));
        titleView.setTextColor(0xFF1A1A1A);
        titleView.setTextSize(17);
        titleView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        headerRow.addView(titleView, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView btnClose = new TextView(activity);
        btnClose.setText(R.string.batch_action_close);
        btnClose.setContentDescription(activity.getString(R.string.insights_close));
        btnClose.setTextColor(0xFF1A1A1A);
        btnClose.setTextSize(15);
        btnClose.setGravity(Gravity.CENTER);
        int closeTouchSize = UiInsetsHelper.dpToPx(activity, 48f);
        int closeInset = UiInsetsHelper.dpToPx(activity, 8f);
        GradientDrawable closeBg = new GradientDrawable();
        closeBg.setShape(GradientDrawable.RECTANGLE);
        closeBg.setCornerRadius(UiInsetsHelper.dpToPx(activity, 8f));
        closeBg.setColor(0xFFF2F3F5);
        btnClose.setBackground(new InsetDrawable(closeBg, closeInset));
        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        headerRow.addView(btnClose, new LinearLayout.LayoutParams(closeTouchSize, closeTouchSize));
        root.addView(headerRow);

        // 2. 中部可滚动内容区（横屏矮屏幕下自动滚动，避免指标卡片或热力图被裁切）
        ScrollView scrollView = new ScrollView(activity);
        scrollView.setVerticalScrollBarEnabled(false);
        LinearLayout scrollBody = new LinearLayout(activity);
        scrollBody.setOrientation(LinearLayout.VERTICAL);

        // 四项核心知识统计指标卡片（利落 8dp 圆角 + 1dp #ECEEF2 细描边）
        LinearLayout metricsCard = new LinearLayout(activity);
        metricsCard.setOrientation(LinearLayout.HORIZONTAL);
        metricsCard.setBaselineAligned(false);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setCornerRadius(UiInsetsHelper.dpToPx(activity, 8f));
        cardBg.setColor(0xFFFFFFFF);
        cardBg.setStroke(Math.max(1, UiInsetsHelper.dpToPx(activity, 1f)), 0xFFECEEF2);
        metricsCard.setBackground(cardBg);
        int mPad = UiInsetsHelper.dpToPx(activity, 12f);
        metricsCard.setPadding(mPad / 2, mPad, mPad / 2, mPad);

        metricsCard.addView(createMetricItem(activity,
                String.valueOf(stats.totalNotes),
                activity.getString(R.string.insights_notes_count),
                0xFF1A1A1A));
        metricsCard.addView(createMetricItem(activity,
                String.valueOf(stats.totalChars),
                activity.getString(R.string.insights_char_count),
                0xFF1A1A1A));
        metricsCard.addView(createMetricItem(activity,
                activity.getString(R.string.insights_streak_value_format, stats.currentStreak),
                activity.getString(R.string.insights_streak_days),
                0xFF1A1A1A));
        metricsCard.addView(createMetricItem(activity,
                activity.getString(R.string.insights_todo_rate_format, stats.todoRate),
                activity.getString(R.string.insights_todo_rate),
                0xFF15803D));

        LinearLayout.LayoutParams metricsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        metricsLp.bottomMargin = UiInsetsHelper.dpToPx(activity, 10f);
        scrollBody.addView(metricsCard, metricsLp);

        // 热力图卡片容器（利落 8dp 圆角 + 1dp #ECEEF2 细描边）
        LinearLayout heatmapCard = new LinearLayout(activity);
        heatmapCard.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable hmBg = new GradientDrawable();
        hmBg.setShape(GradientDrawable.RECTANGLE);
        hmBg.setCornerRadius(UiInsetsHelper.dpToPx(activity, 8f));
        hmBg.setColor(0xFFFFFFFF);
        hmBg.setStroke(Math.max(1, UiInsetsHelper.dpToPx(activity, 1f)), 0xFFECEEF2);
        heatmapCard.setBackground(hmBg);
        int hmPad = UiInsetsHelper.dpToPx(activity, 10f);
        heatmapCard.setPadding(hmPad, hmPad, hmPad, hmPad);

        final HeatmapView heatmapView = new HeatmapView(activity);
        int hvPad = UiInsetsHelper.dpToPx(activity, 4f);
        heatmapView.setPadding(hvPad, hvPad, hvPad, hvPad);
        heatmapView.setDayCells(stats.cells);
        heatmapCard.addView(heatmapView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams hmCardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hmCardLp.bottomMargin = UiInsetsHelper.dpToPx(activity, 10f);
        scrollBody.addView(heatmapCard, hmCardLp);

        scrollView.addView(scrollBody);
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1.0f));

        // 3. 底部选中日期详情与筛选操作卡片（8dp 圆角白卡 + 深墨按钮）
        LinearLayout actionRow = new LinearLayout(activity);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable actionRowBg = new GradientDrawable();
        actionRowBg.setShape(GradientDrawable.RECTANGLE);
        actionRowBg.setCornerRadius(UiInsetsHelper.dpToPx(activity, 8f));
        actionRowBg.setColor(0xFFFFFFFF);
        actionRowBg.setStroke(Math.max(1, UiInsetsHelper.dpToPx(activity, 1f)), 0xFFECEEF2);
        actionRow.setBackground(actionRowBg);
        int actionPadH = UiInsetsHelper.dpToPx(activity, 12f);
        int actionPadV = UiInsetsHelper.dpToPx(activity, 4f);
        actionRow.setPadding(actionPadH, actionPadV, actionPadH, actionPadV);

        final TextView statusText = new TextView(activity);
        statusText.setTextSize(12);
        statusText.setTextColor(0xFF666B75);
        statusText.setPadding(0, UiInsetsHelper.dpToPx(activity, 8f),
                UiInsetsHelper.dpToPx(activity, 8f), UiInsetsHelper.dpToPx(activity, 8f));
        actionRow.addView(statusText, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        final TextView btnAction = new TextView(activity);
        btnAction.setTextSize(12);
        btnAction.setGravity(Gravity.CENTER);
        btnAction.setMinHeight(UiInsetsHelper.dpToPx(activity, 48f));
        btnAction.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        int btnPadH = UiInsetsHelper.dpToPx(activity, 14f);
        int btnInsetV = UiInsetsHelper.dpToPx(activity, 7f);
        btnAction.setPadding(btnPadH, btnInsetV, btnPadH, btnInsetV);
        GradientDrawable actionBg = new GradientDrawable();
        actionBg.setShape(GradientDrawable.RECTANGLE);
        actionBg.setCornerRadius(UiInsetsHelper.dpToPx(activity, 8f));
        actionBg.setColor(0xFF1F1F23);
        btnAction.setBackground(new InsetDrawable(actionBg, 0, btnInsetV, 0, btnInsetV));
        btnAction.setTextColor(Color.WHITE);
        btnAction.setVisibility(View.GONE);
        actionRow.addView(btnAction);

        root.addView(actionRow);

        // 跟踪弹窗内当前选中的日期格状态
        final long[] selectedRange = new long[] { 0L, 0L };
        final String[] selectedDateKey = new String[] { null };
        final int[] selectedCount = new int[] { 0 };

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
            statusText.setTextColor(0xFF1A1A1A);
            statusText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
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
                statusText.setTextColor(0xFF1A1A1A);
                statusText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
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
                statusText.setTextColor(0xFF666B75);
                statusText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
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
        UiInsetsHelper.applyResponsiveDialogWindow(dialog, 0.94f, 0, 0.85f);
        dialog.show();
    }

    /**
     * 创建单个统计数字与说明标签垂直居中的指标项视图。
     *
     * @param context    上下文对象
     * @param value      顶部大号指标数值文案
     * @param label      底部指标名称文案
     * @param valueColor 数值高亮颜色（ARGB）
     * @return 构建完成的指标项容器
     */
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
        tvLbl.setTextColor(0xFF666B75);
        tvLbl.setTextSize(11);
        item.addView(tvLbl);

        return item;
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
