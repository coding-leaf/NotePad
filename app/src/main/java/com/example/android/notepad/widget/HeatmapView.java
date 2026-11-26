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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import com.example.android.notepad.R;
import com.example.android.notepad.data.NoteStatsHelper;
import com.example.android.notepad.util.UiInsetsHelper;

/**
 * 纯 Canvas 绘制的 16 周 × 7 天（共 112 天）记录贡献热力图自定义视图。
 * <p>
 * 遵循 {@code onDraw} 零内存分配原则（所有 {@link Paint} 与 {@link RectF} 均为预分配成员），
 * 支持点击日期格高亮选中与反向筛选笔记，并基于当前字体缩放比例动态计算左侧星期标签宽度，
 * 避免系统大字号模式下文字被截断或与日期格重叠。
 */
public class HeatmapView extends View {

    /**
     * 热力图日期格点击回调接口，由 {@link InsightsHeatmapDialog} 监听响应。
     */
    public interface OnHeatmapDayClickListener {
        /**
         * 当用户点击选中某个具体日期格时触发。
         *
         * @param dayStartMs 该日零点起始时间戳（毫秒）
         * @param dayEndMs   该日末尾结束时间戳（毫秒）
         * @param dateKey    格式化日期键（如 {@code 2026-11-23}）
         * @param count      该日编辑/记录的笔记数量
         */
        void onDaySelected(long dayStartMs, long dayEndMs, String dateKey, int count);

        /**
         * 当用户再次点击已选日期格取消选中时触发。
         */
        void onSelectionCleared();
    }

    private static final int COLS = NoteStatsHelper.WEEKS; // 16 列周次
    private static final int ROWS = NoteStatsHelper.DAYS_PER_WEEK; // 7 行星期

    private static final int[] EMERALD_PALETTE = new int[] {
            0xFFECEEF2, // 0 级：无记录（柔和浅灰）
            0xFFBBF7D0, // 1 级：1 条记录（浅翠绿）
            0xFF4ADE80, // 2 级：2-3 条记录（中翠绿）
            0xFF22C55E, // 3 级：4-5 条记录（深翠绿）
            0xFF15803D  // 4 级：6 条及以上记录（克制浓翠绿）
    };

    // 预分配绘制对象，确保 onDraw 零 GC 抖动
    private final Paint mCellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSelectionStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLegendTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mCellRect = new RectF();

    private String[] mWeekdayLabels;
    private NoteStatsHelper.DayCell[] mCells;
    private OnHeatmapDayClickListener mListener;
    private int mSelectedCellIndex = -1;

    private float mCellSize = 0f;
    private float mCellSpacing = 0f;
    private float mCornerRadius = 0f;
    private float mLeftLabelWidth = 0f;
    private float mRightStrokeBuffer = 0f;
    private float mTopOffset = 0f;
    private float mLegendHeight = 0f;

    private float mTouchDownX = 0f;
    private float mTouchDownY = 0f;
    private String mLegendLow = "";
    private String mLegendHigh = "";

    /**
     * 通过代码创建热力图视图。
     *
     * @param context 上下文对象
     */
    public HeatmapView(Context context) {
        super(context);
        init(context);
    }

    /**
     * 从 XML 布局创建热力图视图。
     *
     * @param context 上下文对象
     * @param attrs   XML 属性集
     */
    public HeatmapView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    /**
     * 从 XML 布局并带默认样式创建热力图视图。
     *
     * @param context      上下文对象
     * @param attrs        XML 属性集
     * @param defStyleAttr 默认样式属性资源 ID
     */
    public HeatmapView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    /**
     * 初始化画笔、本地化星期标签与动态字号度量尺寸。
     *
     * @param context 上下文对象
     */
    private void init(Context context) {
        float density = getResources().getDisplayMetrics().density;
        mCellSpacing = UiInsetsHelper.dpToPx(context, 3f);
        mCornerRadius = 2.5f * density;
        mRightStrokeBuffer = UiInsetsHelper.dpToPx(context, 4f);
        mTopOffset = UiInsetsHelper.dpToPx(context, 4f);

        mSelectionStrokePaint.setStyle(Paint.Style.STROKE);
        mSelectionStrokePaint.setStrokeWidth(Math.max(2f, UiInsetsHelper.dpToPx(context, 2f)));
        mSelectionStrokePaint.setColor(0xFF1F1F23);

        float labelTextPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 10f, getResources().getDisplayMetrics());
        mLabelPaint.setColor(0xFF666B75);
        mLabelPaint.setTextSize(labelTextPx);

        mLegendTextPaint.setColor(0xFF999EA8);
        mLegendTextPaint.setTextSize(labelTextPx);

