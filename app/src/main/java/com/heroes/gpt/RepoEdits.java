package com.heroes.gpt;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Text protocol and checks of the repository editing agent (no Android classes, unit tested).
 *
 * The model answers with whole files:
 * <pre>
 * === FILE: path/in/repo ===
 * full new content
 * === END ===
 * === DELETE: old/path ===
 * COMMIT: short message
 * === DONE ===
 * </pre>
 * or with {@code === ANSWER ===} and plain text when the request needs no change.
 */
final class RepoEdits {

    static final String FILE_OPEN = "=== FILE:";
    static final String PATCH_OPEN = "=== PATCH:";
    static final String COPY_OPEN = "=== COPY:";
    static final String DELETE_OPEN = "=== DELETE:";
    static final String END = "=== END ===";
    static final String DONE = "=== DONE ===";
    static final String ANSWER = "=== ANSWER ===";

    static final int MAX_READ_FILES = 14;
    static final int MAX_FILE_CHARS = 100_000;
    static final int MAX_READ_CHARS = 130_000;
    /** Above this size a file should be edited with PATCH blocks instead of being resent whole. */
    static final int PATCH_HINT_CHARS = 12_000;
    static final int MAX_WRITE_BYTES = 900_000;

    private RepoEdits() {}

    // ------------------------------------------------------------------ changes

    static final class Change {
        String path = "";
        /** Whole new content (computed for PATCH and COPY entries by {@link #resolve}). */
        String content = "";
        boolean delete;
        /** Raw SEARCH/REPLACE hunks of a PATCH block, or null. */
        String patch;
        /** Source path of a COPY entry, or null. */
        String copyFrom;
        /** Why a PATCH or COPY could not be applied, or null. */
        String error;
        /** The PATCH follows a FILE block of the same path in the same reply. */
        boolean patchOnContent;
        /** Hunks that could not be applied because the file had not been read; retried once it is. */
        String pending;
    }

    static final class Parsed {
        final List<Change> changes = new ArrayList<>();
        String commitMessage = "";
        String answer = "";
        /** Path of a file block that has no end marker: the reply was cut off. */
        String openPath;
        boolean done;

        boolean cutOff() { return openPath != null; }
    }

    /** Cleans a path written by the model; returns "" when it cannot be a repository path. */
    static String cleanPath(String raw) {
        if (raw == null) return "";
        String p = raw.trim();
        while (p.endsWith("=")) p = p.substring(0, p.length() - 1).trim();
        p = p.replace('\\', '/');
        while (!p.isEmpty() && "`'\"* ".indexOf(p.charAt(0)) >= 0) p = p.substring(1);
        while (!p.isEmpty() && "`'\"* ".indexOf(p.charAt(p.length() - 1)) >= 0) p = p.substring(0, p.length() - 1);
        while (p.startsWith("./")) p = p.substring(2);
        while (p.startsWith("/")) p = p.substring(1);
        return p;
    }

    static boolean safePath(String p) {
        if (p == null || p.isEmpty() || p.length() > 300) return false;
        if (p.endsWith("/") || p.contains("//") || p.contains("\n") || p.contains("\r")) return false;
        for (String part : p.split("/")) {
            if (part.isEmpty() || part.equals("..") || part.equals(".") || part.equals(".git")) return false;
        }
        return true;
    }

    private static boolean opensBlock(String t) {
        return t.startsWith(FILE_OPEN) || t.startsWith(PATCH_OPEN);
    }

    private static boolean isMarker(String t) {
        return opensBlock(t) || t.startsWith(DELETE_OPEN) || t.startsWith(COPY_OPEN) || t.equals(DONE);
    }

    static Parsed parse(String reply) {
        Parsed out = new Parsed();
        if (reply == null) return out;
        String[] lines = reply.replace("\r\n", "\n").split("\n", -1);
        Map<String, Change> byPath = new LinkedHashMap<>();
        StringBuilder body = null;
        StringBuilder answer = null;
        String openPath = null;
        boolean openIsPatch = false;
        for (String line : lines) {
            String t = line.trim();
            if (openPath != null) {
                if (t.equals(END) || isMarker(t)) {
                    close(byPath, openPath, body.toString(), openIsPatch, true);
                    openPath = null;
                    body = null;
                    if (t.equals(END)) continue;
                } else {
                    body.append(line).append('\n');
                    continue;
                }
            }
            if (opensBlock(t)) {
                answer = null;
                openIsPatch = t.startsWith(PATCH_OPEN);
                openPath = cleanPath(t.substring((openIsPatch ? PATCH_OPEN : FILE_OPEN).length()));
                body = new StringBuilder();
            } else if (t.startsWith(DELETE_OPEN)) {
                answer = null;
                String p = cleanPath(t.substring(DELETE_OPEN.length()));
                if (!p.isEmpty()) {
                    Change c = new Change();
                    c.path = p;
                    c.delete = true;
                    byPath.remove(p);
                    byPath.put(p, c);
                }
            } else if (t.startsWith(COPY_OPEN)) {
                answer = null;
                String spec = t.substring(COPY_OPEN.length());
                int arrow = spec.indexOf("->");
                if (arrow > 0) {
                    String from = cleanPath(spec.substring(0, arrow));
                    String to = cleanPath(spec.substring(arrow + 2));
                    if (!from.isEmpty() && !to.isEmpty() && !from.equals(to)) {
                        Change c = new Change();
                        c.path = to;
                        c.copyFrom = from;
                        byPath.remove(to);
                        byPath.put(to, c);
                    }
                }
            } else if (t.equals(DONE)) {
                answer = null;
                out.done = true;
            } else if (t.equals(ANSWER)) {
                answer = new StringBuilder();
            } else if (t.regionMatches(true, 0, "COMMIT:", 0, 7) && answer == null) {
                out.commitMessage = t.substring(7).trim();
            } else if (answer != null) {
                answer.append(line).append('\n');
                out.answer = answer.toString().trim();
            }
        }
        if (openPath != null) {
            // Cut off in the middle of a block: keep what arrived so the caller can ask for the rest.
            out.openPath = openPath;
            close(byPath, openPath, body.toString(), openIsPatch, false);
        }
        out.changes.addAll(byPath.values());
        if (out.commitMessage.length() > 200) out.commitMessage = out.commitMessage.substring(0, 200);
        return out;
    }

