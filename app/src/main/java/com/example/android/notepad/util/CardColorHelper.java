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
 * Helper to manage card background colors, borders, selection highlights, and badge styles.
 */
public final class CardColorHelper {

    private CardColorHelper() {}

    /**
     * Applies dynamic per-note background color and matching subtle border to a card container.
     */
    public static void applyCardColor(View cardContainer, int color) {
        applyCardColor(cardContainer, color, false);
    }

    /**
     * Applies dynamic per-note background color, matching border, and optional multi-select highlight.
     */
    public static void applyCardColor(View cardContainer, int color, boolean isSelected) {
        if (cardContainer == null) {
            return;
        }
        float density = cardContainer.getResources().getDisplayMetrics().density;
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(12f * density);

        int fillColor = getFillColor(color);
        int strokeColor;
        int strokeWidth;

        if (isSelected) {
            strokeColor = 0xFF2563EB; // primary blue highlight
            strokeWidth = Math.max(2, (int) (2f * density));
        } else {
            strokeColor = getStrokeColor(color);
            strokeWidth = Math.max(1, (int) (1f * density));
        }

        drawable.setColor(fillColor);
        drawable.setStroke(strokeWidth, strokeColor);
        cardContainer.setBackgroundDrawable(drawable);
    }

    /**
     * Returns matching fill color for given paper/card color constant.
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
     * Returns matching subtle border color for given paper/card color constant.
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
     * Styles the todo progress badge with soft green when all tasks are done, or warm amber otherwise.
     */
    public static void applyTodoBadgeStyle(TextView badgeView, boolean allCompleted) {
        if (badgeView == null) {
            return;
        }
        float density = badgeView.getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(10f * density);
        if (allCompleted) {
            bg.setColor(0xFFDCFCE7);
            bg.setStroke(Math.max(1, (int) (1f * density)), 0xFF86EFAC);
            badgeView.setTextColor(0xFF15803D);
        } else {
            bg.setColor(0xFFFEF3C7);
            bg.setStroke(Math.max(1, (int) (1f * density)), 0xFFFDE68A);
            badgeView.setTextColor(0xFFB45309);
        }
        badgeView.setBackgroundDrawable(bg);
    }
}
