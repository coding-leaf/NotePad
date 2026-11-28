# Quality Guidelines

> Code quality standards, forbidden anti-patterns, required conventions, and testing protocols for NotePad.

---

## Overview

The NotePad repository is an intentional reference implementation of pure Android Platform SDK patterns (`minSdk 23`, `targetSdk 36`, `compileSdk 37`). Code written in this repository must maintain this clean, dependency-free architecture without introducing third-party abstractions or accidental regressions.

---

## 1. Forbidden Patterns

### 1.1 Do NOT Introduce AndroidX, Support Library, or Third-Party Dependencies
- **Forbidden**: Adding dependencies such as `androidx.appcompat:appcompat`, `androidx.core:core`, `com.google.android.material:material`, RxJava, Dagger, or Retrofit into `app/build.gradle`.
- **Reason**: NotePad is designed as a standalone, zero-dependency platform SDK sample. Introducing AndroidX or external libraries breaks toolchain compatibility, changes base classes (`Activity` -> `AppCompatActivity`), and violates project architecture.
- **Rule**: Rely strictly on standard Android Platform SDK classes (`android.app.Activity`, `android.app.ListActivity`, `android.content.ContentProvider`, `android.database.sqlite.SQLiteOpenHelper`).

### 1.2 Do NOT Hardcode User-Facing Strings
- **Forbidden**: Hardcoding English text in Java code (e.g., `setTitle("Notes")` or `mText.setText("An error occurred")`) or in XML layouts.
- **Reason**: Violates Android localization and resource management standards.
- **Rule**: All user-visible strings must be defined in `app/src/main/res/values/strings.xml` and referenced via `R.string.<name>`.

### 1.3 Do NOT Omit Columns from `NotePadProvider.sNotesProjectionMap`
- **Forbidden**: Adding a column to the `notes` SQL schema in `DatabaseHelper` without declaring it in `NotePadProvider.sNotesProjectionMap`.
- **Reason**: `SQLiteQueryBuilder` uses `sNotesProjectionMap` to validate and map queried columns. Missing columns result in an `IllegalArgumentException` at runtime when queried.

### 1.4 Do NOT Mutate Database Without Invoking `notifyChange()`
- **Forbidden**: Calling `db.insert()`, `db.update()`, or `db.delete()` in `NotePadProvider` without immediately calling `getContext().getContentResolver().notifyChange(uri, null)`.
- **Reason**: Live cursors, UI adapters (`SimpleCursorAdapter`), and registered content observers rely on change notifications to refresh UI lists.

### 1.5 Do NOT Bypass Contract Constants
- **Forbidden**: Using raw string literals for table names (`"notes"`), column names (`"title"`), authorities (`"com.google.provider.NotePad"`), or URI strings in activities or helpers.
- **Rule**: Always import and use `NotePad.Notes.TABLE_NAME`, `NotePad.Notes.COLUMN_NAME_TITLE`, `NotePad.Notes.CONTENT_URI`, etc.

---

## 2. Required Patterns

### 2.1 Static Projection Arrays and Index Constants
To maximize query performance and avoid dynamic column index resolution overhead in UI rendering loops, every Activity querying the database must define static projection arrays and accompanying integer column indexes:

```java
// app/src/main/java/com/example/android/notepad/NotesList.java
private static final String[] PROJECTION = new String[] {
    NotePad.Notes._ID,               // 0
    NotePad.Notes.COLUMN_NAME_TITLE, // 1
};
private static final int COLUMN_INDEX_TITLE = 1;
```

### 2.2 Activity State Persistence on Pause (`onPause`)
The note editor does not rely on an explicit "Save" button to persist data. Per Android application design guidelines:
- Commit note edits to the ContentProvider inside `NoteEditor.onPause()`.
- If an inserted note has zero content length when finishing without an explicit Save (`!mExplicitSave`), delete the initial empty note record, return `RESULT_CANCELED`, and notify the user via `R.string.nothing_to_save`; if explicitly saved via `R.id.menu_save`, preserve the `<Untitled>` note.
- Save transient instance state in `onSaveInstanceState(Bundle outState)` (e.g., `ORIGINAL_CONTENT`).

