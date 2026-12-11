package com.heroes.gpt;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Small deterministic task-to-playbook selector; never invents skill names. */
final class SkillRank {
    private SkillRank() {}
    static List<String> match(String task, List<String> names, int limit) {
        String text = task == null ? "" : task.toLowerCase(Locale.ROOT);
        if (text.contains("تصميم") || text.contains("واجهة") || text.contains("موقع")) text += " design frontend web";
        if (text.contains("تطبيق")) text += " app mobile";
        if (text.contains("اختبار") || text.contains("فحص")) text += " testing test";
        if (text.contains("أمان") || text.contains("حماية")) text += " security";
        if (text.contains("نشر")) text += " deploy";
        String[] words = text.split("[^a-z0-9]+");
        List<String> result = new ArrayList<>();
        List<Integer> scores = new ArrayList<>();
        if (limit <= 0) return result;
        for (String name : names) {
            String n = name.toLowerCase(Locale.ROOT); int score = 0;
            for (String w : words) {
                if (w.length() >= 4 && n.contains(w)) score++;
                else if (shortTerm(w) && hasToken(n, w)) score++;
            }
            if (score == 0) continue;
            int at = 0; while (at < scores.size() && scores.get(at) >= score) at++;
            if (at < limit) { result.add(at, name); scores.add(at, score); }
            if (result.size() > limit) { result.remove(limit); scores.remove(limit); }
        }
        return result;
    }
    private static boolean shortTerm(String word) {
        return word.equals("web") || word.equals("app") || word.equals("api")
                || word.equals("sql") || word.equals("ui") || word.equals("ux")
                || word.equals("ai") || word.equals("js") || word.equals("go") || word.equals("db");
    }
    private static boolean hasToken(String name, String word) {
        for (String part : name.split("[^a-z0-9]+")) if (part.equals(word)) return true;
        return false;
    }
}
