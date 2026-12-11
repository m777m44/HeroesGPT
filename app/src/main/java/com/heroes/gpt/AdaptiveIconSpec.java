package com.heroes.gpt;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v30 — everything about a generated launcher icon that needs no Android: sizes and resource
 * paths of an adaptive icon, the XML that declares it, the manifest change, the requests to
 * the image services, and the pixel work that turns one square picture into a foreground, a
 * background and a monochrome layer. Pure Java so it is covered by JVM tests;
 * {@link AppIconGenerator} does the bitmap scaling and PNG encoding.
 *
 * <p>An adaptive icon is two 108dp layers of which the launcher shows a 72dp window, masked to
 * its own shape; only the middle 66dp is guaranteed visible. A third, single-colour layer is
 * used for themed icons (Android 13+).
 */
public final class AdaptiveIconSpec {

    private AdaptiveIconSpec() { }

    /** Density folder suffixes with their scale relative to mdpi. */
    public static final String[] DENSITIES = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
    public static final float[] SCALES = {1f, 1.5f, 2f, 3f, 4f};

    /** Side of the picture asked from the image service. */
    public static final int SOURCE_SIZE = 1024;
    /** Side of a layer bitmap before it is scaled to each density. */
    public static final int MASTER_SIZE = 432;
    /** Share of a layer's side the artwork occupies: 66dp of 108dp, the guaranteed-visible zone. */
    public static final float SAFE_ZONE = 66f / 108f;

    public static final String ICON = "ic_launcher";
    public static final String ICON_ROUND = "ic_launcher_round";
    public static final String FOREGROUND = "ic_launcher_foreground";
    public static final String BACKGROUND = "ic_launcher_background";
    public static final String MONOCHROME = "ic_launcher_monochrome";

    /** Side in pixels of the legacy (pre-Android 8) icon for a density index. */
    public static int legacySize(int density) { return Math.round(48 * SCALES[density]); }

    /** Side in pixels of an adaptive layer for a density index. */
    public static int layerSize(int density) { return Math.round(108 * SCALES[density]); }

    /**
     * Resource paths of the whole icon set, relative to the {@code res} folder, in a stable
     * order: for every density the legacy icon, the round icon and the three layers, then the
     * two adaptive-icon XML files.
     */
    public static List<String> paths() {
        List<String> out = new ArrayList<>();
        for (String d : DENSITIES) {
            for (String n : new String[]{ICON, ICON_ROUND, FOREGROUND, BACKGROUND, MONOCHROME}) {
                out.add("mipmap-" + d + "/" + n + ".png");
            }
        }
        out.add("mipmap-anydpi-v26/" + ICON + ".xml");
        out.add("mipmap-anydpi-v26/" + ICON_ROUND + ".xml");
        return out;
    }

    /** The adaptive-icon declaration placed in {@code mipmap-anydpi-v26}. */
    public static String adaptiveXml() {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<adaptive-icon xmlns:android=\"http://schemas.android.com/apk/res/android\">\n"
                + "    <background android:drawable=\"@mipmap/" + BACKGROUND + "\" />\n"
                + "    <foreground android:drawable=\"@mipmap/" + FOREGROUND + "\" />\n"
                + "    <monochrome android:drawable=\"@mipmap/" + MONOCHROME + "\" />\n"
                + "</adaptive-icon>\n";
    }

    private static final Pattern APPLICATION_TAG = Pattern.compile("<application\\b([^>]*)>", Pattern.DOTALL);
    private static final Pattern ICON_ATTR = Pattern.compile("\\s+android:icon\\s*=\\s*\"[^\"]*\"");
    private static final Pattern ROUND_ATTR = Pattern.compile("\\s+android:roundIcon\\s*=\\s*\"[^\"]*\"");

