package com.heroes.gpt;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java Wandbox compatibility, missing-toolchain detection, and static pre-flight verification
 * for multi-file mobile/web framework files (Flutter/Dart, Android Java/Kotlin, React/Next/Vue).
 *
 * Prevents HEROESGPT from posting bogus compiler IDs (such as non-existent "dart-head") or
 * multi-file Flutter screens to Wandbox Cloud Sandbox and mistakenly treating HTTP 500
 * "Unknown compiler" errors as application code bugs inside auto-repair loops.
 */
public final class WandboxCompat {

    private static final Pattern DART_IMPORT = Pattern.compile(
            "(?m)^\\s*(?:import|export)\\s+['\"]([^'\"]+)['\"]");
    private static final Pattern DART_MAIN = Pattern.compile(
            "(?m)\\b(?:void|Future\\s*<\\s*void\\s*>)\\s+main\\s*\\(");
    private static final Pattern PUBSPEC_SECTION = Pattern.compile(
            "(?m)^([a-zA-Z0-9_]+)\\s*:");
    private static final Pattern PUBSPEC_KEY = Pattern.compile(
            "(?m)^\\s{2}([a-zA-Z_][a-zA-Z0-9_]*)\\s*:");
    private static final Pattern PUBSPEC_FONT_ASSET = Pattern.compile(
            "(?m)^\\s*-\\s*asset:\\s*([^\\s#]+)");
    private static final Pattern PUBSPEC_ASSET_LINE = Pattern.compile(
            "(?m)^\\s*-\\s*([^\\s#:][^\\n#]*)$");
    private static final Pattern REPORT_FILE = Pattern.compile(
            "(?m)file=([^\\s·\\n]+)");

    private WandboxCompat() {}

    /** Structured outcome of a local static framework check. */
    public static final class StaticCheck {
        public final boolean ok;
        public final String engine;
        public final String stdout;
        public final String stderr;
        public final String installHint;
        public final List<String> errors;
        public final List<String> warnings;

        StaticCheck(boolean ok, String engine, String stdout, String stderr,
                    String installHint, List<String> errors, List<String> warnings) {
            this.ok = ok;
            this.engine = engine;
            this.stdout = stdout;
            this.stderr = stderr;
            this.installHint = installHint;
            this.errors = errors;
            this.warnings = warnings;
        }
    }

    /** True when Wandbox rejected the compiler identifier itself (before executing user code). */
    public static boolean isUnknownCompilerError(int httpCode, String responseBody) {
        if (httpCode != 400 && httpCode != 404 && httpCode != 422 && httpCode != 500) return false;
        String low = (responseBody == null ? "" : responseBody).toLowerCase(Locale.US);
        return low.contains("unknown compiler")
                || low.contains("compiler not found")
                || low.contains("unsupported compiler")
                || low.contains("invalid compiler");
    }

    /**
     * True when a run failure reflects a missing compiler, missing SDK, or unreachable cloud engine
     * rather than a defect inside the user's source code.
     */
    public static boolean isToolchainOrInfraError(int exitCode, String engine, String stderr) {
        String eng = (engine == null ? "" : engine).toLowerCase(Locale.US);
        String err = (stderr == null ? "" : stderr).toLowerCase(Locale.US);
        if (eng.contains("unavailable")) return true;
        if (err.contains("unknown compiler") || err.contains("compiler not found")) return true;
        if (err.contains("تعذّر الاتصال بمحرك wandbox") || err.contains("تعذّر تشغيل الكود عبر السحابة")) return true;
        if (err.contains("لا يتوفر مترجم") && err.contains("wandbox")) return true;
        if (err.contains("يتطلب flutter sdk") || err.contains("يتطلب android sdk")) return true;
        if (eng.contains("wandbox") && (exitCode == 500 || exitCode == 502 || exitCode == 503 || exitCode == 504 || exitCode == -1)) {
            return true;
        }
        if (err.contains("engine=wandbox") && (err.contains("exit=500") || err.contains("exit=502")
                || err.contains("exit=503") || err.contains("exit=504") || err.contains("exit=127"))) {
            return true;
        }
        return false;
    }

