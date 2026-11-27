/*
 * Copyright (C) 2026 NotePad Modernization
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
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.example.android.notepad.R;
import com.example.android.notepad.util.PaperDialogHelper;
import com.example.android.notepad.util.UiInsetsHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * 笔记分类选择弹窗（纯 Android Platform SDK 纸墨极简风实现）。
 * <p>
 * 用于 {@link com.example.android.notepad.NoteEditor} 中为单条笔记快速选择归类：
 * <ul>
 *   <li>顶部标题栏右侧提供“+ 添加分类”胶囊按钮，可弹出纸墨风输入框新增自定义分类并直接归类；</li>
 *   <li>主体采用 {@code #F7F7F8} 纸面外壳包裹 {@code #FFFFFF} 分组圆角卡片，依次展示
 *       “未分类”、系统“预设分类”（工作/生活/学习/灵感/待办）及已有“自定义分类”；</li>
 *   <li>点选任意项即刻生效归类并关闭弹窗，当前已选分类以暖黄底色（{@code #FFF4D9}）与墨黑勾选标识呈现。</li>
 * </ul>
 */
public final class CategoryPickerDialog {

    /**
     * 分类选择完成后的回调接口。
     */
    public interface OnCategorySelectedListener {
        /**
         * 用户选定或新建并应用某个分类时触发。
         *
         * @param categoryName 目标分类名称；空字符串 {@code ""} 表示“未分类”
         */
        void onCategorySelected(String categoryName);
    }

    private CategoryPickerDialog() {
    }

    /**
     * 读取资源中定义的预设分类列表。
     *
     * @param context 上下文对象
     * @return 去重且去除空白项后的预设分类列表
     */
    public static List<String> getPresetCategories(Context context) {
        List<String> presets = new ArrayList<String>();
        String[] raw = context.getResources().getStringArray(R.array.preset_categories);
        for (String item : raw) {
            if (item != null) {
                String trimmed = item.trim();
                if (trimmed.length() > 0 && !presets.contains(trimmed)) {
                    presets.add(trimmed);
                }
            }
        }
        return presets;
    }

    /**
     * 展示分类选择弹窗，支持直接选择“未分类”、预设分类、自定义分类，或点击右上角新增分类。
     *
     * @param activity        宿主 Activity
     * @param currentCategory 当前笔记所属分类（{@code null} 或空字符串代表“未分类”）
     * @param listener        用户选定或新建分类后的回调监听器
     */
    public static void show(final Activity activity,
                            final String currentCategory,
                            final OnCategorySelectedListener listener) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        final String activeCategory = (currentCategory == null) ? "" : currentCategory.trim();
        final List<String> presetCategories = getPresetCategories(activity);
        final List<String> mergedExisting = NotebookHubDialog.getMergedNotebooks(
                activity, activity.getContentResolver());

        // 过滤掉已包含在预设分类中的自定义分类，避免重复展示
        final List<String> customCategories = new ArrayList<String>();
        for (String name : mergedExisting) {
            if (!presetCategories.contains(name) && !customCategories.contains(name)) {
                customCategories.add(name);
            }
        }
        // 若当前笔记带有未落库的初始自定义分类（例如 EXTRA_INITIAL_CATEGORY），确保其可见且可勾选
        if (activeCategory.length() > 0
                && !presetCategories.contains(activeCategory)
                && !customCategories.contains(activeCategory)) {
            customCategories.add(0, activeCategory);
        }

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        // 外层纸墨圆角外壳（12dp 圆角 + #F7F7F8 底色 + 1dp #ECEEF2 描边）
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable rootBg = new GradientDrawable();
        rootBg.setShape(GradientDrawable.RECTANGLE);
        rootBg.setCornerRadius(UiInsetsHelper.dpToPx(activity, 12f));
        rootBg.setColor(0xFFF7F7F8);
        int rootStroke = Math.max(1, UiInsetsHelper.dpToPx(activity, 1f));
        rootBg.setStroke(rootStroke, 0xFFECEEF2);
        root.setBackground(rootBg);
        root.setPadding(rootStroke, rootStroke, rootStroke, rootStroke);
        root.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        root.setClipToOutline(true);

        // 1. 顶部标题栏：左侧标题 + 右上角“+ 添加分类”纸墨胶囊按钮
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(
                UiInsetsHelper.dpToPx(activity, 18f),
                UiInsetsHelper.dpToPx(activity, 12f),
                UiInsetsHelper.dpToPx(activity, 14f),
                UiInsetsHelper.dpToPx(activity, 10f));

