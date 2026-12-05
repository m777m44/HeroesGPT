package com.heroes.gpt;

import android.content.Context;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared storage, archive, text and JSON primitives for PROJECT OMEGA. */
final class OmegaSupport {
    private static JSONObject INDEX;

    private OmegaSupport() { }

    static String str(JSONObject o, String key) { return o == null ? "" : o.optString(key, "").trim(); }
    static boolean bool(JSONObject o, String key) {
        return o != null && (o.optBoolean(key, false) || "true".equalsIgnoreCase(o.optString(key))
                || "1".equals(o.optString(key)));
    }
    static int integer(JSONObject o, String key, int def) {
        try { return o != null && o.has(key) ? Integer.parseInt(String.valueOf(o.get(key))) : def; }
        catch (Exception e) { return def; }
    }
    static String required(JSONObject o, String key) throws Exception {
        String v = str(o, key);
        if (v.isEmpty()) throw new Exception("Required argument: " + key);
        return v;
    }
    static JSONObject object(JSONObject o, String key, JSONObject def) throws Exception {
        Object v = o.opt(key);
        if (v == null || v == JSONObject.NULL || String.valueOf(v).trim().isEmpty()) return def;
        return v instanceof JSONObject ? (JSONObject) v : new JSONObject(String.valueOf(v));
    }
    static String now() { return java.time.Instant.now().toString(); }
    static String iso(long millis) { return java.time.Instant.ofEpochMilli(millis).toString(); }
    static String pretty(JSONObject o) throws Exception { return o.toString(2); }
    static String pretty(JSONArray a) throws Exception { return a.toString(2); }
    static Object parseMaybeJson(String value) {
        try {
            String v = value.trim();
            if (v.startsWith("{")) return new JSONObject(v);
            if (v.startsWith("[")) return new JSONArray(v);
        } catch (Exception ignored) { }
        return value;
    }

    static String pref(Context c, String key) {
        return c.getSharedPreferences("omega_store", Context.MODE_PRIVATE).getString(key, "[]");
    }
    static JSONArray loadArray(Context c, String key) throws Exception { return new JSONArray(pref(c, key)); }
    static void saveArray(Context c, String key, JSONArray value) {
        c.getSharedPreferences("omega_store", Context.MODE_PRIVATE).edit().putString(key, value.toString()).apply();
    }
    static void event(Context c, String state, String tool, String detail) {
        try {
            JSONArray all = loadArray(c, "omega_events");
            all.put(new JSONObject().put("at", now()).put("state", state)
                    .put("tool", tool).put("detail", detail));
            while (all.length() > 150) all.remove(0);
            saveArray(c, "omega_events", all);
        } catch (Exception ignored) { }
    }

