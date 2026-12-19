package com.cvapps.simplenotes;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

/** Lightweight staggered grid: each child goes into the currently shortest column. */
public class MasonryLayout extends ViewGroup {
    private final int gap;
    private int[] xs = new int[16], ys = new int[16];
    private final int[] heights = new int[3];

    public MasonryLayout(Context c) {
        this(c, null);
    }

    public MasonryLayout(Context c, AttributeSet a) {
        super(c, a);
        gap = Math.round(10 * c.getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int width = MeasureSpec.getSize(wSpec);
        float density = getResources().getDisplayMetrics().density;
        int cols = width / density >= 600 ? 3 : 2;
        int inner = width - getPaddingLeft() - getPaddingRight();
        int colW = (inner - gap * (cols - 1)) / cols;
        java.util.Arrays.fill(heights, 0);
        int n = getChildCount();
        if (xs.length < n) {
            xs = java.util.Arrays.copyOf(xs, n * 2); // grows rarely
            ys = java.util.Arrays.copyOf(ys, n * 2);
        }
        int cw = MeasureSpec.makeMeasureSpec(colW, MeasureSpec.EXACTLY);
        int ch = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < n; i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            v.measure(cw, ch);
            int col = 0;
            for (int c = 1; c < cols; c++) if (heights[c] < heights[col]) col = c;
            int visualCol = rtl ? cols - 1 - col : col;
            xs[i] = getPaddingLeft() + visualCol * (colW + gap);
            ys[i] = getPaddingTop() + heights[col];
            heights[col] += v.getMeasuredHeight() + gap;
        }
        int max = 0;
        for (int c = 0; c < cols; c++) max = Math.max(max, heights[c]);
        if (max > 0) max -= gap;
        setMeasuredDimension(width, max + getPaddingTop() + getPaddingBottom());
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            v.layout(xs[i], ys[i], xs[i] + v.getMeasuredWidth(), ys[i] + v.getMeasuredHeight());
        }
    }

    @Override
    public boolean shouldDelayChildPressedState() {
        return false;
    }
}
