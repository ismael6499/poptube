package com.nitsutech.poptube.ui.adapter;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Horizontal shelf LayoutManager that lets custom animated D-pad stepping control scroll
 * offsets without RecyclerView's focus-rectangle auto-scrolling fighting the glide animation.
 */
public class SmoothShelfLayoutManager extends LinearLayoutManager {

    private boolean suppressAutoHorizontalScroll = false;
    private int lastFullWidth = 0;
    private RecyclerView attachedRecycler = null;
    private final RecyclerView.OnScrollListener scrollIdleResetListener = new RecyclerView.OnScrollListener() {
        @Override
        public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
            if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                suppressAutoHorizontalScroll = false;
            }
        }
    };

    public SmoothShelfLayoutManager(Context context, int orientation, boolean reverseLayout) {
        super(context, orientation, reverseLayout);
    }

    @Override
    public void onAttachedToWindow(RecyclerView view) {
        super.onAttachedToWindow(view);
        if (attachedRecycler != view) {
            if (attachedRecycler != null) {
                attachedRecycler.removeOnScrollListener(scrollIdleResetListener);
            }
            attachedRecycler = view;
            view.addOnScrollListener(scrollIdleResetListener);
        }
    }

    @Override
    public void onDetachedFromWindow(RecyclerView view, RecyclerView.Recycler recycler) {
        if (view != null) {
            view.removeOnScrollListener(scrollIdleResetListener);
        }
        if (attachedRecycler == view) {
            attachedRecycler = null;
        }
        super.onDetachedFromWindow(view, recycler);
    }

    public void setSuppressAutoHorizontalScroll(boolean suppress) {
        this.suppressAutoHorizontalScroll = suppress;
    }

    @Override
    public void onLayoutChildren(RecyclerView.Recycler recycler, RecyclerView.State state) {
        int curWidth = getWidth();
        if (curWidth >= 900) {
            lastFullWidth = curWidth;
        }
        if (getChildCount() > 0 && lastFullWidth >= 900 && curWidth > 0 && curWidth < lastFullWidth / 2) {
            return;
        }
        super.onLayoutChildren(recycler, state);
    }

    @Override
    public boolean requestChildRectangleOnScreen(
            @NonNull RecyclerView parent,
            @NonNull View child,
            @NonNull Rect rect,
            boolean immediate
    ) {
        if (suppressAutoHorizontalScroll) {
            return false;
        }
        return super.requestChildRectangleOnScreen(parent, child, rect, immediate);
    }

    @Override
    public boolean requestChildRectangleOnScreen(
            @NonNull RecyclerView parent,
            @NonNull View child,
            @NonNull Rect rect,
            boolean immediate,
            boolean focusedChildVisible
    ) {
        if (suppressAutoHorizontalScroll) {
            return false;
        }
        return super.requestChildRectangleOnScreen(parent, child, rect, immediate, focusedChildVisible);
    }
}
