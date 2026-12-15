package com.heroes.gpt;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v28 — conversation memory for the model.
 *
 * The old context builder walked the chat from the first message and stopped at 12,000
 * characters, so in a long chat the model saw the beginning and lost the newest turns. This
 * builder keeps three things inside a fixed budget:
 * <ol>
 *   <li>a digest with one line for every earlier turn, oldest first, so no turn disappears;</li>
 *   <li>the list of project files written so far (newest version of each);</li>
 *   <li>the most recent turns word for word.</li>
 * </ol>
 * Pure Java (no Android) so it is covered by JVM tests.
 */
public final class ChatMemory {

    /** Default size of the whole context in characters. */
    public static final int DEFAULT_BUDGET = 20000;

    private static final String PLACEHOLDER_PREFIX = "⚡ HEROESGPT • ";
    private static final Pattern FENCE = Pattern.compile("(?s)```([^\\n`]*)\\n(.*?)(?:```|\\z)");
    private static final Pattern FILE_NAME = Pattern.compile(
            "([A-Za-z0-9_][A-Za-z0-9_./\\-]{0,80}\\.(?:html?|css|js|jsx|ts|tsx|java|kt|kts|xml|json|py|sh|md|gradle|"
                    + "yml|yaml|dart|swift|php|go|rs|c|cpp|h|sql|txt|vue|svelte|toml|properties))\\b");

    private ChatMemory() { }

    /** Capture message values on the owning thread before a background request starts. */
    public static List<String[]> snapshot(List<String[]> messages) {
        List<String[]> copy = new ArrayList<>();
        if (messages != null) {
            for (String[] row : messages) copy.add(row == null ? null : row.clone());
        }
        return copy;
    }

    /** One turn after cleaning. */
    private static final class Turn {
        final boolean user;
        final String text;
        Turn(boolean user, String text) { this.user = user; this.text = text; }
    }

    /**
     * Builds the context text sent to the model.
     *
     * @param messages rows of {role, text[, meta]}; role "user" or anything else for the assistant
     * @param latest   the message being answered now
     * @param budget   upper bound for the history part, in characters
     */
    public static String build(List<String[]> messages, String latest, int budget) {
        if (budget < 2000) budget = 2000;
        String now = latest == null ? "" : latest;
        List<Turn> turns = collect(messages, now);

        StringBuilder sb = new StringBuilder();
        if (!turns.isEmpty()) {
            // Newest turns first claim their space, word for word.
            int recentBudget = (int) (budget * 0.68f);
            int used = 0;
            int firstRecent = turns.size();
            List<String> recent = new ArrayList<>();
            for (int i = turns.size() - 1; i >= 0; i--) {
                Turn t = turns.get(i);
                String piece = label(t) + clip(t.text, t.user ? 5000 : 6000) + "\n\n";
                boolean mustKeep = turns.size() - i <= 2;
                if (!mustKeep && used + piece.length() > recentBudget) break;
                if (mustKeep && used + piece.length() > recentBudget) {
                    int room = Math.max(600, recentBudget - used - 40);
                    piece = label(t) + clip(t.text, room) + "\n\n";
                }
                recent.add(0, piece);
                used += piece.length();
                firstRecent = i;
            }

            String files = projectFiles(turns);
            int digestBudget = Math.max(400, budget - used - files.length());
            String digest = digest(turns, firstRecent, digestBudget);

            if (!digest.isEmpty()) {
                sb.append("ذاكرة المحادثة كاملة من أولها (سطر لكل رسالة سابقة، الأقدم أولًا):\n")
                        .append(digest).append('\n');
            }
            if (!files.isEmpty()) sb.append(files).append('\n');
            sb.append(digest.isEmpty() ? "المحادثة حتى الآن:\n\n" : "آخر الرسائل بنصها الكامل:\n\n");
            for (String piece : recent) sb.append(piece);
        } else {
            sb.append("المحادثة حتى الآن:\n\n");
        }
        sb.append("المستخدم: ").append(now)
                .append("\n\nردّ على آخر رسالة للمستخدم ردًّا مباشرًا كـ HEROESGPT،")
                .append(" مع الالتزام بكل ما اتُّفق عليه في المحادثة من بدايتها.");
        return sb.toString();
    }