    /** Extracts the primary file path from a HEROES emulator error report ("file=..."). */
    public static String extractReportFile(String errorReport) {
        if (errorReport == null || errorReport.isEmpty()) return null;
        Matcher m = REPORT_FILE.matcher(errorReport);
        return m.find() ? m.group(1).trim() : null;
    }

    /**
     * Resolves a real Wandbox compiler ID from /api/list.json (name -> language).
     * Returns null when the remote catalog is non-empty and does NOT support this language,
     * so callers never send a bogus hardcoded compiler name that causes HTTP 500 Unknown compiler.
     */
    public static String pickCompiler(Map<String, String> available, String langKey, String[] prefs) {
        if (langKey == null) return null;
        if (available == null || available.isEmpty()) {
            // Catalog could not be loaded (e.g. offline): allow only known-safe fallback callers
            // to decide; returning prefs[0] for unsupported langs like "dart" would trigger HTTP 500.
            return null;
        }
        if (prefs != null) {
            for (String p : prefs) {
                if (p != null && available.containsKey(p)) return p;
            }
            for (String p : prefs) {
                if (p == null) continue;
                String pl = p.toLowerCase(Locale.US);
                for (String name : available.keySet()) {
                    if (name.toLowerCase(Locale.US).startsWith(pl)) return name;
                }
            }
        }
        String targetLang = wandboxLanguageLabel(langKey);
        if (targetLang != null) {
            for (Map.Entry<String, String> e : available.entrySet()) {
                String lang = e.getValue() == null ? "" : e.getValue().trim().toLowerCase(Locale.US);
                if (lang.equals(targetLang)) return e.getKey();
            }
        }
        return null;
    }

    private static String wandboxLanguageLabel(String langKey) {
        switch (langKey.trim().toLowerCase(Locale.US)) {
            case "py":
            case "python": return "python";
            case "js":
            case "mjs":
            case "cjs":
            case "jsx": return "javascript";
            case "ts":
            case "tsx": return "typescript";
            case "c":
            case "h": return "c";
            case "cpp":
            case "cc":
            case "cxx":
            case "hpp": return "c++";
            case "cs": return "c#";
            case "rs": return "rust";
            case "go": return "go";
            case "java": return "java";
            case "kt":
            case "kts": return "kotlin";
            case "php": return "php";
            case "rb": return "ruby";
            case "lua": return "lua";
            case "pl": return "perl";
            case "r": return "r";
            case "swift": return "swift";
            case "dart": return "dart";
            case "hs": return "haskell";
            case "ml": return "ocaml";
            case "ex":
            case "exs": return "elixir";
            case "erl": return "erlang";
            case "scala": return "scala";
            case "groovy":
            case "gradle": return "groovy";
            case "pas": return "pascal";
            case "sql": return "sql";
            case "sh":
            case "bash":
            case "zsh": return "bash script";
            case "d": return "d";
            case "cr": return "crystal";
            case "jl": return "julia";
            case "lisp": return "lisp";
            case "clj": return "clojure";
            case "coffee": return "coffeescript";
            case "vim": return "vim script";
            case "pony": return "pony";
            case "fs": return "f#";
            case "tcl": return "tcl";
            case "zig": return "zig";
            case "nim": return "nim";
            default: return null;
        }
    }

