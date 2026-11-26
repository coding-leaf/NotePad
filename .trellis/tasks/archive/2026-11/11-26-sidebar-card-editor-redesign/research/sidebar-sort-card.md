# Research: 侧边栏默认分类缺失、“按卡片配色”排序逻辑与卡片配色系统现状

- **Query**: 排查 (1) 侧边栏“我的分类”不显示默认内置条目的根因；(2) “按卡片配色”排序的精确逻辑与展示效果；(3) 卡片美化与配色系统现状及 `androidTest` 兼容性约束。
- **Scope**: `app/src/main/java/com/example/android/notepad/**`, `app/src/main/res/**`, `app/src/androidTest/java/com/example/android/notepad/**`, `.trellis/spec/**`
- **Date**: 2026-11-26

---

## 1. 侧边栏（笔记分类/笔记本）不显示默认内置条目的根因

### 1.1 数据库 Schema 与版本现状（无独立笔记本/分类表，无 Seed 数据）

- **数据库文件名与版本**：`note_pad.db`，`DATABASE_VERSION = 6`（`NotePadProvider.java:67-70`）。
- **单表结构**：仅存在一张主表 `notes`（`NotePad.java:46`、`NotePadProvider.java:181-195`），**不存在** `notebooks` 或 `categories` 独立表，建表与升级均**没有**插入任何默认内置分类/笔记本 seed 数据。
- **Schema v6 字段清单**（`NotePad.java:113-145`、`NotePadProvider.java:182-194`）：
  | 列名 | SQLite 类型与默认值 | 引入版本 | 说明 |
  |---|---|---|---|
  | `_id` | `INTEGER PRIMARY KEY` | v2 | 主键 |
  | `title` | `TEXT` | v2 | 标题 |
  | `note` | `TEXT` | v2 | 正文 |
  | `created` | `INTEGER` | v2 | 创建时间戳（ms） |
  | `modified` | `INTEGER` | v2 | 修改时间戳（ms） |
  | `category` | `TEXT DEFAULT ''` | v3 (`onUpgrade` L216-219) | 分类名称，空字符串 `""` 代表未分类 |
  | `color` | `INTEGER DEFAULT -1` (`0xFFFFFFFF`) | v4 (`onUpgrade` L220-225) | 纸张/卡片 ARGB 整型色值 |
  | `is_pinned` | `INTEGER DEFAULT 0` | v4 (`onUpgrade` L220-225) | 置顶标记（0/1） |
  | `status` | `INTEGER DEFAULT 0` (`STATUS_ACTIVE`) | v5 (`onUpgrade` L226-229) | 生命周期状态（0 活跃 / 1 归档 / 2 废纸篓） |
  | `tags` | `TEXT DEFAULT ''` | v6 (`onUpgrade` L230-235) | 逗号分隔结构化标签 |
  | `style_spans` | `TEXT DEFAULT ''` | v6 (`onUpgrade` L230-235) | 富文本样式 JSON 数组 |
- `NotePadProvider.insert()`（`NotePadProvider.java:506-528`）在字段缺失时补齐上述默认值（`category=""`, `color=0xFFFFFFFF`, `is_pinned=0`, `status=0`）。

### 1.2 内置“预设分类”定义位置与实际消费方

系统内置的 5 个默认分类定义在资源数组 `R.array.preset_categories`（`app/src/main/res/values/strings.xml:106-112`）：

```xml
<string-array name="preset_categories">
    <item>工作</item>
    <item>生活</item>
    <item>学习</item>
    <item>灵感</item>
    <item>待办</item>
</string-array>
```

全仓搜索 `preset_categories` 仅有一处读取点：`CategoryPickerDialog.getPresetCategories(Context)`（`CategoryPickerDialog.java:81-93`），仅在编辑器 `NoteEditor.showCategoryDialog()`（`NoteEditor.java:1520-1530`）弹出“选择分类”弹窗时展示为“预设分类”分组（`CategoryPickerDialog.java:216-249`）。

### 1.3 侧边栏只显示“工作 1”、其余内置条目消失的精确根因

