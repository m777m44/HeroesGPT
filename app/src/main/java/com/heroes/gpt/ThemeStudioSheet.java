package com.heroes.gpt;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Interactive bottom-sheet Theme & Design Studio for HEROESGPT v13.
 * Lets users switch live across all 16 multi-source color presets,
 * Dark / Light / System mode, 4 surfaces, 4 card shapes,
 * 4 animated 60fps backgrounds, and 3 animation speeds.
 */
public final class ThemeStudioSheet {

    private ThemeStudioSheet() {}

    public static void show(Activity activity, Runnable onChanged) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);

        Runnable[] rebuildRef = new Runnable[1];
        rebuildRef[0] = () -> {
            container.removeAllViews();
            int bg = BuddyTheme.surfaceSolid(activity);
            int border = BuddyTheme.border(activity);
            int text = BuddyTheme.text(activity);
            int dim = BuddyTheme.textDim(activity);
            int acc = BuddyTheme.accent(activity);

            GradientDrawable sheetBg = new GradientDrawable();
            sheetBg.setColor(bg);
            float topR = BuddyTheme.dp(activity, 26);
            sheetBg.setCornerRadii(new float[]{topR, topR, topR, topR, 0, 0, 0, 0});
            sheetBg.setStroke(BuddyTheme.dp(activity, 1), border);
            container.setBackground(sheetBg);

            // Handle pill
            View handle = new View(activity);
            handle.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(dim, 90), 0, BuddyTheme.dp(activity, 99), 0));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    BuddyTheme.dp(activity, 42), BuddyTheme.dp(activity, 4));
            hlp.gravity = Gravity.CENTER_HORIZONTAL;
            hlp.topMargin = BuddyTheme.dp(activity, 10);
            hlp.bottomMargin = BuddyTheme.dp(activity, 8);
            container.addView(handle, hlp);

            // Header
            LinearLayout head = new LinearLayout(activity);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(dp(activity, 18), dp(activity, 6), dp(activity, 14), dp(activity, 10));

            LinearLayout titleCol = new LinearLayout(activity);
            titleCol.setOrientation(LinearLayout.VERTICAL);
            TextView title = new TextView(activity);
            title.setText("🎨 HEROESGPT Theme Studio");
            title.setTextColor(text);
            title.setTextSize(17f);
            title.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
            TextView sub = new TextView(activity);
            sub.setText(BuddyTheme.PRESETS.length + " ثيم من كل المصادر · ألوان متحركة · أشكال وخلفيات حية");
            sub.setTextColor(dim);
            sub.setTextSize(11.5f);
            titleCol.addView(title);
            titleCol.addView(sub);
            head.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView close = new TextView(activity);
            close.setText("✓ تم");
            close.setTextColor(Color.WHITE);
            close.setTextSize(12f);
            close.setTypeface(null, Typeface.BOLD);
            close.setPadding(dp(activity, 14), dp(activity, 8), dp(activity, 14), dp(activity, 8));
            close.setBackground(BuddyTheme.gradientRound(acc, BuddyTheme.accent2(activity), 0, dp(activity, 99), 0));
            close.setOnClickListener(v -> dialog.dismiss());
            head.addView(close);
            container.addView(head);

            ScrollView scroll = new ScrollView(activity);
            scroll.setVerticalScrollBarEnabled(false);
            LinearLayout body = new LinearLayout(activity);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(activity, 16), dp(activity, 4), dp(activity, 16), dp(activity, 24));

            // Color mode row
            body.addView(sectionLabel(activity, "الوضع · COLOR MODE"));
            String[] modes = {"dark", "light", "system"};
            String[] modeLabels = {"🌙 داكن Dark", "☀️ فاتح Light", "📱 النظام Auto"};
            body.addView(segmentRow(activity, modes, modeLabels, BuddyTheme.getMode(activity), val -> {
                BuddyTheme.setMode(activity, val);
                BuddyTheme.applyWindowBars(activity);
                if (onChanged != null) onChanged.run();
                rebuildRef[0].run();
            }));

            // Animated background row
            body.addView(sectionLabel(activity, "الخلفية المتحركة · ANIMATED BACKDROP"));
            body.addView(segmentRow(activity, BuddyTheme.BG_ANIMS,
                    new String[]{"✨ شفق", "🫧 فقاعات", "🌐 شبكة", "⬛ ثابت"},
                    BuddyTheme.getBgAnim(activity), val -> {
                        BuddyTheme.setBgAnim(activity, val);
                        if (onChanged != null) onChanged.run();
                        rebuildRef[0].run();
                    }));

            // Card shape row
            body.addView(sectionLabel(activity, "شكل البطاقات · CARD STYLE"));
            body.addView(segmentRow(activity, BuddyTheme.SHAPES,
                    new String[]{"ناعم", "كبسولة", "حاد تقني", "زجاجي"},
                    BuddyTheme.getShape(activity), val -> {
                        BuddyTheme.setShape(activity, val);
                        if (onChanged != null) onChanged.run();
                        rebuildRef[0].run();
                    }));

            // Surface row
            body.addView(sectionLabel(activity, "السطح الداكن · SURFACE"));
            body.addView(segmentRow(activity, BuddyTheme.SURFACES, BuddyTheme.SURFACE_NAMES,
                    BuddyTheme.getSurface(activity), val -> {
                        BuddyTheme.setSurface(activity, val);
                        BuddyTheme.applyWindowBars(activity);
                        if (onChanged != null) onChanged.run();
                        rebuildRef[0].run();
                    }));

            // Motion speed row
            body.addView(sectionLabel(activity, "سرعة الأنيميشن · MOTION"));
            body.addView(segmentRow(activity, BuddyTheme.MOTIONS,
                    new String[]{"سلس 60fps", "سريع", "مخفف"},
                    BuddyTheme.getMotion(activity), val -> {
                        BuddyTheme.setMotion(activity, val);
                        if (onChanged != null) onChanged.run();
                        rebuildRef[0].run();
                    }));

            // All 16 Multi-Source Theme Cards (2 columns)
            body.addView(sectionLabel(activity, "معرض الثيمات · ALL SOURCE THEMES (" + BuddyTheme.PRESETS.length + ")"));
            String activeId = BuddyTheme.getPreset(activity).id;
            for (int i = 0; i < BuddyTheme.PRESETS.length; i += 2) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(activity, 10);

                final BuddyTheme.Preset leftP = BuddyTheme.PRESETS[i];
                View left = buildPresetCard(activity, leftP,
                        leftP.id.equals(activeId), () -> {
                            BuddyTheme.setPreset(activity, leftP.id);
                            BuddyTheme.applyWindowBars(activity);
                            if (onChanged != null) onChanged.run();
                            rebuildRef[0].run();
                        });
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                llp.rightMargin = dp(activity, 5);
                row.addView(left, llp);

                if (i + 1 < BuddyTheme.PRESETS.length) {
                    final BuddyTheme.Preset rightP = BuddyTheme.PRESETS[i + 1];
                    View right = buildPresetCard(activity, rightP, rightP.id.equals(activeId), () -> {
                        BuddyTheme.setPreset(activity, rightP.id);
                        BuddyTheme.applyWindowBars(activity);
                        if (onChanged != null) onChanged.run();
                        rebuildRef[0].run();
                    });
                    LinearLayout.LayoutParams rclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    rclp.leftMargin = dp(activity, 5);
                    row.addView(right, rclp);
                } else {
                    row.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1f));
                }
                body.addView(row, rlp);
            }

            scroll.addView(body);
            int maxH = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.72f);
            container.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, maxH));
        };

        rebuildRef[0].run();
        dialog.setContentView(container);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.getAttributes().windowAnimations = android.R.style.Animation_InputMethod;
        }
        dialog.show();
    }

    private static View buildPresetCard(Activity act, BuddyTheme.Preset p, boolean selected, Runnable onClick) {
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(act, 10), dp(act, 10), dp(act, 10), dp(act, 10));
        boolean previewLight = "light".equals(p.defaultMode);
        int bgFill = previewLight ? p.lightBg : p.darkBg;
        int stroke = selected ? p.accent1 : (previewLight ? 0xFFCBC8C0 : p.darkBorder);
        card.setBackground(BuddyTheme.round(bgFill, stroke, dp(act, 16), dp(act, selected ? 2 : 1)));

        // Mini gradient banner + 3 swatch dots
        LinearLayout banner = new LinearLayout(act);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(act, 8), dp(act, 6), dp(act, 8), dp(act, 6));
        banner.setBackground(BuddyTheme.gradientRound(
                p.accent1, p.accent2, 0, dp(act, 10), 0));

        TextView tag = new TextView(act);
        tag.setText(p.liveChroma ? "✨ LIVE" : p.sourceTag);
        tag.setTextColor(Color.WHITE);
        tag.setTextSize(9f);
        tag.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        banner.addView(tag, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View dot = new View(act);
        dot.setBackground(BuddyTheme.round(p.accent3, Color.WHITE, dp(act, 99), dp(act, 1)));
        banner.addView(dot, new LinearLayout.LayoutParams(dp(act, 10), dp(act, 10)));
        card.addView(banner, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 28)));

        // Name & Arabic subtitle
        TextView name = new TextView(act);
        name.setText((selected ? "✓ " : "") + p.name);
        name.setTextColor(previewLight ? 0xFF161618 : 0xFFF3F0EA);
        name.setTextSize(12.5f);
        name.setTypeface(BuddyTheme.sans(act), Typeface.BOLD);
        name.setSingleLine(true);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(act, 7);
        card.addView(name, nlp);

        TextView ar = new TextView(act);
        ar.setText(p.nameAr);
        ar.setTextColor(previewLight ? 0xFF5D5954 : 0xFF9F9C96);
        ar.setTextSize(10.5f);
        ar.setSingleLine(true);
        card.addView(ar);

        card.setOnClickListener(v -> {
            v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(70)
                    .withEndAction(() -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(90).start();
                        onClick.run();
                    }).start();
        });
        return card;
    }

    private interface Pick { void onPick(String value); }

    private static View segmentRow(Activity act, String[] values, String[] labels, String current, Pick cb) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int acc = BuddyTheme.accent(act);
        int s2 = BuddyTheme.surface2(act);
        int border = BuddyTheme.border(act);
        int text = BuddyTheme.text(act);
        int dim = BuddyTheme.textDim(act);
        int rad = dp(act, BuddyTheme.pillRadiusDp(act) == 9 ? 9 : 14);

        for (int i = 0; i < values.length; i++) {
            final String val = values[i];
            boolean sel = val.equals(current);
            TextView b = new TextView(act);
            b.setText(labels[i]);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setTextSize(11f);
            b.setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
            b.setTextColor(sel ? Color.WHITE : dim);
            b.setPadding(dp(act, 4), dp(act, 8), dp(act, 4), dp(act, 8));
            b.setBackground(sel
                    ? BuddyTheme.gradientRound(acc, BuddyTheme.accent2(act), 0, rad, 0)
                    : BuddyTheme.round(s2, border, rad, dp(act, 1)));
            b.setOnClickListener(v -> cb.onPick(val));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(act, 36), 1f);
            if (i > 0) lp.leftMargin = dp(act, 6);
            row.addView(b, lp);
        }
        return row;
    }

    private static TextView sectionLabel(Activity act, String text) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(BuddyTheme.accent(act));
        tv.setTextSize(10f);
        tv.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        tv.setLetterSpacing(0.06f);
        tv.setPadding(dp(act, 2), dp(act, 14), dp(act, 2), dp(act, 6));
        return tv;
    }

    private static int dp(Activity act, float dp) {
        return BuddyTheme.dp(act, dp);
    }
}