### 2.3 Manifest Intent Filter & MIME Type Preservation
Preserve the custom MIME types and Intent actions declared in `AndroidManifest.xml`:
- Directory MIME type: `vnd.android.cursor.dir/vnd.google.note`
- Item MIME type: `vnd.android.cursor.item/vnd.google.note`
- Actions: `com.android.notepad.action.EDIT_NOTE`, `com.android.notepad.action.EDIT_TITLE`

---

### 2.4 Soft-Delete / Status Transitions Before `finish()` in `NoteEditor`
Because `NoteEditor.onPause()` automatically persists `mCurrentStatus` and editor fields via `updateNote()`, any action in `NoteEditor` that mutates lifecycle status (such as moving a note to Trash via `STATUS_TRASHED` or permanent delete) before calling `finish()` MUST either update `mCurrentStatus` / `mCurrentPinned` in memory or close and null out `mCursor` first. Otherwise, `onPause()` will overwrite the database row back to its stale `STATUS_ACTIVE` value.

### 2.5 Explicit Component Targeting for Internal Activity Intents
Android Gradle Plugin Lint enforces `UnsafeImplicitIntentLaunch`. When launching internal activities (`NoteEditor`, `TitleEditor`) via `ACTION_EDIT`, `ACTION_INSERT`, or `ACTION_PASTE`, always attach `.setClass(context, NoteEditor.class)` while preserving the Intent action and data URI.

### 2.6 Child Button Focusability Inside ListView Items
When placing interactive `ImageButton` or `Button` controls inside a `ListView` item layout (such as `@+id/btn_item_pin` in `noteslist_item.xml`), calling `setOnClickListener(...)` on Android API 26+ runtimes implicitly resets the view's focusability, which blocks `ListView.onListItemClick()`. Always explicitly call:
```java
pinButton.setFocusable(false);
pinButton.setFocusableInTouchMode(false);
```
after attaching click listeners inside `bindView()`.

### 2.7 Scoping `@android:id/empty` Inside the List Viewport
Never place `@android:id/empty` directly centered inside a full-screen root `FrameLayout` when top navigation bars or filter banners exist, otherwise empty states paint over top bars. Always wrap `@android:id/list` and `@android:id/empty` together inside a dedicated `<FrameLayout android:layout_height="0dp" android:layout_weight="1">` below all headers.

