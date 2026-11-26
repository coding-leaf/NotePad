# Research: NoteEditor 编辑器、顶栏、格式工具栏与软键盘交互现状

- **Query**: 调研当前 NotePad 工程 `NoteEditor` 整体结构与文本存储格式、顶栏与撤销/重做现状、底部格式工具栏/二级菜单可行性与软键盘交互现状、已有功能盘点及 `androidTest` 约束。
- **Scope**: `app/build.gradle`, `app/src/main/AndroidManifest.xml`, `NoteEditor.java`, `NotePad.java`, `NotePadProvider.java`, `RichTextSpanHelper.java`, `TodoHelper.java`, `UiInsetsHelper.java`, `CardColorHelper.java`, `NoteShareHelper.java`, `note_editor.xml`, `editor_options_menu.xml`, `styles.xml`, `strings*.xml`, `dimens.xml`, `colors.xml`, `app/src/androidTest/**/NoteEditorTest.java` 等。
- **Date**: 2026-11-26

---

## 1. 编辑器整体结构与文本存储格式

### 1.1 技术栈与零依赖硬约束
- **纯 Platform SDK（零 AndroidX / Material 依赖）**：`app/build.gradle:1-34` 声明 `compileSdk 37`、`minSdk 23`、`targetSdk 36`，无任何外部依赖，仅挂载 `android.test.runner/base/mock` 用于 JUnit 3 仪器测试。
- `NoteEditor` 直接继承 `android.app.Activity`（`NoteEditor.java:82`），所有顶栏、格式栏、二级面板、键盘监听、弹窗均需基于原生 Android Framework API 实现并兼容 API 23–37。

### 1.2 布局层级与核心组件（`app/src/main/res/layout/note_editor.xml`）
当前根布局是纵向 `LinearLayout`（`R.id.editor_root`，`note_editor.xml:16-336`），自上而下依次为：
1. **内联标题输入框**：`EditText`（`R.id.note_title`，单行、`20sp` 粗体，`note_editor.xml:24-38`）。
2. **元数据与分类行**（`note_editor.xml:41-75`）：
   - 左侧 `TextView`（`R.id.note_meta`）：实时显示 `最后修改时间 · N 字`（`NoteEditor.java:847-855`，`strings.xml:88` `%1$s · %2$d 字`）。
   - 右侧 `TextView`（`R.id.btn_category_chip`）：笔记本归属胶囊，点击弹出 `CategoryPickerDialog`（`NoteEditor.java:354-361, 1520-1530`）。
3. **多标签横向滚条**：`HorizontalScrollView`（`R.id.editor_tag_scroll`）内含 `LinearLayout`（`R.id.editor_tag_bar`）与 `+ 标签` 按钮（`R.id.btn_add_tag`）（`note_editor.xml:78-111`），支持渲染 `#标签 ×` 胶囊并点击移除或弹窗管理（`NoteEditor.java:873-1005`）。
4. **分割线**（`1dp`，`note_editor.xml:114-117`）。
5. **快捷格式工具栏**（`R.id.editor_quick_bar`，`HorizontalScrollView`，高度 `@dimen/editor_toolbar_height` = `52dp`，`note_editor.xml:120-308`）+ 底部分割线 `R.id.editor_quick_divider`（`note_editor.xml:310-314`）。
   - **重要现状**：当前格式工具栏**位于顶部标题/标签区与正文之间，而非页面底部**。
6. **正文编辑区**：自定义 `NoteEditor$LinedEditText`（`R.id.note`，`layout_height="0dp"`, `layout_weight="1"`，`note_editor.xml:317-334`）。
   - `LinedEditText`（`NoteEditor.java:202-264`）继承 `EditText`，在 `onDraw` 中绘制淡蓝灰信纸横线（`0x2594A3B8`），并提供 `OnSelectionChangedListener` 实时同步格式按钮高亮态。