    static void write(File f, String text) throws Exception {
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File tmp = new File(parent, f.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
        if (!tmp.renameTo(f)) {
            try (FileOutputStream direct = new FileOutputStream(f)) {
                direct.write(text.getBytes(StandardCharsets.UTF_8));
            }
            tmp.delete();
        }
    }

    static String read(File f) throws Exception {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] data = new byte[(int) Math.min(f.length(), 8L * 1024 * 1024)];
            int off = 0, n;
            while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n;
            return new String(data, 0, off, StandardCharsets.UTF_8);
        }
    }

    static List<File> listFiles(File dir) {
        File[] fs = dir.listFiles();
        if (fs == null) return new ArrayList<>();
        List<File> out = new ArrayList<>();
        Collections.addAll(out, fs);
        out.sort(Comparator.comparing(File::getName));
        return out;
    }

    static String safeId(String title) {
        String s = title.toLowerCase(Locale.US).replaceAll("[^a-z0-9\u0600-\u06ff]+", "-")
                .replaceAll("^-+|-+$", "");
        return s.isEmpty() ? "doc-" + System.currentTimeMillis() : s;
    }

    static synchronized JSONObject index(Context c) throws Exception {
        if (INDEX == null) INDEX = new JSONObject(SourceFiles.readAsset(c, "repos/index.json"));
        return INDEX;
    }

    static TarArchiveInputStream openBundle(Context c, String bundle) throws Exception {
        InputStream in = c.getAssets().open("repos/" + bundle);
        return new TarArchiveInputStream(new XZCompressorInputStream(in));
    }

    static String bundleFor(String name) {
        if (name.startsWith("Sanuu7_")) return "sanu7-bundle.tar.xz";
        Set<String> omega = new LinkedHashSet<>(java.util.Arrays.asList("hari8421_Echo", "RunanywhereAI_RCLI",
                "EvolvingLMMs-Lab_the-harness", "endorhq_rover", "Tencent_WeKnora",
                "AI4Finance-Foundation_FinRobot", "mcpeak_cursor-security-automation", "alok-108_phantom"));
        return omega.contains(name) ? "omega-bundle.tar.xz" : "library-bundle.tar.xz";
    }

    static String sourceSearch(Context c, String query, String project, int max) throws Exception {
        if (query.trim().length() < 2) throw new Exception("Search query must have at least 2 characters.");
        String q = query.toLowerCase(Locale.US);
        JSONArray projects = index(c).optJSONArray("projects");
        JSONArray hits = new JSONArray();
        Map<String, String> bundleByProject = new LinkedHashMap<>();
        for (int i = 0; i < projects.length(); i++) {
            JSONObject p = projects.getJSONObject(i);
            String name = p.optString("name");
            bundleByProject.put(name, p.optString("bundle", bundleFor(name)));
            JSONArray files = p.optJSONArray("files");
            if (files == null || (!project.isEmpty() && !name.equals(project))) continue;
            for (int j = 0; j < files.length() && hits.length() < max; j++) {
                JSONObject f = files.getJSONObject(j);
                String path = f.optString("path");
                if (path.toLowerCase(Locale.US).contains(q)) {
                    hits.put(new JSONObject().put("path", path).put("size", f.optLong("size"))
                            .put("match", "path").put("bundle", bundleByProject.get(name)));
                }
            }
        }
        Set<String> bundles = new LinkedHashSet<>();
        if (!project.isEmpty()) bundles.add(bundleByProject.getOrDefault(project, bundleFor(project)));
        else bundles.addAll(bundleByProject.values());
        for (String bundle : bundles) {
            if (hits.length() >= max) break;
            TarArchiveInputStream tar = null;
            try {
                tar = openBundle(c, bundle);
                TarArchiveEntry e;
                while ((e = tar.getNextTarEntry()) != null && hits.length() < max) {
                    if (!e.isFile() || e.getSize() > 400000) continue;
                    String name = e.getName();
                    if (!project.isEmpty() && !name.startsWith(project + "/")) continue;
                    String text = readEntry(tar, e, 400000);
                    if (text.toLowerCase(Locale.US).contains(q)) {
                        hits.put(new JSONObject().put("path", name).put("size", e.getSize())
                                .put("match", "content").put("bundle", bundle)
                                .put("excerpt", excerpt(text, query, 260)));
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (tar != null) try { tar.close(); } catch (Exception ignored) { }
            }
        }
        return pretty(new JSONObject().put("query", query).put("count", hits.length()).put("hits", hits));
    }

    private static String readEntry(TarArchiveInputStream tar, TarArchiveEntry e, int cap) throws Exception {
        int max = (int) Math.min(cap, Math.max(0, e.getSize()));
        byte[] buf = new byte[Math.max(1, Math.min(8192, max))];
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int total = 0, n;
        while (total < max && (n = tar.read(buf, 0, Math.min(buf.length, max - total))) > 0) {
            out.write(buf, 0, n); total += n;
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    static String hash(String text, String algorithm) throws Exception {
        String alg = algorithm.trim().isEmpty() ? "SHA-256" : algorithm.trim().toUpperCase(Locale.US);
        if (!java.util.Arrays.asList("SHA-256", "SHA-1", "MD5").contains(alg)) throw new Exception("Unsupported hash: " + alg);
        byte[] digest = MessageDigest.getInstance(alg).digest(text.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) hex.append(String.format(Locale.US, "%02x", b & 0xff));
        return pretty(new JSONObject().put("algorithm", alg).put("hex", hex.toString())
                .put("input_bytes", text.getBytes(StandardCharsets.UTF_8).length));
    }

    static String base64(String text, boolean decode) {
        byte[] out = decode ? android.util.Base64.decode(text, android.util.Base64.DEFAULT)
                : android.util.Base64.encode(text.getBytes(StandardCharsets.UTF_8), android.util.Base64.NO_WRAP);
        return new String(out, StandardCharsets.UTF_8);
    }

    static String jsonFormat(String input, String path) throws Exception {
        Object selected = input.trim().startsWith("[") ? new JSONArray(input) : new JSONObject(input);
        if (!path.isEmpty()) {
            for (String part : path.split("\\.")) {
                if (selected instanceof JSONObject) selected = ((JSONObject) selected).get(part);
                else if (selected instanceof JSONArray) selected = ((JSONArray) selected).get(Integer.parseInt(part));
                else throw new Exception("Path does not resolve: " + path);
            }
        }
        if (selected instanceof JSONObject) return pretty((JSONObject) selected);
        if (selected instanceof JSONArray) return pretty((JSONArray) selected);
        return String.valueOf(selected);
    }

    static String regex(String pattern, String text) throws Exception {
        if (pattern.isEmpty()) throw new Exception("pattern is required.");
        Matcher m = Pattern.compile(pattern).matcher(text);
        JSONArray matches = new JSONArray();
        while (m.find() && matches.length() < 1000) {
            JSONArray groups = new JSONArray();
            for (int i = 0; i <= m.groupCount(); i++) groups.put(m.group(i));
            matches.put(new JSONObject().put("start", m.start()).put("end", m.end())
                    .put("match", m.group()).put("groups", groups));
            if (m.start() == m.end()) {
                if (m.end() >= text.length()) break;
                m.region(m.end() + 1, text.length());
            }
        }
        return pretty(new JSONObject().put("count", matches.length()).put("matches", matches));
    }

    static String textStats(String text) throws Exception {
        String trimmed = text.trim();
        int words = trimmed.isEmpty() ? 0 : trimmed.split("\\s+").length;
        return pretty(new JSONObject().put("characters", text.length())
                .put("utf8_bytes", text.getBytes(StandardCharsets.UTF_8).length)
                .put("words", words).put("lines", text.split("\\r?\\n", -1).length)
                .put("paragraphs", trimmed.isEmpty() ? 0 : trimmed.split("\\n\\s*\\n").length)
                .put("reading_seconds_200wpm", Math.round(words * 60.0 / 200.0)));
    }

    static String urlCodec(String text, boolean decode) throws Exception {
        return decode ? java.net.URLDecoder.decode(text, "UTF-8") : java.net.URLEncoder.encode(text, "UTF-8");
    }

    static String uuids(int count) throws Exception {
        int n = Math.max(1, Math.min(20, count));
        JSONArray a = new JSONArray();
        for (int i = 0; i < n; i++) a.put(UUID.randomUUID().toString());
        return pretty(new JSONObject().put("count", n).put("uuids", a));
    }

    static String timeConvert(String value, String zone) throws Exception {
        java.time.ZoneId zid = zone.isEmpty() ? java.time.ZoneOffset.UTC : java.time.ZoneId.of(zone);
        java.time.Instant instant;
        String v = value.trim();
        if (v.isEmpty()) instant = java.time.Instant.now();
        else if (v.matches("^-?\\d+$")) {
            long n = Long.parseLong(v);
            instant = java.time.Instant.ofEpochMilli(Math.abs(n) < 100000000000L ? n * 1000 : n);
        } else {
            try { instant = java.time.Instant.parse(v); }
            catch (Exception e) { instant = java.time.OffsetDateTime.parse(v).toInstant(); }
        }
        return pretty(new JSONObject().put("epoch_seconds", instant.getEpochSecond())
                .put("epoch_milliseconds", instant.toEpochMilli())
                .put("iso_utc", instant.toString()).put("zoned", instant.atZone(zid).toString())
                .put("zone", zid.getId()));
    }

    static List<String> terms(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("[\\p{L}\\p{N}_-]{2,}").matcher(text.toLowerCase(Locale.US));
        Set<String> stop = new LinkedHashSet<>(java.util.Arrays.asList("the", "and", "for", "with", "from", "that",
                "this", "what", "when", "where", "how", "are", "was", "were", "your", "you"));
        while (m.find()) if (!stop.contains(m.group())) out.add(m.group());
        return out;
    }

    static int score(String text, String query) {
        List<String> queryTerms = terms(query);
        if (queryTerms.isEmpty()) return 0;
        String t = text.toLowerCase(Locale.US);
        int score = 0;
        for (String term : queryTerms) {
            int at = 0;
            while ((at = t.indexOf(term, at)) >= 0) { score++; at += term.length(); }
        }
        return score;
    }

    static String excerpt(String text, String query, int max) {
        String lower = text.toLowerCase(Locale.US);
        int at = -1;
        for (String term : terms(query)) { at = lower.indexOf(term); if (at >= 0) break; }
        if (at < 0) at = 0;
        int start = Math.max(0, at - max / 3);
        int end = Math.min(text.length(), start + max);
        return (start > 0 ? "…" : "") + text.substring(start, end).replaceAll("\\s+", " ")
                + (end < text.length() ? "…" : "");
    }

    static void sortJson(JSONArray array, String key) {
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) list.add(array.optJSONObject(i));
        list.sort((a, b) -> b.optInt(key) - a.optInt(key));
        while (array.length() > 0) array.remove(0);
        for (JSONObject o : list) array.put(o);
    }

    static double round(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) return 0;
        return Math.round(d * 10000.0) / 10000.0;
    }

    static double number(JSONObject o, String key) throws Exception {
        if (!o.has(key)) throw new Exception("Missing numeric argument: " + key);
        return Double.parseDouble(String.valueOf(o.get(key)).replace(",", ""));
    }

    static double number(JSONObject o, String key, double def) {
        try {
            return o.has(key) && !o.isNull(key) && !String.valueOf(o.get(key)).trim().isEmpty()
                    ? Double.parseDouble(String.valueOf(o.get(key)).replace(",", "")) : def;
        } catch (Exception e) { return def; }
    }

    static List<Double> numbers(String input) {
        List<Double> out = new ArrayList<>();
        for (String s : input.split("[,;\\s]+")) {
            if (!s.trim().isEmpty()) out.add(Double.parseDouble(s.trim().replace("%", "")));
        }
        return out;
    }

    static int countRegex(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        int count = 0;
        while (m.find()) count++;
        return count;
    }

    static boolean hasAny(String haystack, String... needles) {
        for (String n : needles) if (haystack.contains(n)) return true;
        return false;
    }
}