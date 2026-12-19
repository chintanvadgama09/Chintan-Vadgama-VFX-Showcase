package com.cvapps.simplenotes;

final class Note {
    long id;
    String text = "";
    int color;
    long created;
    long updated;

    boolean isBlank() {
        return text.trim().isEmpty();
    }

    /** First line is the title, the rest is the body. */
    String[] split() {
        String t = text.trim();
        int nl = t.indexOf('\n');
        if (nl < 0) return new String[]{t, ""};
        return new String[]{t.substring(0, nl).trim(), t.substring(nl + 1).trim()};
    }
}
