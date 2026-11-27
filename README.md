# NotePad 记事本应用改造与扩展实验报告

本项目基于 Android Open Source Project (AOSP) 经典 `NotePad` 仓库（基线提交 `9279eab`）进行改造与功能扩展。在坚持 **100% 纯原生 Android Platform SDK（零 AndroidX、零 AppCompat、零 Material 3、零第三方库依赖）** 的工程约束下，完成了时间戳展示、标题/内容实时搜索两项基础要求，并深入实现了浅色纸墨 UI 美化、笔记本分类抽屉与多标签筛选、所见即所得（WYSIWYG）富文本与待办清单、三态生命周期（活跃/归档/回收站）与批量管理、记录热力图及离屏长图分享等扩展功能。

---

## 一、改造总览

### 1.1 原版与改造后整体对比

| 维度 | 原版 NotePad（基线） | 改造后 NotePad（当前版本） |
| :--- | :--- | :--- |
| **构建与 SDK 基线** | `compileSdk 23 / minSdk 11 / targetSdk 23` | AGP 8.13.2 + Gradle 8.13，`compileSdk 37 / minSdk 23 / targetSdk 36`，依然保持**零外部依赖** |
| **代码规模与分层** | 6 个平铺 Java 类 | **25 个 Java 类**（按职责划分为根包、`data/`、`util/`、`widget/` 4 层）+ **4,773 行** JUnit 3 `androidTest` 测试 |
| **数据库表结构** | SQLite `DATABASE_VERSION = 2`（共 5 列），升级时直接 `DROP TABLE` 删表重建 | SQLite **`DATABASE_VERSION = 6`（共 11 列）**，采用分版本 `ALTER TABLE` 无损增量迁移，旧数据零丢失 |
| **主列表界面** | 默认 `ListActivity` + 黑底单行 `TextView`（仅显示标题） | 自定义 `notes_list.xml` + 6 色纸感卡片 `noteslist_item.xml`（显示标题、2 行摘要、修改时间戳、月份/置顶/配色分组头、分类徽章、待办进度、`#标签` 与置顶图钉） |
| **编辑器界面** | 单一黄线 `LinedEditText`，改标题需跳独立弹窗 | 去系统 ActionBar 的沉浸式 `note_editor.xml`：内联标题+正文、顶部撤销/重做栏、元信息与多标签栏、6 色信纸 + 3 种底纹、底部三态互斥工具面板 |

### 1.2 新增与修改的代码模块清单（25 个 Java 类）

```text
app/src/main/java/com/example/android/notepad/
├── NotePad.java                        # [扩展] 数据契约：Schema v6 11 列常量、3 态状态机、6 套色卡常量、share_image URI
├── NotePadProvider.java                # [扩展] 数据提供者：SQLite v2→v6 无损迁移、11 列投影、openFile() 只读长图流
├── NotesList.java                      # [重构] 主列表 Activity：时间戳与分组头、200ms 防抖搜索、分类/标签/日期筛选、批量管理、4 维排序
├── NoteEditor.java                     # [重构] 编辑器 Activity：内联标题+正文、自定义顶栏、底部三态面板、富文本/待办/底纹/撤销重做/只读回收站
├── TitleEditor.java                    # [维护] 兼容保留标题编辑弹窗，补充修改时间戳同步与现代浅色主题
├── NotesLiveFolder.java                # [维护] 兼容保留动态文件夹组件
│
├── data/                               # [新增包] 数据统计与备份序列化层
│   ├── NoteStatsHelper.java            # 112 天（16×7）日历热力图分桶、连续记录天数（Streak）、总字数与待办完成率计算
│   └── BackupRestoreHelper.java        # Schema v6 全量 JSON 本地备份导出、按 created+title 联合键幂等合并恢复（兼容 v4/v5）
│
├── util/                               # [新增包] 渲染、富文本与交互工具层（11 个类）
│   ├── CardColorHelper.java            # 6 套纸感卡片配色、左侧 4dp 强调色条、RippleDrawable 状态令牌原地复用、3×2 色卡选择弹窗
│   ├── PaperPatternHelper.java         # 3 种书写底纹（纯净无纹/极细横线/柔和点阵）偏好持久化
│   ├── PaperDialogHelper.java          # 全局 AlertDialog 纸墨化圆角白底、响应式宽度与主操作/危险操作语义化按钮着色
│   ├── RichTextSpanHelper.java         # 11 种 WYSIWYG 富文本自定义 Span 渲染、style_spans JSON 序列化/反序列化、输入法 Span 隔离
│   ├── TodoHelper.java                 # 待办清单（☐/☑）行首点按切换、局部删除线渲染、待办与有序/无序列表回车自动续行、进度统计
│   ├── EditorUndoManager.java          # 50 步双栈撤销/重做管理器（打字 600ms 懒捕获防抖合并 + 格式操作立即入栈）
│   ├── SearchHighlightHelper.java      # 搜索命中词大小写不敏感匹配与暖黄底色（#FFF4D9）+ 深墨粗体高亮
│   ├── TagHelper.java                  # 结构化多标签 CSV 解析、去重归一化、SQLite 精确逗号边界查询子句与通配符转义
│   ├── NoteCardRenderer.java           # 基于 Bitmap + Canvas + StaticLayout 的 720px 离屏信纸长图渲染（含 8000px 截断与 OOM 降级）
│   ├── NoteShareHelper.java            # 多渠道分享调度（分享长图 / 分享纯文本 / 复制到剪贴板）
│   └── UiInsetsHelper.java             # Android 全面屏 Edge-to-Edge、刘海/挖孔安全区、底部手势条与软键盘（IME）高度动态避让
│
└── widget/                             # [新增包] 纯原生自定义 View 与弹窗组件层（6 个类）
    ├── NotebookHubDialog.java          # 纯原生全屏透明 Dialog + ValueAnimator + VelocityTracker 左侧跟手滑出分类抽屉
    ├── CategoryPickerDialog.java       # 编辑页纸墨风分类选择弹窗（未分类 + 5 个预设分类 + 自定义新建）
    ├── BatchActionBarView.java         # 列表底部悬浮胶囊多选操作坞（全选/反选、批量归档或恢复、批量换色、批量删除）
    ├── HeatmapView.java                # 纯 Canvas 绘制 16 周 × 7 天翡翠绿记录热力图（onDraw 零内存分配、支持坐标反算点击选日）
    ├── InsightsHeatmapDialog.java      # 数据统计与热力图看板弹窗（4 维核心指标 + 点击日期一键反筛当天笔记）
    └── RandomWalkDialog.java           # 历史笔记随机抽卡回顾弹窗（还原色卡与富文本、显示“N 天前”、支持换一篇与立即编辑）
```

