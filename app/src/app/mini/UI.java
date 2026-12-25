 
package app.mini;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class UI {
    /** Base text sizes (sp), scaled by the font size pref. Index letters (TS_INDEX) are drawn in dp, so the system font scale does not move them. */
    static final float TS_CAPTION = 12, TS_LABEL = 13, TS_ROW = 14, TS_HINT = 15, TS_OPTION = 16, TS_TITLE = 20,
            TS_CLOCK = 19.4f, TS_DATE = 10.2f, TS_BAR = 22, TS_INDEX = 11;
    /** Spacing (dp). */
    static final int SP_1 = 8, SP_2 = 16, SP_4 = 32, LIST_PAD = 50;
    /** Radii (dp) before R_SCALE; set R_SCALE to 0 for square corners. */
    static final float R_SCALE = 1f;
    static final int R_FIELD = 12, R_CARD = 10, R_SHEET = 16, R_BTN = 20, R_CELL = 8, R_BAR = 3, R_SMALL = 4;
    /** Sizes (dp). The Home bars (140 x 6) come from res/values/dimens.xml. */
    static final int ICON_APP = 36, ICON_TOUCH = 48, ICON = 24, CALL_BTN = 40;
    /** Layout (dp) tokens: screen edge, card inset, row, trailing slot, title bar. */
    static final int EDGE = 32, CARD_M = 16, CARD_PAD = 16, ROW_MIN = 48, ROW_PY = 12, TRAIL = 32, CHEV = 24,
            BAR_X = 18, BAR_TOP = 50, BAR_BOX = 48, BAR_ICON = 32, BAR_GAP = 10, BODY_TOP = 32, BODY_BOTTOM = 30, SEARCH_M = 24, SWITCH_W = 30, SWITCH_H = 18;
    /** Pressed / focused overlay and sheet scrim. */
    static final int SCRIM = 0x4D000000;
    static float dens = 1, fs = 1;
    static android.graphics.Typeface tf = android.graphics.Typeface.DEFAULT;
    static Context ctx;

    static void init(Context c) {
        ctx = c.getApplicationContext();
        dens = c.getResources().getDisplayMetrics().density;
        fs = Prefs.fontPct() / 100f;
        tf = FontScreen.load(c);
    }

    static int dp(float v) { return Math.round(v * dens); }

    static TextView tv(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTypeface(tf);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * fs);
        t.setTextColor(color);
        return t;
    }

    /** Light haptic tick; the Haptics setting (on by default) turns it off. */
    static void tick(View v) {
        if (Prefs.b(Prefs.HAPTIC, true)) v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
    }

    /** Click listener that ticks once, then runs l. */
    static void clk(View v, View.OnClickListener l) {
        v.setOnClickListener(x -> { tick(x); l.onClick(x); });
    }

    static void clk(View v, Runnable r) {
        v.setOnClickListener(x -> { tick(x); r.run(); });
    }

    /** Animation length, 0 when the user turned animations off in system settings. */
    static int dur(int ms) {
        if (android.os.Build.VERSION.SDK_INT >= 26) return android.animation.ValueAnimator.areAnimatorsEnabled() ? ms : 0;
        try {
            return android.provider.Settings.Global.getFloat(ctx.getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ? 0 : ms;
        } catch (Exception e) { return ms; }
    }

    /** Flat translucent overlay for pressed and focused states. */
    static int overlay() { return Pal.dark ? 0x33FFFFFF : 0x22000000; }

    /** Row feedback: no background on touch, the row dims and shrinks slightly while held; keyboard focus keeps its ring. */
    static void press(View v) {
        focusRing(v);
        tap(v, v, 0.6f, 0.98f);
    }

    /** Touch feedback on small views only (software rendering): t dims to a and shrinks to s while v is held, eases back in 100 ms. A long-clickable v goes deeper (0.96) when the long press fires. Wide views scale about their start edge. Never consumes the touch. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    static void tap(View v, View t, float a, float s) {
        Runnable deep = () -> t.animate().scaleX(0.96f).scaleY(0.96f).setDuration(dur(80));
        v.setOnTouchListener((x, e) -> {
            int m = e.getActionMasked();
            if (m == android.view.MotionEvent.ACTION_DOWN) {
                t.animate().cancel();
                if (t.getWidth() > dp(120)) { t.setPivotX(rtl() ? t.getWidth() : 0); t.setPivotY(t.getHeight() / 2f); }
                t.setAlpha(a);
                t.setScaleX(s);
                t.setScaleY(s);
                if (x.isLongClickable()) x.postDelayed(deep, android.view.ViewConfiguration.getLongPressTimeout());
            } else if (m == android.view.MotionEvent.ACTION_UP || m == android.view.MotionEvent.ACTION_CANCEL) {
                x.removeCallbacks(deep);
                t.animate().alpha(1).scaleX(1).scaleY(1).setDuration(dur(100));
            }
            return false;
        });
    }

    /** Icon button: no background on press, only the icon (first child) gets lighter; keyboard focus keeps its ring. */
    static void iconPress(ViewGroup hit) {
        focusRing(hit);
        tap(hit, hit.getChildAt(0), 0.5f, 1f);
    }

    /** App rows: no box on touch, the text dims while pressed; keyboard focus still shows the ring. */
    static void dimPress(TextView t) {
        int c = t.getCurrentTextColor();
        t.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_pressed}, {}},
                new int[] {(c & 0x00FFFFFF) | ((android.graphics.Color.alpha(c) / 2) << 24), c}));
        focusRing(t);
        tap(t, t, 1f, 1f);
    }

    /** Keyboard / D-pad focus highlight only: invisible at rest and when touched, so the look does not change. */
    static void focusRing(View v) {
        android.graphics.drawable.StateListDrawable sl = new android.graphics.drawable.StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(overlay()));
        v.setFocusable(true);
        v.setBackground(sl);
    }

    static GradientDrawable round(int color, float rdp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(rdp * R_SCALE));
        return g;
    }

    /** Rectangle with a foreground border and a fill. */
    static GradientDrawable box(int fill, int stroke, int strokeDp) { return box(fill, stroke, strokeDp, R_SMALL); }

    static GradientDrawable box(int fill, int stroke, int strokeDp, float rdp) {
        GradientDrawable g = round(fill, rdp);
        g.setStroke(dp(strokeDp), stroke);
        return g;
    }

    static GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    static ImageView icon(Context c, int res, int color, int sizeDp) {
        ImageView v = new ImageView(c);
        if (res < 64) v.setImageDrawable(new Ic(res)); else v.setImageResource(res);
        v.setColorFilter(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    /** Search field shared by the app list and the picker: 48dp, R_FIELD corners, search icon, regular weight. */
    static android.widget.EditText search(Context c, int hint) {
        android.widget.EditText q = new android.widget.EditText(c);
        q.setHint(S.g(hint));
        q.setHintTextColor(Pal.dim);
        q.setTextColor(Pal.fg);
        q.setTypeface(tf);
        q.setTextSize(TS_ROW * fs);
        q.setSingleLine();
        q.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        q.setBackground(round(Pal.surf, R_FIELD));
        q.setPadding(dp(16), 0, dp(20), 0);
        android.graphics.drawable.Drawable sd = c.getDrawable(R.drawable.ic_search).mutate();
        sd.setTint(Pal.dim);
        sd.setBounds(0, 0, dp(24), dp(24));
        q.setCompoundDrawables(sd, null, null, null);
        q.setCompoundDrawablePadding(dp(10.5f));
        q.setMinHeight(dp(ROW_MIN));
        return q;
    }

    /** Pill fill for buttons: filled text colour when primary, track colour otherwise. */
    static GradientDrawable btnBg(boolean primary) { return round(primary ? Pal.fg : Pal.track, R_BTN); }

    /** Button with a 48dp touch target that draws a 40dp pill (4dp inset above and below). */
    static TextView btn(Context c, CharSequence label, boolean primary) {
        TextView b = tv(c, label, TS_ROW, primary ? Pal.bg : Pal.fg);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(ROW_MIN));
        b.setBackground(new android.graphics.drawable.InsetDrawable(btnBg(primary), 0, dp(4), 0, dp(4)));
        b.setPadding(dp(18), dp(8), dp(18), dp(8)); // after the background, which would reset it
        tap(b, b, 0.85f, 0.97f);
        return b;
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    static LinearLayout.LayoutParams lpw() { return new LinearLayout.LayoutParams(0, -2, 1); }

    static boolean rtl() { return ctx.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL; }

    /** Shared title bar: 48dp back box, 32dp arrow, bold title centred on the arrow, same x on every screen. */
    static LinearLayout titleBar(Context c, CharSequence title, View.OnClickListener back, int top) {
        LinearLayout bar = row(c);
        bar.setPaddingRelative(dp(BAR_X), dp(top), dp(BAR_X), 0);
        LinearLayout hit = row(c);
        hit.setGravity(Gravity.CENTER);
        hit.setContentDescription(S.g(S.back));
        hit.addView(icon(c, Ic.BACK, Pal.fg, BAR_ICON));
        iconPress(hit);
        UI.clk(hit, back);
        bar.addView(hit, lp(dp(BAR_BOX), dp(BAR_BOX)));
        TextView t = tv(c, title, TS_BAR, Pal.fg);
        t.setTypeface(tf, android.graphics.Typeface.BOLD);
        t.setSingleLine();
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPaddingRelative(dp(BAR_GAP), 0, 0, 0);
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        bar.addView(t, lpw());
        return bar;
    }

    /** Shared row: text column, then a fixed TRAIL-wide slot (chevron, switch, icon or empty), so text always starts at padX. */
    static LinearLayout item(Context c, CharSequence title, CharSequence sub, float sp, int padX) {
        LinearLayout r = row(c);
        r.setMinimumHeight(dp(ROW_MIN));
        r.setPaddingRelative(dp(padX), dp(ROW_PY), dp(padX), dp(ROW_PY));
        LinearLayout t = col(c);
        t.addView(tv(c, title, sp, Pal.fg));
        if (sub != null) {
            TextView d = tv(c, sub, TS_CAPTION, Pal.dim);
            d.setPadding(0, dp(SP_1 / 2), 0, 0);
            t.addView(d);
        }
        r.addView(t, lpw());
        r.addView(new FrameLayout(c), lp(dp(TRAIL), -2));
        return r;
    }

    static FrameLayout slot(LinearLayout row) { return (FrameLayout) row.getChildAt(1); }

    static void put(LinearLayout row, View v, int wDp, int hDp) {
        slot(row).addView(v, new FrameLayout.LayoutParams(dp(wDp), dp(hDp), Gravity.CENTER));
    }

    /** Chevron in the row's slot: points down (open group) or to the end side (opens a screen), mirrored in RTL. */
    static ImageView chev(LinearLayout row, boolean down) {
        ImageView v = icon(row.getContext(), Ic.DOWN, Pal.dim, CHEV);
        if (!down) v.setRotation(rtl() ? 90 : -90);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(CHEV), dp(CHEV), Gravity.CENTER_VERTICAL | Gravity.END);
        /* The glyph sits inside its 24dp box (6dp from the edge down, 9dp pointing sideways); pull it out so it ends at the row's text inset. */
        p.setMarginEnd(-dp(down ? 6 : 9));
        slot(row).addView(v, p);
        return v;
    }
}
