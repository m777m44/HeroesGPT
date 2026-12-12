package com.heroes.gpt;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class ReferencePolicyTest {
    private static void check(boolean v, String m) { if (!v) throw new AssertionError(m); }
    public static void main(String[] args) {
        Set<String> off = ReferencePolicy.disabled("web-design,frontend-design,../bad,,bad id");
        check(off.size() == 2 && off.contains("web-design"), "only valid IDs parsed");
        String encoded = ReferencePolicy.encode(off);
        check(encoded.equals("frontend-design,web-design"), "deterministic persistence");
        check(ReferencePolicy.disabled(encoded).equals(off), "round trip");
        List<String> candidates = Arrays.asList("web-design", "web-app", "web-tests", "web-security");
        List<String> picked = ReferencePolicy.matching("web tests security", candidates,
                ReferencePolicy.disabled("web-design,web-app"), 2);
        check(picked.equals(Arrays.asList("web-tests", "web-security")), "disabled entries filtered before top-k");
        check(ReferencePolicy.matching("web", candidates, Collections.emptySet(), 0).isEmpty(), "zero bound");
        check(ReferencePolicy.matching("موقع", candidates, null, 1).size() == 1, "Arabic query maps to web");
        System.out.println("Reference policy tests passed");
    }
}
