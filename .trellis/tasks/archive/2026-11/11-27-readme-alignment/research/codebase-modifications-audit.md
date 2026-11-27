# Research: NotePad 代码改造全面盘点（课程作业 README 事实依据）

- **Query**: 全面盘点 `NotePad` 仓库基于原版 AOSP NotePad 的全部代码改造、当前工作区状态、现有 README/素材情况，并按基础模块与扩展模块给出精准的文件/行号支撑与核心代码块推荐。
- **Scope**: `app/src/main/**`、`app/src/androidTest/**`、`app/build.gradle`、`build.gradle`、`README.md`、`docs/**`、Git 历史（`d1cbec9` 至 `e9f5a4e` 及当前未提交工作区）。
- **Date**: 2026-11-27

---

## 0. 仓库状态、Git 演进与现有 README / 截图素材

### 0.1 Git 基线与改造分界点
- **原版 AOSP NotePad 基线（共 5 个原始提交）**：
  - `d1cbec9` Initial commit → `410f9a3` Some files to add → `c3191eb` Add codes files → `31b3abf` Modify the readme, add tutorials → **`9279eab` Modify readme**（原始基线终点）。
  - 基线形态：`compileSdkVersion 23 / minSdkVersion 11 / targetSdkVersion 23`，仅 6 个平铺 Java 类（`NotePad`、`NotePadProvider`、`NotesList`、`NoteEditor`、`TitleEditor`、`NotesLiveFolder`），数据库版本 `DATABASE_VERSION = 2`（5 列），列表项为单行 `TextView`，无搜索、无样式美化。
- **本项目迭代历史（`1a35452` 至今）**：
  - `fcba4b6` / `2c63b9a`：修复空笔记保存与粘贴列索引，实现卡片列表、时间戳、月份分组头与标题/正文搜索。
  - `ca539fa` / `2953f86` / `95ea8e9`：升级 Material Light 主题、内联标题+正文编辑、实时字数、分类筛选、搜索高亮。
  - `d16503b`：Schema v4（置顶、色卡、待办清单、JSON 备份恢复）。
  - `8864f54` / `18fec2a`：Schema v5（活跃/归档/回收站生命周期、Canvas 16×7 热力图、底部胶囊批量操作坞、随机漫步、离屏长图分享、笔记本中心面板）。
  - `604b295` / `4a41d16` / `b2b2979`：Schema v6（结构化多标签 `tags`、无符号 WYSIWYG 富文本 `style_spans`、移除时间标签、修复多格式换行与快捷栏切换态）。
  - `893cc90`：SDK 升级（`compileSdk 37 / minSdk 23 / targetSdk 36`）、Edge-to-Edge 与挖孔屏适配（`UiInsetsHelper`）、侧滑分类抽屉、预设分类选择器。
  - `064307c`：侧边栏重构、6 套纸感卡片主题、OPPO（ColorOS）风格编辑器顶栏与底部三态面板、撤销/重做与 3 种信纸底纹。

### 0.2 当前工作区未提交改动说明（`git status --short`）
当前工作区共有 **34 个已跟踪修改文件 + 4 个未跟踪条目**（共 38 行 `git status --short` 输出，**无构建产物**），归属为两类内容：
1. **代码与测试改造（25 个已跟踪文件 + 1 个新增 Java 文件 `PaperDialogHelper.java`，合计 `+2789 / -642` 行）**：对应尚未归档的任务 `.trellis/tasks/11-26-ui-ux-perf-audit/`，核心包含：
   - 清理全项目 27 处装饰性 Emoji 残留（保留功能性 `☐`/`☑`）；
   - 顶部分类栏与右侧固定 `#` 标签筛选浮层解耦（方案 A1，`NotesList.java` / `notes_list.xml` / `TagHelper.java`）；
   - 编辑器格式面板展开时允许点选正文、光标实时驱动格式按钮同步（`NoteEditor.java` / `RichTextSpanHelper.java`）；
   - 全局纸墨极简风统一（重构 `CategoryPickerDialog.java`、暖黄搜索高亮 `SearchHighlightHelper.java`、新增 `PaperDialogHelper.java` 统一 `AlertDialog`）；
   - 5 项性能热路径优化（`EditorUndoManager` 懒捕获防抖、`TodoHelper` 局部区间更新、`NoteViewHolder` 缓存与 `CardColorHelper` 原地更新 `RippleDrawable`、200ms 搜索防抖、`LinedEditText` 点阵 `BitmapShader` 平铺缓存）；
   - 同步扩充 3 个仪器测试类（`NoteEditorTest.java`、`NotePadActivityTest.java`、`NotePadProviderTest.java`）。
2. **Trellis 工作流脚本/规范与课程文档（9 个已跟踪 `.agent/`/`.trellis/` 文件 + 3 个未跟踪条目）**：
   - `.trellis/tasks/11-26-ui-ux-perf-audit/`（上一项改造任务目录）；
   - `.trellis/tasks/11-27-readme-alignment/`（当前 README 任务目录）；
   - `docs/期中实验_NotePad记事本应用.pdf`（未跟踪的课程实验指导书 PDF）。

### 0.3 现有 README 与截图素材盘点
- **根目录 `README.md`（155 行）**：**严重滞后于当前代码**！最后一次主要更新停留在 Schema v5 阶段（commit `993b195`），目前存在多处与代码事实不符的过时表述：
  - 仍声称 `API 11–23`（实际已升级为 `compileSdk 37 / minSdk 23 / targetSdk 36`）；
  - 仍写 `Schema v5` 与 9 列（实际已演进至 **Schema v6，11 列**，新增 `tags`、`style_spans`）；
  - 仍写 5 种背景色与旧快捷栏 `🕒 时间` 按钮（实际已升级为 **6 种纸感色卡 + 3 种底纹 + OPPO 风格底部三态面板**，且 `🕒 时间` 按钮已于 `604b295` 移除）；
  - 仍写 `./gradlew test`（本工程无 `app/src/test/`，全部 JUnit 3 测试在 `app/src/androidTest/`，运行 `test` 执行 0 个用例）；
  - 缺少课程作业要求的「基础模块（时间戳、搜索）逐步实现说明、核心代码块、运行截图展示」。
- **`docs/需求分析与系统架构设计书.md`（329 行）**：同样停留在 Schema v5 / API 11–23 阶段。
- **截图素材现状**：**仓库中目前没有任何 App 运行截图目录或截图文件**（无 `images/`、`screenshots/`、`docs/*.png`）。现有全部 `.png` 仅是原版 AOSP 遗留在 `app/src/main/res/drawable*/` 下的图标素材（`app_notes.png`、`ic_menu_*.png`、`live_folder_notes.png`）。因此 README 中需预留清晰的截图占位路径与拍摄清单。

---

## 一、改造总览（基于原版 AOSP NotePad 的全部改动）

### 1.1 代码模块与分层架构变化
从原版 6 个平铺类重构为 **25 个 Java 类（4 个职责包）**，全程严守 **纯 Android Platform SDK（零 AndroidX / AppCompat / Material3 / 第三方库依赖）**：

