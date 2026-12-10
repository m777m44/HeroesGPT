package com.heroes.gpt;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

/**
 * v28 — receives {@code com.heroes.gpt:/oauth2redirect?code=...&state=...} from the browser at
 * the end of an OAuth 2.0 sign-in started in the Plugins menu, exchanges the code for a token,
 * and returns to the chat. It has no screen of its own.
 */
public class OAuthRedirectActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handle(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handle(intent);
    }

    private void handle(Intent intent) {
        final Uri data = intent == null ? null : intent.getData();
        if (data == null) {
            backToChat();
            return;
        }
        Toast.makeText(this, AppLocale.t(this, "Finishing sign-in…", "جارٍ إتمام تسجيل الدخول…"),
                Toast.LENGTH_SHORT).show();
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            String message;
            try {
                PluginCatalog.Plugin p = OAuthClient.finishPkce(app, data);
                String user = OAuthClient.user(app, p.id);
                message = AppLocale.t(app, p.name + " connected", "تم ربط " + p.name)
                        + (user.isEmpty() || "connected".equals(user) ? "" : " · " + user);
            } catch (Exception e) {
                message = AppLocale.t(app, "Sign-in failed: ", "فشل تسجيل الدخول: ")
                        + (e.getMessage() == null ? e.toString() : e.getMessage());
            }
            final String shown = message;
            runOnUiThread(() -> {
                Toast.makeText(app, shown, Toast.LENGTH_LONG).show();
                backToChat();
            });
        }, "oauth-finish").start();
    }

    private void backToChat() {
        try {
            Intent i = new Intent(this, ConsoleActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
        } catch (Throwable ignored) { }
        finish();
    }
}
