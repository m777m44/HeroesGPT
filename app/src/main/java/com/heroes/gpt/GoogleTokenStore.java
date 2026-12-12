package com.heroes.gpt;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

/** Google credentials in encrypted preferences; migrate legacy Keystore-encrypted values only
 * after a successful durable write. A failed migration leaves the old value untouched. */
final class GoogleTokenStore {
    private static final Object LOCK = new Object();
    private static SharedPreferences prefs;
    private GoogleTokenStore() {}
    private static SharedPreferences prefs(Context context) throws Exception {
        if (prefs == null) {
            Context app = context.getApplicationContext();
            MasterKey key = new MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build();
            prefs = EncryptedSharedPreferences.create(app, "google_workspace_secure", key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        }
        return prefs;
    }
    static String read(Context c, String id, String suffix) {
        synchronized (LOCK) {
            try {
                SharedPreferences p = prefs(c);
                String key = id + "_" + suffix;
                if (p.contains(key)) return p.getString(key, "");
                String oldKey = "plg_" + key;
                String legacy = Stores.setting(c, oldKey);
                if (!legacy.isEmpty() && p.edit().putString(key, legacy).commit()) {
                    Stores.setSetting(c, oldKey, "");
                }
                return legacy;
            } catch (Exception e) {
                // Fail closed; never write a token to plaintext on storage failure.
                return "";
            }
        }
    }
    static void write(Context c, String id, String access, String refresh) {
        synchronized (LOCK) {
            try {
                SharedPreferences p = prefs(c);
                if (!p.edit().putString(id + "_token", access == null ? "" : access)
                        .putString(id + "_refresh", refresh == null ? "" : refresh).commit())
                    throw new IllegalStateException("Google token storage failed");
                Stores.setSetting(c, "plg_" + id + "_token", "");
                Stores.setSetting(c, "plg_" + id + "_refresh", "");
            } catch (Exception e) {
                throw new IllegalStateException("Google secure storage unavailable", e);
            }
        }
    }
}
