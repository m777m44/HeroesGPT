package com.heroes.gpt;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v30 — rules behind the agent's hidden tools. Pure Java, covered by JVM tests.
 *
 * <ul>
 *   <li>{@link #checkCautious}: the "cautious" command profile — a first-word allowlist that
 *       also refuses shell operators and interpreter code strings.</li>
 *   <li>{@link #parseCalls}: tool calls written by a model, either {@code <tool>{…}</tool>} or a
 *       fenced {@code arena-tool} block with a {@code calls} array, or one JSON call per line.</li>
 *   <li>{@link Custom}: tools the agent defines itself as named wrappers over built-in tools.</li>
 *   <li>{@link #fold}: finished steps folded into one line.</li>
 * </ul>
 *
 * The command profile and the fenced call format follow ideas from the MIT-licensed
 * arena-agent project; the step folding follows an idea from DSH. See THIRD_PARTY_NOTICES.md.
 */
public final class AgentBridge {

    private AgentBridge() { }

    // ------------------------------------------------------------------ command profile

    /** Commands the cautious profile runs without asking: they read, list or compute. */
    private static final Set<String> SAFE_COMMANDS = new HashSet<>(Arrays.asList(
            "ls", "pwd", "cat", "head", "tail", "wc", "echo", "date", "whoami", "id", "uname", "df", "du",
            "stat", "file", "find", "grep", "sort", "cut", "tr", "basename", "dirname", "realpath",
            "env", "printenv", "which", "getprop", "md5sum", "sha1sum", "sha256sum", "diff", "cmp", "true",
            "ps", "uptime", "free", "nproc", "arch", "hostname", "tree", "ping", "nslookup"));

    /**
     * Flags that turn a harmless program into a code runner or a writer. Shells and interpreters
     * are not on the list of commands at all, so {@code -c} and {@code -e} need no entry here.
     */
    private static final Set<String> CODE_FLAGS = new HashSet<>(Arrays.asList(
            "-exec", "-execdir", "-delete", "-ok", "-okdir", "-o", "-fprint", "-fprint0", "-fprintf", "-fls",
            "--eval", "--command"));

    private static final String[] PRIVATE_PATHS = {
            ".ssh", ".aws", ".gnupg", ".netrc", ".git-credentials", "shared_prefs", "id_rsa", "id_ed25519",
            "credentials", "keystore", ".jks", "token.txt", "/data/data/", "/data/user/"};

    /**
     * Decides whether a command may run under the cautious profile.
     *
     * @return null when it may run without asking; otherwise the reason it needs the user's approval
     */
    public static String checkCautious(String command) {
        String cmd = command == null ? "" : command.trim();
        if (cmd.isEmpty()) return "empty command";
        if (cmd.length() > 600) return "command longer than 600 characters";
        for (int i = 0; i < cmd.length(); i++) {
            char ch = cmd.charAt(i);
            if (ch == ';' || ch == '|' || ch == '&' || ch == '>' || ch == '<' || ch == '`' || ch == '$'
                    || ch == '(' || ch == ')' || ch == '{' || ch == '}' || ch == '\n' || ch == '\r'
                    || ch == '\\' || ch == '!' || ch == '~') {
                return "shell operator '" + (ch == '\n' || ch == '\r' ? "newline" : String.valueOf(ch)) + "'";
            }
        }
        String[] parts = cmd.split("\\s+");
        String first = parts[0];
        if (first.indexOf('/') >= 0) return "program given by path";
        if (first.indexOf('=') >= 0) return "environment assignment";
        if (!SAFE_COMMANDS.contains(first.toLowerCase(Locale.ROOT))) return "'" + first + "' is not on the read-only list";
        String lower = cmd.toLowerCase(Locale.ROOT);
        for (String p : PRIVATE_PATHS) {
            if (lower.contains(p.toLowerCase(Locale.ROOT))) return "touches a private path (" + p + ")";
        }
        for (int i = 1; i < parts.length; i++) {
            String a = parts[i].toLowerCase(Locale.ROOT);
            if (CODE_FLAGS.contains(a) || a.startsWith("--output") || a.startsWith("--files0-from")) {
                return "flag " + parts[i] + " runs code or changes files";
            }
            if (a.contains("..")) return "path leaves the working folder";
        }
        if (("env".equals(first) || "printenv".equals(first)) && parts.length > 1) return "env with arguments";
        if ("ping".equals(first) && !lower.contains(" -c")) return "ping without a count";
        return null;
    }

    // ------------------------------------------------------------------ tool calls

    /** One call a model asked for. */
    public static final class Call {
        public final String id;
        public final String tool;
        /** The arguments as JSON object text. */
        public final String arguments;

        Call(String id, String tool, String arguments) {
            this.id = id;
            this.tool = tool;
            this.arguments = arguments;
        }
    }

    public static final int MAX_CALLS = 8;

    private static final Pattern XML_TOOL = Pattern.compile("(?is)<tool>\\s*(\\{.*?\\})\\s*</tool>");
    private static final Pattern FENCED = Pattern.compile("(?is)```\\s*(?:arena-tool|heroes-tool|tool_call|tool)\\s*\\n(.*?)```");

    /** True when the reply contains a tool call in any accepted form. */
    public static boolean hasCalls(String reply) {
        return !parseCalls(reply).isEmpty();
    }

    /** The calls in a reply, in order; malformed blocks are skipped. */
    public static List<Call> parseCalls(String reply) {
        List<Call> out = new ArrayList<>();
        if (reply == null || reply.isEmpty()) return out;
        Matcher m = XML_TOOL.matcher(reply);
        while (m.find() && out.size() < MAX_CALLS) addCall(out, m.group(1));
        m = FENCED.matcher(reply);
        while (m.find() && out.size() < MAX_CALLS) {
            String body = m.group(1).trim();
            if (!addBlock(out, body)) {
                for (String line : body.split("\n")) {
                    line = line.trim();
                    if (line.startsWith("{") && out.size() < MAX_CALLS) addCall(out, line);
                }
            }
        }
        return out;
    }

    /** The reply without the call blocks, for showing to the user. */
    public static String stripCalls(String reply) {
        if (reply == null) return "";
        String t = XML_TOOL.matcher(reply).replaceAll("");
        return FENCED.matcher(t).replaceAll("").replaceAll("\\n{3,}", "\n\n").trim();
    }

    /** {@code {"bridge":…,"calls":[…]}} — false when the text is not that shape. */
    private static boolean addBlock(List<Call> out, String json) {
        try {
            Object root = MiniJson.parse(json);
            if (root instanceof List) {
                for (Object c : (List<?>) root) if (out.size() < MAX_CALLS) addCallObject(out, MiniJson.asObject(c));
                return true;
            }
            Map<String, Object> o = MiniJson.asObject(root);
            if (o == null) return false;
            List<Object> calls = MiniJson.arr(o, "calls");
            if (calls == null) {
                addCallObject(out, o);
                return true;
            }
            for (Object c : calls) if (out.size() < MAX_CALLS) addCallObject(out, MiniJson.asObject(c));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void addCall(List<Call> out, String json) {
        try {
            addCallObject(out, MiniJson.parseObject(json));
        } catch (RuntimeException ignored) { }
    }

    private static void addCallObject(List<Call> out, Map<String, Object> o) {
        if (o == null) return;
        String tool = MiniJson.str(o, "tool", MiniJson.str(o, "name", ""));
        if (tool.isEmpty()) return;
        Map<String, Object> args = MiniJson.obj(o, "arguments");
        if (args == null) args = MiniJson.obj(o, "args");
        if (args == null) args = MiniJson.obj(o, "parameters");
        if (args == null) args = new LinkedHashMap<>();
        String id = MiniJson.str(o, "id", "call_" + (out.size() + 1));
        out.add(new Call(id, tool.trim(), MiniJson.write(args)));
    }

    /** The text a result is returned in, so the model can match it to its call. */
    public static String resultBlock(Call call, String result) {
        String r = result == null ? "" : result;
        if (r.length() > 12000) r = r.substring(0, 9000) + "\n…[" + (r.length() - 11000) + " characters cut]…\n" + r.substring(r.length() - 2000);
        return "[TOOL RESULT " + call.id + ": " + call.tool + "]\n" + r + "\n";
    }

    // ------------------------------------------------------------------ custom tools

    /**
     * Tools the agent defined for itself. A custom tool is only a name, a description and preset
     * arguments over one built-in tool: it can do nothing the wrapped tool cannot, and the wrapped
     * tool's own approval rules still apply when it runs.
     */
    public static final class Custom {

        public static final int MAX_TOOLS = 40;
        private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9_]{2,31}");

        /** name → {description, wraps, preset arguments as JSON object text}. */
        private final Map<String, String[]> tools = new LinkedHashMap<>();

        /** Loads the registry from its saved text; damaged text yields an empty registry. */
        public static Custom load(String saved) {
            Custom c = new Custom();
            if (saved == null || saved.trim().isEmpty()) return c;
            try {
                Object root = MiniJson.parse(saved);
                if (!(root instanceof List)) return c;
                for (Object item : (List<?>) root) {
                    Map<String, Object> o = MiniJson.asObject(item);
                    if (o == null) continue;
                    String name = MiniJson.str(o, "name");
                    Map<String, Object> preset = MiniJson.obj(o, "preset");
                    if (NAME.matcher(name).matches() && !MiniJson.str(o, "wraps").isEmpty()) {
                        c.tools.put(name, new String[]{MiniJson.str(o, "description"), MiniJson.str(o, "wraps"),
                                MiniJson.write(preset == null ? new LinkedHashMap<String, Object>() : preset)});
                    }
                }
            } catch (RuntimeException ignored) { }
            return c;
        }

        public String save() {
            List<Object> list = new ArrayList<>();
            for (Map.Entry<String, String[]> e : tools.entrySet()) {
                Map<String, Object> preset = MiniJson.parseObject(e.getValue()[2]);
                list.add(MiniJson.object("name", e.getKey(), "description", e.getValue()[0], "wraps", e.getValue()[1],
                        "preset", preset == null ? new LinkedHashMap<String, Object>() : preset));
            }
            return MiniJson.write(list);
        }

        /**
         * @param builtIn names of the built-in tools; a custom tool may wrap only one of these
         * @return null on success, otherwise why the tool was refused
         */
        public String create(String name, String description, String wraps, String presetJson, Set<String> builtIn) {
            String n = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
            String w = wraps == null ? "" : wraps.trim().toLowerCase(Locale.ROOT);
            if (!NAME.matcher(n).matches()) return "name must be 3-32 characters: a-z, 0-9, _ and start with a letter";
            if (builtIn.contains(n)) return "a built-in tool already has the name " + n;
            if (!builtIn.contains(w)) return "unknown tool to wrap: " + w;
            if (w.startsWith("custom_") || w.startsWith("mcp_")) return "a custom tool cannot wrap " + w;
            if (!tools.containsKey(n) && tools.size() >= MAX_TOOLS) return "limit of " + MAX_TOOLS + " custom tools reached";
            String preset = presetJson == null || presetJson.trim().isEmpty() ? "{}" : presetJson.trim();
            if (MiniJson.parseObject(preset) == null) return "preset arguments are not a JSON object";
            if (preset.length() > 4000) return "preset arguments are longer than 4000 characters";
            String d = description == null ? "" : description.trim();
            tools.put(n, new String[]{d.length() > 300 ? d.substring(0, 300) : d, w, preset});
            return null;
        }

        public boolean remove(String name) {
            return tools.remove(name == null ? "" : name.trim().toLowerCase(Locale.ROOT)) != null;
        }

        public boolean has(String name) {
            return tools.containsKey(name == null ? "" : name.trim().toLowerCase(Locale.ROOT));
        }

        public int size() { return tools.size(); }

        /** The built-in tool a custom tool runs. */
        public String wraps(String name) {
            String[] t = tools.get(name == null ? "" : name.trim().toLowerCase(Locale.ROOT));
            return t == null ? "" : t[1];
        }

        /** Preset arguments with the caller's arguments laid over them, as JSON object text. */
        public String arguments(String name, String callJson) {
            String[] t = tools.get(name == null ? "" : name.trim().toLowerCase(Locale.ROOT));
            Map<String, Object> merged = new LinkedHashMap<>();
            Map<String, Object> preset = t == null ? null : MiniJson.parseObject(t[2]);
            if (preset != null) merged.putAll(preset);
            Map<String, Object> given = callJson == null || callJson.trim().isEmpty() ? null : MiniJson.parseObject(callJson);
            if (given != null) merged.putAll(given);
            return MiniJson.write(merged);
        }

        /** One line per tool, for the model and for the user. */
        public String describe() {
            if (tools.isEmpty()) return "No custom tools yet.";
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String[]> e : tools.entrySet()) {
                sb.append("- ").append(e.getKey()).append(" → ").append(e.getValue()[1]).append(' ')
                        .append(e.getValue()[2]);
                if (!e.getValue()[0].isEmpty()) sb.append(" — ").append(e.getValue()[0]);
                sb.append('\n');
            }
            return sb.toString().trim();
        }
    }

    // ------------------------------------------------------------------ routing

    private static final Pattern DEPLOY_WORDS = Pattern.compile(
            "(?i)\\b(deploy|publish|go live|host (it|this|the)|ship it)\\b|انشر|نشر الموقع|ارفع الموقع|استضف|انشره|انشرها");
    private static final Pattern ACTION_WORDS = Pattern.compile(
            "(?i)\\b(create|make|add|list|show|get|fetch|read|update|delete|remove|run|send|post|query|insert|open|find|search|sync|upload|deploy|publish)\\b"
                    + "|أنشئ|انشئ|اصنع|أضف|اضف|اعرض|اجلب|اقرأ|اقرا|حدّث|حدث|احذف|نفّذ|نفذ|أرسل|ارسل|ابحث|ارفع|انشر|شغّل|شغل");
    private static final Pattern MEMORY_WORDS = Pattern.compile(
            "(?i)what do you (remember|know) about me|forget (that|what|everything)|show (my|your) memory"
                    + "|ماذا تتذكر|ماذا تعرف عني|انس[َى]? (أن|ان|ما|كل)|اعرض الذاكرة|امسح الذاكرة");

    /**
     * True when a chat message should be handled by the agent with tools: it asks to publish
     * and a deploy service is connected, it names a connected service together with an action,
     * or it asks about the long-term memory.
     *
     * @param connected ids and names of the connected services, lower case
     */
    public static boolean looksLikeServiceTask(String prompt, Set<String> connected, boolean deployTargetConnected) {
        if (prompt == null) return false;
        String p = prompt.trim();
        if (p.length() < 4 || p.length() > 6000) return false;
        if (MEMORY_WORDS.matcher(p).find()) return true;
        if (deployTargetConnected && DEPLOY_WORDS.matcher(p).find()) return true;
        if (connected == null || connected.isEmpty()) return false;
        String lower = p.toLowerCase(Locale.ROOT);
        for (String name : connected) {
            if (name == null || name.length() < 3) continue;
            int at = lower.indexOf(name.toLowerCase(Locale.ROOT));
            if (at < 0) continue;
            boolean startOk = at == 0 || !Character.isLetterOrDigit(lower.charAt(at - 1));
            int end = at + name.length();
            boolean endOk = end >= lower.length() || !Character.isLetterOrDigit(lower.charAt(end));
            if (startOk && endOk && ACTION_WORDS.matcher(p).find()) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ folded steps

    /**
     * Finished steps as one line: "✓ 7 steps · read_screen ×3 · tap ×2 · search_web". Steps
     * are the labels shown while the agent worked; the leading bullet and marks are ignored.
     */
    public static String fold(List<String> steps, boolean arabic) {
        if (steps == null || steps.isEmpty()) return "";
        Map<String, Integer> count = new LinkedHashMap<>();
        int failed = 0;
        for (String raw : steps) {
            String s = raw == null ? "" : raw.trim();
            if (s.contains("✕") || s.contains("✖")) failed++;
            s = s.replaceFirst("^[·•\\-\\s✓✕✖]+", "").trim();
            if (s.isEmpty()) continue;
            String key = s.length() > 28 ? s.substring(0, 27) + "…" : s;
            Integer c = count.get(key);
            count.put(key, c == null ? 1 : c + 1);
        }
        StringBuilder sb = new StringBuilder();
        sb.append(failed == 0 ? "✓ " : "◐ ").append(steps.size()).append(arabic ? " خطوة" : steps.size() == 1 ? " step" : " steps");
        if (failed > 0) sb.append(arabic ? " (" + failed + " لم تنجح)" : " (" + failed + " failed)");
        int shown = 0;
        for (Map.Entry<String, Integer> e : count.entrySet()) {
            if (shown++ >= 5) {
                sb.append(" · …");
                break;
            }
            sb.append(" · ").append(e.getKey());
            if (e.getValue() > 1) sb.append(" ×").append(e.getValue());
        }
        return sb.toString();
    }
}
