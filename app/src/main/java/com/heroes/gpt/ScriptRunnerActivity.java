package com.heroes.gpt;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebSettings;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.nio.charset.StandardCharsets;

/**
 * ▶ مشغّل السكربتات (v6.9)
 * يشغّل مخرجات فريق الأبطال بعد اكتمال برمجتها:
 *  - HTML/JS/CSS داخل WebView مع التقاط رسائل console
 *  - سكربتات Shell داخل بيئة Linux حقيقية (PRoot + Alpine: bash/git/node/npm)
 *  - بقية اللغات عبر UniversalRunner (محلي ثم سحابي)
 */
public class ScriptRunnerActivity extends Activity {

    private TextView console;
    private WebView web;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SandboxRunUi.Session runSession;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String code = getIntent().getStringExtra("code");
        String codeFile = getIntent().getStringExtra("code_file");
        if ((code == null || code.isEmpty()) && codeFile != null) {
            try {
                byte[] b = java.nio.file.Files.readAllBytes(new File(codeFile).toPath());
                code = new String(b, StandardCharsets.UTF_8);
                new File(codeFile).delete();
            } catch (Exception ignored) { }
        }
        String title = getIntent().getStringExtra("title");
        String ext = getIntent().getStringExtra("ext");
        if (code == null) code = "";
        if (title == null || title.isEmpty()) title = "script";
        if (ext == null) ext = "";
        if (ext.trim().isEmpty()) ext = guessExt(title, code);
        final String fExt = normaliseExt(ext);
        final String fTitle = title;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF07070B);

        TextView head = new TextView(this);
        head.setText("▶ " + title);
        head.setTextColor(0xFFFF2E4C);
        head.setTextSize(16);
        head.setPadding(40, 36, 40, 20);
        root.addView(head);

        TextView hint = new TextView(this);
        hint.setText(runnableLabel(fExt));
        hint.setTextColor(0xFF8E8BA3);
        hint.setTextSize(12);
        hint.setPadding(40, 0, 40, 16);
        root.addView(hint);

        boolean isWeb = fExt.equals("html") || fExt.equals("htm") || fExt.equals("js");
        if (isWeb) {
            web = new WebView(this);
            WebSettings st = web.getSettings();
            st.setJavaScriptEnabled(true);
            st.setAllowFileAccess(false);
            st.setAllowContentAccess(false);
            st.setDomStorageEnabled(true);
            web.setWebChromeClient(new WebChromeClient() {
                @Override
                public boolean onConsoleMessage(ConsoleMessage m) {
                    appendLine("🟣 " + m.message()
                            + (m.lineNumber() > 0 ? "  (سطر " + m.lineNumber() + ")" : ""));
                    return true;
                }
            });
            root.addView(web, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f));
        }

        TextView consoleTitle = new TextView(this);
        consoleTitle.setText("🖥 المخرجات");
        consoleTitle.setTextColor(0xFF9D4EDD);
        consoleTitle.setTextSize(13);
        consoleTitle.setPadding(40, 20, 40, 8);
        root.addView(consoleTitle);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF12121C);
        console = new TextView(this);
        console.setTypeface(android.graphics.Typeface.MONOSPACE);
        console.setTextColor(0xFFEDEBF4);
        console.setTextSize(13);
        console.setPadding(28, 24, 28, 24);
        console.setTextIsSelectable(true);
        sv.addView(console);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, isWeb ? 0.35f : 1.0f);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        clp.setMargins(pad, 0, pad, pad);
        root.addView(sv, clp);

        setContentView(root);

        if (isWeb) {
            appendLine("▶ جارٍ التشغيل…");
            if (fExt.equals("js")) {
                String page = "<!DOCTYPE html><html><head><meta charset='utf-8'>"
                        + "<meta name='viewport' content='width=device-width, initial-scale=1'>"
                        + "<style>body{background:#12121C;color:#EDEBF4;font-family:monospace;padding:12px;}"
                        + "</style></head><body><div id='out'></div><script>"
                        + "var __out=document.getElementById('out');"
                        + "function __w(t){var d=document.createElement('div');d.textContent=t;__out.appendChild(d);}"
                        + "(function(){var cl=console.log;console.log=function(){__w([].slice.call(arguments).join(' '));cl.apply(console,arguments);};"
                        + "console.info=console.log;console.warn=console.log;console.error=console.log;})();"
                        + "</script><script>\n" + code + "\n</script></body></html>";
                web.loadDataWithBaseURL(null, page, "text/html", "utf-8", null);
            } else {
                appendLine("▶ تم عرض الصفحة — رسائل console تظهر أسفل.");
                web.loadDataWithBaseURL(null, code, "text/html", "utf-8", null);
            }
        } else {
            runWithUniversalRunner(fTitle, fExt, code);
        }
    }

    /** Works out the language when the caller did not pass one (e.g. the chat "Run" button). */
    static String guessExt(String title, String code) {
        if (title != null) {
            int dot = title.lastIndexOf('.');
            if (dot > 0 && dot < title.length() - 1) {
                String e = title.substring(dot + 1).trim().toLowerCase(java.util.Locale.US);
                if (e.matches("[a-z0-9+#]{1,10}")) return e;
            }
        }
        String c = code == null ? "" : code.trim();
        String low = (c.length() > 800 ? c.substring(0, 800) : c).toLowerCase(java.util.Locale.US);
        if (low.startsWith("#!")) {
            String first = low.split("\n", 2)[0];
            if (first.contains("python")) return "py";
            if (first.contains("node")) return "js";
            return "sh";
        }
        if (low.contains("<!doctype html") || low.contains("<html") || low.contains("<body")) return "html";
        if (low.startsWith("<svg")) return "html";
        if (low.matches("(?s).*(^|\\n)\\s*(npm|npx|git|apt-get|apt|cd|mkdir|echo|export|curl|wget|chmod|sudo|yarn|pnpm)\\s.*")
                && !low.contains("function ") && !low.contains("=>")) {
            return "sh";
        }
        if (low.contains("def ") || (low.contains("import ") && low.contains("print("))) return "py";
        if (low.contains("console.log") || low.contains("function ") || low.contains("=>")
                || low.contains("document.")) return "js";
        return "txt";
    }

    private static String normaliseExt(String ext) {
        String e = ext == null ? "" : ext.trim().toLowerCase(java.util.Locale.US);
        if (e.startsWith(".")) e = e.substring(1);
        switch (e) {
            case "javascript": return "js";
            case "shell": case "command": case "zsh": return "sh";
            case "python": case "python3": return "py";
            default: return e;
        }
    }

    private String runnableLabel(String ext) {
        if (ext.equals("html") || ext.equals("htm")) return "🌐 صفحة ويب — تشغيل حي داخل التطبيق";
        if (ext.equals("js")) return "📜 جافاسكربت — تشغيل حي مع التقاط console";
        if (UniversalRunner.isShellExt(ext)) {
            return "🐧 سكربت Shell — يعمل داخل Linux حقيقي (bash · git · node · npm)";
        }
        if (ext.isEmpty() || ext.equals("txt")) return "📄 نص — فحص ومعاينة";
        return "⚡ " + UniversalRunner.languageLabel(ext) + " — تشغيل عبر HEROES Universal Runner";
    }

    /** Every non-web language goes through the same engine as the emulator sheet. */
    private void runWithUniversalRunner(String title, String ext, String code) {
        final boolean shell = UniversalRunner.isShellExt(ext);
        String name = title != null && title.contains(".") ? title : "script." + (ext.isEmpty() ? "txt" : ext);
        console.setText("▶ جارٍ التشغيل: " + name + " (" + UniversalRunner.languageLabel(ext) + ")…"
                + (shell ? "\n🐧 " + LinuxSandbox.statusLine(this) : ""));
        runSession = SandboxRunUi.run(this, console, name, ext, code, "", null, r -> {
            StringBuilder sb = new StringBuilder();
            sb.append(r.ok ? "✅ اكتمل التنفيذ بنجاح" : "⚠ انتهى التنفيذ برمز " + r.exitCode);
            sb.append(" · ").append(r.engine).append(" · ").append(r.elapsedMs).append("ms\n");
            sb.append("────────────────────────\n");
            sb.append(r.combinedOutput());
            console.setText(sb.toString());
        });
    }

    private void appendLine(final String s) {
        ui.post(() -> {
            if (console != null) console.append(s + "\n");
        });
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.loadUrl("about:blank");
            web.destroy();
            web = null;
        }
        if (runSession != null) runSession.cancel();
        super.onDestroy();
    }
}
