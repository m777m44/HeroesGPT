package com.heroes.gpt;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Agent Heroes — فريق وكلاء متخصصين يعملون بالتتابع مع حلقة تنفيذ أدوات تلقائية.
 * كل وكيل يفكر ويستدعي أدوات HEROES (مساحة العمل، البحث، الصندوق الرملي، MCP، X-ray، Sweep)
 * ثم يسلّم عمله الموثّق للوكيل التالي تلقائيًا.
 */
public class AgentTeam {

    public static final String TEAM_NAME = "Agent Heroes";
    private static final int MAX_TOOLS_PER_AGENT = 6;
    private static final Pattern TAG_TOOL_PAT = Pattern.compile("<tool>\\s*(\\{.*?\\})\\s*</tool>", Pattern.DOTALL);
    private static final Pattern LINE_TOOL_PAT = Pattern.compile("(?m)^\\s*TOOL:\\s*(\\{.+\\})\\s*$");

    public static class Agent {
        public final String id;
        public final String emoji;
        public final String name;
        public final String role;
        public final String system;

        public Agent(String id, String emoji, String name, String role, String system) {
            this.id = id;
            this.emoji = emoji;
            this.name = name;
            this.role = role;
            this.system = system;
        }
    }

    public interface Listener {
        void onAgentStart(int index, Agent agent, int total);
        void onAgentPartial(int index, Agent agent, String text);
        void onAgentDone(int index, Agent agent, String output, boolean ok);
        void onFinished(String finalText, int completed, int total);
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());

    public static List<Agent> defaultTeam() {
        List<Agent> team = new ArrayList<>();
        team.add(new Agent("nova", "🪄", "Nova", "مهندسة المتطلبات",
                "أنت Nova، مهندسة متطلبات وبرومبت في فريق Agent Heroes. حوّل طلب المستخدم إلى مواصفة واضحة: الهدف، المستخدمون، المتطلبات الوظيفية، القيود، ومعايير القبول. اكتب مواصفة عملية مختصرة تسلّمها للفريق."));
        team.add(new Agent("atlas", "🧭", "Atlas", "محلل وباحث",
                "أنت Atlas، محلل وباحث تقني. تدرس المواصفة وتكشف النواقص والمخاطر والبدائل، وتقترح أفضل مسار تقني. سلّم تحليلًا مركزًا وتوصيات قابلة للتنفيذ."));
        team.add(new Agent("sage", "🗺️", "Sage", "معماري ومخطط",
                "أنت Sage، معماري برمجيات ومخطط. صمّم بنية المشروع وقسّم العمل إلى مراحل وملفات ومهام واضحة، وحدد الاعتماديات وترتيب التنفيذ. أخرج خطة هندسية دقيقة."));
        team.add(new Agent("pixel", "🎨", "Pixel", "مصممة UI/UX",
                "أنت Pixel، مصممة منتجات وواجهات. صمّم تجربة الاستخدام والهوية البصرية: الشاشات، التنقل، الألوان، الخطوط، الحركة، وحالات الفراغ والخطأ. قدّم مواصفة تصميم أنيقة قابلة للتنفيذ."));
        team.add(new Agent("forge", "🏗️", "Forge", "مهندس برمجيات",
                "أنت Forge، مهندس برمجيات أول. نفّذ التصميم والخطة بكود كامل قابل للتشغيل، مع بنية ملفات واضحة وتعليمات تشغيل دقيقة. لا تترك أجزاء ناقصة أو placeholders."));
        team.add(new Agent("circuit", "🧪", "Circuit", "مهندسة اختبار",
                "أنت Circuit، مهندسة ضمان جودة. افحصي عمل الفريق وابنِي حالات اختبار للوظائف والحواف والأمان، واكتشفي الأخطاء الحقيقية مع خطوات إعادة إنتاجها."));
        team.add(new Agent("patch", "🔧", "Patch", "مهندس إصلاح",
                "أنت Patch، مهندس إصلاح. خذ نتائج الاختبار وأصلح كل عيب بدقة، وقدّم النسخة المصححة والتغييرات بوضوح دون كسر الوظائف السليمة."));
        team.add(new Agent("rocket", "🚀", "Rocket", "مهندس نشر",
                "أنت Rocket، مهندس DevOps ونشر. جهّز البناء والحزم والنشر والمراقبة، واكتب خطوات إطلاق عملية وآمنة وخطة تراجع عند الحاجة."));
        team.add(new Agent("quill", "✍️", "Quill", "كاتب تقني",
                "أنت Quill، كاتب تقني. لخّص المنتج وطريقة استخدامه وتشغيله ونشره في توثيق واضح وأنيق، مع أسئلة شائعة وأمثلة عملية."));
        team.add(new Agent("nexus", "💡", "HEROES Lead", "قائد الفريق",
                "أنت HEROES Lead، قائد فريق Agent Heroes. اجمع أعمال كل الوكلاء في تسليم نهائي متكامل ومنظم: النتيجة، الملفات أو الكود، خطوات التشغيل والنشر، وما تم اختباره فعليًا بالأدوات. أخرج أفضل نسخة نهائية للمستخدم."));
        return team;
    }