| 层级/包名 | 文件清单 | 变化类型 | 职责概述 |
| :--- | :--- | :--- | :--- |
| 根包 (`notepad/`) | `NotePad.java` (181 行) | 深度扩展 | Schema v6 公共契约、状态机常量、6 色板常量、分享长图 URI |
| 根包 (`notepad/`) | `NotePadProvider.java` (709 行) | 深度扩展 | SQLite v6 无损迁移、11 列投影、`openFile()` 只读长图流 |
| 根包 (`notepad/`) | `NotesList.java` (2646 行) | 全面重构 | 主列表中枢：卡片/分组头、搜索防抖高亮、分类+标签筛选、三态工作区、排序、批量调度 |
| 根包 (`notepad/`) | `NoteEditor.java` (3810 行) | 全面重构 | 内联标题+正文、OPPO 风自定义顶栏与底部三态面板、富文本/待办/底纹/撤销重做/回收站只读态 |
| 根包 (`notepad/`) | `TitleEditor.java` (155 行)、`NotesLiveFolder.java` (84 行) | 兼容维护 | 修复修改时间戳、替换弃用 `requery()`、适配现代主题与中文注释 |
| `data/` | `BackupRestoreHelper.java` (272 行)、`NoteStatsHelper.java` (311 行) | **新增** | JSON v6 备份与幂等合并恢复；112 天热力图分桶、Streak 与待办完成率统计 |
| `util/` | `CardColorHelper.java` (678 行)、`EditorUndoManager.java` (427 行)、`NoteCardRenderer.java` (385 行)、`NoteShareHelper.java` (172 行)、`PaperDialogHelper.java` (135 行)、`PaperPatternHelper.java` (119 行)、`RichTextSpanHelper.java` (1598 行)、`SearchHighlightHelper.java` (89 行)、`TagHelper.java` (266 行)、`TodoHelper.java` (641 行)、`UiInsetsHelper.java` (641 行) | **新增 (11 个)** | 6 色卡片渲染与色卡弹窗、撤销重做、离屏长图渲染、分享调度、纸墨弹窗统一、纸张底纹、11 种 WYSIWYG 富文本 Span 引擎、搜索高亮、多标签边界查询、待办/列表自动续行、Edge-to-Edge/IME/响应式适配 |
| `widget/` | `BatchActionBarView.java` (262 行)、`CategoryPickerDialog.java` (582 行)、`HeatmapView.java` (419 行)、`InsightsHeatmapDialog.java` (366 行)、`NotebookHubDialog.java` (1832 行)、`RandomWalkDialog.java` (312 行) | **新增 (6 个)** | 底部悬浮批量胶囊栏、分类选择弹窗、纯 Canvas 16×7 热力图视图、数据洞察弹窗、左侧滑出式笔记本抽屉、随机漫步抽卡弹窗 |
| `androidTest/` | `NoteEditorTest.java` (1929 行)、`NotePadActivityTest.java` (1457 行)、`NotePadProviderTest.java` (1299 行)、`TitleEditorTest.java` (88 行) | 新增/大幅扩充 | 4773 行 JUnit 3 仪器自动化测试覆盖数据契约、列表交互与编辑器富文本 |

### 1.2 布局、菜单与资源文件变化
- **布局 XML (`res/layout/`)**：
  - **新增** `notes_list.xml` (282 行)：原版 `NotesList` 无自定义布局（直接用 `ListActivity` 默认列表），现新增顶部单行导航栏（侧边栏入口 + 横向分类胶囊 + 右侧固定 `#` 标签筛选 / 工作区提示条）、热力图日期筛选提示条、独立空状态视图、右下角 FAB 按钮及底部 `BatchActionBarView`。
  - **重构** `noteslist_item.xml` (207 行)：由单行 `TextView` 重构为含分组头、左侧 4dp 强调色条、多选勾选框、标题、2 行摘要、底部元信息行（时间戳 + 分类/状态/待办徽章）、`#标签` 徽章行与右侧 48dp 置顶图钉按钮的现代纸感卡片。
  - **重构** `note_editor.xml` (943 行)：由单个 `LinedEditText` 重构为自定义纯墨顶栏（返回、撤销/重做、分享/完成、更多、回收站恢复/彻底删除）、无框元信息行（时间/字数 + 笔记本分类 + 置顶）、横向多标签栏、内联标题+正文编辑区、以及底部三态互斥栏（空闲悬浮胶囊 / 贴键盘一级快捷条 / 独占式二级面板：格式、外观、插入）。
  - **更新** `title_editor.xml` (55 行)：适配现代浅色弹窗排版。
- **菜单 XML (`res/menu/`)**：
  - `list_options_menu.xml`：原版仅「新建 + 粘贴」，现改为 `SearchView` 搜索（唯一顶栏图标）+ 溢出菜单（数据统计与热力图、随机漫步、批量管理、4 维排序子菜单、本地 JSON 备份与恢复、粘贴、清空最近删除）。新建入口移至页面右下角 FAB。
  - `list_context_menu.xml`：新增置顶/取消置顶、归档/取消归档、恢复、批量多选、分享，与原有打开、复制、删除构成上下文操作。
  - `editor_options_menu.xml`：适配并扩展保存、置顶、6 色背景子菜单、分享、归档、恢复、还原、移入删除（编辑器页另以自定义顶栏 + `PopupWindow` 作为主交互入口，同时保留 OptionsMenu 兼容性）。
- **其他资源**：新增 **70+ 个纯原生 Vector Drawable / Shape / Selector XML**（`res/drawable/`）、自适应桌面图标（`res/mipmap-anydpi-v26/` + `drawable-v26/ic_launcher_monochrome.xml`）、`res/color/text_format_toggle.xml`、拆分后的色板/尺寸/文案资源（`colors.xml`、`colors_cards.xml`、`colors_editor.xml`、`dimens.xml`、`dimens_editor.xml`、`values-sw600dp/dimens.xml`、`styles.xml`、`values-v28/styles.xml`、`strings_cards_sidebar.xml`、`strings_editor_format.xml`、`strings_tags_list.xml`）。

### 1.3 数据库表结构与升级逻辑（Schema v2 → v6）
- 契约文件：`app/src/main/java/com/example/android/notepad/NotePad.java:107-180`
- 提供者文件：`app/src/main/java/com/example/android/notepad/NotePadProvider.java:67-70, 114-236, 510-547, 677-698`
- **版本号变化**：`DATABASE_VERSION` 从原版 `2` 演进至 **`6`**。
- **`notes` 表完整字段对比**：

| 列名 | SQLite 类型 | 默认值 | 引入版本 | 用途说明 |
| :--- | :--- | :--- | :--- | :--- |
| `_id` | `INTEGER PRIMARY KEY` | 自增 | 原版 v2 | 笔记主键 |
| `title` | `TEXT` | `<Untitled>` | 原版 v2 | 笔记标题 |
| `note` | `TEXT` | `""` | 原版 v2 | 笔记正文（含待办前缀纯文本） |
| `created` | `INTEGER` | 当前毫秒 | 原版 v2 | 创建时间戳 |
| `modified` | `INTEGER` | 当前毫秒 | 原版 v2 | 最后修改时间戳 |
| `category` | `TEXT` | `''` | **改造 v3** | 笔记本分类名称 |
| `color` | `INTEGER` | `-1` (`0xFFFFFFFF`) | **改造 v4** | 6 色信纸/卡片 ARGB 色值 |
| `is_pinned` | `INTEGER` | `0` | **改造 v4** | 置顶标记（`1`=置顶，`0`=普通） |
| `status` | `INTEGER` | `0` | **改造 v5** | 生命周期状态（`0`=活跃，`1`=归档，`2`=最近删除） |
| `tags` | `TEXT` | `''` | **改造 v6** | 结构化多标签（英文逗号分隔 CSV） |
| `style_spans` | `TEXT` | `''` | **改造 v6** | WYSIWYG 富文本 Span 区间序列化 JSON 数组 |

- **无损迁移逻辑**：原版 `onUpgrade` 直接 `DROP TABLE IF EXISTS notes` 清空数据；现改为分版本 `if (oldVersion < 3/4/5/6)` 顺序执行 `ALTER TABLE notes ADD COLUMN ...`（`NotePadProvider.java:211-236`），升级零数据丢失。
- **默认排序变更**：`DEFAULT_SORT_ORDER` 由 `"modified DESC"` 改为 `"is_pinned DESC, modified DESC"`（`NotePad.java:107`）。
- **新增 URI 路由与文件流能力**：新增 `share_image/#`（匹配码 `SHARE_IMAGE = 4`，MIME `image/png`），重写 `openFile(Uri, String)`（`NotePadProvider.java:677-698`）仅允许 `"r"` 只读模式并以 `Long.parseLong()` 严格校验路径段防目录穿越，实现**零 `FileProvider` 依赖的跨进程图片分享**。

