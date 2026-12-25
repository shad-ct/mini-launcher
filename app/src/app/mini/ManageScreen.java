 
package app.mini;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.ImageView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Cards for hidden, home and renamed apps (add-more bar), plus the searchable add picker. */
final class ManageScreen extends Screen {
    static final int HIDDEN = 0, HOME = 1, RENAMED = 2, PICK_HIDDEN = 3, PICK_HOME = 4, PICK_LIMIT = 5;
    final int mode;
    ListView lv;
    List<App> items = new ArrayList<>();
    TextView empty;
    View emptyBox;
    String query = "";

    ManageScreen(MainActivity a, int mode) {
        super(a, mode == HIDDEN ? S.set_hidden : mode == HOME ? S.set_home
                : mode == RENAMED ? S.set_renamed : S.pick_title);
        this.mode = mode;
        removeView(sv);
        boolean pick = mode >= PICK_HIDDEN;
        if (pick) {
            EditText q = UI.search(a, S.search_hint);
            q.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int i, int c, int n) { }
                public void onTextChanged(CharSequence s, int i, int b, int c) { }
                public void afterTextChanged(Editable e) { query = App.fold(e.toString().trim()); refresh(); }
            });
            LinearLayout.LayoutParams p = UI.lp(-1, -2);
            p.setMargins(UI.dp(UI.SEARCH_M), UI.dp(UI.BODY_TOP), UI.dp(UI.SEARCH_M), UI.dp(UI.SP_2));
            addView(q, p);
        }
        lv = new ListView(a);
        lv.setDivider(null);
        lv.setScrollingCacheEnabled(false);
        lv.setClipToPadding(false);
        if (!pick) {
            lv.setPadding(0, UI.dp(UI.BODY_TOP - UI.SP_2), 0, UI.dp(UI.BODY_BOTTOM));
            fade(lv);
        }
        lv.setAdapter(new BaseAdapter() {
            public int getCount() { return items.size(); }
            public Object getItem(int i) { return items.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup p) { return mode >= PICK_HIDDEN ? pickRow(items.get(i)) : card(items.get(i)); }
        });
        if (pick) lv.setOnItemClickListener((p, v, i, id) -> click(items.get(i)));
        emptyBox = UI.col(a);
        ((LinearLayout) emptyBox).setGravity(Gravity.CENTER);
        ((LinearLayout) emptyBox).setPadding(UI.dp(UI.EDGE), 0, UI.dp(UI.EDGE), 0);
        ((LinearLayout) emptyBox).addView(UI.icon(a, Ic.EMPTY, Pal.dim, 50));
        empty = UI.tv(a, "", UI.TS_ROW, Pal.dim);
        empty.setTypeface(UI.tf, android.graphics.Typeface.BOLD);
        empty.setGravity(Gravity.CENTER);
        empty.setLineSpacing(0, 1.2f);
        empty.setPadding(0, UI.dp(16), 0, 0);
        ((LinearLayout) emptyBox).addView(empty);
        FrameLayout fl = new FrameLayout(a);
        fl.addView(lv, new FrameLayout.LayoutParams(-1, -1));
        fl.addView(emptyBox, new FrameLayout.LayoutParams(-1, -1));
        addView(fl, UI.lp(-1, 0));
        ((LinearLayout.LayoutParams) fl.getLayoutParams()).weight = 1;
        if (mode == HIDDEN || mode == HOME) {
            LinearLayout add = UI.row(a);
            add.setGravity(Gravity.CENTER);
            add.setBackgroundColor(Pal.bg);
            add.addView(UI.icon(a, R.drawable.ic_add_circle, Pal.fg, UI.ICON));
            TextView t = UI.tv(a, S.g(S.add_more), UI.TS_CAPTION, Pal.fg);
            t.setPaddingRelative(UI.dp(8), 0, 0, 0);
            add.addView(t);
            UI.press(add);
            UI.clk(add, v -> a.push(new ManageScreen(a, mode == HIDDEN ? PICK_HIDDEN : PICK_HOME)));
            add.setMinimumHeight(UI.dp(72));
            addView(add, UI.lp(-1, -2));
        }
        refresh();
    }

    /** One 75dp surface card: name, optional new name, edit and remove circles. */
    View card(App x) {
        LinearLayout row = UI.row(a);
        row.setPadding(UI.dp(16), 0, UI.dp(16), 0);
        row.setMinimumHeight(UI.dp(75));
        android.graphics.drawable.GradientDrawable g = UI.round(Pal.surf, UI.R_CARD);
        row.setBackground(g);
        LinearLayout t = UI.col(a);
        t.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = UI.tv(a, mode == RENAMED ? x.orig : x.label, UI.TS_OPTION, Pal.fg);
        n.setTypeface(UI.tf, android.graphics.Typeface.BOLD);
        n.setSingleLine();
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(n);
        if (mode == RENAMED) {
            TextView nn = UI.tv(a, x.label, UI.TS_ROW, Pal.dim);
            nn.setSingleLine();
            nn.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.addView(nn);
        }
        row.addView(t, UI.lpw());
        if (mode == RENAMED) row.addView(glyph(Ic.EDIT, S.act_rename, v -> a.rename(x, this::refresh)), UI.lp(UI.dp(48), UI.dp(48)));
        View c = glyph(Ic.X, S.cd_remove, v -> remove(x));
        row.addView(c, UI.lp(UI.dp(48), UI.dp(48)));
        ((LinearLayout.LayoutParams) c.getLayoutParams()).setMarginEnd(-UI.dp(12));
        FrameLayout w = new FrameLayout(a);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2);
        p.setMargins(UI.dp(UI.EDGE), UI.dp(UI.SP_2), UI.dp(UI.EDGE), 0);
        w.addView(row, p);
        return w;
    }

    /** Plain 24 dp stroke glyph, no container, 48 dp touch target. */
    View glyph(int res, int cd, View.OnClickListener l) {
        FrameLayout w = new FrameLayout(a);
        w.addView(UI.icon(a, res, Pal.fg, 24), new FrameLayout.LayoutParams(UI.dp(24), UI.dp(24), Gravity.CENTER));
        w.setContentDescription(S.g(cd));
        UI.iconPress(w);
        UI.clk(w, l);
        return w;
    }

    /** Picker row: checkbox, 14sp name, 10dp above and below, 36dp sides. */
    View pickRow(App x) {
        LinearLayout row = UI.row(a);
        row.setPadding(UI.dp(UI.EDGE), UI.dp(10), UI.dp(UI.EDGE), UI.dp(10));
        row.setMinimumHeight(UI.dp(UI.ROW_MIN));
        boolean on = picked.contains(x.key);
        View cb = UI.icon(a, Ic.CHECK, on ? Pal.bg : 0, UI.ICON);
        cb.setBackground(on ? UI.round(Pal.fg, 3) : box());
        ((ImageView) cb).setImageAlpha(on ? 255 : 0);
        row.addView(cb, UI.lp(UI.dp(24), UI.dp(24)));
        TextView n = UI.tv(a, x.label, UI.TS_ROW, Pal.fg);
        n.setSingleLine();
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        n.setPaddingRelative(UI.dp(28), 0, 0, 0);
        row.addView(n, UI.lpw());
        return row;
    }

    android.graphics.drawable.GradientDrawable box() {
        android.graphics.drawable.GradientDrawable g = UI.round(0, 3);
        g.setStroke(UI.dp(2), Pal.fg);
        return g;
    }

    /** Selected keys for the picker modes, read once per refresh. */
    private Set<String> picked;

    @Override void refresh() {
        items.clear();
        Set<String> s = mode == HIDDEN || mode == PICK_HIDDEN ? Prefs.set(Prefs.HIDDEN)
                : mode == HOME || mode == PICK_HOME ? Prefs.set(Prefs.HOME) : null;
        if (mode == PICK_LIMIT) {
            picked = new java.util.HashSet<>();
            for (App x : Apps.all(a)) if (Limits.get(a, x.cn.getPackageName()) != null) picked.add(x.key);
        } else {
            picked = s;
        }
        Set<String> hid = Prefs.set(Prefs.HIDDEN);
        boolean showHidden = mode == HIDDEN || mode == PICK_HIDDEN;
        for (App x : Apps.all(a)) {
            if (!showHidden && hid.contains(x.key)) continue;
            if (mode == PICK_LIMIT && Limits.isProtected(a, x.cn.getPackageName())) continue;
            boolean in = s != null ? s.contains(x.key) : !x.label.equals(x.orig);
            if (mode >= PICK_HIDDEN ? x.low.contains(query) : in) items.add(x);
        }
        int msg = mode == HIDDEN ? S.none_hidden : mode == HOME ? S.none_home : S.none_renamed;
        empty.setText(msg == 0 ? "" : S.g(msg));
        emptyBox.setVisibility(items.isEmpty() && mode < PICK_HIDDEN ? View.VISIBLE : View.GONE);
        if (mode == HIDDEN && !Lock.secure(a)) empty.setText(empty.getText() + "\n\n" + S.g(S.hidden_nolock));
        ((BaseAdapter) lv.getAdapter()).notifyDataSetChanged();
    }

    void remove(App x) {
        if (mode == RENAMED) {
            Prefs.put("r:" + x.key, (String) null);
            Apps.dirty = true;
            a.reloadApps();
        } else {
            Prefs.toggle(mode == HIDDEN ? Prefs.HIDDEN : Prefs.HOME, x.key, false);
            a.appsReload();
            a.home.rebuildList();
        }
        refresh();
    }

    void click(App x) {
        if (mode == PICK_LIMIT) {
            LimitsScreen.editSheet(a, x.cn.getPackageName(), x.label, this::refresh);
            return;
        }
        String k = mode == PICK_HIDDEN ? Prefs.HIDDEN : Prefs.HOME;
        Prefs.toggle(k, x.key, !Prefs.set(k).contains(x.key));
        a.appsReload();
        a.home.rebuildList();
        refresh();
    }

    @Override void closed() {
        a.appsReload();
        a.home.rebuildList();
    }
}
