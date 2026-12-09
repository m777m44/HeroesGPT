package com.heroes.gpt;

import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * HEROESGPT v18.0.0 — Deeply Merged Studio Core Engine & Smart Context Memory.
 * <p>
 * Absorbs ALL flagship capabilities of HEROESGPT Studio natively inside HEROES AGENTS
 * so they execute automatically with zero separate Studio UI:
 * <ol>
 *   <li><b>Time Machine:</b> Automatic versioned project snapshots & instant rollback.</li>
 *   <li><b>Secret Sweep:</b> Zero-leak regex audit + auto-redaction of API keys/tokens before GitHub push.</li>
 *   <li><b>Project X-ray:</b> Deep structural architecture & symbol/DOM/offline analyzer.</li>
 *   <li><b>Encrypted Backup:</b> AES-256-GCM authenticated vault backups of perfected builds.</li>
 *   <li><b>Smart Context Memory:</b> Lightweight persistent memory of user preferences, stacks & decisions.</li>
 * </ol>
 */
public final class StudioCoreEngine {

    private static final int MAX_SNAPSHOTS_PER_CHAT = 12;
    private static final int MAX_MEMORY_FACTS = 24;

    private static final String[][] SECRET_RULES = {
            {"GitHub PAT", "ghp_[A-Za-z0-9]{24,}"},
            {"GitHub Fine-Grained Token", "github_pat_[A-Za-z0-9_]{30,}"},
            {"GitHub OAuth Token", "gho_[A-Za-z0-9]{24,}"},
            {"AWS Access Key", "AKIA[0-9A-Z]{16}"},
            {"OpenAI / Provider Secret", "sk-[A-Za-z0-9\\-_]{24,}"},
            {"Google API Key", "AIza[0-9A-Za-z\\-_]{35}"},
            {"Slack Token", "xox[baprs]-[0-9A-Za-z\\-]{16,}"},
            {"Stripe Live Key", "sk_live_[0-9a-zA-Z]{20,}"},
            {"Private Key Block", "-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----"},
            {"Hardcoded Bearer Token", "(?i)bearer\\s+[A-Za-z0-9\\-_\\.]{36,}"}
    };

    public static final class SecretFinding {
        public final String fileName;
        public final String kind;
        public final int count;

        SecretFinding(String fileName, String kind, int count) {
            this.fileName = fileName;
            this.kind = kind;
            this.count = count;
        }
    }

    public static final class SweepResult {
        public final List<SecretFinding> findings = new ArrayList<>();
        public int totalRedacted = 0;

        public boolean clean() { return findings.isEmpty(); }

        public String summary(Context c) {
            if (clean()) {
                return AppLocale.t(c,
                        "Secret Sweep: 0 leaked secrets ✓",
                        "فحص الأسرار: 0 مفاتيح مسرّبة ✓");
            }
            return AppLocale.t(c,
                    "Secret Sweep: redacted " + totalRedacted + " secret(s) across " + findings.size() + " rule(s) ✓",
                    "فحص الأسرار: تم إخفاء " + totalRedacted + " مفتاح/سر تلقائيًا ✓");
        }
    }

    public static final class XrayReport {
        public int fileCount;
        public int totalLines;
        public int totalBytes;
        public int functionCount;
        public int eventBindings;
        public int externalUrls;
        public boolean offlineReady;
        public final Map<String, Integer> langLines = new LinkedHashMap<>();

        public String compactLine(Context c) {
            StringBuilder langs = new StringBuilder();
            for (Map.Entry<String, Integer> e : langLines.entrySet()) {
                if (langs.length() > 0) langs.append(", ");
                langs.append(e.getKey()).append(':').append(e.getValue());
            }
            return AppLocale.t(c,
                    "X-ray: " + fileCount + " file(s) · " + totalLines + " lines · "
                            + functionCount + " fn · " + eventBindings + " events · "
                            + (offlineReady ? "100% offline" : (externalUrls + " ext URL(s)")),
                    "تحليل X-ray: " + fileCount + " ملف · " + totalLines + " سطر · "
                            + functionCount + " دالة · " + eventBindings + " حدث · "
                            + (offlineReady ? "جاهز بدون إنترنت 100%" : (externalUrls + " رابط خارجي")));
        }

