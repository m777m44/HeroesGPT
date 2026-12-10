package com.heroes.gpt;

import android.content.Context;
import android.net.Uri;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * v28 — sign-in and token storage for the Plugins menu.
 *
 * Network calls block; call them off the UI thread. Tokens live in the app's private settings
 * store, next to the GitHub token the app already kept there (GitHub keeps its old keys
 * {@code gh_token} / {@code gh_login} so the existing commit and APK pipeline sees the login).
 */
public final class OAuthClient {

    /** A plain HTTP answer. */
    public static final class Http {
        public int code;
        public String body = "";
    }

    /** Raised with a message that can be shown to the user. */
    public static final class AuthException extends Exception {
        public AuthException(String message) { super(message); }
    }

    private static final String K_PENDING_PLUGIN = "plg_pending_plugin";
    private static final String K_PENDING_STATE = "plg_pending_state";
    private static final String K_PENDING_VERIFIER = "plg_pending_verifier";

    private OAuthClient() { }

    // ---- storage ----

    public static String token(Context c, String pluginId) {
        return Stores.setting(c, "github".equals(pluginId) ? "gh_token" : "plg_" + pluginId + "_token");
    }

    public static String user(Context c, String pluginId) {
        return Stores.setting(c, "github".equals(pluginId) ? "gh_login" : "plg_" + pluginId + "_user");
    }

    public static String clientId(Context c, String pluginId) {
        return Stores.setting(c, "plg_" + pluginId + "_client");
    }

    public static String clientSecret(Context c, String pluginId) {
        return Stores.setting(c, "plg_" + pluginId + "_secret");
    }

    public static void saveClient(Context c, String pluginId, String clientId, String secret) {
        Stores.setSetting(c, "plg_" + pluginId + "_client", clientId == null ? "" : clientId.trim());
        Stores.setSetting(c, "plg_" + pluginId + "_secret", secret == null ? "" : secret.trim());
    }

    public static boolean isConnected(Context c, String pluginId) {
        return !token(c, pluginId).isEmpty();
    }

    public static void saveToken(Context c, String pluginId, String token, String user, String refresh) {
        if ("github".equals(pluginId)) {
            Stores.setSetting(c, "gh_token", token);
            Stores.setSetting(c, "gh_login", user == null ? "" : user);
        } else {
            Stores.setSetting(c, "plg_" + pluginId + "_token", token);
            Stores.setSetting(c, "plg_" + pluginId + "_user", user == null ? "" : user);
            Stores.setSetting(c, "plg_" + pluginId + "_refresh", refresh == null ? "" : refresh);
        }
    }

    public static void disconnect(Context c, String pluginId) {
        saveToken(c, pluginId, "", "", "");
        if ("github".equals(pluginId)) {
            Stores.setSetting(c, "gh_repo", "");
            Stores.setSetting(c, "plg_repo_ctx", "");
            Stores.setSetting(c, "plg_repo_mode", "");
        }
    }

    // ---- who does this token belong to ----

    /**
     * Asks the service who the token belongs to.
     *
     * @return the account name; "" when the service has no such call
     * @throws AuthException when the service rejects the token
     */
    public static String verify(PluginCatalog.Plugin p, String token) throws Exception {
        if (p.verify.isEmpty()) return "";
        int sp = p.verify.indexOf(' ');
        String method = p.verify.substring(0, sp);
        String url = p.verify.substring(sp + 1);
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Authorization", "Bearer " + token);
        h.put("Accept", "application/json");
        if ("github".equals(p.id)) h.put("Accept", "application/vnd.github+json");
        if ("figma".equals(p.id)) {
            // A Figma personal access token goes in its own header; Bearer is for OAuth tokens only.
            h.remove("Authorization");
            h.put("X-Figma-Token", token);
        }
        if ("notion".equals(p.id)) h.put("Notion-Version", "2022-06-28");
        Http r = "POST".equals(method) ? request("POST", url, null, h) : request("GET", url, null, h);
        if (r.code == 401 || r.code == 403) {
            throw new AuthException("The service rejected this token (HTTP " + r.code + ").");
        }
        if (r.code < 200 || r.code >= 300) {
            throw new AuthException("The service answered HTTP " + r.code + ".");
        }
        JSONObject o = new JSONObject(r.body.isEmpty() ? "{}" : r.body);
        if (o.has("ok") && !o.optBoolean("ok", true)) {
            throw new AuthException("The service rejected this token: " + o.optString("error", "unknown"));
        }
        String name = path(o, p.userPath);
        return name.isEmpty() ? "connected" : name;
    }

