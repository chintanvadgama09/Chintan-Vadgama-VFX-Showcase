package com.cvapps.simplenotes;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.RemoteViews;

/**
 * Home-screen note. Never polls (updatePeriodMillis = 0): it is redrawn only when
 * its note changes, so it costs no battery while idle.
 */
public class NoteWidget extends AppWidgetProvider {
    private static final String PREFS = "widgets";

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

    /** Redraw every widget that shows this note. */
    static void refresh(Context c, long noteId) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        int[] ids = m.getAppWidgetIds(new ComponentName(c, NoteWidget.class));
        SharedPreferences p = prefs(c);
        for (int id : ids) if (p.getLong(key(id), -1) == noteId) update(c, m, id);
    }

    static void update(Context c, AppWidgetManager m, int widgetId) {
        long noteId = prefs(c).getLong(key(widgetId), -1);
        Note n = noteId > 0 ? NoteStore.get(c).find(noteId) : null;
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_note);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Intent tap;
        if (n != null) {
            String[] s = n.split();
            rv.setInt(R.id.widget_root, "setBackgroundResource", Ui.WIDGET_BG[Ui.idx(n.color)]);
            rv.setTextViewText(R.id.w_title, s[0].isEmpty() ? c.getString(R.string.widget_empty) : s[0]);
            rv.setTextViewText(R.id.w_body, s[1]);
            rv.setViewVisibility(R.id.w_body, s[1].isEmpty() ? View.GONE : View.VISIBLE);
            tap = MainActivity.openNoteIntent(c, n.id);
        } else {
            rv.setInt(R.id.widget_root, "setBackgroundResource", Ui.WIDGET_BG[0]);
            rv.setTextViewText(R.id.w_title, c.getString(R.string.widget_pick));
            rv.setViewVisibility(R.id.w_body, View.GONE);
            tap = new Intent(c, WidgetConfigActivity.class)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        rv.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(c, widgetId * 2, tap, flags));

        Intent add = new Intent(c, MainActivity.class).setAction(MainActivity.ACTION_NEW)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        rv.setOnClickPendingIntent(R.id.w_add, PendingIntent.getActivity(c, widgetId * 2 + 1, add, flags));
        m.updateAppWidget(widgetId, rv);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String key(int widgetId) {
        return "w" + widgetId;
    }
}
