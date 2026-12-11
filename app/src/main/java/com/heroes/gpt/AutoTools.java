package com.heroes.gpt;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v28 — the tools that left the menus (Linux / MCP / Sketchware centre, cloud CLI agents, Mahdi
 * editor, app emulator) are opened from the chat instead:
 * <ul>
 *   <li>the user asks for one in plain words ("open the editor", "شغّل المحاكي");</li>
 *   <li>or the assistant writes a {@code [[tool:name]]} line in its reply.</li>
 * </ul>
 * Pure Java (no Android) so it is covered by JVM tests.
 */
public final class AutoTools {

    public static final String EDITOR = "editor";
    public static final String EMULATOR = "emulator";
    public static final String LINUX = "linux";
    public static final String CONTROL = "control";
    public static final String FILES = "files";
    public static final String APK = "apk";
    public static final String GITHUB = "github";
    /** Prefix of a cloud CLI agent, e.g. {@code cli:aider}. */
    public static final String CLI_PREFIX = "cli:";

    private static final Pattern DIRECTIVE = Pattern.compile(
            "(?m)^[ \\t]*\\[\\[tool:([a-z0-9:_\\-]{2,40})\\]\\][ \\t]*\\r?\\n?");
    private static final Pattern DIRECTIVE_ANY = Pattern.compile("\\[\\[tool:([a-z0-9:_\\-]{2,40})\\]\\]");

    private static final String[] OPEN_WORDS = {
            "open", "launch", "show", "start", "run", "use",
            "افتح", "إفتح", "شغل", "شغّل", "اعرض", "أعرض", "استخدم", "إستخدم", "ابدأ", "اظهر", "أظهر"
    };

    private static final String[] CLI_ENGINES = {
            "opencode", "aider", "openhands", "qwen", "cline", "goose", "crush"
    };

    private AutoTools() { }

    /**
     * A short, explicit request to open a hidden tool.
     *
     * @return the tool name, or null when the message is an ordinary request for the assistant
     */
    public static String fromUserPrompt(String prompt) {
        if (prompt == null) return null;
        String p = prompt.trim().toLowerCase(Locale.ROOT);
        if (p.isEmpty() || p.length() > 90 || p.indexOf('\n') >= 0) return null;
        boolean asksToOpen = false;
        for (String w : OPEN_WORDS) {
            if (p.startsWith(w + " ") || p.contains(" " + w + " ")) { asksToOpen = true; break; }
        }
        if (!asksToOpen) return null;

        if (has(p, "mahdi", "مهدي", "code editor", "the editor", "محرر", "المحرر")) return EDITOR;
        if (has(p, "emulator", "محاكي", "المحاكي")) return EMULATOR;
        if (has(p, "sketchware", "سكتشوير", ".swb", "mcp")) return CONTROL;
        if (has(p, "linux", "لينكس", "terminal", "طرفية", "الطرفية")) return LINUX;
        if (has(p, "claude code", "كلود كود")) return CLI_PREFIX + "mh-claude-code";
        if (has(p, "antigravity")) return CLI_PREFIX + "mh-antigravity";
        for (String e : CLI_ENGINES) if (p.contains(e)) return CLI_PREFIX + e;
        if (has(p, "codex", "kilo", "cloud agent", "cli agent", "وكلاء cli", "الوكلاء السحابي", "وكيل سحابي")) {
            return CLI_PREFIX + "kilo";
        }
        if (has(p, "project files", "file tree", "ملفات المشروع", "شجرة الملفات")) return FILES;
        if (has(p, "plugins", "github", "الإضافات", "الاضافات", "غيت هاب", "جيت هاب")) return GITHUB;
        return null;
    }

    private static boolean has(String hay, String... needles) {
        for (String n : needles) if (hay.contains(n)) return true;
        return false;
    }

    /** Tool names the assistant asked for, in order, without repeats. */
    public static List<String> directives(String reply) {
        List<String> out = new ArrayList<>();
        if (reply == null || reply.indexOf("[[tool:") < 0) return out;
        Matcher m = DIRECTIVE_ANY.matcher(reply);
        while (m.find()) {
            String name = m.group(1);
            if (isKnown(name) && !out.contains(name)) out.add(name);
        }
        return out;
    }

    /** The reply without {@code [[tool:...]]} lines. */
    public static String strip(String reply) {
        if (reply == null) return "";
        if (reply.indexOf("[[tool:") < 0) return reply;
        String out = DIRECTIVE.matcher(reply).replaceAll("");
        return DIRECTIVE_ANY.matcher(out).replaceAll("");
    }

    /** The instruction appended to the system prompt so the assistant can open a hidden tool. */
    public static String protocolPrompt() {
        return "TOOLS YOU CAN OPEN: when the user's task clearly needs one of the app's tools, add one "
                + "line on its own at the end of the reply: [[tool:NAME]] with NAME one of editor (code "
                + "editor), emulator (app emulator), linux (Linux, MCP and Sketchware centre), files "
                + "(project files), apk (APK builder), github (plugins and repositories), cli:opencode, "
                + "cli:aider, cli:openhands (cloud coding agents). Use at most one, and none for ordinary "
                + "answers.";
    }

    public static boolean isKnown(String tool) {
        if (tool == null) return false;
        if (tool.startsWith(CLI_PREFIX)) return tool.length() > CLI_PREFIX.length();
        switch (tool) {
            case EDITOR: case EMULATOR: case LINUX: case CONTROL: case FILES: case APK: case GITHUB:
                return true;
            default:
                return false;
        }
    }

    /** Short label shown in the chat when a hidden tool opens. */
    public static String label(String tool, boolean arabic) {
        if (tool == null) return "";
        if (tool.startsWith(CLI_PREFIX)) {
            return (arabic ? "وكيل CLI السحابي: " : "Cloud CLI agent: ") + tool.substring(CLI_PREFIX.length());
        }
        switch (tool) {
            case EDITOR: return arabic ? "محرر الأكواد" : "Code editor";
            case EMULATOR: return arabic ? "محاكي التطبيقات" : "App emulator";
            case LINUX: return arabic ? "بيئة لينكس" : "Linux environment";
            case CONTROL: return arabic ? "مركز لينكس و MCP و Sketchware" : "Linux, MCP and Sketchware centre";
            case FILES: return arabic ? "ملفات المشروع" : "Project files";
            case APK: return arabic ? "بناء APK" : "APK builder";
            case GITHUB: return arabic ? "الإضافات و GitHub" : "Plugins and GitHub";
            default: return tool;
        }
    }
}