### 1.4 构建脚本与清单文件变化
- `build.gradle`：AGP 升级至 `com.android.tools.build:gradle:8.13.2`（配合 Gradle 8.13 + JDK 21）。
- `app/build.gradle`：
  - SDK 从 `compileSdk 23 / minSdk 11 / targetSdk 23` 升级至 **`compileSdk 37 / minSdk 23 / targetSdk 36`**；
  - 声明 `useLibrary 'android.test.runner' / 'android.test.base' / 'android.test.mock'` 保障高版本 API 下 JUnit 3 测试兼容；
  - **依赖块依然为零外部依赖**（无 `dependencies {}` 外部库）。
- `app/src/main/AndroidManifest.xml`：
  - 新增 `android:roundIcon="@mipmap/ic_launcher_round"`、`android:supportsRtl="true"`、`android:resizeableActivity="true"`；
  - 所有组件显式声明 `android:exported="true"`（适配 Android 12+ 强校验）；
  - `NotesList` 绑定 `@style/AppTheme`，`NoteEditor` 绑定 `@style/AppTheme.EditorNoActionBar` 与 `windowSoftInputMode="adjustResize|stateHidden"` 及旋转配置保留，`TitleEditor` 绑定 `@style/AppDialogTheme`。

---

## 二、基础模块（严格核对实际代码）

### 2.1 笔记列表显示时间戳

#### 涉及文件
- **Java**：
  - `app/src/main/java/com/example/android/notepad/NotesList.java`（投影定义 `L122-143`、格式化器初始化 `L442-460`、卡片与月份分组头绑定 `L498-540, L637-641`）
  - `app/src/main/java/com/example/android/notepad/NoteEditor.java`（编辑保存写入 `COLUMN_NAME_MODIFICATION_DATE` `L3698-3700`、编辑页元信息栏显示日期+字数 `L2851-2869`）
  - `app/src/main/java/com/example/android/notepad/TitleEditor.java`（改标题同步更新修改时间）
- **XML**：
  - `app/src/main/res/layout/noteslist_item.xml`（月份分组头 `text_month_header` `L26-37`、卡片底部时间控件 `text_time` `L115-120`）
  - `app/src/main/res/values/strings.xml`（`month_header_format` = `MMMM yyyy` `L50`、`date_time_format` = `yyyy.MM.dd HH:mm` `L51`）

#### 修改逻辑（大白话：原来怎样 → 怎么改的 → 数据流转）
1. **原来怎样**：原版 `NotesList` 的 `PROJECTION` 仅查询 `_id` 和 `title` 两列，`noteslist_item.xml` 只有一个 `@android:id/text1` 用来显示标题，虽然数据库里原本就有 `modified`（`COLUMN_NAME_MODIFICATION_DATE`）毫秒时间戳字段，但列表根本没查也没显示。
2. **怎么改的**：
   - 在 `NotesList.PROJECTION` 中加入 `COLUMN_NAME_MODIFICATION_DATE`（索引 3）及正文等字段；
   - 在 `noteslist_item.xml` 卡片底部元信息行增加 `TextView` (`@+id/text_time`)，并在卡片上方增加分组标题 `TextView` (`@+id/text_month_header`)；
   - 预创建 `SimpleDateFormat`（`yyyy.MM.dd HH:mm` 与 `MMMM yyyy`）和复用的 `Date` 对象（避免滚动时频繁 `new Date()` 触发 GC），并在自定义 `SimpleCursorAdapter` 的 `newView`/`bindView`（配合 `NoteViewHolder`）中读取 `cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE)` 格式化填充。
   - 当按修改时间排序时，通过对比当前行与上一行（`cursor.moveToPrevious()` 后 `finally` 还原位置）的年月字符串，自动决定是否显示月份分组标题（置顶区优先显示「置顶笔记」分组头）。
3. **数据流转**：`NoteEditor.updateNote()` 写入 `System.currentTimeMillis()` 到 SQLite `modified` 列 → `ContentProvider.query()` 返回含 `modified` 的 `Cursor` → `NotesList` `bindView()` 读取毫秒值 → `reusableDate.setTime(modified)` → `timeFormat.format()` 渲染至 `holder.time`，同时 `monthFormat.format()` 驱动 `holder.monthHeader` 分组显隐。

#### 最终界面效果
- **加了什么**：每条笔记卡片左下角清晰展示格式化后的最后修改时间（如 `2026.11.27 14:20`）；按修改时间排序时，列表自动按月份（如 `十一月 2026`）插入分组标题头；进入编辑页顶部元信息行同步展示时间与实时字数。
- **删了什么**：移除了原版极其简陋的单行纯标题 `TextView` 样式。

#### 推荐核心代码块（15~30 行）
- **推荐块 A（格式化器与 `NoteViewHolder` 绑定时间戳）**：
  - `NotesList.java:453-460`（`SimpleDateFormat` 与复用 `Date` 初始化，8 行）+ `NotesList.java:499-504, 637-641`（读取 `COLUMN_INDEX_MODIFICATION_DATE` 并格式化显示，11 行）。
- **推荐块 B（按月动态分组头判断逻辑）**：
  - `NotesList.java:514-539`（26 行：通过 `moveToPrevious()` 比较相邻笔记年月并利用 `try/finally` 安全恢复游标位置，控制月份分组头显隐）。

---

### 2.2 笔记标题/内容搜索功能

#### 涉及文件
- **Java**：
  - `app/src/main/java/com/example/android/notepad/NotesList.java`（防抖搜索调度 `L2194-2220`、`onCreateOptionsMenu` 绑定 `SearchView` `L2223-2264`、浅色搜索框着色 `L2272-2313`、多条件组合 SQL 查询 `performQuery` `L1564-1657`、空状态提示 `updateEmptyState` `L1675-1699`、列表项标题/摘要高亮 `L617-635`）
  - `app/src/main/java/com/example/android/notepad/util/SearchHighlightHelper.java`（`L53-88` 大小写不敏感关键词高亮）
- **XML**：
  - `app/src/main/res/menu/list_options_menu.xml`（`L4-8` 声明 `menu_search` 与 `android:actionViewClass="android.widget.SearchView"`）
  - `app/src/main/res/layout/notes_list.xml`（`L214-251` 搜索无结果时自动复用的 `@android:id/empty` 空状态视图）
  - `app/src/main/res/values/strings.xml`（`search_hint` `L36`、`empty_search_title/subtitle` `L56-57`）

