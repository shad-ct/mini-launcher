 
package app.mini;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.util.LruCache;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Apps {
    static volatile List<App> all;

    /** One thread that exists only while there is work, so nothing idles in the background. */
    static java.util.concurrent.ExecutorService worker() {
        return new java.util.concurrent.ThreadPoolExecutor(0, 1, 1, java.util.concurrent.TimeUnit.SECONDS,
                new java.util.concurrent.LinkedBlockingQueue<Runnable>());
    }
    static final java.util.concurrent.ExecutorService io = worker();
    static volatile boolean dirty = true;
    static volatile int gen;
    static final java.util.concurrent.ExecutorService usage = worker();
    /** Today's foreground time per package in ms, built off the UI thread and cached for a minute. */
    static volatile Map<String, Long> used = new HashMap<>();
    static volatile long usedAt;
    static volatile boolean usedBusy;
    /** Usage worker state, so each refresh reads only the events since the last one. */
    private static long dayFrom, seen;
    private static final HashMap<String, Long> closed = new HashMap<>(), open = new HashMap<>();

    /** Refreshes the usage cache on the usage thread when it is older than 60 s; done runs on the main thread. */
    static void loadUsage(MainActivity a, Runnable done) {
        if (usedBusy || System.currentTimeMillis() - usedAt < 60000 || !Sys.usageOk(a)) return;
        usedBusy = true;
        usage.execute(() -> {
            HashMap<String, Long> m = new HashMap<>();
            try {
                java.util.Calendar c = java.util.Calendar.getInstance();
                c.set(java.util.Calendar.HOUR_OF_DAY, 0); c.set(java.util.Calendar.MINUTE, 0);
                c.set(java.util.Calendar.SECOND, 0); c.set(java.util.Calendar.MILLISECOND, 0);
                long from = c.getTimeInMillis(), now = System.currentTimeMillis();
                if (from != dayFrom) { dayFrom = from; seen = from; closed.clear(); open.clear(); }
                android.app.usage.UsageStatsManager u = (android.app.usage.UsageStatsManager) a.getSystemService(Context.USAGE_STATS_SERVICE);
                android.app.usage.UsageEvents ev = u.queryEvents(seen, now);
                android.app.usage.UsageEvents.Event e = new android.app.usage.UsageEvents.Event();
                while (ev.hasNextEvent()) {
                    ev.getNextEvent(e);
                    String pk = e.getPackageName();
                    int t = e.getEventType();
                    seen = Math.max(seen, e.getTimeStamp() + 1);
                    if (t == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) open.put(pk, e.getTimeStamp());
                    else if (t == android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED) {
                        Long st = open.remove(pk);
                        if (st != null) { Long o = closed.get(pk); closed.put(pk, (o == null ? 0 : o) + e.getTimeStamp() - st); }
                    }
                }
                m.putAll(closed);
                for (Map.Entry<String, Long> en : open.entrySet()) {
                    Long o = m.get(en.getKey());
                    m.put(en.getKey(), (o == null ? 0 : o) + now - en.getValue());
                }
            } catch (Exception ignored) { }
            HashMap<String, String> tx = new HashMap<>();
            for (Map.Entry<String, Long> en : m.entrySet()) tx.put(en.getKey(), fmtUsage(a, en.getValue() / 1000));
            usedText = tx;
            used = m;
            usedAt = System.currentTimeMillis();
            usedBusy = false;
            post(a, done);
        });
    }

    /** "1 hr 05 min", "07 min", "42 sec"; empty when 1 s or less. */
    static String usageText(Context c, String pkg) {
        String t = Prefs.b(Prefs.USAGE, true) ? usedText.get(pkg) : null;
        return t == null ? "" : t;
    }

    static volatile Map<String, String> usedText = new HashMap<>();

    private static String fmtUsage(Context c, long s) {
        if (s <= 1) return "";
        if (s >= 3600) return S.g(S.usage_hm, s / 3600, s % 3600 / 60);
        if (s >= 60) return S.g(S.usage_m, s / 60);
        return S.g(S.usage_s, s);
    }

    static final LruCache<String, Drawable> cache = new LruCache<String, Drawable>(12 << 20) {
        @Override protected int sizeOf(String k, Drawable d) { return ((android.graphics.drawable.BitmapDrawable) d).getBitmap().getByteCount(); }
    };

    static Drawable cached(App a) { return cache.get(a.key); }

    interface IconCb { void onIcon(Drawable d); }

    /** Loads an icon off the UI thread and calls done with the flattened drawable (runs on main thread). */
    static void iconAsync(MainActivity act, App a, IconCb done) {
        Drawable hit = cache.get(a.key);
        if (hit != null) { done.onIcon(hit); return; }
        io.execute(() -> {
            Drawable d = icon(act, a);
            post(act, () -> done.onIcon(d));
        });
    }

    /** Runs done on the main thread unless the activity is gone. */
    static void post(MainActivity a, Runnable done) {
        a.runOnUiThread(() -> { if (!a.isDestroyed()) done.run(); });
    }

    /** Builds the list (and the first icons) on a worker, then runs done on the main thread. */
    static void load(MainActivity a, Runnable done) {
        io.execute(() -> {
            try {
                List<App> l = all(a);
                if (Prefs.b(Prefs.ICONS, false) || Prefs.b(Prefs.ICON_ONLY, false) || Prefs.b(Prefs.DRAWER_GRID, false) || Prefs.i(Prefs.H_STYLE, 0) > 0) {
                    for (int i = 0; i < l.size(); i++) icon(a, l.get(i));
                }
            } catch (Throwable ignored) { }
            post(a, done);
        });
    }

    /** On the main thread a stale list is returned at once and rebuilt on the worker. */
    static List<App> all(Context c) {
        List<App> l = all;
        if (l != null && !dirty) return l;
        if (l != null && android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            Context ac = c.getApplicationContext();
            io.execute(() -> build(ac));
            return l;
        }
        return build(c);
    }

    static synchronized List<App> build(Context c) {
        if (all == null || dirty) {
            dirty = false;
            try {
            PackageManager pm = c.getPackageManager();
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            ArrayList<App> l = new ArrayList<>();
            Labels lb = new Labels(c);
            for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                if (ri.activityInfo.packageName.equals(c.getPackageName())) continue;
                ComponentName cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
                String o = lb.get(cn.getPackageName() + "/" + cn.getClassName(), ri.activityInfo.applicationInfo.sourceDir);
                if (o == null) o = lb.put(ri.loadLabel(pm).toString());
                l.add(new App(ri, o));
            }
            work(c, l, lb);
            lb.save();
            for (App a : l) {
                String r = Prefs.s("r:" + a.key);
                a.label = r != null ? r : a.orig;
                a.low = App.fold(a.label);
            }
            Collections.sort(l, new Comparator<App>() {
                public int compare(App x, App y) { return x.low.compareTo(y.low); }
            });
            all = l;
            } catch (RuntimeException e) { dirty = true; throw e; }
        }
        return all;
    }

    /** Work-profile apps via LauncherApps. Private space profiles are skipped, so they never leak into the list or search. */
    static void work(Context c, List<App> l, Labels lb) {
        try {
            LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            UserManager um = (UserManager) c.getSystemService(Context.USER_SERVICE);
            UserHandle me = Process.myUserHandle();
            for (UserHandle u : um.getUserProfiles()) {
                if (u.equals(me)) continue;
                try {
                    if (Build.VERSION.SDK_INT >= 35) {
                        android.content.pm.LauncherUserInfo ui = la.getLauncherUserInfo(u);
                        if (ui != null && !UserManager.USER_TYPE_PROFILE_MANAGED.equals(ui.getUserType())) continue;
                    }
                    long ser = um.getSerialNumberForUser(u);
                    for (LauncherActivityInfo i : la.getActivityList(null, u)) {
                        String k = i.getComponentName().getPackageName() + "/" + i.getComponentName().getClassName() + "@" + ser;
                        String o = lb.get(k, i.getApplicationInfo().sourceDir);
                        if (o == null) o = lb.put(i.getLabel() + S.g(S.work_suffix));
                        l.add(new App(i, u, ser, o));
                    }
                } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
    }

    /**
     * Label cache on disk, keyed by component and the APK's modified time. Reading every app's label
     * maps every app's resources into this process (about 17 MB), so only new or updated apps are read.
     */
    static final class Labels {
        final java.io.File f;
        final String loc = java.util.Locale.getDefault().toString();
        final HashMap<String, String[]> old = new HashMap<>();
        final StringBuilder out = new StringBuilder();
        String k, m;
        boolean miss;
        int n;

        Labels(Context c) {
            f = new java.io.File(c.getFilesDir(), "lbl");
            out.append(loc).append('\n');
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f))) {
                if (loc.equals(r.readLine())) {
                    for (String s = r.readLine(); s != null; s = r.readLine()) {
                        String[] p = s.split("\t", 3);
                        if (p.length == 3) old.put(p[0], p);
                    }
                }
            } catch (Exception ignored) { }
        }

        /** Cached label, or null (call put with the real one next). */
        String get(String key, String apk) {
            k = key;
            m = Long.toString(new java.io.File(apk).lastModified());
            String[] p = old.get(key);
            if (p != null && p[1].equals(m)) { n++; out.append(key).append('\t').append(m).append('\t').append(p[2]).append('\n'); return p[2]; }
            return null;
        }

        String put(String label) {
            miss = true;
            n++;
            out.append(k).append('\t').append(m).append('\t').append(label.replace('\n', ' ').replace('\t', ' ')).append('\n');
            return label.replace('\n', ' ').replace('\t', ' ');
        }

        void save() {
            if (!miss && n == old.size()) return;
            resetIcons(); // an app was installed, updated or removed
            try (java.io.FileWriter w = new java.io.FileWriter(f)) { w.write(out.toString()); } catch (Exception ignored) { }
        }
    }

    static List<App> visible(Context c) {
        if (all == null) return new ArrayList<>();
        Set<String> h = Prefs.set(Prefs.HIDDEN);
        ArrayList<App> l = new ArrayList<>();
        for (App a : all(c)) if (!h.contains(a.key)) l.add(a);
        return l;
    }

    static synchronized void resetIcons() {
        gen++;
        cache.evictAll();
    }

    static Drawable icon(Context c, App a) {
        Drawable d = cache.get(a.key);
        if (d != null) return d;
        int g = gen;
        d = flat(c, sysIcon(c, a));
        synchronized (Apps.class) { if (g == gen) cache.put(a.key, d); }
        return d;
    }

    /** Draws the icon once at row/grid size so the cache holds a small bitmap, not the app's layered drawable and resources. */
    static Drawable flat(Context c, Drawable d) {
        int s = UI.dp(Prefs.b(Prefs.DRAWER_GRID, false) || Prefs.i(Prefs.H_STYLE, 0) > 0 ? 44 : UI.ICON_APP);
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(s, s, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(b);
        d.setBounds(0, 0, s, s);
        if (Prefs.b(Prefs.ICON_MONO, false)) {
            android.graphics.ColorMatrix m = new android.graphics.ColorMatrix();
            m.setSaturation(0f);
            android.graphics.Paint p = new android.graphics.Paint();
            p.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));
            cv.saveLayer(0, 0, s, s, p);
            d.draw(cv);
            cv.restore();
        } else {
            d.draw(cv);
        }
        return new android.graphics.drawable.BitmapDrawable(c.getResources(), b);
    }

    /** The app's own icon, fetched on demand so the list keeps no ResolveInfo. */
    static Drawable sysIcon(Context c, App a) {
        try {
            if (a.user == null) return c.getPackageManager().getActivityIcon(a.cn);
            LauncherActivityInfo i = ((LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE))
                    .resolveActivity(new Intent().setComponent(a.cn), a.user);
            if (i != null) return i.getBadgedIcon(0);
        } catch (Exception ignored) { }
        return c.getPackageManager().getDefaultActivityIcon();
    }
}
