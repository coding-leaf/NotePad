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
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.TextView;

import com.example.android.notepad.NotePad;

/**
 * 笔记卡片色彩与状态徽章样式辅助类。
 * <p>
 * 负责根据笔记纸张色值渲染列表卡片的圆角背景与细边框、多选模式下的蓝色高亮描边，
 * 以及待办完成度徽章的配色切换。
 */
public final class CardColorHelper {

    private CardColorHelper() {
    }

    /**
     * 为笔记卡片容器应用常规背景色与匹配边框（未选中状态）。
     *
     * @param cardContainer 卡片根视图容器，为 {@code null} 时安全跳过
     * @param color         笔记纸张色值常量（对应 {@link NotePad.Notes} 中的颜色常量）
     */
    public static void applyCardColor(View cardContainer, int color) {
        applyCardColor(cardContainer, color, false);
    }

    /**
     * 为笔记卡片容器应用背景色、匹配边框及可选的多选高亮边框。
     *
     * @param cardContainer 卡片根视图容器，为 {@code null} 时安全跳过
     * @param color         笔记纸张色值常量
     * @param isSelected    是否处于批量多选选中状态，{@code true} 时绘制蓝色加粗高亮边框
     */
    public static void applyCardColor(View cardContainer, int color, boolean isSelected) {
        if (cardContainer == null) {
            return;
        }
        Context context = cardContainer.getContext();
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(UiInsetsHelper.dpToPx(context, 12f));

        int fillColor = getFillColor(color);
        int strokeColor;
        int strokeWidth;

        if (isSelected) {
            strokeColor = 0xFF2563EB; // 多选高亮主蓝色描边
            strokeWidth = Math.max(2, UiInsetsHelper.dpToPx(context, 2f));
        } else {
            strokeColor = getStrokeColor(color);
            strokeWidth = Math.max(1, UiInsetsHelper.dpToPx(context, 1f));
        }

        drawable.setColor(fillColor);
        drawable.setStroke(strokeWidth, strokeColor);
        cardContainer.setBackground(drawable);
    }

    /**
     * 根据纸张色值常量解析标准卡片填充色。
     *
     * @param color 输入色值常量
     * @return 规范化后的 ARGB 填充色，未知值回退为默认纯白
     */
    public static int getFillColor(int color) {
        if (color == NotePad.Notes.COLOR_WARM_YELLOW) {
            return NotePad.Notes.COLOR_WARM_YELLOW;
        } else if (color == NotePad.Notes.COLOR_EYE_GREEN) {
            return NotePad.Notes.COLOR_EYE_GREEN;
        } else if (color == NotePad.Notes.COLOR_GEEK_BLUE) {
            return NotePad.Notes.COLOR_GEEK_BLUE;
        } else if (color == NotePad.Notes.COLOR_CORAL_PINK) {
            return NotePad.Notes.COLOR_CORAL_PINK;
        }
        return NotePad.Notes.COLOR_DEFAULT_WHITE;
    }

    /**
     * 根据纸张色值常量返回相协调的卡片细边框颜色。
     *
     * @param color 纸张色值常量
     * @return 对应的 ARGB 边框色值
     */
    public static int getStrokeColor(int color) {
        if (color == NotePad.Notes.COLOR_WARM_YELLOW) {
            return 0xFFF5E1A4;
        } else if (color == NotePad.Notes.COLOR_EYE_GREEN) {
            return 0xFFB7E1CD;
        } else if (color == NotePad.Notes.COLOR_GEEK_BLUE) {
            return 0xFFBFDBFE;
        } else if (color == NotePad.Notes.COLOR_CORAL_PINK) {
            return 0xFFFECDD3;
        }
        return 0xFFE5E8EF;
    }

    /**
     * 设置待办进度徽章的圆角胶囊样式：全部完成时显示柔和绿色，未完成时显示暖琥珀色。
     *
     * @param badgeView    待办进度文本视图，为 {@code null} 时直接返回
     * @param allCompleted 当前笔记的待办事项是否已全部勾选完成
     */
    public static void applyTodoBadgeStyle(TextView badgeView, boolean allCompleted) {
        if (badgeView == null) {
            return;
        }
        Context context = badgeView.getContext();
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(UiInsetsHelper.dpToPx(context, 10f));
        int strokeWidth = Math.max(1, UiInsetsHelper.dpToPx(context, 1f));
        if (allCompleted) {
            bg.setColor(0xFFDCFCE7);
            bg.setStroke(strokeWidth, 0xFF86EFAC);
            badgeView.setTextColor(0xFF15803D);
        } else {
            bg.setColor(0xFFFEF3C7);
            bg.setStroke(strokeWidth, 0xFFFDE68A);
            badgeView.setTextColor(0xFFB45309);
        }
        badgeView.setBackground(bg);
    }
}
