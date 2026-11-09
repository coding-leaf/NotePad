# Database Guidelines

> Persistence patterns, ContentProvider contracts, SQLite schema management, and query conventions.

---

## Overview

The persistence architecture in NotePad is built on the classic Android **ContentProvider + SQLiteOpenHelper** pattern. Rather than using an ORM (such as Room) or external SQL libraries, the project relies on direct SQLite operations managed through `NotePadProvider` and declared contract constants in `NotePad.java`.

---

## 1. The Contract Pattern (`NotePad.java`)

All database identifiers (authorities, paths, URIs, MIME types, column names, sort orders) must be defined in the contract class `com.example.android.notepad.NotePad`.

```java
// app/src/main/java/com/example/android/notepad/NotePad.java
public final class NotePad {
    public static final String AUTHORITY = "com.google.provider.NotePad";

    private NotePad() {}

    public static final class Notes implements BaseColumns {
        private Notes() {}

        public static final String TABLE_NAME = "notes";
        private static final String SCHEME = "content://";
        private static final String PATH_NOTES = "/notes";
        private static final String PATH_NOTE_ID = "/notes/";
        public static final int NOTE_ID_PATH_POSITION = 1;

        public static final Uri CONTENT_URI = Uri.parse(SCHEME + AUTHORITY + PATH_NOTES);
        public static final Uri CONTENT_ID_URI_BASE = Uri.parse(SCHEME + AUTHORITY + PATH_NOTE_ID);
        public static final Uri CONTENT_ID_URI_PATTERN = Uri.parse(SCHEME + AUTHORITY + PATH_NOTE_ID + "/#");

        public static final String CONTENT_TYPE = "vnd.android.cursor.dir/vnd.google.note";
        public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/vnd.google.note";

        public static final String DEFAULT_SORT_ORDER = "is_pinned DESC, modified DESC";

        public static final String COLUMN_NAME_TITLE = "title";
        public static final String COLUMN_NAME_NOTE = "note";
        public static final String COLUMN_NAME_CREATE_DATE = "created";
        public static final String COLUMN_NAME_MODIFICATION_DATE = "modified";
        public static final String COLUMN_NAME_CATEGORY = "category";
        public static final String COLUMN_NAME_COLOR = "color";
        public static final String COLUMN_NAME_IS_PINNED = "is_pinned";
    }
}
```

### Contract Rules
1. Implement `BaseColumns` on table contracts to inherit `_ID` (`"_id"`) and `_COUNT` (`"_count"`).
2. Never hardcode URI paths, table names, or column strings in Activities or ContentProvider queries; always reference `NotePad.Notes.*`.
3. Keep the outer class and contract inner classes non-instantiable with `private` constructors.

---

## 2. SQLiteOpenHelper & Provider Architecture (`NotePadProvider.java`)

### Database Configuration & Helper Design
The database helper is an inner static class of `NotePadProvider`:

```java
// app/src/main/java/com/example/android/notepad/NotePadProvider.java
static class DatabaseHelper extends SQLiteOpenHelper {
    DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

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
                + NotePad.Notes.COLUMN_NAME_IS_PINNED + " INTEGER DEFAULT 0"
                + ");");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        Log.w(TAG, "Upgrading database from version " + oldVersion + " to "
                + newVersion);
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
        if (oldVersion >= 4) {
            db.execSQL("DROP TABLE IF EXISTS " + NotePad.Notes.TABLE_NAME);
            onCreate(db);
        }
    }
}
```

- **Database Name**: `DATABASE_NAME = "note_pad.db"`.
- **Database Version**: `DATABASE_VERSION = 4` (migrates v2 -> v3 -> v4 via `ALTER TABLE notes ADD COLUMN ...` for `category`, `color`, and `is_pinned` without data loss).
- **Visibility**: Package-private constructor and class visibility so `NotePadProviderTest` can call `getOpenHelperForTest()` in test suites.

### URI Matching & Projection Maps
`UriMatcher` and projection maps map incoming URIs and sanitize requested projection columns:

```java
private static final UriMatcher sUriMatcher;
private static HashMap<String, String> sNotesProjectionMap;

static {
    sUriMatcher = new UriMatcher(UriMatcher.NO_MATCH);
    sUriMatcher.addURI(NotePad.AUTHORITY, "notes", NOTES);
    sUriMatcher.addURI(NotePad.AUTHORITY, "notes/#", NOTE_ID);
    sUriMatcher.addURI(NotePad.AUTHORITY, "live_folders/notes", LIVE_FOLDER_NOTES);

    sNotesProjectionMap = new HashMap<String, String>();
    sNotesProjectionMap.put(NotePad.Notes._ID, NotePad.Notes._ID);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_TITLE, NotePad.Notes.COLUMN_NAME_TITLE);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_NOTE, NotePad.Notes.COLUMN_NAME_NOTE);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, NotePad.Notes.COLUMN_NAME_CREATE_DATE);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_CATEGORY, NotePad.Notes.COLUMN_NAME_CATEGORY);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLUMN_NAME_COLOR);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, NotePad.Notes.COLUMN_NAME_IS_PINNED);
}
```

---

## 3. CRUD Conventions

### 3.1 Queries
- Use `SQLiteQueryBuilder` to construct SELECT statements.
- Attach the projection map via `qb.setProjectionMap(sNotesProjectionMap)`.
- For single item queries (`NOTE_ID`), restrict by ID using `qb.appendWhere(...)`:
  ```java
  qb.appendWhere(
      NotePad.Notes._ID + "=" +
      uri.getPathSegments().get(NotePad.Notes.NOTE_ID_PATH_POSITION)
  );
  ```