    private static void close(Map<String, Change> byPath, String path, String body, boolean patch, boolean ended) {
        if (path.isEmpty()) return;
        Change before = byPath.get(path);
        Change c = new Change();
        c.path = path;
        if (patch) {
            // Several PATCH blocks for one file are applied in order.
            c.patch = (before != null && before.patch != null ? before.patch : "") + body;
            if (before != null && before.patch == null && !before.delete && before.copyFrom == null) {
                // A PATCH after a FILE block of the same path edits that new content.
                c.content = before.content;
                c.patchOnContent = true;
            }
        } else {
            c.content = ended ? unfence(body) : body;
        }
        byPath.remove(path);
        byPath.put(path, c);
    }

    /** Removes one Markdown fence that wraps the whole file body. */
    static String unfence(String body) {
        String b = body;
        while (b.startsWith("\n")) b = b.substring(1);
        String trimmedEnd = b.replaceAll("\\s+$", "");
        if (b.startsWith("```") && trimmedEnd.endsWith("```") && trimmedEnd.length() > 6) {
            int firstNl = b.indexOf('\n');
            int lastFence = trimmedEnd.lastIndexOf("```");
            if (firstNl > 0 && lastFence > firstNl) b = b.substring(firstNl + 1, lastFence);
        }
        b = b.replaceAll("\\s+$", "");
        return b.isEmpty() ? "" : b + "\n";
    }

    /**
     * Joins a cut-off reply with its continuation. When the continuation starts the open block
     * again from its first line, the partial copy is dropped.
     */
    static String stitch(String soFar, String continuation) {
        if (continuation == null || continuation.isEmpty()) return soFar;
        Parsed head = parse(soFar);
        String cont = continuation.replace("\r\n", "\n");
        String ct = cont.replaceAll("^\\s+", "");
        if (head.openPath != null) {
            if (opensBlock(ct)) {
                String firstLine = ct.contains("\n") ? ct.substring(0, ct.indexOf('\n')) : ct;
                String marker = firstLine.trim().startsWith(PATCH_OPEN) ? PATCH_OPEN : FILE_OPEN;
                if (cleanPath(firstLine.trim().substring(marker.length())).equals(head.openPath)) {
                    int cut = Math.max(soFar.lastIndexOf(FILE_OPEN), soFar.lastIndexOf(PATCH_OPEN));
                    if (cut >= 0) return soFar.substring(0, cut) + ct;
                }
            }
            if (ct.startsWith("```")) {
                int nl = ct.indexOf('\n');
                ct = nl < 0 ? "" : ct.substring(nl + 1);
            }
            return soFar + (soFar.endsWith("\n") ? "" : "\n") + ct;
        }
        return soFar + (soFar.endsWith("\n") ? "" : "\n") + cont;
    }

    // ---- PATCH: search/replace hunks ----

    static final String HUNK_SEARCH = "<<<<<<< SEARCH";
    static final String HUNK_SPLIT = "=======";
    static final String HUNK_REPLACE = ">>>>>>> REPLACE";

    /** Result of applying hunks: the new text, or the reason the first failing hunk did not apply. */
    static final class Patched {
        String text;
        String error;
        int hunks;
    }

    static Patched applyPatch(String base, String patch) {
        Patched out = new Patched();
        String text = base == null ? "" : base.replace("\r\n", "\n");
        String[] lines = patch == null ? new String[0] : patch.replace("\r\n", "\n").split("\n", -1);
        int i = 0;
        while (i < lines.length) {
            if (!lines[i].trim().equals(HUNK_SEARCH)) { i++; continue; }
            StringBuilder search = new StringBuilder();
            StringBuilder replace = new StringBuilder();
            i++;
            while (i < lines.length && !lines[i].trim().equals(HUNK_SPLIT)) search.append(lines[i++]).append('\n');
            if (i >= lines.length) { out.error = "a SEARCH block has no ======= line"; return out; }
            i++;
            while (i < lines.length && !lines[i].trim().equals(HUNK_REPLACE)) replace.append(lines[i++]).append('\n');
            if (i >= lines.length) { out.error = "a hunk has no >>>>>>> REPLACE line (the reply was cut off)"; return out; }
            i++;
            out.hunks++;
            String s = search.toString();
            String r = replace.toString();
            if (s.trim().isEmpty()) {
                // An empty SEARCH appends (or creates the file).
                text = text.isEmpty() || text.endsWith("\n") ? text + r : text + "\n" + r;
                continue;
            }
            int at = text.indexOf(s);
            if (at >= 0) {
                if (text.indexOf(s, at + 1) >= 0) {
                    out.error = "the SEARCH text starting with \"" + firstLine(s) + "\" occurs more than once; "
                            + "include more surrounding lines so it is unique";
                    return out;
                }
                text = text.substring(0, at) + r + text.substring(at + s.length());
                continue;
            }
            int[] span = looseFind(text, s);
            if (span == null) {
                out.error = "the SEARCH text starting with \"" + firstLine(s) + "\" was not found in the file; "
                        + "copy the lines exactly as they are in the current content";
                return out;
            }
            if (span[0] < 0) {
                out.error = "the SEARCH text starting with \"" + firstLine(s) + "\" occurs more than once; "
                        + "include more surrounding lines so it is unique";
                return out;
            }
            text = text.substring(0, span[0]) + r + text.substring(span[1]);
        }
        if (out.hunks == 0) { out.error = "the PATCH block has no <<<<<<< SEARCH hunk"; return out; }
        out.text = text;
        return out;
    }

    private static String firstLine(String s) {
        for (String l : s.split("\n")) {
            String t = l.trim();
            if (!t.isEmpty()) return t.length() > 70 ? t.substring(0, 70) + "…" : t;
        }
        return "";
    }

    /**
     * Finds the search lines ignoring indentation and trailing spaces.
     * Returns {start, end} offsets, {-1, -1} when it matches in more than one place, or null.
     */
    private static int[] looseFind(String text, String search) {
        String[] want = search.split("\n");
        int from = 0, to = want.length;
        while (from < to && want[from].trim().isEmpty()) from++;
        while (to > from && want[to - 1].trim().isEmpty()) to--;
        int len = to - from;
        if (len == 0) return null;
        String[] have = text.split("\n", -1);
        int[] offsets = new int[have.length + 1];
        for (int i = 0; i < have.length; i++) offsets[i + 1] = offsets[i] + have[i].length() + 1;
        int found = -1;
        for (int i = 0; i + len <= have.length; i++) {
            boolean ok = true;
            for (int k = 0; k < len && ok; k++) ok = have[i + k].trim().equals(want[from + k].trim());
            if (ok) {
                if (found >= 0) return new int[]{-1, -1};
                found = i;
            }
        }
        if (found < 0) return null;
        return new int[]{offsets[found], Math.min(text.length(), offsets[found + len])};
    }

