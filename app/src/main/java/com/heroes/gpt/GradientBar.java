package com.heroes.gpt;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * v8.3 — شريط تدرّج متحرك بلا توقف (منفذ من AnimatedGradientView في GitHubUploader).
 * ألوان هوية HeroesGPT: نحاسي ← رملي ← بنفسجي الشيطان، بحركة سلسة 60fps.
 * يتوقف تلقائياً عند الفصل من النافذة لتوفير البطارية.
 */
public class GradientBar extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float phase = 0f;
    private int[] colors = new int[]{
            0xFFB8501F, 0xFFD77757, 0xFFE8A88C, 0xFF9D4EDD, 0xFFB8501F,
    };
    private final ValueAnimator animator;

    public GradientBar(Context c) {
        this(c, null);
    }

    // v8.4 — إصلاح انهيار InflateException: constructor XML إلزامي لأي View يُستخدم في layouts
    public GradientBar(Context c, AttributeSet attrs) {
        super(c, attrs);
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(4200L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            phase = (Float) a.getAnimatedValue();
            try { invalidate(); } catch (Exception ignored) { }
        });
    }

    public GradientBar(Context c, AttributeSet attrs, int defStyle) {
        this(c, attrs);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildShader(w);
    }

    private void rebuildShader(int w) {
        if (w > 0) {
            // تدرّج بعرض ضعف الشاشة يتكرر بإحكام (أول لون = آخر لون) ليتحرك بسلاسة
            paint.setShader(new LinearGradient(0, 0, w * 2f, 0, colors, null, Shader.TileMode.REPEAT));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        if (w <= 0f) return;
        canvas.save();
        canvas.translate(-phase * getWidth(), 0f);
        canvas.drawRect(0f, 0f, w * 3f, getHeight(), paint);
        canvas.restore();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        try { animator.start(); } catch (Exception ignored) { }
    }

    @Override
    protected void onDetachedFromWindow() {
        try { animator.cancel(); } catch (Exception ignored) { }
        super.onDetachedFromWindow();
    }
}
