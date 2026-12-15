package com.heroes.gpt;

import android.content.Context;
import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * v30 — the hidden tools the agents call on their own: connected-service APIs, deploys, icon
 * generation, read-only commands, custom tools, external MCP servers, long-term memory and the
 * project self-review. Each tool is also a row in {@link SkillCatalog}.
 *
 * Safety rules, in one place:
 * <ul>
 *   <li>A service token is used only through {@link OAuthClient#apiCall}, which pins the host;
 *       the token itself is never returned to the model.</li>
 *   <li>Reading from a service needs no question. Anything that creates, changes or deletes
 *       asks the user first through {@link BuddyGuard}.</li>
 *   <li>Commands outside the read-only list go through the existing approval dialog.</li>
 *   <li>Adding an external MCP server asks the user; what a server or a service returns is
 *       fenced as untrusted data.</li>
 * </ul>
 */
public final class AgentTools {

    private AgentTools() { }

    private static final String K_CUSTOM = "agent_custom_tools";
    private static final String K_MCP = "agent_mcp_servers";
    private static final int MAX_RESULT = 12000;

    /** Gives the tools the files of the project in the open chat. */
    public interface ProjectSource {
        /** path → content of the newest version of every file; empty when the chat has none. */
        Map<String, String> files();
    }

    private static volatile ProjectSource projectSource;

    public static void setProjectSource(ProjectSource src) { projectSource = src; }

    public static void clearProjectSource(ProjectSource src) {
        if (projectSource == src) projectSource = null;
    }

    /**
     * v44: lets the tools write files back into the open chat — the undo path of the vibe
     * checkpoint loop. Implementations must hop to the main thread themselves.
     */
    public interface ProjectSink {
        /** Replaces the content of the given chat files (path → content). */
        void write(Map<String, String> files);
    }

    private static volatile ProjectSink projectSink;

    public static void setProjectSink(ProjectSink sink) { projectSink = sink; }

    public static void clearProjectSink(ProjectSink sink) {
        if (projectSink == sink) projectSink = null;
    }

    /** Read-only peek at the chat files, for the checkpoint loop in {@link HeroesAllAgent}. */
    public static Map<String, String> peekChatFiles() {
        return chatFiles();
    }

    /**
     * Writes files back into the open chat without an approval dialog: it only restores a previous
     * state of the same chat, so it risks nothing on the device. Returns the restored paths, or
     * null when no chat sink is open.
     */
    public static List<String> writeChatFiles(Map<String, String> files) {
        ProjectSink sink = projectSink;
        if (sink == null || files == null || files.isEmpty()) return null;
        try {
            sink.write(files);
            return new ArrayList<>(files.keySet());
        } catch (Throwable t) {
            return null;
        }
    }

    private static Map<String, String> chatFiles() {
        ProjectSource src = projectSource;
        try {
            Map<String, String> m = src == null ? null : src.files();
            return m == null ? new LinkedHashMap<String, String>() : m;
        } catch (Throwable t) {
            return new LinkedHashMap<>();
        }
    }

    /** Ids and names of the connected services, lower case, for {@link AgentBridge#looksLikeServiceTask}. */
    public static Set<String> connectedNames(Context c) {
        Set<String> out = new HashSet<>();
        for (PluginCatalog.Plugin p : PluginCatalog.all()) {
            if (!OAuthClient.isConnected(c, p.id)) continue;
            out.add(p.id.toLowerCase(Locale.US));
            out.add(p.name.toLowerCase(Locale.US));
        }
        return out;
    }

    private static LongMemory memory;
    private static final Map<String, McpClient> CLIENTS = new HashMap<>();

    /** The long-term memory of this install. */
    public static synchronized LongMemory memory(Context c) {
        if (memory == null) {
            memory = new LongMemory(new File(new File(c.getApplicationContext().getFilesDir(), "memory"), "long_memory.jsonl"));
        }
        return memory;
    }

    /** Names of the tools this class runs. */
    public static boolean handles(String name) {
        switch (name) {
            case "services": case "service_api": case "google_workspace": case "deploy": case "app_icon": case "safe_shell":
            case "custom_create": case "custom_list": case "custom_remove":
            case "mcp_add": case "mcp_list": case "mcp_tools": case "mcp_call": case "mcp_remove":
            case "memory_save": case "memory_recall": case "memory_forget": case "project_review":
            case "checkpoint_create": case "checkpoint_list": case "checkpoint_restore": case "search_files": case "titan_workspace":
            case "free_llm_apis": case "dev_hub":
            case "dsh_status": case "dsh_engine": case "dsh_remote_pair": case "dsh_remote_call":
            case "dsh_remote_hosts": case "dsh_market":
            case "buddy_device": case "buddy_phone": case "buddy_routine": case "agent_signup":
            case "opencode": case "linux_status": case "cli_run": case "cli_install":
                return true;
            default:
                return false;
        }
    }

    /**
     * Runs a hidden tool on the calling (background) thread.
     *
     * @return the tool's answer, or null when {@code name} is neither a hidden tool nor a custom tool
     */
    public static String run(Context c, String name, JSONObject args) {
        long t0 = System.currentTimeMillis();
        DshStatusLine.begin(name);
        String res = runInner(c, name, args);
        boolean ok = res != null && !res.startsWith("Error:")
                && !res.startsWith("rpc.error") && !res.contains("فشل");
        DshStatusLine.end(name, ok, System.currentTimeMillis() - t0);
        return res;
    }

    private static String runInner(Context c, String name, JSONObject args) {
        String n = name == null ? "" : name.trim().toLowerCase(Locale.US);
        if (args == null) args = new JSONObject();
        try {
            switch (n) {
                case "titan_workspace": return titanWorkspace(c, args);
                case "titan_list": return titanToolBridge(c, "list", args, false);
                case "titan_delete": return titanToolBridge(c, "delete", args, true);
                case "titan_move": return titanToolBridge(c, "move", args, true);
                case "titan_grep": return titanToolBridge(c, "grep", args, false);
                case "titan_shell": return titanToolBridge(c, "shell", args, true);
                case "titan_sandbox": return titanToolBridge(c, "sandbox", args, false);
                case "titan_download": return titanToolBridge(c, "download_file", args, true);
                case "titan_web_search": return titanToolBridge(c, "web_search", args, false);
                case "titan_web_fetch": return titanToolBridge(c, "web_fetch", args, false);
                case "titan_github_search": return titanToolBridge(c, "github_search", args, false);
                case "titan_github_repo": return titanToolBridge(c, "github_repo", args, false);
                case "titan_hf_search": return titanToolBridge(c, "huggingface_search", args, false);
                case "titan_xray": return titanToolBridge(c, "xray", args, false);
                case "titan_sweep": return titanToolBridge(c, "sweep", args, false);
                case "titan_snapshot": {
                    String act = args.optString("action", "list").trim().toLowerCase(Locale.US);
                    return titanToolBridge(c, "create".equals(act) ? "snapshot_create" : "snapshot_list", args, false);
                }
                case "titan_env": return titanToolBridge(c, "environment", args, false);
                case "titan_skill_search": return titanToolBridge(c, "titan.skill.search", args, false);
                case "titan_skill_read": return titanToolBridge(c, "titan.skill.read", args, false);
                case "titan_mcp_list": return titanMcpList(c);
                case "titan_mcp_call": return titanMcpCall(c, args);
                case "services": return services(c);
                case "service_api": return serviceApi(c, args);
                case "google_workspace": return googleWorkspace(c, args);
                case "deploy": return deploy(c, args);
                case "app_icon": return appIcon(c, args);
                case "safe_shell": return safeShell(c, args.optString("command", ""));
                case "custom_create": return customCreate(c, args);
                case "custom_list": return AgentBridge.Custom.load(Stores.setting(c, K_CUSTOM)).describe();
                case "custom_remove": return customRemove(c, args.optString("name", ""));
                case "mcp_add": return mcpAdd(c, args);
                case "mcp_list": return mcpList(c);
                case "mcp_tools": return mcpTools(c, args.optString("server", ""));
                case "mcp_call": return mcpCall(c, args);
                case "mcp_remove": return mcpRemove(c, args.optString("name", args.optString("server", "")));
                case "memory_save": return memorySave(c, args.optString("text", args.optString("note", "")));
                case "memory_recall": return memoryRecall(c, args.optString("query", ""));
                case "memory_forget": return memoryForget(c, args.optString("text", args.optString("id", "")));
                case "project_review": return projectReview(args);
                case "checkpoint_create": return checkpointCreate(c, args.optString("label", ""));
                case "checkpoint_list": return checkpointList(c);
                case "checkpoint_restore": return checkpointRestore(c, args.optString("id", ""));
                case "search_files": return searchFiles(c, args.optString("query", args.optString("pattern", "")));
                case "free_llm_apis": return FreeApis.searchApis(c, args.optString("query", args.optString("provider", "")));
                case "dev_hub": return args.has("domain") && !args.optString("domain", "").trim().isEmpty()
                        ? FreeApis.hubDomain(c, args.optString("domain"))
                        : FreeApis.hubDomains(c);
                case "dsh_status": return dshStatus(c);
                case "dsh_engine": return dshEngine(c, args);
                case "dsh_remote_pair": return dshRemotePair(c, args.optString("code", args.optString("scan", args.optString("ticket", ""))));
                case "dsh_remote_call": return dshRemoteCall(c, args);
                case "dsh_remote_hosts": return DshRemote.hostsLine(c);
                case "dsh_market": return dshMarket(c, args);
                case "buddy_device": return BuddyTools.deviceStatus(c);
                case "opencode": return OpCodeRunner.runTool(c, args.optString("task", ""));
                case "cli_run": return OpCodeRunner.runAgentTool(c, args.optString("agent", "opencode"),
                        args.optString("task", ""), args.optString("session", "cli"));
                case "cli_install": return OpCodeRunner.installAgentTool(c, args.optString("agent", "opencode"));
                case "linux_status": return LinuxSandbox.statusLine(c);
                case "buddy_phone": return BuddyTools.phoneAction(c, args);
                case "buddy_routine": return BuddyTools.routine(c, args);
                case "agent_signup": return BuddyTools.agentSignup(c, args);
                default:
                    break;
            }
            // A tool the agent defined itself: run the built-in tool it wraps.
            AgentBridge.Custom custom = AgentBridge.Custom.load(Stores.setting(c, K_CUSTOM));
            if (custom.has(n)) {
                JSONObject merged = new JSONObject(custom.arguments(n, args.toString()));
                return BuddyMcpServer.executeTool(c, custom.wraps(n), merged);
            }
            return null;
        } catch (Throwable t) {
            return "Error: " + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
        }
    }

    /** Explicit project selection: this is Titan's private workspace, not the open chat project. */
    private static String titanWorkspace(Context c, JSONObject a) throws Exception {
        String project = a.optString("project", "").trim();
        String operation = a.optString("operation", "").trim();
        String path = a.optString("path", "").trim();
        if (project.isEmpty() || path.isEmpty() || !project.equals(TitanStore.cleanProject(project, false)))
            return "Error: explicit valid Titan project and path are required.";
        if (!operation.equals("read") && !operation.equals("write") && !operation.equals("replace"))
            return "Error: operation must be read, write or replace.";
        if (TitanStore.app() == null) TitanStore.init(c);
        if (!operation.equals("read")) {
            String content = a.optString("content", "");
            String old = a.optString("old", "");
            String replacement = a.optString("new", "");
            if (content.length() > 4000 || old.length() > 4000 || replacement.length() > 4000)
                return "Error: edits are limited to 4000 characters for review.";
            String details = "Titan project: " + project + "\nPath: " + path + "\nOperation: " + operation
                    + (operation.equals("write") ? "\nFull new content:\n" + content
                    : "\nFind:\n" + old + "\nReplace with:\n" + replacement);
            BuddyGuard.Decision decision = BuddyGuard.requestApproval("Edit Titan workspace", details, null, "titan_workspace");
            if (!decision.isApproved()) return "Denied by user: " + decision.note;
        }
        JSONObject clean = new JSONObject().put("project", project).put("path", path);
        if (operation.equals("write")) clean.put("content", a.optString("content", ""));
        if (operation.equals("replace")) clean.put("old", a.optString("old", "")).put("new", a.optString("new", ""));
        TitanTools.ToolResult result = TitanTools.runNative(c, project, operation, clean, new JSONObject());
        return BuddyUntrusted.fenced("TITAN_WORKSPACE", clip(result.text, MAX_RESULT));
    }

    /** Unified bridge exposing all HEROES native backend tools (files, sandbox, shell, web, GitHub, HF, xray, sweep, skills). */
    private static String titanToolBridge(Context c, String tool, JSONObject a, boolean needsApproval) throws Exception {
        if (TitanStore.app() == null) TitanStore.init(c);
        String project = a.optString("project", "default").trim();
        if (project.isEmpty()) project = "default";
        if (!project.equals(TitanStore.cleanProject(project, false))) {
            return "Error: invalid project name.";
        }
        if (needsApproval) {
            String details = "Project: " + project + "\nTool: " + tool + "\nArgs: " + clip(a.toString(), 2000);
            BuddyGuard.Decision d = BuddyGuard.requestApproval("Run HEROES tool: " + tool, details, null, "titan_" + tool);
            if (!d.isApproved()) return "Denied by user: " + d.note;
        }
        TitanServer srv = TitanServer.get(c);
        TitanTools.ToolResult res = srv.invokeTool(project, tool, a);
        return BuddyUntrusted.fenced("HEROES_TOOL_" + tool.toUpperCase(Locale.US).replace('.', '_'),
                clip(res.text, MAX_RESULT));
    }

    private static String titanMcpList(Context c) {
        if (TitanStore.app() == null) TitanStore.init(c);
        JSONObject servers = TitanStore.obj(TitanStore.obj(TitanStore.db(), "mcp"), "servers");
        return BuddyUntrusted.fenced("HEROES_MCP_SERVERS", clip(TitanTools.probeMcpServers(servers).toString(), MAX_RESULT));
    }

    private static String titanMcpCall(Context c, JSONObject a) throws Exception {
        if (TitanStore.app() == null) TitanStore.init(c);
        String server = a.optString("server", "").trim();
        String tool = a.optString("tool", "").trim();
        if (server.isEmpty() || tool.isEmpty()) return "Error: server and tool are required.";
        JSONObject args = a.optJSONObject("arguments");
        if (args == null) args = new JSONObject();
        TitanServer srv = TitanServer.get(c);
        TitanTools.ToolResult res = srv.invokeTool("default", "mcp." + server + "." + tool, args);
        return BuddyUntrusted.fenced("HEROES_MCP_RESULT", clip(res.text, MAX_RESULT));
    }

    // ------------------------------------------------------------------ connected services

    private static String services(Context c) {
        StringBuilder sb = new StringBuilder("Connected services (use service_api with the id):\n");
        int n = 0;
        for (PluginCatalog.Plugin p : PluginCatalog.all()) {
            if (!OAuthClient.isConnected(c, p.id)) continue;
            n++;
            sb.append("- ").append(p.id).append(" (").append(p.name).append(") base ").append(PluginCatalog.apiBase(p.id));
            if (PluginCatalog.isDeployTarget(p.id)) sb.append(" · deploy target");
            sb.append('\n');
        }
        if (n == 0) return "No service is connected. Ask the user to connect one in the Plugins menu.";
        return sb.toString().trim();
    }

    private static String googleWorkspace(Context c, JSONObject args) throws Exception {
        GoogleWorkspaceManager workspace = new GoogleWorkspaceManager(c);
        String action = args.optString("action", "");
        Object result;
        String service;
        switch (action) {
            case "list_drive_files": service = "google_drive"; result = workspace.listDriveFiles(); break;
            case "check_inbox": service = "gmail"; result = workspace.checkInbox(); break;
            case "read_message": service = "gmail"; result = workspace.readMessage(args.optString("message_id", "")); break;
            case "get_upcoming_events": service = "google_calendar"; result = workspace.getUpcomingEvents(args.optInt("limit", 5)); break;
            case "open_or_create_file": {
                String name = args.optString("filename", "").trim();
                String content = args.optString("content", "");
                if (name.isEmpty() || name.length() > 255 || content.length() > 4000)
                    return "Error: filename must be 1–255 characters and content at most 4000 characters so the user can review it.";
                BuddyGuard.Decision decision = BuddyGuard.requestApproval("Create Drive file: " + clip(name, 100),
                        "The agent requests creating a new Drive text file (not updating an existing file).\nFilename: "
                                + name + "\nFull content:\n" + content, null, "service_write");
                if (!decision.isApproved()) return "Denied by user: " + decision.note;
                service = "google_drive";
                result = workspace.openOrCreateFile(name, content);
                break;
            }
            default: return "Error: choose list_drive_files, check_inbox, read_message, get_upcoming_events or open_or_create_file. Calendar is read-only; event creation is unavailable.";
        }
        JSONObject wrapped = new JSONObject().put("service", service).put("account", OAuthClient.user(c, service))
                .put("data", result).put("notice", "Verify connected accounts before cross-service actions. Calendar is read-only.");
        return BuddyUntrusted.fenced("GOOGLE_WORKSPACE_DATA", clip(wrapped.toString(), MAX_RESULT));
    }

    private static boolean readOnly(String method) {
        return "GET".equals(method) || "HEAD".equals(method);
    }

    private static String serviceApi(Context c, JSONObject a) throws Exception {
        String service = a.optString("service", a.optString("id", "")).trim().toLowerCase(Locale.US);
        String method = a.optString("method", "GET").trim().toUpperCase(Locale.US);
        String path = a.optString("path", "");
        Object rawBody = a.opt("body");
        String body = rawBody == null || rawBody == JSONObject.NULL ? "" : String.valueOf(rawBody);
        if (!method.matches("GET|HEAD|POST|PUT|PATCH|DELETE")) return "Error: method must be GET, HEAD, POST, PUT, PATCH or DELETE.";
        PluginCatalog.Plugin p = PluginCatalog.byId(service);
        if (p == null) return "Error: unknown service \"" + service + "\". Call services to list the connected ones.";
        if (!OAuthClient.isConnected(c, p.id)) return "Error: " + p.name + " is not connected. Ask the user to connect it in the Plugins menu.";
        if (!readOnly(method)) {
            BuddyGuard.Decision d = BuddyGuard.requestApproval(
                    p.name + ": " + method + " " + clip(path, 80),
                    "The agent wants to change data in your " + p.name + " account.\n" + method + " " + path
                            + (body.isEmpty() ? "" : "\n\n" + clip(body, 700)),
                    null, "service_write");
            if (!d.isApproved()) {
                log(c, "service_api", "Denied: " + p.id + " " + method + " " + path, false);
                return "Denied by user: " + d.note;
            }
        }
        HttpKit.Response r = OAuthClient.apiCall(c, p.id, method, path, body, a.optString("content_type", ""));
        log(c, "service_api", p.id + " " + method + " " + clip(path, 120) + " → " + r.code, true);
        String text = r.body();
        return "HTTP " + r.code + (r.ok() ? "" : " (the service refused the call)") + "\n"
                + BuddyUntrusted.fenced("SERVICE_RESPONSE", clip(text, MAX_RESULT));
    }

    private static String deploy(Context c, JSONObject a) throws Exception {
        Deployer.Job job = new Deployer.Job();
        job.target = a.optString("target", a.optString("service", "")).trim().toLowerCase(Locale.US);
        job.name = a.optString("name", "");
        job.mode = a.optString("mode", "");
        job.repoUrl = a.optString("repo", a.optString("repo_url", ""));
        job.branch = a.optString("branch", "");
        job.kind = a.optString("kind", "static");
        job.buildCommand = a.optString("build", "");
        job.publishPath = a.optString("publish", ".");
        job.runtime = a.optString("runtime", "node");
        job.startCommand = a.optString("start", "");
        job.projectRef = a.optString("project", "");
        job.sql = a.optString("sql", "");
        job.functionName = a.optString("function", "");
        job.functionSource = a.optString("source", "");
        job.verifyJwt = a.optBoolean("verify_jwt", true);
        JSONObject files = a.optJSONObject("files");
        if (files != null) {
            for (Iterator<String> it = files.keys(); it.hasNext(); ) {
                String path = it.next();
                job.files.put(path, files.optString(path, "").getBytes(StandardCharsets.UTF_8));
            }
        }
        String html = a.optString("html", "");
        if (!html.isEmpty() && !job.files.containsKey("index.html")) job.files.put("index.html", html.getBytes(StandardCharsets.UTF_8));
        boolean fromChat = false;
        if (job.files.isEmpty() && ("netlify".equals(job.target) || "cloudflare".equals(job.target))) {
            // No files in the call: publish the project written in this chat.
            for (Map.Entry<String, String> e : chatFiles().entrySet()) {
                job.files.put(e.getKey(), e.getValue().getBytes(StandardCharsets.UTF_8));
            }
            fromChat = !job.files.isEmpty();
            if (!fromChat) return "Error: no files to publish. Pass files (path → content) or html, or write the project in the chat first.";
        }
        if ("supabase".equals(job.target) && job.sql.isEmpty() && job.functionSource.isEmpty()) {
            StringBuilder sql = new StringBuilder();
            for (Map.Entry<String, String> e : chatFiles().entrySet()) {
                if (e.getKey().toLowerCase(Locale.US).endsWith(".sql")) sql.append(e.getValue()).append("\n\n");
            }
            job.sql = sql.toString().trim();
        }
        if (!PluginCatalog.isDeployTarget(job.target)) {
            List<String> on = Deployer.connectedTargets(c);
            return "Error: target must be netlify, cloudflare, railway, render or supabase. Connected now: "
                    + (on.isEmpty() ? "none" : on.toString());
        }
        if (!Deployer.connected(c, job.target)) {
            return "Error: " + job.target + " is not connected. Ask the user to connect it in the Plugins menu (or use another connected target: "
                    + Deployer.connectedTargets(c) + ").";
        }
        BuddyGuard.Decision d = BuddyGuard.requestApproval("Deploy to " + job.target,
                Deployer.describe(job, false) + (job.sql.isEmpty() ? "" : "\n\nSQL:\n" + clip(job.sql, 600)), null, "deploy");
        if (!d.isApproved()) {
            log(c, "deploy", "Denied: " + job.target + " " + job.name, false);
            return "Denied by user: " + d.note;
        }
        final StringBuilder progress = new StringBuilder();
        try {
            DeployApi.Result r = Deployer.deploy(c, job, line -> progress.append(line).append('\n'));
            log(c, "deploy", job.target + " " + job.name + " → " + r.url, true);
            return "✓ Deployed to " + job.target + "\nURL: " + r.url + "\nState: " + r.state
                    + (r.detail.isEmpty() ? "" : "\n" + BuddyUntrusted.fenced("DEPLOY_DETAIL", clip(r.detail, 3000)));
        } catch (Exception e) {
            log(c, "deploy", job.target + " failed", true);
            return "Deploy failed: " + e.getMessage() + (progress.length() == 0 ? "" : "\nSteps done:\n" + progress);
        }
    }

    // ------------------------------------------------------------------ icon

    private static String appIcon(Context c, JSONObject a) throws Exception {
        String name = a.optString("name", "App").trim();
        String desc = a.optString("description", a.optString("prompt", "")).trim();
        AppIconGenerator.IconSet set = AppIconGenerator.generate(c, name.isEmpty() ? "App" : name, desc, null);
        String base = DeployApi.safeName(name.isEmpty() ? "app" : name);
        ByteArrayOutputStream zipped = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(zipped)) {
            for (Map.Entry<String, byte[]> e : set.res.entrySet()) {
                z.putNextEntry(new ZipEntry("res/" + e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
        }
        String zipPath = SketchwareBuilder.saveBinaryToDownloads(c, base + "-icon-res.zip", zipped.toByteArray());
        String pngPath = "";
        if (set.preview != null) {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            set.preview.compress(Bitmap.CompressFormat.PNG, 100, png);
            pngPath = SketchwareBuilder.saveBinaryToDownloads(c, base + "-icon.png", png.toByteArray());
        }
        return "✓ Adaptive icon generated (" + set.source + ", " + set.res.size() + " files: foreground, background, "
                + "monochrome, legacy, round for 5 densities + adaptive XML).\nPreview: " + pngPath + "\nResources: " + zipPath
                + (set.note.isEmpty() ? "" : "\nNote: " + set.note)
                + "\nThe APK builder adds the same icon to a project automatically.";
    }

    // ------------------------------------------------------------------ commands

    private static String safeShell(Context c, String command) {
        String cmd = command == null ? "" : command.trim();
        String why = AgentBridge.checkCautious(cmd);
        if (why != null) {
            // Not on the read-only list: the user decides, in the existing dialog.
            return BuddyEnvManager.runShellWithApproval(c, cmd);
        }
        Process proc = null;
        try {
            // No shell: the words are passed as arguments, so nothing can be chained or expanded.
            ProcessBuilder pb = new ProcessBuilder(cmd.split("\\s+"));
            pb.directory(c.getFilesDir());
            pb.redirectErrorStream(true);
            proc = pb.start();
            proc.getOutputStream().close();
            StringBuilder out = new StringBuilder();
            final Process fp = proc;
            Thread killer = new Thread(() -> {
                try {
                    if (!fp.waitFor(15, TimeUnit.SECONDS)) fp.destroyForcibly();
                } catch (InterruptedException ignored) { }
            });
            killer.setDaemon(true);
            killer.start();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null && out.length() < MAX_RESULT) out.append(line).append('\n');
            }
            boolean done = proc.waitFor(2, TimeUnit.SECONDS);
            if (!done) proc.destroyForcibly();
            killer.interrupt();
            log(c, "safe_shell", cmd, true);
            return (done ? "exit " + proc.exitValue() : "stopped after the time limit") + "\n"
                    + BuddyUntrusted.fenced("SHELL_OUTPUT", out.toString());
        } catch (Throwable t) {
            if (proc != null) proc.destroyForcibly();
            return "Error: " + t.getMessage();
        }
    }

    // ------------------------------------------------------------------ custom tools

    private static Set<String> builtIn() {
        Set<String> names = new HashSet<>();
        JSONArray defs = BuddyMcpServer.buildToolDefinitions();
        for (int i = 0; i < defs.length(); i++) {
            JSONObject d = defs.optJSONObject(i);
            if (d != null) names.add(d.optString("name", ""));
        }
        return names;
    }

    private static String customCreate(Context c, JSONObject a) {
        AgentBridge.Custom custom = AgentBridge.Custom.load(Stores.setting(c, K_CUSTOM));
        JSONObject preset = a.optJSONObject("preset");
        String err = custom.create(a.optString("name", ""), a.optString("description", ""),
                a.optString("wraps", ""), preset == null ? "{}" : preset.toString(), builtIn());
        if (err != null) return "Error: " + err;
        Stores.setSetting(c, K_CUSTOM, custom.save());
        return "✓ Custom tool saved (" + custom.size() + " in total). It runs "
                + custom.wraps(a.optString("name", "")) + " with the preset arguments; that tool's approval rules still apply.";
    }

    private static String customRemove(Context c, String name) {
        AgentBridge.Custom custom = AgentBridge.Custom.load(Stores.setting(c, K_CUSTOM));
        if (!custom.remove(name)) return "No custom tool named " + name + ".";
        Stores.setSetting(c, K_CUSTOM, custom.save());
        return "✓ Removed " + name + ".";
    }

    // ------------------------------------------------------------------ external MCP servers

    private static JSONArray servers(Context c) {
        try {
            String raw = Stores.setting(c, K_MCP);
            return raw == null || raw.isEmpty() ? new JSONArray() : new JSONArray(raw);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static JSONObject server(Context c, String name) {
        JSONArray all = servers(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject s = all.optJSONObject(i);
            if (s != null && s.optString("name", "").equalsIgnoreCase(name == null ? "" : name.trim())) return s;
        }
        return null;
    }

    private static String mcpAdd(Context c, JSONObject a) throws Exception {
        String name = a.optString("name", "").trim().toLowerCase(Locale.US);
        String url = a.optString("url", "").trim();
        String token = a.optString("token", "").trim();
        if (!name.matches("[a-z][a-z0-9_\\-]{1,31}")) return "Error: name must be 2-32 characters: a-z, 0-9, - and _.";
        String bad = McpClient.checkUrl(url);
        if (bad != null) return "Error: " + bad + ".";
        JSONArray all = servers(c);
        if (server(c, name) == null && all.length() >= McpClient.MAX_SERVERS) {
            return "Error: limit of " + McpClient.MAX_SERVERS + " servers reached. Remove one first.";
        }
        BuddyGuard.Decision d = BuddyGuard.requestApproval("Add MCP server \"" + name + "\"",
                "The agent will be able to call tools on this server and send it data from this chat:\n" + url
                        + (token.isEmpty() ? "" : "\n(with a credential)"), null, "mcp_add");
        if (!d.isApproved()) return "Denied by user: " + d.note;
        McpClient client = new McpClient(url, token, 30000);
        List<McpClient.Tool> tools;
        try {
            tools = client.tools();
        } catch (Exception e) {
            return "Error: the server did not answer as an MCP server (" + e.getMessage() + "). Nothing was saved.";
        }
        JSONArray next = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject s = all.optJSONObject(i);
            if (s != null && !s.optString("name", "").equals(name)) next.put(s);
        }
        next.put(new JSONObject().put("name", name).put("url", url).put("token", token));
        Stores.setSetting(c, K_MCP, next.toString());
        synchronized (CLIENTS) { CLIENTS.put(name, client); }
        log(c, "mcp_add", name + " " + url, true);
        return "✓ Server \"" + name + "\" added with " + tools.size() + " tools.\n" + toolLines(tools);
    }

    private static String mcpList(Context c) {
        JSONArray all = servers(c);
        if (all.length() == 0) return "No external MCP server yet. Use mcp_add(name, url, token).";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < all.length(); i++) {
            JSONObject s = all.optJSONObject(i);
            if (s != null) sb.append("- ").append(s.optString("name")).append(" → ").append(s.optString("url")).append('\n');
        }
        return sb.toString().trim();
    }

    private static McpClient client(Context c, String name) {
        String key = name == null ? "" : name.trim().toLowerCase(Locale.US);
        synchronized (CLIENTS) {
            McpClient have = CLIENTS.get(key);
            if (have != null) return have;
            JSONObject s = server(c, key);
            if (s == null) return null;
            McpClient made = new McpClient(s.optString("url"), s.optString("token"), 30000);
            CLIENTS.put(key, made);
            return made;
        }
    }

    private static String toolLines(List<McpClient.Tool> tools) {
        StringBuilder sb = new StringBuilder();
        for (McpClient.Tool t : tools) {
            sb.append("- ").append(t.name);
            if (!t.description.isEmpty()) sb.append(": ").append(clip(t.description.replace('\n', ' '), 160));
            sb.append('\n');
            if (sb.length() > 6000) {
                sb.append("…\n");
                break;
            }
        }
        return BuddyUntrusted.fenced("MCP_TOOLS", sb.toString().trim());
    }

    private static String mcpTools(Context c, String serverName) throws Exception {
        McpClient cl = client(c, serverName);
        if (cl == null) return "Error: no server named \"" + serverName + "\". " + mcpList(c);
        try {
            return toolLines(cl.tools());
        } catch (Exception e) {
            synchronized (CLIENTS) { CLIENTS.remove(serverName.trim().toLowerCase(Locale.US)); }
            return "Error: " + e.getMessage();
        }
    }

    private static String mcpCall(Context c, JSONObject a) {
        String serverName = a.optString("server", "");
        McpClient cl = client(c, serverName);
        if (cl == null) return "Error: no server named \"" + serverName + "\". " + mcpList(c);
        JSONObject args = a.optJSONObject("arguments");
        try {
            String out = cl.call(a.optString("tool", ""), args == null ? "{}" : args.toString());
            log(c, "mcp_call", serverName + "/" + a.optString("tool", ""), true);
            return BuddyUntrusted.fenced("MCP_RESULT", clip(out, MAX_RESULT));
        } catch (Exception e) {
            synchronized (CLIENTS) { CLIENTS.remove(serverName.trim().toLowerCase(Locale.US)); }
            return "Error: " + e.getMessage();
        }
    }

    private static String mcpRemove(Context c, String name) throws Exception {
        JSONArray all = servers(c);
        JSONArray next = new JSONArray();
        boolean found = false;
        for (int i = 0; i < all.length(); i++) {
            JSONObject s = all.optJSONObject(i);
            if (s == null) continue;
            if (s.optString("name", "").equalsIgnoreCase(name.trim())) found = true;
            else next.put(s);
        }
        if (!found) return "No server named " + name + ".";
        Stores.setSetting(c, K_MCP, next.toString());
        synchronized (CLIENTS) { CLIENTS.remove(name.trim().toLowerCase(Locale.US)); }
        return "✓ Removed " + name + ".";
    }

    // ------------------------------------------------------------------ memory

    private static String memorySave(Context c, String text) {
        if (LongMemory.looksSecret(text)) return "Not saved: this looks like a password, token or card number.";
        LongMemory.Note n = memory(c).add(text, LongMemory.KIND_TOOL);
        return n == null ? "Not saved: the note is empty." : "✓ Remembered (" + memory(c).size() + " notes).";
    }

    private static String memoryRecall(Context c, String query) {
        List<LongMemory.Note> hits = memory(c).recall(query, 12, 3000);
        if (hits.isEmpty()) return "Nothing stored about that (" + memory(c).size() + " notes in memory).";
        StringBuilder sb = new StringBuilder();
        for (LongMemory.Note n : hits) sb.append("- ").append(n.text).append('\n');
        return sb.toString().trim();
    }

    private static String memoryForget(Context c, String text) {
        int n = memory(c).forget(text);
        return n == 0 ? "No stored note matches that." : "✓ Forgot " + n + (n == 1 ? " note." : " notes.");
    }

    // ------------------------------------------------------------------ review

    private static String projectReview(JSONObject a) {
        JSONObject files = a.optJSONObject("files");
        Map<String, String> text = new LinkedHashMap<>();
        if (files != null) {
            for (Iterator<String> it = files.keys(); it.hasNext(); ) {
                String path = it.next();
                text.put(path, files.optString(path, ""));
            }
        }
        if (text.isEmpty()) text.putAll(chatFiles());
        if (text.isEmpty()) return "Error: no files to review. Pass files (path → content) or write the project in the chat first.";
        ProjectLint.Report rep = ProjectLint.review(text, new HashSet<>(text.keySet()));
        return rep.summary();
    }

    // ------------------------------------------------------------------ vibe checkpoints & search

    /** Saves a snapshot of the chat project before the team edits it. */
    private static String checkpointCreate(Context c, String label) {
        Map<String, String> files = chatFiles();
        if (files.isEmpty()) return "Error: the chat has no project files to checkpoint yet. Write or generate the files first.";
        VibeCheckpoints.Snapshot snap = VibeCheckpoints.create(c, files, label);
        if (snap == null) return "Error: could not save the checkpoint (nothing storable or too large).";
        log(c, "checkpoint_create", snap.summary(), true);
        return "✓ Checkpoint saved: " + snap.summary()
                + "\nRestore it later with checkpoint_restore(id) if an edit goes wrong.";
    }

    /** Lists the saved checkpoints, newest first. */
    private static String checkpointList(Context c) {
        List<VibeCheckpoints.Snapshot> snaps = VibeCheckpoints.list(c);
        if (snaps.isEmpty()) return "No checkpoints saved yet. Call checkpoint_create(label) before editing the project.";
        StringBuilder out = new StringBuilder("Saved checkpoints (newest first):\n");
        for (VibeCheckpoints.Snapshot s : snaps) out.append("- ").append(s.summary()).append('\n');
        return out.toString();
    }

    /** Rolls the chat project back to a saved snapshot; asks the user first, like every undo. */
    private static String checkpointRestore(Context c, String id) {
        VibeCheckpoints.Snapshot snap = VibeCheckpoints.get(c, id);
        if (snap == null) {
            List<VibeCheckpoints.Snapshot> snaps = VibeCheckpoints.list(c);
            if (snaps.isEmpty()) return "Error: no checkpoints exist. Save one first with checkpoint_create(label).";
            StringBuilder hint = new StringBuilder("Error: no checkpoint \"").append(clip(id, 60))
                    .append("\". Available ids:\n");
            for (VibeCheckpoints.Snapshot s : snaps) hint.append("- ").append(s.id).append(" · ").append(s.label).append('\n');
            return hint.toString();
        }
        BuddyGuard.Decision d = BuddyGuard.requestApproval("استرجاع نقطة أمان Vibe",
                "سيتم إرجاع ملفات المشروع في هذه المحادثة إلى الحالة المحفوظة:\n" + snap.summary(),
                null, "checkpoint_restore");
        if (!d.isApproved()) {
            log(c, "checkpoint_restore", "refused " + snap.id, false);
            return "Restore cancelled by the user.";
        }
        List<String> restored = writeChatFiles(snap.files);
        if (restored == null) return "Error: no open chat to restore into. Open the project chat and try again.";
        log(c, "checkpoint_restore", "restored " + snap.id, true);
        return "✓ Rolled back " + restored.size() + " files to checkpoint " + snap.id + " ("
                + snap.label + ").\nFenced restored paths:\n" + BuddyUntrusted.fenced("RESTORED_FILES",
                android.text.TextUtils.join("\n", restored));
    }

    /** Literal, case-insensitive search across every chat project file, with line numbers. */
    // ------------------------------------------------------------------ DSH (DeepSeek Harness)

    private static String dshStatus(Context c) {
        StringBuilder sb = new StringBuilder(DshEngine.statusLine(c));
        sb.append("\n\n— الوصول عن بُعد —\n").append(DshRemote.hostsLine(c));
        sb.append("\n— السوق — ").append(DshMarket.installedLine(c));
        return sb.toString();
    }

    private static String dshEngine(Context c, JSONObject args) {
        String action = args.optString("action", "status");
        if ("status".equals(action)) return DshEngine.statusLine(c);
        if ("prepare".equals(action)) return DshEngine.ensureRuntime(c);
        if ("stop".equals(action)) {
            DshForegroundService.stop(c);
            return DshEngine.exec(c, "stop", "");
        }
        String script = args.optString("script", args.optString("command", ""));
        DshForegroundService.start(c, "جلسة DSH تعمل");
        return DshEngine.exec(c, action.isEmpty() ? "exec" : action, script);
    }

    private static String dshRemotePair(Context c, String code) {
        if (code.isEmpty()) {
            return "مرّر رمز الاقتران من سطح المكتب (dshgo://pair#ticket=… أو رابط الخادم).\n"
                    + DshRemote.hostsLine(c);
        }
        return DshRemote.pair(c, code);
    }

    private static String dshRemoteCall(Context c, JSONObject args) {
        String method = args.optString("method", "session.send");
        if (!DshRemote.methodAllowed(method)) {
            return "طريقة غير مسموحة: " + method + " — المسموح: session.create, session.send, "
                    + "fs.read, fs.write, shell.exec, terminal.stream, status.get";
        }
        String params = args.optString("params", "{}");
        return DshRemote.call(c, args.optString("host", ""), method,
                params == null || params.trim().isEmpty() ? "{}" : params);
    }

    private static String dshMarket(Context c, JSONObject args) {
        String action = args.optString("action", "search");
        String query = args.optString("query", args.optString("name", ""));
        switch (action) {
            case "list": return DshMarket.search(c, "");
            case "installed": return DshMarket.installedLine(c);
            case "install": return query.isEmpty() ? "مرّر name الإضافة." : DshMarket.install(c, query);
            case "verify": {
                JSONArray all = DshMarket.catalog(c);
                for (int i = 0; i < all.length(); i++) {
                    JSONObject p = all.optJSONObject(i);
                    if (p != null && query.equals(p.optString("name", ""))) {
                        return query + ": " + DshMarket.verify(c, p);
                    }
                }
                return "لم أجد " + query + " في الكتالوج.";
            }
            default: return DshMarket.search(c, query);
        }
    }

    private static String searchFiles(Context c, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
        if (q.isEmpty()) return "Error: pass a query, e.g. search_files(query=\"onCreate\").";
        Map<String, String> files = chatFiles();
        if (files.isEmpty()) return "Error: the chat has no project files to search yet.";
        StringBuilder out = new StringBuilder();
        int hits = 0;
        for (Map.Entry<String, String> e : files.entrySet()) {
            String content = e.getValue() == null ? "" : e.getValue();
            String[] lines = content.split("\n", -1);
            List<String> matched = new ArrayList<>();
            for (int i = 0; i < lines.length && matched.size() < 12; i++) {
                if (lines[i].toLowerCase(Locale.US).contains(q)) matched.add((i + 1) + ": " + clip(lines[i], 160));
            }
            if (!matched.isEmpty()) {
                hits += matched.size();
                out.append(e.getKey()).append('\n');
                for (String m : matched) out.append("  ").append(m).append('\n');
                if (out.length() > MAX_RESULT) break;
            }
        }
        log(c, "search_files", q, true);
        if (hits == 0) return "No matches for \"" + clip(q, 60) + "\" in " + files.size() + " files.";
        return hits + " match(es) for \"" + clip(q, 60) + "\":\n" + BuddyUntrusted.fenced("SEARCH_RESULTS", out.toString());
    }

    // ------------------------------------------------------------------ shared

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…[" + (s.length() - max) + " more characters]";
    }

    private static void log(Context c, String tool, String summary, boolean approved) {
        try {
            BuddyDb.get(c).logAction(tool, summary, approved);
        } catch (Throwable ignored) { }
    }
}
