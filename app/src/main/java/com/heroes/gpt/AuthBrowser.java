package com.heroes.gpt;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import androidx.browser.customtabs.CustomTabColorSchemeParams;
import androidx.browser.customtabs.CustomTabsIntent;

import java.util.ArrayList;
import java.util.List;

/**
 * v30 — opens sign-in pages in a Chrome Custom Tab.
 *
 * Google (and several other identity providers) refuse OAuth inside an embedded WebView with
 * "disallowed_useragent". A Custom Tab is the user's real browser drawn over the app: the page
 * shows the browser's own account chooser and saved sessions, the app cannot read the page, and
 * the result comes back through the deep link handled by {@link OAuthRedirectActivity}.
 * When no installed browser offers Custom Tabs the address opens in the default browser, which
 * is equally acceptable to the providers. A WebView is never used here.
 */
public final class AuthBrowser {

    private static final String TABS_SERVICE = "android.support.customtabs.action.CustomTabsService";

    /** How the last page was opened: "tab:&lt;package&gt;", "browser" or "" (tests and reports). */
    private static volatile String lastRoute = "";

    private AuthBrowser() { }

    public static String lastRoute() { return lastRoute; }

    /**
     * Opens {@code url} for the user.
     *
     * @return false when the address is not a web address or the phone has no browser at all
     */
    public static boolean open(Context c, String url) {
        if (c == null || !AuthLinks.isWebAddress(url)) return false;
        Uri uri = Uri.parse(url.trim());
        String pkg = tabsPackage(c);
        if (pkg != null) {
            try {
                CustomTabsIntent tab = new CustomTabsIntent.Builder()
                        .setShowTitle(true)
                        .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                        .setUrlBarHidingEnabled(false)
                        .setDefaultColorSchemeParams(new CustomTabColorSchemeParams.Builder()
                                .setToolbarColor(BuddyTheme.surfaceSolid(c))
                                .setNavigationBarColor(BuddyTheme.bg(c))
                                .build())
                        .build();
                tab.intent.setPackage(pkg);
                if (!(c instanceof Activity)) tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                tab.launchUrl(c, uri);
                lastRoute = "tab:" + pkg;
                return true;
            } catch (Throwable ignored) {
                // Fall through to the plain browser.
            }
        }
        try {
            Intent view = new Intent(Intent.ACTION_VIEW, uri);
            view.addCategory(Intent.CATEGORY_BROWSABLE);
            if (!(c instanceof Activity)) view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(view);
            lastRoute = "browser";
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Package of the browser that will draw the tab, or null when none supports Custom Tabs. */
    public static String tabsPackage(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"));
            web.addCategory(Intent.CATEGORY_BROWSABLE);
            ResolveInfo def = pm.resolveActivity(web, PackageManager.MATCH_DEFAULT_ONLY);
            String defaultPkg = def == null || def.activityInfo == null ? "" : def.activityInfo.packageName;

            List<String> supporting = new ArrayList<>();
            for (ResolveInfo ri : pm.queryIntentActivities(web, PackageManager.MATCH_ALL)) {
                if (ri.activityInfo == null) continue;
                Intent svc = new Intent(TABS_SERVICE);
                svc.setPackage(ri.activityInfo.packageName);
                if (pm.resolveService(svc, 0) != null && !supporting.contains(ri.activityInfo.packageName)) {
                    supporting.add(ri.activityInfo.packageName);
                }
            }
            return AuthLinks.pickBrowser(defaultPkg, supporting);
        } catch (Throwable t) {
            return null;
        }
    }
}
