package com.heroes.gpt;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.Set;

/**
 * v28 — the "Plan" card of an assistant message: a header with "N of M complete" and the steps
 * below it. A finished step is struck through with a green check, the running step pulses, the
 * rest wait with an empty ring. The header folds the list.
 */
public final class PlanCardView {

    private static final int GREEN = 0xFF22C55E;

    private PlanCardView() { }

    /**
     * Shows {@code plan} inside {@code host}, or hides the host when there is no plan.
     *
     * @param collapsed keys of folded cards; {@code key} is added or removed when the header is tapped
     * @param onToggle  run after the fold state changed (usually {@code notifyDataSetChanged})
     */
    public static void bind(LinearLayout host, PlanParser.Plan plan, final String key,
                            final Set<String> collapsed, final Runnable onToggle) {
        if (host == null) return;
        if (plan == null || plan.total() == 0) {
            if (host.getChildCount() > 0) host.removeAllViews();
            host.setTag(null);
            host.setVisibility(View.GONE);
            return;
        }
        Context c = host.getContext();
        boolean folded = collapsed != null && collapsed.contains(key);
        boolean light = BuddyTheme.isLight(c);

        // A streaming row is re-bound many times a second: rebuild only when something changed.
        StringBuilder sig = new StringBuilder(key).append(folded ? "|f|" : "|o|")
                .append(light ? 'l' : 'd').append(BuddyTheme.accent(c)).append('|');
        for (PlanParser.Step s : plan.steps) sig.append(s.state).append(s.title.hashCode()).append(',');
        sig.append('|').append(plan.activeDetail == null ? "" : plan.activeDetail);
        String signature = sig.toString();
        host.setVisibility(View.VISIBLE);
        if (signature.equals(host.getTag())) return;
        host.setTag(signature);
        host.removeAllViews();

        int text = BuddyTheme.text(c);
        int dim = BuddyTheme.textDim(c);
        int faint = BuddyTheme.textFaint(c);
        int accent = BuddyTheme.accent(c);
        int d = Math.max(1, BuddyTheme.dp(c, 1));

        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(BuddyTheme.round(
                BuddyTheme.withAlpha(BuddyTheme.surface(c), light ? 236 : 208),
                BuddyTheme.withAlpha(BuddyTheme.border(c), 220), BuddyTheme.dp(c, 16), d));
        card.setPadding(BuddyTheme.dp(c, 14), BuddyTheme.dp(c, 10), BuddyTheme.dp(c, 14), folded ? BuddyTheme.dp(c, 10) : BuddyTheme.dp(c, 12));

        LinearLayout header = new LinearLayout(c);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(BuddyTheme.dp(c, 34));

        TextView icon = new TextView(c);
        icon.setText("☰");
        icon.setTextColor(dim);
        icon.setTextSize(15f);
        header.addView(icon);

        TextView title = new TextView(c);
        title.setText(AppLocale.t(c, "Plan & agent progress · HEROES AGENTS",
                "الخطة وتقدم الوكلاء · HEROES AGENTS"));
        title.setTextColor(text);
        title.setTextSize(13f);
        title.setTypeface(BuddyTheme.sansBold(c));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(BuddyTheme.dp(c, 8));
        header.addView(title, tlp);

        int done = plan.completed();
        TextView chevron = new TextView(c);
        chevron.setText(folded ? "⌄" : "⌃");
        chevron.setTextColor(dim);
        chevron.setTextSize(15f);
        chevron.setPadding(BuddyTheme.dp(c, 8), 0, 0, 0);
        header.addView(chevron);

        header.setClickable(true);
        header.setContentDescription(AppLocale.t(c, "Plan, tap to fold or unfold", "الخطة، اضغط للطي أو الفتح"));
        header.setOnClickListener(v -> {
            if (collapsed == null) return;
            if (collapsed.contains(key)) collapsed.remove(key);
            else collapsed.add(key);
            if (onToggle != null) onToggle.run();
        });
        card.addView(header);

        TextView summary = new TextView(c);
        summary.setText(AppLocale.isArabic(c)
                ? (plan.completedPercent() + "% · اكتمل " + done + " من " + plan.total() + " خطوات")
                : (plan.completedPercent() + "% · " + done + " of " + plan.total() + " steps complete"));
        summary.setTextColor(plan.isComplete() ? GREEN : dim);
        summary.setTextSize(12f);
        summary.setPadding(0, BuddyTheme.dp(c, 4), 0, BuddyTheme.dp(c, 4));
        card.addView(summary);
        card.addView(progress(c, plan.completedPercent(), false, accent),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, BuddyTheme.dp(c, 5)));

