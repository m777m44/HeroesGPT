package com.heroes.gpt;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;

/**
 * Interactive 60fps finger-tracking left-to-right swipe drawer layout for HEROESGPT.
 * <p>
 * - Swipe left-to-right from the left edge (46dp) ALWAYS pulls the sidebar open
 *   (even over embedded WebViews or horizontal toolbars).
 * - Deliberate left-to-right swipe across the main content area also opens the sidebar
 *   whenever the finger is not on a horizontally scrollable view that can scroll left.
 * - When open, swipe right-to-left smoothly closes the sidebar with fling velocity support.
 * - Works identically in both Arabic (RTL) and English (LTR) locales.
 */
public class SwipeDrawerLayout extends FrameLayout {

    public interface Listener {
        void onDrawerAboutToOpen();
        void onDrawerStateChanged(boolean open);
    }

    private static final DecelerateInterpolator DECEL = new DecelerateInterpolator(2.2f);
    private final int touchSlop;
    private final int minFlingVel;
    private final float edgePx;

    private View contentView;
    private View scrimView;
    private View drawerView;
    private Listener listener;

    private boolean isOpen = false;
    private boolean dragging = false;
    private boolean preparedOpen = false;
    private float downX;
    private float downY;
    private float lastX;
    private float dragProgress = 0f; // 0 = closed, 1 = open
    private VelocityTracker velocityTracker;

    public SwipeDrawerLayout(Context c) { this(c, null); }

    public SwipeDrawerLayout(Context c, AttributeSet a) {
        super(c, a);
        ViewConfiguration vc = ViewConfiguration.get(c);
        touchSlop = vc.getScaledTouchSlop();
        minFlingVel = vc.getScaledMinimumFlingVelocity() * 4;
        edgePx = 46f * c.getResources().getDisplayMetrics().density;
    }

    public void bind(View content, View scrim, View drawer, Listener listener) {
        this.contentView = content;
        this.scrimView = scrim;
        this.drawerView = drawer;
        this.listener = listener;
        if (this.scrimView != null) this.scrimView.setVisibility(GONE);
        if (this.drawerView != null) this.drawerView.setVisibility(GONE);
    }

    public boolean isDrawerOpen() {
        return isOpen;
    }

    private float drawerWidth() {
        if (drawerView != null && drawerView.getWidth() > 0) return drawerView.getWidth();
        return 286f * getResources().getDisplayMetrics().density;
    }

    private void applyProgress(float p) {
        dragProgress = Math.max(0f, Math.min(1f, p));
        float w = drawerWidth();
        if (drawerView != null) {
            if (drawerView.getVisibility() != VISIBLE && dragProgress > 0f) {
                drawerView.setVisibility(VISIBLE);
            }
            drawerView.setTranslationX(-w * (1f - dragProgress));
        }
        if (scrimView != null) {
            if (scrimView.getVisibility() != VISIBLE && dragProgress > 0f) {
                scrimView.setVisibility(VISIBLE);
            }
            scrimView.setAlpha(dragProgress);
        }
        if (contentView != null && !"off".equals(BuddyTheme.getMotion(getContext()))) {
            contentView.setTranslationX(w * 0.14f * dragProgress);
            float s = 1f - 0.018f * dragProgress;
            contentView.setScaleX(s);
            contentView.setScaleY(s);
        }
    }

    public void openDrawer() {
        if (drawerView == null || scrimView == null) return;
        if (listener != null) listener.onDrawerAboutToOpen();
        isOpen = true;
        dragging = false;
        long dur = BuddyTheme.animMs(getContext(), 250L);
        float w = drawerWidth();
        drawerView.animate().cancel();
        scrimView.animate().cancel();
        if (contentView != null) contentView.animate().cancel();

        if (drawerView.getVisibility() != VISIBLE) {
            drawerView.setVisibility(VISIBLE);
            drawerView.setTranslationX(-w);
        }
        if (scrimView.getVisibility() != VISIBLE) {
            scrimView.setVisibility(VISIBLE);
            scrimView.setAlpha(0f);
        }
        if (dur == 0L) {
            applyProgress(1f);
        } else {
            scrimView.animate().alpha(1f).setDuration(dur).setInterpolator(DECEL).start();
            drawerView.animate().translationX(0f).setDuration(dur).setInterpolator(DECEL).start();
            if (contentView != null) {
                contentView.animate()
                        .translationX(w * 0.14f).scaleX(0.982f).scaleY(0.982f)
                        .setDuration(dur).setInterpolator(DECEL).start();
            }
            dragProgress = 1f;
        }
        if (listener != null) listener.onDrawerStateChanged(true);
    }

