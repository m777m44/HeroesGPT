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
    private static final String K_PENDING_REDIRECT = "plg_pending_redirect";

    private OAuthClient() { }

    // ---- storage ----

    public static String token(Context c, String pluginId) {
        if (PluginCatalog.isGoogle(pluginId)) return GoogleTokenStore.read(c, pluginId, "token");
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
        } else if (PluginCatalog.isGoogle(pluginId)) {
            GoogleTokenStore.write(c, pluginId, token, refresh);
            Stores.setSetting(c, "plg_" + pluginId + "_user", user == null ? "" : user);
        } else {
            Stores.setSetting(c, "plg_" + pluginId + "_token", token);
            Stores.setSetting(c, "plg_" + pluginId + "_user", user == null ? "" : user);
            Stores.setSetting(c, "plg_" + pluginId + "_refresh", refresh == null ? "" : refresh);
        }
    }

    /** v32: a token that came from the phone's Google account list (no client ID, no refresh token). */
    public static void saveNativeToken(Context c, String pluginId, String token, String user) {
        saveToken(c, pluginId, token, user, "");
        Stores.setSetting(c, "plg_" + pluginId + "_native", "1");
    }

    static boolean isNative(Context c, String pluginId) {
        return "1".equals(Stores.setting(c, "plg_" + pluginId + "_native"));
    }

    public static void disconnect(Context c, String pluginId) {
        saveToken(c, pluginId, "", "", "");
        if (PluginCatalog.isGoogle(pluginId)) {
            boolean wasNative = isNative(c, pluginId);
            Stores.setSetting(c, "plg_" + pluginId + "_native", "");
            // Forget the chosen account only when no other Google service still uses it.
            boolean othersLeft = false;
            for (PluginCatalog.Plugin other : PluginCatalog.all()) {
                if (PluginCatalog.isGoogle(other.id) && isNative(c, other.id) && isConnected(c, other.id)) othersLeft = true;
            }
            if (wasNative && !othersLeft) GoogleAuth.forgetAccount(c);
        }
        if ("github".equals(pluginId)) {
            Stores.setSetting(c, "gh_repo", "");
            Stores.setSetting(c, "plg_repo_ctx", "");
            Stores.setSetting(c, "plg_repo_mode", "");
        }
    }

    // ---- v30: API calls with the stored token ----

    public static String refreshToken(Context c, String pluginId) {
        if (PluginCatalog.isGoogle(pluginId)) return GoogleTokenStore.read(c, pluginId, "refresh");
        return "github".equals(pluginId) ? "" : Stores.setting(c, "plg_" + pluginId + "_refresh");
    }

    /**
     * Trades the stored refresh token for a new access token.
     *
     * @return true when a new access token was saved
     */
    public static boolean refresh(Context c, PluginCatalog.Plugin p) {
        try {
            String refresh = refreshToken(c, p.id);
            if (refresh.isEmpty() && PluginCatalog.isGoogle(p.id)) {
                // v32: Google hands a new token for an approved service without any screen.
                String fresh = GoogleAuth.silentToken(c, p);
                if (fresh.isEmpty()) return false;
                saveNativeToken(c, p.id, fresh, user(c, p.id));
                return true;
            }
            if (refresh.isEmpty() || p.tokenUrl.isEmpty()) return false;
            Map<String, String> h = new LinkedHashMap<>();
            h.put("Accept", "application/json");
            Http r = request("POST", p.tokenUrl,
                    PluginCatalog.refreshForm(clientId(c, p.id), clientSecret(c, p.id), refresh), h);
            JSONObject o = parse(r);
            String token = o.optString("access_token");
            if (token.isEmpty()) return false;
            String next = o.optString("refresh_token");
            saveToken(c, p.id, token, user(c, p.id), next.isEmpty() ? refresh : next);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * One call to a connected service's own API with its stored token. The address is built by
     * {@link PluginCatalog#apiUrl}, so the token cannot be sent to another host. An expired
     * access token is renewed once for reads when the service can refresh it; writes are not replayed.
     *
     * @throws AuthException when the service is unknown or not connected
     */
    public static HttpKit.Response apiCall(Context c, String pluginId, String method, String path,
                                           String body, String contentType) throws Exception {
        PluginCatalog.Plugin p = PluginCatalog.byId(pluginId);
        if (p == null) throw new AuthException("Unknown service: " + pluginId);
        if (token(c, p.id).isEmpty()) {
            throw new AuthException(p.name + " is not connected. Connect it in the Plugins menu first.");
        }
        final String url;
        try {
            url = PluginCatalog.apiUrl(p.id, path);
        } catch (IllegalArgumentException e) {
            throw new AuthException(e.getMessage());
        }
        HttpKit.Response r = apiOnce(c, p, method, url, body, contentType);
        // Only replay safe reads. A failed write may have an uncertain outcome.
        if (r.code == 401 && ("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method))
                && refresh(c, p)) r = apiOnce(c, p, method, url, body, contentType);
        return r;
    }

    /** Fixed Drive upload endpoint; no automatic replay of a non-idempotent creation. */
    static HttpKit.Response googleDriveUpload(Context c, String body, String contentType) throws Exception {
        String token = token(c, "google_drive");
        if (token.isEmpty()) throw new AuthException("Google Drive is not connected.");
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + token);
        headers.put("Content-Type", contentType);
        headers.put("Accept", "application/json");
        return HttpKit.send("POST", "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id%2Cname%2CmimeType",
                headers, body.getBytes(StandardCharsets.UTF_8));
    }

    private static HttpKit.Response apiOnce(Context c, PluginCatalog.Plugin p, String method, String url,
                                            String body, String contentType) throws Exception {
        Map<String, String> h = new LinkedHashMap<>();
        for (String[] kv : PluginCatalog.defaultHeaders(p.id)) h.put(kv[0], kv[1]);
        String[] auth = PluginCatalog.authHeader(p.id, token(c, p.id));
        h.put(auth[0], auth[1]);
        byte[] bytes = null;
        if (body != null && !body.isEmpty()) {
            bytes = body.getBytes(StandardCharsets.UTF_8);
            h.put("Content-Type", contentType == null || contentType.isEmpty()
                    ? "application/json; charset=utf-8" : contentType);
        }
        return HttpKit.send(method, url, h, bytes);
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
        String[] auth = PluginCatalog.authHeader(p.id, token);
        h.put(auth[0], auth[1]);
        h.put("Accept", "application/json");
        if ("github".equals(p.id)) h.put("Accept", "application/vnd.github+json");
        if ("figma".equals(p.id)) {
            // A Figma personal access token goes in its own header; Bearer is for OAuth tokens only.
            h.remove("Authorization");
            h.put("X-Figma-Token", token);
        }
        if ("notion".equals(p.id)) h.put("Notion-Version", "2022-06-28");
        if ("GRAPHQL".equals(method)) return verifyGraphql(p, url, h);
        Http r = "POST".equals(method) ? request("POST", url, null, h) : request("GET", url, null, h);
        if (r.code == 401 || r.code == 403) {
            throw new AuthException("The service rejected this token (HTTP " + r.code + ").");
        }
        if (r.code < 200 || r.code >= 300) {
            throw new AuthException("The service answered HTTP " + r.code + ".");
        }
        String raw = r.body == null ? "" : r.body.trim();
        if (raw.startsWith("[")) {
            // Some services answer with a list (Render owners, Supabase projects).
            Object v = MiniJson.path(MiniJson.parse(raw), p.userPath);
            return v == null || String.valueOf(v).isEmpty() ? "connected" : String.valueOf(v);
        }
        JSONObject o = new JSONObject(raw.isEmpty() ? "{}" : raw);
        if (o.has("success") && !o.optBoolean("success", true)) {
            throw new AuthException("The service rejected this token.");
        }
        if (o.has("ok") && !o.optBoolean("ok", true)) {
            throw new AuthException("The service rejected this token: " + o.optString("error", "unknown"));
        }
        String name = path(o, p.userPath);
        return name.isEmpty() ? "connected" : name;
    }

    /**
     * v31: the check call of a GraphQL-only service. {@code spec} is "endpoint query".
     */
    private static String verifyGraphql(PluginCatalog.Plugin p, String spec, Map<String, String> h) throws Exception {
        int sp = spec.indexOf(' ');
        String endpoint = sp < 0 ? spec : spec.substring(0, sp);
        String query = sp < 0 ? "" : spec.substring(sp + 1);
        try {
            return DeployApi.graphqlWho(endpoint, query, h, p.userPath);
        } catch (DeployApi.DeployException e) {
            throw new AuthException(e.getMessage());
        }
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
        // The token exchange must name the same redirect address as the authorize page.
        String redirect = PluginCatalog.redirectFor(p);
        Stores.setSetting(c, K_PENDING_REDIRECT, redirect);
        return PluginCatalog.authorizeUrl(p, clientId, state, PluginCatalog.challenge(verifier), redirect);
    }

    /**
     * Finishes the sign-in from the redirect the browser sent back.
     *
     * @return the connected plugin
     * @throws AuthException with a message for the user when anything does not match
     */
    public static PluginCatalog.Plugin finishPkce(Context c, Uri redirect) throws Exception {
        Map<String, String> q = PluginCatalog.parseRedirect(redirect == null ? null : redirect.toString());
        String pluginId = Stores.setting(c, K_PENDING_PLUGIN);
        String state = Stores.setting(c, K_PENDING_STATE);
        String verifier = Stores.setting(c, K_PENDING_VERIFIER);
        String sentRedirect = Stores.setting(c, K_PENDING_REDIRECT);
        if (sentRedirect.isEmpty()) sentRedirect = PluginCatalog.REDIRECT_URI;
        Stores.setSetting(c, K_PENDING_REDIRECT, "");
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
        String token;
        JSONObject o;
        Http r = new Http();
        if ((code == null || code.isEmpty()) && q.containsKey("access_token")) {
            // Implicit grant: the service put the token itself in the address fragment.
            o = new JSONObject();
            token = q.get("access_token");
        } else {
            if (code == null || code.isEmpty()) throw new AuthException("The service sent no code.");
            Map<String, String> h = new LinkedHashMap<>();
            h.put("Accept", "application/json");
            String secret = clientSecret(c, p.id);
            if ("supabase".equals(p.id) && !secret.isEmpty()) {
                // Supabase reads the client credentials from HTTP Basic.
                h.put("Authorization", "Basic " + android.util.Base64.encodeToString(
                        (clientId(c, p.id) + ":" + secret).getBytes(StandardCharsets.UTF_8),
                        android.util.Base64.NO_WRAP));
            }
            r = request("POST", p.tokenUrl,
                    PluginCatalog.tokenForm(sentRedirect, clientId(c, p.id), secret, code, verifier), h);
            o = parse(r);
            token = o.optString("access_token");
        }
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
        HttpURLConnection con = NetRoute.open(new URL(url));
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
