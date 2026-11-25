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

import com.example.android.notepad.NotePad;

import android.content.ClipDescription;
import android.content.ContentProvider;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.UriMatcher;
import android.content.ContentProvider.PipeDataWriter;
import android.content.res.AssetFileDescriptor;
import android.content.res.Resources;
import android.database.Cursor;
import android.database.SQLException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.sqlite.SQLiteQueryBuilder;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.LiveFolders;
import android.text.TextUtils;
import android.util.Log;

import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.UnsupportedEncodingException;
import java.util.HashMap;

/**
 * 便签应用的底层数据内容提供者（{@link ContentProvider}）。
 * <p>
 * 负责封装 SQLite 数据库 {@code note_pad.db}（Schema v6）的创建、版本迁移及增删改查路由，
 * 并通过 {@link NotePad.Notes} 契约对外提供标准化数据访问接口。同时实现了 {@link PipeDataWriter}，
 * 支持将单条便签以纯文本流的形式异步输出，并支持通过 {@link #openFile(Uri, String)} 安全读取
 * 缓存的分享长图 PNG 文件。
 * <p>
 * 主要协作模块：{@link NotesList}、{@link NoteEditor}、{@link TitleEditor}、
 * {@link com.example.android.notepad.data.BackupRestoreHelper}、
 * {@link com.example.android.notepad.data.NoteStatsHelper}。
 */
public class NotePadProvider extends ContentProvider implements PipeDataWriter<Cursor> {
    /** 日志输出标签。 */
    private static final String TAG = "NotePadProvider";

    /** 底层 SQLite 数据库文件名。 */
    private static final String DATABASE_NAME = "note_pad.db";

    /** 当前数据库 Schema 版本号（v6）。 */
    private static final int DATABASE_VERSION = 6;

    /** 常规便签查询使用的列映射表，将契约列名映射为底层表字段。 */
    private static HashMap<String, String> sNotesProjectionMap;

    /** 桌面实时文件夹查询使用的列别名映射表（适配 {@link LiveFolders} 规范字段）。 */
    private static HashMap<String, String> sLiveFolderProjectionMap;

    /**
     * 以流式数据读取单条便签时使用的标准查询投影（仅取 ID、正文和标题）。
     */
    private static final String[] READ_NOTE_PROJECTION = new String[] {
            NotePad.Notes._ID,               // 投影索引 0：便签主键 ID
            NotePad.Notes.COLUMN_NAME_NOTE,  // 投影索引 1：便签正文
            NotePad.Notes.COLUMN_NAME_TITLE, // 投影索引 2：便签标题
    };
    private static final int READ_NOTE_NOTE_INDEX = 1;
    private static final int READ_NOTE_TITLE_INDEX = 2;

    /*
     * UriMatcher 路由匹配码常量，用于根据传入 URI 模式分发操作
     */
    /** 匹配便签集合目录 URI（notes）。 */
    private static final int NOTES = 1;

    /** 匹配单条便签 URI（notes/#）。 */
    private static final int NOTE_ID = 2;

    /** 匹配桌面实时文件夹便签集合 URI（live_folders/notes）。 */
    private static final int LIVE_FOLDER_NOTES = 3;

    /** 匹配便签分享长图只读文件 URI（share_image/#）。 */
    private static final int SHARE_IMAGE = 4;

    /** 全局 URI 模式匹配器实例。 */
    private static final UriMatcher sUriMatcher;

    /** 数据库打开与版本升级辅助对象。 */
    private DatabaseHelper mOpenHelper;


