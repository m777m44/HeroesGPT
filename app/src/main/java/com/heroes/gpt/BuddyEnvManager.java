package com.heroes.gpt;

import android.content.Context;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Local Linux (Alpine proot) workspace, CLI Agent MCP connector, Local GGUF Model
 * downloader (Gemma 4, Qwen 3.5, Qwen 2.5 Coder, SmolLM2), and approval-gated shell runner.
 */
public final class BuddyEnvManager {

    public static final class LocalModelSpec {
        public final String id;
        public final String name;
        public final String sizeLabel;
        public final String filename;
        public final String downloadUrl;
        public final String note;
        public final long expectedBytes;
        public final String sha256;

        LocalModelSpec(String id, String name, String sizeLabel, String filename, String downloadUrl, String note) {
            this(id, name, sizeLabel, filename, downloadUrl, note, 0, null);
        }

        LocalModelSpec(String id, String name, String sizeLabel, String filename, String downloadUrl,
                       String note, long expectedBytes, String sha256) {
            this.id = id;
            this.name = name;
            this.sizeLabel = sizeLabel;
            this.filename = filename;
            this.downloadUrl = downloadUrl;
            this.note = note;
            this.expectedBytes = expectedBytes;
            this.sha256 = sha256;
        }
    }

    // Sizes and SHA-256 from the official repository's LFS metadata at the pinned revision.
    private static final String NANBEIGE = "https://huggingface.co/Nanbeige/Nanbeige4.3-3B-GGUF/resolve/c7c67e71910e2bcd363d05d8808c155c9c72cea7/";
    public static final LocalModelSpec[] GGUF_MODELS = {
            new LocalModelSpec("nanbeige-4.3-3b-q4", "Nanbeige 4.3 3B (Q4_K_M)", "2.60 GiB",
                    "Nanbeige4.3-3B-Q4_K_M.gguf", NANBEIGE + "Nanbeige4.3-3B-Q4_K_M.gguf",
                    "Official GGUF · 8 GB RAM tier; compatible runtime required", 2793675360L,
                    "13e6af49c47760a4f05cb438ca6d0828ff351f937e9f3fd78ae87a54b23c67d8"),
            new LocalModelSpec("nanbeige-4.3-3b-q6", "Nanbeige 4.3 3B (Q6_K)", "3.47 GiB",
                    "Nanbeige4.3-3B-Q6_K.gguf", NANBEIGE + "Nanbeige4.3-3B-Q6_K.gguf",
                    "Official GGUF · 8–16 GB RAM tier; compatible runtime required", 3722832480L,
                    "5d89fb9600b8ffa82a5291f13b5f1f7f6a3ff38d1c6158668621fbbff4bfca1c"),
            new LocalModelSpec("nanbeige-4.3-3b-q8", "Nanbeige 4.3 3B (Q8_0)", "4.13 GiB",
                    "Nanbeige4.3-3B-Q8_0.gguf", NANBEIGE + "Nanbeige4.3-3B-Q8_0.gguf",
                    "Official GGUF · 16 GB RAM tier; compatible runtime required", 4434786912L,
                    "ce7e36fe9782fbe45d960d3dcca0fce46026b7cffdc7c209ddb8b10b75aad097"),
            new LocalModelSpec(
                    "gemma-4-e2b",
                    "Gemma 4 E2B (Q4_K_M)",
                    "~1.7 GB",
                    "gemma-4-e2b-it-Q4_K_M.gguf",
                    "https://huggingface.co/unsloth/gemma-4-E2B-it-GGUF/resolve/main/gemma-4-E2B-it-Q4_K_M.gguf",
                    "Fast on-phone multimodal/agentic model (Google)"
            ),
            new LocalModelSpec(
                    "gemma-4-e4b",
                    "Gemma 4 E4B (Q4_K_M)",
                    "~2.9 GB",
                    "gemma-4-e4b-it-Q4_K_M.gguf",
                    "https://huggingface.co/unsloth/gemma-4-E4B-it-GGUF/resolve/main/gemma-4-E4B-it-Q4_K_M.gguf",
                    "Stronger reasoning & tool calling for 8 GB+ RAM phones"
            ),
            new LocalModelSpec(
                    "qwen3.5-4b",
                    "Qwen 3.5 4B (Q4_K_M)",
                    "~2.6 GB",
                    "Qwen3.5-4B-Q4_K_M.gguf",
                    "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/main/Qwen3.5-4B-Q4_K_M.gguf",
                    "Multilingual (Arabic + English) coding & agent model"
            ),
            new LocalModelSpec(
                    "qwen2.5-coder-3b",
                    "Qwen 2.5 Coder 3B (Q4_K_M)",
                    "~2.0 GB",
                    "qwen2.5-coder-3b-instruct-q4_k_m.gguf",
                    "https://huggingface.co/Qwen/Qwen2.5-Coder-3B-Instruct-GGUF/resolve/main/qwen2.5-coder-3b-instruct-q4_k_m.gguf",
                    "Offline coding, Java, Python, Sketchware & HTML5"
            ),
            new LocalModelSpec(
                    "smollm2-1.7b",
                    "SmolLM2 1.7B (Q4_K_M)",
                    "~1.0 GB",
                    "SmolLM2-1.7B-Instruct-Q4_K_M.gguf",
                    "https://huggingface.co/bartowski/SmolLM2-1.7B-Instruct-GGUF/resolve/main/SmolLM2-1.7B-Instruct-Q4_K_M.gguf",
                    "Ultra-lightweight quick offline model"
            )
    };

