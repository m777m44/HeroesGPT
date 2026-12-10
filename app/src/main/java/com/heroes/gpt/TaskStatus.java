package com.heroes.gpt;

/** Texts of the background task notification (no Android classes, unit tested). */
final class TaskStatus {

    static final int MAX_STATUS = 120;

    private TaskStatus() {}

    /** One clean line that fits a notification. */
    static String clip(String s) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > MAX_STATUS ? t.substring(0, MAX_STATUS - 1) + "…" : t;
    }

    static String title(boolean ar, boolean running) {
        if (!running) return ar ? "HEROES AGENTS · جارٍ الإيقاف…" : "HEROES AGENTS · stopping…";
        return ar ? "HEROES AGENTS يعمل على طلبك…" : "HEROES AGENTS is working on your request…";
    }

    static String defaultStatus(boolean ar) {
        return ar ? "يستمر العمل حتى لو أغلقت التطبيق أو قفلت الشاشة." : "Work continues if you leave the app or lock the screen.";
    }

    static String doneTitle(boolean ar, boolean ok, boolean stopped) {
        if (stopped) return ar ? "⏹ توقّفت المهمة" : "⏹ Task stopped";
        if (ok) return ar ? "✅ اكتملت المهمة بنجاح" : "✅ Task completed successfully";
        return ar ? "⚠️ انتهت المهمة مع مشكلة" : "⚠️ Task ended with a problem";
    }

    static String doneText(boolean ar) {
        return ar ? "اضغط لفتح المحادثة ورؤية النتيجة." : "Tap to open the chat and see the result.";
    }

    /** Label of the notification action that cancels the task. */
    static String stopLabel(boolean ar) {
        return ar ? "إغلاق" : "Stop";
    }

    static String elapsed(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        String two = (sec < 10 ? "0" : "") + sec;
        return h > 0 ? h + ":" + (m < 10 ? "0" : "") + m + ":" + two : m + ":" + two;
    }
}
