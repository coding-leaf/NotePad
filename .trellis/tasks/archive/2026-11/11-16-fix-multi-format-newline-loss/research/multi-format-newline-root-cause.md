# Root-Cause Analysis: Multi-Format Loss on Newline + Auto-Capitalization

## 1. Executive Summary

Investigation of `NoteEditor.java`, `RichTextSpanHelper.java`, `TodoHelper.java`, and `app/src/main/res/layout/note_editor.xml` reveals **no type-confusion bug** between `RichBoldSpan` and `RichItalicSpan` in `RichTextSpanHelper` (all 5 `Rich*Span` subclasses are distinct classes and `getSpanClassForType()` queries the exact subclass, not `StyleSpan.class`).

Instead, the failure where newly selected formats vanish after pressing Enter (`\n`) and typing on a new line—leaving only an auto-capitalized first letter followed by plain text (`"大写首字母 + 普通字母"`)—is caused by **three interacting lifecycle bugs** in `NoteEditor.java` + `note_editor.xml`:

1. **Primary Root Cause — Deferred `onSelectionChanged` in IME `endBatchEdit()` wipes `mPendingTypingStyles` (`NoteEditor.java:384-389`, `419-441`)**:
   - `NoteEditor` gates `mPendingTypingStyles.clear()` on `if (!mIsTextChanging && !mIsHandlingTodoTextChange)`.
   - `editorWatcher.afterTextChanged()` resets `mIsTextChanging = false` at `NoteEditor.java:438`.
   - On real Android soft keyboards (IMEs), `commitText("\n", 1)` / `setComposingText(...)` runs inside `InputConnection.beginBatchEdit()` ... `endBatchEdit()`. `TextView.finishBatchEdit()` fires `onSelectionChanged(selStart, selEnd)` **after** `afterTextChanged()` has already reset `mIsTextChanging = false`.
   - Furthermore, when `isNewline == true`, `afterTextChanged()` (`NoteEditor.java:426-434`) skips `applyPendingTypingStyles()`. Thus `mPendingTypingStyles` is never materialized into spans on `\n` and is immediately cleared by the deferred `onSelectionChanged()` callback.
2. **Secondary Root Cause — Auto-capitalization `Editable.replace(pos, pos+1, "A")` collapses `SPAN_EXCLUSIVE_INCLUSIVE` spans (`note_editor.xml:312`, `RichTextSpanHelper.java:280`, `532-533`)**:
   - `note_editor.xml:312` sets `android:capitalize="sentences"` on `@+id/note` (`LinedEditText`), enabling `TYPE_TEXT_FLAG_CAP_SENTENCES` / `TextKeyListener` sentence-start auto-capitalization after `\n`.
   - When an IME or `TextKeyListener` inserts `'a'` at `pos` and then replaces `[pos, pos+1)` with `'A'` via `Editable.replace(pos, pos+1, "A")`, `SpannableStringBuilder` collapses any `SPAN_EXCLUSIVE_INCLUSIVE` (`SPAN_POINT_POINT`) span spanning `[pos, pos+1)` down to zero-length `[pos+1, pos+1)`.
   - Because `mPendingTypingStyles` was already cleared by `endBatchEdit()` -> `onSelectionChanged()`, `afterTextChanged()` cannot re-apply the styles to `'A'`, and `RichTextSpanHelper.isStyleActive()` (`RichTextSpanHelper.java:280`) returns `false` for zero-length `[pos+1, pos+1)` (`s < start` is false). All subsequent letters are therefore plain text.
3. **Block-Format Interaction — `RichHeadingSpan` (`H1`) uses `SPAN_EXCLUSIVE_EXCLUSIVE` (`RichTextSpanHelper.java:443-444`, `501-503`)**:
   - When `H1` is combined with any inline format (`B`, `I`, `U`, `HL`), `H1` never crosses `\n` because `RichHeadingSpan` is `SPAN_EXCLUSIVE_EXCLUSIVE` and `applyPendingTypingStyles` explicitly skips `TYPE_HEADING`.

---

## 2. Detailed Line-by-Line Trace

### 2.1 `note_editor.xml` Input Configuration & Auto-Capitalization