        TextView titleView = new TextView(activity);
        titleView.setText(R.string.dialog_category_picker_title);
        titleView.setTextColor(0xFF1A1A1A);
        titleView.setTextSize(17);
        titleView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        headerRow.addView(titleView, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView btnAddCategory = createAddCategoryButton(activity);
        btnAddCategory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAddCategoryDialog(activity, dialog, presetCategories, mergedExisting, listener);
            }
        });
        headerRow.addView(btnAddCategory);
        root.addView(headerRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 2. 中部可滚动分类选择区
        ScrollView scrollView = new ScrollView(activity);
        scrollView.setVerticalScrollBarEnabled(false);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int contentPadH = UiInsetsHelper.dpToPx(activity, 16f);
        content.setPadding(contentPadH, UiInsetsHelper.dpToPx(activity, 4f),
                contentPadH, UiInsetsHelper.dpToPx(activity, 14f));

        // 2.1 未分类卡片（支持一键设为未分类）
        LinearLayout uncategorizedCard = createCardContainer(activity);
        View uncategorizedRow = createCategoryRow(
                activity,
                R.drawable.sidebar_ic_uncategorized,
                activity.getString(R.string.filter_category_uncategorized),
                activity.getString(R.string.dialog_category_uncategorized_subtitle),
                activeCategory.length() == 0,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (listener != null) {
                            listener.onCategorySelected("");
                        }
                        Toast.makeText(activity, R.string.dialog_category_uncategorized_toast,
                                Toast.LENGTH_SHORT).show();
                    }
                });
        uncategorizedCard.addView(uncategorizedRow);
        content.addView(uncategorizedCard, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 2.2 预设分类分组
        if (!presetCategories.isEmpty()) {
            content.addView(createSectionLabel(activity,
                    activity.getString(R.string.dialog_category_section_preset)));

            LinearLayout presetCard = createCardContainer(activity);
            for (int i = 0; i < presetCategories.size(); i++) {
                final String presetName = presetCategories.get(i);
                if (i > 0) {
                    presetCard.addView(createRowDivider(activity));
                }
                View row = createCategoryRow(
                        activity,
                        R.drawable.sidebar_ic_folder,
                        presetName,
                        null,
                        presetName.equals(activeCategory),
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                dialog.dismiss();
                                if (listener != null) {
                                    listener.onCategorySelected(presetName);
                                }
                                Toast.makeText(activity,
                                        activity.getString(R.string.dialog_category_selected_toast, presetName),
                                        Toast.LENGTH_SHORT).show();
                            }
                        });
                presetCard.addView(row);
            }
            content.addView(presetCard, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        // 2.3 自定义分类分组（仅当存在非预设自定义分类时展示）
        if (!customCategories.isEmpty()) {
            content.addView(createSectionLabel(activity,
                    activity.getString(R.string.dialog_category_section_custom)));

            LinearLayout customCard = createCardContainer(activity);
            for (int i = 0; i < customCategories.size(); i++) {
                final String customName = customCategories.get(i);
                if (i > 0) {
                    customCard.addView(createRowDivider(activity));
                }
                View row = createCategoryRow(
                        activity,
                        R.drawable.sidebar_ic_folder,
                        customName,
                        null,
                        customName.equals(activeCategory),
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                dialog.dismiss();
                                if (listener != null) {
                                    listener.onCategorySelected(customName);
                                }
                                Toast.makeText(activity,
                                        activity.getString(R.string.dialog_category_selected_toast, customName),
                                        Toast.LENGTH_SHORT).show();
                            }
                        });
                customCard.addView(row);
            }
            content.addView(customCard, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        scrollView.addView(content);
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1.0f));

        // 3. 底部取消操作栏（内缩 14dp 细线 + 水波纹反馈）
        root.addView(createRowDivider(activity));

        TextView btnCancel = new TextView(activity);
        btnCancel.setText(R.string.dialog_delete_cancel);
        btnCancel.setTextColor(0xFF666B75);
        btnCancel.setTextSize(14);
        btnCancel.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        btnCancel.setGravity(Gravity.CENTER);
        btnCancel.setMinHeight(UiInsetsHelper.dpToPx(activity, 48f));
        btnCancel.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x141F1F23), null, new ColorDrawable(0xFFFFFFFF)));
        btnCancel.setClickable(true);
        btnCancel.setFocusable(true);
        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        root.addView(btnCancel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        dialog.setContentView(root);
        dialog.show();
        UiInsetsHelper.applyResponsiveDialogWindow(dialog, 0.90f, 440, 0.78f);
    }

    /**
     * 弹出独立的新增分类输入框，校验通过后持久化保存并立即归类当前笔记。
     *
     * @param activity         宿主 Activity
     * @param parentDialog     外层分类选择弹窗（新增成功后一并关闭）
     * @param presetCategories 系统预设分类列表（用于区分是否属于新创建的自定义分类）
     * @param existingCustom   已有自定义/数据库分类列表
     * @param listener         归类结果回调监听器
     */
    private static void showAddCategoryDialog(final Activity activity,
                                              final Dialog parentDialog,
                                              final List<String> presetCategories,
                                              final List<String> existingCustom,
                                              final OnCategorySelectedListener listener) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        int padH = UiInsetsHelper.dpToPx(activity, 20f);
        int padTop = UiInsetsHelper.dpToPx(activity, 12f);
        container.setPadding(padH, padTop, padH, UiInsetsHelper.dpToPx(activity, 4f));

        final EditText input = PaperDialogHelper.createPaperEditText(
                activity, activity.getString(R.string.dialog_category_add_hint), null);
        container.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        final AlertDialog addDialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.dialog_category_add_title)
                .setView(container)
                .setPositiveButton(R.string.button_ok, null)
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .create();

        if (addDialog.getWindow() != null) {
            addDialog.getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        addDialog.show();
        PaperDialogHelper.applyPaperStyle(addDialog, activity);

        Button positiveBtn = addDialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positiveBtn != null) {
            positiveBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    String name = input.getText().toString().trim();
                    if (name.length() == 0) {
                        Toast.makeText(activity, R.string.dialog_category_add_empty_error,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    boolean alreadyKnown = presetCategories.contains(name)
                            || existingCustom.contains(name);
                    boolean savedNew = NotebookHubDialog.saveCustomNotebook(activity, name);
                    addDialog.dismiss();
                    if (parentDialog != null && parentDialog.isShowing()) {
                        parentDialog.dismiss();
                    }
                    if (listener != null) {
                        listener.onCategorySelected(name);
                    }
                    if (savedNew && !alreadyKnown) {
                        Toast.makeText(activity,
                                activity.getString(R.string.dialog_category_add_created_toast, name),
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(activity,
                                activity.getString(R.string.dialog_category_selected_toast, name),
                                Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
        input.requestFocus();
    }

    /**
     * 构建弹窗右上角“+ 添加分类”纸墨胶囊操作按钮。
     * <p>
     * 注意先设置 {@link RippleDrawable} 背景再显式设置四边内边距，
     * 避免外层装饰 Drawable 覆写水平内边距导致文字贴边裁切。
     *
     * @param context 上下文对象
     * @return 构建完成的右上角胶囊按钮视图
     */
    private static TextView createAddCategoryButton(Context context) {
        TextView btn = new TextView(context);
        btn.setText(R.string.dialog_category_add_action);
        btn.setTextColor(0xFF1A1A1A);
        btn.setTextSize(13);
        btn.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        btn.setGravity(Gravity.CENTER);
        btn.setSingleLine(true);

        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setShape(GradientDrawable.RECTANGLE);
        pillBg.setCornerRadius(UiInsetsHelper.dpToPx(context, 16f));
        pillBg.setColor(0xFFF2F3F5);
        pillBg.setStroke(Math.max(1, UiInsetsHelper.dpToPx(context, 1f)), 0xFFE5E7EB);
        btn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x141F1F23), pillBg, null));

        // 必须在 setBackground 之后设置 padding，确保 12dp 水平内边距不被覆盖
        btn.setMinHeight(UiInsetsHelper.dpToPx(context, 36f));
        btn.setPadding(
                UiInsetsHelper.dpToPx(context, 12f),
                UiInsetsHelper.dpToPx(context, 6f),
                UiInsetsHelper.dpToPx(context, 12f),
                UiInsetsHelper.dpToPx(context, 6f));

        btn.setClickable(true);
        btn.setFocusable(true);
        return btn;
    }

    /**
     * 构建分组小标题视图（如“预设分类”、“自定义分类”）。
     *
     * @param context 上下文对象
     * @param title   分组标题文本
     * @return 分组标题文本视图
     */
    private static TextView createSectionLabel(Context context, String title) {
        TextView label = new TextView(context);
        label.setText(title);
        label.setTextColor(0xFF666B75);
        label.setTextSize(12);
        label.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiInsetsHelper.dpToPx(context, 14f);
        lp.bottomMargin = UiInsetsHelper.dpToPx(context, 6f);
        lp.leftMargin = UiInsetsHelper.dpToPx(context, 4f);
        label.setLayoutParams(lp);
        return label;
    }

    /**
     * 创建单条可点击分类选项行（18dp 单色矢量图标 + 暖黄选中底色 + 至少 48dp 触控高度）。
     *
     * @param context    上下文对象
     * @param iconResId  左侧单色矢量图标资源 ID
     * @param label      分类显示名称
     * @param subtitle   可选辅助说明文本（为 {@code null} 时不展示）
     * @param isSelected 是否为当前笔记已选中的分类
     * @param onClick    点击归类回调
     * @return 构建完成的分类列表行视图
     */
    private static View createCategoryRow(Context context,
                                          int iconResId,
                                          String label,
                                          String subtitle,
                                          boolean isSelected,
                                          View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(UiInsetsHelper.dpToPx(context, 48f));
        row.setPadding(
                UiInsetsHelper.dpToPx(context, 14f),
                UiInsetsHelper.dpToPx(context, 12f),
                UiInsetsHelper.dpToPx(context, 14f),
                UiInsetsHelper.dpToPx(context, 12f));

        ColorDrawable contentBg = isSelected ? new ColorDrawable(0xFFFFF4D9) : null;
        ColorDrawable maskBg = new ColorDrawable(0xFFFFFFFF);
        row.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x141F1F23), contentBg, maskBg));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(onClick);

        ImageView iconView = new ImageView(context);
        iconView.setImageResource(iconResId);
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconView.setColorFilter(isSelected ? 0xFF1A1A1A : 0xFF555B66, PorterDuff.Mode.SRC_IN);
        int iconSize = UiInsetsHelper.dpToPx(context, 18f);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.rightMargin = UiInsetsHelper.dpToPx(context, 12f);
        row.addView(iconView, iconLp);

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView nameView = new TextView(context);
        nameView.setText(label);
        nameView.setTextSize(15);
        nameView.setTextColor(0xFF1A1A1A);
        nameView.setTypeface(Typeface.create(Typeface.DEFAULT,
                isSelected ? Typeface.BOLD : Typeface.NORMAL));
        nameView.setSingleLine(true);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(nameView);

        if (!TextUtils.isEmpty(subtitle)) {
            TextView subView = new TextView(context);
            subView.setText(subtitle);
            subView.setTextSize(12);
            subView.setTextColor(0xFF666B75);
            subView.setSingleLine(true);
            subView.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(subView);
        }
        row.addView(textCol);

        if (isSelected) {
            ImageView checkView = new ImageView(context);
            checkView.setImageResource(R.drawable.card_ic_check);
            checkView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int checkSize = UiInsetsHelper.dpToPx(context, 18f);
            LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(checkSize, checkSize);
            checkLp.leftMargin = UiInsetsHelper.dpToPx(context, 8f);
            row.addView(checkView, checkLp);
        }

        return row;
    }

    /**
     * 创建白色圆角分组卡片容器（10dp 圆角 + 1dp #ECEEF2 极细描边）。
     *
     * @param context 上下文对象
     * @return 带圆角与细边框的垂直线性容器
     */
    private static LinearLayout createCardContainer(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(UiInsetsHelper.dpToPx(context, 10f));
        bg.setColor(0xFFFFFFFF);
        int strokeWidth = Math.max(1, UiInsetsHelper.dpToPx(context, 1f));
        bg.setStroke(strokeWidth, 0xFFECEEF2);
        card.setBackground(bg);
        card.setPadding(strokeWidth, strokeWidth, strokeWidth, strokeWidth);
        card.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        card.setClipToOutline(true);
        return card;
    }

    /**
     * 创建分组卡片或底栏内部的细分割线视图（左右各内缩 14dp）。
     *
     * @param context 上下文对象
     * @return 1dp 高度的纸墨浅灰细线
     */
    private static View createRowDivider(Context context) {
        View divider = new View(context);
        divider.setBackgroundColor(0xFFECEEF2);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, UiInsetsHelper.dpToPx(context, 1f)));
        int marginH = UiInsetsHelper.dpToPx(context, 14f);
        lp.leftMargin = marginH;
        lp.rightMargin = marginH;
        divider.setLayoutParams(lp);
        return divider;
    }
}