    /**
     * Points the manifest's {@code <application>} at the generated icon. An icon attribute
     * that is already there is replaced; everything else is left as it was.
     *
     * @return the changed manifest, or the input when it has no application tag
     */
    public static String patchManifest(String manifest) {
        if (manifest == null) return null;
        Matcher m = APPLICATION_TAG.matcher(manifest);
        if (!m.find()) return manifest;
        String attrs = m.group(1);
        boolean selfClosing = attrs.endsWith("/");
        if (selfClosing) attrs = attrs.substring(0, attrs.length() - 1);
        attrs = ICON_ATTR.matcher(attrs).replaceAll("");
        attrs = ROUND_ATTR.matcher(attrs).replaceAll("");
        String trimmed = attrs.replaceAll("\\s+$", "");
        boolean multiLine = trimmed.indexOf('\n') >= 0;
        String sep = multiLine ? "\n        " : " ";
        String rebuilt = "<application"
                + sep + "android:icon=\"@mipmap/" + ICON + "\""
                + sep + "android:roundIcon=\"@mipmap/" + ICON_ROUND + "\""
                + (trimmed.isEmpty() ? "" : (trimmed.startsWith("\n") || trimmed.startsWith(" ") ? trimmed : " " + trimmed))
                + (selfClosing ? " />" : ">");
        return manifest.substring(0, m.start()) + rebuilt + manifest.substring(m.end());
    }

    // ------------------------------------------------------------------ image requests

    /**
     * The text sent to the image service. The picture is asked as one centred subject on a
     * flat background with no lettering, because that is what separates cleanly into layers.
     */
    public static String iconPrompt(String appName, String description) {
        String name = appName == null ? "" : appName.trim();
        String desc = description == null ? "" : description.trim().replaceAll("\\s+", " ");
        if (desc.length() > 400) desc = desc.substring(0, 400);
        StringBuilder sb = new StringBuilder("Mobile app icon");
        if (!name.isEmpty()) sb.append(" for an app called \"").append(name.replace("\"", "")).append('"');
        sb.append(": ");
        sb.append(desc.isEmpty() ? "a simple, memorable symbol that fits the app's name" : desc);
        sb.append(". One bold centered symbol, flat vector style, clean shapes, high contrast, "
                + "on a plain single-color background that fills the whole square. "
                + "No text, no letters, no border, no frame, no rounded corners, no drop shadow, no mockup.");
        return sb.toString();
    }

    /** Address of a keyless Pollinations picture for a prompt. */
    public static String pollinationsUrl(String prompt, long seed) {
        return "https://image.pollinations.ai/prompt/" + PluginCatalog.enc(prompt)
                + "?width=" + SOURCE_SIZE + "&height=" + SOURCE_SIZE
                + "&nologo=true&private=true&model=flux&seed=" + Math.abs(seed % 1000000007L)
                + "&referrer=heroesgpt";
    }

    /** JSON body of an OpenAI image request (DALL-E 3, base64 answer). */
    public static String openAiBody(String prompt) {
        return MiniJson.write(MiniJson.object(
                "model", "dall-e-3", "prompt", prompt, "n", 1L,
                "size", SOURCE_SIZE + "x" + SOURCE_SIZE, "response_format", "b64_json"));
    }

    /** JSON body of a Gemini image request. */
    public static String geminiBody(String prompt) {
        List<Object> parts = new ArrayList<>();
        parts.add(MiniJson.object("text", prompt));
        List<Object> contents = new ArrayList<>();
        contents.add(MiniJson.object("parts", parts));
        List<Object> modes = new ArrayList<>();
        modes.add("TEXT");
        modes.add("IMAGE");
        return MiniJson.write(MiniJson.object(
                "contents", contents,
                "generationConfig", MiniJson.object("responseModalities", modes)));
    }

    /** The base64 picture inside an OpenAI or Gemini answer; "" when the answer has none. */
    public static String imageBase64(String json) {
        try {
            Object root = MiniJson.parse(json);
            Object openAi = MiniJson.path(root, "data.0.b64_json");
            if (openAi instanceof String && !((String) openAi).isEmpty()) return (String) openAi;
            List<Object> parts = MiniJson.asArray(MiniJson.path(root, "candidates.0.content.parts"));
            if (parts != null) {
                for (Object p : parts) {
                    Map<String, Object> po = MiniJson.asObject(p);
                    if (po == null) continue;
                    Map<String, Object> inline = MiniJson.obj(po, "inlineData");
                    if (inline == null) inline = MiniJson.obj(po, "inline_data");
                    String data = MiniJson.str(inline, "data");
                    if (!data.isEmpty()) return data;
                }
            }
        } catch (RuntimeException ignored) {
            // Not JSON.
        }
        return "";
    }