    /**
     * Applies {@code update} over {@code base} (same path wins) and computes the content of PATCH
     * and COPY entries. A PATCH edits the file's content in {@code base} when it was already
     * changed there, otherwise its content in the repository.
     *
     * @param originals current repository content of the files that were read
     */
    static List<Change> resolve(List<Change> base, List<Change> update, Map<String, String> originals) {
        Map<String, Change> m = new LinkedHashMap<>();
        if (base != null) for (Change c : base) m.put(c.path, c);
        for (Change c : update) {
            if (c.patch != null) {
                Change earlier = m.get(c.path);
                String start;
                if (c.patchOnContent) start = c.content;
                else if (earlier != null && !earlier.delete && earlier.error == null) start = earlier.content;
                else start = originals == null ? null : originals.get(c.path);
                Change r = new Change();
                r.path = c.path;
                if (start == null) {
                    r.error = "is patched but its current content was not read; read it first or send the whole file";
                    r.pending = c.patch;
                } else {
                    Patched p = applyPatch(start, c.patch);
                    if (p.error != null) {
                        r.error = "PATCH could not be applied: " + p.error;
                        r.content = start;
                    } else {
                        r.content = p.text;
                    }
                }
                m.put(c.path, r);
            } else {
                m.put(c.path, c);
            }
        }
        // COPY entries take the final content of their source.
        for (Change c : new ArrayList<>(m.values())) {
            if (c.copyFrom == null) continue;
            Change src = m.get(c.copyFrom);
            Change r = new Change();
            r.path = c.path;
            r.copyFrom = c.copyFrom;
            if (src != null && src != c && !src.delete && src.error == null && src.copyFrom == null) {
                r.content = src.content;
            } else if ((src == null) && originals != null && originals.get(c.copyFrom) != null) {
                r.content = originals.get(c.copyFrom);
            } else {
                r.error = "is a COPY of " + c.copyFrom + ", whose content is not available";
            }
            m.put(c.path, r);
        }
        return new ArrayList<>(m.values());
    }

    // ------------------------------------------------------------------ file kinds

    private static final Set<String> SKIP_DIRS = new HashSet<>(Arrays.asList(
            "node_modules", ".git", "build", "dist", "out", "target", ".gradle", ".idea", "vendor",
            "Pods", "__pycache__", ".next", ".dart_tool", ".venv", "venv", "coverage", ".cache"));

    private static final Set<String> BINARY_EXT = new HashSet<>(Arrays.asList(
            "png", "jpg", "jpeg", "gif", "webp", "ico", "bmp", "pdf", "zip", "gz", "tar", "xz", "7z", "rar",
            "jar", "aar", "apk", "aab", "so", "dll", "exe", "bin", "class", "dex", "keystore", "jks", "p12",
            "ttf", "otf", "woff", "woff2", "mp3", "mp4", "wav", "ogg", "mov", "avi", "db", "sqlite", "lock"));

