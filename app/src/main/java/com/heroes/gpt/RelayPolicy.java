package com.heroes.gpt;

import java.util.Locale;

/** Bounded failover policy shared by the direct chat and agent relay. */
final class RelayPolicy {
    static final long BUDGET_MS = 120_000L;
    private RelayPolicy() {}
    static int attempts(int requested, int available) {
        return requested <= 0 ? available : Math.min(requested, available);
    }
    static boolean canTry(int index, int limit, long elapsed, boolean cancelled) {
        return !cancelled && index < limit && (index == 0 || elapsed < BUDGET_MS);
    }
    static boolean transientError(String error) {
        if (error == null) return true;
        String s = error.toLowerCase(Locale.ROOT);
        for (String marker : new String[]{"429", "402", "500", "502", "503", "504", "408", "401", "403", "404", "rate", "limit", "quota", "freeusagelimit", "overloaded", "busy", "timeout", "timed out", "capacity", "exceeded", "credit", "billing", "reset", "connection", "eof", "empty", "المجاني", "مفتاح", "الحد"}) {
            if (s.contains(marker)) return true;
        }
        return false;
    }
}