### 1.3 编辑器辅助类全景
| 辅助类 | 职责与交互方式 |
|---|---|
| `util/RichTextSpanHelper.java` | 无标记符 WYSIWYG 富文本 Span 引擎：定义 5 种专属标记 Span 子类、选区/行级切换、折叠光标续写与截断、JSON 序列化/反序列化、`clearRichSpans` 全清。 |
| `util/TodoHelper.java` | 行级前缀管理（`☐ ` / `☑ ` / `• ` / `1. `），三者互斥切换、正文点击行首复选框切换完成态、回车自动续行/空项回车退出列表、已完成待办行删除线与置灰 Span 动态渲染。 |
| `util/UiInsetsHelper.java` | dp/px 换算、Edge-to-Edge 系统栏配置（API 28/30/35+）、根视图/滚动容器/悬浮控件 `WindowInsets` 避让（含 `includeIme`）、弹窗响应式宽高限制。 |
| `util/TagHelper.java` | 标签列表与逗号分隔 CSV 的解析、去重归一化、序列化及全库去重标签查询。 |
| `util/CardColorHelper.java` | 5 种纸张背景色的填充色/细边框色映射与待办徽章样式（编辑器本身在 `NoteEditor.setPaperColor` 直接对 `mRootView` 设背景色）。 |
| `util/NoteShareHelper.java` | 分享选择弹窗（分享长图 / 分享纯文本 / 复制剪贴板）。 |
| `util/NoteCardRenderer.java` | 离屏渲染长图 PNG（复用 `RichTextSpanHelper.applySpans` 还原富文本）并写入缓存，供 `NotePadProvider` 通过 `content://.../share_image/<id>` 分享。 |
| `widget/CategoryPickerDialog.java` | 笔记本分类选择与新建弹窗。 |

### 1.4 数据库正文与富文本存储格式（Schema v6）
根据 `NotePad.java:109-145` 与 `NotePadProvider.java:70, 182-194, 234, 502-527`，**笔记正文采用「纯文本列 + 独立 JSON Span 列」的双列分离结构**，而非 HTML、Markdown 或二进制 Spanned：

1. **`note` 列（`NotePad.Notes.COLUMN_NAME_NOTE`, `TEXT`）**：
   - 存储**纯文本**（严格不含 `**` 等 Markdown 标记，`NoteEditorTest.java:474` 明确断言）。
   - 块级列表/待办与分割线直接作为 Unicode 字符写入纯文本：
     - 未完成待办：`"\u2610 "`（`☐ `）
     - 已完成待办：`"\u2611 "`（`☑ `）
     - 无序列表：`"\u2022 "`（`• `）
     - 有序列表：`"1. "` / `"N. "`
     - 分割线：`"\n──────────\n"`（`NoteEditor.java:800`）
2. **`style_spans` 列（`NotePad.Notes.COLUMN_NAME_STYLE_SPANS`, `TEXT DEFAULT ''`）**：
   - 存储紧凑 JSON 数组字符串，格式：`[{"s":0,"e":5,"t":"B"}, ...]`（`RichTextSpanHelper.java:167-225`）。
   - 支持的 5 种样式常量（`RichTextSpanHelper.java:69-88`）：
     - `"H1"`：`RichHeadingSpan`（`RelativeSizeSpan(1.28f)` + 伪粗体，`SPAN_EXCLUSIVE_EXCLUSIVE`）
     - `"B"`：`RichBoldSpan`（`StyleSpan(Typeface.BOLD)`，`SPAN_EXCLUSIVE_INCLUSIVE`）
     - `"I"`：`RichItalicSpan`（`StyleSpan(Typeface.ITALIC)`，`SPAN_EXCLUSIVE_INCLUSIVE`）
     - `"U"`：`RichUnderlineSpan`（`UnderlineSpan`，`SPAN_EXCLUSIVE_INCLUSIVE`）
     - `"HL"`：`RichHighlightSpan`（`BackgroundColorSpan(0x66FFE58F)`，`SPAN_EXCLUSIVE_INCLUSIVE`）
   - **IME 隔离**：使用专属子类 `Rich*Span` 并在 `serializeSpans` 中过滤 `Spanned.SPAN_COMPOSING`（`RichTextSpanHelper.java:195`），避免中文输入法组合态下划线被误持久化；同时合并相邻/重叠区间。
   - **下游消费者**：除 `NoteEditor` 读写外，`NoteCardRenderer.java:300`（长图分享）、`RandomWalkDialog.java:204`（漫步卡片预览）、`BackupRestoreHelper.java:70,112,191,203`（JSON 备份恢复）均直接消费 `style_spans` JSON 契约。
3. **非持久化派生 Span**：
   - 已完成待办行（`☑`）的 `TodoStrikethroughSpan` 与 `TodoForegroundColorSpan` 不入库，加载与每次文本变更后由 `TodoHelper.applyTodoCompletedSpans(Editable)` 实时重算（`NoteEditor.java:521, 1169`）。