        public String fullMarkdown(Context c) {
            StringBuilder sb = new StringBuilder();
            sb.append(AppLocale.t(c, "### 🔬 Project X-ray Report\n", "### 🔬 تقرير تحليل المشروع (Project X-ray)\n"));
            sb.append("- ").append(compactLine(c)).append('\n');
            sb.append(AppLocale.t(c, "- **Total Size:** ", "- **الحجم الكلي:** "))
                    .append(String.format(Locale.US, "%.1f KB\n", totalBytes / 1024.0));
            if (!langLines.isEmpty()) {
                sb.append(AppLocale.t(c, "- **Languages:** ", "- **اللغات:** "));
                boolean first = true;
                for (Map.Entry<String, Integer> e : langLines.entrySet()) {
                    if (!first) sb.append(" · ");
                    sb.append('`').append(e.getKey()).append("` (").append(e.getValue()).append(')');
                    first = false;
                }
                sb.append('\n');
            }
            return sb.toString();
        }
    }

    public static final class SnapshotMeta {
        public String id;
        public String label;
        public long timestamp;
        public int score;
        public int fileCount;
        public int totalLines;
    }

    private StudioCoreEngine() {}

    // ===== 1) SECRET SWEEP (Zero-leak scanner & optional auto-redactor) =====

    public static SweepResult sweepSecrets(List<CodeArtifacts.Artifact> files, boolean redactInPlace) {
        SweepResult res = new SweepResult();
        if (files == null || files.isEmpty()) return res;
        for (CodeArtifacts.Artifact a : files) {
            if (a == null || a.content == null || a.content.isEmpty()) continue;
            String text = a.content;
            boolean modified = false;
            for (String[] rule : SECRET_RULES) {
                Pattern p = Pattern.compile(rule[1]);
                Matcher m = p.matcher(text);
                int hits = 0;
                while (m.find()) hits++;
                if (hits > 0) {
                    res.findings.add(new SecretFinding(a.fileName, rule[0], hits));
                    if (redactInPlace) {
                        text = m.replaceAll("REDACTED_" + rule[0].toUpperCase(Locale.US).replaceAll("[^A-Z0-9]", "_"));
                        res.totalRedacted += hits;
                        modified = true;
                    }
                }
            }
            if (modified) {
                a.content = text;
                a.sizeBytes = text.getBytes(StandardCharsets.UTF_8).length;
            }
        }
        return res;
    }

    // ===== 2) PROJECT X-RAY (Deep Architecture Inspector) =====

    public static XrayReport analyzeXray(List<CodeArtifacts.Artifact> files) {
        XrayReport r = new XrayReport();
        if (files == null) {
            r.offlineReady = true;
            return r;
        }
        Pattern fnPat = Pattern.compile("\\b(?:function\\s+[A-Za-z_$]|def\\s+[A-Za-z_]|(?:public|private|protected)\\s+[\\w<>\\[\\]]+\\s+[a-zA-Z_]\\w*\\s*\\()|=>\\s*\\{");
        Pattern evPat = Pattern.compile("\\b(?:addEventListener|onclick|onchange|oninput|setOnClickListener|pointerdown|touchstart)\\b", Pattern.CASE_INSENSITIVE);
        Pattern cdnPat = Pattern.compile("https?://(?:cdn\\.|unpkg\\.com|cdnjs\\.|cdn\\.jsdelivr\\.net|fonts\\.googleapis\\.com)", Pattern.CASE_INSENSITIVE);

        for (CodeArtifacts.Artifact a : files) {
            if (a == null || a.content == null) continue;
            r.fileCount++;
            int lines = CodeArtifacts.countLines(a.content);
            r.totalLines += lines;
            r.totalBytes += a.content.getBytes(StandardCharsets.UTF_8).length;
            String lang = (a.language == null || a.language.isEmpty()) ? "CODE" : a.language;
            Integer prev = r.langLines.get(lang);
            r.langLines.put(lang, (prev == null ? 0 : prev) + lines);

            Matcher fm = fnPat.matcher(a.content);
            while (fm.find()) r.functionCount++;
            Matcher em = evPat.matcher(a.content);
            while (em.find()) r.eventBindings++;
            Matcher cm = cdnPat.matcher(a.content);
            while (cm.find()) r.externalUrls++;
        }
        r.offlineReady = (r.externalUrls == 0);
        return r;
    }

