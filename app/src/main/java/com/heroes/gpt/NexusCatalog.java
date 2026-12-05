package com.heroes.gpt;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * NEXUS — كتالوج النماذج الموحّد في HEROESGPT.
 *
 * يجمع النماذج المجانية/بلا مفتاح التي يوفّرها المجتمع مع نماذج Puter الرسمية
 * ونماذج AndroidHarness المحلية. لا يدّعي توفّر خدمة إلا إذا كان لها مسار
 * استخدام حقيقي داخل التطبيق. الكتالوج الحي يُجلب من Kilo وPollinations.
 */
public final class NexusCatalog {

    public static final String KILO_BASE = "https://api.kilo.ai/api/gateway";
    public static final String POLLINATIONS_BASE = "https://text.pollinations.ai/openai";
    public static final String LLM7_BASE = "https://api.llm7.io/v1";
    public static final String OVH_BASE = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1";
    private static final String CACHE = "nexus_models_v10_omega";
    private static final String CACHE_AT = "nexus_models_at_v10_omega";

    public interface RefreshListener {
        void onProgress(String message);
        void onDone(List<NexusModel> models, String status);
    }

    private NexusCatalog() { }

    private static NexusModel m(String id, String provider, String base, String note,
                                 boolean reasoning, boolean vision, boolean tools,
                                 long context) {
        NexusModel m = new NexusModel(id, provider, base, note);
        m.reasoning = reasoning;
        m.vision = vision;
        m.tools = tools;
        m.context = context;
        m.keyless = true;
        return m;
    }

    private static NexusModel puter(String id, String note, boolean reasoning, boolean vision) {
        NexusModel m = m(id, "Puter · official user allowance", "", note,
                reasoning, vision, true, 0);
        m.keyless = true;
        return m;
    }

