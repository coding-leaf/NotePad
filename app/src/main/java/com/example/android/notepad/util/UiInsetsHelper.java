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

package com.example.android.notepad.util;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Insets;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.WindowMetrics;

import com.example.android.notepad.R;

/**
 * 现代屏幕与系统栏适配工具类。
 * <p>
 * 遵循纯 Android Platform SDK（零 AndroidX 依赖）与 KISS 原则，集中处理以下能力：
 * <ul>
 *     <li>dp 到 px 的像素换算（消除各 UI 类重复的 density 乘算）；</li>
 *     <li>状态栏、导航栏与刘海/挖孔屏（DisplayCutout）在各 API 版本下的外观配置；</li>
 *     <li>Android 15/16（API 35+）强制 Edge-to-Edge 下顶部 ActionBar 与状态栏安全区衔接；</li>
 *     <li>根容器、滚动列表、底部悬浮控件与软键盘（IME）的 WindowInsets 动态避让（防重复叠加）；</li>
 *     <li>自定义弹窗在竖屏、横屏及平板大屏下的响应式宽高限制与防裁切。</li>
 * </ul>
 */
public final class UiInsetsHelper {

    private UiInsetsHelper() {
    }

    /**
     * 将密度无关像素（dp）换算为当前屏幕物理像素（px）。
     *
     * @param context 上下文对象，为 {@code null} 时按 1.0 密度兜底
     * @param dp      需要转换的 dp 数值
     * @return 四舍五入后的像素整数值
     */
    public static int dpToPx(Context context, float dp) {
        if (context == null || context.getResources() == null) {
            return Math.round(dp);
        }
        float density = context.getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }

    /**
     * 为 Activity 配置现代系统栏外观、挖孔屏延伸模式及顶部 ActionBar 安全区衔接。
     * <p>
     * 在 Android 15/16（targetSdk 36 强制 Edge-to-Edge）下，主动为宿主 ActionBar 容器
     * 顶部预留状态栏与刘海安全区并填充深蓝背景，同时保持白色状态栏图标与浅色底部的深色手势栏图标。
     *
     * @param activity 目标 Activity 实例，为 {@code null} 或无 Window 时直接返回
     */
    @SuppressWarnings("deprecation")
    public static void configureModernSystemBars(final Activity activity) {
        if (activity == null || activity.getWindow() == null) {
            return;
        }
        final Window window = activity.getWindow();
        final View decorView = window.getDecorView();

        // API 28+ 启用 shortEdges，使页面背景与状态栏自然延伸至刘海/挖孔区
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = window.getAttributes();
            if (lp.layoutInDisplayCutoutMode
                    != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                window.setAttributes(lp);
            }
        }

