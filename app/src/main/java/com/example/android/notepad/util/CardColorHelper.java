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

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.android.notepad.NotePad;
import com.example.android.notepad.R;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 笔记卡片纸感主题、强调色条、协调徽章与可视化 3×2 色卡选择器辅助类。
 * <p>
 * 基于纯 Android Platform SDK（API 23+）维护 6 套现代柔和纸感配色体系，
 * 统一服务于主列表卡片、批量改色弹窗、长图导出与随机漫步回顾卡片，保持视觉语言高度一致。
 */
public final class CardColorHelper {

    /** 卡片选中态高亮深墨描边色。 */
    private static final int COLOR_SELECTED_STROKE = 0xFF1F1F23;

    /** 选中态按压涟漪色（低透明深墨）。 */
    private static final int COLOR_SELECTED_RIPPLE = 0x1F1F1F23;

    /** 卡片圆角半径（dp）。 */
    private static final float CARD_CORNER_RADIUS_DP = 12f;

    /** 不可变卡片主题值对象，封装单套配色的全套视觉色板与名称资源。 */
    public static final class CardTheme {
        /** 数据库持久化存储的颜色常量（对应 {@link NotePad.Notes}）。 */
        public final int colorValue;
        /** 卡片纸感底色。 */
        public final int fillColor;
        /** 卡片常规 1dp 细描边色。 */
        public final int strokeColor;
        /** 左侧 4dp 强调色条及点缀色。 */
        public final int accentColor;
        /** 卡片内协调徽章底色。 */
        public final int badgeBgColor;
        /** 卡片内协调徽章细描边色。 */
        public final int badgeStrokeColor;
        /** 卡片内协调徽章与颜色分组头深文字色。 */
        public final int badgeTextColor;
        /** 主题展示名称字符串资源 ID。 */
        public final int labelResId;

        /**
         * 构造不可变卡片主题实例。
         *
         * @param colorValue       数据库颜色常量值
         * @param fillColor        卡片填充底色
         * @param strokeColor      卡片细描边色
         * @param accentColor      左侧强调色条颜色
         * @param badgeBgColor     徽章底色
         * @param badgeStrokeColor 徽章描边色
         * @param badgeTextColor   徽章文字色
         * @param labelResId       主题名称字符串资源 ID
         */
        public CardTheme(int colorValue, int fillColor, int strokeColor, int accentColor,
                         int badgeBgColor, int badgeStrokeColor, int badgeTextColor,
                         int labelResId) {
            this.colorValue = colorValue;
            this.fillColor = fillColor;
            this.strokeColor = strokeColor;
            this.accentColor = accentColor;
            this.badgeBgColor = badgeBgColor;
            this.badgeStrokeColor = badgeStrokeColor;
            this.badgeTextColor = badgeTextColor;
            this.labelResId = labelResId;
        }
    }

    /**
     * 可视化色卡选择器选中回调接口。
     */
    public interface OnColorSelectedListener {
        /**
         * 用户点选某张色卡时触发。
         *
         * @param colorValue 选中的数据库标准颜色常量
         */
        void onColorSelected(int colorValue);
    }

    /** 纯净白主题（默认纸感）。 */
    private static final CardTheme THEME_WHITE = new CardTheme(
            NotePad.Notes.COLOR_DEFAULT_WHITE,
            0xFFFFFFFF,
            0xFFECEEF2,
            0xFFD6DAE2,
            0xFFF2F3F5,
            0xFFE5E7EB,
            0xFF4B5563,
            R.string.color_white
    );

    /** 暖阳黄主题。 */
    private static final CardTheme THEME_WARM = new CardTheme(
            NotePad.Notes.COLOR_WARM_YELLOW,
            0xFFFFFBF0,
            0xFFF3DFB0,
            0xFFF59E0B,
            0xFFFEF3C7,
            0xFFFDE68A,
            0xFF92400E,
            R.string.color_warm
    );

