 
package app.mini;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Optional. Locks the screen on double tap, enforces app limits via window-switch events, and shows a tiny floating countdown pill while in timed apps. */
public class LockService extends AccessibilityService {
    static LockService live;
    private static final String P_HUD_X = "lim_hud_x", P_HUD_Y = "lim_hud_y";
    private final Handler h = new Handler(Looper.getMainLooper());
    private Runnable kick, hudTick, pendingGate, toastClear;
    private String curPkg, hudPkg, expectPkg, kickPkg, kickSubj;
    private long expectUntil, pendingGateUntil, kickStartElapsed, kickDurMs;
    private boolean scrOn, kickIsDaily, kickIsSchedule;
    private int kickDailyMin;
    private TextView hudView, hudMenuTitle, hudQuitBtn, toastView;
    private LinearLayout hudMenu;
    private WindowManager.LayoutParams hudLp;

    private final BroadcastReceiver scr = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                cancelKick();
                hideHud();
                Limits.flushActive(LockService.this);
                Limits.unlockedOnce.clear();
                curPkg = null;
            }
        }
    };

    @Override protected void onServiceConnected() {
        Prefs.init(this);
        Pal.load(this);
        UI.init(this);
        Limits.ensureLoaded(this);
        live = this;
        sync();
    }

    @Override public boolean onUnbind(Intent i) {
        cleanup();
        return super.onUnbind(i);
    }

    @Override public void onDestroy() {
        cleanup();
        super.onDestroy();
    }

    private void cleanup() {
        cancelKick();
        cancelPendingGate();
        hideHud();
        hideToast();
        if (scrOn) {
            try { unregisterReceiver(scr); } catch (Exception ignored) { }
            scrOn = false;
        }
        Limits.flushActive(this);
        if (live == this) live = null;
    }

    private void cancelPendingGate() {
        if (pendingGate != null) { h.removeCallbacks(pendingGate); pendingGate = null; }
        pendingGateUntil = 0;
    }

    static boolean hasPendingGate() {
        LockService s = live;
        return s != null && s.pendingGate != null && System.currentTimeMillis() < s.pendingGateUntil;
    }

    static void expectLaunch(String pkg) {
        LockService s = live;
        if (s == null) return;
        s.cancelPendingGate();
        s.expectPkg = pkg;
        s.expectUntil = System.currentTimeMillis() + 3000L;
    }

    static void syncConfig() {
        LockService s = live;
        if (s != null) s.sync();
    }

    private void sync() {
        boolean active = Limits.hasActive(this);
        try {
            AccessibilityServiceInfo info = getServiceInfo();
            if (info != null) {
                info.eventTypes = active ? AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED : 0;
                info.notificationTimeout = 100;
                setServiceInfo(info);
            }
        } catch (Throwable ignored) { }
        if (active && !scrOn) {
            try { registerReceiver(scr, new IntentFilter(Intent.ACTION_SCREEN_OFF)); scrOn = true; }
            catch (Exception ignored) { }
        } else if (!active && scrOn) {
            try { unregisterReceiver(scr); } catch (Exception ignored) { }
            scrOn = false;
        }
        if (!active) {
            cancelKick();
            hideHud();
            Limits.flushActive(this);
            curPkg = null;
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (!Limits.hasActive(this)) return;
        CharSequence cs = e.getPackageName();
        if (cs == null) return;
        String pkg = cs.toString();
        if (Limits.isTransient(this, pkg)) return;

        if (pkg.equals(getPackageName())) {
            CharSequence cls = e.getClassName();
            String cn = cls == null ? "" : cls.toString();
            if (GateActivity.class.getName().equals(cn)) { cancelPendingGate(); hideHud(); return; }
            // Only real return to MainActivity ends a session; ignore our own TYPE_ACCESSIBILITY_OVERLAY TextView and transient views.
            if (!MainActivity.class.getName().equals(cn)) return;
            if ((expectPkg != null && System.currentTimeMillis() < expectUntil) || Limits.isExpectingLaunch()) return;
            expectPkg = null;
            Limits.clearExpectLaunch(null);
            cancelKick();
            hideHud();
            Limits.flushActive(this);
            Limits.unlockedOnce.clear();
            if (pendingGate == null) Limits.exitingUntil = 0;
            curPkg = null;
            return;
        }

        // During the brief goHome -> showGate handoff, ignore launcher/exit events so pendingGate is never cancelled.
        if (pendingGate != null && System.currentTimeMillis() < pendingGateUntil) return;

        if (pkg.equals(Limits.exitingPkg)) {
            if (System.currentTimeMillis() < Limits.exitingUntil) return;
            Limits.exitingPkg = null;
        }

        if (pkg.equals(curPkg)) {
            if (!Limits.hasAnyRuleForPkg(this, pkg)) { hideHud(); return; }
            Limits.Check ch = Limits.check(this, pkg, true);
            if (ch != null) {
                blockAndExit(pkg, ch.reason, ch.subj, ch.groupName);
            } else {
                showHudIfTimed(pkg);
            }
            return;
        }

        cancelPendingGate();
        if (pkg.equals(expectPkg)) expectPkg = null;
        Limits.clearExpectLaunch(pkg);
        cancelKick();
        hideHud();
        Limits.flushActive(this);
        if (!Limits.unlockedOnce.isEmpty()) {
            java.util.Iterator<String> it = Limits.unlockedOnce.iterator();
            while (it.hasNext()) {
                String u = it.next();
                if (!u.equals(pkg) && !(Limits.isGroupSubj(u) && Limits.groupContainsPkg(this, u, pkg))) {
                    it.remove();
                }
            }
        }
        curPkg = pkg;

        if (!Limits.hasAnyRuleForPkg(this, pkg)) return;
        Limits.Check ch = Limits.check(this, pkg, true);
        if (ch != null) {
            blockAndExit(pkg, ch.reason, ch.subj, ch.groupName);
            return;
        }
        Limits.startActive(this, pkg);
        schedule(pkg);
    }

    @Override public void onInterrupt() { }

    /** Closes the blocked app immediately (GLOBAL_ACTION_HOME) and opens GateActivity right on top of Home. */
    private void blockAndExit(String pkg, int reason, String subj, String groupName) {
        cancelKick();
        cancelPendingGate();
        hideHud();
        Limits.flushActive(this);
        Limits.exitingPkg = pkg;
        Limits.exitingUntil = System.currentTimeMillis() + 1500L;
        curPkg = null;
        if (reason != Limits.REASON_GATE) {
            if (goHome()) {
                pendingGateUntil = System.currentTimeMillis() + 500L;
                pendingGate = () -> { pendingGate = null; pendingGateUntil = 0; showGate(pkg, reason, subj, groupName, true); };
                h.postDelayed(pendingGate, 150L);
            } else {
                showGate(pkg, reason, subj, groupName, false);
            }
        } else {
            showGate(pkg, reason, subj, groupName, false);
        }
    }

    private void showGate(String pkg, int reason, String subj, String groupName, boolean wentHome) {
        hideHud();
        try {
            startActivity(GateActivity.intent(this, pkg, Limits.appLabel(this, pkg), reason, subj, groupName, null, null, null, wentHome));
        } catch (Exception ex) {
            android.util.Log.e("MiniLauncher", "showGate failed for " + pkg, ex);
        }
    }

    private void cancelKick() {
        if (kick != null) { h.removeCallbacks(kick); kick = null; }
        kickPkg = null;
        kickSubj = null;
        kickStartElapsed = 0;
        kickDurMs = 0;
        kickIsDaily = false;
        kickIsSchedule = false;
        kickDailyMin = 0;
    }

    static void scheduleFor(String pkg) {
        LockService s = live;
        if (s == null) return;
        s.curPkg = pkg;
        s.schedule(pkg);
    }

    static void onHomeResumed() {
        LockService s = live;
        if (s == null) return;
        if ((s.expectPkg != null && System.currentTimeMillis() < s.expectUntil) || Limits.isExpectingLaunch()) return;
        s.expectPkg = null;
        s.cancelKick();
        s.hideHud();
        s.curPkg = null;
    }

    private void expire(String pkg) {
        boolean sameKick = pkg.equals(kickPkg);
        boolean wasDaily = sameKick && kickIsDaily;
        boolean wasSched = sameKick && kickIsSchedule;
        String subj = sameKick && kickSubj != null ? kickSubj : Limits.governingSubj(this, pkg);
        int targetDailyMin = sameKick ? kickDailyMin : 0;
        long durMs = sameKick ? kickDurMs : 0L;
        long elapsedKick = sameKick && kickStartElapsed > 0 ? Math.max(0L, SystemClock.elapsedRealtime() - kickStartElapsed) : 0L;
        cancelKick();
        hideHud();
        if (!pkg.equals(curPkg) && !pkg.equals(Limits.activePkg)) return;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && !pm.isInteractive()) {
            Limits.flushActive(this);
            curPkg = null;
            return;
        }
        Limits.flushActive(this);
        if (wasSched) {
            Limits.Check ch = Limits.check(this, pkg, true);
            if (ch != null) {
                blockAndExit(pkg, ch.reason, ch.subj, ch.groupName);
                return;
            }
            Limits.startActive(this, pkg);
            schedule(pkg);
            return;
        }
        if (subj == null) subj = pkg;
        Limits.Rule rr = Limits.ruleForSubj(this, subj);
        String gname = Limits.groupNameForSubj(this, subj);
        if (rr == null || !rr.hasEffect()) {
            Limits.Check ch = Limits.check(this, pkg, true);
            if (ch != null) blockAndExit(pkg, ch.reason, ch.subj, ch.groupName);
            return;
        }
        long dailyCap = Limits.effectiveDailyMs(this, subj, rr);
        long dailyLeft = rr.dailyMin > 0 ? dailyCap - Limits.usedTodayForSubj(this, subj) : Long.MAX_VALUE;
        boolean dailyElapsed = rr.dailyMin > 0 && (dailyLeft <= 1000L
                || (wasDaily && rr.dailyMin == targetDailyMin && durMs > 0 && elapsedKick + 1000L >= durMs));
        if (dailyElapsed) {
            Limits.ensureDailyReached(this, subj, rr);
            Limits.clearSession(this, subj);
            Limits.clearUnlock(this, subj);
            blockAndExit(pkg, Limits.REASON_DAILY, subj, gname);
        } else if (rr.sessionMin > 0 || Limits.sessionBudgetMs(this, subj) > 0) {
            Limits.clearSession(this, subj);
            Limits.clearUnlock(this, subj);
            if (rr.cooldownMin > 0) {
                Limits.setCooldown(this, subj, rr);
                blockAndExit(pkg, Limits.REASON_COOLDOWN, subj, gname);
            } else {
                blockAndExit(pkg, Limits.REASON_SESSION, subj, gname);
            }
        } else {
            Limits.startActive(this, pkg);
            schedule(pkg);
        }
    }

    private void schedule(String pkg) {
        cancelKick();
        if (!Limits.hasAnyRuleForPkg(this, pkg)) { hideHud(); return; }
        Limits.startActive(this, pkg);
        String subj = Limits.governingSubj(this, pkg);
        long timerFire = subj != null ? Limits.remainingMsForSubj(this, subj) : Long.MAX_VALUE;
        long nextSched = Limits.nextScheduledInMs(this, pkg);
        long fire = Math.min(timerFire, nextSched);
        if (fire == Long.MAX_VALUE) { hideHud(); return; }
        if (fire <= 0) { expire(pkg); return; }
        kickPkg = pkg;
        kickSubj = subj;
        kickStartElapsed = SystemClock.elapsedRealtime();
        kickDurMs = fire;
        kickIsSchedule = nextSched < timerFire;
        Limits.Rule r = subj != null ? Limits.ruleForSubj(this, subj) : null;
        if (!kickIsSchedule && r != null && r.dailyMin > 0) {
            long dailyLeft = Math.max(0, Limits.effectiveDailyMs(this, subj, r) - Limits.usedTodayForSubj(this, subj));
            long budget = Limits.sessionBudgetMs(this, subj);
            long sessLeft = budget > 0 ? Math.max(0, budget - Limits.sessionUsedMs(this, subj)) : Long.MAX_VALUE;
            kickIsDaily = dailyLeft <= sessLeft;
            kickDailyMin = r.dailyMin;
        }
        showHudIfTimed(pkg);
        kick = () -> {
            kick = null;
            expire(pkg);
        };
        h.postDelayed(kick, Math.max(100L, fire));
    }

    /** Shows a tiny draggable & tappable countdown pill via TYPE_ACCESSIBILITY_OVERLAY (zero extra permissions). */
    private void showHudIfTimed(String pkg) {
        if (Build.VERSION.SDK_INT < 22) { hideHud(); return; }
        String subj = Limits.governingSubj(this, pkg);
        long initLeft = subj != null ? Limits.remainingMsForSubj(this, subj) : Long.MAX_VALUE;
        if (initLeft == Long.MAX_VALUE) { hideHud(); return; }
        if (pkg.equals(GateActivity.showingPkg)) { hideHud(); return; }
        if (hudView != null && pkg.equals(hudPkg)) return;
        hideHud();
        Prefs.init(this);
        Pal.load(this);
        UI.init(this);
        final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) return;

        TextView tv = new TextView(this);
        tv.setTypeface(UI.tf, Typeface.BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTextColor(Pal.fg);
        tv.setFontFeatureSettings("tnum");
        tv.setPadding(UI.dp(10), UI.dp(5), UI.dp(10), UI.dp(5));
        tv.setBackground(UI.box(Pal.surf & 0xE6FFFFFF, Pal.track, 1, 16));
        tv.setText(Limits.fmtDuration(initLeft));

        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        int defX = Math.max(UI.dp(12), sw - UI.dp(88));
        int defY = UI.dp(48);
        int savedX = Prefs.i(P_HUD_X, defX);
        int savedY = Prefs.i(P_HUD_Y, defY);
        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = Math.max(0, Math.min(Math.max(0, sw - UI.dp(40)), savedX));
        lp.y = Math.max(UI.dp(20), Math.min(Math.max(UI.dp(20), sh - UI.dp(48)), savedY));

        tv.setOnTouchListener(new View.OnTouchListener() {
            float rx0, ry0;
            int ox, oy;
            boolean moved;
            @Override public boolean onTouch(View v, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        rx0 = ev.getRawX(); ry0 = ev.getRawY();
                        ox = lp.x; oy = lp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = ev.getRawX() - rx0, dy = ev.getRawY() - ry0;
                        if (!moved && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                            moved = true;
                            hideHudMenu();
                        }
                        if (moved) {
                            lp.x = Math.max(0, Math.min(Math.max(0, sw - v.getWidth()), ox + Math.round(dx)));
                            lp.y = Math.max(UI.dp(16), Math.min(Math.max(UI.dp(16), sh - v.getHeight()), oy + Math.round(dy)));
                            try { wm.updateViewLayout(v, lp); } catch (Exception ignored) { }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (moved) {
                            Prefs.put(P_HUD_X, lp.x);
                            Prefs.put(P_HUD_Y, lp.y);
                        } else if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                            UI.tick(v);
                            toggleHudMenu(pkg);
                        }
                        return true;
                }
                return false;
            }
        });

        try {
            wm.addView(tv, lp);
            hudView = tv;
            hudLp = lp;
            hudPkg = pkg;
        } catch (Throwable ignored) { return; }

        hudTick = new Runnable() {
            @Override public void run() {
                if (hudView == null || !pkg.equals(hudPkg)) return;
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                if (pm != null && !pm.isInteractive()) { hideHud(); return; }
                if (!Limits.hasAnyRuleForPkg(LockService.this, pkg) || pkg.equals(GateActivity.showingPkg)) { hideHud(); return; }
                String sub = Limits.governingSubj(LockService.this, pkg);
                if (sub == null) { hideHud(); return; }
                Limits.Rule rr = Limits.ruleForSubj(LockService.this, sub);
                long left = Limits.remainingMsForSubj(LockService.this, sub);
                if (left == Long.MAX_VALUE) { hideHud(); return; }
                if (left <= 0) { expire(pkg); return; }
                hudView.setText(Limits.fmtDuration(left));
                hudView.setTextColor(left <= 30_000L ? 0xFFFF6E6E : Pal.fg);
                updateHudMenuText(sub, rr, left);
                h.postDelayed(this, 1000L);
            }
        };
        h.postDelayed(hudTick, 1000L);
    }

    private void updateHudMenuText(String subj, Limits.Rule r, long left) {
        if (hudMenu == null || hudMenuTitle == null || hudQuitBtn == null) return;
        String dur = Limits.fmtDuration(left);
        String gname = Limits.groupNameForSubj(this, subj);
        hudMenuTitle.setText(gname != null ? gname + " • " + S.g(S.lim_pill_left, dur) : S.g(S.lim_pill_left, dur));
        if (r != null && r.sessionMin > 0 && left > 0) {
            hudQuitBtn.setText(S.g(S.lim_quit_now, dur));
        } else if (left > 0) {
            hudQuitBtn.setText(S.g(S.lim_quit_now_left, dur));
        } else {
            hudQuitBtn.setText(S.g(S.lim_quit_now_plain));
        }
    }

    private void toggleHudMenu(String pkg) {
        if (hudMenu != null) { hideHudMenu(); return; }
        String subj = Limits.governingSubj(this, pkg);
        Limits.Rule r = subj != null ? Limits.ruleForSubj(this, subj) : null;
        if (r == null || hudLp == null || hudView == null) return;
        final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) return;

        Pal.load(this);
        UI.init(this);
        long left = Limits.remainingMsForSubj(this, subj);
        if (left == Long.MAX_VALUE) left = 0L;

        LinearLayout card = UI.col(this);
        card.setBackground(UI.box(Pal.surf, Pal.track, 1, 14));
        card.setPadding(UI.dp(14), UI.dp(12), UI.dp(14), UI.dp(10));
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = UI.tv(this, "", UI.TS_CAPTION, Pal.dim);
        title.setTypeface(UI.tf, Typeface.BOLD);
        title.setFontFeatureSettings("tnum");
        title.setPadding(0, 0, 0, UI.dp(8));
        card.addView(title);

        TextView quit = UI.btn(this, "", true);
        quit.setFontFeatureSettings("tnum");
        quit.setMinWidth(UI.dp(168));
        UI.clk(quit, () -> quitEarly(pkg));
        card.addView(quit, UI.lp(-1, -2));

        TextView keep = UI.btn(this, S.g(S.lim_keep_using), false);
        UI.clk(keep, this::hideHudMenu);
        LinearLayout.LayoutParams kp = UI.lp(-1, -2);
        kp.topMargin = UI.dp(4);
        card.addView(keep, kp);

        card.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                hideHudMenu();
                return true;
            }
            return false;
        });

        hudMenu = card;
        hudMenuTitle = title;
        hudQuitBtn = quit;
        updateHudMenuText(subj, r, left);

        card.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int cw = card.getMeasuredWidth();
        int ch = card.getMeasuredHeight();
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        int px = hudLp.x, py = hudLp.y;
        int pw = Math.max(hudView.getWidth(), UI.dp(56));
        int ph = Math.max(hudView.getHeight(), UI.dp(28));

        WindowManager.LayoutParams mlp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        mlp.gravity = Gravity.TOP | Gravity.LEFT;
        mlp.x = Math.max(UI.dp(10), Math.min(Math.max(UI.dp(10), sw - cw - UI.dp(10)), px + pw - cw));
        int below = py + ph + UI.dp(8);
        mlp.y = (below + ch < sh - UI.dp(24)) ? below : Math.max(UI.dp(24), py - ch - UI.dp(8));

        try { wm.addView(card, mlp); }
        catch (Throwable ignored) {
            hudMenu = null;
            hudMenuTitle = null;
            hudQuitBtn = null;
        }
    }

    private void hideHudMenu() {
        if (hudMenu != null) {
            try {
                WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
                if (wm != null) wm.removeView(hudMenu);
            } catch (Throwable ignored) { }
            hudMenu = null;
            hudMenuTitle = null;
            hudQuitBtn = null;
        }
    }

    private void quitEarly(String pkg) {
        cancelKick();
        cancelPendingGate();
        hideHud();
        String subj = Limits.governingSubj(this, pkg);
        Limits.Rule r = subj != null ? Limits.ruleForSubj(this, subj) : null;
        long saved = Limits.quitAndBank(this, pkg);
        Limits.exitingPkg = pkg;
        Limits.exitingUntil = System.currentTimeMillis() + 1500L;
        curPkg = null;

        String msg;
        if (r != null && r.sessionMin > 0 && saved > 0) {
            msg = S.g(S.lim_quit_saved, Limits.fmtDuration(saved), Math.max(r.cooldownMin, 1));
        } else if (saved > 0) {
            msg = S.g(S.lim_quit_left, Limits.fmtDuration(saved));
        } else {
            msg = S.g(S.lim_quit_done);
        }

        if (!goHome()) {
            try {
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) { }
        }
        showToast(msg);
    }

    private void showToast(CharSequence msg) {
        hideToast();
        if (Build.VERSION.SDK_INT < 22) return;
        final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) return;
        TextView tv = new TextView(this);
        tv.setTypeface(UI.tf, Typeface.BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTextColor(Pal.fg);
        tv.setText(msg);
        tv.setPadding(UI.dp(16), UI.dp(10), UI.dp(16), UI.dp(10));
        tv.setBackground(UI.box(Pal.surf, Pal.track, 1, 20));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.y = UI.dp(64);
        try {
            wm.addView(tv, lp);
            toastView = tv;
            toastClear = this::hideToast;
            h.postDelayed(toastClear, 2600L);
        } catch (Throwable ignored) { }
    }

    private void hideToast() {
        if (toastClear != null) { h.removeCallbacks(toastClear); toastClear = null; }
        if (toastView != null) {
            try {
                WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
                if (wm != null) wm.removeView(toastView);
            } catch (Throwable ignored) { }
            toastView = null;
        }
    }

    private void hideHud() {
        hideHudMenu();
        if (hudTick != null) { h.removeCallbacks(hudTick); hudTick = null; }
        if (hudView != null) {
            try {
                WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
                if (wm != null) wm.removeView(hudView);
            } catch (Throwable ignored) { }
            hudView = null;
            hudLp = null;
            hudPkg = null;
        }
    }

    /** Sends the user to Home (used when dismissing a system-wide block screen). */
    static boolean goHome() {
        LockService s = live;
        if (s == null) return false;
        try { return s.performGlobalAction(GLOBAL_ACTION_HOME); }
        catch (Throwable ignored) { return false; }
    }

    /** True when the service is connected and the lock action was sent. */
    static boolean lock() {
        LockService s = live;
        if (s == null || android.os.Build.VERSION.SDK_INT < 28) return false;
        try { return s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN); }
        catch (Throwable ignored) { return false; }
    }
}
