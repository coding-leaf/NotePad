# Codebase Seams and Schema v5 Migration Technical Research

> **Task**: `11-12-knowledge-lifecycle-and-heatmap-upgrade`  
> **Environment**: Android Platform SDK (API 11–23, `compileSdkVersion 23`, `minSdkVersion 11`, `targetSdkVersion 23`, zero external dependencies)  
> **Status**: Completed  
> **Reference Specs**: `.trellis/spec/backend/*.md` (`database-guidelines`, `directory-structure`, `error-handling`, `logging-guidelines`, `quality-guidelines`)

---

## Executive Summary

This research report documents the exact architectural seams, class responsibilities, and migration roadmap required to refactor the two monolithic activities (`NotesList.java` at 1269 lines and `NoteEditor.java` at 1027 lines) while executing the Schema v4 to v5 upgrade (`COLUMN_NAME_STATUS = "status"`).

Crucially, existing AndroidManifest declarations (`NotePadProvider`, `NotesList`, `NoteEditor`, `TitleEditor`, `NotesLiveFolder`) and all existing instrumented test suites (`NotePadProviderTest`, `NotePadActivityTest`, `NoteEditorTest`, `TitleEditorTest`) must retain 100% source, binary, and runtime compatibility. This report provides exact file-and-line anchors and explicit delegation contracts to prevent regressions.

---

## 1. Line-by-Line Seam Map of Monolithic Activities

### 1.1 `NotesList.java` Seam Analysis (1269 Lines)

```
NotesList.java (Current layout)
├── [Lines 83–85]   Local backup file constants (BACKUP_FILE_NAME)
├── [Lines 90–121]  Projections and column indices (PROJECTION, BACKUP_PROJECTION)
├── [Lines 132–171] highlightText(String text, String query) -> Text formatting
├── [Lines 177–198] countTodos(String noteText) -> Todo analysis
├── [Lines 203–233] applyCardColor(View cardContainer, int color) -> Card decoration
├── [Lines 238–254] applyTodoBadgeStyle(TextView badgeView, boolean allCompleted)
├── [Lines 256–455] onCreate() and SimpleCursorAdapter inline bindView()
├── [Lines 458–583] Category capsule bar creation and selection
├── [Lines 640–676] performQuery(String queryText) with dynamic SQL assembly
├── [Lines 679–693] toggleNotePin(long noteId, boolean pin)
├── [Lines 698–724] shareNote(String title, String content, String category)
├── [Lines 729–801] exportNotesToJsonString() and backupNotesToFile()
├── [Lines 807–906] restoreNotesFromJsonString() and restoreNotesFromFile()
├── [Lines 911–987] showBackupRestoreDialog()
├── [Lines 992–1052] showCategoryFilterDialog()
├── [Lines 1057–1080] confirmAndDeleteNote() and deleteNoteById()
└── [Lines 1081–1314] Action Bar / Options menu & Context menu handlers
```

#### Seams and Extraction Destinations

