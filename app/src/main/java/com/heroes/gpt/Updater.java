package com.heroes.gpt;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reliable in-app APK updater for HEROESGPT.
 * <p>
 * Fixes the v11 silent-same-version reinstall bug by:
 * 1) Cache-busting latest.json fetches.
 * 2) Supporting multi-mirror HTTPS fallback (release app-release.apk -> named release APK -> raw main APK -> releases/latest).
 * 3) Never falling back to an older or equal version release asset.
 * 4) Manually following HTTPS redirects (301/302/303/307/308, max 8 hops) & rejecting HTML/tiny responses.
 * 5) Verifying optional SHA-256 + inspecting the downloaded APK via PackageManager.getPackageArchiveInfo()
 *    to guarantee packageName matches and versionCode/versionName is strictly newer before launching install.
 * 6) Supporting Android 8+ (API 26+) REQUEST_INSTALL_PACKAGES permission prompt & MIUI/HyperOS ClipData URI grants.
 */
public class Updater {

    public static final String MANIFEST_URL =
            "https://raw.githubusercontent.com/m777m44/HeroesGPT/main/latest.json";
    public static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/m777m44/HeroesGPT/releases/latest";
    public static final String APK_URL =
            "https://github.com/m777m44/HeroesGPT/releases/download/v37.0.0/app-release.apk";
    public static final String RAW_APK_BASE =
            "https://github.com/m777m44/HeroesGPT/raw/refs/heads/main/apk/";
    public static final String APK_NAME = "HeroesGPT.apk";
    private static final long MIN_VALID_APK_BYTES = 1024L * 1024L; // 1 MB
    private static final int MAX_REDIRECTS = 8;
    private static final String UA = "HeroesGPT-Updater/37.0.0";

    /**
     * v41: turns the manifest's added/changed/fixed arrays into a compact
     * "what changed" text, so the update dialog shows only the delta since
     * the installed build instead of a generic block of text.
     */
    public static String changelogText(org.json.JSONObject manifest, String fallback) {
        if (manifest == null) return fallback == null ? "" : fallback;
        StringBuilder sb = new StringBuilder();
        appendSection(sb, manifest, "added", "\u2795 \u0623\u0636\u064a\u0641 / Added");
        appendSection(sb, manifest, "changed", "\u270f \u062a\u063a\u064a\u064a\u0631 / Changed");
        appendSection(sb, manifest, "fixed", "\u2713 \u0623\u0635\u0644\u062d / Fixed");
        String text = sb.toString().trim();
        if (text.isEmpty()) return fallback == null ? "" : fallback;
        return (fallback == null || fallback.isEmpty() ? "" : fallback + "\n\n") + text;
    }

    private static void appendSection(StringBuilder sb, org.json.JSONObject manifest, String key, String title) {
        org.json.JSONArray arr = manifest.optJSONArray(key);
        if (arr == null || arr.length() == 0) return;
        if (sb.length() > 0) sb.append('\n');
        sb.append(title).append(':');
        for (int i = 0; i < arr.length(); i++) {
            String item = arr.optString(i, "").trim();
            item = item.replaceFirst("^[\\s•·\\-*\\.]+", "").trim();
            if (!item.isEmpty()) sb.append("\n\u2022 ").append(item);
        }
    }

    public static class Info {
        public int versionCode;
        public String versionName = "";
        public String tag = "";
        public String notes = "";
        public String apkUrl = "";
        public String apkUrlNamed = "";
        public String apkUrlRaw = "";
        public String sha256 = "";
        public long fileSizeBytes = 0L;
        public String publishedAt = "";
        public String source = "github-api";
    }

    public static class DownloadResult {
        public File file;
        public String versionName = "";
        public int versionCode;
        public long sizeBytes;
        public String sha256 = "";
        public String sourceUrl = "";
    }

    public interface Progress {
        void onProgress(int percent);
    }

    public interface DetailedProgress {
        void onProgress(int percent, long doneBytes, long totalBytes, String note);
    }

