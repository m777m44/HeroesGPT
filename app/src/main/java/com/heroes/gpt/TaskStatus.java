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

    /** Label of the notification action that brings the chat back to the front. */
    static String openLabel(boolean ar) {
        return ar ? "فتح" : "Open";
    }

    /** v32: status of a task that waits for the connection. */
    static String waitingForNetwork(boolean ar, long waitedMs) {
        String base = ar ? "📡 لا يوجد إنترنت · بانتظار عودة الاتصال" : "📡 No internet · waiting for the connection";
        long sec = Math.max(0, waitedMs / 1000);
        return sec < 5 ? base + "…" : base + " (" + (sec / 60) + ":" + (sec % 60 < 10 ? "0" : "") + (sec % 60) + ")";
    }

    static String networkIsBack(boolean ar) {
        return ar ? "📶 عاد الاتصال · متابعة المهمة" : "📶 Connection is back · continuing";
    }

    static String repeatingPass(boolean ar, int round, int rounds, long waitMs) {
        long sec = Math.max(1, waitMs / 1000);
        return ar
                ? "⏳ الشبكة غير مستقرة · إعادة تجربة كل المزوّدات بعد " + sec + " ث (جولة " + round + " من " + rounds + ")"
                : "⏳ Unstable network · trying every provider again in " + sec + " s (round " + round + " of " + rounds + ")";
    }

    static String networkBackTitle(boolean ar) {
        return ar ? "📶 عاد الاتصال بالإنترنت" : "📶 The internet connection is back";
    }

    static String networkBackText(boolean ar) {
        return ar ? "توقفت مهمة بسبب انقطاع الإنترنت. اضغط لفتح محادثتها ومتابعتها."
                : "A task stopped because the phone was offline. Tap to open its chat and continue.";
    }

    /** v31: title of the notice shown when the system ended the app in the middle of a task. */
    static String interruptedTitle(boolean ar) {
        return ar ? "⚠️ أوقف النظام المهمة" : "⚠️ The system stopped the task";
    }

    /** v31: body of that notice; {@code lastStatus} is the last step the task reported. */
    static String interruptedText(boolean ar, String lastStatus) {
        String last = clip(lastStatus);
        String base = ar ? "اضغط «متابعة» لإكمالها من حيث توقفت." : "Tap Resume to continue from where it stopped.";
        if (last.isEmpty()) return base;
        return (ar ? "آخر خطوة: " : "Last step: ") + last + "\n" + base;
    }

    static String resumeLabel(boolean ar) {
        return ar ? "متابعة" : "Resume";
    }

    /** v31: the message sent to the chat when the user resumes an interrupted task. */
    static String resumePrompt(boolean ar) {
        return ar
                ? "أوقف النظام التطبيق أثناء تنفيذ المهمة السابقة. أكمل المهمة من حيث توقفت دون إعادة ما اكتمل."
                : "The system closed the app while the previous task was running. Continue that task from where it stopped; do not redo what is already finished.";
    }

    static String elapsed(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        String two = (sec < 10 ? "0" : "") + sec;
        return h > 0 ? h + ":" + (m < 10 ? "0" : "") + m + ":" + two : m + ":" + two;
    }
}
