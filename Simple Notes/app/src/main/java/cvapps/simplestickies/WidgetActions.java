package cvapps.simplestickies;

import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** Ticks a list item straight from the home screen, and hooks up widgets added from inside the app. */
public class WidgetActions extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (NoteWidget.ACTION_PINNED.equals(i.getAction())) {
            int widgetId = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
            if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return;
            NoteWidget.pinned(c, widgetId, i.getLongExtra(NoteWidget.EXTRA_NOTE, -1));
            Toast.makeText(c, R.string.pinned, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!NoteWidget.ACTION_TOGGLE.equals(i.getAction())) return;
        long noteId = i.getLongExtra(NoteWidget.EXTRA_NOTE, -1), itemId = i.getLongExtra(NoteWidget.EXTRA_ITEM, -1);
        NoteStore store = NoteStore.get(c);
        Note n = store.find(noteId);
        if (n == null) return;
        Note.Item it = n.findItem(itemId);
        if (it == null) return;
        it.done = !it.done;
        n.touch();
        store.save(n); // persists and redraws every widget showing this list
    }
}
