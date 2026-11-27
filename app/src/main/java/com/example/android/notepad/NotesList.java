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

import android.annotation.SuppressLint;
import android.app.ActionBar;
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
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.ContextMenu;
import android.view.ContextMenu.ContextMenuInfo;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.SearchView;
import android.widget.SimpleCursorAdapter;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import com.example.android.notepad.data.BackupRestoreHelper;
import com.example.android.notepad.util.CardColorHelper;
import com.example.android.notepad.util.NoteShareHelper;
import com.example.android.notepad.util.PaperDialogHelper;
import com.example.android.notepad.util.SearchHighlightHelper;
import com.example.android.notepad.util.TagHelper;
import com.example.android.notepad.util.TodoHelper;
import com.example.android.notepad.util.UiInsetsHelper;
import com.example.android.notepad.widget.BatchActionBarView;
import com.example.android.notepad.widget.InsightsHeatmapDialog;
import com.example.android.notepad.widget.NotebookHubDialog;
import com.example.android.notepad.widget.RandomWalkDialog;

import android.view.Gravity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 应用主入口笔记列表 Activity。
 * <p>
 * 负责展示“全部笔记 / 已归档 / 最近删除”三大工作区、横向笔记本分类与标签筛选胶囊栏、
 * 实时关键词搜索高亮、底部悬浮批量多选操作栏，以及热力图统计与随机漫步弹窗入口，
 * 并通过 {@link UiInsetsHelper} 统一适配全面屏、挖孔屏与底部手势导航栏。
 */
public class NotesList extends ListActivity {

    private static final String TAG = "NotesList";

    /** 笔记 JSON 备份文件名称（与 {@link BackupRestoreHelper} 保持一致）。 */
    public static final String BACKUP_FILE_NAME = BackupRestoreHelper.BACKUP_FILE_NAME;

