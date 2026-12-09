package com.heroes.gpt;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Prestigious 60/120fps "M" Shatter & Reassemble Thinking Animation for HEROESGPT v16.0.0.
 *
 * Completely replaces the old 🤔 / 💭 emoji indicator with:
 *  • A sculpted editorial monogram letter "M" partitioned into 14 interlocking geometric
 *    polygon shards that smoothly shatter apart, drift outward with subtle rotation,
 *    gracefully fade out, suspend as a luminous constellation, then magnetically reassemble
 *    and fade back into pixel-perfect alignment on a seamless continuous loop.
 *  • Accompanying prestigious word "Thinking" rendered in refined editorial typography where
 *    each individual character dynamically cycles through a luxury closed-loop multi-color
 *    palette with silky cosine transitions at native display refresh rate.
 *  • Zero GC allocations inside onDraw(), hardware-layered rendering, and strict lifecycle
 *    gating so the animator runs ONLY while actively processing/thinking and visible.
 *
 * © 2026 HEROESGPT. All rights reserved.
 */
public class ThinkingView extends View {

    /** One interlocking polygon shard of the sculpted monogram "M" (normalized to [-1..1]). */
    private static final class Shard {
        final float[] pts;   // x0,y0, x1,y1, ...
        final float cx, cy;  // shard centroid for graceful spin
        final float dx, dy;  // drift vector (normalized units)
        final float rotDeg;  // subtle rotation angle at peak shatter
        final float delay;   // staggered wave offset 0..0.22
        final float minScale;
        final Path path = new Path();

        Shard(float[] pts, float dx, float dy, float rotDeg, float delay, float minScale) {
            this.pts = pts;
            this.dx = dx;
            this.dy = dy;
            this.rotDeg = rotDeg;
            this.delay = delay;
            this.minScale = minScale;
            float sx = 0f, sy = 0f;
            int n = pts.length / 2;
            for (int i = 0; i < pts.length; i += 2) {
                sx += pts[i];
                sy += pts[i + 1];
            }
            this.cx = n > 0 ? sx / n : 0f;
            this.cy = n > 0 ? sy / n : 0f;
            if (n >= 3) {
                path.moveTo(pts[0], pts[1]);
                for (int i = 2; i < pts.length; i += 2) {
                    path.lineTo(pts[i], pts[i + 1]);
                }
                path.close();
            }
        }
    }

    /** Ambient dust motes emitted delicately as the "M" disassembles. */
    private static final float[][] MOTES = {
            {-0.78f, -0.45f, -0.55f, -0.48f, 1.3f, 0.02f},
            { 0.78f, -0.42f,  0.58f, -0.44f, 1.2f, 0.08f},
            {-0.35f,  0.10f, -0.32f,  0.52f, 1.1f, 0.12f},
            { 0.36f,  0.12f,  0.34f,  0.50f, 1.0f, 0.16f},
            { 0.00f,  0.26f,  0.04f,  0.66f, 1.4f, 0.10f},
            {-0.68f,  0.55f, -0.52f,  0.42f, 0.9f, 0.05f},
            { 0.68f,  0.55f,  0.50f,  0.40f, 1.0f, 0.14f},
            { 0.00f, -0.35f, -0.08f, -0.62f, 1.1f, 0.18f}
    };

    /** Seamless closed-loop luxury color palette for per-letter "Thinking" & ChromaCodeView cycling. */
    public static final int[] LUXURY_PALETTE = {
            0xFFD77757, // Signature Coral Terracotta
            0xFFF2B880, // Champagne Gold
            0xFFF7EFE6, // Pearl Ivory
            0xFF67E8F9, // Crystal Neon Cyan
            0xFF818CF8, // Royal Periwinkle
            0xFFC084FC, // Velvet Neon Purple
            0xFFFB7185  // Rose Quartz
    };

    private static final String THINKING_WORD = "Thinking";