    /*
     * 静态初始化块：注册 UriMatcher 路由规则并构建列投影映射表
     */
    static {
        sUriMatcher = new UriMatcher(UriMatcher.NO_MATCH);
        sUriMatcher.addURI(NotePad.AUTHORITY, "notes", NOTES);
        sUriMatcher.addURI(NotePad.AUTHORITY, "notes/#", NOTE_ID);
        sUriMatcher.addURI(NotePad.AUTHORITY, "live_folders/notes", LIVE_FOLDER_NOTES);
        sUriMatcher.addURI(NotePad.AUTHORITY, "share_image/#", SHARE_IMAGE);

        // 初始化标准便签表的全部可查询列映射（包含 Schema v3-v6 扩展字段）
        sNotesProjectionMap = new HashMap<String, String>();
        sNotesProjectionMap.put(NotePad.Notes._ID, NotePad.Notes._ID);
        sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_TITLE, NotePad.Notes.COLUMN_NAME_TITLE);
        sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_NOTE, NotePad.Notes.COLUMN_NAME_NOTE);
        sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE,
                NotePad.Notes.COLUMN_NAME_CREATE_DATE);
        sNotesProjectionMap.put(
                NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,
                NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE);
        sNotesProjectionMap.put(
                NotePad.Notes.COLUMN_NAME_CATEGORY,
                NotePad.Notes.COLUMN_NAME_CATEGORY);
        sNotesProjectionMap.put(
                NotePad.Notes.COLUMN_NAME_COLOR,
                NotePad.Notes.COLUMN_NAME_COLOR);
        sNotesProjectionMap.put(
                NotePad.Notes.COLUMN_NAME_IS_PINNED,
                NotePad.Notes.COLUMN_NAME_IS_PINNED);
        sNotesProjectionMap.put(
                NotePad.Notes.COLUMN_NAME_STATUS,
                NotePad.Notes.COLUMN_NAME_STATUS);
        sNotesProjectionMap.put(
                NotePad.Notes.COLUMN_NAME_TAGS,
                NotePad.Notes.COLUMN_NAME_TAGS);
        sNotesProjectionMap.put(
                NotePad.Notes.COLUMN_NAME_STYLE_SPANS,
                NotePad.Notes.COLUMN_NAME_STYLE_SPANS);

        // 初始化实时文件夹专用的列别名映射（_ID 与 title -> NAME）
        sLiveFolderProjectionMap = new HashMap<String, String>();
        sLiveFolderProjectionMap.put(LiveFolders._ID, NotePad.Notes._ID + " AS " + LiveFolders._ID);
        sLiveFolderProjectionMap.put(LiveFolders.NAME, NotePad.Notes.COLUMN_NAME_TITLE + " AS " +
            LiveFolders.NAME);
    }

    /**
     * SQLite 数据库创建与增量升级辅助类。
     * <p>
     * 保持包级可见性以便仪器测试（{@code NotePadProviderTest}）直接校验底层数据库状态。
     */
   static class DatabaseHelper extends SQLiteOpenHelper {

       /**
        * 构造数据库辅助实例（仅绑定名称与目标版本号，实际建库延迟到首次读写时触发）。
        *
        * @param context 用于定位应用私有数据库目录的上下文对象
        */
       DatabaseHelper(Context context) {

           // 传入 null 使用系统默认 CursorFactory
           super(context, DATABASE_NAME, null, DATABASE_VERSION);
       }

       /**
        * 首次创建数据库时执行建表语句，初始化 Schema v6 完整字段结构。
        *
        * @param db 可写 SQLite 数据库实例
        */
       @Override
       public void onCreate(SQLiteDatabase db) {
           db.execSQL("CREATE TABLE " + NotePad.Notes.TABLE_NAME + " ("
                   + NotePad.Notes._ID + " INTEGER PRIMARY KEY,"
                   + NotePad.Notes.COLUMN_NAME_TITLE + " TEXT,"
                   + NotePad.Notes.COLUMN_NAME_NOTE + " TEXT,"
                   + NotePad.Notes.COLUMN_NAME_CREATE_DATE + " INTEGER,"
                   + NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " INTEGER,"
                   + NotePad.Notes.COLUMN_NAME_CATEGORY + " TEXT DEFAULT '',"
                   + NotePad.Notes.COLUMN_NAME_COLOR + " INTEGER DEFAULT " + NotePad.Notes.COLOR_DEFAULT_WHITE + ","
                   + NotePad.Notes.COLUMN_NAME_IS_PINNED + " INTEGER DEFAULT 0,"
                   + NotePad.Notes.COLUMN_NAME_STATUS + " INTEGER DEFAULT " + NotePad.Notes.STATUS_ACTIVE + ","
                   + NotePad.Notes.COLUMN_NAME_TAGS + " TEXT DEFAULT '',"
                   + NotePad.Notes.COLUMN_NAME_STYLE_SPANS + " TEXT DEFAULT ''"
                   + ");");
       }

       /**
        * 按版本顺序执行无损就地数据库迁移，保留用户既有便签数据。
        * <ul>
        *   <li>v3：新增分类字段 {@code category}</li>
        *   <li>v4：新增纸张背景色 {@code color} 与置顶标记 {@code is_pinned}</li>
        *   <li>v5：新增生命周期状态字段 {@code status}</li>
        *   <li>v6：新增结构化标签 {@code tags} 与富文本样式序列化字段 {@code style_spans}</li>
        * </ul>
        *
        * @param db 可写 SQLite 数据库实例
        * @param oldVersion 升级前的旧数据库版本号
        * @param newVersion 目标新数据库版本号
        */
       @Override
       public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {

           Log.w(TAG, "Upgrading database from version " + oldVersion + " to "
                   + newVersion);

           if (oldVersion < 3) {
               db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
                       + NotePad.Notes.COLUMN_NAME_CATEGORY + " TEXT DEFAULT '';");
           }
           if (oldVersion < 4) {
               db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
                       + NotePad.Notes.COLUMN_NAME_COLOR + " INTEGER DEFAULT " + NotePad.Notes.COLOR_DEFAULT_WHITE + ";");
               db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
                       + NotePad.Notes.COLUMN_NAME_IS_PINNED + " INTEGER DEFAULT 0;");
           }
           if (oldVersion < 5) {
               db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
                       + NotePad.Notes.COLUMN_NAME_STATUS + " INTEGER DEFAULT " + NotePad.Notes.STATUS_ACTIVE + ";");
           }
           if (oldVersion < 6) {
               db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
                       + NotePad.Notes.COLUMN_NAME_TAGS + " TEXT DEFAULT '';");
               db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
                       + NotePad.Notes.COLUMN_NAME_STYLE_SPANS + " TEXT DEFAULT '';");
           }
       }
   }

   /**
    * 初始化 ContentProvider，创建 {@link DatabaseHelper} 句柄。
    *
    * @return 始终返回 {@code true} 表示初始化成功；若发生底层异常将由系统向上抛出
    */
   @Override
   public boolean onCreate() {

       // 延迟打开数据库文件，直到真正执行 query/insert/update/delete 时才触发建库或升级
       mOpenHelper = new DatabaseHelper(getContext());

       return true;
   }

   /**
    * 响应 {@link android.content.ContentResolver#query(Uri, String[], String, String[], String)}，
    * 根据传入 URI 模式执行便签集合、单条便签或实时文件夹查询。
    *
    * @param uri 目标数据 URI（支持 {@code notes}、{@code notes/#} 或 {@code live_folders/notes}）
    * @param projection 需要返回的列名数组；传 {@code null} 表示返回投影映射中的全部列
    * @param selection SQL WHERE 过滤条件子句（不含 {@code WHERE} 关键字），可为 {@code null}
    * @param selectionArgs 替换 {@code selection} 中 {@code ?} 占位符的参数数组，可为 {@code null}
    * @param sortOrder SQL ORDER BY 排序表达式；为空时回退至 {@link NotePad.Notes#DEFAULT_SORT_ORDER}
    * @return 包含查询结果的 {@link Cursor}，并已绑定数据变更通知 URI
    * @throws IllegalArgumentException 当传入的 URI 不匹配任何受支持路由时抛出
    */
   @Override
   public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
           String sortOrder) {

       SQLiteQueryBuilder qb = new SQLiteQueryBuilder();
       qb.setTables(NotePad.Notes.TABLE_NAME);

       // 根据 URI 路由选择对应的列投影映射，并对单条便签追加主键过滤条件
       switch (sUriMatcher.match(uri)) {
           case NOTES:
               qb.setProjectionMap(sNotesProjectionMap);
               break;

           case NOTE_ID:
               qb.setProjectionMap(sNotesProjectionMap);
               qb.appendWhere(
                   NotePad.Notes._ID +
                   "=" +
                   uri.getPathSegments().get(NotePad.Notes.NOTE_ID_PATH_POSITION));
               break;

           case LIVE_FOLDER_NOTES:
               qb.setProjectionMap(sLiveFolderProjectionMap);
               break;

           default:
               throw new IllegalArgumentException("Unknown URI " + uri);
       }


       String orderBy;
       if (TextUtils.isEmpty(sortOrder)) {
           orderBy = NotePad.Notes.DEFAULT_SORT_ORDER;
       } else {
           orderBy = sortOrder;
       }

       SQLiteDatabase db = mOpenHelper.getReadableDatabase();

       Cursor c = qb.query(
           db,
           projection,
           selection,
           selectionArgs,
           null,
           null,
           orderBy
       );

       // 注册观察 URI，确保底层数据更新时绑定的 Cursor 能收到刷新通知
       c.setNotificationUri(getContext().getContentResolver(), uri);
       return c;
   }

   /**
    * 返回指定 URI 对应的 MIME 数据类型。
    *
    * @param uri 需要解析类型的目标 URI
    * @return 对应的 MIME 类型字符串（目录、单条记录或 {@code image/png}）
    * @throws IllegalArgumentException 当传入的 URI 无法识别时抛出
    */
   @Override
   public String getType(Uri uri) {

       switch (sUriMatcher.match(uri)) {

           case NOTES:
           case LIVE_FOLDER_NOTES:
               return NotePad.Notes.CONTENT_TYPE;

           case NOTE_ID:
               return NotePad.Notes.CONTENT_ITEM_TYPE;

           case SHARE_IMAGE:
               return "image/png";

           default:
               throw new IllegalArgumentException("Unknown URI " + uri);
       }
    }

