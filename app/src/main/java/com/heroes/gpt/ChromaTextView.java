package com.heroes.gpt;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.provider.Settings;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.view.animation.LinearInterpolator;
import android.widget.TextView;

/**
 * HEROESGPT v18.0.0 — Lightweight 60fps Animated Multi-Color TextView.
 * <p>
 * Drives the text paint with a closed-loop diagonal {@link LinearGradient} shader sharing
 * {@link ThinkingView#LUXURY_PALETTE} (neon cyan, royal periwinkle, velvet purple, rose quartz,
 * coral terracotta, champagne gold, pearl ivory) translated via a reused {@link Matrix}
 * with zero per-frame allocations.
 * <p>
 * Lifecycle-safe: pauses automatically when offscreen, detached, hidden, or when system
 * animator scale is 0 (battery-friendly & UiAutomator-safe).
 */
public class ChromaTextView extends TextView {

    private static final int[] DARK_PALETTE = {
            0xFF67E8F9, // Neon Cyan
            0xFF818CF8, // Royal Periwinkle
            0xFFC084FC, // Velvet Purple
            0xFFFB7185, // Rose Quartz
            0xFFD77757, // Signature Coral
            0xFFF2B880, // Champagne Gold
            0xFFF7EFE6, // Pearl Ivory
            0xFF67E8F9  // Closed loop
    };

    private static final int[] LIGHT_PALETTE = {
            0xFF0284C7, // Deep Cyan
            0xFF4F46E5, // Indigo
            0xFF9333EA, // Violet
            0xFFE11D48, // Rose
            0xFFC25E3C, // Terracotta
            0xFFB45309, // Gold
            0xFF1F2937, // Slate
            0xFF0284C7
    };

    private static final float[] STOPS = {
            0.00f, 0.14f, 0.29f, 0.43f, 0.58f, 0.72f, 0.86f, 1.00f
    };

    private final Matrix shaderMatrix = new Matrix();
    private LinearGradient shader;
    private float spanX;
    private float spanY;
    private float phaseOffset = 0f;
    private float phase = 0f;
    private long durationMs = 3800L;
    private boolean chromaActive = true;
    private boolean cachedLight = false;
    private ValueAnimator animator;
    private long startMs;

    public ChromaTextView(Context c) {
        this(c, null);
    }

    public ChromaTextView(Context c, AttributeSet a) {
        super(c, a);
        float d = getResources().getDisplayMetrics().density;
        spanX = 290f * d;
        spanY = 48f * d;
        rebuildShader();
    }

    /** Optional per-row phase offset (0..1) so stacked search results shimmer in harmony. */
    public void setPhaseOffset(float offset) {
        this.phaseOffset = ThinkingView.wrap01(offset);
        invalidate();
    }

    public void setWaveDurationMs(long ms) {
        this.durationMs = Math.max(1400L, ms);
        if (animator != null) animator.setDuration(this.durationMs);
    }

    public void setChromaActive(boolean active) {
        this.chromaActive = active;
        if (!active) {
            getPaint().setShader(null);
        } else {
            rebuildShader();
        }
        syncAnimator();
        invalidate();
    }

    private void rebuildShader() {
        cachedLight = BuddyTheme.isLight(getContext());
        shader = new LinearGradient(
                0f, 0f, spanX, spanY,
                cachedLight ? LIGHT_PALETTE : DARK_PALETTE,
                STOPS,
                Shader.TileMode.REPEAT);
    }

    private boolean systemAnimatorsEnabled() {
        try {
            float sc = Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            return sc > 0.01f;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private void syncAnimator() {
        boolean run = chromaActive
                && !"off".equals(BuddyTheme.getMotion(getContext()))
                && isAttachedToWindow()
                && getWindowVisibility() == VISIBLE
                && getVisibility() == VISIBLE
                && systemAnimatorsEnabled();
        if (run) {
            if (animator != null && animator.isRunning()) return;
            startMs = AnimationUtils.currentAnimationTimeMillis();
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(durationMs);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setRepeatMode(ValueAnimator.RESTART);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                long elapsed = AnimationUtils.currentAnimationTimeMillis() - startMs;
                phase = (elapsed % durationMs) / (float) durationMs;
                if (isShown()) postInvalidateOnAnimation();
            });
            animator.start();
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
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        syncAnimator();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        TextPaint tp = getPaint();
        if (chromaActive) {
            boolean nowLight = BuddyTheme.isLight(getContext());
            if (shader == null || nowLight != cachedLight) rebuildShader();
            float p = ThinkingView.wrap01(phase + phaseOffset);
            shaderMatrix.setTranslate(-p * spanX, -p * spanY);
            shader.setLocalMatrix(shaderMatrix);
            tp.setShader(shader);
        } else {
            tp.setShader(null);
        }
        super.onDraw(canvas);
    }
}
