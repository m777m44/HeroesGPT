package com.heroes.gpt;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/**
 * v52.1.0: live glass progress dashboard for HEROES AGENTS pipelines.
 * One row per stage: animated gradient bar, live percentage, shimmer sweep, done check.
 * Everything is drawn on Canvas with a single animation loop for a very smooth feel.
 */
public final class ProgressDashboardView extends View {

    private static final int[] PALETTE = {
            0xFF9D4EDD, 0xFF7B2CBF, 0xFFC77DFF, 0xFF5A8DEE, 0xFF2EC4B6, 0xFFF4A261
    };
    private static final long FRAME_MS = 16L;

    private String[] names = new String[0];
    private final float[] progress = new float[8];
    private final float[] target = new float[8];
    private final float[] drawn = new float[8];
    private int activeStage = -1;
    private String detail = "";
    private boolean done = false;
    private long phase = 0L;
    private boolean animating = false;
    private final long startedAt = System.currentTimeMillis();

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable frame = new Runnable() {
        @Override public void run() {
            if (!animating) return;
            phase += FRAME_MS;
            easeTowardTargets();
            invalidate();
            ui.postDelayed(this, FRAME_MS);
        }
    };

    public ProgressDashboardView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void setStages(String[] stageNames) {
        names = stageNames == null ? new String[0] : stageNames;
        int n = Math.min(names.length, progress.length);
        for (int i = 0; i < progress.length; i++) {
            target[i] = 0f;
            drawn[i] = 0f;
            progress[i] = 0f;
        }
        activeStage = -1;
        done = false;
        requestLayout();
        startAnim();
    }

    /** Marks everything before {@code idx} done and starts a lively active bar at {@code idx}. */
    public void setActiveStage(int idx, String stageDetail) {
        if (idx < 0 || idx >= names.length) return;
        activeStage = idx;
        detail = stageDetail == null ? "" : stageDetail;
        for (int i = 0; i < idx && i < target.length; i++) target[i] = 1f;
        if (idx < target.length) target[idx] = Math.max(target[idx], 0.04f);
        startAnim();
    }

    /** Live fraction for a stage (e.g. verification rounds). */
    public void setStageFraction(int idx, float fraction) {
        if (idx < 0 || idx >= names.length) return;
        if (activeStage < 0) activeStage = idx;
        target[idx] = Math.max(target[idx], Math.min(0.97f, Math.max(0f, fraction)));
        startAnim();
    }

    public void completeAll() {
        done = true;
        detail = "";
        for (int i = 0; i < names.length && i < target.length; i++) target[i] = 1f;
        startAnim();
    }

    private void easeTowardTargets() {
        for (int i = 0; i < target.length; i++) {
            float t = target[i];
            float d = drawn[i];
            if (activeStage == i && !done && t < 0.92f && t > 0.03f) {
                // the active bar keeps crawling so it always feels alive
                t = Math.min(0.92f, t + 0.0009f);
                target[i] = t;
            }
            drawn[i] = d + (t - d) * 0.14f;
        }
    }

    private void startAnim() {
        if (animating) return;
        animating = true;
        ui.post(frame);
    }

    private void stopAnim() {
        animating = false;
        ui.removeCallbacks(frame);
    }

    private int stageColor(int i) {
        return PALETTE[i % PALETTE.length];
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override protected void onDetachedFromWindow() {
        stopAnim();
        super.onDetachedFromWindow();
    }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = (int) (dp(40) + names.length * dp(42) + dp(14));
        setMeasuredDimension(w, h);
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth();
        int dp1 = (int) dp(1);
        float pad = dp(12);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xD80E1019);
        canvas.drawRoundRect(0, 0, w, getHeight(), dp(18), dp(18), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp1);
        paint.setColor(0x669D4EDD);
        canvas.drawRoundRect(dp1, dp1, w - dp1, getHeight() - dp1, dp(17), dp(17), paint);

        float y = pad;
        float overall = 0f;
        for (int i = 0; i < names.length && i < drawn.length; i++) overall += Math.min(1f, drawn[i]);
        int pct = names.length == 0 ? 0 : Math.round(overall * 100f / names.length);

        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(dp(12.5f));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        int rainbow = blend(0xFFB388FF, 0xFFE0B0FF, 0.5f + 0.5f * (float) Math.sin(phase / 620.0));
        paint.setColor(rainbow);
        canvas.drawText("⚡ لوحة تقدم الوكلاء · HEROES AGENTS", pad, y + dp(11), paint);

