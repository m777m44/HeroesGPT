package com.heroes.gpt;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.ProtocolException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * v30 — one HTTP helper for the agent core: service API calls, deployments, MCP and image
 * downloads. Plain {@link HttpURLConnection}, no Android, so the JVM suite runs it against a
 * local server.
 * <ul>
 *   <li>Redirects are not followed unless asked, so an Authorization header is never carried
 *       to another host.</li>
 *   <li>Every call has a connect and a read timeout; the answer is capped in size.</li>
 * </ul>
 */
public final class HttpKit {

    private HttpKit() { }

    public static final int MAX_BODY = 16 * 1024 * 1024;

    /** v63: connect within 15 s; a silent read may last 25 s (the pack's OkHttp parity). */
    public static final int CONNECT_MS = 15_000;
    public static final int READ_MS = 25_000;

    public static final class Response {
        public int code;
        public byte[] bytes = new byte[0];
        public final Map<String, String> headers = new LinkedHashMap<>();

        public boolean ok() { return code >= 200 && code < 300; }

        public String body() { return new String(bytes, StandardCharsets.UTF_8); }

        public String header(String name) {
            String v = headers.get(name.toLowerCase(Locale.US));
            return v == null ? "" : v;
        }
    }

    /** One part of a multipart/form-data body. */
    public static final class Part {
        public final String name, fileName, contentType;
        public final byte[] bytes;

        public Part(String name, String fileName, String contentType, byte[] bytes) {
            this.name = name;
            this.fileName = fileName;
            this.contentType = contentType;
            this.bytes = bytes == null ? new byte[0] : bytes;
        }
    }

    public static Response send(String method, String url, Map<String, String> headers, byte[] body)
            throws IOException {
        return send(method, url, headers, body, CONNECT_MS, READ_MS, false);
    }

    /**
     * v63: every call now runs through {@link HttpRetry} — up to four tries with 1 s / 2 s / 4 s
     * pauses plus jitter when the request never reached the server, bounded by one wall-clock
     * budget so a dead host cannot pin the worker thread.
     */
    public static Response send(String method, String url, Map<String, String> headers, byte[] body,
                                int connectMs, int readMs, boolean followRedirects) throws IOException {
        final String m = method == null ? "GET" : method.toUpperCase(Locale.US);
        final Map<String, String> h = headers;
        final byte[] b = body;
        long budget = Math.max(HttpRetry.CALL_BUDGET_MS, (long) connectMs + readMs + 7_000L);
        return HttpRetry.run(m, budget,
                () -> sendOnce(m, url, h, b, connectMs, readMs, followRedirects));
    }

