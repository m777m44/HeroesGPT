package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HEROESGPT OMEGA Internal Auto-Tools — integrated directly into the internal system pipeline
 * so HEROES AGENTS invokes them automatically without scattered manual tool screens:
 *  1) Automatic optimal tech-stack recommendation (calculators, photo studios, galleries,
 *     Subway Runner / endless runners, 2D/3D car racing games, music/video players, Android APKs).
 *  2) Automatic 130-repo Source Vault index matcher (assets/repos/index.json).
 *  3) Automatic 9-engine live web research enrichment when fresh API/doc facts help.
 *  4) Deep static multi-language bug & completeness inspector (HTML, CSS, JS, Android XML, Java,
 *     JSON, Python, truncated stubs, dangling getElementById IDs, unclosed brackets/tags).
 *
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class OmegaInternalTools {

    public static final class Issue {
        public final boolean critical;
        public final String fileName;
        public final String message;

        public Issue(boolean critical, String fileName, String message) {
            this.critical = critical;
            this.fileName = fileName;
            this.message = message;
        }

        @Override public String toString() {
            return (critical ? "[ERROR] " : "[WARN] ") + fileName + ": " + message;
        }
    }

    public static final class StackPlan {
        public final String category;
        public final String labelAr;
        public final String guidance;
        public final boolean preferWebApp;

        StackPlan(String category, String labelAr, String guidance, boolean preferWebApp) {
            this.category = category;
            this.labelAr = labelAr;
            this.guidance = guidance;
            this.preferWebApp = preferWebApp;
        }
    }

    private static volatile JSONArray cachedVaultIndex = null;

    private static final Pattern STUB_PATTERN = Pattern.compile(
            "(?i)(//\\s*TODO\\b|/\\*\\s*TODO\\b|\\.\\.\\.\\s*rest of code|//\\s*add remaining|placeholder implementation|FIXME:)");

    private static final Pattern GET_BY_ID = Pattern.compile(
            "document\\.getElementById\\(\\s*['\"]([A-Za-z0-9_\\-]+)['\"]\\s*\\)");

    private static final Pattern HTML_ID = Pattern.compile(
            "\\bid\\s*=\\s*['\"]([A-Za-z0-9_\\-]+)['\"]");

    private OmegaInternalTools() {}

    /** Picks the strongest, smoothest, APK-ready technology stack for any user idea. */
    public static StackPlan recommendStack(String prompt) {
        String lo = prompt == null ? "" : prompt.toLowerCase(Locale.ROOT);

        if (containsAny(lo, "سابواي", "subway", "جري", "runner", "endless", "قفز", "platformer", "ماريو")) {
            return new StackPlan("runner-game", "لعبة جري ثلاثية/منظورية 60fps",
                    "Use self-contained HTML5 + CSS3 + ES6 Canvas 2D pseudo-3D perspective engine (zero external textures/CDN required so it works 100% offline inside the emulator & APK!). "
                            + "Include: 3 lanes with smooth lane lerp, jump/roll gravity, procedural trains/barriers/coins/magnet/jetpack power-ups, speed ramp, particle trails, "
                            + "procedural Web Audio API SFX (jump, coin, crash, power-up), swipe touch controls + keyboard arrows/WASD, high-score in localStorage, pause/restart, combo multiplier, and responsive full-viewport DPR scaling.",
                    true);
        }
        if (containsAny(lo, "سباق", "سيارات", "racing", "car", "drift", "f1", "فورمولا", "مطاردة")) {
            return new StackPlan("racing-game", "لعبة سباق سيارات 60fps",
                    "Use self-contained HTML5 + CSS3 + ES6 Canvas 2D pseudo-3D / top-down racing engine (100% offline procedural graphics, zero external assets!). "
                            + "Include: dynamic curved road/track, player car with steering tilt + nitro boost + drift sparks + tire tracks, AI traffic/rival cars with collision bounds, "
                            + "speedometer HUD + gear + lap/distance + high score (localStorage), Web Audio synthesized engine RPM hum + nitro + crash SFX, on-screen left/right/brake/nitro touch pedals + swipe + keyboard controls, day/night neon toggle.",
                    true);
        }
        if (containsAny(lo, "لعبة", "لعبه", "game", "شطرنج", "اكس او", "ثعبان", "snake", "tetris", "تتريس", "puzzle", "الغاز", "كورة", "كرة", "طائرة", "فضاء", "shooter", "flappy")) {
            return new StackPlan("game", "لعبة تفاعلية 60fps (Canvas + WebAudio)",
                    "Use self-contained HTML5 + CSS3 + Canvas 2D 60fps requestAnimationFrame loop with delta-time clamping (zero broken external images!). "
                            + "Include: start menu with difficulty selector, live HUD (score/lives/best in localStorage), particle effects, screen shake, synthesized Web Audio SFX with mute toggle, responsive touch + keyboard controls, and polished game-over/retry screen.",
                    true);
        }
        if (containsAny(lo, "تصميم صور", "محرر صور", "تعديل صور", "فوتوشوب", "photo", "image editor", "استوديو صور", "فلاتر", "رسم", "paint", "canvas")) {
            return new StackPlan("photo-studio", "استوديو تصميم وتعديل الصور",
                    "Use HTML5 + CSS3 + high-DPI Canvas 2D photo & design studio (100% offline). "
                            + "Include: upload image from device (<input type='file' accept='image/*'>) + built-in procedural sample art, real-time filters (brightness, contrast, saturation, blur, sepia, grayscale, hue, vignette, sharpen presets), "
                            + "freehand brush + shapes + draggable text & Arabic font/color/shadow + emoji stickers, crop/rotate/flip, undo/redo history stack, before/after compare toggle, and 1-tap PNG/JPEG export download.",
                    true);
        }
        if (containsAny(lo, "حاسبة", "حاسبه", "calculator", "علمية", "تحويل عملات", "وحدات")) {
            return new StackPlan("calculator", "آلة حاسبة احترافية متكاملة",
                    "Use HTML5 + CSS3 glassmorphism + safe recursive-descent math expression parser (NEVER bare eval!). "
                            + "Include: Standard + Scientific modes (sin/cos/tan/log/ln/sqrt/pow/π/e/factorial/%/parentheses, DEG/RAD), Unit Converter tab, live preview result as you type, "
                            + "scrollable saved calculation history (localStorage) with tap-to-reuse, backspace/clear/copy, subtle button ripple & tactile Web Audio click, responsive 320dp layout + full RTL/LTR support.",
                    true);
        }
        if (containsAny(lo, "معرض", "gallery", "ألبوم", "البوم", "صور", "فيديو")) {
            return new StackPlan("gallery", "معرض صور وفيديو ذكي",
                    "Use HTML5 + CSS3 responsive masonry/grid gallery with smooth CSS transitions. "
                            + "Include: import multiple photos/videos from device (<input type='file' multiple accept='image/*,video/*'>) + rich procedural SVG/Canvas sample cards, albums/tags filter, instant search, favorites heart, "
                            + "fullscreen lightbox viewer with pinch/zoom + swipe prev/next + slideshow mode + EXIF/info drawer + quick rotate/filter + dark/light theme.",
                    true);
        }
        if (containsAny(lo, "native android", "java activity", "kotlin", "androidmanifest", "أندرويد أصلي", "جافا أندرويد", "بدون ويب")) {
            return new StackPlan("android-native", "تطبيق Android Java أصلي (بدون WebView)",
                    "Build clean native Android Java (minSdk 26, targetSdk 34, ZERO AndroidX dependencies so it compiles cleanly with fast aapt2+javac+d8 or Gradle!). "
                            + "Emit `AndroidManifest.xml`, `MainActivity.java` (with package `com.heroes.app`), and clean XML layouts or programmatic Canvas/Views with smooth ObjectAnimator transitions.",
                    false);
        }
        return new StackPlan("web-app", "تطبيق ويب/APK عصري متجاوب (HTML5+CSS3+ES6)",
                "Use clean, self-contained HTML5 (`index.html`), CSS3 (`style.css`), and ES6 JavaScript (`app.js`) — OR single unified `index.html` with zero external CDN dependencies so it runs 100% offline inside the HEROES Phone Emulator and wraps directly into a fast signed Android APK! "
                        + "Ensure `<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\">`, modern dark/glassmorphism theme with smooth CSS animations, crisp Arabic RTL support when user writes in Arabic, localStorage persistence, and comfortable touch targets for 320dp+ phones.",
                true);
    }

    /** Searches the bundled 130-repo local Source Vault index automatically for matching architectures. */
    public static String searchVaultHints(Context ctx, String prompt) {
        if (ctx == null || prompt == null || prompt.trim().isEmpty()) return "";
        try {
            JSONArray idx = loadVaultIndex(ctx);
            if (idx == null || idx.length() == 0) return "";
            String[] words = prompt.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\u0600-\\u06FF]+", " ").trim().split("\\s+");
            List<String> hits = new ArrayList<>();
            for (int i = 0; i < idx.length() && hits.size() < 4; i++) {
                JSONObject o = idx.optJSONObject(i);
                if (o == null) continue;
                String name = o.optString("name", o.optString("repo", o.optString("id", "")));
                String desc = o.optString("description", o.optString("summary", ""));
                String hay = (name + " " + desc).toLowerCase(Locale.ROOT);
                for (String w : words) {
                    if (w.length() >= 3 && hay.contains(w)) {
                        hits.add(name + (desc.isEmpty() ? "" : " (" + trim(desc, 60) + ")"));
                        break;
                    }
                }
            }
            if (hits.isEmpty()) return "";
            StringBuilder sb = new StringBuilder("[OMEGA Vault matches: ");
            for (int i = 0; i < hits.size(); i++) {
                if (i > 0) sb.append("; ");
                sb.append(hits.get(i));
            }
            return sb.append("]").toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private static synchronized JSONArray loadVaultIndex(Context ctx) {
        if (cachedVaultIndex != null) return cachedVaultIndex;
        try (InputStream is = ctx.getAssets().open("repos/index.json");
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            String raw = bos.toString("UTF-8").trim();
            if (raw.startsWith("[")) {
                cachedVaultIndex = new JSONArray(raw);
            } else {
                JSONObject o = new JSONObject(raw);
                JSONArray a = o.optJSONArray("projects");
                if (a == null) a = o.optJSONArray("repos");
                cachedVaultIndex = a != null ? a : new JSONArray();
            }
        } catch (Throwable t) {
            cachedVaultIndex = new JSONArray();
        }
        return cachedVaultIndex;
    }

    /** Optional automatic 9-engine web search context for fresh info / current versions. */
    public static String autoWebResearch(Context ctx, String prompt, boolean force) {
        if (ctx == null || prompt == null) return "";
        if (!force && !needsLiveWeb(prompt)) return "";
        try {
            String q = prompt.length() > 140 ? prompt.substring(0, 140) : prompt;
            List<SearchEngines.Result> rs = SearchEngines.search(ctx, "all", q);
            if (rs == null || rs.isEmpty()) return "";
            StringBuilder sb = new StringBuilder();
            int max = Math.min(rs.size(), 5);
            for (int i = 0; i < max; i++) {
                SearchEngines.Result r = rs.get(i);
                sb.append("[").append(i + 1).append("] ").append(r.title == null ? "" : r.title)
                        .append(" (").append(r.engine == null ? "Web" : r.engine).append(")\n");
                if (r.url != null && !r.url.isEmpty()) sb.append("URL: ").append(r.url).append('\n');
                if (r.snippet != null && !r.snippet.isEmpty()) sb.append(r.snippet).append("\n\n");
            }
            return sb.toString().trim();
        } catch (Throwable t) {
            return "";
        }
    }

    public static boolean needsLiveWeb(String text) {
        if (text == null || text.length() < 10) return false;
        String lo = text.toLowerCase(Locale.ROOT);
        if (lo.contains("smoke") || lo.contains("baseline")) return false;
        return containsAny(lo, "اخبار", "أخبار", "سعر ", "اسعار", "أسعار", "طقس", "الطقس",
                "ابحث عن", "ابحث في", "latest news", "today's weather", "current price",
                "search the web", "أحدث إصدار", "نتائج مباراة");
    }

    /**
     * Deep static verification across all generated project artifacts.
     * Catches syntax errors, unclosed braces/scripts, stub TODOs, missing DOM IDs, broken JSON/XML.
     */
    public static List<Issue> inspectArtifacts(List<CodeArtifacts.Artifact> artifacts) {
        List<Issue> issues = new ArrayList<>();
        if (artifacts == null || artifacts.isEmpty()) {
            issues.add(new Issue(true, "project", "لم يتم توليد أي ملفات كود فعلية."));
            return issues;
        }

        // Gather all declared HTML IDs across HTML artifacts + merged HTML
        Set<String> htmlIds = new HashSet<>();
        StringBuilder allHtml = new StringBuilder();
        StringBuilder allJs = new StringBuilder();
        for (CodeArtifacts.Artifact a : artifacts) {
            if (a == null || a.content == null) continue;
            if ("html".equals(a.ext) || "htm".equals(a.ext)) {
                allHtml.append(a.content).append('\n');
                Matcher m = HTML_ID.matcher(a.content);
                while (m.find()) htmlIds.add(m.group(1));
            }
            if ("js".equals(a.ext) || "mjs".equals(a.ext)) {
                allJs.append(a.content).append('\n');
            }
        }

        for (CodeArtifacts.Artifact a : artifacts) {
            if (a == null) continue;
            String src = a.content == null ? "" : a.content;
            String fn = a.fileName == null ? "file" : a.fileName;
            if (src.trim().length() < 20) {
                issues.add(new Issue(true, fn, "الملف فارغ أو قصير جدًا."));
                continue;
            }
            if (STUB_PATTERN.matcher(src).find()) {
                issues.add(new Issue(false, fn, "يحتوي على تعليق TODO أو اختصار غير مكتمل."));
            }
            if ("html".equals(a.ext) || "htm".equals(a.ext)) {
                String lo = src.toLowerCase(Locale.US);
                int openScript = countOcc(lo, "<script");
                int closeScript = countOcc(lo, "</script>");
                if (openScript != closeScript) {
                    issues.add(new Issue(true, fn, "وسم <script> غير مغلق (" + openScript + " مقابل " + closeScript + ")."));
                }
                int openStyle = countOcc(lo, "<style");
                int closeStyle = countOcc(lo, "</style>");
                if (openStyle != closeStyle) {
                    issues.add(new Issue(true, fn, "وسم <style> غير مغلق (" + openStyle + " مقابل " + closeStyle + ")."));
                }
                if (lo.contains("<html") && !lo.contains("</html>")) {
                    issues.add(new Issue(true, fn, "ملف HTML مقطوع قبل إغلاق </html>."));
                }
                if (!lo.contains("viewport")) {
                    issues.add(new Issue(false, fn, "ينقصه وسم meta viewport للتجاوب على الشاشات الصغيرة."));
                }
                // Check inline script brace balance
                Matcher sm = Pattern.compile("(?is)<script[^>]*>([\\s\\S]*?)</script>").matcher(src);
                while (sm.find()) {
                    String jsBlock = sm.group(1);
                    if (jsBlock != null && jsBlock.trim().length() > 15) {
                        String bal = checkBraces(jsBlock);
                        if (bal != null) issues.add(new Issue(true, fn + " (<script>)", bal));
                        allJs.append(jsBlock).append('\n');
                    }
                }
            } else if ("js".equals(a.ext) || "ts".equals(a.ext) || "java".equals(a.ext)
                    || "kt".equals(a.ext) || "c".equals(a.ext) || "cpp".equals(a.ext)
                    || "cs".equals(a.ext) || "go".equals(a.ext) || "rs".equals(a.ext)
                    || "css".equals(a.ext)) {
                String bal = checkBraces(src);
                if (bal != null) issues.add(new Issue(true, fn, bal));
            } else if ("json".equals(a.ext)) {
                try {
                    String t = src.trim();
                    if (t.startsWith("[")) new JSONArray(t); else new JSONObject(t);
                } catch (Exception e) {
                    issues.add(new Issue(true, fn, "خطأ JSON: " + e.getMessage()));
                }
            } else if ("xml".equals(a.ext)) {
                try {
                    XmlPullParserFactory f = XmlPullParserFactory.newInstance();
                    f.setNamespaceAware(true);
                    XmlPullParser p = f.newPullParser();
                    p.setInput(new StringReader(src));
                    while (p.next() != XmlPullParser.END_DOCUMENT) { /* validate */ }
                } catch (Exception e) {
                    issues.add(new Issue(true, fn, "خطأ XML: " + e.getMessage()));
                }
            }
        }

        // Cross-check document.getElementById('foo') against static HTML IDs (ignore dynamic template literals)
        if (!htmlIds.isEmpty() && allJs.length() > 0) {
            String htmlStr = allHtml.toString();
            String jsStr = allJs.toString();
            Set<String> reported = new HashSet<>();
            Matcher m = GET_BY_ID.matcher(jsStr);
            while (m.find()) {
                String id = m.group(1);
                if (htmlIds.contains(id) || reported.contains(id)) continue;
                // Skip if created dynamically in JS (id="foo" / id='foo' / .id = 'foo')
                if (jsStr.contains("id=\"" + id + "\"") || jsStr.contains("id='" + id + "'")
                        || jsStr.contains(".id='" + id + "'") || jsStr.contains(".id = '" + id + "'")
                        || jsStr.contains(".id=\"" + id + "\"") || jsStr.contains(".id = \"" + id + "\"")
                        || htmlStr.contains("id=" + id)) continue;
                reported.add(id);
                if (reported.size() <= 4) {
                    issues.add(new Issue(false, "DOM", "getElementById('" + id + "') قد لا يطابق عنصرًا في HTML."));
                }
            }
        }

        return issues;
    }

    /** Char-by-char string/comment-aware brace & parenthesis balance checker. */
    public static String checkBraces(String src) {
        if (src == null) return null;
        int n = src.length();
        int curly = 0, paren = 0;
        int state = 0; // 0=code, 1=linecomment, 2=blockcomment, 3=dq, 4=sq, 5=backtick
        for (int i = 0; i < n; i++) {
            char c = src.charAt(i);
            char nx = (i + 1 < n) ? src.charAt(i + 1) : 0;
            if (state == 0) {
                if (c == '/' && nx == '/') { state = 1; i++; continue; }
                if (c == '/' && nx == '*') { state = 2; i++; continue; }
                if (c == '"') { state = 3; continue; }
                if (c == '\'') { state = 4; continue; }
                if (c == '`') { state = 5; continue; }
                if (c == '{') curly++;
                else if (c == '}') curly--;
                else if (c == '(') paren++;
                else if (c == ')') paren--;
                if (curly < -2) return "أقواس } زائدة عن الحاجة (عدم تطابق البنية).";
                if (paren < -2) return "أقواس ) زائدة عن الحاجة.";
            } else if (state == 1) {
                if (c == '\n') state = 0;
            } else if (state == 2) {
                if (c == '*' && nx == '/') { state = 0; i++; }
            } else if (state == 3) {
                if (c == '\\') i++;
                else if (c == '"' || c == '\n') state = 0;
            } else if (state == 4) {
                if (c == '\\') i++;
                else if (c == '\'' || c == '\n') state = 0;
            } else if (state == 5) {
                if (c == '\\') i++;
                else if (c == '`') state = 0;
            }
        }
        if (curly > 0) return "يوجد " + curly + " قوس { غير مغلق (قد يكون الكود مقطوعًا).";
        if (curly < 0) return "يوجد " + (-curly) + " قوس } زائد.";
        if (Math.abs(paren) > 1) return "عدم تطابق الأقواس ( ) بفارق " + Math.abs(paren) + ".";
        return null;
    }

    private static int countOcc(String hay, String needle) {
        int cnt = 0, idx = 0;
        while ((idx = hay.indexOf(needle, idx)) >= 0) { cnt++; idx += needle.length(); }
        return cnt;
    }

    private static boolean containsAny(String hay, String... keys) {
        for (String k : keys) if (hay.contains(k)) return true;
        return false;
    }

    private static String trim(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
