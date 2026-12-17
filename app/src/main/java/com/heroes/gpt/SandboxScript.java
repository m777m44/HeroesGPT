package com.heroes.gpt;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure (Android-free) text generators for the HEROES Linux sandbox:
 * the boot wrapper that runs before every user script, the apt-get to apk
 * compatibility shim, the sudo shim and the fake /proc files that Android
 * refuses to expose to app processes.
 *
 * Kept free of android.* imports so that the JVM test-suite can check the
 * generated shell with a real `sh -n`.
 */
public final class SandboxScript {

    /**
     * Tools that must exist before any user script starts. v63 adds python3 and curl to the
     * eager set (the pack's first-run toolchain) — wget/tar/unzip/py3-pip ride along in the
     * install command below, while the heavy build-base/go pair is installed on demand by
     * {@code heroes_ensure_build} so a first boot stays fast.
     */
    public static final List<String> REQUIRED_TOOLS =
            Collections.unmodifiableList(Arrays.asList("bash", "git", "node", "npm", "python3", "curl"));

    /** The exact command the app runs when a required tool is missing. */
    public static final String INSTALL_COMMAND =
            "export DEBIAN_FRONTEND=noninteractive; apt-get update -qq && apt-get install -y"
            + " bash git nodejs npm python3 py3-pip curl wget tar unzip";

    /** Marker printed by {@link #VERIFY_COMMAND} when the guest shell really works. */
    public static final String VERIFY_MARKER = "heroes-proot-ok";

    /**
     * Self-check run inside the guest before any user script. It exercises file and
     * stderr redirection, a pipe and a forked child, and prints the marker only when all
     * of them work (the marker is assembled so that an error message cannot contain it).
     */
    public static final String VERIFY_COMMAND =
            "mkdir -p /tmp 2>/dev/null; "
            + "echo probe > /tmp/.heroes-probe && "
            + "cat /tmp/.heroes-probe 2>/dev/null | grep -q probe && "
            + "rm -f /tmp/.heroes-probe && "
            + "echo heroes-proot-\"\"ok";

    public static final String GUEST_PATH =
            "/root/.npm-global/bin:/root/.bun/bin:/root/go/bin:/root/.local/bin"
            + ":/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin";

    /** Debian/Ubuntu package name -> Alpine package name ("" = nothing to install). */
    private static final Map<String, String> APT_TO_APK = new LinkedHashMap<>();

    static {
        m("build-essential", "build-base");
        m("g++", "g++");
        m("python3-pip", "py3-pip");
        m("python3-venv", "python3");
        m("python3-full", "python3");
        m("python-is-python3", "python3");
        m("python3-setuptools", "py3-setuptools");
        m("python3-wheel", "py3-wheel");
        m("default-jdk", "openjdk17");
        m("default-jdk-headless", "openjdk17");
        m("openjdk-17-jdk", "openjdk17");
        m("openjdk-17-jdk-headless", "openjdk17");
        m("openjdk-21-jdk", "openjdk21");
        m("default-jre", "openjdk17-jre-headless");
        m("default-jre-headless", "openjdk17-jre-headless");
        m("openjdk-17-jre", "openjdk17-jre-headless");
        m("golang", "go");
        m("golang-go", "go");
        m("rustc", "rust");
        m("ruby-full", "ruby");
        m("php-cli", "php");
        m("lua5.4", "lua5.4");
        m("libssl-dev", "openssl-dev");
        m("zlib1g-dev", "zlib-dev");
        m("libffi-dev", "libffi-dev");
        m("libsqlite3-dev", "sqlite-dev");
        m("sqlite3", "sqlite");
        m("pkg-config", "pkgconf");
        m("xz-utils", "xz");
        m("dnsutils", "bind-tools");
        m("iputils-ping", "iputils");
        m("netcat", "netcat-openbsd");
        m("netcat-openbsd", "netcat-openbsd");
        m("openssh-client", "openssh-client-default");
        m("ssh", "openssh-client-default");
        m("vim-tiny", "vim");
        m("ninja-build", "ninja");
        m("libstdc++6", "libstdc++");
        m("libc6-dev", "musl-dev");
        m("linux-libc-dev", "linux-headers");
        // Debian-only helper packages with no Alpine counterpart: nothing to do.
        m("apt-utils", "");
        m("apt-transport-https", "");
        m("software-properties-common", "");
        m("lsb-release", "");
        m("locales", "");
        m("dialog", "");
        m("gnupg2", "gnupg");
    }

