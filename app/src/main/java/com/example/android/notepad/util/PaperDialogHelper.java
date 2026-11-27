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

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;

/**
 * 纸墨极简风系统弹窗（{@link AlertDialog}）与输入框统一样式辅助类。
 * <p>
 * 负责在弹窗展示后统一注入 {@code 12dp} 圆角纯白卡片背景、{@code 1dp #ECEEF2} 细描边、
 * 响应式窗口宽高自适应以及纸墨语义化按钮文字配色，同时提供统一样式的单行纸墨输入框构建方法，
 * 避免在多个 Activity 与 Widget 中重复拼装弹窗视觉代码。
 */
public final class PaperDialogHelper {

    /** 纯静态工具类禁止实例化。 */
    private PaperDialogHelper() {}

    /**
     * 为已展示的 {@link AlertDialog} 应用纸墨风圆角窗口背景、响应式尺寸及按钮文字样式（默认非破坏性操作）。
     * <p>
     * 必须在 {@link AlertDialog#show()} 之后调用，以确保系统按钮实例已创建完成。
     *
     * @param dialog  已显示的 {@link AlertDialog} 实例
     * @param context 用于尺寸换算的上下文对象
     */
    public static void applyPaperStyle(AlertDialog dialog, Context context) {
        applyPaperStyle(dialog, context, false);
    }

    /**
     * 为已展示的 {@link AlertDialog} 应用纸墨风圆角窗口背景、响应式尺寸及按钮文字样式。
     * <p>
     * 必须在 {@link AlertDialog#show()} 之后调用：
     * <ul>
     *   <li>窗口背景设为 {@code 12dp} 圆角纯白（{@code #FFFFFF}）配 {@code 1dp #ECEEF2} 描边；</li>
     *   <li>调用 {@link UiInsetsHelper#applyResponsiveDialogWindow} 限制安全视口宽高上限；</li>
     *   <li>确认按钮（Positive）按是否破坏性操作设为警示红（{@code #DC2626}）或主墨黑（{@code #1F1F23}）并加粗，
     *       取消/中性按钮设为次级灰（{@code #666B75}）。</li>
     * </ul>
     *
     * @param dialog              已显示的 {@link AlertDialog} 实例
     * @param context             用于尺寸换算的上下文对象
     * @param destructivePositive {@code true} 表示确认操作具有不可逆破坏性（如彻底删除），正向按钮显示警示红
     */
    public static void applyPaperStyle(AlertDialog dialog, Context context, boolean destructivePositive) {
        if (dialog == null) {
            return;
        }
        Context resContext = (context != null) ? context : dialog.getContext();
        Window window = dialog.getWindow();
        if (window != null && resContext != null) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(UiInsetsHelper.dpToPx(resContext, 12f));
            bg.setColor(0xFFFFFFFF);
            bg.setStroke(Math.max(1, UiInsetsHelper.dpToPx(resContext, 1f)), 0xFFECEEF2);
            window.setBackgroundDrawable(bg);
        }

        UiInsetsHelper.applyResponsiveDialogWindow(dialog, 0.90f, 0, 0.80f);

        Button positiveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positiveBtn != null) {
            positiveBtn.setTextColor(destructivePositive ? 0xFFDC2626 : 0xFF1F1F23);
            positiveBtn.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        }
        Button negativeBtn = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (negativeBtn != null) {
            negativeBtn.setTextColor(0xFF666B75);
        }
        Button neutralBtn = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (neutralBtn != null) {
            neutralBtn.setTextColor(0xFF666B75);
        }
    }

    /**
     * 创建符合纸墨极简规范的单行圆角输入框（{@code 10dp} 圆角 {@code #F7F7F8} 填充 + {@code 1dp #E5E7EB} 描边）。
     *
     * @param context     上下文对象
     * @param hint        可选占位提示文案（为 {@code null} 时不设置）
     * @param initialText 可选初始文本内容（为 {@code null} 时不设置）
     * @return 配置好纸墨外观与内边距的单行 {@link EditText}
     */
    public static EditText createPaperEditText(Context context, String hint, String initialText) {
        EditText editText = new EditText(context);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(UiInsetsHelper.dpToPx(context, 10f));
        bg.setColor(0xFFF7F7F8);
        bg.setStroke(Math.max(1, UiInsetsHelper.dpToPx(context, 1f)), 0xFFE5E7EB);
        editText.setBackground(bg);

        int padH = UiInsetsHelper.dpToPx(context, 12f);
        int padV = UiInsetsHelper.dpToPx(context, 10f);
        editText.setPadding(padH, padV, padH, padV);
        editText.setSingleLine(true);
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editText.setTextColor(0xFF1A1A1A);
        editText.setHintTextColor(0xFF999EA8);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);

        if (hint != null) {
            editText.setHint(hint);
        }
        if (initialText != null) {
            editText.setText(initialText);
            editText.setSelection(initialText.length());
        }
        return editText;
    }
}