侧边栏由 `NotesList.openNotebookHub()`（`NotesList.java:654-695`）调用 `NotebookHubDialog.show(...)`（`NotebookHubDialog.java:298-658`）以纯 SDK 全屏透明 `Dialog` 动态绘制，数据流如下：

1. **计数查询**（`NotebookHubDialog.java:311-344`）：全量扫描 `notes` 表的 `(status, category)`，仅统计**活跃笔记**（非归档、非废纸篓）的非空 `category` 到 `Map<String, Integer> categoryCounts`。
2. **目录列表来源**（`NotebookHubDialog.java:346` -> `getMergedNotebooks(activity, resolver)` L256-288）：
   - **来源 A（本地持久化空分类）**：`getSavedNotebooks(context)`（L169-186），读取 `SharedPreferences("notepad_notebooks")` 键 `"custom_notebooks_json"` 的 JSON 数组。该键**默认为空**，仅当用户通过 `CategoryPickerDialog.showAddCategoryDialog()` 手动新增分类时（`CategoryPickerDialog.java:372`）或测试中显式调用 `NotebookHubDialog.saveCustomNotebook()` 时才写入。
   - **来源 B（数据库活跃笔记已用分类）**：查询 `notes` 表 `WHERE (status IS NULL OR status = 0)`（L258-280），提取所有非空 `category` 字符串去重合并，再按字母序排序返回（L281-286）。
3. **点击预设分类不写 SharedPreferences**：用户在编辑器 `CategoryPickerDialog` 中点选预设分类（如“工作”）时（`CategoryPickerDialog.java:233-244`），仅通过回调将当前笔记的 `notes.category` 更新为 `"工作"`，**不会**将其它预设写入 `SharedPreferences`。
4. **渲染“我的分类”卡片**（`NotebookHubDialog.java:519-579`）：遍历 `customNotebooks`（即 `getMergedNotebooks()` 的返回值），逐行渲染 `📒 <name>` 与 `categoryCounts.get(name)`；若列表为空则显示文案 `"暂无已使用分类，可在编辑笔记时选择或添加分类"`（`strings.xml:156`）。

**根因结论**：
- **不是** `GROUP BY` 漏查或升级迁移漏插表，而是**架构数据源割裂**：
  - 编辑器侧 `CategoryPickerDialog` 读取了 `R.array.preset_categories`（工作/生活/学习/灵感/待办）；
  - 侧边栏 `NotebookHubDialog` 与首页顶部横向筛选栏 `NotesList.refreshCategoryFilterBar()`（`NotesList.java:857`）**共用** `NotebookHubDialog.getMergedNotebooks()`，而该函数**完全未合并 `R.array.preset_categories`**，只返回「`SharedPreferences` 自定义列表 ∪ 数据库中已有活跃笔记占用的 `category`」。
- 因此当库里仅有 1 篇归类到“工作”的活跃笔记、且未手动新建自定义分类时，侧边栏“我的分类”下只会显示 `工作 1`，其余 4 个内置分类（生活/学习/灵感/待办）因笔记数为 0 且不在 `SharedPreferences` 中而全部不可见。

### 1.4 历史设计背景与关键约束（重要！）

- 在 commit `893cc90` 与 `.trellis/spec/backend/quality-guidelines.md:107-108` 中，此前为了保持 `NotePadActivityTest#testCategoryCapsuleBarAndDynamicFiltering` 通过，**刻意没有**把 `preset_categories` 注入 `NotebookHubDialog.getMergedNotebooks()`：
  - `NotesList.refreshCategoryFilterBar()`（`NotesList.java:857`）直接依赖 `getMergedNotebooks()` 构建首页顶部的横向分类胶囊栏；
  - `NotePadActivityTest.java:418-421` 断言在仅有 `Work`/`Life`/`""` 三篇笔记时，首页横向胶囊栏 `category_chips_container.getChildCount() == 4`（全部笔记 + Life + Work + 未分类）。
