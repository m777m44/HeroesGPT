package com.heroes.gpt;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class FileTreeModelTest {
    private static int checks;

    public static void main(String[] args) {
        ordering();
        collapse();
        activeFile();
        hygiene();
        folding();
        liveFile();
        System.out.println("File tree and folding tests passed (" + checks + " checks)");
    }

    private static List<String> sample() {
        return Arrays.asList(
                "README.md",
                "src/main.js",
                "src/components/App.jsx",
                "src/components/Button.jsx",
                "package.json",
                "public/index.html",
                "src/utils/math.js");
    }

    private static String render(List<FileTreeModel.Row> rows) {
        StringBuilder sb = new StringBuilder();
        for (FileTreeModel.Row r : rows) {
            for (int i = 0; i < r.depth; i++) sb.append("  ");
            sb.append(FileTreeModel.icon(r)).append(' ').append(r.name);
            if (r.active) sb.append(" *");
            sb.append('\n');
        }
        return sb.toString();
    }

    private static void ordering() {
        FileTreeModel.Node root = FileTreeModel.build(sample());
        String got = render(FileTreeModel.flatten(root, null, null));
        String want = "📂 public\n"
                + "  📄 index.html\n"
                + "📂 src\n"
                + "  📂 components\n"
                + "    📄 App.jsx\n"
                + "    📄 Button.jsx\n"
                + "  📂 utils\n"
                + "    📄 math.js\n"
                + "  📄 main.js\n"
                + "📄 package.json\n"
                + "📄 README.md\n";
        eq(want, got);
        eq(7, root.fileCount());
    }

    private static void collapse() {
        FileTreeModel.Node root = FileTreeModel.build(sample());
        Set<String> collapsed = new HashSet<>(Arrays.asList("src"));
        String got = render(FileTreeModel.flatten(root, collapsed, null));
        eq("📂 public\n  📄 index.html\n📁 src\n📄 package.json\n📄 README.md\n", got);
        List<FileTreeModel.Row> rows = FileTreeModel.flatten(root, collapsed, null);
        eq(4, rows.get(2).fileCount);
        yes(!rows.get(2).expanded, "collapsed folder reports expanded=false");

        collapsed = new HashSet<>(Arrays.asList("src/components"));
        got = render(FileTreeModel.flatten(root, collapsed, null));
        yes(got.contains("  📁 components\n  📂 utils\n"), "only the nested folder is closed: " + got);

        String a = FileTreeModel.signature(FileTreeModel.flatten(root, null, null));
        String b = FileTreeModel.signature(FileTreeModel.flatten(root, collapsed, null));
        yes(!a.equals(b), "signature changes with collapse state");
        eq(a, FileTreeModel.signature(FileTreeModel.flatten(FileTreeModel.build(sample()), null, null)));
    }

    private static void activeFile() {
        FileTreeModel.Node root = FileTreeModel.build(sample());
        List<FileTreeModel.Row> rows = FileTreeModel.flatten(root, null, "src/components/Button.jsx");
        int active = 0;
        for (FileTreeModel.Row r : rows) {
            if (r.active && !r.dir) {
                active++;
                eq("src/components/Button.jsx", r.path);
            }
        }
        eq(1, active);
        yes(rows.get(2).active && rows.get(3).active, "folders holding the active file are marked");
        yes(!rows.get(0).active, "unrelated folder is not marked");

        eq(Arrays.asList("src", "src/components"), FileTreeModel.ancestors("src/components/Button.jsx"));
        eq(0, FileTreeModel.ancestors("package.json").size());

        Set<String> collapsed = new HashSet<>(Arrays.asList("src", "src/components", "public"));
        FileTreeModel.reveal(collapsed, "src/components/Button.jsx");
        eq(new HashSet<>(Arrays.asList("public")), collapsed);

        String idle = FileTreeModel.signature(FileTreeModel.flatten(root, null, null));
        String busy = FileTreeModel.signature(rows);
        yes(!idle.equals(busy), "signature changes when the active file changes");
    }

    private static void hygiene() {
        FileTreeModel.Node root = FileTreeModel.build(Arrays.asList(
                "a.txt", "a.txt", "/b//c.txt", "../evil.sh", "x\\y.js", "", null, "./d.txt"));
        String got = render(FileTreeModel.flatten(root, null, null));
        eq("📂 b\n  📄 c.txt\n📂 x\n  📄 y.js\n📄 a.txt\n📄 d.txt\n", got);
        eq(0, FileTreeModel.flatten(FileTreeModel.build(null), null, null).size());
        // A file and a folder may share a name without merging into one node.
        root = FileTreeModel.build(Arrays.asList("docs", "docs/readme.md"));
        eq("📂 docs\n  📄 readme.md\n📄 docs\n", render(FileTreeModel.flatten(root, null, null)));
    }

    private static void folding() {
        yes(!FoldPolicy.shouldFold(FoldPolicy.THRESHOLD_LINES), "text at the threshold stays open");
        yes(FoldPolicy.shouldFold(FoldPolicy.THRESHOLD_LINES + 1), "longer text folds");
        eq(0, FoldPolicy.hiddenLines(10));
        eq(40 - FoldPolicy.COLLAPSED_LINES, FoldPolicy.hiddenLines(40));
        yes(FoldPolicy.hiddenLines(FoldPolicy.THRESHOLD_LINES + 1) >= 3, "folding always hides a useful amount");
        yes(FoldPolicy.COLLAPSED_LINES >= 10 && FoldPolicy.COLLAPSED_LINES <= 15, "collapsed size is 10-15 lines");
        eq("▼ Show more · +28 lines", FoldPolicy.label(false, 28, false));
        eq("▼ Show more · +1 line", FoldPolicy.label(false, 1, false));
        eq("▲ Show less", FoldPolicy.label(true, 28, false));
        eq("▼ عرض المزيد · +28 سطرًا", FoldPolicy.label(false, 28, true));
        eq("▼ عرض المزيد · +5 أسطر", FoldPolicy.label(false, 5, true));
        eq("▲ عرض أقل", FoldPolicy.label(true, 5, true));
        eq(100, FoldPolicy.animatedHeight(100, 300, 0f));
        eq(200, FoldPolicy.animatedHeight(100, 300, 0.5f));
        eq(300, FoldPolicy.animatedHeight(100, 300, 1.7f));
        eq(100, FoldPolicy.animatedHeight(300, 100, 1f));
        eq(1f, FoldPolicy.fadeStrength(200, 900, 60));
        eq(0f, FoldPolicy.fadeStrength(900, 900, 60));
        eq(0.5f, FoldPolicy.fadeStrength(870, 900, 60));
    }

    private static void liveFile() {
        CodeArtifacts.LiveFile none = CodeArtifacts.liveFile("Just prose, no code.");
        yes(none.fileName == null, "no fence means nothing is being written");
        eq(0, none.closedFences);

        String done = "Intro\n```js src/a.js\nconst a = 1;\n```\nNext file:\n";
        CodeArtifacts.LiveFile closed = CodeArtifacts.liveFile(done);
        yes(closed.fileName == null, "all fences closed");
        eq(1, closed.closedFences);

        String raw = done + "```python tools/build.py\nimport os\nprint(os.getcwd())";
        CodeArtifacts.LiveFile live = CodeArtifacts.liveFile(raw);
        eq("tools/build.py", live.fileName);
        eq("import os\nprint(os.getcwd())", live.content);
        eq(2, live.lines);
        eq(1, live.closedFences);

        // The name may come from the line above the fence, like for finished blocks.
        CodeArtifacts.LiveFile above = CodeArtifacts.liveFile("### `src/styles/main.css`\n```css\nbody{margin:0}");
        eq("src/styles/main.css", above.fileName);

        // Header still being typed: no content yet, but the file is already announced.
        CodeArtifacts.LiveFile hdr = CodeArtifacts.liveFile("Here:\n```bash setup.sh");
        eq("setup.sh", hdr.fileName);
        eq("", hdr.content);

        // parse() and liveFile() agree on the streaming file and expose its text.
        CodeArtifacts.ParsedMessage pm = CodeArtifacts.parse(raw, "t");
        eq(live.fileName, pm.streamingFileName);
        eq(live.content, pm.streamingContent);
        eq(1, pm.artifacts.size());
        eq("src/a.js", pm.artifacts.get(0).fileName);
    }

    private static void eq(Object expected, Object actual) {
        checks++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
        }
    }

    private static void yes(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }
}
