package com.heroes.gpt;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

/**
 * One place that gives every popup, dialog and sheet the app's glass look: a translucent panel
 * in the colours of the active theme, real backdrop blur where the system supports it, a slowly
 * moving accent rim and a short entrance animation.
 *
 * Alert dialogs: {@code ThemeWrapper.dialog(context)} instead of {@code new AlertDialog.Builder}.
 * Custom sheets: {@code ThemeWrapper.sheet(dialog, root, radiusDp, topCornersOnly)}.
 */
final class ThemeWrapper {

    private ThemeWrapper() {}

    // ------------------------------------------------------------------ alert dialogs

    /** A dialog builder whose dialogs are glass panels. Use it like {@link AlertDialog.Builder}. */
    static AlertDialog.Builder dialog(Context c) {
        try {
            return new GlassBuilder(c);
        } catch (Throwable t) {
            // Never let styling stand between the user and a dialog (for example the crash report).
            return new AlertDialog.Builder(c);
        }
    }

    private static final class GlassBuilder extends AlertDialog.Builder {
        private final Context base;

        GlassBuilder(Context c) {
            super(c, BuddyTheme.isLight(c) ? R.style.GlassAlertDialog_Light : R.style.GlassAlertDialog);
            base = c;
        }

        @Override
        public AlertDialog create() {
            AlertDialog d = super.create();
            style(d, base);
            return d;
        }
    }