- **设计启示**：如果要让侧边栏默认展示内置预设分类（或支持新建/隐藏/删除），需明确：
  1. 侧边栏与首页顶部横向筛选栏是**解耦数据源**（例如侧边栏单独展示预设分类 + 自定义分类，而 `getMergedNotebooks()` 或顶部胶囊栏策略独立控制），还是同步更新 `testCategoryCapsuleBarAndDynamicFiltering`；
  2. 长按删除交互（`NotebookHubDialog.java:557-576`, `1294-1335`）：目前删除逻辑仅调用 `removeCustomNotebook()` + 将活跃笔记的 `category` 置空 `""`。若内置预设分类直接硬编码合并展示，用户长按删除后若无“已隐藏预设集合”持久化或禁止删除保护，下次打开侧边栏会“删不掉/自动复活”。

---

## 2. “按卡片配色”排序的精确逻辑

### 2.1 菜单入口与全部 4 种排序 SQL 定义

- **菜单定义**：`app/src/main/res/menu/list_options_menu.xml:26-39`（子菜单 `R.id.menu_sort`），仅在 `WORKSPACE_ACTIVE` 与 `WORKSPACE_ARCHIVED` 下可见（`NotesList.java:1709-1712`）。
- **状态变量**：`NotesList.mSecondarySortOrder`（`NotesList.java:131`），默认值 `"modified DESC"`，**纯内存变量**（未在 `onSaveInstanceState` 持久化，也未写入 `SharedPreferences`，菜单项无单选勾选状态提示）。
- **最终 SQL `ORDER BY` 拼装**：`NotesList.buildEffectiveSortOrder()`（`NotesList.java:1145-1151`）：
  - 活跃空间（`WORKSPACE_ACTIVE`）：`"is_pinned DESC, " + mSecondarySortOrder`
  - 归档空间（`WORKSPACE_ARCHIVED`）：`mSecondarySortOrder`（不按置顶优先）
  - Provider 端（`NotePadProvider.java:295-300`）：原样透传 `sortOrder` 给 `SQLiteQueryBuilder.query(...)`，仅在为空时回退至 `NotePad.Notes.DEFAULT_SORT_ORDER`（`"is_pinned DESC, modified DESC"`）。

4 个排序菜单项的精确 SQL（`NotesList.java:1759-1775`）：

| 菜单 ID | 文案 (`strings.xml:81-84`) | `mSecondarySortOrder` | 活跃空间实际 `ORDER BY` |
|---|---|---|---|
| `menu_sort_modified` | 按修改时间 | `modified DESC` | `is_pinned DESC, modified DESC` |
| `menu_sort_created` | 按创建时间 | `created DESC` | `is_pinned DESC, created DESC` |
| `menu_sort_title` | 按标题 (A–Z) | `title COLLATE LOCALIZED ASC` | `is_pinned DESC, title COLLATE LOCALIZED ASC` |
| `menu_sort_color` | **按卡片配色** | `color ASC, modified DESC` | **`is_pinned DESC, color ASC, modified DESC`** |

### 2.2 “按卡片配色”的实际数值排序顺序

`notes.color` 列存储的是 Java 32 位有符号 `int`（即 ARGB 十六进制常量写入 SQLite `INTEGER` 列，因 Alpha 通道均为 `0xFF`，全部为**负数**）。因此 `color ASC` 实际按 **32 位有符号整数从小到大**排列：

| 排序位次 | 颜色常量 (`NotePad.java:164-176`) | 名称 (`strings.xml:120-124`) | 十六进制 ARGB | SQLite 有符号整型值 |
|---:|---|---|---|---|
| (0) | *(若历史脏数据为 `NULL`)* | — | — | `NULL`（SQLite `ASC` 排最前） |
| **1** | `COLOR_EYE_GREEN` | 护眼绿 | `0xFFE8F5E9` | `-1,509,911` |
| **2** | `COLOR_GEEK_BLUE` | 极客蓝 | `0xFFEBF3FF` | `-1,313,793` |
| **3** | `COLOR_WARM_YELLOW` | 暖阳黄 | `0xFFFDF8E7` | `-132,889` |
| **4** | `COLOR_CORAL_PINK` | 珊瑚粉 | `0xFFFFF1F2` | `-3,606` |
| **5** | `COLOR_DEFAULT_WHITE` | 纯净白 | `0xFFFFFFFF` | `-1` |

