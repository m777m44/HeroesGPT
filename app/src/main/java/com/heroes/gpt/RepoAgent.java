package com.heroes.gpt;

import android.content.Context;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Edits a linked GitHub repository from one chat request:
 * read the tree, choose and read the files, write the changes, check them (and send problems back
 * to the model), commit once, then watch the repository's own workflows and repair a failure.
 *
 * Runs on a worker thread. Stops when {@link Api#CANCEL} is set.
 */
final class RepoAgent {

    static final int MAX_REVIEW_ROUNDS = 3;
    static final int MAX_HEAL_ROUNDS = 2;
    static final int MAX_CONTINUATIONS = 6;
    private static final long CI_APPEAR_MS = 45_000L;
    private static final long CI_WAIT_MS = 12 * 60_000L;

    interface Listener {
        /** A step started. {@code titles} are the step names in the user's language. */
        void onStep(String[] titles, int active);
        /** Short progress line for the chat bubble and the notification. */
        void onStatus(String text);
    }

    static final class Result {
        boolean ok;
        boolean stopped;
        /** True when the model answered without changing files. */
        boolean answerOnly;
        String markdown = "";
        String meta = "";
        String commitUrl = "";
        /** Steps finished (for the plan card). */
        int stepsDone;
    }

    private RepoAgent() {}

    static boolean isLinked(Context c) {
        String repo = Stores.setting(c, "gh_repo");
        String mode = Stores.setting(c, "plg_repo_mode");
        return repo.contains("/") && "upgrade".equals(mode) && !OAuthClient.token(c, "github").isEmpty();
    }

    static String linkedRepo(Context c) { return Stores.setting(c, "gh_repo"); }

    static boolean ciWatch(Context c) { return !"off".equals(Stores.setting(c, "repo_ci_watch")); }

    static String[] stepTitles(boolean ar, boolean watch) {
        List<String> t = new ArrayList<>();
        t.add(ar ? "قراءة شجرة المستودع" : "Read the repository tree");
        t.add(ar ? "اختيار الملفات وقراءتها" : "Choose and read the files");
        t.add(ar ? "كتابة التعديلات" : "Write the changes");
        t.add(ar ? "مراجعة ذاتية وتصحيح" : "Self-review and correct");
        t.add(ar ? "الحفظ في \u2066GitHub (commit)\u2069" : "Commit to GitHub");
        if (watch) t.add(ar ? "مراقبة البناء وإصلاحه" : "Watch the build and repair it");
        return t.toArray(new String[0]);
    }

    private static final class Stopped extends Exception { }

    private static final class Failed extends Exception {
        Failed(String m) { super(m); }
    }

    private static final HeroesAgentsEngine.Callbacks NO_CB = new HeroesAgentsEngine.Callbacks() {
        @Override public void onStage(String s, String d, String g) { }
        @Override public void onAgentRelay(String a, String b, String r) { }
        @Override public void onStreamPreview(String m) { }
        @Override public void onComplete(String a, String b, HeroesAgentsEngine.EvaluationReport r, String m) { }
        @Override public void onError(String a, String b) { }
    };

    private static void checkStop() throws Stopped {
        if (Api.CANCEL.get()) throw new Stopped();
    }

    private static void sleep(long ms) throws Stopped {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            checkStop();
            try { Thread.sleep(250); } catch (InterruptedException e) { throw new Stopped(); }
        }
    }

    /** One model call. A reply that was cut off mid-stream is returned as far as it got. */
    private static String ask(Context ctx, String provider, String system, String prompt,
                              Api.Live live, String[] badge) throws Stopped, Failed {
        checkStop();
        HeroesAgentsEngine.RelayCallResult r = HeroesAgentsEngine.callWithAutoRelay(
                ctx, provider, null, system, prompt, 0, live, NO_CB);
        if (r.text != null && !r.text.trim().isEmpty()) {
            if (badge != null && r.slot != null) badge[0] = r.slot.badge;
            return r.text;
        }
        checkStop();
        if (r.partialText != null && (r.partialText.contains(RepoEdits.FILE_OPEN)
                || r.partialText.contains(RepoEdits.PATCH_OPEN))) {
            if (badge != null && r.partialSlot != null) badge[0] = r.partialSlot.badge;
            return r.partialText;
        }
        throw new Failed(r.failureMessage(AppLocale.isArabic(ctx)));
    }

    static Result run(final Context ctx, final String repo, final String request, final String provider,
                      final Listener listener) {
        return run(ctx, repo, null, request, provider, listener);
    }

    /** A word that stands for one repository in the lesson book. */
    static String repoTag(String repo) {
        return RepoEdits.repoTag(repo);
    }

    /** @param branch the branch to edit, or null for the repository's default branch */
    static Result run(final Context ctx, final String repo, final String branch, final String request,
                      final String provider, final Listener listener) {
        final boolean ar = AppLocale.isArabic(ctx);
        final boolean watch = ciWatch(ctx);
        final String[] titles = stepTitles(ar, watch);
        final Result res = new Result();
        final String token = OAuthClient.token(ctx, "github");
        final String[] badge = {"HEROES AGENTS"};
        final StringBuilder notes = new StringBuilder();
        int step = 0;
        try {
            // 1) tree
            listener.onStep(titles, step);
            listener.onStatus(ar ? "أقرأ ملفات " + repo + "…" : "Reading the files of " + repo + "…");
            checkStop();
            final Github.Tree tree = Github.tree(token, repo, branch);
            final Map<String, Long> sizes = new LinkedHashMap<>();
            final Map<String, String> shas = new LinkedHashMap<>();
            final Map<String, String> modes = new HashMap<>();
            for (Github.GFile f : tree.files) {
                // folders, symbolic links and submodules are not editable text
                if (!"file".equals(f.type)) continue;
                sizes.put(f.path, f.size);
                shas.put(f.path, f.sha);
                modes.put(f.path, f.mode);
            }
            final Set<String> treePaths = new HashSet<>(sizes.keySet());
            final String listing = RepoEdits.compactTree(sizes, request, 14_000);
            res.stepsDone = ++step;

            // 2) choose + read
            listener.onStep(titles, step);
            // Files with the same blob are read once and shown once ("identical copies").
            final Map<String, List<String>> sameBlob = new LinkedHashMap<>();
            List<String> editable = new ArrayList<>();
            long editableChars = 0;
            for (Map.Entry<String, Long> e : sizes.entrySet()) {
                if (!RepoEdits.isEditable(e.getKey(), e.getValue())) continue;
                String sha = shas.get(e.getKey());
                String key = sha == null || sha.isEmpty() ? "path:" + e.getKey() : sha;
                List<String> l = sameBlob.get(key);
                if (l == null) {
                    sameBlob.put(key, l = new ArrayList<>());
                    editable.add(e.getKey());
                    editableChars += e.getValue();
                }
                l.add(e.getKey());
            }
            List<String> picks = new ArrayList<>();
            if (editable.size() <= RepoEdits.MAX_READ_FILES && editableChars <= RepoEdits.MAX_READ_CHARS) {
                picks.addAll(editable);
            } else if (!editable.isEmpty()) {
                listener.onStatus(ar ? "أختار الملفات التي يحتاجها التعديل (" + sizes.size() + " ملف)…"
                        : "Choosing the files this change needs (" + sizes.size() + " files)…");
                try {
                    // What worked in this repository before helps to choose the files now.
                    String known = Lessons.block(ctx, request + " " + repoTag(repo), 4);
                    String sel = ask(ctx, provider, RepoEdits.selectSystem(),
                            RepoEdits.selectPrompt(repo, listing, request)
                                    + (known.isEmpty() ? "" : "\n\n" + known), null, null);
                    picks = RepoEdits.parseReadList(sel, treePaths, RepoEdits.MAX_READ_FILES);
                } catch (Failed ignored) { }
                if (picks.isEmpty()) picks = RepoEdits.fallbackPicks(sizes, request, 8);
            }
            List<String> unique = new ArrayList<>();
            Set<String> seenBlobs = new HashSet<>();
            for (String p : picks) {
                String sha = shas.get(p);
                if (sha == null || sha.isEmpty() || seenBlobs.add(sha)) unique.add(p);
            }
            final Map<String, String> shown = new LinkedHashMap<>();
            final List<String> skipped = new ArrayList<>();
            readFiles(ctx, token, repo, unique, sizes, shas, shown, skipped, listener, ar);
            final Map<String, String> originals = new LinkedHashMap<>();
            final Map<String, List<String>> copies = new LinkedHashMap<>();
            for (Map.Entry<String, String> e : shown.entrySet()) {
                originals.put(e.getKey(), e.getValue());
                String sha = shas.get(e.getKey());
                List<String> group = sha == null || sha.isEmpty() ? null : sameBlob.get(sha);
                if (group == null || group.size() < 2) continue;
                List<String> others = new ArrayList<>();
                for (String other : group) {
                    if (other.equals(e.getKey())) continue;
                    others.add(other);
                    originals.put(other, e.getValue());
                }
                copies.put(e.getKey(), others);
            }
            res.stepsDone = ++step;

            // 3) write
            listener.onStep(titles, step);
            String lessonContext = request + " " + extensions(originals.keySet()) + " " + repoTag(repo);
            String lessons = Lessons.block(ctx, lessonContext, 6);
            String system = RepoEdits.editSystem(lessons);
            String prompt = RepoEdits.editPrompt(repo, tree.branch, listing, shown, copies, skipped, request);
            String reply = askComplete(ctx, provider, system, prompt, listener, ar, badge);
            RepoEdits.Parsed parsed = RepoEdits.parse(reply);
            List<RepoEdits.Change> changes = cleaned(RepoEdits.resolve(null, parsed.changes, originals),
                    originals, treePaths);
            String commitMessage = parsed.commitMessage;
            if (changes.isEmpty()) {
                res.ok = true;
                res.answerOnly = true;
                String answer = parsed.answer.isEmpty() ? reply.trim() : parsed.answer;
                if (answer.contains(RepoEdits.FILE_OPEN) || answer.isEmpty()) {
                    answer = ar ? "لم ينتج عن الطلب أي تغيير في الملفات: المحتوى المطلوب موجود بالفعل."
                            : "The request produced no change to the files: they already have that content.";
                }
                res.markdown = answer;
                res.meta = "GitHub · " + repo + " · " + badge[0];
                return res;
            }
            res.stepsDone = ++step;

            // 4) self-review: check, send problems back, check again
            listener.onStep(titles, step);
            final Reader reader = paths -> {
                Map<String, String> got = new LinkedHashMap<>();
                readFiles(ctx, token, repo, paths, sizes, shas, got, new ArrayList<String>(), listener, ar);
                return got;
            };
            changes = review(ctx, provider, system, request, changes, originals, treePaths, reader, listener, ar,
                    notes);
            res.stepsDone = ++step;

            // 5) commit
            listener.onStep(titles, step);
            listener.onStatus(ar ? "أحفظ " + changes.size() + " ملف في GitHub…"
                    : "Committing " + changes.size() + " file(s) to GitHub…");
            checkStop();
            Github.CommitResult commit = commit(token, repo, tree.branch, changes, treePaths, modes,
                    commitMessage, request);
            String firstSha = commit.commitSha;
            String lastSha = commit.commitSha;
            res.commitUrl = Github.commitUrl(repo, lastSha);
            res.stepsDone = ++step;
            for (RepoEdits.Change c : changes) {
                if (c.delete) treePaths.remove(c.path); else treePaths.add(c.path);
            }

            // 6) watch the repository's own workflows; repair a failure
            String ciLine = "";
            final Map<String, String> before = new LinkedHashMap<>(originals);
            if (watch) {
                listener.onStep(titles, step);
                int heals = 0;
                String healedError = "";
                while (true) {
                    CiOutcome ci = waitForCi(token, repo, lastSha, tree.commitSha, listener, ar);
                    if (ci.state != CiOutcome.FAILED) {
                        ciLine = ci.line(ar, heals);
                        if (ci.state == CiOutcome.PASSED && heals > 0) {
                            // A lesson needs a cause; "exit code 1" teaches nothing.
                            if (!RepoEdits.isGenericFailure(healedError)) {
                                Lessons.add(ctx, LessonBook.FIX, extensions(pathsOf(changes)) + " ci",
                                        "A build failed after an edit with: " + healedError
                                                + " — check for this before committing.");
                            }
                        }
                        if (ci.state == CiOutcome.PASSED || ci.state == CiOutcome.NONE
                                || ci.state == CiOutcome.PREEXISTING) res.stepsDone = step + 1;
                        break;
                    }
                    if (heals >= MAX_HEAL_ROUNDS) {
                        ciLine = ci.line(ar, heals);
                        break;
                    }
                    heals++;
                    listener.onStatus(ar ? "فشل البناء بعد الحفظ. أحلّل السجل وأصلح (محاولة " + heals + "/" + MAX_HEAL_ROUNDS + ")…"
                            : "The build failed after the commit. Reading the log and repairing (attempt " + heals + "/" + MAX_HEAL_ROUNDS + ")…");
                    String report = Github.failureReport(token, repo, ci.failedRunId, 9000);
                    String remembered = RepoEdits.firstErrorLine(report);
                    // Files named by the failure that were not part of the change are read too.
                    List<String> extra = new ArrayList<>();
                    for (String p : treePaths) {
                        if (extra.size() >= 4) break;
                        if (!originals.containsKey(p) && !hasPath(changes, p) && report.contains(p)
                                && RepoEdits.isEditable(p, sizes.containsKey(p) ? sizes.get(p) : 0)) extra.add(p);
                    }
                    Map<String, String> extraContent = new LinkedHashMap<>();
                    if (!extra.isEmpty()) {
                        readFiles(ctx, token, repo, extra, sizes, shas, extraContent, new ArrayList<String>(), listener, ar);
                        originals.putAll(extraContent);
                    }
                    List<RepoEdits.Change> inRepo = new ArrayList<>(changes);
                    for (Map.Entry<String, String> e : extraContent.entrySet()) {
                        RepoEdits.Change c = new RepoEdits.Change();
                        c.path = e.getKey();
                        c.content = e.getValue();
                        inRepo.add(c);
                    }
                    String fixReply = askComplete(ctx, provider, system,
                            RepoEdits.fixPrompt(request, null, inRepo, originals, report), listener, ar, badge);
                    RepoEdits.Parsed fixParsed = RepoEdits.parse(fixReply);
                    // After the first commit every committed file counts as read.
                    for (RepoEdits.Change c : changes) if (!c.delete) originals.put(c.path, c.content);
                    List<RepoEdits.Change> fix = cleaned(RepoEdits.resolve(null, fixParsed.changes, originals),
                            originals, treePaths);
                    if (fix.isEmpty()) {
                        ciLine = ci.line(ar, heals);
                        break;
                    }
                    fix = review(ctx, provider, system, request, fix, originals, treePaths, reader, listener, ar,
                            notes);
                    checkStop();
                    Github.CommitResult again = commit(token, repo, tree.branch, fix, treePaths, modes,
                            fixParsed.commitMessage.isEmpty() ? "Fix the build after the previous change" : fixParsed.commitMessage,
                            request);
                    lastSha = again.commitSha;
                    res.commitUrl = Github.commitUrl(repo, lastSha);
                    changes = RepoEdits.resolve(changes, fix, originals);
                    for (RepoEdits.Change c : fix) {
                        if (c.delete) treePaths.remove(c.path); else treePaths.add(c.path);
                    }
                    notes.append(ar ? "🛠 إصلاح بعد فشل البناء: " : "🛠 Repair after a failed build: ")
                            .append(remembered.isEmpty() ? "-" : remembered).append('\n');
                    healedError = remembered;
                }
            }

            if (res.stepsDone >= titles.length) {
                // A change that went through: remember which files such a request touches here.
                StringBuilder touched = new StringBuilder();
                int n = 0;
                for (RepoEdits.Change c : changes) {
                    if (n++ >= 4) { touched.append(", …"); break; }
                    touched.append(n > 1 ? ", " : "").append(c.path);
                }
                String shortRequest = request.replaceAll("\\s+", " ").trim();
                if (shortRequest.length() > 80) shortRequest = shortRequest.substring(0, 80) + "…";
                Lessons.add(ctx, LessonBook.PATTERN, repoTag(repo),
                        "In " + repo + " the request \"" + shortRequest + "\" was done by changing " + touched + ".");
            }
            res.ok = true;
            res.markdown = successText(ar, repo, tree.branch, firstSha, lastSha, commitMessage, changes,
                    before, ciLine, notes.toString());
            res.meta = "GitHub · " + repo + " · " + badge[0];
            return res;
        } catch (Stopped s) {
            res.stopped = true;
            res.markdown = (ar ? "⏹ توقّف العمل." : "⏹ Stopped.")
                    + (res.commitUrl.isEmpty() ? (ar ? " لم يُحفظ شيء في المستودع." : " Nothing was committed.")
                    : (ar ? " آخر حفظ: " : " Last commit: ") + res.commitUrl);
            res.meta = "GitHub · " + repo;
            return res;
        } catch (Failed f) {
            res.markdown = "⚠️ " + f.getMessage()
                    + (res.commitUrl.isEmpty() ? "" : "\n\n" + (ar ? "آخر حفظ: " : "Last commit: ") + res.commitUrl);
            res.meta = "GitHub · " + repo;
            return res;
        } catch (Exception e) {
            String m = shortError(e);
            if (Api.CANCEL.get()) {
                res.stopped = true;
                res.markdown = ar ? "⏹ توقّف العمل." : "⏹ Stopped.";
            } else {
                res.markdown = (ar ? "⚠️ تعذّر إكمال التعديل على " + repo + ": " : "⚠️ Could not finish the change to " + repo + ": ")
                        + m + (res.commitUrl.isEmpty() ? "" : "\n\n" + (ar ? "آخر حفظ: " : "Last commit: ") + res.commitUrl);
            }
            res.meta = "GitHub · " + repo;
            return res;
        }
    }

    static String shortError(Throwable e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        m = m.replace('\n', ' ').trim();
        return m.length() > 300 ? m.substring(0, 300) + "…" : m;
    }

    private static boolean hasPath(List<RepoEdits.Change> changes, String path) {
        for (RepoEdits.Change c : changes) if (c.path.equals(path)) return true;
        return false;
    }

    private static List<String> pathsOf(List<RepoEdits.Change> changes) {
        List<String> out = new ArrayList<>();
        for (RepoEdits.Change c : changes) out.add(c.path);
        return out;
    }

    private static String extensions(Iterable<String> paths) {
        Set<String> out = new LinkedHashSet<>();
        for (String p : paths) {
            String e = RepoEdits.ext(p);
            if (!e.isEmpty()) out.add(e);
        }
        return String.join(" ", out);
    }

    private static void readFiles(Context ctx, final String token, final String repo, List<String> picks,
                                  Map<String, Long> sizes, final Map<String, String> shas,
                                  Map<String, String> into, List<String> skipped,
                                  Listener listener, boolean ar) throws Exception {
        List<String> toRead = new ArrayList<>();
        long budget = RepoEdits.MAX_READ_CHARS;
        for (String p : picks) {
            long size = sizes.containsKey(p) ? sizes.get(p) : 0;
            if (size > RepoEdits.MAX_FILE_CHARS || size > budget || RepoEdits.isBinary(p)) {
                skipped.add(p);
                continue;
            }
            budget -= size;
            toRead.add(p);
        }
        if (toRead.isEmpty()) return;
        listener.onStatus(ar ? "أقرأ " + toRead.size() + " ملف من المستودع…" : "Reading " + toRead.size() + " file(s)…");
        final Map<String, String> got = new ConcurrentHashMap<>();
        final Map<String, Exception> failed = new ConcurrentHashMap<>();
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(4, toRead.size()));
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (final String p : toRead) {
                futures.add(pool.submit(() -> {
                    try {
                        String sha = shas.get(p);
                        got.put(p, sha == null || sha.isEmpty()
                                ? Github.fileContent(token, repo, p) : Github.blobText(token, repo, sha));
                    } catch (Exception e) {
                        failed.put(p, e);
                    }
                }));
            }
            for (Future<?> f : futures) f.get();
        } finally {
            pool.shutdown();
        }
        checkStop();
        if (got.isEmpty() && !failed.isEmpty()) throw failed.values().iterator().next();
        for (String p : toRead) {
            String text = got.get(p);
            if (text == null || text.indexOf('\u0000') >= 0) skipped.add(p);
            else into.put(p, text);
        }
    }

    /** Asks for the edit and keeps asking for the rest while the reply is cut off mid-file. */
    private static String askComplete(Context ctx, String provider, String system, String prompt,
                                      final Listener listener, final boolean ar, String[] badge)
            throws Stopped, Failed {
        final String[] soFar = {""};
        final long[] lastTick = {0};
        Api.Live live = (header, partial) -> {
            long now = System.currentTimeMillis();
            if (partial == null || now - lastTick[0] < 400) return;
            lastTick[0] = now;
            listener.onStatus(writingStatus(soFar[0] + partial, ar));
        };
        listener.onStatus(ar ? "أكتب التعديلات…" : "Writing the changes…");
        String reply = ask(ctx, provider, system, prompt, live, badge);
        for (int i = 0; i < MAX_CONTINUATIONS; i++) {
            RepoEdits.Parsed p = RepoEdits.parse(reply);
            if (!p.cutOff()) break;
            soFar[0] = reply;
            String tail = reply.length() > 700 ? reply.substring(reply.length() - 700) : reply;
            String more = ask(ctx, provider, system,
                    prompt + "\n\n" + RepoEdits.continuePrompt(p.openPath, tail), live, null);
            String joined = RepoEdits.stitch(reply, more);
            if (joined.length() <= reply.length()) break;
            reply = joined;
        }
        return reply;
    }

    static String writingStatus(String partial, boolean ar) {
        RepoEdits.Parsed p = RepoEdits.parse(partial);
        int n = p.changes.size();
        String current = p.openPath != null ? p.openPath
                : (n > 0 ? p.changes.get(n - 1).path : "");
        if (n == 0) return ar ? "أكتب التعديلات…" : "Writing the changes…";
        return (ar ? "أكتب الملف " + n + ": " : "Writing file " + n + ": ") + current;
    }

    /** Drops unsafe, unchanged and impossible entries; keeps the rest for the checks. */
    private static List<RepoEdits.Change> cleaned(List<RepoEdits.Change> raw, Map<String, String> originals,
                                                  Set<String> treePaths) {
        List<RepoEdits.Change> out = new ArrayList<>();
        for (RepoEdits.Change c : raw) {
            if (c.path.isEmpty()) continue;
            if (c.delete) {
                if (treePaths.contains(c.path)) out.add(c);
                continue;
            }
            if (c.error != null) {
                out.add(c);
                continue;
            }
            String original = originals.get(c.path);
            if (original != null && same(original, c.content)) continue;
            if (original != null && original.contains("\r\n") && !c.content.contains("\r\n")) {
                c.content = c.content.replace("\n", "\r\n");
            }
            out.add(c);
        }
        return out;
    }

    private static boolean same(String a, String b) {
        return a.replace("\r\n", "\n").trim().equals(b.replace("\r\n", "\n").trim());
    }

    /**
     * The self-review loop: run the checks, send what failed back to the model, apply its
     * corrections and check again. Blocking problems that survive every round stop the commit.
     */
    /** Reads files of the repository that turned out to be needed after the first reading. */
    private interface Reader {
        Map<String, String> read(List<String> paths) throws Exception;
    }

    private static List<RepoEdits.Change> review(Context ctx, String provider, String system, String request,
                                                 List<RepoEdits.Change> changes, Map<String, String> originals,
                                                 Set<String> treePaths, Reader reader, Listener listener, boolean ar,
                                                 StringBuilder notes)
            throws Stopped, Failed {
        List<RepoEdits.Change> current = changes;
        Set<String> fixedCodes = new LinkedHashSet<>();
        for (int round = 1; ; round++) {
            checkStop();
            listener.onStatus(ar ? "أراجع " + current.size() + " ملف قبل الحفظ…"
                    : "Checking " + current.size() + " file(s) before committing…");
            List<RepoEdits.Problem> problems = RepoEdits.validate(current, originals, treePaths);

            // The model changed files it had not been given: read them now. A patch is retried on
            // the real content; a full replacement is shown next to it and asked about once.
            Map<String, String> justRead = new LinkedHashMap<>();
            List<String> unseen = new ArrayList<>();
            for (RepoEdits.Change c : current) {
                boolean notRead = c.pending != null;
                for (RepoEdits.Problem p : problems) if (p.path.equals(c.path) && "NOT_READ".equals(p.code)) notRead = true;
                if (notRead && treePaths.contains(c.path) && !originals.containsKey(c.path) && unseen.size() < 8) {
                    unseen.add(c.path);
                }
            }
            if (!unseen.isEmpty() && reader != null) {
                Map<String, String> got = null;
                try {
                    got = reader.read(unseen);
                } catch (Stopped s) {
                    throw s;
                } catch (Exception ignored) { }
                if (got != null && !got.isEmpty()) {
                    originals.putAll(got);
                    List<RepoEdits.Change> retry = new ArrayList<>();
                    for (RepoEdits.Change c : current) {
                        if (!got.containsKey(c.path)) continue;
                        if (c.pending != null) {
                            RepoEdits.Change again = new RepoEdits.Change();
                            again.path = c.path;
                            again.patch = c.pending;
                            retry.add(again);
                        } else {
                            justRead.put(c.path, got.get(c.path));
                        }
                    }
                    if (!retry.isEmpty()) current = RepoEdits.resolve(current, retry, originals);
                    problems = RepoEdits.validate(current, originals, treePaths);
                    for (String p : justRead.keySet()) {
                        problems.add(new RepoEdits.Problem(p, "NOT_READ", "was replaced without its current content "
                                + "having been read; that content is shown below", true));
                    }
                }
            }
            // Soft problems are only worth one question.
            List<RepoEdits.Problem> toSend = new ArrayList<>();
            for (RepoEdits.Problem p : problems) if (!p.soft || round == 1 || justRead.containsKey(p.path)) toSend.add(p);
            if (toSend.isEmpty()) {
                for (String code : fixedCodes) {
                    String[] parts = code.split(":", 2);
                    String rule = LessonBook.ruleFor(parts[0], parts.length > 1 ? parts[1] : "");
                    if (!rule.isEmpty()) Lessons.add(ctx, LessonBook.FIX, parts.length > 1 ? parts[1] : "", rule);
                }
                return current;
            }
            if (round > MAX_REVIEW_ROUNDS) {
                if (!RepoEdits.hasHard(problems)) return current;
                throw new Failed((ar ? "أوقفتُ الحفظ: بقيت مشاكل بعد " + MAX_REVIEW_ROUNDS + " محاولات تصحيح، ولم يُغيَّر شيء في المستودع:\n"
                        : "The commit was stopped: problems remained after " + MAX_REVIEW_ROUNDS
                        + " correction attempts, and nothing was changed in the repository:\n")
                        + RepoEdits.problemsText(problems));
            }
            for (RepoEdits.Problem p : toSend) fixedCodes.add(p.code + ":" + RepoEdits.ext(p.path));
            notes.append(ar ? "🔎 المراجعة الذاتية (جولة " + round + "): " : "🔎 Self-review (round " + round + "): ")
                    .append(toSend.size()).append(ar ? " مشكلة أُعيدت للتصحيح — " : " problem(s) sent back — ")
                    .append(toSend.get(0).path).append(' ').append(toSend.get(0).message).append('\n');
            listener.onStatus(ar ? "وجدتُ " + toSend.size() + " مشكلة. أصحّحها (جولة " + round + ")…"
                    : "Found " + toSend.size() + " problem(s). Correcting (round " + round + ")…");
            String reply = askComplete(ctx, provider, system,
                    RepoEdits.fixPrompt(request, toSend, current, originals, null, justRead), listener, ar, null);
            List<RepoEdits.Change> fix = cleanedKeepSame(RepoEdits.parse(reply).changes, treePaths);
            // A file with a bad path cannot be corrected under the same key: drop it.
            List<RepoEdits.Change> kept = new ArrayList<>();
            for (RepoEdits.Change c : current) if (RepoEdits.safePath(c.path)) kept.add(c);
            current = RepoEdits.resolve(kept, fix, originals);
            // A correction that returns a file to its current repository content is no change.
            List<RepoEdits.Change> real = new ArrayList<>();
            for (RepoEdits.Change c : current) {
                String original = originals.get(c.path);
                if (!c.delete && c.error == null && original != null && same(original, c.content)) continue;
                real.add(c);
            }
            current = real;
            if (current.isEmpty()) {
                throw new Failed(ar ? "بعد المراجعة لم يبقَ أي تغيير صالح للحفظ. لم يُغيَّر شيء في المستودع."
                        : "After the review no valid change was left to commit. Nothing was changed in the repository.");
            }
        }
    }

    private static List<RepoEdits.Change> cleanedKeepSame(List<RepoEdits.Change> raw, Set<String> treePaths) {
        List<RepoEdits.Change> out = new ArrayList<>();
        for (RepoEdits.Change c : raw) {
            if (c.path.isEmpty()) continue;
            if (c.delete && !treePaths.contains(c.path)) continue;
            out.add(c);
        }
        return out;
    }

    private static Github.CommitResult commit(String token, String repo, String branch,
                                              List<RepoEdits.Change> changes, Set<String> treePaths,
                                              Map<String, String> modes,
                                              String message, String request) throws Exception {
        List<Github.Entry> files = new ArrayList<>();
        List<String> deletes = new ArrayList<>();
        for (RepoEdits.Change c : changes) {
            if (c.delete) {
                if (treePaths.contains(c.path)) deletes.add(c.path);
            } else {
                Github.Entry e = new Github.Entry();
                e.path = c.path;
                e.content = c.content;
                // An executable script must stay executable: the Git API writes the mode it is given.
                String before = modes.get(c.path);
                if (before == null && c.copyFrom != null && !c.copyFrom.isEmpty()) before = modes.get(c.copyFrom);
                e.mode = RepoEdits.fileMode(before, c.content);
                modes.put(c.path, e.mode);
                files.add(e);
            }
        }
        String msg = message == null || message.trim().isEmpty()
                ? "Update " + (files.size() + deletes.size()) + " file(s)" : message.trim();
        String body = request.length() > 400 ? request.substring(0, 400) + "…" : request;
        return Github.commitChanges(token, repo, files, deletes, null,
                msg + "\n\nRequested in HeroesGPT: " + body, branch);
    }

    // ---- CI ----

    private static final class CiOutcome {
        static final int NONE = 0, PASSED = 1, FAILED = 2, RUNNING = 3, UNKNOWN = 4, PREEXISTING = 5;
        int state = NONE;
        long failedRunId;
        String name = "";
        String url = "";

        String line(boolean ar, int heals) {
            switch (state) {
                case PASSED:
                    return (ar ? "🧪 البناء على GitHub: ✅ نجح" : "🧪 Build on GitHub: ✅ passed")
                            + (heals > 0 ? (ar ? " بعد " + heals + " إصلاح تلقائي" : " after " + heals + " automatic repair(s)") : "")
                            + (url.isEmpty() ? "" : "\n" + url);
                case FAILED:
                    return (ar ? "🧪 البناء على GitHub: ❌ ما زال يفشل (" + name + ")"
                            : "🧪 Build on GitHub: ❌ still failing (" + name + ")")
                            + (heals > 0 ? (ar ? " بعد " + heals + " محاولة إصلاح" : " after " + heals + " repair attempt(s)") : "")
                            + (url.isEmpty() ? "" : "\n" + url);
                case PREEXISTING:
                    return (ar ? "🧪 البناء على GitHub: المسار «" + name + "» يفشل، وكان يفشل قبل هذا التعديل أيضًا، فلم أحاول إصلاحه. بقية المسارات نجحت."
                            : "🧪 Build on GitHub: the workflow \"" + name + "\" is failing, as it already was before this change, so no repair was attempted. The other workflows passed.")
                            + (url.isEmpty() ? "" : "\n" + url);
                case RUNNING:
                    return (ar ? "🧪 البناء على GitHub: ⏳ ما زال يعمل بعد 12 دقيقة" : "🧪 Build on GitHub: ⏳ still running after 12 minutes")
                            + (url.isEmpty() ? "" : "\n" + url);
                case UNKNOWN:
                    return ar ? "🧪 البناء على GitHub: تعذّرت قراءة حالته (قد لا يملك الرمز صلاحية Actions)."
                            : "🧪 Build on GitHub: its state could not be read (the token may lack the Actions permission).";
                default:
                    return ar ? "🧪 لم يبدأ أي مسار بناء (workflow) على GitHub لهذا الحفظ، فلم يُختبر التعديل آليًا."
                            : "🧪 No workflow started on GitHub for this commit, so the change was not tested automatically.";
            }
        }
    }

    private static CiOutcome waitForCi(String token, String repo, String sha, String baseSha,
                                       Listener listener, boolean ar) throws Stopped {
        CiOutcome out = new CiOutcome();
        long start = System.currentTimeMillis();
        List<Github.RunInfo> runs = new ArrayList<>();
        Set<String> baseFailing = null;
        int errors = 0;
        while (true) {
            checkStop();
            long waited = System.currentTimeMillis() - start;
            try {
                runs = Github.runsForCommit(token, repo, sha);
                errors = 0;
            } catch (Exception e) {
                if (++errors >= 3) { out.state = CiOutcome.UNKNOWN; return out; }
            }
            if (runs.isEmpty()) {
                if (waited > CI_APPEAR_MS) { out.state = errors > 0 ? CiOutcome.UNKNOWN : CiOutcome.NONE; return out; }
                listener.onStatus(ar ? "أنتظر بدء البناء على GitHub…" : "Waiting for the build to start on GitHub…");
                sleep(8000);
                continue;
            }
            boolean allDone = true;
            Github.RunInfo failed = null;
            Github.RunInfo oldFailure = null;
            Github.RunInfo any = runs.get(0);
            for (Github.RunInfo r : runs) {
                if (!"completed".equals(r.status)) { allDone = false; continue; }
                if (!("failure".equals(r.conclusion) || "startup_failure".equals(r.conclusion)
                        || "timed_out".equals(r.conclusion))) continue;
                // A workflow that was already red before this change is not ours to repair, and it
                // must not hide the result of the others.
                if (baseFailing == null) {
                    baseFailing = new HashSet<>();
                    if (baseSha != null && !baseSha.isEmpty() && !baseSha.equals(sha)) {
                        try {
                            for (Github.RunInfo b : Github.runsForCommit(token, repo, baseSha)) {
                                if ("failure".equals(b.conclusion) || "startup_failure".equals(b.conclusion)
                                        || "timed_out".equals(b.conclusion)) baseFailing.add(b.name);
                            }
                        } catch (Exception ignored) { }
                    }
                }
                if (baseFailing.contains(r.name)) {
                    if (oldFailure == null) oldFailure = r;
                } else if (failed == null) {
                    failed = r;
                }
            }
            if (failed != null) {
                out.name = failed.name;
                out.url = failed.url;
                out.failedRunId = failed.id;
                out.state = CiOutcome.FAILED;
                return out;
            }
            if (allDone) {
                if (oldFailure != null) {
                    out.state = CiOutcome.PREEXISTING;
                    out.name = oldFailure.name;
                    out.url = oldFailure.url;
                } else {
                    out.state = CiOutcome.PASSED;
                    out.url = any.url;
                }
                return out;
            }
            if (waited > CI_WAIT_MS) {
                out.state = CiOutcome.RUNNING;
                out.url = any.url;
                return out;
            }
            long sec = waited / 1000;
            listener.onStatus((ar ? "البناء يعمل على GitHub… " : "The build is running on GitHub… ")
                    + (sec / 60) + ":" + (sec % 60 < 10 ? "0" : "") + (sec % 60));
            sleep(15000);
        }
    }

    // ---- result text ----

    private static String successText(boolean ar, String repo, String branch, String firstSha, String lastSha,
                                      String message, List<RepoEdits.Change> changes,
                                      Map<String, String> originals, String ciLine, String notes) {
        StringBuilder sb = new StringBuilder();
        String shortSha = lastSha.length() > 7 ? lastSha.substring(0, 7) : lastSha;
        sb.append(ar ? "✅ **تم الحفظ في " : "✅ **Committed to ").append(repo).append("** (")
                .append(branch).append(")\n");
        if (message != null && !message.isEmpty()) sb.append("📝 ").append(message).append('\n');
        sb.append("🔗 ").append(Github.commitUrl(repo, lastSha)).append('\n');
        if (!firstSha.equals(lastSha)) {
            sb.append(ar ? "↩️ أول حفظ: " : "↩️ First commit: ").append(Github.commitUrl(repo, firstSha)).append('\n');
        }
        sb.append('\n').append(ar ? "**الملفات (" : "**Files (").append(changes.size()).append("):**\n");
        int shown = 0;
        for (RepoEdits.Change c : changes) {
            if (shown++ >= 40) {
                sb.append("… +").append(changes.size() - 40).append('\n');
                break;
            }
            String original = originals.get(c.path);
            if (c.delete) {
                sb.append("🗑 ").append(c.path).append('\n');
            } else if (original == null) {
                sb.append("➕ ").append(c.path).append(" · ").append(RepoEdits.countLines(c.content))
                        .append(ar ? " سطر" : " lines").append('\n');
            } else {
                sb.append("✏️ ").append(c.path).append(" · ").append(RepoEdits.countLines(original))
                        .append(" → ").append(RepoEdits.countLines(c.content)).append(ar ? " سطر" : " lines").append('\n');
            }
        }
        if (notes != null && !notes.trim().isEmpty()) sb.append('\n').append(notes.trim()).append('\n');
        if (ciLine != null && !ciLine.isEmpty()) sb.append('\n').append(ciLine).append('\n');
        sb.append('\n').append(ar ? "للتراجع: افتح الرابط على GitHub واختر Revert."
                : "To undo: open the link on GitHub and choose Revert.");
        return sb.toString();
    }
}
