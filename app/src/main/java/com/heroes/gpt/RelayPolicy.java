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

    /**
     * v32: a provider whose name could not be resolved, or that timed out, is tried again up to
     * this many times before the relay moves on, with pauses of 1 s, 2 s and 4 s. A provider
     * that fails all of them is set aside for the rest of the session. Once two providers in a
     * row failed this way the network itself is suspect and the remaining providers get one
     * attempt each, so a dead network is noticed quickly (the caller then waits for it).
     */
    static final int SAME_PROVIDER_RETRIES = 3;
    static final long RETRY_BASE_MS = 1_000L;
    /** "For the session": the list lives in memory, so it ends with the app process at the latest. */
    static final long SESSION_BLOCK_MS = 12 * 60 * 60_000L;

    /**
     * v32: when a whole pass over the providers failed on the network (names not found, timeouts,
     * broken connections), the pass is repeated after a pause instead of ending the task.
     */
    static final int NETWORK_ROUNDS = 3;

    /** Pause before network round 1, 2, 3: 5 s, 15 s, 30 s. */
    static long roundPauseMs(int round) {
        return round <= 1 ? 5_000L : round == 2 ? 15_000L : 30_000L;
    }

    /**
     * @param kind       the dominant failure of the pass that just ended
     * @param roundsDone repeat passes already made
     * @param optional   the call is an optional stage (it is skipped, never waited for)
     */
    static boolean shouldRepeatPass(NetworkFailure.Kind kind, int roundsDone, boolean optional) {
        if (optional || roundsDone >= NETWORK_ROUNDS || kind == null) return false;
        return kind == NetworkFailure.Kind.DNS || kind == NetworkFailure.Kind.TIMEOUT
                || kind == NetworkFailure.Kind.CONNECTION || kind == NetworkFailure.Kind.OFFLINE;
    }

    /** 1 s, 2 s, 4 s. */
    static long retryDelayMs(int retry) {
        int shift = Math.max(0, Math.min(retry - 1, 6));
        return RETRY_BASE_MS << shift;
    }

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
        /** v32: the same provider is about to be tried again after {@code waitMs}. */
        default void retrying(T candidate, int retry, long waitMs) { }
        /** v32: the provider failed every retry and is set aside for the session. */
        default void blacklisted(T candidate, String host) { }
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
        /** v32: attempts that repeated the same provider after a DNS failure or a timeout. */
        int sameProviderRetries;
        /** v32: hosts set aside for the session in this run. */
        int blacklisted;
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
        /** v32: providers in a row whose name did not resolve. */
        private int dnsStreak;
        /** v32: hosts this run set aside for the session; forgiven when the whole network was down. */
        private final Set<String> sessionBlocked = new HashSet<>();
        /** v32: a host answered something (even an error): the network works. */
        private boolean anyServerAnswered;
        /** v32: candidates started in the first pass; the caller's cap counts these, not their retries. */
        private int candidatesTried;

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
                if (candidatesTried >= limit || (result.attempted > 0 && outOfBudget())) {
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
                if (tryWithRetries(candidate, host) || stopped) return result;
            }

            // Never report failure without a real attempt: if the blacklist covered
            // everything, try one candidate per blacklisted host anyway.
            if (result.attempted == 0 && !skipped.isEmpty()) {
                Set<String> seen = new HashSet<>();
                for (T candidate : skipped) {
                    if (cancelled()) return stop();
                    if (candidatesTried >= limit) break;
                    String host = hostOf(candidate);
                    if (!seen.add(host)) continue;
                    opt.health.clear(host);
                    result.skipped--;
                    candidatesTried++;
                    if (tryOne(candidate, host, false) || stopped) return result;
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
                    if (tryOne(candidate, hostOf(candidate), false) || stopped) return result;
                }
            }

            forgiveDeviceWideDns();
            forgiveDeviceWideOutage();
            if (cancelled()) return stop();
            return result;
        }

        /**
         * v32: one provider with its retries. Optional stages (those with an attempt cap or a
         * time limit) keep the single attempt: they are skipped rather than waited for.
         *
         * @return true when the candidate produced an answer
         */
        private boolean tryWithRetries(T candidate, String host) {
            candidatesTried++;
            if (tryOne(candidate, host, false)) return true;
            if (stopped || opt.requested > 0 || opt.budgetMs > 0) return false;
            for (int retry = 1; retry <= SAME_PROVIDER_RETRIES; retry++) {
                NetworkFailure.Kind kind = result.lastKind;
                if (kind != NetworkFailure.Kind.DNS && kind != NetworkFailure.Kind.TIMEOUT) return false;
                if (networkSuspect()) return false;
                long wait = retryDelayMs(retry);
                hooks.retrying(candidate, retry, wait);
                if (!pause(wait)) {
                    stop();
                    return false;
                }
                result.retries++;
                result.sameProviderRetries++;
                if (tryOne(candidate, host, true)) return true;
                if (stopped) return false;
            }
            NetworkFailure.Kind kind = result.lastKind;
            if (!host.isEmpty() && (kind == NetworkFailure.Kind.DNS || kind == NetworkFailure.Kind.TIMEOUT)) {
                opt.health.block(host, SESSION_BLOCK_MS);
                runBlocked.add(host);
                if (sessionBlocked.add(host)) {
                    result.blacklisted++;
                    hooks.blacklisted(candidate, host);
                }
            }
            return false;
        }

        /** Two providers in a row could not be resolved or timed out: the network is the suspect. */
        private boolean networkSuspect() {
            return timeoutStreak >= DEGRADED_AFTER || dnsStreak >= DEGRADED_AFTER;
        }

        /** @return true when the candidate produced an answer. */
        private boolean tryOne(T candidate, String host, boolean sameProvider) {
            if (previous != null && !sameProvider) {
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
                        sameProvider || timeoutStreak >= DEGRADED_AFTER ? DEGRADED_FIRST_BYTE_MS : FIRST_BYTE_MS);
                if (out != null && !out.trim().isEmpty()) {
                    result.text = out.trim();
                    result.candidate = candidate;
                    if (!host.isEmpty()) {
                        opt.health.clear(host);
                        runBlocked.remove(host);
                        struck.remove(host);
                        dnsFailed.remove(host);
                        strikes.remove(host);
                    }
                    return true;
                }
                anyServerAnswered = true;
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
            // A retry of the same provider does not count twice towards "the network is down".
            if (kind == NetworkFailure.Kind.TIMEOUT) {
                if (!sameProvider) timeoutStreak++;
            } else {
                timeoutStreak = 0;
            }
            if (kind == NetworkFailure.Kind.DNS) {
                if (!sameProvider) dnsStreak++;
            } else {
                dnsStreak = 0;
            }
            if (kind != NetworkFailure.Kind.DNS && kind != NetworkFailure.Kind.TIMEOUT
                    && kind != NetworkFailure.Kind.CONNECTION && kind != NetworkFailure.Kind.TLS) {
                anyServerAnswered = true;
            }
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

        /**
         * v32: when no server answered anything in this run, the hosts that were set aside for the
         * session are given back: the phone's connection failed, not those providers.
         */
        private void forgiveDeviceWideOutage() {
            if (result.text != null || anyServerAnswered || sessionBlocked.isEmpty()) return;
            for (String host : sessionBlocked) opt.health.clear(host);
            result.blacklisted = 0;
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