### 2.8 Custom `CharacterStyle` Subclass Isolation in `EditText` (`SPAN_COMPOSING` & Multi-Feature Spans)
Android IME soft keyboards attach raw `android.text.style.UnderlineSpan` flagged with `Spanned.SPAN_COMPOSING` during active text composition, while `TodoHelper.applyTodoCompletedSpans()` refreshes completed-todo spans on every `afterTextChanged()` pass:
- **Never** clear broad platform base classes (`editable.getSpans(0, len, StrikethroughSpan.class)` or `ForegroundColorSpan.class`) in a `TextWatcher`, as doing so wipes user-applied rich-text spans. Always bind and clear feature-specific marker subclasses (`TodoStrikethroughSpan`, `TodoForegroundColorSpan`, `RichBoldSpan`, `RichUnderlineSpan`, etc.).
- **Never** serialize spans carrying `(spanned.getSpanFlags(span) & Spanned.SPAN_COMPOSING) != 0` or raw platform `UnderlineSpan` instances into persistent `COLUMN_NAME_STYLE_SPANS`.
- **Guard pending typing styles & Undo/Redo across IME `endBatchEdit()` & `Editable.replace()`**:
  - `InputConnection.endBatchEdit()` -> `TextView.finishBatchEdit()` dispatches `onSelectionChanged()` *after* `TextWatcher.afterTextChanged()` has already completed. Track the post-edit collapsed cursor index (`mExpectedCursorAfterEdit`) so `onSelectionChanged()` only clears `mPendingTypingStyles` / `mDisabledTypingStyles` on genuine cursor jumps or non-collapsed range selections.
  - Because `Spanned.SPAN_EXCLUSIVE_INCLUSIVE` (`SPAN_POINT_POINT`) collapses to zero length `[end, end)` when an IME `setComposingText()` replaces `[pos, pos+1)` via `Editable.replace()`, snapshot active inline `Rich*Span` types in `beforeTextChanged()` on replacement (`count > 0 && after > 0`) and restore them in `afterTextChanged()`.
  - `RichTextSpanHelper` supports `H1` (`RichHeadingSpan`), `H2` (`RichSubheadingSpan`), `H3` (`RichSmallHeadingSpan`), `QT` (`RichQuoteSpan`, left stripe + muted text), `B`, `I`, `U`, `S` (`RichStrikethroughSpan`, isolated from `TodoStrikethroughSpan`), `HL`, `AC` (`RichAlignCenterSpan`), `AR` (`RichAlignRightSpan`), and `clearFormattingInSelectionOrLine()`. Never attach `Spanned.SPAN_PARAGRAPH` to alignment/block spans in `EditText` (use `Spanned.SPAN_EXCLUSIVE_EXCLUSIVE` on `[lineStart, lineEnd]` to avoid boundary runtime exceptions).
  - `EditorUndoManager` snapshots `{title, body, styleSpansJson, selStart, selEnd, focusOnTitle}` (max 50 steps) with debounced typing merge, skips recording while `SPAN_COMPOSING` is active, and replays under a mute guard (`mIsReplayingUndo`) so `TextWatcher` never loops or re-triggers todo auto-continuation.
- In `NoteEditor`, track `mOriginalTags` and `mOriginalStyleSpans` alongside `mOriginalContent` so tag-only or style-only edits are persisted on `onPause()` and rolled back cleanly on `revertNote()`.

### 2.9 Modern Screen Adaptation, Edge-to-Edge (`targetSdk 36`) & `UiInsetsHelper`
On Android 15/16 (`targetSdk >= 35`), Edge-to-Edge is enforced by the system. All Activities and Dialogs must centralize inset, cutout, IME, and responsive sizing logic through `app/src/main/java/com/example/android/notepad/util/UiInsetsHelper.java` (KISS single entry point):
- **Never accumulate padding across repeated `onApplyWindowInsets` passes**: Always record initial baseline padding/margin once and compute `baseline + inset` on each callback.
- **System Bars & DisplayCutout**: Consume `WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()` on API 30+ (and `getSystemWindowInset*()` + `DisplayCutout.getSafeInset*()` on API 28–29). Keep `values-v28/styles.xml` with `android:windowLayoutInDisplayCutoutMode="shortEdges"`.
- **IME Bottom Inset in Editors**: In `NoteEditor` (with `windowSoftInputMode="adjustResize|stateHidden"`), apply `Math.max(systemBars.bottom, ime.bottom)` so Edge-to-Edge never allows the soft keyboard to occlude the cursor or bottom text.
- **Responsive Dialog Windows**: Always size custom dialogs (`NotebookHubDialog`, `InsightsHeatmapDialog`, `RandomWalkDialog`) via `UiInsetsHelper.applyResponsiveDialogWindow(...)` (`WindowMetrics` on API 30+) with both max width (`dimens.xml`) and safe viewport height caps so landscape/tablets never stretch or clip.
- **48dp Touch Target Drawable Contract (`StateListDrawable` Gotcha)**: When expanding a button's hit target to `>= 48dp` while preserving compact visual pills, **keep `<selector>` as the XML root element** wrapping `<layer-list>` insets (e.g., `res/drawable/bg_format_toggle_touch.xml`).
  - **Wrong**: `<inset><selector>...</selector></inset>` → `view.getBackground()` becomes `InsetDrawable`, breaking `instanceof StateListDrawable` checks in `NoteEditorTest`.
  - **Correct**: `<selector><item ...><layer-list><item android:top="6dp" android:bottom="6dp">...</item></layer-list></item></selector>` → preserves `StateListDrawable` AND `48dp` touch target.
