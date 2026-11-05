# Technical Design: NotePad 现代化 UI 与交互逻辑升级

## 1. Architecture & Compatibility

- **Pure Platform SDK (API 11–23)**：继续严格保持零第三方依赖。因为 `compileSdkVersion` 与 `targetSdkVersion` 均为 23，可直接使用 Android 5.0+ 原生 `@android:style/Theme.Material.Light.DarkActionBar` 及 `android:statusBarColor`、`android:elevation` 等原生属性（并在 `minSdkVersion` 兼容范围内安全回退）。
- **Database Schema 不变**：无需修改 `NotePadProvider` 的 SQLite 表结构，确保 `NotePadProviderTest` 零风险。纸张背景色配置通过 `SharedPreferences ("notepad_prefs")` 按笔记 URI/ID 或全局保存，并在列表中可选展示细腻色彩反馈。

## 2. Component Design

### 2.1 Theme & Status Bar (`res/values/styles.xml`)
- 定义 `AppTheme` 继承 `@android:style/Theme.Material.Light.DarkActionBar`：
  - `android:colorPrimary`: `#2563EB`（现代皇家蓝顶栏）
  - `android:colorPrimaryDark`: `#1D4ED8`（沉浸式深蓝顶部状态栏）
  - `android:colorAccent`: `#3B82F6`
  - `android:windowBackground`: `#F4F6F9`

### 2.2 `NotesList` Layout, FAB & Right-Side Item Actions
1. **`res/layout/notes_list.xml`**：
   - 根布局为 `FrameLayout`（背景 `#F4F6F9`）：
     - `ListView (@android:id/list)`：`paddingTop="8dp"`, `paddingBottom="80dp"`, `clipToPadding="false"`（避免底部卡片被右下角 FAB 遮挡）。
     - `LinearLayout (@android:id/empty)`：居中显示空文档图标与提示文字。
     - `ImageButton (@+id/fab_add)`：`layout_gravity="bottom|right"`, `layout_margin="20dp"`, `width="56dp"`, `height="56dp"`，背景 `@drawable/bg_fab_add`（圆形品牌蓝 `#2563EB`），图标为白色 `+` 号（`@drawable/ic_fab_plus`）。
2. **`res/layout/noteslist_item.xml` 卡片右侧编辑/删除按钮**：
   - 卡片主体 `LinearLayout` 设为水平方向（`orientation="horizontal"`, `gravity="center_vertical"`）：
     - **左侧主内容区**（`layout_width="0dp"`, `layout_weight="1"`）：包含顶部行（蓝色文档图标 + `@android:id/text1` 标题）、中部两行摘要 `@+id/text_content`、底部时间戳 `@+id/text_time`。
     - **右侧操作列**（`layout_width="wrap_content"`, `orientation="horizontal"`, `gravity="center_vertical"`, `layout_marginLeft="8dp"`）：
       - `ImageButton (@+id/btn_item_edit)`：`36dp x 36dp`，圆角浅蓝/透明背景，绘制现代钢笔编辑图标 `@drawable/ic_action_edit`，设置 `focusable="false"`, `focusableInTouchMode="false"`。
       - `ImageButton (@+id/btn_item_delete)`：`36dp x 36dp`，圆角浅红/透明背景，绘制现代垃圾桶删除图标 `@drawable/ic_action_delete`，设置 `focusable="false"`, `focusableInTouchMode="false"`。
3. **`NotesList.java` 交互绑定**：
   - 在 `onCreate()` 中调用 `setContentView(R.layout.notes_list)`。
   - 绑定 `fab_add` 点击事件执行 `startActivity(new Intent(Intent.ACTION_INSERT, getIntent().getData()))`。
   - 在自定义 `SimpleCursorAdapter.bindView()` 中读取当前行 `final long noteId = cursor.getLong(0)`：
     - `btn_item_edit.setOnClickListener`：构造 `Uri noteUri = ContentUris.withAppendedId(getIntent().getData(), noteId)`，启动 `ACTION_EDIT`。
     - `btn_item_delete.setOnClickListener`：调用 `confirmAndDeleteNote(noteId, title)`，弹出 `AlertDialog` 确认后调用 `getContentResolver().delete(noteUri, null, null)` 并调用 `performQuery(mCurrentQuery)` 刷新列表。
   - 顶栏增加排序选项（`R.id.menu_sort`）：支持在 `modified DESC`、`created DESC`、`title COLLATE LOCALIZED ASC` 之间切换。

### 2.3 `NoteEditor` Unified Title + Body & Paper Themes
1. **`res/layout/note_editor.xml`**：
   - 根容器 `LinearLayout (@+id/editor_root)`（垂直方向，支持动态切换纸张背景色）：
     - `EditText (@+id/note_title)`：单行加粗标题输入（`20sp`, `textStyle="bold"`, `textColor="#1D2129"`, `background="@android:color/transparent"`）。
     - `TextView (@+id/note_meta)`：显示最后修改时间与实时字数统计（`12sp`, `textColor="#86909C"`）。
     - `View`：`1dp` 分割线 `#E5E8EF`。
     - `NoteEditor$LinedEditText (@+id/note)`：`layout_width="match_parent"`, `layout_height="0dp"`, `layout_weight="1"`，优化行线颜色为柔和浅灰 `#4094A3B8`，字号 `17sp`，行高舒适。
2. **`NoteEditor.java` 同步保存与字数监听**：
   - `mTitleText = (EditText) findViewById(R.id.note_title)`，`mMetaText = (TextView) findViewById(R.id.note_meta)`。
   - 为 `mText` 添加 `TextWatcher`，实时更新 `mMetaText` 中的字符计数。
   - 在 `onResume()` 中：读取 Cursor 的 `COLUMN_NAME_TITLE` 与 `COLUMN_NAME_NOTE`。如果是刚新建的 `STATE_INSERT` 且标题等于默认 `<Untitled>`，则 `mTitleText` 留空显示 hint（“输入标题...”），方便用户直接输入；若用户未填标题但填了正文，`updateNote` 自动取正文前 30 字作为标题；若用户填写了 `mTitleText`，则优先将 `mTitleText.getText().toString().trim()` 保存至 `COLUMN_NAME_TITLE`。
   - 空笔记判断：当 `mText` 和 `mTitleText` 均为空且未点显式 Save 时，按返回键自动丢弃并提示 `nothing_to_save`；若用户在标题或正文任一处输入了内容，或点击了 Save，均正常保存。