- **组内次级排序**：同色卡片之间按 `modified DESC`（最近修改在前）排列。
- **置顶优先级**：在活跃空间，置顶笔记始终先聚在最上方（置顶组内部也按 `color ASC, modified DESC` 排列），非置顶笔记在其后按 `color ASC, modified DESC` 排列。

### 2.3 排序后的列表分组与 Header 展示效果

检查 `NotesList.java:372-421`（`SimpleCursorAdapter.bindView`）：
- `isPinned && mCurrentWorkspace == WORKSPACE_ACTIVE` 且 `position == 0`：显示置顶分组头 `R.string.pinned_section_header`（`text_month_header`）。
- 否则仅当 `mSecondarySortOrder.startsWith("modified")` 时（L387-388），才按月比较前一条记录渲染月份分组头。
- **关键现象**：
  - 选择“按卡片配色”（以及“按创建时间”“按标题”）后，**非置顶列表没有任何颜色分组标题（如“护眼绿”“暖阳黄”分组头）**，也不显示月份分组头，仅呈现扁平的同色连续卡片；
  - 并且因为 `0xFFFFFFFF = -1` 是最大整数，“纯净白”反而被排在最底部，护眼绿排第一，顺序完全由 RGB 十六进制大小偶然决定，而非色板定义顺序（白→黄→绿→蓝→粉）。

---

## 3. 卡片美化与配色系统现状

### 3.1 数据库存储与序列化

- **字段定义**：`NotePad.Notes.COLUMN_NAME_COLOR = "color"`（`NotePad.java:129`），类型 `INTEGER DEFAULT -1`（`COLOR_DEFAULT_WHITE = 0xFFFFFFFF`）。
- **常量位置**：
  - 契约层：`NotePad.Notes.COLOR_DEFAULT_WHITE` / `COLOR_WARM_YELLOW` / `COLOR_EYE_GREEN` / `COLOR_GEEK_BLUE` / `COLOR_CORAL_PINK`（`NotePad.java:164-176`）。
  - 编辑器别名：`NoteEditor.COLOR_PAPER_WHITE` / `COLOR_PAPER_WARM` / `COLOR_PAPER_GREEN` / `COLOR_PAPER_BLUE` / `COLOR_PAPER_PINK`（`NoteEditor.java:93-101`，直接指向 `NotePad.Notes.COLOR_*`）。
- **备份与恢复**：`BackupRestoreHelper.java:66, 104-105, 185-186, 199` 以 JSON 整型字段 `"color"` 导出与恢复，缺失时回退为 `COLOR_DEFAULT_WHITE`。

### 3.2 配色工具类与当前视觉渲染方式

核心工具类：`app/src/main/java/com/example/android/notepad/util/CardColorHelper.java`（全长 144 行）：

| 纸张色值常量 | 填充色 (`getFillColor`, L86-97) | 描边色 (`getStrokeColor`, L105-116) | 未知值回退 |
|---|---|---|---|
| `COLOR_DEFAULT_WHITE` | `#FFFFFFFF` | `#FFE5E8EF` | 默认回退此项 |
| `COLOR_WARM_YELLOW` | `#FFFDF8E7` | `#FFF5E1A4` | — |
| `COLOR_EYE_GREEN` | `#FFE8F5E9` | `#FFB7E1CD` | — |
| `COLOR_GEEK_BLUE` | `#FFEBF3FF` | `#FFBFDBFE` | — |
| `COLOR_CORAL_PINK` | `#FFFFF1F2` | `#FFFECDD3` | — |

