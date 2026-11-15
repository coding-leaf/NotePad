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
 * Handles JSON backup and restore operations with backward compatibility for Schema v4 and v5.
 */
public final class BackupRestoreHelper {

    private static final String TAG = "BackupRestoreHelper";

    public static final String BACKUP_FILE_NAME = "notepad_backup.json";

    private static final String[] BACKUP_PROJECTION = new String[] {
            NotePad.Notes._ID,                          // 0
            NotePad.Notes.COLUMN_NAME_TITLE,            // 1
            NotePad.Notes.COLUMN_NAME_NOTE,             // 2
            NotePad.Notes.COLUMN_NAME_CREATE_DATE,      // 3
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,// 4
            NotePad.Notes.COLUMN_NAME_CATEGORY,         // 5
            NotePad.Notes.COLUMN_NAME_COLOR,            // 6
            NotePad.Notes.COLUMN_NAME_IS_PINNED,        // 7
            NotePad.Notes.COLUMN_NAME_STATUS,           // 8
            NotePad.Notes.COLUMN_NAME_TAGS,             // 9
            NotePad.Notes.COLUMN_NAME_STYLE_SPANS       // 10
    };

    private BackupRestoreHelper() {}

    /**
     * Serializes all notes in the database into a JSON string (Version 5 format).
     *
     * @param resolver ContentResolver instance.
     * @return Formatted JSON string.
     * @throws JSONException if JSON encoding fails.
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
     * Writes all notes in the database to the local JSON backup file.
     *
     * @param context Application/Activity Context.
     * @param resolver ContentResolver instance.
     * @return Number of notes backed up, or -1 on error.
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
     * Restores/merges notes from a JSON backup string without destroying non-conflicting existing notes.
     *
     * @param resolver ContentResolver instance.
     * @param json The JSON backup string.
     * @return Number of notes restored or updated, or -1 on error.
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

                // Check if a note with the same creation date and title already exists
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
     * Reads the local JSON backup file and restores all notes.
     *
     * @param context Application/Activity Context.
     * @param resolver ContentResolver instance.
     * @return Number of notes restored, -2 if file does not exist, or -1 on error.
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