- `app/src/main/res/layout/note_editor.xml:305-319`:
  - `@+id/note` is `com.example.android.notepad.NoteEditor$LinedEditText`.
  - Line 312: `android:capitalize="sentences"` sets `InputType.TYPE_TEXT_FLAG_CAP_SENTENCES` and configures `TextKeyListener` with `Capitalize.SENTENCES`.
- Because `\n` is a sentence boundary in Android's `TextUtils.getCapsMode()`, `InputConnection.getCursorCapsMode()` returns `CAP_MODE_SENTENCES` immediately after `\n`.
- Depending on the keyboard/IME, auto-capitalization executes either:
  - **Sequence A (Direct uppercase commit)**: `beginBatchEdit()` -> `commitText("A", 1)` (`beforeTextChanged` -> `onTextChanged` -> `afterTextChanged`) -> `endBatchEdit()` -> `onSelectionChanged(pos+1, pos+1)`.
  - **Sequence B (Insert lowercase then replace)**: `beginBatchEdit()` -> `commitText("a", 1)` -> `endBatchEdit()` (`onSelectionChanged`) -> `Editable.replace(pos, pos+1, "A")` (`beforeTextChanged` -> `onTextChanged` -> `afterTextChanged`) -> `endBatchEdit()` (`onSelectionChanged`).

### 2.2 Format Button Toggling & `RichTextSpanHelper` Span Classes

- `NoteEditor.java:172`: `mPendingTypingStyles` is a `LinkedHashSet<String>`.
- `NoteEditor.java:528-553` (`toggleRichStyle`):
  - For `TYPE_HEADING` (`"H1"`): calls `RichTextSpanHelper.toggleHeadingOnLines(editable, start, end)` (`RichTextSpanHelper.java:384-447`), which attaches `RichHeadingSpan` with `Spanned.SPAN_EXCLUSIVE_EXCLUSIVE` (`RichTextSpanHelper.java:443-444`).
  - For inline styles (`"B"`, `"I"`, `"U"`, `"HL"`) at collapsed cursor (`start == end`):
    - If already in `mPendingTypingStyles`: removes it and calls `stopContinuingSpanAtCursor` (`NoteEditor.java:541-543`).
    - Else if `isStyleActive(editable, start, start, type)` is true: calls `stopContinuingSpanAtCursor` (`NoteEditor.java:544-545`), converting `SPAN_EXCLUSIVE_INCLUSIVE` at `[s, e)` (`pos == e`) to `SPAN_EXCLUSIVE_EXCLUSIVE` (`RichTextSpanHelper.java:475-477`).
    - Else: `mPendingTypingStyles.add(type)` (`NoteEditor.java:547`).
- `RichTextSpanHelper.java:65-109` & `538-551`:
  - `RichBoldSpan extends StyleSpan` (`Typeface.BOLD`), `RichItalicSpan extends StyleSpan` (`Typeface.ITALIC`), `RichUnderlineSpan extends UnderlineSpan`, `RichHighlightSpan extends BackgroundColorSpan`, `RichHeadingSpan extends RelativeSizeSpan`.
  - `getSpanClassForType()` returns the exact `Rich*.class` (never `StyleSpan.class`), so `B` + `I` (or any inline pair) do **not** collide or overwrite each other in `getSpans()`, `isStyleActive()`, `toggleInlineStyle()`, or `applyPendingTypingStyles()`.

### 2.3 State Evolution: Why Pending Styles Fail on Newline + Auto-Capitalization

| Step | Action | `mPendingTypingStyles` | `mIsTextChanging` | `Editable` Spans | Result / Bug |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | Cursor at `"hello\|"` (index 5) | `{}` | `false` | none | Plain text |
| 2 | Tap Bold (`B`), then Italic (`I`) | `{"B", "I"}` | `false` | none | Both buttons selected (`NoteEditor.java:581-583`) |
| 3 | Press Enter (`\n` at 5) inside IME `beginBatchEdit()` | `{"B", "I"}` | `true` -> `false` | none | `afterTextChanged` (`NoteEditor.java:426-434`) sees `isNewline == true`, skips `applyPendingTypingStyles()`, sets `mIsTextChanging = false` (`NoteEditor.java:438`) |
| 4 | IME `endBatchEdit()` -> `TextView.finishBatchEdit()` -> `onSelectionChanged(6, 6)` | **`{}` (CLEARED!)** | `false` | none | `NoteEditor.java:385-386` sees `!mIsTextChanging && !mIsHandlingTodoTextChange`, clears `mPendingTypingStyles`, unselects `B` and `I` |
| 5 | Type `'a'` on new line (auto-capped to `'A'`) | `{}` | `true` -> `false` | none | `android:capitalize="sentences"` produces `'A'`; `mPendingTypingStyles` is empty -> `"Abc"` is plain text |