| Existing Code Segment | Extracted Class & Package | Forwarding Requirement for Compatibility |
| :--- | :--- | :--- |
| **`highlightText`** (`NotesList.java:132-171`) | `com.example.android.notepad.util.SearchHighlightHelper.highlight(text, query)` | **MANDATORY**: `NotePadActivityTest.java:493` calls `activity.highlightText(...)`. Keep package-private forwarding method in `NotesList`. |
| **`countTodos`** (`NotesList.java:177-198`) | `com.example.android.notepad.util.TodoHelper.countTodos(noteText)` | **MANDATORY**: `NotePadActivityTest.java:503` calls `NotesList.countTodos(...)`. Keep `public static int[] countTodos(String)` forwarding method in `NotesList`. |
| **`applyCardColor` & `applyTodoBadgeStyle`** (`NotesList.java:203-254`) | `com.example.android.notepad.util.CardColorHelper.applyCardColor(...)` and `applyTodoBadgeStyle(...)` | Package-private forwarding or direct call from adapter `bindView()`. |
| **JSON Backup / Restore** (`NotesList.java:729-906`) | `com.example.android.notepad.data.BackupRestoreHelper.exportNotesToJson(...)`, `backupToFile(...)`, `restoreFromFile(...)` | **MANDATORY**: `NotePadActivityTest.java:454,468` calls `activity.backupNotesToFile()` and `activity.restoreNotesFromFile()`. Keep forwarding methods in `NotesList`. |
| **Share Helper** (`NotesList.java:698-724`) | `com.example.android.notepad.util.NoteShareHelper.sharePlainText(...)` | Can be invoked by `NotesList` and `NoteEditor`. |
| **Dialog Builders** (`NotesList.java:911-1069`) | `com.example.android.notepad.widget.NoteDialogs.showBackupRestoreDialog(...)`, `showCategoryFilterDialog(...)`, `confirmDelete(...)` | Cleanly decouples `AlertDialog.Builder` boilerplates from activity lifecycle. |
| **List Adapter** (`NotesList.java:266-455`) | `com.example.android.notepad.widget.NotesCursorAdapter` (extends `SimpleCursorAdapter`) | Encapsulates card binding, pin button setup, category/todo badges, and multi-select checkbox binding. |

---

### 1.2 `NoteEditor.java` Seam Analysis (1027 Lines)

```
NoteEditor.java (Current layout)
├── [Lines 71–81]   Color constants & Todo prefix definitions (TODO_UNCHECKED_PREFIX)
├── [Lines 87–111]  PROJECTION and instance state bundle keys
├── [Lines 143–169] public static class LinedEditText extends EditText
├── [Lines 171–303] onCreate() UI binding and TextWatcher
├── [Lines 305–346] toggleCurrentLineTodo()
├── [Lines 348–372] handleEditorBodyTapForTodo()
├── [Lines 374–434] handleTodoAutoContinuationOnNewline()
├── [Lines 436–461] updateMetaBar() and updateCategoryChip()
├── [Lines 463–489] setPaperColor(int color, boolean persist) & getCurrentColor()
├── [Lines 491–532] togglePinState()
├── [Lines 534–643] onResume(), onSaveInstanceState(), onPause()
├── [Lines 645–818] onCreateOptionsMenu(), onPrepareOptionsMenu(), onOptionsItemSelected()
├── [Lines 820–865] Category dialog builder & saveCurrentCategory()
└── [Lines 875–1026] confirmAndDeleteNote(), performPaste(), updateNote(), cancelNote()
```

#### Seams and Extraction Destinations

| Existing Code Segment | Extracted Class & Package | Forwarding Requirement for Compatibility |
| :--- | :--- | :--- |
| **`LinedEditText`** (`NoteEditor.java:143-169`) | Base implementation `com.example.android.notepad.widget.LinedEditText` | **CRITICAL COMPATIBILITY RULE**: `res/layout/note_editor.xml:99` specifies `class="com.example.android.notepad.NoteEditor$LinedEditText"`. `NoteEditor.LinedEditText` MUST remain as an inner class extending `widget.LinedEditText` (or as the canonical class) to prevent XML inflation crash! |
| **Todo Checklist Logic** (`NoteEditor.java:305-434`) | `com.example.android.notepad.util.TodoHelper.toggleCurrentLineTodo(...)`, `handleTap(...)`, `handleAutoContinuation(...)` | **MANDATORY**: `NoteEditorTest.java:237` calls `activity.toggleCurrentLineTodo()`. Forwarding method must be retained on `NoteEditor`. |
| **Color & Pin State** (`NoteEditor.java:463-532`) | `com.example.android.notepad.util.CardColorHelper` | **MANDATORY**: `NoteEditorTest.java:195,200,207` calls `activity.setPaperColor(...)`, `activity.getCurrentColor()`, `activity.togglePinState()`. Forwarding methods must be retained. |
| **Category Selection Dialog** (`NoteEditor.java:820-865`) | `com.example.android.notepad.widget.NoteDialogs.showCategorySelectDialog(...)` | Dialog UI logic extracted. |

---

