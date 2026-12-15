package com.heroes.gpt;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Glassmorphic post-update panel showing ONLY what was added, changed, and fixed
 * in the newly installed version of HEROES.
 */
public final class WhatsNewSheet {

    private WhatsNewSheet() {}

    public static void show(Activity act, String version, JSONObject releaseJson, Runnable onDismiss) {
        if (act == null || act.isFinishing() || releaseJson == null) return;
        JSONArray added = releaseJson.optJSONArray("added");
        JSONArray changed = releaseJson.optJSONArray("changed");
        JSONArray fixed = releaseJson.optJSONArray("fixed");
        if (isEmpty(added) && isEmpty(changed) && isEmpty(fixed)) return;

        boolean ar = AppLocale.isArabic(act);
        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        int text = BuddyTheme.text(act);
        int dim = BuddyTheme.textDim(act);
        int s2 = BuddyTheme.surface2(act);
        int border = BuddyTheme.border(act);
        int acc = BuddyTheme.accent(act);
        int acc2 = BuddyTheme.accent2(act);
        int ok = BuddyTheme.ok(act);
        int info = Color.parseColor("#60A5FA");
        int st = BuddyTheme.dp(act, 1);

        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        root.setBackground(ThemeWrapper.panelPx(act, BuddyTheme.dp(act, 24), false));
        root.setPadding(BuddyTheme.dp(act, 18), BuddyTheme.dp(act, 16), BuddyTheme.dp(act, 18), BuddyTheme.dp(act, 16));

        // Top badge row
        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView pill = new TextView(act);
        pill.setText(ar ? "✦ ما الجديد في التحديث" : "✦ WHAT'S NEW");
        pill.setTextColor(acc);
        pill.setTextSize(10f);
        pill.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        pill.setPadding(BuddyTheme.dp(act, 10), BuddyTheme.dp(act, 4), BuddyTheme.dp(act, 10), BuddyTheme.dp(act, 4));
        pill.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(acc, 30), BuddyTheme.withAlpha(acc, 110), BuddyTheme.dp(act, 99), st));
        top.addView(pill);

        top.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView verBadge = new TextView(act);
        verBadge.setText("v" + version);
        verBadge.setTextColor(dim);
        verBadge.setTextSize(11f);
        verBadge.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        top.addView(verBadge);
        root.addView(top);

        // Title & subtitle
        TextView title = new TextView(act);
        title.setText(ar ? "تم تثبيت HEROES v" + version : "HEROES v" + version + " Installed");
        title.setTextColor(text);
        title.setTextSize(19f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = BuddyTheme.dp(act, 12);
        root.addView(title, tlp);

        TextView sub = new TextView(act);
        sub.setText(ar
                ? "ملخص التعديلات والإضافات والإصلاحات في هذا الإصدار الجديد فقط:"
                : "Only what was added, updated, and fixed in this new release:");
        sub.setTextColor(dim);
        sub.setTextSize(12.2f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = BuddyTheme.dp(act, 4);
        slp.bottomMargin = BuddyTheme.dp(act, 12);
        root.addView(sub, slp);

        // Scrollable categorized sections
        ScrollView sv = new ScrollView(act);
        int maxH = (int) (act.getResources().getDisplayMetrics().heightPixels * 0.50f);
        sv.setVerticalScrollBarEnabled(false);

        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);

        addSection(act, list, added, ar ? "✨ إضافات جديدة" : "✨ Added", acc, s2, border, text);
        addSection(act, list, changed, ar ? "🔄 تحديثات وتحسينات" : "🔄 Changed", info, s2, border, text);
        addSection(act, list, fixed, ar ? "🛠️ إصلاحات" : "🛠️ Fixed", ok, s2, border, text);

        sv.addView(list);
        int totalItems = (added == null ? 0 : added.length())
                + (changed == null ? 0 : changed.length())
                + (fixed == null ? 0 : fixed.length());
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                totalItems >= 8 ? maxH : ViewGroup.LayoutParams.WRAP_CONTENT);
        svLp.bottomMargin = BuddyTheme.dp(act, 14);
        root.addView(sv, svLp);

        // Primary confirm button
        TextView btn = new TextView(act);
        btn.setText(ar ? "متابعة إلى HEROES ✓" : "Continue to HEROES ✓");
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(13.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(BuddyTheme.dp(act, 16), BuddyTheme.dp(act, 13), BuddyTheme.dp(act, 16), BuddyTheme.dp(act, 13));
        btn.setBackground(BuddyTheme.gradientRound(acc, acc2, 0, BuddyTheme.dp(act, 16), 0));
        BuddyTheme.attachBounce(btn);
        btn.setOnClickListener(v -> dialog.dismiss());
        root.addView(btn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog.setOnDismissListener(d -> {
            if (onDismiss != null) onDismiss.run();
        });
        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, act, 0.5f, 22);
            w.setGravity(Gravity.CENTER);
            int width = Math.min(act.getResources().getDisplayMetrics().widthPixels - BuddyTheme.dp(act, 28),
                    BuddyTheme.dp(act, 420));
            w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.68f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        dialog.show();

        root.setScaleX(0.93f);
        root.setScaleY(0.93f);
        root.setAlpha(0f);
        root.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(240L)
                .setInterpolator(new DecelerateInterpolator(2.0f)).start();
    }

    private static boolean isEmpty(JSONArray arr) {
        return arr == null || arr.length() == 0;
    }

    private static void addSection(Activity act, LinearLayout parent, JSONArray items,
                                   String heading, int color, int cardBg, int border, int textColor) {
        if (isEmpty(items)) return;
        int st = BuddyTheme.dp(act, 1);

        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(BuddyTheme.dp(act, 13), BuddyTheme.dp(act, 11), BuddyTheme.dp(act, 13), BuddyTheme.dp(act, 11));
        card.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(cardBg, 210),
                BuddyTheme.withAlpha(border, 140), BuddyTheme.dp(act, 16), st));

        TextView hdr = new TextView(act);
        hdr.setText(heading);
        hdr.setTextColor(color);
        hdr.setTextSize(12.2f);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = BuddyTheme.dp(act, 6);
        card.addView(hdr, hlp);

        for (int i = 0; i < items.length(); i++) {
            String item = items.optString(i, "").trim();
            if (item.isEmpty()) continue;
            TextView row = new TextView(act);
            row.setText("•  " + item);
            row.setTextColor(textColor);
            row.setTextSize(12.2f);
            row.setLineSpacing(BuddyTheme.dp(act, 2), 1.15f);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rlp.topMargin = BuddyTheme.dp(act, 5);
            card.addView(row, rlp);
        }

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = BuddyTheme.dp(act, 10);
        parent.addView(card, clp);
    }
}
