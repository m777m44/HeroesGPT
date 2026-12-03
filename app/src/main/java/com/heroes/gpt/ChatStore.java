package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * تخزين المحادثات (التصميم الجديد): عنوان، نجوم، أرشفة، مشروع، ورسائل.
 */
public final class ChatStore {

    public static class Msg {
        public String role = "user";
        public String text = "";
        public String thought = "";
        public String model = "";
        public double seconds = 0;
        public String project = "";
        public List<String> files = new ArrayList<>();
        public transient boolean streaming = false;
        public transient boolean thoughtOpen = false;
        public transient boolean toolOpen = false;
        public transient long startedAt = 0;

        public Msg() { }

        public Msg(String role, String text) {
            this.role = role;
            this.text = text == null ? "" : text;
        }
    }

    public static class Chat {
        public String id;
        public String title = "";
        public long createdAt;
        public long updatedAt;
        public boolean starred = false;
        public boolean archived = false;
        public String project = Workspace.DEFAULT;
        public List<Msg> msgs = new ArrayList<>();
    }

    private ChatStore() { }

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "data/chats2");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static Chat newChat() {
        Chat ch = new Chat();
        ch.id = String.valueOf(System.currentTimeMillis());
        ch.createdAt = System.currentTimeMillis();
        ch.updatedAt = ch.createdAt;
        return ch;
    }

    public static List<Chat> list(Context c) {
        List<Chat> out = new ArrayList<>();
        File[] fs = dir(c).listFiles();
        if (fs != null) {
            for (File f : fs) {
                if (!f.getName().endsWith(".json")) continue;
                Chat ch = loadFile(f);
                if (ch != null && ch.id != null && !ch.id.isEmpty()) out.add(ch);
            }
        }
        Collections.sort(out, new Comparator<Chat>() {
            @Override
            public int compare(Chat a, Chat b) {
                return Long.compare(b.updatedAt, a.updatedAt);
            }
        });
        return out;
    }

    public static Chat load(Context c, String id) {
        if (id == null || id.isEmpty()) return null;
        return loadFile(new File(dir(c), id + ".json"));
    }

    private static Chat loadFile(File f) {
        try {
            if (!f.exists()) return null;
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[(int) f.length()];
            int n = in.read(buf);
            in.close();
            JSONObject o = new JSONObject(new String(buf, 0, Math.max(n, 0), StandardCharsets.UTF_8));
            return fromJson(o);
        } catch (Exception e) {
            return null;
        }
    }

    public static void save(Context c, Chat ch) {
        if (c == null || ch == null || ch.id == null || ch.id.isEmpty()) return;
        ch.updatedAt = System.currentTimeMillis();
        try {
            FileOutputStream out = new FileOutputStream(new File(dir(c), ch.id + ".json"));
            out.write(toJson(ch).toString().getBytes(StandardCharsets.UTF_8));
            out.close();
        } catch (Exception ignored) {
        }
    }

    public static void delete(Context c, String id) {
        if (id == null || id.isEmpty()) return;
        new File(dir(c), id + ".json").delete();
    }

    private static JSONObject toJson(Chat ch) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", ch.id);
        o.put("title", ch.title);
        o.put("createdAt", ch.createdAt);
        o.put("updatedAt", ch.updatedAt);
        o.put("starred", ch.starred);
        o.put("archived", ch.archived);
        o.put("project", ch.project);
        JSONArray a = new JSONArray();
        for (Msg m : ch.msgs) {
            JSONObject mo = new JSONObject();
            mo.put("role", m.role);
            mo.put("text", m.text);
            mo.put("thought", m.thought);
            mo.put("model", m.model);
            mo.put("seconds", m.seconds);
            mo.put("project", m.project);
            JSONArray fs = new JSONArray();
            for (String f : m.files) fs.put(f);
            mo.put("files", fs);
            a.put(mo);
        }
        o.put("msgs", a);
        return o;
    }

    private static Chat fromJson(JSONObject o) {
        Chat ch = new Chat();
        ch.id = o.optString("id", "");
        ch.title = o.optString("title", "");
        ch.createdAt = o.optLong("createdAt", 0);
        ch.updatedAt = o.optLong("updatedAt", 0);
        ch.starred = o.optBoolean("starred", false);
        ch.archived = o.optBoolean("archived", false);
        ch.project = o.optString("project", Workspace.DEFAULT);
        JSONArray a = o.optJSONArray("msgs");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                JSONObject mo = a.optJSONObject(i);
                if (mo == null) continue;
                Msg m = new Msg();
                m.role = mo.optString("role", "user");
                m.text = mo.optString("text", "");
                m.thought = mo.optString("thought", "");
                m.model = mo.optString("model", "");
                m.seconds = mo.optDouble("seconds", 0);
                m.project = mo.optString("project", "");
                JSONArray fs = mo.optJSONArray("files");
                if (fs != null) {
                    for (int j = 0; j < fs.length(); j++) m.files.add(fs.optString(j));
                }
                ch.msgs.add(m);
            }
        }
        return ch;
    }

    public static String exportMarkdown(Chat ch) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(ch.title == null || ch.title.isEmpty() ? "HeroesGPT" : ch.title).append("\n\n");
        for (Msg m : ch.msgs) {
            sb.append("user".equals(m.role) ? "### 🧑 أنت\n" : "### ⚡ HeroesGPT\n")
              .append(m.text).append("\n\n");
        }
        return sb.toString();
    }
}
