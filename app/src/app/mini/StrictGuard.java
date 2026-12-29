 
package app.mini;

import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Random;

/**
 * Friction guard for Screen time settings when "Protect limits" is enabled.
 * Adding new limits or turning protection ON is always instant; disabling, editing,
 * or deleting existing limits/groups requires completing the configured challenge.
 */
final class StrictGuard {
    private static final Random RNG = new Random();

    private StrictGuard() { }

    static void guard(MainActivity a, Runnable onPass) {
        if (!Limits.strictOn(a)) {
            onPass.run();
            return;
        }
        int mode = Limits.strictMode(a);
        if (mode == Limits.STRICT_CHESS) showChess(a, onPass);
        else if (mode == Limits.STRICT_MATH) showMath(a, onPass);
        else showWait(a, onPass);
    }

    private static void showWait(MainActivity a, Runnable onPass) {
        final Handler h = new Handler(Looper.getMainLooper());
        final long totalMs = Limits.STRICT_WAIT_SEC * 1000L;
        final long endAt = SystemClock.elapsedRealtime() + totalMs;
        final boolean[] done = {false};

        LinearLayout body = UI.col(a);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(UI.dp(24), UI.dp(4), UI.dp(24), UI.dp(8));

        TextView msg = UI.tv(a, S.g(S.lim_strict_wait_msg, Limits.STRICT_WAIT_SEC), UI.TS_ROW, Pal.dim);
        msg.setGravity(Gravity.CENTER);
        body.addView(msg);

        TextView big = UI.tv(a, String.valueOf(Limits.STRICT_WAIT_SEC), 40, Pal.fg);
        big.setTypeface(UI.tf, Typeface.BOLD);
        big.setGravity(Gravity.CENTER);
        big.setTextSize(TypedValue.COMPLEX_UNIT_SP, 40 * UI.fs);
        big.setPadding(0, UI.dp(12), 0, UI.dp(14));
        body.addView(big);

        FrameLayout track = new FrameLayout(a);
        track.setBackground(UI.round(Pal.track, UI.R_BAR));
        View fill = new View(a);
        fill.setBackground(UI.round(Pal.fg, UI.R_BAR));
        track.addView(fill, new FrameLayout.LayoutParams(0, -1));
        LinearLayout.LayoutParams tp = UI.lp(-1, UI.dp(6));
        tp.bottomMargin = UI.dp(16);
        body.addView(track, tp);

        LinearLayout row = UI.row(a);
        row.setGravity(Gravity.END);
        TextView cancel = UI.btn(a, S.g(S.cancel), false);
        TextView go = UI.btn(a, S.g(S.lim_strict_go), true);
        go.setEnabled(false);
        go.setAlpha(0.35f);
        row.addView(cancel, UI.lp(-2, -2));
        LinearLayout.LayoutParams gp = UI.lp(-2, -2);
        gp.setMarginStart(UI.dp(8));
        row.addView(go, gp);
        body.addView(row, UI.lp(-1, -2));

        final BottomSheet sheet = new BottomSheet(a).title(S.lim_strict_guard).view(body);
        final Runnable[] tickRef = new Runnable[1];
        Runnable stop = () -> { done[0] = true; if (tickRef[0] != null) h.removeCallbacks(tickRef[0]); };
        sheet.onClose(stop);
        UI.clk(cancel, sheet::dismiss);
        UI.clk(go, () -> {
            if (!go.isEnabled()) return;
            stop.run();
            sheet.dismiss();
            onPass.run();
        });

        tickRef[0] = new Runnable() {
            @Override public void run() {
                if (done[0] || sheet.closing) return;
                long left = endAt - SystemClock.elapsedRealtime();
                if (left <= 0) {
                    big.setText("0");
                    int w = track.getWidth();
                    if (w > 0) {
                        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) fill.getLayoutParams();
                        lp.width = w;
                        fill.setLayoutParams(lp);
                    }
                    go.setEnabled(true);
                    go.setAlpha(1f);
                    return;
                }
                big.setText(String.valueOf((left + 999) / 1000));
                int w = track.getWidth();
                if (w > 0) {
                    float f = Math.max(0f, Math.min(1f, 1f - left / (float) totalMs));
                    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) fill.getLayoutParams();
                    lp.width = Math.round(w * f);
                    fill.setLayoutParams(lp);
                }
                h.postDelayed(this, 100);
            }
        };
        sheet.show();
        h.post(tickRef[0]);
    }

    private static void showChess(MainActivity a, Runnable onPass) {
        final Handler h = new Handler(Looper.getMainLooper());
        final Runnable[] taskRef = new Runnable[1];
        final ChessPuzzle.Session session = new ChessPuzzle.Session(ChessPuzzle.current(a));

        LinearLayout body = UI.col(a);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(UI.dp(16), UI.dp(2), UI.dp(16), UI.dp(6));

        TextView sub = UI.tv(a,
                session.puzzle.name + "  •  " + S.g(S.lim_strict_chess_msg),
                UI.TS_CAPTION, Pal.dim);
        sub.setGravity(Gravity.CENTER);
        body.addView(sub);

        TextView status = UI.tv(a, S.g(S.lim_chess_turn), UI.TS_ROW, Pal.fg);
        status.setTypeface(UI.tf, Typeface.BOLD);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, UI.dp(6), 0, UI.dp(10));
        body.addView(status);

        int sw = a.getResources().getDisplayMetrics().widthPixels - Ins.l - Ins.r - UI.dp(48);
        int sh = Math.round(a.getResources().getDisplayMetrics().heightPixels * 0.44f);
        int boardSz = Math.max(UI.dp(210), Math.min(sw, sh));

        ChessBoardView bv = new ChessBoardView(a);
        LinearLayout.LayoutParams bp = UI.lp(boardSz, boardSz);
        bp.bottomMargin = UI.dp(12);
        body.addView(bv, bp);

        LinearLayout row = UI.row(a);
        row.setGravity(Gravity.CENTER);
        TextView cancel = UI.btn(a, S.g(S.cancel), false);
        TextView retry = UI.btn(a, S.g(S.lim_chess_retry), false);
        TextView hint = UI.btn(a, S.g(S.lim_chess_hint), true);
        hint.setVisibility(View.GONE);
        LinearLayout.LayoutParams cLp = UI.lp(0, -2); cLp.weight = 1;
        LinearLayout.LayoutParams rLp = UI.lp(0, -2); rLp.weight = 1; rLp.setMarginStart(UI.dp(8));
        LinearLayout.LayoutParams hLp = UI.lp(0, -2); hLp.weight = 1; hLp.setMarginStart(UI.dp(8));
        row.addView(cancel, cLp);
        row.addView(retry, rLp);
        row.addView(hint, hLp);
        body.addView(row, UI.lp(-1, -2));

        final BottomSheet sheet = new BottomSheet(a).title(S.lim_strict_guard).view(body);
        sheet.onClose(() -> { if (taskRef[0] != null) h.removeCallbacks(taskRef[0]); });

        bv.bind(session, res -> {
            if (taskRef[0] != null) { h.removeCallbacks(taskRef[0]); taskRef[0] = null; }
            if (res == ChessPuzzle.Session.RES_CHECKMATE) {
                bv.setLocked(true);
                status.setTextColor(Pal.dark ? 0xFF66BB6A : 0xFF2E7D32);
                status.setText(S.g(S.lim_strict_go));
                hint.setVisibility(View.GONE);
                ChessPuzzle.advance(a);
                taskRef[0] = () -> {
                    taskRef[0] = null;
                    if (!sheet.closing) {
                        sheet.dismiss();
                        onPass.run();
                    }
                };
                h.postDelayed(taskRef[0], 550L);
            } else if (res == ChessPuzzle.Session.RES_CORRECT_WAIT_BLACK) {
                bv.setLocked(true);
                status.setTextColor(Pal.dim);
                status.setText(S.g(S.lim_chess_wait));
                taskRef[0] = () -> {
                    taskRef[0] = null;
                    if (sheet.closing) return;
                    session.playBlackReply();
                    bv.setLocked(false);
                    bv.invalidate();
                    status.setTextColor(Pal.fg);
                    status.setText(session.movesLeft <= 1
                            ? S.g(S.lim_chess_one_left)
                            : S.g(S.lim_chess_moves_left, session.movesLeft));
                };
                h.postDelayed(taskRef[0], 450L);
            } else if (res == ChessPuzzle.Session.RES_WRONG) {
                bv.setLocked(true);
                status.setTextColor(Pal.dark ? 0xFFFF6E6E : 0xFFD32F2F);
                status.setText(S.g(S.lim_chess_wrong));
                if (session.attempts >= 2) hint.setVisibility(View.VISIBLE);
                taskRef[0] = () -> {
                    taskRef[0] = null;
                    if (sheet.closing) return;
                    session.revertWrong();
                    bv.setLocked(false);
                    bv.invalidate();
                    status.setTextColor(Pal.fg);
                    status.setText(session.movesLeft < session.puzzle.movesToMate
                            ? (session.movesLeft <= 1
                                    ? S.g(S.lim_chess_one_left)
                                    : S.g(S.lim_chess_moves_left, session.movesLeft))
                            : S.g(S.lim_chess_turn));
                };
                h.postDelayed(taskRef[0], 700L);
            }
        });

        UI.clk(cancel, sheet::dismiss);
        UI.clk(retry, () -> {
            if (taskRef[0] != null) { h.removeCallbacks(taskRef[0]); taskRef[0] = null; }
            session.reset();
            bv.clearSelection();
            bv.setLocked(false);
            bv.invalidate();
            status.setTextColor(Pal.fg);
            status.setText(S.g(S.lim_chess_turn));
        });
        UI.clk(hint, () -> {
            if (session.solved || session.awaitingBlack) return;
            session.revealHint();
            bv.invalidate();
        });
        sheet.show();
    }

    private static void showMath(MainActivity a, Runnable onPass) {
        final int[] ans = new int[1];
        LinearLayout body = UI.col(a);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(UI.dp(24), UI.dp(4), UI.dp(24), UI.dp(8));

        TextView msg = UI.tv(a, S.g(S.lim_strict_math_msg), UI.TS_ROW, Pal.dim);
        msg.setGravity(Gravity.CENTER);
        body.addView(msg);

        TextView prob = UI.tv(a, makeProb(ans), 30, Pal.fg);
        prob.setTypeface(UI.tf, Typeface.BOLD);
        prob.setGravity(Gravity.CENTER);
        prob.setPadding(0, UI.dp(14), 0, UI.dp(12));
        body.addView(prob);

        EditText inp = new EditText(a);
        inp.setSingleLine();
        inp.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        inp.setImeOptions(EditorInfo.IME_ACTION_DONE);
        inp.setGravity(Gravity.CENTER);
        inp.setTypeface(UI.tf, Typeface.BOLD);
        inp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20 * UI.fs);
        inp.setTextColor(Pal.fg);
        inp.setHintTextColor(Pal.dim);
        inp.setHint("?");
        inp.setBackground(UI.round(Pal.field, UI.R_FIELD));
        inp.setMinHeight(UI.dp(48));
        inp.setPadding(UI.dp(16), UI.dp(8), UI.dp(16), UI.dp(8));
        LinearLayout.LayoutParams ep = UI.lp(-1, -2);
        ep.setMargins(UI.dp(12), 0, UI.dp(12), UI.dp(6));
        body.addView(inp, ep);

        TextView err = UI.tv(a, "", UI.TS_CAPTION, Pal.dark ? 0xFFFF6E6E : 0xFFD32F2F);
        err.setGravity(Gravity.CENTER);
        err.setPadding(0, 0, 0, UI.dp(10));
        body.addView(err);

        LinearLayout row = UI.row(a);
        row.setGravity(Gravity.END);
        TextView cancel = UI.btn(a, S.g(S.cancel), false);
        TextView go = UI.btn(a, S.g(S.lim_strict_go), true);
        row.addView(cancel, UI.lp(-2, -2));
        LinearLayout.LayoutParams gp = UI.lp(-2, -2);
        gp.setMarginStart(UI.dp(8));
        row.addView(go, gp);
        body.addView(row, UI.lp(-1, -2));

        final BottomSheet sheet = new BottomSheet(a).title(S.lim_strict_guard).view(body);
        Runnable check = () -> {
            try {
                if (Integer.parseInt(inp.getText().toString().trim()) == ans[0]) {
                    sheet.dismiss();
                    onPass.run();
                    return;
                }
            } catch (NumberFormatException ignored) { }
            inp.setText("");
            prob.setText(makeProb(ans));
            err.setText(S.g(S.lim_math_wrong));
        };
        inp.setOnEditorActionListener((v, id, ev) -> { check.run(); return true; });
        UI.clk(cancel, sheet::dismiss);
        UI.clk(go, check);
        sheet.show();
        inp.requestFocus();
        inp.postDelayed(() -> {
            if (sheet.closing) return;
            InputMethodManager imm = (InputMethodManager) a.getSystemService(MainActivity.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(inp, InputMethodManager.SHOW_IMPLICIT);
        }, 200);
    }

    private static String makeProb(int[] out) {
        int a = 12 + RNG.nextInt(15), b = 4 + RNG.nextInt(8), c = 7 + RNG.nextInt(18);
        if (RNG.nextBoolean()) {
            out[0] = a * b + c;
            return a + " × " + b + " + " + c;
        }
        int x = 45 + RNG.nextInt(70), y = 18 + RNG.nextInt(55);
        out[0] = x + y;
        return x + " + " + y;
    }
}