4. **其余独立元数据列**：`title`、`created`、`modified`、`category`、`color`（ARGB int，5 种预设纸张色）、`is_pinned`（0/1）、`status`（0 活跃 / 1 归档 / 2 废纸篓）、`tags`（逗号分隔 CSV）。

---

## 2. 顶栏与撤销/重做（上一步/下一步）现状

### 2.1 顶栏架构
- **当前为系统原生 `ActionBar`**：
  - `AndroidManifest.xml:60` 声明 `NoteEditor` 使用 `android:theme="@style/AppTheme"`。
  - `res/values/styles.xml:3-11` 定义 `BaseAppTheme` 继承 `@android:style/Theme.Material.Light.DarkActionBar`（深蓝背景 `@color/primary` `#2563EB`，状态栏 `@color/primary_dark` `#1D4ED8`，白色标题与图标）。
  - `NoteEditor.onCreate`（`:276-278`）开启返回箭头：`getActionBar().setDisplayHomeAsUpEnabled(true)`。
  - `NoteEditor.onResume`（`:1133-1139`）调用 `setTitle(...)` 显示「编辑: <标题>」或「新建笔记」。
  - Android 15/16 Edge-to-Edge 适配由 `UiInsetsHelper.configureModernSystemBars(this)`（`UiInsetsHelper.java:121-164`）接管，通过查找 `android.R.id.content` 的父容器（`actionBarHost`）在顶部叠加状态栏/挖孔 padding 并填充深蓝背景。

### 2.2 顶栏全部操作项（`editor_options_menu.xml:1-47` & `NoteEditor.java:1339-1497`）
| 菜单 ID | 位置 (`showAsAction`) | 当前逻辑与实现位置 | 回收站只读态可见性 |
|---|---|---|---|
| `android.R.id.home` | ActionBar 左侧返回箭头 | 非回收站：若正文/标题/标签全空且未显式保存则删除空记录，否则 `updateNote` 并 `finish()`；回收站直接 `finish()`（`NoteEditor.java:1436-1453`）。 | 可见（返回退出） |
| `menu_save` | `ifRoom\|withText` | 置 `mExplicitSave = true`，调用 `updateNote` 持久化并 `finish()`（`:1454-1461`）。 | 隐藏 |
| `menu_pin` | `ifRoom` | `togglePinState()`（`:1054-1065`）：切换 `mCurrentPinned`，立即写 DB + Toast + 刷新菜单标题（置顶/取消置顶）。 | 隐藏 |
| `menu_bg_color` | `ifRoom`（含 5 色子菜单） | 5 项 `menu_bg_white/warm/green/blue/pink` 调用 `setPaperColor(color, true)`（`:1024-1040, 1480-1495`），同时更新 `mRootView` 背景、SharedPreferences 与 DB。 | 隐藏 |
| `menu_share` | `ifRoom` | `shareCurrentNote()`（`:1070-1081`）→ `NoteShareHelper.showShareDialog(...)`（分享长图 / 纯文本 / 复制）。 | 隐藏 |
| `menu_archive` | `never`（更多溢出菜单） | `toggleArchiveState()`（`:1086-1099`）：切换活跃/归档（归档时自动取消置顶），新建态隐藏。 | 隐藏 |
| `menu_restore_note` | `ifRoom\|withText`（默认隐藏） | `restoreCurrentNote()`（`:1502-1515`）：从回收站恢复为 `STATUS_ACTIVE` 并退出。 | **显示** |
| `menu_revert` | `never`（更多溢出菜单） | `cancelNote()`（`:1698-1728`）：仅在当前内容/标题/分类/颜色/标签/Span 与 DB 不同时显示（`:1396-1429`）；触发后**整会话回滚到打开时快照并 `finish()`**（新建态删除）。 | 隐藏 |
| `menu_delete` | `ifRoom\|withText` | `confirmAndDeleteNote()`（`:1546-1584`）：正常态二次确认后软删除移入废纸篓；回收站态二次确认后永久删除。 | **显示（彻底删除）** |
| `CATEGORY_ALTERNATIVE` | 动态注入（溢出菜单） | `onCreateOptionsMenu`（`:1343-1348`）在 `STATE_EDIT` 下通过 `addIntentOptions` 挂载 `TitleEditor` 等替代动作。 | 按菜单机制展示 |

