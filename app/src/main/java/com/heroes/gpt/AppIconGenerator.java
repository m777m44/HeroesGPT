package com.heroes.gpt;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * v30 — makes the launcher icon of a project before it is built.
 *
 * <ol>
 *   <li>Asks an image service for one square picture from the app's name and the user's
 *       description: DALL-E 3 when an OpenAI key is saved, Gemini when a Gemini key is saved,
 *       otherwise the keyless Pollinations service. Each one that fails hands over to the
 *       next; when none answers, an icon is drawn on the phone so a build is never blocked.</li>
 *   <li>Separates the picture into the three layers of an Android adaptive icon — foreground,
 *       background, monochrome — and scales them, the legacy icon and the round icon to all
 *       five densities.</li>
 * </ol>
 * The result is a map of resource paths to PNG/XML bytes that {@link ProjectPackager#applyIcon}
 * adds to the project. Call {@link #generate} on a background thread.
 */
public final class AppIconGenerator {

    private AppIconGenerator() { }

    public interface Progress {
        void line(String text);
    }

    /** A finished icon set. */
    public static final class IconSet {
        /** Paths relative to the {@code res} folder → file bytes. */
        public final Map<String, byte[]> res = new LinkedHashMap<>();
        /** The icon as a launcher would show it, 192 px. */
        public Bitmap preview;
        /** Where the picture came from: DALL-E 3, Gemini, Pollinations or "drawn on the phone". */
        public String source = "";
        /** Why an earlier service was skipped; "" when the first choice answered. */
        public String note = "";
        /** True when the subject was separated from its background. */
        public boolean cutout;
    }

    private static final int WORK = 512;

    /** Generates the icon set. Never throws: the last resort is an icon drawn on the phone. */
    public static IconSet generate(Context c, String appName, String description, Progress progress) {
        String prompt = AdaptiveIconSpec.iconPrompt(appName, description);
        StringBuilder skipped = new StringBuilder();
        Bitmap picture = null;
        String source = "";

        String openAiKey = keyFor(c, "api.openai.com");
        if (openAiKey != null) {
            say(progress, "DALL-E 3…");
            try {
                picture = decode(fetchOpenAi(openAiKey, prompt));
                source = "DALL-E 3";
            } catch (Throwable t) {
                skipped.append("DALL-E: ").append(reason(t)).append(". ");
            }
        }
        String geminiKey = picture == null ? keyFor(c, "generativelanguage.googleapis.com") : null;
        if (picture == null && geminiKey != null) {
            say(progress, "Gemini Image…");
            try {
                picture = decode(fetchGemini(geminiKey, prompt));
                source = "Gemini";
            } catch (Throwable t) {
                skipped.append("Gemini: ").append(reason(t)).append(". ");
            }
        }
        if (picture == null) {
            say(progress, "Pollinations…");
            long seed = (appName + "|" + description).hashCode() & 0x7FFFFFFFL;
            for (int attempt = 0; attempt < 2 && picture == null; attempt++) {
                try {
                    picture = decode(fetchPollinations(prompt, seed + attempt));
                    source = "Pollinations";
                } catch (Throwable t) {
                    if (attempt == 1) skipped.append("Pollinations: ").append(reason(t)).append(". ");
                }
            }
        }

        IconSet out;
        if (picture != null) {
            try {
                out = fromPicture(picture, source);
            } catch (Throwable t) {
                skipped.append("layers: ").append(reason(t)).append(". ");
                out = drawn(appName);
            } finally {
                picture.recycle();
            }
        } else {
            out = drawn(appName);
        }
        out.note = skipped.toString().trim();
        return out;
    }

    /** The icon set drawn on the phone: the app's initials on a gradient. */
    public static IconSet drawn(String appName) {
        int[] colors = AdaptiveIconSpec.fallbackColors(appName);
        int m = AdaptiveIconSpec.MASTER_SIZE;
        Bitmap bg = gradient(m, colors[0], colors[1]);
        Bitmap fg = Bitmap.createBitmap(m, m, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(fg);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER);
        String text = AdaptiveIconSpec.initials(appName);
        float zone = m * AdaptiveIconSpec.SAFE_ZONE;
        p.setTextSize(zone * (text.codePointCount(0, text.length()) > 1 ? 0.52f : 0.74f));
        Rect tb = new Rect();
        p.getTextBounds(text, 0, text.length(), tb);
        cv.drawText(text, m / 2f, m / 2f - tb.exactCenterY(), p);

        int[] px = new int[m * m];
        fg.getPixels(px, 0, m, 0, 0, m, m);
        Bitmap mono = Bitmap.createBitmap(AdaptiveIconSpec.monochrome(px), m, m, Bitmap.Config.ARGB_8888);
        IconSet out = assemble(fg, bg, mono);
        out.source = "drawn on the phone";
        out.cutout = true;
        return out;
    }

    /** Builds the icon set from one square picture. */
    public static IconSet fromPicture(Bitmap picture, String source) {
        Bitmap square = centerSquare(picture, WORK);
        int[] px = new int[WORK * WORK];
        square.getPixels(px, 0, WORK, 0, 0, WORK, WORK);
        int edge = AdaptiveIconSpec.edgeColor(px, WORK, WORK);

        int m = AdaptiveIconSpec.MASTER_SIZE;
        float zone = m * AdaptiveIconSpec.SAFE_ZONE;
        Bitmap fg = Bitmap.createBitmap(m, m, Bitmap.Config.ARGB_8888);
        Bitmap mono;
        boolean cutout = false;
        Paint smooth = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        int[] cut = px.clone();
        float cleared = AdaptiveIconSpec.removeBackground(cut, WORK, WORK, edge, 46);
        int[] box = AdaptiveIconSpec.goodCutout(cleared) ? AdaptiveIconSpec.bounds(cut, WORK, WORK) : null;
        if (box != null && box[2] - box[0] > WORK / 8 && box[3] - box[1] > WORK / 8) {
            // The subject alone, fitted into the zone every launcher shape shows.
            cutout = true;
            Bitmap subject = Bitmap.createBitmap(cut, WORK, WORK, Bitmap.Config.ARGB_8888);
            int bw = box[2] - box[0], bh = box[3] - box[1];
            float scale = zone / Math.max(bw, bh);
            RectF dst = new RectF(m / 2f - bw * scale / 2f, m / 2f - bh * scale / 2f,
                    m / 2f + bw * scale / 2f, m / 2f + bh * scale / 2f);
            new Canvas(fg).drawBitmap(subject, new Rect(box[0], box[1], box[2], box[3]), dst, smooth);
            subject.recycle();
            int[] fpx = new int[m * m];
            fg.getPixels(fpx, 0, m, 0, 0, m, m);
            mono = Bitmap.createBitmap(AdaptiveIconSpec.monochrome(fpx), m, m, Bitmap.Config.ARGB_8888);
        } else {
            // A busy picture: keep it whole as a rounded tile on a background of its own border
            // colour, sized so its corners stay inside a round mask.
            float side = m * 60f / 108f;
            RectF dst = new RectF(m / 2f - side / 2f, m / 2f - side / 2f, m / 2f + side / 2f, m / 2f + side / 2f);
            drawRounded(new Canvas(fg), square, dst, side * 0.23f);
            Bitmap contrast = Bitmap.createBitmap(AdaptiveIconSpec.monochromeByContrast(px, edge),
                    WORK, WORK, Bitmap.Config.ARGB_8888);
            mono = Bitmap.createBitmap(m, m, Bitmap.Config.ARGB_8888);
            drawRounded(new Canvas(mono), contrast, dst, side * 0.23f);
            contrast.recycle();
        }
        square.recycle();

        Bitmap bg = gradient(m, AdaptiveIconSpec.shade(edge, AdaptiveIconSpec.isDark(edge) ? 1.18f : 1.0f),
                AdaptiveIconSpec.shade(edge, 0.84f));
        IconSet out = assemble(fg, bg, mono);
        out.source = source;
        out.cutout = cutout;
        return out;
    }

    // ------------------------------------------------------------------ assembling the files

    private static IconSet assemble(Bitmap fg, Bitmap bg, Bitmap mono) {
        IconSet out = new IconSet();
        int m = AdaptiveIconSpec.MASTER_SIZE;
        Paint smooth = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        // What a launcher shows: the middle 72dp of the two layers.
        int window = Math.round(m * 72f / 108f);
        int off = (m - window) / 2;
        Bitmap flat = Bitmap.createBitmap(window, window, Bitmap.Config.ARGB_8888);
        Canvas fc = new Canvas(flat);
        Rect src = new Rect(off, off, off + window, off + window);
        Rect all = new Rect(0, 0, window, window);
        fc.drawBitmap(bg, src, all, smooth);
        fc.drawBitmap(fg, src, all, smooth);

        Bitmap squircle = masked(flat, window * 0.22f);
        Bitmap round = masked(flat, window / 2f);

        for (int d = 0; d < AdaptiveIconSpec.DENSITIES.length; d++) {
            String dir = "mipmap-" + AdaptiveIconSpec.DENSITIES[d] + "/";
            int legacy = AdaptiveIconSpec.legacySize(d);
            int layer = AdaptiveIconSpec.layerSize(d);
            out.res.put(dir + AdaptiveIconSpec.ICON + ".png", png(squircle, legacy));
            out.res.put(dir + AdaptiveIconSpec.ICON_ROUND + ".png", png(round, legacy));
            out.res.put(dir + AdaptiveIconSpec.FOREGROUND + ".png", png(fg, layer));
            out.res.put(dir + AdaptiveIconSpec.BACKGROUND + ".png", png(bg, layer));
            out.res.put(dir + AdaptiveIconSpec.MONOCHROME + ".png", png(mono, layer));
        }
        byte[] xml = AdaptiveIconSpec.adaptiveXml().getBytes(StandardCharsets.UTF_8);
        out.res.put("mipmap-anydpi-v26/" + AdaptiveIconSpec.ICON + ".xml", xml);
        out.res.put("mipmap-anydpi-v26/" + AdaptiveIconSpec.ICON_ROUND + ".xml", xml);

        out.preview = Bitmap.createScaledBitmap(squircle, 192, 192, true);
        flat.recycle();
        if (squircle != out.preview) squircle.recycle();
        round.recycle();
        fg.recycle();
        bg.recycle();
        mono.recycle();
        return out;
    }

    private static byte[] png(Bitmap master, int size) {
        Bitmap scaled = master.getWidth() == size && master.getHeight() == size
                ? master : Bitmap.createScaledBitmap(master, size, size, true);
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        scaled.compress(Bitmap.CompressFormat.PNG, 100, buf);
        if (scaled != master) scaled.recycle();
        return buf.toByteArray();
    }

    private static Bitmap gradient(int size, int top, int bottom) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, size, size, top, bottom, Shader.TileMode.CLAMP));
        new Canvas(b).drawRect(0, 0, size, size, p);
        return b;
    }

    private static Bitmap masked(Bitmap src, float radius) {
        int s = src.getWidth();
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        cv.drawRoundRect(new RectF(0, 0, s, s), radius, radius, p);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        cv.drawBitmap(src, 0, 0, p);
        return out;
    }

    private static void drawRounded(Canvas cv, Bitmap src, RectF dst, float radius) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Path clip = new Path();
        clip.addRoundRect(dst, radius, radius, Path.Direction.CW);
        int save = cv.save();
        cv.clipPath(clip);
        cv.drawBitmap(src, new Rect(0, 0, src.getWidth(), src.getHeight()), dst, p);
        cv.restoreToCount(save);
    }

    private static Bitmap centerSquare(Bitmap src, int size) {
        int side = Math.min(src.getWidth(), src.getHeight());
        int x = (src.getWidth() - side) / 2, y = (src.getHeight() - side) / 2;
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        cv.drawBitmap(src, new Rect(x, y, x + side, y + side), new Rect(0, 0, size, size),
                new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        return out;
    }

    // ------------------------------------------------------------------ image services

    /** The saved key of the first enabled provider whose address contains {@code host}; null when none. */
    private static String keyFor(Context c, String host) {
        try {
            List<Provider> all = Stores.providers(c);
            for (Provider p : all) {
                if (p == null || !p.enabled || p.base == null || p.key == null) continue;
                if (p.base.contains(host) && !p.key.trim().isEmpty()) return p.key.trim();
            }
        } catch (Throwable ignored) { }
        return null;
    }

    private static byte[] fetchOpenAi(String key, String prompt) throws Exception {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Authorization", "Bearer " + key);
        h.put("Content-Type", "application/json");
        HttpKit.Response r = HttpKit.send("POST", "https://api.openai.com/v1/images/generations", h,
                AdaptiveIconSpec.openAiBody(prompt).getBytes(StandardCharsets.UTF_8), 20000, 120000, false);
        if (!r.ok()) throw new Exception(HttpKit.errorText(r));
        String b64 = AdaptiveIconSpec.imageBase64(r.body());
        if (b64.isEmpty()) throw new Exception("the answer held no picture");
        return android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
    }

    private static byte[] fetchGemini(String key, String prompt) throws Exception {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("x-goog-api-key", key);
        h.put("Content-Type", "application/json");
        HttpKit.Response r = HttpKit.send("POST",
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-image:generateContent", h,
                AdaptiveIconSpec.geminiBody(prompt).getBytes(StandardCharsets.UTF_8), 20000, 120000, false);
        if (!r.ok()) throw new Exception(HttpKit.errorText(r));
        String b64 = AdaptiveIconSpec.imageBase64(r.body());
        if (b64.isEmpty()) throw new Exception("the answer held no picture");
        return android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
    }

    private static byte[] fetchPollinations(String prompt, long seed) throws Exception {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Accept", "image/*");
        h.put("Referer", "https://github.com/m777m44/HeroesGPT");
        HttpKit.Response r = HttpKit.send("GET", AdaptiveIconSpec.pollinationsUrl(prompt, seed), h, null,
                20000, 120000, true);
        if (!r.ok()) throw new Exception("HTTP " + r.code);
        if (!AdaptiveIconSpec.looksLikeImage(r.bytes)) throw new Exception("the answer was not a picture");
        return r.bytes;
    }

    private static Bitmap decode(byte[] bytes) throws Exception {
        if (!AdaptiveIconSpec.looksLikeImage(bytes)) throw new Exception("the answer was not a picture");
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        BitmapFactory.Options o = new BitmapFactory.Options();
        int sample = 1;
        while (Math.min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= AdaptiveIconSpec.SOURCE_SIZE) sample *= 2;
        o.inSampleSize = sample;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap b = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        if (b == null || b.getWidth() < 64 || b.getHeight() < 64) throw new Exception("the picture could not be read");
        return b;
    }

    private static String reason(Throwable t) {
        String m = t.getMessage();
        if (m == null || m.isEmpty()) m = t.getClass().getSimpleName();
        return m.length() > 120 ? m.substring(0, 120) + "…" : m;
    }

    private static void say(Progress p, String text) {
        if (p != null) {
            try { p.line(text); } catch (Throwable ignored) { }
        }
    }
}
