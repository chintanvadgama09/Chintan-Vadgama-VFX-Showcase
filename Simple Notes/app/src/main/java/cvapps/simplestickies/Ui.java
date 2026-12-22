package cvapps.simplestickies;

import android.animation.AnimatorInflater;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Locale;

final class Ui {
    /** Material "emphasized" easing: quick start, soft landing. */
    static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    /** Real spring physics baked into a curve: a lively one for small things, a calm one for big things. */
    static final TimeInterpolator SPRING = spring(0.6), SOFT_SPRING = spring(0.82);

    private static TimeInterpolator spring(double damping) {
        final double decay = 7, wd = decay / damping * Math.sqrt(1 - damping * damping);
        return t -> t >= 1f ? 1f
                : (float) (1 - Math.exp(-decay * t) * (Math.cos(wd * t) + decay / wd * Math.sin(wd * t)));
    }

    /** Words being searched for, lower case. Cards mark where they appear. */
    static String[] find = new String[0];

    /** How many list items a card shows before "+N more". */
    private static final int CARD_ITEMS = 7;

    interface CardHost {
        void onToggleItem(long noteId, long itemId);
    }

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** A card's corner radius in dp when corners are set to round. */
    static final float CARD_CORNER = 22;

    /** Reshapes a card's corners, with its press ripple and shadow. */
    static void setCorners(View card, float radius) {
        ((GradientDrawable) card.getBackground()).setCornerRadius(radius);
        if (card.getForeground() instanceof RippleDrawable) {
            Drawable mask = ((RippleDrawable) card.getForeground()).findDrawableByLayerId(android.R.id.mask);
            if (mask instanceof GradientDrawable) ((GradientDrawable) mask).setCornerRadius(radius);
        }
        card.invalidateOutline();
    }