    /** نماذج مثبتة المسار داخل التطبيق، حتى قبل جلب الكتالوج الحي. */
    public static List<NexusModel> bundled() {
        List<NexusModel> out = new ArrayList<>();
        out.add(m("kilo-auto/free", "Harness · Kilo", KILO_BASE,
                "موجّه مجاني تلقائي من AndroidHarness · ~200 طلب/ساعة لكل IP",
                true, false, true, 0));
        out.add(m("openai-fast", "Pollinations", POLLINATIONS_BASE,
                "سريع ومجهول · ~4 طلبات/دقيقة لكل IP · ضمن مسار Harness",
                false, true, true, 128000));
        out.add(m("gpt-oss-20b", "Pollinations", POLLINATIONS_BASE,
                "GPT-OSS مفتوح · مجهول بلا حساب أو مفتاح",
                true, false, true, 131072));
        out.add(m("qwen-coder", "Pollinations", POLLINATIONS_BASE,
                "نموذج برمجي مجهول بلا مفتاح", true, false, true, 131072));
        out.add(m("mistral", "Pollinations", POLLINATIONS_BASE,
                "Mistral · مجاني مجهول", false, false, true, 131072));
        out.add(m("llama", "Pollinations", POLLINATIONS_BASE,
                "Llama · مجاني مجهول", false, false, true, 131072));
        out.add(m("deepseek", "Pollinations", POLLINATIONS_BASE,
                "DeepSeek · مجاني مجهول", true, false, true, 131072));
        out.add(m("gemini-fast", "Pollinations", POLLINATIONS_BASE,
                "Gemini سريع مجهول عند توفره", true, true, true, 1000000));
        out.add(m("claude-fast", "Pollinations", POLLINATIONS_BASE,
                "Claude سريع مجهول عند توفره", true, true, true, 200000));

        out.add(m("gpt-4.1-nano-2025-04-14", "LLM7", LLM7_BASE,
                "مجهول بلا حساب · الرمز الموثق unused", false, false, true, 1047576));
        out.add(m("gpt-4o-mini", "LLM7", LLM7_BASE,
                "مجهول بلا حساب · خفيف وسريع", false, true, true, 128000));
        out.add(m("qwen2.5-coder-32b-instruct", "LLM7", LLM7_BASE,
                "Qwen Coder · مجهول", false, false, true, 131072));
        out.add(m("deepseek-r1", "LLM7", LLM7_BASE,
                "DeepSeek R1 · استدلال مجهول", true, false, true, 131072));
        out.add(m("llama-3.3-70b-instruct-fp8-fast", "LLM7", LLM7_BASE,
                "Llama 3.3 70B · مجهول", false, false, true, 131072));
        out.add(m("mistral-small-3.1-24b-instruct", "LLM7", LLM7_BASE,
                "Mistral Small · مجهول", false, true, true, 131072));

        out.add(m("gpt-oss-120b", "OVHcloud", OVH_BASE,
                "GPT-OSS 120B · مجهول · طلبان/دقيقة لكل IP",
                true, false, true, 131072));
        out.add(m("gpt-oss-20b", "OVHcloud", OVH_BASE,
                "GPT-OSS 20B · مجهول", true, false, true, 131072));
        out.add(m("qwen3-coder-30b-a3b-instruct", "OVHcloud", OVH_BASE,
                "Qwen3 Coder · مجهول", true, false, true, 262144));
        out.add(m("deepseek-r1-distill-llama-70b", "OVHcloud", OVH_BASE,
                "DeepSeek R1 Distill · مجهول", true, false, true, 131072));

        out.add(m("qwen3.7-plus", "Qwen Guest", "https://chat.qwen.ai/api/v2",
                "ضيف رسمي بلا حساب أو مفتاح", true, false, true, 131072));
        out.add(m("qwen3.8-max", "Qwen Guest", "https://chat.qwen.ai/api/v2",
                "ضيف رسمي بلا حساب أو مفتاح", true, false, true, 262144));

        out.add(puter("openai/gpt-5.4-nano", "GPT · ضمن الرصيد المجاني لمستخدم Puter", true, true));
        out.add(puter("openai/gpt-4o-mini", "GPT-4o mini · Puter رسمي بلا مفتاح تطبيق", false, true));
        out.add(puter("z-ai/glm-5.3", "GLM · Puter رسمي", true, false));
        out.add(puter("qwen/qwen3-coder", "Qwen3 Coder · Puter رسمي", true, false));
        out.add(puter("google/gemini-3.5-flash-lite", "Gemini · Puter رسمي", true, true));
        out.add(puter("anthropic/claude-sonnet-5-5", "Claude · Puter رسمي", true, true));

        // Offline/local Ollama route. These are real Ollama model tags; the user
        // runs Ollama in Termux or on a reachable host and pulls the model once.
        String ollama = "http://127.0.0.1:11434/v1";
        out.add(m("llama3.2:3b", "Ollama · on-device", ollama,
                "محلي عبر Ollama · يحتاج سحب النموذج مرة واحدة ثم يعمل دون إنترنت", false, false, true, 131072));
        out.add(m("qwen2.5-coder:7b", "Ollama · on-device", ollama,
                "نموذج برمجي محلي · يعمل دون إنترنت بعد pull", true, false, true, 131072));
        out.add(m("qwen3:4b", "Ollama · on-device", ollama,
                "Qwen محلي خفيف مع thinking", true, false, true, 40960));
        out.add(m("deepseek-r1:8b", "Ollama · on-device", ollama,
                "استدلال محلي عبر Ollama", true, false, true, 131072));
        out.add(m("mistral:7b", "Ollama · on-device", ollama,
                "Mistral محلي للأجهزة المتوسطة", false, false, true, 32768));
        out.add(m("gemma3:4b", "Ollama · on-device", ollama,
                "Gemma محلي نصي ورؤية عند دعم runtime", true, true, true, 131072));
        out.add(m("phi4-mini:3.8b", "Ollama · on-device", ollama,
                "Phi محلي صغير للاستدلال", true, false, true, 131072));
        out.add(m("smollm2:1.7b", "Ollama · on-device", ollama,
                "نموذج محلي منخفض الذاكرة", false, false, true, 8192));
        out.add(m("codellama:7b", "Ollama · on-device", ollama,
                "مساعد برمجة محلي", false, false, true, 16384));
        out.add(m("llava:7b", "Ollama · on-device", ollama,
                "رؤية محلية عبر Ollama", false, true, false, 4096));
        out.add(m("starcoder2:7b", "Ollama · on-device", ollama,
                "إكمال وتوليد كود محلي", false, false, false, 16384));
        return dedupe(out);
    }

    private static List<NexusModel> dedupe(List<NexusModel> in) {
        Map<String, NexusModel> map = new LinkedHashMap<>();
        for (NexusModel m : in) {
            String k = m.provider + "|" + m.id;
            if (!map.containsKey(k)) map.put(k, m);
        }
        return new ArrayList<>(map.values());
    }

    public static List<NexusModel> load(Context c) {
        List<NexusModel> cached = NexusModel.listFromJson(Stores.setting(c, CACHE));
        return cached.isEmpty() ? bundled() : cached;
    }

