package com.heroes.gpt;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.view.View;

import java.util.Locale;

/**
 * HEROESGPT v18.0.0 — Full Instant Bilingual Localization System (Arabic RTL ⇄ English LTR).
 * <p>
 * Persists preference via {@link Stores} under {@code app_lang} ("en" | "ar") and applies
 * locale + layout direction cleanly in-place without losing active chat state or restarting.
 */
public final class AppLocale {

    public static final String LANG_EN = "en";
    public static final String LANG_AR = "ar";
    private static final String PREF_KEY = "app_lang";

    private AppLocale() {}

    /** Returns persisted app language: "ar" or "en" (defaults to "en" for consistent initial layout). */
    public static String get(Context c) {
        if (c == null) return LANG_EN;
        try {
            String saved = Stores.setting(c, PREF_KEY);
            if (LANG_AR.equalsIgnoreCase(saved)) return LANG_AR;
            if (LANG_EN.equalsIgnoreCase(saved)) return LANG_EN;
        } catch (Throwable ignored) {}
        return LANG_EN;
    }

    public static boolean isArabic(Context c) {
        return LANG_AR.equals(get(c));
    }

    public static void set(Context c, String lang) {
        if (c == null) return;
        String clean = LANG_AR.equalsIgnoreCase(lang) ? LANG_AR : LANG_EN;
        Stores.setSetting(c, PREF_KEY, clean);
        applyResources(c, clean);
    }

    public static String toggle(Context c) {
        String next = isArabic(c) ? LANG_EN : LANG_AR;
        set(c, next);
        return next;
    }

    /** Inline bilingual selector: returns {@code ar} when Arabic is active, otherwise {@code en}. */
    public static String t(Context c, String en, String ar) {
        return isArabic(c) ? ar : en;
    }

    /** Applies locale & RTL/LTR layout direction immediately to an Activity window. */
    public static void apply(Activity act) {
        if (act == null) return;
        String lang = get(act);
        applyResources(act, lang);
        View decor = act.getWindow() != null ? act.getWindow().getDecorView() : null;
        if (decor != null) {
            decor.setLayoutDirection(LANG_AR.equals(lang)
                    ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        }
    }

    @SuppressWarnings("deprecation")
    private static void applyResources(Context c, String lang) {
        try {
            Locale locale = LANG_AR.equals(lang) ? new Locale("ar") : Locale.US;
            Locale.setDefault(locale);
            Resources res = c.getResources();
            if (res == null) return;
            Configuration cfg = new Configuration(res.getConfiguration());
            cfg.setLocale(locale);
            cfg.setLayoutDirection(locale);
            res.updateConfiguration(cfg, res.getDisplayMetrics());
        } catch (Throwable ignored) {}
    }

    /** Localized greeting based on hour of day. */
    public static String greeting(Context c, int hourOfDay) {
        if (isArabic(c)) {
            if (hourOfDay < 12) return "صباح الخير";
            if (hourOfDay < 18) return "مساء الخير";
            return "مساء النور";
        }
        if (hourOfDay < 12) return "Good morning";
        if (hourOfDay < 18) return "Good afternoon";
        return "Good evening";
    }
}
