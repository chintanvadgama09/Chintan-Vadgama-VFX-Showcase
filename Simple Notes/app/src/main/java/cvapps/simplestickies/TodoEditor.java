package cvapps.simplestickies;

import android.animation.LayoutTransition;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The checklist side of the editor. Rows mirror note.items one-to-one, in order. */
final class TodoEditor {
    interface Host {
        void onListChanged();

        /** The last open item was just ticked. */
        void onAllDone(View at);
    }

    private final Activity a;
    private final Host host;
    final View scroll;
    private final LinearLayout content, list;
    private final EditText title;
    private final TextView add, clear;
    private Note note;
    private boolean binding;
    private int bg = 0xFFFFFFFF, ink = 0xFF000000, ink2 = 0x8A000000;

    TodoEditor(Activity a, Host host) {
        this.a = a;
        this.host = host;
        scroll = a.findViewById(R.id.todo_scroll);
        content = a.findViewById(R.id.todo_content);
        list = a.findViewById(R.id.todo_items);
        title = a.findViewById(R.id.todo_title);
        add = a.findViewById(R.id.todo_add);
        clear = a.findViewById(R.id.todo_clear);

        title.addTextChangedListener(new Watcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (binding || note == null) return;
                note.text = s.toString();
                host.onListChanged();
            }
        });
        title.setOnEditorActionListener((v, id, e) -> {
            if (list.getChildCount() == 0) addItem(0, "", true);
            else focus(list.getChildAt(0), 0);
            return true;
        });
        add.setOnClickListener(v -> focusNewItem());
        clear.setOnClickListener(v -> clearDone());

        list.setLayoutTransition(rowTransition());
        LayoutTransition parent = new LayoutTransition();
        parent.enableTransitionType(LayoutTransition.CHANGING);
        parent.setDuration(220);
        for (int t = 0; t <= 4; t++) parent.setInterpolator(t, Ui.EASE);
        content.setLayoutTransition(parent);
    }

    private static LayoutTransition rowTransition() {
        LayoutTransition lt = new LayoutTransition();
        lt.setAnimateParentHierarchy(false); // the content view animates its own size
        lt.setDuration(220);
        lt.setStartDelay(LayoutTransition.APPEARING, 40);
        lt.setStartDelay(LayoutTransition.CHANGE_DISAPPEARING, 60);
        lt.setStartDelay(LayoutTransition.DISAPPEARING, 0);
        lt.setStartDelay(LayoutTransition.CHANGE_APPEARING, 0);
        lt.setAnimator(LayoutTransition.APPEARING, ObjectAnimator.ofPropertyValuesHolder((Object) null,
                PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_X, -24f, 0f)));
        lt.setAnimator(LayoutTransition.DISAPPEARING, ObjectAnimator.ofPropertyValuesHolder((Object) null,
                PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0f),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_X, 0f, 40f)));
        for (int t = 0; t <= 4; t++) lt.setInterpolator(t, Ui.EASE);
        return lt;
    }

    // ------------------------------------------------------------------ binding

    void bind(Note n) {
        note = n;
        binding = true;
        title.setText(n.text);
        LayoutTransition lt = list.getLayoutTransition();
        list.setLayoutTransition(null);
        list.removeAllViews();
        for (Note.Item it : n.items) list.addView(makeRow(it));
        list.setLayoutTransition(lt);
        binding = false;
        updateClear(false);
        scroll.scrollTo(0, 0);
    }

    /** Pick up changes made elsewhere (e.g. ticked from the widget) without rebuilding. */
    void syncFromModel() {
        if (note == null) return;
        if (list.getChildCount() != note.items.size()) {
            bind(note);
            return;
        }
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            Note.Item it = note.items.get(i);
            row.setTag(it);
            applyDone(row, it.done, true);
        }
        updateClear(true);
    }

    void paint(int bg) {
        this.bg = bg;
        ink = Prefs.ink(bg);
        ink2 = Prefs.ink2(bg);
        title.setTextColor(ink);
        title.setHintTextColor(ink2);
        add.setTextColor(ink2);
        add.setCompoundDrawableTintList(ColorStateList.valueOf(ink2));
        clear.setTextColor(ink2);
        for (int i = 0; i < list.getChildCount(); i++) paintRow(list.getChildAt(i));
    }

    void playEntrance(long delay) {
        float dy = Ui.dp(a, 22);
        int n = 0;
        View[] views = new View[list.getChildCount() + 2];
        views[n++] = title;
        for (int i = 0; i < list.getChildCount(); i++) views[n++] = list.getChildAt(i);
        views[n++] = add;
        for (int i = 0; i < n; i++) {
            View v = views[i];
            v.setAlpha(0f);
            v.setTranslationY(dy);
            v.animate().alpha(1f).translationY(0f).setStartDelay(delay + Math.min(i, 12) * 28L)
                    .setDuration(420).setInterpolator(Ui.SOFT_SPRING).start();
        }
    }

    // --------------------------------------------------------------------- rows

    private View makeRow(Note.Item it) {
        Context c = a;
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.TOP);
        row.setTag(it);

        CheckView check = new CheckView(c);
        int pad = Ui.dp(c, 12);
        check.setPadding(pad, pad, pad, pad);
        row.addView(check, new LinearLayout.LayoutParams(Ui.dp(c, 46), Ui.dp(c, 46)));

        ItemEditText et = new ItemEditText(c);
        et.setBackground(null);
        et.setTextSize(18);
        et.setLineSpacing(0, 1.15f);
        et.setPadding(0, Ui.dp(c, 11), 0, Ui.dp(c, 11));
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        et.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        et.setHint(R.string.item_hint);
        et.setText(it.text);
        row.addView(et, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton x = new ImageButton(c);
        x.setImageResource(R.drawable.ic_close);
        x.setBackground(a.getDrawable(R.drawable.ripple_round));
        x.setContentDescription(a.getString(R.string.remove_item));
        x.setAlpha(0f);
        x.setVisibility(View.INVISIBLE);
        row.addView(x, new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 46)));

        applyDone(row, it.done, false);
        paintRow(row);

        check.setOnClickListener(v -> toggle(row));
        et.addTextChangedListener(new Watcher() {
            @Override
            public void afterTextChanged(Editable s) {
                onItemText(row, et, s);
            }
        });
        et.onBackspaceAtStart = () -> mergeUp(row);
        et.setOnFocusChangeListener((v, has) -> {
            x.animate().cancel();
            if (has) {
                x.setVisibility(View.VISIBLE);
                x.animate().alpha(1f).setDuration(150).start();
            } else {
                x.animate().alpha(0f).setDuration(120).withEndAction(() -> x.setVisibility(View.INVISIBLE)).start();
            }
        });
        x.setOnClickListener(v -> removeRow(row));
        return row;
    }

    private void paintRow(View row) {
        LinearLayout r = (LinearLayout) row;
        Note.Item it = (Note.Item) r.getTag();
        ((CheckView) r.getChildAt(0)).setColors(ink, bg);
        ItemEditText et = (ItemEditText) r.getChildAt(1);
        et.setTextColor(it.done ? ink2 : ink);
        et.setHintTextColor(ink2);
        ((ImageButton) r.getChildAt(2)).setImageTintList(ColorStateList.valueOf(ink2));
    }

    private void applyDone(View row, boolean done, boolean animate) {
        LinearLayout r = (LinearLayout) row;
        CheckView check = (CheckView) r.getChildAt(0);
        ItemEditText et = (ItemEditText) r.getChildAt(1);
        check.setChecked(done, animate);
        float to = done ? 1f : 0f;
        int toColor = done ? ink2 : ink;
        if (!animate) {
            et.setStrike(to);
            et.setTextColor(toColor);
            return;
        }
        if (et.getStrike() == to) return;
        ValueAnimator s = ValueAnimator.ofFloat(et.getStrike(), to);
        int fromColor = et.getCurrentTextColor();
        s.setDuration(done ? 360 : 220);
        s.setStartDelay(done ? 80 : 0);
        s.setInterpolator(Ui.EASE);
        s.addUpdateListener(v -> {
            et.setStrike((float) v.getAnimatedValue());
            et.setTextColor(blend(fromColor, toColor, v.getAnimatedFraction()));
        });
        s.start();
    }

    private static int blend(int from, int to, float t) {
        int a = (int) (((from >>> 24) & 0xFF) + (((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t);
        int r = (int) (((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t);
        int g = (int) (((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t);
        int b = (int) ((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------------ actions

    private void toggle(View row) {
        Note.Item it = (Note.Item) row.getTag();
        it.done = !it.done;
        row.performHapticFeedback(it.done && android.os.Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.CLOCK_TICK);
        applyDone(row, it.done, true);
        updateClear(true);
        host.onListChanged();
        if (it.done && note.allDone()) host.onAllDone(((ViewGroup) row).getChildAt(0));
    }

    private void onItemText(View row, ItemEditText et, Editable s) {
        if (binding || note == null) return;
        Note.Item it = (Note.Item) row.getTag();
        String str = s.toString();
        if (str.indexOf('\n') < 0) {
            it.text = str;
            host.onListChanged();
            return;
        }
        // Enter (or a multi-line paste) splits into new items below
        String[] parts = str.split("\n", -1);
        binding = true;
        et.setText(parts[0]);
        binding = false;
        it.text = parts[0];
        if (parts.length == 2 && parts[0].trim().isEmpty() && parts[1].isEmpty()) {
            // Enter on an empty item: don't stack up blank rows
            et.setSelection(0);
            return;
        }
        int idx = list.indexOfChild(row);
        View last = row;
        for (int i = 1; i < parts.length; i++) {
            if (i < parts.length - 1 && parts[i].trim().isEmpty()) continue;
            Note.Item ni = note.newItem(parts[i]);
            idx++;
            note.items.add(idx, ni);
            last = makeRow(ni);
            list.addView(last, idx);
        }
        focus(last, parts.length == 2 ? 0 : -1);
        host.onListChanged();
    }

    private void mergeUp(View row) {
        if (row.getParent() != list) return;
        int idx = list.indexOfChild(row);
        Note.Item cur = (Note.Item) row.getTag();
        if (idx == 0) {
            if (cur.text.isEmpty() && list.getChildCount() > 1) {
                focus(list.getChildAt(1), 0);
                remove(row);
            } else {
                title.requestFocus();
                title.setSelection(title.length());
            }
            return;
        }
        View prevRow = list.getChildAt(idx - 1);
        Note.Item prev = (Note.Item) prevRow.getTag();
        int at = prev.text.length();
        if (!cur.text.isEmpty()) {
            prev.text = prev.text + cur.text;
            ItemEditText pe = (ItemEditText) ((LinearLayout) prevRow).getChildAt(1);
            binding = true;
            pe.setText(prev.text);
            binding = false;
        }
        focus(prevRow, at);
        remove(row);
        host.onListChanged();
    }

    private void removeRow(View row) {
        if (row.getParent() != list) return;
        int idx = list.indexOfChild(row);
        View next = idx > 0 ? list.getChildAt(idx - 1) : list.getChildCount() > 1 ? list.getChildAt(1) : null;
        if (next != null) focus(next, -1);
        else hideKeyboard();
        remove(row);
        updateClear(true);
        host.onListChanged();
    }

    private void remove(View row) {
        note.items.remove((Note.Item) row.getTag());
        list.removeView(row);
    }

    private void addItem(int index, String text, boolean focus) {
        Note.Item ni = note.newItem(text);
        note.items.add(index, ni);
        View row = makeRow(ni);
        list.addView(row, index);
        if (focus) focus(row, -1);
        host.onListChanged();
    }

    /** Focus the last item if it is still empty, otherwise add a new one at the end. */
    void focusNewItem() {
        if (note == null) return;
        int n = list.getChildCount();
        if (n > 0 && ((Note.Item) list.getChildAt(n - 1).getTag()).isBlank()) focus(list.getChildAt(n - 1), -1);
        else addItem(n, "", true);
    }

    void focusFirstField() {
        if (note == null) return;
        if (note.text.isEmpty() && note.items.isEmpty()) {
            title.requestFocus();
            showKeyboard(title);
        } else focusNewItem();
    }

    private void clearDone() {
        clear.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        for (int i = list.getChildCount() - 1; i >= 0; i--) {
            View row = list.getChildAt(i);
            if (((Note.Item) row.getTag()).done) {
                if (row.findFocus() != null) hideKeyboard();
                remove(row);
            }
        }
        updateClear(true);
        host.onListChanged();
    }

    private void updateClear(boolean animate) {
        int done = 0;
        if (note != null) for (Note.Item i : note.items) if (i.done && !i.isBlank()) done++;
        if (done > 0) clear.setText(a.getString(R.string.clear_done, done));
        boolean show = done > 0;
        if (show == (clear.getVisibility() == View.VISIBLE)) return;
        clear.animate().cancel();
        if (show) {
            clear.setVisibility(View.VISIBLE);
            if (animate) {
                clear.setAlpha(0f);
                clear.animate().alpha(1f).setDuration(200).start();
            } else clear.setAlpha(1f);
        } else if (animate) {
            clear.animate().alpha(0f).setDuration(150).withEndAction(() -> clear.setVisibility(View.GONE)).start();
        } else clear.setVisibility(View.GONE);
    }

    private void focus(View row, int selection) {
        ItemEditText et = (ItemEditText) ((LinearLayout) row).getChildAt(1);
        if (list.getHeight() == 0) {
            // The first row: if the empty list animated open, it would still have no height at the next layout,
            // and Android takes focus away from views that have no size.
            LayoutTransition t = content.getLayoutTransition();
            content.setLayoutTransition(null);
            list.post(() -> content.setLayoutTransition(t));
        }
        et.requestFocus();
        et.setSelection(selection < 0 ? et.length() : Math.min(selection, et.length()));
        showKeyboard(et);
        row.post(() -> {
            row.requestRectangleOnScreen(new android.graphics.Rect(0, 0, row.getWidth(), row.getHeight() + Ui.dp(a, 48)), false);
        });
    }

    private void showKeyboard(View v) {
        v.postDelayed(() -> {
            InputMethodManager imm = a.getSystemService(InputMethodManager.class);
            if (imm != null && v.hasFocus()) imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
        }, 60);
    }

    private void hideKeyboard() {
        InputMethodManager imm = a.getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(list.getWindowToken(), 0);
    }

    private abstract static class Watcher implements TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence s, int a, int b, int c) {
        }

        @Override
        public void onTextChanged(CharSequence s, int a, int b, int c) {
        }
    }
}
