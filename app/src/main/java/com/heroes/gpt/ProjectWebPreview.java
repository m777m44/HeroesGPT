package com.heroes.gpt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Immutable in-memory text project for a WebView, without executing arbitrary unlinked files. */
final class ProjectWebPreview {
    private final Map<String, String> files;
    private final String entry;
    private final String error;

    private ProjectWebPreview(Map<String, String> files, String entry, String error) {
        this.files = Collections.unmodifiableMap(files);
        this.entry = entry;
        this.error = error;
    }

    static ProjectWebPreview create(List<CodeArtifacts.Artifact> artifacts, CodeArtifacts.Artifact focus) {
        Map<String, String> files = new LinkedHashMap<>();
        List<String> ambiguous = new ArrayList<>();
        List<CodeArtifacts.Artifact> all = new ArrayList<>();
        if (artifacts != null) all.addAll(artifacts);
        if (focus != null) {
            boolean replaced = false;
            for (int i = 0; i < all.size(); i++) {
                CodeArtifacts.Artifact a = all.get(i);
                if (a == focus || (a != null && a.id != null && focus.id != null && a.id.equals(focus.id))) {
                    all.set(i, focus); replaced = true; break;
                }
            }
            if (!replaced) all.add(focus);
        }
        for (CodeArtifacts.Artifact a : all) {
            if (a == null || a.content == null) continue;
            String path = safePath(a.fileName);
            if (path == null) continue;
            if (files.containsKey(path)) ambiguous.add(path);
            else files.put(path, a.content);
        }
        for (String duplicate : ambiguous) files.remove(duplicate);
        String focused = focus == null ? null : safePath(focus.fileName);
        String entry = null;
        if (focused != null && isHtml(focused)) {
            if (!files.containsKey(focused)) return new ProjectWebPreview(files, null, "ambiguous-entry");
            entry = focused;
        } else {
            for (String duplicate : ambiguous) {
                if (isIndex(duplicate)) return new ProjectWebPreview(files, null, "ambiguous-entry");
            }
            int bestDepth = Integer.MAX_VALUE;
            boolean tied = false;
            for (String path : files.keySet()) {
                if (!isIndex(path)) continue;
                int depth = path.length() - path.replace("/", "").length();
                if (depth < bestDepth) { entry = path; bestDepth = depth; tied = false; }
                else if (depth == bestDepth) tied = true;
            }
            if (tied) return new ProjectWebPreview(files, null, "ambiguous-entry");
            if (entry == null) {
                for (String path : files.keySet()) {
                    if (!isHtml(path)) continue;
                    if (entry != null) return new ProjectWebPreview(files, null, "ambiguous-entry");
                    entry = path;
                }
            }
        }
        if (entry == null) return new ProjectWebPreview(files, null, "no-entry");
        return new ProjectWebPreview(files, entry, "");
    }

    String entry() { return entry; }
    String error() { return error; }
    String content(String path) { String p = safePath(path); return p == null ? null : files.get(p); }

    static String safePath(String path) {
        if (path == null || path.isEmpty() || path.startsWith("/") || path.indexOf('\\') >= 0
                || path.indexOf('?') >= 0 || path.indexOf('#') >= 0 || path.indexOf(':') >= 0) return null;
        List<String> parts = new ArrayList<>();
        for (String part : path.split("/", -1)) {
            if (part.isEmpty() || ".".equals(part) || "..".equals(part)) return null;
            for (int i = 0; i < part.length(); i++) if (Character.isISOControl(part.charAt(i))) return null;
            parts.add(part);
        }
        return String.join("/", parts);
    }

    private static boolean isHtml(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        return p.endsWith(".html") || p.endsWith(".htm");
    }
    private static boolean isIndex(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        return p.equals("index.html") || p.equals("index.htm") || p.endsWith("/index.html") || p.endsWith("/index.htm");
    }
    static String mime(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (isHtml(p)) return "text/html";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".js") || p.endsWith(".mjs")) return "text/javascript";
        if (p.endsWith(".json") || p.endsWith(".map")) return "application/json";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".xml")) return "application/xml";
        return "text/plain";
    }
}