    private static Response sendOnce(String m, String url, Map<String, String> headers, byte[] body,
                                     int connectMs, int readMs, boolean followRedirects)
            throws IOException {
        String current = url;
        for (int hop = 0; hop < 5; hop++) {
            HttpURLConnection con = NetRoute.open(new URL(current));
            try {
                con.setConnectTimeout(connectMs);
                con.setReadTimeout(readMs);
                con.setInstanceFollowRedirects(false);
                con.setUseCaches(false);
                boolean override = false;
                try {
                    con.setRequestMethod(m);
                } catch (ProtocolException e) {
                    // The JDK refuses PATCH; Android accepts it. Most APIs honour the override.
                    con.setRequestMethod("POST");
                    override = true;
                }
                con.setRequestProperty("User-Agent", "HeroesGPT-Android");
                if (headers != null) {
                    for (Map.Entry<String, String> e : headers.entrySet()) {
                        if (e.getKey() == null || e.getValue() == null) continue;
                        con.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
                if (override) con.setRequestProperty("X-HTTP-Method-Override", m);
                boolean sends = body != null && !"GET".equals(m) && !"HEAD".equals(m);
                if (sends) {
                    con.setDoOutput(true);
                    con.setFixedLengthStreamingMode(body.length);
                    try (OutputStream out = con.getOutputStream()) {
                        out.write(body);
                    }
                }
                Response r = new Response();
                r.code = con.getResponseCode();
                for (Map.Entry<String, List<String>> e : con.getHeaderFields().entrySet()) {
                    if (e.getKey() == null || e.getValue() == null || e.getValue().isEmpty()) continue;
                    r.headers.put(e.getKey().toLowerCase(Locale.US), e.getValue().get(e.getValue().size() - 1));
                }
                if (followRedirects && r.code >= 300 && r.code < 400 && !r.header("location").isEmpty()
                        && ("GET".equals(m) || "HEAD".equals(m))) {
                    URL next = new URL(new URL(current), r.header("location"));
                    if (!"https".equals(next.getProtocol()) && !"http".equals(next.getProtocol())) return r;
                    // Credentials stay with the host they were meant for.
                    if (headers != null && !next.getHost().equalsIgnoreCase(new URL(current).getHost())) {
                        Map<String, String> safe = new LinkedHashMap<>(headers);
                        List<String> drop = new ArrayList<>();
                        for (String k : safe.keySet()) {
                            String low = k.toLowerCase(Locale.US);
                            if (low.equals("authorization") || low.contains("api-key") || low.contains("token")
                                    || low.equals("cookie")) drop.add(k);
                        }
                        for (String k : drop) safe.remove(k);
                        headers = safe;
                    }
                    current = next.toString();
                    continue;
                }
                InputStream in = r.code >= 400 ? con.getErrorStream() : con.getInputStream();
                if (in != null) {
                    try (InputStream stream = in) {
                        ByteArrayOutputStream buf = new ByteArrayOutputStream();
                        byte[] chunk = new byte[16384];
                        int n;
                        while ((n = stream.read(chunk)) > 0) {
                            if (buf.size() + n > MAX_BODY) throw new IOException("The answer is larger than 16 MB.");
                            buf.write(chunk, 0, n);
                        }
                        r.bytes = buf.toByteArray();
                    }
                }
                return r;
            } finally {
                con.disconnect();
            }
        }
        throw new IOException("Too many redirects.");
    }

    public static Response json(String method, String url, Map<String, String> headers, String jsonBody)
            throws IOException {
        Map<String, String> h = new LinkedHashMap<>();
        if (headers != null) h.putAll(headers);
        if (jsonBody != null && !h.containsKey("Content-Type")) h.put("Content-Type", "application/json; charset=utf-8");
        return send(method, url, h, jsonBody == null ? null : jsonBody.getBytes(StandardCharsets.UTF_8));
    }

    /** A boundary that cannot occur in ordinary text content. */
    public static String newBoundary() {
        return "----HeroesGPT" + Long.toHexString(System.nanoTime()) + Long.toHexString(Double.doubleToLongBits(Math.random()));
    }

    /** Body of a multipart/form-data request. */
    public static byte[] multipart(String boundary, List<Part> parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            for (Part p : parts) {
                StringBuilder head = new StringBuilder();
                head.append("--").append(boundary).append("\r\n");
                head.append("Content-Disposition: form-data; name=\"").append(escape(p.name)).append('"');
                if (p.fileName != null) head.append("; filename=\"").append(escape(p.fileName)).append('"');
                head.append("\r\n");
                if (p.contentType != null && !p.contentType.isEmpty()) {
                    head.append("Content-Type: ").append(p.contentType).append("\r\n");
                }
                head.append("\r\n");
                out.write(head.toString().getBytes(StandardCharsets.UTF_8));
                out.write(p.bytes);
                out.write("\r\n".getBytes(StandardCharsets.UTF_8));
            }
            out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toByteArray();
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "%22").replace("\r", "").replace("\n", "");
    }

    /** Short text of a failed answer for a message to the user: the API's own words when it sent any. */
    public static String errorText(Response r) {
        String body = r.body().trim();
        Map<String, Object> o = body.startsWith("{") ? MiniJson.parseObject(body) : null;
        if (o != null) {
            Object errors = o.get("errors");
            if (errors instanceof List && !((List<?>) errors).isEmpty()) {
                Object first = ((List<?>) errors).get(0);
                if (first instanceof Map) {
                    Object msg = ((Map<?, ?>) first).get("message");
                    if (msg != null) return "HTTP " + r.code + ": " + msg;
                }
                return "HTTP " + r.code + ": " + first;
            }
            for (String k : new String[]{"message", "error_description", "msg", "detail"}) {
                String v = MiniJson.str(o, k);
                if (!v.isEmpty()) return "HTTP " + r.code + ": " + v;
            }
            Object err = o.get("error");
            if (err instanceof String && !((String) err).isEmpty()) return "HTTP " + r.code + ": " + err;
            if (err instanceof Map) {
                Object msg = ((Map<?, ?>) err).get("message");
                if (msg != null) return "HTTP " + r.code + ": " + msg;
            }
        }
        if (body.length() > 240) body = body.substring(0, 240) + "…";
        return "HTTP " + r.code + (body.isEmpty() ? "" : ": " + body);
    }
}
