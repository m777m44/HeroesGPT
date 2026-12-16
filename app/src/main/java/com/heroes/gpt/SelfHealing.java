package com.heroes.gpt;

import android.content.Context;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v43 — HEROES Self-Healing error-correction loop.
 * <p>
 * When a run/preview/build fails, the team does not stop. This loop:
 * <ol>
 *   <li><b>Analyzes</b> the error and produces a report: what happened, the root cause,
 *       and the exact file:line where it happened.</li>
 *   <li><b>Fixes</b> the code by asking the model for a corrected full version.</li>
 *   <li><b>Retests</b> through {@link UniversalRunner}. On repeated failure it re-reads the
 *       whole file end-to-end, excludes the verified-good parts, and hunts the hidden fault —
 *       up to {@code maxAttempts} rounds.</li>
 * </ol>
 * Only a run that exits 0 is reported as healed; the user never receives a "fixed" file that
 * was never executed.
 */
public final class SelfHealing {

    /** Callbacks for the async loop. */
    public interface Loop {
        void onProgress(String stageLine);
        void onDone(boolean healed, String report, String fixedCode, int attempts);
    }

    private SelfHealing() { }

    /** Runs the analyze → fix → retest loop on a background thread. */
    public static void heal(final Context c, final String fileName, final String ext,
                            final String code, final int maxAttempts, final Loop loop) {
        new Thread(() -> {
            String current = code == null ? "" : code;
            String report = "";
            int attempt = 0;
            boolean healed = false;
            while (attempt < Math.max(1, maxAttempts)) {
                attempt++;
                try {
                    if (loop != null) loop.onProgress("🩺 تحليل الخطأ — محاولة " + attempt + "/" + maxAttempts);
                    UniversalRunner.Result r = UniversalRunner.run(c.getApplicationContext(),
                            fileName, ext, current, "", null);
                    if (r.ok) {
                        healed = true;
                        report = "✅ الإصلاح الذاتي نجح بعد " + attempt + " محاولة — الكود يعمل الآن (exit=0).";
                        break;
                    }

                    String errText = (r.stderr == null ? "" : r.stderr)
                            + (r.stdout == null || r.stdout.isEmpty() ? "" : "\n[stdout]\n" + r.stdout);
                    if (WandboxCompat.isToolchainOrInfraError(r.exitCode, r.engine, r.stderr)) {
                        report = "⚠️ لم يُعدَّل الكود لأن المشكلة من بيئة التشغيل/المترجم وليس من الكود نفسه:\n"
                                + errText.trim();
                        break;
                    }
                    if (loop != null) loop.onProgress("🔍 سبب الفشل: " + firstLine(errText));

                    String analysis = ask(c,
                            "أنت «محلل فريق هيروس». حلّل هذا الخطأ بدقة وأجب بصيغة قصيرة إلزامية:\n"
                                    + "1) ما الخطأ؟ 2) لماذا حدث (السبب الجذري)؟ 3) أين حدث (اسم الملف ورقم السطر بالضبط)؟\n"
                                    + "لا تخترع أرقام أسطر غير موجودة — اذكر ما يستدل عليه النص فقط.",
                            "الملف: " + fileName + " · المحرك: " + r.engine + " · exit=" + r.exitCode
                                    + "\n\n" + clip(errText, 2600));
                    report = analysis == null ? "" : analysis.trim();

                    String fixInstructions = "أنت «باني فريق هيروس» في حلقة الإصلاح الذاتي (محاولة " + attempt
                            + "). أعد كتابة الملف كاملًا مصححًا:\n"
                            + "- استبعد الأجزاء السليمة كما هي وأصلح الجزء المسؤول عن الخطأ فقط.\n"
                            + "- إن استمر نفس الخطأ سابقًا فاقرأ الكود من أول سطر لآخر سطر وابحث عن الخلل المخفي.\n"
                            + "- أخرج الملف الكامل فقط داخل مقطع ``` واحد، بدون أي شرح خارج المقطع.\n\n"
                            + "تقرير التحليل:\n" + (report.isEmpty() ? "(غير متاح)" : report)
                            + "\n\nالخطأ الأصلي:\n" + clip(errText, 2600)
                            + "\n\nالملف الحالي " + fileName + ":\n```" + ext + "\n" + clip(current, 8000) + "\n```";

                    if (loop != null) loop.onProgress("🛠 تطبيق الإصلاح تلقائيًا…");
                    String fixed = ask(c, fixInstructions, "");
                    if (SandboxAutoFix.looksLikePromptEngineerDrift(fixed)) {
                        continue;
                    }
                    String extracted = extractCode(fixed);
                    if (extracted == null || extracted.trim().isEmpty()
                            || extracted.trim().equals(current.trim())
                            || SandboxAutoFix.looksLikePromptEngineerDrift(extracted)) {
                        // No usable fix came back — keep looping with full-file re-read instructions.
                        continue;
                    }
                    current = extracted;
                } catch (Throwable t) {
                    if (loop != null) loop.onProgress("⚠️ استثناء في حلقة الإصلاح: " + t.getClass().getSimpleName());
                }
            }
            if (!healed) {
                report = (report.isEmpty() ? "" : report + "\n\n")
                        + "❌ لم ينجح الإصلاح تلقائيًا بعد " + maxAttempts + " محاولات. "
                        + "آخر نسخة معدّلة معروضة أمامك — راجع تقرير التحليل أعلاه أو شغّل الملف محليًا عبر المحاكي.";
            }
            final boolean healedF = healed;
            final String reportF = report;
            final String codeF = current;
            final int attemptsF = attempt;
            if (loop != null) loop.onDone(healedF, reportF, codeF, attemptsF);
        }, "heroes-self-heal").start();
    }

