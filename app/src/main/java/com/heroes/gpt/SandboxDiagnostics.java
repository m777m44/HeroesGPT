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
                        .append(" غير موجود على PATH أو تعذّر تشغيل مفسّره؛ تحقق من التثبيت والسجل والاتصال. لا يُضمن توفر كل وكيل أو نجاح تثبيته.");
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

    /** exit=126 has several causes; report evidence without claiming an automatic fix. */
    static String explain126(String output) {
        String lower = (output == null ? "" : output).toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder("exit=126: تعذّر تنفيذ الأمر.");
        if (lower.contains("oci runtime") || lower.contains("crun"))
            result.append(" يشير السجل إلى فشل محتمل في حاوية المزود؛ تحقق من سجل الخدمة قبل إعادة المحاولة.");
        else if (lower.contains("permission denied") || lower.contains("not executable"))
            result.append(" تحقق من صلاحيات الملف والمفسّر ونظام الملفات. قد يكون القرص محمّلاً بخيار noexec؛ لا يكفي chmod دائماً.");
        else result.append(" تحقق من صلاحيات التنفيذ، وسطر المفسّر، ومعمارية الملف ونظام الملفات.");
        result.append(" لم يُعَد تشغيل الأمر تلقائياً لتجنب تكرار آثاره.");
        return result.toString();
    }
}
