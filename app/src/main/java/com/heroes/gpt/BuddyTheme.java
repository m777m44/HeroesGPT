package com.heroes.gpt;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;

/**
 * Multi-source dynamic theme, shape & motion engine for HEROESGPT v13.
 * Unifies signature themes from all integrated sources:
 * HEROES Android, HEROES Studio, NEXUS, PROJECT OMEGA, OpenCode Zen,
 * AndroidHarness / wterm Matrix, Warm Sandstone, and Live Aurora Prism.
 * Supports Dark / Light / System mode, 14+ presets, 4 dark surfaces,
 * 4 card shapes (rounded, pill, sharp, glass), 4 animated backgrounds,
 * and 3 animation speeds — 100% backwards-compatible with v12 callers.
 */
public final class BuddyTheme {
    private static final String PREFS = "heroes_buddy_theme";
    private static final String KEY_MODE = "mode";           // dark | light | system
    private static final String KEY_ACCENT = "accent";       // 0..5 legacy accent index
    private static final String KEY_SURFACE = "surface";     // deep | warm | neutral | black
    private static final String KEY_PRESET = "preset_id";    // Preset id
    private static final String KEY_SHAPE = "card_shape";    // rounded | pill | sharp | glass
    private static final String KEY_BG_ANIM = "bg_anim";     // aurora | orbs | grid | off
    private static final String KEY_MOTION = "motion_speed"; // smooth | snappy | off

    /** Visual preset representing a curated color identity from integrated sources. */
    public static final class Preset {
        public final String id;
        public final String name;
        public final String nameAr;
        public final String sourceTag;
        public final String defaultMode; // dark | light
        public final int accent1;
        public final int accent2;
        public final int accent3;
        public final int darkBg;
        public final int darkSurface;
        public final int darkSurface2;
        public final int darkBorder;
        public final int lightBg;
        public final int lightSurface;
        public final boolean liveChroma;

        Preset(String id, String name, String nameAr, String sourceTag, String defaultMode,
               int accent1, int accent2, int accent3,
               int darkBg, int darkSurface, int darkSurface2, int darkBorder,
               int lightBg, int lightSurface, boolean liveChroma) {
            this.id = id;
            this.name = name;
            this.nameAr = nameAr;
            this.sourceTag = sourceTag;
            this.defaultMode = defaultMode;
            this.accent1 = accent1;
            this.accent2 = accent2;
            this.accent3 = accent3;
            this.darkBg = darkBg;
            this.darkSurface = darkSurface;
            this.darkSurface2 = darkSurface2;
            this.darkBorder = darkBorder;
            this.lightBg = lightBg;
            this.lightSurface = lightSurface;
            this.liveChroma = liveChroma;
        }
    }