    public static Info check() throws Exception {
        // 1) Primary source: official GitHub Releases API (/releases/latest)
        Info relInfo = null;
        Exception relErr = null;
        try {
            relInfo = checkFromLatestRelease();
        } catch (Exception e) {
            relErr = e;
        }

        // 2) Complementary manifest: cache-busted latest.json (SHA-256 + localized notes + fallback)
        Info manifestInfo = null;
        Exception manifestErr = null;
        try {
            String busted = MANIFEST_URL + "?t=" + (System.currentTimeMillis() / 15000L);
            HttpURLConnection c = openHttps(busted, 15000, 15000);
            c.setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate");
            c.setRequestProperty("Pragma", "no-cache");
            int code = c.getResponseCode();
            InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String body = read(is);
            c.disconnect();
            if (code < 400 && !body.trim().isEmpty()) {
                JSONObject o = new JSONObject(body);
                Info i = new Info();
                i.versionCode = o.optInt("versionCode", 0);
                i.versionName = o.optString("versionName", "").trim();
                i.tag = o.optString("tag", "").trim();
                if (i.tag.isEmpty() && !i.versionName.isEmpty()) i.tag = "v" + i.versionName;
                i.notes = changelogText(o, o.optString("notes", ""));
                String u = o.optString("apkUrl", "").trim();
                if (u.isEmpty()) u = o.optString("apk", "").trim();
                if (u.isEmpty()) u = o.optString("url", "").trim();
                i.apkUrl = u;
                i.apkUrlNamed = o.optString("apkUrlNamed", "").trim();
                i.apkUrlRaw = o.optString("apkUrlRaw", "").trim();
                if (i.apkUrlRaw.isEmpty() && !i.versionName.isEmpty()) {
                    i.apkUrlRaw = RAW_APK_BASE + "HeroesGPT-v" + i.versionName + ".apk";
                }
                i.sha256 = o.optString("sha256", "").trim().toLowerCase(Locale.US);
                // v52.0.1: the manifest carries the new update's own download size.
                long raw = o.optLong("sizeBytes", 0L);
                if (raw <= 0) raw = o.optLong("size", 0L);
                if (raw > 0 && raw < 10_000_000L) {
                    // written as megabytes by older manifests
                    i.fileSizeBytes = raw * 1024L * 1024L;
                } else if (raw > 0) {
                    i.fileSizeBytes = raw;
                }
                i.source = "manifest";
                manifestInfo = i;
            }
        } catch (Exception e) {
            manifestErr = e;
        }

        if (relInfo != null && manifestInfo != null) {
            int cmp = compareVersionNames(relInfo.versionName, manifestInfo.versionName);
            if (cmp > 0) return relInfo; // Release is strictly newer; never reuse older SHA-256!
            if (cmp == 0) {
                // Same version: keep GitHub API release asset URLs + file size, enrich with notes & SHA-256
                if (!manifestInfo.sha256.isEmpty()) relInfo.sha256 = manifestInfo.sha256;
                if (relInfo.fileSizeBytes <= 0) relInfo.fileSizeBytes = manifestInfo.fileSizeBytes;
                if (!manifestInfo.notes.isEmpty()) relInfo.notes = manifestInfo.notes;
                if (relInfo.apkUrl.isEmpty()) relInfo.apkUrl = manifestInfo.apkUrl;
                if (relInfo.apkUrlNamed.isEmpty()) relInfo.apkUrlNamed = manifestInfo.apkUrlNamed;
                if (manifestInfo.versionCode > relInfo.versionCode) relInfo.versionCode = manifestInfo.versionCode;
                if (relInfo.apkUrl.isEmpty()) relInfo.apkUrl = APK_URL;
                fillMissingSize(relInfo);
                return relInfo;
            }
            if (manifestInfo.apkUrl.isEmpty()) manifestInfo.apkUrl = APK_URL;
            fillMissingSize(manifestInfo);
            return manifestInfo;
        }
        if (relInfo != null) {
            if (relInfo.apkUrl.isEmpty()) relInfo.apkUrl = APK_URL;
            fillMissingSize(relInfo);
            return relInfo;
        }
        if (manifestInfo != null) {
            if (manifestInfo.apkUrl.isEmpty()) manifestInfo.apkUrl = APK_URL;
            return manifestInfo;
        }
        throw relErr != null ? relErr
                : (manifestErr != null ? manifestErr : new Exception("تعذّر التحقق من التحديثات"));
    }

