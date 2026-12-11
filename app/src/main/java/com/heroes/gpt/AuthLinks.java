package com.heroes.gpt;

import java.util.List;
import java.util.Locale;

/**
 * v30 — the rules of {@link AuthBrowser} that need no Android: which addresses may be opened
 * and which browser draws the Custom Tab. Pure Java so it is covered by JVM tests.
 */
public final class AuthLinks {

    private AuthLinks() { }

    /** Browsers known to implement Custom Tabs well, in order of preference. */
    static final String[] PREFERRED = {
            "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
            "com.brave.browser", "com.microsoft.emmx", "org.mozilla.firefox",
            "com.sec.android.app.sbrowser", "com.vivaldi.browser", "com.opera.browser"
    };

    /** Only http(s) addresses are opened; sign-in pages must be https. */
    public static boolean isWebAddress(String url) {
        if (url == null) return false;
        String u = url.trim().toLowerCase(Locale.US);
        if (u.indexOf('\n') >= 0 || u.indexOf('\r') >= 0 || u.indexOf(' ') >= 0) return false;
        return (u.startsWith("https://") && u.length() > 8) || (u.startsWith("http://") && u.length() > 7);
    }

    /** True for an address that may carry a sign-in: https only. */
    public static boolean isSecureAuthAddress(String url) {
        return isWebAddress(url) && url.trim().toLowerCase(Locale.US).startsWith("https://");
    }

    /**
     * The browser that draws the tab: the user's default browser when it supports Custom Tabs,
     * otherwise the best known one that is installed, otherwise any that supports them.
     *
     * @return a package name, or null when no installed browser offers Custom Tabs
     */
    public static String pickBrowser(String defaultPackage, List<String> supporting) {
        if (supporting == null || supporting.isEmpty()) return null;
        if (defaultPackage != null && !defaultPackage.isEmpty() && supporting.contains(defaultPackage)) {
            return defaultPackage;
        }
        for (String p : PREFERRED) if (supporting.contains(p)) return p;
        return supporting.get(0);
    }
}
