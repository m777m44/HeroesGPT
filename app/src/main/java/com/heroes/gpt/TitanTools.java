package com.heroes.gpt;

import android.content.Context;
import android.os.Build;
import android.os.StatFs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native Android implementations of Titan's built-in interpreter tools
 * (interpreter/*.py and interpreter/ЯТИ/filesystem.py), HTTP/SSE MCP client
 * (webui/mcp.py), and curl API Builder parser (webui/builder.py).
 */
final class TitanTools {
    private static final String MCP_PROTOCOL = "2025-06-18";
    private static final String UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/132.0.0.0 Mobile Safari/537.36";

    private TitanTools() { }

    static final class ToolResult {
        final String text;
        final List<String[]> touchedFiles = new ArrayList<>(); // {path, action}
        final JSONArray sources = new JSONArray();

        ToolResult(String text) {
            this.text = text == null ? "" : text;
        }
    }

    static final String[][] BUILTIN_CATALOG = {
            {"read", "Read a file inside the active project workspace (supports start_line, end_line)."},
            {"write", "Create or overwrite a file inside the active project workspace."},
            {"replace", "Replace an exact text snippet inside a workspace file (structured edit)."},
            {"list", "List files and folders inside the active project workspace."},
            {"delete", "Delete a file or directory inside the active project workspace."},
            {"move", "Rename or move a file inside the active project workspace."},
            {"grep", "Search file contents in the active project workspace by text or regex."},
            {"titan.workspace.search", "Find workspace files whose paths match a query."},
            {"shell", "Execute a sandboxed shell command with auto chmod +x, PRoot + Alpine auto-heal, and Wandbox fallback."},
            {"sandbox", "Run Python, JavaScript, C++, or Java source in Runlet with automatic Wandbox Cloud fallback."},
            {"download_file", "Download an HTTP/HTTPS file safely into the active project workspace (max 16 MB)."},
            {"web_search", "Multi-source web search across DuckDuckGo, Wikipedia (AR/EN), and GitHub."},
            {"web_fetch", "Fetch an HTTP/HTTPS web page and extract clean readable text."},
            {"github_search", "Search GitHub repositories, issues, or code via the GitHub API."},
            {"github_repo", "Inspect a GitHub repository's metadata, file tree, file contents, or issues."},
            {"huggingface_search", "Search Hugging Face models (incl. GGUF), datasets, or Spaces."},
            {"upload_catbox", "Upload a workspace file anonymously to catbox.moe (returns a public URL)."},
            {"environment", "Inspect Android runtime, CPU, storage, workspace, providers, and MCP status."},
            {"titan.skill.search", "Search across 1,000+ bundled HEROES skills by keyword."},
            {"titan.skill.read", "Read the full Markdown instructions of a bundled or custom HEROES skill."}
    };

    static String canonicalName(String raw) {
        if (raw == null) return "";
        String t = raw.trim().toLowerCase(Locale.US);
        if (t.equals("titan.file.read") || t.equals("read_file") || t.equals("чтение")) return "read";
        if (t.equals("titan.file.write") || t.equals("write_file") || t.equals("запись")) return "write";
        if (t.equals("titan.file.edit") || t.equals("edit") || t.equals("edit_file") || t.equals("замена")) return "replace";
        if (t.equals("titan.file.list") || t.equals("list_files") || t.equals("ls")) return "list";
        if (t.equals("titan.file.delete") || t.equals("delete_file") || t.equals("rm")) return "delete";
        if (t.equals("titan.file.move") || t.equals("rename") || t.equals("mv")) return "move";
        if (t.equals("titan.workspace.grep") || t.equals("search_content")) return "grep";
        if (t.equals("titan.shell") || t.equals("bash") || t.equals("sh")) return "shell";
        if (t.equals("titan.sandbox.run") || t.equals("run_sandbox")) return "sandbox";
        if (t.equals("titan.download") || t.equals("download") || t.equals("download-web-files")) return "download_file";
        if (t.equals("titan.web.search") || t.equals("search_web") || t.equals("search-all-web")) return "web_search";
        if (t.equals("titan.web.fetch") || t.equals("fetch_url") || t.equals("fetch")) return "web_fetch";
        if (t.equals("titan.github.search")) return "github_search";
        if (t.equals("titan.github.repo")) return "github_repo";
        if (t.equals("titan.huggingface.search") || t.equals("hf_search")) return "huggingface_search";
        if (t.equals("titan.upload.catbox") || t.equals("upload-files")) return "upload_catbox";
        if (t.equals("titan.environment") || t.equals("env_info")) return "environment";
        return raw.trim();
    }

    static boolean isReadOnly(String canonical) {
        return canonical.equals("read") || canonical.equals("list") || canonical.equals("grep")
                || canonical.equals("titan.workspace.search") || canonical.equals("web_search")
                || canonical.equals("web_fetch") || canonical.equals("github_search")
                || canonical.equals("github_repo") || canonical.equals("huggingface_search")
                || canonical.equals("environment") || canonical.equals("titan.skill.search")
                || canonical.equals("titan.skill.read");
    }

    static String descriptionFor(String name) {
        for (String[] row : BUILTIN_CATALOG) {
            if (row[0].equals(name)) return row[1];
        }
        return "";
    }

    static String docFor(String name) {
        String d = descriptionFor(name);
        if (d.isEmpty()) return null;
        return "# HEROES native Android tool: " + name + "\n# " + d + "\n\n"
                + "# Native Android implementation inside HEROESGPT without desktop Python.\n"
                + "# Call in chat with: TOOL: {\"tool\":\"" + name + "\",\"arguments\":{...}}\n";
    }

    static ToolResult runNative(Context ctx, String defaultProject, String tool,
                                JSONObject args, JSONObject env) throws Exception {
        String project = args.optString("project", defaultProject == null ? "" : defaultProject);
        String name = canonicalName(tool);
        switch (name) {
            case "read":
                return readFile(project, args);
            case "write":
                return writeFile(project, args);
            case "replace":
                return replaceInFile(project, args);
            case "list":
                return listWorkspace(project, args);
            case "delete":
                return deleteInWorkspace(project, args);
            case "move":
                return moveInWorkspace(project, args);
            case "grep":
                return grepWorkspace(project, args);
            case "shell":
                return runShell(ctx, project, args);
            case "sandbox":
                return runSandbox(ctx, args);
            case "download_file":
                return downloadFile(project, args);
            case "web_search":
                return webSearch(args);
            case "web_fetch":
                return webFetch(args);
            case "github_search":
                return githubSearch(args, env);
            case "github_repo":
                return githubRepo(args, env);
            case "huggingface_search":
                return huggingfaceSearch(args, env);
            case "upload_catbox":
                return uploadCatbox(project, args);
            case "environment":
                return inspectEnvironment(ctx, project);
            default:
                return null;
        }
    }

    // ---------------- Workspace filesystem ----------------

    private static ToolResult readFile(String project, JSONObject args) throws Exception {
        String rel = args.optString("path", args.optString("file", "")).trim();
        if (rel.isEmpty()) throw new Exception("path is required");
        File f = TitanStore.safeFile(project, rel);
        if (!f.isFile()) throw new Exception("File not found: " + rel);
        long max = Math.min(f.length(), 400_000L);
        byte[] data = readFileBytes(f, (int) max);
        for (int i = 0; i < Math.min(data.length, 1024); i++) {
            if (data[i] == 0) return new ToolResult("[binary file: " + rel + ", " + f.length() + " bytes]");
        }
        String text = new String(data, StandardCharsets.UTF_8);
        int start = args.optInt("start_line", 0);
        int end = args.optInt("end_line", 0);
        if (start > 0 || end > 0) {
            String[] lines = text.split("\\r?\\n", -1);
            int s = Math.max(1, start) - 1;
            int e = end > 0 ? Math.min(lines.length, end) : Math.min(lines.length, s + 300);
            StringBuilder sb = new StringBuilder();
            for (int i = s; i < e; i++) {
                sb.append(i + 1).append(": ").append(lines[i]).append('\n');
            }
            return new ToolResult(sb.toString());
        }
        if (f.length() > max) text += "\n…[truncated at 400 KB of " + f.length() + " bytes]";
        return new ToolResult(text);
    }

    private static ToolResult writeFile(String project, JSONObject args) throws Exception {
        String rel = args.optString("path", args.optString("file", "")).trim();
        if (rel.isEmpty()) throw new Exception("path is required");
        String content = args.optString("content", args.optString("text", ""));
        File base = TitanStore.workspace(project);
        File target = TitanStore.safeFile(project, rel);
        boolean existed = target.exists();
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream out = new FileOutputStream(target)) {
            out.write(bytes);
        }
        String cleanRel = base.toURI().relativize(target.toURI()).getPath();
        ToolResult r = new ToolResult((existed ? "Updated " : "Created ") + cleanRel
                + " (" + bytes.length + " bytes)");
        r.touchedFiles.add(new String[]{cleanRel, existed ? "edit" : "create"});
        return r;
    }

    private static ToolResult replaceInFile(String project, JSONObject args) throws Exception {
        String rel = args.optString("path", args.optString("file", "")).trim();
        String oldStr = args.optString("old", args.optString("old_text", args.optString("search", "")));
        String newStr = args.optString("new", args.optString("new_text", args.optString("replace", "")));
        if (rel.isEmpty() || oldStr.isEmpty()) throw new Exception("path and old text are required");
        File base = TitanStore.workspace(project);
        File target = TitanStore.safeFile(project, rel);
        if (!target.isFile()) throw new Exception("File not found: " + rel);
        if (target.length() > 4_000_000L) throw new Exception("File is too large to edit safely");
        String text = new String(readFileBytes(target, (int) target.length()), StandardCharsets.UTF_8);
        int idx = text.indexOf(oldStr);
        if (idx < 0) throw new Exception("Exact target snippet not found in " + rel);
        boolean all = args.optBoolean("all", false);
        String updated = all ? text.replace(oldStr, newStr)
                : text.substring(0, idx) + newStr + text.substring(idx + oldStr.length());
        try (FileOutputStream out = new FileOutputStream(target)) {
            out.write(updated.getBytes(StandardCharsets.UTF_8));
        }
        String cleanRel = base.toURI().relativize(target.toURI()).getPath();
        ToolResult r = new ToolResult("Edited " + cleanRel + " (" + updated.length() + " chars)");
        r.touchedFiles.add(new String[]{cleanRel, "edit"});
        return r;
    }

    private static ToolResult listWorkspace(String project, JSONObject args) throws Exception {
        String sub = args.optString("path", "").trim();
        File base = TitanStore.workspace(project);
        File root = sub.isEmpty() ? base : TitanStore.safeFile(project, sub);
        if (!root.exists()) throw new Exception("Directory not found: " + sub);
        int limit = Math.max(1, Math.min(400, args.optInt("limit", 200)));
        StringBuilder sb = new StringBuilder();
        ArrayDeque<File> stack = new ArrayDeque<>();
        stack.push(root);
        int count = 0;
        while (!stack.isEmpty() && count < limit) {
            File dir = stack.pop();
            File[] kids = dir.listFiles();
            if (kids == null) continue;
            Arrays.sort(kids, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File f : kids) {
                if (f.getName().startsWith(".") || f.getName().equals("node_modules")
                        || f.getName().equals("__pycache__")) continue;
                String rel = base.toURI().relativize(f.toURI()).getPath();
                sb.append(f.isDirectory() ? "[DIR]  " : "[FILE] ").append(rel);
                if (f.isFile()) sb.append(" (").append(f.length()).append(" B)");
                sb.append('\n');
                count++;
                if (count >= limit) break;
                if (f.isDirectory()) stack.push(f);
            }
        }
        if (count == 0) return new ToolResult("(empty workspace)");
        return new ToolResult(sb.toString());
    }

    private static ToolResult deleteInWorkspace(String project, JSONObject args) throws Exception {
        String rel = args.optString("path", args.optString("file", "")).trim();
        if (rel.isEmpty()) throw new Exception("path is required");
        File base = TitanStore.workspace(project);
        File target = TitanStore.safeFile(project, rel);
        if (target.equals(base)) throw new Exception("Cannot delete the workspace root");
        if (!target.exists()) throw new Exception("Not found: " + rel);
        deleteRecursive(target);
        ToolResult r = new ToolResult("Deleted " + rel);
        r.touchedFiles.add(new String[]{rel, "delete"});
        return r;
    }

    private static ToolResult moveInWorkspace(String project, JSONObject args) throws Exception {
        String from = args.optString("from", args.optString("src", "")).trim();
        String to = args.optString("to", args.optString("dst", "")).trim();
        if (from.isEmpty() || to.isEmpty()) throw new Exception("from and to paths are required");
        File base = TitanStore.workspace(project);
        File src = TitanStore.safeFile(project, from);
        File dst = TitanStore.safeFile(project, to);
        if (!src.exists()) throw new Exception("Source not found: " + from);
        File parent = dst.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        if (!src.renameTo(dst)) throw new Exception("Could not move " + from + " to " + to);
        String cleanDst = base.toURI().relativize(dst.toURI()).getPath();
        ToolResult r = new ToolResult("Moved " + from + " -> " + cleanDst);
        r.touchedFiles.add(new String[]{cleanDst, "edit"});
        return r;
    }

    private static ToolResult grepWorkspace(String project, JSONObject args) throws Exception {
        String query = args.optString("query", args.optString("pattern", "")).trim();
        if (query.isEmpty()) throw new Exception("query is required");
        boolean regex = args.optBoolean("regex", false);
        Pattern pat = regex ? Pattern.compile(query, Pattern.CASE_INSENSITIVE) : null;
        String lowQ = query.toLowerCase(Locale.US);
        File base = TitanStore.workspace(project);
        StringBuilder sb = new StringBuilder();
        int hits = 0;
        ArrayDeque<File> stack = new ArrayDeque<>();
        stack.push(base);
        while (!stack.isEmpty() && hits < 120) {
            File dir = stack.pop();
            File[] kids = dir.listFiles();
            if (kids == null) continue;
            Arrays.sort(kids, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File f : kids) {
                if (f.getName().startsWith(".") || f.getName().equals("node_modules")
                        || f.getName().equals("__pycache__")) continue;
                if (f.isDirectory()) { stack.push(f); continue; }
                if (f.length() > 1_000_000L) continue;
                byte[] data = readFileBytes(f, (int) f.length());
                boolean bin = false;
                for (int i = 0; i < Math.min(data.length, 512); i++) {
                    if (data[i] == 0) { bin = true; break; }
                }
                if (bin) continue;
                String rel = base.toURI().relativize(f.toURI()).getPath();
                String[] lines = new String(data, StandardCharsets.UTF_8).split("\\r?\\n", -1);
                for (int i = 0; i < lines.length && hits < 120; i++) {
                    boolean match = pat != null ? pat.matcher(lines[i]).find()
                            : lines[i].toLowerCase(Locale.US).contains(lowQ);
                    if (match) {
                        String line = lines[i].length() > 240 ? lines[i].substring(0, 240) + "…" : lines[i];
                        sb.append(rel).append(':').append(i + 1).append(": ").append(line).append('\n');
                        hits++;
                    }
                }
            }
        }
        return new ToolResult(hits == 0 ? "No matches for: " + query : sb.toString());
    }

    // ---------------- Shell (chmod + auto-fix + PRoot/Wandbox fallback) & remote sandbox ----------------

    private static ToolResult runShell(Context ctx, String project, JSONObject args) throws Exception {
        String rawCmd = args.optString("command", args.optString("cmd", ""));
        String command = SandboxAutoFix.normalizeScript(rawCmd).trim();
        if (command.isEmpty()) throw new Exception("command is required");
        File cwd = TitanStore.workspace(project);
        // Ensure any local workspace scripts have +x before running.
        String pre = SandboxAutoFix.buildChmodPrepass(cwd.getAbsolutePath());
        String wrapped = pre + command + "\n";
        Process p = new ProcessBuilder("/system/bin/sh", "-c", wrapped)
                .directory(cwd)
                .redirectErrorStream(true)
                .start();
        String output = readStreamCapped(p.getInputStream(), 120_000);
        if (!p.waitFor(45, TimeUnit.SECONDS)) {
            p.destroy();
            throw new Exception("Command timed out after 45s");
        }
        int code = p.exitValue();
        // Auto-heal via PRoot + Alpine (+ apk add + chmod) or Wandbox Cloud on exit=126/127.
        if (ctx != null && (code == 126 || code == 127
                || SandboxAutoFix.isPermissionOrExecError(code, output)
                || SandboxAutoFix.isCommandNotFound(code, output))) {
            String healed = SandboxAutoFix.buildHealedScript(command, code, output, "/workspace");
            UniversalRunner.RunOptions opts = new UniversalRunner.RunOptions();
            opts.shellTimeoutMs = 90_000L;
            UniversalRunner.Result rr = UniversalRunner.run(ctx, "script.sh", "sh", healed, "", opts);
            String combined = rr.combinedOutput();
            return new ToolResult("[HEROES Auto-Fix · " + rr.engine + "]\n"
                    + (combined.isEmpty() ? "(no output)" : combined) + "\n[exit " + rr.exitCode + "]");
        }
        return new ToolResult((output.isEmpty() ? "(no output)" : output) + "\n[exit " + code + "]");
    }

    private static ToolResult runSandbox(Context ctx, JSONObject args) throws Exception {
        String language = args.optString("language", args.optString("lang", "python")).trim().toLowerCase(Locale.US);
        String code = SandboxAutoFix.normalizeScript(args.optString("code", ""));
        if (code.trim().isEmpty()) throw new Exception("code is required");
        if (!language.equals("python") && !language.equals("javascript")
                && !language.equals("cpp") && !language.equals("java")
                && !language.equals("bash") && !language.equals("sh")) {
            throw new Exception("Supported sandbox languages: python, javascript, cpp, java, bash, sh");
        }
        if (language.equals("python") || language.equals("javascript")
                || language.equals("cpp") || language.equals("java")) {
            try {
                JSONObject payload = new JSONObject().put("language", language).put("code", code);
                String resp = httpPostJson("https://runlet.codealong.live/execute", payload.toString(), null, 25000);
                if (resp != null && !resp.trim().isEmpty() && !resp.contains("exit code 126")) {
                    return new ToolResult("[Remote Runlet sandbox · " + language + "]\n" + resp);
                }
            } catch (Exception ignored) {
                // Fall through seamlessly to Wandbox Cloud / PRoot sandbox.
            }
        }
        if (ctx != null) {
            String ext = SandboxAutoFix.wandboxLangForExt(language);
            UniversalRunner.Result wb = UniversalRunner.run(ctx, "prog." + ext, ext, code, "");
            return new ToolResult("[HEROES Fallback · " + wb.engine + " · " + language + "]\n"
                    + wb.combinedOutput() + "\n[exit " + wb.exitCode + "]");
        }
        throw new Exception("Sandbox execution failed and no fallback context is available.");
    }

    private static ToolResult downloadFile(String project, JSONObject args) throws Exception {
        String urlStr = args.optString("url", "").trim();
        String rel = args.optString("path", args.optString("dest", "")).trim();
        if (!urlStr.startsWith("https://") && !urlStr.startsWith("http://")) {
            throw new Exception("url must start with https:// or http://");
        }
        URL url = new URL(urlStr);
        String host = url.getHost() == null ? "" : url.getHost().toLowerCase(Locale.US);
        if (host.equals("localhost") || host.equals("127.0.0.1") || host.equals("::1")
                || host.startsWith("10.") || host.startsWith("192.168.") || host.equals("169.254.169.254")) {
            throw new Exception("Refusing download from private/loopback host: " + host);
        }
        if (rel.isEmpty()) {
            String p = url.getPath();
            int sl = p.lastIndexOf('/');
            rel = (sl >= 0 && sl < p.length() - 1) ? p.substring(sl + 1) : "downloaded_file";
        }
        File dst = TitanStore.safeFile(project, rel);
        File parent = dst.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        HttpURLConnection conn = NetRoute.open(url);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(60000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", UA);
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            conn.disconnect();
            throw new Exception("Download failed (HTTP " + code + ")");
        }
        long maxBytes = 16L * 1024 * 1024;
        long written = 0;
        try (InputStream in = conn.getInputStream();
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                written += n;
                if (written > maxBytes) {
                    throw new Exception("Download exceeds 16 MB safety limit");
                }
                out.write(buf, 0, n);
            }
        } finally {
            conn.disconnect();
        }
        if (dst.getName().endsWith(".sh") || dst.getName().endsWith(".py")) {
            try { dst.setExecutable(true, false); } catch (Throwable ignored) { }
        }
        ToolResult tr = new ToolResult("Downloaded " + written + " bytes to " + rel);
        tr.touchedFiles.add(new String[]{rel, "write"});
        return tr;
    }

    // ---------------- Web, GitHub & Hugging Face tools ----------------

    private static ToolResult webSearch(JSONObject args) throws Exception {
        String query = args.optString("query", args.optString("q", "")).trim();
        if (query.isEmpty()) throw new Exception("query is required");
        int limit = Math.max(1, Math.min(10, args.optInt("limit", 5)));
        ToolResult res;
        JSONArray ddg = searchDuckDuckGo(query, limit);
        JSONArray wiki = searchWikipedia(query, Math.min(4, limit));
        JSONArray gh = searchGithubRepos(query, Math.min(4, limit), "");
        JSONObject out = new JSONObject()
                .put("query", query)
                .put("duckduckgo", ddg)
                .put("wikipedia", wiki)
                .put("github", gh);
        res = new ToolResult(out.toString(2));
        appendSources(res.sources, ddg);
        appendSources(res.sources, wiki);
        appendSources(res.sources, gh);
        return res;
    }

    private static void appendSources(JSONArray dst, JSONArray items) {
        if (items == null) return;
        for (int i = 0; i < items.length() && dst.length() < 12; i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null) continue;
            String url = it.optString("url", "");
            if (url.isEmpty()) continue;
            try {
                dst.put(new JSONObject().put("title", it.optString("title", url)).put("url", url));
            } catch (Exception ignored) { }
        }
    }

    private static JSONArray searchDuckDuckGo(String query, int limit) {
        JSONArray out = new JSONArray();
        try {
            String url = "https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(query, "UTF-8");
            String html = httpGet(url, null, 15000);
            Matcher m = Pattern.compile("<a[^>]+class=\"[^\"]*result__a[^\"]*\"[^>]+href=\"([^\"]+)\"[^>]*>(.*?)</a>",
                    Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
            Set<String> seen = new LinkedHashSet<>();
            while (m.find() && out.length() < limit) {
                String href = unescapeHtml(m.group(1));
                Matcher uddg = Pattern.compile("uddg=([^&]+)").matcher(href);
                if (uddg.find()) href = URLDecoder.decode(uddg.group(1), "UTF-8");
                if (!href.startsWith("http://") && !href.startsWith("https://")) continue;
                if (!seen.add(href)) continue;
                String title = cleanHtml(m.group(2));
                if (title.isEmpty()) title = href;
                out.put(new JSONObject().put("title", title).put("url", href).put("source", "duckduckgo"));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static JSONArray searchWikipedia(String query, int limit) {
        JSONArray out = new JSONArray();
        try {
            boolean arabic = Pattern.compile("[\\u0600-\\u06FF]").matcher(query).find();
            String lang = arabic ? "ar" : "en";
            String url = "https://" + lang + ".wikipedia.org/w/api.php?action=query&list=search&srsearch="
                    + URLEncoder.encode(query, "UTF-8") + "&utf8=&format=json&srlimit=" + limit;
            Map<String, String> h = new LinkedHashMap<>();
            h.put("Accept", "application/json");
            JSONObject root = new JSONObject(httpGet(url, h, 12000));
            JSONObject q = root.optJSONObject("query");
            JSONArray hits = q == null ? null : q.optJSONArray("search");
            if (hits != null) {
                for (int i = 0; i < hits.length() && out.length() < limit; i++) {
                    JSONObject item = hits.optJSONObject(i);
                    if (item == null) continue;
                    String title = item.optString("title", "");
                    String snippet = cleanHtml(item.optString("snippet", ""));
                    String pageUrl = "https://" + lang + ".wikipedia.org/wiki/"
                            + URLEncoder.encode(title.replace(' ', '_'), "UTF-8");
                    out.put(new JSONObject().put("title", title).put("url", pageUrl)
                            .put("description", snippet).put("source", lang + ".wikipedia.org"));
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static ToolResult webFetch(JSONObject args) throws Exception {
        String url = args.optString("url", "").trim();
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new Exception("url must start with http:// or https://");
        }
        String raw = httpGet(url, null, 20000);
        String cleaned = cleanHtml(raw);
        if (cleaned.length() > 28000) cleaned = cleaned.substring(0, 28000) + "\n…[truncated]";
        ToolResult r = new ToolResult("URL: " + url + "\n\n" + cleaned);
        try { r.sources.put(new JSONObject().put("title", url).put("url", url)); } catch (Exception ignored) { }
        return r;
    }

    private static JSONArray searchGithubRepos(String query, int limit, String token) {
        JSONArray out = new JSONArray();
        try {
            String url = "https://api.github.com/search/repositories?q="
                    + URLEncoder.encode(query, "UTF-8") + "&per_page=" + limit;
            Map<String, String> h = new LinkedHashMap<>();
            h.put("Accept", "application/vnd.github+json");
            if (token != null && !token.isEmpty()) h.put("Authorization", "Bearer " + token);
            JSONObject root = new JSONObject(httpGet(url, h, 15000));
            JSONArray items = root.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length() && out.length() < limit; i++) {
                    JSONObject r = items.optJSONObject(i);
                    if (r == null) continue;
                    out.put(new JSONObject()
                            .put("title", r.optString("full_name"))
                            .put("url", r.optString("html_url"))
                            .put("description", r.optString("description", ""))
                            .put("stars", r.optInt("stargazers_count", 0))
                            .put("language", r.optString("language", ""))
                            .put("source", "github"));
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static ToolResult githubSearch(JSONObject args, JSONObject env) throws Exception {
        String query = args.optString("query", args.optString("q", "")).trim();
        if (query.isEmpty()) throw new Exception("query is required");
        int limit = Math.max(1, Math.min(15, args.optInt("limit", 8)));
        String token = env == null ? "" : env.optString("GITHUB_TOKEN", "");
        JSONArray items = searchGithubRepos(query, limit, token);
        ToolResult r = new ToolResult(items.toString(2));
        appendSources(r.sources, items);
        return r;
    }

    private static ToolResult githubRepo(JSONObject args, JSONObject env) throws Exception {
        String repo = args.optString("repo", "").trim();
        if (!repo.matches("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")) {
            throw new Exception("repo must be owner/name");
        }
        String path = args.optString("path", "").trim();
        String action = args.optString("action", path.isEmpty() ? "info" : "contents").trim();
        String token = env == null ? "" : env.optString("GITHUB_TOKEN", "");
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Accept", "application/vnd.github+json");
        if (!token.isEmpty()) h.put("Authorization", "Bearer " + token);
        String url;
        if ("issues".equals(action)) {
            url = "https://api.github.com/repos/" + repo + "/issues?per_page=15&state=open";
        } else if ("releases".equals(action)) {
            url = "https://api.github.com/repos/" + repo + "/releases?per_page=5";
        } else if ("contents".equals(action) || !path.isEmpty()) {
            url = "https://api.github.com/repos/" + repo + "/contents/" + path;
        } else {
            url = "https://api.github.com/repos/" + repo;
        }
        String body = httpGet(url, h, 20000);
        if (body.length() > 28000) body = body.substring(0, 28000) + "\n…[truncated]";
        ToolResult r = new ToolResult(body);
        try {
            r.sources.put(new JSONObject().put("title", repo)
                    .put("url", "https://github.com/" + repo));
        } catch (Exception ignored) { }
        return r;
    }

    private static ToolResult huggingfaceSearch(JSONObject args, JSONObject env) throws Exception {
        String query = args.optString("query", args.optString("q", "")).trim();
        String kind = args.optString("kind", "models").trim().toLowerCase(Locale.US);
        if (!kind.equals("models") && !kind.equals("datasets") && !kind.equals("spaces")) kind = "models";
        int limit = Math.max(1, Math.min(15, args.optInt("limit", 8)));
        String url = "https://huggingface.co/api/" + kind + "?search="
                + URLEncoder.encode(query, "UTF-8") + "&limit=" + limit + "&sort=downloads&direction=-1";
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Accept", "application/json");
        String token = env == null ? "" : env.optString("HF_TOKEN", "");
        if (!token.isEmpty()) h.put("Authorization", "Bearer " + token);
        JSONArray raw = new JSONArray(httpGet(url, h, 20000));
        JSONArray out = new JSONArray();
        for (int i = 0; i < raw.length(); i++) {
            JSONObject o = raw.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id", o.optString("modelId", ""));
            String prefix = kind.equals("models") ? "" : kind + "/";
            out.put(new JSONObject()
                    .put("title", id)
                    .put("url", "https://huggingface.co/" + prefix + id)
                    .put("downloads", o.optLong("downloads", 0))
                    .put("likes", o.optLong("likes", 0))
                    .put("pipeline", o.optString("pipeline_tag", "")));
        }
        ToolResult r = new ToolResult(out.toString(2));
        appendSources(r.sources, out);
        return r;
    }

    private static ToolResult uploadCatbox(String project, JSONObject args) throws Exception {
        String rel = args.optString("path", args.optString("file", "")).trim();
        if (rel.isEmpty()) throw new Exception("path is required");
        File f = TitanStore.safeFile(project, rel);
        if (!f.isFile()) throw new Exception("File not found: " + rel);
        if (f.length() > 16L * 1024 * 1024) throw new Exception("File exceeds 16 MB upload cap");
        String boundary = "----TitanCatbox" + System.nanoTime();
        HttpURLConnection conn = NetRoute.open(new URL("https://catbox.moe/user/api.php"));
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(120000);
        conn.setRequestProperty("User-Agent", UA);
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        try (OutputStream out = conn.getOutputStream()) {
            writeFormField(out, boundary, "reqtype", "fileupload");
            writeFormField(out, boundary, "userhash", "");
            out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"fileToUpload\"; filename=\""
                    + f.getName().replace("\"", "_") + "\"\r\nContent-Type: application/octet-stream\r\n\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            try (FileInputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        String resp = readStreamCapped(code >= 400 ? conn.getErrorStream() : conn.getInputStream(), 4096).trim();
        conn.disconnect();
        if (code == 200 && resp.startsWith("https://")) {
            ToolResult r = new ToolResult("Uploaded to public Catbox URL: " + resp);
            try { r.sources.put(new JSONObject().put("title", f.getName()).put("url", resp)); } catch (Exception ignored) { }
            return r;
        }
        throw new Exception("Catbox upload failed (HTTP " + code + "): " + resp);
    }

    private static void writeFormField(OutputStream out, String boundary, String name, String value) throws Exception {
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name
                + "\"\r\n\r\n" + value + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    private static ToolResult inspectEnvironment(Context ctx, String project) throws Exception {
        File ws = TitanStore.workspace(project);
        StatFs fs = new StatFs(ws.getAbsolutePath());
        Runtime rt = Runtime.getRuntime();
        JSONObject info = new JSONObject()
                .put("platform", "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")")
                .put("device", Build.MANUFACTURER + " " + Build.MODEL)
                .put("abi", Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "unknown")
                .put("cpu_cores", rt.availableProcessors())
                .put("heap_free_mb", rt.freeMemory() / (1024 * 1024))
                .put("heap_max_mb", rt.maxMemory() / (1024 * 1024))
                .put("storage_free_mb", fs.getAvailableBytes() / (1024 * 1024))
                .put("workspace", ws.getAbsolutePath())
                .put("project", project == null ? "" : project)
                .put("app_version", Updater.currentVersionName(ctx))
                .put("heroes_native_tools", BUILTIN_CATALOG.length)
                .put("omega_tools", OmegaTools.count())
                .put("heroes_backend_running", HeroesBackendService.isRunning())
                .put("mcp_local_port", BuddyMcpServer.PORT)
                .put("mcp_local_running", BuddyMcpServer.isRunning())
                .put("proot_supported", LinuxSandbox.isSupported(ctx))
                .put("wandbox_fallback", !"0".equals(Stores.setting(ctx, "sandbox_cloud_fallback")))
                .put("python_desktop_runtime", false)
                .put("playwright_runtime", false)
                .put("cloudflare_websocket", true)
                .put("opencode_zen_support", true)
                .put("mcp_http_sse_support", true)
                .put("mcp_stdio_support", false);
        return new ToolResult(info.toString(2));
    }

    // ---------------- Live HTTP / SSE MCP Client ----------------

    static JSONArray probeMcpServers(JSONObject serversObj) {
        JSONArray out = new JSONArray();
        if (serversObj == null) return out;
        for (Iterator<String> it = serversObj.keys(); it.hasNext(); ) {
            String name = it.next();
            JSONObject cfg = serversObj.optJSONObject(name);
            if (cfg == null) continue;
            if (cfg.optBoolean("disabled", false)) continue;
            String url = cfg.optString("url", "").trim();
            String type = cfg.optString("type", url.isEmpty() ? "stdio" : "http").toLowerCase(Locale.US);
            JSONObject status = new JSONObject();
            try {
                status.put("name", name).put("type", type);
                if (url.isEmpty() || "stdio".equals(type)) {
                    status.put("connected", false).put("status", "offline")
                            .put("error", "stdio MCP servers require a desktop npx/uvx runtime (not available in Android sandbox). Use an HTTP/SSE MCP URL instead.")
                            .put("tools", new JSONArray()).put("tool_count", 0);
                } else {
                    JSONObject probe = probeHttpMcp(name, url, cfg.optJSONObject("headers"));
                    status.put("connected", true).put("status", "ready")
                            .put("server", probe.optJSONObject("server"))
                            .put("tools", probe.optJSONArray("tools"))
                            .put("tool_count", probe.optJSONArray("tools").length());
                }
            } catch (Exception e) {
                try {
                    status.put("connected", false).put("status", "error")
                            .put("error", e.getMessage() == null ? "Connection failed" : e.getMessage())
                            .put("tools", new JSONArray()).put("tool_count", 0);
                } catch (Exception ignored) { }
            }
            out.put(status);
        }
        return out;
    }

    private static JSONObject probeHttpMcp(String name, String url, JSONObject headers) throws Exception {
        JSONObject initReq = new JSONObject()
                .put("jsonrpc", "2.0").put("id", 1).put("method", "initialize")
                .put("params", new JSONObject()
                        .put("protocolVersion", MCP_PROTOCOL)
                        .put("capabilities", new JSONObject())
                        .put("clientInfo", new JSONObject().put("name", "HEROESGPT-HEROES").put("version", "11.0.0")));
        McpResponse init = postMcp(url, initReq, headers, null, 12000);
        JSONObject initRes = init.json.optJSONObject("result");
        JSONObject serverInfo = initRes == null ? new JSONObject() : initRes.optJSONObject("serverInfo");
        if (serverInfo == null) serverInfo = new JSONObject().put("name", name);

        JSONObject listReq = new JSONObject()
                .put("jsonrpc", "2.0").put("id", 2).put("method", "tools/list")
                .put("params", new JSONObject());
        McpResponse list = postMcp(url, listReq, headers, init.sessionId, 12000);
        JSONObject listRes = list.json.optJSONObject("result");
        JSONArray rawTools = listRes == null ? null : listRes.optJSONArray("tools");
        JSONArray tools = new JSONArray();
        if (rawTools != null) {
            for (int i = 0; i < rawTools.length(); i++) {
                JSONObject t = rawTools.optJSONObject(i);
                if (t == null) continue;
                tools.put(new JSONObject()
                        .put("name", t.optString("name"))
                        .put("description", t.optString("description", "")));
            }
        }
        return new JSONObject().put("server", serverInfo).put("tools", tools);
    }

    static String callHttpMcpTool(JSONObject serverCfg, String toolName, JSONObject arguments) throws Exception {
        String url = serverCfg.optString("url", "").trim();
        if (url.isEmpty()) throw new Exception("MCP server has no HTTP URL");
        JSONObject headers = serverCfg.optJSONObject("headers");
        JSONObject initReq = new JSONObject()
                .put("jsonrpc", "2.0").put("id", 1).put("method", "initialize")
                .put("params", new JSONObject()
                        .put("protocolVersion", MCP_PROTOCOL)
                        .put("capabilities", new JSONObject())
                        .put("clientInfo", new JSONObject().put("name", "HEROESGPT-HEROES").put("version", "11.0.0")));
        McpResponse init = postMcp(url, initReq, headers, null, 15000);
        JSONObject callReq = new JSONObject()
                .put("jsonrpc", "2.0").put("id", 2).put("method", "tools/call")
                .put("params", new JSONObject()
                        .put("name", toolName)
                        .put("arguments", arguments == null ? new JSONObject() : arguments));
        McpResponse resp = postMcp(url, callReq, headers, init.sessionId, 45000);
        if (resp.json.has("error")) {
            JSONObject e = resp.json.optJSONObject("error");
            throw new Exception("MCP error: " + (e == null ? resp.json.optString("error") : e.optString("message")));
        }
        JSONObject result = resp.json.optJSONObject("result");
        if (result == null) return resp.json.toString();
        JSONArray content = result.optJSONArray("content");
        if (content != null) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < content.length(); i++) {
                JSONObject item = content.optJSONObject(i);
                if (item == null) continue;
                if (sb.length() > 0) sb.append('\n');
                if ("text".equals(item.optString("type"))) sb.append(item.optString("text"));
                else sb.append(item.toString());
            }
            if (sb.length() > 0) return sb.toString();
        }
        return result.toString(2);
    }

    private static final class McpResponse {
        final JSONObject json;
        final String sessionId;
        McpResponse(JSONObject json, String sessionId) {
            this.json = json;
            this.sessionId = sessionId;
        }
    }

    private static McpResponse postMcp(String url, JSONObject body, JSONObject extraHeaders,
                                       String sessionId, int timeoutMs) throws Exception {
        HttpURLConnection conn = NetRoute.open(new URL(url));
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json, text/event-stream");
        conn.setRequestProperty("MCP-Protocol-Version", MCP_PROTOCOL);
        if (sessionId != null && !sessionId.isEmpty()) conn.setRequestProperty("Mcp-Session-Id", sessionId);
        if (extraHeaders != null) {
            for (Iterator<String> it = extraHeaders.keys(); it.hasNext(); ) {
                String k = it.next();
                conn.setRequestProperty(k, extraHeaders.optString(k));
            }
        }
        try (OutputStream out = conn.getOutputStream()) {
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        String sid = conn.getHeaderField("Mcp-Session-Id");
        if (sid == null) sid = sessionId;
        String raw = readStreamCapped(code >= 400 ? conn.getErrorStream() : conn.getInputStream(), 256_000);
        conn.disconnect();
        if (code >= 400) throw new Exception("HTTP " + code + ": " + raw.substring(0, Math.min(200, raw.length())));
        String trimmed = raw.trim();
        if (trimmed.startsWith("event:") || trimmed.startsWith("data:")) {
            for (String line : trimmed.split("\\r?\\n")) {
                line = line.trim();
                if (line.startsWith("data:")) {
                    String d = line.substring(5).trim();
                    if (d.startsWith("{")) return new McpResponse(new JSONObject(d), sid);
                }
            }
        }
        return new McpResponse(new JSONObject(trimmed), sid);
    }

    // ---------------- curl Parser for Titan API Builder ----------------

    static JSONObject parseCurl(String curl) throws Exception {
        if (curl == null || curl.trim().isEmpty()) throw new Exception("Paste a curl command");
        String normalized = curl.replace("\\\r\n", " ").replace("\\\n", " ").trim();
        List<String> tokens = splitShellTokens(normalized);
        String url = "";
        String apiKey = "";
        String data = "";
        String kind = "openai";
        JSONObject headers = new JSONObject();

        for (int i = 0; i < tokens.size(); i++) {
            String t = tokens.get(i);
            if ((t.equals("-H") || t.equals("--header")) && i + 1 < tokens.size()) {
                String hdr = tokens.get(++i);
                int p = hdr.indexOf(':');
                if (p > 0) {
                    String hk = hdr.substring(0, p).trim();
                    String hv = hdr.substring(p + 1).trim();
                    String low = hk.toLowerCase(Locale.US);
                    if (low.equals("authorization") && hv.toLowerCase(Locale.US).startsWith("bearer ")) {
                        apiKey = hv.substring(7).trim();
                    } else if (low.equals("x-api-key")) {
                        apiKey = hv;
                        kind = "anthropic";
                    } else if (low.equals("anthropic-version")) {
                        kind = "anthropic";
                    } else if (!low.equals("content-type") && !low.equals("accept")) {
                        headers.put(hk, hv);
                    }
                }
            } else if ((t.equals("-d") || t.equals("--data") || t.equals("--data-raw")
                    || t.equals("--data-binary")) && i + 1 < tokens.size()) {
                data = tokens.get(++i);
            } else if (t.equals("--url") && i + 1 < tokens.size()) {
                url = tokens.get(++i);
            } else if ((t.startsWith("http://") || t.startsWith("https://")) && url.isEmpty()) {
                url = t;
            }
        }
        if (url.isEmpty()) throw new Exception("No http(s) URL found in the curl command");

        String baseUrl = url;
        if (baseUrl.contains("/v1/messages") || baseUrl.contains("anthropic.com")) {
            kind = "anthropic";
            int idx = baseUrl.indexOf("/v1/messages");
            if (idx > 0) baseUrl = baseUrl.substring(0, idx);
        } else {
            for (String suffix : new String[]{"/chat/completions", "/responses", "/completions", "/models"}) {
                int idx = baseUrl.indexOf(suffix);
                if (idx > 0) { baseUrl = baseUrl.substring(0, idx); break; }
            }
        }
        while (baseUrl.endsWith("/")) baseUrl = baseUrl.substring(0, baseUrl.length() - 1);

        String host = new URL(url).getHost().toLowerCase(Locale.US);
        String name = host.replaceFirst("^(api|oai|open|router|text|models)\\.", "")
                .replaceAll("\\.[a-z]{2,8}$", "")
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^[^a-z]+|_+$", "");
        if (name.isEmpty()) name = "custom_api";
        if (name.length() > 32) name = name.substring(0, 32);

        String model = "";
        if (!data.isEmpty() && data.trim().startsWith("{")) {
            try {
                JSONObject j = new JSONObject(data);
                model = j.optString("model", "").trim();
            } catch (Exception ignored) { }
        }
        boolean placeholderKey = apiKey.isEmpty()
                || apiKey.startsWith("$")
                || apiKey.contains("YOUR_")
                || apiKey.contains("<")
                || apiKey.equalsIgnoreCase("xxx")
                || apiKey.equalsIgnoreCase("sk-...");
        return new JSONObject()
                .put("provider", name)
                .put("label", host)
                .put("kind", kind)
                .put("url", url)
                .put("base_url", baseUrl)
                .put("api_key", placeholderKey ? "" : apiKey)
                .put("placeholder_key", placeholderKey && !apiKey.isEmpty())
                .put("headers", headers)
                .put("model", model);
    }

    private static List<String> splitShellTokens(String s) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inSingle = false, inDouble = false, escaped = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (escaped) { cur.append(ch); escaped = false; continue; }
            if (ch == '\\' && !inSingle) { escaped = true; continue; }
            if (ch == '\'' && !inDouble) { inSingle = !inSingle; continue; }
            if (ch == '"' && !inSingle) { inDouble = !inDouble; continue; }
            if (Character.isWhitespace(ch) && !inSingle && !inDouble) {
                if (cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); }
                continue;
            }
            cur.append(ch);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    // ---------------- Low-level helpers ----------------

    private static String httpGet(String url, Map<String, String> headers, int timeoutMs) throws Exception {
        HttpURLConnection conn = NetRoute.open(new URL(url));
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", UA);
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
        }
        int code = conn.getResponseCode();
        String body = readStreamCapped(code >= 400 ? conn.getErrorStream() : conn.getInputStream(), 512_000);
        conn.disconnect();
        if (code >= 400) throw new Exception("HTTP " + code + ": " + body.substring(0, Math.min(200, body.length())));
        return body;
    }

    private static String httpPostJson(String url, String json, Map<String, String> headers,
                                       int timeoutMs) throws Exception {
        HttpURLConnection conn = NetRoute.open(new URL(url));
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", UA);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json, text/plain");
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
        }
        try (OutputStream out = conn.getOutputStream()) {
            out.write(json.getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        String body = readStreamCapped(code >= 400 ? conn.getErrorStream() : conn.getInputStream(), 256_000);
        conn.disconnect();
        if (code >= 400) throw new Exception("HTTP " + code + ": " + body.substring(0, Math.min(300, body.length())));
        return body;
    }

    private static byte[] readFileBytes(File f, int max) throws Exception {
        byte[] data = new byte[Math.max(0, max)];
        try (FileInputStream in = new FileInputStream(f)) {
            int off = 0, n;
            while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n;
            return off == data.length ? data : Arrays.copyOf(data, off);
        }
    }

    private static String readStreamCapped(InputStream in, int cap) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            int take = Math.min(n, cap - out.size());
            if (take > 0) out.write(buf, 0, take);
            if (out.size() >= cap) break;
        }
        try { in.close(); } catch (Exception ignored) { }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String cleanHtml(String html) {
        if (html == null || html.isEmpty()) return "";
        String s = html.replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("(?is)<noscript[^>]*>.*?</noscript>", " ")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</(p|div|li|h[1-6]|tr)>", "\n")
                .replaceAll("<[^>]+>", " ");
        return unescapeHtml(s).replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                .replaceAll("\\n{3,}", "\n\n").trim();
    }

    private static String unescapeHtml(String s) {
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ");
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        f.delete();
    }
}
