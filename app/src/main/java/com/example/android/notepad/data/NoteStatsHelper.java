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

package com.example.android.notepad.data;

import android.content.ContentResolver;
import android.database.Cursor;

import com.example.android.notepad.NotePad;
import com.example.android.notepad.util.TodoHelper;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Aggregates knowledge lifecycle statistics: 112-day (16 weeks x 7 days) calendar bucketing,
 * continuous record streaks, character counts, and todo completion rates.
 */
public final class NoteStatsHelper {

    public static final int WEEKS = 16;
    public static final int DAYS_PER_WEEK = 7;
    public static final int TOTAL_DAYS = WEEKS * DAYS_PER_WEEK; // 112

    private static final String[] STATS_PROJECTION = new String[] {
            NotePad.Notes._ID,                          // 0
            NotePad.Notes.COLUMN_NAME_TITLE,            // 1
            NotePad.Notes.COLUMN_NAME_NOTE,             // 2
            NotePad.Notes.COLUMN_NAME_CREATE_DATE,      // 3
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,// 4
            NotePad.Notes.COLUMN_NAME_STATUS            // 5
    };

    public static class DayCell {
        public String dateKey; // yyyy-MM-dd
        public long startMs;
        public long endMs;
        public int count;
        public int level; // 0..4
        public int col;   // 0..15
        public int row;   // 0..6 (0 = Sunday .. 6 = Saturday)
    }

    public static class StatsResult {
        public int activeCount;
        public int archivedCount;
        public int trashedCount;
        public int totalNotes; // active + archived
        public long totalChars;
        public int currentStreak;
        public int longestStreak;
        public int todoChecked;
        public int todoTotal;
        public int todoRate; // 0..100 %
        public DayCell[] cells = new DayCell[TOTAL_DAYS];
        public int totalHeatmapEdits;
    }

    private NoteStatsHelper() {}

    /**
     * Calculates the intensity level (0..4) based on note edit/creation count.
     */
    public static int countToLevel(int count) {
        if (count <= 0) return 0;
        if (count == 1) return 1;
        if (count <= 3) return 2;
        if (count <= 5) return 3;
        return 4;
    }

    /**
     * Aggregates stats by querying all notes from the database.
     *
     * @param resolver ContentResolver instance.
     * @return Fully populated StatsResult.
     */
    public static StatsResult computeStats(ContentResolver resolver) {
        return computeStats(resolver, System.currentTimeMillis());
    }

    /**
     * Aggregates stats anchored to a specific reference timestamp (useful for testing).
     */
    public static StatsResult computeStats(ContentResolver resolver, long nowMs) {
        StatsResult result = new StatsResult();

        // 1. Initialize 112 calendar day cells backwards from today
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(nowMs);
        int todayRow = cal.get(Calendar.DAY_OF_WEEK) - 1; // 0 = Sunday .. 6 = Saturday
        // Normalize to end of day today: 23:59:59.999
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);

        // Map dateKey ("yyyy-MM-dd") to cell index for fast matching
        Map<String, Integer> dateKeyToIndex = new HashMap<String, Integer>();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

        // We fill cells such that cell[111] is today, cell[0] is 111 days ago.
        // Columns 0..15 align strictly to Sunday..Saturday calendar weeks.
        int leadingOverflow = 6 - todayRow;
        for (int i = TOTAL_DAYS - 1; i >= 0; i--) {
            long endMs = cal.getTimeInMillis();
            // Start of this day
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            long startMs = cal.getTimeInMillis();

            String dateKey = sdf.format(new Date(startMs));

            DayCell cell = new DayCell();
            cell.dateKey = dateKey;
            cell.startMs = startMs;
            cell.endMs = endMs;
            cell.count = 0;
            cell.level = 0;

            int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK); // 1 = Sunday ... 7 = Saturday
            cell.row = dayOfWeek - 1;
            int offsetInGrid = i - leadingOverflow;
            cell.col = (offsetInGrid >= 0) ? (offsetInGrid / DAYS_PER_WEEK) : -1;

