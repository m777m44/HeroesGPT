package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** PROJECT OMEGA executable tool fabric. Every registered tool has a real implementation. */
public final class OmegaTools {
    public static final String ANDROID_HARNESS = "AndroidHarness";
    public static final String ECHO = "Echo";
    public static final String RCLI = "RCLI";
    public static final String THE_HARNESS = "The harness";
    public static final String ROVER = "Rover";
    public static final String WEKNORA = "WeKnora";
    public static final String FINROBOT = "FinRobot";
    public static final String CURSOR_SECURITY = "cursor-security-automation";
    public static final String PHANTOM = "phantom-lang";
    public static final String CORE = "HEROESGPT Core";

    public static final class Param {
        public final String key, hint;
        public final boolean required, multiline;
        Param(String key, String hint, boolean required, boolean multiline) {
            this.key = key; this.hint = hint; this.required = required; this.multiline = multiline;
        }
    }

    public static final class Tool {
        public final String id, repo, name, description;
        public final List<Param> params;
        Tool(String id, String repo, String name, String description, Param... params) {
            this.id = id; this.repo = repo; this.name = name; this.description = description;
            this.params = new ArrayList<>();
            Collections.addAll(this.params, params);
        }
    }

    private static final List<Tool> TOOLS = new ArrayList<>();
    private static final Map<String, Tool> BY_ID = new LinkedHashMap<>();

