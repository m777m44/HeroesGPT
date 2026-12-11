package com.heroes.gpt;

import android.content.Context;

import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Tasks;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * v32: Google sign-in through Google Play services (the Identity "authorization" API).
 *
 * The phone shows its own Google account list and consent sheet, and hands the app an access
 * token for the scopes of one service (Drive, Gmail or Calendar). The app holds no client ID
 * and no client secret: Google recognises the app by its package name and the SHA-1 of its
 * signing certificate, which must be registered once as an "Android" OAuth client in a Google
 * Cloud project.
 */
final class GoogleAuth {
    private GoogleAuth() { }

    static boolean playServicesAvailable(Context c) {
        try {
            return GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(c) == ConnectionResult.SUCCESS;
        } catch (Throwable t) {
            return false;
        }
    }

    static AuthorizationRequest request(PluginCatalog.Plugin p) {
        List<Scope> scopes = new ArrayList<>();
        for (String s : PluginCatalog.scopeList(p)) scopes.add(new Scope(s));
        return AuthorizationRequest.builder().setRequestedScopes(scopes).build();
    }

    /**
     * A fresh access token without any screen, for a service the user already approved.
     * Must not be called on the main thread.
     *
     * @return the token, or "" when Google needs the user (consent withdrawn, account removed)
     *         or cannot be reached
     */
    static String silentToken(Context c, PluginCatalog.Plugin p) {
        try {
            if (!playServicesAvailable(c)) return "";
            AuthorizationResult result = Tasks.await(
                    Identity.getAuthorizationClient(c.getApplicationContext()).authorize(request(p)),
                    20, TimeUnit.SECONDS);
            if (result == null || result.hasResolution()) return "";
            String token = result.getAccessToken();
            return token == null ? "" : token;
        } catch (Throwable t) {
            return "";
        }
    }

    /** Forgets which Google account was chosen, so the next sign-in asks again. Best effort. */
    static void forgetAccount(Context c) {
        try {
            if (playServicesAvailable(c)) Identity.getSignInClient(c.getApplicationContext()).signOut();
        } catch (Throwable ignored) { }
    }

    /** Google Play services status code of a failure; -1 when it carries none. */
    static int statusOf(Throwable t) {
        return t instanceof ApiException ? ((ApiException) t).getStatusCode() : -1;
    }
}