    private static final Preset[] BASE_PRESETS = {
            new Preset("buddy_coral", "Coral Glow", "مرجاني دافئ", "Buddy", "dark",
                    0xFFD77757, 0xFFF2A65A, 0xFF4F8BFF,
                    0xFF07070B, 0xFF111218, 0xFF1A1B24, 0xFF2A2C39,
                    0xFFF6F2EC, 0xFFFFFFFF, false),
            new Preset("aurora_prism", "Aurora Prism", "شفق متحرك", "Live Chroma", "dark",
                    0xFF6366F1, 0xFFEC4899, 0xFF06B6D4,
                    0xFF060711, 0xFF101222, 0xFF181C33, 0xFF2B3154,
                    0xFFF3F4FC, 0xFFFFFFFF, true),
            new Preset("buddy_ocean", "Ocean Pulse", "أزرق محيطي", "Buddy", "dark",
                    0xFF4F8BFF, 0xFF38BDF8, 0xFF818CF8,
                    0xFF060A13, 0xFF0F1524, 0xFF172136, 0xFF253453,
                    0xFFF1F5FB, 0xFFFFFFFF, false),
            new Preset("nexus_indigo", "HEROES Midnight", "هيروز ليلي", "HEROES", "dark",
                    0xFF6366F1, 0xFF22D3EE, 0xFFA855F7,
                    0xFF050816, 0xFF0E1329, 0xFF171E3D, 0xFF283362,
                    0xFFEEF2FF, 0xFFFFFFFF, false),
            new Preset("omega_synth", "HEROES Synth", "هيروز نيون", "HEROES", "dark",
                    0xFFEC4899, 0xFF8B5CF6, 0xFF06B6D4,
                    0xFF0B0516, 0xFF160D29, 0xFF22153D, 0xFF3A2461,
                    0xFFFDF2F8, 0xFFFFFFFF, false),
            new Preset("studio_crimson", "Crimson Cyber", "قرمزي سيبراني", "HEROES Studio", "dark",
                    0xFFEF4444, 0xFFF97316, 0xFFFB7185,
                    0xFF0A0608, 0xFF160E12, 0xFF23161C, 0xFF3A242D,
                    0xFFFEF2F2, 0xFFFFFFFF, false),
            new Preset("studio_slate", "Studio Graphite", "غرافيت احترافي", "HEROES Studio", "dark",
                    0xFF60A5FA, 0xFFE5E7EB, 0xFF34D399,
                    0xFF0B0D10, 0xFF15181E, 0xFF1F242D, 0xFF2E3542,
                    0xFFF7F7F5, 0xFFFFFFFF, false),
            new Preset("studio_paper", "Clean Paper", "ورقي فاتح", "HEROES Studio", "light",
                    0xFFD77757, 0xFF4F8BFF, 0xFF1F8A5B,
                    0xFF121110, 0xFF1D1B19, 0xFF2A2724, 0xFF38332E,
                    0xFFF7F7F5, 0xFFFFFFFF, false),
            new Preset("matrix_emerald", "Matrix Terminal", "ماتريكس أخضر", "Harness / CLI", "dark",
                    0xFF00E58B, 0xFF10B981, 0xFF34D399,
                    0xFF030B06, 0xFF09170F, 0xFF10261A, 0xFF1C3F2B,
                    0xFFECFDF5, 0xFFFFFFFF, false),
            new Preset("opencode_oled", "OpenCode OLED", "أسود OLED نقي", "OpenCode", "dark",
                    0xFF38BDF8, 0xFFA78BFA, 0xFF2DD4BF,
                    0xFF000000, 0xFF0C0D10, 0xFF16181E, 0xFF262A34,
                    0xFFF8FAFC, 0xFFFFFFFF, false),
            new Preset("buddy_mint", "Mint Breeze", "نعناعي هادئ", "Buddy", "dark",
                    0xFF3FB98A, 0xFF2DD4BF, 0xFF60A5FA,
                    0xFF050D0B, 0xFF0E1B17, 0xFF162923, 0xFF244038,
                    0xFFF0FDF9, 0xFFFFFFFF, false),
            new Preset("buddy_violet", "Violet Pulse", "بنفسجي مشع", "Buddy", "dark",
                    0xFF9A7CFF, 0xFFC084FC, 0xFFF472B6,
                    0xFF090714, 0xFF141026, 0xFF1F193A, 0xFF33295C,
                    0xFFF5F3FF, 0xFFFFFFFF, false),
            new Preset("buddy_rose", "Rose Velvet", "وردي مخملي", "Buddy", "dark",
                    0xFFE5678F, 0xFFFB7185, 0xFFC084FC,
                    0xFF11070C, 0xFF1E0F17, 0xFF2C1722, 0xFF452436,
                    0xFFFFF1F2, 0xFFFFFFFF, false),
            new Preset("buddy_amber", "Amber Gold", "ذهبي كهرماني", "Buddy", "dark",
                    0xFFE0A43A, 0xFFF59E0B, 0xFFD77757,
                    0xFF0E0B05, 0xFF1B150B, 0xFF281F10, 0xFF40321A,
                    0xFFFFFBEB, 0xFFFFFFFF, false),
            new Preset("sandstone_warm", "Warm Sandstone", "رملي كلاسيكي", "Claude Warm", "dark",
                    0xFFD97757, 0xFFC29B61, 0xFF7FA99B,
                    0xFF161412, 0xFF211E1B, 0xFF2D2925, 0xFF403A34,
                    0xFFF5F0E6, 0xFFFFFDF9, false),
            new Preset("cyber_gold", "Royal Obsidian", "أوبسيديان ملكي", "HEROES Vault", "dark",
                    0xFFFBBF24, 0xFF818CF8, 0xFF38BDF8,
                    0xFF07080E, 0xFF111320, 0xFF1A1D30, 0xFF2E3350,
                    0xFFFEFCE8, 0xFFFFFFFF, false),
            // 8 new presets integrated from Mahdi-Editor (MIT) & Antigravity
            new Preset("dracula_pro", "Dracula Pro", "دراكولا برو", "Mahdi Editor", "dark",
                    0xFFBD93F9, 0xFFFF79C6, 0xFF50FA7B,
                    0xFF1E1F29, 0xFF282A36, 0xFF343746, 0xFF44475A,
                    0xFFF8F8F2, 0xFFFFFFFF, false),
            new Preset("tokyo_night", "Tokyo Night", "ليل طوكيو", "Mahdi Editor", "dark",
                    0xFF7AA2F7, 0xFFBB9AF7, 0xFF7DCFFF,
                    0xFF16161E, 0xFF1A1B26, 0xFF24283B, 0xFF3B4261,
                    0xFFD5D6DB, 0xFFF1F2F6, false),
            new Preset("catppuccin_mocha", "Catppuccin Mocha", "موكا هادئ", "Mahdi Editor", "dark",
                    0xFFCBA6F7, 0xFFF5C2E7, 0xFF94E2D5,
                    0xFF11111B, 0xFF1E1E2E, 0xFF313244, 0xFF45475A,
                    0xFFEFF1F5, 0xFFFFFFFF, false),
            new Preset("nord_frost", "Nord Frost", "جليد الشمال", "Mahdi Editor", "dark",
                    0xFF88C0D0, 0xFF81A1C1, 0xFFA3BE8C,
                    0xFF242933, 0xFF2E3440, 0xFF3B4252, 0xFF4C566A,
                    0xFFECEFF4, 0xFFFFFFFF, false),
            new Preset("gruvbox_warm", "Gruvbox Retro", "جروفبوكس دافئ", "Mahdi Editor", "dark",
                    0xFFFE8019, 0xFFFABD2F, 0xFFB8BB26,
                    0xFF1D2021, 0xFF282828, 0xFF3C3836, 0xFF504945,
                    0xFFFBF1C7, 0xFFFFFBEA, false),
            new Preset("monokai_vivid", "Monokai Vivid", "مونوكاي حيوي", "Mahdi Editor", "dark",
                    0xFFF92672, 0xFFA6E22E, 0xFF66D9EF,
                    0xFF1B1C16, 0xFF272822, 0xFF383830, 0xFF49483E,
                    0xFFFAFAFA, 0xFFFFFFFF, false),
            new Preset("one_dark_pro", "One Dark Pro", "ون دارك برو", "Antigravity", "dark",
                    0xFF61AFEF, 0xFFC678DD, 0xFF98C379,
                    0xFF1E222A, 0xFF282C34, 0xFF323842, 0xFF434B59,
                    0xFFFAFAFA, 0xFFFFFFFF, false),
            new Preset("mahdi_heroes_gold", "HEROES Agents Gold", "هيروز إيجنتس ذهبي", "HEROES v15", "dark",
                    0xFF38BDF8, 0xFFFBBF24, 0xFF10B981,
                    0xFF040712, 0xFF0C1224, 0xFF151F38, 0xFF263558,
                    0xFFF0F9FF, 0xFFFFFFFF, true)
    };

