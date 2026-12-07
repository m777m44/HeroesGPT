package com.heroes.gpt;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Zero-allocation 60fps ambient animated backdrop for HEROESGPT v13.
 * <p>
 * Pre-caches {@link RadialGradient} shaders at the origin and moves them via
 * {@link Matrix#setTranslate(float, float)} on each frame — zero heap allocations
 * per frame, minimal battery use, and marked {@link #IMPORTANT_FOR_ACCESSIBILITY_NO}
 * so TalkBack and UIAutomator stay 100% idle and responsive.
 * <p>
 * Supports 4 visual modes:
 * - "aurora": silky drifting triple-wave radial aurora glow + subtle center halo
 * - "orbs": floating translucent bokeh orbs moving along Lissajous curves
 * - "grid": futuristic subtle cyber grid + top horizon halo
 * - "off": flat solid surface color
 */
public class AuroraBackgroundView extends View {

    public interface LiveAccentListener {
        void onLiveAccent(int primary, int secondary);
    }

    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix shaderMatrix = new Matrix();

    private RadialGradient grad1;
    private RadialGradient grad2;
    private RadialGradient grad3;
    private float cachedR1;
    private float cachedR2;
    private float cachedR3;
    private int cachedW = -1;
    private int cachedH = -1;
    private int cachedCol1;
    private int cachedCol2;
    private int cachedCol3;
    private String cachedMode = "";
    private boolean cachedLight;

    private ValueAnimator animator;
    private float phase = 0.08f;
    private String mode = "aurora";
    private boolean light = false;
    private boolean liveChroma = false;
    private int baseBg = 0xFF07070B;
    private int c1 = 0xFFD77757;
    private int c2 = 0xFFF2A65A;
    private int c3 = 0xFF4F8BFF;
    private boolean paused = false;
    private long lastChromaRebuild = 0L;
    private LiveAccentListener liveListener;

    public AuroraBackgroundView(Context c) { this(c, null); }

    public AuroraBackgroundView(Context c, AttributeSet a) {
        super(c, a);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
        setFocusable(false);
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
        invalidateShaderCache();
        syncAnimator();
        invalidate();
    }

    private void invalidateShaderCache() {
        grad1 = null;
        grad2 = null;
        grad3 = null;
        cachedW = -1;
        cachedH = -1;
    }

    private boolean systemAnimatorsEnabled() {
        try {
            float scale = Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            return scale > 0.01f;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private void syncAnimator() {
        boolean shouldRun = !paused
                && getVisibility() == VISIBLE
                && isAttachedToWindow()
                && !"off".equals(mode)
                && !"off".equals(BuddyTheme.getMotion(getContext()))
                && systemAnimatorsEnabled();
        if (shouldRun) {
            long dur = "snappy".equals(BuddyTheme.getMotion(getContext())) ? 11000L : 18000L;
            if (animator == null) {
                animator = ValueAnimator.ofFloat(0f, 1f);
                animator.setRepeatCount(ValueAnimator.INFINITE);
                animator.setRepeatMode(ValueAnimator.RESTART);
                animator.setInterpolator(new LinearInterpolator());
                animator.addUpdateListener(a -> {
                    phase = (float) a.getAnimatedValue();
                    if (liveChroma) {
                        long now = System.currentTimeMillis();
                        if (now - lastChromaRebuild >= 200L) {
                            lastChromaRebuild = now;
                            invalidateShaderCache();
                            if (liveListener != null) {
                                float deg = phase * 360f;
                                liveListener.onLiveAccent(
                                        BuddyTheme.shiftHue(c1, deg),
                                        BuddyTheme.shiftHue(c2, deg));
                            }
                        }
                    }
                    postInvalidateOnAnimation();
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

    private void ensureShaders(int w, int h, int col1, int col2, int col3) {
        if (grad1 != null && cachedW == w && cachedH == h
                && cachedCol1 == col1 && cachedCol2 == col2 && cachedCol3 == col3
                && mode.equals(cachedMode) && cachedLight == light) {
            return;
        }
        cachedW = w;
        cachedH = h;
        cachedCol1 = col1;
        cachedCol2 = col2;
        cachedCol3 = col3;
        cachedMode = mode;
        cachedLight = light;

        float maxDim = Math.max(w, h);
        float minDim = Math.min(w, h);

        if ("orbs".equals(mode)) {
            int alpha = light ? 30 : 48;
            cachedR1 = Math.max(2f, minDim * 0.42f);
            cachedR2 = Math.max(2f, minDim * 0.35f);
            cachedR3 = Math.max(2f, minDim * 0.38f);
            grad1 = makeRadial(cachedR1, col1, alpha);
            grad2 = makeRadial(cachedR2, col2, (int) (alpha * 0.85f));
            grad3 = makeRadial(cachedR3, col3, (int) (alpha * 0.78f));
        } else if ("grid".equals(mode)) {
            cachedR1 = Math.max(2f, maxDim * 0.56f);
            cachedR2 = Math.max(2f, maxDim * 0.40f);
            cachedR3 = Math.max(2f, maxDim * 0.44f);
            grad1 = makeRadial(cachedR1, col1, light ? 26 : 44);
            grad2 = makeRadial(cachedR2, col2, light ? 14 : 22);
            grad3 = makeRadial(cachedR3, col3, light ? 18 : 28);
        } else {
            cachedR1 = Math.max(2f, maxDim * 0.56f);
            cachedR2 = Math.max(2f, maxDim * 0.50f);
            cachedR3 = Math.max(2f, maxDim * 0.52f);
            grad1 = makeRadial(cachedR1, col1, light ? 28 : 44);
            grad2 = makeRadial(cachedR2, col2, light ? 22 : 34);
            grad3 = makeRadial(cachedR3, col3, light ? 18 : 28);
        }
    }

    private static RadialGradient makeRadial(float radius, int color, int centerAlpha) {
        return new RadialGradient(
                0f, 0f, radius,
                new int[]{
                        BuddyTheme.withAlpha(color, centerAlpha),
                        BuddyTheme.withAlpha(color, centerAlpha / 3),
                        BuddyTheme.withAlpha(color, 0)
                },
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP);
    }

    private void drawCached(Canvas canvas, RadialGradient rg, float cx, float cy, float radius) {
        if (rg == null || radius <= 1f) return;
        shaderMatrix.setTranslate(cx, cy);
        rg.setLocalMatrix(shaderMatrix);
        orbPaint.setShader(rg);
        canvas.drawCircle(cx, cy, radius, orbPaint);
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
        ensureShaders(w, h, col1, col2, col3);

        if ("aurora".equals(mode)) {
            drawCached(canvas, grad1,
                    w * (0.28f + 0.22f * (float) Math.sin(tau)),
                    h * (0.18f + 0.07f * (float) Math.cos(tau)),
                    cachedR1);
            drawCached(canvas, grad2,
                    w * (0.76f + 0.17f * (float) Math.cos(tau + 1.4)),
                    h * (0.33f + 0.09f * (float) Math.sin(tau + 0.8)),
                    cachedR2);
            drawCached(canvas, grad3,
                    w * (0.48f + 0.25f * (float) Math.sin(tau + 2.7)),
                    h * (0.86f + 0.06f * (float) Math.cos(tau + 1.9)),
                    cachedR3);
        } else if ("orbs".equals(mode)) {
            drawCached(canvas, grad1,
                    w * (0.5f + 0.35f * (float) Math.sin(tau)),
                    h * (0.28f + 0.15f * (float) Math.sin(tau * 2.0)),
                    cachedR1);
            drawCached(canvas, grad2,
                    w * (0.5f + 0.33f * (float) Math.cos(tau + 2.1)),
                    h * (0.56f + 0.17f * (float) Math.sin(tau + 0.6)),
                    cachedR2);
            drawCached(canvas, grad3,
                    w * (0.34f + 0.30f * (float) Math.sin(tau + 4.2)),
                    h * (0.82f + 0.09f * (float) Math.cos(tau * 2.0 + 1.0)),
                    cachedR3);
        } else if ("grid".equals(mode)) {
            drawCached(canvas, grad1,
                    w * (0.5f + 0.16f * (float) Math.sin(tau)),
                    h * 0.19f,
                    cachedR1);
            drawCached(canvas, grad3,
                    w * 0.5f, h * 0.90f,
                    cachedR3);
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
}