    private final Shard[] shards;
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shardEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint motePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint letterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF pillRect = new RectF();
    private final RectF arcRect = new RectF();
    private final float[] letterWidths = new float[THINKING_WORD.length()];
    private final char[] singleChar = new char[1];
    private float totalWordWidth = 0f;
    private float cachedScale = -1f;

    private ValueAnimator animator;
    private float shatterPhase = 0f; // 0..1 continuous shatter/reassemble cycle (~3.8s)
    private float colorPhase = 0f;   // 0..1 continuous silky color wave
    private String stageNote = "";   // optional concise muted detail when an agent stage updates
    private boolean running = false;
    private boolean compact = false;
    private boolean bareMode = false; // true = frameless inline (e.g., directly inside AI reply)
    private int accentColor = 0xFFD77757;
    private int accent2Color = 0xFFF2A65A;
    private int pearlColor = 0xFFF7F2EA;
    private float density;

    public ThinkingView(Context c) { this(c, null); }

    public ThinkingView(Context c, AttributeSet a) {
        super(c, a);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        density = getResources().getDisplayMetrics().density;

        shards = buildSculptedMShards();

        pillPaint.setStyle(Paint.Style.FILL);
        pillStrokePaint.setStyle(Paint.Style.STROKE);
        pillStrokePaint.setStrokeWidth(1.0f * density);

        haloPaint.setStyle(Paint.Style.FILL);

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(1.35f * density);
        ringPaint.setStrokeCap(Paint.Cap.ROUND);

        shardPaint.setStyle(Paint.Style.FILL);
        shardEdgePaint.setStyle(Paint.Style.STROKE);
        shardEdgePaint.setStrokeWidth(0.032f);
        shardEdgePaint.setStrokeJoin(Paint.Join.MITER);

        motePaint.setStyle(Paint.Style.FILL);

        // Prestigious editorial serif typography for the "Thinking" headline
        Typeface prestigeTf = Typeface.create("serif", Typeface.BOLD);
        letterPaint.setTypeface(prestigeTf);
        letterPaint.setTextAlign(Paint.Align.LEFT);
        letterPaint.setTextSize(15.0f * density);
        letterPaint.setSubpixelText(true);
        measureThinkingWord();

        subPaint.setTypeface(BuddyTheme.sans(c));
        subPaint.setTextAlign(Paint.Align.LEFT);
        subPaint.setTextSize(11.0f * density);
        subPaint.setSubpixelText(true);

        refreshColors();
    }

