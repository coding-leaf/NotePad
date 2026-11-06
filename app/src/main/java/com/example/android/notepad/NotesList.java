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
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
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
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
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
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,// 3
            NotePad.Notes.COLUMN_NAME_CATEGORY          // 4
    };

    /** The index of the columns */
    private static final int COLUMN_INDEX_ID = 0;
    private static final int COLUMN_INDEX_TITLE = 1;
    private static final int COLUMN_INDEX_NOTE = 2;
    private static final int COLUMN_INDEX_MODIFICATION_DATE = 3;
    private static final int COLUMN_INDEX_CATEGORY = 4;

    private SimpleCursorAdapter mAdapter;
    private String mCurrentFilter = null;
    private String mCurrentCategory = null; // null = all, "" = uncategorized, non-empty = specific
    private String mSortOrder = NotePad.Notes.DEFAULT_SORT_ORDER;

    private TextView mEmptyTitleView;
    private TextView mEmptySubtitleView;

    /**
     * Highlights search keywords with soft blue background, bold royal blue text.
     */
    CharSequence highlightText(String text, String query) {
        if (text == null) {
            return "";
        }
        if (query == null || query.trim().length() == 0) {
            return text;
        }

        String trimmedQuery = query.trim();
        int queryLen = trimmedQuery.length();
        int textLen = text.length();
        if (queryLen > textLen) {
            return text;
        }

        SpannableString spannable = null;
        for (int i = 0; i <= textLen - queryLen; ) {
            if (text.regionMatches(true, i, trimmedQuery, 0, queryLen)) {
                if (spannable == null) {
                    spannable = new SpannableString(text);
                }
                int end = i + queryLen;
                spannable.setSpan(new BackgroundColorSpan(0xFFDBEAFE),
                        i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                spannable.setSpan(new ForegroundColorSpan(0xFF2563EB),
                        i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                spannable.setSpan(new StyleSpan(Typeface.BOLD),
                        i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                i += queryLen;
            } else {
                i++;
            }
        }
        return (spannable != null) ? spannable : text;
    }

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

        // Configure empty state views
        mEmptyTitleView = (TextView) findViewById(R.id.empty_title);
        mEmptySubtitleView = (TextView) findViewById(R.id.empty_subtitle);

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
                final String category = cursor.getString(COLUMN_INDEX_CATEGORY);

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

                // 2. Title (@android:id/text1) with search highlight
                TextView titleView = (TextView) view.findViewById(android.R.id.text1);
                if (titleView != null) {
                    titleView.setText(highlightText(noteTitle, mCurrentFilter));
                }

                // 3. Content summary (@+id/text_content) with search highlight
                TextView contentView = (TextView) view.findViewById(R.id.text_content);
                if (contentView != null) {
                    String note = cursor.getString(COLUMN_INDEX_NOTE);
                    if (note != null) {
                        note = note.replaceAll("[\\r\\n]+", " ").trim();
                    }
                    if (note != null && note.length() > 0) {
                        contentView.setText(highlightText(note, mCurrentFilter));
                    } else {
                        contentView.setText(R.string.empty_note_content);
                    }
                }

                // 4. Timestamp (@+id/text_time)
                TextView timeView = (TextView) view.findViewById(R.id.text_time);
                if (timeView != null) {
                    timeView.setText(timeFormat.format(noteDate));
                }

                // 5. Category badge (@+id/text_category_badge)
                TextView categoryBadge = (TextView) view.findViewById(R.id.text_category_badge);
                if (categoryBadge != null) {
                    if (category != null && category.trim().length() > 0) {
                        categoryBadge.setText(category.trim());
                        categoryBadge.setVisibility(View.VISIBLE);
                    } else {
                        categoryBadge.setVisibility(View.GONE);
                    }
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
        updateActivityTitle();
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
     * Updates empty state title and subtitle depending on whether search or category filter is active.
     */
    private void updateEmptyState() {
        if (mEmptyTitleView == null || mEmptySubtitleView == null) {
            return;
        }
        boolean isFiltered = (mCurrentFilter != null && mCurrentFilter.trim().length() > 0)
                || (mCurrentCategory != null);
        if (isFiltered) {
            mEmptyTitleView.setText(R.string.empty_search_title);
            mEmptySubtitleView.setText(R.string.empty_search_subtitle);
        } else {
            mEmptyTitleView.setText(R.string.empty_notes_title);
            mEmptySubtitleView.setText(R.string.empty_notes_subtitle);
        }
    }

    /**
     * Updates top Activity title to reflect current category filter.
     */
    private void updateActivityTitle() {
        if (mCurrentCategory == null) {
            setTitle(R.string.title_notes_list);
        } else if (mCurrentCategory.length() == 0) {
            setTitle(getString(R.string.title_notes_list) + " · "
                    + getString(R.string.filter_category_uncategorized));
        } else {
            setTitle(getString(R.string.title_notes_list) + " · " + mCurrentCategory);
        }
    }

    /**
     * Sets current category filter and refreshes the list query.
     */
    void setCategoryFilter(String category) {
        mCurrentCategory = category;
        updateActivityTitle();
        performQuery(mCurrentFilter);
    }

    /**
     * Gets active category filter.
     */
    String getCurrentCategory() {
        return mCurrentCategory;
    }

    /**
     * Performs a query on the ContentProvider, filtering by title, note content, and current category.
     */
    void performQuery(String queryText) {
        mCurrentFilter = queryText;

        Uri uri = getIntent().getData();
        if (uri == null) {
            uri = NotePad.Notes.CONTENT_URI;
        }

        List<String> selectionParts = new ArrayList<String>();
        List<String> selectionArgsList = new ArrayList<String>();

        if (queryText != null && queryText.trim().length() > 0) {
            selectionParts.add("(" + NotePad.Notes.COLUMN_NAME_TITLE + " LIKE ? OR "
                    + NotePad.Notes.COLUMN_NAME_NOTE + " LIKE ?)");
            String pattern = "%" + queryText.trim() + "%";
            selectionArgsList.add(pattern);
            selectionArgsList.add(pattern);
        }

        if (mCurrentCategory != null) {
            if (mCurrentCategory.length() == 0) {
                selectionParts.add("(" + NotePad.Notes.COLUMN_NAME_CATEGORY + " IS NULL OR "
                        + NotePad.Notes.COLUMN_NAME_CATEGORY + " = '')");
            } else {
                selectionParts.add(NotePad.Notes.COLUMN_NAME_CATEGORY + " = ?");
                selectionArgsList.add(mCurrentCategory);
            }
        }

        String selection = null;
        String[] selectionArgs = null;
        if (!selectionParts.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < selectionParts.size(); i++) {
                if (i > 0) {
                    sb.append(" AND ");
                }
                sb.append(selectionParts.get(i));
            }
            selection = sb.toString();
            selectionArgs = selectionArgsList.toArray(new String[selectionArgsList.size()]);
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

        updateEmptyState();
    }

    /**
     * Shows a dynamic category filter dialog querying all non-empty user categories.
     */
    void showCategoryFilterDialog() {
        Cursor catCursor = getContentResolver().query(
                NotePad.Notes.CONTENT_URI,
                new String[] { NotePad.Notes.COLUMN_NAME_CATEGORY },
                null,
                null,
                NotePad.Notes.COLUMN_NAME_CATEGORY + " ASC"
        );

        final List<String> categories = new ArrayList<String>();
        if (catCursor != null) {
            try {
                while (catCursor.moveToNext()) {
                    String cat = catCursor.getString(0);
                    if (cat != null) {
                        cat = cat.trim();
                        if (cat.length() > 0 && !categories.contains(cat)) {
                            categories.add(cat);
                        }
                    }
                }
            } finally {
                catCursor.close();
            }
        }

        if (categories.isEmpty() && mCurrentCategory == null) {
            Toast.makeText(this, R.string.no_custom_categories, Toast.LENGTH_SHORT).show();
            return;
        }

        final List<String> items = new ArrayList<String>();
        items.add(getString(R.string.filter_category_all));
        items.addAll(categories);
        items.add(getString(R.string.filter_category_uncategorized));

        int checkedItem = 0;
        if (mCurrentCategory == null) {
            checkedItem = 0;
        } else if (mCurrentCategory.length() == 0) {
            checkedItem = items.size() - 1;
        } else {
            int idx = categories.indexOf(mCurrentCategory);
            checkedItem = (idx >= 0) ? idx + 1 : 0;
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.filter_category_title)
                .setSingleChoiceItems(items.toArray(new String[items.size()]), checkedItem,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                if (which == 0) {
                                    mCurrentCategory = null;
                                } else if (which == items.size() - 1) {
                                    mCurrentCategory = "";
                                } else {
                                    mCurrentCategory = categories.get(which - 1);
                                }
                                updateActivityTitle();
                                performQuery(mCurrentFilter);
                                dialog.dismiss();
                            }
                        })
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .show();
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
        } else if (id == R.id.menu_category_filter) {
            showCategoryFilterDialog();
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
