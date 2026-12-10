package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * HEROESGPT v14 — Unified Project Merger, APK Cloud Builder & Publisher Bottom Sheet.
 * <p>
 * Lets users inspect/preview/remove merged files, push them to GitHub with an automatic
 * signed-APK build & Release publishing workflow, poll build status live, download & install
 * the finished APK right on the phone, or export as ZIP / Sketchware Pro (.swb) / online builders.
 * <p>
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class ProjectBuildSheet {

    public interface Callbacks {
        void onPreviewArtifact(CodeArtifacts.Artifact a, boolean previewMode);
        void onDeleteArtifact(CodeArtifacts.Artifact a);
    }

    private ProjectBuildSheet() {}

    public static void show(Activity activity,
                            List<CodeArtifacts.Artifact> sourceFiles,
                            String suggestedName,
                            Callbacks callbacks) {
        if (activity == null || activity.isFinishing()) return;
        final List<CodeArtifacts.Artifact> files = new ArrayList<>();
        if (sourceFiles != null) files.addAll(sourceFiles);

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Handler ui = new Handler(Looper.getMainLooper());

        int bg = BuddyTheme.surfaceSolid(activity);
        int bgDeep = BuddyTheme.bg(activity);
        int s2 = BuddyTheme.surface2(activity);
        int border = BuddyTheme.border(activity);
        int text = BuddyTheme.text(activity);
        int dim = BuddyTheme.textDim(activity);
        int faint = BuddyTheme.textFaint(activity);
        int acc = BuddyTheme.accent(activity);
        int acc2 = BuddyTheme.accent2(activity);
        int ok = BuddyTheme.ok(activity);
        int danger = BuddyTheme.danger(activity);
        int st = dp(activity, 1);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ThemeWrapper.panelPx(activity, dp(activity, 20), false));
        root.setPadding(dp(activity, 13), dp(activity, 11), dp(activity, 13), dp(activity, 13));

        // Handle pill
        View handle = new View(activity);
        handle.setBackground(BuddyTheme.round(border, 0, dp(activity, 99), 0));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(activity, 9);
        root.addView(handle, hlp);

        // Header
        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView h1 = new TextView(activity);
        h1.setText("📦 دمج الملفات وبناء APK ونشره");
        h1.setTextColor(text);
        h1.setTextSize(15f);
        h1.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
        TextView sub = new TextView(activity);
        ProjectPackager.ProjectKind kind = ProjectPackager.detectKind(files);
        sub.setText(files.size() + " ملف · " + ProjectPackager.kindLabel(kind));
        sub.setTextColor(acc);
        sub.setTextSize(10.5f);
        titleCol.addView(h1);
        titleCol.addView(sub);
        head.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeX = new TextView(activity);
        closeX.setText("✕");
        closeX.setTextColor(text);
        closeX.setTextSize(14f);
        closeX.setGravity(Gravity.CENTER);
        closeX.setBackground(BuddyTheme.round(s2, border, dp(activity, 99), st));
        closeX.setOnClickListener(v -> dialog.dismiss());
        head.addView(closeX, new LinearLayout.LayoutParams(dp(activity, 32), dp(activity, 32)));
        root.addView(head);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(activity, 10), 0, dp(activity, 6));

        // 1) Merged Files List (with Preview + Copy + X remove!)
        LinearLayout fileBox = new LinearLayout(activity);
        fileBox.setOrientation(LinearLayout.VERTICAL);
        fileBox.setBackground(BuddyTheme.round(bgDeep, border, dp(activity, 14), st));
        fileBox.setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), dp(activity, 8));
        body.addView(fileBox);

        final Runnable[] refreshFiles = {null};
        refreshFiles[0] = () -> {
            fileBox.removeAllViews();
            ProjectPackager.ProjectKind kNow = ProjectPackager.detectKind(files);
            sub.setText(files.size() + " ملف · " + ProjectPackager.kindLabel(kNow));
            if (files.isEmpty()) {
                TextView empty = new TextView(activity);
                empty.setText("لا توجد ملفات بعد. اطلب من HEROESGPT برمجة تطبيق أو سكربت وسيتم ترتيب كل ملف تلقائيًا هنا.");
                empty.setTextColor(dim);
                empty.setTextSize(11.5f);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(dp(activity, 8), dp(activity, 12), dp(activity, 8), dp(activity, 12));
                fileBox.addView(empty);
                return;
            }
            for (int i = 0; i < files.size(); i++) {
                final CodeArtifacts.Artifact a = files.get(i);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 6), dp(activity, 6));
                row.setBackground(BuddyTheme.round(s2, border, dp(activity, 10), st));

                TextView nm = new TextView(activity);
                nm.setText(a.icon + " " + a.fileName + "  (" + a.language + " · " + a.sizeLabel() + ")");
                nm.setTextColor(text);
                nm.setTextSize(11f);
                nm.setSingleLine(true);
                nm.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                nm.setTypeface(BuddyTheme.mono(activity));
                nm.setOnClickListener(v -> {
                    if (callbacks != null) callbacks.onPreviewArtifact(a, false);
                });
                row.addView(nm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                if (a.previewable && callbacks != null) {
                    TextView pv = smallChip(activity, "👁", s2, border, acc);
                    pv.setOnClickListener(v -> callbacks.onPreviewArtifact(a, true));
                    row.addView(pv);
                }
                TextView cp = smallChip(activity, "📋", s2, border, dim);
                cp.setOnClickListener(v -> {
                    Utils.copy(activity, a.content);
                    Toast.makeText(activity, "تم نسخ " + a.fileName + " ✓", Toast.LENGTH_SHORT).show();
                });
                row.addView(cp);

                TextView rm = smallChip(activity, "✕", s2, BuddyTheme.withAlpha(danger, 110), danger);
                rm.setOnClickListener(v -> {
                    files.remove(a);
                    if (callbacks != null) callbacks.onDeleteArtifact(a);
                    refreshFiles[0].run();
                });
                row.addView(rm);

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = dp(activity, 5);
                fileBox.addView(row, rlp);
            }
        };
        refreshFiles[0].run();

        // Preview merged app button right away
        if (!files.isEmpty() && callbacks != null) {
            TextView pvAll = wideBtn(activity, "👁 معاينة التطبيق المدمج الآن", false, s2, s2,
                    BuddyTheme.withAlpha(acc, 130), acc);
            pvAll.setOnClickListener(v -> {
                CodeArtifacts.Artifact entry = files.get(0);
                for (CodeArtifacts.Artifact a : files) {
                    if ("html".equals(a.ext) || "htm".equals(a.ext)) { entry = a; break; }
                }
                callbacks.onPreviewArtifact(entry, true);
            });
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 38));
            plp.topMargin = dp(activity, 8);
            body.addView(pvAll, plp);
        }

        // 2) App & GitHub Settings
        body.addView(label(activity, "إعدادات التطبيق والنشر · APP & GITHUB", faint));
        String initName = (suggestedName == null || suggestedName.trim().isEmpty())
                ? "HeroesApp" : suggestedName.trim();
        if (initName.length() > 26) initName = initName.substring(0, 26).trim();
        String initSlug = ProjectPackager.englishRepoSlug(initName, suggestedName, files);

        EditText appNameEd = input(activity, "اسم التطبيق (مثال: Smart Calculator)", initName, text, faint, bgDeep, border);
        EditText pkgEd = input(activity, "اسم الحزمة (com.heroes.myapp)",
                ProjectPackager.sanitizePkg("", initSlug), text, faint, bgDeep, border);
        EditText repoEd = input(activity, "اسم مستودع GitHub بالإنجليزية فقط (مثال: smart-calculator)",
                initSlug, text, faint, bgDeep, border);

        String savedTok = ProjectPackager.savedGitHubToken(activity);
        EditText tokenEd = input(activity, "GitHub Token (ghp_...) — صلاحية repo + workflow",
                savedTok, text, faint, bgDeep, border);
        tokenEd.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        body.addView(appNameEd);
        body.addView(pkgEd);
        body.addView(repoEd);
        body.addView(tokenEd);

        LinearLayout optRow = new LinearLayout(activity);
        optRow.setOrientation(LinearLayout.HORIZONTAL);
        optRow.setGravity(Gravity.CENTER_VERTICAL);
        CheckBox privCb = new CheckBox(activity);
        privCb.setText("مستودع خاص");
        privCb.setTextColor(dim);
        privCb.setTextSize(11.5f);
        optRow.addView(privCb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView getTokLink = new TextView(activity);
        getTokLink.setText("إنشاء Token ↗");
        getTokLink.setTextColor(acc);
        getTokLink.setTextSize(11f);
        getTokLink.setPadding(dp(activity, 6), dp(activity, 4), dp(activity, 6), dp(activity, 4));
        getTokLink.setOnClickListener(v -> {
            try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Github.CONFIG_URL))); }
            catch (Exception ignored) {}
        });
        optRow.addView(getTokLink);
        body.addView(optRow);

        CheckBox fastNoGradleCb = new CheckBox(activity);
        fastNoGradleCb.setText("⚡ بناء سريع بدون Gradle (aapt2+d8 · ~35s)");
        fastNoGradleCb.setTextColor(acc);
        fastNoGradleCb.setTextSize(11f);
        fastNoGradleCb.setChecked(false);
        body.addView(fastNoGradleCb);

        // Live Build Status Box
        TextView statusTv = new TextView(activity);
        statusTv.setBackground(BuddyTheme.round(bgDeep, border, dp(activity, 12), st));
        statusTv.setTextColor(dim);
        statusTv.setTextSize(11f);
        statusTv.setTypeface(BuddyTheme.mono(activity));
        statusTv.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
        statusTv.setVisibility(View.GONE);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = dp(activity, 8);
        body.addView(statusTv, stlp);

        // Dynamic post-publish buttons (Install APK + Open Repo + Open Pages)
        LinearLayout postBox = new LinearLayout(activity);
        postBox.setOrientation(LinearLayout.VERTICAL);
        postBox.setVisibility(View.GONE);
        body.addView(postBox);

        final boolean[] polling = {false};
        final String[] lastRepoFull = {""};

        // 3) Primary Action: Push to GitHub + Auto-Build Signed APK + Publish Release
        TextView buildGhBtn = wideBtn(activity, "🚀 رفع إلى GitHub + بناء APK ونشره", true, acc, acc2, 0, Color.WHITE);
        buildGhBtn.setOnClickListener(v -> {
            if (files.isEmpty()) {
                Toast.makeText(activity, "لا توجد ملفات لدمجها بعد", Toast.LENGTH_SHORT).show();
                return;
            }
            String tok = tokenEd.getText().toString().trim();
            if (tok.isEmpty()) {
                Toast.makeText(activity, "أدخل GitHub Token أولاً أو استخدم تصدير ZIP / مواقع التحويل بالأسفل", Toast.LENGTH_LONG).show();
                return;
            }
            Stores.setSetting(activity, "gh_token", tok);
            final String appN = appNameEd.getText().toString().trim().isEmpty()
                    ? "HEROESGPT App" : appNameEd.getText().toString().trim();
            final String pkgN = pkgEd.getText().toString().trim();
            final String rawRepo = repoEd.getText().toString().trim();
            final boolean isPriv = privCb.isChecked();

            buildGhBtn.setEnabled(false);
            buildGhBtn.setAlpha(0.6f);
            statusTv.setVisibility(View.VISIBLE);
            statusTv.setText("⏳ 1/4 جارٍ التحقق من حساب GitHub ودمج " + files.size() + " ملف…");
            postBox.removeAllViews();
            postBox.setVisibility(View.GONE);

            new Thread(() -> {
                try {
                    String login = Github.validateToken(tok);
                    if (login == null || login.isEmpty()) throw new Exception("GitHub Token غير صالح");
                    String fullRepo;
                    if (rawRepo.contains("/")) {
                        fullRepo = rawRepo;
                    } else {
                        String repoSlug = ProjectPackager.slugify(rawRepo.isEmpty() ? appN : rawRepo);
                        ui.post(() -> statusTv.setText("⏳ 2/4 إنشاء/فتح المستودع " + login + "/" + repoSlug + "…"));
                        try {
                            fullRepo = Github.createRepo(tok, repoSlug,
                                    appN + " — Built & published with HEROESGPT", isPriv);
                            Thread.sleep(1500L);
                        } catch (Github.HttpException exists) {
                            if (exists.code != 422 || !String.valueOf(exists.getMessage()).toLowerCase(java.util.Locale.US).contains("already exists")) throw exists;
                            fullRepo = login + "/" + repoSlug;
                        }
                    }
                    final String targetRepo = fullRepo;
                    lastRepoFull[0] = targetRepo;

                    final boolean useFast = fastNoGradleCb.isChecked();
                    List<Github.Entry> bundle = useFast
                            ? ProjectPackager.buildFastNoGradleBundle(activity, appN, pkgN, files)
                            : ProjectPackager.buildBundle(appN, pkgN, files, false);
                    ui.post(() -> statusTv.setText("⏳ 3/4 جارٍ رفع " + bundle.size() + " ملف ("
                            + (useFast ? "aapt2+d8 سريع" : "Gradle") + ") إلى " + targetRepo + "…"));
                    Github.CommitResult cr = Github.commitAll(tok, targetRepo, bundle, "",
                            "HEROESGPT: merge " + files.size() + " files & auto-build APK", "");

                    String pagesUrl = "";
                    if (ProjectPackager.detectKind(files) == ProjectPackager.ProjectKind.WEB_APP) {
                        pagesUrl = ProjectPackager.tryEnableGitHubPages(tok, targetRepo, cr.branch);
                    }
                    final String finalPages = pagesUrl;
                    final String repoWeb = "https://github.com/" + targetRepo;
                    final String actionsWeb = repoWeb + "/actions";
                    final String releasesWeb = repoWeb + "/releases";

                    ui.post(() -> {
                        buildGhBtn.setEnabled(true);
                        buildGhBtn.setAlpha(1f);
                        StringBuilder msg = new StringBuilder();
                        msg.append("✅ تم دمج ورفع ").append(cr.uploaded).append(" ملف بنجاح!\n");
                        msg.append("• المستودع: ").append(targetRepo).append("\n");
                        msg.append("• بناء الـ APK السحابي يعمل الآن تلقائيًا عبر GitHub Actions (≈ 2-3 دقائق)...");
                        if (!finalPages.isEmpty()) {
                            msg.append("\n• رابط الويب المنشور: ").append(finalPages);
                        }
                        statusTv.setText(msg.toString());
                        statusTv.setTextColor(ok);

                        postBox.removeAllViews();
                        postBox.setVisibility(View.VISIBLE);
                        addLinkBtn(activity, postBox, "🔍 متابعة بناء الـ APK وجلبه الآن", s2,
                                BuddyTheme.withAlpha(acc, 140), acc, () -> {
                                    checkAndOfferApk(activity, ui, tok, targetRepo, statusTv, postBox, ok, acc, acc2, s2, border);
                                });
                        addLinkBtn(activity, postBox, "📂 فتح المستودع / Releases على GitHub ↗", s2, border, text, () -> {
                            openUrl(activity, releasesWeb);
                        });
                        if (!finalPages.isEmpty()) {
                            addLinkBtn(activity, postBox, "🌐 فتح رابط التطبيق المنشور (Pages) ↗", s2, border, acc, () -> {
                                openUrl(activity, finalPages);
                            });
                        }
                        addLinkBtn(activity, postBox, "⚙ فتح سجل GitHub Actions ↗", s2, border, dim, () -> {
                            openUrl(activity, actionsWeb);
                        });
                        addLinkBtn(activity, postBox, "🪵 جلب خطأ آخر بناء فاشل (لنسخه وإصلاحه)", s2, border, acc, () -> {
                            statusTv.setText("⏳ جارٍ فحص آخر سجل بناء فاشل من GitHub Actions…");
                            new Thread(() -> {
                                String err = NadirCloudBridge.fetchLatestFailedLog(tok, targetRepo, 0L);
                                ui.post(() -> {
                                    Utils.copy(activity, err);
                                    statusTv.setText("🪵 (نُسخ تلقائيًا للحافظة):\n" + err);
                                });
                            }).start();
                        });
                        addLinkBtn(activity, postBox, "🤖 تشغيل وكيل سحابي CLI (11 وكلاء · Nadir)", s2,
                                BuddyTheme.withAlpha(acc, 110), text, () -> {
                                    NadirCloudBridge.showCloudAgentsSheet(activity,
                                            "أصلح وطوّر وبناء APK لمشروع " + appN, "kilo");
                                });
                    });

                    // Background live polling (up to 4 minutes while dialog is open)
                    polling[0] = true;
                    for (int t = 0; t < 16 && polling[0] && dialog.isShowing(); t++) {
                        Thread.sleep(15000L);
                        if (!polling[0] || !dialog.isShowing()) break;
                        try {
                            ProjectPackager.RunStatus rs = ProjectPackager.latestWorkflowRun(tok, targetRepo);
                            if (rs != null) {
                                if ("completed".equals(rs.status)) {
                                    polling[0] = false;
                                    if ("success".equals(rs.conclusion)) {
                                        ui.post(() -> checkAndOfferApk(activity, ui, tok, targetRepo,
                                                statusTv, postBox, ok, acc, acc2, s2, border));
                                    } else {
                                        ui.post(() -> {
                                            statusTv.setTextColor(danger);
                                            statusTv.setText("⚠ انتهى البناء بحالة: " + rs.conclusion
                                                    + "\nافتح GitHub Actions لمراجعة التفاصيل.");
                                        });
                                    }
                                    break;
                                } else {
                                    final int step = t + 1;
                                    ui.post(() -> statusTv.setText("⏳ جاري بناء وتوقيع الـ APK على GitHub ("
                                            + rs.status + " · فحص " + step + "/16)…"));
                                }
                            }
                        } catch (Throwable ignored) {}
                    }
                } catch (Throwable err) {
                    ui.post(() -> {
                        buildGhBtn.setEnabled(true);
                        buildGhBtn.setAlpha(1f);
                        statusTv.setTextColor(danger);
                        statusTv.setText("✖ فشل الرفع: " + err.getMessage());
                    });
                }
            }).start();
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 42));
        glp.topMargin = dp(activity, 10);
        body.addView(buildGhBtn, glp);

        // 4) Offline / Alternative Export & Online APK Converter Buttons
        body.addView(label(activity, "خيارات بديلة للتحويل والتصدير · EXPORT & CONVERT", faint));

        TextView zipBtn = wideBtn(activity, "💾 حفظ كل الملفات المدمجة كـ ZIP (Downloads/HEROESGPT)", false,
                s2, s2, border, text);
        zipBtn.setOnClickListener(v -> {
            if (files.isEmpty()) {
                Toast.makeText(activity, "لا توجد ملفات للتصدير", Toast.LENGTH_SHORT).show();
                return;
            }
            String appN = appNameEd.getText().toString().trim();
            String pkgN = pkgEd.getText().toString().trim();
            new Thread(() -> {
                try {
                    List<Github.Entry> bundle = ProjectPackager.buildBundle(appN, pkgN, files, false);
                    String saved = ProjectPackager.exportZipToDownloads(activity, appN, bundle);
                    ui.post(() -> {
                        statusTv.setVisibility(View.VISIBLE);
                        statusTv.setTextColor(ok);
                        statusTv.setText("✅ تم حفظ المشروع المدمج:\n" + saved);
                        Toast.makeText(activity, "تم حفظ ملف ZIP ✓", Toast.LENGTH_SHORT).show();
                    });
                } catch (Exception e) {
                    ui.post(() -> Toast.makeText(activity, "خطأ: " + e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }).start();
        });
        body.addView(zipBtn, topMargin(activity, 4));

        TextView swbBtn = wideBtn(activity, "🧩 تصدير مشروع Sketchware Pro (.swb)", false,
                s2, s2, border, text);
        swbBtn.setOnClickListener(v -> {
            String appN = appNameEd.getText().toString().trim().isEmpty() ? "HeroesApp" : appNameEd.getText().toString().trim();
            String pkgN = ProjectPackager.sanitizePkg(pkgEd.getText().toString(), appN);
            new Thread(() -> {
                try {
                    StringBuilder customJava = new StringBuilder();
                    for (CodeArtifacts.Artifact a : files) {
                        if ("java".equals(a.ext) && a.content != null) {
                            customJava.append("// ").append(a.fileName).append("\n").append(a.content).append("\n");
                        }
                    }
                    SketchwareBuilder.BuildResult r = SketchwareBuilder.createSketchwareProject(
                            activity, appN, pkgN, "HEROESGPT generated app",
                            customJava.toString(), new String[]{"Start", "Preview"});
                    String loc = (r.downloadsPath != null && !r.downloadsPath.isEmpty())
                            ? r.downloadsPath
                            : (r.artifactFile != null ? r.artifactFile.getAbsolutePath() : r.summary);
                    ui.post(() -> {
                        statusTv.setVisibility(View.VISIBLE);
                        statusTv.setTextColor(r.ok ? ok : danger);
                        statusTv.setText(r.ok ? ("✅ تم إنشاء مشروع .swb:\n" + loc) : ("✖ " + r.summary));
                    });
                } catch (Throwable e) {
                    ui.post(() -> Toast.makeText(activity, "خطأ .swb: " + e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }).start();
        });
        body.addView(swbBtn, topMargin(activity, 6));

        TextView sitesBtn = wideBtn(activity, "🌐 مواقع تحويل الملفات إلى APK ونشرها (بدون GitHub)", false,
                s2, s2, border, dim);
        sitesBtn.setOnClickListener(v -> {
            String[] names = {
                    "🌐 WebIntoApp — تحويل HTML/ZIP أو رابط إلى APK",
                    "📱 Appilix — تحويل تطبيق ويب إلى APK/AAB",
                    "🚀 AppsGeyser — إنشاء ونشر APK مجانًا",
                    "☁ Netlify Drop — نشر مجلد/ZIP الويب كرابط فوري",
                    "▲ Vercel — نشر تطبيقات الويب وNext/JS",
                    "📦 Median — تحويل المواقع إلى تطبيق Android"
            };
            String[] urls = {
                    "https://www.webintoapp.com/html-to-app",
                    "https://appilix.com/",
                    "https://appsgeyser.com/",
                    "https://app.netlify.com/drop",
                    "https://vercel.com/new",
                    "https://median.co/app"
            };
            ThemeWrapper.dialog(activity)
                    .setTitle("مواقع التحويل إلى APK والنشر · HEROESGPT")
                    .setItems(names, (d, which) -> openUrl(activity, urls[which]))
                    .setNegativeButton(R.string.close, null)
                    .show();
        });
        body.addView(sitesBtn, topMargin(activity, 6));

        // Footer copyright
        TextView copy = new TextView(activity);
        copy.setText("© 2026 HEROESGPT · جميع الحقوق محفوظة");
        copy.setTextColor(faint);
        copy.setTextSize(10f);
        copy.setGravity(Gravity.CENTER);
        copy.setPadding(0, dp(activity, 10), 0, dp(activity, 2));
        body.addView(copy);

        scroll.addView(body);
        int maxH = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.76f);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));

        dialog.setOnDismissListener(d -> polling[0] = false);
        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, activity, 0.5f, 22);
            w.setGravity(Gravity.BOTTOM);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(lp);
        }
        dialog.show();
    }

    private static void checkAndOfferApk(Activity activity, Handler ui, String token, String repo,
                                         TextView statusTv, LinearLayout postBox,
                                         int ok, int acc, int acc2, int s2, int border) {
        statusTv.setText("⏳ جاري فحص أحدث GitHub Release لـ " + repo + "…");
        new Thread(() -> {
            try {
                ProjectPackager.ReleaseApk ra = ProjectPackager.latestReleaseApk(token, repo);
                if (ra.apkUrl != null && !ra.apkUrl.isEmpty()) {
                    ui.post(() -> {
                        statusTv.setTextColor(ok);
                        statusTv.setText("🎉 التطبيق APK جاهز ومنشور!\n"
                                + "• الإصدار: " + ra.tag + "\n"
                                + "• الملف: " + ra.apkName + " (" + Updater.formatMb(ra.sizeBytes) + ")\n"
                                + "• الرابط: " + ra.apkUrl);
                        TextView installBtn = wideBtn(activity, "📲 تحميل وتثبيت " + ra.apkName + " الآن",
                                true, acc, acc2, 0, Color.WHITE);
                        installBtn.setOnClickListener(v -> downloadAndInstallBuiltApk(activity, ui, ra, statusTv, ok));
                        postBox.addView(installBtn, 0, topMargin(activity, 8));
                    });
                } else {
                    ProjectPackager.RunStatus rs = ProjectPackager.latestWorkflowRun(token, repo);
                    String state = rs == null ? "قيد التجهيز" : (rs.status + (rs.conclusion.isEmpty() ? "" : " / " + rs.conclusion));
                    ui.post(() -> statusTv.setText("⏳ لم يُنشر APK بعد — حالة البناء: " + state + "\nحاول مجددًا بعد دقيقة."));
                }
            } catch (Exception e) {
                ui.post(() -> statusTv.setText("⏳ البناء ما زال قيد التشغيل على GitHub Actions (لم يُنشأ Release بعد)."));
            }
        }).start();
    }

    private static void downloadAndInstallBuiltApk(Activity activity, Handler ui,
                                                   ProjectPackager.ReleaseApk ra,
                                                   TextView statusTv, int ok) {
        statusTv.setText("⏳ جارٍ تحميل " + ra.apkName + "…");
        new Thread(() -> {
            try {
                File dir = Updater.apkFile(activity).getParentFile();
                if (dir != null && !dir.exists()) dir.mkdirs();
                String rawName = (ra.apkName == null || ra.apkName.trim().isEmpty()) ? "heroes-built.apk" : ra.apkName.trim();
                String safeName = rawName.replaceAll("[^A-Za-z0-9._-]", "_");
                if (!safeName.endsWith(".apk")) safeName += ".apk";
                File outFile = new File(dir, safeName);
                File tmpFile = new File(dir, safeName + ".part");

                String curUrl = ra.apkUrl;
                java.net.HttpURLConnection conn = null;
                for (int hop = 0; hop < 6; hop++) {
                    conn = (java.net.HttpURLConnection) new java.net.URL(curUrl).openConnection();
                    conn.setInstanceFollowRedirects(false);
                    conn.setConnectTimeout(20000);
                    conn.setReadTimeout(60000);
                    conn.setRequestProperty("User-Agent", "HEROESGPT/14.0");
                    int code = conn.getResponseCode();
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        String loc = conn.getHeaderField("Location");
                        conn.disconnect();
                        if (loc == null || loc.isEmpty()) throw new Exception("Empty redirect");
                        curUrl = new java.net.URL(new java.net.URL(curUrl), loc).toString();
                        continue;
                    }
                    if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
                    break;
                }
                if (conn == null) throw new Exception("No connection");
                long total = conn.getContentLengthLong();
                long done = 0;
                int lastPct = -1;
                try (java.io.InputStream in = conn.getInputStream();
                     java.io.FileOutputStream fos = new java.io.FileOutputStream(tmpFile)) {
                    byte[] buf = new byte[16384];
                    int n;
                    boolean first = true;
                    while ((n = in.read(buf)) > 0) {
                        if (first) {
                            if (n < 2 || buf[0] != 'P' || buf[1] != 'K') {
                                throw new Exception("Not a valid APK archive");
                            }
                            first = false;
                        }
                        fos.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            int pct = (int) Math.min(100, (done * 100L) / total);
                            if (pct != lastPct && (pct % 5 == 0 || pct == 100)) {
                                lastPct = pct;
                                final int fp = pct;
                                ui.post(() -> statusTv.setText("⏳ جارٍ تحميل " + ra.apkName + " · " + fp + "%"));
                            }
                        }
                    }
                } finally {
                    conn.disconnect();
                }
                if (tmpFile.length() < 32 * 1024) throw new Exception("Downloaded APK too small");
                if (outFile.exists()) outFile.delete();
                if (!tmpFile.renameTo(outFile)) throw new Exception("Rename failed");

                final String finalSafeName = safeName;
                ui.post(() -> {
                    statusTv.setTextColor(ok);
                    statusTv.setText("✅ تم تحميل " + finalSafeName + "! جارٍ فتح مثبّت Android…");
                    if (!Updater.canInstallPackages(activity)) {
                        Toast.makeText(activity, "اسمح بتثبيت التطبيقات من HEROESGPT ثم اضغط تثبيت مجددًا", Toast.LENGTH_LONG).show();
                        Updater.openUnknownSourcesSettings(activity);
                        return;
                    }
                    try {
                        Uri uri = Uri.parse("content://com.heroes.gpt.apk/" + finalSafeName);
                        Intent it = new Intent(Intent.ACTION_VIEW);
                        it.setDataAndType(uri, "application/vnd.android.package-archive");
                        it.setClipData(android.content.ClipData.newRawUri("apk", uri));
                        it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                        activity.startActivity(it);
                    } catch (Exception ex) {
                        openUrl(activity, ra.apkUrl);
                    }
                });
            } catch (Exception e) {
                ui.post(() -> {
                    Toast.makeText(activity, "فتح رابط التحميل في المتصفح…", Toast.LENGTH_SHORT).show();
                    openUrl(activity, ra.apkUrl);
                });
            }
        }).start();
    }

    private static void openUrl(Activity a, String url) {
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) {
            Utils.copy(a, url);
            Toast.makeText(a, "تم نسخ الرابط ✓", Toast.LENGTH_SHORT).show();
        }
    }

    private static void addLinkBtn(Activity a, LinearLayout parent, String label, int s2, int border,
                                   int textCol, Runnable onClick) {
        TextView tv = wideBtn(a, label, false, s2, s2, border, textCol);
        tv.setOnClickListener(v -> onClick.run());
        parent.addView(tv, topMargin(a, 6));
    }

    private static TextView smallChip(Activity a, String txt, int bg, int border, int col) {
        TextView tv = new TextView(a);
        tv.setText(txt);
        tv.setTextColor(col);
        tv.setTextSize(11f);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(BuddyTheme.round(bg, border, dp(a, 7), dp(a, 1)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(a, 27), dp(a, 27));
        lp.setMarginStart(dp(a, 4));
        tv.setLayoutParams(lp);
        return tv;
    }

    private static TextView label(Activity a, String txt, int col) {
        TextView tv = new TextView(a);
        tv.setText(txt);
        tv.setTextColor(col);
        tv.setTextSize(10f);
        tv.setTypeface(BuddyTheme.mono(a), Typeface.BOLD);
        tv.setPadding(dp(a, 2), dp(a, 12), dp(a, 2), dp(a, 5));
        return tv;
    }

    private static EditText input(Activity a, String hint, String value, int text, int faint, int bg, int border) {
        EditText ed = new EditText(a);
        ed.setHint(hint);
        ed.setText(value == null ? "" : value);
        ed.setTextColor(text);
        ed.setHintTextColor(faint);
        ed.setTextSize(12.5f);
        ed.setSingleLine(true);
        ed.setBackground(BuddyTheme.round(bg, border, dp(a, 11), dp(a, 1)));
        ed.setPadding(dp(a, 11), dp(a, 9), dp(a, 11), dp(a, 9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(a, 6);
        ed.setLayoutParams(lp);
        return ed;
    }

    private static TextView wideBtn(Activity a, String txt, boolean primary, int c1, int c2, int border, int textCol) {
        TextView tv = new TextView(a);
        tv.setText(txt);
        tv.setTextColor(textCol);
        tv.setTextSize(12f);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setGravity(Gravity.CENTER);
        tv.setTypeface(BuddyTheme.sans(a), primary ? Typeface.BOLD : Typeface.NORMAL);
        tv.setPadding(dp(a, 12), dp(a, 8), dp(a, 12), dp(a, 8));
        tv.setBackground(primary
                ? BuddyTheme.gradientRound(c1, c2, BuddyTheme.withAlpha(0xFFFFFFFF, 55), dp(a, 13), Math.max(1, dp(a, 1)))
                : BuddyTheme.round(c1, border, dp(a, 12), dp(a, 1)));
        tv.setElevation(dp(a, primary ? 3 : 1));
        BuddyTheme.attachInteractive(tv, 0.96f);
        return tv;
    }

    private static LinearLayout.LayoutParams topMargin(Activity a, int mDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 38));
        lp.topMargin = dp(a, mDp);
        return lp;
    }

    private static int dp(Activity a, float v) {
        return BuddyTheme.dp(a, v);
    }
}
