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
        public static final Uri CONTENT_SHARE_IMAGE_URI_BASE = Uri.parse(SCHEME + AUTHORITY + "/share_image/");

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
        public static final String COLUMN_NAME_STATUS = "status";
        public static final String COLUMN_NAME_TAGS = "tags";
        public static final String COLUMN_NAME_STYLE_SPANS = "style_spans";

        public static final int STATUS_ACTIVE = 0;
        public static final int STATUS_ARCHIVED = 1;
        public static final int STATUS_TRASHED = 2;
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
                + NotePad.Notes.COLUMN_NAME_IS_PINNED + " INTEGER DEFAULT 0,"
                + NotePad.Notes.COLUMN_NAME_STATUS + " INTEGER DEFAULT " + NotePad.Notes.STATUS_ACTIVE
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
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
                    + NotePad.Notes.COLUMN_NAME_STATUS + " INTEGER DEFAULT " + NotePad.Notes.STATUS_ACTIVE + ";");
        }
    }
}
```

- **Database Name**: `DATABASE_NAME = "note_pad.db"`.
- **Database Version**: `DATABASE_VERSION = 6` (migrates v2 -> v3 -> v4 -> v5 -> v6 incrementally via `ALTER TABLE notes ADD COLUMN ...` for `category`, `color`, `is_pinned`, `status`, `tags`, and `style_spans` without destructive `DROP TABLE`).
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
    sUriMatcher.addURI(NotePad.AUTHORITY, "share_image/#", SHARE_IMAGE);

    sNotesProjectionMap = new HashMap<String, String>();
    sNotesProjectionMap.put(NotePad.Notes._ID, NotePad.Notes._ID);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_TITLE, NotePad.Notes.COLUMN_NAME_TITLE);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_NOTE, NotePad.Notes.COLUMN_NAME_NOTE);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, NotePad.Notes.COLUMN_NAME_CREATE_DATE);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_CATEGORY, NotePad.Notes.COLUMN_NAME_CATEGORY);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLUMN_NAME_COLOR);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, NotePad.Notes.COLUMN_NAME_IS_PINNED);
    sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.COLUMN_NAME_STATUS);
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

## 6. Scenario: Schema v5 Lifecycle Status & Zero-Dependency Image Streaming (`openFile`)

### 1. Scope / Trigger
- Trigger: Database schema v5 evolution (`status`) and cross-process PNG image sharing without AndroidX `FileProvider`.

### 2. Signatures
- `NotePadProvider.openFile(Uri uri, String mode) throws FileNotFoundException`
- `NotePad.Notes.CONTENT_SHARE_IMAGE_URI_BASE = Uri.parse("content://com.google.provider.NotePad/share_image/")`
- `NotePad.Notes.COLUMN_NAME_STATUS = "status"` (`STATUS_ACTIVE = 0`, `STATUS_ARCHIVED = 1`, `STATUS_TRASHED = 2`)

### 3. Contracts
- **Provider Query Purity**: `NotePadProvider.query(CONTENT_URI, ...)` MUST NOT inject implicit `WHERE status = 0` filters; workspace status filtering is strictly supplied by UI `selection` arguments so external callers and `NotePadProviderTest` observe raw table semantics.
- **Image Stream Request**: `content://com.google.provider.NotePad/share_image/<numericId>` with `mode = "r"`, `getType()` returning `"image/png"`.
- **Image Stream Backing File**: `new File(getContext().getCacheDir(), "shared_note_" + parsedId + ".png")` opened with `ParcelFileDescriptor.MODE_READ_ONLY`.

### 4. Validation & Error Matrix
- Non-`SHARE_IMAGE` URI in `openFile()` -> `FileNotFoundException("Unknown URI: " + uri)`
- Write mode (`!"r".equals(mode)`) -> `FileNotFoundException("Read-only access supported for " + uri)`
- Non-numeric path segment -> `FileNotFoundException("Invalid share image ID")` (prevents path traversal)
- Missing cached PNG -> `FileNotFoundException("Cached image not found")`

### 5. Good/Base/Bad Cases
- **Good**: Persist rendered bitmap to `cacheDir/shared_note_42.png`, dispatch `ACTION_SEND` with `ContentUris.withAppendedId(CONTENT_SHARE_IMAGE_URI_BASE, 42)` and `Intent.FLAG_GRANT_READ_URI_PERMISSION`.
- **Base**: Upgrading from Schema v2/v3/v4 preserves all rows and defaults `status` to `0` (`STATUS_ACTIVE`); JSON v4 backups without `"status"` restore with `optInt("status", STATUS_ACTIVE)`.
- **Bad**: Using `Uri.fromFile(file)` (crashes with `FileUriExposedException` on API 24+ runtimes) or concatenating unparsed path segments into `new File(cacheDir, ...)`.

### 6. Tests Required
- `NotePadProviderTest`: Schema v2/v4 -> v5 migration preserving existing rows with `status = 0`; `getType()` == `"image/png"` and `openFile()` round-trip on `share_image/#` plus write-mode rejection.

### 7. Wrong vs Correct
#### Wrong
```java
// Destructive fallback in onUpgrade wipes user data on future schema bumps
if (oldVersion >= 4) {
    db.execSQL("DROP TABLE IF EXISTS notes");
    onCreate(db);
}
```
#### Correct
```java
// Additive, non-destructive column migrations across versions
if (oldVersion < 5) {
    db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
            + NotePad.Notes.COLUMN_NAME_STATUS + " INTEGER DEFAULT " + NotePad.Notes.STATUS_ACTIVE + ";");
}
```

