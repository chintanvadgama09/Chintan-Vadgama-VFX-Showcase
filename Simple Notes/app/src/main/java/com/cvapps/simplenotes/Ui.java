package com.cvapps.simplenotes;

import android.animation.AnimatorInflater;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    /** Material "emphasized" easing: quick start, soft landing. */
    static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    static LinearLayout makeCard(Context c, Note n) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 16));
        card.setBackground(round(0, dp(c, 22)));
        card.setClickable(true);
        card.setFocusable(true);
        card.setStateListAnimator(AnimatorInflater.loadStateListAnimator(c, R.animator.press));

        TextView title = new TextView(c);
        title.setTextSize(16);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setMaxLines(4);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLineSpacing(0, 1.1f);
        card.addView(title);

        TextView body = new TextView(c);
        body.setTextSize(14);
        body.setMaxLines(9);
        body.setEllipsize(TextUtils.TruncateAt.END);
        body.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 6);
        card.addView(body, lp);

        bindCard(card, n, false);
        return card;
    }

    static void bindCard(LinearLayout card, Note n, boolean animate) {
        Context c = card.getContext();
        String[] s = n.split();
        TextView title = (TextView) card.getChildAt(0);
        TextView body = (TextView) card.getChildAt(1);
        if (!TextUtils.equals(title.getText(), s[0])) title.setText(s[0]);
        if (!TextUtils.equals(body.getText(), s[1])) body.setText(s[1]);
        body.setVisibility(s[1].isEmpty() ? View.GONE : View.VISIBLE);
        paintCard(card, Prefs.noteColor(c, n.color), animate);
    }

    /** Sets a card's background and text colors, optionally cross-fading from the current ones. */
    static void paintCard(LinearLayout card, int to, boolean animate) {
        Object tag = card.getTag(R.id.card_color);
        int from = tag instanceof Integer ? (Integer) tag : to;
        card.setTag(R.id.card_color, to);
        Object old = card.getTag(R.id.card_anim);
        if (old instanceof ValueAnimator) ((ValueAnimator) old).cancel();
        if (from == to || !animate) {
            applyCardColor(card, to);
            return;
        }
        ValueAnimator a = ValueAnimator.ofArgb(from, to);
        a.setDuration(300);
        a.setInterpolator(EASE);
        a.addUpdateListener(v -> applyCardColor(card, (int) v.getAnimatedValue()));
        card.setTag(R.id.card_anim, a);
        a.start();
    }

    private static void applyCardColor(LinearLayout card, int bg) {
        ((GradientDrawable) card.getBackground()).setColor(bg);
        ((TextView) card.getChildAt(0)).setTextColor(Prefs.ink(bg));
        ((TextView) card.getChildAt(1)).setTextColor(Prefs.ink2(bg));
        boolean light = Prefs.isLight(bg);
        Object r = card.getTag(R.id.card_ripple);
        if (!Boolean.valueOf(light).equals(r)) {
            card.setTag(R.id.card_ripple, light);
            GradientDrawable mask = round(Color.WHITE, dp(card.getContext(), 22));
            card.setForeground(new RippleDrawable(
                    ColorStateList.valueOf(light ? 0x1A000000 : 0x1AFFFFFF), null, mask));
        }
    }
}
