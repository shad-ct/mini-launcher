 
package app.mini;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.UserHandle;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Per-app limits, app groups, schedules (days + time-of-day windows), strict-mode protection,
 * gate rules, cooldowns, grace unlocks, rollover time banking, chess bonus time, and usage tracking.
 */
final class Limits {
    static final int GATE_NONE = 0, GATE_WAIT = 1, GATE_MATH = 2, GATE_HARD = 3, GATE_RANDOM = 4;
    static final int UNLOCK_ONCE = 0, UNLOCK_GRACE = 1;
    static final int REASON_GATE = 0, REASON_DAILY = 1, REASON_COOLDOWN = 2,
            REASON_SESSION = 3, REASON_HARD = 4, REASON_SCHEDULE = 5;
    static final int STRICT_WAIT = 0, STRICT_CHESS = 1, STRICT_MATH = 2;
    static final int STRICT_WAIT_SEC = 15;
    static final int ALL_DAYS = 127, WEEKDAYS = 31, WEEKENDS = 96;
    static final int BONUS_MIN = 3;
    static final long MAX_BANK_MS = 60 * 60_000L;

    static final String GRP_PREFIX = "grp:";

    private static final String P_RULE = "lim:", P_DAY = "lim_day", P_USED = "lim_u:",
            P_COOL = "lim_c:", P_GRACE = "lim_g:", P_SESS = "lim_s:", P_SESS_AT = "lim_sa:",
            P_SESS_BUDGET = "lim_sb:", P_BANK = "lim_bk:", P_QUIT_AT = "lim_qa:", P_DAILY_EXT = "lim_de:",
            P_GROUPS = "lim_groups", P_GROUP = "lim_grp:",
            P_STRICT_ON = "lim_strict_on", P_STRICT_MODE = "lim_strict_mode";
    private static final String[] DAY_NAMES = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
    private static final Random RNG = new Random();

    static boolean strictOn(Context c) { Prefs.init(c); return Prefs.b(P_STRICT_ON, false); }
    static void setStrictOn(Context c, boolean on) { Prefs.init(c); Prefs.put(P_STRICT_ON, on); }
    static int strictMode(Context c) {
        Prefs.init(c);
        int m = Prefs.i(P_STRICT_MODE, STRICT_WAIT);
        return (m < 0 || m > 2) ? STRICT_WAIT : m;
    }
    static void setStrictMode(Context c, int m) { Prefs.init(c); Prefs.put(P_STRICT_MODE, clamp(m, 0, 2)); }

    static boolean isGroupSubj(String subj) { return subj != null && subj.startsWith(GRP_PREFIX); }
    static String grpSubj(String id) { return GRP_PREFIX + id; }

    static String fmtTime(int minOfDay) {
        int m = Math.max(0, Math.min(1439, minOfDay));
        return String.format(Locale.ROOT, "%02d:%02d", m / 60, m % 60);
    }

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
        int daysMask = ALL_DAYS;    // bit 0=Mon .. bit 6=Sun
        int startMin = 0;           // 0..1439; startMin == endMin means all day
        int endMin = 0;             // 0..1439

        Rule(String pkg) { this.pkg = pkg; }

