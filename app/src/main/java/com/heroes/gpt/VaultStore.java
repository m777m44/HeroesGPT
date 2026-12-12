package com.heroes.gpt;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * v41 — the three largest source vaults ship outside the APK and download on
 * demand, to keep the install small. Titan and Buddy vaults stay bundled.
 * A vault that is not on the device yet reports {@code vault-missing:<name>}
 * so callers can offer a one-tap download.
 */
final class VaultStore {
    static final String BASE = "https://raw.githubusercontent.com/m777m44/HeroesGPT/main/vaults/";
    private static final String[] EXTERNAL = {
            "library-bundle.tar.xz", "sanu7-bundle.tar.xz", "omega-bundle.tar.xz"};
    private static final long MIN_VALID_BYTES = 1024L * 1024L;

    private VaultStore() {}

    static boolean isExternal(String bundle) {
        for (String b : EXTERNAL) if (b.equals(bundle)) return true;
        return false;
    }

    static File file(Context c, String bundle) {
        return new File(new File(c.getFilesDir(), "vaults"), bundle);
    }

    static boolean available(Context c, String bundle) {
        if (!isExternal(bundle)) return true;
        File f = file(c, bundle);
        return f.isFile() && f.length() >= MIN_VALID_BYTES;
    }

    static InputStream open(Context c, String bundle) throws Exception {
        Exception first = null;
        try {
            return c.getAssets().open("repos/" + bundle);
        } catch (Exception e) {
            first = e;
        }
        File f = file(c, bundle);
        if (f.isFile() && f.length() >= MIN_VALID_BYTES) return new FileInputStream(f);
        throw new IOException("vault-missing:" + bundle, first);
    }

    interface Progress { void onProgress(long readBytes, long totalBytes); }

    static void download(Context c, String bundle, Progress progress) throws Exception {
        if (!isExternal(bundle)) throw new IOException(bundle + " is bundled inside the APK");
        File dir = new File(c.getFilesDir(), "vaults");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create vaults folder");
        File tmp = new File(dir, bundle + ".part");
        File dst = file(c, bundle);
        HttpURLConnection conn = null;
        try {
            conn = NetRoute.open(new URL(BASE + bundle));
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(60000);
            conn.setRequestProperty("User-Agent", "HeroesGPT-VaultStore/41.0.0");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code + " for " + bundle);
            long total = conn.getContentLengthLong();
            long read = 0;
            try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    read += n;
                    if (progress != null) progress.onProgress(read, total);
                }
            }
            if (tmp.length() < MIN_VALID_BYTES) {
                tmp.delete();
                throw new IOException("download incomplete (" + tmp.length() + " bytes)");
            }
            if (dst.exists()) dst.delete();
            if (!tmp.renameTo(dst)) throw new IOException("cannot save " + bundle);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