    /** True when the file belongs to a Flutter/Dart package project rather than a standalone snippet. */
    public static boolean isFlutterFile(String fileName, String code, Map<String, String> projectFiles) {
        String ext = extOf(fileName);
        if (!"dart".equals(ext)) return false;
        String src = code == null ? "" : code;
        if (src.contains("package:flutter/") || src.contains("package:flutter_riverpod/")
                || src.contains("package:go_router/") || src.contains("package:firebase_")
                || src.contains("extends StatelessWidget") || src.contains("extends StatefulWidget")
                || src.contains("extends ConsumerWidget") || src.contains("extends ConsumerStatefulWidget")
                || src.contains("BuildContext") || src.contains("Widget build(")
                || src.contains("TextFormField(") || src.contains("Scaffold(")
                || src.contains("MaterialApp(")) {
            return true;
        }
        String normFile = normalizePath(fileName);
        if (normFile.contains("/presentation/") || normFile.startsWith("lib/presentation/")) {
            return true;
        }
        Matcher m = DART_IMPORT.matcher(src);
        while (m.find()) {
            String imp = m.group(1);
            if (imp.startsWith("package:") || imp.startsWith("./") || imp.startsWith("../")) {
                return true;
            }
        }
        if (projectFiles != null) {
            for (String p : projectFiles.keySet()) {
                String norm = normalizePath(p);
                if (norm.equals("pubspec.yaml") || norm.endsWith("/pubspec.yaml")) return true;
            }
        }
        return false;
    }

    /** True when the file is an Android SDK Java/Kotlin file that cannot run standalone on Wandbox. */
    public static boolean isAndroidSdkFile(String fileName, String code) {
        String ext = extOf(fileName);
        if (!"java".equals(ext) && !"kt".equals(ext) && !"kts".equals(ext)) return false;
        String src = code == null ? "" : code;
        return src.contains("import android.") || src.contains("import androidx.")
                || src.contains("extends AppCompatActivity") || src.contains("extends Activity")
                || src.contains("extends Fragment") || src.contains("R.layout.") || src.contains("R.id.");
    }

    /** True when the file is a React/Next/Vue/multi-file JS/TS module that cannot run standalone on Wandbox. */
    public static boolean isFrontendModuleFile(String fileName, String code) {
        String ext = extOf(fileName);
        if (!"tsx".equals(ext) && !"jsx".equals(ext) && !"ts".equals(ext)
                && !"js".equals(ext) && !"mjs".equals(ext) && !"cjs".equals(ext)) {
            return false;
        }
        String src = code == null ? "" : code;
        if ("tsx".equals(ext) || "jsx".equals(ext)) return true;
        return src.contains("from 'react'") || src.contains("from \"react\"")
                || src.contains("from 'next/") || src.contains("from \"next/")
                || src.contains("from 'vue'") || src.contains("from \"vue\"")
                || src.contains("from 'react-native'") || src.contains("from \"react-native\"");
    }

    /** Convenience check: any framework file needing local static verification instead of Wandbox. */
    public static boolean isFlutterOrMobileFrameworkFile(String fileName, String code,
                                                         Map<String, String> projectFiles) {
        return isFlutterFile(fileName, code, projectFiles)
                || isAndroidSdkFile(fileName, code)
                || isFrontendModuleFile(fileName, code);
    }

    /** Parses declared dependency names from a pubspec.yaml file (dependencies + dev_dependencies). */
    public static Set<String> parsePubspecDeps(String pubspecYaml) {
        Set<String> deps = new LinkedHashSet<>();
        if (pubspecYaml == null || pubspecYaml.isEmpty()) return deps;
        String[] lines = pubspecYaml.replace("\r\n", "\n").split("\n");
        String section = "";
        for (String raw : lines) {
            String line = raw.replaceFirst("#.*$", "");
            if (line.trim().isEmpty()) continue;
            if (!Character.isWhitespace(line.charAt(0))) {
                Matcher sm = PUBSPEC_SECTION.matcher(line);
                section = sm.find() ? sm.group(1) : "";
                continue;
            }
            if ("dependencies".equals(section) || "dev_dependencies".equals(section)) {
                Matcher km = PUBSPEC_KEY.matcher(line);
                if (km.find()) deps.add(km.group(1));
            }
        }
        return deps;
    }