- **Manifest & Deprecated API Hygiene**:
  - Every component with `<intent-filter>` must explicitly declare `android:exported` (`targetSdk >= 31`).
  - Use `View.setBackground()` (not `View.setBackgroundDrawable()`), `getContentResolver().query()` with safe `Cursor` lifecycle management (not `managedQuery()` / `Cursor.requery()`), `dp` (not `dip`), and `@style/AppDialogTheme` (not `Theme.Holo.Dialog`).
  - Preserve `useLibrary 'android.test.runner'`, `useLibrary 'android.test.base'`, and `useLibrary 'android.test.mock'` in `app/build.gradle` so all JUnit 3 tests compile and run cleanly on `compileSdk 37` / API 36.
- **Category Drawer, Top Capsule Bar & Preset Picker Invariant**:
  - `NotebookHubDialog` acts as a pure-SDK full-height left collapsible navigation drawer (supports collapse button, scrim tap, horizontal drag-to-dismiss, system back, `+ 新建` notebook creation, and long-press safe deletion via `deleteNotebookEverywhere()`).
  - **Drawer vs. Top Bar Data Split**: `NotebookHubDialog.getDrawerNotebooks()` displays all non-hidden `R.array.preset_categories` (in preset declaration order) merged with custom & active DB categories, persisting deleted presets in `hidden_preset_notebooks_json` (unhidden if recreated via `saveCustomNotebook()` or assigned to an active note). Meanwhile `NotebookHubDialog.getMergedNotebooks()` remains scoped to custom + active DB categories so `NotesList`'s top capsule bar stays compact and preserves `NotePadActivityTest#testCategoryCapsuleBarAndDynamicFiltering`.
- **Unified Light Paper-and-Ink Design System & Editor Strict 3-State Separation**:
  - The entire app (`NotesList` via `BaseAppTheme` light flat `ActionBar`, `NotebookHubDialog` with monochrome `sidebar_ic_*.xml` vectors, `InsightsHeatmapDialog` with crisp `12dp`/`8dp`/`2.5dp` geometry, `RandomWalkDialog`, `CardColorHelper`, and `NoteEditor`) follows one cohesive calm light paper-and-ink visual language (`#F7F7F8` canvas, `#1A1A1A`/`#1F1F23` ink, `#FFF4D9` soft warm-amber active tint, zero raw UI emojis or saturated royal-blue headers).
  - `CardColorHelper.getAllThemes()` is the single source of truth for the 6 paper/card themes (`NotePad.Notes.COLOR_*` including `COLOR_MIST_LAVENDER`), consumed uniformly by `NotesList`, `NoteEditor`, `NoteCardRenderer`, and `RandomWalkDialog`. Always use `RippleDrawable` + `elevation` + `ViewOutlineProvider.BACKGROUND`, and normalize unknown/legacy colors via `CardColorHelper.normalizeColor()`.
  - `NoteEditor` enforces **strict 3-state mutual exclusion** at the bottom: (1) Idle -> centered `editor_floating_dock` only; (2) IME active -> full-width `editor_quick_bar` only (tapping `[ / ]` anchors a scrollable slash-command `PopupWindow` directly above the cursor text via `EditText.getLayout()`, clamping height so it never occludes the cursor line and flipping below only when top space is insufficient); (3) Secondary panel (`FORMAT` / `APPEARANCE` / `INSERT`) -> `editor_secondary_panel_container` (`wrap_content`, zero clipping) ONLY, with `editor_quick_bar`, `editor_floating_dock`, and slash popup all hidden/dismissed.

