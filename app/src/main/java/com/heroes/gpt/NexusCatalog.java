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
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * NEXUS — كتالوج النماذج الموحّد في HEROESGPT v11.0 (TITAN × PROJECT OMEGA).
 *
 * يجمع النماذج المجانية/بلا مفتاح (Kilo وOpenCode Zen / Mobile وTitan Cloudflare
 * Playground وPollinations وLLM7 وOVHcloud وQwen Guest) مع نماذج Puter الرسمية
 * وفئات المفاتيح المجانية الصادقة (OpenRouter :free وGroq وCerebras وGemini
 * وGitHub Models وNVIDIA NIM وHugging Face وZ.ai) والنماذج المحلية (Ollama / OpenCode Server).
 */
public final class NexusCatalog {

    public static final String KILO_BASE = "https://api.kilo.ai/api/gateway";
    public static final String KILO_V1_BASE = "https://ai-gateway.kilo.ai/api/v1";
    public static final String OPENCODE_ZEN_BASE = "https://opencode.ai/zen/v1";
    public static final String OPENCODE_LOCAL_BASE = "http://127.0.0.1:4096/v1";
    public static final String MODELS_DEV_URL = "https://models.dev/api.json";
    public static final String CLOUDFLARE_WS = "wss://playground.ai.cloudflare.com";
    public static final String POLLINATIONS_BASE = "https://text.pollinations.ai/openai";
    public static final String LLM7_BASE = "https://api.llm7.io/v1";
    public static final String OVH_BASE = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1";
    public static final String OPENROUTER_BASE = "https://openrouter.ai/api/v1";
    public static final String GROQ_BASE = "https://api.groq.com/openai/v1";
    public static final String CEREBRAS_BASE = "https://api.cerebras.ai/v1";
    public static final String GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta/openai";
    public static final String GITHUB_MODELS_BASE = "https://models.github.ai/inference";
    public static final String NVIDIA_BASE = "https://integrate.api.nvidia.com/v1";
    public static final String HF_ROUTER_BASE = "https://router.huggingface.co/v1";
    public static final String ZAI_BASE = "https://api.z.ai/api/paas/v4";

    private static final String CACHE = "nexus_models_v11_titan";
    private static final String CACHE_AT = "nexus_models_at_v11_titan";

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

    private static NexusModel cf(String id, String note, boolean reasoning, boolean tools, long context) {
        NexusModel m = m(id, "HEROES · Cloudflare", CLOUDFLARE_WS, note, reasoning, false, tools, context);
        m.kind = "cloudflare";
        m.keyless = true;
        return m;
    }

    private static NexusModel opencode(String id, String note, boolean reasoning,
                                        boolean vision, boolean tools, long context) {
        NexusModel m = m(id, "OpenCode Zen · Mobile", OPENCODE_ZEN_BASE, note,
                reasoning, vision, tools, context);
        m.keyUrl = "https://opencode.ai/auth";
        m.keyless = true;
        return m;
    }

