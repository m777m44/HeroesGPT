package com.heroes.gpt;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Small, dependency-free scrypt (RFC 7914) implementation for HEROES encrypted backups. */
final class Scrypt {
    private Scrypt() { }

    static byte[] derive(byte[] password, byte[] salt, int n, int r, int p, int dkLen) {
        try {
            int bLen = 128 * r * p;
            byte[] b = pbkdf2(password, salt, 1, bLen);
            int block = 128 * r;
            for (int i = 0; i < p; i++) smix(b, i * block, r, n);
            return pbkdf2(password, b, 1, dkLen);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void smix(byte[] b, int offset, int r, int n) {
        int block = 128 * r;
        int[] x = new int[block / 4];
        bytesToIntsLittle(b, offset, x, block / 4);
        int[] v = new int[n * block / 4];
        int[] y = new int[block / 4];
        for (int i = 0; i < n; i++) {
            System.arraycopy(x, 0, v, i * block / 4, block / 4);
            blockMix(x, y, r);
            System.arraycopy(y, 0, x, 0, block / 4);
        }
        for (int i = 0; i < n; i++) {
            int j = x[(2 * r - 1) * 16] & (n - 1);
            for (int k = 0; k < block / 4; k++) x[k] ^= v[j * block / 4 + k];
            blockMix(x, y, r);
            System.arraycopy(y, 0, x, 0, block / 4);
        }
        intsToBytesLittle(x, b, offset, block / 4);
    }

    private static void blockMix(int[] b, int[] y, int r) {
        int[] x = new int[16];
        System.arraycopy(b, (2 * r - 1) * 16, x, 0, 16);
        int[] t = new int[16];
        for (int i = 0; i < 2 * r; i++) {
            for (int k = 0; k < 16; k++) x[k] ^= b[i * 16 + k];
            salsa20_8(x, t);
            System.arraycopy(t, 0, y, i * 16, 16);
        }
        for (int i = 0; i < r; i++) {
            System.arraycopy(y, i * 32, b, i * 16, 16);
            System.arraycopy(y, i * 32 + 16, b, (i + r) * 16, 16);
        }
    }

    private static int rotate(int v, int n) {
        return (v << n) | (v >>> (32 - n));
    }

    private static void salsa20_8(int[] input, int[] out) {
        int[] x = Arrays.copyOf(input, 16);
        for (int i = 0; i < 8; i += 2) {
            x[4] ^= rotate(x[0] + x[12], 7);
            x[8] ^= rotate(x[4] + x[0], 9);
            x[12] ^= rotate(x[8] + x[4], 13);
            x[0] ^= rotate(x[12] + x[8], 18);
            // Salsa20/8 column rounds, in the diagonal order used by
            // the scrypt reference (RFC 7914 section 3).
            x[9] ^= rotate(x[5] + x[1], 7);
            x[13] ^= rotate(x[9] + x[5], 9);
            x[1] ^= rotate(x[13] + x[9], 13);
            x[5] ^= rotate(x[1] + x[13], 18);
            x[14] ^= rotate(x[10] + x[6], 7);
            x[2] ^= rotate(x[14] + x[10], 9);
            x[6] ^= rotate(x[2] + x[14], 13);
            x[10] ^= rotate(x[6] + x[2], 18);
            x[3] ^= rotate(x[15] + x[11], 7);
            x[7] ^= rotate(x[3] + x[15], 9);
            x[11] ^= rotate(x[7] + x[3], 13);
            x[15] ^= rotate(x[11] + x[7], 18);
            x[1] ^= rotate(x[0] + x[3], 7);
            x[2] ^= rotate(x[1] + x[0], 9);
            x[3] ^= rotate(x[2] + x[1], 13);
            x[0] ^= rotate(x[3] + x[2], 18);
            x[6] ^= rotate(x[5] + x[4], 7);
            x[7] ^= rotate(x[6] + x[5], 9);
            x[4] ^= rotate(x[7] + x[6], 13);
            x[5] ^= rotate(x[4] + x[7], 18);
            x[11] ^= rotate(x[10] + x[9], 7);
            x[8] ^= rotate(x[11] + x[10], 9);
            x[9] ^= rotate(x[8] + x[11], 13);
            x[10] ^= rotate(x[9] + x[8], 18);
            x[12] ^= rotate(x[15] + x[14], 7);
            x[13] ^= rotate(x[12] + x[15], 9);
            x[14] ^= rotate(x[13] + x[12], 13);
            x[15] ^= rotate(x[14] + x[13], 18);
        }
        for (int i = 0; i < 16; i++) out[i] = x[i] + input[i];
    }

    private static byte[] pbkdf2(byte[] password, byte[] salt, int iterations,
                                 int dkLen) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(password, "HmacSHA256"));
        int hLen = 32;
        int blocks = (dkLen + hLen - 1) / hLen;
        byte[] out = new byte[blocks * hLen];
        byte[] counter = new byte[4];
        for (int block = 1; block <= blocks; block++) {
            counter[0] = (byte) (block >>> 24);
            counter[1] = (byte) (block >>> 16);
            counter[2] = (byte) (block >>> 8);
            counter[3] = (byte) block;
            mac.update(salt);
            byte[] u = mac.doFinal(counter);
            byte[] t = Arrays.copyOf(u, hLen);
            for (int i = 1; i < iterations; i++) {
                u = mac.doFinal(u);
                for (int k = 0; k < hLen; k++) t[k] ^= u[k];
            }
            System.arraycopy(t, 0, out, (block - 1) * hLen, hLen);
        }
        return dkLen == out.length ? out : Arrays.copyOf(out, dkLen);
    }

    private static void bytesToIntsLittle(byte[] in, int offset, int[] out, int count) {
        for (int i = 0; i < count; i++) {
            int p = offset + i * 4;
            out[i] = (in[p] & 0xff) | ((in[p + 1] & 0xff) << 8)
                    | ((in[p + 2] & 0xff) << 16) | ((in[p + 3] & 0xff) << 24);
        }
    }

    private static void intsToBytesLittle(int[] in, byte[] out, int offset, int count) {
        for (int i = 0; i < count; i++) {
            int p = offset + i * 4;
            out[p] = (byte) in[i];
            out[p + 1] = (byte) (in[i] >>> 8);
            out[p + 2] = (byte) (in[i] >>> 16);
            out[p + 3] = (byte) (in[i] >>> 24);
        }
    }
}
