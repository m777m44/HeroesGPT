package com.heroes.gpt;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * HEROESGPT v17.0.0 — The Parchment Scroll Code Panel (📜).
 * <p>
 * Luxury folded/unfolded code artifact widget featuring:
 * <ul>
 *   <li><b>Folded State:</b> Sculpted glowing parchment scroll emblem ({@link ScrollIconView} + 📜)
 *       with warm antique-gold / terracotta-coral aura glow on deep obsidian {@code #07070B}.</li>
 *   <li><b>Opening Animation (~820ms, 60fps in-place, zero ListView flicker):</b>
 *       Scroll smoothly unfolds downward from gilded top/bottom rollers while code text
 *       fades in, shatters into 24 glowing fragments + floating dust motes (matching the
 *       "M" thinking animation), and magnetically reassembles into razor-sharp legible code.</li>
 *   <li><b>Live Animated Code Text:</b> Driven by {@link ChromaCodeView}'s seamless diagonal
 *       luxury palette shader (neon cyan, velvet purple, champagne gold, coral, rose quartz).</li>
 *   <li><b>Closing Animation (~600ms, 60fps exact reverse):</b>
 *       Live code shatters into glowing fragments, fades out gracefully, and folds the
 *       parchment scroll smoothly back up into its compact glowing header.</li>
 * </ul>
 */
public final class ParchmentCodePanel {

    public interface Actions {
        void onExpandChanged(String artifactId, boolean expanded);
        void onCopy(CodeArtifacts.Artifact art, TextView copyBtn);
        void onEmulator(CodeArtifacts.Artifact art);
        void onEdit(CodeArtifacts.Artifact art);
        void onOpenFull(CodeArtifacts.Artifact art);
        void onDismiss(CodeArtifacts.Artifact art);
    }

    private ParchmentCodePanel() {}

    /**
     * Builds a complete luxury Parchment Scroll card for a single {@link CodeArtifacts.Artifact}.
     */
    public static LinearLayout create(Context ctx,
                                      CodeArtifacts.Artifact art,
                                      boolean initiallyExpanded,
                                      Actions actions) {
        final float d = ctx.getResources().getDisplayMetrics().density;
        final int stroke = Math.max(1, Math.round(d));
        final boolean light = BuddyTheme.isLight(ctx);
        final int acc = BuddyTheme.accent(ctx);
        final int acc2 = BuddyTheme.accent2(ctx);
        final int okCol = BuddyTheme.ok(ctx);
        final int dangerCol = BuddyTheme.danger(ctx);
        final int textCol = BuddyTheme.text(ctx);
        final int dimCol = BuddyTheme.textDim(ctx);
        final int faintCol = BuddyTheme.textFaint(ctx);
        final int surf = BuddyTheme.surface(ctx);
        final int surf2 = BuddyTheme.surface2(ctx);
        final int border = BuddyTheme.border(ctx);
        final int goldRim = light ? 0xFFB87B3E : 0xFFF2B880;
        final int parchmentTop = light ? 0xFFF9F4EC : 0xFF131119;
        final int parchmentBot = light ? 0xFFF1E8DA : 0xFF0A0A11;
        final int deepCodeBg = light ? 0xFFFDFBF7 : 0xFF07070B;
        final int pillR = dp(d, 99);

        final boolean[] expanded = {initiallyExpanded};
        final ValueAnimator[] activeAnim = {null};

        final LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClipToPadding(false);
        card.setElevation(dp(d, initiallyExpanded ? 5 : 2));
        applyCardRim(card, parchmentTop, parchmentBot, acc, goldRim, border, initiallyExpanded, dp(d, 16), stroke);

        // Top gilded scroll cap hairline
        View topCap = new View(ctx);
        GradientDrawable capGrad = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.TRANSPARENT,
                        BuddyTheme.withAlpha(goldRim, initiallyExpanded ? 185 : 95),
                        BuddyTheme.withAlpha(acc, initiallyExpanded ? 210 : 120),
                        BuddyTheme.withAlpha(goldRim, initiallyExpanded ? 185 : 95),
                        Color.TRANSPARENT});
        topCap.setBackground(capGrad);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(2, Math.round(1.6f * d)));
        tclp.setMargins(dp(d, 18), 0, dp(d, 18), 0);
        card.addView(topCap, tclp);

        // ===== Header row (LTR): [Glowing Parchment Scroll Icon] [Filename + Lang + Meta] [Chevron] [✕] =====
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        hdr.setPadding(dp(d, 10), dp(d, 9), dp(d, 9), dp(d, 7));

        final ScrollIconView scrollIcon = new ScrollIconView(ctx);
        scrollIcon.setContentDescription("\uD83D\uDCDC Code scroll " + art.fileName);
        scrollIcon.setOpenProgress(initiallyExpanded ? 1f : 0f);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(d, 38), dp(d, 38));
        hdr.addView(scrollIcon, icLp);

        LinearLayout infoCol = new LinearLayout(ctx);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.leftMargin = dp(d, 9);
        ilp.rightMargin = dp(d, 6);
        infoCol.setLayoutParams(ilp);

        LinearLayout titleLine = new LinearLayout(ctx);
        titleLine.setOrientation(LinearLayout.HORIZONTAL);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);
        titleLine.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        TextView langBadge = new TextView(ctx);
        langBadge.setText(art.language);
        langBadge.setTextColor(0xFFFFFFFF);
        langBadge.setTextSize(8.8f);
        langBadge.setTypeface(BuddyTheme.mono(ctx), Typeface.BOLD);
        langBadge.setPadding(dp(d, 6), dp(d, 2), dp(d, 6), dp(d, 2));
        langBadge.setBackground(BuddyTheme.gradientRound(
                art.badgeColor, BuddyTheme.blend(art.badgeColor, 0xFF000000, 0.25f),
                0, dp(d, 6), 0));
        titleLine.addView(langBadge);

        TextView nameTv = new TextView(ctx);
        nameTv.setText(CodeArtifacts.shortName(art.fileName));
        nameTv.setTextColor(textCol);
        nameTv.setTextSize(12.6f);
        nameTv.setTypeface(BuddyTheme.mono(ctx), Typeface.BOLD);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nlp.leftMargin = dp(d, 7);
        titleLine.addView(nameTv, nlp);
        infoCol.addView(titleLine);

        final String szStr = art.sizeBytes >= 1024
                ? String.format(Locale.US, "%.1f KB", art.sizeBytes / 1024.0)
                : (art.sizeBytes + " B");
        final TextView statsTv = new TextView(ctx);
        statsTv.setText(statsLabel(art.lines, szStr, initiallyExpanded));
        statsTv.setTextColor(BuddyTheme.blend(faintCol, goldRim, initiallyExpanded ? 0.45f : 0.20f));
        statsTv.setTextSize(9.6f);
        statsTv.setSingleLine(true);
        statsTv.setEllipsize(TextUtils.TruncateAt.END);
        statsTv.setPadding(0, dp(d, 2), 0, 0);
        infoCol.addView(statsTv);
        hdr.addView(infoCol);

        // Animated fold/unfold chevron badge
        final TextView chevTv = new TextView(ctx);
        chevTv.setText("▾");
        chevTv.setTextColor(goldRim);
        chevTv.setTextSize(13f);
        chevTv.setGravity(Gravity.CENTER);
        chevTv.setRotation(initiallyExpanded ? 180f : 0f);
        chevTv.setBackground(BuddyTheme.round(
                BuddyTheme.withAlpha(goldRim, 22),
                BuddyTheme.withAlpha(goldRim, 85), pillR, stroke));
        LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(dp(d, 26), dp(d, 26));
        chLp.rightMargin = dp(d, 5);
        hdr.addView(chevTv, chLp);

        // Dismiss X button
        TextView closeBtn = new TextView(ctx);
        closeBtn.setText("✕");
        closeBtn.setTextColor(dangerCol);
        closeBtn.setTextSize(11.5f);
        closeBtn.setTypeface(null, Typeface.BOLD);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setContentDescription("Remove file " + art.fileName);
        closeBtn.setBackground(BuddyTheme.round(
                BuddyTheme.withAlpha(dangerCol, 24),
                BuddyTheme.withAlpha(dangerCol, 85), pillR, stroke));
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(dp(d, 26), dp(d, 26));
        closeBtn.setLayoutParams(xlp);
        BuddyTheme.attachInteractive(closeBtn, 0.90f);
        closeBtn.setOnClickListener(v -> {
            if (activeAnim[0] != null) activeAnim[0].cancel();
            if (actions != null) actions.onDismiss(art);
        });
        hdr.addView(closeBtn);
        card.addView(hdr);

        // ===== Sleek Scrollable Action Pill Strip (diverse luxury badges + micro-interactions) =====
        HorizontalScrollView actScroll = new HorizontalScrollView(ctx);
        actScroll.setHorizontalScrollBarEnabled(false);
        actScroll.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout actStrip = new LinearLayout(ctx);
        actStrip.setOrientation(LinearLayout.HORIZONTAL);
        actStrip.setGravity(Gravity.CENTER_VERTICAL);
        actStrip.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        actStrip.setPadding(dp(d, 10), 0, dp(d, 10), dp(d, 8));

        final String lblFold = AppLocale.t(ctx, "\uD83D\uDCDC Fold Scroll", "\uD83D\uDCDC طي اللفافة");
        final String lblUnfold = AppLocale.t(ctx, "\uD83D\uDCDC Unfold Scroll", "\uD83D\uDCDC فتح اللفافة");
        final String lblChromaOn = AppLocale.t(ctx, "✨ Chroma", "✨ ألوان");
        final String lblChromaOff = AppLocale.t(ctx, "◻ Static", "◻ ثابت");

        final TextView btnToggle = makePill(ctx, d,
                initiallyExpanded ? lblFold : lblUnfold,
                BuddyTheme.withAlpha(goldRim, initiallyExpanded ? 42 : 26),
                BuddyTheme.withAlpha(goldRim, 130),
                goldRim, pillR, stroke);
        actStrip.addView(btnToggle);
        actStrip.addView(hSpacer(ctx, dp(d, 5)));

        final TextView btnCopy = makePill(ctx, d, AppLocale.t(ctx, "📋 Copy", "📋 نسخ"),
                surf2, border, dimCol, pillR, stroke);
        btnCopy.setOnClickListener(v -> {
            if (actions != null) actions.onCopy(art, btnCopy);
        });
        actStrip.addView(btnCopy);
        actStrip.addView(hSpacer(ctx, dp(d, 5)));

        TextView btnOpen = makePill(ctx, d,
                art.previewable
                        ? AppLocale.t(ctx, "📱 Preview", "📱 محاكي")
                        : AppLocale.t(ctx, "✏ Edit", "✏ تعديل"),
                BuddyTheme.withAlpha(acc, 30),
                BuddyTheme.withAlpha(acc, 125),
                acc, pillR, stroke);
        btnOpen.setOnClickListener(v -> {
            if (actions != null) {
                if (art.previewable) actions.onEmulator(art);
                else actions.onEdit(art);
            }
        });
        actStrip.addView(btnOpen);
        actStrip.addView(hSpacer(ctx, dp(d, 5)));

        TextView btnEdit = makePill(ctx, d,
                art.previewable
                        ? AppLocale.t(ctx, "✏ Edit", "✏ تعديل")
                        : AppLocale.t(ctx, "▶ Run", "▶ تشغيل"),
                BuddyTheme.withAlpha(okCol, 24),
                BuddyTheme.withAlpha(okCol, 115),
                okCol, pillR, stroke);
        btnEdit.setOnClickListener(v -> {
            if (actions != null) {
                if (art.previewable) actions.onEdit(art);
                else actions.onEmulator(art);
            }
        });
        actStrip.addView(btnEdit);

        final TextView btnChroma = makePill(ctx, d, lblChromaOn,
                BuddyTheme.withAlpha(0xFF67E8F9, 26),
                BuddyTheme.withAlpha(0xFFC084FC, 125),
                light ? 0xFF6D28D9 : 0xFF67E8F9, pillR, stroke);
        btnChroma.setVisibility(initiallyExpanded ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams cplp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(d, 26));
        cplp.leftMargin = dp(d, 5);
        actStrip.addView(btnChroma, cplp);

        actScroll.addView(actStrip);
        card.addView(actScroll);

        // ===== Animated Unfolding Parchment Body (clipped frame for silky 60fps unroll/fold!) =====
        final FrameLayout scrollBodyHost = new FrameLayout(ctx);
        scrollBodyHost.setClipChildren(true);
        scrollBodyHost.setClipToPadding(true);

        final LinearLayout parchmentSheet = new LinearLayout(ctx);
        parchmentSheet.setOrientation(LinearLayout.VERTICAL);

        // Upper sculpted parchment roller rod
        View topRoller = new View(ctx);
        topRoller.setBackground(makeRollerDrawable(goldRim, acc, d));
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(d, 4));
        trLp.setMargins(dp(d, 8), 0, dp(d, 8), 0);
        parchmentSheet.addView(topRoller, trLp);

        // Deep obsidian code interior containing ChromaCodeView
        final ChromaCodeView chromaView = new ChromaCodeView(ctx);
        chromaView.setFocusable(true);
        chromaView.setClickable(true);
        chromaView.setCode(art.content == null ? "" : art.content, 95);
        chromaView.setChromaEnabled(true);
        chromaView.setActive(initiallyExpanded);
        chromaView.setTransitionState(0f, initiallyExpanded ? 1f : 0f, 0f);

        final int maxBodyH = dp(d, 310);
        final int codeContentH = chromaView.getEstimatedHeightPx();
        final int viewportH = Math.min(maxBodyH, Math.max(dp(d, 54), codeContentH));

        FrameLayout codeWell = new FrameLayout(ctx);
        codeWell.setBackground(BuddyTheme.round(
                deepCodeBg, BuddyTheme.withAlpha(goldRim, light ? 75 : 58), dp(d, 10), stroke));
        LinearLayout.LayoutParams wellLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, viewportH);
        wellLp.setMargins(dp(d, 8), dp(d, 4), dp(d, 8), dp(d, 4));

        HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(true);
        hsv.setFillViewport(true);
        hsv.addView(chromaView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (codeContentH > maxBodyH) {
            ScrollView vsv = new ScrollView(ctx);
            vsv.setVerticalScrollBarEnabled(true);
            vsv.setNestedScrollingEnabled(true);
            vsv.addView(hsv, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            codeWell.addView(vsv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            codeWell.addView(hsv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        parchmentSheet.addView(codeWell, wellLp);

        // Optional footer bar when truncated (or open full-screen parchment editor)
        int extraFooterH = 0;
        if (chromaView.isTruncated()) {
            TextView fullBtn = new TextView(ctx);
            fullBtn.setText(AppLocale.t(ctx,
                    "📜 Open full file (+" + chromaView.getRemainingLines() + " lines) · Live preview & edit ↗",
                    "📜 فتح الملف كاملاً (+" + chromaView.getRemainingLines() + " سطر) · معاينة وتعديل حي ↗"));
            fullBtn.setTextColor(acc2);
            fullBtn.setTextSize(10.6f);
            fullBtn.setTypeface(BuddyTheme.sansBold(ctx), Typeface.BOLD);
            fullBtn.setGravity(Gravity.CENTER);
            fullBtn.setBackground(BuddyTheme.round(
                    BuddyTheme.withAlpha(acc, 20),
                    BuddyTheme.withAlpha(goldRim, 72), dp(d, 9), stroke));
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(d, 30));
            flp.setMargins(dp(d, 8), dp(d, 2), dp(d, 8), dp(d, 4));
            BuddyTheme.attachInteractive(fullBtn, 0.97f);
            fullBtn.setOnClickListener(v -> {
                if (actions != null) actions.onOpenFull(art);
            });
            parchmentSheet.addView(fullBtn, flp);
            extraFooterH = dp(d, 36);
        }

        // Lower sculpted parchment roller rod (glides down on unfold, up on fold!)
        View botRoller = new View(ctx);
        botRoller.setBackground(makeRollerDrawable(goldRim, acc, d));
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(d, 4));
        brLp.setMargins(dp(d, 8), 0, dp(d, 8), dp(d, 8));
        parchmentSheet.addView(botRoller, brLp);

        final int fullSheetH = viewportH + extraFooterH + dp(d, 24);
        scrollBodyHost.addView(parchmentSheet, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, fullSheetH));

        LinearLayout.LayoutParams hostLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, initiallyExpanded ? fullSheetH : 0);
        scrollBodyHost.setLayoutParams(hostLp);
        scrollBodyHost.setVisibility(initiallyExpanded ? View.VISIBLE : View.GONE);
        card.addView(scrollBodyHost);

        // Chroma toggle pill handler
        btnChroma.setOnClickListener(v -> {
            boolean next = !chromaView.isChromaEnabled();
            chromaView.setChromaEnabled(next);
            btnChroma.setText(next ? lblChromaOn : lblChromaOff);
            btnChroma.setTextColor(next ? (light ? 0xFF6D28D9 : 0xFF67E8F9) : dimCol);
            btnChroma.setBackground(BuddyTheme.round(
                    next ? BuddyTheme.withAlpha(0xFF67E8F9, 26) : surf2,
                    next ? BuddyTheme.withAlpha(0xFFC084FC, 125) : border,
                    pillR, stroke));
        });

        // ===== In-Place 60fps Open / Close Parchment + Shatter / Reassemble Choreographer =====
        final Runnable toggleAction = () -> {
            if (activeAnim[0] != null) {
                activeAnim[0].cancel();
                activeAnim[0] = null;
            }
            final boolean opening = !expanded[0];
            expanded[0] = opening;
            if (actions != null) actions.onExpandChanged(art.id, opening);

            statsTv.setText(statsLabel(art.lines, szStr, opening));
            btnToggle.setText(opening ? lblFold : lblUnfold);
            btnToggle.setBackground(BuddyTheme.round(
                    BuddyTheme.withAlpha(goldRim, opening ? 42 : 26),
                    BuddyTheme.withAlpha(goldRim, opening ? 175 : 130), pillR, stroke));
            applyCardRim(card, parchmentTop, parchmentBot, acc, goldRim, border, opening, dp(d, 16), stroke);
            card.setElevation(dp(d, opening ? 5 : 2));
            btnChroma.setVisibility(opening ? View.VISIBLE : View.GONE);

            if (opening) {
                // OPENING: Unfold scroll -> fade in text -> shatter into glowing fragments -> reassemble!
                scrollBodyHost.setVisibility(View.VISIBLE);
                chromaView.setActive(true);
                chromaView.prepareShatterSnapshot();
                chromaView.setTransitionState(0.15f, 0f, 0f);

                ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
                va.setDuration(820L);
                va.setInterpolator(new LinearInterpolator());
                va.addUpdateListener(anim -> {
                    float t = (float) anim.getAnimatedValue();
                    // Smooth unroll height completes swiftly in 0..0.42
                    float unroll = ThinkingView.smootherStep(Math.min(1f, t / 0.42f));
                    ViewGroup.LayoutParams lp = scrollBodyHost.getLayoutParams();
                    lp.height = Math.max(1, Math.round(fullSheetH * unroll));
                    scrollBodyHost.setLayoutParams(lp);
                    scrollIcon.setOpenProgress(unroll);
                    chevTv.setRotation(180f * unroll);

                    // Choreography: fade in (0.08..0.28) -> shatter peak (0.20..0.48) -> magnetic reassemble (0.48..0.92)
                    float alpha;
                    if (t < 0.08f) alpha = 0f;
                    else if (t < 0.28f) alpha = ThinkingView.smootherStep((t - 0.08f) / 0.20f) * 0.90f;
                    else if (t < 0.50f) alpha = 0.90f - 0.24f * (float) Math.sin(((t - 0.28f) / 0.22f) * Math.PI);
                    else alpha = 0.90f + 0.10f * ThinkingView.smootherStep((t - 0.50f) / 0.35f);

                    float shatter;
                    if (t < 0.16f) {
                        shatter = 0.08f * (t / 0.16f);
                    } else if (t < 0.46f) {
                        shatter = 0.08f + 0.86f * ThinkingView.smootherStep((t - 0.16f) / 0.30f);
                    } else if (t < 0.92f) {
                        shatter = 0.94f * (1f - ThinkingView.smootherStep((t - 0.46f) / 0.46f));
                    } else {
                        shatter = 0f;
                    }

                    float lockGlow = 0f;
                    if (t >= 0.82f) {
                        lockGlow = (float) Math.sin(((t - 0.82f) / 0.18f) * Math.PI);
                    }
                    chromaView.setTransitionState(shatter, alpha, lockGlow);
                });
                va.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) {
                        ViewGroup.LayoutParams lp = scrollBodyHost.getLayoutParams();
                        lp.height = fullSheetH;
                        scrollBodyHost.setLayoutParams(lp);
                        scrollIcon.setOpenProgress(1f);
                        chevTv.setRotation(180f);
                        chromaView.setTransitionState(0f, 1f, 0f);
                        chromaView.setActive(true);
                        activeAnim[0] = null;
                    }
                });
                activeAnim[0] = va;
                va.start();
            } else {
                // CLOSING (exact reverse): Shatter -> fade out -> fold parchment scroll back up!
                chromaView.prepareShatterSnapshot();
                final int startH = Math.max(scrollBodyHost.getHeight(), 1);
                ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
                va.setDuration(600L);
                va.setInterpolator(new LinearInterpolator());
                va.addUpdateListener(anim -> {
                    float t = (float) anim.getAnimatedValue();
                    // 0.00..0.46: Shatter outward into glowing drifting fragments
                    float shatter = ThinkingView.smootherStep(Math.min(1f, t / 0.46f));
                    // 0.28..0.68: Graceful fade out of drifting shards
                    float alpha;
                    if (t < 0.28f) alpha = 1f;
                    else if (t < 0.68f) alpha = 1f - ThinkingView.smootherStep((t - 0.28f) / 0.40f);
                    else alpha = 0f;
                    chromaView.setTransitionState(shatter, alpha, 0f);

                    // 0.44..1.00: Smooth fold back up into compact glowing scroll
                    float fold = t < 0.44f ? 0f : ThinkingView.smootherStep((t - 0.44f) / 0.56f);
                    float openP = 1f - fold;
                    ViewGroup.LayoutParams lp = scrollBodyHost.getLayoutParams();
                    lp.height = Math.max(0, Math.round(startH * openP));
                    scrollBodyHost.setLayoutParams(lp);
                    scrollIcon.setOpenProgress(openP);
                    chevTv.setRotation(180f * openP);
                });
                va.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) {
                        chromaView.setActive(false);
                        chromaView.setTransitionState(0f, 0f, 0f);
                        chromaView.releaseSnapshot();
                        scrollBodyHost.setVisibility(View.GONE);
                        ViewGroup.LayoutParams lp = scrollBodyHost.getLayoutParams();
                        lp.height = 0;
                        scrollBodyHost.setLayoutParams(lp);
                        scrollIcon.setOpenProgress(0f);
                        chevTv.setRotation(0f);
                        activeAnim[0] = null;
                    }
                });
                activeAnim[0] = va;
                va.start();
            }
        };

        hdr.setOnClickListener(v -> toggleAction.run());
        BuddyTheme.attachInteractive(hdr, 0.985f);
        btnToggle.setOnClickListener(v -> toggleAction.run());

        // Safe cleanup when ListView recycles/detaches
        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                if (expanded[0]) chromaView.setActive(true);
            }
            @Override public void onViewDetachedFromWindow(View v) {
                if (activeAnim[0] != null) {
                    activeAnim[0].cancel();
                    activeAnim[0] = null;
                }
                chromaView.setActive(false);
            }
        });

        // Suppressed unused variable warning (kept for subtle contrast harmony)
        if (surf == 0) card.setAlpha(1f);

        return card;
    }

    /** Formats a crisp live-streaming terminal card text without leaking raw JS/HTML code dumps. */
    public static String liveStreamingLabel(String fileName, int lines) {
        String clean = (fileName == null || fileName.trim().isEmpty()) ? "index.html" : CodeArtifacts.shortName(fileName);
        StringBuilder sb = new StringBuilder("● ● ●  TERMINAL\n$ heroes write ").append(clean);
        if (lines > 0) sb.append("  ·  ").append(lines).append(" سطر");
        sb.append(" …█");
        return sb.toString();
    }

    private static String statsLabel(int lines, String szStr, boolean isExpanded) {
        return lines + " سطر · " + szStr + (isExpanded ? " · \uD83D\uDCDC اضغط للطي" : " · \uD83D\uDCDC اضغط لفتح اللفافة");
    }

    private static void applyCardRim(View card, int topCol, int botCol, int acc, int goldRim,
                                     int border, boolean expanded, int radius, int stroke) {
        int rim = expanded
                ? BuddyTheme.withAlpha(goldRim, 175)
                : BuddyTheme.blend(border, BuddyTheme.withAlpha(acc, 140), 0.42f);
        card.setBackground(BuddyTheme.cardGradient(topCol, botCol, rim, radius, stroke));
    }

    private static GradientDrawable makeRollerDrawable(int goldRim, int acc, float d) {
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{
                        BuddyTheme.withAlpha(acc, 160),
                        BuddyTheme.withAlpha(goldRim, 235),
                        0xFFF7EFE6,
                        BuddyTheme.withAlpha(goldRim, 235),
                        BuddyTheme.withAlpha(acc, 160)
                });
        gd.setCornerRadius(2.5f * d);
        return gd;
    }

    private static TextView makePill(Context ctx, float d, String label, int bg, int strokeCol,
                                     int textCol, int pillR, int stroke) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(textCol);
        tv.setTextSize(10.0f);
        tv.setTypeface(BuddyTheme.sansBold(ctx), Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setPadding(dp(d, 9), 0, dp(d, 9), 0);
        tv.setBackground(BuddyTheme.round(bg, strokeCol, pillR, stroke));
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(d, 26)));
        BuddyTheme.attachInteractive(tv, 0.93f);
        return tv;
    }

    private static View hSpacer(Context ctx, int w) {
        View v = new View(ctx);
        v.setLayoutParams(new LinearLayout.LayoutParams(w, 1));
        return v;
    }

    private static int dp(float d, int v) {
        return Math.round(v * d);
    }

    /**
     * Custom vector-sculpted glowing Parchment Scroll emblem (📜).
     * Never suffers from missing emoji glyphs across Android API 26–34,
     * radiates a subtle warm coral-gold aura, and smoothly unrolls as {@code openProgress} 0 → 1.
     */
    public static final class ScrollIconView extends View {
        private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgeRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paperPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rollerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sealPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float openProgress = 0f;
        private float cachedSize = -1f;
        private int accentColor = 0xFFD77757;
        private int goldColor = 0xFFF2B880;
        private float d;

        public ScrollIconView(Context c) {
            super(c);
            d = getResources().getDisplayMetrics().density;
            accentColor = BuddyTheme.accent(c);
            badgePaint.setStyle(Paint.Style.FILL);
            badgePaint.setColor(BuddyTheme.isLight(c) ? 0xFFF3E9DA : 0xFF17141F);
            badgeRimPaint.setStyle(Paint.Style.STROKE);
            badgeRimPaint.setStrokeWidth(1.1f * d);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setStrokeWidth(1.25f * d);
            sealPaint.setStyle(Paint.Style.FILL);
        }

        public void setOpenProgress(float p) {
            this.openProgress = Math.max(0f, Math.min(1f, p));
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float r = Math.min(w, h) * 0.48f;

            if (Math.abs(cachedSize - r) > 0.25f) {
                cachedSize = r;
                haloPaint.setShader(new RadialGradient(
                        cx, cy, r * 1.15f,
                        new int[]{
                                BuddyTheme.withAlpha(goldColor, 115),
                                BuddyTheme.withAlpha(accentColor, 55),
                                Color.TRANSPARENT
                        },
                        new float[]{0f, 0.58f, 1f},
                        Shader.TileMode.CLAMP));
                paperPaint.setShader(new LinearGradient(
                        cx - r * 0.45f, cy - r * 0.5f, cx + r * 0.45f, cy + r * 0.5f,
                        new int[]{0xFFF9EEDB, 0xFFE8CFA4, 0xFFD8B580},
                        new float[]{0f, 0.55f, 1f},
                        Shader.TileMode.CLAMP));
                rollerPaint.setShader(new LinearGradient(
                        cx - r * 0.55f, cy, cx + r * 0.55f, cy,
                        new int[]{0xFF9C593B, 0xFFF2B880, 0xFFFFF4E0, 0xFFD77757, 0xFF8A4A2F},
                        new float[]{0f, 0.25f, 0.5f, 0.78f, 1f},
                        Shader.TileMode.CLAMP));
            }

            // Subtle ambient glow halo (brightens softly when unfolded)
            haloPaint.setAlpha((int) (130 + 115 * openProgress));
            canvas.drawCircle(cx, cy, r * 1.04f, haloPaint);

            // Soft squircle socket
            float pad = r * 0.14f;
            rect.set(cx - r + pad, cy - r + pad, cx + r - pad, cy + r - pad);
            canvas.drawRoundRect(rect, r * 0.42f, r * 0.42f, badgePaint);
            badgeRimPaint.setColor(BuddyTheme.withAlpha(
                    BuddyTheme.blend(accentColor, goldColor, 0.45f + 0.45f * openProgress),
                    (int) (110 + 115 * openProgress)));
            canvas.drawRoundRect(rect, r * 0.42f, r * 0.42f, badgeRimPaint);

            // Parchment scroll body smoothly stretches open vertically
            float bodyHalfH = r * (0.28f + 0.19f * openProgress);
            float bodyHalfW = r * (0.37f + 0.04f * openProgress);
            float rollerH = r * 0.15f;
            float rollerW = bodyHalfW + r * 0.13f;

            // Gentle tilt when folded, upright & proud when unfolded
            canvas.save();
            canvas.rotate(-7f * (1f - openProgress), cx, cy);

            // Paper sheet
            rect.set(cx - bodyHalfW, cy - bodyHalfH, cx + bodyHalfW, cy + bodyHalfH);
            canvas.drawRoundRect(rect, 1.8f * d, 1.8f * d, paperPaint);

            // Glowing ink script lines visible on parchment
            int inkCol = openProgress > 0.35f ? 0xFF2874A6 : 0xFF6E4730;
            linePaint.setColor(BuddyTheme.withAlpha(inkCol, (int) (130 + 95 * openProgress)));
            float lx = cx - bodyHalfW * 0.62f;
            float rx = cx + bodyHalfW * 0.62f;
            if (openProgress > 0.2f) {
                canvas.drawLine(lx, cy - bodyHalfH * 0.38f, rx * 0.99f, cy - bodyHalfH * 0.38f, linePaint);
                linePaint.setColor(BuddyTheme.withAlpha(0xFF7C3AED, (int) (185 * openProgress)));
                canvas.drawLine(lx, cy, cx + bodyHalfW * 0.38f, cy, linePaint);
                linePaint.setColor(BuddyTheme.withAlpha(accentColor, (int) (200 * openProgress)));
                canvas.drawLine(lx, cy + bodyHalfH * 0.38f, cx + bodyHalfW * 0.52f, cy + bodyHalfH * 0.38f, linePaint);
            } else {
                canvas.drawLine(lx, cy - bodyHalfH * 0.16f, rx, cy - bodyHalfH * 0.16f, linePaint);
                canvas.drawLine(lx, cy + bodyHalfH * 0.18f, cx + bodyHalfW * 0.22f, cy + bodyHalfH * 0.18f, linePaint);
            }

            // Top & bottom sculpted golden scroll rollers
            rect.set(cx - rollerW, cy - bodyHalfH - rollerH * 0.55f,
                    cx + rollerW, cy - bodyHalfH + rollerH * 0.55f);
            canvas.drawRoundRect(rect, rollerH * 0.55f, rollerH * 0.55f, rollerPaint);

            rect.set(cx - rollerW, cy + bodyHalfH - rollerH * 0.55f,
                    cx + rollerW, cy + bodyHalfH + rollerH * 0.55f);
            canvas.drawRoundRect(rect, rollerH * 0.55f, rollerH * 0.55f, rollerPaint);

            // Crimson-terracotta wax seal when folded (dissolves cleanly as scroll opens!)
            if (openProgress < 0.85f) {
                float sealA = 1f - (openProgress / 0.85f);
                sealPaint.setColor(BuddyTheme.withAlpha(accentColor, (int) (sealA * 245)));
                canvas.drawCircle(cx + bodyHalfW * 0.42f, cy + bodyHalfH * 0.08f,
                        r * 0.135f * (0.7f + 0.3f * sealA), sealPaint);
                sealPaint.setColor(BuddyTheme.withAlpha(0xFFFFF4E0, (int) (sealA * 185)));
                canvas.drawCircle(cx + bodyHalfW * 0.40f, cy + bodyHalfH * 0.04f,
                        r * 0.042f, sealPaint);
            }

            canvas.restore();
        }
    }
}
