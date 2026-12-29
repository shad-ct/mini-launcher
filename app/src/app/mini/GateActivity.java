 
package app.mini;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.UserHandle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Random;

/** Full-screen calm gate/blocker overlay for app limits (wait timer, math puzzle, cooldown, daily/hard block). */
public class GateActivity extends Activity {
    static final String EX_PKG = "pkg", EX_LABEL = "lbl", EX_REASON = "rsn",
            EX_SUBJ = "subj", EX_GRP = "grp",
            EX_CN = "cn", EX_USER = "usr", EX_KEY = "key", EX_HOME = "home";
    static volatile String showingPkg;

    private static final Random RNG = new Random();
    private final Handler h = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private String pkg, label, appKey, subj, groupName;
    private ComponentName cn;
    private UserHandle user;
    private int reason;
    private boolean wentHome;
    private Limits.Rule rule;
    private Runnable tick;
    private boolean waitPaused;
    private long waitEndElapsed, waitTotalMs;
    private int mathAns;
    private TextView bigNum, subText, errText, openBtn;
    private View progFill, progTrack;
    private EditText ansInput;
    private ChessPuzzle.Session chessSession;
    private ChessBoardView chessView;
    private TextView chessStatus, chessHintBtn;
    private Runnable chessTask;
    private boolean backHooked;
    private boolean bonusGrantPending;

