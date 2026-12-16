package com.heroes.gpt;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLException;

/**
 * v63 — one retry policy for every plain {@link java.net.HttpURLConnection} call of the app
 * (GitHub, deployments, MCP, image downloads) so a dropped packet no longer fails a whole task.
 *
 * <ul>
 *   <li>Up to {@link #MAX_ATTEMPTS} attempts with an exponential pause of 1 s, 2 s and 4 s
 *       plus up to 250 ms of jitter, so retries of different callers never line up.</li>
 *   <li>Only failures where the request certainly never reached the server (DNS, connect,
 *       TLS handshake) or a read timeout on an idempotent method are repeated — a POST that
 *       may already have been applied is never sent twice.</li>
 *   <li>The whole call is capped at {@link #CALL_BUDGET_MS} so one dead host cannot pin a
 *       worker thread for minutes.</li>
 * </ul>
 *
 * Kept free of android.* imports so the JVM suite can drive it against a local socket.
 */
public final class HttpRetry {

    /** First attempt plus three retries — the pauses between them are 1 s, 2 s and 4 s. */
    public static final int MAX_ATTEMPTS = 4;
    /** Wall-clock budget for one logical call including every retry. */
    public static final long CALL_BUDGET_MS = 60_000L;
    private static final long BASE_DELAY_MS = 1_000L;
    /** Retries spread out by up to this many milliseconds so parallel callers do not sync up. */
    private static final long JITTER_MS = 250L;

    private HttpRetry() { }

    /**
     * Pause before retry number {@code retry} (1-based): 1 s, 2 s, 4 s, … each plus jitter.
     * Deterministic when {@code jitter} is 0 — tests use that.
     */
    public static long delayMs(int retry, long jitter) {
        int shift = Math.max(0, Math.min(retry - 1, 6));
        long base = BASE_DELAY_MS << shift;
        long j = Math.max(0, Math.min(jitter, JITTER_MS));
        return base + j;
    }

    /** Pause with random jitter, for real callers. */
    public static long delayMs(int retry) {
        return delayMs(retry, ThreadLocalRandom.current().nextLong(JITTER_MS + 1));
    }

    /**
     * True when repeating {@code method} after {@code failure} cannot duplicate work:
     * the connection never reached the server (DNS / connect / TLS handshake), or the
     * request is idempotent and the read timed out or was reset.
     */
    public static boolean shouldRetry(String method, Throwable failure) {
        if (failure == null) return false;
        Throwable t = failure;
        for (int depth = 0; t != null && depth < 8; depth++, t = t.getCause()) {
            if (t instanceof UnknownHostException) return true;
            if (t instanceof ConnectException || t instanceof NoRouteToHostException) return true;
            if (t instanceof SSLHandshakeException) return idempotent(method);
            if (t instanceof SocketTimeoutException) {
                String m = String.valueOf(t.getMessage()).toLowerCase(Locale.US);
                // A connect timeout means the request never left the device.
                if (m.contains("connect")) return true;
                // A read timeout on POST/PATCH may mean the server is still working on it.
                return idempotent(method);
            }
            if (t instanceof SocketException || t instanceof java.io.EOFException) {
                // The connection broke after it was established: idempotent requests only.
                return idempotent(method);
            }
            String msg = String.valueOf(t.getMessage()).toLowerCase(Locale.US);
            if (msg.contains("failed to connect") || msg.contains("connect timed out")) return true;
            if (msg.contains("handshake") || msg.contains("certificate") && t instanceof SSLException) {
                return idempotent(method);
            }
            // Socket stacks phrase the same failures differently ("unexpected end of file",
            // "connection reset", "broken pipe"); on an idempotent request all are repeatable.
            if (idempotent(method) && (msg.contains("unexpected end of file")
                    || msg.contains("connection reset") || msg.contains("broken pipe")
                    || msg.contains("connection refused"))) {
                return true;
            }
        }
        return false;
    }

    /** GET / HEAD / PUT / DELETE / OPTIONS are safe to repeat; POST and PATCH are not. */
    public static boolean idempotent(String method) {
        String m = method == null ? "GET" : method.toUpperCase(Locale.US);
        return "GET".equals(m) || "HEAD".equals(m) || "PUT".equals(m)
                || "DELETE".equals(m) || "OPTIONS".equals(m);
    }

    /**
     * Runs {@code attempt} up to {@link #MAX_ATTEMPTS} times with the backoff above while the
     * call stays inside {@link #CALL_BUDGET_MS}. The last failure is rethrown unchanged so
     * callers keep their specific exception types.
     */
    public static <T> T run(String method, Attempt<T> attempt) throws IOException {
        return run(method, CALL_BUDGET_MS, attempt);
    }

    /** Same with a caller-supplied wall-clock budget (long downloads get a larger one). */
    public static <T> T run(String method, long budgetMs, Attempt<T> attempt) throws IOException {
        long deadline = System.currentTimeMillis() + Math.max(1_000L, budgetMs);
        IOException last = null;
        for (int n = 1; n <= MAX_ATTEMPTS; n++) {
            try {
                return attempt.call();
            } catch (IOException failure) {
                last = failure;
                if (n == MAX_ATTEMPTS || !shouldRetry(method, failure)) throw failure;
                long wait = delayMs(n);
                if (System.currentTimeMillis() + wait > deadline) throw failure;
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw failure;
                }
            }
        }
        throw last == null ? new IOException("request failed") : last;
    }

    /** One try of the real request. */
    public interface Attempt<T> {
        T call() throws IOException;
    }
}
