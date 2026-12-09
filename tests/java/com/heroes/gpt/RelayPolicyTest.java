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
        java.util.List<String> candidates = java.util.Arrays.asList("OpenCode", "Kilo", "Cloudflare");
        java.util.List<String> tried = new java.util.ArrayList<>();
        java.util.List<String> switches = new java.util.ArrayList<>();
        RelayPolicy.Result<String> result = RelayPolicy.run(candidates, 0, () -> 0, () -> false,
            candidate -> { tried.add(candidate); if (!candidate.equals("Cloudflare")) throw new Exception("HTTP 429 quota"); return "success"; },
            new RelayPolicy.Hooks<String>() {
                public void switching(String from, String to, String error) { switches.add(from + ">" + to); }
                public void failed(String candidate, String error) { }
            });
        check("success".equals(result.text) && "Cloudflare".equals(result.candidate), "429 switches to next working model");
        check(tried.equals(candidates) && switches.size() == 2, "ordered fallback");
        RelayPolicy.Result<String> cancelled = RelayPolicy.run(candidates, 0, () -> 0, () -> true,
            candidate -> { throw new AssertionError("cancelled call"); },
            new RelayPolicy.Hooks<String>() {
                public void switching(String from, String to, String error) { }
                public void failed(String candidate, String error) { }
            });
        check("GENERATION_STOPPED".equals(cancelled.lastError), "cancellation propagated");
        System.out.println("Relay policy tests passed");
    }
}
