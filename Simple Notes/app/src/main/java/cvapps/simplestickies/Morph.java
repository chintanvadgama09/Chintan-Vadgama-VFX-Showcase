package cvapps.simplestickies;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.graphics.Outline;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewOutlineProvider;

/**
 * Grows a full-screen view out of a card (and back) by animating its rounded clip outline.
 * The GPU does the clipping, so nothing is laid out or redrawn per frame. It can be redirected at any moment,
 * which is what makes tapping back halfway through, or the back swipe, feel continuous.
 */
final class Morph extends ViewOutlineProvider {
    interface Frame {
        /** @param open 0 = looks like the card, 1 = fills the screen */
        void at(RectF rect, float open);
    }

    private final View view;
    private final Frame frame;
    private final RectF r = new RectF();
    private float radius, open;
    private ValueAnimator anim;

    Morph(View view, Frame frame) {
        this.view = view;
        this.frame = frame;
    }

    @Override
    public void getOutline(View v, Outline o) {
        o.setRoundRect(Math.round(r.left), Math.round(r.top), Math.round(r.right), Math.round(r.bottom), radius);
        o.setAlpha(Math.min(1f, open * 1.5f)); // the shadow arrives with the size
    }

    float open() {
        return open;
    }

    void set(RectF to, float toRadius, float toOpen) {
        if (view.getOutlineProvider() != this) {
            view.setOutlineProvider(this);
            view.setClipToOutline(true);
        }
        r.set(to);
        radius = toRadius;
        open = toOpen;
        view.invalidateOutline();
        frame.at(r, open);
    }

    void run(RectF to, float toRadius, float toOpen, long ms, TimeInterpolator ease, Runnable end) {
        cancel();
        final RectF a = new RectF(r), now = new RectF(), b = new RectF(to);
        final float ra = radius, oa = open;
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(ms);
        anim.setInterpolator(ease);
        anim.addUpdateListener(v -> {
            float t = (float) v.getAnimatedValue();
            now.set(mix(a.left, b.left, t), mix(a.top, b.top, t), mix(a.right, b.right, t), mix(a.bottom, b.bottom, t));
            set(now, Math.max(0f, mix(ra, toRadius, t)), mix(oa, toOpen, t));
        });
        anim.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator x) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator x) {
                if (cancelled) return;
                anim = null;
                if (end != null) end.run();
            }
        });
        anim.start();
    }

    void cancel() {
        ValueAnimator a = anim;
        anim = null;
        if (a != null) a.cancel();
    }

    /** Fully open and still: drop the clip so the open note costs nothing extra to draw. */
    void rest() {
        cancel();
        r.set(0, 0, view.getWidth(), view.getHeight());
        radius = 0;
        open = 1f;
        view.setClipToOutline(false);
        view.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        frame.at(r, 1f);
    }

    static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
