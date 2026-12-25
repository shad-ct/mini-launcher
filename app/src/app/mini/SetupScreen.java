 
package app.mini;

import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Optional permission and service rows. State is re-read on every resume. */
final class SetupScreen extends Screen {
    LinearLayout card;
    SetupScreen(MainActivity a) {
        super(a, S.menu_setup);
        View back = ((LinearLayout) getChildAt(0)).getChildAt(0);
                addBottomBack0();
        refresh();
    }

    void addBottomBack0() { bottomBar(new int[] {S.back}, new Runnable[] {new Act(19, a)}); }

    @Override void refresh() {
        body.removeAllViews();
        note(S.g(S.setup_intro));
        card = UI.col(a);
        card.setBackground(UI.round(Pal.surf, UI.R_CARD));
        card.setPadding(0, UI.dp(8), 0, UI.dp(8));
        LinearLayout.LayoutParams cp = UI.lp(-1, -2);
        cp.setMargins(UI.dp(UI.CARD_M), UI.dp(8), UI.dp(UI.CARD_M), 0);
        body.addView(card, cp);
        row(S.setup_home, S.setup_home_why, Sys.homeHeld(a), new Act(12, a), 0);
        row(S.setup_usage, S.setup_usage_why, Sys.usageOk(a),
                new Act(21, a), 0);
        if (Sys.a11yLock(a)) {
            boolean a11yLive = LockService.live != null;
            row(S.setup_a11y, a11yLive ? S.setup_a11y_why : (Sys.a11yOn(a) ? S.a11y_rebind : S.setup_a11y_why), a11yLive, new Act(22, a), 0);
        }
        if (!Sys.play(a)) row(S.setup_admin, S.setup_admin_why, Sys.adminOk(a), new Act(23, a), 0);
    }

    void row(int title, int why, boolean on, Runnable go, int extra) { row(title, why, on, go, extra, S.open); }

    /** Whole row is the 48dp+ target: title and reason on the left, a fixed 72 x 40 visual on the right. */
    void row(int title, int why, boolean on, Runnable go, int extra, int label) {
        LinearLayout r = UI.item(a, S.g(title), S.g(why), UI.TS_OPTION, UI.CARD_PAD);
        FrameLayout slot = UI.slot(r);
        LinearLayout.LayoutParams sp = UI.lp(btnW(), -2);
        sp.setMarginStart(UI.dp(UI.SP_2));
        slot.setLayoutParams(sp);
        slot.addView(btn(on, label), new FrameLayout.LayoutParams(-1, UI.dp(40), android.view.Gravity.CENTER));
        r.setContentDescription(S.g(title));
        if (!on) {
            UI.press(r);
            UI.clk(r, go);
        }
        state(r, on);
        card.addView(r);
    }

    /** Same width in both states: 72dp, or wider when the large font needs it. */
    int btnW() {
        TextView t = UI.tv(a, "", UI.TS_ROW, 0);
        float w = Math.max(t.getPaint().measureText(S.g(S.open)), t.getPaint().measureText(S.g(S.act_info)));
        return Math.max(UI.dp(72), Math.round(w) + UI.dp(20));
    }

    /** Visual only (the row is the target): outlined check when granted, filled "Open" when not. */
    View btn(boolean on, int label) {
        if (on) {
            android.widget.ImageView c = UI.icon(a, Ic.CHECK, Pal.fg, UI.ICON);
            c.setScaleType(android.widget.ImageView.ScaleType.CENTER);
            c.setBackground(UI.btnBg(false));
            return c;
        }
        TextView t = UI.tv(a, S.g(label), UI.TS_ROW, Pal.bg);
        t.setGravity(android.view.Gravity.CENTER);
        t.setSingleLine();
        t.setBackground(UI.btnBg(true));
        return t;
    }
}
