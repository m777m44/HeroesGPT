package com.heroes.gpt;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v28 — interactive Plan widget model.
 *
 * The assistant announces a plan as
 * <pre>
 * [PLAN]
 * 1. first step
 * 2. second step
 * [/PLAN]
 * </pre>
 * then writes {@code [STEP n]} on its own line before the work of each step and {@code [DONE]}
 * at the end. This class turns such a reply into a list of steps with a state each, and into the
 * visible text without the protocol lines. Pure Java (no Android) so it is covered by JVM tests.
 */
public final class PlanParser {

    public static final int TODO = 0;
    public static final int ACTIVE = 1;
    public static final int DONE = 2;

    /** One line of the plan. */
    public static final class Step {
        public final String title;
        public int state;
        Step(String title, int state) { this.title = title; this.state = state; }
    }

    /** A parsed plan plus the reply text with the protocol removed. */
    public static final class Plan {
        public final List<Step> steps = new ArrayList<>();
        /** Reply text without the plan block and without step markers. */
        public String body = "";
        /** Current activity reported by the running agent, not a completion estimate. */
        public String activeDetail = "";

        public int total() { return steps.size(); }

        public int completed() {
            int n = 0;
            for (Step s : steps) if (s.state == DONE) n++;
            return n;
        }

        /** Percentage of steps explicitly marked done, not an estimate of elapsed work. */
        public int completedPercent() {
            return steps.isEmpty() ? 0 : (int) ((long) completed() * 100 / steps.size());
        }

        public boolean isComplete() { return !steps.isEmpty() && completed() == steps.size(); }

        /** Index of the step being worked on, or -1. */
        public int activeIndex() {
            for (int i = 0; i < steps.size(); i++) if (steps.get(i).state == ACTIVE) return i;
            return -1;
        }

        /** Serialises the plan with explicit check boxes, so the state survives a reload. */
        public String toBlock() {
            StringBuilder sb = new StringBuilder("[PLAN]\n");
            for (int i = 0; i < steps.size(); i++) {
                Step s = steps.get(i);
                sb.append(i + 1).append(". ")
                        .append(s.state == DONE ? "[x] " : s.state == ACTIVE ? "[~] " : "[ ] ")
                        .append(s.title).append('\n');
            }
            return sb.append("[/PLAN]\n").toString();
        }
    }

    private static final Pattern OPEN = Pattern.compile(
            "(?im)^[ \\t]*(?:\\[PLAN\\]|```plan)[ \\t]*$");
    private static final Pattern CLOSE_TAG = Pattern.compile(
            "(?im)^[ \\t]*\\[/PLAN\\][ \\t]*$");
    private static final Pattern CLOSE_FENCE = Pattern.compile(
            "(?m)^[ \\t]*```[ \\t]*$");
    private static final Pattern ITEM = Pattern.compile(
            "^[ \\t]*(?:\\d{1,2}[.)\\-:]|[-*•])[ \\t]+(?:\\[([ xX~✓✔])\\][ \\t]*)?(.+?)[ \\t]*$");
    private static final Pattern STEP_MARK = Pattern.compile(
            "(?im)^[ \\t]*\\[STEP[ \\t]*(\\d{1,2})\\][ \\t]*\\r?\\n?");
    private static final Pattern DONE_MARK = Pattern.compile(
            "(?im)^[ \\t]*\\[DONE\\][ \\t]*\\r?\\n?");
    private static final int MAX_STEPS = 24;

    private PlanParser() { }

    /** True when the text carries a plan block; cheap enough to call per row. */
    public static boolean hasPlan(String text) {
        if (text == null || text.length() < 8) return false;
        return text.indexOf("[PLAN]") >= 0 || text.indexOf("[plan]") >= 0
                || text.indexOf("```plan") >= 0 || text.indexOf("[Plan]") >= 0;
    }

