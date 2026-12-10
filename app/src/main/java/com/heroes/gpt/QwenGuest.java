package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Qwen guest-mode client — بدون حساب وبدون مفتاح إطلاقًا.
 *
 * التدفق الكامل (كدامك):
 * 1) POST /api/v2/chats/new   {"chat_mode":"guest","project_id":""}  ← chat_id
 * 2) POST /api/v2/chat/completions?chat_id=<id>  (SSE، مراحل: thinking_summary ثم answer ثم finished)
 *
 * ملاحظة صريحة: هيدرات x-mini-wua / app_waf / Cookie مرتبطة بجلسة التطبيق الرسمي وقد تنتهي مستقبلًا.
 * لذلك تُقرأ القيم من keys.json أولاً (qwen_device, qwen_cookie, qwen_wua, qwen_waf) لتُحدَّث
 * عبر المستودع بدون إعادة بناء APK، وإن لم توجد تُستخدم القيم المدمجة أدناه.
 */
public class QwenGuest {

    private static final java.util.concurrent.atomic.AtomicReference<HttpURLConnection> ACTIVE =
            new java.util.concurrent.atomic.AtomicReference<>();
    static HttpURLConnection takeActive() {
        return ACTIVE.getAndSet(null);
    }

    private static final String BASE = "https://chat.qwen.ai/api/v2";

    private static final String DEF_UA =
            "Dalvik/2.1.0 (Linux; U; Android 16; BRP-NX1 Build/HONORBRP-N21),Dalvik/2.1.0 "
            + "(Linux; U; Android 16; BRP-NX1 Build/HONORBRP-N21) AliApp(QWENCHAT/2.12.0) "
            + "AppType/Release AplusBridgeLite";
    private static final String DEF_UA_SSE =
            "Dalvik/2.1.0 (Linux; U; Android 16; BRP-NX1 Build/HONORBRP-N21) AliApp(QWENCHAT/2.12.0) "
            + "AppType/Release AplusBridgeLite,Dalvik/2.1.0 (Linux; U; Android 16; "
            + "BRP-NX1 Build/HONORBRP-N21)";
    private static final String DEF_DEVICE = "aic6e64e03ddf5f19a20104a813bf1d2a4";
    private static final String DEF_WUA_NEW =
            "aAAQh2UnoBIWI2XRPyfYbl/OoX/VsLblSQMSpLYZJxPQcsR4bKvDzDoqK9ACVtstOjeGu37AgYKNjd5bcMHHzq2B4ILwPxIaeq7Q0BV1NuZhmojuSgUMm7dRL46aSHo+yY97QvGQwaf1aT7o1aRd1Rf7V18WLgP3bw7kGq3d5PNELRq+FU9WKWWZb";
    private static final String DEF_WUA_CHAT =
            "a5gR6I6911FElPAjr+AbOPrjMDlEyM7kMl7JEzcrm33ExzDWwrx18h/dhHpewdYFLNMTNDVxK6/Cz1tsXd7PE5wHok3zHg0d1hLGTLa9ihhWCPERFWl7JbSJVcs7HU229ZTtnwMC4XRhH0Tb+4ITcIYdGy0mEcRWI/2S6fnVuKwykXcEWmUTVeV3k";
    private static final String DEF_WAF =
            "Z9Tr56YmQpXcO2K_d_3nAbJvRqMLFW8HTNjvRguWHEowM1xY";
    private static final String DEF_COOKIE =
            "x-ap=eu-central-1; aliyungf_tc=8541cff5321914d2710198146c7386c901c60aa6fcc16f34c3979f5291fe85e0"
            + "; acw_tc=ac1280e617960567585882177e093a441399794479564971bf42ab53dd021a";

    /** محادثات ضيف مفتوحة تُعاد استخدامها للسياق متعدد الأدوار (مفتاح = اسم النموذج). */
    private static final Map<String, String> CHATS = new HashMap<>();

    private static String cfg(Context c, String id, String def) {
        try {
            String v = KeyConfig.key(c, id).trim();
            return v.isEmpty() ? def : v;
        } catch (Exception e) {
            return def;
        }
    }

    /** يفتح محادثة ضيف جديدة ويعيد chat_id (أو يعيد استخدام محادثة مفتوحة للنموذج نفسه). */
    public static String newChatId(Context c, String model) throws Exception {
        return newChatId(c, model, 20000, 30000);
    }

