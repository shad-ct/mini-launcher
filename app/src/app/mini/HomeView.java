 
package app.mini;

import android.app.ActivityManager;
import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.AlarmClock;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextClock;
import android.widget.TextView;
import java.util.Calendar;
import java.util.Locale;

final class HomeView extends FrameLayout {
    static final int COUNT = 12;
    final MainActivity a;
    final TextView yearT, dayT, monthT, weekT, countT, countNum, countSub, statT, alarmT, noteT, pct, num, homeAsk;
    final TextClock clock, date;
    final Bar yearB, dayB, monthB, weekB, countB;
    final Batt batt;
    final LinearLayout list, clockGroup, battGroup, battInner, yearGroup, dayGroup, monthGroup, weekGroup, countGroup, statGroup, alarmGroup, noteGroup;
    final View hint;
    Cue cue;
    View callV, brv;
    android.widget.ImageView callIc;
    int lastBattLvl = 100;
    boolean lastBattChg;
    ScrollView sv;
    LayoutParams svLp, bp, mp;
    static final int MORE_UP = 16;
    final java.util.ArrayList<android.graphics.Rect> ex = new java.util.ArrayList<>();
    boolean on, arranging, arrangeTop, moveOneApp;
    /** Saved (dxDp, dyDp) offsets & scale (%) for all 12 top-level movable Home widgets (incl. phone icon). */
    final float[][] pos = new float[COUNT][2];
    final int[] scale = new int[COUNT];
    final java.util.HashMap<String, float[]> appPos = new java.util.HashMap<>();
    final java.util.ArrayList<View> freeViews = new java.util.ArrayList<>();
    final java.util.ArrayList<View> freeSpacers = new java.util.ArrayList<>();
    final java.util.ArrayList<String> freeKeys = new java.util.ArrayList<>();
    String selAppKey;
    Snap.Guides guides;
    LayoutParams guidesLp;
    View[] movables;
    int selIdx = 0;
    SeekBar arrangeSeek;
    TextView arrangeVal, arrangeTitle;
    android.widget.ImageView arrangeFlip;
    LinearLayout arrangeExtra;

