package com.heroes.gpt;

import android.content.Context;

import java.util.Locale;

/**
 * v63 (pack 3.2): <b>HeroesCliRunner</b> — the official, self-contained invocation path for
 * the HEROES CLI agents inside the PRoot sandbox, registered as a runner of its own (a clean
 * seam next to {@link OpCodeRunner}, which keeps its legacy callers working).
 *
 * <p>Responsibilities:</p>
 * <ol>
 *   <li><b>Verify</b> the agent really works before trusting it — {@code <agent> --version}
 *       must exit 0; a missing or broken binary triggers the install chain
 *       ({@code heroes-agents-install <agent>} → npm → bun → go, symlinked into
 *       /usr/local/bin) and is verified again.</li>
 *   <li><b>Run</b> the task headlessly with the agent's canonical non-interactive command,
 *       streaming every output line to {@link AgentEventBus} ({@code cli_output}) so the
 *       console and terminal follow live.</li>
 *   <li><b>Fall back cleanly</b>: when the agent cannot be installed or verified the method
 *       returns a structured {@link #UNAVAILABLE} marker instead of failing the user's
 *       task, so the caller can route to the built-in cloud providers.</li>
 * </ol>
 *
 * <p>All methods block — call them from a worker thread only.</p>
 */
public final class HeroesCliRunner {

    /** Marker every caller checks before falling back to the built-in providers. */
    public static final String UNAVAILABLE = "CLI_UNAVAILABLE";

    private static final long INSTALL_TIMEOUT_MS = 10L * 60_000;
    private static final long RUN_TIMEOUT_MS = 8L * 60_000;
    private static final long VERIFY_TIMEOUT_MS = 60_000;

    /** The agents this runner serves (the agy/antigravity chain is intentionally excluded). */
    private static final String[] AGENTS = {
            "claude", "codex", "opencode", "grok", "copilot", "pi"
    };

    private HeroesCliRunner() { }

    /** True when {@code agent} is one of the supported CLI agents. */
    public static boolean supports(String agent) {
        String a = normalize(agent);
        for (String s : AGENTS) if (s.equals(a)) return true;
        return false;
    }

    /** Canonical headless invocation of each agent ({@code argv} without the task). */
    static String commandFor(String agent) {
        String a = normalize(agent);
        switch (a) {
            case "claude":   return "claude -p";
            case "codex":    return "codex exec";
            case "opencode": return "opencode run";
            case "grok":     return "grok";
            case "copilot":  return "copilot -p";
            case "pi":       return "pi";
            default:         return "";
        }
    }

    /**
     * Verifies the agent with {@code <agent> --version} inside the sandbox.
     *
     * @return {@code null} when the agent answers, otherwise the Arabic reason
     */
    public static String verify(Context c, String agent) {
        String a = normalize(agent);
        if (!supports(a)) return "وكيل CLI غير معروف: " + agent;
        StringBuilder log = new StringBuilder();
        LinuxSandbox.Output out = line -> {
            synchronized (log) { if (log.length() < 4_000) log.append(line).append('\n'); }
        };
        LinuxSandbox.Exec e = LinuxSandbox.runScript(c,
                "command -v " + a + " >/dev/null 2>&1 || { echo \"missing\"; exit 127; }\n"
                        + "HEROES_VER=$(" + a + " --version 2>&1); HEROES_RC=$?\n"
                        + "printf '%s\\n' \"$HEROES_VER\" | head -n 3\n"
                        + "exit $HEROES_RC\n",
                null, null, VERIFY_TIMEOUT_MS, out, null);
        if (e.setupError != null) return "تعذّر الوصول إلى بيئة Linux: " + e.setupError;
        if (e.exitCode == 127 || (e.output != null && e.output.contains("missing"))) {
            return "الأمر " + a + " غير مثبت داخل بيئة Linux.";
        }
        if (e.cancelled || e.timedOut) return "استعلام إصدار " + a + " انتهى بالمهلة.";
        if (e.exitCode != 0) {
            return "فشل التحقق من " + a + " (exit " + e.exitCode + "): " + tail(e.output);
        }
        return null;
    }

