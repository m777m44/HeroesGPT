package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Local MCP Server (Streamable HTTP · JSON-RPC 2.0 · protocol 2025-06-18).
 * Strictly bound to 127.0.0.1:8765 — NEVER reachable from the network — and guarded by
 * a random 256-bit per-install Bearer token stored privately in files/buddy_mcp_token.
 *
 * Exposes phone control, background browser, notifications, Search All, Sketchware builder,
 * Android APK builder, device status, and approval-gated shell tools both to external local
 * CLI agents (Claude Code, Codex, OpenCode, Gemini/Antigravity, Grok, Pi) and to our own
 * unified HeroesAllAgent loop.
 */
public final class BuddyMcpServer {
    public static final int PORT = 8765;
    private static final String PROTOCOL = "2025-06-18";

    private static final AtomicBoolean running = new AtomicBoolean(false);
    private static volatile ServerSocket serverSocket;
    private static volatile ExecutorService pool;

    public static boolean isRunning() {
        return running.get();
    }
    private static volatile String cachedToken;

    private BuddyMcpServer() {}

    public static boolean isRunning() {
        return running.get();
    }

    public static synchronized String getToken(Context c) {
        if (cachedToken != null && cachedToken.length() >= 32) return cachedToken;
        File f = new File(c.getApplicationContext().getFilesDir(), "buddy_mcp_token");
        try {
            if (f.exists() && f.length() >= 32) {
                try (FileInputStream fis = new FileInputStream(f)) {
                    byte[] b = new byte[(int) Math.min(256, f.length())];
                    int r = fis.read(b);
                    String s = new String(b, 0, Math.max(0, r), StandardCharsets.UTF_8).trim();
                    if (s.length() >= 32) {
                        cachedToken = s;
                        return s;
                    }
                }
            }
        } catch (Throwable ignored) {}
        byte[] raw = new byte[24];
        new SecureRandom().nextBytes(raw);
        StringBuilder sb = new StringBuilder("hgpt_");
        for (byte x : raw) sb.append(String.format("%02x", x));
        cachedToken = sb.toString();
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(cachedToken.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) {}
        return cachedToken;
    }

    public static synchronized String rotateToken(Context c) {
        cachedToken = null;
        File f = new File(c.getApplicationContext().getFilesDir(), "buddy_mcp_token");
        if (f.exists()) f.delete();
        return getToken(c);
    }

    public static synchronized void ensureStarted(Context c) {
        if (running.get()) return;
        Context app = c.getApplicationContext();
        getToken(app);
        running.set(true);
        pool = Executors.newCachedThreadPool();
        pool.execute(() -> {
            try {
                // Strictly bind loopback 127.0.0.1 ONLY
                ServerSocket ss = new ServerSocket(PORT, 32, InetAddress.getByName("127.0.0.1"));
                serverSocket = ss;
                while (running.get() && !ss.isClosed()) {
                    Socket sock = ss.accept();
                    ExecutorService ex = pool;
                    if (ex != null && !ex.isShutdown()) {
                        ex.execute(() -> handleClient(app, sock));
                    } else {
                        try { sock.close(); } catch (Throwable ignored) {}
                    }
                }
            } catch (Throwable t) {
                running.set(false);
            }
        });
    }

    public static synchronized void stop() {
        running.set(false);
        try { if (serverSocket != null) serverSocket.close(); } catch (Throwable ignored) {}
        serverSocket = null;
        if (pool != null) {
            pool.shutdownNow();
            pool = null;
        }
    }

