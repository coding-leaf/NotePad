# NotePad · 纯原生 Android SDK 纸感记事本

《移动软件开发》期中实验项目——基于课程提供的 AOSP `NotePad` 示例（`ContentProvider + SQLite`，基线提交 `9279eab`）重构与扩展。全程坚持 **100% 纯原生 Android Platform SDK（零 AndroidX、零 AppCompat、零 Material 3、零第三方库依赖）**，以约 **365 KB** 的极简包体完成了 **2 项必做基本功能** 与 **8 项实用扩展功能**（实验要求至少 2 项）。

### 首屏成品速览

| 主列表：时间戳、中文月份分组与 6 色卡片 | 跨标题/正文/标签搜索与暖黄高亮 | 富文本排版、待办清单与底部格式面板 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/01-list-timestamp-and-month.png" width="230" alt="主列表时间戳、中文月份分组与纸感卡片" /> | <img src="docs/screenshots/02-search-highlight.png" width="230" alt="笔记搜索与关键词暖黄高亮" /> | <img src="docs/screenshots/06-editor-richtext-and-todo.png" width="230" alt="所见即所得富文本排版与待办清单" /> |

### 项目与快速体验速览

| 项目 | 说明 |
| :--- | :--- |
| **直接安装体验（APK）** | [`docs/NotePad-debug.apk`](docs/NotePad-debug.apk)（约 **365 KB**，免配环境直接安装；详见 [运行方法](#五运行方法与自动化测试记录)） |
| **开发语言与约束** | Java（全量 UTF-8 简体中文注释）｜**零外部依赖**（纯原生 SDK 控件、`Canvas` 自绘与系统 `org.json`） |
| **构建与兼容版本** | AGP 8.13.2 / Gradle 8.13 / JDK 21｜`compileSdk 37`，`minSdk 23`（Android 6.0），`targetSdk 36`（Android 16） |
| **数据库演进** | SQLite `note_pad.db`，原版 Schema v2（5 列）经 `ALTER TABLE` 无损迁移至 **Schema v6（11 列）** |
| **自动化测试** | Android 16（API 36）Pixel 8 模拟器实机验证 + **4,859 行** JUnit 3 `androidTest` 仪器测试套件 |
| **详细架构设计书** | [`docs/需求分析与系统架构设计书.md`](docs/需求分析与系统架构设计书.md) |

---

## 目录

- [一、实验要求与评分对照表](#一实验要求与评分对照表)
- [二、基本功能（对应评分项：10 分）](#二基本功能对应评分项10-分)
  - [2.1 笔记列表显示时间戳（5 分）](#21-笔记列表显示时间戳5-分)
  - [2.2 笔记标题与内容搜索功能（5 分）](#22-笔记标题与内容搜索功能5-分)
- [三、扩展功能（对应评分项：8 分，实际完成 8 项）](#三扩展功能对应评分项8-分实际完成-8-项)
  - [3.1 UI 美化与纯原生现代屏幕适配](#31-ui-美化与纯原生现代屏幕适配)
  - [3.2 笔记本分类抽屉与结构化多标签筛选](#32-笔记本分类抽屉与结构化多标签筛选)
  - [3.3 所见即所得富文本排版、待办清单与撤销重做](#33-所见即所得富文本排版待办清单与撤销重做)
  - [3.4 三态回收站、置顶分组、批量操作坞与多维排序](#34-三态回收站置顶分组批量操作坞与多维排序)
  - [3.5 进阶扩展：记录热力图、离屏长图分享、随机漫步与 JSON 备份](#35-进阶扩展记录热力图离屏长图分享随机漫步与-json-备份)
- [四、原版 NotePad 源码分析与系统架构](#四原版-notepad-源码分析与系统架构)
  - [4.1 原版 NotePad 源码分析与改造对照](#41-原版-notepad-源码分析与改造对照)
  - [4.2 数据库表结构与平滑升级方案](#42-数据库表结构与平滑升级方案)
  - [4.3 模块分层架构与资源清单](#43-模块分层架构与资源清单)
- [五、运行方法与自动化测试记录](#五运行方法与自动化测试记录)
- [六、说明与边界](#六说明与边界)
- [七、参考资料](#七参考资料)

---

## 一、实验要求与评分对照表

### 1.1 基本功能（对应评分项：10 分）

| # | 评分要求 | 分值 | 完成状态 | 核心实现位置 | 详情与截图 |
| :---: | :--- | :---: | :---: | :--- | :--- |
| 1 | 笔记列表显示笔记条目的时间戳 | 5 分 | ✅ 已完成 | `NotesList.java`（扩展 `PROJECTION`、`NoteViewHolder` 绑定 `text_time` 与中文月份分组头）、`noteslist_item.xml` | [2.1 时间戳实现、代码与截图](#21-笔记列表显示时间戳5-分) |
| 2 | 笔记内容的搜索功能（按标题/内容查询） | 5 分 | ✅ 已完成 | `list_options_menu.xml`（`SearchView`）、`NotesList#performQuery`（200ms 防抖 + 参数化 SQL）、`SearchHighlightHelper` | [2.2 搜索实现、代码与截图](#22-笔记标题与内容搜索功能5-分) |

### 1.2 扩展功能（对应评分项：8 分，要求 ≥ 2 项，实际完成 8 项）

| # | 扩展功能 | 对应指导书建议 | 核心实现亮点 | 详情与截图 |
| :---: | :--- | :--- | :--- | :--- |
| 1 | **UI 暖纸美化与信纸底纹** | UI 美化（主题、背景、编辑器） | 浅色暖纸视觉体系、6 套纸感色卡（4dp 强调色条 + `RippleDrawable` 复用）、3 种书写底纹（无纹/横线/`BitmapShader` 点阵）、全面屏安全区适配 | [3.1 UI 美化与底纹](#31-ui-美化与纯原生现代屏幕适配) |
| 2 | **笔记本分类抽屉与多标签** | 笔记分类 | 纯原生跟手侧滑抽屉 `NotebookHubDialog`、顶栏分类胶囊 + 右侧 `#` 标签浮层、`TagHelper` 逗号边界精确 SQL 防误命中 | [3.2 分类抽屉与多标签](#32-笔记本分类抽屉与结构化多标签筛选) |
| 3 | **WYSIWYG 富文本与撤销重做** | 优化编辑器 | 正文纯文本与 11 种自定义 Span 存 JSON（`style_spans`）解耦、隔离输入法 `SPAN_COMPOSING`、光标双向同步、50 步防抖撤销/重做 | [3.3 富文本与撤销重做](#33-所见即所得富文本排版待办清单与撤销重做) |
| 4 | **图文混排待办清单** | 添加待办功能 | `TodoHelper` 行首点按 `☐`/`☑` 原位切换并局部加删除线、回车自动续行/空行退出、列表卡片展示 `☑ 2/3` 进度徽章 | [3.3 待办清单实现](#33-所见即所得富文本排版待办清单与撤销重做) |
| 5 | **三态空间、回收站与批量操作** | 防误删恢复与批量管理 | `status` 区分活跃/归档/最近删除（回收站只读防误改）、长按呼出底部悬浮胶囊 `BatchActionBarView`（批量归档/换色/删除） | [3.4 回收站与批量操作](#34-三态回收站置顶分组批量操作坞与多维排序) |
| 6 | **一键置顶与 4 维排序** | 笔记排序 | 卡片右侧焦点安全图钉一键置顶成组；支持按修改时间、创建时间、中文标题（`Collator`）、卡片配色分组 4 种排序 | [3.4 置顶与 4 维排序](#34-三态回收站置顶分组批量操作坞与多维排序) |
| 7 | **数据统计与 16×7 热力图** | 统计洞察与按日检索 | `NoteStatsHelper` 统计 4 维指标，`HeatmapView` 纯 Canvas 零 GC 绘制 112 天热力矩阵，点按日期格反筛当天笔记 | [3.5 数据统计与热力图](#35-进阶扩展记录热力图离屏长图分享随机漫步与-json-备份) |
| 8 | **离屏长图、随机漫步与 JSON 备份** | 导出笔记、备份和恢复 | `NoteCardRenderer` 720px 长图 + `NotePadProvider#openFile` 零 `FileProvider` 分享、`RandomWalkDialog` 抽卡、`BackupRestoreHelper` 幂等合并 | [3.5 分享、漫步与备份](#35-进阶扩展记录热力图离屏长图分享随机漫步与-json-备份) |

> **README 文档（2 分）**：本文按“首屏成品 → 评分对照 → 基本功能 → 扩展功能 → 源码架构 → 打包与测试”组织，涵盖 **15 张控宽实机截图**、**7 段带行号核心源码与解释** 以及可直接安装的 [`docs/NotePad-debug.apk`](docs/NotePad-debug.apk)。

---

## 二、基本功能（对应评分项：10 分）

### 2.1 笔记列表显示时间戳（5 分）

- **改动文件**：`NotesList.java`、`NoteEditor.java`、`TitleEditor.java`、`res/layout/noteslist_item.xml`、`res/values/strings.xml`
- **实现逻辑**：
  1. 扩展 `NotesList.PROJECTION` 加入 `COLUMN_NAME_MODIFICATION_DATE`（索引 `3`），并在 `NoteEditor.updateNote()` 与 `TitleEditor` 保存时统一写入 `System.currentTimeMillis()`。
  2. 在卡片布局 `noteslist_item.xml` 底部元信息行新增 `@+id/text_time`，顶部新增分组头 `@+id/text_month_header`。
  3. 适配器初始化时预分配 `SimpleDateFormat("yyyy.MM.dd HH:mm")`、`SimpleDateFormat("yyyy年M月")`（配置于 `strings.xml` `month_header_format`，中英文系统环境下均稳定输出规范中文年月）与可复用 `Date` 对象，避免滑动列表频繁分配内存。
  4. `bindView()` 读取 `modified` 渲染精确时间；按修改时间排序时通过 `cursor.moveToPrevious()` 对比上一条笔记年月并在 `finally` 中安全恢复游标，自动在跨月处展示月份分组头。
- **实现效果**：每张卡片左下角清晰展示精确到分钟的修改时间（如 `2026.11.27 06:20`），列表跨月自动插入 `2026年11月`、`2026年10月` 中文分组头；编辑页顶部同步显示修改时间与实时字数。

#### 核心代码与解释（`NotesList.java:500-539, 637-641`）

```java
// 1. 读取修改时间戳并复用 Date 实例计算所属中文年月与精确时间（NotesList.java）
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

> **代码说明**：前半段读取 `modified` 毫秒值并复用 `reusableDate` 渲染 `yyyy.MM.dd HH:mm` 时间戳；后半段在 `try...finally` 保护下回看前一条记录是否处于置顶区或跨月，动态控制 `2026年11月` 等分组头的显隐。

#### 运行页面截图

<p align="center">
  <img src="docs/screenshots/01-list-timestamp-and-month.png" width="300" alt="笔记列表显示时间戳与中文月份分组头" />
</p>

---

### 2.2 笔记标题与内容搜索功能（5 分）

- **改动文件**：`res/menu/list_options_menu.xml`、`NotesList.java`、`util/SearchHighlightHelper.java`、`res/layout/notes_list.xml`、`res/values/strings.xml`
- **实现逻辑**：
  1. 在 `list_options_menu.xml` 接入原生 `android.widget.SearchView`（`ifRoom|collapseActionView`），并定制浅色圆角搜索底板与深色输入文字。
  2. 监听 `OnQueryTextListener`：输入变化时通过 `Handler.postDelayed(..., 200L)` 做 **200ms 防抖**，清空输入或点击提交键则即时响应，避免高频查库卡顿。
  3. `performQuery()` 使用 `?` 参数化占位符构造 `(title LIKE ? OR note LIKE ? OR tags LIKE ?)`，与当前工作区状态、笔记本分类、标签筛选条件 `AND` 组合查询，经 `mAdapter.changeCursor()` 刷新列表。
  4. `SearchHighlightHelper.highlight()` 以 `regionMatches(true, ...)` 实现大小写不敏感匹配，按需懒分配 `SpannableString` 渲染暖黄底色（`#FFF4D9`）+ 粗体高亮；无结果时自动切换专属空状态视图。
- **实现效果**：顶栏一键搜索，实时联合匹配标题、正文和标签，命中词暖黄加粗醒目定位，无结果时显示清晰引导，退出搜索无损恢复原列表。

#### 核心代码与解释（`NotesList.java:1596-1647`、`SearchHighlightHelper.java:68-87`）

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

> **代码说明**：参数化查询避免 SQL 注入并支持与分类/标签过滤无缝叠加；高亮工具仅在命中时才分配 `SpannableString`，减少无命中条目的额外对象开销。

#### 运行页面截图

| 按标题与正文联合搜索（命中词暖黄加粗高亮） | 搜索无匹配结果（专属空状态提示） |
| :---: | :---: |
| <img src="docs/screenshots/02-search-highlight.png" width="290" alt="笔记标题与正文搜索及关键词暖黄高亮" /> | <img src="docs/screenshots/10-search-empty-state.png" width="290" alt="搜索无匹配结果专属空状态" /> |

---

## 三、扩展功能（对应评分项：8 分，实际完成 8 项）

### 3.1 UI 美化与纯原生现代屏幕适配

- **改动文件**：`res/values/{styles,colors,colors_cards,colors_editor,dimens}.xml`、`values-v28/styles.xml`、`values-sw600dp/dimens.xml`、`notes_list.xml`、`noteslist_item.xml`、`note_editor.xml`、`CardColorHelper.java`、`PaperPatternHelper.java`、`PaperDialogHelper.java`、`UiInsetsHelper.java`、`NoteEditor.java`
- **实现逻辑**：
  1. **浅色暖纸视觉体系**：基于 `@android:style/Theme.Material.Light` 构建柔和纸面灰底（`#F7F7F8`）、纯白圆角卡片与 70+ 矢量图标，`PaperDialogHelper` 统一所有弹窗为 12dp 圆角白底与语义化按钮配色。
  2. **6 套纸感色卡与原地复用**：`CardColorHelper` 提供纯净白、暖阳黄、护眼绿、极客蓝、珊瑚粉、雾霭紫 6 套低饱和色卡（含左侧 4dp 强调色条与水波纹），通过 `View.setTag()` 缓存 64 位 `stateToken` 原地复用 `RippleDrawable`，避免列表滑动频繁创建背景对象。
  3. **3 种信纸书写底纹**：`LinedEditText` + `PaperPatternHelper` 支持纯净无纹、极细横线与 `BitmapShader` 平铺点阵底纹即时切换并持久化。
  4. **现代全面屏适配**：编辑器改用自定义顶栏与底部三态互斥面板；`UiInsetsHelper` 统一处理刘海屏（`shortEdges`）、底部手势条与软键盘（IME）动态高度避让，并配 `values-sw600dp` 平板宽度适配。

#### 核心代码与解释（`CardColorHelper.java:301-346`）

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
    // ... 根据 isSelected 计算 strokeColor、strokeWidth、rippleColor 与 targetElevation ...
    if (existingTag instanceof Long && existingBg instanceof RippleDrawable) {
        RippleDrawable ripple = (RippleDrawable) existingBg;
        if (ripple.getNumberOfLayers() > 0 && ripple.getDrawable(0) instanceof GradientDrawable) {
            GradientDrawable contentDrawable = (GradientDrawable) ripple.getDrawable(0);
            contentDrawable.setColor(theme.fillColor);
            contentDrawable.setStroke(strokeWidth, strokeColor);
            ripple.setColor(ColorStateList.valueOf(rippleColor));
            cardContainer.setTag(R.id.card_container, Long.valueOf(stateToken));
            return;
        }
    }
    // 首次绑定时新建 GradientDrawable + RippleDrawable 并写入 stateToken ...
}
```

> **代码说明**：将卡片色值与多选态编码为 64 位 `stateToken` 缓存在 View Tag 中；滚动复用时令牌不变直接跳过重绘，变化时仅原地刷新描边与水波纹颜色。

#### 运行页面截图

| 6 色纸感卡片主列表 | 编辑页「外观」面板（6 色信纸 + 3 种底纹） |
| :---: | :---: |
| <img src="docs/screenshots/01-list-timestamp-and-month.png" width="290" alt="6色纸感卡片主列表" /> | <img src="docs/screenshots/03-ui-paper-theme-and-pattern.png" width="290" alt="编辑页6色信纸与3种书写底纹面板" /> |

---

### 3.2 笔记本分类抽屉与结构化多标签筛选

- **改动文件**：`widget/NotebookHubDialog.java`、`widget/CategoryPickerDialog.java`、`util/TagHelper.java`、`NotesList.java`、`NoteEditor.java`、`notes_list.xml`、`noteslist_item.xml`、`note_editor.xml`
- **实现逻辑**：
  1. **分类与标签双维数据**：Schema v3 引入 `category`（单归属笔记本分类），v6 引入 `tags`（英文逗号分隔的结构化多标签）。
  2. **手写纯原生侧滑抽屉**：不依赖 AndroidX `DrawerLayout`，基于全屏透明 `Dialog` + `ValueAnimator` + `VelocityTracker` 实现跟手滑动的「笔记分类」抽屉，实时统计各分类、未分类、已归档与最近删除篇数，支持新建与长按删除。
  3. **顶栏分类胶囊 + `#` 标签浮层解耦**：顶栏中间为横向分类胶囊，右侧固定 `#` 按钮弹出 `PopupWindow` 仅展示当前分类下存在的标签。
  4. **逗号边界精确匹配**：`TagHelper` 在 SQL 两侧拼接逗号 `',' || tags || ','` 并转义 `%`、`_`、`\`，彻底避免筛选 `#实验` 时误命中 `#实验报告`。

#### 核心代码与解释（`TagHelper.java:151-178`）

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

> **代码说明**：将 CSV 存储的 `tags` 列在查询表达式中动态包裹首尾逗号并转义通配符，保证单表多标签检索既轻量又无前缀误命中。

#### 运行页面截图

| 左侧滑出「笔记分类」抽屉 | 顶栏分类胶囊与 `#` 标签筛选浮层 | 编辑页「选择分类」弹窗 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/04-notebook-drawer.png" width="230" alt="左侧滑出笔记分类抽屉" /> | <img src="docs/screenshots/05-tag-filter-popup.png" width="230" alt="顶栏分类胶囊与右侧标签筛选浮层" /> | <img src="docs/screenshots/11-editor-category-picker.png" width="230" alt="编辑页选择分类弹窗" /> |

---

### 3.3 所见即所得富文本排版、待办清单与撤销重做

- **改动文件**：`util/RichTextSpanHelper.java`、`util/TodoHelper.java`、`util/EditorUndoManager.java`、`NoteEditor.java`、`NotesList.java`、`note_editor.xml`、`noteslist_item.xml`
- **实现逻辑**：
  1. **纯文本正文 + `style_spans` JSON 解耦**：实现 11 种自定义 Span（行内粗体/斜体/下划线/删除线/暖黄高亮；段落 H1~H3/引用左竖线/居中/右对齐）。保存时 `note` 列保持纯净文本不污染搜索，样式区间序列化存入 `style_spans` 列，并严格跳过输入法 `SPAN_COMPOSING` 避免打断中文拼音组合。
  2. **光标与格式面板双向同步**：重写 `onSelectionChanged()` 实时同步格式按钮激活态；打开格式面板时临时抑制软键盘自动弹出，方便点选正文排版。
  3. **图文混排待办清单**：`TodoHelper` 支持行首点按 `☐`/`☑` 原位切换完成态并局部加删除线，回车自动续行、空前缀回车退出列表，主列表自动统计 `☑ 2/3` 进度徽章。
  4. **50 步防抖撤销/重做**：`EditorUndoManager` 以 600ms 懒捕获合并连续打字，格式或待办切换立即入栈。

#### 核心代码与解释（`RichTextSpanHelper.java:471-497`、`TodoHelper.java:453-464`）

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

> **代码说明**：反序列化时对每个区间的起止索引做 `[0, len]` 安全钳位防越界崩溃；行首触控命中 2 字符热区即原地切换复选框状态并刷新局部删除线。

#### 运行页面截图

| WYSIWYG 富文本、待办清单与底部「格式」面板 | 编辑器信纸横线底纹与底部外观面板 |
| :---: | :---: |
| <img src="docs/screenshots/06-editor-richtext-and-todo.png" width="290" alt="所见即所得富文本排版、待办清单与底部格式面板" /> | <img src="docs/screenshots/03-ui-paper-theme-and-pattern.png" width="290" alt="编辑器信纸底纹与外观面板" /> |

---

### 3.4 三态回收站、置顶分组、批量操作坞与多维排序

- **改动文件**：`NotesList.java`、`NoteEditor.java`、`widget/BatchActionBarView.java`、`notes_list.xml`、`noteslist_item.xml`、`list_options_menu.xml`、`list_context_menu.xml`
- **实现逻辑**：
  1. **三态工作区与只读回收站**：`status` 列区分活跃（`0`）、已归档（`1`）、最近删除（`2`）。常规删除仅软删除至回收站并自动取消置顶；回收站内打开笔记进入只读保护模式，支持单条恢复或一键清空。
  2. **焦点安全一键置顶**：卡片右侧 48dp 图钉显式声明 `android:focusable="false"`，既能独立点击置顶又不抢占整卡点击事件；活跃列表按 `is_pinned DESC` 自动聚合「置顶笔记」分组。
  3. **悬浮胶囊批量操作坞**：长按卡片或菜单进入多选模式，底部弹出 `BatchActionBarView`（显示已选数），支持全选/反选、批量归档或恢复、批量换色与批量删除。
  4. **4 维排序**：支持修改时间、创建时间、中文标题（`Collator`）与卡片配色分组（自动生成 `● 护眼绿` 等彩色分组头）。

#### 核心代码与解释（`NotesList.java:1854-1880`）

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
updateInsights();
```

> **代码说明**：根据当前工作区自动复用同一批量按钮完成“归档”或“恢复”状态机流转，归档时同步清除置顶标记，并在操作结束后统一刷新分类计数与列表。

#### 运行页面截图

| 置顶分组与底部胶囊批量操作坞 | 「最近删除」回收站工作区 | 4 维排序之按卡片配色分组头 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/07-batch-action-and-pinned.png" width="230" alt="置顶笔记分组与底部批量操作坞" /> | <img src="docs/screenshots/08-recycle-bin-workspace.png" width="230" alt="最近删除回收站工作区" /> | <img src="docs/screenshots/12-sort-by-color-grouping.png" width="230" alt="按卡片配色分组排序" /> |

---

### 3.5 进阶扩展：记录热力图、离屏长图分享、随机漫步与 JSON 备份

| 扩展功能 | 核心文件 | 实现逻辑与最终效果 |
| :--- | :--- | :--- |
| **数据统计与 16×7 热力图** | `NoteStatsHelper.java`、`HeatmapView.java`、`InsightsHeatmapDialog.java` | 统计累计笔记、累计字数、连续记录天数（Streak）与待办完成率；`HeatmapView` 预分配画笔（`onDraw` 零分配）绘制 112 天翡翠绿热力矩阵，支持点击日期格反筛当天笔记。 |
| **720px 离屏长图零依赖分享** | `NoteCardRenderer.java`、`NoteShareHelper.java`、`NotePadProvider.java` | 基于 `Bitmap + Canvas + StaticLayout` 离屏绘制 720px 高清长图（含 8000px 截断与 `RGB_565` OOM 降级）；重写 `NotePadProvider.openFile()` 提供只读 PNG 流，零 `FileProvider` 跨进程分享。 |
| **随机漫步历史回顾** | `RandomWalkDialog.java`、`NotesList.java` | 从活跃/归档库（排除回收站并避开上一篇）随机抽卡，还原色卡与富文本 Span 并展示“N 天前”，支持「换一篇」与「立即编辑」。 |
| **本地 JSON 幂等备份恢复** | `BackupRestoreHelper.java`、`NotesList.java` | 基于系统 `org.json` 导出全库 11 列至 `notepad_backup.json`；恢复时兼容 v4/v5 旧格式，按 `created + title` 联合键实现不清空现有笔记的无损幂等合并。 |

#### 核心代码与解释：零 `FileProvider` 跨进程长图分享（`NotePadProvider.java:677-698`）

```java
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
```

> **代码说明**：在零 AndroidX 依赖且 `targetSdk 36` 禁止 `file://` URI 的约束下，通过 `NotePadProvider.openFile()` 暴露 `content://com.google.provider.NotePad/share_image/<id>` 只读流，并用 `Long.parseLong()` 阻断路径穿越风险。

#### 运行页面截图

| 数据统计与 16×7 记录热力图 | 随机漫步历史笔记抽卡回顾 |
| :---: | :---: |
| <img src="docs/screenshots/09-insights-heatmap.png" width="290" alt="数据统计与16x7记录热力图弹窗" /> | <img src="docs/screenshots/13-random-walk-review.png" width="290" alt="随机漫步历史笔记抽卡回顾弹窗" /> |

| 多渠道分享（长图 / 纯文本 / 剪贴板） | 本地 JSON 全量备份与幂等合并恢复 |
| :---: | :---: |
| <img src="docs/screenshots/14-share-and-long-image.png" width="290" alt="便签长图与纯文本多渠道分享弹窗" /> | <img src="docs/screenshots/15-backup-and-restore.png" width="290" alt="本地JSON全量备份与合并恢复弹窗" /> |

---

## 四、原版 NotePad 源码分析与系统架构

### 4.1 原版 NotePad 源码分析与改造对照

课程原版工程由 `NotePad.java`（契约类）、`NotePadProvider.java`（SQLite v2 数据提供者）、`NotesList.java`（单行标题 `ListActivity`）和 `NoteEditor.java`（纯文本 `LinedEditText` 编辑器）等 6 个类组成。本项目保留并延续了其经典的 **`ContentProvider + SQLiteOpenHelper` 数据共享契约、`ListActivity + SimpleCursorAdapter` 原生游标机制、退出自动保存以及外部 Intent 调用协议**，并针对原版 6 大痛点完成重构：

| 原版痛点 | 原版实现 | 本项目改造方案 |
| :--- | :--- | :--- |
| **1. 列表信息匮乏** | 单行 `TextView` 只查只显 `title` | 扩展 10 列投影 + `NoteViewHolder` 纸感卡片，呈现时间、中文月份头、摘要、分类、待办进度、`#标签` 与置顶图钉 |
| **2. 无搜索能力** | 无搜索菜单与过滤逻辑 | 原生 `SearchView` + 200ms 防抖 + 参数化三字段检索 + 暖黄加粗高亮 |
| **3. 升级数据库即清库** | `onUpgrade()` 直接 `DROP TABLE` | 按 `oldVersion < 3/4/5/6` 逐级 `ALTER TABLE ADD COLUMN`，100% 保留历史数据 |
| **4. 物理删除不可找回** | 点击删除直接 `DELETE` | 引入 `status` 三态空间（活跃/归档/最近删除）与只读回收站保护 |
| **5. 编辑器无格式与撤销** | 裸纯文本，改标题需跳弹窗 | 内联标题+正文同屏编辑，新增 11 种 WYSIWYG 富文本、待办清单与 50 步撤销重做 |
| **6. 旧版黑底与全面屏遮挡** | Android 2.3/4.0 黑底 Holo | 浅色暖纸视觉体系 + 6 套色卡 + 3 种底纹 + `UiInsetsHelper` Edge-to-Edge 避让 |

### 4.2 数据库表结构与平滑升级方案

数据库 `note_pad.db` 从原版 Schema v2（5 列）逐级平滑迁移至 **Schema v6（11 列）**：

| 列名 | SQLite 类型 | 默认值 | 引入版本 | 字段说明 |
| :--- | :--- | :--- | :--- | :--- |
| `_id` / `title` / `note` / `created` / `modified` | `INTEGER` / `TEXT` | 同原版 | 原版 v2 | 主键、标题、纯文本正文（含 `☐`/`☑`）、创建与修改毫秒时间戳 |
| `category` | `TEXT` | `''` | **v3** | 所属笔记本分类名称（空串为“未分类”） |
| `color` | `INTEGER` | `-1` (`0xFFFFFFFF`) | **v4** | 6 套纸感信纸/卡片 ARGB 整型色值 |
| `is_pinned` | `INTEGER` | `0` | **v4** | 置顶标记：`1` = 已置顶，`0` = 普通 |
| `status` | `INTEGER` | `0` | **v5** | 生命周期：`0` = 活跃，`1` = 已归档，`2` = 最近删除 |
| `tags` | `TEXT` | `''` | **v6** | 结构化多标签（英文逗号分隔，如 `"Android,实验"`） |
| `style_spans` | `TEXT` | `''` | **v6** | WYSIWYG 富文本样式区间 JSON 数组（如 `[{"s":0,"e":6,"t":"H1"}]`） |

### 4.3 模块分层架构与资源清单

代码由原版 6 个类演进为按 `核心组件 + data + util + widget` 分层的 **25 个类**，配套新增 70+ 纯原生 Vector Drawable / Shape XML 资源：

<details>
<summary><strong>展开查看 25 个 Java 类分层目录树（6 个核心类 + 19 个扩展模块类）</strong></summary>

```text
app/src/main/java/com/example/android/notepad/
├── NotePad.java                        # [扩展] 数据契约：Schema v6 11 列常量、3 态状态机、6 套色卡、share_image URI
├── NotePadProvider.java                # [扩展] 数据提供者：SQLite v2→v6 无损迁移、11 列投影、openFile() 只读长图流
├── NotesList.java                      # [重构] 主列表 Activity：时间戳与中文月份头、防抖搜索、分类/标签/日期筛选、批量坞、4 维排序
├── NoteEditor.java                     # [重构] 编辑器 Activity：内联标题+正文、三态底部面板、富文本/待办/底纹/撤销重做/只读回收站
├── TitleEditor.java                    # [维护] 兼容保留标题编辑弹窗，补充修改时间戳同步与浅色主题
├── NotesLiveFolder.java                # [维护] 兼容保留动态文件夹组件
├── data/                               # [新增] 数据统计与备份层（2 个类）
│   ├── NoteStatsHelper.java            # 112 天（16×7）热力图分桶、Streak 连续天数、字数与待办完成率
│   └── BackupRestoreHelper.java        # Schema v6 JSON 本地导出、按 created+title 幂等合并恢复（兼容 v4/v5）
├── util/                               # [新增] 渲染、富文本与交互工具层（11 个类）
│   ├── CardColorHelper.java            # 6 套纸感色卡、4dp 强调色条、RippleDrawable 状态令牌原地复用、色卡选择弹窗
│   ├── PaperPatternHelper.java         # 3 种书写底纹（无纹/横线/点阵）偏好持久化
│   ├── PaperDialogHelper.java          # 全局 AlertDialog 圆角白底卡片化与语义化按钮着色
│   ├── RichTextSpanHelper.java         # 11 种 WYSIWYG 自定义 Span、style_spans JSON 序列化、输入法 Span 隔离
│   ├── TodoHelper.java                 # 待办复选框行首切换、局部删除线、回车续行与进度统计
│   ├── EditorUndoManager.java          # 50 步双栈撤销/重做（600ms 懒捕获防抖 + 格式操作即时入栈）
│   ├── SearchHighlightHelper.java      # 大小写不敏感匹配与暖黄底色（#FFF4D9）+ 深色粗体高亮
│   ├── TagHelper.java                  # CSV 多标签归一化、SQLite 精确逗号边界子句与通配符转义
│   ├── NoteCardRenderer.java           # 720px 离屏长图渲染（含 8000px 截断与 RGB_565 OOM 降级）
│   ├── NoteShareHelper.java            # 多渠道分享调度（分享长图 / 分享纯文本 / 复制剪贴板）
│   └── UiInsetsHelper.java             # 全面屏 Edge-to-Edge、刘海安全区、手势导航条与软键盘（IME）动态避让
└── widget/                             # [新增] 纯原生自定义 View 与弹窗组件层（6 个类）
    ├── NotebookHubDialog.java          # 全屏透明 Dialog + ValueAnimator + VelocityTracker 左侧跟手分类抽屉
    ├── CategoryPickerDialog.java       # 编辑页分类选择弹窗（未分类 + 5 个预设分类 + 自定义新建）
    ├── BatchActionBarView.java         # 底部悬浮胶囊批量操作坞（全选、批量归档/恢复、批量换色、批量删除）
    ├── HeatmapView.java                # 纯 Canvas 零 GC 绘制 16×7 翡翠绿热力图（支持坐标反算点击选日）
    ├── InsightsHeatmapDialog.java      # 数据统计与热力图看板弹窗（点击日期反筛当天笔记）
    └── RandomWalkDialog.java           # 历史笔记随机抽卡回顾弹窗（还原色卡与富文本、支持换一篇与立即编辑）
```

</details>

<details>
<summary><strong>展开查看布局与视觉资源改造清单</strong></summary>

- **布局文件（`app/src/main/res/layout/`）**：
  - 新增 `notes_list.xml`（顶栏分类抽屉按钮 + 横向分类胶囊 + `#` 标签浮层按钮 / 工作区状态横幅、单日筛选提示条、6 场景动态空状态、FAB 与 `BatchActionBarView`）。
  - 重构 `noteslist_item.xml`（动态分组头、左侧 4dp 强调色条、多选框、标题、2 行摘要、底部时间/分类/状态/待办进度元信息行、`#标签` 徽章行与非抢焦点置顶图钉）。
  - 重构 `note_editor.xml`（自定义顶栏、无框元信息行、横向多标签栏、内联标题与正文编辑区、底部三态互斥操作区）。
- **菜单与资源（`menu/`、`drawable/`、`values/`）**：重构 3 个菜单 XML，新增 70+ 纯原生 Vector Drawable / Shape XML、`mipmap-anydpi-v26` 自适应图标、`values-v28/styles.xml`（刘海屏）与 `values-sw600dp/dimens.xml`（平板宽度适配）。

</details>

---

## 五、运行方法与自动化测试记录

### 5.1 直接安装体验（推荐评审快速验证）

仓库已内置最新编译的纯原生 Debug 安装包 [`docs/NotePad-debug.apk`](docs/NotePad-debug.apk)（约 **365 KB**，支持 Android 6.0+ / API 23+），无需配置本地 SDK 即可直接安装体验：

```powershell
# 下载仓库后直接通过 adb 安装到真机或模拟器
adb install -r docs/NotePad-debug.apk
```

### 5.2 Android Studio 与命令行构建、测试

1. **Android Studio**：`File → Open` 选择项目根目录 `NotePad`，确认 `local.properties` 中 `sdk.dir` 指向本机 Android SDK，点击 **Run (`Shift + F10`)** 即可运行。
2. **命令行质量门禁与自动化测试**：

```powershell
# 1. 离线全量门禁（编译 Debug APK + 编译 AndroidTest 源码 + Lint 静态检查）
.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug

# 2. 安装 Debug 包到已连接设备/模拟器
.\gradlew.bat installDebug

# 3. 运行全量 JUnit 3 仪器自动化测试（4 个测试类，共 4,859 行测试代码）
.\gradlew.bat connectedDebugAndroidTest
```

### 5.3 功能与自动化测试验证记录

- **验证环境**：Android 16（API 36）`Pixel_8` 模拟器 + `app/src/androidTest/` 下 4 个 JUnit 3 测试类（`NotePadProviderTest`、`NotePadActivityTest`、`NoteEditorTest`、`TitleEditorTest`，共计 **4,859 行**，含中文月份分组头回归测试 `testMonthHeaderUsesChineseFormat`）。
- **验证结论**：离线构建、AndroidTest 编译、`lintDebug`（0 error）以及 **15 / 15 核心场景实机用例与全量仪器测试全部通过**。

<details>
<summary><strong>展开查看 15 项完整功能测试验证明细表</strong></summary>

| 编号 | 测试模块 | 操作步骤 / 测试用例 | 预期结果 | 结果 |
| :---: | :--- | :--- | :--- | :---: |
| 1 | **时间戳与中文月份分组** | 新建并修改不同月份的笔记，返回主列表观察 | 卡片左下角显示 `yyyy.MM.dd HH:mm` 修改时间，跨月稳定显示 `2026年11月`、`2026年10月` 中文分组头 | ✅ 通过 |
| 2 | **标题/正文/标签搜索** | 点击顶栏搜索图标输入 `Android` | 200ms 防抖过滤，同时匹配标题、正文和标签，命中词呈现暖黄底色+粗体高亮 | ✅ 通过 |
| 3 | **搜索无结果与还原** | 输入不存在的词 `NotFoundXYZ`，随后清空/关闭 | 无结果时切换“未找到匹配的笔记”空状态；清空后无损恢复全量列表 | ✅ 通过 |
| 4 | **6 色信纸与 3 种底纹** | 在编辑页底部「外观」面板切换配色与横线/点阵底纹 | 编辑页背景与底纹即时切换，返回列表后卡片底色与 4dp 强调色条同步更新 | ✅ 通过 |
| 5 | **侧滑分类抽屉管理** | 点击左上角分类按钮滑出抽屉，新建/切换或长按删除分类 | 抽屉跟手滑出并显示各分类实时篇数，切换后顶栏胶囊与列表同步过滤 | ✅ 通过 |
| 6 | **结构化多标签精确筛选** | 为笔记添加 `#Android` `#实验`，点击右上角 `#` 筛选 | 逗号边界 SQL 精确命中目标标签，不误命中前缀相似词 | ✅ 通过 |
| 7 | **WYSIWYG 富文本持久化** | 在编辑页设置标题、加粗、暖黄高亮、引用块后退出重进 | `note` 列保持纯文本，`style_spans` JSON 准确还原全部 11 种样式 | ✅ 通过 |
| 8 | **待办清单点按与续行** | 点按正文 `☐` 复选框，并在待办行末尾按回车 | 原位切换 `☑` 并叠加局部删除线；回车自动续接 `☐ `，列表显示 `☑ 2/3` 徽章 | ✅ 通过 |
| 9 | **50 步防抖撤销与重做** | 连续输入文字并切换格式，依次点击顶栏撤销/重做 | 文本与富文本 Span 状态精准回退与重放，按钮可用态实时同步 | ✅ 通过 |
| 10 | **一键置顶与 4 维排序** | 点击卡片图钉；菜单切换修改时间/创建时间/标题/配色排序 | 置顶卡片固定于顶部「置顶笔记」；按配色排序自动生成彩色分组头 | ✅ 通过 |
| 11 | **软删除与只读回收站** | 删除笔记后进入「最近删除」，点开笔记并执行恢复 | 删除仅置 `status=2`；回收站内只读保护，恢复后回到原活跃分类 | ✅ 通过 |
| 12 | **底部胶囊批量操作坞** | 长按卡片勾选多项，测试批量换色、批量归档与批量删除 | 底部弹出 `BatchActionBarView` 实时显示已选数，一次性更新并刷新列表 | ✅ 通过 |
| 13 | **记录热力图与按日反筛** | 打开菜单「数据统计与热力图」，点选绿色日期格筛选 | 准确显示 4 维统计指标与 16×7 矩阵，反筛后仅展示当日笔记 | ✅ 通过 |
| 14 | **离屏长图与 JSON 备份** | 测试长图分享、随机漫步抽卡、JSON 备份与合并恢复 | `NotePadProvider#openFile` 正常输出 PNG 流；JSON 恢复按 `created+title` 无损合并 | ✅ 通过 |
| 15 | **数据库 v2→v6 无损迁移** | 运行 `NotePadProviderTest` 模拟 v2~v5 旧库升级至 v6 | `ALTER TABLE` 增量补齐新列，历史记录与默认值 100% 保留，零数据丢失 | ✅ 通过 |

</details>

---

## 六、说明与边界

1. **纯原生 Platform SDK 约束**：全程仅使用 Android Platform SDK 原生 API（`Activity`、`ListView`、`SimpleCursorAdapter`、`ContentProvider`、`SQLiteOpenHelper`、`Canvas`、`org.json`），未引入 AndroidX、AppCompat、Material 3、RecyclerView 或 Room。
2. **统一浅色暖纸主题**：全应用围绕护眼浅色暖纸视觉体系深度打磨，未配置 `values-night` 深色模式，亦未打包外部 `.ttf` 字体文件（因此 APK 仅约 365 KB）。
3. **本地存储与备份边界**：数据保存在应用私有 SQLite `note_pad.db` 中，JSON 备份默认读写应用私有目录 `notepad_backup.json`（免敏感存储权限）；卸载前可先导出备份。
4. **截图采集环境**：`docs/screenshots/` 下 15 张截图均采集自 Android 16（API 36）`Pixel_8` 模拟器，列表时间戳与中文月份分组头按模拟器本地时区格式化呈现。
5. **功能范围边界**：本项目聚焦文本知识记录、富文本排版、待办清单、分类标签、生命周期保护与数据统计分享，未涉及语音识别、OCR 扫描或音视频附件。

---

## 七、参考资料

- 课程原版 NotePad 源码仓库：<https://github.com/fjnu-cse/NotePad>
- NotePad 源码分析：<https://blog.csdn.net/llfjfz/article/details/67638499>
- Android 官方文档 —— 数据存储概览：<https://developer.android.google.cn/guide/topics/data/data-storage>
- Android 官方文档 —— 使用 SQLite 保存数据：<https://developer.android.google.cn/training/data-storage/sqlite>
- Android 官方文档 —— ContentProvider 基础：<https://developer.android.google.cn/guide/topics/providers/content-provider-basics>
