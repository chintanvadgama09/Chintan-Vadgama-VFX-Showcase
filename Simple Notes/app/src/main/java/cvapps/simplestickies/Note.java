package cvapps.simplestickies;

import java.util.ArrayList;

final class Note {
    static final int NOTE = 0, LIST = 1;

    long id;
    /** Note mode: the whole text (first line is the title). List mode: the list title. */
    String text = "";
    int color;
    long created;
    long updated;
    /** The {@link #updated} value this phone and the cloud last agreed on; 0 if never synced. */
    long synced;
    int type = NOTE;
    final ArrayList<Item> items = new ArrayList<>();

    static final class Item {
        long id;
        String text;
        boolean done;

        Item(long id, String text, boolean done) {
            this.id = id;
            this.text = text;
            this.done = done;
        }

        boolean isBlank() {
            return text.trim().isEmpty();
        }
    }

    boolean isList() {
        return type == LIST;
    }

    boolean isBlank() {
        if (!text.trim().isEmpty()) return false;
        if (isList()) for (Item i : items) if (!i.isBlank()) return false;
        return true;
    }

    /** Note mode: first line is the title, the rest is the body. */
    String[] split() {
        String t = text.trim();
        int nl = t.indexOf('\n');
        if (nl < 0) return new String[]{t, ""};
        return new String[]{t.substring(0, nl).trim(), t.substring(nl + 1).trim()};
    }

    String title() {
        return isList() ? text.trim() : split()[0];
    }

    /** Items that have text, in order. */
    /** Every item of a real list (two or more) is ticked. */
    boolean allDone() {
        ArrayList<Item> l = visibleItems();
        for (Item i : l) if (!i.done) return false;
        return l.size() > 1;
    }

    ArrayList<Item> visibleItems() {
        ArrayList<Item> l = new ArrayList<>();
        for (Item i : items) if (!i.isBlank()) l.add(i);
        return l;
    }

    Item findItem(long itemId) {
        for (Item i : items) if (i.id == itemId) return i;
        return null;
    }

    Item newItem(String text) {
        long max = 0;
        for (Item i : items) max = Math.max(max, i.id);
        return new Item(max + 1, text, false);
    }

    /** Turns the note text into a checklist: first line becomes the title, other lines become items. */
    void toList() {
        if (isList()) return;
        type = LIST;
        items.clear();
        String[] lines = text.split("\n", -1);
        String title = "";
        boolean first = true;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (first && !hasMarker(line)) {
                title = line;
                first = false;
                continue;
            }
            first = false;
            boolean done = false;
            if (line.startsWith("✓ ") || line.startsWith("[x] ") || line.startsWith("[X] ")) {
                done = true;
                line = line.substring(line.indexOf(' ') + 1);
            } else if (hasMarker(line)) {
                line = line.substring(line.indexOf(' ') + 1);
            }
            Item it = newItem(line.trim());
            it.done = done;
            items.add(it);
        }
        text = title;
    }

    /** Back to plain text; finished items keep a ✓ so switching back restores them. */
    void toNote() {
        if (!isList()) return;
        type = NOTE;
        StringBuilder sb = new StringBuilder(text.trim());
        for (Item i : items) {
            if (i.isBlank()) continue;
            if (sb.length() > 0) sb.append('\n');
            if (i.done) sb.append("✓ ");
            sb.append(i.text.trim());
        }
        text = sb.toString();
        items.clear();
    }

    private static boolean hasMarker(String l) {
        return l.startsWith("- ") || l.startsWith("* ") || l.startsWith("• ") || l.startsWith("✓ ")
                || l.startsWith("[ ] ") || l.startsWith("[x] ") || l.startsWith("[X] ");
    }

    /** Marks an edit. Always moves forward, even if another phone's clock runs ahead of this one. */
    void touch() {
        updated = Math.max(System.currentTimeMillis(), updated + 1);
    }

    Note copy() {
        Note n = new Note();
        n.id = id;
        n.synced = synced;
        n.set(this);
        return n;
    }

    /** Takes over everything the user can see from another version of this note. */
    void set(Note o) {
        text = o.text;
        color = o.color;
        created = o.created;
        updated = o.updated;
        type = o.type;
        items.clear();
        for (Item i : o.items) items.add(new Item(i.id, i.text, i.done));
    }

    /** True if the words match; colors and ticks may differ. */
    boolean sameText(Note o) {
        if (type != o.type || !text.trim().equals(o.text.trim())) return false;
        ArrayList<Item> a = visibleItems(), b = o.visibleItems();
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!a.get(i).text.trim().equals(b.get(i).text.trim())) return false;
        return true;
    }
}
