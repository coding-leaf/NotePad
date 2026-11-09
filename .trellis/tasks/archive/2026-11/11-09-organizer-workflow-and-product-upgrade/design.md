# Technical Design: 面向高效任务与学习/工作整理者的产品化升级

## 1. Architecture & Compatibility Constraints

- **Pure Platform SDK (API 11–23)**: Strictly zero external dependencies (`app/build.gradle` remains dependency-free). Uses `org.json.JSONArray` and `org.json.JSONObject` (built into Android Platform SDK since API 1) for backup/restore serialization, `android.graphics.drawable.GradientDrawable` for dynamic per-note card coloring, and `android.text.style.StrikethroughSpan` for completed todo items.
- **Database Evolution (Schema v3 -> v4)**: Backward-compatible `ALTER TABLE` migration in `NotePadProvider.DatabaseHelper`.

---

## 2. Database & Contract Layer (`NotePad.java`, `NotePadProvider.java`)

### 2.1 Public Contract Constants (`NotePad.Notes`)
Add the following constants to `NotePad.Notes`:
```java
/**
 * Column name for the note's background color (ARGB integer)
 * <P>Type: INTEGER</P>
 */
public static final String COLUMN_NAME_COLOR = "color";

/**
 * Column name for whether the note is pinned to the top of the list (1 = pinned, 0 = unpinned)
 * <P>Type: INTEGER</P>
 */
public static final String COLUMN_NAME_IS_PINNED = "is_pinned";

// Standard Paper / Card Color Palette Constants
public static final int COLOR_DEFAULT_WHITE = 0xFFFFFFFF;
public static final int COLOR_WARM_YELLOW   = 0xFFFDF8E7;
public static final int COLOR_EYE_GREEN     = 0xFFE8F5E9;
public static final int COLOR_GEEK_BLUE     = 0xFFEBF3FF;
public static final int COLOR_CORAL_PINK    = 0xFFFFF1F2;

public static final String DEFAULT_SORT_ORDER = "is_pinned DESC, modified DESC";
```

### 2.2 SQLite Schema v4 & Non-Destructive Upgrade (`NotePadProvider.java`)
- Bump `DATABASE_VERSION = 4`.
- Register `COLUMN_NAME_COLOR` and `COLUMN_NAME_IS_PINNED` in `sNotesProjectionMap`.
- `onCreate(SQLiteDatabase db)`:
  ```sql
  CREATE TABLE notes (
      _id INTEGER PRIMARY KEY,
      title TEXT,
      note TEXT,
      created INTEGER,
      modified INTEGER,
      category TEXT DEFAULT '',
      color INTEGER DEFAULT -1,
      is_pinned INTEGER DEFAULT 0
  );
  ```
- `onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion)`:
  ```java
  if (oldVersion < 3) {
      db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
              + NotePad.Notes.COLUMN_NAME_CATEGORY + " TEXT DEFAULT '';");
  }
  if (oldVersion < 4) {
      db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
              + NotePad.Notes.COLUMN_NAME_COLOR + " INTEGER DEFAULT " + NotePad.Notes.COLOR_DEFAULT_WHITE + ";");
      db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
              + NotePad.Notes.COLUMN_NAME_IS_PINNED + " INTEGER DEFAULT 0;");
  }
  ```
- `insert()` default values:
  - If `!values.containsKey(COLUMN_NAME_COLOR)`, set `NotePad.Notes.COLOR_DEFAULT_WHITE` (`0xFFFFFFFF`).
  - If `!values.containsKey(COLUMN_NAME_IS_PINNED)`, set `0`.

---

## 3. UI & Interaction Layer Design

### 3.1 Static Projections & Index Alignment
In both `NotesList.java` and `NoteEditor.java`:
```java
private static final String[] PROJECTION = new String[] {
        NotePad.Notes._ID,                          // 0
        NotePad.Notes.COLUMN_NAME_TITLE,            // 1
        NotePad.Notes.COLUMN_NAME_NOTE,             // 2
        NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,// 3
        NotePad.Notes.COLUMN_NAME_CATEGORY,         // 4
        NotePad.Notes.COLUMN_NAME_COLOR,            // 5
        NotePad.Notes.COLUMN_NAME_IS_PINNED         // 6
};
private static final int COLUMN_INDEX_ID = 0;
private static final int COLUMN_INDEX_TITLE = 1;
private static final int COLUMN_INDEX_NOTE = 2;
private static final int COLUMN_INDEX_MODIFICATION_DATE = 3;
private static final int COLUMN_INDEX_CATEGORY = 4;
private static final int COLUMN_INDEX_COLOR = 5;
private static final int COLUMN_INDEX_IS_PINNED = 6;
```

