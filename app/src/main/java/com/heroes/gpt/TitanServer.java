package com.heroes.gpt;

import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;


/**
 * A loopback-only HTTP host for the HEROES workspace UI and JSON-RPC 2.0 MCP bridge.
 *
 * Implements the workspace, skills, tools, provider relay, encrypted vault, and MCP
 * server API natively on Android without requiring desktop Python.
 */
final class TitanServer {
    static final int MAX_BODY = 16 * 1024 * 1024;
    private static TitanServer instance;
    private final Context c;
    private final ServerSocket socket;
    private final String setupToken;
    private final Map<String, TitanRun> runs = new ConcurrentHashMap<>();
    private final Map<String, JSONObject> jobs = new ConcurrentHashMap<>();
    private final Map<String, Integer> loginFails = new ConcurrentHashMap<>();
    private final Map<String, Long> loginLockUntil = new ConcurrentHashMap<>();
    private volatile boolean running = true;
    private Thread acceptThread;
    private static JSONArray skillsCache;

    private TitanServer(Context context) throws Exception {
        c = context.getApplicationContext();
        TitanStore.init(c);
        socket = new ServerSocket(0, 40, InetAddress.getByName("127.0.0.1"));
        setupToken = TitanStore.randomHex(24);
    }

    static synchronized TitanServer get(Context c) throws Exception {
        if (instance == null || !instance.running) instance = new TitanServer(c);
        return instance;
    }

    int port() {
        return socket.getLocalPort();
    }

    boolean isRunning() {
        return running && acceptThread != null && acceptThread.isAlive();
    }

    String baseUrl() {
        return "http://127.0.0.1:" + socket.getLocalPort();
    }

    String url() {
        return baseUrl() + "/?t=" + setupToken;
    }

