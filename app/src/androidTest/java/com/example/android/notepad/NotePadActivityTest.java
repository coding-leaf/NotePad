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
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.test.ActivityInstrumentationTestCase2;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.PopupWindow;
import android.widget.TextView;

import com.example.android.notepad.util.CardColorHelper;
import com.example.android.notepad.util.SearchHighlightHelper;
import com.example.android.notepad.widget.NotebookHubDialog;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Verifies NotesList launcher activity and organizer workflow UI behaviors:
 * horizontal category capsule bar, pin priority & section header, per-note color cards,
 * todo progress badges, search keyword highlighting, and local JSON backup/restore.
 */
public class NotePadActivityTest extends ActivityInstrumentationTestCase2<NotesList> {

    public NotePadActivityTest() {
        super(NotesList.class);
    }

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        getInstrumentation().getTargetContext()
                .getSharedPreferences(NotebookHubDialog.PREFS_NOTEBOOKS, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit();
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
        assertNotNull("category filter bar should exist",
                activity.findViewById(R.id.category_filter_bar));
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

        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues v1 = new ContentValues();
        v1.put(NotePad.Notes.COLUMN_NAME_TITLE, "UniqueAlphaTitle");
        v1.put(NotePad.Notes.COLUMN_NAME_NOTE, "Common note body");
        resolver.insert(NotePad.Notes.CONTENT_URI, v1);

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
     * Verifies that switching sort options (including color sort) and pinned priority correctly reorders results.
     */
    public void testSortOptionsAndPinPriority() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        long now = System.currentTimeMillis();

        ContentValues vA = new ContentValues();
        vA.put(NotePad.Notes.COLUMN_NAME_TITLE, "Apple");
        vA.put(NotePad.Notes.COLUMN_NAME_NOTE, "First");
        vA.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, now - 10000);
        vA.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now - 5000);
        vA.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_DEFAULT_WHITE); // -1
        resolver.insert(NotePad.Notes.CONTENT_URI, vA);

        ContentValues vZ = new ContentValues();
        vZ.put(NotePad.Notes.COLUMN_NAME_TITLE, "Zebra");
        vZ.put(NotePad.Notes.COLUMN_NAME_NOTE, "Second");
        vZ.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, now - 5000);
        vZ.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now - 10000);
        vZ.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_EYE_GREEN); // negative < -1
        android.net.Uri zUri = resolver.insert(NotePad.Notes.CONTENT_URI, vZ);
        final long zebraId = android.content.ContentUris.parseId(zUri);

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

        // Sort by Color (COLOR_EYE_GREEN < COLOR_DEFAULT_WHITE in signed 32-bit int, so Zebra is first)
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_sort_color));
            }
        });
        getInstrumentation().waitForIdleSync();
        c = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("Zebra", c.getString(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));

        // Sort by Modified date DESC (Apple is newer, so Apple is first)
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_sort_modified));
            }
        });
        getInstrumentation().waitForIdleSync();
        c = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("Apple", c.getString(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));

        // Pin Zebra -> Zebra must jump to the top even when sorted by Modified date DESC
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.toggleNotePin(zebraId, true);
            }
        });
        getInstrumentation().waitForIdleSync();
        c = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("Zebra", c.getString(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));
    }

    /**
     * Verifies that the card right-side Pin button (@+id/btn_item_pin), todo progress badge
     * (@+id/text_todo_badge), category badge, and pinned section header render properly,
     * and clicking the card item row launches NoteEditor.
     */
    public void testCardItemViewsTodoBadgeAndPinButton() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues v = new ContentValues();
        v.put(NotePad.Notes.COLUMN_NAME_TITLE, "CardClickNote");
        v.put(NotePad.Notes.COLUMN_NAME_NOTE, "\u2611 Finish report\n\u2610 Review slides");
        v.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "Work");
        v.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_WARM_YELLOW);
        v.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 1);
        android.net.Uri uri = resolver.insert(NotePad.Notes.CONTENT_URI, v);
        assertNotNull(uri);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.refreshCategoryFilterBar();
                activity.performQuery(null);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());

        final ListView listView = activity.getListView();
        getInstrumentation().waitForIdleSync();

        View firstItem = listView.getChildAt(0);
        if (firstItem == null) {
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

        // Pinned section header must be visible and equal to pinned_section_header
        TextView headerView = (TextView) firstItem.findViewById(R.id.text_month_header);
        assertNotNull(headerView);
        assertEquals(View.VISIBLE, headerView.getVisibility());
        assertEquals(activity.getString(R.string.pinned_section_header),
                headerView.getText().toString());

        // Right-side Pin button must exist and not steal focus
        View btnPin = firstItem.findViewById(R.id.btn_item_pin);
        assertNotNull("btn_item_pin should exist", btnPin);
        assertFalse("btn_item_pin focusable must be false", btnPin.isFocusable());

        // Category badge should be visible
        TextView badge = (TextView) firstItem.findViewById(R.id.text_category_badge);
        assertNotNull("badge should exist", badge);
        assertEquals(View.VISIBLE, badge.getVisibility());
        assertEquals("Work", badge.getText().toString());

        // Todo progress badge should be visible and show "☑ 1/2"
        TextView todoBadge = (TextView) firstItem.findViewById(R.id.text_todo_badge);
        assertNotNull("todoBadge should exist", todoBadge);
        assertEquals(View.VISIBLE, todoBadge.getVisibility());
        assertEquals("\u2611 1/2", todoBadge.getText().toString());

        // Verify clicking the list item row launches NoteEditor
        android.app.Instrumentation.ActivityMonitor monitor =
                getInstrumentation().addMonitor(NoteEditor.class.getName(), null, false);

        final View itemToClick = firstItem;
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                listView.performItemClick(itemToClick, 0, listView.getItemIdAtPosition(0));
            }
        });

        android.app.Activity launched = getInstrumentation().waitForMonitorWithTimeout(monitor, 5000);
        assertNotNull("Clicking list item must launch NoteEditor", launched);
        launched.finish();
    }

    /**
     * Verifies horizontal category capsule bar rendering and dynamic filtering.
     */
    public void testCategoryCapsuleBarAndDynamicFiltering() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues v1 = new ContentValues();
        v1.put(NotePad.Notes.COLUMN_NAME_TITLE, "NoteWork");
        v1.put(NotePad.Notes.COLUMN_NAME_NOTE, "Work body");
        v1.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "Work");
        resolver.insert(NotePad.Notes.CONTENT_URI, v1);

        ContentValues v2 = new ContentValues();
        v2.put(NotePad.Notes.COLUMN_NAME_TITLE, "NoteLife");
        v2.put(NotePad.Notes.COLUMN_NAME_NOTE, "Life body");
        v2.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "Life");
        resolver.insert(NotePad.Notes.CONTENT_URI, v2);

        ContentValues v3 = new ContentValues();
        v3.put(NotePad.Notes.COLUMN_NAME_TITLE, "NoteNone");
        v3.put(NotePad.Notes.COLUMN_NAME_NOTE, "Uncategorized body");
        v3.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "");
        resolver.insert(NotePad.Notes.CONTENT_URI, v3);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.refreshCategoryFilterBar();
                activity.performQuery(null);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(3, activity.getListAdapter().getCount());

        LinearLayout chipsContainer = (LinearLayout) activity.findViewById(R.id.category_chips_container);
        assertNotNull(chipsContainer);
        // Should contain: All Notes, Life, Work, Uncategorized -> 4 capsules
        assertEquals(4, chipsContainer.getChildCount());

        // Filter by Work
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setCategoryFilter("Work");
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());
        assertEquals("Work", activity.getCurrentCategory());

        // Filter by Uncategorized
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setCategoryFilter("");
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());

        // Reset to all
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setCategoryFilter(null);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(3, activity.getListAdapter().getCount());
    }

    /**
     * Verifies full local JSON backup and non-destructive restore workflow.
     */
    public void testLocalJsonBackupAndRestore() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues v1 = new ContentValues();
        v1.put(NotePad.Notes.COLUMN_NAME_TITLE, "BackupNote1");
        v1.put(NotePad.Notes.COLUMN_NAME_NOTE, "\u2610 Task A\n\u2611 Task B");
        v1.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "Study");
        v1.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_GEEK_BLUE);
        v1.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 1);
        resolver.insert(NotePad.Notes.CONTENT_URI, v1);

        // 1. Backup to local JSON file
        int backedUp = activity.backupNotesToFile();
        assertEquals(1, backedUp);

        // 2. Wipe database completely
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.performQuery(null);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(0, activity.getListAdapter().getCount());

        // 3. Restore from local JSON file on UI thread
        final int[] restoredHolder = new int[1];
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                restoredHolder[0] = activity.restoreNotesFromFile();
            }
        });
        getInstrumentation().waitForIdleSync();

        assertEquals(1, restoredHolder[0]);
        assertEquals(1, activity.getListAdapter().getCount());

        Cursor c = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("BackupNote1", c.getString(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));
        assertEquals("Study", c.getString(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_CATEGORY)));
        assertEquals(NotePad.Notes.COLOR_GEEK_BLUE,
                c.getInt(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_COLOR)));
        assertEquals(1, c.getInt(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_IS_PINNED)));
    }

    /**
     * Verifies search keyword highlighting logic and todo counting helper.
     */
    public void testSearchKeywordHighlightingAndTodoCounting() {
        NotesList activity = getActivity();

        assertEquals("", activity.highlightText(null, "foo").toString());
        assertEquals("Hello World", activity.highlightText("Hello World", null).toString());

        CharSequence matched = activity.highlightText("Android Platform SDK", "android");
        assertEquals("Android Platform SDK", matched.toString());
        assertTrue(matched instanceof SpannableString);
        SpannableString matchedSpannable = (SpannableString) matched;
        BackgroundColorSpan[] bgSpans = matchedSpannable.getSpans(
                0, matchedSpannable.length(), BackgroundColorSpan.class);
        ForegroundColorSpan[] fgSpans = matchedSpannable.getSpans(
                0, matchedSpannable.length(), ForegroundColorSpan.class);
        assertEquals(1, bgSpans.length);
        assertEquals(SearchHighlightHelper.HIGHLIGHT_BG_COLOR, bgSpans[0].getBackgroundColor());
        assertEquals(1, fgSpans.length);
        assertEquals(SearchHighlightHelper.HIGHLIGHT_FG_COLOR, fgSpans[0].getForegroundColor());

        int[] counts = NotesList.countTodos("Normal line\n\u2610 Todo 1\n\u2611 Todo 2\n\u2611 Todo 3");
        assertEquals(2, counts[0]);
        assertEquals(3, counts[1]);
    }

    /**
     * Verifies three-state workspace switching (Active, Archived, Trashed) and lifecycle filtering.
     */
    public void testWorkspaceSwitchingAndLifecycleFiltering() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues vActive = new ContentValues();
        vActive.put(NotePad.Notes.COLUMN_NAME_TITLE, "ActiveNote");
        vActive.put(NotePad.Notes.COLUMN_NAME_NOTE, "Active content");
        vActive.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
        resolver.insert(NotePad.Notes.CONTENT_URI, vActive);

        ContentValues vArchived = new ContentValues();
        vArchived.put(NotePad.Notes.COLUMN_NAME_TITLE, "ArchivedNote");
        vArchived.put(NotePad.Notes.COLUMN_NAME_NOTE, "Archived content");
        vArchived.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ARCHIVED);
        resolver.insert(NotePad.Notes.CONTENT_URI, vArchived);

        ContentValues vTrashed = new ContentValues();
        vTrashed.put(NotePad.Notes.COLUMN_NAME_TITLE, "TrashedNote");
        vTrashed.put(NotePad.Notes.COLUMN_NAME_NOTE, "Trashed content");
        vTrashed.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_TRASHED);
        resolver.insert(NotePad.Notes.CONTENT_URI, vTrashed);

        // 1. In Active workspace (default), only Active note is shown
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.switchWorkspace(NotesList.WORKSPACE_ACTIVE);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.fab_add).getVisibility());

        // 2. In Archived workspace, only Archived note is shown
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.switchWorkspace(NotesList.WORKSPACE_ARCHIVED);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());
        assertEquals(View.GONE, activity.findViewById(R.id.fab_add).getVisibility());
        Cursor c = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("ArchivedNote", c.getString(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));

        // 3. In Trashed workspace, only Trashed note is shown
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.switchWorkspace(NotesList.WORKSPACE_TRASHED);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());
        assertEquals(View.GONE, activity.findViewById(R.id.fab_add).getVisibility());
        c = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("TrashedNote", c.getString(c.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));

        // 4. Reset to Active workspace
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.switchWorkspace(NotesList.WORKSPACE_ACTIVE);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());
    }

    /**
     * Verifies Memora-inspired multi-select batch mode activation, item toggling, and exit.
     */
    public void testBatchModeSelectionAndActionBar() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues v1 = new ContentValues();
        v1.put(NotePad.Notes.COLUMN_NAME_TITLE, "BatchNote1");
        v1.put(NotePad.Notes.COLUMN_NAME_NOTE, "Batch content 1");
        Uri uri1 = resolver.insert(NotePad.Notes.CONTENT_URI, v1);
        final long id1 = ContentUris.parseId(uri1);

        ContentValues v2 = new ContentValues();
        v2.put(NotePad.Notes.COLUMN_NAME_TITLE, "BatchNote2");
        v2.put(NotePad.Notes.COLUMN_NAME_NOTE, "Batch content 2");
        Uri uri2 = resolver.insert(NotePad.Notes.CONTENT_URI, v2);
        final long id2 = ContentUris.parseId(uri2);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.performQuery(null);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(2, activity.getListAdapter().getCount());

        // Enter batch mode with id1
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.enterBatchMode(id1);
            }
        });
        getInstrumentation().waitForIdleSync();

        assertTrue("Activity must be in batch mode", activity.isBatchMode());
        assertTrue("id1 must be selected", activity.getSelectedIds().contains(id1));
        assertEquals(1, activity.getSelectedIds().size());

        // Toggle id2 -> both selected
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.toggleItemSelection(id2);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(2, activity.getSelectedIds().size());

        // Toggle id1 off -> only id2 selected
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.toggleItemSelection(id1);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getSelectedIds().size());
        assertTrue(activity.getSelectedIds().contains(id2));

        // Exit batch mode
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.exitBatchMode();
            }
        });
        getInstrumentation().waitForIdleSync();
        assertFalse(activity.isBatchMode());
        assertEquals(0, activity.getSelectedIds().size());
    }

    /**
     * Verifies NoteStatsHelper calendar bucketing, streaks, and todo aggregation.
     */
    public void testHeatmapStatsCalculation() {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();

        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues v1 = new ContentValues();
        v1.put(NotePad.Notes.COLUMN_NAME_TITLE, "StatsTitle");
        v1.put(NotePad.Notes.COLUMN_NAME_NOTE, "\u2611 Done\n\u2610 Pending");
        v1.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
        resolver.insert(NotePad.Notes.CONTENT_URI, v1);

        com.example.android.notepad.data.NoteStatsHelper.StatsResult stats =
                com.example.android.notepad.data.NoteStatsHelper.computeStats(resolver);

        assertNotNull(stats);
        assertEquals(1, stats.totalNotes);
        assertEquals(1, stats.activeCount);
        assertEquals(0, stats.archivedCount);
        assertEquals(0, stats.trashedCount);
        assertEquals(1, stats.todoChecked);
        assertEquals(2, stats.todoTotal);
        assertEquals(50, stats.todoRate);
        assertEquals(112, stats.cells.length);
        assertTrue(stats.totalChars > 0);
        assertEquals(1, stats.currentStreak);

        // Verify Sunday..Saturday weekday row alignment and rightmost column placement for today
        java.util.Calendar nowCal = java.util.Calendar.getInstance();
        long fixedNow = nowCal.getTimeInMillis();
        int expectedTodayRow = nowCal.get(java.util.Calendar.DAY_OF_WEEK) - 1;
        com.example.android.notepad.data.NoteStatsHelper.DayCell todayCell =
                stats.cells[com.example.android.notepad.data.NoteStatsHelper.TOTAL_DAYS - 1];
        assertEquals(15, todayCell.col);
        assertEquals(expectedTodayRow, todayCell.row);
        assertEquals(1, todayCell.count);

        // Verify created vs modified on different days credits both calendar days
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);
        long threeDaysAgo = fixedNow - (3L * 24L * 60L * 60L * 1000L);
        ContentValues vMultiDay = new ContentValues();
        vMultiDay.put(NotePad.Notes.COLUMN_NAME_TITLE, "MultiDayNote");
        vMultiDay.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body");
        vMultiDay.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, threeDaysAgo);
        vMultiDay.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, fixedNow);
        vMultiDay.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
        resolver.insert(NotePad.Notes.CONTENT_URI, vMultiDay);

        com.example.android.notepad.data.NoteStatsHelper.StatsResult multiStats =
                com.example.android.notepad.data.NoteStatsHelper.computeStats(resolver, fixedNow);
        assertEquals(1, multiStats.cells[111].count);
        assertEquals(1, multiStats.cells[108].count);
        assertEquals(2, multiStats.totalHeatmapEdits);
    }

    /**
     * Verifies that @android:id/empty is strictly scoped inside list_content_container
     * below top_navigation_row and filter_date_banner, never overlapping headers.
     */
    public void testEmptyStateScopedInsideListContainer() {
        NotesList activity = getActivity();
        View emptyView = activity.findViewById(android.R.id.empty);
        View listView = activity.findViewById(android.R.id.list);
        View listContainer = activity.findViewById(R.id.list_content_container);
        View topNavRow = activity.findViewById(R.id.top_navigation_row);
        View dateBanner = activity.findViewById(R.id.filter_date_banner);

        assertNotNull("list_content_container must exist", listContainer);
        assertNotNull("top_navigation_row must exist", topNavRow);
        assertNotNull("filter_date_banner must exist", dateBanner);
        assertSame("Empty view must be a direct child of list_content_container",
                listContainer, emptyView.getParent());
        assertSame("ListView must share parent list_content_container with empty view",
                listContainer, listView.getParent());
        assertFalse("Empty view must not intercept clicks", emptyView.isClickable());
        assertEquals("Date filter banner must be GONE by default", View.GONE, dateBanner.getVisibility());

        ViewGroup columnParent = (ViewGroup) listContainer.getParent();
        int topNavIndex = columnParent.indexOfChild(topNavRow);
        int dateBannerIndex = columnParent.indexOfChild(dateBanner);
        int listContainerIndex = columnParent.indexOfChild(listContainer);
        assertTrue("top_navigation_row must appear above filter_date_banner", topNavIndex < dateBannerIndex);
        assertTrue("filter_date_banner must appear above list_content_container", dateBannerIndex < listContainerIndex);
    }

    /**
     * Verifies single-row Notebook Hub button, workspace banner toggle, and custom notebook persistence.
     */
    public void testSingleRowNotebookHubNavigationAndCustomNotebooks() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        View btnHub = activity.findViewById(R.id.btn_notebook_hub);
        View categoryBar = activity.findViewById(R.id.category_filter_bar);
        View workspaceBanner = activity.findViewById(R.id.workspace_banner_bar);
        assertNotNull("btn_notebook_hub must exist", btnHub);
        assertEquals(View.VISIBLE, btnHub.getVisibility());
        assertEquals(View.VISIBLE, categoryBar.getVisibility());
        assertEquals(View.GONE, workspaceBanner.getVisibility());

        NotebookHubDialog.saveCustomNotebook(activity, "Reading");

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.refreshCategoryFilterBar();
                activity.setCategoryFilter("Reading");
            }
        });
        getInstrumentation().waitForIdleSync();

        LinearLayout chipsContainer = (LinearLayout) activity.findViewById(R.id.category_chips_container);
        boolean foundReadingChip = false;
        for (int i = 0; i < chipsContainer.getChildCount(); i++) {
            View child = chipsContainer.getChildAt(i);
            if (child instanceof TextView && "Reading".equals(((TextView) child).getText().toString())) {
                foundReadingChip = true;
                break;
            }
        }
        assertTrue("Newly created notebook must appear in category capsule bar even with 0 notes", foundReadingChip);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.switchWorkspace(NotesList.WORKSPACE_TRASHED);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(View.GONE, categoryBar.getVisibility());
        assertEquals(View.VISIBLE, workspaceBanner.getVisibility());

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.findViewById(R.id.btn_back_to_active).performClick();
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(NotesList.WORKSPACE_ACTIVE, activity.getCurrentWorkspace());
        assertEquals(View.VISIBLE, categoryBar.getVisibility());
        assertEquals(View.GONE, workspaceBanner.getVisibility());
    }

    /**
     * Verifies strict per-space overflow menu visibility isolation across Active, Archived, and Recently Deleted.
     */
    public void testWorkspaceMenuIsolationAcrossSpaces() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues vActive = new ContentValues();
        vActive.put(NotePad.Notes.COLUMN_NAME_TITLE, "ActiveMenuNote");
        vActive.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
        resolver.insert(NotePad.Notes.CONTENT_URI, vActive);

        ContentValues vTrashed = new ContentValues();
        vTrashed.put(NotePad.Notes.COLUMN_NAME_TITLE, "TrashedMenuNote");
        vTrashed.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_TRASHED);
        resolver.insert(NotePad.Notes.CONTENT_URI, vTrashed);

        final PopupMenu popup = new PopupMenu(activity, activity.findViewById(R.id.btn_notebook_hub));
        activity.getMenuInflater().inflate(R.menu.list_options_menu, popup.getMenu());
        final Menu menu = popup.getMenu();

        // 1. WORKSPACE_ACTIVE
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.switchWorkspace(NotesList.WORKSPACE_ACTIVE);
                activity.onPrepareOptionsMenu(menu);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertTrue(menu.findItem(R.id.menu_insights).isVisible());
        assertTrue(menu.findItem(R.id.menu_random_walk).isVisible());
        assertTrue(menu.findItem(R.id.menu_sort).isVisible());
        assertTrue(menu.findItem(R.id.menu_backup_restore).isVisible());
        assertFalse(menu.findItem(R.id.menu_empty_trash).isVisible());

        // 2. WORKSPACE_ARCHIVED
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.switchWorkspace(NotesList.WORKSPACE_ARCHIVED);
                activity.onPrepareOptionsMenu(menu);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertTrue(menu.findItem(R.id.menu_insights).isVisible());
        assertTrue(menu.findItem(R.id.menu_sort).isVisible());
        assertFalse(menu.findItem(R.id.menu_random_walk).isVisible());
        assertFalse(menu.findItem(R.id.menu_backup_restore).isVisible());
        assertFalse(menu.findItem(R.id.menu_paste).isVisible());
        assertFalse(menu.findItem(R.id.menu_empty_trash).isVisible());

        // 3. WORKSPACE_TRASHED
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.switchWorkspace(NotesList.WORKSPACE_TRASHED);
                activity.onPrepareOptionsMenu(menu);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertTrue(menu.findItem(R.id.menu_empty_trash).isVisible());
        assertTrue(menu.findItem(R.id.menu_empty_trash).isEnabled());
        assertTrue(menu.findItem(R.id.menu_batch_mode).isVisible());
        assertFalse(menu.findItem(R.id.menu_insights).isVisible());
        assertFalse(menu.findItem(R.id.menu_random_walk).isVisible());
        assertFalse(menu.findItem(R.id.menu_sort).isVisible());
        assertFalse(menu.findItem(R.id.menu_backup_restore).isVisible());
        assertFalse(menu.findItem(R.id.menu_paste).isVisible());
    }

    /**
     * Verifies heatmap date filter banner shows only when active and clears cleanly.
     */
    public void testHeatmapDayFilterBannerVisibility() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        final long now = System.currentTimeMillis();
        ContentValues vToday = new ContentValues();
        vToday.put(NotePad.Notes.COLUMN_NAME_TITLE, "TodayNote");
        vToday.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, now);
        vToday.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now);
        resolver.insert(NotePad.Notes.CONTENT_URI, vToday);

        final View banner = activity.findViewById(R.id.filter_date_banner);
        assertEquals(View.GONE, banner.getVisibility());

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.applyHeatmapDayFilter(now - 60000L, now + 60000L, "2026-11-12", 1);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(View.VISIBLE, banner.getVisibility());
        assertEquals(1, activity.getListAdapter().getCount());

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.findViewById(R.id.btn_clear_date_filter).performClick();
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(View.GONE, banner.getVisibility());
    }

    /**
     * Verifies structured tag badge rendering, non-focusability for ListView item clicks,
     * exact boundary tag filtering ("工作" vs "工作计划"), and tag keyword search.
     */
    public void testTagBadgesExactFilterAndSearch() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues v1 = new ContentValues();
        v1.put(NotePad.Notes.COLUMN_NAME_TITLE, "NoteExactTag");
        v1.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body one");
        v1.put(NotePad.Notes.COLUMN_NAME_TAGS, "工作,读书,灵感");
        resolver.insert(NotePad.Notes.CONTENT_URI, v1);

        ContentValues v2 = new ContentValues();
        v2.put(NotePad.Notes.COLUMN_NAME_TITLE, "NotePrefixTag");
        v2.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body two");
        v2.put(NotePad.Notes.COLUMN_NAME_TAGS, "工作计划");
        resolver.insert(NotePad.Notes.CONTENT_URI, v2);

        ContentValues v3 = new ContentValues();
        v3.put(NotePad.Notes.COLUMN_NAME_TITLE, "NoteNoTags");
        v3.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body three");
        v3.put(NotePad.Notes.COLUMN_NAME_TAGS, "");
        resolver.insert(NotePad.Notes.CONTENT_URI, v3);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setTagFilter(null);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(3, activity.getListAdapter().getCount());

        // 方案 A1：顶部 category_chips_container 仅包含分类胶囊，绝不混入“全部标签”或 #tag
        LinearLayout chipsContainer = (LinearLayout) activity.findViewById(R.id.category_chips_container);
        assertNotNull(chipsContainer);
        String allTagsLabel = activity.getString(R.string.tag_filter_all);
        for (int i = 0; i < chipsContainer.getChildCount(); i++) {
            View child = chipsContainer.getChildAt(i);
            if (child instanceof TextView) {
                String label = ((TextView) child).getText().toString();
                assertFalse("category_chips_container 不应出现全部标签胶囊", allTagsLabel.equals(label));
                assertFalse("category_chips_container 不应出现 #tag 胶囊", label.startsWith("#"));
            }
        }

        // Verify tag badge rendering and non-focusability on rendered rows
        final ListView listView = activity.getListView();
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < listView.getChildCount(); i++) {
                    View row = listView.getChildAt(i);
                    TextView tagsBadge = (TextView) row.findViewById(R.id.text_tags_badge);
                    assertNotNull("text_tags_badge must exist in item layout", tagsBadge);
                    assertFalse("text_tags_badge must not be focusable", tagsBadge.isFocusable());
                    assertFalse("text_tags_badge must not be focusableInTouchMode",
                            tagsBadge.isFocusableInTouchMode());

                    TextView titleView = (TextView) row.findViewById(android.R.id.text1);
                    String rowTitle = titleView != null ? titleView.getText().toString() : "";
                    if ("NoteExactTag".equals(rowTitle)) {
                        assertEquals(View.VISIBLE, tagsBadge.getVisibility());
                        assertEquals("#工作  #读书 +1", tagsBadge.getText().toString());
                    } else if ("NoteNoTags".equals(rowTitle)) {
                        assertEquals(View.GONE, tagsBadge.getVisibility());
                    }
                }
            }
        });
        getInstrumentation().waitForIdleSync();

        // Exact tag filtering: "工作" must match only NoteExactTag, NEVER NotePrefixTag ("工作计划")
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setTagFilter("工作");
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals("工作", activity.getSelectedTag());
        assertEquals(1, activity.getListAdapter().getCount());
        Cursor filteredCursor = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("NoteExactTag",
                filteredCursor.getString(filteredCursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));

        // Clearing tag filter restores all 3 notes
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setTagFilter(null);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertNull(activity.getSelectedTag());
        assertEquals(3, activity.getListAdapter().getCount());

        // Keyword search matches tags column
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.performQuery("读书");
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(1, activity.getListAdapter().getCount());
        Cursor searchCursor = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("NoteExactTag",
                searchCursor.getString(searchCursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));
    }

    /**
     * 校验侧边栏默认展示全部 5 个内置分类、长按删除内置分类后不会自动复活、
     * 重新创建同名分类或归入活跃笔记后可恢复，同时保持顶部胶囊栏数据源精简。
     */
    public void testDrawerDefaultPresetNotebooksDeleteAndRecreate() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        // 1. 空库状态下，侧边栏默认展示全部 5 个内置预设分类且顺序稳定
        List<String> initialDrawer = NotebookHubDialog.getDrawerNotebooks(activity, resolver);
        String[] expectedPresets = activity.getResources().getStringArray(R.array.preset_categories);
        assertEquals(5, expectedPresets.length);
        assertEquals(5, initialDrawer.size());
        for (int i = 0; i < expectedPresets.length; i++) {
            assertEquals(expectedPresets[i], initialDrawer.get(i));
        }

        // 首页顶部横向筛选栏数据源保持精简，不注入未使用的内置预设
        assertEquals(0, NotebookHubDialog.getMergedNotebooks(activity, resolver).size());

        // 2. 向预设分类“工作”插入活跃笔记，删除分类后其不再复活且笔记被转为未分类
        final String targetPreset = expectedPresets[0];
        ContentValues v = new ContentValues();
        v.put(NotePad.Notes.COLUMN_NAME_TITLE, "PresetWorkNote");
        v.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body");
        v.put(NotePad.Notes.COLUMN_NAME_CATEGORY, targetPreset);
        Uri inserted = resolver.insert(NotePad.Notes.CONTENT_URI, v);
        assertNotNull(inserted);

        NotebookHubDialog.deleteNotebookEverywhere(activity, resolver, targetPreset);

        List<String> afterDeleteDrawer = NotebookHubDialog.getDrawerNotebooks(activity, resolver);
        assertEquals(4, afterDeleteDrawer.size());
        assertFalse("已删除的内置分类不应在侧边栏复活", afterDeleteDrawer.contains(targetPreset));
        assertTrue("已删除的内置分类应记录在隐藏集合中",
                NotebookHubDialog.getHiddenPresetNotebooks(activity).contains(targetPreset));

        Cursor noteCursor = resolver.query(inserted,
                new String[] { NotePad.Notes.COLUMN_NAME_CATEGORY }, null, null, null);
        assertNotNull(noteCursor);
        try {
            assertTrue(noteCursor.moveToFirst());
            assertEquals("", noteCursor.getString(0));
        } finally {
            noteCursor.close();
        }

        // 3. 重新创建同名预设分类后应自动取消隐藏并恢复至预设顺序首位
        assertTrue(NotebookHubDialog.saveCustomNotebook(activity, targetPreset));
        assertFalse("重建同名预设后应移出隐藏列表",
                NotebookHubDialog.getHiddenPresetNotebooks(activity).contains(targetPreset));
        List<String> afterRecreateDrawer = NotebookHubDialog.getDrawerNotebooks(activity, resolver);
        assertEquals(5, afterRecreateDrawer.size());
        assertEquals(targetPreset, afterRecreateDrawer.get(0));
    }

    /**
     * 校验 6 色卡片主题体系、排序子菜单单选勾选同步，以及“按卡片配色”排序时在非置顶区渲染颜色分组头。
     */
    public void testSortByColorHeadersAndCheckedSortMenu() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        // 验证 6 套主题与雾霭紫常量
        assertEquals(6, CardColorHelper.getAllThemes().size());
        assertEquals(NotePad.Notes.COLOR_MIST_LAVENDER,
                CardColorHelper.normalizeColor(NotePad.Notes.COLOR_MIST_LAVENDER));
        assertEquals(R.string.color_lavender,
                CardColorHelper.getLabelResId(NotePad.Notes.COLOR_MIST_LAVENDER));

        long now = System.currentTimeMillis();
        ContentValues vGreen1 = new ContentValues();
        vGreen1.put(NotePad.Notes.COLUMN_NAME_TITLE, "GreenNew");
        vGreen1.put(NotePad.Notes.COLUMN_NAME_NOTE, "Green body 1");
        vGreen1.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_EYE_GREEN);
        vGreen1.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now - 1000L);
        resolver.insert(NotePad.Notes.CONTENT_URI, vGreen1);

        ContentValues vGreen2 = new ContentValues();
        vGreen2.put(NotePad.Notes.COLUMN_NAME_TITLE, "GreenOld");
        vGreen2.put(NotePad.Notes.COLUMN_NAME_NOTE, "Green body 2");
        vGreen2.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_EYE_GREEN);
        vGreen2.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now - 5000L);
        resolver.insert(NotePad.Notes.CONTENT_URI, vGreen2);

        ContentValues vLavender = new ContentValues();
        vLavender.put(NotePad.Notes.COLUMN_NAME_TITLE, "LavenderNote");
        vLavender.put(NotePad.Notes.COLUMN_NAME_NOTE, "Lavender body");
        vLavender.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_MIST_LAVENDER);
        vLavender.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now - 2000L);
        resolver.insert(NotePad.Notes.CONTENT_URI, vLavender);

        ContentValues vWhite = new ContentValues();
        vWhite.put(NotePad.Notes.COLUMN_NAME_TITLE, "WhiteNote");
        vWhite.put(NotePad.Notes.COLUMN_NAME_NOTE, "White body");
        vWhite.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_DEFAULT_WHITE);
        vWhite.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now);
        resolver.insert(NotePad.Notes.CONTENT_URI, vWhite);

        final PopupMenu popup = new PopupMenu(activity, activity.findViewById(R.id.btn_notebook_hub));
        activity.getMenuInflater().inflate(R.menu.list_options_menu, popup.getMenu());
        final Menu menu = popup.getMenu();

        // 默认按修改时间排序，对应菜单项应被勾选
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onPrepareOptionsMenu(menu);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertTrue(menu.findItem(R.id.menu_sort_modified).isChecked());

        // 切换至“按卡片配色”排序并校验菜单单选勾选同步
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.onOptionsItemSelected(createMenuItemWithId(R.id.menu_sort_color));
                activity.onPrepareOptionsMenu(menu);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertTrue(menu.findItem(R.id.menu_sort_color).isChecked());
        assertFalse(menu.findItem(R.id.menu_sort_modified).isChecked());

        // 校验颜色顺序：COLOR_EYE_GREEN < COLOR_MIST_LAVENDER < COLOR_DEFAULT_WHITE
        // 注意：CursorAdapter.getItem(pos) 会移动同一个底层 Cursor 的游标位置，需逐条读取后立即校验
        assertEquals(4, activity.getListAdapter().getCount());
        Cursor c0 = (Cursor) activity.getListAdapter().getItem(0);
        assertEquals("GreenNew", c0.getString(c0.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));
        Cursor c1 = (Cursor) activity.getListAdapter().getItem(1);
        assertEquals("GreenOld", c1.getString(c1.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));
        Cursor c2 = (Cursor) activity.getListAdapter().getItem(2);
        assertEquals("LavenderNote", c2.getString(c2.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));
        Cursor c3 = (Cursor) activity.getListAdapter().getItem(3);
        assertEquals("WhiteNote", c3.getString(c3.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE)));

        // 校验分组头与左侧强调色条在对应列表项上正确渲染
        final ListView listView = activity.getListView();
        final String expectedGreenHeader = activity.getString(
                R.string.color_section_header_format, activity.getString(R.string.color_green));
        final String expectedLavenderHeader = activity.getString(
                R.string.color_section_header_format, activity.getString(R.string.color_lavender));
        final String expectedWhiteHeader = activity.getString(
                R.string.color_section_header_format, activity.getString(R.string.color_white));

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                View row0 = activity.getListAdapter().getView(0, null, listView);
                View row1 = activity.getListAdapter().getView(1, null, listView);
                View row2 = activity.getListAdapter().getView(2, null, listView);
                View row3 = activity.getListAdapter().getView(3, null, listView);

                assertNotNull("card_accent_bar 应存在于卡片布局中",
                        row0.findViewById(R.id.card_accent_bar));

                TextView h0 = (TextView) row0.findViewById(R.id.text_month_header);
                TextView h1 = (TextView) row1.findViewById(R.id.text_month_header);
                TextView h2 = (TextView) row2.findViewById(R.id.text_month_header);
                TextView h3 = (TextView) row3.findViewById(R.id.text_month_header);

                assertEquals(View.VISIBLE, h0.getVisibility());
                assertEquals(expectedGreenHeader, h0.getText().toString());
                assertEquals("同色相邻项不应重复显示分组头", View.GONE, h1.getVisibility());
                assertEquals(View.VISIBLE, h2.getVisibility());
                assertEquals(expectedLavenderHeader, h2.getText().toString());
                assertEquals(View.VISIBLE, h3.getVisibility());
                assertEquals(expectedWhiteHeader, h3.getText().toString());
            }
        });
        getInstrumentation().waitForIdleSync();
    }

    /**
     * 校验方案 A1 顶部分类栏与右侧固定 {@code #} 标签筛选浮层解耦逻辑：
     * 分类栏仅含分类、{@code btn_tag_filter} 浮层按当前分类动态过滤标签、
     * 选中标签切换胶囊为 {@code #tag ×} 与 {@code 分类 · #tag} 标题、一键清除与切换分类自动重置失效标签。
     */
    public void testPlanA1CategoryAndTagPopupDecoupling() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        ContentValues vWork = new ContentValues();
        vWork.put(NotePad.Notes.COLUMN_NAME_TITLE, "WorkReadNote");
        vWork.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body work");
        vWork.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "工作");
        vWork.put(NotePad.Notes.COLUMN_NAME_TAGS, "阅读,复盘");
        resolver.insert(NotePad.Notes.CONTENT_URI, vWork);

        ContentValues vLife = new ContentValues();
        vLife.put(NotePad.Notes.COLUMN_NAME_TITLE, "LifeSportNote");
        vLife.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body life");
        vLife.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "生活");
        vLife.put(NotePad.Notes.COLUMN_NAME_TAGS, "运动");
        resolver.insert(NotePad.Notes.CONTENT_URI, vLife);

        ContentValues vUncat = new ContentValues();
        vUncat.put(NotePad.Notes.COLUMN_NAME_TITLE, "UncatEssayNote");
        vUncat.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body uncat");
        vUncat.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "");
        vUncat.put(NotePad.Notes.COLUMN_NAME_TAGS, "随笔");
        resolver.insert(NotePad.Notes.CONTENT_URI, vUncat);

        ContentValues vEmptyTagCat = new ContentValues();
        vEmptyTagCat.put(NotePad.Notes.COLUMN_NAME_TITLE, "NoTagCatNote");
        vEmptyTagCat.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body no tag");
        vEmptyTagCat.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "纯文字");
        vEmptyTagCat.put(NotePad.Notes.COLUMN_NAME_TAGS, "");
        resolver.insert(NotePad.Notes.CONTENT_URI, vEmptyTagCat);

        final LinearLayout chipsContainer =
                (LinearLayout) activity.findViewById(R.id.category_chips_container);
        final View tagFilterContainer = activity.findViewById(R.id.btn_tag_filter_container);
        final TextView btnTagFilter = (TextView) activity.findViewById(R.id.btn_tag_filter);
        final TextView btnClearTagFilter = (TextView) activity.findViewById(R.id.btn_clear_tag_filter);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setTagFilter(null);
                activity.setCategoryFilter(null);
                activity.refreshCategoryFilterBar();
            }
        });
        getInstrumentation().waitForIdleSync();

        // 1. 分类栏仅含分类，右侧固定显示 # 入口且清除按钮隐藏
        assertEquals(5, chipsContainer.getChildCount());
        String allTagsLabel = activity.getString(R.string.tag_filter_all);
        for (int i = 0; i < chipsContainer.getChildCount(); i++) {
            TextView chip = (TextView) chipsContainer.getChildAt(i);
            String text = chip.getText().toString();
            assertFalse(allTagsLabel.equals(text));
            assertFalse(text.startsWith("#"));
        }
        assertEquals(View.VISIBLE, tagFilterContainer.getVisibility());
        assertEquals("#", btnTagFilter.getText().toString());
        assertEquals(View.GONE, btnClearTagFilter.getVisibility());

        // 2. 切至“工作”分类后点开浮层，应仅显示“工作”分类下的标签（阅读、复盘）
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setCategoryFilter("工作");
                btnTagFilter.performClick();
            }
        });
        getInstrumentation().waitForIdleSync();

        final PopupWindow workPopup = activity.getTagFilterPopup();
        assertNotNull("点击右侧标签按钮应弹出标签筛选浮层", workPopup);
        assertTrue(workPopup.isShowing());
        List<TextView> popupTextViews = collectTextViews(workPopup.getContentView());
        List<String> popupLabels = new ArrayList<String>();
        TextView readTagRowText = null;
        for (TextView tv : popupTextViews) {
            String label = tv.getText().toString();
            popupLabels.add(label);
            if ("#阅读".equals(label)) {
                readTagRowText = tv;
            }
        }
        assertTrue(popupLabels.contains(allTagsLabel));
        assertTrue(popupLabels.contains("#阅读"));
        assertTrue(popupLabels.contains("#复盘"));
        assertFalse("工作分类标签浮层不应包含生活分类标签", popupLabels.contains("#运动"));
        assertFalse("工作分类标签浮层不应包含未分类标签", popupLabels.contains("#随笔"));
        assertNotNull(readTagRowText);

        // 3. 在浮层点击 #阅读 -> 胶囊变为 #阅读 ×、标题变为“工作 · #阅读”
        final View readTagRow = (View) readTagRowText.getParent();
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                readTagRow.performClick();
            }
        });
        getInstrumentation().waitForIdleSync();

        assertNull("选中标签后浮层应自动关闭", activity.getTagFilterPopup());
        assertEquals("阅读", activity.getSelectedTag());
        assertEquals("#阅读", btnTagFilter.getText().toString());
        assertEquals(View.VISIBLE, btnClearTagFilter.getVisibility());
        assertEquals(activity.getString(R.string.tag_filter_combined_title, "工作", "阅读"),
                activity.getTitle().toString());
        assertEquals(1, activity.getListAdapter().getCount());

        // 4. 点击右侧清除按钮 × -> 恢复为 # 并还原标题为“工作”
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                btnClearTagFilter.performClick();
            }
        });
        getInstrumentation().waitForIdleSync();

        assertNull(activity.getSelectedTag());
        assertEquals("#", btnTagFilter.getText().toString());
        assertEquals(View.GONE, btnClearTagFilter.getVisibility());
        assertEquals("工作", activity.getTitle().toString());

        // 5. 选中“阅读”后切换至不含“阅读”的“生活”分类 -> mSelectedTag 自动清空
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setTagFilter("阅读");
                activity.setCategoryFilter("生活");
            }
        });
        getInstrumentation().waitForIdleSync();

        assertNull("切换至不含当前标签的分类时应自动清除已选标签", activity.getSelectedTag());
        assertEquals("生活", activity.getTitle().toString());
        assertEquals(View.VISIBLE, tagFilterContainer.getVisibility());
        assertEquals("#", btnTagFilter.getText().toString());

        // 6. 切换至无任何标签的分类时隐藏右侧标签筛选按钮
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.setCategoryFilter("纯文字");
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(View.GONE, tagFilterContainer.getVisibility());
    }

    /**
     * 校验关键菜单与弹窗文案资源中已彻底清理装饰性 Emoji，仅保留纯文字纸墨表达。
     */
    public void testNoDecorativeEmojisInUserFacingStrings() {
        NotesList activity = getActivity();
        int[] stringIds = new int[] {
                R.string.menu_insights,
                R.string.menu_random_walk,
                R.string.share_dialog_image,
                R.string.share_dialog_text,
                R.string.share_dialog_copy,
                R.string.random_walk_dialog_title,
                R.string.random_walk_edit,
                R.string.random_walk_next,
                R.string.random_walk_close,
                R.string.insights_dialog_title,
                R.string.pinned_section_header,
                R.string.dialog_category_picker_title,
                R.string.dialog_category_add_action
        };
        for (int resId : stringIds) {
            String value = activity.getString(resId);
            assertFalse("文案资源不应残留装饰性 Emoji: " + value, containsDecorativeEmoji(value));
        }

        String[] presets = activity.getResources().getStringArray(R.array.preset_categories);
        for (String preset : presets) {
            assertFalse("预设分类不应残留装饰性 Emoji: " + preset, containsDecorativeEmoji(preset));
        }
    }

    /**
     * 校验默认按修改时间排序时，未置顶活跃笔记的月份分组头统一渲染为中文 {@code yyyy年M月} 格式，
     * 避免在英文系统语言下出现 {@code November 2026} 等英文月份头，同时验证同月去重与跨月无补零展示。
     */
    public void testMonthHeaderUsesChineseFormat() throws Throwable {
        final NotesList activity = getActivity();
        final ContentResolver resolver = activity.getContentResolver();
        resolver.delete(NotePad.Notes.CONTENT_URI, null, null);

        Calendar novMidCal = Calendar.getInstance();
        novMidCal.set(2026, Calendar.NOVEMBER, 15, 12, 0, 0);
        novMidCal.set(Calendar.MILLISECOND, 0);

        Calendar novEarlyCal = Calendar.getInstance();
        novEarlyCal.set(2026, Calendar.NOVEMBER, 5, 12, 0, 0);
        novEarlyCal.set(Calendar.MILLISECOND, 0);

        Calendar sepCal = Calendar.getInstance();
        sepCal.set(2026, Calendar.SEPTEMBER, 10, 12, 0, 0);
        sepCal.set(Calendar.MILLISECOND, 0);

        ContentValues vNovMid = new ContentValues();
        vNovMid.put(NotePad.Notes.COLUMN_NAME_TITLE, "NovemberMidNote");
        vNovMid.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body Nov 15");
        vNovMid.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);
        vNovMid.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
        vNovMid.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, novMidCal.getTimeInMillis());
        resolver.insert(NotePad.Notes.CONTENT_URI, vNovMid);

        ContentValues vNovEarly = new ContentValues();
        vNovEarly.put(NotePad.Notes.COLUMN_NAME_TITLE, "NovemberEarlyNote");
        vNovEarly.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body Nov 5");
        vNovEarly.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);
        vNovEarly.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
        vNovEarly.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, novEarlyCal.getTimeInMillis());
        resolver.insert(NotePad.Notes.CONTENT_URI, vNovEarly);

        ContentValues vSep = new ContentValues();
        vSep.put(NotePad.Notes.COLUMN_NAME_TITLE, "SeptemberNote");
        vSep.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body Sep 10");
        vSep.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);
        vSep.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
        vSep.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, sepCal.getTimeInMillis());
        resolver.insert(NotePad.Notes.CONTENT_URI, vSep);

        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.performQuery(null);
            }
        });
        getInstrumentation().waitForIdleSync();
        assertEquals(3, activity.getListAdapter().getCount());

        final ListView listView = activity.getListView();
        runTestOnUiThread(new Runnable() {
            @Override
            public void run() {
                View row0 = activity.getListAdapter().getView(0, null, listView);
                View row1 = activity.getListAdapter().getView(1, null, listView);
                View row2 = activity.getListAdapter().getView(2, null, listView);

                TextView h0 = (TextView) row0.findViewById(R.id.text_month_header);
                TextView h1 = (TextView) row1.findViewById(R.id.text_month_header);
                TextView h2 = (TextView) row2.findViewById(R.id.text_month_header);

                assertNotNull("首条未置顶笔记应包含月份分组头控件", h0);
                assertEquals(View.VISIBLE, h0.getVisibility());
                assertEquals("2026年11月", h0.getText().toString());
                assertFalse("月份分组头不应渲染为英文格式",
                        "November 2026".equals(h0.getText().toString()));
                assertFalse("月份分组头不应残留装饰性 Emoji",
                        containsDecorativeEmoji(h0.getText().toString()));

                assertNotNull("同月相邻项应包含月份分组头控件", h1);
                assertEquals("同月相邻笔记不应重复显示月份分组头", View.GONE, h1.getVisibility());

                assertNotNull("跨月笔记应包含月份分组头控件", h2);
                assertEquals(View.VISIBLE, h2.getVisibility());
                assertEquals("2026年9月", h2.getText().toString());
            }
        });
        getInstrumentation().waitForIdleSync();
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