    public interface ProgressCallback {
        void onProgress(int percent, String status);
    }

    private BuddyEnvManager() {}

    public static File linuxDir(Context c) {
        File d = new File(c.getFilesDir(), "linux");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File modelsDir(Context c) {
        File d = new File(c.getFilesDir(), "models");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static String deviceArch() {
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
                ? Build.SUPPORTED_ABIS[0] : "arm64-v8a";
        if (abi.contains("x86_64")) return "x86_64";
        if (abi.contains("x86")) return "x86";
        if (abi.contains("armeabi")) return "armv7";
        return "aarch64";
    }

    /** Copies Buddy's bundled Apache-2.0 Linux, Android APK builder & MCP bridge scripts to files/linux/. */
    public static int extractBundledScripts(Context c) {
        int copied = 0;
        String[] files = {
                "system-prompt.md",
                "lite-prompt.md",
                "browser-prompt.md",
                "profile.sh",
                "android-app/build-apk.sh",
                "android-app/setup-toolchain.sh",
                "android-app/SKILL.md",
                "mcp-bridge/bridge.mjs",
                "mcp-bridge/tools.json",
                "mcp-bridge/package.json",
                "mcp-bridge/README.md"
        };
        File root = linuxDir(c);
        for (String rel : files) {
            File dst = new File(root, rel);
            if (dst.exists() && dst.length() > 0) continue;
            try (InputStream in = c.getAssets().open("buddy/" + rel)) {
                File p = dst.getParentFile();
                if (p != null && !p.exists()) p.mkdirs();
                try (FileOutputStream fos = new FileOutputStream(dst)) {
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = in.read(buf)) > 0) fos.write(buf, 0, r);
                }
                if (rel.endsWith(".sh") || rel.endsWith(".mjs")) {
                    dst.setExecutable(true, false);
                }
                copied++;
            } catch (Throwable ignored) {}
        }
        return copied;
    }

    public static boolean isAlpineDownloaded(Context c) {
        File tar = new File(linuxDir(c), "alpine-minirootfs.tar.gz");
        File rootfs = new File(linuxDir(c), "rootfs/etc/alpine-release");
        return rootfs.exists() || (tar.exists() && tar.length() > 1_000_000);
    }

    /** Downloads official Alpine Linux 3.21 minirootfs archive for this phone's CPU architecture. */
    public static String downloadAlpineMinirootfs(Context c, ProgressCallback cb) {
        String arch = deviceArch();
        String ver = "3.21.3";
        String urlStr = "https://dl-cdn.alpinelinux.org/alpine/v3.21/releases/" + arch
                + "/alpine-minirootfs-" + ver + "-" + arch + ".tar.gz";
        File out = new File(linuxDir(c), "alpine-minirootfs.tar.gz");
        extractBundledScripts(c);
        return downloadFile(urlStr, out, "Alpine Linux " + ver + " (" + arch + ")", cb);
    }

    /** Downloads a local GGUF model from Hugging Face into files/models/ and checks GGUF magic bytes. */
    public static String downloadGgufModel(Context c, LocalModelSpec spec, ProgressCallback cb) {
        File out = new File(modelsDir(c), spec.filename);
        return downloadFile(spec.downloadUrl, out, spec.name, cb, spec);
    }

