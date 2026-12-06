package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Private persistent store for the Titan workspace, account and chat surface. */
final class TitanStore {
    private static final Object LOCK = new Object();
    private static final Pattern ID = Pattern.compile("^[a-f0-9]{12}$");
    private static final Pattern PROJECT = Pattern.compile("^[^\\x00-\\x1f<>:\"/\\\\|?*]{1,60}$");
    private static JSONObject db;
    private static Context app;
    private static volatile boolean storageHealthy = true;

    private TitanStore() { }

    static void init(Context c) {
        synchronized (LOCK) {
            app = c.getApplicationContext();
            if (db == null) db = read();
            ensureShape(db);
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

    private static File vaultFile() {
        return new File(root(), "db.vault");
    }

    private static JSONObject read() {
        try {
            File encrypted = vaultFile();
            if (encrypted.isFile()) {
                byte[] sealed = readWhole(encrypted);
                return new JSONObject(new String(TitanVault.openDatabase(app, sealed),
                        StandardCharsets.UTF_8));
            }
            // One-time migration from the early Android Titan adapter, which
            // wrote plaintext JSON before the encrypted store was introduced.
            File legacy = dbFile();
            if (!legacy.exists()) return new JSONObject();
            byte[] data = readWhole(legacy);
            return new JSONObject(new String(data, StandardCharsets.UTF_8));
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
            throw new java.io.IOException("Titan database is too large to open safely");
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
        obj(d, "admin");
        obj(d, "sessions");
        obj(d, "providers");
        arr(d, "models");
        arr(d, "local_models");
        arr(d, "custom_skills");
        arr(d, "custom_tools");
        obj(d, "mcp");
        put(obj(d, "mcp"), "servers", obj(obj(d, "mcp"), "servers"));
        obj(d, "env");
        obj(d, "chats");
        arr(d, "projects");
        obj(d, "modalities");
        if (!d.has("default_model")) put(d, "default_model", "");
        if (!d.has("seeded")) put(d, "seeded", false);
    }

    static JSONObject db() {
        synchronized (LOCK) {
            if (app == null) throw new IllegalStateException("TitanStore not initialized");
            if (db == null) {
                db = read();
                ensureShape(db);
            }
            return db;
        }
    }

    static void save() {
        synchronized (LOCK) {
            if (!storageHealthy) return;
            try {
                ensureShape(db);
                byte[] sealed = TitanVault.sealDatabase(app,
                        db.toString().getBytes(StandardCharsets.UTF_8));
                File f = vaultFile();
                File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
                FileOutputStream out = new FileOutputStream(tmp);
                out.write(sealed);
                out.flush();
                out.getFD().sync();
                out.close();
                if (!tmp.renameTo(f)) {
                    FileOutputStream direct = new FileOutputStream(f);
                    direct.write(sealed);
                    direct.close();
                    tmp.delete();
                }
                File legacy = dbFile();
                if (legacy.exists()) legacy.delete();
            } catch (Exception ignored) { }
        }
    }

    private static void put(JSONObject parent, String key, Object value) {
        try { parent.put(key, value); } catch (Exception ignored) { }
    }

    static JSONObject obj(JSONObject parent, String key) {
        JSONObject o = parent.optJSONObject(key);
        if (o == null) {
            o = new JSONObject();
            put(parent, key, o);
        }
        return o;
    }

    static JSONArray arr(JSONObject parent, String key) {
        JSONArray a = parent.optJSONArray(key);
        if (a == null) {
            a = new JSONArray();
            put(parent, key, a);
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

    /** New Titan-compatible scrypt password record. */
    static String passwordRecord(String password) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] hash = Scrypt.derive(password.getBytes(StandardCharsets.UTF_8), salt,
                1 << 15, 8, 1, 32);
        return "scrypt$32768$8$1$" + hex(salt) + "$" + hex(hash);
    }

    /** Verify both current scrypt records and the early adapter's PBKDF2 records. */
    static boolean passwordMatches(String password, String stored, String legacySaltHex) {
        try {
            if (stored != null && stored.startsWith("scrypt$")) {
                String[] p = stored.split("\\$");
                if (p.length != 6) return false;
                int n = Integer.parseInt(p[1]), r = Integer.parseInt(p[2]), rounds = Integer.parseInt(p[3]);
                byte[] hash = Scrypt.derive(password.getBytes(StandardCharsets.UTF_8),
                        hex(p[4]), n, r, rounds, 32);
                return secureEquals(hex(hash), p[5]);
            }
            if (stored == null || legacySaltHex == null) return false;
            byte[] salt = hex(legacySaltHex);
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 120000, 256);
            byte[] out = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return secureEquals(hex(out), stored);
        } catch (Exception e) {
            return false;
        }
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

    static String randomHex(int bytes) {
        byte[] b = new byte[bytes];
        new SecureRandom().nextBytes(b);
        return hex(b);
    }

    static byte[] hex(String s) {
        int n = s.length();
        byte[] out = new byte[n / 2];
        for (int i = 0; i < n; i += 2) out[i / 2] = (byte) Integer.parseInt(s.substring(i, i + 2), 16);
        return out;
    }

    static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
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