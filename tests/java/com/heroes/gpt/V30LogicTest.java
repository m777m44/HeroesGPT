package com.heroes.gpt;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * v30: sign-in redirects and token safety, deploy clients against a local server, icon rules,
 * pre-build review, large uploads, long-term memory, agent tool rules and the MCP client.
 */
public class V30LogicTest {
    private static int checks = 0;
    private static final List<String> failures = new ArrayList<>();

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) failures.add(what);
    }

    public static void main(String[] args) throws Exception {
        json();
        plugins();
        browserChoice();
        deployHelpers();
        deployNetlify();
        deployCloudflare();
        deployRenderAndSupabase();
        icons();
        lint();
        bulk();
        memory();
        cautious();
        calls();
        customTools();
        routing();
        folding();
        mcp();
        if (!failures.isEmpty()) {
            for (String f : failures) System.err.println("FAILED: " + f);
            throw new AssertionError(failures.size() + " of " + checks + " checks failed");
        }
        System.out.println("V30LogicTest: " + checks + " checks passed");
    }

    // ------------------------------------------------------------------ JSON

    private static void json() {
        Map<String, Object> o = MiniJson.parseObject("{\"a\":1,\"b\":[true,null,\"x\\n\\u0041\"],\"c\":{\"d\":-2.5e1}}");
        check(MiniJson.num(o, "a", 0) == 1, "number");
        check("x\nA".equals(MiniJson.arr(o, "b").get(2)), "escapes");
        check(MiniJson.path(o, "c.d") instanceof Number, "path");
        String back = MiniJson.write(MiniJson.object("k", "v\"\\\n", "n", 3, "l", Arrays.asList(1, "two")));
        check(MiniJson.parseObject(back).get("k").equals("v\"\\\n"), "round trip");
        boolean threw = false;
        try { MiniJson.parse("{\"a\":"); } catch (RuntimeException e) { threw = true; }
        check(threw, "cut-off JSON is refused");
        threw = false;
        try { MiniJson.parse("{} extra"); } catch (RuntimeException e) { threw = true; }
        check(threw, "trailing text is refused");
    }

    // ------------------------------------------------------------------ plugins and sign-in

    private static void plugins() {
        check(PluginCatalog.byId("vercel") == null, "Vercel is gone");
        for (String id : new String[]{"netlify", "cloudflare", "render", "supabase", "elevenlabs"}) {
            check(PluginCatalog.byId(id) != null, "plugin " + id);
        }
        for (String id : Deployer_TARGETS) check(PluginCatalog.isDeployTarget(id), "deploy target " + id);
        check(!PluginCatalog.isDeployTarget("github") && !PluginCatalog.isDeployTarget("elevenlabs"), "not deploy targets");
        check(PluginCatalog.keyOnly("cloudflare") && PluginCatalog.keyOnly("render") && PluginCatalog.keyOnly("elevenlabs"),
                "key-only services");
        check(!PluginCatalog.keyOnly("netlify"), "Netlify signs in through the browser");

        check("heroesgpt://oauth/callback".equals(PluginCatalog.REDIRECT_DEEP_LINK), "deep link");
        check(PluginCatalog.isOwnRedirect("heroesgpt://oauth/callback?code=1&state=2"), "own redirect");
        check(PluginCatalog.isOwnRedirect("com.heroes.gpt:/oauth2redirect?code=1"), "Google redirect");
        check(!PluginCatalog.isOwnRedirect("heroesgpt://other/callback?code=1"), "foreign path refused");
        check(!PluginCatalog.isOwnRedirect("https://evil.example/oauth/callback"), "https refused");
        PluginCatalog.Plugin netlify = PluginCatalog.byId("netlify");
        check(PluginCatalog.REDIRECT_DEEP_LINK.equals(PluginCatalog.redirectFor(netlify)), "Netlify uses the deep link");
        String url = PluginCatalog.authorizeUrl(netlify, "cid", "st", "ch");
        check(url.startsWith("https://") && url.contains(PluginCatalog.enc(PluginCatalog.REDIRECT_DEEP_LINK)),
                "authorize address carries the deep link");
        check(url.contains("state=st"), "state in the address");
        check(url.contains("response_type=token"), "Netlify hands the token back in the redirect");
        check(PluginCatalog.authorizeUrl(PluginCatalog.byId("supabase"), "cid", "st", "ch").contains("response_type=code"),
                "Supabase uses the code exchange");

        Map<String, String> q = PluginCatalog.parseRedirect("heroesgpt://oauth/callback?state=s1#access_token=tok&token_type=bearer");
        check("tok".equals(q.get("access_token")) && "s1".equals(q.get("state")), "fragment and query are read");

        // A token goes only to its own service.
        check(PluginCatalog.apiUrl("netlify", "/sites?page=1").startsWith(PluginCatalog.apiBase("netlify")), "relative path");
        for (String bad : new String[]{"https://evil.example/x", "//evil.example/x", "/a/../../b", "/x y", "/a\\b", "/a\nb"}) {
            boolean threw = false;
            try { PluginCatalog.apiUrl("netlify", bad); } catch (IllegalArgumentException e) { threw = true; }
            check(threw, "refused path: " + bad.replace('\n', ' '));
        }
        check(PluginCatalog.apiUrl("github", "/search/code?q=a://b").contains("q=a://b"), "query text is not mistaken for a host");
        check("xi-api-key".equals(PluginCatalog.authHeader("elevenlabs", "k")[0]), "ElevenLabs header");
        check("Bearer t".equals(PluginCatalog.authHeader("netlify", "t")[1]), "bearer header");
        check("lin_api_x".equals(PluginCatalog.authHeader("linear", "lin_api_x")[1]), "Linear key is sent raw");
    }

    private static final String[] Deployer_TARGETS = {"netlify", "cloudflare", "render", "supabase"};

    private static void browserChoice() {
        check(AuthLinks.isSecureAuthAddress("https://app.netlify.com/authorize?x=1"), "https sign-in");
        check(!AuthLinks.isSecureAuthAddress("http://app.netlify.com/authorize"), "http sign-in refused");
        check(!AuthLinks.isSecureAuthAddress("javascript:alert(1)") && !AuthLinks.isSecureAuthAddress("intent://x"), "other schemes refused");
        check("com.brave.browser".equals(AuthLinks.pickBrowser("com.brave.browser",
                Arrays.asList("com.android.chrome", "com.brave.browser"))), "default browser wins when it supports tabs");
        check("com.android.chrome".equals(AuthLinks.pickBrowser("com.example.none",
                Arrays.asList("org.mozilla.firefox", "com.android.chrome"))), "Chrome preferred otherwise");
        check(AuthLinks.pickBrowser("x", new ArrayList<String>()) == null, "no tab browser");
    }

    // ------------------------------------------------------------------ deploy

    private static Map<String, byte[]> site() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("index.html", "<h1>hi</h1>".getBytes(StandardCharsets.UTF_8));
        m.put("css/app.css", "body{}".getBytes(StandardCharsets.UTF_8));
        return m;
    }

    private static void deployHelpers() throws Exception {
        check("my-cool-app".equals(DeployApi.safeName("My Cool_App!!")), "safe name");
        check("heroes-app".equals(DeployApi.safeName("تطبيقي")), "name without latin letters");
        check(DeployApi.safeName("9lives").startsWith("app-"), "name starting with a digit");
        check(DeployApi.safeName("x".repeat(90)).length() <= 58, "name length");

        Map<String, byte[]> lone = new LinkedHashMap<>();
        lone.put("web/page.html", "<p>".getBytes(StandardCharsets.UTF_8));
        lone.put("web/style.css", "a{}".getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> root = DeployApi.webRoot(lone);
        check(root.containsKey("index.html"), "a lone page becomes index.html");
        check(root.containsKey("style.css"), "its neighbours are published beside it");
        boolean threw = false;
        try {
            Map<String, byte[]> bad = new LinkedHashMap<>();
            bad.put("../x.html", new byte[]{1});
            DeployApi.webRoot(bad);
        } catch (DeployApi.DeployException e) { threw = true; }
        check(threw, "climbing path refused");
        threw = false;
        try {
            Map<String, byte[]> none = new LinkedHashMap<>();
            none.put("Main.java", new byte[]{1});
            DeployApi.webRoot(none);
        } catch (DeployApi.DeployException e) { threw = true; }
        check(threw, "no page, nothing to publish");

        Set<String> names = new HashSet<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(DeployApi.zip(site())))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) names.add(e.getName());
        }
        check(names.contains("index.html") && names.contains("css/app.css"), "zip holds the files");
        check(DeployApi.contentType("a/b.HTML").startsWith("text/html"), "content type");

        String worker = DeployApi.staticSiteWorker(site());
        check(worker.contains("export default") && worker.contains("index.html"), "generated Worker serves the files");
    }

    /** A recording HTTP server standing in for a hosting service. */
    private static final class Fake {
        final HttpServer server;
        final List<String> seen = new ArrayList<>();
        final List<String> auth = new ArrayList<>();
        final Map<String, byte[]> bodies = new LinkedHashMap<>();
        final Map<String, String[]> routes = new LinkedHashMap<>();
        final Map<String, Integer> hits = new LinkedHashMap<>();

        Fake() throws Exception {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", this::handle);
            server.start();
        }

        String base() { return "http://127.0.0.1:" + server.getAddress().getPort(); }

        /** Answers given in turn for "METHOD /path"; the last one repeats. Each is "code|body". */
        void on(String key, String... answers) { routes.put(key, answers); }

        void handle(HttpExchange x) throws java.io.IOException {
            String method = x.getRequestMethod();
            String over = x.getRequestHeaders().getFirst("X-HTTP-Method-Override");
            if (over != null) method = over;
            String key = method + " " + x.getRequestURI().getPath();
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            try (InputStream in = x.getRequestBody()) {
                byte[] chunk = new byte[8192];
                for (int n; (n = in.read(chunk)) > 0; ) buf.write(chunk, 0, n);
            }
            String[] answers;
            int n;
            synchronized (this) {
                seen.add(key);
                auth.add(String.valueOf(x.getRequestHeaders().getFirst("Authorization")));
                bodies.put(key, buf.toByteArray());
                answers = routes.get(key);
                n = hits.merge(key, 1, Integer::sum);
            }
            String answer = answers == null ? "404|{\"message\":\"no route " + key + "\"}" : answers[Math.min(n, answers.length) - 1];
            int bar = answer.indexOf('|');
            byte[] out = answer.substring(bar + 1).getBytes(StandardCharsets.UTF_8);
            String type = answer.substring(bar + 1).startsWith("event:") || answer.substring(bar + 1).startsWith("data:")
                    ? "text/event-stream" : "application/json";
            x.getResponseHeaders().add("Content-Type", type);
            if (key.startsWith("POST /mcp")) x.getResponseHeaders().add("Mcp-Session-Id", "sess-1");
            x.sendResponseHeaders(Integer.parseInt(answer.substring(0, bar)), out.length == 0 ? -1 : out.length);
            if (out.length > 0) x.getResponseBody().write(out);
            x.close();
        }

        void stop() { server.stop(0); }
    }

    private static void deployNetlify() throws Exception {
        Fake f = new Fake();
        String old = DeployApi.NETLIFY;
        long oldPoll = DeployApi.POLL_MS;
        try {
            DeployApi.NETLIFY = f.base();
            DeployApi.POLL_MS = 5;
            f.on("GET /sites", "200|[]");
            f.on("POST /sites", "422|{\"errors\":\"taken\"}", "201|{\"id\":\"s1\",\"ssl_url\":\"https://my-app-x.netlify.app\"}");
            f.on("POST /sites/s1/deploys", "200|{\"id\":\"d1\",\"state\":\"uploading\"}");
            f.on("GET /deploys/d1", "200|{\"state\":\"processing\"}", "200|{\"state\":\"ready\"}");
            List<String> lines = new ArrayList<>();
            DeployApi.Result r = DeployApi.netlifyDeploy("tok", "My App", site(), lines::add);
            check("https://my-app-x.netlify.app".equals(r.url), "Netlify address");
            check("ready".equals(r.state), "Netlify waits until ready");
            check(f.hits.get("POST /sites") == 2, "a taken name is retried with a suffix");
            byte[] zip = f.bodies.get("POST /sites/s1/deploys");
            check(zip != null && zip.length > 20 && zip[0] == 'P' && zip[1] == 'K', "a zip was uploaded");
            boolean allAuth = true;
            for (String a : f.auth) if (!"Bearer tok".equals(a)) allAuth = false;
            check(allAuth, "every call carried the token");
            check(!lines.isEmpty(), "progress lines");

            // An existing site is reused; a failed deploy is reported with the service's reason.
            Fake g = new Fake();
            DeployApi.NETLIFY = g.base();
            g.on("GET /sites", "200|[{\"name\":\"my-app\",\"id\":\"s9\",\"url\":\"http://my-app.netlify.app\"}]");
            g.on("POST /sites/s9/deploys", "200|{\"id\":\"d9\",\"state\":\"uploading\"}");
            g.on("GET /deploys/d9", "200|{\"state\":\"error\",\"error_message\":\"bad zip\"}");
            String msg = "";
            try { DeployApi.netlifyDeploy("tok", "my app", site(), null); } catch (DeployApi.DeployException e) { msg = e.getMessage(); }
            check(msg.contains("bad zip"), "the deploy error is passed on");
            check(!g.seen.contains("POST /sites"), "the existing site was reused");
            g.stop();

            Fake h = new Fake();
            DeployApi.NETLIFY = h.base();
            h.on("GET /sites", "401|{\"message\":\"Access Denied\"}");
            int code = 0;
            try { DeployApi.netlifyDeploy("bad", "x", site(), null); } catch (DeployApi.DeployException e) { code = e.code; }
            check(code == 401, "a refused token is reported as 401");
            h.stop();
        } finally {
            DeployApi.NETLIFY = old;
            DeployApi.POLL_MS = oldPoll;
            f.stop();
        }
    }

    private static void deployCloudflare() throws Exception {
        Fake f = new Fake();
        String old = DeployApi.CLOUDFLARE;
        try {
            DeployApi.CLOUDFLARE = f.base();
            f.on("GET /accounts", "200|{\"result\":[{\"id\":\"acc1\"}]}");
            f.on("PUT /accounts/acc1/workers/scripts/shop", "200|{\"success\":true}");
            f.on("POST /accounts/acc1/workers/scripts/shop/subdomain", "200|{\"success\":true}");
            f.on("GET /accounts/acc1/workers/subdomain", "200|{\"result\":{\"subdomain\":\"me\"}}");
            String account = DeployApi.cloudflareAccount("tok");
            check("acc1".equals(account), "Cloudflare account");
            DeployApi.Result r = DeployApi.cloudflareSite("tok", account, "Shop", site(), null);
            check("https://shop.me.workers.dev".equals(r.url) && "live".equals(r.state), "Worker address");
            String sent = new String(f.bodies.get("PUT /accounts/acc1/workers/scripts/shop"), StandardCharsets.UTF_8);
            check(sent.contains("main_module") && sent.contains("export default"), "module upload with metadata");

            // No workers.dev subdomain yet: uploaded, and the user is told what to do.
            f.on("GET /accounts/acc1/workers/subdomain", "404|{\"errors\":[{\"message\":\"none\"}]}");
            f.hits.remove("GET /accounts/acc1/workers/subdomain");
            DeployApi.Result r2 = DeployApi.cloudflareSite("tok", account, "Shop", site(), null);
            check(r2.url.isEmpty() && "uploaded".equals(r2.state) && r2.detail.contains("subdomain"), "missing subdomain explained");
        } finally {
            DeployApi.CLOUDFLARE = old;
            f.stop();
        }
    }

    private static void deployRenderAndSupabase() throws Exception {
        boolean threw = false;
        try {
            DeployApi.renderDeploy("tok", "x", "", "main", "static", "", ".", "node", "", null);
        } catch (DeployApi.DeployException e) { threw = e.getMessage().contains("Git repository"); }
        check(threw, "Render needs a repository");

        Fake f = new Fake();
        String old = DeployApi.SUPABASE;
        try {
            DeployApi.SUPABASE = f.base();
            f.on("GET /projects", "200|[{\"id\":\"abcd\",\"name\":\"shop\",\"region\":\"eu\",\"status\":\"ACTIVE_HEALTHY\"}]");
            f.on("POST /projects/abcd/database/query", "201|[{\"n\":1}]");
            check("abcd".equals(DeployApi.supabaseRef("tok", "")), "the only project is chosen");
            check("zzzz".equals(DeployApi.supabaseRef("tok", "zzzz")), "a named project is used as given");
            String answer = DeployApi.supabaseSql("tok", "abcd", "select 1 as n");
            check(answer.contains("\"n\":1"), "SQL answer");
            String body = new String(f.bodies.get("POST /projects/abcd/database/query"), StandardCharsets.UTF_8);
            check("select 1 as n".equals(MiniJson.parseObject(body).get("query")), "SQL is sent as JSON");

            f.on("GET /projects", "200|[{\"id\":\"a\",\"name\":\"one\"},{\"id\":\"b\",\"name\":\"two\"}]");
            f.hits.remove("GET /projects");
            String msg = "";
            try { DeployApi.supabaseRef("tok", ""); } catch (DeployApi.DeployException e) { msg = e.getMessage(); }
            check(msg.contains("several") && msg.contains("one") && msg.contains("two"), "several projects: the user is asked");
        } finally {
            DeployApi.SUPABASE = old;
            f.stop();
        }
    }

    // ------------------------------------------------------------------ icons

    private static void icons() {
        List<String> paths = AdaptiveIconSpec.paths();
        check(paths.contains("mipmap-anydpi-v26/ic_launcher.xml") && paths.contains("mipmap-anydpi-v26/ic_launcher_round.xml"),
                "adaptive XML files");
        for (String d : AdaptiveIconSpec.DENSITIES) {
            for (String n : new String[]{"ic_launcher", "ic_launcher_round", "ic_launcher_foreground",
                    "ic_launcher_background", "ic_launcher_monochrome"}) {
                check(paths.contains("mipmap-" + d + "/" + n + ".png"), d + "/" + n);
            }
        }
        check(paths.size() == 27, "27 icon files, got " + paths.size());
        check(AdaptiveIconSpec.legacySize(4) == 192 && AdaptiveIconSpec.layerSize(4) == 432, "xxxhdpi sizes");
        String xml = AdaptiveIconSpec.adaptiveXml();
        check(xml.contains("<adaptive-icon") && xml.contains("<foreground") && xml.contains("<background")
                && xml.contains("<monochrome"), "three layers in the adaptive icon");
        check(RepoEdits.xmlError(xml) == null, "adaptive XML is well formed");

        String manifest = "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">\n"
                + "  <application android:label=\"A\" android:icon=\"@drawable/old\">\n  </application>\n</manifest>";
        String patched = AdaptiveIconSpec.patchManifest(manifest);
        check(patched.contains("android:icon=\"@mipmap/ic_launcher\"") && !patched.contains("@drawable/old"), "icon attribute replaced");
        check(patched.contains("android:roundIcon=\"@mipmap/ic_launcher_round\""), "round icon added");
        check(RepoEdits.xmlError(patched) == null, "patched manifest is well formed");
        check(AdaptiveIconSpec.patchManifest(patched).equals(patched), "patching twice changes nothing");
        String bare = AdaptiveIconSpec.patchManifest("<manifest><application>\n</application></manifest>");
        check(bare.contains("android:icon=\"@mipmap/ic_launcher\""), "icon added to a bare application tag");

        String prompt = AdaptiveIconSpec.iconPrompt("Rocket Notes", "a blue rocket");
        check(prompt.contains("a blue rocket") && !prompt.toLowerCase().contains("no text"), "prompt preserves the requested style and lettering");
        check(AdaptiveIconSpec.iconPrompt("App", "3D mascot with AI lettering").contains("3D mascot with AI lettering"), "requested text and 3D style retained");
        check(AdaptiveIconSpec.pollinationsUrl(prompt, 7).startsWith("https://"), "keyless image address is https");
        check("RN".equals(AdaptiveIconSpec.initials("Rocket Notes")), "initials");
        check(!AdaptiveIconSpec.initials("تطبيقي").isEmpty(), "initials of an Arabic name");
        check(AdaptiveIconSpec.fallbackColors("A")[0] == AdaptiveIconSpec.fallbackColors("A")[0], "stable colours");

        // A red disc on white: the white border is removed, the disc stays.
        int w = 40, h = 40;
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean in = (x - 20) * (x - 20) + (y - 20) * (y - 20) < 12 * 12;
                px[y * w + x] = in ? 0xFFCC2020 : 0xFFFFFFFF;
            }
        }
        int bg = AdaptiveIconSpec.edgeColor(px, w, h);
        check((bg & 0xFFFFFF) == 0xFFFFFF, "edge colour is white");
        float cleared = AdaptiveIconSpec.removeBackground(px, w, h, bg, 46);
        check(cleared > 0.5f && cleared < 0.9f && AdaptiveIconSpec.goodCutout(cleared), "background cleared: " + cleared);
        check((px[0] >>> 24) == 0 && (px[20 * w + 20] >>> 24) == 255, "corner transparent, centre opaque");
        int[] b = AdaptiveIconSpec.bounds(px, w, h);
        check(b != null && b[0] >= 8 && b[2] <= 32, "bounds of the subject");
        int[] mono = AdaptiveIconSpec.monochrome(px);
        check((mono[20 * w + 20] & 0xFFFFFF) == 0xFFFFFF && (mono[0] >>> 24) == 0, "monochrome layer is a white silhouette");
        check(!AdaptiveIconSpec.goodCutout(0.02f) && !AdaptiveIconSpec.goodCutout(0.99f), "poor cutouts are rejected");
        check(AdaptiveIconSpec.looksLikeImage(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 0}), "PNG header");
        check(!AdaptiveIconSpec.looksLikeImage("<html>".getBytes(StandardCharsets.UTF_8)), "an error page is not an image");
        check("QUJD".equals(AdaptiveIconSpec.imageBase64("{\"data\":[{\"b64_json\":\"QUJD\"}]}")), "image data in an OpenAI answer");
    }

    // ------------------------------------------------------------------ pre-build review

    private static Map<String, String> goodApp() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("app/src/main/AndroidManifest.xml",
                "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"com.demo.app\">\n"
                        + "  <application android:label=\"@string/app_name\">\n"
                        + "    <activity android:name=\".MainActivity\" android:exported=\"true\">\n"
                        + "      <intent-filter><action android:name=\"android.intent.action.MAIN\"/>"
                        + "<category android:name=\"android.intent.category.LAUNCHER\"/></intent-filter>\n"
                        + "    </activity>\n  </application>\n</manifest>\n");
        m.put("app/src/main/java/com/demo/app/MainActivity.java",
                "package com.demo.app;\nimport android.app.Activity;\nimport android.os.Bundle;\n"
                        + "public class MainActivity extends Activity {\n"
                        + "    @Override protected void onCreate(Bundle b) {\n        super.onCreate(b);\n"
                        + "        setContentView(R.layout.activity_main);\n        findViewById(R.id.title);\n    }\n}\n");
        m.put("app/src/main/res/layout/activity_main.xml",
                "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\">\n"
                        + "  <TextView android:id=\"@+id/title\" android:text=\"@string/app_name\"/>\n</LinearLayout>\n");
        m.put("app/src/main/res/values/strings.xml", "<resources><string name=\"app_name\">Demo</string></resources>\n");
        return m;
    }

    private static boolean has(ProjectLint.Report r, String code) {
        for (ProjectLint.Issue i : r.issues) if (i.code.equals(code) && !i.fixed) return true;
        return false;
    }

    private static String codes(ProjectLint.Report r) {
        StringBuilder sb = new StringBuilder();
        for (ProjectLint.Issue i : r.issues) sb.append(i.code).append(i.fixed ? "(fixed) " : " ").append(i.path).append("; ");
        return sb.toString();
    }

    private static void lint() {
        Map<String, String> good = goodApp();
        ProjectLint.Report clean = ProjectLint.review(good, new HashSet<>(good.keySet()));
        check(clean.clean(), "a correct project has no errors: " + codes(clean));
        check(clean.score() == 100, "a correct project scores 100, got " + clean.score() + " " + codes(clean));

        Map<String, String> broken = goodApp();
        broken.put("app/src/main/java/com/demo/app/MainActivity.java",
                broken.get("app/src/main/java/com/demo/app/MainActivity.java")
                        .replace("R.layout.activity_main", "R.layout.missing_screen").replace("R.id.title", "R.id.nothing"));
        ProjectLint.Report r1 = ProjectLint.review(broken, new HashSet<>(broken.keySet()));
        check(!r1.clean() && r1.score() < 100, "unknown layout and id are errors: " + codes(r1));
        check(r1.summary().contains("missing_screen"), "the report names the missing layout");

        Map<String, String> noClose = goodApp();
        noClose.put("app/src/main/java/com/demo/app/MainActivity.java",
                noClose.get("app/src/main/java/com/demo/app/MainActivity.java") + "\nclass Extra {\n");
        check(!ProjectLint.review(noClose, new HashSet<>(noClose.keySet())).clean(), "an unclosed brace is an error");

        Map<String, String> badXml = goodApp();
        badXml.put("app/src/main/res/layout/activity_main.xml", "<LinearLayout><TextView></LinearLayout>");
        check(!ProjectLint.review(badXml, new HashSet<>(badXml.keySet())).clean(), "broken XML is an error");

        Map<String, String> noActivity = goodApp();
        noActivity.put("app/src/main/AndroidManifest.xml",
                noActivity.get("app/src/main/AndroidManifest.xml").replace(".MainActivity", ".HomeActivity"));
        ProjectLint.Report r2 = ProjectLint.review(noActivity, new HashSet<>(noActivity.keySet()));
        check(!r2.clean() && r2.summary().contains("HomeActivity"), "a manifest class without a file is an error");

        // Mechanical repairs: android:exported and the INTERNET permission.
        Map<String, String> fixable = goodApp();
        fixable.put("app/src/main/AndroidManifest.xml",
                fixable.get("app/src/main/AndroidManifest.xml").replace(" android:exported=\"true\"", ""));
        fixable.put("app/src/main/java/com/demo/app/MainActivity.java",
                fixable.get("app/src/main/java/com/demo/app/MainActivity.java")
                        .replace("import android.os.Bundle;", "import android.os.Bundle;\nimport java.net.HttpURLConnection;"));
        ProjectLint.Report r3 = ProjectLint.review(fixable, new HashSet<>(fixable.keySet()));
        String fixedManifest = r3.files.get("app/src/main/AndroidManifest.xml");
        check(fixedManifest != null && fixedManifest.contains("android:exported=\"true\""), "exported added: " + codes(r3));
        check(fixedManifest != null && fixedManifest.contains("android.permission.INTERNET"), "INTERNET permission added");
        check(r3.fixedCount() >= 2 && r3.clean(), "repairs are counted and leave no error: " + codes(r3));
        check(fixedManifest == null || RepoEdits.xmlError(fixedManifest) == null, "repaired manifest is well formed");

        Map<String, String> web = new LinkedHashMap<>();
        web.put("index.html", "<html><head><link rel=\"stylesheet\" href=\"style.css\"><script src=\"app.js\"></script>"
                + "<script src=\"https://cdn.example/x.js\"></script></head><body></body></html>");
        web.put("style.css", "body { margin: 0; }");
        ProjectLint.Report r4 = ProjectLint.review(web, new HashSet<>(web.keySet()));
        check(r4.summary().contains("app.js"), "a missing local script is reported: " + codes(r4));
        check(!r4.summary().contains("cdn.example"), "remote scripts are not checked");

        Map<String, String> stub = new LinkedHashMap<>();
        stub.put("a.js", "function go() {\n  // TODO: implement the rest of the code here\n}\n");
        stub.put("empty.css", "   ");
        ProjectLint.Report r5 = ProjectLint.review(stub, new HashSet<>(stub.keySet()));
        check(!r5.issues.isEmpty(), "placeholders and empty files are reported");

        String prompt = ProjectLint.repairPrompt(r1, "build a demo", 6000);
        check(prompt.contains("missing_screen") && prompt.contains("build a demo"), "repair prompt carries the problems and the request");
        check(prompt.length() <= 6400, "repair prompt respects its size");

        Map<String, String> files = new LinkedHashMap<>(broken);
        String reply = "=== FILE: app/src/main/res/layout/missing_screen.xml ===\n<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\">\n"
                + "  <TextView android:id=\"@+id/nothing\"/>\n</LinearLayout>\n=== END ===\n=== DONE ===\n";
        int changed = ProjectLint.applyReply(files, reply);
        check(changed == 1 && files.containsKey("app/src/main/res/layout/missing_screen.xml"), "a repair reply is applied");
        check(ProjectLint.review(files, new HashSet<>(files.keySet())).clean(), "the repaired project passes the review");
        check(ProjectLint.applyReply(files, "=== FILE: ../../etc/passwd ===\nx\n=== END ===\n") == 0, "a path outside the project is refused");
    }

    // ------------------------------------------------------------------ large uploads

    private static void bulk() {
        check(BulkUpload.workers(1) == 1 && BulkUpload.workers(10) == 4, "small projects upload on up to four connections");
        check(BulkUpload.workers(200) == 3 && BulkUpload.workers(1000) == 2, "large projects use fewer connections");
        check(BulkUpload.maxAttempts(10) == 4 && BulkUpload.maxAttempts(500) == 7, "more attempts for large projects");
        check(BulkUpload.isRateLimit(429, ""), "429 is a rate limit");
        check(BulkUpload.isRateLimit(403, "{\"message\":\"You have exceeded a secondary rate limit.\"}"), "secondary limit");
        check(!BulkUpload.isRateLimit(403, "{\"message\":\"Resource not accessible by personal access token\"}"), "a real refusal");
        check(BulkUpload.retryDelayMs(403, "secondary rate limit", 0, 7) == 15000, "first rate-limit wait");
        check(BulkUpload.retryDelayMs(403, "secondary rate limit", 3, 7) == 60000, "rate-limit wait is capped");
        check(BulkUpload.retryDelayMs(403, "Resource not accessible", 0, 7) < 0, "a refusal is final");
        check(BulkUpload.retryDelayMs(401, "", 0, 7) < 0 && BulkUpload.retryDelayMs(413, "", 0, 7) < 0, "bad token and oversize are final");
        check(BulkUpload.retryDelayMs(502, "", 0, 4) > 0 && BulkUpload.retryDelayMs(0, "", 1, 4) > 0, "server and network errors are retried");
        check(BulkUpload.retryDelayMs(502, "", 3, 4) < 0, "attempts run out");
        check(BulkUpload.line(50, 200, false).contains("50/200") && BulkUpload.line(50, 200, false).contains("25%"), "progress line");
        check(BulkUpload.line(1, 0, true).contains("0%"), "no division by zero");
        int reports = 0;
        for (int i = 1; i <= 1000; i++) if (BulkUpload.shouldReport(i, 1000)) reports++;
        check(reports >= 40 && reports <= 60, "about fifty progress updates for 1000 files, got " + reports);
        check(BulkUpload.shouldReport(3, 10) && BulkUpload.shouldReport(1000, 1000), "small projects and the last file always report");
    }

    // ------------------------------------------------------------------ long-term memory

    private static void memory() throws Exception {
        File dir = Files.createTempDirectory("heroes-mem").toFile();
        File file = new File(dir, "long.jsonl");
        LongMemory m = new LongMemory(file);
        check(m.add("My project is called Falcon and uses Kotlin with Jetpack Compose", LongMemory.KIND_USER) != null, "note saved");
        m.add("I always want answers in Arabic", LongMemory.KIND_USER);
        m.add("اسمي أحمد وأعمل على تطبيق لتوصيل الطلبات", LongMemory.KIND_USER);
        m.add("The backend repository is hosted on Supabase", LongMemory.KIND_ASSISTANT);
        check(m.size() == 4, "four notes");
        m.add("my project is called falcon and uses kotlin with jetpack compose.", LongMemory.KIND_USER);
        check(m.size() == 4, "the same note is not stored twice");
        check(m.add("my github token is ghp_abcdefghijklmnopqrstuvwxyz0123456789", LongMemory.KIND_USER) == null, "a token is not remembered");
        check(m.add("password: hunter2hunter2", LongMemory.KIND_USER) == null, "a password is not remembered");
        check(m.add("card 4111 1111 1111 1111", LongMemory.KIND_USER) == null, "a card number is not remembered");
        check(LongMemory.looksSecret("key Xk29dLmQ7vB3nR8tY1wZ5cF6hJ0pS4aGuE2iO9"), "a random key is recognised");
        check(!LongMemory.looksSecret("the entry point is app/src/main/java/com/heroes/gpt/ConsoleActivity.java"), "a file path is not a secret");
        check(!LongMemory.looksSecret("commit 15beddb6e1e7174d1d634ec9b2240a3839d81cf5 fixed it"), "a commit hash is not a secret");

        List<LongMemory.Note> hit = m.recall("which language does the Falcon project use?", 3, 1000);
        check(!hit.isEmpty() && hit.get(0).text.contains("Falcon"), "recall by topic");
        hit = m.recall("where are my repositories hosted", 3, 1000);
        boolean plural = false;
        for (LongMemory.Note n : hit) if (n.text.contains("Supabase")) plural = true;
        check(plural, "a plural matches the singular");
        hit = m.recall("ما هو إسمى؟", 3, 1000);
        boolean arabic = false;
        for (LongMemory.Note n : hit) if (n.text.contains("أحمد")) arabic = true;
        check(arabic, "Arabic spelling variants match");
        hit = m.recall("write a poem about the sea", 5, 1000);
        boolean standing = false, unrelated = false;
        for (LongMemory.Note n : hit) {
            if (n.text.contains("always want answers")) standing = true;
            if (n.text.contains("Supabase")) unrelated = true;
        }
        check(standing, "a standing preference applies to every request");
        check(!unrelated, "unrelated notes stay out");
        check(m.recall("falcon kotlin compose supabase arabic", 10, 60).size() <= 1, "the character budget is kept");

        // A second instance reads what the first one wrote: the memory survives a restart.
        LongMemory again = new LongMemory(file);
        check(again.size() == 4, "notes survive a restart");
        check(again.forget("Falcon Kotlin") == 1 && again.size() == 3, "forget by words");
        check(new LongMemory(file).size() == 3, "forgetting is saved");
        Files.write(file.toPath(), "{broken\n".getBytes(StandardCharsets.UTF_8), java.nio.file.StandardOpenOption.APPEND);
        check(new LongMemory(file).size() == 3, "a damaged line does not lose the rest");

        List<String> asked = LongMemory.fromUser("Please remember that my server runs Ubuntu 22.04");
        check(asked.size() == 1 && asked.get(0).contains("Ubuntu 22.04"), "explicit remember: " + asked);
        asked = LongMemory.fromUser("تذكر أن اسم شركتي النور للتقنية");
        check(asked.size() == 1 && asked.get(0).contains("النور"), "Arabic remember: " + asked);
        asked = LongMemory.fromUser("My name is Sara. How do I sort a list in Python?");
        check(asked.size() == 1 && asked.get(0).toLowerCase().contains("sara"), "a stated name: " + asked);
        check(LongMemory.fromUser("How do I sort a list in Python?").isEmpty(), "an ordinary question saves nothing");

        String reply = "Done.\n[[remember: The user's app is called Falcon]]\n";
        check(LongMemory.tagged(reply).size() == 1 && LongMemory.tagged(reply).get(0).contains("Falcon"), "note tag read");
        check("Done.".equals(LongMemory.strip(reply)), "note tag hidden from the answer");
        check("plain".equals(LongMemory.strip("plain")), "plain text untouched");
        String block = LongMemory.promptBlock(m.recall("falcon", 3, 500));
        check(block.isEmpty() || block.startsWith("LONG-TERM MEMORY"), "prompt block");
        check(LongMemory.promptBlock(new ArrayList<LongMemory.Note>()).isEmpty(), "no notes, no block");

        // The store is bounded and drops the least used note first.
        LongMemory big = new LongMemory(null);
        for (int i = 0; i < 60; i++) big.add("fact number " + i + " about topic" + i + " value" + (i * 7), LongMemory.KIND_USER);
        check(big.size() == 60, "distinct notes are all kept: " + big.size());
        for (File f : dir.listFiles()) f.delete();
        dir.delete();
    }

    // ------------------------------------------------------------------ agent rules

    private static void cautious() {
        for (String ok : new String[]{"ls -la", "cat notes.txt", "grep -rn main src", "find . -name *.java", "df -h",
                "wc -l a.txt b.txt", "ping -c 2 example.com", "uname -a", "env", "grep -e main a.txt"}) {
            check(AgentBridge.checkCautious(ok) == null, "runs without asking: " + ok + " → " + AgentBridge.checkCautious(ok));
        }
        for (String no : new String[]{"rm -rf .", "ls; rm x", "cat a | sh", "echo hi > f", "ls && id", "cat $(which sh)",
                "cat `id`", "bash -c ls", "python -c print(1)", "find . -delete", "find . -exec rm {} +", "/bin/ls",
                "cat ../../secret", "cat ~/.ssh/id_rsa", "cat shared_prefs/x.xml", "FOO=1 ls", "curl http://x", "ping example.com",
                "env FOO=1 sh", "ls\nrm x", "", "sort -o out.txt in.txt", "sort --output=o a", "find . -fprint x", "uniq a b"}) {
            check(AgentBridge.checkCautious(no) != null, "needs approval: " + no.replace('\n', ' '));
        }
    }

    private static void calls() {
        List<AgentBridge.Call> c = AgentBridge.parseCalls("Let me look.\n<tool>{\"name\":\"read_screen\",\"arguments\":{}}</tool>");
        check(c.size() == 1 && "read_screen".equals(c.get(0).tool) && "{}".equals(c.get(0).arguments), "tag form");
        String fenced = "Working.\n```arena-tool\n{\"bridge\":\"arena\",\"version\":1,\"calls\":["
                + "{\"id\":\"call_1\",\"tool\":\"services\",\"arguments\":{}},"
                + "{\"id\":\"call_2\",\"tool\":\"service_api\",\"arguments\":{\"service\":\"netlify\",\"path\":\"/sites\"}}]}\n```\nDone.";
        c = AgentBridge.parseCalls(fenced);
        check(c.size() == 2 && "call_2".equals(c.get(1).id) && c.get(1).arguments.contains("netlify"), "fenced block with two calls");
        c = AgentBridge.parseCalls("```arena-tool\n{\"tool\":\"a_tool\",\"arguments\":{\"x\":1}}\n{\"tool\":\"b_tool\"}\n```");
        check(c.size() == 2 && "b_tool".equals(c.get(1).tool), "one call per line");
        check(AgentBridge.parseCalls("```json\n{\"tool\":\"x\"}\n```").isEmpty(), "ordinary code is not a call");
        check(AgentBridge.parseCalls("<tool>{broken</tool>").isEmpty(), "broken JSON is skipped");
        check(AgentBridge.parseCalls("no tools here").isEmpty() && !AgentBridge.hasCalls(null), "no calls");
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 20; i++) many.append("<tool>{\"name\":\"wait\",\"arguments\":{}}</tool>");
        check(AgentBridge.parseCalls(many.toString()).size() == AgentBridge.MAX_CALLS, "calls per reply are capped");
        check("Working.\n\nDone.".equals(AgentBridge.stripCalls(fenced)), "calls are hidden from the answer");
        String res = AgentBridge.resultBlock(c.get(0), "x".repeat(30000));
        check(res.length() < 12500 && res.contains("cut"), "a long result is shortened");
    }

    private static void customTools() {
        Set<String> builtIn = new HashSet<>(Arrays.asList("search_web", "service_api", "phone_shell", "custom_create", "mcp_call"));
        AgentBridge.Custom c = AgentBridge.Custom.load("");
        check(c.create("news_search", "search the news", "search_web", "{\"engine\":\"brave\"}", builtIn) == null, "tool created");
        check(c.has("news_search") && "search_web".equals(c.wraps("news_search")), "tool stored");
        Map<String, Object> merged = MiniJson.parseObject(c.arguments("news_search", "{\"query\":\"iraq\"}"));
        check("brave".equals(merged.get("engine")) && "iraq".equals(merged.get("query")), "preset and call arguments merged");
        merged = MiniJson.parseObject(c.arguments("news_search", "{\"engine\":\"bing\"}"));
        check("bing".equals(merged.get("engine")), "the call overrides the preset");
        check(c.create("search_web", "", "search_web", "{}", builtIn) != null, "cannot shadow a built-in tool");
        check(c.create("x", "", "search_web", "{}", builtIn) != null, "name too short");
        check(c.create("Bad Name", "", "search_web", "{}", builtIn) != null, "name with a space");
        check(c.create("my_tool", "", "no_such_tool", "{}", builtIn) != null, "unknown tool to wrap");
        check(c.create("my_tool", "", "news_search", "{}", builtIn) != null, "a custom tool cannot wrap a custom tool");
        check(c.create("my_tool", "", "custom_create", "{}", builtIn) != null, "cannot wrap the tool maker");
        check(c.create("my_tool", "", "mcp_call", "{}", builtIn) != null, "cannot wrap an MCP call");
        check(c.create("my_tool", "", "search_web", "[1]", builtIn) != null, "preset must be an object");
        AgentBridge.Custom back = AgentBridge.Custom.load(c.save());
        check(back.size() == 1 && back.has("news_search") && back.describe().contains("search_web"), "registry survives saving");
        check(back.remove("news_search") && back.size() == 0 && !back.remove("news_search"), "tool removed");
        check(AgentBridge.Custom.load("{not json").size() == 0, "damaged registry loads empty");
    }

    private static void routing() {
        Set<String> on = new HashSet<>(Arrays.asList("netlify", "notion", "supabase"));
        check(AgentBridge.looksLikeServiceTask("deploy this site please", on, true), "deploy with a target connected");
        check(AgentBridge.looksLikeServiceTask("انشر الموقع الآن", on, true), "Arabic deploy");
        check(!AgentBridge.looksLikeServiceTask("deploy this site please", new HashSet<String>(), false), "no target, no agent");
        check(AgentBridge.looksLikeServiceTask("create a page in Notion with my notes", on, false), "service with an action");
        check(AgentBridge.looksLikeServiceTask("اعرض جداول Supabase", on, false), "Arabic action on a service");
        check(!AgentBridge.looksLikeServiceTask("what is notion?", on, false), "a question about a service is ordinary chat");
        check(!AgentBridge.looksLikeServiceTask("list my linear issues", on, false), "a service that is not connected");
        check(!AgentBridge.looksLikeServiceTask("write a function to sort an array", on, true), "ordinary coding");
        check(AgentBridge.looksLikeServiceTask("what do you remember about me?", new HashSet<String>(), false), "memory question");
        check(AgentBridge.looksLikeServiceTask("ماذا تتذكر عني", new HashSet<String>(), false), "Arabic memory question");
        check(!AgentBridge.looksLikeServiceTask(null, on, true) && !AgentBridge.looksLikeServiceTask("hi", on, true), "empty input");
    }

    private static void folding() {
        List<String> steps = Arrays.asList("· Reading the screen", "· Tapping element 4", "· Reading the screen",
                "· ✕ Denied by user", "· Reading the screen");
        String line = AgentBridge.fold(steps, false);
        check(line.contains("5 steps") && line.contains("Reading the screen ×3") && line.contains("1 failed"), "folded line: " + line);
        check(!line.contains("\n"), "one line");
        check(AgentBridge.fold(Arrays.asList("· Searching the web"), false).startsWith("✓ 1 step ·"), "single step");
        check(AgentBridge.fold(steps, true).contains("خطوة"), "Arabic line");
        check(AgentBridge.fold(new ArrayList<String>(), false).isEmpty(), "nothing to fold");
    }

    // ------------------------------------------------------------------ MCP client

    private static void mcp() throws Exception {
        check(McpClient.checkUrl("https://mcp.example.com/mcp") == null, "https server");
        check(McpClient.checkUrl("http://127.0.0.1:8765/mcp") == null, "local server");
        check(McpClient.checkUrl("http://example.com/mcp") != null, "plain http to another host is refused");
        check(McpClient.checkUrl("http://127.0.0.1.evil.example/mcp") != null, "look-alike host is refused");
        check(McpClient.checkUrl("https://user:pw@example.com/") != null, "credentials in the address are refused");
        check(McpClient.checkUrl("file:///etc/passwd") != null && McpClient.checkUrl("") != null, "other schemes are refused");

        Fake f = new Fake();
        try {
            f.on("POST /mcp",
                    "200|{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"protocolVersion\":\"2025-03-26\",\"capabilities\":{}}}",
                    "202|",
                    "200|event: message\ndata: {\"jsonrpc\":\"2.0\",\"id\":2,\"result\":{\"tools\":[{\"name\":\"echo\",\"description\":\"says it back\",\"inputSchema\":{\"type\":\"object\"}}]}}\n\n",
                    "200|{\"jsonrpc\":\"2.0\",\"id\":3,\"result\":{\"content\":[{\"type\":\"text\",\"text\":\"hello\"}]}}",
                    "200|{\"jsonrpc\":\"2.0\",\"id\":4,\"result\":{\"isError\":true,\"content\":[{\"type\":\"text\",\"text\":\"boom\"}]}}",
                    "200|{\"jsonrpc\":\"2.0\",\"id\":5,\"error\":{\"code\":-32601,\"message\":\"Method not found\"}}");
            McpClient c = new McpClient(f.base() + "/mcp", "secret", 5000);
            List<McpClient.Tool> tools = c.tools();
            check(tools.size() == 1 && "echo".equals(tools.get(0).name), "tools listed from an event stream");
            check("hello".equals(c.call("echo", "{\"text\":\"hello\"}")), "tool called");
            String err = "";
            try { c.call("echo", "{}"); } catch (McpClient.McpException e) { err = e.getMessage(); }
            check("boom".equals(err), "a tool error is reported");
            err = "";
            try { c.call("nope", "{}"); } catch (McpClient.McpException e) { err = e.getMessage(); }
            check(err.contains("Method not found"), "a protocol error is reported");
            err = "";
            try { c.call("echo", "[1]"); } catch (McpClient.McpException e) { err = e.getMessage(); }
            check(err.contains("JSON object"), "arguments must be an object");
            check("Bearer secret".equals(f.auth.get(0)), "the credential is sent");
            String sent = new String(f.bodies.get("POST /mcp"), StandardCharsets.UTF_8);
            check(sent.contains("\"jsonrpc\":\"2.0\""), "JSON-RPC requests");
        } finally {
            f.stop();
        }
        check(McpClient.lastEventData("data: {\"id\":1}\n\ndata: {\"id\":2,\"x\":1}\n\n", 2).contains("\"x\":1"), "the matching event is chosen");

        // A server that never answers is given up on at the time limit.
        java.net.ServerSocket silent = new java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"));
        try {
            McpClient slow = new McpClient("http://127.0.0.1:" + silent.getLocalPort() + "/mcp", "", 2000);
            long t0 = System.currentTimeMillis();
            boolean timedOut = false;
            try { slow.tools(); } catch (java.io.IOException e) { timedOut = true; }
            long took = System.currentTimeMillis() - t0;
            check(timedOut && took < 8000, "a silent server times out (" + took + " ms)");
        } finally {
            silent.close();
        }
    }
}
