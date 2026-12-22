package cvapps.simplestickies;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;

import org.json.JSONException;
import org.json.JSONObject;

/** User settings: app theme, note palette, whether dark mode keeps the bright colors, and how round corners are. */
final class Prefs {
    static final int THEME_SYSTEM = 0, THEME_LIGHT = 1, THEME_DARK = 2;

    static final String[] PALETTE_NAMES = {"Pastel", "Vivid", "Earthy", "Ocean", "Sunset", "Paper"};

    private static final int[][] LIGHT = {
            {0xFFF0A5, 0xFFD5DF, 0xCFE4FF, 0xCDEFD6, 0xE2D8FF, 0xFFDCC4},
            {0xFFD43B, 0xFF8FAB, 0x74C0FC, 0x69DB7C, 0xB197FC, 0xFFA94D},
            {0xEADFC4, 0xE9CFC3, 0xCBD7BF, 0xC7D5DE, 0xDACFE1, 0xE6D2B5},
            {0xCDEBF5, 0xB8E6DF, 0xD5E2FF, 0xBFD8F0, 0xDDF3EA, 0xC9E3FA},
            {0xFFE0B2, 0xFFCCBC, 0xF8BBD0, 0xFFD180, 0xFFAB91, 0xE1BEE7},
            {0xFFFFFF, 0xF1F0EC, 0xE5E4DF, 0xD9D8D3, 0xEFEAE0, 0xE6EAEE},
    };
    private static final int[][] DARK = {
            {0x4D4527, 0x51303C, 0x273A52, 0x284634, 0x3C3456, 0x523A27},
            {0x7A5F00, 0x7D2E48, 0x1E5580, 0x236B33, 0x51399A, 0x804410},
            {0x4B4433, 0x4D3A33, 0x3A4634, 0x33414B, 0x443B4B, 0x4F4230},
            {0x1F3D48, 0x1B423D, 0x2A3756, 0x213650, 0x23443A, 0x1E3A55},
            {0x54401F, 0x553126, 0x4F2737, 0x5A4517, 0x572E20, 0x452C4D},
            {0x2C2C2C, 0x353535, 0x3F3F3F, 0x232323, 0x37332D, 0x2E3237},
    };
    static final int COLORS = 6;

    /** Corner styles: sharp, small, medium, round. Each scales the original (round) radius of a shape. */
    static final float[] CORNER_SCALE = {0.18f, 0.45f, 0.72f, 1f};
    static final int CORNERS_DEFAULT = 1;

    private Prefs() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static int theme(Context c) {
        return sp(c).getInt("theme", THEME_SYSTEM);
    }

    static int palette(Context c) {
        int p = sp(c).getInt("palette", 0);
        return p < 0 || p >= LIGHT.length ? 0 : p;
    }

    static boolean brightInDark(Context c) {
        return sp(c).getBoolean("bright", false);
    }

    static int corners(Context c) {
        int k = sp(c).getInt("corners", CORNERS_DEFAULT);
        return k < 0 || k >= CORNER_SCALE.length ? CORNERS_DEFAULT : k;
    }

    static float cornerScale(Context c) {
        return CORNER_SCALE[corners(c)];
    }

    /** A corner radius in px for a shape whose round style is the given dp. */
    static float corner(Context c, float roundDp) {
        return roundDp * cornerScale(c) * c.getResources().getDisplayMetrics().density;
    }

    /** The widget background for the chosen corners (widgets can't take a radius at run time). */
    static int widgetShape(Context c) {
        switch (corners(c)) {
            case 0:
                return R.drawable.widget_shape_0;
            case 2:
                return R.drawable.widget_shape_2;
            case 3:
                return R.drawable.widget_shape_3;
            default:
                return R.drawable.widget_shape;
        }
    }

    static void setCorners(Context c, int v) {
        edited(c, sp(c).edit().putInt("corners", v));
    }

    static void setTheme(Context c, int v) {
        edited(c, sp(c).edit().putInt("theme", v));
    }

    static void setPalette(Context c, int v) {
        edited(c, sp(c).edit().putInt("palette", v));
    }

    static void setBrightInDark(Context c, boolean v) {
        edited(c, sp(c).edit().putBoolean("bright", v));
    }

    // ---------------------------------------------------------------- syncing

    private static void edited(Context c, SharedPreferences.Editor e) {
        e.putLong("at", Math.max(System.currentTimeMillis(), editedAt(c) + 1)).apply();
        Sync.onLocalChange(c);
    }

    /** When the user last changed a setting; 0 = never. Settings from before 1.1 have no time and count as very old. */
    static long editedAt(Context c) {
        SharedPreferences p = sp(c);
        return p.getLong("at", p.contains("theme") || p.contains("palette") || p.contains("bright") ? 1 : 0);
    }

    static boolean unsynced(Context c) {
        return editedAt(c) != sp(c).getLong("synced", 0);
    }

    static void markSynced(Context c, long at) {
        sp(c).edit().putLong("synced", at).apply();
    }

    static JSONObject toJson(Context c) throws JSONException {
        return new JSONObject().put("theme", theme(c)).put("palette", palette(c))
                .put("bright", brightInDark(c)).put("corners", corners(c)).put("at", editedAt(c));
    }

    /** Takes over settings from another phone. Returns whether anything looks different now. */
    static boolean takeFrom(Context c, JSONObject o) {
        int t = o.optInt("theme"), p = o.optInt("palette");
        if (t < THEME_SYSTEM || t > THEME_DARK) t = THEME_SYSTEM;
        if (p < 0 || p >= LIGHT.length) p = 0;
        boolean b = o.optBoolean("bright");
        // a phone on 1.2 or older doesn't know corners: keep ours
        int k = o.has("corners") ? o.optInt("corners") : corners(c);
        if (k < 0 || k >= CORNER_SCALE.length) k = CORNERS_DEFAULT;
        boolean differs = t != theme(c) || p != palette(c) || b != brightInDark(c) || k != corners(c);
        sp(c).edit().putInt("theme", t).putInt("palette", p).putBoolean("bright", b).putInt("corners", k)
                .putLong("at", o.optLong("at")).apply();
        return differs;
    }

    /** Call from attachBaseContext: forces light/dark when the user picked one. */
    static void applyTheme(Activity a, Context base) {
        int t = theme(base);
        if (t == THEME_SYSTEM) return;
        Configuration c = new Configuration();
        c.fontScale = 0;
        c.uiMode = t == THEME_DARK ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
        a.applyOverrideConfiguration(c);
    }

    static boolean isNight(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /** A note color for an explicit day/night variant. */
    static int noteColor(Context c, int palette, int idx, boolean night) {
        if (idx < 0 || idx >= COLORS) idx = 0;
        boolean dark = night && !brightInDark(c);
        return 0xFF000000 | (dark ? DARK : LIGHT)[palette][idx];
    }

    /** A note color for the given (themed) context. */
    static int noteColor(Context c, int idx) {
        return noteColor(c, palette(c), idx, isNight(c));
    }

    /** Bright party colors, whatever the palette. */
    static int vivid(int i) {
        return 0xFF000000 | LIGHT[1][i % COLORS];
    }

    static boolean isLight(int color) {
        return Color.luminance(color) > 0.4f;
    }

    /** Main text color that reads well on the given background. */
    static int ink(int bg) {
        return isLight(bg) ? 0xFF1F1D17 : 0xFFECE8DF;
    }

    /** Secondary text color for the given background. */
    static int ink2(int bg) {
        return isLight(bg) ? 0x8A1F1D17 : 0x99ECE8DF;
    }
}
