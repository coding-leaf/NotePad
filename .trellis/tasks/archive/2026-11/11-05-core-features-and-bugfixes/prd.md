# NotePad 基础体验修复、条目卡片排版与时间显示、笔记查询功能

## Goal

为 Android NotePad 应用修复影响日常使用的原版缺陷，并将主界面列表升级为仿云笔记卡片式排版（支持年月分组头、蓝色文档图标、单行加粗标题、两行正文摘要与精确到时分的时间戳显示），同时提供按标题或正文内容实时过滤的笔记查询功能。

## Background & Confirmed Evidence

- **数据层与 ContentProvider (`NotePad.java`, `NotePadProvider.java`)**：
  - `notes` 表已包含 `_id`、`title` (TEXT)、`note` (TEXT)、`created` (INTEGER, 毫秒时间戳)、`modified` (INTEGER, 毫秒时间戳)。
  - `NotePadProvider.insert()` (`NotePadProvider.java:495-531`) 默认将 `created` 和 `modified` 设为 `System.currentTimeMillis()`，默认标题为系统 `<Untitled>`，默认正文为 `""`。
  - `NotePadProvider.query()` (`NotePadProvider.java:258-341`) 支持 `NOTES` URI 查询并透传 `selection` 与 `selectionArgs`，默认排序为 `modified DESC`。
- **参考图特征 (`D:\Download/qq_pic_merged_1793861461145.jpg`)**：
  - 列表背景为柔和浅灰蓝色（`#F4F6F9`），上方展示年月分组标题（如 `2026年11月`，浅灰蓝粗体文字）。
  - 笔记条目为白色圆角卡片（`#FFFFFF`）：顶部左侧为蓝色圆角文档图标 + 右侧单行加粗深色标题（超出 `...` 省略）；中部为最多 2 行浅灰色正文摘要（超出 `...` 省略）；底部为浅灰色时间戳。

## Requirements

### R1: 原版基础 BUG 与体验修复
1. **R1.1 空笔记显式保存与返回键丢弃区分 (`NoteEditor.java:301-334`, `NoteEditor.java:377-395`)**：
   - 当用户点击菜单中的 **Save（保存，`R.id.menu_save`）** 时，标记显式保存状态（如 `mExplicitSave = true`）：即使笔记正文为空（`length == 0`），也允许保留并保存该记录（若处于新建 `STATE_INSERT` 且标题未指定，则保留默认标题 `<Untitled>` 或回退为 `getText(android.R.string.untitled).toString()`，避免 `updateNote` 将标题覆盖为空串 `""`），不在 `onPause()` 中静默删除。
   - 当用户未点击 Save 而是直接按返回键退出且笔记正文为空（`isFinishing() && length == 0 && !mExplicitSave`）时，执行 `setResult(RESULT_CANCELED); deleteNote();` 并弹出 `Toast.makeText(this, R.string.nothing_to_save, Toast.LENGTH_SHORT).show()` 给予明确反馈。
2. **R1.2 剪贴板粘贴列索引错位修复 (`NoteEditor.java:424-431`)**：
   - 在 `performPaste()` 中读取剪贴板笔记 `Cursor orig` 时，将 `mCursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_NOTE)` 和 `mCursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)` 修正为使用 `orig.getColumnIndex(...)`。
3. **R1.3 修改标题同步更新修改时间 (`TitleEditor.java:132-158`)**：
   - 在 `TitleEditor.onPause()` 更新 `COLUMN_NAME_TITLE` 时，同步写入 `values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, System.currentTimeMillis())`，使列表时间戳与默认排序实时反映标题修改。
4. **R1.4 浅色主题统一 (`AndroidManifest.xml:37`)**：
   - 将 `NotesList` Activity 的主题设置为 `@android:style/Theme.Holo.Light.DarkActionBar`（或 `@android:style/Theme.Holo.Light`），消除与 `NoteEditor` 浅色主题的割裂感，适配浅色云笔记卡片界面。

### R2: NoteList 仿参考图卡片排版与时间戳显示
1. **R2.1 查询列扩展 (`NotesList.java:63-67`)**：
   - 将 `NotesList.PROJECTION` 扩展为包含 `_ID`、`COLUMN_NAME_TITLE`、`COLUMN_NAME_NOTE`、`COLUMN_NAME_MODIFICATION_DATE`。