    private SandboxScript() {}

    private static void m(String deb, String apk) {
        APT_TO_APK.put(deb, apk);
    }

    /** Maps one Debian package name to its Alpine name; unknown names pass through unchanged. */
    public static String mapPackage(String deb) {
        if (deb == null) return "";
        String p = deb.trim();
        int eq = p.indexOf('=');
        if (eq > 0) p = p.substring(0, eq);
        int colon = p.indexOf(':');
        if (colon > 0) p = p.substring(0, colon);
        if (p.isEmpty()) return "";
        String mapped = APT_TO_APK.get(p.toLowerCase(Locale.US));
        return mapped != null ? mapped : p;
    }

    /** Single-quotes a string for POSIX sh. */
    public static String shQuote(String s) {
        if (s == null) return "''";
        return "'" + s.replace("'", "'\\''") + "'";
    }

    /**
     * Wrapper executed as {@code /bin/sh boot.sh} inside the guest. It prepares the
     * environment, makes sure bash/git/node/npm exist (installing them once), then
     * hands over to the user script inside {@code /workspace}.
     *
     * @param guestScriptPath path of the user script as seen from inside the guest
     * @param ensureTools     when false the tool check is skipped (used by the fast self-test)
     */
    public static String bootScript(String guestScriptPath, boolean ensureTools) {
        StringBuilder sb = new StringBuilder(1400);
        sb.append("#!/bin/sh\n");
        sb.append("# HEROES Linux sandbox boot wrapper (generated)\n");
        sb.append("export HOME=/root\n");
        sb.append("export USER=root LOGNAME=root\n");
        sb.append("export PATH=").append(GUEST_PATH).append("\n");
        sb.append("mkdir -p /root/.npm-global/bin /root/.bun/bin /root/go/bin 2>/dev/null\n");
        // Persist PATH for both interactive and non-interactive shells.
        sb.append("for heroes_profile in /root/.bashrc /root/.profile; do\n");
        sb.append("  grep -qs heroes-guest-path \"$heroes_profile\" 2>/dev/null || ")
          .append("printf '%s\\n' 'export PATH=").append(GUEST_PATH)
          .append(" # heroes-guest-path' >> \"$heroes_profile\" 2>/dev/null\n");
        sb.append("done\n");
        sb.append("export npm_config_prefix=/root/.npm-global\n");
        sb.append("export LANG=C.UTF-8 TERM=dumb CI=1\n");
        sb.append("export DEBIAN_FRONTEND=noninteractive\n");
        sb.append("export TMPDIR=/tmp\n");
        sb.append("export npm_config_update_notifier=false npm_config_fund=false npm_config_audit=false\n");
        sb.append("export npm_config_cache=/root/.npm npm_config_progress=false\n");
        sb.append("export GIT_TERMINAL_PROMPT=0\n");
        sb.append("mkdir -p /root /tmp /workspace 2>/dev/null\n");
        // v63 (pack 3.1): PRoot sometimes leaves broken busybox applet links (cat -> busybox);
        // rebuild them once per boot as root so no call dies with exit=126/127 on a symlink.
        sb.append("if [ \"$(id -u 2>/dev/null)\" = \"0\" ] && command -v busybox >/dev/null 2>&1; then\n");
        sb.append("  busybox --install -s 2>/dev/null || true\n");
        sb.append("fi\n");
        if (ensureTools) {
            sb.append("heroes_missing=\"\"\n");
            sb.append("for heroes_t in");
            for (String t : REQUIRED_TOOLS) sb.append(' ').append(t);
            sb.append("; do\n");
            sb.append("  command -v \"$heroes_t\" >/dev/null 2>&1 || heroes_missing=\"$heroes_missing $heroes_t\"\n");
            sb.append("done\n");
            sb.append("if [ -n \"$heroes_missing\" ]; then\n");
            sb.append("  echo \"[heroes] missing tools:$heroes_missing\"\n");
            sb.append("  echo \"[heroes] $ ").append(INSTALL_COMMAND.replace("\"", "\\\"")).append("\"\n");
            sb.append("  ( ").append(INSTALL_COMMAND).append(" )\n");
            sb.append("  heroes_rc=$?\n");
            sb.append("  if [ \"$heroes_rc\" -ne 0 ]; then\n");
            sb.append("    echo \"[heroes] tool installation failed (exit=$heroes_rc)\" >&2\n");
            sb.append("  else\n");
            sb.append("    echo \"[heroes] tools ready: bash $(bash --version 2>/dev/null | head -n1 | cut -d' ' -f4)")
                    .append(" · $(git --version 2>/dev/null) · node $(node --version 2>/dev/null)")
                    .append(" · npm $(npm --version 2>/dev/null)\"\n");
            sb.append("  fi\n");
            sb.append("fi\n");
            sb.append("git config --global --get safe.directory >/dev/null 2>&1 || ")
                    .append("git config --global --add safe.directory '*' >/dev/null 2>&1\n");
        }
        // v54.1: self-healing CLI agents — if the script calls opencode/claude/codex/… and
        // the binary is missing, install it on the spot instead of dying with exit=127.
        sb.append("heroes_ensure_agents() {\n");
        sb.append("  heroes_refs=$(tr '[:space:]' '\\n' < \"$1\" 2>/dev/null | grep -E '^(opencode|claude|codex|antigravity|agy|grok|copilot|pi)$' | sort -u | tr '\\n' ' ')\n");
        sb.append("  [ -n \"$heroes_refs\" ] || return 0\n");
        sb.append("  heroes_amiss=\"\"\n");
        sb.append("  for heroes_a in $heroes_refs; do\n");
        sb.append("    command -v \"$heroes_a\" >/dev/null 2>&1 || heroes_amiss=\"$heroes_amiss $heroes_a\"\n");
        sb.append("  done\n");
        sb.append("  [ -n \"$heroes_amiss\" ] || return 0\n");
        sb.append("  echo \"[heroes] CLI agents missing:$heroes_amiss — auto-installing (1-3 min)…\"\n");
        sb.append("  if [ -x /usr/local/bin/heroes-agents-install ]; then\n");
        sb.append("    /usr/local/bin/heroes-agents-install $heroes_amiss 2>&1 | tail -n 6\n");
        sb.append("  else\n");
        sb.append("    echo \"[heroes] installer missing — install agents from Settings > Linux agents\"\n");
        sb.append("  fi\n");
        sb.append("}\n");
        sb.append("heroes_ensure_agents ").append(shQuote(guestScriptPath)).append("\n");
        // v63 (pack 3.1): heavy toolchain (build-base, go) is installed on demand only when
        // the script actually invokes a compiler or the Go toolchain — a first boot stays fast.
        sb.append("heroes_ensure_build() {\n");
        sb.append("  if grep -qE '(^|[^A-Za-z0-9_])(gcc|g[+][+]|make|cmake|clang)([^A-Za-z0-9_]|$)' \"$1\" 2>/dev/null; then\n");
        sb.append("    if ! command -v gcc >/dev/null 2>&1 || ! command -v make >/dev/null 2>&1; then\n");
        sb.append("      echo \"[heroes] build tools missing — installing build-base…\"\n");
        sb.append("      command -v apk >/dev/null 2>&1 && apk add --no-progress build-base >/dev/null 2>&1 || true\n");
        sb.append("    fi\n");
        sb.append("  fi\n");
        sb.append("  if grep -qE '(^|[^A-Za-z0-9_])go[[:space:]]+(run|build|mod|get)([[:space:]]|$)' \"$1\" 2>/dev/null; then\n");
        sb.append("    if ! command -v go >/dev/null 2>&1; then\n");
        sb.append("      echo \"[heroes] Go toolchain missing — installing go…\"\n");
        sb.append("      command -v apk >/dev/null 2>&1 && apk add --no-progress go >/dev/null 2>&1 || true\n");
        sb.append("    fi\n");
        sb.append("  fi\n");
        sb.append("}\n");
        sb.append("heroes_ensure_build ").append(shQuote(guestScriptPath)).append("\n");
        // v56: guarantee executable bit on workspace scripts (.sh/.bash/.py) and the target script before running.
        sb.append("find /workspace -maxdepth 3 -path /workspace/.heroes -prune -o -type f \\( -name '*.sh' -o -name '*.bash' -o -name '*.py' \\) -exec chmod +x {} + 2>/dev/null || true\n");
        sb.append("chmod +x ").append(shQuote(guestScriptPath)).append(" 2>/dev/null || true\n");
        sb.append("cd /workspace || exit 97\n");
        sb.append("if command -v bash >/dev/null 2>&1; then\n");
        sb.append("  exec bash ").append(shQuote(guestScriptPath)).append("\n");
        sb.append("fi\n");
        sb.append("exec sh ").append(shQuote(guestScriptPath)).append("\n");
        return sb.toString();
    }

