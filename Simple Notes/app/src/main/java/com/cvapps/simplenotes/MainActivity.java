package com.cvapps.simplenotes;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.LayoutTransition;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    static final String EXTRA_NOTE_ID = "note_id";
    static final String ACTION_NEW = "com.cvapps.simplenotes.NEW_NOTE";

    /** Change this to your own Buy Me a Coffee page. */
    static final String COFFEE_URL = "https://buymeacoffee.com/";

    private NoteStore store;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Map<Long, LinearLayout> cards = new HashMap<>();

    private FrameLayout root;
    private MasonryLayout grid;
    private View content, empty, undoBar, editorContent, coffeeSheet, scrim, coffeeCard;
    private ImageButton fab;
    private FrameLayout editor;
    private EditText input;
    private TextView countView, edited;
    private LinearLayout colorRow;

    private Note current;
    private boolean editorOpen, coffeeOpen, binding;
    private Animator reveal;
    private ValueAnimator colorAnim;
    private Note lastDeleted;
    private Object backCallback;
    private int baseContentTop, baseContentBottom;

    private final Runnable saveRunnable = this::saveCurrent;
    private final Runnable hideUndo = this::hideUndo;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        setContentView(R.layout.activity_main);
        store = NoteStore.get(this);

        root = findViewById(R.id.root);
        content = findViewById(R.id.content);
        grid = findViewById(R.id.grid);
        empty = findViewById(R.id.empty);
        fab = findViewById(R.id.fab);
        undoBar = findViewById(R.id.undo);
        editor = findViewById(R.id.editor);
        editorContent = findViewById(R.id.editor_content);
        input = findViewById(R.id.input);
        edited = findViewById(R.id.edited);
        colorRow = findViewById(R.id.colors);
        countView = findViewById(R.id.count);
        coffeeSheet = findViewById(R.id.coffee_sheet);
        scrim = findViewById(R.id.scrim);
        coffeeCard = findViewById(R.id.coffee_card);
        baseContentTop = content.getPaddingTop();
        baseContentBottom = content.getPaddingBottom();

        setupInsets();
        setupEditor();

        fab.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            openEditor(store.create(), fab, true);
        });
        findViewById(R.id.coffee).setOnClickListener(v -> showCoffee());
        findViewById(R.id.coffee_later).setOnClickListener(v -> hideCoffee());
        scrim.setOnClickListener(v -> hideCoffee());
        findViewById(R.id.coffee_go).setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(COFFEE_URL)));
            } catch (ActivityNotFoundException ignored) {
            }
            hideCoffee();
        });
        findViewById(R.id.undo_btn).setOnClickListener(v -> {
            if (lastDeleted != null) {
                store.save(lastDeleted);
                lastDeleted = null;
                render();
            }
            hideUndo();
        });

        boolean launchedToNote = state == null && wantsEditor(getIntent());
        render();
        grid.setLayoutTransition(makeTransition());
        if (!launchedToNote) playEntrance();

        if (state != null) {
            if (state.getBoolean("editing")) {
                Note n = store.find(state.getLong("note"));
                if (n == null) {
                    n = store.create();
                    n.text = state.getString("text", "");
                    n.color = state.getInt("color");
                }
                openEditor(n, null, false);
            }
        } else {
            handleIntent(getIntent());
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        hideCoffee();
        handleIntent(intent);
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveCurrent();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("editing", editorOpen);
        if (editorOpen && current != null) {
            out.putLong("note", current.id);
            out.putString("text", input.getText().toString());
            out.putInt("color", current.color);
        }
    }

    @SuppressWarnings("deprecation")
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override
    public void onBackPressed() {
        if (!handleBack()) super.onBackPressed();
    }

    // ---------------------------------------------------------------- intents

    private static boolean wantsEditor(Intent i) {
        return i != null && (i.getLongExtra(EXTRA_NOTE_ID, -1) > 0 || ACTION_NEW.equals(i.getAction()));
    }

    private void handleIntent(Intent i) {
        if (i == null) return;
        long id = i.getLongExtra(EXTRA_NOTE_ID, -1);
        boolean animate = root.isLaidOut();
        if (id > 0) {
            Note n = store.find(id);
            if (n != null) openEditor(n, animate ? cards.get(id) : null, animate);
        } else if (ACTION_NEW.equals(i.getAction())) {
            openEditor(store.create(), animate ? fab : null, animate);
        }
    }

    // ------------------------------------------------------------------- grid

    private void render() {
        List<Note> all = store.all();
        HashSet<Long> keep = new HashSet<>();
        for (Note n : all) if (!n.isBlank()) keep.add(n.id);

        Iterator<Map.Entry<Long, LinearLayout>> it = cards.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, LinearLayout> e = it.next();
            if (!keep.contains(e.getKey())) {
                grid.removeView(e.getValue());
                it.remove();
            }
        }
        int pos = 0;
        for (Note n : all) {
            if (n.isBlank()) continue;
            LinearLayout card = cards.get(n.id);
            if (card == null) {
                card = Ui.makeCard(this, n);
                final long id = n.id;
                card.setOnClickListener(v -> {
                    Note note = store.find(id);
                    if (note != null) openEditor(note, v, true);
                });
                card.setOnLongClickListener(v -> {
                    showCardMenu(v, id);
                    return true;
                });
                cards.put(n.id, card);
                grid.addView(card, pos);
            } else {
                Ui.bindCard(card, n);
                int at = grid.indexOfChild(card);
                if (at != pos) {
                    grid.removeView(card);
                    grid.addView(card, pos);
                }
            }
            pos++;
        }
        empty.setVisibility(pos == 0 ? View.VISIBLE : View.GONE);
        countView.setText(pos == 0 ? "" : getResources().getQuantityString(R.plurals.count, pos, pos));
    }

    private LayoutTransition makeTransition() {
        LayoutTransition lt = new LayoutTransition();
        lt.enableTransitionType(LayoutTransition.CHANGING);
        lt.setDuration(240);
        lt.setStartDelay(LayoutTransition.APPEARING, 60);
        lt.setStartDelay(LayoutTransition.CHANGE_APPEARING, 0);
        lt.setStartDelay(LayoutTransition.CHANGE_DISAPPEARING, 60);
        lt.setStartDelay(LayoutTransition.DISAPPEARING, 0);
        lt.setAnimator(LayoutTransition.APPEARING, ObjectAnimator.ofPropertyValuesHolder((Object) null,
                PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 0.9f, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.9f, 1f)));
        lt.setAnimator(LayoutTransition.DISAPPEARING, ObjectAnimator.ofPropertyValuesHolder((Object) null,
                PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0f),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 0.9f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 0.9f)));
        for (int t = 0; t <= 4; t++) lt.setInterpolator(t, Ui.EASE);
        return lt;
    }

    private void playEntrance() {
        float dy = Ui.dp(this, 24);
        for (int i = 0; i < grid.getChildCount(); i++) {
            View v = grid.getChildAt(i);
            v.setAlpha(0f);
            v.setTranslationY(dy);
            v.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(i, 10) * 35L)
                    .setDuration(380).setInterpolator(Ui.EASE).start();
        }
        fab.setScaleX(0f);
        fab.setScaleY(0f);
        fab.animate().scaleX(1f).scaleY(1f).setStartDelay(120).setDuration(340)
                .setInterpolator(Ui.EASE).start();
    }

    private void showCardMenu(View anchor, long id) {
        anchor.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(R.string.delete);
        m.setOnMenuItemClickListener(item -> {
            Note n = store.find(id);
            if (n != null) {
                store.delete(id);
                render();
                showUndo(n);
            }
            return true;
        });
        m.show();
    }

    // ----------------------------------------------------------------- editor

    private void setupEditor() {
        findViewById(R.id.back).setOnClickListener(v -> closeEditor(false));
        findViewById(R.id.delete).setOnClickListener(v -> deleteCurrent());
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (binding) return;
                h.removeCallbacks(saveRunnable);
                h.postDelayed(saveRunnable, 450);
            }
        });
        int size = Ui.dp(this, 30), margin = Ui.dp(this, 7);
        for (int i = 0; i < Ui.NOTE_COLORS.length; i++) {
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(getColor(Ui.NOTE_COLORS[i]));
            dot.setBackground(d);
            dot.setContentDescription(getString(R.string.color) + " " + (i + 1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMargins(margin, 0, margin, 0);
            final int color = i;
            dot.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                setNoteColor(color);
            });
            colorRow.addView(dot, lp);
        }
    }

    private void openEditor(Note n, View from, boolean animate) {
        if (editorOpen && current != null && current != n) {
            saveCurrent();
            if (current.isBlank()) store.delete(current.id);
        }
        current = n;
        binding = true;
        input.setText(n.text);
        input.setSelection(input.length());
        binding = false;
        if (colorAnim != null) colorAnim.cancel();
        editor.setBackground(new ColorDrawable(Ui.noteColor(this, n.color)));
        markDots(n.color, false);
        updateEdited();
        hideUndo();

        boolean wasOpen = editorOpen;
        editorOpen = true;
        syncBack();
        if (reveal != null) reveal.cancel();
        editor.setVisibility(View.VISIBLE);

        if (animate && !wasOpen && from != null && root.isLaidOut()) {
            int[] c = centerOf(from);
            float start = Math.min(from.getWidth(), from.getHeight()) / 2f;
            reveal = ViewAnimationUtils.createCircularReveal(editor, c[0], c[1], start, farthest(c));
            reveal.setDuration(360);
            reveal.setInterpolator(Ui.EASE);
            reveal.start();
            editorContent.setAlpha(0f);
            editorContent.setTranslationY(Ui.dp(this, 18));
            editorContent.animate().alpha(1f).translationY(0f).setStartDelay(90).setDuration(300)
                    .setInterpolator(Ui.EASE).start();
        } else {
            editorContent.setAlpha(1f);
            editorContent.setTranslationY(0f);
        }
        if (n.isBlank()) {
            input.requestFocus();
            input.postDelayed(() -> {
                if (editorOpen) {
                    InputMethodManager imm = getSystemService(InputMethodManager.class);
                    if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                }
            }, animate ? 200 : 350);
        }
    }

    private void closeEditor(boolean deleted) {
        if (!editorOpen) return;
        if (!deleted) saveCurrent();
        hideKeyboard();
        Note n = current;
        if (!deleted && n.isBlank() && store.find(n.id) != null) store.delete(n.id);
        render();
        editorOpen = false;
        current = null;
        syncBack();

        View target = deleted || n.isBlank() ? null : cards.get(n.id);
        if (target == null) target = fab;
        if (!root.isLaidOut() || !editor.isAttachedToWindow()) {
            editor.setVisibility(View.GONE);
            return;
        }
        final View t = target;
        // let the grid lay out the (possibly new) card before aiming at it
        editor.post(() -> {
            if (editorOpen) return;
            int[] c = centerOf(t);
            float end = t == fab ? 0f : Math.min(t.getWidth(), t.getHeight()) / 2f;
            if (reveal != null) reveal.cancel();
            reveal = ViewAnimationUtils.createCircularReveal(editor, c[0], c[1], farthest(c), end);
            reveal.setDuration(300);
            reveal.setInterpolator(Ui.EASE);
            reveal.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator a) {
                    if (!editorOpen) editor.setVisibility(View.GONE);
                }
            });
            reveal.start();
            editorContent.animate().alpha(0f).setStartDelay(0).setDuration(160).start();
        });
    }

    private void deleteCurrent() {
        if (current == null) return;
        h.removeCallbacks(saveRunnable);
        Note n = current;
        n.text = input.getText().toString();
        boolean stored = store.find(n.id) != null;
        store.delete(n.id);
        closeEditor(true);
        if (stored && !n.isBlank()) showUndo(n);
    }

    private void saveCurrent() {
        h.removeCallbacks(saveRunnable);
        if (current == null || !editorOpen) return;
        String t = input.getText().toString();
        if (t.equals(current.text)) return;
        current.text = t;
        current.updated = System.currentTimeMillis();
        if (!current.isBlank() || store.find(current.id) != null) store.save(current);
        updateEdited();
        render();
    }

    private void setNoteColor(int color) {
        if (current == null || current.color == color) return;
        int from = Ui.noteColor(this, current.color), to = Ui.noteColor(this, color);
        current.color = color;
        markDots(color, true);
        if (colorAnim != null) colorAnim.cancel();
        final ColorDrawable bg = new ColorDrawable(from);
        editor.setBackground(bg);
        colorAnim = ValueAnimator.ofArgb(from, to);
        colorAnim.setDuration(260);
        colorAnim.addUpdateListener(a -> bg.setColor((int) a.getAnimatedValue()));
        colorAnim.start();
        String t = input.getText().toString();
        current.text = t;
        if (!current.isBlank() || store.find(current.id) != null) {
            store.save(current);
            render();
        }
    }

    private void markDots(int selected, boolean animate) {
        int ring = Ui.dp(this, 2);
        for (int i = 0; i < colorRow.getChildCount(); i++) {
            View dot = colorRow.getChildAt(i);
            boolean sel = i == selected;
            ((GradientDrawable) dot.getBackground()).setStroke(sel ? ring : Ui.dp(this, 1),
                    getColor(sel ? R.color.note_text : R.color.hairline));
            float s = sel ? 1.12f : 0.88f;
            if (animate) dot.animate().scaleX(s).scaleY(s).setDuration(200).setInterpolator(Ui.EASE).start();
            else {
                dot.setScaleX(s);
                dot.setScaleY(s);
            }
        }
    }

    private void updateEdited() {
        if (current == null) return;
        if (store.find(current.id) == null) {
            edited.setText(R.string.new_note);
            return;
        }
        long now = System.currentTimeMillis();
        if (now - current.updated < DateUtils.MINUTE_IN_MILLIS) edited.setText(R.string.edited_now);
        else edited.setText(getString(R.string.edited, DateUtils.getRelativeTimeSpanString(
                current.updated, now, DateUtils.MINUTE_IN_MILLIS)));
    }

    private void hideKeyboard() {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
    }

    private int[] centerOf(View v) {
        int[] a = new int[2], b = new int[2];
        v.getLocationInWindow(a);
        root.getLocationInWindow(b);
        return new int[]{a[0] - b[0] + v.getWidth() / 2, a[1] - b[1] + v.getHeight() / 2};
    }

    private float farthest(int[] c) {
        int w = root.getWidth(), hgt = root.getHeight();
        float dx = Math.max(c[0], w - c[0]), dy = Math.max(c[1], hgt - c[1]);
        return (float) Math.hypot(dx, dy);
    }

    // ------------------------------------------------------------------- undo

    private void showUndo(Note n) {
        lastDeleted = n;
        h.removeCallbacks(hideUndo);
        undoBar.animate().cancel();
        if (undoBar.getVisibility() != View.VISIBLE) {
            undoBar.setAlpha(0f);
            undoBar.setTranslationY(Ui.dp(this, 40));
        }
        undoBar.setVisibility(View.VISIBLE);
        undoBar.animate().alpha(1f).translationY(0f).setStartDelay(150).setDuration(280)
                .setInterpolator(Ui.EASE).withEndAction(null).start();
        h.postDelayed(hideUndo, 4000);
    }

    private void hideUndo() {
        h.removeCallbacks(hideUndo);
        if (undoBar.getVisibility() != View.VISIBLE) return;
        undoBar.animate().alpha(0f).translationY(Ui.dp(this, 40)).setStartDelay(0).setDuration(200)
                .setInterpolator(Ui.EASE).withEndAction(() -> undoBar.setVisibility(View.INVISIBLE)).start();
    }

    // ----------------------------------------------------------------- coffee

    private void showCoffee() {
        if (coffeeOpen) return;
        coffeeOpen = true;
        syncBack();
        coffeeSheet.setVisibility(View.VISIBLE);
        scrim.setAlpha(0f);
        scrim.animate().alpha(1f).setDuration(220).start();
        coffeeCard.setTranslationY(root.getHeight());
        coffeeCard.animate().translationY(0f).setDuration(380).setInterpolator(Ui.EASE).start();
    }

    private void hideCoffee() {
        if (!coffeeOpen) return;
        coffeeOpen = false;
        syncBack();
        scrim.animate().alpha(0f).setDuration(200).start();
        coffeeCard.animate().translationY(coffeeCard.getHeight()).setDuration(240).setInterpolator(Ui.EASE)
                .withEndAction(() -> {
                    if (!coffeeOpen) coffeeSheet.setVisibility(View.GONE);
                }).start();
    }

    // ------------------------------------------------------------------- back

    private boolean handleBack() {
        if (coffeeOpen) {
            hideCoffee();
            return true;
        }
        if (editorOpen) {
            closeEditor(false);
            return true;
        }
        return false;
    }

    private void syncBack() {
        if (Build.VERSION.SDK_INT < 33) return;
        boolean need = editorOpen || coffeeOpen;
        if (need && backCallback == null) backCallback = Back33.register(this, this::handleBack);
        else if (!need && backCallback != null) {
            Back33.unregister(this, backCallback);
            backCallback = null;
        }
    }

    @android.annotation.TargetApi(33)
    private static final class Back33 {
        static Object register(Activity a, Runnable r) {
            OnBackInvokedCallback cb = r::run;
            a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
            return cb;
        }

        static void unregister(Activity a, Object cb) {
            a.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((OnBackInvokedCallback) cb);
        }
    }

    // ----------------------------------------------------------------- insets

    @SuppressWarnings("deprecation")
    private void setupInsets() {
        final int fabMargin = Ui.dp(this, 22), undoMargin = Ui.dp(this, 104);
        final int sheetPad = Ui.dp(this, 20);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            int top, bottom, left, right, ime;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets s = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = s.top;
                bottom = s.bottom;
                left = s.left;
                right = s.right;
                ime = Math.max(ins.getInsets(WindowInsets.Type.ime()).bottom, bottom);
            } else {
                top = ins.getSystemWindowInsetTop();
                left = ins.getSystemWindowInsetLeft();
                right = ins.getSystemWindowInsetRight();
                bottom = ins.getStableInsetBottom();
                ime = Math.max(ins.getSystemWindowInsetBottom(), bottom);
            }
            content.setPadding(left + Ui.dp(this, 14), baseContentTop + top,
                    right + Ui.dp(this, 14), baseContentBottom + bottom);
            ((ViewGroup.MarginLayoutParams) fab.getLayoutParams()).setMargins(0, 0, fabMargin + right, fabMargin + bottom);
            ((ViewGroup.MarginLayoutParams) undoBar.getLayoutParams()).bottomMargin = undoMargin + bottom;
            editorContent.setPadding(left, top, right, ime);
            coffeeCard.setPadding(coffeeCard.getPaddingLeft(), coffeeCard.getPaddingTop(),
                    coffeeCard.getPaddingRight(), sheetPad + bottom);
            fab.requestLayout();
            undoBar.requestLayout();
            return ins;
        });
    }

    static Intent openNoteIntent(Context c, long id) {
        return new Intent(c, MainActivity.class)
                .putExtra(EXTRA_NOTE_ID, id)
                .setData(Uri.parse("simplenotes://note/" + id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}
