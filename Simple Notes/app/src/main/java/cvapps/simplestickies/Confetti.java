package cvapps.simplestickies;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import java.util.Random;

/** One small burst when a list is finished. Everything is computed up front; the view removes itself when done. */
final class Confetti extends View {
    private static final int N = 34;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] vx = new float[N], vy = new float[N], size = new float[N], spin = new float[N];
    private final float x, y, d;
    private float t;

    private Confetti(Context c, float x, float y) {
        super(c);
        this.x = x;
        this.y = y;
        d = c.getResources().getDisplayMetrics().density;
        Random r = new Random();
        for (int i = 0; i < N; i++) {
            double a = -Math.PI / 2 + (r.nextFloat() - 0.5f) * Math.PI * 1.25;
            float v = (190 + r.nextFloat() * 330) * d;
            vx[i] = (float) Math.cos(a) * v;
            vy[i] = (float) Math.sin(a) * v;
            size[i] = (3.5f + r.nextFloat() * 4f) * d;
            spin[i] = (r.nextFloat() - 0.5f) * 1400f;
        }
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    static void burst(ViewGroup root, float x, float y) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        Confetti v = new Confetti(root.getContext(), x, y);
        v.setElevation(30 * v.d);
        root.addView(v, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1.25f);
        a.setDuration(1250);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(u -> {
            v.t = (float) u.getAnimatedValue();
            v.invalidate();
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator u) {
                root.removeView(v);
            }
        });
        a.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        float drag = (1f - (float) Math.exp(-2.4f * t)) / 2.4f; // air slows the pieces down
        float fall = 430f * d * t * t;
        int alpha = (int) (255 * Math.min(1f, Math.max(0f, (1.25f - t) / 0.45f)));
        for (int i = 0; i < N; i++) {
            paint.setColor(Prefs.vivid(i));
            paint.setAlpha(alpha);
            float s = size[i], flip = (float) Math.cos(t * 9f + i); // pieces tumble
            c.save();
            c.translate(x + vx[i] * drag, y + vy[i] * drag + fall);
            c.rotate(spin[i] * t);
            if (i % 3 == 0) c.drawCircle(0, 0, s * 0.6f, paint);
            else c.drawRoundRect(-s * flip, -s * 0.5f, s * flip, s * 0.5f, d, d, paint);
            c.restore();
        }
    }
}
