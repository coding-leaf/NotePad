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
 * 便签分享与剪贴板导出工具类。
 * <p>
 * 负责提供纯文本分享、基于 {@link NoteCardRenderer} 与 {@link NotePadProvider} 零依赖内容 URI 的
 * PNG 卡片长图分享，以及一键复制便签内容到系统剪贴板等能力。
 * <p>
 * 主要协作模块：{@link NoteCardRenderer}、{@link NotePad}、
 * {@link com.example.android.notepad.NoteEditor}、{@link com.example.android.notepad.NotesList}。
 */
public final class NoteShareHelper {

    /** 纯静态工具类禁止实例化。 */
    private NoteShareHelper() {}

    /**
     * 将便签标题、分类标签与正文拼接为格式化的纯文本，并唤起系统分享选择器。
     *
     * @param context 用于启动系统分享选择器 {@link Intent#createChooser} 的上下文
     * @param title 便签标题，可为 {@code null} 或空白
     * @param content 便签正文内容，可为 {@code null}
     * @param category 便签所属分类名称，可为 {@code null} 或空白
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
     * 将便签渲染为长图 PNG 并缓存至应用缓存目录，随后通过 {@code content://} URI 调起系统图片分享；
     * 若渲染或写入失败则提示用户并自动降级为纯文本分享。
     *
     * @param activity 当前调用分享的宿主 Activity
     * @param noteId 便签数据库主键 ID，用于生成缓存文件名与分享流 URI
     * @param title 便签标题
     * @param content 便签正文内容
     * @param category 便签分类名称
     * @param color 便签信纸背景色（ARGB 整型）
     * @param modifiedDate 最后修改时间戳（毫秒）
     */
    public static void shareNoteAsImage(Activity activity, long noteId, String title,
                                        String content, String category, int color,
                                        long modifiedDate) {
        File file = NoteCardRenderer.saveNoteCardToCache(activity, noteId, title, content,
                category, color, modifiedDate);
        // 卡片渲染失败或 OOM 降级无文件产出时，回退为纯文本分享以保证功能可用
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
        // 授予接收方对 ContentProvider 缓存图片 URI 的临时只读权限
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivity(Intent.createChooser(shareIntent,
                activity.getString(R.string.share_image_chooser_title)));
    }

    /**
     * 弹出分享方式选择对话框，提供“分享长图”、“分享纯文本”与“复制到剪贴板”三项操作。
     *
     * @param activity 弹窗依附的宿主 Activity
     * @param noteId 便签数据库主键 ID
     * @param title 便签标题
     * @param content 便签正文内容
     * @param category 便签分类名称
     * @param color 便签信纸背景色（ARGB 整型）
     * @param modifiedDate 最后修改时间戳（毫秒）
     */
    public static void showShareDialog(final Activity activity, final long noteId,
                                       final String title, final String content,
                                       final String category, final int color,
                                       final long modifiedDate) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        String[] options = new String[] {
                activity.getString(R.string.share_dialog_image),
                activity.getString(R.string.share_dialog_text),
                activity.getString(R.string.share_dialog_copy)
        };

        AlertDialog dialog = new AlertDialog.Builder(activity)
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
                .create();
        dialog.show();
        PaperDialogHelper.applyPaperStyle(dialog, activity, false);
    }
}
