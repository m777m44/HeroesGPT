package com.heroes.gpt;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.os.Build;
import android.system.Os;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

/**
 * HEROES Linux sandbox: a real userland for shell scripts on Android.
 *
 * <p>Android ships no {@code bash}, {@code git}, {@code node} or {@code npm}, which is why
 * generated {@code .sh} files used to die with {@code exit=127}. This class provides them:</p>
 * <ol>
 *   <li>PRoot (bundled per-ABI in {@code jniLibs} as {@code libproot.so}, so it is executable
 *       from the read-only native library directory even with targetSdk 34);</li>
 *   <li>an official Alpine Linux mini root filesystem, downloaded once, SHA-256 pinned and
 *       extracted into the app's private files directory;</li>
 *   <li>a boot wrapper ({@link SandboxScript#bootScript}) that installs bash/git/nodejs/npm
 *       through an {@code apt-get} compatibility shim before the user script runs.</li>
 * </ol>
 *
 * <p>All methods are blocking and must be called off the UI thread.</p>
 */
public final class LinuxSandbox {

    public static final String ENGINE = "HEROES Linux Sandbox (PRoot · Alpine)";

    /** Receives merged stdout/stderr one line at a time (called on a worker thread). */
    public interface Output {
        void onLine(String line);
    }

    /** Cooperative cancellation handle for a running script. */
    public static final class Cancel {
        private volatile boolean cancelled;
        private volatile Process proc;

        public void cancel() {
            cancelled = true;
            Process p = proc;
            if (p != null) {
                try { p.destroyForcibly(); } catch (Throwable ignored) { }
            }
        }

        public boolean isCancelled() {
            return cancelled;
        }
    }

    public static final class Exec {
        public int exitCode = -1;
        public String output = "";
        public boolean timedOut;
        public boolean cancelled;
        /** Non-null when the environment itself could not be prepared (script never ran). */
        public String setupError;
        public long elapsedMs;
    }

    private static final String ALPINE_BRANCH = "v3.21";
    private static final String ALPINE_VERSION = "3.21.3";
    private static final String ROOTFS_MARKER = ".heroes_rootfs";
    private static final String ROOTFS_STAMP = "alpine-" + ALPINE_VERSION + "-r1";
    private static final String PREFS = "heroes_linux_sandbox";
    private static final int OUTPUT_CAP = 256 * 1024;
    /** Output volume after which a script is treated as a runaway loop and stopped. */
    private static final long RUNAWAY_OUTPUT_BYTES = 48L * 1024 * 1024;

    private static final String[] MIRRORS = {
            "https://dl-cdn.alpinelinux.org/alpine",
            "https://mirrors.edge.kernel.org/alpine",
            "https://ftp.halifax.rwth-aachen.de/alpine"
    };

    /** Official SHA-256 of alpine-minirootfs-3.21.3-&lt;arch&gt;.tar.gz. */
    private static final Map<String, String> ROOTFS_SHA256 = new HashMap<>();

    static {
        ROOTFS_SHA256.put("x86_64", "1a694899e406ce55d32334c47ac0b2efb6c06d7e878102d1840892ad44cd5239");
        ROOTFS_SHA256.put("aarch64", "ead8a4b37867bd19e7417dd078748e2312c0aea364403d96758d63ea8ff261ea");
        ROOTFS_SHA256.put("armv7", "28b2a97374cccd96646e32ab2ebcbd52fa507f1e456620e86a7b227bc2ab3bd3");
        ROOTFS_SHA256.put("x86", "0d024342adba7b8d5edb62810b92cbebfd58e1655f0f246166846b7db73ead49");
    }

    private static final Object ENV_LOCK = new Object();
    private static volatile boolean verifiedThisProcess;

    private LinuxSandbox() {}

    // ------------------------------------------------------------------ paths

