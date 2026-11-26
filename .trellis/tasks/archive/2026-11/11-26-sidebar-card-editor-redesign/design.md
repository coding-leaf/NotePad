# Technical Design: 侧边栏、卡片视觉与编辑器二级菜单重构

## 1. 架构原则与零依赖边界

- 纯 Android Platform SDK（`compileSdk 37`, `minSdk 23`, `targetSdk 36`, Java），**零外部依赖**。
- 数据库保持 Schema v6，**不修改表结构**：
  - 新增配色常量 `NotePad.Notes.COLOR_MIST_LAVENDER = 0xFFF3EEFF` 直接写入既有整型列 `notes.color`；
  - 新增富文本样式 `"H2"`（副标题）与 `"S"`（手控删除线）直接写入既有 JSON 列 `notes.style_spans`，与 `NoteCardRenderer` / `RandomWalkDialog` / `BackupRestoreHelper` 天然兼容。

---

## 2. 模块一：侧边栏默认分类、按卡片配色分组头与卡片美化（Worker 1：`sidebar-cards`）

### 2.1 侧边栏默认内置分类数据源与删除防复活
- 文件：`app/src/main/java/com/example/android/notepad/widget/NotebookHubDialog.java`
- **数据源分离（不破坏顶部胶囊栏契约）**：
  - 保留 `getMergedNotebooks(Context, ContentResolver)` 原有逻辑不变（仅合并 `custom_notebooks_json ∪ 活跃笔记已用 category`），确保 `NotesList.refreshCategoryFilterBar()` 与 `NotePadActivityTest#testCategoryCapsuleBarAndDynamicFiltering` 100% 兼容。
  - 新增 `getDrawerNotebooks(Context, ContentResolver)` 专供侧边栏「我的分类」：
    1. 读取内置预设数组 `R.array.preset_categories`（工作、生活、学习、灵感、待办），过滤掉 `SharedPreferences(PREFS_NOTEBOOKS)` 中新增键 `"hidden_preset_notebooks_json"` 里记录的已隐藏预设；
    2. 合并 `getSavedNotebooks(context)`（用户自定义空分类）及数据库中活跃笔记实际使用的 `category`（注意：若数据库已有活跃笔记使用了某个曾隐藏的预设名，依然展示并自动视为活跃）；
    3. 排序策略：按内置预设原有声明顺序（工作→生活→学习→灵感→待办）排在前，其余自定义分类按字母序追加在后，视觉顺序稳定友好。
  - 新增辅助静态方法（便于 `NotePadActivityTest` 校验及复用）：
    - `getHiddenPresetNotebooks(Context)` / `hidePresetNotebook(Context, String)` / `unhidePresetNotebook(Context, String)`
    - `saveCustomNotebook(Context, String)` 时自动调用 `unhidePresetNotebook()`，支持重新加回已删预设。
    - `deleteNotebookEverywhere(Context, ContentResolver, String)`：删除自定义记录 + 若属于内置预设则写入 `hidden_preset_notebooks_json` + 将活跃笔记中该分类置空 `""`。
- **侧边栏新建分类入口**：
  - 在「我的分类」标题栏右侧增加轻量 `+ 新建` 按钮（保留长按删除提示），点击弹出简洁输入框新建分类并即时刷新侧边栏列表（通过调用回调刷新 `NotesList` 顶部栏）。

### 2.2 「按卡片配色」排序分组头与菜单选中态
- `app/src/main/res/menu/list_options_menu.xml`：
  - 为 `menu_sort` 子菜单内 4 个排序项包一层 `<group android:id="@+id/menu_sort_group" android:checkableBehavior="single">`，并在 `NotesList.onPrepareOptionsMenu` 中根据 `mSecondarySortOrder` 同步 `setChecked(true)`。