### 3.2 Horizontal Category Filter Bar (`notes_list.xml`, `NotesList.java`)
- **Layout Structure (`notes_list.xml`)**:
  - Wrap top bar + list area in a vertical layout or offset `ListView` below a `HorizontalScrollView (@+id/category_filter_bar)` of height `48dp` with horizontal padding `12dp`.
  - Inside `category_filter_bar`: `LinearLayout (@+id/category_chips_container)` with `orientation="horizontal"` and `gravity="center_vertical"`.
- **Dynamic Chip Rendering (`refreshCategoryFilterBar()`)**:
  - Query distinct non-empty categories from `NotePad.Notes.CONTENT_URI`.
  - Always add chip 0: **「全部笔记」** (`categoryFilter == null`).
  - Add a chip for each custom category in sorted order. If `mCurrentCategory` is a custom category that was just emptied/deleted, automatically reset `mCurrentCategory = null` so the user is never stranded in a dead filter.
  - Add trailing chip: **「未分类」** (`categoryFilter.equals("")`).
  - Selected chip styling: pill `GradientDrawable` with fill `0xFF2563EB` (Royal Blue) and white bold text `0xFFFFFFFF`.
  - Unselected chip styling: pill `GradientDrawable` with fill `0xFFFFFFFF`, `1dp` stroke `0xFFD8E0EA`, and slate text `0xFF475569`.

### 3.3 Pinned Section Grouping & Right-Side Pin Toggle (`NotesList.java`, `noteslist_item.xml`)
- **Sort Order Prefix**:
  - Whatever secondary sort order the user selects (`modified DESC`, `created DESC`, `title COLLATE LOCALIZED ASC`, or `color ASC, modified DESC`), `NotesList` prefixes the query sort order with `NotePad.Notes.COLUMN_NAME_IS_PINNED + " DESC, "`.
- **Section Header Calculation in `bindView()`**:
  - Read `boolean isPinned = cursor.getInt(COLUMN_INDEX_IS_PINNED) != 0`.
  - If `isPinned`:
    - Show `@+id/text_month_header` with text `getString(R.string.pinned_section_header)` (`"📌 置顶笔记"`) **only** when `position == 0`; for `position > 0` where row is still pinned, hide header (`View.GONE`).
  - If `!isPinned`:
    - When secondary sort is by modification date: check if `position == 0` OR previous row was pinned (`prevIsPinned`) OR `!currentMonth.equals(prevMonth)`. If so, display `currentMonth` (`yyyy年MM月`); otherwise `View.GONE`.
- **Right-Side Pin Action Button (`@+id/btn_item_pin`)**:
  - Replaces `@+id/btn_item_delete` in `noteslist_item.xml`.
  - Displays `@drawable/ic_pin_active` (filled blue pin) when `isPinned` is true, or `@drawable/ic_pin_inactive` (subtle gray outline pin) when false.
  - Sets `setFocusable(false)` and `setFocusableInTouchMode(false)` so item clicks and long-presses work seamlessly.
  - Clicking toggles `COLUMN_NAME_IS_PINNED` (`0 <-> 1`) via `getContentResolver().update(...)` and refreshes the list.
- **Safe Delete Convergence**:
  - Context menu (`list_context_menu.xml`) includes:
    - `@+id/context_open` (打开)
    - `@+id/context_pin` (置顶 / 取消置顶 — dynamically titled in `onCreateContextMenu`)
    - `@+id/context_share` (分享笔记)
    - `@+id/context_copy` (复制)
    - `@+id/context_delete` (删除 — invokes `confirmAndDeleteNote(info.id, title)` with confirmation dialog).