    /**
     * Partitions a high-contrast luxury monogram "M" (refined top/bottom serifs,
     * slender left/right verticals, tapered central V chevrons) into 14 seamless
     * polygon shards in normalized coordinates [-0.88..0.88] x [-0.78..0.78].
     */
    private static Shard[] buildSculptedMShards() {
        return new Shard[] {
                // 0: Left top editorial serif
                new Shard(new float[]{-0.88f, -0.78f, -0.44f, -0.78f, -0.52f, -0.64f, -0.82f, -0.64f},
                        -0.52f, -0.48f, -28f, 0.00f, 0.78f),
                // 1: Left pillar upper
                new Shard(new float[]{-0.76f, -0.64f, -0.54f, -0.64f, -0.54f, -0.14f, -0.76f, -0.02f},
                        -0.60f, -0.18f, -18f, 0.03f, 0.86f),
                // 2: Left pillar middle
                new Shard(new float[]{-0.76f, -0.02f, -0.54f, -0.14f, -0.54f,  0.34f, -0.76f,  0.42f},
                        -0.58f,  0.14f,  15f, 0.07f, 0.88f),
                // 3: Left pillar lower
                new Shard(new float[]{-0.76f,  0.42f, -0.54f,  0.34f, -0.54f,  0.64f, -0.76f,  0.64f},
                        -0.46f,  0.40f, -22f, 0.11f, 0.84f),
                // 4: Left bottom serif
                new Shard(new float[]{-0.88f,  0.64f, -0.42f,  0.64f, -0.46f,  0.78f, -0.88f,  0.78f},
                        -0.44f,  0.56f,  26f, 0.14f, 0.78f),

                // 5: Left diagonal upper (thick prestige downstroke)
                new Shard(new float[]{-0.60f, -0.78f, -0.40f, -0.78f, -0.18f, -0.22f, -0.34f, -0.10f},
                        -0.26f, -0.56f, -32f, 0.04f, 0.85f),
                // 6: Left diagonal lower
                new Shard(new float[]{-0.34f, -0.10f, -0.18f, -0.22f,  0.00f,  0.22f, -0.06f,  0.44f},
                        -0.20f,  0.34f,  24f, 0.09f, 0.86f),

                // 7: Center V diamond apex (keystone shard!)
                new Shard(new float[]{-0.06f,  0.44f,  0.00f,  0.22f,  0.06f,  0.44f,  0.00f,  0.62f},
                         0.00f,  0.66f,  42f, 0.12f, 0.76f),

                // 8: Right diagonal lower
                new Shard(new float[]{ 0.00f,  0.22f,  0.18f, -0.22f,  0.34f, -0.10f,  0.06f,  0.44f},
                         0.20f,  0.34f, -24f, 0.10f, 0.86f),
                // 9: Right diagonal upper
                new Shard(new float[]{ 0.40f, -0.78f,  0.60f, -0.78f,  0.34f, -0.10f,  0.18f, -0.22f},
                         0.26f, -0.56f,  32f, 0.05f, 0.85f),

                // 10: Right top editorial serif
                new Shard(new float[]{ 0.44f, -0.78f,  0.88f, -0.78f,  0.82f, -0.64f,  0.52f, -0.64f},
                         0.52f, -0.48f,  28f, 0.02f, 0.78f),
                // 11: Right pillar upper
                new Shard(new float[]{ 0.54f, -0.64f,  0.76f, -0.64f,  0.76f, -0.02f,  0.54f, -0.14f},
                         0.60f, -0.18f,  18f, 0.06f, 0.86f),
                // 12: Right pillar middle
                new Shard(new float[]{ 0.54f, -0.14f,  0.76f, -0.02f,  0.76f,  0.42f,  0.54f,  0.34f},
                         0.58f,  0.14f, -15f, 0.10f, 0.88f),
                // 13: Right pillar lower + bottom serif
                new Shard(new float[]{ 0.54f,  0.34f,  0.76f,  0.42f,  0.76f,  0.64f,  0.88f,  0.64f,
                                       0.88f,  0.78f,  0.46f,  0.78f,  0.42f,  0.64f,  0.54f,  0.64f},
                         0.48f,  0.50f,  24f, 0.15f, 0.82f)
        };
    }

    private void measureThinkingWord() {
        float sum = 0f;
        float track = 0.55f * density;
        for (int i = 0; i < THINKING_WORD.length(); i++) {
            singleChar[0] = THINKING_WORD.charAt(i);
            float w = letterPaint.measureText(singleChar, 0, 1);
            letterWidths[i] = w + track;
            sum += letterWidths[i];
        }
        totalWordWidth = sum;
    }

    public void refreshColors() {
        Context c = getContext();
        accentColor = BuddyTheme.accent(c);
        accent2Color = BuddyTheme.accent2(c);
        pearlColor = BuddyTheme.isLight(c) ? 0xFF1A1816 : 0xFFF7F2EA;
        pillPaint.setColor(BuddyTheme.withAlpha(BuddyTheme.surfaceSolid(c), BuddyTheme.isLight(c) ? 245 : 236));
        pillStrokePaint.setColor(BuddyTheme.withAlpha(accentColor, 88));
        subPaint.setColor(BuddyTheme.textDim(c));
        cachedScale = -1f; // rebuild gradient on next draw
    }

    /** Backwards-compatible setter (ignored since v16 always renders the signature "M" monogram). */
    public void setGlyph(String ignoredGlyph) {
        invalidate();
    }

