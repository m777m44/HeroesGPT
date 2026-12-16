package com.heroes.gpt;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** v63 (pack 3.7): deep ZIP engine — safe paths, bomb caps, tree/catalogue/text index. */
public final class ZipEngineTest {

    private static int checks = 0;

    private static void eq(String what, Object expected, Object actual) {
        checks++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(what + ": expected <" + expected + "> got <" + actual + ">");
        }
    }

    private static void yes(String what, boolean ok) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }

    private static byte[] buildZip(Object[][] entries) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(bos)) {
            for (Object[] e : entries) {
                String name = (String) e[0];
                byte[] data = (byte[]) e[1];
                zos.putNextEntry(new ZipEntry(name));
                if (data != null) zos.write(data);
                zos.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    public static void main(String[] args) throws Exception {
        // --- safe paths ---
        eq("plain path", "src/Main.java", ZipEngine.safePath("src/Main.java"));
        eq("backslash path", "src/Main.java", ZipEngine.safePath("src\\Main.java"));
        eq("leading ./", "a/b.txt", ZipEngine.safePath("./a/b.txt"));
        eq("traversal rejected", null, ZipEngine.safePath("../evil.txt"));
        eq("inner traversal rejected", null, ZipEngine.safePath("a/../../evil.txt"));
        eq("absolute rejected", null, ZipEngine.safePath("/etc/passwd"));
        eq("drive letter rejected", null, ZipEngine.safePath("C:/windows/system32"));
        eq("empty rejected", null, ZipEngine.safePath(""));
        eq("dot segments collapsed", "a/b.txt", ZipEngine.safePath("a/./b.txt"));

        // --- index: tree, catalogue, lines, text contents ---
        byte[] zip = buildZip(new Object[][]{
                {"proj/", null},
                {"proj/src/", null},
                {"proj/src/App.java", "class App {\n  int x = 1;\n}\n".getBytes(StandardCharsets.UTF_8)},
                {"proj/README.md", "# hi\nsecond line".getBytes(StandardCharsets.UTF_8)},
                {"proj/logo.png", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0, 0, 0, 0, 0}},
        });
        ZipEngine.Index idx = ZipEngine.open(zip, null);
        eq("entries", 5, idx.entries.size());
        eq("files", 3, idx.fileCount());
        yes("App.java indexed as text", idx.texts.containsKey("proj/src/App.java"));
        eq("App.java lines", 3, countLine(idx, "proj/src/App.java"));
        yes("README lines", idx.read("proj/README.md").contains("second line"));
        yes("png not text", !idx.texts.containsKey("proj/logo.png"));
        yes("png sha present", entry(idx, "proj/logo.png").sha256.length() == 64);
        String tree = idx.treeText();
        yes("tree lists dir", tree.contains("proj/"));
        yes("tree lists file with lines", tree.contains("App.java  (3 lines)"));
        String cat = idx.catalogText();
        yes("catalogue line", cat.contains("proj/README.md · 2 lines"));
        String summary = idx.summaryText();
        yes("summary has counts", summary.contains("3 files"));
        yes("summary quotes content", summary.contains("class App {"));

        // --- traversal entries are skipped, the rest still indexes ---
        byte[] evil = buildZip(new Object[][]{
                {"../escape.txt", "pwn".getBytes(StandardCharsets.UTF_8)},
                {"/abs.txt", "pwn".getBytes(StandardCharsets.UTF_8)},
                {"ok.txt", "fine".getBytes(StandardCharsets.UTF_8)},
        });
        ZipEngine.Index eidx = ZipEngine.open(evil, null);
        eq("evil entries skipped", 2, eidx.skippedEntries);
        eq("safe entry kept", 1, eidx.fileCount());
        eq("safe text kept", "fine", eidx.read("ok.txt"));

        // --- extraction lands inside the target dir only ---
        java.io.File dest = new java.io.File(System.getProperty("java.io.tmpdir"),
                "zipengine-test-" + System.nanoTime());
        ZipEngine.Index xidx = ZipEngine.open(zip, dest);
        java.io.File extracted = new java.io.File(dest, "proj/src/App.java");
        yes("file extracted", extracted.isFile());
        eq("extracted bytes", "class App {\n  int x = 1;\n}\n",
                new String(java.nio.file.Files.readAllBytes(extracted.toPath()), StandardCharsets.UTF_8));
        eq("index still complete", 5, xidx.entries.size());
        deleteRec(dest);

        // --- entry-count cap ---
        Object[][] many = new Object[ZipEngine.MAX_ENTRIES + 5][2];
        for (int i = 0; i < many.length; i++) {
            many[i] = new Object[]{"f" + i + ".txt", "x".getBytes(StandardCharsets.UTF_8)};
        }
        ZipEngine.Index capIdx = ZipEngine.open(buildZip(many), null);
        yes("entry cap enforced", capIdx.entries.size() <= ZipEngine.MAX_ENTRIES);
        yes("overflow counted", capIdx.skippedEntries >= 5);
        yes("marked truncated", capIdx.truncated);

        // --- isZip detection ---
        yes("zip detected", ZipEngine.isZip("backup.ZIP"));
        yes("apk detected", ZipEngine.isZip("app.apk"));
        yes("txt not zip", !ZipEngine.isZip("notes.txt"));

        System.out.println("Zip engine tests passed (" + checks + " checks)");
    }

    private static int countLine(ZipEngine.Index idx, String path) {
        for (ZipEngine.Entry e : idx.entries) if (e.path.equals(path)) return e.lines;
        return -1;
    }

    private static ZipEngine.Entry entry(ZipEngine.Index idx, String path) {
        for (ZipEngine.Entry e : idx.entries) if (e.path.equals(path)) return e;
        throw new AssertionError("missing entry " + path);
    }

    private static void deleteRec(java.io.File f) {
        java.io.File[] kids = f.listFiles();
        if (kids != null) for (java.io.File k : kids) deleteRec(k);
        f.delete();
    }
}
