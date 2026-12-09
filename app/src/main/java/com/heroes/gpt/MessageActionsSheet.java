package com.heroes.gpt;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Lightweight translucent sheet; background blur is available on supported Android 12+ devices. */
final class MessageActionsSheet {
    private MessageActionsSheet() {}
    static Dialog show(Activity activity, boolean assistant, boolean canRegenerate,
                     Runnable copy, Runnable speak, Runnable regenerate) {
        if (activity.isFinishing() || activity.isDestroyed()) return null;
        AnimatedDialog dialog = new AnimatedDialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 20), dp(activity, 20));
        root.setLayoutDirection(AppLocale.isArabic(activity) ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xF0201B27, 0xF00D101B});
        glass.setCornerRadius(dp(activity, 26));
        glass.setStroke(dp(activity, 1), 0x777E6373);
        root.setBackground(glass);
        View handle = new View(activity);
        handle.setBackground(BuddyTheme.round(0x668F929E, 0, dp(activity, 8), 0));
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(dp(activity, 40), dp(activity, 4));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.bottomMargin = dp(activity, 16);
        root.addView(handle, handleParams);
        TextView title = new TextView(activity);
        title.setText(assistant ? "HEROESGPT" : AppLocale.t(activity, "Your message", "رسالتك"));
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setPadding(dp(activity, 4), 0, dp(activity, 4), dp(activity, 12));
        root.addView(title);
        addAction(activity, root, "📋", AppLocale.t(activity, "Copy", "نسخ"), dialog, copy);
        addAction(activity, root, "🔊", AppLocale.t(activity, "Read aloud", "قراءة بصوت عالٍ"), dialog, speak);
        if (canRegenerate) addAction(activity, root, "↻", AppLocale.t(activity, "Regenerate", "إعادة التوليد"), dialog, regenerate);
        addAction(activity, root, "×", AppLocale.t(activity, "Close", "إغلاق"), dialog, null);
        dialog.setContentView(root);
        dialog.root = root;
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.55f);
            if (Build.VERSION.SDK_INT >= 31) window.setBackgroundBlurRadius(dp(activity, 24));
        }
        ValueAnimator colors = ValueAnimator.ofFloat(0f, 1f);
        colors.setDuration(7000);
        colors.setRepeatCount(ValueAnimator.INFINITE);
        colors.setRepeatMode(ValueAnimator.REVERSE);
        ArgbEvaluator evaluator = new ArgbEvaluator();
        colors.addUpdateListener(animation -> {
            float fraction = (Float) animation.getAnimatedValue();
            glass.setColors(new int[]{(Integer) evaluator.evaluate(fraction, 0xF0201B27, 0xF02B2021),
                    (Integer) evaluator.evaluate(fraction, 0xF00D101B, 0xF0101927)});
        });
        dialog.setOnDismissListener(ignored -> { colors.cancel(); root.animate().cancel(); });
        dialog.show();
        if (window != null) {
            window.setGravity(Gravity.BOTTOM);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        root.setAlpha(0f); root.setScaleX(.96f); root.setScaleY(.96f); root.setTranslationY(dp(activity, 16));
        root.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setInterpolator(new DecelerateInterpolator()).setDuration(220).start();
        colors.start();
        return dialog;
    }
    static void dismissNow(Dialog dialog) {
        if (dialog instanceof AnimatedDialog) ((AnimatedDialog) dialog).dismissNow();
        else if (dialog != null) dialog.dismiss();
    }
    private static final class AnimatedDialog extends Dialog {
        View root;
        boolean closing;
        AnimatedDialog(Activity activity) { super(activity); }
        @Override public void dismiss() {
            if (closing) return;
            if (root == null || !isShowing()) { super.dismiss(); return; }
            closing = true;
            root.animate().cancel();
            root.animate().alpha(0f).scaleX(.97f).scaleY(.97f).setDuration(140)
                    .withEndAction(this::dismissNow).start();
        }
        void dismissNow() { if (root != null) root.animate().cancel(); super.dismiss(); }
    }
    private static void addAction(Activity a, LinearLayout root, String icon, String label, Dialog dialog, Runnable action) {
        TextView button = new TextView(a);
        button.setText(icon + "   " + label);
        button.setTextColor(0xFFF8F6F6);
        button.setTextSize(15);
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setPadding(dp(a, 16), 0, dp(a, 16), 0);
        button.setBackground(BuddyTheme.round(0x552C2A35, 0x445E5A68, dp(a, 14), dp(a, 1)));
        button.setClickable(true);
        button.setFocusable(true);
        button.setContentDescription(label);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 52));
        lp.bottomMargin = dp(a, 8);
        root.addView(button, lp);
        button.setOnClickListener(v -> {
            if (dialog instanceof AnimatedDialog && ((AnimatedDialog) dialog).closing) return;
            dialog.dismiss();
            if (action != null && !a.isFinishing() && !a.isDestroyed()) action.run();
        });
    }
    private static int dp(Activity a, float v) { return BuddyTheme.dp(a, v); }
}