### 2.3 撤销/重做（Undo / Redo）现状
- **当前完全没有步进式撤销/重做（Undo / Redo）能力**。全库检索 `undo|redo` 无任何历史栈实现。
- 仅存在 `menu_revert`（`cancelNote()`），属于**整会话放弃修改并退出页面**，与编辑器顶栏「上一步 / 下一步」连续撤销/重做交互语义完全不同。
- **实现注意点**：
  - `NoteEditor` 的 `TextWatcher`（`:447-530`）包含复杂的待输入样式（`mPendingTypingStyles` / `mDisabledTypingStyles` / `mPreservedReplaceStyles`）、标题换行截断、Todo 回车续行与删除线重算逻辑；
  - 新增 Undo/Redo 历史栈时，快照必须**同时记录正文文本、序列化 `style_spans`（或 Span 副本）及选区光标位置**（必要时决定是否涵盖标题栏），回放快照时需加静音标志（类似 `mIsHandlingTodoTextChange`）防止触发自动续行/样式补写/循环入栈，并忽略输入法 `SPAN_COMPOSING` 中间态，且对连续键入做防抖/合并。

---

## 3. 格式工具栏、二级菜单可行性与软键盘交互现状

### 3.1 当前横向滚动格式工具栏按钮与点击逻辑（`note_editor.xml:120-308`, `NoteEditor.java:326-414`）
共 **10 个 `TextView` 按钮**，统一样式：`bg_format_toggle_touch`（`StateListDrawable`，未选中白底 `#FFFFFF` 灰边 `#E2E8F0`，选中浅蓝底 `#DBEAFE` 蓝边 `#2563EB`）+ `text_format_toggle`（`ColorStateList`，未选中 `#334155`，选中 `#2563EB`），最小触控尺寸 `48dp × 48dp`：

| # | 视图 ID | 显示文案 | 点击方法 | 行为说明与选中态 |
|---|---|---|---|---|
| 1 | `btn_format_heading` | `H 标题` | `toggleRichStyle(TYPE_HEADING)` | 整行切换 `RichHeadingSpan`；空行切 `mPendingTypingStyles`；回车自动截断。选中态跟随光标。 |
| 2 | `btn_format_bold` | `B` | `toggleRichStyle(TYPE_BOLD)` | 选区切换 `RichBoldSpan`；折叠光标切换待输入/禁用样式。选中态跟随光标。 |
| 3 | `btn_format_italic` | `I` | `toggleRichStyle(TYPE_ITALIC)` | 同上（`RichItalicSpan`）。 |
| 4 | `btn_format_underline` | `U` | `toggleRichStyle(TYPE_UNDERLINE)` | 同上（`RichUnderlineSpan`）。 |
| 5 | `btn_format_highlight` | `高亮` | `toggleRichStyle(TYPE_HIGHLIGHT)` | 同上（`RichHighlightSpan`，暖黄半透明背景）。 |
| 6 | `btn_format_bullet` | `• 列表` | `toggleCurrentLineBullet()` | 切换行首 `• `，与编号/待办互斥替换。选中态由 `TodoHelper.isLineBullet` 同步。 |
| 7 | `btn_format_number` | `1. 编号` | `toggleCurrentLineNumbered()` | 切换行首 `1. `，与无序/待办互斥替换。选中态由 `TodoHelper.isLineNumbered` 同步。 |
| 8 | `btn_todo_toggle` | `☐ 待办` | `toggleCurrentLineTodo()` | 已有 `☐`/`☑` 时互切完成态；无前缀时插 `☐ `（互斥替换列表前缀）。选中态由 `TodoHelper.isLineTodo` 同步。 |
| 9 | `btn_quick_divider` | `── 分割` | `insertDividerAtCursor()` | 在光标/选区处插入 `\n──────────\n`。一次性动作，永不保持选中态。 |
| 10 | `btn_quick_image` | `🖼️ 长图` | `shareNoteAsImage()` | **注意：并非插入图片附件！**实际调用 `NoteCardRenderer` 生成长图 PNG 并拉起系统分享（失败回退纯文本分享，`NoteEditor.java:810-842`）。 |

- **当前缺失的格式能力**：
  - **无「清除格式」按钮**（但底层已有 `RichTextSpanHelper.clearRichSpans(Spannable)`（全清）和 `stripInlineStyleFromRange(Editable, start, end, type)`（按范围/类型移除），扩展选区/当前行清除格式成本很低）。
  - 无手控删除线按钮（`TodoStrikethroughSpan` 仅用于已完成待办行）。
  - 无多级标题（H2/H3）、字体颜色、多色荧光笔、引用块、对齐方式等。

