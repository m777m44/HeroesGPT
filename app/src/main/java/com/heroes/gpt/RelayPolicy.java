package com.heroes.gpt;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * Failover policy shared by direct chat and every stage of the agent builder.
 *
 * There is deliberately no overall time budget: one slow provider must never
 * prevent the remaining providers from being tried. Each attempt is bounded on
 * its own (see {@link AttemptDeadline}), unreachable hosts are skipped, and the
 * relay only reports failure once every eligible provider was tried.
 */
final class RelayPolicy {
    /** Transport limits, restored to the tolerant values used by the v10 engine. */
    static final int CONNECT_MS = 30_000;
    /** Longest silence allowed between two chunks of a streamed answer. */
    static final int READ_IDLE_MS = 60_000;
    /** A blocking (non-streamed) answer may take this long, as in v10. */
    static final int BLOCKING_READ_MS = 240_000;
    /** Inside the relay, a provider that cannot stream gets this long for its whole answer. */
    static final int RELAY_BLOCKING_MS = 120_000;
    /** Wall-clock limit for DNS + connect + TLS + first byte of one attempt. */
    static final long FIRST_BYTE_MS = 60_000L;
    /** Wall-clock limit for silence once an answer started streaming. */
    static final long STALL_MS = 90_000L;

    /** Extra passes (with exponential backoff) over providers that failed fast. */
    static final int BACKOFF_PASSES = 2;
    static final long BACKOFF_BASE_MS = 1_500L;
    static final long BACKOFF_MAX_MS = 12_000L;
    static final int BACKOFF_PASS_CAP = 4;
    /** Only failures quicker than this are worth retrying after a pause. */
    static final long FAST_FAILURE_MS = 20_000L;
    /** Connection/timeout failures on one host before its siblings are skipped for this run. */
    static final int HOST_STRIKES = 2;
    /**
     * After this many consecutive silent timeouts the network itself is suspect:
     * the remaining providers are still tried, but with the shorter deadline and
     * one strike per host, so a dead network cannot stall the app for long.
     */
    static final int DEGRADED_AFTER = 2;
    static final long DEGRADED_FIRST_BYTE_MS = 30_000L;

    private RelayPolicy() {}

    static int attempts(int requested, int available) {
        return requested <= 0 ? available : Math.min(requested, available);
    }

    /** 1.5s, 3s, 6s, 12s, … capped. */
    static long backoffMs(int pass) {
        int shift = Math.max(0, Math.min(pass - 1, 10));
        return Math.min(BACKOFF_MAX_MS, BACKOFF_BASE_MS << shift);
    }

    interface Attempt<T> {
        /** @param firstByteMs how long this attempt may stay silent before it is abandoned */
        String call(T candidate, long firstByteMs) throws Exception;
    }

    interface Hooks<T> {
        void switching(T from, T to, String previousError);
        void failed(T candidate, String error);
        default void skipped(T candidate, String host) { }
        default void backoff(int pass, long waitMs) { }
    }

    interface Sleeper { void sleep(long ms) throws InterruptedException; }

    static final class Options<T> {
        /** Maximum first-pass attempts; 0 means every candidate. */
        int requested;
        /**
         * Optional time limit for starting new attempts; 0 means none. Only optional
         * stages (polish, repair) set it — the stage is then skipped and the build
         * continues. The main request never has a time limit.
         */
        long budgetMs;
        /** Host of a candidate; an empty string disables host health for it. */
        Function<T, String> host = candidate -> "";
        RelayHealth health = RelayHealth.session();
        BooleanSupplier cancelled = () -> false;
        LongSupplier clock = System::currentTimeMillis;
        Sleeper sleeper = Thread::sleep;
    }

    static final class Result<T> {
        T candidate;
        String text;
        String lastError = "";
        int switches;
        /** Real network attempts, including backoff retries. */
        int attempted;
        /** Number of candidates in the chain. */
        int total;
        /** Candidates not tried because their host was unreachable. */
        int skipped;
        /** Attempts made in backoff passes. */
        int retries;
        /** The caller's attempt cap ended the run before every candidate was tried. */
        boolean limited;
        /** Every host that was tried failed DNS: the device resolver is the problem. */
        boolean deviceDns;
        NetworkFailure.Kind lastKind = NetworkFailure.Kind.UNKNOWN;
        final Map<NetworkFailure.Kind, Integer> kinds = new EnumMap<>(NetworkFailure.Kind.class);

