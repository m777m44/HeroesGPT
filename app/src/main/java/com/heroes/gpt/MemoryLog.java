package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * v8.3 — السجل المذكّر: يتذكّر كل شيء تم عمله داخل التطبيق
 * (رفع GitHub، محادثات محفوظة، بحث، إنجازات، تحديثات).
 * تخزين JSON في filesDir/data/memory_log.json — أحدث أولاً — سقف 500 سجل.
 */
public final class MemoryLog {

    public static class Entry {
        public long time;
        public String type;   // upload | chat | search | repo | achievement | update | login
        public String icon;   // إيموجي صغير
        public String title;
        public String detail;
        public String url;    // رابط اختياري (مثلاً المستودع)
        public int files;
        public int failed;
    }

    private static final int MAX = 500;
    private static final Object LOCK = new Object();

    private MemoryLog() { }

    private static File file(Context c) {
        File dir = new File(c.getFilesDir(), "data");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "memory_log.json");
    }

    /** إضافة سجل عام */
    public static void log(Context c, String type, String icon, String title, String detail, String url) {
        Entry e = new Entry();
        e.time = System.currentTimeMillis();
        e.type = type == null ? "note" : type;
        e.icon = icon == null ? "•" : icon;
        e.title = title == null ? "" : title;
        e.detail = detail == null ? "" : detail;
        e.url = url == null ? "" : url;
        append(c, e);
    }

    /** سجل رفع GitHub (يغذّي الإحصاءات والإنجازات) */
    public static void logUpload(Context c, String repo, String branch, int uploaded, int failed, String url) {
        Entry e = new Entry();
        e.time = System.currentTimeMillis();
        e.type = "upload";
        e.icon = failed > 0 ? "⚠️" : "✅";
        e.title = repo + " • " + branch;
        e.detail = failed > 0
                ? "رفع " + uploaded + " من " + (uploaded + failed) + " ملف"
                : "رفع " + uploaded + " ملف";
        e.url = url == null ? "" : url;
        e.files = uploaded;
        e.failed = failed;
        append(c, e);
    }

    private static void append(Context c, Entry e) {
        synchronized (LOCK) {
            try {
                List<Entry> all = read(c);
                all.add(0, e);
                while (all.size() > MAX) all.remove(all.size() - 1);
                JSONArray arr = new JSONArray();
                for (Entry x : all) {
                    JSONObject o = new JSONObject();
                    o.put("t", x.time);
                    o.put("type", x.type);
                    o.put("icon", x.icon);
                    o.put("title", x.title);
                    o.put("detail", x.detail);
                    o.put("url", x.url);
                    o.put("files", x.files);
                    o.put("failed", x.failed);
                    arr.put(o);
                }
                FileOutputStream fo = new FileOutputStream(file(c));
                fo.write(arr.toString().getBytes("UTF-8"));
                fo.close();
            } catch (Exception ignored) { }
        }
    }

    /** السجل كاملًا — الأحدث أولاً */
    public static List<Entry> entries(Context c) {
        synchronized (LOCK) {
            return read(c);
        }
    }

    private static List<Entry> read(Context c) {
        List<Entry> out = new ArrayList<>();
        try {
            File f = file(c);
            if (!f.exists()) return out;
            FileInputStream fi = new FileInputStream(f);
            byte[] buf = new byte[(int) Math.min(f.length(), 4L * 1024 * 1024)];
            int n = fi.read(buf);
            fi.close();
            if (n <= 0) return out;
            JSONArray arr = new JSONArray(new String(buf, 0, n, "UTF-8"));
            for (int i = 0; i < arr.length() && i < MAX; i++) {
                JSONObject o = arr.getJSONObject(i);
                Entry e = new Entry();
                e.time = o.optLong("t", 0L);
                e.type = o.optString("type", "note");
                e.icon = o.optString("icon", "•");
                e.title = o.optString("title", "");
                e.detail = o.optString("detail", "");
                e.url = o.optString("url", "");
                e.files = o.optInt("files", 0);
                e.failed = o.optInt("failed", 0);
                out.add(e);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static void clear(Context c) {
        synchronized (LOCK) {
            try { file(c).delete(); } catch (Exception ignored) { }
        }
    }

    /** إحصاءات: [عدد الرفوعات، عدد الملفات، نسبة النجاح٪، عدد السجلات] */
    public static int[] stats(Context c) {
        int uploads = 0, files = 0, ok = 0, total = 0;
        for (Entry e : entries(c)) {
            if ("upload".equals(e.type)) {
                uploads++;
                files += e.files;
                total += e.files + e.failed;
                ok += e.files;
            }
        }
        int rate = total == 0 ? 100 : Math.round(ok * 100f / total);
        return new int[]{uploads, files, rate, 0};
    }

    /** عدد المستودعات المختلفة التي لمسها المستخدم بالرفع (لإنجاز 10 مستودعات) */
    public static int distinctUploadRepos(Context c) {
        Set<String> repos = new HashSet<>();
        for (Entry e : entries(c)) {
            if ("upload".equals(e.type) && e.title.contains(" • ")) {
                repos.add(e.title.substring(0, e.title.indexOf(" • ")));
            }
        }
        return repos.size();
    }

    /** تاريخ مقروء بالعربية: d MMM yyyy • HH:mm */
    public static String dateStr(long millis) {
        return new SimpleDateFormat("d MMM yyyy • HH:mm", new Locale("ar")).format(new Date(millis));
    }

    /** تاريخ قصير: yyyy/MM/dd — HH:mm (كما في سجل النشاط الأصلي) */
    public static String dateShort(long millis) {
        return new SimpleDateFormat("yyyy/MM/dd — HH:mm", Locale.US).format(new Date(millis));
    }
}
