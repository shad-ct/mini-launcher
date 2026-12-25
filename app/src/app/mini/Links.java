 
package app.mini;

import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;

/** External browser links; nothing is fetched inside the app (no INTERNET permission). */
final class Links {
    private Links() { }

    static void open(MainActivity a, String url) {
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)); }
        catch (Exception ignored) { }
    }

    static LinearLayout row(MainActivity a, String title, String sub, String url) {
        LinearLayout r = UI.item(a, title, sub, UI.TS_ROW, UI.CARD_PAD);
        UI.chev(r, false);
        UI.press(r);
        r.setContentDescription(S.g(S.sup_open, title));
        UI.clk(r, v -> open(a, url));
        return r;
    }
}
