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

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import com.example.android.notepad.NotePad;
import com.example.android.notepad.NotesList;
import com.example.android.notepad.R;
import com.example.android.notepad.util.UiInsetsHelper;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 左侧滑出式“笔记本中心”侧边导航抽屉（Side Navigation Drawer）。
 * <p>
 * 基于纯 Android Platform SDK 全屏透明 {@link Dialog} 实现，展示全部笔记、自定义笔记本目录
 * （含有效笔记数与新建入口）以及“未分类”“已归档”“最近删除”系统生命周期空间。
 * <ul>
 *     <li>视觉层次：右侧上下 {@code 20dp} 圆角与阴影层次，顶部品牌蓝头部延伸至状态栏安全区，
 *     保持白色状态栏图标在左侧蓝底与右侧半透明暗色遮罩上均清晰可读；</li>
 *     <li>安全区适配：通过 {@link UiInsetsHelper} 处理顶部状态栏/刘海、横屏左侧挖孔与底部手势条留白；</li>
 *     <li>多路径平滑收纳：支持头部收起按钮、点击右侧遮罩、系统返回键（含 API 33+ 预测性返回回调）、
 *     左滑手势跟手拖拽与回弹/甩动收纳，以及选中列表项后动画关闭。</li>
 * </ul>
 */
public final class NotebookHubDialog {

    /** 保存自定义空笔记本名称的 SharedPreferences 文件名。 */
    public static final String PREFS_NOTEBOOKS = "notepad_notebooks";

    /** SharedPreferences 中存储 JSON 字符串数组的键名。 */
    private static final String KEY_CUSTOM_NOTEBOOKS = "custom_notebooks_json";

    /** 抽屉最大宽度上限（dp）。 */
    private static final float MAX_DRAWER_WIDTH_DP = 320f;

    /** 抽屉占可用安全宽度的比例。 */
    private static final float DRAWER_WIDTH_FRACTION = 0.82f;

    /** 抽屉最小安全宽度（dp），防止极窄分屏下过窄。 */
    private static final float MIN_DRAWER_WIDTH_DP = 240f;

    /** 抽屉右侧上下圆角半径（dp）。 */
    private static final float DRAWER_CORNER_RADIUS_DP = 20f;

    /** 遮罩完全展开时的最大不透明度。 */
    private static final float MAX_SCRIM_ALPHA = 0.45f;

    /** 触发左滑收纳的最小位移比例（相对抽屉宽度）。 */
    private static final float SWIPE_DISMISS_RATIO = 0.30f;

    /** 触发左滑快速甩动收纳的速度阈值（dp/s）。 */
    private static final float SWIPE_DISMISS_VELOCITY_DP = 420f;

    /** 抽屉滑入动画时长（毫秒）。 */
    private static final long OPEN_ANIM_DURATION_MS = 260L;

    /** 抽屉滑出动画时长（毫秒）。 */
    private static final long CLOSE_ANIM_DURATION_MS = 220L;

    /** 左滑未达阈值时的回弹动画时长（毫秒）。 */
    private static final long SNAP_BACK_DURATION_MS = 180L;

    /**
     * 分类目录导航与管理回调接口，由 {@link NotesList} 实现。
     */
    public interface OnNotebookSelectedListener {
        /** 选择“全部笔记”视图时回调。 */
        void onSelectAllNotes();

        /**
         * 选择指定分类或未分类视图时回调。
         *
         * @param categoryName 目标分类名；空字符串表示“未分类”
         */
        void onSelectNotebook(String categoryName);

        /**
         * 切换至已归档或最近删除等生命周期空间时回调。
         *
         * @param workspace 目标工作区常量（{@link NotesList#WORKSPACE_ARCHIVED} 等）
         */
        void onSelectWorkspace(int workspace);

        /**
         * 成功删除指定分类后回调（供主列表刷新筛选栏并在需要时回退至全部笔记）。
         *
         * @param categoryName 已删除的分类名称
         */
        void onNotebookDeleted(String categoryName);
    }

    private NotebookHubDialog() {
    }