    public static long refreshedAt(Context c) {
        try { return Long.parseLong(Stores.setting(c, CACHE_AT)); }
        catch (Exception e) { return 0; }
    }

    public static List<NexusModel> filter(List<NexusModel> all, String query, String filter) {
        List<NexusModel> out = new ArrayList<>();
        for (NexusModel m : all) {
            if (!m.matches(query)) continue;
            if ("reasoning".equals(filter) && !m.reasoning) continue;
            if ("coding".equals(filter) && !isCoding(m)) continue;
            if ("vision".equals(filter) && !m.vision) continue;
            if ("tools".equals(filter) && !m.tools) continue;
            if ("puter".equals(filter) && !m.provider.startsWith("Puter")) continue;
            if ("keyless".equals(filter) && !m.keyless) continue;
            out.add(m);
        }
        return out;
    }

    public static boolean isCoding(NexusModel m) {
        String s = (m.id + " " + m.name + " " + m.note).toLowerCase(Locale.US);
        return s.contains("coder") || s.contains("code") || s.contains("codestral")
                || s.contains("deepseek") || s.contains("gpt-oss");
    }

    public static boolean isPuter(NexusModel m) {
        return m != null && m.provider != null && m.provider.startsWith("Puter");
    }

    public static void ensureCoreProviders(Context c) {
        List<Provider> ps = Stores.providers(c);
        boolean changed = false;
        if (!hasModel(ps, "kilo-auto/free")) {
            ps.add(0, m("kilo-auto/free", "Harness · Kilo", KILO_BASE,
                    "AndroidHarness keyless router", true, false, true, 0).toProvider());
            changed = true;
        }
        if (changed) Stores.saveProviders(c, ps);
    }

    private static boolean hasModel(List<Provider> ps, String model) {
        for (Provider p : ps) if (model.equals(p.model)) return true;
        return false;
    }

    /** يضيف النموذج كاتصال حقيقي قابل للاستخدام في شاشة المحادثة. */
    public static Provider activate(Context c, NexusModel model) {
        Provider p = model.toProvider();
        if (model.provider.startsWith("Qwen")) p.kind = "qwen_guest";
        p.noKeyNeeded = model.keyless;
        List<Provider> ps = Stores.providers(c);
        List<Provider> next = new ArrayList<>();
        boolean replaced = false;
        for (Provider old : ps) {
            if (old.id.equals(p.id)) { next.add(p); replaced = true; }
            else next.add(old);
        }
        if (!replaced) next.add(0, p);
        Stores.saveProviders(c, next);
        Stores.setSetting(c, "selected_provider", p.id);
        return p;
    }

