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
    interface Attempt<T> { String call(T candidate) throws Exception; }
    interface Hooks<T> {
        void switching(T from, T to, String previousError);
        void failed(T candidate, String error);
    }
    static final class Result<T> {
        T candidate;
        String text;
        String lastError = "";
        int switches;
        int attempted;
        NetworkFailure.Kind lastKind = NetworkFailure.Kind.UNKNOWN;
        boolean budgetExhausted;
    }
    static <T> Result<T> run(java.util.List<T> candidates, int requested,
                             java.util.function.LongSupplier elapsed,
                             java.util.function.BooleanSupplier cancelled,
                             Attempt<T> attempt, Hooks<T> hooks) {
        Result<T> result = new Result<>();
        T previous = null;
        int limit = attempts(requested, candidates.size());
        for (int i = 0; canTry(i, limit, elapsed.getAsLong(), cancelled.getAsBoolean()); i++) {
            T candidate = candidates.get(i);
            if (previous != null) {
                result.switches++;
                hooks.switching(previous, candidate, result.lastError);
            }
            result.attempted++;
            try {
                String out = attempt.call(candidate);
                if (out != null && !out.trim().isEmpty()) {
                    result.text = out.trim(); result.candidate = candidate; return result;
                }
                result.lastError = "Empty response";
                result.lastKind = NetworkFailure.Kind.UNKNOWN;
            } catch (Exception e) {
                result.lastKind = NetworkFailure.classify(e);
                result.lastError = e.getMessage() == null ? "Network error" : e.getMessage();
                if (result.lastError.contains("GENERATION_STOPPED") || cancelled.getAsBoolean()
                        || Thread.currentThread().isInterrupted()) {
                    result.lastError = "GENERATION_STOPPED"; return result;
                }
            }
            hooks.failed(candidate, result.lastError);
            previous = candidate;
        }
        if (cancelled.getAsBoolean()) result.lastError = "GENERATION_STOPPED";
        else result.budgetExhausted = result.attempted < limit && elapsed.getAsLong() >= BUDGET_MS;
        return result;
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
