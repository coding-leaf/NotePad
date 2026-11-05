# Codebase Patterns Research

This document captures the implementation patterns, architectural conventions, and code idioms identified across the Java source files in `app/src/main/java/com/example/android/notepad/` and tests in `app/src/androidTest/java/com/example/android/notepad/`.

---

## 1. Architectural Overview & Component Map

The repository is a pure Android application centered around the classic Android **ContentProvider + Activity** architecture:

```
[UI Layer]
  NotesList (ListActivity)  <---+
  NoteEditor (Activity)     <---+--- ContentResolver (managedQuery / query / insert / update / delete)
  TitleEditor (Activity)    <---+
  NotesLiveFolder (Activity)<---+
                                |
                                v
                   [Data Layer: NotePadProvider]
                     └── DatabaseHelper (SQLiteOpenHelper)
                           └── SQLiteDatabase ("note_pad.db")
                                 └── Contract: NotePad.Notes ("notes" table)
```

---

## 2. Contract Class Pattern (`NotePad.java`)

`NotePad.java` serves as the authoritative public data contract between the content provider and clients.

### 2.1 Key Implementation Details
- **Non-instantiable final class**: `public final class NotePad` with private constructor `private NotePad() {}`.
- **Authority**:
  ```java
  public static final String AUTHORITY = "com.google.provider.NotePad";
  ```
- **Table Contract Inner Class**: `public static final class Notes implements BaseColumns` (inheriting `_ID` and `_COUNT`).
  - Table name: `TABLE_NAME = "notes"`
  - URI definitions:
    - Scheme: `content://`
    - Directory URI: `CONTENT_URI = Uri.parse("content://com.google.provider.NotePad/notes")`
    - Item URI Base: `CONTENT_ID_URI_BASE = Uri.parse("content://com.google.provider.NotePad/notes/")`
    - Item URI Pattern: `CONTENT_ID_URI_PATTERN = Uri.parse("content://com.google.provider.NotePad/notes/#")`
    - Live folder URI: `LIVE_FOLDER_URI = Uri.parse("content://com.google.provider.NotePad/live_folders/notes")`
    - Path segment index for note ID: `NOTE_ID_PATH_POSITION = 1`
  - MIME types:
    - Directory: `CONTENT_TYPE = "vnd.android.cursor.dir/vnd.google.note"`
    - Single item: `CONTENT_ITEM_TYPE = "vnd.android.cursor.item/vnd.google.note"`
  - Sort order default: `DEFAULT_SORT_ORDER = "modified DESC"`
  - Column names:
    - `COLUMN_NAME_TITLE = "title"` (TEXT)
    - `COLUMN_NAME_NOTE = "note"` (TEXT)
    - `COLUMN_NAME_CREATE_DATE = "created"` (INTEGER, timestamp from `System.currentTimeMillis()`)
    - `COLUMN_NAME_MODIFICATION_DATE = "modified"` (INTEGER, timestamp)

---

## 3. Database & ContentProvider Pattern (`NotePadProvider.java`)

`NotePadProvider` extends `ContentProvider` and implements `ContentProvider.PipeDataWriter<Cursor>`.

### 3.1 Database & Helper Design
- Inner class: `static class DatabaseHelper extends SQLiteOpenHelper`.
- **Package-private visibility**: Enables test access via `getOpenHelperForTest()` in `NotePadProviderTest`.
- Database name: `DATABASE_NAME = "note_pad.db"`.
- Database version: `DATABASE_VERSION = 2`.
- Schema creation in `onCreate(SQLiteDatabase db)`:
  ```sql
  CREATE TABLE notes (
      _ID INTEGER PRIMARY KEY,
      title TEXT,
      note TEXT,
      created INTEGER,
      modified INTEGER
  );
  ```
- Upgrade strategy: Drops table and recreates (`DROP TABLE IF EXISTS notes; onCreate(db);`).

### 3.2 URI Matching & Projection Maps
- `UriMatcher sUriMatcher`:
  - `sUriMatcher.addURI(NotePad.AUTHORITY, "notes", NOTES)` (code 1)
  - `sUriMatcher.addURI(NotePad.AUTHORITY, "notes/#", NOTE_ID)` (code 2)
  - `sUriMatcher.addURI(NotePad.AUTHORITY, "live_folders/notes", LIVE_FOLDER_NOTES)` (code 3)
- `HashMap<String, String> sNotesProjectionMap`:
  - Directly maps column names `_ID`, `title`, `note`, `created`, `modified` to themselves.
- `HashMap<String, String> sLiveFolderProjectionMap`:
  - Column aliases: `LiveFolders._ID` -> `_ID AS _ID`, `LiveFolders.NAME` -> `title AS NAME`.