    public void closeDrawer() {
        if (drawerView == null || scrimView == null) return;
        if (!isOpen && drawerView.getVisibility() != VISIBLE) return;
        isOpen = false;
        dragging = false;
        long dur = BuddyTheme.animMs(getContext(), 210L);
        float w = drawerWidth();
        drawerView.animate().cancel();
        scrimView.animate().cancel();
        if (contentView != null) contentView.animate().cancel();

        if (dur == 0L) {
            applyProgress(0f);
            drawerView.setVisibility(GONE);
            scrimView.setVisibility(GONE);
            if (contentView != null) {
                contentView.setTranslationX(0f);
                contentView.setScaleX(1f);
                contentView.setScaleY(1f);
            }
        } else {
            scrimView.animate().alpha(0f).setDuration(dur).setInterpolator(DECEL)
                    .withEndAction(() -> {
                        if (!isOpen) {
                            scrimView.setVisibility(GONE);
                            scrimView.setAlpha(1f);
                        }
                    }).start();
            drawerView.animate().translationX(-w).setDuration(dur).setInterpolator(DECEL)
                    .withEndAction(() -> {
                        if (!isOpen) {
                            drawerView.setVisibility(GONE);
                            drawerView.setTranslationX(0f);
                        }
                    }).start();
            if (contentView != null) {
                contentView.animate()
                        .translationX(0f).scaleX(1f).scaleY(1f)
                        .setDuration(dur).setInterpolator(DECEL).start();
            }
            dragProgress = 0f;
        }
        if (listener != null) listener.onDrawerStateChanged(false);
    }

    private boolean isTouchInsideHorizontalScroll(View root, float x, float y) {
        if (root == null || root.getVisibility() != VISIBLE) return false;
        if (root instanceof HorizontalScrollView) {
            HorizontalScrollView hsv = (HorizontalScrollView) root;
            if (hsv.canScrollHorizontally(-1) || hsv.canScrollHorizontally(1)) return true;
        }
        if (root instanceof android.webkit.WebView) {
            // Only edge-swipe (handled separately) opens over WebView so scrolling inside Studio works naturally
            return true;
        }
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = vg.getChildCount() - 1; i >= 0; i--) {
                View ch = vg.getChildAt(i);
                if (ch.getVisibility() != VISIBLE) continue;
                float lx = x - ch.getLeft() + root.getScrollX();
                float ly = y - ch.getTop() + root.getScrollY();
                if (lx >= 0 && lx < ch.getWidth() && ly >= 0 && ly < ch.getHeight()) {
                    if (isTouchInsideHorizontalScroll(ch, lx, ly)) return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (drawerView == null || scrimView == null) return super.onInterceptTouchEvent(ev);
        int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                lastX = downX;
                dragging = false;
                preparedOpen = false;
                if (velocityTracker != null) velocityTracker.recycle();
                velocityTracker = VelocityTracker.obtain();
                velocityTracker.addMovement(ev);
                break;
            case MotionEvent.ACTION_MOVE:
                if (velocityTracker != null) velocityTracker.addMovement(ev);
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                if (!isOpen) {
                    boolean fromEdge = downX <= edgePx;
                    boolean clearHoriz = dx > (fromEdge ? touchSlop * 0.9f : touchSlop * 1.8f)
                            && Math.abs(dx) > Math.abs(dy) * (fromEdge ? 1.25f : 1.9f);
                    if (clearHoriz && (fromEdge || !isTouchInsideHorizontalScroll(contentView, downX, downY))) {
                        dragging = true;
                        preparedOpen = true;
                        if (listener != null) listener.onDrawerAboutToOpen();
                        drawerView.animate().cancel();
                        scrimView.animate().cancel();
                        if (contentView != null) contentView.animate().cancel();
                        dragProgress = 0f;
                        lastX = ev.getX();
                        requestDisallowInterceptTouchEvent(false);
                        return true;
                    }
                } else {
                    if (dx < -touchSlop && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                        dragging = true;
                        drawerView.animate().cancel();
                        scrimView.animate().cancel();
                        if (contentView != null) contentView.animate().cancel();
                        dragProgress = 1f;
                        lastX = ev.getX();
                        return true;
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                if (velocityTracker != null) {
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
                break;
        }
        return super.onInterceptTouchEvent(ev);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!dragging) return super.onTouchEvent(ev);
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
        velocityTracker.addMovement(ev);
        float w = drawerWidth();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                float x = ev.getX();
                float delta = x - lastX;
                lastX = x;
                if (!preparedOpen && !isOpen) {
                    preparedOpen = true;
                    if (listener != null) listener.onDrawerAboutToOpen();
                }
                applyProgress(dragProgress + (delta / Math.max(1f, w)));
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                velocityTracker.computeCurrentVelocity(1000);
                float vx = velocityTracker.getXVelocity();
                velocityTracker.recycle();
                velocityTracker = null;
                dragging = false;
                if (vx > minFlingVel) openDrawer();
                else if (vx < -minFlingVel) closeDrawer();
                else if (dragProgress >= 0.36f) openDrawer();
                else closeDrawer();
                return true;
            }
        }
        return true;
    }
}
