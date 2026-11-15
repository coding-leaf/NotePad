/*
 * Copyright (C) 2008 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.example.android.notepad;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.test.ActivityInstrumentationTestCase2;
import android.text.Editable;
import android.text.InputType;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;

import com.example.android.notepad.util.RichTextSpanHelper;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Verifies NoteEditor lifecycle and organizer workflow behavior:
 * title + body co-editing, per-note color persistence, todo checklist toggle & strikethrough,
 * pin toggling, and empty note discard.
 */
public class NoteEditorTest extends ActivityInstrumentationTestCase2<NoteEditor> {

    public NoteEditorTest() {
        super(NoteEditor.class);
    }

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        getInstrumentation().getTargetContext().getContentResolver().delete(
                NotePad.Notes.CONTENT_URI, null, null
        );
    }

    private MenuItem createMenuItemWithId(final int itemId) {
        return (MenuItem) Proxy.newProxyInstance(
                MenuItem.class.getClassLoader(),
                new Class<?>[]{MenuItem.class},
                new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        if ("getItemId".equals(method.getName())) {
                            return itemId;
                        }
                        return null;
                    }
                }
        );
    }

    /**
     * Verifies that pressing back/finish on an empty note deletes it from provider.
     */
    public void testEmptyNoteDiscardOnFinish() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final ContentResolver resolver = activity.getContentResolver();

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.finish();
                getInstrumentation().callActivityOnPause(activity);
            }
        });
        getInstrumentation().waitForIdleSync();

        Cursor cursor = resolver.query(NotePad.Notes.CONTENT_URI, null, null, null, null);
        assertNotNull(cursor);
        try {
            assertEquals("Empty note should be deleted on discard", 0, cursor.getCount());
        } finally {
            cursor.close();
        }
    }

    /**
     * Verifies that saving an empty note explicitly retains the note with default title.
     */
    public void testEmptyNoteExplicitSaveKeepsUntitled() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final ContentResolver resolver = activity.getContentResolver();

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_save));
                getInstrumentation().callActivityOnPause(activity);
            }
        });
        getInstrumentation().waitForIdleSync();

        Cursor cursor = resolver.query(NotePad.Notes.CONTENT_URI, null, null, null, null);
        assertNotNull(cursor);
        try {
            assertEquals("Empty note should be retained when explicitly saved", 1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            String title = cursor.getString(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE));
            assertNotNull(title);
            assertFalse(title.isEmpty());
        } finally {
            cursor.close();
        }
    }

    /**
     * Verifies that inline title and note body are saved together on pause.
     */
    public void testInlineTitleAndBodyCoEditing() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText titleEdit = (EditText) activity.findViewById(R.id.note_title);
        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final TextView metaText = (TextView) activity.findViewById(R.id.note_meta);
        assertNotNull(titleEdit);
        assertNotNull(bodyEdit);
        assertNotNull(metaText);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                titleEdit.setText("My Modern Title");
                bodyEdit.setText("My Modern Content Body");
            }
        });
        getInstrumentation().waitForIdleSync();

        assertTrue(metaText.getText().toString().contains("22"));

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                getInstrumentation().callActivityOnPause(activity);
            }
        });
        getInstrumentation().waitForIdleSync();

        ContentResolver resolver = activity.getContentResolver();
        Cursor cursor = resolver.query(NotePad.Notes.CONTENT_URI, null, null, null, null);
        assertNotNull(cursor);
        try {
            assertEquals(1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            String savedTitle = cursor.getString(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE));
            String savedNote = cursor.getString(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_NOTE));
            assertEquals("My Modern Title", savedTitle);
            assertEquals("My Modern Content Body", savedNote);
        } finally {
            cursor.close();
        }
    }

    /**
     * Verifies that paper background color switching is persisted both per-note in database
     * and in SharedPreferences.
     */
    public void testPerNotePaperColorAndPinPersistence() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.setText("Colored and Pinned Note");
                activity.setPaperColor(NoteEditor.COLOR_PAPER_PINK, true);
                activity.togglePinState();
                getInstrumentation().callActivityOnPause(activity);
            }
        });
        getInstrumentation().waitForIdleSync();

        SharedPreferences prefs = activity.getSharedPreferences(NoteEditor.PREFS_NAME, Context.MODE_PRIVATE);
        int savedColor = prefs.getInt(NoteEditor.PREF_KEY_BG_COLOR, 0);
        assertEquals(NoteEditor.COLOR_PAPER_PINK, savedColor);

        ContentResolver resolver = activity.getContentResolver();
        Cursor cursor = resolver.query(NotePad.Notes.CONTENT_URI, null, null, null, null);
        assertNotNull(cursor);
        try {
            assertEquals(1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals(NoteEditor.COLOR_PAPER_PINK,
                    cursor.getInt(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_COLOR)));
            assertEquals(1,
                    cursor.getInt(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_IS_PINNED)));
        } finally {
            cursor.close();
        }
    }

    /**
     * Verifies todo checklist insertion, state toggle (☐ <-> ☑), auto-continuation on Enter,
     * and strikethrough span rendering.
     */
    public void testTodoChecklistToggleAndAutoContinuation() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final TextView todoChip = (TextView) activity.findViewById(R.id.btn_todo_toggle);
        assertNotNull(bodyEdit);
        assertNotNull(todoChip);

        // 1. Type plain line and click "☑ 待办" -> prefixes line with "☐ "
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.setText("Read Chapter 3");
                bodyEdit.setSelection(bodyEdit.getText().length());
                activity.toggleCurrentLineTodo();
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals("\u2610 Read Chapter 3", bodyEdit.getText().toString());

        // 2. Toggle again -> switches to completed "☑ Read Chapter 3" with StrikethroughSpan
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.toggleCurrentLineTodo();
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals("\u2611 Read Chapter 3", bodyEdit.getText().toString());
        StrikethroughSpan[] strikes = bodyEdit.getText().getSpans(
                0, bodyEdit.getText().length(), StrikethroughSpan.class);
        assertTrue("Completed todo line must have StrikethroughSpan",
                strikes != null && strikes.length > 0);

        // 3. Simulate pressing Enter at the end of the todo line -> auto-inserts "☐ " on new line
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.getText().append("\n");
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals("\u2611 Read Chapter 3\n\u2610 ", bodyEdit.getText().toString());
    }

    /**
     * Verifies that reverting changes restores original title, body, category, and color.
     */
    public void testRevertTitleBodyAndColor() throws Throwable {
        ContentResolver resolver = getInstrumentation().getTargetContext().getContentResolver();
        android.content.ContentValues values = new android.content.ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_TITLE, "OriginalTitle");
        values.put(NotePad.Notes.COLUMN_NAME_NOTE, "OriginalBody");
        values.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_WARM_YELLOW);
        android.net.Uri noteUri = resolver.insert(NotePad.Notes.CONTENT_URI, values);
        assertNotNull(noteUri);

        Intent editIntent = new Intent(Intent.ACTION_EDIT, noteUri);
        setActivityIntent(editIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText titleEdit = (EditText) activity.findViewById(R.id.note_title);
        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        assertEquals("OriginalTitle", titleEdit.getText().toString());
        assertEquals("OriginalBody", bodyEdit.getText().toString());

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                titleEdit.setText("ChangedTitle");
                bodyEdit.setText("ChangedBody");
                activity.setPaperColor(NoteEditor.COLOR_PAPER_BLUE, true);
            }
        });
        getInstrumentation().waitForIdleSync();

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_revert));
            }
        });
        getInstrumentation().waitForIdleSync();

        Cursor cursor = resolver.query(noteUri, null, null, null, null);
        assertNotNull(cursor);
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals("OriginalTitle",
                    cursor.getString(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));
            assertEquals("OriginalBody",
                    cursor.getString(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_NOTE)));
            assertEquals(NotePad.Notes.COLOR_WARM_YELLOW,
                    cursor.getInt(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_COLOR)));
        } finally {
            cursor.close();
        }
    }

    /**
     * Verifies that category chip is present and home / up button saves non-empty note.
     */
    public void testCategoryChipPresenceAndHomeUpNavigation() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        TextView categoryChip = (TextView) activity.findViewById(R.id.btn_category_chip);
        assertNotNull("Category chip should exist in editor layout", categoryChip);
        assertEquals(activity.getString(R.string.category_add_chip), categoryChip.getText().toString());

        final EditText titleEdit = (EditText) activity.findViewById(R.id.note_title);
        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                titleEdit.setText("HomeUpNote");
                bodyEdit.setText("HomeUp body");
                activity.onOptionsItemSelected(createMenuItemWithId(android.R.id.home));
            }
        });
        getInstrumentation().waitForIdleSync();

        assertTrue("Activity should finish on home up", activity.isFinishing());

        ContentResolver resolver = activity.getContentResolver();
        Cursor cursor = resolver.query(NotePad.Notes.CONTENT_URI, null, null, null, null);
        assertNotNull(cursor);
        try {
            assertEquals(1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals("HomeUpNote", cursor.getString(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));
        } finally {
            cursor.close();
        }
    }

    /**
     * Verifies removal of legacy quick_tag/quick_time buttons and tests the WYSIWYG rich-text
     * format bar, bullet/numbered list toggling, divider insertion, and style_spans persistence.
     */
    public void testEditorQuickInsertBar() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        assertEquals("btn_quick_tag should be removed", 0,
                activity.getResources().getIdentifier("btn_quick_tag", "id", activity.getPackageName()));
        assertEquals("btn_quick_time should be removed", 0,
                activity.getResources().getIdentifier("btn_quick_time", "id", activity.getPackageName()));

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final View btnHeading = activity.findViewById(R.id.btn_format_heading);
        final View btnBold = activity.findViewById(R.id.btn_format_bold);
        final View btnItalic = activity.findViewById(R.id.btn_format_italic);
        final View btnUnderline = activity.findViewById(R.id.btn_format_underline);
        final View btnHighlight = activity.findViewById(R.id.btn_format_highlight);
        final View btnBullet = activity.findViewById(R.id.btn_format_bullet);
        final View btnNumber = activity.findViewById(R.id.btn_format_number);
        final View btnDivider = activity.findViewById(R.id.btn_quick_divider);
        final View btnAddTag = activity.findViewById(R.id.btn_add_tag);

        assertNotNull(btnHeading);
        assertNotNull(btnBold);
        assertNotNull(btnItalic);
        assertNotNull(btnUnderline);
        assertNotNull(btnHighlight);
        assertNotNull(btnBullet);
        assertNotNull(btnNumber);
        assertNotNull(btnDivider);
        assertNotNull(btnAddTag);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.setText("Heading Line\nBold and Highlight");
                bodyEdit.setSelection(0, 12);
                btnHeading.performClick();
                assertTrue("Heading button should be selected", btnHeading.isSelected());

                bodyEdit.setSelection(13, 17);
                btnBold.performClick();
                assertTrue("Bold button should be selected", btnBold.isSelected());

                bodyEdit.setSelection(22, 31);
                btnHighlight.performClick();
                assertTrue("Highlight button should be selected", btnHighlight.isSelected());

                // Toggle bullet and numbered list on the second line
                bodyEdit.setSelection(13);
                btnBullet.performClick();
                assertTrue(bodyEdit.getText().toString().contains("\u2022 Bold"));
                btnNumber.performClick();
                assertTrue(bodyEdit.getText().toString().contains("1. Bold"));

                bodyEdit.setSelection(bodyEdit.getText().length());
                btnDivider.performClick();
            }
        });
        getInstrumentation().waitForIdleSync();
        assertTrue(bodyEdit.getText().toString().contains("──────────"));

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(android.R.id.home));
            }
        });
        getInstrumentation().waitForIdleSync();

        ContentResolver resolver = activity.getContentResolver();
        Cursor cursor = resolver.query(NotePad.Notes.CONTENT_URI, null, null, null, null);
        assertNotNull(cursor);
        try {
            assertEquals(1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            String savedNote = cursor.getString(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_NOTE));
            String savedSpans = cursor.getString(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_STYLE_SPANS));
            assertFalse("Plain note text must not contain markdown markers", savedNote.contains("**"));
            assertNotNull(savedSpans);
            assertTrue("Saved style_spans should contain H1", savedSpans.contains("\"H1\""));
            assertTrue("Saved style_spans should contain B", savedSpans.contains("\"B\""));
            assertTrue("Saved style_spans should contain HL", savedSpans.contains("\"HL\""));
        } finally {
            cursor.close();
        }
    }

    /**
     * Verifies header multi-tag pill rendering and removal persistence to COLUMN_NAME_TAGS.
     */
    public void testEditorHeaderMultiTagBar() throws Throwable {
        ContentResolver resolver = getInstrumentation().getTargetContext().getContentResolver();
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_TITLE, "Tagged Note");
        values.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body");
        values.put(NotePad.Notes.COLUMN_NAME_TAGS, "Work,Study");
        Uri noteUri = resolver.insert(NotePad.Notes.CONTENT_URI, values);
        assertNotNull(noteUri);

        Intent editIntent = new Intent(Intent.ACTION_EDIT, noteUri);
        setActivityIntent(editIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final android.widget.LinearLayout tagBar =
                (android.widget.LinearLayout) activity.findViewById(R.id.editor_tag_bar);
        assertNotNull(tagBar);
        // Expect 2 tag pills + btn_add_tag = 3 children
        assertEquals(3, tagBar.getChildCount());
        android.widget.TextView firstPill = (android.widget.TextView) tagBar.getChildAt(0);
        assertTrue(firstPill.getText().toString().contains("Work"));

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                tagBar.getChildAt(0).performClick();
            }
        });
        getInstrumentation().waitForIdleSync();

        assertEquals(2, tagBar.getChildCount());
        Cursor cursor = resolver.query(noteUri, new String[] { NotePad.Notes.COLUMN_NAME_TAGS }, null, null, null);
        assertNotNull(cursor);
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals("Study", cursor.getString(0));
        } finally {
            cursor.close();
        }
    }

    /**
     * Verifies offscreen Smartisan-style long-image card rendering and cache persistence.
     */
    public void testLongImageCardRenderer() {
        NoteEditor activity = getActivity();
        assertNotNull(activity);

        android.graphics.Bitmap bitmap = com.example.android.notepad.util.NoteCardRenderer.renderCard(
                activity,
                "Architecture Design Note",
                "Line 1 content\n\u2611 Completed Task\n\u2610 Uncompleted Task",
                "Technical",
                NotePad.Notes.COLOR_GEEK_BLUE,
                System.currentTimeMillis()
        );

        assertNotNull("Rendered card bitmap should not be null", bitmap);
        assertEquals(com.example.android.notepad.util.NoteCardRenderer.EXPORT_WIDTH, bitmap.getWidth());
        assertTrue("Bitmap height should be > 0", bitmap.getHeight() > 0);
        assertTrue("Bitmap height should not exceed MAX_HEIGHT",
                bitmap.getHeight() <= com.example.android.notepad.util.NoteCardRenderer.MAX_HEIGHT);

        java.io.File cacheFile = com.example.android.notepad.util.NoteCardRenderer.saveNoteCardToCache(
                activity,
                777L,
                "Saved Note Card",
                "Body content",
                "Work",
                NotePad.Notes.COLOR_WARM_YELLOW,
                System.currentTimeMillis()
        );

        assertNotNull("Saved cache file should not be null", cacheFile);
        assertTrue("Saved cache file should exist on disk", cacheFile.exists());
        assertTrue("Saved cache file should have non-zero size", cacheFile.length() > 0);

        cacheFile.delete();
        bitmap.recycle();
    }

    /**
     * Verifies EXTRA_INITIAL_CATEGORY pre-populates the notebook category when creating a note inside a notebook.
     */
    public void testInitialCategoryExtraPrepopulatesNotebook() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        insertIntent.putExtra(NoteEditor.EXTRA_INITIAL_CATEGORY, "Study");
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        TextView categoryChip = (TextView) activity.findViewById(R.id.btn_category_chip);
        assertEquals("Study", categoryChip.getText().toString());

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.setText("Study note body");
                getInstrumentation().callActivityOnPause(activity);
            }
        });
        getInstrumentation().waitForIdleSync();

        Cursor cursor = activity.getContentResolver().query(NotePad.Notes.CONTENT_URI, null, null, null, null);
        assertNotNull(cursor);
        try {
            assertEquals(1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals("Study", cursor.getString(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_CATEGORY)));
        } finally {
            cursor.close();
        }
    }

    /**
     * Verifies consolidated todo button in quick bar, hidden archive on STATE_INSERT,
     * and read-only + restore-only menu isolation when opening a trashed note.
     */
    public void testEditorMenuConsolidationAndTrashedReadOnlyIsolation() throws Throwable {
        ContentResolver resolver = getInstrumentation().getTargetContext().getContentResolver();
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_TITLE, "TrashedNoteTitle");
        values.put(NotePad.Notes.COLUMN_NAME_NOTE, "Trashed note body");
        values.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_TRASHED);
        Uri trashedUri = resolver.insert(NotePad.Notes.CONTENT_URI, values);
        assertNotNull(trashedUri);

        Intent editIntent = new Intent(Intent.ACTION_EDIT, trashedUri);
        setActivityIntent(editIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        assertEquals(View.GONE, activity.findViewById(R.id.editor_quick_bar).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.btn_category_chip).getVisibility());
        assertFalse(activity.findViewById(R.id.note_title).isFocusable());
        assertFalse(activity.findViewById(R.id.note).isFocusable());

        final PopupMenu popup = new PopupMenu(activity, activity.findViewById(R.id.note));
        activity.getMenuInflater().inflate(R.menu.editor_options_menu, popup.getMenu());
        final Menu menu = popup.getMenu();

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onPrepareOptionsMenu(menu);
            }
        });
        getInstrumentation().waitForIdleSync();

        assertFalse(menu.findItem(R.id.menu_save).isVisible());
        assertFalse(menu.findItem(R.id.menu_pin).isVisible());
        assertFalse(menu.findItem(R.id.menu_bg_color).isVisible());
        assertFalse(menu.findItem(R.id.menu_share).isVisible());
        assertFalse(menu.findItem(R.id.menu_archive).isVisible());
        assertTrue(menu.findItem(R.id.menu_restore_note).isVisible());
        assertTrue(menu.findItem(R.id.menu_delete).isVisible());

        // Trigger restore action -> status must become STATUS_ACTIVE
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_restore_note));
                getInstrumentation().callActivityOnPause(activity);
            }
        });
        getInstrumentation().waitForIdleSync();

        Cursor cursor = resolver.query(trashedUri, null, null, null, null);
        assertNotNull(cursor);
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals(NotePad.Notes.STATUS_ACTIVE,
                    cursor.getInt(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_STATUS)));
        } finally {
            cursor.close();
        }
    }

    private void assertRichSpanCoverage(Spanned text, int start, int end,
                                        Class<?> spanClass, boolean expectedCovered,
                                        String message) {
        Object[] spans = text.getSpans(start, end, spanClass);
        boolean[] covered = new boolean[Math.max(0, end - start)];
        boolean anyOverlap = false;
        if (spans != null) {
            for (int i = 0; i < spans.length; i++) {
                Object span = spans[i];
                if ((text.getSpanFlags(span) & Spanned.SPAN_COMPOSING) != 0) {
                    continue;
                }
                int s = Math.max(start, text.getSpanStart(span));
                int e = Math.min(end, text.getSpanEnd(span));
                if (s < e) {
                    anyOverlap = true;
                    for (int pos = s; pos < e; pos++) {
                        covered[pos - start] = true;
                    }
                }
            }
        }
        if (expectedCovered) {
            assertTrue(message + " (expected non-empty range)", end > start);
            for (int i = 0; i < covered.length; i++) {
                assertTrue(message + " at index " + (start + i), covered[i]);
            }
        } else {
            assertFalse(message + " (unexpected span overlap)", anyOverlap);
        }
    }

    /**
     * Regression test (AC1/AC3/AC4): toggling 2+ inline formats at end of existing text,
     * pressing Enter via IME batch edit, and typing via setComposingText / commitText /
     * Editable.replace preserves lowercase characters (no forced sentence capitalization)
     * and applies all selected Rich*Span styles onto the new line.
     */
    public void testMultiFormatNewlineAndComposingReplacePreservesStyles() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final View btnBold = activity.findViewById(R.id.btn_format_bold);
        final View btnItalic = activity.findViewById(R.id.btn_format_italic);
        final View btnUnderline = activity.findViewById(R.id.btn_format_underline);
        final View btnHighlight = activity.findViewById(R.id.btn_format_highlight);
        assertNotNull(bodyEdit);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                assertEquals("Sentence auto-capitalization flag must be disabled on note editor",
                        0, bodyEdit.getInputType() & InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);

                bodyEdit.requestFocus();
                bodyEdit.setText("hello");
                bodyEdit.setSelection(5);

                // Toggle B + I at end of existing text
                btnBold.performClick();
                btnItalic.performClick();
                assertTrue(btnBold.isSelected());
                assertTrue(btnItalic.isSelected());

                InputConnection ic = bodyEdit.onCreateInputConnection(new EditorInfo());
                assertNotNull(ic);

                ic.beginBatchEdit();
                ic.commitText("\n", 1);
                ic.endBatchEdit();

                assertEquals("Cursor caps mode after newline must not force uppercase",
                        0, ic.getCursorCapsMode(bodyEdit.getInputType()));
                assertTrue("Bold must remain selected after newline batch edit", btnBold.isSelected());
                assertTrue("Italic must remain selected after newline batch edit", btnItalic.isSelected());

                // Simulate IME composing replacement: "a" -> "ab" -> commit "abc"
                ic.beginBatchEdit();
                ic.setComposingText("a", 1);
                ic.endBatchEdit();

                ic.beginBatchEdit();
                ic.setComposingText("ab", 1);
                ic.endBatchEdit();

                ic.beginBatchEdit();
                ic.commitText("abc", 1);
                ic.endBatchEdit();
            }
        });
        getInstrumentation().waitForIdleSync();

        String textStr = bodyEdit.getText().toString();
        assertEquals("hello\nabc", textStr);
        Editable editable = bodyEdit.getText();
        assertRichSpanCoverage(editable, 6, 9, RichTextSpanHelper.RichBoldSpan.class, true,
                "New line 'abc' must have RichBoldSpan");
        assertRichSpanCoverage(editable, 6, 9, RichTextSpanHelper.RichItalicSpan.class, true,
                "New line 'abc' must have RichItalicSpan");

        // Now test 3 formats (B + U + HL) + Enter + direct Editable.replace(pos, pos+1, "xy")
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                // Italic is currently active at end; turn Italic OFF, turn Underline + Highlight ON
                btnItalic.performClick();
                btnUnderline.performClick();
                btnHighlight.performClick();
                assertTrue(btnBold.isSelected());
                assertFalse(btnItalic.isSelected());
                assertTrue(btnUnderline.isSelected());
                assertTrue(btnHighlight.isSelected());

                InputConnection ic = bodyEdit.onCreateInputConnection(new EditorInfo());
                assertNotNull(ic);
                ic.beginBatchEdit();
                ic.commitText("\n", 1);
                ic.endBatchEdit();

                ic.beginBatchEdit();
                ic.commitText("x", 1);
                ic.endBatchEdit();

                // Simulate direct Editable.replace on single-char span [10, 11)
                int pos = 10;
                bodyEdit.getText().replace(pos, pos + 1, "xy");
            }
        });
        getInstrumentation().waitForIdleSync();

        assertEquals("hello\nabc\nxy", bodyEdit.getText().toString());
        Editable editable2 = bodyEdit.getText();
        assertRichSpanCoverage(editable2, 10, 12, RichTextSpanHelper.RichBoldSpan.class, true,
                "Replaced 'xy' must keep RichBoldSpan");
        assertRichSpanCoverage(editable2, 10, 12, RichTextSpanHelper.RichUnderlineSpan.class, true,
                "Replaced 'xy' must keep RichUnderlineSpan");
        assertRichSpanCoverage(editable2, 10, 12, RichTextSpanHelper.RichHighlightSpan.class, true,
                "Replaced 'xy' must keep RichHighlightSpan");
        assertRichSpanCoverage(editable2, 10, 12, RichTextSpanHelper.RichItalicSpan.class, false,
                "Replaced 'xy' must not inherit disabled RichItalicSpan");
    }

    /**
     * Regression test (AC2): on existing Bold text, simultaneously toggling Bold OFF
     * and Italic + Underline ON, then pressing Enter and typing produces only Italic + Underline
     * without leaking Bold.
     */
    public void testSimultaneousStyleSwitchAcrossNewline() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final View btnBold = activity.findViewById(R.id.btn_format_bold);
        final View btnItalic = activity.findViewById(R.id.btn_format_italic);
        final View btnUnderline = activity.findViewById(R.id.btn_format_underline);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.requestFocus();
                bodyEdit.setText("bold");
                bodyEdit.setSelection(0, 4);
                btnBold.performClick();
                bodyEdit.setSelection(4);
                assertTrue(btnBold.isSelected());

                // Simultaneously turn Bold OFF and Italic + Underline ON
                btnBold.performClick();
                btnItalic.performClick();
                btnUnderline.performClick();

                assertFalse("Bold should be unselected after toggle off", btnBold.isSelected());
                assertTrue("Italic should be selected", btnItalic.isSelected());
                assertTrue("Underline should be selected", btnUnderline.isSelected());

                InputConnection ic = bodyEdit.onCreateInputConnection(new EditorInfo());
                assertNotNull(ic);
                ic.beginBatchEdit();
                ic.commitText("\n", 1);
                ic.endBatchEdit();

                assertFalse("Bold must remain unselected after Enter", btnBold.isSelected());
                assertTrue("Italic must remain selected after Enter", btnItalic.isSelected());
                assertTrue("Underline must remain selected after Enter", btnUnderline.isSelected());

                ic.beginBatchEdit();
                ic.setComposingText("n", 1);
                ic.endBatchEdit();

                ic.beginBatchEdit();
                ic.setComposingText("ne", 1);
                ic.endBatchEdit();

                ic.beginBatchEdit();
                ic.commitText("next", 1);
                ic.endBatchEdit();
            }
        });
        getInstrumentation().waitForIdleSync();

        assertEquals("bold\nnext", bodyEdit.getText().toString());
        Editable editable = bodyEdit.getText();
        assertRichSpanCoverage(editable, 0, 4, RichTextSpanHelper.RichBoldSpan.class, true,
                "Original 'bold' must remain Bold");
        assertRichSpanCoverage(editable, 5, 9, RichTextSpanHelper.RichBoldSpan.class, false,
                "New line 'next' must NOT have RichBoldSpan");
        assertRichSpanCoverage(editable, 5, 9, RichTextSpanHelper.RichItalicSpan.class, true,
                "New line 'next' must have RichItalicSpan");
        assertRichSpanCoverage(editable, 5, 9, RichTextSpanHelper.RichUnderlineSpan.class, true,
                "New line 'next' must have RichUnderlineSpan");
    }

    /**
     * Regression test (AC3): pressing Enter to an empty line, toggling Heading (H1) + Bold (B),
     * and typing via composing text produces both RichHeadingSpan and RichBoldSpan; pressing
     * Enter again resets Heading to body while preserving Bold.
     */
    public void testEmptyLineHeadingPlusBoldAndNewlineReset() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final View btnHeading = activity.findViewById(R.id.btn_format_heading);
        final View btnBold = activity.findViewById(R.id.btn_format_bold);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.requestFocus();
                bodyEdit.setText("intro");
                bodyEdit.setSelection(5);

                InputConnection ic = bodyEdit.onCreateInputConnection(new EditorInfo());
                assertNotNull(ic);
                ic.beginBatchEdit();
                ic.commitText("\n", 1);
                ic.endBatchEdit();

                // On empty line (index 6), toggle Heading + Bold
                btnHeading.performClick();
                btnBold.performClick();
                assertTrue("Heading button must highlight on empty line", btnHeading.isSelected());
                assertTrue("Bold button must highlight on empty line", btnBold.isSelected());

                ic.beginBatchEdit();
                ic.setComposingText("h", 1);
                ic.endBatchEdit();

                ic.beginBatchEdit();
                ic.setComposingText("head", 1);
                ic.endBatchEdit();

                ic.beginBatchEdit();
                ic.commitText("heading text", 1);
                ic.endBatchEdit();

                assertTrue("Heading button must remain active while on heading line", btnHeading.isSelected());
                assertTrue("Bold button must remain active", btnBold.isSelected());

                // Press Enter after heading -> Heading resets to body, Bold persists
                ic.beginBatchEdit();
                ic.commitText("\n", 1);
                ic.endBatchEdit();

                assertFalse("Heading must reset to body after newline", btnHeading.isSelected());
                assertTrue("Bold must persist across newline after heading", btnBold.isSelected());

                ic.beginBatchEdit();
                ic.commitText("body", 1);
                ic.endBatchEdit();
            }
        });
        getInstrumentation().waitForIdleSync();

        assertEquals("intro\nheading text\nbody", bodyEdit.getText().toString());
        Editable editable = bodyEdit.getText();
        assertRichSpanCoverage(editable, 6, 18, RichTextSpanHelper.RichHeadingSpan.class, true,
                "'heading text' must have RichHeadingSpan");
        assertRichSpanCoverage(editable, 6, 18, RichTextSpanHelper.RichBoldSpan.class, true,
                "'heading text' must have RichBoldSpan");
        assertRichSpanCoverage(editable, 19, 23, RichTextSpanHelper.RichHeadingSpan.class, false,
                "'body' must NOT have RichHeadingSpan");
        assertRichSpanCoverage(editable, 19, 23, RichTextSpanHelper.RichBoldSpan.class, true,
                "'body' must retain RichBoldSpan");
    }

    /**
     * Regression test (R1/AC1): bullet list auto-continuation across Enter preserves "• "
     * prefix as well as Bold + Italic on the new item.
     */
    public void testBulletListWithBoldAndItalicAcrossEnter() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final View btnBullet = activity.findViewById(R.id.btn_format_bullet);
        final View btnBold = activity.findViewById(R.id.btn_format_bold);
        final View btnItalic = activity.findViewById(R.id.btn_format_italic);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.requestFocus();
                bodyEdit.setText("item one");
                bodyEdit.setSelection(8);
                btnBullet.performClick();
                assertEquals("\u2022 item one", bodyEdit.getText().toString());

                // Toggle Bold + Italic at end of bullet line
                btnBold.performClick();
                btnItalic.performClick();
                assertTrue(btnBold.isSelected());
                assertTrue(btnItalic.isSelected());

                InputConnection ic = bodyEdit.onCreateInputConnection(new EditorInfo());
                assertNotNull(ic);
                ic.beginBatchEdit();
                ic.commitText("\n", 1);
                ic.endBatchEdit();

                assertEquals("\u2022 item one\n\u2022 ", bodyEdit.getText().toString());
                assertTrue("Bold must remain selected after bullet auto-continuation",
                        btnBold.isSelected());
                assertTrue("Italic must remain selected after bullet auto-continuation",
                        btnItalic.isSelected());

                ic.beginBatchEdit();
                ic.setComposingText("t", 1);
                ic.endBatchEdit();

                ic.beginBatchEdit();
                ic.commitText("two", 1);
                ic.endBatchEdit();
            }
        });
        getInstrumentation().waitForIdleSync();

        assertEquals("\u2022 item one\n\u2022 two", bodyEdit.getText().toString());
        Editable editable = bodyEdit.getText();
        assertRichSpanCoverage(editable, 13, 16, RichTextSpanHelper.RichBoldSpan.class, true,
                "Second bullet item 'two' must have RichBoldSpan");
        assertRichSpanCoverage(editable, 13, 16, RichTextSpanHelper.RichItalicSpan.class, true,
                "Second bullet item 'two' must have RichItalicSpan");
    }

    /**
     * Regression test for quick-bar visual states: all 10 quick-bar buttons must share the
     * neutral unselected appearance (@drawable/bg_format_toggle + @color/text_format_toggle) on
     * plain text, and line-mode buttons (bullet, number, todo) must reflect the active line prefix.
     */
    public void testQuickBarButtonsDefaultNeutralAndLineModeSelectedState() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final TextView[] allQuickBarButtons = new TextView[] {
                (TextView) activity.findViewById(R.id.btn_format_heading),
                (TextView) activity.findViewById(R.id.btn_format_bold),
                (TextView) activity.findViewById(R.id.btn_format_italic),
                (TextView) activity.findViewById(R.id.btn_format_underline),
                (TextView) activity.findViewById(R.id.btn_format_highlight),
                (TextView) activity.findViewById(R.id.btn_format_bullet),
                (TextView) activity.findViewById(R.id.btn_format_number),
                (TextView) activity.findViewById(R.id.btn_todo_toggle),
                (TextView) activity.findViewById(R.id.btn_quick_divider),
                (TextView) activity.findViewById(R.id.btn_quick_image)
        };
        final TextView btnBullet = (TextView) activity.findViewById(R.id.btn_format_bullet);
        final TextView btnNumber = (TextView) activity.findViewById(R.id.btn_format_number);
        final TextView btnTodoToggle = (TextView) activity.findViewById(R.id.btn_todo_toggle);
        final TextView btnDivider = (TextView) activity.findViewById(R.id.btn_quick_divider);
        final TextView btnImage = (TextView) activity.findViewById(R.id.btn_quick_image);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.requestFocus();
                bodyEdit.setText("plain text line");
                bodyEdit.setSelection(5);

                for (int i = 0; i < allQuickBarButtons.length; i++) {
                    TextView btn = allQuickBarButtons[i];
                    assertNotNull("Quick bar button at index " + i + " must exist", btn);
                    assertFalse("Button " + btn.getId() + " must not be selected on plain text",
                            btn.isSelected());
                    assertTrue("Button " + btn.getId() + " must use StateListDrawable background",
                            btn.getBackground() instanceof StateListDrawable);
                    assertTrue("Button " + btn.getId() + " background must be stateful",
                            btn.getBackground().isStateful());
                    assertTrue("Button " + btn.getId() + " must use stateful ColorStateList",
                            btn.getTextColors().isStateful());
                    assertEquals("Button " + btn.getId() + " unselected text color must be #334155",
                            0xFF334155, btn.getCurrentTextColor());
                    assertEquals("Button " + btn.getId() + " selected state color must be #2563EB",
                            0xFF2563EB, btn.getTextColors().getColorForState(
                                    new int[] { android.R.attr.state_selected }, 0));
                }

                Drawable todoUnselectedBg = btnTodoToggle.getBackground().getCurrent();

                // Toggle todo mode on current line
                btnTodoToggle.performClick();
                assertTrue("Todo button must be selected on todo line", btnTodoToggle.isSelected());
                assertEquals("Todo button selected text color must be #2563EB",
                        0xFF2563EB, btnTodoToggle.getCurrentTextColor());
                assertFalse("Todo button selected background must differ from unselected",
                        todoUnselectedBg == btnTodoToggle.getBackground().getCurrent());
                assertFalse("Bullet button must remain unselected", btnBullet.isSelected());
                assertFalse("Number button must remain unselected", btnNumber.isSelected());

                // Switch from todo mode to bullet list mode
                btnBullet.performClick();
                assertTrue("Bullet button must be selected on bullet line", btnBullet.isSelected());
                assertEquals("Bullet button selected text color must be #2563EB",
                        0xFF2563EB, btnBullet.getCurrentTextColor());
                assertFalse("Todo button must deselect when switched to bullet",
                        btnTodoToggle.isSelected());
                assertEquals("Todo button unselected text color must revert to #334155",
                        0xFF334155, btnTodoToggle.getCurrentTextColor());
                assertFalse("Number button must remain unselected", btnNumber.isSelected());

                // Switch from bullet list mode to numbered list mode
                btnNumber.performClick();
                assertTrue("Number button must be selected on numbered line", btnNumber.isSelected());
                assertEquals("Number button selected text color must be #2563EB",
                        0xFF2563EB, btnNumber.getCurrentTextColor());
                assertFalse("Bullet button must deselect when switched to numbered",
                        btnBullet.isSelected());
                assertEquals("Bullet button unselected text color must revert to #334155",
                        0xFF334155, btnBullet.getCurrentTextColor());
                assertFalse("Todo button must remain unselected", btnTodoToggle.isSelected());

                // Toggle numbered list off back to plain text
                btnNumber.performClick();
                assertFalse("Number button must deselect when toggled off", btnNumber.isSelected());
                assertEquals("Number button unselected text color must revert to #334155",
                        0xFF334155, btnNumber.getCurrentTextColor());

                // One-shot divider action must never remain selected
                btnDivider.performClick();
                assertFalse("Divider button must never remain selected", btnDivider.isSelected());
                assertEquals("Divider button text color must remain #334155",
                        0xFF334155, btnDivider.getCurrentTextColor());
                assertFalse("Image button must remain unselected", btnImage.isSelected());

                // Verify cursor navigation across multi-line mixed prefixes
                bodyEdit.setText("plain\n\u2610 todo\n\u2022 bullet\n2. numbered");
                bodyEdit.setSelection(2);
                assertFalse(btnTodoToggle.isSelected());
                assertFalse(btnBullet.isSelected());
                assertFalse(btnNumber.isSelected());

                bodyEdit.setSelection(8);
                assertTrue(btnTodoToggle.isSelected());
                assertFalse(btnBullet.isSelected());
                assertFalse(btnNumber.isSelected());

                bodyEdit.setSelection(15);
                assertFalse(btnTodoToggle.isSelected());
                assertTrue(btnBullet.isSelected());
                assertFalse(btnNumber.isSelected());

                bodyEdit.setSelection(25);
                assertFalse(btnTodoToggle.isSelected());
                assertFalse(btnBullet.isSelected());
                assertTrue(btnNumber.isSelected());
            }
        });
        getInstrumentation().waitForIdleSync();
    }
}