    private static List<Turn> collect(List<String[]> messages, String latest) {
        List<Turn> out = new ArrayList<>();
        if (messages == null) return out;
        int end = messages.size();
        // The row being answered is already in the list, usually followed by the assistant's
        // "Thinking…" placeholder. Drop both so the latest message is not sent twice.
        while (end > 0) {
            String[] last = messages.get(end - 1);
            if (last == null || last.length < 2 || last[1] == null) { end--; continue; }
            if ("user".equals(last[0])) break;
            String t = last[1].trim();
            if (t.isEmpty() || t.startsWith(PLACEHOLDER_PREFIX) || "Thinking…".equals(t)) { end--; continue; }
            break;
        }
        if (end > 0) {
            String[] last = messages.get(end - 1);
            if ("user".equals(last[0]) && !last[1].isEmpty()
                    && (latest.equals(last[1]) || latest.startsWith(last[1]))) {
                end--;
            } else {
                end = messages.size();
            }
        }
        for (int i = 0; i < end; i++) {
            String[] m = messages.get(i);
            if (m == null || m.length < 2 || m[1] == null) continue;
            boolean user = "user".equals(m[0]);
            String text = m[1];
            if (!user && (text.startsWith(PLACEHOLDER_PREFIX) || "Thinking…".equals(text.trim()))) continue;
            if (text.trim().isEmpty()) continue;
            out.add(new Turn(user, text));
        }
        return out;
    }

    private static String label(Turn t) {
        return t.user ? "المستخدم: " : "HEROESGPT: ";
    }

    /** Keeps the head and the tail of a long text; the middle is replaced by a marker. */
    static String clip(String text, int max) {
        if (text == null) return "";
        if (max < 40) max = 40;
        if (text.length() <= max) return text;
        int head = (int) (max * 0.72f);
        int tail = max - head - 12;
        if (tail < 0) tail = 0;
        return text.substring(0, head) + "\n…[مختصر]…\n" + text.substring(text.length() - tail);
    }

    /** One line per turn before {@code end}; shrinks the per-line size until the budget fits. */
    static String digest(List<Turn> turns, int end, int budget) {
        if (end <= 0) return "";
        int userCap = 260;
        int aiCap = 150;
        String out = "";
        for (int pass = 0; pass < 6; pass++) {
            out = digestWith(turns, end, userCap, aiCap);
            if (out.length() <= budget) return out;
            userCap = Math.max(36, (int) (userCap * 0.6f));
            aiCap = Math.max(0, (int) (aiCap * 0.5f) - 4);
        }
        if (out.length() <= budget) return out;
        // Still too long (a very long chat): keep the opening requirements and the newest lines,
        // and say how many lines in the middle were folded.
        String[] lines = out.split("\n");
        StringBuilder head = new StringBuilder();
        int keepHead = Math.min(4, lines.length);
        for (int i = 0; i < keepHead; i++) head.append(lines[i]).append('\n');
        StringBuilder tail = new StringBuilder();
        int i = lines.length - 1;
        int room = budget - head.length() - 60;
        while (i >= keepHead && tail.length() + lines[i].length() + 1 <= room) {
            tail.insert(0, lines[i] + "\n");
            i--;
        }
        int folded = i - keepHead + 1;
        if (folded > 0) head.append("… (").append(folded).append(" رسالة أقدم مطوية) …\n");
        return head.append(tail).toString();
    }

