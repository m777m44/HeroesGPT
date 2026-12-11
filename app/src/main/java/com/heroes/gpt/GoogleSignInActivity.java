package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;

/**
 * v32: one-tap Google sign-in for Google Drive, Gmail and Google Calendar.
 *
 * A see-through screen that asks Google Play services for access to one service. Android shows
 * the Google accounts on the phone and a consent sheet; the app never sees a password and has no
 * client ID field. The token is stored through {@link OAuthClient#saveToken} (encrypted since
 * v31) and the Plugins list is refreshed.
 */
public final class GoogleSignInActivity extends Activity {
    static final String EXTRA_PLUGIN = "plugin";
    private static final int REQUEST_CONSENT = 7401;
    private static final String STATE_CONSENT = "awaiting_consent";

    /** Google Play services normally answers within a second or two. */
    private static final long ANSWER_TIMEOUT_MS = 30_000L;

    private PluginCatalog.Plugin plugin;
    private boolean awaitingConsent;
    private boolean answered;
    private boolean terminal;
    private int attempt;
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable noAnswer = () -> {
        // This screen is see-through: it must never stay open without saying anything.
        if (!answered) fail(GoogleSignInText.Kind.NETWORK, GoogleSignInText.TIMEOUT);
    };

    static void start(Activity from, String pluginId) {
        from.startActivity(new Intent(from, GoogleSignInActivity.class).putExtra(EXTRA_PLUGIN, pluginId));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        plugin = PluginCatalog.byId(getIntent() == null ? null : getIntent().getStringExtra(EXTRA_PLUGIN));
        if (plugin == null || !PluginCatalog.isGoogle(plugin.id)) {
            finish();
            return;
        }
        awaitingConsent = state != null && state.getBoolean(STATE_CONSENT, false);
        // A Play services Task is bound to the old activity. After recreation, start it
        // again unless the external consent activity is already waiting to return.
        if (!awaitingConsent) begin();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean(STATE_CONSENT, awaitingConsent);
    }

    private void begin() {
        if (terminal || isFinishing() || isDestroyed()) return;
        answered = false;
        if (!GoogleAuth.playServicesAvailable(this)) {
            fail(GoogleSignInText.Kind.NO_PLAY_SERVICES, GoogleSignInText.API_NOT_CONNECTED);
            return;
        }
        Toast.makeText(getApplicationContext(), AppLocale.t(this, "Opening your Google accounts…", "جارٍ فتح حسابات Google…"),
                Toast.LENGTH_SHORT).show();
        main.postDelayed(noAnswer, ANSWER_TIMEOUT_MS);
        final int currentAttempt = ++attempt;
        try {
            Identity.getAuthorizationClient(this).authorize(GoogleAuth.request(plugin))
                    .addOnSuccessListener(result -> { if (currentAttempt == attempt) onAuthorized(result); })
                    .addOnFailureListener(error -> { if (currentAttempt == attempt) onFailed(error); });
        } catch (Throwable t) {
            onFailed(t);
        }
    }

    @Override
    protected void onDestroy() {
        attempt++;
        main.removeCallbacks(noAnswer);
        super.onDestroy();
    }

