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

import android.app.AlertDialog;
import android.app.ListActivity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.view.ContextMenu;
import android.view.ContextMenu.ContextMenuInfo;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SearchView;
import android.widget.SimpleCursorAdapter;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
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
     * Local backup file name inside app private files directory.
     */
    public static final String BACKUP_FILE_NAME = "notepad_backup.json";

    /**
     * The columns needed by the cursor adapter
     */
    private static final String[] PROJECTION = new String[] {
            NotePad.Notes._ID,                          // 0
            NotePad.Notes.COLUMN_NAME_TITLE,            // 1
            NotePad.Notes.COLUMN_NAME_NOTE,             // 2
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,// 3
            NotePad.Notes.COLUMN_NAME_CATEGORY,         // 4
            NotePad.Notes.COLUMN_NAME_COLOR,            // 5
            NotePad.Notes.COLUMN_NAME_IS_PINNED         // 6
    };

    /**
     * Full projection used during JSON backup/restore operations.
     */
    private static final String[] BACKUP_PROJECTION = new String[] {
            NotePad.Notes._ID,                          // 0
            NotePad.Notes.COLUMN_NAME_TITLE,            // 1
            NotePad.Notes.COLUMN_NAME_NOTE,             // 2
            NotePad.Notes.COLUMN_NAME_CREATE_DATE,      // 3
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,// 4
            NotePad.Notes.COLUMN_NAME_CATEGORY,         // 5
            NotePad.Notes.COLUMN_NAME_COLOR,            // 6
            NotePad.Notes.COLUMN_NAME_IS_PINNED         // 7
    };

    /** The index of the columns */
    private static final int COLUMN_INDEX_ID = 0;
    private static final int COLUMN_INDEX_TITLE = 1;
    private static final int COLUMN_INDEX_NOTE = 2;
    private static final int COLUMN_INDEX_MODIFICATION_DATE = 3;
    private static final int COLUMN_INDEX_CATEGORY = 4;
    private static final int COLUMN_INDEX_COLOR = 5;
    private static final int COLUMN_INDEX_IS_PINNED = 6;

    private SimpleCursorAdapter mAdapter;
    private String mCurrentFilter = null;
    private String mCurrentCategory = null; // null = all, "" = uncategorized, non-empty = specific
    private String mSecondarySortOrder = NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " DESC";

    private TextView mEmptyTitleView;
    private TextView mEmptySubtitleView;
    private LinearLayout mCategoryChipsContainer;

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
     * Counts checked (☑) and total (☐ + ☑) todo items in a note body.
     *
     * @param noteText The note body text.
     * @return An int[2] array where [0] is checkedCount and [1] is totalCount.
     */
    static int[] countTodos(String noteText) {
        int checked = 0;
        int total = 0;
        if (noteText == null || noteText.length() == 0) {
            return new int[] { 0, 0 };
        }
        String[] lines = noteText.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("\u2610")) { // ☐
                total++;
            } else if (line.startsWith("\u2611")) { // ☑
                checked++;
                total++;
            }
        }
        return new int[] { checked, total };
    }

    /**
     * Applies dynamic per-note background color and matching subtle border to a card container.
     */
    void applyCardColor(View cardContainer, int color) {
        if (cardContainer == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(12f * density);

        int fillColor;
        int strokeColor;
        if (color == NotePad.Notes.COLOR_WARM_YELLOW) {
            fillColor = NotePad.Notes.COLOR_WARM_YELLOW;
            strokeColor = 0xFFF5E1A4;
        } else if (color == NotePad.Notes.COLOR_EYE_GREEN) {
            fillColor = NotePad.Notes.COLOR_EYE_GREEN;
            strokeColor = 0xFFB7E1CD;
        } else if (color == NotePad.Notes.COLOR_GEEK_BLUE) {
            fillColor = NotePad.Notes.COLOR_GEEK_BLUE;
            strokeColor = 0xFFBFDBFE;
        } else if (color == NotePad.Notes.COLOR_CORAL_PINK) {
            fillColor = NotePad.Notes.COLOR_CORAL_PINK;
            strokeColor = 0xFFFECDD3;
        } else {
            fillColor = NotePad.Notes.COLOR_DEFAULT_WHITE;
            strokeColor = 0xFFE5E8EF;
        }

        drawable.setColor(fillColor);
        drawable.setStroke(Math.max(1, (int) (1f * density)), strokeColor);
        cardContainer.setBackgroundDrawable(drawable);
    }

    /**
     * Styles the todo progress badge with soft green when all tasks are done, or warm amber otherwise.
     */
    private void applyTodoBadgeStyle(TextView badgeView, boolean allCompleted) {
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(10f * density);
        if (allCompleted) {
            bg.setColor(0xFFDCFCE7);
            bg.setStroke(Math.max(1, (int) (1f * density)), 0xFF86EFAC);
            badgeView.setTextColor(0xFF15803D);
        } else {
            bg.setColor(0xFFFEF3C7);
            bg.setStroke(Math.max(1, (int) (1f * density)), 0xFFFDE68A);
            badgeView.setTextColor(0xFFB45309);
        }
        badgeView.setBackgroundDrawable(bg);
    }

    /**
     * onCreate is called when Android starts this Activity from scratch.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Sets up modern layout with category bar, ListView, empty state view, and FAB
        setContentView(R.layout.notes_list);

        // The user does not need to hold down the key to use menu shortcuts.
        setDefaultKeyMode(DEFAULT_KEYS_SHORTCUT);

        // Gets the intent that started this Activity.
        Intent intent = getIntent();
        if (intent.getData() == null) {
            intent.setData(NotePad.Notes.CONTENT_URI);
        }

        // Configure empty state views and category capsule container
        mEmptyTitleView = (TextView) findViewById(R.id.empty_title);
        mEmptySubtitleView = (TextView) findViewById(R.id.empty_subtitle);
        mCategoryChipsContainer = (LinearLayout) findViewById(R.id.category_chips_container);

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
                final String rawNote = cursor.getString(COLUMN_INDEX_NOTE);
                final String category = cursor.getString(COLUMN_INDEX_CATEGORY);
                final int noteColor = cursor.isNull(COLUMN_INDEX_COLOR)
                        ? NotePad.Notes.COLOR_DEFAULT_WHITE
                        : cursor.getInt(COLUMN_INDEX_COLOR);
                final boolean isPinned = !cursor.isNull(COLUMN_INDEX_IS_PINNED)
                        && cursor.getInt(COLUMN_INDEX_IS_PINNED) != 0;

                // 1. Section Header: Pinned section ("📌 置顶笔记") vs Month group header
                TextView monthHeaderView = (TextView) view.findViewById(R.id.text_month_header);
                long modified = cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
                Date noteDate = new Date(modified);
                String currentMonth = monthFormat.format(noteDate);

                int position = cursor.getPosition();
                boolean showHeader = false;
                String headerText = "";

                if (isPinned) {
                    if (position == 0) {
                        showHeader = true;
                        headerText = getString(R.string.pinned_section_header);
                    }
                } else if (mSecondarySortOrder != null
                        && mSecondarySortOrder.startsWith(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE)) {
                    if (position == 0) {
                        showHeader = true;
                        headerText = currentMonth;
                    } else {
                        try {
                            if (cursor.moveToPrevious()) {
                                boolean prevPinned = !cursor.isNull(COLUMN_INDEX_IS_PINNED)
                                        && cursor.getInt(COLUMN_INDEX_IS_PINNED) != 0;
                                long prevModified = cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
                                String prevMonth = monthFormat.format(new Date(prevModified));
                                if (prevPinned || !currentMonth.equals(prevMonth)) {
                                    showHeader = true;
                                    headerText = currentMonth;
                                }
                            } else {
                                showHeader = true;
                                headerText = currentMonth;
                            }
                        } finally {
                            cursor.moveToPosition(position);
                        }
                    }
                }

                if (monthHeaderView != null) {
                    if (showHeader) {
                        monthHeaderView.setText(headerText);
                        monthHeaderView.setVisibility(View.VISIBLE);
                    } else {
                        monthHeaderView.setVisibility(View.GONE);
                    }
                }

                // 2. Per-note card background tinting
                View cardContainer = view.findViewById(R.id.card_container);
                applyCardColor(cardContainer, noteColor);

                // 3. Title (@android:id/text1) with search highlight
                TextView titleView = (TextView) view.findViewById(android.R.id.text1);
                if (titleView != null) {
                    titleView.setText(highlightText(noteTitle, mCurrentFilter));
                }

                // 4. Content summary (@+id/text_content) with search highlight
                TextView contentView = (TextView) view.findViewById(R.id.text_content);
                if (contentView != null) {
                    String summary = rawNote;
                    if (summary != null) {
                        summary = summary.replaceAll("[\\r\\n]+", " ").trim();
                    }
                    if (summary != null && summary.length() > 0) {
                        contentView.setText(highlightText(summary, mCurrentFilter));
                    } else {
                        contentView.setText(R.string.empty_note_content);
                    }
                }

                // 5. Timestamp (@+id/text_time)
                TextView timeView = (TextView) view.findViewById(R.id.text_time);
                if (timeView != null) {
                    timeView.setText(timeFormat.format(noteDate));
                }

                // 6. Category badge (@+id/text_category_badge)
                TextView categoryBadge = (TextView) view.findViewById(R.id.text_category_badge);
                if (categoryBadge != null) {
                    if (category != null && category.trim().length() > 0) {
                        categoryBadge.setText(category.trim());
                        categoryBadge.setVisibility(View.VISIBLE);
                    } else {
                        categoryBadge.setVisibility(View.GONE);
                    }
                }

                // 7. Todo completion progress badge (@+id/text_todo_badge)
                TextView todoBadge = (TextView) view.findViewById(R.id.text_todo_badge);
                if (todoBadge != null) {
                    int[] counts = countTodos(rawNote);
                    int checkedCount = counts[0];
                    int totalCount = counts[1];
                    if (totalCount > 0) {
                        todoBadge.setText(String.format(
                                getString(R.string.todo_badge_format), checkedCount, totalCount));
                        applyTodoBadgeStyle(todoBadge, checkedCount == totalCount);
                        todoBadge.setVisibility(View.VISIBLE);
                    } else {
                        todoBadge.setVisibility(View.GONE);
                    }
                }

                // 8. Card right-side Pin toggle button (@+id/btn_item_pin)
                ImageButton btnPin = (ImageButton) view.findViewById(R.id.btn_item_pin);
                if (btnPin != null) {
                    btnPin.setImageResource(isPinned
                            ? R.drawable.ic_pin_active
                            : R.drawable.ic_pin_inactive);
                    btnPin.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            toggleNotePin(noteId, !isPinned);
                        }
                    });
                    btnPin.setFocusable(false);
                    btnPin.setFocusableInTouchMode(false);
                }
            }
        };

        // Sets the ListView's adapter to be the cursor adapter that was just created.
        setListAdapter(mAdapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshCategoryFilterBar();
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
     * Dynamically populates the persistent horizontal category capsule bar at the top of the screen.
     */
    void refreshCategoryFilterBar() {
        if (mCategoryChipsContainer == null) {
            return;
        }
        mCategoryChipsContainer.removeAllViews();

        Cursor catCursor = getContentResolver().query(
                NotePad.Notes.CONTENT_URI,
                new String[] { NotePad.Notes.COLUMN_NAME_CATEGORY },
                null,
                null,
                NotePad.Notes.COLUMN_NAME_CATEGORY + " ASC"
        );

        final List<String> customCategories = new ArrayList<String>();
        boolean hasUncategorized = false;
        if (catCursor != null) {
            try {
                while (catCursor.moveToNext()) {
                    String cat = catCursor.getString(0);
                    if (cat == null || cat.trim().length() == 0) {
                        hasUncategorized = true;
                    } else {
                        String trimmed = cat.trim();
                        if (!customCategories.contains(trimmed)) {
                            customCategories.add(trimmed);
                        }
                    }
                }
            } finally {
                catCursor.close();
            }
        }

        // If the currently selected custom category no longer exists in the database, reset to All
        if (mCurrentCategory != null && mCurrentCategory.length() > 0
                && !customCategories.contains(mCurrentCategory)) {
            mCurrentCategory = null;
            updateActivityTitle();
        }

        // 1. Always add "All Notes" capsule
        addCategoryCapsule(getString(R.string.filter_category_all), null, mCurrentCategory == null);

        // 2. Add each custom category capsule
        for (int i = 0; i < customCategories.size(); i++) {
            String catName = customCategories.get(i);
            boolean isSelected = (mCurrentCategory != null && mCurrentCategory.equals(catName));
            addCategoryCapsule(catName, catName, isSelected);
        }

        // 3. Add "Uncategorized" capsule when custom categories exist or uncategorized filter is active
        if (!customCategories.isEmpty() || hasUncategorized || "".equals(mCurrentCategory)) {
            boolean isUncatSelected = (mCurrentCategory != null && mCurrentCategory.length() == 0);
            addCategoryCapsule(getString(R.string.filter_category_uncategorized), "", isUncatSelected);
        }
    }

    /**
     * Creates and adds a single interactive category capsule view to the horizontal filter bar.
     */
    private void addCategoryCapsule(String label, final String categoryValue, boolean isSelected) {
        float density = getResources().getDisplayMetrics().density;
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(13f);
        chip.setSingleLine(true);

        int hPad = (int) (14f * density);
        int vPad = (int) (5f * density);
        chip.setPadding(hPad, vPad, hPad, vPad);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(16f * density);

        if (isSelected) {
            bg.setColor(0xFF2563EB);
            chip.setTextColor(0xFFFFFFFF);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
        } else {
            bg.setColor(0xFFFFFFFF);
            bg.setStroke(Math.max(1, (int) (1f * density)), 0xFFD8E0EA);
            chip.setTextColor(0xFF475569);
            chip.setTypeface(Typeface.DEFAULT);
        }
        chip.setBackgroundDrawable(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.rightMargin = (int) (8f * density);

        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setCategoryFilter(categoryValue);
            }
        });

        mCategoryChipsContainer.addView(chip, lp);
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
     * Sets current category filter, updates the capsule bar, and refreshes the list query.
     */
    void setCategoryFilter(String category) {
        mCurrentCategory = category;
        updateActivityTitle();
        refreshCategoryFilterBar();
        performQuery(mCurrentFilter);
    }

    /**
     * Gets active category filter.
     */
    String getCurrentCategory() {
        return mCurrentCategory;
    }

    /**
     * Builds the full SQL ORDER BY clause with pinned notes always prioritized first.
     */
    private String buildEffectiveSortOrder() {
        String secondary = (mSecondarySortOrder != null && mSecondarySortOrder.length() > 0)
                ? mSecondarySortOrder
                : (NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " DESC");
        return NotePad.Notes.COLUMN_NAME_IS_PINNED + " DESC, " + secondary;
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
                buildEffectiveSortOrder()
        );

        if (mAdapter != null) {
            mAdapter.changeCursor(cursor);
        } else if (cursor != null) {
            cursor.close();
        }

        updateEmptyState();
    }

    /**
     * Toggles the pinned status of a note and refreshes the list.
     */
    void toggleNotePin(long noteId, boolean pin) {
        Uri noteUri = ContentUris.withAppendedId(getIntent().getData(), noteId);
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, pin ? 1 : 0);
        getContentResolver().update(noteUri, values, null, null);
        performQuery(mCurrentFilter);
        Toast.makeText(this, pin ? R.string.note_pinned : R.string.note_unpinned,
                Toast.LENGTH_SHORT).show();
    }

    /**
     * Shares a single note's title, category, and content via system ACTION_SEND chooser.
     */
    void shareNote(String title, String content, String category) {
        StringBuilder sb = new StringBuilder();
        if (title != null && title.trim().length() > 0) {
            sb.append("【").append(title.trim()).append("】");
        }
        if (category != null && category.trim().length() > 0) {
            sb.append(" #").append(category.trim());
        }
        if (sb.length() > 0) {
            sb.append("\n\n");
        }
        if (content != null) {
            sb.append(content);
        }

        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        if (title != null) {
            sendIntent.putExtra(Intent.EXTRA_SUBJECT, title);
        }
        sendIntent.putExtra(Intent.EXTRA_TEXT, sb.toString());
        startActivity(Intent.createChooser(sendIntent, getString(R.string.menu_share)));
    }

    /**
     * Serializes all notes in the database into a JSON string.
     */
    String exportNotesToJsonString() throws JSONException {
        Cursor cursor = getContentResolver().query(
                NotePad.Notes.CONTENT_URI,
                BACKUP_PROJECTION,
                null,
                null,
                NotePad.Notes.COLUMN_NAME_CREATE_DATE + " ASC"
        );

        JSONArray notesArray = new JSONArray();
        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    JSONObject obj = new JSONObject();
                    obj.put(NotePad.Notes.COLUMN_NAME_TITLE, cursor.getString(1));
                    obj.put(NotePad.Notes.COLUMN_NAME_NOTE, cursor.getString(2));
                    obj.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, cursor.getLong(3));
                    obj.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, cursor.getLong(4));
                    obj.put(NotePad.Notes.COLUMN_NAME_CATEGORY,
                            cursor.isNull(5) ? "" : cursor.getString(5));
                    obj.put(NotePad.Notes.COLUMN_NAME_COLOR,
                            cursor.isNull(6) ? NotePad.Notes.COLOR_DEFAULT_WHITE : cursor.getInt(6));
                    obj.put(NotePad.Notes.COLUMN_NAME_IS_PINNED,
                            cursor.isNull(7) ? 0 : cursor.getInt(7));
                    notesArray.put(obj);
                }
            } finally {
                cursor.close();
            }
        }

        JSONObject root = new JSONObject();
        root.put("version", 4);
        root.put("exportedAt", System.currentTimeMillis());
        root.put("notes", notesArray);
        return root.toString(2);
    }

    /**
     * Writes all notes in the database to the local JSON backup file.
     *
     * @return Number of notes backed up, or -1 on error.
     */
    int backupNotesToFile() {
        try {
            String json = exportNotesToJsonString();
            JSONObject root = new JSONObject(json);
            JSONArray notes = root.getJSONArray("notes");

            File backupFile = new File(getFilesDir(), BACKUP_FILE_NAME);
            FileOutputStream fos = new FileOutputStream(backupFile);
            OutputStreamWriter writer = new OutputStreamWriter(fos, "UTF-8");
            try {
                writer.write(json);
                writer.flush();
            } finally {
                writer.close();
                fos.close();
            }
            return notes.length();
        } catch (Exception e) {
            Log.e(TAG, "Failed to backup notes to JSON", e);
            return -1;
        }
    }

    /**
     * Restores/merges notes from a JSON backup string without destroying non-conflicting existing notes.
     *
     * @param json The JSON backup string.
     * @return Number of notes restored or updated, or -1 on error.
     */
    int restoreNotesFromJsonString(String json) {
        if (json == null || json.trim().length() == 0) {
            return -1;
        }
        try {
            JSONObject root = new JSONObject(json);
            JSONArray notesArray = root.getJSONArray("notes");
            int restoredCount = 0;

            for (int i = 0; i < notesArray.length(); i++) {
                JSONObject item = notesArray.getJSONObject(i);
                String title = item.optString(NotePad.Notes.COLUMN_NAME_TITLE, "");
                String note = item.optString(NotePad.Notes.COLUMN_NAME_NOTE, "");
                long created = item.optLong(NotePad.Notes.COLUMN_NAME_CREATE_DATE,
                        System.currentTimeMillis());
                long modified = item.optLong(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, created);
                String category = item.optString(NotePad.Notes.COLUMN_NAME_CATEGORY, "");
                int color = item.optInt(NotePad.Notes.COLUMN_NAME_COLOR,
                        NotePad.Notes.COLOR_DEFAULT_WHITE);
                int isPinned = item.optInt(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);

                ContentValues values = new ContentValues();
                values.put(NotePad.Notes.COLUMN_NAME_TITLE, title);
                values.put(NotePad.Notes.COLUMN_NAME_NOTE, note);
                values.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, created);
                values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, modified);
                values.put(NotePad.Notes.COLUMN_NAME_CATEGORY, category);
                values.put(NotePad.Notes.COLUMN_NAME_COLOR, color);
                values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, isPinned);

                // Check if a note with the same creation date and title already exists
                Cursor existing = getContentResolver().query(
                        NotePad.Notes.CONTENT_URI,
                        new String[] { NotePad.Notes._ID },
                        NotePad.Notes.COLUMN_NAME_CREATE_DATE + " = ? AND "
                                + NotePad.Notes.COLUMN_NAME_TITLE + " = ?",
                        new String[] { String.valueOf(created), title },
                        null
                );
                long existingId = -1;
                if (existing != null) {
                    try {
                        if (existing.moveToFirst()) {
                            existingId = existing.getLong(0);
                        }
                    } finally {
                        existing.close();
                    }
                }

                if (existingId > 0) {
                    Uri updateUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, existingId);
                    getContentResolver().update(updateUri, values, null, null);
                } else {
                    getContentResolver().insert(NotePad.Notes.CONTENT_URI, values);
                }
                restoredCount++;
            }

            refreshCategoryFilterBar();
            performQuery(mCurrentFilter);
            return restoredCount;
        } catch (Exception e) {
            Log.e(TAG, "Failed to restore notes from JSON", e);
            return -1;
        }
    }

    /**
     * Reads the local JSON backup file and restores all notes.
     *
     * @return Number of notes restored, -2 if file does not exist, or -1 on error.
     */
    int restoreNotesFromFile() {
        File backupFile = new File(getFilesDir(), BACKUP_FILE_NAME);
        if (!backupFile.exists()) {
            return -2;
        }
        try {
            FileInputStream fis = new FileInputStream(backupFile);
            BufferedReader reader = new BufferedReader(new InputStreamReader(fis, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            } finally {
                reader.close();
                fis.close();
            }
            return restoreNotesFromJsonString(sb.toString());
        } catch (IOException e) {
            Log.e(TAG, "Failed to read backup file", e);
            return -1;
        }
    }

    /**
     * Displays the local JSON backup & restore dialog.
     */
    void showBackupRestoreDialog() {
        String[] options = new String[] {
                getString(R.string.backup_action_export),
                getString(R.string.backup_action_import),
                getString(R.string.backup_action_copy_json)
        };

        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_backup_title)
                .setItems(options, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            int count = backupNotesToFile();
                            if (count >= 0) {
                                Toast.makeText(NotesList.this,
                                        String.format(getString(R.string.backup_success_format), count),
                                        Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(NotesList.this,
                                        R.string.backup_error, Toast.LENGTH_SHORT).show();
                            }
                        } else if (which == 1) {
                            int count = restoreNotesFromFile();
                            if (count >= 0) {
                                Toast.makeText(NotesList.this,
                                        String.format(getString(R.string.restore_success_format), count),
                                        Toast.LENGTH_SHORT).show();
                            } else if (count == -2) {
                                Toast.makeText(NotesList.this,
                                        R.string.restore_file_not_found, Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(NotesList.this,
                                        R.string.backup_error, Toast.LENGTH_SHORT).show();
                            }
                        } else if (which == 2) {
                            try {
                                String json = exportNotesToJsonString();
                                JSONObject root = new JSONObject(json);
                                int count = root.getJSONArray("notes").length();
                                ClipboardManager clipboard = (ClipboardManager)
                                        getSystemService(Context.CLIPBOARD_SERVICE);
                                clipboard.setPrimaryClip(ClipData.newPlainText("NotePadBackup", json));
                                Toast.makeText(NotesList.this,
                                        String.format(getString(R.string.backup_copied_toast), count),
                                        Toast.LENGTH_SHORT).show();
                            } catch (Exception e) {
                                Log.e(TAG, "Failed to copy backup JSON", e);
                                Toast.makeText(NotesList.this,
                                        R.string.backup_error, Toast.LENGTH_SHORT).show();
                            }
                        }
                    }
                })
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .show();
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
                                String selected;
                                if (which == 0) {
                                    selected = null;
                                } else if (which == items.size() - 1) {
                                    selected = "";
                                } else {
                                    selected = categories.get(which - 1);
                                }
                                setCategoryFilter(selected);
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
     * Deletes a note directly by row ID and refreshes the current query and category bar.
     */
    void deleteNoteById(long noteId) {
        Uri noteUri = ContentUris.withAppendedId(getIntent().getData(), noteId);
        getContentResolver().delete(noteUri, null, null);
        refreshCategoryFilterBar();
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
        } else if (id == R.id.menu_backup_restore) {
            showBackupRestoreDialog();
            return true;
        } else if (id == R.id.menu_paste) {
            startActivity(new Intent(Intent.ACTION_PASTE, getIntent().getData()));
            return true;
        } else if (id == R.id.menu_sort_modified) {
            mSecondarySortOrder = NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " DESC";
            performQuery(mCurrentFilter);
            return true;
        } else if (id == R.id.menu_sort_created) {
            mSecondarySortOrder = NotePad.Notes.COLUMN_NAME_CREATE_DATE + " DESC";
            performQuery(mCurrentFilter);
            return true;
        } else if (id == R.id.menu_sort_title) {
            mSecondarySortOrder = NotePad.Notes.COLUMN_NAME_TITLE + " COLLATE LOCALIZED ASC";
            performQuery(mCurrentFilter);
            return true;
        } else if (id == R.id.menu_sort_color) {
            mSecondarySortOrder = NotePad.Notes.COLUMN_NAME_COLOR + " ASC, "
                    + NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " DESC";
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

        boolean isPinned = !cursor.isNull(COLUMN_INDEX_IS_PINNED)
                && cursor.getInt(COLUMN_INDEX_IS_PINNED) != 0;
        MenuItem pinItem = menu.findItem(R.id.context_pin);
        if (pinItem != null) {
            pinItem.setTitle(isPinned ? R.string.menu_unpin : R.string.menu_pin);
        }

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
        Cursor cursor = (Cursor) getListAdapter().getItem(info.position);

        int id = item.getItemId();
        if (id == R.id.context_open) {
            startActivity(new Intent(Intent.ACTION_EDIT, noteUri));
            return true;
        } else if (id == R.id.context_pin) {
            boolean currentlyPinned = cursor != null
                    && !cursor.isNull(COLUMN_INDEX_IS_PINNED)
                    && cursor.getInt(COLUMN_INDEX_IS_PINNED) != 0;
            toggleNotePin(info.id, !currentlyPinned);
            return true;
        } else if (id == R.id.context_share) {
            if (cursor != null) {
                shareNote(
                        cursor.getString(COLUMN_INDEX_TITLE),
                        cursor.getString(COLUMN_INDEX_NOTE),
                        cursor.getString(COLUMN_INDEX_CATEGORY)
                );
            }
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
            String title = (cursor != null) ? cursor.getString(COLUMN_INDEX_TITLE) : "";
            confirmAndDeleteNote(info.id, title);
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
