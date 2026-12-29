 
package app.mini;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Manages screen time summary, per-app limits, gate challenges, cooldowns, and daily caps. */
final class LimitsScreen {
    private LimitsScreen() { }

    static View addBar(MainActivity a) {
        LinearLayout add = UI.row(a);
        add.setGravity(Gravity.CENTER);
        add.setBackgroundColor(Pal.bg);
        add.addView(UI.icon(a, R.drawable.ic_add_circle, Pal.fg, UI.ICON));
        TextView t = UI.tv(a, S.g(S.add_more), UI.TS_CAPTION, Pal.fg);
        t.setPaddingRelative(UI.dp(8), 0, 0, 0);
        add.addView(t);
        UI.press(add);
        UI.clk(add, v -> a.push(new ManageScreen(a, ManageScreen.PICK_LIMIT)));
        add.setMinimumHeight(UI.dp(72));
        return add;
    }

    static void fill(MainActivity a, LinearLayout body, Runnable onChange) {
        body.removeAllViews();
        if (!Sys.usageOk(a)) {
            banner(a, body, S.st_usage_banner, new Act(21, a));
        } else {
            Apps.loadUsage(a, onChange);
            todayCard(a, body, onChange);
        }
        if (Limits.hasActive(a) && LockService.live == null && Sys.a11yLock(a)) {
            banner(a, body, S.lim_need_a11y, new Act(22, a));
        }

        TextView hdr = UI.tv(a, S.g(S.st_limits_head), UI.TS_CAPTION, Pal.dim);
        hdr.setTypeface(UI.tf, Typeface.BOLD);
        hdr.setPadding(UI.dp(UI.CARD_M + 4), UI.dp(12), UI.dp(UI.CARD_M), UI.dp(4));
        body.addView(hdr);

        List<Limits.Rule> list = Limits.all(a);
        Collections.sort(list, (x, y) -> Limits.appLabel(a, x.pkg).compareToIgnoreCase(Limits.appLabel(a, y.pkg)));
        if (list.isEmpty()) {
            LinearLayout em = UI.col(a);
            em.setGravity(Gravity.CENTER);
            em.setPadding(UI.dp(UI.EDGE), UI.dp(40), UI.dp(UI.EDGE), UI.dp(24));
            em.addView(UI.icon(a, Ic.EMPTY, Pal.dim, 44));
            TextView tv = UI.tv(a, S.g(S.lim_empty), UI.TS_ROW, Pal.dim);
            tv.setTypeface(UI.tf, Typeface.BOLD);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, UI.dp(12), 0, 0);
            em.addView(tv);
            body.addView(em, UI.lp(-1, -2));
            return;
        }
        for (Limits.Rule r : list) body.addView(ruleCard(a, r, onChange), UI.lp(-1, -2));
    }

    private static void todayCard(MainActivity a, LinearLayout body, Runnable onChange) {
        HashMap<String, Long> totals = new HashMap<>();
        Map<String, Long> sys = Apps.used;
        if (sys != null) {
            for (Map.Entry<String, Long> en : sys.entrySet()) {
                String pk = en.getKey();
                long v = en.getValue() == null ? 0L : en.getValue();
                if (v >= 1000L && !isNoisePkg(a, pk)) totals.put(pk, v);
            }
        }
        for (Limits.Rule r : Limits.all(a)) {
            if (isNoisePkg(a, r.pkg)) continue;
            long v = Limits.usedTodayMs(a, r.pkg);
            Long prev = totals.get(r.pkg);
            if (v >= 1000L && (prev == null || v > prev)) totals.put(r.pkg, v);
        }
        if (totals.isEmpty()) return;

        long sum = 0L;
        List<Map.Entry<String, Long>> sorted = new ArrayList<>(totals.entrySet());
        for (Map.Entry<String, Long> en : sorted) sum += en.getValue();
        Collections.sort(sorted, (x, y) -> Long.compare(y.getValue(), x.getValue()));

        LinearLayout card = UI.col(a);
        card.setBackground(UI.round(Pal.surf, UI.R_CARD));
        card.setPadding(UI.dp(UI.CARD_PAD), UI.dp(14), UI.dp(UI.CARD_PAD), UI.dp(14));
        LinearLayout.LayoutParams cp = UI.lp(-1, -2);
        cp.setMargins(UI.dp(UI.CARD_M), 0, UI.dp(UI.CARD_M), UI.dp(8));

        LinearLayout top = UI.row(a);
        TextView lbl = UI.tv(a, S.g(S.st_today), UI.TS_CAPTION, Pal.dim);
        lbl.setTypeface(UI.tf, Typeface.BOLD);
        top.addView(lbl, UI.lpw());
        TextView totTv = UI.tv(a, fmtShort(sum), UI.TS_TITLE, Pal.fg);
        totTv.setTypeface(UI.tf, Typeface.BOLD);
        top.addView(totTv);
        card.addView(top);

        long max = Math.max(1L, sorted.get(0).getValue());
        int n = Math.min(5, sorted.size());
        for (int i = 0; i < n; i++) {
            final String pk = sorted.get(i).getKey();
            final long ms = sorted.get(i).getValue();
            final String name = Limits.appLabel(a, pk);

            LinearLayout row = UI.col(a);
            row.setPadding(0, UI.dp(10), 0, 0);
            LinearLayout line = UI.row(a);
            TextView nt = UI.tv(a, name, UI.TS_ROW, Pal.fg);
            nt.setSingleLine();
            nt.setEllipsize(TextUtils.TruncateAt.END);
            line.addView(nt, UI.lpw());
            line.addView(UI.tv(a, fmtShort(ms), UI.TS_CAPTION, Pal.dim));
            row.addView(line);

            FrameLayout track = new FrameLayout(a);
            track.setBackground(UI.round(Pal.track, UI.R_BAR));
            View fill = new View(a);
            fill.setBackground(UI.round(Pal.fg, UI.R_BAR));
            track.addView(fill, new FrameLayout.LayoutParams(0, -1));
            LinearLayout.LayoutParams tp = UI.lp(-1, UI.dp(4));
            tp.topMargin = UI.dp(5);
            row.addView(track, tp);
            final float frac = Math.max(0.04f, Math.min(1f, ms / (float) max));
            track.post(() -> {
                int w = track.getWidth();
                if (w <= 0) return;
                FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) fill.getLayoutParams();
                flp.width = Math.round(w * frac);
                fill.setLayoutParams(flp);
            });

            if (!Limits.isProtected(a, pk)) {
                UI.press(row);
                UI.clk(row, v -> editSheet(a, pk, name, onChange));
            }
            card.addView(row);
        }
        body.addView(card, cp);
    }

    private static boolean isNoisePkg(MainActivity a, String pk) {
        return pk == null || pk.isEmpty() || pk.equals(a.getPackageName())
                || pk.equals("android") || pk.equals("com.android.systemui");
    }

    private static String fmtShort(long ms) {
        long min = ms / 60_000L;
        if (min >= 60) return (min / 60) + "h " + (min % 60) + "m";
        if (min >= 1) return min + "m";
        return Math.max(1, ms / 1000L) + "s";
    }

    private static void banner(MainActivity a, LinearLayout body, int msg, Runnable go) {
        LinearLayout b = UI.row(a);
        b.setBackground(UI.box(Pal.surf, Pal.track, 1, UI.R_CARD));
        b.setPadding(UI.dp(16), UI.dp(12), UI.dp(12), UI.dp(12));
        TextView t = UI.tv(a, S.g(msg), UI.TS_CAPTION, Pal.fg);
        b.addView(t, UI.lpw());
        TextView act = UI.btn(a, S.g(S.open), true);
        UI.clk(act, go);
        LinearLayout.LayoutParams ap = UI.lp(-2, -2);
        ap.setMarginStart(UI.dp(8));
        b.addView(act, ap);
        LinearLayout.LayoutParams bp = UI.lp(-1, -2);
        bp.setMargins(UI.dp(UI.CARD_M), 0, UI.dp(UI.CARD_M), UI.dp(8));
        body.addView(b, bp);
    }

    private static View ruleCard(MainActivity a, Limits.Rule r, Runnable onChange) {
        LinearLayout row = UI.row(a);
        row.setPadding(UI.dp(16), UI.dp(12), UI.dp(8), UI.dp(12));
        row.setMinimumHeight(UI.dp(75));
        row.setBackground(UI.round(Pal.surf, UI.R_CARD));

        LinearLayout t = UI.col(a);
        String name = Limits.appLabel(a, r.pkg);
        TextView n = UI.tv(a, name, UI.TS_OPTION, r.on ? Pal.fg : Pal.dim);
        n.setTypeface(UI.tf, Typeface.BOLD);
        n.setSingleLine();
        n.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(n);

        String sub = r.summary();
        long saved = Limits.savedBankMs(a, r.pkg);
        if (saved >= 1000L && r.on) sub = sub + " • " + S.g(S.lim_saved_s, Limits.fmtDuration(saved));
        long used = Limits.usedTodayMs(a, r.pkg);
        if (used >= 1000L && r.on) sub = sub + " • " + Limits.fmtDuration(used);
        TextView s = UI.tv(a, sub, UI.TS_CAPTION, Pal.dim);
        s.setSingleLine();
        s.setEllipsize(TextUtils.TruncateAt.END);
        s.setPadding(0, UI.dp(3), 0, 0);
        t.addView(s);
        row.addView(t, UI.lpw());

        Toggle sw = new Toggle(a, r.on);
        FrameLayout swHit = new FrameLayout(a);
        swHit.addView(sw, new FrameLayout.LayoutParams(UI.dp(UI.SWITCH_W), UI.dp(UI.SWITCH_H), Gravity.CENTER));
        UI.clk(swHit, v -> {
            r.on = !r.on;
            Limits.save(a, r);
            if (onChange != null) onChange.run();
        });
        row.addView(swHit, UI.lp(UI.dp(44), UI.dp(44)));

        FrameLayout del = new FrameLayout(a);
        del.addView(UI.icon(a, Ic.TRASH, Pal.fg, 20), new FrameLayout.LayoutParams(UI.dp(20), UI.dp(20), Gravity.CENTER));
        del.setContentDescription(S.g(S.cd_remove));
        UI.iconPress(del);
        UI.clk(del, v -> { Limits.remove(a, r.pkg); if (onChange != null) onChange.run(); });
        row.addView(del, UI.lp(UI.dp(44), UI.dp(44)));

        UI.press(row);
        UI.clk(row, v -> editSheet(a, r.pkg, name, onChange));

        FrameLayout w = new FrameLayout(a);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2);
        p.setMargins(UI.dp(UI.CARD_M), UI.dp(UI.SP_1), UI.dp(UI.CARD_M), 0);
        w.addView(row, p);
        return w;
    }

    /** Reusable BottomSheet editor for any app package (called from LimitsScreen, ManageScreen, and appMenu). */
    static void editSheet(MainActivity a, String pkg, String label, Runnable done) {
        if (Limits.isProtected(a, pkg)) {
            BottomSheet.info(a, label, S.g(S.lim_protected));
            return;
        }
        Limits.Rule cur = Limits.get(a, pkg);
        final Limits.Rule r = Limits.Rule.parse(pkg, cur == null ? null : cur.pack());
        final boolean existed = cur != null;

        ScrollView sv = new ScrollView(a);
        sv.setVerticalFadingEdgeEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout body = UI.col(a);
        body.setPadding(UI.dp(24), UI.dp(4), UI.dp(24), UI.dp(12));
        sv.addView(body);

        // Enabled toggle
        LinearLayout onRow = UI.item(a, S.g(S.lim_enabled), null, UI.TS_ROW, 0);
        Toggle onSw = new Toggle(a, r.on);
        UI.put(onRow, onSw, UI.SWITCH_W, UI.SWITCH_H);
        UI.press(onRow);
        UI.clk(onRow, v -> { r.on = !r.on; onSw.on = r.on; onSw.invalidate(); });
        body.addView(onRow);

        // Gate mode selector
        final int screenW = a.getResources().getDisplayMetrics().widthPixels;
        final int maxH = Math.round(a.getResources().getDisplayMetrics().heightPixels * 0.58f);
        final Runnable fit = () -> {
            sv.measure(View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            android.view.ViewGroup.LayoutParams lp = sv.getLayoutParams();
            if (lp != null) {
                lp.height = Math.min(Math.max(sv.getMeasuredHeight(), UI.dp(140)), maxH);
                sv.setLayoutParams(lp);
            }
        };
        final LinearLayout waitBox = UI.col(a);
        final LinearLayout diffBox = UI.col(a);
        final LinearLayout timeBox = UI.col(a);
        final LinearLayout coolBox = UI.col(a);
        final LinearLayout graceBox = UI.col(a);
        final TextView gateVal = chipPicker(a, body, S.lim_gate,
                new int[] {S.lim_g_none, S.lim_g_wait, S.lim_g_math, S.lim_g_hard, S.lim_g_rand},
                r.gate, v -> {
                    r.gate = v;
                    waitBox.setVisibility(v == Limits.GATE_WAIT || v == Limits.GATE_RANDOM ? View.VISIBLE : View.GONE);
                    diffBox.setVisibility(v == Limits.GATE_MATH || v == Limits.GATE_RANDOM ? View.VISIBLE : View.GONE);
                    timeBox.setVisibility(v == Limits.GATE_HARD ? View.GONE : View.VISIBLE);
                    fit.run();
                });

        // Wait seconds slider
        waitBox.addView(slider(a, S.lim_wait_len, r.waitSec, 5, 120, 5, "s", false, v -> r.waitSec = v));
        waitBox.setVisibility(r.gate == Limits.GATE_WAIT || r.gate == Limits.GATE_RANDOM ? View.VISIBLE : View.GONE);
        body.addView(waitBox);

        // Math difficulty
        chipPicker(a, diffBox, S.lim_math_diff,
                new int[] {S.lim_d_easy, S.lim_d_med, S.lim_d_hard},
                r.diff, v -> r.diff = v);
        diffBox.setVisibility(r.gate == Limits.GATE_MATH || r.gate == Limits.GATE_RANDOM ? View.VISIBLE : View.GONE);
        body.addView(diffBox);

        // Session limit slider (0 = Off)
        timeBox.addView(slider(a, S.lim_sess_len, r.sessionMin, 0, 60, 1, "m", true, v -> {
            r.sessionMin = v;
            coolBox.setVisibility(v > 0 ? View.VISIBLE : View.GONE);
            fit.run();
        }));

        // Cooldown slider after session hits (0 = Off)
        coolBox.addView(slider(a, S.lim_cool_len, r.cooldownMin, 0, 60, 1, "m", true, v -> r.cooldownMin = v));
        coolBox.setVisibility(r.sessionMin > 0 ? View.VISIBLE : View.GONE);
        timeBox.addView(coolBox);

        // Daily limit slider (0 = Off)
        timeBox.addView(slider(a, S.lim_day_len, r.dailyMin, 0, 240, 5, "m", true, v -> r.dailyMin = v));

        // Unlock duration (Once vs Grace window)
        chipPicker(a, timeBox, S.lim_unlock_mode,
                new int[] {S.lim_u_once, S.lim_u_grace},
                r.unlockMode, v -> {
                    r.unlockMode = v;
                    graceBox.setVisibility(v == Limits.UNLOCK_GRACE ? View.VISIBLE : View.GONE);
                    fit.run();
                });
        graceBox.addView(slider(a, S.lim_grace_len, r.graceMin, 5, 60, 5, "m", false, v -> r.graceMin = v));
        graceBox.setVisibility(r.unlockMode == Limits.UNLOCK_GRACE ? View.VISIBLE : View.GONE);
        timeBox.addView(graceBox);
        timeBox.setVisibility(r.gate == Limits.GATE_HARD ? View.GONE : View.VISIBLE);
        body.addView(timeBox);

        // Constrain ScrollView height comfortably on small screens
        sv.measure(View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        LinearLayout wrap = UI.col(a);
        wrap.addView(sv, UI.lp(-1, Math.min(Math.max(sv.getMeasuredHeight(), UI.dp(140)), maxH)));
        gateVal.setContentDescription(S.g(S.lim_gate));

        CharSequence[] btns = existed
                ? new CharSequence[] {S.g(S.cd_remove), S.g(S.cancel), S.g(S.ok)}
                : new CharSequence[] {S.g(S.cancel), S.g(S.ok)};
        Runnable[] acts = existed
                ? new Runnable[] {
                    () -> { Limits.remove(a, pkg); if (done != null) done.run(); },
                    null,
                    () -> { saveAndPrompt(a, r); if (done != null) done.run(); }}
                : new Runnable[] {
                    null,
                    () -> { saveAndPrompt(a, r); if (done != null) done.run(); }};
        new BottomSheet(a).title(label).view(wrap).buttons(btns, acts).show();
    }

    private static void saveAndPrompt(MainActivity a, Limits.Rule r) {
        Limits.save(a, r);
        if (r.hasEffect() && LockService.live == null && Sys.a11yLock(a)) {
            Sys.needA11y(a, false);
        }
    }

    interface IntCb { void set(int v); }

    private static TextView chipPicker(MainActivity a, LinearLayout parent, int title, int[] labels, int sel, IntCb cb) {
        TextView hdr = UI.tv(a, S.g(title), UI.TS_CAPTION, Pal.dim);
        hdr.setPadding(0, UI.dp(12), 0, UI.dp(6));
        parent.addView(hdr);

        final TextView[] chips = new TextView[labels.length];
        LinearLayout row = UI.row(a);
        LinearLayout row2 = null;
        int firstMax = labels.length > 3 ? 3 : labels.length;
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView c = UI.tv(a, S.g(labels[i]), UI.TS_CAPTION, i == sel ? Pal.bg : Pal.fg);
            c.setGravity(Gravity.CENTER);
            c.setSingleLine();
            c.setEllipsize(TextUtils.TruncateAt.END);
            c.setMinHeight(UI.dp(38));
            c.setPadding(UI.dp(8), UI.dp(6), UI.dp(8), UI.dp(6));
            c.setBackground(UI.round(i == sel ? Pal.fg : Pal.track, UI.R_CELL));
            UI.clk(c, v -> {
                for (int j = 0; j < chips.length; j++) {
                    boolean on = j == idx;
                    chips[j].setTextColor(on ? Pal.bg : Pal.fg);
                    chips[j].setBackground(UI.round(on ? Pal.fg : Pal.track, UI.R_CELL));
                }
                cb.set(idx);
            });
            chips[i] = c;
            LinearLayout target = row;
            if (i >= firstMax) {
                if (row2 == null) {
                    row2 = UI.row(a);
                    LinearLayout.LayoutParams r2p = UI.lp(-1, -2);
                    r2p.topMargin = UI.dp(6);
                    parent.addView(row);
                    parent.addView(row2, r2p);
                }
                target = row2;
            }
            LinearLayout.LayoutParams lp = UI.lp(0, -2);
            lp.weight = 1;
            if (target.getChildCount() > 0) lp.setMarginStart(UI.dp(6));
            target.addView(c, lp);
        }
        if (row2 == null) parent.addView(row);
        return hdr;
    }

    private static View slider(MainActivity a, int title, int cur, int min, int max, int step, String unit, boolean zeroOff, IntCb cb) {
        int val = Math.max(min, Math.min(max, cur));
        LinearLayout r = UI.col(a);
        r.setPadding(0, UI.dp(12), 0, 0);
        LinearLayout h = UI.row(a);
        h.addView(UI.tv(a, S.g(title), UI.TS_ROW, Pal.fg), UI.lpw());
        TextView vt = UI.tv(a, zeroOff && val == 0 ? S.g(S.off) : val + unit, UI.TS_ROW, Pal.dim);
        h.addView(vt);
        r.addView(h);

        SeekBar sb = new SeekBar(a);
        sb.setMax((max - min) / step);
        sb.setProgress((val - min) / step);
        sb.setMinimumHeight(UI.dp(UI.ICON_TOUCH));
        sb.setPadding(0, 0, 0, 0);
        sb.setProgressTintList(ColorStateList.valueOf(Pal.fg));
        sb.setThumbTintList(ColorStateList.valueOf(Pal.fg));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(Pal.track));
        sb.setContentDescription(S.g(title));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                int v = min + p * step;
                vt.setText(zeroOff && v == 0 ? S.g(S.off) : v + unit);
                if (u) cb.set(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        r.addView(sb, UI.lp(-1, -2));
        return r;
    }
}