//BEGIN_INCLUDE(stream)
    /**
     * 单条便签支持的数据流 MIME 描述（当前仅支持 {@code text/plain} 纯文本流）。
     */
    static ClipDescription NOTE_STREAM_TYPES = new ClipDescription(null,
            new String[] { ClipDescription.MIMETYPE_TEXT_PLAIN });

    /**
     * 查询指定 URI 支持的数据流 MIME 类型列表（用于剪贴板或跨应用内容流分享）。
     *
     * @param uri 待检测的数据 URI
     * @param mimeTypeFilter 调用方期望的 MIME 过滤模式（支持通配符）
     * @return 匹配的流式 MIME 类型数组；若该 URI 不支持流式读取则可能返回 {@code null}
     * @throws IllegalArgumentException 当传入的 URI 无法识别时抛出
     */
    @Override
    public String[] getStreamTypes(Uri uri, String mimeTypeFilter) {
        switch (sUriMatcher.match(uri)) {

            case NOTES:
            case LIVE_FOLDER_NOTES:
                return null;

            case NOTE_ID:
                return NOTE_STREAM_TYPES.filterMimeTypes(mimeTypeFilter);

            default:
                throw new IllegalArgumentException("Unknown URI " + uri);
            }
    }


    /**
     * 将单条便签按指定 MIME 类型打开为异步数据流文件描述符。
     * <p>
     * 通过 {@link ContentProvider#openPipeHelper(Uri, String, Bundle, Object, PipeDataWriter)}
     * 在后台线程中调用 {@link #writeDataToPipe} 将标题与正文写入管道。
     *
     * @param uri 指向单条便签的数据 URI
     * @param mimeTypeFilter 请求的数据流 MIME 类型过滤串
     * @param opts 调用方附加的可选参数包
     * @return 只读数据流的 {@link AssetFileDescriptor} 句柄
     * @throws FileNotFoundException 当目标便签不存在或查询结果为空时抛出
     */
    @Override
    public AssetFileDescriptor openTypedAssetFile(Uri uri, String mimeTypeFilter, Bundle opts)
            throws FileNotFoundException {

        String[] mimeTypes = getStreamTypes(uri, mimeTypeFilter);

        if (mimeTypes != null) {

            Cursor c = query(
                    uri,
                    READ_NOTE_PROJECTION,
                    null,
                    null,
                    null
            );


            // 查询失败或记录为空时立即释放 Cursor 并抛出 FileNotFoundException
            if (c == null || !c.moveToFirst()) {

                if (c != null) {
                    c.close();
                }

                throw new FileNotFoundException("Unable to query " + uri);
            }

            return new AssetFileDescriptor(
                    openPipeHelper(uri, mimeTypes[0], opts, c, this), 0,
                    AssetFileDescriptor.UNKNOWN_LENGTH);
        }

        return super.openTypedAssetFile(uri, mimeTypeFilter, opts);
    }

    /**
     * {@link android.content.ContentProvider.PipeDataWriter} 回调实现：在后台线程中将便签标题与正文
     * 以 UTF-8 编码写入输出管道流，并在结束后关闭 {@link Cursor} 与输出流。
     *
     * @param output 管道写端文件描述符
     * @param uri 目标数据 URI
     * @param mimeType 协商确定的流 MIME 类型
     * @param opts 调用方传入的可选参数包
     * @param c 已定位到目标便签行的查询游标（本方法负责关闭）
     */
    @Override
    public void writeDataToPipe(ParcelFileDescriptor output, Uri uri, String mimeType,
            Bundle opts, Cursor c) {
        FileOutputStream fout = new FileOutputStream(output.getFileDescriptor());
        PrintWriter pw = null;
        try {
            pw = new PrintWriter(new OutputStreamWriter(fout, "UTF-8"));
            pw.println(c.getString(READ_NOTE_TITLE_INDEX));
            pw.println("");
            pw.println(c.getString(READ_NOTE_NOTE_INDEX));
        } catch (UnsupportedEncodingException e) {
            Log.w(TAG, "Ooops", e);
        } finally {
            c.close();
            if (pw != null) {
                pw.flush();
            }
            try {
                fout.close();
            } catch (IOException e) {
            }
        }
    }
