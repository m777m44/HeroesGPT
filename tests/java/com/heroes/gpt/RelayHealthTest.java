package com.heroes.gpt;

public final class RelayHealthTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    public static void main(String[] args) {
        long[] now = {1_000};
        RelayHealth health = new RelayHealth(() -> now[0]);
        check(!health.blocked("api.kilo.ai") && health.blockedCount() == 0, "nothing blocked initially");
        health.block("API.Kilo.ai ", RelayHealth.DNS_BLOCK_MS);
        check(health.blocked("api.kilo.ai") && health.blocked(" Api.KILO.ai"), "host match ignores case and spaces");
        check(!health.blocked("ai-gateway.kilo.ai") && !health.blocked("opencode.ai"), "other hosts stay usable");
        check(health.blockedCount() == 1, "one blocked host");
        now[0] += RelayHealth.DNS_BLOCK_MS - 1;
        check(health.blocked("api.kilo.ai"), "still blocked just before expiry");
        now[0] += 1;
        check(!health.blocked("api.kilo.ai") && health.blockedCount() == 0, "block expires on its own");

        health.block("a.example", 10_000);
        health.block("b.example", 10_000);
        health.clear("A.example");
        check(!health.blocked("a.example") && health.blocked("b.example"), "clear lifts a single host");
        health.clearAll();
        check(health.blockedCount() == 0, "clearAll");
        health.block("", 10_000);
        health.block(null, 10_000);
        health.block("c.example", 0);
        check(health.blockedCount() == 0 && !health.blocked(null) && !health.blocked(""), "invalid input is ignored");
        check(RelayHealth.session() == RelayHealth.session(), "one blacklist per app session");
        check(RelayHealth.DNS_BLOCK_MS >= 60_000 && RelayHealth.DNS_BLOCK_MS <= 15 * 60_000, "temporary block");

        check("api.kilo.ai".equals(RelayHealth.hostOf("https://api.kilo.ai/api/gateway")), "https host");
        check("opencode.ai".equals(RelayHealth.hostOf("https://OpenCode.ai/zen/v1?x=1")), "lower-cased host");
        check("localhost".equals(RelayHealth.hostOf("http://localhost:8080/v1")), "port removed");
        check("example.com".equals(RelayHealth.hostOf("https://user:pass@example.com:443/path")), "credentials removed");
        check("playground.ai.cloudflare.com".equals(RelayHealth.hostOf("wss://playground.ai.cloudflare.com/agents/x")), "websocket url");
        check("text.pollinations.ai".equals(RelayHealth.hostOf("text.pollinations.ai/openai")), "missing scheme");
        check("::1".equals(RelayHealth.hostOf("http://[::1]:8080/v1")), "ipv6 literal");
        check("".equals(RelayHealth.hostOf(null)) && "".equals(RelayHealth.hostOf("  ")), "empty input");
        System.out.println("Relay health tests passed");
    }
}
