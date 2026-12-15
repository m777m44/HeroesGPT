package com.heroes.gpt;

import java.util.List;

/** Pure-JVM regression tests for v56.0.0 SandboxAutoFix helpers. */
public class HeroesV56LogicTest {
    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        // BOM + CRLF normalization
        String norm = SandboxAutoFix.normalizeScript("\uFEFF#!/bin/sh\r\necho ok\r\n");
        check(norm.equals("#!/bin/sh\necho ok\n"), "BOM/CRLF strip failed: " + norm);

        // exit=126 / Permission denied detection
        check(SandboxAutoFix.isPermissionOrExecError(126, ""), "126 must be exec error");
        check(SandboxAutoFix.isPermissionOrExecError(1, "sh: ./run.sh: Permission denied"), "Permission denied must match");
        check(SandboxAutoFix.isPermissionOrExecError(1, "/bin/sh^M: bad interpreter"), "bad interpreter must match");
        check(!SandboxAutoFix.isPermissionOrExecError(0, "ok"), "exit 0 must not match");

        // exit=127 & apk package mapping
        check(SandboxAutoFix.isCommandNotFound(127, ""), "127 must be not found");
        List<String> pkgs = SandboxAutoFix.missingApkPackages("sh: python3: not found\nbash: jq: command not found\ncurl: not found");
        check(pkgs.contains("python3"), "expected python3 in " + pkgs);
        check(pkgs.contains("jq"), "expected jq in " + pkgs);
        check(pkgs.contains("curl"), "expected curl in " + pkgs);

        // chmod prepass & healed script
        String pre = SandboxAutoFix.buildChmodPrepass("/workspace");
        check(pre.contains("chmod +x"), "chmod prepass missing chmod +x");
        check(pre.contains("*.py") && pre.contains("*.sh"), "chmod prepass must cover .sh and .py");

        String healed = SandboxAutoFix.buildHealedScript("echo hi\r\n", 127, "python3: not found", "/workspace");
        check(!healed.contains("\r"), "healed script must not contain CR");
        check(healed.contains("apk add --no-cache python3"), "healed script must install python3");
        check(healed.contains("chmod +x"), "healed script must run chmod +x");

        // Explicit interpreter fallback
        check("python3".equals(SandboxAutoFix.explicitInterpreterFor("a.py", "")), "py -> python3");
        check("bash".equals(SandboxAutoFix.explicitInterpreterFor("a.sh", "#!/bin/bash\necho 1")), "bash shebang -> bash");
        check("sh".equals(SandboxAutoFix.explicitInterpreterFor("a.sh", "echo 1")), "default -> sh");

        // Cloud fallback heuristics + secret guard
        check(SandboxAutoFix.shouldFallbackToCloud(126, null, "noexec"), "noexec -> fallback");
        check(SandboxAutoFix.shouldFallbackToCloud(0, "PRoot missing", ""), "setupError -> fallback");
        check(!SandboxAutoFix.shouldFallbackToCloud(1, null, "syntax error"), "normal exit 1 must not fallback");
        check(SandboxAutoFix.containsPotentialSecret("export OPENAI_API_KEY=sk-1234567890abcdef12345"), "secret must be detected");
        check(!SandboxAutoFix.containsPotentialSecret("echo hello world"), "plain script has no secret");

        // Wandbox language mapping
        check("py".equals(SandboxAutoFix.wandboxLangForExt("script.py")), "py mapping");
        check("bash".equals(SandboxAutoFix.wandboxLangForExt("run.bash")), "bash mapping");
        check("js".equals(SandboxAutoFix.wandboxLangForExt("app.mjs")), "mjs mapping");

        // Rebrand helper preserves legal attribution lines
        check("Welcome to HEROES".equals(SandboxAutoFix.rebrandUserText("Welcome to Titan")), "Titan -> HEROES");
        check("HEROES".equals(SandboxAutoFix.rebrandUserText("تايتان")), "Arabic -> HEROES");
        String license = "Licensed under DarkPs/FanuonAI (Ps-NC-1.0)";
        check(license.equals(SandboxAutoFix.rebrandUserText(license)), "License attribution must stay intact");

        System.out.println("HeroesV56LogicTest: all checks passed");
    }
}
