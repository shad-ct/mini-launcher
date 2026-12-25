 
package app.mini;

import android.app.AppOpsManager;
import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.os.UserManager;
import android.provider.Settings;

final class Sys {
    static boolean homeHeld(Context c) {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager rm = c.getSystemService(RoleManager.class);
            return rm != null && rm.isRoleHeld(RoleManager.ROLE_HOME);
        }
        ResolveInfo ri = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
        return ri != null && c.getPackageName().equals(ri.activityInfo.packageName);
    }

    /** False on devices with no dialer app (many tablets), where the phone button would do nothing. */
    static boolean dials(Context c) {
        return c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_DIAL), 0) != null;
    }

    /** False for system apps and where a device or parental policy blocks uninstalling. */
    static boolean canUninstall(Context c, App x) {
        if (x.sys) return false;
        UserManager um = (UserManager) c.getSystemService(Context.USER_SERVICE);
        return x.user != null || !um.hasUserRestriction(UserManager.DISALLOW_UNINSTALL_APPS)
                && !um.hasUserRestriction(UserManager.DISALLOW_APPS_CONTROL);
    }

    static void askHome(Activity a) {
        try {
            if (Build.VERSION.SDK_INT >= 29 && !homeHeld(a)) {
                RoleManager rm = a.getSystemService(RoleManager.class);
                a.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 9);
            } else {
                a.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
            }
        } catch (Exception e) {
            try { a.startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) { }
        }
    }

    @SuppressWarnings("deprecation")
    static boolean usageOk(Context c) {
        AppOpsManager o = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        int m = Build.VERSION.SDK_INT >= 29
                ? o.unsafeCheckOpNoThrow("android:get_usage_stats", Process.myUid(), c.getPackageName())
                : o.checkOpNoThrow("android:get_usage_stats", Process.myUid(), c.getPackageName());
        return m == AppOpsManager.MODE_ALLOWED;
    }

    static ComponentName admin(Context c) { return new ComponentName(c, AdminReceiver.class); }

    /** The Play build has no device admin: it locks only through LockService. */
    static boolean play(Context c) { return c.getResources().getBoolean(R.bool.play_build); }

    static boolean adminOk(Context c) {
        if (play(c)) return false;
        DevicePolicyManager d = (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
        return d.isAdminActive(admin(c));
    }

    static void open(Activity a, String action) {
        try { a.startActivity(new Intent(action)); } catch (Exception ignored) { }
    }

    static void appInfo(Activity a, String pkg) {
        try {
            a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
        } catch (Exception ignored) { }
    }

    static void appInfo(Activity a, App x) {
        if (x.user == null) { appInfo(a, x.cn.getPackageName()); return; }
        try {
            ((android.content.pm.LauncherApps) a.getSystemService(Context.LAUNCHER_APPS_SERVICE))
                    .startAppDetailsActivity(x.cn, x.user, null, null);
        } catch (Exception ignored) { }
    }

    /** Escape hatch: open another home app, or the home settings. */
    static void otherHome(Activity a) {
        try {
            Intent h = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            for (ResolveInfo ri : a.getPackageManager().queryIntentActivities(h, 0)) {
                if (ri.activityInfo.packageName.equals(a.getPackageName())) continue;
                a.startActivity(new Intent(h).setComponent(new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
        } catch (Exception ignored) { }
        try { a.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); return; } catch (Exception ignored) { }
        try { a.startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) { }
    }

    static void askAdmin(Activity a) {
        Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(a));
        try { a.startActivity(i); } catch (Exception ignored) { }
    }

    static boolean a11yOn(Context c) {
        if (LockService.live != null) return true;
        String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        ComponentName cn = new ComponentName(c, LockService.class);
        return s != null && (s.contains(cn.flattenToString()) || s.contains(cn.flattenToShortString()));
    }

    /** True when either LockService is connected or device admin is active (non-Play). */
    static boolean lockReady(Context c) {
        return LockService.live != null || adminOk(c);
    }

    /** Android Advanced Protection (Android 16+) blocks accessibility services that are not accessibility tools. */
    static boolean aapm(Context c) {
        if (Build.VERSION.SDK_INT < 36) return false;
        try {
            Object m = c.getSystemService("advanced_protection");
            return m != null && ((android.security.advancedprotection.AdvancedProtectionManager) m).isAdvancedProtectionEnabled();
        } catch (RuntimeException e) { return false; }
    }

    /** Android 9+ locks through LockService, which keeps fingerprint unlock; device admin would force the PIN. Not used while Advanced Protection is on. */
    static boolean a11yLock(Context c) {
        return Build.VERSION.SDK_INT >= 28 && !aapm(c);
    }

    /** Explains the accessibility lock, then opens Accessibility settings. A gesture respects "Don't ask again". */
    static void needA11y(MainActivity a, boolean gesture) {
        if (gesture && Prefs.b(Prefs.NO_LOCK, false)) return;
        if (!gesture) Prefs.put(Prefs.NO_LOCK, false);
        String msg = a11yOn(a) && LockService.live == null ? S.g(S.a11y_rebind) : S.g(S.a11y_msg);
        if (Build.VERSION.SDK_INT >= 33) msg = msg + "\n\n" + S.g(S.a11y_restricted);
        if (!play(a)) {
            new BottomSheet(a).title(S.setup_a11y).msg(msg)
                    .buttons(new CharSequence[] {S.g(S.not_now), S.g(S.setup_admin), S.g(S.need_go)},
                            new Runnable[] {null, new Act(26, a), new Act(25, a)}).show();
        } else {
            new BottomSheet(a).title(S.setup_a11y).msg(msg)
                    .buttons(new CharSequence[] {S.g(S.dont_ask), S.g(S.not_now), S.g(S.need_go)},
                            new Runnable[] {new Act(24, a), null, new Act(25, a)}).show();
        }
    }

    static void lock(MainActivity a, boolean gesture) {
        if (LockService.lock()) return;
        if (!play(a) && adminOk(a)) {
            try { ((DevicePolicyManager) a.getSystemService(Context.DEVICE_POLICY_SERVICE)).lockNow(); return; } catch (Exception ignored) { }
        }
        if (a11yLock(a)) { needA11y(a, gesture); return; }
        if (play(a)) return;
        needAdmin(a, gesture);
    }

    /** Opens the notification shade through StatusBarManager (EXPAND_STATUS_BAR, a normal permission). Does nothing if the system refuses. */
    static void shade(MainActivity a, boolean gesture) {
        try {
            Object sb = a.getSystemService("statusbar");
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb);
        } catch (Throwable ignored) { }
    }

    /** Explains the device admin switch in a sheet. A gesture respects "Don't ask again"; a menu tap always explains. */
    static void needAdmin(MainActivity a, boolean gesture) {
        if (gesture && Prefs.b(Prefs.NO_LOCK, false)) return;
        new BottomSheet(a).title(S.need_title).msg(S.g(S.need_lock))
                .buttons(new CharSequence[] {S.g(S.dont_ask), S.g(S.not_now), S.g(S.need_go)},
                        new Runnable[] {new Act(24, a), null, new Act(26, a)}).show();
    }
}