- `app/src/main/java/com/example/android/notepad/NotesList.java`：
  - 保持 `menu_sort_color` SQL 为 `color ASC, modified DESC`（天然兼容 `NotePadActivityTest#testSortOptionsAndPinPriority` 断言：`COLOR_EYE_GREEN` 在 `COLOR_DEFAULT_WHITE` 之前）。
  - 在 `bindView()` 分组头判定中扩展分支：当 `mSecondarySortOrder.startsWith("color")` 且非置顶项时，比较当前条目与上一条非置顶条目的规范化颜色键（通过 `CardColorHelper.normalizeColor(color)`），若不同或为首个非置顶项，则显示 `text_month_header` 为带色点的分组名称（例如 `● 护眼绿` / `● 极客蓝` / `● 暖阳黄` / `● 珊瑚粉` / `● 雾霭紫` / `● 纯净白`），文字着色可取该主题的深强调色，提升分组辨识度。

### 2.3 卡片配色与视觉体系重构 (`CardColorHelper` + `noteslist_item.xml`)
- 常量扩展：`NotePad.Notes.COLOR_MIST_LAVENDER = 0xFFF3EEFF`（同时保留原有 5 个常量整型值完全不变）。
- `CardColorHelper.java` 引入不可变值对象 `CardTheme`（6 套精调现代纸感色板）：

| 主题名 | 存储常量 (int) | 卡片填充底色 | 卡片细描边 | 左侧强调色条 | 徽章底色 | 徽章文字色 |
|---|---|---|---|---|---|---|
| 纯净白 | `0xFFFFFFFF` | `#FFFFFFFF` | `#FFE5E9F0` | `#FFCBD5E1` (极浅灰，白卡克制) | `#FFF1F5F9` | `#FF475569` |
| 暖阳黄 | `0xFFFDF8E7` | `#FFFFFBF0` | `#FFF3DFB0` | `#FFF59E0B` | `#FFFEF3C7` | `#FF92400E` |
| 护眼绿 | `0xFFE8F5E9` | `#FFF2FAF4` | `#FFC3E6CB` | `#FF10B981` | `#FFD1FAE5` | `#FF065F46` |
| 极客蓝 | `0xFFEBF3FF` | `#FFF2F7FF` | `#FFC5DCFA` | `#FF3B82F6` | `#FFDBEAFE` | `#FF1E40AF` |
| 珊瑚粉 | `0xFFFFF1F2` | `#FFFFF5F6` | `#FFFBCFD6` | `#FFF43F5E` | `#FFFFE4E6` | `#FF9F1239` |
| 雾霭紫 | `0xFFF3EEFF` | `#FFF8F5FF` | `#FFDDD0FA` | `#FF8B5CF6` | `#FFEDE9FE` | `#FF5B21B6` |

- **卡片容器渲染 (`CardColorHelper.applyCardColor(View cardContainer, int color, boolean selected)`)**：
  - 使用 `RippleDrawable`（API 23+ 原生支持，涟漪色取主题强调色低透明 `0x22xxxxxx`）包裹圆角 `14dp` `GradientDrawable`（常规 1dp 描边，多选态 2dp 主蓝 `#2563EB` 描边），恢复细腻按压反馈！
  - 为 `cardContainer` 设置轻微阴影 `elevation`（`2dp`，多选态 `4dp`）及 `outlineProvider = ViewOutlineProvider.BACKGROUND`、`clipToOutline = true`。
  - 单独为 `noteslist_item.xml` 内的 `@+id/card_accent_bar`（宽 `4dp`，全高，随外层圆角裁剪）涂上 `theme.accentColor`（纯净白卡片可设透明或极柔和淡灰以保持极简高级感）。
- **徽章协调着色**：
  - 新增 `CardColorHelper.applyChipBadgeStyle(TextView badge, int cardColor)`，在 `NotesList.bindView` 中应用到 `text_category_badge` 与 `text_tags_badge`，彻底告别“彩卡配蓝标”的割裂感。
- **`noteslist_item.xml` 布局精简与兼容性**：
  - 移除固定 32dp 蓝色文档图标 `ic_note_doc`，腾出更宽敞舒适的文字阅读区；
  - 保留全部测试契约 View ID：`text_month_header`、`card_container`、`item_select_indicator`、`@android:id/text1`、`text_content`、`text_time`、`text_category_badge`、`text_status_badge`、`text_todo_badge`、`text_tags_badge`、`btn_item_pin`（保持 `focusable=false` & `blocksDescendants`）；
  - 升级行间距、标题字重与柔和层次，增加卡片间距呼吸感。
