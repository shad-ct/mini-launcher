 
package app.mini;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.UserHandle;
import android.provider.Settings;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Per-app limits, gate rules, cooldowns, grace unlocks, and today's tracked usage. */
final class Limits {
    static final int GATE_NONE = 0, GATE_WAIT = 1, GATE_MATH = 2, GATE_HARD = 3, GATE_RANDOM = 4;
    static final int UNLOCK_ONCE = 0, UNLOCK_GRACE = 1;
    static final int REASON_GATE = 0, REASON_DAILY = 1, REASON_COOLDOWN = 2, REASON_SESSION = 3, REASON_HARD = 4;
    static final int BONUS_MIN = 3;
    static final long MAX_BANK_MS = 60 * 60_000L;

    private static final String P_RULE = "lim:", P_DAY = "lim_day", P_USED = "lim_u:",
            P_COOL = "lim_c:", P_GRACE = "lim_g:", P_SESS = "lim_s:", P_SESS_AT = "lim_sa:",
            P_SESS_BUDGET = "lim_sb:", P_BANK = "lim_bk:", P_QUIT_AT = "lim_qa:", P_DAILY_EXT = "lim_de:";
    private static final Random RNG = new Random();

    static final class Rule {
        final String pkg;
        boolean on = true;
        int gate = GATE_WAIT;       // GATE_*
        int waitSec = 10;           // 5..120
        int diff = 1;               // 0=easy, 1=medium, 2=hard
        int sessionMin = 0;         // 0=off, 1..120
        int cooldownMin = 0;        // 0=off, 1..120
        int dailyMin = 0;           // 0=off, 1..480
        int unlockMode = UNLOCK_ONCE;
        int graceMin = 5;           // 1..60

        Rule(String pkg) { this.pkg = pkg; }

        String pack() {
            return (on ? 1 : 0) + "," + gate + "," + waitSec + "," + diff + ","
                    + sessionMin + "," + cooldownMin + "," + dailyMin + ","
                    + unlockMode + "," + graceMin;
        }

        static Rule parse(String pkg, String raw) {
            Rule r = new Rule(pkg);
            if (raw == null || raw.isEmpty()) return r;
            try {
                String[] p = raw.split(",");
                if (p.length > 0) r.on = !"0".equals(p[0]);
                if (p.length > 1) r.gate = clamp(Integer.parseInt(p[1]), 0, 4);
                if (p.length > 2) r.waitSec = clamp(Integer.parseInt(p[2]), 5, 120);
                if (p.length > 3) r.diff = clamp(Integer.parseInt(p[3]), 0, 2);
                if (p.length > 4) r.sessionMin = clamp(Integer.parseInt(p[4]), 0, 120);
                if (p.length > 5) r.cooldownMin = clamp(Integer.parseInt(p[5]), 0, 120);
                if (p.length > 6) r.dailyMin = clamp(Integer.parseInt(p[6]), 0, 480);
                if (p.length > 7) r.unlockMode = clamp(Integer.parseInt(p[7]), 0, 1);
                if (p.length > 8) r.graceMin = clamp(Integer.parseInt(p[8]), 1, 60);
            } catch (Exception ignored) { }
            return r;
        }

        boolean hasEffect() {
            return on && (gate != GATE_NONE || sessionMin > 0 || dailyMin > 0);
        }

        String summary() {
            StringBuilder sb = new StringBuilder();
            if (!on) return S.g(S.lim_paused);
            if (gate == GATE_HARD) return S.g(S.lim_g_hard);
            switch (gate) {
                case GATE_WAIT: sb.append(S.g(S.lim_wait_s, waitSec)); break;
                case GATE_MATH: sb.append(S.g(S.lim_g_math)); break;
                case GATE_RANDOM: sb.append(S.g(S.lim_g_rand)); break;
                default: break;
            }
            if (sessionMin > 0) {
                if (sb.length() > 0) sb.append(" • ");
                sb.append(S.g(S.lim_sess_s, sessionMin));
            }
            if (cooldownMin > 0 && sessionMin > 0) {
                sb.append(" / ").append(S.g(S.lim_cool_s, cooldownMin));
            }
            if (dailyMin > 0) {
                if (sb.length() > 0) sb.append(" • ");
                sb.append(S.g(S.lim_day_s, dailyMin));
            }
            if (sb.length() == 0) return S.g(S.lim_g_none);
            return sb.toString();
        }
    }