    static {
        add("harness.plan", ANDROID_HARNESS, "Agent plan", "Decompose a goal into capability-backed steps with approvals and risk gates.", p("goal", "Goal to plan", true, true));
        add("harness.act", ANDROID_HARNESS, "Streaming act", "Execute one registered tool with visible JSON arguments and lifecycle events.", p("tool", "Tool id", true, false), p("args", "JSON object arguments", false, true));
        add("harness.explore", ANDROID_HARNESS, "Repository explore", "Search real bundled source paths and content, returning excerpts.", p("query", "Text to find", true, false), p("project", "Optional source root", false, false));
        add("harness.review", ANDROID_HARNESS, "Evidence review", "Review supplied or bundled source for defects, secrets, Unicode attacks and unfinished code.", p("source", "Source text (or use path)", false, true), p("path", "Bundled source path", false, false));
        add("harness.swarm", ANDROID_HARNESS, "Swarm orchestration", "Run three independent native workers in parallel and aggregate actual outputs.", p("goal", "Swarm objective", true, true), p("source", "Optional source to audit", false, true));
        add("harness.subagent", ANDROID_HARNESS, "Parallel subagents", "Run up to three declared tool jobs concurrently with independent results.", p("jobs", "JSON array [{tool,args}] (max 3)", true, true));
        add("harness.checkpoint.save", ANDROID_HARNESS, "Save checkpoint", "Persist a named run checkpoint in the on-device agent store.", p("name", "Checkpoint name", true, false), p("state", "State/JSON to save", true, true));
        add("harness.checkpoint.list", ANDROID_HARNESS, "List checkpoints", "List checkpoints actually persisted on this device.");
        add("harness.checkpoint.restore", ANDROID_HARNESS, "Restore checkpoint", "Restore a checkpoint by id or name.", p("id", "Checkpoint id or name", true, false));
        add("harness.tool_catalog", ANDROID_HARNESS, "Tool schemas", "Return the executable OMEGA tool registry as machine-readable JSON.");
        add("harness.model_route", ANDROID_HARNESS, "Model route", "Select a real catalog model by coding/reasoning/vision/local/cost constraints.", p("need", "coding, reasoning, vision, local or fast", false, false));
        add("harness.run_events", ANDROID_HARNESS, "Run event journal", "Read actual tool lifecycle events emitted by OMEGA.", p("limit", "Maximum events", false, false));
        add("harness.model_stats", ANDROID_HARNESS, "Model cost/performance", "Show real latency, reliability and usage telemetry; optionally reset it.", p("reset", "true to clear after reading", false, false));

        add("echo.doc.create", ECHO, "Create markdown document", "Create a real markdown file in Echo's private library.", p("title", "Document title", true, false), p("content", "Markdown content", true, true), p("tags", "Comma-separated tags", false, false));
        add("echo.doc.read", ECHO, "Read document", "Read an Echo document by id or title.", p("id", "Document id or title", true, false));
        add("echo.doc.append", ECHO, "Append document", "Atomically append markdown to an existing document.", p("id", "Document id or title", true, false), p("content", "Markdown to append", true, true));
        add("echo.doc.search", ECHO, "Search documents", "Run keyword retrieval over actual Echo markdown files.", p("query", "Search terms", true, false));
        add("echo.doc.list", ECHO, "List library", "List real Echo documents, sizes, tags and modification times.");
        add("echo.doc.delete", ECHO, "Delete document", "Permanently delete the Echo document you specify.", p("id", "Document id or title", true, false));
        add("echo.ask", ECHO, "Ask with citations", "Retrieve grounded excerpts and citations from actual Echo documents.", p("question", "Question to answer from your library", true, true));
        add("echo.memory.put", ECHO, "Remember fact", "Persist a fact, preference, person, project or decision.", p("text", "Fact to remember", true, true), p("kind", "fact, preference, person, project or decision", false, false));
        add("echo.memory.search", ECHO, "Search memory", "Search actual long-term Echo memories.", p("query", "Search terms", false, false));
        add("echo.organize", ECHO, "Organize library", "Find real untagged, stale and near-duplicate Echo documents.");
        add("echo.outbox.create", ECHO, "Create social draft", "Create a platform-aware draft; nothing is published automatically.", p("platform", "x, linkedin, bluesky, threads, instagram, facebook or reddit", true, false), p("text", "Draft text", true, true));
        add("echo.outbox.list", ECHO, "List social drafts", "List real saved drafts and their publication state.");

        add("rcli.parse", RCLI, "Parse Wally command", "Parse a quoted RCLI/Wally command into intent; never installs a desktop binary silently.", p("command", "Example: wally opencode -m glm-5.3-flash", true, true));
        add("rcli.models", RCLI, "Model catalog", "List models currently available to RCLI routing.", p("filter", "Optional text filter", false, false));
        add("rcli.route", RCLI, "Route coding model", "Select an available model for a coding/reasoning/vision requirement.", p("need", "coding, reasoning, vision, local or fast", true, false));
        add("rcli.endpoint.save", RCLI, "Save OpenAI endpoint", "Validate and persist an OpenAI-compatible endpoint profile.", p("name", "Profile name", true, false), p("base", "http(s) base URL", true, false), p("model", "Model id", true, false), p("key", "Optional API key (app-private storage)", false, false));
        add("rcli.endpoint.list", RCLI, "List endpoints", "List real endpoint profiles saved on this device.");
        add("rcli.doctor", RCLI, "RCLI doctor", "Run real network, storage, catalog and endpoint diagnostics.");

        add("the_harness.doctor", THE_HARNESS, "Environment doctor", "Inspect Android runtime capabilities against The Harness requirements.");
        add("the_harness.plan_run", THE_HARNESS, "Plan an environment run", "Build a concrete tool-backed execution plan with visible lifecycle events.", p("task", "Task for the agent", true, true));
        add("the_harness.library", THE_HARNESS, "Search learned library", "Search bundled Harness programs, skills, rules and source.", p("query", "Library search", true, false));
        add("the_harness.replay.save", THE_HARNESS, "Save replay", "Persist an event replay for later inspection.", p("name", "Replay name", true, false), p("events", "JSON array of events", true, true));
        add("the_harness.replay.list", THE_HARNESS, "List replays", "List actual on-device run replays.");

        add("rover.task.create", ROVER, "Create engineering task", "Create a persistent coding-agent task on the Rover board.", p("title", "Task title", true, false), p("description", "Task description", true, true), p("agent", "Preferred agent profile", false, false));
        add("rover.task.list", ROVER, "List engineering tasks", "List real Rover tasks, states, agents and checkpoints.", p("state", "Optional state filter", false, false));
        add("rover.task.update", ROVER, "Update task state", "Move a task through queued, running, review, blocked or done.", p("id", "Task id", true, false), p("state", "queued, running, review, blocked or done", true, false), p("note", "Progress note", false, true));
        add("rover.task.assign", ROVER, "Assign task", "Assign a task to an agent profile and a routed model.", p("id", "Task id", true, false), p("agent", "Agent profile", true, false), p("need", "Model need", false, false));
        add("rover.board", ROVER, "Rover board report", "Compute actual task counts, cycle-time evidence and completion metrics.");

        add("weknora.index_status", WEKNORA, "Knowledge index status", "Report actual bundled repositories, files, bytes and knowledge documents.");
        add("weknora.ingest", WEKNORA, "Ingest knowledge", "Chunk and persist a real document with source metadata.", p("title", "Document title", true, false), p("text", "Document text", true, true), p("source", "Source URL or label", false, false));
        add("weknora.ask", WEKNORA, "Ask knowledge base", "Answer from actual ingested chunks with ranked citations.", p("question", "Question", true, true));
        add("weknora.search", WEKNORA, "Hybrid knowledge search", "Search ingested knowledge and bundled source with lexical ranking.", p("query", "Query terms", true, true), p("project", "Optional bundled source root", false, false));
        add("weknora.chunk", WEKNORA, "Chunk document", "Split text into deterministic overlapping retrieval chunks.", p("text", "Text to chunk", true, true), p("size", "Characters per chunk (default 1000)", false, false), p("overlap", "Overlap characters (default 150)", false, false));
        add("weknora.graph", WEKNORA, "Knowledge graph", "Build a real term co-occurrence graph from ingested documents.", p("limit", "Maximum nodes", false, false));

        add("finrobot.dcf", FINROBOT, "DCF valuation", "Calculate discounted cash flow from explicit assumptions.", p("cash_flow", "Current annual free cash flow", true, false), p("growth", "Annual growth %", true, false), p("discount", "Discount rate %", true, false), p("terminal_growth", "Terminal growth %", true, false), p("years", "Projection years (default 5)", false, false), p("net_debt", "Net debt (default 0)", false, false), p("shares", "Diluted shares (optional)", false, false));
        add("finrobot.ratios", FINROBOT, "Financial ratios", "Compute real valuation, profitability and leverage ratios.", p("price", "Share price", true, false), p("eps", "Earnings per share", true, false), p("book_value", "Book value per share", true, false), p("net_income", "Net income", true, false), p("equity", "Shareholder equity", true, false), p("assets", "Total assets", false, false), p("liabilities", "Total liabilities", false, false));
        add("finrobot.risk", FINROBOT, "Risk analytics", "Compute volatility, drawdown and Sharpe from an actual return series.", p("returns", "Decimal or percent returns separated by comma/space", true, true));
        add("finrobot.portfolio", FINROBOT, "Portfolio analytics", "Normalize holdings and compute weighted return and concentration.", p("holdings", "symbol:weight[:return] per line or comma", true, true));
        add("finrobot.report", FINROBOT, "Equity research worksheet", "Generate a reproducible markdown worksheet from verified inputs.", p("ticker", "Ticker", true, false), p("company", "Company name", true, false), p("revenue_growth", "Revenue growth %", true, false), p("operating_margin", "Operating margin %", true, false), p("thesis", "Your thesis and source notes", true, true));

        add("security.secrets", CURSOR_SECURITY, "Secret finding scan", "Detect real credential patterns and report only redacted evidence.", p("source", "Text to scan (or use path)", false, true), p("path", "Bundled source path", false, false));
        add("security.unicode", CURSOR_SECURITY, "Trojan Source scan", "Detect bidi controls, zero-width characters, Unicode tags and mixed-script identifiers.", p("source", "Text to scan (or use path)", false, true), p("path", "Bundled source path", false, false));
        add("security.dedup", CURSOR_SECURITY, "Deduplicate findings", "Normalize and deduplicate real JSON findings by rule, path and line.", p("findings", "JSON array of findings", true, true));
        add("security.sarif", CURSOR_SECURITY, "Export SARIF", "Convert real findings into SARIF 2.1.0.", p("findings", "JSON array of findings", true, true));
        add("security.route", CURSOR_SECURITY, "Route security findings", "Prioritize real findings into critical/high/medium/low queues.", p("findings", "JSON array of findings", true, true));

        add("phantom.scan", PHANTOM, "Phantom audit", "Run Phantom-style hidden Unicode and Trojan Source checks.", p("source", "Text to scan (or use path)", false, true), p("path", "Bundled source path", false, false));
        add("phantom.strip", PHANTOM, "Strip invisible characters", "Remove actual bidi controls, zero-width characters and Unicode tag payloads.", p("source", "Text to clean", true, true));
        add("phantom.provenance", PHANTOM, "Provenance catalog", "Extract real #: and //: ownership/provenance annotations into JSON.", p("source", "Source text", true, true));
        add("phantom.validate", PHANTOM, "Validate instruction layer", "Validate Phantom comment instructions without executing untrusted content.", p("source", "Source containing Phantom comments", true, true));
        add("phantom.metrics", PHANTOM, "Language metrics", "Compute real lexical metrics, comments, functions and suspicious constructs.", p("source", "Source text", true, true), p("language", "python, java, kotlin, js, ts, go or rust", false, false));

        add("core.source_read", CORE, "Read bundled source", "Read any file from compressed v9.2/Sanuu7/OMEGA archives.", p("path", "Archive-relative path", true, false));
        add("core.source_search", CORE, "Search all source", "Search bundled archive paths and text in a streaming pass.", p("query", "Search query", true, false), p("project", "Optional project root", false, false));
        add("core.hash", CORE, "Hash text", "Compute SHA-256, SHA-1 or MD5 over exact UTF-8 input.", p("text", "Input", true, true), p("algorithm", "SHA-256, SHA-1 or MD5", false, false));
        add("core.base64", CORE, "Base64 encode/decode", "Encode or decode real Base64 content.", p("text", "Input", true, true), p("decode", "true to decode", false, false));
        add("core.json_format", CORE, "JSON format/query", "Validate, pretty-print and optionally query JSON with a dot path.", p("json", "JSON input", true, true), p("path", "Optional dot path", false, false));
        add("core.regex", CORE, "Regex tester", "Run a real Java regular expression and return matches and groups.", p("pattern", "Pattern", true, true), p("text", "Input text", true, true));
        add("core.text_stats", CORE, "Text statistics", "Compute exact characters, words, lines, bytes and reading time.", p("text", "Input text", true, true));
        add("core.url", CORE, "URL codec", "Encode or decode URL components as UTF-8.", p("text", "Input", true, true), p("decode", "true to decode", false, false));
        add("core.uuid", CORE, "UUID generator", "Generate cryptographically strong random UUIDs.", p("count", "1-20", false, false));
        add("core.time", CORE, "Timestamp converter", "Convert epoch seconds/milliseconds to ISO-8601 and back.", p("value", "Epoch value, ISO time, or empty for now", false, false), p("zone", "Timezone id (default UTC)", false, false));
    }

