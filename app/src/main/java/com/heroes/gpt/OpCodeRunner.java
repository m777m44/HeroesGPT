package com.heroes.gpt;

import android.content.Context;

/**
 * v53: OpenCode CLI as a genuine internal coding runner inside the HEROES Linux sandbox
 * (PRoot · Alpine). Installs itself on first use with an automatic fallback chain
 * (npm -g → bun -g → go install), verifies with {@code opencode --version} / {@code --help},
 * symlinks the binary into /usr/local/bin so every shell finds it, then runs tasks headlessly
 * ({@code opencode run "<task>"}) streaming output into the folding terminal UI.
 *
 * <p>If OpenCode itself fails (missing binary, auth, quota, network), {@link #runTask} returns
 * a structured {@code OPENCODE_UNAVAILABLE} marker so the caller can fall back to the app's
 * own providers (Pollinations/Kilo/Gemini Gateway/HEROES Cloudflare) without failing the
 * user's task.</p>
 *
 * <p>All methods block: call from a worker thread only.</p>
 */
public final class OpCodeRunner {

    public static final String UNAVAILABLE = "OPENCODE_UNAVAILABLE";

    private static final long INSTALL_TIMEOUT_MS = 10L * 60_000;
    private static final long RUN_TIMEOUT_MS = 8L * 60_000;
    private static final long VERIFY_TIMEOUT_MS = 60_000;
    private static volatile Boolean cachedInstalled;

    private OpCodeRunner() { }

    /** Installs (if needed) and verifies the CLI. Returns null on success, else the reason. */
    public static String ensureInstalled(Context ctx, LinuxSandbox.Output out) {
        Boolean known = cachedInstalled;
        if (known != null && known) return null;
        Map<String, String> noFiles = null;
        LinuxSandbox.Exec e = LinuxSandbox.runScript(ctx, installScript(), null, noFiles,
                INSTALL_TIMEOUT_MS, out, null);
        if (e.setupError != null) return e.setupError;
        if (e.exitCode != 0) {
            return "OpenCode install failed (exit " + e.exitCode + "):\n" + tail(e.output);
        }
        cachedInstalled = true;
        return null;
    }

    /** Runs {@code opencode run "<task>"} headlessly and returns its output. */
    public static LinuxSandbox.Exec runTask(Context ctx, String task, LinuxSandbox.Output out,
                                            LinuxSandbox.Cancel cancel) {
        String script =
                "HEROES_OC_TASK=$(cat);\n" +
                "if ! command -v opencode >/dev/null 2>&1; then\n" +
                "  echo \"[heroes] OpenCode غير مثبّت بعد — محاولة تثبيت سريعة…\"\n" +
                "  heroes_install_opencode || { echo \"" + UNAVAILABLE + "\"; exit 3; }\n" +
                "fi\n" +
                "opencode run \"$HEROES_OC_TASK\"\n" +
                "exit $?\n";
        LinuxSandbox.Exec e = LinuxSandbox.runScript(ctx, script,
                task == null ? "" : task, null, RUN_TIMEOUT_MS, out, cancel);
        if (e.setupError == null && e.exitCode != 0 && e.output != null
                && e.output.contains(UNAVAILABLE)) {
            cachedInstalled = null;
        }
        return e;
    }

    /** Install + verify chain, also callable from any sandbox script. */
    private static String installScript() {
        return "heroes_install_opencode() {\n" +
                "  if command -v opencode >/dev/null 2>&1; then return 0; fi\n" +
                "  export npm_config_prefix=\"$HOME/.npm-global\"\n" +
                "  if command -v npm >/dev/null 2>&1; then\n" +
                "    echo \"[heroes] installing OpenCode via npm…\"\n" +
                "    npm install -g opencode-ai >/dev/null 2>&1 || npm install -g opencode >/dev/null 2>&1\n" +
                "  fi\n" +
                "  if ! command -v opencode >/dev/null 2>&1 && command -v bun >/dev/null 2>&1; then\n" +
                "    echo \"[heroes] npm failed — trying bun…\"\n" +
                "    bun install -g opencode-ai >/dev/null 2>&1 || bun install -g opencode >/dev/null 2>&1\n" +
                "  fi\n" +
                "  if ! command -v opencode >/dev/null 2>&1 && ! command -v go >/dev/null 2>&1; then\n" +
                "    echo \"[heroes] trying go toolchain…\"\n" +
                "    apk add --no-cache go git >/dev/null 2>&1\n" +
                "  fi\n" +
                "  if ! command -v opencode >/dev/null 2>&1 && command -v go >/dev/null 2>&1; then\n" +
                "    echo \"[heroes] installing OpenCode via go…\"\n" +
                "    GOBIN=\"$HOME/go/bin\" go install github.com/opencode-ai/opencode@latest >/dev/null 2>&1\n" +
                "  fi\n" +
                "  OC_BIN=\"$(command -v opencode 2>/dev/null)\"\n" +
                "  if [ -z \"$OC_BIN\" ]; then\n" +
                "    OC_BIN=\"$(find \"$HOME/.npm-global\" \"$HOME/.bun\" \"$HOME/go\" /usr/local/lib -type f -name opencode 2>/dev/null | head -1)\"\n" +
                "  fi\n" +
                "  if [ -n \"$OC_BIN\" ] && [ -x \"$OC_BIN\" ]; then\n" +
                "    ln -sf \"$OC_BIN\" /usr/local/bin/opencode 2>/dev/null\n" +
                "    chmod +x \"$OC_BIN\" 2>/dev/null\n" +
                "    return 0\n" +
                "  fi\n" +
                "  return 1\n" +
                "}\n" +
                "if heroes_install_opencode; then\n" +
                "  echo \"[heroes] opencode --version: $(opencode --version 2>&1 | head -1)\"\n" +
                "  opencode --help >/dev/null 2>&1 && echo \"[heroes] opencode --help: ok\"\n" +
                "  exit 0\n" +
                "fi\n" +
                "echo \"" + UNAVAILABLE + "\"\n" +
                "exit 3\n";
    }

    private static String tail(String s) {
        if (s == null) return "";
        s = s.trim();
        return s.length() <= 1200 ? s : "…" + s.substring(s.length() - 1200);
    }

    /** AgentTools entry: runs a coding task through OpenCode with provider fallback note. */
    public static String runTool(Context c, String task) {
        if (task == null || task.trim().isEmpty()) {
            return "Error: opencode needs a task: {\"task\": \"...\"}";
        }
        StringBuilder log = new StringBuilder();
        LinuxSandbox.Output out = line -> {
            synchronized (log) {
                if (log.length() < 20_000) log.append(line).append('\n');
            }
        };
        String installErr = ensureInstalled(c, out);
        if (installErr != null) {
            return UNAVAILABLE + "\n" + installErr.trim()
                    + "\nFALLBACK: استخدم مزوّدات HEROES المدمجة (Pollinations/Kilo/Gemini Gateway/HEROES Cloudflare) لتنفيذ المهمة.";
        }
        LinuxSandbox.Exec e = runTask(c, task, out, null);
        if (e.setupError != null) {
            return UNAVAILABLE + "\n" + e.setupError
                    + "\nFALLBACK: استخدم مزوّدات HEROES المدمجة لتنفيذ المهمة.";
        }
        String head = "[HEROES · OpenCode CLI · exit " + e.exitCode + " · "
                + (e.elapsedMs / 1000L) + "s]\n";
        return head + BuddyUntrusted.fenced("OPENCODE", e.output == null ? "" : e.output.trim());
    }
}
