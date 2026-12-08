package com.heroes.gpt;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * HEROESGPT v17.0.0 — Autonomous GitHub Deployment, APK Build & Release Pipeline.
 * <p>
 * Automatically invoked when the HEROES AGENTS Auto-Perfect Loop hits {@code 100/100}:
 * <ol>
 *   <li>Brand-new project → auto-creates a <b>NEW</b> GitHub repository with a strictly
 *       English, sanitized, lowercase, hyphenated name derived from the app name/goal.</li>
 *   <li>Existing project (already linked to this chat) → pushes updates to the existing repo.</li>
 *   <li>Packages the complete merged Android project + {@code .github/workflows/build-apk.yml}.</li>
 *   <li>Triggers GitHub Actions workflow if push trigger hasn't started yet and polls progress.</li>
 *   <li>Waits for signed GitHub Release publication, extracts the direct {@code .apk}
 *       {@code browser_download_url}, and surfaces a prominent clickable download card.</li>
 * </ol>
 */
public final class AutoDeployManager {

    public enum Phase {
        IDLE,
        NEEDS_TOKEN,
        CREATING_REPO,
        PUSHING_CODE,
        BUILDING_APK,
        PUBLISHING_RELEASE,
        DONE,
        FAILED
    }

    public static final class DeployState {
        public Phase phase = Phase.IDLE;
        public int step = 0;            // 1..4
        public int score = 100;
        public boolean isNewRepo = true;
        public String repoSlug = "";    // strictly English hyphenated name
        public String repoFullName = "";
        public String branch = "main";
        public String repoUrl = "";
        public String actionsUrl = "";
        public String releaseUrl = "";
        public String releaseTag = "";
        public String apkName = "";
        public String apkDownloadUrl = "";
        public long apkSizeBytes = 0L;
        public String pagesUrl = "";
        public int filesUploaded = 0;
        public String statusAr = "";
        public String errorAr = "";
        public int pollTick = 0;
        public final AtomicBoolean cancelled = new AtomicBoolean(false);

        public String sizeLabel() {
            if (apkSizeBytes <= 0L) return "";
            if (apkSizeBytes >= 1024L * 1024L) {
                return String.format(Locale.US, "%.2f MB", apkSizeBytes / (1024.0 * 1024.0));
            }
            return String.format(Locale.US, "%.1f KB", apkSizeBytes / 1024.0);
        }

        public DeployState copy() {
            DeployState s = new DeployState();
            s.phase = phase;
            s.step = step;
            s.score = score;
            s.isNewRepo = isNewRepo;
            s.repoSlug = repoSlug;
            s.repoFullName = repoFullName;
            s.branch = branch;
            s.repoUrl = repoUrl;
            s.actionsUrl = actionsUrl;
            s.releaseUrl = releaseUrl;
            s.releaseTag = releaseTag;
            s.apkName = apkName;
            s.apkDownloadUrl = apkDownloadUrl;
            s.apkSizeBytes = apkSizeBytes;
            s.pagesUrl = pagesUrl;
            s.filesUploaded = filesUploaded;
            s.statusAr = statusAr;
            s.errorAr = errorAr;
            s.pollTick = pollTick;
            return s;
        }
    }

    public interface Listener {
        void onUpdate(DeployState state);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String PROTECTED_SELF_REPO = "m777m44/heroesgpt";

    private AutoDeployManager() {}

    /** Returns the existing linked GitHub repo for a conversation (or empty for brand-new project). */
    public static String linkedRepoForChat(Context ctx, String conversationId) {
        if (ctx == null || conversationId == null || conversationId.trim().isEmpty()) return "";
        String key = "chat_repo_" + sanitizeKey(conversationId);
        String val = Stores.setting(ctx, key);
        if (val == null) return "";
        val = val.trim();
        if (!val.contains("/") || PROTECTED_SELF_REPO.equalsIgnoreCase(val)) return "";
        return val;
    }

    public static void saveLinkedRepoForChat(Context ctx, String conversationId, String fullRepo) {
        if (ctx == null || conversationId == null || fullRepo == null) return;
        String clean = fullRepo.trim();
        if (!clean.contains("/") || PROTECTED_SELF_REPO.equalsIgnoreCase(clean)) return;
        Stores.setSetting(ctx, "chat_repo_" + sanitizeKey(conversationId), clean);
    }

    public static boolean isAutoDeployEnabled(Context ctx) {
        String v = Stores.setting(ctx, "auto_deploy_100");
        return v == null || v.isEmpty() || !"false".equalsIgnoreCase(v.trim());
    }

