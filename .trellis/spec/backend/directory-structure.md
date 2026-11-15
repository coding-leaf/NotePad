# Directory Structure

> Directory layout, component responsibilities, and naming conventions for the NotePad project.

---

## Overview

The NotePad project follows the single-module Android Gradle project layout (`app`), written in pure Java (API 11–23) without external libraries. Code is divided cleanly between the Contract / Data Provider layer and the Activity UI layer, supported by structured XML resources and JUnit 3 instrumentation tests.

---

## Directory Layout

```
NotePad/
├── app/
│   ├── build.gradle                             # Module build script (compileSdk 23, pure platform SDK)
│   └── src/
│       ├── androidTest/                         # Instrumentation test sources
│       │   └── java/com/example/android/notepad/
│       │       ├── NoteEditorTest.java          # Editor lifecycle, todo, color, and pin test
│       │       ├── NotePadActivityTest.java     # Activity launch, filter bar, sort, backup test
│       │       ├── NotePadProviderTest.java     # Provider CRUD, schema v4 upgrade & pipe test
│       │       └── TitleEditorTest.java         # Title edit dialog launch & persistence test
│       └── main/
│           ├── AndroidManifest.xml              # Application manifest, provider authority, intent filters
│           ├── java/com/example/android/notepad/
│           │   ├── NotePad.java                 # Public contract (Schema v6 columns, status & color constants, share_image URI)
            │   ├── NotePadProvider.java         # ContentProvider, SQLiteOpenHelper (v6), PipeDataWriter & openFile(share_image/#)
            │   ├── NotesList.java               # Launcher Activity (workspace switcher, category/tag filters, batch coordinator)
            │   ├── NoteEditor.java              # Editor Activity (header multi-tags, WYSIWYG format bar, LinedEditText)
            │   ├── TitleEditor.java             # Dialog Activity to edit note titles
            │   ├── NotesLiveFolder.java         # Activity responding to CREATE_LIVE_FOLDER action
            │   ├── data/
            │   │   ├── BackupRestoreHelper.java # Schema v4–v6 JSON export, import & smart deduplication
            │   │   └── NoteStatsHelper.java     # 112-day calendar bucketing, streak, char & todo aggregation
            │   ├── util/
            │   │   ├── CardColorHelper.java     # Rounded card, multi-select highlight & badge tinting
            │   │   ├── NoteCardRenderer.java    # Offscreen StaticLayout 720px long-image renderer with rich spans & tags
            │   │   ├── NoteShareHelper.java     # Plain-text & PNG share chooser helper
            │   │   ├── RichTextSpanHelper.java  # WYSIWYG custom span subclasses, range splitting & JSON persistence
            │   │   ├── SearchHighlightHelper.java # Case-insensitive SpannableString keyword highlighter
            │   │   ├── TagHelper.java           # Multi-tag CSV normalization, distinct lookup & SQL boundary filter
            │   │   └── TodoHelper.java          # ☐/☑, bullet (•) & numbered (1.) toggling and Enter auto-continuation
            │   └── widget/
            │       ├── BatchActionBarView.java  # Bottom floating capsule bar for multi-select batch actions
            │       ├── HeatmapView.java         # Pure Canvas 16x7 contribution heatmap with day hit-testing
            │       ├── InsightsHeatmapDialog.java # Secondary-menu dialog hosting knowledge metrics & HeatmapView
            │       ├── NotebookHubDialog.java   # Grouped notebook directory & lifecycle space switcher dialog
            │       └── RandomWalkDialog.java    # Random historical note review card dialog
│           └── res/
│               ├── drawable/                    # Default resolution drawable assets
│               ├── drawable-hdpi/               # High-density bitmap drawables
│               ├── drawable-ldpi/               # Low-density bitmap drawables
│               ├── layout/                      # UI layout XML files
│               │   ├── note_editor.xml          # Unified editor layout (inline title, meta bar, todo toggle, NoteEditor$LinedEditText)
│               │   ├── notes_list.xml           # Main list container (horizontal category filter bar, ListView, empty view, bottom-right FAB)
│               │   ├── noteslist_item.xml       # ListView card item layout (section header, icon, text1, summary, timestamp, category/todo badges, right-side pin button)
│               │   └── title_editor.xml         # Title editor dialog layout (EditText + OK Button)
│               ├── menu/                        # Options and context menu definitions
│               │   ├── editor_options_menu.xml  # Save, revert, delete options for NoteEditor
│               │   ├── list_context_menu.xml    # Open, copy, delete context menu for NotesList
│               │   └── list_options_menu.xml    # Search (SearchView), add, paste options for NotesList
│               └── values/
│                   ├── colors.xml               # Material color palette resources
                    ├── strings.xml              # Localized UI string resources
                    └── styles.xml               # AppTheme Material Light theme & status bar styles
├── gradle/
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties            # Gradle 8.13 distribution configuration
├── build.gradle                                 # Root build script (AGP 8.13.2)
├── settings.gradle                              # Subproject configuration (include ':app')
└── gradlew / gradlew.bat                        # Gradle wrapper execution scripts
```

---

## Component & Module Responsibilities

