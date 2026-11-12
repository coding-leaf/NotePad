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
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.android.notepad.R;

/**
 * Memora-inspired floating capsule dock for multi-select batch actions.
 */
public class BatchActionBarView extends LinearLayout {

    public interface OnBatchActionListener {
        void onSelectAllClicked();
        void onArchiveClicked();
        void onColorClicked();
        void onDeleteClicked();
        void onCloseClicked();
    }

    private TextView mCountText;
    private TextView mBtnSelectAll;
    private TextView mBtnArchive;
    private TextView mBtnColor;
    private TextView mBtnDelete;
    private TextView mBtnClose;

    private OnBatchActionListener mListener;
    private boolean mAllSelected = false;

    public BatchActionBarView(Context context) {
        super(context);
        init(context);
    }

    public BatchActionBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public BatchActionBarView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = getResources().getDisplayMetrics().density;

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        int padH = (int) (14 * density);
        int padV = (int) (8 * density);
        setPadding(padH, padV, padH, padV);

        // Capsule background with dark slate color and subtle translucent shadow ring
        GradientDrawable capsuleBg = new GradientDrawable();
        capsuleBg.setShape(GradientDrawable.RECTANGLE);
        capsuleBg.setCornerRadius(28 * density);
        capsuleBg.setColor(0xEE0F172A); // 93% opacity dark slate
        capsuleBg.setStroke(Math.max(1, (int) (1 * density)), 0x33FFFFFF);
        setBackgroundDrawable(capsuleBg);

        // Count display
        mCountText = new TextView(context);
        mCountText.setTextColor(Color.WHITE);
        mCountText.setTextSize(13);
        mCountText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        mCountText.setText(context.getString(R.string.batch_selected_count_format, 0));
        LayoutParams countLp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f);
        mCountText.setLayoutParams(countLp);
        addView(mCountText);

        // Action buttons
        mBtnSelectAll = createActionButton(context, context.getString(R.string.batch_select_all), 0xFF93C5FD);
        mBtnSelectAll.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mListener != null) {
                    mListener.onSelectAllClicked();
                }
            }
        });
        addView(mBtnSelectAll);

        mBtnArchive = createActionButton(context, context.getString(R.string.batch_action_archive), 0xFFE2E8F0);
        mBtnArchive.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mListener != null) {
                    mListener.onArchiveClicked();
                }
            }
        });
        addView(mBtnArchive);

        mBtnColor = createActionButton(context, context.getString(R.string.batch_action_color), 0xFFE2E8F0);
        mBtnColor.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mListener != null) {
                    mListener.onColorClicked();
                }
            }
        });
        addView(mBtnColor);

        mBtnDelete = createActionButton(context, context.getString(R.string.batch_action_trash_short), 0xFFFCA5A5);
        mBtnDelete.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mListener != null) {
                    mListener.onDeleteClicked();
                }
            }
        });
        addView(mBtnDelete);

        // Close button
        mBtnClose = createActionButton(context, context.getString(R.string.batch_action_close), 0xFF94A3B8);
        mBtnClose.setTextSize(15);
        mBtnClose.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        mBtnClose.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mListener != null) {
                    mListener.onCloseClicked();
                }
            }
        });
        addView(mBtnClose);
    }

    private TextView createActionButton(Context context, String label, int textColor) {
        float density = getResources().getDisplayMetrics().density;
        TextView btn = new TextView(context);
        btn.setText(label);
        btn.setTextColor(textColor);
        btn.setTextSize(12);
        btn.setGravity(Gravity.CENTER);
        int pad = (int) (6 * density);
        btn.setPadding(pad, pad, pad, pad);
        btn.setClickable(true);
        btn.setFocusable(false);
        return btn;
    }

    public void setOnBatchActionListener(OnBatchActionListener listener) {
        mListener = listener;
    }

    public void updateSelectionState(int selectedCount, int totalCount) {
        mCountText.setText(getContext().getString(R.string.batch_selected_count_format, selectedCount));
        mAllSelected = (totalCount > 0 && selectedCount >= totalCount);
        mBtnSelectAll.setText(mAllSelected
                ? R.string.batch_deselect_all
                : R.string.batch_select_all);
    }

    /**
     * Adapts action labels based on active workspace (0=active, 1=archived, 2=trashed).
     */
    public void setWorkspaceMode(int workspaceMode) {
        if (workspaceMode == 1) { // Archived
            mBtnArchive.setText(R.string.menu_unarchive);
            mBtnDelete.setText(R.string.batch_action_trash_short);
            mBtnColor.setVisibility(VISIBLE);
        } else if (workspaceMode == 2) { // Trashed
            mBtnArchive.setText(R.string.batch_action_restore_long);
            mBtnDelete.setText(R.string.batch_action_delete_permanent);
            mBtnColor.setVisibility(GONE);
        } else { // Active
            mBtnArchive.setText(R.string.batch_action_archive);
            mBtnDelete.setText(R.string.batch_action_trash_short);
            mBtnColor.setVisibility(VISIBLE);
        }
    }
}