- **可视化色卡选择器 (`CardColorHelper.showColorPickerDialog(...)`)**：
  - 供 `NotesList.handleBatchColorChange()` 直接调用：构建纯 SDK 圆角底部/居中对话框，内部为 3×2 色卡网格（每张小色卡含底色圆角矩形、左侧强调条示意、名称、当前选中蓝勾边框）。
- **下游视觉联动**：
  - `NoteCardRenderer.java` 与 `RandomWalkDialog.java` 同步读取 `CardColorHelper.getTheme(color)`，渲染柔和底色、细边与左侧/顶部主题强调条。

---

## 3. 模块二：编辑器顶栏、Undo/Redo 与底部二级菜单（Worker 2：`editor-menus`）

### 3.1 浅色一体化自定义顶栏与状态栏适配
- `AndroidManifest.xml` & `res/values/styles.xml`：
  - 新增 `@style/AppTheme.EditorNoActionBar`（继承 `@android:style/Theme.Material.Light.NoActionBar`，保留 API 28+ `shortEdges` 挖孔属性），仅用于 `NoteEditor`（不影响仍使用 `AppTheme` 的 `NotesList`）。
- `UiInsetsHelper.java` 扩展（保持向后兼容，不改现有方法签名）：
  1. 新增 `configureLightSystemBars(Activity activity, int backgroundColor)`：
     - API 35+ / 30+ 通过 `WindowInsetsController.setSystemBarsAppearance(APPEARANCE_LIGHT_STATUS_BARS, APPEARANCE_LIGHT_STATUS_BARS)` 设置深色状态栏图标，透明状态栏由顶栏背景自然延伸；
     - API 23–29 设置 `SYSTEM_UI_FLAG_LIGHT_STATUS_BAR` 并将状态栏颜色同步为当前纸张底色（或极浅协调色）。
  2. 新增 `ImeInsetsListener` 与 `applyEditorRootInsets(View rootView, View topBar, View bottomContainer, ImeInsetsListener listener)`：
     - API 30+ 精准读取 `insets.isVisible(WindowInsets.Type.ime())`、`insets.getInsets(WindowInsets.Type.ime()).bottom` 与 `systemBars.bottom`，算出净键盘高度 `imeNetHeight = Math.max(0, imeBottom - navBottom)`；
     - API 23–29 通过 `getSystemWindowInsetBottom()` 与记录的无键盘基准 `navBottom` 差值（阈值 `> 120dp`）精准判定键盘显隐与净高度；
     - 避免重复累加 padding（遵循 `quality-guidelines.md` §2.9）。

### 3.2 步进式 Undo / Redo 历史栈 (`util/EditorUndoManager.java`)
- **数据结构**：不可变快照 `EditorSnapshot(String title, String body, String styleSpansJson, int selStart, int selEnd, boolean focusOnTitle)`，双栈 `undoStack` / `redoStack`（最大深度 50，超限淘汰最旧项）。
- **入栈时机与防抖**：
  - 打开笔记加载完成后记录初始基线快照 `mLastCommittedSnapshot`；
  - **连续打字合并**：普通文本输入时做 600ms 防抖或词边界/换行/删除触发提交，避免“按一次撤销只退一个字母”；
  - **结构化操作立即入栈**：任何格式切换（H1/H2/B/I/U/S/高亮/清除格式）、待办/列表切换、插入分割线，执行前先提交当前态，执行后提交新态，保证单步可撤销/重做；
  - **IME 防护**：存在 `Spanned.SPAN_COMPOSING` 组合态期间不入栈；回放快照时置 `mIsReplayingUndo = true` 静音 `TextWatcher` 与待输入样式，避免触发自动续行或循环压栈，并立即调用 `RichTextSpanHelper.applySpans` + `TodoHelper.applyTodoCompletedSpans` 还原完整富文本与光标位置。
- 每次栈变更通知顶栏刷新 `btn_editor_undo` / `btn_editor_redo` 的 `enabled` 与透明度状态（可用 `1.0f`，不可用 `0.32f`）。