    /**
     * v28: every theme of the gallery — the hand-made presets first, then the generated
     * "All Source Themes" families of {@link ThemeCatalog}.
     */
    public static final Preset[] PRESETS = buildPresets();

    private static Preset[] buildPresets() {
        java.util.List<Preset> all = new java.util.ArrayList<>(java.util.Arrays.asList(BASE_PRESETS));
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (Preset p : BASE_PRESETS) ids.add(p.id);
        for (ThemeCatalog.Spec t : ThemeCatalog.all()) {
            if (!ids.add(t.id)) continue;
            all.add(new Preset(t.id, t.name, t.nameAr, t.source, t.mode,
                    t.accent1, t.accent2, t.accent3,
                    t.darkBg, t.darkSurface, t.darkSurface2, t.darkBorder,
                    t.lightBg, t.lightSurface, false));
        }
        return all.toArray(new Preset[0]);
    }

    private static volatile Preset cachedPreset;


    // Legacy 6-swatch array preserved for BuddyControlActivity
    public static final int[] ACCENTS = {
            0xFFD77757, // 0 Coral
            0xFF4F8BFF, // 1 Ocean
            0xFF3FB98A, // 2 Mint
            0xFF9A7CFF, // 3 Violet
            0xFFE5678F, // 4 Rose
            0xFFE0A43A  // 5 Amber
    };

