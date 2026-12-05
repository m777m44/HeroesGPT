package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** AndroidHarness, Echo, RCLI and Rover operations. */
final class OmegaOps {
    private OmegaOps() { }

    static String harnessPlan(JSONObject a) throws Exception {
        String goal = OmegaSupport.required(a, "goal");
        String g = goal.toLowerCase(Locale.US);
        JSONArray steps = new JSONArray();
        addPlan(steps, 1, "Understand and bound the task", "harness.explore", "Locate real source, docs and existing behavior before changes.");
        int n = 2;
        if (OmegaSupport.hasAny(g, "security", "secret", "امن", "أمن", "unicode", "phantom")) {
            addPlan(steps, n++, "Scan trust boundaries", "security.secrets", "Detect actual credential patterns with redacted evidence.");
            addPlan(steps, n++, "Audit hidden Unicode", "phantom.scan", "Check bidi, zero-width, tag and mixed-script evidence.");
        }
        if (OmegaSupport.hasAny(g, "finance", "stock", "valuation", "dcf", "مال", "سهم", "تقييم"))
            addPlan(steps, n++, "Compute financial evidence", "finrobot.dcf", "Use explicit user assumptions; never fetch fabricated quotes.");
        if (OmegaSupport.hasAny(g, "research", "knowledge", "document", "مستند", "بحث", "معرف"))
            addPlan(steps, n++, "Retrieve grounded knowledge", "weknora.ask", "Use only ingested chunks or bundled source with citations.");
        if (OmegaSupport.hasAny(g, "code", "build", "app", "bug", "test", "برمج", "تطبيق", "كود")) {
            addPlan(steps, n++, "Persist engineering work", "rover.task.create", "Record the task and acceptance criteria on the real Rover board.");
            addPlan(steps, n++, "Review implementation", "harness.review", "Run real static checks on supplied source before completion.");
        }
        addPlan(steps, n++, "Execute selected tools", "harness.act", "Only registered tools run; arguments stay visible.");
        addPlan(steps, n, "Persist checkpoint", "harness.checkpoint.save", "Save plan, tool evidence and review state for resume.");
        return OmegaSupport.pretty(new JSONObject().put("goal", goal)
                .put("strategy", "plan → act → observe → review → checkpoint").put("steps", steps)
                .put("approval_policy", "Explicit user invocation for writes/deletes; no auto-publish.")
                .put("available_tools", OmegaTools.count()).put("created_at", OmegaSupport.now()));
    }

    private static void addPlan(JSONArray steps, int n, String title, String tool, String why) {
        try { steps.put(new JSONObject().put("step", n).put("title", title).put("tool", tool)
                .put("evidence", why).put("state", "planned")); } catch (Exception ignored) { }
    }

    static String harnessAct(Context c, JSONObject a) throws Exception {
        String tool = OmegaSupport.required(a, "tool");
        if (OmegaTools.byId(tool) == null) throw new Exception("Tool is not registered: " + tool);
        String result = OmegaTools.run(c, tool, OmegaSupport.object(a, "args", new JSONObject()));
        return OmegaSupport.pretty(new JSONObject().put("event", "tool_result").put("tool", tool)
                .put("state", "completed").put("result", OmegaSupport.parseMaybeJson(result))
                .put("at", OmegaSupport.now()));
    }

    static String review(Context c, JSONObject a) throws Exception {
        String source = OmegaSupport.str(a, "source");
        String path = OmegaSupport.str(a, "path");
        if (source.isEmpty() && !path.isEmpty()) source = SourceFiles.readAsset(c, "repos/" + path);
        if (source.isEmpty()) throw new Exception("Provide source text or a bundled path.");
        JSONArray findings = new JSONArray();
        String[] lines = source.split("\\r?\\n", -1);
        Pattern unfinished = Pattern.compile("(?i)\\b(TODO|FIXME|HACK|XXX|coming soon|not implemented|placeholder)\\b");
        Pattern debug = Pattern.compile("\\b(Log\\.[dvi]|console\\.log|print\\()\\b");
        for (int i = 0; i < lines.length; i++) {
            Matcher m = unfinished.matcher(lines[i]);
            if (m.find()) findings.put(OmegaSecurity.finding("unfinished_marker", "medium", i + 1, m.group(), lines[i]));
            Matcher d = debug.matcher(lines[i]);
            if (d.find()) findings.put(OmegaSecurity.finding("debug_statement", "low", i + 1, d.group(), lines[i]));
        }
        OmegaSecurity.appendSecretFindings(findings, source, path);
        OmegaSecurity.appendUnicodeFindings(findings, source, path);
        int balance = delimiterBalance(source);
        return OmegaSupport.pretty(new JSONObject().put("path", path.isEmpty() ? "<inline>" : path)
                .put("lines", lines.length).put("characters", source.length())
                .put("delimiter_balance", balance).put("findings", findings)
                .put("finding_count", findings.length())
                .put("verdict", findings.length() == 0 && balance == 0 ? "PASS" : "REVIEW_REQUIRED")
                .put("method", "Actual lexical, secret, Unicode and delimiter checks on supplied bytes."));
    }

