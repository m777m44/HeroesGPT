package com.heroes.gpt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * What the assistant learned from its own mistakes (no Android classes, unit tested).
 *
 * A lesson is one short rule, written when a check or a build failed and the next attempt fixed
 * it, or when an approach worked. The most relevant lessons are added to later prompts, so the
 * same mistake is less likely to be repeated. Lessons are kept on the device only.
 */
final class LessonBook {

    static final String FIX = "fix";
    static final String PATTERN = "pattern";
    static final int MAX_LESSONS = 80;
    static final int MAX_TEXT = 260;

    static final class Lesson {
        String kind = FIX;
        /** Space separated lower-case tags: file extensions, stack names, error codes. */
        String tags = "";
        String text = "";
        int hits = 1;
        long time;
    }

    private final List<Lesson> lessons = new ArrayList<>();

    int size() { return lessons.size(); }

    List<Lesson> all() { return new ArrayList<>(lessons); }

    void clear() { lessons.clear(); }

    /** Adds a lesson, or strengthens the same lesson when it is already known. */
    boolean add(String kind, String tags, String text, long now) {
        if (text == null) return false;
        String t = text.replaceAll("\\s+", " ").trim();
        if (t.length() < 12) return false;
        if (t.length() > MAX_TEXT) t = t.substring(0, MAX_TEXT - 1) + "…";
        String key = normal(t);
        for (Lesson l : lessons) {
            if (normal(l.text).equals(key)) {
                l.hits++;
                l.time = now;
                l.tags = mergeTags(l.tags, tags);
                return false;
            }
        }
        Lesson l = new Lesson();
        l.kind = PATTERN.equals(kind) ? PATTERN : FIX;
        l.tags = mergeTags("", tags);
        l.text = t;
        l.time = now;
        lessons.add(l);
        while (lessons.size() > MAX_LESSONS) lessons.remove(weakest());
        return true;
    }

    private int weakest() {
        int idx = 0;
        for (int i = 1; i < lessons.size(); i++) {
            Lesson a = lessons.get(i), b = lessons.get(idx);
            if (a.hits < b.hits || (a.hits == b.hits && a.time < b.time)) idx = i;
        }
        return idx;
    }

    private static String normal(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static String mergeTags(String a, String b) {
        Set<String> set = new java.util.LinkedHashSet<>();
        for (String s : (a + " " + (b == null ? "" : b)).toLowerCase(Locale.ROOT).split("\\s+")) {
            if (!s.isEmpty() && set.size() < 12) set.add(s);
        }
        return String.join(" ", set);
    }

    /**
     * The lessons that fit a request best.
     *
     * @param context free text: the request plus the file extensions or stack it touches
     */
    List<Lesson> relevant(String context, int max) {
        final Set<String> words = new HashSet<>();
        if (context != null) {
            for (String w : context.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}_]+")) {
                if (w.length() >= 2) words.add(w);
            }
        }
        final List<Lesson> ranked = new ArrayList<>();
        final java.util.Map<Lesson, Integer> score = new java.util.IdentityHashMap<>();
        for (Lesson l : lessons) {
            int s = Math.min(l.hits, 5);
            for (String tag : l.tags.split(" ")) if (!tag.isEmpty() && words.contains(tag)) s += 6;
            for (String w : normal(l.text).split(" ")) if (w.length() >= 5 && words.contains(w)) s += 1;
            // A lesson with tags that match nothing in this request does not belong in the prompt.
            if (!l.tags.isEmpty() && s <= Math.min(l.hits, 5)) continue;
            score.put(l, s);
            ranked.add(l);
        }
        Collections.sort(ranked, (a, b) -> {
            int d = score.get(b) - score.get(a);
            return d != 0 ? d : Long.compare(b.time, a.time);
        });
        return new ArrayList<>(ranked.subList(0, Math.min(Math.max(0, max), ranked.size())));
    }

    static String promptBlock(List<Lesson> picked) {
        if (picked == null || picked.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("Lessons from earlier work in this app (apply them):\n");
        for (Lesson l : picked) sb.append("- ").append(l.text).append('\n');
        return sb.toString();
    }

    // ---- storage: one lesson per line, tab separated ----

    String serialize() {
        StringBuilder sb = new StringBuilder();
        for (Lesson l : lessons) {
            sb.append(l.kind).append('\t').append(l.hits).append('\t').append(l.time).append('\t')
                    .append(l.tags.replace('\t', ' ')).append('\t')
                    .append(l.text.replace('\t', ' ').replace('\n', ' ')).append('\n');
        }
        return sb.toString();
    }

    static LessonBook parse(String stored) {
        LessonBook book = new LessonBook();
        if (stored == null || stored.isEmpty()) return book;
        for (String line : stored.split("\n")) {
            String[] f = line.split("\t", 5);
            if (f.length < 5 || f[4].trim().isEmpty()) continue;
            Lesson l = new Lesson();
            l.kind = PATTERN.equals(f[0]) ? PATTERN : FIX;
            try { l.hits = Math.max(1, Integer.parseInt(f[1])); } catch (NumberFormatException ignored) { }
            try { l.time = Long.parseLong(f[2]); } catch (NumberFormatException ignored) { }
            l.tags = f[3].trim();
            l.text = f[4].trim();
            if (book.lessons.size() < MAX_LESSONS) book.lessons.add(l);
        }
        return book;
    }

    /** The rule to remember after a pre-commit check failed and the next attempt passed it. */
    static String ruleFor(String problemCode, String ext) {
        String kind = ext == null || ext.isEmpty() ? "files" : "." + ext + " files";
        switch (problemCode) {
            case "ELISION": return "Always send complete " + kind + "; a reply with \"... rest of the code\" placeholders was rejected.";
            case "SHRUNK": return "When editing " + kind + ", keep all existing code that should stay; a reply that dropped most of a file had to be redone.";
            case "JSON": return "Check that " + kind + " are strictly valid JSON (no comments, no trailing commas) before sending.";
            case "XML": return "Check that " + kind + " are well-formed XML (closed tags, escaped &, one root) before sending.";
            case "YAML": return "Indent " + kind + " with spaces only; a tab in the indentation was rejected.";
            case "BRACKETS": return "Finish every block in " + kind + "; a file with an unclosed bracket (cut off) was rejected.";
            case "NOT_READ": return "Never replace an existing file whose current content was not read first; ask to read it.";
            case "MARKER": return "Never put protocol markers or Markdown fences inside file content.";
            case "EMPTY": return "Never send an empty file; delete it instead.";
            case "CONFLICT": return "Never leave merge conflict markers in a file.";
            default: return "";
        }
    }
}
