 
package app.mini;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The one sheet used for every menu, picker, confirm and message. Sits on top of the root layout:
 * scrim tap, back, drag down and a button all dismiss it. Bottom padding follows the keyboard.
 * Look: 16dp top corners, 30% scrim, 250ms slide.
 */
final class BottomSheet extends FrameLayout {
    final MainActivity a;
    final LinearLayout panel, content;
    final View scrim;
    final int slop;
    View flexChild;
    boolean closing;
    float downY, startTy;
    boolean dragging;
    VelocityTracker vt;
    Runnable onClose;

    /** Panel that takes over a downward drag only when inner scrollables are at the top, and never overflows insets. */
    final class Panel extends LinearLayout {
        Panel(Context c) { super(c); }

        @Override protected void onMeasure(int ws, int hs) {
            int maxH = Math.max(UI.dp(120), MeasureSpec.getSize(hs));
            int hMode = MeasureSpec.getMode(hs);
            if (flexChild == null || hMode == MeasureSpec.UNSPECIFIED) {
                super.onMeasure(ws, hs);
                return;
            }
            // Measure fixed chrome (header, buttons, padding) first, then give the ScrollView AT_MOST the rest.
            int innerW = MeasureSpec.makeMeasureSpec(
                    Math.max(0, MeasureSpec.getSize(ws) - getPaddingLeft() - getPaddingRight()),
                    MeasureSpec.EXACTLY);
            int used = getPaddingTop() + getPaddingBottom();
            for (int i = 0; i < getChildCount(); i++) {
                View ch = getChildAt(i);
                if (ch.getVisibility() == GONE || ch == flexChild) continue;
                ch.measure(innerW, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                LinearLayout.LayoutParams clp = (LinearLayout.LayoutParams) ch.getLayoutParams();
                used += ch.getMeasuredHeight() + clp.topMargin + clp.bottomMargin;
            }
            int rem = Math.max(UI.dp(60), maxH - used);
            flexChild.measure(innerW, MeasureSpec.makeMeasureSpec(rem, MeasureSpec.AT_MOST));
            LinearLayout.LayoutParams flp = (LinearLayout.LayoutParams) flexChild.getLayoutParams();
            int totalH = Math.min(maxH, used + flexChild.getMeasuredHeight() + flp.topMargin + flp.bottomMargin);
            setMeasuredDimension(MeasureSpec.getSize(ws), totalH);
        }

        private boolean canScrollUpUnder(View v, float rx, float ry) {
            if (!v.isShown()) return false;
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            if (rx < loc[0] || rx > loc[0] + v.getWidth() || ry < loc[1] || ry > loc[1] + v.getHeight()) {
                return false;
            }
            if (v instanceof android.widget.ScrollView && v.canScrollVertically(-1)) return true;
            if (v instanceof android.widget.SeekBar) return true;
            if (v instanceof android.view.ViewGroup) {
                android.view.ViewGroup g = (android.view.ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) {
                    if (canScrollUpUnder(g.getChildAt(i), rx, ry)) return true;
                }
            }
            return false;
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downY = e.getRawY();
                    dragging = false;
                    if (vt != null) vt.recycle();
                    vt = VelocityTracker.obtain();
                    vt.addMovement(e);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (vt != null) vt.addMovement(e);
                    if (e.getRawY() - downY > slop && !canScrollUpUnder(this, e.getRawX(), e.getRawY())) {
                        dragging = true;
                        return true;
                    }
                    break;
                default:
            }
            return false;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (vt != null) vt.addMovement(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    setTranslationY(Math.max(0, e.getRawY() - downY));
                    scrim.setAlpha(1 - Math.min(1, getTranslationY() / Math.max(1, getHeight())));
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    float v = 0;
                    if (vt != null) { vt.computeCurrentVelocity(1000); v = vt.getYVelocity(); vt.recycle(); vt = null; }
                    if (e.getActionMasked() == MotionEvent.ACTION_UP && (getTranslationY() > getHeight() / 3f || v > 1500)) dismiss();
                    else if (!closing) {
                        animate().translationY(0).setDuration(UI.dur(150)).start();
                        scrim.animate().alpha(1).setDuration(UI.dur(150)).start();
                    }
                    dragging = false;
                    break;
                default:
            }
            return true;
        }
    }

    BottomSheet(MainActivity a) {
        super(a);
        this.a = a;
        slop = ViewConfiguration.get(a).getScaledTouchSlop();
        scrim = new View(a) {
            @Override protected boolean onSetAlpha(int alpha) {
                getBackground().setAlpha(alpha);
                return true;
            }
        };
        scrim.setBackgroundColor(UI.SCRIM);
        scrim.setOnClickListener(go(null));
        addView(scrim, -1, -1);
        panel = new Panel(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        float r = UI.dp(UI.R_SHEET);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Pal.surf);
        g.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        panel.setBackground(g);
        panel.setClickable(true);
        panel.setPadding(0, UI.dp(16), 0, UI.dp(16));
        content = panel;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        addView(panel, lp);
        setOnApplyWindowInsetsListener((v, w) -> { ins(); return w; });
    }