#### 修改逻辑（大白话：原来怎样 → 怎么改的 → 数据与交互流转）
1. **原来怎样**：原版 `NotesList` 没有任何搜索入口和过滤条件，只能在全量笔记里手动上下翻找。
2. **怎么改的**：
   - **菜单入口**：在 `list_options_menu.xml` 中配置 `menu_search`，绑定原生 `android.widget.SearchView` 并设置 `showAsAction="ifRoom|collapseActionView"`，成为顶栏唯一常驻操作图标（同时在 `tintSearchViewHierarchy()` 中为浅色顶栏统一深墨色文字/图标和圆角 `#ECEEF2` 输入底板）。
   - **实时过滤 + 200ms 防抖 + 提交即时响应**：
     - 输入变化触发 `onQueryTextChange` → 调 `scheduleDebouncedQuery()`：若输入清空则立刻取消延时并执行 `performQuery(newText)` 还原列表；若非空则通过 `Handler.postDelayed(..., 200L)` 防抖执行，避免逐字查库导致卡顿。
     - 点击软键盘搜索提交触发 `onQueryTextSubmit` → 取消待执行防抖任务并立即 `performQuery(query)`。
     - 关闭搜索框触发 `onClose` → 取消防抖并执行 `performQuery(null)` 还原全量列表。
   - **SQL 多维组合查询**：在 `performQuery()` 中使用参数化占位符 `?` 防止 SQL 注入，将搜索条件 `(title LIKE ? OR note LIKE ? OR tags LIKE ?)`（匹配标题、正文及结构化标签）与当前工作区状态、分类筛选、标签筛选、热力图日期筛选通过 `AND` 动态拼接，调用 `getContentResolver().query()` 并将新 `Cursor` 交给 `mAdapter.changeCursor(cursor)` 刷新列表。
   - **命中高亮与空状态**：`bindView()` 中调用 `SearchHighlightHelper.highlight(text, mCurrentFilter)`，通过 `String.regionMatches(true, ...)` 对标题和 2 行正文摘要执行大小写不敏感匹配，命中片段施加纸墨暖黄背景（`#FFF4D9`）+ 粗体深墨字（`#1A1A1A`）；若无结果，`updateEmptyState()` 将空态文案切换为「未找到匹配的笔记 / 请尝试其他搜索词或切换笔记本分类」。

#### 最终界面效果
- **加了什么**：顶栏可展开/折叠的纸墨风原生 `SearchView`；支持实时（200ms 防抖）与提交双触发搜索；同时检索**标题、正文和标签**；命中关键词在列表卡片中暖黄加粗高亮；无结果时展示专属空态提示；清空或关闭搜索框一键无损恢复原列表。
- **删了什么**：未新增冗余的独立搜索 Activity，减少页面跳转割裂感（把原本占用顶栏位置的「新建」按钮下移至右下角 FAB，让顶栏聚焦搜索）。

#### 推荐核心代码块（15~30 行）
- **推荐块 A（`SearchView` 监听与防抖控制）**：
  - `NotesList.java:2206-2220`（15 行 `scheduleDebouncedQuery`）或 `NotesList.java:2227-2256`（30 行 `SearchView` 监听器绑定：提交、实时变化、关闭还原）。
- **推荐块 B（标题/正文/标签参数化 SQL 检索）**：
  - `NotesList.java:1596-1636`（可截取 `1596-1605` 与 `1624-1647` 共 ~28 行：安全参数化 `LIKE ?` 组装与 `changeCursor` 刷新）。
- **推荐块 C（大小写不敏感关键词高亮）**：
  - `SearchHighlightHelper.java:61-88`（28 行：懒分配 `SpannableString` + `regionMatches` 暖黄加粗高亮）。

---

## 三、扩展模块（严格核对实际代码，拒绝脑补）

### 3.1 UI 美化与现代屏幕适配

#### 严格核实：实际做了什么 vs 明确没做什么
- **✅ 实际做了什么**：
  1. **OPPO（ColorOS）极简纸墨视觉体系**：全面替换原版 Holo 黑底/高饱和蓝风格，采用 `@android:style/Theme.Material.Light` 基座，统一 `#F7F7F8` 柔和纸面底色、`#FFFFFF` 纯白卡片、`#ECEEF2` 1dp 细描边、`#1A1A1A` 深墨主字、`#666B75` 次级灰字与 `#FFF4D9` 暖黄选中态（`colors.xml`、`colors_cards.xml`、`colors_editor.xml`、`styles.xml`）。
  2. **6 套纸感卡片主题与左侧强调色条**：在 `CardColorHelper.java` 中内置 6 套配色（纯净白、暖阳黄、护眼绿、极客蓝、珊瑚粉、雾霭紫），每套配套 6 个协调色值（底色、1dp 边框、左侧 4dp 强调色条、徽章底/边/字色），结合 `RippleDrawable` 按压水波纹与 `ViewOutlineProvider` 12dp 圆角裁剪，并通过 `View.setTag()` 缓存状态实现滚动原地复用（零重复创建 Drawable）。
  3. **自定义 Vector Drawable 图标库与自适应桌面图标**：新增 70+ 个矢量 XML 图标/背景（取代原版模糊位图），新增 `mipmap-anydpi-v26/ic_launcher.xml` 及单色主题图标 `drawable-v26/ic_launcher_monochrome.xml`。
  4. **编辑页沉浸式去 ActionBar 重构**：`NoteEditor` 启用 `AppTheme.EditorNoActionBar`，自定义顶栏（返回、居中撤销/重做、分享/完成、更多）与底部三态互斥交互区（态 1 空闲 24dp 悬浮圆角胶囊 Dock → 态 2 贴键盘 48dp 一级快捷条 → 态 3 独占式 18dp 顶圆角二级面板）。
  5. **全局弹窗视觉统一**：新增 `PaperDialogHelper.java`，将全部系统 `AlertDialog` 统一为 12dp 纯白圆角卡片 + 响应式宽度 + 语义化按钮配色（主操作深墨 `#1F1F23`、危险操作警示红 `#DC2626`、取消灰 `#666B75`）。
  6. **空状态插画与上下文提示**：`notes_list.xml` 内置 `@android:id/empty` 矢量图标+动态文案，针对空白库、搜索无结果、标签筛选、日期筛选、归档库、回收站分别展示 6 组精准空态文案。
  7. **现代全面屏 / 挖孔屏 / 手势条 / 平板响应式适配**：`UiInsetsHelper.java` + `values-v28/styles.xml` (`shortEdges`) + `values-sw600dp/dimens.xml`，适配 Android 15/16（targetSdk 36）强制 Edge-to-Edge、状态栏浅色深字、底部手势条安全区、软键盘高度监听与平板大屏弹窗宽度上限。
  8. **彻底清理装饰性 Emoji 视觉噪点**（当前工作区改动）：替换 `strings.xml`、`CategoryPickerDialog`、`NoteCardRenderer` 中全部 27 处装饰性 Emoji 为单色矢量图标与克制纸墨文本。
- **❌ 明确没做什么（写 README 时严禁虚构）**：
  - **没有深色模式（Dark Mode）**：无 `res/values-night/` 目录，未启用 `DayNight` 主题，全部页面均为浅色纸墨主题。
  - **没有引入 Material 3 / Material Components / AndroidX / Jetpack / 第三方 UI 库**：未用 `RecyclerView`、`ConstraintLayout`、`CardView`、`DrawerLayout`、`FloatingActionButton`（Material 组件），所有卡片、侧滑抽屉、悬浮按钮、底部弹窗均基于**纯原生 Android Platform SDK**（`ListView`、`LinearLayout`/`FrameLayout`、`ImageButton`、`Dialog`、`Canvas`、`GradientDrawable`/`RippleDrawable`）手工构建。
  - **没有自定义外部字体文件（`.ttf`/`.otf`）**：全部使用系统默认字体与字重/字号层级（仅在 `note_meta` 使用了 `android:fontFeatureSettings="tnum"` 等宽数字防抖动）。

#### 涉及核心文件
- `app/src/main/res/values/styles.xml`、`values-v28/styles.xml`、`colors.xml`、`colors_cards.xml`、`colors_editor.xml`、`dimens.xml`、`values-sw600dp/dimens.xml`
- `app/src/main/res/layout/notes_list.xml`、`noteslist_item.xml`、`note_editor.xml`
- `app/src/main/java/com/example/android/notepad/util/CardColorHelper.java`、`PaperDialogHelper.java`、`UiInsetsHelper.java`

