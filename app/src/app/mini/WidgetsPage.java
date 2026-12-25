 
package app.mini;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Title-less free-form canvas hosting real Android AppWidgets (reuses live views across edit mode toggles). */
final class WidgetsPage extends FrameLayout {
    static final int HOST_ID = 0x534B; // "SK"
    static final int REQ_BIND = 11, REQ_CFG = 12;
    private static final String PREF_PENDING = "pending_w";
    private static final int MIN_W_DP = 80, MIN_H_DP = 48, MAX_H_DP = 900, PAD_DP = 6, GRID_DP = 4;

    static final class Entry {
        final int id;
        int xDp, yDp, wDp, hDp;
        Entry(int id, int xDp, int yDp, int wDp, int hDp) {
            this.id = id;
            this.xDp = xDp;
            this.yDp = yDp;
            this.wDp = wDp;
            this.hDp = hDp;
        }
    }

    final MainActivity a;
    final AppWidgetManager awm;
    final AppWidgetHost host;
    final ScrollView sv;
    final FrameLayout canvas;
    final Snap.Guides guides;
    final LinearLayout emptyBox;
    final LinearLayout controls;
    final TextView editBtn;
    final TextView sizeTag;
    final List<Entry> entries = new ArrayList<>();
    /** Persistent live AppWidgetHostView instances keyed by appWidgetId so toggling edit never blanks widgets. */
    final HashMap<Integer, AppWidgetHostView> hostViews = new HashMap<>();
    final HashMap<Integer, WidgetSlot> slots = new HashMap<>();
    boolean listening, editing;

    WidgetsPage(MainActivity a) {
        super(a);
        this.a = a;
        setBackgroundColor(Pal.bg);
        setClickable(true);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        awm = AppWidgetManager.getInstance(a.getApplicationContext());
        host = new AppWidgetHost(a.getApplicationContext(), HOST_ID);

        sv = new ScrollView(a);
        Screen.fade(sv);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);
        canvas = new FrameLayout(a);
        canvas.setOnLongClickListener(v -> {
            if (!entries.isEmpty() && !editing) { UI.tick(v); setEditing(true); return true; }
            return false;
        });
        sv.addView(canvas, new LayoutParams(-1, -2));
        addView(sv, new LayoutParams(-1, -1));
        guides = new Snap.Guides(a);
        canvas.addView(guides, new LayoutParams(-1, -1));

        emptyBox = UI.col(a);
        emptyBox.setGravity(Gravity.CENTER);
        emptyBox.setPadding(UI.dp(UI.EDGE), UI.dp(UI.SP_4), UI.dp(UI.EDGE), UI.dp(UI.SP_4));
        TextView et = UI.tv(a, S.g(S.w_empty), UI.TS_ROW, Pal.dim);
        et.setGravity(Gravity.CENTER);
        emptyBox.addView(et);
        TextView addBtn = UI.btn(a, S.g(S.w_add), true);
        LinearLayout.LayoutParams bp = UI.lp(-2, -2);
        bp.topMargin = UI.dp(16);
        UI.clk(addBtn, v -> a.push(new WidgetPickerScreen(a)));
        emptyBox.addView(addBtn, bp);
        addView(emptyBox, new LayoutParams(-1, -1));

        sizeTag = UI.tv(a, "", UI.TS_CAPTION, Pal.bg);
        sizeTag.setBackground(UI.round(Pal.fg, 12));
        sizeTag.setPadding(UI.dp(10), UI.dp(4), UI.dp(10), UI.dp(4));
        sizeTag.setVisibility(GONE);
        LayoutParams stp = new LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        stp.topMargin = UI.dp(10);
        addView(sizeTag, stp);

        // Minimal floating bottom-right controls so the entire top starts flush with widgets.
        controls = UI.row(a);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        editBtn = UI.tv(a, S.g(S.w_edit), UI.TS_CAPTION, Pal.fg);
        editBtn.setBackground(UI.box(Pal.surf, Pal.track, 1, 20));
        editBtn.setPadding(UI.dp(14), UI.dp(10), UI.dp(14), UI.dp(10));
        editBtn.setMinHeight(UI.dp(40));
        editBtn.setGravity(Gravity.CENTER);
        UI.clk(editBtn, v -> setEditing(!editing));
        LinearLayout.LayoutParams ep = UI.lp(-2, -2);
        ep.setMarginEnd(UI.dp(8));
        controls.addView(editBtn, ep);