    /**
     * Launches the asynchronous Auto-Deploy pipeline and returns the live cancellable {@link DeployState}.
     */
    public static DeployState launch(Context ctx,
                                     String conversationId,
                                     String appTitle,
                                     String goalPrompt,
                                     List<CodeArtifacts.Artifact> artifacts,
                                     int score,
                                     Listener listener) {
        final Context appCtx = ctx.getApplicationContext();
        final List<CodeArtifacts.Artifact> files = artifacts == null
                ? new ArrayList<>() : new ArrayList<>(artifacts);
        final DeployState st = new DeployState();
        st.score = score;
        st.repoSlug = ProjectPackager.englishRepoSlug(appTitle, goalPrompt, files);

        final String existingLinked = linkedRepoForChat(appCtx, conversationId);
        st.isNewRepo = existingLinked.isEmpty();
        if (!st.isNewRepo) {
            st.repoFullName = existingLinked;
            st.repoUrl = "https://github.com/" + existingLinked;
            st.actionsUrl = st.repoUrl + "/actions";
            st.releaseUrl = st.repoUrl + "/releases";
        }

        if (score != 100) {
            st.phase = Phase.FAILED;
            st.errorAr = "Auto-deploy requires a verified 100/100 evaluation.";
            emit(listener, st);
            return st;
        }
        if (files.isEmpty()) {
            st.phase = Phase.FAILED;
            st.errorAr = AppLocale.t(appCtx, "No code files ready for auto-deploy.", "لا توجد ملفات كود جاهزة للنشر التلقائي.");
            emit(listener, st);
            return st;
        }

        // v18.0.0 Studio Core Secret Sweep — auto-redact any accidental keys before pushing to GitHub!
        try {
            StudioCoreEngine.sweepSecrets(files, true);
            StudioCoreEngine.saveSnapshot(appCtx, conversationId, "Pre-Deploy " + st.repoSlug, score, files);
        } catch (Throwable ignored) {}

        final String token = ProjectPackager.savedGitHubToken(appCtx);
        if (token.isEmpty()) {
            st.phase = Phase.NEEDS_TOKEN;
            st.step = 0;
            st.statusAr = st.isNewRepo
                    ? ("جاهز لإنشاء مستودع إنجليزي جديد: " + st.repoSlug + " وبناء APK تلقائيًا")
                    : ("جاهز لتحديث المستودع: " + existingLinked + " وبناء APK تلقائيًا");
            emit(listener, st);
            return st;
        }

        final String safeTitle = deriveCleanTitle(appTitle, st.repoSlug);
        st.phase = Phase.CREATING_REPO;
        st.step = 1;
        st.statusAr = st.isNewRepo
                ? ("1/4 جارٍ إنشاء مستودع GitHub جديد (" + st.repoSlug + ")…")
                : ("1/4 جارٍ تجهيز المستودع الحالي (" + existingLinked + ")…");
        emit(listener, st);

        Thread t = new Thread(() -> runPipeline(
                appCtx, token, conversationId, existingLinked, safeTitle, files, st, listener),
                "heroes-auto-deploy");
        t.setDaemon(true);
        t.start();
        return st;
    }

