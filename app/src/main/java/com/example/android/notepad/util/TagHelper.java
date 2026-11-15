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

import android.content.ContentResolver;
import android.database.Cursor;

import com.example.android.notepad.NotePad;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Normalizes, serializes, formats, and builds exact SQLite boundary filters for
 * structured multi-tags stored in {@link NotePad.Notes#COLUMN_NAME_TAGS}.
 */
public final class TagHelper {

    public static final int MAX_TAG_LENGTH = 20;

    private TagHelper() {}

    /**
     * Parses a comma-delimited tag string into a deduplicated, normalized list.
     */
    public static List<String> parseTags(String rawCsv) {
        if (rawCsv == null || rawCsv.length() == 0) {
            return new ArrayList<String>();
        }
        return normalizeTags(Arrays.asList(rawCsv.split("[,\\uFF0C]")));
    }

    /**
     * Normalizes a collection of raw tag strings: splits by ASCII or full-width commas,
     * collapses newlines/tabs, trims whitespace, strips leading '#', enforces max length,
     * and deduplicates while preserving insertion order.
     */
    public static List<String> normalizeTags(Collection<String> rawTags) {
        Set<String> normalized = new LinkedHashSet<String>();
        if (rawTags == null || rawTags.isEmpty()) {
            return new ArrayList<String>();
        }
        for (String raw : rawTags) {
            if (raw == null) {
                continue;
            }
            String[] tokens = raw.split("[,\\uFF0C]");
            for (int i = 0; i < tokens.length; i++) {
                String token = normalizeSingleToken(tokens[i]);
                if (token.length() > 0) {
                    normalized.add(token);
                }
            }
        }
        return new ArrayList<String>(normalized);
    }

    /**
     * Serializes a collection of tags into a normalized comma-delimited string
     * without leading or trailing commas.
     */
    public static String serializeTags(Collection<String> tags) {
        List<String> normalized = normalizeTags(tags);
        if (normalized.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < normalized.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(normalized.get(i));
        }
        return sb.toString();
    }

    /**
     * Formats stored CSV tags for compact UI display (e.g. "#work  #ideas +2").
     * Returns "" when no valid tags exist.
     */
    public static String formatTagsForDisplay(String rawCsv, int maxTags) {
        List<String> tags = parseTags(rawCsv);
        if (tags.isEmpty()) {
            return "";
        }
        int limit = (maxTags > 0) ? Math.min(maxTags, tags.size()) : tags.size();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < limit; i++) {
            if (i > 0) {
                sb.append("  ");
            }
            sb.append('#').append(tags.get(i));
        }
        if (tags.size() > limit) {
            sb.append(" +").append(tags.size() - limit);
        }
        return sb.toString();
    }

    /**
     * Returns an SQLite selection clause performing exact comma-boundary tag matching
     * so searching for "work" never falsely matches "workspace".
     */
    public static String buildExactTagSelection() {
        return "((',' || " + NotePad.Notes.COLUMN_NAME_TAGS + " || ',') LIKE ? ESCAPE '\\')";
    }

    /**
     * Builds the escaped LIKE argument corresponding to {@link #buildExactTagSelection()}.
     */
    public static String buildExactTagSelectionArg(String tag) {
        String normalized = normalizeSingleToken(tag);
        if (normalized.length() == 0) {
            return "%,,%";
        }
        StringBuilder escaped = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c == '\\' || c == '%' || c == '_') {
                escaped.append('\\');
            }
            escaped.append(c);
        }
        return "%," + escaped.toString() + ",%";
    }

    /**
     * Queries active notes and returns distinct normalized tags ordered by most recent note usage.
     */
    public static List<String> queryDistinctTags(ContentResolver resolver) {
        if (resolver == null) {
            return new ArrayList<String>();
        }
        Set<String> distinct = new LinkedHashSet<String>();
        Cursor cursor = resolver.query(
                NotePad.Notes.CONTENT_URI,
                new String[] { NotePad.Notes.COLUMN_NAME_TAGS },
                NotePad.Notes.COLUMN_NAME_STATUS + " = ? AND "
                        + NotePad.Notes.COLUMN_NAME_TAGS + " != ''",
                new String[] { String.valueOf(NotePad.Notes.STATUS_ACTIVE) },
                NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " DESC"
        );
        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    String raw = cursor.getString(0);
                    List<String> parsed = parseTags(raw);
                    distinct.addAll(parsed);
                }
            } finally {
                cursor.close();
            }
        }
        return new ArrayList<String>(distinct);
    }

    private static String normalizeSingleToken(String raw) {
        if (raw == null) {
            return "";
        }
        String token = raw.replaceAll("[\\r\\n\\t]+", " ").trim();
        while (token.startsWith("#")) {
            token = token.substring(1).trim();
        }
        token = token.replaceAll(" +", " ");
        if (token.length() > MAX_TAG_LENGTH) {
            token = token.substring(0, MAX_TAG_LENGTH).trim();
        }
        return token;
    }
}
