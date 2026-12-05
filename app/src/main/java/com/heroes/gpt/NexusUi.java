package com.heroes.gpt;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** أدوات واجهة NEXUS: داكنة، زجاجية، متدرجة وحركات هادئة. */
public final class NexusUi {
    public static final int BG = Color.rgb(5, 8, 15);
    public static final int SURFACE = Color.rgb(12, 18, 31);
    public static final int SURFACE_2 = Color.rgb(17, 25, 42);
    public static final int STROKE = Color.rgb(36, 50, 75);
    public static final int TEXT = Color.rgb(237, 244, 255);
    public static final int MUTED = Color.rgb(146, 163, 190);
    public static final int FAINT = Color.rgb(94, 112, 142);
    public static final int CYAN = Color.rgb(77, 213, 255);
    public static final int VIOLET = Color.rgb(143, 104, 255);
    public static final int MINT = Color.rgb(55, 221, 176);
    public static final int GOLD = Color.rgb(247, 199, 96);
    public static final int DANGER = Color.rgb(255, 102, 116);

    private NexusUi() { }

    public static int dp(Context c, float v) {
        return Math.round(c.getResources().getDisplayMetrics().density * v);
    }

    public static GradientDrawable rounded(int color, float radius, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    public static GradientDrawable rounded(int color, float radius, Context c,
                                           int strokeColor, float strokeDp) {
        GradientDrawable d = rounded(color, radius, c);
        d.setStroke(dp(c, strokeDp), strokeColor);
        return d;
    }

    public static GradientDrawable gradient(int start, int end, float radius, Context c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{start, end});
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    public static void background(View v, GradientDrawable d) {
        v.setBackground(d);
    }

    public static void ripple(View v, int content, int radius, Context c) {
        GradientDrawable mask = rounded(Color.WHITE, radius, c);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x334DD5FF),
                rounded(content, radius, c), mask));
    }

    public static TextView text(Context c, String value, float size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setLineSpacing(dp(c, 1), 1.05f);
        return t;
    }

    public static TextView pill(Context c, String value, int color) {
        TextView t = text(c, value, 9.5f, color, true);
        t.setLetterSpacing(0.06f);
        t.setPadding(dp(c, 8), dp(c, 4), dp(c, 8), dp(c, 4));
        t.setBackground(rounded(0x14000000 | (color & 0x00FFFFFF), 20, c,
                0x44000000 | (color & 0x00FFFFFF), 1));
        return t;
    }

    public static TextView button(Context c, String value, boolean primary) {
        TextView t = text(c, value, 13, primary ? BG : TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 16), dp(c, 11), dp(c, 16), dp(c, 11));
        if (primary) t.setBackground(gradient(CYAN, VIOLET, 14, c));
        else t.setBackground(rounded(SURFACE_2, 14, c, STROKE, 1));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    public static LinearLayout card(Context c) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 16), dp(c, 15), dp(c, 16), dp(c, 15));
        card.setBackground(rounded(SURFACE, 20, c, STROKE, 1));
        return card;
    }

    public static LinearLayout row(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public static TextView section(Context c, String value) {
        TextView t = text(c, value, 11, FAINT, true);
        t.setLetterSpacing(0.14f);
        t.setPadding(dp(c, 4), dp(c, 22), dp(c, 4), dp(c, 9));
        return t;
    }

    public static View space(Context c, int heightDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(c, heightDp)));
        return v;
    }

    public static View hairline(Context c) {
        View v = new View(c);
        v.setBackgroundColor(STROKE);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.7f))));
        return v;
    }

    public static LinearLayout.LayoutParams lp(Context c, int width, int height) {
        return new LinearLayout.LayoutParams(
                width < 0 ? width : dp(c, width), height < 0 ? height : dp(c, height));
    }

    public static LinearLayout.LayoutParams matchWrap(Context c) {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static void margins(View v, Context c, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams raw = v.getLayoutParams();
        LinearLayout.LayoutParams p;
        if (raw instanceof LinearLayout.LayoutParams) p = (LinearLayout.LayoutParams) raw;
        else p = matchWrap(c);
        p.setMargins(dp(c, left), dp(c, top), dp(c, right), dp(c, bottom));
        v.setLayoutParams(p);
    }

    public static TextView backButton(Activity a) {
        TextView back = text(a, "←", 24, TEXT, false);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("Back");
        back.setOnClickListener(v -> a.finish());
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(a, 44), dp(a, 44)));
        return back;
    }
}