        FrameLayout add = new FrameLayout(a);
        add.setBackground(UI.box(Pal.surf, Pal.track, 1, 20));
        add.addView(UI.icon(a, R.drawable.ic_add_circle, Pal.fg, 22), new LayoutParams(UI.dp(22), UI.dp(22), Gravity.CENTER));
        add.setContentDescription(S.g(S.w_add));
        UI.iconPress(add);
        UI.clk(add, v -> { if (editing) setEditing(false); a.push(new WidgetPickerScreen(a)); });
        controls.addView(add, UI.lp(UI.dp(40), UI.dp(40)));

        LayoutParams ctlp = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        ctlp.rightMargin = UI.dp(14);
        ctlp.bottomMargin = UI.dp(14);
        addView(controls, ctlp);

        ins();
        loadEntries();
        syncViews();
    }

    void ins() {
        setPadding(Ins.l, Ins.t, Ins.r, Ins.b);
    }

    void setEditing(boolean on) {
        if (on && a.pager != null && a.pager.page == -1) a.pager.go(-1, false);
        editing = on;
        editBtn.setText(S.g(on ? S.done : S.w_edit));
        editBtn.setBackground(on ? UI.round(Pal.fg, 20) : UI.box(Pal.surf, Pal.track, 1, 20));
        editBtn.setTextColor(on ? Pal.bg : Pal.fg);
        sizeTag.setVisibility(GONE);
        // Only toggle overlay chrome on existing live WidgetSlots (never recreate AppWidgetHostViews).
        int maxWDp = canvasWidthDp();
        for (Entry e : entries) {
            WidgetSlot slot = slots.get(e.id);
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(e.id);
            if (slot != null && info != null) slot.setEditOverlay(on, e, hostViews.get(e.id), info, maxWDp);
        }
    }

    void start() {
        if (!entries.isEmpty() && !listening) {
            try { host.startListening(); listening = true; } catch (Exception ignored) { }
        }
    }

    void stop() {
        if (listening) {
            try { host.stopListening(); } catch (Exception ignored) { }
            listening = false;
        }
    }

    void onOpen() {
        start();
    }

    private int canvasWidthDp() {
        int w = getWidth();
        if (w <= 0) w = getResources().getDisplayMetrics().widthPixels - Ins.l - Ins.r;
        return Math.max(200, Math.round(w / UI.dens));
    }

    private static int snap(int dp) {
        return Math.round(dp / (float) GRID_DP) * GRID_DP;
    }

    private void loadEntries() {
        entries.clear();
        String raw = Prefs.s(Prefs.WIDGETS);
        if (raw == null || raw.isEmpty()) return;
        boolean dirty = false;
        int fullW = Math.max(MIN_W_DP, canvasWidthDp() - PAD_DP * 2);
        int cursorY = PAD_DP;
        for (String line : raw.split("\n")) {
            String[] p = line.split(":");
            if (p.length < 2) continue;
            try {
                int id = Integer.parseInt(p[0]);
                if (awm.getAppWidgetInfo(id) == null) {
                    try { host.deleteAppWidgetId(id); } catch (Exception ignored) { }
                    dirty = true;
                    continue;
                }
                if (p.length >= 5) {
                    int x = Math.max(0, Integer.parseInt(p[1]));
                    int y = Math.max(0, Integer.parseInt(p[2]));
                    int w = Math.max(MIN_W_DP, Integer.parseInt(p[3]));
                    int h = Math.max(MIN_H_DP, Math.min(MAX_H_DP, Integer.parseInt(p[4])));
                    entries.add(new Entry(id, x, y, w, h));
                    cursorY = Math.max(cursorY, y + h + PAD_DP);
                } else {
                    int h = Math.max(MIN_H_DP, Math.min(MAX_H_DP, Integer.parseInt(p[1])));
                    entries.add(new Entry(id, PAD_DP, cursorY, fullW, h));
                    cursorY += h + PAD_DP;
                    dirty = true;
                }
            } catch (Exception ignored) { dirty = true; }
        }
        if (dirty) saveEntries();
    }

    private void saveEntries() {
        if (entries.isEmpty()) { Prefs.put(Prefs.WIDGETS, (String) null); return; }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < entries.size(); i++) {
            if (i > 0) sb.append('\n');
            Entry e = entries.get(i);
            sb.append(e.id).append(':').append(e.xDp).append(':').append(e.yDp)
                    .append(':').append(e.wDp).append(':').append(e.hDp);
        }
        Prefs.put(Prefs.WIDGETS, sb.toString());
    }

    private int defaultHeightDp(AppWidgetProviderInfo info) {
        int h = info.minHeight;
        if (h <= 0) h = UI.dp(140);
        int dp = Math.round(h / UI.dens);
        return Math.max(MIN_H_DP, Math.min(MAX_H_DP, Math.max(dp, 120)));
    }

    private int nextYDp() {
        int max = PAD_DP;
        for (Entry e : entries) max = Math.max(max, e.yDp + e.hDp + PAD_DP);
        return max;
    }

    void beginAdd(AppWidgetProviderInfo info) {
        int id;
        try { id = host.allocateAppWidgetId(); } catch (Exception e) { return; }
        Prefs.put(PREF_PENDING, id);
        boolean bound = false;
        try {
            if (Build.VERSION.SDK_INT >= 21 && info.getProfile() != null) {
                bound = awm.bindAppWidgetIdIfAllowed(id, info.getProfile(), info.provider, null);
            } else {
                bound = awm.bindAppWidgetIdIfAllowed(id, info.provider);
            }
        } catch (Exception ignored) { }
        if (bound) {
            afterBind(id, info);
        } else {
            Intent intent = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
            if (Build.VERSION.SDK_INT >= 21 && info.getProfile() != null) {
                intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.getProfile());
            }
            try { a.startActivityForResult(intent, REQ_BIND); }
            catch (Exception e) { cancelPending(id); }
        }
    }

    void onActivityResult(int req, int res, Intent data) {
        int saved = Prefs.i(PREF_PENDING, -1);
        int id = data != null ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, saved) : saved;
        if (req == REQ_BIND) {
            if (res == Activity.RESULT_OK && id >= 0) {
                AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
                if (info != null) afterBind(id, info);
                else cancelPending(id);
            } else {
                cancelPending(id);
            }
        } else if (req == REQ_CFG) {
            Prefs.put(PREF_PENDING, (String) null);
            if (res == Activity.RESULT_OK && id >= 0) {
                commitWidget(id);
            } else if (id >= 0 && !contains(id)) {
                try { host.deleteAppWidgetId(id); } catch (Exception ignored) { }
            }
        }
    }

    private void afterBind(int id, AppWidgetProviderInfo info) {
        if (info.configure != null) {
            try {
                host.startAppWidgetConfigureActivityForResult(a, id, 0, REQ_CFG, null);
                return;
            } catch (Exception e) {
                try {
                    Intent cfg = new Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                            .setComponent(info.configure)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
                    a.startActivityForResult(cfg, REQ_CFG);
                    return;
                } catch (Exception ignored) { }
            }
        }
        Prefs.put(PREF_PENDING, (String) null);
        commitWidget(id);
    }

    private void commitWidget(int id) {
        AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
        if (info == null) return;
        if (!contains(id)) {
            int fullW = Math.max(MIN_W_DP, canvasWidthDp() - PAD_DP * 2);
            entries.add(new Entry(id, PAD_DP, nextYDp(), fullW, defaultHeightDp(info)));
            saveEntries();
        }
        start();
        syncViews();
        a.pager.go(-1, true);
    }

    private boolean contains(int id) {
        for (Entry e : entries) if (e.id == id) return true;
        return false;
    }

    private void cancelPending(int id) {
        Prefs.put(PREF_PENDING, (String) null);
        if (id >= 0 && !contains(id)) {
            try { host.deleteAppWidgetId(id); } catch (Exception ignored) { }
        }
    }

    private void updateCanvasHeight() {
        int minH = getHeight() > 0 ? getHeight() - getPaddingTop() - getPaddingBottom()
                : getResources().getDisplayMetrics().heightPixels - Ins.t - Ins.b;
        int bottom = Math.max(200, minH);
        for (Entry e : entries) bottom = Math.max(bottom, UI.dp(e.yDp + e.hDp + 100));
        ViewGroup.LayoutParams lp = canvas.getLayoutParams();
        if (lp != null && lp.height != bottom) { lp.height = bottom; canvas.setLayoutParams(lp); }
    }

    /** Reconciles canvas slots with entries while preserving existing live AppWidgetHostView instances. */
    void syncViews() {
        boolean empty = entries.isEmpty();
        emptyBox.setVisibility(empty ? VISIBLE : GONE);
        sv.setVisibility(empty ? GONE : VISIBLE);
        controls.setVisibility(empty ? GONE : VISIBLE);
        if (empty) {
            editing = false;
            guides.clear();
            canvas.removeAllViews();
            canvas.addView(guides, new LayoutParams(-1, -1));
            slots.clear();
            hostViews.clear();
            return;
        }
        if (guides.getParent() == null) canvas.addView(guides, new LayoutParams(-1, -1));
        start();
        int maxWDp = canvasWidthDp();
        boolean dirty = false;
        java.util.HashSet<Integer> keep = new java.util.HashSet<>();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(e.id);
            if (info == null) {
                try { host.deleteAppWidgetId(e.id); } catch (Exception ignored) { }
                entries.remove(i--);
                dirty = true;
                continue;
            }
            keep.add(e.id);
            if (e.wDp > maxWDp) { e.wDp = maxWDp; dirty = true; }
            if (e.xDp + e.wDp > maxWDp) { e.xDp = Math.max(0, maxWDp - e.wDp); dirty = true; }

            WidgetSlot slot = slots.get(e.id);
            AppWidgetHostView hv = hostViews.get(e.id);
            if (slot == null) {
                slot = new WidgetSlot(a);
                try {
                    hv = host.createView(a.getApplicationContext(), e.id, info);
                    hv.setAppWidget(e.id, info);
                    hv.setPadding(0, 0, 0, 0);
                    hostViews.put(e.id, hv);
                    slot.addView(hv, new LayoutParams(-1, -1));
                } catch (Throwable t) {
                    TextView err = UI.tv(a, info.loadLabel(a.getPackageManager()) + ": " + t.getClass().getSimpleName(), UI.TS_CAPTION, Pal.dim);
                    err.setGravity(Gravity.CENTER);
                    err.setBackground(UI.box(Pal.surf, Pal.track, 1, UI.R_CARD));
                    slot.addView(err, new LayoutParams(-1, -1));
                }
                slots.put(e.id, slot);
                canvas.addView(slot);
            }
            LayoutParams sp = new LayoutParams(UI.dp(e.wDp), UI.dp(e.hDp), Gravity.TOP | Gravity.LEFT);
            sp.leftMargin = UI.dp(e.xDp);
            sp.topMargin = UI.dp(e.yDp);
            slot.setLayoutParams(sp);
            if (hv != null) updateSize(hv, e.wDp, e.hDp);
            slot.setEditOverlay(editing, e, hv, info, maxWDp);
        }
        // Remove stale slots.
        ArrayList<Integer> dead = new ArrayList<>();
        for (Integer id : slots.keySet()) if (!keep.contains(id)) dead.add(id);
        for (Integer id : dead) {
            WidgetSlot s = slots.remove(id);
            hostViews.remove(id);
            if (s != null) canvas.removeView(s);
        }
        if (dirty) {
            saveEntries();
            if (entries.isEmpty()) { syncViews(); return; }
        }
        updateCanvasHeight();
    }

    private FrameLayout chip(int ic, int cd, int bg, int fg) {
        FrameLayout f = new FrameLayout(a);
        GradientDrawable g = UI.oval(bg);
        g.setStroke(UI.dp(1), Pal.track);
        f.setBackground(g);
        f.addView(UI.icon(a, ic, fg, 16), new LayoutParams(UI.dp(16), UI.dp(16), Gravity.CENTER));
        f.setContentDescription(S.g(cd));
        return f;
    }

    private void addHandle(FrameLayout target, FrameLayout slot, int grav, int wDp, int hDp,
                           Entry e, AppWidgetHostView hv, int maxWDp, int mode, boolean corner) {
        FrameLayout h = new FrameLayout(a);
        View dot = new View(a);
        dot.setBackground(corner ? UI.oval(Pal.fg) : UI.round(Pal.fg, 3));
        int dw = corner ? 14 : (mode == 1 || mode == 4 ? 5 : 28);
        int dh = corner ? 14 : (mode == 1 || mode == 4 ? 28 : 5);
        h.addView(dot, new LayoutParams(UI.dp(dw), UI.dp(dh), Gravity.CENTER));
        attachDrag(h, slot, e, hv, maxWDp, mode);
        target.addView(h, new LayoutParams(UI.dp(wDp), UI.dp(hDp), grav));
    }

    private void attachDrag(View handle, FrameLayout slot, Entry e, AppWidgetHostView hv, int maxWDp, int mode) {
        handle.setOnTouchListener(new OnTouchListener() {
            float rx0, ry0;
            int ox, oy, ow, oh;
            final ArrayList<Float> cx = new ArrayList<>(), cy = new ArrayList<>();
            @Override public boolean onTouch(View v, MotionEvent ev) {
                LayoutParams lp = (LayoutParams) slot.getLayoutParams();
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        rx0 = ev.getRawX(); ry0 = ev.getRawY();
                        ox = e.xDp; oy = e.yDp; ow = e.wDp; oh = e.hDp;
                        cx.clear(); cy.clear();
                        float cw = canvas.getWidth() > 0 ? canvas.getWidth() : UI.dp(maxWDp);
                        cx.add((float) UI.dp(PAD_DP));
                        cx.add(cw / 2f);
                        cx.add(cw - UI.dp(PAD_DP));
                        cy.add((float) UI.dp(PAD_DP));
                        for (Entry o : entries) {
                            if (o == e) continue;
                            Snap.addRect(cx, cy, UI.dp(o.xDp), UI.dp(o.yDp),
                                    UI.dp(o.xDp + o.wDp), UI.dp(o.yDp + o.hDp));
                        }
                        slot.bringToFront();
                        guides.bringToFront();
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                        sv.requestDisallowInterceptTouchEvent(true);
                        sizeTag.setText(ow + "\u00d7" + oh);
                        sizeTag.setVisibility(VISIBLE);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float ddx = (ev.getRawX() - rx0) / UI.dens;
                        float ddy = (ev.getRawY() - ry0) / UI.dens;
                        float th = UI.dp(7);
                        float gx = Float.NaN, gy = Float.NaN;
                        int nx = ox, ny = oy, nw = ow, nh = oh;
                        if (mode == 0) {
                            float[] sx = Snap.snapSpan((ox + ddx) * UI.dens, ow * UI.dens, cx, th);
                            float[] sy = Snap.snapSpan((oy + ddy) * UI.dens, oh * UI.dens, cy, th);
                            int rx = Float.isNaN(sx[1]) ? snap(Math.round(ox + ddx)) : Math.round((ox + ddx) + sx[0] / UI.dens);
                            int ry = Float.isNaN(sy[1]) ? snap(Math.round(oy + ddy)) : Math.round((oy + ddy) + sy[0] / UI.dens);
                            nx = Math.max(0, Math.min(maxWDp - ow, rx));
                            ny = Math.max(0, ry);
                            if (!Float.isNaN(sx[1]) && Math.abs(rx - nx) == 0) gx = sx[1];
                            if (!Float.isNaN(sy[1]) && Math.abs(ry - ny) == 0) gy = sy[1];
                        } else if (mode == 1) {
                            float[] sx = Snap.snapEdge((ox + ow + ddx) * UI.dens, cx, th);
                            int rr = Float.isNaN(sx[1]) ? snap(Math.round(ox + ow + ddx)) : Math.round((ox + ow + ddx) + sx[0] / UI.dens);
                            nw = Math.max(MIN_W_DP, Math.min(maxWDp - ox, rr - ox));
                            if (!Float.isNaN(sx[1])) gx = sx[1];
                        } else if (mode == 2) {
                            float[] sy = Snap.snapEdge((oy + oh + ddy) * UI.dens, cy, th);
                            int bb = Float.isNaN(sy[1]) ? snap(Math.round(oy + oh + ddy)) : Math.round((oy + oh + ddy) + sy[0] / UI.dens);
                            nh = Math.max(MIN_H_DP, Math.min(MAX_H_DP, bb - oy));
                            if (!Float.isNaN(sy[1])) gy = sy[1];
                        } else if (mode == 3) {
                            float[] sx = Snap.snapEdge((ox + ow + ddx) * UI.dens, cx, th);
                            float[] sy = Snap.snapEdge((oy + oh + ddy) * UI.dens, cy, th);
                            int rr = Float.isNaN(sx[1]) ? snap(Math.round(ox + ow + ddx)) : Math.round((ox + ow + ddx) + sx[0] / UI.dens);
                            int bb = Float.isNaN(sy[1]) ? snap(Math.round(oy + oh + ddy)) : Math.round((oy + oh + ddy) + sy[0] / UI.dens);
                            nw = Math.max(MIN_W_DP, Math.min(maxWDp - ox, rr - ox));
                            nh = Math.max(MIN_H_DP, Math.min(MAX_H_DP, bb - oy));
                            if (!Float.isNaN(sx[1])) gx = sx[1];
                            if (!Float.isNaN(sy[1])) gy = sy[1];
                        } else if (mode == 4) {
                            float[] sx = Snap.snapEdge((ox + ddx) * UI.dens, cx, th);
                            int ll = Float.isNaN(sx[1]) ? snap(Math.round(ox + ddx)) : Math.round((ox + ddx) + sx[0] / UI.dens);
                            int candX = Math.max(0, Math.min(ox + ow - MIN_W_DP, ll));
                            nw = ox + ow - candX;
                            nx = candX;
                            if (!Float.isNaN(sx[1])) gx = sx[1];
                        } else if (mode == 5) {
                            float[] sy = Snap.snapEdge((oy + ddy) * UI.dens, cy, th);
                            int tt = Float.isNaN(sy[1]) ? snap(Math.round(oy + ddy)) : Math.round((oy + ddy) + sy[0] / UI.dens);
                            int candY = Math.max(0, Math.min(oy + oh - MIN_H_DP, tt));
                            nh = Math.min(MAX_H_DP, oy + oh - candY);
                            ny = oy + oh - nh;
                            if (!Float.isNaN(sy[1])) gy = sy[1];
                        }
                        guides.update(gx, gy);
                        if (nx != e.xDp || ny != e.yDp || nw != e.wDp || nh != e.hDp) {
                            e.xDp = nx; e.yDp = ny; e.wDp = nw; e.hDp = nh;
                            lp.leftMargin = UI.dp(nx);
                            lp.topMargin = UI.dp(ny);
                            lp.width = UI.dp(nw);
                            lp.height = UI.dp(nh);
                            slot.setLayoutParams(lp);
                            sizeTag.setText(nw + "\u00d7" + nh);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        guides.clear();
                        sv.requestDisallowInterceptTouchEvent(false);
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                        sizeTag.setVisibility(GONE);
                        updateCanvasHeight();
                        if (hv != null) updateSize(hv, e.wDp, e.hDp);
                        saveEntries();
                        return true;
                }
                return false;
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void updateSize(AppWidgetHostView hv, int wdp, int hdp) {
        try {
            Bundle b = new Bundle();
            b.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wdp);
            b.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wdp);
            b.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hdp);
            b.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, hdp);
            hv.updateAppWidgetOptions(b);
            hv.updateAppWidgetSize(b, wdp, hdp, wdp, hdp);
        } catch (Exception ignored) { }
    }

    /** Widget container that toggles an overlay for editing without removing its live AppWidgetHostView. */
    private final class WidgetSlot extends FrameLayout {
        private boolean hasScrollable;
        private FrameLayout overlay;

        WidgetSlot(Context c) { super(c); }

        void setEditOverlay(boolean show, Entry e, AppWidgetHostView hv, AppWidgetProviderInfo info, int maxWDp) {
            if (!show) {
                if (overlay != null) { removeView(overlay); overlay = null; }
                return;
            }
            if (overlay != null) { removeView(overlay); overlay = null; }
            FrameLayout ov = new FrameLayout(a);
            GradientDrawable border = new GradientDrawable();
            border.setColor(Pal.dark ? 0x22FFFFFF : 0x18000000);
            border.setStroke(UI.dp(2), Pal.fg, UI.dp(6), UI.dp(4));
            border.setCornerRadius(UI.dp(UI.R_CARD));
            ov.setBackground(border);
            attachDrag(ov, this, e, hv, maxWDp, 0);

            addHandle(ov, this, Gravity.END | Gravity.CENTER_VERTICAL, 26, 48, e, hv, maxWDp, 1, false);
            addHandle(ov, this, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 48, 26, e, hv, maxWDp, 2, false);
            addHandle(ov, this, Gravity.START | Gravity.CENTER_VERTICAL, 26, 48, e, hv, maxWDp, 4, false);
            addHandle(ov, this, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 48, 26, e, hv, maxWDp, 5, false);
            addHandle(ov, this, Gravity.BOTTOM | Gravity.END, 32, 32, e, hv, maxWDp, 3, true);

            FrameLayout del = chip(Ic.TRASH, S.w_remove, Pal.fg, Pal.bg);
            UI.clk(del, v -> {
                entries.remove(e);
                slots.remove(e.id);
                hostViews.remove(e.id);
                canvas.removeView(this);
                try { host.deleteAppWidgetId(e.id); } catch (Exception ignored) { }
                saveEntries();
                if (entries.isEmpty()) stop();
                syncViews();
            });
            LayoutParams dp = new LayoutParams(UI.dp(32), UI.dp(32), Gravity.TOP | Gravity.END);
            dp.topMargin = UI.dp(4);
            dp.rightMargin = UI.dp(4);
            ov.addView(del, dp);

            if (info.configure != null && (Build.VERSION.SDK_INT < 28 || (info.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE) != 0)) {
                FrameLayout cfg = chip(Ic.EDIT, S.w_cfg, Pal.surf, Pal.fg);
                UI.clk(cfg, v -> {
                    Prefs.put(PREF_PENDING, e.id);
                    try { host.startAppWidgetConfigureActivityForResult(a, e.id, 0, REQ_CFG, null); } catch (Exception ignored) { }
                });
                LayoutParams cp = new LayoutParams(UI.dp(32), UI.dp(32), Gravity.TOP | Gravity.END);
                cp.topMargin = UI.dp(4);
                cp.rightMargin = UI.dp(40);
                ov.addView(cfg, cp);
            }
            overlay = ov;
            addView(ov, new LayoutParams(-1, -1));
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (editing) return false;
            int m = ev.getActionMasked();
            if (m == MotionEvent.ACTION_DOWN) {
                hasScrollable = hasScrollableChild(this);
                if (hasScrollable && getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            } else if (m == MotionEvent.ACTION_MOVE && hasScrollable && getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            } else if ((m == MotionEvent.ACTION_UP || m == MotionEvent.ACTION_CANCEL) && getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(false);
            }
            return false;
        }

        private boolean hasScrollableChild(View v) {
            if (v instanceof AbsListView || v instanceof ScrollView) return true;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    if (hasScrollableChild(g.getChildAt(i))) return true;
                }
            }
            return false;
        }
    }
}
