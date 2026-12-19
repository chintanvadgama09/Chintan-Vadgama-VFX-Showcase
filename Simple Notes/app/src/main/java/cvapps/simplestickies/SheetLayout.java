package cvapps.simplestickies;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ScrollView;

/** Scrim (child 0) + bottom card (child 1) that can be dragged or flicked away. */
public class SheetLayout extends FrameLayout {
    private final int slop;
    private float downX, downY, startY;
    private boolean dragging;
    private VelocityTracker vt;
    private Runnable onDismiss;

    public SheetLayout(Context c, AttributeSet a) {
        super(c, a);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    void setOnDismiss(Runnable r) {
        onDismiss = r;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        View card = getChildAt(1);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                dragging = false;
                if (vt == null) vt = VelocityTracker.obtain();
                vt.clear();
                vt.addMovement(e);
                break;
            case MotionEvent.ACTION_MOVE:
                if (vt != null) vt.addMovement(e);
                float dy = e.getY() - downY;
                boolean atTop = !(card instanceof ScrollView) || card.getScrollY() == 0;
                if (downY >= card.getTop() && atTop && dy > slop && dy > Math.abs(e.getX() - downX)) {
                    dragging = true;
                    card.animate().cancel();
                    startY = e.getY() - card.getTranslationY();
                    return true;
                }
                break;
            default:
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!dragging) return super.onTouchEvent(e);
        View card = getChildAt(1), scrim = getChildAt(0);
        if (vt != null) vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                float y = Math.max(0f, e.getY() - startY);
                card.setTranslationY(y);
                scrim.setAlpha(1f - Math.min(1f, y / Math.max(1, card.getHeight())) * 0.8f);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                float v = 0;
                if (vt != null) {
                    vt.computeCurrentVelocity(1000);
                    v = vt.getYVelocity();
                    vt.recycle();
                    vt = null;
                }
                float d = getResources().getDisplayMetrics().density;
                boolean away = e.getActionMasked() == MotionEvent.ACTION_UP
                        && (v > 900 * d || (v > -200 * d && card.getTranslationY() > card.getHeight() * 0.35f));
                if (away && onDismiss != null) onDismiss.run();
                else {
                    card.animate().translationY(0f).setDuration(260).setInterpolator(Ui.EASE).withEndAction(null).start();
                    scrim.animate().alpha(1f).setDuration(200).start();
                }
                break;
            default:
        }
        return true;
    }
}
