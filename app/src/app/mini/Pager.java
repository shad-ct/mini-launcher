 
package app.mini;

import android.content.Context;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;

/** 3-page horizontal pager: Widgets (-1) <- Home (0) -> AppList (+1); swipe down opens notifications. */
final class Pager extends FrameLayout {
    final MainActivity a;
    HomeView home;
    AppListView apps;
    WidgetsPage widgets;
    /** -1 = Widgets (left), 0 = Home, 1 = AppList (right). */
    int page;
    /** Kept in sync with page == 1 for callers checking whether the app drawer is open. */
    boolean open;
    boolean drag, fired, dtFired;
    int dragDir; // -1 toward Widgets, +1 toward Apps
    float x0, y0, offset;
    VelocityTracker vt;
    final int slop;
    final GestureDetector gd;
    final android.view.ScaleGestureDetector sd;
    float pinch = 1;
    android.animation.ValueAnimator anim0;

    Pager(MainActivity a) {
        super(a);
        this.a = a;
        slop = ViewConfiguration.get(a).getScaledTouchSlop();
        gd = new GestureDetector(a, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (page == 0 && !a.covered() && (a.home == null || !a.home.arranging) && Prefs.b(Prefs.LOCK, true)) {
                    dtFired = true;
                    Sys.lock(a, true);
                    return true;
                }
                return false;
            }
        });
        sd = new android.view.ScaleGestureDetector(a, new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(android.view.ScaleGestureDetector d) { pinch *= d.getScaleFactor(); return true; }
            @Override public void onScaleEnd(android.view.ScaleGestureDetector d) { pinchDone(); }
        });
    }

    void pinchDone() {
        if (pinch > 1.25f && page == 0 && Prefs.b(Prefs.PINCH, true) && a.stack.isEmpty()) {
            new Act(5, a).run();
        }
        pinch = 1;
    }

    void init(HomeView h) {
        home = h;
        addView(h, -1, -1);
    }

    /** Continuous surface: Home at off, Apps one width right (off + w), Widgets one width left (off - w). */
    void slide(float off) {
        offset = off;
        int w = getWidth();
        if (home != null) home.setTranslationX(off);
        if (apps != null) apps.setTranslationX(off + w);
        if (widgets != null) widgets.setTranslationX(off - w);
    }

    /** The app list is built on the first swipe left, not at launch. */
    AppListView ensure() {
        if (apps == null) {
            apps = new AppListView(a);
            a.apps = apps;
            addView(apps, -1, -1);
            apps.setVisibility(GONE);
            apps.setTranslationX(offset + getWidth());
        }
        return apps;
    }

    /** The widgets page is built lazily on the first swipe right (or menu tap), not at launch. */
    WidgetsPage ensureWidgets() {
        if (widgets == null) {
            widgets = new WidgetsPage(a);
            addView(widgets, -1, -1);
            widgets.setVisibility(GONE);
            widgets.setTranslationX(offset - getWidth());
        }
        return widgets;
    }

    /** Frees the closed app list entirely; ensure() builds it again on the next swipe. */
    void drop() {
        if (apps == null || page == 1) return;
        if (anim0 != null) anim0.cancel();
        removeView(apps);
        apps = null;
        a.apps = null;
    }

    /** Frees the closed widgets page under severe memory pressure. */
    void dropWidgets() {
        if (widgets == null || page == -1) return;
        widgets.stop();
        removeView(widgets);
        widgets = null;
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        slide(page == 1 ? -w : page == -1 ? w : 0);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) dtFired = false;
        gd.onTouchEvent(e);
        if (dtFired) {
            MotionEvent c = MotionEvent.obtain(e);
            c.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(c);
            c.recycle();
            if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) dtFired = false;
            return true;
        }
        sd.onTouchEvent(e);
        boolean locked = (page == 0 && a.home != null && a.home.arranging)
                || (page == -1 && widgets != null && widgets.editing);
        if (locked) {
            if (drag) go(page, false);
            return super.dispatchTouchEvent(e);
        }
        if (e.getPointerCount() > 1) { if (!drag) fired = true; return true; }
        int w = getWidth();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = e.getX(); y0 = e.getY(); drag = false; fired = false; dragDir = 0;
                if (vt != null) vt.recycle();
                vt = VelocityTracker.obtain();
                super.dispatchTouchEvent(e);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (vt != null) vt.addMovement(e);
                float dx = e.getX() - x0, dy = e.getY() - y0;
                if (!drag && !fired) {
                    if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                        boolean canApps = (page == 0 && dx < 0) || (page == 1 && dx > 0);
                        boolean canWidgets = (page == 0 && dx > 0) || (page == -1 && dx < 0);
                        if (canApps || canWidgets) {
                            drag = true;
                            dragDir = canApps ? 1 : -1;
                            MotionEvent c = MotionEvent.obtain(e);
                            c.setAction(MotionEvent.ACTION_CANCEL);
                            super.dispatchTouchEvent(c);
                            c.recycle();
                            if (dragDir == 1) { ensure().onOpen(); apps.setVisibility(VISIBLE); }
                            else { ensureWidgets().onOpen(); widgets.setVisibility(VISIBLE); }
                            a.edges();
                        }
                    } else if (page == 0 && dy > slop * 4 && dy > Math.abs(dx) * 2) {
                        fired = true;
                        if (Prefs.b(Prefs.SHADE, true)) Sys.shade(a, true);
                    }
                }
                if (drag) {
                    float base = page == 1 ? -w : page == -1 ? w : 0;
                    float t = base + dx;
                    if (dragDir == 1) t = Math.max(-w, Math.min(0, t));
                    else t = Math.max(0, Math.min(w, t));
                    slide(t);
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (drag) {
                    vt.addMovement(e);
                    vt.computeCurrentVelocity(1000);
                    float vx = vt.getXVelocity();
                    int target = 0;
                    if (dragDir == 1) {
                        target = vx < -800 ? 1 : vx > 800 ? 0 : (offset < -w / 2f ? 1 : 0);
                    } else {
                        target = vx > 800 ? -1 : vx < -800 ? 0 : (offset > w / 2f ? -1 : 0);
                    }
                    drag = false;
                    go(target, true);
                    return true;
                }
                break;
        }
        return super.dispatchTouchEvent(e);
    }

    /** Backwards-compatible helper: true opens AppList (1), false returns Home (0). */
    void set(boolean o, boolean anim) { go(o ? 1 : 0, anim); }

    void go(int target, boolean anim) {
        drag = false;
        fired = false;
        dragDir = 0;
        page = target;
        open = (target == 1);
        a.edges();
        int w = getWidth();
        if (target == 1) { ensure().onOpen(); apps.setVisibility(VISIBLE); }
        else if (target == -1) { ensureWidgets().onOpen(); widgets.setVisibility(VISIBLE); hideKeys(); }
        else hideKeys();
        float to = target == 1 ? -w : target == -1 ? w : 0;
        if (!anim) {
            if (anim0 != null) anim0.cancel();
            slide(to);
            finish();
            return;
        }
        if (anim0 != null) anim0.cancel();
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(offset, to);
        anim0 = va;
        va.setDuration(UI.dur(250));
        va.setInterpolator(new DecelerateInterpolator());
        va.addUpdateListener(v -> slide((Float) v.getAnimatedValue()));
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean x;
            @Override public void onAnimationCancel(android.animation.Animator an) { x = true; }
            @Override public void onAnimationEnd(android.animation.Animator an) {
                if (x) return;
                slide(to);
                finish();
            }
        });
        va.start();
    }

    private void finish() {
        if (apps != null) {
            if (page == 1) apps.focusSearch();
            else { apps.setVisibility(GONE); apps.onClose(); }
        }
        if (widgets != null && page != -1) {
            widgets.setVisibility(GONE);
        }
    }

    void hideKeys() {
        InputMethodManager m = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        m.hideSoftInputFromWindow(getWindowToken(), 0);
    }
}
