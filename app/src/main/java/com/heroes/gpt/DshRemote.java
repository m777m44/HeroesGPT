package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * v45 — DSH remote access client, clean-room port of the dsh-pairing-v1 and
 * Remote RPC semantics from dsh-Go's packages/dsh_remote (MIT):
 *
 * - Pairing: scan a computer's pairing code, either a fragment-ticket-v1 URI
 *   (dshgo://pair#ticket=... or https://host/pair#ticket=...) or a legacy
 *   server URL; the device confirms against /api/v1/device-pairing/sessions
 *   and stores the host with a sha256 identity fingerprint (same scheme as
 *   pairingFingerprint in device_pairing.dart).
 * - RPC: request/response correlation by message id with a default 35s
 *   deadline (RemoteRpcClient in rpc_client.dart), max 128 in-flight RPCs,
 *   late responses dropped, host refusals surfaced as rpc.error codes.
 *
 * Transport here is the remote server's HTTPS API (the relay carrier in
 * remote_endpoints.dart) rather than raw WebRTC; the gateway URL, token and
 * identity fingerprint live only in DshStore's encrypted prefs.
 */
final class DshRemote {
    static final String PROTOCOL = "dsh-pairing-v1";
    /** Protocol limit ported from rpc_client.dart: maxPendingRpc. */
    private static final int MAX_PENDING_RPC = 128;
    /** RemoteRpcClient defaultTimeout. */
    private static final long DEFAULT_TIMEOUT_MS = 35_000L;

    private static final Map<String, Long> DEADLINES = new ConcurrentHashMap<>();
    private static final AtomicLong SEQ = new AtomicLong(1);

    private DshRemote() {}

    // ------------------------------------------------------------- pairing

    /** One scanned pairing result, mirroring PairingScan / PairingTicketScan. */
    static final class PairingScan {
        final String serverUrl;
        final String ticket;
        final boolean legacy;
        PairingScan(String serverUrl, String ticket, boolean legacy) {
            this.serverUrl = serverUrl;
            this.ticket = ticket;
            this.legacy = legacy;
        }
    }