    void start() {
        if (acceptThread != null) return;
        acceptThread = new Thread(() -> {
            while (running) {
                try {
                    Socket s = socket.accept();
                    new Thread(() -> handleSocket(s), "titan-http").start();
                } catch (Exception e) {
                    if (running) try { Thread.sleep(50); } catch (Exception ignored) { }
                }
            }
        }, "titan-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    void stop() {
        running = false;
        try { socket.close(); } catch (Exception ignored) { }
        for (TitanRun r : runs.values()) r.stop();
        instance = null;
    }

    private static final class ApiError extends Exception {
        final int code;
        ApiError(String message) { this(message, 400); }
        ApiError(String message, int code) { super(message); this.code = code; }
    }

    private static final class Request {
        String method, path, query, body = "";
        String remoteIp = "127.0.0.1";
        String setCookie = null;
        final Map<String, String> headers = new LinkedHashMap<>();
        final Map<String, String> queryMap = new LinkedHashMap<>();
    }

    private void handleSocket(Socket s) {
        try {
            s.setSoTimeout(0);
            InputStream in = new BufferedInputStream(s.getInputStream());
            String head = readHeaders(in);
            if (head.isEmpty()) { s.close(); return; }
            String[] lines = head.split("\\r?\\n");
            String[] first = lines[0].split(" ");
            if (first.length < 2) { s.close(); return; }
            Request req = new Request();
            req.remoteIp = s.getInetAddress() == null ? "127.0.0.1" : s.getInetAddress().getHostAddress();
            req.method = first[0].toUpperCase(Locale.US);
            String target = first[1];
            int q = target.indexOf('?');
            req.path = decode(q >= 0 ? target.substring(0, q) : target);
            req.query = q >= 0 ? target.substring(q + 1) : "";
            parseQuery(req.query, req.queryMap);
            int length = 0;
            for (int i = 1; i < lines.length; i++) {
                int p = lines[i].indexOf(':');
                if (p <= 0) continue;
                String k = lines[i].substring(0, p).trim().toLowerCase(Locale.US);
                String v = lines[i].substring(p + 1).trim();
                req.headers.put(k, v);
                if (k.equals("content-length")) {
                    try { length = Integer.parseInt(v); } catch (Exception ignored) { }
                }
            }
            if (length > MAX_BODY) {
                sendJson(s.getOutputStream(), 413, error("Request too large"));
                s.close(); return;
            }
            if (length > 0) {
                byte[] data = new byte[length];
                int off = 0, n;
                while (off < length && (n = in.read(data, off, length - off)) > 0) off += n;
                req.body = new String(data, 0, off, StandardCharsets.UTF_8);
            }
            OutputStream out = s.getOutputStream();
            try {
                if (isStream(req)) {
                    streamRun(req, out);
                } else if (isStatic(req.path)) {
                    serveStatic(req.path, out);
                } else if (req.path.equals("/api/file/raw")) {
                    if (sessionUser(req) == null) sendJson(out, 401, error("auth"));
                    else serveWorkspaceFile(req, out);
                } else {
                    Object result = route(req);
                    String extra = req.setCookie != null ? ("Set-Cookie: " + req.setCookie + "\r\n") : null;
                    sendJson(out, 200, result, extra);
                }
            } catch (ApiError e) {
                sendJson(out, e.code, error(e.getMessage()));
            } catch (Exception e) {
                sendJson(out, 500, error(e.getMessage() == null ? "Internal HEROESGPT error" : e.getMessage()));
            }
            try { out.flush(); } catch (Exception ignored) { }
            try { s.close(); } catch (Exception ignored) { }
        } catch (Exception e) {
            try { s.close(); } catch (Exception ignored) { }
        }
    }

    private static String readHeaders(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int state = 0;
        while (out.size() < 65536) {
            int b = in.read();
            if (b < 0) break;
            out.write(b);
            if ((state == 0 || state == 2) && b == '\r') state++;
            else if ((state == 1 || state == 3) && b == '\n') {
                state++;
                if (state == 4) break;
            } else state = 0;
        }
        return out.toString("UTF-8");
    }

    private static String decode(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private static void parseQuery(String query, Map<String, String> out) {
        if (query == null || query.isEmpty()) return;
        for (String part : query.split("&")) {
            int p = part.indexOf('=');
            String k = decode(p >= 0 ? part.substring(0, p) : part);
            String v = decode(p >= 0 ? part.substring(p + 1) : "");
            out.put(k, v);
        }
    }

    private static JSONObject error(String message) {
        JSONObject o = new JSONObject();
        try { o.put("error", message); } catch (Exception ignored) { }
        return o;
    }

    private static void sendJson(OutputStream out, int code, Object body) throws Exception {
        sendJson(out, code, body, null);
    }

    private static void sendJson(OutputStream out, int code, Object body, String extraHeaders) throws Exception {
        byte[] data = (body instanceof String ? (String) body : String.valueOf(body))
                .getBytes(StandardCharsets.UTF_8);
        if (!(body instanceof String) && body instanceof JSONObject) {
            data = ((JSONObject) body).toString().getBytes(StandardCharsets.UTF_8);
        } else if (!(body instanceof String) && body instanceof JSONArray) {
            data = ((JSONArray) body).toString().getBytes(StandardCharsets.UTF_8);
        }
        sendBytes(out, code, data, "application/json; charset=utf-8", extraHeaders);
    }

    private static void sendBytes(OutputStream out, int code, byte[] data, String type) throws Exception {
        sendBytes(out, code, data, type, null);
    }

    private static void sendBytes(OutputStream out, int code, byte[] data, String type,
                                  String extraHeaders) throws Exception {
        String status = code == 200 ? "OK" : code == 400 ? "Bad Request" : code == 401 ? "Unauthorized"
                : code == 403 ? "Forbidden" : code == 404 ? "Not Found" : code == 409 ? "Conflict"
                : code == 413 ? "Payload Too Large" : code == 429 ? "Too Many Requests"
                : code == 502 ? "Bad Gateway" : "Internal Server Error";
        OutputStream w = out;
        w.write(("HTTP/1.1 " + code + " " + status + "\r\n").getBytes(StandardCharsets.US_ASCII));
        w.write(("Content-Type: " + type + "\r\n").getBytes(StandardCharsets.US_ASCII));
        w.write(("Content-Length: " + data.length + "\r\n").getBytes(StandardCharsets.US_ASCII));
        if (extraHeaders != null && !extraHeaders.isEmpty()) {
            w.write(extraHeaders.getBytes(StandardCharsets.UTF_8));
        }
        w.write("Cache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n"
                .getBytes(StandardCharsets.US_ASCII));
        w.write(data);
    }

    private boolean isStatic(String path) {
        return path.equals("/") || path.equals("/chat") || path.equals("/chat.html")
                || path.equals("/admin") || path.equals("/index.html") || path.equals("/dashboard")
                || path.matches("^/s/[a-f0-9]{12}$") || path.equals("/app.js") || path.equals("/app.css")
                || path.equals("/titan-logo.svg") || path.equals("/favicon.ico")
                || path.startsWith("/fonts/") || path.startsWith("/animations/")
                || path.startsWith("/i18/");
    }

    private void serveStatic(String path, OutputStream out) throws Exception {
        if (path.equals("/") || path.equals("/chat") || path.equals("/chat.html")
                || path.equals("/admin") || path.equals("/index.html") || path.equals("/dashboard")
                || path.matches("^/s/[a-f0-9]{12}$")) {
            sendBytes(out, 200, readAsset("titan/index.html"), "text/html; charset=utf-8");
            return;
        }
        if (path.equals("/i18/index.json")) {
            JSONArray langs = new JSONArray();
            try {
                String[] files = c.getAssets().list("titan/i18");
                java.util.Arrays.sort(files);
                for (String f : files) {
                    if (!f.endsWith(".json")) continue;
                    try {
                        JSONObject root = new JSONObject(new String(readAsset("titan/i18/" + f), StandardCharsets.UTF_8));
                        JSONObject meta = root.optJSONObject("_meta");
                        if (meta == null) meta = new JSONObject().put("code", f.replace(".json", ""));
                        langs.put(meta);
                    } catch (Exception ignored) { }
                }
            } catch (Exception ignored) { }
            sendJson(out, 200, langs);
            return;
        }
        String rel;
        if (path.equals("/app.js") || path.equals("/app.css") || path.equals("/titan-logo.svg")) {
            rel = "titan/static" + path;
        } else if (path.equals("/favicon.ico")) {
            rel = "titan/static/titan-logo.svg";
        } else if (path.startsWith("/i18/")) {
            rel = "titan/" + path.substring(1);
        } else {
            rel = "titan/static" + path;
        }
        String type = rel.endsWith(".js") ? "application/javascript; charset=utf-8"
                : rel.endsWith(".css") ? "text/css; charset=utf-8"
                : rel.endsWith(".svg") ? "image/svg+xml"
                : rel.endsWith(".json") ? "application/json; charset=utf-8"
                : rel.endsWith(".woff2") ? "font/woff2" : rel.endsWith(".woff") ? "font/woff"
                : rel.endsWith(".tgs") ? "application/gzip" : "application/octet-stream";
        sendBytes(out, 200, readAsset(rel), type);
    }

    private byte[] readAsset(String path) throws Exception {
        InputStream in = c.getAssets().open(path);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toByteArray();
    }

    private boolean isStream(Request req) {
        return req.path.matches("^/api/chats/[a-f0-9]{12}/stream$");
    }

    private Object route(Request req) throws Exception {
        String p = req.path;
        if (p.equals("/api/health")) return health();
        if (p.startsWith("/api/auth/")) return auth(req);
        String user = sessionUser(req);
        if (user == null) throw new ApiError("auth", 401);
        if (p.equals("/api/mcp/rpc") && req.method.equals("POST")) return handleMcpRpc(jsonBody(req));
        if (p.equals("/api/app/boot")) {
            seedProviders();
            return boot();
        }
        if (p.equals("/api/app/warm")) return new JSONObject().put("ok", true);
        if (p.equals("/api/overview")) return overview();
        if (p.equals("/api/presets")) return presets();
        if (p.equals("/api/providers")) {
            if (req.method.equals("GET")) return listProviders();
            if (req.method.equals("POST")) return saveProvider(jsonBody(req));
        }
        if (p.equals("/api/providers/connect")) return connectProvider(jsonBody(req));
        if (p.equals("/api/provider-probe")) {
            JSONObject b = jsonBody(req);
            String key = b.optString("api_key", "");
            if ((key.isEmpty() || key.startsWith("••••")) && !b.optString("name").isEmpty()) {
                JSONObject old = providerConfig(b.optString("name"));
                if (old != null) {
                    b.put("api_key", old.optString("api_key"));
                    if (!b.has("headers")) b.put("headers", old.optJSONObject("headers"));
                }
            }
            return new JSONObject().put("models", fetchModels(b));
        }
        Matcher m = Pattern.compile("^/api/providers/([^/]+)/fetch-models$").matcher(p);
        if (m.find()) {
            JSONObject cfg = providerConfig(m.group(1));
            if (cfg == null) throw new ApiError("Provider not found", 404);
            return new JSONObject().put("models", fetchModels(cfg));
        }
        m = Pattern.compile("^/api/providers/([^/]+)/sync$").matcher(p);
        if (m.find()) return syncProvider(m.group(1));
        m = Pattern.compile("^/api/providers/([^/]+)$").matcher(p);
        if (m.find() && req.method.equals("DELETE")) return deleteProvider(m.group(1));
        if (p.equals("/api/models")) {
            if (req.method.equals("GET")) return listModels();
            if (req.method.equals("POST")) {
                JSONObject b = jsonBody(req);
                return addModel(b.optString("name"), b.optString("provider"));
            }
            if (req.method.equals("DELETE")) {
                return deleteModel(req.queryMap.get("name"), req.queryMap.get("provider"));
            }
        }
        if (p.equals("/api/models/default") && req.method.equals("POST")) {
            String name = jsonBody(req).optString("name");
            TitanStore.db().put("default_model", name);
            TitanStore.save();
            return new JSONObject().put("ok", true).put("default_model", name);
        }
        m = Pattern.compile("^/api/modalities/(.+)$").matcher(p);
        if (m.find() && req.method.equals("PUT")) {
            TitanStore.obj(TitanStore.db(), "modalities").put(m.group(1), jsonBody(req).optJSONArray("mods"));
            TitanStore.save();
            return new JSONObject().put("ok", true);
        }
        if (p.equals("/api/test")) return testModel(jsonBody(req));
        if (p.equals("/api/generate")) return generate(jsonBody(req));
        if (p.equals("/api/skills/describe")) return describeSkill(jsonBody(req));
        if (p.equals("/api/service-files")) {
            if (req.method.equals("GET")) return listCustom("custom_tools", "service_files");
            if (req.method.equals("POST")) return saveServiceFile(jsonBody(req));
        }
        m = Pattern.compile("^/api/service-files/([^/]+)$").matcher(p);
        if (m.find()) {
            if (req.method.equals("GET")) return getCustom("custom_tools", m.group(1));
            if (req.method.equals("DELETE")) return deleteCustom("custom_tools", m.group(1));
        }
        if (p.equals("/api/local")) {
            if (req.method.equals("GET")) return localModels();
            if (req.method.equals("POST")) {
                JSONObject b = jsonBody(req);
                return addLocal(b.optString("name"), b.optString("repo"));
            }
        }
        if (p.equals("/api/local/files")) return listGguf(jsonBody(req).optString("repo"));
        if (p.equals("/api/local/download")) return startLocalDownload(jsonBody(req));
        if (p.equals("/api/local/jobs")) {
            JSONArray recent = new JSONArray();
            int skip = Math.max(0, jobs.size() - 10), i = 0;
            for (JSONObject job : jobs.values()) {
                if (i++ >= skip) recent.put(job);
            }
            return recent;
        }
        m = Pattern.compile("^/api/local/([^/]+)$").matcher(p);
        if (m.find() && req.method.equals("DELETE")) {
            return deleteLocal(m.group(1), "1".equals(req.queryMap.get("files")));
        }
        if (p.equals("/api/features/roll")) return featureRoll();
        if (p.equals("/api/features/snapshots")) return new JSONObject().put("items", snapshotList(jsonBody(req).optString("project")));
        if (p.equals("/api/features/snapshot")) return snapshotCreate(jsonBody(req).optString("project"));
        if (p.equals("/api/features/restore")) {
            JSONObject b = jsonBody(req);
            return snapshotRestore(b.optString("project"), b.optString("id"));
        }
        if (p.equals("/api/features/sweep")) return sweep(jsonBody(req).optString("project"));
        if (p.equals("/api/features/xray")) return xray(jsonBody(req).optString("project"));
        if (p.equals("/api/features/backup")) return backup(jsonBody(req).optString("passphrase"));
        if (p.equals("/api/features/backup/restore")) {
            JSONObject b = jsonBody(req);
            return restoreBackup(b.optString("data"), b.optString("passphrase"));
        }
        if (p.equals("/api/skills")) return listSkills();
        m = Pattern.compile("^/api/skills/([^/]+)$").matcher(p);
        if (m.find()) {
            if (req.method.equals("GET")) return getSkill(m.group(1));
            if (req.method.equals("PUT")) return saveSkill(m.group(1), jsonBody(req).optString("content"));
            if (req.method.equals("DELETE")) return deleteSkill(m.group(1));
        }
        if (p.equals("/api/tools")) return listTools();
        m = Pattern.compile("^/api/tools/([^/]+)$").matcher(p);
        if (m.find()) {
            if (req.method.equals("GET")) return getTool(m.group(1));
            if (req.method.equals("PUT")) return saveTool(m.group(1), jsonBody(req).optString("content"));
            if (req.method.equals("DELETE")) return deleteTool(m.group(1));
        }
        if (p.equals("/api/mcp")) return listMcp();
        if (p.equals("/api/mcp-live")) {
            JSONObject servers = TitanStore.obj(TitanStore.obj(TitanStore.db(), "mcp"), "servers");
            return new JSONObject().put("servers", TitanTools.probeMcpServers(servers));
        }
        if (p.equals("/api/mcp-catalog")) return mcpCatalog();
        m = Pattern.compile("^/api/mcp/([^/]+)$").matcher(p);
        if (m.find()) {
            if (req.method.equals("PUT")) {
                TitanStore.obj(TitanStore.obj(TitanStore.db(), "mcp"), "servers")
                        .put(m.group(1), jsonBody(req));
                TitanStore.save();
                return new JSONObject().put("ok", true).put("note", "Saved. MCP runtime availability depends on the configured transport.");
            }
            if (req.method.equals("DELETE")) {
                TitanStore.obj(TitanStore.obj(TitanStore.db(), "mcp"), "servers").remove(m.group(1));
                TitanStore.save();
                return new JSONObject().put("ok", true);
            }
        }
        if (p.equals("/api/env")) {
            if (req.method.equals("GET")) return listEnv();
            if (req.method.equals("PUT")) {
                JSONObject b = jsonBody(req);
                TitanStore.obj(TitanStore.db(), "env").put(b.optString("key"), b.optString("value"));
                TitanStore.save();
                return new JSONObject().put("ok", true);
            }
        }
        m = Pattern.compile("^/api/env/([^/]+)$").matcher(p);
        if (m.find() && req.method.equals("DELETE")) {
            TitanStore.obj(TitanStore.db(), "env").remove(m.group(1));
            TitanStore.save();
            return new JSONObject().put("ok", true);
        }
        if (p.equals("/api/projects")) {
            if (req.method.equals("GET")) return listProjects();
            if (req.method.equals("POST")) {
                String name = TitanStore.cleanProject(jsonBody(req).optString("name"), true);
                addProject(name);
                return new JSONObject().put("name", name);
            }
        }
        m = Pattern.compile("^/api/projects/([^/]+)$").matcher(p);
        if (m.find()) {
            if (req.method.equals("PUT")) return renameProject(m.group(1), jsonBody(req).optString("name"));
            if (req.method.equals("DELETE")) return deleteProject(m.group(1), jsonBody(req));
        }
        if (p.equals("/api/files")) return listFiles(req.queryMap.get("project"));
        if (p.equals("/api/file")) {
            String project = req.queryMap.get("project"), path = req.queryMap.get("path");
            if (req.method.equals("GET")) return readFile(project, path);
            if (req.method.equals("DELETE")) {
                if (path == null || path.trim().isEmpty() || path.trim().equals(".")
                        || path.trim().equals("./")) {
                    throw new ApiError("Choose a file inside the project", 400);
                }
                File f = TitanStore.safeFile(project, path);
                if (!f.isFile()) throw new ApiError("File not found", 404);
                deleteRecursive(f);
                return new JSONObject().put("ok", true);
            }
        }
        if (p.equals("/api/upload") && req.method.equals("POST")) return saveUpload(jsonBody(req));
        if (p.equals("/api/chats")) {
            if (req.method.equals("GET")) {
                return listChats(req.queryMap.get("q"), "1".equals(req.queryMap.get("archived")));
            }
            if (req.method.equals("POST")) {
                JSONObject b = jsonBody(req);
                return createChat(b.optString("project"), b.optString("model"), b.optString("mode"));
            }
        }
        m = Pattern.compile("^/api/chats/([a-f0-9]{12})/send$").matcher(p);
        if (m.find() && req.method.equals("POST")) return sendChat(m.group(1), jsonBody(req));
        m = Pattern.compile("^/api/chats/([a-f0-9]{12})/stop$").matcher(p);
        if (m.find() && req.method.equals("POST")) {
            TitanRun r = runs.get(m.group(1));
            if (r != null) r.stop();
            return new JSONObject().put("ok", true);
        }
        m = Pattern.compile("^/api/chats/([a-f0-9]{12})/steer$").matcher(p);
        if (m.find() && req.method.equals("POST")) {
            TitanRun r = runs.get(m.group(1));
            if (r == null || r.done) throw new ApiError("Not running", 409);
            r.inbox.add(jsonBody(req).optString("text"));
            return new JSONObject().put("ok", true);
        }
        m = Pattern.compile("^/api/chats/([a-f0-9]{12})/answer$").matcher(p);
        if (m.find() && req.method.equals("POST")) {
            TitanRun r = runs.get(m.group(1));
            if (r == null || r.done) throw new ApiError("Nothing is running", 404);
            JSONObject body = jsonBody(req);
            boolean ok = r.answer(body);
            if (ok && body.optBoolean("always") && body.optBoolean("ok", true)) {
                try {
                    updateChat(m.group(1), new JSONObject().put("auto_approve", true));
                } catch (Exception ignored) { }
            }
            return new JSONObject().put("ok", ok);
        }
        m = Pattern.compile("^/api/chats/([a-f0-9]{12})/(.*)$").matcher(p);
        if (m.find()) throw new ApiError("Unknown chat endpoint", 404);
        m = Pattern.compile("^/api/chats/([a-f0-9]{12})$").matcher(p);
        if (m.find()) {
            if (req.method.equals("GET")) {
                JSONObject chat = getChat(m.group(1));
                TitanRun r = runs.get(m.group(1));
                chat.put("run", new JSONObject().put("active", r != null && !r.done)
                        .put("status", r == null ? "" : r.status));
                return chat;
            }
            if (req.method.equals("PUT")) return updateChat(m.group(1), jsonBody(req));
            if (req.method.equals("DELETE")) {
                TitanRun r = runs.get(m.group(1));
                if (r != null) r.stop();
                TitanStore.obj(TitanStore.db(), "chats").remove(m.group(1));
                TitanStore.save();
                return new JSONObject().put("ok", true);
            }
        }
        if (p.equals("/api/builder/start")) {
            JSONObject b = jsonBody(req);
            String curl = b.optString("curl", "").trim();
            String notes = b.optString("notes", "").trim();
            JSONObject parsed = TitanTools.parseCurl(curl);
            String prov = safeProviderName(b.optString("name", parsed.optString("provider")));
            parsed.put("provider", prov);
            JSONArray found = new JSONArray();
            String probeNote = "";
            try {
                found = fetchModels(parsed);
            } catch (Exception e) {
                probeNote = e.getMessage() == null ? "" : e.getMessage();
            }
            if (!parsed.optString("model").isEmpty()) {
                boolean present = false;
                for (int i = 0; i < found.length(); i++) {
                    if (parsed.optString("model").equals(found.optString(i))) { present = true; break; }
                }
                if (!present) found.put(parsed.optString("model"));
            }
            return new JSONObject()
                    .put("ok", true)
                    .put("chat", "")
                    .put("provider", prov)
                    .put("parsed", parsed)
                    .put("models", found)
                    .put("notes", notes)
                    .put("probe_note", probeNote);
        }
        if (p.equals("/api/builder/register")) {
            JSONObject b = jsonBody(req);
            JSONObject parsed = b.has("curl") && !b.optString("curl").trim().isEmpty()
                    ? TitanTools.parseCurl(b.optString("curl")) : new JSONObject();
            String name = safeProviderName(b.optString("provider",
                    b.optString("name", parsed.optString("provider", "custom_api"))));
            String kind = b.optString("kind", parsed.optString("kind", "openai"));
            String baseUrl = b.optString("base_url", parsed.optString("base_url", "")).trim();
            String apiKey = b.optString("api_key", parsed.optString("api_key", "")).trim();
            String label = b.optString("label", parsed.optString("label", name));
            if (baseUrl.isEmpty()) throw new ApiError("base_url is required to register provider", 400);
            JSONObject cfg = new JSONObject()
                    .put("name", name).put("kind", kind).put("base_url", baseUrl)
                    .put("api_key", apiKey).put("label", label)
                    .put("headers", b.optJSONObject("headers") != null
                            ? b.optJSONObject("headers")
                            : (parsed.optJSONObject("headers") != null ? parsed.optJSONObject("headers") : new JSONObject()))
                    .put("no_key", apiKey.isEmpty());
            saveProvider(cfg);
            int added = 0;
            String singleModel = b.optString("model", parsed.optString("model", "")).trim();
            if (!singleModel.isEmpty()) {
                try { addModel(singleModel, name); added++; } catch (ApiError ignored) { }
            }
            JSONArray mlist = b.optJSONArray("models");
            if (mlist != null) {
                for (int i = 0; i < mlist.length(); i++) {
                    String mid = mlist.optString(i, "").trim();
                    if (!mid.isEmpty()) {
                        try { addModel(mid, name); added++; } catch (ApiError ignored) { }
                    }
                }
            }
            return new JSONObject().put("ok", true).put("provider", name).put("added", added);
        }
        throw new ApiError("no such endpoint", 404);
    }

    private static JSONObject jsonBody(Request req) throws Exception {
        return req.body == null || req.body.trim().isEmpty() ? new JSONObject() : new JSONObject(req.body);
    }

    // ---------------- Account ----------------

    private Object auth(Request req) throws Exception {
        String p = req.path;
        JSONObject admin = TitanStore.obj(TitanStore.db(), "admin");
        if (p.equals("/api/auth/state") && req.method.equals("GET")) {
            String token = sessionToken(req);
            boolean ok = sessionUser(req) != null;
            JSONObject out = new JSONObject().put("admin", admin.optBoolean("created"))
                    .put("authed", ok);
            if (ok) {
                out.put("email", admin.optString("email")).put("name", admin.optString("name"))
                        .put("avatar", admin.optString("avatar"));
            } else out.put("email", "");
            return out;
        }
        if (p.equals("/api/auth/setup") && req.method.equals("POST")) {
            if (admin.optBoolean("created")) throw new ApiError("Admin already exists", 409);
            if (!TitanStore.secureEquals(req.headers.get("x-token"), setupToken)) {
                throw new ApiError("Open the link printed by HEROES to create the admin", 403);
            }
            JSONObject b = jsonBody(req);
            String email = b.optString("email").trim().toLowerCase(Locale.US);
            String password = b.optString("password");
            if (!email.matches("^[^@\\s]{1,64}@[^@\\s]{1,190}\\.[^@\\s]{2,24}$")
                    || password.length() < 8 || password.length() > 256) {
                throw new ApiError("Enter a valid email and a password of 8–256 characters");
            }
            admin.put("created", true).put("email", email).put("salt", "")
                    .put("hash", TitanStore.hashPasswordScrypt(password)).put("name", "");
            TitanStore.save();
            String session = newSession();
            req.setCookie = sessionCookie(session, 400L * 86400);
            return new JSONObject().put("session", session).put("email", email);
        }
        if (p.equals("/api/auth/login") && req.method.equals("POST")) {
            if (!admin.optBoolean("created")) throw new ApiError("No admin yet", 409);
            long now = TitanStore.now();
            String ip = req.remoteIp == null ? "127.0.0.1" : req.remoteIp;
            long locked = loginLockUntil.containsKey(ip) ? loginLockUntil.get(ip) : 0L;
            if (locked > now) {
                throw new ApiError("Too many failed attempts. Wait " + (locked - now) + "s and try again.", 429);
            }
            JSONObject b = jsonBody(req);
            String email = b.optString("email").trim().toLowerCase(Locale.US);
            String password = b.optString("password");
            boolean ok = email.equals(admin.optString("email"))
                    && TitanStore.verifyPassword(password, admin);
            if (!ok) {
                int fails = (loginFails.containsKey(ip) ? loginFails.get(ip) : 0) + 1;
                loginFails.put(ip, fails);
                if (fails >= 5) {
                    long delay = Math.min(300L, 1L << Math.min(9, fails - 4));
                    loginLockUntil.put(ip, now + delay);
                    throw new ApiError("Too many failed attempts. Wait " + delay + "s.", 429);
                }
                throw new ApiError("Wrong email or password", 400);
            }
            loginFails.remove(ip);
            loginLockUntil.remove(ip);
            // Upgrade legacy PBKDF2 hash transparently to upstream scrypt format
            if (!admin.optString("hash").startsWith("scrypt$")) {
                admin.put("salt", "").put("hash", TitanStore.hashPasswordScrypt(password));
                TitanStore.save();
            }
            String session = newSession();
            req.setCookie = sessionCookie(session, 400L * 86400);
            return new JSONObject().put("session", session).put("email", email);
        }
        if (p.equals("/api/auth/logout") && req.method.equals("POST")) {
            String token = sessionToken(req);
            if (token != null) TitanStore.obj(TitanStore.db(), "sessions").remove(TitanStore.sha256(token));
            TitanStore.save();
            req.setCookie = sessionCookie("", 0);
            return new JSONObject().put("ok", true);
        }
        if (p.equals("/api/auth/profile")) {
            if (sessionUser(req) == null) throw new ApiError("auth", 401);
            if (req.method.equals("POST")) {
                JSONObject b = jsonBody(req);
                if (b.has("name")) admin.put("name", b.optString("name").trim());
                if (b.has("avatar")) {
                    String av = b.optString("avatar");
                    if (!av.isEmpty() && (!av.matches("^data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$") || av.length() > 600000)) {
                        throw new ApiError("Bad image");
                    }
                    admin.put("avatar", av);
                }
                String next = b.optString("new");
                if (!next.isEmpty()) {
                    if (!TitanStore.verifyPassword(b.optString("old"), admin)) {
                        throw new ApiError("Current password is wrong");
                    }
                    if (next.length() < 8 || next.length() > 256) {
                        throw new ApiError("Password needs 8–256 characters");
                    }
                    admin.put("salt", "").put("hash", TitanStore.hashPasswordScrypt(next));
                    // Revoke all other sessions while preserving the active one
                    String curToken = sessionToken(req);
                    String keepHash = curToken == null ? "" : TitanStore.sha256(curToken);
                    JSONObject sessions = new JSONObject();
                    if (!keepHash.isEmpty()) sessions.put(keepHash, TitanStore.now() + 400L * 86400);
                    TitanStore.db().put("sessions", sessions);
                }
                TitanStore.save();
            }
            return new JSONObject().put("email", admin.optString("email"))
                    .put("name", admin.optString("name")).put("avatar", admin.optString("avatar"));
        }
        throw new ApiError("no such endpoint", 404);
    }

    private static String sessionCookie(String token, long maxAgeSec) {
        return "titan_session=" + (token == null ? "" : token)
                + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + Math.max(0, maxAgeSec);
    }

    private String newSession() {
        String token = TitanStore.randomHex(32);
        try {
            TitanStore.obj(TitanStore.db(), "sessions")
                    .put(TitanStore.sha256(token), TitanStore.now() + 400L * 86400);
        } catch (Exception ignored) { }
        TitanStore.save();
        return token;
    }

    private String sessionToken(Request req) {
        String t = req.headers.get("x-session");
        if (t != null && !t.isEmpty()) return t;
        String cookie = req.headers.get("cookie");
        if (cookie == null) return null;
        for (String part : cookie.split(";")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length == 2 && kv[0].equals("titan_session")) return kv[1];
        }
        return null;
    }

    private String sessionUser(Request req) throws Exception {
        String token = sessionToken(req);
        if (token == null || token.isEmpty()) return null;
        JSONObject sessions = TitanStore.obj(TitanStore.db(), "sessions");
        String key = TitanStore.sha256(token);
        long expires = sessions.optLong(key, 0);
        if (expires < TitanStore.now()) return null;
        try { sessions.put(key, TitanStore.now() + 400L * 86400); } catch (Exception ignored) { }
        return TitanStore.obj(TitanStore.db(), "admin").optString("email");
    }

    // ---------------- Providers and models ----------------

    private void seedProviders() throws Exception {
        JSONObject db = TitanStore.db();
        if (db.optInt("seed_version", 0) >= 2) return;
        try {
            NexusCatalog.ensureCoreProviders(c);
            JSONObject pj = TitanStore.obj(db, "providers");
            JSONArray models = TitanStore.arr(db, "models");
            java.util.Set<String> existingModels = new java.util.LinkedHashSet<>();
            for (int i = 0; i < models.length(); i++) {
                JSONObject m = models.optJSONObject(i);
                if (m != null) existingModels.add(m.optString("name") + "\u0000" + m.optString("provider"));
            }

            // Ensure OpenCode Zen / Mobile keyless provider + featured free models
            if (!pj.has("opencode_zen")) {
                pj.put("opencode_zen", new JSONObject()
                        .put("kind", "openai")
                        .put("base_url", "https://opencode.ai/zen/v1")
                        .put("api_key", "")
                        .put("label", "OpenCode Zen / Mobile (Free)")
                        .put("headers", new JSONObject())
                        .put("no_key", true));
            }
            for (String mid : new String[]{
                    "big-pickle", "glm-5.3-flash-free", "deepseek-v4.1-flash-free",
                    "mimo-v2.6-flash-free", "nemotron-3-ultra-free",
                    "nemotron-3.5-lightning-free", "muse-spark-free"}) {
                if (existingModels.add(mid + "\u0000opencode_zen")) {
                    models.put(new JSONObject().put("name", mid).put("provider", "opencode_zen"));
                }
            }

            // Ensure Titan native Cloudflare Workers AI Playground provider
            if (!pj.has("titan_cloudflare")) {
                pj.put("titan_cloudflare", new JSONObject()
                        .put("kind", "cloudflare")
                        .put("base_url", "wss://playground.ai.cloudflare.com")
                        .put("api_key", "")
                        .put("label", "HEROES Cloudflare Playground (No Key)")
                        .put("headers", new JSONObject())
                        .put("no_key", true));
            }
            for (String mid : new String[]{"glm-4.7-flash", "glm-5.2",
                    "@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/qwen/qwen2.5-coder-32b-instruct"}) {
                if (existingModels.add(mid + "\u0000titan_cloudflare")) {
                    models.put(new JSONObject().put("name", mid).put("provider", "titan_cloudflare"));
                }
            }

            // Sync existing HEROESGPT providers without duplicating by base_url
            java.util.Map<String, String> byBase = new java.util.LinkedHashMap<>();
            for (java.util.Iterator<String> it = pj.keys(); it.hasNext(); ) {
                String k = it.next();
                JSONObject cfg = pj.optJSONObject(k);
                if (cfg != null) {
                    String b = cfg.optString("base_url", "").trim().replaceAll("/+$", "").toLowerCase(Locale.US);
                    if (!b.isEmpty()) byBase.put(b, k);
                }
            }
            List<Provider> providers = Stores.providers(c);
            for (Provider p : providers) {
                if (p.base == null || p.base.trim().isEmpty()) continue;
                String normBase = p.base.trim().replaceAll("/+$", "").toLowerCase(Locale.US);
                String name = byBase.get(normBase);
                if (name == null) {
                    name = safeProviderName(p.name);
                    int n = 2;
                    while (pj.has(name)) name = safeProviderName(p.name) + "_" + (n++);
                    String kind = (p.kind == null || p.kind.isEmpty()) ? "openai" : p.kind;
                    JSONObject cfg = new JSONObject()
                            .put("kind", kind)
                            .put("base_url", p.base)
                            .put("api_key", p.key == null ? "" : p.key)
                            .put("label", p.name)
                            .put("headers", new JSONObject())
                            .put("no_key", p.noKeyNeeded);
                    pj.put(name, cfg);
                    byBase.put(normBase, name);
                }
                if (p.model != null && !p.model.isEmpty()
                        && existingModels.add(p.model + "\u0000" + name)) {
                    models.put(new JSONObject().put("name", p.model).put("provider", name));
                }
            }
            if (db.optString("default_model", "").isEmpty() && models.length() > 0) {
                String preferred = "kilo-auto/free";
                boolean hasPref = false;
                for (int i = 0; i < models.length(); i++) {
                    JSONObject m = models.optJSONObject(i);
                    if (m != null && preferred.equals(m.optString("name"))) { hasPref = true; break; }
                }
                db.put("default_model", hasPref ? preferred : models.getJSONObject(0).optString("name"));
            }
            db.put("seeded", true);
            db.put("seed_version", 2);
        } catch (Exception ignored) { }
        TitanStore.save();
    }

    /** Repair early Titan imports that flattened Qwen Guest into OpenAI. */
    private void migrateProviderKinds() throws Exception {
        JSONObject all = TitanStore.obj(TitanStore.db(), "providers");
        boolean changed = false;
        for (java.util.Iterator<String> it = all.keys(); it.hasNext();) {
            JSONObject cfg = all.optJSONObject(it.next());
            if (cfg == null) continue;
            String base = cfg.optString("base_url", "");
            String kind = cfg.optString("kind", "openai");
            if (base.contains("chat.qwen.ai") && "openai".equals(kind)) {
                cfg.put("kind", "qwen_guest");
                changed = true;
            }
        }
        if (changed) TitanStore.save();
    }

    private static String safeProviderName(String raw) {
        String s = raw == null ? "provider" : raw.toLowerCase(Locale.US).replaceAll("[^a-z0-9_]+", "_");
        s = s.replaceAll("^[^a-z]+", "p_").replaceAll("_+$", "");
        if (s.isEmpty()) s = "provider";
        if (s.length() > 32) s = s.substring(0, 32);
        return s;
    }

    private JSONObject providerConfig(String name) {
        return TitanStore.obj(TitanStore.db(), "providers").optJSONObject(name);
    }

    private JSONArray listProviders() throws Exception {
        JSONArray out = new JSONArray();
        JSONObject all = TitanStore.obj(TitanStore.db(), "providers");
        List<String> names = new ArrayList<>();
        for (java.util.Iterator<String> it = all.keys(); it.hasNext();) names.add(it.next());
        Collections.sort(names);
        for (String name : names) {
            JSONObject p = all.optJSONObject(name);
            if (p == null) continue;
            String key = p.optString("api_key");
            out.put(new JSONObject().put("name", name).put("kind", p.optString("kind", "openai"))
                    .put("base_url", p.optString("base_url")).put("label", p.optString("label", name))
                    .put("api_key", mask(key)).put("has_key", !key.isEmpty())
                    .put("headers", p.optJSONObject("headers") == null ? new JSONObject() : p.optJSONObject("headers"))
                    .put("file_exists", true));
        }
        return out;
    }

    private static String mask(String key) {
        if (key == null || key.isEmpty()) return "";
        return key.length() > 8 ? "••••" + key.substring(key.length() - 4) : "••••";
    }

    private JSONObject saveProvider(JSONObject b) throws Exception {
        String name = b.optString("name").trim();
        if (!name.matches("^[A-Za-z_][A-Za-z0-9_]{0,40}$")) throw new ApiError("Invalid provider name");
        String kind = b.optString("kind", "openai");
        if (!kind.equals("openai") && !kind.equals("anthropic")
                && !kind.equals("cloudflare") && !kind.equals("qwen_guest")) {
            throw new ApiError("Unsupported type");
        }
        String base = b.optString("base_url").trim();
        if (!base.isEmpty() && !base.matches("^(https?|wss?)://.*")) {
            throw new ApiError("URL must start with http://, https://, or wss://");
        }
        JSONObject old = providerConfig(name);
        String key = b.optString("api_key");
        if (key.isEmpty() || key.startsWith("••••")) key = old == null ? "" : old.optString("api_key");
        JSONObject cfg = new JSONObject().put("kind", kind).put("base_url", base)
                .put("api_key", key).put("label", b.optString("label", name))
                .put("headers", b.optJSONObject("headers") == null ? new JSONObject() : b.optJSONObject("headers"))
                .put("no_key", b.optBoolean("no_key", false));
        TitanStore.obj(TitanStore.db(), "providers").put(name, cfg);
        TitanStore.save();
        return new JSONObject().put("ok", true).put("file", "api/" + name + ".py");
    }

    private JSONObject deleteProvider(String name) throws Exception {
        TitanStore.obj(TitanStore.db(), "providers").remove(name);
        JSONArray models = TitanStore.arr(TitanStore.db(), "models");
        for (int i = models.length() - 1; i >= 0; i--) {
            JSONObject m = models.optJSONObject(i);
            if (m != null && name.equals(m.optString("provider"))) models.remove(i);
        }
        TitanStore.save();
        return new JSONObject().put("ok", true);
    }

    private JSONObject connectProvider(JSONObject b) throws Exception {
        String name = b.optString("name").trim();
        JSONObject probe = new JSONObject(b.toString());
        String key = probe.optString("api_key", "");
        if (key.isEmpty() || key.startsWith("••••")) {
            JSONObject old = providerConfig(name);
            if (old != null) {
                probe.put("api_key", old.optString("api_key"));
                if (!probe.has("headers") || probe.optJSONObject("headers") == null) {
                    probe.put("headers", old.optJSONObject("headers") == null
                            ? new JSONObject() : old.optJSONObject("headers"));
                }
            }
        }
        JSONArray models;
        try {
            models = fetchModels(probe);
        } catch (ApiError e) {
            throw e;
        } catch (Exception e) {
            throw new ApiError("Couldn't connect: " + e.getMessage(), 502);
        }
        if (models.length() == 0) throw new ApiError("Connected, but this key can't see any models", 502);
        saveProvider(b);
        JSONObject result = syncProvider(name);
        result.put("ok", true);
        return result;
    }

    private JSONObject syncProvider(String name) throws Exception {
        JSONObject cfg = providerConfig(name);
        if (cfg == null) throw new ApiError("Provider not found", 404);
        JSONArray ids = fetchModels(cfg);
        JSONArray models = TitanStore.arr(TitanStore.db(), "models");
        JSONArray old = new JSONArray();
        for (int i = 0; i < models.length(); i++) old.put(models.get(i));
        JSONArray next = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            JSONObject m = old.optJSONObject(i);
            if (m == null || !name.equals(m.optString("provider"))) next.put(m);
        }
        java.util.Set<String> wanted = new java.util.LinkedHashSet<>();
        for (int i = 0; i < ids.length(); i++) wanted.add(ids.optString(i));
        java.util.Set<String> previous = new java.util.LinkedHashSet<>();
        for (int i = 0; i < models.length(); i++) {
            JSONObject m = models.optJSONObject(i);
            if (m != null && name.equals(m.optString("provider"))) previous.add(m.optString("name"));
        }
        for (int i = 0; i < ids.length(); i++) next.put(new JSONObject().put("name", ids.optString(i)).put("provider", name));
        TitanStore.db().put("models", next);
        TitanStore.save();
        JSONArray added = new JSONArray(), removed = new JSONArray();
        for (String id : wanted) if (!previous.contains(id)) added.put(id);
        for (String id : previous) if (!wanted.contains(id)) removed.put(id);
        return new JSONObject().put("ok", true).put("models", ids).put("added", added).put("removed", removed);
    }

