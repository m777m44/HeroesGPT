package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

public class Github {

    public static final String API = "https://api.github.com";
    public static final String CONFIG_URL = "https://github.com/settings/tokens";

    public static class Repo {
        public String fullName;
        public String description;
        public boolean isPrivate;
        public long stars;
    }

    public static class GFile {
        public String name;
        public String path;
        public String type;
        public long size;
        public String sha = "";
        /** Git file mode from the tree listing ("100644", "100755", "120000" …); empty when unknown. */
        public String mode = "";
    }

    public static class Entry {
        public String path;
        public String content;
        // Optional raw bytes for SAF binary uploads; text entries continue using content.
        public byte[] bytes;
        /** Git file mode to write; null or empty means an ordinary file (100644). */
        public String mode;
    }

    public static class CommitResult {
        public int uploaded;
        public int deleted;
        public int failed;
        public final StringBuilder log = new StringBuilder();
        public String branch = "main";
        public String commitSha = "";
    }

    public static String validateToken(String token) throws Exception {
        JSONObject u = get("/user", token, 200);
        return u.optString("login", "");
    }

    public static List<Repo> myRepos(String token) throws Exception {
        List<Repo> out = new ArrayList<>();
        JSONArray a = getArrayPaged("/user/repos?sort=updated", token);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Repo r = new Repo();
            r.fullName = o.optString("full_name", "");
            r.description = o.optString("description", "");
            r.isPrivate = o.optBoolean("private", false);
            r.stars = o.optLong("stargazers_count", 0);
            if (!r.fullName.isEmpty()) out.add(r);
        }
        return out;
    }

    public static String createRepo(String token, String name, String desc, boolean priv) throws Exception {
        JSONObject body = new JSONObject();
        body.put("name", name);
        body.put("description", desc == null ? "" : desc);
        body.put("private", priv);
        body.put("auto_init", true);
        try {
            JSONObject o = safeObj(send("POST", "/user/repos", token, body.toString(), 201));
            return o.optString("full_name", "");
        } catch (HttpException e) {
            if (e.code == 422) {
                // "Repository creation failed" almost always means the name already exists on
                // this account (the API hides that in errors[], which friendly() drops).
                // Probe the repo directly and reuse it instead of failing the whole build.
                String login = validateToken(token);
                if (login != null && !login.isEmpty() && repoExists(token, login + "/" + name)) {
                    return login + "/" + name;
                }
                throw new HttpException(422, "تعذّر إنشاء المستودع \"" + name
                        + "\" — الاسم غير صالح أو محجوز على حسابك. جرّب اسمًا مختلفًا (أحرف إنجليزية وأرقام وشرطات فقط).");
            }
            throw e;
        }
    }

    /** True when GET /repos/{full} answers 200. */
    public static boolean repoExists(String token, String fullName) {
        try {
            getRaw("/repos/" + fullName, token);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** GET that must answer with a JSON array (folder listings, repository lists, run lists). */
    private static JSONArray getArray(String path, String token) throws Exception {
        HttpEntity e = getRaw(path, token);
        if (e.code >= 400) throw new HttpException(e.code, friendly(e.code, e.body));
        return parseArray(e.body);
    }

    private static GFile toFile(JSONObject o) {
        GFile f = new GFile();
        f.name = o.optString("name", "");
        f.path = o.optString("path", "");
        f.type = o.optString("type", "file");
        f.size = o.optLong("size", 0);
        f.sha = o.optString("sha", "");
        if (f.name.isEmpty() && !f.path.isEmpty()) f.name = f.path.substring(f.path.lastIndexOf('/') + 1);
        return f;
    }

    /**
     * Lists a path. GitHub answers with an array for a folder and with one object for a file;
     * both are returned as a list (a file path gives a list with that one file).
     */
    public static List<GFile> listPath(String token, String repo, String path) throws Exception {
        List<GFile> out = new ArrayList<>();
        String p = path == null || path.isEmpty() ? "" : "/" + encode(path);
        JSONArray a;
        try {
            a = getArray("/repos/" + repo + "/contents" + p + "?per_page=100", token);
        } catch (HttpException e) {
            if (e.code == 404) return out;
            throw e;
        }
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) out.add(toFile(o));
        }
        return out;
    }

    /** The whole file tree of a branch in one request. */
    public static class Tree {
        public final List<GFile> files = new ArrayList<>();
        public String branch = "main";
        public String commitSha = "";
        /** GitHub cut the listing (more than 100,000 entries or 7 MB). */
        public boolean truncated;
    }

    public static Tree tree(String token, String repo, String branchHint) throws Exception {
        Tree out = new Tree();
        out.branch = branchHint == null || branchHint.isEmpty() ? defaultBranch(token, repo) : branchHint;
        String[] ref;
        try {
            ref = getRef(token, repo, out.branch);
        } catch (HttpException e) {
            // 409 = the repository has no commits yet.
            if (e.code == 409 || e.code == 404) return out;
            throw e;
        }
        out.commitSha = ref[0];
        JSONObject t = get("/repos/" + repo + "/git/trees/" + ref[1] + "?recursive=1", token, 200);
        out.truncated = t.optBoolean("truncated", false);
        JSONArray a = t.optJSONArray("tree");
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            GFile f = new GFile();
            f.path = o.optString("path", "");
            f.name = f.path.substring(f.path.lastIndexOf('/') + 1);
            f.mode = o.optString("mode", "");
            String kind = o.optString("type", "");
            // A symbolic link or a submodule is not a file whose text can be edited.
            f.type = "tree".equals(kind) ? "dir"
                    : "commit".equals(kind) || "120000".equals(f.mode) || "160000".equals(f.mode) ? "link" : "file";
            f.size = o.optLong("size", 0);
            f.sha = o.optString("sha", "");
            if (!f.path.isEmpty()) out.files.add(f);
        }
        return out;
    }

    /** Text of a blob by its SHA; works for files of any size the API serves (up to 100 MB). */
    public static String blobText(String token, String repo, String sha) throws Exception {
        JSONObject o = get("/repos/" + repo + "/git/blobs/" + sha, token, 200);
        String b64 = o.optString("content", "");
        if (b64.isEmpty()) return "";
        return new String(Base64.getMimeDecoder().decode(b64), StandardCharsets.UTF_8);
    }

    public static String fileContent(String token, String repo, String path) throws Exception {
        HttpEntity e = getRaw("/repos/" + repo + "/contents/" + encode(path), token);
        if (e.code >= 400) throw new HttpException(e.code, friendly(e.code, e.body));
        String body = e.body == null ? "" : e.body.trim();
        if (body.startsWith("[")) throw new Exception(path + " is a folder, not a file");
        if (body.isEmpty()) return "";
        JSONObject o = new JSONObject(body);
        String b64 = o.optString("content", "");
        if (b64.isEmpty()) {
            // Files over 1 MB come without content: read the blob instead.
            String sha = o.optString("sha", "");
            if (o.optLong("size", 0) > 0 && !sha.isEmpty()) return blobText(token, repo, sha);
            return "";
        }
        return new String(Base64.getMimeDecoder().decode(b64), StandardCharsets.UTF_8);
    }

    public static String commitUrl(String repo, String sha) {
        return "https://github.com/" + repo + "/commit/" + sha;
    }

    // ---- GitHub Actions: result of the workflows that ran for one commit ----

    public static class RunInfo {
        public long id;
        public String name = "";
        /** queued | in_progress | completed */
        public String status = "";
        /** success | failure | cancelled | skipped | … (empty until completed) */
        public String conclusion = "";
        public String url = "";
    }

    public static List<RunInfo> runsForCommit(String token, String repo, String sha) throws Exception {
        List<RunInfo> out = new ArrayList<>();
        JSONObject o = get("/repos/" + repo + "/actions/runs?head_sha=" + sha + "&per_page=20", token, 200);
        JSONArray a = o.optJSONArray("workflow_runs");
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject r = a.optJSONObject(i);
            if (r == null) continue;
            RunInfo info = new RunInfo();
            info.id = r.optLong("id", 0);
            info.name = r.optString("name", "");
            info.status = r.optString("status", "");
            info.conclusion = r.isNull("conclusion") ? "" : r.optString("conclusion", "");
            info.url = r.optString("html_url", "");
            out.add(info);
        }
        return out;
    }

    /**
     * What failed in a workflow run: the failed jobs and steps, the error annotations and the
     * end of each failed job's log. Never throws; returns what could be read.
     */
    public static String failureReport(String token, String repo, long runId, int maxChars) {
        StringBuilder out = new StringBuilder();
        try {
            JSONObject o = get("/repos/" + repo + "/actions/runs/" + runId + "/jobs?filter=latest&per_page=30",
                    token, 200);
            JSONArray jobs = o.optJSONArray("jobs");
            int failedJobs = 0;
            for (int i = 0; jobs != null && i < jobs.length() && failedJobs < 3; i++) {
                JSONObject j = jobs.optJSONObject(i);
                if (j == null || !"failure".equals(j.optString("conclusion", ""))) continue;
                failedJobs++;
                long jobId = j.optLong("id", 0);
                out.append("JOB ").append(j.optString("name", "")).append(" failed\n");
                JSONArray steps = j.optJSONArray("steps");
                for (int s = 0; steps != null && s < steps.length(); s++) {
                    JSONObject st = steps.optJSONObject(s);
                    if (st != null && "failure".equals(st.optString("conclusion", ""))) {
                        out.append("  failed step: ").append(st.optString("name", "")).append('\n');
                    }
                }
                try {
                    JSONArray ann = getArray("/repos/" + repo + "/check-runs/" + jobId + "/annotations?per_page=30", token);
                    for (int k = 0; k < ann.length(); k++) {
                        JSONObject an = ann.optJSONObject(k);
                        if (an == null) continue;
                        String level = an.optString("annotation_level", "");
                        if (!"failure".equals(level) && !"warning".equals(level)) continue;
                        String file = an.optString("path", "");
                        // Runner notices (deprecated actions and the like) are not about the change.
                        if ("warning".equals(level) && (file.isEmpty() || file.startsWith(".github"))) continue;
                        out.append("  ").append(level).append(": ");
                        if (!file.isEmpty() && !file.startsWith(".github")) {
                            out.append(file).append(':').append(an.optInt("start_line", 0)).append(' ');
                        }
                        out.append(an.optString("message", "").trim()).append('\n');
                    }
                } catch (Exception ignored) { }
                String log = jobLogTail(token, repo, jobId, 6000);
                if (!log.isEmpty()) out.append("  log (end):\n").append(log).append('\n');
                else out.append("  (the job log could not be downloaded; only the lines above are known)\n");
            }
        } catch (Exception e) {
            out.append("(could not read the run details: ").append(shortErr(e)).append(")\n");
        }
        String text = out.toString();
        return text.length() > maxChars ? text.substring(text.length() - maxChars) : text;
    }

    /** End of a job log. The API redirects to a signed URL that must be read without the token. */
    private static String jobLogTail(String token, String repo, long jobId, int maxChars) {
        try {
            HttpURLConnection c = NetRoute.open(new URL(API + "/repos/" + repo
                    + "/actions/jobs/" + jobId + "/logs"));
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(false);
            req(token, c);
            int code = c.getResponseCode();
            String location = c.getHeaderField("Location");
            String body = code < 300 ? readStream(c.getInputStream()) : "";
            c.disconnect();
            if (code >= 300 && code < 400 && location != null && !location.isEmpty()) {
                HttpURLConnection d = NetRoute.open(new URL(location));
                d.setConnectTimeout(15000);
                d.setReadTimeout(45000);
                d.setRequestProperty("User-Agent", "HeroesGPT (Android)");
                if (d.getResponseCode() < 300) body = readStream(d.getInputStream());
                d.disconnect();
            }
            return RepoEdits.logTail(body, maxChars);
        } catch (Exception e) {
            return "";
        }
    }

    public static String defaultBranch(String token, String repo) {
        try {
            JSONObject o = get("/repos/" + repo, token, 200);
            String b = o.optString("default_branch", "main");
            return b == null || b.isEmpty() ? "main" : b;
        } catch (Exception e) {
            return "main";
        }
    }

    public static void putFile(String token, String repo, String path, String content,
                               String message, String branch) throws Exception {
        JSONObject body = new JSONObject();
        body.put("message", message == null || message.isEmpty()
                ? "HeroesGPT: " + path : message);
        body.put("content", Base64.getEncoder()
                .encodeToString(content.getBytes(StandardCharsets.UTF_8)));
        if (branch != null && !branch.isEmpty()) body.put("branch", branch);
        send("PUT", "/repos/" + repo + "/contents/" + encode(path), token, body.toString(), 0);
    }

    private static boolean softHttp(String msg) {
        return msg.contains("HTTP 500") || msg.contains("HTTP 502") || msg.contains("HTTP 503")
                || msg.contains("HTTP 504") || msg.contains("HTTP 409")
                || !msg.startsWith("HTTP ");
    }

    private static String createBlob(String token, String repo, byte[] content) throws Exception {
        return createBlob(token, repo, content, 4);
    }

    /** v30: a refusal that only means "slow down" is waited out (see {@link BulkUpload}). */
    private static String createBlob(String token, String repo, byte[] content, int maxAttempts) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            try {
                JSONObject body = new JSONObject();
                body.put("content", Base64.getEncoder().encodeToString(content));
                body.put("encoding", "base64");
                JSONObject o = new JSONObject(sendNoretry("POST", "/repos/" + repo + "/git/blobs",
                        token, body.toString()));
                String sha = o.optString("sha", "");
                if (sha.isEmpty()) throw new Exception("GitHub returned an empty blob SHA");
                return sha;
            } catch (HttpException e) {
                last = e;
                long wait = BulkUpload.retryDelayMs(e.code, e.raw, attempt, maxAttempts);
                if (wait < 0) throw e;
                try { Thread.sleep(wait); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); throw e; }
            } catch (Exception e) {
                last = e;
                long wait = BulkUpload.retryDelayMs(0, "", attempt, maxAttempts);
                if (wait < 0) break;
                try { Thread.sleep(wait); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); throw e; }
            }
        }
        throw last == null ? new Exception("blob failed") : last;
    }

    private static String digest(byte[] content) {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(content);
            StringBuilder sb = new StringBuilder(d.length * 2 + 12);
            for (byte b : d) sb.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
            return sb.append(':').append(content.length).toString();
        } catch (Exception e) {
            return "len" + content.length + ":" + java.util.Arrays.hashCode(content);
        }
    }

    private static String[] getRef(String token, String repo, String branch) throws Exception {
        HttpEntity ref = getRaw("/repos/" + repo + "/git/ref/heads/" + encode(branch), token);
        if (ref.code >= 400) throw new HttpException(ref.code, friendly(ref.code, ref.body));
        JSONObject refObj = safeObj(ref.body).optJSONObject("object");
        String commitSha = refObj == null ? "" : refObj.optString("sha", "");
        if (commitSha.isEmpty()) throw new Exception("GitHub returned an empty branch commit SHA");
        HttpEntity commit = getRaw("/repos/" + repo + "/git/commits/" + commitSha, token);
        if (commit.code >= 400) throw new HttpException(commit.code, friendly(commit.code, commit.body));
        JSONObject tree = safeObj(commit.body).optJSONObject("tree");
        String treeSha = tree == null ? "" : tree.optString("sha", "");
        if (treeSha.isEmpty()) throw new Exception("GitHub returned an empty base tree SHA");
        return new String[]{commitSha, treeSha};
    }

    public static CommitResult commitAll(String token, String repo, List<Entry> files,
                                         String prefix, String message, String branchHint)
            throws Exception {
        if (files == null || files.isEmpty()) throw new Exception("لا توجد ملفات للرفع");
        return commitChanges(token, repo, files, null, prefix, message, branchHint);
    }

    /** Marker message of the exception thrown when a commit would change nothing. */
    public static final String NO_CHANGES = "NO_CHANGES";

    /**
     * One commit that adds or replaces {@code files} and removes {@code deletes}.
     * Paths in {@code deletes} must exist on the branch.
     */
    public static CommitResult commitChanges(String token, String repo, List<Entry> files,
                                             List<String> deletes, String prefix, String message,
                                             String branchHint) throws Exception {
        return commitChanges(token, repo, files, deletes, prefix, message, branchHint, null);
    }

    /**
     * v30: the same commit with progress reports, for projects of hundreds of files. Equal
     * contents are uploaded once, the number of parallel uploads follows the project size and
     * rate-limit refusals are waited out.
     */
    public static CommitResult commitChanges(String token, String repo, List<Entry> files,
                                             List<String> deletes, String prefix, String message,
                                             String branchHint, final BulkUpload.Progress progress)
            throws Exception {
        if (files == null) files = new ArrayList<>();
        if (files.isEmpty() && (deletes == null || deletes.isEmpty())) {
            throw new Exception("لا توجد ملفات للرفع");
        }
        CommitResult out = new CommitResult();
        out.branch = branchHint == null || branchHint.isEmpty()
                ? defaultBranch(token, repo) : branchHint;

        Map<String, byte[]> contents = new HashMap<>();
        Map<String, String> modes = new HashMap<>();
        List<String> order = new ArrayList<>();
        for (Entry e : files) {
            if (e == null || e.path == null || (e.content == null && e.bytes == null)) throw new Exception("Invalid upload entry");
            String path = (prefix == null || prefix.isEmpty() ? "" : prefix + "/") + e.path;
            if (path.startsWith("/")
                    || path.contains("../") || path.contains("//") || path.endsWith("/"))
                throw new Exception("Invalid upload path: " + path);
            if (contents.containsKey(path)) throw new Exception("Duplicate upload path: " + path);
            order.add(path);
            contents.put(path, e.bytes != null ? e.bytes : e.content.getBytes(StandardCharsets.UTF_8));
            modes.put(path, "100755".equals(e.mode) ? "100755" : "100644");
        }

        final int total = order.size();
        final AtomicInteger blobDone = new AtomicInteger();
        final Map<String, String> shas = new ConcurrentHashMap<>();
        final Map<String, Exception> blobFail = new ConcurrentHashMap<>();
        final int attempts = BulkUpload.maxAttempts(total);
        // Equal contents share one blob: group the paths by a digest of their bytes.
        final Map<String, List<String>> sameContent = new java.util.LinkedHashMap<>();
        for (String path : order) {
            String digest = digest(contents.get(path));
            List<String> group = sameContent.get(digest);
            if (group == null) {
                group = new ArrayList<>();
                sameContent.put(digest, group);
            }
            group.add(path);
        }
        ExecutorService pool = Executors.newFixedThreadPool(BulkUpload.workers(sameContent.size()));
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (final List<String> group : sameContent.values()) {
                futures.add(pool.submit(() -> {
                    try {
                        String sha = createBlob(token, repo, contents.get(group.get(0)), attempts);
                        for (String path : group) shas.put(path, sha);
                        int done = blobDone.addAndGet(group.size());
                        if (progress != null && BulkUpload.shouldReport(done, total)) {
                            try { progress.done(done, total); } catch (Throwable ignored) { }
                        }
                    } catch (Exception ex) {
                        for (String path : group) blobFail.put(path, ex);
                    }
                }));
            }
            for (Future<?> f : futures) f.get();
        } finally {
            pool.shutdown();
        }

        for (String path : order) {
            Exception ex = blobFail.get(path);
            if (ex != null) {
                out.failed++;
                out.log.append("✗ ").append(path).append(" — ").append(shortErr(ex)).append('\n');
            }
        }
        if (!blobFail.isEmpty() || shas.size() != total) {
            throw new Exception("Upload aborted; no commit was made. " + out.log.toString());
        }

        String commitMsg = message == null || message.isEmpty()
                ? "HeroesGPT: upload " + shas.size() + " files"
                : message;

        for (int attempt = 0; attempt < 4; attempt++) {
            String baseSha;
            String baseTree;
            String[] ref = getRef(token, repo, out.branch);
            baseSha = ref[0];
            baseTree = ref[1];

            JSONArray treeArr = new JSONArray();
            for (String path : order) {
                JSONObject t = new JSONObject();
                t.put("path", path);
                t.put("mode", modes.get(path));
                t.put("type", "blob");
                t.put("sha", shas.get(path));
                treeArr.put(t);
            }
            out.deleted = 0;
            if (deletes != null) {
                for (String path : deletes) {
                    if (path == null || path.isEmpty() || contents.containsKey(path)) continue;
                    JSONObject t = new JSONObject();
                    t.put("path", path);
                    t.put("mode", "100644");
                    t.put("type", "blob");
                    t.put("sha", JSONObject.NULL);
                    treeArr.put(t);
                    out.deleted++;
                }
            }
            try {
                JSONObject treeBody = new JSONObject();
                if (!baseTree.isEmpty()) treeBody.put("base_tree", baseTree);
                treeBody.put("tree", treeArr);
                HttpEntity treeRes = postJson(token, repo, "/git/trees", treeBody);
                String treeSha = new JSONObject(treeRes.body).optString("sha", "");
                if (!treeSha.isEmpty() && treeSha.equals(baseTree)) throw new Exception(NO_CHANGES);

                JSONObject cBody = new JSONObject();
                cBody.put("message", commitMsg);
                cBody.put("tree", treeSha);
                JSONArray parents = new JSONArray();
                parents.put(baseSha);
                cBody.put("parents", parents);
                HttpEntity cRes = postJson(token, repo, "/git/commits", cBody);
                String newSha = new JSONObject(cRes.body).optString("sha", "");

                JSONObject rBody = new JSONObject();
                rBody.put("sha", newSha);
                rBody.put("force", false);
                HttpEntity refRes = patchJson(token, repo,
                        "/git/refs/heads/" + encode(out.branch), rBody);
                if (refRes.code < 300) {
                    out.commitSha = newSha;
                    out.uploaded = shas.size();
                    out.log.insert(0, "✓ رُفِع " + shas.size() + " ملفًا في تحديث واحد إلى فرع "
                            + out.branch + "\n");
                    return out;
                }
                String m = String.valueOf(refRes.body);
                if (m.contains("not a fast forward") || m.contains("fast-forward")) {
                    if (attempt == 3) {
                        throw new Exception("المستودع يتغيّر أثناء الرفع — حاول مجددًا");
                    }
                    continue;
                }
                throw new HttpException(refRes.code, friendly(refRes.code, refRes.body));
            } catch (HttpException e) {
                throw e;
            }
        }
        throw new Exception("تعذر إتمام الرفع — المستودع مشغول، حاول مجددًا");
    }

    public static class HttpException extends Exception {
        public final int code;
        /** v30: the server's own answer, for telling a rate limit from a refusal. */
        public String raw = "";
        public HttpException(int code, String msg) {
            super(msg);
            this.code = code;
        }
    }

    public static class HttpEntity {
        public int code;
        public String body = "";
        /** v63: the RFC 5988 Link header (rel="next") for paginated list endpoints. */
        public String link = "";
    }

    private static HttpEntity getRaw(String path, String token) throws Exception {
        HttpURLConnection c = NetRoute.open(new URL(API + path));
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        req(token, c);
        c.setInstanceFollowRedirects(true);
        int code = c.getResponseCode();
        String body = readStream(code >= 400 ? c.getErrorStream() : c.getInputStream());
        String link = c.getHeaderField("Link");
        c.disconnect();
        HttpEntity e = new HttpEntity();
        e.code = code;
        e.body = body;
        e.link = link == null ? "" : link;
        return e;
    }

    /**
     * v52: parses any GitHub response body without throwing when the payload is a JSON
     * array (list endpoints) or malformed — the historic
     * "JSONArray cannot be converted to JSONObject" crash source.
     */
    private static JSONObject safeObj(String body) {
        try {
            if (body == null || body.trim().isEmpty()) return new JSONObject();
            Object v = new JSONTokener(body).nextValue();
            if (v instanceof JSONObject) return (JSONObject) v;
            // List endpoints answer with a JSON array — never crash converting it to an object.
            if (v instanceof JSONArray) return new JSONObject().put("_array", true).put("items", v);
            return new JSONObject();
        } catch (Throwable ignored) {
            return new JSONObject();
        }
    }

    /**
     * v63: parses any list answer without throwing — an array body becomes the array, a single
     * object body becomes a one-element array (GitHub answers that way for a file path), and
     * malformed JSON raises one clear error instead of the historic JSONArray/JSONObject crash.
     */
    private static JSONArray parseArray(String body) throws Exception {
        String t = body == null ? "" : body.trim();
        if (t.isEmpty()) return new JSONArray();
        Object v = new JSONTokener(t).nextValue();
        if (v instanceof JSONArray) return (JSONArray) v;
        if (v instanceof JSONObject) {
            JSONArray one = new JSONArray();
            one.put(v);
            return one;
        }
        throw new Exception("GitHub أعاد استجابة JSON غير صالحة — أعد المحاولة لاحقًا.");
    }

    /** Follows the {@code rel="next"} entry of an RFC 5988 Link header; "" when there is none. */
    private static String nextPage(String linkHeader) {
        if (linkHeader == null || linkHeader.isEmpty()) return "";
        for (String part : linkHeader.split(",")) {
            int semi = part.indexOf(';');
            if (semi < 0) continue;
            String urlPart = part.substring(0, semi).trim();
            if (!urlPart.startsWith("<") || !urlPart.endsWith(">")) continue;
            if (!part.substring(semi).contains("rel=\"next\"")) continue;
            String url = urlPart.substring(1, urlPart.length() - 1);
            try {
                // Absolute URL (api.github.com or a GHES host): keep only path + query so it
                // can be appended to API exactly like every other request path.
                URL u = new URL(url);
                if (u.getHost().equalsIgnoreCase(new URL(API).getHost())) return u.getFile();
                int q = url.indexOf("/api/v3/");
                if (q >= 0) return url.substring(q + "/api/v3".length());
            } catch (Exception ignored) { }
        }
        return "";
    }

    /**
     * Paginated list reader: {@code per_page=100} pages joined through the Link header, so a
     * big account or repository list is complete instead of silently cut at the first page.
     */
    private static JSONArray getArrayPaged(String path, String token) throws Exception {
        String sep = path.contains("?") ? "&" : "?";
        String next = path + sep + "per_page=100";
        JSONArray out = new JSONArray();
        for (int page = 0; page < 10 && !next.isEmpty(); page++) {
            HttpEntity e = getRaw(next, token);
            if (e.code >= 400) throw new HttpException(e.code, friendly(e.code, e.body));
            JSONArray chunk = parseArray(e.body);
            for (int i = 0; i < chunk.length(); i++) out.put(chunk.get(i));
            next = nextPage(e.link);
        }
        return out;
    }

    private static JSONObject get(String path, String token, int expected) throws Exception {
        HttpEntity e = getRaw(path, token);
        if (expected != 0 && e.code != expected && e.code < 400) {
            throw new Exception("HTTP " + e.code);
        }
        if (e.code >= 400) throw new HttpException(e.code, friendly(e.code, e.body));
        return safeObj(e.body);
    }

    private static String sendNoretry(String method, String path, String token, String body)
            throws Exception {
        HttpEntity e = httpEntity(method, path, token, body.toString());
        if (e.code >= 400) {
            HttpException ex = new HttpException(e.code, friendly(e.code, e.body));
            ex.raw = e.body == null ? "" : e.body;
            throw ex;
        }
        return e.body == null || e.body.isEmpty() ? "{}" : e.body;
    }

    private static HttpEntity postJson(String token, String repo, String sub, JSONObject body)
            throws Exception {
        HttpEntity e = httpEntity("POST", "/repos/" + repo + sub, token, body.toString());
        if (e.code >= 400) throw new HttpException(e.code, friendly(e.code, e.body));
        return e;
    }

    private static HttpEntity patchJson(String token, String repo, String sub, JSONObject body)
            throws Exception {
        return httpEntity("PATCH", "/repos/" + repo + sub, token, body.toString());
    }

    private static HttpEntity httpEntity(String method, String path, String token, String body)
            throws Exception {
        HttpURLConnection c = NetRoute.open(new URL(API + path));
        try {
            c.setRequestMethod(method);
        } catch (java.net.ProtocolException unsupported) {
            // An HTTP stack without PATCH: GitHub accepts the verb through this header on a POST.
            c.setRequestMethod("POST");
            c.setRequestProperty("X-HTTP-Method-Override", method);
        }
        c.setConnectTimeout(15000);
        c.setReadTimeout(120000);
        c.setDoOutput(true);
        req(token, c);
        OutputStream out = c.getOutputStream();
        out.write(body.getBytes(StandardCharsets.UTF_8));
        out.close();
        int code = c.getResponseCode();
        String res = readStream(code >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        HttpEntity e = new HttpEntity();
        e.code = code;
        e.body = res == null ? "" : res;
        return e;
    }

    private static String send(String method, String path, String token, String body,
                               int expected) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpEntity e;
            try {
                e = httpEntity(method, path, token, body);
            } catch (java.io.IOException network) {
                // A dropped connection must not fail a whole upload: retry with
                // exponential backoff when repeating the request is safe.
                if (attempt == 2 || !NetworkFailure.safeToRepeat(method, network)) throw network;
                last = network;
                try {
                    Thread.sleep(1000L << attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw network;
                }
                continue;
            }
            if (e.code < 400) return e.body == null || e.body.isEmpty() ? "{}" : e.body;
            Exception ex = new HttpException(e.code, friendly(e.code, e.body));
            if (e.code == 401 || e.code == 403 || e.code == 404 || e.code == 422) throw ex;
            if (e.code >= 500 || e.code == 409) {
                last = ex;
                try { Thread.sleep(800L * (attempt + 1)); } catch (InterruptedException ie) { }
                continue;
            }
            throw ex;
        }
        throw last == null ? new Exception("request failed") : last;
    }

    public static void openIssues(String token, String repo, String title, String bodyText)
            throws Exception {
        JSONObject b = new JSONObject();
        b.put("title", title);
        b.put("body", bodyText);
        send("POST", "/repos/" + repo + "/issues", token, b.toString(), 201);
    }

    public static void dispatchBuild(String token, String repo, String workflow, String ref)
            throws Exception {
        JSONObject b = new JSONObject();
        b.put("ref", ref);
        send("POST", "/repos/" + repo + "/actions/workflows/" + workflow + "/dispatches",
                token, b.toString(), 204);
    }

    // ===== v8.3 — مركز GitHub المطور: نجمة / Fork / فرع جديد / قائمة مستودعات كاملة =====

    /** كل المستودعات (ترقيم صفحات 100/صفحة — كما في GitHubClient.listRepos) */
    public static List<Repo> myReposAll(String token) throws Exception {
        List<Repo> out = new ArrayList<>();
        int page = 1;
        while (page <= 10) {
            HttpEntity e = getRaw("/user/repos?affiliation=owner,collaborator,organization_member&sort=updated&per_page=100&page=" + page, token);
            if (e.code >= 400) throw new HttpException(e.code, friendly(e.code, e.body));
            if (e.body.trim().isEmpty()) break;
            JSONArray a = new JSONArray(e.body);
            int added = 0;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Repo r = new Repo();
                r.fullName = o.optString("full_name", "");
                r.description = o.optString("description", "");
                r.isPrivate = o.optBoolean("private", false);
                r.stars = o.optLong("stargazers_count", 0);
                if (!r.fullName.isEmpty()) { out.add(r); added++; }
            }
            if (added < 100) break;
            page++;
        }
        return out;
    }

    /** هل المستودع مُنجَم من هذا الحساب؟ (204 = نعم) */
    public static boolean isStarred(String token, String repo) {
        try {
            HttpEntity e = getRaw("/user/starred/" + repo, token);
            return e.code == 204;
        } catch (Exception ex) {
            return false;
        }
    }

    /** وضع/إزالة النجمة */
    public static void setStar(String token, String repo, boolean star) throws Exception {
        HttpEntity e = httpEntity(star ? "PUT" : "DELETE", "/user/starred/" + repo, token, "{}");
        if (e.code >= 400) throw new HttpException(e.code, friendly(e.code, e.body));
    }

    /** إنشاء Fork — يعيد اسم المستودع الجديد */
    public static String fork(String token, String repo) throws Exception {
        String body = send("POST", "/repos/" + repo + "/forks", token, "{}", 202);
        try { return new JSONObject(body).optString("full_name", repo); }
        catch (Exception e) { return repo; }
    }

    /** إنشاء فرع جديد من فرع موجود (ref → sha → refs) كما في GitHubClient.createBranch */
    public static void createBranch(String token, String repo, String newBranch, String fromBranch)
            throws Exception {
        HttpEntity ref = getRaw("/repos/" + repo + "/git/ref/heads/" + encode(fromBranch), token);
        if (ref.code >= 400) throw new HttpException(ref.code, friendly(ref.code, ref.body));
        JSONObject ro = new JSONObject(ref.body.isEmpty() ? "{}" : ref.body);
        String sha = ro.optJSONObject("object") == null ? "" : ro.getJSONObject("object").optString("sha", "");
        if (sha.isEmpty()) throw new Exception("تعذّر قراءة sha للفرع " + fromBranch);
        JSONObject b = new JSONObject();
        b.put("ref", "refs/heads/" + newBranch);
        b.put("sha", sha);
        HttpEntity e = httpEntity("POST", "/repos/" + repo + "/git/refs", token, b.toString());
        if (e.code >= 400) throw new HttpException(e.code, friendly(e.code, e.body));
    }

    private static String encode(String path) {
        StringBuilder out = new StringBuilder();
        for (byte b : path.getBytes(StandardCharsets.UTF_8)) {
            int v = b & 255;
            if ((v >= 'a' && v <= 'z') || (v >= 'A' && v <= 'Z') ||
                    (v >= '0' && v <= '9') || v == '-' || v == '_' || v == '.' || v == '~' || v == '/') {
                out.append((char) v);
            } else {
                out.append('%').append("0123456789ABCDEF".charAt(v >>> 4)).append("0123456789ABCDEF".charAt(v & 15));
            }
        }
        return out.toString();
    }

    private static String shortErr(Exception e) {
        String m = e.getMessage() == null ? "خطأ" : e.getMessage();
        return m.length() > 120 ? m.substring(0, 120) : m;
    }

    private static void req(String token, HttpURLConnection c) {
        c.setRequestProperty("Authorization", "Bearer " + token);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("User-Agent", "HeroesGPT/6.2 (Android)");
    }

    private static String friendly(int code, String body) {
        String t = body == null ? "" : body;
        if (code == 401) return "🔑 المفتاح الشخصي غير صالح أو منتهي — أنشئ توكنين جديدًا من Settings → Developer settings → Personal access tokens";
        if (code == 403) return "HTTP 403 — تحقق من صلاحيات التوكن: repo وworkflow للتوكن التقليدي، أو Contents وWorkflows وActions للمستودع في التوكن الدقيق. " + t.substring(0, Math.min(t.length(), 300));
        if (code == 404) return "🔍 غير موجود — تحقق من اسم المستودع أو المسار (HTTP 404)";
        if (code == 409) return "⏳ المستودع يتغيّر حاليًا على GitHub — أعد المحاولة بعد لحظات";
        if (code == 413) return "📦 ملف أكبر من حد GitHub المسموح (100 ميجابايت)";
        if (code == 422 && t.contains("fast")) {
            return "🔄 تعارض تحديث الفرع (fast-forward) — سيُعاد المحاولة تلقائيًا";
        }
        // Only the server's own sentence is shown, never the raw response.
        if (t.trim().startsWith("{")) {
            try {
                JSONObject o = new JSONObject(t);
                String m = o.optString("message", "");
                org.json.JSONArray errs = o.optJSONArray("errors");
                if (errs != null) {
                    StringBuilder extra = new StringBuilder();
                    for (int i = 0; i < errs.length() && extra.length() < 160; i++) {
                        String em = errs.optJSONObject(i) == null ? "" : errs.optJSONObject(i).optString("message", "");
                        if (!em.isEmpty()) extra.append(extra.length() == 0 ? "" : " · ").append(em);
                    }
                    if (extra.length() > 0) m = (m.isEmpty() ? "" : m + " — ") + extra;
                }
                t = m;
            } catch (Exception ignored) {
                t = "";
            }
        } else if (t.trim().startsWith("<")) {
            t = "";
        }
        if (code == 422) return "HTTP 422" + (t.isEmpty() ? "" : " — " + t.substring(0, Math.min(t.length(), 200)));
        if (code >= 500) return "🛠 خوادم GitHub مشغولة مؤقتًا (" + code + ") — سيُعاد المحاولة تلقائيًا";
        return "HTTP " + code + (t.isEmpty() ? "" : " — " + t.substring(0, Math.min(t.length(), 200)));
    }

    private static String readStream(java.io.InputStream is) throws Exception {
        if (is == null) return "";
        try (java.io.InputStream in = is; java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
