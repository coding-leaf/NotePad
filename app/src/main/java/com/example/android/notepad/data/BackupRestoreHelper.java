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
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.util.Log;

import com.example.android.notepad.NotePad;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;

/**
 * 便签数据的本地 JSON 备份与无损合并恢复助手。
 * <p>
 * 负责将 {@link NotePadProvider} 中的全部便签记录序列化为结构化 JSON 文件（Schema v6 格式），
 * 以及从历史备份 JSON（向后兼容 v4/v5 缺失字段的备份）中按“创建时间 + 标题”去重合并恢复数据，
 * 避免覆盖用户未冲突的既有便签。
 * <p>
 * 主要协作模块：{@link NotePad}、{@link com.example.android.notepad.NotesList}。
 */
public final class BackupRestoreHelper {

    /** 日志输出标签。 */
    private static final String TAG = "BackupRestoreHelper";

    /** 存储在应用私有文件目录下的默认备份文件名。 */
    public static final String BACKUP_FILE_NAME = "notepad_backup.json";

    /** 全量备份导出使用的字段投影，列索引与游标读取顺序严格一一对应。 */
    private static final String[] BACKUP_PROJECTION = new String[] {
            NotePad.Notes._ID,                          // 0: 主键 ID
            NotePad.Notes.COLUMN_NAME_TITLE,            // 1: 标题
            NotePad.Notes.COLUMN_NAME_NOTE,             // 2: 正文
            NotePad.Notes.COLUMN_NAME_CREATE_DATE,      // 3: 创建时间
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,// 4: 修改时间
            NotePad.Notes.COLUMN_NAME_CATEGORY,         // 5: 分类
            NotePad.Notes.COLUMN_NAME_COLOR,            // 6: 纸张背景色
            NotePad.Notes.COLUMN_NAME_IS_PINNED,        // 7: 置顶标记
            NotePad.Notes.COLUMN_NAME_STATUS,           // 8: 生命周期状态
            NotePad.Notes.COLUMN_NAME_TAGS,             // 9: 标签
            NotePad.Notes.COLUMN_NAME_STYLE_SPANS       // 10: 富文本样式 Span
    };

    /** 纯静态工具类禁止实例化。 */
    private BackupRestoreHelper() {}

