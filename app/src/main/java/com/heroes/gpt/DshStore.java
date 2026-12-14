package com.heroes.gpt;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * v45 — DSH (DeepSeek Harness) secure store, ported concept from dsh-Go's
 * packages/dsh_remote/lib/src/account/secret_store.dart and the Android MVP in
 * ds-harness-remote. All pairing tickets, remote host tokens and installed
 * plugin registry entries live in EncryptedSharedPreferences; a failure fails
 * closed exactly like GoogleTokenStore and never writes plaintext.
 */
final class DshStore {
    private static final Object LOCK = new Object();
    private static SharedPreferences prefs;
    private DshStore() {}

    private static SharedPreferences prefs(Context context) throws Exception {
        if (prefs == null) {
            Context app = context.getApplicationContext();
            MasterKey key = new MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build();
            prefs = EncryptedSharedPreferences.create(app, "dsh_secure_store", key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        }
        return prefs;
    }

    static void put(Context c, String key, String value) {
        synchronized (LOCK) {
            try {
                prefs(c).edit().putString(key, value).apply();
            } catch (Exception ignored) {
            }
        }
    }

    static String get(Context c, String key) {
        synchronized (LOCK) {
            try {
                return prefs(c).getString(key, "");
            } catch (Exception e) {
                return "";
            }
        }
    }

    static void remove(Context c, String key) {
        synchronized (LOCK) {
            try {
                prefs(c).edit().remove(key).apply();
            } catch (Exception ignored) {
            }
        }
    }

    // ------------------------------------------------------- paired hosts

    static void saveHost(Context c, JSONObject host) {
        try {
            JSONArray all = new JSONArray(get(c, "hosts"));
            JSONArray next = new JSONArray();
            String id = host.optString("id", "");
            for (int i = 0; i < all.length(); i++) {
                JSONObject h = all.optJSONObject(i);
                if (h != null && !id.equals(h.optString("id", ""))) next.put(h);
            }
            next.put(host);
            put(c, "hosts", next.toString());
        } catch (Exception ignored) {
        }
    }

    static JSONArray hosts(Context c) {
        try {
            return new JSONArray(get(c, "hosts"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static String removeHost(Context c, String id) {
        JSONArray all = hosts(c);
        try {
            JSONArray next = new JSONArray();
            for (int i = 0; i < all.length(); i++) {
                JSONObject h = all.optJSONObject(i);
                if (h == null || !id.equals(h.optString("id", ""))) {
                    if (h != null) next.put(h);
                }
            }
            put(c, "hosts", next.toString());
        } catch (Exception ignored) {
        }
        return all.length() == 0 ? "لا أجهزة مقترنة" : "تمت إزالة الجهاز؛ تبقى " + (all.length() - 1);
    }

    // --------------------------------------------------- installed plugins

    static void addInstalled(Context c, String name, String version, String source) {
        try {
            JSONArray all = new JSONArray(get(c, "installed_plugins"));
            for (int i = 0; i < all.length(); i++) {
                JSONObject p = all.optJSONObject(i);
                if (p != null && name.equals(p.optString("name", ""))) all.remove(i);
            }
            JSONObject entry = new JSONObject();
            entry.put("name", name);
            entry.put("version", version);
            entry.put("source", source);
            entry.put("installedAt", System.currentTimeMillis());
            all.put(entry);
            put(c, "installed_plugins", all.toString());
        } catch (Exception ignored) {
        }
    }

    static JSONArray installed(Context c) {
        try {
            return new JSONArray(get(c, "installed_plugins"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static boolean isInstalled(Context c, String name) {
        JSONArray all = installed(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject p = all.optJSONObject(i);
            if (p != null && name.equals(p.optString("name", ""))) return true;
        }
        return false;
    }
}