    public static File baseDir(Context c) {
        File d = new File(new File(c.getFilesDir(), "linux"), "sandbox");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File rootfsDir(Context c) {
        return new File(baseDir(c), "rootfs");
    }

    public static File workspaceDir(Context c) {
        File d = new File(baseDir(c), "workspace");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File tmpDir(Context c) {
        File d = new File(baseDir(c), "tmp");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File prootBinary(Context c) {
        return new File(c.getApplicationInfo().nativeLibraryDir, "libproot.so");
    }

    private static File prootLoader(Context c) {
        return new File(c.getApplicationInfo().nativeLibraryDir, "libproot-loader.so");
    }

    /** Alpine architecture name for the ABI the app process actually runs as. */
    public static String guestArch() {
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
                ? Build.SUPPORTED_ABIS[0] : "arm64-v8a";
        if (abi.contains("x86_64")) return "x86_64";
        if (abi.contains("x86")) return "x86";
        if (abi.contains("arm64")) return "aarch64";
        if (abi.contains("armeabi")) return "armv7";
        return "aarch64";
    }

    /** True when the bundled PRoot binary for this device was installed with the APK. */
    public static boolean isSupported(Context c) {
        if (c == null) return false;
        try {
            File p = prootBinary(c);
            File l = prootLoader(c);
            return p.isFile() && p.length() > 50_000 && l.isFile();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isRootfsInstalled(Context c) {
        try {
            File marker = new File(rootfsDir(c), ROOTFS_MARKER);
            if (!marker.isFile()) return false;
            return ROOTFS_STAMP.equals(readSmall(marker).trim());
        } catch (Throwable t) {
            return false;
        }
    }

    /** Short human status line for settings / diagnostics screens. */
    public static String statusLine(Context c) {
        if (!isSupported(c)) return "PRoot: ✗ not bundled for " + guestArch();
        if (!isRootfsInstalled(c)) return "PRoot: ✓ · Alpine " + ALPINE_VERSION + ": ○ downloads on first run";
        boolean tools = new File(rootfsDir(c), "usr/bin/node").exists()
                && new File(rootfsDir(c), "usr/bin/git").exists();
        return "PRoot: ✓ · Alpine " + ALPINE_VERSION + ": ✓ · bash/git/node/npm: " + (tools ? "✓" : "○ install on first script");
    }

    // ------------------------------------------------------------ environment

    /**
     * Makes sure PRoot and the root filesystem are usable.
     *
     * @return null on success, otherwise a human readable reason
     */
    public static String ensureEnvironment(Context ctx, Output out) {
        final Context c = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        synchronized (ENV_LOCK) {
            if (!isSupported(c)) {
                return "PRoot غير متوفر لمعمارية هذا الجهاز (" + guestArch() + "): "
                        + prootBinary(c).getAbsolutePath();
            }
            try {
                if (!isRootfsInstalled(c)) {
                    String err = installRootfs(c, out);
                    if (err != null) return err;
                }
                refreshGuestFiles(c);
                if (!verifiedThisProcess) {
                    String err = verify(c, out);
                    if (err != null) return err;
                    verifiedThisProcess = true;
                }
                return null;
            } catch (Throwable t) {
                return "تعذّر تجهيز بيئة لينكس: " + t.getClass().getSimpleName()
                        + (t.getMessage() == null ? "" : " — " + t.getMessage());
            }
        }
    }

    private static String installRootfs(Context c, Output out) throws Exception {
        String arch = guestArch();
        String expected = ROOTFS_SHA256.get(arch);
        if (expected == null) return "لا توجد نسخة Alpine لهذه المعمارية: " + arch;

        File base = baseDir(c);
        File tar = new File(base, "alpine-minirootfs-" + ALPINE_VERSION + "-" + arch + ".tar.gz");

        // Reuse the archive the Buddy "Linux" screen may already have downloaded.
        if (!tar.isFile() || !expected.equalsIgnoreCase(sha256(tar))) {
            File buddy = new File(new File(c.getFilesDir(), "linux"), "alpine-minirootfs.tar.gz");
            if (buddy.isFile() && buddy.length() > 1_000_000 && expected.equalsIgnoreCase(sha256(buddy))) {
                copyFile(buddy, tar);
            }
        }

        if (!tar.isFile() || !expected.equalsIgnoreCase(sha256(tar))) {
            emit(out, "[heroes] تنزيل Alpine Linux " + ALPINE_VERSION + " (" + arch + ") — مرة واحدة فقط…");
            String lastErr = null;
            boolean ok = false;
            for (String mirror : MIRRORS) {
                String url = mirror + "/" + ALPINE_BRANCH + "/releases/" + arch
                        + "/alpine-minirootfs-" + ALPINE_VERSION + "-" + arch + ".tar.gz";
                try {
                    download(url, tar, out);
                    String got = sha256(tar);
                    if (expected.equalsIgnoreCase(got)) {
                        ok = true;
                        break;
                    }
                    lastErr = "SHA-256 mismatch from " + mirror;
                    tar.delete();
                } catch (Exception e) {
                    lastErr = mirror + ": " + e.getClass().getSimpleName()
                            + (e.getMessage() == null ? "" : " " + e.getMessage());
                    emit(out, "[heroes] فشل المصدر " + mirror + " — تجربة المصدر التالي…");
                }
            }
            if (!ok) {
                return "تعذّر تنزيل نظام Alpine (تحقق من الإنترنت). آخر خطأ: " + lastErr;
            }
        }

        emit(out, "[heroes] فك ضغط النظام…");
        File staging = new File(base, "rootfs.staging");
        deleteTree(staging);
        if (!staging.mkdirs()) return "تعذّر إنشاء مجلد النظام: " + staging;
        int entries = extractTarGz(tar, staging);
        if (!new File(staging, "bin/busybox").exists()) {
            deleteTree(staging);
            return "أرشيف Alpine غير صالح (busybox مفقود بعد فك " + entries + " عنصر).";
        }
        File rootfs = rootfsDir(c);
        deleteTree(rootfs);
        if (!staging.renameTo(rootfs)) {
            deleteTree(staging);
            return "تعذّر تفعيل نظام الملفات الجديد.";
        }
        writeText(new File(rootfs, ROOTFS_MARKER), ROOTFS_STAMP + "\n");
        tar.delete();
        emit(out, "[heroes] Alpine Linux جاهز (" + entries + " عنصر).");
        return null;
    }

    /** Rewrites the small generated files inside the guest (cheap, done before every run). */
    private static void refreshGuestFiles(Context c) throws Exception {
        File rootfs = rootfsDir(c);
        new File(rootfs, "root").mkdirs();
        new File(rootfs, "tmp").mkdirs();
        new File(rootfs, "workspace").mkdirs();
        File etc = new File(rootfs, "etc");
        etc.mkdirs();

        File resolv = new File(etc, "resolv.conf");
        // The stock rootfs may ship resolv.conf as a dangling symlink.
        try { resolv.delete(); } catch (Throwable ignored) { }
        writeText(resolv, SandboxScript.resolvConf(deviceDnsServers(c)));

        File hosts = new File(etc, "hosts");
        if (!hosts.isFile() || hosts.length() == 0) {
            writeText(hosts, "127.0.0.1 localhost\n::1 localhost ip6-localhost ip6-loopback\n");
        }

        File bin = new File(rootfs, "usr/local/bin");
        bin.mkdirs();
        writeExecutable(new File(bin, "apt-get"), SandboxScript.aptShim());
        writeExecutable(new File(bin, "apt"), SandboxScript.aptShim());
        writeExecutable(new File(bin, "sudo"), SandboxScript.sudoShim());
        // v54 (Buddy parity): the buddy-run helper tunnel + on-phone agent installer.
        try {
            String br = readAssetText(c, "linux/buddy-run");
            if (br != null && !br.isEmpty()) writeExecutable(new File(bin, "buddy-run"), br);
            String ai = readAssetText(c, "linux/heroes-agents-install");
            if (ai != null && !ai.isEmpty()) writeExecutable(new File(bin, "heroes-agents-install"), ai);
        } catch (Throwable ignored) { }

        File fake = new File(baseDir(c), "fakeproc");
        fake.mkdirs();
        writeText(new File(fake, "stat"), SandboxScript.fakeProcStat(Runtime.getRuntime().availableProcessors()));
        writeText(new File(fake, "loadavg"), SandboxScript.fakeProcLoadavg());
        writeText(new File(fake, "uptime"), SandboxScript.fakeProcUptime());
        writeText(new File(fake, "version"), SandboxScript.fakeProcVersion());
        writeText(new File(fake, "vmstat"), SandboxScript.fakeProcVmstat());

        new File(tmpDir(c), "shm").mkdirs();
    }

    /** Runs a trivial command through PRoot; falls back to PROOT_NO_SECCOMP when needed. */
    private static String verify(Context c, Output out) {
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean preferNoSeccomp = sp.getBoolean("no_seccomp", false);
        boolean[] order = preferNoSeccomp ? new boolean[]{true, false} : new boolean[]{false, true};
        String last = "";
        for (boolean noSeccomp : order) {
            // The probe must use redirections, a pipe and a child process: on some kernels
            // a plain echo works while dup2/pipe fail under the app seccomp filter.
            Exec e = rawExec(c, new String[]{"/bin/sh", "-c", SandboxScript.VERIFY_COMMAND},
                    null, 25_000L, null, null, noSeccomp);
            if (e.exitCode == 0 && e.output.contains("heroes-proot-ok")) {
                if (noSeccomp != preferNoSeccomp) {
                    sp.edit().putBoolean("no_seccomp", noSeccomp).apply();
                }
                return null;
            }
            last = "exit=" + e.exitCode + (e.output.isEmpty() ? "" : " · " + tail(e.output, 600));
        }
        emit(out, "[heroes] PRoot self-check failed: " + last);
        return "PRoot لا يعمل على هذا الجهاز (" + Build.MODEL + " · Android " + Build.VERSION.RELEASE
                + " · " + guestArch() + "): " + last;
    }

    // ------------------------------------------------------------------- exec

    /**
     * Runs a shell script inside the sandbox.
     *
     * @param script     script body (bash syntax allowed)
     * @param stdin      optional standard input, may be null
     * @param files      optional project files to materialise in /workspace
     *                   (relative path -> text content), may be null
     * @param timeoutMs  wall-clock limit for the script itself
     */
    public static Exec runScript(Context ctx, String script, String stdin, Map<String, String> files,
                                 long timeoutMs, Output out, Cancel cancel) {
        final Context c = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        long t0 = System.currentTimeMillis();
        Exec res = new Exec();
        String envErr = ensureEnvironment(c, out);
        if (envErr != null) {
            res.setupError = envErr;
            res.elapsedMs = System.currentTimeMillis() - t0;
            return res;
        }
        if (cancel != null && cancel.isCancelled()) {
            res.cancelled = true;
            res.elapsedMs = System.currentTimeMillis() - t0;
            return res;
        }
        File ws = workspaceDir(c);
        File ctl = new File(ws, ".heroes");
        String tag = Long.toString(System.nanoTime(), 36);
        File userScript = new File(ctl, "run_" + tag + ".sh");
        File boot = new File(ctl, "boot_" + tag + ".sh");
        boolean controlReady = false;
        try {
            // A prior user script can create links. Never follow a control-directory link
            // or allow generated project files to escape /workspace into app-private files.
            File root = ws.getCanonicalFile();
            if (!ctl.getCanonicalFile().equals(new File(root, ".heroes")))
                throw new java.io.IOException("Reserved control directory is a symbolic link");
            if (!ctl.isDirectory() && !ctl.mkdirs())
                throw new java.io.IOException("Cannot create sandbox control directory");
            controlReady = true;
            materialise(ws, files);
            String body = script == null ? "" : script.replace("\r\n", "\n").replace('\r', '\n');
            writeExecutable(userScript, body.endsWith("\n") ? body : body + "\n");
            writeExecutable(boot, SandboxScript.bootScript("/workspace/.heroes/" + userScript.getName(), true));

            boolean noSeccomp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean("no_seccomp", false);
            Exec run = rawExec(c, new String[]{"/bin/sh", "/workspace/.heroes/" + boot.getName()},
                    stdin, timeoutMs, out, cancel, noSeccomp);
            run.elapsedMs = System.currentTimeMillis() - t0;
            return run;
        } catch (Throwable t) {
            res.setupError = "تعذّر تشغيل السكربت داخل لينكس: " + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " — " + t.getMessage());
            res.elapsedMs = System.currentTimeMillis() - t0;
            return res;
        } finally {
            if (controlReady) {
                try { userScript.delete(); } catch (Throwable ignored) { }
                try { boot.delete(); } catch (Throwable ignored) { }
            }
        }
    }

    private static void materialise(File ws, Map<String, String> files) throws Exception {
        if (files == null || files.isEmpty()) return;
        for (Map.Entry<String, String> e : files.entrySet()) {
            String rel = SandboxScript.safeRelativePath(e.getKey());
            if (rel == null || rel.startsWith(".heroes")) continue;
            File dst = SandboxScript.workspaceFile(ws, rel);
            File parent = dst.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs())
                throw new java.io.IOException("Cannot create workspace directory: " + rel);
            // Check again after creating parents, before writing.
            dst = SandboxScript.workspaceFile(ws, rel);
            String content = e.getValue() == null ? "" : e.getValue();
            String low = rel.toLowerCase(Locale.US);
            if (low.endsWith(".sh") || low.endsWith(".bash") || low.endsWith(".py") || content.startsWith("#!")) {
                content = SandboxAutoFix.normalizeScript(content);
            }
            writeText(dst, content);
            if (low.endsWith(".sh") || low.endsWith(".bash") || low.endsWith(".py") || content.startsWith("#!")) {
                try { Os.chmod(dst.getAbsolutePath(), 0755); } catch (Throwable ignored) { }
            }
        }
    }

    private static Exec rawExec(Context c, String[] guestCommand, String stdin, long timeoutMs,
                                final Output out, Cancel cancel, boolean noSeccomp) {
        Exec res = new Exec();
        Process proc = null;
        try {
            File rootfs = rootfsDir(c);
            File fake = new File(baseDir(c), "fakeproc");
            List<String> cmd = new ArrayList<>();
            cmd.add(prootBinary(c).getAbsolutePath());
            cmd.add("--kill-on-exit");
            cmd.add("--link2symlink");
            cmd.add("-0");
            cmd.add("-r");
            cmd.add(rootfs.getAbsolutePath());
            for (String host : new String[]{"/dev", "/proc", "/sys"}) {
                if (new File(host).exists()) {
                    cmd.add("-b");
                    cmd.add(host);
                }
            }
            bindIf(cmd, new File(tmpDir(c), "shm"), "/dev/shm");
            bindIf(cmd, new File("/proc/self/fd"), "/dev/fd");
            bindIf(cmd, new File("/proc/self/fd/0"), "/dev/stdin");
            bindIf(cmd, new File("/proc/self/fd/1"), "/dev/stdout");
            bindIf(cmd, new File("/proc/self/fd/2"), "/dev/stderr");
            // Android hides these from app processes; Node/libuv and busybox expect them.
            for (String name : new String[]{"stat", "loadavg", "uptime", "version", "vmstat"}) {
                if (!hostReadable("/proc/" + name)) bindIf(cmd, new File(fake, name), "/proc/" + name);
            }
            cmd.add("-b");
            cmd.add(workspaceDir(c).getAbsolutePath() + ":/workspace");
            cmd.add("-w");
            cmd.add("/workspace");
            for (String g : guestCommand) cmd.add(g);

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            pb.directory(baseDir(c));
            Map<String, String> env = pb.environment();
            env.clear();
            env.put("PROOT_TMP_DIR", tmpDir(c).getAbsolutePath());
            env.put("PROOT_LOADER", prootLoader(c).getAbsolutePath());
            env.put("PROOT_IGNORE_MISSING_BINDINGS", "1");
            if (noSeccomp) env.put("PROOT_NO_SECCOMP", "1");
            env.put("HOME", "/root");
            env.put("PATH", SandboxScript.GUEST_PATH);
            env.put("TERM", "dumb");
            env.put("LANG", "C.UTF-8");
            env.put("TMPDIR", "/tmp");

            proc = pb.start();
            if (cancel != null) cancel.proc = proc;
            final Process fp = proc;

            final byte[] in = stdin == null ? null : stdin.getBytes(StandardCharsets.UTF_8);
            Thread feeder = new Thread(() -> {
                try (OutputStream os = fp.getOutputStream()) {
                    if (in != null && in.length > 0) os.write(in);
                } catch (Throwable ignored) { }
            }, "heroes-sandbox-stdin");
            feeder.setDaemon(true);
            feeder.start();

            final TailBuffer buf = new TailBuffer(OUTPUT_CAP);
            Thread reader = new Thread(() -> pump(fp.getInputStream(), buf, out), "heroes-sandbox-out");
            reader.setDaemon(true);
            reader.start();

            // Wait in short slices so a runaway script (endless error loop printing millions
            // of lines) is stopped long before the wall-clock limit.
            long deadline = System.currentTimeMillis() + Math.max(1_000L, timeoutMs);
            boolean finished = false;
            boolean runaway = false;
            while (true) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0) break;
                if (proc.waitFor(Math.min(400L, left), TimeUnit.MILLISECONDS)) {
                    finished = true;
                    break;
                }
                if (buf.totalBytes() > RUNAWAY_OUTPUT_BYTES) {
                    runaway = true;
                    break;
                }
            }
            if (!finished) {
                res.timedOut = !runaway;
                proc.destroyForcibly();
                proc.waitFor(3, TimeUnit.SECONDS);
            }
            reader.join(finished ? 4_000L : 1_500L);
            res.output = buf.toString();
            if (runaway) {
                res.exitCode = 125;
                res.output = res.output + "\n[heroes] stopped: the script printed more than "
                        + (RUNAWAY_OUTPUT_BYTES / (1024 * 1024)) + " MB of output (endless loop?).\n";
            } else if (cancel != null && cancel.isCancelled()) {
                res.cancelled = true;
                res.exitCode = 130;
            } else if (res.timedOut) {
                res.exitCode = 124;
            } else {
                res.exitCode = proc.exitValue();
            }
            return res;
        } catch (Throwable t) {
            res.exitCode = 126;
            res.output = (res.output == null ? "" : res.output)
                    + "proot launch error: " + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " — " + t.getMessage());
            return res;
        } finally {
            if (cancel != null) cancel.proc = null;
            if (proc != null) {
                try { proc.destroyForcibly(); } catch (Throwable ignored) { }
            }
        }
    }

