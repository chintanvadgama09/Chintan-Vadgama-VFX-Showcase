package cvapps.simplestickies;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

/** The little menu that pops out of a card you hold. */
final class HoldMenu {
    private final Activity a;
    private final LinearLayout list;
    private final PopupWindow popup;

    HoldMenu(Activity a) {
        this.a = a;
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(Ui.round(a.getColor(R.color.menu), Prefs.corner(a, 20)));
        list.setClipToOutline(true);
        list.setElevation(Ui.dp(a, 10));
        int p = Ui.dp(a, 6);
        list.setPadding(0, p, 0, p);
        FrameLayout room = new FrameLayout(a); // space for the shadow
        int s = Ui.dp(a, 16);
        room.setPadding(s, s, s, s);
        room.setClipToPadding(false);
        room.addView(list);
        popup = new PopupWindow(room, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setOutsideTouchable(true);
        popup.setExitTransition(new android.transition.Fade().setDuration(130));
        room.setOnClickListener(v -> popup.dismiss());
    }

    HoldMenu add(int icon, int text, Runnable action) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(a, 18), 0, Ui.dp(a, 24), 0);
        row.setMinimumWidth(Ui.dp(a, 216));
        android.util.TypedValue tv = new android.util.TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setBackgroundResource(tv.resourceId);
        ImageView i = new ImageView(a);
        i.setImageResource(icon);
        i.setImageTintList(ColorStateList.valueOf(a.getColor(R.color.text)));
        row.addView(i, new LinearLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22)));
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(16);
        t.setTextColor(a.getColor(R.color.text));
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(a, 16);
        row.addView(t, lp);
        row.setOnClickListener(v -> {
            popup.dismiss();
            action.run();
        });
        list.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 52)));
        return this;
    }

    void dismiss() {
        popup.dismiss();
    }

    void show(View card, View root, int topLimit, int bottomLimit, Runnable onDismiss) {
        View room = popup.getContentView();
        room.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int w = room.getMeasuredWidth(), h = room.getMeasuredHeight(), edge = Ui.dp(a, 16);
        int[] at = new int[2];
        card.getLocationInWindow(at);
        int below = at[1] + card.getHeight() - edge / 2, above = at[1] - h + edge / 2;
        boolean under = below + h <= root.getHeight() - bottomLimit || above < topLimit;
        int y = under ? Math.min(below, root.getHeight() - bottomLimit - h) : above;
        boolean right = at[0] + card.getWidth() / 2 > root.getWidth() / 2;
        int x = right ? at[0] + card.getWidth() - w + edge : at[0] - edge;
        x = Math.max(0, Math.min(x, root.getWidth() - w));
        popup.setOnDismissListener(onDismiss::run);
        popup.showAtLocation(root, Gravity.NO_GRAVITY, x, y);

        // unfold from the corner that touches the card
        list.setPivotX(right ? w - 2 * edge : 0);
        list.setPivotY(under ? 0 : h - 2 * edge);
        list.setScaleX(0.6f);
        list.setScaleY(0.6f);
        list.setAlpha(0f);
        list.animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(Ui.SPRING).start();
        android.animation.ObjectAnimator.ofFloat(list, View.ALPHA, 0f, 1f).setDuration(110).start();
        for (int i = 0; i < list.getChildCount(); i++) {
            View r = list.getChildAt(i);
            r.setTranslationY(Ui.dp(a, under ? -10 : 10));
            r.setAlpha(0f);
            r.animate().translationY(0f).alpha(1f).setStartDelay(40 + i * 35L).setDuration(260).setInterpolator(Ui.EASE).start();
        }
    }
}
