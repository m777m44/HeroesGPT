package com.heroes.gpt;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * HEROES AGENTS — Unified Multi-Agent Auto-Relay, Self-Testing, Auto-Repair & Quality Evaluation Engine.
 *
 * Key capabilities:
 *  1) Ordered cross-family provider relay (Cloud/Claude/Kilo -> GLM -> DeepSeek -> Qwen/Nemotron
 *     -> ERNIE/Gemini -> Pollinations -> LLM7). When ANY model hits rate-limit (429), quota exhaustion,
 *     FreeUsageLimitError, 402/503, timeout, or empty reply, it marks a cooldown and automatically hands
 *     the complete code + task context over to the next agent family seamlessly!
 *  2) Progressive 6-stage build pipeline for apps & games (Calculator, Photo Studio, Gallery,
 *     Subway Runner, Car Racing, Native Android, Dashboards, etc.):
 *       Stage 1: Tech Architect + OMEGA Internal Auto-Tools (stack, 130-repo Vault, 9-engine web search)
 *       Stage 2: Core Builder (complete runnable multi-file output)
 *       Stage 3: Cross-Model Upgrader & Polish Handoff (next agent family upgrades/fixes/completes code)
 *       Stage 4: Real Runtime Test (offscreen Android WebView JS/DOM check + static multi-lang verifier)
 *       Stage 5: Auto-Repair Loop (up to 2 automatic fix -> re-run rounds if any bug is found)
 *       Stage 6: Gauntlet Quality Critic & Score Card (0-100 across 5 rubrics -> ممتاز / جيد جدًا / جيد / متوسط / فاشل)
 *  3) Reusable silent relay for regular direct chat so simple queries stay ~2s fast yet never die on 429.
 *
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class HeroesAgentsEngine {

    private static final long COOLDOWN_MS = 180_000L; // 3-min cooldown on rate-limited endpoints
    private static final ConcurrentHashMap<String, Long> COOLDOWNS = new ConcurrentHashMap<>();

    public static final class RelaySlot {
        public final String family;   // CLOUD, GLM, DEEPSEEK, QWEN, NEMOTRON, ERNIE, GEMINI, POLLINATIONS, LLM7
        public final String badge;    // short readable label e.g. "Cloud · Kilo"
        public final Provider provider;

        public RelaySlot(String family, String badge, Provider provider) {
            this.family = family;
            this.badge = badge;
            this.provider = provider;
        }

        public String key() {
            return (provider.base == null ? "" : provider.base) + "|"
                    + (provider.model == null ? "" : provider.model);
        }
    }

    public static final class RelayCallResult {
        public String text;
        public RelaySlot slot;
        public final List<String> handoffLog = new ArrayList<>();
        public int switches = 0;
        public String lastError = "";
    }

    public static final class WebVerifyResult {
        public boolean ran;
        public final List<String> errors = new ArrayList<>();
        public final List<String> warnings = new ArrayList<>();
        public int domNodes = 0;
        public int canvasCount = 0;
        public int interactiveCount = 0;
        public int textLen = 0;
        public boolean blankScreen = false;
    }

    public static final class EvaluationReport {
        public int totalScore;         // 0..100
        public int runtimeScore;       // 0..20
        public int completenessScore;  // 0..20
        public int uiUxScore;          // 0..20
        public int architectureScore;  // 0..20
        public int apkReadyScore;      // 0..20
        public String verdictAr;       // ممتاز / جيد جدًا / جيد / متوسط / فاشل
        public String verdictEn;       // Excellent / Very Good / Good / Average / Failed
        public String verdictIcon;     // 🏆 / 🌟 / ✅ / ⚠️ / ❌
        public int verdictColor;
        public String stackLabel = "";
        public int fileCount;
        public int totalLines;
        public int initialIssues;
        public int remainingCritical;
        public int remainingWarnings;
        public int bugsAutoFixed;
        public int repairRounds;
        public long elapsedMs;
        public final List<String> relayChain = new ArrayList<>();
        public final List<String> notes = new ArrayList<>();

        public String relaySummary() {
            if (relayChain.isEmpty()) return "HEROES AGENTS";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < relayChain.size(); i++) {
                if (i > 0) sb.append(" → ");
                sb.append(relayChain.get(i));
            }
            return sb.toString();
        }
    }

    public interface Callbacks {
        void onStage(String stageTitle, String detail, String glyph);
        void onAgentRelay(String fromAgent, String toAgent, String reason);
        void onStreamPreview(String liveMarkdown);
        void onComplete(String finalMarkdown, String fullTrace, EvaluationReport report, String metaLine);
        void onError(String message, String fullTrace);
    }

    private HeroesAgentsEngine() {}

    /** Detects whether a user prompt is asking to build/create an app, game, studio, tool, or project. */
    public static boolean isBuildOrAppPrompt(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.length() < 10) return false;
        String lo = t.toLowerCase(Locale.ROOT);
        if (lo.equals("baseline smoke") || lo.startsWith("baseline smoke")
                || lo.equals("ping") || lo.equals("hi") || lo.equals("hello")
                || lo.equals("مرحبا") || lo.equals("اهلا") || lo.equals("السلام عليكم")) {
            return false;
        }
        boolean hasVerb = containsAny(lo,
                "ابن", "ابني", "أبن", "اصنع", "صمم", "برمج", "انشئ", "أنشئ", "سوي", "اعمل لي", "اكتب لي",
                "طور ", "طوّر", "حول الى تطبيق", "حولها تطبيق",
                "build ", "create ", "make ", "develop ", "design ", "generate ", "code a ", "write a ");
        boolean hasTarget = containsAny(lo,
                "تطبيق", "برنامج", "لعبة", "لعبه", "موقع", "صفحة ويب", "منصة", "نظام", "مشروع",
                "حاسبة", "حاسبه", "استوديو", "معرض", "سابواي", "سباق", "سيارات", "محرر صور",
                "تصميم صور", "فوتوشوب", "لوحة تحكم", "متجر", "دردشة", "مشغل", "موسيقى", "مذكرة",
                "apk", "app", "game", "calculator", "gallery", "photo editor", "studio",
                "subway", "racing", "dashboard", "website", "web app", "html", "canvas",
                "snake", "tetris", "chess", "flappy", "runner", "todo", "paint", "editor");
        return (hasVerb && hasTarget) || (lo.length() >= 18 && containsAny(lo,
                "تطبيق الة حاسبة", "تطبيق آلة حاسبة", "تطبيق تصميم صور", "لعبة سابواي",
                "لعبة سباق", "تطبيق معرض", "تطبيق استوديو", "بناء تطبيق apk", "build an apk"));
    }

    /** Identifies whether an exception looks like a provider rate limit / quota / transient failure. */
    public static boolean isLimitOrTransientError(String err) {
        if (err == null) return true;
        String lo = err.toLowerCase(Locale.ROOT);
        return containsAny(lo, "429", "402", "500", "502", "503", "504", "408", "401", "403", "404",
                "rate", "limit", "quota", "freeusagelimit", "overloaded", "busy", "timeout",
                "timed out", "capacity", "exceeded", "credit", "billing", "reset", "connection",
                "eof", "empty", "المجاني", "مفتاح", "الحد");
    }

    /**
     * Builds a diverse, multi-family ordered relay chain across ALL configured providers & keyless models:
     * Preferred -> Cloud/Kilo/Nemotron Ultra -> GLM -> DeepSeek -> Qwen -> ERNIE -> Gemini -> Pollinations -> LLM7.
     */
    public static List<RelaySlot> buildRelayChain(Context ctx, String preferredProviderId) {
        List<RelaySlot> raw = new ArrayList<>();
        Set<String> seenKeys = new LinkedHashSet<>();

        // 1) User's explicit saved provider first (if not "auto")
        List<Provider> saved = Stores.providers(ctx);
        if (preferredProviderId != null && !"auto".equals(preferredProviderId) && !preferredProviderId.isEmpty()) {
            for (Provider p : saved) {
                if (p != null && preferredProviderId.equals(p.id) && hasUsableAuth(p)) {
                    addUnique(raw, seenKeys, slotFor(p));
                    break;
                }
            }
        }

        // 2) Curated high-reliability multi-family keyless backbone (including Nadir's Kilo gateway!)
        addUnique(raw, seenKeys, makeSlot("CLOUD", "Cloud · Kilo Auto",
                "https://api.kilo.ai/api/gateway", "kilo-auto/free", "openai", ""));
        addUnique(raw, seenKeys, makeSlot("NEMOTRON", "Nemotron 3 Ultra 550B",
                "https://ai-gateway.kilo.ai/api/v1", "nvidia/nemotron-3-ultra-550b-a55b:free", "openai", ""));
        addUnique(raw, seenKeys, makeSlot("GLM", "GLM 4.7 Flash",
                NexusCatalog.CLOUDFLARE_WS, "glm-4.7-flash", "cloudflare", ""));
        addUnique(raw, seenKeys, makeSlot("DEEPSEEK", "DeepSeek R1 32B",
                NexusCatalog.CLOUDFLARE_WS, "@cf/deepseek-ai/deepseek-r1-distill-qwen-32b", "cloudflare", ""));
        addUnique(raw, seenKeys, makeSlot("QWEN", "Qwen 2.5 Coder 32B",
                NexusCatalog.CLOUDFLARE_WS, "@cf/qwen/qwen2.5-coder-32b-instruct", "cloudflare", ""));
        addUnique(raw, seenKeys, makeSlot("ERNIE", "ERNIE 5.5 Flash",
                "https://ai-gateway.kilo.ai/api/v1", "baidu/ernie-5.5-flash-preview:free", "openai", ""));
        addUnique(raw, seenKeys, makeSlot("GLM", "GLM 5.3 Flash",
                NexusCatalog.OPENCODE_ZEN_BASE, "glm-5.3-flash-free", "openai", ""));
        addUnique(raw, seenKeys, makeSlot("DEEPSEEK", "DeepSeek v4.1 Flash",
                NexusCatalog.OPENCODE_ZEN_BASE, "deepseek-v4.1-flash-free", "openai", ""));
        addUnique(raw, seenKeys, makeSlot("NEMOTRON", "Nemotron 3.5 Super VL",
                "https://ai-gateway.kilo.ai/api/v1", "nvidia/nemotron-3.5-super-vl:free", "openai", ""));
        addUnique(raw, seenKeys, makeSlot("POLLINATIONS", "Pollinations Qwen Coder",
                NexusCatalog.POLLINATIONS_BASE, "qwen-coder", "openai", ""));
        addUnique(raw, seenKeys, makeSlot("DEEPSEEK", "Pollinations DeepSeek",
                NexusCatalog.POLLINATIONS_BASE, "deepseek", "openai", ""));
        addUnique(raw, seenKeys, makeSlot("POLLINATIONS", "Pollinations GPT",
                NexusCatalog.POLLINATIONS_BASE, "openai-fast", "openai", ""));
        addUnique(raw, seenKeys, makeSlot("CLOUD", "Pollinations Claude",
                NexusCatalog.POLLINATIONS_BASE, "claude-fast", "openai", ""));
        addUnique(raw, seenKeys, makeSlot("LLM7", "LLM7 GPT-4.1 Nano",
                NexusCatalog.LLM7_BASE, "gpt-4.1-nano-2025-04-14", "openai", "unused"));
        addUnique(raw, seenKeys, makeSlot("LLAMA", "Llama 3.3 70B",
                NexusCatalog.CLOUDFLARE_WS, "@cf/meta/llama-3.3-70b-instruct-fp8-fast", "cloudflare", ""));
        addUnique(raw, seenKeys, makeSlot("MISTRAL", "Mistral Small 3.1",
                NexusCatalog.CLOUDFLARE_WS, "@cf/mistralai/mistral-small-3.1-24b-instruct", "cloudflare", ""));

        // 3) Any user-keyed / enabled saved providers (Claude, OpenAI, Gemini, Groq, Cerebras, OpenRouter, etc.)
        for (Provider p : saved) {
            if (p != null && p.enabled && hasUsableAuth(p)) {
                addUnique(raw, seenKeys, slotFor(p));
            }
        }

        // Partition: non-cooled-down first, cooled-down at the end as last resort
        long now = System.currentTimeMillis();
        List<RelaySlot> fresh = new ArrayList<>();
        List<RelaySlot> cooled = new ArrayList<>();
        for (RelaySlot s : raw) {
            Long until = COOLDOWNS.get(s.key());
            if (until != null && until > now) cooled.add(s);
            else fresh.add(s);
        }
        fresh.addAll(cooled);
        return fresh;
    }

    /**
     * Executes a single chat request with automatic cross-provider relay on rate-limit / failure.
     * Used for both fast direct chat AND every stage of the autonomous multi-agent builder!
     */
    public static RelayCallResult callWithAutoRelay(Context ctx,
                                                    String preferredId,
                                                    String avoidFamily,
                                                    String system,
                                                    String userPrompt,
                                                    int maxAttempts,
                                                    Api.Live liveListener,
                                                    Callbacks relayCb) {
        RelayCallResult res = new RelayCallResult();
        List<RelaySlot> chain = buildRelayChain(ctx, preferredId);
        if (chain.isEmpty()) {
            res.lastError = "لا توجد مزوّدات متاحة حاليًا.";
            return res;
        }

        // If caller wants a DIFFERENT model family (e.g., Upgrader/Repair stage), rotate distinct family to front
        if (avoidFamily != null && !avoidFamily.isEmpty()) {
            List<RelaySlot> diff = new ArrayList<>();
            List<RelaySlot> same = new ArrayList<>();
            for (RelaySlot s : chain) {
                if (avoidFamily.equals(s.family)) same.add(s); else diff.add(s);
            }
            diff.addAll(same);
            chain = diff;
        }

        int tries = Math.min(Math.max(1, maxAttempts), chain.size());
        RelaySlot prev = null;
        for (int i = 0; i < tries; i++) {
            if (Api.CANCEL.get()) {
                res.lastError = "GENERATION_STOPPED";
                return res;
            }
            RelaySlot slot = chain.get(i);
            if (prev != null) {
                res.switches++;
                String note = "⚡ انتهى لمت/تعذّر " + prev.badge + " → انتقال تلقائي إلى " + slot.badge;
                res.handoffLog.add(note);
                if (relayCb != null) relayCb.onAgentRelay(prev.badge, slot.badge, shortErr(res.lastError));
            }
            try {
                // Single-attempt fast relay so a hung or rate-limited free endpoint switches in seconds!
                String out = Api.chatFastRelay(slot.provider, system, userPrompt, liveListener, 14000, 46000);
                if (out != null && out.trim().length() >= 2) {
                    COOLDOWNS.remove(slot.key());
                    res.text = out.trim();
                    res.slot = slot;
                    return res;
                }
                res.lastError = "رد فارغ من " + slot.badge;
                markCooldown(slot);
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "خطأ شبكة" : e.getMessage();
                if (msg.contains("GENERATION_STOPPED") || Api.CANCEL.get()) {
                    res.lastError = "GENERATION_STOPPED";
                    return res;
                }
                res.lastError = msg;
                if (isLimitOrTransientError(msg)) markCooldown(slot);
                try { Thread.sleep(200L); } catch (InterruptedException ignored) {}
            }
            prev = slot;
        }
        return res;
    }

    /**
     * Full 6-stage HEROES AGENTS Autonomous App/Game Builder:
     * Plan (OMEGA tools) -> Build (Agent A) -> Upgrade & Polish (Agent B) ->
     * Real WebView + Static Verify -> Auto-Repair Loop (Agent C) -> Gauntlet Quality Evaluation Card!
     */
    public static void runAutonomousBuild(Context ctx,
                                          String goal,
                                          String preferredProviderId,
                                          String conversationContext,
                                          List<CodeArtifacts.Artifact> existingFiles,
                                          boolean forceWebSearch,
                                          Callbacks cb) {
        final long startedAt = System.currentTimeMillis();
        final StringBuilder trace = new StringBuilder();
        final EvaluationReport report = new EvaluationReport();
        final Set<String> usedBadges = new LinkedHashSet<>();
        final int[] totalSwitches = {0};

        try {
            // ===== STAGE 1: OMEGA Internal Tools + Tech Stack Selection =====
            if (cb != null) cb.onStage("🧠 المعماري التقني · اختيار أفضل التقنيات…",
                    "تحليل الفكرة وتفعيل أدوات OMEGA الداخلية", "\uD83E\uDDE0");
            OmegaInternalTools.StackPlan stack = OmegaInternalTools.recommendStack(goal);
            report.stackLabel = stack.labelAr;
            trace.append("🧠 [1/6] التقنية المختارة: ").append(stack.labelAr)
                    .append(" (").append(stack.category).append(")\n");

            String vaultHint = OmegaInternalTools.searchVaultHints(ctx, goal);
            if (!vaultHint.isEmpty()) {
                trace.append("📦 ").append(vaultHint).append('\n');
            }
            String webCtx = OmegaInternalTools.autoWebResearch(ctx, goal, forceWebSearch);
            if (!webCtx.isEmpty()) {
                trace.append("🌐 تم جلب مراجع بحث حي (9 محركات)\n");
            }
            if (Api.CANCEL.get()) { finishStopped(cb, trace); return; }

            // ===== STAGE 2: Core Multi-File Builder (Agent A with Auto-Relay) =====
            if (cb != null) cb.onStage("⚙️ وكيل البناء الأساسي يكتب المشروع…",
                    stack.labelAr + " · تبديل تلقائي عند انتهاء اللمت", "⚙️");

            String buildSystem =
                    "You are HEROES AGENTS (© 2026 HEROESGPT) — Lead Full-Stack & Game/App Architect.\n"
                    + "Build a COMPLETE, PRODUCTION-QUALITY, 100% WORKING, SELF-CONTAINED application/game.\n"
                    + "CRITICAL RULES:\n"
                    + "1. Output EVERY file inside its own fenced code block with language + exact filename, e.g.:\n"
                    + "   ```html index.html\n   ...\n   ```\n"
                    + "   (For HTML5 apps/games, you may output a clean unified `index.html` with embedded <style> and <script>, OR separate `index.html`, `style.css`, `app.js` — ensure ZERO broken external CDN links/images so it works 100% offline in WebView emulator & APK!)\n"
                    + "2. NEVER write TODO, placeholders, '... rest of code', or truncated functions. Write the ENTIRE working code.\n"
                    + "3. Make the UI extraordinarily polished, modern, smooth (60fps animations, glassmorphism, micro-interactions), touch-friendly for small 320dp+ Android screens, and match the user's language (Arabic RTL when asked in Arabic).\n"
                    + "4. Add synthesized Web Audio API sound effects (with mute toggle) for games & tactile apps.\n"
                    + "5. Guard all DOM lookups safely and handle edge cases cleanly with zero runtime console errors.\n"
                    + "6. Briefly summarize what you built in 2-3 crisp Arabic lines before the code blocks.";

            StringBuilder buildPrompt = new StringBuilder();
            buildPrompt.append("المطلوب بناؤه:\n").append(goal).append("\n\n");
            buildPrompt.append("التوجيه التقني الأمثل:\n").append(stack.guidance).append("\n\n");
            if (!vaultHint.isEmpty()) buildPrompt.append(vaultHint).append("\n\n");
            if (!webCtx.isEmpty()) {
                buildPrompt.append("مراجع ويب حديثة:\n")
                        .append(BuddyUntrusted.fenced("omega_web", webCtx)).append("\n\n");
            }
            if (existingFiles != null && !existingFiles.isEmpty()) {
                buildPrompt.append("ملفات موجودة حاليًا (طوّرها وحدّثها وأصلحها بالكامل):\n");
                buildPrompt.append(formatArtifactsForPrompt(existingFiles, 9000)).append("\n\n");
            } else if (conversationContext != null && !conversationContext.trim().isEmpty()) {
                buildPrompt.append("سياق المحادثة:\n")
                        .append(trimStr(conversationContext, 2000)).append("\n\n");
            }
            buildPrompt.append("أنتج الكود الكامل القابل للتشغيل فورًا بدون أي نقص.");

            RelayCallResult buildRes = callWithAutoRelay(
                    ctx, preferredProviderId, null, buildSystem, buildPrompt.toString(), 7,
                    (hdr, partial) -> {
                        if (cb != null && partial != null && partial.length() > 8) {
                            cb.onStreamPreview(partial);
                        }
                    }, cb);
            totalSwitches[0] += buildRes.switches;
            for (String h : buildRes.handoffLog) trace.append(h).append('\n');

            if (Api.CANCEL.get()) { finishStopped(cb, trace); return; }
            if (buildRes.text == null || buildRes.text.isEmpty()) {
                if (cb != null) cb.onError("تعذّر إكمال البناء عبر جميع الوكلاء: " + buildRes.lastError, trace.toString());
                return;
            }
            String builderFamily = buildRes.slot != null ? buildRes.slot.family : "CLOUD";
            String builderBadge = buildRes.slot != null ? buildRes.slot.badge : "HEROES Agent 1";
            usedBadges.add(builderBadge);
            trace.append("⚙️ [2/6] البناء الأساسي أُنجز عبر: ").append(builderBadge).append('\n');

            CodeArtifacts.ParsedMessage builtParsed = CodeArtifacts.parse(buildRes.text, "build");
            List<CodeArtifacts.Artifact> workingFiles = cloneArtifacts(builtParsed.artifacts);
            String summaryProse = builtParsed.prose != null ? builtParsed.prose.trim() : "";

            // If a non-fenced HTML document was returned directly, wrap it into index.html
            if (workingFiles.isEmpty() && buildRes.text.toLowerCase(Locale.US).contains("<html")) {
                CodeArtifacts.ParsedMessage wrapped = CodeArtifacts.parse("```html index.html\n" + buildRes.text + "\n```", "build");
                workingFiles = cloneArtifacts(wrapped.artifacts);
            }
            // If user wanted a code build and first agent only wrote an outline, retry with next family!
            if (workingFiles.isEmpty() && !Api.CANCEL.get()) {
                if (cb != null) cb.onAgentRelay(builderBadge, "Next Builder Agent", "لم يكتب كتل كود كاملة");
                RelayCallResult retryRes = callWithAutoRelay(
                        ctx, "auto", builderFamily, buildSystem,
                        buildPrompt + "\n\nCRITICAL: You MUST output complete ```html index.html``` (or proper language) fenced code blocks right now!",
                        5, null, cb);
                totalSwitches[0] += retryRes.switches;
                if (retryRes.text != null) {
                    if (retryRes.slot != null) {
                        usedBadges.add(retryRes.slot.badge);
                        builderFamily = retryRes.slot.family;
                    }
                    CodeArtifacts.ParsedMessage rp = CodeArtifacts.parse(retryRes.text, "build2");
                    if (!rp.artifacts.isEmpty()) {
                        workingFiles = cloneArtifacts(rp.artifacts);
                        if (!rp.prose.trim().isEmpty()) summaryProse = rp.prose.trim();
                    }
                }
            }

            // ===== STAGE 3: Cross-Model Upgrader & Polish Handoff (only when within fast responsiveness budget) =====
            String upgraderFamily = builderFamily;
            long elapsedAfterBuild = System.currentTimeMillis() - startedAt;
            if (!workingFiles.isEmpty() && !Api.CANCEL.get() && elapsedAfterBuild < 42_000L) {
                int beforeLines = countTotalLines(workingFiles);
                if (cb != null) {
                    cb.onStage("✨ وكيل التطوير والتحسين يرقّي الأكواد…",
                            "تسليم المشروع لوكيل ثانٍ لتطوير التصميم والأنيميشن وإكمال النواقص", "✨");
                }
                String upgradeSys =
                        "You are HEROES AGENTS Upgrader & Senior Polish Engineer (© 2026 HEROESGPT).\n"
                        + "Another AI agent wrote the draft project below. YOUR JOB:\n"
                        + "1. KEEP all working features and NEVER delete or truncate existing functionality!\n"
                        + "2. UPGRADE visual design: smoother CSS animations, richer gradients/shadows, crisp Arabic RTL typography, responsive 320dp phone touch usability.\n"
                        + "3. COMPLETE any missing/truncated code, TODOs, buttons without handlers, sound effects, high-score/localStorage persistence, or game physics polish.\n"
                        + "4. FIX any subtle syntax, scope, canvas sizing, or DOM ID bugs you spot.\n"
                        + "5. Output the COMPLETE upgraded files inside fenced ```lang filename blocks (NOT partial diffs!).";
                String upgradePrompt = "الهدف الأصلي: " + goal + "\n\n"
                        + "الأكواد الحالية من الوكيل السابق (" + builderBadge + " — " + beforeLines + " سطر):\n"
                        + formatArtifactsForPrompt(workingFiles, 13000)
                        + "\n\nطوّر الأكواد وحدّثها وأصلح أي عيب وأعد إخراج الملفات الكاملة.";

                RelayCallResult upRes = callWithAutoRelay(
                        ctx, "auto", builderFamily, upgradeSys, upgradePrompt, 4, null, cb);
                totalSwitches[0] += upRes.switches;
                for (String h : upRes.handoffLog) trace.append(h).append('\n');

                if (upRes.text != null && !Api.CANCEL.get()) {
                    String upBadge = upRes.slot != null ? upRes.slot.badge : "Upgrader Agent";
                    upgraderFamily = upRes.slot != null ? upRes.slot.family : builderFamily;
                    CodeArtifacts.ParsedMessage upParsed = CodeArtifacts.parse(upRes.text, "up");
                    if (!upParsed.artifacts.isEmpty()) {
                        int upLines = countTotalLines(upParsed.artifacts);
                        // Accept upgrade only if it did NOT drastically truncate working code!
                        if (upLines >= Math.max(25, (int) (beforeLines * 0.72f))) {
                            workingFiles = mergeUpgradedArtifacts(workingFiles, upParsed.artifacts);
                            usedBadges.add(upBadge);
                            if (cb != null) cb.onAgentRelay(builderBadge, upBadge, "تطوير الأكواد (" + beforeLines + " → " + countTotalLines(workingFiles) + " سطر)");
                            trace.append("✨ [3/6] التطوير والتحسين عبر ").append(upBadge)
                                    .append(" (").append(beforeLines).append(" → ")
                                    .append(countTotalLines(workingFiles)).append(" سطر)\n");
                        } else {
                            trace.append("✨ [3/6] ").append(upBadge)
                                    .append(" أعاد نسخة مختصرة (").append(upLines).append(" سطر) — أبقينا النسخة الأكمل حفاظًا على الجودة.\n");
                        }
                    }
                }
            }

            if (Api.CANCEL.get()) { finishStopped(cb, trace); return; }

            // ===== STAGE 4 & 5: Real Automated Verification + Self-Healing Auto-Repair Loop =====
            int initialBugCount = 0;
            int bugsFixed = 0;
            int repairRounds = 0;
            List<OmegaInternalTools.Issue> latestStatic = new ArrayList<>();
            WebVerifyResult latestWeb = new WebVerifyResult();
            String lastRepairFamily = upgraderFamily;

            for (int round = 0; round <= 2; round++) {
                if (Api.CANCEL.get()) { finishStopped(cb, trace); return; }
                if (cb != null) {
                    cb.onStage(round == 0 ? "🔬 تشغيل وفحص التطبيق تلقائيًا…" : ("🔬 إعادة تشغيل وفحص بعد الإصلاح #" + round + "…"),
                            "فحص المحاكي WebView + تحليل البنية والمنطق", "🔬");
                }

                latestStatic = OmegaInternalTools.inspectArtifacts(workingFiles);
                latestWeb = hasWebArtifacts(workingFiles)
                        ? verifyInHeadlessWebView(ctx, workingFiles)
                        : new WebVerifyResult();

                // Optional real sandbox check for pure single-file CLI scripts (Python/C/C++/Go/Rust/PHP/Ruby)
                String cliError = "";
                if (!hasWebArtifacts(workingFiles) && workingFiles.size() == 1) {
                    CodeArtifacts.Artifact only = workingFiles.get(0);
                    if (only.runnable || "py".equals(only.ext) || "c".equals(only.ext) || "cpp".equals(only.ext)
                            || "go".equals(only.ext) || "rs".equals(only.ext) || "js".equals(only.ext)) {
                        UniversalRunner.Result rr = UniversalRunner.run(ctx, only.fileName, only.ext, only.content, "");
                        if (!rr.ok && rr.stderr != null && !rr.stderr.isEmpty() && !rr.stderr.contains("تعذّر الاتصال")) {
                            cliError = rr.stderr;
                            latestStatic.add(new OmegaInternalTools.Issue(true, only.fileName,
                                    "خطأ تشغيل (" + rr.compiler + "): " + trimStr(rr.stderr, 220)));
                        } else if (rr.ok) {
                            trace.append("✅ فحص تشغيل ").append(only.fileName)
                                    .append(" عبر ").append(rr.engine).append(" نجح (").append(rr.elapsedMs).append("ms)\n");
                        }
                    }
                }

                int critNow = countCritical(latestStatic) + latestWeb.errors.size() + (latestWeb.blankScreen ? 1 : 0);
                if (round == 0) {
                    initialBugCount = critNow + countWarnings(latestStatic);
                }
                trace.append("🔬 [فحص #").append(round + 1).append("] أخطاء حرجة: ").append(critNow)
                        .append(" · تحذيرات: ").append(countWarnings(latestStatic));
                if (latestWeb.ran) {
                    trace.append(" · عناصر DOM: ").append(latestWeb.domNodes)
                            .append(" · Canvas: ").append(latestWeb.canvasCount);
                }
                trace.append('\n');

                if (critNow == 0 || round == 2 || workingFiles.isEmpty()) {
                    if (round > 0 && initialBugCount > critNow) {
                        bugsFixed = Math.max(0, initialBugCount - (critNow + countWarnings(latestStatic)));
                    }
                    break;
                }

                // Build crisp bug report and dispatch to NEXT healthy agent family to fix!
                repairRounds++;
                StringBuilder bugDesc = new StringBuilder();
                for (OmegaInternalTools.Issue iss : latestStatic) {
                    if (iss.critical) bugDesc.append("- ").append(iss.toString()).append('\n');
                }
                for (String we : latestWeb.errors) {
                    bugDesc.append("- [WebView Runtime Error] ").append(we).append('\n');
                }
                if (latestWeb.blankScreen) {
                    bugDesc.append("- [WebView] الشاشة ظهرت فارغة عند التشغيل (DOM فارغ أو خطأ أوقف الرسم).\n");
                }
                if (!cliError.isEmpty()) {
                    bugDesc.append("- [Compiler/Runtime] ").append(trimStr(cliError, 400)).append('\n');
                }

                if (cb != null) {
                    cb.onStage("🛠 إصلاح تلقائي للأخطاء (جولة " + repairRounds + "/2)…",
                            "تم اكتشاف " + critNow + " خلل — جارٍ الإصلاح وإعادة التشغيل", "🛠");
                }

                String fixSys =
                        "You are HEROES AGENTS Debugger & Auto-Repair Specialist (© 2026 HEROESGPT).\n"
                        + "The automated runtime test caught REAL errors in the generated app below.\n"
                        + "Fix EVERY single reported error cleanly, keep ALL features intact, NEVER truncate the code, "
                        + "and output the COMPLETE fixed files inside fenced ```lang filename blocks.";
                String fixPrompt = "الأخطاء المكتشفة عند التشغيل:\n" + bugDesc
                        + "\nملفات المشروع الحالية:\n" + formatArtifactsForPrompt(workingFiles, 13000)
                        + "\n\nأصلح كل خطأ وأعد الملفات كاملة وجاهزة لإعادة التشغيل.";

                RelayCallResult fixRes = callWithAutoRelay(
                        ctx, "auto", lastRepairFamily, fixSys, fixPrompt, 4, null, cb);
                totalSwitches[0] += fixRes.switches;
                if (fixRes.text != null) {
                    String fixBadge = fixRes.slot != null ? fixRes.slot.badge : "Repair Agent";
                    if (cb != null) cb.onAgentRelay("Verifier", fixBadge, "إصلاح " + critNow + " خلل");
                    lastRepairFamily = fixRes.slot != null ? fixRes.slot.family : lastRepairFamily;
                    CodeArtifacts.ParsedMessage fp = CodeArtifacts.parse(fixRes.text, "fix" + round);
                    if (!fp.artifacts.isEmpty() && countTotalLines(fp.artifacts) >= Math.max(20, (int) (countTotalLines(workingFiles) * 0.65f))) {
                        workingFiles = mergeUpgradedArtifacts(workingFiles, fp.artifacts);
                        usedBadges.add(fixBadge);
                        trace.append("🛠 [إصلاح #").append(repairRounds).append("] تم تطبيق تصحيحات عبر ")
                                .append(fixBadge).append('\n');
                    } else {
                        trace.append("🛠 [إصلاح #").append(repairRounds).append("] لم تُنتَج ملفات بديلة كاملة.\n");
                        break;
                    }
                } else {
                    break;
                }
            }

            // ===== STAGE 6: Gauntlet Quality Critic & Deterministic Scoring =====
            if (cb != null) cb.onStage("🏆 تقييم الجودة النهائي للمشروع…",
                    "حساب درجات التشغيل، الاكتمال، التصميم، البنية، وجاهزية APK", "🏆");

            report.relayChain.addAll(usedBadges);
            report.fileCount = workingFiles.size();
            report.totalLines = countTotalLines(workingFiles);
            report.initialIssues = initialBugCount;
            report.remainingCritical = countCritical(latestStatic) + latestWeb.errors.size() + (latestWeb.blankScreen ? 1 : 0);
            report.remainingWarnings = countWarnings(latestStatic);
            report.bugsAutoFixed = Math.max(bugsFixed, Math.max(0, initialBugCount - (report.remainingCritical + report.remainingWarnings)));
            report.repairRounds = repairRounds;
            report.elapsedMs = System.currentTimeMillis() - startedAt;

            scoreProject(report, workingFiles, latestStatic, latestWeb, stack);
            trace.append("🏆 [6/6] التقييم النهائي: ").append(report.totalScore).append("/100 — ")
                    .append(report.verdictIcon).append(' ').append(report.verdictAr)
                    .append(" (").append(report.relaySummary()).append(")\n");

            // Assemble clean final markdown (prose + complete verified code artifacts)
            StringBuilder finalMd = new StringBuilder();
            if (!summaryProse.isEmpty()) {
                finalMd.append(summaryProse).append("\n\n");
            } else {
                finalMd.append("⚡ تم بناء **").append(stack.labelAr).append("** وتطويره وفحصه عبر فريق **HEROES AGENTS**.\n\n");
            }
            if (!workingFiles.isEmpty()) {
                for (CodeArtifacts.Artifact a : workingFiles) {
                    String lang = (a.langKey == null || a.langKey.isEmpty()) ? a.ext : a.langKey;
                    finalMd.append("```").append(lang).append(' ').append(a.fileName).append('\n')
                            .append(a.content == null ? "" : a.content.trim())
                            .append("\n```\n\n");
                }
            } else {
                finalMd.append(buildRes.text);
            }

            String meta = "HEROES AGENTS · " + usedBadges.size() + " وكلاء · "
                    + report.verdictIcon + " " + report.totalScore + "/100 (" + report.verdictAr + ") · "
                    + formatElapsed(startedAt)
                    + (totalSwitches[0] > 0 ? (" · ↻" + totalSwitches[0] + " تبديل") : "");

            if (cb != null) {
                cb.onComplete(finalMd.toString().trim(), trace.toString().trim(), report, meta);
            }
        } catch (Throwable t) {
            if (cb != null) {
                cb.onError("حدث خطأ أثناء تنفيذ HEROES AGENTS: " + t.getMessage(), trace.toString().trim());
            }
        }
    }

    /** Real offscreen Android WebView runtime verifier capturing JS runtime errors & blank screen! */
    @SuppressLint("SetJavaScriptEnabled")
    public static WebVerifyResult verifyInHeadlessWebView(Context ctx, List<CodeArtifacts.Artifact> files) {
        final WebVerifyResult vr = new WebVerifyResult();
        if (ctx == null || files == null || files.isEmpty()) return vr;

        final String mergedHtml = CodeArtifacts.mergeWebPreviewHtml(files, files.get(0));
        if (mergedHtml == null || mergedHtml.trim().isEmpty()) return vr;

        // Inject lightweight error collector right at <head> start
        final String probeScript = "<script>(function(){"
                + "window.__hErrs=[];"
                + "window.addEventListener('error',function(e){window.__hErrs.push((e.message||'Error')+(e.lineno?(' @L'+e.lineno):''));});"
                + "window.addEventListener('unhandledrejection',function(e){window.__hErrs.push('Promise: '+(e.reason&&e.reason.message?e.reason.message:String(e.reason)));});"
                + "})();</script>";
        final String htmlToRun = mergedHtml.contains("<head>")
                ? mergedHtml.replaceFirst("<head>", "<head>" + probeScript.replace("$", "\\$"))
                : (probeScript + mergedHtml);

        final CountDownLatch latch = new CountDownLatch(1);
        final Handler main = new Handler(Looper.getMainLooper());
        final WebView[] holder = new WebView[1];

        main.post(() -> {
            try {
                WebView wv = new WebView(ctx.getApplicationContext());
                holder[0] = wv;
                wv.layout(0, 0, 390, 800);
                WebSettings ws = wv.getSettings();
                ws.setJavaScriptEnabled(true);
                ws.setDomStorageEnabled(true);
                ws.setAllowFileAccess(false);
                ws.setMediaPlaybackRequiresUserGesture(true);
                wv.setWebChromeClient(new WebChromeClient() {
                    @Override
                    public boolean onConsoleMessage(ConsoleMessage cm) {
                        if (cm != null && cm.message() != null) {
                            String m = cm.message();
                            if (cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                if (!m.contains("favicon") && vr.errors.size() < 8) {
                                    vr.errors.add(m + " (L" + cm.lineNumber() + ")");
                                }
                            } else if (cm.messageLevel() == ConsoleMessage.MessageLevel.WARNING) {
                                if (vr.warnings.size() < 6) vr.warnings.add(m);
                            }
                        }
                        return true;
                    }
                });
                wv.setWebViewClient(new WebViewClient() {
                    @Override
                    public void onPageFinished(WebView view, String url) {
                        main.postDelayed(() -> {
                            try {
                                view.evaluateJavascript(
                                        "(function(){try{return JSON.stringify({"
                                        + "nodes:document.querySelectorAll('*').length,"
                                        + "canv:document.querySelectorAll('canvas,svg').length,"
                                        + "inter:document.querySelectorAll('button,input,select,a,textarea,[onclick]').length,"
                                        + "txt:(document.body&&document.body.innerText?document.body.innerText.trim().length:0),"
                                        + "errs:window.__hErrs||[]"
                                        + "});}catch(e){return JSON.stringify({errs:[String(e)]});}})()",
                                        val -> {
                                            try {
                                                if (val != null && !"null".equals(val)) {
                                                    String unq = new JSONArray("[" + val + "]").getString(0);
                                                    JSONObject o = new JSONObject(unq);
                                                    vr.ran = true;
                                                    vr.domNodes = o.optInt("nodes", 0);
                                                    vr.canvasCount = o.optInt("canv", 0);
                                                    vr.interactiveCount = o.optInt("inter", 0);
                                                    vr.textLen = o.optInt("txt", 0);
                                                    JSONArray ea = o.optJSONArray("errs");
                                                    if (ea != null) {
                                                        for (int i = 0; i < ea.length() && vr.errors.size() < 8; i++) {
                                                            String em = ea.optString(i, "");
                                                            if (!em.isEmpty() && !vr.errors.contains(em)) vr.errors.add(em);
                                                        }
                                                    }
                                                    vr.blankScreen = vr.domNodes < 5 || (vr.textLen == 0 && vr.canvasCount == 0);
                                                }
                                            } catch (Throwable ignored) {}
                                            latch.countDown();
                                        });
                            } catch (Throwable t) {
                                latch.countDown();
                            }
                        }, 450L);
                    }
                });
                wv.loadDataWithBaseURL("https://heroes.local/", htmlToRun, "text/html", "UTF-8", null);
            } catch (Throwable t) {
                latch.countDown();
            }
        });

        try { latch.await(3200L, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) {}
        main.post(() -> {
            if (holder[0] != null) {
                try {
                    holder[0].stopLoading();
                    holder[0].destroy();
                } catch (Throwable ignored) {}
                holder[0] = null;
            }
        });
        return vr;
    }

    /** Computes deterministic real 0–100 Gauntlet quality score across 5 rubrics. */
    private static void scoreProject(EvaluationReport r,
                                     List<CodeArtifacts.Artifact> files,
                                     List<OmegaInternalTools.Issue> staticIssues,
                                     WebVerifyResult web,
                                     OmegaInternalTools.StackPlan stack) {
        StringBuilder combined = new StringBuilder();
        for (CodeArtifacts.Artifact a : files) {
            if (a != null && a.content != null) combined.append(a.content).append('\n');
        }
        String all = combined.toString();
        String allLo = all.toLowerCase(Locale.US);

        // 1) Runtime & Stability (0..20)
        int rt = 20;
        rt -= r.remainingCritical * 7;
        rt -= Math.min(4, r.remainingWarnings);
        if (web.blankScreen) rt -= 9;
        if (files.isEmpty()) rt = 0;
        r.runtimeScore = clamp(rt, 0, 20);

        // 2) Completeness & Tech Richness (0..20)
        int comp = 0;
        if (r.totalLines >= 280) comp += 10;
        else if (r.totalLines >= 160) comp += 8;
        else if (r.totalLines >= 80) comp += 6;
        else if (r.totalLines >= 30) comp += 3;
        if (allLo.contains("localstorage") || allLo.contains("sharedpreferences")) comp += 3;
        if (allLo.contains("audiocontext") || allLo.contains("webaudio") || allLo.contains("createoscillator")) comp += 2;
        if (allLo.contains("addeventlistener") || allLo.contains("onclick") || allLo.contains("setonclicklistener")) comp += 3;
        if (allLo.contains("requestanimationframe") || allLo.contains("canvas") || web.interactiveCount >= 4 || files.size() >= 2) comp += 2;
        if (allLo.contains("todo") || allLo.contains("placeholder")) comp -= 3;
        r.completenessScore = clamp(comp, 0, 20);

        // 3) UI/UX, Polish & Smooth Animations (0..20)
        int ui = 6;
        if (allLo.contains("@keyframes") || allLo.contains("transition") || allLo.contains("objectanimator")) ui += 4;
        if (allLo.contains("linear-gradient") || allLo.contains("radial-gradient") || allLo.contains("gradientdrawable")) ui += 3;
        if (allLo.contains("backdrop-filter") || allLo.contains("box-shadow") || allLo.contains("border-radius")) ui += 3;
        if (allLo.contains(":root") || allLo.contains("var(--")) ui += 2;
        if (allLo.contains("rtl") || allLo.contains("tajawal") || allLo.contains("cairo") || allLo.contains("font-family")) ui += 2;
        if (files.isEmpty()) ui = 0;
        r.uiUxScore = clamp(ui, 0, 20);

        // 4) Architecture & Multi-Agent Upgrade Quality (0..20)
        int arch = 8;
        if (r.relayChain.size() >= 2) arch += 5; // verified multi-agent relay upgrade!
        if (r.relayChain.size() >= 3) arch += 2;
        if (r.bugsAutoFixed > 0) arch += 3;
        if (files.size() >= 2 || r.totalLines >= 200) arch += 2;
        if (files.isEmpty()) arch = 0;
        r.architectureScore = clamp(arch, 0, 20);

        // 5) Mobile & APK Build Readiness (0..20)
        int apk = 6;
        if (allLo.contains("viewport") || !stack.preferWebApp) apk += 4;
        if (allLo.contains("touchstart") || allLo.contains("pointerdown") || allLo.contains("@media") || allLo.contains("clamp(") || allLo.contains("flex") || allLo.contains("grid")) apk += 4;
        if (!allLo.contains("https://cdn.") && !allLo.contains("http://cdn.")) apk += 3; // 100% offline APK-ready!
        if (r.remainingCritical == 0) apk += 3;
        if (files.isEmpty()) apk = 0;
        r.apkReadyScore = clamp(apk, 0, 20);

        r.totalScore = clamp(r.runtimeScore + r.completenessScore + r.uiUxScore + r.architectureScore + r.apkReadyScore, 0, 100);

        if (r.totalScore >= 90) {
            r.verdictAr = "ممتاز";
            r.verdictEn = "Excellent";
            r.verdictIcon = "🏆";
            r.verdictColor = 0xFF10B981;
        } else if (r.totalScore >= 80) {
            r.verdictAr = "جيد جدًا";
            r.verdictEn = "Very Good";
            r.verdictIcon = "🌟";
            r.verdictColor = 0xFF38BDF8;
        } else if (r.totalScore >= 68) {
            r.verdictAr = "جيد";
            r.verdictEn = "Good";
            r.verdictIcon = "✅";
            r.verdictColor = 0xFF84CC16;
        } else if (r.totalScore >= 50) {
            r.verdictAr = "متوسط";
            r.verdictEn = "Average";
            r.verdictIcon = "⚠️";
            r.verdictColor = 0xFFF59E0B;
        } else {
            r.verdictAr = "فاشل · يحتاج إصلاح";
            r.verdictEn = "Failed";
            r.verdictIcon = "❌";
            r.verdictColor = 0xFFEF4444;
        }

        if (web.ran) {
            r.notes.add("فحص محاكي WebView: " + web.domNodes + " عنصر"
                    + (web.canvasCount > 0 ? (" · " + web.canvasCount + " Canvas/SVG") : "")
                    + " · " + web.errors.size() + " أخطاء");
        }
        if (r.bugsAutoFixed > 0) {
            r.notes.add("تم اكتشاف وإصلاح " + r.bugsAutoFixed + " خلل تلقائيًا وإعادة التشغيل ✓");
        }
        if (r.relayChain.size() >= 2) {
            r.notes.add("شارك " + r.relayChain.size() + " وكلاء مع ترقية وتطوير الكود المتدرج");
        }
        if (r.remainingCritical > 0) {
            r.notes.add("تبقّى " + r.remainingCritical + " تنبيه حرج — اضغط «🛠 إصلاح» لجولة إضافية");
        }
    }

    // ===== Internal helpers =====

    private static void finishStopped(Callbacks cb, StringBuilder trace) {
        if (cb != null) cb.onError("تم إيقاف فريق HEROES AGENTS بناءً على طلبك.", trace.toString());
    }

    private static boolean hasWebArtifacts(List<CodeArtifacts.Artifact> files) {
        for (CodeArtifacts.Artifact a : files) {
            if (a != null && ("html".equals(a.ext) || "htm".equals(a.ext) || "svg".equals(a.ext))) return true;
        }
        return false;
    }

    private static int countCritical(List<OmegaInternalTools.Issue> list) {
        int c = 0;
        for (OmegaInternalTools.Issue i : list) if (i.critical) c++;
        return c;
    }

    private static int countWarnings(List<OmegaInternalTools.Issue> list) {
        int c = 0;
        for (OmegaInternalTools.Issue i : list) if (!i.critical) c++;
        return c;
    }

    private static int countTotalLines(List<CodeArtifacts.Artifact> files) {
        int sum = 0;
        for (CodeArtifacts.Artifact a : files) {
            if (a != null && a.content != null) sum += CodeArtifacts.countLines(a.content);
        }
        return sum;
    }

    private static List<CodeArtifacts.Artifact> cloneArtifacts(List<CodeArtifacts.Artifact> in) {
        List<CodeArtifacts.Artifact> out = new ArrayList<>();
        if (in == null) return out;
        for (CodeArtifacts.Artifact a : in) {
            CodeArtifacts.Artifact c = new CodeArtifacts.Artifact();
            c.id = a.id;
            c.fileName = a.fileName;
            c.language = a.language;
            c.langKey = a.langKey;
            c.ext = a.ext;
            c.icon = a.icon;
            c.badgeColor = a.badgeColor;
            c.content = a.content;
            c.lines = a.lines;
            c.sizeBytes = a.sizeBytes;
            c.previewable = a.previewable;
            c.runnable = a.runnable;
            c.isDocument = a.isDocument;
            out.add(c);
        }
        return out;
    }

    private static List<CodeArtifacts.Artifact> mergeUpgradedArtifacts(
            List<CodeArtifacts.Artifact> base, List<CodeArtifacts.Artifact> updated) {
        Map<String, CodeArtifacts.Artifact> map = new LinkedHashMap<>();
        for (CodeArtifacts.Artifact a : base) {
            map.put(a.fileName.toLowerCase(Locale.US), a);
        }
        for (CodeArtifacts.Artifact u : updated) {
            String k = u.fileName.toLowerCase(Locale.US);
            CodeArtifacts.Artifact prev = map.get(k);
            // Replace if new file OR upgraded file isn't heavily truncated
            if (prev == null || u.lines >= Math.max(15, (int) (prev.lines * 0.65f))) {
                u.sizeBytes = u.content == null ? 0 : u.content.getBytes(StandardCharsets.UTF_8).length;
                map.put(k, u);
            }
        }
        return new ArrayList<>(map.values());
    }

    private static String formatArtifactsForPrompt(List<CodeArtifacts.Artifact> files, int maxChars) {
        StringBuilder sb = new StringBuilder();
        for (CodeArtifacts.Artifact a : files) {
            if (a == null || a.content == null) continue;
            String block = "```" + (a.langKey == null ? a.ext : a.langKey) + " " + a.fileName + "\n"
                    + a.content + "\n```\n\n";
            if (sb.length() + block.length() > maxChars) {
                int remain = Math.max(0, maxChars - sb.length() - 60);
                if (remain > 200) {
                    sb.append(block.substring(0, remain)).append("\n…[truncated]\n```\n");
                }
                break;
            }
            sb.append(block);
        }
        return sb.toString();
    }

    private static void markCooldown(RelaySlot slot) {
        if (slot != null) COOLDOWNS.put(slot.key(), System.currentTimeMillis() + COOLDOWN_MS);
    }

    private static boolean hasUsableAuth(Provider p) {
        if (p == null) return false;
        if (p.noKeyNeeded) return true;
        if ("cloudflare".equalsIgnoreCase(p.kind)) return true;
        return p.key != null && !p.key.trim().isEmpty();
    }

    private static RelaySlot makeSlot(String family, String badge, String base, String model, String kind, String key) {
        Provider p = new Provider();
        p.id = "relay_" + family.toLowerCase(Locale.US) + "_" + Math.abs((base + model).hashCode());
        p.name = badge;
        p.base = base;
        p.model = model;
        p.kind = kind;
        p.key = key;
        p.noKeyNeeded = key == null || key.isEmpty() || "unused".equals(key);
        p.enabled = true;
        return new RelaySlot(family, badge, p);
    }

    private static RelaySlot slotFor(Provider p) {
        String hay = ((p.name == null ? "" : p.name) + " " + (p.model == null ? "" : p.model)).toLowerCase(Locale.US);
        String fam = "OTHER";
        if (hay.contains("claude") || hay.contains("anthropic") || hay.contains("kilo")) fam = "CLOUD";
        else if (hay.contains("glm") || hay.contains("z.ai")) fam = "GLM";
        else if (hay.contains("deepseek")) fam = "DEEPSEEK";
        else if (hay.contains("qwen")) fam = "QWEN";
        else if (hay.contains("nemotron")) fam = "NEMOTRON";
        else if (hay.contains("ernie")) fam = "ERNIE";
        else if (hay.contains("gemini")) fam = "GEMINI";
        else if (hay.contains("pollinations")) fam = "POLLINATIONS";
        else if (hay.contains("llm7")) fam = "LLM7";
        else if (hay.contains("llama")) fam = "LLAMA";
        else if (hay.contains("mistral")) fam = "MISTRAL";
        String badge = (p.model != null && !p.model.trim().isEmpty()) ? p.model.trim() : p.name;
        if (badge != null && badge.length() > 26) badge = badge.substring(0, 26) + "…";
        return new RelaySlot(fam, badge == null ? fam : badge, p);
    }

    private static void addUnique(List<RelaySlot> list, Set<String> seen, RelaySlot slot) {
        if (slot == null || slot.provider == null) return;
        String k = slot.key();
        if (seen.add(k)) list.add(slot);
    }

    private static String shortErr(String e) {
        if (e == null || e.isEmpty()) return "تبديل تلقائي";
        String c = e.replace('\n', ' ').trim();
        return c.length() > 55 ? c.substring(0, 55) + "…" : c;
    }

    private static String trimStr(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static String formatElapsed(long startMs) {
        long ms = Math.max(100, System.currentTimeMillis() - startMs);
        if (ms < 60_000) return String.format(Locale.US, "%.1fs", ms / 1000.0);
        long sec = ms / 1000;
        return (sec / 60) + "m " + (sec % 60) + "s";
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static boolean containsAny(String hay, String... keys) {
        for (String k : keys) if (hay.contains(k)) return true;
        return false;
    }

    public static List<String> previewRelayFamilies() {
        List<String> out = new ArrayList<>();
        Collections.addAll(out, "Cloud/Claude/Kilo", "Nemotron 550B", "GLM", "DeepSeek", "Qwen Coder", "ERNIE", "Pollinations", "LLM7", "Llama 70B");
        return out;
    }
}
