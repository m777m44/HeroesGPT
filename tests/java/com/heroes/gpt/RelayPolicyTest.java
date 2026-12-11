package com.heroes.gpt;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class RelayPolicyTest {
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }

    public static void main(String[] args) {
        check(RelayPolicy.transientError("HTTP 429 Too Many Requests"), "HTTP rate limit");
        check(RelayPolicy.transientError("OpenCode Zen: تم بلوغ الحد اليومي"), "Arabic quota");
        check(RelayPolicy.transientError("insufficient_quota"), "quota body");
        check(!RelayPolicy.transientError("invalid request format"), "non-transient classification");
        check(RelayPolicy.attempts(0, 50) == 50, "all eligible candidates");
        check(RelayPolicy.attempts(6, 50) == 6, "bounded agent stage");
        check(RelayPolicy.backoffMs(1) == 1500 && RelayPolicy.backoffMs(2) == 3000
                && RelayPolicy.backoffMs(3) == 6000 && RelayPolicy.backoffMs(4) == 12000
                && RelayPolicy.backoffMs(9) == 12000, "exponential backoff with a cap");
        check(RelayPolicy.FIRST_BYTE_MS >= 30_000 && RelayPolicy.FIRST_BYTE_MS <= 60_000,
                "each provider gets 30-60 s to answer");

        orderedFallback();
        cancellation();
        slowProviderDoesNotEndTheRelay();
        everyProviderIsTriedBeforeFailing();
        dnsFailureBlacklistsTheHostForTheSession();
        blacklistNeverPreventsARealAttempt();
        deviceWideDnsFailureIsNotBlamedOnProviders();
        fastNetworkFailureIsRetriedWithBackoff();
        quotaIsNotRetried();
        repeatedlyFailingHostIsSkipped();
        deadNetworkShortensTheRemainingAttempts();
        attemptCapAndStageBudget();
        stopDuringBackoff();
        dominantFailureIsReported();
        System.out.println("Relay policy tests passed");
    }

    private static void orderedFallback() {
        RelayTestSupport t = new RelayTestSupport();
        List<String> candidates = Arrays.asList("opencode/a", "kilo/a", "cloudflare/a");
        List<String> tried = new ArrayList<>();
        List<String> switches = new ArrayList<>();
        RelayPolicy.Result<String> result = RelayPolicy.run(candidates, t.options(),
            (candidate, firstByteMs) -> {
                tried.add(candidate);
                if (!candidate.equals("cloudflare/a")) throw new Exception("HTTP 429 quota");
                return "success";
            },
            new RelayPolicy.Hooks<String>() {
                public void switching(String from, String to, String error) { switches.add(from + ">" + to); }
                public void failed(String candidate, String error) { }
            });
        check("success".equals(result.text) && "cloudflare/a".equals(result.candidate), "429 switches to next working model");
        check(tried.equals(candidates) && switches.size() == 2 && result.switches == 2, "ordered fallback");
    }

    private static void cancellation() {
        RelayTestSupport t = new RelayTestSupport();
        t.cancelled = true;
        RelayPolicy.Result<String> cancelled = RelayPolicy.run(Arrays.asList("a/1", "b/1"), t.options(),
            (candidate, firstByteMs) -> { throw new AssertionError("cancelled call"); }, RelayTestSupport.quietHooks());
        check("GENERATION_STOPPED".equals(cancelled.lastError) && cancelled.attempted == 0, "cancellation propagated");

        RelayTestSupport u = new RelayTestSupport();
        RelayPolicy.Result<String> stopped = RelayPolicy.run(Arrays.asList("a/1", "b/1"), u.options(),
            (candidate, firstByteMs) -> { throw new java.io.IOException("GENERATION_STOPPED"); }, RelayTestSupport.quietHooks());
        check("GENERATION_STOPPED".equals(stopped.lastError) && stopped.attempted == 1
                && stopped.lastKind == NetworkFailure.Kind.STOPPED, "a stopped attempt ends the relay");
    }

    /** The reported bug: one provider used up a global budget and the relay gave up after "1 provider". */
    private static void slowProviderDoesNotEndTheRelay() {
        RelayTestSupport t = new RelayTestSupport();
        RelayPolicy.Result<String> result = RelayPolicy.run(Arrays.asList("kilo/a", "opencode/a", "glm/a"), t.options(),
            (candidate, firstByteMs) -> {
                if (candidate.equals("kilo/a")) {
                    t.now[0] += 10 * 60_000L; // far beyond the old 120 s budget
                    throw new SocketTimeoutException("Provider did not answer before the attempt deadline (timeout)");
                }
                return "built";
            }, RelayTestSupport.quietHooks());
        // v32: the slow provider gets its three retries (1 s, 2 s, 4 s), then the relay moves on.
        check("built".equals(result.text) && "opencode/a".equals(result.candidate) && result.attempted == 5,
                "a slow first provider must not stop the relay, attempted " + result.attempted);
        check(t.slept() == 1000 + 2000 + 4000 && result.sameProviderRetries == 3,
                "three retries with 1 s, 2 s and 4 s pauses, slept " + t.slept());
        check(t.health.blocked("kilo") && result.blacklisted == 1 && result.switches == 1,
                "a provider that failed every retry is set aside for the session");
    }

    private static void everyProviderIsTriedBeforeFailing() {
        RelayTestSupport t = new RelayTestSupport();
        List<String> candidates = Arrays.asList("kilo/a", "opencode/a", "glm/a", "pollinations/a", "llm7/a");
        List<String> tried = new ArrayList<>();
        RelayPolicy.Result<String> result = RelayPolicy.run(candidates, t.options(),
            (candidate, firstByteMs) -> {
                tried.add(candidate);
                t.now[0] += 70_000L;
                throw new Exception("HTTP 503 Service Unavailable");
            }, RelayTestSupport.quietHooks());
        check(result.text == null && tried.equals(candidates), "all providers tried in order");
        check(result.attempted == 5 && result.total == 5 && !result.limited && result.skipped == 0,
                "failure is only reported after the whole chain");
        check(t.sleeps.isEmpty(), "slow failures are not retried again");
    }

    private static void dnsFailureBlacklistsTheHostForTheSession() {
        RelayTestSupport t = new RelayTestSupport();
        List<String> candidates = Arrays.asList("dead/a", "dead/b", "live/a");
        List<String> tried = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        RelayPolicy.Hooks<String> hooks = new RelayPolicy.Hooks<String>() {
            public void switching(String from, String to, String error) { }
            public void failed(String candidate, String error) { }
            public void skipped(String candidate, String host) { skipped.add(candidate); }
        };
        RelayPolicy.Attempt<String> attempt = (candidate, firstByteMs) -> {
            tried.add(candidate);
            if (candidate.startsWith("dead/")) throw new UnknownHostException("dead.example");
            return "ok";
        };
        RelayPolicy.Result<String> first = RelayPolicy.run(candidates, t.options(), attempt, hooks);
        // v32: the unresolvable provider is retried three times before its sibling is skipped.
        check("ok".equals(first.text) && tried.equals(Arrays.asList("dead/a", "dead/a", "dead/a", "dead/a", "live/a")),
                "sibling on a dead host is skipped: " + tried);
        check(first.sameProviderRetries == 3 && first.blacklisted == 1 && t.slept() == 7000,
                "three retries, then the session blacklist");
        check(skipped.equals(Arrays.asList("dead/b")) && first.skipped == 1, "skip is reported");
        check(t.health.blocked("dead") && !t.health.blocked("live"), "host is blacklisted after a DNS failure");

        tried.clear();
        RelayPolicy.Result<String> second = RelayPolicy.run(candidates, t.options(), attempt, hooks);
        check("ok".equals(second.text) && tried.equals(Arrays.asList("live/a")) && second.skipped == 2,
                "blacklisted host is not called again in this session");

        t.now[0] += RelayHealth.DNS_BLOCK_MS + 1;
        check(t.health.blocked("dead"), "the session blacklist outlives the short DNS block");
        t.now[0] += RelayPolicy.SESSION_BLOCK_MS;
        tried.clear();
        RelayPolicy.run(candidates, t.options(), attempt, hooks);
        check(tried.get(0).equals("dead/a"), "blacklist expires on its own");
    }

    private static void blacklistNeverPreventsARealAttempt() {
        RelayTestSupport t = new RelayTestSupport();
        t.health.block("only", RelayHealth.DNS_BLOCK_MS);
        List<String> tried = new ArrayList<>();
        RelayPolicy.Result<String> result = RelayPolicy.run(Arrays.asList("only/a", "only/b"), t.options(),
            (candidate, firstByteMs) -> { tried.add(candidate); return "recovered"; }, RelayTestSupport.quietHooks());
        check("recovered".equals(result.text) && tried.equals(Arrays.asList("only/a")), "blacklisted host is probed when nothing else is left");
        check(!t.health.blocked("only") && result.attempted == 1, "a successful probe lifts the block");
    }

    private static void deviceWideDnsFailureIsNotBlamedOnProviders() {
        RelayTestSupport t = new RelayTestSupport();
        RelayPolicy.Result<String> result = RelayPolicy.run(Arrays.asList("a/1", "a/2", "b/1", "c/1"), t.options(),
            (candidate, firstByteMs) -> { throw new UnknownHostException("secret.example"); }, RelayTestSupport.quietHooks());
        // v32: the first host gets its three retries; after the second host fails the same way the
        // network is the suspect and the rest get one attempt each.
        check(result.text == null && result.attempted == 6 && result.sameProviderRetries == 3 && result.skipped == 1,
                "retries on the first host only, then one lookup per host: " + result.attempted);
        check(result.deviceDns && result.mainKind() == NetworkFailure.Kind.DNS, "device-wide DNS failure detected");
        check(t.health.blockedCount() == 0, "providers are not blacklisted when the device resolver is down");
    }

    private static void fastNetworkFailureIsRetriedWithBackoff() {
        RelayTestSupport t = new RelayTestSupport();
        int[] calls = {0};
        RelayPolicy.Result<String> result = RelayPolicy.run(Arrays.asList("flaky/a"), t.options(),
            (candidate, firstByteMs) -> {
                if (calls[0]++ < 2) throw new ConnectException("Connection reset");
                return "ok";
            }, RelayTestSupport.quietHooks());
        check("ok".equals(result.text) && calls[0] == 3 && result.retries == 2, "transient failure is retried");
        check(t.slept() == 1500 + 3000, "pauses grow exponentially: " + t.slept());
    }

    private static void quotaIsNotRetried() {
        RelayTestSupport t = new RelayTestSupport();
        int[] calls = {0};
        RelayPolicy.Result<String> result = RelayPolicy.run(Arrays.asList("a/1", "b/1", "c/1"), t.options(),
            (candidate, firstByteMs) -> { calls[0]++; throw new Exception("HTTP 429 rate limit"); }, RelayTestSupport.quietHooks());
        check(result.text == null && calls[0] == 3 && result.retries == 0 && t.sleeps.isEmpty(),
                "rate-limited providers are not hammered again");
        check(result.mainKind() == NetworkFailure.Kind.QUOTA, "quota reported");
    }

    private static void repeatedlyFailingHostIsSkipped() {
        RelayTestSupport t = new RelayTestSupport();
        List<String> tried = new ArrayList<>();
        RelayPolicy.Result<String> result = RelayPolicy.run(Arrays.asList("down/a", "down/b", "down/c", "up/a"), t.options(),
            (candidate, firstByteMs) -> {
                tried.add(candidate);
                if (candidate.startsWith("down/")) {
                    t.now[0] += 30_000L;
                    throw new ConnectException("Connection refused");
                }
                return "ok";
            }, RelayTestSupport.quietHooks());
        check("ok".equals(result.text) && tried.equals(Arrays.asList("down/a", "down/b", "up/a")),
                "third model on a host that refused twice is skipped");
    }

    private static void deadNetworkShortensTheRemainingAttempts() {
        RelayTestSupport t = new RelayTestSupport();
        List<Long> limits = new ArrayList<>();
        List<String> tried = new ArrayList<>();
        RelayPolicy.Result<String> result = RelayPolicy.run(
            Arrays.asList("a/1", "a/2", "b/1", "b/2", "c/1", "c/2", "d/1"), t.options(),
            (candidate, firstByteMs) -> {
                tried.add(candidate);
                limits.add(firstByteMs);
                t.now[0] += firstByteMs;
                throw new SocketTimeoutException("timeout");
            }, RelayTestSupport.quietHooks());
        check(result.text == null && result.mainKind() == NetworkFailure.Kind.TIMEOUT, "timeouts reported");
        // v32: the first provider gets three short retries; from the second silent provider on the
        // network is the suspect: no more retries, one probe per host, the short deadline.
        check(tried.equals(Arrays.asList("a/1", "a/1", "a/1", "a/1", "b/1", "c/1", "d/1")),
                "retries on the first provider, then one probe per remaining host: " + tried);
        check(limits.equals(Arrays.asList(RelayPolicy.FIRST_BYTE_MS, RelayPolicy.DEGRADED_FIRST_BYTE_MS,
                RelayPolicy.DEGRADED_FIRST_BYTE_MS, RelayPolicy.DEGRADED_FIRST_BYTE_MS,
                RelayPolicy.FIRST_BYTE_MS, RelayPolicy.DEGRADED_FIRST_BYTE_MS,
                RelayPolicy.DEGRADED_FIRST_BYTE_MS)), "retries and a suspect network use the shorter deadline: " + limits);
        check(t.now[0] <= 5 * 60_000L, "a dead network is diagnosed within minutes, not per model: " + t.now[0]);
        check(t.health.blockedCount() == 0 && result.blacklisted == 0,
                "nobody is blacklisted when no server answered at all");
    }

    private static void attemptCapAndStageBudget() {
        RelayTestSupport t = new RelayTestSupport();
        RelayPolicy.Options<String> capped = t.options();
        capped.requested = 2;
        int[] calls = {0};
        RelayPolicy.Result<String> result = RelayPolicy.run(Arrays.asList("a/1", "b/1", "c/1", "d/1"), capped,
            (candidate, firstByteMs) -> { calls[0]++; throw new Exception("HTTP 429"); }, RelayTestSupport.quietHooks());
        check(calls[0] == 2 && result.limited && result.total == 4, "optional stage honours its attempt cap");

        RelayTestSupport u = new RelayTestSupport();
        RelayPolicy.Options<String> budgeted = u.options();
        budgeted.budgetMs = 100_000L;
        calls[0] = 0;
        RelayPolicy.Result<String> late = RelayPolicy.run(Arrays.asList("a/1", "b/1", "c/1", "d/1"), budgeted,
            (candidate, firstByteMs) -> { calls[0]++; u.now[0] += 60_000L; throw new Exception("HTTP 500"); },
            RelayTestSupport.quietHooks());
        check(calls[0] == 2 && late.limited, "optional stage stops starting attempts after its budget");

        RelayTestSupport v = new RelayTestSupport();
        RelayPolicy.Options<String> first = v.options();
        first.budgetMs = 1L;
        v.now[0] = 0;
        RelayPolicy.Result<String> one = RelayPolicy.run(Arrays.asList("a/1"), first,
            (candidate, firstByteMs) -> "ok", RelayTestSupport.quietHooks());
        check("ok".equals(one.text), "a budget never prevents the first attempt");
    }

    private static void stopDuringBackoff() {
        RelayTestSupport t = new RelayTestSupport();
        RelayPolicy.Options<String> options = t.options();
        options.sleeper = ms -> { t.sleeps.add(ms); t.cancelled = true; };
        int[] calls = {0};
        RelayPolicy.Result<String> result = RelayPolicy.run(Arrays.asList("a/1"), options,
            (candidate, firstByteMs) -> { calls[0]++; throw new ConnectException("reset"); }, RelayTestSupport.quietHooks());
        check(calls[0] == 1 && "GENERATION_STOPPED".equals(result.lastError), "stop is honoured while waiting to retry");
    }

    private static void dominantFailureIsReported() {
        RelayTestSupport t = new RelayTestSupport();
        RelayPolicy.Result<String> result = RelayPolicy.run(Arrays.asList("a/1", "b/1", "c/1", "d/1"), t.options(),
            (candidate, firstByteMs) -> {
                t.now[0] += 30_000L;
                if (candidate.equals("d/1")) throw new Exception("HTTP 429");
                throw new SocketTimeoutException("timeout");
            }, RelayTestSupport.quietHooks());
        check(result.lastKind == NetworkFailure.Kind.QUOTA && result.mainKind() == NetworkFailure.Kind.TIMEOUT,
                "the most frequent failure drives the explanation");
    }
}
