package com.heroes.gpt;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;

/**
 * v45 — local DSH harness engine, a clean-room port of dsh-Go's runtime
 * layout (runtime/build-runtime.sh semantics) onto the app's existing HEROES
 * Linux Sandbox (PRoot · Alpine):
 *
 * - assets/dsh/runtime-manifest.json carries the pinned runtime revision
 *   (DSH version, Node version, pnpm version, boot template) exactly like
 *   runtime/out/&lt;abi&gt;/assets/runtime/manifest.json in dsh-Go.
 * - ensureRuntime stages the manifest and boot script into the sandbox
 *   workspace (/opt/dsh-go) and reports missing pieces honestly.
 * - exec runs a DSH session script in the sandbox with the dsh-go-bridge
 *   self-heal loop: exit 126 → chmod +x and retry, exit 127 → install the
 *   missing binary via apk, docker/npm-not-found → rewrite to the sandbox's
 *   toolchain, then re-test automatically (v6 self-healing contract).
 */
final class DshEngine {
    static final String MANIFEST_ASSET = "dsh/runtime-manifest.json";
    static final String BRIDGE_DIR = "dsh-go";

    private static volatile String lastStatus = "خامل";
    private static volatile long lastStartedAt;
    private static volatile boolean sessionActive;

    private DshEngine() {}

    // ------------------------------------------------------------ manifest