    static Intent intent(Context c, String pkg, String label, int reason,
            String subj, String groupName,
            ComponentName cn, UserHandle user, String appKey, boolean wentHome) {
        Intent i = new Intent(c, GateActivity.class)
                .putExtra(EX_PKG, pkg)
                .putExtra(EX_LABEL, label == null ? pkg : label)
                .putExtra(EX_REASON, reason)
                .putExtra(EX_HOME, wentHome)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                        | Intent.FLAG_ACTIVITY_NO_HISTORY);
        if (subj != null) i.putExtra(EX_SUBJ, subj);
        if (groupName != null) i.putExtra(EX_GRP, groupName);
        if (cn != null) i.putExtra(EX_CN, cn);
        if (user != null) i.putExtra(EX_USER, user);
        if (appKey != null) i.putExtra(EX_KEY, appKey);
        return i;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        Pal.load(this);
        UI.init(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(Pal.bg);
        root.setOnApplyWindowInsetsListener((v, w) -> { Ins.set(w, this); applyIns(); return w; });
        setContentView(root);
        chrome();
        if (Build.VERSION.SDK_INT >= 33 && !backHooked) {
            backHooked = true;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::cancelAndExit);
        }
        readAndRender(getIntent());
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        Pal.load(this);
        UI.init(this);
        chrome();
        root.setBackgroundColor(Pal.bg);
        readAndRender(i);
    }

    @SuppressWarnings("deprecation")
    private void chrome() {
        Window w = getWindow();
        boolean light = !Pal.dark;
        w.setStatusBarColor(Pal.bg);
        w.setNavigationBarColor(Pal.bg);
        android.view.WindowManager.LayoutParams lp = w.getAttributes();
        if (Build.VERSION.SDK_INT >= 30) lp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        else if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        w.setAttributes(lp);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController c = w.getInsetsController();
            int m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (c != null) c.setSystemBarsAppearance(light ? m : 0, m);
        } else {
            int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (light && Build.VERSION.SDK_INT >= 23) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (light && Build.VERSION.SDK_INT >= 26) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            w.getDecorView().setSystemUiVisibility(f);
        }
    }

    private void applyIns() {
        if (root != null) root.setPadding(Ins.l, Ins.t, Ins.r, Ins.b);
    }

    private void stopTick() {
        if (tick != null) { h.removeCallbacks(tick); tick = null; }
        if (chessTask != null) { h.removeCallbacks(chessTask); chessTask = null; }
    }

    @SuppressWarnings("deprecation")
    private void readAndRender(Intent i) {
        stopTick();
        if (i == null) { finish(); return; }
        pkg = i.getStringExtra(EX_PKG);
        if (pkg == null) { finish(); return; }
        label = i.getStringExtra(EX_LABEL);
        if (label == null || label.isEmpty()) label = Limits.appLabel(this, pkg);
        reason = i.getIntExtra(EX_REASON, Limits.REASON_GATE);
        subj = i.getStringExtra(EX_SUBJ);
        if (subj == null || subj.isEmpty()) subj = pkg;
        groupName = i.getStringExtra(EX_GRP);
        cn = i.getParcelableExtra(EX_CN);
        user = i.getParcelableExtra(EX_USER);
        appKey = i.getStringExtra(EX_KEY);
        wentHome = i.getBooleanExtra(EX_HOME, false);
        rule = Limits.ruleForSubj(this, subj);
        showingPkg = pkg;
        if (rule == null || !rule.hasEffect()) { unlockAndOpen(); return; }
        render(reason);
    }

    private LinearLayout card() {
        root.removeAllViews();
        LinearLayout outer = UI.col(this);
        outer.setGravity(Gravity.CENTER);
        outer.setPadding(UI.dp(24), UI.dp(24), UI.dp(24), UI.dp(24));

        LinearLayout box = UI.col(this);
        box.setBackground(UI.round(Pal.surf, UI.R_SHEET));
        box.setPadding(UI.dp(24), UI.dp(28), UI.dp(24), UI.dp(24));
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        outer.addView(box, UI.lp(-1, -2));

        TextView appTv = UI.tv(this, label, UI.TS_TITLE, Pal.fg);
        appTv.setTypeface(UI.tf, Typeface.BOLD);
        appTv.setGravity(Gravity.CENTER);
        box.addView(appTv);

        if (groupName != null && !groupName.isEmpty()) {
            TextView gp = UI.tv(this, S.g(S.lim_group_sub, groupName), UI.TS_CAPTION, Pal.dim);
            gp.setGravity(Gravity.CENTER);
            gp.setPadding(0, UI.dp(2), 0, 0);
            box.addView(gp);
        }

        root.addView(outer, new FrameLayout.LayoutParams(-1, -1));
        applyIns();
        return box;
    }

    private void render(int rsn) {
        stopTick();
        reason = rsn;
        waitPaused = false;
        ansInput = null;
        openBtn = null;
        errText = null;
        progFill = null;
        progTrack = null;
        chessView = null;
        chessStatus = null;
        chessHintBtn = null;
        bonusGrantPending = false;

        if (rsn == Limits.REASON_GATE) {
            int g = Limits.resolveGate(rule);
            if (g == Limits.GATE_WAIT) showWait();
            else if (g == Limits.GATE_MATH) showMath();
            else if (g == Limits.GATE_HARD) showHard();
            else unlockAndOpen();
        } else if (rsn == Limits.REASON_HARD) {
            showHard();
        } else if (rsn == Limits.REASON_SCHEDULE) {
            showScheduled();
        } else if (rsn == Limits.REASON_DAILY) {
            showDaily();
        } else if (rsn == Limits.REASON_COOLDOWN) {
            showCooldown();
        } else {
            showSessionExpired();
        }
    }

    private void addSub(LinearLayout box, CharSequence s) {
        subText = UI.tv(this, s, UI.TS_ROW, Pal.dim);
        subText.setGravity(Gravity.CENTER);
        subText.setPadding(0, UI.dp(6), 0, UI.dp(20));
        box.addView(subText);
    }

    private void addBig(LinearLayout box, CharSequence s) {
        bigNum = UI.tv(this, s, 40, Pal.fg);
        bigNum.setTypeface(UI.tf, Typeface.BOLD);
        bigNum.setGravity(Gravity.CENTER);
        bigNum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 40 * UI.fs);
        bigNum.setPadding(0, UI.dp(8), 0, UI.dp(16));
        box.addView(bigNum);
    }

    private void addBar(LinearLayout box) {
        FrameLayout track = new FrameLayout(this);
        track.setBackground(UI.round(Pal.track, UI.R_BAR));
        View fill = new View(this);
        fill.setBackground(UI.round(Pal.fg, UI.R_BAR));
        track.addView(fill, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams lp = UI.lp(-1, UI.dp(6));
        lp.setMargins(0, 0, 0, UI.dp(20));
        box.addView(track, lp);
        progTrack = track;
        progFill = fill;
    }

    private void setBar(float frac) {
        if (progTrack == null || progFill == null) return;
        final float f = Math.max(0f, Math.min(1f, frac));
        progTrack.post(() -> {
            if (progTrack == null || progFill == null) return;
            int w = progTrack.getWidth();
            if (w <= 0) return;
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) progFill.getLayoutParams();
            lp.width = Math.max(0, Math.round(w * f));
            progFill.setLayoutParams(lp);
        });
    }

    private void addFooter(LinearLayout box) {
        StringBuilder sb = new StringBuilder();
        sb.append(rule.unlockMode == Limits.UNLOCK_GRACE
                ? S.g(S.lim_foot_grace, rule.graceMin) : S.g(S.lim_foot_once));
        if (rule.dailyMin > 0) {
            long left = Math.max(0, Limits.effectiveDailyMs(this, subj, rule) - Limits.usedTodayForSubj(this, subj));
            sb.append(" • ").append(S.g(S.lim_left_today, Limits.fmtDuration(left)));
        }
        TextView ft = UI.tv(this, sb.toString(), UI.TS_CAPTION, Pal.dim);
        ft.setGravity(Gravity.CENTER);
        ft.setPadding(0, UI.dp(14), 0, 0);
        box.addView(ft);
    }

    private LinearLayout btnRow(LinearLayout box) {
        LinearLayout r = UI.row(this);
        r.setGravity(Gravity.CENTER);
        box.addView(r, UI.lp(-1, -2));
        return r;
    }

    private TextView addBtn(LinearLayout row, CharSequence label, boolean primary, Runnable act) {
        TextView b = UI.btn(this, label, primary);
        UI.clk(b, act);
        LinearLayout.LayoutParams lp = UI.lp(0, -2);
        lp.weight = 1;
        if (row.getChildCount() > 0) lp.setMarginStart(UI.dp(10));
        row.addView(b, lp);
        return b;
    }

    private void showWait() {
        LinearLayout box = card();
        addSub(box, S.g(S.lim_wait_title));
        waitTotalMs = rule.waitSec * 1000L;
        waitEndElapsed = SystemClock.elapsedRealtime() + waitTotalMs;
        addBig(box, String.valueOf(rule.waitSec));
        addBar(box);
        LinearLayout row = btnRow(box);
        addBtn(row, S.g(S.cancel), false, this::cancelAndExit);
        openBtn = addBtn(row, S.g(S.lim_open_app), true, this::unlockAndOpen);
        openBtn.setEnabled(false);
        openBtn.setAlpha(0.35f);
        addFooter(box);
        startWaitTick();
    }

    private void startWaitTick() {
        stopTick();
        tick = new Runnable() {
            @Override public void run() {
                if (waitPaused) return;
                long left = waitEndElapsed - SystemClock.elapsedRealtime();
                if (left <= 0) {
                    bigNum.setText("0");
                    subText.setText(S.g(S.lim_wait_done, label));
                    setBar(1f);
                    openBtn.setEnabled(true);
                    openBtn.setAlpha(1f);
                    tick = null;
                    return;
                }
                bigNum.setText(String.valueOf((left + 999) / 1000));
                setBar(1f - (left / (float) waitTotalMs));
                h.postDelayed(this, 100);
            }
        };
        h.post(tick);
    }

    private void showMath() {
        LinearLayout box = card();
        addSub(box, S.g(S.lim_math_title));
        addBig(box, makeProblem());

        EditText e = new EditText(this);
        e.setSingleLine();
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setGravity(Gravity.CENTER);
        e.setTypeface(UI.tf, Typeface.BOLD);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22 * UI.fs);
        e.setTextColor(Pal.fg);
        e.setHintTextColor(Pal.dim);
        e.setHint("?");
        e.setBackground(UI.round(Pal.field, UI.R_FIELD));
        e.setMinHeight(UI.dp(52));
        e.setPadding(UI.dp(16), UI.dp(8), UI.dp(16), UI.dp(8));
        e.setOnEditorActionListener((v, id, ev) -> { checkMath(); return true; });
        LinearLayout.LayoutParams ep = UI.lp(-1, -2);
        ep.setMargins(UI.dp(16), 0, UI.dp(16), UI.dp(8));
        box.addView(e, ep);
        ansInput = e;

        errText = UI.tv(this, "", UI.TS_CAPTION, 0xFFFF6E6E);
        errText.setGravity(Gravity.CENTER);
        errText.setPadding(0, 0, 0, UI.dp(14));
        box.addView(errText);

        LinearLayout row = btnRow(box);
        addBtn(row, S.g(S.cancel), false, this::cancelAndExit);
        addBtn(row, S.g(S.lim_open_app), true, this::checkMath);
        addFooter(box);

        e.requestFocus();
        e.postDelayed(() -> {
            if (isFinishing() || ansInput != e) return;
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(e, InputMethodManager.SHOW_IMPLICIT);
        }, 200);
    }

    private String makeProblem() {
        int d = rule.diff;
        if (d <= 0) {
            if (RNG.nextBoolean()) {
                int a = 3 + RNG.nextInt(15), b = 2 + RNG.nextInt(15);
                mathAns = a + b;
                return a + " + " + b;
            }
            int a = 10 + RNG.nextInt(15), b = 2 + RNG.nextInt(a - 2);
            mathAns = a - b;
            return a + " - " + b;
        }
        if (d == 1) {
            int k = RNG.nextInt(3);
            if (k == 0) {
                int a = 18 + RNG.nextInt(60), b = 14 + RNG.nextInt(55);
                mathAns = a + b;
                return a + " + " + b;
            } else if (k == 1) {
                int a = 45 + RNG.nextInt(55), b = 15 + RNG.nextInt(a - 20);
                mathAns = a - b;
                return a + " - " + b;
            }
            int a = 4 + RNG.nextInt(9), b = 4 + RNG.nextInt(9);
            mathAns = a * b;
            return a + " × " + b;
        }
        int k = RNG.nextInt(3);
        if (k == 0) {
            int a = 11 + RNG.nextInt(9), b = 6 + RNG.nextInt(8), c = 5 + RNG.nextInt(20);
            mathAns = a * b + c;
            return a + " × " + b + " + " + c;
        } else if (k == 1) {
            int a = 11 + RNG.nextInt(12), b = 7 + RNG.nextInt(8);
            mathAns = a * b;
            return a + " × " + b;
        }
        int a = 50 + RNG.nextInt(60), b = 15 + RNG.nextInt(30), c = 10 + RNG.nextInt(40);
        mathAns = a - b + c;
        return a + " - " + b + " + " + c;
    }

    private void checkMath() {
        if (ansInput == null) return;
        String s = ansInput.getText().toString().trim();
        try {
            if (Integer.parseInt(s) == mathAns) {
                hideKb();
                unlockAndOpen();
                return;
            }
        } catch (NumberFormatException ignored) { }
        ansInput.setText("");
        bigNum.setText(makeProblem());
        errText.setText(S.g(S.lim_math_wrong));
    }

    private void showHard() {
        LinearLayout box = card();
        addSub(box, S.g(S.lim_hard_msg));
        addBtn(btnRow(box), S.g(S.lim_go_home), true, this::cancelAndExit);
    }

    private void showScheduled() {
        LinearLayout box = card();
        String sch = rule.scheduleSummary();
        addSub(box, S.g(S.lim_sched_msg, sch.isEmpty() ? S.g(S.lim_sched_allday) : sch));
        long left = rule.activeEndInMs(System.currentTimeMillis());
        if (left < Long.MAX_VALUE) {
            addBig(box, Limits.fmtDuration(left));
            TextView hint = UI.tv(this, S.g(S.lim_sched_until, Limits.fmtDuration(left)), UI.TS_CAPTION, Pal.dim);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(0, 0, 0, UI.dp(20));
            box.addView(hint);
            tick = new Runnable() {
                @Override public void run() {
                    long rem = rule.activeEndInMs(System.currentTimeMillis());
                    if (!rule.isActiveAt(System.currentTimeMillis()) || rem <= 0) {
                        unlockAndOpen();
                        return;
                    }
                    bigNum.setText(Limits.fmtDuration(rem));
                    hint.setText(S.g(S.lim_sched_until, Limits.fmtDuration(rem)));
                    h.postDelayed(this, 1000L);
                }
            };
            h.postDelayed(tick, 1000L);
        }
        addBtn(btnRow(box), S.g(S.lim_go_home), true, this::cancelAndExit);
    }

    private void addBonusOffer(LinearLayout box) {
        TextView more = UI.btn(this, S.g(S.lim_more_time), false);
        UI.clk(more, this::showChess);
        LinearLayout.LayoutParams mp = UI.lp(-1, -2);
        mp.topMargin = UI.dp(10);
        box.addView(more, mp);
        TextView hint = UI.tv(this, S.g(S.lim_more_hint, Limits.BONUS_MIN), UI.TS_CAPTION, Pal.dim);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, UI.dp(6), 0, 0);
        box.addView(hint);
    }

    private void showDaily() {
        LinearLayout box = card();
        addSub(box, S.g(S.lim_daily_msg, rule.dailyMin));
        addBig(box, Limits.fmtDuration(Limits.msToMidnight()));
        TextView hint = UI.tv(this, S.g(S.lim_resets_in), UI.TS_CAPTION, Pal.dim);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 0, 0, UI.dp(20));
        box.addView(hint);
        addBtn(btnRow(box), S.g(S.lim_go_home), true, this::cancelAndExit);
        addBonusOffer(box);
        tick = new Runnable() {
            @Override public void run() {
                long ms = Limits.msToMidnight();
                if (Limits.usedTodayForSubj(GateActivity.this, subj) < Limits.effectiveDailyMs(GateActivity.this, subj, rule)) {
                    render(rule.gate != Limits.GATE_NONE ? Limits.REASON_GATE : Limits.REASON_SESSION);
                    return;
                }
                bigNum.setText(Limits.fmtDuration(ms));
                h.postDelayed(this, 1000);
            }
        };
        h.postDelayed(tick, 1000);
    }

    private void showCooldown() {
        LinearLayout box = card();
        addSub(box, S.g(S.lim_cool_msg));
        final long until = Limits.cooldownUntil(this, subj);
        final long total = Math.max(1000L, rule.cooldownMin * 60_000L);
        if (until <= System.currentTimeMillis()) {
            finishCooldown();
            return;
        }
        addBig(box, Limits.fmtDuration(until - System.currentTimeMillis()));
        addBar(box);
        addBtn(btnRow(box), S.g(S.lim_go_home), true, this::cancelAndExit);
        addBonusOffer(box);
        tick = new Runnable() {
            @Override public void run() {
                long left = until - System.currentTimeMillis();
                if (left <= 0) { finishCooldown(); return; }
                bigNum.setText(Limits.fmtDuration(left));
                setBar(1f - Math.min(1f, left / (float) total));
                h.postDelayed(this, 250);
            }
        };
        h.post(tick);
    }

    private void finishCooldown() {
        Limits.clearCooldown(this, subj);
        if (rule.gate != Limits.GATE_NONE) render(Limits.REASON_GATE);
        else {
            LinearLayout box = card();
            addSub(box, S.g(S.lim_wait_done, label));
            LinearLayout row = btnRow(box);
            addBtn(row, S.g(S.lim_go_home), false, this::cancelAndExit);
            addBtn(row, S.g(S.lim_open_app), true, this::unlockAndOpen);
            addFooter(box);
        }
    }

    private void showSessionExpired() {
        LinearLayout box = card();
        addSub(box, S.g(S.lim_sess_msg, rule.sessionMin));
        LinearLayout row = btnRow(box);
        addBtn(row, S.g(S.lim_go_home), true, this::cancelAndExit);
        addBtn(row, S.g(S.lim_open_again), false, () -> {
            if (rule.gate != Limits.GATE_NONE) render(Limits.REASON_GATE);
            else unlockAndOpen();
        });
        addBonusOffer(box);
    }

    /** Mini chess puzzle screen: solve a verified mate-in-2 or mate-in-3 to unlock +3 min. */
    private void showChess() {
        stopTick();
        hideKb();
        if (chessSession == null) chessSession = new ChessPuzzle.Session(ChessPuzzle.current(this));
        else chessSession.reset();

        root.removeAllViews();
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalFadingEdgeEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout outer = UI.col(this);
        outer.setGravity(Gravity.CENTER);
        outer.setPadding(UI.dp(16), UI.dp(16), UI.dp(16), UI.dp(16));

        LinearLayout box = UI.col(this);
        box.setBackground(UI.round(Pal.surf, UI.R_SHEET));
        box.setPadding(UI.dp(16), UI.dp(20), UI.dp(16), UI.dp(18));
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        outer.addView(box, UI.lp(-1, -2));

        TextView appTv = UI.tv(this, label, UI.TS_TITLE, Pal.fg);
        appTv.setTypeface(UI.tf, Typeface.BOLD);
        appTv.setGravity(Gravity.CENTER);
        box.addView(appTv);

        if (groupName != null && !groupName.isEmpty()) {
            TextView gp = UI.tv(this, S.g(S.lim_group_sub, groupName), UI.TS_CAPTION, Pal.dim);
            gp.setGravity(Gravity.CENTER);
            gp.setPadding(0, UI.dp(2), 0, 0);
            box.addView(gp);
        }

        TextView meta = UI.tv(this,
                chessSession.puzzle.name + "  •  "
                        + S.g(S.lim_chess_mate_in, chessSession.puzzle.movesToMate, Limits.BONUS_MIN),
                UI.TS_CAPTION, Pal.dim);
        meta.setGravity(Gravity.CENTER);
        meta.setPadding(0, UI.dp(4), 0, UI.dp(8));
        box.addView(meta);

        chessStatus = UI.tv(this, S.g(S.lim_chess_turn), UI.TS_ROW, Pal.fg);
        chessStatus.setTypeface(UI.tf, Typeface.BOLD);
        chessStatus.setGravity(Gravity.CENTER);
        chessStatus.setPadding(0, 0, 0, UI.dp(12));
        box.addView(chessStatus);

        int sw = getResources().getDisplayMetrics().widthPixels - Ins.l - Ins.r - UI.dp(64);
        int sh = getResources().getDisplayMetrics().heightPixels - Ins.t - Ins.b - UI.dp(250);
        int boardSz = Math.max(UI.dp(220), Math.min(sw, Math.max(UI.dp(240), sh)));

        chessView = new ChessBoardView(this);
        chessView.bind(chessSession, this::onChessMove);
        LinearLayout.LayoutParams bp = UI.lp(boardSz, boardSz);
        bp.bottomMargin = UI.dp(14);
        box.addView(chessView, bp);

        LinearLayout row = btnRow(box);
        addBtn(row, S.g(S.lim_go_home), false, this::cancelAndExit);
        addBtn(row, S.g(S.lim_chess_retry), false, () -> {
            if (chessTask != null) { h.removeCallbacks(chessTask); chessTask = null; }
            if (chessSession == null || chessSession.solved) return;
            chessSession.reset();
            if (chessView != null) { chessView.clearSelection(); chessView.setLocked(false); chessView.invalidate(); }
            if (chessStatus != null) {
                chessStatus.setTextColor(Pal.fg);
                chessStatus.setText(S.g(S.lim_chess_turn));
            }
        });
        chessHintBtn = addBtn(row, S.g(S.lim_chess_hint), true, () -> {
            if (chessSession == null || chessSession.solved || chessSession.awaitingBlack) return;
            chessSession.revealHint();
            if (chessView != null) chessView.invalidate();
        });
        chessHintBtn.setVisibility(View.GONE);

        sv.addView(outer);
        root.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        applyIns();
    }

    private void onChessMove(int result) {
        if (chessSession == null || chessView == null || chessStatus == null) return;
        if (chessTask != null) { h.removeCallbacks(chessTask); chessTask = null; }

        if (result == ChessPuzzle.Session.RES_CHECKMATE) {
            chessView.setLocked(true);
            chessStatus.setTextColor(Pal.dark ? 0xFF66BB6A : 0xFF2E7D32);
            chessStatus.setText(S.g(S.lim_chess_win, Limits.BONUS_MIN));
            if (chessHintBtn != null) chessHintBtn.setVisibility(View.GONE);
            bonusGrantPending = true;
            ChessPuzzle.advance(this);
            Limits.grantBonus(this, subj, Limits.BONUS_MIN);
            chessTask = () -> {
                chessTask = null;
                if (!isFinishing() && bonusGrantPending) {
                    bonusGrantPending = false;
                    chessSession = null;
                    unlockAndOpen();
                }
            };
            h.postDelayed(chessTask, 900L);
            return;
        }

        if (result == ChessPuzzle.Session.RES_CORRECT_WAIT_BLACK) {
            chessView.setLocked(true);
            chessStatus.setTextColor(Pal.dim);
            chessStatus.setText(S.g(S.lim_chess_wait));
            chessTask = () -> {
                chessTask = null;
                if (chessSession == null || chessView == null || chessStatus == null) return;
                chessSession.playBlackReply();
                chessView.setLocked(false);
                chessView.invalidate();
                chessStatus.setTextColor(Pal.fg);
                chessStatus.setText(chessSession.movesLeft <= 1
                        ? S.g(S.lim_chess_one_left)
                        : S.g(S.lim_chess_moves_left, chessSession.movesLeft));
            };
            h.postDelayed(chessTask, 450L);
            return;
        }

        if (result == ChessPuzzle.Session.RES_WRONG) {
            chessView.setLocked(true);
            chessStatus.setTextColor(Pal.dark ? 0xFFFF6E6E : 0xFFD32F2F);
            chessStatus.setText(S.g(S.lim_chess_wrong));
            if (chessHintBtn != null && chessSession.attempts >= 2) {
                chessHintBtn.setVisibility(View.VISIBLE);
            }
            chessTask = () -> {
                chessTask = null;
                if (chessSession == null || chessView == null || chessStatus == null) return;
                chessSession.revertWrong();
                chessView.setLocked(false);
                chessView.invalidate();
                chessStatus.setTextColor(Pal.fg);
                chessStatus.setText(chessSession.movesLeft < chessSession.puzzle.movesToMate
                        ? (chessSession.movesLeft <= 1
                                ? S.g(S.lim_chess_one_left)
                                : S.g(S.lim_chess_moves_left, chessSession.movesLeft))
                        : S.g(S.lim_chess_turn));
            };
            h.postDelayed(chessTask, 700L);
        }
    }

    private void hideKb() {
        View v = getCurrentFocus();
        if (v != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        }
    }

    private void unlockAndOpen() {
        stopTick();
        hideKb();
        showingPkg = null;
        Limits.markUnlocked(this, subj, rule);
        Limits.startActive(this, pkg);
        Limits.expectLaunch(pkg);
        LockService.expectLaunch(pkg);
        LockService.scheduleFor(pkg);
        if (cn != null) Limits.launchTarget(this, pkg, cn, user, appKey);
        else if (wentHome) Limits.launchByPkg(this, pkg);
        finish();
    }

    private void cancelAndExit() {
        stopTick();
        hideKb();
        showingPkg = null;
        Limits.flushActive(this);
        Limits.exitingPkg = pkg;
        Limits.exitingUntil = System.currentTimeMillis() + 350L;
        if (cn == null) {
            boolean went = LockService.goHome();
            if (!went) {
                try {
                    startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception ignored) { }
            }
        }
        finish();
    }

    @Override protected void onPause() {
        super.onPause();
        if (pkg != null && pkg.equals(showingPkg)) showingPkg = null;
        if (chessTask != null) { h.removeCallbacks(chessTask); chessTask = null; }
        if (reason == Limits.REASON_GATE && tick != null && openBtn != null && !openBtn.isEnabled()) {
            waitPaused = true;
            stopTick();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (pkg != null && !isFinishing()) showingPkg = pkg;
        if (bonusGrantPending) {
            bonusGrantPending = false;
            chessSession = null;
            unlockAndOpen();
            return;
        }
        if (chessSession != null && chessSession.awaitingBlack && chessView != null && chessStatus != null) {
            chessSession.playBlackReply();
            chessView.setLocked(false);
            chessView.invalidate();
            chessStatus.setTextColor(Pal.fg);
            chessStatus.setText(chessSession.movesLeft <= 1
                    ? S.g(S.lim_chess_one_left)
                    : S.g(S.lim_chess_moves_left, chessSession.movesLeft));
        } else if (chessSession != null && chessSession.badFrom >= 0 && chessView != null && chessStatus != null) {
            chessSession.revertWrong();
            chessView.setLocked(false);
            chessView.invalidate();
            chessStatus.setTextColor(Pal.fg);
            chessStatus.setText(chessSession.movesLeft < chessSession.puzzle.movesToMate
                    ? (chessSession.movesLeft <= 1
                            ? S.g(S.lim_chess_one_left)
                            : S.g(S.lim_chess_moves_left, chessSession.movesLeft))
                    : S.g(S.lim_chess_turn));
        }
        if (waitPaused && reason == Limits.REASON_GATE && openBtn != null && !openBtn.isEnabled()) {
            waitPaused = false;
            waitEndElapsed = SystemClock.elapsedRealtime() + waitTotalMs;
            startWaitTick();
        }
    }

    @Override public void onBackPressed() { cancelAndExit(); }

    @Override protected void onDestroy() {
        stopTick();
        if (pkg != null && pkg.equals(showingPkg)) showingPkg = null;
        super.onDestroy();
    }
}

