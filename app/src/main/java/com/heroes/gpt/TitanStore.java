package com.heroes.gpt;

import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Private persistent store for the HEROES workspace, account, encrypted secrets vault
 * (AES-256-GCM with per-device master.key), daily rotating backups, scrypt passwords,
 * and desktop-compatible PTB2 encrypted export archives.
 */
final class TitanStore {
    private static final Object LOCK = new Object();
    private static final SecureRandom RNG = new SecureRandom();
    private static final Pattern ID = Pattern.compile("^[a-f0-9]{12}$");
    private static final Pattern PROJECT = Pattern.compile("^[^\\x00-\\x1f<>:\"/\\\\|?*]{1,60}$");
    private static final String ENC_PREFIX = "enc:v1:";
    private static final byte[] PTB2_MAGIC = new byte[]{'P', 'T', 'B', '2'};
    private static final int SCRYPT_AUTH_N = 4096;
    private static final int SCRYPT_BACKUP_N = 32768;
    private static final int SCRYPT_R = 8;
    private static final int SCRYPT_P = 1;

    private static JSONObject db;
    private static Context app;
    private static byte[] masterKey;
    /** Set when an unreadable database must not be overwritten by a later save. */
    private static volatile boolean storageHealthy = true;

    private TitanStore() { }

    static void init(Context c) {
        synchronized (LOCK) {
            app = c.getApplicationContext();
            if (masterKey == null) masterKey = loadOrCreateMasterKey();
            if (db == null) db = read();
            ensureShape(db);
            decryptSecretsInPlace(db);
        }
    }

    static Context app() {
        return app;
    }

