package com.heroes.gpt;

import java.util.Locale;

/**
 * v30 — the rules for committing a large project (hundreds of files) without it timing out or
 * being cut off by GitHub's rate limits. Files are uploaded as blobs by a few workers; a
 * refusal that only says "slow down" is waited out and retried instead of failing the whole
 * upload, and the caller is told how far the upload is so the screen and the notification
 * keep moving. Pure Java so it is covered by JVM tests.
 */
public final class BulkUpload {

    private BulkUpload() { }

    /** Called from upload threads with the number of files finished so far. */
    public interface Progress {
        void done(int finished, int total);
    }

    /** Projects with at least this many files count as large. */
    public static final int LARGE = 60;

    /**
     * Parallel uploads for a project of {@code files} files. GitHub asks clients not to create
     * content concurrently at volume, so a large project uploads on fewer connections than a
     * small one: slower per file, but it finishes.
     */
    public static int workers(int files) {
        if (files <= 1) return 1;
        if (files < LARGE) return Math.min(4, files);
        if (files < 400) return 3;
        return 2;
    }

    /** Attempts per file before the upload gives up. */
    public static int maxAttempts(int files) {
        return files >= LARGE ? 7 : 4;
    }

    /** True for a refusal that means "too many requests", not "not allowed". */
    public static boolean isRateLimit(int httpCode, String serverText) {
        if (httpCode == 429) return true;
        if (httpCode != 403) return false;
        String t = serverText == null ? "" : serverText.toLowerCase(Locale.ROOT);
        return t.contains("rate limit") || t.contains("secondary") || t.contains("abuse")
                || t.contains("too many") || t.contains("retry your request") || t.contains("wait a few minutes");
    }

    /**
     * How long to wait before retrying a failed blob upload.
     *
     * @param attempt 0 for the first failure
     * @return milliseconds, or -1 when the failure is final (bad token, missing repository, file too large)
     */
    public static long retryDelayMs(int httpCode, String serverText, int attempt, int maxAttempts) {
        if (attempt + 1 >= maxAttempts) return -1;
        if (isRateLimit(httpCode, serverText)) {
            // Secondary limits clear in about a minute; back off 15 s, 30 s, 60 s, 60 s…
            return Math.min(60_000L, 15_000L << Math.min(attempt, 2));
        }
        if (httpCode == 401 || httpCode == 403 || httpCode == 404 || httpCode == 413 || httpCode == 422) return -1;
        // Server errors, conflicts and network failures (code 0): short growing pause.
        return Math.min(8_000L, 600L * (attempt + 1) * (attempt + 1));
    }

    /** Progress text for the status line and the notification. */
    public static String line(int finished, int total, boolean arabic) {
        int pct = total <= 0 ? 0 : (int) Math.min(100, finished * 100L / total);
        return arabic
                ? "رفع الملفات " + finished + "/" + total + " (" + pct + "%)"
                : "Uploading files " + finished + "/" + total + " (" + pct + "%)";
    }

    /** Whether a progress update is worth showing: every file for small projects, about 50 steps for large ones. */
    public static boolean shouldReport(int finished, int total) {
        if (total < LARGE || finished >= total) return true;
        int step = Math.max(1, total / 50);
        return finished % step == 0;
    }
}
