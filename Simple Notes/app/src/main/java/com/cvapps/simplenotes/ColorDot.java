package com.cvapps.simplenotes;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/** Color swatch. Selected = outer ring with a gap plus a drawn tick, so it reads even on its own color. */
public class ColorDot extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tick = new Path(), seg = new Path();
    private final PathMeasure pm = new PathMeasure();
    private final float d;
    private float tickLen, cx, cy, rf, s;
    private boolean selected;
    private ValueAnimator anim;

    public ColorDot(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1f * d);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2f * d);
        mark.setStyle(Paint.Style.STROKE);
        mark.setStrokeWidth(2.2f * d);
        mark.setStrokeCap(Paint.Cap.ROUND);
        mark.setStrokeJoin(Paint.Join.ROUND);
    }

    void setColors(int color, int ink) {
        fill.setColor(color);
        edge.setColor((ink & 0x00FFFFFF) | 0x2E000000);
        ring.setColor(ink);
        mark.setColor(Prefs.ink(color));
        invalidate();
    }

    void setPicked(boolean sel, boolean animate) {
        if (sel == selected && anim == null) return;
        selected = sel;
        if (anim != null) anim.cancel();
        if (!animate) {
            s = sel ? 1f : 0f;
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(s, sel ? 1f : 0f);
        anim.setDuration(sel ? 320 : 180);
        anim.setInterpolator(Ui.EASE);
        anim.addUpdateListener(a -> {
            s = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator a) {
                anim = null;
            }
        });
        anim.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        cx = w / 2f;
        cy = h / 2f;
        rf = Math.min(w, h) / 2f - 6f * d;
        tick.reset();
        tick.moveTo(cx - rf * 0.38f, cy + rf * 0.02f);
        tick.lineTo(cx - rf * 0.1f, cy + rf * 0.3f);
        tick.lineTo(cx + rf * 0.4f, cy - rf * 0.28f);
        pm.setPath(tick, false);
        tickLen = pm.getLength();
    }

    @Override
    protected void onDraw(Canvas c) {
        float press = 1f - 0.08f * s;
        c.drawCircle(cx, cy, rf * press, fill);
        c.drawCircle(cx, cy, rf * press, edge);
        if (s <= 0f) return;
        ring.setAlpha(Math.round(255 * Math.min(1f, s * 1.5f)));
        c.drawCircle(cx, cy, rf + 2f * d + 2f * d * s, ring);
        float t = (s - 0.3f) / 0.7f;
        if (t > 0f) {
            seg.reset();
            pm.getSegment(0f, tickLen * Math.min(1f, t), seg, true);
            c.drawPath(seg, mark);
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.RadioButton");
        info.setCheckable(true);
        info.setChecked(selected);
    }
}