    public static final String[] ACCENT_NAMES = {
            "Coral", "Ocean", "Mint", "Violet", "Rose", "Amber"
    };

    private static final String[] LEGACY_PRESET_MAP = {
            "buddy_coral", "buddy_ocean", "buddy_mint",
            "buddy_violet", "buddy_rose", "buddy_amber"
    };

    public static final String[] SURFACES = {"deep", "warm", "neutral", "black"};
    public static final String[] SURFACE_NAMES = {"Deep", "Warm", "Neutral", "Black"};

    public static final String[] SHAPES = {"rounded", "pill", "sharp", "glass"};
    public static final String[] SHAPE_NAMES = {"Rounded", "Soft Pill", "Tech Sharp", "Frosted Glass"};

    public static final String[] BG_ANIMS = {"aurora", "orbs", "grid", "off"};
    public static final String[] BG_ANIM_NAMES = {"Aurora", "Orbs", "Cyber Grid", "Solid"};

    public static final String[] MOTIONS = {"smooth", "snappy", "off"};
    public static final String[] MOTION_NAMES = {"Smooth 60fps", "Snappy", "Reduced"};

    private static Typeface geistSans;
    private static Typeface geistMono;
    private static Typeface tajawalMed;
    private static Typeface tajawalBold;

    private BuddyTheme() {}

    public static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static Preset getPreset(Context c) {
        String id = prefs(c).getString(KEY_PRESET, null);
        if (id != null) {
            Preset hit = cachedPreset;
            if (hit != null && hit.id.equals(id)) return hit;
            for (Preset p : PRESETS) {
                if (p.id.equals(id)) { cachedPreset = p; return p; }
            }
        }
        int legacy = prefs(c).getInt(KEY_ACCENT, 0);
        String fallback = (legacy >= 0 && legacy < LEGACY_PRESET_MAP.length)
                ? LEGACY_PRESET_MAP[legacy] : "buddy_coral";
        for (Preset p : PRESETS) if (p.id.equals(fallback)) return p;
        return PRESETS[0];
    }

    public static void setPreset(Context c, String presetId) {
        Preset chosen = PRESETS[0];
        for (Preset p : PRESETS) {
            if (p.id.equals(presetId)) { chosen = p; break; }
        }
        SharedPreferences.Editor ed = prefs(c).edit();
        ed.putString(KEY_PRESET, chosen.id);
        ed.putString(KEY_MODE, chosen.defaultMode);
        if ("opencode_oled".equals(chosen.id)) ed.putString(KEY_SURFACE, "black");
        else if ("sandstone_warm".equals(chosen.id) || "studio_paper".equals(chosen.id))
            ed.putString(KEY_SURFACE, "warm");
        else ed.putString(KEY_SURFACE, "deep");
        for (int i = 0; i < LEGACY_PRESET_MAP.length; i++) {
            if (LEGACY_PRESET_MAP[i].equals(chosen.id)) {
                ed.putInt(KEY_ACCENT, i);
                break;
            }
        }
        ed.apply();
    }