- **`CardColorHelper.applyCardColor(View, int, boolean)`**（L54-78）：
  - 每次 `bindView` 都动态 `new GradientDrawable()`：圆角 `12dp`、常规态 `1dp` 同色系边框、多选选中态 `2dp` 主蓝边框（`#2563EB`），调用 `cardContainer.setBackground(drawable)`。
  - **视觉短板**：
    1. `noteslist_item.xml:46` 虽然声明了 `android:background="@drawable/bg_note_card"`（内含 `state_pressed` 按压反馈），但在 `NotesList.java:448` 被 `CardColorHelper.applyCardColor()` 用普通 `GradientDrawable` **直接覆盖**，导致卡片失去按压水波纹/态变化反馈；
    2. 卡片容器无阴影/层次（未设 `elevation` 或分层前景），无左侧色条/角标区分，且 5 种浅粉底色本身对比度偏淡（尤其是白/粉/黄在 `#F4F6F9` 背景上区分度较弱）；
    3. 标题左侧固定绘制 32dp 蓝色文档图标 `ic_note_doc`（`noteslist_item.xml:78-83`），未随配色或卡片类型联动；
    4. 分类徽章、状态徽章、标签徽章均硬编码使用同一个静态浅蓝背景 `@drawable/bg_category_chip`（`#EFF6FF` 底 + `#BFDBFE` 边，`bg_category_chip.xml:1-9`），在暖黄/珊瑚粉/护眼绿卡片上视觉略显割裂；待办徽章则在 `CardColorHelper.applyTodoBadgeStyle()`（L124-143）动态切换绿/琥珀色胶囊。

### 3.3 列表卡片 XML 结构（`noteslist_item.xml:17-207`）

- 根节点 `LinearLayout`（`descendantFocusability="blocksDescendants"`）：
  - `@+id/text_month_header`：分组头（置顶 / 年月），默认 `gone`。
  - `@+id/card_container`：横向卡片容器（左右 margin `@dimen/list_card_horizontal_margin`，上下 `4dp`，padding `14dp`）：
    - `@+id/item_select_indicator`：批量模式左侧 22dp 复选框图标。
    - 左侧主内容列（`weight=1`）：
      - 标题行：`32dp` `ic_note_doc` + `@android:id/text1`（`16sp bold #1D2129`，单行）。
      - 摘要行：`@+id/text_content`（`13sp #6E7681`，最多 2 行，换行压平为空格）。
      - 元信息行：`@+id/text_time`（`12sp #86909C`）+ `@+id/text_category_badge` + `@+id/text_status_badge` + `@+id/text_todo_badge`。
      - 标签行：`@+id/text_tags_badge`（最多展示 2 个 `#tag`，点击可切换标签筛选；保持 `focusable=false`）。
    - 右侧置顶按钮：`@+id/btn_item_pin`（`48dp x 48dp`，保持 `focusable=false` 避免抢占 `ListView.onListItemClick`）。

### 3.4 配色选择 UI 与其他消费方

1. **编辑器内单篇改色**：
   - 入口：`editor_options_menu.xml:12-28`（ActionBar 调色盘图标 `R.id.menu_bg_color`，展开为 5 个**纯文本**子菜单项 `menu_bg_white/warm/green/blue/pink`，**没有色块预览**）。
   - 执行：`NoteEditor.java:1480-1495` -> `setPaperColor(color, true)`（L1024-1040）：直接 `mRootView.setBackgroundColor(color)`，同时写入 `SharedPreferences(PREFS_NAME, PREF_KEY_BG_COLOR)` 与数据库 `notes.color`。
   - 细节：`NoteEditor.onCreate()` 新建笔记时（L288-297）并未读取 `PREF_KEY_BG_COLOR`，仍落库为 `COLOR_DEFAULT_WHITE`，故 `PREF_KEY_BG_COLOR` 目前仅起记录与测试断言兼容作用（`NoteEditorTest.java:222-224`）。
2. **列表批量改色**：
   - 入口：长按进入批量模式 -> `BatchActionBarView` 的“配色”按钮（`BatchActionBarView.java:157-166`）-> `NotesList.handleBatchColorChange()`（`NotesList.java:1367-1411`）。
   - UI：原生 `AlertDialog.Builder.setItems(colorNames, ...)`，同样是**纯文本列表，无色块预览**。
