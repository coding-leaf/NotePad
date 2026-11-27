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
import android.os.Build;
import android.test.ActivityInstrumentationTestCase2;
import android.text.Editable;
import android.text.InputType;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;

import com.example.android.notepad.util.PaperPatternHelper;
import com.example.android.notepad.util.RichTextSpanHelper;
import com.example.android.notepad.widget.CategoryPickerDialog;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/**
 * Verifies NoteEditor lifecycle and organizer workflow behavior:
 * title + body co-editing, per-note color persistence, todo checklist toggle & strikethrough,
 * pin toggling, and empty note discard.
 */
public class NoteEditorTest extends ActivityInstrumentationTestCase2<NoteEditor> {

    private NoteEditor mLaunchedActivity;

    public NoteEditorTest() {
        super(NoteEditor.class);
    }

    @Override
    public NoteEditor getActivity() {
        mLaunchedActivity = super.getActivity();
        return mLaunchedActivity;
    }

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        getInstrumentation().waitForIdleSync();
        getInstrumentation().getTargetContext().getContentResolver().delete(
                NotePad.Notes.CONTENT_URI, null, null
        );
    }

    @Override
    protected void tearDown() throws Exception {
        final NoteEditor activity = mLaunchedActivity;
        mLaunchedActivity = null;
        if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
            getInstrumentation().runOnMainSync(new Runnable() {
                @Override
                public void run() {
                    activity.finish();
                }
            });
        }
        super.tearDown();
        if (activity != null) {
            long deadline = android.os.SystemClock.uptimeMillis() + 3000L;
            while (!activity.isDestroyed() && android.os.SystemClock.uptimeMillis() < deadline) {
                getInstrumentation().waitForIdleSync();
                try {
                    Thread.sleep(25L);
                } catch (InterruptedException ignored) {
                    break;
                }
            }
        }
        getInstrumentation().waitForIdleSync();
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
        assertEquals(View.GONE, activity.findViewById(R.id.editor_floating_dock).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.editor_secondary_panel_container).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.btn_category_chip).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.btn_editor_pin).getVisibility());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.btn_editor_restore).getVisibility());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.btn_editor_delete_permanent).getVisibility());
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
        final TextView btnHighlight = (TextView) activity.findViewById(R.id.btn_format_highlight);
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
                    assertEquals("Button " + btn.getId() + " unselected text color must be #555B66",
                            0xFF555B66, btn.getCurrentTextColor());
                    assertEquals("Button " + btn.getId() + " selected state color must be #1A1A1A",
                            0xFF1A1A1A, btn.getTextColors().getColorForState(
                                    new int[] { android.R.attr.state_selected }, 0));
                }

                Drawable todoUnselectedBg = btnTodoToggle.getBackground().getCurrent();

                // 验证高亮按钮“A”默认未选中时文本上无静态写死的 BackgroundColorSpan
                CharSequence highlightLabel = btnHighlight.getText();
                if (highlightLabel instanceof Spanned) {
                    BackgroundColorSpan[] staticBgSpans = ((Spanned) highlightLabel).getSpans(
                            0, highlightLabel.length(), BackgroundColorSpan.class);
                    assertEquals("高亮按钮默认文本不应带有静态 BackgroundColorSpan",
                            0, staticBgSpans.length);
                }

                // Toggle todo mode on current line
                btnTodoToggle.performClick();
                assertTrue("Todo button must be selected on todo line", btnTodoToggle.isSelected());
                assertEquals("Todo button selected text color must be #1A1A1A",
                        0xFF1A1A1A, btnTodoToggle.getCurrentTextColor());
                assertFalse("Todo button selected background must differ from unselected",
                        todoUnselectedBg == btnTodoToggle.getBackground().getCurrent());
                assertFalse("Bullet button must remain unselected", btnBullet.isSelected());
                assertFalse("Number button must remain unselected", btnNumber.isSelected());

                // Switch from todo mode to bullet list mode
                btnBullet.performClick();
                assertTrue("Bullet button must be selected on bullet line", btnBullet.isSelected());
                assertEquals("Bullet button selected text color must be #1A1A1A",
                        0xFF1A1A1A, btnBullet.getCurrentTextColor());
                assertFalse("Todo button must deselect when switched to bullet",
                        btnTodoToggle.isSelected());
                assertEquals("Todo button unselected text color must revert to #555B66",
                        0xFF555B66, btnTodoToggle.getCurrentTextColor());
                assertFalse("Number button must remain unselected", btnNumber.isSelected());

                // Switch from bullet list mode to numbered list mode
                btnNumber.performClick();
                assertTrue("Number button must be selected on numbered line", btnNumber.isSelected());
                assertEquals("Number button selected text color must be #1A1A1A",
                        0xFF1A1A1A, btnNumber.getCurrentTextColor());
                assertFalse("Bullet button must deselect when switched to numbered",
                        btnBullet.isSelected());
                assertEquals("Bullet button unselected text color must revert to #555B66",
                        0xFF555B66, btnBullet.getCurrentTextColor());
                assertFalse("Todo button must remain unselected", btnTodoToggle.isSelected());

                // Toggle numbered list off back to plain text
                btnNumber.performClick();
                assertFalse("Number button must deselect when toggled off", btnNumber.isSelected());
                assertEquals("Number button unselected text color must revert to #555B66",
                        0xFF555B66, btnNumber.getCurrentTextColor());

                // One-shot divider action must never remain selected
                btnDivider.performClick();
                assertFalse("Divider button must never remain selected", btnDivider.isSelected());
                assertEquals("Divider button text color must remain #555B66",
                        0xFF555B66, btnDivider.getCurrentTextColor());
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

    /**
     * 验证自定义浅色顶栏的上一步（撤销）与下一步（重做）按钮状态、正文与富文本样式回放。
     */
    public void testTopBarUndoRedoTextAndRichStyles() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final View btnUndo = activity.findViewById(R.id.btn_editor_undo);
        final View btnRedo = activity.findViewById(R.id.btn_editor_redo);
        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final View btnBold = activity.findViewById(R.id.btn_format_bold);
        assertNotNull(btnUndo);
        assertNotNull(btnRedo);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                assertFalse("Initial undo must be disabled", btnUndo.isEnabled());
                assertFalse("Initial redo must be disabled", btnRedo.isEnabled());

                bodyEdit.requestFocus();
                bodyEdit.setText("Hello Undo");
                bodyEdit.setSelection(0, 5);
                assertTrue("Undo must become enabled after typing", btnUndo.isEnabled());

                // 应用加粗格式（结构化操作立即成对入栈）
                btnBold.performClick();
                assertRichSpanCoverage(bodyEdit.getText(), 0, 5,
                        RichTextSpanHelper.RichBoldSpan.class, true,
                        "Bold span must be applied before undo");

                // 第 1 次撤销：回退加粗样式但保留文本
                btnUndo.performClick();
                assertEquals("Hello Undo", bodyEdit.getText().toString());
                assertRichSpanCoverage(bodyEdit.getText(), 0, 5,
                        RichTextSpanHelper.RichBoldSpan.class, false,
                        "Bold span must be removed after first undo");
                assertTrue("Redo must become enabled after undo", btnRedo.isEnabled());

                // 第 2 次撤销：回退回初始空正文
                btnUndo.performClick();
                assertEquals("", bodyEdit.getText().toString());

                // 连续重做 2 步：恢复文本与加粗样式
                btnRedo.performClick();
                assertEquals("Hello Undo", bodyEdit.getText().toString());
                btnRedo.performClick();
                assertEquals("Hello Undo", bodyEdit.getText().toString());
                assertRichSpanCoverage(bodyEdit.getText(), 0, 5,
                        RichTextSpanHelper.RichBoldSpan.class, true,
                        "Bold span must be restored after redo");
            }
        });
        getInstrumentation().waitForIdleSync();
    }

    /**
     * 验证 H2 副标题（与 H1 互斥）、手控删除线（S）与清除格式按钮行为及 style_spans 持久化。
     */
    public void testSubheadingStrikethroughAndClearFormatting() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final View btnH1 = activity.findViewById(R.id.btn_format_heading);
        final View btnH2 = activity.findViewById(R.id.btn_format_subheading);
        final View btnBody = activity.findViewById(R.id.btn_format_body);
        final View btnStrike = activity.findViewById(R.id.btn_format_strike);
        final View btnBold = activity.findViewById(R.id.btn_format_bold);
        final View btnClear = activity.findViewById(R.id.btn_format_clear);
        assertNotNull(btnH2);
        assertNotNull(btnBody);
        assertNotNull(btnStrike);
        assertNotNull(btnClear);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.requestFocus();
                bodyEdit.setText("Section Title\nStrike and Bold");

                // 第 1 行先设 H1 再切 H2：两者必须互斥
                bodyEdit.setSelection(0, 13);
                btnH1.performClick();
                assertTrue(btnH1.isSelected());
                assertFalse(btnH2.isSelected());

                btnH2.performClick();
                assertFalse("H1 must turn off when H2 is applied", btnH1.isSelected());
                assertTrue("H2 must be selected", btnH2.isSelected());
                assertRichSpanCoverage(bodyEdit.getText(), 0, 13,
                        RichTextSpanHelper.RichHeadingSpan.class, false,
                        "H1 span must be removed when switched to H2");
                assertRichSpanCoverage(bodyEdit.getText(), 0, 13,
                        RichTextSpanHelper.RichSubheadingSpan.class, true,
                        "H2 span must cover first line");

                // 第 2 行施加删除线 + 粗体
                bodyEdit.setSelection(14, 20);
                btnStrike.performClick();
                btnBold.performClick();
                assertTrue(btnStrike.isSelected());
                assertRichSpanCoverage(bodyEdit.getText(), 14, 20,
                        RichTextSpanHelper.RichStrikethroughSpan.class, true,
                        "RichStrikethroughSpan must cover 'Strike'");

                String serialized = RichTextSpanHelper.serializeSpans(bodyEdit.getText());
                assertTrue("Serialized JSON must contain H2", serialized.contains("\"H2\""));
                assertTrue("Serialized JSON must contain S", serialized.contains("\"S\""));

                // 选区一键清除格式
                btnClear.performClick();
                assertFalse(btnStrike.isSelected());
                assertFalse(btnBold.isSelected());
                assertRichSpanCoverage(bodyEdit.getText(), 14, 20,
                        RichTextSpanHelper.RichStrikethroughSpan.class, false,
                        "Clear format must remove RichStrikethroughSpan");
                assertRichSpanCoverage(bodyEdit.getText(), 14, 20,
                        RichTextSpanHelper.RichBoldSpan.class, false,
                        "Clear format must remove RichBoldSpan");

                // 回到第 1 行点“正文”按钮，清除 H2 恢复正文
                bodyEdit.setSelection(2);
                btnBody.performClick();
                assertFalse(btnH2.isSelected());
                assertTrue(btnBody.isSelected());
                assertRichSpanCoverage(bodyEdit.getText(), 0, 13,
                        RichTextSpanHelper.RichSubheadingSpan.class, false,
                        "Body button must clear H2 span");
            }
        });
        getInstrumentation().waitForIdleSync();
    }

    /**
     * 验证底部严格三态互斥（态 1 悬浮胶囊 / 态 2 贴键盘一级条 / 态 3 独占式二级面板）及三大面板切换与关闭。
     */
    public void testBottomDualBarAndSecondaryPanelsSwitching() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final View floatingDock = activity.findViewById(R.id.editor_floating_dock);
        final View quickBar = activity.findViewById(R.id.editor_quick_bar);
        final View quickDivider = activity.findViewById(R.id.editor_quick_divider);
        final View panelContainer = activity.findViewById(R.id.editor_secondary_panel_container);
        final View panelFormat = activity.findViewById(R.id.editor_panel_format);
        final View panelAppearance = activity.findViewById(R.id.editor_panel_appearance);
        final View panelInsert = activity.findViewById(R.id.editor_panel_insert);
        final View btnDockFormat = activity.findViewById(R.id.btn_dock_format);
        final View btnDockAppearance = activity.findViewById(R.id.btn_dock_appearance);
        final View btnDockInsert = activity.findViewById(R.id.btn_dock_insert);
        final View btnPanelClose = activity.findViewById(R.id.btn_editor_panel_close);
        final View btnDone = activity.findViewById(R.id.btn_editor_done);
        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                // 态 1 空闲态（键盘未弹出、无面板）：仅悬浮胶囊可见，通栏/分隔线/二级面板全为 GONE
                assertEquals(View.VISIBLE, floatingDock.getVisibility());
                assertEquals(View.GONE, quickBar.getVisibility());
                assertEquals(View.GONE, quickDivider.getVisibility());
                assertEquals(View.GONE, panelContainer.getVisibility());
                assertTrue(bodyEdit.getShowSoftInputOnFocus());

                // 点击悬浮胶囊“格式” -> 态 3 独占格式面板，且抑制自动弹键盘以允许点选正文同步格式
                btnDockFormat.performClick();
                assertEquals(NoteEditor.BottomPanelMode.FORMAT, activity.getActivePanelMode());
                assertFalse("打开格式面板时应关闭自动弹键盘", bodyEdit.getShowSoftInputOnFocus());
                assertEquals(View.GONE, floatingDock.getVisibility());
                assertEquals(View.GONE, quickBar.getVisibility());
                assertEquals(View.GONE, quickDivider.getVisibility());
                assertEquals(View.VISIBLE, panelContainer.getVisibility());
                assertEquals(android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        panelContainer.getLayoutParams().height);
                assertEquals(View.VISIBLE, panelFormat.getVisibility());
                assertEquals(View.GONE, panelAppearance.getVisibility());
                assertEquals(View.GONE, panelInsert.getVisibility());
                assertEquals(View.VISIBLE, btnDone.getVisibility());

                // 格式面板展开时点击正文 mText 必须保持格式面板常驻
                bodyEdit.performClick();
                assertEquals(NoteEditor.BottomPanelMode.FORMAT, activity.getActivePanelMode());
                assertEquals(View.VISIBLE, panelContainer.getVisibility());
                assertFalse(bodyEdit.getShowSoftInputOnFocus());

                // 关闭格式面板回到态 1，并恢复正文自动弹键盘策略 -> 点外观入口切至外观面板
                btnPanelClose.performClick();
                assertEquals(NoteEditor.BottomPanelMode.NONE, activity.getActivePanelMode());
                assertTrue("关闭格式面板后必须恢复 showSoftInputOnFocus", bodyEdit.getShowSoftInputOnFocus());
                assertEquals(View.VISIBLE, floatingDock.getVisibility());
                assertEquals(View.GONE, panelContainer.getVisibility());

                btnDockAppearance.performClick();
                assertEquals(NoteEditor.BottomPanelMode.APPEARANCE, activity.getActivePanelMode());
                assertTrue(bodyEdit.getShowSoftInputOnFocus());
                assertEquals(View.GONE, floatingDock.getVisibility());
                assertEquals(View.GONE, quickBar.getVisibility());
                assertEquals(View.GONE, panelFormat.getVisibility());
                assertEquals(View.VISIBLE, panelAppearance.getVisibility());

                // 外观面板展开时点击正文仍自动收起面板
                bodyEdit.performClick();
                assertEquals(NoteEditor.BottomPanelMode.NONE, activity.getActivePanelMode());
                assertEquals(View.GONE, panelContainer.getVisibility());

                // 点添加入口切至 + 添加面板，再点正文应同样自动收起
                btnDockInsert.performClick();
                assertEquals(NoteEditor.BottomPanelMode.INSERT, activity.getActivePanelMode());
                assertEquals(View.GONE, floatingDock.getVisibility());
                assertEquals(View.GONE, quickBar.getVisibility());
                assertEquals(View.GONE, panelAppearance.getVisibility());
                assertEquals(View.VISIBLE, panelInsert.getVisibility());

                bodyEdit.performClick();
                assertEquals(NoteEditor.BottomPanelMode.NONE, activity.getActivePanelMode());
                assertEquals(View.GONE, panelContainer.getVisibility());
                assertEquals(View.GONE, quickBar.getVisibility());
                assertEquals(View.VISIBLE, floatingDock.getVisibility());
            }
        });
        getInstrumentation().waitForIdleSync();
    }

    /**
     * 验证 H3 小标题、注释块（QT）互斥切换、居中/右对齐（AC/AR，严格 SPAN_EXCLUSIVE_EXCLUSIVE）
     * 及其 JSON 序列化回放、清除格式与撤销/重做。
     */
    public void testSmallHeadingQuoteAndAlignmentMutualExclusionAndPersistence() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final View btnH1 = activity.findViewById(R.id.btn_format_heading);
        final View btnH3 = activity.findViewById(R.id.btn_format_h3);
        final View btnQuote = activity.findViewById(R.id.btn_format_quote);
        final View btnBody = activity.findViewById(R.id.btn_format_body);
        final View btnAlignLeft = activity.findViewById(R.id.btn_align_left);
        final View btnAlignCenter = activity.findViewById(R.id.btn_align_center);
        final View btnAlignRight = activity.findViewById(R.id.btn_align_right);
        final View btnClear = activity.findViewById(R.id.btn_format_clear);
        final View btnUndo = activity.findViewById(R.id.btn_editor_undo);
        final View btnRedo = activity.findViewById(R.id.btn_editor_redo);

        assertNotNull(btnH3);
        assertNotNull(btnQuote);
        assertNotNull(btnAlignLeft);
        assertNotNull(btnAlignCenter);
        assertNotNull(btnAlignRight);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.requestFocus();
                bodyEdit.setText("Small Heading Line\nQuote Block Line\nAligned Line");

                // 第 1 行：H1 -> H3 互斥切换
                bodyEdit.setSelection(2);
                btnH1.performClick();
                assertTrue(btnH1.isSelected());
                btnH3.performClick();
                assertFalse("H1 must turn off when H3 is enabled", btnH1.isSelected());
                assertTrue("H3 must be selected", btnH3.isSelected());
                assertTrue(RichTextSpanHelper.isBlockStyleOnLine(
                        bodyEdit.getText(), 0, 18, RichTextSpanHelper.TYPE_SMALL_HEADING));
                assertRichSpanCoverage(bodyEdit.getText(), 0, 18,
                        RichTextSpanHelper.RichSmallHeadingSpan.class, true,
                        "H3 span must cover first line");

                // 第 2 行：注释块（QT）并与 H3 互斥
                bodyEdit.setSelection(22);
                btnH3.performClick();
                assertTrue(btnH3.isSelected());
                btnQuote.performClick();
                assertFalse("H3 must turn off when QT is enabled", btnH3.isSelected());
                assertTrue("Quote button must be selected", btnQuote.isSelected());
                assertRichSpanCoverage(bodyEdit.getText(), 19, 35,
                        RichTextSpanHelper.RichQuoteSpan.class, true,
                        "Quote span must cover second line");
                assertRichSpanCoverage(bodyEdit.getText(), 19, 35,
                        RichTextSpanHelper.RichSmallHeadingSpan.class, false,
                        "H3 span must be cleared when switched to QT");

                // 第 3 行：居中对齐（AC）与右对齐（AR）互斥，且严禁 SPAN_PARAGRAPH
                bodyEdit.setSelection(40);
                assertTrue("Default alignment must be left", btnAlignLeft.isSelected());
                btnAlignCenter.performClick();
                assertTrue(btnAlignCenter.isSelected());
                assertFalse(btnAlignLeft.isSelected());
                assertFalse(btnAlignRight.isSelected());
                RichTextSpanHelper.RichAlignCenterSpan[] centerSpans = bodyEdit.getText().getSpans(
                        36, 48, RichTextSpanHelper.RichAlignCenterSpan.class);
                assertEquals(1, centerSpans.length);
                assertEquals(android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                        bodyEdit.getText().getSpanFlags(centerSpans[0])
                                & android.text.Spanned.SPAN_POINT_MARK_MASK);

                btnAlignRight.performClick();
                assertTrue(btnAlignRight.isSelected());
                assertFalse(btnAlignCenter.isSelected());
                assertRichSpanCoverage(bodyEdit.getText(), 36, 48,
                        RichTextSpanHelper.RichAlignCenterSpan.class, false,
                        "AC must be removed when AR is enabled");
                assertRichSpanCoverage(bodyEdit.getText(), 36, 48,
                        RichTextSpanHelper.RichAlignRightSpan.class, true,
                        "AR must cover third line");

                // 序列化与回放校验
                String json = RichTextSpanHelper.serializeSpans(bodyEdit.getText());
                assertTrue("Serialized JSON must contain H3", json.contains("\"H3\""));
                assertTrue("Serialized JSON must contain QT", json.contains("\"QT\""));
                assertTrue("Serialized JSON must contain AR", json.contains("\"AR\""));

                android.text.SpannableStringBuilder replay =
                        new android.text.SpannableStringBuilder(bodyEdit.getText().toString());
                RichTextSpanHelper.applySpans(replay, json);
                assertTrue(RichTextSpanHelper.hasStyleAt(replay, 2, RichTextSpanHelper.TYPE_SMALL_HEADING));
                assertTrue(RichTextSpanHelper.hasStyleAt(replay, 22, RichTextSpanHelper.TYPE_QUOTE));
                assertTrue(RichTextSpanHelper.hasStyleAt(replay, 40, RichTextSpanHelper.TYPE_ALIGN_RIGHT));

                // 点击左对齐清除 AR，再验证撤销/重做可还原
                btnAlignLeft.performClick();
                assertTrue(btnAlignLeft.isSelected());
                assertFalse(btnAlignRight.isSelected());
                btnUndo.performClick();
                assertTrue("Undo must restore AR",
                        RichTextSpanHelper.hasStyleAt(bodyEdit.getText(), 40,
                                RichTextSpanHelper.TYPE_ALIGN_RIGHT));
                btnRedo.performClick();
                assertFalse("Redo must re-apply left align",
                        RichTextSpanHelper.hasStyleAt(bodyEdit.getText(), 40,
                                RichTextSpanHelper.TYPE_ALIGN_RIGHT));

                // 清除格式与恢复正文
                bodyEdit.setSelection(22);
                btnClear.performClick();
                assertFalse("Clear formatting must strip QT", btnQuote.isSelected());
                assertTrue("Body tab must select after clearing QT", btnBody.isSelected());
            }
        });
        getInstrumentation().waitForIdleSync();
    }

    /**
     * 验证光标正上方锚定 [ / ] 斜杠快捷菜单：含完整 12 项、不打开底部格式面板、点击即生效并自动收起。
     */
    public void testCursorAnchoredSlashMenuItemsAndActions() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.requestFocus();
                bodyEdit.setText("First line\nSecond line for slash menu");
                bodyEdit.setSelection(15);

                activity.showParagraphPopup();
                assertTrue("Slash popup must be showing", activity.isParagraphPopupShowing());
                assertEquals("Slash popup must not open bottom format panel",
                        NoteEditor.BottomPanelMode.NONE, activity.getActivePanelMode());

                View popupRoot = activity.getParagraphPopupContentView();
                assertNotNull(popupRoot);
                android.view.ViewGroup scroll = (android.view.ViewGroup) ((android.view.ViewGroup) popupRoot).getChildAt(0);
                android.view.ViewGroup list = (android.view.ViewGroup) scroll.getChildAt(0);
                assertEquals("Slash popup must contain 12 OPPO menu items", 12, list.getChildCount());

                // 点击第 3 项（H3 小标题）-> 立即生效并自动收起
                list.getChildAt(2).performClick();
                assertFalse("Slash popup must dismiss after item click", activity.isParagraphPopupShowing());
                assertTrue("Clicking H3 row must apply H3 span",
                        RichTextSpanHelper.isBlockStyleOnLine(
                                bodyEdit.getText(), 11, 37, RichTextSpanHelper.TYPE_SMALL_HEADING));

                // 再次弹出点击第 5 项（注释 QT）
                activity.showParagraphPopup();
                assertTrue(activity.isParagraphPopupShowing());
                View popupRoot2 = activity.getParagraphPopupContentView();
                android.view.ViewGroup list2 = (android.view.ViewGroup)
                        ((android.view.ViewGroup) ((android.view.ViewGroup) popupRoot2).getChildAt(0)).getChildAt(0);
                list2.getChildAt(4).performClick();
                assertFalse(activity.isParagraphPopupShowing());
                assertTrue("Clicking quote row must apply QT span",
                        RichTextSpanHelper.isBlockStyleOnLine(
                                bodyEdit.getText(), 11, 37, RichTextSpanHelper.TYPE_QUOTE));

                // 再次弹出点击第 10 项（居中对齐 AC）
                activity.showParagraphPopup();
                View popupRoot3 = activity.getParagraphPopupContentView();
                android.view.ViewGroup list3 = (android.view.ViewGroup)
                        ((android.view.ViewGroup) ((android.view.ViewGroup) popupRoot3).getChildAt(0)).getChildAt(0);
                list3.getChildAt(9).performClick();
                assertFalse(activity.isParagraphPopupShowing());
                assertTrue("Clicking center align row must apply AC span",
                        RichTextSpanHelper.isBlockStyleOnLine(
                                bodyEdit.getText(), 11, 37, RichTextSpanHelper.TYPE_ALIGN_CENTER));

                // 再次弹出后切二级面板 -> 斜杠菜单自动收起
                activity.showParagraphPopup();
                assertTrue(activity.isParagraphPopupShowing());
                activity.openSecondaryPanel(NoteEditor.BottomPanelMode.FORMAT);
                assertFalse("Opening secondary panel must dismiss slash popup",
                        activity.isParagraphPopupShowing());
            }
        });
        getInstrumentation().waitForIdleSync();
    }

    /**
     * 验证编辑区三种信纸底纹（无纹 / 横线 / 点阵）切换与 SharedPreferences 持久化。
     */
    public void testPaperPatternSelectionAndPersistence() throws Throwable {
        Context targetCtx = getInstrumentation().getTargetContext();
        PaperPatternHelper.setPaperPattern(targetCtx, PaperPatternHelper.PATTERN_PLAIN);

        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final NoteEditor.LinedEditText linedEdit =
                (NoteEditor.LinedEditText) activity.findViewById(R.id.note);
        final View btnPlain = activity.findViewById(R.id.btn_pattern_plain);
        final View btnLined = activity.findViewById(R.id.btn_pattern_lined);
        final View btnDots = activity.findViewById(R.id.btn_pattern_dots);
        assertNotNull(linedEdit);
        assertNotNull(btnPlain);
        assertNotNull(btnLined);
        assertNotNull(btnDots);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                assertEquals(PaperPatternHelper.PATTERN_PLAIN, linedEdit.getPaperPattern());
                assertTrue(btnPlain.isSelected());

                btnLined.performClick();
                assertEquals(PaperPatternHelper.PATTERN_LINED, linedEdit.getPaperPattern());
                assertEquals(PaperPatternHelper.PATTERN_LINED,
                        PaperPatternHelper.getPaperPattern(activity));
                assertTrue(btnLined.isSelected());
                assertFalse(btnPlain.isSelected());

                btnDots.performClick();
                assertEquals(PaperPatternHelper.PATTERN_DOTS, linedEdit.getPaperPattern());
                assertEquals(PaperPatternHelper.PATTERN_DOTS,
                        PaperPatternHelper.getPaperPattern(activity));
                assertTrue(btnDots.isSelected());
                assertFalse(btnLined.isSelected());

                // 恢复默认无纹以免污染后续测试状态
                btnPlain.performClick();
                assertEquals(PaperPatternHelper.PATTERN_PLAIN,
                        PaperPatternHelper.getPaperPattern(activity));
            }
        });
        getInstrumentation().waitForIdleSync();
    }

    /**
     * 校验 Issue #3 回归场景：
     * 打开格式面板时保持正文 {@code showSoftInputOnFocus == false}，点击或移动选区至不同格式段落时面板常驻
     * 且标题/行内/列表/对齐按钮实时跟随；聚焦标题框时隔离并复位格式按钮；关闭面板后恢复 {@code true}。
     */
    public void testFormatPanelCursorTrackingAndTitleFocusIsolation() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText titleEdit = (EditText) activity.findViewById(R.id.note_title);
        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final View btnDockFormat = activity.findViewById(R.id.btn_dock_format);
        final View btnPanelClose = activity.findViewById(R.id.btn_editor_panel_close);

        final TextView btnHeading = (TextView) activity.findViewById(R.id.btn_format_heading);
        final TextView btnSubheading = (TextView) activity.findViewById(R.id.btn_format_subheading);
        final TextView btnH3 = (TextView) activity.findViewById(R.id.btn_format_h3);
        final TextView btnBody = (TextView) activity.findViewById(R.id.btn_format_body);
        final TextView btnQuote = (TextView) activity.findViewById(R.id.btn_format_quote);
        final TextView btnBold = (TextView) activity.findViewById(R.id.btn_format_bold);
        final TextView btnItalic = (TextView) activity.findViewById(R.id.btn_format_italic);
        final TextView btnUnderline = (TextView) activity.findViewById(R.id.btn_format_underline);
        final TextView btnStrike = (TextView) activity.findViewById(R.id.btn_format_strike);
        final TextView btnHighlight = (TextView) activity.findViewById(R.id.btn_format_highlight);
        final TextView btnBullet = (TextView) activity.findViewById(R.id.btn_format_bullet);
        final TextView btnNumber = (TextView) activity.findViewById(R.id.btn_format_number);
        final TextView btnAlignLeft = (TextView) activity.findViewById(R.id.btn_align_left);
        final TextView btnAlignCenter = (TextView) activity.findViewById(R.id.btn_align_center);
        final TextView btnAlignRight = (TextView) activity.findViewById(R.id.btn_align_right);
        final TextView btnTodoToggle = (TextView) activity.findViewById(R.id.btn_todo_toggle);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                String line1 = "Heading One";
                String line2 = "\u2022 Bullet Two";
                String line3 = "Highlight Three";
                String line4 = "Multi H1 A\nMulti H1 B";
                String fullText = line1 + "\n" + line2 + "\n" + line3 + "\n" + line4;
                bodyEdit.setText(fullText);

                Editable editable = bodyEdit.getText();
                RichTextSpanHelper.toggleBlockStyle(editable, 0, line1.length(), RichTextSpanHelper.TYPE_HEADING);
                RichTextSpanHelper.toggleInlineStyle(editable, 0, line1.length(), RichTextSpanHelper.TYPE_BOLD);
                RichTextSpanHelper.toggleAlignStyle(editable, 0, line1.length(), RichTextSpanHelper.TYPE_ALIGN_CENTER);

                int line2Start = line1.length() + 1;
                int line3Start = line2Start + line2.length() + 1;
                int line3End = line3Start + line3.length();
                RichTextSpanHelper.toggleInlineStyle(editable, line3Start, line3End, RichTextSpanHelper.TYPE_HIGHLIGHT);
                RichTextSpanHelper.toggleInlineStyle(editable, line3Start, line3End, RichTextSpanHelper.TYPE_ITALIC);

                int line4Start = line3End + 1;
                RichTextSpanHelper.toggleBlockStyle(editable, line4Start, fullText.length(), RichTextSpanHelper.TYPE_HEADING);

                // 1. 打开格式面板：正文应抑制弹键盘并允许光标自由点选同步
                bodyEdit.requestFocus();
                bodyEdit.setSelection(3);
                btnDockFormat.performClick();
                assertEquals(NoteEditor.BottomPanelMode.FORMAT, activity.getActivePanelMode());
                assertFalse(bodyEdit.getShowSoftInputOnFocus());

                // 点选第 1 行：H1 + B + 居中
                bodyEdit.performClick();
                assertEquals(NoteEditor.BottomPanelMode.FORMAT, activity.getActivePanelMode());
                assertTrue(btnHeading.isSelected());
                assertTrue(btnBold.isSelected());
                assertTrue(btnAlignCenter.isSelected());
                assertFalse(btnBody.isSelected());
                assertFalse(btnBullet.isSelected());

                // 2. 移动光标至第 2 行项目符号正文
                bodyEdit.setSelection(line2Start + 4);
                bodyEdit.performClick();
                assertEquals(NoteEditor.BottomPanelMode.FORMAT, activity.getActivePanelMode());
                assertTrue(btnBullet.isSelected());
                assertTrue(btnBody.isSelected());
                assertTrue(btnAlignLeft.isSelected());
                assertFalse(btnHeading.isSelected());
                assertFalse(btnBold.isSelected());

                // 3. 移动光标至第 3 行高亮斜体正文
                bodyEdit.setSelection(line3Start + 4);
                assertTrue(btnHighlight.isSelected());
                assertTrue(btnItalic.isSelected());
                assertFalse(btnBullet.isSelected());

                // 4. 跨第 4/5 行选区（包含 \n）：H1 仍需识别为激活
                bodyEdit.setSelection(line4Start + 2, fullText.length() - 2);
                assertTrue(btnHeading.isSelected());

                // 5. 聚焦标题输入框：所有正文格式/列表/对齐按钮必须统一复位
                titleEdit.requestFocus();
                TextView[] allFormatBtns = new TextView[] {
                        btnHeading, btnSubheading, btnH3, btnBody, btnQuote,
                        btnBold, btnItalic, btnUnderline, btnStrike, btnHighlight,
                        btnBullet, btnNumber, btnAlignLeft, btnAlignCenter, btnAlignRight, btnTodoToggle
                };
                for (TextView btn : allFormatBtns) {
                    assertFalse("标题聚焦时格式按钮应复位未选中: " + btn.getId(), btn.isSelected());
                }

                // 6. 关闭格式面板后必须严格恢复 showSoftInputOnFocus == true
                btnPanelClose.performClick();
                assertEquals(NoteEditor.BottomPanelMode.NONE, activity.getActivePanelMode());
                assertTrue(bodyEdit.getShowSoftInputOnFocus());
            }
        });
        getInstrumentation().waitForIdleSync();
    }

    /**
     * 校验高亮按钮默认无静态底色 Span，且 {@link CategoryPickerDialog}
     * 无残留装饰 Emoji 并具有完整的 {@code + 添加分类} 水平内边距。
     */
    public void testHighlightButtonAndCategoryPickerDialogPaperStyle() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final TextView btnHighlight = (TextView) activity.findViewById(R.id.btn_format_highlight);
        final TextView categoryChip = (TextView) activity.findViewById(R.id.btn_category_chip);
        assertNotNull(btnHighlight);
        assertNotNull(categoryChip);

        // 1. 高亮按钮默认文本不得带有静态 BackgroundColorSpan
        CharSequence highlightText = btnHighlight.getText();
        if (highlightText instanceof Spanned) {
            BackgroundColorSpan[] spans = ((Spanned) highlightText).getSpans(
                    0, highlightText.length(), BackgroundColorSpan.class);
            assertEquals(0, spans.length);
        }

        // 2. 预设分类列表不含任何 Emoji
        List<String> presets = CategoryPickerDialog.getPresetCategories(activity);
        assertFalse(presets.isEmpty());
        for (String preset : presets) {
            assertFalse("预设分类不应包含 Emoji: " + preset, containsDecorativeEmoji(preset));
        }

        // 3. 弹出“选择分类”弹窗，校验视图树中无 Emoji 且“+ 添加分类”胶囊左右 padding > 0
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                categoryChip.performClick();
            }
        });
        getInstrumentation().waitForIdleSync();

        if (Build.VERSION.SDK_INT >= 29) {
            runTestOnUiThread(new Runnable() {
                @Override
                public void run() {
                    List<View> windowViews = WindowInspector.getGlobalWindowViews();
                    String dialogTitle = activity.getString(R.string.dialog_category_picker_title);
                    String addActionText = activity.getString(R.string.dialog_category_add_action);
                    String cancelText = activity.getString(R.string.dialog_delete_cancel);

                    View pickerRoot = null;
                    for (int i = windowViews.size() - 1; i >= 0; i--) {
                        View root = windowViews.get(i);
                        List<TextView> tvs = collectTextViews(root);
                        for (TextView tv : tvs) {
                            if (dialogTitle.equals(tv.getText().toString())) {
                                pickerRoot = root;
                                break;
                            }
                        }
                        if (pickerRoot != null) {
                            break;
                        }
                    }
                    assertNotNull("应能找到当前显示的 CategoryPickerDialog 窗口", pickerRoot);

                    TextView addCategoryBtn = null;
                    TextView cancelBtn = null;
                    List<TextView> dialogTextViews = collectTextViews(pickerRoot);
                    for (TextView tv : dialogTextViews) {
                        String text = tv.getText().toString();
                        assertFalse("CategoryPickerDialog 不应包含任何 Emoji: " + text,
                                containsDecorativeEmoji(text));
                        if (addActionText.equals(text)) {
                            addCategoryBtn = tv;
                        } else if (cancelText.equals(text)) {
                            cancelBtn = tv;
                        }
                    }

                    assertNotNull("应找到 + 添加分类 按钮", addCategoryBtn);
                    assertTrue("+ 添加分类 按钮左内边距必须 > 0", addCategoryBtn.getPaddingLeft() > 0);
                    assertTrue("+ 添加分类 按钮右内边距必须 > 0", addCategoryBtn.getPaddingRight() > 0);
                    assertTrue("+ 添加分类 按钮宽度应大于水平内边距之和",
                            addCategoryBtn.getWidth() > addCategoryBtn.getPaddingLeft() + addCategoryBtn.getPaddingRight());

                    if (cancelBtn != null) {
                        cancelBtn.performClick();
                    }
                }
            });
            getInstrumentation().waitForIdleSync();
        }
    }

    private static List<TextView> collectTextViews(View root) {
        List<TextView> result = new ArrayList<TextView>();
        if (root instanceof TextView) {
            result.add((TextView) root);
        } else if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(collectTextViews(group.getChildAt(i)));
            }
        }
        return result;
    }

    private static boolean containsDecorativeEmoji(String text) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isSurrogate(c)) {
                return true;
            }
            if (c >= '\u2600' && c <= '\u27BF' && c != '\u2610' && c != '\u2611') {
                return true;
            }
        }
        return false;
    }
}