### 1.3 界面布局与资源文件改造清单

- **布局文件（`app/src/main/res/layout/`）**：
  - **新增 `notes_list.xml`**：为 `NotesList` 构建完整页面骨架，包含顶部导航栏（左侧分类抽屉按钮 + 中间横向分类胶囊 + 右侧固定 `#` 标签筛选按钮 / 工作区状态横幅）、热力图单日筛选提示条、多场景动态空状态视图（`@android:id/empty`）、右下角新建悬浮按钮（FAB）与底部 `BatchActionBarView`。
  - **重构 `noteslist_item.xml`**：由原版单个 `TextView` 升级为结构化纸感卡片，包含顶部动态分组头（`text_month_header`）、左侧 4dp 强调色条（`view_card_accent_stripe`）、多选勾选框、标题、2 行正文摘要、底部元信息行（修改时间戳 `text_time` + 分类徽章 + 状态徽章 + 待办进度徽章）、`#标签` 徽章行与右侧 48dp 非抢焦点置顶图钉（`btn_pin`）。
  - **重构 `note_editor.xml`**：由原版单一输入框升级为自定义纯墨顶栏（返回、居中撤销/重做、分享/完成、更多、回收站恢复/彻底删除）、无框元信息行（修改时间与实时字数 + 分类胶囊 + 置顶图钉）、横向多标签管理栏、内联标题与正文编辑区、以及底部三态互斥操作区（空闲悬浮胶囊 Dock / 贴键盘一级快捷条 / 独占式二级面板：格式、外观、插入）。
- **菜单与视觉资源（`app/src/main/res/menu/`、`drawable/`、`values/`）**：
  - 重构 `list_options_menu.xml`（接入原生 `SearchView` 搜索框、数据统计热力图、随机漫步、批量管理、4 维排序子菜单、本地 JSON 备份与恢复）、`list_context_menu.xml` 与 `editor_options_menu.xml`。
  - 新增 **70+ 个纯原生 Vector Drawable / Shape XML** 矢量图标与圆角背景，新增 `mipmap-anydpi-v26` 自适应桌面图标，新增 `values-v28/styles.xml`（刘海屏 `shortEdges`）与 `values-sw600dp/dimens.xml`（平板大屏弹窗宽度适配）。

### 1.4 数据库表结构与平滑升级方案（Schema v2 → v6）

在 `NotePad.java` 与 `NotePadProvider.java` 中，数据库版本从原版 `2` 升级至 **`6`**，数据表 `notes` 由原版 5 列扩展为 **11 列**：

| 列名 (Column) | SQLite 类型 | 默认值 | 引入版本 | 字段说明 |
| :--- | :--- | :--- | :--- | :--- |
| `_id` | `INTEGER PRIMARY KEY` | 自增 | 原版 v2 | 笔记唯一主键 |
| `title` | `TEXT` | `<Untitled>` | 原版 v2 | 笔记标题 |
| `note` | `TEXT` | `""` | 原版 v2 | 笔记纯文本正文（含 `☐ `/`☑ ` 待办前缀，不掺杂 HTML 标签） |
| `created` | `INTEGER` | 当前毫秒时间戳 | 原版 v2 | 创建时间（`System.currentTimeMillis()`） |
| `modified` | `INTEGER` | 当前毫秒时间戳 | 原版 v2 | 最后修改时间（`System.currentTimeMillis()`） |
| `category` | `TEXT` | `''` | **改造 v3** | 所属笔记本分类名称（空串表示“未分类”） |
| `color` | `INTEGER` | `-1` (`0xFFFFFFFF`) | **改造 v4** | 6 套纸感信纸/卡片 ARGB 整型色值 |
| `is_pinned` | `INTEGER` | `0` | **改造 v4** | 置顶标记：`1` = 已置顶，`0` = 普通笔记 |
| `status` | `INTEGER` | `0` | **改造 v5** | 生命周期状态：`0` = 活跃，`1` = 已归档，`2` = 最近删除（回收站） |
| `tags` | `TEXT` | `''` | **改造 v6** | 结构化多标签，以英文逗号分隔存储（如 `"Android,实验"`） |
| `style_spans` | `TEXT` | `''` | **改造 v6** | WYSIWYG 富文本样式区间 JSON 数组（如 `[{"s":0,"e":6,"t":"H1"}]`） |

**无损升级改造**：原版 `DatabaseHelper.onUpgrade()` 采用 `DROP TABLE IF EXISTS notes` 直接删表重建，会导致用户旧数据全部丢失。改造后改为按 `oldVersion < 3 / 4 / 5 / 6` 顺序依次执行 `ALTER TABLE notes ADD COLUMN ...`（见 `NotePadProvider.java:211-236`），任何旧版本升级至 v6 均完整保留历史笔记。

---

## 二、基础模块（10 分保底）

### 2.1 笔记列表显示时间戳（5 分）

#### 1. 改了哪些文件
- `app/src/main/java/com/example/android/notepad/NotesList.java`
- `app/src/main/res/layout/noteslist_item.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/main/java/com/example/android/notepad/NoteEditor.java`
- `app/src/main/java/com/example/android/notepad/TitleEditor.java`

