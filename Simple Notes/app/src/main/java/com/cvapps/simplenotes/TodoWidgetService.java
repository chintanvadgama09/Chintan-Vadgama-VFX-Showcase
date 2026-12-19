package com.cvapps.simplenotes;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.util.ArrayList;

/** Feeds checklist rows to the widget on Android 8–11 (12+ hands the rows over directly). */
public class TodoWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext(),
                intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID));
    }

    private static final class Factory implements RemoteViewsFactory {
        private final Context c;
        private final int widgetId;
        private ArrayList<Note.Item> items = new ArrayList<>();
        private long noteId;
        private int[] dn = {0xFFFFFFFF, 0xFF000000};

        Factory(Context c, int widgetId) {
            this.c = c;
            this.widgetId = widgetId;
        }

        @Override
        public void onCreate() {
        }

        @Override
        public void onDataSetChanged() {
            noteId = NoteWidget.noteFor(c, widgetId);
            Note n = NoteStore.get(c).snapshot(noteId);
            items = n == null || !n.isList() ? new ArrayList<>() : n.visibleItems();
            if (n != null) dn = NoteWidget.dayNight(c, n.color);
        }

        @Override
        public void onDestroy() {
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public RemoteViews getViewAt(int position) {
            if (position >= items.size()) return null;
            return NoteWidget.itemView(c, noteId, items.get(position), dn);
        }

        @Override
        public RemoteViews getLoadingView() {
            return null;
        }

        @Override
        public int getViewTypeCount() {
            return 1;
        }

        @Override
        public long getItemId(int position) {
            return position < items.size() ? items.get(position).id : position;
        }

        @Override
        public boolean hasStableIds() {
            return true;
        }
    }
}