    /**
     * Parses a reply.
     *
     * @param text     raw reply text
     * @param finished true when the reply is complete (not streaming, not cancelled)
     * @return the plan, or null when the text has no usable plan block
     */
    public static Plan parse(String text, boolean finished) {
        if (!hasPlan(text)) return null;
        Matcher open = OPEN.matcher(text);
        if (!open.find()) return null;
        int blockStart = open.start();
        int contentStart = open.end();
        boolean fence = open.group().trim().startsWith("```");
        Matcher close = (fence ? CLOSE_FENCE : CLOSE_TAG).matcher(text);
        int contentEnd;
        int blockEnd;
        boolean closed = close.find(contentStart);
        if (closed) {
            contentEnd = close.start();
            blockEnd = close.end();
        } else {
            // Still streaming the plan itself: every list line so far belongs to it.
            contentEnd = text.length();
            blockEnd = text.length();
        }

        Plan plan = new Plan();
        boolean explicit = false;
        String[] lines = text.substring(contentStart, contentEnd).split("\\r?\\n");
        for (String line : lines) {
            if (line.trim().isEmpty()) continue;
            Matcher m = ITEM.matcher(line);
            if (!m.matches()) {
                if (!closed && !plan.steps.isEmpty()) {
                    // An unclosed block ends at the first non-list line.
                    int at = text.indexOf(line, contentStart);
                    if (at >= 0) { contentEnd = at; blockEnd = at; }
                    break;
                }
                continue;
            }
            String title = m.group(2).trim();
            if (title.isEmpty()) continue;
            int state = TODO;
            String box = m.group(1);
            if (box != null) {
                explicit = true;
                if ("~".equals(box)) state = ACTIVE;
                else if (!" ".equals(box)) state = DONE;
            }
            plan.steps.add(new Step(title, state));
            if (plan.steps.size() >= MAX_STEPS) break;
        }
        if (plan.steps.isEmpty()) return null;

        String rest = text.substring(0, blockStart) + text.substring(Math.min(blockEnd, text.length()));

        if (!explicit) {
            int current = 0;
            Matcher sm = STEP_MARK.matcher(rest);
            while (sm.find()) {
                try {
                    int n = Integer.parseInt(sm.group(1));
                    if (n > current && n <= plan.steps.size()) current = n;
                } catch (NumberFormatException ignored) { }
            }
            boolean doneMark = DONE_MARK.matcher(rest).find();
            int n = plan.steps.size();
            // Finishing a reply alone does not prove its plan was executed. Only the
            // explicit marker completes the active and remaining stages.
            boolean all = doneMark;
            for (int i = 0; i < n; i++) {
                Step s = plan.steps.get(i);
                if (all || i + 1 < current) s.state = DONE;
                else if (i + 1 == current) s.state = finished ? TODO : ACTIVE;
                else s.state = TODO;
            }
            // Nothing has been marked yet while the reply streams: the first step is in progress.
            if (!all && current == 0 && !finished && closed) plan.steps.get(0).state = ACTIVE;
        }

        rest = STEP_MARK.matcher(rest).replaceAll("");
        rest = DONE_MARK.matcher(rest).replaceAll("");
        plan.body = rest.replaceAll("\\n{3,}", "\n\n").trim();
        return plan;
    }

    /** Reply text without the plan protocol; the input itself when it has no plan. */
    public static String strip(String text, boolean finished) {
        Plan p = parse(text, finished);
        if (p != null) return p.body;
        if (text == null) return "";
        if (text.indexOf("[STEP") < 0 && text.indexOf("[DONE]") < 0) return text;
        String out = STEP_MARK.matcher(text).replaceAll("");
        return DONE_MARK.matcher(out).replaceAll("");
    }

    /** Builds a plan from fixed stage titles: steps before {@code active} are done. */
    public static Plan fromStages(String[] titles, int active, boolean allDone) {
        Plan p = new Plan();
        if (titles == null) return p;
        for (int i = 0; i < titles.length; i++) {
            int st = allDone || i < active ? DONE : (i == active ? ACTIVE : TODO);
            p.steps.add(new Step(titles[i], st));
        }
        return p;
    }

    /** Stage titles of the autonomous app build pipeline, in order. */
    public static String[] buildStages(boolean arabic) {
        return arabic
                ? new String[]{
                "تحليل الطلب واختيار التقنيات",
                "كتابة ملفات المشروع كاملة",
                "تحسين الواجهة والأكواد",
                "تشغيل التطبيق وفحصه",
                "إصلاح الأخطاء تلقائيًا",
                "التقييم والترقية حتى 100/100"}
                : new String[]{
                "Analyse the request and pick the stack",
                "Write the complete project files",
                "Polish the UI and the code",
                "Run and verify the app",
                "Fix the errors automatically",
                "Grade and upgrade to 100/100"};
    }

    /**
     * Maps a stage title of the build pipeline to its plan step.
     *
     * @return 0-based step index, or -1 when the title is not a known stage
     */
    public static int buildStageIndex(String stageTitle) {
        if (stageTitle == null) return -1;
        String s = stageTitle.toLowerCase(Locale.ROOT);
        if (s.contains("المعماري") || s.contains("architect")) return 0;
        if (s.contains("وكيل البناء") || s.contains("build agent")) return 1;
        if (s.contains("التطوير والتحسين") || s.contains("polish")) return 2;
        if (s.contains("تشغيل وفحص") || s.contains("إعادة تشغيل") || s.contains("verify")) return 3;
        if (s.contains("إصلاح تلقائي") || s.contains("auto-fix")) return 4;
        if (s.contains("100/100") || s.contains("تعزيز البنية")) return 5;
        return -1;
    }

    /** The instruction appended to the system prompt so replies carry a plan. */
    public static String protocolPrompt() {
        return "PLAN PROTOCOL: when the request needs several steps (building or changing an app, "
                + "a multi-file task, research, a long fix), begin the reply with\n"
                + "[PLAN]\n1. <short step>\n2. <short step>\n[/PLAN]\n"
                + "using 3 to 8 short steps in the user's language. Then do the steps in order; "
                + "write the line [STEP n] alone before the work of step n, finish every step, "
                + "and end with the line [DONE]. For a simple question or a short answer do not "
                + "write a plan at all.";
    }
}