    /** Gives an already built alert dialog (also a ProgressDialog) the glass look. Call before show(). */
    static void style(final AlertDialog d, final Context c) {
        if (d == null) return;
        try {
            final Window w = d.getWindow();
            if (w == null) return;
            final GlassDrawable panel = new GlassDrawable(c, BuddyTheme.dp(c, 24), false);
            int inset = BuddyTheme.dp(c, 18);
            w.setBackgroundDrawable(new InsetDrawable(panel, inset, inset, inset, inset));
            Glass.applyWindow(w, c, 0.5f, 22);
            final View decor = w.getDecorView();
            decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) {
                    try {
                        styleContent(d, c);
                        panel.start();
                        enter(v, c);
                    } catch (Throwable ignored) { }
                }

                @Override public void onViewDetachedFromWindow(View v) {
                    panel.stop();
                }
            });
        } catch (Throwable ignored) {
            // A dialog that cannot be styled still has the theme's glass background.
        }
    }

    private static void styleContent(AlertDialog d, Context c) {
        int text = BuddyTheme.text(c);
        int dim = BuddyTheme.textDim(c);
        int accent = BuddyTheme.accent(c);
        Resources sys = Resources.getSystem();
        View title = d.findViewById(sys.getIdentifier("alertTitle", "id", "android"));
        if (title instanceof TextView) {
            TextView t = (TextView) title;
            t.setTextColor(text);
            t.setTypeface(BuddyTheme.sansBold(c));
            t.setTextSize(18);
        }
        View message = d.findViewById(android.R.id.message);
        if (message instanceof TextView) {
            TextView m = (TextView) message;
            m.setTextColor(BuddyTheme.blend(text, dim, 0.35f));
            m.setTypeface(BuddyTheme.sans(c));
            m.setLineSpacing(BuddyTheme.dp(c, 3), 1f);
        }
        styleButton(d.getButton(AlertDialog.BUTTON_POSITIVE), c, accent, true);
        styleButton(d.getButton(AlertDialog.BUTTON_NEGATIVE), c, dim, false);
        styleButton(d.getButton(AlertDialog.BUTTON_NEUTRAL), c, dim, false);
        ListView list = d.getListView();
        if (list != null) {
            list.setDivider(new ColorDrawable(BuddyTheme.withAlpha(text, 0x16)));
            list.setDividerHeight(BuddyTheme.dp(c, 1));
            list.setSelector(new RippleDrawable(ColorStateList.valueOf(BuddyTheme.withAlpha(accent, 0x40)),
                    null, new ColorDrawable(Color.WHITE)));
            list.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override public void onChildViewAdded(View parent, View child) {
                    readable(child, c, 0);
                }

                @Override public void onChildViewRemoved(View parent, View child) { }
            });
            readable(list, c, 0);
        }
        View custom = d.findViewById(android.R.id.custom);
        if (custom != null) readable(custom, c, 0);
    }

    private static void styleButton(Button b, Context c, int color, boolean primary) {
        if (b == null) return;
        b.setTextColor(color);
        b.setAllCaps(false);
        b.setTypeface(primary ? BuddyTheme.sansBold(c) : BuddyTheme.sans(c));
        b.setTextSize(15);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(BuddyTheme.withAlpha(color, 0x38)),
                primary ? BuddyTheme.round(BuddyTheme.withAlpha(color, 0x22), BuddyTheme.withAlpha(color, 0x70),
                        BuddyTheme.dp(c, 99), BuddyTheme.dp(c, 1)) : null,
                BuddyTheme.round(Color.WHITE, 0, BuddyTheme.dp(c, 99), 0)));
        int padH = BuddyTheme.dp(c, 16);
        b.setPadding(padH, b.getPaddingTop(), padH, b.getPaddingBottom());
        b.setMinWidth(BuddyTheme.dp(c, 64));
    }

    /**
     * Content built for another surface (a caller's own views, list rows) must stay readable on the
     * glass panel: text that sits directly on the panel and has too little contrast with it takes
     * the theme's text colour. Views with their own background are left alone.
     */
    private static void readable(View v, Context c, int depth) {
        if (v == null || depth > 12) return;
        boolean ownSurface = depth > 0 && v.getBackground() != null && !(v instanceof EditText)
                && !(v instanceof ListView);
        if (ownSurface) return;
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            boolean lightPanel = BuddyTheme.isLight(c);
            if (lowContrast(t.getCurrentTextColor(), lightPanel)) t.setTextColor(BuddyTheme.text(c));
            if (v instanceof EditText && lowContrast(t.getCurrentHintTextColor(), lightPanel)) {
                t.setHintTextColor(BuddyTheme.textFaint(c));
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) readable(g.getChildAt(i), c, depth + 1);
        }
    }

    private static boolean lowContrast(int color, boolean lightPanel) {
        if (Color.alpha(color) < 0x50) return true;
        double lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0;
        return lightPanel ? lum > 0.62 : lum < 0.38;
    }

    // ------------------------------------------------------------------ sheets and panels

    /** The glass panel as a background for a sheet's root view (animated while it is shown). */
    static Drawable panel(Context c, int radiusDp, boolean topCornersOnly) {
        return new GlassDrawable(c, BuddyTheme.dp(c, radiusDp), topCornersOnly);
    }

    static Drawable panelPx(Context c, int radiusPx, boolean topCornersOnly) {
        return new GlassDrawable(c, radiusPx, topCornersOnly);
    }

    /**
     * Glass look for a hand-built dialog or bottom sheet: transparent window, dim and blur behind,
     * glass panel on {@code root}.
     */
    static void sheet(Dialog d, View root, int radiusDp, boolean topCornersOnly) {
        if (d == null || root == null) return;
        try {
            Context c = root.getContext();
            root.setBackground(panel(c, radiusDp, topCornersOnly));
            root.setClipToOutline(false);
            Window w = d.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                Glass.applyWindow(w, c, 0.5f, 22);
            }
        } catch (Throwable ignored) { }
    }

    /**
     * v31: glass look for the drop-down list of a {@link android.widget.Spinner}: the panel as
     * the popup's background and rows in the theme's text colour. Call after the adapter is set.
     */
    static void spinner(final android.widget.Spinner sp) {
        if (sp == null) return;
        try {
            final Context c = sp.getContext();
            sp.setPopupBackgroundDrawable(Glass.panelDense(c, BuddyTheme.dp(c, 16)));
            final android.widget.SpinnerAdapter inner = sp.getAdapter();
            if (!(inner instanceof android.widget.BaseAdapter)) return;
            final int text = BuddyTheme.text(c);
            sp.setAdapter(new android.widget.BaseAdapter() {
                @Override public int getCount() { return inner.getCount(); }
                @Override public Object getItem(int position) { return inner.getItem(position); }
                @Override public long getItemId(int position) { return inner.getItemId(position); }
                @Override public View getView(int position, View convertView, ViewGroup parent) {
                    return inner.getView(position, convertView, parent);
                }
                @Override public View getDropDownView(int position, View convertView, ViewGroup parent) {
                    View row = inner.getDropDownView(position, convertView, parent);
                    if (row instanceof TextView) {
                        ((TextView) row).setTextColor(text);
                        ((TextView) row).setTypeface(BuddyTheme.sans(c));
                    }
                    return row;
                }
            });
        } catch (Throwable ignored) {
            // The plain drop-down still works.
        }
    }

    private static void enter(View v, Context c) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        v.setAlpha(0f);
        v.setScaleX(0.94f);
        v.setScaleY(0.94f);
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(BuddyTheme.animMs(c, 190))
                .setInterpolator(new DecelerateInterpolator(1.6f)).withLayer().start();
    }

    /**
     * {@link Glass#panel} plus a thin rim whose accent colours travel slowly around the panel.
     * The rim is one stroked path per frame; it moves only while the panel is visible.
     */
    static final class GlassDrawable extends Drawable {
        private final Drawable body;
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF box = new RectF();
        private final Matrix matrix = new Matrix();
        private final float[] radii;
        private final int[] colors;
        private final float stroke;
        private final long periodMs;
        private SweepGradient sweep;
        private ValueAnimator animator;
        private float phase;

        GlassDrawable(Context c, int radiusPx, boolean topCornersOnly) {
            body = Glass.panel(c, radiusPx, topCornersOnly);
            float r = radiusPx;
            radii = topCornersOnly ? new float[]{r, r, r, r, 0, 0, 0, 0} : new float[]{r, r, r, r, r, r, r, r};
            int a = BuddyTheme.accent(c), b = BuddyTheme.accent2(c), d = BuddyTheme.accent3(c);
            colors = new int[]{BuddyTheme.withAlpha(a, 0xD0), BuddyTheme.withAlpha(b, 0x30), BuddyTheme.withAlpha(d, 0xB0),
                    BuddyTheme.withAlpha(a, 0x18), BuddyTheme.withAlpha(b, 0xB0), BuddyTheme.withAlpha(a, 0xD0)};
            stroke = BuddyTheme.dp(c, 1.25f);
            periodMs = Math.max(4000, BuddyTheme.animMs(c, 9000));
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(stroke);
            // Starts hidden so the first "became visible" report from the view starts the rim.
            super.setVisible(false, false);
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            body.setBounds(bounds);
            float half = stroke / 2f;
            box.set(bounds.left + half, bounds.top + half, bounds.right - half, bounds.bottom - half);
            path.reset();
            path.addRoundRect(box, radii, Path.Direction.CW);
            sweep = new SweepGradient(bounds.exactCenterX(), bounds.exactCenterY(), colors, null);
            rim.setShader(sweep);
        }

        @Override
        public void draw(Canvas canvas) {
            body.draw(canvas);
            if (sweep == null) return;
            Rect b = getBounds();
            matrix.setRotate(phase, b.exactCenterX(), b.exactCenterY());
            sweep.setLocalMatrix(matrix);
            canvas.drawPath(path, rim);
        }

        void start() {
            if (animator != null || !ValueAnimator.areAnimatorsEnabled()) return;
            animator = ValueAnimator.ofFloat(0f, 360f);
            animator.setDuration(periodMs);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (Float) a.getAnimatedValue();
                invalidateSelf();
            });
            animator.start();
        }

        void stop() {
            if (animator == null) return;
            animator.cancel();
            animator = null;
        }

        /** Views report visibility changes (attach, detach, hide) here: the rim moves only when seen. */
        @Override
        public boolean setVisible(boolean visible, boolean restart) {
            boolean changed = super.setVisible(visible, restart);
            if (visible) start();
            else stop();
            return changed;
        }

        @Override public boolean getPadding(Rect padding) { return body.getPadding(padding); }
        @Override public void setAlpha(int alpha) { body.setAlpha(alpha); rim.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { body.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
