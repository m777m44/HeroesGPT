package com.heroes.gpt;

import java.util.ArrayList;
import java.util.List;

/** Deterministic clock, sleeper and host mapping for relay tests (no real waiting). */
final class RelayTestSupport {
    final long[] now = {0};
    final List<Long> sleeps = new ArrayList<>();
    final RelayHealth health = new RelayHealth(() -> now[0]);
    boolean cancelled;

    /** Candidates are named "host/model", e.g. "kilo/a". */
    RelayPolicy.Options<String> options() {
        RelayPolicy.Options<String> o = new RelayPolicy.Options<>();
        o.host = candidate -> candidate.contains("/") ? candidate.substring(0, candidate.indexOf('/')) : candidate;
        o.health = health;
        o.clock = () -> now[0];
        o.cancelled = () -> cancelled;
        o.sleeper = ms -> { sleeps.add(ms); now[0] += ms; };
        return o;
    }

    long slept() {
        long total = 0;
        for (long ms : sleeps) total += ms;
        return total;
    }

    static RelayPolicy.Hooks<String> quietHooks() {
        return new RelayPolicy.Hooks<String>() {
            public void switching(String from, String to, String error) { }
            public void failed(String candidate, String error) { }
        };
    }
}
