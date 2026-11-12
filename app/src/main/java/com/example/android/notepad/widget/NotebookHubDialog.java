/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.example.android.notepad.widget;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.example.android.notepad.NotePad;
import com.example.android.notepad.NotesList;
import com.example.android.notepad.R;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ColorOS-inspired grouped card Notebook Hub dialog for switching notebooks,
 * creating new notebooks, and navigating to Archived / Recently Deleted spaces.
 */
public final class NotebookHubDialog {

    public static final String PREFS_NOTEBOOKS = "notepad_notebooks";
    private static final String KEY_CUSTOM_NOTEBOOKS = "custom_notebooks_json";

    public interface OnNotebookSelectedListener {
        void onSelectAllNotes();
        void onSelectNotebook(String categoryName);
        void onSelectWorkspace(int workspace);
        void onNotebookCreated(String categoryName);
    }

    private NotebookHubDialog() {}

    /**
     * Reads custom notebook names persisted in SharedPreferences.
     */
    public static List<String> getSavedNotebooks(Context context) {
        List<String> result = new ArrayList<String>();
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NOTEBOOKS, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_CUSTOM_NOTEBOOKS, "");
        if (!TextUtils.isEmpty(raw)) {
            try {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    String item = array.optString(i, "").trim();
                    if (item.length() > 0 && !result.contains(item)) {
                        result.add(item);
                    }
                }
            } catch (Exception ignored) {}
        }
        return result;
    }

    /**
     * Persists a custom notebook name in SharedPreferences if not already stored.
     */
    public static boolean saveCustomNotebook(Context context, String name) {
        if (name == null) {
            return false;
        }
        String trimmed = name.trim();
        if (trimmed.length() == 0) {
            return false;
        }
        List<String> existing = getSavedNotebooks(context);
        if (existing.contains(trimmed)) {
            return false;
        }
        existing.add(trimmed);
        JSONArray array = new JSONArray();
        for (String item : existing) {
            array.put(item);
        }
        context.getSharedPreferences(PREFS_NOTEBOOKS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CUSTOM_NOTEBOOKS, array.toString())
                .apply();
        return true;
    }

    /**
     * Returns merged list of all active custom notebooks (DB distinct categories + saved custom notebooks).
     */
    public static List<String> getMergedNotebooks(Context context, ContentResolver resolver) {
        List<String> merged = new ArrayList<String>(getSavedNotebooks(context));
        Cursor catCursor = resolver.query(
                NotePad.Notes.CONTENT_URI,
                new String[] { NotePad.Notes.COLUMN_NAME_CATEGORY },
                "(" + NotePad.Notes.COLUMN_NAME_STATUS + " IS NULL OR "
                        + NotePad.Notes.COLUMN_NAME_STATUS + " = " + NotePad.Notes.STATUS_ACTIVE + ")",
                null,
                NotePad.Notes.COLUMN_NAME_CATEGORY + " ASC"
        );
        if (catCursor != null) {
            try {
                while (catCursor.moveToNext()) {
                    String cat = catCursor.getString(0);
                    if (cat != null) {
                        cat = cat.trim();
                        if (cat.length() > 0 && !merged.contains(cat)) {
                            merged.add(cat);
                        }
                    }
                }
            } finally {
                catCursor.close();
            }
        }
        Collections.sort(merged, new Comparator<String>() {
            @Override
            public int compare(String lhs, String rhs) {
                return lhs.compareToIgnoreCase(rhs);
            }
        });
        return merged;
    }

    public static void show(final Activity activity,
                            final int currentWorkspace,
                            final String currentCategory,
                            final OnNotebookSelectedListener listener) {
        ContentResolver resolver = activity.getContentResolver();
        int activeTotal = 0;
        int uncategorizedActive = 0;
        int archivedCount = 0;
        int trashedCount = 0;
        Map<String, Integer> categoryCounts = new HashMap<String, Integer>();

        Cursor cursor = resolver.query(
                NotePad.Notes.CONTENT_URI,
                new String[] { NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.COLUMN_NAME_CATEGORY },
                null,
                null,
                null
        );
        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    int status = cursor.isNull(0) ? NotePad.Notes.STATUS_ACTIVE : cursor.getInt(0);
                    String cat = cursor.isNull(1) ? "" : cursor.getString(1);
                    cat = (cat != null) ? cat.trim() : "";

                    if (status == NotePad.Notes.STATUS_ARCHIVED) {
                        archivedCount++;
                    } else if (status == NotePad.Notes.STATUS_TRASHED) {
                        trashedCount++;
                    } else {
                        activeTotal++;
                        if (cat.length() == 0) {
                            uncategorizedActive++;
                        } else {
                            Integer prev = categoryCounts.get(cat);
                            categoryCounts.put(cat, (prev == null ? 1 : prev + 1));
                        }
                    }
                }
            } finally {
                cursor.close();
            }
        }

        final List<String> customNotebooks = getMergedNotebooks(activity, resolver);

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        final float density = activity.getResources().getDisplayMetrics().density;

        // Outer sheet container
        LinearLayout sheetRoot = new LinearLayout(activity);
        sheetRoot.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setShape(GradientDrawable.RECTANGLE);
        sheetBg.setCornerRadius(18 * density);
        sheetBg.setColor(0xFFF5F6F8);
        sheetRoot.setBackgroundDrawable(sheetBg);
        int sheetPad = (int) (16 * density);
        sheetRoot.setPadding(sheetPad, (int) (14 * density), sheetPad, sheetPad);

        // Header Bar: Close button + "笔记本" title
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, 0, 0, (int) (12 * density));

        TextView btnClose = new TextView(activity);
        btnClose.setText(R.string.batch_action_close);
        btnClose.setTextColor(0xFF475569);
        btnClose.setTextSize(18);
        btnClose.setGravity(Gravity.CENTER);
        int closeSize = (int) (32 * density);
        GradientDrawable closeBg = new GradientDrawable();
        closeBg.setShape(GradientDrawable.OVAL);
        closeBg.setColor(0xFFE2E8F0);
        btnClose.setBackgroundDrawable(closeBg);
        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        headerRow.addView(btnClose, new LinearLayout.LayoutParams(closeSize, closeSize));

        TextView titleView = new TextView(activity);
        titleView.setText(R.string.notebook_hub_title);
        titleView.setTextColor(0xFF0F172A);
        titleView.setTextSize(18);
        titleView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        titleLp.leftMargin = (int) (12 * density);
        headerRow.addView(titleView, titleLp);

        sheetRoot.addView(headerRow);

        // Scrollable card groups
        ScrollView scrollView = new ScrollView(activity);
        scrollView.setVerticalScrollBarEnabled(false);
        LinearLayout contentStack = new LinearLayout(activity);
        contentStack.setOrientation(LinearLayout.VERTICAL);

        // 1. Top Summary Card: All Notes
        LinearLayout allCard = createCardContainer(activity, density);
        boolean isAllSelected = (currentWorkspace == NotesList.WORKSPACE_ACTIVE && currentCategory == null);
        allCard.addView(createHubRow(
                activity,
                density,
                "📄  " + activity.getString(R.string.notebook_hub_all),
                activeTotal,
                isAllSelected,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (listener != null) {
                            listener.onSelectAllNotes();
                        }
                    }
                }
        ));
        contentStack.addView(allCard);

        // 2. "我的笔记本" Section Header with "新建" Action
        LinearLayout mySectionHeader = new LinearLayout(activity);
        mySectionHeader.setOrientation(LinearLayout.HORIZONTAL);
        mySectionHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        secLp.topMargin = (int) (16 * density);
        secLp.bottomMargin = (int) (8 * density);
        mySectionHeader.setPadding((int) (4 * density), 0, (int) (4 * density), 0);

        TextView myHeaderLabel = new TextView(activity);
        myHeaderLabel.setText(R.string.notebook_hub_my_notebooks);
        myHeaderLabel.setTextColor(0xFF64748B);
        myHeaderLabel.setTextSize(13);
        myHeaderLabel.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        mySectionHeader.addView(myHeaderLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView btnNewNotebook = new TextView(activity);
        btnNewNotebook.setText(R.string.notebook_hub_new_btn);
        btnNewNotebook.setTextColor(0xFF2563EB);
        btnNewNotebook.setTextSize(13);
        btnNewNotebook.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        btnNewNotebook.setBackgroundResource(R.drawable.bg_category_chip);
        btnNewNotebook.setPadding((int) (10 * density), (int) (4 * density),
                (int) (10 * density), (int) (4 * density));
        btnNewNotebook.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCreateNotebookDialog(activity, customNotebooks, new OnNotebookCreatedCallback() {
                    @Override
                    public void onCreated(String name) {
                        dialog.dismiss();
                        if (listener != null) {
                            listener.onNotebookCreated(name);
                        }
                    }
                });
            }
        });
        mySectionHeader.addView(btnNewNotebook);
        contentStack.addView(mySectionHeader, secLp);

        // 3. Custom Notebooks Group Card
        LinearLayout notebooksCard = createCardContainer(activity, density);
        if (customNotebooks.isEmpty()) {
            TextView emptyRow = new TextView(activity);
            emptyRow.setText(R.string.notebook_hub_no_custom);
            emptyRow.setTextColor(0xFF94A3B8);
            emptyRow.setTextSize(13);
            emptyRow.setPadding((int) (14 * density), (int) (14 * density),
                    (int) (14 * density), (int) (14 * density));
            notebooksCard.addView(emptyRow);
        } else {
            for (int i = 0; i < customNotebooks.size(); i++) {
                final String notebookName = customNotebooks.get(i);
                Integer countObj = categoryCounts.get(notebookName);
                int count = (countObj != null) ? countObj : 0;
                boolean isSelected = (currentWorkspace == NotesList.WORKSPACE_ACTIVE
                        && notebookName.equals(currentCategory));
                if (i > 0) {
                    notebooksCard.addView(createHairline(activity, density));
                }
                notebooksCard.addView(createHubRow(
                        activity,
                        density,
                        "📒  " + notebookName,
                        count,
                        isSelected,
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                dialog.dismiss();
                                if (listener != null) {
                                    listener.onSelectNotebook(notebookName);
                                }
                            }
                        }
                ));
            }
        }
        contentStack.addView(notebooksCard);

        // 4. System Lifecycle Spaces Group Card: Uncategorized / Archived / Recently Deleted
        LinearLayout systemCard = createCardContainer(activity, density);
        LinearLayout.LayoutParams sysLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sysLp.topMargin = (int) (16 * density);

        boolean isUncatSelected = (currentWorkspace == NotesList.WORKSPACE_ACTIVE
                && "".equals(currentCategory));
        systemCard.addView(createHubRow(
                activity,
                density,
                "📄  " + activity.getString(R.string.notebook_hub_uncategorized),
                uncategorizedActive,
                isUncatSelected,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (listener != null) {
                            listener.onSelectNotebook("");
                        }
                    }
                }
        ));
        systemCard.addView(createHairline(activity, density));

        boolean isArchivedSelected = (currentWorkspace == NotesList.WORKSPACE_ARCHIVED);
        systemCard.addView(createHubRow(
                activity,
                density,
                "📦  " + activity.getString(R.string.notebook_hub_archived),
                archivedCount,
                isArchivedSelected,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (listener != null) {
                            listener.onSelectWorkspace(NotesList.WORKSPACE_ARCHIVED);
                        }
                    }
                }
        ));
        systemCard.addView(createHairline(activity, density));

        boolean isTrashedSelected = (currentWorkspace == NotesList.WORKSPACE_TRASHED);
        systemCard.addView(createHubRow(
                activity,
                density,
                "🗑️  " + activity.getString(R.string.notebook_hub_trashed),
                trashedCount,
                isTrashedSelected,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (listener != null) {
                            listener.onSelectWorkspace(NotesList.WORKSPACE_TRASHED);
                        }
                    }
                }
        ));

        contentStack.addView(systemCard, sysLp);
        scrollView.addView(contentStack);

        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int maxScrollHeight = (int) (dm.heightPixels * 0.72f);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sheetRoot.addView(scrollView, scrollLp);

        dialog.setContentView(sheetRoot);

        if (dialog.getWindow() != null) {
            WindowManager.LayoutParams wlp = dialog.getWindow().getAttributes();
            wlp.width = (int) (dm.widthPixels * 0.92f);
            wlp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            dialog.getWindow().setAttributes(wlp);
        }

        // Constrain height after layout if content exceeds 72% of screen height
        if (customNotebooks.size() > 5) {
            scrollView.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, maxScrollHeight));
        }

        dialog.show();
    }

    private interface OnNotebookCreatedCallback {
        void onCreated(String name);
    }

    private static void showCreateNotebookDialog(final Activity activity,
                                                 final List<String> existingNotebooks,
                                                 final OnNotebookCreatedCallback callback) {
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        float density = activity.getResources().getDisplayMetrics().density;
        int padH = (int) (20 * density);
        int padV = (int) (10 * density);
        container.setPadding(padH, padV, padH, padV);

        final EditText input = new EditText(activity);
        input.setHint(R.string.notebook_new_dialog_hint);
        input.setSingleLine(true);
        container.addView(input);

        new AlertDialog.Builder(activity)
                .setTitle(R.string.notebook_new_dialog_title)
                .setView(container)
                .setPositiveButton(R.string.button_ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String name = input.getText().toString().trim();
                        if (name.length() == 0) {
                            Toast.makeText(activity, R.string.notebook_new_empty_error,
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        boolean created = saveCustomNotebook(activity, name);
                        if (created && !existingNotebooks.contains(name)) {
                            Toast.makeText(activity,
                                    activity.getString(R.string.notebook_new_created_toast, name),
                                    Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(activity,
                                    activity.getString(R.string.notebook_new_exists_toast, name),
                                    Toast.LENGTH_SHORT).show();
                        }
                        callback.onCreated(name);
                    }
                })
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .show();
    }

    private static LinearLayout createCardContainer(Context context, float density) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(14 * density);
        bg.setColor(0xFFFFFFFF);
        bg.setStroke(Math.max(1, (int) (1 * density)), 0xFFE2E8F0);
        card.setBackgroundDrawable(bg);
        return card;
    }

    private static View createHairline(Context context, float density) {
        View line = new View(context);
        line.setBackgroundColor(0xFFF1F5F9);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, (int) (1 * density)));
        lp.leftMargin = (int) (14 * density);
        lp.rightMargin = (int) (14 * density);
        line.setLayoutParams(lp);
        return line;
    }

    private static LinearLayout createHubRow(Context context,
                                             float density,
                                             String title,
                                             int count,
                                             boolean isSelected,
                                             View.OnClickListener onClickListener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = (int) (14 * density);
        int padV = (int) (13 * density);
        row.setPadding(padH, padV, padH, padV);
        if (isSelected) {
            row.setBackgroundColor(0xFFEFF6FF);
        }

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextSize(15);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setTextColor(isSelected ? 0xFF2563EB : 0xFF0F172A);
        titleView.setTypeface(Typeface.create(Typeface.DEFAULT,
                isSelected ? Typeface.BOLD : Typeface.NORMAL));
        row.addView(titleView, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView countView = new TextView(context);
        countView.setText(context.getString(R.string.notebook_hub_count_format, count));
        countView.setTextSize(14);
        countView.setTextColor(isSelected ? 0xFF2563EB : 0xFF94A3B8);
        countView.setTypeface(Typeface.create(Typeface.DEFAULT,
                isSelected ? Typeface.BOLD : Typeface.NORMAL));
        row.addView(countView);

        row.setClickable(true);
        row.setOnClickListener(onClickListener);
        return row;
    }
}
