# Implementation Plan — UI Information Architecture, Notebook Hub & Menu Purification

## Ordered Steps

1. **String Copywriting Purification (`res/values/strings.xml`)**:
   - Unify all `便签` -> `笔记`, `归档库` -> `已归档`, `回收站` -> `最近删除` across titles, empty states, toasts, dialogs, batch dock, and menus.
   - Add strings for `NotebookHubDialog` (`笔记本`, `我的笔记本`, `新建`, `默认笔记本（未分类）`, `返回全部笔记`, etc.) and `InsightsHeatmapDialog` (`数据统计与热力图`, `筛选当天笔记`, etc.).

2. **Custom Drawable & Dialog Widgets**:
   - Create `res/drawable/ic_notebook_hub.xml` (clean notebook icon compatible with API 11–23).
   - Update `widget/HeatmapView.java`: ensure right-side stroke/padding safety so column 15 (16th column) never clips at container edge.
   - Create `widget/NotebookHubDialog.java`: ColorOS-style grouped card directory dialog showing live counts for `全部笔记`, `我的笔记本` (with `新建` notebook creation persisted in `SharedPreferences` + DB categories), `默认笔记本（未分类）`, `已归档`, and `最近删除`.
   - Create `widget/InsightsHeatmapDialog.java`: secondary-menu dialog hosting the 4 knowledge metrics + `HeatmapView` + one-tap date filter callback.

3. **Main Screen Layout & `NotesList.java` Integration**:
   - Refactor `res/layout/notes_list.xml`:
     - Remove `workspace_bar`, `insights_toggle_bar`, and `insights_container`.
     - Build unified top row with `btn_notebook_hub` + `category_filter_bar` (Active mode) / `workspace_banner_bar` (Archived/Trashed mode).
     - Keep slim `filter_date_banner` below top row (`visibility="gone"` unless date filter active).
     - Move `@android:id/empty` inside `@+id/list_content_container` wrapping `@android:id/list`.
   - Refactor `res/menu/list_options_menu.xml` & `res/menu/list_context_menu.xml` and `NotesList.java` menu preparation/selection logic per the strict state matrix.

4. **Editor Deduplication & Trashed-Note Guard (`note_editor.xml`, `editor_options_menu.xml`, `NoteEditor.java`)**:
   - Merge duplicate todo button in `note_editor.xml` while keeping `R.id.btn_todo_toggle`.
   - Remove redundant `menu_category` and `menu_share_image` from `editor_options_menu.xml`; add `menu_restore_note` for trashed notes and context-gate menu items in `NoteEditor.onPrepareOptionsMenu()`.

5. **Tests & Documentation Sync**:
   - Update/expand `NotePadActivityTest.java` and `NoteEditorTest.java` to verify empty-state scoping, workspace/notebook hub filtering, context-sensitive menu visibility across Active/Archived/Recently Deleted spaces, and editor layout invariants.
   - Sync `README.md` and `docs/需求分析与系统架构设计书.md` with the refined Notebook Hub + secondary Insights architecture.
   - Run `./gradlew assembleDebug lintDebug compileDebugSources compileDebugAndroidTestSources test`.
