package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

public class UpdateActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView status;
    private ProgressBar bar;
    private Button installBtn;
    private Button browserBtn;
    private Button checkBtn;
    private TextView oldVer;
    private TextView newVer;
    private TextView notes;
    private Updater.Info latestInfo;
    private Updater.DownloadResult lastDownload;
    private boolean pendingInstallAfterPermission = false;
    private boolean downloading = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BuddyTheme.applyWindowBars(this);
        setContentView(R.layout.activity_update);

        status = findViewById(R.id.update_status);
        bar = findViewById(R.id.update_bar);
        installBtn = findViewById(R.id.install_btn);
        browserBtn = findViewById(R.id.browser_btn);
        checkBtn = findViewById(R.id.check_btn);
        oldVer = findViewById(R.id.update_old_ver);
        newVer = findViewById(R.id.update_new_ver);
        notes = findViewById(R.id.update_notes);

        applyTheme();
        oldVer.setText(Updater.currentVersionName(this) + " (" + Updater.currentVersionCode(this) + ")");
        newVer.setText("—");
        notes.setText("");

        checkBtn.setOnClickListener(v -> check());
        installBtn.setOnClickListener(v -> {
            if (lastDownload != null && lastDownload.file != null && lastDownload.file.exists()) {
                launchVerifiedInstall();
            } else {
                download();
            }
        });
        if (browserBtn != null) {
            browserBtn.setOnClickListener(v -> openInBrowser());
        }
        status.setText(getString(R.string.current_version_fmt, Updater.currentVersionName(this)));
        check();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingInstallAfterPermission) {
            pendingInstallAfterPermission = false;
            if (Updater.canInstallPackages(this)
                    && lastDownload != null && lastDownload.file != null && lastDownload.file.exists()) {
                launchVerifiedInstall();
            } else {
                status.setText("⚠️ الرجاء تفعيل صلاحية «تثبيت التطبيقات غير المعروفة» لـ HEROESGPT ثم اضغط تثبيت.");
                installBtn.setEnabled(true);
                checkBtn.setEnabled(true);
            }
        } else if (!downloading) {
            installBtn.setEnabled(true);
            checkBtn.setEnabled(true);
        }
    }

    private void applyTheme() {
        View root = findViewById(R.id.update_root);
        if (root != null) root.setBackgroundColor(BuddyTheme.bg(this));
        View card = findViewById(R.id.update_ver_card);
        if (card != null) {
            card.setBackground(BuddyTheme.round(BuddyTheme.surface(this), BuddyTheme.border(this),
                    BuddyTheme.dp(this, 18), BuddyTheme.dp(this, 1)));
        }
        notes.setBackground(BuddyTheme.round(BuddyTheme.surface(this), BuddyTheme.border(this),
                BuddyTheme.dp(this, 16), BuddyTheme.dp(this, 1)));
        notes.setTextColor(BuddyTheme.text(this));
        newVer.setTextColor(BuddyTheme.accent(this));
        oldVer.setTextColor(BuddyTheme.textDim(this));
        status.setTextColor(BuddyTheme.textDim(this));
        installBtn.setBackground(BuddyTheme.round(BuddyTheme.accent(this), 0, BuddyTheme.dp(this, 16), 0));
        checkBtn.setBackground(BuddyTheme.round(BuddyTheme.surface2(this), BuddyTheme.border(this),
                BuddyTheme.dp(this, 14), BuddyTheme.dp(this, 1)));
        checkBtn.setTextColor(BuddyTheme.text(this));
        if (browserBtn != null) {
            browserBtn.setBackground(BuddyTheme.round(BuddyTheme.surface(this), BuddyTheme.border(this),
                    BuddyTheme.dp(this, 14), BuddyTheme.dp(this, 1)));
            browserBtn.setTextColor(BuddyTheme.accent(this));
        }
    }

    private void check() {
        if (downloading) return;
        lastDownload = null;
        status.setText(R.string.checking_update);
        installBtn.setVisibility(View.GONE);
        installBtn.setText(R.string.install_now);
        if (browserBtn != null) browserBtn.setVisibility(View.GONE);
        new Thread(() -> {
            try {
                Updater.Info info = Updater.check();
                latestInfo = info;
                ui.post(() -> {
                    notes.setText(info.notes == null ? "" : info.notes);
                    View notesScroll = findViewById(R.id.update_notes_scroll);
                    if (notesScroll instanceof android.widget.ScrollView) {
                        notesScroll.post(() -> notesScroll.scrollTo(0, 0));
                    }
                    String codeLabel = info.versionCode > 0 ? " (" + info.versionCode + ")" : "";
                    newVer.setText(info.versionName + codeLabel);
                    TextView heroTitle = findViewById(R.id.update_hero_title);
                    if (Updater.isNewer(UpdateActivity.this, info)) {
                        if (heroTitle != null) heroTitle.setText(R.string.upd_hero_title);
                        status.setText(getString(R.string.update_available, info.versionName,
                                "سيتم التحقق تلقائيًا من رقم الإصدار قبل التثبيت"));
                        installBtn.setVisibility(View.VISIBLE);
                        if (browserBtn != null) browserBtn.setVisibility(View.VISIBLE);
                        ConfettiView.celebrate(UpdateActivity.this, 80);
                    } else {
                        if (heroTitle != null) heroTitle.setText("تطبيقك محدّث ✓");
                        status.setText("✅ أنت على أحدث إصدار (" + Updater.currentVersionName(this) + ")");
                        installBtn.setVisibility(View.GONE);
                    }
                });
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "?" : e.getMessage();
                ui.post(() -> status.setText(getString(R.string.update_check_failed, msg)));
            }
        }).start();
    }

    private void download() {
        if (downloading) return;
        downloading = true;
        checkBtn.setEnabled(false);
        installBtn.setEnabled(false);
        bar.setProgress(0);
        bar.setVisibility(View.VISIBLE);
        status.setText(R.string.downloading);
        new Thread(() -> {
            try {
                Updater.DownloadResult res = Updater.downloadVerified(this, latestInfo,
                        (pct, done, total, note) -> ui.post(() -> {
                            bar.setIndeterminate(total <= 0 && pct == 0);
                            if (pct > 0) bar.setProgress(pct);
                            String sizeInfo = total > 0
                                    ? Updater.formatMb(done) + " / " + Updater.formatMb(total)
                                    : (done > 0 ? Updater.formatMb(done) : "");
                            status.setText(note + (pct > 0 ? "  " + pct + "%" : "")
                                    + (sizeInfo.isEmpty() ? "" : "\n" + sizeInfo));
                        }));
                lastDownload = res;
                ui.post(() -> {
                    downloading = false;
                    bar.setIndeterminate(false);
                    bar.setProgress(100);
                    String shortSha = res.sha256.length() >= 12 ? res.sha256.substring(0, 12) + "…" : res.sha256;
                    status.setText("✅ تم التحميل والتحقق: v" + res.versionName
                            + " (code " + res.versionCode + ") · " + Updater.formatMb(res.sizeBytes)
                            + "\nSHA-256: " + shortSha);
                    installBtn.setText("📦 تثبيت v" + res.versionName + " الآن");
                    installBtn.setEnabled(true);
                    checkBtn.setEnabled(true);
                    ConfettiView.celebrate(UpdateActivity.this, 160);
                    showInstallDialog(res);
                });
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "?" : e.getMessage();
                ui.post(() -> {
                    downloading = false;
                    bar.setIndeterminate(false);
                    status.setText(getString(R.string.download_failed, msg));
                    checkBtn.setEnabled(true);
                    installBtn.setEnabled(true);
                    if (browserBtn != null) browserBtn.setVisibility(View.VISIBLE);
                    Toast.makeText(this, R.string.update_check_failed_short, Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void showInstallDialog(Updater.DownloadResult res) {
        String msg = "تم التحقق من ملف التحديث بنجاح:\n\n"
                + "• الحالي: v" + Updater.currentVersionName(this) + " (" + Updater.currentVersionCode(this) + ")\n"
                + "• الجديد: v" + res.versionName + " (" + res.versionCode + ")\n"
                + "• الحجم: " + Updater.formatMb(res.sizeBytes) + "\n\n"
                + "اضغط «تثبيت» لتشغيل مثبّت أندرويد.";
        ThemeWrapper.dialog(this)
                .setTitle("جاهز للتحديث إلى v" + res.versionName)
                .setMessage(msg)
                .setPositiveButton(R.string.install, (d, w) -> launchVerifiedInstall())
                .setNegativeButton(R.string.cancel, (d, w) -> {
                    checkBtn.setEnabled(true);
                    installBtn.setEnabled(true);
                })
                .show();
    }

    private void launchVerifiedInstall() {
        if (!Updater.canInstallPackages(this)) {
            ThemeWrapper.dialog(this)
                    .setTitle("مطلوب إذن التثبيت")
                    .setMessage("لتثبيت التحديث الداخلي على هذا الهاتف (Android / MIUI / HyperOS)، "
                            + "فعّل خيار «السماح من هذا المصدر» لـ HEROESGPT ثم ارجع وسنكمل التثبيت تلقائيًا.")
                    .setPositiveButton("فتح الإعدادات", (d, w) -> {
                        pendingInstallAfterPermission = true;
                        Updater.openUnknownSourcesSettings(this);
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }
        try {
            Updater.install(this);
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.install_failed) + ": " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void openInBrowser() {
        String url = "https://github.com/m777m44/HeroesGPT/releases/latest";
        if (latestInfo != null) {
            if (latestInfo.apkUrl != null && !latestInfo.apkUrl.isEmpty()) url = latestInfo.apkUrl;
            else if (latestInfo.apkUrlRaw != null && !latestInfo.apkUrlRaw.isEmpty()) url = latestInfo.apkUrlRaw;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "تعذّر فتح المتصفح", Toast.LENGTH_SHORT).show();
        }
    }
}