    private OmegaTools() { }
    private static OmegaTools.Param p(String k, String h, boolean r, boolean m) { return new Param(k, h, r, m); }
    private static void add(String id, String repo, String name, String description, Param... params) {
        Tool t = new Tool(id, repo, name, description, params);
        TOOLS.add(t); BY_ID.put(id, t);
    }

    public static List<Tool> tools() { return Collections.unmodifiableList(TOOLS); }
    public static Tool byId(String id) { return BY_ID.get(id); }
    public static int count() { return TOOLS.size(); }

    public static JSONArray catalogJson() {
        JSONArray out = new JSONArray();
        for (Tool t : TOOLS) {
            try {
                JSONObject o = new JSONObject().put("id", t.id).put("repo", t.repo)
                        .put("name", t.name).put("description", t.description);
                JSONArray ps = new JSONArray();
                for (Param p : t.params) ps.put(new JSONObject().put("key", p.key).put("hint", p.hint)
                        .put("required", p.required).put("multiline", p.multiline));
                out.put(o.put("parameters", ps));
            } catch (Exception ignored) { }
        }
        return out;
    }

    public static String run(Context c, String id, JSONObject args) throws Exception {
        if (args == null) args = new JSONObject();
        long started = System.currentTimeMillis();
        OmegaSupport.event(c, "start", id, "running");
        try {
            String result = dispatch(c, id, args);
            OmegaSupport.event(c, "done", id, "ok in " + (System.currentTimeMillis() - started) + "ms");
            return result;
        } catch (Exception e) {
            OmegaSupport.event(c, "error", id, String.valueOf(e.getMessage()));
            throw e;
        }
    }

