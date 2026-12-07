package com.heroes.gpt;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * 60fps smooth thinking indicator for HEROESGPT v12 (Heroes All).
 * Renders a gently 360°-rotating and vertically sine-wave floating 🤔 / 💭 emoji
 * inside a subtle pulsing accent halo, paired with a crisp status caption and
 * smooth fade-in / fade-out transitions. Reused across chat, floating bubble,
 * search, team agents, and tool calls.
 */
public class ThinkingView extends View {

    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emojiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pillRect = new RectF();
    private final RectF arcRect = new RectF();

    private ValueAnimator animator;
    private float phase = 0f; // 0..1 continuous cycle
    private String emoji = "\uD83E\uDD14"; // 🤔
    private String label = "Thinking";
    private boolean running = false;
    private boolean compact = false;

    public ThinkingView(Context c) { this(c, null); }

    public ThinkingView(Context c, AttributeSet a) {
        super(c, a);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        float d = getResources().getDisplayMetrics().density;

        pillPaint.setStyle(Paint.Style.FILL);
        pillStrokePaint.setStyle(Paint.Style.STROKE);
        pillStrokePaint.setStrokeWidth(1f * d);

        haloPaint.setStyle(Paint.Style.FILL);

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(1.8f * d);
        ringPaint.setStrokeCap(Paint.Cap.ROUND);

        emojiPaint.setTextAlign(Paint.Align.CENTER);
        emojiPaint.setTextSize(20f * d);

        labelPaint.setTextAlign(Paint.Align.LEFT);
        labelPaint.setTextSize(12.5f * d);
        labelPaint.setTypeface(BuddyTheme.mono(c));

        refreshColors();
    }

    public void refreshColors() {
        Context c = getContext();
        int acc = BuddyTheme.accent(c);
        pillPaint.setColor(BuddyTheme.surface(c));
        pillStrokePaint.setColor(BuddyTheme.border(c));
        haloPaint.setColor(BuddyTheme.withAlpha(acc, 38));
        ringPaint.setColor(acc);
        labelPaint.setColor(BuddyTheme.textDim(c));
    }

    /** Toggle 🤔 (thinking face) or 💭 (thought balloon) or any custom emoji glyph. */
    public void setGlyph(String glyph) {
        if (glyph != null && !glyph.isEmpty()) {
            this.emoji = glyph;
            invalidate();
        }
    }

    public void setCompact(boolean compact) {
        this.compact = compact;
        invalidate();
    }

    public void setLabel(String text) {
        this.label = (text == null || text.trim().isEmpty()) ? "Thinking" : text.trim();
        invalidate();
    }

    public void start() {
        start("Thinking");
    }

    public void start(String statusLabel) {
        start(statusLabel, "\uD83E\uDD14"); // 🤔
    }

    public void start(String statusLabel, String glyph) {
        refreshColors();
        if (statusLabel != null && !statusLabel.trim().isEmpty()) {
            this.label = statusLabel.trim();
        } else {
            this.label = "Thinking";
        }
        if (glyph != null && !glyph.isEmpty()) {
            this.emoji = glyph;
        }
        animate().cancel();
        if (getVisibility() != VISIBLE) {
            setAlpha(0f);
            setVisibility(VISIBLE);
        }
        animate().alpha(1f).setDuration(240).setListener(null).start();

        if (!running) {
            running = true;
            if (animator != null) animator.cancel();
            // 4.2s smooth continuous rotation + dual sine-wave bob at native 60/120fps
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(4200L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setRepeatMode(ValueAnimator.RESTART);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                postInvalidateOnAnimation();
            });
            animator.start();
        }
    }

    public void stop() {
        if (!running && getVisibility() != VISIBLE) return;
        running = false;
        animate().cancel();
        animate().alpha(0f).setDuration(220).setListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (!running) {
                    if (animator != null) {
                        animator.cancel();
                        animator = null;
                    }
                    setVisibility(GONE);
                }
            }
        }).start();
    }

    public boolean isRunning() {
        return running;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        running = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float cy = h * 0.5f;
        // Soft vertical sine wave bob (two smooth waves per full 360° cycle)
        double rad = phase * Math.PI * 2.0;
        float bob = (float) Math.sin(rad * 2.0) * (3.2f * d);
        float angleDeg = phase * 360f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(rad * 2.0);

        if (compact) {
            float cx = w * 0.5f;
            float r = Math.min(w, h) * 0.38f;
            haloPaint.setAlpha((int) (26 + pulse * 36));
            canvas.drawCircle(cx, cy + bob, r * (1.0f + pulse * 0.12f), haloPaint);
            arcRect.set(cx - r, cy + bob - r, cx + r, cy + bob + r);
            canvas.drawArc(arcRect, angleDeg, 110f, false, ringPaint);
            drawRotatingEmoji(canvas, cx, cy + bob, angleDeg, r * 1.15f);
            return;
        }

        // Animated dots
        int dotCount = ((int) (phase * 12f)) % 4;
        String dots = dotCount == 0 ? "" : dotCount == 1 ? "." : dotCount == 2 ? ".." : "...";
        String fullText = label + dots;
        float textWidth = labelPaint.measureText(label + "...");
        float padX = 14f * d;
        float avatarR = 14f * d;
        float pillH = Math.min(h - 6f * d, 38f * d);
        float pillW = Math.min(w - 28f * d, padX + avatarR * 2f + 10f * d + textWidth + padX);
        float left = 14f * d;
        float top = cy - pillH * 0.5f;

        pillRect.set(left, top, left + pillW, top + pillH);
        float corner = pillH * 0.5f;
        canvas.drawRoundRect(pillRect, corner, corner, pillPaint);
        canvas.drawRoundRect(pillRect, corner, corner, pillStrokePaint);

        float cx = left + padX + avatarR;
        float eCy = cy + bob * 0.72f;

        // Soft glowing halo + sweeping 360° accent arc
        haloPaint.setAlpha((int) (28 + pulse * 40));
        canvas.drawCircle(cx, eCy, avatarR * (0.95f + pulse * 0.14f), haloPaint);
        arcRect.set(cx - avatarR, eCy - avatarR, cx + avatarR, eCy + avatarR);
        canvas.drawArc(arcRect, angleDeg, 125f, false, ringPaint);

        // Smoothly 360°-rotating + bobbing 🤔 / 💭 emoji
        drawRotatingEmoji(canvas, cx, eCy, angleDeg, 17f * d);

        // Crisp secondary floating 💭 subtle indicator alternating if desired
        Paint.FontMetrics fm = labelPaint.getFontMetrics();
        float textY = cy - (fm.ascent + fm.descent) * 0.5f;
        float textX = cx + avatarR + 10f * d;
        canvas.save();
        canvas.clipRect(textX, top, left + pillW - padX * 0.6f, top + pillH);
        canvas.drawText(fullText, textX, textY, labelPaint);
        canvas.restore();
    }

    private void drawRotatingEmoji(Canvas canvas, float cx, float cy, float angleDeg, float textSizePx) {
        emojiPaint.setTextSize(textSizePx);
        Paint.FontMetrics efm = emojiPaint.getFontMetrics();
        float baselineOffset = -(efm.ascent + efm.descent) * 0.5f;
        canvas.save();
        canvas.rotate(angleDeg, cx, cy);
        canvas.drawText(emoji, cx, cy + baselineOffset, emojiPaint);
        canvas.restore();
    }
}