#### 2. 修改逻辑是什么
- **原来怎样**：原版数据库中虽然存了 `modified`（`COLUMN_NAME_MODIFICATION_DATE`）毫秒时间戳列，但 `NotesList.PROJECTION` 只查询了 `_id` 和 `title` 两列，`noteslist_item.xml` 也只有一个单行 `TextView`，因此列表页完全不查也不显示时间；同时 `TitleEditor` 修改标题时漏掉了对 `modified` 字段的更新。
- **怎么改的**：
  1. 在 `NotesList.PROJECTION` 中加入 `COLUMN_NAME_MODIFICATION_DATE`（静态索引 `COLUMN_INDEX_MODIFICATION_DATE = 3`），并在 `NoteEditor.updateNote()` 与 `TitleEditor` 保存时统一写入 `System.currentTimeMillis()`。
  2. 在 `noteslist_item.xml` 卡片底部元信息行新增 `@+id/text_time`，在卡片顶部新增分组标题 `@+id/text_month_header`。
  3. 在 `NotesList` 初始化列表适配器时，预创建 `SimpleDateFormat("yyyy.MM.dd HH:mm")`、`SimpleDateFormat("MMMM yyyy")` 以及复用的 `Date` 实例（避免列表滑动时在 `bindView` 内频繁 `new Date()` 产生内存抖动）。
  4. 在 `bindView()` 中通过 `NoteViewHolder` 读取 `cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE)`，格式化后填入 `holder.time`；同时在按修改时间排序时，利用 `cursor.moveToPrevious()` 对比当前笔记与上一条笔记的年月字符串（并在 `finally` 块中恢复游标位置），自动决定是否显示月份分组头。
- **数据流转**：编辑器保存写入 `System.currentTimeMillis()` 到 SQLite `modified` 列 → `NotePadProvider.query()` 返回含 `modified` 列的 `Cursor` → `NotesList` 的 `SimpleCursorAdapter.bindView()` 读取长整型毫秒值 → `reusableDate.setTime(modified)` → `timeFormat.format()` 渲染卡片时间戳，并联动 `monthFormat.format()` 渲染月份分组头。

#### 3. 实现了什么效果
- **添加了什么**：每张笔记卡片左下角直观显示精确到分钟的最后修改时间（格式如 `2026.11.27 06:20`）；按修改时间排序时列表自动按月份（如 `November 2026`、`October 2026`）插入分组标题头；进入编辑页后顶部元信息栏同步展示修改时间与实时字数（如 `2026.11.27 06:20 · 151 字`）。
- **删掉了什么**：废弃了原版只显示一行孤立标题、无法分辨笔记新旧的简陋列表项样式。

#### 4. 核心代码块 + 解释
以下代码截取自 `NotesList.java`（第 `500-539` 行与 `637-641` 行核心逻辑）：

```java
// 1. 读取修改时间戳并复用 Date 实例计算所属月份与精确时间（NotesList.java）
long modified = cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
reusableDate.setTime(modified);
String currentMonth = monthFormat.format(reusableDate);
holder.time.setText(timeFormat.format(reusableDate));

// 2. 按修改时间排序时，对比上一条笔记的年月，动态控制月份分组头显隐
if (position == 0) {
    showHeader = true;
    headerText = currentMonth;
} else {
    try {
        if (cursor.moveToPrevious()) {
            boolean prevPinned = !cursor.isNull(COLUMN_INDEX_IS_PINNED)
                    && cursor.getInt(COLUMN_INDEX_IS_PINNED) != 0
                    && mCurrentWorkspace == WORKSPACE_ACTIVE;
            long prevModified = cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
            reusablePrevDate.setTime(prevModified);
            String prevMonth = monthFormat.format(reusablePrevDate);
            if (prevPinned || !currentMonth.equals(prevMonth)) {
                showHeader = true;
                headerText = currentMonth;
            }
        }
    } finally {
        cursor.moveToPosition(position); // 严格恢复 Cursor 游标位置
    }
}
```

> **代码解释**：上半部分从 `Cursor` 读取 `modified` 毫秒值，通过预分配的 `reusableDate` 与 `timeFormat` 将时间戳格式化为 `yyyy.MM.dd HH:mm` 绑定到卡片底部；下半部分通过 `cursor.moveToPrevious()` 检查前一条笔记是否处于置顶区或属于不同月份，一旦跨月则展示月份分组标题，并通过 `try...finally` 确保 `Cursor` 游标位置绝对安全。

#### 5. 运行页面截图

<p align="center">
  <img src="docs/screenshots/01-list-timestamp-and-month.png" width="320" alt="笔记列表显示时间戳与月份分组头" />
</p>

---

### 2.2 笔记标题/内容搜索功能（5 分）

#### 1. 改了哪些文件
- `app/src/main/res/menu/list_options_menu.xml`
- `app/src/main/java/com/example/android/notepad/NotesList.java`
- `app/src/main/java/com/example/android/notepad/util/SearchHighlightHelper.java`
- `app/src/main/res/layout/notes_list.xml`
- `app/src/main/res/values/strings.xml`

#### 2. 修改逻辑是什么
- **原来怎样**：原版 `NotesList` 没有任何搜索框或过滤逻辑，笔记多了以后只能靠肉眼全列表滚动查找。
- **怎么改的**：
  1. **顶栏集成原生 `SearchView`**：在 `list_options_menu.xml` 中新增 `menu_search` 菜单项，指定 `android:actionViewClass="android.widget.SearchView"` 与 `showAsAction="ifRoom|collapseActionView"`，使其成为顶栏唯一常驻图标；在 `NotesList.onCreateOptionsMenu()` 中为其设置浅色圆角底板（`#ECEEF2`）与深墨色文字/图标。
  2. **200ms 防抖实时搜索 + 提交即时响应**：监听 `OnQueryTextListener`，输入变化（`onQueryTextChange`）时调用 `scheduleDebouncedQuery()`，若输入被清空则立即还原全量列表，若非空则通过 `Handler.postDelayed(..., 200L)` 延迟 200ms 执行查询，避免连续打字频繁查库卡顿；按下键盘搜索键（`onQueryTextSubmit`）则取消延迟并立即执行 `performQuery()`。
  3. **多字段参数化 SQL 组合检索**：在 `performQuery(queryText)` 中使用 `?` 占位符构造 `(title LIKE ? OR note LIKE ? OR tags LIKE ?)`，同时检索**标题、正文和标签**，并与当前工作区状态（活跃/归档/回收站）、当前选中的笔记本分类和标签筛选通过 `AND` 动态拼接，调用 `getContentResolver().query()` 获取新 `Cursor` 后交由 `mAdapter.changeCursor(cursor)` 刷新界面。
  4. **关键词暖黄高亮与专属空状态**：列表项绑定时调用 `SearchHighlightHelper.highlight()`，利用 `String.regionMatches(true, ...)` 对命中词进行大小写不敏感匹配，施加 `#FFF4D9` 暖黄背景与深墨粗体；当无匹配结果时，`updateEmptyState()` 自动将 `@android:id/empty` 切换为“未找到匹配的笔记”提示。

