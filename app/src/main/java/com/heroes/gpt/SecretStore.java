package com.heroes.gpt;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.security.Key;
import java.security.KeyStore;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.KeyGenerator;

/**
 * v31 — keeps the app's credentials encrypted on disk. The AES-256 key is created inside the
 * Android Keystore (hardware-backed where the phone has it) and cannot be read out, not even by
 * the app: the settings file only ever holds ciphertext, so a copied file, a backup or a rooted
 * file browser shows no token.
 *
 * {@link Stores#setting} and {@link Stores#setSetting} call this for the names listed in
 * {@link SecretCodec#isSecretKey}, so every existing reader and writer is covered without a
 * change. Values written by older versions are plain text: they are read as they are and sealed
 * on that first read.
 *
 * If the phone's Keystore is unusable (a few devices have a broken one) the value stays plain
 * text rather than being lost; {@link #available()} tells which case applies.
 */
final class SecretStore {

    private SecretStore() { }

    private static final String ALIAS = "heroesgpt_secrets_v1";
    private static final String PROVIDER = "AndroidKeyStore";
    private static final Object LOCK = new Object();
    private static volatile Key cachedKey;
    private static volatile Boolean usable;
    /** Sealed text → plain text of the values read in this process, so a read costs no Keystore call. */
    private static final ConcurrentHashMap<String, String> OPENED = new ConcurrentHashMap<>();

    private static Key key() throws Exception {
        Key k = cachedKey;
        if (k != null) return k;
        synchronized (LOCK) {
            if (cachedKey != null) return cachedKey;
            KeyStore ks = KeyStore.getInstance(PROVIDER);
            ks.load(null);
            Key found = ks.getKey(ALIAS, null);
            if (found == null) {
                KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER);
                g.init(new KeyGenParameterSpec.Builder(ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build());
                found = g.generateKey();
            }
            cachedKey = found;
            return found;
        }
    }

    /** True when the Keystore works on this phone (checked once with a round trip). */
    static boolean available() {
        Boolean u = usable;
        if (u != null) return u;
        synchronized (LOCK) {
            if (usable != null) return usable;
            boolean ok;
            try {
                String probe = SecretCodec.seal(key(), "probe", "ok");
                ok = "ok".equals(SecretCodec.open(key(), "probe", probe));
            } catch (Throwable t) {
                ok = false;
            }
            usable = ok;
            return ok;
        }
    }

    /** What to write to disk for {@code plain}: sealed text, or the plain text when sealing is impossible. */
    static String seal(String name, String plain) {
        if (plain == null || plain.isEmpty()) return "";
        if (!available()) return plain;
        try {
            String sealed = SecretCodec.seal(key(), name, plain);
            OPENED.put(name + '\n' + sealed, plain);
            return sealed;
        } catch (Throwable t) {
            return plain;
        }
    }

    /**
     * The plain text of what is on disk. A sealed value that cannot be opened (the app was
     * restored on another phone, the Keystore was wiped) reads as "": the user signs in again.
     */
    static String open(String name, String stored) {
        if (stored == null || stored.isEmpty()) return "";
        if (!SecretCodec.isSealed(stored)) return stored;
        String memo = OPENED.get(name + '\n' + stored);
        if (memo != null) return memo;
        try {
            String plain = SecretCodec.open(key(), name, stored);
            if (OPENED.size() > 64) OPENED.clear();
            OPENED.put(name + '\n' + stored, plain);
            return plain;
        } catch (Throwable t) {
            return "";
        }
    }
}
