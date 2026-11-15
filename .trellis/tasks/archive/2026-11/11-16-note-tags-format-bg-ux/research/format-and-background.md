# 正文格式（Issue #2）与自定义背景（Issue #4）代码库调研与技术评估报告

> **任务目录**: `.trellis/tasks/11-16-note-tags-format-bg-ux/`  
> **技术基线**: Pure Android Platform SDK (Java), `minSdkVersion 11`, `targetSdkVersion 23`, `compileSdkVersion 23`, 零第三方依赖（`app/build.gradle:5-22`）。

---

## 一、已发现的 `.trellis/spec/` 规范文件清单

- `d:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/backend/index.md`
- `d:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/backend/directory-structure.md`
- `d:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/backend/database-guidelines.md`
- `d:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/backend/error-handling.md`
- `d:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/backend/logging-guidelines.md`
- `d:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/backend/quality-guidelines.md`
- `d:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/guides/index.md`
- `d:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/guides/code-reuse-thinking-guide.md`
- `d:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/guides/cross-layer-thinking-guide.md`

---

## 二、Issue #2：正文格式过少（Formatting）深度调研

### 2.1 现有正文加载、渲染、横线绘制与保存链路

1. **数据库与契约层**：
   - `NotePad.Notes.COLUMN_NAME_NOTE`（列名 `"note"`，类型 `TEXT`）定义于 `app/src/main/java/com/example/android/notepad/NotePad.java:151`，建表与映射位于 `NotePadProvider.java:155, 224`，`insert()` 缺省填充 `""`（`NotePadProvider.java:580-582`）。
2. **编辑器加载与横线绘制（`NoteEditor` + `LinedEditText`）**：
   - 布局 `app/src/main/res/layout/note_editor.xml:182-196` 使用自定义 `com.example.android.notepad.NoteEditor$LinedEditText`（`textSize="17sp"`, `lineSpacingExtra="4dp"`, `textColor="#334155"`, `background="@android:color/transparent"`）。
   - `LinedEditText.onDraw(Canvas)`（`NoteEditor.java:159-184`）通过 `getLineCount()` 与 `getLineBounds(i, r)` 在每个文本行的 `baseline + 1` 处绘制浅灰横线（`mPaint.setColor(0x2594A3B8)`）。
   - `onResume()`（`NoteEditor.java:613-618`）从 `mCursor` 读取 `COLUMN_NAME_NOTE` 纯文本并调用 `mText.setTextKeepState(note)`，随后立即调用 `applyTodoCompletedSpans(mText.getText())` 为 `☑` 行动态附加视觉 Span。
3. **现有轻量格式化能力（快捷栏 + `TodoHelper`）**：
   - 编辑器顶部已有横向快捷栏 `editor_quick_bar`（`note_editor.xml:81-173`），包含 5 个纯文本插入/切换按钮：
     - `btn_todo_toggle`（`☐ 待办`）：调用 `TodoHelper.toggleCurrentLineTodo(mText)`（`NoteEditor.java:372-383`、`TodoHelper.java:67-98`），在行首插入/切换 `"☐ "`（`\u2610 `）或 `"☑ "`（`\u2611 `）。
     - `btn_quick_tag`（`# 标签`）：在光标处插入 `" #"` 或 `"#"`（`NoteEditor.java:417-429`）。
     - `btn_quick_time`（`🕒 时间`）：在光标处插入 `yyyy.MM.dd HH:mm` 字符串（`NoteEditor.java:431-441`）。
     - `btn_quick_divider`（`── 分割线`）：在光标处插入 `"\n──────────\n"`（`NoteEditor.java:443-452`）。
     - `btn_quick_image`（`🖼 长图`）：调用 `shareNoteAsImage()` 生成长图分享（`NoteEditor.java:454-463`）。
   - `TextWatcher`（`NoteEditor.java:319-350`）在用户输入换行符 `\n` 时触发 `TodoHelper.handleTodoAutoContinuationOnNewline()`（`TodoHelper.java:137-160`）实现待办续行/空待办退出，并在每次文本变化后调用 `TodoHelper.applyTodoCompletedSpans(s)`（`TodoHelper.java:166-197`）动态刷新 `StrikethroughSpan` + `ForegroundColorSpan(0xFF94A3B8)`。
   - **关键耦合点**：`TodoHelper.applyTodoCompletedSpans()`（`TodoHelper.java:170-179`）在重绘前会**无差别清除全文所有 `StrikethroughSpan` 和 `ForegroundColorSpan`**。若后续引入用户手动设置的删除线或文字前景色 Span，必须修改此逻辑（例如使用自定义标记子类或保留非 Todo 范围的 Span）。
