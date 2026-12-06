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

    private static JSONObject read() {
        try {
            File f = dbFile();
            if (!f.exists()) return new JSONObject();
            byte[] data = new byte[(int) Math.min(f.length(), 16L * 1024 * 1024)];
            FileInputStream in = new FileInputStream(f);
            int off = 0, n;
            while (off < data.length && (n = in.read(data, off, data.length - off)) > 0) off += n;
            in.close();
            return new JSONObject(new String(data, 0, off, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new JSONObject();
        }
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
        obj(d, "mcp").put("servers", obj(obj(d, "mcp"), "servers"));
        obj(d, "env");
        obj(d, "chats");
        arr(d, "projects");
        obj(d, "modalities");
        if (!d.has("default_model")) d.put("default_model", "");
        if (!d.has("seeded")) d.put("seeded", false);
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
            try {
                ensureShape(db);
                File f = dbFile();
                File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
                FileOutputStream out = new FileOutputStream(tmp);
                out.write(db.toString().getBytes(StandardCharsets.UTF_8));
                out.flush();
                out.close();
                if (!tmp.renameTo(f)) {
                    FileOutputStream direct = new FileOutputStream(f);
                    direct.write(db.toString().getBytes(StandardCharsets.UTF_8));
                    direct.close();
                    tmp.delete();
                }
            } catch (Exception ignored) { }
        }
    }

    static JSONObject obj(JSONObject parent, String key) {
        JSONObject o = parent.optJSONObject(key);
        if (o == null) {
            o = new JSONObject();
            parent.put(key, o);
        }
        return o;
    }

    static JSONArray arr(JSONObject parent, String key) {
        JSONArray a = parent.optJSONArray(key);
        if (a == null) {
            a = new JSONArray();
            parent.put(key, a);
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