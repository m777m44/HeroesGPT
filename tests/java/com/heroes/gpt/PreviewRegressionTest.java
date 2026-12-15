package com.heroes.gpt;

import java.util.Arrays;
import java.util.Collections;

public final class PreviewRegressionTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    public static void main(String[] args) {
        String html = "<html><head><link href='css/main.css' rel='stylesheet'></head><body>" +
                "<script src='js/first.js'></script><script src='js/second.js'></script></body></html>";
        String merged = WebPreviewResolver.inline(html, "site/index.html", Arrays.asList(
                new WebPreviewResolver.File("site/css/main.css", "body{color:red}"),
                new WebPreviewResolver.File("site/js/first.js", "const first = 1;"),
                new WebPreviewResolver.File("site/js/second.js", "const second = first + 1;"),
                new WebPreviewResolver.File("unrelated.js", "THIS_MUST_NOT_RUN")));
        check(merged.contains("body{color:red}"), "CSS resolution/attribute order");
        check(merged.indexOf("const first") < merged.indexOf("const second"), "script order");
        check(!merged.contains("THIS_MUST_NOT_RUN"), "unlinked file injected");
        String bad = WebPreviewResolver.inline("<script src='../x.js'></script>", "index.html",
                Collections.singletonList(new WebPreviewResolver.File("x.js", "bad()")));
        check(!bad.contains("bad()"), "path traversal");
        String duplicate = WebPreviewResolver.inline("<script src='app.js'></script>", "index.html", Arrays.asList(
                new WebPreviewResolver.File("app.js", "old()"), new WebPreviewResolver.File("app.js", "newer()")));
        check(!duplicate.contains("old()") && !duplicate.contains("newer()"), "ambiguous version selected");
        String module = WebPreviewResolver.inline("<script type='module' src='m.js'></script>", "index.html",
                Collections.singletonList(new WebPreviewResolver.File("m.js", "export const n = 1;")));
        check(module.contains("src='m.js'"), "module semantics changed");
        CodeArtifacts.Artifact a = new CodeArtifacts.Artifact();
        a.id = "one"; a.ext = "html"; a.fileName = "index.html";
        a.content = "<html><body>ORIGINAL</body></html>";
        CodeArtifacts.Artifact edited = new CodeArtifacts.Artifact();
        edited.id = a.id; edited.ext = a.ext; edited.fileName = a.fileName;
        edited.content = "<html><body>EDITED</body></html>";
        String preview = CodeArtifacts.mergeWebPreviewHtml(Collections.singletonList(a), edited);
        check(preview.contains("EDITED") && !preview.contains("ORIGINAL"), "unsaved edit missing");
        CodeArtifacts.Artifact prior = new CodeArtifacts.Artifact();
        prior.fileName = "index.html"; prior.content = "A old";
        CodeArtifacts.Artifact newer = new CodeArtifacts.Artifact();
        newer.fileName = "index.html"; newer.content = "A new";
        CodeArtifacts.Artifact oldOnly = new CodeArtifacts.Artifact();
        oldOnly.fileName = "old.css"; oldOnly.content = "A style";
        java.util.List<CodeArtifacts.Artifact> snapshot = ArtifactSnapshots.merge(
                Arrays.asList(prior, oldOnly), Collections.singletonList(newer));
        check(snapshot.size() == 2 && "A new".equals(snapshot.get(0).content),
                "generated file supersedes originating snapshot");
        newer.content = "B changed"; oldOnly.content = "B style";
        check("A new".equals(snapshot.get(0).content) && "A style".equals(snapshot.get(1).content),
                "deployment snapshots do not share mutable artifacts");

