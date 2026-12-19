package cvapps.simplestickies;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Round checkbox: the circle fills with a little bounce, a few sparks fly off, then the tick draws itself.
 * Pure canvas drawing, no bitmaps, nothing allocated while drawing.
 */
public class CheckView extends View {
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tick = new Path(), seg = new Path();
    private final PathMeasure pm = new PathMeasure();
    private float tickLen, cx, cy, r, p, spark;
    private boolean checked;
    private ValueAnimator anim;

    public CheckView(Context c) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.8f * d);
        mark.setStyle(Paint.Style.STROKE);
        mark.setStrokeCap(Paint.Cap.ROUND);
        mark.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        setColors(0xFF000000, 0xFFFFFFFF);
    }

    void setColors(int ink, int bg) {
        ring.setColor((ink & 0x00FFFFFF) | 0x8C000000);
        fill.setColor(ink);
        mark.setColor(bg);
        invalidate();
    }

    boolean isChecked() {
        return checked;
    }

    void setChecked(boolean c, boolean animate) {
        if (c == checked && anim == null) {
            if (!animate) {
                p = c ? 1f : 0f;
                invalidate();
            }
            return;
        }
        checked = c;
        if (anim != null) anim.cancel();
        anim = null;
        if (!animate || !isAttachedToWindow()) {
            p = c ? 1f : 0f;
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(p, c ? 1f : 0f);
        anim.setDuration(c ? 440 : 200);
        anim.setInterpolator(Ui.EASE);
        anim.addUpdateListener(a -> {
            p = (float) a.getAnimatedValue();
            spark = c ? a.getAnimatedFraction() : 0f;
            invalidate();
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator a) {
                anim = null;
                spark = 0f;
            }
        });
        anim.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        int iw = w - getPaddingLeft() - getPaddingRight(), ih = h - getPaddingTop() - getPaddingBottom();
        cx = getPaddingLeft() + iw / 2f;
        cy = getPaddingTop() + ih / 2f;
        r = Math.min(iw, ih) / 2f - ring.getStrokeWidth() / 2f;
        mark.setStrokeWidth(Math.max(1.5f, r * 0.24f));
        tick.reset();
        tick.moveTo(cx - r * 0.42f, cy + r * 0.02f);
        tick.lineTo(cx - r * 0.12f, cy + r * 0.32f);
        tick.lineTo(cx + r * 0.44f, cy - r * 0.3f);
        pm.setPath(tick, false);
        tickLen = pm.getLength();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (p < 1f) c.drawCircle(cx, cy, r, ring);
        if (p <= 0f) return;
        if (spark > 0f && spark < 1f) {
            float room = getPaddingTop() * 0.85f, dot = room * 0.22f * (1f - spark * spark);
            for (int i = 0; i < 8; i++) {
                double a = Math.PI / 4 * i + 0.4;
                float far = r + room * spark;
                c.drawCircle(cx + (float) Math.cos(a) * far, cy + (float) Math.sin(a) * far, dot, fill);
            }
        }
        // fill grows past full size then settles: a small, cheap bounce
        float g = Math.min(1f, p / 0.55f);
        float scale = p < 0.55f ? g * 1.1f : 1.1f - 0.1f * ((p - 0.55f) / 0.45f);
        c.drawCircle(cx, cy, (r + ring.getStrokeWidth() / 2f) * scale, fill);
        float t = (p - 0.35f) / 0.65f;
        if (t > 0f) {
            seg.reset();
            pm.getSegment(0f, tickLen * Math.min(1f, t), seg, true);
            c.drawPath(seg, mark);
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.CheckBox");
        info.setCheckable(true);
        info.setChecked(checked);
    }
}
