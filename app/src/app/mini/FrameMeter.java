 
package app.mini;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Debug builds only: a corner text with vsyncs in the last second, slow frames (gap over 1.5 vsync) and the worst frame time. */
final class FrameMeter {
    static void attach(Activity a, FrameLayout root) {
        TextView t = new TextView(a);
        t.setTextSize(11);
        t.setTextColor(Color.WHITE);
        t.setBackgroundColor(0xB0000000);
        t.setPadding(UI.dp(6), UI.dp(2), UI.dp(6), UI.dp(2));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        p.topMargin = UI.dp(40);
        root.addView(t, p);
        float hz = a.getWindowManager().getDefaultDisplay().getRefreshRate();
        long budget = (long) (1_000_000_000L / hz);
        long[] s = new long[6]; // frames, slow, worst ns, total frames, total slow, last vsync
        // A gap over 1.5 vsync between callbacks means the UI thread missed a frame.
        android.view.Choreographer.getInstance().postFrameCallback(new android.view.Choreographer.FrameCallback() {
            @Override public void doFrame(long now) {
                if (s[5] != 0) {
                    long d = now - s[5];
                    s[0]++; s[3]++;
                    if (d > budget * 3 / 2) {
                        s[1]++; s[4]++;
                        android.util.Log.d("FrameMeter", String.format(java.util.Locale.ROOT, "slow %.1fms (%d dropped)", d / 1e6, d / budget - 1));
                    }
                    if (d > s[2]) s[2] = d;
                }
                s[5] = now;
                android.view.Choreographer.getInstance().postFrameCallback(this);
            }
        });
        Handler h = new Handler(Looper.getMainLooper());
        h.post(new Runnable() {
            @Override public void run() {
                t.setText(String.format(java.util.Locale.ROOT, "DEBUG %s  %d fps  slow %d  max %.0fms  |  all %d/%d slow",
                        t.isHardwareAccelerated() ? "GPU" : "CPU", s[0], s[1], s[2] / 1e6, s[4], s[3]));
                s[0] = s[1] = s[2] = 0;
                h.postDelayed(this, 1000);
            }
        });
    }
}
