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
            for (String w : words) if (w.length() >= 4 && n.contains(w)) score++;
            if (score == 0) continue;
            int at = 0; while (at < scores.size() && scores.get(at) >= score) at++;
            if (at < limit) { result.add(at, name); scores.add(at, score); }
            if (result.size() > limit) { result.remove(limit); scores.remove(limit); }
        }
        return result;
    }
}
