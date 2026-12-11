package com.heroes.gpt;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * v30 — a small client for external MCP servers over HTTP (JSON-RPC 2.0, "streamable HTTP":
 * the answer is either a JSON body or a short event stream). It lets the agent list and call the
 * tools of a server the user added. Every request has a time limit. Pure Java, covered by JVM
 * tests against a local server.
 *
 * The idea of an agent-side MCP client comes from the MIT-licensed arena-agent project.
 */
public final class McpClient {

    public static final String PROTOCOL = "2025-03-26";
    public static final int MAX_SERVERS = 12;

    /** One tool a server offers. */
    public static final class Tool {
        public String name = "";
        public String description = "";
        /** Input schema as JSON text. */
        public String schema = "{}";
    }

    public static final class McpException extends Exception {
        public McpException(String message) { super(message); }
    }

    private final String url;
    private final String bearer;
    private final int timeoutMs;
    private String session = "";
    private int nextId = 1;
    private boolean ready;

    /**
     * @param bearer    credential for the server, or "" for none
     * @param timeoutMs limit for each request
     */
    public McpClient(String url, String bearer, int timeoutMs) {
        this.url = url;
        this.bearer = bearer == null ? "" : bearer;
        this.timeoutMs = Math.max(2000, Math.min(120000, timeoutMs));
    }

    /**
     * A server address is accepted when it is https, or http on this device only.
     *
     * @return null when acceptable, otherwise the reason
     */
    public static String checkUrl(String url) {
        String u = url == null ? "" : url.trim();
        String l = u.toLowerCase(Locale.ROOT);
        if (u.length() > 400 || u.indexOf(' ') >= 0 || u.indexOf('\n') >= 0) return "address is malformed";
        if (u.indexOf('@') >= 0) return "address must not contain credentials";
        if (l.startsWith("https://") && l.length() > 11) return null;
        if (l.startsWith("http://127.0.0.1") || l.startsWith("http://localhost") || l.startsWith("http://[::1]")) {
            int from = l.indexOf("//") + 2;
            int end = l.indexOf('/', from);
            String host = end < 0 ? l.substring(from) : l.substring(from, end);
            if (host.matches("(127\\.0\\.0\\.1|localhost|\\[::1\\])(:\\d{1,5})?")) return null;
            return "plain http is allowed only for this device";
        }
        return "address must start with https:// (plain http only for 127.0.0.1)";
    }

    /** Opens the session; called automatically by the other methods. */
    public synchronized void initialize() throws IOException, McpException {
        if (ready) return;
        Map<String, Object> params = MiniJson.object(
                "protocolVersion", PROTOCOL,
                "capabilities", new LinkedHashMap<String, Object>(),
                "clientInfo", MiniJson.object("name", "heroesgpt", "version", "30.0.0"));
        rpc("initialize", params, true);
        try {
            post(MiniJson.write(MiniJson.object("jsonrpc", "2.0", "method", "notifications/initialized")));
        } catch (IOException ignored) {
            // The notification has no answer; a server that closes early is still usable.
        }
        ready = true;
    }

    public synchronized List<Tool> tools() throws IOException, McpException {
        initialize();
        List<Tool> out = new ArrayList<>();
        Map<String, Object> result = rpc("tools/list", new LinkedHashMap<String, Object>(), false);
        List<Object> list = MiniJson.arr(result, "tools");
        if (list == null) return out;
        for (Object item : list) {
            Map<String, Object> o = MiniJson.asObject(item);
            if (o == null) continue;
            Tool t = new Tool();
            t.name = MiniJson.str(o, "name");
            t.description = MiniJson.str(o, "description");
            Map<String, Object> schema = MiniJson.obj(o, "inputSchema");
            if (schema != null) t.schema = MiniJson.write(schema);
            if (!t.name.isEmpty()) out.add(t);
            if (out.size() >= 200) break;
        }
        return out;
    }

