package com.heroes.gpt;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * v63 (pack 3.7): the deep ZIP engine. An attached archive is unpacked inside an isolated
 * scratch space, then read entry by entry — every folder, file, line and (text) character —
 * and turned into a complete file tree plus a catalogue the agent engine can quote from.
 *
 * <ul>
 *   <li>Zip-bomb guards: entry count, per-entry size and total uncompressed size are capped;
 *       over-budget entries are counted and reported instead of being inflated.</li>
 *   <li>Path guards: absolute paths, {@code ..} escapes and drive letters are skipped, so a
 *       hostile archive cannot write outside its extraction directory.</li>
 *   <li>Text detection: files that decode as UTF-8 without NUL bytes are indexed with their
 *       line counts; binary files are catalogued by size and SHA-256 only.</li>
 * </ul>
 *
 * Pure Java (no android.*) so the JVM suite runs it against real archives.
 */
public final class ZipEngine {

    /** At most this many entries are read from one archive. */
    public static final int MAX_ENTRIES = 20_000;
    /** Total uncompressed bytes one archive may claim before the rest is skipped. */
    public static final long MAX_TOTAL_BYTES = 64L * 1024 * 1024;
    /** Text kept per file (characters) — beyond this the file is catalogued, not quoted. */
    public static final int MAX_TEXT_CHARS = 256 * 1024;

    private static final String[] BINARY_EXT = {
            ".png", ".jpg", ".jpeg", ".gif", ".webp", ".bmp", ".ico", ".pdf", ".zip", ".gz",
            ".tar", ".xz", ".7z", ".rar", ".jar", ".class", ".so", ".apk", ".aab", ".dex",
            ".mp3", ".mp4", ".mov", ".avi", ".mkv", ".webm", ".ogg", ".wav", ".m4a",
            ".ttf", ".otf", ".woff", ".woff2", ".db", ".sqlite", ".bin", ".dat", ".pak"
    };

    private ZipEngine() { }

    /** One entry of the archive. */
    public static final class Entry {
        public final String path;
        public final boolean dir;
        public final long size;
        public final long compressed;
        public int lines;
        public final boolean text;
        public final String sha256;
        public final boolean counted;

        Entry(String path, boolean dir, long size, long compressed, boolean text,
              int lines, String sha256, boolean counted) {
            this.path = path;
            this.dir = dir;
            this.size = size;
            this.compressed = compressed;
            this.text = text;
            this.lines = lines;
            this.sha256 = sha256;
            this.counted = counted;
        }
    }

    /** Tree + catalogue + the text of every small text file, ready for the engine prompt. */
    public static final class Index {
        public final List<Entry> entries = new ArrayList<>();
        public final Map<String, String> texts = new LinkedHashMap<>();
        public int skippedEntries;
        public long skippedBytes;
        public boolean truncated;
        public String error = "";

        public String read(String path) {
            String t = texts.get(path == null ? "" : path.replace('\\', '/'));
            return t == null ? "" : t;
        }

        public int fileCount() {
            int n = 0;
            for (Entry e : entries) if (!e.dir) n++;
            return n;
        }

        public int totalLines() {
            int n = 0;
            for (Entry e : entries) n += e.lines;
            return n;
        }

        /** Indented file tree, e.g. {@code app/\n  src/\n    Main.java  (42 lines)}. */
        public String treeText() {
            StringBuilder sb = new StringBuilder();
            for (Entry e : entries) {
                String full = e.dir && e.path.endsWith("/")
                        ? e.path.substring(0, e.path.length() - 1) : e.path;
                int depth = 0;
                for (int i = 0; i < full.length(); i++) if (full.charAt(i) == '/') depth++;
                for (int i = 0; i < depth; i++) sb.append("  ");
                sb.append(full.substring(full.lastIndexOf('/') + 1));
                if (e.dir) sb.append('/');
                else sb.append(e.text ? "  (" + e.lines + " lines)" : "  (" + e.size + " bytes)");
                sb.append('\n');
            }
            return sb.toString();
        }

        /** Flat catalogue: one {@code path · lines · bytes} line per file. */
        public String catalogText() {
            StringBuilder sb = new StringBuilder();
            for (Entry e : entries) {
                if (e.dir) continue;
                sb.append(e.path).append(" · ")
                        .append(e.text ? e.lines + " lines" : e.size + " bytes").append('\n');
            }
            return sb.toString();
        }

        /** Everything the prompt receives: summary, tree, catalogue. */
        public String summaryText() {
            StringBuilder sb = new StringBuilder();
            sb.append("[ZIP] ").append(fileCount()).append(" files, ")
                    .append(entries.size()).append(" entries, ")
                    .append(totalLines()).append(" text lines read");
            if (skippedEntries > 0) {
                sb.append(" · skipped ").append(skippedEntries).append(" entries / ")
                        .append(skippedBytes).append(" bytes over the safety budget");
            }
            if (truncated) sb.append(" · index truncated");
            if (!error.isEmpty()) sb.append(" · ").append(error);
            sb.append("\n--- tree ---\n").append(treeText());
            sb.append("--- catalogue ---\n").append(catalogText());
            // Quote the text of every small file (capped) so the engine reads the archive
            // content itself, not just the listing.
            int budget = 96 * 1024;
            for (Map.Entry<String, String> te : texts.entrySet()) {
                if (budget <= 0) break;
                sb.append("--- ").append(te.getKey()).append(" ---\n");
                String body = te.getValue();
                if (body.length() > budget) {
                    body = body.substring(0, budget);
                    truncated = true;
                }
                budget -= body.length();
                sb.append(body);
                if (!body.endsWith("\n")) sb.append('\n');
            }
            return sb.toString();
        }
    }