    private static final String[][] BUILTIN_MODELS = {
            {"glm-4.7-flash", "Cloudflare"},
            {"glm-5.2", "Cloudflare"}
    };

    private static boolean isBuiltinModel(String model) {
        for (String[] row : BUILTIN_MODELS) if (row[0].equals(model)) return true;
        return false;
    }

    private JSONArray listModels() throws Exception {
        JSONArray out = new JSONArray();
        String def = TitanStore.db().optString("default_model");
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (String[] row : BUILTIN_MODELS) {
            String name = row[0], provider = row[1];
            seen.add(name + "\u0000" + provider);
            JSONArray mods = TitanStore.obj(TitanStore.db(), "modalities").optJSONArray(name);
            if (mods == null) mods = new JSONArray().put("text");
            out.put(new JSONObject().put("name", name).put("provider", provider)
                    .put("file_exists", true).put("managed", false)
                    .put("default", name.equals(def)).put("configured", true).put("mods", mods));
        }
        for (JSONObject m : TitanStore.objects(TitanStore.arr(TitanStore.db(), "models"))) {
            String name = m.optString("name"), provider = m.optString("provider");
            if (!seen.add(name + "\u0000" + provider)) continue;
            JSONArray mods = TitanStore.obj(TitanStore.db(), "modalities").optJSONArray(name);
            if (mods == null) mods = new JSONArray().put("text");
            out.put(new JSONObject().put("name", name).put("provider", provider)
                    .put("file_exists", true).put("managed", true)
                    .put("default", name.equals(def))
                    .put("configured", providerConfig(provider) != null).put("mods", mods));
        }
        return out;
    }

    private JSONObject addModel(String name, String provider) throws Exception {
        if (name == null || name.trim().isEmpty() || name.length() > 120) throw new ApiError("Bad model name");
        if (providerConfig(provider) == null) throw new ApiError("No such provider. Add it first.");
        JSONArray models = TitanStore.arr(TitanStore.db(), "models");
        for (JSONObject m : TitanStore.objects(models)) {
            if (name.equals(m.optString("name")) && provider.equals(m.optString("provider"))) throw new ApiError("Model already added");
        }
        models.put(new JSONObject().put("name", name).put("provider", provider));
        TitanStore.save();
        return new JSONObject().put("ok", true);
    }

    private JSONObject deleteModel(String name, String provider) throws Exception {
        JSONArray models = TitanStore.arr(TitanStore.db(), "models");
        for (int i = models.length() - 1; i >= 0; i--) {
            JSONObject m = models.optJSONObject(i);
            if (m != null && name.equals(m.optString("name")) && provider.equals(m.optString("provider"))) models.remove(i);
        }
        TitanStore.save();
        return new JSONObject().put("ok", true);
    }

    private JSONObject boot() throws Exception {
        JSONArray running = new JSONArray();
        for (Map.Entry<String, TitanRun> e : runs.entrySet()) if (!e.getValue().done) running.put(e.getKey());
        return new JSONObject().put("engine", new JSONObject().put("ready", true).put("detail", "HEROESGPT native HEROES adapter"))
                .put("models", listModels()).put("local", localModels()).put("projects", listProjects())
                .put("running", running).put("default_model", TitanStore.db().optString("default_model"))
                .put("link", new JSONObject().put("model_py", true).put("api_dir", true)
                        .put("ps", true).put("main_py", true).put("root", TitanStore.root().getAbsolutePath()));
    }

    private JSONObject overview() throws Exception {
        JSONObject db = TitanStore.db();
        JSONArray local = localModels();
        int downloaded = 0;
        for (int i = 0; i < local.length(); i++) {
            JSONObject l = local.optJSONObject(i);
            if (l != null && l.optBoolean("runnable")) downloaded++;
        }
        JSONObject counts = new JSONObject()
                .put("models", listModels().length())
                .put("local", local.length())
                .put("skills", listSkills().length())
                .put("tools", TitanTools.BUILTIN_CATALOG.length + OmegaTools.count()
                        + TitanStore.arr(db, "custom_tools").length())
                .put("mcp", TitanStore.obj(TitanStore.obj(db, "mcp"), "servers").length())
                .put("providers", TitanStore.obj(db, "providers").length());
        JSONObject custom = new JSONObject()
                .put("models", TitanStore.arr(db, "models").length())
                .put("local", TitanStore.arr(db, "local_models").length())
                .put("skills", TitanStore.arr(db, "custom_skills").length())
                .put("tools", TitanStore.arr(db, "custom_tools").length());
        JSONObject checks = new JSONObject()
                .put("requests", true)
                .put("websocket", true)
                .put("llama_cpp", localRuntimeAvailable())
                .put("huggingface_hub", true)
                .put("playwright", false);
        return new JSONObject().put("counts", counts).put("custom", custom)
                .put("local_ready", downloaded)
                .put("default_model", db.optString("default_model"))
                .put("mode", "native")
                .put("checks", checks)
                .put("heroes_backend_running", HeroesBackendService.isRunning())
                .put("mcp_local_port", BuddyMcpServer.PORT)
                .put("mcp_local_running", BuddyMcpServer.isRunning())
                .put("proot_supported", LinuxSandbox.isSupported(c))
                .put("wandbox_fallback", !"0".equals(Stores.setting(c, "sandbox_cloud_fallback")))
                .put("python", "native Android")
                .put("platform", "android")
                .put("chats", TitanStore.obj(db, "chats").length())
                .put("projects", TitanStore.arr(db, "projects").length());
    }

    private JSONObject health() throws Exception {
        int skills = 0;
        try { skills = listSkills().length(); } catch (Exception ignored) { }
        return new JSONObject()
                .put("ok", true)
                .put("server", "heroes-backend")
                .put("version", Updater.currentVersionName(c))
                .put("port", port())
                .put("bg_service", HeroesBackendService.isRunning())
                .put("mcp_port", BuddyMcpServer.PORT)
                .put("mcp_running", BuddyMcpServer.isRunning())
                .put("tools", TitanTools.BUILTIN_CATALOG.length + OmegaTools.count())
                .put("skills", skills)
                .put("proot", LinuxSandbox.isSupported(c))
                .put("wandbox_fallback", !"0".equals(Stores.setting(c, "sandbox_cloud_fallback")));
    }

    /** Loopback JSON-RPC 2.0 MCP endpoint sharing HEROES native tools, X-ray/Sweep/Snapshots, OMEGA & HTTP MCP servers. */
    private JSONObject handleMcpRpc(JSONObject rpc) throws Exception {
        Object id = rpc.has("id") ? rpc.get("id") : JSONObject.NULL;
        String method = rpc.optString("method", "");
        JSONObject params = rpc.optJSONObject("params");
        if (params == null) params = new JSONObject();
        JSONObject resp = new JSONObject().put("jsonrpc", "2.0").put("id", id);
        switch (method) {
            case "initialize":
                resp.put("result", new JSONObject()
                        .put("protocolVersion", "2025-06-18")
                        .put("capabilities", new JSONObject().put("tools", new JSONObject()))
                        .put("serverInfo", new JSONObject()
                                .put("name", "heroes-backend-mcp")
                                .put("version", Updater.currentVersionName(c))));
                break;
            case "ping":
                resp.put("result", new JSONObject());
                break;
            case "tools/list": {
                JSONArray list = new JSONArray();
                for (String[] row : TitanTools.BUILTIN_CATALOG) {
                    list.put(new JSONObject()
                            .put("name", row[0])
                            .put("description", row[1])
                            .put("inputSchema", new JSONObject().put("type", "object")));
                }
                for (String extra : new String[]{"xray", "sweep", "snapshot_create", "snapshot_list"}) {
                    list.put(new JSONObject()
                            .put("name", extra)
                            .put("description", "HEROES workspace " + extra + " tool")
                            .put("inputSchema", new JSONObject().put("type", "object")));
                }
                resp.put("result", new JSONObject().put("tools", list));
                break;
            }
            case "tools/call": {
                String name = params.optString("name", "");
                JSONObject args = params.optJSONObject("arguments");
                if (args == null) args = new JSONObject();
                String proj = args.optString("project", "default");
                try {
                    TitanTools.ToolResult tr = invokeTool(proj, name, args);
                    resp.put("result", new JSONObject()
                            .put("isError", false)
                            .put("content", new JSONArray().put(new JSONObject()
                                    .put("type", "text").put("text", tr.text))));
                } catch (Exception e) {
                    resp.put("result", new JSONObject()
                            .put("isError", true)
                            .put("content", new JSONArray().put(new JSONObject()
                                    .put("type", "text").put("text", e.getMessage() == null ? e.toString() : e.getMessage()))));
                }
                break;
            }
            default:
                resp.put("error", new JSONObject().put("code", -32601).put("message", "Method not found: " + method));
                break;
        }
        return resp;
    }

    /** Executes any native HEROES, workspace, skill, X-ray/Sweep/Snapshot, MCP, or OMEGA tool. */
    TitanTools.ToolResult invokeTool(String project, String tool, JSONObject args) throws Exception {
        String effectiveProject = args.optString("project", project == null ? "" : project);
        String canon = TitanTools.canonicalName(tool);

        TitanTools.ToolResult nativeRes = TitanTools.runNative(
                c, effectiveProject, canon, args, TitanStore.obj(TitanStore.db(), "env"));
        if (nativeRes != null) return nativeRes;

        if (canon.equals("titan.skill.search")) {
            String q = args.optString("query", args.optString("q", "")).toLowerCase(Locale.US);
            JSONArray all = listSkills();
            JSONArray hits = new JSONArray();
            for (int i = 0; i < all.length() && hits.length() < 20; i++) {
                JSONObject s = all.optJSONObject(i);
                if (s == null) continue;
                String hay = (s.optString("name") + " " + s.optString("description")).toLowerCase(Locale.US);
                if (q.isEmpty() || hay.contains(q)) {
                    hits.put(new JSONObject().put("name", s.optString("name"))
                            .put("description", s.optString("description")));
                }
            }
            return new TitanTools.ToolResult(hits.toString(2));
        }
        if (canon.equals("titan.skill.read")) {
            return new TitanTools.ToolResult(getSkill(args.optString("name")).toString(2));
        }
        if (canon.equals("titan.workspace.search")) {
            String q = args.optString("query", "").toLowerCase(Locale.US);
            JSONArray files = listFiles(effectiveProject);
            JSONArray hits = new JSONArray();
            for (int i = 0; i < files.length() && hits.length() < 40; i++) {
                JSONObject f = files.getJSONObject(i);
                if (f.optString("path").toLowerCase(Locale.US).contains(q)) hits.put(f);
            }
            return new TitanTools.ToolResult(hits.toString(2));
        }
        if (canon.equals("xray") || canon.equals("titan.xray")) {
            return new TitanTools.ToolResult(xray(effectiveProject).toString(2));
        }
        if (canon.equals("sweep") || canon.equals("titan.sweep")) {
            return new TitanTools.ToolResult(sweep(effectiveProject).toString(2));
        }
        if (canon.equals("snapshot_create") || canon.equals("titan.snapshot.create")) {
            return new TitanTools.ToolResult(snapshotCreate(effectiveProject).toString(2));
        }
        if (canon.equals("snapshot_list") || canon.equals("titan.snapshot.list")) {
            return new TitanTools.ToolResult(snapshotList(effectiveProject).toString(2));
        }
        if (tool.startsWith("mcp.")) {
            String rest = tool.substring(4);
            int dot = rest.indexOf('.');
            if (dot <= 0) throw new Exception("Use mcp.<server>.<tool_name>");
            String serverName = rest.substring(0, dot);
            String mcpTool = rest.substring(dot + 1);
            JSONObject servers = TitanStore.obj(TitanStore.obj(TitanStore.db(), "mcp"), "servers");
            JSONObject cfg = servers.optJSONObject(serverName);
            if (cfg == null) throw new Exception("MCP server not configured: " + serverName);
            return new TitanTools.ToolResult(TitanTools.callHttpMcpTool(cfg, mcpTool, args));
        }
        if (OmegaTools.byId(tool) != null) {
            return new TitanTools.ToolResult(OmegaTools.run(c, tool, args));
        }
        if (tool.startsWith("titan.interpreter.")) {
            String name = tool.substring("titan.interpreter.".length());
            return new TitanTools.ToolResult(getTool(name).optString("content"));
        }
        throw new Exception("Unknown tool: " + tool);
    }