#### 3. 实现了什么效果
- **添加了什么**：顶栏一键展开的纸墨风搜索框；输入关键词即刻跨标题、正文、标签联合检索；列表卡片中所有命中的关键词片段自动呈现暖黄底色+加粗高亮；无结果时显示清晰空状态提示；点击清空或返回键无损恢复原列表。
- **删掉了什么**：无需跳转到额外的独立搜索 Activity，把原本占用顶栏空间的“新建笔记”按钮移至右下角悬浮按钮（FAB），让顶栏专注服务于检索。

#### 4. 核心代码块 + 解释
以下代码分别截取自 `NotesList.java`（第 `1596-1647` 行核心检索逻辑）与 `SearchHighlightHelper.java`（第 `68-87` 行高亮逻辑）：

```java
// 1. 参数化构造标题/正文/标签联合检索条件并与分类筛选组合（NotesList.java）
if (queryText != null && queryText.trim().length() > 0) {
    selectionParts.add("(" + NotePad.Notes.COLUMN_NAME_TITLE + " LIKE ? OR "
            + NotePad.Notes.COLUMN_NAME_NOTE + " LIKE ? OR "
            + NotePad.Notes.COLUMN_NAME_TAGS + " LIKE ?)");
    String pattern = "%" + queryText.trim() + "%";
    selectionArgsList.add(pattern);
    selectionArgsList.add(pattern);
    selectionArgsList.add(pattern);
}
// ... 与当前工作区 status、分类 category、标签 tags 条件通过 AND 拼接 ...
Cursor cursor = getContentResolver().query(
        uri, PROJECTION, selection, selectionArgs, buildEffectiveSortOrder());
if (mAdapter != null) {
    mAdapter.changeCursor(cursor);
}
```

```java
// 2. 大小写不敏感关键词匹配与懒分配 SpannableString 暖黄加粗高亮（SearchHighlightHelper.java）
SpannableString spannable = null;
for (int i = 0; i <= textLen - queryLen; ) {
    if (text.regionMatches(true, i, trimmedQuery, 0, queryLen)) {
        if (spannable == null) {
            spannable = new SpannableString(text);
        }
        int end = i + queryLen;
        spannable.setSpan(new BackgroundColorSpan(HIGHLIGHT_BG_COLOR),
                i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannable.setSpan(new ForegroundColorSpan(HIGHLIGHT_FG_COLOR),
                i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannable.setSpan(new StyleSpan(Typeface.BOLD),
                i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        i += queryLen;
    } else {
        i++;
    }
}
return (spannable != null) ? spannable : text;
```

> **代码解释**：第一段代码在 `performQuery()` 中通过参数化 `?` 占位符（防止 SQL 注入）同时对 `title`、`note`、`tags` 三列执行模糊匹配，并通过 `changeCursor()` 驱动列表即时刷新；第二段代码使用 `regionMatches(true, ...)` 实现大小写不敏感查找，仅在真正命中关键词时才按需分配 `SpannableString`，为命中区间叠加暖黄底色（`#FFF4D9`）、深墨字色与粗体样式。

#### 5. 运行页面截图

<p align="center">
  <img src="docs/screenshots/02-search-highlight.png" width="320" alt="笔记标题与内容搜索及关键词暖黄高亮" />
</p>

---

## 三、扩展模块（8 分封顶）

### 3.1 UI 美化与纯原生现代屏幕适配

#### 1. 改了哪些文件
- 主题与资源：`app/src/main/res/values/styles.xml`、`values-v28/styles.xml`、`colors.xml`、`colors_cards.xml`、`colors_editor.xml`、`dimens.xml`、`values-sw600dp/dimens.xml`
- 布局文件：`app/src/main/res/layout/notes_list.xml`、`noteslist_item.xml`、`note_editor.xml`
- 渲染与适配工具类：`app/src/main/java/com/example/android/notepad/util/CardColorHelper.java`、`PaperPatternHelper.java`、`PaperDialogHelper.java`、`UiInsetsHelper.java`、`NoteEditor.java`（内部类 `LinedEditText`）

