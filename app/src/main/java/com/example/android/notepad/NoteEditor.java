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
import com.example.android.notepad.util.CardColorHelper;
import com.example.android.notepad.util.NoteCardRenderer;
import com.example.android.notepad.util.NoteShareHelper;
import com.example.android.notepad.util.RichTextSpanHelper;
import com.example.android.notepad.util.TagHelper;
import com.example.android.notepad.util.TodoHelper;
import com.example.android.notepad.widget.NotebookHubDialog;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.Spanned;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * This Activity handles "editing" a note, where editing is responding to
 * {@link Intent#ACTION_VIEW} (request to view data), edit a note
 * {@link Intent#ACTION_EDIT}, create a note {@link Intent#ACTION_INSERT}, or
 * create a new note from the current contents of the clipboard {@link Intent#ACTION_PASTE}.
 */
public class NoteEditor extends Activity {
    // For logging and debugging purposes
    private static final String TAG = "NoteEditor";

    // SharedPreferences constants for paper background (backward compatible)
    public static final String PREFS_NAME = "notepad_prefs";
    public static final String PREF_KEY_BG_COLOR = "paper_bg_color";
    public static final String EXTRA_INITIAL_CATEGORY = "com.example.android.notepad.INITIAL_CATEGORY";

    public static final int COLOR_PAPER_WHITE = NotePad.Notes.COLOR_DEFAULT_WHITE;
    public static final int COLOR_PAPER_WARM = NotePad.Notes.COLOR_WARM_YELLOW;
    public static final int COLOR_PAPER_GREEN = NotePad.Notes.COLOR_EYE_GREEN;
    public static final int COLOR_PAPER_BLUE = NotePad.Notes.COLOR_GEEK_BLUE;
    public static final int COLOR_PAPER_PINK = NotePad.Notes.COLOR_CORAL_PINK;

    public static final String TODO_UNCHECKED_PREFIX = "\u2610 ";
    public static final String TODO_CHECKED_PREFIX = "\u2611 ";

    /*
     * Creates a projection that returns the note ID, title, content, modification date,
     * category, background color, pinned status, status, tags, and style spans.
     */
    private static final String[] PROJECTION =
        new String[] {
            NotePad.Notes._ID,                          // 0
            NotePad.Notes.COLUMN_NAME_TITLE,            // 1
            NotePad.Notes.COLUMN_NAME_NOTE,             // 2
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,// 3
            NotePad.Notes.COLUMN_NAME_CATEGORY,         // 4
            NotePad.Notes.COLUMN_NAME_COLOR,            // 5
            NotePad.Notes.COLUMN_NAME_IS_PINNED,        // 6
            NotePad.Notes.COLUMN_NAME_STATUS,           // 7
            NotePad.Notes.COLUMN_NAME_TAGS,             // 8
            NotePad.Notes.COLUMN_NAME_STYLE_SPANS       // 9
    };

    private static final int COLUMN_INDEX_ID = 0;
    private static final int COLUMN_INDEX_TITLE = 1;
    private static final int COLUMN_INDEX_NOTE = 2;
    private static final int COLUMN_INDEX_MODIFICATION_DATE = 3;
    private static final int COLUMN_INDEX_CATEGORY = 4;
    private static final int COLUMN_INDEX_COLOR = 5;
    private static final int COLUMN_INDEX_IS_PINNED = 6;
    private static final int COLUMN_INDEX_STATUS = 7;
    private static final int COLUMN_INDEX_TAGS = 8;
    private static final int COLUMN_INDEX_STYLE_SPANS = 9;

    // Labels for the saved state of the activity
    private static final String ORIGINAL_CONTENT = "origContent";
    private static final String ORIGINAL_TITLE = "origTitle";
    private static final String ORIGINAL_CATEGORY = "origCategory";
    private static final String ORIGINAL_COLOR = "origColor";
    private static final String ORIGINAL_PINNED = "origPinned";
    private static final String ORIGINAL_STATUS = "origStatus";
    private static final String ORIGINAL_TAGS = "origTags";
    private static final String ORIGINAL_STYLE_SPANS = "origStyleSpans";

    // Activity state constants
    private static final int STATE_EDIT = 0;
    private static final int STATE_INSERT = 1;

    // Global mutable variables
    private int mState;
    private Uri mUri;
    private Cursor mCursor;
    private View mRootView;
    private EditText mTitleText;
    private TextView mMetaText;
    private TextView mBtnTodoToggle;
    private TextView mCategoryChip;
    private LinearLayout mEditorTagBar;
    private TextView mAddTagButton;
    private TextView mBtnFormatHeading;
    private TextView mBtnFormatBold;
    private TextView mBtnFormatItalic;
    private TextView mBtnFormatUnderline;
    private TextView mBtnFormatHighlight;
    private TextView mBtnFormatBullet;
    private TextView mBtnFormatNumber;
    private View mEditorQuickBar;
    private View mEditorQuickDivider;
    private EditText mText;
    private String mOriginalContent;
    private String mOriginalTitle;
    private String mOriginalCategory = "";
    private Integer mOriginalColor = null;
    private Integer mOriginalPinned = null;
    private int mOriginalStatus = NotePad.Notes.STATUS_ACTIVE;
    private String mOriginalTags = null;
    private String mOriginalStyleSpans = null;
    private String mCurrentCategory = "";
    private List<String> mCurrentTags = new ArrayList<String>();
    private final Set<String> mPendingTypingStyles = new LinkedHashSet<String>();
    private final Set<String> mDisabledTypingStyles = new LinkedHashSet<String>();
    private final Set<String> mPreservedReplaceStyles = new LinkedHashSet<String>();
    private int mExpectedCursorAfterEdit = -1;
    private int mCurrentColor = COLOR_PAPER_WHITE;
    private int mCurrentPinned = 0;
    private int mCurrentStatus = NotePad.Notes.STATUS_ACTIVE;
    private boolean mExplicitSave = false;
    private boolean mIsHandlingTodoTextChange = false;
    private boolean mIsTextChanging = false;
    private boolean mHasLoadedFromCursor = false;
    private long mLastModifiedTime = 0;
    private SimpleDateFormat mMetaDateFormat;

    /**
     * Defines a custom EditText View that draws soft, modern notebook lines between text lines
     * and notifies listeners when the cursor or selection range changes.
     */
    public static class LinedEditText extends EditText {
        public interface OnSelectionChangedListener {
            void onSelectionChanged(int selStart, int selEnd);
        }

        private Rect mRect;
        private Paint mPaint;
        private OnSelectionChangedListener mSelectionChangedListener;

        public LinedEditText(Context context, AttributeSet attrs) {
            super(context, attrs);
            mRect = new Rect();
            mPaint = new Paint();
            mPaint.setStyle(Paint.Style.STROKE);
            // Subtle, light slate line color matching modern notebook theme
            mPaint.setColor(0x2594A3B8);
        }

        public void setOnSelectionChangedListener(OnSelectionChangedListener listener) {
            mSelectionChangedListener = listener;
        }

        @Override
        protected void onSelectionChanged(int selStart, int selEnd) {
            super.onSelectionChanged(selStart, selEnd);
            if (mSelectionChangedListener != null) {
                mSelectionChangedListener.onSelectionChanged(selStart, selEnd);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int count = getLineCount();
            Rect r = mRect;
            Paint paint = mPaint;

            for (int i = 0; i < count; i++) {
                int baseline = getLineBounds(i, r);
                canvas.drawLine(r.left, baseline + 1, r.right, baseline + 1, paint);
            }
            super.onDraw(canvas);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Enable left-side Up navigation button in ActionBar
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
        }

        final Intent intent = getIntent();
        final String action = intent.getAction();

        if (Intent.ACTION_EDIT.equals(action)) {
            mState = STATE_EDIT;
            mUri = intent.getData();
        } else if (Intent.ACTION_INSERT.equals(action)
                || Intent.ACTION_PASTE.equals(action)) {
            mState = STATE_INSERT;
            ContentValues initialValues = null;
            if (Intent.ACTION_INSERT.equals(action)) {
                String initialCategory = intent.getStringExtra(EXTRA_INITIAL_CATEGORY);
                if (initialCategory != null && initialCategory.trim().length() > 0) {
                    initialValues = new ContentValues();
                    initialValues.put(NotePad.Notes.COLUMN_NAME_CATEGORY, initialCategory.trim());
                }
            }
            mUri = getContentResolver().insert(intent.getData(), initialValues);

            if (mUri == null) {
                Log.e(TAG, "Failed to insert new note into " + getIntent().getData());
                finish();
                return;
            }
            setResult(RESULT_OK, (new Intent()).setAction(mUri.toString()));
        } else {
            Log.e(TAG, "Unknown action, exiting");
            finish();
            return;
        }

        mCursor = managedQuery(
            mUri,
            PROJECTION,
            null,
            null,
            null
        );

        if (Intent.ACTION_PASTE.equals(action)) {
            performPaste();
            mState = STATE_EDIT;
        }

        setContentView(R.layout.note_editor);

        mRootView = findViewById(R.id.editor_root);
        mTitleText = (EditText) findViewById(R.id.note_title);
        mMetaText = (TextView) findViewById(R.id.note_meta);
        mBtnTodoToggle = (TextView) findViewById(R.id.btn_todo_toggle);
        mCategoryChip = (TextView) findViewById(R.id.btn_category_chip);
        mEditorTagBar = (LinearLayout) findViewById(R.id.editor_tag_bar);
        mAddTagButton = (TextView) findViewById(R.id.btn_add_tag);
        mBtnFormatHeading = (TextView) findViewById(R.id.btn_format_heading);
        mBtnFormatBold = (TextView) findViewById(R.id.btn_format_bold);
        mBtnFormatItalic = (TextView) findViewById(R.id.btn_format_italic);
        mBtnFormatUnderline = (TextView) findViewById(R.id.btn_format_underline);
        mBtnFormatHighlight = (TextView) findViewById(R.id.btn_format_highlight);
        mBtnFormatBullet = (TextView) findViewById(R.id.btn_format_bullet);
        mBtnFormatNumber = (TextView) findViewById(R.id.btn_format_number);
        mEditorQuickBar = findViewById(R.id.editor_quick_bar);
        mEditorQuickDivider = findViewById(R.id.editor_quick_divider);
        mText = (EditText) findViewById(R.id.note);
        mMetaDateFormat = new SimpleDateFormat(
                getString(R.string.date_time_format), Locale.getDefault());

        // Wire consolidated todo checklist toggle chip click
        if (mBtnTodoToggle != null) {
            mBtnTodoToggle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleCurrentLineTodo();
                }
            });
        }

        // Wire category chip click
        if (mCategoryChip != null) {
            mCategoryChip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showCategoryDialog();
                }
            });
        }

        // Wire header multi-tag add button click
        if (mAddTagButton != null) {
            mAddTagButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showTagDialog();
                }
            });
        }

        // Wire WYSIWYG rich-text and block format bar actions
        wireFormatToggle(mBtnFormatHeading, RichTextSpanHelper.TYPE_HEADING);
        wireFormatToggle(mBtnFormatBold, RichTextSpanHelper.TYPE_BOLD);
        wireFormatToggle(mBtnFormatItalic, RichTextSpanHelper.TYPE_ITALIC);
        wireFormatToggle(mBtnFormatUnderline, RichTextSpanHelper.TYPE_UNDERLINE);
        wireFormatToggle(mBtnFormatHighlight, RichTextSpanHelper.TYPE_HIGHLIGHT);

        if (mBtnFormatBullet != null) {
            mBtnFormatBullet.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleCurrentLineBullet();
                }
            });
        }
        if (mBtnFormatNumber != null) {
            mBtnFormatNumber.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleCurrentLineNumbered();
                }
            });
        }

        View quickDivider = findViewById(R.id.btn_quick_divider);
        if (quickDivider != null) {
            quickDivider.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    insertDividerAtCursor();
                }
            });
        }
        View quickImage = findViewById(R.id.btn_quick_image);
        if (quickImage != null) {
            quickImage.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    shareNoteAsImage();
                }
            });
        }

        // Sync format toggle states when user moves cursor or changes selection
        if (mText instanceof LinedEditText) {
            ((LinedEditText) mText).setOnSelectionChangedListener(
                    new LinedEditText.OnSelectionChangedListener() {
                        @Override
                        public void onSelectionChanged(int selStart, int selEnd) {
                            if (!mIsTextChanging && !mIsHandlingTodoTextChange) {
                                if (selStart == selEnd && selStart == mExpectedCursorAfterEdit) {
                                    // Preserve pending/disabled typing styles across deferred IME
                                    // endBatchEdit() callbacks at the expected post-edit cursor.
                                    syncFormatButtonStates();
                                } else {
                                    mExpectedCursorAfterEdit = -1;
                                    mPendingTypingStyles.clear();
                                    mDisabledTypingStyles.clear();
                                    syncFormatButtonStates();
                                }
                            }
                        }
                    });
        }

        // Support tapping on the ☐ or ☑ symbol at the start of a line to toggle completion
        mText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                handleEditorBodyTapForTodo();
            }
        });

        // Real-time metadata update + smart list/Todo Enter continuation + pending typing styles
        TextWatcher editorWatcher = new TextWatcher() {
            private int mInsertedStart = -1;
            private int mInsertedCount = 0;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                mIsTextChanging = true;
                if (!mIsHandlingTodoTextChange) {
                    mPreservedReplaceStyles.clear();
                    if (count > 0 && after > 0 && s instanceof Spanned) {
                        Set<String> activeInReplaced = RichTextSpanHelper.getActiveStylesInRange(
                                (Spanned) s, start, start + count);
                        for (String type : activeInReplaced) {
                            if (!mDisabledTypingStyles.contains(type)) {
                                mPreservedReplaceStyles.add(type);
                            }
                        }
                    }
                }
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!mIsHandlingTodoTextChange) {
                    mInsertedStart = start;
                    mInsertedCount = count;
                }
                updateMetaBar();
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (mIsHandlingTodoTextChange) {
                    mIsTextChanging = false;
                    return;
                }
                mIsHandlingTodoTextChange = true;
                try {
                    boolean isNewline = (mInsertedCount == 1 && mInsertedStart >= 0
                            && mInsertedStart < s.length()
                            && s.charAt(mInsertedStart) == '\n');
                    if (isNewline) {
                        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_HEADING);
                        RichTextSpanHelper.stopHeadingAtNewline(s, mInsertedStart);
                        handleTodoAutoContinuationOnNewline(s, mInsertedStart);
                    } else if (mInsertedCount > 0) {
                        Set<String> stylesToApply = new LinkedHashSet<String>();
                        for (String type : mPendingTypingStyles) {
                            if (!RichTextSpanHelper.TYPE_HEADING.equals(type)
                                    && !mDisabledTypingStyles.contains(type)) {
                                stylesToApply.add(type);
                            }
                        }
                        for (String type : mPreservedReplaceStyles) {
                            if (!RichTextSpanHelper.TYPE_HEADING.equals(type)
                                    && !mDisabledTypingStyles.contains(type)) {
                                stylesToApply.add(type);
                            }
                        }
                        if (!stylesToApply.isEmpty()) {
                            RichTextSpanHelper.applyPendingTypingStyles(
                                    s, mInsertedStart, mInsertedCount, stylesToApply);
                        }
                        for (String disabledType : mDisabledTypingStyles) {
                            RichTextSpanHelper.stripInlineStyleFromRange(
                                    s, mInsertedStart, mInsertedStart + mInsertedCount, disabledType);
                        }
                        boolean forceHeading = mPendingTypingStyles.contains(RichTextSpanHelper.TYPE_HEADING)
                                || mPreservedReplaceStyles.contains(RichTextSpanHelper.TYPE_HEADING);
                        RichTextSpanHelper.applyOrExtendHeadingOnEditedLine(
                                s, mInsertedStart, mInsertedCount, forceHeading);
                        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_HEADING);
                    }
                    mPreservedReplaceStyles.clear();
                    applyTodoCompletedSpans(s);
                } finally {
                    mIsHandlingTodoTextChange = false;
                    mIsTextChanging = false;
                }
                recordExpectedCursorAfterEdit();
                syncFormatButtonStates();
            }
        };
        mText.addTextChangedListener(editorWatcher);

        if (savedInstanceState != null) {
            mOriginalContent = savedInstanceState.getString(ORIGINAL_CONTENT);
            mOriginalTitle = savedInstanceState.getString(ORIGINAL_TITLE);
            mOriginalCategory = savedInstanceState.getString(ORIGINAL_CATEGORY);
            if (savedInstanceState.containsKey(ORIGINAL_COLOR)) {
                mOriginalColor = savedInstanceState.getInt(ORIGINAL_COLOR);
            }
            if (savedInstanceState.containsKey(ORIGINAL_PINNED)) {
                mOriginalPinned = savedInstanceState.getInt(ORIGINAL_PINNED);
            }
            if (savedInstanceState.containsKey(ORIGINAL_STATUS)) {
                mOriginalStatus = savedInstanceState.getInt(ORIGINAL_STATUS);
            }
            mOriginalTags = savedInstanceState.getString(ORIGINAL_TAGS);
            mOriginalStyleSpans = savedInstanceState.getString(ORIGINAL_STYLE_SPANS);
        }
    }

    /**
     * Toggles the todo checkbox prefix ("☐ " <-> "☑ ") on the current cursor line,
     * or inserts "☐ " if the line does not yet have a todo prefix.
     */
    public void toggleCurrentLineTodo() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        mIsHandlingTodoTextChange = true;
        try {
            TodoHelper.toggleCurrentLineTodo(mText);
        } finally {
            mIsHandlingTodoTextChange = false;
        }
        recordExpectedCursorAfterEdit();
        updateMetaBar();
        syncFormatButtonStates();
    }

    /**
     * Checks if the user tapped directly on the leading ☐ or ☑ character of a line,
     * and toggles its completion state if so.
     */
    private void handleEditorBodyTapForTodo() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        mIsHandlingTodoTextChange = true;
        boolean toggled = false;
        try {
            if (TodoHelper.handleEditorBodyTapForTodo(mText)) {
                updateMetaBar();
                toggled = true;
            }
        } finally {
            mIsHandlingTodoTextChange = false;
        }
        if (toggled) {
            recordExpectedCursorAfterEdit();
            syncFormatButtonStates();
        }
    }

    /**
     * Handles smart Enter key continuation for todo checklist lines.
     */
    private void handleTodoAutoContinuationOnNewline(Editable s, int newlinePos) {
        TodoHelper.handleTodoAutoContinuationOnNewline(mText, s, newlinePos);
    }

    /**
     * Applies StrikethroughSpan and muted gray color to completed todo lines ("☑ ...").
     */
    void applyTodoCompletedSpans(Editable editable) {
        TodoHelper.applyTodoCompletedSpans(editable);
    }

    private void wireFormatToggle(TextView button, final String styleType) {
        if (button == null) {
            return;
        }
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleRichStyle(styleType);
            }
        });
    }

    /**
     * Toggles a WYSIWYG rich-text style (heading, bold, italic, underline, or highlight)
     * on the active selection, or updates pending typing style at a collapsed cursor.
     */
    public void toggleRichStyle(String type) {
        if (mText == null || mText.getText() == null || type == null) {
            return;
        }
        Editable editable = mText.getText();
        int selStart = Math.max(0, mText.getSelectionStart());
        int selEnd = Math.max(0, mText.getSelectionEnd());
        int start = Math.min(selStart, selEnd);
        int end = Math.max(selStart, selEnd);

        if (RichTextSpanHelper.TYPE_HEADING.equals(type)) {
            if (RichTextSpanHelper.isLineEmptyForSelection(editable, start, end)) {
                if (mPendingTypingStyles.contains(type)) {
                    mPendingTypingStyles.remove(type);
                } else {
                    mPendingTypingStyles.add(type);
                }
            } else {
                mPendingTypingStyles.remove(type);
                RichTextSpanHelper.toggleHeadingOnLines(editable, start, end);
            }
        } else if (start == end) {
            if (mPendingTypingStyles.contains(type)) {
                mPendingTypingStyles.remove(type);
                mDisabledTypingStyles.add(type);
                RichTextSpanHelper.stopContinuingSpanAtCursor(editable, start, type);
            } else if (RichTextSpanHelper.isStyleActive(editable, start, start, type)) {
                mDisabledTypingStyles.add(type);
                RichTextSpanHelper.stopContinuingSpanAtCursor(editable, start, type);
            } else {
                mDisabledTypingStyles.remove(type);
                mPendingTypingStyles.add(type);
            }
        } else {
            mPendingTypingStyles.remove(type);
            mDisabledTypingStyles.remove(type);
            RichTextSpanHelper.toggleInlineStyle(editable, start, end, type);
        }
        syncFormatButtonStates();
    }

    private void recordExpectedCursorAfterEdit() {
        if (mText == null) {
            mExpectedCursorAfterEdit = -1;
            return;
        }
        int curStart = mText.getSelectionStart();
        int curEnd = mText.getSelectionEnd();
        mExpectedCursorAfterEdit = (curStart >= 0 && curStart == curEnd) ? curStart : -1;
    }

    private void resetTypingStyleState() {
        mPendingTypingStyles.clear();
        mDisabledTypingStyles.clear();
        mPreservedReplaceStyles.clear();
        mExpectedCursorAfterEdit = -1;
    }

    /**
     * Updates the selected visual state of WYSIWYG format toolbar buttons
     * to match the current cursor position or selection range.
     */
    private void syncFormatButtonStates() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        Editable editable = mText.getText();
        int selStart = Math.max(0, mText.getSelectionStart());
        int selEnd = Math.max(0, mText.getSelectionEnd());
        int start = Math.min(selStart, selEnd);
        int end = Math.max(selStart, selEnd);

        syncSingleFormatButton(mBtnFormatHeading, editable, start, end, RichTextSpanHelper.TYPE_HEADING);
        syncSingleFormatButton(mBtnFormatBold, editable, start, end, RichTextSpanHelper.TYPE_BOLD);
        syncSingleFormatButton(mBtnFormatItalic, editable, start, end, RichTextSpanHelper.TYPE_ITALIC);
        syncSingleFormatButton(mBtnFormatUnderline, editable, start, end, RichTextSpanHelper.TYPE_UNDERLINE);
        syncSingleFormatButton(mBtnFormatHighlight, editable, start, end, RichTextSpanHelper.TYPE_HIGHLIGHT);

        if (mBtnFormatBullet != null) {
            mBtnFormatBullet.setSelected(TodoHelper.isLineBullet(editable, start));
        }
        if (mBtnFormatNumber != null) {
            mBtnFormatNumber.setSelected(TodoHelper.isLineNumbered(editable, start));
        }
        if (mBtnTodoToggle != null) {
            mBtnTodoToggle.setSelected(TodoHelper.isLineTodo(editable, start));
        }
    }

    private void syncSingleFormatButton(TextView btn, Editable editable,
                                        int start, int end, String type) {
        if (btn == null) {
            return;
        }
        boolean active;
        if (start == end && mDisabledTypingStyles.contains(type)) {
            active = false;
        } else {
            active = mPendingTypingStyles.contains(type)
                    || RichTextSpanHelper.isStyleActive(editable, start, end, type);
        }
        btn.setSelected(active);
    }

    /**
     * Toggles the bullet list prefix ("• ") on the current cursor line.
     */
    public void toggleCurrentLineBullet() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        mIsHandlingTodoTextChange = true;
        try {
            TodoHelper.toggleCurrentLineBullet(mText);
        } finally {
            mIsHandlingTodoTextChange = false;
        }
        recordExpectedCursorAfterEdit();
        updateMetaBar();
        syncFormatButtonStates();
    }

    /**
     * Toggles the numbered list prefix ("1. ") on the current cursor line.
     */
    public void toggleCurrentLineNumbered() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        mIsHandlingTodoTextChange = true;
        try {
            TodoHelper.toggleCurrentLineNumbered(mText);
        } finally {
            mIsHandlingTodoTextChange = false;
        }
        recordExpectedCursorAfterEdit();
        updateMetaBar();
        syncFormatButtonStates();
    }

    private void insertDividerAtCursor() {
        if (mText == null || mText.getText() == null) return;
        int selStart = Math.max(0, mText.getSelectionStart());
        int selEnd = Math.max(0, mText.getSelectionEnd());
        int start = Math.min(selStart, selEnd);
        int end = Math.max(selStart, selEnd);
        String divStr = "\n──────────\n";
        mText.getText().replace(start, end, divStr);
        mText.setSelection(start + divStr.length());
        recordExpectedCursorAfterEdit();
        syncFormatButtonStates();
    }

    private void shareNoteAsImage() {
        if (mUri == null) return;
        long noteId = 1L;
        try {
            noteId = ContentUris.parseId(mUri);
        } catch (Exception ignored) {}
        String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : "";
        String body = (mText != null && mText.getText() != null) ? mText.getText().toString() : "";
        String tagsCsv = TagHelper.serializeTags(mCurrentTags);
        String styleSpansJson = (mText != null && mText.getText() != null)
                ? RichTextSpanHelper.serializeSpans(mText.getText())
                : "";

        File file = NoteCardRenderer.saveNoteCardToCache(this, noteId, title, body,
                mCurrentCategory, mCurrentColor, mLastModifiedTime, tagsCsv, styleSpansJson);
        if (file == null || !file.exists()) {
            Toast.makeText(this, R.string.share_image_fallback_toast, Toast.LENGTH_SHORT).show();
            NoteShareHelper.sharePlainText(this, title, body, mCurrentCategory);
            return;
        }

        Uri shareUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_SHARE_IMAGE_URI_BASE, noteId);
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("image/png");
        shareIntent.putExtra(Intent.EXTRA_STREAM, shareUri);
        shareIntent.putExtra(Intent.EXTRA_SUBJECT,
                (title.length() > 0) ? title : getString(R.string.share_image_subject_default));
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_image_chooser_title)));
    }

    /**
     * Updates the metadata bar displaying the note's modification time and current char count.
     */
    private void updateMetaBar() {
        if (mMetaText == null) {
            return;
        }
        long time = (mLastModifiedTime > 0) ? mLastModifiedTime : System.currentTimeMillis();
        String dateStr = mMetaDateFormat.format(new Date(time));
        int charCount = (mText != null && mText.getText() != null) ? mText.getText().length() : 0;
        mMetaText.setText(String.format(getString(R.string.note_meta_format), dateStr, charCount));
    }

    /**
     * Updates the category chip UI text according to current category.
     */
    private void updateCategoryChip() {
        if (mCategoryChip != null) {
            if (mCurrentCategory != null && mCurrentCategory.trim().length() > 0) {
                mCategoryChip.setText(mCurrentCategory.trim());
            } else {
                mCategoryChip.setText(R.string.category_add_chip);
            }
        }
    }

    /**
     * Renders removable "#tag ×" pills and the "+ 标签" trigger button inside the header tag bar.
     */
    private void renderTagBar() {
        if (mEditorTagBar == null) {
            return;
        }
        mEditorTagBar.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int hPad = (int) (10 * density);
        int heightPx = (int) (26 * density);
        int rightMargin = (int) (6 * density);
        boolean isTrashed = (mCurrentStatus == NotePad.Notes.STATUS_TRASHED);

        for (final String tag : mCurrentTags) {
            TextView pill = new TextView(this);
            pill.setText(String.format(getString(R.string.editor_tag_pill_format), tag));
            pill.setBackgroundResource(R.drawable.bg_tag_pill);
            pill.setTextColor(0xFF1E293B);
            pill.setTextSize(11);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(hPad, 0, hPad, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, heightPx);
            lp.rightMargin = rightMargin;
            if (!isTrashed) {
                pill.setClickable(true);
                pill.setFocusable(true);
                pill.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        mCurrentTags.remove(tag);
                        renderTagBar();
                        saveCurrentMetadata();
                    }
                });
            }
            mEditorTagBar.addView(pill, lp);
        }

        if (mAddTagButton != null) {
            mAddTagButton.setVisibility(isTrashed ? View.GONE : View.VISIBLE);
            mEditorTagBar.addView(mAddTagButton);
        }
    }

    /**
     * Shows a dialog allowing the user to type comma-separated tags or toggle existing tags.
     */
    void showTagDialog() {
        final List<String> existingTags = TagHelper.queryDistinctTags(getContentResolver());
        float density = getResources().getDisplayMetrics().density;

        LinearLayout dialogView = new LinearLayout(this);
        dialogView.setOrientation(LinearLayout.VERTICAL);
        int pHorizontal = (int) (20 * density);
        int pVertical = (int) (12 * density);
        dialogView.setPadding(pHorizontal, pVertical, pHorizontal, pVertical);

        final EditText input = new EditText(this);
        input.setHint(R.string.dialog_tags_hint);
        input.setSingleLine(true);
        dialogView.addView(input);

        final List<CheckBox> checkBoxes = new ArrayList<CheckBox>();
        if (!existingTags.isEmpty()) {
            TextView label = new TextView(this);
            label.setText(R.string.dialog_tags_existing);
            label.setTextSize(12);
            label.setTextColor(0xFF64748B);
            LinearLayout.LayoutParams lpLabel = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lpLabel.topMargin = (int) (12 * density);
            lpLabel.bottomMargin = (int) (6 * density);
            dialogView.addView(label, lpLabel);

            ScrollView scroll = new ScrollView(this);
            LinearLayout listLayout = new LinearLayout(this);
            listLayout.setOrientation(LinearLayout.VERTICAL);
            for (String existingTag : existingTags) {
                CheckBox cb = new CheckBox(this);
                cb.setText("#" + existingTag);
                cb.setTag(existingTag);
                cb.setChecked(mCurrentTags.contains(existingTag));
                cb.setTextSize(14);
                listLayout.addView(cb);
                checkBoxes.add(cb);
            }
            scroll.addView(listLayout);
            LinearLayout.LayoutParams lpScroll = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (existingTags.size() > 5) ? (int) (180 * density) : LinearLayout.LayoutParams.WRAP_CONTENT);
            dialogView.addView(scroll, lpScroll);
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_tags_title)
                .setView(dialogView)
                .setPositiveButton(R.string.button_ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        List<String> combined = new ArrayList<String>();
                        if (checkBoxes.isEmpty()) {
                            combined.addAll(mCurrentTags);
                        } else {
                            for (CheckBox cb : checkBoxes) {
                                if (cb.isChecked() && cb.getTag() instanceof String) {
                                    combined.add((String) cb.getTag());
                                }
                            }
                            for (String current : mCurrentTags) {
                                if (!existingTags.contains(current)) {
                                    combined.add(current);
                                }
                            }
                        }
                        combined.addAll(TagHelper.parseTags(input.getText().toString()));
                        mCurrentTags = TagHelper.normalizeTags(combined);
                        renderTagBar();
                        saveCurrentMetadata();
                    }
                })
                .setNeutralButton(R.string.dialog_tags_clear, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        mCurrentTags.clear();
                        renderTagBar();
                        saveCurrentMetadata();
                    }
                })
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .show();
    }

    /**
     * Persists current note text, title, category, tags, and style spans immediately.
     */
    private void saveCurrentMetadata() {
        if (mUri != null) {
            String text = (mText != null && mText.getText() != null) ? mText.getText().toString() : "";
            String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : null;
            updateNote(text, (title != null && title.length() > 0) ? title : null);
        }
    }

    /**
     * Sets the paper background color for this note and optionally persists it to both
     * the current note record in ContentProvider and SharedPreferences.
     */
    public void setPaperColor(int color, boolean persist) {
        mCurrentColor = color;
        if (mRootView != null) {
            mRootView.setBackgroundColor(color);
        }
        if (persist) {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putInt(PREF_KEY_BG_COLOR, color)
                    .apply();
            if (mUri != null) {
                ContentValues values = new ContentValues();
                values.put(NotePad.Notes.COLUMN_NAME_COLOR, color);
                getContentResolver().update(mUri, values, null, null);
            }
        }
    }

    /**
     * Returns the current note's background color.
     */
    public int getCurrentColor() {
        return mCurrentColor;
    }

    /**
     * Toggles the pinned status of the current note and persists immediately.
     */
    public void togglePinState() {
        mCurrentPinned = (mCurrentPinned == 0) ? 1 : 0;
        if (mUri != null) {
            ContentValues values = new ContentValues();
            values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, mCurrentPinned);
            getContentResolver().update(mUri, values, null, null);
        }
        Toast.makeText(this,
                (mCurrentPinned != 0) ? R.string.note_pinned : R.string.note_unpinned,
                Toast.LENGTH_SHORT).show();
        invalidateOptionsMenu();
    }

    /**
     * Shares the current note content via system ACTION_SEND chooser.
     */
    void shareCurrentNote() {
        String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : "";
        String text = (mText != null) ? mText.getText().toString() : "";
        long noteId = 1L;
        if (mUri != null) {
            try {
                noteId = ContentUris.parseId(mUri);
            } catch (Exception ignored) {}
        }
        NoteShareHelper.showShareDialog(this, noteId, title, text, mCurrentCategory, mCurrentColor, mLastModifiedTime);
    }

    private void toggleArchiveState() {
        if (mCurrentStatus == NotePad.Notes.STATUS_ARCHIVED) {
            mCurrentStatus = NotePad.Notes.STATUS_ACTIVE;
            Toast.makeText(this, R.string.note_unarchived, Toast.LENGTH_SHORT).show();
        } else {
            mCurrentStatus = NotePad.Notes.STATUS_ARCHIVED;
            mCurrentPinned = 0;
            Toast.makeText(this, R.string.note_archived, Toast.LENGTH_SHORT).show();
        }
        String text = (mText != null) ? mText.getText().toString() : "";
        String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : null;
        updateNote(text, title);
        invalidateOptionsMenu();
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (mCursor != null && mCursor.requery() && mCursor.moveToFirst()) {

            String title = mCursor.getString(COLUMN_INDEX_TITLE);
            String category = mCursor.getString(COLUMN_INDEX_CATEGORY);
            mCurrentCategory = (category != null) ? category : "";

            int dbColor = mCursor.isNull(COLUMN_INDEX_COLOR)
                    ? COLOR_PAPER_WHITE
                    : mCursor.getInt(COLUMN_INDEX_COLOR);
            int dbPinned = mCursor.isNull(COLUMN_INDEX_IS_PINNED)
                    ? 0
                    : mCursor.getInt(COLUMN_INDEX_IS_PINNED);
            int dbStatus = mCursor.isNull(COLUMN_INDEX_STATUS)
                    ? NotePad.Notes.STATUS_ACTIVE
                    : mCursor.getInt(COLUMN_INDEX_STATUS);

            mCurrentColor = dbColor;
            mCurrentPinned = dbPinned;
            mCurrentStatus = dbStatus;
            setPaperColor(mCurrentColor, false);

            if (!mCursor.isNull(COLUMN_INDEX_MODIFICATION_DATE)) {
                mLastModifiedTime = mCursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
            }

            if (mState == STATE_EDIT) {
                Resources res = getResources();
                String text = String.format(res.getString(R.string.title_edit), title);
                setTitle(text);
            } else if (mState == STATE_INSERT) {
                setTitle(getText(R.string.title_create));
            }

            String note = mCursor.getString(COLUMN_INDEX_NOTE);
            if (note == null) {
                note = "";
            }
            String tagsCsv = mCursor.getString(COLUMN_INDEX_TAGS);
            if (tagsCsv == null) {
                tagsCsv = "";
            }
            String styleSpansJson = mCursor.getString(COLUMN_INDEX_STYLE_SPANS);
            if (styleSpansJson == null) {
                styleSpansJson = "";
            }

            if (!mHasLoadedFromCursor) {
                // Populate inline title
                String defaultUntitled = Resources.getSystem().getString(android.R.string.untitled);
                if (mState == STATE_INSERT && (title == null || title.equals(defaultUntitled))) {
                    mTitleText.setText("");
                } else if (title != null) {
                    mTitleText.setText(title);
                    mTitleText.setSelection(mTitleText.getText().length());
                }

                // Populate note content and apply rich-text spans before todo completion spans
                mIsHandlingTodoTextChange = true;
                try {
                    mText.setTextKeepState(note);
                    RichTextSpanHelper.applySpans(mText.getText(), styleSpansJson);
                    applyTodoCompletedSpans(mText.getText());
                } finally {
                    mIsHandlingTodoTextChange = false;
                }
                resetTypingStyleState();

                mCurrentTags = TagHelper.parseTags(tagsCsv);
                mHasLoadedFromCursor = true;
            }

            if (mOriginalContent == null) {
                mOriginalContent = note;
            }
            if (mOriginalTitle == null) {
                mOriginalTitle = (title != null) ? title : "";
            }
            if (mOriginalCategory == null) {
                mOriginalCategory = mCurrentCategory;
            }
            if (mOriginalColor == null) {
                mOriginalColor = dbColor;
            }
            if (mOriginalPinned == null) {
                mOriginalPinned = dbPinned;
            }
            if (mOriginalTags == null) {
                mOriginalTags = TagHelper.serializeTags(mCurrentTags);
            }
            if (mOriginalStyleSpans == null) {
                mOriginalStyleSpans = styleSpansJson;
            }
            mOriginalStatus = dbStatus;

            updateCategoryChip();
            renderTagBar();
            updateMetaBar();
            syncFormatButtonStates();
            applyReadOnlyForTrashedNote();
            invalidateOptionsMenu();
        } else {
            setTitle(getText(R.string.error_title));
            mText.setText(getText(R.string.error_message));
            resetTypingStyleState();
        }
    }

    private void applyReadOnlyForTrashedNote() {
        boolean isTrashed = (mCurrentStatus == NotePad.Notes.STATUS_TRASHED);
        if (mEditorQuickBar != null) {
            mEditorQuickBar.setVisibility(isTrashed ? View.GONE : View.VISIBLE);
        }
        if (mEditorQuickDivider != null) {
            mEditorQuickDivider.setVisibility(isTrashed ? View.GONE : View.VISIBLE);
        }
        if (mCategoryChip != null) {
            mCategoryChip.setVisibility(isTrashed ? View.GONE : View.VISIBLE);
        }
        if (mAddTagButton != null) {
            mAddTagButton.setVisibility(isTrashed ? View.GONE : View.VISIBLE);
        }
        if (mTitleText != null) {
            mTitleText.setFocusable(!isTrashed);
            mTitleText.setFocusableInTouchMode(!isTrashed);
            mTitleText.setCursorVisible(!isTrashed);
        }
        if (mText != null) {
            mText.setFocusable(!isTrashed);
            mText.setFocusableInTouchMode(!isTrashed);
            mText.setCursorVisible(!isTrashed);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putString(ORIGINAL_CONTENT, mOriginalContent);
        outState.putString(ORIGINAL_TITLE, mOriginalTitle);
        outState.putString(ORIGINAL_CATEGORY, mOriginalCategory);
        if (mOriginalColor != null) {
            outState.putInt(ORIGINAL_COLOR, mOriginalColor);
        }
        if (mOriginalPinned != null) {
            outState.putInt(ORIGINAL_PINNED, mOriginalPinned);
        }
        outState.putInt(ORIGINAL_STATUS, mOriginalStatus);
        outState.putString(ORIGINAL_TAGS, mOriginalTags);
        outState.putString(ORIGINAL_STYLE_SPANS, mOriginalStyleSpans);
    }

    @Override
    protected void onPause() {
        super.onPause();

        if (mCursor != null) {
            if (mCurrentStatus == NotePad.Notes.STATUS_TRASHED) {
                return;
            }
            String text = mText.getText().toString();
            String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : "";
            int totalLength = text.length() + title.length();
            boolean hasTags = !mCurrentTags.isEmpty();

            if (isFinishing() && (totalLength == 0) && !hasTags && !mExplicitSave) {
                setResult(RESULT_CANCELED);
                deleteNote();
                Toast.makeText(this, R.string.nothing_to_save, Toast.LENGTH_SHORT).show();
            } else {
                updateNote(text, (title.length() > 0) ? title : null);
                if (mState == STATE_INSERT) {
                    mState = STATE_EDIT;
                }
            }
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.editor_options_menu, menu);

        if (mState == STATE_EDIT) {
            Intent intent = new Intent(null, mUri);
            intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
            menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                    new ComponentName(this, NoteEditor.class), null, intent, 0, null);
        }

        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        boolean isTrashed = (mCurrentStatus == NotePad.Notes.STATUS_TRASHED);
        boolean isInsert = (mState == STATE_INSERT);

        MenuItem saveItem = menu.findItem(R.id.menu_save);
        if (saveItem != null) {
            saveItem.setVisible(!isTrashed);
        }

        MenuItem pinItem = menu.findItem(R.id.menu_pin);
        if (pinItem != null) {
            pinItem.setVisible(!isTrashed);
            pinItem.setTitle((mCurrentPinned != 0) ? R.string.menu_unpin : R.string.menu_pin);
        }

        MenuItem bgColorItem = menu.findItem(R.id.menu_bg_color);
        if (bgColorItem != null) {
            bgColorItem.setVisible(!isTrashed);
        }

        MenuItem shareItem = menu.findItem(R.id.menu_share);
        if (shareItem != null) {
            shareItem.setVisible(!isTrashed);
        }

        MenuItem archiveItem = menu.findItem(R.id.menu_archive);
        if (archiveItem != null) {
            archiveItem.setVisible(!isTrashed && !isInsert);
            archiveItem.setTitle((mCurrentStatus == NotePad.Notes.STATUS_ARCHIVED)
                    ? R.string.menu_unarchive : R.string.menu_archive);
        }

        MenuItem restoreItem = menu.findItem(R.id.menu_restore_note);
        if (restoreItem != null) {
            restoreItem.setVisible(isTrashed);
        }

        MenuItem deleteItem = menu.findItem(R.id.menu_delete);
        if (deleteItem != null) {
            deleteItem.setTitle(isTrashed ? R.string.menu_delete_permanent : R.string.menu_trash);
        }

        MenuItem revertItem = menu.findItem(R.id.menu_revert);
        if (revertItem != null) {
            if (isTrashed) {
                revertItem.setVisible(false);
            } else if (mCursor != null && !mCursor.isClosed() && mCursor.moveToFirst()) {
                String savedNote = mCursor.getString(COLUMN_INDEX_NOTE);
                String currentNote = mText.getText().toString();
                String savedTitle = mCursor.getString(COLUMN_INDEX_TITLE);
                String currentTitle = (mTitleText != null) ? mTitleText.getText().toString().trim() : "";
                String savedCat = mCursor.getString(COLUMN_INDEX_CATEGORY);
                if (savedCat == null) {
                    savedCat = "";
                }
                int savedColor = mCursor.isNull(COLUMN_INDEX_COLOR)
                        ? COLOR_PAPER_WHITE
                        : mCursor.getInt(COLUMN_INDEX_COLOR);
                String savedTags = mCursor.getString(COLUMN_INDEX_TAGS);
                if (savedTags == null) {
                    savedTags = "";
                }
                String savedSpans = mCursor.getString(COLUMN_INDEX_STYLE_SPANS);
                if (savedSpans == null) {
                    savedSpans = "";
                }

                boolean noteSame = (savedNote != null && savedNote.equals(currentNote));
                boolean titleSame = (savedTitle != null && savedTitle.equals(currentTitle));
                boolean catSame = savedCat.equals(mCurrentCategory != null ? mCurrentCategory : "");
                boolean colorSame = (savedColor == mCurrentColor);
                boolean tagsSame = savedTags.equals(TagHelper.serializeTags(mCurrentTags));
                boolean spansSame = savedSpans.equals(RichTextSpanHelper.serializeSpans(mText.getText()));
                revertItem.setVisible(!(noteSame && titleSame && catSame && colorSame && tagsSame && spansSame));
            }
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            if (mCurrentStatus == NotePad.Notes.STATUS_TRASHED) {
                finish();
                return true;
            }
            String text = mText.getText().toString();
            String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : "";
            int totalLength = text.length() + title.length();
            boolean hasTags = !mCurrentTags.isEmpty();
            if (totalLength == 0 && !hasTags && !mExplicitSave) {
                setResult(RESULT_CANCELED);
                deleteNote();
                Toast.makeText(this, R.string.nothing_to_save, Toast.LENGTH_SHORT).show();
            } else {
                updateNote(text, (title.length() > 0) ? title : null);
            }
            finish();
            return true;
        } else if (id == R.id.menu_save) {
            mExplicitSave = true;
            String text = mText.getText().toString();
            String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : null;
            updateNote(text, (title != null && title.length() > 0) ? title : null);
            mState = STATE_EDIT;
            finish();
            return true;
        } else if (id == R.id.menu_pin) {
            togglePinState();
            return true;
        } else if (id == R.id.menu_share) {
            shareCurrentNote();
            return true;
        } else if (id == R.id.menu_archive) {
            toggleArchiveState();
            return true;
        } else if (id == R.id.menu_restore_note) {
            restoreCurrentNote();
            return true;
        } else if (id == R.id.menu_delete) {
            confirmAndDeleteNote();
            return true;
        } else if (id == R.id.menu_revert) {
            cancelNote();
            return true;
        } else if (id == R.id.menu_bg_white) {
            setPaperColor(COLOR_PAPER_WHITE, true);
            return true;
        } else if (id == R.id.menu_bg_warm) {
            setPaperColor(COLOR_PAPER_WARM, true);
            return true;
        } else if (id == R.id.menu_bg_green) {
            setPaperColor(COLOR_PAPER_GREEN, true);
            return true;
        } else if (id == R.id.menu_bg_blue) {
            setPaperColor(COLOR_PAPER_BLUE, true);
            return true;
        } else if (id == R.id.menu_bg_pink) {
            setPaperColor(COLOR_PAPER_PINK, true);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void restoreCurrentNote() {
        mCurrentStatus = NotePad.Notes.STATUS_ACTIVE;
        if (mUri != null) {
            ContentValues values = new ContentValues();
            values.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
            getContentResolver().update(mUri, values, null, null);
        }
        if (mCursor != null) {
            mCursor.close();
            mCursor = null;
        }
        Toast.makeText(this, R.string.note_restored, Toast.LENGTH_SHORT).show();
        finish();
    }

    /**
     * Shows a dialog allowing the user to freely type a category or pick from previously created categories.
     */
    void showCategoryDialog() {
        final List<String> existingCats = NotebookHubDialog.getMergedNotebooks(
                this, getContentResolver());

        LinearLayout dialogView = new LinearLayout(this);
        dialogView.setOrientation(LinearLayout.VERTICAL);
        int pHorizontal = (int) (20 * getResources().getDisplayMetrics().density);
        int pVertical = (int) (12 * getResources().getDisplayMetrics().density);
        dialogView.setPadding(pHorizontal, pVertical, pHorizontal, pVertical);

        final EditText input = new EditText(this);
        input.setHint(R.string.dialog_category_hint);
        input.setSingleLine(true);
        if (mCurrentCategory != null && mCurrentCategory.trim().length() > 0) {
            input.setText(mCurrentCategory.trim());
            input.setSelection(input.getText().length());
        }
        dialogView.addView(input);

        if (!existingCats.isEmpty()) {
            TextView label = new TextView(this);
            label.setText(R.string.dialog_category_existing);
            label.setTextSize(12);
            label.setTextColor(0xFF64748B);
            LinearLayout.LayoutParams lpLabel = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lpLabel.topMargin = (int) (12 * getResources().getDisplayMetrics().density);
            lpLabel.bottomMargin = (int) (6 * getResources().getDisplayMetrics().density);
            dialogView.addView(label, lpLabel);

            LinearLayout chipsLayout = new LinearLayout(this);
            chipsLayout.setOrientation(LinearLayout.HORIZONTAL);
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);

            for (final String catName : existingCats) {
                TextView chip = new TextView(this);
                chip.setText(catName);
                chip.setBackgroundResource(R.drawable.bg_category_chip);
                chip.setTextColor(0xFF2563EB);
                chip.setTextSize(12);
                chip.setPadding(
                        (int) (10 * getResources().getDisplayMetrics().density),
                        (int) (4 * getResources().getDisplayMetrics().density),
                        (int) (10 * getResources().getDisplayMetrics().density),
                        (int) (4 * getResources().getDisplayMetrics().density));
                LinearLayout.LayoutParams lpChip = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lpChip.rightMargin = (int) (8 * getResources().getDisplayMetrics().density);
                chip.setClickable(true);
                chip.setFocusable(true);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        input.setText(catName);
                        input.setSelection(catName.length());
                    }
                });
                chipsLayout.addView(chip, lpChip);
            }
            hsv.addView(chipsLayout);
            dialogView.addView(hsv);
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_category_title)
                .setView(dialogView)
                .setPositiveButton(R.string.button_ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        mCurrentCategory = input.getText().toString().trim();
                        updateCategoryChip();
                        saveCurrentCategory();
                    }
                })
                .setNeutralButton(R.string.dialog_category_clear, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        mCurrentCategory = "";
                        updateCategoryChip();
                        saveCurrentCategory();
                    }
                })
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .show();
    }

    /**
     * Persists the current category immediately so user choices are never lost.
     */
    private void saveCurrentCategory() {
        if (mUri != null) {
            String text = (mText != null) ? mText.getText().toString() : "";
            String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : null;
            updateNote(text, (title != null && title.length() > 0) ? title : null);
        }
    }

    private void confirmAndDeleteNote() {
        if (mCurrentStatus == NotePad.Notes.STATUS_TRASHED) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.dialog_delete_title)
                    .setMessage(R.string.dialog_delete_message)
                    .setPositiveButton(R.string.dialog_delete_confirm, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            deleteNote();
                            finish();
                        }
                    })
                    .setNegativeButton(R.string.dialog_delete_cancel, null)
                    .show();
        } else {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.dialog_trash_title)
                    .setMessage(R.string.dialog_trash_message)
                    .setPositiveButton(R.string.dialog_trash_confirm, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            mCurrentStatus = NotePad.Notes.STATUS_TRASHED;
                            mCurrentPinned = 0;
                            ContentValues values = new ContentValues();
                            values.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_TRASHED);
                            values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);
                            getContentResolver().update(mUri, values, null, null);
                            if (mCursor != null) {
                                mCursor.close();
                                mCursor = null;
                            }
                            Toast.makeText(NoteEditor.this, R.string.note_trashed, Toast.LENGTH_SHORT).show();
                            finish();
                        }
                    })
                    .setNegativeButton(R.string.dialog_delete_cancel, null)
                    .show();
        }
    }

    private final void performPaste() {
        ClipboardManager clipboard = (ClipboardManager)
                getSystemService(Context.CLIPBOARD_SERVICE);
        ContentResolver cr = getContentResolver();
        ClipData clip = clipboard.getPrimaryClip();
        if (clip != null) {
            String text = null;
            String title = null;
            ClipData.Item item = clip.getItemAt(0);
            Uri uri = item.getUri();

            if (uri != null && NotePad.Notes.CONTENT_ITEM_TYPE.equals(cr.getType(uri))) {
                Cursor orig = cr.query(
                        uri,
                        PROJECTION,
                        null,
                        null,
                        null
                );
                if (orig != null) {
                    if (orig.moveToFirst()) {
                        text = orig.getString(COLUMN_INDEX_NOTE);
                        title = orig.getString(COLUMN_INDEX_TITLE);
                        mCurrentCategory = orig.getString(COLUMN_INDEX_CATEGORY);
                        if (!orig.isNull(COLUMN_INDEX_COLOR)) {
                            mCurrentColor = orig.getInt(COLUMN_INDEX_COLOR);
                        }
                        updateCategoryChip();
                    }
                    orig.close();
                }
            }

            if (text == null) {
                text = item.coerceToText(this).toString();
            }

            updateNote(text, title);
        }
    }

    /**
     * Replaces the current note contents with the text, title, category, color, and pin state.
     * @param text The new note contents to use.
     * @param title The new note title to use. If null, generates from text.
     */
    private final void updateNote(String text, String title) {
        ContentValues values = new ContentValues();
        long now = System.currentTimeMillis();
        mLastModifiedTime = now;
        values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, now);
        values.put(NotePad.Notes.COLUMN_NAME_CATEGORY, (mCurrentCategory != null) ? mCurrentCategory : "");
        values.put(NotePad.Notes.COLUMN_NAME_COLOR, mCurrentColor);
        values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, mCurrentPinned);
        values.put(NotePad.Notes.COLUMN_NAME_STATUS, mCurrentStatus);

        if (title != null && title.trim().length() > 0) {
            values.put(NotePad.Notes.COLUMN_NAME_TITLE, title.trim());
        } else {
            // Auto generate title from body if no explicit title is provided
            int length = text.length();
            if (length == 0) {
                values.put(NotePad.Notes.COLUMN_NAME_TITLE,
                        Resources.getSystem().getString(android.R.string.untitled));
            } else {
                String cleanText = text.replace(TODO_UNCHECKED_PREFIX, "")
                        .replace(TODO_CHECKED_PREFIX, "").trim();
                if (cleanText.length() == 0) {
                    cleanText = text;
                }
                int cleanLen = cleanText.length();
                String genTitle = cleanText.substring(0, Math.min(30, cleanLen));
                int newlineIdx = genTitle.indexOf('\n');
                if (newlineIdx > 0) {
                    genTitle = genTitle.substring(0, newlineIdx).trim();
                } else if (cleanLen > 30) {
                    int lastSpace = genTitle.lastIndexOf(' ');
                    if (lastSpace > 0) {
                        genTitle = genTitle.substring(0, lastSpace);
                    }
                }
                values.put(NotePad.Notes.COLUMN_NAME_TITLE, genTitle);
            }
        }

        values.put(NotePad.Notes.COLUMN_NAME_NOTE, text);
        values.put(NotePad.Notes.COLUMN_NAME_TAGS, TagHelper.serializeTags(mCurrentTags));
        String serializedSpans = (mText != null && mText.getText() != null)
                ? RichTextSpanHelper.serializeSpans(mText.getText())
                : "";
        values.put(NotePad.Notes.COLUMN_NAME_STYLE_SPANS, serializedSpans);

        getContentResolver().update(
                mUri,
                values,
                null,
                null
        );
    }

    private final void cancelNote() {
        if (mCursor != null) {
            if (mState == STATE_EDIT) {
                mCursor.close();
                mCursor = null;
                ContentValues values = new ContentValues();
                values.put(NotePad.Notes.COLUMN_NAME_NOTE, mOriginalContent);
                if (mOriginalTitle != null) {
                    values.put(NotePad.Notes.COLUMN_NAME_TITLE, mOriginalTitle);
                }
                values.put(NotePad.Notes.COLUMN_NAME_CATEGORY,
                        (mOriginalCategory != null) ? mOriginalCategory : "");
                if (mOriginalColor != null) {
                    values.put(NotePad.Notes.COLUMN_NAME_COLOR, mOriginalColor);
                }
                if (mOriginalPinned != null) {
                    values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, mOriginalPinned);
                }
                values.put(NotePad.Notes.COLUMN_NAME_STATUS, mOriginalStatus);
                values.put(NotePad.Notes.COLUMN_NAME_TAGS,
                        (mOriginalTags != null) ? mOriginalTags : "");
                values.put(NotePad.Notes.COLUMN_NAME_STYLE_SPANS,
                        (mOriginalStyleSpans != null) ? mOriginalStyleSpans : "");
                getContentResolver().update(mUri, values, null, null);
            } else if (mState == STATE_INSERT) {
                deleteNote();
            }
        }
        setResult(RESULT_CANCELED);
        finish();
    }

    private final void deleteNote() {
        if (mCursor != null) {
            mCursor.close();
            mCursor = null;
            getContentResolver().delete(mUri, null, null);
            if (mText != null) {
                mText.setText("");
            }
            resetTypingStyleState();
            if (mTitleText != null) {
                mTitleText.setText("");
            }
            mCurrentCategory = "";
            updateCategoryChip();
            mCurrentTags.clear();
            renderTagBar();
        }
    }
}