    static final class Check {
        final int reason;
        final long waitMs;
        Check(int reason, long waitMs) { this.reason = reason; this.waitMs = waitMs; }
    }

    private static volatile boolean loaded;
    private static int dayKey;
    private static final Map<String, Rule> rules = new HashMap<>();
    private static final Map<String, Long> localUsed = new HashMap<>();
    private static final Map<String, Long> sysUsed = new HashMap<>();
    private static long sysUsedAt;

    /** Transient foreground session state (same process across MainActivity, GateActivity, LockService). */
    static String unlockOncePkg;
    static String exitingPkg;
    static long exitingUntil;
    static String expectPkg;
    static long expectUntil;
    static String activePkg;
    static long activeStartWall;

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private static int todayKey() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH);
    }

    static synchronized void ensureLoaded(Context c) {
        Prefs.init(c);
        int today = todayKey();
        if (!loaded) {
            rules.clear();
            for (String pkg : Prefs.set(Prefs.LIMITS)) {
                rules.put(pkg, Rule.parse(pkg, Prefs.s(P_RULE + pkg)));
            }
            dayKey = Prefs.i(P_DAY, 0);
            loaded = true;
        }
        if (dayKey != today) {
            dayKey = today;
            Prefs.put(P_DAY, today);
            localUsed.clear();
            sysUsed.clear();
            sysUsedAt = 0;
            android.content.SharedPreferences.Editor ed = Prefs.p.edit();
            for (String k : Prefs.p.getAll().keySet()) {
                if (k.startsWith(P_USED) || k.startsWith(P_SESS) || k.startsWith(P_SESS_AT)
                        || k.startsWith(P_SESS_BUDGET) || k.startsWith(P_BANK)
                        || k.startsWith(P_QUIT_AT) || k.startsWith(P_DAILY_EXT)) ed.remove(k);
            }
            ed.apply();
        }
    }

    static boolean isProtected(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty()) return true;
        if (pkg.equals(c.getPackageName()) || pkg.equals("android") || pkg.equals("com.android.systemui")) return true;
        if (pkg.equals("com.android.settings")) return true;
        try {
            Intent dial = new Intent(Intent.ACTION_DIAL);
            ComponentName dc = dial.resolveActivity(c.getPackageManager());
            if (dc != null && pkg.equals(dc.getPackageName())) return true;
        } catch (Exception ignored) { }
        return false;
    }

    static synchronized boolean hasActive(Context c) {
        ensureLoaded(c);
        for (Rule r : rules.values()) if (r.hasEffect()) return true;
        return false;
    }

    static synchronized Rule get(Context c, String pkg) {
        ensureLoaded(c);
        return rules.get(pkg);
    }

    static synchronized java.util.List<Rule> all(Context c) {
        ensureLoaded(c);
        return new java.util.ArrayList<>(rules.values());
    }

    static synchronized void save(Context c, Rule r) {
        ensureLoaded(c);
        if (isProtected(c, r.pkg)) return;
        Rule prev = rules.get(r.pkg);
        rules.put(r.pkg, r);
        Prefs.toggle(Prefs.LIMITS, r.pkg, true);
        Prefs.put(P_RULE + r.pkg, r.pack());
        if (prev == null || prev.sessionMin != r.sessionMin) {
            clearSession(c, r.pkg);
            Prefs.p.edit().remove(P_BANK + r.pkg).apply();
        }
        if (prev != null && prev.dailyMin != r.dailyMin) {
            Prefs.p.edit().remove(P_DAILY_EXT + r.pkg).apply();
        }
        LockService.syncConfig();
    }

    static synchronized void remove(Context c, String pkg) {
        ensureLoaded(c);
        rules.remove(pkg);
        Prefs.toggle(Prefs.LIMITS, pkg, false);
        Prefs.p.edit().remove(P_RULE + pkg).remove(P_COOL + pkg).remove(P_GRACE + pkg)
                .remove(P_USED + pkg).remove(P_SESS + pkg).remove(P_SESS_AT + pkg)
                .remove(P_SESS_BUDGET + pkg).remove(P_BANK + pkg)
                .remove(P_QUIT_AT + pkg).remove(P_DAILY_EXT + pkg).apply();
        localUsed.remove(pkg);
        if (pkg.equals(unlockOncePkg)) unlockOncePkg = null;
        if (pkg.equals(activePkg)) { activePkg = null; activeStartWall = 0; }
        LockService.syncConfig();
    }

    /** Clears transient state when the user leaves a limited app or turns the screen off. */
    static synchronized void flushActive(Context c) {
        ensureLoaded(c);
        if (activePkg != null && activeStartWall > 0) {
            long now = System.currentTimeMillis();
            long dt = Math.max(0, now - activeStartWall);
            if (dt > 0 && dt < 6 * 3600_000L) {
                addUsed(c, activePkg, dt);
                Rule r = rules.get(activePkg);
                if (r != null && (r.sessionMin > 0 || Prefs.p.getLong(P_SESS_BUDGET + activePkg, 0L) > 0)) {
                    long prev = Prefs.p.getLong(P_SESS + activePkg, 0L);
                    Prefs.p.edit().putLong(P_SESS + activePkg, prev + dt).putLong(P_SESS_AT + activePkg, now).apply();
                }
            }
        }
        activePkg = null;
        activeStartWall = 0;
    }

    /** Resets an expired break window; if the user voluntarily tapped Quit now, folds unused time into the bank. */
    private static void maybeResetSession(Context c, Rule r, long now) {
        if (r == null) return;
        String pkg = r.pkg;
        long leftAt = Prefs.p.getLong(P_SESS_AT + pkg, 0L);
        if (leftAt <= 0) return;
        long resetGap = Math.max(r.cooldownMin, 1) * 60_000L;
        if (now < leftAt || now - leftAt >= resetGap) {
            long quitAt = Prefs.p.getLong(P_QUIT_AT + pkg, 0L);
            if (quitAt > 0 && r.sessionMin > 0) {
                long prevBudget = Prefs.p.getLong(P_SESS_BUDGET + pkg, r.sessionMin * 60_000L);
                long prevUsed = Prefs.p.getLong(P_SESS + pkg, 0L);
                long leftover = Math.max(0L, prevBudget - prevUsed);
                if (leftover > 0) {
                    long curBank = Prefs.p.getLong(P_BANK + pkg, 0L);
                    long nextBank = Math.min(MAX_BANK_MS, curBank + leftover);
                    Prefs.p.edit().putLong(P_BANK + pkg, nextBank).apply();
                }
            }
            clearSession(c, pkg);
        }
    }

    static synchronized void startActive(Context c, String pkg) {
        ensureLoaded(c);
        if (pkg.equals(activePkg) && activeStartWall > 0) return;
        flushActive(c);
        Rule r = rules.get(pkg);
        long now = System.currentTimeMillis();
        if (r != null) {
            maybeResetSession(c, r, now);
            // Active resume clears the quit flag so saved time isn't double-displayed while running.
            if (Prefs.p.getLong(P_QUIT_AT + pkg, 0L) > 0) {
                Prefs.p.edit().remove(P_QUIT_AT + pkg).apply();
            }
            if (r.sessionMin > 0 && Prefs.p.getLong(P_SESS_BUDGET + pkg, 0L) <= 0) {
                long bank = Prefs.p.getLong(P_BANK + pkg, 0L);
                long budget = r.sessionMin * 60_000L + Math.min(MAX_BANK_MS, bank);
                Prefs.p.edit().putLong(P_SESS_BUDGET + pkg, budget).remove(P_BANK + pkg).apply();
            }
        }
        activePkg = pkg;
        activeStartWall = now;
    }

    static synchronized long sessionBudgetMs(Context c, String pkg) {
        ensureLoaded(c);
        long b = Prefs.p.getLong(P_SESS_BUDGET + pkg, 0L);
        if (b > 0) return b;
        Rule r = rules.get(pkg);
        return r != null && r.sessionMin > 0 ? r.sessionMin * 60_000L : 0L;
    }

    static synchronized long sessionUsedMs(Context c, String pkg) {
        ensureLoaded(c);
        Rule r = rules.get(pkg);
        long activeBudget = Prefs.p.getLong(P_SESS_BUDGET + pkg, 0L);
        if (r == null || (r.sessionMin <= 0 && activeBudget <= 0)) return 0L;
        long now = System.currentTimeMillis();
        if (pkg.equals(activePkg) && activeStartWall > 0) {
            return Prefs.p.getLong(P_SESS + pkg, 0L) + Math.max(0L, now - activeStartWall);
        }
        maybeResetSession(c, r, now);
        return Prefs.p.getLong(P_SESS + pkg, 0L);
    }

    static synchronized void clearSession(Context c, String pkg) {
        ensureLoaded(c);
        Prefs.p.edit().remove(P_SESS + pkg).remove(P_SESS_AT + pkg)
                .remove(P_SESS_BUDGET + pkg).remove(P_QUIT_AT + pkg).apply();
    }

    /** Daily limit including any extra minutes earned from solving chess puzzles today. */
    static synchronized long effectiveDailyMs(Context c, Rule r) {
        ensureLoaded(c);
        if (r == null || r.dailyMin <= 0) return Long.MAX_VALUE;
        return r.dailyMin * 60_000L + Prefs.p.getLong(P_DAILY_EXT + r.pkg, 0L);
    }

    /** Total remaining time for the currently running limited app (min of session/bonus and daily). */
    static synchronized long remainingMs(Context c, String pkg) {
        ensureLoaded(c);
        Rule r = rules.get(pkg);
        if (r == null) return Long.MAX_VALUE;
        long dailyLeft = r.dailyMin > 0 ? Math.max(0L, effectiveDailyMs(c, r) - usedTodayMs(c, pkg)) : Long.MAX_VALUE;
        long budget = sessionBudgetMs(c, pkg);
        long sessLeft = budget > 0 ? Math.max(0L, budget - sessionUsedMs(c, pkg)) : Long.MAX_VALUE;
        return Math.min(dailyLeft, sessLeft);
    }

    /** Saved unused time ready to roll into the next session (including pending quit-early remainder). */
    static synchronized long savedBankMs(Context c, String pkg) {
        ensureLoaded(c);
        Rule r = rules.get(pkg);
        if (r == null || r.sessionMin <= 0) return 0L;
        long total = Prefs.p.getLong(P_BANK + pkg, 0L);
        long quitAt = Prefs.p.getLong(P_QUIT_AT + pkg, 0L);
        if (quitAt > 0) {
            long prevBudget = Prefs.p.getLong(P_SESS_BUDGET + pkg, r.sessionMin * 60_000L);
            long prevUsed = Prefs.p.getLong(P_SESS + pkg, 0L);
            total += Math.max(0L, prevBudget - prevUsed);
        }
        if (r.dailyMin > 0) {
            long dailyLeft = Math.max(0L, effectiveDailyMs(c, r) - usedTodayMs(c, pkg));
            total = Math.min(total, dailyLeft);
        }
        return Math.min(MAX_BANK_MS, total);
    }

    /**
     * Voluntarily ends the active session when the user clicks "Quit now" on the timer pill.
     * For session-limited apps, marks the unused remainder so it folds into the next session bank
     * after the break window (preventing rapid quit/reopen farming while honoring unused time).
     * Returns the remaining time preserved (ms).
     */
    static synchronized long quitAndBank(Context c, String pkg) {
        ensureLoaded(c);
        flushActive(c);
        Rule r = rules.get(pkg);
        if (r == null) return 0L;
        long now = System.currentTimeMillis();
        long left = remainingMs(c, pkg);
        if (left == Long.MAX_VALUE) left = 0L;
        if (r.sessionMin > 0) {
            if (Prefs.p.getLong(P_SESS_BUDGET + pkg, 0L) <= 0) {
                long bank = Prefs.p.getLong(P_BANK + pkg, 0L);
                Prefs.p.edit().putLong(P_SESS_BUDGET + pkg, r.sessionMin * 60_000L + Math.min(MAX_BANK_MS, bank))
                        .remove(P_BANK + pkg).apply();
            }
            Prefs.p.edit().putLong(P_QUIT_AT + pkg, now).putLong(P_SESS_AT + pkg, now).apply();
        } else {
            clearSession(c, pkg);
        }
        clearUnlock(c, pkg);
        return left;
    }

    /** Grants bonus minutes after solving the mini chess puzzle (works for session, cooldown, and daily blocks). */
    static synchronized void grantBonus(Context c, String pkg, int minutes) {
        ensureLoaded(c);
        Rule r = rules.get(pkg);
        if (r == null) return;
        long bonusMs = Math.max(1, minutes) * 60_000L;
        clearCooldown(c, pkg);
        clearSession(c, pkg);
        if (r.dailyMin > 0) {
            long dLeft = Math.max(0L, effectiveDailyMs(c, r) - usedTodayMs(c, pkg));
            if (dLeft < bonusMs) {
                long ext = Prefs.p.getLong(P_DAILY_EXT + pkg, 0L);
                Prefs.p.edit().putLong(P_DAILY_EXT + pkg, ext + (bonusMs - dLeft)).apply();
            }
        }
        Prefs.p.edit().putLong(P_SESS_BUDGET + pkg, bonusMs).apply();
    }

    static synchronized void addUsed(Context c, String pkg, long ms) {
        ensureLoaded(c);
        long prev = localUsed.containsKey(pkg) ? localUsed.get(pkg) : Prefs.p.getLong(P_USED + pkg, 0L);
        long next = prev + ms;
        localUsed.put(pkg, next);
        Prefs.p.edit().putLong(P_USED + pkg, next).apply();
    }

    static synchronized void ensureDailyReached(Context c, Rule r) {
        ensureLoaded(c);
        if (r == null || r.dailyMin <= 0) return;
        long target = effectiveDailyMs(c, r);
        long prev = localUsed.containsKey(r.pkg) ? localUsed.get(r.pkg) : Prefs.p.getLong(P_USED + r.pkg, 0L);
        if (prev < target) {
            localUsed.put(r.pkg, target);
            Prefs.p.edit().putLong(P_USED + r.pkg, target).apply();
        }
    }

    /** Today's used ms: max of local tracked time and UsageStatsManager (when granted). */
    static synchronized long usedTodayMs(Context c, String pkg) {
        ensureLoaded(c);
        long loc = localUsed.containsKey(pkg) ? localUsed.get(pkg) : Prefs.p.getLong(P_USED + pkg, 0L);
        if (pkg.equals(activePkg) && activeStartWall > 0) {
            loc += Math.max(0, System.currentTimeMillis() - activeStartWall);
        }
        long sys = readSysUsed(c, pkg);
        return Math.max(loc, sys);
    }

    private static long readSysUsed(Context c, String pkg) {
        if (!Sys.usageOk(c)) return 0L;
        long now = System.currentTimeMillis();
        if (now - sysUsedAt > 15_000L) {
            refreshSysUsed(c, now);
        }
        Long v = sysUsed.get(pkg);
        return v == null ? 0L : v;
    }

    private static void refreshSysUsed(Context c, long now) {
        try {
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
            UsageStatsManager u = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            UsageEvents ev = u.queryEvents(cal.getTimeInMillis(), now);
            UsageEvents.Event e = new UsageEvents.Event();
            HashMap<String, Long> open = new HashMap<>(), tot = new HashMap<>();
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                String pk = e.getPackageName();
                int t = e.getEventType();
                if (t == UsageEvents.Event.ACTIVITY_RESUMED) open.put(pk, e.getTimeStamp());
                else if (t == UsageEvents.Event.ACTIVITY_PAUSED) {
                    Long st = open.remove(pk);
                    if (st != null && e.getTimeStamp() >= st) {
                        Long o = tot.get(pk);
                        tot.put(pk, (o == null ? 0 : o) + e.getTimeStamp() - st);
                    }
                }
            }
            for (Map.Entry<String, Long> en : open.entrySet()) {
                if (now >= en.getValue()) {
                    Long o = tot.get(en.getKey());
                    tot.put(en.getKey(), (o == null ? 0 : o) + now - en.getValue());
                }
            }
            sysUsed.clear();
            sysUsed.putAll(tot);
        } catch (Exception ignored) { }
        sysUsedAt = now;
    }

    static synchronized long cooldownUntil(Context c, String pkg) {
        ensureLoaded(c);
        long v = Prefs.p.getLong(P_COOL + pkg, 0L);
        long now = System.currentTimeMillis();
        if (v > now + 24 * 3600_000L) { clearCooldown(c, pkg); return 0L; }
        return v > now ? v : 0L;
    }

    static synchronized void setCooldown(Context c, Rule r) {
        ensureLoaded(c);
        if (r.cooldownMin <= 0) { clearCooldown(c, r.pkg); return; }
        long until = System.currentTimeMillis() + r.cooldownMin * 60_000L;
        Prefs.p.edit().putLong(P_COOL + r.pkg, until).apply();
    }

    static synchronized void clearCooldown(Context c, String pkg) {
        ensureLoaded(c);
        Prefs.p.edit().remove(P_COOL + pkg).apply();
    }

    static synchronized long graceUntil(Context c, String pkg) {
        ensureLoaded(c);
        long v = Prefs.p.getLong(P_GRACE + pkg, 0L);
        long now = System.currentTimeMillis();
        if (v > now + 24 * 3600_000L) { clearGrace(c, pkg); return 0L; }
        return v > now ? v : 0L;
    }

    static synchronized void clearGrace(Context c, String pkg) {
        ensureLoaded(c);
        Prefs.p.edit().remove(P_GRACE + pkg).apply();
    }

    static synchronized boolean isUnlocked(Context c, Rule r) {
        ensureLoaded(c);
        if (r.pkg.equals(unlockOncePkg)) return true;
        return r.unlockMode == UNLOCK_GRACE && graceUntil(c, r.pkg) > 0;
    }

    static synchronized void markUnlocked(Context c, Rule r) {
        ensureLoaded(c);
        if (r.unlockMode == UNLOCK_GRACE && r.graceMin > 0) {
            long until = System.currentTimeMillis() + r.graceMin * 60_000L;
            Prefs.p.edit().putLong(P_GRACE + r.pkg, until).apply();
            unlockOncePkg = null;
        } else {
            unlockOncePkg = r.pkg;
            clearGrace(c, r.pkg);
        }
    }

    static synchronized void clearUnlock(Context c, String pkg) {
        ensureLoaded(c);
        if (pkg.equals(unlockOncePkg)) unlockOncePkg = null;
        clearGrace(c, pkg);
    }

    /** Evaluates whether opening pkg must be blocked/gated right now; null means allowed. */
    static synchronized Check check(Context c, String pkg, boolean ignoreGateIfUnlocked) {
        ensureLoaded(c);
        if (isProtected(c, pkg)) return null;
        Rule r = rules.get(pkg);
        if (r == null || !r.hasEffect()) return null;
        long now = System.currentTimeMillis();
        if (r.gate == GATE_HARD) return new Check(REASON_HARD, 0);
        if (r.dailyMin > 0) {
            long left = effectiveDailyMs(c, r) - usedTodayMs(c, pkg);
            if (left <= 0) return new Check(REASON_DAILY, msToMidnight());
        }
        long cool = cooldownUntil(c, pkg);
        if (cool > now) return new Check(REASON_COOLDOWN, cool - now);
        if (r.gate != GATE_NONE && (!ignoreGateIfUnlocked || !isUnlocked(c, r))) {
            return new Check(REASON_GATE, 0);
        }
        return null;
    }

    /** Picks the concrete gate mode for GATE_RANDOM (Wait or Math). */
    static int resolveGate(Rule r) {
        if (r.gate == GATE_RANDOM) {
            return RNG.nextBoolean() ? GATE_WAIT : GATE_MATH;
        }
        return r.gate;
    }

    /** Milliseconds remaining until local midnight. */
    static long msToMidnight() {
        Calendar c = Calendar.getInstance();
        long now = c.getTimeInMillis();
        c.add(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return Math.max(1000L, c.getTimeInMillis() - now);
    }

    static String fmtDuration(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, sec);
        return String.format(java.util.Locale.ROOT, "%02d:%02d", m, sec);
    }

    static String appLabel(Context c, String pkg) {
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception ignored) { return pkg; }
    }

    static void expectLaunch(String pkg) {
        expectPkg = pkg;
        expectUntil = System.currentTimeMillis() + 3000L;
    }

    static boolean isExpectingLaunch() {
        return expectPkg != null && System.currentTimeMillis() < expectUntil;
    }

    static void clearExpectLaunch(String pkg) {
        if (pkg == null || pkg.equals(expectPkg)) {
            expectPkg = null;
            expectUntil = 0;
        }
    }

    static synchronized void onHomeResumed(Context c) {
        if (isExpectingLaunch()) return;
        flushActive(c);
        unlockOncePkg = null;
        if (!LockService.hasPendingGate()) exitingUntil = 0;
    }

    /** Intercepts a launch from Mini Launcher; returns true if GateActivity was shown instead. */
    static boolean intercept(MainActivity a, App x) {
        String pkg = x.cn.getPackageName();
        Check ch = check(a, pkg, true);
        if (ch == null) {
            Rule r = get(a, pkg);
            if (r != null && r.hasEffect()) {
                if (!isUnlocked(a, r)) markUnlocked(a, r);
                startActive(a, pkg);
                expectLaunch(pkg);
                LockService.expectLaunch(pkg);
                LockService.scheduleFor(pkg);
            }
            return false;
        }
        Intent i = GateActivity.intent(a, pkg, x.label, ch.reason, x.cn, x.user, x.key, false);
        a.startActivity(i);
        return true;
    }

    /** Returns the current default IME package name so opening the keyboard doesn't reset a session. */
    static String imePkg(Context c) {
        try {
            String ime = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            if (ime != null) {
                int sl = ime.indexOf('/');
                return sl > 0 ? ime.substring(0, sl) : ime;
            }
        } catch (Exception ignored) { }
        return "";
    }

    /** True if pkg is transient system UI/IME/overlay that shouldn't end the foreground session. */
    static boolean isTransient(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty() || pkg.equals("android") || pkg.equals("com.android.systemui")) return true;
        if (pkg.contains("permissioncontroller") || pkg.contains("packageinstaller")) return true;
        if (pkg.equals("com.vivo.upslide") || pkg.equals("com.vivo.floatingball")
                || pkg.equals("com.vivo.smartmultiwindow") || pkg.equals("com.vivo.smartshot")
                || pkg.equals("com.vivo.daemonService") || pkg.equals("com.vivo.systemuiplugin")
                || pkg.equals("com.vivo.fingerprintui") || pkg.equals("com.vivo.globalanimation")
                || pkg.equals("com.vivo.video.floating") || pkg.equals("com.vivo.faceui")
                || pkg.equals("com.vivo.nightpearl") || pkg.equals("com.vivo.minscreen")
                || pkg.equals("com.vivo.permissionmanager") || pkg.equals("com.android.intentresolver")) return true;
        if (pkg.equals(imePkg(c))) return true;
        if (pkg.equals(c.getPackageName()) || get(c, pkg) != null) return false;
        try {
            android.os.UserManager um = (android.os.UserManager) c.getSystemService(Context.USER_SERVICE);
            if (um != null && um.getUserProfiles().size() <= 1) {
                if (c.getPackageManager().getLaunchIntentForPackage(pkg) == null) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    /** Reopens a package by its default launch intent (used when GateActivity opens after goHome). */
    static void launchByPkg(Context c, String pkg) {
        try {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                c.startActivity(i);
            }
        } catch (Exception ignored) { }
    }

    /** Opens the target component directly (used by GateActivity after solving a launcher-initiated gate). */
    static void launchTarget(Context c, String pkg, ComponentName cn, UserHandle user, String appKey) {
        if (appKey != null) Prefs.launched(appKey);
        try {
            if (user != null && Build.VERSION.SDK_INT >= 21) {
                ((android.content.pm.LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE))
                        .startMainActivity(cn, user, null, null);
            } else {
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                c.startActivity(i);
            }
        } catch (Exception ignored) { }
    }
}
