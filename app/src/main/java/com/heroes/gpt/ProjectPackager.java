package com.heroes.gpt;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * HEROESGPT v14 — Unified Project Merger, APK Cloud Builder & Publisher.
 * <p>
 * Merges all extracted chat/team code artifacts into a complete buildable project:
 * - Web projects (HTML/CSS/JS/SVG): wraps inside a full Android WebView APK project +
 *   copies web files into {@code web/} for instant GitHub Pages publishing +
 *   generates {@code .github/workflows/build-apk.yml} that signs & publishes APK on GitHub Releases.
 * - Native Android projects (Java/Kotlin/XML/Gradle): organizes into standard Gradle layout +
 *   fills missing boilerplate + generates {@code .github/workflows/build-apk.yml}.
 * - Multi-language projects (Python/Node/Go/etc): organizes cleanly + generates README + release workflow.
 * - Supports local ZIP export to {@code Downloads/HEROESGPT/}, Sketchware Pro (.swb) export,
 *   GitHub push, GitHub Pages activation, live GitHub Actions status polling, and Release APK download.
 * <p>
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class ProjectPackager {

    private ProjectPackager() {}

    public enum ProjectKind {
        WEB_APP,
        ANDROID_NATIVE,
        MULTI_LANG
    }

    public static final class RunStatus {
        public long runId;
        public long runNumber;
        public String headSha = "";
        public String status = "";       // queued, in_progress, completed
        public String conclusion = "";   // success, failure, cancelled, ""
        public String htmlUrl = "";
    }

    public static final class ReleaseApk {
        public String tag = "";
        public String releaseUrl = "";
        public String apkUrl = "";
        public String apkName = "";
        public long sizeBytes;
    }

    public static ProjectKind detectKind(List<CodeArtifacts.Artifact> files) {
        if (files == null || files.isEmpty()) return ProjectKind.MULTI_LANG;
        boolean hasAndroid = false;
        boolean hasWeb = false;
        for (CodeArtifacts.Artifact a : files) {
            if (a == null) continue;
            String ext = a.ext == null ? "" : a.ext.toLowerCase(Locale.US);
            String c = a.content == null ? "" : a.content;
            if ("java".equals(ext) || "kt".equals(ext) || "gradle".equals(ext)
                    || ("xml".equals(ext) && (c.contains("xmlns:android") || c.contains("<manifest")))) {
                hasAndroid = true;
            }
            if ("html".equals(ext) || "htm".equals(ext) || "css".equals(ext) || "js".equals(ext)) {
                hasWeb = true;
            }
        }
        if (hasAndroid) return ProjectKind.ANDROID_NATIVE;
        if (hasWeb) return ProjectKind.WEB_APP;
        return ProjectKind.MULTI_LANG;
    }

    public static String kindLabel(ProjectKind k) {
        switch (k) {
            case WEB_APP: return "تطبيق ويب ← Android WebView APK + GitHub Pages";
            case ANDROID_NATIVE: return "تطبيق Android أصلي ← Gradle Signed APK";
            default: return "مشروع متعدد اللغات ← GitHub + Release Package";
        }
    }

    public static String sanitizePkg(String raw, String fallbackSlug) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.US);
        if (s.isEmpty() || !s.contains(".")) s = "com.heroes." + slugify(fallbackSlug);
        StringBuilder result = new StringBuilder();
        for (String part : s.split("\\.", -1)) {
            part = part.replaceAll("[^a-z0-9_]", "_").replaceAll("_+", "_");
            if (part.isEmpty()) part = "app";
            if (!Character.isLetter(part.charAt(0))) part = "app_" + part;
            if (result.length() > 0) result.append('.');
            result.append(part);
        }
        return result.toString();
    }

    /** Curated Arabic → strictly-English hyphenated app-domain dictionary for clean GitHub repo names. */
    private static final String[][] AR_TO_EN_TERMS = {
            {"حاسبة علمية", "scientific-calculator"},
            {"الة حاسبة", "smart-calculator"},
            {"آلة حاسبة", "smart-calculator"},
            {"حاسبة", "calculator"},
            {"تحويل عملات", "currency-converter"},
            {"العملات", "currency-converter"},
            {"تحويل وحدات", "unit-converter"},
            {"الوحدات", "unit-converter"},
            {"كلمات مرور", "password-vault"},
            {"كلمة مرور", "password-manager"},
            {"اكس او", "tic-tac-toe"},
            {"كرة قدم", "football-game"},
            {"سباق سيارات", "car-racing-game"},
            {"سباق", "racing-game"},
            {"سيارات", "car-game"},
            {"فضاء", "space-shooter"},
            {"ثعبان", "snake-game"},
            {"شطرنج", "chess-game"},
            {"سودوكو", "sudoku-game"},
            {"ذاكرة", "memory-game"},
            {"ألغاز", "puzzle-game"},
            {"الغاز", "puzzle-game"},
            {"بازل", "puzzle-game"},
            {"اختبار", "quiz-app"},
            {"كويز", "quiz-app"},
            {"مسابقة", "trivia-quiz"},
            {"مهام", "task-manager"},
            {"ملاحظات", "notes-app"},
            {"مذكرة", "notebook-app"},
            {"مفكرة", "notepad-app"},
            {"تقويم", "calendar-app"},
            {"تذكير", "reminder-app"},
            {"منبه", "alarm-clock"},
            {"بومودورو", "pomodoro-timer"},
            {"مؤقت", "timer-app"},
            {"ساعة", "clock-app"},
            {"طقس", "weather-app"},
            {"قرآن", "quran-reader"},
            {"قران", "quran-reader"},
            {"أذكار", "adhkar-app"},
            {"اذكار", "adhkar-app"},
            {"تسبيح", "tasbih-counter"},
            {"صلاة", "prayer-times"},
            {"مصاريف", "expense-tracker"},
            {"مصروفات", "expense-tracker"},
            {"ميزانية", "budget-tracker"},
            {"محفظة", "wallet-app"},
            {"فواتير", "invoice-manager"},
            {"متجر", "online-store"},
            {"تسوق", "shopping-app"},
            {"مطعم", "restaurant-app"},
            {"توصيل", "delivery-app"},
            {"حجز", "booking-app"},
            {"وصفات", "recipe-book"},
            {"طبخ", "cooking-app"},
            {"موسيقى", "music-player"},
            {"صوتيات", "audio-player"},
            {"راديو", "radio-player"},
            {"بيانو", "piano-studio"},
            {"فيديو", "video-player"},
            {"كاميرا", "camera-app"},
            {"صور", "photo-gallery"},
            {"رسم", "drawing-studio"},
            {"تصميم", "design-studio"},
            {"ألوان", "color-palette"},
            {"الوان", "color-palette"},
            {"دردشة", "chat-app"},
            {"محادثة", "messenger-app"},
            {"ترجمة", "translator-app"},
            {"مترجم", "translator-app"},
            {"قاموس", "dictionary-app"},
            {"أخبار", "news-reader"},
            {"اخبار", "news-reader"},
            {"لياقة", "fitness-tracker"},
            {"رياضة", "workout-app"},
            {"صحة", "health-tracker"},
            {"دواء", "medicine-reminder"},
            {"ماء", "water-tracker"},
            {"باركود", "qr-scanner"},
            {"ماسح", "doc-scanner"},
            {"ملفات", "file-manager"},
            {"محرر", "code-editor"},
            {"خرائط", "maps-app"},
            {"بوصلة", "compass-app"},
            {"كشاف", "flashlight-app"},
            {"مدرسة", "school-portal"},
            {"طلاب", "student-manager"},
            {"تعليم", "learning-app"},
            {"حساب", "finance-app"},
            {"مكتبة", "book-library"},
            {"كتب", "ebook-reader"},
            {"لعبة", "arcade-game"},
            {"العاب", "arcade-games"},
            {"ألعاب", "arcade-games"},
            {"ذكي", "smart"},
            {"احترافي", "pro"},
            {"سريع", "fast"},
            {"عصري", "modern"},
            {"نيون", "neon"}
    };

    private static final Set<String> REPO_STOP_WORDS = new HashSet<>(java.util.Arrays.asList(
            "the", "and", "for", "with", "that", "this", "from", "make", "build", "create",
            "write", "generate", "give", "want", "please", "need", "new", "nice", "good",
            "best", "beautiful", "android", "apk", "html", "css", "js", "index", "file",
            "web", "webview", "using", "into", "complete", "full", "working", "very", "more"
    ));

    public static String slugify(String raw) {
        return englishRepoSlug(raw, null, null);
    }

    /**
     * Generates a strictly English, sanitized, lowercase, hyphenated GitHub repository name
     * derived from the app name, HTML title, or goal prompt (including Arabic prompts).
     * Guaranteed to match {@code ^[a-z][a-z0-9-]*[a-z0-9]$} (ASCII only, max 40 chars).
     */
    public static String englishRepoSlug(String appName,
                                         String goalPrompt,
                                         List<CodeArtifacts.Artifact> artifacts) {
        List<String> parts = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        // 1) Inspect HTML <title> first if present and contains Latin English words
        if (artifacts != null) {
            for (CodeArtifacts.Artifact a : artifacts) {
                if (a != null && a.content != null && ("html".equalsIgnoreCase(a.ext) || "htm".equalsIgnoreCase(a.ext))) {
                    java.util.regex.Matcher m = java.util.regex.Pattern
                            .compile("(?is)<title>\\s*([^<]{2,50})\\s*</title>")
                            .matcher(a.content);
                    if (m.find()) {
                        extractEnglishWords(m.group(1), parts, seen, 3);
                    }
                    break;
                }
            }
        }

        // 2) Inspect explicit appName for English words
        if (parts.isEmpty() && appName != null) {
            extractEnglishWords(appName, parts, seen, 4);
        }

        // 3) Map Arabic domain keywords from appName + goalPrompt + HTML title to clean English slugs
        StringBuilder arPool = new StringBuilder();
        if (appName != null) arPool.append(appName).append(' ');
        if (goalPrompt != null) arPool.append(goalPrompt).append(' ');
        if (artifacts != null && !artifacts.isEmpty() && artifacts.get(0) != null && artifacts.get(0).content != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?is)<title>\\s*([^<]{2,50})\\s*</title>")
                    .matcher(artifacts.get(0).content);
            if (m.find()) arPool.append(m.group(1)).append(' ');
        }
        String arNorm = normalizeArabic(arPool.toString());
        if (parts.size() < 2 && !arNorm.isEmpty()) {
            for (String[] pair : AR_TO_EN_TERMS) {
                String arKey = normalizeArabic(pair[0]);
                if (arNorm.contains(arKey)) {
                    for (String tok : pair[1].split("-")) {
                        if (!tok.isEmpty() && seen.add(tok) && parts.size() < 4) {
                            parts.add(tok);
                        }
                    }
                    if (parts.size() >= 3) break;
                }
            }
        }

        // 4) Inspect goalPrompt for meaningful English words if still sparse
        if (parts.isEmpty() && goalPrompt != null) {
            extractEnglishWords(goalPrompt, parts, seen, 3);
        }

        // 5) Inspect Java/Kotlin class name in artifacts if present
        if (parts.isEmpty() && artifacts != null) {
            for (CodeArtifacts.Artifact a : artifacts) {
                if (a == null || a.fileName == null) continue;
                String base = CodeArtifacts.shortName(a.fileName).replaceAll("\\.[^.]+$", "");
                if (!base.equalsIgnoreCase("index") && !base.equalsIgnoreCase("main")
                        && !base.equalsIgnoreCase("mainactivity") && !base.equalsIgnoreCase("app")) {
                    String splitCamel = base.replaceAll("([a-z])([A-Z])", "$1-$2");
                    extractEnglishWords(splitCamel, parts, seen, 3);
                    if (!parts.isEmpty()) break;
                }
            }
        }

        // 6) Ensure at least one domain-descriptive noun & optional -app suffix if single generic word
        if (parts.isEmpty()) {
            parts.add("heroes");
            parts.add("smart");
            parts.add("app");
        } else if (parts.size() == 1 && !parts.get(0).endsWith("app") && !parts.get(0).endsWith("game")) {
            parts.add("app");
        }

        StringBuilder joined = new StringBuilder();
        for (String p : parts) {
            String clean = p.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
            if (clean.isEmpty()) continue;
            if (joined.length() > 0) joined.append('-');
            joined.append(clean);
            if (joined.length() >= 34) break;
        }
        String out = joined.toString().replaceAll("-{2,}", "-").replaceAll("^-+|-+$", "");
        if (out.isEmpty() || !Character.isLetter(out.charAt(0))) {
            out = "heroes-" + (out.isEmpty() ? "app" : out);
        }
        if (out.length() > 38) {
            out = out.substring(0, 38).replaceAll("-+$", "");
        }
        if (out.length() < 3) out = "heroes-app";
        return out;
    }

    private static void extractEnglishWords(String src, List<String> out, Set<String> seen, int maxAdd) {
        if (src == null || src.isEmpty()) return;
        String lower = src.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase(Locale.US);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[a-z][a-z0-9]{1,18}").matcher(lower);
        int added = 0;
        while (m.find() && added < maxAdd && out.size() < 4) {
            String w = m.group();
            if (REPO_STOP_WORDS.contains(w)) continue;
            if ("heroesgpt".equals(w)) continue;
            if (seen.add(w)) {
                out.add(w);
                added++;
            }
        }
    }

    private static String normalizeArabic(String s) {
        if (s == null) return "";
        return s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
                .replace('ى', 'ي').replace('ة', 'ه')
                .replaceAll("[\\u064B-\\u0652\\u0640]", "")
                .toLowerCase(Locale.ROOT);
    }

    /**
     * Builds the complete merged file tree ready for GitHub push or ZIP export.
     */
    public static List<Github.Entry> buildBundle(String appName,
                                                 String packageName,
                                                 List<CodeArtifacts.Artifact> artifacts,
                                                 boolean forceWebApkWrapper) {
        String title = (appName == null || appName.trim().isEmpty()) ? "HEROESGPT App" : appName.trim();
        String slug = slugify(title);
        String pkg = sanitizePkg(packageName, slug);
        String pkgPath = pkg.replace('.', '/');
        ProjectKind kind = detectKind(artifacts);
        if (forceWebApkWrapper && kind == ProjectKind.MULTI_LANG) {
            throw new IllegalArgumentException("A non-web project needs an Android build configuration; a WebView cannot compile Rust, C/C++, Python or shell files.");
        }

        List<Github.Entry> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        if (kind == ProjectKind.WEB_APP) {
            boolean hasIndex = false;
            for (CodeArtifacts.Artifact a : artifacts) {
                if (a == null || a.content == null) continue;
                String rel = a.fileName == null ? "" : a.fileName.replace('\\', '/');
                if (rel.isEmpty() || rel.startsWith("/") || rel.contains("../") || rel.contains("//"))
                    throw new IllegalArgumentException("Invalid project path: " + rel);
                if (seen.contains("app/src/main/assets/www/" + rel))
                    throw new IllegalArgumentException("Duplicate project path: " + rel + ". Select one version before building.");
                if ("index.html".equalsIgnoreCase(rel)) hasIndex = true;
                addUnique(out, seen, "app/src/main/assets/www/" + rel, a.content);
                addUnique(out, seen, "docs/" + rel, a.content); // GitHub Pages ready!
            }
            if (!hasIndex) {
                String merged = CodeArtifacts.mergeWebPreviewHtml(artifacts,
                        artifacts.isEmpty() ? null : artifacts.get(0));
                addUnique(out, seen, "app/src/main/assets/www/index.html", merged);
                addUnique(out, seen, "docs/index.html", merged);
            }
            addUnique(out, seen, "settings.gradle", settingsGradle(slug));
            addUnique(out, seen, "build.gradle", rootBuildGradle(false));
            addUnique(out, seen, "gradle.properties", gradleProperties());
            addUnique(out, seen, "app/build.gradle", appBuildGradle(pkg, false));
            addUnique(out, seen, "app/src/main/AndroidManifest.xml", webViewManifest(pkg));
            addUnique(out, seen, "app/src/main/java/" + pkgPath + "/MainActivity.java", webViewMainActivity(pkg));
            addUnique(out, seen, "app/src/main/res/values/strings.xml", stringsXml(title));
            addUnique(out, seen, "app/src/main/res/values/styles.xml", stylesXml());
            addUnique(out, seen, ".github/workflows/build-apk.yml", githubApkWorkflow(slug, true));
            addUnique(out, seen, "README.md", readmeMd(title, pkg, kind, artifacts));
        } else if (kind == ProjectKind.ANDROID_NATIVE) {
            boolean hasKotlin = false;
            boolean hasManifest = false;
            boolean hasAppGradle = false;
            boolean hasRootGradle = false;
            boolean hasSettings = false;
            boolean hasStrings = false;
            boolean hasStyles = false;
            for (CodeArtifacts.Artifact a : artifacts) {
                if (a == null || a.content == null) continue;
                if ("kt".equals(a.ext)) hasKotlin = true;
                String target = mapAndroidPath(a, pkgPath);
                if ("app/src/main/AndroidManifest.xml".equals(target)) hasManifest = true;
                if ("app/build.gradle".equals(target) || "app/build.gradle.kts".equals(target)) hasAppGradle = true;
                if ("build.gradle".equals(target) || "build.gradle.kts".equals(target)) hasRootGradle = true;
                if ("settings.gradle".equals(target) || "settings.gradle.kts".equals(target)) hasSettings = true;
                if ("app/src/main/res/values/strings.xml".equals(target)) hasStrings = true;
                if ("app/src/main/res/values/styles.xml".equals(target)) hasStyles = true;
                addUnique(out, seen, target, a.content);
            }
            if (!hasSettings) addUnique(out, seen, "settings.gradle", settingsGradle(slug));
            if (!hasRootGradle) addUnique(out, seen, "build.gradle", rootBuildGradle(hasKotlin));
            addUnique(out, seen, "gradle.properties", gradleProperties());
            if (!hasAppGradle) addUnique(out, seen, "app/build.gradle", appBuildGradle(pkg, hasKotlin));
            if (!hasManifest) addUnique(out, seen, "app/src/main/AndroidManifest.xml", webViewManifest(pkg));
            if (!hasStrings) addUnique(out, seen, "app/src/main/res/values/strings.xml", stringsXml(title));
            if (!hasStyles) addUnique(out, seen, "app/src/main/res/values/styles.xml", stylesXml());
            addUnique(out, seen, ".github/workflows/build-apk.yml", githubApkWorkflow(slug, false));
            addUnique(out, seen, "README.md", readmeMd(title, pkg, kind, artifacts));
        } else {
            for (CodeArtifacts.Artifact a : artifacts) {
                if (a == null || a.content == null) continue;
                String path = a.fileName.replace('\\', '/').replaceAll("^/+", "");
                addUnique(out, seen, path, a.content);
            }
            addUnique(out, seen, "README.md", readmeMd(title, pkg, kind, artifacts));
            addUnique(out, seen, ".github/workflows/release-package.yml", githubZipWorkflow(slug));
        }
        return out;
    }

    private static String mapAndroidPath(CodeArtifacts.Artifact a, String pkgPath) {
        String p = a.fileName.replace('\\', '/').replaceAll("^/+", "");
        if (p.startsWith("app/") || p.equals("settings.gradle") || p.equals("build.gradle")
                || p.startsWith(".github/")) {
            return p;
        }
        String base = CodeArtifacts.shortName(p);
        String low = a.content == null ? "" : a.content.toLowerCase(Locale.US);
        if ("AndroidManifest.xml".equalsIgnoreCase(base) || low.contains("<manifest")) {
            return "app/src/main/AndroidManifest.xml";
        }
        if ("java".equals(a.ext) || "kt".equals(a.ext)) {
            return "app/src/main/java/" + pkgPath + "/" + base;
        }
        if ("xml".equals(a.ext)) {
            if (low.contains("<resources")) return "app/src/main/res/values/" + base;
            if (low.contains("<vector") || low.contains("<shape") || low.contains("<selector")) {
                return "app/src/main/res/drawable/" + base;
            }
            if (low.contains("<menu")) return "app/src/main/res/menu/" + base;
            return "app/src/main/res/layout/" + base;
        }
        if ("gradle".equals(a.ext)) {
            if (base.contains("settings")) return "settings.gradle";
            if (low.contains("android {") || low.contains("compilesdk")) return "app/build.gradle";
            return "build.gradle";
        }
        if ("html".equals(a.ext) || "htm".equals(a.ext) || "css".equals(a.ext) || "js".equals(a.ext)) {
            return "app/src/main/assets/www/" + base;
        }
        return p;
    }

    private static void addUnique(List<Github.Entry> list, Set<String> seen, String path, String content) {
        if (path == null || path.isEmpty() || seen.contains(path)) return;
        seen.add(path);
        Github.Entry e = new Github.Entry();
        e.path = path;
        e.content = content == null ? "" : content;
        list.add(e);
    }

    /**
     * Fast No-Gradle APK bundle (from Gpt.Nader.heroes: aapt2 + javac + d8 + zipalign + apksigner).
     * Builds directly on GitHub Actions in ~35 seconds without Gradle daemon overhead!
     */
    public static List<Github.Entry> buildFastNoGradleBundle(Context ctx, String appName,
                                                             String rawPkg, List<CodeArtifacts.Artifact> artifacts) {
        String title = (appName == null || appName.trim().isEmpty()) ? "HEROES App" : appName.trim();
        String slug = slugify(title);
        String pkg = sanitizePkg(rawPkg, slug);
        String pkgPath = pkg.replace('.', '/');
        List<Github.Entry> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        ProjectKind kind = detectKind(artifacts);
        if (kind == ProjectKind.MULTI_LANG) throw new IllegalArgumentException(
                "Fast WebView build cannot compile a multi-language project. Supply an Android build configuration.");
        String wf = HeroesCloudBridge.fastAndroidBuildWorkflow(ctx);
        if (wf != null && !wf.trim().isEmpty()) {
            addUnique(out, seen, ".github/workflows/android-build.yml", wf);
        }

        if (kind == ProjectKind.ANDROID_NATIVE) {
            boolean hasManifest = false;
            for (CodeArtifacts.Artifact a : artifacts) {
                if (a == null || a.content == null) continue;
                String base = CodeArtifacts.shortName(a.fileName);
                if ("AndroidManifest.xml".equalsIgnoreCase(base)) {
                    hasManifest = true;
                    addUnique(out, seen, "AndroidManifest.xml", a.content);
                } else if ("java".equals(a.ext)) {
                    addUnique(out, seen, "src/" + pkgPath + "/" + base,
                            HeroesCloudBridge.normalizeJava(a.content, pkg));
                } else if ("xml".equals(a.ext)) {
                    String lo = a.content.toLowerCase(Locale.US);
                    String sub = lo.contains("<resources") ? "res/values/"
                            : (lo.contains("<vector") || lo.contains("<shape")) ? "res/drawable/"
                            : "res/layout/";
                    addUnique(out, seen, sub + base, a.content);
                } else {
                    addUnique(out, seen, "assets/" + base, a.content);
                }
            }
            if (!hasManifest) {
                addUnique(out, seen, "AndroidManifest.xml",
                        "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                        + "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"" + pkg + "\">\n"
                        + "  <uses-permission android:name=\"android.permission.INTERNET\"/>\n"
                        + "  <application android:label=\"" + title + "\" android:usesCleartextTraffic=\"true\">\n"
                        + "    <activity android:name=\".MainActivity\" android:exported=\"true\">\n"
                        + "      <intent-filter><action android:name=\"android.intent.action.MAIN\"/>\n"
                        + "        <category android:name=\"android.intent.category.LAUNCHER\"/></intent-filter>\n"
                        + "    </activity>\n  </application>\n</manifest>\n");
            }
        } else {
            // Instant WebView wrapper around merged HTML/CSS/JS app/game!
            String html = CodeArtifacts.mergeWebPreviewHtml(artifacts, artifacts.isEmpty() ? null : artifacts.get(0));
            addUnique(out, seen, "assets/index.html", html);
            addUnique(out, seen, "docs/index.html", html);
            addUnique(out, seen, "res/values/strings.xml",
                    "<resources><string name=\"app_name\">" + title.replace("&", "&amp;").replace("<", "&lt;") + "</string></resources>\n");
            addUnique(out, seen, "AndroidManifest.xml",
                    "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                    + "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"" + pkg + "\">\n"
                    + "  <uses-permission android:name=\"android.permission.INTERNET\"/>\n"
                    + "  <application android:label=\"@string/app_name\" android:hardwareAccelerated=\"true\" android:usesCleartextTraffic=\"true\">\n"
                    + "    <activity android:name=\".MainActivity\" android:exported=\"true\" android:configChanges=\"orientation|screenSize|keyboardHidden\">\n"
                    + "      <intent-filter><action android:name=\"android.intent.action.MAIN\"/>\n"
                    + "        <category android:name=\"android.intent.category.LAUNCHER\"/></intent-filter>\n"
                    + "    </activity>\n  </application>\n</manifest>\n");
            addUnique(out, seen, "src/" + pkgPath + "/MainActivity.java",
                    "package " + pkg + ";\nimport android.app.Activity;\nimport android.os.Bundle;\nimport android.view.Window;\n"
                    + "import android.webkit.*;\npublic class MainActivity extends Activity {\n"
                    + "  private WebView wv;\n  @Override protected void onCreate(Bundle b) {\n"
                    + "    super.onCreate(b); requestWindowFeature(Window.FEATURE_NO_TITLE);\n"
                    + "    wv = new WebView(this); WebSettings s = wv.getSettings();\n"
                    + "    s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(true);\n"
                    + "    s.setMediaPlaybackRequiresUserGesture(false); wv.setWebChromeClient(new WebChromeClient());\n"
                    + "    wv.setWebViewClient(new WebViewClient()); setContentView(wv);\n"
                    + "    wv.loadUrl(\"file:///android_asset/index.html\");\n  }\n"
                    + "  @Override public void onBackPressed() { if (wv != null && wv.canGoBack()) wv.goBack(); else super.onBackPressed(); }\n}\n");
        }
        addUnique(out, seen, "README.md", "# " + title + "\n\nBuilt with **HEROESGPT v15.0 (HEROES AGENTS)** · Fast no-Gradle APK pipeline (`aapt2 + javac + d8 + apksigner`).\n\n© 2026 HEROESGPT.\n");
        return out;
    }

    /**
     * v30: adds a generated launcher icon to an Android bundle and points the manifest at it.
     * The resource folder is found from where the manifest sits, so both the Gradle layout
     * and the fast no-Gradle layout are served.
     *
     * @param iconRes paths relative to {@code res/} → file bytes (see {@link AppIconGenerator})
     * @return number of icon files added; 0 when the bundle is not an Android project
     */
    public static int applyIcon(List<Github.Entry> bundle, Map<String, byte[]> iconRes) {
        if (bundle == null || iconRes == null || iconRes.isEmpty()) return 0;
        Github.Entry manifest = null;
        String resRoot = null;
        for (Github.Entry e : bundle) {
            if (e == null || e.path == null) continue;
            if ("app/src/main/AndroidManifest.xml".equals(e.path)) { manifest = e; resRoot = "app/src/main/res/"; break; }
            if ("AndroidManifest.xml".equals(e.path)) { manifest = e; resRoot = "res/"; }
        }
        if (manifest == null || manifest.content == null) return 0;
        Map<String, Github.Entry> byPath = new HashMap<>();
        for (Github.Entry e : bundle) if (e != null && e.path != null) byPath.put(e.path, e);
        int added = 0;
        for (Map.Entry<String, byte[]> ic : iconRes.entrySet()) {
            String path = resRoot + ic.getKey();
            Github.Entry e = byPath.get(path);
            if (e == null) {
                e = new Github.Entry();
                e.path = path;
                bundle.add(e);
            }
            e.bytes = ic.getValue();
            e.content = null;
            added++;
        }
        manifest.content = AdaptiveIconSpec.patchManifest(manifest.content);
        return added;
    }

    /** Saves the merged project as a ZIP archive in Downloads/HEROESGPT/ (API 26–34 safe). */
    public static String exportZipToDownloads(Context c, String appName, List<Github.Entry> entries) throws Exception {
        String fileName = slugify(appName) + "-heroesgpt.zip";
        byte[] zipBytes;
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos)) {
            for (Github.Entry e : entries) {
                if (e == null || e.path == null) continue;
                zos.putNextEntry(new ZipEntry(e.path));
                zos.write(e.bytes != null ? e.bytes
                        : (e.content == null ? "" : e.content).getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
            zos.finish();
            zipBytes = baos.toByteArray();
        }
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/zip");
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/HEROESGPT");
            Uri uri = c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new Exception("تعذّر إنشاء الملف في Downloads/HEROESGPT");
            try (OutputStream os = c.getContentResolver().openOutputStream(uri)) {
                if (os == null) throw new Exception("تعذّر فتح مجرى الكتابة");
                os.write(zipBytes);
            }
            return "Downloads/HEROESGPT/" + fileName + " (" + (zipBytes.length / 1024 + 1) + " KB)";
        } else {
            File dir = new File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "HEROESGPT");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, fileName);
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(zipBytes);
            }
            return f.getAbsolutePath() + " (" + (zipBytes.length / 1024 + 1) + " KB)";
        }
    }

    /** Best-effort enables GitHub Pages from /docs on default branch for web apps. */
    public static String tryEnableGitHubPages(String token, String repo, String branch) {
        try {
            JSONObject body = new JSONObject();
            JSONObject src = new JSONObject();
            src.put("branch", branch == null || branch.isEmpty() ? "main" : branch);
            src.put("path", "/docs");
            body.put("source", src);
            HttpURLConnection c = openGitHub("POST", "/repos/" + repo + "/pages", token);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            byte[] b = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = c.getOutputStream()) { os.write(b); }
            int code = c.getResponseCode();
            c.disconnect();
            String[] parts = repo.split("/");
            if ((code == 201 || code == 204 || code == 409) && parts.length == 2) {
                return "https://" + parts[0].toLowerCase(Locale.US) + ".github.io/" + parts[1] + "/";
            }
        } catch (Throwable ignored) {}
        return "";
    }

    /** Fetches latest GitHub Actions workflow run for the given repository. */
    public static RunStatus latestWorkflowRun(String token, String repo) throws Exception {
        return latestWorkflowRun(token, repo, null);
    }

    public static RunStatus latestWorkflowRun(String token, String repo, String workflow) throws Exception {
        String suffix = workflow == null ? "/actions/runs?per_page=1"
                : "/actions/workflows/" + workflow + "/runs?per_page=1";
        String json = readGitHub("GET", "/repos/" + repo + suffix, token);
        JSONObject o = new JSONObject(json);
        JSONArray runs = o.optJSONArray("workflow_runs");
        if (runs == null || runs.length() == 0) return null;
        JSONObject r = runs.getJSONObject(0);
        RunStatus rs = new RunStatus();
        rs.runId = r.optLong("id", 0L);
        rs.runNumber = r.optLong("run_number", 0L);
        rs.headSha = r.optString("head_sha", "");
        rs.status = r.optString("status", "");
        rs.conclusion = r.optString("conclusion", "");
        if ("null".equals(rs.conclusion)) rs.conclusion = "";
        rs.htmlUrl = r.optString("html_url", "");
        return rs;
    }

    /** Only inspect a run of the selected workflow for the commit we just pushed. */
    public static RunStatus workflowRunForCommit(String token, String repo, String workflow, String sha) throws Exception {
        String suffix = "/actions/workflows/" + workflow + "/runs?head_sha=" + sha + "&per_page=20";
        JSONArray runs = new JSONObject(readGitHub("GET", "/repos/" + repo + suffix, token)).optJSONArray("workflow_runs");
        if (runs == null) return null;
        for (int i = 0; i < runs.length(); i++) {
            JSONObject r = runs.getJSONObject(i);
            if (!sha.equals(r.optString("head_sha", ""))) continue;
            RunStatus rs = new RunStatus();
            rs.runId = r.optLong("id", 0L);
            rs.runNumber = r.optLong("run_number", 0L);
            rs.headSha = sha;
            rs.status = r.optString("status", "");
            rs.conclusion = r.isNull("conclusion") ? "" : r.optString("conclusion", "");
            rs.htmlUrl = r.optString("html_url", "");
            return rs;
        }
        return null;
    }

    /** Fetches the first .apk asset from the repository's latest GitHub Release (with fallback list check). */
    public static ReleaseApk latestReleaseApk(String token, String repo) throws Exception {
        JSONObject o;
        try {
            String json = readGitHub("GET", "/repos/" + repo + "/releases/latest", token);
            o = new JSONObject(json);
        } catch (Exception e) {
            String arrJson = readGitHub("GET", "/repos/" + repo + "/releases?per_page=1", token);
            JSONArray arr = new JSONArray(arrJson);
            if (arr.length() == 0) throw e;
            o = arr.getJSONObject(0);
        }
        ReleaseApk ra = new ReleaseApk();
        ra.tag = o.optString("tag_name", "");
        ra.releaseUrl = o.optString("html_url", "");
        JSONArray assets = o.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                String name = a.optString("name", "");
                if (name.toLowerCase(Locale.US).endsWith(".apk")) {
                    ra.apkName = name;
                    ra.apkUrl = a.optString("browser_download_url", "");
                    ra.sizeBytes = a.optLong("size", 0L);
                    break;
                }
            }
        }
        return ra;
    }

    public static String savedGitHubToken(Context c) {
        String t = Stores.setting(c, "gh_token");
        if (t != null && !t.trim().isEmpty()) return t.trim();
        String kt = KeyConfig.key(c, "gh_token");
        return kt == null ? "" : kt.trim();
    }

    private static HttpURLConnection openGitHub(String method, String path, String token) throws Exception {
        HttpURLConnection c = NetRoute.open(new URL(Github.API + path));
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("User-Agent", "HEROESGPT/14.0");
        if (token != null && !token.isEmpty()) {
            c.setRequestProperty("Authorization", "Bearer " + token);
        }
        return c;
    }

    private static String readGitHub(String method, String path, String token) throws Exception {
        HttpURLConnection c = openGitHub(method, path, token);
        int code = c.getResponseCode();
        InputStream is = code < 400 ? c.getInputStream() : c.getErrorStream();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        if (is != null) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) baos.write(buf, 0, n);
            is.close();
        }
        c.disconnect();
        String body = baos.toString("UTF-8");
        if (code >= 400) throw new Exception("HTTP " + code);
        return body;
    }

    // ===== Project & GitHub Actions Templates (All branded HEROESGPT) =====

    private static String settingsGradle(String slug) {
        return "pluginManagement {\n"
                + "    repositories {\n"
                + "        google()\n"
                + "        mavenCentral()\n"
                + "        gradlePluginPortal()\n"
                + "    }\n"
                + "}\n"
                + "dependencyResolutionManagement {\n"
                + "    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)\n"
                + "    repositories {\n"
                + "        google()\n"
                + "        mavenCentral()\n"
                + "    }\n"
                + "}\n"
                + "rootProject.name = '" + slug + "'\n"
                + "include ':app'\n";
    }

    private static String rootBuildGradle(boolean kotlin) {
        return "plugins {\n"
                + "    id 'com.android.application' version '8.5.2' apply false\n"
                + (kotlin ? "    id 'org.jetbrains.kotlin.android' version '1.9.24' apply false\n" : "")
                + "}\n";
    }

    private static String gradleProperties() {
        return "org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8\n"
                + "android.useAndroidX=false\n"
                + "android.nonTransitiveRClass=true\n";
    }

    private static String appBuildGradle(String pkg, boolean kotlin) {
        return "plugins {\n"
                + "    id 'com.android.application'\n"
                + (kotlin ? "    id 'org.jetbrains.kotlin.android'\n" : "")
                + "}\n\n"
                + "android {\n"
                + "    namespace '" + pkg + "'\n"
                + "    compileSdk 34\n\n"
                + "    defaultConfig {\n"
                + "        applicationId '" + pkg + "'\n"
                + "        minSdk 26\n"
                + "        targetSdk 34\n"
                + "        versionCode 1\n"
                + "        versionName '1.0.0'\n"
                + "    }\n\n"
                + "    signingConfigs {\n"
                + "        release {\n"
                + "            def ks = file(System.getenv('KS_PATH') ?: 'release.jks')\n"
                + "            if (ks.exists()) {\n"
                + "                storeFile ks\n"
                + "                storePassword System.getenv('KS_PASS') ?: 'HeroesGPT2026'\n"
                + "                keyAlias 'heroes'\n"
                + "                keyPassword System.getenv('KS_PASS') ?: 'HeroesGPT2026'\n"
                + "            }\n"
                + "        }\n"
                + "    }\n\n"
                + "    buildTypes {\n"
                + "        release {\n"
                + "            minifyEnabled false\n"
                + "            signingConfig signingConfigs.release\n"
                + "        }\n"
                + "    }\n\n"
                + "    compileOptions {\n"
                + "        sourceCompatibility JavaVersion.VERSION_17\n"
                + "        targetCompatibility JavaVersion.VERSION_17\n"
                + "    }\n"
                + (kotlin ? "    kotlinOptions { jvmTarget = '17' }\n" : "")
                + "}\n";
    }

    private static String webViewManifest(String pkg) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">\n"
                + "    <uses-permission android:name=\"android.permission.INTERNET\" />\n"
                + "    <supports-screens android:smallScreens=\"true\" android:normalScreens=\"true\" "
                + "android:largeScreens=\"true\" android:xlargeScreens=\"true\" android:anyDensity=\"true\" />\n"
                + "    <application\n"
                + "        android:label=\"@string/app_name\"\n"
                + "        android:theme=\"@style/AppTheme\"\n"
                + "        android:usesCleartextTraffic=\"true\"\n"
                + "        android:supportsRtl=\"true\"\n"
                + "        android:resizeableActivity=\"true\">\n"
                + "        <activity\n"
                + "            android:name=\".MainActivity\"\n"
                + "            android:exported=\"true\"\n"
                + "            android:configChanges=\"orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden\">\n"
                + "            <intent-filter>\n"
                + "                <action android:name=\"android.intent.action.MAIN\" />\n"
                + "                <category android:name=\"android.intent.category.LAUNCHER\" />\n"
                + "            </intent-filter>\n"
                + "        </activity>\n"
                + "    </application>\n"
                + "</manifest>\n";
    }

    private static String webViewMainActivity(String pkg) {
        return "package " + pkg + ";\n\n"
                + "import android.annotation.SuppressLint;\n"
                + "import android.app.Activity;\n"
                + "import android.graphics.Color;\n"
                + "import android.os.Bundle;\n"
                + "import android.webkit.WebChromeClient;\n"
                + "import android.webkit.WebSettings;\n"
                + "import android.webkit.WebView;\n"
                + "import android.webkit.WebViewClient;\n\n"
                + "/** Generated & packaged by HEROESGPT — © 2026 HEROESGPT. */\n"
                + "public class MainActivity extends Activity {\n"
                + "    private WebView web;\n\n"
                + "    @SuppressLint(\"SetJavaScriptEnabled\")\n"
                + "    @Override\n"
                + "    protected void onCreate(Bundle savedInstanceState) {\n"
                + "        super.onCreate(savedInstanceState);\n"
                + "        getWindow().setStatusBarColor(Color.parseColor(\"#07070B\"));\n"
                + "        getWindow().setNavigationBarColor(Color.parseColor(\"#07070B\"));\n"
                + "        web = new WebView(this);\n"
                + "        web.setBackgroundColor(Color.parseColor(\"#07070B\"));\n"
                + "        WebSettings s = web.getSettings();\n"
                + "        s.setJavaScriptEnabled(true);\n"
                + "        s.setDomStorageEnabled(true);\n"
                + "        s.setDatabaseEnabled(true);\n"
                + "        s.setAllowFileAccess(true);\n"
                + "        s.setLoadWithOverviewMode(true);\n"
                + "        s.setUseWideViewPort(true);\n"
                + "        s.setMediaPlaybackRequiresUserGesture(false);\n"
                + "        web.setWebViewClient(new WebViewClient());\n"
                + "        web.setWebChromeClient(new WebChromeClient());\n"
                + "        setContentView(web);\n"
                + "        web.loadUrl(\"file:///android_asset/www/index.html\");\n"
                + "    }\n\n"
                + "    @Override\n"
                + "    public void onBackPressed() {\n"
                + "        if (web != null && web.canGoBack()) web.goBack();\n"
                + "        else super.onBackPressed();\n"
                + "    }\n"
                + "}\n";
    }

    private static String stringsXml(String title) {
        String safe = title.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "\\'");
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<resources>\n"
                + "    <string name=\"app_name\">" + safe + "</string>\n"
                + "</resources>\n";
    }

    private static String stylesXml() {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<resources>\n"
                + "    <style name=\"AppTheme\" parent=\"android:Theme.Material.NoActionBar\">\n"
                + "        <item name=\"android:windowBackground\">#07070B</item>\n"
                + "        <item name=\"android:statusBarColor\">#07070B</item>\n"
                + "        <item name=\"android:navigationBarColor\">#07070B</item>\n"
                + "    </style>\n"
                + "</resources>\n";
    }

    private static String githubApkWorkflow(String slug, boolean isWeb) {
        return "name: Build & Publish APK (HEROESGPT)\n\n"
                + "on:\n"
                + "  push:\n"
                + "    branches: [ main, master ]\n"
                + "  workflow_dispatch:\n\n"
                + "jobs:\n"
                + "  build-apk:\n"
                + "    runs-on: ubuntu-latest\n"
                + "    permissions:\n"
                + "      contents: write\n"
                + "    steps:\n"
                + "      - uses: actions/checkout@v4\n"
                + "      - uses: actions/setup-java@v4\n"
                + "        with:\n"
                + "          distribution: temurin\n"
                + "          java-version: '17'\n"
                + "      - name: Set up Android SDK\n"
                + "        run: |\n"
                + "          yes | \"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager\" --licenses > /dev/null 2>&1 || true\n"
                + "          \"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager\" \"platform-tools\" \"platforms;android-34\" \"build-tools;34.0.0\" > /dev/null\n"
                + "      - uses: gradle/actions/setup-gradle@v4\n"
                + "        with:\n"
                + "          gradle-version: '8.7'\n"
                + "      - name: Generate signing key & build signed APK\n"
                + "        env:\n"
                + "          KS_PATH: /tmp/heroes-release.jks\n"
                + "          KS_PASS: HeroesGPT2026\n"
                + "        run: |\n"
                + "          keytool -genkeypair -v -keystore \"$KS_PATH\" -keyalg RSA -keysize 2048 -validity 10000 \\\n"
                + "            -alias heroes -storepass \"$KS_PASS\" -keypass \"$KS_PASS\" \\\n"
                + "            -dname \"CN=HEROESGPT, OU=Apps, O=HEROESGPT, L=Global, S=Global, C=US\"\n"
                + "          echo \"sdk.dir=$ANDROID_HOME\" > local.properties\n"
                + "          gradle assembleRelease --no-daemon\n"
                + "          APK=\"app/build/outputs/apk/release/app-release.apk\"\n"
                + "          \"$ANDROID_HOME/build-tools/34.0.0/apksigner\" verify --verbose \"$APK\"\n"
                + "          cp \"$APK\" \"/tmp/" + slug + ".apk\"\n"
                + "          cp \"$APK\" \"/tmp/app-release.apk\"\n"
                + "      - name: Upload APK artifact\n"
                + "        uses: actions/upload-artifact@v4\n"
                + "        with:\n"
                + "          name: " + slug + "-apk\n"
                + "          path: /tmp/" + slug + ".apk\n"
                + "      - name: Publish GitHub Release (Latest)\n"
                + "        env:\n"
                + "          GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}\n"
                + "        run: |\n"
                + "          TAG=\"v1.0.${GITHUB_RUN_NUMBER}\"\n"
                + "          SHA=$(sha256sum \"/tmp/" + slug + ".apk\" | awk '{print $1}')\n"
                + "          NOTES=\"Built & published automatically by **HEROESGPT**.\\n\\n- **APK:** " + slug + ".apk\\n- **SHA-256:** \\`${SHA}\\`"
                + (isWeb ? "\\n- **Live Web App:** GitHub Pages (\\`/docs\\`)" : "") + "\\n\\n© 2026 HEROESGPT\"\n"
                + "          gh release create \"$TAG\" \"/tmp/" + slug + ".apk\" \"/tmp/app-release.apk\" \\\n"
                + "            --title \"" + slug + " ${TAG}\" --notes \"$(echo -e \"$NOTES\")\" --latest\n";
    }

    private static String githubZipWorkflow(String slug) {
        return "name: Publish Release Package (HEROESGPT)\n\n"
                + "on:\n"
                + "  push:\n"
                + "    branches: [ main, master ]\n"
                + "  workflow_dispatch:\n\n"
                + "jobs:\n"
                + "  release:\n"
                + "    runs-on: ubuntu-latest\n"
                + "    permissions:\n"
                + "      contents: write\n"
                + "    steps:\n"
                + "      - uses: actions/checkout@v4\n"
                + "      - name: Package & publish release\n"
                + "        env:\n"
                + "          GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}\n"
                + "        run: |\n"
                + "          TAG=\"v1.0.${GITHUB_RUN_NUMBER}\"\n"
                + "          zip -r \"/tmp/" + slug + ".zip\" . -x '.git/*'\n"
                + "          gh release create \"$TAG\" \"/tmp/" + slug + ".zip\" --title \"" + slug + " ${TAG}\" --latest\n";
    }

    private static String readmeMd(String title, String pkg, ProjectKind kind, List<CodeArtifacts.Artifact> files) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(title).append("\n\n");
        sb.append("Built, merged, and packaged automatically with **HEROESGPT**.\n\n");
        sb.append("- **Package:** `").append(pkg).append("`\n");
        sb.append("- **Type:** ").append(kind.name()).append("\n");
        sb.append("- **Merged Files:** ").append(files.size()).append("\n\n");
        sb.append("## Files\n");
        for (CodeArtifacts.Artifact a : files) {
            sb.append("- `").append(a.fileName).append("` (").append(a.metaSummary()).append(")\n");
        }
        sb.append("\n## Automatic APK Build & Publishing\n");
        sb.append("Every push to `main` runs GitHub Actions (`.github/workflows/build-apk.yml`), builds a signed Android APK, and publishes it to **GitHub Releases**.\n\n");
        sb.append("---\n© 2026 HEROESGPT. All rights reserved.\n");
        return sb.toString();
    }
}