#### 2. 修改逻辑是什么
- **原来怎样**：原版采用 Android 早期黑底 Holo 主题与高饱和蓝色调，列表只是密密麻麻的单行文字，编辑器只有固定粗黄线背景，图标是低分辨率旧位图，且在现代 Android 15/16（`targetSdk 36`）全面屏手机上内容会与状态栏、挖孔区及底部手势条重叠。
- **怎么改的**：
  1. **浅色纸墨视觉体系**：在 `styles.xml` 中以 `@android:style/Theme.Material.Light` 为基座，全局统一为柔和纸面灰底（`#F7F7F8`）、纯白卡片（`#FFFFFF`）、1dp 细描边（`#ECEEF2`）、深墨主文字（`#1A1A1A`）与暖黄选中态（`#FFF4D9`）；重绘 70+ 个矢量 Vector Drawable 图标，并通过 `PaperDialogHelper` 将所有系统 `AlertDialog` 统一为 12dp 圆角白底卡片与语义化按钮配色。
  2. **6 套纸感色卡与原地复用优化**：`CardColorHelper` 内置**纯净白、暖阳黄、护眼绿、极客蓝、珊瑚粉、雾霭紫** 6 套低饱和护眼主题（每套包含底色、边框色、左侧 4dp 强调色条及徽章配色），结合 `RippleDrawable` 水波纹与 12dp 圆角轮廓；通过 `View.setTag()` 缓存 `stateToken`，滑动列表时原地修改底层 `GradientDrawable` 色值而不重复创建对象。
  3. **3 种信纸书写底纹**：升级 `NoteEditor.LinedEditText` 与 `PaperPatternHelper`，支持**纯净无纹、极细横线、柔和点阵** 3 种底纹实时切换并持久化；其中点阵底纹通过预渲染单格 `BitmapShader`（`TileMode.REPEAT`）平铺绘制，消除每帧循环调用数百次 `drawCircle()` 造成的掉帧。
  4. **沉浸式编辑器与现代屏幕适配**：编辑器去掉系统 ActionBar，改用自定义顶栏与底部三态互斥面板（空闲悬浮胶囊 Dock / 贴键盘快捷条 / 18dp 顶圆角二级面板）；`UiInsetsHelper` 统一处理状态栏、刘海屏（`shortEdges`）、底部导航手势条与软键盘（IME）动态高度避让，并提供 `values-sw600dp` 平板宽度适配。（*注：本工程坚持纯原生 SDK 实现，未引入 Material 3 / AndroidX，也未配置 `values-night` 深色模式，全应用保持统一的浅色纸墨体验*）。

#### 3. 实现了什么效果
- **添加了什么**：温润护眼的浅色纸墨主界面、带左侧 4dp 强调色条的 6 色圆角卡片、右下角新建 FAB、编辑页底部「外观」面板（6 种信纸颜色 + 3 种书写底纹即时预览切换）、统一的圆角纸墨弹窗以及全面屏/挖孔屏无遮挡适配。
- **删掉了什么**：彻底移除了原版黑底 Holo 样式、模糊位图图标、编辑页笨重的传统 ActionBar 以及代码中原有的 27 处装饰性 Emoji 噪点。

#### 4. 核心代码块 + 解释
以下代码截取自 `CardColorHelper.java`（第 `301-329` 行：6 色纸感卡片渲染与状态缓存复用）：

```java
public static void applyCardColor(View cardContainer, int color, boolean isSelected) {
    if (cardContainer == null) {
        return;
    }
    CardTheme theme = getTheme(color);
    long stateToken = (((long) theme.colorValue) << 1) | (isSelected ? 1L : 0L);
    Object existingTag = cardContainer.getTag(R.id.card_container);
    Drawable existingBg = cardContainer.getBackground();
    if (existingTag instanceof Long
            && ((Long) existingTag).longValue() == stateToken
            && existingBg instanceof RippleDrawable) {
        return; // 配色与选中态未变化，直接命中缓存跳过重绘
    }

    Context context = cardContainer.getContext();
    int strokeColor = isSelected ? COLOR_SELECTED_STROKE : theme.strokeColor;
    int strokeWidth = Math.max(isSelected ? 2 : 1,
            UiInsetsHelper.dpToPx(context, isSelected ? 2f : 1f));
    int rippleColor = isSelected
            ? COLOR_SELECTED_RIPPLE
            : buildLowAlphaRippleColor(theme.accentColor);
```

> **代码解释**：`applyCardColor()` 将当前笔记的纸张色值与多选选中态编码为一个 64 位 `stateToken` 缓存在卡片视图的 `Tag` 中。当 `ListView` 快速滚动复用视图时，若状态令牌未变则直接返回；若状态改变则动态切换 1dp 常规细描边或 2dp 深墨选中边框，并原地复用已有的 `RippleDrawable` 与 `GradientDrawable`。

#### 5. 运行页面截图

| 6 色纸感卡片主列表 | 编辑页「外观」面板（6 色信纸 + 3 种底纹） |
| :---: | :---: |
| <img src="docs/screenshots/01-list-timestamp-and-month.png" width="290" alt="6色纸感卡片主列表" /> | <img src="docs/screenshots/03-ui-paper-theme-and-pattern.png" width="290" alt="编辑页6色信纸与3种书写底纹面板" /> |

---

### 3.2 笔记本分类抽屉与结构化多标签筛选

#### 1. 改了哪些文件
- `app/src/main/java/com/example/android/notepad/widget/NotebookHubDialog.java`
- `app/src/main/java/com/example/android/notepad/widget/CategoryPickerDialog.java`
- `app/src/main/java/com/example/android/notepad/util/TagHelper.java`
- `app/src/main/java/com/example/android/notepad/NotesList.java`、`NoteEditor.java`
- `app/src/main/res/layout/notes_list.xml`、`noteslist_item.xml`、`note_editor.xml`

#### 2. 修改逻辑是什么
- **原来怎样**：原版所有笔记全部混在同一个平面列表里，既不能按课程/生活分笔记本归类，也不能给笔记打标签交叉检索。
- **怎么改的**：
  1. **表结构双维扩展**：数据库在 v3 新增 `category` 列（单归属笔记本分类），在 v6 新增 `tags` 列（以英文逗号分隔存储多个标签，如 `"Android,实验"`）。
  2. **手写纯原生左侧滑出分类抽屉（`NotebookHubDialog`）**：在不使用 AndroidX `DrawerLayout` 的前提下，基于全屏透明 `Dialog` + `ValueAnimator` + `VelocityTracker` 实现支持手指跟手左滑收起与预测性返回的侧边抽屉，分组展示「全部笔记」、「我的分类」（含工作/生活/学习/灵感/待办预设及自定义新建、长按删除）、「未分类 / 已归档 / 最近删除」及各自实时笔记篇数。
  3. **顶栏“分类胶囊 + 右侧 `#` 标签浮层”解耦设计**：主界面顶栏左侧固定抽屉按钮，中间为横向滚动的分类胶囊栏，右侧固定 `#` 标签筛选按钮（点击弹出 `PopupWindow`，仅展示当前分类下实际存在的标签，选中后变为 `#标签 ×` 高亮胶囊）。
  4. **SQL 逗号边界精确匹配**：在 `TagHelper.buildExactTagSelection()` 中构造 `((',' || tags || ',') LIKE ? ESCAPE '\')` 并对 `%`、`_`、`\` 进行转义，从根源上杜绝筛选标签 `work` 时误把包含 `workspace` 的笔记查出来。

#### 3. 实现了什么效果
- **添加了什么**：左侧跟手滑出的「笔记分类」抽屉（实时统计各分类篇数、支持新建与长按删除分类）；顶栏分类胶囊一键切换与右侧 `#` 标签下拉筛选浮层；编辑页顶部一键切换所属分类（`CategoryPickerDialog`）与增删 `#标签`；列表卡片底部直观展示分类徽章与可点击触发筛选的 `#标签` 胶囊。
- **删掉了什么**：解决了笔记增多后全部堆砌在单一列表、无法按学科或主题分门别类整理的问题。

