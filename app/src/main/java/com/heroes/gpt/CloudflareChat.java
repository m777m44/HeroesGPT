package com.heroes.gpt;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Titan's keyless Cloudflare Playground WebSocket transport.
 *
 * Ports api/Cloudflare.py to pure Java TLS WebSocket (RFC 6455) so Titan's
 * built-in Cloudflare models (glm-4.7-flash, glm-5.2, and @cf/* Workers AI
 * models) stream natively on Android without Python or API keys.
 */
final class CloudflareChat {
    private static final String HOST = "playground.ai.cloudflare.com";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final java.util.Set<SSLSocket> ACTIVE = java.util.Collections.newSetFromMap(
            new java.util.concurrent.ConcurrentHashMap<SSLSocket, Boolean>());
    static java.util.List<SSLSocket> activeSnapshot() {
        return new java.util.ArrayList<>(ACTIVE);
    }

    interface StreamListener {
        void onText(String delta);
        default void onThinking(String delta) { }
    }

    private CloudflareChat() { }

    static String resolveModelId(String model) {
        String m = model == null ? "" : model.trim();
        if (m.isEmpty()) return "@cf/zai-org/glm-4.7-flash";
        if (m.startsWith("@cf/") || m.startsWith("@hf/")) return m;
        return "@cf/zai-org/" + m;
    }

    static JSONObject buildStateMessage(String model, String system) throws Exception {
        JSONObject inner = new JSONObject()
                .put("model", resolveModelId(model))
                .put("temperature", 0.2)
                .put("stream", true)
                .put("system", system == null ? "" : system)
                .put("useExternalProvider", false)
                .put("externalProvider", "openai")
                .put("generativeUI", false);
        // "type" MUST sit at the top level of the cf_agent_state envelope (per api/Cloudflare.py).
        return new JSONObject()
                .put("state", inner)
                .put("type", "cf_agent_state");
    }

    static String chat(String model, String system, String user, int connectMs, int readMs) throws Exception {
        return chatStream(model, system, user, null, connectMs, readMs);
    }

    static String chatLive(String model, String system, String user, Api.Live live, int connectMs, int readMs) throws Exception {
        if (live == null) return chat(model, system, user, connectMs, readMs);
        final StringBuilder acc = new StringBuilder();
        final long[] lastEmit = {0L};
        String result = chatStream(model, system, user, new StreamListener() {
            @Override
            public void onText(String delta) {
                acc.append(delta);
                long now = System.currentTimeMillis();
                if (now - lastEmit[0] >= Api.EMIT_GAP_MS_PUBLIC) {
                    lastEmit[0] = now;
                    live.onPartial("", acc.toString());
                }
            }
        }, connectMs, readMs);
        if (!result.isEmpty()) live.onPartial("", result);
        return result;
    }

    static String chatStream(String model, String system, String user,
                             StreamListener listener, int connectMs, int readMs) throws Exception {
        String fullModel = resolveModelId(model);
        String queryModel = model == null || model.trim().isEmpty() ? "glm-4.7-flash" : model.trim();
        String agentId = "playground-" + randomLower(13);
        String requestId = "req_" + randomLower(8);
        String key = Base64.getEncoder().encodeToString(randomBytes(16));
        String path = "/agents/playground/" + agentId + "?_pk=" + java.util.UUID.randomUUID()
                + "&model=" + URLEncoder.encode(queryModel, "UTF-8");
        SSLSocket socket = (SSLSocket) SSLSocketFactory.getDefault().createSocket();
        ACTIVE.add(socket);
        Api.attachSocket(socket);
        try {
        if (Api.CANCEL.get()) throw new java.io.IOException("GENERATION_STOPPED");
        socket.connect(new InetSocketAddress(HOST, 443), connectMs);
        socket.setSoTimeout(readMs);
        javax.net.ssl.SSLParameters parameters = socket.getSSLParameters();
        parameters.setEndpointIdentificationAlgorithm("HTTPS");
        socket.setSSLParameters(parameters);
        socket.startHandshake();
        OutputStream out = socket.getOutputStream();
        String handshake = "GET " + path + " HTTP/1.1\r\n"
                + "Host: " + HOST + "\r\n"
                + "Upgrade: websocket\r\n"
                + "Connection: Upgrade\r\n"
                + "Sec-WebSocket-Key: " + key + "\r\n"
                + "Sec-WebSocket-Version: 13\r\n"
                + "User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/132.0.0.0 Safari/537.36\r\n"
                + "Origin: https://" + HOST + "\r\n\r\n";
        out.write(handshake.getBytes(StandardCharsets.US_ASCII));
        out.flush();
        BufferedInputStream in = new BufferedInputStream(socket.getInputStream());
        String head = readHttpHead(in);
        if (!head.startsWith("HTTP/1.1 101") && !head.startsWith("HTTP/1.0 101")) {
            socket.close();
            String firstLine = head.contains("\r\n") ? head.substring(0, head.indexOf("\r\n")) : head.trim();
            throw new Exception("Cloudflare Playground refused connection"
                    + (firstLine.isEmpty() ? "" : " (" + firstLine + ")"));
        }
            JSONObject identity = new JSONObject().put("name", agentId)
                    .put("agent", "playground").put("type", "cf_agent_identity");
            JSONObject state = buildStateMessage(model, system);
            JSONObject mcp = new JSONObject().put("mcp", new JSONObject()
                    .put("prompts", new JSONArray()).put("resources", new JSONArray())
                    .put("servers", new JSONObject()).put("tools", new JSONArray()))
                    .put("type", "cf_agent_mcp_servers");
            send(out, new JSONObject().put("type", "cf_agent_stream_resume_request"));
            send(out, identity);
            send(out, state);
            send(out, mcp);
            send(out, new JSONObject().put("type", "cf_agent_stream_resume_none"));

            // Match api/Cloudflare.py: briefly drain up to 6 frames and re-assert model state if needed.
            socket.setSoTimeout(500);
            for (int i = 0; i < 6; i++) {
                try {
                    String raw = readText(in, out);
                    if (raw == null) break;
                    try {
                        JSONObject d = new JSONObject(raw);
                        if ("cf_agent_state".equals(d.optString("type"))) {
                            JSONObject s = d.optJSONObject("state");
                            String got = s == null ? "" : s.optString("model", "");
                            if (!fullModel.equals(got)) send(out, state);
                        }
                    } catch (Exception ignored) { }
                } catch (java.net.SocketTimeoutException ignored) {
                    break;
                }
            }
            socket.setSoTimeout(readMs);
            send(out, state);

            JSONArray messages = new JSONArray();
            JSONObject turn = new JSONObject().put("role", "user")
                    .put("parts", new JSONArray().put(new JSONObject()
                            .put("type", "text").put("text", user == null ? "" : user)))
                    .put("id", "msg_0");
            messages.put(turn);
            JSONObject payload = new JSONObject().put("id", requestId)
                    .put("init", new JSONObject().put("method", "POST")
                            .put("body", new JSONObject().put("messages", messages)
                                    .put("trigger", "submit-message").toString()))
                    .put("type", "cf_agent_use_chat_request");
            send(out, payload);

            StringBuilder answer = new StringBuilder();
            long deadline = System.currentTimeMillis() + 600000;
            while (System.currentTimeMillis() < deadline) {
                if (Api.CANCEL.get()) throw new java.io.IOException("GENERATION_STOPPED");
                String raw = readText(in, out);
                if (raw == null) break;
                JSONObject event;
                try { event = new JSONObject(raw); } catch (Exception ignored) { continue; }
                String type = event.optString("type");
                if ("cf_agent_use_chat_response".equals(type)) {
                    Api.markProgress();
                    String body = event.optString("body", "");
                    if ("[DONE]".equals(body.trim())) break;
                    JSONObject part;
                    try { part = new JSONObject(body); } catch (Exception ignored) { continue; }
                    String kind = part.optString("type");
                    if ("text-delta".equals(kind)) {
                        String delta = part.optString("delta", part.optString("textDelta", ""));
                        if (!delta.isEmpty()) {
                            answer.append(delta);
                            if (listener != null) listener.onText(delta);
                        }
                    } else if ("reasoning-delta".equals(kind) || "reasoning".equals(kind)) {
                        String delta = part.optString("delta", part.optString("text", ""));
                        if (!delta.isEmpty() && listener != null) listener.onThinking(delta);
                    } else if ("finish".equals(kind)) {
                        break;
                    } else if ("error".equals(kind)) {
                        throw new Exception("Cloudflare model error: "
                                + part.optString("errorText",
                                part.optString("message", part.optString("error", part.toString()))));
                    } else if ("abort".equals(kind)) {
                        throw new Exception("Cloudflare response aborted: " + part.optString("reason"));
                    }
                } else if ("error".equals(type) || "cf_agent_stream_resume_error".equals(type)) {
                    throw new Exception("Cloudflare Playground error: " + event);
                }
            }
            if (answer.length() == 0) throw new Exception("Cloudflare returned an empty response");
            return answer.toString();
        } finally {
            ACTIVE.remove(socket);
            try { socket.close(); } catch (Exception ignored) { }
        }
    }

    private static String readHttpHead(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int state = 0;
        while (out.size() < 32768) {
            int b = in.read();
            if (b < 0) break;
            out.write(b);
            if ((state == 0 || state == 2) && b == '\r') state++;
            else if ((state == 1 || state == 3) && b == '\n') {
                state++;
                if (state == 4) break;
            } else state = 0;
        }
        return out.toString("ISO-8859-1");
    }

    /** Reads one complete websocket message, replying to pings and joining fragments. */
    private static String readText(InputStream in, OutputStream out) throws Exception {
        ByteArrayOutputStream message = new ByteArrayOutputStream();
        while (true) {
            int b0 = in.read();
            if (b0 < 0) return message.size() == 0 ? null : message.toString("UTF-8");
            int b1 = in.read();
            if (b1 < 0) throw new EOFException();
            boolean fin = (b0 & 0x80) != 0;
            int opcode = b0 & 0x0f;
            boolean masked = (b1 & 0x80) != 0;
            long length = b1 & 0x7f;
            if (length == 126) length = (readByte(in) << 8) | readByte(in);
            else if (length == 127) {
                length = 0;
                for (int i = 0; i < 8; i++) length = (length << 8) | readByte(in);
            }
            if (length > 32L * 1024 * 1024) throw new Exception("Cloudflare frame is too large");
            byte[] mask = masked ? readBytes(in, 4) : null;
            byte[] payload = readBytes(in, (int) length);
            if (masked) {
                for (int i = 0; i < payload.length; i++)
                    payload[i] ^= mask[i & 3];
            }
            if (opcode == 8) return null;
            if (opcode == 9) {
                writeFrame(out, 10, payload);
                continue;
            }
            if (opcode == 10) continue;
            if (opcode == 1 || opcode == 0) {
                message.write(payload, 0, payload.length);
                if (fin) return message.toString("UTF-8");
            }
        }
    }

    private static void send(OutputStream out, JSONObject json) throws Exception {
        writeFrame(out, 1, json.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static synchronized void writeFrame(OutputStream out, int opcode, byte[] payload) throws Exception {
        out.write(0x80 | opcode);
        int length = payload.length;
        if (length < 126) {
            out.write(0x80 | length);
        } else if (length <= 65535) {
            out.write(0x80 | 126);
            out.write((length >>> 8) & 0xff);
            out.write(length & 0xff);
        } else {
            out.write(0x80 | 127);
            long n = length;
            for (int i = 7; i >= 0; i--) out.write((int) ((n >>> (i * 8)) & 0xff));
        }
        byte[] mask = randomBytes(4);
        out.write(mask);
        for (int i = 0; i < payload.length; i++) out.write(payload[i] ^ mask[i & 3]);
        out.flush();
    }

    private static int readByte(InputStream in) throws Exception {
        int b = in.read();
        if (b < 0) throw new EOFException();
        return b;
    }

    private static byte[] readBytes(InputStream in, int count) throws Exception {
        byte[] out = new byte[count];
        int off = 0;
        while (off < count) {
            int n = in.read(out, off, count - off);
            if (n < 0) throw new EOFException();
            off += n;
        }
        return out;
    }

    private static byte[] randomBytes(int count) {
        byte[] b = new byte[count];
        RANDOM.nextBytes(b);
        return b;
    }

    private static String randomLower(int count) {
        String chars = "abcdefghijklmnopqrstuvwxyz0123456789";
        StringBuilder out = new StringBuilder(count);
        for (int i = 0; i < count; i++) out.append(chars.charAt(RANDOM.nextInt(chars.length())));
        return out.toString();
    }
}
