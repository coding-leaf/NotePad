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

import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;

/**
 * Helper to highlight search keywords in note titles and bodies.
 */
public final class SearchHighlightHelper {

    private SearchHighlightHelper() {}

    /**
     * Highlights search keywords with soft blue background and bold royal blue text.
     *
     * @param text The source text.
     * @param query The search query.
     * @return Formatted CharSequence with SpannableString highlights, or original text.
     */
    public static CharSequence highlight(String text, String query) {
        if (text == null) {
            return "";
        }
        if (query == null || query.trim().length() == 0) {
            return text;
        }

        String trimmedQuery = query.trim();
        int queryLen = trimmedQuery.length();
        int textLen = text.length();
        if (queryLen > textLen) {
            return text;
        }

        SpannableString spannable = null;
        for (int i = 0; i <= textLen - queryLen; ) {
            if (text.regionMatches(true, i, trimmedQuery, 0, queryLen)) {
                if (spannable == null) {
                    spannable = new SpannableString(text);
                }
                int end = i + queryLen;
                spannable.setSpan(new BackgroundColorSpan(0xFFDBEAFE),
                        i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                spannable.setSpan(new ForegroundColorSpan(0xFF2563EB),
                        i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                spannable.setSpan(new StyleSpan(Typeface.BOLD),
                        i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                i += queryLen;
            } else {
                i++;
            }
        }
        return (spannable != null) ? spannable : text;
    }
}