    static String ext(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return dot <= 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    static boolean isBinary(String path) { return BINARY_EXT.contains(ext(path)); }

    static boolean inSkippedDir(String path) {
        for (String part : path.split("/")) if (SKIP_DIRS.contains(part)) return true;
        return false;
    }

    static boolean isEditable(String path, long size) {
        return !isBinary(path) && !inSkippedDir(path) && size <= MAX_FILE_CHARS;
    }

    // ------------------------------------------------------------------ choosing files

    private static final String[][] AR_HINTS = {
            {"زر", "button btn"}, {"ازرار", "button btn"}, {"أزرار", "button btn"}, {"داكن", "dark theme night color style"},
            {"الليلي", "dark theme night"}, {"لون", "color theme style"}, {"الوان", "color theme style"},
            {"ألوان", "color theme style"}, {"خط", "font text style"}, {"شاش", "activity screen layout page"},
            {"واجه", "ui layout activity view"}, {"حاسب", "calc calculator"}, {"دخول", "login auth"},
            {"اعداد", "settings config"}, {"إعداد", "settings config"}, {"قائم", "menu list"}, {"صور", "image"},
            {"ترجم", "strings locale i18n"}, {"لغ", "strings locale lang"}, {"بناء", "build gradle workflow"},
            {"اشعار", "notification"}, {"إشعار", "notification"}, {"صوت", "sound audio"}, {"قاعدة", "database db"},
            {"اختبار", "test"}, {"منطق", "logic main"}, {"تصميم", "layout style css theme"}};

    static Set<String> keywords(String prompt) {
        Set<String> out = new LinkedHashSet<>();
        if (prompt == null) return out;
        String p = prompt.toLowerCase(Locale.ROOT);
        for (String[] h : AR_HINTS) {
            if (p.contains(h[0])) out.addAll(Arrays.asList(h[1].split(" ")));
        }
        for (String w : p.split("[^a-z0-9_.]+")) {
            if (w.length() >= 3 && !STOP.contains(w)) out.add(w);
        }
        return out;
    }

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "the", "and", "for", "with", "add", "fix", "make", "that", "this", "from", "into", "all",
            "new", "use", "please", "file", "files", "code", "app", "not", "are", "should"));

    private static final String[] KEY_NAMES = {"readme", "androidmanifest.xml", "build.gradle", "build.gradle.kts",
            "settings.gradle", "package.json", "pubspec.yaml", "requirements.txt", "pyproject.toml", "cargo.toml",
            "go.mod", "index.html", "main.", "app.", "mainactivity", "strings.xml", "styles.xml", "themes.xml",
            "colors.xml", "activity_main.xml", "pom.xml", "makefile", "dockerfile"};

    private static final Set<String> CODE_EXT = new HashSet<>(Arrays.asList(
            "java", "kt", "kts", "js", "jsx", "ts", "tsx", "py", "dart", "swift", "go", "rs", "c", "h", "cpp", "cc",
            "cs", "rb", "php", "html", "htm", "css", "scss", "vue", "svelte", "xml", "gradle", "sh", "sql"));

    /** Higher is more likely to matter for this request. */
    static int relevance(String path, Set<String> keys) {
        String lower = path.toLowerCase(Locale.ROOT);
        String name = lower.substring(lower.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot + 1) : "";
        String dir = lower.substring(0, lower.length() - name.length());
        int score = 0;
        for (String k : keys) {
            if (stem.equals(k)) score += 20;
            else if (stem.contains(k)) score += 12;
            else if (dir.contains(k)) score += 4;
            // A word that is only the file type ("json") says little about which file is meant.
            else if (ext.equals(k)) score += 1;
        }
        for (String k : KEY_NAMES) if (name.startsWith(k) || name.equals(k)) { score += 6; break; }
        if (CODE_EXT.contains(ext)) score += 2;
        if (lower.contains("/src/") || lower.startsWith("src/") || lower.startsWith("lib/")) score += 3;
        if (lower.contains("test")) score -= 2;
        if (lower.startsWith(".github/")) score -= 1;
        else if (lower.startsWith(".") && lower.indexOf('/') > 0) score -= 6; // logs, dumps, tool folders
        int depth = 0;
        for (int i = 0; i < lower.length(); i++) if (lower.charAt(i) == '/') depth++;
        score -= Math.min(4, depth / 2);
        return score;
    }

    /**
     * A listing of the repository that fits a prompt: every editable path when the repository is
     * small, otherwise the most relevant paths followed by a per-folder summary of the rest.
     *
     * @param sizes path to size in bytes, files only
     */
    static String compactTree(Map<String, Long> sizes, String prompt, int maxChars) {
        Set<String> keys = keywords(prompt);
        List<String> editable = new ArrayList<>();
        int other = 0;
        for (Map.Entry<String, Long> e : sizes.entrySet()) {
            if (isEditable(e.getKey(), e.getValue())) editable.add(e.getKey());
            else other++;
        }
        Collections.sort(editable);
        StringBuilder all = new StringBuilder();
        for (String p : editable) all.append(line(p, sizes.get(p)));
        if (all.length() <= maxChars) {
            if (other > 0) all.append("(+ ").append(other).append(" binary, generated or very large files not listed)\n");
            return all.toString();
        }
        final Map<String, Integer> score = new HashMap<>();
        for (String p : editable) score.put(p, relevance(p, keys));
        List<String> ranked = new ArrayList<>(editable);
        Collections.sort(ranked, (a, b) -> {
            int d = score.get(b) - score.get(a);
            return d != 0 ? d : a.compareTo(b);
        });
        StringBuilder out = new StringBuilder();
        Set<String> listed = new HashSet<>();
        int budget = (int) (maxChars * 0.7);
        for (String p : ranked) {
            String l = line(p, sizes.get(p));
            if (out.length() + l.length() > budget) break;
            out.append(l);
            listed.add(p);
        }
        Map<String, int[]> dirs = new TreeMap<>();
        for (String p : editable) {
            if (listed.contains(p)) continue;
            int cut = p.lastIndexOf('/');
            String dir = cut < 0 ? "(root)" : p.substring(0, cut);
            int[] n = dirs.get(dir);
            if (n == null) dirs.put(dir, n = new int[1]);
            n[0]++;
        }
        out.append("Other folders (ask for any file inside them by its full path):\n");
        for (Map.Entry<String, int[]> e : dirs.entrySet()) {
            String l = e.getKey() + "/  (" + e.getValue()[0] + " more files)\n";
            if (out.length() + l.length() > maxChars) { out.append("…\n"); break; }
            out.append(l);
        }
        return out.toString();
    }

    private static String line(String path, Long size) {
        long s = size == null ? 0 : size;
        return s >= 20_000 ? path + "  (" + (s / 1024) + " KB)\n" : path + "\n";
    }

    /** Paths named in the model's selection reply that really exist; at most {@code max}. */
    static List<String> parseReadList(String reply, Set<String> known, int max) {
        List<String> out = new ArrayList<>();
        if (reply == null) return out;
        Map<String, String> lower = new HashMap<>();
        for (String k : known) lower.put(k.toLowerCase(Locale.ROOT), k);
        for (String raw : reply.replace("\r\n", "\n").split("\n")) {
            String t = raw.trim();
            if (t.isEmpty()) continue;
            // Bullets and numbering go; a leading dot belongs to the path (".github/…").
            t = t.replaceFirst("^(?:[-*•]\\s+|\\d+[.)]\\s+)", "")
                    .replaceFirst("^(?i)(read|file|path)\\s*[:：]\\s*", "");
            for (String token : t.split("[\\s,;]+")) {
                String p = cleanPath(token);
                if (p.isEmpty()) continue;
                String hit = known.contains(p) ? p : lower.get(p.toLowerCase(Locale.ROOT));
                if (hit != null && !out.contains(hit)) out.add(hit);
                if (out.size() >= max) return out;
            }
        }
        return out;
    }

    /** The files to read when the model's selection is unusable. */
    static List<String> fallbackPicks(Map<String, Long> sizes, String prompt, int max) {
        final Set<String> keys = keywords(prompt);
        List<String> editable = new ArrayList<>();
        for (Map.Entry<String, Long> e : sizes.entrySet()) {
            if (isEditable(e.getKey(), e.getValue()) && e.getValue() <= MAX_FILE_CHARS) editable.add(e.getKey());
        }
        final Map<String, Integer> score = new HashMap<>();
        for (String p : editable) score.put(p, relevance(p, keys));
        Collections.sort(editable, (a, b) -> {
            int d = score.get(b) - score.get(a);
            return d != 0 ? d : a.compareTo(b);
        });
        return new ArrayList<>(editable.subList(0, Math.min(max, editable.size())));
    }

    // ------------------------------------------------------------------ checks

    static final class Problem {
        final String path;
        final String code;
        final String message;
        /** Soft problems are sent back to the model once; they never block the commit. */
        final boolean soft;

        Problem(String path, String code, String message, boolean soft) {
            this.path = path;
            this.code = code;
            this.message = message;
            this.soft = soft;
        }

        @Override public String toString() { return path + ": " + message; }
    }

    private static final Set<String> BRACE_EXT = new HashSet<>(Arrays.asList(
            "java", "kt", "kts", "js", "jsx", "mjs", "ts", "tsx", "c", "h", "cc", "cpp", "hpp", "cs", "go",
            "dart", "swift", "gradle", "css", "scss", "php"));

    private static final java.util.regex.Pattern ELISION = java.util.regex.Pattern.compile(
            "(?im)^\\s*(//|#|/\\*|<!--|\\*)?\\s*\\.{3}\\s*(the\\s+)?(rest|existing|remaining|previous|same|other|unchanged|omitted)\\b"
                    + "|^\\s*(//|#|/\\*|<!--)\\s*(\\.{3}\\s*)?(rest of (the )?(code|file)|existing code|unchanged|same as before|"
                    + "remaining code|code omitted)\\b.*(\\.{3}|here|unchanged|above|below)?\\s*(\\*/|-->)?\\s*$");

    /**
     * Checks the proposed changes before anything is committed.
     *
     * @param originals current content of the files that were read (path to text)
     * @param treePaths every file path of the branch
     */
    static List<Problem> validate(List<Change> changes, Map<String, String> originals, Set<String> treePaths) {
        List<Problem> out = new ArrayList<>();
        for (Change c : changes) {
            String p = c.path;
            if (!safePath(p)) {
                out.add(new Problem(p, "BAD_PATH", "is not a valid repository path", false));
                continue;
            }
            if (c.delete) continue;
            if (c.error != null) {
                out.add(new Problem(p, c.copyFrom != null ? "COPY" : "PATCH", c.error, false));
                continue;
            }
            if (isBinary(p)) {
                out.add(new Problem(p, "BINARY", "is a binary file type and cannot be written as text", false));
                continue;
            }
            String text = c.content == null ? "" : c.content;
            String original = originals == null ? null : originals.get(p);
            String name = p.substring(p.lastIndexOf('/') + 1);
            if (text.getBytes(StandardCharsets.UTF_8).length > MAX_WRITE_BYTES) {
                out.add(new Problem(p, "TOO_BIG", "is larger than 900 KB", false));
                continue;
            }
            if (text.trim().isEmpty()) {
                if (!(name.equals(".gitkeep") || name.equals("__init__.py") || name.equals(".nojekyll"))) {
                    out.add(new Problem(p, "EMPTY", "has no content; send the whole file or delete it", false));
                }
                continue;
            }
            if (treePaths != null && treePaths.contains(p) && original == null) {
                out.add(new Problem(p, "NOT_READ", "already exists but was not read first, so replacing it "
                        + "would drop its current content; send only files whose current content you were given", false));
                continue;
            }
            if ((text.contains(FILE_OPEN) || text.contains(END) || text.contains(HUNK_SEARCH) || text.contains(HUNK_REPLACE))
                    && (original == null || !(original.contains(FILE_OPEN) || original.contains(HUNK_SEARCH)))) {
                out.add(new Problem(p, "MARKER", "contains a protocol marker inside the file", false));
            }
            if (hasConflictMarkers(text)) {
                out.add(new Problem(p, "CONFLICT", "contains merge conflict markers", false));
            }
            if (ELISION.matcher(text).find() && (original == null || !ELISION.matcher(original).find())) {
                out.add(new Problem(p, "ELISION", "contains a placeholder such as \"... rest of the code\" "
                        + "instead of the real code; every file must be complete", false));
            }
            if (original != null && original.length() >= 600 && text.length() < original.length() * 0.35) {
                out.add(new Problem(p, "SHRUNK", "shrank from " + countLines(original) + " to " + countLines(text)
                        + " lines; if code was lost send the complete file, otherwise send it again unchanged", true));
            }
            String e = ext(p);
            boolean hadOriginal = original != null;
            if (e.equals("json")) {
                String err = jsonError(text);
                if (err != null) {
                    boolean lenientKind = name.startsWith("tsconfig") || name.startsWith(".") || p.contains(".vscode/");
                    boolean soft = lenientKind || (hadOriginal && jsonError(original) != null);
                    out.add(new Problem(p, "JSON", "is not valid JSON: " + err, soft));
                }
            } else if (e.equals("xml")) {
                String err = xmlError(text);
                if (err != null) {
                    out.add(new Problem(p, "XML", "is not well-formed XML: " + err,
                            hadOriginal && xmlError(original) != null));
                }
            } else if (e.equals("yml") || e.equals("yaml")) {
                int tabLine = yamlTabLine(text);
                if (tabLine > 0) {
                    out.add(new Problem(p, "YAML", "uses a tab for indentation at line " + tabLine
                            + "; YAML needs spaces", false));
                }
            } else if (BRACE_EXT.contains(e)) {
                boolean lineComments = !e.equals("css");
                String err = bracketError(text, lineComments);
                if (err != null) {
                    // Blocking only for the cut-off signature, and only when the same check
                    // passes on the file as it is today (so the checker understands this file).
                    boolean soft = !err.contains("cut off") || !hadOriginal
                            || bracketError(original, lineComments) != null;
                    out.add(new Problem(p, "BRACKETS", err, soft));
                }
            }
        }
        return out;
    }

    static boolean hasHard(List<Problem> problems) {
        for (Problem p : problems) if (!p.soft) return true;
        return false;
    }

    static String problemsText(List<Problem> problems) {
        StringBuilder sb = new StringBuilder();
        for (Problem p : problems) sb.append("- ").append(p.path).append(' ').append(p.message).append('\n');
        return sb.toString();
    }

    static int countLines(String s) {
        if (s == null || s.isEmpty()) return 0;
        int n = 1;
        for (int i = 0; i < s.length() - 1; i++) if (s.charAt(i) == '\n') n++;
        return n;
    }

    private static boolean hasConflictMarkers(String text) {
        boolean open = false, close = false;
        for (String l : text.split("\n")) {
            if (l.startsWith("<<<<<<< ")) open = true;
            else if (l.startsWith(">>>>>>> ")) close = true;
        }
        return open && close;
    }

    private static int yamlTabLine(String text) {
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i];
            int j = 0;
            while (j < l.length() && l.charAt(j) == ' ') j++;
            if (j < l.length() && l.charAt(j) == '\t') return i + 1;
        }
        return 0;
    }

    /** Null when brackets pair up outside strings and comments, otherwise what is wrong. */
    static String bracketError(String src) { return bracketError(src, true); }

    static String bracketError(String src, boolean lineComments) {
        java.util.ArrayDeque<int[]> stack = new java.util.ArrayDeque<>();
        int line = 1;
        int n = src.length();
        for (int i = 0; i < n; i++) {
            char ch = src.charAt(i);
            if (ch == '\n') { line++; continue; }
            if (lineComments && ch == '/' && i + 1 < n && src.charAt(i + 1) == '/') {
                while (i < n && src.charAt(i) != '\n') i++;
                line++;
                continue;
            }
            if (ch == '/' && i + 1 < n && src.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < n && !(src.charAt(i) == '*' && src.charAt(i + 1) == '/')) {
                    if (src.charAt(i) == '\n') line++;
                    i++;
                }
                i++;
                continue;
            }
            if (ch == '"' && src.startsWith("\"\"\"", i)) {
                int close = src.indexOf("\"\"\"", i + 3);
                if (close < 0) return "has an unclosed text block starting at line " + line;
                for (int k = i; k < close; k++) if (src.charAt(k) == '\n') line++;
                i = close + 2;
                continue;
            }
            if (ch == '"' || ch == '\'' || ch == '`') {
                int start = line;
                i++;
                while (i < n && src.charAt(i) != ch) {
                    if (src.charAt(i) == '\\') i++;
                    else if (src.charAt(i) == '\n') {
                        if (ch != '`') break; // not a string after all (an apostrophe in a comment-less context)
                        line++;
                    }
                    i++;
                }
                if (i >= n && ch == '`') return "has an unclosed template string starting at line " + start;
                if (i < n && src.charAt(i) == '\n') line++;
                continue;
            }
            if (ch == '{' || ch == '(' || ch == '[') {
                stack.push(new int[]{ch, line});
            } else if (ch == '}' || ch == ')' || ch == ']') {
                char want = ch == '}' ? '{' : ch == ')' ? '(' : '[';
                if (stack.isEmpty()) return "has an extra '" + ch + "' at line " + line;
                int[] top = stack.pop();
                if (top[0] != want) {
                    return "has '" + ch + "' at line " + line + " closing '" + (char) top[0]
                            + "' from line " + top[1];
                }
            }
        }
        if (!stack.isEmpty()) {
            int[] top = stack.peek();
            return "never closes '" + (char) top[0] + "' opened at line " + top[1]
                    + " (the file looks cut off)";
        }
        return null;
    }

    /** Null when the text is valid JSON, otherwise what is wrong. */
    static String jsonError(String text) {
        try {
            int[] pos = {0};
            skipWs(text, pos);
            jsonValue(text, pos, 0);
            skipWs(text, pos);
            if (pos[0] != text.length()) throw new IllegalStateException("unexpected text after the value");
            return null;
        } catch (RuntimeException e) {
            return e.getMessage() == null ? "invalid" : e.getMessage();
        }
    }

    private static void skipWs(String s, int[] p) {
        while (p[0] < s.length() && " \t\r\n".indexOf(s.charAt(p[0])) >= 0) p[0]++;
    }

    private static IllegalStateException bad(String s, int[] p, String what) {
        int line = 1;
        for (int i = 0; i < Math.min(p[0], s.length()); i++) if (s.charAt(i) == '\n') line++;
        return new IllegalStateException(what + " at line " + line);
    }

    private static void jsonValue(String s, int[] p, int depth) {
        if (depth > 200) throw bad(s, p, "nesting too deep");
        if (p[0] >= s.length()) throw bad(s, p, "unexpected end");
        char c = s.charAt(p[0]);
        if (c == '{') {
            p[0]++;
            skipWs(s, p);
            if (p[0] < s.length() && s.charAt(p[0]) == '}') { p[0]++; return; }
            while (true) {
                skipWs(s, p);
                if (p[0] >= s.length() || s.charAt(p[0]) != '"') throw bad(s, p, "expected a quoted key");
                jsonString(s, p);
                skipWs(s, p);
                if (p[0] >= s.length() || s.charAt(p[0]) != ':') throw bad(s, p, "expected ':'");
                p[0]++;
                skipWs(s, p);
                jsonValue(s, p, depth + 1);
                skipWs(s, p);
                if (p[0] >= s.length()) throw bad(s, p, "unclosed object");
                char d = s.charAt(p[0]++);
                if (d == '}') return;
                if (d != ',') throw bad(s, p, "expected ',' or '}'");
            }
        } else if (c == '[') {
            p[0]++;
            skipWs(s, p);
            if (p[0] < s.length() && s.charAt(p[0]) == ']') { p[0]++; return; }
            while (true) {
                skipWs(s, p);
                jsonValue(s, p, depth + 1);
                skipWs(s, p);
                if (p[0] >= s.length()) throw bad(s, p, "unclosed array");
                char d = s.charAt(p[0]++);
                if (d == ']') return;
                if (d != ',') throw bad(s, p, "expected ',' or ']'");
            }
        } else if (c == '"') {
            jsonString(s, p);
        } else {
            int start = p[0];
            while (p[0] < s.length() && ",]} \t\r\n".indexOf(s.charAt(p[0])) < 0) p[0]++;
            String lit = s.substring(start, p[0]);
            if (lit.equals("true") || lit.equals("false") || lit.equals("null")) return;
            if (!lit.matches("-?(0|[1-9]\\d*)(\\.\\d+)?([eE][+-]?\\d+)?")) {
                p[0] = start;
                throw bad(s, p, "unexpected '" + (lit.length() > 20 ? lit.substring(0, 20) : lit) + "'");
            }
        }
    }

    private static void jsonString(String s, int[] p) {
        p[0]++;
        while (p[0] < s.length()) {
            char c = s.charAt(p[0]++);
            if (c == '"') return;
            if (c == '\\') p[0]++;
            else if (c == '\n') throw bad(s, p, "line break inside a string");
        }
        throw bad(s, p, "unclosed string");
    }

    /** Null when the text is well-formed XML, otherwise the parser's message. */
    static String xmlError(String text) {
        try {
            javax.xml.parsers.DocumentBuilderFactory f = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            try { f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false); }
            catch (Throwable ignored) { }
            try { f.setExpandEntityReferences(false); } catch (Throwable ignored) { }
            javax.xml.parsers.DocumentBuilder b = f.newDocumentBuilder();
            b.setErrorHandler(null);
            b.setEntityResolver((publicId, systemId) -> new org.xml.sax.InputSource(new java.io.StringReader("")));
            b.parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
            return null;
        } catch (Throwable t) {
            String m = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
            m = m.replace('\n', ' ').trim();
            return m.length() > 160 ? m.substring(0, 160) : m;
        }
    }

    // ------------------------------------------------------------------ CI logs

    private static final String[] ERROR_MARKS = {"error:", "error ", "failed", "failure", "exception",
            "what went wrong", "npm err", "traceback", "cannot find", "undefined", "e: ", "fatal"};

    /** Keeps the lines of a job log that explain the failure, plus its end. */
    static String logTail(String log, int maxChars) {
        if (log == null || log.isEmpty()) return "";
        String[] lines = log.replace("\r\n", "\n").split("\n");
        for (int i = 0; i < lines.length; i++) {
            lines[i] = lines[i].replaceFirst("^\\uFEFF?\\d{4}-\\d\\d-\\d\\dT[\\d:.]+Z ?", "")
                    .replaceAll("\\u001B\\[[0-9;]*m", "");
        }
        boolean[] keep = new boolean[lines.length];
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].toLowerCase(Locale.ROOT);
            if (l.startsWith("##[group]") || l.startsWith("##[endgroup]")) continue;
            boolean hit = l.startsWith("##[error]");
            for (int k = 0; !hit && k < ERROR_MARKS.length; k++) hit = l.contains(ERROR_MARKS[k]);
            if (hit) for (int j = Math.max(0, i - 1); j <= Math.min(lines.length - 1, i + 3); j++) keep[j] = true;
        }
        for (int i = Math.max(0, lines.length - 25); i < lines.length; i++) keep[i] = true;
        StringBuilder sb = new StringBuilder();
        boolean gap = false;
        for (int i = 0; i < lines.length; i++) {
            if (!keep[i]) { gap = true; continue; }
            if (gap && sb.length() > 0) sb.append("…\n");
            gap = false;
            String l = lines[i];
            sb.append(l.length() > 400 ? l.substring(0, 400) : l).append('\n');
        }
        String out = sb.toString();
        return out.length() > maxChars ? "…" + out.substring(out.length() - maxChars) : out;
    }

    /** The first line of a failure report that names an error (used as a lesson and in the chat). */
    static String firstErrorLine(String report) {
        if (report == null) return "";
        String fallback = "";
        String generic = "";
        for (String raw : report.split("\n")) {
            String l = raw.trim();
            if (l.isEmpty() || l.equals("…") || l.startsWith("JOB ") || l.startsWith("log (end)")) continue;
            String lower = l.toLowerCase(Locale.ROOT);
            if (lower.startsWith("##[error]")) l = l.substring(9).trim();
            if (lower.startsWith("warning:") || lower.startsWith("(the job log")) continue;
            // "Process completed with exit code 1" says that something failed, not what.
            if (isGenericFailure(l)) {
                if (generic.isEmpty()) generic = l;
                continue;
            }
            if (lower.contains("error") || lower.contains("exception") || lower.contains("what went wrong")
                    || lower.startsWith("failure:")) {
                return l.length() > 220 ? l.substring(0, 220) : l;
            }
            if (fallback.isEmpty() && lower.startsWith("failed step")) fallback = l;
        }
        return fallback.isEmpty() ? generic : fallback;
    }

    /** True for a line that only says a step failed, without the cause. */
    static boolean isGenericFailure(String line) {
        if (line == null) return true;
        String l = line.toLowerCase(Locale.ROOT);
        return l.trim().isEmpty() || l.contains("process completed with exit code") || l.startsWith("failed step")
                || l.contains("the operation was canceled") || l.contains("the job running on runner");
    }

    /**
     * The Git mode a written file gets. A file that exists keeps its mode, so an executable script
     * stays executable; a new file that starts with a shebang line is created executable.
     */
    static String fileMode(String existingMode, String content) {
        if ("100755".equals(existingMode)) return "100755";
        if (existingMode != null && !existingMode.isEmpty()) return "100644";
        return content != null && content.startsWith("#!") ? "100755" : "100644";
    }

    /** A single word that stands for one repository in the lesson book. */
    static String repoTag(String repo) {
        if (repo == null) return "repo_";
        return "repo_" + repo.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
    }

    /** "/unlink" (or "/فصل"): stop applying chat messages to the linked repository. */
    static boolean isUnlinkCommand(String text) {
        if (text == null) return false;
        String t = text.trim().toLowerCase(Locale.ROOT);
        return t.equals("/unlink") || t.equals("/detach") || t.equals("/فصل") || t.equals("/الغاء الربط")
                || t.equals("/إلغاء الربط");
    }

    // ------------------------------------------------------------------ prompts

    static String selectSystem() {
        return "You are a senior engineer preparing to change a GitHub repository. You are given its file "
                + "list and the user's request. Choose the files whose CURRENT CONTENT you must see to make "
                + "the change correctly: the files to modify plus the few files they depend on.\n"
                + "Answer with one line per file in the form `READ: full/path` and nothing else. At most "
                + MAX_READ_FILES + " files. Use only paths that exist. If the repository is empty answer `READ: none`.";
    }

    static String selectPrompt(String repo, String tree, String request) {
        return "Repository: " + repo + "\n\nFiles:\n" + tree + "\nRequest:\n" + request;
    }

    static String editSystem(String lessons) {
        return "You are HEROES AGENTS, a senior engineer editing a GitHub repository for the user. Your reply "
                + "is applied by a program and committed directly, so follow this format exactly.\n\n"
                + "A) New file, or a file where most lines change. Send the WHOLE file:\n"
                + "=== FILE: path/in/repo ===\n<complete new content>\n=== END ===\n\n"
                + "B) Existing file where only parts change (always use this for files over 300 lines):\n"
                + "=== PATCH: path/in/repo ===\n"
                + HUNK_SEARCH + "\n<lines copied EXACTLY from the current content, enough to be unique>\n"
                + HUNK_SPLIT + "\n<the lines that replace them>\n" + HUNK_REPLACE + "\n"
                + "(more hunks for the same file may follow)\n=== END ===\n\n"
                + "C) Remove a file: === DELETE: path/in/repo ===\n"
                + "D) Make one file an exact copy of another after your changes: === COPY: source/path -> target/path ===\n\n"
                + "Then one line: COMMIT: <short imperative commit message in English>\n"
                + "Finish with: === DONE ===\n\n"
                + "Rules:\n"
                + "1. Send only what changes. Never send FILE or PATCH for an existing file whose current content "
                + "you were not given.\n"
                + "2. Everything you send must be complete and working: no \"...\", no \"rest of the code\", no omitted "
                + "parts. In a PATCH, SEARCH must match the current file character for character.\n"
                + "3. No Markdown fences around content and no commentary between blocks.\n"
                + "4. Keep the project's language, style, indentation and structure. Change only what the request needs.\n"
                + "5. When files are listed as identical copies, keep them identical: change one of them and add a "
                + "COPY line for each of the others.\n"
                + "6. Re-read your result before sending: balanced brackets, valid JSON/XML/YAML, imports and names "
                + "that exist, every referenced resource defined.\n"
                + "7. If the request needs no change to the files (a question, or it is already done), reply with "
                + "=== ANSWER === followed by your answer in the user's language, and no blocks.\n"
                + (lessons == null || lessons.isEmpty() ? "" : "\n" + lessons);
    }

    /**
     * @param files   path to current content, one entry per distinct content
     * @param copies  path (a key of {@code files}) to the other paths with the same content
     * @param skipped paths that could not be shown
     */
    static String editPrompt(String repo, String branch, String tree, Map<String, String> files,
                             Map<String, List<String>> copies, List<String> skipped, String request) {
        StringBuilder sb = new StringBuilder();
        sb.append("Repository: ").append(repo).append(" (branch ").append(branch).append(")\n\nFiles in the repository:\n")
                .append(tree).append('\n');
        if (files.isEmpty()) sb.append("(No existing file content was needed or the repository is empty.)\n");
        for (Map.Entry<String, String> e : files.entrySet()) {
            List<String> same = copies == null ? null : copies.get(e.getKey());
            sb.append("\n--- CURRENT CONTENT OF ").append(e.getKey());
            if (same != null && !same.isEmpty()) sb.append(" (identical copies: ").append(String.join(", ", same)).append(")");
            if (e.getValue().length() > PATCH_HINT_CHARS) sb.append(" [large: edit with PATCH]");
            sb.append(" ---\n").append(e.getValue());
            if (!e.getValue().endsWith("\n")) sb.append('\n');
            sb.append("--- END OF ").append(e.getKey()).append(" ---\n");
        }
        if (skipped != null && !skipped.isEmpty()) {
            sb.append("\nNot shown (too large or over the reading budget; do not change them): ")
                    .append(skipped).append('\n');
        }
        sb.append("\nRequest:\n").append(request).append('\n');
        return sb.toString();
    }

    static String continuePrompt(String openPath, String tail) {
        return "Your reply was cut off in the middle of the block for " + openPath + ". Continue from exactly the "
                + "next character after this ending, without repeating anything and without any introduction:\n"
                + "<<<\n" + tail + "\n>>>\n"
                + "Then finish the remaining blocks, the COMMIT line and === DONE === as specified.";
    }

    /**
     * @param problems  what the pre-commit check found (may be null)
     * @param current   the changes as they stand
     * @param originals repository content, shown for files whose PATCH did not apply
     * @param ciReport  failure report of the repository's workflow after a commit (may be null)
     */
    static String fixPrompt(String request, List<Problem> problems, List<Change> current,
                            Map<String, String> originals, String ciReport) {
        return fixPrompt(request, problems, current, originals, ciReport, null);
    }

    /** @param justRead repository content of files the model changed without having seen them */
    static String fixPrompt(String request, List<Problem> problems, List<Change> current,
                            Map<String, String> originals, String ciReport, Map<String, String> justRead) {
        StringBuilder sb = new StringBuilder();
        boolean ci = ciReport != null && !ciReport.isEmpty();
        if (ci) {
            sb.append("The changes were committed and the repository's own build/tests then FAILED. ")
                    .append("Read the report, find the real cause and fix it.\n\nFailure report:\n").append(ciReport).append('\n');
        }
        Map<String, String> why = new HashMap<>();
        if (problems != null && !problems.isEmpty()) {
            sb.append("A check of your changes before committing found these problems:\n")
                    .append(problemsText(problems)).append('\n');
            for (Problem p : problems) why.put(p.path, p.code);
        }
        sb.append("Original request:\n").append(request).append("\n\nThe files as they are now")
                .append(ci ? " in the repository" : " with your changes applied").append(":\n");
        int budget = MAX_READ_CHARS;
        for (Change c : current) {
            if (c.delete) continue;
            if (!ci && !why.isEmpty() && !why.containsKey(c.path)) continue;
            String shown = c.content;
            // A PATCH that did not apply left the file as it is in the repository.
            if (c.error != null && originals != null && originals.get(c.path) != null) shown = originals.get(c.path);
            if (shown == null || shown.isEmpty()) continue;
            if (c.copyFrom != null && c.error == null) {
                sb.append("\n(").append(c.path).append(" is a copy of ").append(c.copyFrom).append(")\n");
                continue;
            }
            if (shown.length() > budget) {
                sb.append("\n(").append(c.path).append(" is not shown again: too large)\n");
                continue;
            }
            budget -= shown.length();
            sb.append("\n--- ").append(c.path).append(" ---\n").append(shown);
            if (!shown.endsWith("\n")) sb.append('\n');
            sb.append("--- END OF ").append(c.path).append(" ---\n");
        }
        if (justRead != null && !justRead.isEmpty()) {
            sb.append("\nYou changed these files without having seen them. This is what the repository holds; "
                    + "redo your change to each of them on top of this content so nothing that must stay is lost:\n");
            for (Map.Entry<String, String> e : justRead.entrySet()) {
                if (e.getValue().length() > budget) {
                    sb.append("\n(").append(e.getKey()).append(" is too large to show; do not change it)\n");
                    continue;
                }
                budget -= e.getValue().length();
                sb.append("\n--- CURRENT REPOSITORY CONTENT OF ").append(e.getKey()).append(" ---\n").append(e.getValue());
                if (!e.getValue().endsWith("\n")) sb.append('\n');
                sb.append("--- END OF ").append(e.getKey()).append(" ---\n");
            }
        }
        sb.append("\nSend the corrections in the same format (FILE, PATCH against the content shown above, DELETE, "
                + "COPY, then the COMMIT line and === DONE ===). Send only what needs a correction.");
        return sb.toString();
    }
}