    private static String newChatId(Context c, String model, int connectMs, int readMs) throws Exception {
        if (Api.CANCEL.get()) throw new java.io.IOException("GENERATION_STOPPED");
        String existing = CHATS.get(model);
        if (existing != null && !existing.isEmpty()) return existing;

        JSONObject body = new JSONObject();
        body.put("chat_mode", "guest");
        body.put("project_id", "");

        String cookie = cfg(c, "qwen_cookie", DEF_COOKIE);
        String device = cfg(c, "qwen_device", DEF_DEVICE);
        String wua = cfg(c, "qwen_wua", DEF_WUA_NEW);

        HttpURLConnection conn = (HttpURLConnection) new URL(BASE + "/chats/new").openConnection();
        ACTIVE.set(conn);
        Api.attachConnection(conn);
        if (Api.CANCEL.get()) { conn.disconnect(); throw new java.io.IOException("GENERATION_STOPPED"); }
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(connectMs);
        conn.setReadTimeout(readMs);
        conn.setDoOutput(true);
        conn.setRequestProperty("User-Agent", DEF_UA);
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("X-Platform", "android");
        conn.setRequestProperty("source", "app");
        conn.setRequestProperty("x-device-id", device);
        conn.setRequestProperty("x-mini-wua", wua);
        conn.setRequestProperty("x-request-id", java.util.UUID.randomUUID().toString());
        conn.setRequestProperty("Accept-Language", "en-US");
        if (!cookie.isEmpty()) conn.setRequestProperty("Cookie", cookie);

        OutputStream out = conn.getOutputStream();
        out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        out.close();

        int code = conn.getResponseCode();
        String res = read(code >= 400 ? conn.getErrorStream() : conn.getInputStream());
        conn.disconnect();
        if (code >= 400) throw new Exception("Qwen HTTP " + code + " — " + trim(res));
        JSONObject j = new JSONObject(res);
        if (!j.optBoolean("success", false)) {
            throw new Exception(unauthorized(j));
        }
        String id = j.optJSONObject("data") == null ? "" : j.optJSONObject("data").optString("id", "");
        if (id.isEmpty()) throw new Exception("Qwen: لم يُعَد معرّف المحادثة");
        CHATS.put(model, id);
        return id;
    }

    /** يُغلق محادثة مخزَّنة (عند الفشل) حتى تُفتح أخرى في المحاولة التالية. */
    public static void resetChat(String model) {
        if (model != null) CHATS.remove(model);
    }

