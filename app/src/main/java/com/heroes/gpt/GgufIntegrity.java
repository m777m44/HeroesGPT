package com.heroes.gpt;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Checks the GGUF header and, when provided, the publisher's size and SHA-256. */
public final class GgufIntegrity {
    private GgufIntegrity() { }

    public static boolean hasHeader(File file) {
        try (FileInputStream in = new FileInputStream(file)) {
            return in.read() == 'G' && in.read() == 'G' && in.read() == 'U' && in.read() == 'F';
        } catch (IOException e) { return false; }
    }

    public static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 unavailable", e); }
    }

    public static String validate(File file, long expectedSize, String expectedSha256, byte[] digest) {
        if (!hasHeader(file)) return "Invalid GGUF header";
        if (expectedSize > 0 && file.length() != expectedSize) return "Unexpected GGUF file size";
        if (expectedSha256 != null && !expectedSha256.isEmpty()) {
            if (digest == null || !expectedSha256.equalsIgnoreCase(hex(digest))) return "GGUF SHA-256 mismatch";
        }
        return null;
    }

    private static String hex(byte[] bytes) {
        char[] chars = "0123456789abcdef".toCharArray();
        char[] result = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int b = bytes[i] & 0xff;
            result[2 * i] = chars[b >>> 4]; result[2 * i + 1] = chars[b & 15];
        }
        return new String(result);
    }
}