        java.util.Set<String> expandedA = new java.util.HashSet<>();
        java.util.Set<String> dismissedA = new java.util.HashSet<>();
        java.util.Map<String, String> editsA = new java.util.HashMap<>();
        java.util.List<String> namesA = new java.util.ArrayList<>();
        java.util.Map<String, String> contentsA = new java.util.HashMap<>();
        java.util.List<CodeArtifacts.Artifact> importsA = new java.util.ArrayList<>();
        editsA.put("m1", "A secret"); contentsA.put("project.txt", "A content");
        ProjectViewState chatA = ProjectViewState.capture(expandedA, dismissedA, editsA,
                namesA, contentsA, importsA, false);
        editsA.clear(); editsA.put("m1", "B secret");
        contentsA.clear(); contentsA.put("project.txt", "B content");
        ProjectViewState chatB = ProjectViewState.capture(expandedA, dismissedA, editsA,
                namesA, contentsA, importsA, true);
        chatA.restore(expandedA, dismissedA, editsA, namesA, contentsA, importsA);
        check("A secret".equals(editsA.get("m1")) && "A content".equals(contentsA.get("project.txt")),
                "returning to A restores only A project state");
        chatB.restore(expandedA, dismissedA, editsA, namesA, contentsA, importsA);
        check("B secret".equals(editsA.get("m1")) && "B content".equals(contentsA.get("project.txt")),
                "returning to B restores only B project state");

        CodeArtifacts.Artifact root = new CodeArtifacts.Artifact();
        root.id = "root"; root.fileName = "web/index.html"; root.ext = "html"; root.content = "<script type='module' src='js/main.js'></script>";
        CodeArtifacts.Artifact moduleFile = new CodeArtifacts.Artifact();
        moduleFile.id = "module"; moduleFile.fileName = "web/js/main.js"; moduleFile.ext = "js"; moduleFile.content = "import './dep.js';";
        CodeArtifacts.Artifact dependency = new CodeArtifacts.Artifact();
        dependency.id = "dependency"; dependency.fileName = "web/js/dep.js"; dependency.ext = "js"; dependency.content = "export const ok = true;";
        ProjectWebPreview project = ProjectWebPreview.create(Arrays.asList(root, moduleFile, dependency), moduleFile);
        check("web/index.html".equals(project.entry()), "project preview starts at index rather than selected source");
        check("import './dep.js';".equals(project.content("web/js/main.js")), "modules are served unchanged");
        check(project.content("../web/js/main.js") == null && project.content("/web/index.html") == null, "unsafe paths rejected");
        check("text/javascript".equals(ProjectWebPreview.mime("web/js/main.js")), "module MIME type");
        CodeArtifacts.Artifact other = new CodeArtifacts.Artifact();
        other.id = "other"; other.fileName = "other/index.html"; other.ext = "html"; other.content = "other";
        check("ambiguous-entry".equals(ProjectWebPreview.create(Arrays.asList(root, other), null).error()), "ambiguous entries are not guessed");
        check("web/index.html".equals(ProjectWebPreview.create(Arrays.asList(root, other), root).entry()), "explicit html selection");
        other.fileName = root.fileName;
        check("ambiguous-entry".equals(ProjectWebPreview.create(Arrays.asList(root, other), null).error()), "duplicate index rejected");
        check("no-entry".equals(ProjectWebPreview.create(Collections.singletonList(moduleFile), moduleFile).error()), "no fake native runtime");
        WebScriptDiagnostics.Extraction scripts = WebScriptDiagnostics.extract("<html>\n<head>\n<script>\nlet x = ;\n</script>\n<script type='module'>export const x=1</script>\n<script src='app.js'></script></head>", "html");
        check(scripts.scripts.size() == 1 && scripts.scripts.get(0).startLine == 3, "inline script location");
        check(scripts.scripts.get(0).source.contains("let x = ;"), "source preserved for syntax check");
        check(scripts.skipped == 2, "module/external scripts excluded");
        check(WebScriptDiagnostics.extract("const x = 1;", "js").scripts.size() == 1, "standalone script");
        java.util.Set<String> keywords = VaultQuery.keywords("ابني تطبيق حاسبة علمية");
        check(keywords.contains("calculator"), "Arabic task maps to calculator");
        check(VaultQuery.score("project/templates/calculator/app.js", keywords) > 0, "relevant vault reference");
        check(VaultQuery.score("project/test/calculator.js", keywords) == 0, "test source skipped");
        check(VaultQuery.score("project/templates/notes/app.js", keywords) == 0, "irrelevant source skipped");
        check(VaultQuery.keywords("build an android application").isEmpty(), "generic terms do not select arbitrary files");
        System.out.println("Preview and vault query regression tests passed");
    }
}