### 1. Contract Layer (`NotePad.java`)
- **Authority and Contract Constants**: Defines `AUTHORITY = "com.google.provider.NotePad"`.
- **Inner Contract Class (`NotePad.Notes`)**: Implements `android.provider.BaseColumns` (`_ID`, `_COUNT`). Defines table name (`notes`), collection URI (`CONTENT_URI`), item URI base (`CONTENT_ID_URI_BASE`), URI pattern (`CONTENT_ID_URI_PATTERN`), Live Folder URI (`LIVE_FOLDER_URI`), custom MIME types (`CONTENT_TYPE`, `CONTENT_ITEM_TYPE`), default sort order (`DEFAULT_SORT_ORDER = "is_pinned DESC, modified DESC"`), column names (`title`, `note`, `created`, `modified`, `category`, `color`, `is_pinned`, `status` with `STATUS_ACTIVE` / `STATUS_TRASHED`), and paper color constants.
- **No instantiations**: Non-instantiable `final` class with `private NotePad() {}` and `private Notes() {}`.

### 2. Data Persistence Layer (`NotePadProvider.java`)
- **ContentProvider**: Encapsulates all SQLite storage and retrieval. Responds to `content://com.google.provider.NotePad/...` URIs.
- **Embedded Database Helper (`NotePadProvider.DatabaseHelper`)**: Static package-private class extending `SQLiteOpenHelper`. Creates `notes` table and handles upgrades. Package-private visibility allows testing with `getOpenHelperForTest()` in `NotePadProviderTest`.
- **Streaming Provider**: Implements `ContentProvider.PipeDataWriter<Cursor>` and `openTypedAssetFile` to stream note text across process boundaries.

### 3. UI Layer (Activities)
- **`NotesList` (`ListActivity`)**: Application launcher activity. Displays notes list via `SimpleCursorAdapter`. Handles `ACTION_MAIN`, `ACTION_VIEW`, `ACTION_EDIT`, `ACTION_PICK`, and `ACTION_GET_CONTENT`. Dynamic alternative menu extension registration.
- **`NoteEditor` (`Activity`)**: Full-screen editor (`@style/AppTheme`). Manages edit vs insert states (`STATE_EDIT`, `STATE_INSERT`). Automatically creates notes upon insertion and commits edits on `onPause()`. Contains the custom view `LinedEditText`.
- **`TitleEditor` (`Activity`)**: Dialog window (`@android:style/Theme.Holo.Dialog`) for editing single note titles triggered by `com.android.notepad.action.EDIT_TITLE`.
- **`NotesLiveFolder` (`Activity`)**: Headless shortcut activity handling `ACTION_CREATE_LIVE_FOLDER`. Configures and returns live folder intents, then immediately finishes.

### 4. Manifest Intent Filters & MIME Types (`AndroidManifest.xml`)
- MIME directory type: `vnd.android.cursor.dir/vnd.google.note`
- MIME item type: `vnd.android.cursor.item/vnd.google.note`
- Custom actions:
  - `com.android.notepad.action.EDIT_NOTE`
  - `com.android.notepad.action.EDIT_TITLE`

---

## Naming Conventions

### Java Classes and Interfaces
- **UpperCamelCase**: Classes, static inner classes, and interfaces.
  - Examples: `NotePad`, `NoteEditor`, `NotesList`, `NotesLiveFolder`.
- **Inner Classes**:
  - Contract inner classes: `NotePad.Notes`
  - Database helpers: `NotePadProvider.DatabaseHelper`
  - Custom views: `NoteEditor.LinedEditText`

### Methods and Variables
- **lowerCamelCase**: Method names and local variables.
  - Examples: `updateNote()`, `cancelNote()`, `showTitleEditor()`.
- **Member Variables**: Prefixed with `m` (standard Android source convention).
  - Examples: `mUri`, `mCursor`, `mText`, `mState`, `mOriginalContent`.
- **Static Variables**: Prefixed with `s`.
  - Examples: `sUriMatcher`, `sNotesProjectionMap`, `sLiveFolderProjectionMap`.
- **Constants**: Upper-case with underscores (`UPPER_SNAKE_CASE`).
  - Examples: `AUTHORITY`, `COLUMN_NAME_TITLE`, `DEFAULT_SORT_ORDER`, `STATE_EDIT`.

### Resources and Identifiers
- **Layout Files**: `snake_case.xml`.
  - Examples: `note_editor.xml`, `noteslist_item.xml`, `title_editor.xml`.
- **Menu Files**: `<screen>_<type>_menu.xml` in `snake_case`.
  - Examples: `editor_options_menu.xml`, `list_options_menu.xml`, `list_context_menu.xml`.
- **View IDs**: `lowerCamelCase` or `snake_case` with `@+id/`.
  - Examples: `@+id/note`, `@+id/title`, `@+id/ok`, `@+id/menu_save`, `@+id/context_open`.
  - Platform IDs: `@android:id/text1`, `@android:id/list`.
- **String Resource Keys**: `snake_case` categorized by purpose.
  - Examples: `app_name`, `title_notes_list`, `menu_save`, `error_message`, `nothing_to_save`.

---

## Examples

- **Public Contract Model**: `app/src/main/java/com/example/android/notepad/NotePad.java`
- **Data Provider Implementation**: `app/src/main/java/com/example/android/notepad/NotePadProvider.java`
- **UI List / Activity Architecture**: `app/src/main/java/com/example/android/notepad/NotesList.java`
- **Stateful Activity & Custom View**: `app/src/main/java/com/example/android/notepad/NoteEditor.java`
- **Mock-isolated Provider Test**: `app/src/androidTest/java/com/example/android/notepad/NotePadProviderTest.java`
