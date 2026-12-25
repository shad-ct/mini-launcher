 
package app.mini;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Swipe cue: a solid dot presses at the right, drags left along a faint trail, the arrow brightens at the end,
 * the dot lifts. 1.8 s cycle, three cycles, then a 4 s rest. No allocation per frame; idle when stopped.
 */
final class Cue extends View {
    private static final int CYCLE = 1800, REST = 4000, LOOPS = 3;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable arrow;
    private final float drag = UI.dp(96), r = UI.dp(9);
    private ValueAnimator va;
    private float t = -1; // -1 = static
    private final Runnable again = this::run;
    private boolean live;

    Cue(Context c, int res) {
        super(c);
        arrow = new Ic(res);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(UI.dp(2));
    }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(UI.dp(156), UI.dp(48)); }

    void go() {
        live = true;
        removeCallbacks(again);
        if (UI.dur(CYCLE) == 0) { t = -1; invalidate(); return; }
        postDelayed(again, 800);
    }

    void halt() {
        live = false;
        removeCallbacks(again);
        if (va != null) va.cancel();
        t = -1;
        invalidate();
    }

    private void run() {
        if (!live) return;
        if (va == null) {
            va = ValueAnimator.ofFloat(0, CYCLE * LOOPS);
            va.setDuration(CYCLE * LOOPS);
            va.setInterpolator(null);
            va.addUpdateListener(v -> { t = ((Float) v.getAnimatedValue() % CYCLE) / CYCLE; invalidate(); });
            va.addListener(new AnimatorListenerAdapter() {
                boolean cancelled;
                @Override public void onAnimationStart(Animator a) { cancelled = false; }
                @Override public void onAnimationCancel(Animator a) { cancelled = true; }
                @Override public void onAnimationEnd(Animator a) {
                    t = -1;
                    invalidate();
                    if (!cancelled && live) postDelayed(again, REST);
                }
            });
        }
        va.start();
    }

    private static float ss(float a, float b, float x) {
        x = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return x * x * (3 - 2 * x);
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        float cy = h / 2f, x0 = w - r - UI.dp(2), arrowA = 1f;
        int fg = Pal.fg;
        if (t >= 0) {
            float move = ss(0.12f, 0.62f, t);
            float x = x0 - drag * move;
            float on = ss(0f, 0.1f, t) * (1 - ss(0.78f, 0.9f, t));
            arrowA = 0.3f + 0.7f * ss(0.45f, 0.65f, t) * (1 - ss(0.88f, 1f, t));
            p.setColor(fg);
            p.setAlpha((int) (255 * 0.22f * on));
            c.drawLine(x0, cy, x, cy, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(fg);
            p.setAlpha((int) (255 * on));
            c.drawCircle(x, cy, r * (0.65f + 0.35f * ss(0f, 0.1f, t)) * (1 - 0.25f * ss(0.78f, 0.9f, t)), p);
        }
        arrow.setBounds(0, (h - UI.dp(40)) / 2, UI.dp(40), (h + UI.dp(40)) / 2);
        arrow.setColorFilter(fg, android.graphics.PorterDuff.Mode.SRC_IN);
        arrow.setAlpha((int) (255 * arrowA));
        arrow.draw(c);
    }
}
