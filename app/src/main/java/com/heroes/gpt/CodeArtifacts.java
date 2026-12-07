package com.heroes.gpt;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HEROESGPT v14 — Smart code & document artifact extractor and auto-namer.
 * <p>
 * Converts fenced code blocks (and very long structured outputs) into tidy,
 * collapsible file cards automatically named according to the programming language,
 * class name, explicit header/comment, or XML/JSON structure.
 * <p>
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class CodeArtifacts {

    private CodeArtifacts() {}

    public static final class Artifact {
        public String id;
        public String fileName;
        public String language;   // display badge e.g. HTML, JAVA, PYTHON
        public String langKey;    // normalized key e.g. html, java, py
        public String ext;        // extension without dot
        public String icon;
        public int badgeColor;
        public String content;
        public int lines;
        public int sizeBytes;
        public boolean previewable;
        public boolean runnable;
        public boolean isDocument;

        public String sizeLabel() {
            if (sizeBytes < 1024) return sizeBytes + " B";
            return String.format(Locale.US, "%.1f KB", sizeBytes / 1024.0);
        }

        public String metaSummary() {
            return language + " · " + lines + (lines == 1 ? " line" : " lines") + " · " + sizeLabel();
        }
    }

    public static final class ParsedMessage {
        public String prose = "";
        public final List<Artifact> artifacts = new ArrayList<>();
        public String streamingFileName = null;
        public int streamingLines = 0;
    }

    private static final Pattern FENCE = Pattern.compile(
            "```([A-Za-z0-9_+\\-.#/:]*)([^\\n`]*)\\n([\\s\\S]*?)```");

    private static final Pattern EXPLICIT_FILE = Pattern.compile(
            "(?:file(?:name)?\\s*[:=]\\s*|path\\s*[:=]\\s*|[`\"'【\\[]?)?"
                    + "([A-Za-z0-9_\\-./]+\\.(?:html?|css|scss|less|jsx?|tsx?|mjs|cjs|java|kt|kts|xml|gradle|py|cpp|cc|cxx|hpp|c|h|cs|go|rs|php|dart|swift|rb|sql|json|ya?ml|toml|ini|sh|bash|zsh|bat|ps1|md|markdown|svg|txt|dockerfile|pro|properties|vue|svelte))"
                    + "[`\"'】\\]]?",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern JAVA_TYPE = Pattern.compile(
            "\\b(?:public\\s+|final\\s+|abstract\\s+)*(?:class|interface|enum|record)\\s+([A-Z][A-Za-z0-9_]*)\\b");
    private static final Pattern KT_TYPE = Pattern.compile(
            "\\b(?:data\\s+|sealed\\s+|open\\s+|abstract\\s+|internal\\s+)*(?:class|object|interface)\\s+([A-Z][A-Za-z0-9_]*)\\b");
    private static final Pattern HTML_TITLE = Pattern.compile("(?is)<title>\\s*([^<]{1,40})\\s*</title>");

    private static final Map<String, String[]> LANG_META = new HashMap<>();
    static {
        // key -> {ext, displayLabel, defaultBaseName, icon, hexColor}
        put("html", "html", "HTML", "index", "🌐", "#E44D26");
        put("htm", "html", "HTML", "index", "🌐", "#E44D26");
        put("css", "css", "CSS", "styles", "🎨", "#2965F1");
        put("scss", "scss", "SCSS", "styles", "🎨", "#CD6799");
        put("javascript", "js", "JS", "app", "⚡", "#D9A81E");
        put("js", "js", "JS", "app", "⚡", "#D9A81E");
        put("mjs", "js", "JS", "module", "⚡", "#D9A81E");
        put("jsx", "jsx", "JSX", "App", "⚛", "#00B4D8");
        put("typescript", "ts", "TS", "app", "🔷", "#3178C6");
        put("ts", "ts", "TS", "app", "🔷", "#3178C6");
        put("tsx", "tsx", "TSX", "App", "⚛", "#3178C6");
        put("java", "java", "JAVA", "MainActivity", "☕", "#E06C2A");
        put("kotlin", "kt", "KOTLIN", "MainActivity", "🟣", "#7F52FF");
        put("kt", "kt", "KOTLIN", "MainActivity", "🟣", "#7F52FF");
        put("kts", "kts", "GRADLE", "build.gradle", "🐘", "#02A09B");
        put("xml", "xml", "XML", "activity_main", "📱", "#F28B30");
        put("gradle", "gradle", "GRADLE", "build", "🐘", "#02A09B");
        put("groovy", "gradle", "GRADLE", "build", "🐘", "#02A09B");
        put("python", "py", "PYTHON", "main", "🐍", "#3776AB");
        put("py", "py", "PYTHON", "main", "🐍", "#3776AB");
        put("cpp", "cpp", "C++", "main", "⚙", "#00599C");
        put("c++", "cpp", "C++", "main", "⚙", "#00599C");
        put("cc", "cpp", "C++", "main", "⚙", "#00599C");
        put("c", "c", "C", "main", "⚙", "#5577AA");
        put("csharp", "cs", "C#", "Program", "♯", "#68217A");
        put("cs", "cs", "C#", "Program", "♯", "#68217A");
        put("c#", "cs", "C#", "Program", "♯", "#68217A");
        put("go", "go", "GO", "main", "🐹", "#00ADD8");
        put("golang", "go", "GO", "main", "🐹", "#00ADD8");
        put("rust", "rs", "RUST", "main", "🦀", "#CE422B");
        put("rs", "rs", "RUST", "main", "🦀", "#CE422B");
        put("php", "php", "PHP", "index", "🐘", "#777BB4");
        put("dart", "dart", "DART", "main", "🎯", "#0175C2");
        put("flutter", "dart", "DART", "main", "🎯", "#0175C2");
        put("swift", "swift", "SWIFT", "ContentView", "🕊", "#F05138");
        put("ruby", "rb", "RUBY", "main", "💎", "#CC342D");
        put("rb", "rb", "RUBY", "main", "💎", "#CC342D");
        put("sql", "sql", "SQL", "schema", "🗄", "#336791");
        put("json", "json", "JSON", "config", "{}", "#22A06B");
        put("yaml", "yml", "YAML", "config", "📋", "#CB171E");
        put("yml", "yml", "YAML", "config", "📋", "#CB171E");
        put("toml", "toml", "TOML", "config", "📋", "#9C4221");
        put("sh", "sh", "SHELL", "script", "💻", "#3FB950");
        put("bash", "sh", "BASH", "script", "💻", "#3FB950");
        put("shell", "sh", "SHELL", "script", "💻", "#3FB950");
        put("zsh", "sh", "SHELL", "script", "💻", "#3FB950");
        put("bat", "bat", "BAT", "run", "💻", "#4CAF50");
        put("powershell", "ps1", "PS1", "script", "💻", "#012456");
        put("svg", "svg", "SVG", "icon", "🖼", "#FFB13B");
        put("markdown", "md", "MD", "README", "📝", "#5C8DF6");
        put("md", "md", "MD", "README", "📝", "#5C8DF6");
        put("vue", "vue", "VUE", "App", "💚", "#42B883");
        put("svelte", "svelte", "SVELTE", "App", "🔥", "#FF3E00");
        put("properties", "properties", "PROPS", "gradle", "⚙", "#6E7681");
        put("pro", "pro", "PROGUARD", "proguard-rules", "🛡", "#6E7681");
        put("text", "txt", "TEXT", "notes", "📄", "#7D8590");
        put("txt", "txt", "TEXT", "notes", "📄", "#7D8590");
        put("plaintext", "txt", "TEXT", "notes", "📄", "#7D8590");
    }

    private static void put(String k, String ext, String label, String defBase, String icon, String hex) {
        LANG_META.put(k, new String[]{ext, label, defBase, icon, hex});
    }

    /**
     * Parses an AI message into clean summary prose and structured file artifacts.
     * Each message uses {@code messageKey} (e.g. index) to generate stable artifact IDs.
     */
    public static ParsedMessage parse(String raw, String messageKey) {
        ParsedMessage res = new ParsedMessage();
        if (raw == null || raw.isEmpty()) return res;

        Set<String> usedNames = new HashSet<>();
        StringBuilder proseBuf = new StringBuilder();
        Matcher m = FENCE.matcher(raw);
        int lastEnd = 0;
        int idx = 0;

        while (m.find()) {
            String before = raw.substring(lastEnd, m.start());
            String precedingLine = extractLastNonEmptyLine(before);
            String token1 = m.group(1) == null ? "" : m.group(1).trim();
            String token2 = m.group(2) == null ? "" : m.group(2).trim();
            String body = m.group(3) == null ? "" : m.group(3);
            if (body.endsWith("\n")) body = body.substring(0, body.length() - 1);

            // Detect explicit filename first, then infer language from filename or code content
            String explicit = findFileName(token1 + " " + token2);
            if (explicit == null) explicit = findFileName(precedingLine);
            if (explicit == null) explicit = findFileNameFromCodeHeader(body);

            String langKey = normalizeLang(token1, explicit, body);
            String[] meta = LANG_META.get(langKey);
            if (meta == null) meta = LANG_META.get("txt");

            String chosenName = explicit != null
                    ? cleanPath(explicit)
                    : inferFileName(langKey, meta, body, idx);
            chosenName = dedupe(chosenName, usedNames);
            usedNames.add(chosenName.toLowerCase(Locale.US));

            Artifact art = buildArtifact(messageKey + "#" + idx, chosenName, langKey, meta, body, false);
            res.artifacts.add(art);

            // Strip redundant standalone filename heading immediately preceding the fence
            String cleanedBefore = stripRedundantHeading(before, chosenName);
            proseBuf.append(cleanedBefore);
            if (proseBuf.length() > 0 && proseBuf.charAt(proseBuf.length() - 1) != '\n') {
                proseBuf.append('\n');
            }

            lastEnd = m.end();
            idx++;
        }

        String tail = raw.substring(lastEnd);
        // Handle an unclosed streaming ``` block gracefully (no giant raw dump mid-generation!)
        int openFence = tail.indexOf("```");
        if (openFence >= 0) {
            proseBuf.append(tail, 0, openFence);
            String openPart = tail.substring(openFence + 3);
            int nl = openPart.indexOf('\n');
            String hdr = nl >= 0 ? openPart.substring(0, nl).trim() : openPart.trim();
            String streamingCode = nl >= 0 ? openPart.substring(nl + 1) : "";
            String exp = findFileName(hdr);
            String lk = normalizeLang(hdr.split("\\s+")[0], exp, streamingCode);
            String[] mt = LANG_META.get(lk);
            if (mt == null) mt = LANG_META.get("txt");
            res.streamingFileName = exp != null ? cleanPath(exp) : (mt[2] + "." + mt[0]);
            res.streamingLines = countLines(streamingCode);
        } else {
            proseBuf.append(tail);
        }

        String cleanedProse = proseBuf.toString()
                .replaceAll("\\n{3,}", "\n\n")
                .trim();

        // If there are NO code blocks AND the reply is a very long structured text (>1400 chars),
        // fold the full document into a neat expandable Markdown file card while keeping a clean summary!
        if (res.artifacts.isEmpty() && res.streamingFileName == null
                && cleanedProse.length() > 1400 && countLines(cleanedProse) >= 14) {
            int splitAt = cleanedProse.indexOf("\n\n", 180);
            if (splitAt < 0 || splitAt > 460) {
                splitAt = Math.min(340, cleanedProse.length());
            }
            String summary = cleanedProse.substring(0, splitAt).trim();
            if (!summary.endsWith("…") && !summary.endsWith(".")) summary += "…";
            String[] mdMeta = LANG_META.get("md");
            Artifact doc = buildArtifact(messageKey + "#doc", "response.md", "md", mdMeta, cleanedProse, true);
            res.artifacts.add(doc);
            res.prose = summary;
        } else {
            res.prose = cleanedProse;
        }
        return res;
    }

    private static Artifact buildArtifact(String id, String fileName, String langKey,
                                          String[] meta, String content, boolean isDoc) {
        Artifact a = new Artifact();
        a.id = id;
        a.fileName = fileName;
        a.langKey = langKey;
        int dot = fileName.lastIndexOf('.');
        a.ext = dot >= 0 && dot < fileName.length() - 1
                ? fileName.substring(dot + 1).toLowerCase(Locale.US) : meta[0];
        String[] byExt = LANG_META.get(a.ext);
        String[] useMeta = byExt != null ? byExt : meta;
        a.language = useMeta[1];
        a.icon = useMeta[3];
        a.badgeColor = android.graphics.Color.parseColor(useMeta[4]);
        a.content = content == null ? "" : content;
        a.lines = countLines(a.content);
        a.sizeBytes = a.content.getBytes(StandardCharsets.UTF_8).length;
        a.isDocument = isDoc;
        a.previewable = isPreviewableExt(a.ext);
        a.runnable = isRunnableExt(a.ext);
        return a;
    }

    public static boolean isPreviewableExt(String ext) {
        if (ext == null) return false;
        switch (ext.toLowerCase(Locale.US)) {
            case "html": case "htm": case "css": case "js": case "svg":
            case "xml": case "md": case "markdown": case "json":
                return true;
            default:
                return false;
        }
    }

    public static boolean isRunnableExt(String ext) {
        if (ext == null) return false;
        switch (ext.toLowerCase(Locale.US)) {
            case "html": case "htm": case "svg": case "js": case "sh":
                return true;
            default:
                return false;
        }
    }

    private static String normalizeLang(String token, String explicitFile, String code) {
        String t = token == null ? "" : token.trim().toLowerCase(Locale.US);
        if (LANG_META.containsKey(t)) return t;
        if (explicitFile != null) {
            int dot = explicitFile.lastIndexOf('.');
            if (dot >= 0 && dot < explicitFile.length() - 1) {
                String ext = explicitFile.substring(dot + 1).toLowerCase(Locale.US);
                if (LANG_META.containsKey(ext)) return ext;
            }
        }
        String sample = code == null ? "" : code.trim();
        String low = sample.length() > 600 ? sample.substring(0, 600).toLowerCase(Locale.US) : sample.toLowerCase(Locale.US);
        if (low.contains("<!doctype html") || low.contains("<html") || (low.contains("<body") && low.contains("<div"))) return "html";
        if (low.startsWith("<svg") || low.contains("<svg ")) return "svg";
        if (low.startsWith("<?xml") || low.contains("xmlns:android") || low.contains("<manifest")) return "xml";
        if (low.contains("package ") && (low.contains("public class ") || low.contains("import android."))) {
            return low.contains("fun ") || low.contains("val ") ? "kotlin" : "java";
        }
        if (low.contains("fun main(") || low.contains("override fun ")) return "kotlin";
        if (low.contains("def ") && low.contains(":") && (low.contains("import ") || low.contains("print("))) return "py";
        if (low.startsWith("#!/bin/") || low.startsWith("#!/usr/bin/env bash")) return "sh";
        if ((low.startsWith("{") && low.endsWith("}")) || (low.startsWith("[") && low.endsWith("]"))) return "json";
        if (low.contains("select ") && low.contains(" from ") || low.contains("create table ")) return "sql";
        if (low.contains("<?php")) return "php";
        if (low.contains("#include <")) return low.contains("iostream") || low.contains("std::") ? "cpp" : "c";
        if (low.contains("import 'package:flutter") || low.contains("void main()")) return "dart";
        if (low.contains("function ") || low.contains("const ") && low.contains("=>") || low.contains("document.getelementbyid")) return "js";
        if (low.contains("android {") && low.contains("compilesdk")) return "gradle";
        if (low.contains("{") && low.contains(":") && (low.contains("color:") || low.contains("display:") || low.contains("background:"))) return "css";
        if (low.contains("runs-on:") && low.contains("steps:")) return "yml";
        return "txt";
    }

    private static String inferFileName(String langKey, String[] meta, String code, int index) {
        String c = code == null ? "" : code;
        String low = c.toLowerCase(Locale.US);
        switch (meta[0]) {
            case "java": {
                Matcher jm = JAVA_TYPE.matcher(c);
                if (jm.find()) return jm.group(1) + ".java";
                return low.contains("activity") ? "MainActivity.java" : "Main.java";
            }
            case "kt": {
                Matcher km = KT_TYPE.matcher(c);
                if (km.find()) return km.group(1) + ".kt";
                return low.contains("activity") ? "MainActivity.kt" : "Main.kt";
            }
            case "xml": {
                if (low.contains("<manifest")) return "AndroidManifest.xml";
                if (low.contains("<resources")) {
                    if (low.contains("<color ")) return "colors.xml";
                    if (low.contains("<style ")) return "styles.xml";
                    return "strings.xml";
                }
                if (low.contains("<vector")) return "ic_icon.xml";
                if (low.contains("<shape") || low.contains("<selector")) return "bg_style.xml";
                if (low.contains("<menu")) return "menu_main.xml";
                return "activity_main.xml";
            }
            case "html": {
                if (index > 0) {
                    Matcher tm = HTML_TITLE.matcher(c);
                    if (tm.find()) {
                        String slug = tm.group(1).toLowerCase(Locale.US)
                                .replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
                        if (slug.length() >= 2 && slug.length() <= 24) return slug + ".html";
                    }
                }
                return "index.html";
            }
            case "json": {
                if (low.contains("\"dependencies\"") || low.contains("\"scripts\"")) return "package.json";
                if (low.contains("\"versioncode\"")) return "latest.json";
                if (low.contains("\"short_name\"") || low.contains("\"start_url\"")) return "manifest.json";
                return "config.json";
            }
            case "gradle": {
                if (low.contains("rootproject.name") || low.contains("include ':app'") || low.contains("include(\":app\")")) {
                    return "settings.gradle";
                }
                return "build.gradle";
            }
            case "yml": {
                if (low.contains("jobs:") && low.contains("runs-on:")) return "build-apk.yml";
                if (low.contains("services:")) return "docker-compose.yml";
                return "config.yml";
            }
            case "py": {
                if (low.contains("flask") || low.contains("fastapi")) return "app.py";
                if (low.contains("telegram") || low.contains("discord")) return "bot.py";
                return "main.py";
            }
            case "js": {
                if (low.contains("express(") || low.contains("http.createserver")) return "server.js";
                return "app.js";
            }
            case "css":
                return "styles.css";
            default:
                return meta[2] + "." + meta[0];
        }
    }

    private static String findFileName(String line) {
        if (line == null || line.trim().isEmpty()) return null;
        if (line.length() > 160) return null;
        String trimmed = line.trim();
        if (trimmed.contains("http://") || trimmed.contains("https://")) return null;
        Matcher m = EXPLICIT_FILE.matcher(trimmed);
        String found = null;
        while (m.find()) {
            String candidate = m.group(1);
            if (candidate != null && !candidate.startsWith(".") && candidate.length() <= 80) {
                found = candidate;
            }
        }
        return found;
    }

    private static String findFileNameFromCodeHeader(String code) {
        if (code == null || code.isEmpty()) return null;
        String[] lines = code.split("\\n", 4);
        for (int i = 0; i < Math.min(2, lines.length); i++) {
            String l = lines[i].trim();
            if (l.startsWith("//") || l.startsWith("#") || l.startsWith("<!--") || l.startsWith("/*") || l.startsWith("--")) {
                String clean = l.replaceFirst("^(?://|#|<!--|/\\*|--)+\\s*", "")
                        .replaceFirst("\\s*(?:-->|\\*/)+$", "").trim();
                String f = findFileName(clean);
                if (f != null) return f;
            }
        }
        return null;
    }

    private static String extractLastNonEmptyLine(String text) {
        if (text == null || text.isEmpty()) return "";
        String[] lines = text.split("\\n");
        for (int i = lines.length - 1; i >= 0; i--) {
            String l = lines[i].trim();
            if (!l.isEmpty()) return l;
        }
        return "";
    }

    private static String stripRedundantHeading(String before, String fileName) {
        if (before == null || before.isEmpty()) return "";
        String base = shortName(fileName);
        int lastNl = before.lastIndexOf('\n');
        String trimmed = before.replaceAll("[ \\t\\r\\n]+$", "");
        int nl = trimmed.lastIndexOf('\n');
        String lastLine = nl >= 0 ? trimmed.substring(nl + 1).trim() : trimmed.trim();
        if (lastLine.length() <= 96
                && (lastLine.contains(fileName) || lastLine.contains(base))
                && (lastLine.startsWith("#") || lastLine.startsWith("**") || lastLine.startsWith("`")
                || lastLine.endsWith(":") || lastLine.matches("^(?:[0-9]+[.)]\\s*)?(?:ملف|File|📄|📁)?\\s*[`*]*[A-Za-z0-9_\\-./]+[`*]*:?$"))) {
            return nl >= 0 ? trimmed.substring(0, nl) + "\n" : "";
        }
        return before.length() > 0 && lastNl == before.length() - 1 ? before : before;
    }

    public static String shortName(String path) {
        if (path == null) return "file.txt";
        int s = path.lastIndexOf('/');
        return s >= 0 && s < path.length() - 1 ? path.substring(s + 1) : path;
    }

    private static String cleanPath(String raw) {
        String p = raw.replace('\\', '/').replaceAll("^/+", "").replaceAll("\\.\\./", "");
        p = p.replaceAll("[^A-Za-z0-9_\\-./]", "");
        return p.isEmpty() ? "file.txt" : p;
    }

    private static String dedupe(String name, Set<String> used) {
        if (!used.contains(name.toLowerCase(Locale.US))) return name;
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        int n = 2;
        while (used.contains((stem + "_" + n + ext).toLowerCase(Locale.US))) n++;
        return stem + "_" + n + ext;
    }

    public static int countLines(String s) {
        if (s == null || s.isEmpty()) return 0;
        int n = 1;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\n') n++;
        }
        return n;
    }

    /**
     * Merges all HTML, CSS, JS, and SVG project artifacts into a single standalone
     * previewable HTML document so multi-file web apps/games render seamlessly in WebView.
     */
    public static String mergeWebPreviewHtml(List<Artifact> all, Artifact focus) {
        String html = null;
        if (focus != null && ("html".equals(focus.ext) || "htm".equals(focus.ext))) {
            html = focus.content;
        }
        StringBuilder cssBuf = new StringBuilder();
        StringBuilder jsBuf = new StringBuilder();

        if (all != null) {
            for (Artifact a : all) {
                if (a == null || a.content == null) continue;
                if (html == null && ("html".equals(a.ext) || "htm".equals(a.ext))) {
                    html = a.content;
                } else if ("css".equals(a.ext) || "scss".equals(a.ext)) {
                    cssBuf.append("\n/* ").append(a.fileName).append(" */\n").append(a.content).append("\n");
                } else if ("js".equals(a.ext)) {
                    jsBuf.append("\n// ").append(a.fileName).append("\n").append(a.content).append("\n");
                }
            }
        }
        if (focus != null && "css".equals(focus.ext) && cssBuf.length() == 0) {
            cssBuf.append(focus.content);
        }
        if (focus != null && "js".equals(focus.ext) && jsBuf.length() == 0) {
            jsBuf.append(focus.content);
        }

        if (html == null) {
            if (focus != null && "svg".equals(focus.ext)) {
                return "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                        + "<style>body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;"
                        + "background:repeating-conic-gradient(#1c1c26 0% 25%,#14141c 0% 50%) 50%/20px 20px;}"
                        + "svg{max-width:92vw;max-height:85vh;}</style></head><body>"
                        + focus.content + "</body></html>";
            }
            // Synthesize demo host page when user only has CSS or JS files
            String demoBody = (cssBuf.length() > 0)
                    ? "<div class='card container app' style='padding:20px'><h1>HEROESGPT Live Preview</h1>"
                    + "<p>CSS applied to preview container.</p><button>Action</button></div>"
                    : "<div id='app' style='padding:16px;font-family:monospace;color:#eee'></div>";
            html = "<!DOCTYPE html><html><head><meta charset='utf-8'>"
                    + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                    + "<title>HEROESGPT Preview</title></head><body style='margin:0;background:#0e0e14;color:#f5f5f7'>"
                    + demoBody + "</body></html>";
        }

        // Strip local external <link href="styles.css"> and <script src="app.js"> when inlining
        String out = html;
        if (cssBuf.length() > 0) {
            out = out.replaceAll("(?i)<link[^>]+rel=[\"']stylesheet[\"'][^>]+href=[\"'](?!https?://)[^\"']+[\"'][^>]*>", "");
            String styleTag = "<style>\n" + cssBuf + "\n</style>";
            int headClose = out.toLowerCase(Locale.US).indexOf("</head>");
            if (headClose >= 0) out = out.substring(0, headClose) + styleTag + out.substring(headClose);
            else out = styleTag + "\n" + out;
        }
        if (jsBuf.length() > 0) {
            out = out.replaceAll("(?i)<script[^>]+src=[\"'](?!https?://)[^\"']+[\"'][^>]*>\\s*</script>", "");
            String scriptTag = "<script>\n" + jsBuf + "\n</script>";
            int bodyClose = out.toLowerCase(Locale.US).lastIndexOf("</body>");
            if (bodyClose >= 0) out = out.substring(0, bodyClose) + scriptTag + out.substring(bodyClose);
            else out = out + "\n" + scriptTag;
        }
        // Ensure responsive viewport meta for small screens
        if (!out.toLowerCase(Locale.US).contains("viewport")) {
            String vp = "<meta name='viewport' content='width=device-width,initial-scale=1.0,maximum-scale=2.0'>";
            int hIdx = out.toLowerCase(Locale.US).indexOf("<head>");
            if (hIdx >= 0) out = out.substring(0, hIdx + 6) + vp + out.substring(hIdx + 6);
            else out = vp + out;
        }
        return out;
    }
}