### 3.2 Manifest、`windowSoftInputMode`、`Theme` 与 `UiInsetsHelper` 现状及新交互可行性
1. **Manifest 配置（`AndroidManifest.xml:58-64`）**：
   - `android:theme="@style/AppTheme"`（`Theme.Material.Light.DarkActionBar`，API 28+ 叠加 `shortEdges` 挖孔延伸）。
   - `android:windowSoftInputMode="adjustResize|stateHidden"`（进入编辑器默认不自动弹键盘，弹出键盘时窗口缩放）。
   - `android:configChanges="keyboardHidden|orientation|screenSize|smallestScreenSize|screenLayout"`（旋转/折叠屏不重建 Activity）。
2. **`UiInsetsHelper` 在 `NoteEditor` 的调用方式（`NoteEditor.java:321-323`）**：
   - `UiInsetsHelper.configureModernSystemBars(this);`
   - `UiInsetsHelper.applyRootInsets(mRootView, false, true, true, true);`
   - `extractSafeInsets(insets, includeIme=true)`（`UiInsetsHelper.java:367-394`）：
     - API 30+：`bottom = Math.max(sysCutout.bottom, insets.getInsets(WindowInsets.Type.ime()).bottom)`，直接设置到 `mRootView` 的 `paddingBottom`。
     - API 23–29：使用 `insets.getSystemWindowInsetBottom()`（在 `adjustResize` 下已包含 IME 高度）与 `DisplayCutout` 取最大值。
3. **面向新需求的可行性与关键改造点**（键盘未弹出时底部悬浮胶囊条 vs 键盘弹出时贴键盘工具栏 + 点击「格式」/「+」弹出底部二级面板 + 顶部放撤销/重做）：
   - **① IME 显隐与高度感知（目前缺失，需在 `UiInsetsHelper` 扩展）**：
     - 现有 `applyRootInsets` 仅盲目将 `max(navBar, ime)` 设为 `mRootView.paddingBottom`，无法通知 `NoteEditor`「键盘是否已弹出」以及「真实 IME 高度（扣除导航栏）」。
     - **可行方案**：在 `UiInsetsHelper` 新增 `ImeInsetsListener`：
       - API 30+ 直接读取 `insets.isVisible(WindowInsets.Type.ime())` 与 `insets.getInsets(WindowInsets.Type.ime()).bottom`（扣除 `systemBars.bottom` 获净键盘高度）；
       - API 23–29 结合 `getSystemWindowInsetBottom()` 与无 IME 基准底部高度（或 `> 120dp` 阈值）判定键盘可见性与净高度。
   - **② 自定义顶栏与系统栏适配（若移除 `DarkActionBar`）**：
     - 若将顶栏改为自定义白底/纸张色顶栏（放返回、撤销/重做、置顶/分享/更多、完成），需为 `NoteEditor` 声明 `NoActionBar` 主题（参考已有 `BaseAppDrawerDialogTheme`，`styles.xml:20`）。
     - **注意**：`UiInsetsHelper.configureModernSystemBars`（`:98-164`）目前写死深蓝状态栏 + 白色状态栏图标 + 给 `actionBarHost` 涂 `primary_dark`；改为浅色自定义顶栏时必须新增浅色状态栏配置（`APPEARANCE_LIGHT_STATUS_BARS` / `SYSTEM_UI_FLAG_LIGHT_STATUS_BAR`），且 `applyRootInsets` 需将 `applyTop` 设为 `true`（或仅给自定义顶栏加 `top` padding 使背景延伸至状态栏下方）。
     - 若需兼容旧测试直接调用 `onOptionsItemSelected` / `onPrepareOptionsMenu`，必须明确决策是同步更新测试还是保留菜单桥接。
   - **③ 悬浮胶囊 vs 贴键盘工具栏 + 底部二级面板防跳动**：
     - 根容器改用 `FrameLayout` / `RelativeLayout` 包裹主编辑列与底部悬浮胶囊，正文字段 `LinedEditText` 保留底部留白（`paddingBottom` + `clipToPadding="false"`）避免被悬浮胶囊遮挡。
     - **键盘 ↔ 二级面板切换防闪烁策略**：
       - 在 `mRootView` 底部维护独立的「贴键盘工具栏 + 二级面板占位容器」；
       - 监听到 IME 弹出时缓存实测净高度 `mLastImeHeightPx`（默认兜底如 `260dp`，并限制不超过安全视口高度的 45% 以兼容横屏/分屏）；
       - 点击「格式」/「+」时：在隐藏软键盘（`InputMethodManager.hideSoftInputFromWindow`）的同时显示二级面板并将其高度设为 `mLastImeHeightPx`（或锁定底部总占高 = `max(imeNetHeight, panelHeight)`），消除窗口先回弹再撑开的视觉抖动；
       - 点击正文输入框或再次点击触发按钮时，反向切回键盘或收起面板，返回键优先收起二级面板。

