 
package app.mini;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class ThemeScreen extends Screen {
    static final int[] NAMES = {S.theme_0, S.theme_1, S.theme_2};
    static final int[] DEMO = {S.demo_app1, S.demo_app2, S.demo_app3, S.demo_app4};

    ThemeScreen(MainActivity a) {
        super(a, S.set_theme);
        int cur = Prefs.i(Prefs.THEME, Prefs.i(Prefs.MODE, 0) == 1 ? 1 : 0);
        if (cur < 0 || cur >= NAMES.length) cur = 0;
        for (int m = 0; m < NAMES.length; m++) {
            final int id = m;
            LinearLayout.LayoutParams p = UI.lp(-1, -2);
            p.setMargins(UI.dp(UI.CARD_M), UI.dp(6), UI.dp(UI.CARD_M), UI.dp(6));
            body.addView(card(id, S.g(NAMES[id]), cur == id, () -> {
                Prefs.put(Prefs.THEME, id);
                a.themeChanged();
            }), p);
        }
    }

    /** Preview card in the theme's own palette with its name and sample apps. */
    View card(int m, String label, boolean sel, Runnable go) {
        int bg = Pal.ALL[m * Pal.W], fg = Pal.ALL[m * Pal.W + 4], dim = Pal.ALL[m * Pal.W + 5];
        LinearLayout c = UI.col(a);
        c.setBackground(UI.box(bg, sel ? Pal.fg : Pal.track, sel ? 2 : 1, UI.R_CARD));
        c.setPaddingRelative(UI.dp(UI.EDGE), UI.dp(UI.SP_2), UI.dp(UI.EDGE), UI.dp(UI.SP_2));
        LinearLayout head = UI.row(a);
        TextView title = UI.tv(a, label, UI.TS_TITLE, fg);
        title.setTypeface(UI.tf, android.graphics.Typeface.BOLD);
        head.addView(title, UI.lpw());
        if (sel) {
            android.widget.ImageView ck = UI.icon(a, Ic.CHECK, fg, UI.ICON);
            ck.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            head.addView(ck, UI.lp(UI.dp(UI.ICON), UI.dp(UI.ICON)));
        }
        c.addView(head);
        LinearLayout sample = UI.row(a);
        sample.setPadding(0, UI.dp(12), 0, UI.dp(4));
        sample.setGravity(Gravity.START);
        for (int i = 0; i < DEMO.length; i++) {
            TextView t = UI.tv(a, S.g(DEMO[i]), UI.TS_ROW, i == 0 ? fg : dim);
            t.setPaddingRelative(0, 0, UI.dp(16), 0);
            sample.addView(t);
        }
        c.addView(sample);
        c.setMinimumHeight(UI.dp(120));
        c.setContentDescription(label);
        c.setSelected(sel);
        c.setFocusable(true);
        android.graphics.drawable.StateListDrawable fs = new android.graphics.drawable.StateListDrawable();
        fs.addState(new int[] {android.R.attr.state_focused}, new android.graphics.drawable.ColorDrawable(UI.overlay()));
        if (android.os.Build.VERSION.SDK_INT >= 23) c.setForeground(fs);
        UI.clk(c, go);
        return c;
    }
}
