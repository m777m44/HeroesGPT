package com.heroes.gpt;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** v29: repository edit protocol, pre-commit checks, CI log reading, lessons, task status. */
public class V29LogicTest {
    private static int checks = 0;

    private static final List<String> failures = new ArrayList<>();

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) failures.add(what);
    }

    public static void main(String[] args) {
        protocol();
        cutOff();
        patches();
        resolve();
        checksOnFiles();
        syntax();
        tree();
        logs();
        reviewLoop();
        lessons();
        taskStatus();
        commands();
        if (!failures.isEmpty()) {
            for (String f : failures) System.err.println("FAILED: " + f);
            throw new AssertionError(failures.size() + " of " + checks + " checks failed");
        }
        System.out.println("V29LogicTest: " + checks + " checks passed");
    }

    private static RepoEdits.Change find(List<RepoEdits.Change> list, String path) {
        for (RepoEdits.Change c : list) if (c.path.equals(path)) return c;
        return null;
    }

    private static boolean has(List<RepoEdits.Problem> problems, String code) {
        for (RepoEdits.Problem p : problems) if (p.code.equals(code)) return true;
        return false;
    }

    private static RepoEdits.Problem problem(List<RepoEdits.Problem> problems, String code) {
        for (RepoEdits.Problem p : problems) if (p.code.equals(code)) return p;
        return null;
    }

    private static RepoEdits.Change file(String path, String content) {
        RepoEdits.Change c = new RepoEdits.Change();
        c.path = path;
        c.content = content;
        return c;
    }

    private static void protocol() {
        String reply = "Sure.\n=== FILE: src/Main.java ===\nclass Main { }\n=== END ===\n"
                + "=== FILE: `./docs/readme.md` ===\n```md\n# Title\n```\n=== END ===\n"
                + "=== DELETE: old/file.txt ===\n"
                + "=== COPY: src/Main.java -> backup/Main.java ===\n"
                + "COMMIT: Add main class\n=== DONE ===\n";
        RepoEdits.Parsed p = RepoEdits.parse(reply);
        check(p.changes.size() == 4, "four changes parsed, got " + p.changes.size());
        check(find(p.changes, "src/Main.java").content.equals("class Main { }\n"), "file body with trailing newline");
        check(find(p.changes, "docs/readme.md").content.equals("# Title\n"), "fence around the body is removed and path cleaned");
        check(find(p.changes, "old/file.txt").delete, "delete entry");
        check("src/Main.java".equals(find(p.changes, "backup/Main.java").copyFrom), "copy entry");
        check(p.commitMessage.equals("Add main class"), "commit message");
        check(p.done && !p.cutOff(), "done and not cut off");

        RepoEdits.Parsed answer = RepoEdits.parse("=== ANSWER ===\nIt already has a dark mode.\nCOMMIT: is just text here\n");
        check(answer.changes.isEmpty(), "answer has no changes");
        check(answer.answer.startsWith("It already has a dark mode."), "answer text");
        check(answer.commitMessage.isEmpty(), "COMMIT inside an answer is text");

        RepoEdits.Parsed noEnd = RepoEdits.parse("=== FILE: a.txt ===\none\n=== FILE: b.txt ===\ntwo\n=== END ===\n");
        check(noEnd.changes.size() == 2 && find(noEnd.changes, "a.txt").content.equals("one\n"),
                "a new block closes the previous one");
        check(!noEnd.cutOff(), "closed by next block is not cut off");

        RepoEdits.Parsed twice = RepoEdits.parse("=== FILE: a.txt ===\nfirst\n=== END ===\n=== FILE: a.txt ===\nsecond\n=== END ===\n");
        check(twice.changes.size() == 1 && twice.changes.get(0).content.equals("second\n"), "later block for a path wins");

        check(RepoEdits.parse(null).changes.isEmpty() && RepoEdits.parse("").changes.isEmpty(), "empty replies");
        check(RepoEdits.cleanPath(" \"/app\\src\\A.java\" === ").equals("app/src/A.java"), "path cleaning");
        check(RepoEdits.safePath("a/b.txt") && !RepoEdits.safePath("../x") && !RepoEdits.safePath("a/../b")
                && !RepoEdits.safePath(".git/config") && !RepoEdits.safePath("a//b") && !RepoEdits.safePath("dir/")
                && !RepoEdits.safePath(""), "path safety");
        check(RepoEdits.safePath(".github/workflows/build.yml") && RepoEdits.safePath(".gitignore"), "dot files are fine");
    }

    private static void cutOff() {
        String first = "=== FILE: a.js ===\nconst a = 1;\n=== END ===\n=== FILE: big.js ===\nfunction f() {\n  return 1";
        RepoEdits.Parsed p = RepoEdits.parse(first);
        check(p.cutOff() && "big.js".equals(p.openPath), "open block is reported");
        String joined = RepoEdits.stitch(first, ";\n}\n=== END ===\nCOMMIT: x\n=== DONE ===");
        RepoEdits.Parsed done = RepoEdits.parse(joined);
        check(!done.cutOff() && done.done, "continuation closes the block");
        check(find(done.changes, "big.js").content.equals("function f() {\n  return 1\n;\n}\n"), "continuation is appended");

        String restarted = RepoEdits.stitch(first, "=== FILE: big.js ===\nfunction f() {\n  return 2;\n}\n=== END ===\n=== DONE ===");
        RepoEdits.Parsed r = RepoEdits.parse(restarted);
        check(find(r.changes, "big.js").content.equals("function f() {\n  return 2;\n}\n"), "restarted block replaces the partial one");
        check(find(r.changes, "a.js") != null, "earlier files survive a restart");

        String fenced = RepoEdits.stitch(first, "```js\n;\n}\n=== END ===\n=== DONE ===");
        check(!RepoEdits.parse(fenced).cutOff(), "leading fence of a continuation is dropped");
        check(RepoEdits.stitch("abc", "").equals("abc"), "empty continuation changes nothing");

        String patchCut = "=== PATCH: a.js ===\n<<<<<<< SEARCH\nconst a = 1;\n=======\nconst a";
        check(RepoEdits.parse(patchCut).cutOff(), "a cut-off PATCH block is reported");
        String patchJoined = RepoEdits.stitch(patchCut, " = 2;\n>>>>>>> REPLACE\n=== END ===\n=== DONE ===");
        check(!RepoEdits.parse(patchJoined).cutOff(), "PATCH continuation closes the block");
    }

    private static void patches() {
        String base = "line one\n    indented two\nline three\nline four\n";
        RepoEdits.Patched p = RepoEdits.applyPatch(base,
                "<<<<<<< SEARCH\nline three\n=======\nline 3\nline 3b\n>>>>>>> REPLACE\n");
        check(p.error == null && p.text.equals("line one\n    indented two\nline 3\nline 3b\nline four\n"), "exact hunk");

        p = RepoEdits.applyPatch(base, "<<<<<<< SEARCH\nindented two   \n=======\n    changed two\n>>>>>>> REPLACE\n");
        check(p.error == null && p.text.contains("    changed two\nline three"), "indentation-tolerant hunk: " + p.error);

        p = RepoEdits.applyPatch(base, "<<<<<<< SEARCH\nno such line\n=======\nx\n>>>>>>> REPLACE\n");
        check(p.error != null && p.error.contains("not found"), "missing search text is an error");

        p = RepoEdits.applyPatch("a\nb\na\n", "<<<<<<< SEARCH\na\n=======\nc\n>>>>>>> REPLACE\n");
        check(p.error != null && p.error.contains("more than once"), "ambiguous search text is an error");

        p = RepoEdits.applyPatch("  a\nb\n a\n", "<<<<<<< SEARCH\na  \n=======\nc\n>>>>>>> REPLACE\n");
        check(p.error != null && p.error.contains("more than once"), "ambiguous loose match is an error");

        p = RepoEdits.applyPatch("a\n", "<<<<<<< SEARCH\n=======\nb\n>>>>>>> REPLACE\n");
        check(p.error == null && p.text.equals("a\nb\n"), "empty search appends");

        p = RepoEdits.applyPatch("one\ntwo\nthree\n",
                "<<<<<<< SEARCH\none\n=======\n1\n>>>>>>> REPLACE\n<<<<<<< SEARCH\nthree\n=======\n3\n>>>>>>> REPLACE\n");
        check(p.error == null && p.hunks == 2 && p.text.equals("1\ntwo\n3\n"), "two hunks in order");

        p = RepoEdits.applyPatch("one\ntwo\n", "<<<<<<< SEARCH\ntwo\n=======\n>>>>>>> REPLACE\n");
        check(p.error == null && p.text.equals("one\n"), "empty replacement deletes lines");

        p = RepoEdits.applyPatch("one\n", "<<<<<<< SEARCH\none\n=======\nuno\n");
        check(p.error != null && p.error.contains("cut off"), "hunk without end marker is an error");
        check(RepoEdits.applyPatch("one\n", "just text").error != null, "patch without hunks is an error");

        p = RepoEdits.applyPatch("a\r\nb\r\n", "<<<<<<< SEARCH\nb\n=======\nc\n>>>>>>> REPLACE\n");
        check(p.error == null && p.text.equals("a\nc\n"), "CRLF files are patched");
    }

    private static void resolve() {
        Map<String, String> originals = new HashMap<>();
        originals.put("web/index.html", "<html>\n<body>old</body>\n</html>\n");
        originals.put("docs/index.html", "<html>\n<body>old</body>\n</html>\n");
        String reply = "=== PATCH: web/index.html ===\n<<<<<<< SEARCH\n<body>old</body>\n=======\n<body>new</body>\n>>>>>>> REPLACE\n=== END ===\n"
                + "=== COPY: web/index.html -> docs/index.html ===\n=== COPY: web/index.html -> app/index.html ===\nCOMMIT: Update body\n=== DONE ===\n";
        List<RepoEdits.Change> out = RepoEdits.resolve(null, RepoEdits.parse(reply).changes, originals);
        check(out.size() == 3, "patch plus two copies");
        check(find(out, "web/index.html").content.contains("<body>new</body>") && find(out, "web/index.html").error == null, "patch applied to the original");
        check(find(out, "docs/index.html").content.equals(find(out, "web/index.html").content), "copy takes the patched content");
        check(find(out, "app/index.html").content.contains("new"), "copy can create a new file");

        List<RepoEdits.Change> bad = RepoEdits.resolve(null, RepoEdits.parse(
                "=== PATCH: web/index.html ===\n<<<<<<< SEARCH\nmissing\n=======\nx\n>>>>>>> REPLACE\n=== END ===\n").changes, originals);
        check(bad.get(0).error != null, "failed patch carries an error");
        check(has(RepoEdits.validate(bad, originals, originals.keySet()), "PATCH"), "failed patch is a blocking problem");

        // A correction after a failed patch is applied to the repository content again.
        List<RepoEdits.Change> fixed = RepoEdits.resolve(bad, RepoEdits.parse(
                "=== PATCH: web/index.html ===\n<<<<<<< SEARCH\n<body>old</body>\n=======\n<body>ok</body>\n>>>>>>> REPLACE\n=== END ===\n").changes, originals);
        check(fixed.size() == 1 && fixed.get(0).error == null && fixed.get(0).content.contains("ok"), "second patch after a failure");

        // A correction after a successful patch edits the already changed content.
        List<RepoEdits.Change> again = RepoEdits.resolve(out, RepoEdits.parse(
                "=== PATCH: web/index.html ===\n<<<<<<< SEARCH\n<body>new</body>\n=======\n<body>newer</body>\n>>>>>>> REPLACE\n=== END ===\n").changes, originals);
        check(find(again, "web/index.html").content.contains("newer"), "patch over an earlier change");
        check(find(again, "docs/index.html").content.contains("newer"), "copies follow a later correction of their source");

        List<RepoEdits.Change> unknown = RepoEdits.resolve(null, RepoEdits.parse(
                "=== PATCH: other.txt ===\n<<<<<<< SEARCH\na\n=======\nb\n>>>>>>> REPLACE\n=== END ===\n").changes, originals);
        check(unknown.get(0).error != null && unknown.get(0).error.contains("not read"), "patch of an unread file is refused");

        // The file is read afterwards: the same patch is retried on the real content.
        check(unknown.get(0).pending != null, "the patch of an unread file is kept for a retry");
        Map<String, String> later = new HashMap<>(originals);
        later.put("other.txt", "a\nz\n");
        RepoEdits.Change retry = new RepoEdits.Change();
        retry.path = "other.txt";
        retry.patch = unknown.get(0).pending;
        List<RepoEdits.Change> retried = RepoEdits.resolve(unknown, Arrays.asList(retry), later);
        check(retried.size() == 1 && retried.get(0).error == null && retried.get(0).content.equals("b\nz\n"),
                "retry after reading applies the patch");
        Map<String, String> justRead = new LinkedHashMap<>();
        justRead.put("src/B.java", "class B { int keep; }\n");
        String unseenPrompt = RepoEdits.fixPrompt("req", new ArrayList<RepoEdits.Problem>(),
                Arrays.asList(file("src/B.java", "class B { }\n")), later, null, justRead);
        check(unseenPrompt.contains("CURRENT REPOSITORY CONTENT OF src/B.java") && unseenPrompt.contains("int keep"),
                "a file changed without being read is shown in the correction prompt");

        List<RepoEdits.Change> noSource = RepoEdits.resolve(null, RepoEdits.parse("=== COPY: nothing.txt -> x.txt ===\n").changes, originals);
        check(noSource.get(0).error != null, "copy without a source is an error");
        check(has(RepoEdits.validate(noSource, originals, originals.keySet()), "COPY"), "copy error is a problem");

        List<RepoEdits.Change> fileThenPatch = RepoEdits.resolve(null, RepoEdits.parse(
                "=== FILE: n.txt ===\nalpha\nbeta\n=== END ===\n=== PATCH: n.txt ===\n<<<<<<< SEARCH\nbeta\n=======\ngamma\n>>>>>>> REPLACE\n=== END ===\n").changes, originals);
        check(fileThenPatch.size() == 1 && fileThenPatch.get(0).content.equals("alpha\ngamma\n"), "PATCH after FILE of the same path");
    }

    private static void checksOnFiles() {
        Map<String, String> originals = new HashMap<>();
        Set<String> tree = new HashSet<>(Arrays.asList("src/A.java", "src/B.java", "conf.json", "res/layout.xml"));
        StringBuilder big = new StringBuilder("class A {\n");
        for (int i = 0; i < 60; i++) big.append("    void m").append(i).append("() { }\n");
        big.append("}\n");
        originals.put("src/A.java", big.toString());
        originals.put("conf.json", "{\"a\": 1}\n");
        originals.put("res/layout.xml", "<root><a/></root>\n");

        List<RepoEdits.Problem> ok = RepoEdits.validate(Arrays.asList(
                file("src/A.java", big.toString().replace("m1()", "renamed()")), file("new/C.java", "class C { }\n")), originals, tree);
        check(ok.isEmpty(), "valid changes have no problems: " + ok);

        check(has(RepoEdits.validate(Arrays.asList(file("../etc/passwd", "x")), originals, tree), "BAD_PATH"), "bad path");
        check(has(RepoEdits.validate(Arrays.asList(file("img/logo.png", "x")), originals, tree), "BINARY"), "binary file type");
        check(has(RepoEdits.validate(Arrays.asList(file("src/New.java", "   \n")), originals, tree), "EMPTY"), "empty file");
        check(RepoEdits.validate(Arrays.asList(file("pkg/__init__.py", "")), originals, tree).isEmpty(), "empty __init__.py is allowed");
        check(has(RepoEdits.validate(Arrays.asList(file("src/B.java", "class B { }\n")), originals, tree), "NOT_READ"),
                "replacing an existing file that was not read");

        List<RepoEdits.Problem> el = RepoEdits.validate(Arrays.asList(
                file("src/A.java", "class A {\n    // ... rest of the code ...\n}\n")), originals, tree);
        check(has(el, "ELISION") && !problem(el, "ELISION").soft, "elision placeholder blocks");
        check(has(RepoEdits.validate(Arrays.asList(file("x.py", "def f():\n    # ... existing code ...\n    pass\n")), originals, tree), "ELISION"),
                "python style elision");
        check(!has(RepoEdits.validate(Arrays.asList(file("x.js", "const s = [...items];\nconsole.log('loading...');\n")), originals, tree), "ELISION"),
                "spread syntax and prose dots are not elision");
        Map<String, String> withElision = new HashMap<>(originals);
        withElision.put("notes.md", "# Notes\n// ... rest of the code ...\n");
        check(!has(RepoEdits.validate(Arrays.asList(file("notes.md", "# Notes 2\n// ... rest of the code ...\n")), withElision, tree), "ELISION"),
                "a placeholder that is already in the file is not blamed on the change");

        List<RepoEdits.Problem> shrunk = RepoEdits.validate(Arrays.asList(file("src/A.java", "class A { }\n")), originals, tree);
        check(has(shrunk, "SHRUNK") && problem(shrunk, "SHRUNK").soft && !RepoEdits.hasHard(shrunk), "big shrink is a soft problem");

        check(has(RepoEdits.validate(Arrays.asList(file("a.txt", "<<<<<<< HEAD\na\n=======\nb\n>>>>>>> other\n")), originals, tree), "CONFLICT"),
                "conflict markers");
        check(has(RepoEdits.validate(Arrays.asList(file("a.txt", "text\n=== END ===\nmore\n")), originals, tree), "MARKER"), "protocol marker in content");

        List<RepoEdits.Problem> json = RepoEdits.validate(Arrays.asList(file("conf.json", "{\"a\": 1,}\n")), originals, tree);
        check(has(json, "JSON") && !problem(json, "JSON").soft, "invalid JSON blocks when the original was valid");
        check(problem(RepoEdits.validate(Arrays.asList(file("tsconfig.json", "{ // c\n}\n")), originals, tree), "JSON").soft, "tsconfig comments are soft");
        List<RepoEdits.Problem> xml = RepoEdits.validate(Arrays.asList(file("res/layout.xml", "<root><a></root>\n")), originals, tree);
        check(has(xml, "XML") && !problem(xml, "XML").soft, "broken XML blocks");
        check(has(RepoEdits.validate(Arrays.asList(file(".github/workflows/ci.yml", "on: push\njobs:\n\tbuild: x\n")), originals, tree), "YAML"),
                "tab indentation in YAML");
        check(RepoEdits.validate(Arrays.asList(file(".github/workflows/ci.yml", "on: push\njobs:\n  build:\n    runs-on: ubuntu-latest\n")), originals, tree).isEmpty(),
                "valid YAML passes");

        List<RepoEdits.Problem> cut = RepoEdits.validate(Arrays.asList(
                file("src/A.java", big.toString().substring(0, big.length() - 3))), originals, tree);
        check(has(cut, "BRACKETS") && !problem(cut, "BRACKETS").soft, "cut-off file blocks when the original was balanced");
        List<RepoEdits.Problem> cutNew = RepoEdits.validate(Arrays.asList(file("src/New.java", "class N {\n  void a() {\n")), originals, tree);
        check(has(cutNew, "BRACKETS") && problem(cutNew, "BRACKETS").soft, "cut-off new file is a soft problem");

        RepoEdits.Change del = new RepoEdits.Change();
        del.path = "src/B.java";
        del.delete = true;
        check(RepoEdits.validate(Arrays.asList(del), originals, tree).isEmpty(), "delete needs no content checks");
        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 95_000; i++) huge.append("0123456789");
        check(has(RepoEdits.validate(Arrays.asList(file("data.txt", huge.toString())), originals, tree), "TOO_BIG"), "too big");
        check(RepoEdits.problemsText(json).contains("conf.json"), "problem text names the file");
    }

    private static void syntax() {
        check(RepoEdits.bracketError("class A { void f() { int[] a = new int[]{1, 2}; } }") == null, "balanced java");
        check(RepoEdits.bracketError("String s = \"}{)(\"; char c = '{'; // } unbalanced in comment\n/* ( */") == null, "strings and comments ignored");
        check(RepoEdits.bracketError("const t = `a ${b} {`;\nfunction f() { return 1; }") != null
                || RepoEdits.bracketError("const t = `a {`;\nfunction f() { return 1; }") == null, "template strings are skipped");
        check(RepoEdits.bracketError("function f() { if (x) { return 1; }") != null, "unclosed brace found");
        check(RepoEdits.bracketError("function f() { return (1]; }") != null, "mismatched pair found");
        check(RepoEdits.bracketError("}") != null, "extra closing brace found");
        check(RepoEdits.bracketError("a { background: url(http://x.y/z.png); }", false) == null, "css urls are not comments");
        check(RepoEdits.bracketError("val s = \"\"\"{ ( [\"\"\"\nfun f() { }") == null, "text blocks are skipped");
        check(RepoEdits.bracketError("// it's fine\nfun f() { }") == null, "apostrophe in a comment");

        check(RepoEdits.jsonError("{\"a\": [1, 2, {\"b\": null}], \"c\": \"x\\\"y\", \"d\": -1.5e3, \"e\": true}") == null, "valid JSON");
        check(RepoEdits.jsonError("[]") == null && RepoEdits.jsonError(" {} \n") == null, "empty JSON containers");
        check(RepoEdits.jsonError("{\"a\": 1,}") != null, "trailing comma");
        check(RepoEdits.jsonError("{a: 1}") != null, "unquoted key");
        check(RepoEdits.jsonError("{\"a\": 1} extra") != null, "text after the value");
        check(RepoEdits.jsonError("{\"a\": \"unclosed}") != null, "unclosed string");
        check(RepoEdits.jsonError("{\"a\": 01}") != null, "bad number");
        check(RepoEdits.jsonError("") != null, "empty text is not JSON");
        check(RepoEdits.jsonError("{\n\"a\": 1,\n\"b\" 2\n}").contains("line 3"), "JSON error names the line");

        check(RepoEdits.xmlError("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\" android:id=\"@+id/x\"><Button android:text=\"a &amp; b\"/></LinearLayout>") == null,
                "android layout is well-formed");
        check(RepoEdits.xmlError("<a><b></a>") != null, "mismatched tags");
        check(RepoEdits.xmlError("<a>x & y</a>") != null, "unescaped ampersand");
        check(RepoEdits.xmlError("<a/><b/>") != null, "two roots");
    }

    private static void tree() {
        Map<String, Long> small = new LinkedHashMap<>();
        small.put("README.md", 100L);
        small.put("app/src/main/java/Main.java", 3000L);
        small.put("app/src/main/assets/www/index.html", 63_000L);
        small.put("logo.png", 5000L);
        small.put("node_modules/x/index.js", 10L);
        String listing = RepoEdits.compactTree(small, "fix the calculator", 14_000);
        check(listing.contains("README.md\n") && listing.contains("index.html  (61 KB)"), "small tree lists files with large sizes: " + listing);
        check(!listing.contains("logo.png") && !listing.contains("node_modules"), "binary and vendored files are not listed");
        check(listing.contains("2 binary, generated or very large files not listed"), "hidden files are counted");
        check(RepoEdits.isEditable("a/b.kt", 10) && !RepoEdits.isEditable("a/b.jar", 10)
                && !RepoEdits.isEditable("build/x.txt", 10) && !RepoEdits.isEditable("big.txt", 500_000), "editable rules");

        Map<String, Long> large = new LinkedHashMap<>();
        for (int d = 0; d < 40; d++) {
            for (int f = 0; f < 25; f++) large.put("module" + d + "/src/main/java/com/example/feature" + d + "/Class" + f + ".java", 2000L);
        }
        large.put("app/src/main/java/com/example/calculator/CalculatorEngine.java", 4000L);
        large.put("app/src/main/res/values/themes.xml", 900L);
        String compact = RepoEdits.compactTree(large, "Add a dark mode button and fix the calculator logic", 6000);
        check(compact.length() <= 6200, "large tree respects the budget: " + compact.length());
        check(compact.contains("CalculatorEngine.java"), "relevant file is listed in a 1000-file tree");
        check(compact.contains("themes.xml"), "dark mode maps to theme files");
        check(compact.contains("more files)"), "the rest is summarised per folder");

        Set<String> keys = RepoEdits.keywords("أضف زر الوضع الداكن وأصلح منطق الحاسبة");
        check(keys.contains("button") && keys.contains("dark") && keys.contains("calc"), "Arabic request gives English path keywords: " + keys);
        check(RepoEdits.relevance("app/src/CalculatorEngine.java", keys) > RepoEdits.relevance("module3/src/Other.java", keys), "relevance order");

        Set<String> known = large.keySet();
        List<String> read = RepoEdits.parseReadList("READ: app/src/main/java/com/example/calculator/CalculatorEngine.java\n"
                + "- `app/src/main/res/values/themes.xml`\nREAD: does/not/exist.txt\n2. APP/SRC/MAIN/RES/VALUES/THEMES.XML\nREAD: none", known, 14);
        check(read.size() == 2 && read.get(0).endsWith("CalculatorEngine.java") && read.get(1).endsWith("themes.xml"),
                "read list keeps only existing paths once: " + read);
        check(RepoEdits.parseReadList("READ: a\nREAD: b", new HashSet<>(Arrays.asList("a", "b")), 1).size() == 1, "read list limit");
        Set<String> dotted = new HashSet<>(Arrays.asList(".github/workflows/build.yml", ".gitignore", "3d/model.js", "a.txt"));
        List<String> dotRead = RepoEdits.parseReadList("READ: .github/workflows/build.yml\n- .gitignore\n1. 3d/model.js\n2) a.txt", dotted, 14);
        check(dotRead.size() == 4 && dotRead.get(0).equals(".github/workflows/build.yml") && dotRead.get(2).equals("3d/model.js"),
                "paths that start with a dot or a digit are kept: " + dotRead);
        Set<String> rankKeys = RepoEdits.keywords("fix the JSON crash in the GitHub file browser");
        check(RepoEdits.relevance("app/src/main/java/com/heroes/gpt/Github.java", rankKeys)
                > RepoEdits.relevance("app/src/main/assets/keys.json", rankKeys), "a name match outranks a file-type match");
        check(RepoEdits.relevance("app/src/Github.java", rankKeys) > RepoEdits.relevance(".ci-screens/10b-plugin-github.xml", rankKeys),
                "source files outrank dumps in tool folders");
        List<String> picks = RepoEdits.fallbackPicks(large, "fix the calculator logic", 8);
        check(picks.size() == 8 && picks.get(0).contains("Calculator"), "fallback picks rank the relevant file first");
        check(RepoEdits.ext("a/b/C.Java").equals("java") && RepoEdits.ext("Makefile").isEmpty() && RepoEdits.ext(".gitignore").isEmpty(), "extensions");
    }

    private static void logs() {
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < 300; i++) log.append("2026-12-10T10:00:0").append(i % 10).append(".1234567Z step output ").append(i).append('\n');
        log.append("2026-12-10T10:01:00.0000000Z ##[group]Run gradle\n");
        log.append("2026-12-10T10:01:01.0000000Z /src/Main.java:42: error: cannot find symbol\n");
        log.append("2026-12-10T10:01:01.1000000Z   symbol: variable BuildConfig\n");
        for (int i = 0; i < 100; i++) log.append("2026-12-10T10:02:00.0000000Z noise ").append(i).append('\n');
        log.append("2026-12-10T10:03:00.0000000Z \u001B[31mFAILURE: Build failed with an exception.\u001B[0m\n");
        log.append("2026-12-10T10:03:01.0000000Z ##[error]Process completed with exit code 1.\n");
        String tail = RepoEdits.logTail(log.toString(), 4000);
        check(tail.contains("Main.java:42: error: cannot find symbol"), "error line is kept");
        check(tail.contains("symbol: variable BuildConfig"), "context after the error is kept");
        check(!tail.contains("2026-12-10T"), "timestamps are removed");
        check(!tail.contains("\u001B["), "colour codes are removed");
        check(!tail.contains("step output 5\n"), "early noise is dropped");
        check(tail.length() <= 4001, "log tail respects the limit");
        check(RepoEdits.logTail("", 100).isEmpty() && RepoEdits.logTail(null, 100).isEmpty(), "empty log");
        String report = "JOB build failed\n  failed step: Build debug APK\n  log (end):\n" + tail;
        String first = RepoEdits.firstErrorLine(report);
        check(first.contains("cannot find symbol"), "first error line: " + first);
        check(RepoEdits.firstErrorLine("JOB build failed\n  failed step: Lint\n").contains("failed step: Lint"), "falls back to the failed step");
        String bare = "JOB build failed\n  failed step: Preview regression tests\n  failed step: Report build failure\n"
                + "  failure: Process completed with exit code 1.\n  (the job log could not be downloaded; only the lines above are known)\n";
        check(RepoEdits.firstErrorLine(bare).equals("failed step: Preview regression tests"), "an exit code alone names the failed step: " + RepoEdits.firstErrorLine(bare));
        check(RepoEdits.firstErrorLine("JOB b failed\n  failure: Process completed with exit code 2.\n").contains("exit code 2"), "the exit code is the last resort");
        check(RepoEdits.firstErrorLine(bare + "  log (end):\nMain.java:12: error: cannot find symbol\n").contains("cannot find symbol"), "a real cause wins over the exit code");
        check(RepoEdits.isGenericFailure("failure: Process completed with exit code 1.") && RepoEdits.isGenericFailure("failed step: Lint")
                && RepoEdits.isGenericFailure("") && RepoEdits.isGenericFailure(null), "lines without a cause");
        check(!RepoEdits.isGenericFailure("Main.java:12: error: cannot find symbol"), "a compiler error is a cause");
    }

    /** The self-review loop as the agent runs it, with scripted model replies. */
    private static void reviewLoop() {
        Map<String, String> originals = new HashMap<>();
        originals.put("app/strings.xml", "<resources>\n    <string name=\"app\">Calc</string>\n</resources>\n");
        originals.put("app/Main.java", "class Main {\n    int add(int a, int b) { return a - b; }\n}\n");
        Set<String> tree = new HashSet<>(originals.keySet());

        // Attempt 1: wrong SEARCH text and broken XML.
        String attempt1 = "=== PATCH: app/Main.java ===\n<<<<<<< SEARCH\nreturn a-b;\n=======\nreturn a + b;\n>>>>>>> REPLACE\n=== END ===\n"
                + "=== FILE: app/strings.xml ===\n<resources>\n    <string name=\"app\">Calc</string>\n    <string name=\"dark\">Dark mode</string>\n=== END ===\nCOMMIT: Fix add and add dark mode label\n=== DONE ===\n";
        List<RepoEdits.Change> current = RepoEdits.resolve(null, RepoEdits.parse(attempt1).changes, originals);
        List<RepoEdits.Problem> problems = RepoEdits.validate(current, originals, tree);
        check(has(problems, "PATCH") && has(problems, "XML") && RepoEdits.hasHard(problems), "attempt 1 has two blocking problems");
        String fixPrompt = RepoEdits.fixPrompt("fix add", problems, current, originals, null);
        check(fixPrompt.contains("return a - b;"), "the fix prompt shows the real content of the file whose patch failed");
        check(fixPrompt.contains("not well-formed XML"), "the fix prompt names the XML problem");

        // Attempt 2: corrections for both.
        String attempt2 = "=== PATCH: app/Main.java ===\n<<<<<<< SEARCH\n    int add(int a, int b) { return a - b; }\n=======\n    int add(int a, int b) { return a + b; }\n>>>>>>> REPLACE\n=== END ===\n"
                + "=== PATCH: app/strings.xml ===\n<<<<<<< SEARCH\n    <string name=\"dark\">Dark mode</string>\n=======\n    <string name=\"dark\">Dark mode</string>\n</resources>\n>>>>>>> REPLACE\n=== END ===\n=== DONE ===\n";
        current = RepoEdits.resolve(current, RepoEdits.parse(attempt2).changes, originals);
        problems = RepoEdits.validate(current, originals, tree);
        check(problems.isEmpty(), "attempt 2 passes: " + problems);
        check(find(current, "app/Main.java").content.contains("a + b"), "final code has the fix");
        check(find(current, "app/strings.xml").content.trim().endsWith("</resources>"), "final XML is closed");

        String ciPrompt = RepoEdits.fixPrompt("fix add", null, current, originals, "JOB build failed\n  failure: app/Main.java:2 missing return\n");
        check(ciPrompt.contains("FAILED") && ciPrompt.contains("missing return") && ciPrompt.contains("a + b"), "CI repair prompt has the report and the files");

        String sys = RepoEdits.editSystem("Lessons from earlier work in this app (apply them):\n- x\n");
        check(sys.contains("=== PATCH:") && sys.contains("=== COPY:") && sys.contains("Lessons from earlier work"), "system prompt explains the format and carries lessons");
        Map<String, String> files = new LinkedHashMap<>();
        files.put("web/index.html", "<html></html>\n");
        Map<String, List<String>> copies = new HashMap<>();
        copies.put("web/index.html", Arrays.asList("docs/index.html", "assets/index.html"));
        String prompt = RepoEdits.editPrompt("o/r", "main", "web/index.html\n", files, copies, new ArrayList<String>(), "do it");
        check(prompt.contains("identical copies: docs/index.html, assets/index.html"), "identical copies are named once");
        check(RepoEdits.continuePrompt("a.js", "tail").contains("a.js"), "continue prompt names the open file");
    }

    private static void lessons() {
        LessonBook book = new LessonBook();
        check(book.add(LessonBook.FIX, "xml", "Check that .xml files are well-formed XML before sending.", 1000), "new lesson is stored");
        check(!book.add(LessonBook.FIX, "android", "check that .XML files are well-formed xml before sending", 2000), "same lesson is not stored twice");
        check(book.size() == 1 && book.all().get(0).hits == 2 && book.all().get(0).tags.contains("android"), "repeat strengthens the lesson and merges tags");
        check(!book.add(LessonBook.FIX, "", "short", 1), "too short to be a lesson");
        book.add(LessonBook.FIX, "json", "Check that .json files are strictly valid JSON before sending.", 3000);
        book.add(LessonBook.PATTERN, "", "Keep identical copies of a file in sync with COPY lines.", 4000);

        List<LessonBook.Lesson> forXml = book.relevant("add a button to the layout xml", 5);
        check(forXml.size() == 2 && forXml.get(0).text.contains(".xml"), "matching tagged lesson comes first, untagged lessons follow: " + forXml.size());
        List<LessonBook.Lesson> forPy = book.relevant("fix the python script", 5);
        check(forPy.size() == 1 && forPy.get(0).kind.equals(LessonBook.PATTERN), "lessons tagged for other file types are left out");
        check(book.relevant("xml json", 1).size() == 1 && book.relevant("xml", 0).isEmpty(), "limit is respected");
        check(LessonBook.promptBlock(forXml).startsWith("Lessons from earlier work") && LessonBook.promptBlock(new ArrayList<LessonBook.Lesson>()).isEmpty(),
                "prompt block");

        LessonBook copy = LessonBook.parse(book.serialize());
        check(copy.size() == 3 && copy.all().get(0).hits == 2 && copy.all().get(2).kind.equals(LessonBook.PATTERN), "round trip through storage");
        check(LessonBook.parse("").size() == 0 && LessonBook.parse(null).size() == 0 && LessonBook.parse("garbage line\n").size() == 0, "bad storage is ignored");

        LessonBook full = new LessonBook();
        for (int i = 0; i < LessonBook.MAX_LESSONS + 20; i++) full.add(LessonBook.FIX, "t", "Lesson number " + i + " about something specific.", i);
        check(full.size() == LessonBook.MAX_LESSONS, "book is capped");
        full.add(LessonBook.FIX, "t", "Lesson number 50 about something specific.", 9999);
        boolean kept = false;
        for (LessonBook.Lesson l : full.all()) if (l.text.contains("number 50 ")) kept = l.hits == 2;
        check(kept, "a repeated lesson survives");
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 100; i++) longText.append("word ");
        LessonBook one = new LessonBook();
        one.add(LessonBook.FIX, "", longText.toString(), 1);
        check(one.all().get(0).text.length() <= LessonBook.MAX_TEXT, "lesson text is capped");

        for (String code : new String[]{"ELISION", "SHRUNK", "JSON", "XML", "YAML", "BRACKETS", "NOT_READ", "MARKER", "EMPTY", "CONFLICT"}) {
            check(LessonBook.ruleFor(code, "java").length() > 20, "rule text for " + code);
        }
        check(LessonBook.ruleFor("PATCH", "java").isEmpty(), "no generic rule for a failed patch");
    }

    private static void commands() {
        check(RepoEdits.isUnlinkCommand("/unlink") && RepoEdits.isUnlinkCommand("  /UNLINK  ") && RepoEdits.isUnlinkCommand("/detach"), "unlink command");
        check(RepoEdits.isUnlinkCommand("/فصل") && RepoEdits.isUnlinkCommand("/إلغاء الربط") && RepoEdits.isUnlinkCommand("/الغاء الربط"), "Arabic unlink command");
        check(!RepoEdits.isUnlinkCommand(null) && !RepoEdits.isUnlinkCommand("") && !RepoEdits.isUnlinkCommand("unlink")
                && !RepoEdits.isUnlinkCommand("/unlink the old import in Main.java"), "a request that mentions unlink is not the command");
        check(RepoEdits.repoTag("m777m44/Heroes-GPT.app").equals("repo_m777m44_heroes_gpt_app"), "repository tag is one word");
        check(RepoEdits.repoTag("a/b").equals(RepoEdits.repoTag("A/B")) && !RepoEdits.repoTag("a/b").equals(RepoEdits.repoTag("a/c")), "repository tag ignores case only");
        check(RepoEdits.repoTag(null).equals("repo_"), "repository tag of nothing");
        check(RepoEdits.fileMode("100755", "echo hi\n").equals("100755"), "an executable file stays executable");
        check(RepoEdits.fileMode("100644", "#!/bin/sh\n").equals("100644"), "an ordinary file stays ordinary");
        check(RepoEdits.fileMode(null, "#!/usr/bin/env bash\nset -e\n").equals("100755") && RepoEdits.fileMode("", "#!/bin/sh\n").equals("100755"),
                "a new script is created executable");
        check(RepoEdits.fileMode(null, "class A {}\n").equals("100644") && RepoEdits.fileMode(null, null).equals("100644"), "a new source file is ordinary");
    }

    private static void taskStatus() {
        check(TaskStatus.clip(null).isEmpty(), "null status");
        check(TaskStatus.clip("  Building\nyour   app  ").equals("Building your app"), "status is one clean line");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 50; i++) sb.append("very long ");
        check(TaskStatus.clip(sb.toString()).length() <= TaskStatus.MAX_STATUS, "status is capped");
        check(TaskStatus.title(true, true).contains("HEROES AGENTS") && TaskStatus.title(false, true).contains("HEROES AGENTS"), "running title");
        check(TaskStatus.doneTitle(true, true, false).startsWith("✅") && TaskStatus.doneTitle(false, false, false).startsWith("⚠️")
                && TaskStatus.doneTitle(true, false, true).startsWith("⏹"), "completion titles");
        check(TaskStatus.stopLabel(true).equals("إغلاق") && TaskStatus.stopLabel(false).equals("Stop"), "stop action label");
        check(TaskStatus.elapsed(0).equals("0:00") && TaskStatus.elapsed(65_000).equals("1:05") && TaskStatus.elapsed(3_725_000).equals("1:02:05"), "elapsed time");
    }
}
