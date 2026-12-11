package com.heroes.gpt;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class SkillRankTest {
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    public static void main(String[] args) {
        List<String> names = Arrays.asList("security-review", "frontend-design", "mobile-app", "testing-workflow");
        check(SkillRank.match("صمم واجهة تطبيق", names, 3).contains("frontend-design"), "Arabic design selection");
        check(SkillRank.match("اختبار", names, 1).equals(Collections.singletonList("testing-workflow")), "Arabic test selection");
        check(SkillRank.match("unrelated", names, 3).isEmpty(), "no fabricated skill");
        check(SkillRank.match("design", names, 0).isEmpty(), "zero limit");
        check(SkillRank.match("design security testing", names, 2).size() == 2, "result limit");
        System.out.println("Skill ranking tests passed");
    }
}
