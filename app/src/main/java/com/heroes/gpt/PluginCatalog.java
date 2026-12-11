package com.heroes.gpt;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * v28 — the Plugins menu: which services can be connected and how each one signs in.
 *
 * Three sign-in paths exist, and a plugin lists the ones its service allows for a phone app:
 * <ul>
 *   <li>{@link #FLOW_DEVICE}: OAuth 2.0 device flow (GitHub) — a code is shown, the user confirms
 *       it on the service's own page.</li>
 *   <li>{@link #FLOW_PKCE}: OAuth 2.0 authorization code with PKCE and the redirect
 *       {@link #REDIRECT_URI}.</li>
 *   <li>{@link #FLOW_TOKEN}: the user pastes an access token made on the service's own page.</li>
 * </ul>
 * Both OAuth paths need a client ID registered with the service; the app does not ship one, the
 * user enters their own. Pure Java (no Android) so it is covered by JVM tests.
 */
public final class PluginCatalog {

    public static final String FLOW_DEVICE = "device";
    public static final String FLOW_PKCE = "pkce";
    public static final String FLOW_TOKEN = "token";

    /** Redirect of the authorization-code flow; declared in the manifest. */
    public static final String REDIRECT_URI = "com.heroes.gpt:/oauth2redirect";

    /**
     * v30: deep link that brings the browser tab back into the app. Used for every service
     * except Google, whose "Android" clients only accept a scheme equal to the package name.
     */
    public static final String REDIRECT_DEEP_LINK = "heroesgpt://oauth/callback";

    /** One connectable service. */
    public static final class Plugin {
        public final String id, name, glyph;
        public final int color;
        /** The OAuth flow this service allows for a phone app, or {@link #FLOW_TOKEN}. */
        public final String flow;
        public final String authUrl, tokenUrl, scopes;
        /** Page where the user creates a client ID / OAuth app. */
        public final String clientHelpUrl;
        /** Page where the user creates an access token. */
        public final String tokenHelpUrl;
        /**
         * "GET url" or "POST url" answering who the token belongs to; "" when there is none.
         * v31: "GRAPHQL url query" for a service that only speaks GraphQL.
         */
        public final String verify;
        /** Dot path of the display name inside the verify answer. */
        public final String userPath;
        public final String descEn, descAr;

        Plugin(String id, String name, String glyph, int color, String flow,
               String authUrl, String tokenUrl, String scopes,
               String clientHelpUrl, String tokenHelpUrl, String verify, String userPath,
               String descEn, String descAr) {
            this.id = id;
            this.name = name;
            this.glyph = glyph;
            this.color = color;
            this.flow = flow;
            this.authUrl = authUrl;
            this.tokenUrl = tokenUrl;
            this.scopes = scopes;
            this.clientHelpUrl = clientHelpUrl;
            this.tokenHelpUrl = tokenHelpUrl;
            this.verify = verify;
            this.userPath = userPath;
            this.descEn = descEn;
            this.descAr = descAr;
        }

        public boolean oauth() { return !FLOW_TOKEN.equals(flow); }
    }

    private static final String GOOGLE_AUTH = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String GOOGLE_TOKEN = "https://oauth2.googleapis.com/token";
    private static final String GOOGLE_CLIENTS = "https://console.cloud.google.com/apis/credentials";
    private static final String GOOGLE_USER = "GET https://www.googleapis.com/oauth2/v3/userinfo";

    private static final Plugin[] ALL = {
            new Plugin("github", "GitHub", "🐙", 0xFF8B949E, FLOW_DEVICE,
                    "https://github.com/login/device/code", "https://github.com/login/oauth/access_token",
                    "repo workflow read:user",
                    "https://github.com/settings/developers",
                    "https://github.com/settings/tokens/new?scopes=repo,workflow&description=HeroesGPT",
                    "GET https://api.github.com/user", "login",
                    "Repositories, files, commits and APK builds.",
                    "المستودعات والملفات والـ commits وبناء APK."),
            new Plugin("google_drive", "Google Drive", "📁", 0xFF34A853, FLOW_PKCE,
                    GOOGLE_AUTH, GOOGLE_TOKEN,
                    "openid email https://www.googleapis.com/auth/drive.file",
                    GOOGLE_CLIENTS, "https://developers.google.com/oauthplayground", GOOGLE_USER, "email",
                    "Files the app creates or opens in your Drive.",
                    "الملفات التي ينشئها التطبيق أو يفتحها في Drive."),
            new Plugin("gmail", "Gmail", "✉️", 0xFFEA4335, FLOW_PKCE,
                    GOOGLE_AUTH, GOOGLE_TOKEN,
                    "openid email https://www.googleapis.com/auth/gmail.readonly",
                    GOOGLE_CLIENTS, "https://developers.google.com/oauthplayground", GOOGLE_USER, "email",
                    "Read-only access to your mail.",
                    "وصول للقراءة فقط إلى بريدك."),
            new Plugin("google_calendar", "Google Calendar", "📅", 0xFF4285F4, FLOW_PKCE,
                    GOOGLE_AUTH, GOOGLE_TOKEN,
                    "openid email https://www.googleapis.com/auth/calendar.readonly",
                    GOOGLE_CLIENTS, "https://developers.google.com/oauthplayground", GOOGLE_USER, "email",
                    "Read-only access to your calendar.",
                    "وصول للقراءة فقط إلى تقويمك."),
            new Plugin("discord", "Discord", "🎮", 0xFF5865F2, FLOW_PKCE,
                    "https://discord.com/oauth2/authorize", "https://discord.com/api/oauth2/token",
                    "identify guilds",
                    "https://discord.com/developers/applications", "https://discord.com/developers/applications",
                    "GET https://discord.com/api/users/@me", "username",
                    "Your Discord identity and servers.",
                    "هويتك في Discord وخوادمك."),
            new Plugin("gitlab", "GitLab", "🦊", 0xFFFC6D26, FLOW_PKCE,
                    "https://gitlab.com/oauth/authorize", "https://gitlab.com/oauth/token",
                    "read_user api",
                    "https://gitlab.com/-/user_settings/applications",
                    "https://gitlab.com/-/user_settings/personal_access_tokens",
                    "GET https://gitlab.com/api/v4/user", "username",
                    "Projects and repositories on GitLab.",
                    "المشاريع والمستودعات على GitLab."),
            new Plugin("dropbox", "Dropbox", "📦", 0xFF0061FF, FLOW_PKCE,
                    "https://www.dropbox.com/oauth2/authorize", "https://api.dropboxapi.com/oauth2/token",
                    "account_info.read files.metadata.read",
                    "https://www.dropbox.com/developers/apps", "https://www.dropbox.com/developers/apps",
                    "POST https://api.dropboxapi.com/2/users/get_current_account", "name.display_name",
                    "Files in your Dropbox.",
                    "ملفاتك في Dropbox."),
            new Plugin("figma", "Figma", "🎨", 0xFFA259FF, FLOW_TOKEN, "", "", "",
                    "https://www.figma.com/developers/apps", "https://www.figma.com/settings",
                    "GET https://api.figma.com/v1/me", "handle",
                    "Design files and components.",
                    "ملفات التصميم والمكوّنات."),
            new Plugin("notion", "Notion", "📝", 0xFFB8B8B8, FLOW_TOKEN, "", "", "",
                    "https://www.notion.so/my-integrations", "https://www.notion.so/my-integrations",
                    "GET https://api.notion.com/v1/users/me", "name",
                    "Pages and databases shared with your integration.",
                    "الصفحات وقواعد البيانات المشاركة مع تكاملك."),
            new Plugin("slack", "Slack", "💬", 0xFFE01E5A, FLOW_TOKEN, "", "", "",
                    "https://api.slack.com/apps", "https://api.slack.com/apps",
                    "GET https://slack.com/api/auth.test", "user",
                    "Channels and messages of your workspace.",
                    "قنوات ورسائل مساحة عملك."),
            new Plugin("linear", "Linear", "📐", 0xFF5E6AD2, FLOW_TOKEN, "", "", "",
                    "https://linear.app/settings/api", "https://linear.app/settings/api",
                    "", "",
                    "Issues and projects.",
                    "المهام والمشاريع."),
            new Plugin("netlify", "Netlify", "◆", 0xFF32E6E2, FLOW_PKCE,
                    "https://app.netlify.com/authorize", "https://api.netlify.com/oauth/token",
                    "",
                    "https://app.netlify.com/user/applications",
                    "https://app.netlify.com/user/applications#personal-access-tokens",
                    "GET https://api.netlify.com/api/v1/user", "email",
                    "Deploy web projects to a live Netlify site.",
                    "نشر مشاريع الويب على موقع Netlify حي."),
            new Plugin("cloudflare", "Cloudflare", "☁️", 0xFFF38020, FLOW_TOKEN, "", "", "",
                    "https://dash.cloudflare.com/profile/api-tokens",
                    "https://dash.cloudflare.com/profile/api-tokens",
                    "GET https://api.cloudflare.com/client/v4/user/tokens/verify", "result.status",
                    "Workers, Pages projects and R2 buckets.",
                    "Workers ومشاريع Pages وحاويات R2."),
            new Plugin("render", "Render", "🚀", 0xFF7B61FF, FLOW_TOKEN, "", "", "",
                    "https://dashboard.render.com/u/settings#api-keys",
                    "https://dashboard.render.com/u/settings#api-keys",
                    "GET https://api.render.com/v1/owners?limit=1", "0.owner.name",
                    "Static sites and web services built from a GitHub repository.",
                    "مواقع ثابتة وخدمات ويب تُبنى من مستودع GitHub."),
            new Plugin("railway", "Railway", "🚂", 0xFF9B4DCA, FLOW_TOKEN, "", "", "",
                    "https://railway.com/account/tokens",
                    "https://railway.com/account/tokens",
                    "GRAPHQL https://backboard.railway.com/graphql/v2 query { me { name email } }", "data.me.email",
                    "Services built and hosted from a GitHub repository.",
                    "خدمات تُبنى وتُستضاف من مستودع GitHub."),
            new Plugin("supabase", "Supabase", "⚡", 0xFF3ECF8E, FLOW_PKCE,
                    "https://api.supabase.com/v1/oauth/authorize", "https://api.supabase.com/v1/oauth/token",
                    "",
                    "https://supabase.com/dashboard/org/_/apps",
                    "https://supabase.com/dashboard/account/tokens",
                    "GET https://api.supabase.com/v1/projects", "0.name",
                    "Projects, SQL and Edge Functions.",
                    "المشاريع و SQL و Edge Functions."),
            new Plugin("elevenlabs", "ElevenLabs", "🔊", 0xFFB0B0B0, FLOW_TOKEN, "", "", "",
                    "https://elevenlabs.io/app/settings/api-keys",
                    "https://elevenlabs.io/app/settings/api-keys",
                    "GET https://api.elevenlabs.io/v1/user", "subscription.tier",
                    "Voices and text to speech.",
                    "الأصوات وتحويل النص إلى كلام."),
            new Plugin("canva", "Canva", "🖌️", 0xFF00C4CC, FLOW_TOKEN, "", "", "",
                    "https://www.canva.com/developers/", "https://www.canva.com/developers/",
                    "GET https://api.canva.com/rest/v1/users/me/profile", "profile.display_name",
                    "Designs in your Canva account.",
                    "التصاميم في حسابك على Canva."),
            new Plugin("linkedin", "LinkedIn", "💼", 0xFF0A66C2, FLOW_TOKEN, "", "", "",
                    "https://www.linkedin.com/developers/apps", "https://www.linkedin.com/developers/tools/oauth",
                    "GET https://api.linkedin.com/v2/userinfo", "name",
                    "Your LinkedIn profile.",
                    "ملفك الشخصي على LinkedIn."),
    };

    private PluginCatalog() { }

    public static Plugin[] all() { return ALL; }

    public static Plugin byId(String id) {
        if (id == null) return null;
        for (Plugin p : ALL) if (p.id.equals(id)) return p;
        return null;
    }

    // ---- v30: redirects, API bases and auth headers ----

    /** The redirect address registered for a service. */
    /**
     * v32: Google services sign in through the phone's own account list (Google Play services),
     * with no client ID typed by the user.
     */
    public static boolean isGoogle(String id) {
        return "google_drive".equals(id) || "gmail".equals(id) || "google_calendar".equals(id);
    }

    /** The scopes of a plugin, one per entry. */
    public static List<String> scopeList(Plugin p) {
        List<String> out = new ArrayList<>();
        if (p == null || p.scopes == null) return out;
        for (String s : p.scopes.trim().split("\\s+")) if (!s.isEmpty()) out.add(s);
        return out;
    }

    public static String redirectFor(Plugin p) {
        if (p != null && p.authUrl.contains("accounts.google.com")) return REDIRECT_URI;
        return REDIRECT_DEEP_LINK;
    }

    /** True when a redirect the app received is one of its own two addresses. */
    public static boolean isOwnRedirect(String uri) {
        if (uri == null) return false;
        String u = uri.trim();
        String low = u.toLowerCase(java.util.Locale.US);
        return low.startsWith("heroesgpt://oauth/callback") || low.startsWith("com.heroes.gpt:/oauth2redirect");
    }

    /** Services with no sign-in page for third-party apps: an API key is the only way in. */
    public static boolean keyOnly(String id) {
        return "cloudflare".equals(id) || "render".equals(id) || "elevenlabs".equals(id) || "railway".equals(id);
    }

    /** Services the assistant can publish a project to. */
    public static boolean isDeployTarget(String id) {
        return "netlify".equals(id) || "cloudflare".equals(id) || "render".equals(id) || "supabase".equals(id)
                || "railway".equals(id);
    }

    /** Root of a service's REST API, "" for an unknown service. */
    public static String apiBase(String id) {
        if (id == null) return "";
        switch (id) {
            case "github": return "https://api.github.com";
            case "google_drive": return "https://www.googleapis.com/drive/v3";
            case "gmail": return "https://gmail.googleapis.com/gmail/v1";
            case "google_calendar": return "https://www.googleapis.com/calendar/v3";
            case "discord": return "https://discord.com/api/v10";
            case "gitlab": return "https://gitlab.com/api/v4";
            case "dropbox": return "https://api.dropboxapi.com/2";
            case "figma": return "https://api.figma.com/v1";
            case "notion": return "https://api.notion.com/v1";
            case "slack": return "https://slack.com/api";
            case "linear": return "https://api.linear.app";
            case "canva": return "https://api.canva.com/rest/v1";
            case "linkedin": return "https://api.linkedin.com/v2";
            case "netlify": return "https://api.netlify.com/api/v1";
            case "cloudflare": return "https://api.cloudflare.com/client/v4";
            case "render": return "https://api.render.com/v1";
            // GraphQL: every call is POST /v2 with {"query": …}.
            case "railway": return "https://backboard.railway.com/graphql";
            case "supabase": return "https://api.supabase.com/v1";
            case "elevenlabs": return "https://api.elevenlabs.io/v1";
            default: return "";
        }
    }

    /**
     * Full address of an API call for a service. The token of a service is only ever sent to
     * that service: a path may not name another host, climb with {@code ..} or carry control
     * characters.
     *
     * @throws IllegalArgumentException with the reason when the path is refused
     */
    public static String apiUrl(String id, String path) {
        String base = apiBase(id);
        if (base.isEmpty()) throw new IllegalArgumentException("Unknown service: " + id);
        String p = path == null ? "" : path.trim();
        for (int i = 0; i < p.length(); i++) {
            char ch = p.charAt(i);
            if (ch < 0x20 || ch == ' ' || ch == '\\') {
                throw new IllegalArgumentException("The path holds a character that is not allowed.");
            }
        }
        if (p.startsWith(base)) p = p.substring(base.length());
        String low = p.toLowerCase(java.util.Locale.US);
        int query = low.indexOf('?');
        String beforeQuery = query < 0 ? low : low.substring(0, query);
        if (beforeQuery.contains("://") || p.startsWith("//")) {
            throw new IllegalArgumentException("Only paths of " + base + " are allowed.");
        }
        String pathOnly = p;
        int q = pathOnly.indexOf('?');
        if (q >= 0) pathOnly = pathOnly.substring(0, q);
        for (String seg : pathOnly.split("/")) {
            if ("..".equals(seg) || "%2e%2e".equalsIgnoreCase(seg)) {
                throw new IllegalArgumentException("The path may not contain '..'.");
            }
        }
        if (!p.startsWith("/")) p = "/" + p;
        return base + p;
    }

    /** Name and value of the header that carries a service's token. */
    public static String[] authHeader(String id, String token) {
        String t = token == null ? "" : token.trim();
        if ("elevenlabs".equals(id)) return new String[]{"xi-api-key", t};
        if ("figma".equals(id) && t.startsWith("figd_")) return new String[]{"X-Figma-Token", t};
        if ("linear".equals(id) && t.startsWith("lin_api_")) return new String[]{"Authorization", t};
        return new String[]{"Authorization", "Bearer " + t};
    }

    /** Headers a service wants on every call, as name/value pairs. */
    public static String[][] defaultHeaders(String id) {
        if ("github".equals(id)) {
            return new String[][]{{"Accept", "application/vnd.github+json"}, {"X-GitHub-Api-Version", "2022-11-28"}};
        }
        if ("notion".equals(id)) {
            return new String[][]{{"Accept", "application/json"}, {"Notion-Version", "2022-06-28"}};
        }
        return new String[][]{{"Accept", "application/json"}};
    }

    // ---- PKCE ----

    private static final char[] B64URL =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_".toCharArray();

    /** Base64url without padding (RFC 7636 appendix A). */
    public static String base64Url(byte[] data) {
        StringBuilder sb = new StringBuilder((data.length * 4 + 2) / 3);
        int i = 0;
        while (i + 2 < data.length) {
            int v = ((data[i] & 0xFF) << 16) | ((data[i + 1] & 0xFF) << 8) | (data[i + 2] & 0xFF);
            sb.append(B64URL[(v >> 18) & 63]).append(B64URL[(v >> 12) & 63])
                    .append(B64URL[(v >> 6) & 63]).append(B64URL[v & 63]);
            i += 3;
        }
        int rest = data.length - i;
        if (rest == 1) {
            int v = (data[i] & 0xFF) << 16;
            sb.append(B64URL[(v >> 18) & 63]).append(B64URL[(v >> 12) & 63]);
        } else if (rest == 2) {
            int v = ((data[i] & 0xFF) << 16) | ((data[i + 1] & 0xFF) << 8);
            sb.append(B64URL[(v >> 18) & 63]).append(B64URL[(v >> 12) & 63]).append(B64URL[(v >> 6) & 63]);
        }
        return sb.toString();
    }

    /** A fresh random code verifier (43 characters). */
    public static String newVerifier() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return base64Url(b);
    }

    /** S256 code challenge of a verifier. */
    public static String challenge(String verifier) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return base64Url(md.digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Services whose browser sign-in hands the access token back directly (no code exchange). */
    public static boolean implicitGrant(String id) {
        return "netlify".equals(id);
    }

    /** The browser URL that starts the authorization-code flow. */
    public static String authorizeUrl(Plugin p, String clientId, String state, String challenge) {
        return authorizeUrl(p, clientId, state, challenge, redirectFor(p));
    }

    /** Same, with the redirect address stated. */
    public static String authorizeUrl(Plugin p, String clientId, String state, String challenge,
                                      String redirect) {
        StringBuilder sb = new StringBuilder(p.authUrl);
        sb.append(p.authUrl.indexOf('?') >= 0 ? '&' : '?');
        // Netlify's flow for apps without a server returns the token in the redirect itself.
        sb.append("response_type=").append(implicitGrant(p.id) ? "token" : "code");
        sb.append("&client_id=").append(enc(clientId));
        sb.append("&redirect_uri=").append(enc(redirect));
        if (!p.scopes.isEmpty()) sb.append("&scope=").append(enc(p.scopes));
        sb.append("&state=").append(enc(state));
        sb.append("&code_challenge=").append(enc(challenge));
        sb.append("&code_challenge_method=S256");
        if (p.authUrl.contains("accounts.google.com")) sb.append("&access_type=offline&prompt=select_account%20consent");
        if (p.authUrl.contains("dropbox.com")) sb.append("&token_access_type=offline");
        return sb.toString();
    }

    /** Form body of the code-for-token exchange. */
    public static String tokenForm(String clientId, String clientSecret, String code, String verifier) {
        return tokenForm(REDIRECT_URI, clientId, clientSecret, code, verifier);
    }

    /** Same, with the redirect address stated; it must equal the one sent to the authorize page. */
    public static String tokenForm(String redirect, String clientId, String clientSecret, String code,
                                   String verifier) {
        StringBuilder sb = new StringBuilder();
        sb.append("grant_type=authorization_code");
        sb.append("&code=").append(enc(code));
        sb.append("&redirect_uri=").append(enc(redirect));
        sb.append("&client_id=").append(enc(clientId));
        sb.append("&code_verifier=").append(enc(verifier));
        if (clientSecret != null && !clientSecret.isEmpty()) {
            sb.append("&client_secret=").append(enc(clientSecret));
        }
        return sb.toString();
    }

    /** Form body that trades a refresh token for a new access token. */
    public static String refreshForm(String clientId, String clientSecret, String refreshToken) {
        StringBuilder sb = new StringBuilder();
        sb.append("grant_type=refresh_token");
        sb.append("&refresh_token=").append(enc(refreshToken));
        sb.append("&client_id=").append(enc(clientId));
        if (clientSecret != null && !clientSecret.isEmpty()) {
            sb.append("&client_secret=").append(enc(clientSecret));
        }
        return sb.toString();
    }

    /**
     * Parameters of a redirect the app received: the query and the fragment together, because
     * the authorization-code grant answers in the query and the implicit grant in the fragment.
     * A value in the query wins over the same name in the fragment.
     */
    public static Map<String, String> parseRedirect(String uri) {
        Map<String, String> out = new LinkedHashMap<>();
        if (uri == null) return out;
        int h = uri.indexOf('#');
        if (h >= 0) out.putAll(parseQuery("x?" + uri.substring(h + 1)));
        String noFragment = h >= 0 ? uri.substring(0, h) : uri;
        if (noFragment.indexOf('?') >= 0) out.putAll(parseQuery(noFragment));
        return out;
    }

    /** Query (or fragment) parameters of a redirect URI, decoded. */
    public static Map<String, String> parseQuery(String uri) {
        Map<String, String> out = new LinkedHashMap<>();
        if (uri == null) return out;
        int q = uri.indexOf('?');
        int h = uri.indexOf('#');
        String query;
        if (q >= 0) query = uri.substring(q + 1, h > q ? h : uri.length());
        else if (h >= 0) query = uri.substring(h + 1);
        else return out;
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            String k = eq < 0 ? pair : pair.substring(0, eq);
            String v = eq < 0 ? "" : pair.substring(eq + 1);
            out.put(dec(k), dec(v));
        }
        return out;
    }

    public static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return "";
        }
    }

    private static String dec(String s) {
        try {
            return URLDecoder.decode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }
}
