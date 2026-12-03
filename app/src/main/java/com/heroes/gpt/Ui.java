package com.heroes.gpt;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * أدوات بناء الواجهة الجديدة (التصميم الداكن المستوحى من الفيديو المرجعي):
 * ألوان موحّدة + دوال مساعدة لإنشاء النصوص والأزرار الدائرية والبطاقات.
 */
public final class Ui {

    // ===== لوحة الألوان =====
    public static final int BG = 0xFF0B0B0C;          // خلفية الشاشة
    public static final int SHEET = 0xFF151516;       // الأغطية السفلية
    public static final int SURFACE2 = 0xFF1C1C1E;     // الحقول والبطاقات والشرائح
    public static final int SURFACE3 = 0xFF242426;     // العناصر المحددة والأزرار الدائرية
    public static final int BORDER = 0xFF2A2A2D;
    public static final int TEXT = 0xFFF2F2F2;
    public static final int DIM = 0xFF8E8E93;
    public static final int FAINT = 0xFF5C5C61;
    public static final int ACCENT = 0xFFE8704A;       // برتقالي (التبديل)
    public static final int RED = 0xFFE5484D;
    public static final int GREEN = 0xFF76B900;        // أخضر شاشة القفل
    public static final int CODE_BG = 0xFF111112;
    public static final int USER_BUBBLE = 0xFF202022;
    public static final int RED_TINT = 0xFF2A1B19;

    private Ui() { }

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    /** أبعاد وحواشٍ بوحدة dp (القيم السالبة مثل WRAP/MATCH تبقى كما هي). */
    public static LinearLayout.LayoutParams lp(Context c, int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                w >= 0 ? dp(c, w) : w, h >= 0 ? dp(c, h) : h);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    public static void margin(View v, int l, int t, int r, int b) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        if (p instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) p).setMargins(l, t, r, b);
        }
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    public static Typeface serif() {
        return Typeface.create("serif", Typeface.NORMAL);
    }

    public static Typeface serifBold() {
        return Typeface.create("serif", Typeface.BOLD);
    }

    public static GradientDrawable shape(int color, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static GradientDrawable shape(int color, int radiusPx, int strokeColor, int strokePx) {
        GradientDrawable d = shape(color, radiusPx);
        d.setStroke(strokePx, strokeColor);
        return d;
    }

    public static GradientDrawable shapeTop(int color, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadii(new float[]{radiusPx, radiusPx, radiusPx, radiusPx, 0, 0, 0, 0});
        return d;
    }

    public static GradientDrawable oval(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    public static Drawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x26FFFFFF), content, null);
    }

    public static IconView icon(Context c, String name, int sizeDp, int color) {
        IconView v = new IconView(c, name, color);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    /** أيقونة كـ Drawable (لأيقونات الحقول النصية). */
    public static Drawable iconDrawable(Context c, String name, int sizeDp, int color) {
        int s = dp(c, sizeDp);
        IconView v = new IconView(c, name, color);
        v.measure(View.MeasureSpec.makeMeasureSpec(s, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(s, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, s, s);
        Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        v.draw(canvas);
        return new BitmapDrawable(c.getResources(), bmp);
    }

    /** زر دائري: أيقونة داخل دائرة قابلة للنقر. */
    public static IconView circleButton(Context c, String name, int sizeDp, int bg, int fg) {
        IconView v = new IconView(c, name, fg);
        int s = dp(c, sizeDp);
        v.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        int pad = dp(c, sizeDp * 0.27f);
        v.setPadding(pad, pad, pad, pad);
        v.setBackground(ripple(oval(bg)));
        v.setClickable(true);
        v.setFocusable(true);
        return v;
    }

    /** شريحة (Chip) دائرية: أيقونة + نص. */
    public static LinearLayout chip(Context c, String iconName, String label, View.OnClickListener onClick) {
        LinearLayout l = row(c);
        l.setBackground(ripple(shape(SURFACE2, dp(c, 22), BORDER, dp(c, 1))));
        l.setPadding(dp(c, 14), dp(c, 10), dp(c, 16), dp(c, 10));
        IconView ic = new IconView(c, iconName, DIM);
        l.addView(ic, new LinearLayout.LayoutParams(dp(c, 18), dp(c, 18)));
        TextView t = text(c, label, 14, TEXT);
        l.addView(t, lp(c, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8, 0, 0, 0));
        l.setClickable(true);
        l.setFocusable(true);
        l.setOnClickListener(onClick);
        return l;
    }

    /** عنوان قسم صغير (مثل «الأخيرة»). */
    public static TextView section(Context c, String title) {
        TextView t = text(c, title, 13, DIM);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        t.setPadding(dp(c, 12), dp(c, 14), dp(c, 12), dp(c, 6));
        return t;
    }

    /** فاصل أفقي رفيع. */
    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(BORDER);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1)));
        return v;
    }
}