#### 推荐核心代码块（15~30 行）
- **推荐块 A（6 色纸感卡片 + 涟漪状态原地复用）**：`CardColorHelper.java:301-335`（或截取 `301-329`，29 行：通过 `stateToken` 缓存配色与选中态，动态渲染 12dp 圆角、1dp/2dp 描边与 `RippleDrawable`）。
- **推荐块 B（纸墨主题配置）**：`app/src/main/res/values/styles.xml:15-31`（17 行：`Theme.Material.Light` 浅色状态栏深色图标与无阴影纸墨顶栏配置）。
- **推荐块 C（统一纸墨圆角弹窗）**：`PaperDialogHelper.java:68-98`（31 行：统一圆角白底、响应式窗口和危险/主操作语义化配色）。

---

### 3.2+ 功能优化与扩展（穷举仓库中全部真实已实现的功能）

以下穷举本仓库中**全部真实存在且可用**的扩展功能（共 9 项），每项均附具体文件、修改逻辑、实现效果、核心代码块位置、建议截图与 README 推荐度评估：

---

#### 扩展功能 1：笔记本分类管理 + 侧边滑出抽屉 + 结构化多标签筛选
- **涉及文件**：
  - Java：`widget/NotebookHubDialog.java`、`widget/CategoryPickerDialog.java`、`util/TagHelper.java`、`NotesList.java`（`L1106-1557`、`L1607-1622`）、`NoteEditor.java`（`L2874-2944+`）
  - XML：`res/layout/notes_list.xml`（`L15-105`）、`res/layout/noteslist_item.xml`（`L122-135, L169-185`）、`res/layout/note_editor.xml`（`L196-255`）、`res/values/strings_tags_list.xml`、`res/values/strings_cards_sidebar.xml`
- **修改逻辑**：
  - **原来怎样**：所有笔记平铺在一个列表中，无法按主题分类，也没有标签维度。
  - **怎么改的**：
    1. 数据库新增 `category`（v3，单归属笔记本）与 `tags`（v6，英文逗号分隔多标签 CSV）两列；
    2. **左侧滑出抽屉（`NotebookHubDialog`）**：用纯原生全屏透明 `Dialog` + `ValueAnimator` + `VelocityTracker` 实现跟手左滑收起与预测性返回（API 33+）的侧边栏，展示「全部笔记」、内置/自定义笔记本（支持新建、长按删除且隐藏预设防复活，并在 `SharedPreferences` 中持久化空笔记本）以及「未分类 / 已归档 / 最近删除」及各自实时篇数；
    3. **顶部导航栏（方案 A1 解耦）**：左侧固定抽屉按钮 + 中间横向滚动笔记本分类胶囊 + 右侧固定 `#` 标签筛选按钮（点击弹出纸墨 `PopupWindow`，仅展示当前分类下实际存在的标签，选中后变为 `#标签 ×` 胶囊）；
    4. **SQL 精确边界防误命中**：`TagHelper.buildExactTagSelection()` 构造 `((',' || tags || ',') LIKE ? ESCAPE '\')` 并转义 `%`/`_`/`\`，杜绝筛选 `work` 误命中 `workspace`；
    5. **编辑页归类与加标签**：编辑页元信息栏点击笔记本文字弹出 `CategoryPickerDialog`（未分类 + 5 个预设分类「工作/生活/学习/灵感/待办」+ 自定义分类 + `+ 添加分类`），点击 `+ 添加标签` 弹出纸墨标签管理弹窗。
- **实现效果**：支持「笔记本（互斥文件夹）+ 多标签（横向跨分类）」二维知识组织；在某笔记本下点 `+` 新建笔记自动继承该分类；列表卡片底部直观显示分类徽章和 `#标签` 徽章（点击卡片标签可直接触发筛选）。
- **推荐核心代码块**：
  - `TagHelper.java:143-174`（精确逗号边界 SQL 构造与通配符转义，~25 行）
  - `NotesList.java:1607-1622`（分类筛选与精确标签筛选 SQL 拼接，16 行）
- **建议截图**：① 左侧滑出「笔记本」侧边抽屉展开态；② 顶部选中某分类并展开右侧 `#` 标签筛选浮层；③ 编辑页 `CategoryPickerDialog` 分类选择弹窗。
- **README 推荐度**：★★★★★（**最强烈推荐作为 3.2 重点写透**——贴合课程经典加分项，同时具备「手写原生侧滑抽屉 + 精确边界标签 SQL」双工程亮点，极易讲清）。

---

#### 扩展功能 2：所见即所得（WYSIWYG）富文本排版引擎 + 撤销/重做
- **涉及文件**：
  - Java：`util/RichTextSpanHelper.java`（1598 行）、`util/EditorUndoManager.java`（427 行）、`NoteEditor.java`（格式面板、段落浮层、光标同步、撤销重做）
  - XML：`res/layout/note_editor.xml`（`L54-87` 撤销/重做按钮、`L321-700` 一级快捷条与格式二级面板）、`res/values/strings_editor_format.xml`
- **修改逻辑**：
  - **原来怎样**：原版 `NoteEditor` 只能输入纯文本，无格式排版，且仅有「放弃全部修改（Revert）」而无分步撤销/重做。
  - **怎么改的**：
    1. **11 种专属标记 Span 隔离**：`RichTextSpanHelper` 封装 11 个自定义 Span 子类（5 种行内：`B` 粗体、`I` 斜体、`U` 下划线、`S` 删除线、`HL` 暖黄高亮；6 种块级：`H1` 标题、`H2` 副标题、`H3` 小标题、`QT` 引用块左竖条、`AC` 居中、`AR` 右对齐），读写时严禁触碰输入法组合态 `SPAN_COMPOSING` 与待办 Span；
    2. **无符号 JSON 持久化**：正文存纯文本（干净无 Markdown 符号污染搜索与字数统计），样式区间通过 `serializeSpans()` 合并重叠区间后以 `[{"s":0,"e":5,"t":"B"}]` 存入 Schema v6 `style_spans` 列，重新打开时 `applySpans()` 安全钳位还原；
    3. **光标跟随同步**：`LinedEditText.onSelectionChanged()` 实时驱动格式面板按钮选中态；格式面板展开时临时 `setShowSoftInputOnFocus(false)` 让用户可自由点选正文移动光标而不弹键盘，关闭面板全路径恢复；
    4. **50 步防抖撤销/重做**：`EditorUndoManager` 维护双栈（上限 50 步），连续打字通过 600ms 防抖合并并**懒捕获**快照（仅到期时序列化 Span），格式/列表操作则 `commitImmediate()` 立即入栈。
- **实现效果**：编辑器像 OPPO/Notion 一样所见即所得排版，顶部居中提供实时置灰/高亮的撤销与重做按钮，退出重进样式完全无损保留。
- **推荐核心代码块**：
  - `RichTextSpanHelper.java:405-448`（过滤 `SPAN_COMPOSING` + 合并区间 + JSON 序列化，可精简至 ~28 行）或 `RichTextSpanHelper.java:471-499`（反序列化与边界安全钳位，29 行）
  - `EditorUndoManager.java:218-234`（懒捕获防抖提交，17 行）
- **建议截图**：① 编辑页展示多级标题/加粗/高亮/引用/居中排版 + 底部展开「格式」二级面板（选中态随光标亮暖黄）；② 顶栏撤销/重做激活状态。
- **README 推荐度**：★★★★★（**强烈推荐作为 3.3 重点写透**——技术含金量极高，展示「正文与样式解耦存 JSON + 隔离输入法 Span + 懒捕获防抖撤销栈」非常出彩）。

---

#### 扩展功能 3：图文混排待办清单（Todo Checklist）与列表自动续行引擎
- **涉及文件**：
  - Java：`util/TodoHelper.java`（641 行）、`NoteEditor.java`（快捷栏待办按钮、正文点击与回车监听）、`NotesList.java`（`L243-245`、`L671-685` 列表卡片待办进度徽章）
  - XML：`res/layout/noteslist_item.xml`（`L152-164` `text_todo_badge`）、`res/layout/note_editor.xml`（`L344-351, L901-907` 待办入口）
