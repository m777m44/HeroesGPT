package com.heroes.gpt;

import java.util.List;

/** v40: the 10,000+ skill catalog, the Google Workspace Automations category and the workspace workflows. */
public final class V40LogicTest {
    private static int failures = 0;

    public static void main(String[] args) {
        sizeOverTenThousand();
        gworkspaceCategory();
        uniqueIds();
        workflowSelection();
        extraRowsWellFormed();

        if (failures > 0) { System.out.println("V40LogicTest: " + failures + " FAILURE(S)"); System.exit(1); }
        System.out.println("V40LogicTest passed: " + SkillCatalog.size() + " skills incl. "
                + SkillCatalog.inCategory(SkillCatalog.CAT_GWORKSPACE).size() + " Google Workspace Automations");
    }

    private static void sizeOverTenThousand() {
        check(SkillCatalog.size() >= 10_000, "catalog has at least 10,000 skills, got " + SkillCatalog.size());
    }

    private static void gworkspaceCategory() {
        String cat = SkillCatalog.CAT_GWORKSPACE;
        boolean known = false;
        for (String c : SkillCatalog.CATEGORIES) if (c.equals(cat)) known = true;
        check(known, "gworkspace is a display category");
        check(SkillCatalog.inCategory(cat).size() >= 8, "gworkspace has curated + generated skills");
        check(SkillCatalog.byId("gws-email-summary-to-drive") != null, "email-summary-to-drive workflow exists");
        check(SkillCatalog.byId("gws-signin-error-help") != null, "sign-in error help exists");
        check(!SkillCatalog.categoryTitle(cat, true).isEmpty(), "gworkspace has an Arabic title");
        check("Google Workspace Automations".equals(SkillCatalog.categoryTitle(cat, false)), "gworkspace English title");
    }

    private static void uniqueIds() {
        List<SkillCatalog.Skill> all = SkillCatalog.all();
        long unique = all.stream().map(s -> s.id).distinct().count();
        check(unique == all.size(), "all skill ids are unique");
    }

    private static void workflowSelection() {
        String prompt = "Summarize my unread emails and save the summary to my Drive";
        List<SkillCatalog.Skill> picked = SkillCatalog.autoSelect(prompt, null, 8);
        check(containsId(picked, "gws-email-summary-to-drive"), "email-summary workflow selected for the example prompt");
        List<SkillCatalog.Skill> calendar = SkillCatalog.autoSelect("what are my upcoming meetings", null, 8);
        check(containsId(calendar, "gws-calendar-brief"), "calendar brief selected for schedule questions");
    }

    private static void extraRowsWellFormed() {
        for (SkillCatalog.Skill s : SkillCatalog.all()) {
            if (!s.id.startsWith("gx-")) continue;
            check(!s.desc.isEmpty() && !s.category.isEmpty(), "generated row " + s.id + " is complete");
            return;
        }
        check(false, "generated rows are loaded");
    }

    private static boolean containsId(List<SkillCatalog.Skill> list, String id) {
        for (SkillCatalog.Skill s : list) if (s.id.equals(id)) return true;
        return false;
    }

    private static void check(boolean ok, String what) {
        if (!ok) { failures++; System.out.println("FAIL: " + what); }
    }
}