    /** 工作区常量：活跃笔记空间。 */
    public static final int WORKSPACE_ACTIVE = 0;
    /** 工作区常量：已归档笔记空间。 */
    public static final int WORKSPACE_ARCHIVED = 1;
    /** 工作区常量：最近删除回收站空间。 */
    public static final int WORKSPACE_TRASHED = 2;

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
            NotePad.Notes.COLUMN_NAME_IS_PINNED,        // 6
            NotePad.Notes.COLUMN_NAME_STATUS,           // 7
            NotePad.Notes.COLUMN_NAME_TAGS              // 8
    };

    /** The index of the columns */
    private static final int COLUMN_INDEX_ID = 0;
    private static final int COLUMN_INDEX_TITLE = 1;
    private static final int COLUMN_INDEX_NOTE = 2;
    private static final int COLUMN_INDEX_MODIFICATION_DATE = 3;
    private static final int COLUMN_INDEX_CATEGORY = 4;
    private static final int COLUMN_INDEX_COLOR = 5;
    private static final int COLUMN_INDEX_IS_PINNED = 6;
    private static final int COLUMN_INDEX_STATUS = 7;
    private static final int COLUMN_INDEX_TAGS = 8;

    private static final String STATE_SELECTED_TAG = "selected_tag";
    private static final String STATE_HAS_CURRENT_CATEGORY = "has_current_category";
    private static final String STATE_CURRENT_CATEGORY = "current_category";
    private static final long SEARCH_DEBOUNCE_MS = 200L;
    private static final Pattern NEWLINE_PATTERN = Pattern.compile("[\\r\\n]+");

    private SimpleCursorAdapter mAdapter;
    private int mCurrentWorkspace = WORKSPACE_ACTIVE;
    private String mCurrentFilter = null;
    private String mCurrentCategory = null; // null = all, "" = uncategorized, non-empty = specific
    private String mSelectedTag = null; // null = all tags
    private String mSecondarySortOrder = NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " DESC";

    private final Handler mSearchHandler = new Handler(Looper.getMainLooper());
    private Runnable mPendingSearchRunnable;

    // Heatmap filter range (0 = inactive)
    private long mHeatmapDayStartMs = 0;
    private long mHeatmapDayEndMs = 0;

    // Multi-select batch mode
    private boolean mIsBatchMode = false;
    private final Set<Long> mSelectedIds = new HashSet<Long>();
    private Object mBatchBackCallback;

    // UI View handles
    private ImageButton mBtnNotebookHub;
    private View mCategoryFilterBar;
    private LinearLayout mCategoryChipsContainer;
    private View mBtnTagFilterContainer;
    private TextView mBtnTagFilter;
    private TextView mBtnClearTagFilter;
    private PopupWindow mTagFilterPopup;
    private final List<String> mRenderedCategoryKeys = new ArrayList<String>();
    private List<String> mCachedAvailableTags = new ArrayList<String>();
    private View mWorkspaceBannerBar;
    private TextView mTextWorkspaceBannerTitle;
    private View mBtnBackToActive;

    /**
     * 列表项静态 ViewHolder，缓存 {@code noteslist_item.xml} 中全部子视图引用以消除滚动绑定时的重复 {@code findViewById} 开销。
     */
    private static final class NoteViewHolder {
        final TextView monthHeader;
        final View cardContainer;
        final View cardAccentBar;
        final ImageView selectIndicator;
        final TextView title;
        final TextView content;
        final TextView time;
        final TextView categoryBadge;
        final TextView statusBadge;
        final TextView todoBadge;
        final TextView tagsBadge;
        final ImageButton btnPin;

        NoteViewHolder(View itemView) {
            monthHeader = (TextView) itemView.findViewById(R.id.text_month_header);
            cardContainer = itemView.findViewById(R.id.card_container);
            cardAccentBar = itemView.findViewById(R.id.card_accent_bar);
            selectIndicator = (ImageView) itemView.findViewById(R.id.item_select_indicator);
            title = (TextView) itemView.findViewById(android.R.id.text1);
            content = (TextView) itemView.findViewById(R.id.text_content);
            time = (TextView) itemView.findViewById(R.id.text_time);
            categoryBadge = (TextView) itemView.findViewById(R.id.text_category_badge);
            statusBadge = (TextView) itemView.findViewById(R.id.text_status_badge);
            todoBadge = (TextView) itemView.findViewById(R.id.text_todo_badge);
            tagsBadge = (TextView) itemView.findViewById(R.id.text_tags_badge);
            btnPin = (ImageButton) itemView.findViewById(R.id.btn_item_pin);
        }
    }

    private View mFilterDateBanner;
    private TextView mTextFilterDate;
    private View mBtnClearDateFilter;

    private TextView mEmptyTitleView;
    private TextView mEmptySubtitleView;
    private View mFabAdd;
    private BatchActionBarView mBatchActionBar;

    /**
     * 对匹配搜索词的文本执行高亮渲染。
     *
     * @param text  待展示的原始标题或正文文本
     * @param query 当前搜索关键词，为空时返回原文本
     * @return 带纸墨暖黄底色高亮 Span 的文本序列
     */
    CharSequence highlightText(String text, String query) {
        return SearchHighlightHelper.highlight(text, query);
    }

    /**
     * 统计正文中的已完成与总待办事项数量。
     *
     * @param noteText 笔记正文字符串
     * @return 长度为 2 的整型数组：{@code [已完成数量, 待办总数量]}
     */
    public static int[] countTodos(String noteText) {
        return TodoHelper.countTodos(noteText);
    }

    /**
     * 为笔记卡片容器应用纸张底色与细边框样式。
     *
     * @param cardContainer 卡片视图容器
     * @param color         笔记纸张色值常量
     */
    void applyCardColor(View cardContainer, int color) {
        CardColorHelper.applyCardColor(cardContainer, color);
    }

    /**
     * 为待办完成度徽章设置圆角底色与边框样式。
     *
     * @param badgeView    待办徽章文本视图
     * @param allCompleted 待办项是否全部勾选完成
     */
    void applyTodoBadgeStyle(TextView badgeView, boolean allCompleted) {
        CardColorHelper.applyTodoBadgeStyle(badgeView, allCompleted);
    }

    /**
     * 初始化主列表界面、接入 Edge-to-Edge 系统栏与安全区避让、绑定各类导航与列表适配器。
     *
     * @param savedInstanceState 状态恢复 Bundle，首次启动为 {@code null}
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            mSelectedTag = savedInstanceState.getString(STATE_SELECTED_TAG);
            if (savedInstanceState.getBoolean(STATE_HAS_CURRENT_CATEGORY, false)) {
                mCurrentCategory = savedInstanceState.getString(STATE_CURRENT_CATEGORY, "");
            } else {
                mCurrentCategory = null;
            }
        }
        setContentView(R.layout.notes_list);
        UiInsetsHelper.configureModernSystemBars(this);
        ActionBar actionBar = getActionBar();
        if (actionBar != null) {
            actionBar.setElevation(0f);
        }
        // 为主内容列容器应用水平安全区（横屏挖孔与侧边导航栏），顶部由 ActionBar 宿主承担
        UiInsetsHelper.applyRootInsets(findViewById(R.id.notes_list_content), false, false, true, false);
        setDefaultKeyMode(DEFAULT_KEYS_SHORTCUT);

        Intent intent = getIntent();
        if (intent.getData() == null) {
            intent.setData(NotePad.Notes.CONTENT_URI);
        }

        // 1. Notebook Hub button & Workspace banner（8dp 圆角 #ECEEF2 柔和底 + 清晰墨色图标）
        mBtnNotebookHub = (ImageButton) findViewById(R.id.btn_notebook_hub);
        if (mBtnNotebookHub != null) {
            GradientDrawable hubBg = new GradientDrawable();
            hubBg.setShape(GradientDrawable.RECTANGLE);
            hubBg.setCornerRadius(UiInsetsHelper.dpToPx(this, 8f));
            hubBg.setColor(0xFFECEEF2);
            int hubInset = UiInsetsHelper.dpToPx(this, 6f);
            mBtnNotebookHub.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(0x1F1F1F23),
                    new InsetDrawable(hubBg, hubInset),
                    null));
            mBtnNotebookHub.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openNotebookHub();
                }
            });
        }

        // 2. Category filter bar, fixed tag filter button & Workspace banner bar
        mCategoryFilterBar = findViewById(R.id.category_filter_bar);
        mCategoryChipsContainer = (LinearLayout) findViewById(R.id.category_chips_container);
        mBtnTagFilterContainer = findViewById(R.id.btn_tag_filter_container);
        mBtnTagFilter = (TextView) findViewById(R.id.btn_tag_filter);
        mBtnClearTagFilter = (TextView) findViewById(R.id.btn_clear_tag_filter);
        if (mBtnClearTagFilter != null) {
            mBtnClearTagFilter.setText("\u00D7");
            mBtnClearTagFilter.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dismissTagFilterPopup();
                    setTagFilter(null);
                }
            });
        }
        View.OnClickListener tagPopupClickListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTagFilterPopup();
            }
        };
        if (mBtnTagFilterContainer != null) {
            mBtnTagFilterContainer.setOnClickListener(tagPopupClickListener);
        }
        if (mBtnTagFilter != null) {
            mBtnTagFilter.setOnClickListener(tagPopupClickListener);
        }
        mWorkspaceBannerBar = findViewById(R.id.workspace_banner_bar);
        mTextWorkspaceBannerTitle = (TextView) findViewById(R.id.text_workspace_banner_title);
        mBtnBackToActive = findViewById(R.id.btn_back_to_active);
        if (mBtnBackToActive != null) {
            mBtnBackToActive.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    mCurrentCategory = null;
                    mSelectedTag = null;
                    switchWorkspace(WORKSPACE_ACTIVE);
                }
            });
        }

        // 3. Lightweight date filter banner (heatmap selection)
        mFilterDateBanner = findViewById(R.id.filter_date_banner);
        mTextFilterDate = (TextView) findViewById(R.id.text_filter_date);
        mBtnClearDateFilter = findViewById(R.id.btn_clear_date_filter);

        if (mBtnClearDateFilter != null) {
            mBtnClearDateFilter.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    clearHeatmapDayFilter();
                }
            });
        }

        // 4. Empty state and FAB
        mEmptyTitleView = (TextView) findViewById(R.id.empty_title);
        mEmptySubtitleView = (TextView) findViewById(R.id.empty_subtitle);
        mFabAdd = findViewById(R.id.fab_add);
        if (mFabAdd != null) {
            mFabAdd.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent insertIntent = new Intent(Intent.ACTION_INSERT, getIntent().getData());
                    insertIntent.setClass(NotesList.this, NoteEditor.class);
                    if (mCurrentWorkspace == WORKSPACE_ACTIVE
                            && mCurrentCategory != null
                            && mCurrentCategory.trim().length() > 0) {
                        insertIntent.putExtra(NoteEditor.EXTRA_INITIAL_CATEGORY, mCurrentCategory.trim());
                    }
                    startActivity(insertIntent);
                }
            });
        }

        // 5. Batch Action Capsule Bar
        mBatchActionBar = (BatchActionBarView) findViewById(R.id.batch_action_bar);
        if (mBatchActionBar != null) {
            mBatchActionBar.setOnBatchActionListener(new BatchActionBarView.OnBatchActionListener() {
                @Override
                public void onSelectAllClicked() {
                    handleBatchSelectAllToggle();
                }

                @Override
                public void onArchiveClicked() {
                    handleBatchArchiveOrRestore();
                }

                @Override
                public void onColorClicked() {
                    handleBatchColorChange();
                }

                @Override
                public void onDeleteClicked() {
                    handleBatchDeleteOrTrash();
                }

                @Override
                public void onCloseClicked() {
                    exitBatchMode();
                }
            });
        }

        // 6. 列表视图、Edge-to-Edge 底部安全区与 CursorAdapter 初始化
        final ListView listView = getListView();
        UiInsetsHelper.applyBottomPaddingInset(listView);
        UiInsetsHelper.applyBottomMarginInset(mFabAdd);
        UiInsetsHelper.applyBottomMarginInset(mBatchActionBar);
        listView.setOnCreateContextMenuListener(this);
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                if (!mIsBatchMode) {
                    enterBatchMode(id);
                    return true;
                }
                return false;
            }
        });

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
        final int defaultHeaderColor = getColor(R.color.card_header_text);
        final Date reusableDate = new Date();
        final Date reusablePrevDate = new Date();

        mAdapter = new SimpleCursorAdapter(
                this,
                R.layout.noteslist_item,
                null,
                dataColumns,
                viewIDs,
                0
        ) {
            @Override
            public View newView(Context context, Cursor cursor, ViewGroup parent) {
                View view = super.newView(context, cursor, parent);
                view.setTag(new NoteViewHolder(view));
                return view;
            }

            @Override
            public void bindView(View view, Context context, Cursor cursor) {
                NoteViewHolder holder = (NoteViewHolder) view.getTag();
                if (holder == null) {
                    holder = new NoteViewHolder(view);
                    view.setTag(holder);
                }

                final long noteId = cursor.getLong(COLUMN_INDEX_ID);
                final String noteTitle = cursor.getString(COLUMN_INDEX_TITLE);
                final String rawNote = cursor.getString(COLUMN_INDEX_NOTE);
                final String category = cursor.getString(COLUMN_INDEX_CATEGORY);
                final String tagsCsv = cursor.isNull(COLUMN_INDEX_TAGS)
                        ? ""
                        : cursor.getString(COLUMN_INDEX_TAGS);
                final int noteColor = cursor.isNull(COLUMN_INDEX_COLOR)
                        ? NotePad.Notes.COLOR_DEFAULT_WHITE
                        : cursor.getInt(COLUMN_INDEX_COLOR);
                final boolean isPinned = !cursor.isNull(COLUMN_INDEX_IS_PINNED)
                        && cursor.getInt(COLUMN_INDEX_IS_PINNED) != 0;
                final boolean isSelected = mIsBatchMode && mSelectedIds.contains(noteId);

                // 分组标题头（置顶区 / 按修改月份分组 / 按卡片配色分组）
                TextView monthHeaderView = holder.monthHeader;
                long modified = cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
                reusableDate.setTime(modified);
                String currentMonth = monthFormat.format(reusableDate);

                int position = cursor.getPosition();
                boolean showHeader = false;
                CharSequence headerText = "";
                int headerColor = defaultHeaderColor;

                if (isPinned && mCurrentWorkspace == WORKSPACE_ACTIVE) {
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
                                        && cursor.getInt(COLUMN_INDEX_IS_PINNED) != 0
                                        && mCurrentWorkspace == WORKSPACE_ACTIVE;
                                long prevModified = cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
                                reusablePrevDate.setTime(prevModified);
                                String prevMonth = monthFormat.format(reusablePrevDate);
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
                } else if (mSecondarySortOrder != null
                        && mSecondarySortOrder.startsWith(NotePad.Notes.COLUMN_NAME_COLOR)) {
                    int currentNormColor = CardColorHelper.normalizeColor(noteColor);
                    boolean colorChanged = (position == 0);
                    if (!colorChanged) {
                        try {
                            if (cursor.moveToPrevious()) {
                                boolean prevPinned = !cursor.isNull(COLUMN_INDEX_IS_PINNED)
                                        && cursor.getInt(COLUMN_INDEX_IS_PINNED) != 0
                                        && mCurrentWorkspace == WORKSPACE_ACTIVE;
                                int prevRawColor = cursor.isNull(COLUMN_INDEX_COLOR)
                                        ? NotePad.Notes.COLOR_DEFAULT_WHITE
                                        : cursor.getInt(COLUMN_INDEX_COLOR);
                                int prevNormColor = CardColorHelper.normalizeColor(prevRawColor);
                                colorChanged = prevPinned || (currentNormColor != prevNormColor);
                            } else {
                                colorChanged = true;
                            }
                        } finally {
                            cursor.moveToPosition(position);
                        }
                    }
                    if (colorChanged) {
                        CardColorHelper.CardTheme colorTheme = CardColorHelper.getTheme(currentNormColor);
                        String rawColorHeader = getString(R.string.color_section_header_format,
                                getString(colorTheme.labelResId));
                        SpannableString styledHeader = new SpannableString(rawColorHeader);
                        int dotColor = (colorTheme.colorValue == NotePad.Notes.COLOR_DEFAULT_WHITE)
                                ? 0xFF94A3B8
                                : colorTheme.accentColor;
                        if (styledHeader.length() > 0) {
                            styledHeader.setSpan(new ForegroundColorSpan(dotColor),
                                    0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        }
                        showHeader = true;
                        headerText = styledHeader;
                        headerColor = colorTheme.badgeTextColor;
                    }
                }

                if (monthHeaderView != null) {
                    if (showHeader) {
                        monthHeaderView.setTextColor(headerColor);
                        monthHeaderView.setText(headerText);
                        monthHeaderView.setVisibility(View.VISIBLE);
                    } else {
                        monthHeaderView.setVisibility(View.GONE);
                    }
                }

                // Multi-select Checkbox indicator and Pin Button visibility
                ImageView selectIndicator = holder.selectIndicator;
                ImageButton btnPin = holder.btnPin;

                if (mIsBatchMode) {
                    if (selectIndicator != null) {
                        selectIndicator.setVisibility(View.VISIBLE);
                        selectIndicator.setImageResource(isSelected
                                ? R.drawable.card_ic_check
                                : R.drawable.ic_checkbox_unchecked);
                    }
                    if (btnPin != null) {
                        btnPin.setVisibility(View.GONE);
                    }
                } else {
                    if (selectIndicator != null) {
                        selectIndicator.setVisibility(View.GONE);
                    }
                    if (btnPin != null) {
                        btnPin.setVisibility((mCurrentWorkspace == WORKSPACE_ACTIVE) ? View.VISIBLE : View.GONE);
                    }
                }

                // 纸感卡片容器、左侧强调色条与选中高亮边框
                CardColorHelper.applyCardColor(holder.cardContainer, noteColor, isSelected);
                CardColorHelper.applyAccentBar(holder.cardAccentBar, noteColor);

                // Title with search keyword highlight
                TextView titleView = holder.title;
                if (titleView != null) {
                    titleView.setText(highlightText(noteTitle, mCurrentFilter));
                }

                // Content summary with search keyword highlight
                TextView contentView = holder.content;
                if (contentView != null) {
                    String summary = rawNote;
                    if (summary != null) {
                        summary = NEWLINE_PATTERN.matcher(summary).replaceAll(" ").trim();
                    }
                    if (summary != null && summary.length() > 0) {
                        contentView.setText(highlightText(summary, mCurrentFilter));
                    } else {
                        contentView.setText(R.string.empty_note_content);
                    }
                }

                // Timestamp
                TextView timeView = holder.time;
                if (timeView != null) {
                    timeView.setText(timeFormat.format(reusableDate));
                }

                // 分类徽章（与当前卡片主题协调着色）
                TextView categoryBadge = holder.categoryBadge;
                if (categoryBadge != null) {
                    if (category != null && category.trim().length() > 0) {
                        categoryBadge.setText(category.trim());
                        CardColorHelper.applyChipBadgeStyle(categoryBadge, noteColor);
                        categoryBadge.setVisibility(View.VISIBLE);
                    } else {
                        categoryBadge.setVisibility(View.GONE);
                    }
                }

                // 归档/回收站状态徽章
                TextView statusBadge = holder.statusBadge;
                if (statusBadge != null) {
                    if (mCurrentWorkspace == WORKSPACE_ARCHIVED) {
                        statusBadge.setText(R.string.workspace_archived);
                        CardColorHelper.applyChipBadgeStyle(statusBadge, NotePad.Notes.COLOR_DEFAULT_WHITE);
                        statusBadge.setVisibility(View.VISIBLE);
                    } else if (mCurrentWorkspace == WORKSPACE_TRASHED) {
                        statusBadge.setText(R.string.workspace_trashed);
                        CardColorHelper.applyChipBadgeStyle(statusBadge, NotePad.Notes.COLOR_DEFAULT_WHITE);
                        statusBadge.setVisibility(View.VISIBLE);
                    } else {
                        statusBadge.setVisibility(View.GONE);
                    }
                }

                // Todo progress badge
                TextView todoBadge = holder.todoBadge;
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

                // 结构化标签协调徽章（保持不可聚焦以保障 ListView 行点击）
                TextView tagsBadge = holder.tagsBadge;
                if (tagsBadge != null) {
                    String formattedTags = TagHelper.formatTagsForDisplay(tagsCsv, 2);
                    if (formattedTags.length() > 0) {
                        tagsBadge.setText(formattedTags);
                        CardColorHelper.applyChipBadgeStyle(tagsBadge, noteColor);
                        tagsBadge.setVisibility(View.VISIBLE);
                        final List<String> parsedTags = TagHelper.parseTags(tagsCsv);
                        tagsBadge.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                if (mIsBatchMode) {
                                    toggleItemSelection(noteId);
                                    return;
                                }
                                if (!parsedTags.isEmpty()) {
                                    String firstTag = parsedTags.get(0);
                                    setTagFilter(firstTag.equals(mSelectedTag) ? null : firstTag);
                                }
                            }
                        });
                        tagsBadge.setFocusable(false);
                        tagsBadge.setFocusableInTouchMode(false);
                    } else {
                        tagsBadge.setOnClickListener(null);
                        tagsBadge.setFocusable(false);
                        tagsBadge.setFocusableInTouchMode(false);
                        tagsBadge.setVisibility(View.GONE);
                    }
                }

                // 右侧轻量化置顶按钮（严格保持非聚焦契约，深墨色统一视觉）
                if (btnPin != null && btnPin.getVisibility() == View.VISIBLE) {
                    btnPin.setImageResource(isPinned
                            ? R.drawable.ic_pin_active
                            : R.drawable.ic_pin_inactive);
                    btnPin.setColorFilter(isPinned ? 0xFF1F1F23 : 0xFF999EA8, PorterDuff.Mode.SRC_IN);
                    btnPin.setAlpha(isPinned ? 1.0f : 0.72f);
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

        setListAdapter(mAdapter);
        updateNavigationAndTitle();
    }

    /**
     * 页面回到前台时刷新分类筛选栏、重新查询笔记并更新顶部导航状态。
     */
    @Override
    protected void onResume() {
        super.onResume();
        refreshCategoryFilterBar();
        performQuery(mCurrentFilter);
        updateNavigationAndTitle();
    }

    @Override
    protected void onPause() {
        dismissTagFilterPopup();
        super.onPause();
    }

    /**
     * 保存当前激活的笔记本分类与标签筛选条件，防止配置变更或后台回收后丢失。
     *
     * @param outState 用于保存瞬态 UI 状态的 Bundle
     */
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mSelectedTag != null) {
            outState.putString(STATE_SELECTED_TAG, mSelectedTag);
        }
        if (mCurrentCategory != null) {
            outState.putBoolean(STATE_HAS_CURRENT_CATEGORY, true);
            outState.putString(STATE_CURRENT_CATEGORY, mCurrentCategory);
        } else {
            outState.putBoolean(STATE_HAS_CURRENT_CATEGORY, false);
        }
    }

    /**
     * 页面销毁前释放搜索防抖任务、标签浮层、预测性返回回调并将适配器游标置空以释放数据库句柄。
     */
    @Override
    protected void onDestroy() {
        cancelPendingSearch();
        dismissTagFilterPopup();
        unregisterBatchBackCallback();
        if (mAdapter != null) {
            mAdapter.changeCursor(null);
        }
        super.onDestroy();
    }

    /**
     * 兼容 Android 12 及以下系统拦截返回键：若处于批量多选模式则优先退出批量模式。
     * Android 13+（含 Android 16 预测性返回手势）由 {@link #registerBatchBackCallback()} 接管。
     */
    @Override
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (mIsBatchMode) {
            exitBatchMode();
            return;
        }
        super.onBackPressed();
    }

    /**
     * 在 Android 13+（API 33+）上为批量多选模式注册系统预测性返回手势回调，确保手势返回先退出多选。
     */
    private void registerBatchBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && mBatchBackCallback == null) {
            OnBackInvokedCallback callback = new OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    if (mIsBatchMode) {
                        exitBatchMode();
                    }
                }
            };
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
            mBatchBackCallback = callback;
        }
    }

    /**
     * 在退出批量模式或销毁页面时注销 Android 13+ 返回回调，恢复系统默认预测性返回行为。
     */
    private void unregisterBatchBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && mBatchBackCallback instanceof OnBackInvokedCallback) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (OnBackInvokedCallback) mBatchBackCallback);
            mBatchBackCallback = null;
        }
    }

    /**
     * 打开分组卡片式“笔记本中心”导航弹窗。
     */
    void openNotebookHub() {
        NotebookHubDialog.show(this, mCurrentWorkspace, mCurrentCategory,
                new NotebookHubDialog.OnNotebookSelectedListener() {
                    @Override
                    public void onSelectAllNotes() {
                        mCurrentCategory = null;
                        validateSelectedTagForCurrentCategory(
                                TagHelper.queryDistinctTags(getContentResolver(), null));
                        if (mCurrentWorkspace != WORKSPACE_ACTIVE) {
                            switchWorkspace(WORKSPACE_ACTIVE);
                        } else {
                            refreshCategoryFilterBar();
                            updateNavigationAndTitle();
                            performQuery(mCurrentFilter);
                        }
                    }

                    @Override
                    public void onSelectNotebook(String categoryName) {
                        mCurrentCategory = categoryName;
                        validateSelectedTagForCurrentCategory(
                                TagHelper.queryDistinctTags(getContentResolver(), mCurrentCategory));
                        if (mCurrentWorkspace != WORKSPACE_ACTIVE) {
                            switchWorkspace(WORKSPACE_ACTIVE);
                        } else {
                            refreshCategoryFilterBar();
                            updateNavigationAndTitle();
                            performQuery(mCurrentFilter);
                        }
                    }

                    @Override
                    public void onSelectWorkspace(int workspace) {
                        switchWorkspace(workspace);
                    }

                    @Override
                    public void onNotebookDeleted(String categoryName) {
                        if (categoryName != null && categoryName.equals(mCurrentCategory)) {
                            mCurrentCategory = null;
                        }
                        refreshCategoryFilterBar();
                        updateNavigationAndTitle();
                        performQuery(mCurrentFilter);
                    }

                    @Override
                    public void onNotebookCreated(String categoryName) {
                        refreshCategoryFilterBar();
                    }
                });
    }

    /**
     * 打开二级菜单中的“数据统计与记录热力图”弹窗。
     */
    void openInsightsDialog() {
        InsightsHeatmapDialog.show(this, mHeatmapDayStartMs,
                new InsightsHeatmapDialog.OnInsightsActionListener() {
                    @Override
                    public void onApplyDateFilter(long dayStartMs, long dayEndMs, String dateKey, int count) {
                        applyHeatmapDayFilter(dayStartMs, dayEndMs, dateKey, count);
                    }

                    @Override
                    public void onClearDateFilter() {
                        clearHeatmapDayFilter();
                    }
                });
    }

    /**
     * 统计信息更新钩子（当前由 {@link InsightsHeatmapDialog} 在弹窗开启时按需实时计算）。
     */
    void updateInsights() {
    }

    /**
     * 应用从热力图选中的单日时间范围筛选并刷新列表。
     *
     * @param dayStartMs 目标日期零点时间戳（毫秒）
     * @param dayEndMs   目标日期末尾时间戳（毫秒）
     * @param dateKey    格式化日期文本（用于横幅提示）
     * @param count      当日记录条数
     */
    void applyHeatmapDayFilter(long dayStartMs, long dayEndMs, String dateKey, int count) {
        mHeatmapDayStartMs = dayStartMs;
        mHeatmapDayEndMs = dayEndMs;
        if (mCurrentWorkspace == WORKSPACE_TRASHED) {
            mCurrentWorkspace = WORKSPACE_ACTIVE;
        }
        if (mFilterDateBanner != null) {
            mFilterDateBanner.setVisibility(View.VISIBLE);
        }
        if (mTextFilterDate != null) {
            mTextFilterDate.setText(String.format(
                    getString(R.string.insights_filter_active_format), dateKey, count));
        }
        updateNavigationAndTitle();
        invalidateOptionsMenu();
        performQuery(mCurrentFilter);
    }

    /**
     * 清除当前激活的热力图单日筛选条件并重新加载列表。
     */
    void clearHeatmapDayFilter() {
        mHeatmapDayStartMs = 0;
        mHeatmapDayEndMs = 0;
        if (mFilterDateBanner != null) {
            mFilterDateBanner.setVisibility(View.GONE);
        }
        performQuery(mCurrentFilter);
    }

    /**
     * 切换当前展示的工作区空间（全部笔记 / 已归档 / 最近删除）。
     *
     * @param workspace 目标工作区常量（{@link #WORKSPACE_ACTIVE} 等）
     */
    public void switchWorkspace(int workspace) {
        if (mCurrentWorkspace == workspace && !mIsBatchMode) {
            return;
        }
        mCurrentWorkspace = workspace;
        if (mIsBatchMode) {
            exitBatchMode();
        }
        if (workspace != WORKSPACE_ACTIVE) {
            mSelectedTag = null;
            dismissTagFilterPopup();
        }
        if (mCurrentWorkspace == WORKSPACE_TRASHED && mHeatmapDayStartMs > 0) {
            mHeatmapDayStartMs = 0;
            mHeatmapDayEndMs = 0;
            if (mFilterDateBanner != null) {
                mFilterDateBanner.setVisibility(View.GONE);
            }
        }

        if (mCurrentWorkspace == WORKSPACE_ACTIVE) {
            refreshCategoryFilterBar();
        }
        updateNavigationAndTitle();
        updateEmptyState();

        invalidateOptionsMenu();
        performQuery(mCurrentFilter);
    }

    /**
     * 获取当前激活的工作区常量。
     *
     * @return 工作区标识整数（{@link #WORKSPACE_ACTIVE}、{@link #WORKSPACE_ARCHIVED} 或 {@link #WORKSPACE_TRASHED}）
     */
    public int getCurrentWorkspace() {
        return mCurrentWorkspace;
    }

    /**
     * 根据当前工作区、选中笔记本与标签同步顶部栏可见性及 ActionBar 标题。
     */
    private void updateNavigationAndTitle() {
        if (mCurrentWorkspace == WORKSPACE_ACTIVE) {
            if (mCategoryFilterBar != null) mCategoryFilterBar.setVisibility(View.VISIBLE);
            if (mWorkspaceBannerBar != null) mWorkspaceBannerBar.setVisibility(View.GONE);
            if (mFabAdd != null) mFabAdd.setVisibility(mIsBatchMode ? View.GONE : View.VISIBLE);
            updateTagFilterButton(mCachedAvailableTags);

            boolean hasSelectedTag = (mSelectedTag != null && mSelectedTag.length() > 0);
            if (mCurrentCategory == null) {
                if (hasSelectedTag) {
                    setTitle(getString(R.string.filter_tag_title_format, mSelectedTag));
                } else {
                    setTitle(R.string.title_notes_list);
                }
            } else {
                String categoryTitle = (mCurrentCategory.length() == 0)
                        ? getString(R.string.filter_category_uncategorized)
                        : mCurrentCategory;
                if (hasSelectedTag) {
                    setTitle(getString(R.string.tag_filter_combined_title, categoryTitle, mSelectedTag));
                } else {
                    setTitle(categoryTitle);
                }
            }
        } else if (mCurrentWorkspace == WORKSPACE_ARCHIVED) {
            if (mCategoryFilterBar != null) mCategoryFilterBar.setVisibility(View.GONE);
            if (mBtnTagFilterContainer != null) mBtnTagFilterContainer.setVisibility(View.GONE);
            dismissTagFilterPopup();
            if (mWorkspaceBannerBar != null) mWorkspaceBannerBar.setVisibility(View.VISIBLE);
            if (mFabAdd != null) mFabAdd.setVisibility(View.GONE);
            setTitle(R.string.workspace_archived);
        } else {
            if (mCategoryFilterBar != null) mCategoryFilterBar.setVisibility(View.GONE);
            if (mBtnTagFilterContainer != null) mBtnTagFilterContainer.setVisibility(View.GONE);
            dismissTagFilterPopup();
            if (mWorkspaceBannerBar != null) mWorkspaceBannerBar.setVisibility(View.VISIBLE);
            if (mFabAdd != null) mFabAdd.setVisibility(View.GONE);
            setTitle(R.string.workspace_trashed);
        }
        updateWorkspaceBannerTitle();
    }

    /**
     * 更新已归档或最近删除空间顶部横幅中的计数提示文本。
     */
    private void updateWorkspaceBannerTitle() {
        if (mTextWorkspaceBannerTitle == null) {
            return;
        }
        int count = (mAdapter != null) ? mAdapter.getCount() : 0;
        if (mCurrentWorkspace == WORKSPACE_ARCHIVED) {
            mTextWorkspaceBannerTitle.setText(
                    getString(R.string.workspace_banner_archived, count));
        } else if (mCurrentWorkspace == WORKSPACE_TRASHED) {
            mTextWorkspaceBannerTitle.setText(
                    getString(R.string.workspace_banner_trashed, count));
        }
    }

    /**
     * 刷新顶部横向笔记本分类胶囊栏及右侧固定 {@code #标签} 筛选按钮。
     * <p>
     * {@code category_chips_container} 仅展示笔记本分类（全部笔记、各笔记本、未分类）；
     * 若分类列表未变化，则原地更新已有胶囊选中态而不销毁重建子视图。
     */
    void refreshCategoryFilterBar() {
        if (mCategoryChipsContainer == null) {
            return;
        }

        List<String> categories = NotebookHubDialog.getMergedNotebooks(this, getContentResolver());
        List<String> expectedKeys = new ArrayList<String>(categories.size() + 2);
        expectedKeys.add(null);
        expectedKeys.addAll(categories);
        expectedKeys.add("");

        if (expectedKeys.equals(mRenderedCategoryKeys)
                && mCategoryChipsContainer.getChildCount() == expectedKeys.size()) {
            updateCategoryChipSelectionInPlace();
        } else {
            mCategoryChipsContainer.removeAllViews();
            mRenderedCategoryKeys.clear();
            mRenderedCategoryKeys.addAll(expectedKeys);

            // “全部笔记”胶囊
            addCategoryChip(getString(R.string.filter_category_all), null);

            // 各自定义笔记本胶囊
            for (String cat : categories) {
                addCategoryChip(cat, cat);
            }

            // “未分类”胶囊
            addCategoryChip(getString(R.string.filter_category_uncategorized), "");
        }

        refreshAvailableTagsForCurrentCategory();
        updateTagFilterButton(mCachedAvailableTags);
    }

    /**
     * 按当前工作区与分类刷新可用标签缓存，并在当前选中标签失效时自动重置为 {@code null}。
     */
    private void refreshAvailableTagsForCurrentCategory() {
        if (mCurrentWorkspace == WORKSPACE_ACTIVE) {
            mCachedAvailableTags = TagHelper.queryDistinctTags(getContentResolver(), mCurrentCategory);
        } else {
            mCachedAvailableTags = Collections.emptyList();
        }
        validateSelectedTagForCurrentCategory(mCachedAvailableTags);
    }

    /**
     * 校验当前激活标签在当前分类/工作区下是否有效；若无效或已切至归档/回收站则清除标签筛选。
     *
     * @param availableTags 当前分类下可用标签列表
     */
    private void validateSelectedTagForCurrentCategory(List<String> availableTags) {
        if (mCurrentWorkspace != WORKSPACE_ACTIVE) {
            mSelectedTag = null;
            return;
        }
        if (mSelectedTag != null && mSelectedTag.length() > 0) {
            if (availableTags == null || !availableTags.contains(mSelectedTag)) {
                mSelectedTag = null;
            }
        }
    }

    /**
     * 原地刷新顶部已有分类胶囊的选中样式，避免无谓的视图销毁与重建。
     */
    private void updateCategoryChipSelectionInPlace() {
        if (mCategoryChipsContainer == null) {
            return;
        }
        int childCount = mCategoryChipsContainer.getChildCount();
        for (int i = 0; i < childCount; i++) {
            View child = mCategoryChipsContainer.getChildAt(i);
            if (!(child instanceof TextView)) {
                continue;
            }
            TextView chip = (TextView) child;
            String categoryValue = (String) chip.getTag();
            boolean isSelected = isCategorySelected(categoryValue);
            applyCategoryChipStyle(chip, isSelected);
        }
    }

    /**
     * 判断指定分类键值是否与当前激活分类一致。
     *
     * @param categoryValue 分类键值（{@code null} 为全部，{@code ""} 为未分类）
     * @return 是否处于选中状态
     */
    private boolean isCategorySelected(String categoryValue) {
        return (mCurrentCategory == null && categoryValue == null)
                || (mCurrentCategory != null && mCurrentCategory.equals(categoryValue));
    }

    /**
     * 更新顶部右侧固定标签筛选按钮（{@code #} / {@code #标签 ×}）的显隐与纸墨样式。
     *
     * @param availableTags 当前分类下的可用标签列表
     */
    private void updateTagFilterButton(List<String> availableTags) {
        if (mBtnTagFilterContainer == null || mBtnTagFilter == null || mBtnClearTagFilter == null) {
            return;
        }
        if (mCurrentWorkspace != WORKSPACE_ACTIVE) {
            mBtnTagFilterContainer.setVisibility(View.GONE);
            return;
        }

        boolean hasSelectedTag = (mSelectedTag != null && mSelectedTag.length() > 0);
        if (!hasSelectedTag && (availableTags == null || availableTags.isEmpty())) {
            mBtnTagFilterContainer.setVisibility(View.GONE);
            return;
        }

        mBtnTagFilterContainer.setVisibility(View.VISIBLE);
        int cornerRadius = UiInsetsHelper.dpToPx(this, 8f);
        int fillColor = hasSelectedTag ? 0xFF1F1F23 : 0xFFECEEF2;
        int rippleColor = hasSelectedTag ? 0x2EFFFFFF : 0x1A1F1F23;

        Object prevState = mBtnTagFilterContainer.getTag(R.id.btn_tag_filter_container);
        Drawable existingBg = mBtnTagFilterContainer.getBackground();
        if (!(prevState instanceof Boolean)
                || ((Boolean) prevState).booleanValue() != hasSelectedTag
                || !(existingBg instanceof RippleDrawable)) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(cornerRadius);
            bg.setColor(fillColor);
            mBtnTagFilterContainer.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(rippleColor), bg, null));
            mBtnTagFilterContainer.setTag(R.id.btn_tag_filter_container, Boolean.valueOf(hasSelectedTag));
        }

        if (hasSelectedTag) {
            mBtnTagFilter.setText(getString(R.string.filter_tag_title_format, mSelectedTag));
            mBtnTagFilter.setTextColor(0xFFFFFFFF);
            mBtnTagFilter.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            mBtnTagFilter.setPadding(
                    UiInsetsHelper.dpToPx(this, 10f),
                    UiInsetsHelper.dpToPx(this, 6f),
                    UiInsetsHelper.dpToPx(this, 4f),
                    UiInsetsHelper.dpToPx(this, 6f));
            mBtnClearTagFilter.setVisibility(View.VISIBLE);
        } else {
            mBtnTagFilter.setText("#");
            mBtnTagFilter.setTextColor(0xFF1A1A1A);
            mBtnTagFilter.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            mBtnTagFilter.setPadding(
                    UiInsetsHelper.dpToPx(this, 11f),
                    UiInsetsHelper.dpToPx(this, 6f),
                    UiInsetsHelper.dpToPx(this, 11f),
                    UiInsetsHelper.dpToPx(this, 6f));
            mBtnClearTagFilter.setVisibility(View.GONE);
        }
    }

    /**
     * 在顶部右侧标签筛选按钮下方弹出纸墨风格标签选择浮层（{@link PopupWindow}）。
     */
    void showTagFilterPopup() {
        dismissTagFilterPopup();
        if (mBtnTagFilterContainer == null || isFinishing() || isDestroyed()) {
            return;
        }

        final List<String> tags = TagHelper.queryDistinctTags(getContentResolver(), mCurrentCategory);
        mCachedAvailableTags = tags;

        LinearLayout cardRoot = new LinearLayout(this);
        cardRoot.setOrientation(LinearLayout.VERTICAL);
        int cardPad = UiInsetsHelper.dpToPx(this, 6f);
        cardRoot.setPadding(cardPad, cardPad, cardPad, cardPad);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setCornerRadius(UiInsetsHelper.dpToPx(this, 12f));
        cardBg.setColor(0xFFFFFFFF);
        cardBg.setStroke(Math.max(1, UiInsetsHelper.dpToPx(this, 1f)), 0xFFECEEF2);
        cardRoot.setBackground(cardBg);
        cardRoot.setClipToOutline(true);

        TextView headerView = new TextView(this);
        headerView.setText(R.string.tag_filter_popup_title);
        headerView.setTextColor(0xFF666B75);
        headerView.setTextSize(12);
        headerView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        headerView.setPadding(
                UiInsetsHelper.dpToPx(this, 10f),
                UiInsetsHelper.dpToPx(this, 6f),
                UiInsetsHelper.dpToPx(this, 10f),
                UiInsetsHelper.dpToPx(this, 6f));
        cardRoot.addView(headerView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        View divider = new View(this);
        divider.setBackgroundColor(0xFFECEEF2);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, UiInsetsHelper.dpToPx(this, 1f)));
        divLp.bottomMargin = UiInsetsHelper.dpToPx(this, 4f);
        cardRoot.addView(divider, divLp);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setVerticalScrollBarEnabled(true);
        LinearLayout rowsContainer = new LinearLayout(this);
        rowsContainer.setOrientation(LinearLayout.VERTICAL);

        // 首行：“全部标签”
        rowsContainer.addView(buildTagPopupRow(
                getString(R.string.tag_filter_all),
                mSelectedTag == null,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dismissTagFilterPopup();
                        setTagFilter(null);
                    }
                }));

        if (tags.isEmpty()) {
            TextView emptyRow = new TextView(this);
            emptyRow.setText(R.string.tag_filter_empty);
            emptyRow.setTextColor(0xFF999EA8);
            emptyRow.setTextSize(13);
            emptyRow.setPadding(
                    UiInsetsHelper.dpToPx(this, 10f),
                    UiInsetsHelper.dpToPx(this, 10f),
                    UiInsetsHelper.dpToPx(this, 10f),
                    UiInsetsHelper.dpToPx(this, 10f));
            rowsContainer.addView(emptyRow);
        } else {
            for (final String tag : tags) {
                final boolean isSelected = tag.equals(mSelectedTag);
                rowsContainer.addView(buildTagPopupRow(
                        getString(R.string.filter_tag_title_format, tag),
                        isSelected,
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                dismissTagFilterPopup();
                                setTagFilter(isSelected ? null : tag);
                            }
                        }));
            }
        }

        scrollView.addView(rowsContainer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        cardRoot.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int desiredWidth = Math.min(
                UiInsetsHelper.dpToPx(this, 220f),
                Math.max(UiInsetsHelper.dpToPx(this, 160f), screenWidth - UiInsetsHelper.dpToPx(this, 32f)));
        int maxPopupHeight = Math.min(
                UiInsetsHelper.dpToPx(this, 300f),
                (int) (screenHeight * 0.45f));

        cardRoot.measure(
                View.MeasureSpec.makeMeasureSpec(desiredWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxPopupHeight, View.MeasureSpec.AT_MOST));
        int finalHeight = Math.min(cardRoot.getMeasuredHeight(), maxPopupHeight);

        mTagFilterPopup = new PopupWindow(cardRoot, desiredWidth, finalHeight, true);
        mTagFilterPopup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        mTagFilterPopup.setOutsideTouchable(true);
        mTagFilterPopup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        mTagFilterPopup.setElevation(UiInsetsHelper.dpToPx(this, 8f));
        mTagFilterPopup.setOnDismissListener(new PopupWindow.OnDismissListener() {
            @Override
            public void onDismiss() {
                mTagFilterPopup = null;
            }
        });

        int anchorWidth = mBtnTagFilterContainer.getWidth();
        int xOff = anchorWidth - desiredWidth;
        int yOff = UiInsetsHelper.dpToPx(this, 6f);
        mTagFilterPopup.showAsDropDown(mBtnTagFilterContainer, xOff, yOff);
    }

    /**
     * 构建标签筛选浮层中的单行纸墨选项视图（含暖黄选中态、水波纹与右侧对勾图标）。
     *
     * @param label           行展示文本
     * @param isSelected      是否处于当前选中状态
     * @param onClickListener 点击回调
     * @return 构建完成的行容器视图
     */
    private View buildTagPopupRow(String label, boolean isSelected, View.OnClickListener onClickListener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(UiInsetsHelper.dpToPx(this, 40f));
        row.setClickable(true);
        row.setFocusable(true);
        row.setPadding(
                UiInsetsHelper.dpToPx(this, 10f),
                UiInsetsHelper.dpToPx(this, 8f),
                UiInsetsHelper.dpToPx(this, 10f),
                UiInsetsHelper.dpToPx(this, 8f));

        GradientDrawable rowBg = new GradientDrawable();
        rowBg.setShape(GradientDrawable.RECTANGLE);
        rowBg.setCornerRadius(UiInsetsHelper.dpToPx(this, 8f));
        rowBg.setColor(isSelected ? 0xFFFFF4D9 : 0x00000000);
        row.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x1A1F1F23), rowBg, null));

        TextView textView = new TextView(this);
        textView.setText(label);
        textView.setTextSize(13.5f);
        textView.setSingleLine(true);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        textView.setTextColor(isSelected ? 0xFF1A1A1A : 0xFF4B5563);
        textView.setTypeface(Typeface.create(Typeface.DEFAULT,
                isSelected ? Typeface.BOLD : Typeface.NORMAL));
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        row.addView(textView, textLp);

        ImageView checkView = new ImageView(this);
        int checkSize = UiInsetsHelper.dpToPx(this, 16f);
        checkView.setImageResource(R.drawable.card_ic_check);
        checkView.setColorFilter(0xFF1A1A1A, PorterDuff.Mode.SRC_IN);
        checkView.setVisibility(isSelected ? View.VISIBLE : View.INVISIBLE);
        LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(checkSize, checkSize);
        checkLp.leftMargin = UiInsetsHelper.dpToPx(this, 8f);
        row.addView(checkView, checkLp);

        row.setOnClickListener(onClickListener);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        row.setLayoutParams(rowLp);
        return row;
    }

    /**
     * 安全关闭当前展示中的标签筛选浮层。
     */
    void dismissTagFilterPopup() {
        if (mTagFilterPopup != null) {
            PopupWindow popup = mTagFilterPopup;
            mTagFilterPopup = null;
            if (popup.isShowing()) {
                popup.dismiss();
            }
        }
    }

    /**
     * 获取当前显示中的标签筛选浮层实例（仅供仪器测试校验浮层展示与交互）。
     *
     * @return 当前浮层实例，未显示时为 {@code null}
     */
    PopupWindow getTagFilterPopup() {
        return mTagFilterPopup;
    }

    /**
     * 设置当前激活的标签筛选并刷新列表。
     *
     * @param tag 目标标签名；传 {@code null} 或空白字符串表示显示全部标签
     */
    void setTagFilter(String tag) {
        if (tag != null && tag.trim().length() == 0) {
            tag = null;
        }
        mSelectedTag = tag;
        if (mCachedAvailableTags.isEmpty() && mCurrentWorkspace == WORKSPACE_ACTIVE) {
            mCachedAvailableTags = TagHelper.queryDistinctTags(getContentResolver(), mCurrentCategory);
        }
        updateTagFilterButton(mCachedAvailableTags);
        updateNavigationAndTitle();
        performQuery(mCurrentFilter);
    }

    /**
     * 获取当前激活的标签筛选值。
     *
     * @return 当前筛选标签名，未激活时返回 {@code null}
     */
    String getSelectedTag() {
        return mSelectedTag;
    }

    /**
     * 向顶部横向筛选栏添加一个利落 8dp 圆角笔记本分类筛选标签。
     *
     * @param label         标签显示名称
     * @param categoryValue 对应分类值（{@code null} 为全部，{@code ""} 为未分类）
     */
    private void addCategoryChip(String label, final String categoryValue) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(13);
        chip.setGravity(Gravity.CENTER);
        chip.setMinHeight(UiInsetsHelper.dpToPx(this, 34f));
        chip.setTag(categoryValue);

        int padH = UiInsetsHelper.dpToPx(this, 12f);
        int padV = UiInsetsHelper.dpToPx(this, 6f);
        chip.setPadding(padH, padV, padH, padV);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = UiInsetsHelper.dpToPx(this, 8f);
        chip.setLayoutParams(lp);

        applyCategoryChipStyle(chip, isCategorySelected(categoryValue));

        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setCategoryFilter(categoryValue);
            }
        });

        mCategoryChipsContainer.addView(chip);
    }

    /**
     * 为单个分类胶囊应用或原地更新纸墨选中/未选中视觉样式，避免无变化时重复创建 Drawable。
     *
     * @param chip       分类胶囊文本视图
     * @param isSelected 是否处于当前选中态
     */
    private void applyCategoryChipStyle(TextView chip, boolean isSelected) {
        Object prevState = chip.getTag(R.id.category_chips_container);
        Drawable existingBg = chip.getBackground();
        if (prevState instanceof Boolean
                && ((Boolean) prevState).booleanValue() == isSelected
                && existingBg instanceof RippleDrawable) {
            return;
        }

        int fillColor = isSelected ? 0xFF1F1F23 : 0xFFECEEF2;
        int rippleColor = isSelected ? 0x2EFFFFFF : 0x1A1F1F23;
        chip.setTextColor(isSelected ? 0xFFFFFFFF : 0xFF4B5563);
        chip.setTypeface(Typeface.create(Typeface.DEFAULT,
                isSelected ? Typeface.BOLD : Typeface.NORMAL));

        if (prevState instanceof Boolean && existingBg instanceof RippleDrawable) {
            RippleDrawable ripple = (RippleDrawable) existingBg;
            if (ripple.getNumberOfLayers() > 0 && ripple.getDrawable(0) instanceof GradientDrawable) {
                ((GradientDrawable) ripple.getDrawable(0)).setColor(fillColor);
                ripple.setColor(ColorStateList.valueOf(rippleColor));
                chip.setTag(R.id.category_chips_container, Boolean.valueOf(isSelected));
                return;
            }
        }

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(UiInsetsHelper.dpToPx(this, 8f));
        bg.setColor(fillColor);
        chip.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor), bg, null));
        chip.setTag(R.id.category_chips_container, Boolean.valueOf(isSelected));
    }

    /**
     * 设置当前激活的笔记本分类筛选，校验关联标签有效性并刷新列表。
     *
     * @param category 分类名称（{@code null} 为全部，{@code ""} 为未分类）
     */
    void setCategoryFilter(String category) {
        mCurrentCategory = category;
        if (mCategoryChipsContainer != null
                && !mRenderedCategoryKeys.isEmpty()
                && mCategoryChipsContainer.getChildCount() == mRenderedCategoryKeys.size()) {
            updateCategoryChipSelectionInPlace();
            refreshAvailableTagsForCurrentCategory();
            updateTagFilterButton(mCachedAvailableTags);
        } else {
            refreshCategoryFilterBar();
        }
        updateNavigationAndTitle();
        performQuery(mCurrentFilter);
    }

    /**
     * 获取当前激活的笔记本分类筛选值。
     *
     * @return 分类名称字符串，未限定分类时返回 {@code null}
     */
    String getCurrentCategory() {
        return mCurrentCategory;
    }

    /**
     * 按当前工作区、热力图日期范围、搜索关键词、笔记本分类与精确标签条件查询笔记并刷新列表适配器。
     *
     * @param queryText 搜索关键词，为 {@code null} 或空串时不限制关键字
     */
    void performQuery(String queryText) {
        mCurrentFilter = queryText;

        Uri uri = getIntent().getData();
        if (uri == null) {
            uri = NotePad.Notes.CONTENT_URI;
        }

        List<String> selectionParts = new ArrayList<String>();
        List<String> selectionArgsList = new ArrayList<String>();

        // 1. Workspace filter
        if (mCurrentWorkspace == WORKSPACE_ACTIVE) {
            selectionParts.add("(" + NotePad.Notes.COLUMN_NAME_STATUS + " IS NULL OR "
                    + NotePad.Notes.COLUMN_NAME_STATUS + " = " + NotePad.Notes.STATUS_ACTIVE + ")");
        } else if (mCurrentWorkspace == WORKSPACE_ARCHIVED) {
            selectionParts.add("(" + NotePad.Notes.COLUMN_NAME_STATUS + " = "
                    + NotePad.Notes.STATUS_ARCHIVED + ")");
        } else {
            selectionParts.add("(" + NotePad.Notes.COLUMN_NAME_STATUS + " = "
                    + NotePad.Notes.STATUS_TRASHED + ")");
        }

        // 2. Heatmap single-day filter
        if (mHeatmapDayStartMs > 0 && mHeatmapDayEndMs > 0) {
            selectionParts.add("((created >= ? AND created <= ?) OR (modified >= ? AND modified <= ?))");
            selectionArgsList.add(String.valueOf(mHeatmapDayStartMs));
            selectionArgsList.add(String.valueOf(mHeatmapDayEndMs));
            selectionArgsList.add(String.valueOf(mHeatmapDayStartMs));
            selectionArgsList.add(String.valueOf(mHeatmapDayEndMs));
        }

        // 3. Search query filter (title, note body, or structured tags)
        if (queryText != null && queryText.trim().length() > 0) {
            selectionParts.add("(" + NotePad.Notes.COLUMN_NAME_TITLE + " LIKE ? OR "
                    + NotePad.Notes.COLUMN_NAME_NOTE + " LIKE ? OR "
                    + NotePad.Notes.COLUMN_NAME_TAGS + " LIKE ?)");
            String pattern = "%" + queryText.trim() + "%";
            selectionArgsList.add(pattern);
            selectionArgsList.add(pattern);
            selectionArgsList.add(pattern);
        }

        // 4. Category filter (active workspace)
        if (mCurrentWorkspace == WORKSPACE_ACTIVE && mCurrentCategory != null) {
            if (mCurrentCategory.length() == 0) {
                selectionParts.add("(" + NotePad.Notes.COLUMN_NAME_CATEGORY + " IS NULL OR "
                        + NotePad.Notes.COLUMN_NAME_CATEGORY + " = '')");
            } else {
                selectionParts.add(NotePad.Notes.COLUMN_NAME_CATEGORY + " = ?");
                selectionArgsList.add(mCurrentCategory);
            }
        }

        // 5. Exact structured tag filter (comma-boundary match)
        if (mSelectedTag != null && mSelectedTag.trim().length() > 0) {
            selectionParts.add(TagHelper.buildExactTagSelection());
            selectionArgsList.add(TagHelper.buildExactTagSelectionArg(mSelectedTag));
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
        updateWorkspaceBannerTitle();
        if (mIsBatchMode && mBatchActionBar != null && mAdapter != null) {
            mBatchActionBar.updateSelectionState(mSelectedIds.size(), mAdapter.getCount());
        }
    }

    /**
     * 组合有效排序语句：活跃空间优先按置顶降序，其次拼接当前选择的二级排序规则。
     *
     * @return 传递给 ContentProvider 的 SQL ORDER BY 子句
     */
    private String buildEffectiveSortOrder() {
        if (mCurrentWorkspace == WORKSPACE_ACTIVE) {
            return NotePad.Notes.COLUMN_NAME_IS_PINNED + " DESC, " + mSecondarySortOrder;
        } else {
            return mSecondarySortOrder;
        }
    }

    /**
     * 根据当前筛选条件与工作区类型更新列表空状态提示的标题与副标题。
     */
    private void updateEmptyState() {
        if (mEmptyTitleView == null || mEmptySubtitleView == null) {
            return;
        }

        if (mCurrentFilter != null && mCurrentFilter.trim().length() > 0) {
            mEmptyTitleView.setText(R.string.empty_search_title);
            mEmptySubtitleView.setText(R.string.empty_search_subtitle);
        } else if (mSelectedTag != null && mSelectedTag.trim().length() > 0) {
            mEmptyTitleView.setText(R.string.empty_search_title);
            mEmptySubtitleView.setText(R.string.empty_tag_filter_subtitle);
        } else if (mHeatmapDayStartMs > 0) {
            mEmptyTitleView.setText(R.string.empty_search_title);
            mEmptySubtitleView.setText(R.string.empty_heatmap_day_subtitle);
        } else if (mCurrentWorkspace == WORKSPACE_ARCHIVED) {
            mEmptyTitleView.setText(R.string.empty_archived_title);
            mEmptySubtitleView.setText(R.string.empty_archived_subtitle);
        } else if (mCurrentWorkspace == WORKSPACE_TRASHED) {
            mEmptyTitleView.setText(R.string.empty_trashed_title);
            mEmptySubtitleView.setText(R.string.empty_trashed_subtitle);
        } else {
            mEmptyTitleView.setText(R.string.empty_notes_title);
            mEmptySubtitleView.setText(R.string.empty_notes_subtitle);
        }
    }

    /**
     * 处理列表项点击事件：批量模式下切换勾选态，常规模式下返回选定 URI 或跳转至编辑器。
     *
     * @param l        触发点击的 ListView
     * @param v        被点击的列表项视图
     * @param position 列表项索引位置
     * @param id       对应笔记数据库记录 ID
     */
    @Override
    protected void onListItemClick(ListView l, View v, int position, long id) {
        if (mIsBatchMode) {
            toggleItemSelection(id);
            return;
        }

        Uri uri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, id);
        String action = getIntent().getAction();

        if (Intent.ACTION_PICK.equals(action) || Intent.ACTION_GET_CONTENT.equals(action)) {
            setResult(RESULT_OK, new Intent().setData(uri));
        } else {
            Intent editIntent = new Intent(Intent.ACTION_EDIT, uri);
            editIntent.setClass(this, NoteEditor.class);
            startActivity(editIntent);
        }
    }

    // =========================================================================
    // 批量多选模式
    // =========================================================================

    /**
     * 进入多选批量操作模式并显示底部悬浮操作胶囊栏。
     *
     * @param initialSelectedId 触发进入时默认勾选的笔记 ID（小于等于 0 时不预选）
     */
    public void enterBatchMode(long initialSelectedId) {
        mIsBatchMode = true;
        registerBatchBackCallback();
        mSelectedIds.clear();
        if (initialSelectedId > 0) {
            mSelectedIds.add(initialSelectedId);
        }
        if (mFabAdd != null) {
            mFabAdd.setVisibility(View.GONE);
        }
        if (mBatchActionBar != null) {
            mBatchActionBar.setVisibility(View.VISIBLE);
            mBatchActionBar.setWorkspaceMode(mCurrentWorkspace);
            mBatchActionBar.updateSelectionState(mSelectedIds.size(),
                    (mAdapter != null) ? mAdapter.getCount() : 0);
        }
        if (mAdapter != null) {
            mAdapter.notifyDataSetChanged();
        }
        invalidateOptionsMenu();
    }

    /**
     * 退出批量多选模式、清空已选集合并恢复新建悬浮按钮。
     */
    public void exitBatchMode() {
        mIsBatchMode = false;
        unregisterBatchBackCallback();
        mSelectedIds.clear();
        if (mBatchActionBar != null) {
            mBatchActionBar.setVisibility(View.GONE);
        }
        if (mFabAdd != null && mCurrentWorkspace == WORKSPACE_ACTIVE) {
            mFabAdd.setVisibility(View.VISIBLE);
        }
        if (mAdapter != null) {
            mAdapter.notifyDataSetChanged();
        }
        invalidateOptionsMenu();
    }

    /**
     * 判断当前是否处于批量多选模式。
     *
     * @return 处于批量模式返回 {@code true}，否则返回 {@code false}
     */
    public boolean isBatchMode() {
        return mIsBatchMode;
    }

    /**
     * 获取当前已勾选笔记 ID 的防御性拷贝集合。
     *
     * @return 已勾选笔记 ID 集合副本
     */
    public Set<Long> getSelectedIds() {
        return new HashSet<Long>(mSelectedIds);
    }

    /**
     * 切换单条笔记在批量模式下的勾选状态并刷新胶囊栏计数。
     *
     * @param noteId 目标笔记数据库 ID
     */
    public void toggleItemSelection(long noteId) {
        if (mSelectedIds.contains(noteId)) {
            mSelectedIds.remove(noteId);
        } else {
            mSelectedIds.add(noteId);
        }
        if (mBatchActionBar != null && mAdapter != null) {
            mBatchActionBar.updateSelectionState(mSelectedIds.size(), mAdapter.getCount());
        }
        if (mAdapter != null) {
            mAdapter.notifyDataSetChanged();
        }
    }

    /**
     * 切换批量操作中的“全选 / 全不选”状态并刷新所有列表项勾选外观。
     */
    private void handleBatchSelectAllToggle() {
        if (mAdapter == null) return;
        int total = mAdapter.getCount();
        if (mSelectedIds.size() >= total) {
            mSelectedIds.clear();
        } else {
            Cursor cursor = mAdapter.getCursor();
            if (cursor != null) {
                int originalPos = cursor.getPosition();
                try {
                    if (cursor.moveToFirst()) {
                        do {
                            long id = cursor.getLong(COLUMN_INDEX_ID);
                            mSelectedIds.add(id);
                        } while (cursor.moveToNext());
                    }
                } finally {
                    cursor.moveToPosition(originalPos);
                }
            }
        }
        if (mBatchActionBar != null) {
            mBatchActionBar.updateSelectionState(mSelectedIds.size(), total);
        }
        mAdapter.notifyDataSetChanged();
    }

    /**
     * 根据当前所在工作区批量执行“归档”或“恢复为活跃笔记”操作。
     */
    private void handleBatchArchiveOrRestore() {
        if (mSelectedIds.isEmpty()) {
            Toast.makeText(this, R.string.batch_select_none_toast, Toast.LENGTH_SHORT).show();
            return;
        }

        int targetStatus;
        int toastRes;
        if (mCurrentWorkspace == WORKSPACE_ACTIVE) {
            targetStatus = NotePad.Notes.STATUS_ARCHIVED;
            toastRes = R.string.batch_archived_format;
        } else {
            targetStatus = NotePad.Notes.STATUS_ACTIVE;
            toastRes = R.string.batch_restored_format;
        }

        int count = 0;
        for (Long id : mSelectedIds) {
            Uri uri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, id);
            ContentValues values = new ContentValues();
            values.put(NotePad.Notes.COLUMN_NAME_STATUS, targetStatus);
            if (targetStatus == NotePad.Notes.STATUS_ARCHIVED) {
                values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);
            }
            getContentResolver().update(uri, values, null, null);
            count++;
        }

        Toast.makeText(this, String.format(getString(toastRes), count), Toast.LENGTH_SHORT).show();
        exitBatchMode();
        refreshCategoryFilterBar();
        performQuery(mCurrentFilter);
        updateInsights();
    }

    /**
     * 弹出可视化 3×2 色卡网格对话框，为所有已勾选笔记批量更换卡片配色。
     */
    private void handleBatchColorChange() {
        if (mSelectedIds.isEmpty()) {
            Toast.makeText(this, R.string.batch_select_none_toast, Toast.LENGTH_SHORT).show();
            return;
        }

        int commonColor = resolveCommonSelectedColor();
        CardColorHelper.showColorPickerDialog(this, commonColor,
                new CardColorHelper.OnColorSelectedListener() {
                    @Override
                    public void onColorSelected(int chosenColor) {
                        int count = 0;
                        for (Long id : mSelectedIds) {
                            Uri uri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, id);
                            ContentValues values = new ContentValues();
                            values.put(NotePad.Notes.COLUMN_NAME_COLOR, chosenColor);
                            getContentResolver().update(uri, values, null, null);
                            count++;
                        }
                        Toast.makeText(NotesList.this,
                                String.format(getString(R.string.batch_color_format), count),
                                Toast.LENGTH_SHORT).show();
                        exitBatchMode();
                        performQuery(mCurrentFilter);
                    }
                });
    }

    /**
     * 若当前批量勾选的全部笔记共享同一卡片配色，则返回该规范化色值以便选择器预高亮；
     * 若混合了多种配色或无法确定，则返回 {@code 0}。
     *
     * @return 共同的规范化色值常量，或 {@code 0}
     */
    private int resolveCommonSelectedColor() {
        if (mAdapter == null || mSelectedIds.isEmpty()) {
            return 0;
        }
        Cursor cursor = mAdapter.getCursor();
        if (cursor == null || cursor.isClosed()) {
            return 0;
        }
        int savedPos = cursor.getPosition();
        int commonColor = 0;
        try {
            if (cursor.moveToFirst()) {
                do {
                    long id = cursor.getLong(COLUMN_INDEX_ID);
                    if (mSelectedIds.contains(id)) {
                        int rawColor = cursor.isNull(COLUMN_INDEX_COLOR)
                                ? NotePad.Notes.COLOR_DEFAULT_WHITE
                                : cursor.getInt(COLUMN_INDEX_COLOR);
                        int norm = CardColorHelper.normalizeColor(rawColor);
                        if (commonColor == 0) {
                            commonColor = norm;
                        } else if (commonColor != norm) {
                            return 0;
                        }
                    }
                } while (cursor.moveToNext());
            }
        } finally {
            if (savedPos >= 0 && savedPos < cursor.getCount()) {
                cursor.moveToPosition(savedPos);
            }
        }
        return commonColor;
    }

    /**
     * 批量删除已勾选笔记：回收站内弹窗确认后彻底删除，其余空间则软删除移至最近删除。
     */
    private void handleBatchDeleteOrTrash() {
        if (mSelectedIds.isEmpty()) {
            Toast.makeText(this, R.string.batch_select_none_toast, Toast.LENGTH_SHORT).show();
            return;
        }

        if (mCurrentWorkspace == WORKSPACE_TRASHED) {
            // Permanent hard delete
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle(R.string.dialog_delete_title)
                    .setMessage(getString(R.string.dialog_batch_delete_message, mSelectedIds.size()))
                    .setPositiveButton(R.string.dialog_delete_confirm, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            int count = 0;
                            for (Long id : mSelectedIds) {
                                Uri uri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, id);
                                getContentResolver().delete(uri, null, null);
                                count++;
                            }
                            Toast.makeText(NotesList.this,
                                    String.format(getString(R.string.batch_deleted_format), count),
                                    Toast.LENGTH_SHORT).show();
                            exitBatchMode();
                            refreshCategoryFilterBar();
                            performQuery(mCurrentFilter);
                            updateInsights();
                        }
                    })
                    .setNegativeButton(R.string.dialog_delete_cancel, null)
                    .create();
            dialog.show();
            PaperDialogHelper.applyPaperStyle(dialog, this, true);
        } else {
            // Soft delete into Trash
            int count = 0;
            for (Long id : mSelectedIds) {
                Uri uri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, id);
                ContentValues values = new ContentValues();
                values.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_TRASHED);
                values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);
                getContentResolver().update(uri, values, null, null);
                count++;
            }
            Toast.makeText(this, String.format(getString(R.string.batch_trashed_format), count),
                    Toast.LENGTH_SHORT).show();
            exitBatchMode();
            refreshCategoryFilterBar();
            performQuery(mCurrentFilter);
            updateInsights();
        }
    }

    // =========================================================================
    // 单条笔记生命周期操作与测试委托方法
    // =========================================================================

    /**
     * 切换单条笔记的置顶状态并刷新排序。
     *
     * @param noteId 目标笔记 ID
     * @param pin    {@code true} 为置顶，{@code false} 为取消置顶
     */
    void toggleNotePin(long noteId, boolean pin) {
        Uri noteUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, noteId);
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, pin ? 1 : 0);
        getContentResolver().update(noteUri, values, null, null);
        performQuery(mCurrentFilter);
        Toast.makeText(this, pin ? R.string.note_pinned : R.string.note_unpinned,
                Toast.LENGTH_SHORT).show();
    }

    /**
     * 将单条笔记软删除移入“最近删除”回收站并自动取消置顶。
     *
     * @param noteId 目标笔记 ID
     */
    void moveNoteToTrash(long noteId) {
        Uri noteUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, noteId);
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_TRASHED);
        values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);
        getContentResolver().update(noteUri, values, null, null);
        refreshCategoryFilterBar();
        performQuery(mCurrentFilter);
        updateInsights();
        Toast.makeText(this, R.string.note_trashed, Toast.LENGTH_SHORT).show();
    }

    /**
     * 将已归档或已删除的单条笔记恢复至活跃空间。
     *
     * @param noteId 目标笔记 ID
     */
    void restoreNote(long noteId) {
        Uri noteUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, noteId);
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
        getContentResolver().update(noteUri, values, null, null);
        refreshCategoryFilterBar();
        performQuery(mCurrentFilter);
        updateInsights();
        Toast.makeText(this, R.string.note_restored, Toast.LENGTH_SHORT).show();
    }

    /**
     * 将单条笔记归档并自动取消置顶。
     *
     * @param noteId 目标笔记 ID
     */
    void archiveNote(long noteId) {
        Uri noteUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, noteId);
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ARCHIVED);
        values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);
        getContentResolver().update(noteUri, values, null, null);
        refreshCategoryFilterBar();
        performQuery(mCurrentFilter);
        updateInsights();
        Toast.makeText(this, R.string.note_archived, Toast.LENGTH_SHORT).show();
    }

    /**
     * 取消归档，将单条笔记恢复至活跃空间。
     *
     * @param noteId 目标笔记 ID
     */
    void unarchiveNote(long noteId) {
        restoreNote(noteId);
    }

    /**
     * 按行 ID 彻底硬删除单条笔记（保留用于仪器测试直接调用兼容）。
     *
     * @param noteId 目标笔记 ID
     */
    void deleteNoteById(long noteId) {
        Uri noteUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, noteId);
        getContentResolver().delete(noteUri, null, null);
        refreshCategoryFilterBar();
        performQuery(mCurrentFilter);
        updateInsights();
        Toast.makeText(this, R.string.note_deleted, Toast.LENGTH_SHORT).show();
    }

    /**
     * 弹窗二次确认后清空“最近删除”回收站内的全部笔记。
     */
    void emptyTrash() {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_empty_trash_title)
                .setMessage(R.string.dialog_empty_trash_message)
                .setPositiveButton(R.string.dialog_empty_trash_confirm, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        getContentResolver().delete(
                                NotePad.Notes.CONTENT_URI,
                                NotePad.Notes.COLUMN_NAME_STATUS + " = ?",
                                new String[] { String.valueOf(NotePad.Notes.STATUS_TRASHED) }
                        );
                        performQuery(mCurrentFilter);
                        updateInsights();
                        Toast.makeText(NotesList.this, R.string.trash_emptied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .create();
        dialog.show();
        PaperDialogHelper.applyPaperStyle(dialog, this, true);
    }

    /**
     * 委托 {@link BackupRestoreHelper} 将全部笔记导出为本地 JSON 备份文件。
     *
     * @return 成功导出的笔记条数；空库或失败时返回负值
     */
    int backupNotesToFile() {
        return BackupRestoreHelper.backupNotesToFile(this, getContentResolver());
    }

    /**
     * 委托 {@link BackupRestoreHelper} 从本地 JSON 备份文件恢复并去重导入笔记。
     *
     * @return 成功导入的笔记条数；文件不存在返回 {@code -2}，其余错误返回负值
     */
    int restoreNotesFromFile() {
        int count = BackupRestoreHelper.restoreNotesFromFile(this, getContentResolver());
        if (count > 0) {
            refreshCategoryFilterBar();
            performQuery(mCurrentFilter);
            updateInsights();
        }
        return count;
    }

    /**
     * 以纯文本方式分享单条笔记内容。
     *
     * @param title    笔记标题
     * @param content  笔记正文
     * @param category 所属笔记本分类
     */
    void shareNote(String title, String content, String category) {
        NoteShareHelper.sharePlainText(this, title, content, category);
    }

    /**
     * 弹窗确认后永久删除指定笔记。
     *
     * @param noteId 目标笔记 ID
     * @param title  笔记标题（保留签名兼容）
     */
    void confirmAndDeleteNote(final long noteId, String title) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_delete_title)
                .setMessage(getString(R.string.dialog_delete_message))
                .setPositiveButton(R.string.dialog_delete_confirm, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        deleteNoteById(noteId);
                    }
                })
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .create();
        dialog.show();
        PaperDialogHelper.applyPaperStyle(dialog, this, true);
    }

    // =========================================================================
    // Options & Context Menu Handling
    // =========================================================================

    /**
     * 取消尚未触发的搜索防抖回调。
     */
    private void cancelPendingSearch() {
        if (mPendingSearchRunnable != null) {
            mSearchHandler.removeCallbacks(mPendingSearchRunnable);
            mPendingSearchRunnable = null;
        }
    }

    /**
     * 按 200ms 防抖延迟调度搜索查询；当输入为空时立即取消待执行任务并立刻刷新列表。
     *
     * @param queryText 搜索框输入文本
     */
    private void scheduleDebouncedQuery(final String queryText) {
        cancelPendingSearch();
        if (queryText == null || queryText.trim().length() == 0) {
            performQuery(queryText);
            return;
        }
        mPendingSearchRunnable = new Runnable() {
            @Override
            public void run() {
                mPendingSearchRunnable = null;
                performQuery(queryText);
            }
        };
        mSearchHandler.postDelayed(mPendingSearchRunnable, SEARCH_DEBOUNCE_MS);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_options_menu, menu);

        MenuItem searchItem = menu.findItem(R.id.menu_search);
        if (searchItem != null) {
            SearchView searchView = (SearchView) searchItem.getActionView();
            if (searchView != null) {
                searchView.setQueryHint(getString(R.string.search_hint));
                styleLightSearchView(searchView);
                searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                    @Override
                    public boolean onQueryTextSubmit(String query) {
                        cancelPendingSearch();
                        performQuery(query);
                        return true;
                    }

                    @Override
                    public boolean onQueryTextChange(String newText) {
                        scheduleDebouncedQuery(newText);
                        return true;
                    }
                });
                searchView.setOnCloseListener(new SearchView.OnCloseListener() {
                    @Override
                    public boolean onClose() {
                        cancelPendingSearch();
                        performQuery(null);
                        return false;
                    }
                });
            }
        }

        Intent intent = new Intent(null, getIntent().getData());
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);

        return super.onCreateOptionsMenu(menu);
    }

    /**
     * 为浅色 ActionBar 下的原生 {@link SearchView} 统一深墨色输入文字、浅灰提示词与深墨图标，
     * 防止在 {@code #F7F7F8} 浅底上出现浅色文字或白色图标隐身问题。
     *
     * @param searchView 菜单中的原生搜索控件
     */
    private void styleLightSearchView(SearchView searchView) {
        if (searchView == null) {
            return;
        }
        tintSearchViewHierarchy(searchView);
    }

    /**
     * 递归遍历 {@link SearchView} 内部视图树，将输入框文字/提示色及搜索/关闭图标统一着色为清晰深墨色，
     * 并为输入框容器应用柔和 {@code #ECEEF2} 圆角底板（避免使用不推荐的反射或动态资源名查找）。
     *
     * @param view 当前遍历的视图节点
     */
    private void tintSearchViewHierarchy(View view) {
        if (view instanceof EditText) {
            EditText editText = (EditText) view;
            editText.setTextColor(0xFF1A1A1A);
            editText.setHintTextColor(0xFF999EA8);
            if (editText.getParent() instanceof View) {
                View plate = (View) editText.getParent();
                GradientDrawable plateBg = new GradientDrawable();
                plateBg.setShape(GradientDrawable.RECTANGLE);
                plateBg.setCornerRadius(UiInsetsHelper.dpToPx(this, 8f));
                plateBg.setColor(0xFFECEEF2);
                plate.setBackground(plateBg);
                int padH = UiInsetsHelper.dpToPx(this, 8f);
                plate.setPadding(padH, 0, padH, 0);
            }
        } else if (view instanceof TextView) {
            TextView tv = (TextView) view;
            tv.setTextColor(0xFF1A1A1A);
            tv.setHintTextColor(0xFF999EA8);
        } else if (view instanceof ImageView) {
            ((ImageView) view).setColorFilter(0xFF1A1A1A, PorterDuff.Mode.SRC_IN);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                tintSearchViewHierarchy(group.getChildAt(i));
            }
        }
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        super.onPrepareOptionsMenu(menu);

        boolean isActive = (mCurrentWorkspace == WORKSPACE_ACTIVE);
        boolean isArchived = (mCurrentWorkspace == WORKSPACE_ARCHIVED);
        boolean isTrashed = (mCurrentWorkspace == WORKSPACE_TRASHED);
        boolean hasItems = (mAdapter != null && mAdapter.getCount() > 0);

        MenuItem insightsItem = menu.findItem(R.id.menu_insights);
        if (insightsItem != null) {
            insightsItem.setVisible(isActive || isArchived);
        }

        MenuItem randomWalkItem = menu.findItem(R.id.menu_random_walk);
        if (randomWalkItem != null) {
            randomWalkItem.setVisible(isActive);
        }

        MenuItem batchItem = menu.findItem(R.id.menu_batch_mode);
        if (batchItem != null) {
            batchItem.setVisible(hasItems || mIsBatchMode);
            batchItem.setTitle(mIsBatchMode ? R.string.menu_exit_batch_mode : R.string.menu_batch_mode);
        }

        MenuItem sortItem = menu.findItem(R.id.menu_sort);
        if (sortItem != null) {
            sortItem.setVisible(isActive || isArchived);
            syncCheckedSortMenuItem(menu);
        }

        MenuItem backupItem = menu.findItem(R.id.menu_backup_restore);
        if (backupItem != null) {
            backupItem.setVisible(isActive);
        }

        MenuItem pasteItem = menu.findItem(R.id.menu_paste);
        if (pasteItem != null) {
            ClipboardManager clipboard = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            pasteItem.setVisible(isActive && clipboard != null && clipboard.hasPrimaryClip());
        }

        MenuItem emptyTrashItem = menu.findItem(R.id.menu_empty_trash);
        if (emptyTrashItem != null) {
            emptyTrashItem.setVisible(isTrashed);
            emptyTrashItem.setEnabled(hasItems);
        }

        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.menu_insights) {
            openInsightsDialog();
            return true;
        } else if (id == R.id.menu_paste) {
            Intent pasteIntent = new Intent(Intent.ACTION_PASTE, getIntent().getData());
            pasteIntent.setClass(this, NoteEditor.class);
            startActivity(pasteIntent);
            return true;
        } else if (id == R.id.menu_random_walk) {
            RandomWalkDialog.show(this);
            return true;
        } else if (id == R.id.menu_batch_mode) {
            if (mIsBatchMode) {
                exitBatchMode();
            } else {
                enterBatchMode(-1);
            }
            return true;
        } else if (id == R.id.menu_empty_trash) {
            emptyTrash();
            return true;
        } else if (id == R.id.menu_sort_modified) {
            mSecondarySortOrder = NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " DESC";
            item.setChecked(true);
            invalidateOptionsMenu();
            performQuery(mCurrentFilter);
            return true;
        } else if (id == R.id.menu_sort_created) {
            mSecondarySortOrder = NotePad.Notes.COLUMN_NAME_CREATE_DATE + " DESC";
            item.setChecked(true);
            invalidateOptionsMenu();
            performQuery(mCurrentFilter);
            return true;
        } else if (id == R.id.menu_sort_title) {
            mSecondarySortOrder = NotePad.Notes.COLUMN_NAME_TITLE + " COLLATE LOCALIZED ASC";
            item.setChecked(true);
            invalidateOptionsMenu();
            performQuery(mCurrentFilter);
            return true;
        } else if (id == R.id.menu_sort_color) {
            mSecondarySortOrder = NotePad.Notes.COLUMN_NAME_COLOR + " ASC, "
                    + NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " DESC";
            item.setChecked(true);
            invalidateOptionsMenu();
            performQuery(mCurrentFilter);
            return true;
        } else if (id == R.id.menu_backup_restore) {
            showBackupRestoreDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /**
     * 根据当前生效的次级排序规则同步排序子菜单中的单选勾选状态。
     *
     * @param menu 选项菜单实例
     */
    private void syncCheckedSortMenuItem(Menu menu) {
        int checkedId = R.id.menu_sort_modified;
        if (mSecondarySortOrder != null) {
            if (mSecondarySortOrder.startsWith(NotePad.Notes.COLUMN_NAME_CREATE_DATE)) {
                checkedId = R.id.menu_sort_created;
            } else if (mSecondarySortOrder.startsWith(NotePad.Notes.COLUMN_NAME_TITLE)) {
                checkedId = R.id.menu_sort_title;
            } else if (mSecondarySortOrder.startsWith(NotePad.Notes.COLUMN_NAME_COLOR)) {
                checkedId = R.id.menu_sort_color;
            }
        }
        MenuItem checkedItem = menu.findItem(checkedId);
        if (checkedItem != null) {
            checkedItem.setChecked(true);
        }
    }

    @Override
    public void onCreateContextMenu(ContextMenu menu, View v, ContextMenuInfo menuInfo) {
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

        MenuItem openItem = menu.findItem(R.id.context_open);
        MenuItem pinItem = menu.findItem(R.id.context_pin);
        MenuItem archiveItem = menu.findItem(R.id.context_archive);
        MenuItem restoreItem = menu.findItem(R.id.context_restore);
        MenuItem shareItem = menu.findItem(R.id.context_share);
        MenuItem copyItem = menu.findItem(R.id.context_copy);
        MenuItem deleteItem = menu.findItem(R.id.context_delete);

        boolean isPinned = !cursor.isNull(COLUMN_INDEX_IS_PINNED) && cursor.getInt(COLUMN_INDEX_IS_PINNED) != 0;
        if (pinItem != null) {
            pinItem.setTitle(isPinned ? R.string.menu_unpin : R.string.menu_pin);
            pinItem.setVisible(mCurrentWorkspace == WORKSPACE_ACTIVE);
        }

        if (mCurrentWorkspace == WORKSPACE_ACTIVE) {
            if (openItem != null) openItem.setTitle(R.string.menu_open);
            if (archiveItem != null) {
                archiveItem.setTitle(R.string.menu_archive);
                archiveItem.setVisible(true);
            }
            if (restoreItem != null) restoreItem.setVisible(false);
            if (shareItem != null) shareItem.setVisible(true);
            if (copyItem != null) copyItem.setVisible(true);
            if (deleteItem != null) deleteItem.setTitle(R.string.menu_trash);
        } else if (mCurrentWorkspace == WORKSPACE_ARCHIVED) {
            if (openItem != null) openItem.setTitle(R.string.menu_open);
            if (archiveItem != null) {
                archiveItem.setTitle(R.string.menu_unarchive);
                archiveItem.setVisible(true);
            }
            if (restoreItem != null) restoreItem.setVisible(false);
            if (shareItem != null) shareItem.setVisible(true);
            if (copyItem != null) copyItem.setVisible(true);
            if (deleteItem != null) deleteItem.setTitle(R.string.menu_trash);
        } else { // WORKSPACE_TRASHED
            if (openItem != null) openItem.setTitle(R.string.menu_view_content);
            if (archiveItem != null) archiveItem.setVisible(false);
            if (restoreItem != null) {
                restoreItem.setTitle(R.string.menu_restore);
                restoreItem.setVisible(true);
            }
            if (shareItem != null) shareItem.setVisible(false);
            if (copyItem != null) copyItem.setVisible(false);
            if (deleteItem != null) deleteItem.setTitle(R.string.menu_delete_permanent);
        }

        if (mCurrentWorkspace != WORKSPACE_TRASHED) {
            Intent intent = new Intent(null, Uri.withAppendedPath(getIntent().getData(),
                    Integer.toString((int) info.id)));
            intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
            menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                    new ComponentName(this, NotesList.class), null, intent, 0, null);
        }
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

        Uri noteUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, info.id);
        int id = item.getItemId();

        if (id == R.id.context_open) {
            Intent editIntent = new Intent(Intent.ACTION_EDIT, noteUri);
            editIntent.setClass(this, NoteEditor.class);
            startActivity(editIntent);
            return true;
        } else if (id == R.id.context_pin) {
            Cursor c = (Cursor) getListAdapter().getItem(info.position);
            boolean isPinned = c != null && !c.isNull(COLUMN_INDEX_IS_PINNED)
                    && c.getInt(COLUMN_INDEX_IS_PINNED) != 0;
            toggleNotePin(info.id, !isPinned);
            return true;
        } else if (id == R.id.context_archive) {
            if (mCurrentWorkspace == WORKSPACE_ARCHIVED) {
                restoreNote(info.id);
            } else {
                archiveNote(info.id);
            }
            return true;
        } else if (id == R.id.context_restore) {
            restoreNote(info.id);
            return true;
        } else if (id == R.id.context_batch) {
            enterBatchMode(info.id);
            return true;
        } else if (id == R.id.context_share) {
            Cursor c = (Cursor) getListAdapter().getItem(info.position);
            if (c != null) {
                String title = c.getString(COLUMN_INDEX_TITLE);
                String note = c.getString(COLUMN_INDEX_NOTE);
                String cat = c.getString(COLUMN_INDEX_CATEGORY);
                int color = c.isNull(COLUMN_INDEX_COLOR)
                        ? NotePad.Notes.COLOR_DEFAULT_WHITE : c.getInt(COLUMN_INDEX_COLOR);
                long mod = c.getLong(COLUMN_INDEX_MODIFICATION_DATE);
                NoteShareHelper.showShareDialog(this, info.id, title, note, cat, color, mod);
            }
            return true;
        } else if (id == R.id.context_copy) {
            ClipboardManager clipboard = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newUri(getContentResolver(), "Note", noteUri));
            return true;
        } else if (id == R.id.context_delete) {
            if (mCurrentWorkspace == WORKSPACE_TRASHED) {
                Cursor c = (Cursor) getListAdapter().getItem(info.position);
                String title = (c != null) ? c.getString(COLUMN_INDEX_TITLE) : "";
                confirmAndDeleteNote(info.id, title);
            } else {
                moveNoteToTrash(info.id);
            }
            return true;
        }
        return false;
    }

    /**
     * 弹出备份与恢复功能选择对话框（导出 JSON、从文件恢复、复制备份 JSON 到剪贴板）。
     */
    private void showBackupRestoreDialog() {
        String[] options = new String[] {
                getString(R.string.backup_action_export),
                getString(R.string.backup_action_import),
                getString(R.string.backup_action_copy_json)
        };

        AlertDialog dialog = new AlertDialog.Builder(this)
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
                                Toast.makeText(NotesList.this, R.string.backup_empty_error,
                                        Toast.LENGTH_SHORT).show();
                            }
                        } else if (which == 1) {
                            int count = restoreNotesFromFile();
                            if (count >= 0) {
                                Toast.makeText(NotesList.this,
                                        String.format(Locale.getDefault(),
                                                getString(R.string.restore_success_format), count),
                                        Toast.LENGTH_SHORT).show();
                            } else if (count == -2) {
                                Toast.makeText(NotesList.this, R.string.restore_file_not_found,
                                        Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(NotesList.this, R.string.backup_error,
                                        Toast.LENGTH_SHORT).show();
                            }
                        } else if (which == 2) {
                            try {
                                String json = BackupRestoreHelper.exportNotesToJsonString(getContentResolver());
                                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                                if (cm != null) {
                                    cm.setPrimaryClip(ClipData.newPlainText("Notes Backup", json));
                                    Toast.makeText(NotesList.this, R.string.backup_copied_plain_toast,
                                            Toast.LENGTH_SHORT).show();
                                }
                            } catch (Exception e) {
                                Toast.makeText(NotesList.this, R.string.backup_error, Toast.LENGTH_SHORT).show();
                            }
                        }
                    }
                })
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .create();
        dialog.show();
        PaperDialogHelper.applyPaperStyle(dialog, this, false);
    }
}
