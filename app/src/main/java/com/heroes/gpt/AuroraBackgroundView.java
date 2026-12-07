package com.heroes.gpt;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Hardware-accelerated subtle animated ambient background for HEROESGPT v13.
 * Supports 4 visual modes:
 * - "aurora": silky drifting triple-wave radial aurora glow
 * - "orbs": floating translucent bokeh orbs moving along Lissajous curves
 * - "grid": futuristic subtle cyber grid + top horizon halo
 * - "off": flat solid surface color
 * Auto-pauses when hidden or detached for minimal battery usage.
 */
public class AuroraBackgroundView extends View {

    public interface LiveAccentListener {
        void onLiveAccent(int primary, int secondary);
    }

    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator animator;
    private float phase = 0f;
    private String mode = "aurora";
    private boolean light = false;
    private boolean liveChroma = false;
    private int baseBg = 0xFF07070B;
    private int c1 = 0xFFD77757;
    private int c2 = 0xFFF2A65A;
    private int c3 = 0xFF4F8BFF;
    private boolean paused = false;
    private long lastChromaNotify = 0L;
    private LiveAccentListener liveListener;

    public AuroraBackgroundView(Context c) { this(c, null); }

    public AuroraBackgroundView(Context c, AttributeSet a) {
        super(c, a);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density * 0.65f));
        refreshTheme();
    }

    public void setLiveAccentListener(LiveAccentListener l) {
        this.liveListener = l;
    }

    public void setPaused(boolean p) {
        this.paused = p;
        syncAnimator();
    }

    public void refreshTheme() {
        Context c = getContext();
        BuddyTheme.Preset p = BuddyTheme.getPreset(c);
        this.mode = BuddyTheme.getBgAnim(c);
        this.light = BuddyTheme.isLight(c);
        this.liveChroma = p.liveChroma;
        this.baseBg = BuddyTheme.bg(c);
        this.c1 = p.accent1;
        this.c2 = p.accent2;
        this.c3 = p.accent3;
        syncAnimator();
        invalidate();
    }

    private void syncAnimator() {
        boolean shouldRun = !paused
                && getVisibility() == VISIBLE
                && isAttachedToWindow()
                && !"off".equals(mode)
                && !"off".equals(BuddyTheme.getMotion(getContext()));
        if (shouldRun) {
            long dur = "snappy".equals(BuddyTheme.getMotion(getContext())) ? 11000L : 18000L;
            if (animator == null) {
                animator = ValueAnimator.ofFloat(0f, 1f);
                animator.setRepeatCount(ValueAnimator.INFINITE);
                animator.setRepeatMode(ValueAnimator.RESTART);
                animator.setInterpolator(new LinearInterpolator());
                animator.addUpdateListener(a -> {
                    phase = (float) a.getAnimatedValue();
                    if (liveChroma && liveListener != null) {
                        long now = System.currentTimeMillis();
                        if (now - lastChromaNotify >= 180L) {
                            lastChromaNotify = now;
                            float deg = phase * 360f;
                            liveListener.onLiveAccent(
                                    BuddyTheme.shiftHue(c1, deg),
                                    BuddyTheme.shiftHue(c2, deg));
                        }
                    }
                    invalidate();
                });
            }
            if (animator.getDuration() != dur) animator.setDuration(dur);
            if (!animator.isStarted()) animator.start();
        } else if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        syncAnimator();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        syncAnimator();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        canvas.drawColor(baseBg);
        if ("off".equals(mode)) return;

        double tau = phase * Math.PI * 2.0;
        float deg = liveChroma ? phase * 360f : 0f;
        int col1 = liveChroma ? BuddyTheme.shiftHue(c1, deg) : c1;
        int col2 = liveChroma ? BuddyTheme.shiftHue(c2, deg) : c2;
        int col3 = liveChroma ? BuddyTheme.shiftHue(c3, deg) : c3;

        if ("aurora".equals(mode)) {
            int a1 = light ? 28 : 42;
            int a2 = light ? 22 : 34;
            int a3 = light ? 18 : 26;
            drawGlow(canvas,
                    w * (0.25f + 0.24f * (float) Math.sin(tau)),
                    h * (0.16f + 0.08f * (float) Math.cos(tau)),
                    Math.max(w, h) * 0.56f, col1, a1);
            drawGlow(canvas,
                    w * (0.78f + 0.18f * (float) Math.cos(tau * 1.0 + 1.4)),
                    h * (0.34f + 0.10f * (float) Math.sin(tau * 1.0 + 0.8)),
                    Math.max(w, h) * 0.50f, col2, a2);
            drawGlow(canvas,
                    w * (0.48f + 0.26f * (float) Math.sin(tau + 2.7)),
                    h * (0.86f + 0.07f * (float) Math.cos(tau + 1.9)),
                    Math.max(w, h) * 0.52f, col3, a3);
        } else if ("orbs".equals(mode)) {
            int alpha = light ? 30 : 48;
            float baseR = Math.min(w, h) * 0.36f;
            drawGlow(canvas,
                    w * (0.5f + 0.36f * (float) Math.sin(tau)),
                    h * (0.28f + 0.16f * (float) Math.sin(tau * 2.0)),
                    baseR * 1.15f, col1, alpha);
            drawGlow(canvas,
                    w * (0.5f + 0.34f * (float) Math.cos(tau + 2.1)),
                    h * (0.56f + 0.18f * (float) Math.sin(tau + 0.6)),
                    baseR * 0.95f, col2, (int) (alpha * 0.85f));
            drawGlow(canvas,
                    w * (0.32f + 0.32f * (float) Math.sin(tau + 4.2)),
                    h * (0.82f + 0.10f * (float) Math.cos(tau * 2.0 + 1.0)),
                    baseR * 1.05f, col3, (int) (alpha * 0.78f));
        } else if ("grid".equals(mode)) {
            drawGlow(canvas,
                    w * (0.5f + 0.16f * (float) Math.sin(tau)),
                    h * 0.18f,
                    Math.max(w, h) * 0.58f, col1, light ? 26 : 44);
            drawGlow(canvas,
                    w * 0.5f, h * 0.90f,
                    Math.max(w, h) * 0.44f, col3, light ? 18 : 28);
            float step = Math.max(24f, getResources().getDisplayMetrics().density * 30f);
            float offset = (phase * step * 2f) % step;
            gridPaint.setColor(BuddyTheme.withAlpha(col1, light ? 18 : 22));
            for (float x = 0; x <= w; x += step) {
                canvas.drawLine(x, 0, x, h, gridPaint);
            }
            for (float y = offset - step; y <= h; y += step) {
                canvas.drawLine(0, y, w, y, gridPaint);
            }
        }
    }

    private void drawGlow(Canvas canvas, float cx, float cy, float radius, int color, int centerAlpha) {
        if (radius <= 1f) return;
        RadialGradient rg = new RadialGradient(
                cx, cy, radius,
                new int[]{
                        BuddyTheme.withAlpha(color, centerAlpha),
                        BuddyTheme.withAlpha(color, centerAlpha / 3),
                        BuddyTheme.withAlpha(color, 0)
                },
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP);
        orbPaint.setShader(rg);
        canvas.drawCircle(cx, cy, radius, orbPaint);
    }
}