    // ===== 3) TIME MACHINE (Versioned Auto-Snapshots & Instant Rollback) =====

    public static String saveSnapshot(Context ctx, String chatId, String label,
                                      int score, List<CodeArtifacts.Artifact> files) {
        if (ctx == null || files == null || files.isEmpty()) return "";
        try {
            File dir = snapshotDir(ctx, chatId);
            if (!dir.exists()) dir.mkdirs();
            long now = System.currentTimeMillis();
            String id = "snap_" + now;
            JSONObject root = new JSONObject();
            root.put("id", id);
            root.put("label", label == null ? "Auto Snapshot" : label);
            root.put("ts", now);
            root.put("score", score);
            JSONArray arr = new JSONArray();
            int totalLines = 0;
            for (CodeArtifacts.Artifact a : files) {
                if (a == null || a.content == null) continue;
                JSONObject o = new JSONObject();
                o.put("fileName", a.fileName);
                o.put("langKey", a.langKey == null ? a.ext : a.langKey);
                o.put("content", a.content);
                totalLines += CodeArtifacts.countLines(a.content);
                arr.put(o);
            }
            root.put("totalLines", totalLines);
            root.put("files", arr);
            writeBytes(new File(dir, id + ".json"), root.toString().getBytes(StandardCharsets.UTF_8));
            pruneOldFiles(dir, MAX_SNAPSHOTS_PER_CHAT);
            return id;
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static List<SnapshotMeta> listSnapshots(Context ctx, String chatId) {
        List<SnapshotMeta> out = new ArrayList<>();
        if (ctx == null) return out;
        try {
            File dir = snapshotDir(ctx, chatId);
            File[] fs = dir.listFiles((d, name) -> name.endsWith(".json"));
            if (fs == null || fs.length == 0) return out;
            Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (File f : fs) {
                try {
                    JSONObject o = new JSONObject(new String(readBytes(f), StandardCharsets.UTF_8));
                    SnapshotMeta m = new SnapshotMeta();
                    m.id = o.optString("id", f.getName());
                    m.label = o.optString("label", "Snapshot");
                    m.timestamp = o.optLong("ts", f.lastModified());
                    m.score = o.optInt("score", 0);
                    JSONArray arr = o.optJSONArray("files");
                    m.fileCount = arr == null ? 0 : arr.length();
                    m.totalLines = o.optInt("totalLines", 0);
                    out.add(m);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static String restorePreviousSnapshotMarkdown(Context ctx, String chatId) {
        try {
            File dir = snapshotDir(ctx, chatId);
            File[] fs = dir.listFiles((d, name) -> name.endsWith(".json"));
            if (fs == null || fs.length == 0) return null;
            Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            File target = fs.length >= 2 ? fs[1] : fs[0];
            JSONObject o = new JSONObject(new String(readBytes(target), StandardCharsets.UTF_8));
            JSONArray arr = o.optJSONArray("files");
            if (arr == null || arr.length() == 0) return null;
            String tsStr = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(o.optLong("ts")));
            StringBuilder md = new StringBuilder();
            md.append(AppLocale.t(ctx,
                    "⏪ **Time Machine:** Restored snapshot `" + o.optString("label") + "` (" + tsStr + " · " + o.optInt("score") + "/100).\n\n",
                    "⏪ **آلة الزمن (Time Machine):** تم استرجاع النسخة `" + o.optString("label") + "` (" + tsStr + " · " + o.optInt("score") + "/100).\n\n"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject f = arr.getJSONObject(i);
                String lang = f.optString("langKey", "html");
                String name = f.optString("fileName", "index.html");
                String content = f.optString("content", "");
                md.append("```").append(lang).append(' ').append(name).append('\n')
                        .append(content.trim()).append("\n```\n\n");
            }
            return md.toString().trim();
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ===== 4) ENCRYPTED BACKUP (AES-256-GCM Authenticated Local Vault) =====

    public static String createEncryptedBackup(Context ctx, String projectSlug,
                                               int score, List<CodeArtifacts.Artifact> files) {
        if (ctx == null || files == null || files.isEmpty()) return "";
        try {
            File dir = new File(ctx.getFilesDir(), "heroes_vault");
            if (!dir.exists()) dir.mkdirs();

            JSONObject payload = new JSONObject();
            payload.put("slug", projectSlug == null ? "heroes-project" : projectSlug);
            payload.put("score", score);
            payload.put("createdAt", System.currentTimeMillis());
            JSONArray arr = new JSONArray();
            for (CodeArtifacts.Artifact a : files) {
                if (a == null || a.content == null) continue;
                arr.put(new JSONObject()
                        .put("fileName", a.fileName)
                        .put("language", a.language)
                        .put("content", a.content));
            }
            payload.put("files", arr);
            byte[] plain = payload.toString().getBytes(StandardCharsets.UTF_8);

            // Derive/retrieve persistent device-local 256-bit vault key
            byte[] keyBytes = getOrCreateVaultKey(ctx);
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyBytes, "AES"), new GCMParameterSpec(128, iv));
            byte[] enc = cipher.doFinal(plain);

            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String sha = bytesToHex(md.digest(plain)).substring(0, 12);

            JSONObject envelope = new JSONObject();
            envelope.put("alg", "AES-256-GCM");
            envelope.put("iv", Base64.encodeToString(iv, Base64.NO_WRAP));
            envelope.put("data", Base64.encodeToString(enc, Base64.NO_WRAP));
            envelope.put("sha12", sha);
            envelope.put("score", score);

            String safeSlug = (projectSlug == null ? "app" : projectSlug).replaceAll("[^a-zA-Z0-9\\-_]", "-");
            String fname = safeSlug + "-" + sha + ".hvault";
            writeBytes(new File(dir, fname), envelope.toString().getBytes(StandardCharsets.UTF_8));
            pruneOldFiles(dir, 20);
            return fname;
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static int backupCount(Context ctx) {
        if (ctx == null) return 0;
        File dir = new File(ctx.getFilesDir(), "heroes_vault");
        File[] fs = dir.listFiles((d, n) -> n.endsWith(".hvault"));
        return fs == null ? 0 : fs.length;
    }

    // ===== 5) SMART CONTEXT MEMORY (Cross-turn adaptive preference & project memory) =====

    public static void rememberFromPrompt(Context ctx, String userPrompt) {
        if (ctx == null || userPrompt == null) return;
        String t = userPrompt.trim();
        if (t.length() < 12 || t.length() > 600) return;
        String lo = t.toLowerCase(Locale.ROOT);
        String fact = null;

        if (containsAny(lo, "احب ", "أحب ", "افضل ", "أفضل ", "استخدم دائما", "دائماً استخدم",
                "i prefer ", "always use ", "my style ", "remember that ", "تذكر أن ", "تذكر ان ")) {
            fact = t.length() > 140 ? t.substring(0, 140) + "…" : t;
        } else if (HeroesAgentsEngine.isBuildOrAppPrompt(t)) {
            String slug = ProjectPackager.englishRepoSlug(null, t, null);
            boolean ar = t.matches(".*[\\u0600-\\u06FF].*");
            fact = "Built project '" + slug + "' (" + (ar ? "Arabic RTL" : "English LTR") + ")";
        }
        if (fact == null) return;

        try {
            File f = new File(ctx.getFilesDir(), "heroes_smart_memory.json");
            JSONArray arr = f.exists()
                    ? new JSONArray(new String(readBytes(f), StandardCharsets.UTF_8))
                    : new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                if (fact.equalsIgnoreCase(arr.optString(i))) return;
            }
            arr.put(fact);
            while (arr.length() > MAX_MEMORY_FACTS) {
                arr.remove(0);
            }
            writeBytes(f, arr.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignored) {}
    }

    public static String memoryContextHint(Context ctx) {
        if (ctx == null) return "";
        try {
            File f = new File(ctx.getFilesDir(), "heroes_smart_memory.json");
            if (!f.exists()) return "";
            JSONArray arr = new JSONArray(new String(readBytes(f), StandardCharsets.UTF_8));
            if (arr.length() == 0) return "";
            StringBuilder sb = new StringBuilder();
            int start = Math.max(0, arr.length() - 6);
            for (int i = start; i < arr.length(); i++) {
                String s = arr.optString(i, "").trim();
                if (!s.isEmpty()) {
                    if (sb.length() > 0) sb.append(" | ");
                    sb.append(s);
                }
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    // ===== Direct Natural-Language Studio Tool Handler (replaces separate Studio buttons!) =====

    /**
     * Checks if the user explicitly asked for a Studio diagnostic tool (Secret Sweep, Project X-ray,
     * Time Machine rollback/history, or Encrypted Backup) and executes it natively right inside chat.
     * Returns null when the prompt is a normal chat or build request.
     */
    public static String tryHandleDirectStudioCommand(Context ctx, String chatId, String prompt,
                                                      List<CodeArtifacts.Artifact> currentFiles) {
        if (ctx == null || prompt == null) return null;
        String lo = prompt.trim().toLowerCase(Locale.ROOT);
        if (lo.length() > 140) return null;

        boolean hasFiles = currentFiles != null && !currentFiles.isEmpty();

        if (containsAny(lo, "secret sweep", "فحص الاسرار", "فحص الأسرار", "فحص المفاتيح", "scan secrets")) {
            if (!hasFiles) {
                return AppLocale.t(ctx,
                        "🛡 **Secret Sweep:** No code files in this chat yet. Build or open a file and I will sweep it automatically.",
                        "🛡 **فحص الأسرار (Secret Sweep):** لا توجد ملفات كود في هذه المحادثة بعد. ابنِ أو افتح أي ملف وسأفحصه تلقائيًا.");
            }
            SweepResult sr = sweepSecrets(currentFiles, false);
            StringBuilder sb = new StringBuilder("🛡 **").append(sr.summary(ctx)).append("**\n");
            for (SecretFinding f : sr.findings) {
                sb.append("- `").append(f.fileName).append("` — ").append(f.kind).append(" (×").append(f.count).append(")\n");
            }
            return sb.toString().trim();
        }

        if (containsAny(lo, "project x-ray", "x-ray", "xray", "اشعة المشروع", "أشعة المشروع", "تحليل بنية المشروع")) {
            if (!hasFiles) {
                return AppLocale.t(ctx,
                        "🔬 **Project X-ray:** No code artifacts in this chat yet.",
                        "🔬 **تحليل المشروع (Project X-ray):** لا توجد ملفات كود في هذه المحادثة بعد.");
            }
            return analyzeXray(currentFiles).fullMarkdown(ctx).trim();
        }

        if (containsAny(lo, "encrypted backup", "نسخة احتياطية مشفرة", "نسخ احتياطي مشفر", "vault backup")) {
            if (!hasFiles) {
                return AppLocale.t(ctx,
                        "🔒 **Encrypted Backup:** Build or attach a project first to encrypt it with AES-256-GCM.",
                        "🔒 **النسخ الاحتياطي المشفّر:** ابنِ أو أرفق مشروعًا أولاً لتشفيره بـ AES-256-GCM.");
            }
            String slug = ProjectPackager.englishRepoSlug(null, prompt, currentFiles);
            String fname = createEncryptedBackup(ctx, slug, 100, currentFiles);
            if (fname.isEmpty()) {
                return AppLocale.t(ctx, "⚠️ Failed to create encrypted backup.", "⚠️ تعذّر إنشاء النسخة المشفّرة.");
            }
            return AppLocale.t(ctx,
                    "🔒 **Encrypted Backup Complete (AES-256-GCM)**\n- File: `" + fname + "`\n- Stored securely in local vault (`" + backupCount(ctx) + "` total backups).",
                    "🔒 **تم إنشاء نسخة احتياطية مشفّرة (AES-256-GCM)**\n- الملف: `" + fname + "`\n- محفوظ بأمان في الخزنة المحلية (`" + backupCount(ctx) + "` نسخة).");
        }

        if (containsAny(lo, "time machine", "آلة الزمن", "الة الزمن", "استرجاع النسخة السابقة", "rollback snapshot")) {
            if (containsAny(lo, "restore", "rollback", "undo", "استرجاع", "تراجع")) {
                String restored = restorePreviousSnapshotMarkdown(ctx, chatId);
                return restored != null ? restored : AppLocale.t(ctx,
                        "⏪ **Time Machine:** No saved snapshots for this chat yet.",
                        "⏪ **آلة الزمن:** لا توجد نسخ محفوظة لهذه المحادثة بعد.");
            }
            List<SnapshotMeta> list = listSnapshots(ctx, chatId);
            if (list.isEmpty()) {
                return AppLocale.t(ctx,
                        "⏪ **Time Machine:** Snapshots are saved automatically on every build. None yet in this chat.",
                        "⏪ **آلة الزمن (Time Machine):** تُحفظ النسخ تلقائيًا عند كل بناء. لا توجد نسخ في هذه المحادثة بعد.");
            }
            SimpleDateFormat df = new SimpleDateFormat("HH:mm:ss", Locale.US);
            StringBuilder sb = new StringBuilder(AppLocale.t(ctx,
                    "### ⏪ Time Machine Snapshots (" + list.size() + ")\n",
                    "### ⏪ نسخ آلة الزمن المحفوظة (" + list.size() + ")\n"));
            for (int i = 0; i < Math.min(6, list.size()); i++) {
                SnapshotMeta m = list.get(i);
                sb.append("- `").append(df.format(new Date(m.timestamp))).append("` · **")
                        .append(m.label).append("** · ").append(m.score).append("/100 · ")
                        .append(m.fileCount).append(" files / ").append(m.totalLines).append(" lines\n");
            }
            sb.append(AppLocale.t(ctx,
                    "\nType `time machine restore` to roll back to the previous snapshot.",
                    "\nاكتب `استرجاع النسخة السابقة` للتراجع إلى النسخة السابقة فورًا."));
            return sb.toString().trim();
        }

        return null;
    }

    // ===== Helpers =====

    private static File snapshotDir(Context ctx, String chatId) {
        String safe = (chatId == null || chatId.trim().isEmpty())
                ? "default" : chatId.replaceAll("[^A-Za-z0-9_\\-]", "_");
        return new File(new File(ctx.getFilesDir(), "heroes_timemachine"), safe);
    }

    private static byte[] getOrCreateVaultKey(Context ctx) {
        String b64 = Stores.setting(ctx, "heroes_vault_aes256");
        if (b64 != null && !b64.isEmpty()) {
            try {
                byte[] k = Base64.decode(b64, Base64.NO_WRAP);
                if (k.length == 32) return k;
            } catch (Throwable ignored) {}
        }
        byte[] k = new byte[32];
        new SecureRandom().nextBytes(k);
        Stores.setSetting(ctx, "heroes_vault_aes256", Base64.encodeToString(k, Base64.NO_WRAP));
        return k;
    }

    private static void pruneOldFiles(File dir, int maxKeep) {
        File[] fs = dir.listFiles();
        if (fs == null || fs.length <= maxKeep) return;
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (int i = maxKeep; i < fs.length; i++) {
            try { fs[i].delete(); } catch (Throwable ignored) {}
        }
    }

    private static void writeBytes(File f, byte[] data) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(data);
        }
    }

    private static byte[] readBytes(File f) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) > 0) baos.write(buf, 0, n);
        }
        return baos.toByteArray();
    }

    private static String bytesToHex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte v : b) sb.append(String.format(Locale.US, "%02x", v & 0xFF));
        return sb.toString();
    }

    private static boolean containsAny(String s, String... needles) {
        for (String n : needles) if (s.contains(n)) return true;
        return false;
    }
}
