# NotePad · 纯原生 Android SDK 纸感记事本

《移动软件开发》期中实验项目——基于课程 AOSP `NotePad` 示例（`ContentProvider + SQLite`，基线 `9279eab`）重构与扩展。全程坚持 **100% 纯原生 Android Platform SDK（零 AndroidX、零 Material、零第三方库）**，以约 **365 KB** 包体落地 **2 项必做基本功能 + 8 项扩展功能**。

| 关键信息 | 说明 |
| :--- | :--- |
| **直接体验 APK** | [`docs/NotePad-debug.apk`](docs/NotePad-debug.apk)（约 365 KB，支持 Android 6.0+，免配环境安装） |
| **构建与兼容版本** | Java（全量中文注释）｜AGP 8.13.2 / Gradle 8.13 / JDK 21｜`compileSdk 37` / `minSdk 23` / `targetSdk 36` |
| **数据与测试** | SQLite `note_pad.db` Schema v2（5 列）→ **v6（11 列）**无损升级｜4 个 JUnit 3 `androidTest` 类（4,859 行） |
| **详细架构文档** | [`docs/需求分析与系统架构设计书.md`](docs/需求分析与系统架构设计书.md) |

---

## 一、实验要求与完成对照

| 评分项 | 要求 | 完成情况与核心落点 |
| :--- | :--- | :--- |
| **基本 1：时间戳（5 分）** | 列表显示每条笔记时间戳 | ✅ 卡片左下角展示 `yyyy.MM.dd HH:mm` 修改时间 + 跨月中文分组头（`2026年11月`），编辑/改标题同步刷新 |
| **基本 2：内容搜索（5 分）** | 按标题与内容查询笔记 | ✅ 原生 `SearchView` + 200ms 防抖 + 参数化三字段（标题/正文/标签）检索 + 暖黄加粗高亮 + 专属空态 |
| **扩展功能（8 分，≥2 项）** | 实用扩展功能 | ✅ 实际完成 **8 项**：① 暖纸 UI/6 色信纸/3 种底纹与全面屏适配 ② 纯原生跟手侧滑分类抽屉与 `#` 多标签 ③ WYSIWYG 富文本（11 种 Span）与 50 步撤销重做 ④ 图文混排待办与进度徽章 ⑤ 三态回收站与底部批量坞 ⑥ 一键置顶与 4 维排序 ⑦ 数据统计与 16×7 热力图 ⑧ 零 `FileProvider` 长图分享、随机漫步与 JSON 备份 |
| **README 文档（2 分）** | 完整图文与技术说明 | ✅ 覆盖 15 张无重复实机截图、5 段源码原貌摘录、数据库演进与一键构建验证 |

---

## 二、基本功能（10 分）

### 2.1 笔记列表显示时间戳与中文月份分组（5 分）

- **实现要点**：扩展 `NotesList.PROJECTION`（共 **9 列**）纳入 `COLUMN_NAME_MODIFICATION_DATE`（索引 `3`），在 `NoteEditor.updateNote()` 与 `TitleEditor` 保存时写入 `System.currentTimeMillis()`。适配器预分配 `SimpleDateFormat("yyyy.MM.dd HH:mm")`、`SimpleDateFormat("yyyy年M月")` 与复用 `Date` 实例避免滚动 GC；按修改时间排序时，在 `try...finally` 保护下回看上一条游标，于置顶区边界与跨月处动态展示中文月份分组头。
- **核心代码（`NotesList` 列表适配器 `bindView`）**：

```java
long modified = cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
reusableDate.setTime(modified);
String currentMonth = monthFormat.format(reusableDate);
// ...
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
        } else {
            showHeader = true;
            headerText = currentMonth;
        }
    } finally {
        cursor.moveToPosition(position);
    }
}
```

<p align="center">
  <img src="docs/screenshots/01-list-timestamp-and-month.png" width="280" alt="笔记列表时间戳、中文月份分组与6色纸感卡片" />
</p>

### 2.2 标题与内容搜索及关键词高亮（5 分）

