package com.heroes.gpt;

import android.content.Context;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * v30 — publishes a project to a service the user connected in the Plugins menu, with that
 * service's stored token. The network work is {@link DeployApi}; this class picks the token,
 * turns the project's files into what the service expects and reports in plain words.
 *
 * Nothing here asks the user: callers confirm with the user before they call {@link #deploy}.
 */
public final class Deployer {

    private Deployer() { }

    public static final String[] TARGETS = {"netlify", "cloudflare", "railway", "render", "supabase"};

    /** What to publish. Unused fields stay empty. */
    public static final class Job {
        /** netlify, cloudflare, railway, render or supabase. */
        public String target = "";
        /** Site, Worker or service name. */
        public String name = "";
        /** Project files (path → bytes) for Netlify and Cloudflare. */
        public final Map<String, byte[]> files = new LinkedHashMap<>();
        /** Cloudflare: "site" (default), "worker" (files hold one module), "pages" or "r2". */
        public String mode = "";
        /** Render and Railway: https address of the Git repository and its branch; Render also uses the settings. */
        public String repoUrl = "", branch = "", kind = "static", buildCommand = "", publishPath = ".",
                runtime = "node", startCommand = "";
        /** Supabase: project ref (may be empty when the account has one project), SQL and/or one function. */
        public String projectRef = "", sql = "", functionName = "", functionSource = "";
        public boolean verifyJwt = true;
    }

    public static boolean connected(Context c, String target) {
        return PluginCatalog.isDeployTarget(target) && OAuthClient.isConnected(c, target);
    }

    /** The connected deploy services, in menu order. */
    public static List<String> connectedTargets(Context c) {
        List<String> out = new java.util.ArrayList<>();
        for (String t : TARGETS) if (connected(c, t)) out.add(t);
        return out;
    }

    /** One sentence that tells the user what will happen, for the confirmation dialog. */
    public static String describe(Job job, boolean arabic) {
        String name = job.name.isEmpty() ? "heroes-app" : DeployApi.safeName(job.name);
        switch (job.target) {
            case "netlify":
                return arabic ? "نشر " + job.files.size() + " ملف كموقع Netlify باسم «" + name + "» (يُنشأ الموقع إن لم يكن موجودًا)."
                        : "Publish " + job.files.size() + " files as the Netlify site \"" + name + "\" (created if missing).";
            case "cloudflare":
                return arabic ? "نشر المشروع على Cloudflare (" + (job.mode.isEmpty() ? "site" : job.mode) + ") باسم «" + name + "»."
                        : "Publish the project on Cloudflare (" + (job.mode.isEmpty() ? "site" : job.mode) + ") as \"" + name + "\".";
            case "render":
                return arabic ? "إنشاء/تحديث خدمة Render «" + name + "» من المستودع " + job.repoUrl + "."
                        : "Create or redeploy the Render service \"" + name + "\" from " + job.repoUrl + ".";
            case "railway":
                return arabic ? "إنشاء/تحديث خدمة Railway «" + name + "» من المستودع " + job.repoUrl + "."
                        : "Create or redeploy the Railway service \"" + name + "\" from " + job.repoUrl + ".";
            case "supabase":
                StringBuilder sb = new StringBuilder(arabic ? "Supabase: " : "Supabase: ");
                if (!job.sql.trim().isEmpty()) sb.append(arabic ? "تنفيذ SQL (" + job.sql.length() + " حرف) " : "run SQL (" + job.sql.length() + " characters) ");
                if (!job.functionSource.trim().isEmpty()) sb.append(arabic ? "ونشر الدالة «" + job.functionName + "»" : "and deploy the function \"" + job.functionName + "\"");
                return sb.toString().trim();
            default:
                return arabic ? "هدف نشر غير معروف" : "Unknown deploy target";
        }
    }

    /**
     * Runs the deploy on the calling (background) thread.
     *
     * @throws Exception with a message fit for the user: not connected, refused by the service, network
     */
    public static DeployApi.Result deploy(Context c, Job job, DeployApi.Progress p) throws Exception {
        String target = job.target == null ? "" : job.target.trim().toLowerCase(java.util.Locale.ROOT);
        if (!PluginCatalog.isDeployTarget(target)) {
            throw new DeployApi.DeployException("Unknown deploy target \"" + target + "\". Use netlify, cloudflare, railway, render or supabase.", 0);
        }
        String token = OAuthClient.token(c, target);
        if (token.isEmpty()) {
            PluginCatalog.Plugin pl = PluginCatalog.byId(target);
            throw new DeployApi.DeployException((pl == null ? target : pl.name)
                    + " is not connected. Open the Plugins menu and connect it first.", 0);
        }
        String name = job.name == null || job.name.trim().isEmpty() ? "heroes-app" : job.name.trim();
        try {
            return run(target, token, name, job, p);
        } catch (DeployApi.DeployException e) {
            // An expired sign-in is renewed once when the service gave a refresh token.
            PluginCatalog.Plugin pl = PluginCatalog.byId(target);
            if (e.code == 401 && pl != null && OAuthClient.refresh(c, pl)) {
                return run(target, OAuthClient.token(c, target), name, job, p);
            }
            throw e;
        }
    }

    private static DeployApi.Result run(String target, String token, String name, Job job, DeployApi.Progress p)
            throws Exception {
        switch (target) {
            case "netlify":
                return DeployApi.netlifyDeploy(token, name, job.files, p);
            case "cloudflare": {
                String account = DeployApi.cloudflareAccount(token);
                String mode = job.mode == null ? "" : job.mode.trim().toLowerCase(java.util.Locale.ROOT);
                if ("worker".equals(mode)) {
                    String source = null;
                    for (Map.Entry<String, byte[]> e : job.files.entrySet()) {
                        String path = e.getKey().toLowerCase(java.util.Locale.ROOT);
                        if (path.endsWith(".js") || path.endsWith(".mjs")) {
                            source = new String(e.getValue(), StandardCharsets.UTF_8);
                            if (source.contains("export default")) break;
                        }
                    }
                    if (source == null) throw new DeployApi.DeployException("A Worker needs one .js module with `export default`.", 0);
                    return DeployApi.cloudflareWorker(token, account, name, source, p);
                }
                if ("pages".equals(mode)) return DeployApi.cloudflarePagesProject(token, account, name, p);
                if ("r2".equals(mode)) {
                    DeployApi.Result bucket = DeployApi.cloudflareR2Bucket(token, account, name, p);
                    int put = 0;
                    for (Map.Entry<String, byte[]> e : job.files.entrySet()) {
                        DeployApi.cloudflareR2Put(token, account, DeployApi.safeName(name), e.getKey(), e.getValue(),
                                DeployApi.contentType(e.getKey()), p);
                        put++;
                    }
                    bucket.detail = put + " objects stored";
                    return bucket;
                }
                return DeployApi.cloudflareSite(token, account, name, job.files, p);
            }
            case "render":
                return DeployApi.renderDeploy(token, name, job.repoUrl, job.branch, job.kind, job.buildCommand,
                        job.publishPath, job.runtime, job.startCommand, p);
            case "railway":
                return DeployApi.railwayDeploy(token, name, job.repoUrl, job.branch, p);
            case "supabase": {
                String ref = DeployApi.supabaseRef(token, job.projectRef);
                DeployApi.Result out = new DeployApi.Result();
                out.id = ref;
                out.state = "ready";
                out.url = "https://supabase.com/dashboard/project/" + ref;
                StringBuilder detail = new StringBuilder();
                if (job.sql != null && !job.sql.trim().isEmpty()) {
                    if (p != null) p.line("Supabase: running SQL");
                    String answer = DeployApi.supabaseSql(token, ref, job.sql);
                    detail.append("SQL result: ").append(answer.length() > 1500 ? answer.substring(0, 1500) + "…" : answer);
                }
                if (job.functionSource != null && !job.functionSource.trim().isEmpty()) {
                    DeployApi.Result fn = DeployApi.supabaseFunction(token, ref,
                            job.functionName.isEmpty() ? name : job.functionName, job.functionSource, job.verifyJwt, p);
                    out.url = fn.url;
                    if (detail.length() > 0) detail.append('\n');
                    detail.append("Function: ").append(fn.url);
                }
                if (detail.length() == 0) {
                    throw new DeployApi.DeployException("Nothing to do on Supabase: give SQL or a function.", 0);
                }
                out.detail = detail.toString();
                return out;
            }
            default:
                throw new DeployApi.DeployException("Unknown deploy target: " + target, 0);
        }
    }

    /** Text entries of a project bundle as deployable files (binary entries keep their bytes). */
    public static Map<String, byte[]> files(List<Github.Entry> bundle) {
        Map<String, byte[]> out = new LinkedHashMap<>();
        if (bundle == null) return out;
        for (Github.Entry e : bundle) {
            if (e == null || e.path == null || e.path.isEmpty()) continue;
            if (e.path.startsWith(".github/")) continue;
            out.put(e.path, e.bytes != null ? e.bytes : (e.content == null ? "" : e.content).getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }
}
