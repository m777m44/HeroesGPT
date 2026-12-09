package com.heroes.gpt;

import java.util.Arrays;
import java.util.List;

public final class RelayImprovementsTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        List<String> order = RelayOrdering.diversify(Arrays.asList("a1", "a2", "b1", "b2", "c1"), s -> s.substring(0, 1));
        check(order.equals(Arrays.asList("a1", "b1", "c1", "a2", "b2")), "diverse stable ordering");
        int[] calls = {0};
        String output = StreamRetry.run(true, stream -> {
            calls[0]++;
            if (stream) throw new Exception("استجابة بث فارغة من /responses");
            return "نعم";
        }, () -> false);
        check(output.equals("نعم") && calls[0] == 2, "empty stream retries without streaming");
        check(StreamRetry.isCompatibilityFailure(new Exception("HTTP 400: streaming not supported")), "unsupported stream");
        check(!StreamRetry.isCompatibilityFailure(new Exception("429 quota: streaming not supported")), "quota is not compatibility");
        calls[0] = 0;
        try { StreamRetry.run(true, stream -> { calls[0]++; throw new Exception("empty stream"); }, () -> true); }
        catch (Exception expected) { }
        check(calls[0] == 1, "partial response or cancellation prevents duplicate call");
        RelayPolicy.Hooks<String> hooks = new RelayPolicy.Hooks<String>() {
            public void switching(String from, String to, String error) { }
            public void failed(String candidate, String error) { }
        };
        RelayPolicy.Result<String> shortResult = RelayPolicy.run(Arrays.asList("a"), 0, () -> 0, () -> false, s -> "ن", hooks);
        check("ن".equals(shortResult.text), "one character is a valid response");
        long[] elapsed = {0};
        RelayPolicy.Result<String> failed = RelayPolicy.run(Arrays.asList("a", "b"), 0, () -> elapsed[0], () -> false, s -> {
            elapsed[0] = RelayPolicy.BUDGET_MS;
            throw new java.net.UnknownHostException("secret.example");
        }, hooks);
        check(failed.attempted == 1 && failed.budgetExhausted && failed.lastKind == NetworkFailure.Kind.DNS, "deadline and classification");
        String explanation = RelayFailureMessage.format(failed.attempted, failed.budgetExhausted, failed.lastKind, true);
        check(!explanation.contains("secret.example") && explanation.contains("DNS"), "safe actionable message");
        System.out.println("Relay improvements tests passed");
    }
}
