# Error Handling

> Exception strategy, error propagation, fallback patterns, and UI error handling in NotePad.

---

## Overview

In NotePad's architecture, errors are handled at two distinct boundaries:
1. **The ContentProvider boundary**: Enforces strict URI contracts and schema invariants, throwing standard Android runtime exceptions (`IllegalArgumentException`, `SQLException`).
2. **The Activity UI boundary**: Handles null or invalid cursors gracefully, protects against runtime type mismatches, logs diagnostic failures with `Log.e`, and directs user feedback via string resources.

---

## 1. ContentProvider Error Patterns (`NotePadProvider.java`)

### 1.1 Strict URI Validation (`IllegalArgumentException`)
`NotePadProvider` methods validate the incoming URI using `sUriMatcher.match(uri)`. If the URI pattern does not match supported routes, an `IllegalArgumentException` is immediately thrown:

```java
// In NotePadProvider.java (query, getType, getStreamTypes, delete, update):
switch (sUriMatcher.match(uri)) {
    case NOTES:
        // handle notes collection
        break;
    case NOTE_ID:
        // handle single note
        break;
    default:
        throw new IllegalArgumentException("Unknown URI " + uri);
}
```

For inserts, only the directory URI (`NOTES`) is valid:
```java
if (sUriMatcher.match(uri) != NOTES) {
    throw new IllegalArgumentException("Unknown URI " + uri);
}
```

### 1.2 Insertion Failure Handling (`SQLException`)
When calling `db.insert(...)`, if the row ID returned is `<= 0`, the provider throws an `android.database.SQLException`:

```java
long rowId = db.insert(NotePad.Notes.TABLE_NAME, NotePad.Notes.COLUMN_NAME_NOTE, values);

if (rowId > 0) {
    Uri noteUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, rowId);
    getContext().getContentResolver().notifyChange(noteUri, null);
    return noteUri;
}

throw new SQLException("Failed to insert row into " + uri);
```

### 1.3 Defensive Field Initialization
To prevent `NullPointerException` and SQL constraint violations during inserts, `NotePadProvider` creates defensive copies of input `ContentValues` and seeds required defaults:

```java
ContentValues values = (initialValues != null) ? new ContentValues(initialValues) : new ContentValues();

if (!values.containsKey(NotePad.Notes.COLUMN_NAME_CREATE_DATE)) {
    values.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, Long.valueOf(System.currentTimeMillis()));
}
if (!values.containsKey(NotePad.Notes.COLUMN_NAME_TITLE)) {
    values.put(NotePad.Notes.COLUMN_NAME_TITLE, Resources.getSystem().getString(android.R.string.untitled));
}
if (!values.containsKey(NotePad.Notes.COLUMN_NAME_NOTE)) {
    values.put(NotePad.Notes.COLUMN_NAME_NOTE, "");
}
```

---

## 2. Activity & UI Error Handling Patterns

### 2.1 Failed Insert in `NoteEditor`
When inserting a new note (`STATE_INSERT`), `NoteEditor` immediately attempts an insert in `onCreate()`. If the returned URI is `null`, it logs the error, terminates the activity, and returns `RESULT_CANCELED`:

```java
// app/src/main/java/com/example/android/notepad/NoteEditor.java
mUri = getContentResolver().insert(intent.getData(), null);

if (mUri == null) {
    Log.e(TAG, "Failed to insert new note into " + getIntent().getData());
    finish();
    return;
}
```

### 2.2 Null or Empty Cursor in `NoteEditor.onResume()`
When loading a note in `onResume()`, the cursor must be checked. If null or empty, rather than crashing or throwing an uncaught exception, the editor displays user-facing error strings and sets an error title:

```java
// app/src/main/java/com/example/android/notepad/NoteEditor.java
if (mCursor != null) {
    mCursor.requery();
    mCursor.moveToFirst();
    // populate title and body
} else {
    // Something went wrong; the Cursor should always contain data.
    setTitle(getText(R.string.error_title));
    mText.setText(getText(R.string.error_message));
}
```

### 2.3 Context Menu Info Cast Safety in `NotesList`
When accessing `item.getMenuInfo()` in context menus, the info object must be cast to `AdapterView.AdapterContextMenuInfo`. Wrap this in a `try / catch (ClassCastException e)` to avoid crashing when third-party or custom menu items are injected:

```java
// app/src/main/java/com/example/android/notepad/NotesList.java
AdapterView.AdapterContextMenuInfo info;

try {
    info = (AdapterView.AdapterContextMenuInfo) item.getMenuInfo();
} catch (ClassCastException e) {
    Log.e(TAG, "bad menuInfo", e);
    return false; // triggers default processing
}
```

---

## 3. Empty Content Auto-Cleanup vs. Explicit Save (`onPause`)

In `NoteEditor.onPause()`, distinguish between an explicit user save (`R.id.menu_save`, tracked via `mExplicitSave = true`) and navigating away with Back on an empty note:
- If `isFinishing() && (length == 0) && !mExplicitSave`, delete the empty record row, set `RESULT_CANCELED`, and show a `Toast` with `R.string.nothing_to_save`.
- If `mExplicitSave` is `true`, preserve the note with the default `<Untitled>` title even when `length == 0`.

```java
if (isFinishing() && (length == 0) && !mExplicitSave) {
    setResult(RESULT_CANCELED);
    deleteNote();
    Toast.makeText(this, R.string.nothing_to_save, Toast.LENGTH_SHORT).show();
}
```

---

## Common Mistakes

1. **Swallowing exceptions without logging**: Catching runtime exceptions and doing nothing makes debugging provider issues impossible. Always log using `Log.e(TAG, "message", exception)`.
2. **Ignoring `null` cursor returns**: Calling `cursor.moveToFirst()` or `cursor.getString()` without checking `cursor != null` causes `NullPointerException` if a note was deleted concurrently.
3. **Hardcoding error messages in Java code**: Error strings shown to the user must use `R.string.error_title` and `R.string.error_message` from `strings.xml`.
