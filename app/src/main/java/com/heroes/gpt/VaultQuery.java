package com.heroes.gpt;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** Ranks offline source paths using bounded task-specific terms. */
public final class VaultQuery {
    private VaultQuery() {}
    static Set<String> keywords(String prompt) {
        String s = prompt == null ? "" : prompt.toLowerCase(Locale.ROOT);
        if (s.contains("حاسب") || s.contains("حساب")) s += " calculator";
        if (s.contains("شطرنج")) s += " chess";
        if (s.contains("معرض")) s += " gallery";
        if (s.contains("ملاحظات")) s += " notes";
        Set<String> words = new LinkedHashSet<>();
        for (String word : s.split("[^a-z0-9]+")) {
            if (word.length() < 4 || word.length() > 28 || word.matches("build|create|make|application|project|android|please|using|complete|code|app|with|that|from|html|javascript|java|python|rust|file|files|gradle")) continue;
            words.add(word);
            if (words.size() == 12) break;
        }
        return words;
    }

    static int score(String path, Set<String> words) {
        if (path == null || words.isEmpty()) return 0;
        String p = path.toLowerCase(Locale.ROOT);
        if (!p.matches(".*\\.(html|css|js|java|kt|py|rs|c|cpp)$") || p.contains("/test")
                || p.contains("/node_modules/") || p.contains("/vendor/") || p.contains("/generated/")) return 0;
        int matches = 0;
        for (String word : words) if (p.contains(word)) matches++;
        if (matches == 0) return 0;
        return matches * 10 + (p.contains("/templates/") || p.contains("/examples/") ? 3 : 0)
                + (p.endsWith("index.html") || p.endsWith("app.js") ? 1 : 0);
    }

}
