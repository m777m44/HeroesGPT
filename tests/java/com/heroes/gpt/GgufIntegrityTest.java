package com.heroes.gpt;

import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;

public final class GgufIntegrityTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        File file = File.createTempFile("heroes-gguf-", ".bin");
        try {
            byte[] data = new byte[]{'G', 'G', 'U', 'F', 1, 2, 3};
            Files.write(file.toPath(), data);
            MessageDigest digest = GgufIntegrity.sha256();
            byte[] hash = digest.digest(data);
            StringBuilder expected = new StringBuilder();
            for (byte b : hash) expected.append(String.format("%02x", b & 0xff));
            check(GgufIntegrity.validate(file, data.length, expected.toString(), hash) == null, "valid file");
            check(GgufIntegrity.validate(file, data.length + 1, expected.toString(), hash) != null, "size mismatch");
            check(GgufIntegrity.validate(file, data.length, "deadbeef", hash) != null, "hash mismatch");
            check(GgufIntegrity.validate(file, data.length, expected.toString(), null) != null, "missing hash");
            Files.write(file.toPath(), new byte[]{'H', 'T', 'M', 'L'});
            check(!GgufIntegrity.hasHeader(file), "invalid header");
            check(GgufIntegrity.validate(file, 0, null, null) != null, "reject HTML response");
        } finally { file.delete(); }
        System.out.println("GGUF integrity tests passed");
    }
}
