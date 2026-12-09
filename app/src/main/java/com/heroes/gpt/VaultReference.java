package com.heroes.gpt;

import android.content.Context;
import android.os.Looper;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Selects and reads one bounded offline reference, never executes repository content. */
public final class VaultReference {
    private static final int MAX_FILE = 12 * 1024;
    private static final long MAX_SCAN_MS = 5000;
    private static final long MAX_UNPACKED = 128L * 1024 * 1024;

    /** Bound the decompressed stream too, including skipped tar entries. */
    private static final class LimitedScan extends FilterInputStream {
        private final long deadline;
        private long count;
        LimitedScan(InputStream in, long deadline) { super(in); this.deadline = deadline; }
        private void check() throws IOException {
            if (Api.CANCEL.get() || Thread.currentThread().isInterrupted()
                    || SystemClock.elapsedRealtime() >= deadline || count >= MAX_UNPACKED) {
                throw new IOException("vault scan cancelled or limit reached");
            }
        }
        @Override public int read() throws IOException {
            check(); int value = in.read(); if (value >= 0) count++; return value;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            check();
            int n = in.read(b, off, (int) Math.min(len, MAX_UNPACKED - count));
            if (n > 0) count += n;
            return n;
        }
        @Override public long skip(long n) throws IOException {
            // Read in chunks so time and cancellation checks also apply to tar skips.
            byte[] buffer = new byte[8192]; long skipped = 0;
            while (skipped < n) {
                int r = read(buffer, 0, (int) Math.min(buffer.length, n - skipped));
                if (r < 0) break;
                skipped += r;
            }
            return skipped;
        }
    }
    private VaultReference() {}

    public static String find(Context ctx, String prompt) {
        if (ctx == null || Looper.myLooper() == Looper.getMainLooper()) return "";
        Set<String> words = VaultQuery.keywords(prompt);
        if (words.isEmpty()) return "";
        try {
            JSONArray projects = SourceFiles.repoProjects(ctx);
            String bestPath = "", bundle = "", source = "";
            int best = 0;
            for (int i = 0; i < projects.length(); i++) {
                if (Api.CANCEL.get() || Thread.currentThread().isInterrupted()) return "";
                JSONObject project = projects.optJSONObject(i);
                if (project == null) continue;
                JSONArray files = project.optJSONArray("files");
                for (int j = 0; files != null && j < files.length(); j++) {
                    JSONObject f = files.optJSONObject(j);
                    if (f == null || f.optLong("size", -1) <= 0 || f.optLong("size", -1) > MAX_FILE) continue;
                    String path = f.optString("path", "");
                    int score = VaultQuery.score(path, words);
                    if (score > best) {
                        best = score; bestPath = path;
                        bundle = project.optString("bundle", "");
                        source = project.optString("source", "");
                    }
                }
            }
            if (best == 0 || !bundle.matches("(?:library|sanu7|titan|buddy|omega)-bundle\\.tar\\.xz")) return "";
            long deadline = SystemClock.elapsedRealtime() + MAX_SCAN_MS;
            try (TarArchiveInputStream tar = new TarArchiveInputStream(new LimitedScan(
                    new XZCompressorInputStream(ctx.getAssets().open("repos/" + bundle)), deadline))) {
                TarArchiveEntry entry;
                while (SystemClock.elapsedRealtime() < deadline && (entry = tar.getNextTarEntry()) != null) {
                    if (!bestPath.equals(entry.getName()) || !entry.isFile()) continue;
                    if (entry.getSize() <= 0 || entry.getSize() > MAX_FILE) return "";
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = tar.read(buf)) != -1) {
                        if (bytes.size() + n > MAX_FILE || SystemClock.elapsedRealtime() >= deadline) return "";
                        bytes.write(buf, 0, n);
                    }
                    String text = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
                    return BuddyUntrusted.fenced("offline_reference", "Source: " + source + "/" + bestPath + "\n" +
                            "Reference only. Check upstream license before reuse; do not execute.\n" + text);
                }
            }
        } catch (Exception ignored) { /* optional source; continue without reference */ }
        return "";
    }
}
