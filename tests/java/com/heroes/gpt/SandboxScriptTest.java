package com.heroes.gpt;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

/** Checks the generated Linux-sandbox shell (syntax and behaviour) on a real POSIX sh. */
public final class SandboxScriptTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        packageMapping();
        safePaths();
        workspaceSymlinks();
        diagnostics();
        resolvConf();
        fakeProc();
        generatedScriptPass();
        bootScriptShape();
        shellSyntax();
        bootRunsAndWritesBothProfiles();
        aptShimBehaviour();
        sudoShimBehaviour();
        System.out.println("Sandbox script tests passed (" + checks + " checks)");
    }

    private static void packageMapping() {
        eq("build-base", SandboxScript.mapPackage("build-essential"));
        eq("py3-pip", SandboxScript.mapPackage("python3-pip"));
        eq("py3-pip", SandboxScript.mapPackage("python3-pip:arm64"));
        eq("git", SandboxScript.mapPackage("git=1:2.43.0-1"));
        eq("nodejs", SandboxScript.mapPackage("nodejs"));
        eq("openjdk17", SandboxScript.mapPackage("default-jdk"));
        eq("", SandboxScript.mapPackage("software-properties-common"));
        eq("", SandboxScript.mapPackage(null));
        eq("'it'\\''s'", SandboxScript.shQuote("it's"));
    }

    private static void safePaths() {
        eq("src/app.js", SandboxScript.safeRelativePath("src/app.js"));
        eq("src/app.js", SandboxScript.safeRelativePath("/src//./app.js"));
        eq("src/app.js", SandboxScript.safeRelativePath("src\\app.js"));
        eq(null, SandboxScript.safeRelativePath("../etc/passwd"));
        eq(null, SandboxScript.safeRelativePath("a/../../b"));
        eq(null, SandboxScript.safeRelativePath("   "));
        eq(null, SandboxScript.safeRelativePath(null));
    }

    private static void workspaceSymlinks() throws Exception {
        File root = Files.createTempDirectory("heroes-workspace").toFile();
        File outside = Files.createTempDirectory("heroes-outside").toFile();
        eq(new File(root, "src/main.sh").getCanonicalFile(), SandboxScript.workspaceFile(root, "src/main.sh"));
        Files.createSymbolicLink(new File(root, "link").toPath(), outside.toPath());
        try { SandboxScript.workspaceFile(root, "link/test.sh"); throw new AssertionError("symlink escape allowed"); }
        catch (java.io.IOException expected) { checks++; }
        try { SandboxScript.workspaceFile(root, ".heroes/run.sh"); throw new AssertionError("reserved path allowed"); }
        catch (java.io.IOException expected) { checks++; }
        Files.createDirectory(new File(root, ".heroes").toPath());
        Files.createSymbolicLink(new File(root, "control-link").toPath(), new File(root, ".heroes").toPath());
        try { SandboxScript.workspaceFile(root, "control-link/run.sh"); throw new AssertionError("reserved alias allowed"); }
        catch (java.io.IOException expected) { checks++; }
    }

    private static void diagnostics() {
        String log = "/workspace/.heroes/run_1.sh: line 12: docker: command not found\n"
                + "/workspace/.heroes/run_1.sh: line 15: ./launch_sandbox.sh: No such file or directory";
        String advice = SandboxDiagnostics.explain(127, log);
        yes(advice.contains("Docker") && advice.contains("./launch_sandbox.sh") && advice.contains("/workspace"), "Docker and missing file diagnosed");
        yes(!SandboxDiagnostics.explain(127, "npm: command not found").contains("Docker"), "generic failure is not misdiagnosed");
        eq("", SandboxDiagnostics.explain(1, log));
        String permission = SandboxDiagnostics.explain(126, "./run.sh: Permission denied");
        yes(permission.contains("صلاحيات") && permission.contains("noexec") && permission.contains("لم يُعَد"), "126 explains permission uncertainty without retries");
        String cloud = SandboxDiagnostics.explain(126, "OCI runtime error: crun");
        yes(cloud.contains("محتمل") && !cloud.contains("أُعيدت المحاولة"), "cloud failure is not reported as repaired");
    }

    private static void resolvConf() {
        String r = SandboxScript.resolvConf(Arrays.asList("/192.168.1.1", "fe80::1%wlan0", "192.168.1.1"));
        yes(r.startsWith("nameserver 192.168.1.1\n"), "device DNS first");
        yes(!r.contains("fe80"), "link-local resolver dropped");
        yes(r.contains("nameserver 8.8.8.8\n"), "public fallback present");
        yes(count(r, "nameserver ") <= 3, "musl supports three nameservers");
        String none = SandboxScript.resolvConf(Collections.<String>emptyList());
        yes(none.startsWith("nameserver 8.8.8.8\nnameserver 1.1.1.1\n"), "fallback-only resolv.conf");
    }

    private static void fakeProc() {
        String st = SandboxScript.fakeProcStat(4);
        yes(st.startsWith("cpu  "), "aggregate cpu line");
        yes(st.contains("\ncpu3 ") && !st.contains("\ncpu4 "), "one line per core");
        yes(SandboxScript.fakeProcStat(0).contains("\ncpu0 "), "at least one core");
    }

    /** v63 (pack 3.1): shebang, docker neutralization and the combined pre-run pass. */
    private static void generatedScriptPass() {
        eq("#!/bin/sh\necho hi\n", SandboxAutoFix.ensureShebang("echo hi\n"));
        eq("#!/usr/bin/env python3\nprint(1)\n", SandboxAutoFix.ensureShebang("#!/usr/bin/env python3\nprint(1)\n"));
        eq("", SandboxAutoFix.ensureShebang(null));
        eq("", SandboxAutoFix.ensureShebang(""));

        String stripped = SandboxAutoFix.neutralizeDocker(
                "set -e\ndocker run --rm alpine echo hi\n./after.sh\n");
        yes(stripped.contains("# [heroes] skipped (docker is unavailable inside PRoot): docker run"),
                "docker command is commented out");
        yes(stripped.contains("./after.sh"), "commands after docker still run");
        yes(!stripped.contains("\ndocker run"), "no live docker invocation remains");

        String continued = SandboxAutoFix.neutralizeDocker(
                "docker run --rm \\\n  -v /x:/y \\\n  alpine echo done\nnext\n");
        yes(count(continued, "# [heroes] skipped") == 3, "a continued docker command is fully skipped");
        yes(continued.endsWith("next\n"), "the line after the continuation runs");

        String heredoc = SandboxAutoFix.neutralizeDocker(
                "cat <<EOF\n docker run alpine\nEOF\necho ok\n");
        yes(heredoc.contains("\n docker run alpine\n"), "heredoc data is left intact");
        yes(heredoc.contains("echo ok"), "code after the heredoc runs");

        String combined = SandboxAutoFix.prepareGeneratedScript("\r\n#!/bin/sh\r\ndocker ps\r\n");
        yes(combined.startsWith("#!/bin/sh\n"), "CRLF fixed and shebang kept");
        yes(!combined.contains("\ndocker ps"), "docker stripped by the combined pass");
        eq(SandboxAutoFix.prepareGeneratedScript("echo x\n"), SandboxAutoFix.prepareGeneratedScript(
                SandboxAutoFix.prepareGeneratedScript("echo x\n")));
    }

    private static void bootScriptShape() {
        String boot = SandboxScript.bootScript("/workspace/.heroes/run_1.sh", true);
        yes(boot.startsWith("#!/bin/sh\n"), "shebang");
        yes(boot.contains("export DEBIAN_FRONTEND=noninteractive"), "noninteractive frontend exported");
        yes(boot.contains("apt-get update -qq && apt-get install -y bash git nodejs npm python3 py3-pip curl wget tar unzip"),
                "requested install command covers the pack's first-run toolchain");
        yes(boot.contains("for heroes_t in bash git node npm python3 curl; do"),
                "every eager tool is checked before the user script");
        yes(boot.contains("busybox --install -s 2>/dev/null || true"),
                "busybox applet links are rebuilt as root (PRoot symlink repair)");
        yes(boot.contains("heroes_ensure_build '/workspace/.heroes/run_1.sh'"),
                "build-base/go are installed on demand against the guest script");
        yes(boot.contains("apk add --no-progress build-base") && boot.contains("apk add --no-progress go"),
                "the heavy toolchain install commands exist");
        yes(boot.contains("export PATH=" + SandboxScript.GUEST_PATH), "PATH maps /usr/local/bin and /usr/bin");
        yes(boot.contains("for heroes_profile in /root/.bashrc /root/.profile; do"), "both interactive profiles are configured separately");
        yes(boot.contains("export npm_config_prefix=/root/.npm-global"), "global npm binary path matches PATH");
        yes(!boot.contains("' )\\n"), "generated shell has real line endings");
        yes(!SandboxScript.VERIFY_COMMAND.contains(SandboxScript.VERIFY_MARKER),
                "verify command never contains the marker literally");
        yes(SandboxScript.VERIFY_COMMAND.contains("2>/dev/null")
                && SandboxScript.VERIFY_COMMAND.contains(" | ")
                && SandboxScript.VERIFY_COMMAND.contains(" > /tmp/"),
                "verify command exercises redirection and a pipe");
        yes(boot.contains("cd /workspace || exit 97"), "runs inside the workspace");
        yes(boot.indexOf("apt-get install") < boot.indexOf("exec bash"), "install happens before the user script");
        yes(boot.contains("heroes_ensure_agents '/workspace/.heroes/run_1.sh'"),
                "agents auto-install runs against the guest script");
        yes(boot.contains("grep -E '^(opencode|claude|codex|antigravity|agy|grok|copilot|pi)$'"),
                "agent references detected from script text");
        yes(boot.indexOf("heroes_ensure_agents ") < boot.indexOf("cd /workspace || exit 97"),
                "agent install happens before the user script");
        String quick = SandboxScript.bootScript("/workspace/a b.sh", false);
        yes(!quick.contains("apt-get"), "tool check can be skipped");
        yes(quick.contains("exec bash '/workspace/a b.sh'"), "script path is quoted");
    }

    private static void shellSyntax() throws Exception {
        File dir = Files.createTempDirectory("heroes-sbx").toFile();
        String[][] scripts = {
                {"boot.sh", SandboxScript.bootScript("/workspace/.heroes/run.sh", true)},
                {"boot-quick.sh", SandboxScript.bootScript("/workspace/it's.sh", false)},
                {"apt-get", SandboxScript.aptShim()},
                {"sudo", SandboxScript.sudoShim()}
        };
        for (String[] sc : scripts) {
            File f = new File(dir, sc[0]);
            Files.write(f.toPath(), sc[1].getBytes(StandardCharsets.UTF_8));
            String[] r = sh(null, "sh", "-n", f.getAbsolutePath());
            yes("0".equals(r[0]), "sh -n " + sc[0] + " -> " + r[1]);
        }
    }

    private static void bootRunsAndWritesBothProfiles() throws Exception {
        File dir = Files.createTempDirectory("heroes-boot-run").toFile();
        File home = new File(dir, "home");
        File workspace = new File(dir, "workspace");
        home.mkdirs(); workspace.mkdirs();
        File user = new File(workspace, "run.sh");
        Files.write(user.toPath(), "echo sandbox-ok\n".getBytes(StandardCharsets.UTF_8));
        String script = SandboxScript.bootScript("/workspace/run.sh", false)
                .replace("/workspace", workspace.getAbsolutePath())
                .replace("/root", home.getAbsolutePath());
        File boot = new File(dir, "boot.sh");
        Files.write(boot.toPath(), script.getBytes(StandardCharsets.UTF_8));
        String[] result = sh(null, "sh", boot.getAbsolutePath());
        yes("0".equals(result[0]) && result[1].contains("sandbox-ok"), "boot runs user script: " + result[1]);
        for (String name : new String[]{".profile", ".bashrc"}) {
            File profile = new File(home, name);
            yes(profile.isFile(), name + " is created");
            String body = new String(Files.readAllBytes(profile.toPath()), StandardCharsets.UTF_8);
            yes(body.contains("heroes-guest-path"), name + " contains the PATH marker");
        }
        result = sh(null, "sh", boot.getAbsolutePath());
        yes("0".equals(result[0]), "boot can run repeatedly");
        for (String name : new String[]{".profile", ".bashrc"}) {
            String body = new String(Files.readAllBytes(new File(home, name).toPath()), StandardCharsets.UTF_8);
            yes(count(body, "heroes-guest-path") == 1, name + " setup is idempotent");
        }
    }

    private static void aptShimBehaviour() throws Exception {
        File dir = Files.createTempDirectory("heroes-apt").toFile();
        File shim = new File(dir, "apt-get");
        Files.write(shim.toPath(), SandboxScript.aptShim().getBytes(StandardCharsets.UTF_8));
        File apk = new File(dir, "apk");
        Files.write(apk.toPath(), ("#!/bin/sh\n"
                + "echo \"APK:$*\"\n"
                + "case \" $* \" in *\" nosuchpkg \"*) exit 1 ;; esac\n"
                + "exit 0\n").getBytes(StandardCharsets.UTF_8));
        apk.setExecutable(true);
        String path = dir.getAbsolutePath() + ":" + System.getenv("PATH");

        String[] r = sh(path, "sh", shim.getAbsolutePath(), "update", "-qq");
        eq("0", r[0]);
        eq("APK:update --no-progress -q", r[1].trim());

        r = sh(path, "sh", shim.getAbsolutePath(), "install", "-y", "bash", "git", "nodejs", "npm");
        eq("0", r[0]);
        eq("APK:add --no-progress bash git nodejs npm", r[1].trim());

        r = sh(path, "sh", shim.getAbsolutePath(), "-o", "Dpkg::Options::=--force-confold", "install", "-y",
                "--no-install-recommends", "build-essential", "python3-pip:arm64", "git=1:2.43",
                "software-properties-common", "g++");
        eq("0", r[0]);
        eq("APK:add --no-progress build-base py3-pip git g++", r[1].trim());

        r = sh(path, "sh", shim.getAbsolutePath(), "install", "-y", "apt-utils");
        eq("0", r[0]);
        eq("", r[1].trim());

        r = sh(path, "sh", shim.getAbsolutePath(), "install", "-y", "git", "nosuchpkg");
        eq("100", r[0]);
        yes(r[1].contains("not available in Alpine repositories: nosuchpkg"), "missing package is reported: " + r[1]);

        r = sh(path, "sh", shim.getAbsolutePath(), "autoremove", "-y");
        eq("0", r[0]);
        r = sh(path, "sh", shim.getAbsolutePath(), "remove", "-y", "vim");
        eq("APK:del --no-progress vim", r[1].trim());
    }

    private static void sudoShimBehaviour() throws Exception {
        File dir = Files.createTempDirectory("heroes-sudo").toFile();
        File shim = new File(dir, "sudo");
        Files.write(shim.toPath(), SandboxScript.sudoShim().getBytes(StandardCharsets.UTF_8));
        String[] r = sh(null, "sh", shim.getAbsolutePath(), "-E", "-u", "root", "echo", "hi there");
        eq("0", r[0]);
        eq("hi there", r[1].trim());
        r = sh(null, "sh", shim.getAbsolutePath(), "FOO=bar", "sh", "-c", "echo $FOO");
        eq("bar", r[1].trim());
        r = sh(null, "sh", shim.getAbsolutePath(), "-v");
        eq("0", r[0]);
        r = sh(null, "sh", shim.getAbsolutePath(), "sh", "-c", "exit 7");
        eq("7", r[0]);
    }

    private static String[] sh(String path, String... cmd) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        if (path != null) {
            Map<String, String> env = pb.environment();
            env.put("PATH", path);
        }
        Process p = pb.start();
        p.getOutputStream().close();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (InputStream in = p.getInputStream()) {
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) bos.write(b, 0, n);
        }
        int code = p.waitFor();
        return new String[]{String.valueOf(code), new String(bos.toByteArray(), StandardCharsets.UTF_8)};
    }

    private static int count(String s, String needle) {
        int c = 0;
        int i = 0;
        while ((i = s.indexOf(needle, i)) >= 0) {
            c++;
            i += needle.length();
        }
        return c;
    }

    private static void eq(Object expected, Object actual) {
        checks++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
        }
    }

    private static void yes(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }
}
