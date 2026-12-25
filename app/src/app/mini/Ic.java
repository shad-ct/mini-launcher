 
package app.mini;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/**
 * Icons drawn from path data instead of one vector XML file each. Every file in the APK costs about 450 B
 * (headers, two signature digests, an arsc entry), so 6 icons as code are smaller. Spec per icon:
 * "viewport,dx,dy;layer;layer", a layer is F(fill) or S(stroke width):(round caps and joins) then SVG path data.
 */
final class Ic extends Drawable {
    static final int BACK = 0, DOWN = 1, X = 2, CHECK = 3, EMPTY = 4, SWIPE = 5, EDIT = 6, PHONE_ONLY = 7,
            EYE_OFF = 8, INFO = 9, HEART = 10, PHONE = 11, TRASH = 12, CLOCK = 13, HOME = 14, RESET = 15,
            LOCK = 16, GEAR = 17, BELL = 18, APPS = 19, WIDGET = 20, SHIELD = 21, MOVE = 22, HOME_OFF = 23;
    private static final String[] SPEC = {
        "24,0,0;S1.5:M19 12H5M11 6L5 12 11 18",
        "24,0,0;S1.5:M6 9l6 6 6-6",
        "24,0,0;S1.5:M7 7L17 17M17 7L7 17",
        "24,0,-0.25;S1.5:M5 12.5L9.5 17 19 7.5",
        "24,0,0;S.72:M3 13l3-8h12l3 8v6H3zM3 13h5l1 3h6l1-3h5",
        "24,0,0;S1.25:M14 7l-5 5 5 5M20 7l-5 5 5 5M4 12h3",
        "24,.5,-.5;S1.5:M4 20H8L19 9 15 5 4 16ZM13 7L17 11",
        "24,0,0;FM6.6 3h3.2l1.4 4.7-2.2 1.6c1 2.2 2.8 4 5 5l1.6-2.2L20.3 13.5v3.2c0 1.6-1.3 2.9-2.9 2.9C10.1 19.6 3.7 13.2 3.7 5.9 3.7 4.3 5 3 6.6 3Z",
        "24,0,0;S1.5:M3 3L21 21M10 10C9 11 9 13 10 14C11 15 13 15 14 14M6.5 6.5C4 8.2 2 12 2 12C2 12 6 19 12 19C14 19 15.8 18.2 17.5 17M10 5.3C10.6 5.1 11.3 5 12 5C18 5 22 12 22 12C22 12 20.6 14.4 18.5 16",
        "24,0,0;S1.5:M12 3A9 9 0 1 0 12 21A9 9 0 1 0 12 3ZM12 11V16M12 8H12.01",
        "24,0,0;FM12 21l-1.5-1.4C5.4 15.4 2 12.3 2 8.5 2 5.4 4.4 3 7.5 3c1.7 0 3.4 .8 4.5 2.1C13.1 3.8 14.8 3 16.5 3 19.6 3 22 5.4 22 8.5c0 3.8-3.4 6.9-8.5 11.1z",
        "40,8,8;FM-8 12A20 20 0 1 1 32 12A20 20 0 1 1 -8 12ZM6 3H9.5L11 8 8.7 9.7C9.8 12 12 14.2 14.3 15.3L16 13 21 14.5V18C21 19.7 19.7 21 18 21 10.8 21 3 13.2 3 6 3 4.3 4.3 3 6 3Z",
        "24,0,0;S1.5:M4 7H20M9 7V5H15V7M6 7L7 20H17L18 7M10 11V16M14 11V16",
        "24,0,0;S1.5:M12 3A9 9 0 1 0 12 21A9 9 0 1 0 12 3ZM12 7V12L15.5 14",
        "24,0,0;S1.5:M4 11L12 4L20 11M6 10V20H18V10M10 20V14H14V20",
        "24,0,0;S1.5:M4 12A8 8 0 1 1 6.3 17.7M4 7V12H9",
        "24,0,0;S1.5:M6 11H18V20H6ZM8 11V8A4 4 0 0 1 16 8V11",
        "24,0,0;S1.5:M12 9A3 3 0 1 0 12 15A3 3 0 1 0 12 9ZM12 2V5M12 19V22M2 12H5M19 12H22M4.9 4.9L7 7M17 17L19.1 19.1M19.1 4.9L17 7M7 17L4.9 19.1",
        "24,0,0;S1.5:M18 16V11A6 6 0 0 0 6 11V16L4 18H20ZM10 21H14",
        "24,0,0;S1.5:M4 4H10V10H4ZM14 4H20V10H14ZM4 14H10V20H4ZM14 14H20V20H14Z",
        "24,0,0;S1.5:M4 4H11V13H4ZM13 4H20V9H13ZM13 11H20V20H13ZM4 15H11V20H4Z",
        "24,0,0;S1.5:M12 3L19 6V12C19 16.5 16 19.5 12 21C8 19.5 5 16.5 5 12V6ZM9.5 12L11.2 13.7L14.8 10",
        "24,0,0;S1.5:M12 3V21M3 12H21M9 6L12 3L15 6M9 18L12 21L15 18M6 9L3 12L6 15M18 9L21 12L18 15",
        "24,0,0;S1.5:M4 11L12 4L20 11M6 10V20H18V10M9.5 12L14.5 17M14.5 12L9.5 17",
    };
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG), ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private android.graphics.Bitmap bmp;
    private final Path[] path;
    private final float[] stroke;
    private final float vw, dx, dy;
    private final boolean mirror;

    Ic(int id) {
        String[] s = SPEC[id].split(";");
        String[] h = s[0].split(",");
        vw = Float.parseFloat(h[0]);
        dx = Float.parseFloat(h[1]);
        dy = Float.parseFloat(h[2]);
        mirror = id == BACK;
        path = new Path[s.length - 1];
        stroke = new float[s.length - 1];
        for (int i = 1; i < s.length; i++) {
            String d = s[i].substring(1);
            if (s[i].charAt(0) == 'S') {
                int c = d.indexOf(':');
                stroke[i - 1] = Float.parseFloat(d.substring(0, c));
                d = d.substring(c + 1);
            }
            path[i - 1] = parse(d);
            path[i - 1].setFillType(Path.FillType.EVEN_ODD); // a shape inside another is a hole (phone button)
        }
        ink.setColor(0xFFFFFFFF);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeJoin(Paint.Join.ROUND);
    }

    /**
     * Like VectorDrawable: the paths are rasterised once at the size they are drawn on screen (bounds times the
     * canvas scale, so an ImageView that scales the icon stays crisp), then blitted 1:1.
     */
    @Override public void draw(Canvas c) {
        android.graphics.Rect b = getBounds();
        if (b.width() <= 0 || b.height() <= 0) return;
        float[] v = new float[9];
        c.getMatrix().getValues(v);
        float sx = Math.abs(v[0]), sy = Math.abs(v[4]);
        int w = Math.max(1, (int) (b.width() * (sx > 0 ? sx : 1))), h = Math.max(1, (int) (b.height() * (sy > 0 ? sy : 1)));
        if (bmp == null || bmp.getWidth() != w || bmp.getHeight() != h) {
            bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            Canvas bc = new Canvas(bmp);
            // Transform the path points, scale the stroke width, draw unscaled (as VectorDrawable does).
            float k = w / vw;
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setScale(k, h / vw);
            m.preTranslate(dx, dy);
            Path t = new Path();
            for (int i = 0; i < path.length; i++) {
                ink.setStyle(stroke[i] > 0 ? Paint.Style.STROKE : Paint.Style.FILL);
                ink.setStrokeWidth(stroke[i] * k);
                path[i].transform(m, t);
                bc.drawPath(t, ink);
            }
        }
        if (mirror && UI.rtl()) { c.save(); c.translate(b.left + b.right, 0); c.scale(-1, 1); c.drawBitmap(bmp, null, b, p); c.restore(); }
        else c.drawBitmap(bmp, null, b, p);
    }

    /** Like the vector XML (24dp): views that centre the drawable without scaling (SetupScreen's check chip) rely on it. */
    @Override public int getIntrinsicWidth() { return UI.dp((int) vw); }
    @Override public int getIntrinsicHeight() { return UI.dp((int) vw); }

    @Override public void setAlpha(int a) { p.setAlpha(a); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    private static String ds;
    private static int di;

    private static boolean more() {
        while (di < ds.length() && ds.charAt(di) == ' ') di++;
        if (di >= ds.length()) return false;
        char c = ds.charAt(di);
        return c == '-' || c == '.' || (c >= '0' && c <= '9');
    }

    private static float num() {
        more();
        int st = di;
        boolean dot = false;
        if (ds.charAt(di) == '-') di++;
        while (di < ds.length()) {
            char c = ds.charAt(di);
            if (c >= '0' && c <= '9') di++;
            else if (c == '.' && !dot) { dot = true; di++; }
            else break;
        }
        return Float.parseFloat(ds.substring(st, di));
    }

    /** SVG path data (M L H V C S A Z, absolute and relative) to a Path; arcs follow the platform's VectorDrawable maths. */
    private static Path parse(String d) {
        ds = d;
        di = 0;
        Path p = new Path();
        float x = 0, y = 0, sx = 0, sy = 0, lx = 0, ly = 0;
        boolean smooth = false;
        char cmd = 0;
        while (true) {
            while (di < d.length() && d.charAt(di) == ' ') di++;
            if (di >= d.length()) break;
            char c = d.charAt(di);
            if (c > '9' && c != '.') { di++; cmd = c; } else if (cmd == 'z' || cmd == 'Z') break;
            boolean r = cmd >= 'a';
            float ox = r ? x : 0, oy = r ? y : 0;
            boolean wasSmooth = smooth;
            smooth = false;
            switch (cmd | 32) {
                case 'm': x = num() + ox; y = num() + oy; p.moveTo(x, y); sx = x; sy = y; cmd = r ? 'l' : 'L'; break;
                case 'l': x = num() + ox; y = num() + oy; p.lineTo(x, y); break;
                case 'h': x = num() + ox; p.lineTo(x, y); break;
                case 'v': y = num() + oy; p.lineTo(x, y); break;
                case 'c': case 's': {
                    float x1, y1;
                    if ((cmd | 32) == 'c') { x1 = num() + ox; y1 = num() + oy; }
                    else { x1 = wasSmooth ? 2 * x - lx : x; y1 = wasSmooth ? 2 * y - ly : y; }
                    lx = num() + ox; ly = num() + oy;
                    float ex = num() + ox, ey = num() + oy;
                    p.cubicTo(x1, y1, lx, ly, ex, ey);
                    x = ex; y = ey; smooth = true;
                    break;
                }
                case 'a': {
                    float rx = num(), ry = num(), rot = num(), big = num(), sw = num();
                    float ex = num() + ox, ey = num() + oy;
                    arc(p, x, y, ex, ey, rx, ry, rot, big != 0, sw != 0);
                    x = ex; y = ey;
                    break;
                }
                default: p.close(); x = sx; y = sy;
            }
        }
        return p;
    }

    private static void arc(Path p, double x0, double y0, double x1, double y1, double a, double b, double theta, boolean big, boolean pos) {
        double t = Math.toRadians(theta), ct = Math.cos(t), st = Math.sin(t);
        double x0p = (x0 * ct + y0 * st) / a, y0p = (-x0 * st + y0 * ct) / b;
        double x1p = (x1 * ct + y1 * st) / a, y1p = (-x1 * st + y1 * ct) / b;
        double dx = x0p - x1p, dy = y0p - y1p, xm = (x0p + x1p) / 2, ym = (y0p + y1p) / 2;
        double dsq = dx * dx + dy * dy;
        if (dsq == 0) return;
        double disc = 1 / dsq - 0.25;
        if (disc < 0) {
            float adj = (float) (Math.sqrt(dsq) / 1.99999);
            arc(p, x0, y0, x1, y1, a * adj, b * adj, theta, big, pos);
            return;
        }
        double s = Math.sqrt(disc), sdx = s * dx, sdy = s * dy, cx, cy;
        if (big == pos) { cx = xm - sdy; cy = ym + sdx; } else { cx = xm + sdy; cy = ym - sdx; }
        double e0 = Math.atan2(y0p - cy, x0p - cx), e1 = Math.atan2(y1p - cy, x1p - cx);
        double sweep = e1 - e0;
        if (pos != (sweep >= 0)) sweep += sweep > 0 ? -2 * Math.PI : 2 * Math.PI;
        cx *= a; cy *= b;
        double tcx = cx;
        cx = cx * ct - cy * st;
        cy = tcx * st + cy * ct;
        int n = (int) Math.ceil(Math.abs(sweep * 4 / Math.PI));
        double step = sweep / n, ex1 = x0, ey1 = y0;
        double ep1x = -a * ct * Math.sin(e0) - b * st * Math.cos(e0), ep1y = -a * st * Math.sin(e0) + b * ct * Math.cos(e0);
        for (int i = 0; i < n; i++) {
            double e2 = e0 + step, c2 = Math.cos(e2), s2 = Math.sin(e2);
            double ex2 = cx + a * ct * c2 - b * st * s2, ey2 = cy + a * st * c2 + b * ct * s2;
            double ep2x = -a * ct * s2 - b * st * c2, ep2y = -a * st * s2 + b * ct * c2;
            double td = Math.tan((e2 - e0) / 2), al = Math.sin(e2 - e0) * (Math.sqrt(4 + 3 * td * td) - 1) / 3;
            p.cubicTo((float) (ex1 + al * ep1x), (float) (ey1 + al * ep1y), (float) (ex2 - al * ep2x), (float) (ey2 - al * ep2y), (float) ex2, (float) ey2);
            e0 = e2; ex1 = ex2; ey1 = ey2; ep1x = ep2x; ep1y = ep2y;
        }
    }
}
