package com.heroes.gpt;

import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

/**
 * v54 (Buddy parity): pinch-to-zoom text size for terminal boxes and code panels
 * (Buddy's Linux terminal v2.1.0 behaviour). Attach to any monospace TextView.
 */
public final class PinchZoomText implements View.OnTouchListener {

    private static final float MIN_SP = 8f;
    private static final float MAX_SP = 24f;

    private final TextView tv;
    private float baseSize;
    private float baseSpan = -1f;
    private boolean pinching;

    private PinchZoomText(TextView tv) {
        this.tv = tv;
    }

    public static PinchZoomText attach(TextView tv) {
        return attach(tv, null);
    }

    /** Pinch first; any other gesture goes to {@code delegate} (e.g. the TextLoupe). */
    public static PinchZoomText attach(TextView tv, final View.OnTouchListener delegate) {
        if (tv == null) return null;
        final PinchZoomText z = new PinchZoomText(tv);
        tv.setOnTouchListener((v, ev) -> z.onTouch(v, ev)
                || (delegate != null && delegate.onTouch(v, ev)));
        return z;
    }

    /** Attaches without replacing an existing touch behaviour: call from your own listener. */
    public boolean onTouch(View v, MotionEvent ev) {
        try {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_POINTER_DOWN:
                    if (ev.getPointerCount() >= 2) {
                        baseSpan = span(ev);
                        baseSize = tv.getTextSize() / tv.getResources().getDisplayMetrics().scaledDensity;
                        pinching = true;
                    }
                    return pinching;
                case MotionEvent.ACTION_MOVE:
                    if (pinching && baseSpan > 0) {
                        float span = span(ev);
                        if (span > 0) {
                            float size = baseSize * (span / baseSpan);
                            size = Math.max(MIN_SP, Math.min(MAX_SP, size));
                            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, size);
                        }
                        return true;
                    }
                    return false;
                case MotionEvent.ACTION_POINTER_UP:
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    boolean was = pinching;
                    pinching = false;
                    baseSpan = -1f;
                    return was;
                default:
                    return false;
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    private float span(MotionEvent ev) {
        if (ev.getPointerCount() < 2) return -1f;
        float dx = ev.getX(0) - ev.getX(1);
        float dy = ev.getY(0) - ev.getY(1);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
}