3. **其余消费 `CardColorHelper` 的模块**：
   - `NoteCardRenderer.java:144-150`：分享长图导出时调用 `CardColorHelper.getFillColor(color)` 和 `getStrokeColor(color)` 绘制长图背景与边框。
   - `RandomWalkDialog.java:122, 140-142`：随机漫步弹窗卡片背景与边框同样调用 `CardColorHelper.getFillColor/getStrokeColor`。

---

## 4. `app/src/androidTest/` 兼容性约束清单

全部测试为 JUnit 3 仪器测试（无本地 JVM `src/test`）。涉及分类、排序、卡片与配色的关键约束如下：

| 测试文件与用例 | 关键断言 / 依赖契约 | 改造时注意事项 |
|---|---|---|
| `NotePadProviderTest.java:408-419` (`testInserts`) | 新插入默认 `category == ""`, `color == COLOR_DEFAULT_WHITE (-1)`, `is_pinned == 0` | 不可更改 DB 默认值与列类型 |
| `NotePadProviderTest.java:532-656, 773-814` (upgrade tests) | 校验 v2→v6、v5→v6 无损升级及 `category/color/is_pinned/status/tags/style_spans` 默认值 | 若需升级 Schema（如 v7）须保持增量 `ALTER TABLE` 或无损建表并补齐升级测试 |
| `NotePadProviderTest.java:573-614` (`testColorAndPinnedPersistenceAndSortOrder`) | 校验 `COLUMN_NAME_COLOR` 持久化及默认排序 `is_pinned DESC, modified DESC` | 保持 `NotePad.Notes.DEFAULT_SORT_ORDER` 与 5 个 `COLOR_*` 常量值不变 |
| `NotePadActivityTest.java:52-60` (`setUp`) | 每次测试前清空 `SharedPreferences(NotebookHubDialog.PREFS_NOTEBOOKS)` | 保留 `NotebookHubDialog.PREFS_NOTEBOOKS` 公开常量名 |
| `NotePadActivityTest.java:224-292` (`testSortOptionsAndPinPriority`) | **强断言（L260-269）**：触发 `R.id.menu_sort_color` 后，`COLOR_EYE_GREEN` ("Zebra") **必须排在** `COLOR_DEFAULT_WHITE` ("Apple") 之前！ | **高风险！** 若改造“按卡片配色”改为自定义顺序（如纯白优先）或改为分组排序，需明确同步调整策略或更新此测试断言 |
| `NotePadActivityTest.java:299-379` (`testCardItemViewsTodoBadgeAndPinButton`) | 强断言列表项 View ID：`R.id.text_month_header`（置顶头文本）、`R.id.btn_item_pin`（存在且 `isFocusable()==false`）、`R.id.text_category_badge`、`R.id.text_todo_badge`（`"☑ 1/2"`），以及整行点击启动 `NoteEditor` | 重构 `noteslist_item.xml` 必须保留上述全部 View ID 与 `focusable=false` / `blocksDescendants` 契约 |
| `NotePadActivityTest.java:384-453` (`testCategoryCapsuleBarAndDynamicFiltering`) | **强断言（L418-421）**：插入 `Work`/`Life`/`""` 3 篇笔记后，`R.id.category_chips_container.getChildCount() == 4`（全部 + Life + Work + 未分类） | **高风险！** 直接在 `NotebookHubDialog.getMergedNotebooks()` 注入 5 个预设分类会导致此处变成 9 而失败！需区分侧边栏预设与顶部筛选栏策略，或按新需求同步更新测试 |
| `NotePadActivityTest.java:768-823` (`testSingleRowNotebookHubNavigationAndCustomNotebooks`) | 校验 `R.id.btn_notebook_hub`、`R.id.category_filter_bar`、`R.id.workspace_banner_bar` 可见性切换；调用 `NotebookHubDialog.saveCustomNotebook(activity, "Reading")` 后 `"Reading"` 必须出现在顶部胶囊栏（即便 0 篇笔记） | 保持 `saveCustomNotebook()` 静态签名及空自定义笔记本可显示契约 |
| `NoteEditorTest.java:202-239` (`testPerNotePaperColorAndPinPersistence`) | 调用 `activity.setPaperColor(NoteEditor.COLOR_PAPER_PINK, true)` 后校验 `SharedPreferences(PREFS_NAME, PREF_KEY_BG_COLOR)` 与 DB `notes.color` 均等于 `COLOR_PAPER_PINK` | 保留 `NoteEditor.COLOR_PAPER_*`、`PREFS_NAME`、`PREF_KEY_BG_COLOR` 与 `setPaperColor()` 行为 |
| `NoteEditorTest.java:297-348` (`testRevertTitleBodyAndColor`) | 校验 `R.id.menu_revert` 可回滚背景色至修改前值 | 新增色板或改色入口时仍须经过 `mCurrentColor` 与 `mOriginalColor` 回滚链路 |
| `NoteEditorTest.java:532-570` (`testLongImageCardRenderer`) | 校验 `NoteCardRenderer.renderCard()` 使用卡片配色生成非空 Bitmap | `CardColorHelper.getFillColor/getStrokeColor` 需持续支持新旧所有色值 |

