package com.heroes.gpt;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves only explicitly linked local assets, preserving script order and document scope. */
public final class WebPreviewResolver {
    public static final class File {
        public final String path, content;
        public File(String path, String content) { this.path = path; this.content = content; }
    }
    private static final Pattern TAG = Pattern.compile("(?is)<link\\b[^>]*>|<script\\b[^>]*>\\s*</script\\s*>");
    private static final Pattern ATTR = Pattern.compile("(?is)\\b(href|src|rel|type)\\s*=\\s*([\"'])(.*?)\\2");
    private WebPreviewResolver() {}

    public static String inline(String html, String entry, List<File> files) {
        Matcher tags = TAG.matcher(html);
        StringBuffer result = new StringBuffer();
        while (tags.find()) {
            String tag = tags.group(), src = null, rel = "", type = "";
            Matcher attrs = ATTR.matcher(tag);
            while (attrs.find()) {
                String name = attrs.group(1).toLowerCase(Locale.US);
                if ("src".equals(name) || "href".equals(name)) src = attrs.group(3);
                if ("rel".equals(name)) rel = attrs.group(3);
                if ("type".equals(name)) type = attrs.group(3);
            }
            boolean script = tag.regionMatches(true, 0, "<script", 0, 7);
            // Module imports have their own resolution rules; do not silently change semantics.
            if ((!script && !rel.equalsIgnoreCase("stylesheet")) || (script && type.equalsIgnoreCase("module"))) {
                tags.appendReplacement(result, Matcher.quoteReplacement(tag)); continue;
            }
            File f = find(entry, src, files);
            String replacement = tag;
            if (f != null) {
                // Preserve executable source unchanged, other than escaping an HTML closing tag.
                String content = f.content.replaceAll(script ? "(?i)</script" : "(?i)</style", script ? "<\\\\/script" : "<\\\\/style");
                replacement = script ? "<script>\n" + content + "\n</script>" : "<style>\n" + content + "\n</style>";
            }
            tags.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        tags.appendTail(result);
        return result.toString();
    }

    private static File find(String entry, String src, List<File> files) {
        if (src == null || src.isEmpty() || src.startsWith("/") || src.startsWith("#")
                || src.startsWith("//") || src.matches("(?i)^[a-z][a-z0-9+.-]*:.*")) return null;
        int query = src.indexOf('?'), hash = src.indexOf('#');
        if (query >= 0) src = src.substring(0, query);
        if (hash >= 0 && hash < src.length()) src = src.substring(0, hash);
        String base = entry == null ? "" : entry.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        base = slash < 0 ? "" : base.substring(0, slash + 1);
        String target = normalize(base + src);
        if (target == null || files == null) return null;
        File match = null;
        for (File f : files) {
            if (f != null && target.equals(normalize(f.path))) {
                if (match != null) return null; // ambiguous: never silently select an old version
                match = f;
            }
        }
        return match;
    }
    private static String normalize(String path) {
        if (path == null) return null;
        List<String> parts = new ArrayList<>();
        for (String part : path.replace('\\', '/').split("/")) {
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) { if (parts.isEmpty()) return null; parts.remove(parts.size() - 1); }
            else parts.add(part);
        }
        return String.join("/", parts);
    }
}