        String pctTxt = done ? "✓ 100%" : pct + "%";
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setTextSize(dp(13.5f));
        paint.setColor(done ? 0xFF4CE0D2 : 0xFFE0B0FF);
        canvas.drawText(pctTxt, w - pad, y + dp(12), paint);
        paint.setTextAlign(Paint.Align.LEFT);

        float barW = w - pad * 2;
        y += dp(22);

        for (int i = 0; i < names.length && i < drawn.length; i++) {
            float p = Math.min(1f, drawn[i]);
            boolean finished = p >= 0.995f;
            boolean isActive = i == activeStage && !finished && !done;

            paint.setStyle(Paint.Style.FILL);
            paint.setTextSize(dp(10.8f));
            paint.setTypeface(Typeface.create(Typeface.DEFAULT,
                    isActive ? Typeface.BOLD : Typeface.NORMAL));
            paint.setColor(finished ? 0xFFC2C2D4 : isActive ? 0xFFFFFFFF : 0xFFD4D4E4);
            String label = (finished ? "✓ " : isActive ? "▸ " : "  ") + names[i];
            if (label.length() > 44) label = label.substring(0, 44) + "…";
            canvas.drawText(label, pad, y + dp(9), paint);

            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setTextSize(dp(10.2f));
            paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            paint.setColor(finished ? 0xFF4CE0D2 : isActive ? stageColor(i) : 0xFFA4A4BA);
            canvas.drawText(Math.round(p * 100) + "%", w - pad, y + dp(9), paint);
            paint.setTextAlign(Paint.Align.LEFT);

            float by = y + dp(14);
            float bh = dp(5.5f);
            rect.set(pad, by, pad + barW, by + bh);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x22FFFFFF);
            canvas.drawRoundRect(rect, bh / 2, bh / 2, paint);

            if (p > 0.01f) {
                float bw = barW * p;
                if (isActive) {
                    float shift = (phase % 1400L) / 1400f;
                    barPaint.setShader(new LinearGradient(pad - dp(40) + shift * dp(80), 0,
                            pad + bw, 0,
                            new int[]{stageColor(i), blend(stageColor(i), 0xFFFFFFFF, 0.45f), stageColor(i)},
                            new float[]{0.1f, 0.5f, 0.9f}, Shader.TileMode.CLAMP));
                } else {
                    barPaint.setShader(new LinearGradient(pad, 0, pad + bw, 0,
                            blend(stageColor(i), 0xFF000000, 0.25f), stageColor(i), Shader.TileMode.CLAMP));
                }
                rect.set(pad, by, pad + bw, by + bh);
                canvas.drawRoundRect(rect, bh / 2, bh / 2, barPaint);
                barPaint.setShader(null);
                if (isActive) {
                    float glowX = pad + bw - dp(2);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0x66FFFFFF);
                    canvas.drawCircle(glowX, by + bh / 2, dp(3) + dp(1.2f)
                            * (float) Math.sin(phase / 220.0), paint);
                }
            }
            y += dp(42);
        }
    }

    private static int blend(int a, int b, float t) {
        int r = Math.round(android.graphics.Color.red(a) * (1 - t) + android.graphics.Color.red(b) * t);
        int g = Math.round(android.graphics.Color.green(a) * (1 - t) + android.graphics.Color.green(b) * t);
        int bl = Math.round(android.graphics.Color.blue(a) * (1 - t) + android.graphics.Color.blue(b) * t);
        return android.graphics.Color.argb(255, r, g, bl);
    }

    /** True while any bar is still moving — callers can keep the panel visible. */
    public boolean isBusy() {
        return animating;
    }

    /** Current stage labels, for callers that re-render the pipeline. */
    public String[] stageNames() {
        return names;
    }

    @SuppressWarnings("unused")
    private String fmt(float v) {
        return String.format(Locale.US, "%.0f%%", v * 100);
    }

    @SuppressWarnings("unused")
    private long elapsedMs() {
        return System.currentTimeMillis() - startedAt;
    }
}