### 3.4 Per-Note Color Card & Color Sorting (`NotesList.java`, `NoteEditor.java`)
- **Card Dynamic Tinting (`applyCardColor(View cardContainer, int color)`)**:
  - Creates a rounded `GradientDrawable` (`12dp` corner radius) for `card_container`:
    - White (`0xFFFFFFFF`): fill `0xFFFFFFFF`, stroke `1dp` `0xFFE5E8EF`
    - Warm Yellow (`0xFFFDF8E7`): fill `0xFFFDF8E7`, stroke `1dp` `0xFFF5E1A4`
    - Eye Green (`0xFFE8F5E9`): fill `0xFFE8F5E9`, stroke `1dp` `0xFFB7E1CD`
    - Geek Blue (`0xFFEBF3FF`): fill `0xFFEBF3FF`, stroke `1dp` `0xFFBFDBFE`
    - Coral Pink (`0xFFFFF1F2`): fill `0xFFFFF1F2`, stroke `1dp` `0xFFFECDD3`
- **Editor Color Persistence**:
  - `NoteEditor` stores `mCurrentColor` (initialized from `COLUMN_INDEX_COLOR` in `onResume()`, defaulting to `COLOR_PAPER_WHITE`).
  - Calling `setPaperColor(int color, boolean persist)` updates `mCurrentColor`, tints `mRootView`, and immediately persists `COLUMN_NAME_COLOR` to `mUri` if `persist` is true.

### 3.5 Mixed Text + Todo Checklist Engine (`NoteEditor.java`, `NotesList.java`)
- **Todo Markers**:
  - Unchecked prefix: `"☐ "` (`\u2610 `)
  - Checked prefix: `"☑ "` (`\u2611 `)
- **Editor Quick Toggle Button (`@+id/btn_todo_toggle`)**:
  - Placed in the metadata bar next to `@+id/btn_category_chip`.
  - Clicking inspects the current line where `mText` cursor is located (`getSelectionStart()`):
    - Starts with `"☐ "` -> replaces prefix with `"☑ "`
    - Starts with `"☑ "` -> replaces prefix with `"☐ "`
    - Otherwise -> inserts `"☐ "` at the start of the current line.
- **Tap-to-Toggle & Auto-Continuation in `NoteEditor`**:
  - On `mText` click: if the cursor lands within the first 2 characters of a line starting with `"☐ "` or `"☑ "`, toggle `"☐ "` <-> `"☑ "` automatically.
  - In `TextWatcher`:
    - When user types `\n` at the end of a line starting with `"☐ "` or `"☑ "`:
      - If the line had only `"☐ "` (empty todo item) and user pressed Enter, remove the empty `"☐ "` prefix to exit checklist mode cleanly.
      - Otherwise, auto-insert `"☐ "` on the new line.
    - Apply `StrikethroughSpan` and muted text color (`0xFF94A3B8`) to lines starting with `"☑ "` so completed tasks visually recede.
- **Card Todo Progress Badge (`@+id/text_todo_badge`)**:
  - Helper `int[] countTodos(String noteText)` returns `{checkedCount, totalCount}` by scanning line starts for `"☐"` and `"☑"`.
  - When `totalCount > 0`, `@+id/text_todo_badge` in `noteslist_item.xml` becomes `View.VISIBLE` showing `"☑ " + checkedCount + "/" + totalCount`.
  - If `checkedCount == totalCount`, badge uses soft green background (`0xFFDCFCE7`) and green text (`0xFF15803D`); otherwise soft amber/slate badge (`0xFFFEF3C7` / `0xFFB45309`).

### 3.6 Note Share & Full Local JSON Backup / Restore (`NoteEditor.java`, `NotesList.java`)
- **Single Note Share (`shareNote(String title, String content, String category)`)**:
  - Formats text cleanly and starts `Intent.createChooser(sendIntent, getString(R.string.menu_share))`.
- **Full JSON Backup & Restore (`BackupRestoreHelper` or methods in `NotesList`)**:
  - **Backup File Location**: `new File(getFilesDir(), "notepad_backup.json")` (guaranteed read/write access inside Android app sandbox on all API levels without requiring runtime storage permission prompts). Also copies or offers export/share if desired.
  - **JSON Schema**:
    ```json
    {
      "version": 4,
      "exportedAt": 1793925000000,
      "notes": [
        {
          "title": "...",
          "note": "...",
          "created": 1793900000000,
          "modified": 1793920000000,
          "category": "学习",
          "color": -1,
          "is_pinned": 1
        }
      ]
    }
    ```
  - **Non-Destructive Merge Restore**:
    - Reads `notepad_backup.json`, iterates `notes` array.
    - Checks if a note with the same `title` and `created` timestamp already exists: if so, updates it if backup is newer; if not, inserts as a new note.
    - Refreshes category bar and note list, showing a Toast with total backed-up / restored count.
