# Technical Design: Structured Multi-Tags, WYSIWYG Rich Text & Quick-Bar Refinement

## 1. Architecture & Layer Boundaries

All changes strictly adhere to the Pure Android Platform SDK baseline (`minSdkVersion 11`, `targetSdkVersion 23`, `compileSdkVersion 23`, zero external dependencies in `app/build.gradle`):

```mermaid
flowchart TD
    UI_List["NotesList (Tag Badges + Tag Filter + Clean Preview)"]
    UI_Editor["NoteEditor (Header Tag Chips + WYSIWYG Format Bar + LinedEditText)"]
    UI_Share["NoteCardRenderer & RandomWalkDialog"]
    Helper_Tag["TagHelper (Normalize, Serialize, Distinct Tags, SQL Filter Clause)"]
    Helper_Span["RichTextSpanHelper (Custom Spans, Toggle/Split, JSON Serialize/Apply)"]
    Helper_Todo["TodoHelper + BlockListHelper (Prefix Toggle & Newline Auto-Continue)"]
    Backup["BackupRestoreHelper (JSON Export/Import v6 Compatible)"]
    Provider["NotePadProvider (Schema v6: tags + style_spans)"]
    Contract["NotePad.Notes Contract Constants"]

    UI_List --> Helper_Tag
    UI_List --> Provider
    UI_Editor --> Helper_Tag
    UI_Editor --> Helper_Span
    UI_Editor --> Helper_Todo
    UI_Editor --> Provider
    UI_Share --> Helper_Tag
    UI_Share --> Helper_Span
    Backup --> Provider
    Provider --> Contract
```

---

## 2. Data Model & Schema v6 Migration

### 2.1 Contract Additions (`NotePad.java`)
Add two `TEXT` column constants to `NotePad.Notes`:
- `public static final String COLUMN_NAME_TAGS = "tags";`
- `public static final String COLUMN_NAME_STYLE_SPANS = "style_spans";`

### 2.2 SQLite Schema & Provider (`NotePadProvider.java`)
- Bump `DATABASE_VERSION` from `5` to `6`.
- **`DatabaseHelper.onCreate(SQLiteDatabase db)`**: append:
  ```sql
  tags TEXT DEFAULT '',
  style_spans TEXT DEFAULT ''
  ```
- **`DatabaseHelper.onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion)`**: append additive migration after `if (oldVersion < 5)`:
  ```java
  if (oldVersion < 6) {
      db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
              + NotePad.Notes.COLUMN_NAME_TAGS + " TEXT DEFAULT '';");
      db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
              + NotePad.Notes.COLUMN_NAME_STYLE_SPANS + " TEXT DEFAULT '';");
  }
  ```
- **`sNotesProjectionMap`**: register both `COLUMN_NAME_TAGS` and `COLUMN_NAME_STYLE_SPANS`.
- **`insert()`**: default `COLUMN_NAME_TAGS` to `""` and `COLUMN_NAME_STYLE_SPANS` to `""` when omitted from `initialValues`.

---

## 3. Structured Multi-Tag Contract (`TagHelper.java`)

### 3.1 Storage & Normalization Rules
- `COLUMN_NAME_TAGS` stores comma-delimited normalized tag names without leading/trailing commas, e.g., `"工作,灵感,读书"` (or `""` when empty).
- `TagHelper.normalizeTags(Collection<String> raw)` / `TagHelper.parseTags(String rawCsv)`:
  1. Split input by ASCII comma `,` or full-width comma `，`.
  2. Trim whitespace and strip any leading `#` characters (`"#工作"` -> `"工作"`).
  3. Collapse internal newlines/tabs to spaces; discard empty tokens; cap single tag length (e.g., 20 chars) if needed.
  4. Deduplicate case-sensitively while preserving insertion order (`LinkedHashSet<String>`).
- `TagHelper.serializeTags(List<String> tags)`: joins normalized tags with `","`.