    /**
     * 读取持久化存储在 SharedPreferences 中的自定义笔记本名称列表。
     *
     * @param context 上下文对象
     * @return 去重且剔除空白项后的笔记本名称列表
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
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    /**
     * 将自定义笔记本名称保存至 SharedPreferences（若已存在或为空则忽略）。
     *
     * @param context 上下文对象
     * @param name    要保存的笔记本名称
     * @return 新增成功返回 {@code true}，名称为空或已存在返回 {@code false}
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
     * 从 SharedPreferences 中移除指定的自定义分类名称。
     *
     * @param context 上下文对象
     * @param name    要移除的分类名称
     * @return 若原列表包含该名称并已移除返回 {@code true}，否则返回 {@code false}
     */
    public static boolean removeCustomNotebook(Context context, String name) {
        if (name == null) {
            return false;
        }
        String trimmed = name.trim();
        if (trimmed.length() == 0) {
            return false;
        }
        List<String> existing = getSavedNotebooks(context);
        if (!existing.remove(trimmed)) {
            return false;
        }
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
     * 合并本地已创建的空笔记本与数据库中活跃笔记关联的分类，按名称升序排列返回。
     *
     * @param context  上下文对象
     * @param resolver ContentResolver 实例
     * @return 合并去重并排序后的笔记本名称列表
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

    /**
     * 统计各笔记本与工作区笔记数量，并从左侧平滑滑出“笔记本中心”侧边导航抽屉。
     *
     * @param activity         宿主 Activity
     * @param currentWorkspace 当前激活的工作区常量
     * @param currentCategory  当前选中的笔记本分类（{@code null} 为全部，{@code ""} 为未分类）
     * @param listener         导航选中与新建回调监听器
     */
    public static void show(final Activity activity,
                            final int currentWorkspace,
                            final String currentCategory,
                            final OnNotebookSelectedListener listener) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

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

        final DrawerController controller = new DrawerController(activity);
        final DrawerDialog dialog = new DrawerDialog(activity, controller);

        // 1. 全屏半透明遮罩层（禁止系统默认 Dim，自绘平滑透明度过渡）
        final View scrimView = new View(activity);
        scrimView.setBackgroundColor(0xFF0F172A);
        scrimView.setAlpha(0f);
        scrimView.setClickable(true);
        scrimView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                controller.dismissWithAnimation(null);
            }
        });

        // 2. 左侧全高抽屉面板（右侧 20dp 圆角 + 阴影层次）
        final int cornerRadiusPx = UiInsetsHelper.dpToPx(activity, DRAWER_CORNER_RADIUS_DP);
        final LinearLayout drawerPanel = new LinearLayout(activity);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setClickable(true);

        GradientDrawable drawerBg = new GradientDrawable();
        drawerBg.setShape(GradientDrawable.RECTANGLE);
        drawerBg.setCornerRadii(new float[] {
                0f, 0f,
                cornerRadiusPx, cornerRadiusPx,
                cornerRadiusPx, cornerRadiusPx,
                0f, 0f
        });
        drawerBg.setColor(0xFFF5F6F8);
        drawerPanel.setBackground(drawerBg);
        drawerPanel.setElevation(UiInsetsHelper.dpToPx(activity, 16f));
        // 左侧紧贴屏幕边缘，将 Outline 左侧扩展一个圆角半径以复用系统原生圆角阴影并精准裁剪右侧圆角
        drawerPanel.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                if (view.getWidth() > 0 && view.getHeight() > 0) {
                    outline.setRoundRect(-cornerRadiusPx, 0, view.getWidth(), view.getHeight(),
                            cornerRadiusPx);
                }
            }
        });
        drawerPanel.setClipToOutline(true);

        // 3. 品牌蓝顶部头部区域（延伸至状态栏安全区，保持顶部白色状态栏图标清晰对比）
        final LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setMinimumHeight(UiInsetsHelper.dpToPx(activity, 56f));

        GradientDrawable headerBg = new GradientDrawable();
        headerBg.setShape(GradientDrawable.RECTANGLE);
        headerBg.setCornerRadii(new float[] {
                0f, 0f,
                cornerRadiusPx, cornerRadiusPx,
                0f, 0f,
                0f, 0f
        });
        headerBg.setColor(activity.getColor(R.color.primary));
        headerRow.setBackground(headerBg);

        final int headerLeftBase = UiInsetsHelper.dpToPx(activity, 18f);
        final int headerTopBase = UiInsetsHelper.dpToPx(activity, 10f);
        final int headerRightBase = UiInsetsHelper.dpToPx(activity, 8f);
        final int headerBottomBase = UiInsetsHelper.dpToPx(activity, 10f);
        headerRow.setPadding(headerLeftBase, headerTopBase, headerRightBase, headerBottomBase);

        TextView titleView = new TextView(activity);
        titleView.setText(R.string.notebook_hub_title);
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(20);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setGravity(Gravity.CENTER_VERTICAL);
        titleView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        headerRow.addView(titleView, titleLp);

        ImageButton btnCollapse = new ImageButton(activity);
        btnCollapse.setImageResource(R.drawable.ic_drawer_collapse);
        btnCollapse.setContentDescription(activity.getString(R.string.notebook_hub_close_desc));
        btnCollapse.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int closeTouchSize = UiInsetsHelper.dpToPx(activity, 48f);
        int closeIconPad = UiInsetsHelper.dpToPx(activity, 12f);
        int closeRippleInset = UiInsetsHelper.dpToPx(activity, 6f);
        btnCollapse.setPadding(closeIconPad, closeIconPad, closeIconPad, closeIconPad);
        GradientDrawable closeCircleBg = new GradientDrawable();
        closeCircleBg.setShape(GradientDrawable.OVAL);
        closeCircleBg.setColor(0x24FFFFFF);
        RippleDrawable closeRipple = new RippleDrawable(
                ColorStateList.valueOf(0x4DFFFFFF),
                new InsetDrawable(closeCircleBg, closeRippleInset),
                null);
        btnCollapse.setBackground(closeRipple);
        btnCollapse.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                controller.dismissWithAnimation(null);
            }
        });
        headerRow.addView(btnCollapse, new LinearLayout.LayoutParams(closeTouchSize, closeTouchSize));

        drawerPanel.addView(headerRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 4. 中部可滚动分组卡片列表（配合 clipToPadding=false 适配底部手势导航条安全区）
        final ScrollView scrollView = new ScrollView(activity);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);
        final int bodyPadH = UiInsetsHelper.dpToPx(activity, 14f);
        final int bodyPadTop = UiInsetsHelper.dpToPx(activity, 14f);
        final int bodyPadBottom = UiInsetsHelper.dpToPx(activity, 16f);
        scrollView.setPadding(bodyPadH, bodyPadTop, bodyPadH, bodyPadBottom);

        LinearLayout contentStack = new LinearLayout(activity);
        contentStack.setOrientation(LinearLayout.VERTICAL);

        // 4.1 顶部汇总卡片：全部笔记
        LinearLayout allCard = createCardContainer(activity);
        boolean isAllSelected = (currentWorkspace == NotesList.WORKSPACE_ACTIVE && currentCategory == null);
        allCard.addView(createHubRow(
                activity,
                "📄  " + activity.getString(R.string.notebook_hub_all),
                activeTotal,
                isAllSelected,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        controller.dismissWithAnimation(new Runnable() {
                            @Override
                            public void run() {
                                if (listener != null) {
                                    listener.onSelectAllNotes();
                                }
                            }
                        });
                    }
                }
        ));
        contentStack.addView(allCard);

        // 4.2 “我的分类”分组头（仅作导航分组标题，存在分类时附带轻提示）
        LinearLayout mySectionHeader = new LinearLayout(activity);
        mySectionHeader.setOrientation(LinearLayout.HORIZONTAL);
        mySectionHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        secLp.topMargin = UiInsetsHelper.dpToPx(activity, 14f);
        secLp.bottomMargin = UiInsetsHelper.dpToPx(activity, 6f);
        int headerPadH = UiInsetsHelper.dpToPx(activity, 4f);
        mySectionHeader.setPadding(headerPadH, 0, headerPadH, 0);

        TextView myHeaderLabel = new TextView(activity);
        myHeaderLabel.setText(R.string.notebook_hub_my_notebooks);
        myHeaderLabel.setTextColor(0xFF64748B);
        myHeaderLabel.setTextSize(13);
        myHeaderLabel.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        mySectionHeader.addView(myHeaderLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        if (!customNotebooks.isEmpty()) {
            TextView longPressHint = new TextView(activity);
            longPressHint.setText(R.string.notebook_hub_long_press_hint);
            longPressHint.setTextColor(0xFF94A3B8);
            longPressHint.setTextSize(11);
            mySectionHeader.addView(longPressHint);
        }
        contentStack.addView(mySectionHeader, secLp);

        // 4.3 已使用/自定义分类分组卡片（点选筛选，长按可安全删除分类）
        LinearLayout notebooksCard = createCardContainer(activity);
        if (customNotebooks.isEmpty()) {
            TextView emptyRow = new TextView(activity);
            emptyRow.setText(R.string.notebook_hub_no_custom);
            emptyRow.setTextColor(0xFF94A3B8);
            emptyRow.setTextSize(13);
            int emptyPad = UiInsetsHelper.dpToPx(activity, 14f);
            emptyRow.setPadding(emptyPad, emptyPad, emptyPad, emptyPad);
            notebooksCard.addView(emptyRow);
        } else {
            for (int i = 0; i < customNotebooks.size(); i++) {
                final String notebookName = customNotebooks.get(i);
                Integer countObj = categoryCounts.get(notebookName);
                final int count = (countObj != null) ? countObj : 0;
                boolean isSelected = (currentWorkspace == NotesList.WORKSPACE_ACTIVE
                        && notebookName.equals(currentCategory));
                if (i > 0) {
                    notebooksCard.addView(createHairline(activity));
                }
                View notebookRow = createHubRow(
                        activity,
                        "📒  " + notebookName,
                        count,
                        isSelected,
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                controller.dismissWithAnimation(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (listener != null) {
                                            listener.onSelectNotebook(notebookName);
                                        }
                                    }
                                });
                            }
                        }
                );
                notebookRow.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        showDeleteCategoryDialog(activity, notebookName, count,
                                new OnCategoryDeletedCallback() {
                                    @Override
                                    public void onDeleted(final String deletedName) {
                                        controller.dismissWithAnimation(new Runnable() {
                                            @Override
                                            public void run() {
                                                if (listener != null) {
                                                    listener.onNotebookDeleted(deletedName);
                                                }
                                            }
                                        });
                                    }
                                });
                        return true;
                    }
                });
                notebooksCard.addView(notebookRow);
            }
        }
        contentStack.addView(notebooksCard);

        // 4.4 系统空间分组卡片：未分类 / 已归档 / 最近删除
        LinearLayout systemCard = createCardContainer(activity);
        LinearLayout.LayoutParams sysLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sysLp.topMargin = UiInsetsHelper.dpToPx(activity, 16f);

        boolean isUncatSelected = (currentWorkspace == NotesList.WORKSPACE_ACTIVE
                && "".equals(currentCategory));
        systemCard.addView(createHubRow(
                activity,
                "📄  " + activity.getString(R.string.notebook_hub_uncategorized),
                uncategorizedActive,
                isUncatSelected,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        controller.dismissWithAnimation(new Runnable() {
                            @Override
                            public void run() {
                                if (listener != null) {
                                    listener.onSelectNotebook("");
                                }
                            }
                        });
                    }
                }
        ));
        systemCard.addView(createHairline(activity));

        boolean isArchivedSelected = (currentWorkspace == NotesList.WORKSPACE_ARCHIVED);
        systemCard.addView(createHubRow(
                activity,
                "📦  " + activity.getString(R.string.notebook_hub_archived),
                archivedCount,
                isArchivedSelected,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        controller.dismissWithAnimation(new Runnable() {
                            @Override
                            public void run() {
                                if (listener != null) {
                                    listener.onSelectWorkspace(NotesList.WORKSPACE_ARCHIVED);
                                }
                            }
                        });
                    }
                }
        ));
        systemCard.addView(createHairline(activity));

        boolean isTrashedSelected = (currentWorkspace == NotesList.WORKSPACE_TRASHED);
        systemCard.addView(createHubRow(
                activity,
                "🗑️  " + activity.getString(R.string.notebook_hub_trashed),
                trashedCount,
                isTrashedSelected,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        controller.dismissWithAnimation(new Runnable() {
                            @Override
                            public void run() {
                                if (listener != null) {
                                    listener.onSelectWorkspace(NotesList.WORKSPACE_TRASHED);
                                }
                            }
                        });
                    }
                }
        ));

        contentStack.addView(systemCard, sysLp);
        scrollView.addView(contentStack);

        drawerPanel.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f));

        // 5. 组装全屏容器与左滑手势拦截容器
        final DrawerContainerLayout rootContainer =
                new DrawerContainerLayout(activity, drawerPanel, scrimView, controller);
        rootContainer.addView(scrimView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        int initialSafeWidth = UiInsetsHelper.getSafeViewportWidthPx(activity);
        int initialDrawerWidth = computeDrawerWidth(activity, initialSafeWidth);
        @SuppressLint("RtlHardcoded")
        FrameLayout.LayoutParams drawerLp = new FrameLayout.LayoutParams(
                initialDrawerWidth, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.LEFT);
        rootContainer.addView(drawerPanel, drawerLp);

        // 统一监听 WindowInsets：同步响应式抽屉宽度及顶部/左侧/底部安全区留白
        rootContainer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                Rect safe = UiInsetsHelper.getSafeWindowInsets(insets);
                int availWidth = (v.getWidth() > 0)
                        ? Math.max(0, v.getWidth() - safe.left - safe.right)
                        : UiInsetsHelper.getSafeViewportWidthPx(activity);
                int targetWidth = computeDrawerWidth(activity, availWidth);
                ViewGroup.LayoutParams rawLp = drawerPanel.getLayoutParams();
                if (rawLp != null && rawLp.width != targetWidth) {
                    rawLp.width = targetWidth;
                    drawerPanel.setLayoutParams(rawLp);
                }

                headerRow.setPadding(
                        headerLeftBase + safe.left,
                        headerTopBase + safe.top,
                        headerRightBase,
                        headerBottomBase);
                scrollView.setPadding(
                        bodyPadH + safe.left,
                        bodyPadTop,
                        bodyPadH,
                        bodyPadBottom + safe.bottom);
                return insets;
            }
        });

        controller.attachViews(dialog, drawerPanel, scrimView);

        dialog.setContentView(rootContainer);
        configureDrawerWindow(dialog.getWindow());
        dialog.show();
        configureSystemBarIcons(dialog.getWindow());
        rootContainer.requestApplyInsets();
        controller.animateOpen();
    }

    /**
     * 计算当前可用安全宽度下的响应式抽屉宽度：{@code min(可用安全宽度 * 0.82f, 320dp)}。
     *
     * @param context     上下文对象
     * @param safeWidthPx 扣除左右系统栏与挖孔后的可用安全宽度（px）
     * @return 抽屉面板宽度（px）
     */
    private static int computeDrawerWidth(Context context, int safeWidthPx) {
        int maxWidthPx = UiInsetsHelper.dpToPx(context, MAX_DRAWER_WIDTH_DP);
        int minWidthPx = UiInsetsHelper.dpToPx(context, MIN_DRAWER_WIDTH_DP);
        if (safeWidthPx <= 0) {
            return maxWidthPx;
        }
        int proportionalWidth = Math.round(safeWidthPx * DRAWER_WIDTH_FRACTION);
        int clamped = Math.min(proportionalWidth, maxWidthPx);
        if (safeWidthPx > minWidthPx) {
            return Math.max(minWidthPx, clamped);
        }
        return safeWidthPx;
    }

    /**
     * 配置抽屉全屏透明窗口属性，关闭系统默认半透明黑底并开启 Edge-to-Edge 与刘海区延伸。
     *
     * @param window 目标 Dialog 窗口对象
     */
    @SuppressWarnings("deprecation")
    private static void configureDrawerWindow(Window window) {
        if (window == null) {
            return;
        }
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0f);
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(lp);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false);
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            window.getDecorView().setSystemUiVisibility(flags);
        }
        configureSystemBarIcons(window);
    }

    /**
     * 配置抽屉弹窗窗口的系统栏图标对比度：状态栏白色图标，底部导航栏深色图标。
     *
     * @param window 目标 Dialog 窗口对象
     */
    @SuppressWarnings("deprecation")
    private static void configureSystemBarIcons(Window window) {
        if (window == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsAppearance(
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        } else {
            View decorView = window.getDecorView();
            int flags = decorView.getSystemUiVisibility();
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decorView.setSystemUiVisibility(flags);
        }
    }

    /**
     * 抽屉专属全屏透明 {@link Dialog} 子类，统一拦截系统返回键并播放滑出收纳动画。
     */
    private static final class DrawerDialog extends Dialog {

        /** 抽屉动画与生命周期控制器。 */
        private final DrawerController mController;

        /** API 33+ 预测性返回回调实例。 */
        private Object mBackCallback;

        /**
         * 构造侧边抽屉弹窗实例。
         *
         * @param context    宿主上下文
         * @param controller 抽屉动画控制器
         */
        DrawerDialog(Context context, DrawerController controller) {
            super(context, R.style.AppDrawerDialogTheme);
            mController = controller;
            requestWindowFeature(Window.FEATURE_NO_TITLE);
            setCancelable(true);
            setCanceledOnTouchOutside(false);
        }

        @SuppressLint("GestureBackNavigation")
        @SuppressWarnings("deprecation")
        @Override
        public void onBackPressed() {
            mController.dismissWithAnimation(null);
        }

        @Override
        protected void onStart() {
            super.onStart();
            configureSystemBarIcons(getWindow());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && mBackCallback == null) {
                OnBackInvokedCallback callback = new OnBackInvokedCallback() {
                    @Override
                    public void onBackInvoked() {
                        mController.dismissWithAnimation(null);
                    }
                };
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                        OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
                mBackCallback = callback;
            }
        }

        @Override
        protected void onStop() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && mBackCallback instanceof OnBackInvokedCallback) {
                getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                        (OnBackInvokedCallback) mBackCallback);
                mBackCallback = null;
            }
            super.onStop();
        }
    }

    /**
     * 抽屉展开、手势回弹与收纳关闭动画控制器，防止重复触发关闭动画。
     */
    private static final class DrawerController {

        /** 宿主 Activity 引用，用于在关闭前检查生命周期状态。 */
        private final Activity mActivity;

        /** 抽屉弹窗实例。 */
        private Dialog mDialog;

        /** 抽屉主体面板视图。 */
        private View mDrawerPanel;

        /** 右侧半透明遮罩视图。 */
        private View mScrimView;

        /** 当前正在运行的属性动画。 */
        private ValueAnimator mActiveAnimator;

        /** 标记是否已进入关闭流程，防止多次点击或滑动重复触发。 */
        private boolean mIsClosing;

        /**
         * 构造抽屉控制器。
         *
         * @param activity 宿主 Activity
         */
        DrawerController(Activity activity) {
            mActivity = activity;
        }

        /**
         * 绑定抽屉相关视图引用。
         *
         * @param dialog      弹窗实例
         * @param drawerPanel 抽屉主体面板
         * @param scrimView   半透明遮罩层
         */
        void attachViews(Dialog dialog, View drawerPanel, View scrimView) {
            mDialog = dialog;
            mDrawerPanel = drawerPanel;
            mScrimView = scrimView;
        }

        /**
         * 返回当前是否正处于关闭动画中。
         *
         * @return 正在关闭返回 {@code true}
         */
        boolean isClosing() {
            return mIsClosing;
        }

        /**
         * 取消当前正在进行的展开或回弹动画（仅在未进入关闭状态时允许）。
         */
        void cancelActiveAnimator() {
            if (!mIsClosing && mActiveAnimator != null) {
                mActiveAnimator.cancel();
                mActiveAnimator = null;
            }
        }

        /**
         * 在首帧绘制前定位抽屉至屏幕左侧外并执行平滑滑入动画。
         */
        void animateOpen() {
            if (mDrawerPanel == null || mScrimView == null) {
                return;
            }
            mDrawerPanel.getViewTreeObserver().addOnPreDrawListener(
                    new ViewTreeObserver.OnPreDrawListener() {
                        @Override
                        public boolean onPreDraw() {
                            mDrawerPanel.getViewTreeObserver().removeOnPreDrawListener(this);
                            int width = mDrawerPanel.getWidth();
                            if (width <= 0) {
                                return true;
                            }
                            mDrawerPanel.setTranslationX(-width);
                            mScrimView.setAlpha(0f);
                            animateDrawerTo(0f, MAX_SCRIM_ALPHA, OPEN_ANIM_DURATION_MS, null);
                            return true;
                        }
                    });
        }

        /**
         * 左滑手势未达到收纳阈值时，将抽屉平滑回弹至完全展开位置。
         */
        void snapBackToOpen() {
            if (mIsClosing || mDrawerPanel == null || mScrimView == null) {
                return;
            }
            animateDrawerTo(0f, MAX_SCRIM_ALPHA, SNAP_BACK_DURATION_MS, null);
        }

        /**
         * 播放平滑滑出动画后关闭弹窗，并可选在动画结束后回调选择事件。
         *
         * @param afterDismiss 弹窗彻底关闭后执行的回调动作，可为 {@code null}
         */
        void dismissWithAnimation(final Runnable afterDismiss) {
            if (mIsClosing) {
                return;
            }
            mIsClosing = true;
            if (mActiveAnimator != null) {
                mActiveAnimator.cancel();
                mActiveAnimator = null;
            }

            if (mDrawerPanel == null || mScrimView == null || mDialog == null) {
                finishDismiss(afterDismiss);
                return;
            }

            int width = mDrawerPanel.getWidth();
            if (width <= 0) {
                width = UiInsetsHelper.dpToPx(mActivity, MAX_DRAWER_WIDTH_DP);
            }
            float startTx = mDrawerPanel.getTranslationX();
            float remainingRatio = Math.max(0.15f, Math.min(1f, 1f + startTx / width));
            long duration = Math.max(90L, Math.round(CLOSE_ANIM_DURATION_MS * remainingRatio));

            animateDrawerTo(-width, 0f, duration, new Runnable() {
                @Override
                public void run() {
                    finishDismiss(afterDismiss);
                }
            });
        }

        /**
         * 统一驱动抽屉位移与遮罩透明度的同步属性动画。
         *
         * @param targetTx         目标水平位移（px）
         * @param targetScrimAlpha 目标遮罩不透明度
         * @param durationMs       动画时长（毫秒）
         * @param onEndAction      动画正常结束时的回调，可为 {@code null}
         */
        private void animateDrawerTo(final float targetTx,
                                     final float targetScrimAlpha,
                                     long durationMs,
                                     final Runnable onEndAction) {
            final float startTx = mDrawerPanel.getTranslationX();
            final float startAlpha = mScrimView.getAlpha();

            ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(durationMs);
            animator.setInterpolator(new DecelerateInterpolator(2.0f));
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    float fraction = (Float) animation.getAnimatedValue();
                    mDrawerPanel.setTranslationX(startTx + (targetTx - startTx) * fraction);
                    mScrimView.setAlpha(startAlpha + (targetScrimAlpha - startAlpha) * fraction);
                }
            });
            animator.addListener(new AnimatorListenerAdapter() {
                private boolean mCanceled;

                @Override
                public void onAnimationCancel(Animator animation) {
                    mCanceled = true;
                }

                @Override
                public void onAnimationEnd(Animator animation) {
                    if (mActiveAnimator == animation) {
                        mActiveAnimator = null;
                    }
                    if (!mCanceled && onEndAction != null) {
                        onEndAction.run();
                    }
                }
            });
            mActiveAnimator = animator;
            animator.start();
        }

        /**
         * 在宿主生命周期安全前提下关闭 Dialog 并执行后续业务回调。
         *
         * @param afterDismiss 关闭后执行的回调动作，可为 {@code null}
         */
        private void finishDismiss(Runnable afterDismiss) {
            if (mDialog != null && mDialog.isShowing()
                    && !mActivity.isFinishing() && !mActivity.isDestroyed()) {
                mDialog.dismiss();
            }
            if (afterDismiss != null && !mActivity.isFinishing() && !mActivity.isDestroyed()) {
                afterDismiss.run();
            }
        }
    }

    /**
     * 抽屉全屏根布局容器，负责识别水平左滑手势并联动抽屉跟手位移与遮罩透明度。
     */
    private static final class DrawerContainerLayout extends FrameLayout {

        /** 抽屉主体面板视图。 */
        private final View mDrawerPanel;

        /** 右侧半透明遮罩视图。 */
        private final View mScrimView;

        /** 抽屉动画控制器。 */
        private final DrawerController mController;

        /** 系统最小滑动识别距离（px）。 */
        private final int mTouchSlop;

        /** 触发左滑甩动收纳的最小速度阈值（px/s）。 */
        private final float mMinFlingVelocityPx;

        /** 速度追踪器。 */
        private VelocityTracker mVelocityTracker;

        /** 按下时的屏幕横坐标。 */
        private float mDownX;

        /** 按下时的屏幕纵坐标。 */
        private float mDownY;

        /** 正式进入水平拖拽时的参考横坐标，避免跨越 touchSlop 时产生跳变。 */
        private float mDragStartX;

        /** 开始拖拽时抽屉面板的初始位移。 */
        private float mStartTranslationX;

        /** 是否已接管当前手势为抽屉左滑拖拽。 */
        private boolean mIsDragging;

        /** 当前手势是否已锁定为内部纵向滚动，阻止中途误抢占。 */
        private boolean mDragBlocked;

        /**
         * 构造抽屉手势根容器。
         *
         * @param context     上下文对象
         * @param drawerPanel 抽屉主体面板
         * @param scrimView   半透明遮罩层
         * @param controller  抽屉控制器
         */
        DrawerContainerLayout(Context context,
                              View drawerPanel,
                              View scrimView,
                              DrawerController controller) {
            super(context);
            mDrawerPanel = drawerPanel;
            mScrimView = scrimView;
            mController = controller;
            mTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            mMinFlingVelocityPx = UiInsetsHelper.dpToPx(context, SWIPE_DISMISS_VELOCITY_DP);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (mController.isClosing()) {
                return true;
            }
            int action = ev.getActionMasked();
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    mDownX = ev.getRawX();
                    mDownY = ev.getRawY();
                    mIsDragging = false;
                    mDragBlocked = false;
                    mStartTranslationX = mDrawerPanel.getTranslationX();
                    resetVelocityTracker();
                    mVelocityTracker.addMovement(ev);
                    return false;

                case MotionEvent.ACTION_MOVE:
                    if (mVelocityTracker != null) {
                        mVelocityTracker.addMovement(ev);
                    }
                    if (mIsDragging) {
                        return true;
                    }
                    if (!mDragBlocked) {
                        float dx = ev.getRawX() - mDownX;
                        float dy = ev.getRawY() - mDownY;
                        float absDx = Math.abs(dx);
                        float absDy = Math.abs(dy);
                        if (absDy > mTouchSlop && absDy >= absDx) {
                            // 已明确为 ScrollView 上下滚动，本轮手势不再拦截
                            mDragBlocked = true;
                        } else if (dx < -mTouchSlop && absDx > absDy) {
                            beginLeftDrag(ev);
                            return true;
                        }
                    }
                    return false;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (!mIsDragging) {
                        recycleVelocityTracker();
                    }
                    return false;

                default:
                    return false;
            }
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (mController.isClosing()) {
                return true;
            }
            if (mVelocityTracker == null) {
                mVelocityTracker = VelocityTracker.obtain();
            }
            mVelocityTracker.addMovement(ev);

            int action = ev.getActionMasked();
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    return true;

                case MotionEvent.ACTION_MOVE:
                    if (!mIsDragging && !mDragBlocked) {
                        float dx = ev.getRawX() - mDownX;
                        float dy = ev.getRawY() - mDownY;
                        if (dx < -mTouchSlop && Math.abs(dx) > Math.abs(dy)) {
                            beginLeftDrag(ev);
                        }
                    }
                    if (mIsDragging) {
                        float drawerWidth = mDrawerPanel.getWidth();
                        if (drawerWidth > 0f) {
                            float deltaX = ev.getRawX() - mDragStartX;
                            float targetTx = Math.max(-drawerWidth,
                                    Math.min(0f, mStartTranslationX + deltaX));
                            mDrawerPanel.setTranslationX(targetTx);
                            float openRatio = Math.max(0f, Math.min(1f, 1f + targetTx / drawerWidth));
                            mScrimView.setAlpha(MAX_SCRIM_ALPHA * openRatio);
                        }
                        return true;
                    }
                    return false;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (mIsDragging) {
                        mVelocityTracker.computeCurrentVelocity(1000);
                        float velocityX = mVelocityTracker.getXVelocity();
                        float drawerWidth = mDrawerPanel.getWidth();
                        float currentTx = mDrawerPanel.getTranslationX();
                        boolean pastThreshold = drawerWidth > 0f
                                && (-currentTx) >= (drawerWidth * SWIPE_DISMISS_RATIO);
                        boolean fastFlingLeft = velocityX <= -mMinFlingVelocityPx
                                && (-currentTx) > mTouchSlop;

                        if (action == MotionEvent.ACTION_UP && (pastThreshold || fastFlingLeft)) {
                            mController.dismissWithAnimation(null);
                        } else {
                            mController.snapBackToOpen();
                        }
                        mIsDragging = false;
                        recycleVelocityTracker();
                        return true;
                    }
                    recycleVelocityTracker();
                    if (action == MotionEvent.ACTION_UP) {
                        performClick();
                    }
                    return false;

                default:
                    return super.onTouchEvent(ev);
            }
        }

        /**
         * 进入水平左滑拖拽态并锁定初始坐标基准。
         *
         * @param ev 触发接管的触摸事件
         */
        private void beginLeftDrag(MotionEvent ev) {
            mIsDragging = true;
            mDragStartX = ev.getRawX();
            mStartTranslationX = mDrawerPanel.getTranslationX();
            mController.cancelActiveAnimator();
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
        }

        /**
         * 重置并准备新的速度追踪器。
         */
        private void resetVelocityTracker() {
            if (mVelocityTracker == null) {
                mVelocityTracker = VelocityTracker.obtain();
            } else {
                mVelocityTracker.clear();
            }
        }

        /**
         * 回收速度追踪器，避免内存泄漏。
         */
        private void recycleVelocityTracker() {
            if (mVelocityTracker != null) {
                mVelocityTracker.recycle();
                mVelocityTracker = null;
            }
        }
    }

    /** 删除分类完成后的内部回调。 */
    private interface OnCategoryDeletedCallback {
        void onDeleted(String name);
    }

    /**
     * 弹出删除分类确认对话框：移除本地自定义分类记录，并将该分类下的活跃笔记无损转为“未分类”。
     *
     * @param activity     宿主 Activity
     * @param categoryName 要删除的分类名称
     * @param activeCount  当前该分类下的活跃笔记数量
     * @param callback     删除确认完成后的回调
     */
    private static void showDeleteCategoryDialog(final Activity activity,
                                                 final String categoryName,
                                                 final int activeCount,
                                                 final OnCategoryDeletedCallback callback) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        String message = (activeCount > 0)
                ? activity.getString(R.string.notebook_delete_with_notes_message, categoryName, activeCount)
                : activity.getString(R.string.notebook_delete_empty_message, categoryName);

        new AlertDialog.Builder(activity)
                .setTitle(R.string.notebook_delete_dialog_title)
                .setMessage(message)
                .setPositiveButton(R.string.notebook_delete_confirm, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        removeCustomNotebook(activity, categoryName);
                        if (activeCount > 0) {
                            ContentValues values = new ContentValues();
                            values.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "");
                            activity.getContentResolver().update(
                                    NotePad.Notes.CONTENT_URI,
                                    values,
                                    NotePad.Notes.COLUMN_NAME_CATEGORY + " = ? AND ("
                                            + NotePad.Notes.COLUMN_NAME_STATUS + " IS NULL OR "
                                            + NotePad.Notes.COLUMN_NAME_STATUS + " = "
                                            + NotePad.Notes.STATUS_ACTIVE + ")",
                                    new String[] { categoryName }
                            );
                        }
                        Toast.makeText(activity,
                                activity.getString(R.string.notebook_deleted_toast, categoryName),
                                Toast.LENGTH_SHORT).show();
                        if (callback != null) {
                            callback.onDeleted(categoryName);
                        }
                    }
                })
                .setNegativeButton(R.string.dialog_delete_cancel, null)
                .show();
    }

    /**
     * 创建白色圆角分组卡片容器。
     *
     * @param context 上下文对象
     * @return 带圆角与浅灰边框的垂直线性容器
     */
    private static LinearLayout createCardContainer(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(UiInsetsHelper.dpToPx(context, 14f));
        bg.setColor(0xFFFFFFFF);
        int strokeWidth = Math.max(1, UiInsetsHelper.dpToPx(context, 1f));
        bg.setStroke(strokeWidth, 0xFFE2E8F0);
        card.setBackground(bg);
        card.setPadding(strokeWidth, strokeWidth, strokeWidth, strokeWidth);
        card.setClipToOutline(true);
        return card;
    }

    /**
     * 创建分组卡片内部的细分割线视图。
     *
     * @param context 上下文对象
     * @return 1px 以上的横向细线视图
     */
    private static View createHairline(Context context) {
        View line = new View(context);
        line.setBackgroundColor(0xFFF1F5F9);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.max(1, UiInsetsHelper.dpToPx(context, 1f)));
        int marginH = UiInsetsHelper.dpToPx(context, 14f);
        lp.leftMargin = marginH;
        lp.rightMargin = marginH;
        line.setLayoutParams(lp);
        return line;
    }

    /**
     * 创建笔记本或工作区列表行（保证至少 48dp 触控高度）。
     *
     * @param context         上下文对象
     * @param title           行标题（含图标前缀）
     * @param count           右侧展示的笔记数量
     * @param isSelected      当前是否处于选中高亮态
     * @param onClickListener 点击事件监听
     * @return 构建完成的可点击行视图
     */
    private static LinearLayout createHubRow(Context context,
                                             String title,
                                             int count,
                                             boolean isSelected,
                                             View.OnClickListener onClickListener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(UiInsetsHelper.dpToPx(context, 48f));
        int padH = UiInsetsHelper.dpToPx(context, 14f);
        int padV = UiInsetsHelper.dpToPx(context, 12f);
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