#### 4. 核心代码块 + 解释
以下代码截取自 `TagHelper.java`（第 `151-178` 行：精确逗号边界 SQL 构造与通配符转义）：

```java
public static String buildExactTagSelection() {
    return "((',' || " + NotePad.Notes.COLUMN_NAME_TAGS + " || ',') LIKE ? ESCAPE '\\')";
}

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
```

> **代码解释**：由于多标签以英文逗号拼接存储在 `tags` 列（如 `"Android,实验"`），若直接用 `tags LIKE '%实验%'` 会误命中 `"实验报告"`。上述代码在 SQL 表达式两侧动态包裹逗号 `',' || tags || ','` 并配合转义后的 `"%,实验,%"` 参数进行匹配，保证只命中完整的独立标签词元。

#### 5. 运行页面截图

| 左侧滑出「笔记分类」管理抽屉 | 顶栏分类胶囊与右侧 `#` 标签筛选浮层 |
| :---: | :---: |
| <img src="docs/screenshots/04-notebook-drawer.png" width="290" alt="左侧滑出笔记分类抽屉" /> | <img src="docs/screenshots/05-tag-filter-popup.png" width="290" alt="顶栏分类胶囊与右侧标签筛选浮层" /> |

---

### 3.3 所见即所得（WYSIWYG）富文本排版、待办清单与撤销/重做

#### 1. 改了哪些文件
- `app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java`
- `app/src/main/java/com/example/android/notepad/util/TodoHelper.java`
- `app/src/main/java/com/example/android/notepad/util/EditorUndoManager.java`
- `app/src/main/java/com/example/android/notepad/NoteEditor.java`、`NotesList.java`
- `app/src/main/res/layout/note_editor.xml`、`noteslist_item.xml`

#### 2. 修改逻辑是什么
- **原来怎样**：原版 `NoteEditor` 只是一个裸 `EditText`，不支持任何文字格式（如标题、加粗、高亮、引用）、不支持待办复选框、也没有分步撤销与重做功能。
- **怎么改的**：
  1. **正文纯文本与 `style_spans` JSON 解耦持久化**：`RichTextSpanHelper` 实现了 **11 种自定义专属 Span**（行内：粗体 `B`、斜体 `I`、下划线 `U`、删除线 `S`、暖黄高亮 `HL`；段落：标题 `H1`、副标题 `H2`、小标题 `H3`、引用左竖线 `QT`、居中 `AC`、右对齐 `AR`）。保存时 `note` 列依然只存干净纯文本（不写 HTML 标签或 Markdown 符号，避免污染 SQL 搜索与列表摘要），而将样式区间合并后序列化为 `[{"s":0,"e":6,"t":"H1"},...]` 存入 Schema v6 的 `style_spans` 列；同时读写 Span 时严格跳过输入法组合态 `SPAN_COMPOSING`，防止中文拼音输入被打断。
  2. **格式面板与光标双向同步**：重写 `LinedEditText.onSelectionChanged()`，光标移动时实时同步底部「格式」面板中各按钮的暖黄激活态；展开格式面板时自动临时设置 `setShowSoftInputOnFocus(false)`，允许用户直接点选正文任意段落调整格式而不被软键盘顶起打断。
  3. **图文混排待办清单与自动续行**：`TodoHelper` 支持在正文中任意插入 `☐ ` / `☑ ` 待办行、无序列表（`• `）与有序列表（`1. `）。点按行首复选框即可原位切换完成状态并仅对该行局部渲染 `TodoStrikethroughSpan` 删除线与浅灰文字；在待办/列表行末尾按回车自动续接下一项，在空前缀行按回车自动清除前缀退出列表模式；主列表卡片自动统计并展示 `☑ 2/3` 进度徽章。
  4. **50 步懒捕获防抖撤销/重做**：`EditorUndoManager` 维护容量为 50 步的 Undo/Redo 双栈，连续打字通过 600ms 防抖合并并在定时器到期时才懒捕获 Span 快照，点击格式或待办按钮则调用 `commitImmediate()` 立即入栈。

#### 3. 实现了什么效果
- **添加了什么**：底部「格式」二级面板（支持大标题/副标题/小标题/正文/引用块、加粗/斜体/删除线/暖黄高亮/下划线/清除格式、无序/有序列表、左/中/右对齐、待办开关）；正文中点按复选框即刻划掉待办、回车智能续行；列表卡片显示待办完成进度徽章；顶栏居中提供实时激活/置灰的撤销与重做按钮。
- **删掉了什么**：告别了只能记纯文本流水账的局限，同时避免了 Markdown 符号外露或 HTML 存储破坏搜索的问题。

#### 4. 核心代码块 + 解释
以下代码分别截取自 `RichTextSpanHelper.java`（第 `471-497` 行：从 JSON 还原富文本 Span）与 `TodoHelper.java`（第 `453-464` 行：行首点按切换待办状态）：