    /** Extracts declared asset and font file paths from pubspec.yaml. */
    public static List<String> parsePubspecAssets(String pubspecYaml) {
        List<String> out = new ArrayList<>();
        if (pubspecYaml == null || pubspecYaml.isEmpty()) return out;
        Matcher fm = PUBSPEC_FONT_ASSET.matcher(pubspecYaml);
        while (fm.find()) out.add(fm.group(1).trim());

        String[] lines = pubspecYaml.replace("\r\n", "\n").split("\n");
        boolean inFlutter = false;
        boolean inAssets = false;
        for (String raw : lines) {
            String line = raw.replaceFirst("#.*$", "");
            if (line.trim().isEmpty()) continue;
            int indent = leadingSpaces(line);
            if (indent == 0) {
                inFlutter = line.trim().startsWith("flutter:");
                inAssets = false;
                continue;
            }
            if (inFlutter && indent <= 2) {
                inAssets = line.trim().startsWith("assets:");
                continue;
            }
            if (inFlutter && inAssets && indent >= 4) {
                Matcher am = PUBSPEC_ASSET_LINE.matcher(line);
                if (am.find()) {
                    String path = am.group(1).trim();
                    if (!path.isEmpty() && !path.startsWith("asset:")) out.add(path);
                }
            }
        }
        return out;
    }

