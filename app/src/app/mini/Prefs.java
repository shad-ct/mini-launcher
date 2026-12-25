 
package app.mini;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

final class Prefs {
    static final String MODE = "mode", THEME = "theme", ICONS = "icons", ICON_MONO = "icon_mono", ICON_ONLY = "icon_only", LOCK = "dtl", SHADE = "shade",
            FONT = "font", FONT_ID = "font_id", HIDDEN = "hidden", HOME = "home", SETUP = "setup",
            HINT = "hint", AUTO = "auto", H_TIME = "h_time", H_DATE = "h_date", H_YEAR = "h_year",
            H_DAY = "h_day", H_MONTH = "h_month", H_WEEK = "h_week", H_COUNT = "h_count", H_COUNT_LBL = "h_count_lbl", H_COUNT_MS = "h_count_ms",
            H_STAT = "h_stat", H_ALARM = "h_alarm", H_NOTE = "h_note", H_NOTE_TXT = "h_note_txt", H_STYLE = "h_style",
            CLOCK_STYLE = "clock_style", BATT_STYLE = "batt_style", BAR_STYLE = "bar_style",
            CALL_STYLE = "call_style", H_APP_CARD = "h_app_card", H_APP_VERT = "h_app_vert", H_APP_POS = "h_app_pos", DRAWER_CARDS = "drawer_cards",
            H_BATT = "h_batt", H_CALL = "h_call", BAR_H = "bar_h", BAR_W = "bar_w", H_POS = "h_pos", H_SCALE = "h_scale",
            PINCH = "pinch", LONG = "long", NO_LOCK = "no_lock", NO_SHADE = "no_shade", S_BOT = "s_bot",
            KB_OPEN = "kb_open", LEFT = "left", SHOW_IDX = "show_idx", B_ACT = "b_act", FONT_PCT = "font_pct",
            STATUS_BAR = "status_bar", USAGE = "usage", HAPTIC = "haptic", RECENT = "recent",
            RECENT_LOG = "recent_log", WIDGETS = "widgets",
            DRAWER_GRID = "drawer_grid", DRAWER_COLS = "drawer_cols",
            WALL_ALPHA = "wall_alpha", WALL_BLUR = "wall_blur", LIMITS = "limits";
    /** Settings that are off unless the user turns them on. */
    static boolean off(String k) {
        return k.equals(ICONS) || k.equals(ICON_MONO) || k.equals(ICON_ONLY) || k.equals(DRAWER_GRID)
                || k.equals(DRAWER_CARDS) || k.equals(H_APP_CARD) || k.equals(H_APP_VERT)
                || k.equals(H_MONTH) || k.equals(H_WEEK) || k.equals(H_COUNT) || k.equals(H_STAT) || k.equals(H_ALARM) || k.equals(H_NOTE)
                || k.equals(S_BOT) || k.equals(KB_OPEN) || k.equals(LEFT) || k.equals(B_ACT)
                || k.equals(STATUS_BAR) || k.equals(RECENT) || k.equals(AUTO);
    }
    static SharedPreferences p;

    /** Font size in percent, 75..150. Migrates the old 4-step FONT index (85, 100, 115, 130). */
    static int fontPct() {
        int v = p.getInt(FONT_PCT, -1);
        if (v < 0) {
            int[] old = {85, 100, 115, 130};
            int i = p.getInt(FONT, 1);
            v = old[i < 0 || i > 3 ? 1 : i];
        }
        return Math.max(75, Math.min(150, v));
    }

    static void init(Context c) {
        if (p == null) p = c.getApplicationContext().getSharedPreferences("s", 0);
    }

    static int i(String k, int d) { return p.getInt(k, d); }
    static boolean b(String k, boolean d) { return p.getBoolean(k, d); }
    static String s(String k) { return p.getString(k, null); }
    static void put(String k, int v) { p.edit().putInt(k, v).apply(); }
    static void put(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    static void put(String k, String v) {
        if (v == null) p.edit().remove(k).apply(); else p.edit().putString(k, v).apply();
    }
    static Set<String> set(String k) { return new HashSet<>(p.getStringSet(k, new HashSet<String>())); }
    static void put(String k, Set<String> v) { p.edit().putStringSet(k, v).apply(); }
    static void toggle(String k, String v, boolean on) {
        Set<String> s = set(k);
        if (on) s.add(v); else s.remove(v);
        put(k, s);
    }

    /** Records a launch (component name and time) when "Recent apps first" is on. Stays on the device, in these prefs. */
    static void launched(String key) {
        if (!b(RECENT, false)) return;
        StringBuilder sb = new StringBuilder(key + "@" + System.currentTimeMillis());
        String old = s(RECENT_LOG);
        int n = 1;
        if (old != null) for (String e : old.split("\n")) {
            if (e.isEmpty() || e.substring(0, Math.max(0, e.lastIndexOf('@'))).equals(key) || n >= 12) continue;
            sb.append('\n').append(e);
            n++;
        }
        put(RECENT_LOG, sb.toString());
    }

    /** Up to max apps from all, newest launch first. */
    static java.util.List<App> recent(java.util.List<App> all, int max) {
        java.util.List<App> out = new java.util.ArrayList<>();
        String log = s(RECENT_LOG);
        if (log == null) return out;
        StringBuilder keep = new StringBuilder();
        boolean pruned = false;
        for (String e : log.split("\n")) {
            int i = e.lastIndexOf('@');
            if (i < 0) continue;
            String k = e.substring(0, i);
            App f = null;
            for (App x : all) if (x.key.equals(k)) { f = x; break; }
            if (f == null) { pruned = !all.isEmpty() || pruned; if (!all.isEmpty()) continue; }
            if (keep.length() > 0) keep.append('\n');
            keep.append(e);
            if (f != null && out.size() < max) out.add(f);
        }
        if (pruned) put(RECENT_LOG, keep.toString());
        return out;
    }
}
