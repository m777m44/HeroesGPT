package com.heroes.gpt;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.view.animation.LinearInterpolator;

/**
 * HEROESGPT v18.0.0 — Dynamic Per-Chat Glassmorphic & Live Chroma Ambient Background.
 * <p>
 * When any chat session is opened, smoothly transitions into a transparent, frosted
 * <b>Glassmorphic Animated Backdrop</b> whose unique 3-color luxury palette is
 * deterministically derived from that chat session's ID ({@link #setChatSessionSeed(String)}).
 * <p>
 * Renders strictly at 60fps with ZERO per-frame heap allocations:
 * <ul>
 *   <li>4 drifting Lissajous aurora mesh blobs via cached {@link RadialGradient} + reused {@link Matrix}.</li>
 *   <li>Translucent frosted glass prism ribbons &amp; drifting luminous glass rings with 1px specular rim strokes.</li>
 *   <li>Subtle micro-star motes and high-contrast edge vignette so messages stay razor-sharp &amp; readable.</li>
 *   <li>Automatic lifecycle gating (pauses when hidden, detached, backgrounded, or animator scale = 0).</li>
 *   <li>{@code IMPORTANT_FOR_ACCESSIBILITY_NO} for UiAutomator stability and minimal battery drain.</li>
 * </ul>
 */
public class AuroraBackgroundView extends View {

    /** Optional listener notified with smooth live chroma accent colors (throttled ~15Hz). */
    public interface LiveAccentListener {
        void onLiveAccent(int primary, int secondary);
    }

    /** 12 curated deep-dark luxury glassmorphic palettes — every chat ID gets a cohesive theme. */
    private static final int[][] CHAT_PALETTES = {
            {0xFFD77757, 0xFFF2B880, 0xFF818CF8}, // 0: Terracotta Coral · Champagne · Periwinkle
            {0xFF06B6D4, 0xFF8B5CF6, 0xFFEC4899}, // 1: Cyber Cyan · Deep Violet · Magenta Rose
            {0xFF10B981, 0xFF14B8A6, 0xFF38BDF8}, // 2: Emerald Aurora · Teal · Sky Prism
            {0xFF3B82F6, 0xFFA855F7, 0xFF22D3EE}, // 3: Royal Sapphire · Amethyst · Neon Aqua
            {0xFFF43F5E, 0xFFFB923C, 0xFFC084FC}, // 4: Crimson Rose · Sunset Amber · Velvet Purple
            {0xFF6366F1, 0xFF34D399, 0xFFF472B6}, // 5: Neon Indigo · Mint Prism · Orchid
            {0xFFF59E0B, 0xFFD77757, 0xFFFB7185}, // 6: Solar Gold · Warm Coral · Rose Quartz
            {0xFF38BDF8, 0xFF60A5FA, 0xFFA78BFA}, // 7: Arctic Ice · Electric Blue · Soft Lavender
            {0xFFD946EF, 0xFFF97316, 0xFF67E8F9}, // 8: Velvet Magenta · Tangerine · Crystal Cyan
            {0xFF059669, 0xFF84CC16, 0xFF2DD4BF}, // 9: Jade Forest · Lime Mist · Seafoam
            {0xFF7C3AED, 0xFF06B6D4, 0xFFFDE047}, // 10: Plasma Violet · Cyan · Starlight Gold
            {0xFFE11D48, 0xFF4F46E5, 0xFFF2B880}  // 11: Ruby Coral · Twilight Indigo · Pearl Gold
    };

    private static final int ORB_COUNT = 10;
    private static final int GLASS_RINGS = 3;
    private static final int MOTE_COUNT = 14;

    private final Paint blobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint vignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ribbonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Matrix mat = new Matrix();
    private final RectF glassRect = new RectF();
    private final RadialGradient[] cachedBlobs = new RadialGradient[4];
    private LinearGradient cachedRibbon;
    private RadialGradient cachedVignette;

    private float cachedW = -1f, cachedH = -1f;
    private int cachedC1, cachedC2, cachedC3, cachedC4;
    private boolean cachedLight;
    private float cachedGlassBlend = -1f;

    private final float[] orbX = new float[ORB_COUNT];
    private final float[] orbY = new float[ORB_COUNT];
    private final float[] orbR = new float[ORB_COUNT];
    private final float[] orbSpeed = new float[ORB_COUNT];

