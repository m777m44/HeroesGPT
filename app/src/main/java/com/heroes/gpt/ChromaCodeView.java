package com.heroes.gpt;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.view.animation.LinearInterpolator;

/**
 * HEROESGPT v17.0.0 — Hardware-Accelerated 60fps Animated Color-Shifting Code View
 * with "M"-style Fragment Shatter / Drift / Reassemble transition choreography.
 * <p>
 * Architecture:
 * <ul>
 *   <li>Live color-cycling renders via a mathematically seamless closed-loop diagonal
 *       {@link LinearGradient} shader translated each vsync using a reused {@link Matrix}
 *       (zero per-frame heap allocations, zero Spannable GC churn).</li>
 *   <li>Uses the exact luxury palette from {@link ThinkingView#LUXURY_PALETTE}
 *       (neon cyan, velvet purple, champagne gold, coral terracotta, pearl ivory, rose quartz).</li>
 *   <li>During Parchment Scroll open/close transitions, slices a capped offscreen snapshot
 *       into 24 deterministic interlocking shards with radial curved drift, rotation,
 *       staggered quintic {@link ThinkingView#smootherStep}, radiant chroma shard edges,
 *       and luminous floating dust motes matching the "M" monogram animation.</li>
 *   <li>Lifecycle-safe: the animation loop automatically pauses when hidden, detached,
 *       folded, or in the background so idle power and UiAutomator stability stay spotless.</li>
 * </ul>
 */
public class ChromaCodeView extends View {

    /** Closed-loop luxury palette (first == last for mathematically seamless TileMode.REPEAT). */
    private static final int[] CODE_PALETTE = {
            0xFF67E8F9, // Crystal Neon Cyan
            0xFF818CF8, // Royal Periwinkle
            0xFFC084FC, // Velvet Neon Purple
            0xFFFB7185, // Rose Quartz
            0xFFD77757, // Signature Coral Terracotta
            0xFFF2B880, // Champagne Gold
            0xFFF7EFE6, // Pearl Ivory
            0xFF67E8F9  // Loop back seamlessly to Neon Cyan
    };

    private static final float[] CODE_STOPS = {
            0.00f, 0.14f, 0.29f, 0.43f, 0.58f, 0.72f, 0.86f, 1.00f
    };

    private static final int SHARD_COLS = 6;
    private static final int SHARD_ROWS = 4;
    private static final int MAX_RENDER_LINES = 110;
    private static final int MAX_LINE_CHARS = 240;
    private static final int MAX_SNAP_W = 1120;
    private static final int MAX_SNAP_H = 1040;

    private static final class TileShard {
        final int col, row;
        final float dx, dy;      // drift vector in dp
        final float rotDeg;      // peak rotation angle
        final float delay;       // stagger offset 0..0.24
        final float minScale;
        final float swirlSign;

        TileShard(int col, int row, float dx, float dy, float rotDeg,
                  float delay, float minScale, float swirlSign) {
            this.col = col;
            this.row = row;
            this.dx = dx;
            this.dy = dy;
            this.rotDeg = rotDeg;
            this.delay = delay;
            this.minScale = minScale;
            this.swirlSign = swirlSign;
        }
    }

    private static final class DustMote {
        final float nx, ny;   // normalized origin 0..1
        final float dx, dy;   // drift vector in dp
        final float rDp;
        final float phase;

        DustMote(float nx, float ny, float dx, float dy, float rDp, float phase) {
            this.nx = nx;
            this.ny = ny;
            this.dx = dx;
            this.dy = dy;
            this.rDp = rDp;
            this.phase = phase;
        }
    }

    private final TileShard[] shards = new TileShard[SHARD_COLS * SHARD_ROWS];
    private final DustMote[] motes = new DustMote[16];

    private final Paint codePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint keywordPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tagPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint commentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gutterTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gutterBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gutterLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stripePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shardBmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shardEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint motePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Matrix shaderMatrix = new Matrix();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final RectF sheenRect = new RectF();

    private LinearGradient chromaShader;
    private float shaderSpanX;
    private float shaderSpanY;
    private float density;
    private float lineHeight;
    private float textBaselineOffset;
    private float gutterWidth;
    private float padTop, padBottom, padRight, codeStartX;

