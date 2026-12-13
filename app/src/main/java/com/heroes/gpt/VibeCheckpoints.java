package com.heroes.gpt;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * v44 — checkpoint / undo for the files of the project in an open chat, completing the vibe-coding
 * loop: before the team edits code it saves a snapshot, and a failed run can be rolled back in one
 * step instead of leaving the project half-broken.
 *
 * <ul>
 *   <li>Checkpoints live in the app's private storage and never leave the device.</li>
 *   <li>Only the newest {@link #MAX_KEPT} are kept; oversized files are skipped, not stored.</li>
 *   <li>Damaged stored text yields an empty list, never a crash.</li>
 * </ul>
 */
public final class VibeCheckpoints {

    private VibeCheckpoints() { }

    /** Newest checkpoints kept on the device; older ones are dropped as new ones arrive. */
    public static final int MAX_KEPT = 10;
    /** A single file larger than this is skipped (a snapshot is for undo, not for backup). */
    private static final int MAX_FILE_BYTES = 512 * 1024;
    /** The whole snapshot stays under this; beyond it the create is refused with a clear message. */
    private static final int MAX_TOTAL_BYTES = 4 * 1024 * 1024;

    /** One saved moment of the chat project. */
    public static final class Snapshot {
        public final String id;
        public final String label;
        public final long at;
        public final Map<String, String> files;

        Snapshot(String id, String label, long at, Map<String, String> files) {
            this.id = id;
            this.label = label == null ? "" : label;
            this.at = at;
            this.files = files;
        }

        /** One-line human summary used in tool answers and step notes. */
        public String summary() {
            long bytes = 0;
            for (String v : files.values()) bytes += v == null ? 0 : v.getBytes(StandardCharsets.UTF_8).length;
            return id + " · " + label + " · " + files.size() + " ملفات · "
                    + (bytes < 1024 ? bytes + " B" : (bytes / 1024) + " KB");
        }
    }

    // ------------------------------------------------------------------ public api

    /** Saves a snapshot; returns it, or null when there was nothing to save or it was too big. */
    public static Snapshot create(Context c, Map<String, String> files, String label) {
        if (files == null || files.isEmpty()) return null;
        Map<String, String> clean = new LinkedHashMap<>();
        long total = 0;
        for (Map.Entry<String, String> e : files.entrySet()) {
            String path = e.getKey() == null ? "" : e.getKey().trim();
            String content = e.getValue() == null ? "" : e.getValue();
            if (path.isEmpty()) continue;
            int size = content.getBytes(StandardCharsets.UTF_8).length;
            if (size > MAX_FILE_BYTES) continue;
            total += size;
            if (total > MAX_TOTAL_BYTES) return null;
            clean.put(path, content);
        }
        if (clean.isEmpty()) return null;

        List<Snapshot> kept = new ArrayList<>(list(c));
        Snapshot snap = new Snapshot(newId(), label == null || label.trim().isEmpty() ? "checkpoint" : label.trim(),
                System.currentTimeMillis(), clean);
        kept.add(0, snap);
        while (kept.size() > MAX_KEPT) kept.remove(kept.size() - 1);
        save(c, kept);
        return snap;
    }

    /** Newest first. */
    public static List<Snapshot> list(Context c) {
        try {
            JSONArray arr = new JSONArray(readStore(c));
            List<Snapshot> out = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                Snapshot s = parse(arr.optJSONObject(i));
                if (s != null) out.add(s);
            }
            return out;
        } catch (Throwable t) {
            return new ArrayList<>();
        }
    }

    /** Finds one snapshot by id, or null. */
    public static Snapshot get(Context c, String id) {
        String want = id == null ? "" : id.trim();
        for (Snapshot s : list(c)) if (s.id.equals(want)) return s;
        return null;
    }

    /** Deletes every saved snapshot (used when the user wants a clean slate). */
    public static void clear(Context c) {
        try {
            store(c).delete();
        } catch (Throwable ignored) { }
    }

    // ------------------------------------------------------------------ storage

    private static File store(Context c) {
        File dir = new File(c.getApplicationContext().getFilesDir(), "vibe");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "checkpoints.json");
    }

    private static String readStore(Context c) {
        File f = store(c);
        if (!f.exists()) return "[]";
        try (FileInputStream in = new FileInputStream(f)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return "[]";
        }
    }

    private static void save(Context c, List<Snapshot> snaps) {
        try {
            JSONArray arr = new JSONArray();
            for (Snapshot s : snaps) {
                try {
                    JSONObject files = new JSONObject();
                    for (Map.Entry<String, String> e : s.files.entrySet()) files.put(e.getKey(), e.getValue());
                    arr.put(new JSONObject()
                            .put("id", s.id)
                            .put("label", s.label)
                            .put("at", s.at)
                            .put("files", files));
                } catch (Throwable ignored) { }
            }
            try (FileOutputStream out = new FileOutputStream(store(c))) {
                out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) { }
    }

    private static Snapshot parse(JSONObject o) {
        if (o == null) return null;
        String id = o.optString("id", "");
        if (id.isEmpty()) return null;
        JSONObject files = o.optJSONObject("files");
        Map<String, String> map = new LinkedHashMap<>();
        if (files != null) {
            java.util.Iterator<String> keys = files.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                String v = files.optString(k, "");
                map.put(k, v);
            }
        }
        return new Snapshot(id, o.optString("label", ""), o.optLong("at", 0L), map);
    }

    private static final java.util.concurrent.atomic.AtomicInteger SEQ =
            new java.util.concurrent.atomic.AtomicInteger(1);

    private static String newId() {
        return "cp_" + Long.toString(System.currentTimeMillis(), 36) + "_" + SEQ.getAndIncrement();
    }
}
