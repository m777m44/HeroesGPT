package com.heroes.gpt;

import java.util.ArrayList;
import java.util.List;

/**
 * دليل صادق للخدمات: لا ندّعي API مجانيًا حيث لا يوجد.
 * native = يستخدم داخل التطبيق دون مفتاح، puter = عبر Puter.js الرسمي بعد تسجيل
 * دخول المستخدم، web = فتح الموقع الرسمي فقط (لا API عامًا بلا مفتاح).
 */
public final class ProviderDirectory {

    public static final String NATIVE = "native";
    public static final String PUTER = "puter";
    public static final String WEB = "web";

    public static class Entry {
        public String name;
        public String badge;
        public String detail;
        public String url;
        public String action;
        public boolean usable;

        public Entry(String name, String badge, String detail, String url,
                     String action, boolean usable) {
            this.name = name;
            this.badge = badge;
            this.detail = detail;
            this.url = url;
            this.action = action;
            this.usable = usable;
        }
    }

    private ProviderDirectory() { }

    public static List<Entry> all() {
        List<Entry> out = new ArrayList<>();
        out.add(new Entry("NEXUS Harness — Kilo Anonymous",
                "مدمج · بلا حساب أو مفتاح",
                "كتالوج NEXUS يجلب نماذج Kilo المجانية المعلنة ويدعم الأدوات"
                        + " مع موجّه kilo-auto/free المستوحى من AndroidHarness."
                        + " حدود تقريبية 200 طلب/ساعة لكل IP وقد تتغير availability."
                        + " يمكن اختبار كل نموذج قبل تفعيله.",
                "https://kilo.ai", NATIVE, true));
        out.add(new Entry("OpenCode Zen / Mobile — نماذج $0 المجانية",
                "مدمج · بلا مفتاح (أو مفتاح اختياري)",
                "بوابة opencode.ai/zen/v1 المعتمدة في OpenCode Mobile وCLI، مع تحديث حيّ للنماذج"
                        + " وإثراء البيانات من models.dev/api.json (مثل big-pickle وglm-5.3-flash-free"
                        + " وdeepseek-v4.1-flash-free وmimo-v2.6-flash-free وnemotron وmuse-spark عبر /responses)."
                        + " الاستخدام بلا مفتاح قد يواجه حد 429 FreeUsageLimitError؛ يمكن إضافة OPENCODE_API_KEY مجانًا.",
                "https://opencode.ai/zen", NATIVE, true));
        out.add(new Entry("HEROES — Cloudflare Workers AI Playground",
                "مدمج · WebSocket بلا مفتاح",
                "محرّك HEROES الأصلي المدمج من dark-ps/Titan عبر بث WebSocket مباشر إلى"
                        + " playground.ai.cloudflare.com لنماذج glm-4.7-flash وglm-5.2"
                        + " ونماذج @cf/* مثل Llama 3.3 70B وQwen 2.5 Coder 32B وDeepSeek R1 Distill.",
                "https://playground.ai.cloudflare.com", NATIVE, true));
        out.add(new Entry("OpenRouter :free — Groq · Cerebras · Gemini · GitHub · NVIDIA · HF",
                "خطة مجانية · مفتاح API مجاني",
                "نماذج مجانية موثّقة بلا بطاقة بنكية داخل كتالوج NEXUS (فلتر FREE KEY)،"
                        + " مع جلب حيّ لقائمة OpenRouter :free وحفظ المفتاح مرة واحدة لكل مزوّد.",
                "https://openrouter.ai/settings/keys", NATIVE, true));
        out.add(new Entry("Qwen — ضيف رسمي",
                "مدمج · بلا حساب أو مفتاح",
                "يعمل داخل Agent Heroes والمحادثة عبر وضع الضيف الرسمي في chat.qwen.ai."
                        + " تسجيل الدخول المجاني اختياري لرفع الحدود، ويتم في موقع Qwen الرسمي.",
                "https://chat.qwen.ai", NATIVE, true));
        out.add(new Entry("Pollinations — Anonymous",
                "مدمج · بلا مفتاح",
                "واجهة OpenAI-compatible مجهولة لنموذج GPT-OSS. لا رصيد مدفوع ولا تسجيل."
                        + " قد تخضع لحدود معدل بسيطة.",
                "https://pollinations.ai", NATIVE, true));
        out.add(new Entry("LLM7.io — Anonymous",
                "مدمج · بلا حساب",
                "بوابة مجانية تقبل الرمز الموثّق «unused» دون تسجيل."
                        + " تُستخدم تلقائيًا عند فشل الخدمات الأخرى.",
                "https://llm7.io", NATIVE, true));
        out.add(new Entry("OVHcloud AI Endpoints",
                "مدمج · مجهول بلا مفتاح",
                "نقطة OpenAI-compatible مجهولة تقدّم GPT-OSS بحد معلن"
                        + " (طلبان/دقيقة لكل IP)."
                        + " تدخل في تدوير الفريق عند تعذّر المصادر الأخرى.",
                "https://www.ovhcloud.com/en/public-cloud/ai-endpoints/", NATIVE, true));
        out.add(new Entry("GPT · GLM · Gemini · Claude عبر Puter",
                "اتصال رسمي · حساب المستخدم",
                "Puter.js يتيح نماذج GPT وGLM وQwen وGemini وغيرها دون أي API key"
                        + " داخل التطبيق. يسجّل المستخدم دخوله إلى Puter رسميًا ويستخدم رصيده المجاني."
                        + " لا نطلب كلمة المرور ولا نخزّنها.",
                "https://puter.com", PUTER, true));
        out.add(new Entry("GLM — Z.ai",
                "موقع رسمي · لا API بلا مفتاح",
                "محادثة Z.ai مجانية، لكن API الأصلي يحتاج مفتاحًا. لذلك لا ندّعي"
                        + " ربط API مباشر؛ استخدم GLM عبر Puter أعلاه أو افتح الموقع الرسمي.",
                "https://chat.z.ai", WEB, true));
        out.add(new Entry("Arena AI",
                "موقع فقط · API مدفوع",
                "الموقع مجاني للمقارنة، لكن لا يوفّر API رسميًا مجانيًا بلا مفتاح؛"
                        + " واجهة Arena API تتطلب مفتاحًا ورصيدًا."
                        + " لذلك الربط هنا يفتح الخدمة الرسمية دون التفاف على القيود.",
                "https://arena.ai", WEB, true));
        out.add(new Entry("Vibe AI / VibeFree",
                "موقع وتطبيق · لا API عام",
                "خدمة مجانية مدعومة بالإعلانات ولا تطلب مفتاح API من المستخدم،"
                        + " لكن لا يوجد API عام موثّق للدمج المباشر."
                        + " افتح الخدمة الرسمية لاستخدامها.",
                "https://vibefree.dev", WEB, true));
        out.add(new Entry("MonkeyCode",
                "حساب مجاني · لا API بلا مفتاح",
                "الخطة الأساسية مجانية وتعمل عبر OAuth/الموقع."
                        + " لا يوجد API عام رسمي بلا مصادقة يمكن للتطبيق استخدامه مباشرة،"
                        + " لذا لا ننتحل جلسة أو نستخرج رموزًا."
                        + " افتح المنصة الرسمية وسجّل الدخول هناك.",
                "https://monkeycode-ai.net", WEB, true));
        out.add(new Entry("FLLM",
                "غير مدمج",
                "لم نجد خدمة رسمية موثوقة باسم FLLM توفّر API مجانيًا بلا مفتاح"
                        + " يمكن التحقق منه."
                        + " لن نضيف رابطًا وهميًا أو وسيطًا مجهولًا"
                        + " تحت هذا الاسم.",
                "", WEB, false));
        // These are browser links, not connected accounts or API integrations.
        String[][] developerResources = {
                {"Dribbble", "https://dribbble.com", "Design inspiration"},
                {"Behance", "https://www.behance.net", "Design portfolios"},
                {"Iconify", "https://icon-sets.iconify.design", "Icon collections"},
                {"Unsplash", "https://unsplash.com", "Photography"},
                {"Figma", "https://www.figma.com/community", "Community design files"},
                {"Penpot", "https://penpot.app", "Open-source interface design"},
                {"Hugging Face", "https://huggingface.co", "Models and datasets"},
                {"RapidAPI", "https://rapidapi.com", "API marketplace"},
                {"GitHub", "https://github.com", "Code and projects"},
                {"GitLab", "https://gitlab.com", "Code and CI/CD"},
                {"Vercel", "https://vercel.com", "Web deployment"},
                {"Cloudflare", "https://developers.cloudflare.com", "Developer documentation and hosting"},
                {"MDN Web Docs", "https://developer.mozilla.org", "Web documentation"},
                {"Google Fonts", "https://fonts.google.com", "Font catalog"}
        };
        for (String[] resource : developerResources) {
            out.add(new Entry(resource[0], "مورد للمطورين · موقع فقط",
                    resource[2] + " — يفتح الموقع الرسمي، ولا يربط حسابك بالتطبيق.",
                    resource[1], WEB, true));
        }
        return out;
    }
}