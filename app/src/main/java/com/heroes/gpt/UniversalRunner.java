package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Universal multi-language code runner for HEROESGPT v15.0 (HEROES AGENTS).
 * Runs 45+ languages seamlessly via:
 *   1) Local instant validators / runtimes (HTML/CSS/JS/SVG flag, Android XML, JSON, CSV, MD,
 *      safe sandboxed /system/bin/sh, local python3 if installed via PRoot/Termux).
 *   2) Free keyless Wandbox sandbox API (https://wandbox.org/api/compile.json) with dynamic
 *      /api/list.json compiler discovery so compiler IDs never go stale.
 *   3) Mahdi-Editor LanguageToolchain map (MIT, m777m44/Mahdi-editor) for PRoot/Ubuntu apt commands.
 *
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class UniversalRunner {

    private static final String WANDBOX_COMPILE = "https://wandbox.org/api/compile.json";
    private static final String WANDBOX_LIST = "https://wandbox.org/api/list.json";

    private static volatile Map<String, String> cachedWandboxCompilers = null;
    private static volatile long cacheTimestamp = 0L;

    private static final Pattern DANGEROUS_SHELL = Pattern.compile(
            "(?i)(rm\\s+-rf\\s+/($|\\s|\\*)|mkfs\\.|dd\\s+if=/dev/|:\\(\\)\\{\\s*:|:&\\s*\\};:|reboot|shutdown|su\\s+-c)");

    /** Default preferred Wandbox compiler prefixes/names by normalized language key. */
    private static final Map<String, String[]> LANG_TO_WANDBOX = new LinkedHashMap<>();
    /** Ubuntu PRoot / Termux apt toolchain packages integrated from Mahdi-Editor. */
    private static final Map<String, String> TOOLCHAIN_APT = new LinkedHashMap<>();
    /** Human-readable display labels by normalized extension. */
    private static final Map<String, String> LANG_LABELS = new LinkedHashMap<>();

    static {
        reg("py", "Python 3", "python3 python3-pip", "cpython-head", "cpython-3", "pypy-head");
        reg("python", "Python 3", "python3 python3-pip", "cpython-head", "cpython-3");
        reg("js", "JavaScript (Node)", "nodejs npm", "nodejs-head", "nodejs-20", "nodejs-18");
        reg("mjs", "JavaScript (ESM)", "nodejs npm", "nodejs-head", "nodejs-20");
        reg("cjs", "JavaScript (CJS)", "nodejs npm", "nodejs-head", "nodejs-20");
        reg("ts", "TypeScript", "nodejs npm", "typescript-head", "typescript-5", "nodejs-head");
        reg("tsx", "TypeScript JSX", "nodejs npm", "typescript-head");
        reg("jsx", "JavaScript JSX", "nodejs npm", "nodejs-head");
        reg("java", "Java (OpenJDK)", "default-jdk", "openjdk-head", "openjdk-jdk-22", "openjdk-jdk-21", "openjdk-jdk-17");
        reg("kt", "Kotlin", "default-jdk", "kotlin-head", "groovy-head");
        reg("kts", "Kotlin Script", "default-jdk", "kotlin-head");
        reg("c", "C (GCC)", "build-essential", "gcc-head-c", "clang-head-c", "gcc-13");
        reg("h", "C Header", "build-essential", "gcc-head-c");
        reg("cpp", "C++ (G++)", "build-essential", "gcc-head", "clang-head");
        reg("cc", "C++ (G++)", "build-essential", "gcc-head", "clang-head");
        reg("cxx", "C++ (G++)", "build-essential", "gcc-head", "clang-head");
        reg("hpp", "C++ Header", "build-essential", "gcc-head");
        reg("cs", "C# (Mono/.NET)", "mono-complete", "mono-head", "dotnetcore-head");
        reg("rs", "Rust", "rustc cargo", "rust-head");
        reg("go", "Go", "golang-go", "go-head");
        reg("php", "PHP", "php-cli", "php-head");
        reg("rb", "Ruby", "ruby", "ruby-head");
        reg("lua", "Lua", "lua5.4", "lua-5.4", "lua-5.3", "luajit-head");
        reg("pl", "Perl", "perl", "perl-head");
        reg("r", "R", "r-base", "r-head");
        reg("swift", "Swift", "", "swift-head");
        reg("dart", "Dart", "", "dart-head");
        reg("zig", "Zig", "", "zig-head");
        reg("nim", "Nim", "", "nim-head");
        reg("hs", "Haskell (GHC)", "ghc", "ghc-head");
        reg("ml", "OCaml", "ocaml", "ocaml-head");
        reg("ex", "Elixir", "elixir", "elixir-head");
        reg("exs", "Elixir Script", "elixir", "elixir-head");
        reg("erl", "Erlang", "erlang", "erlang-head");
        reg("scala", "Scala", "scala", "scala-head");
        reg("groovy", "Groovy", "groovy", "groovy-head");
        reg("pas", "Pascal (FPC)", "fpc", "fpc-head");
        reg("sql", "SQL (SQLite)", "sqlite3", "sqlite-head");
        reg("sh", "Bash / Shell", "bash", "bash");
        reg("bash", "Bash", "bash", "bash");
        reg("zsh", "Zsh / Bash", "bash", "bash");
        reg("d", "D (DMD)", "", "dmd-head", "ldc-head");
        reg("cr", "Crystal", "", "crystal-head");
        reg("jl", "Julia", "julia", "julia-head");
        reg("lisp", "Common Lisp", "", "sbcl-head", "clisp-head");
        reg("clj", "Clojure", "", "clojure-head");
        reg("coffee", "CoffeeScript", "nodejs npm", "coffeescript-head");
        reg("vim", "Vim Script", "vim", "vim-head");
        reg("pony", "Pony", "", "pony-head");
        reg("fs", "F#", "", "fsharp-head");
        reg("tcl", "Tcl", "tcl", "tcl-head");
        reg("asm", "Assembly", "nasm", "gcc-head-c");
        reg("html", "HTML5 Web App", "");
        reg("htm", "HTML5 Web App", "");
        reg("css", "CSS3 Stylesheet", "");
        reg("scss", "SCSS Stylesheet", "");
        reg("svg", "SVG Vector", "");
        reg("xml", "XML / Android Layout", "libxml2-utils");
        reg("json", "JSON Data", "jq");
        reg("md", "Markdown", "");
        reg("csv", "CSV Table", "");
        reg("yaml", "YAML Config", "");
        reg("yml", "YAML Config", "");
        reg("toml", "TOML Config", "");
        reg("ini", "INI Config", "");
        reg("gradle", "Gradle Script", "default-jdk", "groovy-head");
        reg("cmake", "CMake", "cmake");
        reg("tex", "LaTeX", "texlive-latex-base");
        reg("ps1", "PowerShell", "");
        reg("bat", "Batch Script", "");
        reg("txt", "Plain Text", "");
    }

    private static void reg(String ext, String label, String aptPkgs, String... wandbox) {
        LANG_LABELS.put(ext, label);
        TOOLCHAIN_APT.put(ext, aptPkgs);
        if (wandbox != null && wandbox.length > 0) {
            LANG_TO_WANDBOX.put(ext, wandbox);
        }
    }

    public static final class Result {
        public boolean ok;
        public String language = "";
        public String engine = "";
        public String compiler = "";
        public String stdout = "";
        public String stderr = "";
        public int exitCode = 0;
        public long elapsedMs = 0L;
        public boolean openInEmulator = false;
        public boolean isAndroidXml = false;
        public String installHint = "";
        /** True when the output was already delivered live through {@link RunOptions#output}. */
        public boolean streamed = false;

        public String combinedOutput() {
            StringBuilder sb = new StringBuilder();
            if (stdout != null && !stdout.isEmpty()) sb.append(stdout);
            if (stderr != null && !stderr.isEmpty()) {
                if (sb.length() > 0) sb.append("\n--- stderr / compiler ---\n");
                sb.append(stderr);
            }
            if (sb.length() == 0) {
                sb.append(ok ? "(تم التشغيل بنجاح — لا توجد مخرجات نصية)" : "(فشل التشغيل بدون رسالة)");
            }
            return sb.toString();
        }
    }

    private UniversalRunner() {}

    public static String normalizeExt(String fileName, String ext) {
        String e = ext == null ? "" : ext.trim().toLowerCase(Locale.US);
        if (e.startsWith(".")) e = e.substring(1);
        if (e.isEmpty() && fileName != null) {
            int dot = fileName.lastIndexOf('.');
            if (dot >= 0 && dot + 1 < fileName.length()) {
                e = fileName.substring(dot + 1).trim().toLowerCase(Locale.US);
            }
        }
        return e.isEmpty() ? "txt" : e;
    }

    public static String languageLabel(String ext) {
        String k = normalizeExt(null, ext);
        String lbl = LANG_LABELS.get(k);
        return lbl != null ? lbl : k.toUpperCase(Locale.US);
    }

    /** Returns Mahdi-Editor style Ubuntu PRoot/Termux install command, or null if none needed. */
    public static String installCommandFor(String ext) {
        String k = normalizeExt(null, ext);
        String pkgs = TOOLCHAIN_APT.get(k);
        if (pkgs == null || pkgs.trim().isEmpty()) return null;
        return "export DEBIAN_FRONTEND=noninteractive; apt-get update -qq && apt-get install -y " + pkgs;
    }

    public static Map<String, String> allToolchains() {
        return Collections.unmodifiableMap(TOOLCHAIN_APT);
    }

    public static int supportedLanguageCount() {
        return LANG_LABELS.size();
    }

    /**
     * Executes or validates ANY language file. Must be called off the UI thread.
     */
    public static Result run(Context ctx, String fileName, String ext, String code, String stdin) {
        return run(ctx, fileName, ext, code, stdin, null);
    }

    /** Optional extras for a run: live output, cancellation and the surrounding project files. */
    public static final class RunOptions {
        /** Receives output lines while the script is still running (worker thread). */
        public LinuxSandbox.Output output;
        public LinuxSandbox.Cancel cancel;
        /** Project files (relative path -> content) placed next to the script in /workspace. */
        public Map<String, String> projectFiles;
        /** Wall-clock limit for shell scripts inside the Linux sandbox. */
        public long shellTimeoutMs = 20L * 60_000L;
    }

    public static boolean isShellExt(String ext) {
        String k = normalizeExt(null, ext);
        return "sh".equals(k) || "bash".equals(k) || "zsh".equals(k);
    }

    /**
     * Executes or validates ANY language file with live output support.
     * Must be called off the UI thread.
     */
    public static Result run(Context ctx, String fileName, String ext, String code, String stdin,
                             RunOptions opts) {
        long t0 = System.currentTimeMillis();
        String k = normalizeExt(fileName, ext);
        String src = code == null ? "" : code;
        Result r = new Result();
        r.language = languageLabel(k);
        String cmd = isShellExt(k) ? null : installCommandFor(k);
        if (cmd != null) r.installHint = cmd;

        // 1) Visual web apps -> best opened in full Phone Emulator WebView
        if ("html".equals(k) || "htm".equals(k) || "svg".equals(k) || "css".equals(k) || "scss".equals(k)) {
            r.ok = true;
            r.engine = "HEROES WebView Emulator";
            r.openInEmulator = true;
            r.stdout = "🌐 جاهز للتشغيل داخل محاكي التطبيقات التفاعلي (" + r.language + " · "
                    + CodeArtifacts.countLines(src) + " سطر).";
            r.elapsedMs = System.currentTimeMillis() - t0;
            return r;
        }

        // 2) JSON offline validator + formatter
        if ("json".equals(k)) {
            r.engine = "Local JSON Engine";
            try {
                String trimmed = src.trim();
                if (trimmed.startsWith("[")) {
                    JSONArray arr = new JSONArray(trimmed);
                    r.ok = true;
                    r.stdout = "✅ JSON Array صالح (" + arr.length() + " عنصر)\n\n" + arr.toString(2);
                } else {
                    JSONObject obj = new JSONObject(trimmed);
                    r.ok = true;
                    r.stdout = "✅ JSON Object صالح (" + obj.length() + " مفتاح)\n\n" + obj.toString(2);
                }
            } catch (Exception e) {
                r.ok = false;
                r.exitCode = 1;
                r.stderr = "❌ خطأ في صيغة JSON:\n" + e.getMessage();
            }
            r.elapsedMs = System.currentTimeMillis() - t0;
            return r;
        }

        // 3) XML / Android Layout offline validator
        if ("xml".equals(k)) {
            r.engine = "Local Android XML Engine";
            r.isAndroidXml = src.contains("schemas.android.com/apk/res/android");
            try {
                XmlPullParserFactory f = XmlPullParserFactory.newInstance();
                f.setNamespaceAware(true);
                XmlPullParser p = f.newPullParser();
                p.setInput(new StringReader(src));
                int tags = 0;
                String rootTag = "";
                int ev = p.getEventType();
                while (ev != XmlPullParser.END_DOCUMENT) {
                    if (ev == XmlPullParser.START_TAG) {
                        if (tags == 0) rootTag = p.getName();
                        tags++;
                    }
                    ev = p.next();
                }
                r.ok = true;
                r.openInEmulator = r.isAndroidXml;
                r.stdout = "✅ XML سليم 100% · الجذر: <" + rootTag + "> · عدد العناصر: " + tags
                        + (r.isAndroidXml ? "\n📱 واجهة أندرويد جاهزة للمعاينة داخل المحاكي!" : "");
            } catch (Exception e) {
                r.ok = false;
                r.exitCode = 1;
                r.stderr = "❌ خطأ في XML:\n" + e.getMessage();
            }
            r.elapsedMs = System.currentTimeMillis() - t0;
            return r;
        }

        // 4) CSV offline parser
        if ("csv".equals(k)) {
            r.engine = "Local CSV Inspector";
            String[] lines = src.trim().split("\\r?\\n");
            int cols = lines.length > 0 ? lines[0].split(",", -1).length : 0;
            StringBuilder out = new StringBuilder();
            out.append("✅ جدول CSV: ").append(lines.length).append(" صف × ").append(cols).append(" عمود\n\n");
            for (int i = 0; i < Math.min(lines.length, 30); i++) {
                out.append(String.format(Locale.US, "%2d | %s\n", i + 1, lines[i].replace(",", "  │  ")));
            }
            if (lines.length > 30) out.append("… (+").append(lines.length - 30).append(" صف إضافي)");
            r.ok = true;
            r.stdout = out.toString();
            r.elapsedMs = System.currentTimeMillis() - t0;
            return r;
        }

        // 5) Markdown / text
        if ("md".equals(k) || "markdown".equals(k)) {
            r.ok = true;
            r.engine = "Local Markdown Engine";
            r.openInEmulator = true;
            r.stdout = "📝 مستند Markdown (" + CodeArtifacts.countLines(src) + " سطر · " + src.length() + " حرف).";
            r.elapsedMs = System.currentTimeMillis() - t0;
            return r;
        }

        // 6) Shell scripts: real Linux userland first (PRoot + Alpine with bash/git/node/npm),
        //    then the keyless cloud runner, and only then Android's own minimal /system/bin/sh.
        if (isShellExt(k) && ctx != null) {
            if (DANGEROUS_SHELL.matcher(src).find()) {
                r.ok = false;
                r.exitCode = 126;
                r.engine = "HEROES Shell Guard";
                r.stderr = "🛡️ تم حظر أمر خطير على الجهاز تلقائيًا لحمايتك.";
                r.elapsedMs = System.currentTimeMillis() - t0;
                return r;
            }
            Result sh = runShell(ctx, k, fileName, src, stdin, opts);
            sh.language = r.language;
            sh.elapsedMs = System.currentTimeMillis() - t0;
            return sh;
        }

        // 7) Try local python3 if present (e.g., Termux / bundled PRoot binary)
        if (("py".equals(k) || "python".equals(k)) && ctx != null) {
            String[] pyPaths = {
                    "/data/data/com.termux/files/usr/bin/python3",
                    "/system/bin/python3",
                    new File(ctx.getFilesDir(), "usr/bin/python3").getAbsolutePath()
            };
            for (String pp : pyPaths) {
                File pf = new File(pp);
                if (pf.exists() && pf.canExecute()) {
                    Result localPy = runLocalProcess(ctx, pp, src, stdin, ".py");
                    if (localPy != null && localPy.exitCode != 126) {
                        localPy.language = r.language;
                        localPy.installHint = r.installHint;
                        localPy.elapsedMs = System.currentTimeMillis() - t0;
                        return localPy;
                    }
                }
            }
        }

        // 7b) Multi-file mobile/web framework files (Flutter/Dart, Android SDK, React/Next/Vue)
        //     cannot compile as standalone snippets on Wandbox — verify structurally locally instead!
        Map<String, String> projFiles = opts == null ? null : opts.projectFiles;
        if (WandboxCompat.isFlutterFile(fileName, src, projFiles)) {
            WandboxCompat.StaticCheck chk = WandboxCompat.analyzeFlutterDart(fileName, src, projFiles);
            r.ok = chk.ok;
            r.exitCode = chk.ok ? 0 : 1;
            r.engine = chk.engine;
            r.stdout = chk.stdout;
            r.stderr = chk.stderr;
            r.installHint = chk.installHint;
            r.elapsedMs = System.currentTimeMillis() - t0;
            return r;
        }
        if (WandboxCompat.isAndroidSdkFile(fileName, src) || WandboxCompat.isFrontendModuleFile(fileName, src)) {
            WandboxCompat.StaticCheck chk = WandboxCompat.analyzeFrameworkModule(fileName, src);
            r.ok = chk.ok;
            r.exitCode = chk.ok ? 0 : 1;
            r.engine = chk.engine;
            r.stdout = chk.stdout;
            r.stderr = chk.stderr;
            r.installHint = chk.installHint;
            r.elapsedMs = System.currentTimeMillis() - t0;
            return r;
        }

        // 8) Free keyless Wandbox Cloud Sandbox (40+ compiled & interpreted languages!)
        if (LANG_TO_WANDBOX.containsKey(k)) {
            Result wb = runWandbox(k, fileName, src, stdin, r.installHint);
            wb.language = r.language;
            wb.installHint = r.installHint;
            wb.elapsedMs = System.currentTimeMillis() - t0;
            return wb;
        }

        // 9) Unknown/config text file inspection
        r.ok = true;
        r.engine = "HEROES Universal Inspector";
        r.stdout = "📄 ملف " + r.language + " (" + CodeArtifacts.countLines(src) + " سطر · "
                + src.getBytes(StandardCharsets.UTF_8).length + " بايت)\n"
                + (r.installHint.isEmpty() ? "يمكنك تعديله ونسخه وحفظه ودمجه في محرر Mahdi."
                : "أمر تثبيت المفسّر في طرفية Ubuntu/PRoot:\n" + r.installHint);
        r.elapsedMs = System.currentTimeMillis() - t0;
        return r;
    }

    /**
     * Shell execution chain. Each stage is tried only when the previous one could not
     * even start; a script that ran and failed is reported as-is, never retried elsewhere.
     */
    private static Result runShell(Context ctx, String k, String fileName, String src, String stdin,
                                   RunOptions opts) {
        final LinuxSandbox.Output out = opts == null ? null : opts.output;
        final LinuxSandbox.Cancel cancel = opts == null ? null : opts.cancel;
        StringBuilder notes = new StringBuilder();

        // Strip BOM and CRLF before staging so /bin/sh^M never triggers exit=126/127.
        String cleanSrc = SandboxAutoFix.normalizeScript(src);
        // Stage 1 — bundled PRoot + Alpine Linux.
        if (LinuxSandbox.isSupported(ctx)) {
            LinuxSandbox.Exec e = LinuxSandbox.runScript(ctx, cleanSrc, stdin,
                    opts == null ? null : opts.projectFiles,
                    opts == null ? 20L * 60_000L : opts.shellTimeoutMs, out, cancel);
            if (e.setupError == null) {
                // Stage 2 — autonomous self-heal on exit=126 (permission/+x) or exit=127 (missing binary/pkg).
                if (!e.cancelled && !e.timedOut && (e.exitCode == 126 || e.exitCode == 127)) {
                    String healLabel = e.exitCode == 126 ? "chmod +x & interpreter" : "apk add missing tools";
                    if (out != null) {
                        try { out.onLine("[heroes-autofix] exit=" + e.exitCode + " — retrying with " + healLabel + "…"); } catch (Throwable ignored) { }
                    }
                    String healed = SandboxAutoFix.buildHealedScript(cleanSrc, e.exitCode, e.output, "/workspace");
                    LinuxSandbox.Exec e2 = LinuxSandbox.runScript(ctx, healed, stdin,
                            opts == null ? null : opts.projectFiles,
                            opts == null ? 20L * 60_000L : opts.shellTimeoutMs, out, cancel);
                    if (e2.setupError == null && (e2.exitCode == 0 || e2.exitCode != e.exitCode)) {
                        e = e2;
                    } else if (e2.setupError == null) {
                        e = e2;
                    }
                }
                if (e.exitCode == 0 || e.cancelled || e.timedOut
                        || !SandboxAutoFix.shouldFallbackToCloud(e.exitCode, null, e.output)) {
                    Result r = new Result();
                    r.engine = LinuxSandbox.ENGINE;
                    r.exitCode = e.exitCode;
                    r.ok = e.exitCode == 0 && !e.timedOut && !e.cancelled;
                    r.stdout = e.output == null ? "" : e.output.trim();
                    if (e.cancelled) r.stderr = "⏹ تم إيقاف التشغيل.";
                    else if (e.timedOut) r.stderr = "⏱ انتهت مهلة التشغيل داخل لينكس.";
                    else if (e.exitCode == 126 || e.exitCode == 127) {
                        r.stderr = SandboxDiagnostics.explain(e.exitCode, e.output);
                    }
                    r.streamed = out != null;
                    return r;
                }
                notes.append("⚠️ استمر الخطأ exit=").append(e.exitCode).append(" داخل PRoot بعد الإصلاح التلقائي.\n");
            } else {
                notes.append("⚠️ بيئة لينكس المحلية غير متاحة: ").append(e.setupError).append('\n');
            }
        } else {
            notes.append("⚠️ PRoot غير مضمّن لمعمارية هذا الجهاز (")
                    .append(LinuxSandbox.guestArch()).append(").\n");
        }
        if (cancel != null && cancel.isCancelled()) {
            Result r = new Result();
            r.engine = LinuxSandbox.ENGINE;
            r.exitCode = 130;
            r.stderr = notes + "⏹ تم إيقاف التشغيل.";
            return r;
        }
        // Stage 3 — Wandbox Cloud API fallback when PRoot is unavailable or exit=126 persists.
        boolean cloudAllowed = !"0".equals(Stores.setting(ctx, "sandbox_cloud_fallback"));
        if (cloudAllowed && !SandboxAutoFix.containsPotentialSecret(cleanSrc)) {
            if (out != null) {
                try { out.onLine("[heroes-fallback] switching to Wandbox Cloud Sandbox…"); } catch (Throwable ignored) { }
            }
            String wbLang = SandboxAutoFix.wandboxLangForExt(fileName != null && !fileName.isEmpty() ? fileName : k);
            if (!LANG_TO_WANDBOX.containsKey(wbLang)) wbLang = "bash";
            Result wb = runWandbox(wbLang, fileName == null || fileName.isEmpty() ? "script.sh" : fileName, cleanSrc, stdin, installCommandFor(wbLang));
            if (wb.compiler != null && !wb.compiler.isEmpty()) {
                wb.engine = "Wandbox Cloud Fallback (" + wb.compiler + ")";
            }
            wb.stderr = (notes.toString() + (wb.stderr == null ? "" : wb.stderr)).trim();
            wb.streamed = false;
            return wb;
        }
        if (out != null) {
            try { out.onLine(notes.toString().trim()); } catch (Throwable ignored) { }
            try { out.onLine("[heroes] لم يُعَد تشغيل السكربت في بيئة خارجية."); } catch (Throwable ignored) { }
        }

        Result unavailable = new Result();
        unavailable.engine = LinuxSandbox.ENGINE;
        unavailable.exitCode = 126;
        unavailable.stderr = notes + (SandboxAutoFix.containsPotentialSecret(cleanSrc)
                ? "تم تخطي التشغيل السحابي لأن السكربت قد يحتوي على أسرار أو مفاتيح."
                : "لم يُرسل السكربت إلى خدمة خارجية. فعّل خيار التشغيل السحابي الاحتياطي أو تحقق من PRoot.");
        return unavailable;
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        int nl = s.indexOf('\n');
        return nl < 0 ? s : s.substring(0, nl);
    }

    private static Result runLocalProcess(Context ctx, String binary, String code, String stdin, String suffix) {
        File tmp = null;
        try {
            File dir = new File(ctx.getCacheDir(), "heroes_run");
            if (!dir.exists()) dir.mkdirs();
            tmp = File.createTempFile("run_", suffix, dir);
            String cleanCode = SandboxAutoFix.prepareGeneratedScript(code);
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(cleanCode.getBytes(StandardCharsets.UTF_8));
            }
            // exit=126 root cause fix: set executable bit deterministically AND wait on chmod.
            try { tmp.setExecutable(true, false); } catch (Throwable ignored) { }
            try { android.system.Os.chmod(tmp.getAbsolutePath(), 0755); } catch (Throwable ignored) { }
            try {
                Process ch = new ProcessBuilder("chmod", "755", tmp.getAbsolutePath()).start();
                ch.waitFor(2, TimeUnit.SECONDS);
            } catch (Throwable ignored) { }
            ProcessBuilder pb = new ProcessBuilder(binary, tmp.getAbsolutePath());
            pb.directory(dir);
            Process proc = pb.start();
            if (stdin != null && !stdin.isEmpty()) {
                try (OutputStream os = proc.getOutputStream()) {
                    os.write(stdin.getBytes(StandardCharsets.UTF_8));
                } catch (Exception ignored) {}
            } else {
                try { proc.getOutputStream().close(); } catch (Exception ignored) {}
            }
            final String[] outs = {"", ""};
            Thread tOut = new Thread(() -> outs[0] = readBounded(proc.getInputStream(), 64 * 1024));
            Thread tErr = new Thread(() -> outs[1] = readBounded(proc.getErrorStream(), 32 * 1024));
            tOut.start();
            tErr.start();
            boolean finished = proc.waitFor(8, TimeUnit.SECONDS);
            if (!finished) {
                proc.destroyForcibly();
                tOut.join(500);
                tErr.join(500);
                Result r = new Result();
                r.ok = false;
                r.exitCode = 124;
                r.engine = "Local Sandbox (" + new File(binary).getName() + ")";
                r.stdout = outs[0];
                r.stderr = outs[1] + "\n⏱ انتهت مهلة التشغيل (8 ثوانٍ).";
                return r;
            }
            tOut.join(1000);
            tErr.join(1000);
            Result r = new Result();
            r.exitCode = proc.exitValue();
            if (r.exitCode == 126 && !binary.endsWith("sh")) {
                // Retry via explicit shell if the binary refused direct script execution.
                try {
                    String interp = SandboxAutoFix.explicitInterpreterFor(suffix, cleanCode);
                    Process p2 = new ProcessBuilder(interp, tmp.getAbsolutePath()).directory(dir).start();
                    p2.getOutputStream().close();
                    String o2 = readBounded(p2.getInputStream(), 64 * 1024);
                    String e2 = readBounded(p2.getErrorStream(), 32 * 1024);
                    if (p2.waitFor(8, TimeUnit.SECONDS)) {
                        r.exitCode = p2.exitValue();
                        outs[0] = o2;
                        outs[1] = e2;
                    } else {
                        p2.destroyForcibly();
                    }
                } catch (Throwable ignored) { }
            }
            r.ok = r.exitCode == 0;
            r.engine = "Local Sandbox (" + new File(binary).getName() + ")";
            r.stdout = outs[0];
            r.stderr = outs[1];
            return r;
        } catch (Throwable t) {
            return null;
        } finally {
            if (tmp != null) try { tmp.delete(); } catch (Exception ignored) {}
        }
    }

    private static Result runWandbox(String langKey, String fileName, String code, String stdin) {
        return runWandbox(langKey, fileName, code, stdin, installCommandFor(langKey));
    }

    private static Result runWandbox(String langKey, String fileName, String code, String stdin,
                                     String installHint) {
        String compiler = resolveWandboxCompiler(langKey, false);
        if (compiler == null) {
            return wandboxUnavailable(langKey, installHint,
                    "لا يتوفر مترجم/مفسّر «" + languageLabel(langKey) + "» في محرك Wandbox السحابي.");
        }
        Result result = runWandboxOnce(langKey, fileName, code, stdin, compiler, installHint);
        // Safe one-time refresh ONLY when Wandbox rejected the compiler ID before running any code.
        if (!result.ok && WandboxCompat.isUnknownCompilerError(result.exitCode, result.stderr)) {
            String refreshed = resolveWandboxCompiler(langKey, true);
            if (refreshed != null && !refreshed.equals(compiler)) {
                result = runWandboxOnce(langKey, fileName, code, stdin, refreshed, installHint);
            }
            if (!result.ok && WandboxCompat.isUnknownCompilerError(result.exitCode, result.stderr)) {
                return wandboxUnavailable(langKey, installHint,
                        "المترجم «" + compiler + "» غير مدعوم على Wandbox لملف «" + languageLabel(langKey) + "».");
            }
        }
        if (result.exitCode == 126) {
            result.stderr = (SandboxDiagnostics.explain(126, result.stderr + " " + result.stdout)
                    + "\n" + (result.stderr == null ? "" : result.stderr)).trim();
        }
        return result;
    }

    private static Result wandboxUnavailable(String langKey, String installHint, String reason) {
        Result r = new Result();
        r.ok = false;
        r.exitCode = 127;
        r.engine = "Wandbox Cloud Sandbox (Unavailable)";
        r.installHint = installHint == null ? "" : installHint;
        r.stderr = "⚠️ " + reason + "\nلم يتم تنفيذ الكود — هذا نقص في المترجم السحابي وليس خطأً في الكود نفسه."
                + (r.installHint.isEmpty() ? "" : ("\n\n💡 للتشغيل محليًا:\n" + r.installHint));
        return r;
    }

    private static Result runWandboxOnce(String langKey, String fileName, String code, String stdin,
                                         String compiler, String installHint) {
        Result r = new Result();
        r.engine = "Wandbox Cloud Sandbox (Keyless)";
        r.compiler = compiler;
        r.installHint = installHint == null ? "" : installHint;

        // Java on Wandbox uses prog.java -> avoid public class mismatch if not named prog/Main
        String payloadCode = code;
        if ("java".equals(langKey) && payloadCode.contains("public class ") && !payloadCode.contains("public class prog")) {
            payloadCode = payloadCode.replaceFirst("public\\s+class\\s+", "class ");
        }

        HttpURLConnection conn = null;
        try {
            JSONObject body = new JSONObject();
            body.put("compiler", compiler);
            body.put("code", payloadCode);
            if (stdin != null && !stdin.isEmpty()) body.put("stdin", stdin);
            if ("cpp".equals(langKey) || "cc".equals(langKey) || "cxx".equals(langKey)) {
                body.put("options", "warning,gnu++20");
            }
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);

            conn = NetRoute.open(new URL(WANDBOX_COMPILE));
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("User-Agent", "HEROESGPT/60.0");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            int http = conn.getResponseCode();
            InputStream is = (http >= 200 && http < 300) ? conn.getInputStream() : conn.getErrorStream();
            String resp = readBounded(is, 256 * 1024);
            if (http < 200 || http >= 300) {
                r.ok = false;
                r.exitCode = http;
                r.stderr = "⚠️ تعذّر الاتصال بمحرك Wandbox (HTTP " + http + ")\n" + resp
                        + (r.installHint != null && !r.installHint.isEmpty()
                        ? ("\n\n💡 للتشغيل محليًا:\n" + r.installHint) : "");
                return r;
            }
            JSONObject j = new JSONObject(resp);
            String status = j.optString("status", "0");
            int exit = 0;
            try { exit = Integer.parseInt(status.trim()); } catch (Exception ignored) {}
            String progOut = j.optString("program_output", "");
            String progErr = j.optString("program_error", "");
            String compOut = j.optString("compiler_output", "");
            String compErr = j.optString("compiler_error", "");
            String signal = j.optString("signal", "");

            StringBuilder outSb = new StringBuilder();
            if (!progOut.isEmpty()) outSb.append(progOut);
            StringBuilder errSb = new StringBuilder();
            if (!compErr.isEmpty()) errSb.append(compErr);
            if (!compOut.isEmpty()) {
                if (errSb.length() > 0) errSb.append("\n");
                errSb.append(compOut);
            }
            if (!progErr.isEmpty()) {
                if (errSb.length() > 0) errSb.append("\n");
                errSb.append(progErr);
            }
            if (!signal.isEmpty()) {
                if (errSb.length() > 0) errSb.append("\n");
                errSb.append("Signal: ").append(signal);
            }
            r.exitCode = exit;
            r.ok = exit == 0 && signal.isEmpty();
            r.stdout = outSb.toString().trim();
            r.stderr = errSb.toString().trim();
            return r;
        } catch (Exception e) {
            r.ok = false;
            r.exitCode = -1;
            r.stderr = "⚠️ تعذّر تشغيل الكود عبر السحابة: " + e.getMessage()
                    + "\nتحقق من الاتصال بالإنترنت أو استخدم المحاكي المحلي.";
            return r;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String resolveWandboxCompiler(String langKey, boolean forceRefresh) {
        String[] prefs = LANG_TO_WANDBOX.get(langKey);
        if (prefs == null || prefs.length == 0) return null;
        try {
            long now = System.currentTimeMillis();
            if (forceRefresh || cachedWandboxCompilers == null || (now - cacheTimestamp) > 3600_000L) {
                fetchWandboxList(forceRefresh);
            }
            Map<String, String> map = cachedWandboxCompilers;
            if (map != null && !map.isEmpty()) {
                return WandboxCompat.pickCompiler(map, langKey, prefs);
            }
        } catch (Throwable ignored) {}
        // Offline / catalog unreachable: do NOT blindly guess unsupported compilers like dart-head.
        if ("dart".equals(langKey) || "swift".equals(langKey) || "zig".equals(langKey)
                || "nim".equals(langKey) || "kt".equals(langKey) || "kts".equals(langKey)) {
            return null;
        }
        return prefs[0];
    }

    private static synchronized void fetchWandboxList(boolean forceRefresh) {
        if (!forceRefresh && cachedWandboxCompilers != null
                && (System.currentTimeMillis() - cacheTimestamp) < 3600_000L) return;
        HttpURLConnection conn = null;
        try {
            conn = NetRoute.open(new URL(WANDBOX_LIST));
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("User-Agent", "HEROESGPT/60.0");
            if (conn.getResponseCode() != 200) return;
            String raw = readBounded(conn.getInputStream(), 512 * 1024);
            JSONArray arr = new JSONArray(raw);
            Map<String, String> m = new HashMap<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String name = o.optString("name", "");
                String lang = o.optString("language", "");
                if (!name.isEmpty()) m.put(name, lang);
            }
            if (!m.isEmpty()) {
                cachedWandboxCompilers = m;
                cacheTimestamp = System.currentTimeMillis();
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readBounded(InputStream is, int maxBytes) {
        if (is == null) return "";
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            int total = 0;
            while ((n = in.read(buf)) > 0) {
                int take = Math.min(n, maxBytes - total);
                if (take > 0) {
                    bos.write(buf, 0, take);
                    total += take;
                }
                if (total >= maxBytes) break;
            }
            return bos.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    /** Formats a quick preview snippet of supported languages for UI tooltips. */
    public static String summaryBadge() {
        return supportedLanguageCount() + " لغة مدعومة (محلي + Wandbox مجاني بدون مفتاح)";
    }

    @SuppressWarnings("unused")
    private static String readAll(BufferedReader br) throws Exception {
        StringBuilder sb = new StringBuilder();
        String ln;
        while ((ln = br.readLine()) != null) sb.append(ln).append('\n');
        return sb.toString();
    }
}
