package com.heroes.gpt;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * On-phone App, Game & Sketchware Pro Project Builder for HEROESGPT v12 (Heroes All).
 *
 * Generates:
 * 1. Real Sketchware / Sketchware Pro importable backup archives (.swb) with
 *    project metadata, activity file registry, XML widget view trees, MoreBlock/event
 *    logic blocks, library config, and resource stubs.
 * 2. Standalone plain-Java Android APK projects compatible with Buddy's bundled
 *    linux/android-app/build-apk.sh (aapt2 + javac + d8 + zipalign + apksigner, no Gradle).
 * 3. Instant playable HTML5/Canvas games and single-file web apps.
 * 4. Approval-gated APK installation via ApkProvider (content://com.heroes.gpt.apk/...).
 */
public final class SketchwareBuilder {

    public static final class BuildResult {
        public final boolean ok;
        public final String kind;
        public final String title;
        public final File projectDir;
        public final File artifactFile;
        public final String downloadsPath;
        public final String summary;

        BuildResult(boolean ok, String kind, String title, File projectDir,
                    File artifactFile, String downloadsPath, String summary) {
            this.ok = ok;
            this.kind = kind;
            this.title = title;
            this.projectDir = projectDir;
            this.artifactFile = artifactFile;
            this.downloadsPath = downloadsPath;
            this.summary = summary;
        }
    }

    private SketchwareBuilder() {}

    public static File projectsRoot(Context c) {
        File dir = new File(c.getFilesDir(), "buddy_projects");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static String slugify(String name) {
        if (name == null || name.trim().isEmpty()) return "heroes_app";
        String s = name.trim().toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "_");
        s = s.replaceAll("^_+|_+$", "");
        return s.isEmpty() ? ("app_" + (System.currentTimeMillis() % 100000)) : s;
    }

    /** Generates a real Sketchware / Sketchware Pro project directory + importable .swb zip. */
    public static BuildResult createSketchwareProject(Context c, String appName, String pkgName,
                                                      String description, String customJava,
                                                      String[] buttonLabels) {
        try {
            String safeTitle = (appName == null || appName.trim().isEmpty()) ? "Heroes App" : appName.trim();
            String slug = slugify(safeTitle);
            String pkg = (pkgName != null && pkgName.matches("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+"))
                    ? pkgName : ("com.heroes." + slug);
            String scId = String.valueOf(600 + (Math.abs(slug.hashCode()) % 390));

            File dir = new File(projectsRoot(c), "sw_" + slug);
            if (!dir.exists()) dir.mkdirs();

            String[] buttons = (buttonLabels != null && buttonLabels.length > 0)
                    ? buttonLabels
                    : new String[]{"Start", "Action", "Settings"};

            // 1. Sketchware 'project' metadata JSON
            JSONObject projectMeta = new JSONObject()
                    .put("sc_id", scId)
                    .put("my_app_name", safeTitle)
                    .put("my_ws_name", slug)
                    .put("my_sc_pkg_name", pkg)
                    .put("sc_ver_code", "1")
                    .put("sc_ver_name", "1.0")
                    .put("min_sdk", "26")
                    .put("target_sdk", "34")
                    .put("color_primary", "#D77757")
                    .put("color_primary_dark", "#07070B")
                    .put("color_accent", "#4F8BFF")
                    .put("color_control_highlight", "#33D77757")
                    .put("custom_icon", false)
                    .put("description", description == null ? "" : description)
                    .put("generator", "HEROESGPT v15.0.0 · © 2026 HEROESGPT");

            // 2. Sketchware 'file' descriptor (activities)
            JSONObject fileDesc = new JSONObject()
                    .put("activity", new JSONArray().put(new JSONObject()
                            .put("fileName", "main")
                            .put("fileType", 0)
                            .put("orientation", 0)
                            .put("keyboardSetting", 0)
                            .put("options", 1)
                            .put("theme", 0)));

            // 3. Sketchware 'view' XML blocks + widget JSON array
            StringBuilder viewBuf = new StringBuilder();
            viewBuf.append("@main.xml\n");
            viewBuf.append(new JSONObject()
                    .put("id", "linear_root")
                    .put("type", 0)
                    .put("parent", "root")
                    .put("parentType", -1)
                    .put("index", 0)
                    .put("layout", new JSONObject()
                            .put("width", -1).put("height", -1)
                            .put("orientation", 1).put("gravity", 17)
                            .put("paddingLeft", 24).put("paddingTop", 32)
                            .put("paddingRight", 24).put("paddingBottom", 32)
                            .put("backgroundColor", "#07070B"))
                    .toString()).append("\n");
            viewBuf.append(new JSONObject()
                    .put("id", "text_title")
                    .put("type", 4)
                    .put("parent", "linear_root")
                    .put("parentType", 0)
                    .put("index", 0)
                    .put("text", new JSONObject()
                            .put("text", safeTitle)
                            .put("textSize", 26)
                            .put("textColor", "#F3EFE8")
                            .put("textType", 1))
                    .toString()).append("\n");
            viewBuf.append(new JSONObject()
                    .put("id", "text_status")
                    .put("type", 4)
                    .put("parent", "linear_root")
                    .put("parentType", 0)
                    .put("index", 1)
                    .put("text", new JSONObject()
                            .put("text", (description == null || description.isEmpty())
                                    ? "Built with HEROESGPT · Heroes All" : description)
                            .put("textSize", 14)
                            .put("textColor", "#A6A29B"))
                    .toString()).append("\n");
            for (int i = 0; i < buttons.length; i++) {
                viewBuf.append(new JSONObject()
                        .put("id", "btn_" + (i + 1))
                        .put("type", 3)
                        .put("parent", "linear_root")
                        .put("parentType", 0)
                        .put("index", i + 2)
                        .put("text", new JSONObject()
                                .put("text", buttons[i])
                                .put("textSize", 15)
                                .put("textColor", "#FFFFFF"))
                        .put("layout", new JSONObject()
                                .put("width", -1).put("height", -2)
                                .put("marginTop", 12)
                                .put("backgroundColor", i == 0 ? "#D77757" : "#1A1C23"))
                        .toString()).append("\n");
            }

            // 4. Sketchware 'logic' events & ASD blocks
            StringBuilder logicBuf = new StringBuilder();
            logicBuf.append("@MainActivity.java_events\n");
            logicBuf.append("onCreate_initializeLogic\n");
            for (int i = 0; i < buttons.length; i++) {
                logicBuf.append(new JSONObject()
                        .put("eventName", "onClick")
                        .put("eventType", 1)
                        .put("targetId", "btn_" + (i + 1))
                        .put("targetType", 3)
                        .toString()).append("\n");
            }
            logicBuf.append("@MainActivity.java_blocks\n");
            logicBuf.append(new JSONObject()
                    .put("id", "10")
                    .put("opCode", "addSourceDirectly")
                    .put("spec", "add source directly %s.inputOnly")
                    .put("parameters", new JSONArray().put(
                            customJava != null && !customJava.trim().isEmpty()
                                    ? customJava.trim()
                                    : "Toast.makeText(getApplicationContext(), \"" + safeTitle.replace("\"", "'") + " ready!\", Toast.LENGTH_SHORT).show();"))
                    .toString()).append("\n");

            for (int i = 0; i < buttons.length; i++) {
                logicBuf.append("@MainActivity.java_btn_").append(i + 1).append("_onClick\n");
                logicBuf.append(new JSONObject()
                        .put("id", String.valueOf(20 + i))
                        .put("opCode", "setText")
                        .put("spec", "%m.textview setText %s")
                        .put("parameters", new JSONArray().put("text_status").put("Activated: " + buttons[i]))
                        .toString()).append("\n");
            }

            // 5. Sketchware 'library' and 'resource' stubs
            String libraryJson = new JSONObject()
                    .put("compat", new JSONObject().put("useYn", "N"))
                    .put("firebase", new JSONObject().put("useYn", "N"))
                    .toString(2);
            String resourceJson = new JSONObject()
                    .put("images", new JSONArray())
                    .put("sounds", new JSONArray())
                    .put("fonts", new JSONArray())
                    .toString(2);

            // Also include standard Android layout XML & MainActivity.java for direct reference/build
            String layoutXml = buildLayoutXml(safeTitle, description, buttons);
            String mainJava = (customJava != null && customJava.contains("class MainActivity"))
                    ? customJava
                    : buildMainActivityJava(pkg, safeTitle, description, buttons);

            writeText(new File(dir, "project"), projectMeta.toString(2));
            writeText(new File(dir, "file"), fileDesc.toString(2));
            writeText(new File(dir, "view"), viewBuf.toString());
            writeText(new File(dir, "logic"), logicBuf.toString());
            writeText(new File(dir, "library"), libraryJson);
            writeText(new File(dir, "resource"), resourceJson);
            writeText(new File(dir, "activity_main.xml"), layoutXml);
            writeText(new File(dir, "MainActivity.java"), mainJava);

            // Pack standard .swb backup archive
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (ZipOutputStream zos = new ZipOutputStream(baos)) {
                putZip(zos, "project", projectMeta.toString(2));
                putZip(zos, "file", fileDesc.toString(2));
                putZip(zos, "view", viewBuf.toString());
                putZip(zos, "logic", logicBuf.toString());
                putZip(zos, "library", libraryJson);
                putZip(zos, "resource", resourceJson);
                putZip(zos, "app/src/main/res/layout/activity_main.xml", layoutXml);
                putZip(zos, "app/src/main/java/" + pkg.replace('.', '/') + "/MainActivity.java", mainJava);
            }
            byte[] swbBytes = baos.toByteArray();
            File swbFile = new File(dir, slug + ".swb");
            try (FileOutputStream fos = new FileOutputStream(swbFile)) { fos.write(swbBytes); }

            String dl = saveBinaryToDownloads(c, slug + ".swb", swbBytes);
            String summary = "✓ Created Sketchware Pro project \"" + safeTitle + "\" (" + pkg + ")\n"
                    + "• Project ID: " + scId + " · Widgets: " + (buttons.length + 3) + "\n"
                    + "• Local path: " + swbFile.getAbsolutePath() + "\n"
                    + "• Exported: " + dl + "\n"
                    + "• Import in Sketchware Pro via Restore Project (.swb) or compile natively with build-apk.sh.";
            return new BuildResult(true, "sketchware", safeTitle, dir, swbFile, dl, summary);
        } catch (Throwable t) {
            return new BuildResult(false, "sketchware", appName, null, null, "", "Error creating Sketchware project: " + t.getMessage());
        }
    }

    /** Generates a complete plain-Java Android project ready for Buddy's on-phone build-apk.sh. */
    public static BuildResult createAndroidAppProject(Context c, String appName, String pkgName,
                                                      String description, String customMainJava) {
        try {
            String safeTitle = (appName == null || appName.trim().isEmpty()) ? "Heroes Native App" : appName.trim();
            String slug = slugify(safeTitle);
            String pkg = (pkgName != null && pkgName.matches("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+"))
                    ? pkgName : ("com.heroes.app." + slug);

            File dir = new File(projectsRoot(c), "apk_" + slug);
            File javaDir = new File(dir, "java/" + pkg.replace('.', '/'));
            File valuesDir = new File(dir, "res/values");
            File layoutDir = new File(dir, "res/layout");
            javaDir.mkdirs();
            valuesDir.mkdirs();
            layoutDir.mkdirs();

            String manifest = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
                    "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                    "    package=\"" + pkg + "\"\n" +
                    "    android:versionCode=\"1\"\n" +
                    "    android:versionName=\"1.0.0\">\n" +
                    "    <uses-sdk android:minSdkVersion=\"26\" android:targetSdkVersion=\"34\" />\n" +
                    "    <application android:label=\"@string/app_name\"\n" +
                    "        android:theme=\"@android:style/Theme.Material.NoActionBar\">\n" +
                    "        <activity android:name=\".MainActivity\" android:exported=\"true\">\n" +
                    "            <intent-filter>\n" +
                    "                <action android:name=\"android.intent.action.MAIN\" />\n" +
                    "                <category android:name=\"android.intent.category.LAUNCHER\" />\n" +
                    "            </intent-filter>\n" +
                    "        </activity>\n" +
                    "    </application>\n" +
                    "</manifest>\n";

            String strings = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
                    "<resources>\n" +
                    "    <string name=\"app_name\">" + escapeXml(safeTitle) + "</string>\n" +
                    "</resources>\n";

            String[] buttons = new String[]{"Launch", "Stats", "Reset"};
            String mainJava = (customMainJava != null && customMainJava.contains("class MainActivity"))
                    ? customMainJava
                    : buildMainActivityJava(pkg, safeTitle, description, buttons);

            String props = "APP_NAME=" + safeTitle + "\nPACKAGE=" + pkg + "\nVERSION_CODE=1\nVERSION_NAME=1.0.0\n";

            writeText(new File(dir, "AndroidManifest.xml"), manifest);
            writeText(new File(valuesDir, "strings.xml"), strings);
            writeText(new File(layoutDir, "activity_main.xml"), buildLayoutXml(safeTitle, description, buttons));
            File mainFile = new File(javaDir, "MainActivity.java");
            writeText(mainFile, mainJava);
            writeText(new File(dir, "app.properties"), props);

            // Ensure Buddy's build-apk.sh is extracted in files/linux/android-app/
            BuddyEnvManager.extractBundledScripts(c);
            File buildScript = new File(BuddyEnvManager.linuxDir(c), "android-app/build-apk.sh");

            String summary = "✓ Created standalone Android Java APK project \"" + safeTitle + "\"\n"
                    + "• Package: " + pkg + "\n"
                    + "• Directory: " + dir.getAbsolutePath() + "\n"
                    + "• Build command (requires aapt2/javac/d8/apksigner in Linux env):\n"
                    + "  sh " + buildScript.getAbsolutePath() + " " + dir.getAbsolutePath();
            return new BuildResult(true, "android_apk", safeTitle, dir, mainFile, dir.getAbsolutePath(), summary);
        } catch (Throwable t) {
            return new BuildResult(false, "android_apk", appName, null, null, "", "Error creating Android project: " + t.getMessage());
        }
    }

    /** Generates an instant playable single-file HTML5 game/app and opens inside ScriptRunnerActivity. */
    public static BuildResult createHtml5App(Context c, String appName, String htmlContent) {
        try {
            String safeTitle = (appName == null || appName.trim().isEmpty()) ? "Heroes Game" : appName.trim();
            String slug = slugify(safeTitle);
            File dir = new File(projectsRoot(c), "web_" + slug);
            if (!dir.exists()) dir.mkdirs();
            String html = (htmlContent != null && htmlContent.contains("<html"))
                    ? htmlContent : buildStarterArcadeGameHtml(safeTitle);
            File index = new File(dir, "index.html");
            writeText(index, html);
            String dl = saveBinaryToDownloads(c, slug + ".html", html.getBytes(StandardCharsets.UTF_8));
            return new BuildResult(true, "html5", safeTitle, dir, index, dl,
                    "✓ Created playable HTML5 app \"" + safeTitle + "\" at " + index.getAbsolutePath() + " (also exported to " + dl + ")");
        } catch (Throwable t) {
            return new BuildResult(false, "html5", appName, null, null, "", "Error: " + t.getMessage());
        }
    }

    /** Installs an APK via ApkProvider ONLY after explicit user approval. */
    public static String installApkWithApproval(Context c, String apkPath) {
        if (apkPath == null || apkPath.trim().isEmpty()) return "Error: APK path required.";
        File f = new File(apkPath.trim());
        if (!f.exists() || !f.isFile()) return "Error: APK not found at " + apkPath;
        BuddyGuard.Decision d = BuddyGuard.requestApproval(
                "Install APK: " + f.getName(),
                "Size: " + (f.length() / 1024) + " KB · Path: " + f.getAbsolutePath() + "\nAndroid will also ask you to confirm.",
                null,
                "apk"
        );
        if (!d.isApproved()) {
            BuddyDb.get(c).logAction("install_apk", "Denied " + f.getName(), false);
            return "Denied by user: " + d.note;
        }
        try {
            // Stage under Updater's APK directory so ApkProvider serves it reliably
            File targetDir = Updater.apkFile(c).getParentFile();
            if (targetDir != null && !targetDir.exists()) targetDir.mkdirs();
            File staged = new File(targetDir, f.getName());
            if (!staged.getAbsolutePath().equals(f.getAbsolutePath())) {
                try (java.io.FileInputStream fis = new java.io.FileInputStream(f);
                     FileOutputStream fos = new FileOutputStream(staged)) {
                    byte[] buf = new byte[16384];
                    int r;
                    while ((r = fis.read(buf)) > 0) fos.write(buf, 0, r);
                }
            }
            Uri uri = Uri.parse("content://" + c.getPackageName() + ".apk/" + staged.getName());
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            BuddyDb.get(c).logAction("install_apk", "Launched installer for " + staged.getName(), true);
            return "✓ Launched Android package installer for " + staged.getName();
        } catch (Throwable t) {
            return "Error launching installer: " + t.getMessage();
        }
    }

    private static String buildLayoutXml(String title, String desc, String[] buttons) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
                .append("<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n")
                .append("    android:layout_width=\"match_parent\"\n")
                .append("    android:layout_height=\"match_parent\"\n")
                .append("    android:background=\"#07070B\"\n")
                .append("    android:gravity=\"center\"\n")
                .append("    android:orientation=\"vertical\"\n")
                .append("    android:padding=\"24dp\">\n")
                .append("    <TextView android:id=\"@+id/text_title\"\n")
                .append("        android:layout_width=\"wrap_content\" android:layout_height=\"wrap_content\"\n")
                .append("        android:text=\"").append(escapeXml(title)).append("\"\n")
                .append("        android:textColor=\"#F3EFE8\" android:textSize=\"26sp\" android:textStyle=\"bold\" />\n")
                .append("    <TextView android:id=\"@+id/text_status\"\n")
                .append("        android:layout_width=\"wrap_content\" android:layout_height=\"wrap_content\"\n")
                .append("        android:layout_marginTop=\"8dp\" android:layout_marginBottom=\"24dp\"\n")
                .append("        android:text=\"").append(escapeXml(desc == null || desc.isEmpty() ? "Generated by HEROESGPT v14" : desc)).append("\"\n")
                .append("        android:textColor=\"#A6A29B\" android:textSize=\"14sp\" />\n");
        for (int i = 0; i < buttons.length; i++) {
            sb.append("    <Button android:id=\"@+id/btn_").append(i + 1).append("\"\n")
                    .append("        android:layout_width=\"match_parent\" android:layout_height=\"48dp\"\n")
                    .append("        android:layout_marginTop=\"10dp\"\n")
                    .append("        android:backgroundTint=\"").append(i == 0 ? "#D77757" : "#1A1C23").append("\"\n")
                    .append("        android:text=\"").append(escapeXml(buttons[i])).append("\"\n")
                    .append("        android:textColor=\"#FFFFFF\" />\n");
        }
        sb.append("</LinearLayout>\n");
        return sb.toString();
    }

    private static String buildMainActivityJava(String pkg, String title, String desc, String[] buttons) {
        String safeTitle = title.replace("\"", "'");
        String safeDesc = (desc == null || desc.isEmpty() ? "Built on-phone with HEROESGPT · Heroes All" : desc).replace("\"", "'");
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(pkg).append(";\n\n")
                .append("import android.app.Activity;\n")
                .append("import android.graphics.Color;\n")
                .append("import android.graphics.drawable.GradientDrawable;\n")
                .append("import android.os.Bundle;\n")
                .append("import android.view.Gravity;\n")
                .append("import android.widget.Button;\n")
                .append("import android.widget.LinearLayout;\n")
                .append("import android.widget.TextView;\n\n")
                .append("public class MainActivity extends Activity {\n")
                .append("    private int counter = 0;\n")
                .append("    @Override protected void onCreate(Bundle savedInstanceState) {\n")
                .append("        super.onCreate(savedInstanceState);\n")
                .append("        LinearLayout root = new LinearLayout(this);\n")
                .append("        root.setOrientation(LinearLayout.VERTICAL);\n")
                .append("        root.setGravity(Gravity.CENTER);\n")
                .append("        root.setBackgroundColor(0xFF07070B);\n")
                .append("        root.setPadding(64, 64, 64, 64);\n\n")
                .append("        TextView title = new TextView(this);\n")
                .append("        title.setText(\"").append(safeTitle).append("\");\n")
                .append("        title.setTextColor(0xFFF3EFE8);\n")
                .append("        title.setTextSize(26f);\n")
                .append("        root.addView(title);\n\n")
                .append("        TextView status = new TextView(this);\n")
                .append("        status.setText(\"").append(safeDesc).append("\");\n")
                .append("        status.setTextColor(0xFFA6A29B);\n")
                .append("        status.setPadding(0, 20, 0, 48);\n")
                .append("        root.addView(status);\n\n");
        for (int i = 0; i < buttons.length; i++) {
            String lbl = buttons[i].replace("\"", "'");
            sb.append("        Button b").append(i).append(" = new Button(this);\n")
                    .append("        b").append(i).append(".setText(\"").append(lbl).append("\");\n")
                    .append("        b").append(i).append(".setTextColor(Color.WHITE);\n")
                    .append("        GradientDrawable g").append(i).append(" = new GradientDrawable();\n")
                    .append("        g").append(i).append(".setColor(").append(i == 0 ? "0xFFD77757" : "0xFF1A1C23").append(");\n")
                    .append("        g").append(i).append(".setCornerRadius(36f);\n")
                    .append("        b").append(i).append(".setBackground(g").append(i).append(");\n")
                    .append("        b").append(i).append(".setOnClickListener(v -> status.setText(\"").append(lbl).append(" · tap #\" + (++counter)));\n")
                    .append("        LinearLayout.LayoutParams lp").append(i).append(" = new LinearLayout.LayoutParams(-1, -2);\n")
                    .append("        lp").append(i).append(".topMargin = 24;\n")
                    .append("        root.addView(b").append(i).append(", lp").append(i).append(");\n\n");
        }
        sb.append("        setContentView(root);\n")
                .append("    }\n}\n");
        return sb.toString();
    }

    private static String buildStarterArcadeGameHtml(String title) {
        String safe = escapeXml(title);
        return "<!DOCTYPE html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1,user-scalable=no'>" +
                "<title>" + safe + "</title><style>body{margin:0;background:#07070B;color:#F3EFE8;font-family:system-ui;display:flex;flex-direction:column;align-items:center;justify-content:center;height:100vh;overflow:hidden}" +
                "canvas{border-radius:20px;border:1px solid #262934;background:#111218;touch-action:none}h2{margin:8px 0;color:#D77757;font-size:18px}#s{font-family:monospace;color:#5CC08A;margin-bottom:8px}</style></head>" +
                "<body><h2>" + safe + "</h2><div id='s'>Score: 0 · Drag to move</div><canvas id='c' width='340' height='480'></canvas>" +
                "<script>const c=document.getElementById('c'),x=c.getContext('2d'),sd=document.getElementById('s');" +
                "let px=170,score=0,orbs=[],stars=[];for(let i=0;i<24;i++)stars.push({x:Math.random()*340,y:Math.random()*480,s:1+Math.random()*2});" +
                "function mv(e){const r=c.getBoundingClientRect();const cx=(e.touches?e.touches[0].clientX:e.clientX)-r.left;px=Math.max(24,Math.min(316,cx));}" +
                "c.addEventListener('pointermove',mv);c.addEventListener('touchmove',e=>{e.preventDefault();mv(e);},{passive:false});" +
                "setInterval(()=>orbs.push({x:20+Math.random()*300,y:-15,v:2.6+Math.random()*2.4,bad:Math.random()<0.25}),650);" +
                "function loop(){x.fillStyle='#111218';x.fillRect(0,0,340,480);x.fillStyle='#2b3042';stars.forEach(s=>{s.y+=0.6;if(s.y>480)s.y=0;x.fillRect(s.x,s.y,s.s,s.s);});" +
                "x.fillStyle='#D77757';x.beginPath();x.roundRect(px-28,430,56,16,8);x.fill();" +
                "orbs=orbs.filter(o=>{o.y+=o.v;x.fillStyle=o.bad?'#F07267':'#4F8BFF';x.beginPath();x.arc(o.x,o.y,11,0,6.29);x.fill();" +
                "if(o.y>418&&o.y<452&&Math.abs(o.x-px)<36){score=o.bad?Math.max(0,score-3):score+1;sd.textContent='Score: '+score+' · '+(o.bad?'Ouch!':'Nice!');return false;}return o.y<495;});" +
                "requestAnimationFrame(loop);}loop();</script></body></html>";
    }

    private static void writeText(File f, String text) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void putZip(ZipOutputStream zos, String name, String content) throws Exception {
        zos.putNextEntry(new ZipEntry(name));
        zos.write((content == null ? "" : content).getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static String saveBinaryToDownloads(Context c, String filename, byte[] bytes) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, filename);
                cv.put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream");
                cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/HeroesGPT");
                Uri uri = c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    try (OutputStream os = c.getContentResolver().openOutputStream(uri)) {
                        if (os != null) os.write(bytes);
                    }
                    return "Downloads/HeroesGPT/" + filename;
                }
            }
            File dir = new File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "HeroesGPT");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, filename);
            try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(bytes); }
            return out.getAbsolutePath();
        } catch (Throwable t) {
            return "(local app storage only: " + t.getMessage() + ")";
        }
    }

    private static String escapeXml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
