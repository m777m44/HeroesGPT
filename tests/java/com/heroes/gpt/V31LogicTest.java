package com.heroes.gpt;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/**
 * v31: the background task's safety-net rules, the format of credentials at rest, Railway in the
 * catalog and its deploy flow against a local GraphQL server.
 */
public class V31LogicTest {
    private static int checks = 0;
    private static final List<String> failures = new ArrayList<>();

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) failures.add(what);
    }

    public static void main(String[] args) throws Exception {
        revival();
        notificationTexts();
        secretNames();
        secretCodec();
        catalog();
        slug();
        graphqlWho();
        railwayNewProject();
        railwayExistingService();
        railwayFailures();
        if (!failures.isEmpty()) {
            for (String f : failures) System.err.println("FAILED: " + f);
            throw new AssertionError(failures.size() + " of " + checks + " checks failed");
        }
        System.out.println("V31LogicTest: " + checks + " checks passed");
    }

    // ------------------------------------------------------------------ background task

    private static void revival() {
        long now = 1_800_000_000_000L;
        long hour = 60 * 60 * 1000L;
        check(TaskRevival.decide(true, now - hour, false, now) == TaskRevival.KEEP, "running task is kept");
        check(TaskRevival.decide(true, 0, false, now) == TaskRevival.KEEP, "running task is kept without a note");
        check(TaskRevival.decide(true, now - hour, true, now) == TaskRevival.KEEP, "running task is kept even when notified");
        check(TaskRevival.decide(false, now - hour, false, now) == TaskRevival.INTERRUPTED, "note without task → interrupted");
        check(TaskRevival.decide(false, now - hour, true, now) == TaskRevival.NOTHING, "the user is told once");
        check(TaskRevival.decide(false, 0, false, now) == TaskRevival.NOTHING, "no note → nothing");
        check(TaskRevival.decide(false, -5, false, now) == TaskRevival.NOTHING, "bad note → nothing");
        check(TaskRevival.decide(false, now - 25 * hour, false, now) == TaskRevival.NOTHING, "stale note → nothing");
        check(TaskRevival.decide(false, now - 23 * hour, false, now) == TaskRevival.INTERRUPTED, "a note of 23 h still counts");
        check(TaskRevival.decide(false, now + 30 * hour, false, now) == TaskRevival.NOTHING, "note from the far future → nothing");
        check(TaskRevival.decide(false, now + hour, false, now) == TaskRevival.INTERRUPTED, "small clock change is tolerated");

        check(TaskRevival.isStale(0, now), "no start time is stale");
        check(!TaskRevival.isStale(now, now), "fresh note is not stale");
        check(TaskRevival.isStale(now - TaskRevival.STALE_MS - 1, now), "just past the limit is stale");
        check(!TaskRevival.isStale(now - TaskRevival.STALE_MS, now), "at the limit is not stale");

        check(TaskRevival.shouldOfferResume(false, now - hour, now), "resume is offered");
        check(!TaskRevival.shouldOfferResume(true, now - hour, now), "no offer while the task runs");
        check(!TaskRevival.shouldOfferResume(false, 0, now), "no offer without a note");
        check(!TaskRevival.shouldOfferResume(false, now - 30 * hour, now), "no offer for a stale note");

        check(TaskRevival.delay(true) == TaskRevival.RESTART_DELAY_MS, "swipe → short delay");
        check(TaskRevival.delay(false) == TaskRevival.WATCHDOG_MS, "watchdog interval");
        check(TaskRevival.RESTART_DELAY_MS >= 500 && TaskRevival.RESTART_DELAY_MS <= 5000, "restart delay is a moment");
        check(TaskRevival.WATCHDOG_MS >= 60_000 && TaskRevival.WATCHDOG_MS <= 15 * 60_000, "watchdog is minutes");

        check(TaskRevival.sticky(true, false), "sticky while a task runs");
        check(!TaskRevival.sticky(false, false), "not sticky without a task");
        check(!TaskRevival.sticky(true, true), "not sticky after the stop button");

        check(TaskRevival.markerDue(0, now), "first status write is due");
        check(!TaskRevival.markerDue(now - 1000, now), "one second later is not due");
        check(TaskRevival.markerDue(now - TaskRevival.MARKER_WRITE_MS, now), "due after the interval");
        check(TaskRevival.markerDue(now + 10_000, now), "due when the clock went back");
    }

    private static void notificationTexts() {
        check("Open".equals(TaskStatus.openLabel(false)), "open label");
        check("فتح".equals(TaskStatus.openLabel(true)), "open label ar");
        check("Stop".equals(TaskStatus.stopLabel(false)) && "إغلاق".equals(TaskStatus.stopLabel(true)), "stop labels");
        check("Resume".equals(TaskStatus.resumeLabel(false)) && "متابعة".equals(TaskStatus.resumeLabel(true)), "resume labels");
        check(TaskStatus.interruptedTitle(false).contains("stopped the task"), "interrupted title");
        check(TaskStatus.interruptedTitle(true).contains("أوقف النظام"), "interrupted title ar");
        String t = TaskStatus.interruptedText(false, "Building the APK — step 3 of 5");
        check(t.startsWith("Last step: Building the APK") && t.contains("\n") && t.contains("Resume"), "interrupted text with step");
        check(TaskStatus.interruptedText(false, "").startsWith("Tap Resume"), "interrupted text without step");
        check(TaskStatus.interruptedText(false, null).startsWith("Tap Resume"), "interrupted text with null");
        check(TaskStatus.interruptedText(true, "رفع الملفات").startsWith("آخر خطوة: رفع الملفات"), "interrupted text ar");
        StringBuilder longStep = new StringBuilder();
        for (int i = 0; i < 80; i++) longStep.append("word ");
        check(TaskStatus.interruptedText(false, longStep.toString()).length() < 220, "long step is cut");
        check(TaskStatus.resumePrompt(false).contains("Continue that task"), "resume prompt");
        check(TaskStatus.resumePrompt(true).contains("أكمل المهمة"), "resume prompt ar");
        check(TaskStatus.title(false, true).startsWith("HEROES AGENTS"), "running title");
    }

    // ------------------------------------------------------------------ credentials at rest

    private static void secretNames() {
        for (String k : new String[]{"gh_token", "plg_netlify_token", "plg_supabase_refresh", "plg_google_drive_secret",
                "plg_railway_token", "agent_mcp_servers", "plg_pending_verifier", "plg_elevenlabs_token"}) {
            check(SecretCodec.isSecretKey(k), "secret: " + k);
        }
        for (String k : new String[]{"gh_login", "gh_repo", "plg_netlify_user", "plg_netlify_client", "plg_repo_mode",
                "plg_repo_ctx", "plg_pending_state", "plg_pending_plugin", "selected_provider", "asked_battery",
                "last_version_seen", "agent_custom_tools", "token", "my_token", "", null}) {
            check(!SecretCodec.isSecretKey(k), "not secret: " + k);
        }
        check(!SecretCodec.isSealed(null) && !SecretCodec.isSealed("") && !SecretCodec.isSealed("hk1:"), "not sealed");
        check(!SecretCodec.isSealed("ghp_abcdef") && !SecretCodec.isSealed("HK1:abc"), "plain tokens are not sealed");
        check(SecretCodec.isSealed("hk1:AAAA"), "sealed prefix");
    }

    private static void secretCodec() throws Exception {
        KeyGenerator g = KeyGenerator.getInstance("AES");
        g.init(256);
        SecretKey key = g.generateKey();
        SecretKey other = g.generateKey();
        String token = "ghp_AbCdEf0123456789-رمز-🔑";

        String sealed = SecretCodec.seal(key, "gh_token", token);
        check(SecretCodec.isSealed(sealed), "sealed value has the prefix");
        check(!sealed.contains("ghp_") && !sealed.contains("AbCdEf"), "the token is not readable in the sealed value");
        check(token.equals(SecretCodec.open(key, "gh_token", sealed)), "round trip");
        String again = SecretCodec.seal(key, "gh_token", token);
        check(!again.equals(sealed), "a fresh nonce every time");
        check(token.equals(SecretCodec.open(key, "gh_token", again)), "second round trip");
        check("".equals(SecretCodec.open(key, "x", SecretCodec.seal(key, "x", ""))), "empty text round trip");
        check("".equals(SecretCodec.open(key, "x", SecretCodec.seal(key, "x", null))), "null is sealed as empty");
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 5000; i++) big.append("{\"server\":").append(i).append('}');
        check(big.toString().equals(SecretCodec.open(key, "agent_mcp_servers",
                SecretCodec.seal(key, "agent_mcp_servers", big.toString()))), "large value round trip");

        check(refused(other, "gh_token", sealed), "another key does not open it");
        check(refused(key, "plg_netlify_token", sealed), "another setting name does not open it");
        char[] chars = sealed.toCharArray();
        int at = chars.length - 3;
        chars[at] = chars[at] == 'A' ? 'B' : 'A';
        check(refused(key, "gh_token", new String(chars)), "a changed value does not open");
        check(refused(key, "gh_token", "hk1:AAAA"), "a short value is refused");
        check(refused(key, "gh_token", "hk1:***not base64***"), "bad Base64 is refused");
        check(refused(key, "gh_token", token), "plain text is not opened as sealed");
        check(refused(key, "gh_token", sealed.substring(0, sealed.length() - 8)), "a cut value does not open");
    }

    private static boolean refused(java.security.Key key, String name, String value) {
        try {
            SecretCodec.open(key, name, value);
            return false;
        } catch (Exception e) {
            return true;
        }
    }

    // ------------------------------------------------------------------ catalog

    private static void catalog() {
        PluginCatalog.Plugin r = PluginCatalog.byId("railway");
        check(r != null && "Railway".equals(r.name), "Railway is listed");
        check(r != null && PluginCatalog.FLOW_TOKEN.equals(r.flow) && !r.oauth(), "Railway connects with a token");
        check(PluginCatalog.keyOnly("railway"), "Railway is key-only");
        check(PluginCatalog.isDeployTarget("railway"), "Railway is a deploy target");
        check(r != null && r.verify.startsWith("GRAPHQL https://backboard.railway.com/graphql/v2 "), "Railway check call");
        check(r != null && r.tokenHelpUrl.startsWith("https://railway.com/"), "Railway token page");
        check("https://backboard.railway.com/graphql/v2".equals(PluginCatalog.apiUrl("railway", "/v2")), "Railway API address");
        boolean threw = false;
        try { PluginCatalog.apiUrl("railway", "https://evil.example/v2"); } catch (IllegalArgumentException e) { threw = true; }
        check(threw, "Railway token stays with Railway");
        check("Bearer t".equals(PluginCatalog.authHeader("railway", "t")[1]), "Railway bearer header");
        check(PluginCatalog.byId("vercel") == null && !PluginCatalog.isDeployTarget("vercel"), "Vercel stays removed");
        for (String id : new String[]{"netlify", "cloudflare", "render", "supabase", "railway"}) {
            check(PluginCatalog.isDeployTarget(id) && PluginCatalog.byId(id) != null, "deploy target " + id);
        }
        int n = 0;
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (PluginCatalog.Plugin p : PluginCatalog.all()) {
            n++;
            check(ids.add(p.id), "unique id " + p.id);
        }
        check(n == 19, "19 services, got " + n);

        PluginCatalog.Plugin google = null;
        for (PluginCatalog.Plugin p : PluginCatalog.all()) if (p.authUrl.contains("accounts.google.com")) google = p;
        check(google != null, "a Google service exists");
        if (google != null) {
            String url = PluginCatalog.authorizeUrl(google, "client", "state", "challenge", PluginCatalog.redirectFor(google));
            check(url.startsWith("https://accounts.google.com/"), "Google authorize address");
            check(url.contains("prompt=select_account%20consent"), "Google shows the account chooser");
            check(url.contains("code_challenge=challenge") && url.contains("state=state"), "PKCE parameters");
            check(AuthLinks.isSecureAuthAddress(url), "the address is https");
        }
    }

    private static void slug() {
        check("me/app".equals(DeployApi.githubSlug("me/app")), "owner/repo");
        check("me/app".equals(DeployApi.githubSlug("https://github.com/me/app")), "https address");
        check("me/app".equals(DeployApi.githubSlug("https://github.com/me/app.git")), ".git is dropped");
        check("me/app".equals(DeployApi.githubSlug(" https://github.com/me/app/ ")), "trailing slash and spaces");
        check("My-Org/my.repo_1".equals(DeployApi.githubSlug("My-Org/my.repo_1")), "allowed characters");
        for (String bad : new String[]{"", null, "app", "https://gitlab.com/me/app", "git@github.com:me/app.git",
                "me/app/extra", "me/ap p", "../etc", "me/app?x=1", "-me/app"}) {
            check(DeployApi.githubSlug(bad).isEmpty(), "refused: " + bad);
        }
    }

    // ------------------------------------------------------------------ a local GraphQL server

    private static final class Gql {
        final HttpServer server;
        /** Query fragment → answers given in turn (the last repeats), each "code|body". */
        final Map<String, String[]> routes = new LinkedHashMap<>();
        final Map<String, Integer> hits = new LinkedHashMap<>();
        final List<String> queries = new ArrayList<>();
        final List<Map<String, Object>> variables = new ArrayList<>();
        final List<String> auth = new ArrayList<>();

        Gql() throws Exception {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", this::handle);
            server.start();
        }

        String url() { return "http://127.0.0.1:" + server.getAddress().getPort() + "/graphql/v2"; }

        void on(String fragment, String... answers) { routes.put(fragment, answers); }

        int count(String fragment) {
            Integer n = hits.get(fragment);
            return n == null ? 0 : n;
        }

        Map<String, Object> varsOf(String fragment) {
            for (int i = queries.size() - 1; i >= 0; i--) if (queries.get(i).contains(fragment)) return variables.get(i);
            return null;
        }

        void handle(HttpExchange x) throws java.io.IOException {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            try (InputStream in = x.getRequestBody()) {
                byte[] chunk = new byte[8192];
                for (int n; (n = in.read(chunk)) > 0; ) buf.write(chunk, 0, n);
            }
            Map<String, Object> body = MiniJson.parseObject(new String(buf.toByteArray(), StandardCharsets.UTF_8));
            String query = body == null ? "" : MiniJson.str(body, "query");
            String answer = "200|{\"errors\":[{\"message\":\"no route for this query\"}]}";
            synchronized (this) {
                queries.add(query);
                variables.add(MiniJson.obj(body, "variables"));
                auth.add(String.valueOf(x.getRequestHeaders().getFirst("Authorization")));
                for (Map.Entry<String, String[]> e : routes.entrySet()) {
                    if (!query.contains(e.getKey())) continue;
                    int n = hits.merge(e.getKey(), 1, Integer::sum);
                    answer = e.getValue()[Math.min(n, e.getValue().length) - 1];
                    break;
                }
            }
            int bar = answer.indexOf('|');
            byte[] out = answer.substring(bar + 1).getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(Integer.parseInt(answer.substring(0, bar)), out.length == 0 ? -1 : out.length);
            if (out.length > 0) x.getResponseBody().write(out);
            x.close();
        }

        void stop() { server.stop(0); }
    }

    private static void graphqlWho() throws Exception {
        Gql g = new Gql();
        try {
            Map<String, String> h = new LinkedHashMap<>();
            h.put("Authorization", "Bearer tok");
            g.on("me {", "200|{\"data\":{\"me\":{\"name\":\"Sam\",\"email\":\"sam@example.com\"}}}",
                    "200|{\"errors\":[{\"message\":\"Not Authorized\"}]}",
                    "401|{\"message\":\"no\"}",
                    "200|{\"data\":{\"me\":{}}}",
                    "500|oops",
                    "200|not json");
            check("sam@example.com".equals(DeployApi.graphqlWho(g.url(), "query { me { name email } }", h, "data.me.email")), "account name");
            check("Bearer tok".equals(g.auth.get(0)), "the token header is sent");
            String why = "";
            try { DeployApi.graphqlWho(g.url(), "query { me { name email } }", h, "data.me.email"); }
            catch (DeployApi.DeployException e) { why = e.getMessage(); }
            check(why.contains("rejected") && why.contains("Not Authorized"), "errors list is a refusal");
            int code = 0;
            try { DeployApi.graphqlWho(g.url(), "query { me { name email } }", h, "data.me.email"); }
            catch (DeployApi.DeployException e) { code = e.code; }
            check(code == 401, "HTTP 401 is a refusal");
            check("connected".equals(DeployApi.graphqlWho(g.url(), "query { me { name email } }", h, "data.me.email")), "no name → connected");
            boolean threw = false;
            try { DeployApi.graphqlWho(g.url(), "query { me { name email } }", h, "data.me.email"); }
            catch (DeployApi.DeployException e) { threw = e.getMessage().contains("500"); }
            check(threw, "HTTP 500 is reported");
            threw = false;
            try { DeployApi.graphqlWho(g.url(), "query { me { name email } }", h, "data.me.email"); }
            catch (DeployApi.DeployException e) { threw = e.getMessage().contains("could not be read"); }
            check(threw, "unreadable answer is reported");
        } finally {
            g.stop();
        }
    }

    private static final String NO_PROJECTS = "200|{\"data\":{\"projects\":{\"edges\":[]}}}";

    private static void railwayNewProject() throws Exception {
        Gql g = new Gql();
        String old = DeployApi.RAILWAY;
        long oldPoll = DeployApi.POLL_MS;
        try {
            DeployApi.RAILWAY = g.url();
            DeployApi.POLL_MS = 5;
            g.on("projects {", NO_PROJECTS);
            g.on("workspaces", "200|{\"data\":{\"me\":{\"workspaces\":[{\"id\":\"ws-1\",\"name\":\"Mine\"}]}}}");
            g.on("projectCreate", "200|{\"data\":{\"projectCreate\":{\"id\":\"prj-1\",\"name\":\"rocket-notes\","
                    + "\"environments\":{\"edges\":[{\"node\":{\"id\":\"env-stage\",\"name\":\"staging\"}},"
                    + "{\"node\":{\"id\":\"env-prod\",\"name\":\"production\"}}]}}}}");
            g.on("serviceCreate", "200|{\"data\":{\"serviceCreate\":{\"id\":\"svc-1\",\"name\":\"rocket-notes\"}}}");
            g.on("serviceDomainCreate", "200|{\"data\":{\"serviceDomainCreate\":{\"domain\":\"rocket-notes.up.railway.app\"}}}");
            g.on("deployments(", "200|{\"data\":{\"deployments\":{\"edges\":[]}}}",
                    "200|{\"data\":{\"deployments\":{\"edges\":[{\"node\":{\"id\":\"d1\",\"status\":\"BUILDING\",\"staticUrl\":\"\"}}]}}}",
                    "200|{\"data\":{\"deployments\":{\"edges\":[{\"node\":{\"id\":\"d1\",\"status\":\"DEPLOYING\",\"staticUrl\":\"\"}}]}}}",
                    "200|{\"data\":{\"deployments\":{\"edges\":[{\"node\":{\"id\":\"d1\",\"status\":\"SUCCESS\",\"staticUrl\":\"x.up.railway.app\"}}]}}}");
            final List<String> lines = new ArrayList<>();
            DeployApi.Result r = DeployApi.railwayDeploy("tok-9", "Rocket Notes", "https://github.com/me/rocket.git", "", lines::add);
            check("https://rocket-notes.up.railway.app".equals(r.url), "address, got " + r.url);
            check("svc-1".equals(r.id), "service id");
            check("success".equals(r.state), "final state, got " + r.state);
            check(g.count("deployments(") == 4, "polled until the end, " + g.count("deployments("));
            check(g.count("projectCreate") == 1 && g.count("serviceCreate") == 1, "created once");
            check(g.count("serviceInstance") == 0, "no redeploy for a new service");
            Map<String, Object> pin = MiniJson.obj(g.varsOf("projectCreate"), "input");
            check("rocket-notes".equals(MiniJson.str(pin, "name")), "safe project name");
            check("ws-1".equals(MiniJson.str(pin, "workspaceId")), "workspace is named");
            Map<String, Object> sin = MiniJson.obj(g.varsOf("serviceCreate"), "input");
            check("prj-1".equals(MiniJson.str(sin, "projectId")), "service in the project");
            check("main".equals(MiniJson.str(sin, "branch")), "default branch");
            check("me/rocket".equals(MiniJson.str(MiniJson.obj(sin, "source"), "repo")), "repository slug");
            Map<String, Object> din = MiniJson.obj(g.varsOf("serviceDomainCreate"), "input");
            check("env-prod".equals(MiniJson.str(din, "environmentId")), "production environment is chosen");
            boolean allAuth = true;
            for (String a : g.auth) if (!"Bearer tok-9".equals(a)) allAuth = false;
            check(allAuth && !g.auth.isEmpty(), "every call carries the token");
            boolean inQuery = false;
            for (String q : g.queries) if (q.contains("rocket") || q.contains("tok-9")) inQuery = true;
            check(!inQuery, "values travel as variables, not inside the query text");
            check(lines.contains("Railway: success") && lines.get(0).startsWith("Railway: looking for the project"), "progress lines");
        } finally {
            DeployApi.RAILWAY = old;
            DeployApi.POLL_MS = oldPoll;
            g.stop();
        }
    }

    private static void railwayExistingService() throws Exception {
        Gql g = new Gql();
        String old = DeployApi.RAILWAY;
        long oldPoll = DeployApi.POLL_MS;
        try {
            DeployApi.RAILWAY = g.url();
            DeployApi.POLL_MS = 5;
            g.on("projects {", "200|{\"data\":{\"projects\":{\"edges\":[{\"node\":{\"id\":\"prj-0\",\"name\":\"other\","
                    + "\"environments\":{\"edges\":[]},\"services\":{\"edges\":[]}}},"
                    + "{\"node\":{\"id\":\"prj-7\",\"name\":\"shop\","
                    + "\"environments\":{\"edges\":[{\"node\":{\"id\":\"env-only\",\"name\":\"preview\"}}]},"
                    + "\"services\":{\"edges\":[{\"node\":{\"id\":\"svc-a\",\"name\":\"api\"}},{\"node\":{\"id\":\"svc-7\",\"name\":\"shop\"}}]}}}]}}}");
            // The newer mutation is unknown to this server: the older one is used.
            g.on("serviceInstanceDeployV2", "200|{\"errors\":[{\"message\":\"Cannot query field serviceInstanceDeployV2\"}]}");
            g.on("latestCommit: true", "200|{\"data\":{\"serviceInstanceDeploy\":true}}");
            g.on("serviceDomainCreate", "200|{\"errors\":[{\"message\":\"Domain already exists\"}]}");
            g.on("domains(", "200|{\"data\":{\"domains\":{\"serviceDomains\":[{\"domain\":\"shop.up.railway.app\"}]}}}");
            g.on("deployments(", "200|{\"data\":{\"deployments\":{\"edges\":[{\"node\":{\"id\":\"d9\",\"status\":\"SUCCESS\",\"staticUrl\":\"\"}}]}}}");
            DeployApi.Result r = DeployApi.railwayDeploy("tok", "shop", "me/shop", "release", null);
            check("https://shop.up.railway.app".equals(r.url), "existing address is read, got " + r.url);
            check("svc-7".equals(r.id) && "success".equals(r.state), "existing service is redeployed");
            check(g.count("projectCreate") == 0 && g.count("serviceCreate") == 0, "nothing is created twice");
            check(g.count("serviceInstanceDeployV2") == 1 && g.count("latestCommit: true") == 1, "fallback to the older mutation");
            Map<String, Object> v = g.varsOf("latestCommit: true");
            check("svc-7".equals(MiniJson.str(v, "s")) && "env-only".equals(MiniJson.str(v, "e")), "redeploy names service and environment");
            check(g.count("workspaces") == 0, "no workspace lookup for an existing project");
        } finally {
            DeployApi.RAILWAY = old;
            DeployApi.POLL_MS = oldPoll;
            g.stop();
        }
    }

    private static void railwayFailures() throws Exception {
        String old = DeployApi.RAILWAY;
        long oldPoll = DeployApi.POLL_MS;
        DeployApi.POLL_MS = 5;
        try {
            // No repository: refused before any network call.
            DeployApi.RAILWAY = "http://127.0.0.1:1/never";
            String why = "";
            try { DeployApi.railwayDeploy("tok", "x", "", "main", null); }
            catch (DeployApi.DeployException e) { why = e.getMessage(); }
            check(why.contains("GitHub repository"), "a repository is required");
            why = "";
            try { DeployApi.railwayDeploy("tok", "x", "https://gitlab.com/me/x", "main", null); }
            catch (DeployApi.DeployException e) { why = e.getMessage(); }
            check(why.contains("GitHub repository"), "only GitHub repositories");

            // A refused token.
            Gql g = new Gql();
            try {
                DeployApi.RAILWAY = g.url();
                g.on("projects {", "200|{\"errors\":[{\"message\":\"Not Authorized\"}]}");
                int code = -1;
                why = "";
                try { DeployApi.railwayDeploy("bad", "x", "me/x", "main", null); }
                catch (DeployApi.DeployException e) { code = e.code; why = e.getMessage(); }
                check(code == 401 && why.contains("account token"), "refused token is explained");
                check(g.queries.size() == 1, "nothing else is tried with a refused token");
            } finally {
                g.stop();
            }

            // HTTP error.
            g = new Gql();
            try {
                DeployApi.RAILWAY = g.url();
                g.on("projects {", "503|{\"message\":\"down\"}");
                int code = -1;
                try { DeployApi.railwayDeploy("tok", "x", "me/x", "main", null); }
                catch (DeployApi.DeployException e) { code = e.code; }
                check(code == 503, "HTTP failure keeps its code");
            } finally {
                g.stop();
            }

            // The build fails on Railway.
            g = new Gql();
            try {
                DeployApi.RAILWAY = g.url();
                g.on("projects {", NO_PROJECTS);
                g.on("workspaces", "200|{\"errors\":[{\"message\":\"Cannot query field workspaces\"}]}");
                g.on("projectCreate", "200|{\"data\":{\"projectCreate\":{\"id\":\"p\",\"name\":\"x\","
                        + "\"environments\":{\"edges\":[{\"node\":{\"id\":\"e\",\"name\":\"production\"}}]}}}}");
                g.on("serviceCreate", "200|{\"data\":{\"serviceCreate\":{\"id\":\"s\",\"name\":\"x\"}}}");
                g.on("serviceDomainCreate", "200|{\"data\":{\"serviceDomainCreate\":{\"domain\":\"x.up.railway.app\"}}}");
                g.on("deployments(", "200|{\"data\":{\"deployments\":{\"edges\":[{\"node\":{\"id\":\"d\",\"status\":\"BUILDING\"}}]}}}",
                        "200|{\"data\":{\"deployments\":{\"edges\":[{\"node\":{\"id\":\"d\",\"status\":\"FAILED\"}}]}}}");
                why = "";
                try { DeployApi.railwayDeploy("tok", "x", "me/x", "main", null); }
                catch (DeployApi.DeployException e) { why = e.getMessage(); }
                check(why.contains("failed") && why.contains("build logs"), "a failed build is reported");
                Map<String, Object> pin = MiniJson.obj(g.varsOf("projectCreate"), "input");
                check(pin != null && !pin.containsKey("workspaceId"), "accounts without workspaces still work");
            } finally {
                g.stop();
            }

            // A project without an environment.
            g = new Gql();
            try {
                DeployApi.RAILWAY = g.url();
                g.on("projects {", "200|{\"data\":{\"projects\":{\"edges\":[{\"node\":{\"id\":\"p\",\"name\":\"x\","
                        + "\"environments\":{\"edges\":[]},\"services\":{\"edges\":[]}}}]}}}");
                why = "";
                try { DeployApi.railwayDeploy("tok", "x", "me/x", "main", null); }
                catch (DeployApi.DeployException e) { why = e.getMessage(); }
                check(why.contains("no environment"), "missing environment is reported");
            } finally {
                g.stop();
            }

            // No address can be created or read: the deploy still ends, with a hint.
            g = new Gql();
            try {
                DeployApi.RAILWAY = g.url();
                g.on("projects {", "200|{\"data\":{\"projects\":{\"edges\":[{\"node\":{\"id\":\"p\",\"name\":\"x\","
                        + "\"environments\":{\"edges\":[{\"node\":{\"id\":\"e\",\"name\":\"production\"}}]},"
                        + "\"services\":{\"edges\":[{\"node\":{\"id\":\"s\",\"name\":\"x\"}}]}}}]}}}");
                g.on("serviceInstanceDeployV2", "200|{\"data\":{\"serviceInstanceDeployV2\":\"dep-1\"}}");
                g.on("serviceDomainCreate", "200|{\"errors\":[{\"message\":\"nope\"}]}");
                g.on("domains(", "200|{\"errors\":[{\"message\":\"nope\"}]}");
                g.on("deployments(", "200|{\"data\":{\"deployments\":{\"edges\":[{\"node\":{\"id\":\"d\",\"status\":\"SUCCESS\",\"staticUrl\":\"\"}}]}}}");
                DeployApi.Result r = DeployApi.railwayDeploy("tok", "x", "me/x", "main", null);
                check(r.url.isEmpty() && r.detail.contains("Networking") && "success".equals(r.state), "no address → hint");
                check(g.count("latestCommit: true") == 0, "the newer mutation is enough when it works");
            } finally {
                g.stop();
            }
        } finally {
            DeployApi.RAILWAY = old;
            DeployApi.POLL_MS = oldPoll;
        }
    }
}
