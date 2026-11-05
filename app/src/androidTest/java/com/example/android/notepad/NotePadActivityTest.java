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
import android.view.MenuItem;
import android.view.View;
import android.widget.ListView;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Verifies NotesList launcher activity and modern UI behaviors.
 */
public class NotePadActivityTest extends ActivityInstrumentationTestCase2<NotesList> {

    public NotePadActivityTest() {
        super(NotesList.class);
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
     * Verifies that the activity under test can be launched and adapter is configured.
     */
    public void testActivityTestCaseSetUpProperly() {
        NotesList activity = getActivity();
        assertNotNull("activity should be launched successfully", activity);
        assertNotNull("list adapter should not be null", activity.getListAdapter());
    }

    /**
     * Verifies that the floating action button (FAB) is present and visible.
     */
    public void testFabButtonPresenceAndVisibility() {
        NotesList activity = getActivity();
        View fab = activity.findViewById(R.id.fab_add);
        assertNotNull("FAB should exist in the layout", fab);
        assertEquals("FAB should be visible", View.VISIBLE, fab.getVisibility());
    }

    /**
     * Verifies that the empty state view is visible when no notes exist.
     */
    public void testEmptyStateVisibilityWhenNoNotes() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        // Remove all notes
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.performQuery(null);
            }
        });
        getInstrumentation().waitForIdleSync();

        View emptyView = activity.findViewById(android.R.id.empty);
        assertNotNull("Empty view should be present", emptyView);
        assertEquals("List should have 0 items", 0, activity.getListAdapter().getCount());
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

    /**
     * Verifies that deleting a note directly deletes it from provider and list.
     */
    public void testDeleteNoteById() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues v = new ContentValues();
        v.put(NotePad.Notes.COLUMN_NAME_TITLE, "NoteToDelete");
        v.put(NotePad.Notes.COLUMN_NAME_NOTE, "Delete body");
        android.net.Uri uri = resolver.insert(NotePad.Notes.CONTENT_URI, v);
        assertNotNull(uri);
        final long noteId = android.content.ContentUris.parseId(uri);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.performQuery(null);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.deleteNoteById(noteId);
            }
        });
        getInstrumentation().waitForIdleSync();

        assertEquals("Note count should be 0 after delete", 0, activity.getListAdapter().getCount());
    }

    /**
     * Verifies that switching sort options correctly reorders results.
     */
    public void testSortOptions() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        long now = System.currentTimeMillis();

        ContentValues vA = new ContentValues();
        vA.put(NotePad.Notes.COLUMN_NAME_TITLE, "Apple");
        vA.put(NotePad.Notes.COLUMN_NAME_NOTE, "First");
        vA.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, now - 10000);
        vA.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now - 5000);
        resolver.insert(NotePad.Notes.CONTENT_URI, vA);

        ContentValues vZ = new ContentValues();
        vZ.put(NotePad.Notes.COLUMN_NAME_TITLE, "Zebra");
        vZ.put(NotePad.Notes.COLUMN_NAME_NOTE, "Second");
        vZ.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, now - 5000);
        vZ.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now - 10000);
        resolver.insert(NotePad.Notes.CONTENT_URI, vZ);

        // Sort by Title (Apple should be first)
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_sort_title));
            }
        });
        getInstrumentation().waitForIdleSync();
        Cursor c = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("Apple", c.getString(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));

        // Sort by Created date DESC (Zebra should be first since created now - 5000 > now - 10000)
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_sort_created));
            }
        });
        getInstrumentation().waitForIdleSync();
        c = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("Zebra", c.getString(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));

        // Sort by Modified date DESC (Apple should be first since modified now - 5000 > now - 10000)
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_sort_modified));
            }
        });
        getInstrumentation().waitForIdleSync();
        c = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("Apple", c.getString(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));
    }

    /**
     * Verifies that the card right-side Edit button and the list item row are both clickable
     * and do not block each other.
     */
    public void testCardRightSideEditActionAndItemClick() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues v = new ContentValues();
        v.put(NotePad.Notes.COLUMN_NAME_TITLE, "CardClickNote");
        v.put(NotePad.Notes.COLUMN_NAME_NOTE, "Card test note body");
        android.net.Uri uri = resolver.insert(NotePad.Notes.CONTENT_URI, v);
        assertNotNull(uri);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.performQuery(null);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());

        final ListView listView = activity.getListView();
        // Wait for views to layout
        getInstrumentation().waitForIdleSync();

        View firstItem = listView.getChildAt(0);
        if (firstItem == null) {
            // In case not yet laid out, request layout
            runTestOnUiThread(new Runnable() {
                @Override
                public void run() {
                    listView.requestLayout();
                }
            });
            getInstrumentation().waitForIdleSync();
            firstItem = listView.getChildAt(0);
        }
        assertNotNull("First list item view should be laid out", firstItem);

        View btnEdit = firstItem.findViewById(R.id.btn_item_edit);
        View btnDelete = firstItem.findViewById(R.id.btn_item_delete);
        assertNotNull("btn_item_edit should exist", btnEdit);
        assertNotNull("btn_item_delete should exist", btnDelete);

        // Verify focusability flags do not steal row click
        assertFalse("btn_item_edit focusable must be false", btnEdit.isFocusable());
        assertFalse("btn_item_delete focusable must be false", btnDelete.isFocusable());

        // Verify clicking btn_item_edit launches NoteEditor
        android.app.Instrumentation.ActivityMonitor monitor =
                getInstrumentation().addMonitor(NoteEditor.class.getName(), null, false);

        final View editButton = btnEdit;
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                editButton.performClick();
            }
        });

        android.app.Activity launched = getInstrumentation().waitForMonitorWithTimeout(monitor, 5000);
        assertNotNull("Clicking edit button must launch NoteEditor", launched);
        launched.finish();
    }
}