    private static void bindIf(List<String> cmd, File host, String guest) {
        if (host == null || !host.exists()) return;
        cmd.add("-b");
        cmd.add(host.getAbsolutePath() + ":" + guest);
    }

    private static boolean hostReadable(String path) {
        try (FileInputStream fis = new FileInputStream(path)) {
            return fis.read() >= 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void pump(InputStream is, TailBuffer buf, Output out) {
        byte[] chunk = new byte[4096];
        java.io.ByteArrayOutputStream line = new java.io.ByteArrayOutputStream(256);
        try (InputStream in = new BufferedInputStream(is)) {
            int n;
            while ((n = in.read(chunk)) > 0) {
                for (int i = 0; i < n; i++) {
                    byte b = chunk[i];
                    if (b == '\n' || b == '\r') {
                        if (b == '\n' || line.size() > 0) flushLine(line, buf, out);
                    } else {
                        line.write(b);
                        if (line.size() >= 4000) flushLine(line, buf, out);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (line.size() > 0) flushLine(line, buf, out);
    }

    private static void flushLine(java.io.ByteArrayOutputStream line, TailBuffer buf, Output out) {
        String s = new String(line.toByteArray(), StandardCharsets.UTF_8);
        line.reset();
        buf.append(s);
        emit(out, s);
    }

    private static void emit(Output out, String line) {
        if (out == null) return;
        try { out.onLine(line); } catch (Throwable ignored) { }
    }

    /** Keeps the head and (mostly) the tail of a long output within a fixed budget. */
    static final class TailBuffer {
        private final int cap;
        private final StringBuilder head = new StringBuilder();
        private final StringBuilder tail = new StringBuilder();
        private long dropped;
        private long total;

        synchronized long totalBytes() {
            return total;
        }

        TailBuffer(int cap) {
            this.cap = Math.max(1024, cap);
        }

        synchronized void append(String line) {
            total += line.length() + 1;
            int headCap = cap / 4;
            if (dropped == 0 && tail.length() == 0 && head.length() + line.length() + 1 <= headCap) {
                head.append(line).append('\n');
                return;
            }
            tail.append(line).append('\n');
            int tailCap = cap - headCap;
            if (tail.length() > tailCap) {
                int cut = tail.length() - tailCap;
                int nl = tail.indexOf("\n", cut);
                if (nl < 0) nl = cut;
                dropped += nl + 1;
                tail.delete(0, nl + 1);
            }
        }

        @Override
        public synchronized String toString() {
            if (dropped == 0) return head.toString() + tail;
            return head + "… [" + dropped + " bytes of output omitted] …\n" + tail;
        }
    }

    // ------------------------------------------------------------- self-test

    /**
     * End-to-end check used by CI on a real emulator: prepares the environment, runs a
     * script that needs bash, git, node and npm, and writes a report file.
     */
    public static String selfTest(Context ctx) {
        final Context c = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        // Bounded log (head + tail) and a throttled, atomic report file: a noisy script must
        // not turn the progress report into megabytes rewritten on every line.
        final TailBuffer log = new TailBuffer(24 * 1024);
        final File report = new File(c.getFilesDir(), "sandbox-selftest.txt");
        final long[] lastWrite = {0L};
        final long[] lines = {0L};
        Output out = line -> {
            log.append(line);
            long now = System.currentTimeMillis();
            boolean due;
            synchronized (lastWrite) {
                lines[0]++;
                due = now - lastWrite[0] >= 800L;
                if (due) lastWrite[0] = now;
            }
            if (due) {
                try {
                    writeAtomic(report, "STATE=RUNNING\nlines=" + lines[0] + "\n" + log);
                } catch (Throwable ignored) { }
            }
        };
        try { writeAtomic(report, "STATE=RUNNING\nlines=0\n"); } catch (Throwable ignored) { }
        String script = "set -e\n"
                + "echo \"shell=$BASH_VERSION\"\n"
                + "git --version\n"
                + "node --version\n"
                + "npm --version\n"
                + "mkdir -p selftest && cd selftest\n"
                + "git init -q . && echo \"git-init=ok\"\n"
                + "echo '{\"name\":\"heroes-selftest\",\"version\":\"1.0.0\",\"scripts\":{\"hello\":\"node hello.js\"}}' > package.json\n"
                + "echo 'console.log(6*7)' > hello.js\n"
                + "npm run -s hello\n"
                + "sudo apt-get install -y curl >/dev/null && curl --version | head -n1\n"
                + "echo SCRIPT_DONE\n";
        Exec e = runScript(c, script, null, null, 14 * 60_000L, out, null);
        StringBuilder sb = new StringBuilder();
        boolean ok = e.setupError == null && e.exitCode == 0
                && e.output.contains("SCRIPT_DONE") && e.output.contains("git-init=ok")
                && e.output.contains("\n42\n");
        sb.append("STATE=DONE\n");
        sb.append(ok ? "SANDBOX_OK" : "SANDBOX_FAIL").append('\n');
        sb.append("exit=").append(e.exitCode).append(" timedOut=").append(e.timedOut)
                .append(" elapsedMs=").append(e.elapsedMs).append('\n');
        sb.append("abi=").append(guestArch()).append(" sdk=").append(Build.VERSION.SDK_INT)
                .append(" noSeccomp=").append(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .getBoolean("no_seccomp", false)).append('\n');
        if (e.setupError != null) sb.append("setupError=").append(e.setupError).append('\n');
        sb.append("lines=").append(lines[0]).append('\n');
        sb.append("---- log ----\n");
        sb.append(log);
        try { writeAtomic(report, sb.toString()); } catch (Throwable ignored) { }
        return sb.toString();
    }

    // ---------------------------------------------------------------- helpers

    private static List<String> deviceDnsServers(Context c) {
        List<String> out = new ArrayList<>();
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return out;
            Network n = cm.getActiveNetwork();
            if (n == null) return out;
            LinkProperties lp = cm.getLinkProperties(n);
            if (lp == null) return out;
            for (InetAddress a : lp.getDnsServers()) {
                if (a == null || a.isLoopbackAddress() || a.isAnyLocalAddress()) continue;
                String h = a.getHostAddress();
                if (h != null) out.add(h);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void download(String urlStr, File dst, Output out) throws Exception {
        File part = new File(dst.getParentFile(), dst.getName() + ".part");
        HttpURLConnection conn = null;
        try {
            String cur = urlStr;
            for (int redirects = 0; ; redirects++) {
                conn = NetRoute.open(new URL(cur));
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(20_000);
                conn.setReadTimeout(45_000);
                conn.setRequestProperty("User-Agent", "HeroesGPT-Sandbox (Android)");
                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = conn.getHeaderField("Location");
                    conn.disconnect();
                    if (loc == null || redirects >= 5) throw new java.io.IOException("bad redirect");
                    cur = new URL(new URL(cur), loc).toString();
                    if (!cur.startsWith("https://")) throw new java.io.IOException("insecure redirect");
                    continue;
                }
                if (code < 200 || code >= 300) throw new java.io.IOException("HTTP " + code);
                break;
            }
            long total = conn.getContentLength();
            long done = 0;
            int lastPct = -1;
            try (InputStream in = conn.getInputStream();
                 FileOutputStream fos = new FileOutputStream(part)) {
                byte[] buf = new byte[32 * 1024];
                int r;
                while ((r = in.read(buf)) > 0) {
                    fos.write(buf, 0, r);
                    done += r;
                    if (done > 64L * 1024 * 1024) throw new java.io.IOException("archive too large");
                    if (total > 0) {
                        int pct = (int) (done * 100 / total);
                        if (pct / 25 != lastPct / 25 || lastPct < 0) {
                            emit(out, "[heroes] تنزيل… " + pct + "% (" + (done / 1024) + " KB)");
                        }
                        lastPct = pct;
                    }
                }
            }
            if (dst.exists()) dst.delete();
            if (!part.renameTo(dst)) throw new java.io.IOException("cannot move download into place");
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) { }
            }
            if (part.exists()) part.delete();
        }
    }

    /** Extracts a .tar.gz preserving modes and symlinks; refuses entries that escape the target. */
    private static int extractTarGz(File archive, File target) throws Exception {
        String root = target.getCanonicalPath();
        int count = 0;
        List<String[]> hardLinks = new ArrayList<>();
        try (TarArchiveInputStream tar = new TarArchiveInputStream(
                new GZIPInputStream(new BufferedInputStream(new FileInputStream(archive), 64 * 1024)))) {
            TarArchiveEntry e;
            byte[] buf = new byte[64 * 1024];
            while ((e = tar.getNextTarEntry()) != null) {
                String name = SandboxScript.safeRelativePath(e.getName());
                if (name == null) continue;
                File dst = new File(target, name);
                File parent = dst.getParentFile();
                // Symlinked parents are legal inside the archive, so compare the lexical path only.
                if (!dst.getAbsolutePath().startsWith(target.getAbsolutePath() + File.separator)) continue;
                if (parent != null && !parent.exists()) parent.mkdirs();
                count++;
                if (e.isDirectory()) {
                    dst.mkdirs();
                    chmod(dst, e.getMode() | 0700);
                } else if (e.isSymbolicLink()) {
                    removeExisting(dst);
                    Os.symlink(e.getLinkName(), dst.getAbsolutePath());
                } else if (e.isLink()) {
                    hardLinks.add(new String[]{e.getLinkName(), name});
                } else if (e.isFile()) {
                    removeExisting(dst);
                    try (FileOutputStream fos = new FileOutputStream(dst)) {
                        int r;
                        while ((r = tar.read(buf)) > 0) fos.write(buf, 0, r);
                    }
                    chmod(dst, e.getMode() | 0600);
                }
                // Device nodes, fifos and sockets cannot be created by an app and are not needed.
            }
        }
        for (String[] hl : hardLinks) {
            String srcRel = SandboxScript.safeRelativePath(hl[0]);
            if (srcRel == null) continue;
            File src = new File(target, srcRel);
            File dst = new File(target, hl[1]);
            if (!src.isFile()) continue;
            removeExisting(dst);
            copyFile(src, dst);
            try {
                chmod(dst, Os.stat(src.getAbsolutePath()).st_mode & 07777);
            } catch (Throwable ignored) { }
        }
        if (!new File(root).isDirectory()) throw new java.io.IOException("extraction target vanished");
        return count;
    }

    private static void removeExisting(File f) {
        try {
            Os.lstat(f.getAbsolutePath());
        } catch (Throwable notThere) {
            return;
        }
        try { Os.remove(f.getAbsolutePath()); } catch (Throwable ignored) { }
    }

    /** Reads a small text asset, or null when missing. */
    private static String readAssetText(Context c, String path) {
        try (java.io.InputStream is = c.getAssets().open(path)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            return new String(bo.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void chmod(File f, int mode) {
        try { Os.chmod(f.getAbsolutePath(), mode & 07777); } catch (Throwable ignored) { }
    }

    private static void writeExecutable(File f, String text) throws Exception {
        writeText(f, text);
        chmod(f, 0755);
    }

    private static void writeText(File f, String text) throws Exception {
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Writes through a temporary file so a concurrent reader never sees a half-written file. */
    private static void writeAtomic(File f, String text) throws Exception {
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        writeText(tmp, text);
        if (!tmp.renameTo(f)) {
            writeText(f, text);
            tmp.delete();
        }
    }

    private static String readSmall(File f) throws Exception {
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] b = new byte[256];
            int n = fis.read(b);
            return n <= 0 ? "" : new String(b, 0, n, StandardCharsets.UTF_8);
        }
    }

    private static void copyFile(File src, File dst) throws Exception {
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream os = new FileOutputStream(dst)) {
            byte[] buf = new byte[64 * 1024];
            int r;
            while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
        }
    }

    private static String sha256(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[64 * 1024];
            int r;
            while ((r = in.read(buf)) > 0) md.update(buf, 0, r);
            StringBuilder sb = new StringBuilder(64);
            for (byte b : md.digest()) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** Deletes a tree without following symlinks (the rootfs is full of them). */
    private static void deleteTree(File f) {
        if (f == null) return;
        boolean isLink = false;
        boolean exists = true;
        try {
            isLink = (Os.lstat(f.getAbsolutePath()).st_mode & 0170000) == 0120000;
        } catch (Throwable t) {
            exists = false;
        }
        if (!exists) return;
        if (!isLink && f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids == null) {
                // Unreadable directory left by a guest chmod: make it listable first.
                chmod(f, 0700);
                kids = f.listFiles();
            }
            if (kids != null) for (File k : kids) deleteTree(k);
        }
        try { Os.remove(f.getAbsolutePath()); } catch (Throwable ignored) { }
    }

    /** Removes the whole environment so the next run starts from a clean download. */
    public static void reset(Context c) {
        synchronized (ENV_LOCK) {
            verifiedThisProcess = false;
            deleteTree(rootfsDir(c));
            deleteTree(new File(baseDir(c), "rootfs.staging"));
            deleteTree(new File(baseDir(c), "tmp"));
        }
    }

    private static String tail(String s, int max) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() <= max ? t : "…" + t.substring(t.length() - max);
    }
}
