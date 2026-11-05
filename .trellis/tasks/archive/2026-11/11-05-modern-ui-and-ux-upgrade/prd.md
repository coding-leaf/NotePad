# NotePad 现代化 UI 与交互逻辑升级

## Goal

在纯原生 Android SDK (API 11–23) 架构下，将 NotePad 的视觉与交互体验全面升级为现代化云笔记风格：实现顶部状态栏与 ActionBar 的 Material 浅色现代化统一、移除常驻胶囊搜索框保持顶栏简洁、提供右下角固定 `+` 号悬浮新建按钮（FAB）、将“编辑”与“删除”快捷操作直接迁移至每张笔记卡片右侧，并将 `NoteEditor` 升级为“标题+正文同屏一体化编辑 + 实时字数/时间状态栏 + 护眼纸张背景色切换”。

## Confirmed User Decisions

1. **许可 1（全局 Material 现代化视觉与顶部状态栏）**：
   - 定制 `res/values/styles.xml`（使用 `android:Theme.Material.Light.DarkActionBar` 或 `android:Theme.Material.Light` 定制配色），实现现代化的顶部状态栏（`android:statusBarColor`）与扁平化顶栏，消除老旧黑边与 Holo 蓝线。
   - 笔记卡片支持柔和的按压点击态反馈。
2. **许可 2（主界面 `NotesList` 布局与卡片右侧操作）**：
   - **反驳常驻胶囊搜索框**：不在列表上方放置常驻胶囊搜索栏，继续使用现代化顶栏右上角的搜索图标展开 `SearchView`，并支持顶栏排序切换（按修改时间、创建时间、标题排序）与空状态提示视图（`@android:id/empty`）。
   - **右下角固定 `+` 号悬浮新建按钮（FAB）**：在主界面右下角固定圆形蓝色 `+` 按钮（`@+id/fab_add`），点击直接新建笔记。
   - **编辑与删除迁移到笔记卡片右侧**：在每张笔记卡片（`noteslist_item.xml`）右侧提供独立的**编辑按钮（`@+id/btn_item_edit`）**与**删除按钮（`@+id/btn_item_delete`）**。点击编辑按钮直接进入该笔记编辑页；点击删除按钮弹出轻量确认对话框（或支持直接确认删除）安全移除该笔记，无需长按才能操作。
3. **许可 3（编辑器 `NoteEditor` 同屏标题编辑与护眼纸张背景）**：
   - **标题 + 正文同屏一体化编辑**：在 `note_editor.xml` 顶部直接提供大号加粗标题输入框（`@+id/note_title`），中部展示实时修改时间与字数统计（`@+id/note_meta`，如 `2026.11.05 15:30 · 128 字`），下方为舒适内边距的正文编辑区（`@+id/note`）。
   - **护眼纸张背景色切换**：编辑器顶栏提供背景色切换入口（支持纯白 `#FFFFFF`、暖米黄 `#FDF8E7`、护眼绿 `#E8F5E9`、极客浅蓝 `#EBF3FF`），使用 `SharedPreferences` 持久化笔记/全局背景色偏好，并在编辑器内实时生效。
   - **删除防误触确认**：在列表卡片右侧删除或编辑器内点击删除时，提供确认提醒，防止误触丢失笔记。

## Requirements

### R1: 现代化主题与顶部状态栏 (`res/values/styles.xml`, `AndroidManifest.xml`)
- 新增 `app/src/main/res/values/styles.xml`，基于系统 `@android:style/Theme.Material.Light`（API 21+ 原生支持，compileSdk 23）定义 `AppTheme`：
  - `android:colorPrimary`：现代云笔记白/浅灰蓝顶栏或清爽品牌蓝 `#2563EB` / `#3B82F6`
  - `android:colorPrimaryDark`（顶部状态栏颜色 `android:statusBarColor`）：与顶栏协调的沉浸色（如 `#1D4ED8` 或浅色状态栏配深色顶栏）
  - `android:colorAccent`：`#3B82F6`
- 将 `NotesList` 和 `NoteEditor` 统一应用该现代主题。

### R2: 主界面固定 `+` 号按钮、空状态与卡片右侧编辑/删除 (`notes_list.xml`, `noteslist_item.xml`, `NotesList.java`)
- **主界面容器布局 (`app/src/main/res/layout/notes_list.xml`)**：
  - 使用 `FrameLayout` / `RelativeLayout` 承载 `ListView (@android:id/list)`、空状态提示视图 `LinearLayout (@android:id/empty)` 以及右下角固定悬浮新建按钮 `ImageButton / TextView (@+id/fab_add)`。
  - **禁止**在列表顶部放置常驻胶囊搜索框；搜索入口保持在顶栏 ActionBar 的 `R.id.menu_search`。
  - 顶栏菜单新增排序子菜单或选项（按修改时间降序、按创建时间降序、按标题 A–Z）。