    private static String digestWith(List<Turn> turns, int end, int userCap, int aiCap) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < end; i++) {
            Turn t = turns.get(i);
            if (t.user) {
                sb.append(i + 1).append(". المستخدم: ").append(oneLine(t.text, userCap)).append('\n');
            } else {
                List<String> files = fileNames(t.text);
                String prose = aiCap > 0 ? oneLine(stripCode(t.text), aiCap) : "";
                if (prose.isEmpty() && files.isEmpty()) continue;
                sb.append(i + 1).append(". HEROESGPT: ").append(prose);
                if (!files.isEmpty()) {
                    sb.append(prose.isEmpty() ? "" : " ").append("[ملفات: ");
                    for (int f = 0; f < files.size() && f < 8; f++) {
                        if (f > 0) sb.append(", ");
                        sb.append(files.get(f));
                    }
                    if (files.size() > 8) sb.append(", +").append(files.size() - 8);
                    sb.append(']');
                }
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    static String oneLine(String text, int max) {
        if (text == null || max <= 0) return "";
        String flat = text.replaceAll("\\s+", " ").trim();
        if (flat.length() <= max) return flat;
        return flat.substring(0, max).trim() + "…";
    }

    static String stripCode(String text) {
        if (text == null) return "";
        String t = text.indexOf("```") >= 0 ? FENCE.matcher(text).replaceAll(" ") : text;
        return PlanParser.strip(t, true);
    }

    /** File names an assistant message wrote, in order of first appearance. */
    static List<String> fileNames(String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.indexOf("```") < 0) return out;
        Matcher m = FENCE.matcher(text);
        int prevEnd = 0;
        while (m.find()) {
            String name = null;
            Matcher inInfo = FILE_NAME.matcher(m.group(1));
            if (inInfo.find()) name = inInfo.group(1);
            if (name == null) {
                // Look at the two lines just before the fence.
                String before = text.substring(prevEnd, m.start());
                int cut = before.lastIndexOf('\n', Math.max(0, before.length() - 2));
                int cut2 = cut > 0 ? before.lastIndexOf('\n', cut - 1) : -1;
                String near = before.substring(Math.max(0, cut2 + 1));
                Matcher inNear = FILE_NAME.matcher(near);
                while (inNear.find()) name = inNear.group(1);
            }
            if (name != null && !out.contains(name)) out.add(name);
            prevEnd = m.end();
        }
        return out;
    }

    /** "Project files so far" with the line count of the newest version of each file. */
    static String projectFiles(List<Turn> turns) {
        Map<String, Integer> files = new LinkedHashMap<>();
        for (Turn t : turns) {
            if (t.user || t.text.indexOf("```") < 0) continue;
            Matcher m = FENCE.matcher(t.text);
            int prevEnd = 0;
            while (m.find()) {
                String name = null;
                Matcher inInfo = FILE_NAME.matcher(m.group(1));
                if (inInfo.find()) name = inInfo.group(1);
                if (name == null) {
                    String before = t.text.substring(prevEnd, m.start());
                    int cut = before.lastIndexOf('\n', Math.max(0, before.length() - 2));
                    int cut2 = cut > 0 ? before.lastIndexOf('\n', cut - 1) : -1;
                    Matcher inNear = FILE_NAME.matcher(before.substring(Math.max(0, cut2 + 1)));
                    while (inNear.find()) name = inNear.group(1);
                }
                if (name != null) {
                    int lines = 1;
                    String body = m.group(2);
                    for (int i = 0; i < body.length(); i++) if (body.charAt(i) == '\n') lines++;
                    files.remove(name);
                    files.put(name, lines);
                }
                prevEnd = m.end();
            }
        }
        if (files.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("ملفات المشروع المكتوبة حتى الآن (أحدث نسخة): ");
        int n = 0;
        for (Map.Entry<String, Integer> e : files.entrySet()) {
            if (n > 0) sb.append("، ");
            if (n >= 40) { sb.append("+").append(files.size() - n); break; }
            sb.append(e.getKey()).append(" (").append(e.getValue()).append(" سطر)");
            n++;
        }
        return sb.append('\n').toString();
    }
}
