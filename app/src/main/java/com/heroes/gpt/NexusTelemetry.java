package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/** Real per-model latency, reliability and usage telemetry captured from API calls. */
public final class NexusTelemetry {
    private static final String KEY = "nexus_omega_telemetry";
    private static final int MAX_EVENTS = 500;

    private NexusTelemetry() { }

    public static synchronized void record(Context c, Provider p, boolean ok, long latencyMs,
                                           int promptChars, int outputChars) {
        if (c == null || p == null) return;
        try {
            JSONArray all = load(c);
            JSONObject e = new JSONObject();
            e.put("at", java.time.Instant.now().toString());
            e.put("provider", p.name);
            e.put("model", p.model);
            e.put("base", p.base);
            e.put("keyless", p.noKeyNeeded);
            e.put("ok", ok);
            e.put("latency_ms", Math.max(0, latencyMs));
            e.put("prompt_chars", Math.max(0, promptChars));
            e.put("output_chars", Math.max(0, outputChars));
            all.put(e);
            while (all.length() > MAX_EVENTS) all.remove(0);
            save(c, all);
        } catch (Exception ignored) { }
    }

    public static synchronized JSONObject summary(Context c) throws Exception {
        JSONArray all = load(c);
        Map<String, JSONObject> models = new LinkedHashMap<>();
        int ok = 0;
        long latency = 0, chars = 0;
        for (int i = 0; i < all.length(); i++) {
            JSONObject e = all.getJSONObject(i);
            boolean success = e.optBoolean("ok", false);
            if (success) ok++;
            long ms = e.optLong("latency_ms", 0);
            latency += ms;
            chars += e.optInt("output_chars", 0);
            String key = e.optString("provider") + "|" + e.optString("model");
            JSONObject m = models.get(key);
            if (m == null) {
                m = new JSONObject().put("provider", e.optString("provider"))
                        .put("model", e.optString("model")).put("calls", 0)
                        .put("successes", 0).put("failures", 0)
                        .put("total_latency_ms", 0L).put("output_chars", 0)
                        .put("keyless", e.optBoolean("keyless"));
                models.put(key, m);
            }
            m.put("calls", m.optInt("calls") + 1);
            m.put(success ? "successes" : "failures", m.optInt(success ? "successes" : "failures") + 1);
            m.put("total_latency_ms", m.optLong("total_latency_ms") + ms);
            m.put("output_chars", m.optLong("output_chars") + e.optInt("output_chars", 0));
        }
        JSONArray perModel = new JSONArray();
        for (JSONObject m : models.values()) {
            int calls = Math.max(1, m.optInt("calls", 1));
            m.put("average_latency_ms", m.optLong("total_latency_ms") / calls);
            m.put("estimated_output_tokens", Math.round(m.optLong("output_chars") / 4.0));
            m.put("cost", m.optBoolean("keyless")
                    ? "keyless route; no per-token charge reported by this app"
                    : "provider-billed or user-allowance; configure provider pricing externally");
            m.remove("output_chars");
            m.remove("total_latency_ms");
            perModel.put(m);
        }
        return new JSONObject().put("calls", all.length()).put("successes", ok)
                .put("failures", all.length() - ok)
                .put("success_rate", all.length() == 0 ? 0 : (double) ok / all.length())
                .put("average_latency_ms", all.length() == 0 ? 0 : latency / all.length())
                .put("estimated_output_tokens", Math.round(chars / 4.0))
                .put("models", perModel)
                .put("cost_policy", "Only keyless zero-price routes are marked free; paid/allowance costs are never fabricated.");
    }

    public static synchronized void reset(Context c) {
        c.getSharedPreferences("omega_store", Context.MODE_PRIVATE).edit().remove(KEY).apply();
    }

    private static JSONArray load(Context c) {
        try {
            return new JSONArray(c.getSharedPreferences("omega_store", Context.MODE_PRIVATE)
                    .getString(KEY, "[]"));
        } catch (Exception e) { return new JSONArray(); }
    }

    private static void save(Context c, JSONArray all) {
        c.getSharedPreferences("omega_store", Context.MODE_PRIVATE).edit()
                .putString(KEY, all.toString()).apply();
    }
}