    /** يجلب الكتالوج الحي من Kilo وPollinations دون مفاتيح أو حسابات. */
    public static void refresh(Context c, RefreshListener listener) {
        Handler ui = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            List<NexusModel> base = bundled();
            List<NexusModel> merged = new ArrayList<>();
            for (NexusModel m : base) {
                if (!m.provider.startsWith("Harness") && !m.provider.startsWith("Pollinations")) {
                    merged.add(m);
                }
            }
            String status = "";
            try {
                ui.post(() -> listener.onProgress("Refreshing Kilo free catalog…"));
                List<NexusModel> kilo = fetchKilo();
                merged.addAll(kilo);
                status = "Kilo: " + kilo.size() + " free models";
            } catch (Exception e) {
                for (NexusModel m : base) if (m.provider.startsWith("Harness")) merged.add(m);
                status = "Kilo unavailable — bundled catalog kept";
            }
            try {
                ui.post(() -> listener.onProgress("Refreshing Pollinations models…"));
                List<NexusModel> poll = fetchPollinations();
                if (!poll.isEmpty()) {
                    List<NexusModel> without = new ArrayList<>();
                    for (NexusModel m : merged) {
                        if (!m.provider.startsWith("Pollinations")) without.add(m);
                    }
                    without.addAll(poll);
                    merged.clear();
                    merged.addAll(without);
                    status += " · Pollinations: " + poll.size();
                }
            } catch (Exception ignored) { }
            List<NexusModel> result = dedupe(merged);
            Collections.sort(result, (a, b) -> {
                if (a.id.equals("kilo-auto/free")) return -1;
                if (b.id.equals("kilo-auto/free")) return 1;
                int p = a.provider.compareTo(b.provider);
                return p != 0 ? p : a.id.compareTo(b.id);
            });
            try {
                Stores.setSetting(c, CACHE, NexusModel.listToJson(result));
                Stores.setSetting(c, CACHE_AT, String.valueOf(System.currentTimeMillis()));
            } catch (Exception ignored) { }
            String finalStatus = status;
            ui.post(() -> listener.onDone(result, finalStatus));
        }).start();
    }

    private static List<NexusModel> fetchKilo() throws Exception {
        String body = get(KILO_BASE + "/models", "AndroidHarness");
        JSONObject root = new JSONObject(body);
        JSONArray data = root.optJSONArray("data");
        if (data == null) throw new Exception("Invalid Kilo catalog");
        List<NexusModel> out = new ArrayList<>();
        for (int i = 0; i < data.length(); i++) {
            JSONObject o = data.optJSONObject(i);
            if (o == null || !o.optBoolean("isFree", false)) continue;
            String id = o.optString("id", "");
            if (id.isEmpty()) continue;
            boolean tools = supports(o, "tools");
            boolean reasoning = supports(o, "reasoning") || reasoningId(id);
            boolean vision = visionId(id);
            JSONObject arch = o.optJSONObject("architecture");
            if (arch != null) {
                JSONArray in = arch.optJSONArray("input_modalities");
                if (in != null) {
                    vision = false;
                    for (int k = 0; k < in.length(); k++) {
                        if ("image".equals(in.optString(k))) vision = true;
                    }
                }
            }
            long ctx = o.optLong("context_length", 0);
            if (ctx == 0) ctx = o.optLong("context_window", 0);
            JSONObject window = o.optJSONObject("context_window");
            if (ctx == 0 && window != null) ctx = window.optLong("tokens", 0);
            NexusModel m = m(id, "Harness · Kilo", KILO_BASE,
                    "Kilo · مجاني" + (tools ? " · أدوات ووكلاء" : " · محادثة")
                            + " · ~200 طلب/ساعة", reasoning, vision, tools, ctx);
            out.add(m);
        }
        if (out.isEmpty()) throw new Exception("No free Kilo models");
        return out;
    }

    private static List<NexusModel> fetchPollinations() {
        List<NexusModel> out = new ArrayList<>();
        try {
            String body = get("https://text.pollinations.ai/models", "HeroesGPT/10");
            JSONArray a = new JSONArray(body);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("name", o.optString("id", ""));
                if (id.isEmpty()) continue;
                String desc = o.optString("description", "");
                boolean vision = o.optBoolean("vision", visionId(id));
                boolean tools = o.optBoolean("tools", true);
                boolean reasoning = o.optBoolean("reasoning", reasoningId(id));
                long ctx = o.optLong("context_window", o.optLong("context_length", 0));
                out.add(m(id, "Pollinations", POLLINATIONS_BASE,
                        (desc.isEmpty() ? "مجاني مجهول" : desc) + " · ~4 طلبات/دقيقة",
                        reasoning, vision, tools, ctx));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static boolean supports(JSONObject o, String capability) {
        JSONArray p = o.optJSONArray("supported_parameters");
        if (p == null) return false;
        for (int i = 0; i < p.length(); i++) {
            String s = p.optString(i, "");
            if (capability.equals(s)) return true;
            if ("reasoning".equals(capability) && s.contains("reasoning")) return true;
        }
        return false;
    }

    private static boolean reasoningId(String id) {
        String s = id.toLowerCase(Locale.US);
        return s.matches(".*(o1|o3|o4|gpt-5|deepseek-r1|deepseek-v4|qwen3|glm-[45]|gemini-[23]|claude|kimi|k2|nemotron|gpt-oss).*");
    }

    private static boolean visionId(String id) {
        String s = id.toLowerCase(Locale.US);
        if (s.contains("-vl") || s.contains("vision") || s.contains("omni") || s.contains("4o")
                || s.contains("gemini") || s.contains("claude") || s.contains("gpt-4-turbo")
                || s.contains("deepseek-v4-flash") || s.contains("deepseek-v4.1-flash")) return true;
        return !s.matches(".*(deepseek-(chat|coder|r1|reasoner|v[0-9])|qwen.*coder|o1-mini|codellama|mistral-(tiny|small|embed)).*");
    }

    private static String get(String url, String ua) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", ua);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("HTTP-Referer", "https://github.com/Sanuu7/AndroidHarness");
        c.setRequestProperty("X-Title", "HEROESGPT");
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) { c.disconnect(); throw new Exception("HTTP " + code); }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > 8 * 1024 * 1024) break;
        }
        in.close();
        c.disconnect();
        if (code >= 400) throw new Exception("HTTP " + code);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}