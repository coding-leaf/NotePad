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
import android.database.Cursor;
import android.test.ActivityInstrumentationTestCase2;
import com.example.android.notepad.NotesList;

/**
 * Make sure that the main launcher activity opens up properly, which will be
 * verified by {@link #testActivityTestCaseSetUpProperly}.
 */
public class NotePadActivityTest extends ActivityInstrumentationTestCase2<NotesList> {

    /**
     * Creates an {@link ActivityInstrumentationTestCase2} for the {@link NotesList} activity.
     */
    public NotePadActivityTest() {
        super(NotesList.class);
    }

    /**
     * Verifies that the activity under test can be launched.
     */
    public void testActivityTestCaseSetUpProperly() {
        NotesList activity = getActivity();
        assertNotNull("activity should be launched successfully", activity);
        assertNotNull("list adapter should not be null", activity.getListAdapter());
    }

    /**
     * Verifies that performQuery filters correctly by title or content.
     */
    public void testSearchFilteringByTitleAndContent() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        // Clean existing test notes
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        // Insert test note 1: unique title
        ContentValues v1 = new ContentValues();
        v1.put(NotePad.Notes.COLUMN_NAME_TITLE, "UniqueAlphaTitle");
        v1.put(NotePad.Notes.COLUMN_NAME_NOTE, "Common note body");
        resolver.insert(NotePad.Notes.CONTENT_URI, v1);

        // Insert test note 2: unique content
        ContentValues v2 = new ContentValues();
        v2.put(NotePad.Notes.COLUMN_NAME_TITLE, "Common Title");
        v2.put(NotePad.Notes.COLUMN_NAME_NOTE, "UniqueBetaContent");
        resolver.insert(NotePad.Notes.CONTENT_URI, v2);

        // Test 1: Query by title match
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.performQuery("Alpha");
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());
        Cursor c1 = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("UniqueAlphaTitle", c1.getString(c1.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));

        // Test 2: Query by content match
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.performQuery("Beta");
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());
        Cursor c2 = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("Common Title", c2.getString(c2.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));

        // Test 3: Query unmatched keyword
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.performQuery("NonExistentKeywordXYZ");
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(0, activity.getListAdapter().getCount());

        // Test 4: Query empty keyword restores all notes
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.performQuery("");
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(2, activity.getListAdapter().getCount());
    }
}