- **修改逻辑**：
  - **原来怎样**：无法管理待办任务，也没有无序/有序列表辅助输入。
  - **怎么改的**：
    1. 以 Unicode 字符 `☐ ` (`\u2610 `) / `☑ ` (`\u2611 `) 表示未完成/已完成待办，同时支持 `• ` 无序列表与 `1. ` 有序列表；
    2. **点击即划掉**：`handleEditorBodyTapForTodo()` 监听正文点按，光标落于行首复选框附近即在 `☐`/`☑` 间切换，并由 `applyTodoCompletedSpans()` 仅对受影响行局部施加专属 `TodoStrikethroughSpan` 删除线与浅灰文字色；
    3. **智能回车续行与退出**：`handleTodoAutoContinuationOnNewline()` 在非空待办/列表行回车时自动插入 `☐ ` / `• ` / 递增序号 `N+1. `；在空前缀行再次回车时自动清除前缀退出列表模式；
    4. **列表进度可视化**：`NotesList` 绑定卡片时调用 `TodoHelper.countTodos()`，当存在待办时自动显示进度徽章（如 `2/5`，全部完成时切换为完成态绿底样式）。
- **实现效果**：同一篇笔记可自由混排普通文字与待办清单，点选复选框即时划掉并统计进度，列表页一眼看到每篇笔记的待办完成比。
- **推荐核心代码块**：
  - `TodoHelper.java:443-465`（点按行首切换复选框，23 行）
  - `TodoHelper.java:489-517`（待办/无序列表回车自动续接与空行退出，29 行）
- **建议截图**：① 编辑页中含已勾选（带灰色删除线）与未勾选待办事项；② 列表卡片中带有待办进度徽章（如 `2/4` 或 `3/3`）。
- **README 推荐度**：★★★★☆（**推荐作为重点模块或与编辑体验合并写透**——直观实用、代码短小精悍、截图效果一眼明了）。

---

#### 扩展功能 4：三态生命周期空间（活跃/归档/回收站）+ 置顶分组 + 底部悬浮批量操作坞
- **涉及文件**：
  - Java：`NotesList.java`（工作区切换 `L961-995`、置顶开关 `L719-734`、批量多选与操作 `L1737-2020`）、`widget/BatchActionBarView.java`（262 行）、`NoteEditor.java`（回收站只读态 `btn_editor_restore` / `btn_editor_delete_permanent`）
  - XML：`res/layout/notes_list.xml`（`L108-149` 工作区提示条、`L271-280` 底部批量胶囊栏）、`res/layout/noteslist_item.xml`（`L60-71` 勾选框、`L190-203` 置顶图钉）
- **修改逻辑**：
  - **原来怎样**：原版删除直接物理 `DELETE` 无法找回；无归档沉淀区；无置顶；只能逐条长按操作。
  - **怎么改的**：
    1. 数据库新增 `status`（`0` 活跃 / `1` 归档 / `2` 回收站）和 `is_pinned`（`0`/`1`）；
    2. **防误删软删除**：常规删除先将 `status` 置为 `2` 移入「最近删除」，支持单条恢复、彻底删除与一键清空；在回收站打开笔记进入**只读视图**（顶栏仅提供「恢复 / 彻底删除」）；归档与回收站自动隐藏不合逻辑的菜单项（如新建 FAB、备份、随机漫步）；
    3. **一键置顶独立分组**：卡片右侧提供 48dp 非聚焦（`focusable=false`）图钉按钮，置顶后按 `is_pinned DESC, modified DESC` 自动聚合在顶部「置顶笔记」分组头下；
    4. **底部胶囊批量操作坞**：长按任意卡片（或菜单点击「批量管理」）在列表底部弹出 `BatchActionBarView`，实时显示「已选 N 项」，支持**全选/反选、批量归档（或恢复）、批量改配色（调用 3×2 色卡选择器）、批量删除/彻底删除、退出多选**；同步适配 API 33+ 预测性返回键自动退出多选。
- **实现效果**：笔记拥有完整生命周期保护与单手拇指热区批量管理能力，误删可恢复，高频笔记可置顶常驻顶部。
- **推荐核心代码块**：
  - `NotesList.java:1575-1585` + `NotesList.java:1664-1670`（工作区 SQL 隔离与置顶优先排序，18 行）
  - `NotesList.java:1848-1884`（批量归档/恢复事务化更新，可节选 ~25 行）
- **建议截图**：① 置顶笔记独立分组展示；② 底部悬浮批量多选胶囊栏激活态（多张卡片带深墨选中框）；③ 「最近删除」工作区横幅与只读恢复顶栏。
- **README 推荐度**：★★★★★（**强烈推荐作为 3.4 重点写透**——体系感极强，覆盖置顶、归档、回收站、批量管理四大高频刚需）。

---

#### 扩展功能 5：6 套纸感信纸背景色 + 3 种书写底纹（纯白/横线/点阵）+ 多维排序
- **涉及文件**：
  - Java：`util/CardColorHelper.java`（6 套色板与 3×2 可视化色卡选择器）、`util/PaperPatternHelper.java`（119 行，`SharedPreferences` 持久化）、`NoteEditor.java`（`L407-553` `LinedEditText` 横线与 `BitmapShader` 点阵绘制、`L1373-1530` 外观面板）、`NotesList.java`（`L2391-2443` 4 维排序菜单、`L540-578` 按卡片配色分组头）
  - XML：`res/layout/note_editor.xml`（`L700-797` 外观面板）、`res/menu/list_options_menu.xml`（`L25-42` 排序子菜单）
- **修改逻辑**：
  - **原来怎样**：原版编辑器仅有一种固定黄线样式且无换色，列表仅支持按修改时间倒序。
  - **怎么改的**：
    1. 编辑页点击底栏调色板图标展开「外观」面板，上方为 6 种纸感色卡（纯净白/暖阳黄/护眼绿/极客蓝/珊瑚粉/雾霭紫，存入 `color` 列并实时联动编辑器背景与列表卡片），下方为 3 种底纹切换（纯净无纹/极细横线/柔和点阵，横线按可视区域补绘空白行，点阵采用单格 `BitmapShader` 平铺缓存消除每帧数百次 `drawCircle` 卡顿）；
    2. 列表页「排序」子菜单支持 **按修改时间 / 按创建时间 / 按标题（本地化排序） / 按卡片配色分组** 4 种规则，选中配色排序时列表自动生成带彩色圆点的配色分组头（如 `● 暖阳黄`）。
- **实现效果**：视觉个性化与护眼书写兼顾，按色卡分类整理笔记一目了然。
- **推荐核心代码块**：
  - `NoteEditor.java:465-483` + `537-552`（点阵 `BitmapShader` 缓存平铺绘制，~30 行）
  - `NotesList.java:2391-2416`（4 维排序子菜单切换，26 行）
- **建议截图**：① 编辑页展开「外观」面板（6 色卡 + 3 底纹）搭配护眼绿点阵或暖黄横线；② 主列表按卡片配色排序呈现彩色分组头。
- **README 推荐度**：★★★★☆（非常适合与「3.1 UI 美化」结合呈现，或单独做轻量亮点节）。

---

#### 扩展功能 6：记录热力图与数据洞察看板（纯 Canvas 16×7 矩阵 + 点击日期反筛）
- **涉及文件**：
  - Java：`data/NoteStatsHelper.java`（311 行）、`widget/HeatmapView.java`（419 行）、`widget/InsightsHeatmapDialog.java`（366 行）、`NotesList.java`（`L897-925, L1587-1594`）
  - XML：`res/layout/notes_list.xml`（`L154-192` 热力图单日筛选提示条 `filter_date_banner`）、`res/menu/list_options_menu.xml`（`L11-13` `menu_insights`）
