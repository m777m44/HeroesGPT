package com.heroes.gpt;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.widget.Switch;

/**
 * v28 — the toggle of the skills and settings sheets: ON is turquoise with a soft glow, OFF is
 * red. Drawn by hand so the two states look the same on every Android version and theme.
 */
public class GlowSwitch extends View {

    /** ON colour (turquoise) and OFF colour (red). */
    public static final int ON_COLOR = 0xFF22D3EE;
    public static final int OFF_COLOR = 0xFFEF4444;

    public interface OnChangeListener {
        void onChanged(GlowSwitch view, boolean checked);
    }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;

    private int onColor = ON_COLOR;
    private boolean checked;
    /** 0 = off, 1 = on; animated. */
    private float pos;
    private ValueAnimator anim;
    private OnChangeListener listener;

    public GlowSwitch(Context c) { this(c, null); }

    public GlowSwitch(Context c, AttributeSet a) {
        super(c, a);
        density = getResources().getDisplayMetrics().density;
        thumb.setColor(0xFFFFFFFF);
        setClickable(true);
        setFocusable(true);
        setOnClickListener(v -> setChecked(!checked, true, true));
    }

    public boolean isChecked() { return checked; }

    /** Override the ON colour without changing switches elsewhere in the app. */
    public void setOnColor(int color) { onColor = color; invalidate(); }

    public void setOnChangeListener(OnChangeListener l) { this.listener = l; }

    /** Sets the state without animation and without calling the listener. */
    public void setChecked(boolean value) { setChecked(value, false, false); }

    public void setChecked(boolean value, boolean animate, boolean notify) {
        boolean changed = value != checked;
        checked = value;
        float target = value ? 1f : 0f;
        if (anim != null) { anim.cancel(); anim = null; }
        if (animate && isAttachedToWindow() && changed) {
            anim = ValueAnimator.ofFloat(pos, target);
            anim.setDuration(180L);
            anim.setInterpolator(new DecelerateInterpolator());
            anim.addUpdateListener(a -> {
                pos = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        } else {
            pos = target;
            invalidate();
        }
        if (changed) {
            sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED);
            if (notify && listener != null) listener.onChanged(this, checked);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) { anim.cancel(); anim = null; }
        pos = checked ? 1f : 0f;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = (int) (52 * density + 0.5f);
        int h = (int) (32 * density + 0.5f);
        setMeasuredDimension(resolveSize(w, widthSpec), resolveSize(h, heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float trackH = Math.min(h - 8 * density, 22 * density);
        float trackW = Math.min(w - 8 * density, 42 * density);
        float left = (w - trackW) / 2f;
        float top = (h - trackH) / 2f;
        float r = trackH / 2f;
        int color = mix(OFF_COLOR, onColor, pos);

        // Soft glow: two translucent halos around the track (strongest when ON).
        float glow = 0.35f + 0.65f * pos;
        halo.setColor(color);
        halo.setAlpha((int) (30 * glow));
        float g2 = 4 * density;
        rect.set(left - g2, top - g2, left + trackW + g2, top + trackH + g2);
        canvas.drawRoundRect(rect, r + g2, r + g2, halo);
        halo.setAlpha((int) (58 * glow));
        float g1 = 2 * density;
        rect.set(left - g1, top - g1, left + trackW + g1, top + trackH + g1);
        canvas.drawRoundRect(rect, r + g1, r + g1, halo);

        track.setColor(color);
        track.setAlpha(isEnabled() ? 255 : 120);
        rect.set(left, top, left + trackW, top + trackH);
        canvas.drawRoundRect(rect, r, r, track);

        float pad = 2.5f * density;
        float tr = r - pad;
        float cxOff = left + r;
        float cxOn = left + trackW - r;
        // The thumb travels in the layout direction: ON is at the end side.
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float from = rtl ? cxOn : cxOff;
        float to = rtl ? cxOff : cxOn;
        canvas.drawCircle(from + (to - from) * pos, top + r, tr, thumb);
    }

    private static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000
                | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8)
                | (int) (ab + (bb - ab) * t);
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return Switch.class.getName();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCheckable(true);
        info.setChecked(checked);
    }
}
