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
import android.view.MotionEvent;
import android.view.View;

import com.example.android.notepad.R;
import com.example.android.notepad.data.NoteStatsHelper;

/**
 * Pure Canvas GitHub-style contribution heatmap (16 weeks x 7 days = 112 days).
 * Adheres strictly to zero-allocation onDraw discipline for smooth scrolling and rendering.
 */
public class HeatmapView extends View {

    public interface OnHeatmapDayClickListener {
        /**
         * Called when a specific calendar day cell is selected.
         */
        void onDaySelected(long dayStartMs, long dayEndMs, String dateKey, int count);

        /**
         * Called when the active day selection is cleared.
         */
        void onSelectionCleared();
    }

    private static final int COLS = NoteStatsHelper.WEEKS; // 16
    private static final int ROWS = NoteStatsHelper.DAYS_PER_WEEK; // 7

    private static final int[] EMERALD_PALETTE = new int[] {
            0xFFEBEDF0, // Level 0: 0 edits (subtle gray)
            0xFF9BE9A8, // Level 1: 1 edit (light emerald)
            0xFF40C463, // Level 2: 2-3 edits (medium emerald)
            0xFF30A14E, // Level 3: 4-5 edits (rich emerald)
            0xFF216E39  // Level 4: 6+ edits (deep emerald)
    };

    private static final String[] WEEKDAY_LABELS = new String[] {
            "日", "一", "二", "三", "四", "五", "六"
    };

    // Pre-allocated drawing primitives (zero new allocations in onDraw)
    private final Paint mCellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSelectionStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLegendTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mCellRect = new RectF();

    private NoteStatsHelper.DayCell[] mCells;
    private OnHeatmapDayClickListener mListener;
    private int mSelectedCellIndex = -1;

    private float mDensity = 1.0f;
    private float mCellSize = 0f;
    private float mCellSpacing = 0f;
    private float mCornerRadius = 0f;
    private float mLeftLabelWidth = 0f;
    private float mRightStrokeBuffer = 0f;
    private float mTopOffset = 0f;

    private float mTouchDownX = 0f;
    private float mTouchDownY = 0f;
    private String mLegendLow = "低";
    private String mLegendHigh = "高";

    public HeatmapView(Context context) {
        super(context);
        init();
    }

    public HeatmapView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public HeatmapView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        mDensity = getResources().getDisplayMetrics().density;
        mCellSpacing = 3f * mDensity;
        mCornerRadius = 2f * mDensity;
        mLeftLabelWidth = 18f * mDensity;
        mRightStrokeBuffer = 4f * mDensity;
        mTopOffset = 4f * mDensity;

        mSelectionStrokePaint.setStyle(Paint.Style.STROKE);
        mSelectionStrokePaint.setStrokeWidth(2f * mDensity);
        mSelectionStrokePaint.setColor(0xFF2563EB); // Royal blue selection highlight

        mLabelPaint.setColor(0xFF86909C);
        mLabelPaint.setTextSize(10f * mDensity);

        mLegendTextPaint.setColor(0xFF94A3B8);
        mLegendTextPaint.setTextSize(10f * mDensity);

        mLegendLow = getResources().getString(R.string.insights_heatmap_low);
        mLegendHigh = getResources().getString(R.string.insights_heatmap_high);
    }

    public void setOnHeatmapDayClickListener(OnHeatmapDayClickListener listener) {
        mListener = listener;
    }

    public void setDayCells(NoteStatsHelper.DayCell[] cells) {
        mCells = cells;
        invalidate();
    }

    public void clearSelection() {
        if (mSelectedCellIndex != -1) {
            mSelectedCellIndex = -1;
            invalidate();
            if (mListener != null) {
                mListener.onSelectionCleared();
            }
        }
    }

    public void clearSelectionSilently() {
        if (mSelectedCellIndex != -1) {
            mSelectedCellIndex = -1;
            invalidate();
        }
    }

    public void setSelectedCellIndexSilently(int index) {
        if (mCells != null && index >= 0 && index < mCells.length) {
            mSelectedCellIndex = index;
            invalidate();
        }
    }

    public int getSelectedCellIndex() {
        return mSelectedCellIndex;
    }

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
            width = (int) (320 * mDensity);
        }

        int paddingH = getPaddingLeft() + getPaddingRight();
        float availableWidth = width - paddingH - mLeftLabelWidth - mRightStrokeBuffer;
        // 16 columns and 15 gaps
        mCellSize = Math.max(6f * mDensity, (availableWidth - (COLS - 1) * mCellSpacing) / COLS);

        // 7 rows + legend row
        float gridHeight = mTopOffset + (ROWS * mCellSize) + ((ROWS - 1) * mCellSpacing);
        float legendHeight = 18f * mDensity;
        int desiredHeight = (int) (gridHeight + legendHeight + getPaddingTop() + getPaddingBottom());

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

        // Draw weekday labels (e.g. Mon=1, Wed=3, Fri=5)
        for (int r = 1; r < ROWS; r += 2) {
            float y = startY + r * (mCellSize + mCellSpacing) + mCellSize * 0.75f;
            canvas.drawText(WEEKDAY_LABELS[r], getPaddingLeft() + 2f * mDensity, y, mLabelPaint);
        }

        // Draw the 112 cells (skip spillover cells with col < 0)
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

            // If selected, draw outline stroke
            if (i == mSelectedCellIndex) {
                canvas.drawRoundRect(mCellRect, mCornerRadius, mCornerRadius, mSelectionStrokePaint);
            }
        }

        // Draw legend at bottom
        float legendY = startY + (ROWS * (mCellSize + mCellSpacing)) + 14f * mDensity;
        float legendRight = getWidth() - getPaddingRight() - mRightStrokeBuffer;
        float highLabelWidth = mLegendTextPaint.measureText(mLegendHigh);
        float lowLabelWidth = mLegendTextPaint.measureText(mLegendLow);

        // Draw "More" label
        canvas.drawText(mLegendHigh, legendRight - highLabelWidth, legendY, mLegendTextPaint);

        float currentLegendX = legendRight - highLabelWidth - (4f * mDensity);
        for (int lvl = EMERALD_PALETTE.length - 1; lvl >= 0; lvl--) {
            currentLegendX -= (mCellSize * 0.85f + 3f * mDensity);
            mCellRect.set(currentLegendX, legendY - mCellSize * 0.7f,
                    currentLegendX + mCellSize * 0.85f, legendY + mCellSize * 0.15f);
            mCellPaint.setColor(EMERALD_PALETTE[lvl]);
            canvas.drawRoundRect(mCellRect, mCornerRadius * 0.8f, mCornerRadius * 0.8f, mCellPaint);
        }

        // Draw "Less" label
        canvas.drawText(mLegendLow, currentLegendX - lowLabelWidth - (4f * mDensity), legendY, mLegendTextPaint);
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
                float touchSlop = 10f * mDensity;
                if (dx <= touchSlop && dy <= touchSlop) {
                    performClick();
                    handleTap(event.getX(), event.getY());
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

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

        // Find cell with this col and row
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
            // Deselect
            mSelectedCellIndex = -1;
            invalidate();
            if (mListener != null) {
                mListener.onSelectionCleared();
            }
        } else {
            // Select new cell
            mSelectedCellIndex = clickedIndex;
            invalidate();
            if (mListener != null) {
                NoteStatsHelper.DayCell cell = mCells[clickedIndex];
                mListener.onDaySelected(cell.startMs, cell.endMs, cell.dateKey, cell.count);
            }
        }
    }
}