### 3.2 Exact Boundary SQL Filtering
- To filter notes containing exact tag `T` without matching `T2`:
  - SQL clause: `"((',' || " + NotePad.Notes.COLUMN_NAME_TAGS + " || ',') LIKE ? ESCAPE '\\')"`
  - Selection arg: `"%," + escapeLike(T) + ",%"` (escaping `\`, `%`, `_`).
- Keyword search in `NotesList`: expand search clause from `(title LIKE ? OR note LIKE ?)` to `(title LIKE ? OR note LIKE ? OR tags LIKE ?)`.
- `TagHelper.queryDistinctTags(ContentResolver resolver)`: queries active notes' `COLUMN_NAME_TAGS`, splits and deduplicates into sorted/frequency-ordered list for quick selection in `NoteEditor` and `NotesList`.

### 3.3 UI Integration
- **`NoteEditor` Header (`note_editor.xml` + `NoteEditor.java`)**:
  - Place a compact horizontal tag row (`HorizontalScrollView` wrapping `@+id/editor_tag_bar` `LinearLayout`) right below/alongside the metadata & category header row.
  - Render each active tag in `mCurrentTags` as a removable pill (`#标签 ×`), followed by `@+id/btn_add_tag` (`+ 标签`).
  - Clicking `+ 标签` opens a dialog featuring:
    1. An `EditText` supporting one or multiple comma-separated new tags;
    2. Multi-checkable existing tags from `TagHelper.queryDistinctTags()` for one-tap toggling.
  - Persist `TagHelper.serializeTags(mCurrentTags)` in `updateNote()` (`ContentValues.put(COLUMN_NAME_TAGS, ...)`). Also treat non-empty `mCurrentTags` as valid content in `onPause()` empty-note check (or save when title/note/tags has content).
- **`NotesList` Display & Filter (`noteslist_item.xml` + `NotesList.java`)**:
  - Add `COLUMN_NAME_TAGS` to `NotesList.PROJECTION` with static index constant.
  - Add `@+id/text_tags_badge` in `noteslist_item.xml` metadata row: formats up to 2 tags as `#标签1  #标签2` (plus ` +N` when >2 tags), `GONE` when empty. Ensure any clickable child inside `noteslist_item.xml` calls `setFocusable(false); setFocusableInTouchMode(false);`.
  - Integrate tag filtering into `NotesList` filter bar / hub dialog (`mSelectedTag` state saved in `onSaveInstanceState`, clearable from filter banner/chips).

---

## 4. Symbol-Free WYSIWYG Rich Text & List Formatting (`RichTextSpanHelper.java`)

### 4.1 Custom Span Marker Types & JSON Serialization Schema
To distinguish user rich-text spans from Android IME composition spans (`UnderlineSpan` during拼音输入!) and `TodoHelper` spans (`StrikethroughSpan` / `ForegroundColorSpan`), define dedicated marker subclasses in `RichTextSpanHelper`:
- `RichBoldSpan extends StyleSpan` (`Typeface.BOLD`, code `"B"`)
- `RichItalicSpan extends StyleSpan` (`Typeface.ITALIC`, code `"I"`)
- `RichUnderlineSpan extends UnderlineSpan` (code `"U"` — **critical**: prevents serializing temporary Android IME composing `UnderlineSpan`!)
- `RichHighlightSpan extends BackgroundColorSpan` (`0x66FFE58F`, code `"HL"`)
- `RichHeadingSpan extends RelativeSizeSpan` (`1.28f`, overriding `updateDrawState`/`updateMeasureState` to also set `tp.setFakeBoldText(true)`, code `"H1"`)

**JSON Format (`org.json.JSONArray`)**:
```json
[{"s":0,"e":6,"t":"H1"},{"s":10,"e":14,"t":"B"},{"s":12,"e":18,"t":"HL"}]
```
- Adjacent or overlapping identical-type spans are merged/normalized on `serializeSpans(Spanned)` so the JSON stays minimal and deterministic.
- Zero-length (`s >= e`) spans are omitted on serialize.
- `applySpans(Spannable, String json)`:
  - Clears existing `RichTextSpanHelper` marker spans first.
  - If `json == null || json.isEmpty()`, returns immediately.
  - Clamps `start = Math.max(0, Math.min(s, len))` and `end = Math.max(0, Math.min(e, len))`; skips if `start >= end` or unknown `"t"`. Catches `JSONException` with `Log.w(TAG, ...)` without crashing.

### 4.2 Fixing `TodoHelper` Span Collision (`TodoHelper.java`)
- Replace raw `new StrikethroughSpan()` and `new ForegroundColorSpan(0xFF94A3B8)` inside `TodoHelper.applyTodoCompletedSpans()` with package-private subclasses `TodoStrikethroughSpan` and `TodoForegroundColorSpan`.
- When refreshing todo spans, `editable.getSpans(0, editable.length(), TodoStrikethroughSpan.class)` only removes `Todo*Span` instances, leaving `RichTextSpanHelper` spans untouched.

### 4.3 Selection Toggle, Span Splitting & Collapsed-Cursor Typing Mode
- **When `selStart < selEnd` (range selected)**:
  - Check if the entire `[selStart, selEnd]` range is already covered by target span type `T`.
  - If NOT fully covered: merge any overlapping/adjacent spans of type `T` into `[minStart, maxEnd]` with `Spanned.SPAN_EXCLUSIVE_INCLUSIVE`.
  - If ALREADY fully covered (user wants to un-toggle `B`/`I`/`U`/`HL` on the sub-selection): remove overlapping span `[origStart, origEnd]`, and re-attach left remainder `[origStart, selStart]` (if `origStart < selStart`) and right remainder `[selEnd, origEnd]` (if `selEnd < origEnd`).
- **When `selStart == selEnd` (collapsed cursor)**:
  - For inline styles (`B`, `I`, `U`, `HL`): toggle active typing flag + adjust existing touching `SPAN_EXCLUSIVE_INCLUSIVE` span end flag (`SPAN_EXCLUSIVE_EXCLUSIVE` to stop growing, or start a new span on next inserted character in `TextWatcher.onTextChanged`).
  - Update quick-bar button active visual indicator (`setSelected(true/false)` or highlighted chip background) whenever selection moves or style toggles.
- **Heading (`H1`)**:
  - Operates on whole line(s) intersecting `[selStart, selEnd]`: finds line start/end (`\n` boundaries) and toggles `RichHeadingSpan` across the line.
  - On Enter at the end of a Heading line, the new line defaults back to normal body text (`SPAN_EXCLUSIVE_EXCLUSIVE` on heading line end) just like standard rich-text editors.

### 4.4 Block Lists (`• ` Bullet & `1. ` Numbered List)
- Extend `TodoHelper` (or companion methods in `TodoHelper` / `RichTextSpanHelper`):
  - **Prefix mutual exclusion**: A line can have at most one block prefix among `"☐ "`, `"☑ "`, `"• "`, or `"^\d+\. "`. Toggling Bullet on `"☐ Buy milk"` cleanly replaces `"☐ "` with `"• "` -> `"• Buy milk"`; toggling Bullet again on `"• Buy milk"` strips `"• "` -> `"Buy milk"`.
  - **Auto-continuation on `\n`**:
    - Previous line `"• item"` -> inserts `"• "` on the new line.
    - Previous line `"• "` (empty bullet) -> removes `"• "` and the extra newline to exit bullet list cleanly.
    - Previous line `"3. item"` -> inserts `"4. "` on the new line.
    - Previous line `"3. "` (empty numbered item) -> removes `"3. "` and exits numbered list cleanly.

### 4.5 Editor Quick Bar Layout (`note_editor.xml`)
Inside `editor_quick_bar` (`HorizontalScrollView`), remove `btn_quick_tag` and `btn_quick_time`, and arrange clear, compact controls:
1. `btn_format_heading` (`H 标题`)
2. `btn_format_bold` (`B 加粗`)
3. `btn_format_italic` (`I 斜体`)
4. `btn_format_underline` (`U 下划线`)
5. `btn_format_highlight` (`高亮`)
6. `btn_format_bullet` (`• 列表`)
7. `btn_format_number` (`1. 编号`)
8. `btn_todo_toggle` (`☐ 待办`)
9. `btn_quick_divider` (`── 分割线`)
10. `btn_quick_image` (`🖼 长图`)

### 4.6 Downstream Consumers (`NoteCardRenderer`, `RandomWalkDialog`, `BackupRestoreHelper`)
- `NoteCardRenderer.renderNoteCard(...)`: add overload accepting `tagsCsv` and `styleSpansJson` (keeping backward-compatible overload delegating with `""`, `""` if called by existing tests). Apply `RichTextSpanHelper.applySpans()` + `TodoHelper` spans on the `SpannableStringBuilder` before `StaticLayout` drawing, and draw tag pills in header/metadata area.
- `RandomWalkDialog`: include `COLUMN_NAME_TAGS` and `COLUMN_NAME_STYLE_SPANS` in projection; apply `RichTextSpanHelper.applySpans()` to body `TextView` and render `#tags`.

---

## 5. Compatibility, Migration & Rollback Considerations

- **Forward/Backward Compatibility**: Existing notes in DB v5 upgrade seamlessly with `tags = ''` and `style_spans = ''`. External `ContentProvider` callers querying `NotePad.Notes.CONTENT_URI` without specifying new columns continue working identically; `COLUMN_NAME_NOTE` remains plain UTF-8 text.
- **Change Tracking in `NoteEditor`**: `NoteEditor` compares original vs current state on `onPause()` / revert (`menu_revert`). Track `mOriginalTags` and `mOriginalStyleSpans` alongside `mOriginalContent` in `onSaveInstanceState()` so style-only or tag-only edits also persist properly and `revertNote()` restores original tags and spans!
- **Rollback**: Git revert of commit; for local dev devices if downgrading APK from DB v6 to v5, `adb uninstall com.example.android.notepad` resets isolated app DB.
