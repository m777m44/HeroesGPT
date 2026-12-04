package com.heroes.gpt;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * v8.3 — فحص أسرار قبل الرفع (منفذ من SecurityUtils في GitHubUploader).
 * يكتشف مفاتيح AWS / GitHub / OpenAI / Slack / المفاتيح الخاصة وأسماء الملفات الحساسة
 * في ملفات نصية قبل رفعها إلى GitHub، مع تحذير كامل قبل المتابعة.
 */
public final class SecurityScan {

    private static final long MAX_TEXT_SCAN = AppLimits.MAX_INSPECT_FILE_BYTES;

    private static final String[] SENSITIVE_NAMES = {
            ".env", "id_rsa", "id_dsa", "id_ecdsa", "id_ed25519",
            "credentials.json", "secrets.json", "firebase_config.json",
            "google-services.json", "client_secret.json",
    };
    private static final String[] SENSITIVE_EXTENSIONS = {
            "pem", "key", "p12", "pfx", "jks", "keystore", "kdbx", "pk8", "htpasswd",
    };
    private static final String[] SUSPICIOUS_NAME_FRAGMENTS = {
            "password", "secret", "apikey", "privatekey",
    };

    private static final Pattern[] SECRET_PATTERNS = {
            Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY-----"),
            Pattern.compile("gh[pousr]_[A-Za-z0-9]{30,}"),
            Pattern.compile("AKIA[0-9A-Z]{16}"),
            Pattern.compile("sk-[A-Za-z0-9]{20,}"),
            Pattern.compile("AIza[0-9A-Za-z_\\-]{30,}"),
            Pattern.compile("xox[bpa]-[A-Za-z0-9\\-]{20,}"),
    };

    private SecurityScan() { }

    /** يعيد خريطة: مسار الملف ← سبب التصنيف الحساس. فارغة = آمن. */
    public static Map<String, String> findSensitive(java.util.List<Github.Entry> items) {
        Map<String, String> found = new LinkedHashMap<>();
        for (Github.Entry e : items) {
            String name = e.path.contains("/")
                    ? e.path.substring(e.path.lastIndexOf('/') + 1) : e.path;
            String reason = nameReason(name);
            if (reason == null) reason = textReason(name, e.content);
            if (reason != null) found.put(e.path, reason);
        }
        return found;
    }

    private static String nameReason(String name) {
        String lower = name.toLowerCase();
        for (String s : SENSITIVE_NAMES) if (lower.equals(s)) return "اسم الملف مصنَّف كبيانات حساسة";
        if (lower.endsWith(".env") || lower.contains(".env.")) return "ملف متغيرات بيئة";
        int dot = lower.lastIndexOf('.');
        String ext = dot >= 0 ? lower.substring(dot + 1) : "";
        for (String x : SENSITIVE_EXTENSIONS) if (ext.equals(x)) return "امتداد مفتاح/شهادة";
        String flat = lower.replace(" ", "").replace("-", "").replace("_", "");
        for (String f : SUSPICIOUS_NAME_FRAGMENTS) if (flat.contains(f)) return "اسم يوحي بوجود بيانات دخول";
        return null;
    }

    private static String textReason(String name, String content) {
        if (content == null || content.isEmpty()) return null;
        if (content.length() > MAX_TEXT_SCAN) return null;
        String head = content.substring(0, (int) Math.min(content.length(), 256L * 1024));
        int lineCount = 0;
        for (int i = 0; i < head.length(); i++) if (head.charAt(i) == '\n') lineCount++;
        if (lineCount > 16_000) return null;
        for (Pattern p : SECRET_PATTERNS) if (p.matcher(head).find()) return "يحتوي نصًا يشبه مفتاحًا سرّيًا";
        return null;
    }

    /** اقتراح رسالة كومِت ذكية حسب الملفات المحددة (منفذ من suggestCommitMessage). */
    public static String suggestCommitMessage(java.util.List<String> paths) {
        if (paths == null || paths.isEmpty()) return "";
        java.util.Set<String> dirs = new java.util.LinkedHashSet<>();
        for (String p : paths) {
            int i = p.indexOf('/');
            if (i > 0) dirs.add(p.substring(0, i));
        }
        int n = paths.size();
        StringBuilder names = new StringBuilder();
        if (n <= 3) {
            for (int i = 0; i < n; i++) {
                String nm = paths.get(i);
                nm = nm.contains("/") ? nm.substring(nm.lastIndexOf('/') + 1) : nm;
                if (i > 0) names.append("، ");
                names.append(nm);
            }
        } else {
            for (int i = 0; i < 3; i++) {
                String nm = paths.get(i);
                nm = nm.contains("/") ? nm.substring(nm.lastIndexOf('/') + 1) : nm;
                if (i > 0) names.append("، ");
                names.append(nm);
            }
            names.append("…");
        }
        if (n == 1) return "إضافة " + names;
        if (dirs.size() == 1) return "إضافة مجلد " + dirs.iterator().next() + " (" + n + " ملف)";
        return "إضافة " + n + " ملفات: " + names;
    }
}
