/*
 * Copyright (C) 2009 The Android Open Source Project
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

package com.example.android.notepad;

import com.example.android.notepad.NotePad;

import android.app.Activity;
import android.content.Intent;
import android.content.Intent.ShortcutIconResource;
import android.os.Bundle;
import android.provider.LiveFolders;

/**
 * 桌面实时文件夹（Live Folder）配置构造 Activity。
 * <p>
 * 本 Activity 不展示独立界面，专门响应系统桌面（Launcher）长按添加实时文件夹时发起的
 * {@link LiveFolders#ACTION_CREATE_LIVE_FOLDER} 请求。它在 {@link #onCreate(Bundle)} 中
 * 组装指向 {@link NotePad.Notes#LIVE_FOLDER_URI} 的配置 Intent 及单条便签的默认编辑行为
 * （{@link Intent#ACTION_EDIT}），通过 {@link #setResult(int, Intent)} 返回给桌面并立即结束自身。
 */
public class NotesLiveFolder extends Activity {

    /**
     * 处理桌面实时文件夹创建请求并回传配置 Intent。
     * <p>
     * 当传入 Intent 的 Action 为 {@link LiveFolders#ACTION_CREATE_LIVE_FOLDER} 时，
     * 填充实时文件夹数据源 URI、显示名称、图标资源、列表展示模式及点击单项后的基准编辑 Intent，
     * 返回 {@link #RESULT_OK}；否则返回 {@link #RESULT_CANCELED}，最后调用 {@link #finish()} 关闭页面。
     *
     * @param savedInstanceState 系统重建时保存的实例状态（本页面无持久 UI 状态，可为 {@code null}）
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final Intent intent = getIntent();
        final String action = intent.getAction();

        if (LiveFolders.ACTION_CREATE_LIVE_FOLDER.equals(action)) {
            final Intent liveFolderIntent = new Intent();

            // 配置实时文件夹的数据源 URI、标题、图标与列表展示样式
            liveFolderIntent.setData(NotePad.Notes.LIVE_FOLDER_URI);

            String foldername = getString(R.string.live_folder_name);
            liveFolderIntent.putExtra(LiveFolders.EXTRA_LIVE_FOLDER_NAME, foldername);

            ShortcutIconResource foldericon =
                Intent.ShortcutIconResource.fromContext(this, R.drawable.live_folder_notes);
            liveFolderIntent.putExtra(LiveFolders.EXTRA_LIVE_FOLDER_ICON, foldericon);

            liveFolderIntent.putExtra(
                    LiveFolders.EXTRA_LIVE_FOLDER_DISPLAY_MODE,
                    LiveFolders.DISPLAY_MODE_LIST);

            // 配置点击实时文件夹中某条便签时的基准跳转 Intent（系统会自动在 URI 末尾拼接该条目的 ID）
            Intent returnIntent
                    = new Intent(Intent.ACTION_EDIT, NotePad.Notes.CONTENT_ID_URI_PATTERN);
            liveFolderIntent.putExtra(LiveFolders.EXTRA_LIVE_FOLDER_BASE_INTENT, returnIntent);

            setResult(RESULT_OK, liveFolderIntent);

        } else {
            // 非法的触发 Action，取消创建并返回空结果
            setResult(RESULT_CANCELED);
        }

        finish();
    }
}
