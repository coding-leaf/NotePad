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
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.test.ActivityInstrumentationTestCase2;
import android.view.MenuItem;
import android.widget.EditText;
import android.widget.TextView;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Verifies NoteEditor lifecycle and modern UI behavior: title + body co-editing,
 * paper background persistence, and empty note discard.
 */
public class NoteEditorTest extends ActivityInstrumentationTestCase2<NoteEditor> {

    public NoteEditorTest() {
        super(NoteEditor.class);
    }

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        // Clean provider BEFORE starting activity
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

        // Finish activity without typing and without explicit save
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.finish();
                getInstrumentation().callActivityOnPause(activity);
            }
        });
        getInstrumentation().waitForIdleSync();

        // Check provider: empty note should have been deleted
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

        // Explicitly trigger menu_save
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_save));
                getInstrumentation().callActivityOnPause(activity);
            }
        });
        getInstrumentation().waitForIdleSync();

        // Check provider: note should NOT be deleted and title should be non-empty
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

        // Verify live metadata char count
        assertTrue(metaText.getText().toString().contains("22"));

        // Trigger onPause to commit changes
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                getInstrumentation().callActivityOnPause(activity);
            }
        });
        getInstrumentation().waitForIdleSync();

        // Verify provider contains both custom title and body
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
     * Verifies that paper background color switching is persisted in SharedPreferences.
     */
    public void testPaperBackgroundColorPersistence() throws Throwable {
        Intent insertIntent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI);
        setActivityIntent(insertIntent);

        final NoteEditor activity = getActivity();
        assertNotNull(activity);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setPaperColor(NoteEditor.COLOR_PAPER_WARM, true);
            }
        });
        getInstrumentation().waitForIdleSync();

        SharedPreferences prefs = activity.getSharedPreferences(NoteEditor.PREFS_NAME, Context.MODE_PRIVATE);
        int savedColor = prefs.getInt(NoteEditor.PREF_KEY_BG_COLOR, -1);
        assertEquals(NoteEditor.COLOR_PAPER_WARM, savedColor);

        // Switch to eye care green
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setPaperColor(NoteEditor.COLOR_PAPER_GREEN, true);
            }
        });
        getInstrumentation().waitForIdleSync();

        savedColor = prefs.getInt(NoteEditor.PREF_KEY_BG_COLOR, -1);
        assertEquals(NoteEditor.COLOR_PAPER_GREEN, savedColor);
    }

    /**
     * Verifies that reverting changes restores both original title and body.
     */
    public void testRevertTitleAndBody() throws Throwable {
        ContentResolver resolver = getInstrumentation().getTargetContext().getContentResolver();
        android.content.ContentValues values = new android.content.ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_TITLE, "OriginalTitle");
        values.put(NotePad.Notes.COLUMN_NAME_NOTE, "OriginalBody");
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

        // Modify both fields
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                titleEdit.setText("ChangedTitle");
                bodyEdit.setText("ChangedBody");
            }
        });
        getInstrumentation().waitForIdleSync();

        // Trigger revert
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_revert));
            }
        });
        getInstrumentation().waitForIdleSync();

        // Verify provider retained original title and body
        Cursor cursor = resolver.query(noteUri, null, null, null, null);
        assertNotNull(cursor);
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals("OriginalTitle",
                    cursor.getString(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));
            assertEquals("OriginalBody",
                    cursor.getString(cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_NOTE)));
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
                // Trigger home Up button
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
}
