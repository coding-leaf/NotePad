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
 * 知识生命周期统计与活动热力图聚合助手。
 * <p>
 * 负责扫描 {@link NotePadProvider} 中的便签记录，统计各生命周期状态数量、总字符数、
 * 待办事项完成率，并按最近 112 天（16 周 × 7 天）日历网格聚合每日活跃次数、
 * 热力等级与连续记录天数（Current/Longest Streak）。
 * <p>
 * 主要协作模块：{@link NotePad}、{@link TodoHelper}、
 * {@link com.example.android.notepad.widget.InsightsHeatmapDialog}、
 * {@link com.example.android.notepad.widget.HeatmapView}。
 */
public final class NoteStatsHelper {

    /** 热力图展示的周数（列数上限）。 */
    public static final int WEEKS = 16;

    /** 每周天数（行数，对应周日至周六）。 */
    public static final int DAYS_PER_WEEK = 7;

    /** 统计窗口总天数（16 周 × 7 天 = 112 天）。 */
    public static final int TOTAL_DAYS = WEEKS * DAYS_PER_WEEK; // 112

    /** 统计查询投影，列索引与游标读取顺序严格对应。 */
    private static final String[] STATS_PROJECTION = new String[] {
            NotePad.Notes._ID,                          // 0: 主键 ID
            NotePad.Notes.COLUMN_NAME_TITLE,            // 1: 标题
            NotePad.Notes.COLUMN_NAME_NOTE,             // 2: 正文
            NotePad.Notes.COLUMN_NAME_CREATE_DATE,      // 3: 创建时间
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,// 4: 修改时间
            NotePad.Notes.COLUMN_NAME_STATUS            // 5: 生命周期状态
    };

    /**
     * 热力图单日网格单元数据模型，记录某一自然日的时间范围、活跃次数与网格坐标。
     */
    public static class DayCell {
        /** 标准化日期键值，格式为 {@code yyyy-MM-dd}。 */
        public String dateKey;
        /** 当天起始毫秒时间戳（00:00:00.000）。 */
        public long startMs;
        /** 当天结束毫秒时间戳（23:59:59.999）。 */
        public long endMs;
        /** 当天内创建或修改的便签活动总次数。 */
        public int count;
        /** 映射后的热力等级（0..4，0 表示无活动，4 表示最高活跃）。 */
        public int level;
        /** 所属周列索引（0..15，超出窗口前导补齐部分为 -1）。 */
        public int col;
        /** 所属星期行索引（0..6，0 代表周日，6 代表周六）。 */
        public int row;
    }

    /**
     * 便签统计汇总结果模型，供洞察弹窗与热力图视图直接消费。
     */
    public static class StatsResult {
        /** 活跃状态（收件箱）便签数。 */
        public int activeCount;
        /** 已归档状态便签数。 */
        public int archivedCount;
        /** 已移入废纸篓便签数（不计入正文与热力统计）。 */
        public int trashedCount;
        /** 有效知识库便签总数（{@code activeCount + archivedCount}）。 */
        public int totalNotes;
        /** 有效便签标题与正文的累计字符数。 */
        public long totalChars;
        /** 当前连续活跃天数（从今天或昨天向前连续计数的最长天数）。 */
        public int currentStreak;
        /** 112 天窗口内的历史最长连续活跃天数。 */
        public int longestStreak;
        /** 已勾选完成的待办事项总数。 */
        public int todoChecked;
        /** 全部待办事项总数（含已勾选与未勾选）。 */
        public int todoTotal;
        /** 待办事项完成率百分比（0..100）。 */
        public int todoRate;
        /** 最近 112 天的日历单元数组，{@code cells[111]} 代表今天，{@code cells[0]} 代表 111 天前。 */
        public DayCell[] cells = new DayCell[TOTAL_DAYS];
        /** 112 天热力图窗口内的总创建/编辑活跃次数。 */
        public int totalHeatmapEdits;
    }

    /** 纯静态工具类禁止实例化。 */
    private NoteStatsHelper() {}

    /**
     * 将单日便签创建/编辑次数映射为 5 级热力颜色强度等级（0..4）。
     *
     * @param count 单日活跃次数（允许 {@code <= 0}）
     * @return 热力等级：{@code 0}（0 次）、{@code 1}（1 次）、{@code 2}（2~3 次）、{@code 3}（4~5 次）、{@code 4}（6 次及以上）
     */
    public static int countToLevel(int count) {
        if (count <= 0) return 0;
        if (count == 1) return 1;
        if (count <= 3) return 2;
        if (count <= 5) return 3;
        return 4;
    }