### 3.3 CRUD Operation Conventions
1. **Query**:
   - Uses `SQLiteQueryBuilder qb = new SQLiteQueryBuilder(); qb.setTables(NotePad.Notes.TABLE_NAME)`.
   - In `NOTE_ID` branch: calls `qb.appendWhere(NotePad.Notes._ID + "=" + uri.getPathSegments().get(NotePad.Notes.NOTE_ID_PATH_POSITION))`.
   - Defaults to `NotePad.Notes.DEFAULT_SORT_ORDER` if `TextUtils.isEmpty(sortOrder)`.
   - Observer notification: calls `c.setNotificationUri(getContext().getContentResolver(), uri)` before returning cursor.
2. **Insert**:
   - Only accepts the collection URI `NOTES` (throws `IllegalArgumentException` otherwise).
   - Defensive defaults:
     - Automatically generates `COLUMN_NAME_CREATE_DATE` and `COLUMN_NAME_MODIFICATION_DATE` using `System.currentTimeMillis()`.
     - Fills missing title with default system string: `Resources.getSystem().getString(android.R.string.untitled)`.
     - Fills missing note body with empty string `""`.
   - On success: constructs `noteUri` via `ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, rowId)`.
   - Broadcasts change: `getContext().getContentResolver().notifyChange(noteUri, null)`.
   - Failure: throws `android.database.SQLException("Failed to insert row into " + uri)`.
