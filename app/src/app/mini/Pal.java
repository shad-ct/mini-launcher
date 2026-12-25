 
package app.mini;

import android.content.Context;

final class Pal {
    /** Theme table (3 rows of 7): bg, surface (sheets), field (sheet dividers), track, text, dim text, card. 0 derives the slot. */
    static final int W = 7;
    static final int[] ALL = {
        // 0: OLED Black (pure #000000)
        0xFF000000, 0xFF141414, 0xFF2A2A2A, 0xFF3E3E3E, 0xFFF0F0F0, 0xFF9E9E9E, 0xFF0D0D0D,
        // 1: White
        0xFFFFFFFF, 0xFFF2F2F2, 0xFFE0E0E0, 0xFFD0D0D0, 0xFF111111, 0xFF666666, 0xFFF2F2F2,
        // 2: Dracula
        0xFF282A36, 0xFF343746, 0xFF44475A, 0xFF44475A, 0xFFF8F8F2, 0xFFA8B0D4, 0xFF21222C
    };
    static boolean dark;
    static int bg, fg, surf, field, dim, track;


    static int mix(int a, int b, float t) {
        int r = 0xFF000000;
        for (int s = 0; s < 24; s += 8) r |= Math.round((a >> s & 255) * (1 - t) + (b >> s & 255) * t) << s;
        return r;
    }

    static void load(Context c) {
        int m = Prefs.i(Prefs.THEME, -1);
        if (m < 0) m = Prefs.i(Prefs.MODE, 0) == 1 ? 1 : 0;
        int[] all = ALL;
        if (m < 0 || (m + 1) * W > all.length) m = 0;
        int[] t = java.util.Arrays.copyOfRange(all, m * W, m * W + W);
        bg = t[0];
        surf = t[1];
        fg = t[4];
        dark = lum(bg) < 0.4f;
        // Themes with a 0 slot derive it from bg and text.
        field = t[2] != 0 ? t[2] : mix(bg, fg, 0.14f);
        track = t[3] != 0 ? t[3] : mix(bg, fg, 0.22f);
        dim = t[5] != 0 ? t[5] : mix(fg, bg, 0.22f);
    }

    static float lum(int c) {
        float[] v = {(c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f};
        for (int i = 0; i < 3; i++) v[i] = v[i] <= 0.03928f ? v[i] / 12.92f : (float) Math.pow((v[i] + 0.055f) / 1.055f, 2.4);
        return 0.2126f * v[0] + 0.7152f * v[1] + 0.0722f * v[2];
    }

    static float ratio(int a, int b) {
        float x = lum(a), y = lum(b);
        return (Math.max(x, y) + 0.05f) / (Math.min(x, y) + 0.05f);
    }
}
