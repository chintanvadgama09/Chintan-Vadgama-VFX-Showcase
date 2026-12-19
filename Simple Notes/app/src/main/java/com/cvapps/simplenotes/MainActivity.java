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
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.RelativeSizeSpan;
import android.text.style.TypefaceSpan;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity implements Ui.CardHost {
    static final String EXTRA_NOTE_ID = "note_id";
    static final String ACTION_NEW = "com.cvapps.simplenotes.NEW_NOTE";
    static final String ACTION_NEW_LIST = "com.cvapps.simplenotes.NEW_LIST";
    static final String EXTRA_ADD_ITEM = "add_item";

    /** Change this to your own Buy Me a Coffee page. */
    static final String COFFEE_URL = "https://buymeacoffee.com/";

    private NoteStore store;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Map<Long, LinearLayout> cards = new HashMap<>();

    private FrameLayout root;
    private MasonryLayout grid, paletteGrid;
    private View content, empty, undoBar, editorContent;
    private View coffeeSheet, settingsSheet, openSheet, themePill;
    private ImageButton fab, backBtn, deleteBtn;
    private FrameLayout editor;
    private EditText input;
    private TextView countView, edited;
    private LinearLayout colorRow, themeRow;
    private Switch brightSwitch;

    private Note current;
    private boolean editorOpen, binding, dirty, pendingAddItem, fabHidden;
    private TodoEditor todo;
    private View modeTrack, modePill;
    private TextView modeNote, modeList;
    private final TypefaceSpan titleFace = new TypefaceSpan("sans-serif-medium");
    private final RelativeSizeSpan titleSize = new RelativeSizeSpan(1.2f);
    private Animator reveal;
    private ValueAnimator colorAnim;
    private int editorBg;
    private Note lastDeleted;
    private Object backCallback;
    private int baseContentTop, baseContentBottom;

    private final Runnable saveRunnable = this::saveCurrent;
    private final Runnable hideUndo = this::hideUndo;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        Prefs.applyTheme(this, base);
    }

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
        backBtn = findViewById(R.id.back);
        deleteBtn = findViewById(R.id.delete);
        countView = findViewById(R.id.count);
        coffeeSheet = findViewById(R.id.coffee_sheet);
        settingsSheet = findViewById(R.id.settings_sheet);
        baseContentTop = content.getPaddingTop();
        baseContentBottom = content.getPaddingBottom();

        setupInsets();
        setupEditor();
        setupSettings();
        setLightBars(!Prefs.isNight(this));

        fab.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            openEditor(store.create(Note.NOTE), fab, true);
        });
        fab.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            openEditor(store.create(Note.LIST), fab, true);
            return true;
        });
        ((ScrollView) findViewById(R.id.scroll)).setOnScrollChangeListener((v, x, y, ox, oy) -> {
            if (y > oy + 6 && y > Ui.dp(this, 64)) setFabVisible(false);
            else if (y < oy - 6 || y <= 0) setFabVisible(true);
        });
        findViewById(R.id.settings).setOnClickListener(v -> showSheet(settingsSheet, true));
        findViewById(R.id.coffee).setOnClickListener(v -> showSheet(coffeeSheet, true));
        findViewById(R.id.coffee_later).setOnClickListener(v -> hideSheet());
        findViewById(R.id.scrim).setOnClickListener(v -> hideSheet());
        findViewById(R.id.settings_scrim).setOnClickListener(v -> hideSheet());
        findViewById(R.id.coffee_go).setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(COFFEE_URL)));
            } catch (ActivityNotFoundException ignored) {
            }
            hideSheet();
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
        if (!launchedToNote && state == null) playEntrance();

        if (state != null) {
            if (state.getBoolean("editing")) {
                Note n = store.find(state.getLong("note"));
                if (n == null) {
                    n = store.create(state.getInt("type"));
                    n.text = state.getString("text", "");
                    n.color = state.getInt("color");
                }
                openEditor(n, null, false);
            }
            String sheet = state.getString("sheet");
            if ("settings".equals(sheet)) showSheet(settingsSheet, false);
            else if ("coffee".equals(sheet)) showSheet(coffeeSheet, false);
        } else {
            handleIntent(getIntent());
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Before Android 12 widgets can't hold day+night colors, so repaint them for the current system theme.
        if (Build.VERSION.SDK_INT < 31) NoteWidget.refreshAll(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        hideSheet();
        handleIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        if (editorOpen && current != null && current.isList()) todo.syncFromModel();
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
            out.putInt("type", current.type);
        }
        if (openSheet != null) out.putString("sheet", openSheet == settingsSheet ? "settings" : "coffee");
    }

    @SuppressWarnings("deprecation")
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override
    public void onBackPressed() {
        if (!handleBack()) super.onBackPressed();
    }

    // ---------------------------------------------------------------- intents

    private static boolean wantsEditor(Intent i) {
        return i != null && (i.getLongExtra(EXTRA_NOTE_ID, -1) > 0 || ACTION_NEW.equals(i.getAction())
                || ACTION_NEW_LIST.equals(i.getAction()));
    }

    private void handleIntent(Intent i) {
        if (i == null) return;
        long id = i.getLongExtra(EXTRA_NOTE_ID, -1);
        boolean animate = root.isLaidOut();
        if (id > 0) {
            Note n = store.find(id);
            if (n != null) {
                pendingAddItem = i.getBooleanExtra(EXTRA_ADD_ITEM, false);
                openEditor(n, animate ? cards.get(id) : null, animate);
            }
        } else if (ACTION_NEW.equals(i.getAction())) {
            openEditor(store.create(Note.NOTE), animate ? fab : null, animate);
        } else if (ACTION_NEW_LIST.equals(i.getAction())) {
            openEditor(store.create(Note.LIST), animate ? fab : null, animate);
        }
    }

    // ------------------------------------------------------------------- grid

    private void render() {
        render(false);
    }

    private void render(boolean animateColors) {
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
        int pos = 0, lists = 0;
        for (Note n : all) {
            if (n.isBlank()) continue;
            if (n.isList()) lists++;
            LinearLayout card = cards.get(n.id);
            if (card == null) {
                card = Ui.makeCard(this, n, this);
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
                Ui.bindCard(card, n, true);
                int at = grid.indexOfChild(card);
                if (at != pos) {
                    grid.removeView(card);
                    grid.addView(card, pos);
                }
            }
            pos++;
        }
        empty.setVisibility(pos == 0 ? View.VISIBLE : View.GONE);
        int notes = pos - lists;
        String nc = getResources().getQuantityString(R.plurals.count, notes, notes);
        String lc = getResources().getQuantityString(R.plurals.count_lists, lists, lists);
        countView.setText(pos == 0 ? "" : lists == 0 ? nc : notes == 0 ? lc : nc + "  ·  " + lc);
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
        todo = new TodoEditor(this, () -> {
            dirty = true;
            scheduleSave();
        });
        modeTrack = findViewById(R.id.mode_track);
        modePill = findViewById(R.id.mode_pill);
        modeNote = findViewById(R.id.mode_note);
        modeList = findViewById(R.id.mode_list);
        modeNote.setOnClickListener(v -> setMode(Note.NOTE));
        modeList.setOnClickListener(v -> setMode(Note.LIST));
        modeTrack.setBackground(Ui.round(0, Ui.dp(this, 19)));
        modePill.setBackground(Ui.round(0, Ui.dp(this, 16)));

        backBtn.setOnClickListener(v -> closeEditor(false));
        deleteBtn.setOnClickListener(v -> deleteCurrent());
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                styleTitleLine(s);
                if (binding) return;
                dirty = true;
                scheduleSave();
            }
        });
        int size = Ui.dp(this, 44);
        for (int i = 0; i < Prefs.COLORS; i++) {
            ColorDot dot = new ColorDot(this);
            dot.setContentDescription(getString(R.string.color) + " " + (i + 1));
            dot.setBackground(getDrawable(R.drawable.ripple_round));
            final int color = i;
            dot.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                setNoteColor(color);
            });
            colorRow.addView(dot, new LinearLayout.LayoutParams(size, size));
        }
    }

    private void scheduleSave() {
        h.removeCallbacks(saveRunnable);
        h.postDelayed(saveRunnable, 450);
    }

    /** The first line of a note reads as its title: a touch bigger and heavier, live as you type. */
    private void styleTitleLine(Editable s) {
        int nl = TextUtils.indexOf(s, '\n');
        int end = nl < 0 ? s.length() : nl;
        s.setSpan(titleFace, 0, end, Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        s.setSpan(titleSize, 0, end, Spanned.SPAN_INCLUSIVE_INCLUSIVE);
    }

    private void openEditor(Note n, View from, boolean animate) {
        if (editorOpen && current != null && current != n) {
            saveCurrent();
            pruneAndMaybeDelete(current);
        }
        current = n;
        dirty = false;
        if (n.isList()) n.items.removeIf(Note.Item::isBlank); // leftovers from an unfinished edit
        bindMode(false);
        if (colorAnim != null) colorAnim.cancel();
        markDots(n.color, false);
        paintEditor(Prefs.noteColor(this, n.color));
        updateEdited();
        hideUndo();

        boolean wasOpen = editorOpen;
        editorOpen = true;
        syncBack();
        if (reveal != null) reveal.cancel();
        editor.setVisibility(View.VISIBLE);
        setFabVisible(true);

        if (animate && !wasOpen && from != null && root.isLaidOut()) {
            int[] c = centerOf(from);
            float start = Math.min(from.getWidth(), from.getHeight()) / 2f;
            reveal = ViewAnimationUtils.createCircularReveal(editor, c[0], c[1], start, farthest(c));
            reveal.setDuration(380);
            reveal.setInterpolator(Ui.EASE);
            reveal.start();
            editorContent.setAlpha(0f);
            editorContent.setTranslationY(Ui.dp(this, 18));
            editorContent.animate().alpha(1f).translationY(0f).setStartDelay(90).setDuration(320)
                    .setInterpolator(Ui.EASE).start();
            if (n.isList()) todo.playEntrance(110);
            for (int i = 0; i < colorRow.getChildCount(); i++) {
                View d = colorRow.getChildAt(i);
                d.setScaleX(0.4f);
                d.setScaleY(0.4f);
                d.setAlpha(0f);
                d.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(160 + i * 30L).setDuration(300)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(2.2f)).start();
            }
        } else {
            editorContent.setAlpha(1f);
            editorContent.setTranslationY(0f);
        }
        boolean add = pendingAddItem;
        pendingAddItem = false;
        if (n.isList()) {
            if (add) editor.postDelayed(() -> todo.focusNewItem(), animate ? 220 : 120);
            else if (n.isBlank()) editor.postDelayed(() -> todo.focusFirstField(), animate ? 220 : 120);
        } else if (n.isBlank()) {
            input.requestFocus();
            input.postDelayed(() -> {
                if (editorOpen) {
                    InputMethodManager imm = getSystemService(InputMethodManager.class);
                    if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                }
            }, animate ? 200 : 350);
        }
    }

    /** Shows the note text or the checklist for the current note's type. */
    private void bindMode(boolean animate) {
        boolean list = current.isList();
        movePill(list, animate);
        View in = list ? todo.scroll : input, out = list ? input : todo.scroll;
        if (list) todo.bind(current);
        else {
            binding = true;
            input.setText(current.text);
            input.setSelection(input.length());
            binding = false;
        }
        in.animate().cancel();
        out.animate().cancel();
        if (!animate) {
            out.setVisibility(View.GONE);
            in.setVisibility(View.VISIBLE);
            in.setAlpha(1f);
            in.setTranslationY(0f);
            return;
        }
        float d = Ui.dp(this, 10);
        out.animate().alpha(0f).translationY(-d).setDuration(130).setStartDelay(0).setInterpolator(Ui.EASE)
                .withEndAction(() -> {
                    out.setVisibility(View.GONE);
                    out.setTranslationY(0f);
                    out.setAlpha(1f);
                }).start();
        in.setVisibility(View.VISIBLE);
        in.setAlpha(0f);
        in.setTranslationY(d);
        in.animate().alpha(1f).translationY(0f).setStartDelay(90).setDuration(280).setInterpolator(Ui.EASE)
                .withEndAction(null).start();
        if (list) todo.playEntrance(90);
    }

    private void setMode(int type) {
        if (current == null || current.type == type) return;
        modeTrack.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        h.removeCallbacks(saveRunnable);
        if (!current.isList()) current.text = input.getText().toString();
        if (type == Note.LIST) current.toList();
        else current.toNote();
        dirty = true;
        bindMode(true);
        paintEditor(editorBg);
        final boolean wasBlank = current.isBlank();
        if (type == Note.LIST) editor.postDelayed(() -> {
            if (current == null || !current.isList()) return;
            if (wasBlank) todo.focusFirstField();
            else todo.focusNewItem();
        }, 160);
        else {
            input.requestFocus();
            input.setSelection(input.length());
        }
        saveCurrent();
    }

    private void movePill(boolean list, boolean animate) {
        float x = list ? Ui.dp(this, 78) : 0f;
        if (animate) modePill.animate().translationX(x).setDuration(260).setInterpolator(Ui.EASE).start();
        else modePill.setTranslationX(x);
        modeNote.setSelected(!list);
        modeList.setSelected(list);
        paintMode();
    }

    private void paintMode() {
        int ink = Prefs.ink(editorBg), ink2 = Prefs.ink2(editorBg);
        ((GradientDrawable) modeTrack.getBackground()).setColor((ink & 0x00FFFFFF) | 0x14000000);
        ((GradientDrawable) modePill.getBackground()).setColor(ink);
        modeNote.setTextColor(modeNote.isSelected() ? editorBg : ink2);
        modeList.setTextColor(modeList.isSelected() ? editorBg : ink2);
    }

    /** Drops empty list rows; deletes the note entirely if nothing is left. */
    private void pruneAndMaybeDelete(Note n) {
        if (n.isList() && n.items.removeIf(Note.Item::isBlank) && store.find(n.id) != null && !n.isBlank())
            store.save(n);
        if (n.isBlank() && store.find(n.id) != null) store.delete(n.id);
    }

    private void closeEditor(boolean deleted) {
        if (!editorOpen) return;
        if (!deleted) saveCurrent();
        hideKeyboard();
        Note n = current;
        if (!deleted) pruneAndMaybeDelete(n);
        render();
        editorOpen = false;
        current = null;
        syncBack();
        setLightBars(!Prefs.isNight(this));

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
            reveal.setDuration(320);
            reveal.setInterpolator(Ui.EASE);
            reveal.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator a) {
                    if (!editorOpen) editor.setVisibility(View.GONE);
                }
            });
            reveal.start();
            editorContent.animate().alpha(0f).setStartDelay(0).setDuration(160).start();
            if (t != fab) {
                t.setScaleX(0.94f);
                t.setScaleY(0.94f);
                t.animate().scaleX(1f).scaleY(1f).setStartDelay(220).setDuration(420)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(2.5f)).start();
            }
        });
    }

    private void deleteCurrent() {
        if (current == null) return;
        h.removeCallbacks(saveRunnable);
        Note n = current;
        if (!n.isList()) n.text = input.getText().toString();
        boolean stored = store.find(n.id) != null;
        store.delete(n.id);
        closeEditor(true);
        if (stored && !n.isBlank()) showUndo(n);
    }

    private void saveCurrent() {
        h.removeCallbacks(saveRunnable);
        if (current == null || !editorOpen || !dirty) return;
        dirty = false;
        if (!current.isList()) current.text = input.getText().toString();
        current.updated = System.currentTimeMillis();
        if (!current.isBlank() || store.find(current.id) != null) store.save(current);
        updateEdited();
        render();
    }

    private void setNoteColor(int color) {
        if (current == null || current.color == color) return;
        current.color = color;
        markDots(color, true);
        animateEditorTo(Prefs.noteColor(this, color));
        dirty = true;
        saveCurrent();
    }

    private void animateEditorTo(int to) {
        if (colorAnim != null) colorAnim.cancel();
        colorAnim = ValueAnimator.ofArgb(editorBg, to);
        colorAnim.setDuration(300);
        colorAnim.setInterpolator(Ui.EASE);
        colorAnim.addUpdateListener(a -> paintEditor((int) a.getAnimatedValue()));
        colorAnim.start();
    }

    /** Background plus every piece of ink that sits on it, so text stays readable on any palette. */
    private void paintEditor(int bg) {
        editorBg = bg;
        Object d = editor.getBackground();
        if (d instanceof ColorDrawable) ((ColorDrawable) d).setColor(bg);
        else editor.setBackground(new ColorDrawable(bg));
        int ink = Prefs.ink(bg), ink2 = Prefs.ink2(bg);
        ColorStateList inkList = ColorStateList.valueOf(ink);
        backBtn.setImageTintList(inkList);
        deleteBtn.setImageTintList(inkList);
        input.setTextColor(ink);
        input.setHintTextColor(ink2);
        edited.setTextColor(ink2);
        todo.paint(bg);
        paintMode();
        for (int i = 0; i < colorRow.getChildCount(); i++) {
            ((ColorDot) colorRow.getChildAt(i)).setColors(Prefs.noteColor(this, i), ink);
        }
        if (editorOpen || current != null) setLightBars(Prefs.isLight(bg));
    }

    private void markDots(int selected, boolean animate) {
        for (int i = 0; i < colorRow.getChildCount(); i++) {
            ((ColorDot) colorRow.getChildAt(i)).setPicked(i == selected, animate);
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

    @SuppressWarnings("deprecation")
    private void setLightBars(boolean light) {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c == null) return;
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            c.setSystemBarsAppearance(light ? mask : 0, mask);
        } else {
            View d = getWindow().getDecorView();
            int mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    | (Build.VERSION.SDK_INT >= 27 ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
            int f = d.getSystemUiVisibility();
            d.setSystemUiVisibility(light ? f | mask : f & ~mask);
        }
    }

    @Override
    public void onToggleItem(long noteId, long itemId) {
        Note n = store.find(noteId);
        if (n == null) return;
        Note.Item it = n.findItem(itemId);
        if (it == null) return;
        it.done = !it.done;
        n.updated = System.currentTimeMillis();
        store.save(n);
        render();
    }

    private void setFabVisible(boolean show) {
        if (show == !fabHidden) return;
        fabHidden = !show;
        float off = fab.getHeight() + ((ViewGroup.MarginLayoutParams) fab.getLayoutParams()).bottomMargin;
        fab.animate().translationY(show ? 0f : off).setStartDelay(0).setDuration(show ? 260 : 200)
                .setInterpolator(Ui.EASE).start();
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

    // ----------------------------------------------------------------- sheets

    private void showSheet(View sheet, boolean animate) {
        if (openSheet == sheet) return;
        if (openSheet != null) hideSheet();
        openSheet = sheet;
        syncBack();
        View scrim = ((ViewGroup) sheet).getChildAt(0), card = ((ViewGroup) sheet).getChildAt(1);
        sheet.setVisibility(View.VISIBLE);
        scrim.animate().cancel();
        card.animate().cancel();
        if (sheet == settingsSheet) refreshSettings(false);
        if (!animate) {
            scrim.setAlpha(1f);
            card.setTranslationY(0f);
            return;
        }
        scrim.setAlpha(0f);
        scrim.animate().alpha(1f).setDuration(220).start();
        card.setTranslationY(root.getHeight());
        card.animate().translationY(0f).setDuration(380).setInterpolator(Ui.EASE).start();
    }

    private void hideSheet() {
        final View sheet = openSheet;
        if (sheet == null) return;
        openSheet = null;
        syncBack();
        View scrim = ((ViewGroup) sheet).getChildAt(0), card = ((ViewGroup) sheet).getChildAt(1);
        scrim.animate().alpha(0f).setDuration(200).start();
        card.animate().translationY(card.getHeight()).setDuration(240).setInterpolator(Ui.EASE)
                .withEndAction(() -> {
                    if (openSheet != sheet) sheet.setVisibility(View.GONE);
                }).start();
    }

    // --------------------------------------------------------------- settings

    private void setupSettings() {
        themePill = findViewById(R.id.theme_pill);
        themeRow = findViewById(R.id.theme_row);
        paletteGrid = findViewById(R.id.palette_grid);
        brightSwitch = findViewById(R.id.bright);

        int[] labels = {R.string.theme_system, R.string.theme_light, R.string.theme_dark};
        for (int i = 0; i < labels.length; i++) {
            TextView seg = new TextView(this);
            seg.setText(labels[i]);
            seg.setGravity(Gravity.CENTER);
            seg.setTextSize(14);
            seg.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            final int theme = i;
            seg.setOnClickListener(v -> pickTheme(theme));
            themeRow.addView(seg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        // size the sliding pill to one segment
        themeRow.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int w = (r - l) / 3;
            ViewGroup.LayoutParams lp = themePill.getLayoutParams();
            if (lp.width != w) {
                lp.width = w;
                themePill.setLayoutParams(lp);
                themePill.setTranslationX(w * Prefs.theme(this));
            }
        });

        for (int p = 0; p < Prefs.PALETTE_NAMES.length; p++) {
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 14));
            tile.setBackground(Ui.round(0, Ui.dp(this, 18)));
            tile.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(this, R.animator.press));
            TextView name = new TextView(this);
            name.setText(Prefs.PALETTE_NAMES[p]);
            name.setTextSize(14);
            name.setTextColor(getColor(R.color.text));
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tile.addView(name);
            LinearLayout sw = new LinearLayout(this);
            sw.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            swLp.topMargin = Ui.dp(this, 10);
            tile.addView(sw, swLp);
            int s = Ui.dp(this, 18);
            for (int i = 0; i < Prefs.COLORS; i++) {
                View dot = new View(this);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                dot.setBackground(g);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
                if (i > 0) lp.leftMargin = -Ui.dp(this, 4);
                sw.addView(dot, lp);
            }
            final int palette = p;
            tile.setOnClickListener(v -> pickPalette(palette));
            paletteGrid.addView(tile);
        }

        findViewById(R.id.bright_row).setOnClickListener(v -> {
            boolean on = !Prefs.brightInDark(this);
            Prefs.setBrightInDark(this, on);
            brightSwitch.setChecked(on);
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            applyColors();
        });
    }

    private void refreshSettings(boolean animate) {
        int theme = Prefs.theme(this);
        for (int i = 0; i < themeRow.getChildCount(); i++) {
            ((TextView) themeRow.getChildAt(i)).setTextColor(getColor(i == theme ? R.color.on_accent : R.color.text2));
        }
        float x = themePill.getWidth() * theme;
        if (animate) themePill.animate().translationX(x).setDuration(260).setInterpolator(Ui.EASE).start();
        else themePill.setTranslationX(x);

        int palette = Prefs.palette(this);
        boolean night = Prefs.isNight(this);
        int ring = getColor(R.color.text), tileBg = getColor(R.color.track);
        for (int p = 0; p < paletteGrid.getChildCount(); p++) {
            LinearLayout tile = (LinearLayout) paletteGrid.getChildAt(p);
            boolean sel = p == palette;
            GradientDrawable bg = (GradientDrawable) tile.getBackground();
            bg.setColor(tileBg);
            bg.setStroke(Ui.dp(this, 2), sel ? ring : tileBg);
            LinearLayout sw = (LinearLayout) tile.getChildAt(1);
            for (int i = 0; i < sw.getChildCount(); i++) {
                GradientDrawable g = (GradientDrawable) sw.getChildAt(i).getBackground();
                g.setColor(Prefs.noteColor(this, p, i, night));
                g.setStroke(Ui.dp(this, 1.5f), tileBg);
            }
        }
        brightSwitch.setChecked(Prefs.brightInDark(this));
    }

    private void pickTheme(int theme) {
        if (theme == Prefs.theme(this)) return;
        themeRow.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        Prefs.setTheme(this, theme);
        refreshSettings(true);
        NoteWidget.refreshAll(this);
        // let the pill finish sliding, then rebuild the screen in the new theme
        h.postDelayed(this::recreate, 240);
    }

    private void pickPalette(int palette) {
        if (palette == Prefs.palette(this)) return;
        paletteGrid.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        Prefs.setPalette(this, palette);
        applyColors();
    }

    /** Re-tint everything after a palette or bright-mode change, with a soft cross-fade. */
    private void applyColors() {
        refreshSettings(true);
        render(true);
        if (current != null) {
            markDots(current.color, false);
            animateEditorTo(Prefs.noteColor(this, current.color));
        }
        NoteWidget.refreshAll(this);
    }

    // ------------------------------------------------------------------- back

    private boolean handleBack() {
        if (openSheet != null) {
            hideSheet();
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
        boolean need = editorOpen || openSheet != null;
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
        final View coffeeCard = findViewById(R.id.coffee_card), settingsCard = findViewById(R.id.settings_card);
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
            for (View card : new View[]{coffeeCard, settingsCard}) {
                card.setPadding(card.getPaddingLeft(), card.getPaddingTop(), card.getPaddingRight(), sheetPad + bottom);
            }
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