    /**
     * {@code apt-get} / {@code apt} replacement installed at /usr/local/bin inside the
     * Alpine guest. It translates the common apt verbs to apk and renames packages,
     * so scripts written for Debian/Ubuntu keep working.
     */
    public static String aptShim() {
        StringBuilder sb = new StringBuilder(2600);
        sb.append("#!/bin/sh\n");
        sb.append("# HEROES apt -> apk compatibility shim (generated). Guest distro: Alpine Linux.\n");
        sb.append("heroes_cmd=\"\"\n");
        sb.append("heroes_pkgs=\"\"\n");
        sb.append("heroes_skip=0\n");
        sb.append("for heroes_a in \"$@\"; do\n");
        sb.append("  if [ \"$heroes_skip\" -eq 1 ]; then heroes_skip=0; continue; fi\n");
        sb.append("  case \"$heroes_a\" in\n");
        sb.append("    -o|-c|-t|--option|--config-file|--target-release) heroes_skip=1 ;;\n");
        sb.append("    -*) ;;\n");
        sb.append("    *)\n");
        sb.append("      if [ -z \"$heroes_cmd\" ]; then heroes_cmd=\"$heroes_a\"\n");
        sb.append("      else heroes_pkgs=\"$heroes_pkgs $heroes_a\"; fi ;;\n");
        sb.append("  esac\n");
        sb.append("done\n");
        sb.append("heroes_map() {\n");
        sb.append("  heroes_p=\"${1%%=*}\"\n");
        sb.append("  heroes_p=\"${heroes_p%%:*}\"\n");
        sb.append("  case \"$heroes_p\" in\n");
        for (Map.Entry<String, String> e : APT_TO_APK.entrySet()) {
            sb.append("    ").append(e.getKey().replace("+", "\\+")).append(") echo ")
                    .append(shQuote(e.getValue())).append(" ;;\n");
        }
        sb.append("    *) echo \"$heroes_p\" ;;\n");
        sb.append("  esac\n");
        sb.append("}\n");
        sb.append("case \"$heroes_cmd\" in\n");
        sb.append("  update)\n");
        sb.append("    exec apk update --no-progress -q ;;\n");
        sb.append("  upgrade|dist-upgrade|full-upgrade)\n");
        sb.append("    exec apk upgrade --no-progress ;;\n");
        sb.append("  install)\n");
        sb.append("    heroes_list=\"\"\n");
        sb.append("    for heroes_x in $heroes_pkgs; do\n");
        sb.append("      heroes_y=\"$(heroes_map \"$heroes_x\")\"\n");
        sb.append("      [ -n \"$heroes_y\" ] && heroes_list=\"$heroes_list $heroes_y\"\n");
        sb.append("    done\n");
        sb.append("    [ -z \"$heroes_list\" ] && exit 0\n");
        sb.append("    # shellcheck disable=SC2086\n");
        sb.append("    if apk add --no-progress $heroes_list; then exit 0; fi\n");
        sb.append("    heroes_ok=0\n");
        sb.append("    heroes_bad=\"\"\n");
        sb.append("    for heroes_y in $heroes_list; do\n");
        sb.append("      if apk add --no-progress \"$heroes_y\" >/dev/null 2>&1; then heroes_ok=1\n");
        sb.append("      else heroes_bad=\"$heroes_bad $heroes_y\"; fi\n");
        sb.append("    done\n");
        sb.append("    if [ -n \"$heroes_bad\" ]; then\n");
        sb.append("      echo \"E: not available in Alpine repositories:$heroes_bad\" >&2\n");
        sb.append("      exit 100\n");
        sb.append("    fi\n");
        sb.append("    [ \"$heroes_ok\" -eq 1 ] && exit 0\n");
        sb.append("    exit 100 ;;\n");
        sb.append("  remove|purge)\n");
        sb.append("    [ -z \"$heroes_pkgs\" ] && exit 0\n");
        sb.append("    # shellcheck disable=SC2086\n");
        sb.append("    exec apk del --no-progress $heroes_pkgs ;;\n");
        sb.append("  autoremove|clean|autoclean|\"\")\n");
        sb.append("    exit 0 ;;\n");
        sb.append("  *)\n");
        sb.append("    echo \"W: apt verb '$heroes_cmd' is not supported in the HEROES sandbox (Alpine/apk)\" >&2\n");
        sb.append("    exit 0 ;;\n");
        sb.append("esac\n");
        return sb.toString();
    }

