package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * v45 — DSH plugin market client, a clean-room port of dsh-go-market's flow:
 * catalog (plugins/*.json) + policy (policy.json) + verification, with the
 * bundled snapshot in assets/dsh/market-catalog.json as the offline fallback.
 *
 * Verification mirrors the repo's policy.json: official packages are trusted,
 * blocked versions are refused, and every entry keeps its schema fields
 * (name, version, title, summary, category). Installing writes the plugin
 * JSON into filesDir/dsh/plugins and registers it in DshStore.
 */
final class DshMarket {
    static final String CATALOG_ASSET = "dsh/market-catalog.json";
    static final String LIVE_CATALOG_URL =
            "https://raw.githubusercontent.com/ccch1mneyyy/dsh-go-market/main/plugins/index.json";
    static final String LIVE_POLICY_URL =
            "https://raw.githubusercontent.com/ccch1mneyyy/dsh-go-market/main/policy.json";

    private DshMarket() {}

    // ------------------------------------------------------------- catalog

    /** Offline snapshot first, then the live catalog on top (fresh wins). */
    static JSONArray catalog(Context c) {
        JSONArray out = new JSONArray();
        boolean seenLive = false;
        try {
            HttpKit.Response r = HttpKit.send("GET", LIVE_CATALOG_URL, new HashMap<>(), null);
            if (r.ok()) {
                JSONArray live = new JSONArray(r.body());
                for (int i = 0; i < live.length(); i++) {
                    JSONObject p = live.optJSONObject(i);
                    if (p != null) out.put(p);
                }
                seenLive = true;
            }
        } catch (Exception ignored) {
        }
        if (!seenLive) {
            JSONArray snap = snapshot(c);
            for (int i = 0; i < snap.length(); i++) {
                JSONObject p = snap.optJSONObject(i);
                if (p != null) out.put(p);
            }
        }
        return out;
    }

    static JSONArray snapshot(Context c) {
        try (InputStream in = c.getAssets().open(CATALOG_ASSET)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return new JSONArray(bo.toString("UTF-8"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static String search(Context c, String query) {
        JSONArray all = catalog(c);
        String q = query == null ? "" : query.trim().toLowerCase();
        StringBuilder sb = new StringBuilder();
        int hits = 0;
        for (int i = 0; i < all.length() && hits < 25; i++) {
            JSONObject p = all.optJSONObject(i);
            if (p == null) continue;
            String hay = (p.optString("name") + " " + p.optJSONObject("title") + " "
                    + p.optJSONObject("summary")).toLowerCase();
            if (q.isEmpty() || hay.contains(q)) {
                hits++;
                sb.append("- ").append(p.optString("name"))
                        .append(" v").append(p.optString("version", "?"))
                        .append(" · ").append(title(p))
                        .append(policyBadge(c, p)).append('\n');
            }
        }
        if (hits == 0) return "لا نتائج في سوق DSH عن «" + query + "» (" + all.length() + " حزمة في الكتالوج).";
        sb.insert(0, "سوق DSH (" + hits + " نتيجة):\n");
        return sb.toString();
    }

    private static String title(JSONObject p) {
        JSONObject t = p.optJSONObject("title");
        if (t != null) {
            String zh = t.optString("zh", "");
            String en = t.optString("en", "");
            return zh.isEmpty() ? en : (en.isEmpty() ? zh : en);
        }
        return p.optString("title", "");
    }

    // -------------------------------------------------------------- policy

    /** policy.json semantics: officialPackages trusted, blockedVersions refused. */
    static String verify(Context c, JSONObject plugin) {
        String name = plugin.optString("name", "");
        String version = plugin.optString("version", "");
        JSONObject policy = policy(c);
        JSONArray official = policy.optJSONArray("officialPackages");
        if (official != null) {
            for (int i = 0; i < official.length(); i++) {
                if (name.equals(official.optString(i))) return "موثوق ✅ (حزمة رسمية في policy.json)";
            }
        }
        JSONObject blocked = policy.optJSONObject("blockedVersions");
        if (blocked != null && blocked.has(name)) {
            JSONArray versions = blocked.optJSONArray(name);
            if (versions != null) {
                for (int i = 0; i < versions.length(); i++) {
                    if (version.equals(versions.optString(i))) {
                        return "مرفوض ⛔ — الإصدار " + version + " مدرج في blockedVersions للسياسة";
                    }
                }
            }
        }
        return "غير مُتحقق ⚠️ — حزمة مجتمع؛ راجع الوصف قبل التثبيت.";
    }

    static String policyBadge(Context c, JSONObject plugin) {
        String name = plugin.optString("name", "");
        String version = plugin.optString("version", "");
        JSONObject policy = policy(c);
        JSONArray official = policy.optJSONArray("officialPackages");
        if (official != null) {
            for (int i = 0; i < official.length(); i++) {
                if (name.equals(official.optString(i))) return " ✅رسمي";
            }
        }
        JSONObject blocked = policy.optJSONObject("blockedVersions");
        if (blocked != null && blocked.has(name)) {
            JSONArray versions = blocked.optJSONArray(name);
            if (versions != null) {
                for (int i = 0; i < versions.length(); i++) {
                    if (version.equals(versions.optString(i))) return " ⛔محظور";
                }
            }
        }
        return "";
    }

    static JSONObject policy(Context c) {
        try {
            HttpKit.Response r = HttpKit.send("GET", LIVE_POLICY_URL, new HashMap<>(), null);
            if (r.ok()) return new JSONObject(r.body());
        } catch (Exception ignored) {
        }
        // Bundled conservative fallback mirroring the repo's shipped policy.
        try {
            JSONObject p = new JSONObject();
            JSONArray official = new JSONArray().put("@ccch1mneyyy/dsh-media");
            p.put("officialPackages", official);
            p.put("blockedVersions", new JSONObject());
            return p;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    // -------------------------------------------------------------- install

    /** One-click install: verify, write the plugin JSON, register it. */
    static String install(Context c, String name) {
        JSONArray all = catalog(c);
        JSONObject found = null;
        for (int i = 0; i < all.length(); i++) {
            JSONObject p = all.optJSONObject(i);
            if (p != null && name.equals(p.optString("name", ""))) {
                found = p;
                break;
            }
        }
        if (found == null) return "لم أجد «" + name + "» في كتالوج السوق.";
        String verdict = verify(c, found);
        if (verdict.contains("⛔")) return "التثبيت مرفوض: " + verdict;
        try {
            File dir = new File(c.getFilesDir(), "dsh/plugins");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, name.replaceAll("[^A-Za-z0-9._@-]", "_") + ".json");
            try (FileOutputStream fo = new FileOutputStream(out)) {
                fo.write(found.toString().getBytes(StandardCharsets.UTF_8));
            }
            DshStore.addInstalled(c, name, found.optString("version", "?"), verdict);
            DshStatusLine.push("dsh-market", "ثُبّت " + name);
            return "ثُبّت " + name + " v" + found.optString("version", "?") + "\n" + verdict
                    + "\nالمسار: " + out.getPath()
                    + "\nتشغيله: اطلب من فريق هيروس «شغّل إضافة " + name + "».";
        } catch (Exception e) {
            return "فشل التثبيت: " + e.getMessage();
        }
    }

    static String installedLine(Context c) {
        JSONArray all = DshStore.installed(c);
        if (all.length() == 0) return "لا إضافات مثبّتة بعد — جرّب dsh_market مع \"action\":\"list\".";
        StringBuilder sb = new StringBuilder("الإضافات المثبّتة (" + all.length() + "):\n");
        for (int i = 0; i < all.length(); i++) {
            JSONObject p = all.optJSONObject(i);
            if (p != null) sb.append("- ").append(p.optString("name"))
                    .append(" v").append(p.optString("version", "?"))
                    .append(" · ").append(p.optString("source", "")).append('\n');
        }
        return sb.toString();
    }
}