### 3.3 富文本能力收敛扩展 (`RichTextSpanHelper.java`)
- 新增两个专属隔离子类（严格遵守 `SPAN_COMPOSING` 隔离规范 §2.8）：
  - `TYPE_SUBHEADING = "H2"` -> `RichSubheadingSpan`（`RelativeSizeSpan(1.14f)` + 伪粗体，`SPAN_EXCLUSIVE_EXCLUSIVE`，行级切换，与 `H1` 互斥！）
  - `TYPE_STRIKETHROUGH = "S"` -> `RichStrikethroughSpan extends StrikethroughSpan`（独立于 `TodoStrikethroughSpan`，互不干扰！）
- 新增 `clearFormattingInSelectionOrLine(Editable editable, int selStart, int selEnd)`：
  - 若有非折叠选区，移除选区内所有 `Rich*Span`；若光标折叠，移除当前行的 `H1`/`H2` 及清空 `mPendingTypingStyles`，一键还原为干净正文。

### 3.4 编辑区信纸底纹 (`util/PaperPatternHelper.java`)
- 支持 3 种极简底纹模式（通过 `SharedPreferences("notepad_editor_prefs")` 持久化键 `"paper_pattern"`）：
  - `PATTERN_PLAIN = 0`（默认：纯净无纹，现代清爽）
  - `PATTERN_LINED = 1`（柔和极细横线，适配当前纸张深浅）
  - `PATTERN_DOTS = 2`（克制极细点阵网格）
- `LinedEditText.onDraw()` 根据当前模式轻量绘制，不产生额外分配（复用 `Paint`）。

### 3.5 编辑器顶栏与底部双形态二级菜单布局 (`note_editor.xml` + `NoteEditor.java`)
- **顶栏 (`R.id.editor_top_bar`，高 `52dp` + 状态栏 inset padding)**：
  - 左：`R.id.btn_editor_back`（`←`，48dp 触控区，调用既有返回保存/空笔记清理逻辑）
  - 中：`R.id.btn_editor_undo`（`↩`）与 `R.id.btn_editor_redo`（`↪`），居中成对排列
  - 右：`R.id.btn_editor_share`（未弹键盘时显示）、`R.id.btn_editor_more`（`⋮`，弹出 `PopupMenu` 挂载 `R.menu.editor_options_menu` 保持完整菜单路由兼容！）、`R.id.btn_editor_done`（键盘弹出或二级面板打开时显示「完成」，点击收起面板/键盘并即时保存）
  - 回收站只读态：隐藏撤销/重做/分享/完成，顶栏右侧显示「恢复」与「彻底删除」按钮，清晰防误操作。
- **元数据与分类行**：
  - 左侧合并呈现：`R.id.note_meta`（`时间 | 字数`）+ 分隔符 + `R.id.btn_category_chip`（`默认笔记本 ▾` 或当前分类名，保留原 ID 与测试契约）；
  - 右侧：`R.id.btn_editor_pin`（轻量图钉图标，点击即调用 `togglePinState()`，选中态高亮主题色）。
  - 下方保留紧凑可滚动标签条 `R.id.editor_tag_scroll` / `R.id.editor_tag_bar` / `R.id.btn_add_tag`。
- **正文滚动区**：
  - `note_title`（22sp 粗体无边框，像现代便签一样自然融入纸面）+ `note`（`LinedEditText`，底部保留动态留白，防止被悬浮胶囊遮挡）。
