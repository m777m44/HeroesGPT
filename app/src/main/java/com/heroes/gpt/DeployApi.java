package com.heroes.gpt;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * v30 — deployment clients for the services in the Plugins menu.
 *
 * <ul>
 *   <li><b>Netlify</b>: a web project becomes a live site (zip deploy).</li>
 *   <li><b>Cloudflare</b>: a Worker script, a static site served by a Worker, a Pages project,
 *       R2 buckets and objects.</li>
 *   <li><b>Render</b>: a static site or web service built from a GitHub repository.</li>
 *   <li><b>Supabase</b>: projects, SQL, Edge Functions.</li>
 * </ul>
 * Every method speaks the service's public REST API with the token the user connected. Plain
 * Java with replaceable base addresses, so the JVM suite runs each flow against a local server.
 */
public final class DeployApi {

    private DeployApi() { }

    // Replaceable in tests.
    static volatile String NETLIFY = "https://api.netlify.com/api/v1";
    static volatile String CLOUDFLARE = "https://api.cloudflare.com/client/v4";
    static volatile String RENDER = "https://api.render.com/v1";
    static volatile String SUPABASE = "https://api.supabase.com/v1";
    /** Pause between status polls, in milliseconds. */
    static volatile long POLL_MS = 3000;

    /** Largest project a Worker can carry as embedded files (the free plan allows 3 MB compressed). */
    public static final int WORKER_SITE_LIMIT = 6 * 1024 * 1024;

    /** Outcome of a deployment. */
    public static final class Result {
        /** Public address, "" when the service gave none. */
        public String url = "";
        /** Identifier on the service: site id, script name, service id, function slug. */
        public String id = "";
        /** State reported by the service, for example ready, live, building. */
        public String state = "";
        /** Extra lines for the user. */
        public String detail = "";

        @Override public String toString() {
            StringBuilder sb = new StringBuilder();
            if (!url.isEmpty()) sb.append(url);
            if (!state.isEmpty()) sb.append(sb.length() > 0 ? " · " : "").append(state);
            if (!id.isEmpty()) sb.append(sb.length() > 0 ? " · " : "").append("id ").append(id);
            if (!detail.isEmpty()) sb.append(sb.length() > 0 ? "\n" : "").append(detail);
            return sb.toString();
        }
    }

    /** A failure with a message that can be shown to the user. */
    public static final class DeployException extends Exception {
        public final int code;

        public DeployException(String message, int code) {
            super(message);
            this.code = code;
        }
    }

    /** Called with a short progress line; may be null. */
    public interface Progress {
        void line(String text);
    }

    // ------------------------------------------------------------------ shared

    private static Map<String, String> bearer(String token) {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Authorization", "Bearer " + (token == null ? "" : token.trim()));
        h.put("Accept", "application/json");
        return h;
    }

    private static void say(Progress p, String text) {
        if (p != null) {
            try { p.line(text); } catch (Throwable ignored) { }
        }
    }

    private static DeployException fail(String what, HttpKit.Response r) {
        String why = HttpKit.errorText(r);
        if (r.code == 401 || r.code == 403) {
            why += " — the token was refused or lacks the permission for this call.";
        }
        return new DeployException(what + ": " + why, r.code);
    }

    private static Map<String, Object> object(HttpKit.Response r) {
        Map<String, Object> o = MiniJson.parseObject(r.body());
        return o == null ? new LinkedHashMap<String, Object>() : o;
    }