4. **保存与全链路消费方（`COLUMN_NAME_NOTE`）**：
   - **保存**：`NoteEditor.updateNote()`（`NoteEditor.java:1061-1108`）直接通过 `mText.getText().toString()` 丢弃所有 Span，将纯文本写入 `COLUMN_NAME_NOTE`（`NoteEditor.java:1100`），并从纯文本剥离 `☐ `/`☑ ` 后截取前 30 字符自动生成无标题笔记的标题（`NoteEditor.java:1080-1096`）。
   - **列表预览与搜索**：`NotesList.java:406-417` 将 `rawNote` 用 `replaceAll("[\\r\\n]+", " ").trim()` 压缩后经 `SearchHighlightHelper.highlight()`（`SearchHighlightHelper.java:40-74`）显示在 2 行预览 `text_content`（`noteslist_item.xml:98-107`）中；搜索过滤直接对 `COLUMN_NAME_NOTE` 执行 SQL `LIKE ?`（`NotesList.java:797-803`）。
   - **长图渲染与分享**：`NoteCardRenderer.formatBodySpannable()`（`NoteCardRenderer.java:225-245`）解析纯文本中的 `☑` 行并附加 `StrikethroughSpan` 后用 `StaticLayout` 绘制到 `Bitmap`；`NoteShareHelper.sharePlainText()` 与复制剪贴板（`NoteShareHelper.java:45-66, 117-129`）直接拼接 `content`。
   - **剪贴板与流式导出**：`NoteEditor.performPaste()`（`NoteEditor.java:1015-1054`）直接读取/写入 `COLUMN_NAME_NOTE`；`NotePadProvider.openTypedAssetFile()` / `writeDataToPipe()`（`NotePadProvider.java:454-525`）以 `text/plain` 流式输出 `COLUMN_NAME_NOTE`。
   - **统计、漫步与备份**：`NoteStatsHelper`（`NoteStatsHelper.java:45`）统计正文字符数与 `TodoHelper.countTodos()`；`RandomWalkDialog`（`RandomWalkDialog.java:166-168`）直接 `bodyView.setText(note)`；`BackupRestoreHelper`（`BackupRestoreHelper.java:86, 160, 173`）以 JSON 字符串原样导入导出 `COLUMN_NAME_NOTE`。
   - **Live Folder**：`NotesLiveFolder.java` 与 `sLiveFolderProjectionMap`（`NotePadProvider.java:191-198`）仅映射 `_ID` 与 `COLUMN_NAME_TITLE`，不读取 `COLUMN_NAME_NOTE`。

### 2.2 格式化技术方案评估（纯 Platform SDK，API 11–23）

#### 方案 A：富文本 `Spannable` + `android.text.Html`（或自定义 Span 序列化）

| 格式能力 | 对应 Android Span | API 11–23 `Html.toHtml` / `Html.fromHtml` 兼容性 | 结论 |
| :--- | :--- | :--- | :--- |
| **加粗 / 斜体 / 下划线** | `StyleSpan(BOLD/ITALIC)`, `UnderlineSpan` | `Html.toHtml` 输出 `<b>`/`<i>`/`<u>`，`Html.fromHtml` 原生解析 | 原生可靠 |
| **删除线** | `StrikethroughSpan` | API 11–23 `Html.toHtml` **不序列化** `StrikethroughSpan`；`Html.fromHtml` 对 `<strike>`/`<s>` 需自定义 `TagHandler` | 需自定义序列化 + `TagHandler` |
| **高亮背景色** | `BackgroundColorSpan` | API 11–23 `Html.toHtml` **不支持**（仅支持 `ForegroundColorSpan` -> `<font color>`），`Html.fromHtml` 不解析 CSS `background-color` | 需自定义标记/序列化 |
| **标题（字号）** | `RelativeSizeSpan` | `Html.toHtml` 仅对特定比例输出 `<big>`/`<small>`；`Html.fromHtml` 解析 `<h1>` 会强行插入额外 `\n\n` 段落换行，破坏往返一致性 | 往返易错位 |
| **无序列表** | `BulletSpan` | API 11–23 `Html.fromHtml` **不原生支持 `<ul><li>`**（API 24+ 才原生支持），`Html.toHtml` 也不输出 `<ul><li>` | 需自定义 `TagHandler` |