- **笔记卡片右侧操作区 (`app/src/main/res/layout/noteslist_item.xml`)**：
  - 卡片内部采用左右分栏或顶部右侧操作区设计：左侧主信息区（蓝色文档图标 + 单行加粗标题 `@android:id/text1` + 两行摘要 `@+id/text_content` + 时间戳 `@+id/text_time`），**右侧固定放置“编辑”图标按钮（`@+id/btn_item_edit`）与“删除”图标按钮（`@+id/btn_item_delete`）**。
  - 注意设置按钮 `android:focusable="false"` 与 `android:focusableInTouchMode="false"`，确保既能独立响应右侧编辑/删除按钮点击，又不阻塞整张卡片的 `onListItemClick` 和长按上下文菜单。
  - 点击 `btn_item_edit`：直接触发打开/编辑该条笔记（等同于点击卡片进入编辑）。
  - 点击 `btn_item_delete`：弹出确认对话框（含“删除”与“取消”按钮），确认后从 `ContentResolver` 删除该笔记并刷新列表。

### R3: 编辑器同屏标题+正文、实时字数统计与护眼背景色切换 (`note_editor.xml`, `NoteEditor.java`)
- **一体化编辑布局 (`app/src/main/res/layout/note_editor.xml`)**：
  - 顶部：无边框大号加粗标题输入框 `EditText (@+id/note_title)`（hint 为 `@string/hint_note_title`，单行或自适应）。
  - 第二行：元信息栏 `TextView (@+id/note_meta)`，展示最后修改时间与当前正文字数（随输入实时更新，如 `2026.11.05 15:30  |  字数: 42`）。
  - 分割线：1dp 柔和浅灰分割线。
  - 主体：优化后的 `NoteEditor$LinedEditText (@+id/note)`（16dp 舒适内边距，17sp 字号，淡雅柔和行线）。
- **同屏保存逻辑 (`NoteEditor.java`)**：
  - 打开已有笔记或新建笔记时，同时加载标题到 `mTitleText`、正文到 `mText`。
  - 若用户在 `mTitleText` 输入了自定义标题，保存时直接使用用户输入的标题；若 `mTitleText` 为空且正文非空，自动截取正文前 30 字符作为标题；若均为空且点击显式保存，保留默认 `<Untitled>` 标题。
  - 保留原有 `TitleEditor` Activity 及其 Intent Filter，确保外部调用及已有测试 100% 兼容。
- **护眼纸张背景色切换**：
  - 在 `editor_options_menu.xml` 中增加背景切换菜单项 `@+id/menu_bg_color`，点击弹出 4 种现代护眼纸张配色选择（纯白、暖米黄、护眼绿、极客蓝），选中后立即切换编辑器背景并持久化保存。

## Acceptance Criteria

- [ ] **AC1（现代化状态栏与主题）**：应用采用 Material Light 现代配色，顶部状态栏与 ActionBar 视觉统一，无老式 Holo 黑框或突兀蓝线。
- [ ] **AC2（无常驻胶囊框 + 固定 `+` 号悬浮按钮）**：主界面顶部无冗余胶囊搜索框（通过顶栏搜索图标检索），右下角有固定圆形蓝色 `+` 悬浮按钮，点击即可新建笔记；列表为空时展示友好空状态提示。
- [ ] **AC3（卡片右侧编辑与删除）**：每张笔记卡片右侧清晰展示“编辑”和“删除”图标按钮；点击编辑进入该笔记编辑页，点击删除可删除对应笔记，且整张卡片本身的点击与长按依然正常工作。
- [ ] **AC4（同屏标题+正文编辑与字数统计）**：进入 `NoteEditor` 可在同一屏幕直接修改标题和正文，顶部实时显示修改时间与字数统计，退出或点保存后标题与正文同步更新到列表卡片。
- [ ] **AC5（护眼纸张背景切换）**：编辑器内可一键切换至少 4 种护眼纸张底色并持久生效。
- [ ] **AC6（构建与全部测试通过）**：`./gradlew assembleDebug test compileDebugAndroidTestSources` 及模拟器 `connectedDebugAndroidTest` 全部通过。
