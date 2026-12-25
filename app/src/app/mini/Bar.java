 
package app.mini;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Progress bar supporting 4 drawn styles: 0=solid pill, 1=hairline+dot, 2=segmented, 3=dots. */
final class Bar extends View {
    float v;
    int style;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();
    final int fill;

    @SuppressWarnings("deprecation")
    Bar(Context c) { super(c); fill = c.getResources().getColor(R.color.bar_fill); }

    void set(float f) {
        boolean same = Math.round(getWidth() * f) == Math.round(getWidth() * v) && getWidth() > 0;
        v = Math.max(0f, Math.min(1f, f));
        if (!same) invalidate();
    }

    void setStyle(int s) {
        if (s == style) return;
        style = s;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        int fg = (fill >>> 24) == 0 ? Pal.fg : fill;
        if (style == 1) {
            float cy = h / 2f, lh = Math.max(UI.dp(1.5f), h * 0.25f);
            p.setColor(Pal.track);
            r.set(0, cy - lh / 2f, w, cy + lh / 2f);
            c.drawRoundRect(r, lh / 2f, lh / 2f, p);
            p.setColor(fg);
            float x = w * v;
            r.set(0, cy - lh / 2f, x, cy + lh / 2f);
            c.drawRoundRect(r, lh / 2f, lh / 2f, p);
            float dr = Math.max(UI.dp(3), h * 0.45f);
            c.drawCircle(Math.max(dr, Math.min(w - dr, x)), cy, dr, p);
        } else if (style == 2) {
            int n = 10;
            float gap = UI.dp(3), segW = (w - gap * (n - 1)) / n;
            float rad = Math.min(h / 2f, UI.dp(2));
            for (int i = 0; i < n; i++) {
                float x = i * (segW + gap);
                r.set(x, 0, x + segW, h);
                p.setColor((i + 0.5f) / n <= v ? fg : Pal.track);
                c.drawRoundRect(r, rad, rad, p);
            }
        } else if (style == 3) {
            int n = 12;
            float step = w / n, dr = Math.min(h / 2f, step * 0.36f), cy = h / 2f;
            for (int i = 0; i < n; i++) {
                p.setColor((i + 0.5f) / n <= v ? fg : Pal.track);
                c.drawCircle(step * i + step / 2f, cy, Math.max(UI.dp(1.5f), dr), p);
            }
        } else {
            float rad = Math.min(h / 2f, UI.dp(UI.R_BAR) * Math.max(1f, h / Math.max(1f, UI.dp(6))));
            r.set(0, 0, w, h);
            p.setColor(Pal.track);
            c.drawRoundRect(r, rad, rad, p);
            r.set(0, 0, w * v, h);
            p.setColor(fg);
            c.drawRoundRect(r, rad, rad, p);
        }
    }
}
