package com.heroes.gpt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java sandbox auto-fix, script normalization, missing-package mapping,
 * Wandbox cloud fallback heuristics, and UI brand normalization for HEROES.
 *
 * Kept free of android.* imports so it runs directly inside JVM regression tests.
 */
public final class SandboxAutoFix {

    private static final Pattern NOT_FOUND_PAT = Pattern.compile(
            "(?m)(?:^|:\\s*)(?:sh|bash|/bin/sh|/bin/bash|env|sudo)?:?\\s*(?:line\\s+\\d+:\\s*)?"
                    + "([A-Za-z0-9_+.-]+):\\s*(?:not found|command not found|No such file or directory)");

    private static final Pattern SECRET_PAT = Pattern.compile(
            "(?i)(?:API_KEY|ACCESS_TOKEN|AUTH_TOKEN|CLIENT_SECRET|PASSWORD|PRIVATE KEY|GH_TOKEN|OPENAI_API_KEY|ANTHROPIC_API_KEY|HF_TOKEN|sk-[A-Za-z0-9]{16,})");

    private SandboxAutoFix() {}

    /** Strips UTF-8 BOM and converts CRLF/CR line endings to LF to prevent bad-interpreter exit=126/127. */
    public static String normalizeScript(String script) {
        if (script == null) return "";
        String s = script;
        if (!s.isEmpty() && s.charAt(0) == '\uFEFF') {
            s = s.substring(1);
        }
        return s.replace("\r\n", "\n").replace("\r", "\n");
    }

    /**
     * v63: guarantees a usable shebang so scripts that are executed directly
     * ({@code ./script.sh}) never die with exit=126 "bad interpreter" or exit=127.
     * A script that already starts with {@code #!} is returned unchanged.
     */
    public static String ensureShebang(String script) {
        String s = normalizeScript(script);
        if (s.isEmpty()) return s;
        int nl = s.indexOf('\n');
        String first = (nl < 0 ? s : s.substring(0, nl)).trim();
        if (first.startsWith("#!")) return s;
        return "#!/bin/sh\n" + s;
    }

    private static boolean isDockerLine(String line) {
        String t = line.trim();
        if (t.startsWith("sudo ")) t = t.substring(5).trim();
        return t.equals("docker") || t.equals("docker-compose")
                || t.startsWith("docker ") || t.startsWith("docker\t")
                || t.startsWith("docker-compose ") || t.startsWith("docker-compose\t");
    }

    private static final Pattern HEREDOC_OPEN = Pattern.compile("<<-?\\s*['\"]?([A-Za-z_][A-Za-z0-9_]*)['\"]?");

