package com.heroes.gpt;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Explains a failed run without rerunning scripts which may have side effects. */
final class SandboxDiagnostics {
    private static final Pattern MISSING_RELATIVE = Pattern.compile(
            "(?m)(?:^|[ :])((?:\\./)[A-Za-z0-9_.\\-/]+): (?:No such file or directory|not found)");
    private SandboxDiagnostics() { }

    static String explain(int exit, String output) {
        if (exit == 126) return explain126(output);
        if (exit != 127) return "";
        String text = output == null ? "" : output;
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder("exit=127: تعذّر العثور على أمر أو ملف مطلوب.");
        if (lower.contains("docker: command not found") || lower.contains("docker: not found")
                || lower.contains("docker-compose: command not found") || lower.contains("docker-compose: not found")) {
            result.append(" Docker غير متاح في PRoot على الهاتف. استخدم أوامر Alpine محلية بديلة إن كانت تؤدي المهمة، أو شغّل المشروع في بيئة تدعم Docker؛ لا يمكن استبدال الحاويات تلقائيًا بأمان.");
        }
        for (String agent : new String[]{"opencode", "claude", "codex", "antigravity", "grok", "copilot"}) {
            if (lower.contains(agent + ": not found") || lower.contains(agent + ": command not found")
                    || lower.contains("/" + agent) && lower.contains("not found")) {
                result.append(" الوكيل ").append(agent)
                        .append(" غير مثبّت بعد داخل لينكس: HEROES يثبّته تلقائيًا في التشغيل التالي، أو ثبّته من الإعدادات ← «وكلاء لينكس».");
                break;
            }
        }
        Matcher missing = MISSING_RELATIVE.matcher(text);
        if (missing.find()) {
            result.append(" الملف ").append(missing.group(1))
                    .append(" غير موجود أو تعذّر تشغيل مفسّره. أضفه إلى المشروع وتحقق من المسار والمفسّر؛ مجلد العمل هو /workspace.");
        } else if (!lower.contains("docker")) {
            result.append(" تحقق من اسم الأمر ومساره، أو ثبّت الحزمة المناسبة لـ Alpine.");
        }
        result.append(" لم يُعَد تشغيل السكربت تلقائيًا لتجنّب تكرار عملياته.");
        return result.toString();
    }

    /**
     * exit=126: the file could not be executed. Two distinct root causes:
     *  - a Wandbox/cloud container failure (OCI runtime / crun: clone) — server-side, transient;
     *  - a missing executable bit or interpreter permission locally — fixed by chmod +x.
     */
    static String explain126(String output) {
        String text = output == null ? "" : output;
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder("exit=126: تعذّر تنفيذ الملف.");
        if (lower.contains("oci runtime") || lower.contains("crun") || lower.contains("clone:")
                || lower.contains("resource temporarily unavailable")) {
            result.append(" السبب الجذري: فشل حاوية التنفيذ على السيرفر السحابي نفسه (OCI runtime / crun: clone — Resource temporarily unavailable) — السيرفر مثقل أو وصل لحد العمليات، وليس خطأ في كودك. أُعيدت المحاولة تلقائيًا بمترجم بديل؛ إن تكرر فانتظر قليلًا أو شغّل محليًا.");
            return result.toString();
        }
        if (lower.contains("permission denied") || lower.contains("not executable")) {
            result.append(" السبب الجذري: الملف فقد صلاحية التنفيذ (chmod +x) أو المفسّر غير مسموح له. الفريق يضبط الصلاحيات تلقائيًا قبل كل تشغيل؛ إن تكرر فشغّل الملف عبر المحاكي المحلي.");
            return result.toString();
        }
        result.append(" تحقق من سطر الشيبانغ (#!/…) وصلاحيات التنفيذ؛ الفريق يطبّق chmod 755 تلقائيًا قبل كل تشغيل.");
        return result.toString();
    }
}