### 3.3 编辑器已有功能 vs 缺失功能盘点
| 功能项 | 现状 | 位置 / 说明 |
|---|---|---|
| 卡片配色 / 纸张主题切换 | **已有**（5 色：纯白/暖黄/护眼绿/极客蓝/珊瑚粉） | `editor_options_menu.xml:12-28`, `NoteEditor.setPaperColor` (`:1024-1040`), `NotePad.Notes.COLOR_*` |
| 笔记本归属切换 | **已有** | `R.id.btn_category_chip` → `CategoryPickerDialog.show` (`NoteEditor.java:1520-1530`) |
| 多标签管理 | **已有** | `R.id.editor_tag_bar` + `R.id.btn_add_tag` → `showTagDialog` (`:873-1005`) |
| 置顶切换 | **已有** | `menu_pin` → `togglePinState()` (`:1054-1065`) |
| 字数统计 & 修改时间展示 | **已有** | `R.id.note_meta` → `updateMetaBar()` (`:847-855`)，实时随输入更新 |
| 分割线插入 | **已有** | `R.id.btn_quick_divider` → `insertDividerAtCursor()` (`:792-805`) |
| 分享（长图/纯文本/复制） | **已有** | `menu_share` → `NoteShareHelper.showShareDialog`；`btn_quick_image` → `shareNoteAsImage()` |
| 归档 / 废纸篓只读 / 恢复 / 删除 | **已有** | `menu_archive`, `menu_restore_note`, `menu_delete`, `applyReadOnlyForTrashedNote()` (`:1218-1242`) |
| **步进撤销 / 重做** | **缺失** | 仅会话级 `menu_revert` |
| **清除格式按钮** | **缺失** | 底层 `RichTextSpanHelper.clearRichSpans` / `stripInlineStyleFromRange` 已有，无 UI 入口 |
| **插入图片 / 文件附件** | **缺失** | 无 DB 字段、无附件存储/渲染，`btn_quick_image` 仅用于分享长图 |
| **插入当前时间戳** | **缺失（且有测试红线）** | 历史按钮 `btn_quick_time` 已移除，`NoteEditorTest.java:404-405` 断言其 ID 必须为 0 |

---

## 4. `app/src/androidTest/` 涉及 `NoteEditor` 的测试与关键约束

全测试目录共 2 个文件引用 `NoteEditor`：
1. `NotePadActivityTest.java:364-377`：验证在 `NotesList` 点击卡片可正常启动 `NoteEditor`（不受编辑器内部重构影响）。
2. `NoteEditorTest.java`（共 **17 个 JUnit 3 测试方法**，`ActivityInstrumentationTestCase2<NoteEditor>`），对当前 `NoteEditor` 的布局 ID、菜单项、视觉样式和公开方法存在**强耦合断言**：