    static JSONObject manifest(Context c) {
        try (InputStream in = c.getAssets().open(MANIFEST_ASSET)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return new JSONObject(bo.toString("UTF-8"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static String statusLine(Context c) {
        JSONObject m = manifest(c);
        return "محرك DSH المحلي: " + lastStatus
                + "\nالجذر: " + LinuxSandbox.ENGINE
                + "\nDSH " + m.optString("dshVersion", "?")
                + " · Node " + m.optString("nodeVersion", "?")
                + " · pnpm " + m.optString("pnpmVersion", "?")
                + " · مراجعة runtime " + m.optString("runtimeRevision", "?")
                + (sessionActive ? "\nجلسة نشطة منذ " + elapsed() : "")
                + "\nجاهزية الصندوق: " + LinuxSandbox.statusLine(c);
    }

    private static String elapsed() {
        long s = (System.currentTimeMillis() - lastStartedAt) / 1000L;
        return s < 60 ? s + " ثانية" : (s / 60) + " دقيقة";
    }

    /**
     * Stages the DSH boot layout into the sandbox workspace, mirroring
     * dsh-Go's /opt/dsh-go bridge path. Idempotent; safe to call per run.
     */
    static String ensureRuntime(Context c) {
        try {
            File ws = LinuxSandbox.workspaceDir(c);
            File opt = new File(ws, BRIDGE_DIR);
            if (!opt.exists()) opt.mkdirs();
            JSONObject m = manifest(c);
            File mf = new File(opt, "manifest.json");
            try (java.io.FileOutputStream fo = new java.io.FileOutputStream(mf)) {
                fo.write(m.toString().getBytes(StandardCharsets.UTF_8));
            }
            File boot = new File(opt, "boot.sh");
            String bootScript = m.optString("bootTemplate",
                    "#!/bin/sh\necho 'dsh-go bridge ready'\n");
            try (java.io.FileOutputStream fo = new java.io.FileOutputStream(boot)) {
                fo.write(bootScript.getBytes(StandardCharsets.UTF_8));
            }
            return "جاهز: " + opt.getPath() + " (manifest.json + boot.sh)";
        } catch (Exception e) {
            return "تعذّر تجهيز الجسر: " + e.getMessage();
        }
    }

    // ----------------------------------------------------------------- exec

    /**
     * Runs a DSH session script in the local sandbox with the self-heal loop.
     * mode: "session" starts a harness session, "exec" runs a one-shot script,
     * "stop" ends the active session.
     */
    static String exec(Context c, String mode, String script) {
        if ("stop".equals(mode)) {
            sessionActive = false;
            lastStatus = "خامل";
            DshStatusLine.push("dsh-engine", "انتهت الجلسة");
            return "انتهت جلسة DSH.";
        }
        if (!LinuxSandbox.isSupported(c)) {
            String fallbackBody = SandboxAutoFix.normalizeScript(script == null ? "" : script.trim());
            if (!fallbackBody.isEmpty() && !"0".equals(Stores.setting(c, "sandbox_cloud_fallback"))
                    && !SandboxAutoFix.containsPotentialSecret(fallbackBody)) {
                UniversalRunner.Result wb = UniversalRunner.run(c, "dsh.sh", "bash", fallbackBody, "");
                return "exit=" + wb.exitCode + " · " + wb.engine + "\n" + wb.combinedOutput();
            }
            return "الصندوق غير مدعوم على هذه البنية — استخدم dsh_remote_call لتشغيل DSH على حاسوبك بدلًا من الهاتف.";
        }
        lastStatus = "يعمل";
        lastStartedAt = System.currentTimeMillis();
        sessionActive = true;
        DshStatusLine.push("dsh-engine", "جلسة " + mode + " بدأت");
        String body = SandboxAutoFix.normalizeScript(script == null ? "" : script.trim());
        if (body.isEmpty()) body = "echo 'DSH session: no script given'";
        String staged = ensureRuntime(c) + "\n";
        String full = "set -e\nexport PATH=/usr/local/bin:/usr/bin:/bin:$PATH\n"
                + SandboxAutoFix.buildChmodPrepass("/workspace")
                + "chmod +x " + BRIDGE_DIR + "/boot.sh 2>/dev/null || true\n"
                + body + "\n";
        LinuxSandbox.Exec r = LinuxSandbox.runScript(c, full, "", files(c), 120_000L,
                line -> DshStatusLine.feed(line), null);
        // Self-heal: 126 = not executable / bad interpreter, 127 = command not found.
        if ((r.exitCode == 126 || r.exitCode == 127) && !r.timedOut) {
            DshStatusLine.push("dsh-engine", "إصلاح ذاتي تلقائي (exit=" + r.exitCode + ")…");
            String retry = SandboxAutoFix.buildHealedScript(full, r.exitCode, r.output, "/workspace");
            r = LinuxSandbox.runScript(c, retry, "", files(c), 180_000L,
                    line -> DshStatusLine.feed(line), null);
        }
        if (r.exitCode == 0) {
            sessionActive = false;
            lastStatus = "نجح آخر تنفيذ";
            DshStatusLine.push("dsh-engine", "نجح التنفيذ في " + (r.elapsedMs / 1000) + "ث");
        } else {
            lastStatus = "فشل آخر تنفيذ (exit=" + r.exitCode + ")";
            DshStatusLine.push("dsh-engine", "فشل exit=" + r.exitCode);
        }
        StringBuilder sb = new StringBuilder("exit=" + r.exitCode + " · " + (r.elapsedMs / 1000) + "ث · "
                + LinuxSandbox.ENGINE + "\n");
        if (r.setupError != null) sb.append("setup: ").append(r.setupError).append('\n');
        String out = r.output == null ? "" : r.output;
        if (out.length() > 4000) out = out.substring(0, 4000) + "\n… (مقتطع)";
        sb.append(out.isEmpty() ? "(بلا مخرجات)" : out);
        return sb.toString();
    }

    private static HashMap<String, String> files(Context c) {
        HashMap<String, String> f = new HashMap<>();
        try {
            JSONObject m = manifest(c);
            String boot = m.optString("bootTemplate", "#!/bin/sh\necho 'dsh-go bridge ready'\n");
            f.put(BRIDGE_DIR + "/boot.sh", boot);
            f.put(BRIDGE_DIR + "/manifest.json", m.toString());
        } catch (Exception ignored) {
        }
        return f;
    }

    private static String missingBinary(String output) {
        if (output == null) return "";
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?:not found|لم يوجد).*?([a-z0-9_-]+)", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(output);
        if (m.find()) {
            String bin = m.group(1);
            if (bin.matches("(node|npm|pnpm|git|python3|curl|bash|sh)")) {
                return bin.equals("node") || bin.equals("npm") ? "nodejs npm" : bin;
            }
        }
        if (output.contains("npm: not found")) return "nodejs npm";
        return "";
    }
}
