 
package app.mini;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Build;
import android.util.DisplayMetrics;
import android.widget.ImageView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Low-RAM custom wallpaper stored as a downscaled RGB_565 JPEG with live opacity and blur. */
final class Wall {
    static final int REQ_WALL = 13;
    private static volatile int gen;

    private Wall() { }

    static File file(Context c) {
        return new File(c.getFilesDir(), "wall.jpg");
    }

    static boolean exists(Context c) {
        File f = file(c);
        return f.isFile() && f.length() > 0;
    }

    static void pick(MainActivity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        try { a.startActivityForResult(i, REQ_WALL); } catch (Exception ignored) { }
    }

    /** Downscales the picked image to screen size and saves a compact JPEG off the UI thread. */
    static boolean save(Context c, Uri uri) {
        try {
            DisplayMetrics dm = c.getResources().getDisplayMetrics();
            int maxDim = Math.max(dm.widthPixels, dm.heightPixels);
            if (maxDim < 720) maxDim = 1280;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in == null) return false;
                BitmapFactory.decodeStream(in, null, o);
            }
            int w = o.outWidth, h = o.outHeight;
            if (w <= 0 || h <= 0) return false;
            int sample = 1;
            while (Math.max(w, h) / (sample * 2) >= maxDim) sample *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap bmp;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in == null) return false;
                bmp = BitmapFactory.decodeStream(in, null, o);
            }
            if (bmp == null) return false;
            File out = file(c);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos);
            }
            bmp.recycle();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static void remove(Context c) {
        file(c).delete();
    }

    /** Applies saved wallpaper, opacity, and blur to v (no work when no wallpaper is set). */
    static void apply(MainActivity a, ImageView v) {
        if (!exists(a)) {
            v.setImageDrawable(null);
            if (Build.VERSION.SDK_INT >= 31) v.setRenderEffect(null);
            v.setVisibility(android.view.View.GONE);
            return;
        }
        int alpha = Math.max(0, Math.min(100, Prefs.i(Prefs.WALL_ALPHA, 100)));
        int blur = Math.max(0, Math.min(25, Prefs.i(Prefs.WALL_BLUR, 0)));
        v.setVisibility(alpha == 0 ? android.view.View.GONE : android.view.View.VISIBLE);
        v.setImageAlpha(Math.round(alpha * 2.55f));
        if (Build.VERSION.SDK_INT >= 31) {
            v.setRenderEffect(blur > 0 ? RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP) : null);
        }
        final boolean needSoftwareBlur = Build.VERSION.SDK_INT < 31 && blur > 0;
        final int radius = blur;
        final int g = ++gen;
        Apps.io.execute(() -> {
            if (g != gen) return;
            Bitmap b = decode(a, needSoftwareBlur ? 4 : 1);
            if (b != null && needSoftwareBlur) {
                Bitmap blurred = boxBlur(b, Math.max(1, radius / 2));
                if (blurred != b) b.recycle();
                b = blurred;
            }
            if (g != gen) { if (b != null) b.recycle(); return; }
            final Bitmap out = b;
            Apps.post(a, () -> {
                if (out == null || g != gen) { if (out != null) out.recycle(); return; }
                v.setImageBitmap(out);
            });
        });
    }

    /** Updates opacity (and API 31+ blur) instantly during slider drag without re-decoding. */
    static void preview(ImageView v, int alphaPct, int blur) {
        v.setVisibility(alphaPct == 0 ? android.view.View.GONE : android.view.View.VISIBLE);
        v.setImageAlpha(Math.round(alphaPct * 2.55f));
        if (Build.VERSION.SDK_INT >= 31) {
            v.setRenderEffect(blur > 0 ? RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP) : null);
        }
    }

    private static Bitmap decode(Context c, int extraSample) {
        try {
            DisplayMetrics dm = c.getResources().getDisplayMetrics();
            int target = Math.max(dm.widthPixels, dm.heightPixels) / extraSample;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file(c).getPath(), o);
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= Math.max(128, target)) sample *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(file(c).getPath(), o);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Compact 2-pass separable box blur for Android 5–11 (runs on downsampled RGB_565 bitmap). */
    private static Bitmap boxBlur(Bitmap src, int r) {
        int w = src.getWidth(), h = src.getHeight();
        if (w <= 2 || h <= 2 || r < 1) return src;
        int[] p = new int[w * h];
        int[] tmp = new int[w * h];
        src.getPixels(p, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 2; pass++) {
            blurH(p, tmp, w, h, r);
            blurV(tmp, p, w, h, r);
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        out.setPixels(p, 0, w, 0, 0, w, h);
        return out;
    }

    private static void blurH(int[] in, int[] out, int w, int h, int r) {
        int d = r * 2 + 1;
        for (int y = 0; y < h; y++) {
            int off = y * w, rs = 0, gs = 0, bs = 0;
            for (int i = -r; i <= r; i++) {
                int c = in[off + Math.max(0, Math.min(w - 1, i))];
                rs += (c >> 16) & 255; gs += (c >> 8) & 255; bs += c & 255;
            }
            for (int x = 0; x < w; x++) {
                out[off + x] = 0xFF000000 | ((rs / d) << 16) | ((gs / d) << 8) | (bs / d);
                int add = in[off + Math.min(w - 1, x + r + 1)];
                int sub = in[off + Math.max(0, x - r)];
                rs += ((add >> 16) & 255) - ((sub >> 16) & 255);
                gs += ((add >> 8) & 255) - ((sub >> 8) & 255);
                bs += (add & 255) - (sub & 255);
            }
        }
    }

    private static void blurV(int[] in, int[] out, int w, int h, int r) {
        int d = r * 2 + 1;
        for (int x = 0; x < w; x++) {
            int rs = 0, gs = 0, bs = 0;
            for (int i = -r; i <= r; i++) {
                int c = in[Math.max(0, Math.min(h - 1, i)) * w + x];
                rs += (c >> 16) & 255; gs += (c >> 8) & 255; bs += c & 255;
            }
            for (int y = 0; y < h; y++) {
                out[y * w + x] = 0xFF000000 | ((rs / d) << 16) | ((gs / d) << 8) | (bs / d);
                int add = in[Math.min(h - 1, y + r + 1) * w + x];
                int sub = in[Math.max(0, y - r) * w + x];
                rs += ((add >> 16) & 255) - ((sub >> 16) & 255);
                gs += ((add >> 8) & 255) - ((sub >> 8) & 255);
                bs += (add & 255) - (sub & 255);
            }
        }
    }
}