    /**
     * Calls a tool and returns its text output.
     *
     * @param argumentsJson JSON object text
     * @throws McpException when the server reports an error or the tool marks its result as an error
     */
    public synchronized String call(String tool, String argumentsJson) throws IOException, McpException {
        initialize();
        Map<String, Object> args = argumentsJson == null || argumentsJson.trim().isEmpty()
                ? new LinkedHashMap<String, Object>() : MiniJson.parseObject(argumentsJson);
        if (args == null) throw new McpException("arguments are not a JSON object");
        Map<String, Object> result = rpc("tools/call", MiniJson.object("name", tool, "arguments", args), false);
        StringBuilder sb = new StringBuilder();
        List<Object> content = MiniJson.arr(result, "content");
        if (content != null) {
            for (Object item : content) {
                Map<String, Object> o = MiniJson.asObject(item);
                if (o == null) continue;
                String type = MiniJson.str(o, "type");
                if ("text".equals(type)) sb.append(MiniJson.str(o, "text")).append('\n');
                else if (!type.isEmpty()) sb.append('[').append(type).append(" content]\n");
            }
        }
        if (sb.length() == 0 && result.get("structuredContent") != null) {
            sb.append(MiniJson.write(result.get("structuredContent")));
        }
        String text = sb.toString().trim();
        if (MiniJson.bool(result, "isError", false)) throw new McpException(text.isEmpty() ? "tool reported an error" : text);
        return text;
    }

    private Map<String, Object> rpc(String method, Map<String, Object> params, boolean first)
            throws IOException, McpException {
        int id = nextId++;
        String body = MiniJson.write(MiniJson.object("jsonrpc", "2.0", "id", id, "method", method, "params", params));
        HttpKit.Response r = post(body);
        if (first) {
            String s = r.header("Mcp-Session-Id");
            if (s != null && s.matches("[\\x21-\\x7e]{1,200}")) session = s;
        }
        if (!r.ok()) throw new McpException("server answered HTTP " + r.code);
        String text = r.body().trim();
        String type = r.header("Content-Type");
        if ((type != null && type.toLowerCase(Locale.ROOT).contains("text/event-stream")) || text.startsWith("event:")
                || text.startsWith("data:")) {
            text = lastEventData(text, id);
        }
        Map<String, Object> o = MiniJson.parseObject(text);
        if (o == null) throw new McpException("server answer is not JSON");
        Map<String, Object> err = MiniJson.obj(o, "error");
        if (err != null) throw new McpException(MiniJson.str(err, "message", "server error"));
        Map<String, Object> result = MiniJson.obj(o, "result");
        return result == null ? new LinkedHashMap<String, Object>() : result;
    }

    /** The JSON of the event that answers request {@code id} (the last data event when none matches). */
    static String lastEventData(String stream, int id) {
        String last = "";
        StringBuilder cur = new StringBuilder();
        // The limit -1 keeps the empty lines that end each event.
        String[] lines = (stream + "\n\n").split("\n", -1);
        for (String raw : lines) {
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (line.startsWith("data:")) {
                if (cur.length() > 0) cur.append('\n');
                cur.append(line.substring(5).trim());
            } else if (line.isEmpty() && cur.length() > 0) {
                String data = cur.toString();
                cur.setLength(0);
                last = data;
                Map<String, Object> o = MiniJson.parseObject(data);
                if (o != null && MiniJson.num(o, "id", -1) == id) return data;
            }
        }
        return last;
    }

    private HttpKit.Response post(String body) throws IOException {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Content-Type", "application/json");
        h.put("Accept", "application/json, text/event-stream");
        h.put("MCP-Protocol-Version", PROTOCOL);
        if (!bearer.isEmpty()) h.put("Authorization", "Bearer " + bearer);
        if (!session.isEmpty()) h.put("Mcp-Session-Id", session);
        return HttpKit.send("POST", url, h, body.getBytes(StandardCharsets.UTF_8), Math.min(timeoutMs, 15000), timeoutMs, false);
    }
}
