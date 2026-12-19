package com.cvapps.simplenotes;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.widget.EditText;

/**
 * List item field: reports backspace at the very start (to merge with the item above),
 * and draws an animated strike-through line that sweeps across the text.
 */
public class ItemEditText extends EditText {
    private final Paint strikePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float strike;
    Runnable onBackspaceAtStart;

    public ItemEditText(Context c) {
        super(c);
        strikePaint.setStrokeWidth(1.6f * c.getResources().getDisplayMetrics().density);
        strikePaint.setStrokeCap(Paint.Cap.ROUND);
    }

    void setStrike(float v) {
        strike = v;
        invalidate();
    }

    float getStrike() {
        return strike;
    }

    private boolean atStart() {
        return getSelectionStart() == 0 && getSelectionEnd() == 0;
    }

    private boolean fireBackspace() {
        if (onBackspaceAtStart == null || !atStart()) return false;
        post(onBackspaceAtStart);
        return true;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent e) {
        if (keyCode == KeyEvent.KEYCODE_DEL && fireBackspace()) return true;
        return super.onKeyDown(keyCode, e);
    }

    @Override
    public InputConnection onCreateInputConnection(EditorInfo out) {
        InputConnection ic = super.onCreateInputConnection(out);
        if (ic == null) return null;
        return new InputConnectionWrapper(ic, true) {
            @Override
            public boolean sendKeyEvent(KeyEvent e) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getKeyCode() == KeyEvent.KEYCODE_DEL && fireBackspace())
                    return true;
                return super.sendKeyEvent(e);
            }

            @Override
            public boolean deleteSurroundingText(int before, int after) {
                if (before > 0 && after == 0 && fireBackspace()) return true;
                return super.deleteSurroundingText(before, after);
            }

            @Override
            public boolean deleteSurroundingTextInCodePoints(int before, int after) {
                if (before > 0 && after == 0 && fireBackspace()) return true;
                return super.deleteSurroundingTextInCodePoints(before, after);
            }
        };
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Layout l = getLayout();
        if (strike <= 0f || l == null || length() == 0) return;
        strikePaint.setColor(getCurrentTextColor());
        float total = 0f;
        int lines = l.getLineCount();
        for (int i = 0; i < lines; i++) total += l.getLineWidth(i);
        float left = total * strike;
        float dx = getCompoundPaddingLeft(), dy = getExtendedPaddingTop();
        float lift = getTextSize() * 0.3f;
        for (int i = 0; i < lines && left > 0f; i++) {
            float w = Math.min(l.getLineWidth(i), left);
            left -= w;
            if (w <= 0f) continue;
            float x = dx + l.getLineLeft(i), y = dy + l.getLineBaseline(i) - lift;
            canvas.drawLine(x, y, x + w, y, strikePaint);
        }
    }
}