## 2. Exact Schema v4 -> v5 Migration Analysis

### 2.1 Contract Extension in `NotePad.java`

`NotePad.Notes` must declare the lifecycle status column and status enumeration constants:

```java
// app/src/main/java/com/example/android/notepad/NotePad.java
public static final class Notes implements BaseColumns {
    ...
    /**
     * Column name for the lifecycle status of the note.
     * 0 = STATUS_ACTIVE (default visible inbox note)
     * 1 = STATUS_ARCHIVED (archived note, hidden from main list)
     * 2 = STATUS_TRASHED (recycled note, pending permanent deletion)
     * <P>Type: INTEGER</P>
     */
    public static final String COLUMN_NAME_STATUS = "status";

    /*
     * Lifecycle Status Constants
     */
    public static final int STATUS_ACTIVE = 0;
    public static final int STATUS_ARCHIVED = 1;
    public static final int STATUS_TRASHED = 2;
}
```

### 2.2 Provider Schema Management in `NotePadProvider.java`

#### 1. Database Version Constant
Update `DATABASE_VERSION` from 4 to 5 (`NotePadProvider.java:62`):
```java
private static final int DATABASE_VERSION = 5;
```

#### 2. Projection Map Registration (Strict Constraint)
Per `quality-guidelines.md` section 1.3, `SQLiteQueryBuilder` validates all queried columns against `sNotesProjectionMap`. Missing columns trigger `IllegalArgumentException`:
```java
// NotePadProvider.java static initializer
sNotesProjectionMap.put(
        NotePad.Notes.COLUMN_NAME_STATUS,
        NotePad.Notes.COLUMN_NAME_STATUS);
```

#### 3. `DatabaseHelper.onCreate` Update
New database installations must create the table with `status INTEGER DEFAULT 0`:
```java
@Override
public void onCreate(SQLiteDatabase db) {
    db.execSQL("CREATE TABLE " + NotePad.Notes.TABLE_NAME + " ("
            + NotePad.Notes._ID + " INTEGER PRIMARY KEY,"
            + NotePad.Notes.COLUMN_NAME_TITLE + " TEXT,"
            + NotePad.Notes.COLUMN_NAME_NOTE + " TEXT,"
            + NotePad.Notes.COLUMN_NAME_CREATE_DATE + " INTEGER,"
            + NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " INTEGER,"
            + NotePad.Notes.COLUMN_NAME_CATEGORY + " TEXT DEFAULT '',"
            + NotePad.Notes.COLUMN_NAME_COLOR + " INTEGER DEFAULT " + NotePad.Notes.COLOR_DEFAULT_WHITE + ","
            + NotePad.Notes.COLUMN_NAME_IS_PINNED + " INTEGER DEFAULT 0,"
            + NotePad.Notes.COLUMN_NAME_STATUS + " INTEGER DEFAULT " + NotePad.Notes.STATUS_ACTIVE
            + ");");
}
```

#### 4. `DatabaseHelper.onUpgrade` Non-Destructive Step
Inspect `NotePadProvider.java:230-247`. The existing code has a destructive fallback `if (oldVersion >= 4) { DROP TABLE... }`. This must be updated to preserve user data:
```java
@Override
public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    Log.w(TAG, "Upgrading database from version " + oldVersion + " to " + newVersion);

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
    if (oldVersion < 5) {
        db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
                + NotePad.Notes.COLUMN_NAME_STATUS + " INTEGER DEFAULT " + NotePad.Notes.STATUS_ACTIVE + ";");
    }
}
```

#### 5. `NotePadProvider.insert` Defensive Seeding
In `NotePadProvider.insert(Uri uri, ContentValues initialValues)`:
```java
if (!values.containsKey(NotePad.Notes.COLUMN_NAME_STATUS)) {
    values.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
}
```

### 2.3 Query Invariants and Test Suite Interoperability

