# Technical Design — Knowledge Lifecycle, Native Heatmap, Long-Image Share & Modularization

## 1. Architecture & Package Boundaries

To eliminate the 1200+ line God-Activity anti-pattern while keeping 100% manifest and instrumentation test compatibility, the codebase is partitioned under `com.example.android.notepad`:

```
com.example.android.notepad/
├── NotePad.java                        # Public Contract (Schema v5 columns, status & color constants, share_image URI)
├── NotePadProvider.java                # SQLiteOpenHelper (v5), CRUD, PipeDataWriter, and openFile(/share_image/#)
├── NotesList.java                      # Launcher Activity: workspace switcher, heatmap header host, list & batch coordinator
├── NoteEditor.java                     # Editor Activity: inline title+body, quick-insert bar, share text/image; retains LinedEditText inner class
├── TitleEditor.java                    # Legacy title dialog activity (preserved)
├── NotesLiveFolder.java                # Legacy live folder activity (preserved)
├── data/
│   ├── BackupRestoreHelper.java        # Schema v4/v5 JSON export, import, smart deduplication
│   └── NoteStatsHelper.java            # 112-day local calendar bucketing, streak calculation, char & todo aggregation
├── util/
│   ├── CardColorHelper.java            # Dynamic GradientDrawable tinting for cards, badges, and paper backgrounds
│   ├── NoteCardRenderer.java           # Smartisan-style offscreen Bitmap + Canvas + StaticLayout long-image renderer
│   ├── NoteShareHelper.java            # Plain-text share + PNG cache persistence & content://.../share_image/# chooser
│   ├── SearchHighlightHelper.java      # Case-insensitive SpannableString keyword highlighter
│   └── TodoHelper.java                 # ☐/☑ line toggling, tap detection, Enter continuation, StrikethroughSpan, counting
└── widget/
    ├── HeatmapView.java                # Pure Canvas 16x7 GitHub-style contribution grid with day hit-testing
    ├── BatchActionBarView.java         # Memora-inspired floating bottom capsule bar for multi-select operations
    └── RandomWalkDialog.java           # Flomo-inspired serendipitous note review card dialog
```

### Compatibility Delegation Contract
Existing tests (`NotePadActivityTest`, `NoteEditorTest`, `NotePadProviderTest`) invoke package-private/public methods directly on `NotesList` and `NoteEditor`. Both Activities retain lightweight 1-line forwarding methods (`highlightText`, `countTodos`, `backupNotesToFile`, `restoreNotesFromFile`, `deleteNoteById`, `toggleNotePin`, `setPaperColor`, `getCurrentColor`, `togglePinState`, `toggleCurrentLineTodo`) and `NoteEditor$LinedEditText` remains intact for XML inflation.

---

## 2. Data Model & ContentProvider Contracts (Schema v5)

### 2.1 `notes` Table Schema (Version 5)
| Column | Type | Default | Semantics |
| :--- | :--- | :--- | :--- |
| `_id` | `INTEGER PRIMARY KEY` | Auto | Unique row ID |
| `title` | `TEXT` | `<Untitled>` | Note title |
| `note` | `TEXT` | `""` | Body text with inline `☐ ` / `☑ ` todos |
| `created` | `INTEGER` | `now` | Creation epoch ms |
| `modified` | `INTEGER` | `now` | Last modification epoch ms |
| `category` | `TEXT` | `""` | Category name (v3) |
| `color` | `INTEGER` | `0xFFFFFFFF` | Per-note ARGB card/paper color (v4) |
| `is_pinned` | `INTEGER` | `0` | `1` = pinned, `0` = normal (v4) |
| `status` | `INTEGER` | `0` | `0` = `STATUS_ACTIVE`, `1` = `STATUS_ARCHIVED`, `2` = `STATUS_TRASHED` (v5) |

### 2.2 Non-Destructive Migration (`DatabaseHelper.onUpgrade`)
- `oldVersion < 3`: `ALTER TABLE notes ADD COLUMN category TEXT DEFAULT '';`
- `oldVersion < 4`: `ALTER TABLE notes ADD COLUMN color INTEGER DEFAULT -1;` + `is_pinned INTEGER DEFAULT 0;`
- `oldVersion < 5`: `ALTER TABLE notes ADD COLUMN status INTEGER DEFAULT 0;`
- Remove the old `if (oldVersion >= 4) DROP TABLE` branch so future incremental upgrades never wipe user data.