    private static String dispatch(Context c, String id, JSONObject a) throws Exception {
        switch (id) {
            case "harness.plan": return OmegaOps.harnessPlan(a);
            case "harness.act": return OmegaOps.harnessAct(c, a);
            case "harness.explore": return OmegaSupport.sourceSearch(c, OmegaSupport.str(a, "query"), OmegaSupport.str(a, "project"), 15);
            case "harness.review": return OmegaOps.review(c, a);
            case "harness.swarm": return OmegaOps.swarm(c, a);
            case "harness.subagent": return OmegaOps.subagents(c, a);
            case "harness.checkpoint.save": return OmegaOps.checkpointSave(c, a);
            case "harness.checkpoint.list": return OmegaOps.checkpointList(c);
            case "harness.checkpoint.restore": return OmegaOps.checkpointRestore(c, a);
            case "harness.tool_catalog": return catalogJson().toString(2);
            case "harness.model_route": case "rcli.route": return OmegaOps.modelRoute(c, OmegaSupport.str(a, "need"));
            case "harness.run_events": return OmegaOps.runEvents(c, OmegaSupport.integer(a, "limit", 40));
            case "harness.model_stats": {
                String stats = OmegaSupport.pretty(NexusTelemetry.summary(c));
                if (OmegaSupport.bool(a, "reset")) NexusTelemetry.reset(c);
                return stats;
            }
            case "echo.doc.create": return OmegaOps.echoCreate(c, a);
            case "echo.doc.read": return OmegaOps.echoRead(c, a);
            case "echo.doc.append": return OmegaOps.echoAppend(c, a);
            case "echo.doc.search": return OmegaOps.echoSearch(c, OmegaSupport.str(a, "query"));
            case "echo.doc.list": return OmegaOps.echoList(c);
            case "echo.doc.delete": return OmegaOps.echoDelete(c, a);
            case "echo.ask": return OmegaOps.echoAsk(c, OmegaSupport.str(a, "question"));
            case "echo.memory.put": return OmegaOps.memoryPut(c, a);
            case "echo.memory.search": return OmegaOps.memorySearch(c, OmegaSupport.str(a, "query"));
            case "echo.organize": return OmegaOps.echoOrganize(c);
            case "echo.outbox.create": return OmegaOps.outboxCreate(c, a);
            case "echo.outbox.list": return OmegaSupport.loadArray(c, "echo_outbox").toString(2);
            case "rcli.parse": return OmegaOps.rcliParse(a);
            case "rcli.models": return OmegaOps.rcliModels(c, OmegaSupport.str(a, "filter"));
            case "rcli.endpoint.save": return OmegaOps.endpointSave(c, a);
            case "rcli.endpoint.list": return OmegaSupport.loadArray(c, "rcli_endpoints").toString(2);
            case "rcli.doctor": return OmegaOps.rcliDoctor(c);
            case "the_harness.doctor": return OmegaOpsB.harnessDoctor(c);
            case "the_harness.plan_run": return OmegaOpsB.theHarnessRun(c, OmegaSupport.str(a, "task"));
            case "the_harness.library": return OmegaSupport.sourceSearch(c, OmegaSupport.str(a, "query"), "EvolvingLMMs-Lab_the-harness", 20);
            case "the_harness.replay.save": return OmegaOpsB.replaySave(c, a);
            case "the_harness.replay.list": return OmegaSupport.loadArray(c, "harness_replays").toString(2);
            case "rover.task.create": return OmegaOpsB.roverCreate(c, a);
            case "rover.task.list": return OmegaOpsB.roverList(c, OmegaSupport.str(a, "state"));
            case "rover.task.update": return OmegaOpsB.roverUpdate(c, a);
            case "rover.task.assign": return OmegaOpsB.roverAssign(c, a);
            case "rover.board": return OmegaOpsB.roverBoard(c);
            case "weknora.index_status": return OmegaOpsB.indexStatus(c);
            case "weknora.ingest": return OmegaOpsB.weknoraIngest(c, a);
            case "weknora.ask": return OmegaOpsB.weknoraAsk(c, OmegaSupport.str(a, "question"));
            case "weknora.search": return OmegaOpsB.weknoraSearch(c, a);
            case "weknora.chunk": return OmegaOpsB.chunk(a);
            case "weknora.graph": return OmegaOpsB.weknoraGraph(c, OmegaSupport.integer(a, "limit", 30));
            case "finrobot.dcf": return OmegaFinance.dcf(a);
            case "finrobot.ratios": return OmegaFinance.ratios(a);
            case "finrobot.risk": return OmegaFinance.risk(a);
            case "finrobot.portfolio": return OmegaFinance.portfolio(a);
            case "finrobot.report": return OmegaFinance.report(a);
            case "security.secrets": return OmegaSecurity.secretScan(c, a);
            case "security.unicode": return OmegaSecurity.unicodeScan(c, a);
            case "security.dedup": return OmegaSecurity.dedup(c, OmegaSupport.str(a, "findings"));
            case "security.sarif": return OmegaSecurity.sarif(c, OmegaSupport.str(a, "findings"));
            case "security.route": return OmegaSecurity.route(c, OmegaSupport.str(a, "findings"));
            case "phantom.scan": return OmegaSecurity.phantomScan(c, a);
            case "phantom.strip": return OmegaSecurity.strip(OmegaSupport.str(a, "source"));
            case "phantom.provenance": return OmegaSecurity.provenance(OmegaSupport.str(a, "source"));
            case "phantom.validate": return OmegaSecurity.validate(OmegaSupport.str(a, "source"));
            case "phantom.metrics": return OmegaSecurity.metrics(a);
            case "core.source_read": return SourceFiles.readAsset(c, "repos/" + OmegaSupport.required(a, "path"));
            case "core.source_search": return OmegaSupport.sourceSearch(c, OmegaSupport.str(a, "query"), OmegaSupport.str(a, "project"), 25);
            case "core.hash": return OmegaSupport.hash(OmegaSupport.str(a, "text"), OmegaSupport.str(a, "algorithm"));
            case "core.base64": return OmegaSupport.base64(OmegaSupport.str(a, "text"), OmegaSupport.bool(a, "decode"));
            case "core.json_format": return OmegaSupport.jsonFormat(OmegaSupport.str(a, "json"), OmegaSupport.str(a, "path"));
            case "core.regex": return OmegaSupport.regex(OmegaSupport.str(a, "pattern"), OmegaSupport.str(a, "text"));
            case "core.text_stats": return OmegaSupport.textStats(OmegaSupport.str(a, "text"));
            case "core.url": return OmegaSupport.urlCodec(OmegaSupport.str(a, "text"), OmegaSupport.bool(a, "decode"));
            case "core.uuid": return OmegaSupport.uuids(OmegaSupport.integer(a, "count", 1));
            case "core.time": return OmegaSupport.timeConvert(OmegaSupport.str(a, "value"), OmegaSupport.str(a, "zone"));
            default: throw new Exception("Unknown executable tool: " + id);
        }
    }

    public static int sourceProjectCount(Context c) {
        try { return OmegaSupport.index(c).optJSONArray("projects").length(); } catch (Exception e) { return 0; }
    }

    public static int sourceFileCount(Context c) {
        try { return OmegaSupport.index(c).optInt("totalFiles"); } catch (Exception e) { return 0; }
    }
}