#### Why `CONTENT_URI` Queries Must NOT Automatically Force `status = 0` at the Provider Boundary
An essential design consideration is whether `NotePadProvider.query()` should implicitly filter `status = 0`.
- In `NotePadProviderTest.java:253` (`testQueriesOnNotesUri`), 10 notes are inserted and queried with `getContentResolver().query(NotePad.Notes.CONTENT_URI, null, null, null, null)`.
- If the provider implicitly injects `WHERE status = 0`, any query from `ArchiveActivity` or `TrashActivity` using `NotePad.Notes.CONTENT_URI` would fail to retrieve archived or trashed records unless custom URIs were introduced.
- **Architectural Decision**: Keep `NotePadProvider.query()` pure and compliant with standard ContentProvider contracts:
  1. Collection URI `content://com.google.provider.NotePad/notes` queries the whole table.
  2. Callers control lifecycle filtering via `selection`:
     - Active notes (`NotesList`): `status = 0` (or `status IS NULL OR status = 0` for ultra safety).
     - Archived notes (`ArchiveView`): `status = 1`.
     - Trashed notes (`TrashView`): `status = 2`.
  3. This ensures all existing test methods in `NotePadProviderTest`, `NotePadActivityTest`, and `NoteEditorTest` continue passing without modification.

### 2.4 Backward-Compatible JSON Backup / Restore Protocol

Inspect `NotesList.java:729-874`:
- **Exporting (Version 5)**:
  Bump root JSON metadata `"version": 5`.
  Include `status` integer for each note record:
  ```json
  {
    "version": 5,
    "exportedAt": 1762944000000,
    "notes": [
      {
        "title": "My Note",
        "note": "Body content",
        "created": 1762940000000,
        "modified": 1762943000000,
        "category": "Work",
        "color": -1,
        "is_pinned": 1,
        "status": 0
      }
    ]
  }
  ```
- **Restoring (Version 4 and Version 5 Compatibility)**:
  When reading older Version 4 backups, the `status` key is missing. Use `optInt`:
  ```java
  int status = item.optInt(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
  values.put(NotePad.Notes.COLUMN_NAME_STATUS, status);
  ```
  This guarantees that backups created under Schema v4 seamlessly restore into Schema v5 with default `STATUS_ACTIVE`.

---

## 3. Multi-Select Batch Mode and Bottom Floating Capsule Dock

### 3.1 UX Architecture: Floating Capsule Bar vs Contextual Action Bar

Traditional Android CAB (`startActionMode`) replaces the top ActionBar, creating visual jarring and pushing controls to the top of large phone screens. A modern floating capsule dock (`BatchActionBarView`) pinned at the bottom-center:
1. Keeps batch actions thumb-reachable.
2. Preserves search and category filter context at the top.
3. Provides batch controls:
   - Selected count display (e.g. `已选 3 项`)
   - Select All / Clear All toggle
   - Archive / Unarchive batch action
   - Move to Trash batch action (or Permanent Delete in Trash view)
   - Batch Color palette picker
   - Done / Exit button

### 3.2 Layout Integration in `notes_list.xml`

Add the batch dock container overlay in `app/src/main/res/layout/notes_list.xml`:

```xml
<!-- Embedded inside the root FrameLayout of notes_list.xml -->
<com.example.android.notepad.widget.BatchActionBarView
    android:id="@+id/batch_action_bar"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:layout_gravity="bottom|center_horizontal"
    android:layout_marginLeft="16dp"
    android:layout_marginRight="16dp"
    android:layout_marginBottom="16dp"
    android:visibility="gone" />
```

### 3.3 List Item Selection Indicator & Focusability Rules

Inspect `noteslist_item.xml:21-25`:
```xml
<LinearLayout ...
    android:descendantFocusability="blocksDescendants">
```

And `noteslist_item.xml:135-146`:
```xml
<ImageButton
    android:id="@+id/btn_item_pin"
    android:focusable="false"
    android:focusableInTouchMode="false" ... />
```

#### The Critical Focusability Invariant (Android API 11–26+)
Per `quality-guidelines.md` section 2.4, adding any clickable child view into a `ListView` item row can break `onListItemClick` because child view state updates reset touch focusability.

