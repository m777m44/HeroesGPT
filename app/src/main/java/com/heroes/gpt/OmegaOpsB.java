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

/** The Harness, Rover and WeKnora operations. */
final class OmegaOpsB {
    private OmegaOpsB() { }

    static String harnessDoctor(Context c) throws Exception {
        return OmegaSupport.pretty(new JSONObject()
                .put("android_sdk", android.os.Build.VERSION.SDK_INT)
                .put("device", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
                .put("abi", new JSONArray(java.util.Arrays.asList(android.os.Build.SUPPORTED_ABIS)))
                .put("java_runtime", System.getProperty("java.version"))
                .put("available_processors", Runtime.getRuntime().availableProcessors())
                .put("max_heap_mb", Runtime.getRuntime().maxMemory() / 1048576L)
                .put("free_storage_mb", c.getFilesDir().getFreeSpace() / 1048576L)
                .put("python", "Not embedded; complete source and install/run paths remain in the vault.")
                .put("native_tools", OmegaTools.count())
                .put("network", "On-device HTTP is available; desktop shell environments are not falsely emulated."));
    }

    static String theHarnessRun(Context c, String task) throws Exception {
        JSONObject plan = new JSONObject(OmegaOps.harnessPlan(new JSONObject().put("goal", task)));
        JSONArray events = new JSONArray();
        events.put(new JSONObject().put("seq", 1).put("type", "run_started").put("at", OmegaSupport.now()));
        events.put(new JSONObject().put("seq", 2).put("type", "plan_created")
                .put("steps", plan.optJSONArray("steps").length()));
        String retrieval = weknoraSearch(c, new JSONObject().put("query", task));
        events.put(new JSONObject().put("seq", 3).put("type", "tool_result")
                .put("tool", "weknora.search").put("bytes", retrieval.length()));
        events.put(new JSONObject().put("seq", 4).put("type", "run_completed").put("at", OmegaSupport.now()));
        String id = "replay_" + System.currentTimeMillis();
        JSONObject replay = new JSONObject().put("id", id).put("name", "auto: " + task)
                .put("events", events).put("created_at", OmegaSupport.now());
        JSONArray all = OmegaSupport.loadArray(c, "harness_replays");
        all.put(replay);
        OmegaSupport.saveArray(c, "harness_replays", all);
        return OmegaSupport.pretty(new JSONObject().put("run_id", id).put("task", task)
                .put("plan", plan).put("events", events).put("replay_saved", true));
    }

    static String replaySave(Context c, JSONObject a) throws Exception {
        JSONArray events = new JSONArray(OmegaSupport.required(a, "events"));
        JSONObject r = new JSONObject().put("id", "replay_" + System.currentTimeMillis())
                .put("name", OmegaSupport.required(a, "name")).put("events", events)
                .put("created_at", OmegaSupport.now());
        JSONArray all = OmegaSupport.loadArray(c, "harness_replays");
        all.put(r);
        OmegaSupport.saveArray(c, "harness_replays", all);
        return OmegaSupport.pretty(r);
    }

    // Rover
    private static JSONArray tasks(Context c) throws Exception { return OmegaSupport.loadArray(c, "rover_tasks"); }

    static String roverCreate(Context c, JSONObject a) throws Exception {
        JSONArray all = tasks(c);
        JSONObject t = new JSONObject().put("id", "task_" + Long.toString(System.currentTimeMillis(), 36))
                .put("title", OmegaSupport.required(a, "title"))
                .put("description", OmegaSupport.required(a, "description"))
                .put("agent", OmegaSupport.str(a, "agent")).put("state", "queued")
                .put("created_at", OmegaSupport.now()).put("updated_at", OmegaSupport.now())
                .put("history", new JSONArray().put(OmegaSupport.now() + " · created"));
        all.put(t);
        OmegaSupport.saveArray(c, "rover_tasks", all);
        return OmegaSupport.pretty(t);
    }

    static String roverList(Context c, String state) throws Exception {
        JSONArray all = tasks(c), out = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject t = all.getJSONObject(i);
            if (state.isEmpty() || state.equalsIgnoreCase(t.optString("state"))) out.put(t);
        }
        return OmegaSupport.pretty(new JSONObject().put("count", out.length()).put("tasks", out));
    }

    static String roverUpdate(Context c, JSONObject a) throws Exception {
        String id = OmegaSupport.required(a, "id");
        String state = OmegaSupport.required(a, "state").toLowerCase(Locale.US);
        if (!java.util.Arrays.asList("queued", "running", "review", "blocked", "done").contains(state))
            throw new Exception("Invalid state: " + state);
        JSONArray all = tasks(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject t = all.getJSONObject(i);
            if (!id.equals(t.optString("id"))) continue;
            String previous = t.optString("state");
            t.put("state", state).put("updated_at", OmegaSupport.now());
            if ("done".equals(state)) t.put("completed_at", OmegaSupport.now());
            String note = OmegaSupport.str(a, "note");
            t.optJSONArray("history").put(OmegaSupport.now() + " · " + previous + " → " + state
                    + (note.isEmpty() ? "" : " · " + note));
            OmegaSupport.saveArray(c, "rover_tasks", all);
            return OmegaSupport.pretty(t);
        }
        throw new Exception("Task not found: " + id);
    }