    static File root() {
        File f = new File(app.getFilesDir(), "titan");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    static File projects() {
        File f = new File(root(), "Projects");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    static File backups() {
        File f = new File(root(), "backups");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    static File snapshots() {
        File f = new File(root(), "snapshots");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    private static File dbFile() {
        return new File(root(), "db.json");
    }

    private static File masterKeyFile() {
        return new File(root(), "master.key");
    }

    private static byte[] loadOrCreateMasterKey() {
        try {
            File kf = masterKeyFile();
            if (kf.isFile() && kf.length() == 32) {
                byte[] buf = new byte[32];
                try (FileInputStream in = new FileInputStream(kf)) {
                    int off = 0, n;
                    while (off < 32 && (n = in.read(buf, off, 32 - off)) > 0) off += n;
                    if (off == 32) return buf;
                }
            }
            byte[] fresh = new byte[32];
            RNG.nextBytes(fresh);
            try (FileOutputStream out = new FileOutputStream(kf)) {
                out.write(fresh);
                out.flush();
            }
            try {
                kf.setReadable(false, false);
                kf.setReadable(true, true);
                kf.setWritable(false, false);
                kf.setWritable(true, true);
            } catch (Exception ignored) { }
            return fresh;
        } catch (Exception e) {
            return null;
        }
    }

    private static String sealSecret(String plain) {
        if (plain == null || plain.isEmpty() || plain.startsWith(ENC_PREFIX) || masterKey == null) {
            return plain == null ? "" : plain;
        }
        try {
            byte[] nonce = new byte[12];
            RNG.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(masterKey, "AES"),
                    new GCMParameterSpec(128, nonce));
            cipher.updateAAD("titan-vault-v1".getBytes(StandardCharsets.US_ASCII));
            byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] packed = new byte[12 + ct.length];
            System.arraycopy(nonce, 0, packed, 0, 12);
            System.arraycopy(ct, 0, packed, 12, ct.length);
            return ENC_PREFIX + Base64.encodeToString(packed, Base64.NO_WRAP);
        } catch (Exception e) {
            return plain;
        }
    }

    private static String openSecret(String stored) {
        if (stored == null || !stored.startsWith(ENC_PREFIX) || masterKey == null) {
            return stored == null ? "" : stored;
        }
        try {
            byte[] packed = Base64.decode(stored.substring(ENC_PREFIX.length()), Base64.DEFAULT);
            if (packed.length < 28) return "";
            byte[] nonce = Arrays.copyOfRange(packed, 0, 12);
            byte[] ct = Arrays.copyOfRange(packed, 12, packed.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(masterKey, "AES"),
                    new GCMParameterSpec(128, nonce));
            cipher.updateAAD("titan-vault-v1".getBytes(StandardCharsets.US_ASCII));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static void decryptSecretsInPlace(JSONObject root) {
        try {
            JSONObject providers = root.optJSONObject("providers");
            if (providers != null) {
                for (Iterator<String> it = providers.keys(); it.hasNext(); ) {
                    JSONObject p = providers.optJSONObject(it.next());
                    if (p == null) continue;
                    String k = p.optString("api_key", "");
                    if (k.startsWith(ENC_PREFIX)) p.put("api_key", openSecret(k));
                }
            }
            JSONObject env = root.optJSONObject("env");
            if (env != null) {
                for (Iterator<String> it = env.keys(); it.hasNext(); ) {
                    String k = it.next();
                    String v = env.optString(k, "");
                    if (v.startsWith(ENC_PREFIX)) env.put(k, openSecret(v));
                }
            }
            JSONObject mcp = root.optJSONObject("mcp");
            JSONObject servers = mcp == null ? null : mcp.optJSONObject("servers");
            if (servers != null) {
                for (Iterator<String> it = servers.keys(); it.hasNext(); ) {
                    JSONObject srv = servers.optJSONObject(it.next());
                    if (srv == null) continue;
                    JSONObject sEnv = srv.optJSONObject("env");
                    if (sEnv != null) {
                        for (Iterator<String> ek = sEnv.keys(); ek.hasNext(); ) {
                            String k = ek.next();
                            String v = sEnv.optString(k, "");
                            if (v.startsWith(ENC_PREFIX)) sEnv.put(k, openSecret(v));
                        }
                    }
                    JSONObject sHdr = srv.optJSONObject("headers");
                    if (sHdr != null) {
                        for (Iterator<String> hk = sHdr.keys(); hk.hasNext(); ) {
                            String k = hk.next();
                            String v = sHdr.optString(k, "");
                            if (v.startsWith(ENC_PREFIX)) sHdr.put(k, openSecret(v));
                        }
                    }
                }
            }
        } catch (Exception ignored) { }
    }

    private static JSONObject snapshotWithEncryptedSecrets(JSONObject src) {
        try {
            JSONObject copy = new JSONObject(src.toString());
            JSONObject providers = copy.optJSONObject("providers");
            if (providers != null) {
                for (Iterator<String> it = providers.keys(); it.hasNext(); ) {
                    JSONObject p = providers.optJSONObject(it.next());
                    if (p == null) continue;
                    String k = p.optString("api_key", "");
                    if (!k.isEmpty()) p.put("api_key", sealSecret(k));
                }
            }
            JSONObject env = copy.optJSONObject("env");
            if (env != null) {
                for (Iterator<String> it = env.keys(); it.hasNext(); ) {
                    String k = it.next();
                    String v = env.optString(k, "");
                    if (!v.isEmpty()) env.put(k, sealSecret(v));
                }
            }
            JSONObject mcp = copy.optJSONObject("mcp");
            JSONObject servers = mcp == null ? null : mcp.optJSONObject("servers");
            if (servers != null) {
                for (Iterator<String> it = servers.keys(); it.hasNext(); ) {
                    JSONObject srv = servers.optJSONObject(it.next());
                    if (srv == null) continue;
                    JSONObject sEnv = srv.optJSONObject("env");
                    if (sEnv != null) {
                        for (Iterator<String> ek = sEnv.keys(); ek.hasNext(); ) {
                            String k = ek.next();
                            String v = sEnv.optString(k, "");
                            if (!v.isEmpty()) sEnv.put(k, sealSecret(v));
                        }
                    }
                    JSONObject sHdr = srv.optJSONObject("headers");
                    if (sHdr != null) {
                        for (Iterator<String> hk = sHdr.keys(); hk.hasNext(); ) {
                            String k = hk.next();
                            String v = sHdr.optString(k, "");
                            if (!v.isEmpty()) sHdr.put(k, sealSecret(v));
                        }
                    }
                }
            }
            return copy;
        } catch (Exception e) {
            return src;
        }
    }

    private static JSONObject read() {
        try {
            File f = dbFile();
            if (!f.exists()) return new JSONObject();
            if (f.length() > 64L * 1024 * 1024) {
                throw new java.io.IOException("HEROES database is too large to open safely");
            }
            byte[] data = new byte[(int) f.length()];
            try (FileInputStream in = new FileInputStream(f)) {
                int off = 0, n;
                while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n;
                return new JSONObject(new String(data, 0, off, StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            // Never replace an unreadable or oversized database with an empty
            // one on the next save. Keep the original bytes untouched so a
            // future build can recover/migrate them.
            storageHealthy = false;
            return new JSONObject();
        }
    }

    private static byte[] readWhole(File f) throws Exception {
        long length = f.length();
        if (length > 64L * 1024 * 1024) {
            throw new java.io.IOException("HEROES database is too large to open safely");
        }
        return readBytes(f, length);
    }

    private static byte[] readBytes(File f, long limit) throws Exception {
        byte[] data = new byte[(int) Math.min(f.length(), limit)];
        FileInputStream in = new FileInputStream(f);
        int off = 0, n;
        while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n;
        in.close();
        return off == data.length ? data : java.util.Arrays.copyOf(data, off);
    }

    private static void ensureShape(JSONObject d) {
        try {
            obj(d, "admin");
            obj(d, "sessions");
            obj(d, "providers");
            arr(d, "models");
            arr(d, "local_models");
            arr(d, "custom_skills");
            arr(d, "custom_tools");
            JSONObject mcp = obj(d, "mcp");
            mcp.put("servers", obj(mcp, "servers"));
            obj(d, "env");
            obj(d, "chats");
            arr(d, "projects");
            obj(d, "modalities");
            if (!d.has("default_model")) d.put("default_model", "");
            if (!d.has("seeded")) d.put("seeded", false);
            if (!d.has("seed_version")) d.put("seed_version", 0);
        } catch (Exception ignored) { }
    }

    static JSONObject db() {
        synchronized (LOCK) {
            if (app == null) throw new IllegalStateException("TitanStore not initialized");
            if (masterKey == null) masterKey = loadOrCreateMasterKey();
            if (db == null) {
                db = read();
                ensureShape(db);
                decryptSecretsInPlace(db);
            }
            return db;
        }
    }

    static void save() {
        synchronized (LOCK) {
            if (!storageHealthy) return;
            try {
                ensureShape(db);
                byte[] bytes = snapshotWithEncryptedSecrets(db).toString()
                        .getBytes(StandardCharsets.UTF_8);
                File f = dbFile();
                File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    out.write(bytes);
                    out.flush();
                }
                if (!tmp.renameTo(f)) {
                    try (FileOutputStream direct = new FileOutputStream(f)) {
                        direct.write(bytes);
                    }
                    tmp.delete();
                }
                maybeRotateDailyBackup(bytes);
            } catch (Exception ignored) { }
        }
    }

    /** Creates one automatic daily backup of the encrypted DB and retains the newest 7. */
    private static void maybeRotateDailyBackup(byte[] encryptedDbBytes) {
        try {
            File dir = backups();
            String day = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
            File today = new File(dir, "titan-db-" + day + ".json");
            if (today.isFile()) return;
            try (FileOutputStream out = new FileOutputStream(today)) {
                out.write(encryptedDbBytes);
            }
            File[] all = dir.listFiles((d, name) -> name.startsWith("titan-db-") && name.endsWith(".json"));
            if (all != null && all.length > 7) {
                Arrays.sort(all, Comparator.comparing(File::getName));
                for (int i = 0; i < all.length - 7; i++) all[i].delete();
            }
        } catch (Exception ignored) { }
    }

    static JSONObject obj(JSONObject parent, String key) {
        JSONObject o = parent.optJSONObject(key);
        if (o == null) {
            o = new JSONObject();
            try { parent.put(key, o); } catch (Exception ignored) { }
        }
        return o;
    }

    static JSONArray arr(JSONObject parent, String key) {
        JSONArray a = parent.optJSONArray(key);
        if (a == null) {
            a = new JSONArray();
            try { parent.put(key, a); } catch (Exception ignored) { }
        }
        return a;
    }

    static long now() {
        return System.currentTimeMillis() / 1000L;
    }

    static String id() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    static boolean validId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    static String cleanProject(String name, boolean create) throws Exception {
        String n = name == null ? "" : name.trim();
        while (n.startsWith(".")) n = n.substring(1);
        if (n.isEmpty()) return "";
        if (!PROJECT.matcher(n).matches()) throw new Exception("Bad project name");
        if (create) {
            File f = new File(projects(), n);
            if (!f.exists()) f.mkdirs();
        }
        return n;
    }

    static File workspace(String project) throws Exception {
        String p = cleanProject(project, true);
        File base = projects().getCanonicalFile();
        File dir = p.isEmpty() ? base : new File(base, p).getCanonicalFile();
        if (!inside(base, dir)) throw new Exception("Path is outside the workspace");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    static File safeFile(String project, String relative) throws Exception {
        File base = workspace(project);
        File target = new File(base, relative == null ? "" : relative).getCanonicalFile();
        if (!inside(base, target)) throw new Exception("Path is outside the workspace");
        return target;
    }

    private static boolean inside(File base, File target) {
        String b = base.getAbsolutePath();
        String t = target.getAbsolutePath();
        return t.equals(b) || t.startsWith(b + File.separator);
    }

    static String sha256(String value) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            byte[] out = d.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder s = new StringBuilder();
            for (byte b : out) s.append(String.format(Locale.US, "%02x", b));
            return s.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /** Hashes a password with scrypt matching Titan's auth.py record format. */
    static String hashPasswordScrypt(String password) {
        byte[] salt = new byte[16];
        RNG.nextBytes(salt);
        byte[] derived = Scrypt.derive(password.getBytes(StandardCharsets.UTF_8),
                salt, SCRYPT_AUTH_N, SCRYPT_R, SCRYPT_P, 32);
        return "scrypt$" + SCRYPT_AUTH_N + "$" + SCRYPT_R + "$" + SCRYPT_P + "$"
                + hex(salt) + "$" + hex(derived);
    }

    /** Verifies scrypt or legacy PBKDF2WithHmacSHA256 admin records in constant time. */
    static boolean verifyPassword(String password, JSONObject admin) {
        if (password == null || admin == null) return false;
        String stored = admin.optString("hash", "");
        if (stored.startsWith("scrypt$")) {
            String[] parts = stored.split("\\$");
            if (parts.length != 6) return false;
            try {
                int n = Integer.parseInt(parts[1]);
                int r = Integer.parseInt(parts[2]);
                int p = Integer.parseInt(parts[3]);
                byte[] salt = hex(parts[4]);
                String got = hex(Scrypt.derive(password.getBytes(StandardCharsets.UTF_8), salt, n, r, p, 32));
                return secureEquals(got, parts[5]);
            } catch (Exception e) {
                return false;
            }
        }
        String saltHex = admin.optString("salt", "");
        if (saltHex.isEmpty() || stored.isEmpty()) return false;
        return secureEquals(passwordHash(password, saltHex), stored);
    }

    static String passwordHash(String password, String saltHex) {
        try {
            byte[] salt = hex(saltHex);
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 120000, 256);
            byte[] out = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return hex(out);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Seals an encrypted backup in Titan's desktop-compatible PTB2 format:
     * "PTB2" || salt(16) || nonce(12) || AES-256-GCM(scrypt(pass,salt,32768,8,1,32), zlib(json), aad="PTB2"||salt)
     */
    static byte[] sealPtb2Backup(byte[] jsonUtf8, String passphrase) throws Exception {
        byte[] salt = new byte[16];
        byte[] nonce = new byte[12];
        RNG.nextBytes(salt);
        RNG.nextBytes(nonce);
        byte[] aad = new byte[20];
        System.arraycopy(PTB2_MAGIC, 0, aad, 0, 4);
        System.arraycopy(salt, 0, aad, 4, 16);
        byte[] compressed = zlibCompress(jsonUtf8);
        byte[] key = Scrypt.derive(passphrase.getBytes(StandardCharsets.UTF_8),
                salt, SCRYPT_BACKUP_N, SCRYPT_R, SCRYPT_P, 32);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(aad);
        byte[] ct = cipher.doFinal(compressed);
        ByteArrayOutputStream out = new ByteArrayOutputStream(20 + 12 + ct.length);
        out.write(aad);
        out.write(nonce);
        out.write(ct);
        return out.toByteArray();
    }

    /** Decrypts a desktop or Android Titan PTB2 encrypted backup file. */
    static byte[] openPtb2Backup(byte[] blob, String passphrase) throws Exception {
        if (blob == null || blob.length < 48
                || blob[0] != 'P' || blob[1] != 'T' || blob[2] != 'B' || blob[3] != '2') {
            throw new Exception("Not a HEROES PTB2 backup");
        }
        byte[] aad = Arrays.copyOfRange(blob, 0, 20);
        byte[] salt = Arrays.copyOfRange(blob, 4, 20);
        byte[] nonce = Arrays.copyOfRange(blob, 20, 32);
        byte[] ct = Arrays.copyOfRange(blob, 32, blob.length);
        byte[] key = Scrypt.derive(passphrase.getBytes(StandardCharsets.UTF_8),
                salt, SCRYPT_BACKUP_N, SCRYPT_R, SCRYPT_P, 32);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(aad);
        byte[] compressed = cipher.doFinal(ct);
        return zlibDecompress(compressed);
    }

    private static byte[] zlibCompress(byte[] input) {
        Deflater deflater = new Deflater(6);
        deflater.setInput(input);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(128, input.length / 2));
        byte[] buf = new byte[8192];
        while (!deflater.finished()) {
            int n = deflater.deflate(buf);
            if (n > 0) out.write(buf, 0, n);
        }
        deflater.end();
        return out.toByteArray();
    }

    private static byte[] zlibDecompress(byte[] input) throws Exception {
        Inflater inflater = new Inflater();
        inflater.setInput(input);
        ByteArrayOutputStream out = new ByteArrayOutputStream(input.length * 2);
        byte[] buf = new byte[8192];
        try {
            while (!inflater.finished()) {
                int n = inflater.inflate(buf);
                if (n > 0) out.write(buf, 0, n);
                else if (inflater.needsInput() || inflater.needsDictionary()) break;
                if (out.size() > 64 * 1024 * 1024) throw new Exception("Backup archive too large");
            }
        } finally {
            inflater.end();
        }
        return out.toByteArray();
    }

    static String randomHex(int bytes) {
        byte[] b = new byte[bytes];
        RNG.nextBytes(b);
        return hex(b);
    }

    static byte[] hex(String s) {
        int n = s.length();
        byte[] out = new byte[n / 2];
        for (int i = 0; i < n; i += 2) out[i / 2] = (byte) Integer.parseInt(s.substring(i, i + 2), 16);
        return out;
    }

    static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte x : b) s.append(String.format(Locale.US, "%02x", x));
        return s.toString();
    }

    static boolean secureEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int r = 0;
        for (int i = 0; i < a.length(); i++) r |= a.charAt(i) ^ b.charAt(i);
        return r == 0;
    }

    static List<JSONObject> objects(JSONArray a) {
        List<JSONObject> out = new ArrayList<>();
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) out.add(o);
        }
        return out;
    }

    static void sortByUpdated(List<JSONObject> chats) {
        Collections.sort(chats, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject a, JSONObject b) {
                boolean ap = a.optBoolean("pinned"), bp = b.optBoolean("pinned");
                if (ap != bp) return ap ? -1 : 1;
                return Long.compare(b.optLong("updated"), a.optLong("updated"));
            }
        });
    }
}