    /** True when the bytes start like a PNG, JPEG, WebP or GIF file. */
    public static boolean looksLikeImage(byte[] b) {
        if (b == null || b.length < 12) return false;
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return true;
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8) return true;
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E') return true;
        return b[0] == 'G' && b[1] == 'I' && b[2] == 'F';
    }

    // ------------------------------------------------------------------ pixel work (ARGB ints)

    private static int a(int c) { return (c >>> 24) & 0xFF; }
    private static int r(int c) { return (c >> 16) & 0xFF; }
    private static int g(int c) { return (c >> 8) & 0xFF; }
    private static int b(int c) { return c & 0xFF; }

    /** Squared distance of two opaque colours in RGB. */
    static int distance(int c1, int c2) {
        int dr = r(c1) - r(c2), dg = g(c1) - g(c2), db = b(c1) - b(c2);
        return dr * dr + dg * dg + db * db;
    }

    /**
     * The colour of the picture's border: the average of the most common coarse colour along
     * the four edges. This is the flat background the prompt asked for.
     */
    public static int edgeColor(int[] px, int w, int h) {
        if (px == null || w <= 0 || h <= 0 || px.length < w * h) return 0xFF202124;
        Map<Integer, int[]> buckets = new LinkedHashMap<>();
        int step = Math.max(1, Math.max(w, h) / 256);
        for (int x = 0; x < w; x += step) {
            count(buckets, px[x]);
            count(buckets, px[(h - 1) * w + x]);
        }
        for (int y = 0; y < h; y += step) {
            count(buckets, px[y * w]);
            count(buckets, px[y * w + w - 1]);
        }
        int[] best = null;
        for (int[] v : buckets.values()) if (best == null || v[0] > best[0]) best = v;
        if (best == null || best[0] == 0) return 0xFF202124;
        return 0xFF000000 | ((best[1] / best[0]) << 16) | ((best[2] / best[0]) << 8) | (best[3] / best[0]);
    }

    private static void count(Map<Integer, int[]> buckets, int c) {
        if (a(c) < 128) return;
        int key = ((r(c) >> 4) << 8) | ((g(c) >> 4) << 4) | (b(c) >> 4);
        int[] v = buckets.get(key);
        if (v == null) {
            v = new int[4];
            buckets.put(key, v);
        }
        v[0]++;
        v[1] += r(c);
        v[2] += g(c);
        v[3] += b(c);
    }

    /**
     * Makes the background transparent in place: every pixel reachable from the border through
     * pixels close to {@code background} is cleared, and the rim of what remains is softened.
     * Colour islands inside the subject that happen to match the background are kept, because
     * they are not connected to the border.
     *
     * @param tolerance largest RGB distance (0–441) still counted as background
     * @return share of the picture that was cleared, 0–1
     */
    public static float removeBackground(int[] px, int w, int h, int background, int tolerance) {
        if (px == null || w <= 0 || h <= 0 || px.length < w * h) return 0f;
        final int limit = tolerance * tolerance;
        boolean[] seen = new boolean[w * h];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int x = 0; x < w; x++) {
            push(queue, seen, px, x, background, limit);
            push(queue, seen, px, (h - 1) * w + x, background, limit);
        }
        for (int y = 0; y < h; y++) {
            push(queue, seen, px, y * w, background, limit);
            push(queue, seen, px, y * w + w - 1, background, limit);
        }
        int cleared = 0;
        while (!queue.isEmpty()) {
            int i = queue.poll();
            cleared++;
            int x = i % w, y = i / w;
            if (x > 0) push(queue, seen, px, i - 1, background, limit);
            if (x < w - 1) push(queue, seen, px, i + 1, background, limit);
            if (y > 0) push(queue, seen, px, i - w, background, limit);
            if (y < h - 1) push(queue, seen, px, i + w, background, limit);
        }
        // Clear, then soften the rim: a kept pixel next to a cleared one fades by how close its
        // colour is to the background, which hides the halo of anti-aliased edges.
        int soft = Math.max(limit * 4, 1);
        for (int i = 0; i < w * h; i++) {
            if (seen[i]) { px[i] = 0; continue; }
            int x = i % w, y = i / w;
            boolean rim = (x > 0 && seen[i - 1]) || (x < w - 1 && seen[i + 1])
                    || (y > 0 && seen[i - w]) || (y < h - 1 && seen[i + w]);
            if (!rim) continue;
            int d = distance(px[i], background);
            if (d < soft) {
                int alpha = Math.max(40, Math.min(255, (int) (255L * d / soft)));
                px[i] = (Math.min(a(px[i]), alpha) << 24) | (px[i] & 0x00FFFFFF);
            }
        }
        return cleared / (float) (w * h);
    }

    private static void push(ArrayDeque<Integer> queue, boolean[] seen, int[] px, int i, int background, int limit) {
        if (seen[i]) return;
        int c = px[i];
        if (a(c) >= 128 && distance(c, background) > limit) return;
        seen[i] = true;
        queue.add(i);
    }

    /**
     * Whether a cleared picture is a usable foreground: enough was removed to show a subject,
     * and enough is left to be one.
     */
    public static boolean goodCutout(float clearedShare) {
        return clearedShare >= 0.12f && clearedShare <= 0.93f;
    }

    /** Bounding box {left, top, right, bottom} (exclusive right/bottom) of the visible pixels; null when none. */
    public static int[] bounds(int[] px, int w, int h) {
        int l = w, t = h, rr = -1, bb = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (a(px[y * w + x]) > 24) {
                    if (x < l) l = x;
                    if (x > rr) rr = x;
                    if (y < t) t = y;
                    if (y > bb) bb = y;
                }
            }
        }
        return rr < 0 ? null : new int[]{l, t, rr + 1, bb + 1};
    }

    /** The monochrome layer of a foreground: the same shape in opaque white. */
    public static int[] monochrome(int[] foreground) {
        int[] out = new int[foreground.length];
        for (int i = 0; i < foreground.length; i++) {
            int alpha = a(foreground[i]);
            out[i] = alpha == 0 ? 0 : (alpha << 24) | 0x00FFFFFF;
        }
        return out;
    }

    /**
     * A monochrome layer for a picture whose background could not be removed: the pixels that
     * differ most from the background colour become the shape.
     */
    public static int[] monochromeByContrast(int[] px, int background) {
        int[] out = new int[px.length];
        int max = 1;
        for (int c : px) max = Math.max(max, distance(c, background));
        for (int i = 0; i < px.length; i++) {
            if (a(px[i]) < 24) continue;
            int d = distance(px[i], background);
            int alpha = (int) Math.min(255, 510L * d / max);
            if (alpha > 60) out[i] = (alpha << 24) | 0x00FFFFFF;
        }
        return out;
    }

    /** Whether a colour is dark, by perceived luminance. */
    public static boolean isDark(int color) {
        return (299 * r(color) + 587 * g(color) + 114 * b(color)) / 1000 < 140;
    }

    /** A second colour for the background gradient: the same hue, a little darker or lighter. */
    public static int shade(int color, float factor) {
        int rr = Math.max(0, Math.min(255, Math.round(r(color) * factor)));
        int gg = Math.max(0, Math.min(255, Math.round(g(color) * factor)));
        int bb = Math.max(0, Math.min(255, Math.round(b(color) * factor)));
        return 0xFF000000 | (rr << 16) | (gg << 8) | bb;
    }

    /** Two colours for the icon drawn on the phone when no image service answers, picked from the name. */
    public static int[] fallbackColors(String appName) {
        int[][] palette = {
                {0xFF6C5CE7, 0xFF3B2FB8}, {0xFF00B894, 0xFF00796B}, {0xFFE17055, 0xFFB03A2E},
                {0xFF0984E3, 0xFF0652DD}, {0xFFE84393, 0xFFA61E6E}, {0xFFFDAA33, 0xFFE67E22},
                {0xFF00CEC9, 0xFF0A8F8C}, {0xFF636E72, 0xFF2D3436}
        };
        int hash = (appName == null ? "" : appName.trim().toLowerCase(Locale.ROOT)).hashCode();
        return palette[Math.abs(hash % palette.length)];
    }

    /** The one or two characters drawn on the fallback icon. */
    public static String initials(String appName) {
        String s = appName == null ? "" : appName.trim();
        if (s.isEmpty()) return "A";
        String[] words = s.split("[\\s_\\-.]+");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) continue;
            int cp = word.codePointAt(0);
            if (!Character.isLetterOrDigit(cp)) continue;
            sb.appendCodePoint(Character.toUpperCase(cp));
            if (sb.codePointCount(0, sb.length()) == 2) break;
        }
        return sb.length() == 0 ? "A" : sb.toString();
    }
}