---

## Files Found

| Path | Role |
|---|---|
| `app/src/main/java/com/example/android/notepad/NotePad.java` | 数据契约：表名 `notes`、Schema v6 列常量、默认排序、5 个 `COLOR_*` 常量（L46, L107, L126-129, L164-176） |
| `app/src/main/java/com/example/android/notepad/NotePadProvider.java` | 单表 SQLite 建表/升级（v6）、默认列值填充、`query()` 透传 `sortOrder`（L67-70, L181-236, L266-317, L506-528） |
| `app/src/main/java/com/example/android/notepad/widget/NotebookHubDialog.java` | 左侧滑出式侧边栏抽屉、`SharedPreferences` 自定义分类存取、`getMergedNotebooks()` 合并逻辑、长按删除分类（L96-99, L169-288, L298-658, L1294-1335） |
| `app/src/main/java/com/example/android/notepad/widget/CategoryPickerDialog.java` | 编辑器分类选择弹窗，全仓唯一读取 `R.array.preset_categories` 的位置（L81-93, L110-126, L216-284, L330-401） |
| `app/src/main/java/com/example/android/notepad/NotesList.java` | 主列表：排序状态与 SQL 拼装、卡片 `bindView` 与分组头渲染、顶部横向胶囊栏、批量改色弹窗（L129-131, L357-563, L654-695, L851-892, L1145-1151, L1367-1411, L1759-1775） |
| `app/src/main/java/com/example/android/notepad/util/CardColorHelper.java` | 卡片背景填充色/边框色映射、`applyCardColor()` 动态 `GradientDrawable` 渲染、待办徽章样式（L43-143） |
| `app/src/main/java/com/example/android/notepad/NoteEditor.java` | 编辑器纸张背景色切换与持久化、分类选择入口（L88-101, L1024-1049, L1114-1127, L1480-1495, L1520-1541） |
| `app/src/main/java/com/example/android/notepad/util/NoteCardRenderer.java` | 长图分享渲染器，复用 `CardColorHelper.getFillColor/getStrokeColor`（L144-150） |
| `app/src/main/java/com/example/android/notepad/widget/RandomWalkDialog.java` | 随机漫步弹窗，复用 `CardColorHelper.getFillColor/getStrokeColor`（L122, L140-142） |
| `app/src/main/java/com/example/android/notepad/widget/BatchActionBarView.java` | 底部多选悬浮胶囊栏（含批量配色按钮，L157-166） |
| `app/src/main/java/com/example/android/notepad/data/BackupRestoreHelper.java` | JSON 备份/恢复中 `category` 与 `color` 读写（L65-66, L102-105, L184-186, L198-199） |
| `app/src/main/res/layout/noteslist_item.xml` | 列表卡片项布局（分组头、卡片容器、文档图标、标题/摘要/时间/分类/状态/待办/标签/置顶按钮） |
| `app/src/main/res/layout/notes_list.xml` | 列表主界面布局（顶部单行导航栏 + 横向分类栏 + `ListView` + FAB + 批量栏） |
| `app/src/main/res/menu/list_options_menu.xml` | 列表选项菜单与 4 项排序子菜单（L26-39） |
| `app/src/main/res/menu/editor_options_menu.xml` | 编辑器调色盘子菜单（L12-28） |
| `app/src/main/res/drawable/bg_note_card.xml` | 静态卡片背景 selector（运行时被 `CardColorHelper` 覆盖） |
| `app/src/main/res/drawable/bg_category_chip.xml` | 静态浅蓝胶囊背景（卡片徽章共用） |
| `app/src/main/res/values/colors.xml` | 全局基础色板 |
| `app/src/main/res/values/strings.xml` | 排序文案、配色名称、`preset_categories`、侧边栏文案（L80-84, L93-125, L146-161） |
| `app/src/androidTest/java/com/example/android/notepad/NotePadActivityTest.java` | 列表排序/卡片视图/分类胶囊栏/笔记本中心测试 |
| `app/src/androidTest/java/com/example/android/notepad/NotePadProviderTest.java` | Provider CRUD、颜色/置顶排序与 Schema 升级测试 |
| `app/src/androidTest/java/com/example/android/notepad/NoteEditorTest.java` | 编辑器纸张色持久化、撤销回滚、长图渲染测试 |

