 
package app.mini;

import android.view.View;

/** Tap and long-press on an app row: launch or open its menu. x is the app, or null to read it from the view tag. */
final class Tap implements View.OnClickListener, View.OnLongClickListener {
    final MainActivity a;
    final App x;

    Tap(MainActivity a, App x) {
        this.a = a;
        this.x = x;
    }

    @Override public void onClick(View v) {
        a.launch(x != null ? x : (App) v.getTag(), v);
    }

    @Override public boolean onLongClick(View v) {
        a.appMenu(x != null ? x : (App) v.getTag());
        return true;
    }
}