    /** Keep full-screen scrim behind system bars, while keeping panel strictly between status bar and keyboard. */
    void ins() {
        setPadding(0, 0, 0, 0);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) panel.getLayoutParams();
        if (lp != null) {
            int topSafe = Ins.t + UI.dp(12);
            if (lp.leftMargin != Ins.l || lp.topMargin != topSafe
                    || lp.rightMargin != Ins.r || lp.bottomMargin != Ins.b) {
                lp.setMargins(Ins.l, topSafe, Ins.r, Ins.b);
                panel.setLayoutParams(lp);
            }
        }
    }

    BottomSheet title(int res) { return title(S.g(res)); }

    /** Click listener that closes the sheet, then runs r. */
    View.OnClickListener go(Runnable r) {
        return x -> { dismiss(); if (r != null) r.run(); };
    }

    /** Header row: back arrow (closes the sheet) and a 20sp bold title. */
    BottomSheet title(CharSequence t) {
        if (t == null) return this;
        LinearLayout h = UI.titleBar(a, t, go(null), 0);
        h.setPadding(h.getPaddingLeft(), 0, h.getPaddingRight(), UI.dp(8));
        if (android.os.Build.VERSION.SDK_INT >= 28) panel.setAccessibilityPaneTitle(t);
        panel.addView(h);
        lastItem = false;
        return this;
    }

    BottomSheet msg(CharSequence t) {
        TextView v = UI.tv(a, t, UI.TS_ROW, Pal.dim);
        v.setPadding(UI.dp(UI.EDGE), 0, UI.dp(UI.EDGE), UI.dp(12));
        panel.addView(v);
        lastItem = false;
        return this;
    }

    /** Tappable row; dismisses first, then runs. */
    boolean lastItem;

    /** Tappable row (16sp, 16dp above and below, 32dp sides) with a 1dp divider inset 32dp above all but the first. */
    BottomSheet item(CharSequence label, Runnable r) { return item(-1, label, r); }

    BottomSheet item(int iconId, CharSequence label, Runnable r) {
        if (lastItem) {
            View d = new View(a);
            d.setBackgroundColor(Pal.field);
            d.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams dp = UI.lp(-1, UI.dp(1));
            dp.setMargins(UI.dp(UI.EDGE), 0, UI.dp(UI.EDGE), 0);
            panel.addView(d, dp);
        }
        if (iconId >= 0) {
            LinearLayout row = UI.row(a);
            row.setMinimumHeight(UI.dp(48));
            row.setPadding(UI.dp(UI.EDGE), UI.dp(14), UI.dp(UI.EDGE), UI.dp(14));
            android.widget.ImageView iv = UI.icon(a, iconId, Pal.dim, 20);
            row.addView(iv, UI.lp(UI.dp(20), UI.dp(20)));
            TextView v = UI.tv(a, label, UI.TS_OPTION, Pal.fg);
            v.setPaddingRelative(UI.dp(16), 0, 0, 0);
            row.addView(v, UI.lpw());
            UI.press(row);
            UI.clk(row, go(r));
            panel.addView(row);
        } else {
            TextView v = UI.tv(a, label, UI.TS_OPTION, Pal.fg);
            v.setGravity(Gravity.CENTER_VERTICAL);
            v.setMinHeight(UI.dp(48));
            v.setPadding(UI.dp(UI.EDGE), UI.dp(16), UI.dp(UI.EDGE), UI.dp(16));
            UI.press(v);
            UI.clk(v, go(r));
            panel.addView(v);
        }
        lastItem = true;
        return this;
    }

    BottomSheet spacer(int dp) {
        panel.addView(new View(a), UI.lp(-1, UI.dp(dp)));
        return this;
    }

    BottomSheet view(View v) {
        panel.addView(v);
        return this;
    }

    /** Adds a flexible scrolling body that wraps when short and shrinks cleanly above the keyboard. */
    BottomSheet scrollView(View sv) {
        flexChild = sv;
        panel.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        return this;
    }

    /** Row of buttons at the end; the last one is the filled primary. Dismisses, then runs. */
    BottomSheet buttons(CharSequence[] labels, Runnable[] acts) {
        LinearLayout row = UI.row(a);
        row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        row.setPadding(UI.dp(16), UI.dp(4), UI.dp(16), UI.dp(4)); // 48dp buttons draw 40dp, so the row looks as before
        for (int i = 0; i < labels.length; i++) {
            boolean last = i == labels.length - 1;
            TextView b = UI.btn(a, labels[i], last);
            final Runnable r = acts[i];
            UI.clk(b, go(r));
            LinearLayout.LayoutParams p = UI.lp(-2, -2);
            p.setMarginStart(UI.dp(8));
            row.addView(b, p);
        }
        panel.addView(row);
        return this;
    }

    BottomSheet onClose(Runnable r) {
        onClose = r;
        return this;
    }

    BottomSheet show() {
        if (a.sheet != null) a.sheet.close(false);
        a.sheet = this;
        a.edges();
        a.root.addView(this, -1, -1);
        trap(true);
        ins();
        scrim.setAlpha(0);
        scrim.animate().alpha(1).setDuration(UI.dur(220)).start();
        // Size the panel before its first draw so the slide starts on the first frame.
        panel.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                panel.getViewTreeObserver().removeOnPreDrawListener(this);
                if (closing) return true; // closed before the first frame: the slide-out must not be replaced by the slide-in
                panel.setTranslationY(panel.getHeight());
                panel.animate().translationY(0).setDuration(UI.dur(220))
                        .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
                return true;
            }
        });
        return this;
    }

    void dismiss() { close(true); }

    /** Focus trap: screen readers and keyboard focus stay inside the sheet while it is open. */
    void trap(boolean on) {
        int m = on ? IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : IMPORTANT_FOR_ACCESSIBILITY_AUTO;
        a.pager.setImportantForAccessibility(m);
        for (Screen s : a.stack) s.setImportantForAccessibility(m);
        if (on) panel.requestFocus();
    }

    void close(boolean anim) {
        if (closing) return;
        closing = true;
        InputMethodManager im = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        im.hideSoftInputFromWindow(getWindowToken(), 0);
        if (a.sheet == this) { a.sheet = null; a.edges(); }
        trap(false);
        if (onClose != null) onClose.run();
        if (!anim || !isAttachedToWindow()) { a.root.removeView(this); return; }
        scrim.animate().alpha(0).setDuration(UI.dur(180)).start();
        panel.animate().translationY(panel.getHeight() + UI.dp(8)).setDuration(UI.dur(180))
                .setInterpolator(new android.view.animation.AccelerateInterpolator())
                .withEndAction(new Act(30, a, this)).start();
    }

    /** Pick-one list with optional leading icons. */
    static void list(MainActivity a, CharSequence title, CharSequence[] labels, Runnable[] acts) {
        listIcons(a, title, null, labels, acts);
    }

    static void listIcons(MainActivity a, CharSequence title, int[] icons, CharSequence[] labels, Runnable[] acts) {
        BottomSheet s = new BottomSheet(a).title(title);
        if (title != null) s.spacer(8);
        for (int i = 0; i < labels.length; i++) s.item(icons != null && i < icons.length ? icons[i] : -1, labels[i], acts[i]);
        s.show();
    }

    /** Compact horizontal row of rounded mini-cards (icon on top, small label below). */
    static void iconStrip(MainActivity a, CharSequence title, int[] icons, CharSequence[] labels, Runnable[] acts) {
        BottomSheet s = new BottomSheet(a);
        if (title != null) {
            TextView t = UI.tv(a, title, UI.TS_OPTION, Pal.fg);
            t.setTypeface(UI.tf, android.graphics.Typeface.BOLD);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine();
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(UI.dp(20), UI.dp(2), UI.dp(20), UI.dp(14));
            s.panel.addView(t);
        }
        android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(a);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setFillViewport(true);
        hsv.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout row = UI.row(a);
        row.setGravity(Gravity.CENTER);
        row.setPadding(UI.dp(10), 0, UI.dp(10), UI.dp(8));
        int gap = UI.dp(5);
        int avail = a.getResources().getDisplayMetrics().widthPixels - Ins.l - Ins.r - UI.dp(20) - gap * Math.max(0, labels.length - 1);
        int cardW = Math.min(UI.dp(72), Math.max(UI.dp(52), labels.length > 0 ? avail / labels.length : UI.dp(56)));
        for (int i = 0; i < labels.length; i++) {
            LinearLayout card = UI.col(a);
            card.setGravity(Gravity.CENTER);
            card.setPadding(UI.dp(4), UI.dp(11), UI.dp(4), UI.dp(9));
            card.setBackground(UI.box(Pal.field, Pal.track, 1, 12));
            android.widget.ImageView iv = UI.icon(a, icons[i], Pal.fg, 19);
            card.addView(iv, UI.lp(UI.dp(19), UI.dp(19)));
            TextView lbl = UI.tv(a, labels[i], 9.5f, Pal.dim);
            lbl.setGravity(Gravity.CENTER);
            lbl.setSingleLine();
            lbl.setEllipsize(android.text.TextUtils.TruncateAt.END);
            lbl.setPadding(0, UI.dp(5), 0, 0);
            card.addView(lbl, UI.lp(-2, -2));
            UI.tap(card, card, 0.65f, 0.94f);
            UI.clk(card, s.go(acts[i]));
            LinearLayout.LayoutParams lp = UI.lp(cardW, -2);
            if (i > 0) lp.setMarginStart(gap);
            row.addView(card, lp);
        }
        hsv.addView(row);
        s.panel.addView(hsv, UI.lp(-1, -2));
        s.show();
    }

    /** Message with one OK button. */
    static void info(MainActivity a, CharSequence title, CharSequence msg) {
        new BottomSheet(a).title(title).msg(msg)
                .buttons(new CharSequence[] {S.g(S.ok)}, new Runnable[] {null}).show();
    }
}