    public void setCompact(boolean compact) {
        this.compact = compact;
        invalidate();
    }

    /** When true, omits the rounded pill frame (ideal for inline placement inside chat messages). */
    public void setBareMode(boolean bare) {
        this.bareMode = bare;
        invalidate();
    }

    public void setLabel(String text) {
        this.stageNote = cleanStageNote(text);
        invalidate();
    }

    private static String cleanStageNote(String text) {
        if (text == null) return "";
        String t = text.trim();
        // Strip default "Thinking..." so we never duplicate the color-cycling "Thinking" word
        if (t.isEmpty() || t.equalsIgnoreCase("thinking") || t.equalsIgnoreCase("thinking...")
                || t.equalsIgnoreCase("thinking…")) {
            return "";
        }
        // Strip legacy emojis if any caller passes them
        t = t.replace("\uD83E\uDD14", "").replace("\uD83D\uDCAD", "").trim();
        if (t.length() > 38) t = t.substring(0, 38) + "…";
        return t;
    }

    public void start() {
        start("Thinking");
    }

    public void start(String statusLabel) {
        start(statusLabel, null);
    }

    public void start(String statusLabel, String ignoredGlyph) {
        refreshColors();
        this.stageNote = cleanStageNote(statusLabel);
        animate().cancel();
        if (getVisibility() != VISIBLE) {
            setAlpha(0f);
            setVisibility(VISIBLE);
        }
        animate().alpha(1f).setDuration(220L).setListener(null).start();
        ensureAnimatorRunning();
    }