- **实现要点**：`list_options_menu.xml` 接入原生 `SearchView`，输入变更走 `Handler` **200ms 防抖**（清空/提交即时触发）；`NotesList#performQuery()` 通过 `?` 参数化构造 `(title LIKE ? OR note LIKE ? OR tags LIKE ?)`，与工作区、分类、标签条件 `AND` 组合防 SQL 注入；`SearchHighlightHelper#highlight()` 仅在命中时懒分配 `SpannableString` 渲染暖黄底色（`#FFF4D9`）加粗高亮，无匹配时切换专属空状态视图。
- **核心代码（`SearchHighlightHelper#highlight()`）**：

```java
// 延迟创建 SpannableString，仅在至少命中一次匹配时才分配富文本对象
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

| 标题/正文/标签联合搜索（暖黄加粗高亮） | 搜索无匹配结果（专属空状态） |
| :---: | :---: |
| <img src="docs/screenshots/02-search-highlight.png" width="260" alt="笔记搜索与暖黄高亮" /> | <img src="docs/screenshots/10-search-empty-state.png" width="260" alt="搜索无匹配结果空状态" /> |

---

## 三、扩展功能（8 分，实际完成 8 项）

### 3.1 UI 暖纸美化、6 色信纸底纹与全面屏适配

- **浅色暖纸体系与色卡复用**：基于 `Theme.Material.Light` 构建柔灰底板（`#F7F7F8`）、70+ 矢量图标与统一圆角弹窗 `PaperDialogHelper`；`CardColorHelper` 提供 6 套低饱和色卡（含 4dp 左侧色条），通过 64 位 `stateToken` 缓存在 View Tag 中原地复用 `RippleDrawable`。
- **3 种书写底纹与屏幕避让**：`LinedEditText` + `PaperPatternHelper` 支持无纹、极细横线与 `BitmapShader` 瓦片点阵底纹；`UiInsetsHelper` 统一处理刘海屏（`shortEdges`）、API 35+ Edge-to-Edge 与软键盘动态避让，配 `values-sw600dp` 平板适配。

<p align="center">
  <img src="docs/screenshots/03-ui-paper-theme-and-pattern.png" width="280" alt="编辑页6色信纸与3种书写底纹面板" />
</p>

### 3.2 笔记本分类抽屉与结构化多标签筛选

- **手写纯原生侧滑抽屉**：不依赖 `DrawerLayout`，`NotebookHubDialog` 用全屏透明 `Dialog + ValueAnimator + VelocityTracker` 实现左侧跟手滑动抽屉，实时统计分类/归档/回收站篇数，支持新建与长按删除。
- **解耦 `#` 标签筛选与逗号边界精确匹配**：顶栏分类胶囊与右侧 `#` 浮层解耦；为避免 CSV 存储的 `tags` 列在筛选 `#实验` 时误命中 `#实验报告`，`TagHelper` 在两侧拼逗号并显式转义 `%`、`_`、`\`：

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

| 纯原生侧滑「笔记分类」抽屉 | 顶栏分类胶囊与 `#` 标签浮层 | 编辑页「选择分类」弹窗 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/04-notebook-drawer.png" width="220" alt="侧滑笔记分类抽屉" /> | <img src="docs/screenshots/05-tag-filter-popup.png" width="220" alt="标签筛选浮层" /> | <img src="docs/screenshots/11-editor-category-picker.png" width="220" alt="编辑页分类弹窗" /> |

### 3.3 WYSIWYG 富文本排版、待办清单与 50 步撤销重做

- **纯文本 + `style_spans` JSON 解耦**：`RichTextSpanHelper` 实现 11 种自定义 Span（粗/斜/下划线/删除线/暖黄高亮、H1~H3/引用左竖线/居中/右对齐），`note` 列保持纯文本不污染搜索，样式独立存入 `style_spans` 列且隔离输入法 `SPAN_COMPOSING`；光标移动实时同步格式栏激活态。
- **待办清单与撤销重做**：`TodoHelper` 支持行首点按 `☐`/`☑` 原位切换与局部删除线、回车自动续行/空行退出，主列表展示 `☑ 2/3` 进度徽章；`EditorUndoManager` 提供 600ms 防抖懒捕获 50 步双栈撤销/重做。
- **核心代码（`RichTextSpanHelper#applySpans()`）**：

