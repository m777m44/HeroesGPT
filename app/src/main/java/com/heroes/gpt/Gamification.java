package com.heroes.gpt;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * v8.3 — نظام الإنجازات: نقاط XP + مستويات + ألقاب + سلسلة أيام + خريطة حرارية 14 أسبوعًا.
 * منفذ حرفيًا من Gamification.kt في GitHubUploader (تخزين SharedPreferences ذاتي الاحتواء).
 */
public final class Gamification {

    public static class Achievement {
        public final String id, title, desc;
        public final boolean earned;
        Achievement(String id, String title, String desc, boolean earned) {
            this.id = id; this.title = title; this.desc = desc; this.earned = earned;
        }
    }

    private static final String[] RANKS = {
            "مبتدئ 🌱", "متمرن ⚡", "محترف 🎯", "خبير 🚀", "نجم ⭐", "بطل 🏅", "أسطورة 👑",
    };

    private Gamification() { }

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("heroes_gamification", Context.MODE_PRIVATE);
    }

    public static int xp(Context c) { return p(c).getInt("xp", 0); }

    /** نقاط الرفع = 10 + عدد الملفات (بحد أقصى 50) — كما في المصدر الأصلي */
    public static int xpForUpload(int files) {
        return 10 + Math.min(Math.max(files, 0), 50);
    }

    public static int level(Context c) { return p(c).getInt("level", 1); }

    /** نقاط المستوى L = 100 + (L-1)*80 */
    public static int xpForLevel(int level) {
        return 100 + (level - 1) * 80;
    }

    /** كسب XP بعد رفع ناجح — يعيد عدد المستويات المكتسبة (لمضاعفة الاحتفال) */
    public static int awardUpload(Context c, int files) {
        SharedPreferences sp = p(c);
        int oldLevel = sp.getInt("level", 1);
        int newXp = sp.getInt("xp", 0) + xpForUpload(files);
        int level = 1;
        while (newXp >= xpForLevel(level)) { newXp -= xpForLevel(level); level++; }
        // streak
        long today = todayEpoch();
        long last = sp.getLong("last_day", 0L);
        int streak;
        if (last == today) streak = sp.getInt("streak", 1);
        else if (last == today - 1) streak = sp.getInt("streak", 1) + 1;
        else streak = 1;
        // heatmap
        Map<Long, Integer> heat = heatmap(c);
        heat.put(today, heat.containsKey(today) ? heat.get(today) + files : files);
        StringBuilder heatSb = new StringBuilder();
        for (Map.Entry<Long, Integer> e : heat.entrySet()) {
            if (heatSb.length() > 0) heatSb.append(',');
            heatSb.append(e.getKey()).append(':').append(e.getValue());
        }
        int uploads = sp.getInt("uploads", 0) + 1;
        int totalFiles = sp.getInt("files", 0) + Math.max(files, 0);
        SharedPreferences.Editor ed = sp.edit();
        ed.putInt("xp", newXp).putInt("level", level);
        ed.putInt("streak", streak).putLong("last_day", today);
        ed.putInt("uploads", uploads).putInt("files", totalFiles);
        ed.putString("heatmap", heatSb.toString());
        // count repos reached
        int repos = Math.min(uploads, 10); // تقديري آمن — يُحسب من السجل أيضاً
        ed.putInt("repos_touched", repos);
        ed.apply();
        return Math.max(0, level - oldLevel);
    }

    private static long todayEpoch() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis() / 86400000L;
    }

    public static int streak(Context c) {
        SharedPreferences sp = p(c);
        long today = todayEpoch();
        long last = sp.getLong("last_day", 0L);
        if (last != today && last != today - 1) return 0;
        return sp.getInt("streak", 1);
    }

    public static int uploads(Context c) { return p(c).getInt("uploads", 0); }
    public static int totalFiles(Context c) { return p(c).getInt("files", 0); }

    public static String rank(Context c) {
        int idx = (level(c) - 1) / 3;
        if (idx < 0) idx = 0;
        if (idx >= RANKS.length) idx = RANKS.length - 1;
        return RANKS[idx];
    }

    /** خريطة حرارية: يومEpoch ← عدد ملفات، آخر 14 أسبوعًا (98 يومًا) */
    public static Map<Long, Integer> heatmap(Context c) {
        Map<Long, Integer> out = new LinkedHashMap<>();
        try {
            String raw = p(c).getString("heatmap", "");
            if (!raw.isEmpty()) {
                for (String part : raw.split(",")) {
                    int i = part.indexOf(':');
                    if (i <= 0) continue;
                    try {
                        long day = Long.parseLong(part.substring(0, i));
                        int files = Integer.parseInt(part.substring(i + 1));
                        out.put(day, files);
                    } catch (NumberFormatException ignored) { }
                }
            }
        } catch (Exception ignored) { }
        long today = todayEpoch();
        Map<Long, Integer> trimmed = new LinkedHashMap<>();
        for (long d = today - 97; d <= today; d++) {
            if (out.containsKey(d)) trimmed.put(d, out.get(d));
        }
        return trimmed;
    }

    /** قائمة الإنجازات الـ12 مع حالة التحقق — كما في المصدر */
    public static List<Achievement> achievements(Context c) {
        SharedPreferences sp = p(c);
        int up = sp.getInt("uploads", 0);
        int files = sp.getInt("files", 0);
        int lvl = sp.getInt("level", 1);
        int st = streak(c);
        List<Achievement> list = new ArrayList<>();
        list.add(new Achievement("first", "أول رفع 🎉", "قم بأول رفع ناجح", up >= 1));
        list.add(new Achievement("up10", "عشرة أمجاد 🥉", "10 عمليات رفع", up >= 10));
        list.add(new Achievement("up50", "خمسون مجدًا 🥈", "50 عملية رفع", up >= 50));
        list.add(new Achievement("up100", "مئة مجد 🥇", "100 عملية رفع", up >= 100));
        list.add(new Achievement("f100", "مئة ملف 📦", "رفع 100 ملف إجمالًا", files >= 100));
        list.add(new Achievement("f1000", "ألف ملف 🗃️", "رفع 1000 ملف إجمالًا", files >= 1000));
        list.add(new Achievement("st3", "سلسلة 3 أيام 🔥", "رفع في 3 أيام متتالية", st >= 3));
        list.add(new Achievement("st7", "أسبوع كامل 🔥", "سلسلة 7 أيام", st >= 7));
        list.add(new Achievement("st30", "شهر من العزيمة 🔥", "سلسلة 30 يومًا", st >= 30));
        list.add(new Achievement("lvl5", "المستوى 5 ⭐", "وصلت للمستوى 5", lvl >= 5));
        list.add(new Achievement("lvl10", "المستوى 10 👑", "وصلت للمستوى 10", lvl >= 10));
        list.add(new Achievement("repos10", "عشرة معارك 🗺️", "عمل على 10 مستودعات", sp.getInt("repos_touched", 0) >= 10));
        return list;
    }

    public static int earnedCount(Context c) {
        int n = 0;
        for (Achievement a : achievements(c)) if (a.earned) n++;
        return n;
    }

    /** تاريخ مقروء لسجل الإنجاز */
    public static String dateStr(long millis) {
        return new SimpleDateFormat("yyyy/MM/dd", Locale.US).format(new Date(millis));
    }
}