        mWeekdayLabels = getResources().getStringArray(R.array.heatmap_weekdays);
        mLegendLow = getResources().getString(R.string.insights_heatmap_low);
        mLegendHigh = getResources().getString(R.string.insights_heatmap_high);

        // 根据实际星期文字测量宽度计算左侧标签区，防止大字号模式下截断或压格
        float maxLabelWidth = 0f;
        for (int r = 1; r < ROWS && r < mWeekdayLabels.length; r += 2) {
            maxLabelWidth = Math.max(maxLabelWidth, mLabelPaint.measureText(mWeekdayLabels[r]));
        }
        mLeftLabelWidth = Math.max(
                UiInsetsHelper.dpToPx(context, 18f),
                maxLabelWidth + UiInsetsHelper.dpToPx(context, 6f));

        Paint.FontMetrics fm = mLegendTextPaint.getFontMetrics();
        float textHeight = fm.descent - fm.ascent;
        mLegendHeight = Math.max(
                UiInsetsHelper.dpToPx(context, 18f),
                textHeight + UiInsetsHelper.dpToPx(context, 8f));
    }

    /**
     * 注册日期格点击监听器。
     *
     * @param listener 点击回调监听实例
     */
    public void setOnHeatmapDayClickListener(OnHeatmapDayClickListener listener) {
        mListener = listener;
    }

    /**
     * 注入 112 天热力图单元格统计数据并触发重绘。
     *
     * @param cells 长度为 {@link NoteStatsHelper#TOTAL_DAYS} 的日期单元数组
     */
    public void setDayCells(NoteStatsHelper.DayCell[] cells) {
        mCells = cells;
        invalidate();
    }

    /**
     * 清除当前日期选中状态并触发 {@link OnHeatmapDayClickListener#onSelectionCleared()} 回调。
     */
    public void clearSelection() {
        if (mSelectedCellIndex != -1) {
            mSelectedCellIndex = -1;
            invalidate();
            if (mListener != null) {
                mListener.onSelectionCleared();
            }
        }
    }

    /**
     * 静默清除当前选中状态（仅重绘，不触发监听器）。
     */
    public void clearSelectionSilently() {
        if (mSelectedCellIndex != -1) {
            mSelectedCellIndex = -1;
            invalidate();
        }
    }

    /**
     * 静默设置选中单元格索引（仅重绘，用于弹窗打开时同步外部已激活日期）。
     *
     * @param index 目标日期格在数组中的下标（0 到 {@code length - 1}）
     */
    public void setSelectedCellIndexSilently(int index) {
        if (mCells != null && index >= 0 && index < mCells.length) {
            mSelectedCellIndex = index;
            invalidate();
        }
    }

    /**
     * 获取当前选中的日期格下标。
     *
     * @return 已选索引，未选中时返回 {@code -1}
     */
    public int getSelectedCellIndex() {
        return mSelectedCellIndex;
    }

    /**
     * 获取当前选中的日期格数据对象。
     *
     * @return 选中的 {@link NoteStatsHelper.DayCell}，未选中或数据为空时返回 {@code null}
     */
    public NoteStatsHelper.DayCell getSelectedCell() {
        if (mCells != null && mSelectedCellIndex >= 0 && mSelectedCellIndex < mCells.length) {
            return mCells[mSelectedCellIndex];
        }
        return null;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        if (width <= 0) {
            width = UiInsetsHelper.dpToPx(getContext(), 320f);
        }

        int paddingH = getPaddingLeft() + getPaddingRight();
        float availableWidth = width - paddingH - mLeftLabelWidth - mRightStrokeBuffer;
        // 16 列方块与 15 道列间距
        mCellSize = Math.max(
                UiInsetsHelper.dpToPx(getContext(), 6f),
                (availableWidth - (COLS - 1) * mCellSpacing) / COLS);

        // 7 行网格高度 + 底部图例区高度
        float gridHeight = mTopOffset + (ROWS * mCellSize) + ((ROWS - 1) * mCellSpacing);
        int desiredHeight = (int) Math.ceil(
                gridHeight + mLegendHeight + getPaddingTop() + getPaddingBottom());

        setMeasuredDimension(width, desiredHeight);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (mCells == null || mCells.length < NoteStatsHelper.TOTAL_DAYS) {
            return;
        }

        float startX = getPaddingLeft() + mLeftLabelWidth;
        float startY = getPaddingTop() + mTopOffset;
        float labelLeft = getPaddingLeft() + UiInsetsHelper.dpToPx(getContext(), 2f);

        // 绘制左侧隔行星期标签（周一、周三、周五）
        for (int r = 1; r < ROWS && mWeekdayLabels != null && r < mWeekdayLabels.length; r += 2) {
            float y = startY + r * (mCellSize + mCellSpacing) + mCellSize * 0.75f;
            canvas.drawText(mWeekdayLabels[r], labelLeft, y, mLabelPaint);
        }

        // 绘制 112 天网格方块（跳过未对齐周首的占位格）
        for (int i = 0; i < NoteStatsHelper.TOTAL_DAYS; i++) {
            NoteStatsHelper.DayCell cell = mCells[i];
            int col = cell.col;
            int row = cell.row;
            if (col < 0 || col >= COLS || row < 0 || row >= ROWS) {
                continue;
            }

            float left = startX + col * (mCellSize + mCellSpacing);
            float top = startY + row * (mCellSize + mCellSpacing);
            float right = left + mCellSize;
            float bottom = top + mCellSize;

            mCellRect.set(left, top, right, bottom);

            int level = Math.min(Math.max(cell.level, 0), EMERALD_PALETTE.length - 1);
            mCellPaint.setColor(EMERALD_PALETTE[level]);
            canvas.drawRoundRect(mCellRect, mCornerRadius, mCornerRadius, mCellPaint);

            if (i == mSelectedCellIndex) {
                canvas.drawRoundRect(mCellRect, mCornerRadius, mCornerRadius, mSelectionStrokePaint);
            }
        }

        // 绘制右下角活跃度图例（低 -> 高）
        float legendY = startY + (ROWS * (mCellSize + mCellSpacing)) + mLegendHeight * 0.75f;
        float legendRight = getWidth() - getPaddingRight() - mRightStrokeBuffer;
        float highLabelWidth = mLegendTextPaint.measureText(mLegendHigh);
        float lowLabelWidth = mLegendTextPaint.measureText(mLegendLow);
        float legendGap = UiInsetsHelper.dpToPx(getContext(), 4f);
        float legendStepGap = UiInsetsHelper.dpToPx(getContext(), 3f);

        canvas.drawText(mLegendHigh, legendRight - highLabelWidth, legendY, mLegendTextPaint);

        float currentLegendX = legendRight - highLabelWidth - legendGap;
        float legendBoxSize = mCellSize * 0.85f;
        for (int lvl = EMERALD_PALETTE.length - 1; lvl >= 0; lvl--) {
            currentLegendX -= (legendBoxSize + legendStepGap);
            mCellRect.set(currentLegendX, legendY - mCellSize * 0.7f,
                    currentLegendX + legendBoxSize, legendY + mCellSize * 0.15f);
            mCellPaint.setColor(EMERALD_PALETTE[lvl]);
            canvas.drawRoundRect(mCellRect, mCornerRadius * 0.8f, mCornerRadius * 0.8f, mCellPaint);
        }

        canvas.drawText(mLegendLow, currentLegendX - lowLabelWidth - legendGap, legendY, mLegendTextPaint);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                mTouchDownX = event.getX();
                mTouchDownY = event.getY();
                return true;

            case MotionEvent.ACTION_UP:
                float dx = Math.abs(event.getX() - mTouchDownX);
                float dy = Math.abs(event.getY() - mTouchDownY);
                float touchSlop = UiInsetsHelper.dpToPx(getContext(), 10f);
                if (dx <= touchSlop && dy <= touchSlop) {
                    performClick();
                    handleTap(event.getX(), event.getY());
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

    /**
     * 将点击坐标映射为热力图列与行，并切换对应日期格的选中态。
     *
     * @param x 触控抬起横坐标（px）
     * @param y 触控抬起纵坐标（px）
     */
    private void handleTap(float x, float y) {
        if (mCells == null || mCells.length < NoteStatsHelper.TOTAL_DAYS) {
            return;
        }

        float startX = getPaddingLeft() + mLeftLabelWidth;
        float startY = getPaddingTop() + mTopOffset;

        float relX = x - startX;
        float relY = y - startY;

        if (relX < 0 || relY < 0) {
            return;
        }

        float step = mCellSize + mCellSpacing;
        int col = (int) (relX / step);
        int row = (int) (relY / step);

        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) {
            return;
        }

        int clickedIndex = -1;
        for (int i = 0; i < NoteStatsHelper.TOTAL_DAYS; i++) {
            if (mCells[i].col == col && mCells[i].row == row) {
                clickedIndex = i;
                break;
            }
        }

        if (clickedIndex < 0) {
            return;
        }

        if (mSelectedCellIndex == clickedIndex) {
            mSelectedCellIndex = -1;
            invalidate();
            if (mListener != null) {
                mListener.onSelectionCleared();
            }
        } else {
            mSelectedCellIndex = clickedIndex;
            invalidate();
            if (mListener != null) {
                NoteStatsHelper.DayCell cell = mCells[clickedIndex];
                mListener.onDaySelected(cell.startMs, cell.endMs, cell.dateKey, cell.count);
            }
        }
    }
}
