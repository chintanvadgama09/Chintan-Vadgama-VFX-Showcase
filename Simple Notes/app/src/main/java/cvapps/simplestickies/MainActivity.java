package cvapps.simplestickies;

import android.animation.Animator;
import android.animation.AnimatorInflater;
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
import android.graphics.Bitmap;
import android.graphics.Insets;
import android.graphics.RectF;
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
import android.view.PixelCopy;
import android.view.ViewAnimationUtils;
import android.view.ViewTreeObserver;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.window.BackEvent;
import android.window.OnBackAnimationCallback;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity implements Ui.CardHost, Sync.Listener {
    static final String EXTRA_NOTE_ID = "note_id";
    static final String ACTION_NEW = "cvapps.simplestickies.NEW_NOTE";
    static final String ACTION_NEW_LIST = "cvapps.simplestickies.NEW_LIST";
    static final String EXTRA_ADD_ITEM = "add_item";

    /** Buy Me a Coffee page. */
    static final String COFFEE_URL = "https://buymeacoffee.com/chintanvadgama";

    private NoteStore store;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Map<Long, LinearLayout> cards = new HashMap<>();

    private FrameLayout root;
    private MasonryLayout grid, paletteGrid;
    private View content, empty, undoBar, editorContent;
    private SheetLayout coffeeSheet, settingsSheet, openSheet;
    private View themePill, cornerPill;
    private LinearLayout cornerRow;
    /** The corner style on screen right now, as a {@link Prefs#CORNER_SCALE} value; it differs mid-animation. */
    private float shownCorners = -1;
    private ValueAnimator cornerAnim;
    private ImageButton fab, backBtn, deleteBtn;
    private FrameLayout editor;
    private EditText input;
    private TextView countView, edited;
    private LinearLayout colorRow, themeRow;
    private Switch brightSwitch;
    private Sync sync;
    private ImageView syncIcon;
    private TextView syncTitle, syncSub, syncBtn;
    private ObjectAnimator syncSpin;

    private Note current;
    private boolean editorOpen, binding, dirty, pendingAddItem, fabHidden;
    private TodoEditor todo;
    private View modeTrack, modePill;
    private TextView modeNote, modeList;
    private final TypefaceSpan titleFace = new TypefaceSpan("sans-serif-medium");
    private final RelativeSizeSpan titleSize = new RelativeSizeSpan(1.2f);
    private Morph morph;
    private View titleBar, searchBar, searchBtn;
    private EditText searchInput;
    private boolean searching;
    private LayoutTransition gridMotion;
    private HoldMenu holdMenu;
    private int shownTheme;
    /** Picture of the old theme, handed to the rebuilt screen so the new one can grow out of the button you tapped. */
    private static Bitmap oldLook;
    private static int oldX, oldY;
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
        shownTheme = Prefs.theme(base);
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
        sync = Sync.get(this);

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
        setupSync();
        setLightBars(!Prefs.isNight(this));

        fab.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            closeSearch();
            openEditor(store.create(Note.NOTE), fab, true);
        });
        fab.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            closeSearch();
            openEditor(store.create(Note.LIST), fab, true);
            return true;
        });
        ((ScrollView) findViewById(R.id.scroll)).setOnScrollChangeListener((v, x, y, ox, oy) -> {
            if (y > oy + 6 && y > Ui.dp(this, 64)) setFabVisible(false);
            else if (y < oy - 6 || y <= 0) setFabVisible(true);
        });
        findViewById(R.id.settings).setOnClickListener(v -> showSheet(settingsSheet, true));
        setupSearch();
        findViewById(R.id.coffee).setOnClickListener(v -> showSheet(coffeeSheet, true));
        findViewById(R.id.coffee_later).setOnClickListener(v -> hideSheet());
        coffeeSheet.setOnDismiss(this::hideSheet);
        settingsSheet.setOnDismiss(this::hideSheet);
        empty.setOnClickListener(v -> {
            if (!searching) openEditor(store.create(Note.NOTE), findViewById(R.id.empty_art), true);
        });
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
        gridMotion = makeTransition();
        grid.setLayoutTransition(gridMotion);
        if (!launchedToNote && state == null) playEntrance();
        revealNewLook();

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
        if (Prefs.theme(this) != shownTheme) { // another phone changed it while this screen was in the background
            recreate();
            return;
        }
        // Before Android 12 widgets can't hold day+night colors, so repaint them for the current system theme.
        if (Build.VERSION.SDK_INT < 31) NoteWidget.refreshAll(this);
        sync.setListener(this);
        if (sync.email() != null) {
            SyncJob.schedulePeriodic(this);
            sync.sync(null);
        }
        refreshSync();
    }

    @Override
    protected void onStop() {
        super.onStop();
        sync.setListener(null);
        if (holdMenu != null) holdMenu.dismiss();
        if (syncSpin != null) syncSpin.cancel();
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req == Sync.REQ_SIGN_IN) sync.onSignInResult(this, data);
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
                || ACTION_NEW_LIST.equals(i.getAction()) || Intent.ACTION_SEND.equals(i.getAction()));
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
            closeSearch();
            openEditor(store.create(Note.NOTE), animate ? fab : null, animate);
        } else if (ACTION_NEW_LIST.equals(i.getAction())) {
            closeSearch();
            openEditor(store.create(Note.LIST), animate ? fab : null, animate);
        } else if (Intent.ACTION_SEND.equals(i.getAction())
                && (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            receiveShared(i, animate);
        }
    }

    /** Text shared from another app becomes a new sticky, saved right away and open for editing. */
    private void receiveShared(Intent i, boolean animate) {
        CharSequence body = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
        String subject = i.getStringExtra(Intent.EXTRA_SUBJECT);
        String text = body == null ? "" : body.toString().trim();
        if (subject != null && !subject.trim().isEmpty() && !text.startsWith(subject.trim()))
            text = text.isEmpty() ? subject.trim() : subject.trim() + "\n" + text;
        setIntent(new Intent(this, MainActivity.class)); // don't make it twice
        if (text.isEmpty()) return;
        closeSearch();
        Note n = store.create(Note.NOTE);
        n.text = text;
        if (Note.looksLikeList(text)) n.toList(); // a list shared from here (or a checklist from elsewhere) stays a list
        store.save(n);
        render();
        openEditor(n, animate ? fab : null, animate);
    }

    private void share(long id) {
        Note n = store.find(id);
        if (n == null || n.isBlank()) return;
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, n.asText());
        if (!n.title().isEmpty()) send.putExtra(Intent.EXTRA_TITLE, n.title());
        try {
            startActivity(Intent.createChooser(send, null));
        } catch (ActivityNotFoundException ignored) {
        }
    }

    private void toggleTop(long id) {
        Note n = store.find(id);
        if (n == null) return;
        n.top = !n.top;
        n.touch();
        store.save(n);
        render();
        Toast.makeText(this, n.top ? R.string.on_top_done : R.string.off_top_done, Toast.LENGTH_SHORT).show();
    }

    // ----------------------------------------------------------------- search

    private void setupSearch() {
        Ui.find = new String[0]; // a rebuilt screen starts without a search
        titleBar = findViewById(R.id.title_bar);
        searchBar = findViewById(R.id.search_bar);
        searchBtn = findViewById(R.id.search_btn);
        searchInput = findViewById(R.id.search_input);
        searchBar.setBackground(Ui.round(getColor(R.color.track), Ui.dp(this, 26)));
        searchBtn.setOnClickListener(v -> openSearch());
        findViewById(R.id.search_close).setOnClickListener(v -> closeSearch());
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String q = s.toString().trim().toLowerCase(Locale.ROOT);
                Ui.find = q.isEmpty() ? new String[0] : q.split("\\s+");
                render();
            }
        });
        searchInput.setOnEditorActionListener((v, action, e) -> {
            keyboardOff(v);
            return true;
        });
    }

    private void openSearch() {
        if (searching) return;
        searching = true;
        syncBack();
        searchBar.animate().cancel();
        searchBar.setVisibility(View.VISIBLE);
        // the bar grows out of the search button
        searchBar.setPivotX(searchBtn.getLeft() + searchBtn.getWidth() / 2f);
        searchBar.setPivotY(searchBar.getHeight() / 2f);
        searchBar.setScaleX(0.3f);
        searchBar.setScaleY(0.8f);
        searchBar.setAlpha(0f);
        searchBar.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(0).setDuration(460)
                .setInterpolator(Ui.SOFT_SPRING).withEndAction(null).start();
        titleBar.animate().alpha(0f).translationY(-Ui.dp(this, 10)).setStartDelay(0).setDuration(160)
                .setInterpolator(Ui.EASE).withEndAction(() -> {
                    if (searching) titleBar.setVisibility(View.INVISIBLE);
                }).start();
        searchInput.requestFocus();
        searchInput.postDelayed(() -> {
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            if (imm != null && searching && searchInput.hasFocus()) imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
        }, 80);
    }

    private void closeSearch() {
        if (!searching) return;
        searching = false;
        syncBack();
        keyboardOff(searchInput);
        searchInput.clearFocus();
        searchInput.setText("");
        titleBar.setVisibility(View.VISIBLE);
        titleBar.animate().alpha(1f).translationY(0f).setStartDelay(60).setDuration(420)
                .setInterpolator(Ui.SOFT_SPRING).withEndAction(null).start();
        searchBar.animate().alpha(0f).scaleX(0.9f).setStartDelay(0).setDuration(150).setInterpolator(Ui.EASE)
                .withEndAction(() -> {
                    if (!searching) searchBar.setVisibility(View.INVISIBLE);
                }).start();
    }

    private void keyboardOff(View v) {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    // ------------------------------------------------------------------- grid

    private void render() {
        // behind an open note nobody sees the cards move, so they just go where they belong
        LayoutTransition want = editorOpen ? null : gridMotion;
        if (grid.getLayoutTransition() != want) grid.setLayoutTransition(want);
        List<Note> all = store.all();
        all.removeIf(Note::isBlank);

        // Only the order changed (a note went to the top): every card glides to its new place.
        HashMap<View, int[]> was = null;
        if (want != null && grid.isLaidOut() && !inOrder(all)) {
            boolean same = all.size() == grid.getChildCount();
            for (Note n : all) same &= cards.containsKey(n.id);
            if (same) {
                was = new HashMap<>();
                for (int i = 0; i < grid.getChildCount(); i++) {
                    View v = grid.getChildAt(i);
                    was.put(v, new int[]{v.getLeft(), v.getTop()});
                }
                grid.setLayoutTransition(null);
            }
        }

        HashSet<Long> keep = new HashSet<>();
        for (Note n : all) keep.add(n.id);
        Iterator<Map.Entry<Long, LinearLayout>> it = cards.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, LinearLayout> e = it.next();
            if (!keep.contains(e.getKey())) {
                grid.removeView(e.getValue());
                it.remove();
            }
        }
        int pos = 0, shown = 0, lists = 0;
        for (Note n : all) {
            boolean match = n.matches(Ui.find);
            if (match) {
                shown++;
                if (n.isList()) lists++;
            }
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
                card.setVisibility(match ? View.VISIBLE : View.GONE);
                grid.addView(card, pos);
            } else {
                Ui.bindCard(card, n, true);
                int at = grid.indexOfChild(card);
                if (at != pos) {
                    grid.removeView(card);
                    grid.addView(card, pos);
                }
                if ((card.getVisibility() == View.VISIBLE) != match) card.setVisibility(match ? View.VISIBLE : View.GONE);
            }
            pos++;
        }
        if (was != null) glide(was);
        boolean finding = Ui.find.length > 0;
        searchBtn.setVisibility(all.isEmpty() && !searching ? View.GONE : View.VISIBLE);
        showEmpty(shown == 0, finding);
        int notes = shown - lists;
        String nc = getResources().getQuantityString(R.plurals.count, notes, notes);
        String lc = getResources().getQuantityString(R.plurals.count_lists, lists, lists);
        if (finding) countView.setText(shown == 0 ? "" : getResources().getQuantityString(R.plurals.found, shown, shown));
        else countView.setText(shown == 0 ? "" : lists == 0 ? nc : notes == 0 ? lc : nc + "  ·  " + lc);
    }

    private boolean inOrder(List<Note> all) {
        if (all.size() != grid.getChildCount()) return true; // something was added or removed: not a pure move
        for (int i = 0; i < all.size(); i++) if (grid.getChildAt(i) != cards.get(all.get(i).id)) return false;
        return true;
    }

    private void glide(Map<View, int[]> was) {
        grid.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                grid.getViewTreeObserver().removeOnPreDrawListener(this);
                for (Map.Entry<View, int[]> e : was.entrySet()) {
                    View v = e.getKey();
                    float dx = e.getValue()[0] - v.getLeft(), dy = e.getValue()[1] - v.getTop();
                    if (dx == 0 && dy == 0) continue;
                    v.setTranslationX(dx);
                    v.setTranslationY(dy);
                    v.animate().translationX(0f).translationY(0f).setStartDelay(0).setDuration(620)
                            .setInterpolator(Ui.SOFT_SPRING).start();
                }
                if (!editorOpen) grid.setLayoutTransition(gridMotion);
                return true;
            }
        });
    }

    private void showEmpty(boolean show, boolean finding) {
        ((TextView) findViewById(R.id.empty_title)).setText(finding ? R.string.found_none : R.string.empty_title);
        ((TextView) findViewById(R.id.empty_sub)).setText(finding ? R.string.found_none_sub : R.string.empty_sub);
        if (show == (empty.getVisibility() == View.VISIBLE)) return;
        empty.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        for (int i = 0; i < ((ViewGroup) empty).getChildCount(); i++) {
            View v = ((ViewGroup) empty).getChildAt(i);
            v.setAlpha(0f);
            if (i == 0) {
                v.setScaleX(0.4f);
                v.setScaleY(0.4f);
                v.setRotation(-40f);
                v.animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(-6f);
            } else {
                v.setTranslationY(Ui.dp(this, 16));
                v.animate().alpha(1f).translationY(0f);
            }
            v.animate().setStartDelay(120 + i * 60L).setDuration(i == 0 ? 700 : 480)
                    .setInterpolator(i == 0 ? Ui.SPRING : Ui.SOFT_SPRING).start();
        }
    }

    private LayoutTransition makeTransition() {
        LayoutTransition lt = new LayoutTransition();
        lt.enableTransitionType(LayoutTransition.CHANGING);
        lt.setDuration(380);
        lt.setDuration(LayoutTransition.DISAPPEARING, 200);
        lt.setStartDelay(LayoutTransition.APPEARING, 60);
        lt.setStartDelay(LayoutTransition.CHANGE_APPEARING, 0);
        lt.setStartDelay(LayoutTransition.CHANGE_DISAPPEARING, 60);
        lt.setStartDelay(LayoutTransition.DISAPPEARING, 0);
        lt.setAnimator(LayoutTransition.APPEARING, ObjectAnimator.ofPropertyValuesHolder((Object) null,
                PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 0.8f, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.8f, 1f)));
        lt.setAnimator(LayoutTransition.DISAPPEARING, ObjectAnimator.ofPropertyValuesHolder((Object) null,
                PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0f),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 0.7f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 0.7f)));
        for (int t = 0; t <= 4; t++) lt.setInterpolator(t, t == LayoutTransition.DISAPPEARING ? Ui.EASE : Ui.SOFT_SPRING);
        return lt;
    }

    private void playEntrance() {
        float dy = Ui.dp(this, 48);
        for (int i = 0; i < grid.getChildCount(); i++) {
            View v = grid.getChildAt(i);
            v.setAlpha(0f);
            v.setTranslationY(dy);
            v.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(i, 10) * 40L)
                    .setDuration(560).setInterpolator(Ui.SOFT_SPRING).start();
        }
        fab.setScaleX(0f);
        fab.setScaleY(0f);
        fab.setRotation(-135f);
        fab.animate().scaleX(1f).scaleY(1f).rotation(0f).setStartDelay(160).setDuration(620)
                .setInterpolator(Ui.SPRING).start();
    }

    /** Hold a card: it lifts, everything else steps back, and a small menu unfolds from it. */
    private void showCardMenu(View card, long id) {
        card.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        card.getParent().requestDisallowInterceptTouchEvent(true);
        card.setPressed(false);
        card.setStateListAnimator(null);
        card.animate().scaleX(1.04f).scaleY(1.04f).translationZ(Ui.dp(this, 12)).setStartDelay(0)
                .setDuration(460).setInterpolator(Ui.SPRING).withEndAction(null).start();
        dimAllBut(card, 0.28f);
        holdMenu = new HoldMenu(this)
                .add(R.drawable.ic_home_add, R.string.pin, () -> pinToHome(id))
                .add(R.drawable.ic_keep, onTop(id) ? R.string.off_top : R.string.on_top, () -> toggleTop(id))
                .add(R.drawable.ic_share, R.string.share, () -> share(id))
                .add(R.drawable.ic_delete, R.string.delete, () -> {
                    Note n = store.find(id);
                    if (n == null) return;
                    store.delete(id);
                    render();
                    showUndo(n);
                });
        holdMenu.show(card, root, content.getPaddingTop(), content.getPaddingBottom() - baseContentBottom, () -> {
            holdMenu = null;
            dimAllBut(card, 1f);
            card.animate().scaleX(1f).scaleY(1f).translationZ(0f).setDuration(260).setInterpolator(Ui.EASE)
                    .withEndAction(() -> card.setStateListAnimator(
                            AnimatorInflater.loadStateListAnimator(this, R.animator.press))).start();
        });
    }

    private boolean onTop(long id) {
        Note n = store.find(id);
        return n != null && n.top;
    }

    private void dimAllBut(View card, float alpha) {
        for (int i = 0; i < grid.getChildCount(); i++) {
            View v = grid.getChildAt(i);
            if (v != card) v.animate().alpha(alpha).translationY(0f).setStartDelay(0).setDuration(200)
                    .setInterpolator(Ui.EASE).start();
        }
        ViewGroup c = (ViewGroup) content;
        for (int i = 0; i < c.getChildCount(); i++) {
            View v = c.getChildAt(i);
            if (v != grid) v.animate().alpha(alpha).setDuration(200).start();
        }
        fab.animate().alpha(alpha).setStartDelay(0).setDuration(200).start();
    }

    private void pinToHome(long id) {
        Note n = store.find(id);
        if (n != null && !NoteWidget.pin(this, n))
            Toast.makeText(this, R.string.pin_unsupported, Toast.LENGTH_LONG).show();
    }

    // ----------------------------------------------------------------- editor

    private void setupEditor() {
        todo = new TodoEditor(this, new TodoEditor.Host() {
            @Override
            public void onListChanged() {
                dirty = true;
                scheduleSave();
            }

            @Override
            public void onAllDone(View at) {
                celebrate(at);
            }
        });
        morph = new Morph(editor, (r, open) -> {
            boolean full = open >= 1f || root.getWidth() == 0;
            float s = full ? 1f : r.width() / root.getWidth();
            editorContent.setPivotX(0f);
            editorContent.setPivotY(0f);
            editorContent.setScaleX(s);
            editorContent.setScaleY(s);
            editorContent.setTranslationX(full ? 0f : r.left);
            editorContent.setTranslationY(full ? 0f : r.top);
            editorContent.setAlpha(Math.max(0f, Math.min(1f, (open - 0.2f) / 0.5f)));
            editor.setAlpha(Math.min(1f, open * 8f)); // cross-fades with the card underneath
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
        editor.setVisibility(View.VISIBLE);
        setFabVisible(true);

        if (animate && !wasOpen && from != null && root.isLaidOut()) {
            // the card (or the + button) itself grows into the open note
            morph.cancel();
            float corner = Prefs.corner(this, Ui.CARD_CORNER);
            morph.set(rectOf(from), from == fab ? fab.getWidth() / 2f : corner, 0f);
            morph.run(fullRect(), corner, 1f, 440, Ui.EASE, morph::rest);
            if (n.isList()) todo.playEntrance(100);
            for (int i = 0; i < colorRow.getChildCount(); i++) {
                View d = colorRow.getChildAt(i);
                d.setScaleX(0.2f);
                d.setScaleY(0.2f);
                d.setAlpha(0f);
                d.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(170 + i * 35L).setDuration(520)
                        .setInterpolator(Ui.SPRING).start();
            }
        } else if (!wasOpen) {
            morph.rest();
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
        if (animate) modePill.animate().translationX(x).setDuration(420).setInterpolator(Ui.SOFT_SPRING).start();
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

        if (!root.isLaidOut() || !editor.isAttachedToWindow()) {
            morph.cancel();
            editor.setVisibility(View.GONE);
            return;
        }
        // a kept note goes back into its card, a deleted one into the Undo pill, an empty one into the + button
        View shown = deleted || n.isBlank() ? null : cards.get(n.id);
        final View card = shown != null && shown.getVisibility() == View.VISIBLE ? shown : null;
        final View t = card != null ? card : deleted && !n.isBlank() ? undoBar : fab;
        // let the grid lay out the (possibly new) card before aiming at it
        editor.post(() -> {
            if (editorOpen) return;
            RectF to = rectOf(t);
            morph.run(to, t == card ? Prefs.corner(this, Ui.CARD_CORNER) : to.height() / 2f, 0f, 360, Ui.EASE,
                    () -> editor.setVisibility(View.GONE));
            if (t == undoBar) return;
            if (t == fab) {
                fab.setRotation(-90f);
                fab.animate().rotation(0f).setStartDelay(140).setDuration(560).setInterpolator(Ui.SPRING).start();
                return;
            }
            t.setScaleX(0.95f);
            t.setScaleY(0.95f);
            t.animate().scaleX(1f).scaleY(1f).setStartDelay(200).setDuration(520).setInterpolator(Ui.SPRING).start();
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
        current.touch();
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

    /** Where a view sits on screen, ignoring any press or bounce it is in the middle of. */
    private RectF rectOf(View v) {
        int[] a = new int[2], b = new int[2];
        ((View) v.getParent()).getLocationInWindow(a);
        root.getLocationInWindow(b);
        float x = a[0] - b[0] + v.getLeft(), y = a[1] - b[1] + v.getTop();
        return new RectF(x, y, x + v.getWidth(), y + v.getHeight());
    }

    private RectF fullRect() {
        return new RectF(0, 0, root.getWidth(), root.getHeight());
    }

    private void celebrate(View at) {
        int[] a = new int[2], b = new int[2];
        at.getLocationInWindow(a);
        root.getLocationInWindow(b);
        Confetti.burst(root, a[0] - b[0] + at.getWidth() / 2f, a[1] - b[1] + at.getHeight() / 2f);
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
        n.touch();
        store.save(n);
        render();
        if (it.done && n.allDone() && cards.get(noteId) != null) celebrate(cards.get(noteId));
    }

    private void setFabVisible(boolean show) {
        if (show == !fabHidden) return;
        fabHidden = !show;
        float off = fab.getHeight() + ((ViewGroup.MarginLayoutParams) fab.getLayoutParams()).bottomMargin;
        fab.animate().translationY(show ? 0f : off).setStartDelay(0).setDuration(show ? 480 : 220)
                .setInterpolator(show ? Ui.SOFT_SPRING : Ui.EASE).start();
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
        undoBar.animate().alpha(1f).translationY(0f).setStartDelay(150).setDuration(480)
                .setInterpolator(Ui.SPRING).withEndAction(null).start();
        h.postDelayed(hideUndo, 4000);
    }

    private void hideUndo() {
        h.removeCallbacks(hideUndo);
        if (undoBar.getVisibility() != View.VISIBLE) return;
        undoBar.animate().alpha(0f).translationY(Ui.dp(this, 40)).setStartDelay(0).setDuration(200)
                .setInterpolator(Ui.EASE).withEndAction(() -> undoBar.setVisibility(View.INVISIBLE)).start();
    }

    // ----------------------------------------------------------------- sheets

    private void showSheet(SheetLayout sheet, boolean animate) {
        if (openSheet == sheet) return;
        if (openSheet != null) hideSheet();
        openSheet = sheet;
        syncBack();
        View scrim = sheet.getChildAt(0), card = sheet.getChildAt(1);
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
        card.animate().translationY(0f).setDuration(420).setInterpolator(Ui.EASE).withEndAction(null).start();
        // the content follows the sheet up, one row after another
        ViewGroup rows = (ViewGroup) (card instanceof ScrollView ? ((ViewGroup) card).getChildAt(0) : card);
        for (int i = 1; i < rows.getChildCount(); i++) {
            View v = rows.getChildAt(i);
            v.setAlpha(0f);
            v.setTranslationY(Ui.dp(this, 28));
            v.animate().alpha(1f).translationY(0f).setStartDelay(60 + i * 28L).setDuration(480)
                    .setInterpolator(Ui.SOFT_SPRING).start();
        }
    }

    private void hideSheet() {
        final SheetLayout sheet = openSheet;
        if (sheet == null) return;
        openSheet = null;
        syncBack();
        View scrim = sheet.getChildAt(0), card = sheet.getChildAt(1);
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

        cornerPill = findViewById(R.id.corner_pill);
        cornerRow = findViewById(R.id.corner_row);
        int[] corners = {R.string.corners_sharp, R.string.corners_small, R.string.corners_medium, R.string.corners_round};
        for (int i = 0; i < corners.length; i++) {
            LinearLayout seg = new LinearLayout(this);
            seg.setGravity(Gravity.CENTER);
            seg.setContentDescription(getString(corners[i]));
            View shape = new View(this); // a little square with these corners
            shape.setBackground(Ui.round(0, Ui.dp(this, 5) * Prefs.CORNER_SCALE[i]));
            shape.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            seg.addView(shape, new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
            TextView name = new TextView(this);
            name.setText(corners[i]);
            name.setTextSize(14);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.leftMargin = Ui.dp(this, 6);
            seg.addView(name, nlp);
            final int level = i;
            seg.setOnClickListener(v -> pickCorners(level));
            cornerRow.addView(seg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        cornerRow.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int w = (r - l) / Prefs.CORNER_SCALE.length;
            ViewGroup.LayoutParams lp = cornerPill.getLayoutParams();
            if (lp.width != w) {
                lp.width = w;
                cornerPill.setLayoutParams(lp);
                cornerPill.setTranslationX(w * Prefs.corners(this));
            }
        });
        // the sheets share one drawable from resources: give each its own before reshaping it
        findViewById(R.id.settings_card).getBackground().mutate();
        findViewById(R.id.coffee_card).getBackground().mutate();
        applyCorners(Prefs.cornerScale(this));

        findViewById(R.id.bright_row).setOnClickListener(v -> {
            boolean on = !Prefs.brightInDark(this);
            Prefs.setBrightInDark(this, on);
            brightSwitch.setChecked(on);
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            applyColors();
            NoteWidget.refreshAll(this);
        });
    }

    private void setupSync() {
        syncIcon = findViewById(R.id.sync_icon);
        syncTitle = findViewById(R.id.sync_title);
        syncSub = findViewById(R.id.sync_sub);
        syncBtn = findViewById(R.id.sync_btn);
        syncSpin = ObjectAnimator.ofFloat(syncIcon, View.ROTATION, 0f, 360f);
        syncSpin.setDuration(900);
        syncSpin.setInterpolator(new android.view.animation.LinearInterpolator());
        syncSpin.setRepeatCount(ValueAnimator.INFINITE);
        syncSpin.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationRepeat(Animator a) {
                // finish the turn instead of snapping back
                if (sync.state() != Sync.RUNNING) a.cancel();
            }
        });
        findViewById(R.id.sync_row).setOnClickListener(v -> {
            if (sync.state() == Sync.RUNNING) return;
            if (sync.email() == null || sync.state() == Sync.SIGN_IN_AGAIN) sync.signIn(this);
            else sync.sync(null);
        });
        syncBtn.setOnClickListener(v -> {
            if (sync.state() == Sync.RUNNING && sync.email() == null) return;
            if (sync.email() == null) sync.signIn(this);
            else new android.app.AlertDialog.Builder(this)
                    .setTitle(R.string.sign_out_title)
                    .setMessage(R.string.sign_out_body)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.sign_out, (d, w) -> sync.signOut())
                    .show();
        });
    }

    private void refreshSync() {
        String email = sync.email();
        int state = sync.state();
        boolean in = email != null;
        syncTitle.setText(in ? email : getString(R.string.sync_off_title));
        long last = sync.lastSync(), now = System.currentTimeMillis();
        CharSequence sub;
        if (state == Sync.RUNNING) sub = getString(in ? R.string.syncing : R.string.signing_in);
        else if (!in) sub = getString(R.string.sync_off_sub);
        else if (state == Sync.SIGN_IN_AGAIN) sub = getString(R.string.sync_again);
        else if (state == Sync.OFFLINE) sub = getString(R.string.sync_offline);
        else if (state == Sync.FAILED) sub = getString(R.string.sync_failed);
        else if (last == 0) sub = getString(R.string.sync_waiting);
        else if (now - last < DateUtils.MINUTE_IN_MILLIS) sub = getString(R.string.synced_now);
        else sub = getString(R.string.synced,
                    DateUtils.getRelativeTimeSpanString(last, now, DateUtils.MINUTE_IN_MILLIS));
        syncSub.setText(sub);
        syncBtn.setText(in ? R.string.sign_out : R.string.sign_in);
        syncBtn.setTextColor(getColor(in ? R.color.text : R.color.on_accent));
        syncBtn.setBackground(Ui.round(getColor(in ? R.color.track : R.color.accent), Ui.dp(this, 20)));
        if (state == Sync.RUNNING && openSheet == settingsSheet) {
            if (!syncSpin.isStarted()) syncSpin.start();
        }
    }

    @Override
    public void beforeMerge() {
        saveCurrent();
    }

    @Override
    public void onNotesChanged(Set<Long> ids) {
        if (editorOpen && current != null && ids.contains(current.id)) {
            if (store.find(current.id) == null) {
                closeEditor(true);
                Toast.makeText(this, R.string.note_deleted_elsewhere, Toast.LENGTH_SHORT).show();
            } else {
                int at = input.getSelectionStart();
                bindMode(false);
                if (!current.isList()) input.setSelection(Math.max(0, Math.min(at, input.length())));
                markDots(current.color, true);
                animateEditorTo(Prefs.noteColor(this, current.color));
                updateEdited();
            }
        }
        render();
    }

    @Override
    public void onSettingsChanged() {
        if (Prefs.theme(this) != shownTheme) switchLook(root.getWidth() / 2, 0);
        else {
            applyColors();
            reshape();
        }
    }

    @Override
    public void onSyncState() {
        refreshSync();
    }

    @Override
    public void onSignInFailed(String why) {
        Toast.makeText(this, why, Toast.LENGTH_LONG).show();
    }

    private void refreshSettings(boolean animate) {
        refreshSync();
        int theme = Prefs.theme(this);
        for (int i = 0; i < themeRow.getChildCount(); i++) {
            ((TextView) themeRow.getChildAt(i)).setTextColor(getColor(i == theme ? R.color.on_accent : R.color.text2));
        }
        float x = themePill.getWidth() * theme;
        if (animate) themePill.animate().translationX(x).setDuration(420).setInterpolator(Ui.SOFT_SPRING).start();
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

        int corners = Prefs.corners(this);
        for (int i = 0; i < cornerRow.getChildCount(); i++) {
            LinearLayout seg = (LinearLayout) cornerRow.getChildAt(i);
            int ink = getColor(i == corners ? R.color.on_accent : R.color.text2);
            ((GradientDrawable) seg.getChildAt(0).getBackground()).setStroke(Ui.dp(this, 1.6f), ink);
            ((TextView) seg.getChildAt(1)).setTextColor(ink);
            seg.setSelected(i == corners);
        }
        float cx = cornerPill.getWidth() * corners;
        if (animate) cornerPill.animate().translationX(cx).setDuration(420).setInterpolator(Ui.SOFT_SPRING).start();
        else cornerPill.setTranslationX(cx);
    }

    private void pickCorners(int level) {
        if (level == Prefs.corners(this)) return;
        cornerRow.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        Prefs.setCorners(this, level);
        refreshSettings(true);
        reshape();
        NoteWidget.refreshAll(this);
    }

    /** Eases every rounded thing on screen to the chosen corners. */
    private void reshape() {
        float to = Prefs.cornerScale(this);
        if (cornerAnim != null) cornerAnim.cancel();
        if (shownCorners == to) return;
        cornerAnim = ValueAnimator.ofFloat(shownCorners, to);
        cornerAnim.setDuration(560);
        cornerAnim.setInterpolator(Ui.SOFT_SPRING);
        cornerAnim.addUpdateListener(a -> applyCorners((float) a.getAnimatedValue()));
        cornerAnim.start();
    }

    private void applyCorners(float scale) {
        shownCorners = scale;
        float d = getResources().getDisplayMetrics().density * Math.max(0f, scale);
        for (LinearLayout card : cards.values()) Ui.setCorners(card, Ui.CARD_CORNER * d);
        for (int p = 0; p < paletteGrid.getChildCount(); p++)
            ((GradientDrawable) paletteGrid.getChildAt(p).getBackground()).setCornerRadius(18 * d);
        float r = 32 * d;
        float[] top = {r, r, r, r, 0, 0, 0, 0};
        for (int id : new int[]{R.id.settings_card, R.id.coffee_card}) {
            View sheet = findViewById(id);
            ((GradientDrawable) sheet.getBackground()).setCornerRadii(top);
            sheet.invalidateOutline();
        }
    }

    private void pickTheme(int theme) {
        if (theme == Prefs.theme(this)) return;
        themeRow.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        Prefs.setTheme(this, theme);
        refreshSettings(true);
        NoteWidget.refreshAll(this);
        RectF seg = rectOf(themeRow.getChildAt(theme));
        // let the pill arrive, then rebuild the screen in the new theme
        h.postDelayed(() -> switchLook((int) seg.centerX(), (int) seg.centerY()), 220);
    }

    /** Rebuilds the screen in the new theme, which then grows as a circle from the given point. */
    private void switchLook(int x, int y) {
        if (isFinishing() || isDestroyed()) return;
        if (!ValueAnimator.areAnimatorsEnabled() || !root.isLaidOut()) {
            recreate();
            return;
        }
        View d = getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(d.getWidth(), d.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(getWindow(), b, result -> {
                if (isFinishing() || isDestroyed()) return;
                oldLook = result == PixelCopy.SUCCESS ? b : null;
                oldX = x;
                oldY = y;
                recreate();
            }, h);
        } catch (IllegalArgumentException e) { // no window surface right now
            recreate();
        }
    }

    private void revealNewLook() {
        final Bitmap b = oldLook;
        oldLook = null;
        if (b == null) return;
        ImageView old = new ImageView(this);
        old.setScaleType(ImageView.ScaleType.FIT_XY);
        old.setImageBitmap(b);
        final ViewGroup frame = (ViewGroup) root.getParent();
        frame.addView(old, 0, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setBackgroundColor(getColor(R.color.bg));
        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                float far = (float) Math.hypot(Math.max(oldX, root.getWidth() - oldX), Math.max(oldY, root.getHeight() - oldY));
                Animator a = ViewAnimationUtils.createCircularReveal(root, oldX, oldY, 0f, far);
                a.setDuration(520);
                a.setInterpolator(Ui.EASE);
                a.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator x) {
                        frame.removeView(old);
                        root.setBackground(null);
                        old.setImageDrawable(null);
                    }
                });
                a.start();
                return true;
            }
        });
    }

    private void pickPalette(int palette) {
        if (palette == Prefs.palette(this)) return;
        paletteGrid.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        Prefs.setPalette(this, palette);
        applyColors();
        NoteWidget.refreshAll(this);
        View tile = paletteGrid.getChildAt(palette);
        LinearLayout dots = (LinearLayout) ((ViewGroup) tile).getChildAt(1);
        for (int i = 0; i < dots.getChildCount(); i++) { // the swatches hop, one after another
            View dot = dots.getChildAt(i);
            dot.setTranslationY(-Ui.dp(this, 7));
            dot.animate().translationY(0f).setStartDelay(i * 30L).setDuration(520).setInterpolator(Ui.SPRING).start();
        }
    }

    /** Re-tint everything after a palette or bright-mode change, with a soft cross-fade. */
    private void applyColors() {
        refreshSettings(true);
        render();
        if (current != null) {
            markDots(current.color, false);
            animateEditorTo(Prefs.noteColor(this, current.color));
        }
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
        if (searching) {
            closeSearch();
            return true;
        }
        return false;
    }

    private void syncBack() {
        // While a note is open, keyboard focus must never land on the screen hidden behind it.
        ((ViewGroup) findViewById(R.id.scroll)).setDescendantFocusability(
                editorOpen ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        fab.setFocusable(!editorOpen);
        if (Build.VERSION.SDK_INT < 33) return;
        boolean need = editorOpen || openSheet != null || searching;
        if (need && backCallback == null) backCallback = Back33.register(this,
                Build.VERSION.SDK_INT >= 34 ? Back34.create(this) : this::handleBack);
        else if (!need && backCallback != null) {
            Back33.unregister(this, backCallback);
            backCallback = null;
        }
    }

    /** The open note or sheet follows the finger while you swipe back. */
    private void backMove(float p, boolean fromLeft) {
        if (openSheet != null) {
            View card = openSheet.getChildAt(1);
            card.animate().cancel();
            card.setTranslationY(p * card.getHeight() * 0.16f);
            openSheet.getChildAt(0).setAlpha(1f - 0.35f * p);
        } else if (editorOpen) {
            RectF r = fullRect();
            r.inset(p * r.width() * 0.06f, p * r.height() * 0.06f);
            r.offset((fromLeft ? 1 : -1) * p * Ui.dp(this, 10), 0f);
            morph.cancel();
            morph.set(r, p * Ui.dp(this, 34), 1f - 0.12f * p);
        }
    }

    private void backCancel() {
        if (openSheet != null) {
            openSheet.getChildAt(1).animate().translationY(0f).setDuration(260).setInterpolator(Ui.EASE)
                    .withEndAction(null).start();
            openSheet.getChildAt(0).animate().alpha(1f).setDuration(200).start();
        } else if (editorOpen) morph.run(fullRect(), 0f, 1f, 260, Ui.EASE, morph::rest);
    }

    @android.annotation.TargetApi(33)
    private static final class Back33 {
        static Object register(Activity a, OnBackInvokedCallback cb) {
            a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
            return cb;
        }

        static void unregister(Activity a, Object cb) {
            a.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((OnBackInvokedCallback) cb);
        }
    }

    @android.annotation.TargetApi(34)
    private static final class Back34 {
        static OnBackInvokedCallback create(MainActivity a) {
            return new OnBackAnimationCallback() {
                @Override
                public void onBackProgressed(BackEvent e) {
                    a.backMove(e.getProgress(), e.getSwipeEdge() == BackEvent.EDGE_LEFT);
                }

                @Override
                public void onBackCancelled() {
                    a.backCancel();
                }

                @Override
                public void onBackInvoked() {
                    a.handleBack();
                }
            };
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
            // on short screens the settings sheet scrolls instead of sliding under the status bar
            ((ViewGroup.MarginLayoutParams) settingsCard.getLayoutParams()).topMargin = top + Ui.dp(this, 12);
            settingsCard.requestLayout();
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
                .setData(Uri.parse("simplestickies://note/" + id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}