    /**
     * v63: containers cannot run inside PRoot on a phone, so every docker / docker-compose
     * invocation of a generated script is turned into an explanatory comment instead of
     * dying with "docker: command not found" (exit=127). Heredoc bodies are left intact —
     * they are data, not commands.
     */
    public static String neutralizeDocker(String script) {
        String s = normalizeScript(script);
        if (s.isEmpty() || s.indexOf("docker") < 0) return s;
        String[] lines = s.split("\n", -1);
        StringBuilder out = new StringBuilder(s.length() + 128);
        String heredocEnd = null;
        boolean continuingDocker = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (i > 0) out.append('\n');
            String trimmed = line.trim();
            if (heredocEnd != null) {
                out.append(line);
                if (trimmed.equals(heredocEnd)) heredocEnd = null;
                continuingDocker = false;
                continue;
            }
            boolean dockerLine = continuingDocker || isDockerLine(line);
            if (dockerLine) {
                out.append("# [heroes] skipped (docker is unavailable inside PRoot): ").append(line);
                continuingDocker = line.endsWith("\\");
                continue;
            }
            Matcher h = HEREDOC_OPEN.matcher(line);
            if (h.find()) {
                heredocEnd = h.group(1);
                // A heredoc opened on a docker line would already have been commented above.
            }
            out.append(line);
        }
        return out.toString();
    }

    /**
     * The full pre-run pass for every script the app itself generates: line endings fixed,
     * shebang guaranteed, docker invocations neutralized. Applied before chmod and execution
     * so no generated script can end with exit=126/127 or a dead docker dependency.
     */
    public static String prepareGeneratedScript(String script) {
        return ensureShebang(neutralizeDocker(script));
    }

    /** True when exit code or output indicates permission denied, missing +x bit, noexec, or bad interpreter. */
    public static boolean isPermissionOrExecError(int exitCode, String output) {
        if (exitCode == 126) return true;
        String low = (output == null ? "" : output).toLowerCase(Locale.US);
        return low.contains("permission denied")
                || low.contains("cannot execute")
                || low.contains("not executable")
                || low.contains("bad interpreter")
                || low.contains("exec format error")
                || low.contains("text file busy");
    }

    /** True when exit code or output indicates a missing binary/command. */
    public static boolean isCommandNotFound(int exitCode, String output) {
        if (exitCode == 127) return true;
        String low = (output == null ? "" : output).toLowerCase(Locale.US);
        return low.contains("command not found")
                || low.contains(": not found");
    }

    /** True when a mount refuses executable bits (chmod cannot fix a noexec mount directly). */
    public static boolean isNoExecError(String output) {
        String low = (output == null ? "" : output).toLowerCase(Locale.US);
        return low.contains("noexec")
                || low.contains("operation not permitted")
                || low.contains("oci runtime")
                || low.contains("exec format error");
    }

    /** True when we should avoid sending a script to a third-party cloud sandbox because it appears to hold secrets. */
    public static boolean containsPotentialSecret(String script) {
        if (script == null || script.isEmpty()) return false;
        return SECRET_PAT.matcher(script).find();
    }

    /** Decides whether PRoot failure or persistent exit=126 should fall back to Wandbox Cloud. */
    public static boolean shouldFallbackToCloud(int exitCode, String setupError, String output) {
        if (setupError != null && !setupError.trim().isEmpty()) return true;
        if (exitCode == 126 && isNoExecError(output)) return true;
        return exitCode == 126;
    }

    /** POSIX snippet ensuring scripts in the workspace carry the executable bit before running. */
    public static String buildChmodPrepass(String workspaceDir) {
        String ws = (workspaceDir == null || workspaceDir.trim().isEmpty()) ? "/workspace" : workspaceDir.trim();
        return "find " + SandboxScript.shQuote(ws)
                + " -maxdepth 3 -path " + SandboxScript.shQuote(ws + "/.heroes") + " -prune"
                + " -o -type f \\( -name '*.sh' -o -name '*.bash' -o -name '*.py' \\)"
                + " -exec chmod +x {} + 2>/dev/null || true\n";
    }

    /** Returns an explicit interpreter command so scripts still run even when +x is stripped or mount is noexec. */
    public static String explicitInterpreterFor(String path, String content) {
        String p = path == null ? "" : path.toLowerCase(Locale.US);
        String first = "";
        if (content != null) {
            int nl = content.indexOf('\n');
            first = (nl < 0 ? content : content.substring(0, nl)).trim().toLowerCase(Locale.US);
        }
        if (p.endsWith(".py") || first.contains("python")) return "python3";
        if (p.endsWith(".js") || p.endsWith(".mjs") || p.endsWith(".cjs") || first.contains("node")) return "node";
        if (p.endsWith(".bash") || first.contains("bash")) return "bash";
        return "sh";
    }

    /** Maps missing command errors in shell output to Alpine apk package names. */
    public static List<String> missingApkPackages(String output) {
        Set<String> pkgs = new LinkedHashSet<>();
        if (output == null || output.isEmpty()) return new ArrayList<>();
        Matcher m = NOT_FOUND_PAT.matcher(output);
        while (m.find()) {
            String pkg = mapCommandToApk(m.group(1));
            if (pkg != null) pkgs.add(pkg);
        }
        String low = output.toLowerCase(Locale.US);
        if (low.contains("python3: not found") || low.contains("no module named pip")) pkgs.add("python3");
        if (low.contains("pip3: not found") || low.contains("pip: not found")) pkgs.add("py3-pip");
        if (low.contains("bash: not found") || low.contains("/bin/bash: bad interpreter")) pkgs.add("bash");
        if (low.contains("node: not found") || low.contains("nodejs: not found")) pkgs.add("nodejs");
        if (low.contains("npm: not found") || low.contains("npx: not found")) pkgs.add("npm");
        if (low.contains("git: not found")) pkgs.add("git");
        if (low.contains("curl: not found")) pkgs.add("curl");
        if (low.contains("wget: not found")) pkgs.add("wget");
        if (low.contains("jq: not found")) pkgs.add("jq");
        if (low.contains("sqlite3: not found")) pkgs.add("sqlite");
        if (low.contains("gcc: not found")) pkgs.add("gcc");
        if (low.contains("g++: not found")) pkgs.add("g++");
        if (low.contains("make: not found")) pkgs.add("make");
        if (low.contains("go: not found")) pkgs.add("go");
        if (low.contains("unzip: not found")) pkgs.add("unzip");
        return new ArrayList<>(pkgs);
    }

    private static String mapCommandToApk(String cmd) {
        if (cmd == null) return null;
        switch (cmd.trim().toLowerCase(Locale.US)) {
            case "python":
            case "python3": return "python3";
            case "pip":
            case "pip3": return "py3-pip";
            case "node":
            case "nodejs": return "nodejs";
            case "npm":
            case "npx": return "npm";
            case "bash": return "bash";
            case "git": return "git";
            case "curl": return "curl";
            case "wget": return "wget";
            case "jq": return "jq";
            case "sqlite3": return "sqlite";
            case "gcc": return "gcc";
            case "g++": return "g++";
            case "make": return "make";
            case "go": return "go";
            case "rustc": return "rust";
            case "cargo": return "cargo";
            case "java":
            case "javac": return "openjdk17";
            case "ruby": return "ruby";
            case "php": return "php83";
            case "unzip": return "unzip";
            case "tar": return "tar";
            default: return null;
        }
    }

    /** Builds a healed POSIX retry script for exit=126 (chmod + interpreter) or exit=127 (apk add). */
    public static String buildHealedScript(String originalScript, int lastExit, String lastOutput, String workspaceDir) {
        // v63: the healed script is generated by the app — shebang guaranteed, docker stripped.
        String clean = prepareGeneratedScript(originalScript);
        StringBuilder sb = new StringBuilder(clean.length() + 512);
        sb.append("#!/bin/sh\n");
        sb.append("export PATH=\"/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin:$PATH\"\n");
        sb.append(buildChmodPrepass(workspaceDir));
        if (isCommandNotFound(lastExit, lastOutput)) {
            List<String> pkgs = missingApkPackages(lastOutput);
            if (!pkgs.isEmpty()) {
                sb.append("echo \"[heroes-autofix] installing missing packages: ");
                for (int i = 0; i < pkgs.size(); i++) {
                    if (i > 0) sb.append(' ');
                    sb.append(pkgs.get(i));
                }
                sb.append("\"\n");
                sb.append("command -v apk >/dev/null 2>&1 && apk add --no-cache");
                for (String pkg : pkgs) sb.append(' ').append(pkg);
                sb.append(" >/dev/null 2>&1 || true\n");
            }
        }
        sb.append("if [ -f /usr/local/bin/buddy-run ]; then chmod +x /usr/local/bin/buddy-run 2>/dev/null || true; fi\n");
        sb.append("if [ -f /usr/local/bin/heroes-agents-install ]; then chmod +x /usr/local/bin/heroes-agents-install 2>/dev/null || true; fi\n");
        sb.append(clean);
        if (!clean.endsWith("\n")) sb.append('\n');
        return sb.toString();
    }

    /** Maps a file extension or script name to UniversalRunner's Wandbox language key. */
    public static String wandboxLangForExt(String extOrName) {
        if (extOrName == null) return "sh";
        String s = extOrName.trim().toLowerCase(Locale.US);
        int dot = s.lastIndexOf('.');
        if (dot >= 0 && dot < s.length() - 1) s = s.substring(dot + 1);
        switch (s) {
            case "py":
            case "python": return "py";
            case "js":
            case "mjs":
            case "cjs":
            case "javascript": return "js";
            case "ts":
            case "typescript": return "ts";
            case "bash":
            case "zsh": return "bash";
            case "sh": return "sh";
            case "c": return "c";
            case "cc":
            case "cxx":
            case "cpp": return "cpp";
            case "java": return "java";
            case "rb":
            case "ruby": return "rb";
            case "php": return "php";
            case "go": return "go";
            case "rs":
            case "rust": return "rs";
            case "dart":
            case "flutter": return "dart";
            case "kt":
            case "kotlin": return "kt";
            case "kts": return "kts";
            case "swift": return "swift";
            case "zig": return "zig";
            case "nim": return "nim";
            case "lua": return "lua";
            case "pl":
            case "perl": return "pl";
            case "r": return "r";
            case "cs":
            case "csharp": return "cs";
            case "hs":
            case "haskell": return "hs";
            case "scala": return "scala";
            case "groovy": return "groovy";
            case "ex":
            case "elixir": return "ex";
            case "erl":
            case "erlang": return "erl";
            case "sql": return "sql";
            default: return "sh";
        }
    }

    /** True when an artifact is synthetic chat prose (e.g. response.md / #doc), not project source code. */
    public static boolean isSyntheticDocArtifact(String fileName, String id) {
        if (id != null && id.endsWith("#doc")) return true;
        String n = fileName == null ? "" : fileName.trim().toLowerCase(Locale.US);
        return n.equals("response.md") || n.endsWith("/response.md");
    }

    /** True when a model drifted into a "Prompt Engineer" chatbot persona instead of writing/fixing app code. */
    public static boolean looksLikePromptEngineerDrift(String reply) {
        if (reply == null || reply.isEmpty()) return false;
        String low = reply.toLowerCase(Locale.US);
        return low.contains("مُهندس برومبتات")
                || low.contains("مهندس برومبتات")
                || (low.contains("prompt engineer") && low.contains("أرسل لي أول مدخل"))
                || low.contains("send me your first raw input");
    }

    /** Orders project files for auto-fix: failing file first, then manifests, entry points, then other source files. */
    public static List<String> prioritizeAutoFixFiles(Collection<String> fileNames, String errorReport) {
        List<String> failing = new ArrayList<>();
        List<String> manifests = new ArrayList<>();
        List<String> entries = new ArrayList<>();
        List<String> others = new ArrayList<>();
        String target = WandboxCompat.extractReportFile(errorReport);
        String targetLow = target == null ? "" : target.toLowerCase(Locale.US);
        if (fileNames == null) return others;
        for (String name : fileNames) {
            if (name == null || name.trim().isEmpty()) continue;
            if (isSyntheticDocArtifact(name, null)) continue;
            String low = name.trim().toLowerCase(Locale.US);
            if (!targetLow.isEmpty() && (low.equals(targetLow) || low.endsWith("/" + targetLow) || targetLow.endsWith("/" + low))) {
                failing.add(name);
            } else if (low.endsWith("pubspec.yaml") || low.endsWith("package.json")
                    || low.endsWith("androidmanifest.xml") || low.endsWith("build.gradle")
                    || low.endsWith("build.gradle.kts") || low.endsWith("requirements.txt")
                    || low.endsWith("cargo.toml") || low.endsWith("go.mod")) {
                manifests.add(name);
            } else if (low.endsWith("main.dart") || low.endsWith("index.html")
                    || low.endsWith("app.py") || low.endsWith("main.py")
                    || low.endsWith("mainactivity.java") || low.endsWith("mainactivity.kt")
                    || low.endsWith("index.js") || low.endsWith("index.ts") || low.endsWith("app.tsx")) {
                entries.add(name);
            } else {
                others.add(name);
            }
        }
        List<String> out = new ArrayList<>(failing.size() + manifests.size() + entries.size() + others.size());
        out.addAll(failing);
        out.addAll(manifests);
        out.addAll(entries);
        out.addAll(others);
        return out;
    }

    /** Replaces user-facing upstream brand names with HEROES while leaving license attribution untouched. */
    public static String rebrandUserText(String text) {
        if (text == null || text.isEmpty()) return "";
        if (text.contains("Ps-NC-1.0") || text.contains("DarkPs/FanuonAI") || text.contains("Licensed under")) {
            return text;
        }
        return text
                .replaceAll("(?i)\\b(titan\\s*ps|tital\\s*ps|dark\\s*ps|dark-ps|ps[-\\s]?agent)\\b", "HEROES")
                .replaceAll("\\bTitan\\b", "HEROES")
                .replaceAll("\\btitan\\b", "HEROES")
                .replaceAll("تايتان|تيتان|دارك\\s*بي\\s*اس", "HEROES");
    }
}
