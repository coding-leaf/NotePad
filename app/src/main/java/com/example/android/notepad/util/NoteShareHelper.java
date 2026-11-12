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

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.example.android.notepad.NotePad;
import com.example.android.notepad.R;

import java.io.File;

/**
 * Handles plain-text and long-image sharing via NotePadProvider's zero-dependency streaming route.
 */
public final class NoteShareHelper {

    private NoteShareHelper() {}

    /**
     * Builds plain-text representation and opens system chooser.
     */
    public static void sharePlainText(Context context, String title, String content, String category) {
        StringBuilder sb = new StringBuilder();
        if (title != null && title.trim().length() > 0) {
            sb.append("【").append(title.trim()).append("】\n");
        }
        if (category != null && category.trim().length() > 0) {
            sb.append("#").append(category.trim()).append("\n\n");
        } else if (sb.length() > 0) {
            sb.append("\n");
        }
        if (content != null) {
            sb.append(content);
        }

        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        if (title != null) {
            sendIntent.putExtra(Intent.EXTRA_SUBJECT, title);
        }
        sendIntent.putExtra(Intent.EXTRA_TEXT, sb.toString());
        context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.menu_share)));
    }

    /**
     * Renders note to PNG in cache and dispatches system ACTION_SEND with content:// URI.
     */
    public static void shareNoteAsImage(Activity activity, long noteId, String title,
                                        String content, String category, int color,
                                        long modifiedDate) {
        File file = NoteCardRenderer.saveNoteCardToCache(activity, noteId, title, content,
                category, color, modifiedDate);
        if (file == null || !file.exists()) {
            Toast.makeText(activity, R.string.share_image_fallback_toast, Toast.LENGTH_SHORT).show();
            sharePlainText(activity, title, content, category);
            return;
        }

        Uri shareUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_SHARE_IMAGE_URI_BASE, noteId);
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("image/png");
        shareIntent.putExtra(Intent.EXTRA_STREAM, shareUri);
        shareIntent.putExtra(Intent.EXTRA_SUBJECT,
                (title != null && title.length() > 0)
                        ? title
                        : activity.getString(R.string.share_image_subject_default));
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivity(Intent.createChooser(shareIntent,
                activity.getString(R.string.share_image_chooser_title)));
    }

    /**
     * Displays sharing dialog with long-image, plain-text, and copy options.
     */
    public static void showShareDialog(final Activity activity, final long noteId,
                                       final String title, final String content,
                                       final String category, final int color,
                                       final long modifiedDate) {
        String[] options = new String[] {
                activity.getString(R.string.share_dialog_image),
                activity.getString(R.string.share_dialog_text),
                activity.getString(R.string.share_dialog_copy)
        };

        new AlertDialog.Builder(activity)
                .setTitle(R.string.menu_share)
                .setItems(options, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            shareNoteAsImage(activity, noteId, title, content, category, color, modifiedDate);
                        } else if (which == 1) {
                            sharePlainText(activity, title, content, category);
                        } else if (which == 2) {
                            StringBuilder sb = new StringBuilder();
                            if (title != null && title.length() > 0) {
                                sb.append(title).append("\n\n");
                            }
                            if (content != null) {
                                sb.append(content);
                            }
                            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) {
                                cm.setPrimaryClip(ClipData.newPlainText("Note Content", sb.toString()));
                                Toast.makeText(activity, R.string.share_copied_toast, Toast.LENGTH_SHORT).show();
                            }
                        }
                    }
                })
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .show();
    }
}
