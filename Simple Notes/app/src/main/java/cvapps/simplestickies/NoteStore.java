package cvapps.simplestickies;

import android.content.Context;
import android.util.AtomicFile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Tiny in-memory note list persisted to a JSON file off the main thread. */
final class NoteStore {
    private static final int FORMAT = 1;
    /** How long a deletion is remembered, so phones that were offline still learn about it. */
    private static final long KEEP_DELETED = 180L * 24 * 60 * 60 * 1000;

    private static NoteStore sInstance;
    private static final Executor IO = Executors.newSingleThreadExecutor();

    private final Context app;
    private final AtomicFile file;
    private final ArrayList<Note> notes = new ArrayList<>();
    /** Deleted note id -> when it was deleted. */
    private final HashMap<Long, Long> deleted = new HashMap<>();
    /** Deletions not yet confirmed to be in the cloud copy. */
    private final HashSet<Long> unsentDeletes = new HashSet<>();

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
            String s = new String(file.readFully(), StandardCharsets.UTF_8).trim();
            if (s.startsWith("[")) { // saved by 1.2 or older: just the notes
                readNotes(new JSONArray(s), notes, true);
                return;
            }
            JSONObject o = new JSONObject(s);
            readNotes(o.getJSONArray("notes"), notes, true);
            readDeleted(o.optJSONObject("deleted"), deleted);
            JSONArray u = o.optJSONArray("unsent");
            if (u != null) for (int i = 0; i < u.length(); i++) unsentDeletes.add(u.getLong(i));
        } catch (Exception ignored) {
            // first run or unreadable file: start empty
        }
    }

    // ------------------------------------------------------------------- json

    private static void readNotes(JSONArray a, List<Note> out, boolean local) throws JSONException {
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Note n = new Note();
            n.id = o.getLong("id");
            n.text = o.optString("text", "");
            n.color = Math.floorMod(o.optInt("color", 0), Prefs.COLORS);
            n.created = o.optLong("created", n.id);
            n.updated = o.optLong("updated", n.created);
            if (local) n.synced = o.optLong("synced", 0);
            n.type = o.optInt("type", Note.NOTE);
            n.top = o.optBoolean("top");
            JSONArray items = o.optJSONArray("items");
            if (items != null) {
                for (int j = 0; j < items.length(); j++) {
                    JSONObject it = items.getJSONObject(j);
                    n.items.add(new Note.Item(it.getLong("i"), it.optString("t", ""), it.optBoolean("d")));
                }
            }
            out.add(n);
        }
    }

    private static void readDeleted(JSONObject o, Map<Long, Long> out) throws JSONException {
        if (o == null) return;
        for (java.util.Iterator<String> k = o.keys(); k.hasNext(); ) {
            String id = k.next();
            out.merge(Long.parseLong(id), o.getLong(id), Math::max);
        }
    }

    /** The same shape is used on disk and in the cloud; the bookkeeping fields stay local. */
    private JSONObject toJson(boolean local) {
        JSONObject root = new JSONObject();
        try {
            JSONArray a = new JSONArray();
            for (Note n : notes) {
                JSONObject o = new JSONObject();
                o.put("id", n.id);
                o.put("text", n.text);
                o.put("color", n.color);
                o.put("created", n.created);
                o.put("updated", n.updated);
                if (local && n.synced != 0) o.put("synced", n.synced);
                if (n.top) o.put("top", true);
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
            JSONObject d = new JSONObject();
            for (Map.Entry<Long, Long> e : deleted.entrySet()) d.put(String.valueOf(e.getKey()), (long) e.getValue());
            root.put("v", FORMAT);
            root.put("notes", a);
            root.put("deleted", d);
            if (local && !unsentDeletes.isEmpty()) root.put("unsent", new JSONArray(unsentDeletes));
            if (!local && Prefs.editedAt(app) > 0) root.put("settings", Prefs.toJson(app));
        } catch (JSONException e) {
            throw new IllegalStateException(e); // only possible for NaN numbers, which we never write
        }
        return root;
    }

    private void persist() {
        final byte[] bytes = toJson(true).toString().getBytes(StandardCharsets.UTF_8);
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

    /** Runs once everything saved so far is on disk. */
    void afterPersist(Runnable r) {
        IO.execute(r);
    }

    // ---------------------------------------------------------------- reading

    /** Newest first. */
    synchronized List<Note> all() {
        ArrayList<Note> l = new ArrayList<>(notes);
        l.sort((a, b) -> a.top != b.top ? (a.top ? -1 : 1) : Long.compare(b.created, a.created));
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

    // ---------------------------------------------------------------- editing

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
            if (find(n.id) == null) {
                notes.add(n);
                // Undo: make the note newer than its own deletion, so it comes back on every phone.
                Long at = deleted.remove(n.id);
                unsentDeletes.remove(n.id);
                if (at != null && n.updated <= at) n.updated = at + 1;
            }
            persist();
        }
        NoteWidget.refresh(app, n.id);
        Sync.onLocalChange(app);
    }

    void delete(long id) {
        synchronized (this) {
            Note n = find(id);
            if (n == null) return;
            notes.remove(n);
            deleted.put(id, Math.max(System.currentTimeMillis(), n.updated + 1));
            unsentDeletes.add(id);
            persist();
        }
        NoteWidget.refresh(app, id);
        Sync.onLocalChange(app);
    }

    // ---------------------------------------------------------------- syncing

    synchronized boolean hasUnsyncedChanges() {
        if (!unsentDeletes.isEmpty() || Prefs.unsynced(app)) return true;
        for (Note n : notes) if (n.updated != n.synced) return true;
        return false;
    }

    static final class Merge {
        /** Notes that changed, appeared or vanished on this phone. */
        final HashSet<Long> changed = new HashSet<>();
        /** Theme or colors were taken over from another phone. */
        boolean settingsChanged;
        long settingsAt;
        /** The cloud copy is missing something this phone has. */
        boolean upload;
        byte[] payload;
        final HashMap<Long, Long> versions = new HashMap<>();
        final HashSet<Long> sentDeletes = new HashSet<>();
    }

    /**
     * Folds the cloud copy into this phone. Per note the newest edit wins. If both sides changed the same note
     * since they last agreed, the older version is kept as a separate note instead of being thrown away.
     * Throws before touching anything if the cloud copy can't be read.
     */
    Merge merge(List<String> docs) throws JSONException {
        HashMap<Long, Note> cloud = new HashMap<>();
        HashMap<Long, Long> cloudDeleted = new HashMap<>();
        JSONObject cloudSettings = null;
        for (String doc : docs) {
            JSONObject o = new JSONObject(doc);
            if (o.getInt("v") > FORMAT) throw new JSONException("Saved by a newer version of the app");
            ArrayList<Note> l = new ArrayList<>();
            readNotes(o.getJSONArray("notes"), l, false);
            for (Note n : l) cloud.merge(n.id, n, (a, b) -> a.updated >= b.updated ? a : b);
            readDeleted(o.optJSONObject("deleted"), cloudDeleted);
            JSONObject s = o.optJSONObject("settings");
            if (s != null && (cloudSettings == null || s.optLong("at") > cloudSettings.optLong("at"))) cloudSettings = s;
        }

        Merge m = new Merge();
        synchronized (this) {
            for (Map.Entry<Long, Long> e : cloudDeleted.entrySet()) {
                long id = e.getKey(), at = e.getValue();
                Note remote = cloud.get(id), mine = find(id);
                if (remote != null && remote.updated > at) continue; // restored later
                cloud.remove(id);
                if (mine == null) {
                    deleted.merge(id, at, Math::max);
                } else if (mine.updated != mine.synced || mine.updated > at) {
                    // edited here after the phones last agreed: never throw away an edit nobody else has seen
                    if (mine.updated <= at) mine.updated = at + 1;
                    m.upload = true;
                } else {
                    notes.remove(mine);
                    deleted.put(id, at);
                    m.changed.add(id);
                }
            }

            ArrayList<Note> copies = new ArrayList<>();
            for (Note remote : cloud.values()) {
                Long gone = deleted.get(remote.id);
                if (gone != null) {
                    if (gone >= remote.updated) {
                        m.upload = true;
                        continue;
                    }
                    deleted.remove(remote.id);
                    unsentDeletes.remove(remote.id);
                }
                Note mine = find(remote.id);
                if (mine == null) {
                    remote.synced = remote.updated;
                    notes.add(remote);
                    m.changed.add(remote.id);
                    continue;
                }
                if (mine.updated == remote.updated) {
                    mine.synced = mine.updated;
                    continue;
                }
                boolean bothChanged = mine.updated != mine.synced && remote.updated != mine.synced;
                boolean remoteWins = remote.updated > mine.updated;
                if (bothChanged && !mine.sameText(remote)) copies.add(conflictCopy(remoteWins ? mine : remote));
                if (remoteWins) {
                    mine.set(remote); // in place: the editor may be holding this very note
                    mine.synced = mine.updated;
                    m.changed.add(mine.id);
                } else {
                    m.upload = true;
                }
            }
            for (Note c : copies) {
                if (find(c.id) != null || deleted.containsKey(c.id)) continue;
                notes.add(c);
                m.changed.add(c.id);
            }

            for (Note n : notes) if (!cloud.containsKey(n.id)) m.upload = true;
            for (long id : deleted.keySet()) if (!cloudDeleted.containsKey(id)) m.upload = true;

            // Theme and colors travel together; the latest change wins.
            long cloudAt = cloudSettings == null ? 0 : cloudSettings.optLong("at"), hereAt = Prefs.editedAt(app);
            if (cloudSettings != null && cloudAt >= hereAt) m.settingsChanged = Prefs.takeFrom(app, cloudSettings);
            else if (hereAt > cloudAt) m.upload = true;
            m.settingsAt = Prefs.editedAt(app);

            long old = System.currentTimeMillis() - KEEP_DELETED;
            deleted.values().removeIf(at -> at < old);
            unsentDeletes.retainAll(deleted.keySet());

            m.payload = toJson(false).toString().getBytes(StandardCharsets.UTF_8);
            for (Note n : notes) m.versions.put(n.id, n.updated);
            m.sentDeletes.addAll(deleted.keySet());
            persist();
        }
        if (m.settingsChanged) NoteWidget.refreshAll(app);
        else for (long id : m.changed) NoteWidget.refresh(app, id);
        return m;
    }

    /** The cloud now holds exactly what was merged; anything edited since then still counts as unsynced. */
    synchronized void markSynced(Merge m) {
        for (Note n : notes) {
            Long v = m.versions.get(n.id);
            if (v != null) n.synced = v;
        }
        unsentDeletes.removeAll(m.sentDeletes);
        Prefs.markSynced(app, m.settingsAt);
        persist();
    }

    private Note conflictCopy(Note loser) {
        Note c = loser.copy();
        // Derived from the version itself, so two phones resolving the same conflict make one copy, not two.
        // Kept below any timestamp id, so it can't clash with a real note.
        long h = (loser.id * 31 + loser.updated) * 0x9E3779B97F4A7C15L;
        c.id = 1 + Math.floorMod(h, 1_000_000_000_000L);
        c.created = loser.created - 1;
        c.synced = 0;
        String mark = " " + app.getString(R.string.conflict_mark);
        int nl = c.text.indexOf('\n');
        c.text = nl < 0 ? c.text + mark : c.text.substring(0, nl) + mark + c.text.substring(nl);
        c.text = c.text.trim();
        return c;
    }
}
