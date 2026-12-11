package com.heroes.gpt;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/**
 * "The file is being written right now" pane: shows the tail of a growing source file with
 * line numbers, revealing new characters smoothly (typewriter style) and a blinking caret.
 *
 * Network chunks arrive in bursts; instead of jumping, the view advances a cursor towards
 * the newest text a little on every display frame, speeding up when it falls behind. It
 * draws straight to the canvas (no text layout objects, no allocation per frame beyond the
 * visible line strings), so it stays smooth inside a list row.
 */
public class LiveCodeView extends View {

    private final Paint codePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint gutterPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint caretPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rulePaint = new Paint();

    private String content = "";
    private String targetKey;
    /** Number of characters of {@link #content} currently revealed. */
    private int shown;
    /** Number of '\n' in content[0, shown). */
    private int shownNewlines;
    private boolean active;
    private boolean ticking;
    private long lastFrameMs;
    private float carry;

    private final float lineHeight;
    private final float baselineOffset;
    private final float charWidth;
    private final int padH;
    private final int padV;

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            ticking = false;
            step();
        }
    };

    public LiveCodeView(Context context) {
        super(context);
        float density = getResources().getDisplayMetrics().scaledDensity;
        codePaint.setTypeface(BuddyTheme.mono(context));
        codePaint.setTextSize(11.5f * density);
        gutterPaint.setTypeface(BuddyTheme.mono(context));
        gutterPaint.setTextSize(10f * density);
        gutterPaint.setTextAlign(Paint.Align.RIGHT);
        Paint.FontMetrics fm = codePaint.getFontMetrics();
        lineHeight = (float) Math.ceil((fm.descent - fm.ascent) * 1.18f);
        baselineOffset = -fm.ascent + (lineHeight - (fm.descent - fm.ascent)) / 2f;
        charWidth = codePaint.measureText("M");
        padH = BuddyTheme.dp(context, 10);
        padV = BuddyTheme.dp(context, 8);
        applyColors();
    }

    private void applyColors() {
        Context c = getContext();
        boolean light = BuddyTheme.isLight(c);
        int accent = BuddyTheme.accent(c);
        codePaint.setColor(light ? 0xFF1F2430 : 0xFFE6E1DA);
        gutterPaint.setColor(light ? 0x66000000 : 0x55FFFFFF);
        caretPaint.setColor(accent);
        rulePaint.setColor(light ? 0x1A000000 : 0x1AFFFFFF);
    }

    /** Number of text rows that fit a given height in px. */
    public int rowsFor(int heightPx) {
        return Math.max(1, (int) ((heightPx - 2 * padV) / lineHeight));
    }

    /** Preferred height in px for a number of rows. */
    public int heightForRows(int rows) {
        return Math.round(rows * lineHeight) + 2 * padV;
    }

    /**
     * Supplies the newest text of the file being written.
     *
     * @param fileKey identity of the file; a different key restarts the typing from the top
     * @param text    everything written so far
     */
    public void setTarget(String fileKey, String text, boolean streaming) {
        String next = text == null ? "" : text;
        boolean sameFile = fileKey != null && fileKey.equals(targetKey);
        targetKey = fileKey;
        boolean continues = sameFile && next.length() >= shown && regionEquals(content, next, shown);
        if (!continues) {
            // A new file (or rewritten text): type it from the top, but never replay a large
            // backlog — start at the line roughly one screenful before the end.
            int start = Math.max(0, next.length() - 600);
            shown = start == 0 ? 0 : next.lastIndexOf('\n', start) + 1;
            shownNewlines = countNewlines(next, 0, shown);
            carry = 0f;
        }
        content = next;
        active = streaming;
        if (!streaming) {
            shownNewlines += countNewlines(content, shown, content.length());
            shown = content.length();
        }
        applyColors();
        schedule();
        invalidate();
    }

    private static boolean regionEquals(String a, String b, int len) {
        if (len <= 0) return true;
        if (a.length() < len || b.length() < len) return false;
        // Compare a few probe windows instead of the whole prefix (strings can be 100 KB+).
        int probe = Math.min(48, len);
        return a.regionMatches(len - probe, b, len - probe, probe)
                && a.regionMatches(0, b, 0, Math.min(16, len));
    }

    private static boolean hasTab(String s, int from, int to) {
        for (int i = from; i < to; i++) if (s.charAt(i) == '\t') return true;
        return false;
    }

    private static int countNewlines(String s, int from, int to) {
        int n = 0;
        for (int i = from; i < to; i++) if (s.charAt(i) == '\n') n++;
        return n;
    }

    private void schedule() {
        if (ticking || !isAttachedToWindow() || getVisibility() != VISIBLE) return;
        if (shown >= content.length() && !active) return;
        ticking = true;
        if (shown < content.length()) {
            postOnAnimation(frame);
        } else {
            // Caught up: only the caret blink needs repainting.
            postDelayed(frame, 260L);
        }
    }

    private void step() {
        long now = SystemClock.uptimeMillis();
        float dt = lastFrameMs == 0 ? 16f : Math.min(64f, now - lastFrameMs);
        lastFrameMs = now;
        int backlog = content.length() - shown;
        if (backlog > 0) {
            // Base speed ~90 chars/s, plus a share of the backlog so we never lag far behind.
            float perMs = 0.09f + backlog * 0.0042f;
            carry += perMs * dt;
            int adv = (int) carry;
            if (adv > 0) {
                carry -= adv;
                adv = Math.min(adv, backlog);
                shownNewlines += countNewlines(content, shown, shown + adv);
                shown += adv;
            }
        } else {
            carry = 0f;
        }
        invalidate();
        schedule();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastFrameMs = 0;
        schedule();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(frame);
        ticking = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            lastFrameMs = 0;
            schedule();
        } else {
            removeCallbacks(frame);
            ticking = false;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        int rows = rowsFor(h);
        int totalLines = shownNewlines + 1;
        int digits = Math.max(2, String.valueOf(totalLines).length());
        float gutterW = gutterPaint.measureText("0") * digits + padH * 0.9f;
        float textLeft = padH + gutterW;
        canvas.drawRect(padH + gutterW - padH * 0.45f, padV * 0.5f,
                padH + gutterW - padH * 0.45f + 1f, h - padV * 0.5f, rulePaint);

        // Walk backwards from the cursor collecting the last `rows` lines.
        int end = shown;
        int firstLineNo = Math.max(1, totalLines - rows + 1);
        int visible = totalLines - firstLineNo + 1;
        int[] starts = new int[visible];
        int[] ends = new int[visible];
        int idx = visible - 1;
        int lineEnd = end;
        while (idx >= 0) {
            int nl = lineEnd <= 0 ? -1 : content.lastIndexOf('\n', lineEnd - 1);
            starts[idx] = nl + 1;
            ends[idx] = lineEnd;
            lineEnd = nl;
            idx--;
            if (nl < 0) break;
        }
        int firstFilled = idx + 1;

        int maxChars = Math.max(8, (int) ((w - textLeft - padH) / charWidth));
        canvas.save();
        canvas.clipRect(0, 0, w, h);
        float y = padV + baselineOffset;
        float caretX = textLeft;
        float caretTop = padV;
        for (int i = firstFilled; i < visible; i++) {
            int s = starts[i];
            int e = ends[i];
            int lineNo = firstLineNo + i;
            canvas.drawText(String.valueOf(lineNo), padH + gutterW - padH * 0.9f, y, gutterPaint);
            int len = e - s;
            boolean last = i == visible - 1;
            int from = s;
            // Keep the caret in view on long lines by showing the line's tail.
            if (last && len > maxChars) from = e - maxChars;
            int to = Math.min(e, from + maxChars);
            if (hasTab(content, from, to)) {
                // Tabs have no glyph on a canvas: expand them (rare, so the copy is acceptable).
                String seg = content.substring(from, to).replace("\t", "    ");
                if (seg.length() > maxChars) {
                    seg = last ? seg.substring(seg.length() - maxChars) : seg.substring(0, maxChars);
                }
                canvas.drawText(seg, textLeft, y, codePaint);
                if (last) caretX = textLeft + codePaint.measureText(seg);
            } else {
                if (to > from) canvas.drawText(content, from, to, textLeft, y, codePaint);
                if (last) caretX = textLeft + codePaint.measureText(content, from, to);
            }
            if (last) caretTop = y - baselineOffset;
            y += lineHeight;
        }
        boolean typing = shown < content.length();
        boolean blinkOn = typing || (SystemClock.uptimeMillis() / 520L) % 2L == 0L;
        if (active && blinkOn) {
            float cw = Math.max(2f, charWidth * 0.55f);
            caretPaint.setAlpha(typing ? 230 : 190);
            canvas.drawRect(caretX + 1f, caretTop + lineHeight * 0.12f,
                    caretX + 1f + cw, caretTop + lineHeight * 0.92f, caretPaint);
        }
        canvas.restore();
    }
}
