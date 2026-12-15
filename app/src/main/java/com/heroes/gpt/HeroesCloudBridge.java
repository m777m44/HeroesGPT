package com.heroes.gpt;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Integrated Cloud CLI Agents & Fast Gradle-less APK Engine from m777m44/Gpt.Nader.heroes
 * (heroes-src-1.0.0-bigprompt + MH-Agent multi-runtime catalog).
 *
 * Powers:
 *  - 11 autonomous CLI coding agents on GitHub Actions via bundled assets/engine/runner.py:
 *    OpenCode, Aider, OpenHands, Mini-SWE, Goose, Qwen Code, Cline, Crush, Pi, Continue, Xcode
 *  - 3 MH-Agent runtime targets (Claude Code, Antigravity, ADB/LAN Remote)
 *  - Fast Gradle-less APK workflow (aapt2 + javac + d8 + zipalign + apksigner, ~25s build!)
 *  - Java source normalizer & javac error extractor (ported from Gpt.Nader.heroes Tools.java)
 *  - GitHub Actions failed job log inspector for automatic repair loops.
 *
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class HeroesCloudBridge {

    public static final class AgentEngine {
        public final String id;
        public final String name;
        public final String icon;
        public final String role;
        public final String license;
        public final String runtime; // "cloud-cli" or "mh-runtime"
        public final String defaultModel;
        public final int color;

        AgentEngine(String id, String name, String icon, String role, String license,
                    String runtime, String defaultModel, int color) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.role = role;
            this.license = license;
            this.runtime = runtime;
            this.defaultModel = defaultModel;
            this.color = color;
        }
    }

    public static final List<AgentEngine> ALL_ENGINES = Arrays.asList(
            new AgentEngine("opencode", "OpenCode Agent", "⚡",
                    "الوكيل الأسرع والأشمل للبرمجة الكاملة وتعديل المشاريع عبر Kilo بلا مفتاح",
                    "MIT", "cloud-cli", "nvidia/nemotron-3-ultra-550b-a55b:free", 0xFF38BDF8),
            new AgentEngine("aider", "Aider Git Agent", "🧬",
                    "تعديل ملفات متعددة مع خريطة المستودع وكوميتات Git نظيفة تلقائيًا",
                    "Apache-2.0", "cloud-cli", "nvidia/nemotron-3-ultra-550b-a55b:free", 0xFF10B981),
            new AgentEngine("openhands", "OpenHands SWE", "🤖",
                    "مهندس برمجيات مستقل: يخطط، يكتب، يشغّل الاختبارات، ويصلح الأخطاء",
                    "MIT", "cloud-cli", "nvidia/nemotron-3.5-super-vl:free", 0xFF8B5CF6),
            new AgentEngine("qwen", "Qwen Code Agent", "🌀",
                    "وكيل Qwen المتخصص في الفرق الفرعية والذاكرة وهندسة الكود",
                    "Apache-2.0", "cloud-cli", "kilo-auto/free", 0xFF6366F1),
            new AgentEngine("cline", "Cline Plan & Act", "📐",
                    "تخطيط + تنفيذ + مراجعة فروقات + تشغيل أوامر الطرفية بأمان",
                    "Apache-2.0", "cloud-cli", "nvidia/nemotron-3-ultra-550b-a55b:free", 0xFF06B6D4),
            new AgentEngine("goose", "Goose Autonomous", "🦆",
                    "وكيل \u2066Linux Foundation\u2069 متعدد الأدوات ويدعم 70+ إضافة \u2066MCP\u2069",
                    "Apache-2.0", "cloud-cli", "baidu/ernie-5.5-flash-preview:free", 0xFFF59E0B),
            new AgentEngine("mini", "Mini-SWE Agent", "🔬",
                    "وكيل خفيف فائق التركيز لحل الأعطال والباقات البرمجية بدقة",
                    "MIT", "cloud-cli", "nvidia/nemotron-3.5-lightning:free", 0xFFEC4899),
            new AgentEngine("crush", "Crush Multi-Model", "💎",
                    "تبديل ذكي بين النماذج أثناء الجلسة مع دعم \u2066LSP\u2069 و \u2066MCP\u2069",
                    "FSL-MIT", "cloud-cli", "kilo-auto/free", 0xFFA855F7),
            new AgentEngine("continue", "Continue Dev CLI", "♾️",
                    "وكيل مراجعة وبناء مستمر للمشاريع وملفات \u2066CI/CD\u2069",
                    "Apache-2.0", "cloud-cli", "recursive/flint-v1.1:free", 0xFF14B8A6),
            new AgentEngine("pi", "Pi Coding Agent", "🥧",
                    "وكيل برمجي سريع وخفيف لتنفيذ مهام البناء والاختبار",
                    "MIT", "cloud-cli", "nvidia/nemotron-3.5-super-vl:free", 0xFFF97316),
            new AgentEngine("xcode", "HEROES X-Code CLI", "🛠️",
                    "بناء تطبيقات وتقارير تلقائية وتنظيم البنية الهندسية",
                    "MIT", "cloud-cli", "kilo-auto/free", 0xFF3B82F6),
            // MH-Agent multi-runtime targets integrated from m777m44/Gpt.Nader.heroes
            new AgentEngine("mh-claude-code", "Claude Code Runtime", "🧠",
                    "جسر \u2066MH-Agent\u2069 لوكيل \u2066Claude Code\u2069 (محلي/بعيد · \u2066MCP\u2069 · أذونات تفاعلية)",
                    "MH-Agent", "mh-runtime", "claude-sonnet-4-6", 0xFFD97757),
            new AgentEngine("mh-antigravity", "Antigravity 2.0", "🚀",
                    "جسر \u2066MH-Agent\u2069 لمحرك \u2066Antigravity\u2069 (تدفّق \u2066stream-json\u2069 · فحص أخطاء)",
                    "MH-Agent", "mh-runtime", "kilo-auto/free", 0xFF818CF8),
            new AgentEngine("mh-adb-lan", "ADB & LAN Remote", "📡",
                    "ربط \u2066MH-Agent\u2069 عبر \u2066ADB\u2069 اللاسلكي أو خادم \u2066OpenCode\u2069 على الشبكة المحلية",
                    "MH-Agent", "mh-runtime", "http://127.0.0.1:4096/v1", 0xFF22C55E)
    );

    private HeroesCloudBridge() {}

    /** Reads a bundled asset text file cleanly (returns "" on failure). */
    public static String readAsset(Context ctx, String path) {
        if (ctx == null || path == null) return "";
        try (InputStream in = ctx.getAssets().open(path);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    /** Returns the fast Gradle-less Android APK build workflow (aapt2 + javac + d8 + apksigner). */
    public static String fastAndroidBuildWorkflow(Context ctx) {
        String bundled = readAsset(ctx, "engine/android-build.yml");
        if (!bundled.isEmpty()) return bundled;
        return "name: android-build\non:\n  workflow_dispatch:\n  push:\n    branches: [ main ]\n";
    }

    /**
     * Ported from m777m44/Gpt.Nader.heroes Tools.java:
     * Normalizes generated Java source code package declaration so javac never fails
     * on missing/mismatched packages.
     */
    public static String normalizeJava(String src, String pkg) {
        if (src == null) return "";
        String s = src.replace("\r\n", "\n").trim();
        if (pkg == null || pkg.trim().isEmpty()) return s;
        String cleanPkg = pkg.trim();
        Matcher m = Pattern.compile("(?m)^\\s*package\\s+[A-Za-z0-9_.]+\\s*;").matcher(s);
        if (m.find()) {
            return m.replaceFirst("package " + cleanPkg + ";");
        }
        return "package " + cleanPkg + ";\n\n" + s;
    }

    /**
     * Ported from m777m44/Gpt.Nader.heroes Tools.java:
     * Extracts crisp javac / aapt2 / d8 error lines from a verbose CI build log.
     */
    public static String extractBuildErrors(String log) {
        if (log == null || log.trim().isEmpty()) return "";
        String[] lines = log.split("\\r?\\n");
        StringBuilder out = new StringBuilder();
        int hits = 0;
        for (int i = 0; i < lines.length && hits < 18; i++) {
            String ln = lines[i];
            if (ln.contains(": error:") || ln.contains("AAPT: error:") || ln.contains("FAILURE:")
                    || ln.contains("Compilation failed") || ln.contains("❌")) {
                out.append(ln.trim()).append('\n');
                if (i + 1 < lines.length && lines[i + 1].trim().length() > 0 && lines[i + 1].length() < 160) {
                    out.append("  ").append(lines[i + 1].trim()).append('\n');
                }
                hits++;
            }
        }
        if (out.length() == 0) {
            int start = Math.max(0, lines.length - 18);
            for (int i = start; i < lines.length; i++) out.append(lines[i]).append('\n');
        }
        return out.toString().trim();
    }

    /**
     * Installs bundled HEROES/Heroes runner engine (.heroes/runner.py + workflows) into a GitHub repo
     * and dispatches the selected autonomous CLI coding agent!
     */
    public static String bootstrapAndDispatch(Context ctx, String token, String repo,
                                              String engineId, String modelId,
                                              String task, String mode) throws Exception {
        if (token == null || token.trim().isEmpty()) throw new Exception("يرجى إدخال GitHub Token أولاً");
        if (repo == null || !repo.contains("/")) throw new Exception("صيغة المستودع يجب أن تكون owner/repo");

        List<Github.Entry> files = new ArrayList<>();
        String runner = readAsset(ctx, "engine/runner.py");
        String agentYml = readAsset(ctx, "engine/heroes-agent.yml");
        String buildYml = readAsset(ctx, "engine/android-build.yml");
        if (!runner.isEmpty()) files.add(entry(".heroes/runner.py", runner));
        if (!agentYml.isEmpty()) files.add(entry(".github/workflows/heroes-agent.yml", agentYml));
        if (!buildYml.isEmpty()) files.add(entry(".github/workflows/android-build.yml", buildYml));

        String branch = "main";
        if (!files.isEmpty()) {
            Github.CommitResult cr = Github.commitAll(token, repo, files, "",
                    "HEROES AGENTS: install cloud runner (" + engineId + ")", "");
            if (cr != null && cr.branch != null && !cr.branch.isEmpty()) branch = cr.branch;
        }

        String sessId = "h" + (System.currentTimeMillis() % 1_000_000L);
        JSONObject inputs = new JSONObject();
        inputs.put("sess", sessId);
        inputs.put("engine", engineId);
        inputs.put("model", (modelId == null || modelId.trim().isEmpty())
                ? "nvidia/nemotron-3-ultra-550b-a55b:free" : modelId.trim());
        inputs.put("task", task);
        inputs.put("mode", "plan".equals(mode) ? "plan" : "build");

        JSONObject payload = new JSONObject();
        payload.put("ref", branch);
        payload.put("inputs", inputs);

        String url = "https://api.github.com/repos/" + repo + "/actions/workflows/heroes-agent.yml/dispatches";
        HttpURLConnection c = NetRoute.open(new URL(url));
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setDoOutput(true);
        c.setRequestProperty("Authorization", "Bearer " + token.trim());
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("User-Agent", "HEROESGPT/15.0");
        try (OutputStream os = c.getOutputStream()) {
            os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = c.getResponseCode();
        c.disconnect();
        if (code < 200 || code >= 300) {
            throw new Exception("GitHub workflow_dispatch HTTP " + code
                    + " (تأكد أن التوكن يملك صلاحيتي repo + workflow)");
        }
        return sessId;
    }

    /** Fetches the latest failed job log snippet from GitHub Actions for auto-repair. */
    public static String fetchLatestFailedLog(String token, String repo, long runId) {
        try {
            String jobsUrl = "https://api.github.com/repos/" + repo + "/actions/runs/" + runId + "/jobs";
            String jobsJson = ghGet(token, jobsUrl);
            JSONArray jobs = new JSONObject(jobsJson).optJSONArray("jobs");
            if (jobs == null) return "";
            long failedJobId = -1;
            for (int i = 0; i < jobs.length(); i++) {
                JSONObject j = jobs.optJSONObject(i);
                if (j != null && "failure".equals(j.optString("conclusion"))) {
                    failedJobId = j.optLong("id", -1);
                    break;
                }
            }
            if (failedJobId < 0) return "";
            String logUrl = "https://api.github.com/repos/" + repo + "/actions/jobs/" + failedJobId + "/logs";
            String raw = ghGet(token, logUrl);
            return extractBuildErrors(raw);
        } catch (Exception e) {
            return "";
        }
    }

    private static String ghGet(String token, String url) throws Exception {
        String cur = url;
        for (int hop = 0; hop < 5; hop++) {
            HttpURLConnection c = NetRoute.open(new URL(cur));
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            if (cur.contains("api.github.com") && token != null && !token.isEmpty()) {
                c.setRequestProperty("Authorization", "Bearer " + token.trim());
            }
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "HEROESGPT/15.0");
            int code = c.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null || loc.isEmpty()) break;
                cur = loc;
                continue;
            }
            try (InputStream is = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                if (is != null) {
                    byte[] buf = new byte[8192];
                    int n, total = 0;
                    while ((n = is.read(buf)) > 0 && total < 256 * 1024) {
                        bos.write(buf, 0, n);
                        total += n;
                    }
                }
                c.disconnect();
                return bos.toString("UTF-8");
            }
        }
        return "";
    }

    private static Github.Entry entry(String path, String content) {
        Github.Entry e = new Github.Entry();
        e.path = path;
        e.content = content;
        return e;
    }

    /** Clean interactive sheet to launch any of the 11 Heroes Cloud CLI agents + 3 MH-Agent runtimes. */
    public static void showCloudAgentsSheet(Activity activity, String prefillTask, String preselectEngine) {
        if (activity == null || activity.isFinishing()) return;
        Dialog dlg = new Dialog(activity);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Handler ui = new Handler(Looper.getMainLooper());

        int bg = BuddyTheme.surfaceSolid(activity);
        int s2 = BuddyTheme.surface2(activity);
        int border = BuddyTheme.border(activity);
        int txt = BuddyTheme.text(activity);
        int dim = BuddyTheme.textDim(activity);
        int acc = BuddyTheme.accent(activity);
        int acc2 = BuddyTheme.accent2(activity);
        int ok = BuddyTheme.ok(activity);
        int danger = BuddyTheme.danger(activity);
        int st = BuddyTheme.dp(activity, 1);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
        root.setBackground(ThemeWrapper.panelPx(activity, dp(activity, 20), false));

        // Header
        LinearLayout hdr = new LinearLayout(activity);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        LinearLayout tCol = new LinearLayout(activity);
        tCol.setOrientation(LinearLayout.VERTICAL);
        tCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView title = new TextView(activity);
        title.setText("☁️ HEROES Cloud Agents · 14 وكيلًا");
        title.setTextColor(txt);
        title.setTextSize(15f);
        title.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
        tCol.addView(title);
        TextView sub = new TextView(activity);
        sub.setText("مدمج من Gpt.Nader.heroes + MH-Agent · يعمل على GitHub Actions بلا مفتاح");
        sub.setTextColor(dim);
        sub.setTextSize(10.5f);
        sub.setTypeface(BuddyTheme.sans(activity));
        tCol.addView(sub);
        hdr.addView(tCol);

        TextView closeX = new TextView(activity);
        closeX.setText("✕");
        closeX.setTextColor(dim);
        closeX.setTextSize(14f);
        closeX.setGravity(Gravity.CENTER);
        closeX.setBackground(BuddyTheme.round(s2, border, dp(activity, 99), st));
        closeX.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 32), dp(activity, 32)));
        closeX.setOnClickListener(v -> dlg.dismiss());
        hdr.addView(closeX);
        root.addView(hdr);

        ScrollView sv = new ScrollView(activity);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        svLp.topMargin = dp(activity, 10);
        sv.setLayoutParams(svLp);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final String[] selectedId = {preselectEngine != null && !preselectEngine.isEmpty() ? preselectEngine : "opencode"};
        final List<View> cardViews = new ArrayList<>();
        final List<AgentEngine> cloudOnly = new ArrayList<>();
        for (AgentEngine ae : ALL_ENGINES) {
            if ("cloud-cli".equals(ae.runtime)) cloudOnly.add(ae);
        }

        // Inputs
        EditText repoEd = makeInput(activity, "المستودع (مثال: m777m44/my-app)",
                Stores.setting(activity, "last_gh_repo"), s2, border, txt, dim, st);
        EditText tokenEd = makeInput(activity, "GitHub Token (اختياري إذا كان محفوظًا)",
                ProjectPackager.savedGitHubToken(activity), s2, border, txt, dim, st);
        tokenEd.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText taskEd = makeInput(activity, "اكتب المهمة للوكيل السحابي (مثال: ابنِ لعبة سباق سيارات APK…)",
                prefillTask == null ? "" : prefillTask, s2, border, txt, dim, st);
        taskEd.setMinLines(2);
        taskEd.setMaxLines(4);
        body.addView(repoEd);
        body.addView(spacer(activity, 6));
        body.addView(tokenEd);
        body.addView(spacer(activity, 6));
        body.addView(taskEd);
        body.addView(spacer(activity, 10));

        TextView pickLbl = new TextView(activity);
        pickLbl.setText("اختر الوكيل المستقل (11 محرك CLI سحابي):");
        pickLbl.setTextColor(acc);
        pickLbl.setTextSize(11.5f);
        pickLbl.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
        body.addView(pickLbl);
        body.addView(spacer(activity, 6));

        for (final AgentEngine ae : cloudOnly) {
            LinearLayout card = new LinearLayout(activity);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(activity, 5);
            card.setLayoutParams(clp);
            boolean sel = ae.id.equals(selectedId[0]);
            card.setBackground(BuddyTheme.round(
                    sel ? BuddyTheme.withAlpha(ae.color, 36) : s2,
                    sel ? ae.color : border, dp(activity, 12), st));

            TextView ico = new TextView(activity);
            ico.setText(ae.icon);
            ico.setTextSize(16f);
            ico.setPadding(0, 0, dp(activity, 8), 0);
            card.addView(ico);

            LinearLayout info = new LinearLayout(activity);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView nTv = new TextView(activity);
            nTv.setText(ae.name + "  ·  " + ae.license);
            nTv.setTextColor(txt);
            nTv.setTextSize(12f);
            nTv.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
            info.addView(nTv);
            TextView rTv = new TextView(activity);
            rTv.setText(ae.role);
            rTv.setTextColor(dim);
            rTv.setTextSize(10f);
            rTv.setTypeface(BuddyTheme.sans(activity));
            info.addView(rTv);
            card.addView(info);

            card.setTag(ae);
            card.setOnClickListener(v -> {
                selectedId[0] = ae.id;
                for (View cv : cardViews) {
                    AgentEngine x = (AgentEngine) cv.getTag();
                    boolean isS = x.id.equals(selectedId[0]);
                    cv.setBackground(BuddyTheme.round(
                            isS ? BuddyTheme.withAlpha(x.color, 36) : s2,
                            isS ? x.color : border, dp(activity, 12), st));
                }
            });
            cardViews.add(card);
            body.addView(card);
        }

        // MH-Agent local/remote section
        TextView mhLbl = new TextView(activity);
        mhLbl.setText("بيئات MH-Agent المحلية والبعيدة (Claude Code · Antigravity · ADB/LAN):");
        mhLbl.setTextColor(acc2);
        mhLbl.setTextSize(11f);
        mhLbl.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
        mhLbl.setPadding(0, dp(activity, 8), 0, dp(activity, 4));
        body.addView(mhLbl);
        for (AgentEngine ae : ALL_ENGINES) {
            if (!"mh-runtime".equals(ae.runtime)) continue;
            TextView line = new TextView(activity);
            line.setText(ae.icon + " " + ae.name + " — " + ae.role);
            line.setTextColor(dim);
            line.setTextSize(10.5f);
            line.setTypeface(BuddyTheme.sans(activity));
            line.setPadding(dp(activity, 10), dp(activity, 7), dp(activity, 10), dp(activity, 7));
            line.setBackground(BuddyTheme.round(s2, border, dp(activity, 10), st));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(activity, 4);
            line.setLayoutParams(lp);
            line.setOnClickListener(v -> {
                Stores.setSetting(activity, "mh_runtime_pref", ae.id);
                Toast.makeText(activity, "تم ربط تفضيل " + ae.name + " داخل HEROES AGENTS ✓",
                        Toast.LENGTH_SHORT).show();
            });
            body.addView(line);
        }

        TextView statusTv = new TextView(activity);
        statusTv.setTextColor(dim);
        statusTv.setTextSize(11f);
        statusTv.setTypeface(BuddyTheme.mono(activity));
        statusTv.setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), dp(activity, 8));
        statusTv.setVisibility(View.GONE);
        body.addView(statusTv);

        sv.addView(body);
        root.addView(sv);

        TextView runBtn = new TextView(activity);
        runBtn.setText("🚀 تثبيت المحرك وتشغيل الوكيل على GitHub Actions");
        runBtn.setTextColor(Color.WHITE);
        runBtn.setTextSize(12.5f);
        runBtn.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
        runBtn.setGravity(Gravity.CENTER);
        runBtn.setPadding(dp(activity, 12), dp(activity, 11), dp(activity, 12), dp(activity, 11));
        runBtn.setBackground(BuddyTheme.gradientRound(acc, acc2, 0, dp(activity, 99), 0));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(activity, 8);
        runBtn.setLayoutParams(rlp);
        runBtn.setOnClickListener(v -> {
            String repo = repoEd.getText().toString().trim();
            String tok = tokenEd.getText().toString().trim();
            String tsk = taskEd.getText().toString().trim();
            if (repo.isEmpty() || !repo.contains("/")) {
                Toast.makeText(activity, "أدخل اسم المستودع مثل m777m44/my-app", Toast.LENGTH_SHORT).show();
                return;
            }
            if (tok.isEmpty()) {
                Toast.makeText(activity, "أدخل GitHub Token (صلاحية repo + workflow)", Toast.LENGTH_SHORT).show();
                return;
            }
            if (tsk.isEmpty()) {
                Toast.makeText(activity, "اكتب المهمة أولاً", Toast.LENGTH_SHORT).show();
                return;
            }
            Stores.setSetting(activity, "gh_token", tok);
            Stores.setSetting(activity, "last_gh_repo", repo);
            runBtn.setEnabled(false);
            runBtn.setAlpha(0.65f);
            statusTv.setVisibility(View.VISIBLE);
            statusTv.setTextColor(acc);
            statusTv.setText("⏳ جارٍ رفع runner.py وملفات workflow وإطلاق " + selectedId[0] + "…");

            String chosenModel = "nvidia/nemotron-3-ultra-550b-a55b:free";
            for (AgentEngine ae : ALL_ENGINES) {
                if (ae.id.equals(selectedId[0])) { chosenModel = ae.defaultModel; break; }
            }
            final String fModel = chosenModel;
            final String fEng = selectedId[0];
            new Thread(() -> {
                try {
                    String sess = bootstrapAndDispatch(activity, tok, repo, fEng, fModel, tsk, "build");
                    String actionsUrl = "https://github.com/" + repo + "/actions";
                    ui.post(() -> {
                        runBtn.setEnabled(true);
                        runBtn.setAlpha(1f);
                        statusTv.setTextColor(ok);
                        statusTv.setText("✅ انطلق الوكيل " + fEng + " (جلسة " + sess + ")!\n"
                                + "تابع التنفيذ: " + actionsUrl + "\n(اضغط هنا لفتح Actions)");
                        statusTv.setOnClickListener(tv -> {
                            try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(actionsUrl))); }
                            catch (Exception ignored) {}
                        });
                    });
                } catch (Exception e) {
                    ui.post(() -> {
                        runBtn.setEnabled(true);
                        runBtn.setAlpha(1f);
                        String rawErr = e.getMessage() == null ? "" : e.getMessage();
                        if (Github.NO_CHANGES.equals(rawErr) || rawErr.contains("NO_CHANGES")) {
                            statusTv.setTextColor(acc);
                            statusTv.setText("ℹ️ " + AppLocale.t(activity,
                                    "No file changes were needed — runner files are already up to date on GitHub.",
                                    "لا توجد تغييرات جديدة — ملفات المحرك محدّثة مسبقًا في مستودع \u2066GitHub\u2069."));
                        } else {
                            statusTv.setTextColor(danger);
                            statusTv.setText("❌ " + rawErr);
                        }
                    });
                }
            }).start();
        });
        root.addView(runBtn);

        TextView cp = new TextView(activity);
        cp.setText("\u2066© 2026 HEROESGPT\u2069 · HEROES AGENTS");
        cp.setTextColor(BuddyTheme.textFaint(activity));
        cp.setTextSize(9.5f);
        cp.setGravity(Gravity.CENTER);
        cp.setPadding(0, dp(activity, 6), 0, 0);
        root.addView(cp);

        dlg.setContentView(root);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, activity, 0.5f, 22);
            int h = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.86f);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, h);
            w.setGravity(Gravity.BOTTOM);
        }
        dlg.show();
    }

    private static EditText makeInput(Context c, String hint, String val,
                                      int fill, int strokeCol, int txt, int dim, int st) {
        EditText ed = new EditText(c);
        ed.setHint(hint);
        ed.setText(val == null ? "" : val);
        ed.setTextColor(txt);
        ed.setHintTextColor(dim);
        ed.setTextSize(12f);
        ed.setTypeface(BuddyTheme.sans(c));
        ed.setPadding(dp(c, 10), dp(c, 8), dp(c, 10), dp(c, 8));
        ed.setBackground(BuddyTheme.round(fill, strokeCol, dp(c, 10), st));
        return ed;
    }

    private static View spacer(Context c, int hDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, hDp)));
        return v;
    }

    private static int dp(Context c, float d) {
        return BuddyTheme.dp(c, d);
    }

    public static String summaryLine() {
        return ALL_ENGINES.size() + " وكيلًا (11 Cloud CLI + 3 MH-Agent)";
    }

    @SuppressWarnings("unused")
    private static String safeLower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