- **底部双形态一级栏 & 二级面板（防跳动核心状态机）**：
  - 状态枚举 `BottomPanelMode`：`NONE` / `FORMAT` / `APPEARANCE` / `INSERT`
  - **形态 A（键盘隐藏且 `panel == NONE`）**：显示居中悬浮圆角胶囊 `R.id.editor_floating_dock`（白底 24dp 圆角 + `6dp` elevation + 极细灰边，避让导航栏），含 4 个触控按钮：
    - `待办`（`toggleCurrentLineTodo`）、`格式`（切 `FORMAT`）、`外观`（切 `APPEARANCE`）、`+`（切 `INSERT`）
  - **形态 B（键盘弹出）**：隐藏悬浮胶囊，显示贴合键盘上方的通栏一级条 `R.id.editor_quick_bar`（保留此 ID 以兼容测试语义，位于底部容器上方），含 5 个入口：
    - `段落(H)`（弹出向上对齐的气泡浮层 `PopupWindow`：`H1 标题` / `H2 副标题` / `正文`）
    - `待办`（直接切换当前行 `☐`/`☑`）
    - `格式`（打开 `FORMAT` 二级面板并收起键盘）
    - `外观`（打开 `APPEARANCE` 二级面板并收起键盘）
    - `+`（打开 `INSERT` 二级面板并收起键盘）
  - **二级面板容器 (`R.id.editor_secondary_panel_container`)**：
    - 锁定高度策略：打开二级面板时将高度设为 `clamp(mLastImeNetHeightPx, 240dp, screenHeight * 0.45f)`（并在隐藏键盘前先预占位或同步切换），杜绝界面先塌陷再弹起的闪烁；
    - 三个子面板常驻布局树（通过 `View.VISIBLE` / `View.GONE` 切换），**保留全部关键按钮 ID**（`btn_format_heading`、`btn_format_subheading`、`btn_format_body`、`btn_format_bold`、`btn_format_italic`、`btn_format_underline`、`btn_format_strike`、`btn_format_highlight`、`btn_format_clear`、`btn_format_bullet`、`btn_format_number`、`btn_todo_toggle`、`btn_quick_divider`、`btn_quick_image`）以确保无障碍、点击逻辑与仪器测试高度可测！
    - 面板内顶部含标题（`格式` / `外观` / `添加`）与右侧 `×` 关闭按钮；系统返回键在面板展开时优先收起面板而非退出编辑器；点击正文输入框时自动收起面板并弹出键盘。
  - **视觉状态选择器保留 `StateListDrawable` 契约**：格式按钮全部保留 `<selector>` 根元素（`bg_editor_format_cell.xml`），且文字色为 stateful `ColorStateList`，兼顾美观与测试稳定性。

---

## 4. 并行开发文件归属矩阵（零冲突切分）

| Worker | 专属修改/新增文件 | 严禁触碰的文件 |
|---|---|---|
| **Worker 1 (`sidebar-cards`)** | `NotePad.java`, `CardColorHelper.java`, `NotebookHubDialog.java`, `NotesList.java`, `NoteCardRenderer.java`, `RandomWalkDialog.java`, `noteslist_item.xml`, `list_options_menu.xml`, `strings_cards_sidebar.xml`(新), `colors_cards.xml`(新), `res/drawable/card_*.xml`(新), `NotePadActivityTest.java` | `NoteEditor.java`, `RichTextSpanHelper.java`, `UiInsetsHelper.java`, `note_editor.xml`, `styles.xml`, `AndroidManifest.xml`, `strings_editor_format.xml`, `NoteEditorTest.java` |
| **Worker 2 (`editor-menus`)** | `AndroidManifest.xml`, `styles.xml`, `UiInsetsHelper.java`, `RichTextSpanHelper.java`, `EditorUndoManager.java`(新), `PaperPatternHelper.java`(新), `NoteEditor.java`, `note_editor.xml`, `editor_options_menu.xml`, `strings_editor_format.xml`, `colors_editor.xml`(新), `dimens_editor.xml`(新), `res/drawable/editor_*.xml`(新), `NoteEditorTest.java` | `NotePad.java`, `CardColorHelper.java`, `NotebookHubDialog.java`, `NotesList.java`, `NoteCardRenderer.java`, `RandomWalkDialog.java`, `noteslist_item.xml`, `list_options_menu.xml`, `NotePadActivityTest.java` |

> **合并后收口联调（主会话 / Verifier）**：
> 两分支独立通过构建、测试编译与 Lint 并合入主工作区后，由收口步骤把 `NoteEditor` 的「外观」二级面板色卡列表直接统一调用 `CardColorHelper.getAllThemes()`（消除重复色板常量），并运行全量离线门禁与仪器测试验证。