```java
try {
    JSONArray array = new JSONArray(json);
    for (int i = 0; i < array.length(); i++) {
        JSONObject obj = array.optJSONObject(i);
        if (obj == null) {
            continue;
        }
        int rawStart = obj.optInt("s", -1);
        int rawEnd = obj.optInt("e", -1);
        String type = obj.optString("t", "");
        int start = Math.max(0, Math.min(rawStart, len));
        int end = Math.max(0, Math.min(rawEnd, len));
        if (start >= end) {
            continue;
        }
        Object span = createSpanForType(type);
        if (span == null) {
            continue;
        }
        // 块级段落样式与对齐样式一律采用两端排他（严禁 SPAN_PARAGRAPH，避免边界崩溃与回车延伸），
        // 行内样式采用右闭合（允许光标在末尾继续输入）
        int flags = isBlockSpanType(type)
                ? Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                : Spanned.SPAN_EXCLUSIVE_INCLUSIVE;
        text.setSpan(span, start, end, flags);
    }
} catch (JSONException e) {
    Log.w(TAG, "Ignoring malformed style_spans JSON", e);
}
```

<p align="center">
  <img src="docs/screenshots/06-editor-richtext-and-todo.png" width="280" alt="WYSIWYG富文本排版、待办清单与底部格式面板" />
</p>

### 3.4 三态回收站、一键置顶、底部批量坞与 4 维排序

- **三态工作区与防误删**：`status` 列区分活跃（`0`）/ 归档（`1`）/ 最近删除（`2`）；软删除自动取消置顶，回收站内强制只读防误改，支持单条恢复或清空。
- **置顶、多选坞与排序**：卡片右侧 48dp 图钉显式声明 `focusable="false"` 避免抢占整卡点击，活跃列表自动聚合「置顶笔记」分组；长按唤出悬浮胶囊 `BatchActionBarView`（全选、批量归档/恢复、换色、删除）；支持按修改时间、创建时间、中文标题（`Collator`）与卡片配色分组 4 维排序。

| 置顶分组与底部胶囊批量坞 | 「最近删除」只读回收站 | 按卡片配色分组排序 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/07-batch-action-and-pinned.png" width="220" alt="置顶分组与底部批量操作坞" /> | <img src="docs/screenshots/08-recycle-bin-workspace.png" width="220" alt="最近删除回收站" /> | <img src="docs/screenshots/12-sort-by-color-grouping.png" width="220" alt="按卡片配色分组排序" /> |

### 3.5 记录热力图、离屏长图分享、随机漫步与 JSON 备份

- **数据统计与 16×7 热力图**：`NoteStatsHelper` 统计篇数、字数、连续记录天数与待办完成率；`HeatmapView` 预分配画笔（`onDraw` 零分配）绘制 112 天翡翠绿矩阵，点击日期格反筛当日笔记。
- **随机漫步 & JSON 幂等备份**：`RandomWalkDialog` 从活跃/归档库随机抽卡还原色卡与富文本；`BackupRestoreHelper` 基于系统 `org.json` 按 `created + title` 联合键无损合并恢复（兼容 v4/v5 旧格式）。
- **零 `FileProvider` 安全长图分享**：`NoteCardRenderer` 离屏绘制 720px 长图（含 8000px 截断与 `RGB_565` OOM 降级）；在 `targetSdk 36` 禁止 `file://` URI 的约束下，重写 `NotePadProvider#openFile()` 暴露只读 PNG 流并以 `Long.parseLong()` 阻断目录穿越：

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

| 统计看板与 16×7 热力图 | 随机漫步抽卡回顾 | 多渠道长图/文本分享 | JSON 备份与幂等恢复 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/09-insights-heatmap.png" width="180" alt="数据统计与热力图" /> | <img src="docs/screenshots/13-random-walk-review.png" width="180" alt="随机漫步抽卡回顾" /> | <img src="docs/screenshots/14-share-and-long-image.png" width="180" alt="便签长图与纯文本分享" /> | <img src="docs/screenshots/15-backup-and-restore.png" width="180" alt="JSON备份与恢复" /> |

---

## 四、系统架构与数据库平滑演进

本项目延续原版 `ContentProvider + SQLite` 共享契约与外部 Intent 协议，完整保留 6 个原始组件兼容性，并将原版 `onUpgrade()` 破坏性的 `DROP TABLE` 改为 `v2 → v6` 逐级 `ALTER TABLE` 无损迁移：