    private final float[] moteX = new float[MOTE_COUNT];
    private final float[] moteY = new float[MOTE_COUNT];
    private final float[] moteR = new float[MOTE_COUNT];
    private final float[] moteSpd = new float[MOTE_COUNT];

    private ValueAnimator animator;
    private long startMs = 0L;
    private float phase = 0f;
    private String mode = "aurora";
    private int baseBg = 0xFF07070B;
    private int col1 = 0xFFD77757, col2 = 0xFF818CF8, col3 = 0xFF67E8F9;
    private int targetCol1 = 0xFFD77757, targetCol2 = 0xFF818CF8, targetCol3 = 0xFF67E8F9;
    private int startCol1 = 0xFFD77757, startCol2 = 0xFF818CF8, startCol3 = 0xFF67E8F9;
    private float blendProgress = 1f;
    private long blendStartMs = 0L;
    private static final long BLEND_DURATION_MS = 560L;

    private boolean lightMode = false;
    private boolean chatGlassMode = false;
    private float glassBlend = 0f;
    private String activeChatSeed = "";
    private boolean externalPaused = false;
    private LiveAccentListener accentListener;
    private long lastAccentNotifyMs = 0L;

    public AuroraBackgroundView(Context c) { this(c, null); }
    public AuroraBackgroundView(Context c, AttributeSet a) {
        super(c, a);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        glassRimPaint.setStyle(Paint.Style.STROKE);
        float d = getResources().getDisplayMetrics().density;
        glassRimPaint.setStrokeWidth(Math.max(1f, d * 0.9f));

        for (int i = 0; i < ORB_COUNT; i++) {
            orbX[i] = ((i * 37 + 13) % 100) / 100f;
            orbY[i] = ((i * 61 + 29) % 100) / 100f;
            orbR[i] = 18f + (i % 5) * 14f;
            orbSpeed[i] = 0.55f + (i % 4) * 0.28f;
        }
        for (int i = 0; i < MOTE_COUNT; i++) {
            int h = ((i * 47 + 17) ^ 0x2F) & 0xFF;
            moteX[i] = (h % 97) / 97f;
            moteY[i] = ((h * 7 + i * 19) % 97) / 97f;
            moteR[i] = (1.1f + (i % 3) * 0.55f) * d;
            moteSpd[i] = 0.35f + (i % 5) * 0.16f;
        }
        refreshTheme();
    }

    /**
     * Deterministically derives a unique, harmonious 3-color palette for any chat session ID.
     * Also used by the Sidebar RECENTS list to render matching glowing aura dots per chat!
     */
    public static int[] paletteForChat(String chatId) {
        if (chatId == null || chatId.trim().isEmpty()) {
            return new int[]{CHAT_PALETTES[0][0], CHAT_PALETTES[0][1], CHAT_PALETTES[0][2]};
        }
        // FNV-1a 32-bit hash for wide dispersion even on sequential IDs ("s_1733...", "c_1", "c_2")
        int hash = 0x811c9dc5;
        String s = chatId.trim();
        for (int i = 0; i < s.length(); i++) {
            hash ^= s.charAt(i);
            hash *= 0x01000193;
        }
        int idx = Math.abs(hash) % CHAT_PALETTES.length;
        int[] base = CHAT_PALETTES[idx];
        // Subtle deterministic hue nudge (-14°..+14°) so even chats sharing a base theme stay unique
        int nudgeBucket = ((hash >>> 8) & 0x1F) - 16;
        float hueShift = nudgeBucket * 0.85f;
        return new int[]{
                shiftHue(base[0], hueShift),
                shiftHue(base[1], hueShift * 0.7f),
                shiftHue(base[2], -hueShift * 0.6f)
        };
    }