    /** {@code sudo} replacement: the guest already runs as (fake) root. */
    public static String sudoShim() {
        return "#!/bin/sh\n"
                + "# HEROES sudo shim (generated): the sandbox user is already root.\n"
                + "while [ $# -gt 0 ]; do\n"
                + "  case \"$1\" in\n"
                + "    -u|-g|-C|-h|-p|-U|-r|-t) shift; [ $# -gt 0 ] && shift ;;\n"
                + "    --) shift; break ;;\n"
                + "    -*) shift ;;\n"
                + "    *=*) export \"$1\"; shift ;;\n"
                + "    *) break ;;\n"
                + "  esac\n"
                + "done\n"
                + "[ $# -eq 0 ] && exit 0\n"
                + "exec \"$@\"\n";
    }

    /** Synthetic /proc/stat: Android denies the real one to apps and Node/libuv needs it. */
    public static String fakeProcStat(int cpus) {
        int n = Math.max(1, Math.min(64, cpus));
        StringBuilder sb = new StringBuilder();
        sb.append("cpu  ").append(1957L * n).append(" 0 ").append(2877L * n).append(' ')
                .append(93280L * n).append(" 262 342 254 87 0 0\n");
        for (int i = 0; i < n; i++) {
            sb.append("cpu").append(i).append(" 1957 0 2877 93280 262 342 254 87 0 0\n");
        }
        sb.append("intr 127541 38 290 0 0 0 0 4 0 1 0 0 25329 258 0 5777 277 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0\n");
        sb.append("ctxt 140223\n");
        sb.append("btime 1680020856\n");
        sb.append("processes 772\n");
        sb.append("procs_running 2\n");
        sb.append("procs_blocked 0\n");
        sb.append("softirq 75663 0 5903 6 25375 10774 0 243 11685 0 21677\n");
        return sb.toString();
    }