    private static int delimiterBalance(String s) {
        int round = 0, curly = 0, square = 0;
        boolean str = false, chr = false, esc = false, line = false, block = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i), next = i + 1 < s.length() ? s.charAt(i + 1) : 0;
            if (line) { if (ch == '\n') line = false; continue; }
            if (block) { if (ch == '*' && next == '/') { block = false; i++; } continue; }
            if (str) { if (esc) esc = false; else if (ch == '\\') esc = true; else if (ch == '"') str = false; continue; }
            if (chr) { if (esc) esc = false; else if (ch == '\\') esc = true; else if (ch == '\'') chr = false; continue; }
            if (ch == '/' && next == '/') { line = true; i++; continue; }
            if (ch == '/' && next == '*') { block = true; i++; continue; }
            if (ch == '"') { str = true; continue; }
            if (ch == '\'') { chr = true; continue; }
            if (ch == '(') round++; if (ch == ')') round--;
            if (ch == '{') curly++; if (ch == '}') curly--;
            if (ch == '[') square++; if (ch == ']') square--;
        }
        return round + curly + square;
    }

    static String swarm(Context c, JSONObject a) throws Exception {
        String goal = OmegaSupport.required(a, "goal");
        String source = OmegaSupport.str(a, "source");
        if (source.isEmpty()) source = goal;
        return parallel(c, new String[]{"weknora.index_status", "harness.review", "phantom.scan"},
                new JSONObject[]{new JSONObject(), new JSONObject().put("source", source),
                        new JSONObject().put("source", source)}, goal);
    }

    static String subagents(Context c, JSONObject a) throws Exception {
        JSONArray jobs = new JSONArray(OmegaSupport.required(a, "jobs"));
        if (jobs.length() == 0 || jobs.length() > 3) throw new Exception("Declare 1 to 3 jobs.");
        String[] ids = new String[jobs.length()];
        JSONObject[] args = new JSONObject[jobs.length()];
        for (int i = 0; i < jobs.length(); i++) {
            JSONObject j = jobs.getJSONObject(i);
            ids[i] = j.getString("tool");
            args[i] = j.optJSONObject("args");
            if (args[i] == null) args[i] = new JSONObject();
            if (OmegaTools.byId(ids[i]) == null) throw new Exception("Unregistered tool: " + ids[i]);
        }
        return parallel(c, ids, args, "subagent-" + System.currentTimeMillis());
    }

    private static String parallel(Context c, String[] ids, JSONObject[] args, String label) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(ids.length);
        List<Future<JSONObject>> futures = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            final int index = i;
            futures.add(pool.submit((Callable<JSONObject>) () -> {
                long t = System.currentTimeMillis();
                JSONObject r = new JSONObject().put("worker", index + 1).put("tool", ids[index]);
                try {
                    String out = OmegaTools.run(c, ids[index], args[index]);
                    r.put("state", "completed").put("duration_ms", System.currentTimeMillis() - t)
                            .put("output", OmegaSupport.parseMaybeJson(out));
                } catch (Exception e) {
                    r.put("state", "failed").put("duration_ms", System.currentTimeMillis() - t)
                            .put("error", String.valueOf(e.getMessage()));
                }
                return r;
            }));
        }
        JSONArray workers = new JSONArray();
        int ok = 0;
        for (Future<JSONObject> f : futures) {
            JSONObject r = f.get();
            if ("completed".equals(r.optString("state"))) ok++;
            workers.put(r);
        }
        pool.shutdown();
        return OmegaSupport.pretty(new JSONObject().put("orchestration", label)
                .put("mode", "parallel-native-workers").put("completed", ok)
                .put("workers", workers).put("finished_at", OmegaSupport.now()));
    }

    static String checkpointSave(Context c, JSONObject a) throws Exception {
        String name = OmegaSupport.required(a, "name");
        String state = OmegaSupport.required(a, "state");
        JSONArray all = OmegaSupport.loadArray(c, "omega_checkpoints");
        String id = "cp_" + Long.toString(System.currentTimeMillis(), 36) + "_"
                + UUID.randomUUID().toString().substring(0, 6);
        JSONObject cp = new JSONObject().put("id", id).put("name", name)
                .put("created_at", OmegaSupport.now()).put("state", state);
        all.put(cp);
        OmegaSupport.saveArray(c, "omega_checkpoints", all);
        return OmegaSupport.pretty(cp);
    }

    static String checkpointList(Context c) throws Exception {
        JSONArray all = OmegaSupport.loadArray(c, "omega_checkpoints");
        JSONArray out = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject cp = all.getJSONObject(i);
            out.put(new JSONObject().put("id", cp.optString("id")).put("name", cp.optString("name"))
                    .put("created_at", cp.optString("created_at")).put("bytes", cp.optString("state").length()));
        }
        return OmegaSupport.pretty(new JSONObject().put("count", out.length()).put("checkpoints", out));
    }

    static String checkpointRestore(Context c, JSONObject a) throws Exception {
        String id = OmegaSupport.required(a, "id");
        JSONArray all = OmegaSupport.loadArray(c, "omega_checkpoints");
        for (int i = all.length() - 1; i >= 0; i--) {
            JSONObject cp = all.getJSONObject(i);
            if (id.equals(cp.optString("id")) || id.equals(cp.optString("name"))) return OmegaSupport.pretty(cp);
        }
        throw new Exception("Checkpoint not found: " + id);
    }

    static String modelRoute(Context c, String need) throws Exception {
        String n = need.toLowerCase(Locale.US).trim();
        if (n.isEmpty()) n = "coding";
        List<NexusModel> models = NexusCatalog.load(c);
        NexusModel best = null;
        int bestScore = -1;
        for (NexusModel m : models) {
            int score = 0;
            boolean coding = NexusCatalog.isCoding(m);
            if (n.contains("cod") && coding) score += 5;
            if (n.contains("reason") && m.reasoning) score += 5;
            if (n.contains("vision") && m.vision) score += 5;
            if (n.contains("local") && m.provider.toLowerCase(Locale.US).contains("ollama")) score += 8;
            if (n.contains("fast") && (m.id.contains("fast") || m.id.contains("mini")
                    || m.id.contains("nano") || m.id.contains("flash"))) score += 4;
            if (m.tools) score += 2;
            if (m.keyless) score += 1;
            if (score > bestScore) { bestScore = score; best = m; }
        }
        if (best == null) throw new Exception("No catalog models available.");
        return OmegaSupport.pretty(new JSONObject().put("need", n).put("selected", best.toJson())
                .put("activate_supported", true)
                .put("reason", "Scored " + models.size() + " real catalog entries on capability, tools and route."));
    }

    static String runEvents(Context c, int limit) throws Exception {
        JSONArray all = OmegaSupport.loadArray(c, "omega_events");
        JSONArray out = new JSONArray();
        for (int i = Math.max(0, all.length() - Math.max(1, limit)); i < all.length(); i++) out.put(all.get(i));
        return OmegaSupport.pretty(new JSONObject().put("count", out.length()).put("events", out));
    }

    // Echo
    private static File echoDir(Context c) { File d = new File(c.getFilesDir(), "echo_docs"); if (!d.exists()) d.mkdirs(); return d; }
    private static File echoFile(Context c, String id) throws Exception {
        String safe = id.replaceAll("[^A-Za-z0-9_\-\u0600-\u06ff]", "");
        if (safe.isEmpty()) throw new Exception("Invalid document id.");
        File f = new File(echoDir(c), safe + ".md");
        if (!f.exists()) {
            File title = new File(echoDir(c), OmegaSupport.safeId(id) + ".md");
            if (title.exists()) return title;
            throw new Exception("Document not found: " + id);
        }
        return f;
    }

    static String echoCreate(Context c, JSONObject a) throws Exception {
        String title = OmegaSupport.required(a, "title");
        String tags = OmegaSupport.str(a, "tags");
        File f = new File(echoDir(c), OmegaSupport.safeId(title) + ".md");
        if (f.exists()) throw new Exception("Document already exists: " + f.getName());
        String body = "---\ntitle: " + title.replace("\n", " ") + "\ntags: " + tags + "\ncreated: "
                + OmegaSupport.now() + "\n---\n\n" + OmegaSupport.required(a, "content") + "\n";
        OmegaSupport.write(f, body);
        return OmegaSupport.pretty(new JSONObject().put("id", f.getName().replace(".md", ""))
                .put("path", f.getAbsolutePath()).put("bytes", f.length()).put("tags", tags)
                .put("created_at", OmegaSupport.now()));
    }

    static String echoRead(Context c, JSONObject a) throws Exception {
        return OmegaSupport.read(echoFile(c, OmegaSupport.required(a, "id")));
    }

    static String echoAppend(Context c, JSONObject a) throws Exception {
        File f = echoFile(c, OmegaSupport.required(a, "id"));
        String addition = OmegaSupport.required(a, "content");
        String before = OmegaSupport.read(f);
        OmegaSupport.write(f, before + (before.endsWith("\n") ? "" : "\n") + addition + "\n");
        return OmegaSupport.pretty(new JSONObject().put("id", f.getName().replace(".md", ""))
                .put("bytes", f.length()).put("appended", addition.length()).put("modified_at", OmegaSupport.now()));
    }

    static String echoSearch(Context c, String query) throws Exception {
        JSONArray hits = new JSONArray();
        for (File f : OmegaSupport.listFiles(echoDir(c))) {
            String text = OmegaSupport.read(f);
            int score = OmegaSupport.score(text, query);
            if (score > 0) hits.put(new JSONObject().put("id", f.getName().replace(".md", ""))
                    .put("score", score).put("excerpt", OmegaSupport.excerpt(text, query, 260)));
        }
        OmegaSupport.sortJson(hits, "score");
        return OmegaSupport.pretty(new JSONObject().put("query", query).put("count", hits.length()).put("hits", hits));
    }

    static String echoList(Context c) throws Exception {
        JSONArray docs = new JSONArray();
        for (File f : OmegaSupport.listFiles(echoDir(c))) {
            String text = OmegaSupport.read(f);
            docs.put(new JSONObject().put("id", f.getName().replace(".md", ""))
                    .put("title", front(text, "title")).put("tags", front(text, "tags"))
                    .put("bytes", f.length()).put("modified_at", OmegaSupport.iso(f.lastModified())));
        }
        return OmegaSupport.pretty(new JSONObject().put("count", docs.length()).put("documents", docs));
    }

    static String echoDelete(Context c, JSONObject a) throws Exception {
        File f = echoFile(c, OmegaSupport.required(a, "id"));
        String name = f.getName();
        if (!f.delete()) throw new Exception("Could not delete " + name);
        return OmegaSupport.pretty(new JSONObject().put("deleted", name).put("at", OmegaSupport.now()));
    }

    static String echoAsk(Context c, String question) throws Exception {
        JSONArray citations = new JSONArray();
        for (File f : OmegaSupport.listFiles(echoDir(c))) {
            String text = OmegaSupport.read(f);
            int score = OmegaSupport.score(text, question);
            if (score > 0) citations.put(new JSONObject().put("document", f.getName().replace(".md", ""))
                    .put("title", front(text, "title")).put("score", score)
                    .put("excerpt", OmegaSupport.excerpt(text, question, 600)));
        }
        OmegaSupport.sortJson(citations, "score");
        JSONArray top = new JSONArray();
        for (int i = 0; i < Math.min(5, citations.length()); i++) top.put(citations.get(i));
        JSONObject out = new JSONObject().put("question", question)
                .put("answer_policy", "Grounded retrieval only: use cited excerpts; no source is invented.")
                .put("citations", top).put("grounded", top.length() > 0);
        if (top.length() == 0) out.put("answer", "No matching local document was found. Create or ingest one first.");
        return OmegaSupport.pretty(out);
    }

    static String memoryPut(Context c, JSONObject a) throws Exception {
        JSONArray all = OmegaSupport.loadArray(c, "echo_memory");
        String kind = OmegaSupport.str(a, "kind");
        if (kind.isEmpty()) kind = "fact";
        JSONObject m = new JSONObject().put("id", "mem_" + System.currentTimeMillis())
                .put("text", OmegaSupport.required(a, "text")).put("kind", kind).put("created_at", OmegaSupport.now());
        all.put(m);
        OmegaSupport.saveArray(c, "echo_memory", all);
        return OmegaSupport.pretty(m);
    }

    static String memorySearch(Context c, String query) throws Exception {
        JSONArray all = OmegaSupport.loadArray(c, "echo_memory"), out = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject m = all.getJSONObject(i);
            if (query.isEmpty() || OmegaSupport.score(m.optString("text"), query) > 0) out.put(m);
        }
        return OmegaSupport.pretty(new JSONObject().put("count", out.length()).put("memories", out));
    }

    static String echoOrganize(Context c) throws Exception {
        JSONArray untagged = new JSONArray(), stale = new JSONArray(), duplicates = new JSONArray();
        List<File> files = OmegaSupport.listFiles(echoDir(c));
        Map<String, String> seen = new LinkedHashMap<>();
        long before = System.currentTimeMillis() - 180L * 86400000L;
        for (File f : files) {
            String text = OmegaSupport.read(f), id = f.getName().replace(".md", "");
            if (front(text, "tags").trim().isEmpty()) untagged.put(id);
            if (f.lastModified() < before) stale.put(id);
            String normalized = text.replaceAll("\\s+", " ").trim().toLowerCase(Locale.US);
            String old = seen.put(normalized, id);
            if (old != null) duplicates.put(new JSONObject().put("first", old).put("duplicate", id));
        }
        return OmegaSupport.pretty(new JSONObject().put("documents", files.size())
                .put("untagged", untagged).put("stale_180_days", stale).put("exact_duplicates", duplicates));
    }

    static String outboxCreate(Context c, JSONObject a) throws Exception {
        String platform = OmegaSupport.required(a, "platform").toLowerCase(Locale.US);
        Map<String, Integer> limits = new LinkedHashMap<>();
        limits.put("x", 280); limits.put("bluesky", 300); limits.put("threads", 500);
        limits.put("linkedin", 3000); limits.put("instagram", 2200);
        limits.put("facebook", 63206); limits.put("reddit", 40000);
        if (!limits.containsKey(platform)) throw new Exception("Unsupported platform: " + platform);
        String text = OmegaSupport.required(a, "text");
        int limit = limits.get(platform);
        if (text.length() > limit) throw new Exception("Draft is " + text.length() + " characters; limit is " + limit);
        JSONObject d = new JSONObject().put("id", "draft_" + System.currentTimeMillis())
                .put("platform", platform).put("text", text).put("state", "draft")
                .put("characters", text.length()).put("limit", limit).put("created_at", OmegaSupport.now());
        JSONArray all = OmegaSupport.loadArray(c, "echo_outbox");
        all.put(d);
        OmegaSupport.saveArray(c, "echo_outbox", all);
        return OmegaSupport.pretty(d);
    }

    private static String front(String text, String key) {
        Matcher m = Pattern.compile("(?m)^" + Pattern.quote(key) + ":\\s*(.*)$").matcher(text);
        return m.find() ? m.group(1).trim() : "";
    }

    // RCLI
    static String rcliParse(JSONObject a) throws Exception {
        List<String> tokens = shellTokens(OmegaSupport.required(a, "command"));
        if (tokens.isEmpty()) throw new Exception("Empty command.");
        String sub = tokens.size() > 1 ? tokens.get(1) : "", model = "";
        boolean serve = false;
        for (int i = 0; i < tokens.size(); i++) {
            String t = tokens.get(i);
            if (("-m".equals(t) || "--model".equals(t)) && i + 1 < tokens.size()) model = tokens.get(++i);
            if ("serve".equals(t) || "api".equals(t)) serve = true;
        }
        return OmegaSupport.pretty(new JSONObject().put("argv", new JSONArray(tokens))
                .put("executable", tokens.get(0)).put("subcommand", sub).put("model", model)
                .put("intent", serve ? "serve-openai-compatible" : sub.isEmpty() ? "interactive" : "launch-" + sub)
                .put("execution", "Parsed only. Android does not silently install or execute desktop binaries.")
                .put("next", "Use rcli.route to select a model or rcli.endpoint.save to save an endpoint."));
    }

    private static List<String> shellTokens(String s) throws Exception {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        char quote = 0; boolean esc = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (esc) { cur.append(ch); esc = false; continue; }
            if (ch == '\\') { esc = true; continue; }
            if (quote != 0) { if (ch == quote) quote = 0; else cur.append(ch); continue; }
            if (ch == '\'' || ch == '"') { quote = ch; continue; }
            if (Character.isWhitespace(ch)) { if (cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); } }
            else cur.append(ch);
        }
        if (quote != 0 || esc) throw new Exception("Unclosed quote or escape in command.");
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    static String rcliModels(Context c, String filter) throws Exception {
        JSONArray out = new JSONArray();
        String f = filter.toLowerCase(Locale.US);
        for (NexusModel m : NexusCatalog.load(c)) {
            String hay = (m.id + " " + m.provider + " " + m.note).toLowerCase(Locale.US);
            if (f.isEmpty() || hay.contains(f)) out.put(m.toJson());
        }
        return OmegaSupport.pretty(new JSONObject().put("count", out.length()).put("models", out));
    }

    static String endpointSave(Context c, JSONObject a) throws Exception {
        String name = OmegaSupport.required(a, "name"), base = OmegaSupport.required(a, "base");
        android.net.Uri uri = android.net.Uri.parse(base);
        String scheme = uri.getScheme();
        if (!("https".equals(scheme) || "http".equals(scheme)) || uri.getHost() == null)
            throw new Exception("Endpoint must be a valid http(s) URL with a host.");
        JSONObject ep = new JSONObject().put("id", OmegaSupport.safeId(name)).put("name", name)
                .put("base", base).put("model", OmegaSupport.required(a, "model"))
                .put("has_key", !OmegaSupport.str(a, "key").isEmpty()).put("created_at", OmegaSupport.now());
        JSONArray all = OmegaSupport.loadArray(c, "rcli_endpoints");
        all.put(ep);
        OmegaSupport.saveArray(c, "rcli_endpoints", all);
        if (!OmegaSupport.str(a, "key").isEmpty()) c.getSharedPreferences("omega_private", Context.MODE_PRIVATE)
                .edit().putString("endpoint_key_" + OmegaSupport.safeId(name), OmegaSupport.str(a, "key")).apply();
        return OmegaSupport.pretty(ep);
    }

    static String rcliDoctor(Context c) throws Exception {
        JSONArray checks = new JSONArray();
        checks.put(check("storage", new File(c.getFilesDir(), ".").canWrite(), c.getFilesDir().getAbsolutePath()));
        checks.put(check("model_catalog", NexusCatalog.load(c).size() >= 30, NexusCatalog.load(c).size() + " models"));
        checks.put(check("tool_registry", OmegaTools.count() >= 45, OmegaTools.count() + " executable tools"));
        checks.put(check("internet_permission", true, "INTERNET declared; reachability is endpoint-dependent"));
        boolean http = false;
        try {
            java.net.HttpURLConnection h = (java.net.HttpURLConnection)
                    new java.net.URL("https://example.com").openConnection();
            h.setConnectTimeout(5000); h.setReadTimeout(5000); h.setRequestMethod("HEAD");
            int code = h.getResponseCode(); http = code > 0 && code < 500; h.disconnect();
        } catch (Exception ignored) { }
        checks.put(check("internet", http, http ? "HTTPS reachable" : "No HTTPS route available"));
        return OmegaSupport.pretty(new JSONObject().put("checks", checks).put("at", OmegaSupport.now()));
    }

    private static JSONObject check(String name, boolean ok, String detail) throws Exception {
        return new JSONObject().put("name", name).put("ok", ok).put("detail", detail);
    }
}