- Default to `NotePad.Notes.DEFAULT_SORT_ORDER` if the caller did not specify sort order.
- Call `c.setNotificationUri(getContext().getContentResolver(), uri)` on the cursor before returning.

### 3.2 Inserts
- Only allow insertions via the directory URI (`NOTES`). Throw `IllegalArgumentException` on invalid URIs.
- Provide defensive defaults for missing fields:
  ```java
  ContentValues values = initialValues != null ? new ContentValues(initialValues) : new ContentValues();
  Long now = Long.valueOf(System.currentTimeMillis());

  if (!values.containsKey(NotePad.Notes.COLUMN_NAME_CREATE_DATE)) {
      values.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, now);
  }
  if (!values.containsKey(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE)) {
      values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now);
  }
  if (!values.containsKey(NotePad.Notes.COLUMN_NAME_TITLE)) {
      values.put(NotePad.Notes.COLUMN_NAME_TITLE, Resources.getSystem().getString(android.R.string.untitled));
  }
  if (!values.containsKey(NotePad.Notes.COLUMN_NAME_NOTE)) {
      values.put(NotePad.Notes.COLUMN_NAME_NOTE, "");
  }
  ```
- Build item URI using `ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, rowId)`.
- Notify observers with `getContext().getContentResolver().notifyChange(noteUri, null)`.
- Throw `android.database.SQLException` if `rowId <= 0`.

### 3.3 Updates
- For single-item URIs (`NOTE_ID`), append the row ID to where clause constraints:
  ```java
  String finalWhere = NotePad.Notes._ID + " = " + uri.getPathSegments().get(NotePad.Notes.NOTE_ID_PATH_POSITION);
  if (where != null) {
      finalWhere = finalWhere + " AND " + where;
  }
  ```
- Always notify observers on completion:
  ```java
  getContext().getContentResolver().notifyChange(uri, null);
  ```

### 3.4 Deletes
- Match collection (`NOTES`) or single item (`NOTE_ID`).
- Execute delete and invoke `getContext().getContentResolver().notifyChange(uri, null)`.

---

## 4. UI Query Conventions

### Static Projections and Index Constants
Activities must define static `PROJECTION` arrays and, where appropriate, companion column index constants. This eliminates slow, repetitive `cursor.getColumnIndex()` calls in list binding and frequent UI updates:

```java
// In NotesList.java and NoteEditor.java:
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

// In TitleEditor.java:
private static final String[] PROJECTION = new String[] {
    NotePad.Notes._ID,               // 0
    NotePad.Notes.COLUMN_NAME_TITLE, // 1
};
private static final int COLUMN_INDEX_TITLE = 1;
```

*(Note: `NoteEditor.java` declares `PROJECTION` with `_ID`, `COLUMN_NAME_TITLE`, and `COLUMN_NAME_NOTE`, but resolves column indices dynamically via `mCursor.getColumnIndex()`. Standard practice across `NotesList` and `TitleEditor` favors static index constants for constant projection layouts).*

### Cursor Binding
- Bind database cursors directly to UI using `SimpleCursorAdapter`:
  ```java
  String[] dataColumns = { NotePad.Notes.COLUMN_NAME_TITLE };
  int[] viewIDs = { android.R.id.text1 };
  SimpleCursorAdapter adapter = new SimpleCursorAdapter(
      this, R.layout.noteslist_item, cursor, dataColumns, viewIDs
  );
  setListAdapter(adapter);
  ```

---

## 5. Schema Migration Protocol

When modifying the database schema (adding columns or altering tables):

1. **Update `NotePad.java` Contract**:
   - Add the column name constant: `public static final String COLUMN_NAME_XYZ = "xyz";`.
2. **Update Projection Map**:
   - In `NotePadProvider.java`, add `sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_XYZ, NotePad.Notes.COLUMN_NAME_XYZ);`.
3. **Update Helper Schema & Bump Version**:
   - In `DatabaseHelper.onCreate()`, add the column definition to the `CREATE TABLE notes (...)` statement.
   - Increment `DATABASE_VERSION` (e.g., from `2` to `3`).
   - If backward data preservation is required, implement an `ALTER TABLE` statement in `DatabaseHelper.onUpgrade()` instead of drop & recreate.
4. **Update Consumers**:
   - Update `PROJECTION` arrays and index constants in any Activity reading or writing the new column (`NotesList`, `NoteEditor`, `TitleEditor`).
5. **Update Test Cases**:
   - Add test coverage in `app/src/androidTest/java/com/example/android/notepad/NotePadProviderTest.java`.

---

## Common Mistakes

- **Forgetting `notifyChange`**: Writing to the database without calling `notifyChange(uri, null)` results in UI lists and observers failing to refresh.
- **Forgetting Projection Map Registration**: Adding a column to SQL without registering it in `sNotesProjectionMap` causes `SQLiteQueryBuilder` to reject queries requesting that column.
- **Dynamic `getColumnIndex` overhead in loops**: Querying column indexes inside cursor loops instead of defining static projection indexes slows down list rendering.
- **Hardcoded String Column Names**: Using `"title"` or `"modified"` in Activities rather than `NotePad.Notes.COLUMN_NAME_TITLE`.
