package com.heroes.gpt;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;

/**
 * v54 (Buddy parity): per-app permission policy for phone control.
 *
 * <ul>
 *   <li><b>TRUST</b> — the app never asks; taps and typing run straight away.</li>
 *   <li><b>HARD</b> — every action in the app requires an explicit approval card.</li>
 *   <li><b>SMART</b> (default) — only risky actions (send, post, buy, delete…) ask, through
 *       the existing {@link BuddyGuard} reviewer.</li>
 * </ul>
 *
 * The policy is enforced by the app itself (accessibility + MCP phone tools), never by the
 * model: the agent cannot talk its way around it.
 */
public final class AppTrustPolicy {

    public static final String TRUST = "trust";
    public static final String HARD = "hard";
    public static final String SMART = "smart";

    private static final String PREFS = "heroes_app_trust";

    private AppTrustPolicy() { }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Policy for a package; unknown packages get SMART. */
    public static String mode(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty()) return SMART;
        return sp(c).getString("pkg:" + pkg.toLowerCase(java.util.Locale.US), SMART);
    }

    /** Records an app on first contact (SMART default) so the settings list can show it. */
    public static void remember(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        String key = "pkg:" + pkg.toLowerCase(java.util.Locale.US);
        if (!sp(c).contains(key)) sp(c).edit().putString(key, SMART).apply();
    }

    /** Cycles TRUST → SMART → HARD → TRUST. Returns the new mode. */
    public static String cycle(Context c, String pkg) {
        String cur = mode(c, pkg);
        String next = TRUST.equals(cur) ? SMART : SMART.equals(cur) ? HARD : TRUST;
        setMode(c, pkg, next);
        return next;
    }

    public static void setMode(Context c, String pkg, String m) {
        if (pkg == null || pkg.isEmpty()) return;
        sp(c).edit().putString("pkg:" + pkg.toLowerCase(java.util.Locale.US),
                HARD.equals(m) ? HARD : TRUST.equals(m) ? TRUST : SMART).apply();
    }

    /** Every package with an explicitly saved mode (for the settings list). */
    public static JSONArray knownApps(Context c) {
        JSONArray out = new JSONArray();
        try {
            java.util.Map<String, ?> all = sp(c).getAll();
            for (Iterator<String> it = all.keySet().iterator(); it.hasNext(); ) {
                String k = it.next();
                if (k != null && k.startsWith("pkg:")) {
                    JSONObject o = new JSONObject();
                    o.put("package", k.substring(4));
                    o.put("mode", String.valueOf(all.get(k)));
                    out.put(o);
                }
            }
        } catch (Throwable ignored) { }
        return out;
    }

    /**
     * Decides whether {@code action} in {@code pkg} may proceed right away.
     *
     * @return null to allow, or a short reason why an approval card must be shown first
     */
    public static String approvalReason(Context c, String pkg, String actionLabel) {
        String m = mode(c, pkg);
        if (TRUST.equals(m)) return null;
        if (HARD.equals(m)) {
            return "هذا التطبيق بوضع Hard — كل خطوة تحتاج موافقتك";
        }
        // SMART: only risky actions ask (delegated to the BuddyGuard reviewer by callers),
        // but a locally known dangerous verb always asks even if the reviewer is unsure.
        String label = actionLabel == null ? "" : actionLabel.toLowerCase(java.util.Locale.US);
        for (String v : new String[]{"send", "post", "buy", "pay", "delete", "remove", "share",
                "إرسال", "نشر", "شراء", "حذف", "مشاركة"}) {
            if (label.contains(v)) return "إجراء حساس («" + v + "») في وضع Smart";
        }
        return null;
    }

    /** Human line for settings UI. */
    public static String modeLabel(Context c, String pkg) {
        String m = mode(c, pkg);
        if (TRUST.equals(m)) return "🟢 Trust — ثقة كاملة";
        if (HARD.equals(m)) return "🔴 Hard — موافقة على كل خطوة";
        return "🟡 Smart — موافقة على الحساس فقط";
    }
}
