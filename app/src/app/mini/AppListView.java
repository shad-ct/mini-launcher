 
package app.mini;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

final class AppListView extends LinearLayout {
    final MainActivity a;
    final EditText q;
    final ListView lv;
    final GridView gv;
    final LinearLayout gridWrap, gridRecBox;
    final TextView empty;
    final Index idx;
    List<App> all = new ArrayList<>();
    final List<App> shown = new ArrayList<>();
    boolean loaded, gridMode, iconOnlyCfg, cardsCfg, showIdxCfg = true;
    BaseAdapter ad, gridAd;
    LinearLayout recentHead;
    FrameLayout.LayoutParams idxLp;
    FrameLayout flv, top;

    AppListView(MainActivity a) {
        super(a);
        this.a = a;
        setOrientation(VERTICAL);
        setClickable(true);
        q = UI.search(a, S.search_hint);
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            public void onTextChanged(CharSequence s, int x, int y, int z) {
                filter();
                if (shown.size() == 1 && !q.getText().toString().trim().isEmpty() && Prefs.b(Prefs.AUTO, false)) {
                    final App only = shown.get(0);
                    q.post(() -> { if (shown.size() == 1 && shown.get(0) == only) a.launch(only); });
                }
            }
            public void afterTextChanged(Editable e) { }
        });
        q.setOnEditorActionListener((v, id, e) -> {
            if (!shown.isEmpty() && !q.getText().toString().trim().isEmpty()) a.launch(shown.get(0));
            return true;
        });
        addView(q, UI.lp(-1, -2));

        FrameLayout fl = new FrameLayout(a);
        lv = new ListView(a);
        lv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        lv.setDivider(null);
        lv.setScrollingCacheEnabled(false);
        lv.setVerticalScrollBarEnabled(false);
        lv.setPadding(0, 0, 0, UI.dp(58));
        lv.setClipToPadding(false);
        ad = new BaseAdapter() {
            public boolean hasStableIds() { return true; }
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return shown.get(i).key.hashCode(); }
            public View getView(int i, View v, ViewGroup p) {
                Row t = (Row) v;
                if (t == null) t = newRow();
                bind(t, shown.get(i));
                return t;
            }
        };
        lv.setAdapter(ad);
        fl.addView(lv, -1, -1);

        gridWrap = UI.col(a);
        gridRecBox = UI.col(a);
        gridRecBox.setVisibility(GONE);
        gridWrap.addView(gridRecBox, UI.lp(-1, -2));
        gv = new GridView(a);
        gv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        gv.setVerticalScrollBarEnabled(false);
        gv.setScrollingCacheEnabled(false);
        gv.setVerticalSpacing(UI.dp(10));
        gv.setHorizontalSpacing(UI.dp(4));
        gv.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        gv.setClipToPadding(false);
        gridAd = new BaseAdapter() {
            public boolean hasStableIds() { return true; }
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return shown.get(i).key.hashCode(); }
            public View getView(int i, View v, ViewGroup p) {
                return bindTile((LinearLayout) v, shown.get(i));
            }
        };
        gv.setAdapter(gridAd);
        gridWrap.addView(gv, UI.lp(-1, 0));
        ((LinearLayout.LayoutParams) gv.getLayoutParams()).weight = 1;
        gridWrap.setVisibility(GONE);
        fl.addView(gridWrap, -1, -1);

        idx = new Index(a);
        idx.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        fl.addView(idx, new FrameLayout.LayoutParams(UI.dp(UI.LIST_PAD), -1, Gravity.END));
        idxLp = (FrameLayout.LayoutParams) idx.getLayoutParams();
        flv = fl;
        empty = UI.tv(a, S.g(S.nothing_found), UI.TS_OPTION, Pal.dim);
        empty.setVisibility(GONE);
        fl.addView(empty, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.TOP));
        addTopButton(fl);
        addView(fl, UI.lp(-1, 0));
        ((LinearLayout.LayoutParams) fl.getLayoutParams()).weight = 1;
        ins();
        place();
    }

    Row newRow() {
        Row t = new Row(a);
        t.setTypeface(UI.tf);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, UI.TS_ROW * UI.fs);
        t.setTextColor(Pal.fg);
        t.setSingleLine();
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setMinHeight(UI.dp(47.6f));
        t.setCompoundDrawablePadding(UI.dp(16));
        t.setGravity(Gravity.CENTER_VERTICAL);
        UI.dimPress(t);
        Tap tp = new Tap(a, null);
        t.setOnClickListener(tp);
        t.setOnLongClickListener(tp);
        A11y.actions(a, t);
        return t;
    }

    void bind(Row t, App x) {
        boolean lh = Prefs.b(Prefs.LEFT, false);
        boolean iconOnly = iconOnlyCfg;
        boolean cards = cardsCfg;
        boolean showIcons = iconOnly || Prefs.b(Prefs.ICONS, false);
        t.lh = lh;
        t.showIdx = showIdxCfg;
        t.cards = cards;
        t.setMinHeight(UI.dp(cards ? 54 : 47.6f));
        if (cards) {
            boolean rtl = t.rtl();
            int baseIn = UI.dp(16), idxIn = UI.dp(50);
            int lIn = showIdxCfg && (lh != rtl) ? idxIn : baseIn;
            int rIn = showIdxCfg && (lh == rtl) ? idxIn : baseIn;
            t.setBackground(new android.graphics.drawable.InsetDrawable(
                    UI.box(Pal.surf & 0xD9FFFFFF, Pal.track, 1, 14), lIn, UI.dp(3), rIn, UI.dp(3)));
        } else {
            UI.focusRing(t);
        }
        t.setUsage(x.user == null ? Apps.usageText(a, x.cn.getPackageName()) : "");
        t.setContentDescription(iconOnly ? x.label : (t.use.isEmpty() ? null : x.label + ", " + t.use));
        t.setTag(x);
        t.setText(iconOnly ? "" : x.label);
        t.setTextColor(x.dim ? Pal.dim : Pal.fg);
        if (showIcons) {
            int s = UI.dp(iconOnly ? 44 : UI.ICON_APP);
            Drawable hit = Apps.cached(x);
            if (hit != null) {
                hit.setBounds(0, 0, s, s);
                t.setCompoundDrawables(hit, null, null, null);
            } else {
                t.setCompoundDrawables(null, null, null, null);
                Apps.iconAsync(a, x, d -> {
                    if (t.getTag() == x && d != null) {
                        d.setBounds(0, 0, s, s);
                        t.setCompoundDrawables(d, null, null, null);
                    }
                });
            }
        } else {
            t.setCompoundDrawables(null, null, null, null);
        }
    }

    LinearLayout bindTile(LinearLayout tile, App x) {
        boolean iconOnly = iconOnlyCfg;
        ImageView ic;
        TextView lbl;
        if (tile == null) {
            tile = UI.col(a);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(UI.dp(4), UI.dp(6), UI.dp(4), UI.dp(6));
            UI.press(tile);
            ic = new ImageView(a);
            ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
            tile.addView(ic, UI.lp(UI.dp(46), UI.dp(46)));
            lbl = UI.tv(a, "", UI.TS_CAPTION, Pal.fg);
            lbl.setSingleLine();
            lbl.setEllipsize(android.text.TextUtils.TruncateAt.END);
            lbl.setGravity(Gravity.CENTER);
            lbl.setPadding(0, UI.dp(4), 0, 0);
            tile.addView(lbl, UI.lp(-1, -2));
            Tap tp = new Tap(a, null);
            tile.setOnClickListener(tp);
            tile.setOnLongClickListener(tp);
            A11y.actions(a, tile);
        } else {
            ic = (ImageView) tile.getChildAt(0);
            lbl = (TextView) tile.getChildAt(1);
        }
        int targetH = UI.dp(iconOnly ? 58 : 76);
        if (tile.getMinimumHeight() != targetH) tile.setMinimumHeight(targetH);
        if (cardsCfg) {
            tile.setBackground(UI.box(Pal.surf & 0xD9FFFFFF, Pal.track, 1, 14));
            tile.setPadding(UI.dp(6), UI.dp(10), UI.dp(6), UI.dp(10));
        } else {
            UI.focusRing(tile);
            tile.setPadding(UI.dp(4), UI.dp(6), UI.dp(4), UI.dp(6));
        }
        tile.setTag(x);
        tile.setContentDescription(x.label);
        ic.setAlpha(x.dim ? 0.5f : 1f);
        Drawable hit = Apps.cached(x);
        if (hit != null) {
            ic.setImageDrawable(hit);
        } else {
            ic.setImageDrawable(null);
            final LinearLayout ft = tile;
            Apps.iconAsync(a, x, d -> {
                if (ft.getTag() == x && d != null) ic.setImageDrawable(d);
            });
        }
        int wantVis = iconOnly ? GONE : VISIBLE;
        if (lbl.getVisibility() != wantVis) lbl.setVisibility(wantVis);
        if (!iconOnly) {
            lbl.setText(x.label);
            lbl.setTextColor(x.dim ? Pal.dim : Pal.fg);
        }
        return tile;
    }

    LinearLayout recentView(List<App> r) {
        if (r.isEmpty()) return null;
        LinearLayout h = new LinearLayout(a);
        h.setOrientation(VERTICAL);
        TextView t = UI.tv(a, S.g(S.recent_head), UI.TS_CAPTION, Pal.dim);
        boolean lh = Prefs.b(Prefs.LEFT, false);
        t.setPadding(UI.dp(cardsCfg ? (showIdxCfg && lh ? 54 : 20) : (showIdxCfg && lh ? 74 : 30)), UI.dp(8), UI.dp(30), UI.dp(4));
        h.addView(t, UI.lp(-1, -2));
        for (App x : r) {
            Row row = newRow();
            bind(row, x);
            Tap tp = new Tap(a, x);
            row.setOnClickListener(tp);
            row.setOnLongClickListener(tp);
            h.addView(row, UI.lp(-1, -2));
        }
        return h;
    }

    final class Row extends TextView {
        final Paint up = new Paint(Paint.ANTI_ALIAS_FLAG);
        String use = "";
        boolean lh, cards, showIdx = true;

        Row(Context c) { super(c); }

        void setUsage(String u) {
            if (u.equals(use)) return;
            use = u;
            requestLayout();
            invalidate();
        }

        boolean rtl() { return getLayoutDirection() == LAYOUT_DIRECTION_RTL; }
        int end() { return UI.dp(cards ? (showIdx && !lh ? 50 : 16) + 12 : (!showIdx ? 24 : (lh ? 16 : 74))); }

        void paint() {
            up.setTypeface(UI.tf);
            up.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, UI.TS_CAPTION * UI.fs, getResources().getDisplayMetrics()));
        }

        int bw() { return Math.round(up.measureText(use)) + UI.dp(16); }

        @Override protected void onMeasure(int wm, int hm) {
            paint();
            int lw = use.isEmpty() ? 0 : bw() + UI.dp(8);
            int base = UI.dp(cards ? (showIdx && lh ? 50 : 16) + 14 : (showIdx && lh ? 74 : 30));
            int far = UI.dp(cards ? (showIdx && !lh ? 50 : 16) + 14 : (!showIdx ? 30 : (lh ? 30 : 62)));
            int near = Math.max(far, lw == 0 ? 0 : end() + lw);
            if (rtl()) setPadding(near, 0, base, 0); else setPadding(base, 0, near, 0);
            super.onMeasure(wm, hm);
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            if (use.isEmpty()) return;
            paint();
            int bw = bw(), bh = Math.round(up.descent() - up.ascent()) + UI.dp(6);
            boolean r = rtl();
            float x0 = r ? end() : getWidth() - end() - bw, cy = getHeight() / 2f;
            up.setColor(Pal.field);
            c.drawRoundRect(x0, cy - bh / 2f, x0 + bw, cy + bh / 2f, bh / 2f * UI.R_SCALE, bh / 2f * UI.R_SCALE, up);
            up.setColor(Pal.fg);
            up.setTextAlign(Paint.Align.CENTER);
            c.drawText(use, x0 + bw / 2f, cy - (up.ascent() + up.descent()) / 2f, up);
        }
    }

    void place() {
        boolean bot = Prefs.b(Prefs.S_BOT, false), lh = Prefs.b(Prefs.LEFT, false);
        gridMode = Prefs.b(Prefs.DRAWER_GRID, false);
        iconOnlyCfg = Prefs.b(Prefs.ICON_ONLY, false);
        cardsCfg = Prefs.b(Prefs.DRAWER_CARDS, false);
        showIdxCfg = Prefs.b(Prefs.SHOW_IDX, true);
        int cols = Math.max(3, Math.min(6, Prefs.i(Prefs.DRAWER_COLS, 4)));
        removeView(q);
        LinearLayout.LayoutParams qp = UI.lp(-1, -2);
        if (bot) {
            qp.setMargins(UI.dp(24), UI.dp(8), UI.dp(24), UI.dp(16));
            addView(q, qp);
        } else {
            qp.setMargins(UI.dp(24), UI.dp(24), UI.dp(24), UI.dp(16));
            addView(q, 0, qp);
        }
        lv.setStackFromBottom(bot);
        lv.setPadding(0, UI.dp(cardsCfg ? 4 : 0), 0, UI.dp(58));
        lv.setVisibility(gridMode ? GONE : VISIBLE);
        gridWrap.setVisibility(gridMode ? VISIBLE : GONE);
        gv.setNumColumns(cols);
        gv.setVerticalSpacing(UI.dp(cardsCfg ? 8 : 10));
        gv.setHorizontalSpacing(UI.dp(cardsCfg ? 8 : 4));
        int pStart = UI.dp(showIdxCfg && lh ? 42 : 16);
        int pEnd = UI.dp(showIdxCfg && !lh ? 42 : 16);
        gv.setPadding(pStart, UI.dp(6), pEnd, UI.dp(58));
        gridRecBox.setPadding(pStart, 0, pEnd, 0);
        idxLp.gravity = lh ? Gravity.START : Gravity.END;
        idxLp.setMargins(lh ? UI.dp(10) : 0, UI.dp(67), lh ? 0 : UI.dp(10), 0);
        idx.left = lh;
        idx.requestLayout();
        idx.invalidate();
        filter();
    }

    void focusSearch() {
        if (!Prefs.b(Prefs.KB_OPEN, false)) return;
        q.requestFocus();
        android.view.inputmethod.InputMethodManager m =
                (android.view.inputmethod.InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        m.showSoftInput(q, 0);
    }

    void addTopButton(FrameLayout fl) {
        top = new FrameLayout(a);
        FrameLayout disc = new FrameLayout(a);
        GradientDrawable ring = UI.oval(Pal.bg);
        ring.setStroke(UI.dp(1), Pal.fg);
        disc.setBackground(ring);
        top.addView(disc, new FrameLayout.LayoutParams(UI.dp(UI.CALL_BTN), UI.dp(UI.CALL_BTN), Gravity.CENTER));
        ImageView up = UI.icon(a, Ic.DOWN, Pal.fg, UI.ICON);
        up.setRotation(180);
        top.addView(up, new FrameLayout.LayoutParams(UI.dp(UI.ICON), UI.dp(UI.ICON), Gravity.CENTER));
        UI.focusRing(top);
        UI.tap(top, top, 0.5f, 1f);
        top.setContentDescription(S.g(S.cd_top));
        UI.clk(top, v -> {
            if (gridMode) {
                if (gv.getFirstVisiblePosition() > 24) gv.setSelection(12);
                gv.smoothScrollToPosition(0);
            } else {
                if (lv.getFirstVisiblePosition() > 20) lv.setSelection(10);
                lv.smoothScrollToPosition(0);
            }
        });
        top.setVisibility(GONE);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(UI.dp(48), UI.dp(48), Gravity.END | Gravity.BOTTOM);
        tp.rightMargin = UI.dp(UI.LIST_PAD);
        tp.bottomMargin = UI.dp(24);
        fl.addView(top, tp);
        android.widget.AbsListView.OnScrollListener sl = new android.widget.AbsListView.OnScrollListener() {
            public void onScrollStateChanged(android.widget.AbsListView v, int st) { }
            public void onScroll(android.widget.AbsListView v, int first, int count, int total) { showTop(first > count); }
        };
        lv.setOnScrollListener(sl);
        gv.setOnScrollListener(sl);
    }

    void showTop(boolean on) {
        if (on == (top.getVisibility() == VISIBLE)) return;
        top.animate().cancel();
        if (on) {
            top.setVisibility(VISIBLE);
            top.setAlpha(0);
            top.animate().alpha(1).setDuration(UI.dur(150));
        } else top.animate().alpha(0).setDuration(UI.dur(120)).withEndAction(() -> top.setVisibility(GONE));
    }

    void ins() { setPadding(Ins.l, Ins.t, Ins.r, Ins.b); }

    void onOpen() {
        if (!loaded) reload();
        a.home.hideHint();
        if (Prefs.b(Prefs.RECENT, false) || recentHead != null) filter();
        Apps.loadUsage(a, () -> { if (!gridMode) ad.notifyDataSetChanged(); });
    }

    void release() {
        loaded = false;
        all = new ArrayList<>();
        shown.clear();
        if (recentHead != null) { lv.removeHeaderView(recentHead); recentHead = null; }
        gridRecBox.removeAllViews();
        gridRecBox.setVisibility(GONE);
        ad.notifyDataSetChanged();
        gridAd.notifyDataSetChanged();
    }

    void clearSearch() {
        q.setText("");
        q.clearFocus();
    }

    void onClose() {
        q.setText("");
        q.clearFocus();
        lv.setSelection(0);
        gv.setSelection(0);
    }

    void reload() {
        loaded = true;
        all = Apps.visible(a);
        filter();
    }

    void filter() {
        shown.clear();
        String t = App.fold(q.getText().toString().trim());
        boolean showRec = t.isEmpty() && Prefs.b(Prefs.RECENT, false);
        List<App> rec = showRec ? Prefs.recent(all, 4) : new ArrayList<App>();
        java.util.HashSet<String> recKeys = new java.util.HashSet<>();
        for (App x : rec) recKeys.add(x.key);
        for (int r = 0; r < 3; r++) for (App x : all) {
            if (showRec && recKeys.contains(x.key)) continue;
            if (x.rank(t) == r) shown.add(x);
        }
        if (recentHead != null) { lv.removeHeaderView(recentHead); recentHead = null; }
        gridRecBox.removeAllViews();
        gridRecBox.setVisibility(GONE);
        boolean hasRec = false;
        if (showRec && !rec.isEmpty()) {
            hasRec = true;
            if (gridMode) {
                TextView rh = UI.tv(a, S.g(S.recent_head), UI.TS_CAPTION, Pal.dim);
                rh.setPadding(UI.dp(8), UI.dp(6), UI.dp(8), UI.dp(4));
                gridRecBox.addView(rh);
                LinearLayout row = UI.row(a);
                for (int i = 0; i < rec.size(); i++) {
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, -2, 1);
                    if (cardsCfg && i > 0) rlp.setMarginStart(UI.dp(6));
                    row.addView(bindTile(null, rec.get(i)), rlp);
                }
                for (int k = rec.size(); k < 4; k++) {
                    LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, 1, 1);
                    if (cardsCfg && k > 0) elp.setMarginStart(UI.dp(6));
                    row.addView(new View(a), elp);
                }
                gridRecBox.addView(row, UI.lp(-1, -2));
                View div = new View(a);
                div.setBackgroundColor(Pal.field);
                LinearLayout.LayoutParams dp = UI.lp(-1, UI.dp(1));
                dp.setMargins(UI.dp(8), UI.dp(8), UI.dp(8), UI.dp(6));
                gridRecBox.addView(div, dp);
                gridRecBox.setVisibility(VISIBLE);
            } else {
                recentHead = recentView(rec);
                if (recentHead != null) { lv.setAdapter(null); lv.addHeaderView(recentHead, null, false); lv.setAdapter(ad); }
            }
        }
        if (gridMode) gridAd.notifyDataSetChanged();
        else ad.notifyDataSetChanged();
        empty.setVisibility(shown.isEmpty() && !hasRec ? VISIBLE : GONE);
        idx.setVisibility(showIdxCfg && t.isEmpty() ? VISIBLE : GONE);
    }

    final class Index extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        static final String L = "#ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        boolean left;
        final java.util.ArrayList<android.graphics.Rect> ex = new java.util.ArrayList<>();

        Index(Context c) { super(c); p.setTextAlign(Paint.Align.CENTER); }

        float step() { return Math.min(UI.dp(19.1f), getHeight() / (float) L.length()); }

        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
            super.onLayout(ch, l, t, r, b);
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                int h = UI.dp(200), mid = Math.min((b - t) / 2, (int) (step() * L.length() / 2));
                ex.clear();
                ex.add(new android.graphics.Rect(0, Math.max(0, mid - h / 2), r - l, Math.min(b - t, mid + h / 2)));
                edges();
            }
        }

        void edges() {
            if (android.os.Build.VERSION.SDK_INT >= 29) setSystemGestureExclusionRects(a.covered() ? java.util.Collections.emptyList() : ex);
        }

        @Override protected void onDraw(Canvas c) {
            float h = step();
            p.setTypeface(UI.tf);
            p.setTextSize(UI.dp(UI.TS_INDEX) * UI.fs);
            p.setColor(Pal.fg);
            for (int i = 0; i < L.length(); i++)
                c.drawText(L, i, i + 1, left ? getWidth() - UI.dp(15.5f) : UI.dp(15.5f), h * i + h / 2 + p.getTextSize() / 3, p);
        }

        char lastCh;
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) lastCh = 0;
            if (e.getAction() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            float h = step();
            int i = Math.max(0, Math.min(L.length() - 1, (int) (e.getY() / h)));
            char ch = L.charAt(i);
            if (ch != lastCh) { lastCh = ch; UI.tick(this); }
            for (int k = 0; k < shown.size(); k++) {
                if (shown.get(k).letter() >= ch) {
                    if (gridMode) gv.setSelection(k);
                    else lv.setSelection(k + lv.getHeaderViewsCount());
                    break;
                }
            }
            return true;
        }
    }
}
