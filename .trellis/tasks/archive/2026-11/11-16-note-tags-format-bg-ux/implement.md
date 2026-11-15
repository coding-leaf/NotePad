# Implementation Plan (`implement.md`)

## 1. Ordered Implementation Checklist

### Step 1: Data Contract, Schema v6 & Core Helpers (Foundation Layer)
- [ ] **`NotePad.java`**: Add `COLUMN_NAME_TAGS = "tags"` and `COLUMN_NAME_STYLE_SPANS = "style_spans"` to `NotePad.Notes`.
- [ ] **`NotePadProvider.java`**:
  - Bump `DATABASE_VERSION` from `5` to `6`.
  - Add `tags TEXT DEFAULT ''` and `style_spans TEXT DEFAULT ''` to `DatabaseHelper.onCreate()`.
  - Add `if (oldVersion < 6)` additive `ALTER TABLE` statements in `DatabaseHelper.onUpgrade()`.
  - Register both columns in `sNotesProjectionMap` and provide `""` defaults in `insert()`.
- [ ] **`TagHelper.java` (new package-level helper)**:
  - Implement `parseTags(String)`, `normalizeTags(Collection<String>)`, `serializeTags(Collection<String>)`, `buildExactTagFilterSelection()`, `buildExactTagFilterArg(String)`, and `queryDistinctTags(ContentResolver)`.
- [ ] **`RichTextSpanHelper.java` (new package-level helper)**:
  - Implement custom marker spans (`RichBoldSpan` — avoiding `UnderlineSpan` collision with Android IME composing spans, `RichItalicSpan`, `RichUnderlineSpan`, `RichHighlightSpan`, `RichHeadingSpan`).
  - Implement `serializeSpans(Spanned)` -> JSON string and `applySpans(Spannable, String)` with safe bounds clamping and `JSONException` fallback.
  - Implement range toggle/split (`toggleInlineStyle`, `toggleHeadingOnLines`) and typing-continuation helpers.
- [ ] **`TodoHelper.java`**:
  - Introduce `TodoStrikethroughSpan` and `TodoForegroundColorSpan` subclasses so `applyTodoCompletedSpans()` never wipes `RichTextSpanHelper` spans.
  - Add bullet (`• `) and numbered (`1. `) line toggle + newline auto-continuation/auto-increment/empty-exit with clean mutual exclusion against `☐ `/`☑ `.
- [ ] **`BackupRestoreHelper.java`**:
  - Read & write `tags` and `style_spans` in JSON export/import (`optString(..., "")` on import).
- [ ] **`NoteCardRenderer.java`**:
  - Add overload supporting `tags` and `styleSpansJson`; render tag chips and apply `RichTextSpanHelper.applySpans()` in `formatBodySpannable()`, keeping existing method signature as backward-compatible delegate.

### Step 2: Editor Header Multi-Tags, WYSIWYG Format Bar & Time-Tag Removal (`NoteEditor`)
- [ ] **`res/values/strings.xml` & `res/drawable/*.xml`**:
  - Externalize all new strings (add tag button/dialog labels, format button labels/accessibility descriptions, tag filter labels). Remove unused `quick_insert_time` / `quick_insert_tag` strings only after verifying zero remaining references.
  - Add active/inactive selector background drawable for format toggle buttons and removable tag chips.
- [ ] **`res/layout/note_editor.xml`**:
  - Add horizontal multi-tag bar (`@+id/editor_tag_bar` + `@+id/btn_add_tag`) in the editor metadata/header section.
  - Update `editor_quick_bar`: remove `btn_quick_tag` and `btn_quick_time`; add `btn_format_heading`, `btn_format_bold`, `btn_format_italic`, `btn_format_underline`, `btn_format_highlight`, `btn_format_bullet`, `btn_format_number` alongside `btn_todo_toggle`, `btn_quick_divider`, `btn_quick_image`.
- [ ] **`NoteEditor.java`**:
  - Add `COLUMN_NAME_TAGS` and `COLUMN_NAME_STYLE_SPANS` to `PROJECTION`.
  - Load and restore `mCurrentTags`, `mOriginalTags`, `mOriginalStyleSpans` in `onResume()` and `onSaveInstanceState()`, applying `RichTextSpanHelper.applySpans()` after `setTextKeepState()` and before `TodoHelper.applyTodoCompletedSpans()`.
  - Wire multi-tag add/pick/remove dialog and header chip rendering.
  - Wire WYSIWYG inline/heading toggles, collapsed-cursor typing style state, selection-change button state sync, and bullet/numbered list toggles + Enter auto-continuation.
  - Persist `COLUMN_NAME_TAGS` and `COLUMN_NAME_STYLE_SPANS` in `updateNote()`; restore them in `revertNote()`; pass them to `NoteCardRenderer` in `shareNoteAsImage()`.
  - Remove `insertTagAtCursor()` and `insertTimeAtCursor()`.

