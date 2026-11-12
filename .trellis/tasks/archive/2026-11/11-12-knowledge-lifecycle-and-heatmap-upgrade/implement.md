# Implementation Plan — Knowledge Lifecycle & Heatmap Upgrade

## Ordered Execution Checklist

### Step 1: Contract & Provider Schema v5 Upgrade
1. Update `app/src/main/java/com/example/android/notepad/NotePad.java`:
   - Add `COLUMN_NAME_STATUS = "status"`, `STATUS_ACTIVE = 0`, `STATUS_ARCHIVED = 1`, `STATUS_TRASHED = 2`, and `CONTENT_SHARE_IMAGE_URI_BASE`.
2. Update `app/src/main/java/com/example/android/notepad/NotePadProvider.java`:
   - Bump `DATABASE_VERSION` from `4` to `5`.
   - Register `COLUMN_NAME_STATUS` in `sNotesProjectionMap`.
   - Add `status INTEGER DEFAULT 0` in `onCreate()` and non-destructive `if (oldVersion < 5) ALTER TABLE ...` in `onUpgrade()` (removing destructive `oldVersion >= 4` drop).
   - Default `COLUMN_NAME_STATUS` to `STATUS_ACTIVE` in `insert()`.
   - Add `SHARE_IMAGE` URI matcher route (`share_image/#`), `getType()` returning `"image/png"`, and safe numeric-ID `openFile()` serving cached PNGs from `getCacheDir()`.

### Step 2: Extracted Domain, Utility & Rendering Modules
1. Create `data/NoteStatsHelper.java`: compute 112-day heatmap buckets, total active/archived counts, total chars, current streak, and todo completion percentage from cursor data.
2. Create `data/BackupRestoreHelper.java`: JSON v5 export/import with `status` field and backward-compatible v4 fallback (`optInt("status", STATUS_ACTIVE)`).
3. Create `util/TodoHelper.java`, `util/SearchHighlightHelper.java`, `util/CardColorHelper.java`: extract clean reusable logic from `NotesList` and `NoteEditor`.
4. Create `util/NoteCardRenderer.java` and `util/NoteShareHelper.java`: offscreen `StaticLayout` long-image PNG rendering (with 8000px height cap & OOM guard), preview dialog with "分享长图" / "复制文本分享", and `ACTION_SEND` image URI dispatch.

### Step 3: Custom Views & Interactive Widgets
1. Create `widget/HeatmapView.java`: pure `Canvas` 16×7 contribution heatmap with pre-allocated paints, 5-level emerald palette, month/weekday labels, and tap-to-filter day selection callback.
2. Create `widget/BatchActionBarView.java`: Memora-style bottom floating capsule bar (selected count, Select All, Archive/Restore, Color, Trash/Delete, Close).
3. Create `widget/RandomWalkDialog.java`: flomo-style random historical note review card dialog ("🎲 换一篇", "✏️ 编辑批注").

### Step 4: Layout, Resources & Activity Integration
1. Update `res/values/strings.xml`, `res/values/colors.xml`, and vector/shape drawables in `res/drawable/` (all user-facing strings externalized).
2. Update `res/layout/notes_list.xml` and `res/layout/noteslist_item.xml`:
   - Add collapsible Insights & Heatmap card panel (with active date-filter banner chip when a heatmap cell is selected) and Workspace switcher capsules (`活跃笔记 | 归档库 | 回收站`).
   - Add non-focusable `@+id/item_select_indicator` in `noteslist_item.xml`.
   - Add `@+id/batch_action_bar` floating capsule overlay at bottom of `notes_list.xml`.
3. Update `res/menu/list_options_menu.xml`, `res/menu/list_context_menu.xml`, `res/menu/editor_options_menu.xml`, and `res/layout/note_editor.xml` (adding quick-insert accessory bar: `☐ 待办`, `# 标签`, `🕒 时间`, `── 分割线`, `🖼️ 长图`).
4. Refactor `NotesList.java` and `NoteEditor.java` to wire all new capabilities while preserving every test-facing forwarding method and `NoteEditor$LinedEditText`.

### Step 5: Automated Tests & Engineering Documentation
1. Expand `NotePadProviderTest.java`, `NotePadActivityTest.java`, and `NoteEditorTest.java` to cover:
   - Schema v2/v4 -> v5 migration preserving data and defaulting `status = 0`.
   - Lifecycle transitions (`ACTIVE` -> `ARCHIVED` -> `TRASHED` -> `ACTIVE`) and workspace filtering.
   - `NoteStatsHelper` heatmap bucketing & streak calculation, and `NoteCardRenderer` offscreen bitmap generation + `openFile` URI resolution.
2. Write comprehensive Chinese engineering report `docs/需求分析与系统架构设计书.md` and update root `README.md`.

---

## Validation Commands & Gates

```bash
# 1. Clean debug APK build & resource verification
./gradlew assembleDebug

# 2. Compile main & androidTest sources (verifies all test contracts & imports)
./gradlew compileDebugSources compileDebugAndroidTestSources

# 3. Run unit tests
./gradlew test
```

## Risk & Rollback Points
- **Risk 1**: `ListView` item clicks blocked by new views in `noteslist_item.xml`.
  - *Mitigation*: Keep `descendantFocusability="blocksDescendants"` on root, `clickable="false"` on selection icon, and `setFocusable(false)` on `btn_item_pin`.
- **Risk 2**: Breaking `testDeleteNoteById` in `NotePadActivityTest`.
  - *Mitigation*: Keep `deleteNoteById(long)` performing physical deletion for test compatibility, while routing UI "移入回收站" actions through `moveNoteToTrash(long)` (and permanent delete in Trash view through `deleteNoteById`).
