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
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.test.ActivityInstrumentationTestCase2;
import android.widget.EditText;

/**
 * Verifies TitleEditor updates note title and modification timestamp.
 */
public class TitleEditorTest extends ActivityInstrumentationTestCase2<TitleEditor> {

    private Uri mNoteUri;
    private static final long INITIAL_MODIFIED = 1000000L;

    public TitleEditorTest() {
        super(TitleEditor.class);
    }

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        ContentResolver resolver = getInstrumentation().getTargetContext().getContentResolver();
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_TITLE, "Original Title");
        values.put(NotePad.Notes.COLUMN_NAME_NOTE, "Sample content");
        values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, INITIAL_MODIFIED);
        mNoteUri = resolver.insert(NotePad.Notes.CONTENT_URI, values);

        Intent intent = new Intent("com.android.notepad.action.EDIT_TITLE", mNoteUri);
        setActivityIntent(intent);
    }

    public void testTitleEditorUpdatesModificationDate() throws Throwable {
        final TitleEditor activity = getActivity();
        assertNotNull(activity);

        final EditText titleText = (EditText) activity.findViewById(R.id.title);
        assertNotNull(titleText);

        final long beforeUpdate = System.currentTimeMillis();

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                titleText.setText("Updated Title From Test");
                getInstrumentation().callActivityOnPause(activity);
            }
        });
        getInstrumentation().waitForIdleSync();

        ContentResolver resolver = activity.getContentResolver();
        Cursor cursor = resolver.query(mNoteUri, new String[]{
                NotePad.Notes.COLUMN_NAME_TITLE,
                NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE
        }, null, null, null);
        assertNotNull(cursor);
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals("Updated Title From Test", cursor.getString(0));
            long modified = cursor.getLong(1);
            assertTrue("Modification date should be updated to current time", modified >= beforeUpdate);
        } finally {
            cursor.close();
        }
    }
}