        if (!folded) {
            for (PlanParser.Step s : plan.steps) {
                LinearLayout row = new LinearLayout(c);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.TOP);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = BuddyTheme.dp(c, 9);

                StepDot dot = new StepDot(c, s.state, s.state == PlanParser.ACTIVE ? accent : faint);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(BuddyTheme.dp(c, 20), BuddyTheme.dp(c, 20));
                dlp.topMargin = d;
                row.addView(dot, dlp);

                LinearLayout stepBody = new LinearLayout(c);
                stepBody.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                vlp.setMarginStart(BuddyTheme.dp(c, 10));
                row.addView(stepBody, vlp);

                LinearLayout labelRow = new LinearLayout(c);
                labelRow.setGravity(Gravity.TOP);
                TextView tv = new TextView(c);
                tv.setText(s.title);
                tv.setTextSize(14f);
                tv.setLineSpacing(BuddyTheme.dp(c, 2), 1f);
                if (s.state == PlanParser.DONE) {
                    tv.setTextColor(faint);
                    tv.setPaintFlags(tv.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                } else if (s.state == PlanParser.ACTIVE) {
                    tv.setTextColor(text);
                    tv.setTypeface(BuddyTheme.sansBold(c));
                } else {
                    tv.setTextColor(BuddyTheme.blend(text, dim, 0.35f));
                }
                labelRow.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView amount = new TextView(c);
                amount.setText(s.state == PlanParser.DONE ? "100%" : s.state == PlanParser.ACTIVE
                        ? AppLocale.t(c, "In progress", "جارية") : "0%");
                amount.setTextColor(s.state == PlanParser.ACTIVE ? accent : dim);
                amount.setTextSize(11f);
                amount.setPadding(BuddyTheme.dp(c, 8), 0, 0, 0);
                labelRow.addView(amount);
                stepBody.addView(labelRow);
                LinearLayout.LayoutParams barLayout = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, BuddyTheme.dp(c, 4));
                barLayout.topMargin = BuddyTheme.dp(c, 4);
                stepBody.addView(progress(c, s.state == PlanParser.DONE ? 100 : 0,
                        s.state == PlanParser.ACTIVE, s.state == PlanParser.DONE ? GREEN : accent), barLayout);
                if (s.state == PlanParser.ACTIVE && plan.activeDetail != null
                        && !plan.activeDetail.trim().isEmpty()) {
                    TextView detail = new TextView(c);
                    detail.setText(plan.activeDetail);
                    detail.setTextSize(11f);
                    detail.setTextColor(dim);
                    detail.setPadding(0, BuddyTheme.dp(c, 4), 0, 0);
                    stepBody.addView(detail);
                }
                card.addView(row, rlp);
            }
        }

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = BuddyTheme.dp(c, 8);
        host.addView(card, clp);
    }

    /** Active steps are indeterminate: we do not invent a percentage. */
    private static ProgressBar progress(Context c, int percent, boolean indeterminate, int color) {
        ProgressBar bar = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(indeterminate);
        if (indeterminate) bar.setIndeterminateTintList(ColorStateList.valueOf(color));
        else {
            bar.setProgressTintList(ColorStateList.valueOf(color));
            bar.setProgress(percent);
        }
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return bar;
    }

    /** The state mark of one step. */
    private static final class StepDot extends View {
        private final int state;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path check = new Path();
        private final int ringColor;
        private ObjectAnimator pulse;

        StepDot(Context c, int state, int ringColor) {
            super(c);
            this.state = state;
            this.ringColor = ringColor;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (state == PlanParser.ACTIVE && pulse == null) {
                pulse = ObjectAnimator.ofFloat(this, View.ALPHA, 1f, 0.4f);
                pulse.setDuration(720L);
                pulse.setRepeatCount(ValueAnimator.INFINITE);
                pulse.setRepeatMode(ValueAnimator.REVERSE);
                pulse.start();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            if (pulse != null) { pulse.cancel(); pulse = null; }
            setAlpha(1f);
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float stroke = Math.max(1.5f, w * 0.085f);
            float r = Math.min(w, h) / 2f - stroke;
            if (state == PlanParser.DONE) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(GREEN);
                canvas.drawCircle(cx, cy, r + stroke * 0.5f, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(stroke * 1.25f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setColor(0xFFFFFFFF);
                check.reset();
                check.moveTo(cx - r * 0.45f, cy + r * 0.02f);
                check.lineTo(cx - r * 0.10f, cy + r * 0.36f);
                check.lineTo(cx + r * 0.48f, cy - r * 0.30f);
                canvas.drawPath(check, paint);
            } else {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(stroke);
                paint.setColor(ringColor);
                canvas.drawCircle(cx, cy, r, paint);
                if (state == PlanParser.ACTIVE) {
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(cx, cy, r * 0.42f, paint);
                }
            }
        }
    }
}