    private static void pause() throws DeployException {
        try {
            Thread.sleep(POLL_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DeployException("Stopped.", 0);
        }
    }

    /**
     * A name the hosting services accept: lower-case letters, digits and single dashes, at most
     * 58 characters, never empty.
     */
    public static String safeName(String raw) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.US);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) sb.append(c);
            else if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '-') sb.append('-');
        }
        while (sb.length() > 0 && sb.charAt(sb.length() - 1) == '-') sb.setLength(sb.length() - 1);
        if (sb.length() > 58) sb.setLength(58);
        while (sb.length() > 0 && sb.charAt(sb.length() - 1) == '-') sb.setLength(sb.length() - 1);
        if (sb.length() == 0) return "heroes-app";
        if (sb.charAt(0) >= '0' && sb.charAt(0) <= '9') sb.insert(0, "app-");
        return sb.toString();
    }

    /**
     * Normalises project paths for a web root: forward slashes, no leading slash, nothing that
     * climbs out. When no file is called index.html at the root but exactly one HTML file
     * exists, it is published as index.html too.
     *
     * @throws DeployException when a path is unusable or the project is empty
     */
    public static Map<String, byte[]> webRoot(Map<String, byte[]> files) throws DeployException {
        Map<String, byte[]> out = new TreeMap<>();
        if (files != null) {
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                if (e.getKey() == null || e.getValue() == null) continue;
                String p = e.getKey().replace('\\', '/');
                while (p.startsWith("/")) p = p.substring(1);
                while (p.startsWith("./")) p = p.substring(2);
                if (p.isEmpty() || p.endsWith("/")) continue;
                for (String seg : p.split("/")) {
                    if (seg.equals("..") || seg.isEmpty()) {
                        throw new DeployException("Unusable file path: " + e.getKey(), 0);
                    }
                }
                out.put(p, e.getValue());
            }
        }
        if (out.isEmpty()) throw new DeployException("The project has no files to publish.", 0);
        if (!out.containsKey("index.html")) {
            String only = null;
            int count = 0;
            for (String p : out.keySet()) {
                String low = p.toLowerCase(Locale.US);
                if (low.endsWith(".html") || low.endsWith(".htm")) {
                    count++;
                    if (only == null || p.indexOf('/') < 0 && only.indexOf('/') >= 0) only = p;
                    if (low.equals("index.htm") || low.endsWith("/index.html")) { only = p; count = 1; break; }
                }
            }
            if (only == null) {
                throw new DeployException("The project has no HTML page, so there is nothing a browser could open.", 0);
            }
            if (count == 1 || only.indexOf('/') < 0) {
                out.put("index.html", out.get(only));
                // A page inside a folder (web/index.html): its neighbours are published beside it
                // too, so relative links such as style.css keep working.
                int cut = only.lastIndexOf('/');
                if (cut > 0) {
                    String folder = only.substring(0, cut + 1);
                    for (Map.Entry<String, byte[]> e : new TreeMap<>(out).entrySet()) {
                        if (!e.getKey().startsWith(folder)) continue;
                        String moved = e.getKey().substring(folder.length());
                        if (!moved.isEmpty() && !out.containsKey(moved)) out.put(moved, e.getValue());
                    }
                }
            }
            else throw new DeployException("The project has several HTML pages and none is index.html.", 0);
        }
        return out;
    }

    /** A zip archive of the files (deflate). */
    public static byte[] zip(Map<String, byte[]> files) {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(buf)) {
            for (Map.Entry<String, byte[]> e : new TreeMap<>(files).entrySet()) {
                ZipEntry ze = new ZipEntry(e.getKey());
                ze.setTime(315532800000L + 86400000L); // a fixed date: equal input, equal archive
                z.putNextEntry(ze);
                z.write(e.getValue());
                z.closeEntry();
            }
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        return buf.toByteArray();
    }

    /** MIME type by file extension. */
    public static String contentType(String path) {
        String p = path == null ? "" : path.toLowerCase(Locale.US);
        int dot = p.lastIndexOf('.');
        String ext = dot < 0 ? "" : p.substring(dot + 1);
        switch (ext) {
            case "html": case "htm": return "text/html; charset=utf-8";
            case "css": return "text/css; charset=utf-8";
            case "js": case "mjs": return "text/javascript; charset=utf-8";
            case "json": case "map": return "application/json; charset=utf-8";
            case "webmanifest": return "application/manifest+json";
            case "svg": return "image/svg+xml";
            case "png": return "image/png";
            case "jpg": case "jpeg": return "image/jpeg";
            case "gif": return "image/gif";
            case "webp": return "image/webp";
            case "ico": return "image/x-icon";
            case "txt": case "md": return "text/plain; charset=utf-8";
            case "xml": return "application/xml; charset=utf-8";
            case "wasm": return "application/wasm";
            case "woff": return "font/woff";
            case "woff2": return "font/woff2";
            case "ttf": return "font/ttf";
            case "mp3": return "audio/mpeg";
            case "mp4": return "video/mp4";
            case "pdf": return "application/pdf";
            default: return "application/octet-stream";
        }
    }

    // ------------------------------------------------------------------ Netlify

    /**
     * Publishes a web project as a Netlify site. A site with this name that belongs to the
     * account is updated; otherwise it is created (with a suffix when the name is taken).
     */
    public static Result netlifyDeploy(String token, String siteName, Map<String, byte[]> files, Progress p)
            throws IOException, DeployException {
        Map<String, byte[]> root = webRoot(files);
        String name = safeName(siteName);
        Map<String, String> h = bearer(token);

        say(p, "Netlify: looking for the site " + name);
        String siteId = "";
        String siteUrl = "";
        HttpKit.Response r = HttpKit.send("GET", NETLIFY + "/sites?filter=all&name=" + PluginCatalog.enc(name), h, null);
        if (r.code == 401) throw fail("Netlify sign-in", r);
        if (r.ok()) {
            List<Object> sites = MiniJson.asArray(safeParse(r.body()));
            if (sites != null) {
                for (Object s : sites) {
                    Map<String, Object> so = MiniJson.asObject(s);
                    if (so != null && name.equals(MiniJson.str(so, "name"))) {
                        siteId = MiniJson.str(so, "id");
                        siteUrl = firstNonEmpty(MiniJson.str(so, "ssl_url"), MiniJson.str(so, "url"));
                    }
                }
            }
        }
        if (siteId.isEmpty()) {
            say(p, "Netlify: creating the site");
            r = HttpKit.json("POST", NETLIFY + "/sites", h, MiniJson.write(MiniJson.object("name", name)));
            if (r.code == 422) {
                // The name belongs to someone else.
                String alt = name.length() > 50 ? name.substring(0, 50) : name;
                alt = alt + "-" + Long.toString(System.nanoTime() & 0xFFFFFF, 36);
                r = HttpKit.json("POST", NETLIFY + "/sites", h, MiniJson.write(MiniJson.object("name", alt)));
            }
            if (!r.ok()) throw fail("Netlify could not create the site", r);
            Map<String, Object> so = object(r);
            siteId = MiniJson.str(so, "id");
            siteUrl = firstNonEmpty(MiniJson.str(so, "ssl_url"), MiniJson.str(so, "url"));
            if (siteId.isEmpty()) throw new DeployException("Netlify answered without a site id.", r.code);
        }

        say(p, "Netlify: uploading " + root.size() + " files");
        Map<String, String> zh = new LinkedHashMap<>(h);
        zh.put("Content-Type", "application/zip");
        r = HttpKit.send("POST", NETLIFY + "/sites/" + siteId + "/deploys", zh, zip(root), 20000, 180000, false);
        if (!r.ok()) throw fail("Netlify refused the upload", r);
        Map<String, Object> dep = object(r);
        String deployId = MiniJson.str(dep, "id");
        String state = MiniJson.str(dep, "state");
        if (siteUrl.isEmpty()) siteUrl = firstNonEmpty(MiniJson.str(dep, "ssl_url"), MiniJson.str(dep, "url"));

        for (int i = 0; i < 40 && !deployId.isEmpty() && !isFinal(state, "ready", "error"); i++) {
            pause();
            HttpKit.Response s = HttpKit.send("GET", NETLIFY + "/deploys/" + deployId, h, null);
            if (!s.ok()) break;
            Map<String, Object> so = object(s);
            state = MiniJson.str(so, "state", state);
            say(p, "Netlify: " + state);
            if ("error".equals(state)) {
                throw new DeployException("Netlify reported an error for this deploy: "
                        + firstNonEmpty(MiniJson.str(so, "error_message"), "no reason given"), 0);
            }
        }
        Result out = new Result();
        out.id = siteId;
        out.url = siteUrl;
        out.state = state;
        if (!"ready".equals(state)) out.detail = "Netlify is still processing the upload; the address works once it is ready.";
        return out;
    }

    // ------------------------------------------------------------------ Cloudflare

    /** The first account the token can see. */
    public static String cloudflareAccount(String token) throws IOException, DeployException {
        HttpKit.Response r = HttpKit.send("GET", CLOUDFLARE + "/accounts?per_page=5", bearer(token), null);
        if (!r.ok()) throw fail("Cloudflare could not list the accounts of this token", r);
        Object id = MiniJson.path(safeParse(r.body()), "result.0.id");
        if (id == null || String.valueOf(id).isEmpty()) {
            throw new DeployException("This Cloudflare token sees no account. Give it the permission "
                    + "\"Account Settings: Read\" or state the account ID.", r.code);
        }
        return String.valueOf(id);
    }

    /**
     * Uploads a Worker (ES module) and switches on its workers.dev address.
     *
     * @param moduleSource JavaScript with {@code export default { fetch() {...} }}
     */
    public static Result cloudflareWorker(String token, String accountId, String scriptName,
                                          String moduleSource, Progress p) throws IOException, DeployException {
        String name = safeName(scriptName);
        String base = CLOUDFLARE + "/accounts/" + accountId + "/workers";
        Map<String, String> h = bearer(token);

        say(p, "Cloudflare: uploading the Worker " + name);
        String boundary = HttpKit.newBoundary();
        List<HttpKit.Part> parts = new ArrayList<>();
        String metadata = MiniJson.write(MiniJson.object(
                "main_module", "worker.js", "compatibility_date", "2024-09-23"));
        parts.add(new HttpKit.Part("metadata", null, "application/json", metadata.getBytes(StandardCharsets.UTF_8)));
        parts.add(new HttpKit.Part("worker.js", "worker.js", "application/javascript+module",
                moduleSource.getBytes(StandardCharsets.UTF_8)));
        Map<String, String> mh = new LinkedHashMap<>(h);
        mh.put("Content-Type", "multipart/form-data; boundary=" + boundary);
        HttpKit.Response r = HttpKit.send("PUT", base + "/scripts/" + name, mh,
                HttpKit.multipart(boundary, parts), 20000, 180000, false);
        if (!r.ok()) throw fail("Cloudflare refused the Worker", r);

        Result out = new Result();
        out.id = name;
        out.state = "uploaded";

        r = HttpKit.json("POST", base + "/scripts/" + name + "/subdomain", h,
                MiniJson.write(MiniJson.object("enabled", Boolean.TRUE)));
        boolean routed = r.ok();
        r = HttpKit.send("GET", base + "/subdomain", h, null);
        Object sub = r.ok() ? MiniJson.path(safeParse(r.body()), "result.subdomain") : null;
        if (routed && sub != null && !String.valueOf(sub).isEmpty()) {
            out.url = "https://" + name + "." + sub + ".workers.dev";
            out.state = "live";
        } else {
            out.detail = "The Worker is uploaded, but this account has no workers.dev subdomain yet. "
                    + "Open Workers & Pages once in the Cloudflare dashboard to choose one.";
        }
        return out;
    }

    /** Publishes a web project as a Worker that serves the files it carries. */
    public static Result cloudflareSite(String token, String accountId, String name, Map<String, byte[]> files,
                                        Progress p) throws IOException, DeployException {
        return cloudflareWorker(token, accountId, name, staticSiteWorker(webRoot(files)), p);
    }

    /**
     * Source of a Worker that serves {@code files}. Each file travels as base64 with its MIME
     * type; a path without an extension that matches nothing falls back to index.html, so
     * single-page apps keep working after a reload.
     *
     * @throws DeployException when the project is larger than {@link #WORKER_SITE_LIMIT}
     */
    public static String staticSiteWorker(Map<String, byte[]> files) throws DeployException {
        long total = 0;
        for (byte[] b : files.values()) total += b.length;
        if (total > WORKER_SITE_LIMIT) {
            throw new DeployException("The project is " + (total / 1024) + " KB; a Worker can carry about "
                    + (WORKER_SITE_LIMIT / 1024) + " KB of files. Publish it to Netlify, or put large media in R2.", 0);
        }
        StringBuilder sb = new StringBuilder(64 + (int) (total * 4 / 3));
        sb.append("// Generated by HeroesGPT: a static site served by a Worker.\n");
        sb.append("const FILES = {\n");
        for (Map.Entry<String, byte[]> e : new TreeMap<>(files).entrySet()) {
            sb.append("  ").append(MiniJson.quote("/" + e.getKey())).append(": [")
                    .append(MiniJson.quote(contentType(e.getKey()))).append(", ")
                    .append(MiniJson.quote(Base64.getEncoder().encodeToString(e.getValue()))).append("],\n");
        }
        sb.append("};\n");
        sb.append("const cache = new Map();\n");
        sb.append("function bytes(path) {\n");
        sb.append("  let b = cache.get(path);\n");
        sb.append("  if (!b) {\n");
        sb.append("    const bin = atob(FILES[path][1]);\n");
        sb.append("    b = new Uint8Array(bin.length);\n");
        sb.append("    for (let i = 0; i < bin.length; i++) b[i] = bin.charCodeAt(i);\n");
        sb.append("    cache.set(path, b);\n");
        sb.append("  }\n");
        sb.append("  return b;\n");
        sb.append("}\n");
        sb.append("export default {\n");
        sb.append("  async fetch(request) {\n");
        sb.append("    if (request.method !== 'GET' && request.method !== 'HEAD') {\n");
        sb.append("      return new Response('Method not allowed', { status: 405, headers: { Allow: 'GET, HEAD' } });\n");
        sb.append("    }\n");
        sb.append("    let path;\n");
        sb.append("    try { path = decodeURIComponent(new URL(request.url).pathname); } catch (e) { path = '/'; }\n");
        sb.append("    if (path.endsWith('/')) path += 'index.html';\n");
        sb.append("    let status = 200;\n");
        sb.append("    if (!FILES[path]) {\n");
        sb.append("      if (FILES[path + '.html']) path += '.html';\n");
        sb.append("      else if (FILES[path + '/index.html']) path += '/index.html';\n");
        sb.append("      else if (!/\\.[a-z0-9]+$/i.test(path)) path = '/index.html';\n");
        sb.append("      else if (FILES['/404.html']) { path = '/404.html'; status = 404; }\n");
        sb.append("      else return new Response('Not found', { status: 404 });\n");
        sb.append("    }\n");
        sb.append("    const headers = {\n");
        sb.append("      'Content-Type': FILES[path][0],\n");
        sb.append("      'Cache-Control': path.endsWith('.html') ? 'no-cache' : 'public, max-age=3600',\n");
        sb.append("      'X-Content-Type-Options': 'nosniff',\n");
        sb.append("    };\n");
        sb.append("    return new Response(request.method === 'HEAD' ? null : bytes(path), { status, headers });\n");
        sb.append("  },\n");
        sb.append("};\n");
        return sb.toString();
    }

    /** Creates a Pages project (or finds the existing one) and returns its pages.dev address. */
    public static Result cloudflarePagesProject(String token, String accountId, String projectName, Progress p)
            throws IOException, DeployException {
        String name = safeName(projectName);
        String base = CLOUDFLARE + "/accounts/" + accountId + "/pages/projects";
        Map<String, String> h = bearer(token);
        say(p, "Cloudflare Pages: creating the project " + name);
        HttpKit.Response r = HttpKit.json("POST", base, h,
                MiniJson.write(MiniJson.object("name", name, "production_branch", "main")));
        if (!r.ok()) {
            HttpKit.Response existing = HttpKit.send("GET", base + "/" + name, h, null);
            if (!existing.ok()) throw fail("Cloudflare Pages refused the project", r);
            r = existing;
        }
        Result out = new Result();
        out.id = name;
        Object sub = MiniJson.path(safeParse(r.body()), "result.subdomain");
        if (sub != null && !String.valueOf(sub).isEmpty()) out.url = "https://" + sub;
        out.state = "project ready";
        out.detail = "The Pages project exists. Connect it to a Git repository in the dashboard, "
                + "or publish the files as a Worker site instead.";
        return out;
    }

    /** Creates an R2 bucket; an existing bucket of the account is not an error. */
    public static Result cloudflareR2Bucket(String token, String accountId, String bucket, Progress p)
            throws IOException, DeployException {
        String name = safeName(bucket);
        say(p, "Cloudflare R2: creating the bucket " + name);
        HttpKit.Response r = HttpKit.json("POST", CLOUDFLARE + "/accounts/" + accountId + "/r2/buckets",
                bearer(token), MiniJson.write(MiniJson.object("name", name)));
        Result out = new Result();
        out.id = name;
        if (r.ok()) out.state = "created";
        else if (r.code == 409) out.state = "exists";
        else throw fail("Cloudflare R2 refused the bucket", r);
        return out;
    }

    /** Stores one object in an R2 bucket. */
    public static Result cloudflareR2Put(String token, String accountId, String bucket, String key,
                                         byte[] content, String type, Progress p)
            throws IOException, DeployException {
        String k = key == null ? "" : key.replace('\\', '/');
        while (k.startsWith("/")) k = k.substring(1);
        if (k.isEmpty() || k.contains("..")) throw new DeployException("Unusable object key: " + key, 0);
        StringBuilder path = new StringBuilder();
        for (String seg : k.split("/")) {
            if (path.length() > 0) path.append('/');
            path.append(PluginCatalog.enc(seg));
        }
        say(p, "Cloudflare R2: storing " + k);
        Map<String, String> h = bearer(token);
        h.put("Content-Type", type == null || type.isEmpty() ? contentType(k) : type);
        HttpKit.Response r = HttpKit.send("PUT", CLOUDFLARE + "/accounts/" + accountId + "/r2/buckets/"
                + safeName(bucket) + "/objects/" + path, h, content == null ? new byte[0] : content,
                20000, 180000, false);
        if (!r.ok()) throw fail("Cloudflare R2 refused the object", r);
        Result out = new Result();
        out.id = safeName(bucket) + "/" + k;
        out.state = "stored";
        return out;
    }

    // ------------------------------------------------------------------ Render

    /** Identifier of the first workspace of the API key. */
    public static String renderOwner(String token) throws IOException, DeployException {
        HttpKit.Response r = HttpKit.send("GET", RENDER + "/owners?limit=1", bearer(token), null);
        if (!r.ok()) throw fail("Render could not list the workspaces of this key", r);
        Object id = MiniJson.path(safeParse(r.body()), "0.owner.id");
        if (id == null) throw new DeployException("This Render key sees no workspace.", r.code);
        return String.valueOf(id);
    }

    /**
     * Publishes a GitHub repository on Render. A service with this name is redeployed;
     * otherwise it is created.
     *
     * @param kind         "static" for a static site, anything else for a web service
     * @param buildCommand may be "" (static sites without a build step)
     * @param publishPath  folder to serve for a static site, "." for the repository root
     * @param runtime      runtime of a web service: node, python, docker, go, ruby, rust, elixir
     * @param startCommand start command of a web service
     */
    public static Result renderDeploy(String token, String serviceName, String repoUrl, String branch,
                                      String kind, String buildCommand, String publishPath,
                                      String runtime, String startCommand, Progress p)
            throws IOException, DeployException {
        if (repoUrl == null || !repoUrl.startsWith("https://")) {
            throw new DeployException("Render builds from a Git repository. Push the project to GitHub first "
                    + "and give its https address.", 0);
        }
        String name = safeName(serviceName);
        Map<String, String> h = bearer(token);
        boolean isStatic = kind == null || kind.isEmpty() || kind.toLowerCase(Locale.US).startsWith("static");

        say(p, "Render: looking for the service " + name);
        String serviceId = "";
        String url = "";
        HttpKit.Response r = HttpKit.send("GET", RENDER + "/services?limit=20&name=" + PluginCatalog.enc(name), h, null);
        if (r.code == 401) throw fail("Render sign-in", r);
        if (r.ok()) {
            List<Object> list = MiniJson.asArray(safeParse(r.body()));
            if (list != null) {
                for (Object o : list) {
                    Map<String, Object> svc = MiniJson.obj(MiniJson.asObject(o), "service");
                    if (svc != null && name.equals(MiniJson.str(svc, "name"))) {
                        serviceId = MiniJson.str(svc, "id");
                        url = MiniJson.str(MiniJson.obj(svc, "serviceDetails"), "url");
                    }
                }
            }
        }

        String deployId = "";
        if (serviceId.isEmpty()) {
            say(p, "Render: creating the service");
            Map<String, Object> details = new LinkedHashMap<>();
            if (isStatic) {
                details.put("buildCommand", buildCommand == null ? "" : buildCommand);
                details.put("publishPath", publishPath == null || publishPath.isEmpty() ? "." : publishPath);
            } else {
                details.put("runtime", runtime == null || runtime.isEmpty() ? "node" : runtime);
                details.put("plan", "free");
                details.put("envSpecificDetails", MiniJson.object(
                        "buildCommand", buildCommand == null ? "" : buildCommand,
                        "startCommand", startCommand == null ? "" : startCommand));
            }
            Map<String, Object> body = MiniJson.object(
                    "type", isStatic ? "static_site" : "web_service",
                    "name", name,
                    "ownerId", renderOwner(token),
                    "repo", repoUrl,
                    "branch", branch == null || branch.isEmpty() ? "main" : branch,
                    "autoDeploy", "yes",
                    "serviceDetails", details);
            r = HttpKit.json("POST", RENDER + "/services", h, MiniJson.write(body));
            if (!r.ok()) throw fail("Render could not create the service", r);
            Map<String, Object> o = object(r);
            Map<String, Object> svc = MiniJson.obj(o, "service");
            serviceId = MiniJson.str(svc, "id");
            url = MiniJson.str(MiniJson.obj(svc, "serviceDetails"), "url");
            deployId = MiniJson.str(o, "deployId");
            if (serviceId.isEmpty()) throw new DeployException("Render answered without a service id.", r.code);
        } else {
            say(p, "Render: starting a new deploy");
            r = HttpKit.json("POST", RENDER + "/services/" + serviceId + "/deploys", h, "{}");
            if (!r.ok()) throw fail("Render could not start the deploy", r);
            deployId = MiniJson.str(object(r), "id");
        }

        String state = "created";
        for (int i = 0; i < 60 && !deployId.isEmpty(); i++) {
            HttpKit.Response s = HttpKit.send("GET", RENDER + "/services/" + serviceId + "/deploys/" + deployId, h, null);
            if (!s.ok()) break;
            state = MiniJson.str(object(s), "status", state);
            say(p, "Render: " + state);
            if (isFinal(state, "live", "build_failed", "update_failed", "canceled", "deactivated", "pre_deploy_failed")) break;
            pause();
        }
        if (state.endsWith("_failed") || "canceled".equals(state)) {
            throw new DeployException("Render reported " + state + " for this deploy. Open the service's "
                    + "logs on Render for the reason.", 0);
        }
        Result out = new Result();
        out.id = serviceId;
        out.url = url == null ? "" : url;
        out.state = state;
        if (!"live".equals(state)) out.detail = "Render is still building; the address works once the deploy is live.";
        return out;
    }

    // ------------------------------------------------------------------ Supabase

    /** Projects of the account as "ref · name · region · status" lines. */
    public static List<String> supabaseProjects(String token) throws IOException, DeployException {
        HttpKit.Response r = HttpKit.send("GET", SUPABASE + "/projects", bearer(token), null);
        if (!r.ok()) throw fail("Supabase could not list the projects", r);
        List<String> out = new ArrayList<>();
        List<Object> list = MiniJson.asArray(safeParse(r.body()));
        if (list != null) {
            for (Object o : list) {
                Map<String, Object> pr = MiniJson.asObject(o);
                if (pr == null) continue;
                out.add(firstNonEmpty(MiniJson.str(pr, "id"), MiniJson.str(pr, "ref")) + " · " + MiniJson.str(pr, "name")
                        + " · " + MiniJson.str(pr, "region") + " · " + MiniJson.str(pr, "status"));
            }
        }
        return out;
    }

    /** Reference of the project to use: the given one, or the only project of the account. */
    public static String supabaseRef(String token, String wanted) throws IOException, DeployException {
        if (wanted != null && !wanted.trim().isEmpty()) return wanted.trim();
        List<String> all = supabaseProjects(token);
        if (all.isEmpty()) throw new DeployException("This Supabase account has no project yet. Create one on supabase.com first.", 0);
        if (all.size() > 1) {
            StringBuilder sb = new StringBuilder("This account has several Supabase projects; name the one to use:");
            for (String s : all) sb.append("\n").append(s);
            throw new DeployException(sb.toString(), 0);
        }
        return all.get(0).substring(0, all.get(0).indexOf(" · "));
    }

    /** Runs SQL on a project's database and returns the service's JSON answer. */
    public static String supabaseSql(String token, String ref, String sql) throws IOException, DeployException {
        if (sql == null || sql.trim().isEmpty()) throw new DeployException("No SQL was given.", 0);
        HttpKit.Response r = HttpKit.json("POST", SUPABASE + "/projects/" + ref + "/database/query",
                bearer(token), MiniJson.write(MiniJson.object("query", sql)));
        if (!r.ok()) throw fail("Supabase refused the SQL", r);
        return r.body();
    }

    /** Deploys one Edge Function (TypeScript for Deno) and returns its address. */
    public static Result supabaseFunction(String token, String ref, String slug, String source,
                                          boolean verifyJwt, Progress p) throws IOException, DeployException {
        if (source == null || source.trim().isEmpty()) throw new DeployException("The function has no source.", 0);
        String name = safeName(slug);
        say(p, "Supabase: deploying the function " + name);
        String boundary = HttpKit.newBoundary();
        List<HttpKit.Part> parts = new ArrayList<>();
        String metadata = MiniJson.write(MiniJson.object(
                "entrypoint_path", "index.ts", "name", name, "verify_jwt", verifyJwt));
        parts.add(new HttpKit.Part("metadata", null, "application/json", metadata.getBytes(StandardCharsets.UTF_8)));
        parts.add(new HttpKit.Part("file", "index.ts", "application/typescript", source.getBytes(StandardCharsets.UTF_8)));
        Map<String, String> h = bearer(token);
        h.put("Content-Type", "multipart/form-data; boundary=" + boundary);
        HttpKit.Response r = HttpKit.send("POST", SUPABASE + "/projects/" + ref + "/functions/deploy?slug="
                + PluginCatalog.enc(name), h, HttpKit.multipart(boundary, parts), 20000, 180000, false);
        if (!r.ok()) throw fail("Supabase refused the function", r);
        Map<String, Object> o = object(r);
        Result out = new Result();
        out.id = firstNonEmpty(MiniJson.str(o, "slug"), name);
        out.state = firstNonEmpty(MiniJson.str(o, "status"), "deployed");
        out.url = "https://" + ref + ".supabase.co/functions/v1/" + out.id;
        return out;
    }

    // ------------------------------------------------------------------ small helpers

    private static Object safeParse(String body) {
        try {
            return MiniJson.parse(body);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String firstNonEmpty(String a, String b) {
        return a != null && !a.isEmpty() ? a : (b == null ? "" : b);
    }

    private static boolean isFinal(String state, String... finals) {
        for (String f : finals) if (f.equals(state)) return true;
        return false;
    }
}
