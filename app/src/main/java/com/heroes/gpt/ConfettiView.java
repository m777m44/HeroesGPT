package com.heroes.gpt;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.util.AttributeSet;
import android.view.animation.DecelerateInterpolator;

/**
 * v8.3 — انفجار احتفالي بالجزيئات (Confetti) عند نجاح الرفع أو تحقيق إنجاز.
 * منفذ من ConfettiView في GitHubUploader بألوان HeroesGPT.
 * العرض يُضاف فوق نافذة النشاط ثم يُزال تلقائياً بعد انتهاء الحركة.
 */
public class ConfettiView extends View {

    private static class P {
        float x, y, vx, vy, size, spin, angle;
        final int color;
        P(float x, float y, float vx, float vy, int color, float size, float spin) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy;
            this.color = color; this.size = size; this.spin = spin;
        }
    }

    private final java.util.List<P> parts = new java.util.ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int[] COLORS = new int[]{
            0xFFD77757, 0xFFE8A88C, 0xFF9D4EDD, 0xFFFFD166,
            0xFF3DDC84, 0xFF00E5FF, 0xFFFF6B9D,
    };

    public ConfettiView(Context c) { super(c); }

    public ConfettiView(Context c, AttributeSet a) { super(c, a); }

    public void burst(float cx, float cy, int count) {
        java.util.Random rnd = new java.util.Random();
        for (int i = 0; i < count; i++) {
            double a = rnd.nextDouble() * 2 * Math.PI;
            float speed = 8f + (float) rnd.nextDouble() * 16f;
            parts.add(new P(
                    cx, cy,
                    (float) (speed * Math.cos(a)),
                    (float) (speed * Math.sin(a)) - 6f,
                    COLORS[(int) (rnd.nextDouble() * COLORS.length)],
                    6f + (float) rnd.nextDouble() * 8f,
                    (float) (rnd.nextDouble() * 24 - 12)));
        }
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(1400L);
        anim.setInterpolator(new DecelerateInterpolator(0.8f));
        anim.addUpdateListener(a -> {
            float t = (Float) a.getAnimatedValue();
            for (P p : parts) {
                p.x += p.vx;
                p.y += p.vy;
                p.vy += 0.55f;      // جاذبية
                p.vx *= 0.985f;     // مقاومة هواء
                p.angle += p.spin;
            }
            setAlpha(1f - t * 0.85f);
            invalidate();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(ConfettiView.this);
            }
        });
        anim.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        for (P p : parts) {
            paint.setColor(p.color);
            canvas.save();
            canvas.rotate(p.angle, p.x, p.y);
            canvas.drawRect(p.x, p.y, p.x + p.size, p.y + p.size * 0.6f, paint);
            canvas.restore();
        }
    }

    /** انفجار في منتصف نافذة النشاط — يُستخدم عند نجاح الرفع/الإنجاز */
    public static void celebrate(Activity activity, int count) {
        try {
            if (!(activity.getWindow().getDecorView() instanceof ViewGroup)) return;
            ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
            ConfettiView v = new ConfettiView(activity);
            v.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            decor.addView(v);
            v.post(() -> v.burst(decor.getWidth() / 2f, decor.getHeight() / 3f, count));
        } catch (Exception ignored) { }
    }
}