### 2.10 Paper Dialog Styling, Non-Modal Format Cursor Sync & Main-Thread Hot-Path Contracts
1. **Paper Dialog Helper & `InsetDrawable` Padding Gotcha**:
   - All native `AlertDialog` instances (`NotesList`, `NoteEditor`, `CategoryPickerDialog`, `NotebookHubDialog`, `NoteShareHelper`) must call `PaperDialogHelper.applyPaperStyle(dialog, context[, destructivePositive])` **after** `dialog.show()`, and use `PaperDialogHelper.createPaperEditText(...)` for dialog inputs.
   - **Wrong**: Calling `view.setPadding(12dp, 6dp, 12dp, 6dp)` *before* `view.setBackground(new InsetDrawable(bg, 0, 6dp, 0, 6dp))` — Android overwrites the view's padding with `InsetDrawable`'s `(0, 6dp, 0, 6dp)`, collapsing horizontal padding to `0px`.
   - **Correct**: Apply `setBackground(RippleDrawable / GradientDrawable)` first and call `setPadding(...)` afterward without an `InsetDrawable` that zeroes horizontal insets.
   - Never add decorative Unicode emojis to `strings.xml`, `CategoryPickerDialog`, or `NoteCardRenderer`; only preserve functional todo markers `☐` (`\u2610`) and `☑` (`\u2611`).
2. **Plan A1 Category/Tag Filter Decoupling (`NotesList` + `TagHelper`)**:
   - `category_chips_container` renders notebook category chips only; `#tag` filtering lives in the fixed right-end trigger (`btn_tag_filter_container` / `btn_tag_filter` / `btn_clear_tag_filter`) backed by a paper-ink `PopupWindow` (dismissed in `onPause()`/`onDestroy()`).
   - `TagHelper.queryDistinctTags(ContentResolver, String categoryFilter)` must filter active notes with `(status IS NULL OR status = 0)` (`null` = all active, `""` = uncategorized, non-empty = exact category).
   - `NotesList.onSaveInstanceState` must persist `mCurrentCategory` with a boolean sentinel (`STATE_HAS_CURRENT_CATEGORY`) so `null` (all notes) and `""` (uncategorized) round-trip distinctly.
3. **Non-Modal Format Panel Cursor Sync (`NoteEditor`, API 23+)**:
   - While `mActivePanel == BottomPanelMode.FORMAT` (and note is editable), centralize `mText.setShowSoftInputOnFocus(false)` inside `updateEditorSoftInputPolicy()` and do not close the format panel on body tap, so tapping or dragging selection handles updates format button states live without summoning the IME.
   - **Mandatory invariant**: Every exit path (`closeSecondaryPanel`, panel `X`, back key/gesture, panel switch, IME show, title tap, read-only, `onPause`) must restore `mText.setShowSoftInputOnFocus(true)` so subsequent taps on `mText` reopen the soft keyboard.
   - Multi-line block/list checks (`RichTextSpanHelper.isBlockStyleOnLine`, `TodoHelper.isLine*(text, start, end)`) must evaluate all covered non-empty lines while skipping `\n` boundaries; `syncFormatButtonStates()` must reset all buttons when `mTitleText.hasFocus()`.
4. **Main-Thread Hot-Path & Lifecycle Hygiene**:
   - **Lazy Undo Debounce**: Never pass eager `captureEditorSnapshot()` into debounced `EditorUndoManager.scheduleTypingCommit(...)` (Java evaluates arguments before debounce, causing full Span JSON serialization on every keystroke). Pass a `SnapshotProvider` callback, flush pending commits via `flushPendingTypingCommit()` before `undo()`, `redo()`, explicit formatting actions, and `onPause()`, and clear callbacks in `onDestroy()`.
   - **Localized Typing Work**: Use `TodoHelper.applyTodoCompletedSpans(editable, start, end)` in `TextWatcher`, narrow `RichTextSpanHelper.isStyleActive()` to the local cursor/line range, skip hidden format-panel button refreshes during plain typing, and dedup `setPadding` via `setPaddingIfChanged(...)` in `UiInsetsHelper.applyEditorRootInsets()`.
   - **`BitmapShader` & Test Lifecycle**: In `LinedEditText.onDetachedFromWindow()`, null both `mDotTileBitmap` and `mDotShader` when recycling so re-attach safely recreates the tile. In `NoteEditorTest.tearDown()`, await `mLaunchedActivity.isDestroyed()` to prevent delayed `onPause()` writes from racing the next test's fresh SQLite row `_id=1`.