    private static NexusModel freeKey(String id, String provider, String base, String keyUrl,
                                       String note, boolean reasoning, boolean vision,
                                       boolean tools, long context) {
        NexusModel m = m(id, provider, base, note, reasoning, vision, tools, context);
        m.keyless = false;
        m.keyUrl = keyUrl;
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

        // 1) Keep kilo-auto/free FIRST (also verified by nexus-smoke.yml)
        out.add(m("kilo-auto/free", "HEROES · Kilo", KILO_BASE,
                "موجّه مجاني تلقائي بدون مفتاح · ~200 طلب/ساعة لكل IP",
                true, false, true, 0));

        // 1b) Gpt.Nader.heroes keyless Kilo Gateway v1 models (0 keys, 200 req/hr)
        out.add(m("nvidia/nemotron-3-ultra-550b-a55b:free", "HEROES · Kilo v1", KILO_V1_BASE,
                "نادر/Kilo · NVIDIA Nemotron 3 Ultra 550B مجاني عملاق للبرمجة والوكلاء",
                true, false, true, 262144));
        out.add(m("baidu/ernie-5.5-flash-preview:free", "HEROES · Kilo v1", KILO_V1_BASE,
                "نادر/Kilo · ERNIE 5.5 Flash مجاني سريع ومتعدد المهام",
                true, true, true, 131072));
        out.add(m("nvidia/nemotron-3.5-super-vl:free", "HEROES · Kilo v1", KILO_V1_BASE,
                "نادر/Kilo · Nemotron 3.5 Super VL (رؤية + استدلال + كود)",
                true, true, true, 131072));
        out.add(m("nvidia/nemotron-3.5-lightning:free", "HEROES · Kilo v1", KILO_V1_BASE,
                "نادر/Kilo · Nemotron 3.5 Lightning فائق السرعة",
                false, false, true, 131072));
        out.add(m("recursive/flint-v1.1:free", "HEROES · Kilo v1", KILO_V1_BASE,
                "نادر/Kilo · Recursive Flint v1.1 مجاني لهندسة البرمجيات",
                true, false, true, 131072));
        out.add(m("nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free", "HEROES · Kilo v1", KILO_V1_BASE,
                "نادر/Kilo · Nemotron 3 Nano Omni 30B Reasoning",
                true, true, true, 131072));
        out.add(m("liquid/lfm-3-1.7b:free", "HEROES · Kilo v1", KILO_V1_BASE,
                "نادر/Kilo · Liquid LFM-3 1.7B خفيف وفوري",
                false, false, true, 65536));
        out.add(m("particle-ai/particle-1:free", "HEROES · Kilo v1", KILO_V1_BASE,
                "نادر/Kilo · Particle-1 مجاني للاستدلال السريع",
                true, false, true, 131072));

        // 2) OpenCode Zen / Mobile — keyless ($0 models via opencode.ai/zen/v1, optional OPENCODE_API_KEY)
        out.add(opencode("big-pickle",
                "OpenCode Zen / Mobile · النموذج المجاني الأساسي (يدعم التفكير والأدوات · مفتاح اختياري لرفع الحد)",
                true, false, true, 200000));
        out.add(opencode("glm-5.3-flash-free",
                "OpenCode Zen / Mobile · GLM 5.3 Flash مجاني سريع للبرمجة والوكلاء (قد يخضع لحد 429 المجاني)",
                true, false, true, 200000));
        out.add(opencode("deepseek-v4.1-flash-free",
                "OpenCode Zen / Mobile · DeepSeek v4.1 Flash مجاني للاستدلال والبرمجة",
                true, true, true, 163840));
        out.add(opencode("mimo-v2.6-flash-free",
                "OpenCode Zen / Mobile · MiMo v2.6 Flash مجاني خفيف وسريع",
                true, false, true, 131072));
        out.add(opencode("mimo-v2.5-free",
                "OpenCode Zen / Mobile · MiMo v2.5 مجاني متعدد المهام",
                true, false, true, 131072));
        out.add(opencode("nemotron-3-ultra-free",
                "OpenCode Zen / Mobile · NVIDIA Nemotron 3 Ultra مجاني للاستدلال العميق",
                true, false, true, 131072));
        out.add(opencode("nemotron-3.5-lightning-free",
                "OpenCode Zen / Mobile · NVIDIA Nemotron 3.5 Lightning فائق السرعة",
                true, false, true, 131072));
        out.add(opencode("nemotron-3.5-super-vl-free",
                "OpenCode Zen / Mobile · Nemotron 3.5 Super VL (رؤية واستدلال)",
                true, true, true, 131072));
        out.add(opencode("beam-free",
                "OpenCode Zen / Mobile · Beam مجاني دوّار",
                true, false, true, 128000));
        out.add(opencode("flint-40b-free",
                "OpenCode Zen / Mobile · Flint 40B مجاني للبرمجة",
                true, false, true, 128000));
        out.add(opencode("longcat-2.5-free",
                "OpenCode Zen / Mobile · LongCat 2.5 مجاني",
                true, false, true, 128000));
        out.add(opencode("hy4-flash-free",
                "OpenCode Zen / Mobile · HY4 Flash مجاني",
                true, false, true, 256000));
        out.add(opencode("iceman-free",
                "OpenCode Zen / Mobile · Iceman مجاني",
                true, false, true, 128000));
        out.add(opencode("inkling-2-small-free",
                "OpenCode Zen / Mobile · Inkling 2 Small مجاني خفيف",
                false, false, true, 128000));
        out.add(opencode("ling-3.0-flash-fin-free",
                "OpenCode Zen / Mobile · Ling 3.0 Flash مجاني",
                true, false, true, 128000));
        out.add(opencode("muse-spark-free",
                "OpenCode Zen / Mobile · Muse Spark عبر /responses API تلقائيًا",
                true, false, true, 128000));

        // 3) HEROES native Cloudflare Workers AI Playground (WebSocket · no key)
        out.add(cf("glm-4.7-flash",
                "HEROES Cloudflare · GLM 4.7 Flash بث مباشر WebSocket بلا مفتاح",
                true, true, 131072));
        out.add(cf("glm-5.2",
                "HEROES Cloudflare · GLM 5.2 بث مباشر WebSocket بلا مفتاح",
                true, true, 131072));
        out.add(cf("@cf/meta/llama-3.3-70b-instruct-fp8-fast",
                "HEROES Cloudflare · Llama 3.3 70B FP8 سريع بلا مفتاح",
                false, true, 131072));
        out.add(cf("@cf/qwen/qwen2.5-coder-32b-instruct",
                "HEROES Cloudflare · Qwen 2.5 Coder 32B للبرمجة بلا مفتاح",
                false, true, 32768));
        out.add(cf("@cf/deepseek-ai/deepseek-r1-distill-qwen-32b",
                "HEROES Cloudflare · DeepSeek R1 Distill Qwen 32B للاستدلال بلا مفتاح",
                true, true, 81920));
        out.add(cf("@cf/mistralai/mistral-small-3.1-24b-instruct",
                "HEROES Cloudflare · Mistral Small 3.1 24B بلا مفتاح",
                false, true, 128000));

        // 3b) Reference flagship entries from Mahdi-Editor BuiltinProviders.kt (keyed via keys.json / OpenRouter)
        NexusModel claudeOpus47 = new NexusModel("anthropic/claude-opus-4.7", "Anthropic · OpenRouter", OPENROUTER_BASE,
                "Mahdi-Editor · Claude Opus 4.7 الرائد للبرمجة العميقة (يحتاج مفتاح OpenRouter)");
        claudeOpus47.keyless = false; claudeOpus47.reasoning = true; claudeOpus47.vision = true; claudeOpus47.tools = true; claudeOpus47.context = 200000;
        out.add(claudeOpus47);
        NexusModel claudeSonnet46 = new NexusModel("anthropic/claude-sonnet-4.6", "Anthropic · OpenRouter", OPENROUTER_BASE,
                "Mahdi-Editor · Claude Sonnet 4.6 للوكلاء وتطوير التطبيقات (يحتاج مفتاح)");
        claudeSonnet46.keyless = false; claudeSonnet46.reasoning = true; claudeSonnet46.vision = true; claudeSonnet46.tools = true; claudeSonnet46.context = 200000;
        out.add(claudeSonnet46);
        NexusModel gpt41 = new NexusModel("openai/gpt-4.1", "OpenAI · OpenRouter", OPENROUTER_BASE,
                "Mahdi-Editor · GPT-4.1 سياق 1M للبرمجة (يحتاج مفتاح)");
        gpt41.keyless = false; gpt41.vision = true; gpt41.tools = true; gpt41.context = 1047576;
        out.add(gpt41);

        // 4) Pollinations anonymous keyless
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

        // 5) LLM7 anonymous keyless (uses documented token "unused")
        NexusModel l1 = m("gpt-4.1-nano-2025-04-14", "LLM7", LLM7_BASE,
                "مجهول بلا حساب · الرمز الموثق unused", false, false, true, 1047576);
        l1.key = "unused"; out.add(l1);
        NexusModel l2 = m("gpt-4o-mini", "LLM7", LLM7_BASE,
                "مجهول بلا حساب · خفيف وسريع", false, true, true, 128000);
        l2.key = "unused"; out.add(l2);
        NexusModel l3 = m("qwen2.5-coder-32b-instruct", "LLM7", LLM7_BASE,
                "Qwen Coder · مجهول", false, false, true, 131072);
        l3.key = "unused"; out.add(l3);
        NexusModel l4 = m("deepseek-r1", "LLM7", LLM7_BASE,
                "DeepSeek R1 · استدلال مجهول", true, false, true, 131072);
        l4.key = "unused"; out.add(l4);
        NexusModel l5 = m("llama-3.3-70b-instruct-fp8-fast", "LLM7", LLM7_BASE,
                "Llama 3.3 70B · مجهول", false, false, true, 131072);
        l5.key = "unused"; out.add(l5);
        NexusModel l6 = m("mistral-small-3.1-24b-instruct", "LLM7", LLM7_BASE,
                "Mistral Small · مجهول", false, true, true, 131072);
        l6.key = "unused"; out.add(l6);

        // 6) OVHcloud AI Endpoints anonymous keyless
        out.add(m("gpt-oss-120b", "OVHcloud", OVH_BASE,
                "GPT-OSS 120B · مجهول · طلبان/دقيقة لكل IP",
                true, false, true, 131072));
        out.add(m("gpt-oss-20b", "OVHcloud", OVH_BASE,
                "GPT-OSS 20B · مجهول", true, false, true, 131072));
        out.add(m("qwen3-coder-30b-a3b-instruct", "OVHcloud", OVH_BASE,
                "Qwen3 Coder · مجهول", true, false, true, 262144));
        out.add(m("deepseek-r1-distill-llama-70b", "OVHcloud", OVH_BASE,
                "DeepSeek R1 Distill · مجهول", true, false, true, 131072));

        // 7) Qwen Official Guest
        NexusModel q1 = m("qwen3.7-plus", "Qwen Guest", "https://chat.qwen.ai/api/v2",
                "ضيف رسمي بلا حساب أو مفتاح", true, false, true, 131072);
        q1.kind = "qwen_guest"; out.add(q1);
        NexusModel q2 = m("qwen3.8-max", "Qwen Guest", "https://chat.qwen.ai/api/v2",
                "ضيف رسمي بلا حساب أو مفتاح", true, false, true, 262144);
        q2.kind = "qwen_guest"; out.add(q2);
        NexusModel q3 = m("qwen3-coder-plus", "Qwen Guest", "https://chat.qwen.ai/api/v2",
                "Qwen3 Coder · ضيف رسمي بلا مفتاح", true, false, true, 131072);
        q3.kind = "qwen_guest"; out.add(q3);

        // 8) Puter official user allowance
        out.add(puter("openai/gpt-5.4-nano", "GPT · ضمن الرصيد المجاني لمستخدم Puter", true, true));
        out.add(puter("openai/gpt-4o-mini", "GPT-4o mini · Puter رسمي بلا مفتاح تطبيق", false, true));
        out.add(puter("z-ai/glm-5.3", "GLM · Puter رسمي", true, false));
        out.add(puter("qwen/qwen3-coder", "Qwen3 Coder · Puter رسمي", true, false));
        out.add(puter("google/gemini-3.5-flash-lite", "Gemini · Puter رسمي", true, true));
        out.add(puter("anthropic/claude-sonnet-5-5", "Claude · Puter رسمي", true, true));

        // 9) OpenRouter :free tier (requires free API key — no credit card)
        String orKeyUrl = "https://openrouter.ai/settings/keys";
        out.add(freeKey("openrouter/free", "OpenRouter · :free", OPENROUTER_BASE, orKeyUrl,
                "موجّه OpenRouter المجاني التلقائي · مفتاح مجاني بلا بطاقة (20 RPM / 50 RPD)",
                true, true, true, 131072));
        out.add(freeKey("google/gemma-4-31b-it:free", "OpenRouter · :free", OPENROUTER_BASE, orKeyUrl,
                "Gemma 4 31B مجاني · مفتاح OpenRouter مجاني", true, true, true, 131072));
        out.add(freeKey("google/gemma-4-26b-a4b-it:free", "OpenRouter · :free", OPENROUTER_BASE, orKeyUrl,
                "Gemma 4 26B MoE مجاني · مفتاح OpenRouter مجاني", true, true, true, 131072));
        out.add(freeKey("nvidia/nemotron-3-ultra-550b-a55b:free", "OpenRouter · :free", OPENROUTER_BASE, orKeyUrl,
                "Nemotron 3 Ultra 550B مجاني · استدلال متقدم", true, false, true, 131072));
        out.add(freeKey("nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free", "OpenRouter · :free", OPENROUTER_BASE, orKeyUrl,
                "Nemotron 3 Nano Omni مجاني · استدلال ورؤية", true, true, true, 131072));
        out.add(freeKey("nvidia/nemotron-3.5-lightning:free", "OpenRouter · :free", OPENROUTER_BASE, orKeyUrl,
                "Nemotron 3.5 Lightning مجاني · سريع", true, false, true, 131072));
        out.add(freeKey("nvidia/nemotron-3.5-super-vl:free", "OpenRouter · :free", OPENROUTER_BASE, orKeyUrl,
                "Nemotron 3.5 Super VL مجاني · رؤية", true, true, true, 131072));
        out.add(freeKey("recursive/flint-v1.0:free", "OpenRouter · :free", OPENROUTER_BASE, orKeyUrl,
                "Recursive Flint v1.0 مجاني · برمجة ووكلاء", true, false, true, 131072));
        out.add(freeKey("qwen/qwen3-coder:free", "OpenRouter · :free", OPENROUTER_BASE, orKeyUrl,
                "Qwen3 Coder مجاني · مفتاح OpenRouter مجاني", true, false, true, 262144));
        out.add(freeKey("deepseek/deepseek-r1:free", "OpenRouter · :free", OPENROUTER_BASE, orKeyUrl,
                "DeepSeek R1 مجاني · مفتاح OpenRouter مجاني", true, false, true, 163840));

        // 10) Other verified FREE KEY tiers (honest labeling, no card needed)
        out.add(freeKey("llama-3.3-70b-versatile", "Groq · Free Key", GROQ_BASE,
                "https://console.groq.com/keys",
                "Groq LPU فائق السرعة · خطة مجانية بمفتاح Groq", false, false, true, 131072));
        out.add(freeKey("qwen/qwen3-32b", "Groq · Free Key", GROQ_BASE,
                "https://console.groq.com/keys",
                "Qwen3 32B على Groq · استدلال فائق السرعة", true, false, true, 131072));
        out.add(freeKey("openai/gpt-oss-120b", "Groq · Free Key", GROQ_BASE,
                "https://console.groq.com/keys",
                "GPT-OSS 120B على Groq · خطة مجانية بمفتاح", true, false, true, 131072));
        out.add(freeKey("llama-3.3-70b", "Cerebras · Free Key", CEREBRAS_BASE,
                "https://cloud.cerebras.ai",
                "Cerebras · ~1M رمز مجاني يوميًا بمفتاح مجاني", false, false, true, 131072));
        out.add(freeKey("qwen-3-32b", "Cerebras · Free Key", CEREBRAS_BASE,
                "https://cloud.cerebras.ai",
                "Qwen 3 32B على Cerebras · فائق السرعة", true, false, true, 131072));
        out.add(freeKey("gemini-2.5-flash", "Gemini · Free Key", GEMINI_BASE,
                "https://aistudio.google.com/api-keys",
                "Google AI Studio · خطة مجانية بمفتاح Gemini (رؤية وسياق 1M)", true, true, true, 1048576));
        out.add(freeKey("gemini-2.5-pro", "Gemini · Free Key", GEMINI_BASE,
                "https://aistudio.google.com/api-keys",
                "Google AI Studio · Gemini 2.5 Pro للاستدلال والبرمجة", true, true, true, 1048576));
        out.add(freeKey("openai/gpt-4.1-mini", "GitHub Models · Free Key", GITHUB_MODELS_BASE,
                "https://github.com/settings/tokens",
                "GitHub Models · مجاني باستخدام GitHub PAT (نطاق models:read)", false, true, true, 1047576));
        out.add(freeKey("deepseek/deepseek-r1", "GitHub Models · Free Key", GITHUB_MODELS_BASE,
                "https://github.com/settings/tokens",
                "GitHub Models · DeepSeek R1 مجاني برمز GitHub", true, false, true, 131072));
        out.add(freeKey("meta/llama-3.3-70b-instruct", "NVIDIA NIM · Free Key", NVIDIA_BASE,
                "https://build.nvidia.com",
                "NVIDIA NIM · رصيد تجريبي مجاني بمفتاح NVIDIA", false, false, true, 131072));
        out.add(freeKey("meta-llama/Llama-3.3-70B-Instruct", "Hugging Face · Free Key", HF_ROUTER_BASE,
                "https://huggingface.co/settings/tokens",
                "HF Inference Router · خطة مجانية برمز HF_TOKEN", false, false, true, 131072));
        out.add(freeKey("Qwen/Qwen2.5-Coder-32B-Instruct", "Hugging Face · Free Key", HF_ROUTER_BASE,
                "https://huggingface.co/settings/tokens",
                "HF Inference Router · Qwen 2.5 Coder 32B", false, false, true, 32768));
        out.add(freeKey("glm-4.5-flash", "Z.ai · Free Key", ZAI_BASE,
                "https://open.bigmodel.cn",
                "Z.ai GLM-4.5-Flash · مجاني بمفتاح Z.ai", true, false, true, 131072));

        // 11) Self-hosted OpenCode Mobile server & on-device Ollama
        out.add(m("opencode/default", "OpenCode Mobile · Local", OPENCODE_LOCAL_BASE,
                "خادم OpenCode المحلي (opencode serve --port 4096) عبر Termux أو شبكتك",
                true, false, true, 200000));

        String ollama = "http://127.0.0.1:11434/v1";
        out.add(m("nanbeige/Nanbeige4.3-3B:q6_k", "Nanbeige 4.3 3B · Ollama local", ollama,
                "نموذج محلي يتطلب تشغيل Ollama وسحب النموذج؛ السياق الفعلي يعتمد على الذاكرة وإعداد الخادم",
                true, false, true, 524288));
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
            if ("opencode".equals(filter) && !isOpenCode(m)) continue;
            if ("titan".equals(filter) && !isTitanCloudflare(m)) continue;
            if ("freekey".equals(filter) && m.keyless) continue;
            if ("local".equals(filter) && !isLocal(m)) continue;
            if ("reasoning".equals(filter) && !m.reasoning) continue;
            if ("coding".equals(filter) && !isCoding(m)) continue;
            if ("vision".equals(filter) && !m.vision) continue;
            if ("tools".equals(filter) && !m.tools) continue;
            if ("puter".equals(filter) && !isPuter(m)) continue;
            if ("keyless".equals(filter) && (!m.keyless || isPuter(m) || isLocal(m))) continue;
            out.add(m);
        }
        return out;
    }

    public static boolean isOpenCode(NexusModel m) {
        return m != null && m.provider != null
                && m.provider.toLowerCase(Locale.US).contains("opencode");
    }

    public static boolean isTitanCloudflare(NexusModel m) {
        return m != null && ("cloudflare".equalsIgnoreCase(m.kind)
                || (m.provider != null && m.provider.toLowerCase(Locale.US).contains("cloudflare")));
    }

    public static boolean isLocal(NexusModel m) {
        return m != null && m.base != null
                && (m.base.contains("127.0.0.1") || m.base.contains("localhost"));
    }

    public static boolean isCoding(NexusModel m) {
        String s = (m.id + " " + m.name + " " + m.note).toLowerCase(Locale.US);
        return s.contains("coder") || s.contains("code") || s.contains("codestral")
                || s.contains("deepseek") || s.contains("gpt-oss") || s.contains("big-pickle")
                || s.contains("glm-5") || s.contains("glm-4.7") || s.contains("flint");
    }

    public static boolean isPuter(NexusModel m) {
        return m != null && m.provider != null && m.provider.startsWith("Puter");
    }

    private static String keyPref(NexusModel m) {
        String host = m.base == null ? m.provider : m.base.toLowerCase(Locale.US)
                .replaceAll("^https?://", "").replaceAll("/.*$", "");
        return "nexus_key_" + host.replaceAll("[^a-z0-9]+", "_");
    }

    public static String savedKeyFor(Context c, NexusModel m) {
        if (m == null) return "";
        String k = Stores.setting(c, keyPref(m));
        if (k != null && !k.trim().isEmpty()) return k.trim();
        // Check if user already entered a key for this base URL in main Providers list
        if (m.base != null && !m.base.isEmpty()) {
            String norm = m.base.replaceAll("/+$", "").toLowerCase(Locale.US);
            for (Provider p : Stores.providers(c)) {
                if (p.base != null && p.base.replaceAll("/+$", "").toLowerCase(Locale.US).equals(norm)
                        && p.key != null && !p.key.trim().isEmpty()
                        && !p.key.trim().equals("public") && !p.key.trim().equals("unused")) {
                    return p.key.trim();
                }
            }
        }
        return m.key == null ? "" : m.key.trim();
    }

    public static void saveKeyFor(Context c, NexusModel m, String key) {
        if (m == null) return;
        String clean = key == null ? "" : key.trim();
        Stores.setSetting(c, keyPref(m), clean);
        m.key = clean;
    }

    public static void ensureCoreProviders(Context c) {
        List<Provider> ps = Stores.providers(c);
        boolean changed = false;
        if (!hasModel(ps, "kilo-auto/free")) {
            ps.add(0, m("kilo-auto/free", "HEROES · Kilo", KILO_BASE,
                    "AndroidHarness keyless router", true, false, true, 0).toProvider());
            changed = true;
        }
        if (!hasModel(ps, "big-pickle")) {
            ps.add(opencode("big-pickle", "OpenCode Zen / Mobile keyless default",
                    true, false, true, 200000).toProvider());
            changed = true;
        }
        if (!hasModel(ps, "glm-4.7-flash")) {
            ps.add(cf("glm-4.7-flash", "HEROES Cloudflare Playground WebSocket",
                    true, true, 131072).toProvider());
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
        String saved = savedKeyFor(c, model);
        if (!saved.isEmpty()) p.key = saved;
        if (model.provider.startsWith("Qwen")) p.kind = "qwen_guest";
        else if (isTitanCloudflare(model)) p.kind = "cloudflare";
        else if (model.kind != null && !model.kind.isEmpty()) p.kind = model.kind;
        if (p.base != null && p.base.toLowerCase(Locale.US).contains("llm7.io")
                && (p.key == null || p.key.trim().isEmpty())) {
            p.key = "unused";
        }
        if (p.base != null && p.base.toLowerCase(Locale.US).contains("opencode.ai/zen")
                && (p.key == null || p.key.trim().isEmpty())) {
            p.key = "public";
        }
        p.noKeyNeeded = model.keyless;
        p.keyUrl = model.keyUrl == null ? "" : model.keyUrl;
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

    /** يجلب الكتالوج الحي من Kilo وOpenCode Zen (مع models.dev) وPollinations وOpenRouter :free. */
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
            List<String> parts = new ArrayList<>();

            // 1. Kilo live free catalog
            try {
                ui.post(() -> listener.onProgress("Refreshing Kilo free catalog…"));
                List<NexusModel> kilo = fetchKilo();
                merged.addAll(kilo);
                parts.add("Kilo: " + kilo.size());
            } catch (Exception e) {
                for (NexusModel m : base) if (m.provider.startsWith("Harness")) merged.add(m);
                parts.add("Kilo: bundled");
            }

            // 2. OpenCode Zen / Mobile live free models + optional models.dev metadata
            try {
                ui.post(() -> listener.onProgress("Refreshing OpenCode Zen / Mobile catalog…"));
                List<NexusModel> oc = fetchOpenCodeZen();
                if (!oc.isEmpty()) {
                    merged.addAll(oc);
                    parts.add("OpenCode: " + oc.size());
                }
            } catch (Exception ignored) { }

            // 3. Pollinations live models
            try {
                ui.post(() -> listener.onProgress("Refreshing Pollinations models…"));
                List<NexusModel> poll = fetchPollinations();
                if (!poll.isEmpty()) {
                    merged.addAll(poll);
                    parts.add("Pollinations: " + poll.size());
                } else {
                    for (NexusModel m : base) if (m.provider.startsWith("Pollinations")) merged.add(m);
                }
            } catch (Exception e) {
                for (NexusModel m : base) if (m.provider.startsWith("Pollinations")) merged.add(m);
            }

            // 4. OpenRouter :free live filtered models
            try {
                ui.post(() -> listener.onProgress("Refreshing OpenRouter :free models…"));
                List<NexusModel> orFree = fetchOpenRouterFree();
                if (!orFree.isEmpty()) {
                    merged.addAll(orFree);
                    parts.add("OpenRouter :free: " + orFree.size());
                }
            } catch (Exception ignored) { }

            List<NexusModel> result = dedupe(merged);
            Collections.sort(result, (a, b) -> {
                if (a.id.equals("kilo-auto/free")) return -1;
                if (b.id.equals("kilo-auto/free")) return 1;
                if (a.id.equals("big-pickle") && isOpenCode(a)) return -1;
                if (b.id.equals("big-pickle") && isOpenCode(b)) return 1;
                if (a.id.equals("glm-4.7-flash") && isTitanCloudflare(a)) return -1;
                if (b.id.equals("glm-4.7-flash") && isTitanCloudflare(b)) return 1;
                int ka = providerRank(a), kb = providerRank(b);
                if (ka != kb) return Integer.compare(ka, kb);
                int p = a.provider.compareTo(b.provider);
                return p != 0 ? p : a.id.compareTo(b.id);
            });
            try {
                Stores.setSetting(c, CACHE, NexusModel.listToJson(result));
                Stores.setSetting(c, CACHE_AT, String.valueOf(System.currentTimeMillis()));
            } catch (Exception ignored) { }
            String finalStatus = parts.isEmpty() ? "Bundled catalog loaded" : join(" · ", parts);
            ui.post(() -> listener.onDone(result, finalStatus));
        }).start();
    }

    private static int providerRank(NexusModel m) {
        if (m.provider.startsWith("Harness")) return 0;
        if (isOpenCode(m) && !isLocal(m)) return 1;
        if (isTitanCloudflare(m)) return 2;
        if (m.provider.startsWith("Pollinations")) return 3;
        if (m.provider.startsWith("LLM7")) return 4;
        if (m.provider.startsWith("OVH")) return 5;
        if (m.provider.startsWith("Qwen")) return 6;
        if (isPuter(m)) return 7;
        if (!m.keyless) return 8;
        return 9;
    }

    private static String join(String sep, List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(items.get(i));
        }
        return sb.toString();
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
            NexusModel m = m(id, "HEROES · Kilo", KILO_BASE,
                    "Kilo · مجاني" + (tools ? " · أدوات ووكلاء" : " · محادثة")
                            + " · ~200 طلب/ساعة", reasoning, vision, tools, ctx);
            out.add(m);
        }
        if (out.isEmpty()) throw new Exception("No free Kilo models");
        return out;
    }

    /** يجلب نماذج OpenCode Zen المجانية الحية ($0 / -free / big-pickle) مع إثراء اختياري من models.dev. */
    private static List<NexusModel> fetchOpenCodeZen() {
        List<NexusModel> out = new ArrayList<>();
        Map<String, JSONObject> meta = fetchOpenCodeModelsDevMeta();
        try {
            String body = get(OPENCODE_ZEN_BASE + "/models", "opencode-mobile/1.0");
            JSONObject root = new JSONObject(body);
            JSONArray data = root.optJSONArray("data");
            if (data == null) return out;
            for (int i = 0; i < data.length(); i++) {
                JSONObject o = data.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "").trim();
                if (id.isEmpty()) continue;
                JSONObject dm = meta.get(id);
                boolean isFree = id.equals("big-pickle")
                        || id.toLowerCase(Locale.US).endsWith("-free")
                        || id.toLowerCase(Locale.US).contains("free");
                if (!isFree && dm != null) {
                    JSONObject cost = dm.optJSONObject("cost");
                    if (cost != null && cost.optDouble("input", 1.0) == 0.0
                            && cost.optDouble("output", 1.0) == 0.0) {
                        isFree = true;
                    }
                }
                if (!isFree) continue;
                long ctx = 0;
                boolean reasoning = reasoningId(id);
                boolean vision = visionId(id);
                boolean tools = true;
                String label = "";
                if (dm != null) {
                    label = dm.optString("name", "");
                    JSONObject lim = dm.optJSONObject("limit");
                    if (lim != null) ctx = lim.optLong("context", 0);
                    reasoning = dm.optBoolean("reasoning", reasoning);
                    tools = dm.optBoolean("tool_call", true);
                    JSONObject mods = dm.optJSONObject("modalities");
                    if (mods != null) {
                        JSONArray in = mods.optJSONArray("input");
                        if (in != null) {
                            vision = false;
                            for (int k = 0; k < in.length(); k++) {
                                if ("image".equals(in.optString(k))) vision = true;
                            }
                        }
                    }
                }
                boolean respApi = id.toLowerCase(Locale.US).startsWith("muse-spark");
                String note = "OpenCode Zen / Mobile · حي $0"
                        + (label.isEmpty() || label.equals(id) ? "" : " (" + label + ")")
                        + (respApi ? " · /responses API" : "")
                        + " · مفتاح اختياري لرفع حد 429";
                out.add(opencode(id, note, reasoning, vision, tools, ctx));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static Map<String, JSONObject> fetchOpenCodeModelsDevMeta() {
        Map<String, JSONObject> map = new LinkedHashMap<>();
        try {
            String body = get(MODELS_DEV_URL, "HeroesGPT/11");
            JSONObject root = new JSONObject(body);
            JSONObject oc = root.optJSONObject("opencode");
            JSONObject models = oc == null ? null : oc.optJSONObject("models");
            if (models != null) {
                for (Iterator<String> it = models.keys(); it.hasNext(); ) {
                    String k = it.next();
                    JSONObject v = models.optJSONObject(k);
                    if (v != null) map.put(k, v);
                }
            }
        } catch (Exception ignored) { }
        return map;
    }

    private static List<NexusModel> fetchOpenRouterFree() {
        List<NexusModel> out = new ArrayList<>();
        try {
            String body = get(OPENROUTER_BASE + "/models", "HeroesGPT/11");
            JSONObject root = new JSONObject(body);
            JSONArray data = root.optJSONArray("data");
            if (data == null) return out;
            for (int i = 0; i < data.length(); i++) {
                JSONObject o = data.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "").trim();
                if (id.isEmpty()) continue;
                boolean isFree = id.endsWith(":free") || id.equals("openrouter/free");
                if (!isFree) {
                    JSONObject pr = o.optJSONObject("pricing");
                    if (pr != null && "0".equals(pr.optString("prompt", "1"))
                            && "0".equals(pr.optString("completion", "1"))) {
                        isFree = true;
                    }
                }
                if (!isFree) continue;
                long ctx = o.optLong("context_length", 0);
                boolean tools = supports(o, "tools");
                boolean reasoning = supports(o, "reasoning") || reasoningId(id);
                boolean vision = false;
                JSONObject arch = o.optJSONObject("architecture");
                if (arch != null) {
                    JSONArray in = arch.optJSONArray("input_modalities");
                    if (in != null) {
                        for (int k = 0; k < in.length(); k++) {
                            if ("image".equals(in.optString(k))) vision = true;
                        }
                    }
                }
                String title = o.optString("name", id);
                out.add(freeKey(id, "OpenRouter · :free", OPENROUTER_BASE,
                        "https://openrouter.ai/settings/keys",
                        title + " · مجاني بمفتاح OpenRouter (بلا بطاقة)",
                        reasoning, vision, tools, ctx));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static List<NexusModel> fetchPollinations() {
        List<NexusModel> out = new ArrayList<>();
        try {
            String body = get("https://text.pollinations.ai/models", "HeroesGPT/11");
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
        return s.matches(".*(o1|o3|o4|gpt-5|deepseek-r1|deepseek-v4|qwen3|glm-[45]|gemini-[23]|claude|kimi|k2|nemotron|gpt-oss|big-pickle|mimo|muse-spark|flint).*");
    }

    private static boolean visionId(String id) {
        String s = id.toLowerCase(Locale.US);
        if (s.contains("-vl") || s.contains("vision") || s.contains("omni") || s.contains("4o")
                || s.contains("gemini") || s.contains("claude") || s.contains("gpt-4-turbo")
                || s.contains("gemma-4") || s.contains("deepseek-v4-flash")
                || s.contains("deepseek-v4.1-flash")) return true;
        return false;
    }

    private static String get(String url, String ua) throws Exception {
        HttpURLConnection c = NetRoute.open(new URL(url));
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setRequestProperty("User-Agent", ua);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("HTTP-Referer", "https://github.com/m777m44/HeroesGPT");
        c.setRequestProperty("X-Title", "HEROESGPT");
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) { c.disconnect(); throw new Exception("HTTP " + code); }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > 10 * 1024 * 1024) break;
        }
        in.close();
        c.disconnect();
        if (code >= 400) throw new Exception("HTTP " + code);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