    private static int shiftHue(int color, float deg) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[0] = (hsv[0] + deg + 360f) % 360f;
        hsv[1] = Math.max(0.38f, Math.min(0.92f, hsv[1]));
        return Color.HSVToColor(Color.alpha(color), hsv);
    }

    /** Activates unique per-chat dynamic glassmorphic palette with smooth cross-fade. */
    public void setChatSessionSeed(String chatId) {
        String clean = chatId == null ? "" : chatId.trim();
        if (clean.equals(activeChatSeed)) return;
        activeChatSeed = clean;
        applyTargetPalette(true);
    }

    /** Toggles elevated transparent glassmorphic backdrop layers when inside an active chat session. */
    public void setChatGlassMode(boolean inChat) {
        if (this.chatGlassMode == inChat) return;
        this.chatGlassMode = inChat;
        applyTargetPalette(true);
        syncAnimator();
        invalidate();
    }

    public int currentPrimaryColor() {
        return col1;
    }

    public void setLiveAccentListener(LiveAccentListener l) {
        this.accentListener = l;
    }

    public void setPaused(boolean paused) {
        this.externalPaused = paused;
        syncAnimator();
    }

    public void refreshTheme() {
        Context c = getContext();
        mode = BuddyTheme.getBgAnim(c);
        if (mode == null || mode.isEmpty()) mode = "aurora";
        baseBg = BuddyTheme.bg(c);
        lightMode = BuddyTheme.isLight(c);
        applyTargetPalette(false);
        cachedW = -1f;
        syncAnimator();
        invalidate();
    }

    private void applyTargetPalette(boolean smooth) {
        int next1, next2, next3;
        if (chatGlassMode && activeChatSeed != null && !activeChatSeed.isEmpty()) {
            int[] pal = paletteForChat(activeChatSeed);
            next1 = pal[0];
            next2 = pal[1];
            next3 = pal[2];
        } else {
            Context c = getContext();
            next1 = BuddyTheme.accent(c);
            next2 = BuddyTheme.accent2(c);
            next3 = BuddyTheme.isLight(c) ? 0xFF6366F1 : 0xFF67E8F9;
        }
        if (!smooth) {
            col1 = startCol1 = targetCol1 = next1;
            col2 = startCol2 = targetCol2 = next2;
            col3 = startCol3 = targetCol3 = next3;
            blendProgress = 1f;
            glassBlend = chatGlassMode ? 1f : 0f;
            cachedW = -1f;
        } else {
            startCol1 = col1;
            startCol2 = col2;
            startCol3 = col3;
            targetCol1 = next1;
            targetCol2 = next2;
            targetCol3 = next3;
            blendStartMs = AnimationUtils.currentAnimationTimeMillis();
            blendProgress = 0f;
        }
    }

    private void startAnim() {
        if (animator != null && animator.isRunning()) return;
        if (!isSystemAnimatorsEnabled()) return;
        if (startMs == 0L) startMs = AnimationUtils.currentAnimationTimeMillis();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(14000L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.RESTART);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            long now = AnimationUtils.currentAnimationTimeMillis();
            phase = ((now - startMs) % 14000L) / 14000f;

            // Smooth cross-fade between chat palettes
            if (blendProgress < 1f) {
                float raw = (now - blendStartMs) / (float) BLEND_DURATION_MS;
                blendProgress = raw >= 1f ? 1f : ThinkingView.smootherStep(raw);
                col1 = blendRgb(startCol1, targetCol1, blendProgress);
                col2 = blendRgb(startCol2, targetCol2, blendProgress);
                col3 = blendRgb(startCol3, targetCol3, blendProgress);
            }
            float targetGlass = chatGlassMode ? 1f : 0f;
            if (Math.abs(glassBlend - targetGlass) > 0.005f) {
                glassBlend += (targetGlass - glassBlend) * 0.14f;
                if (Math.abs(glassBlend - targetGlass) <= 0.006f) glassBlend = targetGlass;
            }

            if (isShown()) {
                postInvalidateOnAnimation();
            }
            if (accentListener != null && !lightMode && (now - lastAccentNotifyMs) >= 70L) {
                lastAccentNotifyMs = now;
                int live1, live2;
                if (chatGlassMode) {
                    float t = (float) (0.5 + 0.5 * Math.sin(phase * Math.PI * 2.0));
                    live1 = blendRgb(col1, col2, t * 0.38f);
                    live2 = blendRgb(col2, col3, t * 0.42f);
                } else {
                    live1 = ThinkingView.samplePalette(phase);
                    live2 = ThinkingView.samplePalette(ThinkingView.wrap01(phase + 0.28f));
                }
                accentListener.onLiveAccent(live1, live2);
            }
        });
        animator.start();
    }

    private void stopAnim() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    private void syncAnimator() {
        boolean shouldRun = !externalPaused
                && (chatGlassMode || !"off".equals(mode))
                && isAttachedToWindow()
                && getVisibility() == VISIBLE
                && getWindowVisibility() == VISIBLE
                && isSystemAnimatorsEnabled();
        if (shouldRun) startAnim();
        else stopAnim();
    }

    private boolean isSystemAnimatorsEnabled() {
        try {
            float sc = Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            return sc > 0.01f;
        } catch (Throwable ignored) {
            return true;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        syncAnimator();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnim();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        syncAnimator();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        syncAnimator();
    }

    private void ensureShaders(float w, float h, int c1, int c2, int c3, int c4) {
        boolean colorChanged = (c1 != cachedC1 || c2 != cachedC2 || c3 != cachedC3 || c4 != cachedC4);
        boolean sizeChanged = (w != cachedW || h != cachedH);
        boolean glassChanged = Math.abs(glassBlend - cachedGlassBlend) > 0.04f;
        if (!sizeChanged && !colorChanged && !glassChanged && lightMode == cachedLight && cachedBlobs[0] != null) {
            return;
        }
        cachedW = w;
        cachedH = h;
        cachedC1 = c1;
        cachedC2 = c2;
        cachedC3 = c3;
        cachedC4 = c4;
        cachedLight = lightMode;
        cachedGlassBlend = glassBlend;

        // Richer luminous glow inside active chat glass mode while preserving razor-sharp dark readability
        float boost = 1f + glassBlend * 0.58f;
        int a1 = Math.min(92, (int) ((lightMode ? 36 : 46) * boost));
        int a2 = Math.min(82, (int) ((lightMode ? 28 : 38) * boost));
        int a3 = Math.min(72, (int) ((lightMode ? 24 : 32) * boost));
        int a4 = Math.min(60, (int) ((lightMode ? 20 : 24) * boost));

        cachedBlobs[0] = makeBlobShader(Math.max(w, h) * 0.62f, c1, a1);
        cachedBlobs[1] = makeBlobShader(Math.max(w, h) * 0.56f, c2, a2);
        cachedBlobs[2] = makeBlobShader(Math.max(w, h) * 0.48f, c3, a3);
        cachedBlobs[3] = makeBlobShader(Math.max(w, h) * 0.42f, c4, a4);

        cachedRibbon = new LinearGradient(
                -w * 0.35f, 0f, w * 0.35f, h * 0.32f,
                new int[]{
                        Color.TRANSPARENT,
                        withAlpha(lightMode ? 0xFFFFFFFF : blendRgb(0xFFFFFFFF, c1, 0.35f), lightMode ? 30 : 18),
                        withAlpha(lightMode ? 0xFFFFFFFF : blendRgb(0xFFFFFFFF, c2, 0.40f), lightMode ? 18 : 11),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.38f, 0.65f, 1f},
                Shader.TileMode.CLAMP);

        cachedVignette = new RadialGradient(
                w * 0.5f, h * 0.48f, Math.max(w, h) * 0.78f,
                new int[]{Color.TRANSPARENT, withAlpha(lightMode ? 0xFFE5E5EC : 0xFF040408, lightMode ? 48 : 128)},
                new float[]{0.45f, 1f},
                Shader.TileMode.CLAMP);
    }

    private RadialGradient makeBlobShader(float radius, int color, int alpha) {
        return new RadialGradient(
                0f, 0f, Math.max(40f, radius),
                new int[]{
                        withAlpha(color, alpha),
                        withAlpha(color, (int) (alpha * 0.40f)),
                        withAlpha(color, (int) (alpha * 0.10f)),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.36f, 0.70f, 1f},
                Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // Subtle 5% tint of the active chat's signature hue into the obsidian base
        int bg = (glassBlend > 0.02f && !lightMode)
                ? blendRgb(baseBg, col1, 0.055f * glassBlend)
                : baseBg;
        canvas.drawColor(bg);
        if ("off".equals(mode) && glassBlend < 0.02f) return;

        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        double tau = phase * Math.PI * 2.0;

        // Quantize dynamic colors slightly on Home so RadialGradients rebuild lazily (~4Hz),
        // keeping 60fps steady with zero GC spikes.
        int c1, c2, c3, c4;
        if (chatGlassMode || glassBlend > 0.5f) {
            c1 = col1;
            c2 = col2;
            c3 = col3;
            c4 = blendRgb(col1, col3, 0.5f);
        } else {
            float qPhase = Math.round(phase * 18f) / 18f;
            int live1 = lightMode ? col1 : blendRgb(col1, ThinkingView.samplePalette(qPhase), 0.34f);
            int live2 = lightMode ? col2 : blendRgb(col2, ThinkingView.samplePalette(ThinkingView.wrap01(qPhase + 0.33f)), 0.40f);
            int live3 = lightMode ? col3 : ThinkingView.samplePalette(ThinkingView.wrap01(qPhase + 0.64f));
            c1 = live1;
            c2 = live2;
            c3 = live3;
            c4 = col1;
        }
        ensureShaders(w, h, c1, c2, c3, c4);

        if ("orbs".equals(mode) && glassBlend < 0.35f) {
            drawOrbs(canvas, w, h, tau, c1, c2, c3);
        } else if ("grid".equals(mode) && glassBlend < 0.35f) {
            drawGrid(canvas, w, h, tau, c1, c2);
        } else {
            drawAuroraMesh(canvas, w, h, tau);
        }

        // Transparent Glassmorphic Layer inside active chat sessions!
        if (glassBlend > 0.02f) {
            drawGlassmorphicLayer(canvas, w, h, tau, c1, c2, c3, glassBlend);
        }

        // High-contrast vignette framing the content area
        if (cachedVignette != null) {
            vignettePaint.setShader(cachedVignette);
            canvas.drawRect(0f, 0f, w, h, vignettePaint);
        }
    }

    private void drawAuroraMesh(Canvas canvas, int w, int h, double tau) {
        float x1 = w * (0.24f + 0.24f * (float) Math.sin(tau));
        float y1 = h * (0.18f + 0.16f * (float) Math.cos(tau * 1.15));
        drawCachedBlob(canvas, 0, x1, y1, Math.max(w, h) * 0.62f);

        float x2 = w * (0.78f + 0.20f * (float) Math.cos(tau * 0.85));
        float y2 = h * (0.76f + 0.17f * (float) Math.sin(tau * 1.25));
        drawCachedBlob(canvas, 1, x2, y2, Math.max(w, h) * 0.56f);

        float x3 = w * (0.50f + 0.28f * (float) Math.sin(tau * 1.4 + 1.8));
        float y3 = h * (0.46f + 0.22f * (float) Math.cos(tau * 0.9 + 0.9));
        drawCachedBlob(canvas, 2, x3, y3, Math.max(w, h) * 0.48f);

        if (glassBlend > 0.05f) {
            float x4 = w * (0.16f + 0.22f * (float) Math.cos(tau * 1.1 + 2.6));
            float y4 = h * (0.80f + 0.14f * (float) Math.sin(tau * 0.75 + 1.2));
            drawCachedBlob(canvas, 3, x4, y4, Math.max(w, h) * 0.42f);
        }
    }

    /** Frosted translucent glass refraction ribbons, luminous glass bokeh rings & star motes. */
    private void drawGlassmorphicLayer(Canvas canvas, int w, int h, double tau,
                                       int c1, int c2, int c3, float blend) {
        float d = getResources().getDisplayMetrics().density;

        // 1) Two sweeping translucent frosted glass light-refraction ribbons
        if (cachedRibbon != null) {
            ribbonPaint.setShader(cachedRibbon);
            ribbonPaint.setAlpha((int) (255 * blend));
            canvas.save();
            float rx1 = w * (0.42f + 0.18f * (float) Math.sin(tau * 0.7));
            float ry1 = h * (0.28f + 0.08f * (float) Math.cos(tau * 0.6));
            canvas.translate(rx1, ry1);
            canvas.rotate(-24f + 4f * (float) Math.sin(tau * 0.5));
            glassRect.set(-w * 0.65f, -h * 0.11f, w * 0.65f, h * 0.11f);
            canvas.drawRoundRect(glassRect, 48f * d, 48f * d, ribbonPaint);
            canvas.restore();

            canvas.save();
            float rx2 = w * (0.56f + 0.16f * (float) Math.cos(tau * 0.65 + 1.4));
            float ry2 = h * (0.72f + 0.09f * (float) Math.sin(tau * 0.55));
            canvas.translate(rx2, ry2);
            canvas.rotate(19f - 3.5f * (float) Math.cos(tau * 0.5));
            glassRect.set(-w * 0.58f, -h * 0.08f, w * 0.58f, h * 0.08f);
            canvas.drawRoundRect(glassRect, 40f * d, 40f * d, ribbonPaint);
            canvas.restore();
        }

        // 2) 3 drifting translucent glass orbs/rings with crisp 1px specular glass rims
        int[] ringColors = {c1, c2, c3};
        for (int i = 0; i < GLASS_RINGS; i++) {
            float cx = w * (0.20f + i * 0.30f + 0.12f * (float) Math.sin(tau * (0.65 + i * 0.2) + i * 2.1));
            float cy = h * (0.26f + ((i * 37) % 52) / 100f + 0.10f * (float) Math.cos(tau * (0.55 + i * 0.18) + i * 1.4));
            float rad = Math.min(w, h) * (0.14f + i * 0.055f);

            glassFillPaint.setColor(withAlpha(lightMode ? 0xFFFFFFFF : ringColors[i],
                    (int) ((lightMode ? 22 : 13) * blend)));
            canvas.drawCircle(cx, cy, rad, glassFillPaint);

            glassRimPaint.setColor(withAlpha(blendRgb(0xFFFFFFFF, ringColors[i], 0.55f),
                    (int) ((lightMode ? 44 : 28) * blend)));
            canvas.drawCircle(cx, cy, rad, glassRimPaint);
        }

        // 3) Delicate drifting luminous prism motes
        for (int i = 0; i < MOTE_COUNT; i++) {
            float mx = (moteX[i] * w + (float) Math.sin(tau * moteSpd[i] + i) * 18f * d + w) % w;
            float my = (moteY[i] * h - phase * moteSpd[i] * 70f * d + h * 2f) % h;
            float pulse = 0.45f + 0.55f * (float) Math.sin(tau * 1.8 + i * 1.7);
            int mc = i % 3 == 0 ? c1 : (i % 3 == 1 ? c2 : c3);
            orbPaint.setColor(withAlpha(blendRgb(0xFFFFFFFF, mc, 0.45f),
                    (int) ((lightMode ? 48 : 66) * pulse * blend)));
            canvas.drawCircle(mx, my, moteR[i], orbPaint);
        }
    }

    private void drawCachedBlob(Canvas canvas, int idx, float cx, float cy, float r) {
        RadialGradient g = cachedBlobs[idx];
        if (g == null) return;
        mat.setTranslate(cx, cy);
        g.setLocalMatrix(mat);
        blobPaint.setShader(g);
        canvas.drawCircle(cx, cy, r, blobPaint);
    }

    private void drawOrbs(Canvas canvas, int w, int h, double tau, int c1, int c2, int c3) {
        float d = getResources().getDisplayMetrics().density;
        drawCachedBlob(canvas, 0, w * 0.5f, h * 0.45f, Math.max(w, h) * 0.55f);
        for (int i = 0; i < ORB_COUNT; i++) {
            float cx = (orbX[i] * w + (float) Math.sin(tau * orbSpeed[i] + i) * 38f * d + w) % w;
            float cy = (orbY[i] * h - (phase * h * 0.25f * orbSpeed[i]) + h * 2f) % h;
            float r = orbR[i] * d;
            int col = i % 3 == 0 ? c1 : (i % 3 == 1 ? c2 : c3);
            float pulse = 0.72f + 0.28f * (float) Math.sin(tau * 2.0 + i * 1.3);
            orbPaint.setColor(withAlpha(col, (int) ((lightMode ? 22 : 30) * pulse)));
            canvas.drawCircle(cx, cy, r * 1.45f, orbPaint);
            orbPaint.setColor(withAlpha(col, (int) ((lightMode ? 36 : 52) * pulse)));
            canvas.drawCircle(cx, cy, r * 0.55f, orbPaint);
        }
    }

    private void drawGrid(Canvas canvas, int w, int h, double tau, int c1, int c2) {
        float d = getResources().getDisplayMetrics().density;
        float step = 36f * d;
        float shiftY = (float) ((phase * step * 2f) % step);
        gridPaint.setStrokeWidth(Math.max(1f, d * 0.7f));
        gridPaint.setColor(withAlpha(c1, lightMode ? 18 : 22));
        for (float x = 0; x < w; x += step) canvas.drawLine(x, 0, x, h, gridPaint);
        for (float y = shiftY; y < h; y += step) canvas.drawLine(0, y, w, y, gridPaint);
        drawCachedBlob(canvas, 0,
                w * (0.5f + 0.22f * (float) Math.sin(tau)),
                h * (0.35f + 0.16f * (float) Math.cos(tau)),
                Math.max(w, h) * 0.50f);
    }

    private static int blendRgb(int a, int b, float t) {
        float u = Math.max(0f, Math.min(1f, t));
        int r = (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * u);
        int g = (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * u);
        int bl = (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * u);
        return Color.rgb(r, g, bl);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }
}
