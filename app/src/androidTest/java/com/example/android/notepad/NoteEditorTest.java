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
import android.content.Intent;
import android.database.Cursor;
import android.test.ActivityInstrumentationTestCase2;
import android.view.MenuItem;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Verifies NoteEditor lifecycle behavior: explicit save vs discard on empty notes.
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
}
