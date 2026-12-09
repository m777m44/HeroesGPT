package com.heroes.gpt;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class RelayOptionalFallbackTest {
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        int[] calls = {0};
        check(RelayOptionalFallback.run(false, () -> false, () -> { calls[0]++; return "unused"; }) == null
                && calls[0] == 0, "no possible session skips optional route");
        RelayPolicy.Hooks<String> hooks = new RelayPolicy.Hooks<String>() {
            public void switching(String from, String to, String error) { }
            public void failed(String candidate, String error) { }
        };
        RelayPolicy.Result<String> relay = RelayPolicy.run(Arrays.asList("one", "two"), 0, () -> 0, () -> false,
                candidate -> { throw new java.net.UnknownHostException("private.example"); }, hooks);
        String optional = RelayOptionalFallback.run(true, () -> false, () -> {
            throw new Exception("Puter silent fallback: not_signed_in");
        });
        check(optional == null && relay.attempted == 2 && relay.lastKind == NetworkFailure.Kind.DNS,
                "invalid Puter session cannot hide the real relay failure");
        String message = RelayFailureMessage.format(relay.attempted, relay.budgetExhausted, relay.lastKind, true);
        check(message.contains("DNS") && !message.contains("Puter") && !message.contains("private.example"),
                "user-facing failure is actionable and sanitized");
        check("ن".equals(RelayOptionalFallback.run(true, () -> false, () -> " ن ")), "short optional success");
        check(RelayOptionalFallback.run(true, () -> false, () -> " ") == null, "empty is not success");
        try {
            RelayOptionalFallback.run(true, () -> false, () -> { throw new Exception("GENERATION_STOPPED"); });
            throw new AssertionError("stop swallowed");
        } catch (Exception e) { check("GENERATION_STOPPED".equals(e.getMessage()), "stop propagated"); }
        try {
            RelayOptionalFallback.run(true, () -> true, () -> { throw new AssertionError("cancelled call"); });
            throw new AssertionError("cancel ignored");
        } catch (Exception e) { check("GENERATION_STOPPED".equals(e.getMessage()), "no fallback after cancel"); }
        List<String> candidates = new ArrayList<>();
        for (int i = 0; i < 10; i++) candidates.add("provider" + i);
        RelayPolicy.Result<String> late = RelayPolicy.run(candidates, 0, () -> 0, () -> false,
                candidate -> { if (!candidate.equals("provider9")) throw new Exception("HTTP 429"); return "ok"; }, hooks);
        check("ok".equals(late.text) && late.attempted == 10, "builder can reach eligible models beyond seven");
        System.out.println("Optional relay fallback tests passed");
    }
}
