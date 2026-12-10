package com.heroes.gpt;

import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Temporary, in-memory blacklist of provider hosts that could not be reached.
 * It only lives for the current app session and every entry expires on its own,
 * so a host that recovers is used again without restarting the app.
 */
final class RelayHealth {
    /** How long a host whose DNS lookup failed is skipped. */
    static final long DNS_BLOCK_MS = 5 * 60_000L;

    private static final RelayHealth SESSION = new RelayHealth(System::currentTimeMillis);

    private final ConcurrentHashMap<String, Long> blockedUntil = new ConcurrentHashMap<>();
    private final LongSupplier clock;

    RelayHealth(LongSupplier clock) { this.clock = clock; }

    static RelayHealth session() { return SESSION; }

    void block(String host, long durationMs) {
        String key = normalize(host);
        if (key.isEmpty() || durationMs <= 0) return;
        blockedUntil.put(key, clock.getAsLong() + durationMs);
    }

    boolean blocked(String host) {
        String key = normalize(host);
        if (key.isEmpty()) return false;
        Long until = blockedUntil.get(key);
        if (until == null) return false;
        if (until <= clock.getAsLong()) {
            blockedUntil.remove(key, until);
            return false;
        }
        return true;
    }

    void clear(String host) {
        String key = normalize(host);
        if (!key.isEmpty()) blockedUntil.remove(key);
    }

    void clearAll() { blockedUntil.clear(); }

    int blockedCount() {
        int count = 0;
        for (String host : blockedUntil.keySet()) if (blocked(host)) count++;
        return count;
    }

    private static String normalize(String host) {
        return host == null ? "" : host.trim().toLowerCase(Locale.ROOT);
    }

    /** Extracts the host name from a base URL without throwing on malformed input. */
    static String hostOf(String url) {
        if (url == null) return "";
        String s = url.trim();
        int scheme = s.indexOf("://");
        if (scheme >= 0) s = s.substring(scheme + 3);
        int end = s.length();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '/' || c == '?' || c == '#') { end = i; break; }
        }
        s = s.substring(0, end);
        int at = s.lastIndexOf('@');
        if (at >= 0) s = s.substring(at + 1);
        if (s.startsWith("[")) {
            int close = s.indexOf(']');
            return close > 0 ? s.substring(1, close).toLowerCase(Locale.ROOT) : "";
        }
        int port = s.lastIndexOf(':');
        if (port >= 0) s = s.substring(0, port);
        return s.toLowerCase(Locale.ROOT);
    }
}