    /** Reads a dot path such as {@code user.username}; "" when it is missing. */
    static String path(JSONObject o, String dotPath) {
        if (o == null || dotPath == null || dotPath.isEmpty()) return "";
        String[] parts = dotPath.split("\\.");
        JSONObject cur = o;
        for (int i = 0; i < parts.length - 1; i++) {
            cur = cur.optJSONObject(parts[i]);
            if (cur == null) return "";
        }
        return cur.optString(parts[parts.length - 1], "");
    }

    // ---- OAuth 2.0 device flow (GitHub) ----

    /** Step 1: asks for a device code. The answer has device_code, user_code, verification_uri, interval. */
    public static JSONObject deviceStart(PluginCatalog.Plugin p, String clientId) throws Exception {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Accept", "application/json");
        Http r = request("POST", p.authUrl,
                "client_id=" + PluginCatalog.enc(clientId) + "&scope=" + PluginCatalog.enc(p.scopes), h);
        JSONObject o = parse(r);
        if (o.optString("device_code").isEmpty()) {
            String err = o.optString("error_description", o.optString("error", "HTTP " + r.code));
            throw new AuthException("Could not start the sign-in: " + err
                    + ". Check the client ID and that Device Flow is enabled for it.");
        }
        return o;
    }

    /**
     * Step 2: one poll.
     *
     * @return the access token, or null while the user has not confirmed yet
     * @throws AuthException when the code expired or the user refused
     */
    public static String devicePoll(PluginCatalog.Plugin p, String clientId, String deviceCode,
                                    int[] intervalSeconds) throws Exception {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Accept", "application/json");
        Http r = request("POST", p.tokenUrl,
                "client_id=" + PluginCatalog.enc(clientId)
                        + "&device_code=" + PluginCatalog.enc(deviceCode)
                        + "&grant_type=" + PluginCatalog.enc("urn:ietf:params:oauth:grant-type:device_code"), h);
        JSONObject o = parse(r);
        String token = o.optString("access_token");
        if (!token.isEmpty()) return token;
        String err = o.optString("error");
        if ("authorization_pending".equals(err)) return null;
        if ("slow_down".equals(err)) {
            if (intervalSeconds != null) intervalSeconds[0] += 5;
            return null;
        }
        if ("expired_token".equals(err)) throw new AuthException("The code expired. Start again.");
        if ("access_denied".equals(err)) throw new AuthException("The sign-in was cancelled on the service page.");
        throw new AuthException(o.optString("error_description", err.isEmpty() ? "HTTP " + r.code : err));
    }

    // ---- OAuth 2.0 authorization code with PKCE ----

    /** Remembers the pending sign-in and returns the browser URL to open. */
    public static String beginPkce(Context c, PluginCatalog.Plugin p, String clientId) {
        String verifier = PluginCatalog.newVerifier();
        String state = PluginCatalog.newVerifier().substring(0, 22);
        Stores.setSetting(c, K_PENDING_PLUGIN, p.id);
        Stores.setSetting(c, K_PENDING_STATE, state);
        Stores.setSetting(c, K_PENDING_VERIFIER, verifier);
        return PluginCatalog.authorizeUrl(p, clientId, state, PluginCatalog.challenge(verifier));
    }

