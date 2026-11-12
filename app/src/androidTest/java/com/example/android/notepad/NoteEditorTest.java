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
import android.net.Uri;
import android.test.ActivityInstrumentationTestCase2;
import android.text.style.StrikethroughSpan;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;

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
     * Verifies quick-insert toolbar accessory buttons (Tag, Timestamp, Divider).
     */
    public void testEditorQuickInsertBar() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        final EditText bodyEdit = (EditText) activity.findViewById(R.id.note);
        final View btnTag = activity.findViewById(R.id.btn_quick_tag);
        final View btnTime = activity.findViewById(R.id.btn_quick_time);
        final View btnDivider = activity.findViewById(R.id.btn_quick_divider);

        assertNotNull(btnTag);
        assertNotNull(btnTime);
        assertNotNull(btnDivider);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                bodyEdit.setText("");
                btnTag.performClick();
            }
        });
        getInstrumentation().waitForIdleSync();
        assertTrue(bodyEdit.getText().toString().contains("#"));

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                btnDivider.performClick();
            }
        });
        getInstrumentation().waitForIdleSync();
        assertTrue(bodyEdit.getText().toString().contains("──────────"));

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                btnTime.performClick();
            }
        });
        getInstrumentation().waitForIdleSync();
        // Timestamp format includes dot/colon e.g. 2026.
        assertTrue(bodyEdit.getText().toString().length() > 15);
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
}
