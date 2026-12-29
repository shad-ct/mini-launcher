 
package app.mini;

import android.app.DatePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.Calendar;

/** Two-tab settings (Launcher & Screen time) with no top back icon; swipe right or system back exits. */
final class SettingsScreen extends Screen {
    LinearLayout kids;
    private final ScrollView limSv;
    private final LinearLayout limBody;
    private final View limAdd;
    private final LinearLayout[] tabs = new LinearLayout[2];
    private final TextView[] tabLbls = new TextView[2];
    private final ImageView[] tabIcs = new ImageView[2];
    private int tab;

    SettingsScreen(MainActivity a) {
        super(a, S.menu_settings);
        bar.setVisibility(View.GONE);
        ((LinearLayout.LayoutParams) sv.getLayoutParams()).topMargin = UI.dp(12);
        direct(S.set_theme, new Act(7, a));
        direct(S.set_fonts, new Act(8, a));

        group(S.grp_home);
        Runnable ph = new Act(15, a);
        sub(S.set_home, new Act(9, a));
        tog(S.set_status, S.set_status_d, Prefs.STATUS_BAR, new Act(28, a));
        tog(S.h_time, S.h_time_d, Prefs.H_TIME, ph);
        tog(S.h_date, S.h_date_d, Prefs.H_DATE, ph);
        tog(S.h_day, S.h_day_d, Prefs.H_DAY, ph);
        tog(S.h_year, S.h_year_d, Prefs.H_YEAR, ph);
        tog(S.h_month, S.h_month_d, Prefs.H_MONTH, ph);
        tog(S.h_week, S.h_week_d, Prefs.H_WEEK, ph);
        tog(S.h_count, S.h_count_d, Prefs.H_COUNT, ph);
        sub(S.h_count_edit, () -> editCountdown(a));
        tog(S.h_stat, S.h_stat_d, Prefs.H_STAT, ph);
        tog(S.h_alarm, S.h_alarm_d, Prefs.H_ALARM, ph);
        tog(S.h_note, S.h_note_d, Prefs.H_NOTE, ph);
        sub(S.h_note_edit, () -> editNote(a));
        sub(S.h_arrange, () -> {
            a.pop(false);
            a.home.setArranging(true);
        });
        tog(S.h_batt, S.h_batt_d, Prefs.H_BATT, ph);
        tog(S.h_call, S.h_call_d, Prefs.H_CALL, ph);

        group(S.grp_wall);
        sub(S.wall_pick, () -> Wall.pick(a));
        sub(S.wall_live, this::openWallLive);
        sub(S.wall_clear, () -> { Wall.remove(a); if (a.wallView != null) Wall.apply(a, a.wallView); });

        group(S.grp_drawer);
        tog(S.set_grid, S.set_grid_d, Prefs.DRAWER_GRID, new Act(29, a));
        LinearLayout cols = sliderView(S.set_grid_cols, Prefs.DRAWER_COLS, 3, 6, 1, 4, "", new Act(13, a));
        cols.setPaddingRelative(UI.dp(UI.CARD_PAD), UI.dp(UI.ROW_PY), UI.dp(UI.CARD_PAD), UI.dp(UI.SP_1));
        child(cols);
        tog(S.set_icon_only, S.set_icon_only_d, Prefs.ICON_ONLY, new Act(29, a));
        tog(S.set_drawer_cards, S.set_drawer_cards_d, Prefs.DRAWER_CARDS, new Act(13, a));
        tog(S.set_auto, S.set_auto_d, Prefs.AUTO, null);
        tog(S.set_sbot, S.set_sbot_d, Prefs.S_BOT, new Act(13, a));
        tog(S.set_kb, S.set_kb_d, Prefs.KB_OPEN, null);
        tog(S.set_left, S.set_left_d, Prefs.LEFT, new Act(13, a));
        tog(S.set_idx, S.set_idx_d, Prefs.SHOW_IDX, new Act(13, a));
        tog(S.set_bact, S.set_bact_d, Prefs.B_ACT, null);
        tog(S.set_usage, S.set_usage_d, Prefs.USAGE, new Act(13, a));
        tog(S.set_recent, S.set_recent_d, Prefs.RECENT, new Act(14, a));
        tog(S.set_haptic, S.set_haptic_d, Prefs.HAPTIC, null);

        group(S.grp_gest);
        tog(S.set_shade, S.set_shade_d, Prefs.SHADE, null);
        tog(S.set_lock, S.set_lock_d, Prefs.LOCK, () -> {
            if (Prefs.b(Prefs.LOCK, true) && !Sys.lockReady(a)) {
                Prefs.put(Prefs.NO_LOCK, false);
                if (Sys.a11yLock(a)) Sys.needA11y(a, false);
                else if (!Sys.play(a)) Sys.needAdmin(a, false);
            }
        });
        tog(S.set_pinch, S.set_pinch_d, Prefs.PINCH, null);

        group(S.act_more);
        sub(S.menu_setup, new Act(4, a));
        sub(S.m_device, new Act(11, a));
        sub(S.set_hidden, new Act(5, a));
        sub(S.set_renamed, new Act(10, a));
        tog(S.set_icons, S.set_icons_d, Prefs.ICONS, new Act(29, a));
        tog(S.set_icon_mono, S.set_icon_mono_d, Prefs.ICON_MONO, new Act(29, a));
        sub(S.set_default, new Act(12, a));

        limSv = new ScrollView(a);
        fade(limSv);
        limBody = UI.col(a);
        limBody.setPadding(0, 0, 0, UI.dp(UI.SP_2));
        limSv.setClipToPadding(false);
        limSv.addView(limBody);
        LinearLayout.LayoutParams lsvp = UI.lp(-1, 0);
        lsvp.weight = 1;
        lsvp.topMargin = UI.dp(12);
        limSv.setVisibility(View.GONE);
        addView(limSv, lsvp);

        limAdd = LimitsScreen.addBar(a, this::refreshLimits);
        limAdd.setVisibility(View.GONE);
        addView(limAdd, UI.lp(-1, -2));
        buildTabs();
    }