        // 配置状态栏（深蓝背景配白色图标）与底部手势导航栏（浅色底部配深色图标）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                // 清除 LIGHT_STATUS_BARS 保持状态栏白色文字/图标；开启 LIGHT_NAVIGATION_BARS 保持底部深色图标
                controller.setSystemBarsAppearance(
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
            if (Build.VERSION.SDK_INT < 35) {
                window.setNavigationBarColor(
                        activity.getResources().getColor(R.color.nav_bar_light, activity.getTheme()));
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            int flags = decorView.getSystemUiVisibility();
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decorView.setSystemUiVisibility(flags);
            window.setNavigationBarColor(
                    activity.getResources().getColor(R.color.nav_bar_light, activity.getTheme()));
        }

        // Android 15/16 (API 35+) 强制 Edge-to-Edge 下，为宿主 ActionBar 容器衔接顶部状态栏安全区
        if (Build.VERSION.SDK_INT >= 35) {
            View contentView = activity.findViewById(android.R.id.content);
            if (contentView != null) {
                ViewParent parent = contentView.getParent();
                if (parent instanceof ViewGroup && parent != decorView) {
                    final ViewGroup actionBarHost = (ViewGroup) parent;
                    final int[] baseHostPad = captureBasePadding(actionBarHost);
                    final int primaryDarkColor = activity.getResources().getColor(
                            R.color.primary_dark, activity.getTheme());

                    actionBarHost.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                        @Override
                        public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                            Insets barAndCutout = insets.getInsets(
                                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                            // 仅在顶部预留状态栏高度并涂深蓝底色，避免左右/底部出现深蓝边框
                            v.setPadding(
                                    baseHostPad[0],
                                    baseHostPad[1] + barAndCutout.top,
                                    baseHostPad[2],
                                    baseHostPad[3]);
                            if (barAndCutout.top > 0) {
                                v.setBackgroundColor(primaryDarkColor);
                            }

                            // 同步为 ActionBar 自身增加左右安全区缩进，防止横屏挖孔或侧边导航栏遮挡标题/菜单
                            for (int i = 0; i < actionBarHost.getChildCount(); i++) {
                                View child = actionBarHost.getChildAt(i);
                                if (child.getId() != android.R.id.content) {
                                    int[] childBase = captureBasePadding(child);
                                    child.setPadding(
                                            childBase[0] + barAndCutout.left,
                                            childBase[1],
                                            childBase[2] + barAndCutout.right,
                                            childBase[3]);
                                }
                            }
                            return insets;
                        }
                    });
                    requestApplyInsetsWhenReady(actionBarHost);
                }
            }
        }
    }

    /**
     * 为指定根容器动态应用系统栏、挖孔区及可选软键盘（IME）的内边距安全区。
     * <p>
     * 首次绑定时会快照视图在 XML 中声明的原始 padding 作为基准，后续多次 WindowInsets 回调
     * 均基于该基准重新计算，绝不累加重复留白。
     *
     * @param rootView        需要避让系统区域的根容器视图
     * @param applyTop        是否应用顶部状态栏/刘海内边距（已有 ActionBar 承载顶部时应传 {@code false}）
     * @param applyBottom     是否应用底部导航栏（或含 IME）内边距
     * @param applyHorizontal 是否应用左右系统栏与挖孔屏内边距（适配横屏导航栏与摄像头挖孔）
     * @param includeIme      当 {@code applyBottom} 为 {@code true} 时，底部是否同时响应软键盘高度
     */
    public static void applyRootInsets(final View rootView,
                                       final boolean applyTop,
                                       final boolean applyBottom,
                                       final boolean applyHorizontal,
                                       final boolean includeIme) {
        if (rootView == null) {
            return;
        }
        final int[] basePad = captureBasePadding(rootView);
        rootView.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                Rect safe = extractSafeInsets(insets, includeIme);
                int left = basePad[0] + (applyHorizontal ? safe.left : 0);
                int top = basePad[1] + (applyTop ? safe.top : 0);
                int right = basePad[2] + (applyHorizontal ? safe.right : 0);
                int bottom = basePad[3] + (applyBottom ? safe.bottom : 0);
                v.setPadding(left, top, right, bottom);
                return insets;
            }
        });
        requestApplyInsetsWhenReady(rootView);
    }

    /**
     * 为底部悬浮控件（如悬浮新增按钮 FAB、多选批量操作胶囊栏）应用底部与水平外边距避让。
     * <p>
     * 以控件在布局 XML 中原有的 {@code MarginLayoutParams} 作为基准，动态叠加底部手势导航条
     * 与横屏侧边导航栏/挖孔区宽度，避免悬浮控件被系统导航区遮挡。
     *
     * @param view 需要调整外边距的底部悬浮控件
     */
    public static void applyBottomMarginInset(final View view) {
        if (view == null || !(view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
            return;
        }
        final int[] baseMargins = captureBaseMargins(view);
        view.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                Rect safe = extractSafeInsets(insets, false);
                ViewGroup.LayoutParams rawLp = v.getLayoutParams();
                if (rawLp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) rawLp;
                    int targetLeft = baseMargins[0] + safe.left;
                    int targetTop = baseMargins[1];
                    int targetRight = baseMargins[2] + safe.right;
                    int targetBottom = baseMargins[3] + safe.bottom;
                    if (lp.leftMargin != targetLeft
                            || lp.topMargin != targetTop
                            || lp.rightMargin != targetRight
                            || lp.bottomMargin != targetBottom) {
                        lp.setMargins(targetLeft, targetTop, targetRight, targetBottom);
                        v.setLayoutParams(lp);
                    }
                }
                return insets;
            }
        });
        requestApplyInsetsWhenReady(view);
    }

    /**
     * 为滚动列表（如 {@code ListView}）应用底部内边距避让。
     * <p>
     * 配合 {@code clipToPadding="false"} 使用，可让列表内容流畅滚过手势条区域，同时保证最后一条
     * 笔记卡片能够完整滚动到安全区上方不被遮挡（水平安全区由外层内容容器统一承担）。
     *
     * @param scrollView 需要应用底部安全内边距的滚动容器
     */
    public static void applyBottomPaddingInset(final View scrollView) {
        applyRootInsets(scrollView, false, true, false, false);
    }

    /**
     * 为自定义弹窗应用跨屏幕尺寸、横竖屏与平板适配的响应式窗口宽高上限。
     * <p>
     * 基于扣除系统栏后的安全视口尺寸，限制最大宽度不超过 {@code maxWidthDp}，并在内容高度
     * 超过安全高度比例 {@code maxHeightFraction} 时自动封顶窗口高度，配合内部滚动避免横屏裁切。
     *
     * @param dialog            已执行 {@code setContentView} 的目标 Dialog
     * @param widthFraction     占安全视口宽度的比例（如 {@code 0.92f}）
     * @param maxWidthDp        弹窗最大宽度上限（dp，如 {@code 520}）
     * @param maxHeightFraction 占安全视口高度的最大比例（如 {@code 0.85f}，小于等于 0 时不封顶高度）
     */
    public static void applyResponsiveDialogWindow(final Dialog dialog,
                                                   final float widthFraction,
                                                   final int maxWidthDp,
                                                   final float maxHeightFraction) {
        if (dialog == null || dialog.getWindow() == null) {
            return;
        }
        final Window window = dialog.getWindow();
        final Context context = dialog.getContext();
        final int availWidth = getSafeViewportWidthPx(context);
        final int availHeight = getSafeViewportHeightPx(context);

        final int maxWidthPx = (maxWidthDp > 0)
                ? dpToPx(context, maxWidthDp)
                : context.getResources().getDimensionPixelSize(R.dimen.dialog_max_width);
        final int targetWidth = Math.max(
                dpToPx(context, 280),
                Math.min(Math.round(availWidth * widthFraction), maxWidthPx));
        final int maxHeightPx = (maxHeightFraction > 0f && maxHeightFraction <= 1f)
                ? Math.round(availHeight * maxHeightFraction)
                : WindowManager.LayoutParams.WRAP_CONTENT;

        window.setLayout(targetWidth, WindowManager.LayoutParams.WRAP_CONTENT);

        if (maxHeightPx > 0) {
            final View decorView = window.getDecorView();
            decorView.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                           int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    int currentHeight = bottom - top;
                    WindowManager.LayoutParams attrs = window.getAttributes();
                    if (currentHeight > maxHeightPx && attrs.height != maxHeightPx) {
                        window.setLayout(targetWidth, maxHeightPx);
                    }
                }
            });
        }
    }

    /**
     * 获取扣除系统栏与挖孔安全区后的可用窗口宽度（px）。
     *
     * @param context 上下文对象
     * @return 安全可用宽度像素值
     */
    public static int getSafeViewportWidthPx(Context context) {
        if (context == null) {
            return 0;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null) {
                WindowMetrics metrics = wm.getCurrentWindowMetrics();
                Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                return Math.max(0, metrics.getBounds().width() - insets.left - insets.right);
            }
        }
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        return dm.widthPixels;
    }

    /**
     * 获取扣除系统栏与挖孔安全区后的可用窗口高度（px）。
     *
     * @param context 上下文对象
     * @return 安全可用高度像素值
     */
    public static int getSafeViewportHeightPx(Context context) {
        if (context == null) {
            return 0;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null) {
                WindowMetrics metrics = wm.getCurrentWindowMetrics();
                Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                return Math.max(0, metrics.getBounds().height() - insets.top - insets.bottom);
            }
        }
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        return dm.heightPixels;
    }

    /**
     * 提取当前 {@link WindowInsets} 中的系统栏与刘海/挖孔安全内边距（不含 IME）。
     *
     * @param insets 系统分发的窗口插槽对象
     * @return 四边安全内边距矩形（px）；若 {@code insets} 为 {@code null} 则返回全 0 矩形
     */
    public static Rect getSafeWindowInsets(WindowInsets insets) {
        if (insets == null) {
            return new Rect();
        }
        return extractSafeInsets(insets, false);
    }

    /**
     * 分版本提取统一的系统栏、挖孔区（及可选 IME）安全内边距矩形。
     */
    @SuppressWarnings("deprecation")
    private static Rect extractSafeInsets(WindowInsets insets, boolean includeIme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Insets sysCutout = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            int bottom = sysCutout.bottom;
            if (includeIme) {
                Insets imeInsets = insets.getInsets(WindowInsets.Type.ime());
                bottom = Math.max(bottom, imeInsets.bottom);
            }
            return new Rect(sysCutout.left, sysCutout.top, sysCutout.right, bottom);
        }

        int left = insets.getSystemWindowInsetLeft();
        int top = insets.getSystemWindowInsetTop();
        int right = insets.getSystemWindowInsetRight();
        int bottom = insets.getSystemWindowInsetBottom();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            DisplayCutout cutout = insets.getDisplayCutout();
            if (cutout != null) {
                left = Math.max(left, cutout.getSafeInsetLeft());
                top = Math.max(top, cutout.getSafeInsetTop());
                right = Math.max(right, cutout.getSafeInsetRight());
                bottom = Math.max(bottom, cutout.getSafeInsetBottom());
            }
        }
        return new Rect(left, top, right, bottom);
    }

    /**
     * 仅在首次调用时记录视图的原始四边 padding，防止多次分发 insets 后叠加偏移。
     */
    private static int[] captureBasePadding(View view) {
        Object tag = view.getTag(R.id.tag_base_padding);
        if (tag instanceof int[]) {
            return (int[]) tag;
        }
        int[] base = new int[] {
                view.getPaddingLeft(),
                view.getPaddingTop(),
                view.getPaddingRight(),
                view.getPaddingBottom()
        };
        view.setTag(R.id.tag_base_padding, base);
        return base;
    }

    /**
     * 仅在首次调用时记录视图的原始四边 margin，防止多次分发 insets 后叠加偏移。
     */
    private static int[] captureBaseMargins(View view) {
        Object tag = view.getTag(R.id.tag_base_margins);
        if (tag instanceof int[]) {
            return (int[]) tag;
        }
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        int[] base = new int[] {
                lp.leftMargin,
                lp.topMargin,
                lp.rightMargin,
                lp.bottomMargin
        };
        view.setTag(R.id.tag_base_margins, base);
        return base;
    }

    /**
     * 若视图已挂载窗口则立即请求分发 insets；若尚未挂载则在挂载时触发一次分发。
     */
    private static void requestApplyInsetsWhenReady(final View view) {
        if (view.isAttachedToWindow()) {
            view.requestApplyInsets();
        } else {
            view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    v.removeOnAttachStateChangeListener(this);
                    v.requestApplyInsets();
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                }
            });
        }
    }
}
