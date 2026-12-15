package com.heroes.gpt;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Beautiful, smooth in-app OTA Update Prompt for HEROESGPT v16.0.0.
 *
 * Triggered automatically on startup when GitHub Releases API reports a newer version.
 * Supports downloading, SHA-256 + PackageArchiveInfo verification, Android 8+ unknown-sources
 * permission prompt, and direct one-tap installation right inside the modal!
 *
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class UpdatePromptSheet {

    private UpdatePromptSheet() {}

    public static void show(Activity act, Updater.Info info) {
        if (act == null || act.isFinishing() || info == null) return;

        final Handler ui = new Handler(Looper.getMainLooper());
        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        int bg = BuddyTheme.surfaceSolid(act);
        int bgDeep = BuddyTheme.bg(act);
        int s2 = BuddyTheme.surface2(act);
        int border = BuddyTheme.border(act);
        int text = BuddyTheme.text(act);
        int dim = BuddyTheme.textDim(act);
        int faint = BuddyTheme.textFaint(act);
        int acc = BuddyTheme.accent(act);
        int acc2 = BuddyTheme.accent2(act);
        int ok = BuddyTheme.ok(act);
        int st = BuddyTheme.dp(act, 1);

        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ThemeWrapper.panelPx(act, BuddyTheme.dp(act, 24), false));
        root.setPadding(BuddyTheme.dp(act, 18), BuddyTheme.dp(act, 16), BuddyTheme.dp(act, 18), BuddyTheme.dp(act, 16));

        // Badge row
        LinearLayout topRow = new LinearLayout(act);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        TextView pill = new TextView(act);
        pill.setText(AppLocale.t(act, "✦ UPDATE AVAILABLE", "✦ تحديث جديد متوفر"));
        pill.setTextColor(acc);
        pill.setTextSize(9.8f);
        pill.setLetterSpacing(AppLocale.isArabic(act) ? 0.02f : 0.11f);
        pill.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        pill.setPadding(BuddyTheme.dp(act, 9), BuddyTheme.dp(act, 4), BuddyTheme.dp(act, 9), BuddyTheme.dp(act, 4));
        pill.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(acc, 28), BuddyTheme.withAlpha(acc, 100), BuddyTheme.dp(act, 99), st));
        topRow.addView(pill);

        topRow.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1f));

        if (info.fileSizeBytes > 0) {
            // v52.0.1: labeled as the NEW update's download size, not the app's size.
            TextView sz = new TextView(act);
            boolean arLbl = AppLocale.isArabic(act);
            sz.setText((arLbl ? "\u2b07\ufe0f \u062d\u062c\u0645 \u0627\u0644\u062a\u062d\u062f\u064a\u062b \u0627\u0644\u062c\u062f\u064a\u062f: "
                            : "\u2b07\ufe0f New update size: ")
                    + Updater.formatMb(info.fileSizeBytes));
            sz.setTextColor(dim);
            sz.setTextSize(10.5f);
            sz.setTypeface(BuddyTheme.mono(act));
            topRow.addView(sz);
        }
        root.addView(topRow);

        // Title
        TextView title = new TextView(act);
        title.setText("HEROESGPT v" + info.versionName);
        title.setTextColor(text);
        title.setTextSize(20f);
        title.setTypeface(BuddyTheme.sansBold(act), Typeface.BOLD);
        title.setPadding(0, BuddyTheme.dp(act, 10), 0, BuddyTheme.dp(act, 2));
        root.addView(title);

        // Version transition row
        LinearLayout verBox = new LinearLayout(act);
        verBox.setOrientation(LinearLayout.HORIZONTAL);
        verBox.setGravity(Gravity.CENTER_VERTICAL);
        verBox.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        verBox.setPadding(BuddyTheme.dp(act, 12), BuddyTheme.dp(act, 8), BuddyTheme.dp(act, 12), BuddyTheme.dp(act, 8));
        verBox.setBackground(BuddyTheme.round(bgDeep, border, BuddyTheme.dp(act, 12), st));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = BuddyTheme.dp(act, 6);
        vlp.bottomMargin = BuddyTheme.dp(act, 10);

        TextView vOld = new TextView(act);
        vOld.setText("v" + Updater.currentVersionName(act));
        vOld.setTextColor(dim);
        vOld.setTextSize(13f);
        vOld.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        verBox.addView(vOld);

        TextView arrow = new TextView(act);
        arrow.setText("  →  ");
        arrow.setTextColor(acc);
        arrow.setTextSize(14f);
        arrow.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        verBox.addView(arrow);

        TextView vNew = new TextView(act);
        vNew.setText("v" + info.versionName);
        vNew.setTextColor(ok);
        vNew.setTextSize(14f);
        vNew.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        verBox.addView(vNew);

        verBox.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView verified = new TextView(act);
        verified.setText(AppLocale.t(act, "Signed APK ✓", "حزمة موقّعة ✓"));
        verified.setTextColor(faint);
        verified.setTextSize(10f);
        verified.setTypeface(BuddyTheme.mono(act));
        verBox.addView(verified);
        root.addView(verBox, vlp);

        // Scrollable release notes
        ScrollView notesScroll = new ScrollView(act);
        notesScroll.setVerticalScrollBarEnabled(false);
        notesScroll.setFillViewport(false);
        TextView notesTv = new TextView(act);
        String body = (info.notes == null || info.notes.trim().isEmpty())
                ? "إصدار أحدث من HEROESGPT مع تحسينات في الأداء والتصميم والتحقق التلقائي من الحزمة والتوقيع."
                : info.notes.trim();
        notesTv.setText(body);
        notesTv.setTextColor(dim);
        notesTv.setTextSize(12f);
        notesTv.setLineSpacing(BuddyTheme.dp(act, 2), 1.16f);
        notesTv.setPadding(BuddyTheme.dp(act, 12), BuddyTheme.dp(act, 12), BuddyTheme.dp(act, 12), BuddyTheme.dp(act, 12));
        notesScroll.setBackground(BuddyTheme.round(bgDeep, border, BuddyTheme.dp(act, 14), st));
        notesScroll.addView(notesTv);
        notesScroll.post(() -> notesScroll.scrollTo(0, 0));
        LinearLayout.LayoutParams nslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, BuddyTheme.dp(act, 134));
        nslp.bottomMargin = BuddyTheme.dp(act, 12);
        root.addView(notesScroll, nslp);

        // Inline progress & status (shown while downloading)
        TextView statusTv = new TextView(act);
        statusTv.setTextColor(dim);
        statusTv.setTextSize(11f);
        statusTv.setTypeface(BuddyTheme.mono(act));
        statusTv.setGravity(Gravity.CENTER);
        statusTv.setVisibility(View.GONE);
        root.addView(statusTv);

        ProgressBar bar = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(acc));
        bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(acc));
        bar.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, BuddyTheme.dp(act, 8));
        blp.topMargin = BuddyTheme.dp(act, 6);
        blp.bottomMargin = BuddyTheme.dp(act, 10);
        root.addView(bar, blp);

        final boolean[] downloading = {false};
        final Updater.DownloadResult[] downloaded = {null};

        // Primary Download & Install button
        TextView primaryBtn = new TextView(act);
        primaryBtn.setText(AppLocale.t(act, "⬇ Download & Install Update", "⬇ تنزيل وتثبيت التحديث الآن"));
        primaryBtn.setTextColor(Color.WHITE);
        primaryBtn.setTextSize(13.5f);
        primaryBtn.setTypeface(BuddyTheme.sansBold(act), Typeface.BOLD);
        primaryBtn.setGravity(Gravity.CENTER);
        primaryBtn.setBackground(BuddyTheme.gradientRound(acc, acc2, 0, BuddyTheme.dp(act, 14), 0));
        BuddyTheme.attachBounce(primaryBtn);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, BuddyTheme.dp(act, 46));
        root.addView(primaryBtn, plp);

        // Secondary actions row
        LinearLayout secRow = new LinearLayout(act);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        secRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srlp.topMargin = BuddyTheme.dp(act, 8);

        TextView laterBtn = new TextView(act);
        laterBtn.setText(AppLocale.t(act, "Later", "لاحقًا"));
        laterBtn.setTextColor(dim);
        laterBtn.setTextSize(12f);
        laterBtn.setGravity(Gravity.CENTER);
        laterBtn.setBackground(BuddyTheme.round(s2, border, BuddyTheme.dp(act, 12), st));
        laterBtn.setOnClickListener(v -> dialog.dismiss());
        secRow.addView(laterBtn, new LinearLayout.LayoutParams(0, BuddyTheme.dp(act, 38), 1f));

        View gap = new View(act);
        secRow.addView(gap, new LinearLayout.LayoutParams(BuddyTheme.dp(act, 8), 1));

        TextView centerBtn = new TextView(act);
        centerBtn.setText(AppLocale.t(act, "Update Center", "مركز التحديثات"));
        centerBtn.setTextColor(acc);
        centerBtn.setTextSize(12f);
        centerBtn.setTypeface(BuddyTheme.sansBold(act), Typeface.BOLD);
        centerBtn.setGravity(Gravity.CENTER);
        centerBtn.setBackground(BuddyTheme.round(s2, BuddyTheme.withAlpha(acc, 90), BuddyTheme.dp(act, 12), st));
        centerBtn.setOnClickListener(v -> {
            dialog.dismiss();
            act.startActivity(new Intent(act, UpdateActivity.class));
        });
        secRow.addView(centerBtn, new LinearLayout.LayoutParams(0, BuddyTheme.dp(act, 38), 1f));
        root.addView(secRow, srlp);

        // Skip version link
        TextView skipTv = new TextView(act);
        skipTv.setText(AppLocale.isArabic(act)
                ? ("تخطّي \u2066v" + info.versionName + "\u2069")
                : ("Skip v" + info.versionName));
        skipTv.setTextColor(faint);
        skipTv.setTextSize(10.5f);
        skipTv.setGravity(Gravity.CENTER);
        skipTv.setPadding(0, BuddyTheme.dp(act, 10), 0, BuddyTheme.dp(act, 2));
        skipTv.setOnClickListener(v -> {
            Stores.setSetting(act, "skipped_update_version", info.versionName);
            dialog.dismiss();
        });
        root.addView(skipTv);

        primaryBtn.setOnClickListener(v -> {
            if (downloaded[0] != null && downloaded[0].file != null && downloaded[0].file.exists()) {
                triggerInstall(act, statusTv, primaryBtn);
                return;
            }
            if (downloading[0]) return;
            downloading[0] = true;
            dialog.setCancelable(false);
            primaryBtn.setEnabled(false);
            primaryBtn.setAlpha(0.75f);
            primaryBtn.setText(AppLocale.t(act, "Downloading…", "جارٍ التنزيل…"));
            statusTv.setVisibility(View.VISIBLE);
            statusTv.setText(AppLocale.t(act, "Connecting to GitHub Release…", "جارٍ الاتصال بـ \u2066GitHub Releases\u2069…"));
            bar.setVisibility(View.VISIBLE);
            bar.setIndeterminate(true);

            new Thread(() -> {
                try {
                    Updater.DownloadResult res = Updater.downloadVerified(act, info,
                            (pct, done, total, note) -> ui.post(() -> {
                                if (act.isFinishing()) return;
                                bar.setIndeterminate(total <= 0 && pct <= 0);
                                if (pct > 0) bar.setProgress(pct);
                                String sz = total > 0
                                        ? Updater.formatMb(done) + " / " + Updater.formatMb(total)
                                        : (done > 0 ? Updater.formatMb(done) : "");
                                statusTv.setText(note + (sz.isEmpty() ? "" : " · " + sz));
                                primaryBtn.setText(pct > 0 ? ("Downloading " + pct + "%…") : "Downloading…");
                            }));
                    downloaded[0] = res;
                    ui.post(() -> {
                        downloading[0] = false;
                        dialog.setCancelable(true);
                        bar.setIndeterminate(false);
                        bar.setProgress(100);
                        primaryBtn.setEnabled(true);
                        primaryBtn.setAlpha(1f);
                        primaryBtn.setText("✓ Install v" + res.versionName + " Now");
                        statusTv.setTextColor(ok);
                        statusTv.setText("Verified v" + res.versionName + " (" + Updater.formatMb(res.sizeBytes) + ") ✓");
                        triggerInstall(act, statusTv, primaryBtn);
                    });
                } catch (Exception e) {
                    String msg = e.getMessage() == null ? "Download failed" : e.getMessage();
                    ui.post(() -> {
                        downloading[0] = false;
                        dialog.setCancelable(true);
                        bar.setVisibility(View.GONE);
                        primaryBtn.setEnabled(true);
                        primaryBtn.setAlpha(1f);
                        primaryBtn.setText("↻ Retry Download");
                        statusTv.setTextColor(BuddyTheme.danger(act));
                        statusTv.setText(msg);
                    });
                }
            }).start();
        });

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, act, 0.5f, 22);
            w.setGravity(Gravity.CENTER);
            int width = Math.min(act.getResources().getDisplayMetrics().widthPixels - BuddyTheme.dp(act, 28),
                    BuddyTheme.dp(act, 410));
            w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.68f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        dialog.show();

        // Smooth scale + fade spring entrance
        root.setScaleX(0.92f);
        root.setScaleY(0.92f);
        root.setAlpha(0f);
        root.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(240L)
                .setInterpolator(new DecelerateInterpolator(2.0f)).start();
    }

    private static void triggerInstall(Activity act, TextView statusTv, TextView primaryBtn) {
        if (!Updater.canInstallPackages(act)) {
            statusTv.setText("⚠️ Enable 'Install unknown apps' for HEROESGPT, then tap Install.");
            primaryBtn.setText("Open Install Permission →");
            Updater.openUnknownSourcesSettings(act);
            Toast.makeText(act, "اسمح بتثبيت التطبيقات لـ HEROESGPT ثم اضغط تثبيت", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Updater.install(act);
        } catch (Throwable t) {
            Toast.makeText(act, "Install error: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