        /** The most frequent failure; ties go to the most recent one. */
        NetworkFailure.Kind mainKind() {
            NetworkFailure.Kind best = lastKind;
            int bestCount = kinds.containsKey(lastKind) ? kinds.get(lastKind) : 0;
            for (Map.Entry<NetworkFailure.Kind, Integer> e : kinds.entrySet()) {
                if (e.getValue() > bestCount) { best = e.getKey(); bestCount = e.getValue(); }
            }
            return best;
        }
    }

    static <T> Result<T> run(List<T> candidates, Options<T> options,
                             Attempt<T> attempt, Hooks<T> hooks) {
        return new Run<>(candidates, options, attempt, hooks).execute();
    }

    private static final class Run<T> {
        private final List<T> candidates;
        private final Options<T> opt;
        private final Attempt<T> attempt;
        private final Hooks<T> hooks;
        private final Result<T> result = new Result<>();
        private final int limit;
        private final Map<String, Integer> strikes = new HashMap<>();
        /** Hosts that cannot be reached at all in this run (DNS or TLS failure). */
        private final Set<String> runBlocked = new HashSet<>();
        /** Hosts that failed repeatedly; their other models are skipped, a backoff retry is still allowed. */
        private final Set<String> struck = new HashSet<>();
        private final Set<String> dnsFailed = new HashSet<>();
        private final Set<String> hostsTried = new HashSet<>();
        private List<T> retryable = new ArrayList<>();
        private final long startedAt;
        private T previous;
        private boolean stopped;
        private int timeoutStreak;

        Run(List<T> candidates, Options<T> opt, Attempt<T> attempt, Hooks<T> hooks) {
            this.candidates = candidates;
            this.opt = opt;
            this.attempt = attempt;
            this.hooks = hooks;
            this.limit = attempts(opt.requested, candidates.size());
            this.result.total = candidates.size();
            this.startedAt = opt.clock.getAsLong();
        }

        private boolean outOfBudget() {
            return opt.budgetMs > 0 && opt.clock.getAsLong() - startedAt >= opt.budgetMs;
        }

        Result<T> execute() {
            // Pass 1: every candidate in order, skipping hosts known to be unreachable.
            List<T> skipped = new ArrayList<>();
            for (T candidate : candidates) {
                if (cancelled()) return stop();
                if (result.attempted >= limit || (result.attempted > 0 && outOfBudget())) {
                    result.limited = true;
                    break;
                }
                String host = hostOf(candidate);
                if (unreachable(host)) {
                    result.skipped++;
                    skipped.add(candidate);
                    hooks.skipped(candidate, host);
                    continue;
                }
                if (tryOne(candidate, host) || stopped) return result;
            }

            // Never report failure without a real attempt: if the blacklist covered
            // everything, try one candidate per blacklisted host anyway.
            if (result.attempted == 0 && !skipped.isEmpty()) {
                Set<String> seen = new HashSet<>();
                for (T candidate : skipped) {
                    if (cancelled()) return stop();
                    if (result.attempted >= limit) break;
                    String host = hostOf(candidate);
                    if (!seen.add(host)) continue;
                    opt.health.clear(host);
                    result.skipped--;
                    if (tryOne(candidate, host) || stopped) return result;
                }
            }

            // Backoff passes: providers that failed fast with a transient network or
            // server error get another chance after an exponentially growing pause.
            for (int pass = 1; pass <= BACKOFF_PASSES && !result.limited && !retryable.isEmpty(); pass++) {
                List<T> round = new ArrayList<>();
                Set<String> seen = new HashSet<>();
                for (T candidate : retryable) {
                    String host = hostOf(candidate);
                    if (!host.isEmpty() && (runBlocked.contains(host) || opt.health.blocked(host))) continue;
                    if (!host.isEmpty() && !seen.add(host)) continue;
                    round.add(candidate);
                    if (round.size() >= BACKOFF_PASS_CAP) break;
                }
                retryable = new ArrayList<>();
                if (round.isEmpty()) break;
                long wait = backoffMs(pass);
                hooks.backoff(pass, wait);
                if (!pause(wait)) return stop();
                for (T candidate : round) {
                    if (cancelled()) return stop();
                    result.retries++;
                    if (tryOne(candidate, hostOf(candidate)) || stopped) return result;
                }
            }

            forgiveDeviceWideDns();
            if (cancelled()) return stop();
            return result;
        }

