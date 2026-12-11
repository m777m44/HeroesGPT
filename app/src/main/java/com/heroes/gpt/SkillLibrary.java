package com.heroes.gpt;

import android.content.Context;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Browsable reference playbooks, not executable native tools. */
final class SkillLibrary {
    static final class Entry {
        final String name, description, path;
        Entry(String name, String description, String path) {
            this.name = name; this.description = description; this.path = path;
        }
    }
    private static volatile List<Entry> cache;
    private SkillLibrary() {}

    static List<Entry> catalog(Context context) {
        List<Entry> current = cache;
        if (current != null) return current;
        synchronized (SkillLibrary.class) {
            if (cache != null) return cache;
            List<Entry> result = new ArrayList<>();
            try (InputStream in = context.getAssets().open("titan/skills-index.json")) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192]; int n;
                while ((n = in.read(buffer)) != -1 && bytes.size() < 512 * 1024) bytes.write(buffer, 0, n);
                JSONArray index = new JSONArray(bytes.toString("UTF-8"));
                for (int i = 0; i < index.length(); i++) {
                    JSONObject item = index.optJSONObject(i);
                    if (item == null) continue;
                    String name = item.optString("name"), path = item.optString("path");
                    if (!name.matches("[A-Za-z0-9_-]{1,100}")
                            || !path.startsWith("dark-ps_Titan/ps/prompts/skills/")
                            || path.contains("..") || !path.endsWith(".md")) continue;
                    result.add(new Entry(name, item.optString("description", ""), path));
                }
            } catch (Exception ignored) { }
            result.add(new Entry("od-frontend-design", "Open Design: interface layout, typography and visual design.", "open-design/skills/frontend-design.md"));
            result.add(new Entry("od-design-brief", "Open Design: a structured design brief.", "open-design/skills/design-brief.md"));
            result.add(new Entry("od-design-review", "Open Design: visual review and refinement.", "open-design/skills/design-review.md"));
            result.add(new Entry("od-apple-hig", "Open Design: mobile interface guidance.", "open-design/skills/apple-hig.md"));
            result.add(new Entry("od-color-expert", "Open Design: color and palette guidance.", "open-design/skills/color-expert.md"));
            cache = Collections.unmodifiableList(result);
            return cache;
        }
    }

    /** Bounded offline references; untrusted instructions are fenced, never executed. */
    static String references(Context context, String goal, List<String> selected) {
        if (context == null || Api.CANCEL.get() || Thread.currentThread().isInterrupted()
                || !SkillsSheet.autoMode(context)) return "";
        List<Entry> entries = catalog(context);
        java.util.Set<String> disabled = SkillsSheet.disabledReferences(context);
        Map<String, Entry> byName = new LinkedHashMap<>();
        for (Entry entry : entries) byName.put(entry.name, entry);
        LinkedHashMap<String, Entry> picked = new LinkedHashMap<>();
        if (selected != null) for (String name : selected) {
            Entry e = byName.get(name);
            if (e != null && !disabled.contains(e.name) && picked.size() < 3) picked.put(e.name, e);
        }
        String g = goal == null ? "" : goal.toLowerCase(Locale.ROOT);
        if (picked.size() < 3 && (g.contains("تصميم") || g.contains("واجهة") || g.contains("تطبيق")
                || g.contains("موقع") || g.contains("design") || g.contains("website") || g.contains(" ui ") || g.contains(" app"))) {
            Entry e = byName.get("od-frontend-design");
            if (e != null && !disabled.contains(e.name)) picked.put(e.name, e);
        }
        List<String> candidates = new ArrayList<>();
        for (Entry e : entries) if (!e.name.startsWith("od-")) candidates.add(e.name);
        for (String name : ReferencePolicy.matching(goal, candidates, disabled, 3)) {
            if (picked.size() >= 3) break;
            Entry e = byName.get(name);
            if (e != null && !disabled.contains(e.name)) picked.putIfAbsent(name, e);
        }
        if (picked.isEmpty()) return "";
        Map<String, String> content = new HashMap<>();
        for (Entry e : picked.values()) {
            if (!e.path.startsWith("open-design/")) continue;
            try (InputStream in = context.getAssets().open(e.path)) {
                content.put(e.name, readLimited(in, 6000));
            } catch (Exception ignored) { }
        }
        Map<String, String> wanted = new HashMap<>();
        for (Entry e : picked.values()) if (!e.path.startsWith("open-design/")) wanted.put(e.path, e.name);
        if (!wanted.isEmpty()) {
            long start = SystemClock.elapsedRealtime();
            try (TarArchiveInputStream tar = new TarArchiveInputStream(new XZCompressorInputStream(
                    context.getAssets().open("repos/titan-bundle.tar.xz")))) {
                TarArchiveEntry item;
                while (!wanted.isEmpty() && !Api.CANCEL.get() && !Thread.currentThread().isInterrupted()
                        && SystemClock.elapsedRealtime() - start < 5000 && (item = tar.getNextTarEntry()) != null) {
                    String name = wanted.remove(item.getName());
                    if (name != null && item.isFile() && item.getSize() > 0 && item.getSize() <= 128 * 1024) {
                        content.put(name, readLimited(tar, 6000));
                    }
                }
            } catch (Exception ignored) { }
        }
        StringBuilder out = new StringBuilder();
        for (Entry e : picked.values()) {
            String text = content.get(e.name);
            if (text != null && !text.isEmpty()) {
                out.append(BuddyUntrusted.fenced("skill_reference:" + e.name, text)).append("\n\n");
            }
        }
        return out.toString();
    }

    private static String readLimited(InputStream in, int max) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[2048];
        while (out.size() < max) {
            int n = in.read(buffer, 0, Math.min(buffer.length, max - out.size()));
            if (n < 0) break;
            out.write(buffer, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
