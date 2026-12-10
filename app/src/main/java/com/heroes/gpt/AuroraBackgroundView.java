package com.heroes.gpt;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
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
 * HEROESGPT v28 — the animated backdrop behind the chat.
 * <p>
 * Layers, back to front: the theme background, an optional wallpaper (bundled picture, imported
 * picture or painted gradient) under a readability scrim, two slow ambient glows, a field of
 * glass bubbles with depth, and an edge vignette. The bubbles use the colours of the "M"
 * thinking animation ({@link ThinkingView#LUXURY_PALETTE}) mixed with the palette of the open
 * chat; each one drifts upward, sways, and fades in and out on its own cycle. Far bubbles are
 * smaller, fainter and slower than near ones, which gives the 3D feel.
 * <p>
 * Frame cost: the bubbles are pre-rendered sprites, so a frame is a handful of bitmap draws and
 * two cached gradients, with no allocation. The animation stops whenever the view is hidden,
 * detached, paused by the host, or system animations are switched off.
 */
public class AuroraBackgroundView extends View {

    /** Optional listener notified with smooth live chroma accent colors (throttled). */
    public interface LiveAccentListener {
        void onLiveAccent(int primary, int secondary);
    }

    /** 12 curated palettes — every chat ID gets a cohesive theme. */
    private static final int[][] CHAT_PALETTES = {
            {0xFFD77757, 0xFFF2B880, 0xFF818CF8},
            {0xFF06B6D4, 0xFF8B5CF6, 0xFFEC4899},
            {0xFF10B981, 0xFF14B8A6, 0xFF38BDF8},
            {0xFF3B82F6, 0xFFA855F7, 0xFF22D3EE},
            {0xFFF43F5E, 0xFFFB923C, 0xFFC084FC},
            {0xFF6366F1, 0xFF34D399, 0xFFF472B6},
            {0xFFF59E0B, 0xFFD77757, 0xFFFB7185},
            {0xFF38BDF8, 0xFF60A5FA, 0xFFA78BFA},
            {0xFFD946EF, 0xFFF97316, 0xFF67E8F9},
            {0xFF059669, 0xFF84CC16, 0xFF2DD4BF},
            {0xFF7C3AED, 0xFF06B6D4, 0xFFFDE047},
            {0xFFE11D48, 0xFF4F46E5, 0xFFF2B880}
    };

    private static final int BUBBLES = 16;
    private static final int SPRITES = ThinkingView.LUXURY_PALETTE.length;
    private static final long BLEND_DURATION_MS = 560L;

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint blobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint vignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix mat = new Matrix();
    private final Matrix wallMat = new Matrix();
    private final RectF dst = new RectF();

    // Bubble model: fixed per bubble, positions are derived from time.
    private final float[] depth = new float[BUBBLES];
    private final float[] period = new float[BUBBLES];
    private final float[] offset = new float[BUBBLES];
    private final float[] swaySpeed = new float[BUBBLES];
    private final int[] spriteOf = new int[BUBBLES];
    private final int[] order = new int[BUBBLES];

    private final Bitmap[] sprites = new Bitmap[SPRITES];
    private int spriteC1, spriteC2, spriteC3;
    private boolean spriteLight;
    private boolean spritesReady;

    private final RadialGradient[] cachedBlobs = new RadialGradient[2];
    private RadialGradient cachedVignette;
    private LinearGradient cachedWallGradient;
    private float cachedW = -1f, cachedH = -1f;
    private int cachedC1, cachedC2;
    private boolean cachedLight;

    private Bitmap wallpaper;
    private ThemeCatalog.Wallpaper wallGradient;
    private int wallGeneration;
    private float wallMatW = -1f, wallMatH = -1f;
    private Bitmap wallMatFor;

    private ValueAnimator animator;
    private long startMs = 0L;
    private float seconds = 0f;
    private float phase = 0f;
    private int baseBg = 0xFF07070B;
    private int col1 = 0xFFD77757, col2 = 0xFF818CF8, col3 = 0xFF67E8F9;
    private int targetCol1 = 0xFFD77757, targetCol2 = 0xFF818CF8, targetCol3 = 0xFF67E8F9;
    private int startCol1 = 0xFFD77757, startCol2 = 0xFF818CF8, startCol3 = 0xFF67E8F9;
    private float blendProgress = 1f;
    private long blendStartMs = 0L;

    private boolean lightMode = false;
    private boolean liveChroma = false;
    private boolean chatGlassMode = false;
    private float glassBlend = 0f;
    private String activeChatSeed = "";
    private boolean externalPaused = false;
    private LiveAccentListener accentListener;
    private long lastAccentNotifyMs = 0L;
    private final float density;

    public AuroraBackgroundView(Context c) { this(c, null); }

    public AuroraBackgroundView(Context c, AttributeSet a) {
        super(c, a);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < BUBBLES; i++) {
            depth[i] = 0.30f + 0.70f * hash01(i * 31 + 7);
            period[i] = 10f + 9f * hash01(i * 17 + 3) + (1f - depth[i]) * 6f;
            offset[i] = hash01(i * 53 + 11);
            swaySpeed[i] = 0.22f + 0.30f * hash01(i * 29 + 5);
            spriteOf[i] = i % SPRITES;
            order[i] = i;
        }
        // Far bubbles first, near bubbles on top.
        for (int i = 1; i < BUBBLES; i++) {
            int v = order[i];
            int j = i - 1;
            while (j >= 0 && depth[order[j]] > depth[v]) { order[j + 1] = order[j]; j--; }
            order[j + 1] = v;
        }
        refreshTheme();
    }

    /** Deterministic value in 0..1 for an integer seed. */
    private static float hash01(int n) {
        int h = n * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return ((h >>> 8) & 0xFFFF) / 65535f;
    }

    /**
     * Deterministically derives a unique, harmonious 3-color palette for any chat session ID.
     * Also used by the sidebar recents list for the matching dot of each chat.
     */
    public static int[] paletteForChat(String chatId) {
        if (chatId == null || chatId.trim().isEmpty()) {
            return new int[]{CHAT_PALETTES[0][0], CHAT_PALETTES[0][1], CHAT_PALETTES[0][2]};
        }
        int hash = 0x811c9dc5;
        String s = chatId.trim();
        for (int i = 0; i < s.length(); i++) {
            hash ^= s.charAt(i);
            hash *= 0x01000193;
        }
        int idx = (hash & 0x7FFFFFFF) % CHAT_PALETTES.length;
        int[] base = CHAT_PALETTES[idx];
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

    /** Activates the palette of a chat with a smooth cross-fade. */
    public void setChatSessionSeed(String chatId) {
        String clean = chatId == null ? "" : chatId.trim();
        if (clean.equals(activeChatSeed)) return;
        activeChatSeed = clean;
        applyTargetPalette(true);
    }

    /** True inside an open chat (per-chat palette), false on the home screen (theme palette). */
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

    /** Re-reads theme colours and the chosen wallpaper. */
    public void refreshTheme() {
        Context c = getContext();
        BuddyTheme.Preset p = BuddyTheme.getPreset(c);
        baseBg = BuddyTheme.bg(c);
        lightMode = BuddyTheme.isLight(c);
        liveChroma = p.liveChroma;
        applyTargetPalette(false);
        cachedW = -1f;
        spritesReady = false;
        reloadWallpaper();
        syncAnimator();
        invalidate();
    }

    private void reloadWallpaper() {
        final Context app = getContext().getApplicationContext();
        final int gen = ++wallGeneration;
        wallGradient = ChatWallpaper.currentGradient(app);
        cachedWallGradient = null;
        String id = ChatWallpaper.current(app);
        if (ThemeCatalog.WALL_NONE.equals(id) || wallGradient != null) {
            wallpaper = null;
            return;
        }
        final int w = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        final int h = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
        new Thread(() -> {
            final Bitmap bmp = ChatWallpaper.load(app, w / 2, h / 2);
            post(() -> {
                if (gen != wallGeneration) return;
                wallpaper = bmp;
                wallMatFor = null;
                invalidate();
            });
        }, "wallpaper-load").start();
    }

    private void applyTargetPalette(boolean smooth) {
        int next1, next2, next3;
        if (chatGlassMode && activeChatSeed != null && !activeChatSeed.isEmpty()) {
            int[] pal = paletteForChat(activeChatSeed);
            next1 = pal[0];
            next2 = pal[1];
            next3 = pal[2];
        } else {
            BuddyTheme.Preset p = BuddyTheme.getPreset(getContext());
            next1 = p.accent1;
            next2 = p.accent2;
            next3 = p.accent3;
        }
        if (!smooth || animator == null) {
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
        spritesReady = false;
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
            long elapsed = now - startMs;
            seconds = elapsed / 1000f;
            phase = (elapsed % 14000L) / 14000f;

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

            if (isShown()) postInvalidateOnAnimation();
            if (liveChroma && accentListener != null && !lightMode && (now - lastAccentNotifyMs) >= 240L) {
                lastAccentNotifyMs = now;
                float deg = phase * 360f;
                accentListener.onLiveAccent(
                        BuddyTheme.shiftHue(col1, deg),
                        BuddyTheme.shiftHue(col2, deg));
            }
        });
        animator.start();
    }

    private void stopAnim() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (blendProgress < 1f) {
            blendProgress = 1f;
            col1 = targetCol1;
            col2 = targetCol2;
            col3 = targetCol3;
            spritesReady = false;
        }
        glassBlend = chatGlassMode ? 1f : 0f;
    }

    private void syncAnimator() {
        boolean shouldRun = !externalPaused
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

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        cachedW = -1f;
        wallMatFor = null;
        cachedWallGradient = null;
    }

    // ---- cached paints ----

    private void ensureShaders(float w, float h) {
        // Colours are quantised to their targets, so the gradients are rebuilt only when the
        // palette or the size really changes, not on every frame of a cross-fade.
        int c1 = targetCol1, c2 = targetCol2;
        if (w == cachedW && h == cachedH && c1 == cachedC1 && c2 == cachedC2
                && lightMode == cachedLight && cachedBlobs[0] != null) {
            return;
        }
        cachedW = w;
        cachedH = h;
        cachedC1 = c1;
        cachedC2 = c2;
        cachedLight = lightMode;
        int a = lightMode ? 34 : 54;
        cachedBlobs[0] = new RadialGradient(0f, 0f, 1f,
                new int[]{withAlpha(c1, a), withAlpha(c1, a / 3), withAlpha(c1, 0)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        cachedBlobs[1] = new RadialGradient(0f, 0f, 1f,
                new int[]{withAlpha(c2, a), withAlpha(c2, a / 3), withAlpha(c2, 0)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        float vr = (float) Math.hypot(w, h) * 0.62f;
        int edge = lightMode ? withAlpha(0xFFFFFFFF, 70) : withAlpha(0xFF000000, 120);
        cachedVignette = new RadialGradient(w * 0.5f, h * 0.45f, vr,
                new int[]{0x00000000, 0x00000000, edge},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP);
    }

    /** Renders one glass sphere per palette colour; called only when colours or theme change. */
    private void ensureSprites() {
        if (spritesReady && spriteC1 == targetCol1 && spriteC2 == targetCol2 && spriteC3 == targetCol3
                && spriteLight == lightMode && sprites[0] != null) {
            return;
        }
        spriteC1 = targetCol1;
        spriteC2 = targetCol2;
        spriteC3 = targetCol3;
        spriteLight = lightMode;
        int size = Math.max(96, Math.min(224, (int) (88 * density)));
        int[] chat = {targetCol1, targetCol2, targetCol3};
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < SPRITES; i++) {
            Bitmap bmp = sprites[i];
            if (bmp == null || bmp.getWidth() != size) {
                bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                sprites[i] = bmp;
            } else {
                bmp.eraseColor(0);
            }
            int color = blendRgb(ThinkingView.LUXURY_PALETTE[i], chat[i % 3], 0.42f);
            drawSphere(new Canvas(bmp), p, size, color);
        }
        spritesReady = true;
    }

    private void drawSphere(Canvas c, Paint p, float s, int color) {
        float r = s * 0.47f;
        float cx = s * 0.5f, cy = s * 0.5f;
        int lightC = blendRgb(color, 0xFFFFFFFF, 0.58f);
        int darkC = blendRgb(color, lightMode ? 0xFF8A8A9A : 0xFF05050A, 0.50f);

        // Body: lit from the upper left, darker toward the lower right rim.
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(s * 0.38f, s * 0.33f, s * 0.70f,
                new int[]{withAlpha(lightC, 190), withAlpha(color, 150), withAlpha(darkC, 120), withAlpha(darkC, 50)},
                new float[]{0f, 0.42f, 0.84f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);

        // Glass rim: brighter edge than centre.
        p.setShader(new RadialGradient(cx, cy, r,
                new int[]{0x00FFFFFF, 0x00FFFFFF, withAlpha(lightC, 90)},
                new float[]{0f, 0.80f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);

        // Bounce light at the lower right.
        p.setShader(new RadialGradient(s * 0.64f, s * 0.72f, s * 0.24f,
                new int[]{withAlpha(lightC, 70), withAlpha(lightC, 0)},
                null, Shader.TileMode.CLAMP));
        c.drawCircle(s * 0.64f, s * 0.72f, s * 0.24f, p);

        // Specular highlight at the upper left.
        p.setShader(new RadialGradient(s * 0.34f, s * 0.28f, s * 0.15f,
                new int[]{0xD0FFFFFF, 0x30FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(s * 0.34f, s * 0.28f, s * 0.15f, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, s * 0.010f));
        p.setColor(withAlpha(0xFFFFFFFF, 56));
        c.drawCircle(cx, cy, r - p.getStrokeWidth() * 0.5f, p);
        p.setStyle(Paint.Style.FILL);
    }

    // ---- drawing ----

    @Override
    protected void onDraw(Canvas canvas) {
        int bg = (glassBlend > 0.02f && !lightMode)
                ? blendRgb(baseBg, col1, 0.055f * glassBlend)
                : baseBg;
        canvas.drawColor(bg);

        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        drawWallpaper(canvas, w, h);
        ensureShaders(w, h);

        // Two slow ambient glows give the bubbles something to float in.
        float t = seconds;
        float big = Math.max(w, h) * 0.78f;
        drawBlob(canvas, 0,
                w * (0.22f + 0.10f * (float) Math.sin(t * 0.11f)),
                h * (0.20f + 0.08f * (float) Math.cos(t * 0.09f)), big);
        drawBlob(canvas, 1,
                w * (0.80f + 0.09f * (float) Math.cos(t * 0.10f)),
                h * (0.78f + 0.08f * (float) Math.sin(t * 0.12f)), big * 0.92f);

        drawBubbles(canvas, w, h, t);

        if (cachedVignette != null) {
            vignettePaint.setShader(cachedVignette);
            canvas.drawRect(0f, 0f, w, h, vignettePaint);
        }
    }

    private void drawWallpaper(Canvas canvas, int w, int h) {
        Bitmap bmp = wallpaper;
        if (bmp != null && !bmp.isRecycled()) {
            if (wallMatFor != bmp || wallMatW != w || wallMatH != h) {
                float scale = Math.max(w / (float) bmp.getWidth(), h / (float) bmp.getHeight());
                wallMat.reset();
                wallMat.setScale(scale, scale);
                wallMat.postTranslate((w - bmp.getWidth() * scale) * 0.5f, (h - bmp.getHeight() * scale) * 0.5f);
                wallMatFor = bmp;
                wallMatW = w;
                wallMatH = h;
            }
            bitmapPaint.setAlpha(255);
            canvas.drawBitmap(bmp, wallMat, bitmapPaint);
            // Scrim so chat text stays readable over any picture.
            fillPaint.setShader(null);
            fillPaint.setColor(lightMode ? withAlpha(0xFFFFFFFF, 150) : withAlpha(blendRgb(baseBg, 0xFF000000, 0.5f), 150));
            canvas.drawRect(0f, 0f, w, h, fillPaint);
            return;
        }
        ThemeCatalog.Wallpaper g = wallGradient;
        if (g != null) {
            if (cachedWallGradient == null) {
                cachedWallGradient = new LinearGradient(0f, 0f, w * 0.35f, h,
                        new int[]{g.c1, g.c2, g.c3}, new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP);
            }
            fillPaint.setShader(cachedWallGradient);
            fillPaint.setAlpha(lightMode ? 90 : 215);
            canvas.drawRect(0f, 0f, w, h, fillPaint);
            fillPaint.setShader(null);
            fillPaint.setAlpha(255);
            fillPaint.setColor(lightMode ? withAlpha(0xFFFFFFFF, 60) : withAlpha(0xFF000000, 88));
            canvas.drawRect(0f, 0f, w, h, fillPaint);
        }
    }

    private void drawBlob(Canvas canvas, int idx, float cx, float cy, float r) {
        RadialGradient rg = cachedBlobs[idx];
        if (rg == null) return;
        mat.reset();
        mat.setScale(r, r);
        mat.postTranslate(cx, cy);
        rg.setLocalMatrix(mat);
        blobPaint.setShader(rg);
        canvas.drawCircle(cx, cy, r, blobPaint);
    }

    private void drawBubbles(Canvas canvas, int w, int h, float t) {
        ensureSprites();
        float baseR = Math.min(w, h) * 0.105f;
        float maxAlpha = lightMode ? 0.42f : 0.62f;
        if (wallpaper != null) maxAlpha *= 0.85f;
        for (int k = 0; k < BUBBLES; k++) {
            int i = order[k];
            float z = depth[i];
            float life = t / period[i] + offset[i];
            int cycle = (int) life;
            float f = life - cycle;

            // Fade in over the first part of the cycle, fade out over the last part.
            float in = ThinkingView.smootherStep(f / 0.24f);
            float out = ThinkingView.smootherStep((1f - f) / 0.30f);
            float env = in * out;
            if (env <= 0.004f) continue;

            // A new spot every cycle, so a bubble never reappears where it vanished.
            float x0 = hash01(i * 131 + cycle * 197 + 1);
            float y0 = 0.08f + 0.92f * hash01(i * 173 + cycle * 211 + 2);
            float sway = (float) Math.sin(t * swaySpeed[i] + i * 1.7f);
            float x = x0 * w + sway * baseR * 0.55f * z;
            float y = (y0 - f * 0.20f * z) * h;
            float breathe = 0.96f + 0.04f * (float) Math.sin(t * 0.9f + i);
            float r = baseR * (0.42f + 0.86f * z) * breathe * (0.84f + 0.16f * in);

            Bitmap sprite = sprites[spriteOf[i]];
            if (sprite == null) continue;
            bitmapPaint.setAlpha((int) (255f * env * maxAlpha * (0.38f + 0.62f * z)));
            dst.set(x - r, y - r, x + r, y + r);
            canvas.drawBitmap(sprite, null, dst, bitmapPaint);
        }
        bitmapPaint.setAlpha(255);
    }

    private static int blendRgb(int a, int b, float t) {
        float it = 1f - t;
        int r = (int) (Color.red(a) * it + Color.red(b) * t);
        int g = (int) (Color.green(a) * it + Color.green(b) * t);
        int bl = (int) (Color.blue(a) * it + Color.blue(b) * t);
        return Color.rgb(r, g, bl);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
