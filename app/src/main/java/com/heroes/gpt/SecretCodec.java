package com.heroes.gpt;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;

/**
 * v31 — the format of secrets at rest, without Android classes so the JVM suite covers it.
 *
 * A sealed value is {@code hk1:} followed by Base64 of a 12-byte nonce and the AES-256-GCM
 * ciphertext with its 128-bit tag. The key comes from the caller: on the phone it lives in the
 * Android Keystore ({@link SecretStore}) and never leaves it, in tests it is a plain AES key.
 * The setting's name is bound into the tag, so a sealed value copied under another name does
 * not open.
 */
final class SecretCodec {

    private SecretCodec() { }

    static final String PREFIX = "hk1:";
    private static final int NONCE = 12;
    private static final int TAG_BITS = 128;

    /**
     * True for the settings that hold credentials: sign-in tokens, refresh tokens, client
     * secrets, the pending PKCE verifier and the list of external MCP servers (which carries
     * their tokens).
     */
    static boolean isSecretKey(String key) {
        if (key == null || key.isEmpty()) return false;
        if ("gh_token".equals(key) || "agent_mcp_servers".equals(key) || "plg_pending_verifier".equals(key)) return true;
        if (!key.startsWith("plg_")) return false;
        return key.endsWith("_token") || key.endsWith("_refresh") || key.endsWith("_secret");
    }

    static boolean isSealed(String value) {
        return value != null && value.startsWith(PREFIX) && value.length() > PREFIX.length();
    }

    /** Encrypts {@code plain} for the setting {@code name}. The cipher picks a fresh nonce. */
    static String seal(Key key, String name, String plain) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key);
        c.updateAAD(aad(name));
        byte[] ct = c.doFinal((plain == null ? "" : plain).getBytes(StandardCharsets.UTF_8));
        byte[] iv = c.getIV();
        if (iv == null || iv.length != NONCE) throw new IllegalStateException("Unexpected nonce length");
        byte[] all = new byte[iv.length + ct.length];
        System.arraycopy(iv, 0, all, 0, iv.length);
        System.arraycopy(ct, 0, all, iv.length, ct.length);
        return PREFIX + Base64.getEncoder().withoutPadding().encodeToString(all);
    }

    /**
     * Decrypts a sealed value.
     *
     * @throws Exception when the value is damaged, was sealed under another name or with another key
     */
    static String open(Key key, String name, String sealed) throws Exception {
        if (!isSealed(sealed)) throw new IllegalArgumentException("Not a sealed value");
        byte[] all = Base64.getDecoder().decode(sealed.substring(PREFIX.length()));
        if (all.length < NONCE + TAG_BITS / 8) throw new IllegalArgumentException("Sealed value too short");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, NONCE));
        c.updateAAD(aad(name));
        return new String(c.doFinal(all, NONCE, all.length - NONCE), StandardCharsets.UTF_8);
    }

    private static byte[] aad(String name) {
        return ("heroesgpt:" + (name == null ? "" : name)).getBytes(StandardCharsets.UTF_8);
    }
}
