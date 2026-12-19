package com.cvapps.simplenotes;

import android.content.Context;
import android.util.AtomicFile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Tiny in-memory note list persisted to a JSON file off the main thread. */
final class NoteStore {
    private static NoteStore sInstance;
    private static final Executor IO = Executors.newSingleThreadExecutor();

    private final Context app;
    private final AtomicFile file;
    private final ArrayList<Note> notes = new ArrayList<>();

    static synchronized NoteStore get(Context ctx) {
        if (sInstance == null) sInstance = new NoteStore(ctx.getApplicationContext());
        return sInstance;
    }

    private NoteStore(Context app) {
        this.app = app;
        file = new AtomicFile(new File(app.getFilesDir(), "notes.json"));
        load();
    }

    private void load() {
        try {
            JSONArray a = new JSONArray(new String(file.readFully(), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Note n = new Note();
                n.id = o.getLong("id");
                n.text = o.optString("text", "");
                n.color = o.optInt("color", 0);
                n.created = o.optLong("created", n.id);
                n.updated = o.optLong("updated", n.created);
                n.type = o.optInt("type", Note.NOTE);
                JSONArray items = o.optJSONArray("items");
                if (items != null) {
                    for (int j = 0; j < items.length(); j++) {
                        JSONObject it = items.getJSONObject(j);
                        n.items.add(new Note.Item(it.getLong("i"), it.optString("t", ""), it.optBoolean("d")));
                    }
                }
                notes.add(n);
            }
        } catch (Exception ignored) {
            // first run or unreadable file: start empty
        }
    }

    /** Newest first. */
    synchronized List<Note> all() {
        ArrayList<Note> l = new ArrayList<>(notes);
        l.sort((a, b) -> Long.compare(b.created, a.created));
        return l;
    }

    synchronized Note find(long id) {
        for (Note n : notes) if (n.id == id) return n;
        return null;
    }

    /** A detached copy, safe to read from a background thread. */
    synchronized Note snapshot(long id) {
        Note n = find(id);
        return n == null ? null : n.copy();
    }

    synchronized Note create(int type) {
        Note n = new Note();
        long id = System.currentTimeMillis();
        for (Note o : notes) if (o.id >= id) id = o.id + 1;
        n.id = id;
        n.created = n.updated = System.currentTimeMillis();
        n.color = notes.size() % Prefs.COLORS;
        n.type = type;
        return n;
    }

    void save(Note n) {
        synchronized (this) {
            if (find(n.id) == null) notes.add(n);
            persist();
        }
        NoteWidget.refresh(app, n.id);
    }

    void delete(long id) {
        synchronized (this) {
            Note n = find(id);
            if (n == null) return;
            notes.remove(n);
            persist();
        }
        NoteWidget.refresh(app, id);
    }

    private void persist() {
        JSONArray a = new JSONArray();
        try {
            for (Note n : notes) {
                JSONObject o = new JSONObject();
                o.put("id", n.id);
                o.put("text", n.text);
                o.put("color", n.color);
                o.put("created", n.created);
                o.put("updated", n.updated);
                if (n.isList()) {
                    o.put("type", n.type);
                    JSONArray items = new JSONArray();
                    for (Note.Item it : n.items) {
                        JSONObject j = new JSONObject();
                        j.put("i", it.id);
                        j.put("t", it.text);
                        if (it.done) j.put("d", true);
                        items.put(j);
                    }
                    o.put("items", items);
                }
                a.put(o);
            }
        } catch (Exception ignored) {
        }
        final byte[] bytes = a.toString().getBytes(StandardCharsets.UTF_8);
        IO.execute(() -> {
            FileOutputStream out = null;
            try {
                out = file.startWrite();
                out.write(bytes);
                file.finishWrite(out);
            } catch (IOException e) {
                if (out != null) file.failWrite(out);
            }
        });
    }
}