    private void ensureAnimatorRunning() {
        if (running && animator != null && animator.isRunning()) return;
        running = true;
        if (animator != null) animator.cancel();
        // 3.8s seamless master loop; color wave runs at 1.0x period so t=0 and t=1 wrap with zero seam!
        final long startTimeMs = android.view.animation.AnimationUtils.currentAnimationTimeMillis();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(3800L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.RESTART);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            long elapsed = android.view.animation.AnimationUtils.currentAnimationTimeMillis() - startTimeMs;
            shatterPhase = (elapsed % 3800L) / 3800f;
            colorPhase = (elapsed % 3200L) / 3200f;
            postInvalidateOnAnimation();
        });
        animator.start();
    }

    public void stop() {
        if (!running && getVisibility() != VISIBLE) return;
        running = false;
        animate().cancel();
        animate().alpha(0f).setDuration(200L).setListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (!running) {
                    stopAnimatorNow();
                    setVisibility(GONE);
                }
            }
        }).start();
    }

    /** Immediately stops without fade (useful when RecyclerView/ListView recycles an inline row). */
    public void stopImmediate() {
        running = false;
        animate().cancel();
        stopAnimatorNow();
        setVisibility(GONE);
    }

    private void stopAnimatorNow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    public boolean isRunning() {
        return running;
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) {
            stopAnimatorNow();
        } else if (running && isAttachedToWindow()) {
            ensureAnimatorRunning();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopAnimatorNow();
        running = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cy = h * 0.5f;

        // Compact avatar-only mode (e.g. tiny floating badge)
        if (compact) {
            float mRadius = Math.min(w, h) * 0.34f;
            drawShatteringM(canvas, w * 0.5f, cy, mRadius);
            return;
        }

        float mRadius = (bareMode ? 10.5f : 11.2f) * density;
        float dotsReserve = 18f * density;
        float noteWidth = stageNote.isEmpty() ? 0f : (12f * density + subPaint.measureText(stageNote));
        float padX = bareMode ? 4f * density : 14f * density;
        float iconBox = mRadius * 2.55f;
        float gap = 9f * density;
        float pillH = bareMode ? h : Math.min(h - 4f * density, 40f * density);
        float maxW = bareMode ? (w - 8f * density) : (w - 24f * density);
        float contentW = padX + iconBox + gap + totalWordWidth + dotsReserve + noteWidth + (bareMode ? 4f * density : padX);
        float pillW = Math.min(maxW, contentW);
        float left = bareMode ? 2f * density : 12f * density;
        float top = cy - pillH * 0.5f;

        if (!bareMode) {
            pillRect.set(left, top, left + pillW, top + pillH);
            float corner = pillH * 0.5f;
            canvas.drawRoundRect(pillRect, corner, corner, pillPaint);

            // Subtle breathing border tint harmonizing with the active color wave
            int rimColor = samplePalette(colorPhase);
            pillStrokePaint.setColor(BuddyTheme.withAlpha(BuddyTheme.blend(accentColor, rimColor, 0.35f), 108));
            canvas.drawRoundRect(pillRect, corner, corner, pillStrokePaint);
        }

        float mCx = left + padX + iconBox * 0.5f;
        drawShatteringM(canvas, mCx, cy, mRadius);

        // Draw prestigious per-letter color-cycling "Thinking" right beside the "M"
        float textX = left + padX + iconBox + gap;
        float clipRight = left + pillW - (bareMode ? 2f * density : padX * 0.65f);
        Paint.FontMetrics fm = letterPaint.getFontMetrics();
        float baseY = cy - (fm.ascent + fm.descent) * 0.5f;

        canvas.save();
        canvas.clipRect(textX - 2f, top, Math.max(textX, clipRight), top + pillH);

        float cursorX = textX;
        double waveBase = colorPhase * Math.PI * 2.0;
        for (int i = 0; i < THINKING_WORD.length(); i++) {
            float tCol = wrap01(colorPhase - i * 0.082f);
            int col = samplePalette(tCol);
            letterPaint.setColor(col);
            // Ultra-delicate silk vertical shimmer (0.85dp max — calm & prestigious)
            float lift = (float) Math.sin(waveBase - i * 0.52) * (0.85f * density);
            singleChar[0] = THINKING_WORD.charAt(i);
            canvas.drawText(singleChar, 0, 1, cursorX, baseY + lift, letterPaint);
            cursorX += letterWidths[i];
        }

        // Three smoothly fading trailing elegance dots continuing the color wave
        float dotY = baseY - 1.5f * density;
        float dotR = 1.25f * density;
        for (int dIdx = 0; dIdx < 3; dIdx++) {
            float pulse = 0.25f + 0.75f * (0.5f + 0.5f * (float) Math.sin(waveBase * 1.0 - (THINKING_WORD.length() + dIdx) * 0.65));
            int dCol = samplePalette(wrap01(colorPhase - (THINKING_WORD.length() + dIdx) * 0.082f));
            motePaint.setColor(BuddyTheme.withAlpha(dCol, (int) (pulse * 240)));
            canvas.drawCircle(cursorX + 3.5f * density + dIdx * (4.6f * density), dotY, dotR * (0.82f + 0.28f * pulse), motePaint);
        }

        // Optional crisp muted secondary stage note (e.g. "· Cloud · Kilo Auto")
        if (!stageNote.isEmpty()) {
            float noteX = cursorX + dotsReserve + 2f * density;
            if (noteX + 20f * density < clipRight) {
                Paint.FontMetrics sfm = subPaint.getFontMetrics();
                float sBaseY = cy - (sfm.ascent + sfm.descent) * 0.5f;
                canvas.drawText("· " + stageNote, noteX, sBaseY, subPaint);
            }
        }
        canvas.restore();
    }

    /**
     * Renders the luxury sculpted "M" monogram with seamless shatter -> drift -> fade -> reassemble loop.
     */
    private void drawShatteringM(Canvas canvas, float cx, float cy, float radius) {
        // Compute master envelope [0 = assembled solid M, 1 = fully shattered & faded constellation]
        float lockGlow = computeLockGlow(shatterPhase);
        float globalFade = computeGlobalFade(shatterPhase);

        // Rebuild gradient shader only when size/theme changes (zero per-frame allocation)
        if (Math.abs(cachedScale - radius) > 0.05f) {
            cachedScale = radius;
            shardPaint.setShader(new LinearGradient(
                    -0.9f, -0.8f, 0.9f, 0.8f,
                    new int[]{pearlColor, accentColor, accent2Color, pearlColor},
                    new float[]{0f, 0.36f, 0.72f, 1f},
                    Shader.TileMode.CLAMP));
            haloPaint.setShader(new RadialGradient(
                    0f, 0f, radius * 1.45f,
                    new int[]{BuddyTheme.withAlpha(accentColor, 110), Color.TRANSPARENT},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP));
        }

        // Soft pulsing ambient radial halo behind "M" (brightens gently upon lock-in reassembly)
        canvas.save();
        canvas.translate(cx, cy);
        int haloAlpha = (int) (32 + 52 * globalFade + 78 * lockGlow);
        haloPaint.setAlpha(Math.min(255, Math.max(0, haloAlpha)));
        canvas.drawCircle(0f, 0f, radius * (1.26f + 0.16f * lockGlow), haloPaint);

        // Delicate sweeping precision orbital arc around the monogram
        int arcCol = samplePalette(colorPhase);
        ringPaint.setColor(BuddyTheme.withAlpha(arcCol, (int) (60 + 95 * globalFade)));
        float ringR = radius * 1.18f;
        arcRect.set(-ringR, -ringR, ringR, ringR);
        float startDeg = colorPhase * 360f;
        canvas.drawArc(arcRect, startDeg, 68f + 36f * lockGlow, false, ringPaint);
        canvas.drawArc(arcRect, startDeg + 180f, 44f, false, ringPaint);

        // Gentle breathing scale for the monogram space
        float scale = radius * (0.86f + 0.04f * lockGlow);
        canvas.scale(scale, scale);

        // Luminous floating dust motes while disassembling/reassembling
        for (int i = 0; i < MOTES.length; i++) {
            float[] m = MOTES[i];
            float st = shardProgress(shatterPhase, m[5]);
            if (st <= 0.03f) continue;
            float mx = m[0] + m[2] * st * 0.78f;
            float my = m[1] + m[3] * st * 0.78f;
            float mAlpha = (float) Math.sin(st * Math.PI) * 0.85f;
            int mCol = samplePalette(wrap01(colorPhase + i * 0.13f));
            motePaint.setColor(BuddyTheme.withAlpha(mCol, (int) (mAlpha * 215)));
            canvas.drawCircle(mx, my, (m[4] * 0.042f) * (0.6f + 0.4f * mAlpha), motePaint);
        }

        // Draw all 14 interlocking shards of "M"
        int edgeTint = BuddyTheme.blend(pearlColor, arcCol, 0.45f);
        for (int i = 0; i < shards.length; i++) {
            Shard s = shards[i];
            float st = shardProgress(shatterPhase, s.delay); // 0 = locked, 1 = shattered peak

            // Graceful per-shard fade out during drift, fade smoothly back to 1.0 on reassembly
            float shardAlpha = (1f - 0.62f * st) * (0.42f + 0.58f * globalFade);
            int aInt = Math.max(58, Math.min(255, (int) (shardAlpha * 255f)));
            shardPaint.setAlpha(aInt);

            // Subtle crisp glowing edge highlight during mid-flight shatter
            float edgeVis = (float) Math.sin(st * Math.PI);
            shardEdgePaint.setColor(BuddyTheme.withAlpha(edgeTint, (int) (edgeVis * 210 + lockGlow * 120 + 48)));

            if (st < 0.001f) {
                canvas.drawPath(s.path, shardPaint);
                if (lockGlow > 0.02f) canvas.drawPath(s.path, shardEdgePaint);
            } else {
                // Curved silk drift path (tiny harmonic swirl so shards float weightlessly!)
                float driftScale = 0.74f;
                float swirl = (float) Math.sin(st * Math.PI) * 0.09f * ((i % 2 == 0) ? 1f : -1f);
                float tx = s.dx * st * driftScale - s.dy * swirl;
                float ty = s.dy * st * driftScale + s.dx * swirl;
                float rot = s.rotDeg * st;
                float sc = 1f - (1f - s.minScale) * st;

                canvas.save();
                canvas.translate(tx, ty);
                canvas.rotate(rot, s.cx, s.cy);
                canvas.scale(sc, sc, s.cx, s.cy);
                canvas.drawPath(s.path, shardPaint);
                canvas.drawPath(s.path, shardEdgePaint);
                canvas.restore();
            }
        }
        canvas.restore();
    }

    /**
     * Smooth staggered shatter curve in [0..1]:
     *  0.00..0.14  solid assembled prestige hold
     *  0.14..0.44  silky quintic shatter & drift outward
     *  0.44..0.56  weightless low-alpha drift hover
     *  0.56..0.86  smooth magnetic reassembly back to exact alignment
     *  0.86..1.00  luminous lock-in hold
     */
    private static float shardProgress(float p, float delay) {
        float d = delay * 0.55f;
        float outStart = 0.11f + d;
        float outEnd = 0.39f + d;
        float inStart = 0.53f + (0.09f - d * 0.7f);
        float inEnd = 0.82f + (0.09f - d * 0.7f);
        if (p <= outStart) return 0f;
        if (p < outEnd) return smootherStep((p - outStart) / (outEnd - outStart));
        if (p <= inStart) {
            // Subtle weightless hover float at peak dispersion
            float mid = (p - outEnd) / Math.max(0.01f, inStart - outEnd);
            return 0.96f + 0.04f * (float) Math.sin(mid * Math.PI);
        }
        if (p < inEnd) return 1f - smootherStep((p - inStart) / (inEnd - inStart));
        return 0f;
    }

    /** Graceful opacity curve: 1.0 when assembled, softly fades down to 0.42 mid-cycle, back to 1.0. */
    private static float computeGlobalFade(float p) {
        if (p < 0.14f || p > 0.88f) return 1f;
        if (p < 0.48f) {
            float t = smootherStep((p - 0.14f) / 0.34f);
            return 1f - 0.58f * t;
        }
        if (p < 0.55f) return 0.42f;
        float t = smootherStep((p - 0.55f) / 0.33f);
        return 0.42f + 0.58f * t;
    }

    /** Subtle radiant flare right as the shards lock back into the crisp "M". */
    private static float computeLockGlow(float p) {
        if (p >= 0.84f && p <= 0.99f) {
            float t = (p - 0.84f) / 0.15f;
            return (float) Math.sin(t * Math.PI);
        }
        return 0f;
    }

    /** Perlin quintic smootherstep: C2-continuous (zero acceleration discontinuity!). */
    public static float smootherStep(float x) {
        if (x <= 0f) return 0f;
        if (x >= 1f) return 1f;
        return x * x * x * (x * (x * 6f - 15f) + 10f);
    }

    public static float wrap01(float v) {
        float r = v % 1f;
        return r < 0f ? r + 1f : r;
    }

    /** Samples the closed-loop luxury color palette with cosine smoothing (zero harsh jumps). */
    public static int samplePalette(float t) {
        int n = LUXURY_PALETTE.length;
        float pos = wrap01(t) * n;
        int i0 = ((int) pos) % n;
        int i1 = (i0 + 1) % n;
        float frac = pos - (int) pos;
        // Cosine ease between palette stops for velvet-smooth perceptual flow
        float smooth = 0.5f - 0.5f * (float) Math.cos(frac * Math.PI);
        int c0 = LUXURY_PALETTE[i0];
        int c1 = LUXURY_PALETTE[i1];
        int r = (int) (Color.red(c0) + (Color.red(c1) - Color.red(c0)) * smooth);
        int g = (int) (Color.green(c0) + (Color.green(c1) - Color.green(c0)) * smooth);
        int b = (int) (Color.blue(c0) + (Color.blue(c1) - Color.blue(c0)) * smooth);
        return Color.rgb(r, g, b);
    }
}
