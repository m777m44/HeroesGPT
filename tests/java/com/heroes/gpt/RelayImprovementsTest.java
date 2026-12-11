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

        RelayPolicy.Hooks<String> hooks = RelayTestSupport.quietHooks();
        RelayPolicy.Result<String> shortResult = RelayPolicy.run(Arrays.asList("a/1"),
                new RelayTestSupport().options(), (s, firstByteMs) -> "ن", hooks);
        check("ن".equals(shortResult.text), "one character is a valid response");

        // A provider that used up a lot of time no longer ends the relay: the next one is still tried.
        RelayTestSupport t = new RelayTestSupport();
        int[] attempts = {0};
        RelayPolicy.Result<String> failed = RelayPolicy.run(Arrays.asList("a/1", "b/1"), t.options(), (s, firstByteMs) -> {
            attempts[0]++;
            t.now[0] += 120_000L;
            throw new java.net.UnknownHostException("secret.example");
        }, hooks);
        // v32: the first provider is retried three times; the second failure of the same kind
        // makes the network the suspect, so that one is tried once.
        check(attempts[0] == 5 && failed.attempted == 5 && failed.sameProviderRetries == 3 && !failed.limited
                && failed.mainKind() == NetworkFailure.Kind.DNS, "all candidates tried and classified: " + attempts[0]);

        String explanation = RelayFailureMessage.format(failed.attempted, failed.total, failed.skipped,
                failed.limited, failed.mainKind(), true);
        check(!explanation.contains("secret.example") && explanation.contains("DNS"), "safe actionable message");
        check(explanation.contains("كل المزوّدات المتاحة") && !explanation.contains("قبل تجربة كل البدائل"),
                "message states that every provider was tried: " + explanation);
        String english = RelayFailureMessage.format(7, 9, 2, false, NetworkFailure.Kind.TIMEOUT, false);
        check(english.contains("every available provider") && english.contains("7 attempts")
                && english.contains("2 skipped"), "english summary: " + english);
        String capped = RelayFailureMessage.format(4, 30, 0, true, NetworkFailure.Kind.QUOTA, true);
        check(capped.contains("4") && capped.contains("30") && !capped.contains("كل المزوّدات المتاحة"),
                "a capped stage does not claim that everything was tried");
        String offline = RelayFailureMessage.format(0, 12, 0, false, NetworkFailure.Kind.OFFLINE, true);
        check(offline.contains("لا يوجد اتصال بالإنترنت") && !offline.contains("0"), "offline is reported as offline");

        // Cut-off build answers are continued instead of discarded.
        check(PartialAnswer.salvage(null) == null && PartialAnswer.salvage("شرح قصير بدون كود") == null, "nothing to salvage");
        check(PartialAnswer.salvage("```html index.html\n<p>short</p>") == null, "too little code is not salvaged");
        StringBuilder big = new StringBuilder("ملخص\n```html index.html\n");
        for (int i = 0; i < 200; i++) big.append("<div class='row'>line ").append(i).append("</div>\n");
        String cut = PartialAnswer.salvage(big.toString());
        check(cut != null && cut.endsWith("\n```"), "open fence is closed");
        check(CodeArtifacts.parse(cut, "t").artifacts.size() == 1, "salvaged answer parses into a file");
        String complete = big + "```\nتم.";
        check(complete.equals(PartialAnswer.salvage(complete)), "balanced fences are left alone");
        System.out.println("Relay improvements tests passed");
    }
}
