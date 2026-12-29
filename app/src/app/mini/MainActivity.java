 
package app.mini;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.widget.EditText;
import android.widget.FrameLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;

public class MainActivity extends Activity {
    static String reopen;
    FrameLayout root;
    android.widget.ImageView wallView;
    View livePanel;
    BottomSheet sheet;
    Pager pager;
    HomeView home;
    AppListView apps;
    final ArrayList<Screen> stack = new ArrayList<>();
    Runnable authOk;
    android.content.pm.LauncherApps.Callback cb;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        Crash.install();
        try {
            if (Crash.loop()) throw new IllegalStateException("crash loop");
            build();
        } catch (Throwable t) {
            Crash.log(t);
            home = null;
            safe();
        }
    }

    /** Plain screen that never depends on the rest of the app, so the user is not trapped. */
    void safe() {
        android.widget.LinearLayout l = new android.widget.LinearLayout(this);
        l.setOrientation(android.widget.LinearLayout.VERTICAL);
        l.setGravity(android.view.Gravity.CENTER);
        float dn = getResources().getDisplayMetrics().density;
        l.setPadding(Math.round(16 * dn), Math.round(16 * dn), Math.round(16 * dn), Math.round(16 * dn));
        l.setBackgroundColor(0xFF202020);
        android.widget.TextView t = new android.widget.TextView(this);
        t.setText(S.g(S.safe_msg));
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(18);
        l.addView(t);
        String st = Prefs.p.getString("crash_s", null);
        if (st != null) {
            android.widget.TextView d = new android.widget.TextView(this);
            d.setText(st);
            d.setTextColor(0xFFBBBBBB);
            d.setTextSize(10);
            l.addView(d);
        }
        String[] n = {S.g(S.safe_other), S.g(S.safe_retry)};
        for (int i = 0; i < 2; i++) {
            final int k = i;
            android.widget.Button bt = new android.widget.Button(this);
            bt.setText(n[i]);
            bt.setMinHeight(Math.round(48 * dn));
            bt.setStateListAnimator(null); // no elevation shadow
            UI.clk(bt, v -> { if (k == 0) Sys.otherHome(this); else { Crash.clear(); recreate(); } });
            l.addView(bt);
        }
        setContentView(l);
    }

    void build() {
        if (Build.VERSION.SDK_INT < 28 && !Sys.play(this)) {
            getPackageManager().setComponentEnabledSetting(Sys.admin(this),
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED, android.content.pm.PackageManager.DONT_KILL_APP);
        }
        Pal.load(this);
        UI.init(this);
        cfgKey = key(getResources().getConfiguration());
        root = new FrameLayout(this);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Pal.bg));
        setContentView(root);
        chrome();
        root.setOnApplyWindowInsetsListener((v, w) -> {
            Ins.set(w, this);
            if (Build.VERSION.SDK_INT >= 30) {
                boolean nowIme = w.getInsets(android.view.WindowInsets.Type.ime()).bottom > 0;
                if (nowIme != imeOpen) { imeOpen = nowIme; syncBars(); }
            }
            insAll();
            return w;
        });
        wallView = new android.widget.ImageView(this);
        wallView.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        root.addView(wallView, new FrameLayout.LayoutParams(-1, -1));
        if (Wall.exists(this)) Wall.apply(this, wallView);
        else wallView.setVisibility(View.GONE);
        pager = new Pager(this);
        home = new HomeView(this);
        pager.init(home);
        root.addView(pager, -1, -1);
        if (Dbg.ON) FrameMeter.attach(this, root);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
        }
        if (reopen != null) {
            push(new SettingsScreen(this));
            if (reopen.equals("theme")) push(new ThemeScreen(this));
            else if (reopen.equals("fonts")) push(new FontScreen(this));
            reopen = null;
        } else if (!Prefs.b(Prefs.SETUP, false)) {
            Prefs.put(Prefs.SETUP, true);
            push(new SetupScreen(this));
        }
        android.os.Looper.myQueue().addIdleHandler(() -> { reloadApps(); return false; });
        root.postDelayed(new Act(32, this), 5000);
    }

    private boolean imeOpen;

    @SuppressWarnings("deprecation")
    private void syncBars() {
        Window w = getWindow();
        boolean light = !Pal.dark;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c == null) return;
            int m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            c.setSystemBarsAppearance(light ? m : 0, m);
            // Showing the transparent status bar while the IME is open avoids OEM cutout white-bar glitches on API 35+.
            if (imeOpen || Prefs.b(Prefs.STATUS_BAR, false)) {
                c.show(android.view.WindowInsets.Type.statusBars());
            } else {
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(android.view.WindowInsets.Type.statusBars());
            }
        }
    }

    @SuppressWarnings("deprecation")
    void chrome() {
        Window w = getWindow();
        boolean light = !Pal.dark;
        w.setStatusBarColor(Build.VERSION.SDK_INT >= 35 ? 0 : Pal.bg);
        w.setNavigationBarColor(Build.VERSION.SDK_INT >= 35 ? 0 : Pal.bg);
        android.view.WindowManager.LayoutParams lp = w.getAttributes();
        if (Build.VERSION.SDK_INT >= 30) lp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        else if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        w.setAttributes(lp);
        if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            syncBars();
        } else {
            int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (light && Build.VERSION.SDK_INT >= 23) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (light && Build.VERSION.SDK_INT >= 26) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            if (!Prefs.b(Prefs.STATUS_BAR, false)) f |= View.SYSTEM_UI_FLAG_FULLSCREEN;
            w.getDecorView().setSystemUiVisibility(f);
        }
    }

    /** Density, font scale or size class changed live: rebuild so dp and sp stay consistent. */
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (cfgKey == 0) return;
        long k = key(c);
        if (k == cfgKey) { if (root != null) root.requestApplyInsets(); return; }
        cfgKey = k;
        Apps.dirty = true; // app names follow the system language
        if (!stack.isEmpty()) reopen = "settings";
        recreate();
    }

    long cfgKey;

    static long key(android.content.res.Configuration c) {
        return c.densityDpi * 31L + Math.round(c.fontScale * 100) * 100003L + c.smallestScreenWidthDp * 7L
                + (c.screenWidthDp >= 600 ? 1 : 0) + c.locale.hashCode() * 1000003L;
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        // Keep the app list while hidden so the first swipe back is smooth; free it only when memory is really low.
        if (level < TRIM_MEMORY_RUNNING_LOW) return;
        boolean hidden = level >= TRIM_MEMORY_UI_HIDDEN;
        if (!(hidden && level < TRIM_MEMORY_MODERATE)) Apps.cache.evictAll();
        Apps.used = new java.util.HashMap<>();
        Apps.usedText = new java.util.HashMap<>();
        Apps.usedAt = 0;
        if (hidden && level < TRIM_MEMORY_MODERATE) return;
        if (pager == null) return;
        if (pager.apps != null) {
            if (pager.open) pager.apps.release();
            else pager.drop();
        }
        if (pager.widgets != null && pager.page != -1) pager.dropWidgets();
    }

    void appsReload() { if (apps != null) apps.reload(); }
    void appsPlace() { if (apps != null) apps.place(); }

    void insAll() {
        if (home == null) return;
        home.ins();
        if (apps != null) apps.ins();
        if (pager != null && pager.widgets != null) pager.widgets.ins();
        for (Screen s : stack) s.ins();
        if (sheet != null) sheet.ins();
        if (livePanel != null) livePanel.setPadding(Ins.l + UI.dp(16), 0, Ins.r + UI.dp(16), Ins.b + UI.dp(16));
    }

    @Override protected void onStart() {
        super.onStart();
        if (home == null) return;
        if (cb == null) cb = new android.content.pm.LauncherApps.Callback() {
            void ch() { Apps.dirty = true; reloadApps(); }
            @Override public void onPackageAdded(String p, android.os.UserHandle u) { ch(); }
            @Override public void onPackageRemoved(String p, android.os.UserHandle u) { ch(); }
            @Override public void onPackageChanged(String p, android.os.UserHandle u) { ch(); }
            @Override public void onPackagesAvailable(String[] p, android.os.UserHandle u, boolean r) { ch(); }
            @Override public void onPackagesUnavailable(String[] p, android.os.UserHandle u, boolean r) { ch(); }
            @Override public void onPackagesSuspended(String[] p, android.os.UserHandle u) { ch(); }
            @Override public void onPackagesUnsuspended(String[] p, android.os.UserHandle u) { ch(); }
        };
        ((android.content.pm.LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE)).registerCallback(cb);
        missedChanges();
        if (Apps.dirty && Apps.all != null) reloadApps();
        if (apps != null && !apps.loaded && pager.open) apps.reload();
        if (pager != null && pager.widgets != null) pager.widgets.start();
        home.start();
    }

    private static int pkgSeq = -1, profiles = -1;

    /** Installs, updates and removals while the receivers were off (the launcher was stopped) mark the list stale. */
    private void missedChanges() {
        int n = ((android.os.UserManager) getSystemService(Context.USER_SERVICE)).getUserProfiles().size();
        if (profiles >= 0 && n != profiles) Apps.dirty = true;
        profiles = n;
        if (n > 1) Apps.dirty = true; // ChangedPackages covers only this profile
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            android.content.pm.ChangedPackages cp = getPackageManager().getChangedPackages(Math.max(pkgSeq, 0));
            if (cp != null && pkgSeq >= 0) Apps.dirty = true;
            pkgSeq = cp == null ? Math.max(pkgSeq, 0) : cp.getSequenceNumber();
        } catch (RuntimeException ignored) { Apps.dirty = true; }
    }

    @Override protected void onStop() {
        super.onStop();
        if (home == null) return;
        home.stop();
        if (pager != null && pager.widgets != null) pager.widgets.stop();
        if (cb != null) ((android.content.pm.LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE)).unregisterCallback(cb);
        if (Build.VERSION.SDK_INT < 26) Apps.dirty = true;
        if (!Lock.secure(this)) return;
        for (boolean f = true; f; ) {
            f = false;
            for (Screen s : stack) {
                if (s instanceof ManageScreen && (((ManageScreen) s).mode == ManageScreen.HIDDEN || ((ManageScreen) s).mode == ManageScreen.PICK_HIDDEN)) {
                    while (!stack.isEmpty()) { Screen t = stack.get(stack.size() - 1); pop(false); if (t == s) break; }
                    f = true; break;
                }
            }
        }
    }

    private boolean resumed, foreground;

    @Override protected void onPause() {
        foreground = false;
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (root != null && resumed) chrome();
        resumed = true;
        foreground = true;
        if (pager != null && !pager.drag && pager.anim0 == null && pager.getWidth() > 0) {
            pager.slide(pager.page == 1 ? -pager.getWidth() : pager.page == -1 ? pager.getWidth() : 0);
        }
        if (home != null) home.checkHome();
        if (home != null && !stack.isEmpty()) stack.get(stack.size() - 1).refresh();
        Limits.onHomeResumed(this);
        LockService.onHomeResumed();
    }

    void reloadApps() {
        if (home == null) return;
        Apps.load(this, () -> {
            if (apps != null && apps.loaded) apps.reload();
            home.rebuildList();
            for (Screen s : stack) if (s instanceof ManageScreen) s.refresh();
        });
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        // Home from another app returns to where the user was; Home while the launcher is in front goes to the Home screen.
        if (home != null && foreground && ((i.getFlags() & Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED) != 0 || Intent.ACTION_MAIN.equals(i.getAction()))) {
            if (sheet != null) sheet.dismiss();
            closeLive();
            if (home.arranging) home.setArranging(false);
            if (pager.widgets != null && pager.widgets.editing) pager.widgets.setEditing(false);
            while (!stack.isEmpty()) pop(false);
            if (pager.page != 0) pager.go(0, false);
        }
    }

    @Override public void onBackPressed() { back(); }

    /** Back never leaves the launcher: it closes a sheet, live panel, edit mode, page, or app/widget panel. */
    void back() {
        if (home == null) return;
        if (sheet != null) sheet.dismiss();
        else if (livePanel != null) closeLive();
        else if (home.arranging) home.setArranging(false);
        else if (pager.page == -1 && pager.widgets != null && pager.widgets.editing) pager.widgets.setEditing(false);
        else if (!stack.isEmpty()) pop(true);
        else if (pager.page != 0) pager.go(0, true);
    }

    /** True while a page, live overlay or sheet sits above Home and the app list. */
    boolean covered() { return sheet != null || livePanel != null || !stack.isEmpty(); }

    /** Temporarily hides the Settings stack and shows a compact live control card right over Home. */
    void openLive(View panel) {
        closeLive();
        pager.go(0, false);
        for (Screen s : stack) s.setVisibility(View.GONE);
        livePanel = panel;
        panel.setPadding(Ins.l + UI.dp(16), 0, Ins.r + UI.dp(16), Ins.b + UI.dp(16));
        root.addView(panel, new FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM));
        edges();
    }

    void closeLive() {
        if (livePanel == null) return;
        root.removeView(livePanel);
        livePanel = null;
        if (home != null && home.arranging) home.setArranging(false);
        for (Screen s : stack) s.setVisibility(View.VISIBLE);
        edges();
    }

    /** Re-applies the right-edge exclusion bands after a page or sheet opens or closes. */
    void edges() {
        if (home != null) home.edges();
        if (pager != null && pager.apps != null) pager.apps.idx.edges();
    }

    void push(Screen s) {
        stack.add(s);
        root.addView(s, -1, -1);
        edges();
        s.addBottomBack();
        s.setAlpha(0);
        s.setTranslationX(UI.rtl() ? -UI.dp(24) : UI.dp(24));
        s.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        s.animate().alpha(1).translationX(0).setDuration(UI.dur(200)).setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withEndAction(new Act(31, this, s));
        pager.hideKeys();
    }

    void pop(boolean anim) {
        Screen s = stack.remove(stack.size() - 1);
        s.closed();
        edges();
        if (!stack.isEmpty()) stack.get(stack.size() - 1).refresh();
        if (!anim || UI.dur(1) == 0 || !s.isAttachedToWindow()) { root.removeView(s); return; }
        s.animate().cancel();
        s.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        s.animate().alpha(0).translationX(s.getTranslationX() + (UI.rtl() ? -UI.dp(24) : UI.dp(24))).setDuration(UI.dur(160))
                .setInterpolator(new android.view.animation.AccelerateInterpolator()).withEndAction(new Act(30, this, s));
    }

    /** Called after a theme choice: rebuild with new colours and return to the Theme page. */
    void themeChanged() {
        reopen = "theme";
        recreate();
    }

    void launch(App x) { launch(x, null); }

    /** Opens the app with a clip reveal from the tapped row, as the reference does. The app list stays open, so Back from the app returns to it; only its search is cleared. */
    void launch(App x, View from) {
        if (Limits.intercept(this, x)) {
            if (pager.open) { pager.hideKeys(); if (apps != null) apps.clearSearch(); }
            return;
        }
        Prefs.launched(x.key);
        UI.tick(root);
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(x.cn)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        android.graphics.Rect src = null;
        Bundle opts = null;
        if (from != null && from.isAttachedToWindow()) {
            int[] at = new int[2];
            from.getLocationOnScreen(at);
            src = new android.graphics.Rect(at[0], at[1], at[0] + from.getWidth(), at[1] + from.getHeight());
            i.setSourceBounds(src);
            if (Build.VERSION.SDK_INT >= 23 && UI.dur(1) > 0) opts = android.app.ActivityOptions.makeClipRevealAnimation(from, from.getWidth() / 2, from.getPaddingTop(), 0, 0).toBundle();
        }
        try {
            if (x.user != null) {
                ((android.content.pm.LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE)).startMainActivity(x.cn, x.user, src, opts);
            } else startActivity(i, opts);
            if (pager.open) { pager.hideKeys(); if (apps != null) apps.clearSearch(); }
        } catch (Exception e) {
            Apps.dirty = true;
            reloadApps();
        }
    }

    void appMenu(App x) {
        boolean onHome = Prefs.set(Prefs.HOME).contains(x.key);
        java.util.ArrayList<Integer> ic = new java.util.ArrayList<>();
        java.util.ArrayList<CharSequence> lb = new java.util.ArrayList<>();
        java.util.ArrayList<Runnable> ac = new java.util.ArrayList<>();
        ic.add(Ic.EDIT); lb.add(S.g(S.act_rename)); ac.add(new Act(16, this, x));
        ic.add(Ic.EYE_OFF); lb.add(S.g(S.act_hide)); ac.add(new Act(17, this, x));
        ic.add(onHome ? Ic.HOME_OFF : Ic.HOME); lb.add(S.g(onHome ? S.act_unpin_short : S.act_pin_short));
        ac.add(() -> { Prefs.toggle(Prefs.HOME, x.key, !onHome); reloadApps(); });
        if (!Limits.isProtected(this, x.cn.getPackageName())) {
            ic.add(Ic.CLOCK);
            lb.add(S.g(S.act_limit_short));
            ac.add(() -> LimitsScreen.editSheet(this, x.cn.getPackageName(), x.label, null));
        }
        ic.add(Ic.INFO); lb.add(S.g(S.act_info_short)); ac.add(new Act(18, this, x));
        if (Sys.canUninstall(this, x)) {
            ic.add(Ic.TRASH);
            lb.add(S.g(S.act_uninstall));
            ac.add(() -> {
                try {
                    Intent d = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + x.cn.getPackageName()));
                    if (x.user != null) d.putExtra(Intent.EXTRA_USER, x.user); // else the personal copy would be removed
                    startActivity(d);
                } catch (Exception ignored) { }
            });
        }
        int[] ics = new int[ic.size()];
        for (int i = 0; i < ic.size(); i++) ics[i] = ic.get(i);
        BottomSheet.iconStrip(this, x.label, ics, lb.toArray(new CharSequence[0]), ac.toArray(new Runnable[0]));
    }

    void hide(App x) {
        Prefs.toggle(Prefs.HIDDEN, x.key, true);
        reloadApps();
    }

    void rename(App x, Runnable done) {
        EditText e = new EditText(this);
        e.setSingleLine();
        e.setHint(S.g(S.rename_hint));
        e.setTextColor(Pal.fg);
        e.setHintTextColor(Pal.dim);
        e.setText(x.label.equals(x.orig) ? "" : x.label);
        e.setPadding(UI.dp(24), UI.dp(8), UI.dp(24), UI.dp(8));
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        Runnable ok = () -> {
            String s = e.getText().toString().trim();
            Prefs.put("r:" + x.key, s.isEmpty() || s.equals(x.orig) ? null : s);
            Apps.dirty = true;
            reloadApps();
            if (done != null) done.run();
        };
        BottomSheet b = new BottomSheet(this).title(S.rename_title).view(e)
                .buttons(new CharSequence[] {S.g(S.cancel), S.g(S.ok)}, new Runnable[] {null, ok});
        e.setOnEditorActionListener((v, id, ev) -> { b.dismiss(); ok.run(); return true; });
        b.show();
        e.requestFocus();
        e.postDelayed(() -> ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .showSoftInput(e, 0), 300);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 8 && res == RESULT_OK && authOk != null) authOk.run();
        if (req == 8) authOk = null;
        if (req == FontScreen.REQ_FONT && res == RESULT_OK && data != null && data.getData() != null) {
            String id = FontScreen.install(this, data.getData());
            if (id != null) {
                Prefs.put(Prefs.FONT_ID, id);
                reopen = "fonts";
                recreate();
            } else {
                BottomSheet.info(this, S.g(S.set_fonts), S.g(S.font_bad));
            }
        }
        if (req == WidgetsPage.REQ_BIND || req == WidgetsPage.REQ_CFG) {
            if (pager != null) pager.ensureWidgets().onActivityResult(req, res, data);
        }
        if (req == Wall.REQ_WALL && res == RESULT_OK && data != null && data.getData() != null) {
            final Uri u = data.getData();
            Apps.io.execute(() -> {
                boolean ok = Wall.save(this, u);
                Apps.post(this, () -> {
                    if (ok && wallView != null) Wall.apply(this, wallView);
                    else if (!ok) BottomSheet.info(this, S.g(S.grp_wall), S.g(S.wall_bad));
                });
            });
        }
    }
}