        String pack() {
            return (on ? 1 : 0) + "," + gate + "," + waitSec + "," + diff + ","
                    + sessionMin + "," + cooldownMin + "," + dailyMin + ","
                    + unlockMode + "," + graceMin + ","
                    + daysMask + "," + startMin + "," + endMin;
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
                if (p.length > 9) r.daysMask = clamp(Integer.parseInt(p[9]), 0, ALL_DAYS);
                if (p.length > 10) r.startMin = clamp(Integer.parseInt(p[10]), 0, 1439);
                if (p.length > 11) r.endMin = clamp(Integer.parseInt(p[11]), 0, 1439);
            } catch (Exception ignored) { }
            return r;
        }

        boolean hasEffect() {
            return on && daysMask != 0 && (gate != GATE_NONE || sessionMin > 0 || dailyMin > 0);
        }

        boolean hasSchedule() {
            return daysMask != ALL_DAYS || startMin != endMin;
        }

        /** True if this rule's day/time schedule includes nowMs. */
        boolean isActiveAt(long nowMs) {
            if (daysMask == 0) return false;
            if (daysMask == ALL_DAYS && startMin == endMin) return true;
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(nowMs);
            int dayBit = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Mon=0..Sun=6
            int prevBit = (dayBit + 6) % 7;
            int min = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
            if (startMin == endMin) return (daysMask & (1 << dayBit)) != 0;
            if (startMin < endMin) {
                return (daysMask & (1 << dayBit)) != 0 && min >= startMin && min < endMin;
            }
            // Overnight window (e.g. 22:00 - 07:00)
            if (min >= startMin) return (daysMask & (1 << dayBit)) != 0;
            if (min < endMin) return (daysMask & (1 << prevBit)) != 0;
            return false;
        }

        /** Milliseconds until this rule next enters its active schedule (0 if active now, MAX_VALUE if never). */
        long nextActiveInMs(long nowMs) {
            if (daysMask == 0) return Long.MAX_VALUE;
            if (isActiveAt(nowMs)) return 0L;
            Calendar base = Calendar.getInstance();
            base.setTimeInMillis(nowMs);
            base.set(Calendar.SECOND, 0);
            base.set(Calendar.MILLISECOND, 0);
            int targetH = startMin == endMin ? 0 : startMin / 60;
            int targetM = startMin == endMin ? 0 : startMin % 60;
            for (int off = 0; off <= 7; off++) {
                Calendar c = (Calendar) base.clone();
                c.add(Calendar.DAY_OF_MONTH, off);
                c.set(Calendar.HOUR_OF_DAY, targetH);
                c.set(Calendar.MINUTE, targetM);
                long t = c.getTimeInMillis();
                if (t <= nowMs) continue;
                int dayBit = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
                if ((daysMask & (1 << dayBit)) != 0) return t - nowMs;
            }
            return Long.MAX_VALUE;
        }

        /** Milliseconds remaining until the current active time window ends (MAX_VALUE if all-day). */
        long activeEndInMs(long nowMs) {
            if (daysMask == 0) return 0L;
            if (startMin == endMin) {
                // Ends at midnight if tomorrow is not scheduled.
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(nowMs);
                for (int off = 1; off <= 7; off++) {
                    c.add(Calendar.DAY_OF_MONTH, 1);
                    c.set(Calendar.HOUR_OF_DAY, 0);
                    c.set(Calendar.MINUTE, 0);
                    c.set(Calendar.SECOND, 0);
                    c.set(Calendar.MILLISECOND, 0);
                    int bit = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
                    if ((daysMask & (1 << bit)) == 0) return Math.max(1000L, c.getTimeInMillis() - nowMs);
                }
                return Long.MAX_VALUE;
            }
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(nowMs);
            int min = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
            c.set(Calendar.HOUR_OF_DAY, endMin / 60);
            c.set(Calendar.MINUTE, endMin % 60);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            if (startMin > endMin && min >= startMin) c.add(Calendar.DAY_OF_MONTH, 1);
            return Math.max(1000L, c.getTimeInMillis() - nowMs);
        }

        String scheduleSummary() {
            if (!hasSchedule()) return "";
            StringBuilder sb = new StringBuilder();
            if (daysMask == 0) {
                sb.append(S.g(S.lim_sched_nodays));
            } else if (daysMask == WEEKDAYS) {
                sb.append(S.g(S.lim_sched_weekdays));
            } else if (daysMask == WEEKENDS) {
                sb.append(S.g(S.lim_sched_weekends));
            } else if (daysMask != ALL_DAYS) {
                for (int i = 0; i < 7; i++) {
                    if ((daysMask & (1 << i)) != 0) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(DAY_NAMES[i]);
                    }
                }
            }
            if (startMin != endMin) {
                if (sb.length() > 0) sb.append(" ");
                sb.append(fmtTime(startMin)).append("–").append(fmtTime(endMin));
            }
            return sb.toString();
        }

        String summary() {
            StringBuilder sb = new StringBuilder();
            if (!on) return S.g(S.lim_paused);
            if (gate == GATE_HARD) {
                sb.append(S.g(S.lim_g_hard));
            } else {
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
            }
            String sch = scheduleSummary();
            if (!sch.isEmpty()) {
                if (sb.length() > 0) sb.append(" • ");
                sb.append(sch);
            }
            if (sb.length() == 0) return S.g(S.lim_g_none);
            return sb.toString();
        }
    }

    /** Named group of apps sharing a single combined Rule, session timer, bank, cooldown, and daily cap. */
    static final class Group {
        final String id;
        String name;
        final Set<String> pkgs = new HashSet<>();
        final Rule rule;

        Group(String id, String name, Rule rule) {
            this.id = id;
            this.name = cleanName(name);
            this.rule = rule;
        }

        String subj() { return grpSubj(id); }

        static String cleanName(String s) {
            if (s == null) return "";
            return s.replace('\n', ' ').replace('\r', ' ').trim();
        }

        String pack() {
            StringBuilder pb = new StringBuilder();
            for (String p : pkgs) {
                if (pb.length() > 0) pb.append(';');
                pb.append(p);
            }
            return cleanName(name) + "\n" + pb + "\n" + rule.pack();
        }

        static Group parse(String id, String raw) {
            if (raw == null || raw.isEmpty()) return null;
            String[] lines = raw.split("\n", -1);
            String nm = lines.length > 0 ? lines[0] : "";
            String subj = grpSubj(id);
            Rule r = Rule.parse(subj, lines.length > 2 ? lines[2] : null);
            Group g = new Group(id, nm, r);
            if (lines.length > 1 && !lines[1].isEmpty()) {
                for (String pk : lines[1].split(";")) {
                    if (!pk.isEmpty()) g.pkgs.add(pk);
                }
            }
            return g;
        }

        Group copy() {
            Group g = new Group(id, name, Rule.parse(subj(), rule.pack()));
            g.pkgs.addAll(pkgs);
            return g;
        }

        boolean hasEffect() { return !pkgs.isEmpty() && rule.hasEffect(); }

        String summary() {
            String base = S.g(S.lim_group_count, pkgs.size());
            String rs = rule.summary();
            return base + " • " + rs;
        }
    }

    static final class Check {
        final int reason;
        final long waitMs;
        final String subj;
        final String groupName;
        final Rule rule;

        Check(int reason, long waitMs, String subj, String groupName, Rule rule) {
            this.reason = reason;
            this.waitMs = waitMs;
            this.subj = subj;
            this.groupName = groupName;
            this.rule = rule;
        }
    }

    private static volatile boolean loaded;
    private static int dayKey;
    private static final Map<String, Rule> rules = new HashMap<>();
    private static final Map<String, Group> groups = new LinkedHashMap<>();
    private static final Map<String, Long> localUsed = new HashMap<>();
    private static final Map<String, Long> sysUsed = new HashMap<>();
    private static long sysUsedAt;

    /** Transient foreground session state (shared across MainActivity, GateActivity, LockService). */
    static final Set<String> unlockedOnce = new HashSet<>();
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
            groups.clear();
            for (String gid : Prefs.set(P_GROUPS)) {
                Group g = Group.parse(gid, Prefs.s(P_GROUP + gid));
                if (g != null) groups.put(gid, g);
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
        for (Group g : groups.values()) if (g.hasEffect()) return true;
        return false;
    }

    static synchronized boolean hasAnyRuleForPkg(Context c, String pkg) {
        ensureLoaded(c);
        Rule r = rules.get(pkg);
        if (r != null && r.hasEffect()) return true;
        for (Group g : groups.values()) {
            if (g.hasEffect() && g.pkgs.contains(pkg)) return true;
        }
        return false;
    }

    static synchronized Rule get(Context c, String pkg) {
        ensureLoaded(c);
        return rules.get(pkg);
    }

    static synchronized Group getGroup(Context c, String id) {
        ensureLoaded(c);
        return groups.get(id);
    }

    static synchronized Rule ruleForSubj(Context c, String subj) {
        ensureLoaded(c);
        if (isGroupSubj(subj)) {
            Group g = groups.get(subj.substring(GRP_PREFIX.length()));
            return g == null ? null : g.rule;
        }
        return rules.get(subj);
    }

    static synchronized String groupNameForSubj(Context c, String subj) {
        ensureLoaded(c);
        if (!isGroupSubj(subj)) return null;
        Group g = groups.get(subj.substring(GRP_PREFIX.length()));
        return g == null ? null : (g.name.isEmpty() ? S.g(S.lim_group_unnamed) : g.name);
    }

    static synchronized boolean groupContainsPkg(Context c, String subj, String pkg) {
        ensureLoaded(c);
        if (!isGroupSubj(subj) || pkg == null) return false;
        Group g = groups.get(subj.substring(GRP_PREFIX.length()));
        return g != null && g.pkgs.contains(pkg);
    }

    static synchronized List<Rule> all(Context c) {
        ensureLoaded(c);
        return new ArrayList<>(rules.values());
    }

    static synchronized List<Group> allGroups(Context c) {
        ensureLoaded(c);
        return new ArrayList<>(groups.values());
    }

    /** Returns all active subjects (individual rule + groups) currently applying to pkg at nowMs. */
    private static List<String> activeSubjsForPkg(Context c, String pkg, long nowMs) {
        List<String> out = new ArrayList<>();
        Rule r = rules.get(pkg);
        if (r != null && r.hasEffect() && r.isActiveAt(nowMs)) out.add(pkg);
        for (Group g : groups.values()) {
            if (g.hasEffect() && g.pkgs.contains(pkg) && g.rule.isActiveAt(nowMs)) out.add(g.subj());
        }
        return out;
    }

    /** Returns all enabled subjects referencing pkg regardless of current schedule window. */
    private static List<String> allSubjsForPkg(String pkg) {
        List<String> out = new ArrayList<>();
        Rule r = rules.get(pkg);
        if (r != null && r.hasEffect()) out.add(pkg);
        for (Group g : groups.values()) {
            if (g.hasEffect() && g.pkgs.contains(pkg)) out.add(g.subj());
        }
        return out;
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

    static synchronized void saveGroup(Context c, Group g) {
        ensureLoaded(c);
        if (g == null || g.id == null || g.id.isEmpty()) return;
        // API 21-safe removal of protected system packages.
        java.util.Iterator<String> it = g.pkgs.iterator();
        while (it.hasNext()) {
            if (isProtected(c, it.next())) it.remove();
        }
        Group prev = groups.get(g.id);
        groups.put(g.id, g);
        Prefs.toggle(P_GROUPS, g.id, true);
        Prefs.put(P_GROUP + g.id, g.pack());
        String subj = g.subj();
        if (prev == null || prev.rule.sessionMin != g.rule.sessionMin) {
            clearSession(c, subj);
            Prefs.p.edit().remove(P_BANK + subj).apply();
        }
        if (prev != null && prev.rule.dailyMin != g.rule.dailyMin) {
            Prefs.p.edit().remove(P_DAILY_EXT + subj).apply();
        }
        LockService.syncConfig();
    }

    static synchronized String newGroupId() {
        String id = "g" + Long.toString(System.currentTimeMillis(), 36);
        int n = 0;
        while (groups.containsKey(id + (n == 0 ? "" : n))) n++;
        return n == 0 ? id : (id + n);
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
        unlockedOnce.remove(pkg);
        if (pkg.equals(activePkg)) { activePkg = null; activeStartWall = 0; }
        LockService.syncConfig();
    }

    static synchronized void removeGroup(Context c, String id) {
        ensureLoaded(c);
        groups.remove(id);
        String subj = grpSubj(id);
        Prefs.toggle(P_GROUPS, id, false);
        Prefs.p.edit().remove(P_GROUP + id).remove(P_COOL + subj).remove(P_GRACE + subj)
                .remove(P_SESS + subj).remove(P_SESS_AT + subj)
                .remove(P_SESS_BUDGET + subj).remove(P_BANK + subj)
                .remove(P_QUIT_AT + subj).remove(P_DAILY_EXT + subj).apply();
        unlockedOnce.remove(subj);
        LockService.syncConfig();
    }

    /** Flushes elapsed active time into the foreground app and every active group containing it. */
    static synchronized void flushActive(Context c) {
        ensureLoaded(c);
        if (activePkg != null && activeStartWall > 0) {
            long now = System.currentTimeMillis();
            long dt = Math.max(0, now - activeStartWall);
            if (dt > 0 && dt < 6 * 3600_000L) {
                addUsed(c, activePkg, dt);
                for (String subj : allSubjsForPkg(activePkg)) {
                    Rule r = ruleForSubj(c, subj);
                    if (r != null && (r.sessionMin > 0 || Prefs.p.getLong(P_SESS_BUDGET + subj, 0L) > 0)) {
                        long prev = Prefs.p.getLong(P_SESS + subj, 0L);
                        Prefs.p.edit().putLong(P_SESS + subj, prev + dt).putLong(P_SESS_AT + subj, now).apply();
                    }
                }
            }
        }
        activePkg = null;
        activeStartWall = 0;
    }

    /** Resets an expired break window; if the user voluntarily tapped Quit now, folds unused time into the bank. */
    private static void maybeResetSession(Context c, String subj, Rule r, long now) {
        if (r == null) return;
        long leftAt = Prefs.p.getLong(P_SESS_AT + subj, 0L);
        if (leftAt <= 0) return;
        long resetGap = Math.max(r.cooldownMin, 1) * 60_000L;
        if (now < leftAt || now - leftAt >= resetGap) {
            long quitAt = Prefs.p.getLong(P_QUIT_AT + subj, 0L);
            if (quitAt > 0 && r.sessionMin > 0) {
                long prevBudget = Prefs.p.getLong(P_SESS_BUDGET + subj, r.sessionMin * 60_000L);
                long prevUsed = Prefs.p.getLong(P_SESS + subj, 0L);
                long leftover = Math.max(0L, prevBudget - prevUsed);
                if (leftover > 0) {
                    long curBank = Prefs.p.getLong(P_BANK + subj, 0L);
                    long nextBank = Math.min(MAX_BANK_MS, curBank + leftover);
                    Prefs.p.edit().putLong(P_BANK + subj, nextBank).apply();
                }
            }
            clearSession(c, subj);
        }
    }

    private static void startSubject(Context c, String subj, Rule r, long now) {
        if (r == null) return;
        maybeResetSession(c, subj, r, now);
        if (Prefs.p.getLong(P_QUIT_AT + subj, 0L) > 0) {
            Prefs.p.edit().remove(P_QUIT_AT + subj).apply();
        }
        if (r.sessionMin > 0 && Prefs.p.getLong(P_SESS_BUDGET + subj, 0L) <= 0) {
            long bank = Prefs.p.getLong(P_BANK + subj, 0L);
            long budget = r.sessionMin * 60_000L + Math.min(MAX_BANK_MS, bank);
            Prefs.p.edit().putLong(P_SESS_BUDGET + subj, budget).remove(P_BANK + subj).apply();
        }
    }

    static synchronized void startActive(Context c, String pkg) {
        ensureLoaded(c);
        if (pkg.equals(activePkg) && activeStartWall > 0) return;
        flushActive(c);
        long now = System.currentTimeMillis();
        for (String subj : activeSubjsForPkg(c, pkg, now)) {
            startSubject(c, subj, ruleForSubj(c, subj), now);
        }
        activePkg = pkg;
        activeStartWall = now;
    }

    static synchronized long sessionBudgetMs(Context c, String subj) {
        ensureLoaded(c);
        long b = Prefs.p.getLong(P_SESS_BUDGET + subj, 0L);
        if (b > 0) return b;
        Rule r = ruleForSubj(c, subj);
        return r != null && r.sessionMin > 0 ? r.sessionMin * 60_000L : 0L;
    }

    static synchronized long sessionUsedMs(Context c, String subj) {
        ensureLoaded(c);
        Rule r = ruleForSubj(c, subj);
        long activeBudget = Prefs.p.getLong(P_SESS_BUDGET + subj, 0L);
        if (r == null || (r.sessionMin <= 0 && activeBudget <= 0)) return 0L;
        long now = System.currentTimeMillis();
        boolean liveHere = activePkg != null && activeStartWall > 0 && subjectAppliesToPkg(subj, activePkg);
        if (liveHere) {
            return Prefs.p.getLong(P_SESS + subj, 0L) + Math.max(0L, now - activeStartWall);
        }
        maybeResetSession(c, subj, r, now);
        return Prefs.p.getLong(P_SESS + subj, 0L);
    }

    private static boolean subjectAppliesToPkg(String subj, String pkg) {
        if (isGroupSubj(subj)) {
            Group g = groups.get(subj.substring(GRP_PREFIX.length()));
            return g != null && g.pkgs.contains(pkg);
        }
        return subj.equals(pkg);
    }

    static synchronized void clearSession(Context c, String subj) {
        ensureLoaded(c);
        Prefs.p.edit().remove(P_SESS + subj).remove(P_SESS_AT + subj)
                .remove(P_SESS_BUDGET + subj).remove(P_QUIT_AT + subj).apply();
    }

    /** Daily limit including any extra minutes earned from solving chess puzzles today. */
    static synchronized long effectiveDailyMs(Context c, String subj, Rule r) {
        ensureLoaded(c);
        if (r == null || r.dailyMin <= 0) return Long.MAX_VALUE;
        return r.dailyMin * 60_000L + Prefs.p.getLong(P_DAILY_EXT + subj, 0L);
    }

    static synchronized long effectiveDailyMs(Context c, Rule r) {
        return r == null ? Long.MAX_VALUE : effectiveDailyMs(c, r.pkg, r);
    }

    static synchronized long usedTodayForSubj(Context c, String subj) {
        ensureLoaded(c);
        if (isGroupSubj(subj)) {
            Group g = groups.get(subj.substring(GRP_PREFIX.length()));
            if (g == null) return 0L;
            long sum = 0L;
            for (String pk : g.pkgs) sum += usedTodayMs(c, pk);
            return sum;
        }
        return usedTodayMs(c, subj);
    }

    static synchronized long remainingMsForSubj(Context c, String subj) {
        ensureLoaded(c);
        Rule r = ruleForSubj(c, subj);
        if (r == null) return Long.MAX_VALUE;
        long dailyLeft = r.dailyMin > 0
                ? Math.max(0L, effectiveDailyMs(c, subj, r) - usedTodayForSubj(c, subj))
                : Long.MAX_VALUE;
        long budget = sessionBudgetMs(c, subj);
        long sessLeft = budget > 0 ? Math.max(0L, budget - sessionUsedMs(c, subj)) : Long.MAX_VALUE;
        return Math.min(dailyLeft, sessLeft);
    }

    /** Returns the active subject key (individual pkg or group) with the tightest remaining timer right now. */
    static synchronized String governingSubj(Context c, String pkg) {
        ensureLoaded(c);
        long now = System.currentTimeMillis();
        String best = null;
        long bestLeft = Long.MAX_VALUE;
        for (String subj : activeSubjsForPkg(c, pkg, now)) {
            long left = remainingMsForSubj(c, subj);
            if (left < bestLeft) {
                bestLeft = left;
                best = subj;
            }
        }
        return best;
    }

    /** Earliest time (ms from now) when a currently-inactive scheduled rule or group turns on for pkg. */
    static synchronized long nextScheduledInMs(Context c, String pkg) {
        ensureLoaded(c);
        long now = System.currentTimeMillis();
        long best = Long.MAX_VALUE;
        for (String subj : allSubjsForPkg(pkg)) {
            Rule r = ruleForSubj(c, subj);
            if (r == null || r.isActiveAt(now)) continue;
            long next = r.nextActiveInMs(now);
            if (next < best) best = next;
        }
        return best;
    }

    /** Total remaining time for the currently running limited app (tightest active rule/group). */
    static synchronized long remainingMs(Context c, String pkg) {
        String subj = governingSubj(c, pkg);
        return subj == null ? Long.MAX_VALUE : remainingMsForSubj(c, subj);
    }

    /** Saved unused time ready to roll into the next session (including pending quit-early remainder). */
    static synchronized long savedBankMs(Context c, String subj) {
        ensureLoaded(c);
        Rule r = ruleForSubj(c, subj);
        if (r == null || r.sessionMin <= 0) return 0L;
        long total = Prefs.p.getLong(P_BANK + subj, 0L);
        long quitAt = Prefs.p.getLong(P_QUIT_AT + subj, 0L);
        if (quitAt > 0) {
            long prevBudget = Prefs.p.getLong(P_SESS_BUDGET + subj, r.sessionMin * 60_000L);
            long prevUsed = Prefs.p.getLong(P_SESS + subj, 0L);
            total += Math.max(0L, prevBudget - prevUsed);
        }
        if (r.dailyMin > 0) {
            long dailyLeft = Math.max(0L, effectiveDailyMs(c, subj, r) - usedTodayForSubj(c, subj));
            total = Math.min(total, dailyLeft);
        }
        return Math.min(MAX_BANK_MS, total);
    }

    /**
     * Voluntarily ends the active session when the user clicks "Quit now" on the timer pill.
     * Saves unused remainder on the governing subject (individual rule or group) for after the break.
     */
    static synchronized long quitAndBank(Context c, String pkg) {
        ensureLoaded(c);
        String subj = governingSubj(c, pkg);
        flushActive(c);
        if (subj == null) return 0L;
        Rule r = ruleForSubj(c, subj);
        if (r == null) return 0L;
        long now = System.currentTimeMillis();
        long left = remainingMsForSubj(c, subj);
        if (left == Long.MAX_VALUE) left = 0L;
        if (r.sessionMin > 0) {
            if (Prefs.p.getLong(P_SESS_BUDGET + subj, 0L) <= 0) {
                long bank = Prefs.p.getLong(P_BANK + subj, 0L);
                Prefs.p.edit().putLong(P_SESS_BUDGET + subj, r.sessionMin * 60_000L + Math.min(MAX_BANK_MS, bank))
                        .remove(P_BANK + subj).apply();
            }
            Prefs.p.edit().putLong(P_QUIT_AT + subj, now).putLong(P_SESS_AT + subj, now).apply();
        } else {
            clearSession(c, subj);
        }
        clearUnlock(c, subj);
        clearUnlock(c, pkg);
        return left;
    }

    /** Grants bonus minutes after solving the mini chess puzzle (works for individual rules and groups). */
    static synchronized void grantBonus(Context c, String subj, int minutes) {
        ensureLoaded(c);
        Rule r = ruleForSubj(c, subj);
        if (r == null) return;
        long bonusMs = Math.max(1, minutes) * 60_000L;
        clearCooldown(c, subj);
        clearSession(c, subj);
        if (r.dailyMin > 0) {
            long dLeft = Math.max(0L, effectiveDailyMs(c, subj, r) - usedTodayForSubj(c, subj));
            if (dLeft < bonusMs) {
                long ext = Prefs.p.getLong(P_DAILY_EXT + subj, 0L);
                Prefs.p.edit().putLong(P_DAILY_EXT + subj, ext + (bonusMs - dLeft)).apply();
            }
        }
        Prefs.p.edit().putLong(P_SESS_BUDGET + subj, bonusMs).apply();
    }

    static synchronized void addUsed(Context c, String pkg, long ms) {
        ensureLoaded(c);
        long prev = localUsed.containsKey(pkg) ? localUsed.get(pkg) : Prefs.p.getLong(P_USED + pkg, 0L);
        long next = prev + ms;
        localUsed.put(pkg, next);
        Prefs.p.edit().putLong(P_USED + pkg, next).apply();
    }

    static synchronized void ensureDailyReached(Context c, String subj, Rule r) {
        ensureLoaded(c);
        if (r == null || r.dailyMin <= 0 || isGroupSubj(subj)) return;
        long target = effectiveDailyMs(c, subj, r);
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
        if (now - sysUsedAt > 15_000L) refreshSysUsed(c, now);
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

    static synchronized long cooldownUntil(Context c, String subj) {
        ensureLoaded(c);
        long v = Prefs.p.getLong(P_COOL + subj, 0L);
        long now = System.currentTimeMillis();
        if (v > now + 24 * 3600_000L) { clearCooldown(c, subj); return 0L; }
        return v > now ? v : 0L;
    }

    static synchronized void setCooldown(Context c, String subj, Rule r) {
        ensureLoaded(c);
        if (r.cooldownMin <= 0) { clearCooldown(c, subj); return; }
        long until = System.currentTimeMillis() + r.cooldownMin * 60_000L;
        Prefs.p.edit().putLong(P_COOL + subj, until).apply();
    }

    static synchronized void clearCooldown(Context c, String subj) {
        ensureLoaded(c);
        Prefs.p.edit().remove(P_COOL + subj).apply();
    }

    static synchronized long graceUntil(Context c, String subj) {
        ensureLoaded(c);
        long v = Prefs.p.getLong(P_GRACE + subj, 0L);
        long now = System.currentTimeMillis();
        if (v > now + 24 * 3600_000L) { clearGrace(c, subj); return 0L; }
        return v > now ? v : 0L;
    }

    static synchronized void clearGrace(Context c, String subj) {
        ensureLoaded(c);
        Prefs.p.edit().remove(P_GRACE + subj).apply();
    }

    /** True while a timed session is actively running (including brief minimizes before the break window ends). */
    static synchronized boolean hasRunningSession(Context c, String subj) {
        ensureLoaded(c);
        Rule r = ruleForSubj(c, subj);
        if (r == null || !r.hasEffect()) return false;
        long activeBudget = Prefs.p.getLong(P_SESS_BUDGET + subj, 0L);
        if (r.sessionMin <= 0 && activeBudget <= 0) return false;
        if (Prefs.p.getLong(P_QUIT_AT + subj, 0L) > 0L) return false;
        long used = sessionUsedMs(c, subj);
        long budget = sessionBudgetMs(c, subj);
        if (budget <= 0 || used >= budget) return false;
        if (r.dailyMin > 0 && effectiveDailyMs(c, subj, r) - usedTodayForSubj(c, subj) <= 0L) return false;
        if (activePkg != null && activeStartWall > 0 && subjectAppliesToPkg(subj, activePkg)) return true;
        long leftAt = Prefs.p.getLong(P_SESS_AT + subj, 0L);
        if (leftAt <= 0L) return false;
        long now = System.currentTimeMillis();
        long resetGap = Math.max(r.cooldownMin, 1) * 60_000L;
        return now >= leftAt && now - leftAt < resetGap && used > 0L;
    }

    static synchronized boolean isUnlocked(Context c, String subj, Rule r) {
        ensureLoaded(c);
        if (unlockedOnce.contains(subj)) return true;
        if (r.unlockMode == UNLOCK_GRACE && graceUntil(c, subj) > 0) return true;
        // Never re-show the open gate if the user already unlocked and their session timer is still running.
        return hasRunningSession(c, subj);
    }

    static synchronized void markUnlocked(Context c, String subj, Rule r) {
        ensureLoaded(c);
        if (r.unlockMode == UNLOCK_GRACE && r.graceMin > 0) {
            long until = System.currentTimeMillis() + r.graceMin * 60_000L;
            Prefs.p.edit().putLong(P_GRACE + subj, until).apply();
            unlockedOnce.remove(subj);
        } else {
            unlockedOnce.add(subj);
            clearGrace(c, subj);
        }
    }

    static synchronized void clearUnlock(Context c, String subj) {
        ensureLoaded(c);
        unlockedOnce.remove(subj);
        clearGrace(c, subj);
    }

    private static Check evalSingle(Context c, String subj, String groupName, Rule r,
            boolean ignoreGateIfUnlocked, long now) {
        if (r == null || !r.hasEffect() || !r.isActiveAt(now)) return null;
        if (r.gate == GATE_HARD) {
            if (r.hasSchedule()) return new Check(REASON_SCHEDULE, r.activeEndInMs(now), subj, groupName, r);
            return new Check(REASON_HARD, 0, subj, groupName, r);
        }
        if (r.dailyMin > 0) {
            long left = effectiveDailyMs(c, subj, r) - usedTodayForSubj(c, subj);
            if (left <= 0) return new Check(REASON_DAILY, msToMidnight(), subj, groupName, r);
        }
        long cool = cooldownUntil(c, subj);
        if (cool > now) return new Check(REASON_COOLDOWN, cool - now, subj, groupName, r);
        if (r.gate != GATE_NONE && (!ignoreGateIfUnlocked || !isUnlocked(c, subj, r))) {
            return new Check(REASON_GATE, 0, subj, groupName, r);
        }
        return null;
    }

    /** Evaluates individual rule + every group containing pkg; returns strictest block or null if allowed. */
    static synchronized Check check(Context c, String pkg, boolean ignoreGateIfUnlocked) {
        ensureLoaded(c);
        if (isProtected(c, pkg)) return null;
        long now = System.currentTimeMillis();
        Check firstNonGate = null;
        Check gateCheck = null;
        for (String subj : activeSubjsForPkg(c, pkg, now)) {
            Rule r = ruleForSubj(c, subj);
            String gname = groupNameForSubj(c, subj);
            Check ch = evalSingle(c, subj, gname, r, ignoreGateIfUnlocked, now);
            if (ch == null) continue;
            if (ch.reason == REASON_HARD || ch.reason == REASON_SCHEDULE) return ch;
            if (ch.reason == REASON_GATE) { if (gateCheck == null) gateCheck = ch; }
            else if (firstNonGate == null) firstNonGate = ch;
        }
        return firstNonGate != null ? firstNonGate : gateCheck;
    }

    /** Picks the concrete gate mode for GATE_RANDOM (Wait or Math). */
    static int resolveGate(Rule r) {
        if (r.gate == GATE_RANDOM) return RNG.nextBoolean() ? GATE_WAIT : GATE_MATH;
        return r.gate;
    }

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
        if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.ROOT, "%02d:%02d", m, sec);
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
        unlockedOnce.clear();
        if (!LockService.hasPendingGate()) exitingUntil = 0;
    }

    /** Intercepts a launch from Mini Launcher; returns true if GateActivity was shown instead. */
    static boolean intercept(MainActivity a, App x) {
        String pkg = x.cn.getPackageName();
        Check ch = check(a, pkg, true);
        if (ch == null) {
            long now = System.currentTimeMillis();
            List<String> subjs = activeSubjsForPkg(a, pkg, now);
            boolean hasAny = hasAnyRuleForPkg(a, pkg);
            if (!subjs.isEmpty()) {
                for (String subj : subjs) {
                    Rule r = ruleForSubj(a, subj);
                    if (r != null && !isUnlocked(a, subj, r)) markUnlocked(a, subj, r);
                }
            }
            if (hasAny) {
                startActive(a, pkg);
                expectLaunch(pkg);
                LockService.expectLaunch(pkg);
                LockService.scheduleFor(pkg);
            }
            return false;
        }
        Intent i = GateActivity.intent(a, pkg, x.label, ch.reason, ch.subj, ch.groupName, x.cn, x.user, x.key, false);
        a.startActivity(i);
        return true;
    }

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
        for (Group g : groups.values()) if (g.pkgs.contains(pkg)) return false;
        try {
            android.os.UserManager um = (android.os.UserManager) c.getSystemService(Context.USER_SERVICE);
            if (um != null && um.getUserProfiles().size() <= 1) {
                if (c.getPackageManager().getLaunchIntentForPackage(pkg) == null) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    static void launchByPkg(Context c, String pkg) {
        try {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                c.startActivity(i);
            }
        } catch (Exception ignored) { }
    }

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