    /**
     * Installs the agent through the chained installer and then verifies it really answers
     * {@code --version} (the chain must not lie about success).
     *
     * @return {@code null} on success, else the reason
     */
    public static String install(Context c, String agent) {
        String a = normalize(agent);
        if (!supports(a)) return "وكيل CLI غير معروف: " + agent;
        StringBuilder log = new StringBuilder();
        LinuxSandbox.Output out = line -> {
            synchronized (log) { if (log.length() < 12_000) log.append(line).append('\n'); }
        };
        LinuxSandbox.Exec e = LinuxSandbox.runScript(c,
                "if command -v heroes-agents-install >/dev/null 2>&1; then\n"
                        + "  heroes-agents-install " + a + " 2>&1\n"
                        + "  exit $?\n"
                        + "fi\n"
                        + "echo \"heroes-agents-install is missing inside the sandbox\"\n"
                        + "exit 127\n",
                null, null, INSTALL_TIMEOUT_MS, out, null);
        if (e.setupError != null) return "تعذّر بدء التثبيت: " + e.setupError;
        if (e.cancelled || e.timedOut) return "تثبيت " + a + " انتهى بالمهلة أو أُلغي.";
        if (e.exitCode != 0) {
            return "فشل تثبيت " + a + " (exit " + e.exitCode + "): " + tail(e.output);
        }
        return verify(c, a);
    }

    /**
     * The official path: verify → install-and-reverify on demand → run the task headlessly.
     * Streams to {@link AgentEventBus} and returns a fenced result, or {@link #UNAVAILABLE}
     * with the reason so the caller can fall back to the built-in providers.
     */
    public static String run(Context c, String agent, String task, String session) {
        String a = normalize(agent);
        if (!supports(a)) {
            return "Error: وكيل CLI غير معروف: " + agent
                    + " — المتاح: claude, codex, opencode, grok, copilot, pi";
        }
        if (task == null || task.trim().isEmpty()) {
            return "Error: HeroesCliRunner يحتاج مهمة: {\"agent\": \"" + a + "\", \"task\": \"...\"}";
        }
        String sid = session == null || session.trim().isEmpty() ? "cli" : session.trim();

        // 1) verify; 2) install + verify again when needed; 3) run.
        String reason = verify(c, a);
        if (reason != null) {
            post(sid, "stage", "cli:" + a + " install");
            String installReason = install(c, a);
            if (installReason != null) {
                return UNAVAILABLE + "\n" + installReason
                        + "\nFALLBACK: استخدم مزوّدات HEROES المدمجة لتنفيذ المهمة.";
            }
        }

        StringBuilder log = new StringBuilder();
        LinuxSandbox.Output out = line -> {
            synchronized (log) { if (log.length() < 20_000) log.append(line).append('\n'); }
            post(sid, "cli_output", line);
        };
        post(sid, "stage", "cli:" + a + " start");
        String script = runScript(a);
        LinuxSandbox.Exec e = LinuxSandbox.runScript(c, script, task, null, RUN_TIMEOUT_MS, out, null);
        post(sid, "done", "cli:" + a + " exit=" + e.exitCode);
        if (e.setupError != null) {
            return UNAVAILABLE + "\n" + e.setupError
                    + "\nFALLBACK: استخدم مزوّدات HEROES المدمجة لتنفيذ المهمة.";
        }
        String head = "[HEROES · HeroesCliRunner · " + a + " · exit " + e.exitCode + " · "
                + (e.elapsedMs / 1000L) + "s]\n";
        return head + BuddyUntrusted.fenced("CLI:" + a.toUpperCase(Locale.US),
                e.output == null ? "" : e.output.trim());
    }

    /** Headless dispatch — the agent is already verified before this script runs. */
    private static String runScript(String agent) {
        StringBuilder b = new StringBuilder();
        b.append("HEROES_TASK=$(cat);\n");
        b.append("if ! command -v ").append(agent).append(" >/dev/null 2>&1; then\n");
        b.append("  echo \"").append(UNAVAILABLE).append(" (agent not found after verify)\";\n");
        b.append("  exit 127;\n");
        b.append("fi;\n");
        b.append("case \"").append(agent).append("\" in\n");
        for (String a : AGENTS) {
            b.append("  ").append(a).append(") ").append(commandFor(a))
                    .append(" \"$HEROES_TASK\" ;;\n");
        }
        b.append("  *) echo \"").append(UNAVAILABLE).append(" (no runner)\"; exit 3 ;;\n");
        b.append("esac\n");
        b.append("exit $?\n");
        return b.toString();
    }

    private static void post(String sid, String type, String msg) {
        try {
            AgentEventBus.post(sid, type, msg);
        } catch (Throwable ignored) {
            // The event bus must never take the runner down.
        }
    }

    private static String normalize(String agent) {
        return agent == null ? "" : agent.trim().toLowerCase(Locale.US);
    }

    private static String tail(String s) {
        if (s == null) return "";
        s = s.trim();
        return s.length() <= 1200 ? s : "…" + s.substring(s.length() - 1200);
    }
}