---

## 7. Scenario: Schema v6 Structured Multi-Tags & Decoupled WYSIWYG Style Spans

### 1. Scope / Trigger
- Trigger: Database schema v6 evolution (`tags` and `style_spans`), exact multi-tag SQLite boundary filtering, and symbol-free WYSIWYG rich-text persistence without polluting plain-text `COLUMN_NAME_NOTE` consumers.

### 2. Signatures
- `NotePad.Notes.COLUMN_NAME_TAGS = "tags"` (`TEXT DEFAULT ''`)
- `NotePad.Notes.COLUMN_NAME_STYLE_SPANS = "style_spans"` (`TEXT DEFAULT ''`)
- `TagHelper.parseTags(String rawCsv)` / `TagHelper.serializeTags(Collection<String> tags)`
- `TagHelper.buildExactTagSelection()` / `TagHelper.buildExactTagSelectionArg(String tag)`
- `RichTextSpanHelper.serializeSpans(Spanned text)` / `RichTextSpanHelper.applySpans(Spannable text, String json)`

### 3. Contracts
- **Plain-Text Invariant on `COLUMN_NAME_NOTE`**: `COLUMN_NAME_NOTE` MUST remain clean UTF-8 text free of HTML tags or inline Markdown control characters so `NotesList` 2-line previews, SQL `LIKE` keyword search, `NoteStatsHelper` counts, plain-text sharing, and `writeDataToPipe()` require no markup stripping.
- **Canonical Tag CSV Format**: `COLUMN_NAME_TAGS` stores normalized, deduplicated tag tokens joined by `","` without leading or trailing commas (e.g., `"工作,灵感"` or `""`).
- **Compact Span JSON Format**: `COLUMN_NAME_STYLE_SPANS` stores a `JSONArray` of range objects `[{"s":0,"e":5,"t":"B"}, ...]` (`B`, `I`, `U`, `HL`, `H1`), or `""` when unstyled.
- **Backup Schema v6 Compatibility**: `BackupRestoreHelper` exports `"version": 6` including `"tags"` and `"style_spans"`, and imports legacy v4/v5 backups via `optString("tags", "")` and `optString("style_spans", "")`.

### 4. Validation & Error Matrix
- Leading `#`, whitespace, or full-width commas `，` in tag input -> stripped/split and normalized by `TagHelper.parseTags()`.
- SQL LIKE wildcards (`%`, `_`, `\`) inside tag filter name -> escaped via `ESCAPE '\'` inside `TagHelper.buildExactTagSelectionArg()`.
- Null, empty, or malformed JSON in `COLUMN_NAME_STYLE_SPANS` -> logged via `Log.w` and ignored without crashing `NoteEditor`, `NoteCardRenderer`, or `RandomWalkDialog`.
- Out-of-bounds or inverted `[s, e]` offsets in `style_spans` -> clamped to `[0, text.length()]`; skipped when `clampedStart >= clampedEnd`.

### 5. Good/Base/Bad Cases
- **Good**: Filter tag `"工作"` using `((',' || tags || ',') LIKE '%,' || ? || ',%' ESCAPE '\')`, matching `"工作"` and `"工作,生活"` while excluding `"工作计划"`.
- **Base**: Upgrading from Schema v2–v5 preserves all existing notes with `tags = ''` and `style_spans = ''`.
- **Bad**: Storing `Html.toHtml()` output inside `COLUMN_NAME_NOTE` (breaks SQL `LIKE` multi-word search and leaks `<b>` tags into list previews) or filtering tags with raw `tags LIKE '%工作%'` (false-positives on superstrings).

### 6. Tests Required
- `NotePadProviderTest`: Schema v5 -> v6 non-destructive upgrade, `TagHelper` exact boundary matching (`"工作"` vs `"工作计划"`), `RichTextSpanHelper` serialize/apply/split/clamp round-trips, and `BackupRestoreHelper` v6/v5 compatibility.
- `NoteEditorTest` & `NotePadActivityTest`: Header multi-tag persistence, WYSIWYG span persistence with clean `COLUMN_NAME_NOTE`, and list tag filter verification.

### 7. Wrong vs Correct
#### Wrong
```java
// Substring LIKE falsely matches "工作计划" when filtering by tag "工作"
selection.append(NotePad.Notes.COLUMN_NAME_TAGS + " LIKE ?");
args.add("%" + selectedTag + "%");
```
#### Correct
```java
// Delimiter-wrapped boundary check matches exact tag tokens only
selection.append(TagHelper.buildExactTagSelection());
args.add(TagHelper.buildExactTagSelectionArg(selectedTag));
```

---

## Common Mistakes

- **Forgetting `notifyChange`**: Writing to the database without calling `notifyChange(uri, null)` results in UI lists and observers failing to refresh.
- **Forgetting Projection Map Registration**: Adding a column to SQL without registering it in `sNotesProjectionMap` causes `SQLiteQueryBuilder` to reject queries requesting that column.
- **Dynamic `getColumnIndex` overhead in loops**: Querying column indexes inside cursor loops instead of defining static projection indexes slows down list rendering.
- **Hardcoded String Column Names**: Using `"title"` or `"modified"` in Activities rather than `NotePad.Notes.COLUMN_NAME_TITLE`.