    private static void runPipeline(Context ctx,
                                    String token,
                                    String conversationId,
                                    String existingLinked,
                                    String appTitle,
                                    List<CodeArtifacts.Artifact> files,
                                    DeployState st,
                                    Listener listener) {
        try {
            if (st.cancelled.get()) return;
            String login = Github.validateToken(token);
            if (login == null || login.trim().isEmpty()) {
                fail(st, listener, "GitHub Token غير صالح أو منتهي الصلاحية — حدّثه من الإعدادات ثم أعد المحاولة.");
                return;
            }

            // ===== STEP 1: Create NEW strictly-English repo OR reuse existing project repo =====
            String targetRepo;
            if (!existingLinked.isEmpty()) {
                targetRepo = existingLinked;
                st.isNewRepo = false;
            } else {
                st.isNewRepo = true;
                String baseSlug = st.repoSlug;
                String created = "";
                String desc = "Built, perfected (100/100) & auto-deployed with HEROESGPT";
                for (int attempt = 0; attempt < 5; attempt++) {
                    String candidate = attempt == 0
                            ? baseSlug
                            : (trimSlug(baseSlug, 32) + (attempt <= 3 ? ("-v" + (attempt + 1))
                            : ("-" + (System.currentTimeMillis() % 10000L))));
                    st.repoSlug = candidate;
                    st.statusAr = "1/4 إنشاء المستودع الجديد " + login + "/" + candidate + "…";
                    emit(listener, st);
                    try {
                        created = Github.createRepo(token, candidate, desc, false);
                        if (created != null && !created.isEmpty()) break;
                    } catch (Exception e) {
                        String em = String.valueOf(e.getMessage());
                        if (em.contains("422") || em.toLowerCase(Locale.US).contains("already exists")) {
                            continue; // name taken on user's account -> try next clean English hyphenated name
                        }
                        throw e;
                    }
                }
                if (created == null || created.isEmpty()) {
                    throw new Exception("تعذّر إنشاء مستودع جديد على GitHub (" + baseSlug + ")");
                }
                targetRepo = created;
                // Brief settle wait so GitHub finishes auto_init initial commit
                sleepQuiet(1800L);
            }

            if (st.cancelled.get()) return;
            st.repoFullName = targetRepo;
            st.repoUrl = "https://github.com/" + targetRepo;
            st.actionsUrl = st.repoUrl + "/actions";
            st.releaseUrl = st.repoUrl + "/releases";
            saveLinkedRepoForChat(ctx, conversationId, targetRepo);

            // Snapshot any prior workflow run ID so we only track our fresh run
            long previousRunId = 0L;
            try {
                ProjectPackager.RunStatus prev = ProjectPackager.latestWorkflowRun(token, targetRepo, "build-apk.yml");
                if (prev != null) previousRunId = prev.runId;
            } catch (Throwable ignored) {}

            // ===== STEP 2: Package Android project + workflow & commit =====
            st.phase = Phase.PUSHING_CODE;
            st.step = 2;
            String pkg = ProjectPackager.sanitizePkg("", st.repoSlug);
            List<Github.Entry> bundle = ProjectPackager.buildBundle(appTitle, pkg, files, true);
            st.statusAr = "2/4 رفع " + bundle.size() + " ملف إلى " + targetRepo + "…";
            emit(listener, st);

            String commitMsg = st.isNewRepo
                    ? ("HEROESGPT Auto-Deploy: initial 100/100 release (" + files.size() + " files)")
                    : ("HEROESGPT Auto-Deploy: update perfected 100/100 build (" + files.size() + " files)");
            Github.CommitResult cr = Github.commitAll(token, targetRepo, bundle, "", commitMsg, "");
            st.branch = (cr.branch == null || cr.branch.isEmpty()) ? "main" : cr.branch;
            st.filesUploaded = cr.uploaded;

            if (ProjectPackager.detectKind(files) == ProjectPackager.ProjectKind.WEB_APP) {
                st.pagesUrl = ProjectPackager.tryEnableGitHubPages(token, targetRepo, st.branch);
            }
            if (st.cancelled.get()) return;

            // ===== STEP 3: Trigger / Poll GitHub Actions APK Build =====
            st.phase = Phase.BUILDING_APK;
            st.step = 3;
            st.statusAr = "3/4 تم الرفع (" + cr.uploaded + " ملف) · بدء بناء APK عبر GitHub Actions…";
            emit(listener, st);

            boolean dispatchedManual = false;
            boolean buildSucceeded = false;
            long trackedRunId = 0L;
            long trackedRunNumber = 0L;

            for (int tick = 1; tick <= 44; tick++) {
                if (st.cancelled.get()) return;
                sleepQuiet(tick == 1 ? 4500L : 9500L);
                if (st.cancelled.get()) return;
                st.pollTick = tick;

                try {
                    ProjectPackager.RunStatus rs = ProjectPackager.latestWorkflowRun(token, targetRepo, "build-apk.yml");
                    if (rs != null && rs.runId != previousRunId && cr.commitSha.equals(rs.headSha)) {
                        trackedRunId = rs.runId;
                        trackedRunNumber = rs.runNumber;
                        if (rs.htmlUrl != null && !rs.htmlUrl.isEmpty()) {
                            st.actionsUrl = rs.htmlUrl;
                        }
                        if ("completed".equalsIgnoreCase(rs.status)) {
                            if ("success".equalsIgnoreCase(rs.conclusion)) {
                                buildSucceeded = true;
                                break;
                            } else {
                                fail(st, listener, "فشل بناء APK في GitHub Actions ("
                                        + rs.conclusion + ") — افتح السجل للتفاصيل أو أعد المحاولة.");
                                return;
                            }
                        } else {
                            String phaseLabel = "queued".equalsIgnoreCase(rs.status)
                                    ? "في قائمة الانتظار" : "قيد البناء والتوقيع";
                            st.statusAr = "3/4 بناء APK السحابي: " + phaseLabel
                                    + " (" + (tick * 9) + "ث)…";
                            emit(listener, st);
                        }
                    } else if (!dispatchedManual && tick >= 2) {
                        dispatchedManual = true;
                        try {
                            Github.dispatchBuild(token, targetRepo, "build-apk.yml", st.branch);
                            st.statusAr = "3/4 تم تفعيل Workflow بناء APK تلقائيًا…";
                            emit(listener, st);
                        } catch (Throwable ignored) {}
                    } else {
                        st.statusAr = "3/4 انتظار انطلاق GitHub Actions (" + (tick * 9) + "ث)…";
                        emit(listener, st);
                    }
                } catch (Throwable ignored) {
                    // transient network blip while polling -> keep waiting gracefully
                }
            }

            if (!buildSucceeded && trackedRunId == 0L) {
                fail(st, listener, "لم يبدأ GitHub Actions بعد — تأكد من تفعيل صلاحية workflow في التوكن أو افتح صفحة Actions.");
                return;
            }
            if (!buildSucceeded) {
                fail(st, listener, "البناء لا يزال قيد التنفيذ على GitHub Actions — افتح صفحة Releases خلال دقيقة لتحميل APK.");
                return;
            }

            // ===== STEP 4: Fetch GitHub Release & Extract Direct APK Download Link =====
            st.phase = Phase.PUBLISHING_RELEASE;
            st.step = 4;
            st.statusAr = "4/4 نجح البناء! جارٍ استخراج رابط تحميل APK المباشر…";
            emit(listener, st);

            ProjectPackager.ReleaseApk rel = null;
            for (int rTry = 0; rTry < 4; rTry++) {
                if (st.cancelled.get()) return;
                try {
                    ProjectPackager.ReleaseApk cand = ProjectPackager.latestReleaseApk(token, targetRepo);
                    if (cand != null && cand.apkUrl != null && cand.apkUrl.startsWith("https://")
                            && trackedRunNumber > 0 && ("v1.0." + trackedRunNumber).equals(cand.tag)) {
                        rel = cand;
                        break;
                    }
                } catch (Throwable ignored) {}
                sleepQuiet(3000L);
            }

            if (rel != null && rel.apkUrl != null && !rel.apkUrl.isEmpty()) {
                st.phase = Phase.DONE;
                st.step = 4;
                st.releaseTag = rel.tag == null ? "latest" : rel.tag;
                st.releaseUrl = (rel.releaseUrl != null && !rel.releaseUrl.isEmpty())
                        ? rel.releaseUrl : (st.repoUrl + "/releases/latest");
                st.apkName = (rel.apkName != null && !rel.apkName.isEmpty())
                        ? rel.apkName : (st.repoSlug + ".apk");
                st.apkDownloadUrl = rel.apkUrl;
                st.apkSizeBytes = rel.sizeBytes;
                st.statusAr = "✅ اكتمل النشر التلقائي بنجاح! (" + st.releaseTag + ")";
                emit(listener, st);
            } else {
                fail(st, listener, "نجح البناء لكن لم يُعثر على ملف APK منشور؛ تحقق من صفحة Releases.");
            }
        } catch (Throwable e) {
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            fail(st, listener, "تعذّر النشر التلقائي: " + msg);
        }
    }

    private static void fail(DeployState st, Listener listener, String msg) {
        st.phase = Phase.FAILED;
        st.errorAr = msg;
        st.statusAr = "⚠️ " + msg;
        emit(listener, st);
    }

    private static void emit(Listener listener, DeployState st) {
        if (listener == null) return;
        final DeployState snap = st.copy();
        MAIN.post(() -> listener.onUpdate(snap));
    }

    private static void sleepQuiet(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }

    private static String trimSlug(String slug, int max) {
        if (slug == null) return "heroes-app";
        if (slug.length() <= max) return slug;
        return slug.substring(0, max).replaceAll("-+$", "");
    }

    private static String sanitizeKey(String s) {
        return s.replaceAll("[^A-Za-z0-9_\\-]", "_");
    }

    private static String deriveCleanTitle(String rawTitle, String fallbackSlug) {
        if (rawTitle != null) {
            String t = rawTitle.trim();
            if (!t.isEmpty() && t.length() <= 36) return t;
        }
        String[] parts = fallbackSlug.split("-");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.length() > 0 ? sb.toString() : "HEROESGPT App";
    }
}