    public static String getMode(Context c) {
        return prefs(c).getString(KEY_MODE, "dark");
    }

    public static void setMode(Context c, String mode) {
        prefs(c).edit().putString(KEY_MODE, mode).apply();
    }

    public static int getAccentIndex(Context c) {
        int idx = prefs(c).getInt(KEY_ACCENT, 0);
        return (idx >= 0 && idx < ACCENTS.length) ? idx : 0;
    }

    public static void setAccentIndex(Context c, int idx) {
        if (idx < 0 || idx >= ACCENTS.length) idx = 0;
        prefs(c).edit()
                .putInt(KEY_ACCENT, idx)
                .putString(KEY_PRESET, LEGACY_PRESET_MAP[idx])
                .apply();
    }

    /** v28: the Surface option was removed; surfaces come from the theme. */
    public static String getSurface(Context c) {
        return "deep";
    }

    public static void setSurface(Context c, String surface) {
        prefs(c).edit().putString(KEY_SURFACE, surface).apply();
    }

    /** v28: the Card Style option was removed; cards are always rounded. */
    public static String getShape(Context c) {
        return "rounded";
    }

    public static void setShape(Context c, String shape) {
        prefs(c).edit().putString(KEY_SHAPE, shape).apply();
    }

    /** v28: the Animated Backdrop option was removed; the backdrop is always the 3D bubble field. */
    public static String getBgAnim(Context c) {
        return "aurora";
    }

    public static void setBgAnim(Context c, String anim) {
        prefs(c).edit().putString(KEY_BG_ANIM, anim).apply();
    }

    /** v28: the Motion option was removed; motion is always smooth. */
    public static String getMotion(Context c) {
        return "smooth";
    }

    public static void setMotion(Context c, String motion) {
        prefs(c).edit().putString(KEY_MOTION, motion).apply();
    }

    public static long animMs(Context c, long baseMs) {
        String m = getMotion(c);
        if ("off".equals(m)) return 0L;
        if ("snappy".equals(m)) return Math.max(80L, (long) (baseMs * 0.58f));
        return baseMs;
    }

    public static int cardRadiusDp(Context c) {
        switch (getShape(c)) {
            case "pill": return 26;
            case "sharp": return 10;
            case "glass": return 22;
            default: return 20;
        }
    }

    public static int pillRadiusDp(Context c) {
        return "sharp".equals(getShape(c)) ? 9 : 99;
    }

    public static boolean isGlass(Context c) {
        return "glass".equals(getShape(c));
    }

    public static boolean isLight(Context c) {
        String m = getMode(c);
        if ("light".equals(m)) return true;
        if ("dark".equals(m)) return false;
        int ui = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return ui == Configuration.UI_MODE_NIGHT_NO;
    }

    public static int accent(Context c) {
        return getPreset(c).accent1;
    }

    public static int accent2(Context c) {
        return getPreset(c).accent2;
    }

    public static int accent3(Context c) {
        return getPreset(c).accent3;
    }

