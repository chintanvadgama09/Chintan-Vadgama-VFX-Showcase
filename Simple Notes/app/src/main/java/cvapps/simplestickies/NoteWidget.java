package cvapps.simplestickies;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.view.View;
import android.widget.RemoteViews;

import java.util.ArrayList;

/**
 * Home-screen note. Never polls (updatePeriodMillis = 0): widgets are redrawn only when
 * their note changes, so they cost no battery while idle.
 * {@link TodoWidget} shares all of this; what a widget shows follows the note's own type.
 */
public class NoteWidget extends AppWidgetProvider {
    private static final String PREFS = "widgets";
    static final String ACTION_TOGGLE = "cvapps.simplestickies.TOGGLE";
    static final String ACTION_PINNED = "cvapps.simplestickies.PINNED";
    static final String EXTRA_NOTE = "n";
    static final String EXTRA_ITEM = "i";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) update(c, m, id);
    }

    @Override
    public void onDeleted(Context c, int[] ids) {
        SharedPreferences.Editor e = prefs(c).edit();
        for (int id : ids) e.remove(key(id));
        e.apply();
    }

    static void bind(Context c, int widgetId, long noteId) {
        prefs(c).edit().putLong(key(widgetId), noteId).apply();
        update(c, AppWidgetManager.getInstance(c), widgetId);
    }

    // ------------------------------------------------------- add from the app

    static boolean canPin(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        return m != null && m.isRequestPinAppWidgetSupported();
    }

    /** Asks the launcher to place a widget showing this note. {@link WidgetActions} hears back once it's placed. */
    static boolean pin(Context c, Note n) {
        if (!canPin(c)) return false;
        prefs(c).edit().putLong("pinNote", n.id).putLong("pinAt", System.currentTimeMillis()).apply();
        Intent placed = new Intent(c, WidgetActions.class).setAction(ACTION_PINNED).putExtra(EXTRA_NOTE, n.id)
                .setData(Uri.parse("simplestickies://pinned/" + n.id));
        int mutable = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0; // the launcher adds the widget id
        PendingIntent cb = PendingIntent.getBroadcast(c, 0, placed, PendingIntent.FLAG_UPDATE_CURRENT | mutable);
        Bundle extras = new Bundle();
        extras.putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview(c, n));
        return AppWidgetManager.getInstance(c).requestPinAppWidget(
                new ComponentName(c, n.isList() ? TodoWidget.class : NoteWidget.class), extras, cb);
    }

    static void pinned(Context c, int widgetId, long noteId) {
        prefs(c).edit().remove("pinNote").putInt("pinnedId", widgetId)
                .putLong("pinAt", System.currentTimeMillis()).apply();
        bind(c, widgetId, noteId);
    }

    /**
     * Some launchers open the note picker even for a widget that was added from inside the app.
     * Returns true if this widget already knows its note, so the picker can step aside.
     */
    static boolean settlePin(Context c, int widgetId) {
        SharedPreferences p = prefs(c);
        long ago = System.currentTimeMillis() - p.getLong("pinAt", 0);
        if (ago < 0 || ago > 60000) return false;
        if (p.getInt("pinnedId", -1) == widgetId) return ago < 10000;
        long note = p.getLong("pinNote", -1);
        Note n = note > 0 ? NoteStore.get(c).find(note) : null;
        if (n == null || noteFor(c, widgetId) > 0
                || n.isList() != isTodoWidget(AppWidgetManager.getInstance(c), widgetId)) return false;
        pinned(c, widgetId, note);
        return true;
    }

    /** What the launcher shows while asking: the real note, not a sample. */
    private static RemoteViews preview(Context c, Note n) {
        int[] dn = dayNight(c, n.color);
        RemoteViews rv = new RemoteViews(c.getPackageName(), n.isList() ? R.layout.widget_todo_pin : R.layout.widget_note);
        paintBase(c, rv, dn);
        if (n.isList()) {
            fillHeader(c, rv, n, dn);
            int i = 0;
            for (Note.Item it : n.visibleItems()) if (i++ < 6) rv.addView(R.id.w_rows, itemView(c, n.id, it, dn));
        } else fillNote(c, rv, n);
        return rv;
    }

    private static void fillNote(Context c, RemoteViews rv, Note n) {
        String[] s = n.split();
        rv.setTextViewText(R.id.w_title, s[0].isEmpty() ? c.getString(R.string.widget_empty) : s[0]);
        rv.setTextViewText(R.id.w_body, s[1]);
        rv.setViewVisibility(R.id.w_body, s[1].isEmpty() ? View.GONE : View.VISIBLE);
    }

    private static void fillHeader(Context c, RemoteViews rv, Note n, int[] dn) {
        ArrayList<Note.Item> items = n.visibleItems();
        int done = 0;
        for (Note.Item i : items) if (i.done) done++;
        String title = n.text.trim();
        rv.setTextViewText(R.id.w_title, title.isEmpty() ? c.getString(R.string.widget_list_title) : title);
        rv.setTextViewText(R.id.w_count, items.isEmpty() ? "" : done + "/" + items.size());
        colorInt(c, rv, R.id.w_count, "setTextColor", Prefs.ink2(dn[0]), Prefs.ink2(dn[1]));
    }

    // --------------------------------------------------------------- drawing

    static long noteFor(Context c, int widgetId) {
        return prefs(c).getLong(key(widgetId), -1);
    }

    static boolean isTodoWidget(AppWidgetManager m, int widgetId) {
        android.appwidget.AppWidgetProviderInfo info = m.getAppWidgetInfo(widgetId);
        return info != null && TodoWidget.class.getName().equals(info.provider.getClassName());
    }

    private static int[] allIds(Context c, AppWidgetManager m) {
        int[] a = m.getAppWidgetIds(new ComponentName(c, NoteWidget.class));
        int[] b = m.getAppWidgetIds(new ComponentName(c, TodoWidget.class));
        int[] r = new int[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    /** Redraw every widget that shows this note. */
    static void refresh(Context c, long noteId) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        SharedPreferences p = prefs(c);
        for (int id : allIds(c, m)) if (p.getLong(key(id), -1) == noteId) update(c, m, id);
    }

    /** Redraw every placed widget (after a settings change). */
    static void refreshAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        for (int id : allIds(c, m)) update(c, m, id);
    }

    static void update(Context c, AppWidgetManager m, int widgetId) {
        long noteId = noteFor(c, widgetId);
        Note n = noteId > 0 ? NoteStore.get(c).snapshot(noteId) : null;
        if (n != null && n.isList()) {
            updateList(c, m, widgetId, n);
            return;
        }
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_note);
        int[] dn = dayNight(c, n != null ? n.color : 0);
        paintBase(c, rv, dn);
        Intent tap;
        if (n != null) {
            fillNote(c, rv, n);
            tap = MainActivity.openNoteIntent(c, n.id);
        } else {
            boolean todo = isTodoWidget(m, widgetId);
            rv.setTextViewText(R.id.w_title, c.getString(todo ? R.string.widget_pick_list : R.string.widget_pick));
            rv.setViewVisibility(R.id.w_body, View.GONE);
            tap = new Intent(c, WidgetConfigActivity.class)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    .setData(Uri.parse("simplestickies://pick/" + widgetId))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        rv.setOnClickPendingIntent(R.id.widget_root, activity(c, widgetId * 4, tap));
        boolean newList = n == null && isTodoWidget(m, widgetId);
        Intent add = new Intent(c, MainActivity.class)
                .setAction(newList ? MainActivity.ACTION_NEW_LIST : MainActivity.ACTION_NEW)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        rv.setOnClickPendingIntent(R.id.w_add, activity(c, widgetId * 4 + 1, add));
        m.updateAppWidget(widgetId, rv);
    }

    private static void updateList(Context c, AppWidgetManager m, int widgetId, Note n) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_todo);
        int[] dn = dayNight(c, n.color);
        paintBase(c, rv, dn);
        ArrayList<Note.Item> items = n.visibleItems();
        fillHeader(c, rv, n, dn);
        colorInt(c, rv, R.id.w_empty, "setTextColor", Prefs.ink2(dn[0]), Prefs.ink2(dn[1]));

        rv.setOnClickPendingIntent(R.id.w_header, activity(c, widgetId * 4, MainActivity.openNoteIntent(c, n.id)));
        Intent add = MainActivity.openNoteIntent(c, n.id).putExtra(MainActivity.EXTRA_ADD_ITEM, true)
                .setData(Uri.parse("simplestickies://note/" + n.id + "/add"));
        rv.setOnClickPendingIntent(R.id.w_add, activity(c, widgetId * 4 + 1, add));

        // tapping a row ticks it: rows fill in note + item ids on this template
        Intent toggle = new Intent(c, WidgetActions.class).setAction(ACTION_TOGGLE);
        int mutable = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
        rv.setPendingIntentTemplate(R.id.w_list, PendingIntent.getBroadcast(c, widgetId * 4 + 2, toggle,
                PendingIntent.FLAG_UPDATE_CURRENT | mutable));
        rv.setEmptyView(R.id.w_list, R.id.w_empty);

        if (Build.VERSION.SDK_INT >= 31) {
            RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder()
                    .setHasStableIds(true).setViewTypeCount(1);
            for (Note.Item it : items) b.addItem(it.id, itemView(c, n.id, it, dn));
            rv.setRemoteAdapter(R.id.w_list, b.build());
            m.updateAppWidget(widgetId, rv);
        } else {
            setLegacyAdapter(c, rv, widgetId);
            m.updateAppWidget(widgetId, rv);
            notifyLegacy(m, widgetId);
        }
    }

    @SuppressWarnings("deprecation")
    private static void setLegacyAdapter(Context c, RemoteViews rv, int widgetId) {
        Intent svc = new Intent(c, TodoWidgetService.class)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .setData(Uri.parse("simplestickies://list/" + widgetId));
        rv.setRemoteAdapter(R.id.w_list, svc);
    }

    @SuppressWarnings("deprecation")
    private static void notifyLegacy(AppWidgetManager m, int widgetId) {
        m.notifyAppWidgetViewDataChanged(widgetId, R.id.w_list);
    }

    /** One checklist row. */
    static RemoteViews itemView(Context c, long noteId, Note.Item it, int[] dn) {
        RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget_todo_item);
        r.setImageViewResource(R.id.w_check, it.done ? R.drawable.ic_check_circle : R.drawable.ic_circle);
        CharSequence text = it.text.trim();
        if (it.done) {
            SpannableString ss = new SpannableString(text);
            ss.setSpan(new StrikethroughSpan(), 0, ss.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text = ss;
        }
        r.setTextViewText(R.id.w_text, text);
        int td = it.done ? Prefs.ink2(dn[0]) : Prefs.ink(dn[0]), tn = it.done ? Prefs.ink2(dn[1]) : Prefs.ink(dn[1]);
        colorInt(c, r, R.id.w_text, "setTextColor", td, tn);
        colorInt(c, r, R.id.w_check, "setColorFilter",
                it.done ? Prefs.ink(dn[0]) : Prefs.ink2(dn[0]), it.done ? Prefs.ink(dn[1]) : Prefs.ink2(dn[1]));
        r.setOnClickFillInIntent(R.id.w_item, new Intent().putExtra(EXTRA_NOTE, noteId).putExtra(EXTRA_ITEM, it.id));
        return r;
    }

    /** Day and night background colors for a note color, honoring the app's theme setting. */
    static int[] dayNight(Context c, int color) {
        int palette = Prefs.palette(c), theme = Prefs.theme(c);
        int day = Prefs.noteColor(c, palette, color, theme == Prefs.THEME_DARK);
        int night = Prefs.noteColor(c, palette, color, theme != Prefs.THEME_LIGHT);
        return new int[]{day, night};
    }

    /**
     * On Android 12+ both colors go to the launcher, so the widget follows the system theme
     * without being redrawn. Older versions get the one that matches right now.
     */
    static void colorInt(Context c, RemoteViews rv, int id, String method, int day, int night) {
        if (Build.VERSION.SDK_INT >= 31) rv.setColorInt(id, method, day, night);
        else rv.setInt(id, method, Prefs.isNight(c.getApplicationContext()) ? night : day);
    }

    private static void paintBase(Context c, RemoteViews rv, int[] dn) {
        colorInt(c, rv, R.id.w_bg, "setColorFilter", dn[0], dn[1]);
        colorInt(c, rv, R.id.w_title, "setTextColor", Prefs.ink(dn[0]), Prefs.ink(dn[1]));
        colorInt(c, rv, R.id.w_add, "setColorFilter", Prefs.ink2(dn[0]), Prefs.ink2(dn[1]));
        if (rv.getLayoutId() == R.layout.widget_note)
            colorInt(c, rv, R.id.w_body, "setTextColor", Prefs.ink2(dn[0]), Prefs.ink2(dn[1]));
    }

    private static PendingIntent activity(Context c, int code, Intent i) {
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String key(int widgetId) {
        return "w" + widgetId;
    }
}