```java
// 1. 从 style_spans JSON 反序列化并安全钳位还原 11 种富文本 Span（RichTextSpanHelper.java）
JSONArray array = new JSONArray(json);
for (int i = 0; i < array.length(); i++) {
    JSONObject obj = array.optJSONObject(i);
    if (obj == null) continue;
    int start = Math.max(0, Math.min(obj.optInt("s", -1), len));
    int end = Math.max(0, Math.min(obj.optInt("e", -1), len));
    String type = obj.optString("t", "");
    if (start >= end) continue;
    Object span = createSpanForType(type);
    if (span == null) continue;
    int flags = isBlockSpanType(type)
            ? Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            : Spanned.SPAN_EXCLUSIVE_INCLUSIVE;
    text.setSpan(span, start, end, flags);
}
```

```java
// 2. 识别正文行首复选框点按并原位切换 ☐ / ☑ 待办状态（TodoHelper.java）
Editable editable = editText.getText();
String text = editable.toString();
int lineStart = text.lastIndexOf('\n', Math.max(0, selStart - 1)) + 1;
int offsetInLine = selStart - lineStart;
if (offsetInLine >= 0 && offsetInLine <= 2 && lineStart < text.length()) {
    char firstChar = text.charAt(lineStart);
    if (firstChar == '\u2610' || firstChar == '\u2611') {
        toggleCurrentLineTodo(editText);
        return true;
    }
}
```

> **代码解释**：第一段代码从 `style_spans` 列解析 JSON 数组，将每个样式区间的起止偏移量安全钳位到 `[0, len]` 范围内（防止任何越界崩溃），并根据块级或行内类型恢复对应的自定义 Span；第二段代码在用户点按编辑器正文时计算光标与当前行首的距离，若落在行首复选框（`☐`/`☑`）2 个字符范围内，则立即触发 `toggleCurrentLineTodo()` 切换勾选状态并局部刷新删除线。

#### 5. 运行页面截图

<p align="center">
  <img src="docs/screenshots/06-editor-richtext-and-todo.png" width="320" alt="所见即所得富文本排版、待办清单与底部格式面板" />
</p>

---

### 3.4 三态生命周期（活跃/归档/回收站）、置顶分组、批量操作坞与多维排序

#### 1. 改了哪些文件
- `app/src/main/java/com/example/android/notepad/NotesList.java`、`NoteEditor.java`
- `app/src/main/java/com/example/android/notepad/widget/BatchActionBarView.java`
- `app/src/main/res/layout/notes_list.xml`、`noteslist_item.xml`
- `app/src/main/res/menu/list_options_menu.xml`、`list_context_menu.xml`

#### 2. 修改逻辑是什么
- **原来怎样**：原版点击删除直接执行 SQLite `DELETE` 物理抹除，误删后完全无法恢复；不支持重要笔记置顶；只能逐条长按操作，不支持多选批量处理；排序也写死为单一的修改时间倒序。
- **怎么改的**：
  1. **三态工作区与软删除保护**：利用 Schema v5 `status` 列划分**活跃（`0`）、已归档（`1`）、最近删除（`2`）**三个独立工作区。常规删除操作只将 `status` 更新为 `2`（同时将 `is_pinned` 置 `0`）移入「最近删除」；在「最近删除」中点开笔记会自动进入**只读保护模式**（禁止键盘编辑，顶栏仅展示“恢复”与“彻底删除”按钮），支持单条恢复或一键清空回收站。
  2. **一键置顶与焦点安全**：在 `noteslist_item.xml` 卡片右侧增加 48dp 置顶图钉按钮，显式声明 `android:focusable="false"`（确保图钉可独立点击的同时绝不抢夺 `ListView` 整卡点击进入编辑器的焦点）；活跃空间查询默认按 `is_pinned DESC, <二级排序>` 排序，使置顶笔记始终聚合在顶部「置顶笔记」分组下。
  3. **底部悬浮胶囊批量操作坞（`BatchActionBarView`）**：长按任意卡片（或从菜单点击“批量管理”）进入多选模式，卡片左侧滑出勾选框、边框加粗为 2dp 深墨色，列表底部弹出 `BatchActionBarView`，实时显示“已选 N 项”，支持**全选/反选、批量归档（在归档/回收站下自动变为批量恢复）、批量修改卡片配色（弹出 3×2 色卡面板）、批量删除**。
  4. **4 维排序与配色分组头**：溢出菜单新增“排序方式”子菜单，支持**按修改时间、按创建时间、按标题（支持中文 Collator 本地化排序）、按卡片配色分组** 4 种维度。

#### 3. 实现了什么效果
- **添加了什么**：卡片右侧一键置顶图钉与顶部「置顶笔记」专属分组；长按卡片呼出底部深墨色圆角胶囊批量操作坞；侧边抽屉可随时切换到「已归档」和「最近删除」回收站空间（顶部带空间篇数提示横幅与“返回全部笔记”快捷按钮）；4 种列表排序规则自由切换。
- **删掉了什么**：消除了原版一点删除就永久丢失数据的风险，省去了多条笔记需要逐个改色、归档或删除的繁琐操作。

#### 4. 核心代码块 + 解释
以下代码截取自 `NotesList.java`（第 `1854-1880` 行：批量归档与批量恢复状态机流转）：

```java
int targetStatus = (mCurrentWorkspace == WORKSPACE_ACTIVE)
        ? NotePad.Notes.STATUS_ARCHIVED
        : NotePad.Notes.STATUS_ACTIVE;
int toastRes = (mCurrentWorkspace == WORKSPACE_ACTIVE)
        ? R.string.batch_archived_format
        : R.string.batch_restored_format;

int count = 0;
for (Long id : mSelectedIds) {
    Uri uri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, id);
    ContentValues values = new ContentValues();
    values.put(NotePad.Notes.COLUMN_NAME_STATUS, targetStatus);
    if (targetStatus == NotePad.Notes.STATUS_ARCHIVED) {
        values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0); // 归档时自动取消置顶
    }
    getContentResolver().update(uri, values, null, null);
    count++;
}
Toast.makeText(this, String.format(getString(toastRes), count), Toast.LENGTH_SHORT).show();
exitBatchMode();
refreshCategoryFilterBar();
performQuery(mCurrentFilter);
```

