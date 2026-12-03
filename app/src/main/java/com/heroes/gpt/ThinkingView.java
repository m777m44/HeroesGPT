package com.heroes.gpt;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;

/**
 * مؤشر التفكير الاحترافي v2 — بدون أي إيموجي.
 * أيقونة صغيرة: حافظة (clipboard) بشريط مضيء يتحرك داخلها بحركة سلسة مستمرة،
 * وبجانبها كلمة "Thinking" — بظهور واختفاء متدرج ناعم 60fps.
 */
public class ThinkingView extends View {

    private static final long SWEEP_MS = 1800;   // دورة انزلاق الشريط
    private static final long FADE_MS = 260;     // مدة الظهور/الاختفاء

    private static final int ACCENT = 0xFFD77757;
    private static final int ACCENT2 = 0xFFE8A88C;
    private static final int TEXT_MAIN = 0xFFEDEBE6;

    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clip = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float sweep = 0f;        // 0..1 موضع الشريط
    private float alphaScale = 0f;   // 0..1

    private ValueAnimator sweepAnim;
    private ObjectAnimator fadeAnim;
    private boolean running = false;

    private final RectF board = new RectF();
    private final RectF barRect = new RectF();
    private final RectF clipRect = new RectF();

    public ThinkingView(Context c) { this(c, null); }

    public ThinkingView(Context c, AttributeSet a) {
        super(c, a);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setColor(ACCENT);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(0x44999999);
        bar.setStyle(Paint.Style.FILL);
        bar.setColor(ACCENT2);
        clip.setStyle(Paint.Style.FILL);
        clip.setColor(ACCENT);
        text.setColor(TEXT_MAIN);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    /** متوافقة مع الاستدعاءات القديمة — التصميم الجديد لا يستخدم رموزًا. */
    public void setGlyph(String g) { invalidate(); }

    /** يبدأ العرض مع fade-in ناعم — آمن للاستدعاء المتكرر. */
    public void start() {
        if (running) return;
        running = true;
        setVisibility(VISIBLE);

        sweepAnim = ValueAnimator.ofFloat(0f, 1f);
        sweepAnim.setDuration(SWEEP_MS);
        sweepAnim.setRepeatCount(ValueAnimator.INFINITE);
        sweepAnim.setInterpolator(new LinearInterpolator());
        sweepAnim.addUpdateListener(a -> {
            sweep = (float) a.getAnimatedValue();
            invalidate();
        });

        fadeAnim = ObjectAnimator.ofFloat(this, "alphaScale", 0f, 1f);
        fadeAnim.setDuration(FADE_MS);
        fadeAnim.setInterpolator(new OvershootInterpolator(0.6f));

        sweepAnim.start();
        fadeAnim.start();
    }

    /** يوقف العرض مع fade-out ناعم. */
    public void stop() {
        if (!running) { setVisibility(GONE); return; }
        running = false;
        if (sweepAnim != null) sweepAnim.cancel();
        ObjectAnimator out = ObjectAnimator.ofFloat(this, "alphaScale", alphaScale, 0f);
        out.setDuration(FADE_MS);
        out.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                setVisibility(GONE);
                invalidate();
            }
        });
        out.start();
    }

    public boolean isRunning() { return running; }

    /** يستدعيه نظام الرسم لضبط الأحجام حسب الحجم الفعلي للعرض. */
    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        float icon = h * 0.52f;                     // ارتفاع الحافظة
        text.setTextSize(Math.max(icon * 0.42f, h * 0.22f));
        stroke.setStrokeWidth(Math.max(2f, icon * 0.055f));
        line.setStrokeWidth(Math.max(2f, icon * 0.05f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (alphaScale <= 0.01f) return;
        int a = (int) (255 * alphaScale);

        float w = getWidth(), h = getHeight();
        String label = "Thinking";
        float tw = text.measureText(label);
        float iconH = h * 0.52f;
        float iconW = iconH * 0.78f;
        float gap = iconH * 0.22f;
        float groupW = iconW + gap + tw;

        float x0 = (w - groupW) / 2f;
        float cy = h / 2f;

        // ===== الحافظة =====
        float bx = x0, by = cy - iconH / 2f;
        board.set(bx, by, bx + iconW, by + iconH);
        stroke.setAlpha(a);
        float r = iconW * 0.18f;
        canvas.drawRoundRect(board, r, r, stroke);

        // مشبك الحافظة العلوي
        float clipW = iconW * 0.34f, clipH = iconH * 0.14f;
        clipRect.set(bx + (iconW - clipW) / 2f, by - clipH * 0.45f,
                bx + (iconW + clipW) / 2f, by + clipH * 0.45f);
        clip.setAlpha(a);
        canvas.drawRoundRect(clipRect, clipH * 0.4f, clipH * 0.4f, clip);

        // ===== أسطر النص الخافتة داخل الحافظة =====
        float padX = iconW * 0.16f;
        float innerW = iconW - padX * 2f;
        float lineY0 = by + iconH * 0.34f;
        float lineGap = iconH * 0.20f;
        line.setAlpha((int) (a * 0.55f));
        for (int i = 0; i < 3; i++) {
            float ly = lineY0 + i * lineGap;
            if (ly > by + iconH - padX * 0.8f) break;
            float lw = innerW * (i == 2 ? 0.62f : 0.92f);
            canvas.drawLine(bx + padX, ly, bx + padX + lw, ly, line);
        }

        // ===== الشريط المضيء المنزلق (حركة سلسة مستمرة) =====
        // يتكرر عبر الأسطر الثلاثة: كل دورة ينزل أفقيًا ويهبط سطرًا
        float phase = sweep * 3f;
        int row = (int) phase % 3;
        float frac = phase - (float) Math.floor(phase);
        float ly = lineY0 + row * lineGap;
        if (ly <= by + iconH - padX * 0.8f) {
            float lw = innerW * (row == 2 ? 0.62f : 0.92f);
            float barW = lw * 0.42f;
            float bx0 = bx + padX + (lw - barW) * frac;
            // شريط متلاشٍ الحواف (تدرّج أفقي ناعم)
            float fadeEdge = 0.25f;
            float edge = Math.min(Math.min(frac / fadeEdge, (1f - frac) / fadeEdge), 1f);
            bar.setAlpha((int) (a * (0.35f + 0.65f * edge)));
            barRect.set(bx0, ly - iconH * 0.045f, bx0 + barW, ly + iconH * 0.045f);
            canvas.drawRoundRect(barRect, iconH * 0.045f, iconH * 0.045f, bar);
        }

        // ===== كلمة Thinking =====
        text.setAlpha(a);
        float tx = bx + iconW + gap;
        float ty = cy - (text.ascent() + text.descent()) / 2f;
        canvas.drawText(label, tx, ty, text);
    }

    // ===== مستخدمة بواسطة ObjectAnimator =====
    public float getAlphaScale() { return alphaScale; }
    public void setAlphaScale(float v) { alphaScale = v; invalidate(); }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (sweepAnim != null) sweepAnim.cancel();
        if (fadeAnim != null) fadeAnim.cancel();
    }
}
