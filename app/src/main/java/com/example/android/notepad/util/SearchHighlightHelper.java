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
 * 搜索关键词高亮工具类。
 * <p>
 * 用于在 {@link com.example.android.notepad.NotesList} 列表卡片的标题与摘要中，
 * 对用户输入的检索关键词进行大小写不敏感匹配，并以纸墨暖黄底色与加粗主墨文字进行高亮展示。
 */
public final class SearchHighlightHelper {

    /** 搜索命中词背景高亮色（纸墨暖黄 {@code #FFF4D9}）。 */
    public static final int HIGHLIGHT_BG_COLOR = 0xFFFFF4D9;

    /** 搜索命中词前景文字色（纸墨主墨 {@code #1A1A1A}）。 */
    public static final int HIGHLIGHT_FG_COLOR = 0xFF1A1A1A;

    /** 纯静态工具类禁止实例化。 */
    private SearchHighlightHelper() {}

    /**
     * 对源文本中所有匹配搜索关键词的片段施加纸墨暖黄背景（{@code #FFF4D9}）与粗体主墨文字（{@code #1A1A1A}）高亮。
     * <p>
     * 若 {@code text} 为 {@code null} 返回空串；若关键词为空白、长度超过源文本或未命中任何匹配，
     * 则原样返回源字符串以节省 {@link SpannableString} 分配开销。
     *
     * @param text 待高亮处理的源文本（如便签标题或摘要）
     * @param query 用户输入的搜索关键词
     * @return 带高亮样式的 {@link CharSequence}；无匹配或无需高亮时返回原文本或空串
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

        // 延迟创建 SpannableString，仅在至少命中一次匹配时才分配富文本对象
        SpannableString spannable = null;
        for (int i = 0; i <= textLen - queryLen; ) {
            if (text.regionMatches(true, i, trimmedQuery, 0, queryLen)) {
                if (spannable == null) {
                    spannable = new SpannableString(text);
                }
                int end = i + queryLen;
                spannable.setSpan(new BackgroundColorSpan(HIGHLIGHT_BG_COLOR),
                        i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                spannable.setSpan(new ForegroundColorSpan(HIGHLIGHT_FG_COLOR),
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