    private String[] lines = new String[0];
    private boolean[] isCommentLine = new boolean[0];
    private byte[] lineSyntaxKind = new byte[0]; // 0=normal, 1=declaration/keyword, 2=markup/directive/import
    private String[] lineNumLabels = new String[0];
    private final Matrix shaderMatrixAlt = new Matrix();
    private LinearGradient tagShader;
    private int contentWidthPx = 0;
    private int contentHeightPx = 0;
    private boolean truncated = false;
    private int totalOriginalLines = 0;

    private boolean chromaEnabled = true;
    private boolean active = true;
    private boolean lightMode = false;
    private int staticTextColor = 0xFFF3EFE8;
    private int accentColor = 0xFFD77757;

    // Animation state (all updated smoothly at vsync rate)
    private ValueAnimator colorAnimator;
    private long colorStartMs;
    private float colorPhase = 0f;     // 0..1 continuous silky wave (~4.6s seamless loop)
    private float shatterAmount = 0f;  // 0 = crisp assembled code, 1 = peak shattered constellation
    private float revealAlpha = 1f;    // 0 = invisible, 1 = fully opaque
    private float lockGlow = 0f;       // 0..1 radiant sweep as shards lock back into place

    // Temporary hardware-friendly snapshot used strictly during open/close shatter transitions
    private Bitmap snapshot;
    private int snapW, snapH;

    public ChromaCodeView(Context c) {
        this(c, null);
    }

    private float textScale = 1f;
    private float baseTextPx;
    private float baseGutterPx;
    private android.view.ScaleGestureDetector pinchDetector;

    public ChromaCodeView(Context c, AttributeSet a) {
        super(c, a);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        density = getResources().getDisplayMetrics().density;
        pinchDetector = new android.view.ScaleGestureDetector(c,
                new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override public boolean onScale(android.view.ScaleGestureDetector d) {
                        setTextScale(Math.max(0.7f, Math.min(2.4f, textScale * d.getScaleFactor())));
                        return true;
                    }
                });

        buildShardsAndMotes();

        android.graphics.Typeface mono = BuddyTheme.mono(c);
        baseTextPx = 10.9f * density;
        baseGutterPx = 9.2f * density;
        float textPx = baseTextPx * textScale;
        codePaint.setTypeface(mono);
        codePaint.setTextSize(textPx);
        codePaint.setSubpixelText(true);

        keywordPaint.setTypeface(android.graphics.Typeface.create(mono, android.graphics.Typeface.BOLD));
        keywordPaint.setTextSize(textPx);
        keywordPaint.setSubpixelText(true);

        tagPaint.setTypeface(mono);
        tagPaint.setTextSize(textPx);
        tagPaint.setSubpixelText(true);

        commentPaint.setTypeface(mono);
        commentPaint.setTextSize(textPx);
        commentPaint.setTextSkewX(-0.18f);
        commentPaint.setSubpixelText(true);

        gutterTextPaint.setTypeface(mono);
        gutterTextPaint.setTextSize(baseGutterPx * textScale);
        gutterTextPaint.setTextAlign(Paint.Align.RIGHT);
        gutterTextPaint.setSubpixelText(true);

        Paint.FontMetrics fm = codePaint.getFontMetrics();
        float glyphH = fm.descent - fm.ascent;
        lineHeight = glyphH + 4.2f * density;
        textBaselineOffset = -fm.ascent + 2.1f * density;

        padTop = 10f * density;
        padBottom = 11f * density;
        padRight = 14f * density;

        gutterBgPaint.setStyle(Paint.Style.FILL);
        gutterLinePaint.setStyle(Paint.Style.STROKE);
        gutterLinePaint.setStrokeWidth(Math.max(1f, 0.8f * density));
        stripePaint.setStyle(Paint.Style.FILL);
        shardEdgePaint.setStyle(Paint.Style.STROKE);
        shardEdgePaint.setStrokeWidth(0.95f * density);
        motePaint.setStyle(Paint.Style.FILL);
        sheenPaint.setStyle(Paint.Style.FILL);