    public static String fakeProcLoadavg() {
        return "0.12 0.07 0.02 2/165 765\n";
    }

    public static String fakeProcUptime() {
        return "124.08 932.80\n";
    }

    public static String fakeProcVersion() {
        return "Linux version 6.2.1-heroes (heroes@sandbox) (gcc (GCC) 12.2.1, GNU ld 2.40) "
                + "#1 SMP PREEMPT_DYNAMIC Wed, 01 Mar 2023 00:00:00 +0000\n";
    }

    public static String fakeProcVmstat() {
        return "nr_free_pages 1743136\nnr_zone_inactive_anon 179281\nnr_zone_active_anon 7183\n"
                + "nr_zone_inactive_file 22858\nnr_zone_active_file 51328\nnr_zone_unevictable 642\n"
                + "pgpgin 198292\npgpgout 157937\npswpin 0\npswpout 0\npgfault 1000000\npgmajfault 1000\n";
    }

    /** resolv.conf body: device DNS servers first, public resolvers as a fallback. */
    public static String resolvConf(List<String> deviceDns) {
        List<String> all = new ArrayList<>();
        if (deviceDns != null) {
            for (String d : deviceDns) {
                if (d == null) continue;
                String s = d.trim();
                int pct = s.indexOf('%');
                if (pct > 0) s = s.substring(0, pct);
                if (s.startsWith("/")) s = s.substring(1);
                if (s.isEmpty() || all.contains(s)) continue;
                // Link-local IPv6 resolvers need a scope id that the guest cannot use.
                if (s.toLowerCase(Locale.US).startsWith("fe80:")) continue;
                all.add(s);
            }
        }
        for (String pub : new String[]{"8.8.8.8", "1.1.1.1"}) {
            if (!all.contains(pub)) all.add(pub);
        }
        StringBuilder sb = new StringBuilder();
        // musl honours at most three nameserver lines.
        for (int i = 0; i < all.size() && i < 3; i++) {
            sb.append("nameserver ").append(all.get(i)).append('\n');
        }
        sb.append("options timeout:3 attempts:2\n");
        return sb.toString();
    }

