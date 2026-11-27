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

import com.example.android.notepad.util.CardColorHelper;
import com.example.android.notepad.util.EditorUndoManager;
import com.example.android.notepad.util.NoteCardRenderer;
import com.example.android.notepad.util.NoteShareHelper;
import com.example.android.notepad.util.PaperDialogHelper;
import com.example.android.notepad.util.PaperPatternHelper;
import com.example.android.notepad.util.RichTextSpanHelper;
import com.example.android.notepad.util.TagHelper;
import com.example.android.notepad.util.TodoHelper;
import com.example.android.notepad.util.UiInsetsHelper;
import com.example.android.notepad.widget.CategoryPickerDialog;

import android.annotation.SuppressLint;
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
import android.content.res.Resources;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.DynamicDrawableSpan;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 笔记编辑与详情浏览 Activity。
 * <p>
 * 负责处理笔记的查看（{@link Intent#ACTION_VIEW}）、编辑（{@link Intent#ACTION_EDIT}）、
 * 新建（{@link Intent#ACTION_INSERT}）以及剪贴板粘贴创建（{@link Intent#ACTION_PASTE}）。
 * 集成浅色一体化自定义顶栏（含步进式撤销/重做）、支持三种信纸底纹的 {@link LinedEditText}、
 * 底部双形态一级栏（悬浮圆角胶囊 / 贴键盘通栏）与防跳动二级面板（格式 / 外观 / 添加）、
 * 所见即所得富文本（H1/H2/B/I/U/S/高亮/清除格式）、待办清单与列表自动续行、
 * 笔记本分类与多标签管理，以及基于 {@link UiInsetsHelper} 的 Edge-to-Edge 与 IME 安全区避让。
 */
public class NoteEditor extends Activity {
    private static final String TAG = "NoteEditor";

    /** 纸张背景色偏好文件名（向后兼容旧版配置键）。 */
    public static final String PREFS_NAME = "notepad_prefs";
    /** 纸张背景色偏好存储键。 */
    public static final String PREF_KEY_BG_COLOR = "paper_bg_color";
    /** 从指定笔记本新建笔记时传入的初始分类 Intent Extra 键名。 */
    public static final String EXTRA_INITIAL_CATEGORY = "com.example.android.notepad.INITIAL_CATEGORY";

    /** 纸张默认纯白背景色。 */
    public static final int COLOR_PAPER_WHITE = NotePad.Notes.COLOR_DEFAULT_WHITE;
    /** 纸张暖黄背景色。 */
    public static final int COLOR_PAPER_WARM = NotePad.Notes.COLOR_WARM_YELLOW;
    /** 纸张护眼绿背景色。 */
    public static final int COLOR_PAPER_GREEN = NotePad.Notes.COLOR_EYE_GREEN;
    /** 纸张极客蓝背景色。 */
    public static final int COLOR_PAPER_BLUE = NotePad.Notes.COLOR_GEEK_BLUE;
    /** 纸张珊瑚粉背景色。 */
    public static final int COLOR_PAPER_PINK = NotePad.Notes.COLOR_CORAL_PINK;
    /** 纸张雾霭紫背景色（6 色主题体系扩展）。 */
    public static final int COLOR_PAPER_LAVENDER = NotePad.Notes.COLOR_MIST_LAVENDER;

    /** 未完成待办项行首前缀符号。 */
    public static final String TODO_UNCHECKED_PREFIX = "\u2610 ";
    /** 已完成待办项行首前缀符号。 */
    public static final String TODO_CHECKED_PREFIX = "\u2611 ";

    /** 底部二级面板展开模式枚举。 */
    public enum BottomPanelMode {
        /** 未展开任何二级面板。 */
        NONE,
        /** 格式设置二级面板（段落、行内文字样式、列表与待办）。 */
        FORMAT,
        /** 外观设置二级面板（6 色纸张色卡 + 3 种信纸底纹）。 */
        APPEARANCE,
        /** 添加内容二级面板（分割线、标签、笔记本、导出长图）。 */
        INSERT
    }

    /**
     * 编辑器外观面板单个色卡配方定义（独立封装，便于后续一键替换为 {@code CardColorHelper.getAllThemes()}）。
     */
    public static final class EditorColorSpec {
        /** 写入数据库的纸张色值常量。 */
        public final int storageColor;
        /** 色卡预览填充底色。 */
        public final int fillColor;
        /** 色卡预览边框色。 */
        public final int borderColor;
        /** 色卡左侧强调条色值。 */
        public final int accentColor;
        /** 色卡展示名称字符串资源 ID。 */
        public final int nameResId;

        /**
         * 构造编辑器色卡配方对象。
         */
        public EditorColorSpec(int storageColor, int fillColor, int borderColor,
                               int accentColor, int nameResId) {
            this.storageColor = storageColor;
            this.fillColor = fillColor;
            this.borderColor = borderColor;
            this.accentColor = accentColor;
            this.nameResId = nameResId;
        }
    }

    /*
     * 笔记详情查询投影列定义。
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

    // Activity 瞬态快照保存键
    private static final String ORIGINAL_CONTENT = "origContent";
    private static final String ORIGINAL_TITLE = "origTitle";
    private static final String ORIGINAL_CATEGORY = "origCategory";
    private static final String ORIGINAL_COLOR = "origColor";
    private static final String ORIGINAL_PINNED = "origPinned";
    private static final String ORIGINAL_STATUS = "origStatus";
    private static final String ORIGINAL_TAGS = "origTags";
    private static final String ORIGINAL_STYLE_SPANS = "origStyleSpans";

    // 编辑/新建状态常量
    private static final int STATE_EDIT = 0;
    private static final int STATE_INSERT = 1;

    // 核心状态与视图引用
    private int mState;
    private Uri mUri;
    private Cursor mCursor;
    private View mRootView;
    private View mEditorTopBar;
    private ImageButton mBtnEditorBack;
    private View mUndoRedoGroup;
    private ImageButton mBtnEditorUndo;
    private ImageButton mBtnEditorRedo;
    private ImageButton mBtnEditorShare;
    private TextView mBtnEditorDone;
    private ImageButton mBtnEditorMore;
    private TextView mBtnEditorRestore;
    private TextView mBtnEditorDeletePermanent;
    private ImageButton mBtnEditorPin;
    private EditText mTitleText;
    private TextView mMetaText;
    private View mMetaDivider;
    private TextView mCategoryChip;
    private LinearLayout mEditorTagBar;
    private TextView mAddTagButton;
    private EditText mText;

    // 底部三态栏与二级面板视图引用
    private View mBottomContainer;
    private View mEditorQuickBar;
    private View mEditorQuickDivider;
    private View mFloatingDock;
    private View mBtnDockTodo;
    private TextView mBtnDockFormat;
    private View mBtnDockAppearance;
    private View mBtnDockInsert;
    private View mBtnBarParagraph;
    private View mBtnBarTodo;
    private TextView mBtnBarFormat;
    private View mBtnBarAppearance;
    private View mBtnBarInsert;
    private View mSecondaryPanelContainer;
    private TextView mPanelTitleText;
    private View mPanelFormat;
    private View mPanelAppearance;
    private View mPanelInsert;
    private LinearLayout mColorGridContainer;

    // 格式面板按钮引用
    private TextView mBtnFormatHeading;
    private TextView mBtnFormatSubheading;
    private TextView mBtnFormatH3;
    private TextView mBtnFormatBody;
    private TextView mBtnFormatQuote;
    private TextView mBtnFormatBold;
    private TextView mBtnFormatItalic;
    private TextView mBtnFormatUnderline;
    private TextView mBtnFormatStrike;
    private TextView mBtnFormatHighlight;
    private TextView mBtnFormatClear;
    private TextView mBtnFormatBullet;
    private TextView mBtnFormatNumber;
    private TextView mBtnAlignLeft;
    private TextView mBtnAlignCenter;
    private TextView mBtnAlignRight;
    private TextView mBtnTodoToggle;

    // 外观面板底纹切换按钮与色卡视图缓存
    private TextView mBtnPatternPlain;
    private TextView mBtnPatternLined;
    private TextView mBtnPatternDots;
    private final List<View> mColorCardViews = new ArrayList<View>();
    private final List<EditorColorSpec> mColorCardSpecs = new ArrayList<EditorColorSpec>();
    private PopupWindow mParagraphPopup;
    private Object mBackInvokedCallback;
    private boolean mBackCallbackRegistered = false;

    // 撤销/重做与软键盘/面板防跳动状态
    private final EditorUndoManager mUndoManager = new EditorUndoManager();
    private final EditorUndoManager.SnapshotProvider mSnapshotProvider =
            new EditorUndoManager.SnapshotProvider() {
                @Override
                public EditorUndoManager.EditorSnapshot capture() {
                    return captureEditorSnapshot();
                }
            };
    private BottomPanelMode mActivePanel = BottomPanelMode.NONE;
    private boolean mImeVisible = false;
    private int mNavBarBottomPx = 0;
    private int mLastImeNetHeightPx = 0;
    private int mBaseDockBottomMarginPx = 0;
    private int mBaseBottomContainerBottomPadPx = 0;
    private int mCurrentPaperPattern = PaperPatternHelper.PATTERN_PLAIN;

    // 原始数据快照（用于会话级回滚 menu_revert）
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
    private String mMetaFormatString;
    private int mLastMetaCharCount = -1;
    private long mLastMetaMinuteBucket = -1L;
    private String mLastMetaDateStr = null;

    /**
     * 自定义支持多底纹（无纹 / 极细横线 / 克制点阵）的多行正文输入框。
     * <p>
     * 复用预分配画笔避免在 {@link #onDraw(Canvas)} 中产生额外对象分配，
     * 并在光标或选区变化时通知外部监听器同步富文本格式按钮状态。
     */
    public static class LinedEditText extends EditText {
        /**
         * 光标位置或选区范围变化回调接口。
         */
        public interface OnSelectionChangedListener {
            /**
             * 当输入法或用户操作改变光标/选区起止位置时触发。
             *
             * @param selStart 选区起始字符索引
             * @param selEnd   选区结束字符索引
             */
            void onSelectionChanged(int selStart, int selEnd);
        }

        private final Rect mRect;
        private final Paint mPaint;
        private final Paint mDotPaint;
        private final Paint mDotShaderPaint;
        private final Matrix mDotShaderMatrix;
        private final int mDotSpacingPx;
        private final float mDotRadiusPx;
        private int mDotColor;
        private Bitmap mDotTileBitmap;
        private BitmapShader mDotShader;
        private int mCachedDotTileColor = 0;
        private int mCachedDotTileSpacing = 0;
        private int mPaperPattern = PaperPatternHelper.PATTERN_PLAIN;
        private OnSelectionChangedListener mSelectionChangedListener;

        /**
         * 从 XML 布局创建支持多底纹的信纸输入框并初始化复用画笔。
         *
         * @param context 上下文对象
         * @param attrs   XML 属性集
         */
        public LinedEditText(Context context, AttributeSet attrs) {
            super(context, attrs);
            mRect = new Rect();
            float density = (context != null && context.getResources() != null)
                    ? context.getResources().getDisplayMetrics().density
                    : 1f;

            int initialPatternColor = PaperPatternHelper.resolvePatternColor(COLOR_PAPER_WHITE);
            mPaint = new Paint();
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(Math.max(1f, density * 0.75f));
            mPaint.setColor(initialPatternColor);

            mDotColor = initialPatternColor;
            mDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            mDotPaint.setStyle(Paint.Style.FILL);
            mDotPaint.setColor(initialPatternColor);

            mDotShaderPaint = new Paint();
            mDotShaderMatrix = new Matrix();

            mDotSpacingPx = Math.max(16, UiInsetsHelper.dpToPx(context, 22f));
            mDotRadiusPx = Math.max(1f, density * 1.0f);
        }

        /**
         * 设置信纸底纹绘制模式并触发重绘。
         *
         * @param pattern 底纹模式常量（{@link PaperPatternHelper#PATTERN_PLAIN} 等）
         */
        public void setPaperPattern(int pattern) {
            int normalized = PaperPatternHelper.normalizePattern(pattern);
            if (mPaperPattern != normalized) {
                mPaperPattern = normalized;
                invalidate();
            }
        }

        /**
         * 获取当前信纸底纹绘制模式。
         *
         * @return 当前底纹模式常量
         */
        public int getPaperPattern() {
            return mPaperPattern;
        }

        /**
         * 根据当前纸张背景色刷新底纹画笔颜色，保证横线与点阵在任意彩纸上均保持克制可读。
         *
         * @param bgColor 纸张背景 ARGB 色值
         */
        public void setPaperBackgroundColor(int bgColor) {
            int patternColor = PaperPatternHelper.resolvePatternColor(bgColor);
            mPaint.setColor(patternColor);
            mDotColor = patternColor;
            mDotPaint.setColor(patternColor);
            if (mPaperPattern != PaperPatternHelper.PATTERN_PLAIN) {
                invalidate();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            releaseDotTileCache();
        }

        /**
         * 释放点阵平铺瓦片位图缓存，避免窗口分离后残留位图内存。
         */
        private void releaseDotTileCache() {
            mDotShaderPaint.setShader(null);
            mDotShader = null;
            mCachedDotTileColor = 0;
            mCachedDotTileSpacing = 0;
            if (mDotTileBitmap != null) {
                if (!mDotTileBitmap.isRecycled()) {
                    mDotTileBitmap.recycle();
                }
                mDotTileBitmap = null;
            }
        }

        /**
         * 懒加载并缓存单格（{@code mDotSpacingPx x mDotSpacingPx}）点阵平铺 {@link BitmapShader}，
         * 仅在点阵颜色或间距变化时重建，消除每帧数百次抗锯齿 {@code drawCircle} 调用。
         */
        private void ensureDotShader() {
            if (mDotShader != null && mDotTileBitmap != null && !mDotTileBitmap.isRecycled()
                    && mCachedDotTileColor == mDotColor
                    && mCachedDotTileSpacing == mDotSpacingPx) {
                return;
            }
            releaseDotTileCache();
            int size = Math.max(16, mDotSpacingPx);
            Bitmap tile = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas tileCanvas = new Canvas(tile);
            mDotPaint.setColor(mDotColor);
            float center = size * 0.5f;
            tileCanvas.drawCircle(center, center, mDotRadiusPx, mDotPaint);
            mDotTileBitmap = tile;
            mDotShader = new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            mDotShaderPaint.setShader(mDotShader);
            mCachedDotTileColor = mDotColor;
            mCachedDotTileSpacing = size;
        }

        /**
         * 注册选区变化监听器。
         *
         * @param listener 选区变化回调实例，传 {@code null} 可清除监听
         */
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
            if (mPaperPattern == PaperPatternHelper.PATTERN_LINED) {
                drawLinedPaper(canvas);
            } else if (mPaperPattern == PaperPatternHelper.PATTERN_DOTS) {
                drawDottedPaper(canvas);
            }
            super.onDraw(canvas);
        }

        private void drawLinedPaper(Canvas canvas) {
            int count = getLineCount();
            Rect r = mRect;
            int lastBaseline = getPaddingTop();
            int left = getPaddingLeft();
            int right = Math.max(left, getWidth() - getPaddingRight());

            for (int i = 0; i < count; i++) {
                int baseline = getLineBounds(i, r);
                canvas.drawLine(r.left, baseline + 2, r.right, baseline + 2, mPaint);
                lastBaseline = baseline;
                left = r.left;
                right = r.right;
            }

            // 正文较短时补绘可视区域空白行信纸横线，确保切换即所见
            int lineHeight = Math.max(1, getLineHeight());
            int visibleBottom = getScrollY() + getHeight() - getPaddingBottom();
            int nextY = (count > 0) ? (lastBaseline + lineHeight) : (getPaddingTop() + lineHeight);
            while (nextY < visibleBottom) {
                canvas.drawLine(left, nextY + 2, right, nextY + 2, mPaint);
                nextY += lineHeight;
            }
        }

        private void drawDottedPaper(Canvas canvas) {
            int left = getPaddingLeft();
            int right = getWidth() - getPaddingRight();
            int top = Math.max(getPaddingTop(), getScrollY());
            int bottom = getScrollY() + getHeight() - getPaddingBottom();
            if (right <= left || bottom <= top) {
                return;
            }
            ensureDotShader();
            if (mDotShader == null) {
                return;
            }
            mDotShaderMatrix.setTranslate(left, getPaddingTop());
            mDotShader.setLocalMatrix(mDotShaderMatrix);
            canvas.drawRect(left, top, right, bottom, mDotShaderPaint);
        }
    }

    /**
     * 初始化编辑器页面、解析启动 Intent、配置浅色一体化系统栏与软键盘避让并绑定全部交互控件。
     *
     * @param savedInstanceState 销毁重建时恢复的原始快照状态，首次启动为 {@code null}
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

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

        mCursor = queryNoteCursor();

        if (Intent.ACTION_PASTE.equals(action)) {
            performPaste();
            mState = STATE_EDIT;
        }

        setContentView(R.layout.note_editor);
        bindViews();
        configureSystemBarsAndInsets();
        wireTopBarActions();
        wireHeaderActions();
        wireBottomBarAndPanelActions();
        wireEditorWatchersAndSelection();

        // 恢复保存的信纸底纹偏好
        mCurrentPaperPattern = PaperPatternHelper.getPaperPattern(this);
        applyPaperPatternToEditor(mCurrentPaperPattern);

        // 绑定撤销/重做历史状态监听
        mUndoManager.setHistoryStateListener(new EditorUndoManager.HistoryStateListener() {
            @Override
            public void onHistoryStateChanged(boolean canUndo, boolean canRedo) {
                updateUndoRedoButtons(canUndo, canRedo);
            }
        });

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

        updateBottomChromeVisibility();
    }

    /**
     * 绑定页面中所有顶栏、元数据栏、正文区、底部双形态一级栏与二级面板控件。
     */
    private void bindViews() {
        mRootView = findViewById(R.id.editor_root);
        mEditorTopBar = findViewById(R.id.editor_top_bar);
        mBtnEditorBack = (ImageButton) findViewById(R.id.btn_editor_back);
        mUndoRedoGroup = findViewById(R.id.editor_undo_redo_group);
        mBtnEditorUndo = (ImageButton) findViewById(R.id.btn_editor_undo);
        mBtnEditorRedo = (ImageButton) findViewById(R.id.btn_editor_redo);
        mBtnEditorShare = (ImageButton) findViewById(R.id.btn_editor_share);
        mBtnEditorDone = (TextView) findViewById(R.id.btn_editor_done);
        mBtnEditorMore = (ImageButton) findViewById(R.id.btn_editor_more);
        mBtnEditorRestore = (TextView) findViewById(R.id.btn_editor_restore);
        mBtnEditorDeletePermanent = (TextView) findViewById(R.id.btn_editor_delete_permanent);
        mBtnEditorPin = (ImageButton) findViewById(R.id.btn_editor_pin);

        mTitleText = (EditText) findViewById(R.id.note_title);
        mMetaText = (TextView) findViewById(R.id.note_meta);
        mMetaDivider = findViewById(R.id.editor_meta_divider);
        mCategoryChip = (TextView) findViewById(R.id.btn_category_chip);
        mEditorTagBar = (LinearLayout) findViewById(R.id.editor_tag_bar);
        mAddTagButton = (TextView) findViewById(R.id.btn_add_tag);
        mText = (EditText) findViewById(R.id.note);

        mBottomContainer = findViewById(R.id.editor_bottom_container);
        mEditorQuickBar = findViewById(R.id.editor_quick_bar);
        mEditorQuickDivider = findViewById(R.id.editor_quick_divider);
        mFloatingDock = findViewById(R.id.editor_floating_dock);
        mBtnDockTodo = findViewById(R.id.btn_dock_todo);
        mBtnDockFormat = (TextView) findViewById(R.id.btn_dock_format);
        mBtnDockAppearance = findViewById(R.id.btn_dock_appearance);
        mBtnDockInsert = findViewById(R.id.btn_dock_insert);
        mBtnBarParagraph = findViewById(R.id.btn_bar_paragraph);
        mBtnBarTodo = findViewById(R.id.btn_bar_todo);
        mBtnBarFormat = (TextView) findViewById(R.id.btn_bar_format);
        mBtnBarAppearance = findViewById(R.id.btn_bar_appearance);
        mBtnBarInsert = findViewById(R.id.btn_bar_insert);

        mSecondaryPanelContainer = findViewById(R.id.editor_secondary_panel_container);
        mPanelTitleText = (TextView) findViewById(R.id.editor_panel_title);
        mPanelFormat = findViewById(R.id.editor_panel_format);
        mPanelAppearance = findViewById(R.id.editor_panel_appearance);
        mPanelInsert = findViewById(R.id.editor_panel_insert);
        mColorGridContainer = (LinearLayout) findViewById(R.id.editor_color_grid);

        mBtnFormatHeading = (TextView) findViewById(R.id.btn_format_heading);
        mBtnFormatSubheading = (TextView) findViewById(R.id.btn_format_subheading);
        mBtnFormatH3 = (TextView) findViewById(R.id.btn_format_h3);
        mBtnFormatBody = (TextView) findViewById(R.id.btn_format_body);
        mBtnFormatQuote = (TextView) findViewById(R.id.btn_format_quote);
        mBtnFormatBold = (TextView) findViewById(R.id.btn_format_bold);
        mBtnFormatItalic = (TextView) findViewById(R.id.btn_format_italic);
        mBtnFormatUnderline = (TextView) findViewById(R.id.btn_format_underline);
        mBtnFormatStrike = (TextView) findViewById(R.id.btn_format_strike);
        mBtnFormatHighlight = (TextView) findViewById(R.id.btn_format_highlight);
        mBtnFormatClear = (TextView) findViewById(R.id.btn_format_clear);
        mBtnFormatBullet = (TextView) findViewById(R.id.btn_format_bullet);
        mBtnFormatNumber = (TextView) findViewById(R.id.btn_format_number);
        mBtnAlignLeft = (TextView) findViewById(R.id.btn_align_left);
        mBtnAlignCenter = (TextView) findViewById(R.id.btn_align_center);
        mBtnAlignRight = (TextView) findViewById(R.id.btn_align_right);
        mBtnTodoToggle = (TextView) findViewById(R.id.btn_todo_toggle);

        mBtnPatternPlain = (TextView) findViewById(R.id.btn_pattern_plain);
        mBtnPatternLined = (TextView) findViewById(R.id.btn_pattern_lined);
        mBtnPatternDots = (TextView) findViewById(R.id.btn_pattern_dots);

        // 精细化格式面板第 2 行文字视觉与第 3 行居中细线图标（保留 TextView 兼容与 StateListDrawable 契约）
        // 高亮按钮“A”使用纯文本配合 StateListDrawable 选中态暖黄底+暖描边，不再写死永久黄色底块
        if (mBtnFormatStrike != null) {
            mBtnFormatStrike.setPaintFlags(mBtnFormatStrike.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        }
        if (mBtnFormatUnderline != null) {
            mBtnFormatUnderline.setPaintFlags(mBtnFormatUnderline.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        }
        setCenteredIconOnTextView(mBtnFormatBullet, R.drawable.editor_ic_bullet_list);
        setCenteredIconOnTextView(mBtnFormatNumber, R.drawable.editor_ic_number_list);
        setCenteredIconOnTextView(mBtnAlignLeft, R.drawable.editor_ic_align_left);
        setCenteredIconOnTextView(mBtnAlignCenter, R.drawable.editor_ic_align_center);
        setCenteredIconOnTextView(mBtnAlignRight, R.drawable.editor_ic_align_right);
        setCenteredIconOnTextView(mBtnTodoToggle, R.drawable.editor_ic_todo_circle);

        mBaseDockBottomMarginPx = getResources().getDimensionPixelSize(R.dimen.editor_dock_bottom_margin);
        mBaseBottomContainerBottomPadPx = (mBottomContainer != null) ? mBottomContainer.getPaddingBottom() : 0;
        mMetaDateFormat = new SimpleDateFormat(
                getString(R.string.date_time_format), Locale.getDefault());
        mMetaFormatString = getString(R.string.note_meta_format);
    }

    /**
     * 在保持 {@link TextView} 类型与状态背景的前提下，居中绘制 20dp 极简矢量图标。
     */
    private void setCenteredIconOnTextView(TextView tv, int drawableResId) {
        if (tv == null) {
            return;
        }
        Drawable drawable = getDrawable(drawableResId);
        if (drawable == null) {
            return;
        }
        int sizePx = UiInsetsHelper.dpToPx(this, 20f);
        drawable.setBounds(0, 0, sizePx, sizePx);
        final Drawable icon = drawable;
        SpannableString ss = new SpannableString(" ");
        DynamicDrawableSpan span = new DynamicDrawableSpan(DynamicDrawableSpan.ALIGN_BASELINE) {
            @Override
            public Drawable getDrawable() {
                return icon;
            }

            @Override
            public int getSize(Paint paint, CharSequence text, int start, int end,
                               Paint.FontMetricsInt fm) {
                Rect rect = icon.getBounds();
                if (fm != null) {
                    Paint.FontMetricsInt pfm = paint.getFontMetricsInt();
                    int fontHeight = pfm.descent - pfm.ascent;
                    int drHeight = rect.height();
                    int top = pfm.ascent + (fontHeight - drHeight) / 2;
                    fm.ascent = top;
                    fm.top = top;
                    fm.bottom = top + drHeight;
                    fm.descent = top + drHeight;
                }
                return rect.right;
            }

            @Override
            public void draw(Canvas canvas, CharSequence text, int start, int end,
                             float x, int top, int y, int bottom, Paint paint) {
                canvas.save();
                int transY = top + (bottom - top - icon.getBounds().height()) / 2;
                canvas.translate(x, transY);
                icon.draw(canvas);
                canvas.restore();
            }
        };
        ss.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tv.setText(ss);
    }

    /**
     * 配置浅色系统栏外观，并通过 {@link UiInsetsHelper#applyEditorRootInsets} 精准监听软键盘高度变化。
     */
    private void configureSystemBarsAndInsets() {
        UiInsetsHelper.configureLightSystemBars(this, mCurrentColor);
        UiInsetsHelper.applyEditorRootInsets(mRootView, mEditorTopBar, mBottomContainer,
                new UiInsetsHelper.ImeInsetsListener() {
                    @Override
                    public void onImeInsetsChanged(boolean imeVisible, int imeNetHeightPx, int navBarBottomPx) {
                        boolean wasImeVisible = mImeVisible;
                        mNavBarBottomPx = navBarBottomPx;
                        mImeVisible = imeVisible;
                        if (imeVisible && imeNetHeightPx > 0) {
                            mLastImeNetHeightPx = imeNetHeightPx;
                        }
                        if (!wasImeVisible && imeVisible && mActivePanel != BottomPanelMode.NONE) {
                            mActivePanel = BottomPanelMode.NONE;
                            updateEditorSoftInputPolicy();
                        }
                        if (wasImeVisible && !imeVisible) {
                            dismissParagraphPopup();
                        }
                        updateBottomContainerPadding();
                        updateFloatingDockMargin();
                        updateBottomChromeVisibility();
                    }
                });
    }

    /**
     * 绑定自定义浅色顶栏的返回、撤销、重做、分享、完成、更多及回收站恢复/彻底删除事件。
     */
    private void wireTopBarActions() {
        if (mBtnEditorBack != null) {
            mBtnEditorBack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    handleNavigateUp();
                }
            });
        }
        if (mBtnEditorUndo != null) {
            mBtnEditorUndo.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    performUndo();
                }
            });
        }
        if (mBtnEditorRedo != null) {
            mBtnEditorRedo.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    performRedo();
                }
            });
        }
        if (mBtnEditorShare != null) {
            mBtnEditorShare.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    shareCurrentNote();
                }
            });
        }
        if (mBtnEditorDone != null) {
            mBtnEditorDone.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    handleDoneAction();
                }
            });
        }
        if (mBtnEditorMore != null) {
            mBtnEditorMore.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showMoreOptionsPopup();
                }
            });
        }
        if (mBtnEditorRestore != null) {
            mBtnEditorRestore.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    restoreCurrentNote();
                }
            });
        }
        if (mBtnEditorDeletePermanent != null) {
            mBtnEditorDeletePermanent.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmAndDeleteNote();
                }
            });
        }
    }

    /**
     * 绑定元数据行中的笔记本分类、置顶图钉及多标签触发按钮。
     */
    private void wireHeaderActions() {
        if (mCategoryChip != null) {
            mCategoryChip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showCategoryDialog();
                }
            });
        }
        if (mBtnEditorPin != null) {
            mBtnEditorPin.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    togglePinState();
                }
            });
        }
        if (mAddTagButton != null) {
            mAddTagButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showTagDialog();
                }
            });
        }
    }

    /**
     * 绑定底部双形态一级栏、二级面板（格式 / 外观 / 添加）及内部全部按钮事件。
     */
    private void wireBottomBarAndPanelActions() {
        // 悬浮胶囊 4 入口
        if (mBtnDockTodo != null) {
            mBtnDockTodo.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleCurrentLineTodo();
                }
            });
        }
        if (mBtnDockFormat != null) {
            mBtnDockFormat.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSecondaryPanel(BottomPanelMode.FORMAT);
                }
            });
        }
        if (mBtnDockAppearance != null) {
            mBtnDockAppearance.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSecondaryPanel(BottomPanelMode.APPEARANCE);
                }
            });
        }
        if (mBtnDockInsert != null) {
            mBtnDockInsert.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSecondaryPanel(BottomPanelMode.INSERT);
                }
            });
        }

        // 贴键盘通栏 5 入口
        if (mBtnBarParagraph != null) {
            mBtnBarParagraph.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showParagraphPopup();
                }
            });
        }
        if (mBtnBarTodo != null) {
            mBtnBarTodo.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleCurrentLineTodo();
                }
            });
        }
        if (mBtnBarFormat != null) {
            mBtnBarFormat.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSecondaryPanel(BottomPanelMode.FORMAT);
                }
            });
        }
        if (mBtnBarAppearance != null) {
            mBtnBarAppearance.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSecondaryPanel(BottomPanelMode.APPEARANCE);
                }
            });
        }
        if (mBtnBarInsert != null) {
            mBtnBarInsert.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSecondaryPanel(BottomPanelMode.INSERT);
                }
            });
        }

        // 二级面板关闭按钮
        View btnPanelClose = findViewById(R.id.btn_editor_panel_close);
        if (btnPanelClose != null) {
            btnPanelClose.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeSecondaryPanel(false);
                }
            });
        }

        // 格式面板：段落 + 行内样式 + 列表/对齐/待办
        wireFormatToggle(mBtnFormatHeading, RichTextSpanHelper.TYPE_HEADING);
        wireFormatToggle(mBtnFormatSubheading, RichTextSpanHelper.TYPE_SUBHEADING);
        wireFormatToggle(mBtnFormatH3, RichTextSpanHelper.TYPE_SMALL_HEADING);
        if (mBtnFormatBody != null) {
            mBtnFormatBody.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applyParagraphBody();
                }
            });
        }
        wireFormatToggle(mBtnFormatQuote, RichTextSpanHelper.TYPE_QUOTE);
        wireFormatToggle(mBtnFormatBold, RichTextSpanHelper.TYPE_BOLD);
        wireFormatToggle(mBtnFormatItalic, RichTextSpanHelper.TYPE_ITALIC);
        wireFormatToggle(mBtnFormatUnderline, RichTextSpanHelper.TYPE_UNDERLINE);
        wireFormatToggle(mBtnFormatStrike, RichTextSpanHelper.TYPE_STRIKETHROUGH);
        wireFormatToggle(mBtnFormatHighlight, RichTextSpanHelper.TYPE_HIGHLIGHT);
        if (mBtnFormatClear != null) {
            mBtnFormatClear.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    clearCurrentFormatting();
                }
            });
        }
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
        if (mBtnAlignLeft != null) {
            mBtnAlignLeft.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applyAlignment(null);
                }
            });
        }
        wireFormatToggle(mBtnAlignCenter, RichTextSpanHelper.TYPE_ALIGN_CENTER);
        wireFormatToggle(mBtnAlignRight, RichTextSpanHelper.TYPE_ALIGN_RIGHT);
        if (mBtnTodoToggle != null) {
            mBtnTodoToggle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleCurrentLineTodo();
                }
            });
        }

        // 外观面板：6 色色卡网格 + 3 种信纸底纹
        buildAppearanceColorGrid();
        wirePatternButton(mBtnPatternPlain, PaperPatternHelper.PATTERN_PLAIN);
        wirePatternButton(mBtnPatternLined, PaperPatternHelper.PATTERN_LINED);
        wirePatternButton(mBtnPatternDots, PaperPatternHelper.PATTERN_DOTS);

        // 添加面板：2×2 卡片动作
        View quickDivider = findViewById(R.id.btn_quick_divider);
        if (quickDivider != null) {
            quickDivider.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    insertDividerAtCursor();
                }
            });
        }
        View btnInsertTag = findViewById(R.id.btn_insert_tag);
        if (btnInsertTag != null) {
            btnInsertTag.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeSecondaryPanel(false);
                    showTagDialog();
                }
            });
        }
        View btnInsertNotebook = findViewById(R.id.btn_insert_notebook);
        if (btnInsertNotebook != null) {
            btnInsertNotebook.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeSecondaryPanel(false);
                    showCategoryDialog();
                }
            });
        }
        View quickImage = findViewById(R.id.btn_quick_image);
        if (quickImage != null) {
            quickImage.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeSecondaryPanel(false);
                    shareNoteAsImage();
                }
            });
        }
    }

    /**
     * 绑定正文选区监听、点击交互（待办行首勾选与面板自动收起）及标题/正文 TextWatcher。
     */
    private void wireEditorWatchersAndSelection() {
        if (mText instanceof LinedEditText) {
            ((LinedEditText) mText).setOnSelectionChangedListener(
                    new LinedEditText.OnSelectionChangedListener() {
                        @Override
                        public void onSelectionChanged(int selStart, int selEnd) {
                            if (!mIsTextChanging && !mIsHandlingTodoTextChange
                                    && !mUndoManager.isReplaying()) {
                                if (selStart == selEnd && selStart == mExpectedCursorAfterEdit) {
                                    // 在输入法延迟回调 endBatchEdit() 时保留待输入/禁用样式集合
                                    syncFormatButtonStates(false);
                                } else {
                                    mExpectedCursorAfterEdit = -1;
                                    mPendingTypingStyles.clear();
                                    mDisabledTypingStyles.clear();
                                    dismissParagraphPopup();
                                    syncFormatButtonStates(false);
                                }
                            }
                        }
                    });
        }

        mText.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                if (scrollY != oldScrollY || scrollX != oldScrollX) {
                    dismissParagraphPopup();
                }
            }
        });

        // 点击正文时：格式面板展开态保持面板常驻以实时跟随光标；外观/添加面板则收起并恢复键盘输入
        mText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissParagraphPopup();
                if (mActivePanel == BottomPanelMode.FORMAT) {
                    handleEditorBodyTapForTodo();
                    syncFormatButtonStates(true);
                    return;
                }
                if (mActivePanel != BottomPanelMode.NONE) {
                    closeSecondaryPanel(true);
                }
                handleEditorBodyTapForTodo();
            }
        });

        mText.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus || mActivePanel == BottomPanelMode.FORMAT) {
                    syncFormatButtonStates(true);
                }
            }
        });

        if (mTitleText != null) {
            mTitleText.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    if (hasFocus || mActivePanel == BottomPanelMode.FORMAT) {
                        syncFormatButtonStates(true);
                    }
                }
            });
            mTitleText.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dismissParagraphPopup();
                    if (mActivePanel != BottomPanelMode.NONE) {
                        closeSecondaryPanel(true);
                    }
                }
            });
            mTitleText.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    if (mUndoManager.isReplaying() || mIsHandlingTodoTextChange || !mHasLoadedFromCursor) {
                        return;
                    }
                    if (!EditorUndoManager.hasComposingSpan(s)) {
                        mUndoManager.scheduleTypingCommit(mSnapshotProvider);
                    }
                }
            });
        }

        // 正文 TextWatcher：实时更新字数 + 待输入/替换样式还原 + 标题/待办回车续行 + 撤销防抖提交
        TextWatcher editorWatcher = new TextWatcher() {
            private int mInsertedStart = -1;
            private int mInsertedCount = 0;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                mIsTextChanging = true;
                if (!mIsHandlingTodoTextChange && !mUndoManager.isReplaying()) {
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
                if (!mIsHandlingTodoTextChange && !mUndoManager.isReplaying()) {
                    mInsertedStart = start;
                    mInsertedCount = count;
                }
                updateMetaBar();
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (mIsHandlingTodoTextChange || mUndoManager.isReplaying()) {
                    mIsTextChanging = false;
                    return;
                }
                mIsHandlingTodoTextChange = true;
                boolean isNewline = false;
                try {
                    isNewline = (mInsertedCount == 1 && mInsertedStart >= 0
                            && mInsertedStart < s.length()
                            && s.charAt(mInsertedStart) == '\n');
                    if (isNewline) {
                        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_HEADING);
                        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_SUBHEADING);
                        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_SMALL_HEADING);
                        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_QUOTE);
                        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_ALIGN_CENTER);
                        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_ALIGN_RIGHT);
                        RichTextSpanHelper.stopHeadingAtNewline(s, mInsertedStart);
                        handleTodoAutoContinuationOnNewline(s, mInsertedStart);
                    } else if (mInsertedCount > 0) {
                        Set<String> stylesToApply = new LinkedHashSet<String>();
                        for (String type : mPendingTypingStyles) {
                            if (!RichTextSpanHelper.isBlockSpanType(type)
                                    && !mDisabledTypingStyles.contains(type)) {
                                stylesToApply.add(type);
                            }
                        }
                        for (String type : mPreservedReplaceStyles) {
                            if (!RichTextSpanHelper.isBlockSpanType(type)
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
                        String[] blockTypes = new String[] {
                                RichTextSpanHelper.TYPE_HEADING,
                                RichTextSpanHelper.TYPE_SUBHEADING,
                                RichTextSpanHelper.TYPE_SMALL_HEADING,
                                RichTextSpanHelper.TYPE_QUOTE
                        };
                        for (int i = 0; i < blockTypes.length; i++) {
                            String bt = blockTypes[i];
                            boolean forceBlock = mPendingTypingStyles.contains(bt)
                                    || mPreservedReplaceStyles.contains(bt);
                            RichTextSpanHelper.applyOrExtendBlockStyleOnEditedLine(
                                    s, mInsertedStart, mInsertedCount, bt, forceBlock);
                            mPendingTypingStyles.remove(bt);
                        }
                        String[] alignTypes = new String[] {
                                RichTextSpanHelper.TYPE_ALIGN_CENTER,
                                RichTextSpanHelper.TYPE_ALIGN_RIGHT
                        };
                        for (int i = 0; i < alignTypes.length; i++) {
                            String at = alignTypes[i];
                            boolean forceAlign = mPendingTypingStyles.contains(at)
                                    || mPreservedReplaceStyles.contains(at);
                            RichTextSpanHelper.applyOrExtendAlignmentOnEditedLine(
                                    s, mInsertedStart, mInsertedCount, at, forceAlign);
                            mPendingTypingStyles.remove(at);
                        }
                    }
                    mPreservedReplaceStyles.clear();
                    int safeLen = s.length();
                    int todoRangeStart;
                    int todoRangeEnd;
                    if (isNewline) {
                        todoRangeStart = Math.max(0, Math.min(mInsertedStart - 1, safeLen));
                        int selEndPos = (mText != null) ? Math.max(0, mText.getSelectionEnd()) : mInsertedStart;
                        todoRangeEnd = Math.max(todoRangeStart,
                                Math.min(Math.max(mInsertedStart + 1, selEndPos), safeLen));
                    } else {
                        todoRangeStart = Math.max(0, Math.min(mInsertedStart, safeLen));
                        todoRangeEnd = Math.max(todoRangeStart,
                                Math.min(mInsertedStart + mInsertedCount, safeLen));
                    }
                    TodoHelper.applyTodoCompletedSpans(s, todoRangeStart, todoRangeEnd);
                } finally {
                    mIsHandlingTodoTextChange = false;
                    mIsTextChanging = false;
                }
                recordExpectedCursorAfterEdit();
                syncFormatButtonStates(isNewline);

                if (mHasLoadedFromCursor && !mUndoManager.isReplaying()) {
                    if (isNewline) {
                        mUndoManager.commitImmediate(captureEditorSnapshot());
                    } else if (!EditorUndoManager.hasComposingSpan(s)) {
                        mUndoManager.scheduleTypingCommit(mSnapshotProvider);
                    }
                }
            }
        };
        mText.addTextChangedListener(editorWatcher);
    }

    /**
     * 获取编辑器外观二级面板展示的 6 色可视化色卡配方列表。
     * <p>
     * 独立封装为单一方法，合入主工作区后可直接统一委托给 {@code CardColorHelper.getAllThemes()}。
     *
     * @return 6 套纸张色卡配方列表（3×2 网格顺序）
     */
    protected List<EditorColorSpec> getEditorColorSpecs() {
        List<CardColorHelper.CardTheme> themes = CardColorHelper.getAllThemes();
        List<EditorColorSpec> specs = new ArrayList<EditorColorSpec>(themes.size());
        for (int i = 0; i < themes.size(); i++) {
            CardColorHelper.CardTheme theme = themes.get(i);
            specs.add(new EditorColorSpec(
                    theme.colorValue,
                    theme.fillColor,
                    theme.strokeColor,
                    theme.accentColor,
                    theme.labelResId));
        }
        return specs;
    }

    /**
     * 构建外观二级面板中的 3×2 可视化色卡选择器网格。
     */
    private void buildAppearanceColorGrid() {
        if (mColorGridContainer == null) {
            return;
        }
        mColorGridContainer.removeAllViews();
        mColorCardViews.clear();
        mColorCardSpecs.clear();

        List<EditorColorSpec> specs = getEditorColorSpecs();
        int gapPx = UiInsetsHelper.dpToPx(this, 8f);
        int cardHeightPx = UiInsetsHelper.dpToPx(this, 48f);
        int accentWidthPx = UiInsetsHelper.dpToPx(this, 4f);
        int innerPadPx = UiInsetsHelper.dpToPx(this, 8f);

        LinearLayout currentRow = null;
        for (int i = 0; i < specs.size(); i++) {
            if (i % 3 == 0) {
                currentRow = new LinearLayout(this);
                currentRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                if (i > 0) {
                    rowLp.topMargin = gapPx;
                }
                mColorGridContainer.addView(currentRow, rowLp);
            }

            final EditorColorSpec spec = specs.get(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setClickable(true);
            card.setFocusable(true);
            card.setPadding(innerPadPx, 0, innerPadPx, 0);

            View accentBar = new View(this);
            GradientDrawable accentDrawable = new GradientDrawable();
            accentDrawable.setShape(GradientDrawable.RECTANGLE);
            accentDrawable.setCornerRadius(UiInsetsHelper.dpToPx(this, 2f));
            accentDrawable.setColor(spec.accentColor);
            accentBar.setBackground(accentDrawable);
            LinearLayout.LayoutParams accentLp = new LinearLayout.LayoutParams(
                    accentWidthPx, UiInsetsHelper.dpToPx(this, 24f));
            accentLp.rightMargin = UiInsetsHelper.dpToPx(this, 8f);
            card.addView(accentBar, accentLp);

            TextView label = new TextView(this);
            label.setText(spec.nameResId);
            label.setTextSize(13);
            label.setTextColor(0xFF1A1A1A);
            label.setSingleLine(true);
            card.addView(label, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    setPaperColor(spec.storageColor, true);
                }
            });

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(0, cardHeightPx, 1f);
            if (i % 3 < 2) {
                cardLp.rightMargin = gapPx;
            }
            if (currentRow != null) {
                currentRow.addView(card, cardLp);
            }
            mColorCardViews.add(card);
            mColorCardSpecs.add(spec);
        }
        refreshAppearancePanelState();
    }

    /**
     * 刷新外观面板中 6 张色卡的当前选中边框与 3 个信纸底纹按钮的选中态。
     */
    private void refreshAppearancePanelState() {
        int radiusPx = UiInsetsHelper.dpToPx(this, 10f);
        int normalStrokePx = UiInsetsHelper.dpToPx(this, 1f);
        int selectedStrokePx = Math.max(2, UiInsetsHelper.dpToPx(this, 1.5f));

        int normalizedCurrentColor = CardColorHelper.normalizeColor(mCurrentColor);
        for (int i = 0; i < mColorCardViews.size() && i < mColorCardSpecs.size(); i++) {
            View card = mColorCardViews.get(i);
            EditorColorSpec spec = mColorCardSpecs.get(i);
            boolean selected = (normalizedCurrentColor == spec.storageColor);
            card.setSelected(selected);

            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(radiusPx);
            bg.setColor(spec.fillColor);
            bg.setStroke(selected ? selectedStrokePx : normalStrokePx,
                    selected ? 0xFF1A1A1A : spec.borderColor);
            card.setBackground(bg);
        }

        if (mBtnPatternPlain != null) {
            mBtnPatternPlain.setSelected(mCurrentPaperPattern == PaperPatternHelper.PATTERN_PLAIN);
        }
        if (mBtnPatternLined != null) {
            mBtnPatternLined.setSelected(mCurrentPaperPattern == PaperPatternHelper.PATTERN_LINED);
        }
        if (mBtnPatternDots != null) {
            mBtnPatternDots.setSelected(mCurrentPaperPattern == PaperPatternHelper.PATTERN_DOTS);
        }
    }

    private void wirePatternButton(TextView btn, final int pattern) {
        if (btn == null) {
            return;
        }
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setPaperPattern(pattern, true);
            }
        });
    }

    /**
     * 设置编辑器信纸底纹模式并按需持久化到 {@link PaperPatternHelper}。
     *
     * @param pattern 底纹模式常量（无纹/横线/点阵）
     * @param persist 为 {@code true} 时写入偏好持久化
     */
    public void setPaperPattern(int pattern, boolean persist) {
        mCurrentPaperPattern = PaperPatternHelper.normalizePattern(pattern);
        if (persist) {
            PaperPatternHelper.setPaperPattern(this, mCurrentPaperPattern);
        }
        applyPaperPatternToEditor(mCurrentPaperPattern);
        refreshAppearancePanelState();
    }

    /**
     * 获取当前生效的编辑器信纸底纹模式。
     *
     * @return 底纹模式常量
     */
    public int getCurrentPaperPattern() {
        return mCurrentPaperPattern;
    }

    private void applyPaperPatternToEditor(int pattern) {
        if (mText instanceof LinedEditText) {
            LinedEditText lined = (LinedEditText) mText;
            lined.setPaperPattern(pattern);
            lined.setPaperBackgroundColor(mCurrentColor);
        }
    }

    /**
     * 打开指定的底部二级面板（态 3 独占模式）：收起光标菜单与软键盘，隐藏贴键盘一级条与悬浮胶囊，
     * 使用 {@code wrap_content} 完整展示面板内容绝不裁切。
     *
     * @param mode 目标二级面板模式
     */
    public void openSecondaryPanel(BottomPanelMode mode) {
        if (mCurrentStatus == NotePad.Notes.STATUS_TRASHED || mode == null) {
            return;
        }
        dismissParagraphPopup();
        if (mode == BottomPanelMode.NONE || mode == mActivePanel) {
            closeSecondaryPanel(false);
            return;
        }

        mActivePanel = mode;
        updateEditorSoftInputPolicy();

        if (mSecondaryPanelContainer != null) {
            ViewGroup.LayoutParams lp = mSecondaryPanelContainer.getLayoutParams();
            if (lp != null && lp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                mSecondaryPanelContainer.setLayoutParams(lp);
            }
        }

        setVisibilityIfChanged(mPanelFormat, mode == BottomPanelMode.FORMAT ? View.VISIBLE : View.GONE);
        setVisibilityIfChanged(mPanelAppearance, mode == BottomPanelMode.APPEARANCE ? View.VISIBLE : View.GONE);
        setVisibilityIfChanged(mPanelInsert, mode == BottomPanelMode.INSERT ? View.VISIBLE : View.GONE);
        if (mPanelTitleText != null) {
            if (mode == BottomPanelMode.FORMAT) {
                mPanelTitleText.setText(R.string.editor_panel_title_format);
            } else if (mode == BottomPanelMode.APPEARANCE) {
                mPanelTitleText.setText(R.string.editor_panel_title_appearance);
            } else {
                mPanelTitleText.setText(R.string.editor_panel_title_insert);
            }
        }

        // 先切换至态 3 独占面板并收起软键盘，彻底杜绝键盘条与二级面板叠层
        updateBottomContainerPadding();
        updateBottomChromeVisibility();
        refreshAppearancePanelState();
        syncFormatButtonStates(true);
        hideSoftInput();
    }

    /**
     * 收起当前展开的底部二级面板，可选择是否立即重新唤起软键盘。
     *
     * @param showKeyboard 为 {@code true} 时聚焦正文并尝试唤起软键盘
     */
    public void closeSecondaryPanel(boolean showKeyboard) {
        dismissParagraphPopup();
        if (mActivePanel == BottomPanelMode.NONE && !showKeyboard) {
            updateEditorSoftInputPolicy();
            return;
        }
        mActivePanel = BottomPanelMode.NONE;
        updateEditorSoftInputPolicy();
        updateBottomContainerPadding();
        updateBottomChromeVisibility();
        if (showKeyboard && mCurrentStatus != NotePad.Notes.STATUS_TRASHED && mText != null) {
            mText.requestFocus();
            showSoftInput(mText);
        }
    }

    /**
     * 集中管理正文输入框的聚焦弹键盘策略：
     * 仅在非只读态且底部格式面板展开时关闭自动弹起软键盘，允许点选正文或拖选文字时面板保持打开并实时同步格式；
     * 其他任何模式及退出路径（关闭按钮、返回键、切换面板、页面暂停等）均严格恢复为 {@code true}。
     */
    private void updateEditorSoftInputPolicy() {
        if (mText == null) {
            return;
        }
        boolean suppressImeForFormatPanel = (mActivePanel == BottomPanelMode.FORMAT)
                && (mCurrentStatus != NotePad.Notes.STATUS_TRASHED);
        mText.setShowSoftInputOnFocus(!suppressImeForFormatPanel);
    }

    /**
     * 仅在目标视图可见性发生变化时调用 {@link View#setVisibility(int)}，减少 IME 帧间重复布局与重绘。
     *
     * @param view       目标视图
     * @param visibility 目标可见性常量
     */
    private static void setVisibilityIfChanged(View view, int visibility) {
        if (view != null && view.getVisibility() != visibility) {
            view.setVisibility(visibility);
        }
    }

    /**
     * 获取当前展开的底部二级面板模式。
     *
     * @return 当前面板模式枚举
     */
    public BottomPanelMode getActivePanelMode() {
        return mActivePanel;
    }

    /**
     * 协调底部容器的底部安全区内边距（底部内边距唯一责任源，避免与 {@link UiInsetsHelper} 双重写入）：
     * <ul>
     *   <li>态 3（二级面板）：仅保留基准值与 {@code mNavBarBottomPx}，绝不叠加键盘高度；</li>
     *   <li>态 2（输入态）：保留基准值与 {@code mNavBarBottomPx + mLastImeNetHeightPx}；</li>
     *   <li>态 1（空闲态）：恢复基准值并隐藏容器。</li>
     * </ul>
     */
    private void updateBottomContainerPadding() {
        if (mBottomContainer == null) {
            return;
        }
        int bottomPad;
        if (mActivePanel != BottomPanelMode.NONE) {
            bottomPad = mBaseBottomContainerBottomPadPx + mNavBarBottomPx;
        } else if (mImeVisible) {
            bottomPad = mBaseBottomContainerBottomPadPx + mNavBarBottomPx + mLastImeNetHeightPx;
        } else {
            bottomPad = mBaseBottomContainerBottomPadPx;
        }
        if (mBottomContainer.getPaddingBottom() != bottomPad) {
            mBottomContainer.setPadding(
                    mBottomContainer.getPaddingLeft(),
                    mBottomContainer.getPaddingTop(),
                    mBottomContainer.getPaddingRight(),
                    bottomPad);
        }
    }

    /**
     * 根据系统底部导航栏高度动态更新悬浮圆角胶囊的底部外边距（基于 XML 基准值，绝不累加）。
     */
    private void updateFloatingDockMargin() {
        if (mFloatingDock == null) {
            return;
        }
        ViewGroup.LayoutParams rawLp = mFloatingDock.getLayoutParams();
        if (rawLp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) rawLp;
            int targetBottom = mBaseDockBottomMarginPx + mNavBarBottomPx;
            if (lp.bottomMargin != targetBottom) {
                lp.bottomMargin = targetBottom;
                mFloatingDock.setLayoutParams(lp);
            }
        }
    }

    /**
     * 严格三态互斥控制底部工具栏与面板可见性：
     * <ul>
     *   <li>态 1 空闲态（{@code !mImeVisible && mActivePanel == NONE}）：仅显示悬浮胶囊；</li>
     *   <li>态 2 输入态（{@code mImeVisible && mActivePanel == NONE}）：仅显示贴键盘一级条；</li>
     *   <li>态 3 二级面板态（{@code mActivePanel != NONE}）：仅显示二级面板，一级条与悬浮胶囊全隐藏。</li>
     * </ul>
     */
    private void updateBottomChromeVisibility() {
        boolean isTrashed = (mCurrentStatus == NotePad.Notes.STATUS_TRASHED);
        if (isTrashed) {
            setVisibilityIfChanged(mBottomContainer, View.GONE);
            setVisibilityIfChanged(mEditorQuickBar, View.GONE);
            setVisibilityIfChanged(mEditorQuickDivider, View.GONE);
            setVisibilityIfChanged(mSecondaryPanelContainer, View.GONE);
            setVisibilityIfChanged(mFloatingDock, View.GONE);
            updateTopBarModeVisibility(true, false);
            return;
        }

        boolean panelOpen = (mActivePanel != BottomPanelMode.NONE);
        boolean showQuickBar = mImeVisible && !panelOpen;
        boolean showFloatingDock = !mImeVisible && !panelOpen;

        setVisibilityIfChanged(mBottomContainer, (showQuickBar || panelOpen) ? View.VISIBLE : View.GONE);
        setVisibilityIfChanged(mEditorQuickBar, showQuickBar ? View.VISIBLE : View.GONE);
        setVisibilityIfChanged(mEditorQuickDivider, showQuickBar ? View.VISIBLE : View.GONE);
        setVisibilityIfChanged(mSecondaryPanelContainer, panelOpen ? View.VISIBLE : View.GONE);
        setVisibilityIfChanged(mFloatingDock, showFloatingDock ? View.VISIBLE : View.GONE);

        if (mBtnBarFormat != null && mBtnBarFormat.isSelected()) {
            mBtnBarFormat.setSelected(false);
        }
        if (mBtnBarAppearance != null && mBtnBarAppearance.isSelected()) {
            mBtnBarAppearance.setSelected(false);
        }
        if (mBtnBarInsert != null && mBtnBarInsert.isSelected()) {
            mBtnBarInsert.setSelected(false);
        }
        updateTopBarModeVisibility(false, showQuickBar || panelOpen);
        syncPredictiveBackInterception();
    }

    /**
     * 切换顶栏正常态、编辑聚焦态（显示完成按钮）与回收站只读态（显示恢复/彻底删除）的按钮可见性。
     */
    private void updateTopBarModeVisibility(boolean isTrashed, boolean editingActive) {
        setVisibilityIfChanged(mUndoRedoGroup, isTrashed ? View.GONE : View.VISIBLE);
        setVisibilityIfChanged(mBtnEditorShare, (!isTrashed && !editingActive) ? View.VISIBLE : View.GONE);
        setVisibilityIfChanged(mBtnEditorDone, (!isTrashed && editingActive) ? View.VISIBLE : View.GONE);
        setVisibilityIfChanged(mBtnEditorMore, isTrashed ? View.GONE : View.VISIBLE);
        setVisibilityIfChanged(mBtnEditorRestore, isTrashed ? View.VISIBLE : View.GONE);
        setVisibilityIfChanged(mBtnEditorDeletePermanent, isTrashed ? View.VISIBLE : View.GONE);
    }

    /**
     * 返回当前光标正上方 {@code [ / ]} 快捷菜单是否处于展开显示状态。
     */
    public boolean isParagraphPopupShowing() {
        return mParagraphPopup != null && mParagraphPopup.isShowing();
    }

    /**
     * 获取当前 {@code [ / ]} 快捷菜单内容根视图（供测试校验菜单项与锚点定位）。
     */
    View getParagraphPopupContentView() {
        return (mParagraphPopup != null) ? mParagraphPopup.getContentView() : null;
    }

    /**
     * 在当前正文光标正上方精确弹出 OPPO 便签风格 {@code [ / ]} 斜杠快捷菜单卡片（宽 182dp，最大高 260dp，可滚动）。
     * <p>
     * 顶部空间不足（低于顶栏底边）时自动下翻至光标行正下方；绝不锚定在底部工具条上方，也不打开底部格式面板。
     */
    public void showParagraphPopup() {
        if (mRootView == null || mText == null || mCurrentStatus == NotePad.Notes.STATUS_TRASHED) {
            return;
        }
        if (mParagraphPopup != null && mParagraphPopup.isShowing()) {
            dismissParagraphPopup();
            return;
        }

        int widthPx = getResources().getDimensionPixelSize(R.dimen.editor_slash_popup_width);
        int maxHeightPx = getResources().getDimensionPixelSize(R.dimen.editor_slash_popup_max_height);

        FrameLayout cardRoot = new FrameLayout(this);
        cardRoot.setBackgroundResource(R.drawable.editor_bg_popup);
        cardRoot.setElevation(UiInsetsHelper.dpToPx(this, 8f));
        cardRoot.setClipToOutline(true);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = UiInsetsHelper.dpToPx(this, 6f);
        list.setPadding(pad, pad, pad, pad);

        Editable editable = mText.getText();
        int selStart = Math.max(0, mText.getSelectionStart());
        int selEnd = Math.max(0, mText.getSelectionEnd());
        int start = Math.min(selStart, selEnd);

        boolean h1Active = isBlockStyleActiveInEditor(RichTextSpanHelper.TYPE_HEADING);
        boolean h2Active = isBlockStyleActiveInEditor(RichTextSpanHelper.TYPE_SUBHEADING);
        boolean h3Active = isBlockStyleActiveInEditor(RichTextSpanHelper.TYPE_SMALL_HEADING);
        boolean qtActive = isBlockStyleActiveInEditor(RichTextSpanHelper.TYPE_QUOTE);
        boolean bodyActive = !h1Active && !h2Active && !h3Active && !qtActive;
        boolean isBullet = (editable != null) && TodoHelper.isLineBullet(editable, start);
        boolean isNumbered = (editable != null) && TodoHelper.isLineNumbered(editable, start);
        boolean isTodo = (editable != null) && TodoHelper.isLineTodo(editable, start);
        boolean alignCenter = isBlockStyleActiveInEditor(RichTextSpanHelper.TYPE_ALIGN_CENTER);
        boolean alignRight = isBlockStyleActiveInEditor(RichTextSpanHelper.TYPE_ALIGN_RIGHT);
        boolean alignLeft = !alignCenter && !alignRight;

        list.addView(createSlashMenuRow(
                getString(R.string.slash_badge_h1), 0, getString(R.string.format_heading),
                h1Active, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleRichStyle(RichTextSpanHelper.TYPE_HEADING);
                        dismissParagraphPopup();
                    }
                }));
        list.addView(createSlashMenuRow(
                getString(R.string.slash_badge_h2), 0, getString(R.string.format_subheading),
                h2Active, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleRichStyle(RichTextSpanHelper.TYPE_SUBHEADING);
                        dismissParagraphPopup();
                    }
                }));
        list.addView(createSlashMenuRow(
                getString(R.string.slash_badge_h3), 0, getString(R.string.format_small_heading),
                h3Active, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleRichStyle(RichTextSpanHelper.TYPE_SMALL_HEADING);
                        dismissParagraphPopup();
                    }
                }));
        list.addView(createSlashMenuRow(
                getString(R.string.slash_badge_body), 0, getString(R.string.format_body),
                bodyActive, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        applyParagraphBody();
                        dismissParagraphPopup();
                    }
                }));
        list.addView(createSlashMenuRow(
                getString(R.string.slash_badge_quote), 0, getString(R.string.format_quote),
                qtActive, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleRichStyle(RichTextSpanHelper.TYPE_QUOTE);
                        dismissParagraphPopup();
                    }
                }));
        list.addView(createSlashMenuRow(
                getString(R.string.slash_badge_bullet), 0, getString(R.string.format_bullet),
                isBullet, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleCurrentLineBullet();
                        dismissParagraphPopup();
                    }
                }));
        list.addView(createSlashMenuRow(
                getString(R.string.slash_badge_number), 0, getString(R.string.format_number),
                isNumbered, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleCurrentLineNumbered();
                        dismissParagraphPopup();
                    }
                }));
        list.addView(createSlashMenuRow(
                null, R.drawable.editor_ic_todo_circle, getString(R.string.slash_item_todo),
                isTodo, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleCurrentLineTodo();
                        dismissParagraphPopup();
                    }
                }));
        list.addView(createSlashMenuRow(
                null, R.drawable.editor_ic_align_left, getString(R.string.slash_item_align_left),
                alignLeft, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        applyAlignment(null);
                        dismissParagraphPopup();
                    }
                }));
        list.addView(createSlashMenuRow(
                null, R.drawable.editor_ic_align_center, getString(R.string.slash_item_align_center),
                alignCenter, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        applyAlignment(RichTextSpanHelper.TYPE_ALIGN_CENTER);
                        dismissParagraphPopup();
                    }
                }));
        list.addView(createSlashMenuRow(
                null, R.drawable.editor_ic_align_right, getString(R.string.slash_item_align_right),
                alignRight, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        applyAlignment(RichTextSpanHelper.TYPE_ALIGN_RIGHT);
                        dismissParagraphPopup();
                    }
                }));
        list.addView(createSlashMenuRow(
                null, R.drawable.editor_ic_divider_line, getString(R.string.slash_item_divider),
                false, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        insertDividerAtCursor();
                        dismissParagraphPopup();
                    }
                }));

        scrollView.addView(list, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        cardRoot.addView(scrollView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        cardRoot.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxHeightPx, View.MeasureSpec.AT_MOST));
        int popupHeight = Math.min(maxHeightPx, Math.max(cardRoot.getMeasuredHeight(), UiInsetsHelper.dpToPx(this, 120f)));

        // 基于 mText.getLayout() 精确计算当前光标屏幕坐标
        int[] textLoc = new int[2];
        mText.getLocationInWindow(textLoc);
        Layout layout = mText.getLayout();
        int textLen = (editable != null) ? editable.length() : 0;
        int rawSel = mText.getSelectionStart();
        int offset = Math.max(0, Math.min(rawSel < 0 ? textLen : rawSel, textLen));

        int screenCursorX;
        int screenLineTop;
        int screenLineBottom;
        if (layout != null && layout.getLineCount() > 0) {
            int line = layout.getLineForOffset(offset);
            float cursorX = layout.getPrimaryHorizontal(offset);
            int lineTop = layout.getLineTop(line);
            int lineBottom = layout.getLineBottom(line);
            screenCursorX = Math.round(textLoc[0] + mText.getTotalPaddingLeft() + cursorX - mText.getScrollX());
            screenLineTop = textLoc[1] + mText.getTotalPaddingTop() + lineTop - mText.getScrollY();
            screenLineBottom = textLoc[1] + mText.getTotalPaddingTop() + lineBottom - mText.getScrollY();
        } else {
            screenCursorX = textLoc[0] + mText.getTotalPaddingLeft();
            screenLineTop = textLoc[1] + mText.getTotalPaddingTop();
            screenLineBottom = screenLineTop + Math.max(mText.getLineHeight(), UiInsetsHelper.dpToPx(this, 24f));
        }

        int marginEdgePx = UiInsetsHelper.dpToPx(this, 12f);
        int rootWidth = mRootView.getWidth();
        if (rootWidth <= 0) {
            rootWidth = getResources().getDisplayMetrics().widthPixels;
        }
        int preferredX = screenCursorX - UiInsetsHelper.dpToPx(this, 24f);
        int maxX = Math.max(marginEdgePx, rootWidth - widthPx - marginEdgePx);
        int popupX = Math.max(marginEdgePx, Math.min(preferredX, maxX));

        int minTopY = marginEdgePx;
        if (mEditorTopBar != null && mEditorTopBar.getHeight() > 0) {
            int[] topLoc = new int[2];
            mEditorTopBar.getLocationInWindow(topLoc);
            minTopY = topLoc[1] + mEditorTopBar.getHeight() + UiInsetsHelper.dpToPx(this, 4f);
        }

        int gapPx = UiInsetsHelper.dpToPx(this, 8f);
        int minReadablePx = UiInsetsHelper.dpToPx(this, 148f);
        int maxBottomY = (mRootView.getHeight() > 0)
                ? mRootView.getHeight() - marginEdgePx
                : getResources().getDisplayMetrics().heightPixels - marginEdgePx;
        if (mBottomContainer != null && mBottomContainer.getVisibility() == View.VISIBLE) {
            int[] bottomLoc = new int[2];
            mBottomContainer.getLocationInWindow(bottomLoc);
            if (bottomLoc[1] > minTopY) {
                maxBottomY = bottomLoc[1] - UiInsetsHelper.dpToPx(this, 6f);
            }
        }

        int availableAbove = screenLineTop - gapPx - minTopY;
        int availableBelow = maxBottomY - (screenLineBottom + gapPx);
        int finalHeight;
        int popupY;
        // 优先锚定在光标文字正上方且绝不遮挡光标行；仅在顶部空间不足时下翻至光标行正下方
        if (availableAbove >= minReadablePx || availableAbove >= availableBelow) {
            finalHeight = Math.min(popupHeight, Math.max(UiInsetsHelper.dpToPx(this, 96f), availableAbove));
            popupY = Math.max(minTopY, screenLineTop - gapPx - finalHeight);
        } else {
            finalHeight = Math.min(popupHeight, Math.max(UiInsetsHelper.dpToPx(this, 96f), availableBelow));
            popupY = screenLineBottom + gapPx;
            if (popupY + finalHeight > maxBottomY) {
                popupY = Math.max(minTopY, maxBottomY - finalHeight);
            }
        }

        mParagraphPopup = new PopupWindow(cardRoot, widthPx, finalHeight, false);
        mParagraphPopup.setBackgroundDrawable(new ColorDrawable(0x00000000));
        mParagraphPopup.setOutsideTouchable(true);
        mParagraphPopup.setElevation(UiInsetsHelper.dpToPx(this, 8f));
        mParagraphPopup.showAtLocation(mRootView, Gravity.NO_GRAVITY, popupX, popupY);
    }

    /**
     * 构建光标斜杠快捷菜单单行：左 28dp×24dp 暖浅黄圆角徽标 + 右 14sp 墨字文案，命中当前行态时行底微亮 #F6F6F8。
     */
    private LinearLayout createSlashMenuRow(String badgeText, int badgeIconResId, String labelText,
                                            boolean active, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setMinimumHeight(UiInsetsHelper.dpToPx(this, 40f));
        int hPad = UiInsetsHelper.dpToPx(this, 8f);
        int vPad = UiInsetsHelper.dpToPx(this, 6f);
        row.setPadding(hPad, vPad, hPad, vPad);

        if (active) {
            GradientDrawable activeBg = new GradientDrawable();
            activeBg.setShape(GradientDrawable.RECTANGLE);
            activeBg.setCornerRadius(UiInsetsHelper.dpToPx(this, 8f));
            activeBg.setColor(0xFFF6F6F8);
            row.setBackground(activeBg);
        } else {
            row.setBackgroundResource(R.drawable.editor_bg_top_action);
        }

        FrameLayout badgeBox = new FrameLayout(this);
        badgeBox.setBackgroundResource(R.drawable.editor_bg_slash_badge);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                UiInsetsHelper.dpToPx(this, 28f), UiInsetsHelper.dpToPx(this, 24f));
        badgeLp.setMarginEnd(UiInsetsHelper.dpToPx(this, 10f));

        if (badgeIconResId != 0) {
            ImageView iconView = new ImageView(this);
            iconView.setImageResource(badgeIconResId);
            iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int iconSize = UiInsetsHelper.dpToPx(this, 15f);
            FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(
                    iconSize, iconSize, Gravity.CENTER);
            badgeBox.addView(iconView, iconLp);
        } else {
            TextView badgeTv = new TextView(this);
            badgeTv.setText(badgeText);
            badgeTv.setTextColor(0xFF1A1A1A);
            badgeTv.setTextSize(11.5f);
            badgeTv.setTypeface(null, android.graphics.Typeface.BOLD);
            badgeTv.setGravity(Gravity.CENTER);
            badgeBox.addView(badgeTv, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }
        row.addView(badgeBox, badgeLp);

        TextView label = new TextView(this);
        label.setText(labelText);
        label.setTextColor(0xFF1A1A1A);
        label.setTextSize(14f);
        if (active) {
            label.setTypeface(null, android.graphics.Typeface.BOLD);
        }
        row.addView(label, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(listener);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private void dismissParagraphPopup() {
        if (mParagraphPopup != null) {
            if (mParagraphPopup.isShowing()) {
                mParagraphPopup.dismiss();
            }
            mParagraphPopup = null;
        }
    }

    /**
     * 刷新顶栏上一步（撤销）与下一步（重做）按钮的可用态及透明度。
     */
    private void updateUndoRedoButtons(boolean canUndo, boolean canRedo) {
        if (mBtnEditorUndo != null) {
            mBtnEditorUndo.setEnabled(canUndo);
            mBtnEditorUndo.setAlpha(canUndo ? 1.0f : 0.32f);
        }
        if (mBtnEditorRedo != null) {
            mBtnEditorRedo.setEnabled(canRedo);
            mBtnEditorRedo.setAlpha(canRedo ? 1.0f : 0.32f);
        }
    }

    /**
     * 拍摄当前标题、正文、富文本 {@code style_spans} JSON 及光标选区快照。
     */
    private EditorUndoManager.EditorSnapshot captureEditorSnapshot() {
        String title = (mTitleText != null && mTitleText.getText() != null)
                ? mTitleText.getText().toString() : "";
        String body = (mText != null && mText.getText() != null)
                ? mText.getText().toString() : "";
        String spansJson = (mText != null && mText.getText() != null)
                ? RichTextSpanHelper.serializeSpans(mText.getText()) : "";
        boolean focusOnTitle = (mTitleText != null && mTitleText.hasFocus());
        EditText focused = focusOnTitle ? mTitleText : mText;
        int selStart = (focused != null) ? Math.max(0, focused.getSelectionStart()) : 0;
        int selEnd = (focused != null) ? Math.max(0, focused.getSelectionEnd()) : 0;
        return new EditorUndoManager.EditorSnapshot(
                title, body, spansJson, selStart, selEnd, focusOnTitle);
    }

    /**
     * 执行单步撤销（上一步），还原标题、正文、富文本 Span、待办删除线及选区。
     */
    public void performUndo() {
        if (mCurrentStatus == NotePad.Notes.STATUS_TRASHED) {
            return;
        }
        EditorUndoManager.EditorSnapshot snapshot = mUndoManager.undo();
        if (snapshot != null) {
            applyUndoRedoSnapshot(snapshot);
        }
    }

    /**
     * 执行单步重做（下一步），恢复已撤销的标题、正文、富文本 Span 及选区。
     */
    public void performRedo() {
        if (mCurrentStatus == NotePad.Notes.STATUS_TRASHED) {
            return;
        }
        EditorUndoManager.EditorSnapshot snapshot = mUndoManager.redo();
        if (snapshot != null) {
            applyUndoRedoSnapshot(snapshot);
        }
    }

    /**
     * 静音 {@link TextWatcher} 并回放指定编辑器历史快照。
     */
    private void applyUndoRedoSnapshot(EditorUndoManager.EditorSnapshot snapshot) {
        if (snapshot == null || mText == null) {
            return;
        }
        mUndoManager.setReplaying(true);
        mIsHandlingTodoTextChange = true;
        try {
            resetTypingStyleState();
            if (mTitleText != null) {
                String currentTitle = (mTitleText.getText() != null)
                        ? mTitleText.getText().toString() : "";
                if (!currentTitle.equals(snapshot.title)) {
                    mTitleText.setText(snapshot.title);
                }
            }
            mText.setText(snapshot.body);
            Editable editable = mText.getText();
            if (editable != null) {
                RichTextSpanHelper.applySpans(editable, snapshot.styleSpansJson);
                applyTodoCompletedSpans(editable);
            }
            EditText target = (snapshot.focusOnTitle && mTitleText != null) ? mTitleText : mText;
            int maxLen = (target.getText() != null) ? target.getText().length() : 0;
            int safeStart = Math.max(0, Math.min(snapshot.selStart, maxLen));
            int safeEnd = Math.max(0, Math.min(snapshot.selEnd, maxLen));
            target.requestFocus();
            target.setSelection(safeStart, safeEnd);
        } finally {
            mIsHandlingTodoTextChange = false;
            mUndoManager.setReplaying(false);
        }
        recordExpectedCursorAfterEdit();
        updateMetaBar();
        syncFormatButtonStates();
        updateUndoRedoButtons(mUndoManager.canUndo(), mUndoManager.canRedo());
    }

    /**
     * 在结构化编辑动作前后记录即时撤销节点。
     */
    private void commitUndoCheckpoint() {
        if (mHasLoadedFromCursor && !mUndoManager.isReplaying()) {
            mUndoManager.commitImmediate(captureEditorSnapshot());
        }
    }

    /**
     * 点击顶栏“完成”按钮：收起软键盘与二级面板并立即保存当前修改（保持停留在当前页面）。
     */
    private void handleDoneAction() {
        closeSecondaryPanel(false);
        hideSoftInput();
        if (mCurrentStatus != NotePad.Notes.STATUS_TRASHED && mUri != null) {
            String text = (mText != null && mText.getText() != null) ? mText.getText().toString() : "";
            String title = (mTitleText != null && mTitleText.getText() != null)
                    ? mTitleText.getText().toString().trim() : "";
            if (text.length() > 0 || title.length() > 0 || !mCurrentTags.isEmpty()) {
                mExplicitSave = true;
                updateNote(text, (title.length() > 0) ? title : null);
                if (mState == STATE_INSERT) {
                    mState = STATE_EDIT;
                }
                Toast.makeText(this, R.string.editor_saved_toast, Toast.LENGTH_SHORT).show();
            }
        }
    }

    /**
     * 点击顶栏“更多 ⋮”按钮：弹出 {@link PopupMenu} 复用 {@code R.menu.editor_options_menu} 全量路由。
     */
    private void showMoreOptionsPopup() {
        if (mBtnEditorMore == null) {
            return;
        }
        PopupMenu popup = new PopupMenu(this, mBtnEditorMore);
        getMenuInflater().inflate(R.menu.editor_options_menu, popup.getMenu());
        onPrepareOptionsMenu(popup.getMenu());
        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                return onOptionsItemSelected(item);
            }
        });
        popup.show();
    }

    /**
     * 顶栏返回键与 {@code android.R.id.home} 共用的安全返回与空笔记清理逻辑。
     */
    private void handleNavigateUp() {
        dismissParagraphPopup();
        hideSoftInput();
        if (mCurrentStatus == NotePad.Notes.STATUS_TRASHED) {
            finish();
            return;
        }
        String text = (mText != null && mText.getText() != null) ? mText.getText().toString() : "";
        String title = (mTitleText != null && mTitleText.getText() != null)
                ? mTitleText.getText().toString().trim() : "";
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
    }

    private void hideSoftInput() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            View focus = getCurrentFocus();
            if (focus == null) {
                focus = mRootView;
            }
            if (focus != null) {
                imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            }
        }
    }

    private void showSoftInput(View target) {
        if (target == null) {
            return;
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    /**
     * 在 API 33+ 上根据二级面板展开状态按需动态注册/反注册系统原生 {@link OnBackInvokedCallback}，
     * 面板展开时拦截返回手势优先收起面板，面板收起时交还系统原生预测性返回动画。
     */
    private void syncPredictiveBackInterception() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        boolean shouldIntercept = (mActivePanel != BottomPanelMode.NONE);
        if (shouldIntercept && !mBackCallbackRegistered) {
            if (mBackInvokedCallback == null) {
                mBackInvokedCallback = new OnBackInvokedCallback() {
                    @Override
                    public void onBackInvoked() {
                        if (mParagraphPopup != null && mParagraphPopup.isShowing()) {
                            dismissParagraphPopup();
                        } else if (mActivePanel != BottomPanelMode.NONE) {
                            closeSecondaryPanel(false);
                        }
                    }
                };
            }
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    (OnBackInvokedCallback) mBackInvokedCallback);
            mBackCallbackRegistered = true;
        } else if (!shouldIntercept && mBackCallbackRegistered && mBackInvokedCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (OnBackInvokedCallback) mBackInvokedCallback);
            mBackCallbackRegistered = false;
        }
    }

    /**
     * API 23–32 返回键兜底：优先收起气泡菜单或底部二级面板，再执行常规退出流程。
     * （API 33+ 已由 {@link #syncPredictiveBackInterception()} 通过原生 OnBackInvokedDispatcher 接管。）
     */
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (mParagraphPopup != null && mParagraphPopup.isShowing()) {
            dismissParagraphPopup();
            return;
        }
        if (mActivePanel != BottomPanelMode.NONE) {
            closeSecondaryPanel(false);
            return;
        }
        super.onBackPressed();
    }

    /**
     * 切换当前光标所在行的待办勾选前缀（{@code ☐ <-> ☑}），若无前缀则自动补全未完成前缀。
     */
    public void toggleCurrentLineTodo() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        ensureBodyFocusedForFormatting();
        commitUndoCheckpoint();
        mIsHandlingTodoTextChange = true;
        try {
            TodoHelper.toggleCurrentLineTodo(mText);
        } finally {
            mIsHandlingTodoTextChange = false;
        }
        recordExpectedCursorAfterEdit();
        updateMetaBar();
        syncFormatButtonStates(true);
        commitUndoCheckpoint();
    }

    /**
     * 检查用户点击正文时是否点中行首 {@code ☐} 或 {@code ☑} 复选框字符，若是则切换其完成状态。
     */
    private void handleEditorBodyTapForTodo() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        EditorUndoManager.EditorSnapshot beforeTap = mHasLoadedFromCursor ? captureEditorSnapshot() : null;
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
            if (beforeTap != null) {
                mUndoManager.commitImmediate(beforeTap);
            }
            recordExpectedCursorAfterEdit();
            syncFormatButtonStates();
            commitUndoCheckpoint();
        }
    }

    /**
     * 在用户输入换行符时触发待办清单与列表前缀的智能回车续行。
     *
     * @param s          正文可编辑文本对象
     * @param newlinePos 刚插入的换行符下标
     */
    private void handleTodoAutoContinuationOnNewline(Editable s, int newlinePos) {
        TodoHelper.handleTodoAutoContinuationOnNewline(mText, s, newlinePos);
    }

    /**
     * 为所有已勾选完成（{@code ☑}）的待办行应用删除线与置灰前景色 Span。
     *
     * @param editable 正文可编辑文本对象
     */
    void applyTodoCompletedSpans(Editable editable) {
        TodoHelper.applyTodoCompletedSpans(editable);
    }

    /**
     * 为富文本格式切换按钮绑定点击回调。
     *
     * @param button    格式工具栏按钮视图
     * @param styleType 对应的样式类型常量（来自 {@link RichTextSpanHelper}）
     */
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
     * 切换所见即所得富文本样式（H1、H2、粗体、斜体、下划线、删除线或高亮）。
     * <p>
     * 存在选区时对选中文本生效；折叠光标时更新后续输入待应用/禁用的样式集合；
     * H1 与 H2 严格互斥。
     *
     * @param type 样式类型常量（如 {@link RichTextSpanHelper#TYPE_BOLD}）
     */
    /**
     * 当焦点停留在标题输入框而用户点击正文格式/列表动作时，自动将焦点切回正文输入框以应用格式。
     */
    private void ensureBodyFocusedForFormatting() {
        if (mText != null && mTitleText != null && mTitleText.hasFocus()) {
            mText.requestFocus();
        }
    }

    public void toggleRichStyle(String type) {
        if (mText == null || mText.getText() == null || type == null) {
            return;
        }
        ensureBodyFocusedForFormatting();
        Editable editable = mText.getText();
        int selStart = Math.max(0, mText.getSelectionStart());
        int selEnd = Math.max(0, mText.getSelectionEnd());
        int start = Math.min(selStart, selEnd);
        int end = Math.max(selStart, selEnd);

        commitUndoCheckpoint();

        if (RichTextSpanHelper.isBlockStyleType(type)) {
            String[] blockTypes = new String[] {
                    RichTextSpanHelper.TYPE_HEADING,
                    RichTextSpanHelper.TYPE_SUBHEADING,
                    RichTextSpanHelper.TYPE_SMALL_HEADING,
                    RichTextSpanHelper.TYPE_QUOTE
            };
            if (RichTextSpanHelper.isLineEmptyForSelection(editable, start, end)) {
                boolean alreadyPending = mPendingTypingStyles.contains(type);
                for (int i = 0; i < blockTypes.length; i++) {
                    mPendingTypingStyles.remove(blockTypes[i]);
                }
                if (!alreadyPending) {
                    mPendingTypingStyles.add(type);
                }
            } else {
                for (int i = 0; i < blockTypes.length; i++) {
                    mPendingTypingStyles.remove(blockTypes[i]);
                }
                RichTextSpanHelper.toggleBlockStyle(editable, start, end, type);
            }
        } else if (RichTextSpanHelper.isAlignmentType(type)) {
            String opposite = RichTextSpanHelper.TYPE_ALIGN_CENTER.equals(type)
                    ? RichTextSpanHelper.TYPE_ALIGN_RIGHT
                    : RichTextSpanHelper.TYPE_ALIGN_CENTER;
            if (RichTextSpanHelper.isLineEmptyForSelection(editable, start, end)) {
                mPendingTypingStyles.remove(opposite);
                if (mPendingTypingStyles.contains(type)) {
                    mPendingTypingStyles.remove(type);
                } else {
                    mPendingTypingStyles.add(type);
                }
            } else {
                mPendingTypingStyles.remove(type);
                mPendingTypingStyles.remove(opposite);
                RichTextSpanHelper.toggleAlignStyle(editable, start, end, type);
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
        mText.invalidate();
        syncFormatButtonStates(true);
        commitUndoCheckpoint();
    }

    /**
     * 设置当前行或选区涉及段落的对齐方式（{@code null} 为左对齐，清除 {@code AC}/{@code AR}；
     * {@code AC} 为居中；{@code AR} 为右对齐）。
     *
     * @param alignType 对齐样式常量或 {@code null}
     */
    public void applyAlignment(String alignType) {
        if (mText == null || mText.getText() == null) {
            return;
        }
        ensureBodyFocusedForFormatting();
        if (alignType == null || alignType.length() == 0) {
            commitUndoCheckpoint();
            Editable editable = mText.getText();
            int selStart = Math.max(0, mText.getSelectionStart());
            int selEnd = Math.max(0, mText.getSelectionEnd());
            mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_ALIGN_CENTER);
            mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_ALIGN_RIGHT);
            RichTextSpanHelper.clearAlignmentOnLines(editable, selStart, selEnd);
            mText.invalidate();
            syncFormatButtonStates(true);
            commitUndoCheckpoint();
        } else {
            toggleRichStyle(alignType);
        }
    }

    /**
     * 将当前行或选区涉及的段落还原为普通正文（清除 H1 / H2 / H3 / QT 块级段落样式）。
     */
    public void applyParagraphBody() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        ensureBodyFocusedForFormatting();
        commitUndoCheckpoint();
        Editable editable = mText.getText();
        int selStart = Math.max(0, mText.getSelectionStart());
        int selEnd = Math.max(0, mText.getSelectionEnd());
        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_HEADING);
        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_SUBHEADING);
        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_SMALL_HEADING);
        mPendingTypingStyles.remove(RichTextSpanHelper.TYPE_QUOTE);
        RichTextSpanHelper.clearHeadingOnLines(editable, selStart, selEnd);
        mText.invalidate();
        syncFormatButtonStates(true);
        commitUndoCheckpoint();
    }

    /**
     * 清除当前选区或光标所在行的全部富文本格式，并重置后续输入待应用样式。
     */
    public void clearCurrentFormatting() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        ensureBodyFocusedForFormatting();
        commitUndoCheckpoint();
        Editable editable = mText.getText();
        int selStart = Math.max(0, mText.getSelectionStart());
        int selEnd = Math.max(0, mText.getSelectionEnd());
        RichTextSpanHelper.clearFormattingInSelectionOrLine(editable, selStart, selEnd);
        mPendingTypingStyles.clear();
        if (selStart == selEnd) {
            mDisabledTypingStyles.add(RichTextSpanHelper.TYPE_BOLD);
            mDisabledTypingStyles.add(RichTextSpanHelper.TYPE_ITALIC);
            mDisabledTypingStyles.add(RichTextSpanHelper.TYPE_UNDERLINE);
            mDisabledTypingStyles.add(RichTextSpanHelper.TYPE_STRIKETHROUGH);
            mDisabledTypingStyles.add(RichTextSpanHelper.TYPE_HIGHLIGHT);
        } else {
            mDisabledTypingStyles.clear();
        }
        mText.invalidate();
        syncFormatButtonStates(true);
        commitUndoCheckpoint();
    }

    private boolean isBlockStyleActiveInEditor(String styleType) {
        if (mText == null || mText.getText() == null) {
            return false;
        }
        int selStart = Math.max(0, mText.getSelectionStart());
        int selEnd = Math.max(0, mText.getSelectionEnd());
        return mPendingTypingStyles.contains(styleType)
                || RichTextSpanHelper.isBlockStyleOnLine(mText.getText(), selStart, selEnd, styleType);
    }

    /**
     * 记录文本编辑结束后的折叠光标位置，用于在输入法延迟回调 {@code onSelectionChanged} 时保留待输入样式。
     */
    private void recordExpectedCursorAfterEdit() {
        if (mText == null) {
            mExpectedCursorAfterEdit = -1;
            return;
        }
        int curStart = mText.getSelectionStart();
        int curEnd = mText.getSelectionEnd();
        mExpectedCursorAfterEdit = (curStart >= 0 && curStart == curEnd) ? curStart : -1;
    }

    /**
     * 清空所有待输入与禁用样式缓存，通常在重新加载正文、回放快照或删除笔记时调用。
     */
    private void resetTypingStyleState() {
        mPendingTypingStyles.clear();
        mDisabledTypingStyles.clear();
        mPreservedReplaceStyles.clear();
        mExpectedCursorAfterEdit = -1;
    }

    /**
     * 同步格式面板、贴键盘通栏与悬浮胶囊中全部格式/对齐/列表/待办按钮的选中状态。
     */
    private void syncFormatButtonStates() {
        syncFormatButtonStates(true);
    }

    /**
     * 同步格式按钮选中态，并针对热路径做按需裁剪：
     * <ul>
     *   <li>若标题框 {@link #mTitleText} 持有焦点，立即将全部正文格式/列表/对齐按钮复位为未选中；</li>
     *   <li>当格式面板未展开且非显式格式动作（{@code forceHiddenFormatPanel == false}）时，
     *       跳过 11 个隐藏富文本按钮的 {@code getSpans} 扫描，仅做 O(单行) 的列表/待办与可见快捷条同步；</li>
     *   <li>展开格式面板时或在格式面板打开期间移动光标，全量同步所有格式/段落/列表/对齐按钮。</li>
     * </ul>
     *
     * @param forceHiddenFormatPanel 为 {@code true} 时即使格式面板未展开也强制刷新全部按钮
     */
    private void syncFormatButtonStates(boolean forceHiddenFormatPanel) {
        if (mText == null || mText.getText() == null) {
            return;
        }
        if (mTitleText != null && mTitleText.hasFocus()) {
            resetAllFormatButtonSelections();
            return;
        }

        Editable editable = mText.getText();
        int selStart = Math.max(0, mText.getSelectionStart());
        int selEnd = Math.max(0, mText.getSelectionEnd());
        int start = Math.min(selStart, selEnd);
        int end = Math.max(selStart, selEnd);

        boolean formatPanelOpen = (mActivePanel == BottomPanelMode.FORMAT);
        if (!formatPanelOpen && !forceHiddenFormatPanel) {
            // 格式面板隐藏时的热路径：仅同步可见的一级条/悬浮胶囊与轻量 O(1行) 列表前缀状态
            if (mImeVisible && mBtnBarParagraph != null) {
                boolean anyBlock = isStyleActiveForButton(editable, start, end, RichTextSpanHelper.TYPE_HEADING)
                        || isStyleActiveForButton(editable, start, end, RichTextSpanHelper.TYPE_SUBHEADING)
                        || isStyleActiveForButton(editable, start, end, RichTextSpanHelper.TYPE_SMALL_HEADING)
                        || isStyleActiveForButton(editable, start, end, RichTextSpanHelper.TYPE_QUOTE);
                setSelectedIfChanged(mBtnBarParagraph, anyBlock);
            }
            syncListAndTodoButtonStates(editable, start, end);
            return;
        }

        syncSingleFormatButton(mBtnFormatHeading, editable, start, end, RichTextSpanHelper.TYPE_HEADING);
        syncSingleFormatButton(mBtnFormatSubheading, editable, start, end, RichTextSpanHelper.TYPE_SUBHEADING);
        syncSingleFormatButton(mBtnFormatH3, editable, start, end, RichTextSpanHelper.TYPE_SMALL_HEADING);
        syncSingleFormatButton(mBtnFormatQuote, editable, start, end, RichTextSpanHelper.TYPE_QUOTE);
        syncSingleFormatButton(mBtnFormatBold, editable, start, end, RichTextSpanHelper.TYPE_BOLD);
        syncSingleFormatButton(mBtnFormatItalic, editable, start, end, RichTextSpanHelper.TYPE_ITALIC);
        syncSingleFormatButton(mBtnFormatUnderline, editable, start, end, RichTextSpanHelper.TYPE_UNDERLINE);
        syncSingleFormatButton(mBtnFormatStrike, editable, start, end, RichTextSpanHelper.TYPE_STRIKETHROUGH);
        syncSingleFormatButton(mBtnFormatHighlight, editable, start, end, RichTextSpanHelper.TYPE_HIGHLIGHT);
        syncSingleFormatButton(mBtnAlignCenter, editable, start, end, RichTextSpanHelper.TYPE_ALIGN_CENTER);
        syncSingleFormatButton(mBtnAlignRight, editable, start, end, RichTextSpanHelper.TYPE_ALIGN_RIGHT);

        boolean h1Active = (mBtnFormatHeading != null && mBtnFormatHeading.isSelected());
        boolean h2Active = (mBtnFormatSubheading != null && mBtnFormatSubheading.isSelected());
        boolean h3Active = (mBtnFormatH3 != null && mBtnFormatH3.isSelected());
        boolean qtActive = (mBtnFormatQuote != null && mBtnFormatQuote.isSelected());
        setSelectedIfChanged(mBtnFormatBody, !h1Active && !h2Active && !h3Active && !qtActive);
        setSelectedIfChanged(mBtnBarParagraph, h1Active || h2Active || h3Active || qtActive);

        boolean alignCenter = (mBtnAlignCenter != null && mBtnAlignCenter.isSelected());
        boolean alignRight = (mBtnAlignRight != null && mBtnAlignRight.isSelected());
        setSelectedIfChanged(mBtnAlignLeft, !alignCenter && !alignRight);

        syncListAndTodoButtonStates(editable, start, end);
    }

    /**
     * 同步列表与待办按钮（支持跨多行选区检测所有非空行是否均为同一列表类型）。
     */
    private void syncListAndTodoButtonStates(Editable editable, int start, int end) {
        boolean isBullet = TodoHelper.isLineBullet(editable, start, end);
        boolean isNumbered = TodoHelper.isLineNumbered(editable, start, end);
        boolean isTodo = TodoHelper.isLineTodo(editable, start, end);

        setSelectedIfChanged(mBtnFormatBullet, isBullet);
        setSelectedIfChanged(mBtnFormatNumber, isNumbered);
        setSelectedIfChanged(mBtnTodoToggle, isTodo);
        setSelectedIfChanged(mBtnBarTodo, isTodo);
        setSelectedIfChanged(mBtnDockTodo, isTodo);
    }

    /**
     * 将全部格式、段落、列表、对齐与待办按钮统一复位为未选中态（标题输入框聚焦时隔离正文选区状态）。
     */
    private void resetAllFormatButtonSelections() {
        setSelectedIfChanged(mBtnFormatHeading, false);
        setSelectedIfChanged(mBtnFormatSubheading, false);
        setSelectedIfChanged(mBtnFormatH3, false);
        setSelectedIfChanged(mBtnFormatBody, false);
        setSelectedIfChanged(mBtnFormatQuote, false);
        setSelectedIfChanged(mBtnFormatBold, false);
        setSelectedIfChanged(mBtnFormatItalic, false);
        setSelectedIfChanged(mBtnFormatUnderline, false);
        setSelectedIfChanged(mBtnFormatStrike, false);
        setSelectedIfChanged(mBtnFormatHighlight, false);
        setSelectedIfChanged(mBtnFormatBullet, false);
        setSelectedIfChanged(mBtnFormatNumber, false);
        setSelectedIfChanged(mBtnAlignLeft, false);
        setSelectedIfChanged(mBtnAlignCenter, false);
        setSelectedIfChanged(mBtnAlignRight, false);
        setSelectedIfChanged(mBtnTodoToggle, false);
        setSelectedIfChanged(mBtnBarParagraph, false);
        setSelectedIfChanged(mBtnBarTodo, false);
        setSelectedIfChanged(mBtnDockTodo, false);
    }

    /**
     * 判断指定样式类型在当前选区或折叠光标处是否处于激活态。
     */
    private boolean isStyleActiveForButton(Editable editable, int start, int end, String type) {
        if (start == end && mDisabledTypingStyles.contains(type)) {
            return false;
        }
        return mPendingTypingStyles.contains(type)
                || RichTextSpanHelper.isStyleActive(editable, start, end, type);
    }

    /**
     * 仅在目标视图选中状态发生变化时调用 {@link View#setSelected(boolean)}。
     */
    private static void setSelectedIfChanged(View view, boolean selected) {
        if (view != null && view.isSelected() != selected) {
            view.setSelected(selected);
        }
    }

    /**
     * 刷新单个格式按钮的选中高亮态。
     */
    private void syncSingleFormatButton(TextView btn, Editable editable,
                                        int start, int end, String type) {
        if (btn == null) {
            return;
        }
        boolean active = isStyleActiveForButton(editable, start, end, type);
        setSelectedIfChanged(btn, active);
    }

    /**
     * 切换当前光标所在行的无序列表前缀（{@code • }）。
     */
    public void toggleCurrentLineBullet() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        ensureBodyFocusedForFormatting();
        commitUndoCheckpoint();
        mIsHandlingTodoTextChange = true;
        try {
            TodoHelper.toggleCurrentLineBullet(mText);
        } finally {
            mIsHandlingTodoTextChange = false;
        }
        recordExpectedCursorAfterEdit();
        updateMetaBar();
        syncFormatButtonStates(true);
        commitUndoCheckpoint();
    }

    /**
     * 切换当前光标所在行的有序列表前缀（{@code 1. }）。
     */
    public void toggleCurrentLineNumbered() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        ensureBodyFocusedForFormatting();
        commitUndoCheckpoint();
        mIsHandlingTodoTextChange = true;
        try {
            TodoHelper.toggleCurrentLineNumbered(mText);
        } finally {
            mIsHandlingTodoTextChange = false;
        }
        recordExpectedCursorAfterEdit();
        updateMetaBar();
        syncFormatButtonStates(true);
        commitUndoCheckpoint();
    }

    /**
     * 在当前光标或选区位置插入一条文本分割线并移动光标至末尾。
     */
    private void insertDividerAtCursor() {
        if (mText == null || mText.getText() == null) {
            return;
        }
        commitUndoCheckpoint();
        int selStart = Math.max(0, mText.getSelectionStart());
        int selEnd = Math.max(0, mText.getSelectionEnd());
        int start = Math.min(selStart, selEnd);
        int end = Math.max(selStart, selEnd);
        String divStr = "\n──────────\n";
        mIsHandlingTodoTextChange = true;
        try {
            mText.getText().replace(start, end, divStr);
            mText.setSelection(start + divStr.length());
        } finally {
            mIsHandlingTodoTextChange = false;
        }
        recordExpectedCursorAfterEdit();
        updateMetaBar();
        syncFormatButtonStates();
        commitUndoCheckpoint();
    }

    /**
     * 将当前笔记渲染为杂志级长图并调起系统分享；若渲染失败则自动回退为纯文本分享。
     */
    private void shareNoteAsImage() {
        if (mUri == null) {
            return;
        }
        long noteId = 1L;
        try {
            noteId = ContentUris.parseId(mUri);
        } catch (Exception ignored) {
        }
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
     * 刷新编辑器元数据栏中的最后修改时间与当前字数统计（缓存分钟桶与字数，无变化时跳过 {@code setText}）。
     */
    private void updateMetaBar() {
        if (mMetaText == null) {
            return;
        }
        long time = (mLastModifiedTime > 0) ? mLastModifiedTime : System.currentTimeMillis();
        long minuteBucket = time / 60000L;
        int charCount = (mText != null && mText.getText() != null) ? mText.getText().length() : 0;
        if (charCount == mLastMetaCharCount && minuteBucket == mLastMetaMinuteBucket
                && mLastMetaDateStr != null) {
            return;
        }
        if (minuteBucket != mLastMetaMinuteBucket || mLastMetaDateStr == null) {
            mLastMetaMinuteBucket = minuteBucket;
            mLastMetaDateStr = mMetaDateFormat.format(new Date(time));
        }
        mLastMetaCharCount = charCount;
        String format = (mMetaFormatString != null) ? mMetaFormatString : getString(R.string.note_meta_format);
        mMetaText.setText(String.format(format, mLastMetaDateStr, charCount));
    }

    /**
     * 根据当前所属分类刷新元数据行分类胶囊显示文本。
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
     * 刷新元数据行右侧置顶图钉图标状态。
     */
    private void updatePinButtonUi() {
        if (mBtnEditorPin == null) {
            return;
        }
        boolean pinned = (mCurrentPinned != 0);
        mBtnEditorPin.setSelected(pinned);
        mBtnEditorPin.setImageResource(pinned ? R.drawable.editor_ic_pin_active : R.drawable.editor_ic_pin);
    }

    /**
     * 在标题上方标签栏渲染极轻扁平无框的 {@code #标签 ×} 与“# 添加标签”触发按钮。
     */
    private void renderTagBar() {
        if (mEditorTagBar == null) {
            return;
        }
        mEditorTagBar.removeAllViews();
        int hPad = UiInsetsHelper.dpToPx(this, 8f);
        int heightPx = getResources().getDimensionPixelSize(R.dimen.touch_target_min);
        int rightMargin = UiInsetsHelper.dpToPx(this, 6f);
        boolean isTrashed = (mCurrentStatus == NotePad.Notes.STATUS_TRASHED);

        for (final String tag : mCurrentTags) {
            TextView pill = new TextView(this);
            pill.setText(String.format(getString(R.string.editor_tag_pill_format), tag));
            pill.setBackgroundResource(R.drawable.editor_bg_tag_flat);
            pill.setTextColor(0xFF555B66);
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
     * 弹出标签编辑弹窗，支持逗号分隔输入新标签或勾选已有标签。
     */
    void showTagDialog() {
        final List<String> existingTags = TagHelper.queryDistinctTags(getContentResolver());

        LinearLayout dialogView = new LinearLayout(this);
        dialogView.setOrientation(LinearLayout.VERTICAL);
        int pHorizontal = UiInsetsHelper.dpToPx(this, 20f);
        int pVertical = UiInsetsHelper.dpToPx(this, 12f);
        dialogView.setPadding(pHorizontal, pVertical, pHorizontal, pVertical);

        final EditText input = PaperDialogHelper.createPaperEditText(
                this, getString(R.string.dialog_tags_hint), null);
        dialogView.addView(input);

        final List<CheckBox> checkBoxes = new ArrayList<CheckBox>();
        if (!existingTags.isEmpty()) {
            TextView label = new TextView(this);
            label.setText(R.string.dialog_tags_existing);
            label.setTextSize(12);
            label.setTextColor(0xFF666B75);
            LinearLayout.LayoutParams lpLabel = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lpLabel.topMargin = UiInsetsHelper.dpToPx(this, 12f);
            lpLabel.bottomMargin = UiInsetsHelper.dpToPx(this, 6f);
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
                cb.setMinHeight(UiInsetsHelper.dpToPx(this, 44f));
                listLayout.addView(cb);
                checkBoxes.add(cb);
            }
            scroll.addView(listLayout);
            int maxListHeight = Math.min(
                    UiInsetsHelper.dpToPx(this, 180f),
                    Math.max(UiInsetsHelper.dpToPx(this, 100f),
                            UiInsetsHelper.getSafeViewportHeightPx(this) / 3));
            LinearLayout.LayoutParams lpScroll = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (existingTags.size() > 5) ? maxListHeight : LinearLayout.LayoutParams.WRAP_CONTENT);
            dialogView.addView(scroll, lpScroll);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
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
                .create();
        dialog.show();
        PaperDialogHelper.applyPaperStyle(dialog, this, false);
    }

    /**
     * 立即保存当前笔记的正文、标题、分类、标签与富文本样式 Span，防止切换元数据后丢失。
     */
    private void saveCurrentMetadata() {
        if (mUri != null) {
            String text = (mText != null && mText.getText() != null) ? mText.getText().toString() : "";
            String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : null;
            updateNote(text, (title != null && title.length() > 0) ? title : null);
        }
    }

    /**
     * 设置当前笔记的纸张背景色，联动刷新根背景、顶栏、浅色状态栏与信纸底纹颜色，
     * 并可选择同步写入数据库与 SharedPreferences。
     *
     * @param color   纸张 ARGB 色值常量
     * @param persist 为 {@code true} 时立即持久化到偏好设置与 ContentProvider
     */
    public void setPaperColor(int color, boolean persist) {
        mCurrentColor = color;
        int surfaceFillColor = CardColorHelper.getFillColor(color);
        if (mRootView != null) {
            mRootView.setBackgroundColor(surfaceFillColor);
        }
        if (mEditorTopBar != null) {
            mEditorTopBar.setBackgroundColor(surfaceFillColor);
        }
        UiInsetsHelper.configureLightSystemBars(this, surfaceFillColor);
        if (mText instanceof LinedEditText) {
            ((LinedEditText) mText).setPaperBackgroundColor(color);
        }
        refreshAppearancePanelState();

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
     * 获取当前笔记正在使用的纸张背景色值。
     *
     * @return ARGB 颜色整数值
     */
    public int getCurrentColor() {
        return mCurrentColor;
    }

    /**
     * 切换当前笔记的置顶状态并立即更新数据库、图钉图标与选项菜单。
     */
    public void togglePinState() {
        mCurrentPinned = (mCurrentPinned == 0) ? 1 : 0;
        if (mUri != null) {
            ContentValues values = new ContentValues();
            values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, mCurrentPinned);
            getContentResolver().update(mUri, values, null, null);
        }
        updatePinButtonUi();
        Toast.makeText(this,
                (mCurrentPinned != 0) ? R.string.note_pinned : R.string.note_unpinned,
                Toast.LENGTH_SHORT).show();
        invalidateOptionsMenu();
    }

    /**
     * 弹出分享方式选择弹窗，支持纯文本、长图或复制文本。
     */
    void shareCurrentNote() {
        String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : "";
        String text = (mText != null) ? mText.getText().toString() : "";
        long noteId = 1L;
        if (mUri != null) {
            try {
                noteId = ContentUris.parseId(mUri);
            } catch (Exception ignored) {
            }
        }
        NoteShareHelper.showShareDialog(this, noteId, title, text, mCurrentCategory, mCurrentColor, mLastModifiedTime);
    }

    /**
     * 在“活跃”与“已归档”之间切换当前笔记状态（归档时自动取消置顶）。
     */
    private void toggleArchiveState() {
        if (mCurrentStatus == NotePad.Notes.STATUS_ARCHIVED) {
            mCurrentStatus = NotePad.Notes.STATUS_ACTIVE;
            Toast.makeText(this, R.string.note_unarchived, Toast.LENGTH_SHORT).show();
        } else {
            mCurrentStatus = NotePad.Notes.STATUS_ARCHIVED;
            mCurrentPinned = 0;
            updatePinButtonUi();
            Toast.makeText(this, R.string.note_archived, Toast.LENGTH_SHORT).show();
        }
        String text = (mText != null) ? mText.getText().toString() : "";
        String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : null;
        updateNote(text, title);
        invalidateOptionsMenu();
    }

    /**
     * 页面进入前台时刷新数据库游标并同步笔记内容、分类、标签、撤销基线与界面状态。
     */
    @Override
    protected void onResume() {
        super.onResume();

        if (reloadNoteCursor() && mCursor.moveToFirst()) {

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
                mUndoManager.setReplaying(true);
                mIsHandlingTodoTextChange = true;
                try {
                    String defaultUntitled = Resources.getSystem().getString(android.R.string.untitled);
                    if (mState == STATE_INSERT && (title == null || title.equals(defaultUntitled))) {
                        mTitleText.setText("");
                    } else if (title != null) {
                        mTitleText.setText(title);
                        mTitleText.setSelection(mTitleText.getText().length());
                    }

                    mText.setTextKeepState(note);
                    RichTextSpanHelper.applySpans(mText.getText(), styleSpansJson);
                    applyTodoCompletedSpans(mText.getText());
                } finally {
                    mIsHandlingTodoTextChange = false;
                    mUndoManager.setReplaying(false);
                }
                resetTypingStyleState();

                mCurrentTags = TagHelper.parseTags(tagsCsv);
                mHasLoadedFromCursor = true;
                mUndoManager.reset(captureEditorSnapshot());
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

            mCurrentPaperPattern = PaperPatternHelper.getPaperPattern(this);
            applyPaperPatternToEditor(mCurrentPaperPattern);
            refreshAppearancePanelState();

            updateCategoryChip();
            updatePinButtonUi();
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

    /**
     * 若当前笔记位于“最近删除”中，则将标题、正文、顶栏与全部底部工具栏/面板切换为只读浏览态。
     */
    private void applyReadOnlyForTrashedNote() {
        boolean isTrashed = (mCurrentStatus == NotePad.Notes.STATUS_TRASHED);
        if (isTrashed) {
            mActivePanel = BottomPanelMode.NONE;
            dismissParagraphPopup();
        }
        updateEditorSoftInputPolicy();
        if (mMetaDivider != null) {
            mMetaDivider.setVisibility(isTrashed ? View.GONE : View.VISIBLE);
        }
        if (mCategoryChip != null) {
            mCategoryChip.setVisibility(isTrashed ? View.GONE : View.VISIBLE);
        }
        if (mBtnEditorPin != null) {
            mBtnEditorPin.setVisibility(isTrashed ? View.GONE : View.VISIBLE);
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
        updateBottomChromeVisibility();
    }

    /**
     * 在 Activity 可能被销毁前保存原始快照状态，支持“撤销更改”回滚。
     *
     * @param outState 用于存放瞬态状态的 Bundle
     */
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

    /**
     * 页面失去焦点或退出时自动持久化笔记内容；若新建笔记全程留空且未显式点保存则自动清理记录。
     */
    @Override
    protected void onPause() {
        super.onPause();
        dismissParagraphPopup();
        // 退出或切换至后台时务必恢复系统默认聚焦弹键盘策略，避免状态泄漏
        if (mText != null) {
            mText.setShowSoftInputOnFocus(true);
        }
        if (mHasLoadedFromCursor && mCurrentStatus != NotePad.Notes.STATUS_TRASHED) {
            mUndoManager.flushPendingTypingCommit();
        }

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

    /**
     * Activity 销毁时主动释放游标、气泡浮层与撤销管理器防抖任务。
     */
    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && mBackCallbackRegistered && mBackInvokedCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (OnBackInvokedCallback) mBackInvokedCallback);
            mBackCallbackRegistered = false;
        }
        dismissParagraphPopup();
        mUndoManager.release();
        if (mCursor != null) {
            mCursor.close();
            mCursor = null;
        }
        super.onDestroy();
    }

    /**
     * 通过 ContentResolver 安全查询当前笔记详情游标。
     *
     * @return 查询得到的游标；当 {@link #mUri} 为空时返回 {@code null}
     */
    private Cursor queryNoteCursor() {
        if (mUri == null) {
            return null;
        }
        return getContentResolver().query(
                mUri,
                PROJECTION,
                null,
                null,
                null
        );
    }

    /**
     * 关闭旧游标并重新查询最新笔记数据，替代已弃用的 {@code Cursor.requery()}。
     *
     * @return 当原有游标存在且重新查询返回非空游标时返回 {@code true}，否则返回 {@code false}
     */
    private boolean reloadNoteCursor() {
        if (mCursor == null || mUri == null) {
            return false;
        }
        mCursor.close();
        mCursor = queryNoteCursor();
        return mCursor != null;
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
            handleNavigateUp();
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
        } else if (id == R.id.menu_bg_lavender) {
            setPaperColor(COLOR_PAPER_LAVENDER, true);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /**
     * 将位于“最近删除”中的当前笔记恢复为正常活跃状态并关闭编辑器。
     */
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
     * 弹出分类选择面板，展示“未分类”、系统预设分类及已有自定义分类，支持点选归类与右上角新增分类。
     */
    void showCategoryDialog() {
        CategoryPickerDialog.show(this, mCurrentCategory,
                new CategoryPickerDialog.OnCategorySelectedListener() {
                    @Override
                    public void onCategorySelected(String categoryName) {
                        mCurrentCategory = (categoryName != null) ? categoryName.trim() : "";
                        updateCategoryChip();
                        saveCurrentCategory();
                    }
                });
    }

    /**
     * 立即保存当前笔记所属笔记本分类。
     */
    private void saveCurrentCategory() {
        if (mUri != null) {
            String text = (mText != null) ? mText.getText().toString() : "";
            String title = (mTitleText != null) ? mTitleText.getText().toString().trim() : null;
            updateNote(text, (title != null && title.length() > 0) ? title : null);
        }
    }

    /**
     * 弹出删除确认弹窗：已处于回收站时彻底删除，否则移入“最近删除”。
     */
    private void confirmAndDeleteNote() {
        if (mCurrentStatus == NotePad.Notes.STATUS_TRASHED) {
            AlertDialog dialog = new AlertDialog.Builder(this)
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
                    .create();
            dialog.show();
            PaperDialogHelper.applyPaperStyle(dialog, this, true);
        } else {
            AlertDialog dialog = new AlertDialog.Builder(this)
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
                    .create();
            dialog.show();
            PaperDialogHelper.applyPaperStyle(dialog, this, true);
        }
    }

    /**
     * 从系统剪贴板读取一条已有笔记 URI 或纯文本内容，初始化为当前新笔记的内容。
     */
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
     * 将当前正文、标题、分类、配色、置顶状态、标签与富文本样式 Span 更新至 ContentProvider。
     *
     * @param text  最新笔记正文
     * @param title 最新笔记标题；为 {@code null} 或空白时将自动从正文首行提取标题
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

    /**
     * 撤销本次编辑会话中的全部修改（恢复原始正文、标题、分类、配色、标签与富文本样式）并退出。
     */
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

    /**
     * 从数据库彻底删除当前笔记记录并清空界面输入状态。
     */
    private final void deleteNote() {
        if (mCursor != null) {
            mCursor.close();
            mCursor = null;
            getContentResolver().delete(mUri, null, null);
            mUndoManager.setReplaying(true);
            try {
                if (mText != null) {
                    mText.setText("");
                }
                resetTypingStyleState();
                if (mTitleText != null) {
                    mTitleText.setText("");
                }
            } finally {
                mUndoManager.setReplaying(false);
            }
            mCurrentCategory = "";
            updateCategoryChip();
            mCurrentTags.clear();
            renderTagBar();
        }
    }
}
