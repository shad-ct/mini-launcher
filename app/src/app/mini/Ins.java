 
package app.mini;

import android.os.Build;
import android.view.WindowInsets;

final class Ins {
    static int l, t, r, b;

    @SuppressWarnings("deprecation")
    static void set(WindowInsets w, android.content.Context c) {
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets i = w.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            l = i.left; t = i.top; r = i.right; b = i.bottom;
        } else {
            l = w.getSystemWindowInsetLeft(); t = w.getSystemWindowInsetTop();
            r = w.getSystemWindowInsetRight(); b = w.getSystemWindowInsetBottom();
        }
        // Wide windows (tablets, unfolded foldables): centre the content in a 480 dp column.
        int sw = c.getResources().getConfiguration().screenWidthDp;
        if (sw >= 600) {
            int ex = Math.round((sw - 480) / 2f * c.getResources().getDisplayMetrics().density);
            l += ex; r += ex;
        }
    }
}
