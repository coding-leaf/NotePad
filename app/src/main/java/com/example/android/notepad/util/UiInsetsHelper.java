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

    /**
     * 编辑器软键盘（IME）显隐与底部安全区变化监听接口。
     */
    public interface ImeInsetsListener {
        /**
         * 当窗口安全区或软键盘高度发生变化时回调。
         *
         * @param imeVisible     软键盘当前是否可见
         * @param imeNetHeightPx 扣除底部导航栏后的软键盘净高度（px），不可见时为 {@code 0}
         * @param navBarBottomPx 底部系统导航栏（含手势条）高度（px）
         */
        void onImeInsetsChanged(boolean imeVisible, int imeNetHeightPx, int navBarBottomPx);
    }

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
     * 为 Activity 配置现代浅色系统栏外观、挖孔屏延伸模式及顶部 ActionBar 安全区衔接。
     * <p>
     * 兼容 API 23 至 API 37：始终启用浅色状态栏与深色状态栏/导航栏图标；
     * 在 Android 15/16（targetSdk 36 强制 Edge-to-Edge）下，主动为宿主 ActionBar 容器
     * 顶部预留状态栏与刘海安全区并填充 {@code @color/window_background}（{@code #F7F7F8}）。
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
        final int windowBgColor = activity.getResources().getColor(
                R.color.window_background, activity.getTheme());
        final int navBarLightColor = activity.getResources().getColor(
                R.color.nav_bar_light, activity.getTheme());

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

        // 配置浅色状态栏（深色文字/图标）与底部手势导航栏（浅色底配深色图标）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(mask, mask);
            }
            if (Build.VERSION.SDK_INT < 35) {
                window.setStatusBarColor(windowBgColor);
                window.setNavigationBarColor(navBarLightColor);
            }
        } else {
            int flags = decorView.getSystemUiVisibility();
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                window.setNavigationBarColor(navBarLightColor);
            }
            decorView.setSystemUiVisibility(flags);
            window.setStatusBarColor(windowBgColor);
        }

        // Android 15/16 (API 35+) 强制 Edge-to-Edge 下，为宿主 ActionBar 容器衔接顶部状态栏安全区
        if (Build.VERSION.SDK_INT >= 35) {
            View contentView = activity.findViewById(android.R.id.content);
            if (contentView != null) {
                ViewParent parent = contentView.getParent();
                if (parent instanceof ViewGroup && parent != decorView) {
                    final ViewGroup actionBarHost = (ViewGroup) parent;
                    final int[] baseHostPad = captureBasePadding(actionBarHost);

                    actionBarHost.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                        @Override
                        public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                            Insets barAndCutout = insets.getInsets(
                                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                            // 仅在顶部预留状态栏高度并涂与画布一致的 #F7F7F8 浅底色
                            v.setPadding(
                                    baseHostPad[0],
                                    baseHostPad[1] + barAndCutout.top,
                                    baseHostPad[2],
                                    baseHostPad[3]);
                            if (barAndCutout.top > 0) {
                                v.setBackgroundColor(windowBgColor);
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
     * 为采用无 ActionBar 浅色一体化顶栏的页面配置浅色系统栏背景与深色状态栏/导航栏图标。
     * <p>
     * 兼容 API 23 至 API 37：API 30+ 使用 {@link WindowInsetsController} 开启浅色系统栏深色图标，
     * API 23–29 通过 {@link View#SYSTEM_UI_FLAG_LIGHT_STATUS_BAR} 同步状态栏底色与深色图标。
     *
     * @param activity        目标 Activity 实例
     * @param backgroundColor 与顶栏衔接的浅色背景 ARGB 色值
     */
    @SuppressWarnings("deprecation")
    public static void configureLightSystemBars(final Activity activity, final int backgroundColor) {
        if (activity == null || activity.getWindow() == null) {
            return;
        }
        final Window window = activity.getWindow();
        final View decorView = window.getDecorView();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = window.getAttributes();
            if (lp.layoutInDisplayCutoutMode
                    != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                window.setAttributes(lp);
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(mask, mask);
            }
            if (Build.VERSION.SDK_INT < 35) {
                window.setStatusBarColor(backgroundColor);
                window.setNavigationBarColor(backgroundColor);
            }
        } else {
            int flags = decorView.getSystemUiVisibility();
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                window.setNavigationBarColor(backgroundColor);
            }
            decorView.setSystemUiVisibility(flags);
            window.setStatusBarColor(backgroundColor);
        }
    }

    /**
     * 为编辑器根布局、自定义顶栏及底部工具栏容器动态分发系统栏与软键盘（IME）安全区，
     * 并在每次变化时通过 {@link ImeInsetsListener} 精准上报软键盘显隐状态与净高度。
     * <p>
     * 所有视图均在首次回调前记录 XML 原始 padding 作为基准，绝不重复累加。
     *
     * @param rootView        编辑器根容器（负责水平安全区避让）
     * @param topBar          自定义顶栏容器（负责顶部状态栏与挖孔区 padding，背景可自然延伸至状态栏下方）
     * @param bottomContainer 底部工具栏/面板外层容器（默认避让导航栏与软键盘高度）
     * @param listener        可选的软键盘显隐与净高度变化回调
     */
    @SuppressWarnings("deprecation")
    public static void applyEditorRootInsets(final View rootView,
                                             final View topBar,
                                             final View bottomContainer,
                                             final ImeInsetsListener listener) {
        if (rootView == null) {
            return;
        }
        final int[] baseRootPad = captureBasePadding(rootView);
        final int[] baseTopPad = (topBar != null) ? captureBasePadding(topBar) : null;
        final int[] baseBottomPad = (bottomContainer != null) ? captureBasePadding(bottomContainer) : null;
        final int[] baseNavBottomLegacy = new int[] { -1 };
        final int imeThresholdPx = dpToPx(rootView.getContext(), 120f);

        rootView.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int leftInset;
                int topInset;
                int rightInset;
                int navBarBottomPx;
                int imeNetHeightPx;
                boolean imeVisible;

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Insets sysCutout = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    Insets imeInsets = insets.getInsets(WindowInsets.Type.ime());
                    leftInset = sysCutout.left;
                    topInset = sysCutout.top;
                    rightInset = sysCutout.right;
                    navBarBottomPx = sysCutout.bottom;
                    imeVisible = insets.isVisible(WindowInsets.Type.ime())
                            && imeInsets.bottom > navBarBottomPx;
                    imeNetHeightPx = imeVisible ? Math.max(0, imeInsets.bottom - navBarBottomPx) : 0;
                } else {
                    Rect safe = extractSafeInsets(insets, true);
                    leftInset = safe.left;
                    topInset = safe.top;
                    rightInset = safe.right;
                    int rawBottom = safe.bottom;
                    if (rawBottom < imeThresholdPx) {
                        baseNavBottomLegacy[0] = rawBottom;
                    } else if (baseNavBottomLegacy[0] < 0) {
                        baseNavBottomLegacy[0] = 0;
                    }
                    int baselineNav = Math.max(0, baseNavBottomLegacy[0]);
                    imeVisible = rawBottom >= imeThresholdPx && (rawBottom - baselineNav) >= imeThresholdPx;
                    navBarBottomPx = imeVisible ? baselineNav : rawBottom;
                    imeNetHeightPx = imeVisible ? Math.max(0, rawBottom - navBarBottomPx) : 0;
                }

                // 根视图承担左右安全区；若未传入独立顶栏则顺带承担顶部状态栏避让（四边判重避免无意义重排）
                setPaddingIfChanged(
                        v,
                        baseRootPad[0] + leftInset,
                        baseRootPad[1] + (topBar == null ? topInset : 0),
                        baseRootPad[2] + rightInset,
                        baseRootPad[3]);

                if (topBar != null && baseTopPad != null) {
                    setPaddingIfChanged(
                            topBar,
                            baseTopPad[0],
                            baseTopPad[1] + topInset,
                            baseTopPad[2],
                            baseTopPad[3]);
                }

                // 当调用方注册了 listener 时，由调用方统一协调三态底部容器内边距，避免同帧双重 setPadding
                if (listener == null && bottomContainer != null && baseBottomPad != null) {
                    setPaddingIfChanged(
                            bottomContainer,
                            baseBottomPad[0],
                            baseBottomPad[1],
                            baseBottomPad[2],
                            baseBottomPad[3] + navBarBottomPx + imeNetHeightPx);
                }

                if (listener != null) {
                    listener.onImeInsetsChanged(imeVisible, imeNetHeightPx, navBarBottomPx);
                }
                return insets;
            }
        });
        requestApplyInsetsWhenReady(rootView);
    }

    /**
     * 仅当目标视图的四边内边距与现有值不同时才调用 {@link View#setPadding(int, int, int, int)}，
     * 避免 IME 动画逐帧 Insets 回调触发不必要的 {@code requestLayout()}。
     *
     * @param view   目标视图
     * @param left   目标左内边距（px）
     * @param top    目标上内边距（px）
     * @param right  目标右内边距（px）
     * @param bottom 目标下内边距（px）
     */
    private static void setPaddingIfChanged(View view, int left, int top, int right, int bottom) {
        if (view == null) {
            return;
        }
        if (view.getPaddingLeft() != left
                || view.getPaddingTop() != top
                || view.getPaddingRight() != right
                || view.getPaddingBottom() != bottom) {
            view.setPadding(left, top, right, bottom);
        }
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