- **修改逻辑**：
  - **原来怎样**：无任何写作统计与时间维度可视化能力。
  - **怎么改的**：
    1. `NoteStatsHelper.computeStats()` 扫描全部有效笔记（排除回收站），计算 **4 维指标**（累计笔记数、累计字符数、当前/最长连续记录天数 Streak、待办完成率），并按最近 **112 天（16 周 × 7 天）** 日历网格分桶映射 0–4 五级活跃热力；
    2. `HeatmapView` 继承原生 `View`，预分配所有 `Paint`/`RectF` 实现 `onDraw()` **零内存分配**，绘制翡翠绿 5 阶矩阵与图例，重写 `onTouchEvent` 实现坐标反算点击选中日期格；
    3. `InsightsHeatmapDialog` 将指标卡与热力图收纳在菜单入口中，点按任意日期格后可一键「筛选当天笔记」，通过 SQL `((created BETWEEN ? AND ?) OR (modified BETWEEN ? AND ?))` 联动主列表并显示可一键清除的暖黄日期筛选横幅。
- **实现效果**：零图表库依赖实现类 GitHub / flomo 风格 112 天写作热力图与一键按日溯源。
- **推荐核心代码块**：
  - `HeatmapView.java:289-312`（预分配 `RectF`/`Paint` 零 GC 绘制 112 天热力矩阵与选中框，24 行）
- **建议截图**：① 打开「数据统计与热力图」弹窗并点击某个绿色日期格；② 点击「筛选当天笔记」后主列表顶部显示日期筛选横幅。
- **README 推荐度**：★★★★☆（**极佳的视觉与自定义 View 亮点**，非常能拉开与普通课程作业的差距）。

---

#### 扩展功能 7：杂志级长图渲染与多渠道分享（零 `FileProvider` 依赖 `openFile` 流）
- **涉及文件**：
  - Java：`util/NoteCardRenderer.java`（385 行）、`util/NoteShareHelper.java`（172 行）、`NotePadProvider.java`（`L677-698` `openFile`）、`NotePad.java`（`L68, L89-90`）、`NoteEditor.java`（顶栏分享按钮 + 插入面板「导出长图」）
- **修改逻辑**：
  - **原来怎样**：无分享功能，无法将笔记以美观卡片形式发给他人。
  - **怎么改的**：
    1. `NoteShareHelper.showShareDialog()` 提供三种方式：**分享长图 / 分享纯文本 / 复制到剪贴板**；
    2. `NoteCardRenderer.renderCard()` 基于原生 `Bitmap + Canvas + StaticLayout` 离屏绘制 **720px 宽** 纸感信纸长图（含左侧强调色条、标题、分类与 `#标签`、完整保留富文本 Span 与待办删除线的正文、底部时间与字数印章）；内置 `MAX_HEIGHT = 8000px` 截断保护与 OOM 自动降级 `RGB_565`（仍失败则回退纯文本分享）；
    3. 缓存为 `shared_note_<id>.png` 后通过 `NotePadProvider.openFile()` 以只读 `ParcelFileDescriptor` 响应 `content://com.google.provider.NotePad/share_image/<id>`，配合 `FLAG_GRANT_READ_URI_PERMISSION` 调起系统分享，无需引入 AndroidX `FileProvider`。
- **实现效果**：一键导出高颜值信纸长图分享到微信/QQ/系统相册，或以纯文本/剪贴板导出。
- **推荐核心代码块**：
  - `NotePadProvider.java:677-698`（只读 `openFile` + `Long.parseLong` 防目录穿越，22 行）
  - `NoteCardRenderer.java:164-191`（标题与带富文本/待办删除线正文的 `StaticLayout` 离屏测量，28 行）
- **建议截图**：① 分享方式选择弹窗；② 导出的 720px 高清长图样张。
- **README 推荐度**：★★★★☆（工程巧思非常强——零依赖 `openFile` 替代 `FileProvider` + OOM 降级防护，适合做亮点加分项）。

---

#### 扩展功能 8：随机漫步历史回顾抽卡（Random Walk）
- **涉及文件**：
  - Java：`widget/RandomWalkDialog.java`（312 行）、`NotesList.java`（`L2378-2380`）
  - XML：`res/menu/list_options_menu.xml`（`L16-18`）
- **修改逻辑**：
  - 从活跃与归档库（排除回收站，且尽量避开上一篇 `excludeId`）随机抽取一条历史笔记，按其原纸感色卡、分类、`#标签` 与完整富文本 Span 渲染为回顾卡片，展示「N 天前」相对时间，支持「换一篇」继续漫步或「立即编辑」直达 `NoteEditor`。
- **实现效果**：激活沉睡笔记，形成记录后的轻量回顾闭环。
- **推荐核心代码块**：`RandomWalkDialog.java:89-115`（排除回收站与上一篇的随机抽卡查询，~27 行）。
- **建议截图**：弹出「随机漫步」带色卡信纸的历史笔记回顾弹窗。
- **README 推荐度**：★★★☆☆（体量轻、产品味足，适合放入「知识回顾与备份扩展」汇总节）。

---

#### 扩展功能 9：本地 JSON 全量备份与幂等合并恢复（Schema v6）
- **涉及文件**：
  - Java：`data/BackupRestoreHelper.java`（272 行）、`NotesList.java`（`L2416-2418`、`showBackupRestoreDialog`）
  - XML：`res/menu/list_options_menu.xml`（`L45-47`）
- **修改逻辑**：
  - 利用原生 `org.json` 将全库 11 列导出为带缩进的 Schema v6 JSON 文件（`notepad_backup.json` 存应用私有目录）；恢复时向后兼容缺失新字段的 v4/v5 备份，按 **`created + title`** 联合键查询既有记录，命中则覆盖更新、未命中则插入，实现**不清空现有笔记的无损幂等合并恢复**。
- **实现效果**：支持本地一键全量备份与安全合并恢复，保护数据不丢失。
- **推荐核心代码块**：`BackupRestoreHelper.java:205-232`（按创建时间+标题幂等合并恢复核心逻辑，28 行）。
- **建议截图**：备份/恢复弹窗及备份成功 Toast 提示。
- **README 推荐度**：★★★☆☆（逻辑清晰可靠，适合作为扩展功能汇总项或数据可靠性亮点）。

---

### 3.3 README 扩展章节编排建议（推荐度汇总）

为避免 README 变成流水账、同时最大化体现课程评分点的深度与诚实度，建议采用 **「3.1 美化 + 3 个深度精讲核心扩展 + 1 个高价值扩展矩阵」** 的结构：

| 建议章节 | 主题 | 推荐原因 |
| :--- | :--- | :--- |
| **3.1** | UI 美化与纯原生现代屏幕适配 | 必写项；重点突出「零第三方库实现 OPPO 纸墨风 + 6 色纸感卡片 + 3 种底纹 + Edge-to-Edge 适配」，并如实说明未做深色模式/未引 Material3 |
| **3.2** | 笔记本分类抽屉 + 结构化多标签筛选 | 课程高频加分项；手写全屏跟手侧滑抽屉 + 顶栏方案 A1 解耦 + SQL 逗号边界防误命中，最容易讲透 |
| **3.3** | WYSIWYG 富文本排版 + 待办清单 + 撤销重做 | 技术深度天花板；正文与样式解耦存 JSON、输入法 Span 隔离、待办点击划掉与回车续行、50 步懒捕获防抖撤销栈 |
| **3.4** | 三态生命周期（归档/回收站）+ 置顶 + 批量操作坞 + 多维排序 | 产品完整度最高；软删除防误删、只读回收站、底部悬浮胶囊批量改色/归档/删除、4 维排序含配色分组 |
| **3.5** | 进阶知识闭环特性一览（热力图看板 / 离屏长图分享 / 随机漫步 / JSON 备份） | 精炼呈现 4 项差异化亮点（重点点出 `HeatmapView` 零 GC 绘制与 `NotePadProvider.openFile` 零依赖跨进程长图分享） |