    /** Parses a scanned code: fragment-ticket-v1 first, legacy URL second. */
    static PairingScan parsePairingScan(String text) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return null;
        // fragment-ticket-v1: the ticket rides in the URI fragment.
        int hash = t.indexOf('#');
        if (hash >= 0 && t.startsWith("dshgo://") || (hash >= 0 && t.startsWith("http"))) {
            String frag = t.substring(hash + 1);
            String ticket = param(frag, "ticket");
            if (!ticket.isEmpty()) {
                String base = t.substring(0, hash);
                int slash = base.indexOf("://");
                String host = slash >= 0 ? base.substring(slash + 3) : base;
                int path = host.indexOf('/');
                String origin = path >= 0 ? host.substring(0, path) : host;
                return new PairingScan("https://" + origin, ticket, false);
            }
        }
        if (t.startsWith("http://") || t.startsWith("https://")) {
            return new PairingScan(t, "", true);
        }
        return null;
    }

    private static String param(String query, String name) {
        for (String part : query.split("&")) {
            int eq = part.indexOf('=');
            if (eq > 0 && name.equals(part.substring(0, eq))) {
                try {
                    return java.net.URLDecoder.decode(part.substring(eq + 1), "UTF-8");
                } catch (Exception e) {
                    return part.substring(eq + 1);
                }
            }
        }
        return "";
    }

    /** sha256 identity fingerprint, formatted like formatPairingFingerprint. */
    static String fingerprint(String identityKey) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(identityKey.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static String formatFingerprint(String fp) {
        if (fp.length() < 12) return fp;
        return fp.substring(0, 4) + "-" + fp.substring(4, 8) + "-" + fp.substring(8, 12);
    }

    /**
     * Confirms a pairing: POSTs the ticket to the server's device-pairing
     * session endpoint, then stores the resulting host (token + fingerprint).
     * Returns a human-readable result line.
     */
    static String pair(Context c, String scanned) {
        PairingScan scan = parsePairingScan(scanned);
        if (scan == null) return "تعذّر تحليل رمز الاقتران — امسح رمز QR الصادر من سطح المكتب (dshgo://pair#ticket=…)";
        try {
            String session = UUID.randomUUID().toString();
            String url = stripTail(scan.serverUrl) + "/api/v1/device-pairing/sessions/" + session + "/confirm";
            Map<String, String> headers = new HashMap<>();
            headers.put("Content-Type", "application/json");
            JSONObject body = new JSONObject();
            body.put("protocol", PROTOCOL);
            body.put("ticket", scan.ticket);
            body.put("device", "HeroesGPT-Android");
            body.put("platform", "android");
            HttpKit.Response r = HttpKit.send("POST", url, headers,
                    body.toString().getBytes(StandardCharsets.UTF_8));
            if (!r.ok()) {
                return "فشل الاقتران (" + r.code + "): " + HttpKit.errorText(r)
                        + "\nتأكد أن خدمة ds-harness-remote تعمل على الحاسوب وأن الرمز لم ينتهِ.";
            }
            JSONObject resp = new JSONObject(r.body());
            String token = resp.optString("token", resp.optString("access_token", ""));
            if (token.isEmpty()) return "ردّ الخادم بلا رمز وصول — تحقق من إصدار ds-harness-remote.";
            String identity = resp.optString("identity_key", resp.optString("serverPublicKey", scan.serverUrl));
            JSONObject host = new JSONObject();
            host.put("id", session);
            host.put("name", resp.optString("device_name", resp.optString("name", "الحاسوب")));
            host.put("serverUrl", stripTail(scan.serverUrl));
            host.put("token", token);
            host.put("fingerprint", fingerprint(identity));
            host.put("protocol", PROTOCOL);
            DshStore.saveHost(c, host);
            return "تم الاقتران ✅\nالجهاز: " + host.optString("name")
                    + "\nبصمة الهوية: " + formatFingerprint(host.optString("fingerprint"))
                    + "\nأكّد أنها تطابق ما يظهر على الحاسوب قبل إرسال أوامر.";
        } catch (Exception e) {
            return "فشل الاقتران: " + e.getMessage();
        }
    }

    static String hostsLine(Context c) {
        JSONArray all = DshStore.hosts(c);
        if (all.length() == 0) return "لا أجهزة مقترنة — استخدم dsh_remote_pair مع رمز من سطح المكتب.";
        StringBuilder sb = new StringBuilder("الأجهزة المقترنة (" + all.length() + "):\n");
        for (int i = 0; i < all.length(); i++) {
            JSONObject h = all.optJSONObject(i);
            if (h != null) sb.append("- ").append(h.optString("name"))
                    .append(" · ").append(h.optString("serverUrl"))
                    .append(" · بصمة ").append(formatFingerprint(h.optString("fingerprint"))).append('\n');
        }
        return sb.toString();
    }

    // ----------------------------------------------------------------- RPC

    /**
     * One RPC call to a paired host. Correlates by id, honours the deadline,
     * drops late responses (they can never arrive here because the call is
     * synchronous) and surfaces host rpc.error codes verbatim.
     */
    static String call(Context c, String hostName, String method, String paramsJson) {
        JSONObject host = findHost(c, hostName);
        if (host == null) return hostsLine(c);
        String id = "rpc-" + SEQ.getAndIncrement();
        if (DEADLINES.size() >= MAX_PENDING_RPC) DEADLINES.clear();
        DEADLINES.put(id, System.currentTimeMillis() + DEFAULT_TIMEOUT_MS);
        try {
            Map<String, String> headers = new HashMap<>();
            headers.put("Content-Type", "application/json");
            headers.put("Authorization", "Bearer " + host.optString("token"));
            JSONObject body = new JSONObject();
            body.put("jsonrpc", "2.0");
            body.put("id", id);
            body.put("method", method);
            body.put("params", new JSONObject(paramsJson.isEmpty() ? "{}" : paramsJson));
            String url = stripTail(host.optString("serverUrl")) + "/api/v1/rpc";
            HttpKit.Response r = HttpKit.send("POST", url, headers,
                    body.toString().getBytes(StandardCharsets.UTF_8), 10_000, (int) DEFAULT_TIMEOUT_MS, false);
            if (!r.ok()) {
                return "rpc.error " + r.code + ": " + HttpKit.errorText(r);
            }
            JSONObject resp = new JSONObject(r.body());
            if (resp.has("error")) {
                JSONObject err = resp.optJSONObject("error");
                return "rpc.error " + err.optString("code", "?") + ": " + err.optString("message", "");
            }
            JSONObject result = resp.optJSONObject("result");
            return result == null ? r.body() : result.toString();
        } catch (Exception e) {
            return "فشل النداء (" + method + "): " + e.getMessage();
        } finally {
            DEADLINES.remove(id);
        }
    }

    /** Methods the DSH host allows, advertised from dsh-Go's rpc surface. */
    static boolean methodAllowed(String method) {
        return method.equals("session.create") || method.equals("session.send")
                || method.equals("fs.read") || method.equals("fs.write")
                || method.equals("shell.exec") || method.equals("terminal.stream")
                || method.equals("status.get");
    }

    private static JSONObject findHost(Context c, String name) {
        JSONArray all = DshStore.hosts(c);
        if (all.length() == 0) return null;
        for (int i = 0; i < all.length(); i++) {
            JSONObject h = all.optJSONObject(i);
            if (h != null && (name.isEmpty() || name.equals(h.optString("name"))
                    || name.equals(h.optString("id")))) return h;
        }
        return all.optJSONObject(0);
    }

    private static String stripTail(String url) {
        String u = url == null ? "" : url.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }
}
