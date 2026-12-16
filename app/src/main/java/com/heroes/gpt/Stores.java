package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class Stores {

    public static class Run {
        public String id;
        public String goal;
        public long createdAt;
        public int stage;
        public List<Hero> heroes = new ArrayList<>();
        public List<Result> results = new ArrayList<>();

        public static class Result {
            public String heroId;
            public int status;
            public String output = "";
            public String error = "";
        }
    }

    private static File baseDir(Context c) {
        File d = new File(c.getFilesDir(), "data");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File file(Context c, String name) {
        return new File(baseDir(c), name + ".json");
    }

    private static String read(File f) throws Exception {
        if (!f.exists()) return "";
        InputStream in = new FileInputStream(f);
        byte[] buf = new byte[(int) f.length()];
        int n = in.read(buf);
        in.close();
        return new String(buf, 0, Math.max(n, 0), StandardCharsets.UTF_8);
    }

    private static void write(File f, String s) throws Exception {
        FileOutputStream out = new FileOutputStream(f);
        out.write(s.getBytes(StandardCharsets.UTF_8));
        out.close();
    }

    private static final String HEROES = "heroes";
    private static final String PROVIDERS = "providers";

    public static List<Hero> heroes(Context c) {
        try {
            String s = read(file(c, HEROES));
            if (!s.isEmpty()) return Hero.fromJsonArray(new JSONArray(s));
        } catch (Exception ignored) {
        }
        List<Hero> d = Hero.defaults();
        saveHeroes(c, d);
        return d;
    }

    public static void saveHeroes(Context c, List<Hero> heroes) {
        try {
            write(file(c, HEROES), Hero.toJsonArray(heroes).toString());
        } catch (Exception ignored) {
        }
    }

    public static List<Provider> providers(Context c) {
        try {
            String s = read(file(c, PROVIDERS));
            if (!s.isEmpty()) {
                List<Provider> raw = new ArrayList<>();
                JSONArray a = new JSONArray(s);
                for (int i = 0; i < a.length(); i++) raw.add(Provider.fromJson(a.getJSONObject(i)));
                List<Provider> clean = ProviderLoadBalancer.deduplicateAndConsolidate(raw);
                if (clean.size() != raw.size() || needsLabelMigration(raw, clean)) {
                    saveProvidersRaw(c, clean);
                }
                return clean;
            }
        } catch (Exception ignored) {
        }
        List<Provider> d = new ArrayList<>();
        d.add(Provider.freeDefault());
        d.add(Provider.make("GLM-4.5-Flash — مجاني (z.ai)", "https://api.z.ai/api/paas/v4", "glm-4.5-flash", "", false));
        d.add(Provider.make("Gemini — مجاني (Google AI Studio)", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-3.8-flash", "", false, "https://aistudio.google.com/api-keys"));
        d.add(Provider.make("OpenRouter — نماذج :free", "https://openrouter.ai/api/v1", "google/gemma-4-31b-it:free", "", false, "https://openrouter.ai/settings/keys"));
        d.add(Provider.make("DeepSeek", "https://api.deepseek.com", "deepseek-chat", "", false, "https://platform.deepseek.com/api_keys"));
        saveProvidersRaw(c, d);
        return d;
    }

    private static boolean needsLabelMigration(List<Provider> raw, List<Provider> clean) {
        if (raw.size() != clean.size()) return true;
        for (int i = 0; i < raw.size(); i++) {
            String a = raw.get(i).name == null ? "" : raw.get(i).name;
            String b = clean.get(i).name == null ? "" : clean.get(i).name;
            if (!a.equals(b)) return true;
        }
        return false;
    }

    public static void ensureRecommendedFreeProviders(Context c) {
        try {
            ensureFreeRotationBackup(c);
            List<Provider> ps = providers(c);
            boolean changed = false;
            for (Provider p : ps) {
                String b = p.base == null ? "" : p.base;
                if (p.keyUrl == null) p.keyUrl = "";
                String u = p.keyUrl;
                if (u.isEmpty() && b.contains("pollinations.ai")) { p.keyUrl = "https://enter.pollinations.ai/?ref=classic"; changed = true; }
                else if (u.isEmpty() && b.contains("generativelanguage.googleapis.com")) { p.keyUrl = "https://aistudio.google.com/api-keys"; changed = true; }
                else if (u.isEmpty() && b.contains("openrouter.ai")) { p.keyUrl = "https://openrouter.ai/settings/keys"; changed = true; }
                else if (u.isEmpty() && b.contains("api.deepseek.com")) { p.keyUrl = "https://platform.deepseek.com/api_keys"; changed = true; }
                if (b.contains("openrouter.ai") && p.model.contains("deepseek-chat-v3-0324:free")) { p.model = "google/gemma-4-31b-it:free"; changed = true; }
                if (b.contains("generativelanguage.googleapis.com") && p.model.contains("gemini-2.5-flash")) { p.model = "gemini-3.8-flash"; changed = true; }
            }
            if (!hasBase(ps, "opencode.ai/zen")) {
                ps.add(Provider.make("OpenCode Zen (Auto-Routing)",
                        "https://opencode.ai/zen/v1", "big-pickle", "public", true, "https://opencode.ai/auth"));
                changed = true;
            }
            if (!hasBase(ps, "playground.ai.cloudflare.com")) {
                Provider cf1 = Provider.make("HEROES Cloudflare (Auto-Routing)",
                        "wss://playground.ai.cloudflare.com", "glm-4.7-flash", "", true);
                cf1.kind = "cloudflare";
                ps.add(cf1);
                changed = true;
            }
            if (!hasBase(ps, "models.github.ai")) {
                ps.add(Provider.make("GitHub Models — GPT-4.1 mini (مجاني برمز GitHub)",
                        "https://models.github.ai/inference", "openai/gpt-4.1-mini", "", false,
                        "https://github.com/settings/tokens"));
                changed = true;
            }
            if (!hasBase(ps, "api.bazaarlink.ai")) {
                ps.add(Provider.make("BazaarLink — 130 نموذجًا", "https://api.bazaarlink.ai/v1",
                        "glm-4.7-flash", "", false, "https://bazaarlink.ai/keys"));
                changed = true;
            }
            if (!hasBase(ps, "chatgpt-proxy-chi-five")) {
                ps.add(Provider.make("Heroes Free GPT (Auto-Routing)",
                        "https://chatgpt-proxy-chi-five.vercel.app/v1", "gpt-4o", "", true));
                changed = true;
            }
            if (!hasBase(ps, "apigpt6")) {
                ps.add(Provider.makeSimple("apigpt6 — مجاني بلا مفتاح",
                        "https://apigpt6.vercel.app"));
                changed = true;
            }
            String apinexKey = KeyConfig.key(c, "apinex");
            if (!apinexKey.isEmpty() && !hasBase(ps, "api.apinex.bond")) {
                ps.add(Provider.make("APInex \u2014 Kimi K3 (\u0645\u062c\u0627\u0646\u064a)", "https://api.apinex.bond/v1", "free/kimi-k3", apinexKey, false, "https://apinex.bond/keys"));
                ps.add(Provider.make("APInex \u2014 GPT-6 Luna (\u0645\u062c\u0627\u0646\u064a)", "https://api.apinex.bond/v1", "free/gpt-6-luna", apinexKey, false, "https://apinex.bond/keys"));
                ps.add(Provider.make("APInex \u2014 HY4 (1M \u0633\u064a\u0627\u0642)", "https://api.apinex.bond/v1", "free/hy4", apinexKey, false, "https://apinex.bond/keys"));
                ps.add(Provider.make("APInex \u2014 Claude Sonnet 5.5", "https://api.apinex.bond/v1", "claude-sonnet-5.5", apinexKey, false, "https://apinex.bond/keys"));
                changed = true;
            }
            if (!hasBase(ps, "chat.qwen.ai")) {
                Provider q1 = Provider.make("Qwen Guest (Auto-Routing)",
                        "https://chat.qwen.ai/api/v2", "qwen3.7-plus", "", true);
                q1.kind = "qwen_guest";
                ps.add(q1);
                changed = true;
            }
            if (!hasBase(ps, "blockrun.ai")) {
                ps.add(Provider.make("BlockRun \u2014 GPT-OSS-120B \u0645\u062c\u0627\u0646\u064a \u0628\u0644\u0627 \u0645\u0641\u062a\u0627\u062d",
                        "https://blockrun.ai/api/v1", "nvidia/gpt-oss-120b", "", true));
                changed = true;
            }
            if (!hasBase(ps, "kepler.ai.cloud.ovh.net")) {
                ps.add(Provider.make("OVH \u2014 GPT-OSS-120B \u0645\u062c\u0627\u0646\u064a \u0628\u0644\u0627 \u0645\u0641\u062a\u0627\u062d",
                        "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1", "gpt-oss-120b", "", true));
                changed = true;
            }
            if (!hasBase(ps, "api.freeapikeyllm.com")) {
                ps.add(Provider.make("FreeAI Keyless \u2014 35B \u0645\u062c\u0627\u0646\u064a \u0628\u0644\u0627 \u0645\u0641\u062a\u0627\u062d",
                        "https://api.freeapikeyllm.com/v1", "free-ai", "free", false));
                changed = true;
            }
            if (!hasBase(ps, "api.llm7.io")) {
                Provider llm7 = Provider.make("LLM7.io — مجهول ومجاني بلا حساب",
                        "https://api.llm7.io/v1", "gpt-4.1-nano-2025-04-14", "unused", true, "https://llm7.io");
                ps.add(llm7);
                changed = true;
            } else {
                for (Provider p : ps) {
                    if (p.base != null && p.base.contains("api.llm7.io")) {
                        if (!p.noKeyNeeded || p.key == null || p.key.trim().isEmpty()
                                || p.key.trim().equals("free")) {
                            p.noKeyNeeded = true;
                            if (p.key == null || p.key.trim().isEmpty()) p.key = "unused";
                            changed = true;
                        }
                    }
                }
            }
            if (!hasBase(ps, "pollinations.ai")) {
                ps.add(0, Provider.freeDefault());
                changed = true;
            }
            if (!hasBase(ps, "api.groq.com")) {
                ps.add(Provider.make("Groq — مجاني فائق السرعة", "https://api.groq.com/openai/v1",
                        "llama-3.3-70b-versatile", "", false, "https://console.groq.com/keys"));
                ps.add(Provider.make("Cerebras — مجاني (1M يوميًا)", "https://api.cerebras.ai/v1",
                        "llama-3.3-70b", "", false, "https://cloud.cerebras.ai"));
                ps.add(Provider.make("Hugging Face — مجاني", "https://router.huggingface.co/v1",
                        "meta-llama/Llama-3.3-70B-Instruct", "", false, "https://huggingface.co/settings/tokens"));
                ps.add(Provider.make("Mistral — مجاني (La Plateforme)", "https://api.mistral.ai/v1",
                        "mistral-small-latest", "", false, "https://console.mistral.ai/api-keys"));
                ps.add(Provider.make("Cohere — تجربة مجانية", "https://api.cohere.ai/compatibility/v1",
                        "command-r7b-12-2024", "", false, "https://dashboard.cohere.com/api-keys"));
                ps.add(Provider.make("Together AI — 5$ رصيد مجاني", "https://api.together.xyz/v1",
                        "meta-llama/Llama-3.3-70B-Instruct-Turbo", "", false, "https://api.together.ai/settings/api-keys"));
                ps.add(Provider.make("Fireworks AI — رصيد مجاني", "https://api.fireworks.ai/inference/v1",
                        "accounts/fireworks/models/llama-v3p3-70b-instruct", "", false, "https://fireworks.ai/account/api-keys"));
                ps.add(Provider.make("DeepInfra — رصيد مجاني", "https://api.deepinfra.com/v1/openai",
                        "meta-llama/Llama-3.3-70B-Instruct", "", false, "https://deepinfra.com/dash/keys"));
                ps.add(Provider.make("NVIDIA NIM — تجربة مجانية", "https://integrate.api.nvidia.com/v1",
                        "meta/llama-3.3-70b-instruct", "", false, "https://build.nvidia.com"));
                ps.add(Provider.make("SambaNova — مجاني", "https://api.sambanova.ai/v1",
                        "Meta-Llama-3.3-70B-Instruct", "", false, "https://cloud.sambanova.ai/apis"));
                changed = true;
            }
            if (applyKeyFromConfig(c, ps, "openai", "api.openai.com",
                    "OpenAI (keys.json)", "https://api.openai.com/v1", "gpt-4o-mini", "https://platform.openai.com/api-keys")) changed = true;
            if (applyKeyFromConfig(c, ps, "anthropic", "api.anthropic.com",
                    "Anthropic Claude (keys.json)", "https://api.anthropic.com", "claude-sonnet-4-20250514", "https://console.anthropic.com/settings/keys", "anthropic")) changed = true;
            if (applyKeyFromConfig(c, ps, "google", "generativelanguage.googleapis.com",
                    "Google Gemini (keys.json)", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash", "https://aistudio.google.com/api-keys")) changed = true;
            if (applyKeyFromConfig(c, ps, "groq", "api.groq.com",
                    "Groq (keys.json)", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", "https://console.groq.com/keys")) changed = true;
            if (applyKeyFromConfig(c, ps, "openrouter", "openrouter.ai",
                    "OpenRouter (keys.json)", "https://openrouter.ai/api/v1", "google/gemma-4-31b-it:free", "https://openrouter.ai/settings/keys")) changed = true;
            if (applyKeyFromConfig(c, ps, "deepseek", "api.deepseek.com",
                    "DeepSeek (keys.json)", "https://api.deepseek.com", "deepseek-chat", "https://platform.deepseek.com/api_keys")) changed = true;
            if (applyKeyFromConfig(c, ps, "xai", "api.x.ai",
                    "xAI Grok (keys.json)", "https://api.x.ai/v1", "grok-3-mini", "https://console.x.ai")) changed = true;
            if (applyKeyFromConfig(c, ps, "gh_token", "models.github.ai",
                    "GitHub Models (keys.json)", "https://models.github.ai/inference", "openai/gpt-4.1-mini", "https://github.com/settings/tokens")) changed = true;

            String ollamaUrl = KeyConfig.key(c, "ollama_url");
            if (!ollamaUrl.isEmpty() && !hasBase(ps, "11434")) {
                Provider ol = Provider.make("Ollama Local (GGUF / 127.0.0.1)", ollamaUrl, "gemma4:e2b", "ollama", true);
                ol.enabled = false; // enabled manually when local server is running
                ps.add(ol);
                changed = true;
            }
            String llamaUrl = KeyConfig.key(c, "llama_url");
            if (!llamaUrl.isEmpty() && !hasBase(ps, ":8080")) {
                Provider ll = Provider.make("llama.cpp Local Server (GGUF)", llamaUrl, "local-model", "local", true);
                ll.enabled = false;
                ps.add(ll);
                changed = true;
            }
            if (changed) saveProviders(c, ps);
        } catch (Exception ignored) { }
    }

    private static boolean applyKeyFromConfig(Context c, List<Provider> ps, String keyId,
                                              String baseMatch, String label, String baseUrl,
                                              String defaultModel, String keyUrl) {
        return applyKeyFromConfig(c, ps, keyId, baseMatch, label, baseUrl, defaultModel, keyUrl, null);
    }

    private static boolean applyKeyFromConfig(Context c, List<Provider> ps, String keyId,
                                              String baseMatch, String label, String baseUrl,
                                              String defaultModel, String keyUrl, String kind) {
        String val = KeyConfig.key(c, keyId);
        if (val.isEmpty()) return false;
        boolean found = false;
        boolean dirty = false;
        for (Provider p : ps) {
            if (p.base != null && p.base.contains(baseMatch)) {
                found = true;
                if (p.key == null || p.key.trim().isEmpty()) {
                    p.key = val;
                    p.enabled = true;
                    if (kind != null) p.kind = kind;
                    dirty = true;
                }
            }
        }
        if (!found) {
            Provider np = Provider.make(label, baseUrl, defaultModel, val, false, keyUrl);
            if (kind != null) np.kind = kind;
            ps.add(np);
            dirty = true;
        }
        return dirty;
    }

    private static boolean hasBase(List<Provider> ps, String basePart) {
        for (Provider p : ps) if (p.base != null && p.base.contains(basePart)) return true;
        return false;
    }

    public static void ensureFreeRotationBackup(Context c) {
        try {
            List<Provider> ps = providers(c);
            if (!hasBase(ps, "pollinations.ai")) {
                ps.add(0, Provider.freeDefault());
                saveProviders(c, ps);
            }
        } catch (Exception ignored) { }
    }

    public static void saveProviders(Context c, List<Provider> providers) {
        saveProvidersRaw(c, ProviderLoadBalancer.deduplicateAndConsolidate(providers));
    }

    private static void saveProvidersRaw(Context c, List<Provider> providers) {
        try {
            JSONArray a = new JSONArray();
            for (Provider p : providers) a.put(p.toJson());
            write(file(c, PROVIDERS), a.toString());
        } catch (Exception ignored) {
        }
    }

    private static File runsDir(Context c) {
        File d = new File(baseDir(c), "runs");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static Run newRun(Context c, String goal, List<Hero> team) {
        Run r = new Run();
        r.id = String.valueOf(System.currentTimeMillis());
        r.goal = goal;
        r.createdAt = System.currentTimeMillis();
        for (Hero h : team) {
            r.heroes.add(h);
            Run.Result res = new Run.Result();
            res.heroId = h.id;
            r.results.add(res);
        }
        saveRun(c, r);
        return r;
    }

    public static Run loadRun(Context c, String id) {
        try {
            String s = read(new File(runsDir(c), id + ".json"));
            if (s.isEmpty()) return null;
            JSONObject o = new JSONObject(s);
            Run r = new Run();
            r.id = o.getString("id");
            r.goal = o.optString("goal", "");
            r.createdAt = o.optLong("createdAt", 0);
            r.stage = o.optInt("stage", 0);
            r.heroes = Hero.fromJsonArray(o.optJSONArray("heroes"));
            JSONArray rs = o.optJSONArray("results");
            if (rs != null) {
                for (int i = 0; i < rs.length(); i++) {
                    JSONObject ro = rs.getJSONObject(i);
                    Run.Result res = new Run.Result();
                    res.heroId = ro.optString("heroId");
                    res.status = ro.optInt("status", 0);
                    res.output = ro.optString("output");
                    res.error = ro.optString("error");
                    r.results.add(res);
                }
            }
            return r;
        } catch (Exception e) {
            return null;
        }
    }

    public static void saveRun(Context c, Run r) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", r.id);
            o.put("goal", r.goal);
            o.put("createdAt", r.createdAt);
            o.put("stage", r.stage);
            JSONArray hs = new JSONArray();
            for (Hero h : r.heroes) hs.put(h.toJson());
            o.put("heroes", hs);
            JSONArray rs = new JSONArray();
            for (Run.Result res : r.results) {
                JSONObject ro = new JSONObject();
                ro.put("heroId", res.heroId);
                ro.put("status", res.status);
                ro.put("output", res.output);
                ro.put("error", res.error);
                rs.put(ro);
            }
            o.put("results", rs);
            write(new File(runsDir(c), r.id + ".json"), o.toString());
        } catch (Exception ignored) {
        }
    }

    public static List<Run> runs(Context c) {
        List<Run> out = new ArrayList<>();
        File[] files = runsDir(c).listFiles();
        if (files != null) {
            for (File f : files) {
                Run r = loadRun(c, f.getName().replace(".json", ""));
                if (r != null) out.add(r);
            }
        }
        java.util.Collections.sort(out, (a, b) -> Long.compare(b.createdAt, a.createdAt));
        return out;
    }

    public static void deleteRun(Context c, String id) {
        new File(runsDir(c), id + ".json").delete();
    }

    public static class SavedChat {
        public String id;
        public String title;
        public String text;
        public long createdAt;
        public long updatedAt;
        public String mode = "chat";
        public boolean archived = false;
        public String messages = "";
        public String preview = "";
        public boolean saved = true;
    }

    private static File settingsFile(Context c) {
        File d = new File(c.getFilesDir(), "data");
        if (!d.exists()) d.mkdirs();
        return new File(d, "settings.json");
    }

    private static final Object SETTINGS_LOCK = new Object();

    private static JSONObject readSettings(Context c) throws Exception {
        File f = settingsFile(c);
        if (!f.exists()) return new JSONObject();
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[(int) f.length()];
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off, buf.length - off);
                if (n < 0) break;
                off += n;
            }
            return new JSONObject(new String(buf, 0, off, StandardCharsets.UTF_8));
        } finally {
            in.close();
        }
    }

    /** Writes the settings through a temporary file, so a kill in the middle leaves the old file whole. */
    private static void writeSettings(Context c, JSONObject o) throws Exception {
        File f = settingsFile(c);
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(o.toString().getBytes(StandardCharsets.UTF_8));
        } finally {
            out.close();
        }
        if (!tmp.renameTo(f)) {
            FileOutputStream direct = new FileOutputStream(f);
            try {
                direct.write(o.toString().getBytes(StandardCharsets.UTF_8));
            } finally {
                direct.close();
            }
            tmp.delete();
        }
    }

    /**
     * Reads one setting. v31: credentials ({@link SecretCodec#isSecretKey}) are stored encrypted
     * with a key in the Android Keystore; this returns their plain text. A credential an older
     * version left as plain text is sealed on this first read.
     */
    public static String setting(Context c, String key) {
        synchronized (SETTINGS_LOCK) {
            try {
                JSONObject o = readSettings(c);
                String raw = o.optString(key, "");
                if (raw.isEmpty() || !SecretCodec.isSecretKey(key)) return raw;
                if (SecretCodec.isSealed(raw)) return SecretStore.open(key, raw);
                String sealed = SecretStore.seal(key, raw);
                if (SecretCodec.isSealed(sealed)) {
                    try {
                        o.put(key, sealed);
                        writeSettings(c, o);
                    } catch (Exception ignored) { }
                }
                return raw;
            } catch (Exception e) {
                return "";
            }
        }
    }

    public static void setSetting(Context c, String key, String value) {
        synchronized (SETTINGS_LOCK) {
            try {
                JSONObject o;
                try {
                    o = readSettings(c);
                } catch (org.json.JSONException damaged) {
                    // An unreadable file used to block every later save. Keep it aside and start
                    // a new one; a read error of another kind leaves the file alone.
                    File f = settingsFile(c);
                    f.renameTo(new File(f.getParentFile(), f.getName() + ".bad"));
                    o = new JSONObject();
                }
                String v = value == null ? "" : value;
                o.put(key, SecretCodec.isSecretKey(key) ? SecretStore.seal(key, v) : v);
                writeSettings(c, o);
            } catch (Exception ignored) {
            }
        }
    }

    /** v31: what is on disk for a setting, for the self-test (shows whether a credential is sealed). */
    static String rawSetting(Context c, String key) {
        synchronized (SETTINGS_LOCK) {
            try {
                return readSettings(c).optString(key, "");
            } catch (Exception e) {
                return "";
            }
        }
    }

    /** v31, self-test only: writes a value exactly as given, the way versions before v31 stored credentials. */
    static void putRawForTest(Context c, String key, String value) {
        synchronized (SETTINGS_LOCK) {
            try {
                JSONObject o = readSettings(c);
                o.put(key, value == null ? "" : value);
                writeSettings(c, o);
            } catch (Exception ignored) {
            }
        }
    }

    /** v31: seals every credential an older version left as plain text. Returns how many were sealed. */
    static int sealLegacySecrets(Context c) {
        // The first use of the Keystore can take a moment: do it before taking the lock.
        if (!SecretStore.available()) return 0;
        synchronized (SETTINGS_LOCK) {
            try {
                JSONObject o = readSettings(c);
                int n = 0;
                java.util.List<String> names = new java.util.ArrayList<>();
                for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) names.add(it.next());
                for (String name : names) {
                    if (!SecretCodec.isSecretKey(name)) continue;
                    String raw = o.optString(name, "");
                    if (raw.isEmpty() || SecretCodec.isSealed(raw)) continue;
                    String sealed = SecretStore.seal(name, raw);
                    if (SecretCodec.isSealed(sealed)) {
                        o.put(name, sealed);
                        n++;
                    }
                }
                if (n > 0) writeSettings(c, o);
                return n;
            } catch (Exception e) {
                return 0;
            }
        }
    }

    private static File chatsDir(Context c) {
        File d = new File(baseDir(c), "chats");
        if (!d.exists()) d.mkdirs();
        // Keep the original persistent-history path. Returning a nested
        // "chats/chats" directory that is never created silently discarded
        // every automatic save (the FileOutputStream exception was swallowed).
        return d;
    }

    public static String newChatId() {
        return System.currentTimeMillis() + "_" + (int) (Math.random() * 9999);
    }

    public static SavedChat loadChat(Context c, String id) {
        try {
            File f = new File(chatsDir(c), id + ".json");
            if (!f.exists() && !new File(f.getPath() + ".bak").exists()) return null;
            JSONObject o = new JSONObject(readChat(f));
            return chatFromJson(o, f);
        } catch (Exception e) {
            return null;
        }
    }

    public static SavedChat saveChat(Context c, String title, String text) {
        return upsertChat(c, null, title, text, "chat");
    }

    public static SavedChat upsertChat(Context c, String id, String title, String text, String mode) {
        return upsertChat(c, id, title, text, mode, null);
    }

    public static SavedChat upsertChat(Context c, String id, String title, String text,
                                       String mode, String messagesJson) {
        SavedChat sc = id == null || id.isEmpty() ? null : loadChat(c, id);
        if (sc == null) {
            sc = new SavedChat();
            sc.id = id == null || id.isEmpty() ? newChatId() : id;
            sc.createdAt = System.currentTimeMillis();
            sc.archived = false;
        }
        sc.title = title == null ? "" : title;
        sc.text = text == null ? "" : text;
        sc.mode = mode == null || mode.isEmpty() ? "chat" : mode;
        if (messagesJson != null) sc.messages = messagesJson;
        sc.updatedAt = System.currentTimeMillis();
        sc.saved = writeChat(c, sc);
        return sc;
    }

    public static void renameChat(Context c, String id, String title) {
        SavedChat sc = loadChat(c, id);
        if (sc == null) return;
        sc.title = title == null ? "" : title;
        sc.updatedAt = System.currentTimeMillis();
        writeChat(c, sc);
    }

    public static void setChatArchived(Context c, String id, boolean archived) {
        SavedChat sc = loadChat(c, id);
        if (sc == null) return;
        sc.archived = archived;
        sc.updatedAt = System.currentTimeMillis();
        writeChat(c, sc);
    }

    private static String readChat(File file) throws Exception {
        android.util.AtomicFile atomic = new android.util.AtomicFile(file);
        try (InputStream in = atomic.openRead(); java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192]; int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        }
    }

    private static boolean writeChat(Context c, SavedChat sc) {
        android.util.AtomicFile atomic = new android.util.AtomicFile(new File(chatsDir(c), sc.id + ".json"));
        FileOutputStream out = null;
        try {
            JSONObject o = new JSONObject();
            o.put("id", sc.id);
            o.put("title", sc.title);
            o.put("text", sc.text);
            o.put("createdAt", sc.createdAt);
            o.put("updatedAt", sc.updatedAt);
            o.put("mode", sc.mode == null ? "chat" : sc.mode);
            o.put("archived", sc.archived);
            o.put("messages", sc.messages == null ? "" : sc.messages);
            out = atomic.startWrite();
            out.write(o.toString().getBytes(StandardCharsets.UTF_8));
            atomic.finishWrite(out);
            return true;
        } catch (Exception e) {
            if (out != null) atomic.failWrite(out);
            return false;
        }
    }

    public static List<SavedChat> chats(Context c) {
        List<SavedChat> out = new ArrayList<>();
        File[] files = chatsDir(c).listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.getName().endsWith(".json")) continue;
                try {
                    SavedChat sc = chatFromJson(new JSONObject(readChat(f)), f);
                    if (sc != null) out.add(sc);
                } catch (Exception ignored) {
                }
            }
        }
        java.util.Collections.sort(out, (a, b) -> Long.compare(
                b.updatedAt > 0 ? b.updatedAt : b.createdAt,
                a.updatedAt > 0 ? a.updatedAt : a.createdAt));
        return out;
    }

    public static List<SavedChat> activeChats(Context c) {
        List<SavedChat> out = new ArrayList<>();
        for (SavedChat sc : chats(c)) if (!sc.archived) out.add(sc);
        return out;
    }

    public static List<SavedChat> archivedChats(Context c) {
        List<SavedChat> out = new ArrayList<>();
        for (SavedChat sc : chats(c)) if (sc.archived) out.add(sc);
        return out;
    }

    private static SavedChat chatFromJson(JSONObject o, File f) {
        SavedChat sc = new SavedChat();
        sc.id = o.optString("id", f.getName().replace(".json", ""));
        sc.title = o.optString("title", "");
        sc.text = o.optString("text", "");
        sc.createdAt = o.optLong("createdAt", 0);
        sc.updatedAt = o.optLong("updatedAt", sc.createdAt);
        sc.mode = o.optString("mode", "chat");
        sc.archived = o.optBoolean("archived", false);
        sc.messages = o.optString("messages", "");
        sc.preview = sc.text.length() > 140 ? sc.text.substring(0, 140) + "…" : sc.text;
        return sc;
    }

    /** v52: wipes every saved chat (active + archived) from disk. */
    public static void clearAllChats(Context c) {
        File[] files = chatsDir(c).listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.getName().endsWith(".json")) f.delete();
            }
        }
    }

    public static void deleteChat(Context c, String id) {
        // v63 (pack 3.8): a deleted conversation must not keep a background job, sandbox
        // process or streaming socket alive — cancel its execution before the record goes.
        SessionExecutionManager.remove(id, null);
        new File(chatsDir(c), id + ".json").delete();
    }
}
