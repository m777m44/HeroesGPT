package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * v44.2 — two bundled knowledge sources for the agents:
 *
 * <ul>
 *   <li>{@code free-apis/data.json}: the awesome-free-llm-apis directory (CC0-1.0) — every
 *       provider with a free LLM API tier, its base URL, models, contexts and rate limits.
 *       Quotas change; the agents must tell the user to check the provider's docs.</li>
 *   <li>{@code dev-hub/}: the kakarotpy/developers hub (MIT) — 40 curated domain guides with
 *       learning paths and selected resources, plus the usernames-maker tool (MIT).</li>
 * </ul>
 *
 * Everything is read-only and bundled, so these tools are instant, offline and never crash a run.
 */
public final class FreeApis {

    private FreeApis() { }

    private static volatile String apisJson;
    private static volatile Map<String, String> domainCache;

    // ------------------------------------------------------------------ free llm apis

    /** Searches the free-LLM-API directory; empty query lists every provider compactly. */
    public static String searchApis(Context c, String query) {
        try {
            JSONObject root = new JSONObject(loadApis(c));
            JSONArray providers = root.optJSONArray("providers");
            if (providers == null || providers.length() == 0) return "Error: the bundled API directory is missing.";
            String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
            List<String> hits = new ArrayList<>();
            int total = 0;
            for (int i = 0; i < providers.length(); i++) {
                JSONObject p = providers.optJSONObject(i);
                if (p == null) continue;
                total++;
                if (!matches(p, q)) continue;
                StringBuilder sb = new StringBuilder();
                sb.append("• ").append(p.optString("name", "?"));
                String base = p.optString("baseUrl", "");
                if (!base.isEmpty()) sb.append(" — ").append(base);
                String desc = p.optString("description", "");
                if (!desc.isEmpty()) sb.append('\n').append("  ").append(clip(desc, 240));
                JSONArray models = p.optJSONArray("models");
                if (models != null) {
                    int shown = 0;
                    for (int m = 0; m < models.length() && shown < 4; m++) {
                        JSONObject mo = models.optJSONObject(m);
                        if (mo == null) continue;
                        sb.append('\n').append("  - ").append(mo.optString("id", "?"))
                                .append(" · سياق ").append(mo.optString("context", "?"))
                                .append(" · حد ").append(mo.optString("rateLimit", "?"));
                        shown++;
                    }
                    if (models.length() > shown) sb.append('\n').append("  - … +").append(models.length() - shown).append(" نماذج أخرى");
                }
                String url = p.optString("url", "");
                if (!url.isEmpty()) sb.append('\n').append("  التسجيل: ").append(url);
                hits.add(sb.toString());
                if (hits.size() >= 8) break;
            }
            if (hits.isEmpty()) {
                return "لا نتائج لـ\"" + clip(q, 40) + "\" بين " + total
                        + " مزوّدًا مجانيًا. جرّب اسمًا آخر (gemini, groq, openrouter, cloudflare, nvidia…).\n"
                        + "تذكير: الحصص والشروط تتغيّر — راجع وثائق المزوّد الرسمية قبل الدمج.";
            }
            StringBuilder out = new StringBuilder("دليل واجهات الذكاء الاصطناعي المجانية (")
                    .append(hits.size()).append(" من ").append(total).append("):\n\n");
            for (String h : hits) out.append(h).append("\n\n");
            out.append("⚠️ هذا دليل وليس ضمان وصول: بعض المزوّدين يتطلب حسابًا وبطاقة تحقق بلا خصم، والحصص والشروط قابلة للتغيير — راجع وثائق المزوّد الرسمية قبل أي تكامل.");
            return out.toString().trim();
        } catch (Throwable t) {
            return "Error: " + t.getMessage();
        }
    }

    private static boolean matches(JSONObject p, String q) {
        if (q.isEmpty()) return true;
        if (p.optString("name", "").toLowerCase(Locale.US).contains(q)) return true;
        if (p.optString("description", "").toLowerCase(Locale.US).contains(q)) return true;
        if (p.optString("baseUrl", "").toLowerCase(Locale.US).contains(q)) return true;
        JSONArray models = p.optJSONArray("models");
        if (models != null) {
            for (int m = 0; m < models.length(); m++) {
                JSONObject mo = models.optJSONObject(m);
                if (mo != null && mo.optString("id", "").toLowerCase(Locale.US).contains(q)) return true;
            }
        }
        return false;
    }

    private static String loadApis(Context c) {
        String s = apisJson;
        if (s != null) return s;
        s = readAsset(c, "free-apis/data.json");
        apisJson = s;
        return s;
    }

    // ------------------------------------------------------------------ developer hub

    /** Lists the 40 domains of the bundled developer hub. */
    public static String hubDomains(Context c) {
        Map<String, String> domains = loadDomains(c);
        if (domains.isEmpty()) return "Error: the developer hub is missing from the bundled assets.";
        StringBuilder out = new StringBuilder("مكتبة المجالات (")
                .append(domains.size()).append(" مجالًا — كتالوج kakarotpy/developers):\n");
        for (String name : domains.keySet()) out.append("- ").append(name).append('\n');
        out.append("\nاستخدم dev_hub(domain) لجلب دليل المجال الكامل (مسار تعلم + موارد مختارة).");
        return out.toString();
    }

    /** Returns one domain's curated guide; an unknown domain returns the list instead. */
    public static String hubDomain(Context c, String domain) {
        Map<String, String> domains = loadDomains(c);
        if (domains.isEmpty()) return "Error: the developer hub is missing from the bundled assets.";
        String want = domain == null ? "" : domain.trim().toLowerCase(Locale.US).replace(' ', '-');
        String hit = domains.get(want);
        if (hit == null) {
            for (Map.Entry<String, String> e : domains.entrySet()) {
                if (e.getKey().contains(want) && !want.isEmpty()) { hit = e.getValue(); break; }
            }
        }
        if (hit == null) return "لا يوجد مجال \"" + clip(domain == null ? "" : domain, 40) + "\". " + hubDomains(c);
        return clip("دليل المجال: " + want + "\n\n" + hit, 12000);
    }

    private static Map<String, String> loadDomains(Context c) {
        Map<String, String> m = domainCache;
        if (m != null) return m;
        m = new LinkedHashMap<>();
        try {
            String[] names = c.getAssets().list("dev-hub/domains");
            if (names != null) {
                for (String n : names) {
                    if (!n.endsWith(".md")) continue;
                    m.put(n.substring(0, n.length() - 3), readAsset(c, "dev-hub/domains/" + n));
                }
            }
        } catch (Throwable ignored) { }
        domainCache = m;
        return m;
    }

    // ------------------------------------------------------------------ shared

    private static String readAsset(Context c, String path) {
        try (InputStream in = c.getAssets().open(path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return "";
        }
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…[cut]";
    }
}