        /** @return true when the candidate produced an answer. */
        private boolean tryOne(T candidate, String host) {
            if (previous != null) {
                result.switches++;
                hooks.switching(previous, candidate, result.lastError);
            }
            result.attempted++;
            if (!host.isEmpty()) hostsTried.add(host);
            long startedAt = opt.clock.getAsLong();
            boolean empty = false;
            NetworkFailure.Kind kind;
            try {
                String out = attempt.call(candidate,
                        timeoutStreak >= DEGRADED_AFTER ? DEGRADED_FIRST_BYTE_MS : FIRST_BYTE_MS);
                if (out != null && !out.trim().isEmpty()) {
                    result.text = out.trim();
                    result.candidate = candidate;
                    if (!host.isEmpty()) opt.health.clear(host);
                    return true;
                }
                result.lastError = "Empty response";
                kind = NetworkFailure.Kind.UNKNOWN;
                empty = true;
            } catch (Exception failure) {
                if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
                kind = NetworkFailure.classify(failure);
                result.lastError = failure.getMessage() == null ? "Network error" : failure.getMessage();
                if (kind == NetworkFailure.Kind.STOPPED || cancelled()) {
                    stop();
                    return false;
                }
            }
            result.lastKind = kind;
            Integer seen = result.kinds.get(kind);
            result.kinds.put(kind, seen == null ? 1 : seen + 1);
            hooks.failed(candidate, result.lastError);
            previous = candidate;
            timeoutStreak = kind == NetworkFailure.Kind.TIMEOUT ? timeoutStreak + 1 : 0;
            penalize(host, kind);
            long took = opt.clock.getAsLong() - startedAt;
            boolean transientFailure = empty || kind == NetworkFailure.Kind.CONNECTION
                    || kind == NetworkFailure.Kind.SERVER;
            if (transientFailure && took < FAST_FAILURE_MS) retryable.add(candidate);
            return false;
        }

        private void penalize(String host, NetworkFailure.Kind kind) {
            if (host.isEmpty()) return;
            switch (kind) {
                case DNS:
                    // The host name does not resolve: skip its siblings now and for a while.
                    opt.health.block(host, RelayHealth.DNS_BLOCK_MS);
                    dnsFailed.add(host);
                    runBlocked.add(host);
                    break;
                case TLS:
                    runBlocked.add(host);
                    break;
                case CONNECTION:
                case TIMEOUT:
                    Integer count = strikes.get(host);
                    int next = count == null ? 1 : count + 1;
                    strikes.put(host, next);
                    boolean degraded = kind == NetworkFailure.Kind.TIMEOUT && timeoutStreak >= DEGRADED_AFTER;
                    if (next >= (degraded ? 1 : HOST_STRIKES)) struck.add(host);
                    break;
                default:
                    break;
            }
        }

        /**
         * When every host that was tried failed DNS, the device resolver (or the
         * connection itself) is broken — not the providers. Blacklisting them all
         * would keep the app offline for minutes after the network returns.
         */
        private void forgiveDeviceWideDns() {
            if (result.text != null || dnsFailed.isEmpty() || !dnsFailed.containsAll(hostsTried)) return;
            for (String host : dnsFailed) opt.health.clear(host);
            result.deviceDns = true;
        }

        private boolean unreachable(String host) {
            return !host.isEmpty() && (runBlocked.contains(host) || struck.contains(host)
                    || opt.health.blocked(host));
        }

        private String hostOf(T candidate) {
            String host = opt.host.apply(candidate);
            return host == null ? "" : host.trim().toLowerCase(Locale.ROOT);
        }

        private boolean cancelled() {
            return opt.cancelled.getAsBoolean() || Thread.currentThread().isInterrupted();
        }

        private boolean pause(long waitMs) {
            long remaining = waitMs;
            while (remaining > 0) {
                if (cancelled()) return false;
                long slice = Math.min(200L, remaining);
                try {
                    opt.sleeper.sleep(slice);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return false;
                }
                remaining -= slice;
            }
            return !cancelled();
        }

        private Result<T> stop() {
            stopped = true;
            result.lastError = "GENERATION_STOPPED";
            result.lastKind = NetworkFailure.Kind.STOPPED;
            return result;
        }
    }

    static boolean transientError(String error) {
        if (error == null) return true;
        String s = error.toLowerCase(Locale.ROOT);
        for (String marker : new String[]{"429", "402", "500", "502", "503", "504", "408", "401", "403", "404", "rate", "limit", "quota", "freeusagelimit", "overloaded", "busy", "timeout", "timed out", "capacity", "exceeded", "credit", "billing", "reset", "connection", "eof", "empty", "deadline", "stalled", "المجاني", "مفتاح", "الحد"}) {
            if (s.contains(marker)) return true;
        }
        return false;
    }
}