> **代码解释**：当用户在底部批量操作坞点击“归档/恢复”按钮时，代码根据当前所处工作区自动决定目标状态（活跃空间下批量转为 `STATUS_ARCHIVED` 并自动解除置顶标记；归档或回收站空间下则批量恢复为 `STATUS_ACTIVE`），更新完成后自动退出多选模式并刷新分类计数与当前列表。

#### 5. 运行页面截图

| 置顶分组与底部悬浮胶囊批量操作坞 | 「最近删除」回收站工作区与恢复保护 |
| :---: | :---: |
| <img src="docs/screenshots/07-batch-action-and-pinned.png" width="290" alt="置顶笔记分组与底部批量操作坞" /> | <img src="docs/screenshots/08-recycle-bin-workspace.png" width="290" alt="最近删除回收站工作区" /> |

---

### 3.5 其他已实现扩展功能速览（数据统计热力图 / 长图分享 / 随机漫步 / JSON 备份）

除上述 4 项核心扩展外，仓库中还完整实现了以下 4 项实用扩展功能：

| 扩展功能 | 涉及核心文件 | 实现逻辑与最终效果 |
| :--- | :--- | :--- |
| **1. 数据统计与 16×7 记录热力图** | `data/NoteStatsHelper.java`<br>`widget/HeatmapView.java`<br>`widget/InsightsHeatmapDialog.java`<br>`NotesList.java` | 扫描有效笔记计算 **累计笔记、累计字数、连续记录天数（Streak）、待办完成率** 4 项指标；`HeatmapView` 继承原生 `View` 预分配所有 `Paint`/`RectF`（`onDraw` 零内存分配）绘制最近 112 天（16 周 × 7 天）翡翠绿 5 阶矩阵，支持点按任意日期格一键反筛当天笔记。 |
| **2. 720px 离屏长图渲染与零依赖分享** | `util/NoteCardRenderer.java`<br>`util/NoteShareHelper.java`<br>`NotePadProvider.java` (`openFile`) | 支持 **分享长图 / 分享纯文本 / 复制剪贴板**；`NoteCardRenderer` 基于 `Bitmap + Canvas + StaticLayout` 离屏绘制 720px 高清信纸长图（含 8000px 截断与 `RGB_565` OOM 降级保护）；通过重写 `NotePadProvider.openFile()` 响应 `content://.../share_image/#` 只读文件流，无需引入 AndroidX `FileProvider` 即可跨进程调起系统分享。 |
| **3. 随机漫步历史笔记回顾** | `widget/RandomWalkDialog.java`<br>`NotesList.java` | 从活跃与归档库（排除回收站并避开上一篇）随机抽取历史笔记，按原纸张色卡与完整富文本 Span 渲染为回顾卡片並显示“N 天前”，支持「换一篇」连续漫步或「立即编辑」。 |
| **4. 本地 JSON 全量备份与幂等合并恢复** | `data/BackupRestoreHelper.java`<br>`NotesList.java` | 基于原生 `org.json` 将全库 11 列导出为 Schema v6 JSON 备份文件（`notepad_backup.json`）；恢复时向后兼容 v4/v5 旧备份，按 `created + title` 联合键查找既有记录，存在则更新、不存在则插入，实现**不清空现有笔记的无损幂等合并恢复**。 |

#### 零 `FileProvider` 跨进程分享长图核心代码（`NotePadProvider.java:677-698`）

```java
@Override
public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
    if (sUriMatcher.match(uri) != SHARE_IMAGE) {
        throw new FileNotFoundException("Unknown URI: " + uri);
    }
    if (!"r".equals(mode)) {
        throw new FileNotFoundException("Read-only access supported for " + uri);
    }
    long noteId;
    try {
        noteId = Long.parseLong(uri.getPathSegments().get(1)); // 强校验数字 ID 防路径穿越
    } catch (Exception e) {
        throw new FileNotFoundException("Invalid share image ID in URI: " + uri);
    }
    File cacheFile = new File(getContext().getCacheDir(), "shared_note_" + noteId + ".png");
    if (!cacheFile.exists()) {
        throw new FileNotFoundException("Cached share image not found: " + cacheFile.getAbsolutePath());
    }
    return ParcelFileDescriptor.open(cacheFile, ParcelFileDescriptor.MODE_READ_ONLY);
}
```

> **代码解释**：在纯原生 SDK（无 AndroidX `FileProvider`）且 `targetSdk 36` 严禁裸露 `file://` URI 的约束下，通过扩展 `NotePadProvider.openFile()` 暴露 `content://com.google.provider.NotePad/share_image/<id>` 只读流，既通过 `Long.parseLong()` 杜绝了路径穿越风险，又让系统分享面板能安全读取渲染好的便签长图。

#### 数据统计与记录热力图运行截图

<p align="center">
  <img src="docs/screenshots/09-insights-heatmap.png" width="320" alt="数据统计与16x7记录热力图弹窗" />
</p>

---

## 四、构建与自动化测试验证

本工程包含 **4 个 JUnit 3 仪器测试类（共 4,773 行测试代码）**，位于 `app/src/androidTest/java/com/example/android/notepad/`（覆盖 `NotePadProviderTest` 数据契约与 v2→v6 无损升级、`NotePadActivityTest` 列表搜索/分类/标签/生命周期、`NoteEditorTest` 富文本/待办/撤销重做、`TitleEditorTest`）。

在项目根目录下可执行以下命令进行编译、静态检查与实机/模拟器自动化测试：

```powershell
# 1. 离线全量质量门禁（编译 Debug APK + 编译 AndroidTest 测试源码 + 运行 Lint 检查）
.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug

# 2. 安装 Debug 包到已连接的模拟器或真机
.\gradlew.bat installDebug

# 3. 在已连接设备/模拟器上运行全量 JUnit 3 仪器自动化测试
.\gradlew.bat connectedDebugAndroidTest
```