| 测试方法（行号） | 强耦合的视图 ID / API / 断言约束 | 重构影响评估 |
|---|---|---|
| `testEmptyNoteDiscardOnFinish` (`:86`) | `onPause` / `finish` 自动删除空笔记 | 低（保持生命周期行为） |
| `testEmptyNoteExplicitSaveKeepsUntitled` (`:116`) | 直接调用 `activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_save))` | **高**（若改自定义顶栏移除 `menu_save` 需同步调整或保留菜单路由） |
| `testInlineTitleAndBodyCoEditing` (`:150`) | `R.id.note_title`、`R.id.note`、`R.id.note_meta`（验证包含字数） | 中（保持 3 个 ID） |
| `testPerNotePaperColorAndPinPersistence` (`:202`) | `activity.setPaperColor(...)`、`PREFS_NAME`/`PREF_KEY_BG_COLOR`、`activity.togglePinState()` | 低（保持公开方法） |
| `testTodoChecklistToggleAndAutoContinuation` (`:245`) | `R.id.btn_todo_toggle`、`activity.toggleCurrentLineTodo()` | 中（保持 ID 与公开方法） |
| `testRevertTitleBodyAndColor` (`:297`) | `activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_revert))` | **高**（依赖 `menu_revert` 路由） |
| `testCategoryChipPresenceAndHomeUpNavigation` (`:353`) | `R.id.btn_category_chip` 文本等于 `category_add_chip`；调用 `onOptionsItemSelected(android.R.id.home)` | **高**（依赖 `btn_category_chip` 与 `android.R.id.home`） |
| `testEditorQuickInsertBar` (`:395`) | 断言 `btn_quick_tag` 和 `btn_quick_time` **ID 必须为 0（不存在）**；直接查找并 `performClick()` 9 个按钮：`btn_format_heading/bold/italic/underline/highlight/bullet/number`、`btn_quick_divider`、`btn_add_tag`；断言 `isSelected()` 及 `style_spans` JSON 含 `"H1"/"B"/"HL"` | **极高**（若按钮迁入二级面板，需确保 ID 仍在布局树中或更新测试先展开面板） |
| `testEditorHeaderMultiTagBar` (`:487`) | `R.id.editor_tag_bar` 子视图数量（标签数 + `btn_add_tag`）及点击移除 | 中（若标签栏挪位需关注） |
| `testLongImageCardRenderer` (`:532`) | 调用 `NoteCardRenderer.saveNoteCardToCache` 验证 PNG 文件 | 无影响 |
| `testInitialCategoryExtraPrepopulatesNotebook` (`:572`) | `EXTRA_INITIAL_CATEGORY` + `R.id.btn_category_chip` | 中 |
| `testEditorMenuConsolidationAndTrashedReadOnlyIsolation` (`:608`) | 断言回收站态 `R.id.editor_quick_bar`、`R.id.btn_category_chip` 为 `View.GONE`；手动 inflate `R.menu.editor_options_menu` 并调用 `onPrepareOptionsMenu` / `onOptionsItemSelected(R.id.menu_restore_note)` 逐项断言 7 个菜单项可见性 | **极高**（直接绑定 `R.id.editor_quick_bar` 与 `R.menu.editor_options_menu` 全量菜单项） |
| Tests 13–16 (`:707, 820, 893, 969`) | 复杂 IME 组合输入/回车/多格式混排回归测试：直接查找并点击 `btn_format_heading/bold/italic/underline/highlight/bullet` | **高**（需确保格式逻辑和 Span 行为零回归） |
| `testQuickBarButtonsDefaultNeutralAndLineModeSelectedState` (`:1032`) | 逐一断言 10 个按钮（含 `btn_quick_image`）均为 `TextView`、背景为 `StateListDrawable`、文字颜色为 stateful `ColorStateList`（默认 `#334155`、选中 `#2563EB`）并验证互斥切换选中态 | **极高**（UI 改版时若改用图标/新配色/拆分按钮，必须同步更新该回归测试） |

---

## Files Found