    final BroadcastReceiver tick = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { progress(); updateExtras(); }
    };
    final BroadcastReceiver bat = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { battery(i); }
    };

    HomeView(MainActivity a) {
        super(a);
        this.a = a;
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setTextDirection(TEXT_DIRECTION_LTR);
        // Never clip moved or scaled Home elements inside a sub-container.
        setClipChildren(false);
        setClipToPadding(false);
        int side = UI.dp(32);
        java.util.Arrays.fill(scale, 100);
        setOnLongClickListener(v -> enterArrangeAt(selIdx));

        // 0: Clock + Date entity (independent from Battery).
        clockGroup = UI.col(a);
        clock = new TextClock(a);
        clock.setTypeface(UI.tf);
        clock.setTextColor(Pal.fg);
        clock.setMinHeight(UI.dp(28));
        clock.setAllCaps(true);
        clock.setGravity(Gravity.CENTER_VERTICAL);
        clock.setFocusable(true);
        UI.clk(clock, (Runnable) new Act(20, a));
        date = new TextClock(a);
        clock.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo n) {
                super.onInitializeAccessibilityNodeInfo(v, n);
                n.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                        android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, S.g(S.cd_clock)));
            }
        });
        date.setTypeface(UI.tf);
        date.setTextColor(Pal.dim);
        clockGroup.addView(clock);
        clockGroup.addView(date);
        addView(clockGroup, topLp(-2, 0));

        // 10: Battery entity (independent, anchored TOP | END).
        battGroup = UI.col(a);
        battGroup.setGravity(Gravity.CENTER_HORIZONTAL);
        battInner = UI.col(a);
        battInner.setGravity(Gravity.CENTER_HORIZONTAL);
        batt = new Batt(a);
        num = UI.tv(a, "", UI.TS_DATE, Pal.dim);
        num.setGravity(Gravity.CENTER_HORIZONTAL);
        pct = UI.tv(a, "", UI.TS_DATE, Pal.dim);
        pct.setGravity(Gravity.CENTER_HORIZONTAL);
        pct.setVisibility(GONE);
        battInner.addView(batt);
        battInner.addView(num);
        battGroup.addView(battInner);
        battGroup.addView(pct);
        LayoutParams bglp = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        addView(battGroup, bglp);

        // 1..2: Year & Day bars (direct children so dragging has zero clipping!).
        yearT = UI.tv(a, "", UI.TS_CAPTION, Pal.fg);
        yearB = new Bar(a);
        yearGroup = barBlock(yearT, yearB, 76);

        dayT = UI.tv(a, "", UI.TS_CAPTION, Pal.fg);
        dayB = new Bar(a);
        dayGroup = barBlock(dayT, dayB, 132);

        // 3: Pinned apps list.
        list = UI.col(a);
        svLp = new LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.START);
        sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.setVerticalFadingEdgeEnabled(false);
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        sv.setSaveEnabled(false);
        sv.setClipChildren(false);
        sv.setClipToPadding(false);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        sv.addView(list);
        addView(sv, svLp);

        // 4..6: Extra progress widgets (Month, Week, Countdown).
        monthT = UI.tv(a, "", UI.TS_CAPTION, Pal.fg);
        monthB = new Bar(a);
        monthGroup = barBlock(monthT, monthB, 188);

        weekT = UI.tv(a, "", UI.TS_CAPTION, Pal.fg);
        weekB = new Bar(a);
        weekGroup = barBlock(weekT, weekB, 244);

        // Rounded square card for Countdown / Days-since tracker.
        countGroup = UI.col(a);
        countGroup.setGravity(Gravity.CENTER);
        countGroup.setMinimumWidth(UI.dp(116));
        countGroup.setMinimumHeight(UI.dp(116));
        countGroup.setPadding(UI.dp(14), UI.dp(12), UI.dp(14), UI.dp(12));
        countGroup.setBackground(UI.box(Pal.surf & 0xD9FFFFFF, Pal.track, 1, 18));
        countT = UI.tv(a, "", 11, Pal.dim);
        countT.setGravity(Gravity.CENTER);
        countT.setSingleLine();
        countT.setEllipsize(android.text.TextUtils.TruncateAt.END);
        countNum = UI.tv(a, "", 28, Pal.fg);
        countNum.setTypeface(UI.tf, android.graphics.Typeface.BOLD);
        countNum.setGravity(Gravity.CENTER);
        countNum.setPadding(0, UI.dp(2), 0, 0);
        countSub = UI.tv(a, "", 11, Pal.dim);
        countSub.setGravity(Gravity.CENTER);
        countSub.setPadding(0, 0, 0, UI.dp(8));
        countB = new Bar(a);
        countGroup.addView(countT, UI.lp(-2, -2));
        countGroup.addView(countNum, UI.lp(-2, -2));
        countGroup.addView(countSub, UI.lp(-2, -2));
        countGroup.addView(countB, UI.lp(UI.dp(84), UI.dp(4)));
        addView(countGroup, topLp(-2, 300));

        // 7..9: Device stats, Next alarm, Pinned note.
        statT = UI.tv(a, "", UI.TS_CAPTION, Pal.dim);
        statGroup = textBlock(statT, 360);

        alarmT = UI.tv(a, "", UI.TS_CAPTION, Pal.fg);
        UI.clk(alarmT, (Runnable) new Act(20, a));
        alarmGroup = textBlock(alarmT, 394);

        noteT = UI.tv(a, "", UI.TS_ROW, Pal.fg);
        noteT.setMaxLines(3);
        noteT.setLineSpacing(0, 1.2f);
        noteGroup = textBlock(noteT, 430);

        homeAsk = UI.tv(a, S.g(S.m_default), UI.TS_CAPTION, Pal.dim);
        homeAsk.setSingleLine();
        homeAsk.setGravity(Gravity.CENTER_VERTICAL);
        homeAsk.setContentDescription(S.g(S.m_default));
        homeAsk.setVisibility(GONE);
        UI.focusRing(homeAsk);
        UI.clk(homeAsk, (Runnable) new Act(12, a));

        LinearLayout h = UI.col(a);
        h.setGravity(Gravity.END);
        cue = new Cue(a, Ic.SWIPE);
        cue.setContentDescription(S.g(S.hint_title));
        h.addView(cue);
        TextView ht = UI.tv(a, S.g(S.hint_title), UI.TS_HINT, Pal.fg);
        ht.setPadding(0, UI.dp(24), 0, UI.dp(4));
        ht.setTypeface(UI.tf, android.graphics.Typeface.BOLD);
        h.addView(ht);
        TextView hs = UI.tv(a, S.g(S.hint_sub), UI.TS_CAPTION, Pal.dim);
        hs.setGravity(Gravity.END);
        ht.setGravity(Gravity.END);
        h.addView(hs);
        hint = h;
        LayoutParams hp = new LayoutParams(UI.dp(190), -2, Gravity.END | Gravity.BOTTOM);
        hp.bottomMargin = UI.dp(342);
        addView(h, hp);
        if (Prefs.b(Prefs.HINT, false)) h.setVisibility(GONE);

        FrameLayout fab = new FrameLayout(a);
        callIc = UI.icon(a, Ic.PHONE, Pal.fg, UI.CALL_BTN);
        fab.addView(callIc, new FrameLayout.LayoutParams(UI.dp(UI.CALL_BTN), UI.dp(UI.CALL_BTN), Gravity.CENTER));
        UI.focusRing(fab);
        UI.tap(fab, fab, 0.5f, 1f);
        fab.setContentDescription(S.g(S.cd_phone));
        UI.clk(fab, v -> {
            try { a.startActivity(new Intent(Intent.ACTION_DIAL)); } catch (Exception ignored) { }
        });
        callV = fab;
        bp = new LayoutParams(UI.dp(48), UI.dp(48), Gravity.END | Gravity.BOTTOM);
        bp.bottomMargin = UI.dp(MORE_UP);
        bp.rightMargin = -UI.dp((UI.ROW_MIN - UI.CALL_BTN) / 2);
        addView(fab, bp);
        brv = fab;

        movables = new View[] {clockGroup, yearGroup, dayGroup, sv, monthGroup, weekGroup, countGroup, statGroup, alarmGroup, noteGroup, battGroup, callV};
        loadLayout();
        for (int i = 0; i < movables.length; i++) {
            if (i == 3) continue; // Home apps items keep long-press for app menu
            final int idx = i;
            movables[i].setOnLongClickListener(v -> enterArrangeAt(idx));
        }
        clock.setOnLongClickListener(v -> enterArrangeAt(0));
        alarmT.setOnLongClickListener(v -> enterArrangeAt(8));

        FrameLayout more = new FrameLayout(a);
        more.addView(UI.icon(a, R.drawable.ic_more, Pal.fg, UI.ICON), new FrameLayout.LayoutParams(UI.dp(UI.ICON), UI.dp(UI.ICON), Gravity.CENTER));
        UI.iconPress(more);
        more.setContentDescription(S.g(S.act_more));
        UI.clk(more, (Runnable) new Act(27, a));
        mp = new LayoutParams(UI.dp(48), UI.dp(48), Gravity.START | Gravity.BOTTOM);
        mp.bottomMargin = UI.dp(MORE_UP);
        mp.leftMargin = -UI.dp((UI.ROW_MIN - UI.ICON) / 2);
        addView(more, mp);

        LayoutParams hl = new LayoutParams(-2, UI.dp(UI.ROW_MIN), Gravity.BOTTOM | Gravity.START);
        hl.bottomMargin = UI.dp(MORE_UP);
        hl.leftMargin = UI.dp(UI.ROW_MIN + UI.SP_2);
        addView(homeAsk, hl);

        guides = new Snap.Guides(a);
        guidesLp = new LayoutParams(-1, -1);
        addView(guides, guidesLp);

        setPadding(side, 0, side, 0);
        setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo i) {
                super.onInitializeAccessibilityNodeInfo(v, i);
                int[] n = {S.menu_apps, S.menu_shade, S.menu_lock, S.set_hidden, S.menu_settings};
                for (int k = 0; k < n.length; k++)
                    i.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(0x7f0000 + k, S.g(n[k])));
            }
            @Override public boolean performAccessibilityAction(View v, int act, android.os.Bundle b) {
                switch (act - 0x7f0000) {
                    case 0: a.pager.set(true, true); return true;
                    case 1: Sys.shade(a, false); return true;
                    case 2: Sys.lock(a, false); return true;
                    case 3: new Act(5, a).run(); return true;
                    case 4: a.push(new SettingsScreen(a)); return true;
                }
                return super.performAccessibilityAction(v, act, b);
            }
        });
        ins();
        applyPrefs();
    }

    private LayoutParams topLp(int w, int topDp) {
        LayoutParams lp = new LayoutParams(w, -2, Gravity.TOP | Gravity.START);
        lp.topMargin = UI.dp(topDp);
        return lp;
    }

    private LinearLayout barBlock(TextView lbl, Bar bar, int topDp) {
        LinearLayout g = UI.col(a);
        lbl.setPadding(0, 0, 0, UI.dp(6));
        g.addView(lbl);
        g.addView(bar, UI.lp(a.getResources().getDimensionPixelSize(R.dimen.bar_w), a.getResources().getDimensionPixelSize(R.dimen.bar_h)));
        addView(g, topLp(-2, topDp));
        return g;
    }

    private LinearLayout textBlock(TextView tv, int topDp) {
        LinearLayout g = UI.col(a);
        g.setPadding(UI.dp(2), UI.dp(2), UI.dp(2), UI.dp(2));
        g.addView(tv);
        addView(g, topLp(-2, topDp));
        return g;
    }

    private void loadLayout() {
        String raw = Prefs.s(Prefs.H_POS);
        if (raw != null && !raw.isEmpty()) {
            String[] parts = raw.split(";");
            for (int i = 0; i < Math.min(COUNT, parts.length); i++) {
                String[] xy = parts[i].split(",");
                if (xy.length != 2) continue;
                try { pos[i][0] = Float.parseFloat(xy[0]); pos[i][1] = Float.parseFloat(xy[1]); } catch (Exception ignored) { }
            }
        }
        String sc = Prefs.s(Prefs.H_SCALE);
        if (sc != null && !sc.isEmpty()) {
            String[] parts = sc.split(";");
            for (int i = 0; i < Math.min(COUNT, parts.length); i++) {
                try { scale[i] = Math.max(50, Math.min(220, Integer.parseInt(parts[i]))); } catch (Exception ignored) { }
            }
        }
        appPos.clear();
        String ap = Prefs.s(Prefs.H_APP_POS);
        if (ap != null && !ap.isEmpty()) {
            for (String ent : ap.split(";")) {
                int eq = ent.lastIndexOf('=');
                if (eq <= 0) continue;
                String[] xy = ent.substring(eq + 1).split(",");
                if (xy.length != 2) continue;
                try {
                    appPos.put(ent.substring(0, eq), new float[] {Float.parseFloat(xy[0]), Float.parseFloat(xy[1])});
                } catch (Exception ignored) { }
            }
        }
    }

    private boolean hasAppPos() {
        for (float[] xy : appPos.values()) {
            if (Math.abs(xy[0]) > 0.5f || Math.abs(xy[1]) > 0.5f) return true;
        }
        return false;
    }

    private boolean useFreeApps() {
        return moveOneApp || hasAppPos();
    }

    private void saveAppPos() {
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, float[]> en : appPos.entrySet()) {
            float[] xy = en.getValue();
            if (Math.abs(xy[0]) <= 0.5f && Math.abs(xy[1]) <= 0.5f) continue;
            if (sb.length() > 0) sb.append(';');
            sb.append(en.getKey()).append('=').append(Math.round(xy[0])).append(',').append(Math.round(xy[1]));
        }
        Prefs.put(Prefs.H_APP_POS, sb.length() == 0 ? null : sb.toString());
    }

    private void savePos() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < COUNT; i++) {
            if (i > 0) sb.append(';');
            sb.append(Math.round(pos[i][0])).append(',').append(Math.round(pos[i][1]));
        }
        Prefs.put(Prefs.H_POS, sb.toString());
    }

    private void saveScale() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < COUNT; i++) {
            if (i > 0) sb.append(';');
            sb.append(scale[i]);
        }
        Prefs.put(Prefs.H_SCALE, sb.toString());
    }

    private boolean enterArrangeAt(int idx) {
        if (arranging) return false;
        selIdx = Math.max(0, Math.min(COUNT - 1, idx));
        UI.tick(this);
        setArranging(true);
        return true;
    }

    private void applyPosAndScale() {
        for (int i = 0; i < movables.length; i++) {
            View v = movables[i];
            float f = scale[i] / 100f;
            v.setPivotX(i == 10 || i == 11 ? v.getWidth() : 0f);
            v.setPivotY(i == 11 ? v.getHeight() : 0f);
            v.setScaleX(f);
            v.setScaleY(f);
            v.setTranslationX(UI.dp(pos[i][0]));
            v.setTranslationY(UI.dp(pos[i][1]));
        }
        placeFreeApps();
    }

    private void placeFreeApps() {
        if (freeViews.isEmpty()) return;
        int[] hm = new int[2], spLoc = new int[2];
        getLocationOnScreen(hm);
        float f = scale[3] / 100f;
        for (int i = 0; i < freeViews.size(); i++) {
            View v = freeViews.get(i);
            View sp = freeSpacers.get(i);
            sp.getLocationOnScreen(spLoc);
            float[] off = appPos.get(freeKeys.get(i));
            v.setPivotX(0f);
            v.setPivotY(0f);
            v.setScaleX(f);
            v.setScaleY(f);
            v.setX((spLoc[0] - hm[0]) + (off != null ? UI.dp(off[0]) : 0));
            v.setY((spLoc[1] - hm[1]) + (off != null ? UI.dp(off[1]) : 0));
        }
    }

    void resetSelected() {
        if (selIdx == 3 && moveOneApp && selAppKey != null) {
            appPos.remove(selAppKey);
            saveAppPos();
            if (!hasAppPos()) moveOneApp = true;
            placeFreeApps();
            paintArrangeBorders();
            return;
        }
        pos[selIdx][0] = 0;
        pos[selIdx][1] = 0;
        scale[selIdx] = 100;
        savePos();
        saveScale();
        if (selIdx == 3 && !moveOneApp) {
            appPos.clear();
            selAppKey = null;
            Prefs.put(Prefs.H_APP_POS, (String) null);
            rebuildList();
        }
        applyPosAndScale();
        syncArrangeSlider();
    }

    void resetAppsOnly() {
        appPos.clear();
        selAppKey = null;
        moveOneApp = false;
        pos[3][0] = 0;
        pos[3][1] = 0;
        scale[3] = 100;
        savePos();
        saveScale();
        Prefs.put(Prefs.H_APP_POS, (String) null);
        applyPosAndScale();
        rebuildList();
        syncArrangeSlider();
    }

    void resetPos() {
        for (int i = 0; i < COUNT; i++) { pos[i][0] = 0; pos[i][1] = 0; scale[i] = 100; }
        appPos.clear();
        selAppKey = null;
        moveOneApp = false;
        Prefs.put(Prefs.H_POS, (String) null);
        Prefs.put(Prefs.H_SCALE, (String) null);
        Prefs.put(Prefs.H_APP_POS, (String) null);
        applyPosAndScale();
        rebuildList();
        syncArrangeSlider();
    }

    private void openResetMenu() {
        String itemName = selIdx == 3 && moveOneApp && selAppKey != null ? selAppLabel(selAppKey) : selName(selIdx);
        java.util.ArrayList<Integer> ic = new java.util.ArrayList<>();
        java.util.ArrayList<CharSequence> lb = new java.util.ArrayList<>();
        java.util.ArrayList<Runnable> ac = new java.util.ArrayList<>();
        ic.add(Ic.RESET); lb.add(S.g(S.reset_item, itemName)); ac.add(this::resetSelected);
        if (selIdx == 3 && (hasAppPos() || moveOneApp)) {
            ic.add(Ic.APPS); lb.add(S.g(S.reset_apps)); ac.add(this::resetAppsOnly);
        }
        ic.add(Ic.TRASH); lb.add(S.g(S.reset_all)); ac.add(this::resetPos);
        int[] ics = new int[ic.size()];
        for (int i = 0; i < ic.size(); i++) ics[i] = ic.get(i);
        BottomSheet.listIcons(a, S.g(S.reset), ics, lb.toArray(new CharSequence[0]), ac.toArray(new Runnable[0]));
    }

    private String selAppLabel(String key) {
        for (App x : Apps.visible(a)) if (x.key.equals(key)) return x.label;
        return S.g(S.set_home);
    }

    private void syncArrangeSlider() {
        if (arrangeSeek == null) return;
        int pctVal = scale[selIdx];
        arrangeSeek.setProgress((pctVal - 50) / 5);
        if (arrangeVal != null) arrangeVal.setText(pctVal + "%");
        if (arrangeTitle != null) arrangeTitle.setText(selName(selIdx));
        rebuildArrangeExtra();
        positionArrangeBar(true);
    }

    private String selName(int idx) {
        switch (idx) {
            case 0: return S.g(S.h_time);
            case 1: return S.g(S.h_year);
            case 2: return S.g(S.h_day);
            case 3: return S.g(S.set_home);
            case 4: return S.g(S.h_month);
            case 5: return S.g(S.h_week);
            case 6: return S.g(S.h_count);
            case 7: return S.g(S.h_stat);
            case 8: return S.g(S.h_alarm);
            case 9: return S.g(S.h_note);
            case 10: return S.g(S.h_batt);
            case 11: return S.g(S.cd_phone);
            default: return S.g(S.h_arrange);
        }
    }

    private void positionArrangeBar(boolean auto) {
        if (arrangeBar == null) return;
        if (auto) {
            View v = movables[selIdx];
            int sh = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
            if (selIdx == 11) {
                arrangeTop = true;
            } else if (v.getHeight() > 0) {
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                float cy = loc[1] + v.getHeight() * v.getScaleY() / 2f;
                arrangeTop = cy > sh * 0.55f;
            } else {
                arrangeTop = false;
            }
        }
        LayoutParams ap = (LayoutParams) arrangeBar.getLayoutParams();
        if (ap == null) return;
        int wantGrav = arrangeTop ? Gravity.TOP : Gravity.BOTTOM;
        if (ap.gravity != wantGrav) {
            ap.gravity = wantGrav;
            ap.topMargin = arrangeTop ? UI.dp(8) : 0;
            ap.bottomMargin = arrangeTop ? 0 : UI.dp(20);
            arrangeBar.setLayoutParams(ap);
        }
        if (arrangeFlip != null) arrangeFlip.setRotation(arrangeTop ? 0f : 180f);
        arrangeBar.bringToFront();
    }

    interface IntCb { void on(int v); }

    private void chipGroup(LinearLayout parent, int title, int[] labels, int sel, IntCb onPick) {
        if (title != 0) {
            TextView hdr = UI.tv(a, S.g(title), UI.TS_CAPTION, Pal.dim);
            hdr.setPadding(0, UI.dp(6), 0, UI.dp(4));
            parent.addView(hdr);
        }
        final TextView[] chips = new TextView[labels.length];
        LinearLayout row = UI.row(a);
        LinearLayout row2 = null;
        int firstMax = labels.length > 3 ? 3 : labels.length;
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView c = UI.tv(a, S.g(labels[i]), UI.TS_CAPTION, i == sel ? Pal.bg : Pal.fg);
            c.setGravity(Gravity.CENTER);
            c.setSingleLine();
            c.setEllipsize(android.text.TextUtils.TruncateAt.END);
            c.setMinHeight(UI.dp(34));
            c.setPadding(UI.dp(6), UI.dp(5), UI.dp(6), UI.dp(5));
            c.setBackground(UI.round(i == sel ? Pal.fg : Pal.track, UI.R_CELL));
            UI.clk(c, v -> {
                for (int j = 0; j < chips.length; j++) {
                    boolean on = j == idx;
                    chips[j].setTextColor(on ? Pal.bg : Pal.fg);
                    chips[j].setBackground(UI.round(on ? Pal.fg : Pal.track, UI.R_CELL));
                }
                onPick.on(idx);
            });
            chips[i] = c;
            LinearLayout target = row;
            if (i >= firstMax) {
                if (row2 == null) {
                    row2 = UI.row(a);
                    LinearLayout.LayoutParams r2p = UI.lp(-1, -2);
                    r2p.topMargin = UI.dp(5);
                    parent.addView(row);
                    parent.addView(row2, r2p);
                }
                target = row2;
            }
            LinearLayout.LayoutParams lp = UI.lp(0, -2);
            lp.weight = 1;
            if (target.getChildCount() > 0) lp.setMarginStart(UI.dp(5));
            target.addView(c, lp);
        }
        if (row2 == null) parent.addView(row);
    }

    private void miniSlider(LinearLayout parent, int title, String key, int min, int max, int step, int def, String unit) {
        int cur = Math.max(min, Math.min(max, Prefs.i(key, def)));
        LinearLayout h = UI.row(a);
        h.setPadding(0, UI.dp(6), 0, 0);
        h.addView(UI.tv(a, S.g(title), UI.TS_CAPTION, Pal.dim), UI.lpw());
        TextView val = UI.tv(a, cur + unit, UI.TS_CAPTION, Pal.dim);
        h.addView(val);
        parent.addView(h);
        SeekBar sb = new SeekBar(a);
        sb.setMax((max - min) / step);
        sb.setProgress((cur - min) / step);
        sb.setMinimumHeight(UI.dp(36));
        sb.setPadding(0, 0, 0, 0);
        sb.setProgressTintList(ColorStateList.valueOf(Pal.fg));
        sb.setThumbTintList(ColorStateList.valueOf(Pal.fg));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(Pal.track));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                int v = min + p * step;
                val.setText(v + unit);
                if (u) { Prefs.put(key, v); applyPrefs(); paintArrangeBorders(); }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        parent.addView(sb, UI.lp(-1, -2));
    }

    private void rebuildArrangeExtra() {
        if (arrangeExtra == null) return;
        arrangeExtra.removeAllViews();
        if (selIdx == 0) {
            chipGroup(arrangeExtra, S.clock_style, new int[] {S.clock_s0, S.clock_s1, S.clock_s2, S.clock_s3},
                    Prefs.i(Prefs.CLOCK_STYLE, 0), v -> { Prefs.put(Prefs.CLOCK_STYLE, v); applyPrefs(); paintArrangeBorders(); });
        } else if (selIdx == 10) {
            chipGroup(arrangeExtra, S.batt_style, new int[] {S.batt_s0, S.batt_s1, S.batt_s2, S.batt_s3, S.batt_s4},
                    Prefs.i(Prefs.BATT_STYLE, 0), v -> { Prefs.put(Prefs.BATT_STYLE, v); applyPrefs(); paintArrangeBorders(); });
        } else if (selIdx == 1 || selIdx == 2 || selIdx == 4 || selIdx == 5) {
            chipGroup(arrangeExtra, S.bar_style, new int[] {S.bar_s0, S.bar_s1, S.bar_s2, S.bar_s3, S.bar_s4},
                    Prefs.i(Prefs.BAR_STYLE, 0), v -> { Prefs.put(Prefs.BAR_STYLE, v); applyPrefs(); paintArrangeBorders(); });
            miniSlider(arrangeExtra, S.h_bar_h, Prefs.BAR_H, 2, 24, 2, 6, " dp");
            miniSlider(arrangeExtra, S.h_bar_w, Prefs.BAR_W, 80, 340, 10, 140, " dp");
        } else if (selIdx == 3) {
            chipGroup(arrangeExtra, S.h_style, new int[] {S.h_style_0, S.h_style_1, S.h_style_2},
                    Prefs.i(Prefs.H_STYLE, 0), v -> { Prefs.put(Prefs.H_STYLE, v); Apps.resetIcons(); rebuildList(); rebuildArrangeExtra(); });
            LinearLayout mvRow = UI.row(a);
            mvRow.setPadding(0, UI.dp(6), 0, 0);
            TextView grpBtn = UI.tv(a, S.g(S.h_move_group), UI.TS_CAPTION, !moveOneApp ? Pal.bg : Pal.fg);
            TextView oneBtn = UI.tv(a, S.g(S.h_move_one), UI.TS_CAPTION, moveOneApp ? Pal.bg : Pal.fg);
            for (TextView bt : new TextView[] {grpBtn, oneBtn}) {
                bt.setGravity(Gravity.CENTER);
                bt.setMinHeight(UI.dp(34));
                bt.setPadding(UI.dp(8), UI.dp(5), UI.dp(8), UI.dp(5));
            }
            grpBtn.setBackground(UI.round(!moveOneApp ? Pal.fg : Pal.track, UI.R_CELL));
            oneBtn.setBackground(UI.round(moveOneApp ? Pal.fg : Pal.track, UI.R_CELL));
            UI.clk(grpBtn, v -> {
                moveOneApp = false;
                grpBtn.setTextColor(Pal.bg); grpBtn.setBackground(UI.round(Pal.fg, UI.R_CELL));
                oneBtn.setTextColor(Pal.fg); oneBtn.setBackground(UI.round(Pal.track, UI.R_CELL));
                rebuildList();
            });
            UI.clk(oneBtn, v -> {
                moveOneApp = true;
                if (selAppKey == null && !freeKeys.isEmpty()) selAppKey = freeKeys.get(0);
                oneBtn.setTextColor(Pal.bg); oneBtn.setBackground(UI.round(Pal.fg, UI.R_CELL));
                grpBtn.setTextColor(Pal.fg); grpBtn.setBackground(UI.round(Pal.track, UI.R_CELL));
                rebuildList();
                if (selAppKey == null && !freeKeys.isEmpty()) selAppKey = freeKeys.get(0);
                paintArrangeBorders();
            });
            LinearLayout.LayoutParams mp1 = UI.lp(0, -2); mp1.weight = 1;
            LinearLayout.LayoutParams mp2 = UI.lp(0, -2); mp2.weight = 1; mp2.setMarginStart(UI.dp(6));
            mvRow.addView(grpBtn, mp1);
            mvRow.addView(oneBtn, mp2);
            arrangeExtra.addView(mvRow);

            if (Prefs.i(Prefs.H_STYLE, 0) == 1) {
                LinearLayout dirRow = UI.row(a);
                dirRow.setPadding(0, UI.dp(6), 0, 0);
                boolean vert = Prefs.b(Prefs.H_APP_VERT, false);
                TextView hBtn = UI.tv(a, S.g(S.h_dir_h), UI.TS_CAPTION, !vert ? Pal.bg : Pal.fg);
                TextView vBtn = UI.tv(a, S.g(S.h_dir_v), UI.TS_CAPTION, vert ? Pal.bg : Pal.fg);
                for (TextView bt : new TextView[] {hBtn, vBtn}) {
                    bt.setGravity(Gravity.CENTER);
                    bt.setMinHeight(UI.dp(34));
                    bt.setPadding(UI.dp(8), UI.dp(5), UI.dp(8), UI.dp(5));
                }
                hBtn.setBackground(UI.round(!vert ? Pal.fg : Pal.track, UI.R_CELL));
                vBtn.setBackground(UI.round(vert ? Pal.fg : Pal.track, UI.R_CELL));
                UI.clk(hBtn, v -> {
                    Prefs.put(Prefs.H_APP_VERT, false);
                    hBtn.setTextColor(Pal.bg); hBtn.setBackground(UI.round(Pal.fg, UI.R_CELL));
                    vBtn.setTextColor(Pal.fg); vBtn.setBackground(UI.round(Pal.track, UI.R_CELL));
                    rebuildList();
                });
                UI.clk(vBtn, v -> {
                    Prefs.put(Prefs.H_APP_VERT, true);
                    vBtn.setTextColor(Pal.bg); vBtn.setBackground(UI.round(Pal.fg, UI.R_CELL));
                    hBtn.setTextColor(Pal.fg); hBtn.setBackground(UI.round(Pal.track, UI.R_CELL));
                    rebuildList();
                });
                LinearLayout.LayoutParams dp1 = UI.lp(0, -2); dp1.weight = 1;
                LinearLayout.LayoutParams dp2 = UI.lp(0, -2); dp2.weight = 1; dp2.setMarginStart(UI.dp(6));
                dirRow.addView(hBtn, dp1);
                dirRow.addView(vBtn, dp2);
                arrangeExtra.addView(dirRow);
            }

            LinearLayout opts = UI.row(a);
            opts.setPadding(0, UI.dp(6), 0, 0);
            boolean cardOn = Prefs.b(Prefs.H_APP_CARD, false);
            TextView cardChip = UI.tv(a, S.g(S.h_app_card), UI.TS_CAPTION, cardOn ? Pal.bg : Pal.fg);
            cardChip.setGravity(Gravity.CENTER);
            cardChip.setMinHeight(UI.dp(36));
            cardChip.setPadding(UI.dp(12), UI.dp(6), UI.dp(12), UI.dp(6));
            cardChip.setBackground(UI.round(cardOn ? Pal.fg : Pal.track, UI.R_CELL));
            UI.clk(cardChip, v -> {
                boolean next = !Prefs.b(Prefs.H_APP_CARD, false);
                Prefs.put(Prefs.H_APP_CARD, next);
                cardChip.setTextColor(next ? Pal.bg : Pal.fg);
                cardChip.setBackground(UI.round(next ? Pal.fg : Pal.track, UI.R_CELL));
                rebuildList();
            });
            LinearLayout.LayoutParams ccp = UI.lp(0, -2);
            ccp.weight = 1;
            opts.addView(cardChip, ccp);
            TextView pick = UI.tv(a, S.g(S.add_more), UI.TS_CAPTION, Pal.fg);
            pick.setGravity(Gravity.CENTER);
            pick.setMinHeight(UI.dp(36));
            pick.setPadding(UI.dp(12), UI.dp(6), UI.dp(12), UI.dp(6));
            pick.setBackground(UI.round(Pal.track, UI.R_CELL));
            UI.clk(pick, v -> a.push(new ManageScreen(a, ManageScreen.HOME)));
            LinearLayout.LayoutParams pp = UI.lp(0, -2);
            pp.weight = 1;
            pp.setMarginStart(UI.dp(6));
            opts.addView(pick, pp);
            arrangeExtra.addView(opts);
        } else if (selIdx == 6) {
            TextView ed = UI.btn(a, S.g(S.h_edit_item), false);
            UI.clk(ed, v -> SettingsScreen.editCountdown(a));
            LinearLayout.LayoutParams ep = UI.lp(-1, -2);
            ep.topMargin = UI.dp(6);
            arrangeExtra.addView(ed, ep);
        } else if (selIdx == 9) {
            TextView ed = UI.btn(a, S.g(S.h_edit_item), false);
            UI.clk(ed, v -> SettingsScreen.editNote(a));
            LinearLayout.LayoutParams ep = UI.lp(-1, -2);
            ep.topMargin = UI.dp(6);
            arrangeExtra.addView(ed, ep);
        } else if (selIdx == 11) {
            chipGroup(arrangeExtra, S.call_style, new int[] {S.call_s0, S.call_s1, S.call_s2, S.call_s3},
                    Prefs.i(Prefs.CALL_STYLE, 0), v -> { Prefs.put(Prefs.CALL_STYLE, v); applyStyles(); paintArrangeBorders(); });
        }
    }

    private void paintArrangeBorders() {
        for (int i = 0; i < movables.length; i++) {
            View v = movables[i];
            if (!arranging || (i == 3 && moveOneApp && !freeViews.isEmpty())) {
                paintDefaultCard(v);
                continue;
            }
            if (i == 3 && useFreeApps() && !moveOneApp) {
                v.setBackground(null);
                continue;
            }
            GradientDrawable g = new GradientDrawable();
            boolean sel = i == selIdx;
            g.setColor(sel ? (Pal.dark ? 0x26FFFFFF : 0x1A000000) : (Pal.dark ? 0x10FFFFFF : 0x0A000000));
            if (sel) g.setStroke(UI.dp(2), Pal.fg);
            else g.setStroke(UI.dp(1), Pal.dim, UI.dp(5), UI.dp(4));
            g.setCornerRadius(UI.dp(8));
            v.setBackground(g);
        }
        boolean card = Prefs.b(Prefs.H_APP_CARD, false);
        int style = Prefs.i(Prefs.H_STYLE, 0);
        for (int i = 0; i < freeViews.size(); i++) {
            View fv = freeViews.get(i);
            if (!arranging) {
                if (card) fv.setBackground(UI.box(Pal.surf & 0xD9FFFFFF, Pal.track, 1, 14));
                else fv.setBackground(null);
                continue;
            }
            boolean sel = moveOneApp && freeKeys.get(i).equals(selAppKey)
                    || (!moveOneApp && selIdx == 3);
            GradientDrawable g = new GradientDrawable();
            g.setColor(sel ? (Pal.dark ? 0x26FFFFFF : 0x1A000000) : (Pal.dark ? 0x10FFFFFF : 0x0A000000));
            if (sel) g.setStroke(UI.dp(2), Pal.fg);
            else g.setStroke(UI.dp(1), Pal.dim, UI.dp(5), UI.dp(4));
            g.setCornerRadius(UI.dp(card || style == 1 ? 14 : 8));
            fv.setBackground(g);
        }
    }

    /** Creates the Size slider view placed inside the live Arrange card. */
    LinearLayout buildArrangeControls() {
        LinearLayout r = UI.col(a);
        r.setPadding(0, UI.dp(8), 0, UI.dp(2));
        LinearLayout h = UI.row(a);
        h.addView(UI.tv(a, S.g(S.h_size), UI.TS_ROW, Pal.fg), UI.lpw());
        arrangeVal = UI.tv(a, scale[selIdx] + "%", UI.TS_ROW, Pal.dim);
        h.addView(arrangeVal);
        r.addView(h);
        arrangeSeek = new SeekBar(a);
        arrangeSeek.setMax(34); // 50%..220% in steps of 5
        arrangeSeek.setProgress((scale[selIdx] - 50) / 5);
        arrangeSeek.setMinimumHeight(UI.dp(UI.ICON_TOUCH));
        arrangeSeek.setPadding(0, 0, 0, 0);
        arrangeSeek.setProgressTintList(ColorStateList.valueOf(Pal.fg));
        arrangeSeek.setThumbTintList(ColorStateList.valueOf(Pal.fg));
        arrangeSeek.setProgressBackgroundTintList(ColorStateList.valueOf(Pal.track));
        arrangeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                int v = 50 + p * 5;
                if (arrangeVal != null) arrangeVal.setText(v + "%");
                if (u) { scale[selIdx] = v; applyPosAndScale(); }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { saveScale(); }
        });
        r.addView(arrangeSeek, UI.lp(-1, -2));
        TextView tip = UI.tv(a, S.g(S.h_arrange_tip), UI.TS_CAPTION, Pal.dim);
        tip.setPadding(0, UI.dp(2), 0, 0);
        r.addView(tip);
        return r;
    }

    private View arrangeBar;
    private View dragTarget;
    private int dragIdx = -1, dragFreeIdx = -1;
    private float drx, dry, dpx, dpy, startL, startT, dragW, dragH;
    private final java.util.ArrayList<Float> snapX = new java.util.ArrayList<>(), snapY = new java.util.ArrayList<>();

    void setArranging(boolean on) {
        arranging = on;
        if (on && a.pager != null && a.pager.page == 0) a.pager.go(0, false);
        if (!on) {
            guides.clear();
            moveOneApp = false;
            rebuildList();
        }
        paintArrangeBorders();
        if (on) {
            if (arrangeBar == null) {
                LinearLayout b = UI.col(a);
                b.setBackground(UI.box(Pal.surf & 0xEBFFFFFF, Pal.track, 1, UI.R_SHEET));
                b.setPadding(UI.dp(14), UI.dp(10), UI.dp(14), UI.dp(10));
                LinearLayout topRow = UI.row(a);
                arrangeTitle = UI.tv(a, selName(selIdx), UI.TS_OPTION, Pal.fg);
                arrangeTitle.setTypeface(UI.tf, android.graphics.Typeface.BOLD);
                arrangeTitle.setSingleLine();
                arrangeTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
                topRow.addView(arrangeTitle, UI.lpw());
                FrameLayout flipHit = new FrameLayout(a);
                flipHit.setBackground(UI.round(Pal.track, UI.R_BTN));
                arrangeFlip = UI.icon(a, Ic.DOWN, Pal.fg, 20);
                arrangeFlip.setRotation(arrangeTop ? 0f : 180f);
                flipHit.addView(arrangeFlip, new LayoutParams(UI.dp(20), UI.dp(20), Gravity.CENTER));
                flipHit.setContentDescription(S.g(S.h_bar_top));
                UI.clk(flipHit, v -> { arrangeTop = !arrangeTop; positionArrangeBar(false); });
                LinearLayout.LayoutParams fp = UI.lp(UI.dp(40), UI.dp(40));
                fp.setMarginEnd(UI.dp(6));
                topRow.addView(flipHit, fp);
                FrameLayout rstHit = new FrameLayout(a);
                rstHit.setBackground(UI.round(Pal.track, UI.R_BTN));
                rstHit.addView(UI.icon(a, Ic.RESET, Pal.fg, 19), new LayoutParams(UI.dp(19), UI.dp(19), Gravity.CENTER));
                rstHit.setContentDescription(S.g(S.reset));
                UI.clk(rstHit, v -> openResetMenu());
                LinearLayout.LayoutParams rp = UI.lp(UI.dp(40), UI.dp(40));
                rp.setMarginEnd(UI.dp(6));
                topRow.addView(rstHit, rp);
                TextView done = UI.btn(a, S.g(S.done), true);
                done.setPadding(UI.dp(14), UI.dp(6), UI.dp(14), UI.dp(6));
                UI.clk(done, v -> setArranging(false));
                topRow.addView(done, UI.lp(-2, -2));
                b.addView(topRow);
                arrangeExtra = UI.col(a);
                b.addView(arrangeExtra);
                b.addView(buildArrangeControls());
                b.setClickable(true);
                arrangeBar = b;
                LayoutParams ap = new LayoutParams(-1, -2, Gravity.BOTTOM);
                ap.leftMargin = -UI.dp(16);
                ap.rightMargin = -UI.dp(16);
                ap.bottomMargin = UI.dp(20);
                addView(arrangeBar, ap);
            }
            rebuildArrangeExtra();
            positionArrangeBar(true);
        } else {
            if (arrangeBar != null && arrangeBar.getParent() != null) { removeView(arrangeBar); arrangeBar = null; }
            arrangeExtra = null;
            arrangeTitle = null;
            arrangeFlip = null;
            arrangeTop = false;
            dragTarget = null;
            dragIdx = -1;
            dragFreeIdx = -1;
        }
        edges();
    }

    private void collectSnapTargets(View skip, int skipMovable) {
        snapX.clear();
        snapY.clear();
        int gw = guides.getWidth() > 0 ? guides.getWidth() : getWidth();
        int gh = guides.getHeight() > 0 ? guides.getHeight() : getHeight();
        snapX.add((float) getPaddingLeft());
        snapX.add(gw / 2f);
        snapX.add((float) (gw - getPaddingRight()));
        snapY.add((float) getPaddingTop());
        snapY.add(gh / 2f);
        snapY.add((float) (gh - getPaddingBottom()));
        int[] gl = new int[2], loc = new int[2];
        guides.getLocationOnScreen(gl);
        for (int i = 0; i < movables.length; i++) {
            if (i == skipMovable) continue;
            if (i == 3 && useFreeApps()) continue;
            View v = movables[i];
            if (v == skip || v.getVisibility() != VISIBLE || v.getWidth() <= 0) continue;
            v.getLocationOnScreen(loc);
            float l = loc[0] - gl[0], t = loc[1] - gl[1];
            Snap.addRect(snapX, snapY, l, t, l + v.getWidth() * v.getScaleX(), t + v.getHeight() * v.getScaleY());
        }
        for (int i = 0; i < freeViews.size(); i++) {
            View fv = freeViews.get(i);
            if (fv == skip || skipMovable == 3 || fv.getWidth() <= 0) continue;
            fv.getLocationOnScreen(loc);
            float l = loc[0] - gl[0], t = loc[1] - gl[1];
            Snap.addRect(snapX, snapY, l, t, l + fv.getWidth() * fv.getScaleX(), t + fv.getHeight() * fv.getScaleY());
        }
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        if (!arranging) return super.dispatchTouchEvent(ev);
        if (arrangeBar != null && arrangeBar.getParent() != null && dragTarget == null && dragFreeIdx < 0) {
            int[] loc = new int[2];
            arrangeBar.getLocationOnScreen(loc);
            if (ev.getRawY() >= loc[1] && ev.getRawY() <= loc[1] + arrangeBar.getHeight()) {
                return super.dispatchTouchEvent(ev);
            }
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                dragTarget = null;
                dragIdx = -1;
                dragFreeIdx = -1;
                float rx = ev.getRawX(), ry = ev.getRawY();
                int[] gl = new int[2];
                guides.getLocationOnScreen(gl);
                if (useFreeApps()) {
                    for (int i = freeViews.size() - 1; i >= 0; i--) {
                        View fv = freeViews.get(i);
                        int[] loc = new int[2];
                        fv.getLocationOnScreen(loc);
                        float w = fv.getWidth() * fv.getScaleX(), h = fv.getHeight() * fv.getScaleY();
                        if (rx >= loc[0] && rx <= loc[0] + w && ry >= loc[1] && ry <= loc[1] + h) {
                            drx = rx; dry = ry;
                            startL = loc[0] - gl[0]; startT = loc[1] - gl[1];
                            dragW = w; dragH = h;
                            if (moveOneApp) {
                                dragFreeIdx = i;
                                selIdx = 3;
                                selAppKey = freeKeys.get(i);
                                float[] cur = appPos.get(selAppKey);
                                dpx = cur != null ? cur[0] : 0f;
                                dpy = cur != null ? cur[1] : 0f;
                                collectSnapTargets(fv, -1);
                                fv.bringToFront();
                            } else {
                                dragTarget = sv;
                                dragIdx = 3;
                                selIdx = 3;
                                dpx = pos[3][0]; dpy = pos[3][1];
                                collectSnapTargets(null, 3);
                                for (View f : freeViews) f.bringToFront();
                            }
                            paintArrangeBorders();
                            syncArrangeSlider();
                            guides.bringToFront();
                            if (arrangeBar != null) arrangeBar.bringToFront();
                            return true;
                        }
                    }
                }
                for (int i = movables.length - 1; i >= 0; i--) {
                    if (i == 3 && useFreeApps()) continue;
                    View v = movables[i];
                    if (v.getVisibility() != VISIBLE) continue;
                    int[] loc = new int[2];
                    v.getLocationOnScreen(loc);
                    float w = v.getWidth() * v.getScaleX(), h = v.getHeight() * v.getScaleY();
                    if (rx >= loc[0] && rx <= loc[0] + w && ry >= loc[1] && ry <= loc[1] + h) {
                        dragTarget = v;
                        dragIdx = i;
                        selIdx = i;
                        drx = rx; dry = ry;
                        startL = loc[0] - gl[0]; startT = loc[1] - gl[1];
                        dragW = w; dragH = h;
                        dpx = pos[i][0]; dpy = pos[i][1];
                        collectSnapTargets(v, i);
                        paintArrangeBorders();
                        syncArrangeSlider();
                        v.bringToFront();
                        guides.bringToFront();
                        if (arrangeBar != null) arrangeBar.bringToFront();
                        return true;
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE:
                if (dragFreeIdx >= 0 || (dragTarget != null && dragIdx >= 0)) {
                    float ddxPx = ev.getRawX() - drx;
                    float ddyPx = ev.getRawY() - dry;
                    float th = UI.dp(7);
                    float[] sx = Snap.snapSpan(startL + ddxPx, dragW, snapX, th);
                    float[] sy = Snap.snapSpan(startT + ddyPx, dragH, snapY, th);
                    guides.update(sx[1], sy[1]);
                    float dx = (ddxPx + sx[0]) / UI.dens;
                    float dy = (ddyPx + sy[0]) / UI.dens;
                    if (dragFreeIdx >= 0 && selAppKey != null) {
                        float[] cur = appPos.get(selAppKey);
                        if (cur == null) { cur = new float[2]; appPos.put(selAppKey, cur); }
                        cur[0] = dpx + dx;
                        cur[1] = dpy + dy;
                        placeFreeApps();
                    } else {
                        pos[dragIdx][0] = dpx + dx;
                        pos[dragIdx][1] = dpy + dy;
                        applyPosAndScale();
                    }
                    return true;
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                guides.clear();
                if (dragFreeIdx >= 0) {
                    saveAppPos();
                    dragFreeIdx = -1;
                } else if (dragTarget != null) {
                    savePos();
                    dragTarget = null;
                    dragIdx = -1;
                }
                return true;
        }
        return true;
    }

    private void paintDefaultCard(View v) {
        if (v == countGroup) v.setBackground(UI.box(Pal.surf & 0xD9FFFFFF, Pal.track, 1, 18));
        else if (v == clockGroup && Prefs.i(Prefs.CLOCK_STYLE, 0) == 3) v.setBackground(UI.box(Pal.surf & 0xD9FFFFFF, Pal.track, 1, 18));
        else if (v == battGroup && Prefs.i(Prefs.BATT_STYLE, 0) == 4) v.setBackground(UI.box(Pal.surf & 0xD9FFFFFF, Pal.track, 1, 14));
        else if ((v == yearGroup || v == dayGroup || v == monthGroup || v == weekGroup) && Prefs.i(Prefs.BAR_STYLE, 0) == 4)
            v.setBackground(UI.box(Pal.surf & 0xD9FFFFFF, Pal.track, 1, 14));
        else if (v == callV) {
            int cs = Prefs.i(Prefs.CALL_STYLE, 0);
            if (cs == 2) {
                GradientDrawable g = UI.oval(0);
                g.setStroke(UI.dp(1.5f), Pal.fg);
                v.setBackground(g);
            } else if (cs == 3) {
                v.setBackground(UI.box(Pal.surf & 0xD9FFFFFF, Pal.track, 1, 14));
            } else {
                UI.focusRing(v);
            }
        } else v.setBackground(null);
    }

    private void applyStyles() {
        // Clock & date style: 0=classic, 1=stacked big, 2=minimal 24h, 3=card.
        int cs = Prefs.i(Prefs.CLOCK_STYLE, 0);
        float cCap = Math.min(1f, 1.3f / Math.max(1f, a.getResources().getConfiguration().fontScale));
        if (cs == 1) {
            clock.setFormat12Hour("hh\nmm"); clock.setFormat24Hour("HH\nmm");
            clock.setTextSize(38 * UI.fs * cCap);
            clock.setTypeface(UI.tf, android.graphics.Typeface.BOLD);
            clock.setLineSpacing(0, 0.88f);
            String pat = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM");
            date.setFormat12Hour(pat); date.setFormat24Hour(pat);
            date.setTextSize(UI.TS_CAPTION * UI.fs);
            clockGroup.setPadding(0, 0, 0, 0);
        } else if (cs == 2) {
            clock.setFormat12Hour("HH:mm"); clock.setFormat24Hour("HH:mm");
            clock.setTextSize(26 * UI.fs * cCap);
            clock.setTypeface(UI.tf);
            clock.setLineSpacing(0, 1f);
            date.setFormat12Hour("yyyy-MM-dd  \u2022  EEE"); date.setFormat24Hour("yyyy-MM-dd  \u2022  EEE");
            date.setTextSize(UI.TS_CAPTION * UI.fs);
            clockGroup.setPadding(0, 0, 0, 0);
        } else if (cs == 3) {
            clock.setFormat12Hour(null); clock.setFormat24Hour(null);
            clock.setTextSize(24 * UI.fs * cCap);
            clock.setTypeface(UI.tf, android.graphics.Typeface.BOLD);
            clock.setLineSpacing(0, 1f);
            String pat = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM");
            date.setFormat12Hour(pat); date.setFormat24Hour(pat);
            date.setTextSize(UI.TS_CAPTION * UI.fs);
            clockGroup.setPadding(UI.dp(16), UI.dp(12), UI.dp(16), UI.dp(12));
        } else {
            clock.setFormat12Hour(null); clock.setFormat24Hour(null);
            clock.setTextSize(UI.TS_CLOCK * UI.fs * cCap);
            clock.setTypeface(UI.tf);
            clock.setLineSpacing(0, 1f);
            String pat = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM");
            date.setFormat12Hour(pat); date.setFormat24Hour(pat);
            date.setTextSize(UI.TS_DATE * UI.fs);
            clockGroup.setPadding(0, 0, 0, 0);
        }

        // Battery style: 0=icon+%, 1=inline, 2=text only, 3=ring, 4=card.
        int bs = Prefs.i(Prefs.BATT_STYLE, 0);
        batt.setStyle(bs == 3 ? 3 : 0);
        batt.setVisibility(bs == 2 ? GONE : VISIBLE);
        num.setVisibility(bs == 3 ? GONE : VISIBLE);
        battInner.setOrientation(bs == 1 || bs == 4 ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        battInner.setGravity(Gravity.CENTER);
        num.setPadding(bs == 1 || bs == 4 ? UI.dp(6) : 0, 0, 0, 0);
        num.setTextSize(bs == 2 ? 18 * UI.fs : bs == 4 ? 14 * UI.fs : UI.TS_DATE * UI.fs);
        num.setTextColor(bs == 2 || bs == 4 ? Pal.fg : Pal.dim);
        num.setTypeface(UI.tf, bs == 2 || bs == 4 ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        battGroup.setPadding(bs == 4 ? UI.dp(12) : 0, bs == 4 ? UI.dp(8) : 0, bs == 4 ? UI.dp(12) : 0, bs == 4 ? UI.dp(8) : 0);
        refreshBattText();

        // Progress bar style: 0=pill, 1=hairline+dot, 2=segmented, 3=dots, 4=percent cards.
        int ps = Prefs.i(Prefs.BAR_STYLE, 0);
        int drawn = ps == 4 ? 0 : ps;
        for (Bar bar : new Bar[] {yearB, dayB, monthB, weekB}) bar.setStyle(drawn);
        countB.setStyle(0);
        for (LinearLayout g : new LinearLayout[] {yearGroup, dayGroup, monthGroup, weekGroup}) {
            if (ps == 4) g.setPadding(UI.dp(14), UI.dp(10), UI.dp(14), UI.dp(10));
            else g.setPadding(0, 0, 0, 0);
        }
        // Phone icon style: 0=circle, 1=handset, 2=ring, 3=card.
        if (callIc != null) {
            int pStyle = Prefs.i(Prefs.CALL_STYLE, 0);
            callIc.setImageDrawable(new Ic(pStyle == 0 ? Ic.PHONE : Ic.PHONE_ONLY));
            callIc.setColorFilter(Pal.fg);
            int sz = UI.dp(pStyle == 0 ? UI.CALL_BTN : pStyle == 1 ? 26 : 22);
            FrameLayout.LayoutParams ilp = (FrameLayout.LayoutParams) callIc.getLayoutParams();
            ilp.width = sz; ilp.height = sz;
            callIc.setLayoutParams(ilp);
        }
        if (!arranging) for (View v : movables) paintDefaultCard(v);
    }

    void applyPrefs() {
        clock.setVisibility(Prefs.b(Prefs.H_TIME, true) ? VISIBLE : GONE);
        date.setVisibility(Prefs.b(Prefs.H_DATE, true) ? VISIBLE : GONE);
        clockGroup.setVisibility(Prefs.b(Prefs.H_TIME, true) || Prefs.b(Prefs.H_DATE, true) ? VISIBLE : GONE);
        battGroup.setVisibility(Prefs.b(Prefs.H_BATT, true) ? VISIBLE : GONE);
        callV.setVisibility(Prefs.b(Prefs.H_CALL, true) && Sys.dials(a) ? VISIBLE : GONE);
        yearGroup.setVisibility(Prefs.b(Prefs.H_YEAR, true) ? VISIBLE : GONE);
        dayGroup.setVisibility(Prefs.b(Prefs.H_DAY, true) ? VISIBLE : GONE);
        monthGroup.setVisibility(Prefs.b(Prefs.H_MONTH, false) ? VISIBLE : GONE);
        weekGroup.setVisibility(Prefs.b(Prefs.H_WEEK, false) ? VISIBLE : GONE);
        countGroup.setVisibility(Prefs.b(Prefs.H_COUNT, false) ? VISIBLE : GONE);
        statGroup.setVisibility(Prefs.b(Prefs.H_STAT, false) ? VISIBLE : GONE);
        alarmGroup.setVisibility(Prefs.b(Prefs.H_ALARM, false) ? VISIBLE : GONE);
        noteGroup.setVisibility(Prefs.b(Prefs.H_NOTE, false) ? VISIBLE : GONE);

        int maxW = Math.max(UI.dp(80), getResources().getDisplayMetrics().widthPixels - Ins.l - Ins.r - UI.dp(64));
        int bw = Math.min(maxW, UI.dp(Math.max(80, Math.min(340, Prefs.i(Prefs.BAR_W, 140)))));
        int bh = UI.dp(Math.max(2, Math.min(24, Prefs.i(Prefs.BAR_H, 6))));
        for (Bar bar : new Bar[] {yearB, dayB, monthB, weekB}) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) bar.getLayoutParams();
            if (lp.width != bw || lp.height != bh) { lp.width = bw; lp.height = bh; bar.setLayoutParams(lp); }
        }
        String nt = Prefs.s(Prefs.H_NOTE_TXT);
        noteT.setText(nt == null || nt.trim().isEmpty() ? S.g(S.h_note_def) : nt);
        applyStyles();
        progress();
        updateExtras();
        applyPosAndScale();
    }

    @Override protected void onLayout(boolean c, int l, int t, int r, int b) {
        super.onLayout(c, l, t, r, b);
        battGroup.setPivotX(battGroup.getWidth());
        if (callV != null) { callV.setPivotX(callV.getWidth()); callV.setPivotY(callV.getHeight()); }
        placeFreeApps();
        android.graphics.Rect s = new android.graphics.Rect(sv.getLeft(), sv.getTop(), sv.getRight(), sv.getBottom());
        if (hint.getVisibility() != GONE) {
            boolean hide = list.getChildCount() > 0 && s.intersect(hint.getLeft(), hint.getTop(), hint.getRight(), hint.getBottom());
            if (hide != (hint.getVisibility() == INVISIBLE)) {
                hint.setVisibility(hide ? INVISIBLE : VISIBLE);
                if (hide) cue.halt();
                else if (on && !Prefs.b(Prefs.HINT, false)) cue.go();
            }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            int y = Math.round((b - t) * 0.55f);
            ex.clear();
            ex.add(new android.graphics.Rect(r - l - UI.dp(48), y, r - l, Math.min(b - t, y + UI.dp(200))));
            edges();
        }
    }

    void edges() {
        if (Build.VERSION.SDK_INT >= 29) setSystemGestureExclusionRects(a.covered() || arranging || (a.pager != null && a.pager.page != 0) ? java.util.Collections.emptyList() : ex);
    }

    void ins() {
        int side = UI.dp(32);
        setPadding(Ins.l + side, Ins.t + UI.dp(32), Ins.r + side, Ins.b);
        if (guidesLp != null) {
            guidesLp.setMargins(-(Ins.l + side), -(Ins.t + UI.dp(32)), -(Ins.r + side), -Ins.b);
            guides.setLayoutParams(guidesLp);
        }
    }

    void menu(View anchor) {
        BottomSheet.listIcons(a, null,
                new int[] {Ic.APPS, Ic.WIDGET, Ic.MOVE, Ic.BELL, Ic.LOCK, Ic.GEAR, Ic.SHIELD, Ic.EYE_OFF},
                new CharSequence[] {S.g(S.menu_apps), S.g(S.w_title), S.g(S.h_arrange), S.g(S.menu_shade),
                S.g(S.menu_lock), S.g(S.menu_settings), S.g(S.menu_setup), S.g(S.set_hidden)},
                new Runnable[] {
            new Act(0, a), () -> a.pager.go(-1, true), () -> setArranging(true), new Act(1, a), new Act(2, a), new Act(3, a), new Act(4, a), new Act(5, a)});
    }

    private View makeAppView(App x, int style, boolean card, boolean spacer) {
        if (style == 1) {
            if (card) {
                FrameLayout cw = new FrameLayout(a);
                cw.setBackground(UI.box(Pal.surf & 0xD9FFFFFF, Pal.track, 1, 14));
                cw.setContentDescription(x.label);
                android.widget.ImageView iv = new android.widget.ImageView(a);
                iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                cw.addView(iv, new FrameLayout.LayoutParams(UI.dp(34), UI.dp(34), Gravity.CENTER));
                if (spacer) {
                    cw.setVisibility(INVISIBLE);
                    return cw;
                }
                UI.tap(cw, cw, 0.6f, 0.94f);
                Tap tp = new Tap(a, x);
                cw.setOnClickListener(tp);
                cw.setOnLongClickListener(tp);
                cw.setTag(x);
                A11y.actions(a, cw);
                Apps.iconAsync(a, x, d -> { if (cw.getTag() == x && d != null) iv.setImageDrawable(d); });
                return cw;
            }
            android.widget.ImageView iv = new android.widget.ImageView(a);
            iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            iv.setContentDescription(x.label);
            iv.setPadding(UI.dp(6), UI.dp(6), UI.dp(6), UI.dp(6));
            if (spacer) {
                iv.setVisibility(INVISIBLE);
                return iv;
            }
            UI.focusRing(iv);
            UI.tap(iv, iv, 0.55f, 0.94f);
            Tap tp = new Tap(a, x);
            iv.setOnClickListener(tp);
            iv.setOnLongClickListener(tp);
            iv.setTag(x);
            A11y.actions(a, iv);
            Apps.iconAsync(a, x, d -> { if (iv.getTag() == x && d != null) iv.setImageDrawable(d); });
            return iv;
        }
        TextView t = UI.tv(a, x.label, card ? UI.TS_OPTION : UI.TS_TITLE, Pal.fg);
        t.setCompoundDrawablePadding(UI.dp(12));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(UI.dp(48));
        if (card) {
            t.setBackground(UI.box(Pal.surf & 0xD9FFFFFF, Pal.track, 1, 14));
            t.setPadding(UI.dp(style == 2 ? 12 : 16), UI.dp(10), UI.dp(18), UI.dp(10));
        } else {
            t.setPadding(0, UI.dp(10), UI.dp(24), UI.dp(10));
        }
        if (spacer) {
            if (style == 2) {
                android.graphics.drawable.ColorDrawable blank = new android.graphics.drawable.ColorDrawable(0);
                blank.setBounds(0, 0, UI.dp(28), UI.dp(28));
                t.setCompoundDrawables(blank, null, null, null);
            }
            t.setVisibility(INVISIBLE);
            return t;
        }
        if (card) UI.tap(t, t, 0.65f, 0.97f);
        else UI.dimPress(t);
        if (style == 2) {
            int s = UI.dp(28);
            Apps.iconAsync(a, x, d -> {
                if (t.getTag() == x && d != null) {
                    d.setBounds(0, 0, s, s);
                    t.setCompoundDrawables(d, null, null, null);
                }
            });
        }
        Tap tp = new Tap(a, x);
        t.setOnClickListener(tp);
        t.setOnLongClickListener(tp);
        t.setTag(x);
        A11y.actions(a, t);
        return t;
    }

    void rebuildList() {
        for (View fv : freeViews) removeView(fv);
        freeViews.clear();
        freeSpacers.clear();
        freeKeys.clear();
        list.removeAllViews();
        if (sv != null) sv.scrollTo(0, 0);
        java.util.Set<String> keys = Prefs.set(Prefs.HOME);
        if (keys.isEmpty()) {
            sv.setVisibility(VISIBLE);
            return;
        }
        boolean free = useFreeApps();
        sv.setVisibility(free ? INVISIBLE : VISIBLE);
        int style = Prefs.i(Prefs.H_STYLE, 0); // 0 = text only, 1 = icons only, 2 = icons + text
        boolean card = Prefs.b(Prefs.H_APP_CARD, false);
        int perRow = Prefs.b(Prefs.H_APP_VERT, false) ? 1 : 5;
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(card ? UI.dp(2) : 0, card ? UI.dp(2) : 0, card ? UI.dp(2) : 0, card ? UI.dp(2) : 0);
        LinearLayout iconRow = null;
        int inRow = 0;
        int rowCount = 0;
        java.util.List<App> pinned = new java.util.ArrayList<>();
        for (App x : Apps.visible(a)) if (keys.contains(x.key)) pinned.add(x);
        for (int idx = 0; idx < pinned.size(); idx++) {
            App x = pinned.get(idx);
            if (style == 1) {
                if (iconRow == null || inRow >= perRow) {
                    iconRow = UI.row(a);
                    iconRow.setClipChildren(false);
                    iconRow.setClipToPadding(false);
                    LinearLayout.LayoutParams rlp = UI.lp(-2, -2);
                    if (card && rowCount > 0) rlp.topMargin = UI.dp(6);
                    list.addView(iconRow, rlp);
                    inRow = 0;
                    rowCount++;
                }
                int sz = UI.dp(card ? 52 : 56);
                LinearLayout.LayoutParams cp = UI.lp(sz, sz);
                if (card && inRow > 0) cp.setMarginStart(UI.dp(6));
                View inList = makeAppView(x, style, card, free);
                iconRow.addView(inList, cp);
                if (free) {
                    View fv = makeAppView(x, style, card, false);
                    LayoutParams flp = new LayoutParams(sz, sz, Gravity.TOP | Gravity.LEFT);
                    addView(fv, flp);
                    freeViews.add(fv);
                    freeSpacers.add(inList);
                    freeKeys.add(x.key);
                }
                inRow++;
            } else {
                View inList = makeAppView(x, style, card, free);
                if (card) {
                    LinearLayout.LayoutParams lp = UI.lp(-2, -2);
                    if (idx < pinned.size() - 1) lp.bottomMargin = UI.dp(6);
                    list.addView(inList, lp);
                } else {
                    list.addView(inList);
                }
                if (free) {
                    View fv = makeAppView(x, style, card, false);
                    LayoutParams flp = new LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT);
                    addView(fv, flp);
                    freeViews.add(fv);
                    freeSpacers.add(inList);
                    freeKeys.add(x.key);
                }
            }
        }
        if (free) {
            if (guides != null) guides.bringToFront();
            if (arrangeBar != null) arrangeBar.bringToFront();
            post(() -> { placeFreeApps(); if (arranging) paintArrangeBorders(); });
        }
        if (sv != null) sv.post(() -> sv.scrollTo(0, 0));
    }

    void hideHint() {
        cue.halt();
        hint.setVisibility(GONE);
        Prefs.put(Prefs.HINT, true);
    }

    void checkHome() {
        homeAsk.setVisibility(Sys.homeHeld(a) ? GONE : VISIBLE);
    }

    void start() {
        on = true;
        applyPrefs();
        registerRx();
        if (!Prefs.b(Prefs.HINT, false) && hint.getVisibility() == VISIBLE) cue.go();
    }

    void stop() {
        on = false;
        cue.halt();
        try { a.unregisterReceiver(tick); } catch (Exception ignored) { }
        try { a.unregisterReceiver(bat); } catch (Exception ignored) { }
    }

    void openClock() {
        try { a.startActivity(new Intent(AlarmClock.ACTION_SHOW_ALARMS)); return; } catch (Exception ignored) { }
        try {
            Intent i = a.getPackageManager().getLaunchIntentForPackage("com.google.android.deskclock");
            if (i != null) a.startActivity(i);
        } catch (Exception ignored) { }
    }

    void registerRx() {
        a.registerReceiver(tick, new IntentFilter(Intent.ACTION_TIME_TICK));
        Intent i = a.registerReceiver(bat, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i != null) battery(i);
    }

    void progress() {
        Calendar c = Calendar.getInstance();
        float day = (c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)) / 1440f;
        float year = (c.get(Calendar.DAY_OF_YEAR) - 1 + day) / c.getActualMaximum(Calendar.DAY_OF_YEAR);
        setBar(yearT, yearB, S.g(S.year_label, (int) (year * 100)), year);
        setBar(dayT, dayB, S.g(S.day_label, (int) (day * 100)), day);
        if (monthGroup.getVisibility() == VISIBLE) {
            float month = (c.get(Calendar.DAY_OF_MONTH) - 1 + day) / c.getActualMaximum(Calendar.DAY_OF_MONTH);
            setBar(monthT, monthB, S.g(S.month_label, (int) (month * 100)), month);
        }
        if (weekGroup.getVisibility() == VISIBLE) {
            int dow = (c.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7;
            float week = (dow + day) / 7f;
            setBar(weekT, weekB, S.g(S.week_label, (int) (week * 100)), week);
        }
        if (countGroup.getVisibility() == VISIBLE) {
            Calendar t = Calendar.getInstance();
            if (Prefs.p.contains(Prefs.H_COUNT_MS)) {
                t.setTimeInMillis(Prefs.p.getLong(Prefs.H_COUNT_MS, 0L));
            } else {
                t.set(c.get(Calendar.YEAR) + 1, Calendar.JANUARY, 1, 0, 0, 0);
            }
            Calendar tDay = (Calendar) t.clone();
            tDay.set(Calendar.HOUR_OF_DAY, 0); tDay.set(Calendar.MINUTE, 0); tDay.set(Calendar.SECOND, 0); tDay.set(Calendar.MILLISECOND, 0);
            Calendar cDay = (Calendar) c.clone();
            cDay.set(Calendar.HOUR_OF_DAY, 0); cDay.set(Calendar.MINUTE, 0); cDay.set(Calendar.SECOND, 0); cDay.set(Calendar.MILLISECOND, 0);
            long days = Math.round((tDay.getTimeInMillis() - cDay.getTimeInMillis()) / 86400000.0);
            String lbl = Prefs.s(Prefs.H_COUNT_LBL);
            String cleanLbl = lbl == null ? "" : lbl.trim();
            if (countT.getVisibility() != (cleanLbl.isEmpty() ? GONE : VISIBLE)) countT.setVisibility(cleanLbl.isEmpty() ? GONE : VISIBLE);
            if (!cleanLbl.contentEquals(countT.getText())) countT.setText(cleanLbl);
            String numStr = days == 0 ? "0" : String.format(Locale.getDefault(), "%,d", Math.abs(days));
            if (!numStr.contentEquals(countNum.getText())) countNum.setText(numStr);
            String subStr = S.g(days > 0 ? S.count_sub_left : days == 0 ? S.count_today : S.count_sub_past);
            if (!subStr.contentEquals(countSub.getText())) countSub.setText(subStr);
            float frac;
            if (days > 0) {
                frac = Math.max(0f, Math.min(1f, 1f - days / 365f));
            } else if (days == 0) {
                frac = 1f;
            } else {
                Calendar prev = (Calendar) tDay.clone();
                prev.set(Calendar.YEAR, cDay.get(Calendar.YEAR));
                if (prev.after(cDay)) prev.add(Calendar.YEAR, -1);
                Calendar next = (Calendar) prev.clone();
                next.add(Calendar.YEAR, 1);
                long span = Math.max(1L, next.getTimeInMillis() - prev.getTimeInMillis());
                frac = Math.max(0f, Math.min(1f, (c.getTimeInMillis() - prev.getTimeInMillis()) / (float) span));
            }
            countB.set(frac);
        }
    }

    private void setBar(TextView t, Bar b, String txt, float f) {
        if (!txt.contentEquals(t.getText())) t.setText(txt);
        b.set(f);
    }

    void updateExtras() {
        if (statGroup.getVisibility() == VISIBLE) {
            String ram = "?", disk = "?";
            try {
                ActivityManager am = (ActivityManager) a.getSystemService(Context.ACTIVITY_SERVICE);
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                ram = fmtGb(mi.availMem);
            } catch (Exception ignored) { }
            try {
                StatFs sf = new StatFs(Environment.getDataDirectory().getPath());
                disk = fmtGb(sf.getAvailableBytes());
            } catch (Exception ignored) { }
            String s = S.g(S.stat_fmt, ram, disk);
            if (!s.contentEquals(statT.getText())) statT.setText(s);
        }
        if (alarmGroup.getVisibility() == VISIBLE) {
            String al = S.g(S.alarm_none);
            try {
                AlarmManager am = (AlarmManager) a.getSystemService(Context.ALARM_SERVICE);
                AlarmManager.AlarmClockInfo info = am.getNextAlarmClock();
                if (info != null) {
                    String fmt = DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEHHmm"), info.getTriggerTime()).toString();
                    al = S.g(S.alarm_fmt, fmt);
                }
            } catch (Exception ignored) { }
            if (!al.contentEquals(alarmT.getText())) alarmT.setText(al);
        }
    }

    private static String fmtGb(long bytes) {
        float gb = bytes / (1024f * 1024f * 1024f);
        return gb >= 1f ? String.format(Locale.US, "%.1f GB", gb) : Math.round(bytes / (1024f * 1024f)) + " MB";
    }

    void battery(Intent i) {
        lastBattLvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
        lastBattChg = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        refreshBattText();
    }

    private void refreshBattText() {
        batt.set(lastBattLvl, lastBattChg);
        String ns = (Prefs.i(Prefs.BATT_STYLE, 0) == 2 && lastBattChg ? "\u26a1 " : "") + lastBattLvl + "%";
        if (!ns.contentEquals(num.getText())) num.setText(ns);
        String ws = !lastBattChg && lastBattLvl <= 15 ? S.g(S.batt_low) : "";
        if (!ws.contentEquals(pct.getText())) pct.setText(ws);
        pct.setVisibility(ws.isEmpty() ? GONE : VISIBLE);
    }
}