3. **Delete**:
   - Handles `NOTES` (deletes with caller's WHERE clause).
   - Handles `NOTE_ID` (builds `finalWhere = _ID = <id>` and appends caller WHERE clause if present).
   - Broadcasts change: `getContext().getContentResolver().notifyChange(uri, null)`.
4. **Update**:
   - Handles `NOTES` and `NOTE_ID` similarly to delete, appending ID constraints for single-note URIs.
   - Broadcasts change: `getContext().getContentResolver().notifyChange(uri, null)`.
5. **Streaming / PipeDataWriter**:
   - Implements `getStreamTypes(Uri uri, String mimeTypeFilter)` returning `text/plain` for single notes (`NOTE_ID`).
   - `openTypedAssetFile` uses `openPipeHelper` to spin up a background thread writing note title and content formatted with `PrintWriter` to a `ParcelFileDescriptor`.

---

## 4. UI & Activity Patterns

The UI comprises 4 Activities:
1. `NotesList` (displays list of notes)
2. `NoteEditor` (edits note text and creates new notes)
3. `TitleEditor` (floating dialog to edit note title)
4. `NotesLiveFolder` (launcher shortcut setup)

### 4.1 Activity Base Classes & Themes
- Inherit directly from standard platform classes: `Activity` or `ListActivity`.
- `NoteEditor` uses `@android:style/Theme.Holo.Light`.
- `TitleEditor` uses `@android:style/Theme.Holo.Dialog`.
- `NotesLiveFolder` has no UI (processes Intent in `onCreate`, sets result, and calls `finish()`).

### 4.2 Projections & Column Index Constants
Activities querying the database define private static projections and index constants where fixed ordering applies:
```java
// In NotesList.java and TitleEditor.java:
private static final String[] PROJECTION = new String[] {
    NotePad.Notes._ID,               // 0
    NotePad.Notes.COLUMN_NAME_TITLE, // 1
};
private static final int COLUMN_INDEX_TITLE = 1;

// In NoteEditor.java:
private static final String[] PROJECTION = new String[] {
    NotePad.Notes._ID,
    NotePad.Notes.COLUMN_NAME_TITLE,
    NotePad.Notes.COLUMN_NAME_NOTE
};
```
Defining static index constants avoids dynamic `getColumnIndex` lookups where projection order is fixed.

### 4.3 Data Querying & Threading Model
- Uses `managedQuery(...)`:
  - `NotesList`: queries all notes with `PROJECTION` and `DEFAULT_SORT_ORDER`.
  - `NoteEditor` & `TitleEditor`: queries single note URI with `PROJECTION`.
- *Architecture Note*: All database queries in Activities execute synchronously on the Android UI thread. Every class contains an explicit developer comment:
  > *"NOTE: Notice that the provider operations in this Activity are taking place on the UI thread. This is not a good practice. It is only done here to make the code more readable. A real application should use the AsyncQueryHandler or AsyncTask object to perform operations asynchronously on a separate thread."*

### 4.4 List Binding Pattern (`NotesList`)
- Backed by `android.widget.SimpleCursorAdapter`:
  ```java
  String[] dataColumns = { NotePad.Notes.COLUMN_NAME_TITLE };
  int[] viewIDs = { android.R.id.text1 };
  SimpleCursorAdapter adapter = new SimpleCursorAdapter(
      this, R.layout.noteslist_item, cursor, dataColumns, viewIDs
  );
  setListAdapter(adapter);
  ```
- Clicking item (`onListItemClick`):
  - If action is `ACTION_PICK` or `ACTION_GET_CONTENT`: returns `setResult(RESULT_OK, new Intent().setData(uri))` and finishes.
  - Otherwise launches `NoteEditor` via `Intent.ACTION_EDIT` with note URI.

### 4.5 Editor Lifecycle & Save Mechanism (`NoteEditor`)
- **State Machine**:
  - `STATE_EDIT = 0` (opened with `ACTION_EDIT` or `ACTION_VIEW`)
  - `STATE_INSERT = 1` (opened with `ACTION_INSERT` or `ACTION_PASTE`)
- **Insert Initialization**:
  - When `STATE_INSERT`, immediately creates an empty note in `onCreate`:
    ```java
    mUri = getContentResolver().insert(intent.getData(), null);
    ```
  - If insert fails, logs error, calls `finish()`, and returns.
- **Save on Pause (`onPause`)**:
  - Android application philosophy in this repo: no mandatory explicit "Save" button required; the act of navigating away (`onPause`) commits the work.
  - If activity is finishing and content length is 0: deletes note and sets `RESULT_CANCELED`.
  - If editing: calls `updateNote(text, null)`.
  - If inserting: derives title from first 30 characters (breaking on last space) via `updateNote(text, text)`, then transitions state to `STATE_EDIT`.
- **Revert / Cancel**:
  - `cancelNote()` restores `mOriginalContent` (saved in `onResume()` / `onSaveInstanceState()`) or deletes the newly inserted empty note.

### 4.6 Custom View Implementation (`NoteEditor.LinedEditText`)
- Inner static class extending `EditText`.
- Overrides `onDraw(Canvas canvas)`.
- Calculates baseline with `getLineBounds(i, r)` for all lines in `getLineCount()`.
- Draws horizontal ruled ledger lines across the editor bounds using `Paint.Style.STROKE` with color `0x800000FF`.

### 4.7 Menu & Dynamic Alternative Actions
- Menu inflation uses `getMenuInflater().inflate(...)`.
- Dynamically integrates third-party extensions via Android's Intent category system:
  ```java
  Intent intent = new Intent(null, getIntent().getData());
  intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
  menu.addIntentOptions(
      Menu.CATEGORY_ALTERNATIVE, 0, 0,
      new ComponentName(this, NotesList.class), null, intent, 0, null
  );
  ```
- Context menus:
  - ListView registers listener via `getListView().setOnCreateContextMenuListener(this)`.
  - Casts `item.getMenuInfo()` to `AdapterView.AdapterContextMenuInfo` wrapped in try/catch `ClassCastException`.
  - Handles `context_open` (`ACTION_EDIT`), `context_copy` (puts `ClipData.newUri` into `ClipboardManager`), and `context_delete` (`ContentResolver.delete(noteUri, null, null)`).

### 4.8 Logging & Error Handling
- Standard `android.util.Log` with class-level `TAG`:
  - `Log.e(TAG, message, exception)` for unexpected errors or invalid casts.
  - `Log.w(TAG, message, exception)` for recoverable warnings or database upgrade logs.
- When an error occurs during note retrieval or insert:
  - Sets title to `R.string.error_title` and text to `R.string.error_message`.
  - Sets result to `RESULT_CANCELED` and calls `finish()`.

---

## 5. Testing Patterns (`app/src/androidTest/`)

The tests use the pre-AndroidX JUnit 3 Android testing framework:

1. **`NotePadActivityTest.java`**:
   - Extends `ActivityInstrumentationTestCase2<NotesList>`.
   - Tests activity launch and setup: `assertNotNull("activity should be launched successfully", getActivity())`.
2. **`NotePadProviderTest.java`**:
   - Extends `ProviderTestCase2<NotePadProvider>`.
   - Uses `MockContentResolver` and an isolated, clean SQLite database per test.
   - Comprehensive test suite covering:
     - `testUriAndGetType`: validates URI pattern resolution and MIME type mapping.
     - `testQueriesOnNotesUri` & `testQueriesOnNoteIdUri`: tests projection selection, WHERE criteria, sorting, and invalid URIs.
     - `testInserts`: verifies timestamps, default untitled string, and row URI return.
     - `testDeletes`: verifies single-item vs collection deletions and row counts.
     - `testUpdates`: verifies title and note updates.
     - `testGetStreamTypes` & `testOpenTypedAssetFile`: tests reading note text stream via pipe descriptor.
     - `testWriteDataToPipe`: tests streaming note contents to `ParcelFileDescriptor`.