    /** Resolves a Dart relative import against the importing file's normalized path. */
    public static String resolveRelativeImport(String importingPath, String importUri) {
        if (importingPath == null || importUri == null) return null;
        String baseDir = parentDir(normalizePath(importingPath));
        String combined = baseDir.isEmpty() ? importUri : baseDir + "/" + importUri;
        String[] parts = combined.split("/");
        List<String> stack = new ArrayList<>();
        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) {
                if (stack.isEmpty()) return null;
                stack.remove(stack.size() - 1);
            } else {
                stack.add(part);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < stack.size(); i++) {
            if (i > 0) sb.append('/');
            sb.append(stack.get(i));
        }
        return sb.toString();
    }

    /** Real local static verifier for Flutter/Dart files & projects (replaces bogus Wandbox HTTP 500). */
    public static StaticCheck analyzeFlutterDart(String fileName, String code,
                                                 Map<String, String> projectFiles) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        String src = code == null ? "" : code;
        String normFile = normalizePath(fileName);

        // 1) Balanced delimiters / truncated output
        String bracketErr = RepoEdits.bracketError(src);
        if (bracketErr != null) {
            errors.add("صيغة Dart/Flutter غير مكتملة أو مقتطعة في " + normFile + ": " + bracketErr);
        }
        if (src.contains("[مقتطع]") || src.matches("(?s).*[a-zA-Z0-9_]\\s*$") && src.length() > 80 && !src.trim().endsWith(";") && !src.trim().endsWith("}") && !src.trim().endsWith(")") && !src.trim().endsWith(">")) {
            warnings.add("نهاية الملف " + normFile + " تبدو مبتورة أو غير منتهية بفاصلة منقوطة/قوس.");
        }

        // 2) Gather normalized project index
        Map<String, String> normMap = new java.util.LinkedHashMap<>();
        String pubspec = null;
        String pubspecPath = null;
        if (projectFiles != null) {
            for (Map.Entry<String, String> e : projectFiles.entrySet()) {
                if (e.getKey() == null) continue;
                String np = normalizePath(e.getKey());
                normMap.put(np, e.getValue() == null ? "" : e.getValue());
                if (np.equals("pubspec.yaml") || np.endsWith("/pubspec.yaml")) {
                    pubspec = e.getValue();
                    pubspecPath = np;
                }
            }
        }
        Set<String> deps = parsePubspecDeps(pubspec);

        // 3) Verify relative imports and package: dependencies
        Matcher im = DART_IMPORT.matcher(src);
        while (im.find()) {
            String uri = im.group(1).trim();
            if (uri.startsWith("dart:")) continue;
            if (uri.startsWith("package:")) {
                int slash = uri.indexOf('/');
                String pkg = slash > 8 ? uri.substring(8, slash) : uri.substring(8);
                boolean coreFlutter = "flutter".equals(pkg) || "flutter_test".equals(pkg)
                        || "flutter_localizations".equals(pkg);
                if (!coreFlutter && pubspec != null && !deps.contains(pkg)) {
                    // Self-package imports match `name:` in pubspec.yaml
                    String selfName = parsePubspecName(pubspec);
                    if (!pkg.equals(selfName)) {
                        errors.add("الحزمة غير مُعلنة في " + pubspecPath + ": package:" + pkg);
                    }
                }
            } else if (!normMap.isEmpty()) {
                String resolved = resolveRelativeImport(normFile, uri);
                if (resolved == null || !hasFileOrSuffix(normMap.keySet(), resolved)) {
                    errors.add("ملف مستورد مفقود من المشروع: " + uri
                            + (resolved == null ? "" : " (المسار المتوقع: " + resolved + ")"));
                }
            }
        }

        // 4) Check Flutter entry point when project files are present
        if (!normMap.isEmpty() && pubspec != null) {
            boolean hasMain = false;
            for (Map.Entry<String, String> e : normMap.entrySet()) {
                String p = e.getKey();
                if (p.endsWith("main.dart") && DART_MAIN.matcher(e.getValue()).find()) {
                    hasMain = true;
                    break;
                }
            }
            if (!hasMain) {
                errors.add("نقطة الدخول lib/main.dart (دالة main / runApp) مفقودة — التطبيق لن يعمل حتى تكتمل.");
            }
        }

        // 5) Warn on declared assets/fonts missing from the workspace
        if (pubspec != null) {
            for (String asset : parsePubspecAssets(pubspec)) {
                if (asset.endsWith("/")) {
                    boolean any = false;
                    for (String p : normMap.keySet()) {
                        if (p.startsWith(asset)) { any = true; break; }
                    }
                    if (!any) warnings.add("مجلد أصول مُعلن في pubspec.yaml غير موجود بالمشروع: " + asset);
                } else if (!normMap.containsKey(normalizePath(asset))) {
                    warnings.add("ملف أصل/خط مُعلن في pubspec.yaml غير موجود بالمشروع: " + asset);
                }
            }
        }

        // 6) Helpful dispose check for TextEditingController
        if (src.contains("TextEditingController") && !src.contains("dispose(")) {
            warnings.add("يوجد TextEditingController بدون dispose() — يُنصح بتنظيفه لمنع تسرب الذاكرة.");
        }

        boolean ok = errors.isEmpty();
        String installHint = "flutter pub get && flutter run\n# أو لبناء APK:\nflutter build apk --release";
        StringBuilder out = new StringBuilder();
        out.append("📱 فحص Flutter/Dart الثابت محليًا (لا يعمل Flutter داخل Wandbox السحابي)\n");
        out.append("• الملف: ").append(normFile).append('\n');
        out.append("• عدد الملفات المفحوصة بالسياق: ").append(normMap.size()).append('\n');
        if (ok) {
            out.append("✅ لا توجد أخطاء بنيوية قاتلة في الفحص الثابت.\n");
        }
        if (!warnings.isEmpty()) {
            out.append("\n⚠️ ملاحظات/تحذيرات مهمة قبل التشغيل:\n");
            for (String w : warnings) out.append("  • ").append(w).append('\n');
        }
        out.append("\nℹ️ ملاحظة صادقة: التحقق الكامل وبناء APK يتطلب Flutter SDK المثبّت على الجهاز/CI:\n");
        out.append(installHint);

        StringBuilder err = new StringBuilder();
        if (!errors.isEmpty()) {
            err.append("يتطلب Flutter SDK للتشغيل الكامل — لكن تم رصد أخطاء فعلية تمنع تشغيل التطبيق:\n");
            for (String e : errors) err.append("• ").append(e).append('\n');
            if (!warnings.isEmpty()) {
                err.append("\nتحذيرات إضافية:\n");
                for (String w : warnings) err.append("• ").append(w).append('\n');
            }
        }
        return new StaticCheck(ok, "HEROES Flutter/Dart Verifier (Local)",
                out.toString().trim(), err.toString().trim(), installHint, errors, warnings);
    }

    /** Real local static verifier for Android Java/Kotlin or React/Next/Vue module files. */
    public static StaticCheck analyzeFrameworkModule(String fileName, String code) {
        String normFile = normalizePath(fileName);
        String src = code == null ? "" : code;
        boolean android = isAndroidSdkFile(fileName, src);
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        String bracketErr = RepoEdits.bracketError(src);
        if (bracketErr != null) {
            errors.add("صيغة غير مكتملة في " + normFile + ": " + bracketErr);
        }
        if (android) {
            String hint = "gradle assembleDebug  # أو بناء المشروع من نافذة بناء APK داخل HEROESGPT";
            String out = "🤖 فحص Android (" + extOf(normFile).toUpperCase(Locale.US) + ") الثابت محليًا\n"
                    + (errors.isEmpty() ? "✅ الأقواس والبنية متوازنة.\n" : "")
                    + "ℹ️ ملفات Android SDK لا تعمل منفردة داخل Wandbox السحابي؛ استخدم بناء Gradle/APK الكامل.";
            String err = errors.isEmpty() ? "" : String.join("\n• ", errors);
            return new StaticCheck(errors.isEmpty(), "HEROES Android Verifier (Local)",
                    out.trim(), err.isEmpty() ? "" : ("• " + err), hint, errors, warnings);
        }
        String hint = "npm install && npm run build  # أو npm run dev";
        String out = "⚛️ فحص وحدة واجهة حديثة (" + normFile + ") الثابت محليًا\n"
                + (errors.isEmpty() ? "✅ الأقواس والبنية متوازنة.\n" : "")
                + "ℹ️ وحدات React/Next/Vue/TSX متعددة الملفات لا تعمل منفردة داخل Wandbox؛ "
                + "استخدم معاينة الويب أو `npm install && npm run dev`.";
        String err = errors.isEmpty() ? "" : String.join("\n• ", errors);
        return new StaticCheck(errors.isEmpty(), "HEROES Frontend Module Verifier (Local)",
                out.trim(), err.isEmpty() ? "" : ("• " + err), hint, errors, warnings);
    }

    private static String parsePubspecName(String pubspec) {
        if (pubspec == null) return "";
        Matcher m = Pattern.compile("(?m)^name\\s*:\\s*([a-zA-Z0-9_]+)").matcher(pubspec);
        return m.find() ? m.group(1).trim() : "";
    }

    private static boolean hasFileOrSuffix(Set<String> paths, String resolved) {
        if (paths.contains(resolved)) return true;
        for (String p : paths) {
            if (p.endsWith("/" + resolved)) return true;
        }
        return false;
    }

    private static int leadingSpaces(String s) {
        int i = 0;
        while (i < s.length() && s.charAt(i) == ' ') i++;
        return i;
    }

    private static String parentDir(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? "" : path.substring(0, slash);
    }

    private static String normalizePath(String p) {
        if (p == null) return "";
        String s = p.trim().replace('\\', '/');
        while (s.startsWith("./")) s = s.substring(2);
        while (s.startsWith("/")) s = s.substring(1);
        return s;
    }

    private static String extOf(String fileName) {
        if (fileName == null) return "";
        int dot = fileName.lastIndexOf('.');
        int slash = Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\'));
        return dot > slash ? fileName.substring(dot + 1).toLowerCase(Locale.US) : "";
    }
}