| Path | Role |
|---|---|
| `app/build.gradle` | 构建配置（compileSdk 37, minSdk 23, targetSdk 36, 零 AndroidX 依赖） |
| `app/src/main/AndroidManifest.xml` | `NoteEditor` 主题（`AppTheme`）、`windowSoftInputMode="adjustResize|stateHidden"` 与 `configChanges` |
| `app/src/main/java/com/example/android/notepad/NoteEditor.java` | 编辑器主 Activity（含 `LinedEditText`、富文本/列表/待办联动、菜单、配色、标签、分类、持久化） |
| `app/src/main/java/com/example/android/notepad/NotePad.java` | 数据库表列契约（`note`、`style_spans`、`color`、`is_pinned`、`status`、`tags`、`category` 等） |
| `app/src/main/java/com/example/android/notepad/NotePadProvider.java` | SQLite Schema v6 定义与 ContentProvider 读写实现 |
| `app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java` | 5 种 WYSIWYG 标记 Span 与 `style_spans` JSON 序列化引擎 |
| `app/src/main/java/com/example/android/notepad/util/TodoHelper.java` | 待办/无序/编号列表互斥切换、回车续行与完成态删除线渲染 |
| `app/src/main/java/com/example/android/notepad/util/UiInsetsHelper.java` | 系统栏外观、Edge-to-Edge `ActionBar` 宿主适配与 `WindowInsets`/IME 内边距避让 |
| `app/src/main/java/com/example/android/notepad/util/CardColorHelper.java` | 5 色卡片配色与边框色映射 |
| `app/src/main/java/com/example/android/notepad/util/NoteShareHelper.java` | 分享对话框（长图 / 纯文本 / 复制剪贴板） |
| `app/src/main/res/layout/note_editor.xml` | 编辑器主布局（标题、元数据/分类、标签条、顶部快捷格式栏、`LinedEditText`） |
| `app/src/main/res/menu/editor_options_menu.xml` | 编辑器 ActionBar 选项菜单（保存/置顶/配色/分享/归档/恢复/撤销更改/删除） |
| `app/src/main/res/values/styles.xml` | `BaseAppTheme`（`DarkActionBar`）与 `BaseAppDrawerDialogTheme`（`NoActionBar`） |
| `app/src/main/res/values-v28/styles.xml` | API 28+ 挖孔屏 `shortEdges` 主题配置 |
| `app/src/main/res/values/strings_editor_format.xml` | 格式栏与多标签文案及无障碍 `contentDescription` |
| `app/src/main/res/values/dimens.xml` & `colors.xml` | 48dp 触控规范、52dp 格式栏高度及色板常量 |
| `app/src/main/res/drawable/bg_format_toggle_touch.xml` & `res/color/text_format_toggle.xml` | 格式按钮选中/未选中状态选择器 |
| `app/src/androidTest/java/com/example/android/notepad/NoteEditorTest.java` | 17 项编辑器 JUnit 3 仪器测试（含 UI ID、菜单与样式状态强断言） |

---

## Relevant `.trellis/spec/` Files

以下规范文件在设计、实现与检查阶段应纳入 `implement.jsonl` / `check.jsonl`：
- `.trellis/spec/backend/index.md`（纯 Platform SDK 零依赖基线、契约优先、全量 Gradle 门禁与简体中文注释规范）
- `.trellis/spec/backend/directory-structure.md`（模块分层与文件放置规范）
- `.trellis/spec/backend/database-guidelines.md`（若涉及 Schema 变更或 ContentProvider 契约）
- `.trellis/spec/backend/error-handling.md`（游标关闭、空状态与降级兜底）
- `.trellis/spec/backend/quality-guidelines.md`（禁止/必需编码模式与测试检查清单）
- `.trellis/spec/guides/cross-layer-thinking-guide.md`（跨层数据流：编辑器 ↔ `RichTextSpanHelper` ↔ `NoteCardRenderer` ↔ `BackupRestoreHelper`）
- `.trellis/spec/guides/code-reuse-thinking-guide.md`（`UiInsetsHelper` / `RichTextSpanHelper` / `CardColorHelper` 复用）

---

## Caveats / Open Questions

1. **格式栏改造与旧测试兼容性**：`NoteEditorTest.java` 对 `R.id.editor_quick_bar`、`R.menu.editor_options_menu`、10 个格式按钮 ID 及其 `StateListDrawable`/`#334155`/`#2563EB` 样式有大量精确断言。新 UI 方案落地时需在设计阶段明确：哪些 ID 保留复用、哪些测试按新交互规范同步更新（如撤销/重做、底部胶囊、二级面板、自定义顶栏）。
2. **`btn_quick_image` 的语义歧义**：现网「🖼️ 长图」按钮实际是**长图分享**而非**插入图片**；设计底部「+」插入菜单时需确认是否仅保留「分割线 / 待办 / 列表 / 长图分享（或时间）」，还是新增真正的附件/图片功能（后者会牵动数据库 Schema 与存储权限）。
3. **自定义顶栏与 `UiInsetsHelper` 联动**：若 `NoteEditor` 改为 `NoActionBar` 自定义顶栏，需同步处理浅色状态栏图标（API 23–29 vs API 30+）与顶部 `DisplayCutout`/状态栏内边距，且不能影响仍使用 `DarkActionBar` 的 `NotesList`。
4. **Undo/Redo 与现有 `TextWatcher` 协作边界**：需明确撤销栈是否同时涵盖标题 + 正文 + `style_spans` + 块级前缀（Todo/列表），以及与系统键盘自带撤销或 `SPAN_COMPOSING` 中文拼音输入期的边界防护。
5. **时间戳按钮回归测试**：`NoteEditorTest.java:404-405` 明确断言 `btn_quick_time` ID 不存在；若在「+」菜单中重新引入「插入时间」，需注意命名或同步更新该测试断言。