    private JSONArray presets() throws Exception {
        String[][] rows = {
                {"opencode_zen", "OpenCode Zen / Mobile (Free)", "openai", "https://opencode.ai/zen/v1", "0"},
                {"titan_cloudflare", "HEROES Cloudflare Playground (Free)", "cloudflare", "wss://playground.ai.cloudflare.com", "0"},
                {"kilo", "Kilo AI Gateway (Free)", "openai", "https://api.kilo.ai/api/gateway", "0"},
                {"pollinations", "Pollinations AI (Free)", "openai", "https://text.pollinations.ai/openai", "0"},
                {"llm7", "LLM7 (Free)", "openai", "https://api.llm7.io/v1", "0"},
                {"ovh", "OVH AI Endpoints (Free)", "openai", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1", "0"},
                {"openrouter", "OpenRouter (:free models)", "openai", "https://openrouter.ai/api/v1", "1"},
                {"groq", "Groq (Free tier)", "openai", "https://api.groq.com/openai/v1", "1"},
                {"cerebras", "Cerebras (Free tier)", "openai", "https://api.cerebras.ai/v1", "1"},
                {"gemini", "Google Gemini (Free tier)", "openai", "https://generativelanguage.googleapis.com/v1beta/openai", "1"},
                {"github", "GitHub Models (Free tier)", "openai", "https://models.github.ai/inference", "1"},
                {"nvidia", "NVIDIA NIM (Free tier)", "openai", "https://integrate.api.nvidia.com/v1", "1"},
                {"huggingface", "Hugging Face Router", "openai", "https://router.huggingface.co/v1", "1"},
                {"zai", "Z.ai GLM", "openai", "https://api.z.ai/api/paas/v4", "1"},
                {"openai", "OpenAI", "openai", "https://api.openai.com/v1", "1"},
                {"deepseek", "DeepSeek", "openai", "https://api.deepseek.com/v1", "1"},
                {"mistral", "Mistral", "openai", "https://api.mistral.ai/v1", "1"},
                {"together", "Together AI", "openai", "https://api.together.xyz/v1", "1"},
                {"xai", "xAI", "openai", "https://api.x.ai/v1", "1"},
                {"anthropic", "Anthropic", "anthropic", "https://api.anthropic.com", "1"},
                {"opencode_local", "OpenCode Server (self-hosted)", "openai", "http://127.0.0.1:4096/v1", "0"},
                {"ollama", "Ollama (local)", "openai", "http://127.0.0.1:11434/v1", "0"},
                {"lmstudio", "LM Studio (local)", "openai", "http://127.0.0.1:1234/v1", "0"},
                {"custom", "Custom OpenAI-compatible", "openai", "", "1"}
        };
        JSONArray out = new JSONArray();
        for (String[] r : rows) {
            out.put(new JSONObject().put("id", r[0]).put("label", r[1]).put("kind", r[2])
                    .put("base_url", r[3]).put("key", r[4].equals("1")));
        }
        return out;
    }

    private JSONArray fetchModels(JSONObject cfg) throws Exception {
        String kind = cfg.optString("kind", "openai");
        if ("cloudflare".equalsIgnoreCase(kind)) {
            return new JSONArray()
                    .put("glm-4.7-flash")
                    .put("glm-5.2")
                    .put("@cf/meta/llama-3.3-70b-instruct-fp8-fast")
                    .put("@cf/qwen/qwen2.5-coder-32b-instruct")
                    .put("@cf/deepseek-ai/deepseek-r1-distill-qwen-32b");
        }
        if ("qwen_guest".equalsIgnoreCase(kind)) {
            return new JSONArray()
                    .put("qwen3.5-plus").put("qwen3-coder-plus").put("qwen3-max").put("qwq-32b");
        }
        String base = cfg.optString("base_url", "").trim();
        String key = cfg.optString("api_key", "");
        if (key.startsWith("••••")) key = "";
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        String url;
        HttpURLConnection conn;
        if (kind.equals("anthropic")) {
            if (base.endsWith("/v1")) base = base.substring(0, base.length() - 3);
            url = base + "/v1/models?limit=100";
        } else url = base + "/models";
        conn = NetRoute.open(new URL(url));
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("Accept", "application/json");
        if (kind.equals("anthropic")) {
            conn.setRequestProperty("x-api-key", key);
            conn.setRequestProperty("anthropic-version", "2023-06-01");
        } else if (!key.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + key);
        } else if (base.toLowerCase(Locale.US).contains("opencode.ai/zen")) {
            conn.setRequestProperty("Authorization", "Bearer public");
        } else if (base.toLowerCase(Locale.US).contains("llm7.io")) {
            conn.setRequestProperty("Authorization", "Bearer unused");
        }
        JSONObject headers = cfg.optJSONObject("headers");
        if (headers != null) for (java.util.Iterator<String> it = headers.keys(); it.hasNext();) {
            String k = it.next();
            conn.setRequestProperty(k, headers.optString(k));
        }
        int code = conn.getResponseCode();
        InputStream responseStream = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        Api.attachInput(responseStream);
        String body = readAll(responseStream);
        conn.disconnect();
        if (code >= 400) throw new ApiError("HTTP " + code + ": " + body.substring(0, Math.min(300, body.length())), 502);
        JSONArray data;
        String trimmed = body.trim();
        if (trimmed.startsWith("[")) {
            data = new JSONArray(trimmed);
        } else {
            JSONObject root = new JSONObject(trimmed);
            data = root.optJSONArray("data");
            if (data == null) data = root.optJSONArray("models");
            if (data == null) data = new JSONArray();
        }
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < data.length(); i++) {
            Object raw = data.opt(i);
            if (raw instanceof String) {
                String id = ((String) raw).trim();
                if (!id.isEmpty()) ids.add(id);
                continue;
            }
            JSONObject o = data.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id", o.optString("name", ""));
            if (!id.isEmpty()) ids.add(id);
        }
        Collections.sort(ids);
        JSONArray out = new JSONArray();
        for (String id : ids) out.put(id);
        return out;
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            Api.throwIfCancelled();
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private Provider providerForModel(String model) {
        JSONObject found = null;
        for (JSONObject m : TitanStore.objects(TitanStore.arr(TitanStore.db(), "models"))) {
            if (model.equals(m.optString("name"))) { found = m; break; }
        }
        if (found == null && isBuiltinModel(model)) {
            Provider cloud = Provider.make("Cloudflare Playground", "wss://" + "playground.ai.cloudflare.com",
                    model, "", true);
            cloud.kind = "cloudflare";
            return cloud;
        }
        String providerName = found == null ? "" : found.optString("provider");
        JSONObject cfg = providerConfig(providerName);
        if (cfg == null && model.equals(TitanStore.db().optString("default_model"))) {
            JSONArray ms = TitanStore.arr(TitanStore.db(), "models");
            if (ms.length() > 0) {
                found = ms.optJSONObject(0);
                providerName = found.optString("provider");
                cfg = providerConfig(providerName);
            }
        }
        if (cfg == null) return null;
        String key = cfg.optString("api_key");
        if (key.isEmpty()) {
            String envKey = providerName.toUpperCase(Locale.US).replaceAll("[^A-Z0-9]+", "_") + "_API_KEY";
            key = envValue(envKey);
            if (key.isEmpty() && providerName.startsWith("opencode")) key = envValue("OPENCODE_API_KEY");
            if (key.isEmpty() && providerName.contains("github")) key = envValue("GITHUB_TOKEN");
            if (key.isEmpty() && providerName.contains("huggingface")) key = envValue("HF_TOKEN");
        }
        Provider p = Provider.make(cfg.optString("label", providerName), cfg.optString("base_url"),
                model, key, cfg.optBoolean("no_key", key.isEmpty()));
        p.kind = cfg.optString("kind", "openai");
        return p;
    }

    private Provider localProvider(String model) throws Exception {
        boolean downloaded = false;
        JSONArray local = localModels();
        for (int i = 0; i < local.length(); i++) {
            JSONObject l = local.optJSONObject(i);
            if (l != null && model.equals(l.optString("name")) && l.optBoolean("downloaded")) {
                downloaded = true; break;
            }
        }
        if (!downloaded) throw new Exception("Download this GGUF model first in Settings → Models & APIs.");
        String base = envValue("TITAN_LOCAL_URL");
        if (base.isEmpty()) {
            throw new Exception("This GGUF is downloaded, but Android has no embedded llama.cpp runtime. "
                    + "Set TITAN_LOCAL_URL in Settings → Environment to an Ollama or llama.cpp "
                    + "OpenAI-compatible server that serves this model, then try again.");
        }
        Provider p = Provider.make("Local GGUF", base, model, "", true);
        p.kind = "openai";
        return p;
    }

    private String chatModel(Provider provider, String system, String user) throws Exception {
        return chatModel(provider, system, user, null);
    }

    private String chatModel(Provider provider, String system, String user,
                             JSONArray visionParts) throws Exception {
        if (provider == null) throw new Exception("No model is configured. Add one in Settings → Models & APIs.");
        String kind = provider.kind == null ? "openai" : provider.kind;
        if (visionParts != null && visionParts.length() > 0) {
            try {
                if ("anthropic".equalsIgnoreCase(kind)) {
                    return anthropicChat(provider, system, user, visionParts);
                }
                if ("openai".equalsIgnoreCase(kind) || kind.isEmpty()) {
                    return Api.chatParts(provider, system, visionParts);
                }
            } catch (Exception e) {
                if (Api.cancelRequested()) throw e;
                String note = "\n\n[Image attachments could not be sent to this model ("
                        + (e.getMessage() == null ? e.toString() : e.getMessage())
                        + "). The answer below uses filenames and available text only.]";
                return Api.chat(provider, system, user + note);
            }
        }
        return Api.chat(provider, system, user);
    }

