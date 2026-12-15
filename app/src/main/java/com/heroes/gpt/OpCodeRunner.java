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

    private OpCodeRunner() { }

    /** Installs (if needed) and verifies the CLI. Returns null on success, else the reason. */
    public static String ensureInstalled(Context ctx, LinuxSandbox.Output out) {
        // Always verify the executable: the sandbox or packages may have been reset.
        LinuxSandbox.Exec e = LinuxSandbox.runScript(ctx, installScript(), null, null,
                INSTALL_TIMEOUT_MS, out, null);
        if (e.setupError != null) return e.setupError;
        if (e.cancelled || e.timedOut) return "OpenCode verification was interrupted or timed out";
        if (e.exitCode != 0) {
            return "OpenCode install failed (exit " + e.exitCode + "):\n" + tail(e.output);
        }
        return null;
    }

    /** Runs {@code opencode run "<task>"} headlessly and returns its output. */
    public static LinuxSandbox.Exec runTask(Context ctx, String task, LinuxSandbox.Output out,
                                            LinuxSandbox.Cancel cancel) {
        String script =
                "HEROES_OC_TASK=$(cat);\n" +
                "if ! command -v opencode >/dev/null 2>&1; then\n" +
                "  echo \"[heroes] OpenCode غير مثبّت بعد — محاولة تثبيت تلقائية سريعة…\"\n" +
                "  if command -v heroes-agents-install >/dev/null 2>&1; then\n" +
                "    heroes-agents-install opencode || { echo \"" + UNAVAILABLE + ": تعذّر تثبيت OpenCode تلقائيًا (نفّذ heroes-agents-install opencode من الطرفية أو اختر مزودًا سحابيًا)\"; exit 127; }\n" +
                "  else\n" +
                "    echo \"" + UNAVAILABLE + ": أداة OpenCode غير مثبتة بعد داخل بيئة Linux.\"\n" +
                "    exit 127\n" +
                "  fi\n" +
                "fi\n" +
                "opencode run \"$HEROES_OC_TASK\"\n" +
                "exit $?\n";
        LinuxSandbox.Exec e = LinuxSandbox.runScript(ctx, script,
                task == null ? "" : task, null, RUN_TIMEOUT_MS, out, cancel);
        return e;
    }

    /** Install + verify chain, also callable from any sandbox script. */
    private static String installScript() {
        return "heroes_install_opencode() {\n" +
                "  if command -v opencode >/dev/null 2>&1; then return 0; fi\n" +
                "  export npm_config_prefix=\"$HOME/.npm-global\"\n" +
                "  if command -v npm >/dev/null 2>&1; then\n" +
                "    echo \"[heroes] installing OpenCode via npm…\"\n" +
                "    npm install -g opencode-ai >/dev/null 2>&1\n" +
                "  fi\n" +
                "  if ! command -v opencode >/dev/null 2>&1 && command -v bun >/dev/null 2>&1; then\n" +
                "    echo \"[heroes] npm failed — trying bun…\"\n" +
                "    bun install -g opencode-ai >/dev/null 2>&1\n" +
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
                "  opencode --version || exit $?\n" +
                "  opencode --help >/dev/null 2>&1 || exit $?\n" +
                "  echo \"[heroes] opencode --help: ok\"\n" +
                "  exit 0\n" +
                "fi\n" +
                "echo \"" + UNAVAILABLE + "\"\n" +
                "exit 3\n";
    }

    /** v54.1: agents available through {@link #runAgentTool}. */
    public static boolean isKnownAgent(String a) {
        return "claude".equals(a) || "codex".equals(a) || "opencode".equals(a)
                || "agy".equals(a) || "antigravity".equals(a) || "grok".equals(a)
                || "copilot".equals(a) || "pi".equals(a);
    }

    /**
     * v54.1 (Buddy parity): runs ANY installed HEROES CLI agent headlessly inside PRoot —
     * claude / codex / opencode / grok / copilot / pi. Installs the agent on demand via
     * {@code heroes-agents-install}, streams every output line to {@link AgentEventBus}
     * (type {@code cli_output}) so the console, bubble and terminal can follow live, and
     * returns a fenced result. Falls back with {@link #UNAVAILABLE} instead of failing.
     */
    public static String runAgentTool(Context c, String agent, String task, String session) {
        String a = agent == null ? "opencode" : agent.trim().toLowerCase();
        if ("agy".equals(a) || "antigravity".equals(a))
            return "Error: Antigravity CLI is not installed or integrated; it is not OpenCode.";
        if (!isKnownAgent(a)) {
            return "Error: وكيل غير معروف: " + agent
                    + " — المتاح: claude, codex, opencode, grok, copilot, pi";
        }
        if (task == null || task.trim().isEmpty()) {
            return "Error: cli_run يحتاج مهمة: {\"agent\": \"" + a
                    + "\", \"task\": \"...\"}";
        }
        String sid = session == null || session.trim().isEmpty() ? "cli" : session.trim();
        StringBuilder log = new StringBuilder();
        LinuxSandbox.Output out = line -> {
            synchronized (log) {
                if (log.length() < 20_000) log.append(line).append('\n');
            }
            AgentEventBus.post(sid, "cli_output", line);
        };
        AgentEventBus.post(sid, "stage", "cli:" + a + " start");
        String script = agentRunScript(a);
        LinuxSandbox.Exec e = LinuxSandbox.runScript(c, script,
                task, null, RUN_TIMEOUT_MS, out, null);
        AgentEventBus.post(sid, "done", "cli:" + a + " exit=" + e.exitCode);
        if (e.setupError != null) {
            return UNAVAILABLE + "\n" + e.setupError
                    + "\nFALLBACK: استخدم مزوّدات HEROES المدمجة لتنفيذ المهمة.";
        }
        String head = "[HEROES · CLI · " + a + " · exit " + e.exitCode + " · "
                + (e.elapsedMs / 1000L) + "s]\n";
        return head + BuddyUntrusted.fenced("CLI:" + a.toUpperCase(),
                e.output == null ? "" : e.output.trim());
    }

    /** v54.1: installs/repairs one HEROES CLI agent inside PRoot (heroes-agents-install). */
    public static String installAgentTool(Context c, String agent) {
        String a = agent == null ? "opencode" : agent.trim().toLowerCase();
        if ("agy".equals(a) || "antigravity".equals(a))
            return "Error: Antigravity CLI is not installed or integrated; it is not OpenCode.";
        if (!isKnownAgent(a)) {
            return "Error: وكيل غير معروف: " + agent
                    + " — المتاح: claude, codex, opencode, grok, copilot, pi";
        }
        StringBuilder log = new StringBuilder();
        LinuxSandbox.Output out = line -> {
            synchronized (log) {
                if (log.length() < 20_000) log.append(line).append('\n');
            }
        };
        LinuxSandbox.Exec e = LinuxSandbox.runScript(c,
                "heroes-agents-install " + a + " 2>&1\nexit $?\n",
                null, null, INSTALL_TIMEOUT_MS, out, null);
        if (e.setupError != null) return "Error: CLI installation could not start: " + e.setupError;
        if (e.timedOut || e.cancelled) return "Error: CLI installation timed out or was cancelled.";
        String head = "[HEROES · CLI install · " + a + " · exit " + e.exitCode + "]\n";
        return head + BuddyUntrusted.fenced("CLI_INSTALL", e.output == null ? "" : e.output.trim());
    }

    /** Headless invocation table for the HEROES CLI agents (Buddy parity). */
    private static String agentRunScript(String agent) {
        StringBuilder b = new StringBuilder();
        b.append("HEROES_TASK=$(cat);\n");
        b.append("if ! command -v ").append(agent).append(" >/dev/null 2>&1; then\n");
        b.append("  echo \"[heroes] ").append(agent).append(" غير مثبّت — تثبيت تلقائي…\"\n");
        b.append("  heroes-agents-install ").append(agent).append(" 2>&1 | tail -n 4\n");
        b.append("fi\n");
        b.append("command -v ").append(agent).append(" >/dev/null 2>&1 || { echo \"")
                .append(UNAVAILABLE).append(" (agent not found)\"; exit 3; }\n");
        b.append("case \"").append(agent).append("\" in\n");
        b.append("  claude) claude -p \"$HEROES_TASK\" ;;\n");
        b.append("  codex) codex exec \"$HEROES_TASK\" ;;\n");
        b.append("  opencode) opencode run \"$HEROES_TASK\" ;;\n");
        b.append("  grok) grok \"$HEROES_TASK\" ;;\n");
        b.append("  copilot) copilot -p \"$HEROES_TASK\" ;;\n");
        b.append("  pi) pi \"$HEROES_TASK\" ;;\n");
        b.append("  *) echo \"").append(UNAVAILABLE).append(" (no runner)\"; exit 3 ;;\n");
        b.append("esac\n");
        b.append("exit $?\n");
        return b.toString();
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