**Why single-format appears to work when typed before Enter, whereas switching 2 formats + Enter fails:**
- If a user selects 1 format, **types at least one character on the same line**, and *then* presses Enter, that character already materialized a `SPAN_EXCLUSIVE_INCLUSIVE` span `[5, 6)` in `Editable`. Even though `onSelectionChanged` clears `mPendingTypingStyles`, the existing `SPAN_EXCLUSIVE_INCLUSIVE` span expands across `\n` onto the new line.
- When the user selects/switches 2 formats at the end of existing text and presses Enter (or triggers an IME `replace(pos, pos+1, "A")` auto-cap/composing edit on the new line after `mPendingTypingStyles` was cleared in step 4), `mPendingTypingStyles` is empty and any `[pos, pos+1)` `SPAN_EXCLUSIVE_INCLUSIVE` span collapses to `[pos+1, pos+1)` on `replace(pos, pos+1, "A")`.
- For **Todo / Bullet / Numbered + Inline** (`TodoHelper.java:272-337`): `handleTodoAutoContinuationOnNewline()` runs inside `mIsHandlingTodoTextChange = true` (`NoteEditor.java:424`), so its internal `editText.setSelection(...)` does not clear `mPendingTypingStyles`; however, `TextView.finishBatchEdit()` still fires `onSelectionChanged()` after `afterTextChanged()` resets both flags (`NoteEditor.java:437-438`), clearing `mPendingTypingStyles` in the exact same way.

---

## 3. Concrete Fix Design

1. **Preserve `mPendingTypingStyles` across IME batch-edit `onSelectionChanged` callbacks (`NoteEditor.java`)**:
   - Track the expected post-edit collapsed cursor position (e.g., `mExpectedCursorAfterEdit = -1`) set at the end of `afterTextChanged()` when selection is collapsed (`selStart == selEnd`).
   - In `onSelectionChanged(int selStart, int selEnd)` (`NoteEditor.java:384-389`), if `selStart == selEnd && selStart == mExpectedCursorAfterEdit`, consume/reset `mExpectedCursorAfterEdit = -1` and **do not** clear `mPendingTypingStyles` (only call `syncFormatButtonStates()`). Clear `mPendingTypingStyles` only when the user/code genuinely moves the cursor to a different position or creates a non-collapsed selection.
2. **Preserve `SPAN_EXCLUSIVE_INCLUSIVE` inline spans across single-char/composing `Editable.replace()` (`NoteEditor.java` + `RichTextSpanHelper.java`)**:
   - In `editorWatcher.beforeTextChanged(CharSequence s, int start, int count, int after)`, when `count > 0 && after > 0` (e.g., auto-capitalization `'a'` -> `'A'` or IME composing replacement), snapshot any active inline `Rich*Span` types (`B`, `I`, `U`, `HL`) covering `[start, start + count)` (or ending inclusively at `start + count`) into a temporary set `mPreservedReplaceStyles`.
   - In `afterTextChanged(Editable s)`, after `applyPendingTypingStyles`, if `!mPreservedReplaceStyles.isEmpty() && mInsertedCount > 0`, call `RichTextSpanHelper.applyPendingTypingStyles(s, mInsertedStart, mInsertedCount, mPreservedReplaceStyles)` and clear `mPreservedReplaceStyles`.
   - This ensures that even if `SpannableStringBuilder.replace(pos, pos+1, "A")` collapses a `SPAN_EXCLUSIVE_INCLUSIVE` span to zero-length `[pos+1, pos+1)`, all active inline styles are immediately restored onto `'A'` with `SPAN_EXCLUSIVE_INCLUSIVE`.

---

## 4. Discovered `.trellis/spec/` Paths

- `D:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/guides/index.md`
- `D:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/guides/code-reuse-thinking-guide.md`
- `D:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/guides/cross-layer-thinking-guide.md`
- `D:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/spec/backend/index.md`