- **`LinedEditText.onDraw` 与可变行高交互**：`LinedEditText.onDraw()`（`NoteEditor.java:178-181`）按 `getLineBounds(i, r)` 返回的每行实际 `baseline + 1` 画线，因此大字号标题不会与横线文字重叠；但由于标题行更高，会导致同一张信纸上横线间距**疏密不均**，视觉上略显杂乱。
- **HTML 存入 `COLUMN_NAME_NOTE` 的严重副作用**：
  1. **搜索失真**：`NotesList.java:798-803` 的 SQL `LIKE '%query%'` 会误命中标签字符（如搜 `b` 命中 `<b>`），且被标签打断的词（如 `hello <b>world</b>`）无法被 `LIKE '%hello world%'` 搜到。
  2. **多端泄露源码**：`NotesList` 摘要、`RandomWalkDialog`、`NoteCardRenderer`、`NoteShareHelper`、`NotePadProvider.writeDataToPipe`、`NoteEditor.updateNote` 自动标题生成全部直接消费 `COLUMN_NAME_NOTE`，若存 HTML 则必须**新增 `note_plain` 数据库列（Schema v6）**或改为“正文存纯文本 + 新增 `note_spans` 列”，改造波及面大。

#### 方案 B：轻量级块级/行内辅助 + 动态 Span 高亮（推荐）

- **核心思路**：保持 `COLUMN_NAME_NOTE` 为**纯文本（UTF-8）**，在现有 `editor_quick_bar`（`note_editor.xml:81-173`）与 `TodoHelper` 模式基础上扩展：
  1. **块级行首辅助**（与 `☐ `/`☑ ` 一致，纯文本前缀 + Enter 自动续行 + 空前缀回车退出）：
     - 无序列表：`• `（或 `- `）
     - 有序列表：`1. `、`2. `（Enter 自动递增编号）
     - 引用块：`▎ `（或 `> `）
     - 标题行：`# ` / `## `（`TextWatcher` 动态附加 `StyleSpan(BOLD)` + `RelativeSizeSpan(1.25f/1.15f)`，或仅加粗+主题色而不改字号以保持 `LinedEditText` 横线等距）
  2. **可选行内轻量标记**（如 `==高亮==`、`~~删除线~~`、`**加粗**`）：由 `TextWatcher` 与 `NoteCardRenderer` 同步解析渲染为 `BackgroundColorSpan` / `StrikethroughSpan` / `StyleSpan`（注意避开 `TodoHelper.applyTodoCompletedSpans` 的全量清 Span 逻辑）。
- **优势**：零数据库迁移、零外部依赖、100% 兼容现有 SQL `LIKE` 搜索、`NotesList` 2 行预览、`BackupRestoreHelper`、纯文本分享/剪贴板与 `NoteCardRenderer` 长图渲染，工作量可控且符合当前“手账/便签”产品定位。

---

## 三、Issue #4：自定义背景（Custom Background）现状与三层评估

### 3.1 代码库现有背景能力盘点

目前项目**已经具备完整的“单条笔记 5 色护眼信纸/卡片配色”机制**，但尚无暗黑模式、纹理信纸、自由调色盘或相册图片背景：
- **数据库与契约**：`NotePad.Notes.COLUMN_NAME_COLOR`（`NotePad.java:175`）在 DB v4 引入（`NotePadProvider.java:250-251`），默认值为 `COLOR_DEFAULT_WHITE = 0xFFFFFFFF`，另有 4 种预设色：`COLOR_WARM_YELLOW`、`COLOR_EYE_GREEN`、`COLOR_GEEK_BLUE`、`COLOR_CORAL_PINK`（`NotePad.java:202-206`）。
- **编辑器配色切换**：`editor_options_menu.xml:12-28` 提供 `menu_bg_color` 子菜单；`NoteEditor.setPaperColor(color, persist)`（`NoteEditor.java:495-511`）设置 `mRootView.setBackgroundColor(color)`，同时写入 `COLUMN_NAME_COLOR` 与 `SharedPreferences`（`PREFS_NAME = "notepad_prefs"`, `PREF_KEY_BG_COLOR = "paper_bg_color"`，`NoteEditor.java:79-80, 501-504`）。
  - *注：现状中 `PREF_KEY_BG_COLOR` 仅在 `setPaperColor` 时写入、`NoteEditorTest.java:214` 断言，新建笔记（`STATE_INSERT`）时实际走 `NotePadProvider.insert()` 默认白底（`NotePadProvider.java:590-592`），并未从 `SharedPreferences` 读取默认背景色。*