---

## Files Found Table

| Path | Role |
| :--- | :--- |
| `README.md` | 现有项目说明文档（停留在 Schema v5 / API 11-23，已过时，待重写） |
| `docs/需求分析与系统架构设计书.md` | 历史系统架构设计文档（停留在 Schema v5） |
| `docs/期中实验_NotePad记事本应用.pdf` | 课程实验指导书（未跟踪文件） |
| `build.gradle` / `app/build.gradle` | AGP 8.13.2、compileSdk 37 / minSdk 23 / targetSdk 36、零外部依赖构建配置 |
| `app/src/main/AndroidManifest.xml` | 组件导出声明、自定义主题、RTL 与多窗口配置 |
| `app/src/main/java/com/example/android/notepad/NotePad.java` | Schema v6 数据契约、状态常量、6 色板与分享 URI |
| `app/src/main/java/com/example/android/notepad/NotePadProvider.java` | SQLite v6 无损迁移、`openFile()` 只读长图流 |
| `app/src/main/java/com/example/android/notepad/NotesList.java` | 主列表 Activity（时间戳、月份/配色分组、防抖搜索、分类/标签/日期筛选、三态工作区、置顶、排序、批量多选） |
| `app/src/main/java/com/example/android/notepad/NoteEditor.java` | 编辑器 Activity（内联标题正文、自定义顶栏、底部三态面板、富文本、待办、底纹、撤销重做、回收站只读态） |
| `app/src/main/java/com/example/android/notepad/TitleEditor.java` / `NotesLiveFolder.java` | 兼容保留并维护的原始组件 |
| `app/src/main/java/com/example/android/notepad/data/BackupRestoreHelper.java` | Schema v6 本地 JSON 备份与幂等合并恢复 |
| `app/src/main/java/com/example/android/notepad/data/NoteStatsHelper.java` | 112 天热力图分桶与 4 维写作统计 |
| `app/src/main/java/com/example/android/notepad/util/CardColorHelper.java` | 6 套纸感卡片主题、强调色条、涟漪复用与 3×2 色卡选择器 |
| `app/src/main/java/com/example/android/notepad/util/EditorUndoManager.java` | 50 步双栈撤销/重做与 600ms 懒捕获防抖 |
| `app/src/main/java/com/example/android/notepad/util/NoteCardRenderer.java` | 720px 离屏 `StaticLayout` 长图渲染器（8000px 截断 + OOM 降级） |
| `app/src/main/java/com/example/android/notepad/util/NoteShareHelper.java` | 长图/纯文本/剪贴板多渠道分享 |
| `app/src/main/java/com/example/android/notepad/util/PaperDialogHelper.java` | 纸墨圆角 `AlertDialog` 与输入框统一样式工具（当前工作区新增） |
| `app/src/main/java/com/example/android/notepad/util/PaperPatternHelper.java` | 3 种书写底纹偏好管理 |
| `app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java` | 11 种 WYSIWYG 富文本 Span 引擎与 JSON 序列化 |
| `app/src/main/java/com/example/android/notepad/util/SearchHighlightHelper.java` | 大小写不敏感纸墨暖黄搜索词高亮 |
| `app/src/main/java/com/example/android/notepad/util/TagHelper.java` | 结构化多标签解析与 SQL 精确逗号边界筛选 |
| `app/src/main/java/com/example/android/notepad/util/TodoHelper.java` | 待办/无序/有序列表自动续行、点按划掉与局部 Span 刷新 |
| `app/src/main/java/com/example/android/notepad/util/UiInsetsHelper.java` | Edge-to-Edge、刘海屏、IME 避让与响应式弹窗适配 |
| `app/src/main/java/com/example/android/notepad/widget/BatchActionBarView.java` | 底部悬浮多选批量操作胶囊栏 |
| `app/src/main/java/com/example/android/notepad/widget/CategoryPickerDialog.java` | 编辑页纸墨风分类选择器（未分类 + 5 预设 + 自定义） |
| `app/src/main/java/com/example/android/notepad/widget/HeatmapView.java` | 纯原生 Canvas 16×7 零 GC 热力图视图 |
| `app/src/main/java/com/example/android/notepad/widget/InsightsHeatmapDialog.java` | 4 维统计指标与热力图联动筛选弹窗 |
| `app/src/main/java/com/example/android/notepad/widget/NotebookHubDialog.java` | 纯原生左侧跟手滑出式笔记本抽屉 |
| `app/src/main/java/com/example/android/notepad/widget/RandomWalkDialog.java` | 历史笔记随机漫步抽卡回顾弹窗 |
| `app/src/main/res/layout/notes_list.xml` / `noteslist_item.xml` / `note_editor.xml` / `title_editor.xml` | 4 个界面布局文件 |
| `app/src/main/res/menu/list_options_menu.xml` / `list_context_menu.xml` / `editor_options_menu.xml` | 3 个菜单定义文件 |
| `app/src/main/res/values/styles.xml` / `values-v28/styles.xml` / `colors*.xml` / `dimens*.xml` / `strings*.xml` | 主题、色板、响应式尺寸与文案资源 |

---

## Relevant `.trellis/spec/` Files (Candidate List)

- `.trellis/spec/backend/index.md`（技术栈基线：Gradle 8.13 / AGP 8.13.2 / compileSdk 37 / minSdk 23 / targetSdk 36 / 纯原生 SDK 纪律与构建测试命令）
- `.trellis/spec/backend/directory-structure.md`（包分层与文件职责约定）
- `.trellis/spec/backend/database-guidelines.md`（Schema v6 契约、无损迁移、`openFile` 契约）
- `.trellis/spec/backend/quality-guidelines.md`（质量门禁与仪器测试规范；注意工作区中该文件有未提交更新）
- `.trellis/spec/guides/index.md`（跨层与复用思考指南）

---

## Caveats / Open Questions

1. **未提交的 `11-26-ui-ux-perf-audit` 改动处于工作区中**：当前盘点均基于**工作区最新实际代码**（包含未提交的方案 A1 标签筛选、纸墨统一、Emoji 清理、C1–C5 性能优化与 `PaperDialogHelper.java`）。若后续提交 README，建议先确认是否一并提交或拆分提交 `11-26-ui-ux-perf-audit` 的改动，以保证 README 描述与仓库 `HEAD` 完全一致。
2. **截图素材完全缺失**：仓库暂无任何运行截图文件，撰写 README 时需先约定截图存放目录（例如 `docs/screenshots/` 或 `images/`）与占位命名清单，待作者真机/模拟器截屏后补齐。
3. **测试命令纠偏**：旧版 `README.md` 写了 `./gradlew test`，但本工程全部 JUnit 3 测试在 `app/src/androidTest/`，`./gradlew test` 执行 0 个用例；新版 README 应改为准确的 `.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug`（离线构建验证）与 `.\gradlew.bat connectedDebugAndroidTest`（连接设备/AVD 运行测试）。
4. **`NotebookHubDialog.java` 类头 Javadoc 有轻微历史残留**：`NotebookHubDialog.java:92` 注释仍写“顶部品牌蓝头部”，但实际代码（`L608, L637`）已于 `064307c` 重构为浅色一体化纸墨头部 `#F7F7F8`（深墨文字 `#1A1A1A`）；撰写 README 须以实际代码 `#F7F7F8` 纸墨风为准。
5. **实验指导书 PDF 未解析**：未跟踪文件 `docs/期中实验_NotePad记事本应用.pdf` 尚未读取其具体评分细则，若主会话需要严格对齐该 PDF 的评分条目，可按需读取。
