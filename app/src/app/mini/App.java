 
package app.mini;

import android.content.ComponentName;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.ResolveInfo;
import android.os.UserHandle;

final class App {
    final String key, orig;
    final ComponentName cn;
    final UserHandle user;
    String label, low;
    /** Paused by Digital Wellbeing or an admin: shown dim, still launchable. */
    final boolean dim;
    /** Part of the system image: Android cannot uninstall it, so the menu does not offer it. */
    final boolean sys;

    /** An app of the main profile, from PackageManager. */
    App(ResolveInfo ri, String orig) {
        this.orig = orig;
        user = null;
        dim = (ri.activityInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SUSPENDED) != 0;
        sys = (ri.activityInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
        cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
        key = cn.getPackageName() + "/" + cn.getClassName();
    }

    /** An app of a work profile, from LauncherApps. */
    App(LauncherActivityInfo i, UserHandle u, long serial, String orig) {
        user = u;
        dim = (i.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_SUSPENDED) != 0;
        sys = (i.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
        this.orig = orig;
        cn = i.getComponentName();
        key = cn.getPackageName() + "/" + cn.getClassName() + "@" + serial;
    }

    /** Component key as icon packs write it. */
    String comp() { return cn.getPackageName() + "/" + cn.getClassName(); }

    /** Lower case without Latin accents, for search and sorting. ROOT: in Turkish "I" would not match "i". */
    static String fold(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("[\u0300-\u036f]", "").toLowerCase(java.util.Locale.ROOT);
    }

    /** Search order: 0 name starts with t, 1 a word starts with t, 2 t is inside, 3 no match. */
    int rank(String t) {
        return low.startsWith(t) ? 0 : low.contains(" " + t) ? 1 : low.contains(t) ? 2 : 3;
    }

    char letter() {
        char c = low.isEmpty() ? '#' : Character.toUpperCase(low.charAt(0));
        return c >= 'A' && c <= 'Z' ? c : '#';
    }
}