| 列名 | 类型 / 默认值 | 引入版本 | 说明 |
| :--- | :--- | :---: | :--- |
| `_id` / `title` / `note` / `created` / `modified` | `INTEGER` / `TEXT` | 原版 v2 | 主键、标题、纯文本正文（含 `☐`/`☑`）、创建与修改时间戳 |
| `category` | `TEXT` (`''`) | **v3** | 所属笔记本分类（空串为“未分类”） |
| `color` / `is_pinned` | `INTEGER` (`-1` / `0`) | **v4** | 6 套纸感色卡 ARGB 值 / 置顶标记（`1` 置顶） |
| `status` | `INTEGER` (`0`) | **v5** | 生命周期：`0` 活跃、`1` 归档、`2` 最近删除 |
| `tags` / `style_spans` | `TEXT` (`''`) | **v6** | 逗号分隔多标签 / 富文本样式区间 JSON 数组 |

<details>
<summary><strong>展开查看 25 个 Java 类分层目录树（6 核心类 + 19 扩展类）</strong></summary>

```text
app/src/main/java/com/example/android/notepad/
├── NotePad.java / NotePadProvider.java / NotesList.java / NoteEditor.java / TitleEditor.java / NotesLiveFolder.java
├── data/    # NoteStatsHelper, BackupRestoreHelper
├── util/    # CardColorHelper, PaperPatternHelper, PaperDialogHelper, RichTextSpanHelper,
│            # TodoHelper, EditorUndoManager, SearchHighlightHelper, TagHelper,
│            # NoteCardRenderer, NoteShareHelper, UiInsetsHelper
└── widget/  # NotebookHubDialog, CategoryPickerDialog, BatchActionBarView,
             # HeatmapView, InsightsHeatmapDialog, RandomWalkDialog
```

</details>

---

## 五、运行、测试与边界说明

### 5.1 构建与自动化测试

```powershell
# 直接安装预编译 Debug APK（免配 SDK）
adb install -r docs/NotePad-debug.apk

# 离线全量质量门禁（编译 APK + 编译测试源码 + Lint 静态检查）
.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug

# 在已连接设备/模拟器运行全量 JUnit 3 仪器测试（4 个测试类，共 4,859 行）
.\gradlew.bat connectedDebugAndroidTest
```

- **实测验证**：在 Android 16（API 36）`Pixel_8` 模拟器上，离线构建、`lintDebug`（0 error）以及 `NotePadProviderTest` / `NotePadActivityTest` / `NoteEditorTest` / `TitleEditorTest` 全量仪器测试（含 v2→v6 迁移、富文本与 IME 隔离、`openFile()` 防路径穿越及中文月份头回归）全部通过。

### 5.2 设计约束与已知边界

1. **纯原生轻量架构**：全程仅用 Platform SDK（`ListActivity` + `SimpleCursorAdapter` + `ContentProvider`），未引入 AndroidX/RecyclerView/Room；列表查询与小批量更新基于主线程同步执行，契合个人轻量记事本数据量级（且 2.1 节分组头依赖 `try...finally` 保障游标复位）。
2. **检索匹配语义**：2.2 节关键词搜索采用参数化 `LIKE ?` 模糊匹配；3.2 节多标签精确筛选则通过 `TagHelper` 显式转义 `%`、`_`、`\` 并包裹逗号边界。
3. **存储与跨卸载备份边界**：本地备份默认读写应用私有目录 `getFilesDir()/notepad_backup.json`（免存储权限，**卸载应用时会随应用数据一并清除**）；如需跨卸载或跨设备迁移，请使用备份菜单中的 **「复制 JSON 到剪贴板」** 导出并转存至外部。
4. **视觉与功能边界**：专注浅色暖纸阅读体验（未配置 `values-night` 深色模式与外部字体以保持 365 KB 包体），未涉及语音识别、OCR 或音视频附件。

---

## 六、参考资料

- 课程原版 NotePad 源码仓库：<https://github.com/fjnu-cse/NotePad>
- NotePad 源码分析：<https://blog.csdn.net/llfjfz/article/details/67638499>
- Android 官方文档 —— [数据存储](https://developer.android.google.cn/guide/topics/data/data-storage) ｜ [SQLite](https://developer.android.google.cn/training/data-storage/sqlite) ｜ [ContentProvider](https://developer.android.google.cn/guide/topics/providers/content-provider-basics)