    /**
     * 将数据库中的全部便签记录导出为带缩进的 JSON 字符串（Schema v6 格式）。
     *
     * @param resolver 用于查询便签数据库的内容解析器，不能为 {@code null}
     * @return 格式化后的完整备份 JSON 字符串（含 {@code version}、{@code exportedAt} 与 {@code notes} 数组）
     * @throws JSONException 当构建或格式化 JSON 对象失败时抛出
     */
    public static String exportNotesToJsonString(ContentResolver resolver) throws JSONException {
        Cursor cursor = resolver.query(
                NotePad.Notes.CONTENT_URI,
                BACKUP_PROJECTION,
                null,
                null,
                NotePad.Notes.COLUMN_NAME_CREATE_DATE + " ASC"
        );

        JSONArray notesArray = new JSONArray();
        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    JSONObject obj = new JSONObject();
                    obj.put(NotePad.Notes.COLUMN_NAME_TITLE, cursor.getString(1));
                    obj.put(NotePad.Notes.COLUMN_NAME_NOTE, cursor.getString(2));
                    obj.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, cursor.getLong(3));
                    obj.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, cursor.getLong(4));
                    // 对可能为 SQL NULL 的扩展字段回退为契约默认值
                    obj.put(NotePad.Notes.COLUMN_NAME_CATEGORY,
                            cursor.isNull(5) ? "" : cursor.getString(5));
                    obj.put(NotePad.Notes.COLUMN_NAME_COLOR,
                            cursor.isNull(6) ? NotePad.Notes.COLOR_DEFAULT_WHITE : cursor.getInt(6));
                    obj.put(NotePad.Notes.COLUMN_NAME_IS_PINNED,
                            cursor.isNull(7) ? 0 : cursor.getInt(7));
                    obj.put(NotePad.Notes.COLUMN_NAME_STATUS,
                            cursor.isNull(8) ? NotePad.Notes.STATUS_ACTIVE : cursor.getInt(8));
                    obj.put(NotePad.Notes.COLUMN_NAME_TAGS,
                            cursor.isNull(9) ? "" : cursor.getString(9));
                    obj.put(NotePad.Notes.COLUMN_NAME_STYLE_SPANS,
                            cursor.isNull(10) ? "" : cursor.getString(10));
                    notesArray.put(obj);
                }
            } finally {
                cursor.close();
            }
        }

        JSONObject root = new JSONObject();
        root.put("version", 6);
        root.put("exportedAt", System.currentTimeMillis());
        root.put("notes", notesArray);
        return root.toString(2);
    }

    /**
     * 将数据库中的全部便签以 UTF-8 编码写入应用私有目录下的 {@link #BACKUP_FILE_NAME} 文件。
     *
     * @param context 用于获取私有文件目录 {@code getFilesDir()} 的上下文对象
     * @param resolver 用于读取便签数据的内容解析器
     * @return 成功备份的便签条数；若发生 JSON 或 IO 异常则返回 {@code -1}
     */
    public static int backupNotesToFile(Context context, ContentResolver resolver) {
        try {
            String json = exportNotesToJsonString(resolver);
            JSONObject root = new JSONObject(json);
            JSONArray notes = root.getJSONArray("notes");

            File backupFile = new File(context.getFilesDir(), BACKUP_FILE_NAME);
            FileOutputStream fos = new FileOutputStream(backupFile);
            OutputStreamWriter writer = new OutputStreamWriter(fos, "UTF-8");
            try {
                writer.write(json);
                writer.flush();
            } finally {
                writer.close();
                fos.close();
            }
            return notes.length();
        } catch (Exception e) {
            Log.e(TAG, "Failed to backup notes to JSON", e);
            return -1;
        }
    }

    /**
     * 从 JSON 备份字符串中解析并合并恢复便签记录，不会清空现有未冲突的便签。
     * <p>
     * 兼容缺失 v5/v6 字段的旧版本备份；按“创建时间 + 标题”联合匹配既有记录，
     * 命中则覆盖更新，未命中则插入新记录。
     *
     * @param resolver 用于读写便签数据库的内容解析器
     * @param json 待恢复的 JSON 备份字符串，为 {@code null} 或空白串时直接返回 {@code -1}
     * @return 成功恢复或更新的便签条数；若入参无效或解析/写入异常则返回 {@code -1}
     */
    public static int restoreNotesFromJsonString(ContentResolver resolver, String json) {
        if (json == null || json.trim().length() == 0) {
            return -1;
        }
        try {
            JSONObject root = new JSONObject(json);
            JSONArray notesArray = root.getJSONArray("notes");
            int restoredCount = 0;

            for (int i = 0; i < notesArray.length(); i++) {
                JSONObject item = notesArray.getJSONObject(i);
                String title = item.optString(NotePad.Notes.COLUMN_NAME_TITLE, "");
                String note = item.optString(NotePad.Notes.COLUMN_NAME_NOTE, "");
                long created = item.optLong(NotePad.Notes.COLUMN_NAME_CREATE_DATE,
                        System.currentTimeMillis());
                long modified = item.optLong(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, created);
                String category = item.optString(NotePad.Notes.COLUMN_NAME_CATEGORY, "");
                int color = item.optInt(NotePad.Notes.COLUMN_NAME_COLOR,
                        NotePad.Notes.COLOR_DEFAULT_WHITE);
                int isPinned = item.optInt(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);
                int status = item.optInt(NotePad.Notes.COLUMN_NAME_STATUS,
                        NotePad.Notes.STATUS_ACTIVE);
                String tags = item.optString(NotePad.Notes.COLUMN_NAME_TAGS, "");
                String styleSpans = item.optString(NotePad.Notes.COLUMN_NAME_STYLE_SPANS, "");

                ContentValues values = new ContentValues();
                values.put(NotePad.Notes.COLUMN_NAME_TITLE, title);
                values.put(NotePad.Notes.COLUMN_NAME_NOTE, note);
                values.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, created);
                values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, modified);
                values.put(NotePad.Notes.COLUMN_NAME_CATEGORY, category);
                values.put(NotePad.Notes.COLUMN_NAME_COLOR, color);
                values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, isPinned);
                values.put(NotePad.Notes.COLUMN_NAME_STATUS, status);
                values.put(NotePad.Notes.COLUMN_NAME_TAGS, tags);
                values.put(NotePad.Notes.COLUMN_NAME_STYLE_SPANS, styleSpans);

                // 通过“创建时间 + 标题”判断同一条便签是否已存在，实现幂等合并恢复
                Cursor existing = resolver.query(
                        NotePad.Notes.CONTENT_URI,
                        new String[] { NotePad.Notes._ID },
                        NotePad.Notes.COLUMN_NAME_CREATE_DATE + " = ? AND "
                                + NotePad.Notes.COLUMN_NAME_TITLE + " = ?",
                        new String[] { String.valueOf(created), title },
                        null
                );
                long existingId = -1;
                if (existing != null) {
                    try {
                        if (existing.moveToFirst()) {
                            existingId = existing.getLong(0);
                        }
                    } finally {
                        existing.close();
                    }
                }

                if (existingId > 0) {
                    Uri updateUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, existingId);
                    resolver.update(updateUri, values, null, null);
                } else {
                    resolver.insert(NotePad.Notes.CONTENT_URI, values);
                }
                restoredCount++;
            }

            return restoredCount;
        } catch (Exception e) {
            Log.e(TAG, "Failed to restore notes from JSON", e);
            return -1;
        }
    }

    /**
     * 从应用私有目录下的本地备份文件 {@link #BACKUP_FILE_NAME} 读取并恢复全部便签。
     *
     * @param context 用于定位应用私有文件目录的上下文对象
     * @param resolver 用于读写便签数据库的内容解析器
     * @return 成功恢复或更新的便签条数；若备份文件不存在返回 {@code -2}；若发生读取或解析错误返回 {@code -1}
     */
    public static int restoreNotesFromFile(Context context, ContentResolver resolver) {
        File backupFile = new File(context.getFilesDir(), BACKUP_FILE_NAME);
        if (!backupFile.exists()) {
            return -2;
        }
        try {
            FileInputStream fis = new FileInputStream(backupFile);
            BufferedReader reader = new BufferedReader(new InputStreamReader(fis, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            } finally {
                reader.close();
                fis.close();
            }
            return restoreNotesFromJsonString(resolver, sb.toString());
        } catch (IOException e) {
            Log.e(TAG, "Failed to read backup file", e);
            return -1;
        }
    }
}