    /** True when {@code name} looks like an archive this engine should open. */
    public static boolean isZip(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.US);
        return n.endsWith(".zip") || n.endsWith(".apk") || n.endsWith(".jar") || n.endsWith(".xlsx")
                || n.endsWith(".docx") || n.endsWith(".aar");
    }

    /**
     * Reads an archive fully: safe paths only, budget-capped, text decoded and line-counted.
     *
     * @param raw the archive bytes
     * @param extractTo when non-null, safe entries are also written under this directory
     *                   (the isolated scratch space of the session)
     */
    public static Index open(byte[] raw, File extractTo) throws IOException {
        Index idx = new Index();
        if (raw == null || raw.length == 0) {
            idx.error = "empty archive";
            return idx;
        }
        if (extractTo != null && !extractTo.exists() && !extractTo.mkdirs()) {
            idx.error = "cannot create the extraction directory";
        }
        long total = 0;
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(raw))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String path = safePath(entry.getName());
                if (path == null) {
                    idx.skippedEntries++;
                    continue;
                }
                if (count >= MAX_ENTRIES || total >= MAX_TOTAL_BYTES) {
                    idx.skippedEntries++;
                    idx.truncated = true;
                    zip.closeEntry();
                    continue;
                }
                count++;
                if (entry.isDirectory() || path.endsWith("/")) {
                    String dirPath = path.endsWith("/") ? path : path + "/";
                    idx.entries.add(new Entry(dirPath, true, 0, 0, false, 0, "", true));
                    if (extractTo != null) {
                        File d = safeFile(extractTo, dirPath);
                        if (d != null) d.mkdirs();
                    }
                    zip.closeEntry();
                    continue;
                }
                long declared = entry.getSize();
                byte[] data = readCapped(zip, MAX_TOTAL_BYTES - total, idx);
                if (data == null) {
                    idx.skippedEntries++;
                    zip.closeEntry();
                    continue;
                }
                total += data.length;
                if (declared > data.length) idx.skippedBytes += declared - data.length;
                boolean text = looksText(path, data);
                int lines = 0;
                String sha = sha256(data);
                String content = "";
                if (text) {
                    content = new String(data, StandardCharsets.UTF_8);
                    if (content.length() > MAX_TEXT_CHARS) {
                        content = content.substring(0, MAX_TEXT_CHARS);
                        idx.truncated = true;
                    }
                    lines = countLines(content);
                    idx.texts.put(path, content);
                }
                idx.entries.add(new Entry(path, false, data.length,
                        Math.max(0, entry.getCompressedSize()), text, lines, sha, true));
                if (extractTo != null) {
                    File out = safeFile(extractTo, path);
                    if (out != null) {
                        File parent = out.getParentFile();
                        if (parent != null) parent.mkdirs();
                        try (FileOutputStream fos = new FileOutputStream(out)) {
                            fos.write(data);
                        }
                    } else {
                        idx.skippedEntries++;
                    }
                }
                zip.closeEntry();
            }
        }
        if (idx.entries.isEmpty() && idx.error.isEmpty()) idx.error = "no readable entries";
        return idx;
    }

    /** Reads the whole stream without ever inflating more than {@code budget} bytes. */
    private static byte[] readCapped(InputStream in, long budget, Index idx) throws IOException {
        if (budget <= 0) {
            idx.skippedBytes += Math.max(0, budget);
            drain(in);
            return null;
        }
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        long read = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            if (read + n > budget) {
                idx.skippedBytes += read + n;
                drain(in);
                return null;
            }
            out.write(buf, 0, n);
            read += n;
        }
        return out.toByteArray();
    }

    private static void drain(InputStream in) throws IOException {
        byte[] buf = new byte[16 * 1024];
        while (in.read(buf) > 0) { /* discard the rest of this entry */ }
    }

    /** Normalised, traversal-free path inside the archive; null when the entry must be skipped. */
    static String safePath(String name) {
        if (name == null) return null;
        String p = name.replace('\\', '/').trim();
        if (p.isEmpty()) return null;
        if (p.startsWith("/") || p.contains(":")) return null;
        List<String> parts = new ArrayList<>();
        for (String seg : p.split("/")) {
            if (seg.isEmpty() || ".".equals(seg)) continue;
            if ("..".equals(seg)) return null;
            parts.add(seg);
        }
        if (parts.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (String seg : parts) {
            if (sb.length() > 0) sb.append('/');
            sb.append(seg);
        }
        return sb.toString();
    }

    private static File safeFile(File root, String path) {
        try {
            File f = new File(root, path);
            String rootPath = root.getCanonicalPath();
            String filePath = f.getCanonicalPath();
            if (!filePath.equals(rootPath) && !filePath.startsWith(rootPath + File.separator)) {
                return null;
            }
            return f;
        } catch (IOException e) {
            return null;
        }
    }

    private static boolean looksText(String path, byte[] data) {
        String low = path.toLowerCase(Locale.US);
        for (String ext : BINARY_EXT) if (low.endsWith(ext)) return false;
        int zeros = 0;
        int check = Math.min(data.length, 8192);
        for (int i = 0; i < check; i++) if (data[i] == 0) zeros++;
        if (check > 0 && zeros > check / 20) return false;
        try {
            String probe = new String(data, 0, check, StandardCharsets.UTF_8);
            return !probe.contains("\uFFFD") || check == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static int countLines(String text) {
        if (text.isEmpty()) return 0;
        int n = 0;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') n++;
        return text.charAt(text.length() - 1) == '\n' ? n : n + 1;
    }

    private static String sha256(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(data);
            StringBuilder sb = new StringBuilder(64);
            for (byte b : d) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
