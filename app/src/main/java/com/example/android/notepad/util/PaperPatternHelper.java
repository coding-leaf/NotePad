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
import android.content.SharedPreferences;

import com.example.android.notepad.NotePad;

/**
 * 编辑器信纸底纹偏好管理工具类。
 * <p>
 * 支持 3 种克制的现代信纸底纹模式：纯净无纹（默认）、极细横线与柔和点阵，
 * 通过独立的 {@link SharedPreferences}（{@value #PREFS_NAME}）持久化，供
 * {@link com.example.android.notepad.NoteEditor.LinedEditText} 复用绘制。
 */
public final class PaperPatternHelper {

    /** 编辑器外观偏好文件名。 */
    public static final String PREFS_NAME = "notepad_editor_prefs";

    /** 信纸底纹偏好存储键。 */
    public static final String PREF_KEY_PAPER_PATTERN = "paper_pattern";

    /** 纯净无纹模式（默认）。 */
    public static final int PATTERN_PLAIN = 0;

    /** 极细横线信纸模式。 */
    public static final int PATTERN_LINED = 1;

    /** 克制点阵网格模式。 */
    public static final int PATTERN_DOTS = 2;

    /** 雾霭紫纸张色值常量（直接引用数据库契约常量，保持 6 色主题单一数据源）。 */
    public static final int COLOR_MIST_LAVENDER = NotePad.Notes.COLOR_MIST_LAVENDER;

    private PaperPatternHelper() {
    }

    /**
     * 读取用户当前持久化的信纸底纹模式，未设置或非法值时默认返回 {@link #PATTERN_PLAIN}。
     *
     * @param context 上下文对象
     * @return 规范化后的底纹模式常量（{@link #PATTERN_PLAIN}/{@link #PATTERN_LINED}/{@link #PATTERN_DOTS}）
     */
    public static int getPaperPattern(Context context) {
        if (context == null) {
            return PATTERN_PLAIN;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int raw = prefs.getInt(PREF_KEY_PAPER_PATTERN, PATTERN_PLAIN);
        return normalizePattern(raw);
    }

    /**
     * 持久化保存用户选择的信纸底纹模式。
     *
     * @param context 上下文对象
     * @param pattern 目标底纹模式常量
     */
    public static void setPaperPattern(Context context, int pattern) {
        if (context == null) {
            return;
        }
        int normalized = normalizePattern(pattern);
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(PREF_KEY_PAPER_PATTERN, normalized)
                .apply();
    }

    /**
     * 将任意整数模式值规范化到合法枚举范围内。
     *
     * @param pattern 原始底纹模式值
     * @return 合法的底纹模式常量
     */
    public static int normalizePattern(int pattern) {
        if (pattern == PATTERN_LINED || pattern == PATTERN_DOTS) {
            return pattern;
        }
        return PATTERN_PLAIN;
    }

    /**
     * 根据当前纸张背景色返回与之视觉协调的极细横线/点阵绘制色值。
     *
     * @param paperBgColor 当前纸张背景 ARGB 色值
     * @return 半透明柔和底纹画笔 ARGB 色值
     */
    public static int resolvePatternColor(int paperBgColor) {
        if (paperBgColor == NotePad.Notes.COLOR_WARM_YELLOW) {
            return 0x26B45309;
        } else if (paperBgColor == NotePad.Notes.COLOR_EYE_GREEN) {
            return 0x24047857;
        } else if (paperBgColor == NotePad.Notes.COLOR_GEEK_BLUE) {
            return 0x241D4ED8;
        } else if (paperBgColor == NotePad.Notes.COLOR_CORAL_PINK) {
            return 0x24BE123C;
        } else if (paperBgColor == COLOR_MIST_LAVENDER) {
            return 0x246D28D9;
        }
        return 0x2294A3B8;
    }
}