    /** Anthropic-native multimodal request used when image attachments are present. */
    private String anthropicChat(Provider provider, String system, String user,
                                 JSONArray visionParts) throws Exception {
        String base = provider.base == null ? "https://api.anthropic.com" : provider.base.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        if (base.endsWith("/v1")) base = base.substring(0, base.length() - 3);
        Object content = user == null ? "" : user;
        if (visionParts != null && visionParts.length() > 0) {
            JSONArray nativeParts = new JSONArray();
            nativeParts.put(new JSONObject().put("type", "text")
                    .put("text", user == null ? "" : user));
            for (int i = 0; i < visionParts.length(); i++) {
                JSONObject part = visionParts.optJSONObject(i);
                if (part == null || !"image_url".equals(part.optString("type"))) continue;
                String url = part.optJSONObject("image_url") == null ? ""
                        : part.optJSONObject("image_url").optString("url", "");
                int comma = url.indexOf(',');
                int semi = url.indexOf(';');
                if (!url.startsWith("data:") || comma < 0 || semi < 0) continue;
                String mediaType = url.substring(5, semi);
                String data = url.substring(comma + 1);
                nativeParts.put(new JSONObject().put("type", "image")
                        .put("source", new JSONObject().put("type", "base64")
                                .put("media_type", mediaType).put("data", data)));
            }
            if (nativeParts.length() > 1) content = nativeParts;
        }
        JSONObject body = new JSONObject().put("model", provider.model)
                .put("max_tokens", 8192)
                .put("messages", new JSONArray().put(new JSONObject()
                        .put("role", "user").put("content", content)));
        if (system != null && !system.trim().isEmpty()) body.put("system", system.trim());
        HttpURLConnection conn = NetRoute.open(new URL(base + "/v1/messages"));
        Api.attachConnection(conn);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(30000);
        conn.setReadTimeout(240000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("anthropic-version", "2023-06-01");
        if (provider.key != null && !provider.key.isEmpty()) {
            conn.setRequestProperty("x-api-key", provider.key.trim());
        }
        OutputStream out = conn.getOutputStream();
        out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        out.close();
        int code = conn.getResponseCode();
        InputStream responseStream = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        Api.attachInput(responseStream);
        String response = readAll(responseStream);
        conn.disconnect();
        if (code >= 400) throw new Exception("HTTP " + code + ": "
                + response.substring(0, Math.min(500, response.length())));
        JSONObject result = new JSONObject(response);
        JSONArray responseContent = result.optJSONArray("content");
        StringBuilder text = new StringBuilder();
        if (responseContent != null) {
            for (int i = 0; i < responseContent.length(); i++) {
                JSONObject block = responseContent.optJSONObject(i);
                if (block != null && "text".equals(block.optString("type")))
                    text.append(block.optString("text"));
            }
        }
        if (text.length() == 0) throw new Exception("Empty response from Anthropic");
        return text.toString();
    }

    private JSONObject testModel(JSONObject b) throws Exception {
        long start = System.currentTimeMillis();
        String model = b.optString("model", TitanStore.db().optString("default_model"));
        Provider p = providerForModel(model);
        if (p == null) {
            try { p = localProvider(model); }
            catch (Exception e) { throw new ApiError(e.getMessage()); }
        }
        String answer = chatModel(p, "You are HEROES. Reply clearly and concisely.", b.optString("prompt", "Say hi in one sentence."));
        return new JSONObject().put("text", answer).put("thinking", "")
                .put("seconds", (System.currentTimeMillis() - start) / 1000.0);
    }

    private JSONObject generate(JSONObject b) throws Exception {
        String kind = b.optString("kind");
        String desc = b.optString("description").trim();
        String model = b.optString("model", TitanStore.db().optString("default_model"));
        if (desc.isEmpty()) throw new ApiError("Add a description");
        String system = kind.equals("skill")
                ? "Write a SKILL.md file. Output only Markdown with YAML front matter: name, description, version."
                : "Write one Python tool file. Start with usage comments; public functions return strings. Output only code.";
        Provider p = providerForModel(model);
        if (p == null) {
            try { p = localProvider(model); }
            catch (Exception e) { throw new ApiError(e.getMessage()); }
        }
        String answer = chatModel(p, system, desc);
        answer = answer.replaceAll("^```[a-zA-Z]*\\n", "").replaceAll("\\n```$", "");
        return new JSONObject().put("content", answer);
    }

    private JSONObject describeSkill(JSONObject b) throws Exception {
        String content = b.optString("content");
        if (content.isEmpty()) throw new ApiError("Add the skill content");
        String model = b.optString("model", TitanStore.db().optString("default_model"));
        Provider provider = providerForModel(model);
        if (provider == null) {
            try { provider = localProvider(model); }
            catch (Exception e) { throw new ApiError(e.getMessage()); }
        }
        String answer = chatModel(provider,
                "Return only a JSON object with name (lowercase kebab-case) and description.", content);
        try {
            int a = answer.indexOf('{'), z = answer.lastIndexOf('}');
            return new JSONObject(answer.substring(a, z + 1));
        } catch (Exception e) {
            return new JSONObject().put("name", "user-skill").put("description", "Use when this skill is relevant.");
        }
    }

    // ---------------- Chats ----------------

    private JSONObject createChat(String project, String model, String mode) throws Exception {
        String id = TitanStore.id();
        long now = TitanStore.now();
        JSONObject c = new JSONObject().put("id", id).put("title", "").put("created", now)
                .put("updated", now).put("pinned", false).put("archived", false)
                .put("project", TitanStore.cleanProject(project, false)).put("model", model == null ? "" : model)
                .put("mode", mode == null ? "" : mode).put("auto_approve", false)
                .put("skills", new JSONArray()).put("thinking", false).put("effort", "medium")
                .put("messages", new JSONArray());
        TitanStore.obj(TitanStore.db(), "chats").put(id, c);
        TitanStore.save();
        return c;
    }

    private JSONObject getChat(String id) throws Exception {
        if (!TitanStore.validId(id)) throw new ApiError("Bad chat id", 400);
        JSONObject c = TitanStore.obj(TitanStore.db(), "chats").optJSONObject(id);
        if (c == null) throw new ApiError("Chat not found", 404);
        return c;
    }

    private JSONObject updateChat(String id, JSONObject d) throws Exception {
        JSONObject c = getChat(id);
        if (d.has("title")) c.put("title", d.optString("title").trim());
        if (d.has("pinned")) c.put("pinned", d.optBoolean("pinned"));
        if (d.has("archived")) {
            c.put("archived", d.optBoolean("archived"));
            if (d.optBoolean("archived")) c.put("pinned", false);
        }
        if (d.has("model")) c.put("model", d.optString("model"));
        if (d.has("mode")) c.put("mode", d.optString("mode"));
        if (d.has("project")) c.put("project", TitanStore.cleanProject(d.optString("project"), false));
        if (d.has("auto_approve")) c.put("auto_approve", d.optBoolean("auto_approve"));
        if (d.has("thinking")) c.put("thinking", d.optBoolean("thinking"));
        if (d.has("effort")) c.put("effort", d.optString("effort", "medium"));
        if (d.has("skills")) c.put("skills", d.optJSONArray("skills"));
        c.put("updated", TitanStore.now());
        TitanStore.save();
        return c;
    }

    private JSONArray listChats(String query, boolean archived) throws Exception {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
        List<JSONObject> chats = new ArrayList<>();
        for (JSONObject c : TitanStore.objects(new JSONArray())) { }
        JSONObject all = TitanStore.obj(TitanStore.db(), "chats");
        for (java.util.Iterator<String> it = all.keys(); it.hasNext();) {
            JSONObject c = all.optJSONObject(it.next());
            if (c == null || c.optBoolean("archived") != archived) continue;
            if (!q.isEmpty()) {
                String hay = c.optString("title").toLowerCase(Locale.US);
                if (!hay.contains(q)) hay = c.optJSONArray("messages") == null ? "" : c.optJSONArray("messages").toString().toLowerCase(Locale.US);
                if (!hay.contains(q)) continue;
            }
            chats.add(new JSONObject().put("id", c.optString("id")).put("title", c.optString("title"))
                    .put("updated", c.optLong("updated")).put("created", c.optLong("created"))
                    .put("pinned", c.optBoolean("pinned")).put("archived", c.optBoolean("archived"))
                    .put("project", c.optString("project")).put("model", c.optString("model"))
                    .put("count", c.optJSONArray("messages") == null ? 0 : c.optJSONArray("messages").length()));
        }
        TitanStore.sortByUpdated(chats);
        JSONArray out = new JSONArray();
        for (JSONObject c : chats) out.put(c);
        return out;
    }

    private JSONObject sendChat(String id, JSONObject body) throws Exception {
        JSONObject chat = getChat(id);
        TitanRun old = runs.get(id);
        if (old != null && !old.done) throw new ApiError("A run is already going in this chat. Wait or stop it.", 409);
        JSONArray messages = chat.optJSONArray("messages");
        if (messages == null) { messages = new JSONArray(); chat.put("messages", messages); }
        String text = body.optString("text").trim();
        JSONArray attachments = new JSONArray();
        JSONArray rawAtts = body.optJSONArray("attachments");
        if (rawAtts != null) {
            for (int i = 0; i < rawAtts.length() && attachments.length() < 12; i++) {
                JSONObject a = rawAtts.optJSONObject(i);
                if (a == null || a.optString("path").isEmpty()) continue;
                JSONObject clean = new JSONObject().put("path", a.optString("path"))
                        .put("name", a.optString("name")).put("pasted", a.optBoolean("pasted"));
                if (a.optBoolean("pasted")) {
                    clean.put("preview", a.optString("preview"))
                            .put("lines", a.optInt("lines", 0)).put("size", a.optInt("size", 0));
                }
                attachments.put(clean);
            }
        }
        if (body.optBoolean("regen")) {
            int lastUser = -1;
            for (int i = messages.length() - 1; i >= 0; i--) {
                JSONObject m = messages.optJSONObject(i);
                if (m != null && "user".equals(m.optString("role"))) { lastUser = i; break; }
            }
            if (lastUser < 0) throw new ApiError("Nothing to regenerate");
            JSONObject last = messages.getJSONObject(lastUser);
            truncateMessages(messages, lastUser + 1);
            text = last.optString("text");
            attachments = last.optJSONArray("attachments") == null ? new JSONArray()
                    : last.optJSONArray("attachments");
        } else {
            if (text.isEmpty() && attachments.length() == 0) throw new ApiError("Empty message", 400);
            if (text.length() > 40000) throw new ApiError("Message too long (max 40000 chars)", 413);
            if (body.has("edit_index")) {
                int idx = body.optInt("edit_index", -1);
                if (idx >= 0 && idx < messages.length()) truncateMessages(messages, idx);
            }
            JSONObject user = new JSONObject().put("id", TitanStore.id().substring(0, 10))
                    .put("ts", TitanStore.now()).put("role", "user").put("text", text)
                    .put("attachments", attachments);
            messages.put(user);
            chat.put("updated", TitanStore.now());
            if (chat.optString("title").isEmpty()) chat.put("title", autoTitle(text));
        }
        chat.put("updated", TitanStore.now());
        TitanStore.save();
        TitanRun run = new TitanRun(id, text, attachments);
        runs.put(id, run);
        run.start();
        return new JSONObject().put("ok", true).put("from", 0).put("events", run.events.size());
    }

    private static void truncateMessages(JSONArray messages, int keep) {
        while (messages.length() > keep) messages.remove(messages.length() - 1);
    }

    private static String autoTitle(String text) {
        String t = text.replaceAll("```.*?```", " ").replaceAll("\\s+", " ").trim();
        if (t.length() > 52) {
            int cut = t.lastIndexOf(' ', 52);
            t = (cut > 10 ? t.substring(0, cut) : t.substring(0, 52)) + "…";
        }
        return t.isEmpty() ? "New chat" : t;
    }

    private void streamRun(Request req, OutputStream out) throws Exception {
        if (sessionUser(req) == null) { sendJson(out, 401, error("auth")); return; }
        String id = req.path.split("/")[3];
        TitanRun run = runs.get(id);
        if (run == null) { sendJson(out, 404, error("Run not found")); return; }
        int from = 0;
        try { from = Integer.parseInt(req.queryMap.getOrDefault("from", "0")); } catch (Exception ignored) { }
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream; charset=utf-8\r\n"
                + "Cache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.flush();
        int index = Math.max(0, from);
        while (true) {
            JSONObject ev;
            synchronized (run) {
                while (index >= run.events.size() && !run.done) {
                    try { run.wait(30000); } catch (InterruptedException ignored) { }
                }
                if (index < run.events.size()) ev = run.events.get(index++);
                else if (run.done) break;
                else continue;
            }
            out.write(("data: " + ev.toString() + "\n\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            if (ev.optString("k").equals("end")) break;
        }
    }

    // ---------------- Projects and workspace ----------------

    private void addProject(String name) {
        if (name == null || name.isEmpty()) return;
        JSONArray projects = TitanStore.arr(TitanStore.db(), "projects");
        for (JSONObject p : TitanStore.objects(projects)) if (name.equals(p.optString("name"))) return;
        try { projects.put(new JSONObject().put("name", name).put("created", TitanStore.now())); }
        catch (Exception ignored) { }
        TitanStore.save();
    }

    private JSONArray listProjects() throws Exception {
        JSONArray chats = listChats("", false);
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (int i = 0; i < chats.length(); i++) {
            JSONObject c = chats.optJSONObject(i);
            String p = c.optString("project");
            counts.put(p, counts.getOrDefault(p, 0) + 1);
        }
        JSONArray out = new JSONArray();
        File base = TitanStore.projects();
        File[] dirs = base.listFiles();
        if (dirs != null) {
            java.util.Arrays.sort(dirs, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File f : dirs) {
                if (!f.isDirectory() || f.getName().startsWith(".")) continue;
                out.put(new JSONObject().put("name", f.getName()).put("chats", counts.getOrDefault(f.getName(), 0)));
            }
        }
        return out;
    }

    private JSONObject renameProject(String old, String next) throws Exception {
        String from = TitanStore.cleanProject(old, false), to = TitanStore.cleanProject(next, false);
        if (from.isEmpty() || to.isEmpty()) throw new ApiError("Project name required");
        File src = new File(TitanStore.projects(), from), dst = new File(TitanStore.projects(), to);
        if (!src.isDirectory()) throw new ApiError("Project not found", 404);
        if (dst.exists()) throw new ApiError("A project with this name already exists", 409);
        if (!src.renameTo(dst)) throw new ApiError("Couldn't rename the folder");
        JSONArray projects = TitanStore.arr(TitanStore.db(), "projects");
        for (JSONObject p : TitanStore.objects(projects)) if (from.equals(p.optString("name"))) p.put("name", to);
        for (JSONObject chat : TitanStore.objects(new JSONArray())) { }
        JSONObject chats = TitanStore.obj(TitanStore.db(), "chats");
        for (java.util.Iterator<String> it = chats.keys(); it.hasNext();) {
            JSONObject ch = chats.optJSONObject(it.next());
            if (ch != null && from.equals(ch.optString("project"))) ch.put("project", to);
        }
        TitanStore.save();
        return new JSONObject().put("name", to);
    }

    private JSONObject deleteProject(String name, JSONObject body) throws Exception {
        String clean = TitanStore.cleanProject(name, false);
        if (clean.isEmpty()) throw new ApiError("Project name required", 400);
        JSONObject chats = TitanStore.obj(TitanStore.db(), "chats");
        for (java.util.Iterator<String> it = chats.keys(); it.hasNext();) {
            JSONObject ch = chats.optJSONObject(it.next());
            if (ch != null && clean.equals(ch.optString("project"))) ch.put("project", "");
        }
        JSONArray projects = TitanStore.arr(TitanStore.db(), "projects");
        for (int i = projects.length() - 1; i >= 0; i--) {
            JSONObject p = projects.optJSONObject(i);
            if (p != null && clean.equals(p.optString("name"))) projects.remove(i);
        }
        if (body == null || body.optBoolean("remove_files", true)) {
            File base = TitanStore.projects().getCanonicalFile();
            File target = new File(base, clean).getCanonicalFile();
            if (!target.equals(base)
                    && target.getAbsolutePath().startsWith(base.getAbsolutePath() + File.separator)) {
                deleteRecursive(target);
            } else {
                throw new ApiError("Refusing to delete the projects folder", 400);
            }
        }
        TitanStore.save();
        return new JSONObject().put("ok", true);
    }

    private JSONArray listFiles(String project) throws Exception {
        File base = TitanStore.workspace(project);
        JSONArray out = new JSONArray();
        java.util.ArrayDeque<File> stack = new java.util.ArrayDeque<>();
        stack.push(base);
        while (!stack.isEmpty() && out.length() < 1500) {
            File dir = stack.pop();
            File[] files = dir.listFiles();
            if (files == null) continue;
            java.util.Arrays.sort(files, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File f : files) {
                if (f.getName().startsWith(".")) continue;
                String rel = base.toURI().relativize(f.toURI()).getPath();
                if (rel.endsWith("/")) rel = rel.substring(0, rel.length() - 1);
                out.put(new JSONObject().put("path", rel).put("name", f.getName())
                        .put("dir", f.isDirectory()).put("size", f.isDirectory() ? 0 : f.length())
                        .put("mtime", f.lastModified() / 1000.0));
                if (f.isDirectory()) stack.push(f);
            }
        }
        return out;
    }

    private JSONObject readFile(String project, String path) throws Exception {
        File f = TitanStore.safeFile(project, path);
        if (!f.isFile()) throw new ApiError("File not found", 404);
        String ext = extension(f.getName());
        if (isImage(ext)) return new JSONObject().put("kind", "image").put("name", f.getName()).put("size", f.length());
        long len = Math.min(f.length(), 400000);
        byte[] data = new byte[(int) len];
        FileInputStream in = new FileInputStream(f);
        int off = 0, n;
        while (off < len && (n = in.read(data, off, (int) len - off)) > 0) off += n;
        in.close();
        for (int i = 0; i < Math.min(off, 2048); i++) {
            if (data[i] == 0) return new JSONObject().put("kind", "binary").put("name", f.getName()).put("size", f.length());
        }
        return new JSONObject().put("kind", "text").put("name", f.getName()).put("size", f.length())
                .put("truncated", f.length() > len).put("text", new String(data, 0, off, StandardCharsets.UTF_8));
    }

    private void serveWorkspaceFile(Request req, OutputStream out) throws Exception {
        File f = TitanStore.safeFile(req.queryMap.get("project"), req.queryMap.get("path"));
        if (!f.isFile()) { sendJson(out, 404, error("File not found")); return; }
        String type = contentType(extension(f.getName()));
        if (req.queryMap.containsKey("dl")) type = "application/octet-stream";
        long length = f.length();
        StringBuilder head = new StringBuilder("HTTP/1.1 200 OK\r\n");
        head.append("Content-Type: ").append(type).append("\r\n");
        head.append("Content-Length: ").append(length).append("\r\n");
        head.append("Cache-Control: no-store\r\n");
        if (req.queryMap.containsKey("dl")) {
            String safeName = f.getName().replace("\\", "_").replace("\"", "_")
                    .replace("\r", "_").replace("\n", "_");
            head.append("Content-Disposition: attachment; filename*=UTF-8''")
                    .append(java.net.URLEncoder.encode(safeName, "UTF-8")).append("\r\n");
        }
        head.append("\r\n");
        out.write(head.toString().getBytes(StandardCharsets.US_ASCII));
        FileInputStream in = new FileInputStream(f);
        byte[] buf = new byte[65536];
        long remaining = length;
        try {
            while (remaining > 0) {
                int n = in.read(buf, 0, (int) Math.min(buf.length, remaining));
                if (n < 0) break;
                out.write(buf, 0, n);
                remaining -= n;
            }
        } finally {
            in.close();
        }
        out.flush();
        if (remaining != 0) throw new IOException("File changed while it was being served");
    }

    private JSONObject saveUpload(JSONObject b) throws Exception {
        byte[] raw = Base64.decode(b.optString("data"), Base64.DEFAULT);
        if (raw.length == 0) throw new ApiError("Empty file");
        if (raw.length > 4_500_000) throw new ApiError("File is over 4.5 MB", 413);
        File base = TitanStore.workspace(b.optString("project"));
        File up = new File(base, "uploads");
        if (!up.exists()) up.mkdirs();
        String name = new File(b.optString("name", "file")).getName().replaceAll("[^A-Za-z0-9_. \\-\\u0600-\\u06FF]", "_");
        if (name.isEmpty()) name = "file";
        File target = new File(up, name);
        int i = 1;
        while (target.exists()) {
            int dot = name.lastIndexOf('.');
            String stem = dot > 0 ? name.substring(0, dot) : name;
            String ext = dot > 0 ? name.substring(dot) : "";
            target = new File(up, stem + "-" + (i++) + ext);
        }
        FileOutputStream out = new FileOutputStream(target);
        out.write(raw);
        out.close();
        String rel = base.toURI().relativize(target.toURI()).getPath();
        return new JSONObject().put("path", rel).put("name", target.getName()).put("size", raw.length);
    }

    private static String extension(String name) {
        int p = name.lastIndexOf('.');
        return p < 0 ? "" : name.substring(p).toLowerCase(Locale.US);
    }

    private static boolean isImage(String ext) {
        return ext.equals(".png") || ext.equals(".jpg") || ext.equals(".jpeg") || ext.equals(".gif")
                || ext.equals(".webp") || ext.equals(".bmp") || ext.equals(".svg") || ext.equals(".ico");
    }

    private static String contentType(String ext) {
        if (ext.equals(".png")) return "image/png";
        if (ext.equals(".jpg") || ext.equals(".jpeg")) return "image/jpeg";
        if (ext.equals(".gif")) return "image/gif";
        if (ext.equals(".webp")) return "image/webp";
        if (ext.equals(".svg")) return "image/svg+xml";
        if (ext.equals(".html")) return "text/html; charset=utf-8";
        if (ext.equals(".json")) return "application/json";
        if (ext.equals(".pdf")) return "application/pdf";
        return "text/plain; charset=utf-8";
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        try {
            if (java.nio.file.Files.isSymbolicLink(f.toPath())) {
                f.delete();
                return;
            }
        } catch (Exception ignored) { }
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        f.delete();
    }

    // ---------------- Skills, tools, MCP, env ----------------

    private JSONArray builtinSkills() {
        if (skillsCache != null) return skillsCache;
        try {
            skillsCache = new JSONArray(new String(readAsset("titan/skills-index.json"), StandardCharsets.UTF_8));
        } catch (Exception e) {
            skillsCache = new JSONArray();
        }
        return skillsCache;
    }

    private JSONArray listSkills() throws Exception {
        JSONArray out = new JSONArray();
        Map<String, JSONObject> custom = new LinkedHashMap<>();
        for (JSONObject s : TitanStore.objects(TitanStore.arr(TitanStore.db(), "custom_skills"))) {
            custom.put(s.optString("name"), s);
        }
        List<String> customNames = new ArrayList<>(custom.keySet());
        Collections.sort(customNames, String.CASE_INSENSITIVE_ORDER);
        for (String name : customNames) {
            JSONObject s = custom.get(name);
            String content = s.optString("content");
            String desc = s.optString("description");
            if (desc.isEmpty()) desc = skillDescription(content);
            out.put(new JSONObject().put("name", name).put("description", clip(desc, 200))
                    .put("custom", true).put("size", content.length()));
        }
        List<JSONObject> built = new ArrayList<>();
        for (int i = 0; i < builtinSkills().length(); i++) {
            JSONObject s = builtinSkills().optJSONObject(i);
            if (s == null) continue;
            String name = s.optString("name");
            if (name.isEmpty() || name.equalsIgnoreCase("readme") || custom.containsKey(name)) continue;
            built.add(s);
        }
        Collections.sort(built, (a, b) -> a.optString("name").compareToIgnoreCase(b.optString("name")));
        for (JSONObject s : built) out.put(new JSONObject().put("name", s.optString("name"))
                .put("description", clip(s.optString("description"), 200))
                .put("custom", false).put("size", s.optLong("size", 0)));
        return out;
    }

    private static String clip(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String skillDescription(String content) {
        Matcher m = Pattern.compile("(?m)^description:\\s*(.+)$").matcher(content == null ? "" : content);
        if (m.find()) return m.group(1).trim();
        for (String line : (content == null ? "" : content).split("\\r?\\n")) {
            String t = line.trim();
            if (t.isEmpty() || t.equals("---") || t.startsWith("name:")) continue;
            return t.replaceFirst("^#+\\s*", "");
        }
        return "";
    }

    private JSONObject getSkill(String name) throws Exception {
        for (JSONObject s : TitanStore.objects(TitanStore.arr(TitanStore.db(), "custom_skills"))) {
            if (name.equals(s.optString("name"))) return s;
        }
        for (int i = 0; i < builtinSkills().length(); i++) {
            JSONObject s = builtinSkills().optJSONObject(i);
            if (s != null && name.equals(s.optString("name"))) {
                String text = SourceFiles.readAsset(c, "repos/" + s.optString("path"));
                return new JSONObject().put("name", name).put("content", text).put("custom", false);
            }
        }
        throw new ApiError("Skill not found", 404);
    }

    private JSONObject saveSkill(String name, String content) throws Exception {
        if (!name.matches("^[a-z0-9][a-z0-9_-]{0,60}$")) throw new ApiError("Bad skill name");
        JSONArray skills = TitanStore.arr(TitanStore.db(), "custom_skills");
        JSONObject found = null;
        for (int i = 0; i < skills.length(); i++) {
            JSONObject s = skills.optJSONObject(i);
            if (s != null && name.equals(s.optString("name"))) { found = s; break; }
        }
        if (found == null) {
            found = new JSONObject().put("name", name);
            skills.put(found);
        }
        String desc = "";
        Matcher m = Pattern.compile("(?m)^description:\\s*(.+)$").matcher(content);
        if (m.find()) desc = m.group(1).trim();
        found.put("description", desc).put("content", content).put("size", content.length()).put("custom", true);
        TitanStore.save();
        return new JSONObject().put("ok", true);
    }

    private JSONObject deleteSkill(String name) throws Exception {
        JSONArray skills = TitanStore.arr(TitanStore.db(), "custom_skills");
        for (int i = skills.length() - 1; i >= 0; i--) {
            JSONObject s = skills.optJSONObject(i);
            if (s != null && name.equals(s.optString("name"))) skills.remove(i);
        }
        TitanStore.save();
        return new JSONObject().put("ok", true);
    }

    private JSONArray listTools() throws Exception {
        JSONArray out = new JSONArray();
        for (String[] bt : TitanTools.BUILTIN_CATALOG) {
            out.put(new JSONObject().put("name", bt[0]).put("description", bt[1])
                    .put("doc", "HEROES · native Android").put("custom", false));
        }
        for (OmegaTools.Tool t : OmegaTools.tools()) {
            out.put(new JSONObject().put("name", t.id).put("description", t.description)
                    .put("doc", t.repo + " · " + t.name).put("custom", false));
        }
        for (JSONObject t : TitanStore.objects(TitanStore.arr(TitanStore.db(), "custom_tools"))) {
            out.put(new JSONObject().put("name", t.optString("name"))
                    .put("description", t.optString("description", "Custom HEROES tool"))
                    .put("doc", "Custom tool").put("custom", true));
        }
        return out;
    }

    private JSONObject getTool(String name) throws Exception {
        for (JSONObject t : TitanStore.objects(TitanStore.arr(TitanStore.db(), "custom_tools"))) {
            if (name.equals(t.optString("name"))) return t;
        }
        String nativeDoc = TitanTools.docFor(name);
        if (nativeDoc != null) {
            return new JSONObject().put("name", name).put("content", nativeDoc).put("custom", false);
        }
        OmegaTools.Tool tool = OmegaTools.byId(name);
        if (tool != null) {
            StringBuilder doc = new StringBuilder("# OMEGA native tool: ").append(tool.id)
                    .append("\n# ").append(tool.description).append("\n# Repository: ").append(tool.repo).append("\n\n");
            doc.append("Parameters:\n");
            for (OmegaTools.Param p : tool.params) {
                doc.append("- ").append(p.key).append(p.required ? " (required): " : " (optional): ")
                        .append(p.hint).append("\n");
            }
            return new JSONObject().put("name", name).put("content", doc.toString()).put("custom", false);
        }
        String path = "dark-ps_Titan/interpreter/" + name + ".py";
        try {
            return new JSONObject().put("name", name).put("content", SourceFiles.readAsset(c, "repos/" + path)).put("custom", false);
        } catch (Exception e) {
            throw new ApiError("Tool not found", 404);
        }
    }

    private JSONObject saveTool(String name, String content) throws Exception {
        if (!name.matches("^[A-Za-z0-9][A-Za-z0-9_-]{0,50}$")) throw new ApiError("Bad tool name");
        JSONArray tools = TitanStore.arr(TitanStore.db(), "custom_tools");
        JSONObject found = null;
        for (int i = 0; i < tools.length(); i++) {
            JSONObject t = tools.optJSONObject(i);
            if (t != null && name.equals(t.optString("name"))) { found = t; break; }
        }
        if (found == null) { found = new JSONObject().put("name", name); tools.put(found); }
        found.put("content", content).put("description", firstComment(content)).put("custom", true);
        TitanStore.save();
        return new JSONObject().put("ok", true);
    }

    private JSONObject deleteTool(String name) throws Exception {
        JSONArray tools = TitanStore.arr(TitanStore.db(), "custom_tools");
        for (int i = tools.length() - 1; i >= 0; i--) {
            JSONObject t = tools.optJSONObject(i);
            if (t != null && name.equals(t.optString("name"))) tools.remove(i);
        }
        TitanStore.save();
        return new JSONObject().put("ok", true);
    }

    private JSONArray listCustom(String key, String kind) throws Exception {
        JSONArray out = new JSONArray();
        for (JSONObject t : TitanStore.objects(TitanStore.arr(TitanStore.db(), key))) out.put(t);
        return out;
    }

    private JSONObject getCustom(String key, String name) throws Exception {
        for (JSONObject t : TitanStore.objects(TitanStore.arr(TitanStore.db(), key))) {
            if (name.equals(t.optString("name"))) return t;
        }
        throw new ApiError("Not found", 404);
    }

    private JSONObject deleteCustom(String key, String name) throws Exception {
        JSONArray a = TitanStore.arr(TitanStore.db(), key);
        for (int i = a.length() - 1; i >= 0; i--) {
            JSONObject t = a.optJSONObject(i);
            if (t != null && name.equals(t.optString("name"))) a.remove(i);
        }
        TitanStore.save();
        return new JSONObject().put("ok", true);
    }

    private JSONObject saveServiceFile(JSONObject b) throws Exception {
        String name = b.optString("filename").trim();
        if (!name.matches("^[A-Za-z0-9_-]+\\.py$")) throw new ApiError("Python filename required");
        return saveTool(name.substring(0, name.length() - 3), b.optString("code"));
    }

    private static String firstComment(String content) {
        for (String line : content.split("\\n")) {
            if (line.startsWith("#")) {
                String s = line.substring(1).trim();
                if (!s.isEmpty()) return s;
            }
        }
        return "Custom HEROES tool";
    }

    private JSONArray mcpCatalog() throws Exception {
        JSONArray catalog = new JSONArray(new String(readAsset("titan/mcp-catalog.json"), StandardCharsets.UTF_8));
        JSONObject servers = TitanStore.obj(TitanStore.obj(TitanStore.db(), "mcp"), "servers");
        JSONArray out = new JSONArray();
        for (int i = 0; i < catalog.length(); i++) {
            JSONObject item = catalog.getJSONObject(i);
            String type = item.optString("type", item.optString("url", "").isEmpty() ? "stdio" : "http");
            boolean httpReady = "http".equalsIgnoreCase(type) || "sse".equalsIgnoreCase(type)
                    || !item.optString("url", "").isEmpty();
            item.put("added", servers.has(item.optString("id"))).put("runtime_ok", httpReady);
            out.put(item);
        }
        return out;
    }

    private JSONArray listMcp() throws Exception {
        JSONArray out = new JSONArray();
        JSONObject servers = TitanStore.obj(TitanStore.obj(TitanStore.db(), "mcp"), "servers");
        for (java.util.Iterator<String> it = servers.keys(); it.hasNext();) {
            String name = it.next();
            JSONObject s = servers.optJSONObject(name);
            if (s == null) continue;
            JSONObject row = new JSONObject(s.toString()).put("name", name);
            if (!row.has("type")) row.put("type", row.optString("url").isEmpty() ? "stdio" : "http");
            JSONObject env = row.optJSONObject("env");
            JSONArray envKeys = new JSONArray();
            if (env != null) for (java.util.Iterator<String> ek = env.keys(); ek.hasNext();) {
                String key = ek.next();
                envKeys.put(key);
                env.put(key, mask(env.optString(key)));
            }
            row.put("env_keys", envKeys);
            out.put(row);
        }
        return out;
    }

    private JSONObject listEnv() throws Exception {
        JSONArray out = new JSONArray();
        JSONObject env = TitanStore.obj(TitanStore.db(), "env");
        List<String> keys = new ArrayList<>();
        for (java.util.Iterator<String> it = env.keys(); it.hasNext();) keys.add(it.next());
        Collections.sort(keys);
        for (String k : keys) {
            String v = env.optString(k);
            out.put(new JSONObject().put("key", k).put("value", v.isEmpty() ? "" : "••••"
                    + (v.length() > 4 ? v.substring(v.length() - 4) : "")).put("set", true));
        }
        String[][] hints = {
                {"OPENCODE_API_KEY", "Optional OpenCode Zen / Mobile key for higher free limits (opencode.ai/auth)"},
                {"OPENROUTER_API_KEY", "OpenRouter free API key for :free models (openrouter.ai/keys)"},
                {"GROQ_API_KEY", "Groq free-tier API key (console.groq.com)"},
                {"CEREBRAS_API_KEY", "Cerebras free-tier API key (cloud.cerebras.ai)"},
                {"GEMINI_API_KEY", "Google Gemini AI Studio free API key"},
                {"GITHUB_TOKEN", "GitHub token for GitHub Models free tier & repo inspection"},
                {"NVIDIA_API_KEY", "NVIDIA NIM free-tier API key (build.nvidia.com)"},
                {"HF_TOKEN", "Hugging Face token for HF Inference Router & gated GGUF repos"},
                {"ZAI_API_KEY", "Z.ai GLM API key"},
                {"OPENAI_API_KEY", "OpenAI API key"},
                {"ANTHROPIC_API_KEY", "Anthropic API key"},
                {"DEEPSEEK_API_KEY", "DeepSeek API key"},
                {"MISTRAL_API_KEY", "Mistral API key"},
                {"XAI_API_KEY", "xAI API key"},
                {"TOGETHER_API_KEY", "Together AI API key"}
        };
        JSONArray hintRows = new JSONArray();
        for (String[] h : hints) if (!env.has(h[0])) hintRows.put(new JSONObject()
                .put("key", h[0]).put("desc", h[1]));
        return new JSONObject().put("vars", out).put("hints", hintRows);
    }

    // ---------------- Local models ----------------

    private static final String[][] BUILTIN_LOCAL = {
            {"iceAI", "bartowski/darkps_ice-AI-GGUF"},
            {"deepseek-v4-flash", "ivanfioravanti/deepseek-v4-gguf"},
            {"qwen3.6-35b", "mudler/Qwen3.6-35B-A3B-NVFP4-GGUF"},
            {"DeepSeek-r1", "lmstudio-community/DeepSeek-R1-Distill-Qwen-32B-GGUF"},
            {"DeepSeek-v3", "gghfez/DeepSeek-V3-0324-Opus3-Styletune-GGUF"}
    };

    private File localModelDir(String name) {
        return new File(new File(TitanStore.root(), "models"), name);
    }

    private static boolean validGguf(File f) {
        if (f == null || !f.isFile() || f.length() < 64L * 1024L * 1024L) return false;
        if (f.getName().toLowerCase(Locale.US).endsWith("imatrix.gguf")) return false;
        try {
            FileInputStream in = new FileInputStream(f);
            byte[] magic = new byte[4];
            int n = in.read(magic);
            in.close();
            return n == 4 && magic[0] == 'G' && magic[1] == 'G' && magic[2] == 'U' && magic[3] == 'F';
        } catch (Exception e) {
            return false;
        }
    }

    private static String quantOf(String name) {
        Matcher m = Pattern.compile("(IQ\\d_[A-Z0-9_]+|Q\\d_[A-Z0-9_]+|Q\\d|F16|F32|BF16|MXFP4)",
                Pattern.CASE_INSENSITIVE).matcher(name);
        return m.find() ? m.group(1).toUpperCase(Locale.US) : "?";
    }

    private static String humanBytes(long n) {
        if (n <= 0) return "";
        if (n >= 1073741824L) return String.format(Locale.US, "%.2f GB", n / 1073741824.0);
        if (n >= 1048576L) return String.format(Locale.US, "%.1f MB", n / 1048576.0);
        if (n >= 1024L) return String.format(Locale.US, "%.0f KB", n / 1024.0);
        return n + " B";
    }

    private JSONObject localRow(String name, String repo, boolean managed) throws Exception {
        File folder = localModelDir(name);
        JSONObject meta = new JSONObject();
        File mf = new File(folder, "meta.json");
        if (mf.isFile()) {
            try {
                byte[] data = new byte[(int) Math.min(mf.length(), 65536)];
                FileInputStream in = new FileInputStream(mf);
                int n = in.read(data), off = Math.max(0, n);
                in.close();
                meta = new JSONObject(new String(data, 0, off, StandardCharsets.UTF_8));
            } catch (Exception ignored) { }
        }
        String chosen = meta.optString("gguf_file", "");
        File selected = chosen.isEmpty() ? null : new File(folder, chosen);
        File found = validGguf(selected) ? selected : null;
        if (found == null && folder.isDirectory()) {
            File[] files = folder.listFiles();
            if (files != null) for (File f : files) if (validGguf(f)) { found = f; break; }
        }
        boolean runtimeConfigured = !envValue("TITAN_LOCAL_URL").isEmpty();
        JSONObject row = new JSONObject().put("name", name).put("repo", repo).put("managed", managed)
                .put("downloaded", found != null)
                .put("runnable", found != null && runtimeConfigured)
                .put("runtime", runtimeConfigured ? "external" : "none")
                .put("file", found == null ? chosen : found.getName())
                .put("quant", meta.optString("quant", found == null ? "" : quantOf(found.getName())))
                .put("size", meta.optString("file_size_text", found == null ? "" : humanBytes(found.length())));
        return row;
    }

    private JSONArray localModels() throws Exception {
        JSONArray out = new JSONArray();
        for (String[] row : BUILTIN_LOCAL) out.put(localRow(row[0], row[1], false));
        for (JSONObject l : TitanStore.objects(TitanStore.arr(TitanStore.db(), "local_models"))) {
            out.put(localRow(l.optString("name"), l.optString("repo"), true));
        }
        return out;
    }

    private JSONObject addLocal(String name, String repo) throws Exception {
        name = name == null ? "" : name.trim();
        repo = repo == null ? "" : repo.trim();
        if (!name.matches("^[A-Za-z0-9][A-Za-z0-9_.-]{0,80}$")) {
            throw new ApiError("Model name: letters, digits, - _ .");
        }
        if (!repo.matches("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")) {
            throw new ApiError("Repo must be owner/repo on HuggingFace");
        }
        for (String[] builtin : BUILTIN_LOCAL) if (builtin[0].equals(name)) {
            throw new ApiError("A local model with this name exists");
        }
        JSONArray local = TitanStore.arr(TitanStore.db(), "local_models");
        for (JSONObject l : TitanStore.objects(local)) if (name.equals(l.optString("name"))) {
            throw new ApiError("A local model with this name exists");
        }
        local.put(new JSONObject().put("name", name).put("repo", repo));
        TitanStore.save();
        return new JSONObject().put("ok", true);
    }

    private JSONObject deleteLocal(String name, boolean removeFiles) throws Exception {
        for (String[] builtin : BUILTIN_LOCAL) if (builtin[0].equals(name)) {
            throw new ApiError("Built-in model, can't delete it here", 409);
        }
        JSONArray local = TitanStore.arr(TitanStore.db(), "local_models");
        boolean found = false;
        for (int i = local.length() - 1; i >= 0; i--) {
            JSONObject l = local.optJSONObject(i);
            if (l != null && name.equals(l.optString("name"))) { local.remove(i); found = true; }
        }
        if (!found) throw new ApiError("Local model not found", 404);
        if (removeFiles) deleteRecursive(localModelDir(name));
        TitanStore.save();
        return new JSONObject().put("ok", true);
    }

    private String envValue(String key) {
        return TitanStore.obj(TitanStore.db(), "env").optString(key, "");
    }

    private JSONObject listGguf(String repo) throws Exception {
        if (repo == null || !repo.matches("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")) throw new ApiError("Bad repo");
        URL url = new URL("https://huggingface.co/api/models/" + repo + "?blobs=true");
        HttpURLConnection conn = NetRoute.open(url);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(25000);
        conn.setRequestProperty("Accept", "application/json");
        String token = envValue("HF_TOKEN");
        if (!token.isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + token);
        int code = conn.getResponseCode();
        String body = readAll(code >= 400 ? conn.getErrorStream() : conn.getInputStream());
        conn.disconnect();
        if (code == 401 || code == 403) throw new ApiError("Repo needs HF_TOKEN (set it in Environment)", 401);
        if (code == 404) throw new ApiError("Repo not found", 404);
        if (code >= 400) throw new ApiError("Can't reach Hugging Face: HTTP " + code, 502);
        JSONObject root = new JSONObject(body);
        JSONArray siblings = root.optJSONArray("siblings");
        List<JSONObject> files = new ArrayList<>();
        if (siblings != null) for (int i = 0; i < siblings.length(); i++) {
            JSONObject f = siblings.optJSONObject(i);
            if (f == null) continue;
            String name = f.optString("rfilename");
            String low = name.toLowerCase(Locale.US);
            if (!low.endsWith(".gguf") || low.endsWith("imatrix.gguf")) continue;
            long size = f.optLong("size", 0);
            files.add(new JSONObject().put("file", name).put("size", size)
                    .put("size_text", humanBytes(size)).put("quant", quantOf(name)));
        }
        Collections.sort(files, Comparator.comparingLong(f -> f.optLong("size", 0)));
        if (files.isEmpty()) throw new ApiError("No GGUF files in this repo", 404);
        JSONArray out = new JSONArray();
        for (JSONObject f : files) out.put(f);
        return new JSONObject().put("files", out);
    }

    private JSONObject startLocalDownload(JSONObject b) throws Exception {
        String name = b.optString("name"), file = b.optString("file");
        JSONObject model = null;
        for (JSONObject l : TitanStore.objects(TitanStore.arr(TitanStore.db(), "local_models"))) {
            if (name.equals(l.optString("name"))) { model = l; break; }
        }
        if (model == null) {
            for (String[] builtin : BUILTIN_LOCAL) if (builtin[0].equals(name)) {
                model = new JSONObject().put("name", name).put("repo", builtin[1]);
                break;
            }
        }
        if (model == null) throw new ApiError("Local model not found", 404);
        if (file.isEmpty() || file.contains("..") || file.startsWith("/") || file.startsWith("\\")) {
            throw new ApiError("Bad GGUF filename");
        }
        for (JSONObject job : jobs.values()) {
            if (name.equals(job.optString("name")) && "running".equals(job.optString("status"))) {
                throw new ApiError("Already downloading", 409);
            }
        }
        String repo = model.optString("repo");
        String id = TitanStore.id();
        JSONObject job = new JSONObject().put("id", id).put("name", name).put("file", file)
                .put("status", "running").put("progress", 0).put("done", false)
                .put("total", 0).put("downloaded", 0).put("speed", 0).put("error", "");
        jobs.put(id, job);
        JSONObject target = model;
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String url = "https://huggingface.co/" + repo + "/resolve/main/" + file;
                conn = NetRoute.open(new URL(url));
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(60000);
                String token = envValue("HF_TOKEN");
                if (!token.isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + token);
                File dir = localModelDir(name);
                if (!dir.exists()) dir.mkdirs();
                File dest = new File(dir, new File(file).getName());
                File part = new File(dir, dest.getName() + ".part");
                long existing = part.isFile() ? part.length() : 0;
                if (existing > 0) conn.setRequestProperty("Range", "bytes=" + existing + "-");
                conn.connect();
                int code = conn.getResponseCode();
                if (code == 401 || code == 403) throw new IOException("Needs HF_TOKEN");
                if (code == 416) {
                    part.delete();
                    throw new IOException("Partial file is broken. Retry the download.");
                }
                if (code >= 400) throw new IOException("HTTP " + code);
                if (existing > 0 && code != 206) existing = 0;
                long length = conn.getContentLengthLong();
                long total = length > 0 ? existing + length : 0;
                job.put("total", total);
                InputStream in = conn.getInputStream();
                FileOutputStream out = new FileOutputStream(part, existing > 0);
                byte[] buf = new byte[65536];
                long done = existing;
                long started = System.currentTimeMillis();
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    done += n;
                    job.put("downloaded", done);
                    if (total > 0) job.put("progress", Math.min(1.0, done / (double) total));
                    long elapsed = System.currentTimeMillis() - started;
                    if (elapsed > 0) job.put("speed", Math.round((done - existing) * 1000.0 / elapsed));
                }
                out.flush(); out.close(); in.close();
                if (!part.renameTo(dest)) {
                    FileInputStream copyIn = new FileInputStream(part);
                    FileOutputStream copyOut = new FileOutputStream(dest);
                    while ((n = copyIn.read(buf)) > 0) copyOut.write(buf, 0, n);
                    copyIn.close(); copyOut.close(); part.delete();
                }
                if (!validGguf(dest)) {
                    dest.delete();
                    throw new IOException("Downloaded file is not a valid GGUF model");
                }
                JSONObject meta = new JSONObject().put("repo_id", repo).put("model_name", name)
                        .put("gguf_file", dest.getName()).put("gguf_name", new File(file).getName())
                        .put("quant", quantOf(file)).put("size", dest.length())
                        .put("file_size", dest.length()).put("file_size_text", humanBytes(dest.length()))
                        .put("saved_at", TitanStore.now());
                FileOutputStream metaOut = new FileOutputStream(new File(dir, "meta.json"));
                metaOut.write(meta.toString(2).getBytes(StandardCharsets.UTF_8));
                metaOut.close();
                target.put("downloaded", true).put("file", dest.getName()).put("size", humanBytes(dest.length()));
                TitanStore.save();
                job.put("status", "done").put("done", true).put("progress", 1);
            } catch (Exception e) {
                try {
                    job.put("status", "error").put("error", String.valueOf(e.getMessage())).put("done", true);
                } catch (Exception ignored) { }
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "titan-download-" + id).start();
        return new JSONObject().put("ok", true).put("job", id);
    }

    private boolean localRuntimeAvailable() {
        // The Android adapter does not embed a GGUF inference engine.  A
        // downloaded file becomes usable only when the user points
        // TITAN_LOCAL_URL at a compatible external runtime.
        return !envValue("TITAN_LOCAL_URL").isEmpty();
    }

    // ---------------- Titan feature cards ----------------

    private JSONObject featureRoll() throws Exception {
        JSONArray catalog = new JSONArray();
        catalog.put(new JSONObject().put("id", "timemachine").put("name", "Time Machine").put("icon", "history")
                .put("desc", "Snapshot the workspace and roll it back in one click"));
        catalog.put(new JSONObject().put("id", "sweep").put("name", "Secret Sweep").put("icon", "shield-check")
                .put("desc", "Scan the project for keys and tokens that leaked into files"));
        catalog.put(new JSONObject().put("id", "xray").put("name", "Project X-ray").put("icon", "scan-search")
                .put("desc", "Languages, biggest files and TODOs at a glance"));
        catalog.put(new JSONObject().put("id", "vault").put("name", "Encrypted Backup").put("icon", "lock")
                .put("desc", "Every chat and setting in one passphrase-locked file"));
        return new JSONObject().put("show", true).put("items", catalog);
    }

    private JSONArray snapshotList(String project) throws Exception {
        File dir = new File(TitanStore.snapshots(), safeProjectDir(project));
        JSONArray out = new JSONArray();
        File[] files = dir.listFiles();
        if (files == null) return out;
        java.util.Arrays.sort(files, Comparator.comparing(File::getName).reversed());
        for (File f : files) {
            if (!f.getName().endsWith(".zip")) continue;
            int count = 0;
            try { ZipFile z = new ZipFile(f); count = z.size(); z.close(); } catch (Exception ignored) { }
            out.put(new JSONObject().put("id", f.getName().replace(".zip", ""))
                    .put("size", f.length()).put("at", f.lastModified() / 1000.0).put("files", count));
        }
        return out;
    }

    private JSONObject snapshotCreate(String project) throws Exception {
        File base = TitanStore.workspace(project);
        File dir = new File(TitanStore.snapshots(), safeProjectDir(project));
        if (!dir.exists()) dir.mkdirs();
        String id = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new java.util.Date());
        File target = new File(dir, id + ".zip");
        int suffix = 1;
        while (target.exists()) target = new File(dir, id + "-" + (suffix++) + ".zip");
        ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(target));
        addZip(base, base, zip, new long[]{0});
        zip.close();
        File[] old = dir.listFiles();
        if (old != null && old.length > 20) {
            java.util.Arrays.sort(old, Comparator.comparingLong(File::lastModified));
            for (int i = 0; i < old.length - 20; i++) old[i].delete();
        }
        return new JSONObject().put("id", target.getName().replace(".zip", ""));
    }