    static GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    // card children: 0 header(title, count) · 1 body · 2 rows · 3 more
    static LinearLayout makeCard(Context c, Note n, CardHost host) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 16));
        card.setBackground(round(0, Prefs.corner(c, CARD_CORNER)));
        card.setClickable(true);
        card.setFocusable(true);
        card.setStateListAnimator(AnimatorInflater.loadStateListAnimator(c, R.animator.press));
        card.setTag(R.id.card_host, host);

        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(c);
        title.setTextSize(16);
        title.setTypeface(medium());
        title.setMaxLines(4);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLineSpacing(0, 1.1f);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = new TextView(c);
        count.setTextSize(12);
        count.setTypeface(medium());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(c, 8);
        head.addView(count, clp);
        ImageView keep = new ImageView(c);
        keep.setImageResource(R.drawable.ic_keep);
        keep.setContentDescription(c.getString(R.string.on_top));
        keep.setVisibility(View.GONE);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(dp(c, 15), dp(c, 15));
        klp.leftMargin = dp(c, 6);
        head.addView(keep, klp);
        card.addView(head);

        TextView body = new TextView(c);
        body.setTextSize(14);
        body.setMaxLines(9);
        body.setEllipsize(TextUtils.TruncateAt.END);
        body.setLineSpacing(0, 1.2f);
        card.addView(body, marginTop(c, 6));

        LinearLayout rows = new LinearLayout(c);
        rows.setOrientation(LinearLayout.VERTICAL);
        card.addView(rows, marginTop(c, 4));

        TextView more = new TextView(c);
        more.setTextSize(12);
        more.setTypeface(medium());
        card.addView(more, marginTop(c, 4));

        bindCard(card, n, false);
        return card;
    }

    private static LinearLayout.LayoutParams marginTop(Context c, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, top);
        return lp;
    }

    static void bindCard(LinearLayout card, Note n, boolean animate) {
        Context c = card.getContext();
        LinearLayout head = (LinearLayout) card.getChildAt(0);
        TextView title = (TextView) head.getChildAt(0), count = (TextView) head.getChildAt(1);
        TextView body = (TextView) card.getChildAt(1);
        LinearLayout rows = (LinearLayout) card.getChildAt(2);
        TextView more = (TextView) card.getChildAt(3);
        card.setTag(R.id.card_note, n.id);
        int hi = (Prefs.ink(Prefs.noteColor(c, n.color)) & 0x00FFFFFF) | 0x33000000;
        head.getChildAt(2).setVisibility(n.top ? View.VISIBLE : View.GONE);

        if (!n.isList()) {
            String[] s = n.split();
            setText(title, mark(s[0], hi));
            setText(body, mark(s[1], hi));
            title.setVisibility(View.VISIBLE);
            head.setVisibility(View.VISIBLE);
            body.setVisibility(s[1].isEmpty() ? View.GONE : View.VISIBLE);
            count.setVisibility(View.GONE);
            rows.setVisibility(View.GONE);
            more.setVisibility(View.GONE);
        } else {
            ArrayList<Note.Item> items = n.visibleItems();
            int done = 0;
            for (Note.Item i : items) if (i.done) done++;
            String t = n.text.trim();
            setText(title, mark(t, hi));
            title.setVisibility(t.isEmpty() ? View.INVISIBLE : View.VISIBLE);
            count.setText(items.isEmpty() ? "" : done + "/" + items.size());
            count.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
            head.setVisibility(t.isEmpty() && items.isEmpty() ? View.GONE : View.VISIBLE);
            body.setVisibility(View.GONE);
            int shown = Math.min(items.size(), CARD_ITEMS);
            while (rows.getChildCount() > shown) rows.removeViewAt(rows.getChildCount() - 1);
            while (rows.getChildCount() < shown) rows.addView(makeCardRow(card));
            for (int i = 0; i < shown; i++) bindCardRow((LinearLayout) rows.getChildAt(i), items.get(i), animate, hi);
            rows.setVisibility(shown == 0 ? View.GONE : View.VISIBLE);
            ((LinearLayout.LayoutParams) rows.getLayoutParams()).topMargin = t.isEmpty() ? 0 : dp(c, 4);
            int extra = items.size() - shown;
            more.setText(extra > 0 ? "+" + extra + " more" : "");
            more.setVisibility(extra > 0 ? View.VISIBLE : View.GONE);
        }
        paintCard(card, Prefs.noteColor(c, n.color), animate);
    }

    private static void setText(TextView v, CharSequence s) {
        if (s instanceof Spanned || v.getText() instanceof Spanned || !TextUtils.equals(v.getText(), s)) v.setText(s);
    }

    /** Marks the searched-for words in a piece of card text. */
    private static CharSequence mark(String s, int color) {
        if (find.length == 0 || s.isEmpty()) return s;
        String low = s.toLowerCase(Locale.ROOT);
        if (low.length() != s.length()) return s;
        SpannableString out = null;
        for (String w : find) {
            if (w.isEmpty()) continue;
            for (int i = low.indexOf(w); i >= 0; i = low.indexOf(w, i + w.length())) {
                if (out == null) out = new SpannableString(s);
                out.setSpan(new BackgroundColorSpan(color), i, i + w.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return out == null ? s : out;
    }

    private static LinearLayout makeCardRow(LinearLayout card) {
        Context c = card.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.TOP);
        CheckView check = new CheckView(c);
        int pad = dp(c, 5);
        check.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 26), dp(c, 26));
        lp.leftMargin = -pad;
        row.addView(check, lp);
        TextView text = new TextView(c);
        text.setTextSize(14);
        text.setMaxLines(2);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setLineSpacing(0, 1.1f);
        text.setPadding(0, dp(c, 3), 0, dp(c, 3));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(c, 4);
        row.addView(text, tlp);
        final CardHost host = (CardHost) card.getTag(R.id.card_host);
        if (host != null) {
            check.setOnClickListener(v -> {
                Object noteId = card.getTag(R.id.card_note), itemId = row.getTag();
                if (noteId instanceof Long && itemId instanceof Long) {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    host.onToggleItem((Long) noteId, (Long) itemId);
                }
            });
        } else {
            check.setClickable(false);
            check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        return row;
    }

    private static void bindCardRow(LinearLayout row, Note.Item it, boolean animate, int hi) {
        row.setTag(it.id);
        CheckView check = (CheckView) row.getChildAt(0);
        TextView text = (TextView) row.getChildAt(1);
        check.setChecked(it.done, animate);
        setText(text, mark(it.text.trim(), hi));
        int flags = text.getPaintFlags();
        text.setPaintFlags(it.done ? flags | Paint.STRIKE_THRU_TEXT_FLAG : flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
        Object bg = ((View) row.getParent().getParent()).getTag(R.id.card_color);
        if (bg instanceof Integer) paintRow(row, (Integer) bg);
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
        int ink = Prefs.ink(bg), ink2 = Prefs.ink2(bg);
        LinearLayout head = (LinearLayout) card.getChildAt(0);
        ((TextView) head.getChildAt(0)).setTextColor(ink);
        ((TextView) head.getChildAt(1)).setTextColor(ink2);
        ((ImageView) head.getChildAt(2)).setImageTintList(ColorStateList.valueOf(ink2));
        ((TextView) card.getChildAt(1)).setTextColor(ink2);
        LinearLayout rows = (LinearLayout) card.getChildAt(2);
        for (int i = 0; i < rows.getChildCount(); i++) paintRow((LinearLayout) rows.getChildAt(i), bg);
        ((TextView) card.getChildAt(3)).setTextColor(ink2);
        boolean light = Prefs.isLight(bg);
        Object r = card.getTag(R.id.card_ripple);
        if (!Boolean.valueOf(light).equals(r)) {
            card.setTag(R.id.card_ripple, light);
            GradientDrawable mask = round(Color.WHITE, ((GradientDrawable) card.getBackground()).getCornerRadius());
            card.setForeground(new RippleDrawable(
                    ColorStateList.valueOf(light ? 0x1A000000 : 0x1AFFFFFF), null, mask));
        }
    }

    private static void paintRow(LinearLayout row, int bg) {
        CheckView check = (CheckView) row.getChildAt(0);
        TextView text = (TextView) row.getChildAt(1);
        check.setColors(Prefs.ink(bg), bg);
        boolean done = (text.getPaintFlags() & Paint.STRIKE_THRU_TEXT_FLAG) != 0;
        text.setTextColor(done ? Prefs.ink2(bg) : Prefs.ink(bg));
    }
}
