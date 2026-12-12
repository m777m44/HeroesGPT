package com.heroes.gpt;

/** Bounded retry policy. Writes are deliberately never replayed after an uncertain outcome. */
final class WorkspaceRetry {
    private WorkspaceRetry() {}
    static final int MAX_ATTEMPTS = 3;
    static boolean shouldRetry(String method, int code, int attempt) {
        return "GET".equals(method) && attempt < MAX_ATTEMPTS
                && (code == 0 || code == 429 || code == 500 || code == 502 || code == 503 || code == 504);
    }
    static long delayMs(int attempt) {
        return Math.min(4000L, 500L << Math.max(0, Math.min(attempt - 1, 3)));
    }
}