        // Seamless diagonal wave span (~340dp along X, ~145dp along Y -> tilted ~23 deg)
        shaderSpanX = 340f * density;
        shaderSpanY = 145f * density;
        rebuildShader();
        refreshTheme();
    }

    private void buildShardsAndMotes() {
        int idx = 0;
        float midC = (SHARD_COLS - 1) * 0.5f;
        float midR = (SHARD_ROWS - 1) * 0.5f;
        for (int r = 0; r < SHARD_ROWS; r++) {
            for (int c = 0; c < SHARD_COLS; c++) {
                // Deterministic pseudo-random jitter so every shatter looks sculpted & organic
                int hash = ((r * 31 + c * 17) ^ 0x5A) & 0xFF;
                float jx = ((hash % 11) - 5) * 1.9f;
                float jy = (((hash / 11) % 11) - 5) * 1.7f;
                float nx = (c - midC) / Math.max(1f, midC);
                float ny = (r - midR) / Math.max(1f, midR);
                float dx = nx * 24f + jx;
                float dy = ny * 18f + jy;
                float rot = ((nx * 14f) + ((hash % 9) - 4) * 2.2f);
                // Wave radiates outward from upper-center just like an unrolling enchanted scroll
                float dist = (float) Math.hypot(nx * 0.7f, (r / (float) SHARD_ROWS));
                float delay = Math.min(0.24f, dist * 0.14f);
                float minScale = 0.74f + (hash % 5) * 0.03f;
                float swirl = ((r + c) % 2 == 0) ? 1f : -1f;
                shards[idx++] = new TileShard(c, r, dx, dy, rot, delay, minScale, swirl);
            }
        }
        for (int i = 0; i < motes.length; i++) {
            int h = ((i * 53 + 19) ^ 0x3C) & 0xFF;
            float nx = 0.08f + 0.84f * ((h % 19) / 18f);
            float ny = 0.10f + 0.80f * (((h * 7) % 17) / 16f);
            float dx = (nx - 0.5f) * 34f + ((i % 3) - 1) * 6f;
            float dy = (ny - 0.5f) * 26f - 6f;
            float rDp = 1.15f + (i % 4) * 0.42f;
            motes[i] = new DustMote(nx, ny, dx, dy, rDp, (i * 0.09f) % 1f);
        }
    }

    private void rebuildShader() {
        int[] pal;
        if (lightMode) {
            pal = new int[]{
                    0xFF0284C7, // Deep Cyan
                    0xFF4F46E5, // Royal Indigo
                    0xFF9333EA, // Rich Violet
                    0xFFE11D48, // Crimson Rose
                    0xFFC25E3C, // Warm Terracotta
                    0xFFB45309, // Burnished Gold
                    0xFF1F2937, // Slate Ink
                    0xFF0284C7
            };
        } else {
            pal = CODE_PALETTE;
        }
        chromaShader = new LinearGradient(
                0f, 0f, shaderSpanX, shaderSpanY,
                pal, CODE_STOPS, Shader.TileMode.REPEAT);
        int[] warmPal = lightMode
                ? new int[]{0xFF9333EA, 0xFFE11D48, 0xFFB45309, 0xFF0284C7, 0xFF4F46E5, 0xFFC25E3C, 0xFF0F766E, 0xFF9333EA}
                : new int[]{0xFFF2B880, 0xFFD77757, 0xFFFB7185, 0xFFC084FC, 0xFF67E8F9, 0xFF34D399, 0xFFF7EFE6, 0xFFF2B880};
        tagShader = new LinearGradient(
                0f, 0f, shaderSpanX, shaderSpanY,
                warmPal, CODE_STOPS, Shader.TileMode.REPEAT);
        codePaint.setShader(chromaEnabled ? chromaShader : null);
        keywordPaint.setShader(chromaEnabled ? chromaShader : null);
        tagPaint.setShader(chromaEnabled ? tagShader : null);
    }

    public void refreshTheme() {
        Context c = getContext();
        lightMode = BuddyTheme.isLight(c);
        accentColor = BuddyTheme.accent(c);
        staticTextColor = lightMode ? 0xFF1A1A22 : 0xFFF2ECE4;
        gutterBgPaint.setColor(lightMode ? 0x10000000 : 0x26D77757);
        gutterLinePaint.setColor(BuddyTheme.withAlpha(accentColor, lightMode ? 48 : 68));
        gutterTextPaint.setColor(lightMode ? 0x80333344 : 0x7AD9C7B8);
        stripePaint.setColor(lightMode ? 0x07000000 : 0x09FFFFFF);
        commentPaint.setColor(lightMode ? 0x9A4B5563 : 0x9CA7B4C9);
        rebuildShader();
        invalidate();
    }

    public void setCode(String rawCode) {
        setCode(rawCode, MAX_RENDER_LINES);
    }

    public void setCode(String rawCode, int maxLines) {
        String safe = rawCode == null ? "" : rawCode.replace("\r\n", "\n").replace("\r", "\n");
        String[] split = safe.split("\n", -1);
        totalOriginalLines = split.length;
        int cap = Math.max(1, maxLines);
        truncated = split.length > cap;
        int count = truncated ? cap : split.length;

        lines = new String[count];
        isCommentLine = new boolean[count];
        lineSyntaxKind = new byte[count];
        lineNumLabels = new String[count];

        int digits = Math.max(2, String.valueOf(count).length());
        gutterWidth = (digits * 6.8f + 16f) * density;
        codeStartX = gutterWidth + 10f * density;

        float maxTextW = 0f;
        boolean inBlockComment = false;
        for (int i = 0; i < count; i++) {
            String ln = split[i].replace("\t", "    ");
            if (ln.length() > MAX_LINE_CHARS) {
                ln = ln.substring(0, MAX_LINE_CHARS) + "…";
            }
            lines[i] = ln;
            lineNumLabels[i] = String.valueOf(i + 1);

            String trim = ln.trim();
            boolean comment = inBlockComment
                    || trim.startsWith("//")
                    || trim.startsWith("#")
                    || trim.startsWith("<!--")
                    || trim.startsWith("/*")
                    || (trim.startsWith("*") && !trim.startsWith("*/"));
            if (trim.contains("/*") && !trim.contains("*/")) inBlockComment = true;
            if (trim.contains("*/")) {
                comment = true;
                inBlockComment = false;
            }
            if (trim.contains("<!--") && !trim.contains("-->")) inBlockComment = true;
            if (trim.contains("-->")) {
                comment = true;
                inBlockComment = false;
            }
            isCommentLine[i] = comment;
            if (!comment) {
                String lo = trim.toLowerCase(java.util.Locale.ROOT);
                if (lo.startsWith("function ") || lo.startsWith("async function") || lo.startsWith("class ")
                        || lo.startsWith("public ") || lo.startsWith("private ") || lo.startsWith("protected ")
                        || lo.startsWith("def ") || lo.startsWith("const ") || lo.startsWith("export ")
                        || lo.startsWith("interface ") || lo.startsWith("struct ") || lo.startsWith("fn ")
                        || lo.startsWith("fun ") || lo.startsWith("return ")) {
                    lineSyntaxKind[i] = 1;
                } else if (lo.startsWith("<") || lo.startsWith("import ") || lo.startsWith("package ")
                        || lo.startsWith("from ") || lo.startsWith("@") || lo.startsWith("#include")
                        || lo.startsWith("<!doctype")) {
                    lineSyntaxKind[i] = 2;
                } else {
                    lineSyntaxKind[i] = 0;
                }
            }

            float w = (lineSyntaxKind[i] == 1 ? keywordPaint : codePaint).measureText(ln);
            if (w > maxTextW) maxTextW = w;
        }

        contentWidthPx = (int) Math.ceil(codeStartX + maxTextW + padRight);
        contentHeightPx = (int) Math.ceil(padTop + count * lineHeight + padBottom);
        releaseSnapshot();
        requestLayout();
        invalidate();
    }

    public boolean isTruncated() {
        return truncated;
    }

    public int getRemainingLines() {
        return Math.max(0, totalOriginalLines - lines.length);
    }

    /** v54: pinch-to-zoom scale for the code text (Buddy terminal parity). */
    public void setTextScale(float scale) {
        float ns = Math.max(0.7f, Math.min(2.4f, scale));
        if (Math.abs(ns - textScale) < 0.004f) return;
        textScale = ns;
        float textPx = baseTextPx * textScale;
        codePaint.setTextSize(textPx);
        keywordPaint.setTextSize(textPx);
        tagPaint.setTextSize(textPx);
        commentPaint.setTextSize(textPx);
        gutterTextPaint.setTextSize(baseGutterPx * textScale);
        Paint.FontMetrics fm = codePaint.getFontMetrics();
        float glyphH = fm.descent - fm.ascent;
        lineHeight = glyphH + 4.2f * density;
        textBaselineOffset = -fm.ascent + 2.1f * density;
        requestLayout();
        invalidate();
    }

    public float getTextScale() {
        return textScale;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        try {
            if (event.getPointerCount() >= 2) {
                pinchDetector.onTouchEvent(event);
                return true;
            }
        } catch (Throwable ignored) { }
        return super.onTouchEvent(event);
    }

    public int getEstimatedHeightPx() {
        return Math.max((int) (36f * density), contentHeightPx);
    }

    public void setChromaEnabled(boolean enabled) {
        if (this.chromaEnabled == enabled) return;
        this.chromaEnabled = enabled;
        codePaint.setShader(enabled ? chromaShader : null);
        codePaint.setColor(staticTextColor);
        updateAnimatorState();
        invalidate();
    }

    public boolean isChromaEnabled() {
        return chromaEnabled;
    }

    public void setActive(boolean active) {
        this.active = active;
        updateAnimatorState();
    }

    /**
     * Updates the "M"-style shatter/reassemble transition state driven by {@link ParchmentCodePanel}.
     *
     * @param shatter     0 = crisp pixel-locked code, 1 = fully shattered & drifted constellation
     * @param revealAlpha 0 = transparent, 1 = opaque
     * @param lockGlow    0..1 luminous sweep as fragments snap into place
     */
    public void setTransitionState(float shatter, float revealAlpha, float lockGlow) {
        this.shatterAmount = Math.max(0f, Math.min(1f, shatter));
        this.revealAlpha = Math.max(0f, Math.min(1f, revealAlpha));
        this.lockGlow = Math.max(0f, Math.min(1f, lockGlow));
        if (this.shatterAmount > 0.008f && snapshot == null) {
            captureSnapshotIfReady();
        } else if (this.shatterAmount <= 0.008f && snapshot != null) {
            releaseSnapshot();
        }
        postInvalidateOnAnimation();
    }

    /** Explicitly captures a snapshot before beginning a fold/close shatter sequence. */
    public void prepareShatterSnapshot() {
        captureSnapshotIfReady();
    }

    public void releaseSnapshot() {
        if (snapshot != null) {
            if (!snapshot.isRecycled()) snapshot.recycle();
            snapshot = null;
        }
        snapW = 0;
        snapH = 0;
    }

    private void captureSnapshotIfReady() {
        int w = getWidth() > 0 ? getWidth() : contentWidthPx;
        int h = getHeight() > 0 ? getHeight() : contentHeightPx;
        if (w <= 4 || h <= 4) return;
        int cw = Math.min(w, MAX_SNAP_W);
        int ch = Math.min(h, MAX_SNAP_H);
        try {
            releaseSnapshot();
            Bitmap bmp = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            drawLiveCode(c, cw, ch, 255);
            snapshot = bmp;
            snapW = cw;
            snapH = ch;
        } catch (Throwable ignored) {
            releaseSnapshot();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int minW = MeasureSpec.getSize(widthMeasureSpec);
        int wMode = MeasureSpec.getMode(widthMeasureSpec);
        int w;
        if (wMode == MeasureSpec.EXACTLY) {
            w = minW;
        } else {
            w = Math.max(minW, Math.max((int) (240f * density), contentWidthPx));
        }
        int h = Math.max((int) (36f * density), contentHeightPx);
        setMeasuredDimension(w, resolveSize(h, heightMeasureSpec));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateAnimatorState();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimator();
        releaseSnapshot();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateAnimatorState();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateAnimatorState();
    }

    private void updateAnimatorState() {
        boolean shouldRun = active && chromaEnabled
                && isAttachedToWindow()
                && getWindowVisibility() == VISIBLE
                && getVisibility() == VISIBLE;
        if (shouldRun) startAnimator();
        else stopAnimator();
    }

    private void startAnimator() {
        if (colorAnimator != null && colorAnimator.isRunning()) return;
        colorStartMs = AnimationUtils.currentAnimationTimeMillis();
        colorAnimator = ValueAnimator.ofFloat(0f, 1f);
        colorAnimator.setDuration(4200L);
        colorAnimator.setRepeatCount(ValueAnimator.INFINITE);
        colorAnimator.setRepeatMode(ValueAnimator.RESTART);
        colorAnimator.setInterpolator(new LinearInterpolator());
        colorAnimator.addUpdateListener(a -> {
            long elapsed = AnimationUtils.currentAnimationTimeMillis() - colorStartMs;
            // Smooth 4.2s seamless diagonal wave matching ThinkingView energy
            colorPhase = (elapsed % 4200L) / 4200f;
            if (isShown()) {
                postInvalidateOnAnimation();
            }
        });
        colorAnimator.start();
    }

    private void stopAnimator() {
        if (colorAnimator != null) {
            colorAnimator.cancel();
            colorAnimator = null;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || revealAlpha <= 0.005f) return;

        int masterAlpha = Math.max(0, Math.min(255, (int) (revealAlpha * 255f)));

        if (shatterAmount > 0.008f && snapshot != null && !snapshot.isRecycled()) {
            drawShatteredFragments(canvas, w, h, masterAlpha);
        } else {
            drawLiveCode(canvas, w, h, masterAlpha);
        }

        // Subtle luminous lock-in sweep across the scroll right as fragments lock into place
        if (lockGlow > 0.01f) {
            int sweepCol = ThinkingView.samplePalette(colorPhase);
            float sweepH = Math.max(22f * density, h * 0.24f);
            float centerY = (1f - lockGlow) * (h + sweepH) - sweepH * 0.5f;
            sheenPaint.setShader(new LinearGradient(
                    0f, centerY - sweepH * 0.5f, 0f, centerY + sweepH * 0.5f,
                    new int[]{Color.TRANSPARENT,
                            BuddyTheme.withAlpha(sweepCol, (int) (lockGlow * 72)),
                            Color.TRANSPARENT},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            sheenRect.set(0f, Math.max(0f, centerY - sweepH * 0.5f), w, Math.min(h, centerY + sweepH * 0.5f));
            canvas.drawRect(sheenRect, sheenPaint);
            sheenPaint.setShader(null);
        }
    }

    private void drawLiveCode(Canvas canvas, int w, int h, int alpha) {
        // Left line-number parchment gutter
        gutterBgPaint.setAlpha((int) ((lightMode ? 14 : 26) * (alpha / 255f)));
        canvas.drawRect(0f, 0f, gutterWidth, h, gutterBgPaint);
        gutterLinePaint.setAlpha((int) ((lightMode ? 48 : 76) * (alpha / 255f)));
        canvas.drawLine(gutterWidth, 0f, gutterWidth, h, gutterLinePaint);

        if (chromaEnabled && chromaShader != null) {
            // Translate along exact gradient vector so TileMode.REPEAT wraps seamlessly!
            float tx = -colorPhase * shaderSpanX;
            float ty = -colorPhase * shaderSpanY;
            shaderMatrix.setTranslate(tx, ty);
            chromaShader.setLocalMatrix(shaderMatrix);
            codePaint.setShader(chromaShader);
            codePaint.setAlpha(alpha);

            keywordPaint.setShader(chromaShader);
            keywordPaint.setAlpha(alpha);

            if (tagShader != null) {
                float altPhase = ThinkingView.wrap01(colorPhase + 0.34f);
                shaderMatrixAlt.setTranslate(-altPhase * shaderSpanX, -altPhase * shaderSpanY);
                tagShader.setLocalMatrix(shaderMatrixAlt);
                tagPaint.setShader(tagShader);
                tagPaint.setAlpha(alpha);
            }
        } else {
            codePaint.setShader(null);
            codePaint.setColor(BuddyTheme.withAlpha(staticTextColor, alpha));
            keywordPaint.setShader(null);
            keywordPaint.setColor(BuddyTheme.withAlpha(accentColor, alpha));
            tagPaint.setShader(null);
            tagPaint.setColor(BuddyTheme.withAlpha(lightMode ? 0xFF4F46E5 : 0xFF67E8F9, alpha));
        }

        commentPaint.setAlpha((int) (alpha * 0.62f));
        gutterTextPaint.setAlpha((int) (alpha * 0.55f));
        stripePaint.setAlpha((int) ((lightMode ? 10 : 12) * (alpha / 255f)));

        // Clip bounds optimization: draw only visible lines!
        Rect clip = canvas.getClipBounds();
        int firstLine = Math.max(0, (int) Math.floor((clip.top - padTop) / lineHeight) - 1);
        int lastLine = Math.min(lines.length - 1, (int) Math.ceil((clip.bottom - padTop) / lineHeight) + 1);

        float gutterNumX = gutterWidth - 6.5f * density;
        for (int i = firstLine; i <= lastLine; i++) {
            float topY = padTop + i * lineHeight;
            if ((i & 1) == 1) {
                canvas.drawRect(gutterWidth, topY, w, topY + lineHeight, stripePaint);
            }
            float baseY = topY + textBaselineOffset;
            canvas.drawText(lineNumLabels[i], gutterNumX, baseY, gutterTextPaint);
            String ln = lines[i];
            if (!ln.isEmpty()) {
                Paint p = isCommentLine[i]
                        ? commentPaint
                        : (i < lineSyntaxKind.length && lineSyntaxKind[i] == 1
                                ? keywordPaint
                                : (i < lineSyntaxKind.length && lineSyntaxKind[i] == 2 ? tagPaint : codePaint));
                canvas.drawText(ln, codeStartX, baseY, p);
            }
        }
    }

    private void drawShatteredFragments(Canvas canvas, int w, int h, int masterAlpha) {
        if (snapW <= 0 || snapH <= 0) return;
        float tileW = snapW / (float) SHARD_COLS;
        float tileH = snapH / (float) SHARD_ROWS;
        float masterFade = masterAlpha / 255f;

        // Luminous floating dust motes matching ThinkingView's aesthetic
        for (int i = 0; i < motes.length; i++) {
            DustMote m = motes[i];
            float st = staggered(shatterAmount, m.phase * 0.22f);
            if (st <= 0.04f) continue;
            float mx = m.nx * snapW + m.dx * density * st;
            float my = m.ny * snapH + m.dy * density * st;
            float mAlpha = (float) Math.sin(Math.min(1f, st) * Math.PI) * masterFade * 0.90f;
            int col = ThinkingView.samplePalette(ThinkingView.wrap01(colorPhase + i * 0.11f));
            motePaint.setColor(BuddyTheme.withAlpha(col, Math.max(0, Math.min(255, (int) (mAlpha * 235)))));
            canvas.drawCircle(mx, my, m.rDp * density * (0.65f + 0.45f * mAlpha), motePaint);
        }

        // Draw 24 interlocking beveled code shards with curved silk drift & glowing edges
        for (int i = 0; i < shards.length; i++) {
            TileShard s = shards[i];
            float st = staggered(shatterAmount, s.delay);
            int l = Math.round(s.col * tileW);
            int t = Math.round(s.row * tileH);
            int r = (s.col == SHARD_COLS - 1) ? snapW : Math.round((s.col + 1) * tileW);
            int b = (s.row == SHARD_ROWS - 1) ? snapH : Math.round((s.row + 1) * tileH);
            if (r <= l || b <= t) continue;

            srcRect.set(l, t, r, b);
            dstRect.set(l, t, r, b);

            float cx = (l + r) * 0.5f;
            float cy = (t + b) * 0.5f;

            float sAlpha = (1f - 0.55f * st) * masterFade;
            int aInt = Math.max(0, Math.min(255, (int) (sAlpha * 255f)));
            if (aInt <= 2) continue;
            shardBmpPaint.setAlpha(aInt);

            float edgeGlow = (float) Math.sin(Math.min(1f, st) * Math.PI) * masterFade;
            int edgeCol = ThinkingView.samplePalette(ThinkingView.wrap01(colorPhase + (s.col * 0.09f + s.row * 0.12f)));
            shardEdgePaint.setColor(BuddyTheme.withAlpha(edgeCol, Math.max(0, Math.min(255, (int) (edgeGlow * 175)))));

            if (st < 0.002f) {
                canvas.drawBitmap(snapshot, srcRect, dstRect, shardBmpPaint);
            } else {
                float swirl = (float) Math.sin(st * Math.PI) * 5.5f * density * s.swirlSign;
                float tx = s.dx * density * st - (s.dy * 0.14f) * swirl;
                float ty = s.dy * density * st + (s.dx * 0.14f) * swirl;
                float rot = s.rotDeg * st;
                float sc = 1f - (1f - s.minScale) * st;

                canvas.save();
                canvas.translate(tx, ty);
                canvas.rotate(rot, cx, cy);
                canvas.scale(sc, sc, cx, cy);
                canvas.drawBitmap(snapshot, srcRect, dstRect, shardBmpPaint);
                if (edgeGlow > 0.05f) {
                    canvas.drawRect(dstRect, shardEdgePaint);
                }
                canvas.restore();
            }
        }
    }

    private static float staggered(float p, float delay) {
        float denom = Math.max(0.15f, 1f - delay);
        float norm = (p - delay * 0.65f) / denom;
        return ThinkingView.smootherStep(Math.max(0f, Math.min(1f, norm)));
    }
}
