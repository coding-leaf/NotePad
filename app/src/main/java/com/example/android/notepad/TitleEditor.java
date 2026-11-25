/*
 * Copyright (C) 2007 The Android Open Source Project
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

import android.app.Activity;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

/**
 * 笔记标题快速编辑弹窗 Activity。
 * <p>
 * 以 Material 对话框主题展示单行标题输入框，响应 {@link #EDIT_TITLE_ACTION}
 * 或来自笔记列表的标题编辑请求，并在 {@link #onPause()} 时自动将新标题写回 {@link NotePadProvider}。
 */
public class TitleEditor extends Activity {

    /** 触发“编辑笔记标题”自定义操作的 Intent Action 常量。 */
    public static final String EDIT_TITLE_ACTION = "com.android.notepad.action.EDIT_TITLE";

    /** 查询笔记 ID 与标题列的投影数组。 */
    private static final String[] PROJECTION = new String[] {
            NotePad.Notes._ID, // 0
            NotePad.Notes.COLUMN_NAME_TITLE, // 1
    };

    /** 标题列在 {@link #PROJECTION} 中的索引。 */
    private static final int COLUMN_INDEX_TITLE = 1;

    private Cursor mCursor;
    private EditText mText;
    private Uri mUri;

    /**
     * 初始化对话框界面、解析目标笔记 URI 并执行首次数据查询。
     *
     * @param savedInstanceState 销毁重建时恢复的实例状态，首次启动时为 {@code null}
     */
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.title_editor);
        mUri = getIntent().getData();
        mCursor = queryTitleCursor();
        mText = (EditText) this.findViewById(R.id.title);
    }

    /**
     * 页面回到前台时重新查询并回显当前笔记标题，保证多端或返回栈切换后的数据最新。
     */
    @Override
    protected void onResume() {
        super.onResume();

        if (reloadTitleCursor() && mCursor.moveToFirst()) {
            String title = mCursor.getString(COLUMN_INDEX_TITLE);
            mText.setText(title);
            if (title != null) {
                mText.setSelection(title.length());
            }
        }
    }

    /**
     * 页面失去焦点或确认退出时将输入框中的最新标题与修改时间提交至 ContentProvider。
     */
    @Override
    protected void onPause() {
        super.onPause();

        if (mCursor != null && mUri != null) {
            ContentValues values = new ContentValues();
            values.put(NotePad.Notes.COLUMN_NAME_TITLE, mText.getText().toString());
            values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, System.currentTimeMillis());

            getContentResolver().update(
                    mUri,
                    values,
                    null,
                    null
            );
        }
    }

    /**
     * Activity 销毁时主动关闭游标，替代已弃用的 {@code managedQuery} 生命周期托管。
     */
    @Override
    protected void onDestroy() {
        if (mCursor != null) {
            mCursor.close();
            mCursor = null;
        }
        super.onDestroy();
    }

    /**
     * 点击“确定”按钮时关闭弹窗，实际持久化由 {@link #onPause()} 统一完成。
     *
     * @param v 被点击的按钮视图
     */
    public void onClickOk(View v) {
        finish();
    }

    /**
     * 通过 ContentResolver 安全查询目标笔记标题游标。
     *
     * @return 查询得到的游标；当 {@link #mUri} 为空时返回 {@code null}
     */
    private Cursor queryTitleCursor() {
        if (mUri == null) {
            return null;
        }
        return getContentResolver().query(
                mUri,
                PROJECTION,
                null,
                null,
                null
        );
    }

    /**
     * 关闭旧游标并重新查询最新数据，替代已弃用的 {@code Cursor.requery()}。
     *
     * @return 当游标有效且非空时返回 {@code true}，否则返回 {@code false}
     */
    private boolean reloadTitleCursor() {
        if (mCursor == null || mUri == null) {
            return false;
        }
        mCursor.close();
        mCursor = queryTitleCursor();
        return mCursor != null;
    }
}
