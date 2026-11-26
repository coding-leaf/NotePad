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

import android.net.Uri;
import android.provider.BaseColumns;

/**
 * NotePad 内容提供者与客户端之间的数据契约类。
 * <p>
 * 集中定义了 {@link NotePadProvider} 对外暴露的 Authority、数据表结构、URI 路由常量、
 * MIME 类型、默认排序规则、字段列名、生命周期状态枚举以及标准便签纸张背景色板。
 * 所有 Activity、数据助手与工具类均应通过本契约访问底层数据，避免硬编码表名或列名。
 */
public final class NotePad {
    /** ContentProvider 的全局唯一授权标识（Authority），与 AndroidManifest.xml 声明保持一致。 */
    public static final String AUTHORITY = "com.google.provider.NotePad";

    /** 工具契约类禁止实例化。 */
    private NotePad() {
    }

    /**
     * 便签主表（{@code notes}）的字段、URI 与状态常量契约。
     */
    public static final class Notes implements BaseColumns {

        /** 内部契约类禁止实例化。 */
        private Notes() {}

        /** 提供者对外暴露的 SQLite 数据表名称。 */
        public static final String TABLE_NAME = "notes";

        /*
         * URI 路径与模式定义
         */

        /** ContentProvider 使用的标准协议前缀。 */
        private static final String SCHEME = "content://";

        /** 便签集合路径段。 */
        private static final String PATH_NOTES = "/notes";

        /** 单条便签路径前缀。 */
        private static final String PATH_NOTE_ID = "/notes/";

        /** 单条便签 URI 路径中便签 ID 所处的段索引（从 0 开始，索引 0 为 "notes"，索引 1 为 ID）。 */
        public static final int NOTE_ID_PATH_POSITION = 1;

        /** 桌面实时文件夹（Live Folder）查询路径段。 */
        private static final String PATH_LIVE_FOLDER = "/live_folders/notes";

        /** 便签分享长图缓存文件流 URI 路径前缀。 */
        private static final String PATH_SHARE_IMAGE = "/share_image/";

        /** 便签列表集合的标准 {@code content://} URI，用于批量查询、插入与条件删除。 */
        public static final Uri CONTENT_URI =  Uri.parse(SCHEME + AUTHORITY + PATH_NOTES);

        /**
         * 单条便签的 URI 基础前缀。调用方需在其后追加数字型便签 ID（如通过 {@code ContentUris.withAppendedId}）
         * 以定位具体记录。
         */
        public static final Uri CONTENT_ID_URI_BASE
            = Uri.parse(SCHEME + AUTHORITY + PATH_NOTE_ID);

        /**
         * 单条便签的 URI 匹配模式（含通配数字占位符），用于 Intent Filter 匹配或构造模板 Intent。
         */
        public static final Uri CONTENT_ID_URI_PATTERN
            = Uri.parse(SCHEME + AUTHORITY + PATH_NOTE_ID + "/#");

        /**
         * 便签分享长图的只读文件流 URI 基础前缀（格式：{@code content://com.google.provider.NotePad/share_image/<id>}）。
         */
        public static final Uri CONTENT_SHARE_IMAGE_URI_BASE
            = Uri.parse(SCHEME + AUTHORITY + PATH_SHARE_IMAGE);

        /** 桌面实时文件夹（Live Folder）专用的便签集合查询 URI。 */
        public static final Uri LIVE_FOLDER_URI
            = Uri.parse(SCHEME + AUTHORITY + PATH_LIVE_FOLDER);

        /*
         * MIME 类型与默认排序定义
         */

        /** 便签集合目录（多条记录）的自定义 MIME 类型，对应 {@link #CONTENT_URI}。 */
        public static final String CONTENT_TYPE = "vnd.android.cursor.dir/vnd.google.note";

        /** 单条便签记录的自定义 MIME 类型，对应基于 ID 的单条便签 URI。 */
        public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/vnd.google.note";

        /** 默认排序规则：置顶便签优先（{@code is_pinned DESC}），同级别按最近修改时间倒序（{@code modified DESC}）。 */
        public static final String DEFAULT_SORT_ORDER = "is_pinned DESC, modified DESC";

        /*
         * 数据表列名定义（对应 Schema v6）
         */

        /** 便签标题列名（类型：TEXT）。 */
        public static final String COLUMN_NAME_TITLE = "title";

        /** 便签正文内容列名（类型：TEXT）。 */
        public static final String COLUMN_NAME_NOTE = "note";

        /** 创建时间戳列名，单位为毫秒（类型：INTEGER，源自 {@code System.currentTimeMillis()}）。 */
        public static final String COLUMN_NAME_CREATE_DATE = "created";

        /** 最后修改时间戳列名，单位为毫秒（类型：INTEGER，源自 {@code System.currentTimeMillis()}）。 */
        public static final String COLUMN_NAME_MODIFICATION_DATE = "modified";

        /** 用户自定义分类名称列名（类型：TEXT，默认空字符串）。 */
        public static final String COLUMN_NAME_CATEGORY = "category";

        /** 便签信纸/卡片背景色列名，存储 ARGB 整型色值（类型：INTEGER）。 */
        public static final String COLUMN_NAME_COLOR = "color";

        /** 置顶标记列名：{@code 1} 表示已置顶，{@code 0} 表示未置顶（类型：INTEGER）。 */
        public static final String COLUMN_NAME_IS_PINNED = "is_pinned";

        /**
         * 便签生命周期状态列名（类型：INTEGER）。
         * 取值对应 {@link #STATUS_ACTIVE}（0）、{@link #STATUS_ARCHIVED}（1）、{@link #STATUS_TRASHED}（2）。
         */
        public static final String COLUMN_NAME_STATUS = "status";

        /** 结构化标签列名，以英文逗号分隔存储多个标签名（类型：TEXT）。 */
        public static final String COLUMN_NAME_TAGS = "tags";

        /** 富文本样式 Span 序列化数据列名，以 JSON 数组字符串存储（类型：TEXT）。 */
        public static final String COLUMN_NAME_STYLE_SPANS = "style_spans";

        /*
         * 便签生命周期状态常量
         */

        /** 正常活跃状态（收件箱/日常列表可见）。 */
        public static final int STATUS_ACTIVE = 0;

        /** 已归档状态（移入归档库保存，不显示在默认活跃列表）。 */
        public static final int STATUS_ARCHIVED = 1;

        /** 已移入废纸篓状态（软删除状态，等待彻底清除或恢复）。 */
        public static final int STATUS_TRASHED = 2;

        /*
         * 标准信纸与卡片背景色板常量（ARGB）
         */

        /** 默认纯白信纸色。 */
        public static final int COLOR_DEFAULT_WHITE = 0xFFFFFFFF;

        /** 暖黄色信纸色。 */
        public static final int COLOR_WARM_YELLOW = 0xFFFDF8E7;

        /** 护眼浅绿信纸色。 */
        public static final int COLOR_EYE_GREEN = 0xFFE8F5E9;

        /** 极客浅蓝信纸色。 */
        public static final int COLOR_GEEK_BLUE = 0xFFEBF3FF;

        /** 珊瑚浅粉信纸色。 */
        public static final int COLOR_CORAL_PINK = 0xFFFFF1F2;

        /** 雾霭浅紫信纸色。 */
        public static final int COLOR_MIST_LAVENDER = 0xFFF3EEFF;
    }
}