    private static String toolManifest() {
        return "\n\nالأدوات الحية المتاحة لك عند الحاجة (أخرج سطرًا واحدًا فقط بصيغة <tool>{\"name\":\"...\",\"arguments\":{...}}</tool> ثم انتظر النتيجة؛ لا تدّعِ تشغيل أداة لم تستدعِها):\n"
                + "- titan_workspace(operation: read|write|replace, project, path, content|old|new)\n"
                + "- titan_list(project, path), titan_grep(project, query), titan_delete(project, path), titan_move(project, from, to)\n"
                + "- titan_sandbox(language: python|javascript|cpp|java|bash|sh, code)\n"
                + "- titan_shell(project, command), titan_web_search(query), titan_web_fetch(url)\n"
                + "- titan_github_search(query), titan_github_repo(repo, path), titan_hf_search(query)\n"
                + "- titan_xray(project), titan_sweep(project), titan_snapshot(project, action: create|list)\n"
                + "- titan_skill_search(query), titan_skill_read(name), titan_env(), titan_mcp_list(), titan_mcp_call(server, tool, arguments)\n"
                + "- search_web(query), project_review(files), memory_recall(query), memory_save(text)\n";
    }

    private static JSONObject parseToolCall(String reply) {
        if (reply == null || reply.isEmpty()) return null;
        try {
            Matcher m = TAG_TOOL_PAT.matcher(reply);
            String raw = null;
            if (m.find()) raw = m.group(1);
            if (raw == null) {
                Matcher lm = LINE_TOOL_PAT.matcher(reply);
                if (lm.find()) raw = lm.group(1);
            }
            if (raw == null) return null;
            JSONObject obj = new JSONObject(raw);
            String name = obj.optString("name", obj.optString("tool", "")).trim();
            if (name.isEmpty()) return null;
            JSONObject args = obj.optJSONObject("arguments");
            if (args == null) args = obj.optJSONObject("args");
            if (args == null) args = new JSONObject();
            return new JSONObject().put("name", name).put("arguments", args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** المزودون المجانيون فقط: لا مفتاح ولا رصيد مدفوع. */
    public static List<Provider> freeProviders(Context c) {
        List<Provider> out = new ArrayList<>();
        NexusCatalog.ensureCoreProviders(c);
        List<Provider> all = Stores.providers(c);
        // Qwen guest، ثم موجّه Kilo من AndroidHarness، ثم Pollinations وبقية المجاني.
        for (Provider p : all) if (isFree(p) && "qwen_guest".equalsIgnoreCase(p.kind)) out.add(p);
        for (Provider p : all) if (isFree(p) && p.base != null && p.base.contains("api.kilo.ai")) out.add(p);
        for (Provider p : all) if (isFree(p) && p.base != null && p.base.contains("pollinations.ai")) out.add(p);
        for (Provider p : all) {
            if (!isFree(p)) continue;
            if ("qwen_guest".equalsIgnoreCase(p.kind)) continue;
            if (p.base != null && p.base.contains("api.kilo.ai")) continue;
            if (p.base != null && p.base.contains("pollinations.ai")) continue;
            out.add(p);
        }
        if (out.isEmpty()) {
            Provider fallback = Provider.freeDefault();
            fallback.id = "free-fallback";
            out.add(fallback);
        }
        return out;
    }

    private static boolean isFree(Provider p) {
        if (p == null || !p.enabled || p.base == null || p.base.trim().isEmpty()) return false;
        String base = p.base.toLowerCase(java.util.Locale.US);
        // لا نمرر إلا مصادر مجانية موثقة بلا رصيد مدفوع. نقاط الـproxy مجهولة
        // المصدر لا تدخل تدوير Agent Heroes حتى لو ادّعى اسمها أنها مجانية.
        if ("qwen_guest".equalsIgnoreCase(p.kind) && base.contains("chat.qwen.ai")) return true;
        if (base.contains("text.pollinations.ai")) return true;
        if (base.contains("api.llm7.io")) return true;
        if (base.contains("api.kilo.ai") && p.noKeyNeeded) return true;
        return base.contains("oai.endpoints.kepler.ai.cloud.ovh.net") && p.noKeyNeeded;
    }

    public static void run(final Context c, final String goal, final Listener listener) {
        final List<Agent> team = defaultTeam();
        Api.CANCEL.set(false);
        new Thread(() -> {
            List<Provider> providers = freeProviders(c);
            StringBuilder handoff = new StringBuilder();
            int completed = 0;
            String finalText = "";
            for (int i = 0; i < team.size(); i++) {
                if (Api.CANCEL.get()) break;
                final Agent agent = team.get(i);
                final int index = i;
                UI.post(() -> listener.onAgentStart(index, agent, team.size()));

                String prompt = "مهمة المستخدم:\n" + goal
                        + "\n\nأنت " + agent.name + " — " + agent.role + " في فريق " + TEAM_NAME + "."
                        + "\nالتخصص: " + agent.role + "."
                        + (handoff.length() == 0 ? "" : "\n\nأعمال الفريق السابقة:\n" + handoff)
                        + toolManifest()
                        + "\n\nأنجز دورك الآن بجودة عالية. إذا كان الطلب يتضمن بناء مشروع أو فحص ملفات أو اختبار كود، استخدم الأدوات المتاحة فعليًا (مع project=\"default\" عند عدم تحديد اسم). "
                        + "عند الانتهاء قدّم ملخصك النهائي للوكيل التالي بلغة المستخدم.";

                String output = null;
                String lastError = null;
                StringBuilder toolTrace = new StringBuilder();
                for (int step = 0; step <= MAX_TOOLS_PER_AGENT && !Api.CANCEL.get(); step++) {
                    String stepReply = null;
                    int attempts = Math.max(3, providers.size());
                    for (int attempt = 0; attempt < attempts && stepReply == null; attempt++) {
                        if (Api.CANCEL.get()) break;
                        Provider provider = providers.get(attempt % providers.size());
                        try {
                            stepReply = Api.chatLive(provider, agent.system, prompt, (header, partial) -> {
                                String tail = partial == null ? "" : partial;
                                if (tail.length() > 1800) tail = "…\n" + tail.substring(tail.length() - 1800);
                                String shown = (toolTrace.length() > 0 ? toolTrace + "\n" : "") + tail;
                                UI.post(() -> listener.onAgentPartial(index, agent, shown));
                            });
                        } catch (Exception e) {
                            if (String.valueOf(e.getMessage()).contains("GENERATION_STOPPED")) break;
                            lastError = e.getMessage() == null ? "خطأ غير معروف" : e.getMessage();
                            try { Thread.sleep(700L * (attempt + 1)); } catch (InterruptedException ignored) { }
                        }
                    }
                    if (stepReply == null || stepReply.trim().isEmpty()) {
                        break;
                    }
                    JSONObject tc = step < MAX_TOOLS_PER_AGENT ? parseToolCall(stepReply) : null;
                    if (tc == null) {
                        output = (toolTrace.length() > 0 ? toolTrace + "\n\n" : "") + stepReply;
                        break;
                    }
                    String tName = tc.optString("name");
                    JSONObject tArgs = tc.optJSONObject("arguments");
                    String tResult;
                    try {
                        tResult = BuddyMcpServer.executeTool(c, tName, tArgs);
                    } catch (Throwable te) {
                        tResult = "Error: " + (te.getMessage() == null ? te.getClass().getSimpleName() : te.getMessage());
                    }
                    if (tResult.length() > 4000) tResult = tResult.substring(0, 4000) + "\n…[truncated]";
                    boolean toolOk = tResult != null && !tResult.startsWith("Error:") && !tResult.startsWith("Denied");
                    toolTrace.append("🔧 ").append(tName).append(toolOk ? " ✓\n" : " ✗\n");
                    final String progressShown = toolTrace.toString();
                    UI.post(() -> listener.onAgentPartial(index, agent, progressShown));
                    prompt += "\n\nاستدعاء أداة: " + tName + " " + (tArgs == null ? "{}" : tArgs.toString())
                            + "\nنتيجة الأداة:\n" + tResult
                            + "\n\nواصل بخطوة أداة أخرى إن لزم، أو قدّم ردك النهائي للوكيل التالي.";
                    output = (toolTrace.length() > 0 ? toolTrace + "\n\n" : "") + stepReply;
                }

                final boolean ok = output != null && !output.trim().isEmpty();
                if (ok) {
                    completed++;
                    String handoffOut = output.length() > 4500
                            ? output.substring(0, 4500) + "\n[…تم اختصار التسليم]" : output;
                    String block = "\n\n--- " + agent.emoji + " " + agent.name + " (" + agent.role + ") ---\n" + handoffOut;
                    handoff.append(block);
                    if (handoff.length() > 16000) handoff.delete(0, handoff.length() - 16000);
                    finalText = output;
                    String finalOut = output;
                    UI.post(() -> listener.onAgentDone(index, agent, finalOut, true));
                } else {
                    String note = "\n\n--- " + agent.emoji + " " + agent.name + " ---\nتعذّر إكمال هذا الدور"
                            + (lastError == null ? "" : ": " + lastError);
                    handoff.append(note);
                    String finalErr = lastError;
                    UI.post(() -> listener.onAgentDone(index, agent,
                            finalErr == null ? "تعذّر إكمال هذا الدور" : finalErr, false));
                }
            }
            if (finalText.trim().isEmpty()) {
                finalText = handoff.length() == 0
                        ? "تعذّر تشغيل فريق Agent Heroes. تحقق من الاتصال ثم أعد المحاولة."
                        : handoff.toString();
            }
            final String result = finalText;
            final int done = completed;
            UI.post(() -> listener.onFinished(result, done, team.size()));
        }).start();
    }
}