2. **R2.2 卡片式条目布局 (`app/src/main/res/layout/noteslist_item.xml`)**：
   - 列表整体背景设为浅灰蓝色 `#F4F6F9`，隐藏默认分割线或使用透明间距。
   - 每个列表项顶部包含可选的年月分组头 `TextView`（`@+id/text_month_header`，格式 `yyyy年MM月`，如 `2026年11月`）：当当前条目的年月与上一条不同（或为第一条）时显示，相同时隐藏（`View.GONE`）。
   - 卡片主体采用白色圆角背景 Drawable（`@drawable/bg_note_card`）：
     - **顶部行**：左侧蓝色笔记图标（Vector/Shape 图层实现的蓝色圆角文档图标 `@drawable/ic_note_doc`）+ 右侧单行加粗标题 `TextView`（保持 `android:id="@android:id/text1"`，颜色 `#1D2129`，字号 `18sp`，`singleLine="true"`，`ellipsize="end"`）。
     - **中部行**：正文内容摘要 `TextView`（`@+id/text_content`，颜色 `#6E7681`，字号 `15sp`，`maxLines="2"`，`ellipsize="end"`；若正文为空则显示占位提示如“暂无正文内容”或隐藏多余空白）。
     - **底部行**：时间戳 `TextView`（`@+id/text_time`，颜色 `#86909C`，字号 `14sp`，格式化为 `yyyy.MM.dd HH:mm`，如 `2026.11.05 14:30`，使用本地时区 `SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault())`）。

### R3: 笔记查询功能（按标题或内容查询）
1. **R3.1 ActionBar 搜索框集成 (`app/src/main/res/menu/list_options_menu.xml`, `NotesList.java`)**：
   - 在 `list_options_menu.xml` 中新增搜索菜单项 `@+id/menu_search`，使用 `android:actionViewClass="android.widget.SearchView"` 并设置 `android:showAsAction="always|collapseActionView"`（或 `ifRoom|collapseActionView`），提供放大镜图标与搜索提示词（如 `@string/menu_search` / `@string/search_hint`）。
2. **R3.2 按标题或正文内容实时过滤 (`NotesList.java`)**：
   - 为 `SearchView` 设置 `OnQueryTextListener`：当输入文本变化（`onQueryTextChange`）或提交（`onQueryTextSubmit`）时：
     - 若关键字为空白，查询全部笔记（`selection = null, selectionArgs = null`）。
     - 若关键字非空，构造参数化查询条件：`COLUMN_NAME_TITLE + " LIKE ? OR " + COLUMN_NAME_NOTE + " LIKE ?"`，`selectionArgs = new String[] { "%" + keyword + "%", "%" + keyword + "%" }`。
   - 通过更新 `SimpleCursorAdapter` 的 Cursor（`adapter.changeCursor(newCursor)` 或重新查询）实时刷新列表，严禁拼接原始 SQL 字符串。

## Acceptance Criteria

- [ ] **AC1（空笔记显式保存）**：新建笔记不输入任何正文，直接点击右上角“Save”，返回 `NotesList` 后列表中存在一条标题为 `<Untitled>` 的笔记卡片，不会静默消失。
- [ ] **AC2（空笔记返回丢弃）**：新建笔记不输入任何正文，直接按系统返回键退出，笔记被自动删除，且屏幕弹出 Toast 提示。
- [ ] **AC3（复制粘贴正常）**：长按列表中的笔记选择“Copy”，再从菜单选择“Paste”，新笔记正确复制原笔记的标题与正文，无崩溃或列索引错位。
- [ ] **AC4（卡片排版与时间戳）**：`NotesList` 为浅色背景配白色圆角卡片，卡片上方按年月显示 `yyyy年MM月` 分组头，卡片内依次展示蓝色文档图标+加粗单行标题、最多2行正文摘要、底部 `yyyy.MM.dd HH:mm` 格式时间戳；新建或编辑笔记（含修改标题）后时间戳实时更新。
- [ ] **AC5（按标题或内容搜索）**：点击 `NotesList` 顶部搜索图标输入关键字，列表实时过滤出标题包含该关键字**或**正文内容包含该关键字的笔记；清空搜索词后恢复显示全部笔记。
- [ ] **AC6（构建与测试通过）**：`./gradlew assembleDebug test compileDebugAndroidTestSources` 零错误通过，且 `NotePadActivityTest` 与 `NotePadProviderTest` 保持兼容。

## Out of Scope

- 期中实验附加功能（如编辑器/列表背景色切换、按不同字段排序菜单、笔记分类文件夹、导出文本文件等）不在本任务范围内，后续单独规划。