    /** دردشة كاملة داخل المحادثة: يرسل الرسالة ويبث الإجابة (مرحلة answer فقط). */
    public static String chat(Context c, Provider p, String system, String userContent,
                              Api.Live live, int connectMs, int readMs) throws Exception {
        String model = (p.model == null || p.model.trim().isEmpty())
                ? "qwen3.7-plus" : p.model.trim();
        String content = (system != null && !system.trim().isEmpty())
                ? system.trim() + "\n\n" + userContent : userContent;

        String chatId = newChatId(c, model, connectMs, readMs);
        if (Api.CANCEL.get()) throw new java.io.IOException("GENERATION_STOPPED");

        long ts = System.currentTimeMillis() / 1000L;
        JSONObject msg = new JSONObject();
        msg.put("chat_type", "t2t");
        msg.put("content", content);
        msg.put("role", "user");
        JSONObject fc = new JSONObject();
        fc.put("output_schema", "phase");
        fc.put("thinking_enabled", true);
        fc.put("thinking_format", "summary");
        fc.put("auto_thinking", true);
        fc.put("auto_search", false);
        msg.put("feature_config", fc);
        msg.put("timestamp", ts);
        msg.put("sub_chat_type", "t2t");
        JSONArray models = new JSONArray();
        models.put(model);
        msg.put("models", models);
        msg.put("user_action", "chat");
        msg.put("extra", new JSONObject().put("meta", new JSONObject().put("subChatType", "t2t")));

        JSONObject body = new JSONObject();
        body.put("stream", true);
        body.put("incremental_output", true);
        body.put("chat_id", chatId);
        body.put("chat_mode", "guest");
        body.put("model", model);
        body.put("messages", new JSONArray().put(msg));
        body.put("timestamp", ts);
        body.put("share_id", "");
        body.put("version", "2.1");
        body.put("origin_branch_message_id", "");

        String cookie = cfg(c, "qwen_cookie", DEF_COOKIE);
        String device = cfg(c, "qwen_device", DEF_DEVICE);
        String wua = cfg(c, "qwen_wua", DEF_WUA_CHAT);
        String waf = cfg(c, "qwen_waf", DEF_WAF);

        HttpURLConnection conn = (HttpURLConnection) new URL(
                BASE + "/chat/completions?chat_id=" + chatId).openConnection();
        ACTIVE.set(conn);
        Api.attachConnection(conn);
        if (Api.CANCEL.get()) { conn.disconnect(); throw new java.io.IOException("GENERATION_STOPPED"); }
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(connectMs);
        conn.setReadTimeout(readMs);
        conn.setDoOutput(true);
        conn.setRequestProperty("User-Agent", DEF_UA_SSE);
        conn.setRequestProperty("Accept", "*/*,text/event-stream");
        conn.setRequestProperty("x-request-id", java.util.UUID.randomUUID().toString());
        conn.setRequestProperty("x-device-id", device);
        conn.setRequestProperty("source", "app");
        conn.setRequestProperty("Accept-Language", "en-US");
        conn.setRequestProperty("x-mini-wua", wua);
        if (!waf.isEmpty()) conn.setRequestProperty("app_waf", waf);
        conn.setRequestProperty("Cache-Control", "no-store");
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        if (!cookie.isEmpty()) conn.setRequestProperty("Cookie", cookie);

        OutputStream out = conn.getOutputStream();
        out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        out.close();

        int code = conn.getResponseCode();
        if (code >= 400) {
            String res = read(conn.getErrorStream());
            conn.disconnect();
            resetChat(model); // المحادثة قد تكون انتهت — افتح غيرها في المحاولة التالية
            throw new Exception("Qwen HTTP " + code + " — " + trim(res));
        }

        InputStream is = conn.getInputStream();
        Api.attachInput(is);
        StringBuilder answer = new StringBuilder();
        StringBuilder raw = new StringBuilder();
        StringBuilder lastThink = new StringBuilder();
        char[] buf = new char[8192];
        java.io.Reader reader = new java.io.InputStreamReader(is, StandardCharsets.UTF_8);
        long lastEmit = 0;
        int n;
        try {
            while ((n = reader.read(buf)) > 0) {
                Api.markAlive();
                if (Api.CANCEL.get()) throw new java.io.IOException("GENERATION_STOPPED");
                raw.append(buf, 0, n);
                int sep;
                while ((sep = raw.indexOf("\n")) >= 0) {
                    String line = raw.substring(0, sep).trim();
                    raw.delete(0, sep + 1);
                    if (line.isEmpty() || !line.startsWith("data:")) continue;
                    Api.markProgress();
                    String data = line.substring(5).trim();
                    JSONObject o;
                    try { o = new JSONObject(data); } catch (Exception ignored) { continue; }
                    JSONArray choices = o.optJSONArray("choices");
                    if (choices == null || choices.length() == 0) continue;
                    JSONObject delta = choices.getJSONObject(0).optJSONObject("delta");
                    if (delta == null) continue;
                    String phase = delta.optString("phase", "");
                    if ("thinking_summary".equals(phase)) {
                        // ملاحظة تفكير النموذج — تُعرض في البث الحي كعنوان ثم تُستبدل بالإجابة
                        try {
                            JSONObject ex = delta.optJSONObject("extra");
                            JSONObject st = ex == null ? null : ex.optJSONObject("summary_title");
                            if (st != null && lastThink.length() == 0) {
                                JSONArray cc = st.optJSONArray("content");
                                if (cc != null && cc.length() > 0) {
                                    lastThink.append("✦ ").append(cc.optString(0));
                                    if (live != null && lastThink.length() > 0
                                            && System.currentTimeMillis() - lastEmit > 400) {
                                        lastEmit = System.currentTimeMillis();
                                        live.onPartial("", lastThink.toString() + "\n\n");
                                    }
                                }
                            }
                        } catch (Exception ignored) { }
                        continue;
                    }
                    if ("answer".equals(phase)) {
                        String piece = delta.optString("content", "");
                        if (!piece.isEmpty()) answer.append(piece);
                        if (live != null && answer.length() > 0
                                && System.currentTimeMillis() - lastEmit > Api.EMIT_GAP_MS_PUBLIC) {
                            lastEmit = System.currentTimeMillis();
                            live.onPartial("", answer.toString());
                        }
                    }
                }
            }
        } finally {
            try { is.close(); } catch (Exception ignored) { }
            conn.disconnect();
        }
        String out2 = answer.toString();
        if (out2.isEmpty()) throw new Exception("Qwen: استجابة بث فارغة");
        if (live != null) live.onPartial("", out2);
        return out2;
    }

    private static Exception unauthorized(JSONObject j) {
        JSONObject d = j.optJSONObject("data");
        String code = d == null ? "" : d.optString("code", "");
        if ("Unauthorized".equalsIgnoreCase(code)) {
            return new Exception("\uD83D\uDD12 حماية Qwen رفضت الجلسة الضيف (رموز WAF/الكوكيز انتهت). "
                    + "حدِّث القيم في keys.json (qwen_cookie, qwen_wua, qwen_waf) أو استخدم مصدرًا آخر — "
                    + "سيبدّل التطبيق تلقائيًا لمصدر مجاني آخر.");
        }
        return new Exception("Qwen: فشل إنشاء المحادثة — " + trim(j.toString()));
    }

    private static String trim(String s) {
        if (s == null) return "لا تفاصيل";
        s = s.trim();
        return s.length() > 220 ? s.substring(0, 220) + "…" : s;
    }

    private static String read(InputStream is) throws Exception {
        if (is == null) return "";
        char[] buf = new char[8192];
        java.io.Reader reader = new java.io.InputStreamReader(is, StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder();
        int n;
        while ((n = reader.read(buf)) > 0) sb.append(buf, 0, n);
        is.close();
        return sb.toString();
    }
}
