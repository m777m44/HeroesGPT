package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * مساحة العمل: الملفات التي ينشئها الوكيل من كتل الكود، محفوظة على الجهاز لكل مشروع.
 */
public final class Workspace {

    public static final String DEFAULT = "default";

    public static class WsFile {
        public String project = DEFAULT;
        public String name = "";
        public String content = "";
        public long updatedAt;
    }

    private Workspace() { }

    private static File base(Context c) {
        File d = new File(c.getFilesDir(), "workspace");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File dir(Context c, String project) {
        File d = new File(base(c), safe(project));
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static String safe(String s) {
        if (s == null || s.trim().isEmpty()) return DEFAULT;
        String r = s.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        return r.isEmpty() ? DEFAULT : r;
    }

    private static String safeName(String s) {
        if (s == null || s.trim().isEmpty()) return "file.txt";
        String r = s.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        if (r.equals(".") || r.equals("..")) r = "file.txt";
        return r.isEmpty() ? "file.txt" : r;
    }

    public static String currentProject(Context c) {
        String p = Stores.setting(c, "t_project");
        return p.isEmpty() ? DEFAULT : p;
    }

    public static void setCurrentProject(Context c, String p) {
        Stores.setSetting(c, "t_project", safe(p));
    }

    public static List<String> projects(Context c) {
        List<String> out = new ArrayList<>();
        try {
            String raw = Stores.setting(c, "t_projects");
            JSONArray a = new JSONArray(raw.isEmpty() ? "[]" : raw);
            for (int i = 0; i < a.length(); i++) {
                String p = a.optString(i, "");
                if (!p.isEmpty() && !out.contains(p)) out.add(p);
            }
        } catch (Exception ignored) {
        }
        File[] fs = base(c).listFiles();
        if (fs != null) {
            for (File f : fs) {
                if (f.isDirectory() && !out.contains(f.getName())) out.add(f.getName());
            }
        }
        if (!out.contains(DEFAULT)) out.add(0, DEFAULT);
        return out;
    }

    public static void addProject(Context c, String name) {
        String p = safe(name);
        List<String> list = projects(c);
        if (!list.contains(p)) list.add(p);
        saveProjects(c, list);
        dir(c, p);
    }

    private static void saveProjects(Context c, List<String> list) {
        try {
            JSONArray a = new JSONArray();
            for (String p : list) a.put(p);
            Stores.setSetting(c, "t_projects", a.toString());
        } catch (Exception ignored) {
        }
    }

    public static WsFile save(Context c, String project, String name, String content) {
        String n = safeName(name);
        File f = new File(dir(c, project), n);
        try {
            FileOutputStream out = new FileOutputStream(f);
            out.write((content == null ? "" : content).getBytes(StandardCharsets.UTF_8));
            out.close();
        } catch (Exception e) {
            return null;
        }
        WsFile r = new WsFile();
        r.project = safe(project);
        r.name = n;
        r.content = content == null ? "" : content;
        r.updatedAt = f.lastModified();
        return r;
    }

    public static List<WsFile> list(Context c, String project) {
        List<WsFile> out = new ArrayList<>();
        File[] fs = dir(c, project).listFiles();
        if (fs == null) return out;
        Arrays.sort(fs, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        for (File f : fs) {
            if (!f.isFile()) continue;
            WsFile e = new WsFile();
            e.project = safe(project);
            e.name = f.getName();
            e.content = read(c, project, f.getName());
            e.updatedAt = f.lastModified();
            out.add(e);
        }
        return out;
    }

    public static String read(Context c, String project, String name) {
        try {
            File f = new File(dir(c, project), safeName(name));
            if (!f.exists()) return "";
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[(int) f.length()];
            int n = in.read(buf);
            in.close();
            return new String(buf, 0, Math.max(n, 0), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    public static void delete(Context c, String project, String name) {
        new File(dir(c, project), safeName(name)).delete();
    }

    public static String ext(String name) {
        if (name == null) return "FILE";
        int i = name.lastIndexOf('.');
        if (i < 0 || i == name.length() - 1) return "FILE";
        return name.substring(i + 1).toUpperCase();
    }

    public static String sizeLabel(String content) {
        int n = content == null ? 0 : content.length();
        if (n < 1024) return n + " B";
        return String.format(java.util.Locale.US, "%.1f KB", n / 1024f);
    }

    /** عدد الملفات في مشروع. */
    public static int count(Context c, String project) {
        File[] fs = dir(c, project).listFiles();
        if (fs == null) return 0;
        int n = 0;
        for (File f : fs) if (f.isFile()) n++;
        return n;
    }

}