    /** One LLM call with automatic relay fallback; returns null on failure. */
    private static String ask(Context c, String system, String user) {
        try {
            HeroesAgentsEngine.RelayCallResult r = HeroesAgentsEngine.callWithAutoRelay(
                    c, "auto", null, system, user, 0, null, null);
            return (r == null || r.text == null || r.text.trim().isEmpty()) ? null : r.text;
        } catch (Throwable t) {
            return null;
        }
    }

    /** First fenced code block of the model reply (prefers one tagged with the file language). */
    static String extractCode(String reply) {
        if (reply == null || reply.trim().isEmpty()) return null;
        Matcher m = Pattern.compile("```[a-zA-Z0-9+#.-]*\\s*\\n([\\s\\S]*?)```").matcher(reply);
        String last = null;
        while (m.find()) last = m.group(1);
        return last == null ? reply.trim() : last.trim();
    }

    /** Pulls file:line hints out of an error text, if any, for the "where" section. */
    public static Map<String, String> locate(String errText) {
        Map<String, String> out = new LinkedHashMap<>();
        if (errText == null) return out;
        Matcher m = Pattern.compile("([A-Za-z0-9_.\\-/]+\\.[A-Za-z0-9]+)[\"']?\\s*(?:,|\\(|:)?\\s*(?:line|سطر)\\s*(\\d+)",
                Pattern.CASE_INSENSITIVE).matcher(errText);
        while (m.find() && out.size() < 5) out.put(m.group(1), m.group(2));
        return out;
    }

    /** Formats a compact user-facing report: ماذا / لماذا / أين. */
    public static String formatReport(String analysis, Map<String, String> locations) {
        StringBuilder sb = new StringBuilder("🩺 تقرير الإصلاح الذاتي — فريق هيروس\n");
        sb.append("─────────────────\n");
        if (analysis != null && !analysis.trim().isEmpty()) sb.append(analysis.trim()).append('\n');
        if (locations != null && !locations.isEmpty()) {
            sb.append("\n📍 المواضع المكتشفة:\n");
            for (Map.Entry<String, String> e : locations.entrySet()) {
                sb.append("• ").append(e.getKey()).append(" — السطر ").append(e.getValue()).append('\n');
            }
        }
        return sb.toString();
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        int nl = s.indexOf('\n');
        return nl < 0 ? s : s.substring(0, nl);
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "\n…(+مقتطع)";
    }
}