    /**
     * Finishes the sign-in from the redirect the browser sent back.
     *
     * @return the connected plugin
     * @throws AuthException with a message for the user when anything does not match
     */
    public static PluginCatalog.Plugin finishPkce(Context c, Uri redirect) throws Exception {
        Map<String, String> q = PluginCatalog.parseQuery(redirect == null ? null : redirect.toString());
        String pluginId = Stores.setting(c, K_PENDING_PLUGIN);
        String state = Stores.setting(c, K_PENDING_STATE);
        String verifier = Stores.setting(c, K_PENDING_VERIFIER);
        // One use only, whatever happens next.
        Stores.setSetting(c, K_PENDING_PLUGIN, "");
        Stores.setSetting(c, K_PENDING_STATE, "");
        Stores.setSetting(c, K_PENDING_VERIFIER, "");

        PluginCatalog.Plugin p = PluginCatalog.byId(pluginId);
        if (p == null || state.isEmpty() || verifier.isEmpty()) {
            throw new AuthException("No sign-in is in progress.");
        }
        if (q.containsKey("error")) {
            throw new AuthException("The service refused: "
                    + q.get("error") + (q.containsKey("error_description") ? " — " + q.get("error_description") : ""));
        }
        if (!state.equals(q.get("state"))) {
            throw new AuthException("The answer does not belong to this sign-in (state mismatch).");
        }
        String code = q.get("code");
        if (code == null || code.isEmpty()) throw new AuthException("The service sent no code.");

        Map<String, String> h = new LinkedHashMap<>();
        h.put("Accept", "application/json");
        Http r = request("POST", p.tokenUrl,
                PluginCatalog.tokenForm(clientId(c, p.id), clientSecret(c, p.id), code, verifier), h);
        JSONObject o = parse(r);
        String token = o.optString("access_token");
        if (token.isEmpty()) {
            throw new AuthException("Token exchange failed: "
                    + o.optString("error_description", o.optString("error", "HTTP " + r.code)));
        }
        String user;
        try {
            user = verify(p, token);
        } catch (AuthException e) {
            throw e;
        } catch (Exception e) {
            user = "connected";
        }
        saveToken(c, p.id, token, user, o.optString("refresh_token"));
        return p;
    }

    /**
     * SHA-1 of the certificate this APK is signed with, as AA:BB:…; "" when it cannot be read.
     * Google asks for it when an OAuth client of type "Android" is registered.
     */
    public static String signingSha1(Context c) {
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            android.content.pm.Signature[] sigs;
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                android.content.pm.PackageInfo pi = pm.getPackageInfo(c.getPackageName(),
                        android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
                if (pi.signingInfo == null) return "";
                sigs = pi.signingInfo.hasMultipleSigners()
                        ? pi.signingInfo.getApkContentsSigners()
                        : pi.signingInfo.getSigningCertificateHistory();
            } else {
                @SuppressWarnings("deprecation")
                android.content.pm.PackageInfo pi = pm.getPackageInfo(c.getPackageName(),
                        android.content.pm.PackageManager.GET_SIGNATURES);
                sigs = pi.signatures;
            }
            if (sigs == null || sigs.length == 0) return "";
            byte[] d = java.security.MessageDigest.getInstance("SHA-1").digest(sigs[0].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < d.length; i++) {
                if (i > 0) sb.append(':');
                sb.append(String.format(java.util.Locale.US, "%02X", d[i] & 0xFF));
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    // ---- HTTP ----

    private static JSONObject parse(Http r) {
        try {
            return new JSONObject(r.body == null || r.body.isEmpty() ? "{}" : r.body);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static Http request(String method, String url, String form, Map<String, String> headers) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        try {
            con.setConnectTimeout(15000);
            con.setReadTimeout(20000);
            con.setRequestMethod(method);
            con.setInstanceFollowRedirects(false);
            con.setRequestProperty("User-Agent", "HeroesGPT-Android");
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    con.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            if ("POST".equals(method)) {
                con.setDoOutput(true);
                byte[] body = form == null ? new byte[0] : form.getBytes(StandardCharsets.UTF_8);
                if (form != null) {
                    con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                }
                con.setFixedLengthStreamingMode(body.length);
                try (OutputStream out = con.getOutputStream()) {
                    out.write(body);
                }
            }
            Http r = new Http();
            r.code = con.getResponseCode();
            InputStream in = r.code >= 400 ? con.getErrorStream() : con.getInputStream();
            if (in != null) {
                try (InputStream stream = in) {
                    ByteArrayOutputStream buf = new ByteArrayOutputStream();
                    byte[] chunk = new byte[8192];
                    int n;
                    while ((n = stream.read(chunk)) > 0 && buf.size() < 2_000_000) buf.write(chunk, 0, n);
                    r.body = new String(buf.toByteArray(), StandardCharsets.UTF_8);
                }
            }
            return r;
        } finally {
            con.disconnect();
        }
    }
}
