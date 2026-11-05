/*
 * Copyright (C) 2007 The Android Open Source Project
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

import com.example.android.notepad.NotePad;

import android.app.AlertDialog;
import android.app.ListActivity;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.ContextMenu;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ContextMenu.ContextMenuInfo;
import android.widget.AdapterView;
import android.widget.ListView;
import android.widget.SearchView;
import android.widget.SimpleCursorAdapter;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Displays a list of notes. Will display notes from the {@link Uri}
 * provided in the incoming Intent if there is one, otherwise it defaults to displaying the
 * contents of the {@link NotePadProvider}.
 */
public class NotesList extends ListActivity {

    // For logging and debugging
    private static final String TAG = "NotesList";

    /**
     * The columns needed by the cursor adapter
     */
    private static final String[] PROJECTION = new String[] {
            NotePad.Notes._ID,                          // 0
            NotePad.Notes.COLUMN_NAME_TITLE,            // 1
            NotePad.Notes.COLUMN_NAME_NOTE,             // 2
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE // 3
    };

    /** The index of the columns */
    private static final int COLUMN_INDEX_ID = 0;
    private static final int COLUMN_INDEX_TITLE = 1;
    private static final int COLUMN_INDEX_NOTE = 2;
    private static final int COLUMN_INDEX_MODIFICATION_DATE = 3;

    private SimpleCursorAdapter mAdapter;
    private String mCurrentFilter = null;
    private String mSortOrder = NotePad.Notes.DEFAULT_SORT_ORDER;

    /**
     * onCreate is called when Android starts this Activity from scratch.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Sets up modern layout with ListView, empty state view, and floating action button
        setContentView(R.layout.notes_list);

        // The user does not need to hold down the key to use menu shortcuts.
        setDefaultKeyMode(DEFAULT_KEYS_SHORTCUT);

        // Gets the intent that started this Activity.
        Intent intent = getIntent();
        if (intent.getData() == null) {
            intent.setData(NotePad.Notes.CONTENT_URI);
        }

        // Configure the ListView
        ListView listView = getListView();
        listView.setOnCreateContextMenuListener(this);

        // Wire bottom-right Floating Action Button (+)
        View fabAdd = findViewById(R.id.fab_add);
        if (fabAdd != null) {
            fabAdd.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(Intent.ACTION_INSERT, getIntent().getData()));
                }
            });
        }

        String[] dataColumns = {
                NotePad.Notes.COLUMN_NAME_TITLE,
                NotePad.Notes.COLUMN_NAME_NOTE,
                NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE
        };
        int[] viewIDs = {
                android.R.id.text1,
                R.id.text_content,
                R.id.text_time
        };

        final SimpleDateFormat monthFormat = new SimpleDateFormat(
                getString(R.string.month_header_format), Locale.getDefault());
        final SimpleDateFormat timeFormat = new SimpleDateFormat(
                getString(R.string.date_time_format), Locale.getDefault());

        // Creates the backing adapter for the ListView.
        mAdapter = new SimpleCursorAdapter(
                this,
                R.layout.noteslist_item,
                null,
                dataColumns,
                viewIDs,
                0
        ) {
            @Override
            public void bindView(View view, Context context, Cursor cursor) {
                final long noteId = cursor.getLong(COLUMN_INDEX_ID);
                final String noteTitle = cursor.getString(COLUMN_INDEX_TITLE);

                // 1. Month Header (only displayed when sorted by modification date)
                TextView monthHeaderView = (TextView) view.findViewById(R.id.text_month_header);
                long modified = cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
                Date noteDate = new Date(modified);
                String currentMonth = monthFormat.format(noteDate);

                boolean showHeader = false;
                if (mSortOrder != null && mSortOrder.startsWith(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE)) {
                    int position = cursor.getPosition();
                    if (position == 0) {
                        showHeader = true;
                    } else {
                        try {
                            if (cursor.moveToPrevious()) {
                                long prevModified = cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
                                String prevMonth = monthFormat.format(new Date(prevModified));
                                if (!currentMonth.equals(prevMonth)) {
                                    showHeader = true;
                                }
                            } else {
                                showHeader = true;
                            }
                        } finally {
                            cursor.moveToPosition(position);
                        }
                    }
                }

                if (monthHeaderView != null) {
                    if (showHeader) {
                        monthHeaderView.setText(currentMonth);
                        monthHeaderView.setVisibility(View.VISIBLE);
                    } else {
                        monthHeaderView.setVisibility(View.GONE);
                    }
                }

                // 2. Title (@android:id/text1)
                TextView titleView = (TextView) view.findViewById(android.R.id.text1);
                if (titleView != null) {
                    titleView.setText(noteTitle);
                }

                // 3. Content summary (@+id/text_content)
                TextView contentView = (TextView) view.findViewById(R.id.text_content);
                if (contentView != null) {
                    String note = cursor.getString(COLUMN_INDEX_NOTE);
                    if (note != null) {
                        note = note.replaceAll("[\\r\\n]+", " ").trim();
                    }
                    if (note != null && note.length() > 0) {
                        contentView.setText(note);
                    } else {
                        contentView.setText(R.string.empty_note_content);
                    }
                }

                // 4. Timestamp (@+id/text_time)
                TextView timeView = (TextView) view.findViewById(R.id.text_time);
                if (timeView != null) {
                    timeView.setText(timeFormat.format(noteDate));
                }

                // 5. Card right-side Edit action button
                View btnEdit = view.findViewById(R.id.btn_item_edit);
                if (btnEdit != null) {
                    btnEdit.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            Uri noteUri = ContentUris.withAppendedId(getIntent().getData(), noteId);
                            startActivity(new Intent(Intent.ACTION_EDIT, noteUri));
                        }
                    });
                    btnEdit.setFocusable(false);
                    btnEdit.setFocusableInTouchMode(false);
                }

                // 6. Card right-side Delete action button
                View btnDelete = view.findViewById(R.id.btn_item_delete);
                if (btnDelete != null) {
                    btnDelete.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            confirmAndDeleteNote(noteId, noteTitle);
                        }
                    });
                    btnDelete.setFocusable(false);
                    btnDelete.setFocusableInTouchMode(false);
                }
            }
        };

        // Sets the ListView's adapter to be the cursor adapter that was just created.
        setListAdapter(mAdapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        performQuery(mCurrentFilter);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mAdapter != null) {
            mAdapter.changeCursor(null);
        }
    }

    /**
     * Performs a query on the ContentProvider, filtering by title or note content if queryText is present.
     */
    void performQuery(String queryText) {
        mCurrentFilter = queryText;
        Uri uri = getIntent().getData();
        if (uri == null) {
            uri = NotePad.Notes.CONTENT_URI;
        }

        String selection = null;
        String[] selectionArgs = null;
        if (queryText != null && queryText.trim().length() > 0) {
            selection = NotePad.Notes.COLUMN_NAME_TITLE + " LIKE ? OR "
                    + NotePad.Notes.COLUMN_NAME_NOTE + " LIKE ?";
            String pattern = "%" + queryText.trim() + "%";
            selectionArgs = new String[] { pattern, pattern };
        }

        Cursor cursor = getContentResolver().query(
                uri,
                PROJECTION,
                selection,
                selectionArgs,
                mSortOrder
        );

        if (mAdapter != null) {
            mAdapter.changeCursor(cursor);
        } else if (cursor != null) {
            cursor.close();
        }
    }

