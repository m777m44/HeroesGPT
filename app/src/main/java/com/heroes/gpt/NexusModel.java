package com.heroes.gpt;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** نموذج ذكاء اصطناعي يظهر في مركز NEXUS — مستقل عن إعدادات المزوّدين. */
public class NexusModel {
    public String id;
    public String name;
    public String provider;
    public String base;
    public String kind = "openai";
    public String note = "";
    public String key = "";
    public String keyUrl = "";
    public boolean keyless = true;
    public boolean tools;
    public boolean reasoning;
    public boolean vision;
    public long context;

    public NexusModel() { }

    public NexusModel(String id, String provider, String base, String note) {
        this.id = id;
        this.name = id;
        this.provider = provider;
        this.base = base;
        this.note = note == null ? "" : note;
    }

    public Provider toProvider() {
        String effectiveKey = key == null ? "" : key.trim();
        if (effectiveKey.isEmpty() && base != null) {
            String low = base.toLowerCase(Locale.US);
            if (low.contains("api.llm7.io")) effectiveKey = "unused";
            else if (low.contains("opencode.ai/zen")) effectiveKey = "public";
        }
        Provider p = Provider.make(provider + " · " + id, base, id, effectiveKey, keyless, keyUrl);
        p.id = "nexus_" + provider.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "_")
                + "_" + id.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "_");
        p.kind = (kind == null || kind.trim().isEmpty()) ? "openai" : kind;
        return p;
    }

    public boolean matches(String q) {
        if (q == null || q.trim().isEmpty()) return true;
        String s = (id + " " + name + " " + provider + " " + note + " " + kind).toLowerCase(Locale.US);
        for (String part : q.toLowerCase(Locale.US).trim().split("\\s+")) {
            if (!s.contains(part)) return false;
        }
        return true;
    }

    public JSONObject toJson() throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        o.put("provider", provider);
        o.put("base", base);
        o.put("kind", kind == null ? "openai" : kind);
        o.put("note", note);
        o.put("key", key);
        o.put("keyUrl", keyUrl == null ? "" : keyUrl);
        o.put("keyless", keyless);
        o.put("tools", tools);
        o.put("reasoning", reasoning);
        o.put("vision", vision);
        o.put("context", context);
        return o;
    }

    public static NexusModel fromJson(JSONObject o) {
        NexusModel m = new NexusModel();
        m.id = o.optString("id");
        m.name = o.optString("name", m.id);
        m.provider = o.optString("provider");
        m.base = o.optString("base");
        m.kind = o.optString("kind", "openai");
        m.note = o.optString("note");
        m.key = o.optString("key");
        m.keyUrl = o.optString("keyUrl", "");
        m.keyless = o.optBoolean("keyless", true);
        m.tools = o.optBoolean("tools", false);
        m.reasoning = o.optBoolean("reasoning", false);
        m.vision = o.optBoolean("vision", false);
        m.context = o.optLong("context", 0);
        return m;
    }

    public static String listToJson(List<NexusModel> models) throws Exception {
        JSONArray a = new JSONArray();
        for (NexusModel m : models) a.put(m.toJson());
        return a.toString();
    }

    public static List<NexusModel> listFromJson(String raw) {
        List<NexusModel> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) out.add(fromJson(a.getJSONObject(i)));
        } catch (Exception ignored) { }
        return out;
    }
}
