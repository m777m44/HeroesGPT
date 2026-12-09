package com.heroes.gpt;

public final class RelayPolicyTest {
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        check(RelayPolicy.transientError("HTTP 429 Too Many Requests"), "HTTP rate limit");
        check(RelayPolicy.transientError("OpenCode Zen: تم بلوغ الحد اليومي"), "Arabic quota");
        check(RelayPolicy.transientError("insufficient_quota"), "quota body");
        check(!RelayPolicy.transientError("invalid request format"), "non-transient classification");
        check(RelayPolicy.attempts(0, 50) == 50, "all eligible candidates");
        check(RelayPolicy.attempts(6, 50) == 6, "bounded agent stage");
        check(RelayPolicy.canTry(0, 2, 0, false), "initial attempt");
        check(RelayPolicy.canTry(1, 2, 100, false), "next candidate after failure");
        check(!RelayPolicy.canTry(2, 2, 100, false), "no attempts beyond candidates");
        check(!RelayPolicy.canTry(1, 2, 100, true), "cancel stops fallback");
        check(!RelayPolicy.canTry(1, 2, RelayPolicy.BUDGET_MS, false), "budget stops fallback");
        System.out.println("Relay policy tests passed");
    }
}
