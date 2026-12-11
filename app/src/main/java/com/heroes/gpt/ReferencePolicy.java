package com.heroes.gpt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Preference and selection policy for offline reference documents, not native tools. */
final class ReferencePolicy {
    private ReferencePolicy() { }
    static Set<String> disabled(String stored) {
        Set<String> out = new LinkedHashSet<>();
        if (stored == null || stored.isEmpty()) return out;
        for (String s : stored.split(",")) {
            if (s.matches("[A-Za-z0-9_-]{1,100}")) out.add(s);
        }
        return out;
    }
    static String encode(Collection<String> names) {
        if (names == null) return "";
        List<String> sorted = new ArrayList<>();
        for (String s : names) if (s != null && s.matches("[A-Za-z0-9_-]{1,100}")) sorted.add(s);
        Collections.sort(sorted);
        return String.join(",", new LinkedHashSet<>(sorted));
    }
    static List<String> matching(String goal, List<String> candidates, Set<String> off, int limit) {
        List<String> enabled = new ArrayList<>();
        for (String s : candidates) if (s != null && (off == null || !off.contains(s))) enabled.add(s);
        return SkillRank.match(goal, enabled, limit);
    }
}