### 2.11 Locale-Independent Chinese Date Patterns & Demo Asset Contracts
- **Chinese Date/Month Patterns (`strings.xml`)**: For Chinese-first UI headers formatted via `new SimpleDateFormat(pattern, Locale.getDefault())`, use numeric fields with explicit Chinese literals (e.g., `yyyy年M月` in `R.string.month_header_format`, `yyyy.MM.dd HH:mm` in `R.string.date_time_format`) rather than locale-sensitive word tokens such as `MMMM yyyy`.
  - **Wrong**: `<string name="month_header_format">MMMM yyyy</string>` → emits English `November 2026` on `en_US` AVDs and month-first `十一月 2026` on `zh_CN`.
  - **Correct**: `<string name="month_header_format">yyyy年M月</string>` → deterministically renders `2026年11月` / `2026年9月` across locales and satisfies `NotePadActivityTest#testMonthHeaderUsesChineseFormat`.
- **AVD Demo DB Ordering & Deliverable APK**:
  - `connectedDebugAndroidTest` clears `notes` in `setUp()`/`tearDown()`. When refreshing `docs/screenshots/*.png` on an AVD, always install via `adb install -r` and capture screenshots **before** executing `connectedDebugAndroidTest`.
  - `.gitignore` ignores `*.apk` globally with an explicit `!docs/NotePad-debug.apk` whitelist; keep `docs/NotePad-debug.apk` SHA-256 identical to the latest `app/build/outputs/apk/debug/app-debug.apk` whenever shipping a release/doc update.

---

## 3. Testing Requirements

### 3.1 ContentProvider Testing (`NotePadProviderTest.java`)
- Note on `openFile` / cache tests: `NotePadProvider.openFile()` resolves `getContext().getCacheDir()` on the provider's isolated context; tests seeding cache files must write to `getProvider().getContext().getCacheDir()`, not `NotePadProviderTest.getContext().getCacheDir()`.
- Extends `ProviderTestCase2<NotePadProvider>`.
- Provider tests run in a mock-isolated environment using `MockContentResolver` and an isolated SQLite database that is created and destroyed per test.
- Every CRUD route, URI matching behavior, projection map check, default values assignment, and asset streaming (`openPipeHelper`) must have a corresponding test method.

### 3.2 Activity Launch Testing (`NotePadActivityTest.java`)
- Extends `ActivityInstrumentationTestCase2<NotesList>`.
- Verifies successful activity startup and non-null activity instance on launch.

---

## 4. Code Review Checklist

Before approving or merging changes, verify each item:

- [ ] **Zero External Dependencies**: `app/build.gradle` has not added any external dependencies.
- [ ] **Contract Compliance**: All database operations use `NotePad.java` constants.
- [ ] **Projection Map Synchronization**: Any new column in `notes` is registered in `sNotesProjectionMap`.
- [ ] **Change Notifications**: All provider mutations trigger `notifyChange(uri, null)`.
- [ ] **String Externalization**: All new strings exist in `res/values/strings.xml`.
- [ ] **No Hardcoded Column Indexes**: Projection columns and index constants remain aligned.
- [ ] **Exception Handling & Logging**: Errors are logged with `TAG` and `Throwable` passed to `Log.e`.
- [ ] **Build & Test Verification**: Code passes `.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug` (and `.\gradlew.bat connectedDebugAndroidTest` when a device/AVD is online).

---

## 5. Verification Commands

Run the following Gradle commands to verify quality (all JUnit 3 tests reside in `app/src/androidTest/`):

```powershell
# Clean and run offline build, instrumentation test compile, and Lint gates
.\gradlew.bat clean assembleDebug compileDebugAndroidTestSources lintDebug

# Run JUnit 3 instrumentation tests (requires a connected device or AVD)
.\gradlew.bat connectedDebugAndroidTest
```
