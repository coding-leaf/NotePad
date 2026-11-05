# Logging Guidelines

> Logging conventions, log levels, formatting standards, and security constraints for NotePad.

---

## Overview

Logging in this repository uses the platform standard `android.util.Log` class. No third-party logging frameworks (e.g., Timber, SLF4J, Logback) are used, maintaining compatibility with the pure Android Platform SDK baseline.

---

## 1. TAG Declaration Standard

Every class performing logging must define a `private static final String TAG` constant at the top of the class body, with the value matching the class name:

```java
// app/src/main/java/com/example/android/notepad/NotesList.java
public class NotesList extends ListActivity {
    private static final String TAG = "NotesList";
    ...
}

// app/src/main/java/com/example/android/notepad/NoteEditor.java
public class NoteEditor extends Activity {
    private static final String TAG = "NoteEditor";
    ...
}

// app/src/main/java/com/example/android/notepad/NotePadProvider.java
public class NotePadProvider extends ContentProvider {
    private static final String TAG = "NotePadProvider";
    ...
}
```

### TAG Constraints
- **Length limit**: Under Android SDK API 23 and earlier, log tags should not exceed 23 characters (Android's internal `isLoggable` tag constraint).
- **Match class name**: Ensure TAG matches the simple name of the containing class.

---

## 2. Log Levels and Usage Conventions

| Log Level | Method | When to Use | Existing Code Example |
|-----------|--------|-------------|-----------------------|
| **ERROR** | `Log.e(TAG, msg)` / `Log.e(TAG, msg, tr)` | Unexpected runtime failures, unhandled actions, failed DB insertions, or unexpected type mismatches that interrupt normal flow. | `NoteEditor.java`: `Log.e(TAG, "Failed to insert new note into " + getIntent().getData());`<br>`NotesList.java`: `Log.e(TAG, "bad menuInfo", e);` |
| **WARN** | `Log.w(TAG, msg)` / `Log.w(TAG, msg, tr)` | Destructive database migrations, fallback recovery paths, or recoverable encoding warnings. | `NotePadProvider.java`: `Log.w(TAG, "Upgrading database from version " + oldVersion + " to " + newVersion + ", which will destroy all old data");` |
| **INFO** | `Log.i(TAG, msg)` | Major lifecycle events (e.g., component initialization, schema creation) if diagnostic insight is required. | Reserved for significant lifecycle milestones. |
| **DEBUG** | `Log.d(TAG, msg)` | Granular developer debugging during active feature implementation. | Temporary debugging; remove or guard before merging. |
| **VERBOSE**| `Log.v(TAG, msg)` | Extremely verbose step-by-step diagnostic traces. | Must be guarded by `Log.isLoggable(TAG, Log.VERBOSE)`. |

---

## 3. Formatting and Exception Logging

When logging caught exceptions, always pass the `Throwable` object as the third argument to preserve the stack trace in Logcat:

```java
// app/src/main/java/com/example/android/notepad/NotesList.java
try {
    info = (AdapterView.AdapterContextMenuInfo) item.getMenuInfo();
} catch (ClassCastException e) {
    Log.e(TAG, "bad menuInfo", e);
    return false;
}
```

Never format exceptions manually as strings like `Log.e(TAG, "Error: " + e.getMessage())` without passing the `Throwable`, as that strips the underlying stack trace.

---

## 4. What NOT to Log

1. **User Note Content**: Do not log full note content or body text (`COLUMN_NAME_NOTE`). User notes may contain personal, confidential, or sensitive information.
2. **PII and Credentials**: Never log user identifiers or passwords.
3. **Repetitive UI Operations**: Never place log statements inside UI rendering loops (such as `onDraw()` in `NoteEditor$LinedEditText` or `getView()` in list adapters) as it severely degrades scrolling performance.

---

## Common Mistakes

- **Creating dynamic tags**: Declaring `Log.d(this.getClass().getSimpleName(), ...)` creates garbage objects on every log invocation. Always use `private static final String TAG`.
- **Swallowing stack traces**: Calling `Log.e(TAG, e.toString())` instead of `Log.e(TAG, "Operation failed", e)`.
- **Logging sensitive note data**: Printing user inputs to Logcat where other apps or system dumps can read them.