    /** 护眼绿主题。 */
    private static final CardTheme THEME_GREEN = new CardTheme(
            NotePad.Notes.COLOR_EYE_GREEN,
            0xFFF2FAF4,
            0xFFC3E6CB,
            0xFF10B981,
            0xFFD1FAE5,
            0xFFA7F3D0,
            0xFF065F46,
            R.string.color_green
    );

    /** 极客蓝主题。 */
    private static final CardTheme THEME_BLUE = new CardTheme(
            NotePad.Notes.COLOR_GEEK_BLUE,
            0xFFF2F7FF,
            0xFFC5DCFA,
            0xFF3B82F6,
            0xFFDBEAFE,
            0xFFBFDBFE,
            0xFF1E40AF,
            R.string.color_blue
    );

    /** 珊瑚粉主题。 */
    private static final CardTheme THEME_PINK = new CardTheme(
            NotePad.Notes.COLOR_CORAL_PINK,
            0xFFFFF5F6,
            0xFFFBCFD6,
            0xFFF43F5E,
            0xFFFFE4E6,
            0xFFFECDD3,
            0xFF9F1239,
            R.string.color_pink
    );

    /** 雾霭紫主题。 */
    private static final CardTheme THEME_LAVENDER = new CardTheme(
            NotePad.Notes.COLOR_MIST_LAVENDER,
            0xFFF8F5FF,
            0xFFDDD0FA,
            0xFF8B5CF6,
            0xFFEDE9FE,
            0xFFDDD6FE,
            0xFF5B21B6,
            R.string.color_lavender
    );

    /** 6 套标准卡片主题的不可变有序集合（3×2 色卡面板顺序）。 */
    private static final List<CardTheme> ALL_THEMES = Collections.unmodifiableList(Arrays.asList(
            THEME_WHITE,
            THEME_WARM,
            THEME_GREEN,
            THEME_BLUE,
            THEME_PINK,
            THEME_LAVENDER
    ));

    private CardColorHelper() {
    }

    /**
     * 获取全部 6 套卡片主题（不可变列表）。
     *
     * @return 按产品展示顺序排列的 6 套 {@link CardTheme}
     */
    public static List<CardTheme> getAllThemes() {
        return ALL_THEMES;
    }

    /**
     * 根据数据库颜色常量解析对应的 {@link CardTheme}；未知色值回退至纯净白主题。
     *
     * @param color 数据库存储的颜色整型值
     * @return 匹配的不可变 {@link CardTheme}
     */
    public static CardTheme getTheme(int color) {
        if (color == NotePad.Notes.COLOR_WARM_YELLOW) {
            return THEME_WARM;
        } else if (color == NotePad.Notes.COLOR_EYE_GREEN) {
            return THEME_GREEN;
        } else if (color == NotePad.Notes.COLOR_GEEK_BLUE) {
            return THEME_BLUE;
        } else if (color == NotePad.Notes.COLOR_CORAL_PINK) {
            return THEME_PINK;
        } else if (color == NotePad.Notes.COLOR_MIST_LAVENDER) {
            return THEME_LAVENDER;
        }
        return THEME_WHITE;
    }

    /**
     * 将任意颜色整型值规范化为 6 个受支持的标准颜色常量之一（未知值回退至纯净白）。
     *
     * @param color 原始颜色整型值
     * @return 规范化后的 {@link NotePad.Notes} 颜色常量
     */
    public static int normalizeColor(int color) {
        return getTheme(color).colorValue;
    }

    /**
     * 获取卡片精调纸感填充底色。
     *
     * @param color 纸张色值常量
     * @return 对应的 ARGB 填充底色
     */
    public static int getFillColor(int color) {
        return getTheme(color).fillColor;
    }

    /**
     * 获取卡片精调细描边色。
     *
     * @param color 纸张色值常量
     * @return 对应的 ARGB 细描边色
     */
    public static int getStrokeColor(int color) {
        return getTheme(color).strokeColor;
    }

    /**
     * 获取卡片左侧强调色条颜色。
     *
     * @param color 纸张色值常量
     * @return 对应的 ARGB 强调色
     */
    public static int getAccentColor(int color) {
        return getTheme(color).accentColor;
    }