### Step 3: NotesList Tag Badges, Tag Filtering & RandomWalk Integration
- [ ] **`res/layout/noteslist_item.xml`**:
  - Add `@+id/text_tags_badge` in card footer/badge row; preserve `ListView` item clickability (`focusable="false"`).
- [ ] **`NotesList.java`**:
  - Add `COLUMN_NAME_TAGS` to `PROJECTION` and static index constants.
  - Bind formatted `#tag` summary in `bindView()`.
  - Add tag filtering support (`mSelectedTag`, exact boundary SQL filter via `TagHelper`, filter chip/hub UI, `onSaveInstanceState` persistence) and include `COLUMN_NAME_TAGS LIKE ?` in search filter.
- [ ] **`RandomWalkDialog.java`**:
  - Include `COLUMN_NAME_TAGS` and `COLUMN_NAME_STYLE_SPANS` in query projection; display note tags and apply `RichTextSpanHelper.applySpans()` + `TodoHelper.applyTodoCompletedSpans()` to the body text view.

### Step 4: Instrumentation Tests & Quality Gates (`app/src/androidTest/`)
- [ ] **`NotePadProviderTest.java`**:
  - Test Schema v5 -> v6 non-destructive `onUpgrade` migration (`tags` & `style_spans` default `""`), projection map, insert defaults, and update round-trip.
  - Test `TagHelper` normalization/deduplication/SQL exact boundary match and `RichTextSpanHelper` JSON round-trip, span splitting, IME `UnderlineSpan` exclusion, and out-of-bounds clamping.
  - Test `TodoHelper` bullet/numbered list toggle, Enter auto-increment/exit, and non-interference between `TodoStrikethroughSpan` and `RichTextSpanHelper` spans.
  - Test `BackupRestoreHelper` v6 JSON round-trip (`tags` + `style_spans`) and legacy v5 JSON import compatibility.
- [ ] **`NoteEditorTest.java`**:
  - Update `testEditorQuickInsertBar()` (assert `btn_quick_time` and `btn_quick_tag` are absent; verify new format buttons, WYSIWYG span persistence to `COLUMN_NAME_STYLE_SPANS` while `COLUMN_NAME_NOTE` stays clean plain text, bullet/numbered list toggling, and header tag persistence).

---

## 2. Risky Files & Cross-Layer Watchpoints

1. **`NoteEditor.java` (`onPause` / `updateNote` / `revertNote`)**:
   - Watchpoint: Style-only edits (e.g., bolding existing text without changing characters) or tag-only edits must still update the database row on `onPause()`, and `revertNote()` must restore `mOriginalTags` and `mOriginalStyleSpans`.
2. **Android IME Composition Spans vs User Underline**:
   - Watchpoint: Chinese/English soft keyboards attach raw `android.text.style.UnderlineSpan` with `Spanned.SPAN_COMPOSING` while typing. `RichTextSpanHelper` MUST only serialize its own `RichUnderlineSpan` (and also ignore any span with `(flags & Spanned.SPAN_COMPOSING) != 0`).
3. **`TodoHelper.applyTodoCompletedSpans()`**:
   - Watchpoint: Must NEVER call `getSpans(..., StrikethroughSpan.class)` or `ForegroundColorSpan.class` broadly; only remove `TodoStrikethroughSpan.class` and `TodoForegroundColorSpan.class`.
4. **`ListView` Item Focusability (`NotesList.java` / `noteslist_item.xml`)**:
   - Watchpoint: Any interactive child view inside `noteslist_item.xml` must call `setFocusable(false)` and `setFocusableInTouchMode(false)` so `onListItemClick()` continues working on all Android runtimes.

---

## 3. Validation Commands

```powershell
# Mandatory offline compile, test compile, and Android Lint check
.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug

# Check connected emulator/device and run full JUnit 3 instrumentation test suite if online
adb devices
.\gradlew.bat connectedDebugAndroidTest
```