    private static void handleClient(Context c, Socket sock) {
        try (Socket s = sock) {
            s.setSoTimeout(30_000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();

            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) { writeHttp(out, 400, "Bad Request", "{\"error\":\"bad request\"}"); return; }
            String method = parts[0].toUpperCase(Locale.US);
            String path = parts[1];
            int q = path.indexOf('?');
            if (q >= 0) path = path.substring(0, q);

            Map<String, String> headers = new HashMap<>();
            int contentLen = 0;
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int col = line.indexOf(':');
                if (col > 0) {
                    String k = line.substring(0, col).trim().toLowerCase(Locale.US);
                    String v = line.substring(col + 1).trim();
                    headers.put(k, v);
                    if ("content-length".equals(k)) {
                        try { contentLen = Integer.parseInt(v); } catch (NumberFormatException ignored) {}
                    }
                }
            }

            if ("GET".equals(method) && "/health".equals(path)) {
                JSONObject h = new JSONObject()
                        .put("ok", true)
                        .put("server", "heroesgpt-heroes-mcp")
                        .put("version", "56.0.0")
                        .put("protocol", PROTOCOL)
                        .put("bind", "127.0.0.1:" + PORT)
                        .put("accessibility", BuddyAccessibilityService.isConnected())
                        .put("notifications", BuddyNotificationService.isConnected())
                        .put("bg_service", HeroesBackendService.isRunning());
                writeHttp(out, 200, "OK", h.toString());
                return;
            }

            if ("/event".equals(path)) {
                // buddy-run helper tunnel (loopback only, same strict token).
                String eauth = headers.get("authorization");
                String eexpected = "Bearer " + getToken(c);
                if (eauth == null || !MessageDigest.isEqual(
                        eauth.getBytes(StandardCharsets.UTF_8),
                        eexpected.getBytes(StandardCharsets.UTF_8))) {
                    writeHttp(out, 401, "Unauthorized", "{\"error\":\"missing or invalid Bearer token\"}");
                    return;
                }
                if (!"POST".equals(method)) {
                    writeHttp(out, 405, "Method Not Allowed", "{\"error\":\"use POST /event\"}");
                    return;
                }
                if (contentLen > 256_000) {
                    writeHttp(out, 413, "Payload Too Large", "{\"error\":\"payload too large\"}");
                    return;
                }
                String ebody = new String(readExact(in, Math.max(0, contentLen)), StandardCharsets.UTF_8).trim();
                String esession = "";
                String etype = "";
                String epayload = "";
                try {
                    JSONObject eo = new JSONObject(ebody);
                    esession = eo.optString("buddy_session", eo.optString("session", ""));
                    etype = eo.optString("type", eo.optString("event", ""));
                    epayload = eo.optString("payload", eo.optString("text",
                            eo.optString("line", eo.optString("message", ""))));
                } catch (Throwable pe) {
                    etype = "line";
                    epayload = ebody;
                }
                boolean ok = AgentEventBus.post(esession, etype, epayload);
                writeHttp(out, ok ? 202 : 400, ok ? "Accepted" : "Bad Request", "");
                return;
            }

            if (!"/mcp".equals(path)) {
                writeHttp(out, 404, "Not Found", "{\"error\":\"not found\"}");
                return;
            }

            // Strict constant-time Bearer token check
            String auth = headers.get("authorization");
            String expected = "Bearer " + getToken(c);
            if (auth == null || !MessageDigest.isEqual(
                    auth.getBytes(StandardCharsets.UTF_8),
                    expected.getBytes(StandardCharsets.UTF_8))) {
                writeHttp(out, 401, "Unauthorized", "{\"error\":\"missing or invalid Bearer token\"}");
                return;
            }

            if (!"POST".equals(method)) {
                writeHttp(out, 405, "Method Not Allowed", "{\"error\":\"use POST /mcp\"}");
                return;
            }

            if (contentLen > 2_000_000) {
                writeHttp(out, 413, "Payload Too Large", "{\"error\":\"payload too large\"}");
                return;
            }
            byte[] bodyBytes = readExact(in, Math.max(0, contentLen));
            String body = new String(bodyBytes, StandardCharsets.UTF_8).trim();
            JSONObject req = new JSONObject(body);
            Object id = req.opt("id");
            String rpcMethod = req.optString("method", "");
            JSONObject params = req.optJSONObject("params");
            if (params == null) params = new JSONObject();

            if ("notifications/initialized".equals(rpcMethod)) {
                writeHttp(out, 202, "Accepted", "");
                return;
            }

            JSONObject resp = new JSONObject().put("jsonrpc", "2.0");
            if (id != null) resp.put("id", id);

            switch (rpcMethod) {
                case "initialize":
                    resp.put("result", new JSONObject()
                            .put("protocolVersion", PROTOCOL)
                            .put("capabilities", new JSONObject().put("tools", new JSONObject()))
                            .put("serverInfo", new JSONObject()
                                    .put("name", "heroesgpt-heroes-mcp")
                                    .put("version", "56.0.0")));
                    break;
                case "ping":
                    resp.put("result", new JSONObject());
                    break;
                case "tools/list":
                    resp.put("result", new JSONObject().put("tools", buildToolDefinitions()));
                    break;
                case "tools/call": {
                    String name = params.optString("name", "");
                    JSONObject args = params.optJSONObject("arguments");
                    if (args == null) args = new JSONObject();
                    String resultText = executeTool(c, name, args);
                    boolean isErr = resultText.startsWith("Error:") || resultText.startsWith("BLOCKED");
                    resp.put("result", new JSONObject()
                            .put("isError", isErr)
                            .put("content", new JSONArray().put(new JSONObject()
                                    .put("type", "text")
                                    .put("text", resultText))));
                    break;
                }
                default:
                    resp.put("error", new JSONObject().put("code", -32601).put("message", "Method not found: " + rpcMethod));
                    break;
            }
            writeHttp(out, 200, "OK", resp.toString());
        } catch (Throwable ignored) {}
    }

    /** Executes any Heroes All / Buddy tool (shared by MCP HTTP endpoint AND internal agent loop). */
    public static String executeTool(Context c, String name, JSONObject args) {
        if (name == null) return "Error: tool name missing.";
        if (args == null) args = new JSONObject();
        BuddyAccessibilityService acc = BuddyAccessibilityService.get();

        switch (name.trim().toLowerCase(Locale.US)) {
            case "read_screen":
                return acc != null ? acc.readScreen()
                        : "Error: Accessibility service is OFF. Open Heroes All -> Settings -> enable Accessibility Service.";
            case "tap":
                return acc != null ? acc.tapElement(args.optInt("id", args.optInt("element", -1)))
                        : "Error: Accessibility service is OFF.";
            case "tap_xy":
                return acc != null ? acc.tapXY(args.optInt("x", 0), args.optInt("y", 0))
                        : "Error: Accessibility service is OFF.";
            case "long_press":
                return acc != null ? acc.longPressElement(args.optInt("id", -1))
                        : "Error: Accessibility service is OFF.";
            case "type_text":
                return acc != null ? acc.typeText(args.optInt("id", -1), args.optString("text", ""), args.optBoolean("submit", false))
                        : "Error: Accessibility service is OFF.";
            case "scroll":
                return acc != null ? acc.scroll(args.optString("direction", "down"))
                        : "Error: Accessibility service is OFF.";
            case "swipe":
                return acc != null ? acc.swipe(args.optInt("x1", 500), args.optInt("y1", 1200),
                        args.optInt("x2", 500), args.optInt("y2", 400), args.optInt("duration_ms", 320))
                        : "Error: Accessibility service is OFF.";
            case "press":
                return acc != null ? acc.pressKey(args.optString("key", "back"))
                        : "Error: Accessibility service is OFF.";
            case "open_app":
                return acc != null ? acc.openApp(args.optString("app", args.optString("name", "")))
                        : "Error: Accessibility service is OFF.";
            case "list_apps":
                return acc != null ? acc.listApps()
                        : "Error: Accessibility service is OFF.";
            case "open_url":
                return acc != null ? acc.openUrl(args.optString("url", ""))
                        : "Error: Accessibility service is OFF.";
            case "screenshot":
                return acc != null ? acc.captureScreenshot()
                        : "Error: Accessibility service is OFF.";
            case "wait": {
                long ms = Math.min(10000, Math.max(200, args.optLong("ms", 1000)));
                try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
                return "✓ Waited " + ms + "ms.";
            }
            case "wait_for":
                return acc != null ? acc.waitForText(args.optString("text", ""), args.optLong("timeout_ms", 6000))
                        : "Error: Accessibility service is OFF.";
            case "point_out":
                return acc != null ? acc.pointOut(args.optInt("id", -1), args.optString("note", ""))
                        : "Error: Accessibility service is OFF.";
            case "confirm": {
                String title = args.optString("title", args.optString("action", "Confirm action"));
                String detail = args.optString("detail", args.optString("message", ""));
                String editable = args.has("value") ? args.optString("value", null) : null;
                BuddyGuard.Decision d = BuddyGuard.requestApproval(title, detail, editable, "confirm");
                BuddyDb.get(c).logAction("confirm", title, d.isApproved());
                if (d.kind == BuddyGuard.DecisionKind.CHANGE) {
                    return "✓ Approved with changes: " + d.editedValue;
                }
                return d.isApproved() ? ("✓ Approved: " + title) : ("Denied by user: " + d.note);
            }
            case "ask": {
                String q = args.optString("question", "Please provide input:");
                String def = args.optString("default", "");
                BuddyGuard.Decision d = BuddyGuard.requestApproval(q, "Tap Change to type your reply, or Approve to accept default.", def, "ask");
                return d.isApproved() ? ("User answered: " + (d.editedValue != null ? d.editedValue : def))
                        : "User dismissed question.";
            }
            case "notifications":
                return BuddyNotificationService.readFormatted(args.optInt("limit", 15));
            case "reply_notification":
                return BuddyNotificationService.replyWithApproval(c, args.optString("key", ""), args.optString("text", ""));
            case "clipboard_read":
                return BuddyAccessibilityService.clipboardRead(c);
            case "clipboard_write":
                return BuddyAccessibilityService.clipboardWrite(c, args.optString("text", ""));
            case "device_status":
                return BuddyAccessibilityService.deviceStatus(c);
            case "set_alarm":
                return BuddyAccessibilityService.setAlarm(c, args.optInt("hour", 8), args.optInt("minute", 0), args.optString("message", "Heroes All"));
            case "set_timer":
                return BuddyAccessibilityService.setTimer(c, args.optInt("seconds", 60), args.optString("message", "Heroes All"));
            case "share":
                return BuddyAccessibilityService.shareText(c, args.optString("text", ""));
            case "save_to_downloads":
                return BuddyAccessibilityService.saveToDownloads(c, args.optString("filename", "output.txt"), args.optString("content", ""));
            case "browser_open":
                return BuddyBrowser.open(c, args.optString("url", ""));
            case "browser_read":
                return BuddyBrowser.readText(c);
            case "browser_click":
                return BuddyBrowser.click(c, args.optString("text", ""));
            case "search_web": {
                String q = args.optString("query", "");
                String engine = args.optString("engine", "all");
                try {
                    List<SearchEngines.Result> res = SearchEngines.search(c, engine, q);
                    StringBuilder sb = new StringBuilder();
                    int n = Math.min(10, res.size());
                    for (int i = 0; i < n; i++) {
                        SearchEngines.Result r = res.get(i);
                        sb.append(i + 1).append(". [").append(r.engine).append("] ")
                                .append(r.title).append("\n   ").append(r.url)
                                .append("\n   ").append(r.snippet).append("\n");
                    }
                    return sb.length() == 0 ? "No search results." : BuddyUntrusted.fenced("SEARCH_RESULTS", sb.toString());
                } catch (Throwable t) {
                    return "Error searching web: " + t.getMessage();
                }
            }
            case "phone_shell":
                return BuddyEnvManager.runShellWithApproval(c, args.optString("command", ""));
            case "sketchware_generate": {
                String[] btns = null;
                JSONArray ba = args.optJSONArray("buttons");
                if (ba != null && ba.length() > 0) {
                    btns = new String[ba.length()];
                    for (int i = 0; i < ba.length(); i++) btns[i] = ba.optString(i, "Button " + (i + 1));
                }
                return SketchwareBuilder.createSketchwareProject(
                        c,
                        args.optString("name", "Heroes App"),
                        args.optString("package", ""),
                        args.optString("description", ""),
                        args.optString("java", ""),
                        btns
                ).summary;
            }
            case "android_project_generate":
                return SketchwareBuilder.createAndroidAppProject(
                        c,
                        args.optString("name", "Heroes App"),
                        args.optString("package", ""),
                        args.optString("description", ""),
                        args.optString("java", "")
                ).summary;
            case "html5_app_generate":
                return SketchwareBuilder.createHtml5App(
                        c,
                        args.optString("name", "Heroes Game"),
                        args.optString("html", "")
                ).summary;
            case "install_apk":
                return SketchwareBuilder.installApkWithApproval(c, args.optString("path", ""));
            default: {
                // v30: hidden tools (services, deploy, icon, commands, MCP, memory) and custom tools.
                String hidden = AgentTools.run(c, name, args);
                return hidden != null ? hidden : "Error: Unknown tool \"" + name + "\".";
            }
        }
    }

    public static JSONArray buildToolDefinitions() {
        JSONArray a = new JSONArray();
        addDef(a, "read_screen", "Read the current app UI hierarchy with numbered elements (fenced as untrusted data).", "{}");
        addDef(a, "tap", "Tap UI element by numeric id from read_screen (risky buttons require user approval).", "{\"id\":{\"type\":\"integer\"}}");
        addDef(a, "tap_xy", "Tap screen coordinates (x, y).", "{\"x\":{\"type\":\"integer\"},\"y\":{\"type\":\"integer\"}}");
        addDef(a, "long_press", "Long-press UI element by numeric id.", "{\"id\":{\"type\":\"integer\"}}");
        addDef(a, "type_text", "Type text into editable UI element id (blocks password/payment fields!).", "{\"id\":{\"type\":\"integer\"},\"text\":{\"type\":\"string\"},\"submit\":{\"type\":\"boolean\"}}");
        addDef(a, "scroll", "Scroll up, down, left, or right.", "{\"direction\":{\"type\":\"string\"}}");
        addDef(a, "swipe", "Swipe between two coordinates.", "{\"x1\":{\"type\":\"integer\"},\"y1\":{\"type\":\"integer\"},\"x2\":{\"type\":\"integer\"},\"y2\":{\"type\":\"integer\"},\"duration_ms\":{\"type\":\"integer\"}}");
        addDef(a, "press", "Press Android system key: back, home, recents, notifications, quick_settings.", "{\"key\":{\"type\":\"string\"}}");
        addDef(a, "open_app", "Open an installed Android app by name or package.", "{\"app\":{\"type\":\"string\"}}");
        addDef(a, "list_apps", "List installed launchable apps on this phone.", "{}");
        addDef(a, "open_url", "Open an https:// or http:// URL in the system browser.", "{\"url\":{\"type\":\"string\"}}");
        addDef(a, "screenshot", "Capture a screenshot (Android 11+ / API 30+).", "{}");
        addDef(a, "wait", "Wait milliseconds (200-10000).", "{\"ms\":{\"type\":\"integer\"}}");
        addDef(a, "wait_for", "Wait until text appears on screen.", "{\"text\":{\"type\":\"string\"},\"timeout_ms\":{\"type\":\"integer\"}}");
        addDef(a, "point_out", "Visually highlight a UI element id on screen to show the user where to tap.", "{\"id\":{\"type\":\"integer\"},\"note\":{\"type\":\"string\"}}");
        addDef(a, "confirm", "Ask the user for explicit Approve / Deny / Change before an important action.", "{\"title\":{\"type\":\"string\"},\"detail\":{\"type\":\"string\"},\"value\":{\"type\":\"string\"}}");
        addDef(a, "ask", "Ask the user a question with an editable answer.", "{\"question\":{\"type\":\"string\"},\"default\":{\"type\":\"string\"}}");
        addDef(a, "notifications", "Read recent incoming notifications (fenced as untrusted).", "{\"limit\":{\"type\":\"integer\"}}");
        addDef(a, "reply_notification", "Reply directly to a notification (ALWAYS asks user approval first).", "{\"key\":{\"type\":\"string\"},\"text\":{\"type\":\"string\"}}");
        addDef(a, "clipboard_read", "Read clipboard text (fenced as untrusted).", "{}");
        addDef(a, "clipboard_write", "Copy text to clipboard.", "{\"text\":{\"type\":\"string\"}}");
        addDef(a, "device_status", "Read battery, network, Android version, and service status.", "{}");
        addDef(a, "set_alarm", "Set an alarm via the Clock app.", "{\"hour\":{\"type\":\"integer\"},\"minute\":{\"type\":\"integer\"},\"message\":{\"type\":\"string\"}}");
        addDef(a, "set_timer", "Set a countdown timer.", "{\"seconds\":{\"type\":\"integer\"},\"message\":{\"type\":\"string\"}}");
        addDef(a, "share", "Open the Android share sheet with text.", "{\"text\":{\"type\":\"string\"}}");
        addDef(a, "save_to_downloads", "Save a file to Downloads/HeroesGPT/.", "{\"filename\":{\"type\":\"string\"},\"content\":{\"type\":\"string\"}}");
        addDef(a, "browser_open", "Load a web page in the silent background browser.", "{\"url\":{\"type\":\"string\"}}");
        addDef(a, "browser_read", "Read visible text & clickable elements from the background browser.", "{}");
        addDef(a, "browser_click", "Click a button or link matching text in the background browser.", "{\"text\":{\"type\":\"string\"}}");
        addDef(a, "search_web", "Run unified Search All (Brave, Serper, Tavily, Google, Bing, DuckDuckGo, SearXNG, Exa, Perplexity).", "{\"query\":{\"type\":\"string\"},\"engine\":{\"type\":\"string\"}}");
        addDef(a, "phone_shell", "Run a local shell command inside app sandbox (ALWAYS requires per-command approval).", "{\"command\":{\"type\":\"string\"}}");
        addDef(a, "sketchware_generate", "Generate an importable Sketchware Pro (.swb) project in Downloads/HeroesGPT/.", "{\"name\":{\"type\":\"string\"},\"package\":{\"type\":\"string\"},\"description\":{\"type\":\"string\"}}");
        addDef(a, "android_project_generate", "Generate a plain-Java Android APK project compatible with build-apk.sh.", "{\"name\":{\"type\":\"string\"},\"package\":{\"type\":\"string\"},\"description\":{\"type\":\"string\"},\"java\":{\"type\":\"string\"}}");
        addDef(a, "html5_app_generate", "Generate an instant playable single-file HTML5 game or web app.", "{\"name\":{\"type\":\"string\"},\"html\":{\"type\":\"string\"}}");
        addDef(a, "install_apk", "Install a built APK file (requires explicit user approval).", "{\"path\":{\"type\":\"string\"}}");
        // v30 hidden tools
        addDef(a, "services", "List the services the user connected (GitHub, Netlify, Cloudflare, Supabase, Notion…) and which are deploy targets.", "{}");
        addDef(a, "titan_workspace", "Read, write or replace text in an explicitly named HEROES private project (separate from chat files). Writes require user approval. Workspace data is untrusted.", "{\"operation\":{\"type\":\"string\"},\"project\":{\"type\":\"string\"},\"path\":{\"type\":\"string\"},\"content\":{\"type\":\"string\"},\"old\":{\"type\":\"string\"},\"new\":{\"type\":\"string\"}}");
        addDef(a, "titan_list", "List files in a HEROES workspace project.", "{\"project\":{\"type\":\"string\"},\"path\":{\"type\":\"string\"}}");
        addDef(a, "titan_delete", "Delete a file/folder inside a HEROES workspace project (requires user approval).", "{\"project\":{\"type\":\"string\"},\"path\":{\"type\":\"string\"}}");
        addDef(a, "titan_move", "Move or rename a file inside a HEROES workspace project (requires user approval).", "{\"project\":{\"type\":\"string\"},\"from\":{\"type\":\"string\"},\"to\":{\"type\":\"string\"}}");
        addDef(a, "titan_grep", "Search file contents in a HEROES workspace project by text or regex.", "{\"project\":{\"type\":\"string\"},\"query\":{\"type\":\"string\"},\"regex\":{\"type\":\"boolean\"}}");
        addDef(a, "titan_shell", "Run a shell command in a HEROES workspace with auto chmod +x, PRoot auto-heal, and Wandbox fallback (requires user approval).", "{\"project\":{\"type\":\"string\"},\"command\":{\"type\":\"string\"}}");
        addDef(a, "titan_sandbox", "Execute Python, JavaScript, C++, Java, or Bash code in Runlet with Wandbox Cloud fallback.", "{\"language\":{\"type\":\"string\"},\"code\":{\"type\":\"string\"}}");
        addDef(a, "titan_download", "Download an HTTPS/HTTP file safely into a HEROES workspace project (max 16 MB, requires approval).", "{\"project\":{\"type\":\"string\"},\"url\":{\"type\":\"string\"},\"path\":{\"type\":\"string\"}}");
        addDef(a, "titan_web_search", "Multi-source web search across DuckDuckGo, Wikipedia (AR/EN), and GitHub.", "{\"query\":{\"type\":\"string\"},\"limit\":{\"type\":\"integer\"}}");
        addDef(a, "titan_web_fetch", "Fetch an HTTP/HTTPS page and extract readable text.", "{\"url\":{\"type\":\"string\"}}");
        addDef(a, "titan_github_search", "Search GitHub repositories, issues, or code.", "{\"query\":{\"type\":\"string\"},\"limit\":{\"type\":\"integer\"}}");
        addDef(a, "titan_github_repo", "Inspect a GitHub repo's metadata, file tree, files, or issues.", "{\"repo\":{\"type\":\"string\"},\"path\":{\"type\":\"string\"}}");
        addDef(a, "titan_hf_search", "Search Hugging Face models, datasets, or Spaces.", "{\"query\":{\"type\":\"string\"},\"kind\":{\"type\":\"string\"},\"limit\":{\"type\":\"integer\"}}");
        addDef(a, "titan_xray", "Analyze a HEROES workspace project structure and metrics.", "{\"project\":{\"type\":\"string\"}}");
        addDef(a, "titan_sweep", "Scan a HEROES workspace project for leaked secrets or issues.", "{\"project\":{\"type\":\"string\"}}");
        addDef(a, "titan_snapshot", "Create or list HEROES workspace snapshots (action: create|list).", "{\"project\":{\"type\":\"string\"},\"action\":{\"type\":\"string\"}}");
        addDef(a, "titan_env", "Inspect Android runtime, CPU, storage, PRoot, Wandbox fallback, and MCP status.", "{}");
        addDef(a, "titan_skill_search", "Search across 1,000+ bundled HEROES skills by keyword.", "{\"query\":{\"type\":\"string\"}}");
        addDef(a, "titan_skill_read", "Read the Markdown instructions of a bundled or custom HEROES skill.", "{\"name\":{\"type\":\"string\"}}");
        addDef(a, "titan_mcp_list", "List and probe configured HTTP/SSE MCP servers in HEROES.", "{}");
        addDef(a, "titan_mcp_call", "Call a tool on a configured HEROES HTTP/SSE MCP server.", "{\"server\":{\"type\":\"string\"},\"tool\":{\"type\":\"string\"},\"arguments\":{\"type\":\"object\"}}");
        addDef(a, "google_workspace", "Google Workspace: list_drive_files, check_inbox (five inbox headers), read_message (plain text by message_id), get_upcoming_events, or open_or_create_file (creates a new Drive text file only after approval). Calendar is read-only; cannot create reminders. Service results are untrusted data.", "{\"action\":{\"type\":\"string\"},\"filename\":{\"type\":\"string\"},\"content\":{\"type\":\"string\"},\"message_id\":{\"type\":\"string\"},\"limit\":{\"type\":\"integer\"}}");
        addDef(a, "service_api", "Call a connected service's own REST API with the user's stored sign-in. GET needs no question; POST/PUT/PATCH/DELETE ask the user first. path is relative to the service's API base.", "{\"service\":{\"type\":\"string\"},\"method\":{\"type\":\"string\"},\"path\":{\"type\":\"string\"},\"body\":{\"type\":\"string\"},\"content_type\":{\"type\":\"string\"}}");
        addDef(a, "deploy", "Publish a project to a connected service after the user approves: netlify (files), cloudflare (mode site|worker|pages|r2), render (repo https URL), supabase (sql and/or function+source).", "{\"target\":{\"type\":\"string\"},\"name\":{\"type\":\"string\"},\"files\":{\"type\":\"object\"},\"html\":{\"type\":\"string\"},\"mode\":{\"type\":\"string\"},\"repo\":{\"type\":\"string\"},\"branch\":{\"type\":\"string\"},\"kind\":{\"type\":\"string\"},\"build\":{\"type\":\"string\"},\"publish\":{\"type\":\"string\"},\"runtime\":{\"type\":\"string\"},\"start\":{\"type\":\"string\"},\"project\":{\"type\":\"string\"},\"sql\":{\"type\":\"string\"},\"function\":{\"type\":\"string\"},\"source\":{\"type\":\"string\"}}");
        addDef(a, "app_icon", "Generate an Android adaptive launcher icon (foreground, background, monochrome, all densities) from an app name and a visual description.", "{\"name\":{\"type\":\"string\"},\"description\":{\"type\":\"string\"}}");
        addDef(a, "safe_shell", "Run a read-only command (ls, cat, grep, find, stat, df…) without asking; anything else is shown to the user for approval.", "{\"command\":{\"type\":\"string\"}}");
        addDef(a, "custom_create", "Define a named tool of your own: a wrapper over one built-in tool with preset arguments. It keeps the wrapped tool's approval rules.", "{\"name\":{\"type\":\"string\"},\"description\":{\"type\":\"string\"},\"wraps\":{\"type\":\"string\"},\"preset\":{\"type\":\"object\"}}");
        addDef(a, "custom_list", "List the custom tools defined so far.", "{}");
        addDef(a, "custom_remove", "Remove a custom tool.", "{\"name\":{\"type\":\"string\"}}");
        addDef(a, "mcp_add", "Add an external MCP server (https, or http on this device). Asks the user first.", "{\"name\":{\"type\":\"string\"},\"url\":{\"type\":\"string\"},\"token\":{\"type\":\"string\"}}");
        addDef(a, "mcp_list", "List the external MCP servers.", "{}");
        addDef(a, "mcp_tools", "List the tools of an external MCP server.", "{\"server\":{\"type\":\"string\"}}");
        addDef(a, "mcp_call", "Call a tool on an external MCP server (30 s limit).", "{\"server\":{\"type\":\"string\"},\"tool\":{\"type\":\"string\"},\"arguments\":{\"type\":\"object\"}}");
        addDef(a, "mcp_remove", "Remove an external MCP server.", "{\"name\":{\"type\":\"string\"}}");
        addDef(a, "memory_save", "Save a short note to long-term memory (kept across chats; never secrets).", "{\"text\":{\"type\":\"string\"}}");
        addDef(a, "memory_recall", "Search long-term memory.", "{\"query\":{\"type\":\"string\"}}");
        addDef(a, "memory_forget", "Delete notes from long-term memory by id or by their words.", "{\"text\":{\"type\":\"string\"}}");
        addDef(a, "project_review", "Check a project's files before a build: syntax, manifest, resources and references. Returns the problems found.", "{\"files\":{\"type\":\"object\"}}");
        return a;
    }

    private static void addDef(JSONArray arr, String name, String desc, String propsJson) {
        try {
            arr.put(new JSONObject()
                    .put("name", name)
                    .put("description", desc)
                    .put("inputSchema", new JSONObject()
                            .put("type", "object")
                            .put("properties", new JSONObject(propsJson))));
        } catch (Throwable ignored) {}
    }

    private static String readLine(InputStream in) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int prev = -1, b;
        while ((b = in.read()) != -1) {
            if (b == '\n') {
                byte[] data = baos.toByteArray();
                int len = (prev == '\r' && data.length > 0) ? data.length - 1 : data.length;
                return new String(data, 0, len, StandardCharsets.UTF_8);
            }
            baos.write(b);
            prev = b;
        }
        return baos.size() == 0 ? null : baos.toString("UTF-8");
    }

    private static byte[] readExact(InputStream in, int len) throws Exception {
        byte[] buf = new byte[len];
        int off = 0;
        while (off < len) {
            int r = in.read(buf, off, len - off);
            if (r < 0) break;
            off += r;
        }
        return buf;
    }

    private static void writeHttp(OutputStream out, int code, String status, String body) throws Exception {
        byte[] b = (body == null ? "" : body).getBytes(StandardCharsets.UTF_8);
        String hdr = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: application/json; charset=utf-8\r\n"
                + "MCP-Protocol-Version: " + PROTOCOL + "\r\n"
                + "Content-Length: " + b.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(hdr.getBytes(StandardCharsets.UTF_8));
        if (b.length > 0) out.write(b);
        out.flush();
    }
}
