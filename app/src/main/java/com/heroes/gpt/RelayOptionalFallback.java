package com.heroes.gpt;

import java.util.function.BooleanSupplier;

/** An optional last resort must never replace the primary relay's diagnostics. */
final class RelayOptionalFallback {
    interface Attempt { String call() throws Exception; }
    private RelayOptionalFallback() {}

    static String run(boolean eligible, BooleanSupplier cancelled, Attempt attempt) throws Exception {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) {
            throw new Exception("GENERATION_STOPPED");
        }
        if (!eligible) return null;
        try {
            String response = attempt.call();
            if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) {
                throw new Exception("GENERATION_STOPPED");
            }
            return response == null || response.trim().isEmpty() ? null : response.trim();
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()
                    || String.valueOf(e.getMessage()).contains("GENERATION_STOPPED")) {
                throw new Exception("GENERATION_STOPPED", e);
            }
            return null;
        }
    }
}
