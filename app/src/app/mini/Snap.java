 
package app.mini;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import java.util.List;

/** Shared smart-snap alignment math, haptic tick feedback, and hairline guide renderer for Home & Widgets. */
final class Snap {
    static final class Guides extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float gx = Float.NaN, gy = Float.NaN;
        private float prevX = Float.NaN, prevY = Float.NaN;

        Guides(Context c) {
            super(c);
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        /** Updates active snap guides and fires a crisp haptic tick whenever a new line locks. */
        void update(float x, float y) {
            boolean newX = !Float.isNaN(x) && (Float.isNaN(prevX) || Math.abs(x - prevX) > 1.5f);
            boolean newY = !Float.isNaN(y) && (Float.isNaN(prevY) || Math.abs(y - prevY) > 1.5f);
            if (newX || newY) UI.tick(this);
            prevX = x;
            prevY = y;
            if (same(gx, x) && same(gy, y)) return;
            gx = x;
            gy = y;
            invalidate();
        }

        void clear() {
            prevX = Float.NaN;
            prevY = Float.NaN;
            if (Float.isNaN(gx) && Float.isNaN(gy)) return;
            gx = Float.NaN;
            gy = Float.NaN;
            invalidate();
        }

        private static boolean same(float a, float b) {
            return (Float.isNaN(a) && Float.isNaN(b)) || Math.abs(a - b) < 0.25f;
        }

        @Override protected void onDraw(Canvas c) {
            if (Float.isNaN(gx) && Float.isNaN(gy)) return;
            p.setColor((Pal.fg & 0x00FFFFFF) | 0xBF000000);
            p.setStrokeWidth(Math.max(1f, UI.dp(1.2f)));
            if (!Float.isNaN(gx)) c.drawLine(gx, 0, gx, getHeight(), p);
            if (!Float.isNaN(gy)) c.drawLine(0, gy, getWidth(), gy, p);
        }
    }

    /** Finds closest snap delta for a moving span [start, start + size] against candidate lines. Returns [delta, lineOrNaN]. */
    static float[] snapSpan(float start, float size, List<Float> cands, float thresh) {
        float[] pts = {start, start + size / 2f, start + size};
        float bestD = thresh + 0.001f;
        float bestLine = Float.NaN;
        float bestShift = 0f;
        for (int i = 0; i < cands.size(); i++) {
            float c = cands.get(i);
            for (int j = 0; j < 3; j++) {
                float d = c - pts[j];
                float ad = Math.abs(d);
                if (ad < Math.abs(bestD)) {
                    bestD = ad;
                    bestShift = d;
                    bestLine = c;
                }
            }
        }
        return new float[] {Float.isNaN(bestLine) ? 0f : bestShift, bestLine};
    }

    /** Finds closest snap delta for a single edge (resize handles). Returns [delta, lineOrNaN]. */
    static float[] snapEdge(float val, List<Float> cands, float thresh) {
        float bestD = thresh + 0.001f;
        float bestLine = Float.NaN;
        float bestShift = 0f;
        for (int i = 0; i < cands.size(); i++) {
            float c = cands.get(i);
            float d = c - val;
            float ad = Math.abs(d);
            if (ad < bestD) {
                bestD = ad;
                bestShift = d;
                bestLine = c;
            }
        }
        return new float[] {Float.isNaN(bestLine) ? 0f : bestShift, bestLine};
    }

    static void addRect(List<Float> xs, List<Float> ys, float l, float t, float r, float b) {
        xs.add(l);
        xs.add((l + r) / 2f);
        xs.add(r);
        ys.add(t);
        ys.add((t + b) / 2f);
        ys.add(b);
    }
}

