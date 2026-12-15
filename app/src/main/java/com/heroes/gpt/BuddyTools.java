package com.heroes.gpt;

import android.app.ActivityManager;
import android.provider.AlarmClock;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * v50 — Buddy phone-agent capabilities, clean-room inspired by buddy-android (Apache-2.0):
 * device status, approved phone actions and replayable routines.
 *
 * Safety, matching {@link AgentTools}:
 * <ul>
 *   <li>Device status is read-only local hardware information.</li>
 *   <li>Every phone action that reaches outside the app (open app, alarm, timer, clipboard
 *       write) asks the user first through {@link BuddyGuard}.</li>
 *   <li>Routines replay only whitelisted steps; phone steps still trigger their own approval
 *       dialog on every run.</li>
 * </ul>
 */
public final class BuddyTools {

    private BuddyTools() { }

    private static final String K_ROUTINES = "buddy_routines";
    private static final int MAX_ROUTINES = 40;
    private static final int MAX_STEPS = 24;

    /** Tools a routine may replay: read-only agent tools plus the guarded phone actions. */
    private static final Set<String> SAFE_STEP_TOOLS = new HashSet<>(Arrays.asList(
            "memory_save", "memory_recall", "checkpoint_list", "search_files",
            "free_llm_apis", "dev_hub", "custom_list", "mcp_list",
            "dsh_status", "dsh_remote_hosts", "buddy_device", "buddy_phone"));

    /** v50 — real device status: model, Android, battery, storage, memory. */
    public static String deviceStatus(Context c) {
        StringBuilder b = new StringBuilder("📱 حالة الجهاز\n");
        b.append("الطراز: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        b.append("أندرويد: ").append(Build.VERSION.RELEASE)
                .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        try {
            BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
            int pct = bm == null ? -1 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if (pct > 0) b.append("البطارية: ").append(pct).append("%\n");
        } catch (Throwable ignored) { }
        try {
            StatFs st = new StatFs(Environment.getDataDirectory().getPath());
            b.append("التخزين: ").append(human(st.getAvailableBytes()))
                    .append(" متاح من ").append(human(st.getTotalBytes())).append('\n');
        } catch (Throwable ignored) { }
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            if (am != null) {
                am.getMemoryInfo(mi);
                b.append("الذاكرة: ").append(human(mi.availMem))
                        .append(" متاح من ").append(human(mi.totalMem)).append('\n');
            }
        } catch (Throwable ignored) { }
        return b.toString().trim();
    }