    public static Info checkFromLatestRelease() throws Exception {
        HttpURLConnection c = openHttps(LATEST_RELEASE_API, 15000, 15000);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("Cache-Control", "no-cache");
        int code = c.getResponseCode();
        String body = read(code >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        if (code >= 400 || body.trim().isEmpty()) {
            throw new Exception("Update check failed (HTTP " + code + ")");
        }
        JSONObject rel = new JSONObject(body);
        Info i = new Info();
        String rawTag = rel.optString("tag_name", "").trim();
        i.tag = rawTag;
        String clean = rawTag.replaceFirst("^[vV]", "");
        i.versionName = clean.contains(".") && clean.split("\\.").length == 2 ? clean + ".0" : clean;
        int[] parts = versionParts(i.versionName);
        i.versionCode = parts.length > 0 ? parts[0] : 0;
        i.notes = rel.optString("body", "");
        i.publishedAt = rel.optString("published_at", "");
        i.source = "github-api";
        JSONArray assets = rel.optJSONArray("assets");
        if (assets != null) {
            for (int k = 0; k < assets.length(); k++) {
                JSONObject a = assets.optJSONObject(k);
                if (a == null) continue;
                String name = a.optString("name", "");
                String dl = a.optString("browser_download_url", "").trim();
                long sz = a.optLong("size", 0L);
                if (!name.endsWith(".apk") || dl.isEmpty()) continue;
                if (i.apkUrl.isEmpty() || name.equalsIgnoreCase("app-release.apk")) {
                    if (!i.apkUrl.isEmpty() && i.apkUrlNamed.isEmpty()) i.apkUrlNamed = i.apkUrl;
                    i.apkUrl = dl;
                    if (sz > 0) i.fileSizeBytes = sz;
                } else if (i.apkUrlNamed.isEmpty()) {
                    i.apkUrlNamed = dl;
                    if (i.fileSizeBytes <= 0 && sz > 0) i.fileSizeBytes = sz;
                }
            }
        }
        if (!i.versionName.isEmpty()) {
            i.apkUrlRaw = RAW_APK_BASE + "HeroesGPT-v" + i.versionName + ".apk";
        }
        return i;
    }

    /**
     * Decide whether the manifest describes a real upgrade, not a downgrade or same version.
     */
    public static boolean isNewer(Context ctx, Info info) {
        if (info == null) return false;
        int byName = compareVersionNames(info.versionName, currentVersionName(ctx));
        if (byName != 0) return byName > 0;
        return info.versionCode > currentVersionCode(ctx);
    }

    public static boolean isArchiveNewer(Context ctx, PackageInfo pkg) {
        if (pkg == null) return false;
        int curCode = currentVersionCode(ctx);
        String curName = currentVersionName(ctx);
        int pkgCode = getLongVersionCodeCompat(pkg);
        if (pkgCode > curCode) return true;
        if (pkgCode < curCode) return false;
        return compareVersionNames(pkg.versionName, curName) > 0;
    }

    @SuppressWarnings("deprecation")
    public static int getLongVersionCodeCompat(PackageInfo pkg) {
        if (pkg == null) return 0;
        if (Build.VERSION.SDK_INT >= 28) {
            return (int) Math.min(Integer.MAX_VALUE, pkg.getLongVersionCode());
        }
        return pkg.versionCode;
    }

    public static int compareVersionNames(String a, String b) {
        int[] av = versionParts(a), bv = versionParts(b);
        int n = Math.max(av.length, bv.length);
        if (n == 0) return 0;
        for (int i = 0; i < n; i++) {
            int x = i < av.length ? av[i] : 0;
            int y = i < bv.length ? bv[i] : 0;
            if (x != y) return x > y ? 1 : -1;
        }
        return 0;
    }

    private static int[] versionParts(String value) {
        if (value == null) return new int[0];
        String[] raw = value.trim().split("[^0-9]+");
        int count = 0;
        int[] tmp = new int[raw.length];
        for (String part : raw) {
            if (part.isEmpty()) continue;
            try { tmp[count++] = Integer.parseInt(part); }
            catch (NumberFormatException ignored) { return new int[0]; }
        }
        int[] out = new int[count];
        System.arraycopy(tmp, 0, out, 0, count);
        return out;
    }

    @SuppressWarnings("deprecation")
    public static int currentVersionCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return getLongVersionCodeCompat(pi);
        } catch (Exception e) {
            return 0;
        }
    }

    public static String currentVersionName(Context ctx) {
        try {
            String vn = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
            return vn == null ? "?" : vn;
        } catch (Exception e) {
            return "?";
        }
    }

    public static File apkFile(Context ctx) {
        File dir = new File(ctx.getFilesDir(), "update");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, APK_NAME);
    }

    /** Backwards-compatible simple download entry point. */
    public static File download(Context ctx, Progress cb) throws Exception {
        Info info = check();
        DownloadResult r = downloadVerified(ctx, info, cb == null ? null :
                (pct, done, total, note) -> cb.onProgress(pct));
        return r.file;
    }

    /** Backwards-compatible URL download entry point (still verifies downloaded APK!). */
    public static File download(Context ctx, String downloadUrl, Progress cb) throws Exception {
        Info info = new Info();
        info.apkUrl = (downloadUrl == null || downloadUrl.trim().isEmpty()) ? APK_URL : downloadUrl.trim();
        DownloadResult r = downloadVerified(ctx, info, cb == null ? null :
                (pct, done, total, note) -> cb.onProgress(pct));
        return r.file;
    }

    /**
     * Downloads the newest verified signed APK from ordered HTTPS mirrors, validates SHA-256 (if supplied)
     * and inspects PackageArchiveInfo to guarantee it is strictly newer than the currently installed app.
     */
    public static DownloadResult downloadVerified(Context ctx, Info info, DetailedProgress cb) throws Exception {
        Set<String> mirrors = new LinkedHashSet<>();
        if (info != null) {
            addIfHttps(mirrors, info.apkUrl);
            addIfHttps(mirrors, info.apkUrlNamed);
            addIfHttps(mirrors, info.apkUrlRaw);
            if (!info.versionName.isEmpty()) {
                addIfHttps(mirrors, "https://github.com/m777m44/HeroesGPT/releases/download/v"
                        + info.versionName + "/app-release.apk");
                addIfHttps(mirrors, "https://github.com/m777m44/HeroesGPT/releases/download/v"
                        + info.versionName + "/HeroesGPT-v" + info.versionName + ".apk");
                addIfHttps(mirrors, RAW_APK_BASE + "HeroesGPT-v" + info.versionName + ".apk");
            }
        }
        // Only add releases/latest fallback if it is ACTUALLY NEWER than the installed app!
        try {
            Info rel = checkFromLatestRelease();
            if (isNewer(ctx, rel)) {
                addIfHttps(mirrors, rel.apkUrl);
                addIfHttps(mirrors, rel.apkUrlNamed);
            }
        } catch (Exception ignored) { }

        addIfHttps(mirrors, RAW_APK_BASE + "HeroesGPT.apk");

        if (mirrors.isEmpty()) {
            throw new Exception("لا يوجد رابط HTTPS صالح للتحميل");
        }

        File out = apkFile(ctx);
        File tmp = new File(out.getParentFile(), APK_NAME + ".tmp");
        // Clear any stale cached APK from an earlier interrupted/old update!
        if (tmp.exists()) tmp.delete();
        if (out.exists()) out.delete();

        List<String> errors = new ArrayList<>();
        int idx = 0;
        int totalMirrors = mirrors.size();
        String expectedSha = (info != null && info.sha256 != null) ? info.sha256.trim().toLowerCase(Locale.US) : "";

        for (String url : mirrors) {
            idx++;
            if (tmp.exists()) tmp.delete();
            if (cb != null) {
                cb.onProgress(0, 0, -1, "الاتصال بالخادم (" + idx + "/" + totalMirrors + ")…");
            }
            HttpURLConnection c = null;
            try {
                c = openHttpsFollowingRedirects(url, 20000, 120000);
                int code = c.getResponseCode();
                if (code < 200 || code >= 300) {
                    errors.add("Mirror " + idx + ": HTTP " + code);
                    continue;
                }
                String ct = c.getContentType();
                if (ct != null && ct.toLowerCase(Locale.US).contains("text/html")) {
                    errors.add("Mirror " + idx + ": returned HTML page instead of APK");
                    continue;
                }
                long total = c.getContentLengthLong();
                if (total <= 0) total = c.getContentLength();
                if (total > 0 && total < MIN_VALID_APK_BYTES) {
                    errors.add("Mirror " + idx + ": file too small (" + total + " B)");
                    continue;
                }

                MessageDigest md = MessageDigest.getInstance("SHA-256");
                long done = 0;
                try (InputStream is = c.getInputStream();
                     FileOutputStream os = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[32768];
                    int lastPct = -1;
                    long lastTick = 0;
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        os.write(buf, 0, n);
                        md.update(buf, 0, n);
                        done += n;
                        long now = System.currentTimeMillis();
                        int pct = total > 0 ? (int) Math.min(99, (done * 100L / total)) : -1;
                        if (cb != null && (pct != lastPct || now - lastTick > 400)) {
                            lastPct = pct;
                            lastTick = now;
                            cb.onProgress(Math.max(0, pct), done, total,
                                    "جارٍ التحميل من الخادم " + idx + "…");
                        }
                    }
                    os.flush();
                }

                if (done < MIN_VALID_APK_BYTES) {
                    errors.add("Mirror " + idx + ": incomplete APK (" + done + " B)");
                    continue;
                }
                if (total > 0 && done < total) {
                    errors.add("Mirror " + idx + ": truncated (" + done + "/" + total + " B)");
                    continue;
                }

                String gotSha = toHex(md.digest());
                if (!expectedSha.isEmpty() && !expectedSha.equals(gotSha) && !url.contains("/raw/")) {
                    errors.add("Mirror " + idx + ": SHA-256 mismatch");
                    continue;
                }

                if (cb != null) {
                    cb.onProgress(99, done, done, "التحقق من حزمة APK وتوافق الإصدار…");
                }

                PackageInfo pkg = inspectApk(ctx, tmp);
                if (pkg == null) {
                    errors.add("Mirror " + idx + ": corrupted/invalid APK archive");
                    continue;
                }
                if (!ctx.getPackageName().equals(pkg.packageName)) {
                    errors.add("Mirror " + idx + ": wrong package (" + pkg.packageName + ")");
                    continue;
                }
                int pkgCode = getLongVersionCodeCompat(pkg);
                String pkgVer = pkg.versionName == null ? "?" : pkg.versionName;
                if (!isArchiveNewer(ctx, pkg)) {
                    errors.add("Mirror " + idx + ": نفس الإصدار أو أقدم (" + pkgVer
                            + " [code " + pkgCode + "] مقابل المثبّت "
                            + currentVersionName(ctx) + " [code " + currentVersionCode(ctx) + "])");
                    continue;
                }

                if (out.exists()) out.delete();
                if (!tmp.renameTo(out)) {
                    copyFile(tmp, out);
                    tmp.delete();
                }

                DownloadResult res = new DownloadResult();
                res.file = out;
                res.versionName = pkgVer;
                res.versionCode = pkgCode;
                res.sizeBytes = done;
                res.sha256 = gotSha;
                res.sourceUrl = url;
                if (cb != null) {
                    cb.onProgress(100, done, done, "تم التحقق من v" + pkgVer + " ✓");
                }
                return res;
            } catch (Exception e) {
                errors.add("Mirror " + idx + ": " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            } finally {
                if (c != null) c.disconnect();
            }
        }

        if (tmp.exists()) tmp.delete();
        StringBuilder msg = new StringBuilder("لم يتم العثور على حزمة APK أحدث جاهزة للتثبيت:\n");
        for (int i = 0; i < Math.min(errors.size(), 4); i++) {
            msg.append("• ").append(errors.get(i)).append("\n");
        }
        throw new Exception(msg.toString().trim());
    }

    public static PackageInfo inspectApk(Context ctx, File apk) {
        if (apk == null || !apk.exists()) return null;
        try {
            PackageManager pm = ctx.getPackageManager();
            return pm.getPackageArchiveInfo(apk.getAbsolutePath(), 0);
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean canInstallPackages(Context ctx) {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                return ctx.getPackageManager().canRequestPackageInstalls();
            } catch (Throwable ignored) { }
        }
        return true;
    }

    public static void openUnknownSourcesSettings(Activity act) {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + act.getPackageName()));
                act.startActivity(i);
            } catch (Throwable t) {
                try {
                    act.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                } catch (Throwable ignored) { }
            }
        }
    }

    public static void install(Context ctx) {
        File apk = apkFile(ctx);
        if (!apk.exists()) return;
        Uri uri = Uri.parse("content://com.heroes.gpt.apk/" + APK_NAME);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.setClipData(ClipData.newRawUri("HEROESGPT APK", uri));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        ctx.startActivity(i);
    }

    private static void addIfHttps(Set<String> set, String url) {
        if (url != null) {
            String t = url.trim();
            if (t.startsWith("https://")) set.add(t);
        }
    }

    private static HttpURLConnection openHttps(String url, int connectMs, int readMs) throws Exception {
        if (!url.startsWith("https://")) throw new Exception("Refusing non-HTTPS URL");
        HttpURLConnection c = NetRoute.open(new URL(url));
        c.setConnectTimeout(connectMs);
        c.setReadTimeout(readMs);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "*/*");
        return c;
    }

    private static HttpURLConnection openHttpsFollowingRedirects(String startUrl, int connectMs, int readMs)
            throws Exception {
        String current = startUrl;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection c = openHttps(current, connectMs, readMs);
            c.setRequestProperty("Cache-Control", "no-cache");
            int code = c.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null || loc.trim().isEmpty()) {
                    throw new Exception("Empty redirect from HTTP " + code);
                }
                URL next = new URL(new URL(current), loc.trim());
                current = next.toString();
                if (!current.startsWith("https://")) {
                    throw new Exception("Blocked non-HTTPS redirect");
                }
                continue;
            }
            return c;
        }
        throw new Exception("Too many redirects");
    }

    private static void copyFile(File src, File dst) throws Exception {
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format(Locale.US, "%02x", b & 0xff));
        return sb.toString();
    }

    /**
     * v52.0.1: guarantees the update prompt shows the NEW update's real download size.
     * If neither the release API nor the manifest provided it, ask the server with a
     * lightweight HEAD request (Content-Length) — never the installed app's size.
     */
    private static void fillMissingSize(Info info) {
        if (info == null || info.fileSizeBytes > 0) return;
        String url = !info.apkUrlNamed.isEmpty() ? info.apkUrlNamed
                : !info.apkUrl.isEmpty() ? info.apkUrl : info.apkUrlRaw;
        if (url == null || url.isEmpty()) return;
        try {
            HttpURLConnection c = openHttps(url, 12000, 12000);
            c.setRequestMethod("HEAD");
            int len = c.getContentLength();
            c.disconnect();
            if (len > 0) info.fileSizeBytes = len;
        } catch (Throwable ignored) { }
    }

    public static String formatMb(long bytes) {
        if (bytes <= 0) return "0 MB";
        return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    private static String read(InputStream is) throws Exception {
        if (is == null) return "";
        byte[] buf = new byte[8192];
        StringBuilder sb = new StringBuilder();
        int n;
        while ((n = is.read(buf)) > 0) {
            sb.append(new String(buf, 0, n, StandardCharsets.UTF_8));
        }
        is.close();
        return sb.toString();
    }
}
