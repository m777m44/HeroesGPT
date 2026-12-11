package com.heroes.gpt;

import android.content.Context;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * v30 — the self-reflection loop that runs on a merged project before it is committed and
 * built: review ({@link ProjectLint}), repair what is mechanical, ask the model to repair the
 * rest, review again; at most {@link #MAX_ROUNDS} model calls. The build is never blocked by
 * this loop — whatever is still open is reported and the compiler has the last word.
 */
public final class ProjectReflect {

    private ProjectReflect() { }

    public static final int MAX_ROUNDS = 3;

    public interface Progress {
        void line(String text);
    }

    public static final class Outcome {
        /** Score of the last review, 0–100 (see {@link ProjectLint.Report#score}). */
        public int score = 100;
        /** Model calls made. */
        public int rounds;
        /** Problems repaired, mechanically or by the model. */
        public int repaired;
        /** Problems of the first review. */
        public int found;
        /** What is still open, one line each. */
        public final List<String> open = new ArrayList<>();

        public String text(boolean ar) {
            StringBuilder sb = new StringBuilder();
            if (found == 0) {
                sb.append(ar ? "🔎 المراجعة الذاتية: لم يُعثر على مشاكل" : "🔎 Self-review: no problems found");
            } else {
                sb.append(ar ? "🔎 المراجعة الذاتية: " : "🔎 Self-review: ")
                        .append(found).append(ar ? " مشكلة، أُصلح منها " : " problems, ").append(repaired)
                        .append(ar ? "" : " repaired");
                if (rounds > 0) sb.append(ar ? " · جولات النموذج: " : " · model rounds: ").append(rounds);
            }
            sb.append(ar ? " · نتيجة هذه الفحوصات " : " · score of these checks ").append(score).append("/100");
            for (int i = 0; i < open.size() && i < 4; i++) sb.append("\n  • ").append(open.get(i));
            if (open.size() > 4) sb.append("\n  • +").append(open.size() - 4);
            return sb.toString();
        }
    }

    /**
     * Reviews and repairs {@code bundle} in place. Call on a background thread.
     *
     * @param request what the user asked for, as context for the model (may be "")
     */
    public static Outcome run(Context c, List<Github.Entry> bundle, String request, Progress progress) {
        Outcome out = new Outcome();
        try {
            Map<String, String> text = new LinkedHashMap<>();
            Set<String> all = new HashSet<>();
            for (Github.Entry e : bundle) {
                if (e == null || e.path == null) continue;
                all.add(e.path);
                if (e.bytes == null && e.content != null) text.put(e.path, e.content);
            }
            Set<String> binary = new HashSet<>(all);
            binary.removeAll(text.keySet());

            ProjectLint.Report rep = ProjectLint.review(text, all);
            out.found = rep.issues.size();
            out.repaired = rep.fixedCount();
            int openBefore = rep.open(true).size();

            for (int round = 0; round < MAX_ROUNDS && !rep.clean() && !Api.CANCEL.get(); round++) {
                say(progress, AppLocale.t(c, "Self-review: repairing " + openBefore + " problem(s), round " + (round + 1),
                        "المراجعة الذاتية: إصلاح " + openBefore + " مشكلة، الجولة " + (round + 1)));
                HeroesAgentsEngine.RelayCallResult r = HeroesAgentsEngine.callWithAutoRelay(
                        c, null, null, RepoEdits.editSystem(""),
                        ProjectLint.repairPrompt(rep, request, 90_000), 0, null, null);
                out.rounds++;
                String reply = r == null ? null : (r.text != null ? r.text : r.partialText);
                Map<String, String> next = new LinkedHashMap<>(rep.files);
                int changed = ProjectLint.applyReply(next, reply);
                if (changed == 0) break;
                Set<String> paths = new HashSet<>(binary);
                paths.addAll(next.keySet());
                ProjectLint.Report again = ProjectLint.review(next, paths);
                int openNow = again.open(true).size();
                if (openNow > openBefore) break; // the repair made it worse: keep the earlier state
                out.repaired += Math.max(0, openBefore - openNow) + again.fixedCount();
                rep = again;
                openBefore = openNow;
            }

            out.score = rep.score();
            for (ProjectLint.Issue i : rep.open(false)) out.open.add(i.toString());

            // Write the repaired text back into the bundle.
            Map<String, Github.Entry> byPath = new LinkedHashMap<>();
            for (Github.Entry e : bundle) if (e != null && e.path != null) byPath.put(e.path, e);
            List<Github.Entry> removed = new ArrayList<>();
            for (Github.Entry e : bundle) {
                if (e == null || e.path == null || e.bytes != null) continue;
                String now = rep.files.get(e.path);
                if (now == null) removed.add(e);
                else e.content = now;
            }
            bundle.removeAll(removed);
            for (Map.Entry<String, String> e : rep.files.entrySet()) {
                if (byPath.containsKey(e.getKey())) continue;
                Github.Entry n = new Github.Entry();
                n.path = e.getKey();
                n.content = e.getValue();
                bundle.add(n);
            }
        } catch (Throwable t) {
            out.open.add("review stopped: " + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()));
        }
        return out;
    }

    private static void say(Progress p, String text) {
        if (p != null) {
            try { p.line(text); } catch (Throwable ignored) { }
        }
    }
}
