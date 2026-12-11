package com.heroes.gpt;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.view.Window;
import android.view.WindowManager;

/**
 * Glassmorphism helpers shared by the file tree overlay and the message menus.
 *
 * On Android 12+ with cross-window blur enabled the panel is genuinely translucent over a
 * blurred backdrop; elsewhere it falls back to a nearly opaque tinted panel so text stays
 * readable (no fake blur, no extra per-frame work).
 */
final class Glass {

    /** Brand base (#07070B) and accent (#D77757). */
    static final int BASE = 0xFF07070B;
    static final int ACCENT = 0xFFD77757;

    private Glass() {}

    static boolean blurAvailable(Context c) {
        if (Build.VERSION.SDK_INT < 31) return false;
        try {
            WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
            return wm != null && wm.isCrossWindowBlurEnabled();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Frosted panel: tinted translucent body, light top sheen and a hairline rim. */
    static Drawable panel(Context c, int radiusPx, boolean topCornersOnly) {
        return panel(c, radiusPx, topCornersOnly, blurAvailable(c));
    }

    /**
     * v31: the same panel for a surface that has no blurred window behind it (a drop-down list):
     * nearly opaque, so its rows stay readable over whatever lies underneath.
     */
    static Drawable panelDense(Context c, int radiusPx) {
        return panel(c, radiusPx, false, false);
    }

    private static Drawable panel(Context c, int radiusPx, boolean topCornersOnly, boolean blur) {
        boolean light = BuddyTheme.isLight(c);
        int accent = BuddyTheme.accent(c);
        int bodyAlpha = blur ? (light ? 0xD2 : 0xB4) : 0xF4;
        int top = light ? 0xFFFBF8F4 : BuddyTheme.blend(BASE, accent, 0.07f);
        int bottom = light ? 0xFFF1ECE6 : BASE;
        float[] radii = topCornersOnly
                ? new float[]{radiusPx, radiusPx, radiusPx, radiusPx, 0, 0, 0, 0}
                : new float[]{radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx};

        GradientDrawable body = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{BuddyTheme.withAlpha(top, bodyAlpha), BuddyTheme.withAlpha(bottom, bodyAlpha)});
        body.setCornerRadii(radii);
        body.setStroke(BuddyTheme.dp(c, 1), light ? 0x33000000 : BuddyTheme.withAlpha(
                BuddyTheme.blend(0xFFFFFFFF, accent, 0.45f), 0x40));

        GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{light ? 0x66FFFFFF : 0x1EFFFFFF, 0x00FFFFFF, 0x00FFFFFF});
        sheen.setCornerRadii(radii);

        return new LayerDrawable(new Drawable[]{body, sheen});
    }

    /** Small translucent chip / row surface used inside glass panels. */
    static GradientDrawable chip(Context c, int radiusPx, boolean selected) {
        boolean light = BuddyTheme.isLight(c);
        int accent = BuddyTheme.accent(c);
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(radiusPx);
        if (selected) {
            gd.setColor(BuddyTheme.withAlpha(accent, light ? 0x30 : 0x38));
            gd.setStroke(BuddyTheme.dp(c, 1), BuddyTheme.withAlpha(accent, 0xA0));
        } else {
            gd.setColor(light ? 0x14000000 : 0x16FFFFFF);
            gd.setStroke(BuddyTheme.dp(c, 1), light ? 0x1F000000 : 0x24FFFFFF);
        }
        return gd;
    }

    /** Applies dim plus (where supported) real backdrop blur to a dialog window. */
    static void applyWindow(Window w, Context c, float dimAmount, int blurDp) {
        if (w == null) return;
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setDimAmount(dimAmount);
        if (Build.VERSION.SDK_INT >= 31 && blurAvailable(c)) {
            try {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.setBlurBehindRadius(BuddyTheme.dp(c, Math.max(8, blurDp / 2)));
                w.setAttributes(lp);
                w.setBackgroundBlurRadius(BuddyTheme.dp(c, blurDp));
            } catch (Throwable ignored) {
            }
        }
    }
}