    private void addZip(File base, File f, ZipOutputStream zip, long[] total) throws Exception {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) {
                if (k.getName().equals(".git") || k.getName().equals("node_modules")
                        || k.getName().equals("__pycache__") || k.getName().startsWith(".darkps")) continue;
                addZip(base, k, zip, total);
            }
            return;
        }
        if (f.length() > 25_000_000) return;
        total[0] += f.length();
        if (total[0] > 400_000_000) throw new IOException("Workspace is too large for a snapshot (400 MB limit)");
        String rel = base.toURI().relativize(f.toURI()).getPath();
        zip.putNextEntry(new ZipEntry(rel));
        FileInputStream in = new FileInputStream(f);
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) zip.write(buf, 0, n);
        in.close();
        zip.closeEntry();
    }

    private JSONObject snapshotRestore(String project, String id) throws Exception {
        if (id == null || !id.matches("^[0-9]{8}-[0-9]{6}(?:-[0-9]{1,3})?$")) throw new ApiError("Bad snapshot id", 400);
        File zfile = new File(new File(TitanStore.snapshots(), safeProjectDir(project)), id + ".zip");
        if (!zfile.isFile()) throw new ApiError("Snapshot not found", 404);
        snapshotCreate(project);
        File base = TitanStore.workspace(project);
        File canonicalBase = base.getCanonicalFile();
        ZipFile zip = new ZipFile(zfile);
        int count = 0;
        java.util.Set<String> restoredPaths = new java.util.HashSet<>();
        java.util.Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            if (e.isDirectory()) continue;
            File target = new File(base, e.getName()).getCanonicalFile();
            String bp = canonicalBase.getAbsolutePath(), tp = target.getAbsolutePath();
            if (!(tp.equals(bp) || tp.startsWith(bp + File.separator))) continue;
            File parent = target.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            InputStream in = zip.getInputStream(e);
            FileOutputStream out = new FileOutputStream(target);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close(); out.close(); count++;
            restoredPaths.add(target.getAbsolutePath());
        }
        zip.close();
        removePostSnapshotFiles(canonicalBase, restoredPaths);
        return new JSONObject().put("ok", true).put("restored", count);
    }

    /** Remove files that were added after the snapshot, matching restore=rollback. */
    private static void removePostSnapshotFiles(File base, java.util.Set<String> restored) {
        java.util.ArrayDeque<File> stack = new java.util.ArrayDeque<>();
        stack.push(base);
        while (!stack.isEmpty()) {
            File dir = stack.pop();
            File[] kids = dir.listFiles();
            if (kids == null) continue;
            for (File f : kids) {
                if (f.isDirectory()) {
                    if (f.getName().equals(".git") || f.getName().equals("node_modules")
                            || f.getName().equals("__pycache__") || f.getName().startsWith(".darkps")) {
                        continue;
                    }
                    stack.push(f);
                    continue;
                }
                // Files skipped by the snapshot writer (too large) are not
                // treated as post-snapshot additions.
                if (f.length() > 25_000_000) continue;
                try {
                    if (!restored.contains(f.getCanonicalFile().getAbsolutePath())) f.delete();
                } catch (Exception ignored) { }
            }
        }
    }

    private static String safeProjectDir(String project) {
        try {
            String p = TitanStore.cleanProject(project, false);
            return p.isEmpty() ? "_shared" : p;
        } catch (Exception e) {
            return "_shared";
        }
    }

    private JSONObject sweep(String project) throws Exception {
        File base = TitanStore.workspace(project);
        JSONArray findings = new JSONArray();
        int[] scanned = {0};
        sweepFiles(base, base, findings, scanned);
        return new JSONObject().put("scanned", scanned[0]).put("findings", findings).put("truncated", findings.length() >= 300);
    }

    private void sweepFiles(File base, File f, JSONArray findings, int[] scanned) throws Exception {
        if (findings.length() >= 300) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) {
                if (k.getName().equals(".git") || k.getName().equals("node_modules") || k.getName().equals("__pycache__")) continue;
                sweepFiles(base, k, findings, scanned);
            }
            return;
        }
        String rel = base.toURI().relativize(f.toURI()).getPath();
        String low = f.getName().toLowerCase(Locale.US);
        if (low.equals(".env") || low.startsWith(".env.") || low.endsWith(".pem") || low.endsWith(".key")
                || low.equals("id_rsa") || low.equals("id_ed25519") || low.contains("credentials")) {
            findings.put(new JSONObject().put("file", rel).put("line", 0)
                    .put("kind", "sensitive file name").put("preview", ""));
        }
        if (f.length() > 1_500_000) return;
        String text;
        try { text = OmegaSupport.read(f); } catch (Exception e) { return; }
        scanned[0]++;
        try {
            String result = OmegaSecurity.secretScan(c, new JSONObject().put("source", text).put("path", rel));
            JSONArray hits = new JSONObject(result).optJSONArray("findings");
            if (hits != null) for (int i = 0; i < hits.length() && findings.length() < 300; i++) {
                JSONObject h = hits.getJSONObject(i);
                findings.put(new JSONObject().put("file", rel).put("line", h.optInt("line", 0))
                        .put("kind", h.optString("rule", "Key / token"))
                        .put("preview", h.optString("evidence", "…")));
            }
        } catch (Exception ignored) { }
    }

    private JSONObject xray(String project) throws Exception {
        File base = TitanStore.workspace(project);
        Map<String, JSONObject> langs = new LinkedHashMap<>();
        List<JSONObject> big = new ArrayList<>();
        long[] files = {0}, bytes = {0}, lines = {0}, todos = {0};
        xrayFiles(base, base, langs, big, files, bytes, lines, todos);
        Collections.sort(big, (a, b) -> Long.compare(b.optLong("size"), a.optLong("size")));
        List<JSONObject> langRows = new ArrayList<>(langs.values());
        Collections.sort(langRows, (a, b) -> {
            int l = Long.compare(b.optLong("lines"), a.optLong("lines"));
            return l != 0 ? l : Long.compare(b.optLong("bytes"), a.optLong("bytes"));
        });
        JSONArray langsOut = new JSONArray();
        for (int i = 0; i < Math.min(8, langRows.size()); i++) langsOut.put(langRows.get(i));
        JSONArray bigOut = new JSONArray();
        for (int i = 0; i < Math.min(5, big.size()); i++) bigOut.put(big.get(i));
        return new JSONObject().put("files", files[0]).put("bytes", bytes[0])
                .put("lines", lines[0]).put("todos", todos[0]).put("langs", langsOut).put("biggest", bigOut);
    }

    private void xrayFiles(File base, File f, Map<String, JSONObject> langs, List<JSONObject> big,
                            long[] files, long[] bytes, long[] lines, long[] todos) throws Exception {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) {
                if (k.getName().equals(".git") || k.getName().equals("node_modules") || k.getName().equals("__pycache__")) continue;
                xrayFiles(base, k, langs, big, files, bytes, lines, todos);
            }
            return;
        }
        files[0]++; bytes[0] += f.length();
        String rel = base.toURI().relativize(f.toURI()).getPath();
        big.add(new JSONObject().put("path", rel).put("size", f.length()));
        String ext = extension(f.getName());
        if (ext.isEmpty()) ext = "(none)";
        JSONObject row = langs.get(ext);
        if (row == null) {
            row = new JSONObject().put("ext", ext).put("files", 0).put("lines", 0).put("bytes", 0);
            langs.put(ext, row);
        }
        row.put("files", row.optInt("files") + 1).put("bytes", row.optLong("bytes") + f.length());
        if (f.length() < 1_500_000) {
            String text;
            try { text = OmegaSupport.read(f); } catch (Exception e) { return; }
            int n = text.split("\\r?\\n", -1).length;
            row.put("lines", row.optLong("lines") + n);
            lines[0] += n;
            java.util.regex.Matcher m = Pattern.compile("\\b(?:TODO|FIXME|HACK|XXX)\\b").matcher(text);
            while (m.find()) todos[0]++;
        }
    }

    private JSONObject backup(String passphrase) throws Exception {
        if (passphrase == null || passphrase.length() < 8) {
            throw new ApiError("Use a passphrase of at least 8 characters", 400);
        }
        JSONObject db = TitanStore.db();
        JSONObject data = new JSONObject()
                .put("v", 2)
                .put("format", "PTB2")
                .put("at", TitanStore.now())
                .put("chats", TitanStore.obj(db, "chats"))
                .put("projects", TitanStore.arr(db, "projects"))
                .put("skills", TitanStore.arr(db, "custom_skills"))
                .put("tools", TitanStore.arr(db, "custom_tools"))
                .put("models", TitanStore.arr(db, "models"))
                .put("providers", TitanStore.obj(db, "providers"))
                .put("mcp", TitanStore.obj(db, "mcp"))
                .put("default_model", db.optString("default_model", ""));
        byte[] sealed = TitanStore.sealPtb2Backup(data.toString().getBytes(StandardCharsets.UTF_8), passphrase);
        String name = "titan-backup-"
                + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new java.util.Date())
                + ".ptbk";
        return new JSONObject()
                .put("name", name)
                .put("format", "PTB2")
                .put("data", Base64.encodeToString(sealed, Base64.NO_WRAP))
                .put("bytes", sealed.length)
                .put("chats", TitanStore.obj(db, "chats").length());
    }

    private JSONObject restoreBackup(String dataB64, String passphrase) throws Exception {
        if (dataB64 == null || dataB64.trim().isEmpty()) throw new ApiError("Backup file data is required", 400);
        if (passphrase == null || passphrase.length() < 8) throw new ApiError("Passphrase is required (8+ chars)", 400);
        byte[] blob = Base64.decode(dataB64.trim(), Base64.DEFAULT);
        byte[] plain;
        try {
            plain = TitanStore.openPtb2Backup(blob, passphrase);
        } catch (Exception e) {
            throw new ApiError("Could not decrypt backup: wrong passphrase or invalid PTB2 file", 400);
        }
        JSONObject restored = new JSONObject(new String(plain, StandardCharsets.UTF_8));
        JSONObject db = TitanStore.db();
        int chatCount = 0;
        JSONObject rChats = restored.optJSONObject("chats");
        if (rChats != null) {
            JSONObject dst = TitanStore.obj(db, "chats");
            for (java.util.Iterator<String> it = rChats.keys(); it.hasNext(); ) {
                String k = it.next();
                dst.put(k, rChats.opt(k));
                chatCount++;
            }
        }
        JSONArray rProjects = restored.optJSONArray("projects");
        if (rProjects != null) {
            for (int i = 0; i < rProjects.length(); i++) {
                JSONObject p = rProjects.optJSONObject(i);
                if (p != null && !p.optString("name").isEmpty()) addProject(p.optString("name"));
            }
        }
        if (restored.optJSONArray("skills") != null) db.put("custom_skills", restored.optJSONArray("skills"));
        if (restored.optJSONArray("tools") != null) db.put("custom_tools", restored.optJSONArray("tools"));
        TitanStore.save();
        return new JSONObject().put("ok", true).put("chats_restored", chatCount);
    }

    // ---------------- Agent run ----------------

    private final class TitanRun {
        final String chatId;
        final String text;
        final JSONArray attachments;
        final List<JSONObject> events = new ArrayList<>();
        final List<String> inbox = Collections.synchronizedList(new ArrayList<>());
        volatile boolean done = false;
        volatile boolean stop = false;
        volatile Api.CancelScope cancelScope;
        volatile String status = "working";
        volatile String pendingApproval = "";
        volatile String pendingAsk = "";
        volatile String askReply = "";
        volatile boolean approval = false;
        volatile boolean approvalAlways = false;

        TitanRun(String chatId, String text, JSONArray attachments) {
            this.chatId = chatId;
            this.text = text;
            this.attachments = attachments == null ? new JSONArray() : attachments;
        }

        void start() {
            new Thread(this::execute, "titan-run-" + chatId).start();
        }

        synchronized void emit(String kind, JSONObject data) {
            JSONObject ev = data == null ? new JSONObject() : data;
            try {
                ev.put("i", events.size()).put("k", kind);
                events.add(ev);
                notifyAll();
            } catch (Exception ignored) { }
        }

        void emitStatus(String text) {
            try { emit("status", new JSONObject().put("d", text)); } catch (Exception ignored) { }
        }

        boolean answer(JSONObject body) {
            String id = body.optString("id");
            if (!pendingAsk.isEmpty() && (id.isEmpty() || id.equals(pendingAsk))) {
                askReply = body.optString("answer", body.optString("text", body.optString("a", "")));
                pendingAsk = "";
                synchronized (this) { notifyAll(); }
                return true;
            }
            if (!pendingApproval.isEmpty() && (id.isEmpty() || id.equals(pendingApproval))) {
                approval = body.optBoolean("ok", false);
                approvalAlways = body.optBoolean("always", false);
                pendingApproval = "";
                synchronized (this) { notifyAll(); }
                return true;
            }
            return false;
        }

        boolean awaitApproval(String title, String detail) {
            if (approvalAlways) return true;
            String id = "a" + System.nanoTime();
            pendingApproval = id;
            approval = false;
            try {
                emit("approve", new JSONObject().put("id", id).put("title", title).put("detail", detail));
            } catch (Exception ignored) { }
            status = "waiting";
            synchronized (this) {
                while (!pendingApproval.isEmpty() && !stop) {
                    try { wait(30000); } catch (InterruptedException ignored) { }
                }
            }
            status = "working";
            try { emit("approved", new JSONObject().put("id", id).put("ok", approval)); } catch (Exception ignored) { }
            return approval;
        }

        String awaitAsk(String question) {
            String id = "q" + System.nanoTime();
            pendingAsk = id;
            askReply = "";
            try {
                emit("ask", new JSONObject().put("id", id).put("q", question));
            } catch (Exception ignored) { }
            status = "waiting";
            synchronized (this) {
                while (!pendingAsk.isEmpty() && !stop) {
                    try { wait(30000); } catch (InterruptedException ignored) { }
                }
            }
            status = "working";
            String reply = askReply == null ? "" : askReply;
            try { emit("asked", new JSONObject().put("id", id).put("a", reply)); } catch (Exception ignored) { }
            return reply;
        }

        void stop() {
            stop = true;
            Api.CancelScope scope = cancelScope;
            if (scope != null) scope.cancel();
            synchronized (this) { notifyAll(); }
        }

        void execute() {
            JSONArray blocks = new JSONArray();
            Api.CancelScope scope = Api.openCancelScope();
            cancelScope = scope;
            try {
                emitStatus("HEROES is thinking…");
                JSONObject chat = getChat(chatId);
                String project = chat.optString("project", "");
                String model = chat.optString("model");
                if (model.isEmpty()) model = TitanStore.db().optString("default_model");
                boolean localMode = "local".equalsIgnoreCase(chat.optString("mode"));
                Provider provider = localMode ? localProvider(model) : providerForModel(model);
                if (provider == null) throw new Exception("No model is configured. Add one in Settings → Models & APIs.");
                String system = systemPrompt(chat);
                String prompt = conversationPrompt(chat);
                JSONArray visionParts = visionParts(prompt, chat, attachments);
                int toolsRun = 0;
                int stuck = 0;
                boolean nudgedPromise = false;

                for (int step = 0; step < 16; step++) {
                    if (stop) throw new Exception("GENERATION_STOPPED");
                    while (!inbox.isEmpty()) {
                        String steer = inbox.remove(0);
                        prompt += "\n\nUser steering: " + steer;
                        try { emit("steer", new JSONObject().put("d", steer)); } catch (Exception ignored) { }
                    }

                    final boolean[] streamedText = {false};
                    final boolean[] holdForControl = {false};
                    final StringBuilder thinkBuf = new StringBuilder();
                    final StringBuilder leadBuf = new StringBuilder();

                    String answer;
                    if (visionParts != null) {
                        answer = chatModel(provider, system, prompt, visionParts);
                        visionParts = null;
                    } else {
                        answer = Api.chatDeltas(provider, system, prompt, new Api.DeltaListener() {
                        @Override
                        public void onReasoningDelta(String delta) {
                            if (delta == null || delta.isEmpty() || stop) return;
                            thinkBuf.append(delta);
                            try { emit("think", new JSONObject().put("d", delta)); } catch (Exception ignored) { }
                        }

                        @Override
                        public void onTextDelta(String delta) {
                            if (delta == null || delta.isEmpty() || stop) return;
                            if (holdForControl[0]) return;
                            if (!streamedText[0]) {
                                leadBuf.append(delta);
                                String trim = leadBuf.toString().trim();
                                if (trim.startsWith("TOOL:") || trim.startsWith("ASK:")
                                        || trim.startsWith("```tool") || trim.startsWith("{\"tool\"")) {
                                    holdForControl[0] = true;
                                    return;
                                }
                                if (trim.length() < 12 && ("TOOL:".startsWith(trim) || "ASK:".startsWith(trim)
                                        || "```tool".startsWith(trim) || "FINAL:".startsWith(trim))) {
                                    return;
                                }
                                String initial = leadBuf.toString();
                                if (trim.startsWith("FINAL:")) {
                                    int idx = initial.indexOf("FINAL:");
                                    initial = initial.substring(idx + 6).replaceFirst("^\\s+", "");
                                }
                                streamedText[0] = true;
                                if (!initial.isEmpty()) {
                                    try { emit("text", new JSONObject().put("d", initial)); } catch (Exception ignored) { }
                                }
                                return;
                            }
                            try { emit("text", new JSONObject().put("d", delta)); } catch (Exception ignored) { }
                        }
                        });
                    }
                    if (stop) throw new Exception("GENERATION_STOPPED");
                    if (thinkBuf.length() > 0) {
                        blocks.put(new JSONObject().put("type", "think").put("text", cap(thinkBuf.toString(), 40000)));
                    }

                    // Check ASK: directive
                    String askQ = parseAsk(answer);
                    if (askQ != null) {
                        if (streamedText[0]) {
                            try { emit("demote", new JSONObject()); } catch (Exception ignored) { }
                        }
                        blocks.put(new JSONObject().put("type", "ask").put("q", askQ));
                        String userReply = awaitAsk(askQ);
                        if (stop) throw new Exception("GENERATION_STOPPED");
                        prompt += "\n\nAssistant asked user: " + askQ + "\nUser replied: " + userReply
                                + "\n\nContinue using the user's answer.";
                        continue;
                    }

                    // Check TOOL: / fenced ```tool / raw JSON tool directive
                    JSONObject call = toolCall(answer);
                    if (call == null) {
                        String cleanAnswer = stripFinalPrefix(answer);
                        // Upstream ab4916f plain-text promise nudge: if model promises to call a tool without doing so
                        if (toolsRun == 0 && !nudgedPromise && looksLikeUnfulfilledPromise(cleanAnswer)) {
                            nudgedPromise = true;
                            stuck++;
                            if (streamedText[0]) {
                                try { emit("demote", new JSONObject()); } catch (Exception ignored) { }
                            }
                            emitStatus("Executing planned step…");
                            prompt += "\n\nAssistant draft (did not invoke a tool): " + cap(cleanAnswer, 1200)
                                    + "\n\nSystem reminder: Do not only promise to inspect, search, or edit in plain text. "
                                    + "Emit a single TOOL: {\"tool\":\"...\",\"arguments\":{...}} call right now, "
                                    + "or give the complete final answer if no tool is needed.";
                            if (stuck < 8) continue;
                        }
                        if (!streamedText[0]) {
                            try { emit("text", new JSONObject().put("d", cleanAnswer)); } catch (Exception ignored) { }
                        }
                        try { emit("close", new JSONObject()); } catch (Exception ignored) { }
                        blocks.put(new JSONObject().put("type", "text").put("text", cleanAnswer));
                        finishMessage(chat, model, cleanAnswer, blocks, true, "");
                        emitEnd(true, "");
                        return;
                    }

                    if (streamedText[0]) {
                        try { emit("demote", new JSONObject()); } catch (Exception ignored) { }
                    }
                    String tool = call.optString("tool");
                    String canon = TitanTools.canonicalName(tool);
                    JSONObject args = call.optJSONObject("args");
                    if (args == null) args = new JSONObject();
                    String toolId = "t" + (step + 1);
                    String detail = args.toString();
                    String kind = toolKind(canon);
                    try {
                        emit("tool", new JSONObject()
                                .put("id", toolId).put("kind", kind)
                                .put("label", tool).put("arg", detail)
                                .put("title", tool).put("group", kind)
                                .put("preview", detail.substring(0, Math.min(500, detail.length()))));
                    } catch (Exception ignored) { }
                    JSONObject block = new JSONObject().put("type", "tool").put("id", toolId)
                            .put("kind", kind).put("label", tool).put("arg", detail)
                            .put("status", "run");
                    blocks.put(block);

                    boolean needsApproval = !TitanTools.isReadOnly(canon)
                            && !chat.optBoolean("auto_approve", false) && !approvalAlways;
                    if (needsApproval) {
                        if (!awaitApproval("Run " + tool + "?", detail)) {
                            block.put("status", "err").put("summary", "Denied by user");
                            try {
                                emit("toolend", new JSONObject().put("id", toolId).put("ok", false)
                                        .put("summary", "Denied by user").put("secs", 0)
                                        .put("result", "Tool call denied."));
                            } catch (Exception ignored) { }
                            stuck++;
                            if (stuck >= 8) break;
                            prompt += "\n\nTool request (" + tool + ") was denied by user. "
                                    + "Explain or continue without running it.";
                            continue;
                        }
                    }

                    long t0 = System.currentTimeMillis();
                    TitanTools.ToolResult tr;
                    boolean ok = true;
                    try {
                        tr = executeTool(project, tool, args);
                        toolsRun++;
                        stuck = 0;
                    } catch (Exception e) {
                        ok = false;
                        stuck++;
                        tr = new TitanTools.ToolResult(e.getMessage() == null ? e.toString() : e.getMessage());
                    }
                    double secs = Math.round((System.currentTimeMillis() - t0) / 100.0) / 10.0;
                    String result = tr.text;
                    String summary = result.length() > 140 ? result.substring(0, 140) + "…" : result;
                    summary = summary.replace('\n', ' ').trim();
                    if (summary.isEmpty()) summary = ok ? "Done" : "Failed";
                    block.put("status", ok ? "ok" : "err")
                            .put("summary", summary)
                            .put("secs", secs)
                            .put("out", cap(result, 60000));
                    if (tr.sources.length() > 0) block.put("sources", tr.sources);
                    try {
                        emit("out", new JSONObject().put("id", toolId).put("d", cap(result, 12000)));
                        JSONObject endEv = new JSONObject()
                                .put("id", toolId).put("ok", ok)
                                .put("summary", summary).put("secs", secs)
                                .put("result", cap(result, 30000));
                        if (tr.sources.length() > 0) endEv.put("sources", tr.sources);
                        emit("toolend", endEv);
                        for (String[] tf : tr.touchedFiles) {
                            emit("file", new JSONObject().put("path", tf[0]).put("action", tf[1]));
                        }
                    } catch (Exception ignored) { }

                    if (stuck >= 8) break;
                    prompt += "\n\nAssistant executed tool: " + tool + " " + detail
                            + "\nTool result (" + (ok ? "ok" : "error") + "):\n" + cap(result, 24000)
                            + "\n\nContinue with the next tool call if needed, or provide the final answer.";
                }
                throw new Exception("Tool step limit reached (16 steps)");
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                boolean stopped = stop || msg.contains("GENERATION_STOPPED");
                try {
                    if (stopped) emit("status", new JSONObject().put("d", "Stopped"));
                    else emit("error", new JSONObject().put("d", msg));
                    JSONObject ch = getChat(chatId);
                    finishMessage(ch, ch.optString("model"), "",
                            blocks, false, stopped ? "stopped" : msg);
                    emitEnd(!stopped, stopped ? "" : msg);
                } catch (Exception ignored) { }
            } finally {
                cancelScope = null;
                Api.closeCancelScope(scope);
            }
        }

        void finishMessage(JSONObject chat, String model, String answer, JSONArray blocks,
                           boolean ok, String error) {
            try {
                JSONArray messages = chat.optJSONArray("messages");
                JSONObject msg = new JSONObject().put("id", TitanStore.id().substring(0, 10))
                        .put("ts", TitanStore.now()).put("role", "assistant").put("text", answer)
                        .put("blocks", blocks);
                if (!ok && !error.isEmpty()) msg.put("error", error);
                messages.put(msg);
                chat.put("updated", TitanStore.now()).put("model", model);
                TitanStore.save();
            } catch (Exception ignored) { }
        }

        void emitEnd(boolean ok, String error) {
            try {
                emit("end", new JSONObject().put("ok", ok).put("status", stop ? "stopped" : "done")
                        .put("error", error == null ? "" : error).put("leftover", new JSONArray()));
            } catch (Exception ignored) { }
            done = true;
            status = stop ? "stopped" : "done";
            synchronized (this) { notifyAll(); }
        }

        private TitanTools.ToolResult executeTool(String project, String tool, JSONObject args) throws Exception {
            return invokeTool(project, tool, args);
        }

        private String systemPrompt(JSONObject chat) {
            StringBuilder sb = new StringBuilder();
            sb.append("You are HEROES, an autonomous software engineering and research agent inside HEROESGPT on Android. ")
                    .append("You are calm, direct, thorough, and exact. You have a real app-private project workspace ")
                    .append("(project: '").append(chat.optString("project", "default")).append("') ")
                    .append("and native Android tools. Never claim a file edit, command, or search succeeded unless a tool result proves it. ")
                    .append("Answer in the user's language (Arabic, English, etc.).\n\n");
            sb.append("Tool protocol — to call a tool, respond ONLY with ONE line:\n")
                    .append("TOOL: {\"tool\":\"read\",\"arguments\":{\"path\":\"index.html\"}}\n")
                    .append("(or a fenced ```tool JSON block). To ask the user a clarifying question, respond ONLY with:\n")
                    .append("ASK: <your question>\n")
                    .append("When finished, answer normally (optionally prefixed with FINAL:).\n\n")
                    .append("Core HEROES native tools:\n");
            for (String[] row : TitanTools.BUILTIN_CATALOG) {
                sb.append("- ").append(row[0]).append(": ").append(row[1]).append('\n');
            }
            sb.append("- xray / sweep / snapshot_create / snapshot_list: Project X-ray, Secret Sweep & Time Machine snapshots.\n");
            JSONObject mcpServers = TitanStore.obj(TitanStore.obj(TitanStore.db(), "mcp"), "servers");
            if (mcpServers.length() > 0) {
                sb.append("- mcp.<server>.<tool>: Call configured HTTP/SSE MCP server tools.\n");
            }
            sb.append("\nOMEGA native tools:\n");
            JSONArray catalog = OmegaTools.catalogJson();
            for (int i = 0; i < catalog.length(); i++) {
                JSONObject t = catalog.optJSONObject(i);
                if (t == null) continue;
                sb.append(t.optString("id")).append(": ").append(t.optString("description")).append('\n');
            }
            JSONArray skills = chat.optJSONArray("skills");
            if (skills != null) for (int i = 0; i < skills.length() && i < 8; i++) {
                try {
                    JSONObject s = getSkill(skills.optString(i));
                    sb.append("\n# Skill: ").append(skills.optString(i)).append('\n')
                            .append(cap(s.optString("content"), 14000)).append('\n');
                } catch (Exception ignored) { }
            }
            return sb.toString();
        }

        private String conversationPrompt(JSONObject chat) throws Exception {
            StringBuilder sb = new StringBuilder();
            JSONArray messages = chat.optJSONArray("messages");
            int[] attachmentBudget = {400000};
            int start = Math.max(0, messages.length() - 22);
            for (int i = start; i < messages.length(); i++) {
                JSONObject m = messages.optJSONObject(i);
                if (m == null) continue;
                String role = m.optString("role");
                String body = m.optString("text");
                JSONArray atts = m.optJSONArray("attachments");
                StringBuilder message = new StringBuilder(body);
                if (atts != null && atts.length() > 0) {
                    appendAttachments(message, chat, atts, attachmentBudget);
                }
                body = message.toString();
                if (body.trim().isEmpty()) continue;
                sb.append(role.equals("assistant") ? "Assistant: " : "User: ").append(body).append("\n\n");
            }
            return sb.toString();
        }

        private void appendAttachments(StringBuilder out, JSONObject chat,
                                       JSONArray attachments, int[] budget) {
            for (int i = 0; i < attachments.length(); i++) {
                JSONObject a = attachments.optJSONObject(i);
                if (a == null) continue;
                String name = a.optString("name", a.optString("path", "attachment"));
                String path = a.optString("path", "");
                String ext = extension(name);
                if (isImage(ext)) {
                    out.append("\n[Attached image: ").append(name)
                            .append(" (").append(ext.replace(".", "").toUpperCase(Locale.US))
                            .append("). It is included in the model request when the provider supports vision.]\n");
                    continue;
                }
                String text = null;
                File file = findAttachment(chat, path);
                if (file != null && file.isFile()) {
                    if (file.length() > 32L * 1024 * 1024) {
                        out.append("\n[Attached file ").append(name)
                                .append(" is too large to inline; use titan.workspace tools to inspect it.]\n");
                        continue;
                    }
                    text = readAttachmentText(file, budget[0]);
                }
                if (text == null && a.optBoolean("pasted")) {
                    text = a.optString("preview", "");
                }
                if (text == null || text.isEmpty()) {
                    out.append("\n[Attached file: ").append(name)
                            .append(" (binary or unsupported content; use workspace tools if needed).]\n");
                    continue;
                }
                if (text.length() > budget[0]) text = text.substring(0, Math.max(0, budget[0]));
                budget[0] -= text.length();
                out.append("\n--- Attachment: ").append(name).append(" ---\n");
                out.append(text);
                out.append("\n--- End attachment: ").append(name).append(" ---\n");
                if (budget[0] <= 0) {
                    out.append("\n[Further attachment content omitted to fit the context budget.]\n");
                    break;
                }
            }
        }

        private File findAttachment(JSONObject chat, String path) {
            if (path == null || path.trim().isEmpty()) return null;
            String project = chat == null ? "" : chat.optString("project", "");
            try {
                File f = TitanStore.safeFile(project, path);
                if (f.isFile()) return f;
            } catch (Exception ignored) { }
            try {
                File f = TitanStore.safeFile("", path);
                if (f.isFile()) return f;
            } catch (Exception ignored) { }
            File root = TitanStore.projects();
            File[] dirs = root.listFiles();
            if (dirs == null) return null;
            for (File dir : dirs) {
                if (!dir.isDirectory()) continue;
                try {
                    File f = TitanStore.safeFile(dir.getName(), path);
                    if (f.isFile()) return f;
                } catch (Exception ignored) { }
            }
            return null;
        }

        private String readAttachmentText(File file, int budget) {
            int limit = (int) Math.min(file.length(), Math.max(0, Math.min(budget, 120000)));
            if (limit <= 0) return "";
            try {
                byte[] data = new byte[limit];
                FileInputStream in = new FileInputStream(file);
                int off = 0, n;
                while (off < limit && (n = in.read(data, off, limit - off)) > 0) off += n;
                in.close();
                for (int i = 0; i < Math.min(off, 4096); i++) {
                    if (data[i] == 0) return null;
                }
                String text = new String(data, 0, off, StandardCharsets.UTF_8);
                if (off < file.length()) text += "\n… attachment truncated …";
                return text;
            } catch (Exception e) {
                return null;
            }
        }

        private JSONArray visionParts(String prompt, JSONObject chat, JSONArray attachments) {
            if (attachments == null || attachments.length() == 0) return null;
            JSONArray parts = new JSONArray();
            try {
                parts.put(new JSONObject().put("type", "text").put("text", prompt));
                int images = 0;
                for (int i = 0; i < attachments.length() && images < 2; i++) {
                    JSONObject a = attachments.optJSONObject(i);
                    if (a == null) continue;
                    String name = a.optString("name", a.optString("path", ""));
                    String ext = extension(name);
                    if (!(ext.equals(".png") || ext.equals(".jpg") || ext.equals(".jpeg")
                            || ext.equals(".webp") || ext.equals(".gif"))) continue;
                    File file = findAttachment(chat, a.optString("path", ""));
                    if (file == null || !file.isFile() || file.length() > 3L * 1024 * 1024) continue;
                    byte[] raw = new byte[(int) file.length()];
                    FileInputStream in = new FileInputStream(file);
                    int off = 0, n;
                    while (off < raw.length && (n = in.read(raw, off, raw.length - off)) > 0) off += n;
                    in.close();
                    String mime = ext.equals(".jpg") ? "image/jpeg" : "image/" + ext.substring(1);
                    String url = "data:" + mime + ";base64," + Base64.encodeToString(raw, Base64.NO_WRAP);
                    parts.put(new JSONObject().put("type", "image_url")
                            .put("image_url", new JSONObject().put("url", url)));
                    images++;
                }
                return images == 0 ? null : parts;
            } catch (Exception e) {
                return null;
            }
        }

        private String parseAsk(String answer) {
            if (answer == null) return null;
            String t = answer.trim();
            if (t.startsWith("ASK:")) {
                String q = t.substring(4).trim();
                return q.isEmpty() ? null : q;
            }
            return null;
        }

        private String stripFinalPrefix(String answer) {
            if (answer == null) return "";
            String t = answer.trim();
            if (t.startsWith("FINAL:")) return t.substring(6).trim();
            return answer;
        }

        private boolean looksLikeUnfulfilledPromise(String answer) {
            if (answer == null) return false;
            String t = answer.trim();
            if (t.length() < 15 || t.length() > 420 || t.contains("```")) return false;
            String low = t.toLowerCase(Locale.US);
            return low.matches("(?s).*(let me (check|inspect|search|read|create|write|run|look)|i will (now |first )?(check|inspect|search|read|create|write|run)|i'll (check|inspect|search|read|create|write|run)|سأقوم بـ?(البحث|فحص|قراءة|إنشاء|كتابة|تشغيل)|دعني أ(فحص|بحث|قرأ|نشئ|كتب)).*")
                    && (t.endsWith("...") || t.endsWith("…") || t.endsWith(":"));
        }

        private JSONObject toolCall(String answer) {
            if (answer == null) return null;
            try {
                String trimmed = answer.trim();
                String raw = null;
                // 1. Titan native TOOL: {...}
                Matcher tm = Pattern.compile("(?m)^\\s*TOOL:\\s*(\\{.+)$", Pattern.DOTALL).matcher(trimmed);
                if (tm.find()) {
                    raw = extractBalancedJsonObject(tm.group(1));
                }
                // 2. Fenced ```tool / ```json block
                if (raw == null) {
                    Matcher m = Pattern.compile("```(?:tool|json)?\\s*(\\{.*?\\})\\s*```", Pattern.DOTALL).matcher(answer);
                    if (m.find()) raw = m.group(1);
                }
                // 3. Whole reply is a single JSON object
                if (raw == null && trimmed.startsWith("{") && trimmed.endsWith("}")) {
                    raw = trimmed;
                }
                if (raw == null) return null;
                JSONObject o = new JSONObject(raw);
                String tool = o.optString("tool", o.optString("name", "")).trim();
                if (tool.isEmpty()) return null;
                if (!(o.has("args") || o.has("arguments") || o.has("params"))) return null;
                JSONObject args = o.optJSONObject("args");
                if (args == null) args = o.optJSONObject("arguments");
                if (args == null) args = o.optJSONObject("params");
                return new JSONObject().put("tool", tool).put("args", args == null ? new JSONObject() : args);
            } catch (Exception e) {
                return null;
            }
        }

        private String extractBalancedJsonObject(String s) {
            if (s == null || !s.startsWith("{")) return null;
            int depth = 0;
            boolean inStr = false, esc = false;
            for (int i = 0; i < s.length(); i++) {
                char ch = s.charAt(i);
                if (esc) { esc = false; continue; }
                if (ch == '\\' && inStr) { esc = true; continue; }
                if (ch == '"') { inStr = !inStr; continue; }
                if (inStr) continue;
                if (ch == '{') depth++;
                else if (ch == '}') {
                    depth--;
                    if (depth == 0) return s.substring(0, i + 1);
                }
            }
            return null;
        }

        private static String toolKind(String tool) {
            if (tool.contains("search") || tool.contains("explore") || tool.equals("grep")
                    || tool.equals("web_fetch") || tool.startsWith("github") || tool.startsWith("huggingface")) {
                return "search";
            }
            if (tool.equals("read") || tool.equals("write") || tool.equals("replace")
                    || tool.equals("list") || tool.equals("delete") || tool.equals("move")
                    || tool.contains("file") || tool.contains("source") || tool.equals("upload_catbox")) {
                return "file";
            }
            if (tool.contains("memory") || tool.contains("echo")) return "memory";
            if (tool.startsWith("mcp.")) return "mcp";
            if (tool.contains("skill")) return "skill";
            if (tool.equals("shell") || tool.equals("sandbox") || tool.contains("shell")) return "shell";
            return "run";
        }

        private static String cap(String s, int max) {
            return s == null ? "" : s.length() <= max ? s : s.substring(0, max) + "\n…truncated…";
        }
    }
}