    private void onAuthorized(AuthorizationResult result) {
        if (terminal || answered || isFinishing() || isDestroyed()) return;
        answered = true;
        main.removeCallbacks(noAnswer);
        try {
            if (result != null && result.hasResolution()) {
                // The account list and the consent sheet, drawn by Android.
                PendingIntent consent = result.getPendingIntent();
                if (consent == null) {
                    fail(GoogleSignInText.Kind.OTHER, -1);
                    return;
                }
                awaitingConsent = true;
                startIntentSenderForResult(consent.getIntentSender(), REQUEST_CONSENT, null, 0, 0, 0, null);
                return;
            }
            finishWith(result == null ? null : result.getAccessToken());
        } catch (Throwable t) {
            onFailed(t);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_CONSENT || terminal) return;
        awaitingConsent = false;
        if (resultCode != RESULT_OK && data == null) {
            fail(GoogleSignInText.Kind.CANCELLED, GoogleSignInText.CANCELED);
            return;
        }
        if (plugin == null) {
            finish();
            return;
        }
        try {
            AuthorizationResult result = Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data);
            finishWith(result == null ? null : result.getAccessToken());
        } catch (Throwable t) {
            if (resultCode != RESULT_OK && GoogleAuth.statusOf(t) < 0) {
                fail(GoogleSignInText.Kind.CANCELLED, GoogleSignInText.CANCELED);
            } else {
                onFailed(t);
            }
        }
    }

    private void onFailed(Throwable t) {
        if (terminal || isFinishing() || isDestroyed()) return;
        answered = true;
        main.removeCallbacks(noAnswer);
        int status = GoogleAuth.statusOf(t);
        fail(GoogleSignInText.kind(status), status);
    }

    private void finishWith(final String token) {
        if (token == null || token.isEmpty()) {
            fail(GoogleSignInText.Kind.OTHER, -1);
            return;
        }
        final Context app = getApplicationContext();
        final PluginCatalog.Plugin p = plugin;
        terminal = true;
        new Thread(() -> {
            try {
                // Do not show a connected badge when the service rejects the token or
                // secure storage failed. Network/API failures are not OAuth success.
                String user = OAuthClient.verify(p, token);
                OAuthClient.saveNativeToken(app, p.id, token, user);
                if (!token.equals(OAuthClient.token(app, p.id))) throw new IllegalStateException("Token not saved");
                final String who = user == null ? "" : user;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    PluginsSheet.refreshOpenList();
                    Toast.makeText(app, AppLocale.t(app, p.name + " connected ✅", "تم ربط " + p.name + " ✅")
                            + (who.isEmpty() ? "" : " · " + who), Toast.LENGTH_LONG).show();
                    finish();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    new AlertDialog.Builder(this)
                            .setTitle(AppLocale.t(this, "Could not verify Google access", "تعذّر التحقق من صلاحية Google"))
                            .setMessage(AppLocale.t(this,
                                    "The account response could not be verified or saved. Check the connection and the service API permissions, then try again.",
                                    "تعذّر التحقق من استجابة الحساب أو حفظها. تحقق من الاتصال وصلاحيات واجهة الخدمة ثم أعد المحاولة."))
                            .setPositiveButton(AppLocale.t(this, "Close", "إغلاق"), (d, w) -> finish())
                            .setOnCancelListener(d -> finish()).show();
                });
            }
        }, "google-sign-in").start();
    }

    private void fail(GoogleSignInText.Kind kind, int status) {
        if (terminal || isFinishing() || isDestroyed()) return;
        terminal = true;
        answered = true;
        awaitingConsent = false;
        main.removeCallbacks(noAnswer);
        boolean ar = AppLocale.isArabic(this);
        if (kind == GoogleSignInText.Kind.CANCELLED) {
            Toast.makeText(getApplicationContext(),
                    GoogleSignInText.message(kind, status, plugin.name, ar, getPackageName(), ""), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        final String sha1 = OAuthClient.signingSha1(this);
        String text = GoogleSignInText.message(kind, status, plugin.name, ar, getPackageName(), sha1);
        try {
            AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(AppLocale.t(this, "Sign in with Google", "تسجيل الدخول عبر Google"))
                    .setMessage(text)
                    .setPositiveButton(AppLocale.t(this, "Close", "إغلاق"), (d, w) -> finish())
                    .setOnCancelListener(d -> finish());
            if (status == GoogleSignInText.INTERNAL_ERROR || kind == GoogleSignInText.Kind.NETWORK) {
                b.setNegativeButton(AppLocale.t(this, "Try again", "إعادة المحاولة"), (d, w) -> {
                    terminal = false;
                    begin();
                });
            }
            if (GoogleSignInText.showsRegistration(kind) && !sha1.isEmpty()) {
                b.setNeutralButton(AppLocale.t(this, "Copy SHA-1", "نسخ SHA-1"), (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("SHA-1", sha1));
                    Toast.makeText(getApplicationContext(), AppLocale.t(this, "SHA-1 copied", "تم نسخ SHA-1"),
                            Toast.LENGTH_SHORT).show();
                    finish();
                });
            }
            b.show();
        } catch (Throwable t) {
            Toast.makeText(getApplicationContext(), text, Toast.LENGTH_LONG).show();
            finish();
        }
    }
}
