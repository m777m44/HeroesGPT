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
 * Buddy-inspired theme & typography system for HEROESGPT v12 (Heroes All).
 * Supports Dark / Light / System mode, 6 accent swatches (default #D77757 Coral,
 * plus #4F8BFF Ocean, #3FB98A Mint, #9A7CFF Violet, #E5678F Rose, #E0A43A Amber),
 * and 4 dark surfaces (Deep #07070B, Warm #121110, Neutral #121212, True Black #000000).
 */
public final class BuddyTheme {
    private static final String PREFS = "heroes_buddy_theme";
    private static final String KEY_MODE = "mode";         // dark | light | system
    private static final String KEY_ACCENT = "accent";     // 0..5
    private static final String KEY_SURFACE = "surface";   // deep | warm | neutral | black

    public static final int[] ACCENTS = {
            0xFFD77757, // 0 Coral (default spec accent)
            0xFF4F8BFF, // 1 Ocean (screenshot blue accent)
            0xFF3FB98A, // 2 Mint
            0xFF9A7CFF, // 3 Violet
            0xFFE5678F, // 4 Rose
            0xFFE0A43A  // 5 Amber
    };

    public static final String[] ACCENT_NAMES = {
            "Coral", "Ocean", "Mint", "Violet", "Rose", "Amber"
    };

    public static final String[] SURFACES = {"deep", "warm", "neutral", "black"};
    public static final String[] SURFACE_NAMES = {"Deep", "Warm", "Neutral", "Black"};

    private static Typeface geistSans;
    private static Typeface geistMono;

    private BuddyTheme() {}

    public static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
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
        prefs(c).edit().putInt(KEY_ACCENT, idx).apply();
    }

    public static String getSurface(Context c) {
        return prefs(c).getString(KEY_SURFACE, "deep");
    }

    public static void setSurface(Context c, String surface) {
        prefs(c).edit().putString(KEY_SURFACE, surface).apply();
    }

    public static boolean isLight(Context c) {
        String m = getMode(c);
        if ("light".equals(m)) return true;
        if ("dark".equals(m)) return false;
        int ui = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return ui == Configuration.UI_MODE_NIGHT_NO;
    }

    public static int accent(Context c) {
        return ACCENTS[getAccentIndex(c)];
    }

    public static int approveBlue(Context c) {
        int a = accent(c);
        return getAccentIndex(c) == 0 ? 0xFF4F8BFF : a;
    }

    public static int bg(Context c) {
        if (isLight(c)) {
            return "warm".equals(getSurface(c)) ? 0xFFF6F2EC : 0xFFF4F4F6;
        }
        switch (getSurface(c)) {
            case "warm": return 0xFF121110;
            case "neutral": return 0xFF121212;
            case "black": return 0xFF000000;
            default: return 0xFF07070B;
        }
    }

    public static int surface(Context c) {
        if (isLight(c)) return 0xFFFFFFFF;
        switch (getSurface(c)) {
            case "warm": return 0xFF1D1B19;
            case "neutral": return 0xFF1D1D1C;
            case "black": return 0xFF121214;
            default: return 0xFF111218;
        }
    }

    public static int surface2(Context c) {
        if (isLight(c)) return 0xFFECE9E4;
        switch (getSurface(c)) {
            case "warm": return 0xFF2A2724;
            case "neutral": return 0xFF2A2A29;
            case "black": return 0xFF1C1C20;
            default: return 0xFF181A22;
        }
    }

    public static int border(Context c) {
        if (isLight(c)) return 0xFFD9D5CE;
        switch (getSurface(c)) {
            case "warm": return 0xFF35312D;
            case "neutral": return 0xFF333332;
            case "black": return 0xFF26262C;
            default: return 0xFF262934;
        }
    }

    public static int text(Context c) {
        return isLight(c) ? 0xFF181716 : 0xFFF3EFE8;
    }

    public static int textDim(Context c) {
        return isLight(c) ? 0xFF5D5954 : 0xFFA6A29B;
    }

    public static int textFaint(Context c) {
        return isLight(c) ? 0xFF8C867F : 0xFF6D6B67;
    }

    public static int userBubble(Context c) {
        if (isLight(c)) return blend(accent(c), 0xFFFFFFFF, 0.84f);
        return blend(accent(c), surface2(c), 0.78f);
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

    public static GradientDrawable round(int fill, int stroke, int radiusPx, int strokePx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        if (strokePx > 0 && stroke != 0) d.setStroke(strokePx, stroke);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static int dp(Context c, float dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    public static Typeface sans(Context c) {
        if (geistSans == null) {
            try {
                geistSans = Typeface.createFromAsset(c.getAssets(), "fonts/Geist.ttf");
            } catch (Throwable t) {
                geistSans = Typeface.SANS_SERIF;
            }
        }
        return geistSans;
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
