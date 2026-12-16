package com.heroes.gpt;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v30 — the self-review a project gets before it is built.
 *
 * {@link #review} reads the merged project the way a compiler front end would and reports what
 * would break the build or the first launch: a manifest that is not XML or has no launcher
 * activity, an activity class that does not exist, {@code R.layout.x} / {@code R.id.x} /
 * {@code @string/x} with nothing behind them, unbalanced brackets, broken JSON, a page that
 * loads a script the project does not contain, placeholder text left where code should be.
 * Mechanical problems are repaired on the spot (see {@link Issue#fixed}); the rest is handed
 * to the model by {@link #repairPrompt} and checked again, in a loop, until nothing is left.
 *
 * <p>The score is a statement about these checks only: 100 means none of them found anything.
 * It is not a proof that the app has no bugs. Pure Java so it is covered by JVM tests.
 */
public final class ProjectLint {

    private ProjectLint() { }

    /** One finding. */
    public static final class Issue {
        public final String path;
        public final String code;
        public final String message;
        /** Hard issues break the build or the launch; soft ones are advice. */
        public final boolean hard;
        /** True when {@link #review} already repaired it. */
        public final boolean fixed;

        Issue(String path, String code, String message, boolean hard, boolean fixed) {
            this.path = path;
            this.code = code;
            this.message = message;
            this.hard = hard;
            this.fixed = fixed;
        }

        @Override public String toString() {
            return (fixed ? "fixed · " : hard ? "error · " : "note · ") + path + ": " + message;
        }
    }

    /** Result of one review pass. */
    public static final class Report {
        public final List<Issue> issues = new ArrayList<>();
        /** The text files after the mechanical repairs. */
        public final Map<String, String> files = new LinkedHashMap<>();

        public List<Issue> open(boolean hardOnly) {
            List<Issue> out = new ArrayList<>();
            for (Issue i : issues) if (!i.fixed && (!hardOnly || i.hard)) out.add(i);
            return out;
        }

        public int fixedCount() {
            int n = 0;
            for (Issue i : issues) if (i.fixed) n++;
            return n;
        }

        public boolean clean() { return open(true).isEmpty(); }

        /** 100 minus 20 for each open error and 3 for each open note, never below 0. */
        public int score() {
            int s = 100;
            for (Issue i : issues) {
                if (i.fixed) continue;
                s -= i.hard ? 20 : 3;
            }
            return Math.max(0, s);
        }

        public String summary() {
            StringBuilder sb = new StringBuilder();
            for (Issue i : issues) sb.append("- ").append(i).append('\n');
            return sb.toString();
        }
    }

    private static final Pattern PACKAGE_DECL = Pattern.compile("(?m)^\\s*package\\s+([A-Za-z_][\\w.]*)\\s*;?");
    private static final Pattern TYPE_DECL = Pattern.compile(
            "(?m)^\\s*(?:public\\s+|final\\s+|abstract\\s+|open\\s+|data\\s+|internal\\s+)*(?:class|interface|enum|object)\\s+([A-Za-z_]\\w*)");
    private static final Pattern MANIFEST_COMPONENT = Pattern.compile(
            "<(activity|service|receiver|provider)\\b([^>]*)>", Pattern.DOTALL);
    private static final Pattern NAME_ATTR = Pattern.compile("android:name\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern R_LAYOUT = Pattern.compile("\\bR\\.layout\\.([A-Za-z_]\\w*)");
    private static final Pattern R_ID = Pattern.compile("\\bR\\.id\\.([A-Za-z_]\\w*)");
    private static final Pattern R_STRING = Pattern.compile("\\bR\\.string\\.([A-Za-z_]\\w*)");
    private static final Pattern R_DRAWABLE = Pattern.compile("\\bR\\.(drawable|mipmap)\\.([A-Za-z_]\\w*)");
    private static final Pattern ID_DEF = Pattern.compile("@\\+id/([A-Za-z_]\\w*)");
    private static final Pattern ITEM_ID_DEF = Pattern.compile("<item\\b[^>]*type\\s*=\\s*\"id\"[^>]*name\\s*=\\s*\"([^\"]+)\"|<item\\b[^>]*name\\s*=\\s*\"([^\"]+)\"[^>]*type\\s*=\\s*\"id\"");
    private static final Pattern XML_REF = Pattern.compile("\"@(string|drawable|mipmap|layout|color|style|dimen)/([A-Za-z_][\\w.]*)\"");
    private static final Pattern VALUE_DEF = Pattern.compile("<(string|color|dimen|style|string-array|integer|bool)\\b[^>]*\\bname\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern HTML_REF = Pattern.compile(
            "<(?:script|img|link|source|audio|video)\\b[^>]*?\\b(?:src|href)\\s*=\\s*[\"']([^\"'#?]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLACEHOLDER = Pattern.compile(
            "(?im)^\\s*(?://|#|/\\*|<!--|\\*)\\s*(?:\\.{3}\\s*)?(?:rest of (?:the )?(?:code|file|implementation)|existing code|"
                    + "remaining code|code omitted|same as before|your code here|implementation here|add your code)\\b");

    /**
     * Reviews a project.
     *
     * @param textFiles path → content of every text file
     * @param allPaths  every path of the project, binary files included (may be null)
     */
    public static Report review(Map<String, String> textFiles, Set<String> allPaths) {
        Report rep = new Report();
        if (textFiles != null) rep.files.putAll(textFiles);
        Set<String> paths = new TreeSet<>(rep.files.keySet());
        if (allPaths != null) paths.addAll(allPaths);

        String manifestPath = paths.contains("app/src/main/AndroidManifest.xml") ? "app/src/main/AndroidManifest.xml"
                : paths.contains("AndroidManifest.xml") ? "AndroidManifest.xml" : null;
        String resRoot = manifestPath == null ? null
                : manifestPath.startsWith("app/") ? "app/src/main/res/" : "res/";

        generic(rep);
        if (manifestPath != null && rep.files.containsKey(manifestPath)) {
            android(rep, paths, manifestPath, resRoot);
        }
        flutter(rep, paths);
        web(rep, paths);
        return rep;
    }

    // ------------------------------------------------------------------ Flutter / Dart

    private static void flutter(Report rep, Set<String> paths) {
        String pubspecPath = null;
        boolean hasDart = false;
        for (String p : paths) {
            if (p.equals("pubspec.yaml") || p.endsWith("/pubspec.yaml")) pubspecPath = p;
            if (p.endsWith(".dart")) hasDart = true;
        }
        if (pubspecPath == null && !hasDart) return;
        String pubspec = pubspecPath == null ? null : rep.files.get(pubspecPath);
        if (pubspecPath != null && (pubspec == null || pubspec.trim().isEmpty())) {
            rep.issues.add(new Issue(pubspecPath, "flutter_pubspec_empty", "pubspec.yaml is empty", true, false));
        }
        if (hasDart && pubspec != null) {
            boolean hasMain = false;
            for (String p : paths) {
                if (p.endsWith("main.dart")) {
                    String txt = rep.files.get(p);
                    if (txt != null && (txt.contains("main(") || txt.contains("runApp("))) {
                        hasMain = true;
                        break;
                    }
                }
            }
            if (!hasMain) {
                rep.issues.add(new Issue(pubspecPath, "flutter_missing_main",
                        "missing lib/main.dart entry point with main()/runApp()", true, false));
            }
            for (String asset : WandboxCompat.parsePubspecAssets(pubspec)) {
                if (asset.endsWith("/")) {
                    boolean any = false;
                    for (String p : paths) if (p.startsWith(asset)) { any = true; break; }
                    if (!any) {
                        rep.issues.add(new Issue(pubspecPath, "flutter_missing_asset_dir",
                                "declared asset directory has no files in project: " + asset, false, false));
                    }
                } else if (!paths.contains(asset)) {
                    rep.issues.add(new Issue(pubspecPath, "flutter_missing_asset",
                            "declared asset/font file is missing: " + asset, false, false));
                }
            }
        }
        for (Map.Entry<String, String> e : rep.files.entrySet()) {
            String path = e.getKey();
            if (!path.endsWith(".dart")) continue;
            WandboxCompat.StaticCheck chk = WandboxCompat.analyzeFlutterDart(path, e.getValue(), rep.files);
            for (String err : chk.errors) {
                // Skip duplicate main/bracket issues already recorded by generic() or above.
                if (err.contains("غير مكتملة أو مقتطعة") || err.contains("نقطة الدخول lib/main.dart")) continue;
                rep.issues.add(new Issue(path, "flutter_import_or_dep", err, true, false));
            }
        }
    }

    // ------------------------------------------------------------------ checks for any project

    private static void generic(Report rep) {
        for (Map.Entry<String, String> e : new ArrayList<>(rep.files.entrySet())) {
            String path = e.getKey();
            String text = e.getValue() == null ? "" : e.getValue();
            String ext = ext(path);
            if (text.trim().isEmpty()) {
                if (!path.endsWith(".gitkeep") && !path.endsWith("__init__.py")) {
                    rep.issues.add(new Issue(path, "empty", "the file is empty", isCode(ext), false));
                }
                continue;
            }
            if (text.length() > 0 && text.charAt(0) == '\uFEFF') {
                text = text.substring(1);
                rep.files.put(path, text);
                rep.issues.add(new Issue(path, "bom", "removed a byte-order mark that breaks some compilers", false, true));
            }
            if (isCode(ext) && PLACEHOLDER.matcher(text).find()) {
                rep.issues.add(new Issue(path, "placeholder",
                        "a comment stands where code was left out (\"rest of the code\", \"your code here\")", true, false));
            }
            String err = null;
            switch (ext) {
                case "java": case "kt": case "kts": case "js": case "mjs": case "ts": case "c": case "cpp":
                case "h": case "cs": case "go": case "dart": case "swift": case "gradle": case "css":
                    err = RepoEdits.bracketError(text);
                    if (err != null) rep.issues.add(new Issue(path, "brackets", err, true, false));
                    break;
                case "json":
                    err = RepoEdits.jsonError(text);
                    if (err != null) rep.issues.add(new Issue(path, "json", "not valid JSON: " + err, true, false));
                    break;
                case "xml":
                    err = RepoEdits.xmlError(text);
                    if (err != null) rep.issues.add(new Issue(path, "xml", "not well-formed XML: " + err, true, false));
                    break;
                default:
                    break;
            }
        }
    }

    // ------------------------------------------------------------------ Android

    private static void android(Report rep, Set<String> paths, String manifestPath, String resRoot) {
        String manifest = rep.files.get(manifestPath);
        if (RepoEdits.xmlError(manifest) != null) return; // already reported; nothing below can be trusted

        // --- mechanical repairs of the manifest
        String fixedManifest = manifest;
        Matcher cm = MANIFEST_COMPONENT.matcher(manifest);
        StringBuilder rebuilt = new StringBuilder();
        int last = 0;
        boolean addedExported = false;
        while (cm.find()) {
            String kind = cm.group(1);
            String attrs = cm.group(2);
            if (attrs.contains("android:exported")) continue;
            // Android 12+ refuses to install an app whose component has an intent filter but no android:exported.
            int close = manifest.indexOf("</" + kind + ">", cm.end());
            boolean selfClosing = attrs.trim().endsWith("/");
            String bodyText = selfClosing || close < 0 ? "" : manifest.substring(cm.end(), close);
            if (!bodyText.contains("<intent-filter")) continue;
            boolean launcher = bodyText.contains("android.intent.category.LAUNCHER");
            String a = selfClosing ? attrs.substring(0, attrs.lastIndexOf('/')) : attrs;
            rebuilt.append(manifest, last, cm.start());
            rebuilt.append('<').append(kind).append(a.replaceAll("\\s+$", ""))
                    .append(" android:exported=\"").append(launcher || !"receiver".equals(kind) ? "true" : "false").append('"')
                    .append(selfClosing ? " />" : ">");
            last = cm.end();
            addedExported = true;
        }
        if (addedExported) {
            rebuilt.append(manifest.substring(last));
            fixedManifest = rebuilt.toString();
            rep.issues.add(new Issue(manifestPath, "exported",
                    "added android:exported to a component with an intent filter (required since Android 12)", true, true));
        }

        boolean usesNet = false;
        for (Map.Entry<String, String> e : rep.files.entrySet()) {
            String ext = ext(e.getKey());
            if (!"java".equals(ext) && !"kt".equals(ext)) continue;
            String t = e.getValue();
            if (t.contains("WebView") || t.contains("HttpURLConnection") || t.contains("OkHttp")
                    || t.contains("Retrofit") || t.contains("java.net.URL") || t.contains("Socket(")) {
                usesNet = true;
                break;
            }
        }
        if (usesNet && !fixedManifest.contains("android.permission.INTERNET")) {
            int app = fixedManifest.indexOf("<application");
            if (app > 0) {
                fixedManifest = fixedManifest.substring(0, app)
                        + "<uses-permission android:name=\"android.permission.INTERNET\" />\n    "
                        + fixedManifest.substring(app);
                rep.issues.add(new Issue(manifestPath, "internet",
                        "added the INTERNET permission: the code opens network connections", true, true));
            }
        }
        if (!fixedManifest.equals(manifest)) {
            manifest = fixedManifest;
            rep.files.put(manifestPath, manifest);
        }

        // --- what the manifest declares
        if (!manifest.contains("<application")) {
            rep.issues.add(new Issue(manifestPath, "no-application", "the manifest has no <application>", true, false));
            return;
        }
        if (!manifest.contains("android.intent.category.LAUNCHER")) {
            rep.issues.add(new Issue(manifestPath, "no-launcher",
                    "no activity has the MAIN/LAUNCHER intent filter, so the app would have no icon to open", true, false));
        }

        // --- classes of the project
        Map<String, String> classPackage = new LinkedHashMap<>();
        Set<String> simpleNames = new HashSet<>();
        for (Map.Entry<String, String> e : rep.files.entrySet()) {
            String ext = ext(e.getKey());
            if (!"java".equals(ext) && !"kt".equals(ext)) continue;
            Matcher pm = PACKAGE_DECL.matcher(e.getValue());
            String pkg = pm.find() ? pm.group(1) : "";
            Matcher tm = TYPE_DECL.matcher(e.getValue());
            boolean any = false;
            while (tm.find()) {
                any = true;
                simpleNames.add(tm.group(1));
                classPackage.put((pkg.isEmpty() ? "" : pkg + ".") + tm.group(1), e.getKey());
            }
            if (!any) {
                rep.issues.add(new Issue(e.getKey(), "no-type", "no class, interface or enum is declared here", false, false));
            }
            if ("java".equals(ext)) {
                String file = e.getKey().substring(e.getKey().lastIndexOf('/') + 1, e.getKey().length() - 5);
                Matcher pub = Pattern.compile("(?m)^\\s*public\\s+(?:final\\s+|abstract\\s+)*(?:class|interface|enum)\\s+([A-Za-z_]\\w*)")
                        .matcher(e.getValue());
                if (pub.find() && !pub.group(1).equals(file)) {
                    rep.issues.add(new Issue(e.getKey(), "class-file",
                            "the public class " + pub.group(1) + " must be in a file called " + pub.group(1) + ".java", true, false));
                }
            }
        }

        String manifestPkg = "";
        Matcher mp = Pattern.compile("<manifest\\b[^>]*\\bpackage\\s*=\\s*\"([^\"]+)\"", Pattern.DOTALL).matcher(manifest);
        if (mp.find()) manifestPkg = mp.group(1);
        if (manifestPkg.isEmpty()) {
            String gradle = rep.files.get("app/build.gradle");
            if (gradle != null) {
                Matcher ns = Pattern.compile("(?:namespace|applicationId)\\s*=?\\s*[\"']([^\"']+)[\"']").matcher(gradle);
                if (ns.find()) manifestPkg = ns.group(1);
            }
        }

        cm = MANIFEST_COMPONENT.matcher(manifest);
        while (cm.find()) {
            Matcher nm = NAME_ATTR.matcher(cm.group(2));
            if (!nm.find()) continue;
            String name = nm.group(1);
            String full = name.startsWith(".") ? manifestPkg + name : (name.indexOf('.') < 0 ? manifestPkg + "." + name : name);
            String simple = name.substring(name.lastIndexOf('.') + 1);
            if (!simpleNames.contains(simple)) {
                // Classes of libraries (androidx…) are declared with a full name that is not the app's.
                if (name.startsWith(".") || name.indexOf('.') < 0 || (!manifestPkg.isEmpty() && name.startsWith(manifestPkg))) {
                    rep.issues.add(new Issue(manifestPath, "missing-class",
                            "<" + cm.group(1) + "> names " + name + ", but the project has no class " + simple, true, false));
                }
            } else if (!manifestPkg.isEmpty() && !classPackage.containsKey(full)) {
                String where = null;
                for (Map.Entry<String, String> e : classPackage.entrySet()) {
                    if (e.getKey().endsWith("." + simple) || e.getKey().equals(simple)) where = e.getKey();
                }
                rep.issues.add(new Issue(manifestPath, "wrong-package",
                        "<" + cm.group(1) + "> resolves to " + full + ", but the class is declared as "
                                + (where == null ? simple : where)
                                + ". The package line of the class and the app's package must agree.", true, false));
            }
        }

        // --- resources
        Set<String> layouts = new HashSet<>(), drawables = new HashSet<>(), ids = new HashSet<>();
        Map<String, Set<String>> values = new LinkedHashMap<>();
        for (String p : paths) {
            if (!p.startsWith(resRoot)) continue;
            String rest = p.substring(resRoot.length());
            int slash = rest.indexOf('/');
            if (slash < 0) continue;
            String folder = rest.substring(0, slash);
            String file = rest.substring(slash + 1);
            String base = file.indexOf('.') > 0 ? file.substring(0, file.indexOf('.')) : file;
            if (folder.startsWith("layout")) layouts.add(base);
            if (folder.startsWith("drawable") || folder.startsWith("mipmap")) drawables.add(base);
            if (!base.equals(base.toLowerCase(Locale.ROOT)) || !base.matches("[a-z_][a-z0-9_]*")) {
                rep.issues.add(new Issue(p, "res-name",
                        "a resource file name may only use a-z, 0-9 and _ and must start with a letter", true, false));
            }
        }
        for (Map.Entry<String, String> e : rep.files.entrySet()) {
            if (!e.getKey().startsWith(resRoot) || !e.getKey().endsWith(".xml")) continue;
            Matcher im = ID_DEF.matcher(e.getValue());
            while (im.find()) ids.add(im.group(1));
            im = ITEM_ID_DEF.matcher(e.getValue());
            while (im.find()) ids.add(im.group(1) != null ? im.group(1) : im.group(2));
            if (e.getKey().startsWith(resRoot + "values")) {
                Matcher vm = VALUE_DEF.matcher(e.getValue());
                while (vm.find()) {
                    String type = vm.group(1).equals("string-array") ? "array" : vm.group(1);
                    Set<String> set = values.get(type);
                    if (set == null) {
                        set = new HashSet<>();
                        values.put(type, set);
                    }
                    set.add(vm.group(2).replace('.', '_'));
                }
            }
        }
        Set<String> strings = values.containsKey("string") ? values.get("string") : new HashSet<String>();

        Set<String> reported = new HashSet<>();
        for (Map.Entry<String, String> e : rep.files.entrySet()) {
            String ext = ext(e.getKey());
            String t = e.getValue();
            if ("java".equals(ext) || "kt".equals(ext)) {
                Matcher m = R_LAYOUT.matcher(t);
                while (m.find()) {
                    if (!layouts.contains(m.group(1)) && reported.add(e.getKey() + "#layout#" + m.group(1))) {
                        rep.issues.add(new Issue(e.getKey(), "missing-layout",
                                "uses R.layout." + m.group(1) + ", but there is no layout/" + m.group(1) + ".xml", true, false));
                    }
                }
                m = R_ID.matcher(t);
                while (m.find()) {
                    if (!ids.contains(m.group(1)) && !isFrameworkId(t, m.start())
                            && reported.add(e.getKey() + "#id#" + m.group(1))) {
                        rep.issues.add(new Issue(e.getKey(), "missing-id",
                                "uses R.id." + m.group(1) + ", but no layout declares @+id/" + m.group(1), true, false));
                    }
                }
                m = R_STRING.matcher(t);
                while (m.find()) {
                    if (!strings.contains(m.group(1)) && !isFrameworkId(t, m.start())
                            && reported.add(e.getKey() + "#string#" + m.group(1))) {
                        rep.issues.add(new Issue(e.getKey(), "missing-string",
                                "uses R.string." + m.group(1) + ", but strings.xml has no such entry", true, false));
                    }
                }
                m = R_DRAWABLE.matcher(t);
                while (m.find()) {
                    if (!drawables.contains(m.group(2)) && !isFrameworkId(t, m.start())
                            && reported.add(e.getKey() + "#drawable#" + m.group(2))) {
                        rep.issues.add(new Issue(e.getKey(), "missing-drawable",
                                "uses R." + m.group(1) + "." + m.group(2) + ", but there is no such image or drawable", true, false));
                    }
                }
            } else if ("xml".equals(ext) && (e.getKey().equals(manifestPath) || e.getKey().startsWith(resRoot))) {
                Matcher m = XML_REF.matcher(t);
                while (m.find()) {
                    String type = m.group(1);
                    String name = m.group(2).replace('.', '_');
                    boolean ok;
                    if ("layout".equals(type)) ok = layouts.contains(name);
                    else if ("drawable".equals(type) || "mipmap".equals(type)) ok = drawables.contains(name);
                    else if ("color".equals(type)) ok = has(values, "color", name) || paths.contains(resRoot + "color/" + name + ".xml");
                    else ok = has(values, type, name);
                    if (!ok && reported.add(e.getKey() + "#" + type + "#" + name)) {
                        rep.issues.add(new Issue(e.getKey(), "missing-" + type,
                                "refers to @" + type + "/" + m.group(2) + ", which the project does not define", true, false));
                    }
                }
            }
        }
    }

    private static boolean has(Map<String, Set<String>> values, String type, String name) {
        Set<String> s = values.get(type);
        return s != null && s.contains(name);
    }

    /** True when {@code R.x.y} at {@code at} is really {@code android.R.x.y}. */
    private static boolean isFrameworkId(String text, int at) {
        return at >= 8 && text.regionMatches(at - 8, "android.", 0, 8);
    }

    // ------------------------------------------------------------------ web

    private static void web(Report rep, Set<String> paths) {
        for (Map.Entry<String, String> e : rep.files.entrySet()) {
            String ext = ext(e.getKey());
            if (!"html".equals(ext) && !"htm".equals(ext)) continue;
            String dir = e.getKey().contains("/") ? e.getKey().substring(0, e.getKey().lastIndexOf('/') + 1) : "";
            Matcher m = HTML_REF.matcher(e.getValue());
            Set<String> seen = new HashSet<>();
            while (m.find()) {
                String ref = m.group(1).trim();
                String low = ref.toLowerCase(Locale.ROOT);
                if (ref.isEmpty() || low.startsWith("http:") || low.startsWith("https:") || low.startsWith("//")
                        || low.startsWith("data:") || low.startsWith("blob:") || low.startsWith("javascript:")
                        || low.startsWith("mailto:") || low.startsWith("tel:") || ref.contains("{")) continue;
                String target = ref.startsWith("/") ? ref.substring(1) : dir + ref;
                while (target.startsWith("./")) target = target.substring(2);
                target = target.replace("/./", "/");
                if (target.contains("../")) continue;
                boolean found = paths.contains(target);
                if (!found) {
                    // The packager may have placed the page and its files in the same folder under another root.
                    String tail = "/" + (ref.startsWith("/") ? ref.substring(1) : ref).replaceFirst("^\\./", "");
                    for (String p : paths) if (p.endsWith(tail)) { found = true; break; }
                }
                if (!found && seen.add(ref)) {
                    rep.issues.add(new Issue(e.getKey(), "missing-asset",
                            "loads " + ref + ", which is not among the project's files", !low.endsWith(".ico"), false));
                }
            }
        }
    }

    // ------------------------------------------------------------------ the request to the model

    /**
     * The message that asks the model to repair what the review could not, in the file
     * protocol of {@link RepoEdits}: whole files, complete, nothing but the files.
     *
     * @param request what the user asked the project to be, for context (may be "")
     */
    public static String repairPrompt(Report rep, String request, int maxChars) {
        List<Issue> open = rep.open(false);
        StringBuilder sb = new StringBuilder();
        sb.append("A review of the project before its build found these problems:\n");
        Set<String> involved = new TreeSet<>();
        for (Issue i : open) {
            sb.append("- ").append(i.hard ? "ERROR " : "note ").append(i.path).append(": ").append(i.message).append('\n');
            if (i.hard) involved.add(i.path);
        }
        sb.append("\nFix every ERROR. Send each file you change in full, in the format\n")
                .append(RepoEdits.FILE_OPEN).append(" path ===\n<complete content>\n").append(RepoEdits.END)
                .append("\nA missing layout, string, id or class may be fixed either by adding it or by ")
                .append("correcting the reference, whichever keeps the app working. Do not shorten files and do not ")
                .append("leave placeholders. End with ").append(RepoEdits.DONE).append('\n');
        if (request != null && !request.trim().isEmpty()) {
            String r = request.trim();
            sb.append("\nWhat the project is meant to be:\n").append(r.length() > 1500 ? r.substring(0, 1500) : r).append('\n');
        }
        sb.append("\nAll paths of the project:\n");
        for (String p : rep.files.keySet()) sb.append(p).append('\n');
        sb.append("\nThe files involved:\n");
        int budget = Math.max(4000, maxChars);
        // Files with errors first, then the files that usually hold the other half of the problem.
        List<String> order = new ArrayList<>(involved);
        for (String p : rep.files.keySet()) {
            if (involved.contains(p)) continue;
            if (p.endsWith("AndroidManifest.xml") || p.endsWith("strings.xml") || p.contains("/layout")) order.add(p);
        }
        for (String p : order) {
            String text = rep.files.get(p);
            if (text == null) continue;
            if (text.length() > budget) continue;
            budget -= text.length();
            sb.append(RepoEdits.FILE_OPEN).append(' ').append(p).append(" ===\n").append(text);
            if (!text.endsWith("\n")) sb.append('\n');
            sb.append(RepoEdits.END).append("\n\n");
        }
        return sb.toString();
    }

    /**
     * Applies the model's reply to the files and returns how many files changed. Only whole
     * FILE blocks and SEARCH/REPLACE patches that apply cleanly are taken; paths outside the
     * project root and deletions of the manifest are ignored.
     */
    public static int applyReply(Map<String, String> files, String reply) {
        if (reply == null || reply.isEmpty()) return 0;
        RepoEdits.Parsed parsed = RepoEdits.parse(reply);
        int changed = 0;
        for (RepoEdits.Change c : parsed.changes) {
            if (c.path == null || c.path.isEmpty() || !RepoEdits.safePath(c.path)) continue;
            if (parsed.cutOff() && c.path.equals(parsed.openPath)) continue; // half a file is worse than none
            if (c.delete) {
                if (c.path.endsWith("AndroidManifest.xml")) continue;
                if (files.remove(c.path) != null) changed++;
            } else if (c.patch != null) {
                String base = files.get(c.path);
                if (base == null) continue;
                RepoEdits.Patched p = RepoEdits.applyPatch(base, c.patch);
                if (p.error == null && p.text != null && !p.text.equals(base)) {
                    files.put(c.path, p.text);
                    changed++;
                }
            } else if (c.copyFrom == null && c.content != null && !c.content.trim().isEmpty()) {
                if (!c.content.equals(files.get(c.path))) {
                    files.put(c.path, c.content);
                    changed++;
                }
            }
        }
        return changed;
    }

    private static String ext(String path) {
        int dot = path.lastIndexOf('.');
        int slash = path.lastIndexOf('/');
        return dot > slash ? path.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    private static boolean isCode(String ext) {
        switch (ext) {
            case "java": case "kt": case "kts": case "js": case "mjs": case "ts": case "tsx": case "jsx":
            case "py": case "c": case "cpp": case "h": case "cs": case "go": case "rs": case "dart":
            case "swift": case "php": case "html": case "htm": case "css": case "xml": case "gradle":
            case "sh": case "json":
                return true;
            default:
                return false;
        }
    }
}