    /**
     * 以当前系统时间为基准，查询全部便签并聚合统计结果。
     *
     * @param resolver 用于查询便签数据库的内容解析器
     * @return 填充完整的 {@link StatsResult} 汇总对象
     */
    public static StatsResult computeStats(ContentResolver resolver) {
        return computeStats(resolver, System.currentTimeMillis());
    }

    /**
     * 以指定参考时间戳为“今天”锚点，查询全部便签并聚合 112 天热力图与各项统计指标。
     * <p>
     * 提取 {@code nowMs} 参数便于单元测试固定时间窗口进行确定性断言。
     *
     * @param resolver 用于查询便签数据库的内容解析器
     * @param nowMs 用作“今天”基准的毫秒时间戳
     * @return 填充完整的 {@link StatsResult} 汇总对象
     */
    public static StatsResult computeStats(ContentResolver resolver, long nowMs) {
        StatsResult result = new StatsResult();

        // 1. 从基准日倒推初始化 112 个日历单元，并将列索引对齐到周日..周六标准日历周
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(nowMs);
        int todayRow = cal.get(Calendar.DAY_OF_WEEK) - 1; // 0 = 周日 .. 6 = 周六
        // 规范化到当天最后一毫秒 23:59:59.999
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);

        // 建立 yyyy-MM-dd -> cells 下标的快速索引表
        Map<String, Integer> dateKeyToIndex = new HashMap<String, Integer>();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

        // cells[111] 固定为今天，cells[0] 为 111 天前；前导不足一整周的日期 col 置为 -1
        int leadingOverflow = 6 - todayRow;
        for (int i = TOTAL_DAYS - 1; i >= 0; i--) {
            long endMs = cal.getTimeInMillis();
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

            int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK); // 1 = 周日 ... 7 = 周六
            cell.row = dayOfWeek - 1;
            int offsetInGrid = i - leadingOverflow;
            cell.col = (offsetInGrid >= 0) ? (offsetInGrid / DAYS_PER_WEEK) : -1;

            result.cells[i] = cell;
            dateKeyToIndex.put(dateKey, i);

            // 向前回退一天
            cal.add(Calendar.DAY_OF_YEAR, -1);
            cal.set(Calendar.HOUR_OF_DAY, 23);
            cal.set(Calendar.MINUTE, 59);
            cal.set(Calendar.SECOND, 59);
            cal.set(Calendar.MILLISECOND, 999);
        }

        // 2. 查询全量便签并累加状态计数、字数、待办及热力图活跃桶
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
                        continue; // 废纸篓便签不纳入知识洞察、字数、待办与连续记录统计
                    } else if (status == NotePad.Notes.STATUS_ARCHIVED) {
                        result.archivedCount++;
                    } else {
                        result.activeCount++;
                    }

                    // 累加有效便签字数
                    result.totalChars += title.length() + body.length();

                    // 累加待办完成与总条数
                    int[] todos = TodoHelper.countTodos(body);
                    result.todoChecked += todos[0];
                    result.todoTotal += todos[1];

                    // 热力图分桶：分别记录创建日与非同日的修改日，保证与按日筛选点击结果一致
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

        // 计算待办事项完成率（四舍五入百分比）
        if (result.todoTotal > 0) {
            result.todoRate = Math.round(((float) result.todoChecked / result.todoTotal) * 100f);
        } else {
            result.todoRate = 0;
        }

        // 3. 将每日活跃次数映射为 0..4 热力等级
        for (int i = 0; i < TOTAL_DAYS; i++) {
            result.cells[i].level = countToLevel(result.cells[i].count);
        }

        // 4. 计算当前连续天数（若今天暂无记录但昨天有记录，仍从昨天起延续计算）与窗口最长连续天数
        int todayIndex = TOTAL_DAYS - 1;
        int currentStreak = 0;
        int checkIndex = todayIndex;

        if (result.cells[todayIndex].count > 0) {
            while (checkIndex >= 0 && result.cells[checkIndex].count > 0) {
                currentStreak++;
                checkIndex--;
            }
        } else if (todayIndex > 0 && result.cells[todayIndex - 1].count > 0) {
            // 今天尚未编辑时允许从昨天向前统计未中断的连续天数
            checkIndex = todayIndex - 1;
            while (checkIndex >= 0 && result.cells[checkIndex].count > 0) {
                currentStreak++;
                checkIndex--;
            }
        }
        result.currentStreak = currentStreak;

        // 遍历 112 天窗口求解最长连续活跃天数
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
