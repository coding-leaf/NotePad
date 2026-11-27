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

import android.content.ContentResolver;
import android.database.Cursor;

import com.example.android.notepad.NotePad;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 结构化多标签解析、规范化、序列化与 SQLite 精确边界筛选工具类。
 * <p>
 * 负责维护 {@link NotePad.Notes#COLUMN_NAME_TAGS} 中以英文逗号分隔的多标签数据格式，
 * 提供标签去重与长度裁剪、列表卡片紧凑展示格式化、精确逗号边界 {@code LIKE} 条件构造，
 * 以及全库活跃标签聚合查询。
 * <p>
 * 主要协作模块：{@link NotePad}、{@link com.example.android.notepad.NotesList}、
 * {@link com.example.android.notepad.NoteEditor}。
 */
public final class TagHelper {

    /** 单个标签允许保留的最大字符长度。 */
    public static final int MAX_TAG_LENGTH = 20;

    /** 预编译标签换行与制表符清洗正则，避免重复编译开销。 */
    private static final Pattern TOKEN_WHITESPACE_PATTERN = Pattern.compile("[\\r\\n\\t]+");
    /** 预编译连续空格压缩正则。 */
    private static final Pattern MULTI_SPACE_PATTERN = Pattern.compile(" +");

    /** 纯静态工具类禁止实例化。 */
    private TagHelper() {}

    /**
     * 将逗号分隔的原始标签字符串解析为去重且规范化后的标签列表。
     *
     * @param rawCsv 数据库存储的原始逗号分隔标签串，允许为 {@code null} 或空串
     * @return 规范化且保持原有顺序的标签列表（永不为 {@code null}）
     */
    public static List<String> parseTags(String rawCsv) {
        if (rawCsv == null || rawCsv.length() == 0) {
            return new ArrayList<String>();
        }
        // 同时兼容英文半角逗号与中文全角逗号
        return normalizeTags(Arrays.asList(rawCsv.split("[,\\uFF0C]")));
    }

    /**
     * 规范化一组原始标签字符串：按半角/全角逗号拆分、清理换行与多余空白、剥离前导 {@code #}、
     * 按 {@link #MAX_TAG_LENGTH} 截断，并利用 {@link LinkedHashSet} 保序去重。
     *
     * @param rawTags 原始标签字符串集合，允许为 {@code null} 或包含 {@code null} 元素
     * @return 去重并清洗后的有效标签列表（永不为 {@code null}）
     */
    public static List<String> normalizeTags(Collection<String> rawTags) {
        Set<String> normalized = new LinkedHashSet<String>();
        if (rawTags == null || rawTags.isEmpty()) {
            return new ArrayList<String>();
        }
        for (String raw : rawTags) {
            if (raw == null) {
                continue;
            }
            String[] tokens = raw.split("[,\\uFF0C]");
            for (int i = 0; i < tokens.length; i++) {
                String token = normalizeSingleToken(tokens[i]);
                if (token.length() > 0) {
                    normalized.add(token);
                }
            }
        }
        return new ArrayList<String>(normalized);
    }

    /**
     * 将标签集合规范化并序列化为无首尾多余逗号的英文逗号分隔字符串。
     *
     * @param tags 待序列化的标签集合
     * @return 规范化后的 CSV 字符串；若无有效标签则返回空串 {@code ""}
     */
    public static String serializeTags(Collection<String> tags) {
        List<String> normalized = normalizeTags(tags);
        if (normalized.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < normalized.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(normalized.get(i));
        }
        return sb.toString();
    }

    /**
     * 将存储的 CSV 标签串格式化为适合列表卡片展示的紧凑文本（例如 {@code "#work  #ideas +2"}）。
     *
     * @param rawCsv 数据库存储的逗号分隔标签串
     * @param maxTags 最多直接展示的标签个数；传 {@code <= 0} 表示全部展示不折叠
     * @return 格式化后的展示字符串；无有效标签时返回空串 {@code ""}
     */
    public static String formatTagsForDisplay(String rawCsv, int maxTags) {
        List<String> tags = parseTags(rawCsv);
        if (tags.isEmpty()) {
            return "";
        }
        int limit = (maxTags > 0) ? Math.min(maxTags, tags.size()) : tags.size();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < limit; i++) {
            if (i > 0) {
                sb.append("  ");
            }
            sb.append('#').append(tags.get(i));
        }
        if (tags.size() > limit) {
            sb.append(" +").append(tags.size() - limit);
        }
        return sb.toString();
    }

    /**
     * 构造带精确逗号边界约束的 SQLite {@code WHERE} 选择子句。
     * <p>
     * 通过在字段首尾包裹逗号 {@code (',' || tags || ',')} 配合 {@code LIKE ? ESCAPE '\'}，
     * 防止搜索 {@code "work"} 时误命中 {@code "workspace"}，需与 {@link #buildExactTagSelectionArg(String)} 配对使用。
     *
     * @return 可直接拼接进查询 {@code selection} 的 SQL 片段
     */
    public static String buildExactTagSelection() {
        return "((',' || " + NotePad.Notes.COLUMN_NAME_TAGS + " || ',') LIKE ? ESCAPE '\\')";
    }

    /**
     * 为 {@link #buildExactTagSelection()} 构造经过转义与边界包裹的 {@code LIKE} 查询参数。
     * <p>
     * 会对标签内容中的 SQL 通配符 {@code \}、{@code %}、{@code _} 进行反斜杠转义，并在两侧添加逗号边界。
     *
     * @param tag 目标筛选标签名称
     * @return 形如 {@code "%,tag,%"} 的安全参数；当标签规范化后为空时返回 {@code "%,,%"}（不匹配常规标签）
     */
    public static String buildExactTagSelectionArg(String tag) {
        String normalized = normalizeSingleToken(tag);
        if (normalized.length() == 0) {
            return "%,,%";
        }
        // 对 LIKE 特殊通配字符做转义，避免标签自身包含 % 或 _ 时破坏精确匹配语义
        StringBuilder escaped = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c == '\\' || c == '%' || c == '_') {
                escaped.append('\\');
            }
            escaped.append(c);
        }
        return "%," + escaped.toString() + ",%";
    }

    /**
     * 查询所有活跃状态（{@link NotePad.Notes#STATUS_ACTIVE} 或 {@code NULL}）的便签，提取去重后的全部标签列表，
     * 并按最近修改的便签优先顺序返回。
     *
     * @param resolver 用于查询便签数据库的内容解析器，允许为 {@code null}
     * @return 去重后的标签列表；若 {@code resolver} 为 {@code null} 或无标签则返回空列表
     */
    public static List<String> queryDistinctTags(ContentResolver resolver) {
        return queryDistinctTags(resolver, null);
    }

    /**
     * 查询指定笔记本分类下所有活跃状态（{@link NotePad.Notes#STATUS_ACTIVE} 或 {@code NULL}）便签的去重标签列表，
     * 并按最近修改的便签优先顺序返回。
     *
     * @param resolver       用于查询便签数据库的内容解析器，允许为 {@code null}
     * @param categoryFilter 笔记本分类筛选条件：{@code null} 表示全部活跃笔记，
     *                       空串 {@code ""} 表示未分类笔记，非空字符串表示指定分类名称
     * @return 去重后的标签列表；若 {@code resolver} 为 {@code null} 或无标签则返回空列表
     */
    public static List<String> queryDistinctTags(ContentResolver resolver, String categoryFilter) {
        if (resolver == null) {
            return new ArrayList<String>();
        }
        StringBuilder selection = new StringBuilder();
        List<String> args = new ArrayList<String>();
        selection.append("(")
                .append(NotePad.Notes.COLUMN_NAME_STATUS).append(" IS NULL OR ")
                .append(NotePad.Notes.COLUMN_NAME_STATUS).append(" = ?)");
        args.add(String.valueOf(NotePad.Notes.STATUS_ACTIVE));
        selection.append(" AND ").append(NotePad.Notes.COLUMN_NAME_TAGS).append(" IS NOT NULL");
        selection.append(" AND ").append(NotePad.Notes.COLUMN_NAME_TAGS).append(" != ''");

        if (categoryFilter != null) {
            if (categoryFilter.isEmpty()) {
                selection.append(" AND (")
                        .append(NotePad.Notes.COLUMN_NAME_CATEGORY).append(" IS NULL OR ")
                        .append(NotePad.Notes.COLUMN_NAME_CATEGORY).append(" = '')");
            } else {
                selection.append(" AND ").append(NotePad.Notes.COLUMN_NAME_CATEGORY).append(" = ?");
                args.add(categoryFilter);
            }
        }

        Set<String> distinct = new LinkedHashSet<String>();
        Cursor cursor = resolver.query(
                NotePad.Notes.CONTENT_URI,
                new String[] { NotePad.Notes.COLUMN_NAME_TAGS },
                selection.toString(),
                args.toArray(new String[args.size()]),
                NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " DESC"
        );
        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    String raw = cursor.getString(0);
                    List<String> parsed = parseTags(raw);
                    distinct.addAll(parsed);
                }
            } finally {
                cursor.close();
            }
        }
        return new ArrayList<String>(distinct);
    }

    /**
     * 清洗单个标签词元：合并换行/制表符、剥离全部前导 {@code #} 号、压缩连续空格并限制最大长度。
     *
     * @param raw 单个原始标签词元
     * @return 清洗后的规范化标签字符串；无效或空白时返回空串 {@code ""}
     */
    private static String normalizeSingleToken(String raw) {
        if (raw == null) {
            return "";
        }
        String token = TOKEN_WHITESPACE_PATTERN.matcher(raw).replaceAll(" ").trim();
        while (token.startsWith("#")) {
            token = token.substring(1).trim();
        }
        token = MULTI_SPACE_PATTERN.matcher(token).replaceAll(" ");
        if (token.length() > MAX_TAG_LENGTH) {
            token = token.substring(0, MAX_TAG_LENGTH).trim();
        }
        return token;
    }
}