//END_INCLUDE(stream)

    /**
     * 向 {@code notes} 表插入一条新便签，并为未提供的列自动补齐 Schema v6 默认值，
     * 插入成功后通知监听者刷新数据。
     *
     * @param uri 仅接受目录级 URI（{@link NotePad.Notes#CONTENT_URI}）
     * @param initialValues 待写入的字段键值对，允许为 {@code null}（全部采用默认值）
     * @return 新插入记录对应的单条内容 URI（包含新生成的行 ID）
     * @throws IllegalArgumentException 当传入 URI 非目录 URI 时抛出
     * @throws SQLException 当数据库插入返回行 ID {@code <= 0} 时抛出
     */
    @Override
    public Uri insert(Uri uri, ContentValues initialValues) {

        if (sUriMatcher.match(uri) != NOTES) {
            throw new IllegalArgumentException("Unknown URI " + uri);
        }

        ContentValues values;

        if (initialValues != null) {
            values = new ContentValues(initialValues);

        } else {
            values = new ContentValues();
        }

        Long now = Long.valueOf(System.currentTimeMillis());

        // 自动填充缺失的基础字段与 Schema v3-v6 扩展字段默认值，避免非空或 UI 空值异常
        if (values.containsKey(NotePad.Notes.COLUMN_NAME_CREATE_DATE) == false) {
            values.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, now);
        }

        if (values.containsKey(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE) == false) {
            values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now);
        }

        if (values.containsKey(NotePad.Notes.COLUMN_NAME_TITLE) == false) {
            Resources r = Resources.getSystem();
            values.put(NotePad.Notes.COLUMN_NAME_TITLE, r.getString(android.R.string.untitled));
        }

        if (values.containsKey(NotePad.Notes.COLUMN_NAME_NOTE) == false) {
            values.put(NotePad.Notes.COLUMN_NAME_NOTE, "");
        }

        if (values.containsKey(NotePad.Notes.COLUMN_NAME_CATEGORY) == false) {
            values.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "");
        }

        if (values.containsKey(NotePad.Notes.COLUMN_NAME_COLOR) == false) {
            values.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_DEFAULT_WHITE);
        }

        if (values.containsKey(NotePad.Notes.COLUMN_NAME_IS_PINNED) == false) {
            values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);
        }

        if (values.containsKey(NotePad.Notes.COLUMN_NAME_STATUS) == false) {
            values.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
        }

        if (values.containsKey(NotePad.Notes.COLUMN_NAME_TAGS) == false) {
            values.put(NotePad.Notes.COLUMN_NAME_TAGS, "");
        }

        if (values.containsKey(NotePad.Notes.COLUMN_NAME_STYLE_SPANS) == false) {
            values.put(NotePad.Notes.COLUMN_NAME_STYLE_SPANS, "");
        }

        SQLiteDatabase db = mOpenHelper.getWritableDatabase();

        // 传入 COLUMN_NAME_NOTE 作为 nullColumnHack，确保即便所有字段均为空也能正常生成新行
        long rowId = db.insert(
            NotePad.Notes.TABLE_NAME,
            NotePad.Notes.COLUMN_NAME_NOTE,
            values
        );

        if (rowId > 0) {
            Uri noteUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, rowId);

            getContext().getContentResolver().notifyChange(noteUri, null);
            return noteUri;
        }

        throw new SQLException("Failed to insert row into " + uri);
    }

    /**
     * 根据 URI 模式及筛选条件从数据库删除便签记录，并在完成后通知内容观察者。
     *
     * @param uri 目标 URI（支持目录 URI {@code notes} 或单条 URI {@code notes/#}）
     * @param where SQL WHERE 过滤子句（不含 {@code WHERE}），可为 {@code null}
     * @param whereArgs 替换 {@code where} 中占位符 {@code ?} 的参数数组，可为 {@code null}
     * @return 本次删除受影响的行数
     * @throws IllegalArgumentException 当传入 URI 不支持删除操作时抛出
     */
    @Override
    public int delete(Uri uri, String where, String[] whereArgs) {

        SQLiteDatabase db = mOpenHelper.getWritableDatabase();
        String finalWhere;

        int count;

        switch (sUriMatcher.match(uri)) {

            case NOTES:
                count = db.delete(
                    NotePad.Notes.TABLE_NAME,
                    where,
                    whereArgs
                );
                break;

            case NOTE_ID:
                // 单条 URI 强制拼接主键 _ID 约束，防止越权删除其他行
                finalWhere =
                        NotePad.Notes._ID +
                        " = " +
                        uri.getPathSegments().
                            get(NotePad.Notes.NOTE_ID_PATH_POSITION)
                ;

                if (where != null) {
                    finalWhere = finalWhere + " AND " + where;
                }

                count = db.delete(
                    NotePad.Notes.TABLE_NAME,
                    finalWhere,
                    whereArgs
                );
                break;

            default:
                throw new IllegalArgumentException("Unknown URI " + uri);
        }

        getContext().getContentResolver().notifyChange(uri, null);

        return count;
    }

    /**
     * 根据 URI 模式及筛选条件更新数据库中的便签记录，并在完成后通知内容观察者。
     *
     * @param uri 目标 URI（支持目录 URI {@code notes} 或单条 URI {@code notes/#}）
     * @param values 待更新的列名与新值映射
     * @param where SQL WHERE 过滤子句（不含 {@code WHERE}），可为 {@code null}
     * @param whereArgs 替换 {@code where} 中占位符 {@code ?} 的参数数组，可为 {@code null}
     * @return 本次更新受影响的行数
     * @throws IllegalArgumentException 当传入 URI 不支持更新操作时抛出
     */
    @Override
    public int update(Uri uri, ContentValues values, String where, String[] whereArgs) {

        SQLiteDatabase db = mOpenHelper.getWritableDatabase();
        int count;
        String finalWhere;

        switch (sUriMatcher.match(uri)) {

            case NOTES:
                count = db.update(
                    NotePad.Notes.TABLE_NAME,
                    values,
                    where,
                    whereArgs
                );
                break;

            case NOTE_ID:
                String noteId = uri.getPathSegments().get(NotePad.Notes.NOTE_ID_PATH_POSITION);

                // 单条 URI 强制拼接主键 _ID 约束，仅更新指定记录
                finalWhere =
                        NotePad.Notes._ID +
                        " = " +
                        uri.getPathSegments().
                            get(NotePad.Notes.NOTE_ID_PATH_POSITION)
                ;

                if (where !=null) {
                    finalWhere = finalWhere + " AND " + where;
                }

                count = db.update(
                    NotePad.Notes.TABLE_NAME,
                    values,
                    finalWhere,
                    whereArgs
                );
                break;

            default:
                throw new IllegalArgumentException("Unknown URI " + uri);
        }

        getContext().getContentResolver().notifyChange(uri, null);

        return count;
    }

    /**
     * 打开缓存在应用缓存目录中的便签分享长图 PNG 只读文件流。
     * <p>
     * 为防止外部路径穿越与非法写入，仅允许 {@code "r"} 只读模式，且严格将 URI 末尾段解析为纯数字 {@code long} ID。
     *
     * @param uri 分享图片 URI（格式：{@code content://com.google.provider.NotePad/share_image/<id>}）
     * @param mode 文件打开模式，仅支持 {@code "r"}
     * @return 只读模式打开的 {@link ParcelFileDescriptor}
     * @throws FileNotFoundException 当便签 ID 非法或目标 PNG 缓存文件不存在时抛出
     * @throws SecurityException 当调用方请求非只读模式时抛出
     */
    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (sUriMatcher.match(uri) == SHARE_IMAGE) {
            if (!"r".equals(mode)) {
                throw new SecurityException("Only read-only mode 'r' is supported for share images");
            }
            String noteId = uri.getPathSegments().get(1);
            long parsedId;
            try {
                // 严格校验数值 ID，杜绝 "../" 等目录穿越拼接风险
                parsedId = Long.parseLong(noteId);
            } catch (NumberFormatException e) {
                throw new FileNotFoundException("Invalid note ID in URI: " + uri);
            }
            java.io.File imageFile = new java.io.File(getContext().getCacheDir(),
                    "shared_note_" + parsedId + ".png");
            if (imageFile.exists()) {
                return ParcelFileDescriptor.open(imageFile, ParcelFileDescriptor.MODE_READ_ONLY);
            }
            throw new FileNotFoundException("Shared note image not found: " + uri);
        }
        return super.openFile(uri, mode);
    }

    /**
     * 包级测试辅助入口：返回当前 {@link NotePadProvider} 持有的 {@link DatabaseHelper} 实例，
     * 供 {@code NotePadProviderTest} 直接插入或核验底层数据库表状态。
     *
     * @return 底层数据库辅助对象实例
     */
    DatabaseHelper getOpenHelperForTest() {
        return mOpenHelper;
    }
}