    static String roverAssign(Context c, JSONObject a) throws Exception {
        String id = OmegaSupport.required(a, "id"), agent = OmegaSupport.required(a, "agent");
        String need = OmegaSupport.str(a, "need");
        if (need.isEmpty()) need = "coding";
        JSONObject route = new JSONObject(OmegaOps.modelRoute(c, need));
        JSONArray all = tasks(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject t = all.getJSONObject(i);
            if (!id.equals(t.optString("id"))) continue;
            t.put("agent", agent).put("model", route.optJSONObject("selected"))
                    .put("updated_at", OmegaSupport.now());
            t.optJSONArray("history").put(OmegaSupport.now() + " · assigned " + agent);
            OmegaSupport.saveArray(c, "rover_tasks", all);
            return OmegaSupport.pretty(t);
        }
        throw new Exception("Task not found: " + id);
    }

    static String roverBoard(Context c) throws Exception {
        JSONArray all = tasks(c);
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String s : java.util.Arrays.asList("queued", "running", "review", "blocked", "done")) counts.put(s, 0);
        int completed = 0; long cycle = 0;
        for (int i = 0; i < all.length(); i++) {
            JSONObject t = all.getJSONObject(i);
            String st = t.optString("state", "queued");
            counts.put(st, counts.getOrDefault(st, 0) + 1);
            if ("done".equals(st)) {
                completed++;
                try {
                    long start = java.time.Instant.parse(t.optString("created_at")).toEpochMilli();
                    long end = java.time.Instant.parse(t.optString("completed_at")).toEpochMilli();
                    cycle += Math.max(0, end - start);
                } catch (Exception ignored) { }
            }
        }
        return OmegaSupport.pretty(new JSONObject().put("total", all.length()).put("states", new JSONObject(counts))
                .put("completion_rate", all.length() == 0 ? 0 : (double) completed / all.length())
                .put("average_cycle_seconds", completed == 0 ? 0 : cycle / 1000.0 / completed));
    }

    // WeKnora
    private static File kbDir(Context c) { File f = new File(c.getFilesDir(), "weknora_kb"); if (!f.exists()) f.mkdirs(); return f; }

    static String indexStatus(Context c) throws Exception {
        JSONObject index = OmegaSupport.index(c);
        JSONArray docs = knowledgeList(c);
        int chunks = 0;
        for (int i = 0; i < docs.length(); i++) chunks += docs.optJSONObject(i).optInt("chunks", 0);
        return OmegaSupport.pretty(new JSONObject().put("bundled_files", index.optInt("totalFiles"))
                .put("bundled_bytes", index.optLong("totalBytes"))
                .put("bundled_projects", index.optJSONArray("projects").length())
                .put("knowledge_documents", docs.length()).put("knowledge_chunks", chunks)
                .put("knowledge_bytes", kbDir(c).length())
                .put("sources", new JSONArray(java.util.Arrays.asList("v9.2 library", "Sanuu7", "PROJECT OMEGA"))));
    }

    static String weknoraIngest(Context c, JSONObject a) throws Exception {
        String title = OmegaSupport.required(a, "title"), text = OmegaSupport.required(a, "text");
        String source = OmegaSupport.str(a, "source");
        if (source.isEmpty()) source = "user-provided";
        List<String> chunks = chunkText(text, 1000, 150);
        String id = "kb_" + Long.toString(System.currentTimeMillis(), 36);
        JSONArray content = new JSONArray();
        for (int i = 0; i < chunks.size(); i++)
            content.put(new JSONObject().put("chunk", i + 1).put("text", chunks.get(i)));
        JSONObject doc = new JSONObject().put("id", id).put("title", title).put("source", source)
                .put("created_at", OmegaSupport.now()).put("characters", text.length())
                .put("chunks", chunks.size()).put("content", content);
        OmegaSupport.write(new File(kbDir(c), id + ".json"), doc.toString());
        return OmegaSupport.pretty(new JSONObject().put("id", id).put("title", title).put("source", source)
                .put("chunks", chunks.size()).put("characters", text.length()).put("created_at", OmegaSupport.now()));
    }

    static String weknoraAsk(Context c, String question) throws Exception {
        JSONArray hits = new JSONArray();
        for (File f : OmegaSupport.listFiles(kbDir(c))) {
            if (!f.getName().endsWith(".json")) continue;
            JSONObject doc = new JSONObject(OmegaSupport.read(f));
            JSONArray chunks = doc.optJSONArray("content");
            if (chunks == null) continue;
            for (int i = 0; i < chunks.length(); i++) {
                JSONObject ch = chunks.getJSONObject(i);
                int sc = OmegaSupport.score(ch.optString("text"), question);
                if (sc > 0) hits.put(new JSONObject().put("document_id", doc.optString("id"))
                        .put("title", doc.optString("title")).put("source", doc.optString("source"))
                        .put("chunk", ch.optInt("chunk")).put("score", sc)
                        .put("excerpt", OmegaSupport.excerpt(ch.optString("text"), question, 700)));
            }
        }
        OmegaSupport.sortJson(hits, "score");
        JSONArray top = new JSONArray();
        for (int i = 0; i < Math.min(6, hits.length()); i++) top.put(hits.get(i));
        return OmegaSupport.pretty(new JSONObject().put("question", question)
                .put("grounded", top.length() > 0).put("citations", top)
                .put("answer_policy", "Only cited ingested chunks may support an answer."));
    }

    static String weknoraSearch(Context c, JSONObject a) throws Exception {
        String query = OmegaSupport.required(a, "query"), project = OmegaSupport.str(a, "project");
        return OmegaSupport.pretty(new JSONObject().put("query", query)
                .put("knowledge", new JSONObject(weknoraAsk(c, query)))
                .put("bundled_source", new JSONObject(OmegaSupport.sourceSearch(c, query, project, 10))));
    }

    static String chunk(JSONObject a) throws Exception {
        String text = OmegaSupport.required(a, "text");
        int size = Math.max(100, OmegaSupport.integer(a, "size", 1000));
        int overlap = Math.max(0, OmegaSupport.integer(a, "overlap", 150));
        if (overlap >= size) throw new Exception("overlap must be smaller than size.");
        List<String> chunks = chunkText(text, size, overlap);
        JSONArray arr = new JSONArray();
        for (int i = 0; i < chunks.size(); i++) arr.put(new JSONObject().put("chunk", i + 1)
                .put("characters", chunks.get(i).length()).put("text", chunks.get(i)));
        return OmegaSupport.pretty(new JSONObject().put("count", chunks.size()).put("chunks", arr));
    }

    static List<String> chunkText(String text, int size, int overlap) {
        List<String> out = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(text.length(), start + size);
            if (end < text.length()) {
                int boundary = Math.max(text.lastIndexOf('\n', end), text.lastIndexOf(' ', end));
                if (boundary > start + size / 2) end = boundary;
            }
            out.add(text.substring(start, end));
            if (end == text.length()) break;
            start = Math.max(start + 1, end - overlap);
        }
        return out;
    }

    static JSONArray knowledgeList(Context c) throws Exception {
        JSONArray out = new JSONArray();
        for (File f : OmegaSupport.listFiles(kbDir(c))) {
            if (!f.getName().endsWith(".json")) continue;
            try {
                JSONObject d = new JSONObject(OmegaSupport.read(f));
                out.put(new JSONObject().put("id", d.optString("id")).put("title", d.optString("title"))
                        .put("source", d.optString("source")).put("chunks", d.optInt("chunks"))
                        .put("created_at", d.optString("created_at")));
            } catch (Exception ignored) { }
        }
        return out;
    }

    static String weknoraGraph(Context c, int limit) throws Exception {
        Map<String, Integer> freq = new LinkedHashMap<>(), edges = new LinkedHashMap<>();
        for (File f : OmegaSupport.listFiles(kbDir(c))) {
            if (!f.getName().endsWith(".json")) continue;
            JSONObject d = new JSONObject(OmegaSupport.read(f));
            JSONArray chunks = d.optJSONArray("content");
            if (chunks == null) continue;
            for (int i = 0; i < chunks.length(); i++) {
                List<String> terms = OmegaSupport.terms(chunks.getJSONObject(i).optString("text"));
                Set<String> unique = new LinkedHashSet<>(terms);
                for (String t : unique) freq.put(t, freq.getOrDefault(t, 0) + 1);
                List<String> u = new ArrayList<>(unique);
                for (int x = 0; x < Math.min(u.size(), 12); x++) for (int y = x + 1; y < Math.min(u.size(), 12); y++) {
                    String key = u.get(x) + "\u0000" + u.get(y);
                    edges.put(key, edges.getOrDefault(key, 0) + 1);
                }
            }
        }
        List<Map.Entry<String, Integer>> top = new ArrayList<>(freq.entrySet());
        top.sort((x, y) -> y.getValue() - x.getValue());
        JSONArray nodes = new JSONArray();
        Set<String> keep = new LinkedHashSet<>();
        for (Map.Entry<String, Integer> e : top) {
            if (nodes.length() >= Math.max(2, limit)) break;
            nodes.put(new JSONObject().put("id", e.getKey()).put("weight", e.getValue()));
            keep.add(e.getKey());
        }
        JSONArray links = new JSONArray();
        for (Map.Entry<String, Integer> e : edges.entrySet()) {
            String[] pair = e.getKey().split("\u0000");
            if (pair.length == 2 && keep.contains(pair[0]) && keep.contains(pair[1]))
                links.put(new JSONObject().put("source", pair[0]).put("target", pair[1]).put("weight", e.getValue()));
        }
        return OmegaSupport.pretty(new JSONObject().put("nodes", nodes).put("edges", links));
    }
}