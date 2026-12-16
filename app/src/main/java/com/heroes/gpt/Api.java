package com.heroes.gpt;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class Api {

    public interface Live {
        void onPartial(String header, String partial);
    }

    /** Optional delta listener supporting separate reasoning/thinking stream tokens (used by Titan). */
    public interface DeltaListener {
        void onTextDelta(String delta);
        default void onReasoningDelta(String delta) { }
    }

    /** علم إلغاء عام — يضبطه زر الإيقاف لقطع البث الجاري بأمان وفورًا. */
    public static final java.util.concurrent.atomic.AtomicBoolean CANCEL =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    /**
     * Per-run cancellation for isolated agents such as Titan. The legacy global
     * flag remains for the original screens; a scope lets one run stop its own
     * HTTP request without interrupting unrelated streaming chats.
     */
    public static final class CancelScope {
        private volatile boolean cancelled = false;
        private volatile HttpURLConnection connection;
        private volatile InputStream input;
        private volatile java.io.Closeable socket;
        private volatile AttemptDeadline.Monitor monitor;

        public void cancel() {
            cancelled = true;
            abort();
        }

        /**
         * Tears down the in-flight transport without marking the run as stopped by
         * the user. Used when one relay attempt exceeds its deadline so the relay
         * can continue with the next provider.
         */
        public void abort() {
            HttpURLConnection c = connection;
            InputStream in = input;
            java.io.Closeable s = socket;
            if (c != null) try { c.disconnect(); } catch (Throwable ignored) { }
            if (in != null) try { in.close(); } catch (Throwable ignored) { }
            if (s != null) try { s.close(); } catch (Throwable ignored) { }
        }
    }

    private static final ThreadLocal<CancelScope> CANCEL_SCOPE = new ThreadLocal<>();

    public static CancelScope openCancelScope() {
        CancelScope scope = new CancelScope();
        CANCEL_SCOPE.set(scope);
        return scope;
    }

    public static void closeCancelScope(CancelScope scope) {
        if (scope == null) return;
        if (CANCEL_SCOPE.get() == scope) CANCEL_SCOPE.remove();
        scope.connection = null;
        scope.input = null;
        scope.socket = null;
    }

    public static boolean cancelRequested() {
        CancelScope scope = CANCEL_SCOPE.get();
        return scope != null && scope.cancelled;
    }

    public static boolean cancelScopeActive() {
        return CANCEL_SCOPE.get() != null;
    }

    /** Used by transport clients that own their connection (for example Qwen). */
    public static void attachConnection(HttpURLConnection connection) {
        CancelScope scope = CANCEL_SCOPE.get();
        if (scope != null) scope.connection = connection;
    }

    public static void attachInput(InputStream input) {
        CancelScope scope = CANCEL_SCOPE.get();
        if (scope != null) scope.input = input;
    }

    /** Raw sockets (Cloudflare WebSocket transport) owned by the current attempt. */
    public static void attachSocket(java.io.Closeable socket) {
        CancelScope scope = CANCEL_SCOPE.get();
        if (scope != null) scope.socket = socket;
    }

    /** Transports call this for every real answer event so stalled attempts can be detected. */
    public static void markProgress() {
        CancelScope scope = CANCEL_SCOPE.get();
        AttemptDeadline.Monitor monitor = scope == null ? null : scope.monitor;
        if (monitor != null) monitor.progress();
    }

    /** Transports call this for any bytes received, including keep-alive comments. */
    public static void markAlive() {
        CancelScope scope = CANCEL_SCOPE.get();
        AttemptDeadline.Monitor monitor = scope == null ? null : scope.monitor;
        if (monitor != null) monitor.alive();
    }

    /** True on a worker whose attempt was given up; it must not start further requests. */
    private static boolean attemptAbandoned() {
        CancelScope scope = CANCEL_SCOPE.get();
        AttemptDeadline.Monitor monitor = scope == null ? null : scope.monitor;
        return monitor != null && monitor.abandoned();
    }

    /** A blocking request sends nothing until the whole answer is ready. */
    private static void expectSilence(long limitMs) {
        CancelScope scope = CANCEL_SCOPE.get();
        AttemptDeadline.Monitor monitor = scope == null ? null : scope.monitor;
        if (monitor != null) monitor.expectSilence(limitMs);
    }

    public static void throwIfCancelled() throws java.io.IOException {
        if (cancelRequested()) throw new java.io.IOException("GENERATION_STOPPED");
    }

    private static final java.util.concurrent.atomic.AtomicReference<HttpURLConnection> ACTIVE_CONN =
            new java.util.concurrent.atomic.AtomicReference<>(null);

    /** Immediately disconnects any in-flight HTTP call when the user presses Stop. */
    public static void cancelActive() {
        CANCEL.set(true);
        final HttpURLConnection c = ACTIVE_CONN.getAndSet(null);
        final HttpURLConnection qwen = QwenGuest.takeActive();
        final java.util.List<javax.net.ssl.SSLSocket> sockets = CloudflareChat.activeSnapshot();
        new Thread(() -> {
            if (c != null) try { c.disconnect(); } catch (Throwable ignored) {}
            if (qwen != null) try { qwen.disconnect(); } catch (Throwable ignored) {}
            for (javax.net.ssl.SSLSocket socket : sockets) {
                try { socket.close(); } catch (Exception ignored) { }
            }
        }, "heroes-api-abort").start();
    }

    /**
     * One relay attempt with a hard wall-clock deadline. The request runs on a
     * worker thread; if the provider neither answers within {@code firstByteMs}
     * (normally {@link RelayPolicy#FIRST_BYTE_MS}) nor keeps streaming, the attempt is
     * abandoned with a timeout so the relay can move on to the next provider.
     */
    public static String chatRelayAttempt(Provider p, String system, String userContent, Live live,
                                          long firstByteMs) throws Exception {
        return deadlineAttempt(p, system, userContent, live,
                firstByteMs > 0 ? firstByteMs : RelayPolicy.FIRST_BYTE_MS, RelayPolicy.STALL_MS,
                RelayPolicy.CONNECT_MS, RelayPolicy.READ_IDLE_MS, RelayPolicy.RELAY_BLOCKING_MS);
    }

    /**
     * One attempt with the patient limits of the v10 engine (30 s to connect,
     * up to 240 s of silence). Used as the last resort of the build pipeline for
     * providers that queue requests for a long time before answering.
     */
    public static String chatClassicAttempt(Provider p, String system, String userContent, Live live)
            throws Exception {
        return deadlineAttempt(p, system, userContent, live,
                RelayPolicy.BLOCKING_READ_MS, RelayPolicy.BLOCKING_READ_MS,
                RelayPolicy.CONNECT_MS, RelayPolicy.BLOCKING_READ_MS, RelayPolicy.BLOCKING_READ_MS);
    }

    private static String deadlineAttempt(Provider p, String system, String userContent, Live live,
                                          long firstByteMs, long stallMs,
                                          int connectMs, int readMs, int blockingMs) throws Exception {
        final CancelScope outer = CANCEL_SCOPE.get();
        final CancelScope scope = new CancelScope();
        final AttemptDeadline.Monitor monitor = new AttemptDeadline.Monitor(firstByteMs, stallMs);
        scope.monitor = monitor;
        // An abandoned attempt may still deliver late chunks; never show them.
        final Live guarded = live == null ? null : (header, partial) -> {
            if (!monitor.abandoned()) live.onPartial(header, partial);
        };
        return AttemptDeadline.run(monitor,
                () -> CANCEL.get() || (outer != null && outer.cancelled),
                scope::abort,
                () -> {
                    CANCEL_SCOPE.set(scope);
                    try {
                        return relayCall(p, system, userContent, guarded, connectMs, readMs, blockingMs);
                    } finally {
                        closeCancelScope(scope);
                    }
                });
    }

    /**
     * Single-attempt call used by cross-provider relay engines (HeroesAgentsEngine).
     * The request is always streamed on the wire, even when the caller has no live
     * listener: a blocking request stays silent for the whole generation, which a
     * read timeout cannot tell apart from a dead provider.
     */
    public static String chatFastRelay(Provider p, String system, String userContent,
                                       Live live, int connectMs, int readMs) throws Exception {
        return relayCall(p, system, userContent, live, connectMs, readMs, readMs);
    }

    /** @param blockingMs how long a non-streamed answer may take when streaming is unavailable */
    private static String relayCall(Provider p, String system, String userContent, Live live,
                                    int connectMs, int readMs, int blockingMs) throws Exception {
        // Relay slots already identify exact endpoints/models. Do not rotate them
        // again here, otherwise retries may repeatedly call the same failed model.
        Provider resolved = ProviderLoadBalancer.resolveExactForCall(p);
        long started = System.currentTimeMillis();
        try {
            final boolean[] receivedPartial = {false};
            final Live tracked = (header, partial) -> {
                if (partial != null && !partial.trim().isEmpty()) receivedPartial[0] = true;
                if (live != null) live.onPartial(header, partial);
            };
            // These transports always stream and have no blocking variant.
            final boolean nativeStream = "qwen_guest".equalsIgnoreCase(resolved.kind)
                    || "cloudflare".equalsIgnoreCase(resolved.kind)
                    || (resolved.base != null && resolved.base.contains("playground.ai.cloudflare.com"));
            // The "simple" GET transport only has a blocking variant.
            final boolean blockingOnly = "simple".equalsIgnoreCase(resolved.kind);
            String result = StreamRetry.run(!nativeStream && !blockingOnly,
                    streaming -> {
                        boolean wire = nativeStream || (streaming && !blockingOnly);
                        if (!wire) expectSilence(blockingMs);
                        return chatOnce(resolved, system, userContent, wire, wire ? tracked : null,
                                null, connectMs, wire ? readMs : blockingMs);
                    },
                    // Never repeat a request after partial output, a stop, or once the
                    // attempt was given up (this worker may outlive its attempt).
                    () -> receivedPartial[0] || CANCEL.get() || attemptAbandoned());
            ProviderLoadBalancer.recordSuccess(resolved);
            NexusTelemetry.record(App.context(), resolved, true, System.currentTimeMillis() - started,
                    len(system) + len(userContent), len(result));
            return result;
        } catch (Exception e) {
            if (!CANCEL.get() && !String.valueOf(e.getMessage()).contains("GENERATION_STOPPED")) {
                ProviderLoadBalancer.recordFailure(resolved);
            }
            NexusTelemetry.record(App.context(), resolved, false, System.currentTimeMillis() - started,
                    len(system) + len(userContent), 0);
            throw e;
        }
    }

    public static String chat(Provider p, String system, String userContent) throws Exception {
        return chatRequest(p, system, userContent);
    }

    /** Fast single-attempt connectivity check with explicit bounded connect/read timeouts. */
    public static String chatQuick(Provider p, String system, String userContent,
                                   int connectMs, int readMs) throws Exception {
        long started = System.currentTimeMillis();
        try {
            String result = chatOnce(p, system, userContent, false, null, null, connectMs, readMs);
            NexusTelemetry.record(App.context(), p, true, System.currentTimeMillis() - started,
                    len(system) + len(userContent), len(result));
            return result;
        } catch (Exception e) {
            NexusTelemetry.record(App.context(), p, false, System.currentTimeMillis() - started,
                    len(system) + len(userContent), 0);
            throw e;
        }
    }

    /** OpenAI-compatible multimodal request (text + image_url content parts). */
    public static String chatParts(Provider p, String system, JSONArray content) throws Exception {
        return chatRequest(p, system, content);
    }

    private static String chatRequest(Provider p, String system, Object userContent) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            long started = System.currentTimeMillis();
            try {
                String result = chatOnce(p, system, userContent, false, null, null);
                NexusTelemetry.record(App.context(), p, true, System.currentTimeMillis() - started,
                        len(system) + len(userContent), len(result));
                return result;
            } catch (Exception e) {
                NexusTelemetry.record(App.context(), p, false, System.currentTimeMillis() - started,
                        len(system) + len(userContent), 0);
                if (cancelRequested() || String.valueOf(e.getMessage()).contains("GENERATION_STOPPED")) {
                    if (!String.valueOf(e.getMessage()).contains("GENERATION_STOPPED"))
                        throw new java.io.IOException("GENERATION_STOPPED");
                    throw e;
                }
                String m = String.valueOf(e.getMessage() == null ? "" : e.getMessage());
                boolean httpNoRetry = NetworkFailure.noRetry(e);
                boolean retryable = !httpNoRetry;
                last = retryable && !m.startsWith("HTTP") ? friendlyNetwork(e) : e;
                if (!retryable || attempt == 2) break;
                long wait = retryAfterMs(m);
                try { Thread.sleep(wait); } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt(); throw new Exception("GENERATION_STOPPED", ie);
                }
            }
        }
        throw last;
    }

    public static String chatLive(Provider p, String system, String userContent, Live live)
            throws Exception {
        if (live == null) return chat(p, system, userContent);
        Exception last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            long started = System.currentTimeMillis();
            try {
                String result = chatOnce(p, system, userContent, true, live, null);
                NexusTelemetry.record(App.context(), p, true, System.currentTimeMillis() - started,
                        len(system) + len(userContent), len(result));
                return result;
            } catch (Exception e) {
                NexusTelemetry.record(App.context(), p, false, System.currentTimeMillis() - started,
                        len(system) + len(userContent), 0);
                if (cancelRequested() || String.valueOf(e.getMessage()).contains("GENERATION_STOPPED")) {
                    if (!String.valueOf(e.getMessage()).contains("GENERATION_STOPPED"))
                        throw new java.io.IOException("GENERATION_STOPPED");
                    throw e;
                }
                String m = String.valueOf(e.getMessage() == null ? "" : e.getMessage());
                boolean httpNoRetry = NetworkFailure.noRetry(e);
                if (!httpNoRetry) {
                    last = m.startsWith("HTTP") ? e : friendlyNetwork(e);
                    if (attempt == 2) break;
                    try { Thread.sleep(retryAfterMs(m)); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt(); throw new Exception("GENERATION_STOPPED", ie);
                    }
                } else {
                    throw e;
                }
            }
        }
        last = last == null ? new Exception("فشل البث") : last;
        // Retry without streaming only if the server supplied an empty stream;
        // network/auth/quota failures must not launch three more hidden requests.
        Throwable cause = last.getCause();
        String detail = String.valueOf(cause != null ? cause.getMessage() : last.getMessage());
        if (detail.contains("بث فارغة") || detail.contains("empty stream")) return chat(p, system, userContent);
        throw last;
    }

    /** Real-time delta stream used by Titan's SSE agent loop (emits reasoning + text deltas). */
    public static String chatDeltas(Provider p, String system, String userContent,
                                    DeltaListener deltas) throws Exception {
        long started = System.currentTimeMillis();
        try {
            String result = chatOnce(p, system, userContent, true, null, deltas);
            NexusTelemetry.record(App.context(), p, true, System.currentTimeMillis() - started,
                    len(system) + len(userContent), len(result));
            return result;
        } catch (Exception e) {
            NexusTelemetry.record(App.context(), p, false, System.currentTimeMillis() - started,
                    len(system) + len(userContent), 0);
            throw e;
        }
    }

    private static int len(Object s) {
        if (s == null) return 0;
        return s instanceof String ? ((String) s).length() : s.toString().length();
    }

    private static Exception friendlyNetwork(Exception e) {
        // Preserve the original cause without nesting Exception.toString() in the UI.
        return NetworkFailure.explained(e, true);
    }

    private static volatile long lastFreePollAt = 0L;
    private static final long FREE_GAP_MS = 2500L;

    private static void waitFreeSlot() {
        long since = System.currentTimeMillis() - lastFreePollAt;
        long remain = FREE_GAP_MS - since;
        while (remain > 0 && !CANCEL.get()) {
            try {
                Thread.sleep(Math.min(250L, remain));
            } catch (InterruptedException ignored) { break; }
            remain = FREE_GAP_MS - (System.currentTimeMillis() - lastFreePollAt);
        }
    }

    private static void markFreeCall() {
        lastFreePollAt = System.currentTimeMillis();
    }

    private static long retryAfterMs(String msg) {
        try {
            int i = msg.indexOf("Retry after ");
            if (i >= 0) {
                int j = i + "Retry after ".length();
                StringBuilder n = new StringBuilder();
                while (j < msg.length() && Character.isDigit(msg.charAt(j))) { n.append(msg.charAt(j)); j++; }
                int sec = Integer.parseInt(n.toString());
                return Math.min(sec + 1, 50) * 1000L;
            }
        } catch (Exception ignored) { }
        return 3000L;
    }

    static boolean usesResponsesApi(String base, String model) {
        String b = base == null ? "" : base.trim().toLowerCase(Locale.US);
        String m = model == null ? "" : model.trim().toLowerCase(Locale.US);
        if (b.endsWith("/responses")) return true;
        return b.contains("opencode.ai") && m.startsWith("muse-spark");
    }

    private static String chatOnce(Provider p, String system, Object userContent,
                                   boolean stream, Live live, DeltaListener deltas) throws Exception {
        Provider resolved = ProviderLoadBalancer.resolveForCall(p);
        try {
            String out = chatOnce(resolved, system, userContent, stream, live, deltas, 20000, 75000);
            ProviderLoadBalancer.recordSuccess(resolved);
            return out;
        } catch (Exception e) {
            if (!CANCEL.get() && !String.valueOf(e.getMessage()).contains("GENERATION_STOPPED")) {
                ProviderLoadBalancer.recordFailure(resolved);
            }
            throw e;
        }
    }

    private static String chatOnce(Provider p, String system, Object userContent,
                                   boolean stream, Live live, DeltaListener deltas,
                                   int connectMs, int readMs) throws Exception {
        if (CANCEL.get()) throw new Exception("GENERATION_STOPPED");
        String kind = p.kind == null ? "" : p.kind.trim();
        String plainContent = userContent == null ? ""
                : userContent instanceof String ? (String) userContent : userContent.toString();
        if ("cloudflare".equalsIgnoreCase(kind)
                || (p.base != null && p.base.contains("playground.ai.cloudflare.com"))) {
            if (deltas != null) {
                return CloudflareChat.chatStream(p.model, system, plainContent,
                        new CloudflareChat.StreamListener() {
                            @Override public void onText(String delta) { deltas.onTextDelta(delta); }
                            @Override public void onThinking(String delta) { deltas.onReasoningDelta(delta); }
                        }, connectMs, readMs);
            }
            return stream && live != null
                    ? CloudflareChat.chatLive(p.model, system, plainContent, live, connectMs, readMs)
                    : CloudflareChat.chat(p.model, system, plainContent, connectMs, readMs);
        }
        if ("gemini_gateway".equalsIgnoreCase(kind)) {
            if (!(userContent instanceof String)) {
                throw new Exception("Gemini gateway does not accept multimodal content");
            }
            String res = gatewayChat(system, (String) userContent, live, connectMs, readMs);
            if (deltas != null && res != null && !res.isEmpty()) deltas.onTextDelta(res);
            return res;
        }
        if ("qwen_guest".equalsIgnoreCase(kind)) {
            if (!(userContent instanceof String)) {
                throw new Exception("Qwen Guest does not accept multimodal content");
            }
            android.content.Context c = App.context();
            String res = QwenGuest.chat(c, p, system, (String) userContent, live, connectMs, readMs);
            if (deltas != null && res != null && !res.isEmpty()) deltas.onTextDelta(res);
            return res;
        }
        if ("anthropic".equalsIgnoreCase(kind)) {
            return anthropicChat(p, system, plainContent, stream, live, deltas, connectMs, readMs);
        }
        if ("simple".equalsIgnoreCase(kind)) {
            String res = simpleChat(p, system, plainContent, live, connectMs, readMs);
            if (deltas != null && res != null && !res.isEmpty()) deltas.onTextDelta(res);
            return res;
        }

        String base = p.base == null ? "" : p.base.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        String modelId = p.model == null ? "" : p.model.trim();
        if (base.contains("opencode.ai") && modelId.startsWith("opencode/")) {
            modelId = modelId.substring("opencode/".length());
        }
        if (usesResponsesApi(base, modelId)) {
            return openAiResponsesChat(p, base, modelId, system, userContent, stream, live, deltas, connectMs, readMs);
        }

        String url = base.endsWith("/chat/completions") ? base : base + "/chat/completions";
        boolean isPollinations = base.contains("pollinations.ai");
        boolean isOpenCode = base.contains("opencode.ai");
        boolean isLlm7 = base.contains("api.llm7.io");
        boolean isKilo = base.contains("api.kilo.ai");
        boolean isOpenRouter = base.contains("openrouter.ai");
        boolean freePoll = isPollinations && (p.noKeyNeeded || p.key == null || p.key.trim().isEmpty());
        if (isPollinations) url += (url.contains("?") ? "&" : "?") + "referrer=heroesgpt";

        JSONObject body = new JSONObject();
        body.put("model", modelId);
        if (stream) body.put("stream", true);
        JSONArray msgs = new JSONArray();
        if (system != null && !system.trim().isEmpty()) {
            JSONObject s = new JSONObject();
            s.put("role", "system");
            s.put("content", system.trim());
            msgs.put(s);
        }
        JSONObject u = new JSONObject();
        u.put("role", "user");
        u.put("content", userContent == null ? "" : userContent);
        msgs.put(u);
        body.put("messages", msgs);

        HttpURLConnection conn = NetRoute.open(new URL(url));
        ACTIVE_CONN.set(conn);
        attachConnection(conn);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(connectMs);
        conn.setReadTimeout(readMs);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", stream ? "text/event-stream, application/json" : "application/json");
        conn.setRequestProperty("User-Agent", isKilo ? "AndroidHarness"
                : isOpenCode ? "opencode/1.0 (Android; mobile)"
                : "HeroesGPT/11.0 (Android)");
        if (isPollinations) conn.setRequestProperty("Referer", "https://github.com/m777m44/HeroesGPT");
        if (isKilo || isOpenCode || isOpenRouter) {
            conn.setRequestProperty("HTTP-Referer", "https://github.com/m777m44/HeroesGPT");
            conn.setRequestProperty("X-Title", "HEROESGPT");
        }
        if (isOpenCode) {
            conn.setRequestProperty("x-opencode-session", "ses_" + java.util.UUID.randomUUID().toString().replace("-", ""));
            conn.setRequestProperty("x-opencode-request", "req_" + java.util.UUID.randomUUID().toString().replace("-", ""));
            conn.setRequestProperty("x-opencode-client", "mobile");
            conn.setRequestProperty("x-opencode-project", "default");
        }
        String key = p.key == null ? "" : p.key.trim();
        if (key.isEmpty() && isLlm7) key = "unused";
        if (key.isEmpty() && isOpenCode) key = "public";
        if (!key.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + key);
        }

        if (freePoll) waitFreeSlot();
        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        OutputStream out = conn.getOutputStream();
        out.write(payload);
        out.close();

        if (freePoll) markFreeCall();
        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        attachInput(is);
        String serverType = conn.getHeaderField("Content-Type");
        throwIfCancelled();

        if (stream && code < 400 && serverType != null && serverType.contains("text/event-stream")) {
            String text = readStreaming(is, live, deltas);
            conn.disconnect();
            if (text.isEmpty()) throw new Exception("استجابة بث فارغة");
            return text;
        }
        String response = read(is);
        conn.disconnect();

        if (code >= 400) {
            throw new Exception(friendly(code, response, isOpenCode));
        }

        JSONObject res = new JSONObject(response);
        JSONArray choices = res.optJSONArray("choices");
        if (choices != null && choices.length() > 0) {
            JSONObject c0 = choices.getJSONObject(0);
            JSONObject msg = c0.optJSONObject("message");
            String reasoning = msg == null ? "" : msg.optString("reasoning_content",
                    msg.optString("reasoning", ""));
            if (deltas != null && !reasoning.isEmpty()) deltas.onReasoningDelta(reasoning);
            String content = extractChoiceContent(c0);
            if (!content.isEmpty()) {
                if (live != null) live.onPartial("", content);
                if (deltas != null) deltas.onTextDelta(content);
                return content;
            }
        }
        JSONObject err = res.optJSONObject("error");
        if (err != null) {
            throw new Exception(err.optString("message", "استجابة غير متوقعة"));
        }
        throw new Exception("استجابة غير متوقعة من الخادم: " + trim(response));
    }

    /** OpenAI Responses API handler (required by OpenCode Zen models such as muse-spark-*-free). */
    private static String openAiResponsesChat(Provider p, String base, String modelId,
                                              String system, Object userContent,
                                              boolean stream, Live live, DeltaListener deltas,
                                              int connectMs, int readMs) throws Exception {
        String url = base.endsWith("/responses") ? base : base + "/responses";
        boolean isOpenCode = base.contains("opencode.ai");
        JSONObject body = new JSONObject();
        body.put("model", modelId);
        if (system != null && !system.trim().isEmpty()) {
            body.put("instructions", system.trim());
        }
        body.put("input", userContent == null ? "" : userContent);
        if (stream) body.put("stream", true);

        HttpURLConnection conn = NetRoute.open(new URL(url));
        ACTIVE_CONN.set(conn);
        attachConnection(conn);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(connectMs);
        conn.setReadTimeout(readMs);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", stream ? "text/event-stream, application/json" : "application/json");
        conn.setRequestProperty("User-Agent", isOpenCode
                ? "opencode/1.0 (Android; mobile)" : "HeroesGPT/11.0 (Android)");
        if (isOpenCode) {
            conn.setRequestProperty("x-opencode-session", "ses_" + java.util.UUID.randomUUID().toString().replace("-", ""));
            conn.setRequestProperty("x-opencode-request", "req_" + java.util.UUID.randomUUID().toString().replace("-", ""));
            conn.setRequestProperty("x-opencode-client", "mobile");
            conn.setRequestProperty("x-opencode-project", "default");
        }
        String key = p.key == null ? "" : p.key.trim();
        if (key.isEmpty() && isOpenCode) key = "public";
        if (!key.isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + key);

        OutputStream out = conn.getOutputStream();
        out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        out.close();

        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        attachInput(is);
        String serverType = conn.getHeaderField("Content-Type");
        if (stream && code < 400 && serverType != null && serverType.contains("text/event-stream")) {
            String text = readResponsesStreaming(is, live, deltas);
            conn.disconnect();
            if (!text.isEmpty()) return text;
            throw new Exception("استجابة بث فارغة من /responses");
        }
        String response = read(is);
        conn.disconnect();
        if (code >= 400) throw new Exception(friendly(code, response, isOpenCode));

        JSONObject res = new JSONObject(response);
        String text = res.optString("output_text", "");
        if (text.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            JSONArray output = res.optJSONArray("output");
            if (output != null) {
                for (int i = 0; i < output.length(); i++) {
                    JSONObject item = output.optJSONObject(i);
                    if (item == null) continue;
                    JSONArray content = item.optJSONArray("content");
                    if (content == null) continue;
                    for (int k = 0; k < content.length(); k++) {
                        JSONObject block = content.optJSONObject(k);
                        if (block == null) continue;
                        String t = block.optString("text", "");
                        if (!t.isEmpty()) sb.append(t);
                    }
                }
            }
            text = sb.toString();
        }
        if (text.isEmpty()) throw new Exception("استجابة فارغة من /responses: " + trim(response));
        if (live != null) live.onPartial("", text);
        if (deltas != null) deltas.onTextDelta(text);
        return text;
    }

    private static String readResponsesStreaming(InputStream is, Live live,
                                                 DeltaListener deltas) throws Exception {
        char[] buf = new char[8192];
        java.io.Reader reader = new java.io.InputStreamReader(is, StandardCharsets.UTF_8);
        StringBuilder raw = new StringBuilder();
        StringBuilder text = new StringBuilder();
        long lastEmit = 0;
        int n;
        while ((n = reader.read(buf)) > 0) {
            markAlive();
            if (CANCEL.get()) {
                is.close();
                throw new java.io.IOException("GENERATION_STOPPED");
            }
            raw.append(buf, 0, n);
            int sep;
            while ((sep = raw.indexOf("\n")) >= 0) {
                String line = raw.substring(0, sep).trim();
                raw.delete(0, sep + 1);
                if (!line.startsWith("data:")) continue;
                markProgress();
                String data = line.substring(5).trim();
                if (data.equals("[DONE]")) {
                    if (live != null && text.length() > 0) live.onPartial("", text.toString());
                    is.close();
                    return text.toString();
                }
                try {
                    JSONObject o = new JSONObject(data);
                    String type = o.optString("type", "");
                    if ("response.output_text.delta".equals(type)) {
                        String d = o.optString("delta", "");
                        if (!d.isEmpty()) {
                            text.append(d);
                            if (deltas != null) deltas.onTextDelta(d);
                        }
                    } else if ("response.reasoning_summary_text.delta".equals(type)
                            || "response.reasoning.delta".equals(type)) {
                        String d = o.optString("delta", "");
                        if (!d.isEmpty() && deltas != null) deltas.onReasoningDelta(d);
                    } else if ("response.completed".equals(type) && text.length() == 0) {
                        JSONObject resp = o.optJSONObject("response");
                        if (resp != null) {
                            String ot = resp.optString("output_text", "");
                            if (!ot.isEmpty()) {
                                text.append(ot);
                                if (deltas != null) deltas.onTextDelta(ot);
                            }
                        }
                    }
                } catch (Exception ignored) { }
                long now = System.currentTimeMillis();
                if (live != null && text.length() > 0 && now - lastEmit > EMIT_GAP_MS) {
                    lastEmit = now;
                    live.onPartial("", text.toString());
                }
            }
        }
        is.close();
        if (live != null && text.length() > 0) live.onPartial("", text.toString());
        return text.toString();
    }

    /** Native Anthropic Messages API client supporting both blocking and SSE streaming replies. */
    private static String anthropicChat(Provider p, String system, String userContent,
                                        boolean stream, Live live, DeltaListener deltas,
                                        int connectMs, int readMs) throws Exception {
        String base = p.base == null || p.base.trim().isEmpty()
                ? "https://api.anthropic.com" : p.base.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        if (base.endsWith("/v1")) base = base.substring(0, base.length() - 3);
        JSONObject body = new JSONObject()
                .put("model", p.model == null ? "" : p.model.trim())
                .put("max_tokens", 8192)
                .put("messages", new JSONArray().put(new JSONObject()
                        .put("role", "user").put("content", userContent == null ? "" : userContent)));
        if (system != null && !system.trim().isEmpty()) body.put("system", system.trim());
        if (stream) body.put("stream", true);

        HttpURLConnection conn = NetRoute.open(new URL(base + "/v1/messages"));
        ACTIVE_CONN.set(conn);
        attachConnection(conn);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(connectMs);
        conn.setReadTimeout(readMs);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", stream ? "text/event-stream, application/json" : "application/json");
        conn.setRequestProperty("anthropic-version", "2023-06-01");
        if (p.key != null && !p.key.trim().isEmpty()) {
            conn.setRequestProperty("x-api-key", p.key.trim());
        }
        OutputStream out = conn.getOutputStream();
        out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        out.close();
        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        attachInput(is);
        String serverType = conn.getHeaderField("Content-Type");
        if (stream && code < 400 && serverType != null && serverType.contains("text/event-stream")) {
            char[] buf = new char[8192];
            java.io.Reader reader = new java.io.InputStreamReader(is, StandardCharsets.UTF_8);
            StringBuilder raw = new StringBuilder();
            StringBuilder text = new StringBuilder();
            long lastEmit = 0;
            int n;
            while ((n = reader.read(buf)) > 0) {
                markAlive();
                if (CANCEL.get()) {
                    is.close();
                    conn.disconnect();
                    throw new java.io.IOException("GENERATION_STOPPED");
                }
                raw.append(buf, 0, n);
                int sep;
                while ((sep = raw.indexOf("\n")) >= 0) {
                    String line = raw.substring(0, sep).trim();
                    raw.delete(0, sep + 1);
                    if (!line.startsWith("data:")) continue;
                    markProgress();
                    String data = line.substring(5).trim();
                    try {
                        JSONObject ev = new JSONObject(data);
                        if ("content_block_delta".equals(ev.optString("type"))) {
                            JSONObject d = ev.optJSONObject("delta");
                            if (d == null) continue;
                            String dt = d.optString("type");
                            if ("text_delta".equals(dt)) {
                                String chunk = d.optString("text", "");
                                if (!chunk.isEmpty()) {
                                    text.append(chunk);
                                    if (deltas != null) deltas.onTextDelta(chunk);
                                }
                            } else if ("thinking_delta".equals(dt)) {
                                String chunk = d.optString("thinking", "");
                                if (!chunk.isEmpty() && deltas != null) deltas.onReasoningDelta(chunk);
                            }
                        }
                    } catch (Exception ignored) { }
                    long now = System.currentTimeMillis();
                    if (live != null && text.length() > 0 && now - lastEmit > EMIT_GAP_MS) {
                        lastEmit = now;
                        live.onPartial("", text.toString());
                    }
                }
            }
            is.close();
            conn.disconnect();
            if (text.length() == 0) throw new Exception("Empty response from Anthropic");
            if (live != null) live.onPartial("", text.toString());
            return text.toString();
        }
        String response = read(is);
        conn.disconnect();
        if (code >= 400) throw new Exception(friendly(code, response, false));
        JSONObject result = new JSONObject(response);
        JSONArray content = result.optJSONArray("content");
        StringBuilder text = new StringBuilder();
        if (content != null) {
            for (int i = 0; i < content.length(); i++) {
                JSONObject block = content.optJSONObject(i);
                if (block == null) continue;
                String bt = block.optString("type");
                if ("text".equals(bt)) text.append(block.optString("text"));
                else if ("thinking".equals(bt) && deltas != null) {
                    String th = block.optString("thinking", "");
                    if (!th.isEmpty()) deltas.onReasoningDelta(th);
                }
            }
        }
        if (text.length() == 0) throw new Exception("Empty response from Anthropic");
        if (live != null) live.onPartial("", text.toString());
        if (deltas != null) deltas.onTextDelta(text.toString());
        return text.toString();
    }

    /** Optional user-authorized third-party gateway; never sends its credential in a URL. */
    private static String gatewayChat(String system, String user, Live live, int connectMs, int readMs) throws Exception {
        if (CANCEL.get()) throw new Exception("GENERATION_STOPPED");
        String key = GatewayKeyStore.load(App.context());
        if (key.isEmpty()) throw new Exception("Gateway not configured");
        String message = (system == null || system.trim().isEmpty() ? "" : system.trim() + "\n\n")
                + (user == null ? "" : user);
        JSONObject payload = new JSONObject().put("key", key).put("message", message);
        HttpURLConnection conn = NetRoute.open(new URL("https://apigemini.xo.je"));
        ACTIVE_CONN.set(conn);
        try {
            String response = GatewayHttp.exchange(conn, payload.toString().getBytes(StandardCharsets.UTF_8),
                    connectMs, readMs, () -> CANCEL.get() || Thread.currentThread().isInterrupted());
            JSONObject obj = new JSONObject(response);
            String answer = obj.optString("reply", "").trim();
            if (!obj.optBoolean("success", false) || answer.isEmpty()) throw new Exception("Gateway returned no response");
            if (live != null) live.onPartial("", answer);
            return answer;
        } finally {
            ACTIVE_CONN.compareAndSet(conn, null);
            conn.disconnect();
        }
    }

    private static String simpleChat(Provider p, String system, String userContent,
                                     Live live, int connectMs, int readMs) throws Exception {
        String prompt = (system == null || system.trim().isEmpty() ? ""
                : system.trim() + "\n\n") + userContent;
        String url = p.base.trim();
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        url += "?prompt=" + java.net.URLEncoder.encode(prompt, "UTF-8");

        HttpURLConnection conn = NetRoute.open(new URL(url));
        ACTIVE_CONN.set(conn);
        attachConnection(conn);
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(connectMs);
        conn.setReadTimeout(readMs);
        conn.setRequestProperty("User-Agent", "HeroesGPT/11.0 (Android)");
        int code = conn.getResponseCode();
        InputStream replyStream = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        attachInput(replyStream);
        String response = read(replyStream);
        conn.disconnect();
        if (code >= 400) throw new Exception(friendly(code, response, false));

        String reply = response.trim();
        if (reply.startsWith("{")) {
            try {
                JSONObject res = new JSONObject(response);
                String r = res.optString("reply", "");
                if (!r.isEmpty()) reply = r;
            } catch (Exception ignored) { }
        }
        if (reply.isEmpty()) throw new Exception("استجابة فارغة من المصدر المبسّط");
        if (live != null) live.onPartial("", reply);
        return reply;
    }

    private static String extractChoiceContent(JSONObject choice) {
        JSONObject msg = choice.optJSONObject("message");
        String content = msg == null ? "" : msg.optString("content", "");
        if ("null".equals(content)) content = "";
        if (content.isEmpty()) content = choice.optString("text", "");
        if ("null".equals(content)) content = "";
        return content;
    }

    /** فجوة البث للواجهة الحية (مللي ثانية) — متاح للعملاء الآخرين مثل QwenGuest وCloudflareChat. */
    public static final long EMIT_GAP_MS_PUBLIC = 110L;

    private static final long EMIT_GAP_MS = 110L;

    private static String readStreaming(InputStream is, Live live, DeltaListener deltas) throws Exception {
        char[] buf = new char[8192];
        java.io.Reader reader = new java.io.InputStreamReader(is, StandardCharsets.UTF_8);
        StringBuilder raw = new StringBuilder();
        StringBuilder text = new StringBuilder();
        long lastEmit = 0;
        int n;
        while ((n = reader.read(buf)) > 0) {
            markAlive();
            if (CANCEL.get()) {
                is.close();
                throw new java.io.IOException("GENERATION_STOPPED");
            }
            raw.append(buf, 0, n);
            int sep;
            while ((sep = raw.indexOf("\n")) >= 0) {
                String line = raw.substring(0, sep).trim();
                raw.delete(0, sep + 1);
                if (line.isEmpty() || !line.startsWith("data:")) continue;
                markProgress();
                String data = line.substring(5).trim();
                if (data.equals("[DONE]")) {
                    if (live != null && text.length() > 0) {
                        live.onPartial("", text.toString());
                    }
                    is.close();
                    return text.toString();
                }
                try {
                    JSONObject o = new JSONObject(data);
                    JSONArray choices = o.optJSONArray("choices");
                    if (choices == null || choices.length() == 0) continue;
                    JSONObject c0 = choices.getJSONObject(0);
                    JSONObject delta = c0.optJSONObject("delta");
                    if (delta != null) {
                        String rc = delta.optString("reasoning_content",
                                delta.optString("reasoning", ""));
                        if (!rc.isEmpty() && !"null".equals(rc) && deltas != null) {
                            deltas.onReasoningDelta(rc);
                        }
                        String piece = delta.optString("content", "");
                        if (!piece.isEmpty() && !"null".equals(piece)) {
                            text.append(piece);
                            if (deltas != null) deltas.onTextDelta(piece);
                        }
                    } else {
                        String inline = extractChoiceContent(c0);
                        if (!inline.isEmpty()) {
                            text.append(inline);
                            if (deltas != null) deltas.onTextDelta(inline);
                        }
                    }
                } catch (Exception ignored) {
                }
                long now = System.currentTimeMillis();
                if (live != null && text.length() > 0 && now - lastEmit > EMIT_GAP_MS) {
                    lastEmit = now;
                    live.onPartial("", text.toString());
                }
            }
        }
        is.close();
        if (live != null && text.length() > 0) live.onPartial("", text.toString());
        return text.toString();
    }

    private static String friendly(int code, String body, boolean isOpenCode) {
        String b = body == null ? "" : body;
        String lc = b.toLowerCase(Locale.US);
        if (isOpenCode && (lc.contains("freeusagelimiterror") || lc.contains("only be used in opencode")
                || code == 429 || code == 402)) {
            return "⏳ OpenCode Zen: تم بلوغ الحد اليومي أو يتطلب مفتاح OpenCode Console مجاني (opencode.ai/console). "
                    + "جرّب نموذجًا مجانيًا آخر مثل kilo-auto/free أو glm-4.7-flash (HEROES Cloudflare) أو أضف مفتاح OPENCODE_API_KEY.";
        }
        if (lc.contains("free_limit") || lc.contains("rate") || code == 429 || code == 402) {
            String w = extract(b, "Retry after ", "s");
            return "⏳ الحد المجاني للخدمة: انتظر " + (w.isEmpty() ? "ربع دقيقة" : w + " ثانية")
                    + " وحاول مجددًا. يمكنك التبديل فورًا إلى kilo-auto/free أو glm-4.7-flash أو إضافة مفتاح مجاني في المصادر.";
        }
        if (code == 401 || code == 403) {
            return "🔑 هذا المصدر يحتاج مفتاح API مجاني — افتح قسم «المصادر» أو إعدادات HEROES وأضف مفتاحك.";
        }
        if (code == 404) return "🔍 المسار أو النموذج غير موجود في هذا المصدر — حدّث كتالوج HEROES أو تحقق من اسم النموذج.";
        if (code >= 500) return "🛠 خادم المصدر مشغول مؤقتًا (" + code + ") — حاول مجددًا لاحقًا.";
        return "HTTP " + code + " — " + trim(b);
    }

    private static String extract(String s, String start, String end) {
        try {
            int i = s.indexOf(start);
            if (i < 0) return "";
            int j = i + start.length();
            StringBuilder n = new StringBuilder();
            while (j < s.length() && Character.isDigit(s.charAt(j))) { n.append(s.charAt(j)); j++; }
            return n.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static String trim(String s) {
        if (s == null) return "لا توجد تفاصيل";
        s = s.trim();
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }

    private static String read(InputStream is) throws Exception {
        if (is == null) return "";
        char[] buf = new char[8192];
        java.io.Reader reader = new java.io.InputStreamReader(is, StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder();
        int n;
        while ((n = reader.read(buf)) > 0) {
            markAlive();
            sb.append(buf, 0, n);
        }
        is.close();
        return sb.toString();
    }
}