    /** v50 — approved phone actions: open_app, set_alarm, set_timer, clipboard_read, clipboard_write. */
    public static String phoneAction(Context c, JSONObject args) {
        String action = args.optString("action", "").trim();
        switch (action) {
            case "open_app": {
                String pkg = args.optString("package", "").trim();
                if (pkg.isEmpty()) return "Error: مرّر package الحزمة (مثال com.whatsapp).";
                Intent i;
                try {
                    i = c.getPackageManager().getLaunchIntentForPackage(pkg);
                } catch (Throwable t) {
                    return "Error: تعذّر البحث عن الحزمة " + pkg + ".";
                }
                if (i == null) return "Error: لا يوجد تطبيق مثبت باسم الحزمة " + pkg
                        + " (أو النظام لا يسمح برؤيته).";
                BuddyGuard.Decision d = BuddyGuard.requestApproval("فتح تطبيق: " + pkg,
                        "الوكيل يطلب فتح تطبيق على الهاتف.", null, "phone");
                if (!d.isApproved()) return "Denied by user: " + d.note;
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    c.startActivity(i);
                    return "تم فتح " + pkg + ".";
                } catch (Throwable t) {
                    return "Error: فشل فتح " + pkg + ": " + t.getMessage();
                }
            }
            case "set_alarm": {
                int hour = args.optInt("hour", -1), minute = args.optInt("minute", -1);
                if (hour < 0 || hour > 23 || minute < 0 || minute > 59)
                    return "Error: مرّر hour (0-23) و minute (0-59).";
                String label = args.optString("label", "HeroesGPT").trim();
                BuddyGuard.Decision d = BuddyGuard.requestApproval(
                        "ضبط منبّه " + String.format(Locale.US, "%02d:%02d", hour, minute),
                        "الوكيل يطلب ضبط منبّه على الهاتف.", null, "phone");
                if (!d.isApproved()) return "Denied by user: " + d.note;
                Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, hour)
                        .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    c.startActivity(i);
                    return "تم ضبط المنبّه على " + String.format(Locale.US, "%02d:%02d", hour, minute) + ".";
                } catch (Throwable t) {
                    return "Error: فشل ضبط المنبّه (تطبيق الساعة غير متاح): " + t.getMessage();
                }
            }
            case "set_timer": {
                int seconds = args.optInt("seconds", 0);
                if (seconds <= 0 || seconds > 86400) return "Error: مرّر seconds بين 1 و 86400.";
                String label = args.optString("label", "HeroesGPT").trim();
                BuddyGuard.Decision d = BuddyGuard.requestApproval(
                        "ضبط مؤقّت " + seconds + " ثانية",
                        "الوكيل يطلب ضبط مؤقّت على الهاتف.", null, "phone");
                if (!d.isApproved()) return "Denied by user: " + d.note;
                Intent i = new Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    c.startActivity(i);
                    return "تم ضبط المؤقّت على " + seconds + " ثانية.";
                } catch (Throwable t) {
                    return "Error: فشل ضبط المؤقّت: " + t.getMessage();
                }
            }
            case "clipboard_read": {
                try {
                    ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
                    ClipData cd = cm == null ? null : cm.getPrimaryClip();
                    if (cd == null || cd.getItemCount() == 0) return "الحافظة فارغة.";
                    String text = String.valueOf(cd.getItemAt(0).coerceToText(c));
                    return text.isEmpty() ? "الحافظة فارغة."
                            : "محتوى الحافظة:\n" + clip(text, 2000);
                } catch (Throwable t) {
                    return "Error: قراءة الحافظة تحتاج أن يكون التطبيق في المقدمة (قيود أندرويد 10+).";
                }
            }
            case "clipboard_write": {
                String text = args.optString("text", "");
                if (text.isEmpty()) return "Error: مرّر text للنسخ.";
                BuddyGuard.Decision d = BuddyGuard.requestApproval("كتابة في الحافظة",
                        "الوكيل يطلب نسخ نص إلى حافظة الهاتف:\n" + clip(text, 400), null, "phone");
                if (!d.isApproved()) return "Denied by user: " + d.note;
                try {
                    ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("HeroesGPT", text));
                    return "تم النسخ (" + text.length() + " حرفًا).";
                } catch (Throwable t) {
                    return "Error: فشل النسخ: " + t.getMessage();
                }
            }
            default:
                return "Error: اختر action من open_app أو set_alarm أو set_timer أو clipboard_read أو clipboard_write.";
        }
    }

    /**
     * v50 — routines: save/list/remove/run replayable steps. A step is {@code {"tool":name,
     * "args":{...}}} and must be in the safe whitelist; phone steps re-trigger their approval.
     */
    public static String routine(Context c, JSONObject args) {
        String action = args.optString("action", "list").trim();
        SharedPreferences p = c.getSharedPreferences(K_ROUTINES, Context.MODE_PRIVATE);
        try {
            if ("save".equals(action)) {
                String name = args.optString("name", "").trim();
                JSONArray steps = args.optJSONArray("steps");
                if (name.isEmpty() || name.length() > 60) return "Error: مرّر name (حتى 60 حرفًا).";
                if (steps == null || steps.length() == 0) return "Error: مرّر steps كمصفوفة {tool,args}.";
                if (steps.length() > MAX_STEPS)
                    return "Error: الحد الأقصى " + MAX_STEPS + " خطوة للروتين.";
                for (int i = 0; i < steps.length(); i++) {
                    JSONObject st = steps.optJSONObject(i);
                    String tool = st == null ? "" : st.optString("tool", "").trim();
                    if (!SAFE_STEP_TOOLS.contains(tool))
                        return "Error: الخطوة " + (i + 1) + " (" + tool
                                + ") ليست في قائمة الروتينات الآمنة.";
                }
                String all = p.getString("routines", "{}");
                JSONObject root = new JSONObject(all);
                if (root.length() >= MAX_ROUTINES && !root.has(name))
                    return "Error: الحد الأقصى " + MAX_ROUTINES + " روتينًا — احذف روتينًا أولًا.";
                root.put(name, steps);
                p.edit().putString("routines", root.toString()).apply();
                return "تم حفظ الروتين \"" + name + "\" (" + steps.length() + " خطوة).";
            }
            if ("list".equals(action)) {
                JSONObject root = new JSONObject(p.getString("routines", "{}"));
                if (root.length() == 0) return "لا روتينات محفوظة بعد. احفظ واحدًا بـ buddy_routine(action=save,name,steps).";
                StringBuilder b = new StringBuilder("الروتينات المحفوظة:\n");
                java.util.Iterator<String> it = root.keys();
                while (it.hasNext()) {
                    String name = it.next();
                    b.append("- ").append(name).append(" (")
                            .append(root.optJSONArray(name) == null ? 0 : root.optJSONArray(name).length())
                            .append(" خطوة)\n");
                }
                return b.toString().trim();
            }
            if ("remove".equals(action)) {
                String name = args.optString("name", "").trim();
                JSONObject root = new JSONObject(p.getString("routines", "{}"));
                if (!root.has(name)) return "Error: لا يوجد روتين باسم \"" + name + "\".";
                root.remove(name);
                p.edit().putString("routines", root.toString()).apply();
                return "تم حذف الروتين \"" + name + "\".";
            }
            if ("run".equals(action)) {
                String name = args.optString("name", "").trim();
                JSONObject root = new JSONObject(p.getString("routines", "{}"));
                JSONArray steps = root.optJSONArray(name);
                if (steps == null) return "Error: لا يوجد روتين باسم \"" + name + "\".";
                StringBuilder out = new StringBuilder("▶ تشغيل الروتين \"").append(name).append("\":\n");
                for (int i = 0; i < steps.length(); i++) {
                    JSONObject st = steps.optJSONObject(i);
                    String tool = st == null ? "" : st.optString("tool", "").trim();
                    if (!SAFE_STEP_TOOLS.contains(tool)) {
                        out.append(i + 1).append(". تخطَّي ").append(tool).append(" (غير آمن للروتين)\n");
                        continue;
                    }
                    String res = AgentTools.run(c, tool, st.optJSONObject("args") == null
                            ? new JSONObject() : st.optJSONObject("args"));
                    out.append(i + 1).append(". ").append(tool).append(": ")
                            .append(clip(res == null ? "—" : res.replace('\n', ' '), 300)).append('\n');
                }
                return out.toString().trim();
            }
            return "Error: اختر action من save أو list أو remove أو run.";
        } catch (Throwable t) {
            return "Error: " + t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    /** v50 — agent accounts: POST /api/auth/signup on the user's HEROES/agent server. */
    public static String agentSignup(Context c, JSONObject args) {
        String host = args.optString("host", "").trim();
        String email = args.optString("email", "").trim().toLowerCase(Locale.US);
        String password = args.optString("password", "");
        if (host.isEmpty()) return "Error: مرّر host (مثال http://107.172.78.104:8801).";
        if (!host.startsWith("http://") && !host.startsWith("https://"))
            return "Error: host يجب أن يبدأ بـ http:// أو https://.";
        if (host.length() > 200) return "Error: host طويل جدًا.";
        if (!email.matches("^[^@\\s]{1,64}@[^@\\s]{1,190}\\.[^@\\s]{2,24}$"))
            return "Error: مرّر email صالحًا.";
        if (password.length() < 8) return "Error: كلمة المرور تحتاج 8+ أحرف.";
        if (password.length() > 256) return "Error: كلمة المرور طويلة جدًا.";
        BuddyGuard.Decision d = BuddyGuard.requestApproval(
                "إنشاء حساب على " + host,
                "الوكيل يطلب تسجيل حساب على السيرفر:\nالمستخدم: " + email
                        + "\nكلمة المرور: •••••••• (محفوظة مشفّرة على جهازك فقط)", null, "phone");
        if (!d.isApproved()) return "Denied by user: " + d.note;
        org.json.JSONObject body = new org.json.JSONObject();
        try {
            body.put("email", email).put("password", password);
        } catch (Throwable t) {
            return "Error: تعذّر تجهيز الطلب.";
        }
        try {
            HttpKit.Response r = HttpKit.json("POST", host + "/api/auth/signup", null, body.toString());
            String text = r.body() == null ? "" : r.body();
            if (r.ok()) {
                DshStore.put(c, "agent_acct_host", host);
                DshStore.put(c, "agent_acct_email", email);
                DshStore.put(c, "agent_acct_pass", password);
                return "✅ تم إنشاء الحساب على " + host + " للمستخدم " + email
                        + "\nكلمة المرور محفوظة مشفّرة (AES-256) على جهازك فقط وستُستخدم قبل أي اتصال."
                        + "\nتذكير: السيرفر يقبل حسابين كحد أقصى لكل IP.";
            }
            if (r.code == 403) return "Error: رفض السيرفر — غالبًا وصلت حد الحسابين لهذا الـIP. " + clip(text, 300);
            if (r.code == 409) return "Error: هذا البريد مسجّل مسبقًا على السيرفر. " + clip(text, 300);
            return "Error: فشل التسجيل (HTTP " + r.code + "): " + clip(text, 400);
        } catch (Throwable t) {
            return "Error: تعذّر الوصول إلى " + host + ": " + t.getMessage()
                    + " — تحقّق من العنوان والمنفذ وشبكة الجهاز.";
        }
    }

    private static String human(long bytes) {
        if (bytes <= 0) return "0 B";
        double v = bytes;
        String[] u = {"B", "KB", "MB", "GB", "TB"};
        int i = 0;
        while (v >= 1024 && i < u.length - 1) { v /= 1024; i++; }
        return String.format(Locale.US, "%.1f %s", v, u[i]);
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