            result.cells[i] = cell;
            dateKeyToIndex.put(dateKey, i);

            // Move to previous day
            cal.add(Calendar.DAY_OF_YEAR, -1);
            cal.set(Calendar.HOUR_OF_DAY, 23);
            cal.set(Calendar.MINUTE, 59);
            cal.set(Calendar.SECOND, 59);
            cal.set(Calendar.MILLISECOND, 999);
        }

        // 2. Query database
        Cursor cursor = resolver.query(
                NotePad.Notes.CONTENT_URI,
                STATS_PROJECTION,
                null,
                null,
                null
        );

        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    String title = cursor.isNull(1) ? "" : cursor.getString(1);
                    String body = cursor.isNull(2) ? "" : cursor.getString(2);
                    long created = cursor.isNull(3) ? 0 : cursor.getLong(3);
                    long modified = cursor.isNull(4) ? created : cursor.getLong(4);
                    int status = cursor.isNull(5) ? NotePad.Notes.STATUS_ACTIVE : cursor.getInt(5);

                    if (status == NotePad.Notes.STATUS_TRASHED) {
                        result.trashedCount++;
                        continue; // Trashed notes excluded from insights and streaks
                    } else if (status == NotePad.Notes.STATUS_ARCHIVED) {
                        result.archivedCount++;
                    } else {
                        result.activeCount++;
                    }

                    // Word / character metrics
                    result.totalChars += title.length() + body.length();

                    // Todo metrics
                    int[] todos = TodoHelper.countTodos(body);
                    result.todoChecked += todos[0];
                    result.todoTotal += todos[1];

                    // Heatmap buckets: credit both created and modified days so counts match day filter
                    String createdKey = (created > 0) ? sdf.format(new Date(created)) : null;
                    String modifiedKey = (modified > 0) ? sdf.format(new Date(modified)) : null;
                    if (createdKey != null) {
                        Integer idx = dateKeyToIndex.get(createdKey);
                        if (idx != null) {
                            result.cells[idx].count++;
                            result.totalHeatmapEdits++;
                        }
                    }
                    if (modifiedKey != null && !modifiedKey.equals(createdKey)) {
                        Integer idx = dateKeyToIndex.get(modifiedKey);
                        if (idx != null) {
                            result.cells[idx].count++;
                            result.totalHeatmapEdits++;
                        }
                    }
                }
            } finally {
                cursor.close();
            }
        }

        result.totalNotes = result.activeCount + result.archivedCount;

        // Todo rate
        if (result.todoTotal > 0) {
            result.todoRate = Math.round(((float) result.todoChecked / result.todoTotal) * 100f);
        } else {
            result.todoRate = 0;
        }

        // 3. Compute levels for each day cell
        for (int i = 0; i < TOTAL_DAYS; i++) {
            result.cells[i].level = countToLevel(result.cells[i].count);
        }

        // 4. Compute Current Streak and Longest Streak
        // cell[111] is today, cell[110] is yesterday
        int todayIndex = TOTAL_DAYS - 1;
        int currentStreak = 0;
        int checkIndex = todayIndex;

        if (result.cells[todayIndex].count > 0) {
            while (checkIndex >= 0 && result.cells[checkIndex].count > 0) {
                currentStreak++;
                checkIndex--;
            }
        } else if (todayIndex > 0 && result.cells[todayIndex - 1].count > 0) {
            // Count from yesterday
            checkIndex = todayIndex - 1;
            while (checkIndex >= 0 && result.cells[checkIndex].count > 0) {
                currentStreak++;
                checkIndex--;
            }
        }
        result.currentStreak = currentStreak;

        // Longest Streak across all 112 days
        int longest = 0;
        int tempStreak = 0;
        for (int i = 0; i < TOTAL_DAYS; i++) {
            if (result.cells[i].count > 0) {
                tempStreak++;
                if (tempStreak > longest) {
                    longest = tempStreak;
                }
            } else {
                tempStreak = 0;
            }
        }
        result.longestStreak = longest;

        return result;
    }
}