---

## Relevant `.trellis/spec/` Files

供主会话配置 `implement.jsonl` / `check.jsonl` 的候选规范文件：
- `.trellis/spec/backend/index.md`（纯 Platform SDK 零外部依赖基线、编译/测试命令、简体中文注释规范）
- `.trellis/spec/backend/database-guidelines.md`（ContentProvider 契约、`sNotesProjectionMap`、无损增量升级规范）
- `.trellis/spec/backend/quality-guidelines.md`（重点参考 §2.9 现代屏幕适配、`UiInsetsHelper`、48dp `StateListDrawable` 契约及侧边栏/预设分类不变量）
- `.trellis/spec/backend/directory-structure.md`（模块归属与包分层）
- `.trellis/spec/guides/cross-layer-thinking-guide.md`（跨 `NotePad` / `NotebookHubDialog` / `CategoryPickerDialog` / `NotesList` / `NoteEditor` / `NoteCardRenderer` 的联动检查）

---

## Caveats / Open Questions

1. **预设分类展示边界待确认**：侧边栏“我的分类”默认展示 `preset_categories`（工作/生活/学习/灵感/待办）后，首页顶部横向胶囊栏是否同步展示全部预设，还是保持仅展示“有笔记或手动新建的分类”？二者直接决定 `NotePadActivityTest#testCategoryCapsuleBarAndDynamicFiltering` 是否需要更新断言。
2. **预设分类可否被长按删除**：若在侧边栏展示默认内置分类，用户长按某个预设分类（如“待办”）时，是允许隐藏/删除（需新增 `hidden_preset_notebooks` 持久化或改为首次初始化写入 `custom_notebooks_json`），还是禁止删除内置分类仅允许删除自定义分类？
3. **“按卡片配色”排序预期**：当前按有符号整数排序（护眼绿→极客蓝→暖阳黄→珊瑚粉→纯净白）且无颜色分组头。若改造为固定产品色板顺序（如通过 SQL `CASE color WHEN ...` 排序）并增加颜色分组头（如 `🟢 护眼绿` / `🟡 暖阳黄`），需同步评估 `NotePadActivityTest#testSortOptionsAndPinPriority`（L260-269）中“护眼绿排在纯净白前”的断言是否保持兼容（例如将彩色排在纯净白之前即可天然兼容该测试）。
4. **纯 Platform SDK 约束**：不可引入 Material Components / CardView / RecyclerView 等外部依赖，卡片阴影/涟漪/色块选择器均需用纯 Android Platform SDK（`GradientDrawable`、`RippleDrawable`、`LayerDrawable`、`elevation` 等，API 23+）实现。