    /** Resolve a generated project file without following a symlink out of the workspace. */
    public static java.io.File workspaceFile(java.io.File workspace, String name) throws java.io.IOException {
        String relative = safeRelativePath(name);
        if (relative == null || relative.equals(".heroes") || relative.startsWith(".heroes/"))
            throw new java.io.IOException("Invalid or reserved workspace path");
        java.io.File root = workspace.getCanonicalFile();
        java.io.File dest = new java.io.File(root, relative).getCanonicalFile();
        if (!dest.getPath().startsWith(root.getPath() + java.io.File.separator))
            throw new java.io.IOException("Workspace path escapes through a link");
        java.io.File reserved = new java.io.File(root, ".heroes");
        if (dest.equals(reserved) || dest.getPath().startsWith(reserved.getPath() + java.io.File.separator))
            throw new java.io.IOException("Workspace path points into reserved control directory");
        return dest;
    }

    /**
     * Sanitises a project-relative path coming from a generated file name so it can
     * never escape the sandbox workspace. Returns null when nothing usable is left.
     */
    public static String safeRelativePath(String name) {
        if (name == null) return null;
        String p = name.replace('\\', '/').trim();
        while (p.startsWith("/")) p = p.substring(1);
        if (p.length() > 1 && p.charAt(1) == ':') p = p.substring(2);
        List<String> parts = new ArrayList<>();
        for (String seg : p.split("/")) {
            String s = seg.trim();
            if (s.isEmpty() || ".".equals(s)) continue;
            if ("..".equals(s)) return null;
            if (s.indexOf('\0') >= 0) return null;
            parts.add(s);
        }
        if (parts.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append('/');
            sb.append(parts.get(i));
        }
        return sb.toString();
    }
}