    /**
     * 获取卡片配色的展示名称字符串资源 ID。
     *
     * @param color 纸张色值常量
     * @return 主题名称字符串资源 ID
     */
    public static int getLabelResId(int color) {
        return getTheme(color).labelResId;
    }

    /**
     * 为笔记卡片容器应用常规纸感外观、按压涟漪与柔和阴影（未选中状态）。
     *
     * @param cardContainer 卡片根视图容器，为 {@code null} 时安全跳过
     * @param color         笔记纸张色值常量
     */
    public static void applyCardColor(View cardContainer, int color) {
        applyCardColor(cardContainer, color, false);
    }

    /**
     * 为笔记卡片容器应用 12dp 圆角纸感底色、细描边（选中态 2dp 深墨边框）、
     * API 23+ {@link RippleDrawable} 按压水波纹以及柔和 {@code elevation} 阴影裁剪。
     * <p>
     * 通过视图标签缓存已应用的配色与选中态，避免列表滚动重复绑定时反复重建 Drawable 与 Outline。
     *
     * @param cardContainer 卡片根视图容器，为 {@code null} 时安全跳过
     * @param color         笔记纸张色值常量
     * @param isSelected    是否处于批量多选选中状态
     */
    public static void applyCardColor(View cardContainer, int color, boolean isSelected) {
        if (cardContainer == null) {
            return;
        }
        CardTheme theme = getTheme(color);
        long stateToken = (((long) theme.colorValue) << 1) | (isSelected ? 1L : 0L);
        Object existingTag = cardContainer.getTag(R.id.card_container);
        Drawable existingBg = cardContainer.getBackground();
        if (existingTag instanceof Long
                && ((Long) existingTag).longValue() == stateToken
                && existingBg instanceof RippleDrawable) {
            return;
        }

        Context context = cardContainer.getContext();
        int strokeColor;
        int strokeWidth;
        int rippleColor;
        if (isSelected) {
            strokeColor = COLOR_SELECTED_STROKE;
            strokeWidth = Math.max(2, UiInsetsHelper.dpToPx(context, 2f));
            rippleColor = COLOR_SELECTED_RIPPLE;
        } else {
            strokeColor = theme.strokeColor;
            strokeWidth = Math.max(1, UiInsetsHelper.dpToPx(context, 1f));
            rippleColor = buildLowAlphaRippleColor(theme.accentColor);
        }

        float targetElevation = UiInsetsHelper.dpToPx(context, isSelected ? 3f : 1.5f);

        // 仅当由本方法创建过 RippleDrawable 时原地更新底层 GradientDrawable，避免重复分配与重设轮廓
        if (existingTag instanceof Long && existingBg instanceof RippleDrawable) {
            RippleDrawable ripple = (RippleDrawable) existingBg;
            if (ripple.getNumberOfLayers() > 0 && ripple.getDrawable(0) instanceof GradientDrawable) {
                GradientDrawable contentDrawable = (GradientDrawable) ripple.getDrawable(0);
                contentDrawable.setColor(theme.fillColor);
                contentDrawable.setStroke(strokeWidth, strokeColor);
                ripple.setColor(ColorStateList.valueOf(rippleColor));
                boolean wasSelected = ((((Long) existingTag).longValue() & 1L) != 0L);
                if (wasSelected != isSelected) {
                    cardContainer.setElevation(targetElevation);
                }
                cardContainer.setTag(R.id.card_container, Long.valueOf(stateToken));
                return;
            }
        }

        GradientDrawable contentDrawable = new GradientDrawable();
        contentDrawable.setShape(GradientDrawable.RECTANGLE);
        contentDrawable.setCornerRadius(UiInsetsHelper.dpToPx(context, CARD_CORNER_RADIUS_DP));
        contentDrawable.setColor(theme.fillColor);
        contentDrawable.setStroke(strokeWidth, strokeColor);

        RippleDrawable rippleDrawable = new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                contentDrawable,
                null
        );
        cardContainer.setBackground(rippleDrawable);
        cardContainer.setElevation(targetElevation);
        cardContainer.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        cardContainer.setClipToOutline(true);
        cardContainer.setTag(R.id.card_container, Long.valueOf(stateToken));
    }

    /**
     * 为卡片左侧 4dp 强调色条着色，与外层圆角容器协调配合。
     *
     * @param accentBar 左侧强调色条视图，为 {@code null} 时安全跳过
     * @param color     笔记纸张色值常量
     */
    public static void applyAccentBar(View accentBar, int color) {
        if (accentBar == null) {
            return;
        }
        CardTheme theme = getTheme(color);
        Object existingTag = accentBar.getTag(R.id.card_accent_bar);
        if (existingTag instanceof Integer && ((Integer) existingTag).intValue() == theme.colorValue) {
            return;
        }
        accentBar.setBackgroundColor(theme.accentColor);
        accentBar.setTag(R.id.card_accent_bar, Integer.valueOf(theme.colorValue));
    }

    /**
     * 为卡片内的分类/标签胶囊徽章应用与当前纸感主题相协调的底色、细描边与深色文字。
     *
     * @param badge 徽章文本视图，为 {@code null} 时安全跳过
     * @param color 当前卡片纸张色值常量
     */
    public static void applyChipBadgeStyle(TextView badge, int color) {
        if (badge == null) {
            return;
        }
        CardTheme theme = getTheme(color);
        Object existingTag = badge.getTag(R.id.text_category_badge);
        Drawable existingBg = badge.getBackground();
        if (existingTag instanceof Integer
                && ((Integer) existingTag).intValue() == theme.colorValue
                && existingBg instanceof GradientDrawable) {
            return;
        }

        Context context = badge.getContext();
        int strokeWidth = Math.max(1, UiInsetsHelper.dpToPx(context, 1f));
        if (existingTag instanceof Integer && existingBg instanceof GradientDrawable) {
            GradientDrawable bg = (GradientDrawable) existingBg;
            bg.setColor(theme.badgeBgColor);
            bg.setStroke(strokeWidth, theme.badgeStrokeColor);
            badge.setTextColor(theme.badgeTextColor);
            badge.setTag(R.id.text_category_badge, Integer.valueOf(theme.colorValue));
            return;
        }

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(UiInsetsHelper.dpToPx(context, 6f));
        bg.setColor(theme.badgeBgColor);
        bg.setStroke(strokeWidth, theme.badgeStrokeColor);
        badge.setBackground(bg);
        badge.setTextColor(theme.badgeTextColor);
        badge.setTag(R.id.text_category_badge, Integer.valueOf(theme.colorValue));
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
        Object existingTag = badgeView.getTag(R.id.text_todo_badge);
        Drawable existingBg = badgeView.getBackground();
        if (existingTag instanceof Boolean
                && ((Boolean) existingTag).booleanValue() == allCompleted
                && existingBg instanceof GradientDrawable) {
            return;
        }

        Context context = badgeView.getContext();
        int strokeWidth = Math.max(1, UiInsetsHelper.dpToPx(context, 1f));
        int bgColor = allCompleted ? 0xFFDCFCE7 : 0xFFFEF3C7;
        int strokeColor = allCompleted ? 0xFF86EFAC : 0xFFFDE68A;
        int textColor = allCompleted ? 0xFF15803D : 0xFFB45309;

        if (existingTag instanceof Boolean && existingBg instanceof GradientDrawable) {
            GradientDrawable bg = (GradientDrawable) existingBg;
            bg.setColor(bgColor);
            bg.setStroke(strokeWidth, strokeColor);
            badgeView.setTextColor(textColor);
            badgeView.setTag(R.id.text_todo_badge, Boolean.valueOf(allCompleted));
            return;
        }

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(UiInsetsHelper.dpToPx(context, 6f));
        bg.setColor(bgColor);
        bg.setStroke(strokeWidth, strokeColor);
        badgeView.setBackground(bg);
        badgeView.setTextColor(textColor);
        badgeView.setTag(R.id.text_todo_badge, Boolean.valueOf(allCompleted));
    }

    /**
     * 弹出纯 Platform SDK 构建的可视化 3×2 色卡网格选择对话框。
     * <p>
     * 每张色卡包含圆角纸感底色、左侧强调色条、主题名称与选中态蓝色边框及对勾标识；
     * 若传入 {@code currentColor == 0}，则视为混合多选态不预高亮某单一色卡。
     *
     * @param activity     宿主 Activity
     * @param currentColor 当前已选颜色常量（传 {@code 0} 表示无单一预选项）
     * @param listener     色卡点选回调
     */
    public static void showColorPickerDialog(final Activity activity,
                                             int currentColor,
                                             final OnColorSelectedListener listener) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        final boolean hasPreselection = (currentColor != 0);
        final int normalizedCurrent = hasPreselection ? normalizeColor(currentColor) : 0;

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int padH = UiInsetsHelper.dpToPx(activity, 18f);
        int padTop = UiInsetsHelper.dpToPx(activity, 18f);
        int padBottom = UiInsetsHelper.dpToPx(activity, 8f);
        root.setPadding(padH, padTop, padH, padBottom);

        // 标题与副标题引导
        TextView titleView = new TextView(activity);
        titleView.setText(R.string.color_picker_title);
        titleView.setTextColor(0xFF1A1A1A);
        titleView.setTextSize(17);
        titleView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        root.addView(titleView);

        TextView subtitleView = new TextView(activity);
        subtitleView.setText(R.string.color_picker_subtitle);
        subtitleView.setTextColor(0xFF666B75);
        subtitleView.setTextSize(12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = UiInsetsHelper.dpToPx(activity, 4f);
        subLp.bottomMargin = UiInsetsHelper.dpToPx(activity, 14f);
        root.addView(subtitleView, subLp);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(root)
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .create();

        // 构建 2 行 × 3 列可视化色卡网格
        int colCount = 3;
        int gapPx = UiInsetsHelper.dpToPx(activity, 10f);
        int totalThemes = ALL_THEMES.size();
        for (int rowStart = 0; rowStart < totalThemes; rowStart += colCount) {
            LinearLayout rowLayout = new LinearLayout(activity);
            rowLayout.setOrientation(LinearLayout.HORIZONTAL);
            rowLayout.setClipChildren(false);
            rowLayout.setClipToPadding(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (rowStart > 0) {
                rowLp.topMargin = gapPx;
            }

            for (int col = 0; col < colCount; col++) {
                int index = rowStart + col;
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
                if (col > 0) {
                    cellLp.leftMargin = gapPx;
                }
                if (index < totalThemes) {
                    final CardTheme theme = ALL_THEMES.get(index);
                    boolean isSelected = hasPreselection && (theme.colorValue == normalizedCurrent);
                    View swatchCard = buildColorSwatchTile(activity, theme, isSelected,
                            new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    dialog.dismiss();
                                    if (listener != null) {
                                        listener.onColorSelected(theme.colorValue);
                                    }
                                }
                            });
                    rowLayout.addView(swatchCard, cellLp);
                } else {
                    rowLayout.addView(new View(activity), cellLp);
                }
            }
            root.addView(rowLayout, rowLp);
        }

        if (dialog.getWindow() != null) {
            GradientDrawable dialogBg = new GradientDrawable();
            dialogBg.setShape(GradientDrawable.RECTANGLE);
            dialogBg.setCornerRadius(UiInsetsHelper.dpToPx(activity, 12f));
            dialogBg.setColor(0xFFFFFFFF);
            dialog.getWindow().setBackgroundDrawable(dialogBg);
        }

        dialog.show();
        UiInsetsHelper.applyResponsiveDialogWindow(dialog, 0.92f, 0, 0.80f);
        if (dialog.getButton(AlertDialog.BUTTON_NEGATIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(0xFF666B75);
        }
    }

    /**
     * 构建单张可视化色卡网格单元（圆角底色 + 左侧强调色条 + 名称 + 选中深墨框对勾）。
     *
     * @param context         上下文
     * @param theme           对应卡片主题
     * @param isSelected      是否为当前选中主题
     * @param onClickListener 点击事件回调
     * @return 构建完成的色卡视图
     */
    private static View buildColorSwatchTile(Context context,
                                             CardTheme theme,
                                             boolean isSelected,
                                             View.OnClickListener onClickListener) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setMinimumHeight(UiInsetsHelper.dpToPx(context, 72f));
        tile.setClickable(true);
        tile.setOnClickListener(onClickListener);

        GradientDrawable tileBg = new GradientDrawable();
        tileBg.setShape(GradientDrawable.RECTANGLE);
        tileBg.setCornerRadius(UiInsetsHelper.dpToPx(context, 10f));
        tileBg.setColor(theme.fillColor);
        int strokeWidth = Math.max(1, UiInsetsHelper.dpToPx(context, isSelected ? 2f : 1f));
        tileBg.setStroke(strokeWidth, isSelected ? COLOR_SELECTED_STROKE : theme.strokeColor);

        int rippleColor = isSelected
                ? COLOR_SELECTED_RIPPLE
                : buildLowAlphaRippleColor(theme.accentColor);
        tile.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), tileBg, null));
        tile.setElevation(UiInsetsHelper.dpToPx(context, isSelected ? 2f : 1f));
        tile.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        tile.setClipToOutline(true);

        // 左侧 4dp 强调色条（随外层圆角容器自然裁剪）
        View accentStrip = new View(context);
        accentStrip.setBackgroundColor(theme.accentColor);
        tile.addView(accentStrip, new LinearLayout.LayoutParams(
                UiInsetsHelper.dpToPx(context, 4f),
                LinearLayout.LayoutParams.MATCH_PARENT));

        // 右侧色卡内容区（顶部圆点+选中对勾，底部主题名）
        LinearLayout contentCol = new LinearLayout(context);
        contentCol.setOrientation(LinearLayout.VERTICAL);
        contentCol.setGravity(Gravity.CENTER_VERTICAL);
        int padH = UiInsetsHelper.dpToPx(context, 9f);
        int padV = UiInsetsHelper.dpToPx(context, 10f);
        contentCol.setPadding(padH, padV, padH, padV);

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        View dotView = new View(context);
        int dotSize = UiInsetsHelper.dpToPx(context, 10f);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(theme.accentColor);
        dotView.setBackground(dotBg);
        topRow.addView(dotView, new LinearLayout.LayoutParams(dotSize, dotSize));

        View spacer = new View(context);
        topRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1.0f));

        ImageView checkView = new ImageView(context);
        int checkSize = UiInsetsHelper.dpToPx(context, 16f);
        checkView.setImageResource(R.drawable.card_ic_check);
        checkView.setContentDescription(context.getString(R.string.color_picker_selected_desc));
        checkView.setVisibility(isSelected ? View.VISIBLE : View.INVISIBLE);
        topRow.addView(checkView, new LinearLayout.LayoutParams(checkSize, checkSize));

        contentCol.addView(topRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView labelView = new TextView(context);
        labelView.setText(theme.labelResId);
        labelView.setTextColor(theme.badgeTextColor);
        labelView.setTextSize(13f);
        labelView.setSingleLine(true);
        labelView.setEllipsize(TextUtils.TruncateAt.END);
        labelView.setTypeface(Typeface.create(Typeface.DEFAULT,
                isSelected ? Typeface.BOLD : Typeface.NORMAL));
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = UiInsetsHelper.dpToPx(context, 8f);
        contentCol.addView(labelView, labelLp);

        tile.addView(contentCol, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f));

        return tile;
    }

    /**
     * 基于主题强调色生成低透明度按压水波纹色值（alpha = 0x22）。
     *
     * @param accentColor 主题强调色 ARGB
     * @return 低透明度水波纹 ARGB 色值
     */
    private static int buildLowAlphaRippleColor(int accentColor) {
        return (accentColor & 0x00FFFFFF) | 0x22000000;
    }
}