- **列表/长图/漫步/备份联动**：
  - `CardColorHelper.java:36-99` 为 `NotesList` 卡片绘制圆角填充与匹配边框，但其 `getFillColor()` / `getStrokeColor()` **白名单硬编码了上述 5 个常量**，遇到未知色值会回退到 `COLOR_DEFAULT_WHITE`。
  - `NotesList.handleBatchColorChange()`（`NotesList.java:1025-1069`）支持批量改色；`NoteCardRenderer`（`NoteCardRenderer.java:90-96`）、`RandomWalkDialog`（`RandomWalkDialog.java:116-121`）、`BackupRestoreHelper`（`BackupRestoreHelper.java:91-92, 165-177`）均已适配 `COLUMN_NAME_COLOR`。
- **现有主题与资源**：`app/src/main/res/values/styles.xml:3-9` 继承 `Theme.Material.Light.DarkActionBar`，`res/drawable/` 下无任何纸张纹理图片。

### 3.2 三层演进方案工程评估

| 评估维度 | Tier 1：内置预设信纸色 / 轻量 Drawable 纹理 | Tier 2：自定义纯色色板 / Hex 调色器 | Tier 3：自定义相册图片背景 |
| :--- | :--- | :--- | :--- |
| **可行性与工作量** | **高可行 / 低工作量（1–2 人天）** | **高可行 / 中低工作量（2–3 人天）** | **中高复杂度 / 高风险（4–6+ 人天）** |
| **DB / 配置影响** | 若仅扩充柔和纸色，直接复用 `COLUMN_NAME_COLOR`（0 迁移）；若增加网格/点阵/牛皮纸纹理，可新增 `bg_style` 列（Schema v6）或全局 `SharedPreferences` | **0 DB 迁移**：`COLUMN_NAME_COLOR` 本身即为 `INTEGER` ARGB；只需放开 `CardColorHelper.getFillColor/getStrokeColor` 的 5 色白名单，按填充色计算边框色 | 需新增 `bg_image_path` 列（Schema v6）或全局 `SharedPreferences`；`BackupRestoreHelper` JSON 导出无法跨设备迁移本地图片文件 |
| **文字与 `LinedEditText` 对比度适配** | 预设均采用浅色护眼/低饱和纹理，现有深灰文字（`#1D2129` / `#334155`）与横线（`0x2594A3B8`）可直接兼容 | 若允许深色背景，必须基于亮度公式（`0.299R + 0.587G + 0.114B`）动态切换 `mTitleText` / `mText` / `mMetaText` 文字颜色及 `LinedEditText.mPaint` 横线颜色；`NoteCardRenderer` 与 `NotesList` 卡片文字也需同步适配 | **极易导致文字不可读**：必须叠加半透明遮罩（Scrim，如白色/黑色 60%–75% 透明度）或强制禁用横线/自适应反色，且需同步处理 `NoteCardRenderer` 长图背景绘制 |
| **API 11–23 权限与 OOM 风险** | 使用 XML `ShapeDrawable` / `BitmapDrawable`（`tileMode="repeat"`）平铺小图，内存占用极低 | 无权限与 OOM 风险；需纯 Java 实现调色盘网格或 RGB/HSV `SeekBar` 弹窗（无第三方 ColorPicker 库） | 1. **URI 权限陷阱**：API 19+ 需 `ACTION_OPEN_DOCUMENT` + `takePersistableUriPermission`，API 11–18 仅能用 `ACTION_GET_CONTENT`（重启后临时 URI 权限失效）；**强烈建议**选图后立即解码缩放并拷贝至 `context.getFilesDir()` 私有目录。<br>2. **OOM 风险**：相机原图可达 12MP+，必须先 `inJustDecodeBounds=true` 计算 `BitmapFactory.Options.inSampleSize` 降采样，并在 `onDestroy`/切换时回收 `Bitmap`。 |

### 3.3 综合建议

1. **正文格式（Issue #2）**：优先采用 **方案 B（纯文本块级辅助 + 动态 Span 渲染）**，复用 `editor_quick_bar` 与 `TodoHelper` 架构，支持无序/有序列表、引用、标题高亮与行内轻量标记，避免 HTML 污染 `COLUMN_NAME_NOTE` 导致搜索、摘要、长图与备份链路全面返工。
2. **自定义背景（Issue #4）**：建议优先落地 **Tier 1（扩充柔和信纸色 + XML/平铺轻量纹理，或开放“全局默认纸色”设置修复 `PREF_KEY_BG_COLOR` 未生效问题）** 或 **Tier 2（精选色板 + 亮度自适应文字对比度）**；**不建议**在当前纯 SDK 轻量便签定位下首期引入 **Tier 3 相册大图背景**（API 11–23 权限碎片化、OOM 风险及 `NoteCardRenderer`/跨设备备份兼容性成本过高）。