    public static int shiftHue(int color, float degrees) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[0] = (hsv[0] + degrees) % 360f;
        if (hsv[0] < 0) hsv[0] += 360f;
        return Color.HSVToColor(Color.alpha(color), hsv);
    }

    public static int approveBlue(Context c) {
        Preset p = getPreset(c);
        return "buddy_coral".equals(p.id) ? 0xFF4F8BFF : p.accent1;
    }

    public static int bg(Context c) {
        Preset p = getPreset(c);
        if (isLight(c)) {
            return "warm".equals(getSurface(c)) ? 0xFFF6F2EC : p.lightBg;
        }
        switch (getSurface(c)) {
            case "warm": return 0xFF121110;
            case "neutral": return 0xFF121212;
            case "black": return 0xFF000000;
            default: return p.darkBg;
        }
    }

    public static int surface(Context c) {
        Preset p = getPreset(c);
        int base;
        if (isLight(c)) {
            base = p.lightSurface;
        } else {
            switch (getSurface(c)) {
                case "warm": base = 0xFF1D1B19; break;
                case "neutral": base = 0xFF1D1D1C; break;
                case "black": base = 0xFF0E0F12; break;
                default: base = p.darkSurface; break;
            }
        }
        // Glass surfaces sit on top of scrolling text without a blur pass, so they must stay
        // opaque enough that the content underneath never competes with what is on them.
        return isGlass(c) ? withAlpha(base, isLight(c) ? 240 : 232) : base;
    }

    public static int surfaceSolid(Context c) {
        Preset p = getPreset(c);
        if (isLight(c)) return p.lightSurface;
        switch (getSurface(c)) {
            case "warm": return 0xFF1D1B19;
            case "neutral": return 0xFF1D1D1C;
            case "black": return 0xFF0C0D10;
            default: return p.darkSurface;
        }
    }

    public static int surface2(Context c) {
        Preset p = getPreset(c);
        int base;
        if (isLight(c)) {
            base = blend(p.lightBg, 0xFF000000, 0.06f);
        } else {
            switch (getSurface(c)) {
                case "warm": base = 0xFF2A2724; break;
                case "neutral": base = 0xFF2A2A29; break;
                case "black": base = 0xFF18191E; break;
                default: base = p.darkSurface2; break;
            }
        }
        return isGlass(c) ? withAlpha(base, isLight(c) ? 234 : 224) : base;
    }

    public static int border(Context c) {
        Preset p = getPreset(c);
        if (isGlass(c)) {
            return withAlpha(isLight(c) ? p.accent1 : blend(p.accent1, 0xFFFFFFFF, 0.35f),
                    isLight(c) ? 68 : 74);
        }
        if (isLight(c)) return 0xFFD6D3CD;
        switch (getSurface(c)) {
            case "warm": return 0xFF35312D;
            case "neutral": return 0xFF333332;
            case "black": return 0xFF252730;
            default: return p.darkBorder;
        }
    }

    public static int text(Context c) {
        return isLight(c) ? 0xFF161618 : 0xFFF3F0EA;
    }

    public static int textDim(Context c) {
        return isLight(c) ? 0xFF555350 : 0xFFA9A6A0;
    }

    public static int textFaint(Context c) {
        return isLight(c) ? 0xFF837F79 : 0xFF706F6C;
    }

    public static int userBubble(Context c) {
        if (isLight(c)) return blend(accent(c), 0xFFFFFFFF, 0.82f);
        return blend(accent(c), surfaceSolid(c), 0.74f);
    }

    public static int ok(Context c) {
        return isLight(c) ? 0xFF1F8A5B : 0xFF5CC08A;
    }

    public static int danger(Context c) {
        return isLight(c) ? 0xFFC83E37 : 0xFFF07267;
    }

    public static int blend(int a, int b, float ratioB) {
        float ratioA = 1f - ratioB;
        int r = (int) (Color.red(a) * ratioA + Color.red(b) * ratioB);
        int g = (int) (Color.green(a) * ratioA + Color.green(b) * ratioB);
        int bl = (int) (Color.blue(a) * ratioA + Color.blue(b) * ratioB);
        return Color.rgb(r, g, bl);
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static String toHex(int color) {
        return String.format("#%06X", (0xFFFFFF & color));
    }

    public static GradientDrawable round(int fill, int stroke, int radiusPx, int strokePx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        if (strokePx > 0 && stroke != 0) d.setStroke(strokePx, stroke);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static GradientDrawable gradientRound(int startColor, int endColor,
                                                 int stroke, int radiusPx, int strokePx) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{startColor, endColor});
        if (strokePx > 0 && stroke != 0) d.setStroke(strokePx, stroke);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static int dp(Context c, float dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    public static Typeface sans(Context c) {
        if (tajawalMed == null) {
            try {
                tajawalMed = Typeface.createFromAsset(c.getAssets(), "fonts/Tajawal-Medium.ttf");
            } catch (Throwable ignored) {}
        }
        if (tajawalMed != null) return tajawalMed;
        if (geistSans == null) {
            try {
                geistSans = Typeface.createFromAsset(c.getAssets(), "fonts/Geist.ttf");
            } catch (Throwable t) {
                geistSans = Typeface.SANS_SERIF;
            }
        }
        return geistSans;
    }

    public static Typeface sansBold(Context c) {
        if (tajawalBold == null) {
            try {
                tajawalBold = Typeface.createFromAsset(c.getAssets(), "fonts/Tajawal-Bold.ttf");
            } catch (Throwable t) {
                tajawalBold = sans(c);
            }
        }
        return tajawalBold;
    }

    /** Crisp one-shot tactile spring press feedback (never loops — safe for UiAutomator idle). */
    public static void attachBounce(View v) {
        attachInteractive(v, 0.95f);
    }

    /**
     * Premium one-shot tap + hover micro-interaction helper (v17.0.0):
     * - Press: silky scale down + subtle alpha/elevation tuck (75ms)
     * - Release: gentle spring overshoot snap back (165ms)
     * - Pointer hover (mouse/stylus/DeX/Chromebook): smooth 1.028x float + elevation lift
     * Never runs an infinite animator so UiAutomator idle & battery stay pristine.
     */
    public static void attachInteractive(View v) {
        attachInteractive(v, 0.955f);
    }

    public static void attachInteractive(View v, final float pressScale) {
        if (v == null) return;
        final float baseElev = v.getElevation();
        final float liftPx = 3f * v.getResources().getDisplayMetrics().density;
        final android.view.animation.OvershootInterpolator spring =
                new android.view.animation.OvershootInterpolator(1.35f);
        v.setOnTouchListener((view, ev) -> {
            int act = ev.getActionMasked();
            if (act == android.view.MotionEvent.ACTION_DOWN) {
                view.animate().cancel();
                view.animate()
                        .scaleX(pressScale)
                        .scaleY(pressScale)
                        .alpha(0.90f)
                        .translationZ(Math.max(0f, baseElev * 0.25f))
                        .setDuration(75L)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .start();
            } else if (act == android.view.MotionEvent.ACTION_UP
                    || act == android.view.MotionEvent.ACTION_CANCEL) {
                view.animate().cancel();
                view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .translationZ(0f)
                        .setDuration(170L)
                        .setInterpolator(spring)
                        .start();
            }
            return false;
        });
        v.setOnHoverListener((view, ev) -> {
            int act = ev.getActionMasked();
            if (act == android.view.MotionEvent.ACTION_HOVER_ENTER) {
                view.animate()
                        .scaleX(1.028f)
                        .scaleY(1.028f)
                        .translationZ(liftPx)
                        .setDuration(120L)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .start();
            } else if (act == android.view.MotionEvent.ACTION_HOVER_EXIT) {
                view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .translationZ(0f)
                        .setDuration(140L)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .start();
            }
            return false;
        });
    }

    /** Multi-stop vertical gradient card background with crisp outer rim (v17.0.0 luxury surface). */
    public static android.graphics.drawable.GradientDrawable cardGradient(
            int topColor, int bottomColor, int strokeColor, int radiusPx, int strokePx) {
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{topColor, bottomColor});
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0 && strokeColor != 0) gd.setStroke(strokePx, strokeColor);
        return gd;
    }

    public static Typeface mono(Context c) {
        if (geistMono == null) {
            try {
                geistMono = Typeface.createFromAsset(c.getAssets(), "fonts/GeistMono.ttf");
            } catch (Throwable t) {
                geistMono = Typeface.MONOSPACE;
            }
        }
        return geistMono;
    }

    @SuppressWarnings("deprecation")
    public static void applyWindowBars(Activity a) {
        if (a == null) return;
        Window w = a.getWindow();
        if (w == null) return;
        int bg = bg(a);
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(bg);
        boolean light = isLight(a);
        View decor = w.getDecorView();
        if (decor != null && Build.VERSION.SDK_INT >= 26) {
            int flags = decor.getSystemUiVisibility();
            if (light) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                flags &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            }
            decor.setSystemUiVisibility(flags);
        }
    }
}
