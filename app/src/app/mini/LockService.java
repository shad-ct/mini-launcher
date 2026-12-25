 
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
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.TextView;

/** Optional. Locks the screen on double tap, enforces app limits via window-switch events, and shows a tiny floating countdown pill while in timed apps. */
public class LockService extends AccessibilityService {
    static LockService live;
    private static final String P_HUD_X = "lim_hud_x", P_HUD_Y = "lim_hud_y";
    private final Handler h = new Handler(Looper.getMainLooper());
    private Runnable kick, hudTick, pendingGate;
    private String curPkg, hudPkg, expectPkg, kickPkg;
    private long expectUntil, pendingGateUntil, kickStartElapsed, kickDurMs;
    private boolean scrOn, kickIsDaily;
    private int kickDailyMin;
    private TextView hudView;
    private WindowManager.LayoutParams hudLp;

    private final BroadcastReceiver scr = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                cancelKick();
                hideHud();
                Limits.flushActive(LockService.this);
                Limits.unlockOncePkg = null;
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
            Limits.unlockOncePkg = null;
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
            Limits.Rule r = Limits.get(this, pkg);
            if (r == null || !r.hasEffect()) { hideHud(); return; }
            Limits.Check ch = Limits.check(this, pkg, true);
            if (ch != null) {
                blockAndExit(pkg, ch.reason);
            } else {
                showHudIfTimed(pkg, r);
            }
            return;
        }

        cancelPendingGate();
        if (pkg.equals(expectPkg)) expectPkg = null;
        Limits.clearExpectLaunch(pkg);
        cancelKick();
        hideHud();
        Limits.flushActive(this);
        if (Limits.unlockOncePkg != null && !pkg.equals(Limits.unlockOncePkg)) {
            Limits.unlockOncePkg = null;
        }
        curPkg = pkg;

        Limits.Rule r = Limits.get(this, pkg);
        if (r == null || !r.hasEffect()) return;
        Limits.Check ch = Limits.check(this, pkg, true);
        if (ch != null) {
            blockAndExit(pkg, ch.reason);
            return;
        }
        Limits.startActive(this, pkg);
        schedule(pkg);
    }

    @Override public void onInterrupt() { }

    /** Closes the blocked app immediately (GLOBAL_ACTION_HOME) and opens GateActivity right on top of Home. */
    private void blockAndExit(String pkg, int reason) {
        cancelKick();
        cancelPendingGate();
        hideHud();
        Limits.flushActive(this);
        Limits.exitingPkg = pkg;
        Limits.exitingUntil = System.currentTimeMillis() + 1500L;
        curPkg = null;
        // Close the app immediately so even if GateActivity animates in slowly or is delayed, the app is gone.
        if (reason != Limits.REASON_GATE) {
            if (goHome()) {
                pendingGateUntil = System.currentTimeMillis() + 500L;
                pendingGate = () -> { pendingGate = null; pendingGateUntil = 0; showGate(pkg, reason, true); };
                h.postDelayed(pendingGate, 150L);
            } else {
                showGate(pkg, reason, false);
            }
        } else {
            showGate(pkg, reason, false);
        }
    }

    private void showGate(String pkg, int reason, boolean wentHome) {
        hideHud();
        try {
            startActivity(GateActivity.intent(this, pkg, Limits.appLabel(this, pkg), reason, null, null, null, wentHome));
        } catch (Exception ex) {
            android.util.Log.e("MiniLauncher", "showGate failed for " + pkg, ex);
        }
    }

    private void cancelKick() {
        if (kick != null) { h.removeCallbacks(kick); kick = null; }
        kickPkg = null;
        kickStartElapsed = 0;
        kickDurMs = 0;
        kickIsDaily = false;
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
        Limits.Rule rr = Limits.get(this, pkg);
        if (rr == null || !rr.hasEffect()) return;
        Limits.flushActive(this);
        long dailyLeft = rr.dailyMin > 0 ? rr.dailyMin * 60_000L - Limits.usedTodayMs(this, pkg) : Long.MAX_VALUE;
        boolean dailyElapsed = rr.dailyMin > 0 && (dailyLeft <= 1000L
                || (wasDaily && rr.dailyMin == targetDailyMin && durMs > 0 && elapsedKick + 1000L >= durMs));
        if (dailyElapsed) {
            Limits.ensureDailyReached(this, rr);
            Limits.clearUnlock(this, pkg);
            blockAndExit(pkg, Limits.REASON_DAILY);
        } else if (rr.sessionMin > 0) {
            Limits.clearUnlock(this, pkg);
            if (rr.cooldownMin > 0) {
                Limits.setCooldown(this, rr);
                blockAndExit(pkg, Limits.REASON_COOLDOWN);
            } else {
                blockAndExit(pkg, Limits.REASON_SESSION);
            }
        } else {
            Limits.startActive(this, pkg);
            schedule(pkg);
        }
    }

    private long remainingMs(String pkg, Limits.Rule r) {
        long now = System.currentTimeMillis();
        long dailyLeft = r.dailyMin > 0 ? Math.max(0, r.dailyMin * 60_000L - Limits.usedTodayMs(this, pkg)) : Long.MAX_VALUE;
        long elapsed = (pkg.equals(Limits.activePkg) && Limits.activeStartWall > 0) ? Math.max(0, now - Limits.activeStartWall) : 0L;
        long sessLeft = r.sessionMin > 0 ? Math.max(0, r.sessionMin * 60_000L - elapsed) : Long.MAX_VALUE;
        return Math.min(dailyLeft, sessLeft);
    }

    private void schedule(String pkg) {
        cancelKick();
        Limits.Rule r = Limits.get(this, pkg);
        if (r == null || !r.hasEffect()) { hideHud(); return; }
        Limits.startActive(this, pkg);
        long now = System.currentTimeMillis();
        long dailyLeft = r.dailyMin > 0 ? Math.max(0, r.dailyMin * 60_000L - Limits.usedTodayMs(this, pkg)) : Long.MAX_VALUE;
        long elapsed = (pkg.equals(Limits.activePkg) && Limits.activeStartWall > 0) ? Math.max(0, now - Limits.activeStartWall) : 0L;
        long sessLeft = r.sessionMin > 0 ? Math.max(0, r.sessionMin * 60_000L - elapsed) : Long.MAX_VALUE;
        long fire = Math.min(dailyLeft, sessLeft);
        if (fire == Long.MAX_VALUE) { hideHud(); return; }
        if (fire <= 0) { expire(pkg); return; }
        kickPkg = pkg;
        kickStartElapsed = SystemClock.elapsedRealtime();
        kickDurMs = fire;
        kickIsDaily = r.dailyMin > 0 && dailyLeft <= sessLeft;
        kickDailyMin = r.dailyMin;
        showHudIfTimed(pkg, r);
        kick = () -> {
            kick = null;
            expire(pkg);
        };
        h.postDelayed(kick, Math.max(100L, fire));
    }

    /** Shows a tiny draggable countdown pill via TYPE_ACCESSIBILITY_OVERLAY (zero extra permissions). */
    private void showHudIfTimed(String pkg, Limits.Rule r) {
        if (Build.VERSION.SDK_INT < 22 || (r.sessionMin <= 0 && r.dailyMin <= 0)) { hideHud(); return; }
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
        tv.setText(Limits.fmtDuration(remainingMs(pkg, r)));

        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        int defX = Math.max(UI.dp(12), sw - UI.dp(88));
        int defY = UI.dp(48);
        int savedX = Prefs.i(P_HUD_X, defX);
        int savedY = Prefs.i(P_HUD_Y, defY);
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
            @Override public boolean onTouch(View v, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        rx0 = ev.getRawX(); ry0 = ev.getRawY();
                        ox = lp.x; oy = lp.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = Math.max(0, Math.min(Math.max(0, sw - v.getWidth()), ox + Math.round(ev.getRawX() - rx0)));
                        lp.y = Math.max(UI.dp(16), Math.min(Math.max(UI.dp(16), sh - v.getHeight()), oy + Math.round(ev.getRawY() - ry0)));
                        try { wm.updateViewLayout(v, lp); } catch (Exception ignored) { }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        Prefs.put(P_HUD_X, lp.x);
                        Prefs.put(P_HUD_Y, lp.y);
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
                Limits.Rule rr = Limits.get(LockService.this, pkg);
                if (rr == null || !rr.hasEffect() || pkg.equals(GateActivity.showingPkg)) { hideHud(); return; }
                long left = remainingMs(pkg, rr);
                if (left == Long.MAX_VALUE) { hideHud(); return; }
                if (left <= 0) { expire(pkg); return; }
                hudView.setText(Limits.fmtDuration(left));
                hudView.setTextColor(left <= 30_000L ? 0xFFFF6E6E : Pal.fg);
                h.postDelayed(this, 1000L);
            }
        };
        h.postDelayed(hudTick, 1000L);
    }

    private void hideHud() {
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
