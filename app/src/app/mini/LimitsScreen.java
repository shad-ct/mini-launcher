 
package app.mini;

import android.app.TimePickerDialog;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Manages screen time summary, strict-mode protection, app groups, schedules, and per-app limits. */
final class LimitsScreen {
    private static final String[] DAY_SHORT = {"M", "T", "W", "T", "F", "S", "S"};

    private LimitsScreen() { }

    static View addBar(MainActivity a, Runnable onChange) {
        LinearLayout bar = UI.row(a);
        bar.setBackgroundColor(Pal.bg);
        bar.setPadding(UI.dp(UI.CARD_M), UI.dp(8), UI.dp(UI.CARD_M), UI.dp(10));

        LinearLayout addApp = UI.row(a);
        addApp.setGravity(Gravity.CENTER);
        addApp.setBackground(UI.round(Pal.surf, UI.R_CARD));
        addApp.setMinimumHeight(UI.dp(48));
        addApp.addView(UI.icon(a, R.drawable.ic_add_circle, Pal.fg, 20));
        TextView ta = UI.tv(a, S.g(S.lim_add_app), UI.TS_CAPTION, Pal.fg);
        ta.setTypeface(UI.tf, Typeface.BOLD);
        ta.setPaddingRelative(UI.dp(6), 0, 0, 0);
        addApp.addView(ta);
        UI.tap(addApp, addApp, 0.7f, 0.97f);
        UI.clk(addApp, v -> a.push(new ManageScreen(a, ManageScreen.PICK_LIMIT)));

        LinearLayout addGrp = UI.row(a);
        addGrp.setGravity(Gravity.CENTER);
        addGrp.setBackground(UI.round(Pal.surf, UI.R_CARD));
        addGrp.setMinimumHeight(UI.dp(48));
        addGrp.addView(UI.icon(a, Ic.APPS, Pal.fg, 18));
        TextView tg = UI.tv(a, S.g(S.lim_add_group), UI.TS_CAPTION, Pal.fg);
        tg.setTypeface(UI.tf, Typeface.BOLD);
        tg.setPaddingRelative(UI.dp(6), 0, 0, 0);
        addGrp.addView(tg);
        UI.tap(addGrp, addGrp, 0.7f, 0.97f);
        UI.clk(addGrp, v -> openGroupSheet(a, null, onChange));

        LinearLayout.LayoutParams lp1 = UI.lp(0, -2);
        lp1.weight = 1;
        LinearLayout.LayoutParams lp2 = UI.lp(0, -2);
        lp2.weight = 1;
        lp2.setMarginStart(UI.dp(8));
        bar.addView(addApp, lp1);
        bar.addView(addGrp, lp2);
        return bar;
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

        strictCard(a, body, onChange);

        // App groups section
        List<Limits.Group> grpList = Limits.allGroups(a);
        if (!grpList.isEmpty()) {
            sectionHeader(a, body, S.lim_groups_head);
            Collections.sort(grpList, (x, y) -> x.name.compareToIgnoreCase(y.name));
            for (Limits.Group g : grpList) body.addView(groupCard(a, g, onChange), UI.lp(-1, -2));
        }

        // Individual app limits section
        sectionHeader(a, body, S.st_limits_head);
        List<Limits.Rule> list = Limits.all(a);
        Collections.sort(list, (x, y) -> Limits.appLabel(a, x.pkg).compareToIgnoreCase(Limits.appLabel(a, y.pkg)));
        if (list.isEmpty() && grpList.isEmpty()) {
            LinearLayout em = UI.col(a);
            em.setGravity(Gravity.CENTER);
            em.setPadding(UI.dp(UI.EDGE), UI.dp(32), UI.dp(UI.EDGE), UI.dp(24));
            em.addView(UI.icon(a, Ic.EMPTY, Pal.dim, 44));
            TextView tv = UI.tv(a, S.g(S.lim_empty), UI.TS_ROW, Pal.dim);
            tv.setTypeface(UI.tf, Typeface.BOLD);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, UI.dp(12), 0, 0);
            em.addView(tv);
            body.addView(em, UI.lp(-1, -2));
            return;
        }
        if (list.isEmpty()) {
            TextView tv = UI.tv(a, S.g(S.lim_empty), UI.TS_CAPTION, Pal.dim);
            tv.setPadding(UI.dp(UI.CARD_M + 4), UI.dp(8), UI.dp(UI.CARD_M), UI.dp(12));
            body.addView(tv);
            return;
        }
        for (Limits.Rule r : list) body.addView(ruleCard(a, r, onChange), UI.lp(-1, -2));
    }

    private static void sectionHeader(MainActivity a, LinearLayout body, int titleRes) {
        TextView hdr = UI.tv(a, S.g(titleRes), UI.TS_CAPTION, Pal.dim);
        hdr.setTypeface(UI.tf, Typeface.BOLD);
        hdr.setPadding(UI.dp(UI.CARD_M + 4), UI.dp(12), UI.dp(UI.CARD_M), UI.dp(4));
        body.addView(hdr);
    }

    private static void strictCard(MainActivity a, LinearLayout body, Runnable onChange) {
        boolean on = Limits.strictOn(a);
        LinearLayout card = UI.col(a);
        card.setBackground(UI.round(Pal.surf, UI.R_CARD));
        card.setPadding(UI.dp(UI.CARD_PAD), UI.dp(12), UI.dp(UI.CARD_PAD), UI.dp(12));
        LinearLayout.LayoutParams cp = UI.lp(-1, -2);
        cp.setMargins(UI.dp(UI.CARD_M), 0, UI.dp(UI.CARD_M), UI.dp(8));

        LinearLayout top = UI.row(a);
        LinearLayout textCol = UI.col(a);
        TextView title = UI.tv(a, S.g(S.lim_strict_title), UI.TS_OPTION, Pal.fg);
        title.setTypeface(UI.tf, Typeface.BOLD);
        textCol.addView(title);
        TextView sub = UI.tv(a, S.g(S.lim_strict_d), UI.TS_CAPTION, Pal.dim);
        sub.setPadding(0, UI.dp(2), 0, 0);
        textCol.addView(sub);
        top.addView(textCol, UI.lpw());

        Toggle sw = new Toggle(a, on);
        FrameLayout swHit = new FrameLayout(a);
        swHit.addView(sw, new FrameLayout.LayoutParams(UI.dp(UI.SWITCH_W), UI.dp(UI.SWITCH_H), Gravity.CENTER));
        UI.clk(swHit, v -> {
            if (!Limits.strictOn(a)) {
                // Turning protection ON is always instant.
                Limits.setStrictOn(a, true);
                if (onChange != null) onChange.run();
            } else {
                // Turning protection OFF requires completing the active challenge.
                StrictGuard.guard(a, () -> {
                    Limits.setStrictOn(a, false);
                    if (onChange != null) onChange.run();
                });
            }
        });
        top.addView(swHit, UI.lp(UI.dp(44), UI.dp(44)));
        card.addView(top);

        if (on) {
            int curMode = Limits.strictMode(a);
            chipPicker(a, card, S.lim_strict_mode,
                    new int[]{S.lim_strict_wait, S.lim_strict_chess, S.lim_strict_math},
                    curMode, v -> {
                        if (v == Limits.strictMode(a)) return;
                        // Switching challenge type while protected requires passing the current challenge.
                        StrictGuard.guard(a, () -> {
                            Limits.setStrictMode(a, v);
                            if (onChange != null) onChange.run();
                        });
                    }, true);
        }
        body.addView(card, cp);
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

    private static View groupCard(MainActivity a, Limits.Group g, Runnable onChange) {
        LinearLayout row = UI.row(a);
        row.setPadding(UI.dp(16), UI.dp(12), UI.dp(8), UI.dp(12));
        row.setMinimumHeight(UI.dp(75));
        row.setBackground(UI.round(Pal.surf, UI.R_CARD));

        LinearLayout t = UI.col(a);
        String name = g.name.isEmpty() ? S.g(S.lim_group_unnamed) : g.name;
        TextView n = UI.tv(a, name, UI.TS_OPTION, g.rule.on ? Pal.fg : Pal.dim);
        n.setTypeface(UI.tf, Typeface.BOLD);
        n.setSingleLine();
        n.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(n);

        String sub = g.summary();
        String subj = g.subj();
        long saved = Limits.savedBankMs(a, subj);
        if (saved >= 1000L && g.rule.on) sub = sub + " • " + S.g(S.lim_saved_s, Limits.fmtDuration(saved));
        long used = Limits.usedTodayForSubj(a, subj);
        if (used >= 1000L && g.rule.on) sub = sub + " • " + Limits.fmtDuration(used);
        TextView s = UI.tv(a, sub, UI.TS_CAPTION, Pal.dim);
        s.setSingleLine();
        s.setEllipsize(TextUtils.TruncateAt.END);
        s.setPadding(0, UI.dp(3), 0, 0);
        t.addView(s);
        row.addView(t, UI.lpw());

        Toggle sw = new Toggle(a, g.rule.on);
        FrameLayout swHit = new FrameLayout(a);
        swHit.addView(sw, new FrameLayout.LayoutParams(UI.dp(UI.SWITCH_W), UI.dp(UI.SWITCH_H), Gravity.CENTER));
        UI.clk(swHit, v -> {
            if (!g.rule.on) {
                g.rule.on = true;
                Limits.saveGroup(a, g);
                if (onChange != null) onChange.run();
            } else {
                StrictGuard.guard(a, () -> {
                    g.rule.on = false;
                    Limits.saveGroup(a, g);
                    if (onChange != null) onChange.run();
                });
            }
        });
        row.addView(swHit, UI.lp(UI.dp(44), UI.dp(44)));

        FrameLayout del = new FrameLayout(a);
        del.addView(UI.icon(a, Ic.TRASH, Pal.fg, 20), new FrameLayout.LayoutParams(UI.dp(20), UI.dp(20), Gravity.CENTER));
        del.setContentDescription(S.g(S.cd_remove));
        UI.iconPress(del);
        UI.clk(del, v -> StrictGuard.guard(a, () -> {
            Limits.removeGroup(a, g.id);
            if (onChange != null) onChange.run();
        }));
        row.addView(del, UI.lp(UI.dp(44), UI.dp(44)));

        UI.press(row);
        UI.clk(row, v -> StrictGuard.guard(a, () -> openGroupSheet(a, g, onChange)));

        FrameLayout w = new FrameLayout(a);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2);
        p.setMargins(UI.dp(UI.CARD_M), UI.dp(UI.SP_1), UI.dp(UI.CARD_M), 0);
        w.addView(row, p);
        return w;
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
            if (!r.on) {
                r.on = true;
                Limits.save(a, r);
                if (onChange != null) onChange.run();
            } else {
                StrictGuard.guard(a, () -> {
                    r.on = false;
                    Limits.save(a, r);
                    if (onChange != null) onChange.run();
                });
            }
        });
        row.addView(swHit, UI.lp(UI.dp(44), UI.dp(44)));

        FrameLayout del = new FrameLayout(a);
        del.addView(UI.icon(a, Ic.TRASH, Pal.fg, 20), new FrameLayout.LayoutParams(UI.dp(20), UI.dp(20), Gravity.CENTER));
        del.setContentDescription(S.g(S.cd_remove));
        UI.iconPress(del);
        UI.clk(del, v -> StrictGuard.guard(a, () -> {
            Limits.remove(a, r.pkg);
            if (onChange != null) onChange.run();
        }));
        row.addView(del, UI.lp(UI.dp(44), UI.dp(44)));

        UI.press(row);
        UI.clk(row, v -> editSheet(a, r.pkg, name, onChange));

        FrameLayout w = new FrameLayout(a);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2);
        p.setMargins(UI.dp(UI.CARD_M), UI.dp(UI.SP_1), UI.dp(UI.CARD_M), 0);
        w.addView(row, p);
        return w;
    }

    /** Reusable BottomSheet editor for any app package (guards edits when Strict mode is ON). */
    static void editSheet(MainActivity a, String pkg, String label, Runnable done) {
        if (Limits.isProtected(a, pkg)) {
            BottomSheet.info(a, label, S.g(S.lim_protected));
            return;
        }
        Limits.Rule existing = Limits.get(a, pkg);
        if (existing != null) {
            StrictGuard.guard(a, () -> openEditSheet(a, pkg, label, done));
        } else {
            openEditSheet(a, pkg, label, done);
        }
    }

    private static void openEditSheet(MainActivity a, String pkg, String label, Runnable done) {
        Limits.Rule cur = Limits.get(a, pkg);
        final Limits.Rule r = Limits.Rule.parse(pkg, cur == null ? null : cur.pack());
        final boolean existed = cur != null;

        ScrollView sv = makeScroll(a);
        LinearLayout body = makeSheetBody(a, sv);
        addRuleFields(a, body, r);

        CharSequence[] btns = existed
                ? new CharSequence[]{S.g(S.cd_remove), S.g(S.cancel), S.g(S.ok)}
                : new CharSequence[]{S.g(S.cancel), S.g(S.ok)};
        Runnable[] acts = existed
                ? new Runnable[]{
                    () -> { Limits.remove(a, pkg); if (done != null) done.run(); },
                    null,
                    () -> { saveAndPrompt(a, r); if (done != null) done.run(); }}
                : new Runnable[]{
                    null,
                    () -> { saveAndPrompt(a, r); if (done != null) done.run(); }};
        new BottomSheet(a).title(label).scrollView(sv).buttons(btns, acts).show();
    }

    private static void openGroupSheet(MainActivity a, Limits.Group existing, Runnable done) {
        final boolean isEdit = existing != null;
        final Limits.Group g = isEdit
                ? existing.copy()
                : new Limits.Group(Limits.newGroupId(), "", new Limits.Rule(""));
        openGroupSheetState(a, g, isEdit, false, done);
    }

    private static void openGroupSheetState(MainActivity a, Limits.Group draft, boolean isEdit,
            boolean showEmptyWarn, Runnable done) {
        final Limits.Group g = draft.copy();
        final Set<String> picked = new HashSet<>(g.pkgs);

        ScrollView sv = makeScroll(a);
        LinearLayout body = makeSheetBody(a, sv);

        TextView nameLbl = UI.tv(a, S.g(S.lim_group_name), UI.TS_CAPTION, Pal.dim);
        nameLbl.setPadding(0, UI.dp(4), 0, UI.dp(6));
        body.addView(nameLbl);

        EditText nameInp = new EditText(a);
        nameInp.setSingleLine();
        nameInp.setImeOptions(EditorInfo.IME_ACTION_DONE);
        nameInp.setHint(S.g(S.lim_group_hint));
        nameInp.setText(g.name);
        nameInp.setTypeface(UI.tf);
        nameInp.setTextSize(UI.TS_ROW * UI.fs);
        nameInp.setTextColor(Pal.fg);
        nameInp.setHintTextColor(Pal.dim);
        nameInp.setBackground(UI.round(Pal.field, UI.R_FIELD));
        nameInp.setPadding(UI.dp(14), UI.dp(10), UI.dp(14), UI.dp(10));
        nameInp.setMinHeight(UI.dp(44));
        nameInp.setOnEditorActionListener((v, id, ev) -> {
            InputMethodManager imm = (InputMethodManager) a.getSystemService(MainActivity.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            v.clearFocus();
            return true;
        });
        body.addView(nameInp, UI.lp(-1, -2));

        TextView appsLbl = UI.tv(a, S.g(S.lim_group_apps), UI.TS_CAPTION, Pal.dim);
        appsLbl.setPadding(0, UI.dp(12), 0, UI.dp(6));
        body.addView(appsLbl);

        TextView pickBtn = UI.btn(a, S.g(S.lim_group_pick, picked.size()), false);
        body.addView(pickBtn, UI.lp(-1, -2));

        if (showEmptyWarn && picked.isEmpty()) {
            TextView warn = UI.tv(a, S.g(S.lim_group_none), UI.TS_CAPTION, Pal.dark ? 0xFFFF6E6E : 0xFFD32F2F);
            warn.setPadding(0, UI.dp(4), 0, 0);
            body.addView(warn);
        }

        addRuleFields(a, body, g.rule);

        UI.clk(pickBtn, () -> {
            g.name = nameInp.getText().toString();
            g.pkgs.clear();
            g.pkgs.addAll(picked);
            pickAppsSheet(a, g.pkgs, () -> openGroupSheetState(a, g, isEdit, false, done));
        });

        CharSequence[] btns = isEdit
                ? new CharSequence[]{S.g(S.cd_remove), S.g(S.cancel), S.g(S.ok)}
                : new CharSequence[]{S.g(S.cancel), S.g(S.ok)};
        Runnable saveAct = () -> {
            if (picked.isEmpty()) {
                g.name = nameInp.getText().toString();
                openGroupSheetState(a, g, isEdit, true, done);
                return;
            }
            g.name = Limits.Group.cleanName(nameInp.getText().toString());
            if (g.name.isEmpty()) g.name = S.g(S.lim_group_unnamed);
            g.pkgs.clear();
            g.pkgs.addAll(picked);
            saveGroupAndPrompt(a, g);
            if (done != null) done.run();
        };
        Runnable[] acts = isEdit
                ? new Runnable[]{
                    () -> { Limits.removeGroup(a, g.id); if (done != null) done.run(); },
                    null, saveAct}
                : new Runnable[]{null, saveAct};
        new BottomSheet(a).title(isEdit ? (g.name.isEmpty() ? S.g(S.lim_group_unnamed) : g.name) : S.g(S.lim_add_group))
                .scrollView(sv).buttons(btns, acts).show();
    }

    private static void pickAppsSheet(MainActivity a, Set<String> target, Runnable onDone) {
        final Set<String> sel = new HashSet<>(target);
        List<App> all = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        for (App x : Apps.all(a)) {
            String pk = x.cn.getPackageName();
            if (Limits.isProtected(a, pk) || !seen.add(pk)) continue;
            all.add(x);
        }
        Collections.sort(all, (x, y) -> x.label.compareToIgnoreCase(y.label));

        LinearLayout topWrap = UI.col(a);
        topWrap.setPadding(UI.dp(20), UI.dp(2), UI.dp(20), UI.dp(8));
        EditText q = UI.search(a, S.search_hint);
        topWrap.addView(q, UI.lp(-1, -2));

        ScrollView sv = makeScroll(a);
        LinearLayout list = UI.col(a);
        list.setPadding(UI.dp(20), UI.dp(2), UI.dp(20), UI.dp(8));
        sv.addView(list);

        Runnable render = () -> {
            list.removeAllViews();
            String f = q.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            for (App x : all) {
                if (!f.isEmpty() && !x.label.toLowerCase(java.util.Locale.ROOT).contains(f)) continue;
                String pk = x.cn.getPackageName();
                LinearLayout row = UI.item(a, x.label, null, UI.TS_ROW, 6);
                Toggle sw = new Toggle(a, sel.contains(pk));
                UI.put(row, sw, UI.SWITCH_W, UI.SWITCH_H);
                UI.press(row);
                UI.clk(row, v -> {
                    if (sel.contains(pk)) sel.remove(pk);
                    else sel.add(pk);
                    sw.on = sel.contains(pk);
                    sw.invalidate();
                });
                list.addView(row);
            }
        };
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { render.run(); }
            @Override public void afterTextChanged(Editable e) { }
        });
        render.run();

        new BottomSheet(a).title(S.lim_group_apps).view(topWrap).scrollView(sv)
                .buttons(new CharSequence[]{S.g(S.cancel), S.g(S.done)}, new Runnable[]{
                        onDone,
                        () -> { target.clear(); target.addAll(sel); onDone.run(); }
                }).show();
    }

    private static ScrollView makeScroll(MainActivity a) {
        ScrollView sv = new ScrollView(a);
        sv.setVerticalFadingEdgeEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        return sv;
    }

    private static LinearLayout makeSheetBody(MainActivity a, ScrollView sv) {
        LinearLayout body = UI.col(a);
        body.setPadding(UI.dp(24), UI.dp(4), UI.dp(24), UI.dp(12));
        sv.addView(body);
        return body;
    }

    private static void addRuleFields(MainActivity a, LinearLayout body, Limits.Rule r) {
        // Enabled toggle
        LinearLayout onRow = UI.item(a, S.g(S.lim_enabled), null, UI.TS_ROW, 0);
        Toggle onSw = new Toggle(a, r.on);
        UI.put(onRow, onSw, UI.SWITCH_W, UI.SWITCH_H);
        UI.press(onRow);
        UI.clk(onRow, v -> { r.on = !r.on; onSw.on = r.on; onSw.invalidate(); });
        body.addView(onRow);

        final LinearLayout waitBox = UI.col(a);
        final LinearLayout diffBox = UI.col(a);
        final LinearLayout timeBox = UI.col(a);
        final LinearLayout coolBox = UI.col(a);
        final LinearLayout graceBox = UI.col(a);

        chipPicker(a, body, S.lim_gate,
                new int[]{S.lim_g_none, S.lim_g_wait, S.lim_g_math, S.lim_g_hard, S.lim_g_rand},
                r.gate, v -> {
                    r.gate = v;
                    waitBox.setVisibility(v == Limits.GATE_WAIT || v == Limits.GATE_RANDOM ? View.VISIBLE : View.GONE);
                    diffBox.setVisibility(v == Limits.GATE_MATH || v == Limits.GATE_RANDOM ? View.VISIBLE : View.GONE);
                    timeBox.setVisibility(v == Limits.GATE_HARD ? View.GONE : View.VISIBLE);
                }, false);

        waitBox.addView(stepper(a, S.lim_wait_len, r.waitSec, 5, 120, 5, "s", false,
                new int[]{5, 10, 15, 30, 60}, v -> r.waitSec = v));
        waitBox.setVisibility(r.gate == Limits.GATE_WAIT || r.gate == Limits.GATE_RANDOM ? View.VISIBLE : View.GONE);
        body.addView(waitBox);

        chipPicker(a, diffBox, S.lim_math_diff,
                new int[]{S.lim_d_easy, S.lim_d_med, S.lim_d_hard},
                r.diff, v -> r.diff = v, false);
        diffBox.setVisibility(r.gate == Limits.GATE_MATH || r.gate == Limits.GATE_RANDOM ? View.VISIBLE : View.GONE);
        body.addView(diffBox);

        timeBox.addView(stepper(a, S.lim_sess_len, r.sessionMin, 0, 60, 1, "m", true,
                new int[]{0, 3, 5, 10, 15, 30}, v -> {
                    r.sessionMin = v;
                    coolBox.setVisibility(v > 0 ? View.VISIBLE : View.GONE);
                }));

        coolBox.addView(stepper(a, S.lim_cool_len, r.cooldownMin, 0, 60, 5, "m", true,
                new int[]{0, 5, 10, 15, 30}, v -> r.cooldownMin = v));
        coolBox.setVisibility(r.sessionMin > 0 ? View.VISIBLE : View.GONE);
        timeBox.addView(coolBox);

        timeBox.addView(stepper(a, S.lim_day_len, r.dailyMin, 0, 240, 5, "m", true,
                new int[]{0, 15, 30, 60, 120}, v -> r.dailyMin = v));

        chipPicker(a, timeBox, S.lim_unlock_mode,
                new int[]{S.lim_u_once, S.lim_u_grace},
                r.unlockMode, v -> {
                    r.unlockMode = v;
                    graceBox.setVisibility(v == Limits.UNLOCK_GRACE ? View.VISIBLE : View.GONE);
                }, false);
        graceBox.addView(stepper(a, S.lim_grace_len, r.graceMin, 5, 60, 5, "m", false,
                new int[]{5, 10, 15, 30, 60}, v -> r.graceMin = v));
        graceBox.setVisibility(r.unlockMode == Limits.UNLOCK_GRACE ? View.VISIBLE : View.GONE);
        timeBox.addView(graceBox);
        timeBox.setVisibility(r.gate == Limits.GATE_HARD ? View.GONE : View.VISIBLE);
        body.addView(timeBox);

        addSchedulePicker(a, body, r);
    }

    private static void addSchedulePicker(MainActivity a, LinearLayout body, Limits.Rule r) {
        TextView hdr = UI.tv(a, S.g(S.lim_sched_head), UI.TS_CAPTION, Pal.dim);
        hdr.setTypeface(UI.tf, Typeface.BOLD);
        hdr.setPadding(0, UI.dp(16), 0, UI.dp(6));
        body.addView(hdr);

        final TextView[] presetChips = new TextView[3];
        final TextView[] dayChips = new TextView[7];
        final Runnable syncDays = () -> {
            int[] pMasks = {Limits.ALL_DAYS, Limits.WEEKDAYS, Limits.WEEKENDS};
            for (int i = 0; i < 3; i++) {
                boolean on = r.daysMask == pMasks[i];
                presetChips[i].setTextColor(on ? Pal.bg : Pal.fg);
                presetChips[i].setBackground(UI.round(on ? Pal.fg : Pal.track, UI.R_CELL));
            }
            for (int i = 0; i < 7; i++) {
                boolean on = (r.daysMask & (1 << i)) != 0;
                dayChips[i].setTextColor(on ? Pal.bg : Pal.fg);
                dayChips[i].setBackground(UI.round(on ? Pal.fg : Pal.track, UI.R_CELL));
            }
        };

        LinearLayout presets = UI.row(a);
        int[] pLabels = {S.lim_sched_every, S.lim_sched_weekdays, S.lim_sched_weekends};
        int[] pMasks = {Limits.ALL_DAYS, Limits.WEEKDAYS, Limits.WEEKENDS};
        for (int i = 0; i < 3; i++) {
            final int mask = pMasks[i];
            TextView c = UI.tv(a, S.g(pLabels[i]), UI.TS_CAPTION, Pal.fg);
            c.setGravity(Gravity.CENTER);
            c.setSingleLine();
            c.setMinHeight(UI.dp(34));
            c.setPadding(UI.dp(6), UI.dp(4), UI.dp(6), UI.dp(4));
            UI.clk(c, v -> { r.daysMask = mask; syncDays.run(); });
            presetChips[i] = c;
            LinearLayout.LayoutParams lp = UI.lp(0, -2);
            lp.weight = 1;
            if (i > 0) lp.setMarginStart(UI.dp(6));
            presets.addView(c, lp);
        }
        body.addView(presets);

        LinearLayout daysRow = UI.row(a);
        LinearLayout.LayoutParams drp = UI.lp(-1, -2);
        drp.topMargin = UI.dp(6);
        for (int i = 0; i < 7; i++) {
            final int bit = 1 << i;
            TextView c = UI.tv(a, DAY_SHORT[i], UI.TS_CAPTION, Pal.fg);
            c.setTypeface(UI.tf, Typeface.BOLD);
            c.setGravity(Gravity.CENTER);
            c.setMinHeight(UI.dp(36));
            UI.clk(c, v -> {
                r.daysMask ^= bit;
                syncDays.run();
            });
            dayChips[i] = c;
            LinearLayout.LayoutParams lp = UI.lp(0, -2);
            lp.weight = 1;
            if (i > 0) lp.setMarginStart(UI.dp(4));
            daysRow.addView(c, lp);
        }
        body.addView(daysRow, drp);
        syncDays.run();

        // Time-of-day window row
        LinearLayout timeRow = UI.row(a);
        LinearLayout.LayoutParams trp = UI.lp(-1, -2);
        trp.topMargin = UI.dp(8);

        final TextView fromBtn = UI.tv(a, "", UI.TS_CAPTION, Pal.fg);
        final TextView toBtn = UI.tv(a, "", UI.TS_CAPTION, Pal.fg);
        final TextView allDayBtn = UI.tv(a, S.g(S.lim_sched_allday), UI.TS_CAPTION, Pal.fg);

        final Runnable syncTimes = () -> {
            boolean allDay = r.startMin == r.endMin;
            fromBtn.setText(S.g(S.lim_sched_from, Limits.fmtTime(r.startMin)));
            toBtn.setText(S.g(S.lim_sched_to, Limits.fmtTime(r.endMin)));
            fromBtn.setBackground(UI.round(allDay ? Pal.field : Pal.track, UI.R_CELL));
            toBtn.setBackground(UI.round(allDay ? Pal.field : Pal.track, UI.R_CELL));
            allDayBtn.setTextColor(allDay ? Pal.bg : Pal.fg);
            allDayBtn.setBackground(UI.round(allDay ? Pal.fg : Pal.track, UI.R_CELL));
        };

        for (TextView tv : new TextView[]{fromBtn, toBtn, allDayBtn}) {
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine();
            tv.setMinHeight(UI.dp(36));
            tv.setPadding(UI.dp(6), UI.dp(4), UI.dp(6), UI.dp(4));
        }

        UI.clk(fromBtn, v -> new TimePickerDialog(a, (tp, h, m) -> {
            r.startMin = h * 60 + m;
            if (r.startMin == r.endMin) r.endMin = (r.startMin + 60) % 1440;
            syncTimes.run();
        }, r.startMin / 60, r.startMin % 60, DateFormat.is24HourFormat(a)).show());

        UI.clk(toBtn, v -> new TimePickerDialog(a, (tp, h, m) -> {
            r.endMin = h * 60 + m;
            syncTimes.run();
        }, r.endMin / 60, r.endMin % 60, DateFormat.is24HourFormat(a)).show());

        UI.clk(allDayBtn, v -> { r.startMin = 0; r.endMin = 0; syncTimes.run(); });

        LinearLayout.LayoutParams flp = UI.lp(0, -2); flp.weight = 1;
        LinearLayout.LayoutParams tlp = UI.lp(0, -2); tlp.weight = 1; tlp.setMarginStart(UI.dp(6));
        LinearLayout.LayoutParams alp = UI.lp(0, -2); alp.weight = 0.85f; alp.setMarginStart(UI.dp(6));
        timeRow.addView(fromBtn, flp);
        timeRow.addView(toBtn, tlp);
        timeRow.addView(allDayBtn, alp);
        body.addView(timeRow, trp);
        syncTimes.run();
    }

    private static void saveAndPrompt(MainActivity a, Limits.Rule r) {
        Limits.save(a, r);
        if (r.hasEffect() && LockService.live == null && Sys.a11yLock(a)) {
            Sys.needA11y(a, false);
        }
    }

    private static void saveGroupAndPrompt(MainActivity a, Limits.Group g) {
        Limits.saveGroup(a, g);
        if (g.hasEffect() && LockService.live == null && Sys.a11yLock(a)) {
            Sys.needA11y(a, false);
        }
    }

    interface IntCb { void set(int v); }

    private static TextView chipPicker(MainActivity a, LinearLayout parent, int title, int[] labels,
            int sel, IntCb cb, boolean externalHighlight) {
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
                if (!externalHighlight) {
                    for (int j = 0; j < chips.length; j++) {
                        boolean on = j == idx;
                        chips[j].setTextColor(on ? Pal.bg : Pal.fg);
                        chips[j].setBackground(UI.round(on ? Pal.fg : Pal.track, UI.R_CELL));
                    }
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

    /** Crisp +/- stepper + 1-tap quick preset chips (replaces awkward SeekBars inside scrolling sheets). */
    private static View stepper(MainActivity a, int title, int cur, int min, int max, int step,
            String unit, boolean zeroOff, int[] presets, IntCb cb) {
        final int[] val = {Math.max(min, Math.min(max, cur))};
        LinearLayout box = UI.col(a);
        box.setPadding(0, UI.dp(14), 0, 0);

        LinearLayout top = UI.row(a);
        top.addView(UI.tv(a, S.g(title), UI.TS_ROW, Pal.fg), UI.lpw());

        LinearLayout ctrl = UI.row(a);
        ctrl.setGravity(Gravity.CENTER_VERTICAL);

        TextView minus = UI.tv(a, "−", 18, Pal.fg);
        minus.setTypeface(UI.tf, Typeface.BOLD);
        minus.setGravity(Gravity.CENTER);
        minus.setBackground(UI.round(Pal.track, UI.R_CELL));
        minus.setMinWidth(UI.dp(38));
        minus.setMinHeight(UI.dp(36));

        TextView valTv = UI.tv(a, "", UI.TS_ROW, Pal.fg);
        valTv.setTypeface(UI.tf, Typeface.BOLD);
        valTv.setGravity(Gravity.CENTER);
        valTv.setFontFeatureSettings("tnum");
        valTv.setMinWidth(UI.dp(52));

        TextView plus = UI.tv(a, "+", 18, Pal.fg);
        plus.setTypeface(UI.tf, Typeface.BOLD);
        plus.setGravity(Gravity.CENTER);
        plus.setBackground(UI.round(Pal.track, UI.R_CELL));
        plus.setMinWidth(UI.dp(38));
        plus.setMinHeight(UI.dp(36));

        ctrl.addView(minus, UI.lp(UI.dp(38), UI.dp(36)));
        ctrl.addView(valTv, UI.lp(-2, UI.dp(36)));
        ctrl.addView(plus, UI.lp(UI.dp(38), UI.dp(36)));
        top.addView(ctrl);
        box.addView(top);

        final TextView[] pChips = new TextView[presets.length];
        LinearLayout row = UI.row(a);
        LinearLayout.LayoutParams rp = UI.lp(-1, -2);
        rp.topMargin = UI.dp(8);

        final Runnable sync = () -> {
            int v = val[0];
            valTv.setText(zeroOff && v == 0 ? S.g(S.off) : v + unit);
            minus.setAlpha(v <= min ? 0.35f : 1f);
            plus.setAlpha(v >= max ? 0.35f : 1f);
            for (int i = 0; i < presets.length; i++) {
                boolean on = v == presets[i];
                pChips[i].setTextColor(on ? Pal.bg : Pal.fg);
                pChips[i].setBackground(UI.round(on ? Pal.fg : Pal.field, UI.R_CELL));
            }
        };

        for (int i = 0; i < presets.length; i++) {
            final int pv = presets[i];
            String lbl = zeroOff && pv == 0 ? S.g(S.off) : pv + unit;
            TextView c = UI.tv(a, lbl, UI.TS_CAPTION, Pal.fg);
            c.setGravity(Gravity.CENTER);
            c.setSingleLine();
            c.setMinHeight(UI.dp(32));
            c.setPadding(UI.dp(4), UI.dp(4), UI.dp(4), UI.dp(4));
            UI.clk(c, v -> { val[0] = pv; sync.run(); cb.set(pv); });
            pChips[i] = c;
            LinearLayout.LayoutParams lp = UI.lp(0, -2);
            lp.weight = 1;
            if (i > 0) lp.setMarginStart(UI.dp(5));
            row.addView(c, lp);
        }
        box.addView(row, rp);

        UI.clk(minus, v -> {
            if (val[0] <= min) return;
            val[0] = Math.max(min, val[0] - step);
            sync.run();
            cb.set(val[0]);
        });
        UI.clk(plus, v -> {
            if (val[0] >= max) return;
            val[0] = Math.min(max, val[0] + step);
            sync.run();
            cb.set(val[0]);
        });

        sync.run();
        return box;
    }
}