    /**
     * Confirms deletion of a note via dialog, preventing accidental removal.
     */
    void confirmAndDeleteNote(final long noteId, String title) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_delete_title)
                .setMessage(getString(R.string.dialog_delete_message))
                .setPositiveButton(R.string.dialog_delete_confirm, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        deleteNoteById(noteId);
                    }
                })
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .show();
    }

    /**
     * Deletes a note directly by row ID and refreshes the current query.
     */
    void deleteNoteById(long noteId) {
        Uri noteUri = ContentUris.withAppendedId(getIntent().getData(), noteId);
        getContentResolver().delete(noteUri, null, null);
        performQuery(mCurrentFilter);
        Toast.makeText(this, R.string.note_deleted, Toast.LENGTH_SHORT).show();
    }

    /**
     * Called when the user clicks the device's Menu button the first time for this Activity.
     */
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Inflate menu from XML resource
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_options_menu, menu);

        // Bind SearchView
        MenuItem searchItem = menu.findItem(R.id.menu_search);
        if (searchItem != null) {
            SearchView searchView = (SearchView) searchItem.getActionView();
            if (searchView != null) {
                searchView.setQueryHint(getString(R.string.search_hint));
                searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                    @Override
                    public boolean onQueryTextSubmit(String query) {
                        performQuery(query);
                        return true;
                    }

                    @Override
                    public boolean onQueryTextChange(String newText) {
                        performQuery(newText);
                        return true;
                    }
                });
                searchView.setOnCloseListener(new SearchView.OnCloseListener() {
                    @Override
                    public boolean onClose() {
                        performQuery(null);
                        return false;
                    }
                });
            }
            searchItem.setOnActionExpandListener(new MenuItem.OnActionExpandListener() {
                @Override
                public boolean onMenuItemActionExpand(MenuItem item) {
                    return true;
                }

                @Override
                public boolean onMenuItemActionCollapse(MenuItem item) {
                    performQuery(null);
                    return true;
                }
            });
        }

        // Generate any additional actions that can be performed on the overall list.
        Intent intent = new Intent(null, getIntent().getData());
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);

        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        super.onPrepareOptionsMenu(menu);

        // The paste menu item is enabled if there is data on the clipboard.
        ClipboardManager clipboard = (ClipboardManager)
                getSystemService(Context.CLIPBOARD_SERVICE);

        MenuItem mPasteItem = menu.findItem(R.id.menu_paste);
        if (mPasteItem != null) {
            if (clipboard.hasPrimaryClip()) {
                mPasteItem.setEnabled(true);
            } else {
                mPasteItem.setEnabled(false);
            }
        }

        // Gets the number of notes currently being displayed.
        final boolean haveItems = getListAdapter() != null && getListAdapter().getCount() > 0;

        if (haveItems) {
            Uri uri = ContentUris.withAppendedId(getIntent().getData(), getSelectedItemId());
            Intent[] specifics = new Intent[1];
            specifics[0] = new Intent(Intent.ACTION_EDIT, uri);

            MenuItem[] items = new MenuItem[1];
            Intent intent = new Intent(null, uri);
            intent.addCategory(Intent.CATEGORY_ALTERNATIVE);

            menu.addIntentOptions(
                Menu.CATEGORY_ALTERNATIVE,
                Menu.NONE,
                Menu.NONE,
                null,
                specifics,
                intent,
                Menu.NONE,
                items
            );
            if (items[0] != null) {
                items[0].setShortcut('1', 'e');
            }
        } else {
            menu.removeGroup(Menu.CATEGORY_ALTERNATIVE);
        }

        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.menu_add) {
            startActivity(new Intent(Intent.ACTION_INSERT, getIntent().getData()));
            return true;
        } else if (id == R.id.menu_paste) {
            startActivity(new Intent(Intent.ACTION_PASTE, getIntent().getData()));
            return true;
        } else if (id == R.id.menu_sort_modified) {
            mSortOrder = NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " DESC";
            performQuery(mCurrentFilter);
            return true;
        } else if (id == R.id.menu_sort_created) {
            mSortOrder = NotePad.Notes.COLUMN_NAME_CREATE_DATE + " DESC";
            performQuery(mCurrentFilter);
            return true;
        } else if (id == R.id.menu_sort_title) {
            mSortOrder = NotePad.Notes.COLUMN_NAME_TITLE + " COLLATE LOCALIZED ASC";
            performQuery(mCurrentFilter);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onCreateContextMenu(ContextMenu menu, View view, ContextMenuInfo menuInfo) {
        AdapterView.AdapterContextMenuInfo info;
        try {
            info = (AdapterView.AdapterContextMenuInfo) menuInfo;
        } catch (ClassCastException e) {
            Log.e(TAG, "bad menuInfo", e);
            return;
        }

        Cursor cursor = (Cursor) getListAdapter().getItem(info.position);
        if (cursor == null) {
            return;
        }

        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_context_menu, menu);
        menu.setHeaderTitle(cursor.getString(COLUMN_INDEX_TITLE));

        Intent intent = new Intent(null, Uri.withAppendedPath(getIntent().getData(),
                Integer.toString((int) info.id) ));
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);
    }

    @Override
    public boolean onContextItemSelected(MenuItem item) {
        AdapterView.AdapterContextMenuInfo info;
        try {
            info = (AdapterView.AdapterContextMenuInfo) item.getMenuInfo();
        } catch (ClassCastException e) {
            Log.e(TAG, "bad menuInfo", e);
            return false;
        }
        Uri noteUri = ContentUris.withAppendedId(getIntent().getData(), info.id);

        int id = item.getItemId();
        if (id == R.id.context_open) {
            startActivity(new Intent(Intent.ACTION_EDIT, noteUri));
            return true;
        } else if (id == R.id.context_copy) {
            ClipboardManager clipboard = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newUri(
                    getContentResolver(),
                    "Note",
                    noteUri));
            return true;
        } else if (id == R.id.context_delete) {
            getContentResolver().delete(noteUri, null, null);
            performQuery(mCurrentFilter);
            Toast.makeText(this, R.string.note_deleted, Toast.LENGTH_SHORT).show();
            return true;
        }
        return super.onContextItemSelected(item);
    }

    @Override
    protected void onListItemClick(ListView l, View v, int position, long id) {
        Uri uri = ContentUris.withAppendedId(getIntent().getData(), id);
        String action = getIntent().getAction();
        if (Intent.ACTION_PICK.equals(action) || Intent.ACTION_GET_CONTENT.equals(action)) {
            setResult(RESULT_OK, new Intent().setData(uri));
        } else {
            startActivity(new Intent(Intent.ACTION_EDIT, uri));
        }
    }
}
