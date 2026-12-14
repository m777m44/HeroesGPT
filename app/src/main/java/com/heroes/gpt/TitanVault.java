package com.heroes.gpt;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Authenticated encryption for Titan's private Android database.
 *
 * Titan keeps a 32-byte master key next to its encrypted database.  The Android
 * edition follows the same model inside the application sandbox: the master key
 * never enters the JSON database, backup exports, source vaults or logs.  The
 * envelope deliberately mirrors Titan's A1 format (AES-256-GCM, a random
 * 96-bit nonce and context as associated data), while carrying an unmistakable
 * Android header for forward compatibility.
 */
final class TitanVault {
    private static final byte[] MAGIC = new byte[]{'T', 'D', 'B', '1'};
    private static final String DATA_AAD = "com.heroes.gpt/titan/database";
    private static final Object KEY_LOCK = new Object();
    private static byte[] dataKey;
    private static byte[] macKey;

    private TitanVault() { }

    private static File keyFile(Context c) {
        File dir = new File(c.getApplicationContext().getFilesDir(), "titan");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "master.key");
    }

    private static byte[] masterKey(Context c) throws Exception {
        synchronized (KEY_LOCK) {
            if (dataKey != null && macKey != null) return dataKey;
            File f = keyFile(c);
            byte[] master;
            if (f.isFile()) {
                master = read(f);
            } else {
                master = new byte[32];
                new SecureRandom().nextBytes(master);
                FileOutputStream out = new FileOutputStream(f);
                out.write(master);
                out.flush();
                out.getFD().sync();
                out.close();
                try {
                    android.system.Os.chmod(f.getAbsolutePath(), 0600);
                } catch (Throwable ignored) { }
            }
            if (master.length != 32) throw new IllegalStateException("HEROES master key is damaged");
            dataKey = hmac(master, "data");
            macKey = hmac(master, "mac");
            return dataKey;
        }
    }

    private static byte[] hmac(byte[] key, String label) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(label.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] read(File f) throws Exception {
        byte[] data = new byte[(int) Math.min(f.length(), 1024 * 1024)];
        FileInputStream in = new FileInputStream(f);
        int off = 0, n;
        while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n;
        in.close();
        return off == data.length ? data : Arrays.copyOf(data, off);
    }

    static byte[] sealDatabase(Context c, byte[] plain) throws Exception {
        masterKey(c);
        byte[] nonce = new byte[12];
        new SecureRandom().nextBytes(nonce);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(dataKey, "AES"),
                new GCMParameterSpec(128, nonce));
        cipher.updateAAD(DATA_AAD.getBytes(StandardCharsets.UTF_8));
        byte[] encrypted = cipher.doFinal(plain);
        ByteArrayOutputStream out = new ByteArrayOutputStream(MAGIC.length + nonce.length + encrypted.length);
        out.write(MAGIC);
        out.write(nonce);
        out.write(encrypted);
        return out.toByteArray();
    }

    static byte[] openDatabase(Context c, byte[] blob) throws Exception {
        masterKey(c);
        if (blob == null || blob.length < MAGIC.length + 12 + 16) {
            throw new IllegalArgumentException("HEROES database is truncated");
        }
        for (int i = 0; i < MAGIC.length; i++) {
            if (blob[i] != MAGIC[i]) throw new IllegalArgumentException("Unknown HEROES database format");
        }
        byte[] nonce = Arrays.copyOfRange(blob, MAGIC.length, MAGIC.length + 12);
        byte[] encrypted = Arrays.copyOfRange(blob, MAGIC.length + 12, blob.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(dataKey, "AES"),
                new GCMParameterSpec(128, nonce));
        cipher.updateAAD(DATA_AAD.getBytes(StandardCharsets.UTF_8));
        return cipher.doFinal(encrypted);
    }

    /** Titan-compatible passphrase envelope used by the encrypted backup card. */
    static byte[] sealBackup(String passphrase, byte[] plaintext) throws Exception {
        byte[] salt = new byte[16];
        byte[] nonce = new byte[12];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt);
        random.nextBytes(nonce);
        byte[] key = Scrypt.derive(passphrase.getBytes(StandardCharsets.UTF_8), salt,
                1 << 15, 8, 1, 32);
        byte[] aad = new byte[4 + salt.length];
        aad[0] = 'P'; aad[1] = 'T'; aad[2] = 'B'; aad[3] = '2';
        System.arraycopy(salt, 0, aad, 4, salt.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                new GCMParameterSpec(128, nonce));
        cipher.updateAAD(aad);
        byte[] encrypted = cipher.doFinal(deflate(plaintext));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(aad); // PTB2 || salt
        out.write(nonce);
        out.write(encrypted);
        return out.toByteArray();
    }

    private static byte[] deflate(byte[] data) throws Exception {
        java.util.zip.Deflater deflater = new java.util.zip.Deflater(6);
        deflater.setInput(data);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, data.length / 3));
        byte[] buf = new byte[16384];
        while (!deflater.finished()) {
            int n = deflater.deflate(buf);
            if (n > 0) out.write(buf, 0, n);
        }
        deflater.end();
        return out.toByteArray();
    }
}
