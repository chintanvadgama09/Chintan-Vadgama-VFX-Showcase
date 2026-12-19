package com.cvapps.simplenotes;

import android.animation.AnimatorInflater;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int[] NOTE_COLORS = {
            R.color.note_0, R.color.note_1, R.color.note_2,
            R.color.note_3, R.color.note_4, R.color.note_5};
    static final int[] WIDGET_BG = {
            R.drawable.widget_bg_0, R.drawable.widget_bg_1, R.drawable.widget_bg_2,
            R.drawable.widget_bg_3, R.drawable.widget_bg_4, R.drawable.widget_bg_5};

    /** Material "emphasized" easing: quick start, soft landing. */
    static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static int idx(int color) {
        return color < 0 || color >= NOTE_COLORS.length ? 0 : color;
    }

    static int noteColor(Context c, int color) {
        return c.getColor(NOTE_COLORS[idx(color)]);
    }

    static LinearLayout makeCard(Context c, Note n) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 16));
        float r = dp(c, 22);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(r);
        card.setBackground(bg);
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(r);
        mask.setColor(Color.WHITE);
        card.setForeground(new RippleDrawable(ColorStateList.valueOf(c.getColor(R.color.ripple)), null, mask));
        card.setClickable(true);
        card.setFocusable(true);
        card.setStateListAnimator(AnimatorInflater.loadStateListAnimator(c, R.animator.press));

        TextView title = new TextView(c);
        title.setTextColor(c.getColor(R.color.note_text));
        title.setTextSize(16);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setMaxLines(4);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLineSpacing(0, 1.1f);
        card.addView(title);

        TextView body = new TextView(c);
        body.setTextColor(c.getColor(R.color.note_text2));
        body.setTextSize(14);
        body.setMaxLines(9);
        body.setEllipsize(TextUtils.TruncateAt.END);
        body.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 6);
        card.addView(body, lp);

        bindCard(card, n);
        return card;
    }

    static void bindCard(LinearLayout card, Note n) {
        ((GradientDrawable) card.getBackground()).setColor(noteColor(card.getContext(), n.color));
        String[] s = n.split();
        TextView title = (TextView) card.getChildAt(0);
        TextView body = (TextView) card.getChildAt(1);
        if (!TextUtils.equals(title.getText(), s[0])) title.setText(s[0]);
        if (!TextUtils.equals(body.getText(), s[1])) body.setText(s[1]);
        body.setVisibility(s[1].isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
    }
}