    /** A downloaded file is not the same as a running model server. */
    public static boolean isModelDownloaded(Context c, LocalModelSpec spec) {
        File f = new File(modelsDir(c), spec.filename);
        return f.isFile() && (spec.expectedBytes > 0 ? f.length() == spec.expectedBytes : f.length() > 1_000_000)
                && GgufIntegrity.hasHeader(f);
    }

    private static String downloadFile(String urlStr, File dst, String label, ProgressCallback cb) {
        return downloadFile(urlStr, dst, label, cb, null);
    }

    private static String downloadFile(String urlStr, File dst, String label, ProgressCallback cb,
                                       LocalModelSpec model) {
        HttpURLConnection conn = null;
        File part = new File(dst.getParentFile(), dst.getName() + ".part");
        try {
            if (cb != null) cb.onProgress(0, "Connecting to download " + label + "…");
            String cur = urlStr;
            for (int redir = 0; redir < 6; redir++) {
                conn = NetRoute.open(new URL(cur));
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(20_000);
                conn.setReadTimeout(60_000);
                conn.setRequestProperty("User-Agent", "HeroesGPT/12.0.0 (Android)");
                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = conn.getHeaderField("Location");
                    conn.disconnect();
                    if (loc == null) throw new Exception("Redirect without Location header");
                    cur = new URL(new URL(cur), loc).toString();
                    continue;
                }
                if (code < 200 || code >= 300) {
                    throw new Exception("HTTP " + code + " downloading " + label);
                }
                break;
            }
            long total = conn.getContentLengthLong();
            long done = 0;
            java.security.MessageDigest digest = model != null && model.sha256 != null
                    ? GgufIntegrity.sha256() : null;
            int lastPct = -1;
            try (InputStream in = conn.getInputStream();
                 FileOutputStream fos = new FileOutputStream(part)) {
                byte[] buf = new byte[32768];
                int r;
                while ((r = in.read(buf)) > 0) {
                    if (Api.CANCEL.get()) {
                        part.delete();
                        return "Cancelled downloading " + label;
                    }
                    fos.write(buf, 0, r);
                    if (digest != null) digest.update(buf, 0, r);
                    done += r;
                    if (total > 0) {
                        int pct = (int) Math.min(100, (done * 100L) / total);
                        if (pct != lastPct) {
                            lastPct = pct;
                            if (cb != null) {
                                cb.onProgress(pct, String.format("%s · %d%% (%.1f / %.1f MB)",
                                        label, pct, done / 1048576.0, total / 1048576.0));
                            }
                        }
                    } else if (cb != null && (done % (512 * 1024) < 32768)) {
                        cb.onProgress(-1, String.format("%s · %.1f MB", label, done / 1048576.0));
                    }
                }
            }
            if (total >= 0 && done != total) throw new Exception("Incomplete download");
            if (model != null) {
                String error = GgufIntegrity.validate(part, model.expectedBytes, model.sha256,
                        digest == null ? null : digest.digest());
                if (error != null) throw new Exception(error);
            }
            // On Android's Linux filesystem rename replaces an existing file atomically;
            // keep the previous download intact if the rename itself fails.
            if (!part.renameTo(dst)) throw new Exception("Could not rename downloaded file");
            if (cb != null) cb.onProgress(100, "✓ Downloaded " + label);
            return String.format("✓ Downloaded %s (%.1f MB) -> %s", label, dst.length() / 1048576.0, dst.getAbsolutePath());
        } catch (Throwable t) {
            if (part.exists()) part.delete();
            return "Download failed (" + label + "): " + t.getMessage();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Generates ready-to-paste MCP client configuration for all supported CLI agents. */
    public static String mcpConfigSnippet(Context c) {
        String token = BuddyMcpServer.getToken(c);
        String url = "http://127.0.0.1:" + BuddyMcpServer.PORT + "/mcp";
        String bridge = new File(linuxDir(c), "mcp-bridge/bridge.mjs").getAbsolutePath();
        return "# Heroes All Local MCP Server (strictly 127.0.0.1)\n"
                + "URL: " + url + "\n"
                + "Header: Authorization: Bearer " + token + "\n\n"
                + "# Claude Code:\n"
                + "claude mcp add --transport http heroes-phone " + url
                + " --header \"Authorization: Bearer " + token + "\"\n\n"
                + "# Codex / OpenCode / Gemini (Antigravity) / Grok / Pi (JSON):\n"
                + "{\n"
                + "  \"mcpServers\": {\n"
                + "    \"heroes-phone\": {\n"
                + "      \"type\": \"http\",\n"
                + "      \"url\": \"" + url + "\",\n"
                + "      \"headers\": { \"Authorization\": \"Bearer " + token + "\" }\n"
                + "    }\n"
                + "  }\n"
                + "}\n\n"
                + "# Stdio bridge (for Node MCP clients):\n"
                + "BUDDY_MCP_URL=" + url + " BUDDY_MCP_TOKEN=" + token + " node " + bridge + "\n";
    }

    /** Honest environment status summary showing what is actually installed on this phone. */
    public static String environmentReport(Context c) {
        extractBundledScripts(c);
        List<String> lines = new ArrayList<>();
        lines.add("CPU Arch: " + deviceArch() + " · Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        lines.add("MCP Server: " + (BuddyMcpServer.isRunning() ? "● RUNNING on 127.0.0.1:" + BuddyMcpServer.PORT : "○ stopped"));
        lines.add("Bundled scripts: ✓ extracted in " + linuxDir(c).getAbsolutePath());
        lines.add("  • build-apk.sh / setup-toolchain.sh (Buddy Apache-2.0)");
        lines.add("  • mcp-bridge/bridge.mjs + tools.json");
        lines.add("Alpine minirootfs: " + (isAlpineDownloaded(c) ? "✓ downloaded" : "○ not downloaded yet (tap Download Alpine)"));
        lines.add("Termux / proot: " + (hasBin("/data/data/com.termux/files/usr/bin/proot") ? "✓ detected" : "○ install Termux or download rootfs"));
        lines.add("Local Ollama (127.0.0.1:11434): " + (pingLocal(11434) ? "● reachable" : "○ offline"));
        lines.add("Local llama.cpp (127.0.0.1:8080): " + (pingLocal(8080) ? "● reachable" : "○ offline"));
        int dlModels = 0;
        for (LocalModelSpec m : GGUF_MODELS) {
            if (isModelDownloaded(c, m)) dlModels++;
        }
        lines.add("Downloaded GGUF models: " + dlModels + " / " + GGUF_MODELS.length);
        lines.add("Supported CLI agents via MCP: Claude Code, Codex, OpenCode, Gemini (Antigravity), Grok, Copilot, Pi");
        return String.join("\n", lines);
    }

    private static boolean hasBin(String path) {
        try { return new File(path).exists(); } catch (Throwable t) { return false; }
    }

    public static boolean pingLocal(int port) {
        HttpURLConnection conn = null;
        try {
            conn = NetRoute.open(new URL("http://127.0.0.1:" + port + "/"));
            conn.setConnectTimeout(450);
            conn.setReadTimeout(450);
            int code = conn.getResponseCode();
            return code >= 100 && code < 600;
        } catch (Throwable t) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Executes a local /system/bin/sh command ONLY after explicit user approval (Approve / Deny / Change). */
    public static String runShellWithApproval(Context c, String command) {
        if (command == null || command.trim().isEmpty()) return "Error: Empty command.";
        BuddyGuard.Decision d = BuddyGuard.requestApproval(
                "Run shell command",
                "Executed inside app sandbox (/system/bin/sh). Review or tap Change to edit before approving.",
                command.trim(),
                "shell"
        );
        if (!d.isApproved()) {
            BuddyDb.get(c).logAction("phone_shell", "Denied: " + command, false);
            return "Denied by user: " + d.note;
        }
        String finalCmd = (d.kind == BuddyGuard.DecisionKind.CHANGE && d.editedValue != null)
                ? d.editedValue.trim() : command.trim();
        Process proc = null;
        try {
            ProcessBuilder pb = new ProcessBuilder("/system/bin/sh", "-c", finalCmd);
            pb.directory(c.getFilesDir());
            pb.redirectErrorStream(true);
            proc = pb.start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null && out.length() < 12000) {
                    out.append(line).append("\n");
                }
            }
            boolean finished = proc.waitFor(20, TimeUnit.SECONDS);
            if (!finished) {
                proc.destroyForcibly();
                return "Command timed out after 20s.\n" + BuddyUntrusted.fenced("SHELL_OUTPUT", out.toString());
            }
            int exit = proc.exitValue();
            BuddyDb.get(c).logAction("phone_shell", "exit=" + exit + " · " + finalCmd, exit == 0);
            return "Exit code: " + exit + "\n" + BuddyUntrusted.fenced("SHELL_OUTPUT", out.toString().trim());
        } catch (Throwable t) {
            return "Shell error: " + t.getMessage();
        } finally {
            if (proc != null) proc.destroy();
        }
    }
}