#### Safe Batch Selection Item Implementation:
1. In `noteslist_item.xml`, introduce `@+id/item_checkbox` (an `ImageView` or `CheckBox` on the far left or replacing the doc icon).
2. For the checkbox / selection indicator:
   ```xml
   <ImageView
       android:id="@+id/item_checkbox"
       android:layout_width="28dp"
       android:layout_height="28dp"
       android:layout_marginRight="10dp"
       android:focusable="false"
       android:focusableInTouchMode="false"
       android:clickable="false"
       android:visibility="gone" />
   ```
   Setting `android:clickable="false"` ensures that clicking anywhere on the item row triggers `ListView.onListItemClick(...)`.
3. In `NotesListAdapter.bindView(...)`:
   - If `mIsBatchMode == true`:
     - Show `item_checkbox` (`VISIBLE`).
     - Hide `btn_item_pin` (`GONE`).
     - Check whether `mSelectedIds.contains(noteId)`: set checkmark icon and card highlight border.
   - If `mIsBatchMode == false`:
     - Hide `item_checkbox` (`GONE`).
     - Show `btn_item_pin` (`VISIBLE`).
     - Explicitly reaffirm:
       ```java
       pinButton.setFocusable(false);
       pinButton.setFocusableInTouchMode(false);
       ```
4. In `NotesList.onListItemClick(ListView l, View v, int position, long id)`:
   - If `mIsBatchMode`:
     Toggle `id` in `mSelectedIds`. Update dock count and adapter dataset.
   - Else:
     Open `NoteEditor` (preserving existing test expectations).
5. In `NotesList.onItemLongClick(...)`:
   - Enters batch mode, adds long-clicked item ID to `mSelectedIds`, shows `batch_action_bar` with slide-up animation.

---

## 4. Test Compatibility Verification Matrix

| Test Class | Method | Direct Method Call Dependency | Compatibility Guarantee |
| :--- | :--- | :--- | :--- |
| `NotePadActivityTest` | `testActivityTestCaseSetUpProperly` | `findViewById(R.id.category_filter_bar)` | Layout structure preserved. |
| `NotePadActivityTest` | `testFabButtonPresenceAndVisibility` | `findViewById(R.id.fab_add)` | FAB preserved. |
| `NotePadActivityTest` | `testSearchKeywordHighlightingAndTodoCounting` | `activity.highlightText(...)`, `NotesList.countTodos(...)` | Forwarder methods retained on `NotesList`. |
| `NotePadActivityTest` | `testLocalJsonBackupAndRestore` | `activity.backupNotesToFile()`, `activity.restoreNotesFromFile()` | Forwarder methods retained on `NotesList`. |
| `NotePadActivityTest` | `testDeleteNoteById` | `activity.deleteNoteById(id)` | Method retained on `NotesList`. |
| `NotePadActivityTest` | `testCardItemViewsTodoBadgeAndPinButton` | `findViewById(R.id.btn_item_pin)` | View ID and non-focusable behavior preserved. |
| `NoteEditorTest` | `testInlineTitleAndBodyCoEditing` | `findViewById(R.id.note)` -> `NoteEditor$LinedEditText` | `NoteEditor$LinedEditText` remains declared and inflated. |
| `NoteEditorTest` | `testPerNotePaperColorAndPinPersistence` | `activity.setPaperColor(...)`, `activity.getCurrentColor()`, `activity.togglePinState()` | Methods retained on `NoteEditor`. |
| `NoteEditorTest` | `testTodoChecklistToggleAndAutoContinuation` | `activity.toggleCurrentLineTodo()` | Method retained on `NoteEditor`. |
| `NotePadProviderTest` | `testQueriesOnNotesUri`, `testQueriesOnNoteIdUri` | `mMockResolver.query(NotePad.Notes.CONTENT_URI, ...)` | Provider contract unmodified. |
| `NotePadProviderTest` | `testDatabaseUpgradePreservesData` | `getProvider().getOpenHelperForTest().onUpgrade(mDb, 2, 4)` | `onUpgrade` step logic strictly additive. |