    @Override void ins() {
        setPadding(Ins.l, Ins.t, Ins.r, Ins.b);
    }

    @Override void addBottomBack() { }

    private void buildTabs() {
        LinearLayout wrap = UI.col(a);
        wrap.setPadding(UI.dp(UI.CARD_M), UI.dp(8), UI.dp(UI.CARD_M), UI.dp(12));
        LinearLayout seg = UI.row(a);
        seg.setBackground(UI.round(Pal.surf, UI.R_CARD));
        seg.setPadding(UI.dp(4), UI.dp(4), UI.dp(4), UI.dp(4));
        int[] names = {S.tab_launcher, S.tab_screentime};
        int[] ics = {Ic.GEAR, Ic.CLOCK};
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            LinearLayout tabRow = UI.row(a);
            tabRow.setGravity(Gravity.CENTER);
            tabRow.setMinimumHeight(UI.dp(44));
            tabRow.setPadding(UI.dp(10), UI.dp(8), UI.dp(10), UI.dp(8));
            ImageView iv = UI.icon(a, ics[i], Pal.fg, 17);
            tabRow.addView(iv, UI.lp(UI.dp(17), UI.dp(17)));
            TextView tv = UI.tv(a, S.g(names[i]), UI.TS_ROW, Pal.fg);
            tv.setTypeface(UI.tf, Typeface.BOLD);
            tv.setSingleLine();
            tv.setPaddingRelative(UI.dp(7), 0, 0, 0);
            tabRow.addView(tv);
            UI.clk(tabRow, v -> setTab(idx));
            tabs[i] = tabRow;
            tabLbls[i] = tv;
            tabIcs[i] = iv;
            LinearLayout.LayoutParams tp = UI.lp(0, -2);
            tp.weight = 1;
            seg.addView(tabRow, tp);
        }
        wrap.addView(seg, UI.lp(-1, -2));
        addView(wrap, UI.lp(-1, -2));
        styleTabs();
    }

    private void styleTabs() {
        for (int i = 0; i < 2; i++) {
            boolean on = i == tab;
            int col = on ? Pal.bg : Pal.dim;
            tabLbls[i].setTextColor(col);
            tabIcs[i].setColorFilter(col);
            tabs[i].setBackground(on ? UI.round(Pal.fg, UI.R_CELL) : null);
        }
    }

    private void setTab(int idx) {
        if (tab == idx) return;
        tab = idx;
        styleTabs();
        boolean isLim = idx == 1;
        sv.setVisibility(isLim ? View.GONE : View.VISIBLE);
        limSv.setVisibility(isLim ? View.VISIBLE : View.GONE);
        limAdd.setVisibility(isLim ? View.VISIBLE : View.GONE);
        if (isLim) LimitsScreen.fill(a, limBody, this::refreshLimits);
    }

    private void refreshLimits() {
        if (tab == 1) LimitsScreen.fill(a, limBody, this::refreshLimits);
    }

    @Override void refresh() {
        if (tab == 1) LimitsScreen.fill(a, limBody, this::refreshLimits);
    }

    static void editNote(MainActivity a) {
        EditText e = new EditText(a);
        e.setHint(S.g(S.h_note_hint));
        e.setTypeface(UI.tf);
        e.setTextColor(Pal.fg);
        e.setHintTextColor(Pal.dim);
        String cur = Prefs.s(Prefs.H_NOTE_TXT);
        e.setText(cur == null ? "" : cur);
        e.setPadding(UI.dp(24), UI.dp(8), UI.dp(24), UI.dp(8));
        new BottomSheet(a).title(S.h_note_edit).view(e)
                .buttons(new CharSequence[] {S.g(S.cancel), S.g(S.ok)}, new Runnable[] {null, () -> {
                    Prefs.put(Prefs.H_NOTE_TXT, e.getText().toString().trim());
                    Prefs.put(Prefs.H_NOTE, true);
                    a.home.applyPrefs();
                }}).show();
    }

    static void editCountdown(MainActivity a) {
        EditText e = new EditText(a);
        e.setSingleLine();
        e.setHint(S.g(S.h_count_hint));
        e.setTypeface(UI.tf);
        e.setTextColor(Pal.fg);
        e.setHintTextColor(Pal.dim);
        String cur = Prefs.s(Prefs.H_COUNT_LBL);
        e.setText(cur == null ? "" : cur);
        e.setPadding(UI.dp(24), UI.dp(8), UI.dp(24), UI.dp(8));
        new BottomSheet(a).title(S.h_count_edit).view(e)
                .buttons(new CharSequence[] {S.g(S.cancel), S.g(S.ok)}, new Runnable[] {null, () -> {
                    Prefs.put(Prefs.H_COUNT_LBL, e.getText().toString().trim());
                    Calendar cal = Calendar.getInstance();
                    if (Prefs.p.contains(Prefs.H_COUNT_MS)) cal.setTimeInMillis(Prefs.p.getLong(Prefs.H_COUNT_MS, 0L));
                    else cal.set(cal.get(Calendar.YEAR) + 1, Calendar.JANUARY, 1);
                    new DatePickerDialog(a, (dp, y, m, d) -> {
                        Calendar pick = Calendar.getInstance();
                        pick.set(y, m, d, 0, 0, 0);
                        Prefs.p.edit().putLong(Prefs.H_COUNT_MS, pick.getTimeInMillis()).apply();
                        Prefs.put(Prefs.H_COUNT, true);
                        a.home.applyPrefs();
                    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
                }}).show();
    }

    private void openWallLive() {
        LinearLayout body = UI.col(a);
        body.addView(sliderView(S.wall_alpha, Prefs.WALL_ALPHA, 0, 100, 5, 100, "%", () -> {
            if (a.wallView != null) Wall.preview(a.wallView, Prefs.i(Prefs.WALL_ALPHA, 100), Prefs.i(Prefs.WALL_BLUR, 0));
        }));
        body.addView(sliderView(S.wall_blur, Prefs.WALL_BLUR, 0, 25, 1, 0, "", () -> {
            if (a.wallView == null) return;
            if (android.os.Build.VERSION.SDK_INT >= 31) Wall.preview(a.wallView, Prefs.i(Prefs.WALL_ALPHA, 100), Prefs.i(Prefs.WALL_BLUR, 0));
            else Wall.apply(a, a.wallView);
        }));
        a.openLive(liveCard(S.grp_wall, body));
    }

    private LinearLayout liveCard(int title, View content) {
        LinearLayout c = UI.col(a);
        c.setBackground(UI.box(Pal.surf & 0xE6FFFFFF, Pal.track, 1, UI.R_SHEET));
        c.setPadding(UI.dp(UI.CARD_PAD), UI.dp(12), UI.dp(UI.CARD_PAD), UI.dp(12));
        LinearLayout h = UI.row(a);
        TextView t = UI.tv(a, S.g(title), UI.TS_OPTION, Pal.fg);
        t.setTypeface(UI.tf, android.graphics.Typeface.BOLD);
        h.addView(t, UI.lpw());
        if (title == S.h_arrange) {
            TextView rst = UI.btn(a, S.g(S.reset), false);
            UI.clk(rst, v -> a.home.resetPos());
            LinearLayout.LayoutParams rp = UI.lp(-2, -2);
            rp.setMarginEnd(UI.dp(8));
            h.addView(rst, rp);
        }
        TextView done = UI.btn(a, S.g(S.done), true);
        UI.clk(done, v -> a.closeLive());
        h.addView(done, UI.lp(-2, -2));
        c.addView(h);
        if (content != null) c.addView(content);
        c.setClickable(true);
        return c;
    }

    LinearLayout card;

    LinearLayout newCard() {
        LinearLayout c = UI.col(a);
        c.setBackground(UI.round(Pal.surf, UI.R_CARD));
        LinearLayout.LayoutParams p = UI.lp(-1, -2);
        p.setMargins(UI.dp(UI.CARD_M), UI.dp(4), UI.dp(UI.CARD_M), UI.dp(4));
        body.addView(c, p);
        return c;
    }

    void direct(int title, Runnable go) {
        card = newCard();
        LinearLayout r = typeRow(title, UI.TS_OPTION);
        UI.chev(r, false);
        UI.clk(r, go);
    }

    void group(int title) {
        card = newCard();
        LinearLayout r = typeRow(title, UI.TS_OPTION);
        ImageView arrow = UI.chev(r, true);
        LinearLayout k = UI.col(a);
        k.setVisibility(View.GONE);
        kids = k;
        card.addView(k, UI.lp(-1, -2));
        UI.clk(r, v -> {
            boolean open = k.getVisibility() != View.VISIBLE;
            k.setVisibility(open ? View.VISIBLE : View.GONE);
            arrow.setRotation(open ? 180 : 0);
        });
    }

    LinearLayout typeRow(int title, float sp) {
        LinearLayout r = UI.item(a, S.g(title), null, sp, UI.CARD_PAD);
        UI.press(r);
        card.addView(r);
        return r;
    }

    void sub(int title, Runnable go) {
        LinearLayout r = UI.item(a, S.g(title), null, UI.TS_ROW, UI.CARD_PAD);
        UI.chev(r, false);
        UI.press(r);
        UI.clk(r, go);
        child(r);
    }

    private LinearLayout sliderView(int title, String key, int min, int max, int step, int def, String unit, Runnable after) {
        int cur = Math.max(min, Math.min(max, Prefs.i(key, def)));
        LinearLayout r = UI.col(a);
        r.setPadding(0, UI.dp(10), 0, UI.dp(2));
        LinearLayout h = UI.row(a);
        h.addView(UI.tv(a, S.g(title), UI.TS_ROW, Pal.fg), UI.lpw());
        TextView val = UI.tv(a, cur + unit, UI.TS_ROW, Pal.dim);
        h.addView(val);
        r.addView(h);
        SeekBar sb = seek(title, (max - min) / step, (cur - min) / step);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                int v = min + p * step;
                val.setText(v + unit);
                if (u) { Prefs.put(key, v); if (after != null) after.run(); }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        r.addView(sb, UI.lp(-1, -2));
        return r;
    }

    private SeekBar seek(int cd, int max, int progress) {
        SeekBar sb = new SeekBar(a);
        sb.setMax(max);
        sb.setProgress(progress);
        sb.setMinimumHeight(UI.dp(UI.ICON_TOUCH));
        sb.setPadding(0, 0, 0, 0);
        sb.setProgressTintList(ColorStateList.valueOf(Pal.fg));
        sb.setThumbTintList(ColorStateList.valueOf(Pal.fg));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(Pal.track));
        sb.setContentDescription(S.g(cd));
        return sb;
    }

    void tog(int title, int desc, String key, Runnable after) {
        LinearLayout r = UI.item(a, S.g(title), S.g(desc), UI.TS_ROW, UI.CARD_PAD);
        Toggle sw = new Toggle(a, Prefs.b(key, !Prefs.off(key)));
        UI.put(r, sw, UI.SWITCH_W, UI.SWITCH_H);
        UI.press(r);
        state(r, sw.on);
        UI.clk(r, v -> {
            sw.on = !sw.on;
            state(r, sw.on);
            Prefs.put(key, sw.on);
            sw.invalidate();
            if (after != null) after.run();
        });
        child(r);
    }

    void child(View r) {
        kids.addView(r, UI.lp(-1, -2));
    }
}
