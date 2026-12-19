package com.cvapps.simplenotes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Ticks a list item straight from the home screen. */
public class WidgetActions extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (!NoteWidget.ACTION_TOGGLE.equals(i.getAction())) return;
        long noteId = i.getLongExtra(NoteWidget.EXTRA_NOTE, -1), itemId = i.getLongExtra(NoteWidget.EXTRA_ITEM, -1);
        NoteStore store = NoteStore.get(c);
        Note n = store.find(noteId);
        if (n == null) return;
        Note.Item it = n.findItem(itemId);
        if (it == null) return;
        it.done = !it.done;
        n.updated = System.currentTimeMillis();
        store.save(n); // persists and redraws every widget showing this list
    }
}