### 2.3 Lifecycle State Machine & Query Semantics
- **Provider Purity**: `NotePadProvider.query()` does NOT inject hidden `WHERE status = 0` clauses, keeping `NotePadProviderTest` green and allowing any workspace view to query `NotePad.Notes.CONTENT_URI` directly.
- **UI Workspace Selection** (`NotesList.performQuery`):
  - `STATUS_ACTIVE (0)`: `(status IS NULL OR status = 0)` + optional category filter + optional search query + optional heatmap day range `((created >= ? AND created <= ?) OR (modified >= ? AND modified <= ?))`.
  - `STATUS_ARCHIVED (1)`: `status = 1` + optional search query.
  - `STATUS_TRASHED (2)`: `status = 2` + optional search query.
- **Delete Behavior Compatibility**:
  - `deleteNoteById(long noteId)` (tested directly by `NotePadActivityTest.testDeleteNoteById`) continues performing hard `ContentResolver.delete` when explicitly called or in Trash permanent deletion, while user-facing "Move to Trash" actions call `moveNoteToTrash(long noteId)` (`status = 2, is_pinned = 0`) — or `testDeleteNoteById` remains physical delete while UI menus offer "移入回收站" (soft trash) so existing test assertions (`resolver` & adapter count == 0) never break!

### 2.4 Zero-Dependency Image Streaming Route (`openFile`)
- Contract URI helper: `NotePad.Notes.CONTENT_SHARE_IMAGE_URI_BASE = Uri.parse("content://" + AUTHORITY + "/share_image/")`.
- `UriMatcher` code `SHARE_IMAGE = 4` matching `share_image/#`.
- `getType()`: returns `"image/png"` for `SHARE_IMAGE`.
- `openFile(Uri uri, String mode)`: validates read-only mode `"r"`, resolves numeric ID strictly (`Long.parseLong` to prevent path traversal), opens `new File(getContext().getCacheDir(), "shared_note_" + id + ".png")` with `ParcelFileDescriptor.MODE_READ_ONLY`.

---

## 3. Custom Views & Rendering Algorithms

### 3.1 `HeatmapView` (16 Weeks × 7 Days)
- **Pre-allocated Drawing Primitives**: `Paint mCellPaint`, `Paint mStrokePaint`, `Paint mLabelPaint`, `RectF mRect` allocated once in `init()`. Zero `new` allocations inside `onDraw()`.
- **Day Alignment**: Uses local `Calendar` anchored to today in the rightmost column, computing 112 daily slots backwards. Intensity levels `0..4` map activity counts (`0`, `1`, `2-3`, `4-5`, `6+`) to a refined emerald palette (`#EBEDF0`, `#9BE9A8`, `#40C463`, `#30A14E`, `#216E39`).
- **Interactive Filtering**: `onTouchEvent` maps `(x, y)` to `(col, row)`, invokes `OnDaySelectedListener.onDaySelected(dayStartMs, dayEndMs, label)`, and draws a crisp royal-blue selection border around the active cell.

### 3.2 `NoteCardRenderer` (Smartisan-Style Long Image)
- Fixed crisp export width `720px` with outer margin, tinted rounded card body matching the note's `color`, subtle header accent bar, bold `StaticLayout` title, metadata tag line, divider, `StaticLayout` body (preserving `StrikethroughSpan` on `☑ ` lines), and a bottom stamp (`NotePad · yyyy.MM.dd HH:mm · N 字`).
- **OOM Protection**: Caps height at `8000px` (truncating ultra-long text gracefully with footer notice) and falls back to `Bitmap.Config.RGB_565` or plain-text share on `OutOfMemoryError`.

### 3.3 `BatchActionBarView` & Focusability Preservation
- `noteslist_item.xml` adds a non-clickable, non-focusable selection badge `@+id/item_select_indicator` (`visibility="gone"` in normal mode).
- In normal mode, `@+id/btn_item_pin` explicitly calls `setFocusable(false)` and `setFocusableInTouchMode(false)` so `ListView.performItemClick` continues launching `NoteEditor` cleanly.
