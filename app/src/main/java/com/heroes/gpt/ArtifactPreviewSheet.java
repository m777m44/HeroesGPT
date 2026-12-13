package com.heroes.gpt;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.StringReader;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HEROESGPT v14 — Live File / App Preview & Interactive Code Inspector Sheet.
 * <p>
 * Supports:
 * - Full merged WebView live preview (HTML + CSS + JS + SVG) with phone-frame / fullscreen toggle
 *   and live JavaScript console panel.
 * - Visual Android XML Layout renderer inside a simulated phone screen.
 * - Formatted Markdown & pretty-printed JSON preview.
 * - Syntax-highlighted code viewer with line numbers + inline edit/save.
 * - Top-right X button to close, Delete/Dismiss file action, Copy, Share, Run, and Build APK.
 * <p>
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class ArtifactPreviewSheet {

    public interface Callbacks {
        void onDeleteArtifact(CodeArtifacts.Artifact artifact);
        void onSaveArtifact(CodeArtifacts.Artifact artifact, String newContent);
        void onOpenPackager();
    }

    private ArtifactPreviewSheet() {}

    private static final Pattern KW_PATTERN = Pattern.compile(
            "\\b(public|private|protected|static|final|class|interface|enum|extends|implements|return|if|else|for|while|switch|case|break|continue|new|try|catch|finally|throw|throws|import|package|void|boolean|int|long|float|double|String|var|let|const|function|async|await|export|default|from|def|elif|pass|with|as|lambda|true|false|null|None|True|False|fun|val|object|override|data|struct|impl|fn|pub|use)\\b");
    private static final Pattern STR_PATTERN = Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'");
    private static final Pattern CMT_PATTERN = Pattern.compile("//[^\\n]*|#[^\\n]*|/\\*[\\s\\S]*?\\*/|<!--[\\s\\S]*?-->");

    public static void show(Activity activity,
                            CodeArtifacts.Artifact artifact,
                            List<CodeArtifacts.Artifact> projectFiles,
                            boolean openInPreviewTab,
                            Callbacks callbacks) {
        if (activity == null || activity.isFinishing() || artifact == null) return;

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        int bg = BuddyTheme.surfaceSolid(activity);
        int bgDeep = BuddyTheme.bg(activity);
        int s2 = BuddyTheme.surface2(activity);
        int border = BuddyTheme.border(activity);
        int text = BuddyTheme.text(activity);
        int dim = BuddyTheme.textDim(activity);
        int acc = BuddyTheme.accent(activity);
        int acc2 = BuddyTheme.accent2(activity);
        int danger = BuddyTheme.danger(activity);
        int ok = BuddyTheme.ok(activity);
        boolean light = BuddyTheme.isLight(activity);
        int stroke = dp(activity, 1);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ThemeWrapper.panelPx(activity, dp(activity, 20), false));
        root.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10));

        // === Header Row (Icon + File Name + Meta + X Close) ===
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(activity, 4), dp(activity, 2), dp(activity, 2), dp(activity, 8));

        TextView badge = new TextView(activity);
        badge.setText(artifact.icon + " " + artifact.language);
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(10f);
        badge.setTypeface(BuddyTheme.mono(activity), Typeface.BOLD);
        badge.setPadding(dp(activity, 7), dp(activity, 4), dp(activity, 7), dp(activity, 4));
        badge.setBackground(BuddyTheme.round(artifact.badgeColor, 0, dp(activity, 8), 0));
        header.addView(badge);

        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(dp(activity, 8));
        tlp.setMarginEnd(dp(activity, 6));
        TextView nameTv = new TextView(activity);
        nameTv.setText(artifact.fileName);
        nameTv.setTextColor(text);
        nameTv.setTextSize(13.5f);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        nameTv.setTypeface(BuddyTheme.mono(activity), Typeface.BOLD);
        TextView metaTv = new TextView(activity);
        metaTv.setText(artifact.metaSummary() + " · HEROESGPT");
        metaTv.setTextColor(dim);
        metaTv.setTextSize(10f);
        metaTv.setSingleLine(true);
        titleCol.addView(nameTv);
        titleCol.addView(metaTv);
        header.addView(titleCol, tlp);

        // X Close button at top-right of the box
        TextView closeX = new TextView(activity);
        closeX.setText("✕");
        closeX.setTextColor(text);
        closeX.setTextSize(14f);
        closeX.setTypeface(Typeface.DEFAULT_BOLD);
        closeX.setGravity(Gravity.CENTER);
        closeX.setContentDescription("Close file");
        closeX.setBackground(BuddyTheme.round(s2, border, dp(activity, 99), stroke));
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(dp(activity, 32), dp(activity, 32));
        closeX.setOnClickListener(v -> dialog.dismiss());
        header.addView(closeX, xlp);
        root.addView(header);

        // === Mode Tabs Row (Preview / Code / Edit) ===
        final boolean hasPreview = artifact.previewable;
        final String[] activeTab = {(openInPreviewTab && hasPreview) ? "preview" : "code"};
        final boolean[] phoneFrame = {false};
        final String[] currentText = {artifact.content == null ? "" : artifact.content};
        final WebView[] webRef = {null};
        final EditText[] editorRef = {null};

        HorizontalScrollView tabScroll = new HorizontalScrollView(activity);
        tabScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        tabScroll.addView(tabRow);
        LinearLayout.LayoutParams tslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tslp.bottomMargin = dp(activity, 8);
        root.addView(tabScroll, tslp);

        // === Content Container ===
        FrameLayout bodyHost = new FrameLayout(activity);
        bodyHost.setBackground(BuddyTheme.round(bgDeep, border, dp(activity, 14), stroke));
        int screenH = activity.getResources().getDisplayMetrics().heightPixels;
        int bodyH = Math.max(dp(activity, 230), (int) (screenH * 0.56f));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, bodyH);
        root.addView(bodyHost, blp);

        // === Console Output Strip (only visible on web preview logs) ===
        TextView consoleStrip = new TextView(activity);
        consoleStrip.setBackground(BuddyTheme.round(s2, border, dp(activity, 10), stroke));
        consoleStrip.setTextColor(dim);
        consoleStrip.setTextSize(10f);
        consoleStrip.setTypeface(BuddyTheme.mono(activity));
        consoleStrip.setMaxLines(3);
        consoleStrip.setPadding(dp(activity, 8), dp(activity, 5), dp(activity, 8), dp(activity, 5));
        consoleStrip.setVisibility(View.GONE);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(activity, 6);
        root.addView(consoleStrip, clp);

        final Runnable[] renderRef = {null};
        final Runnable[] rebuildRef = {null};
        Runnable rebuildTabs = () -> {
            tabRow.removeAllViews();
            if (hasPreview) {
                tabRow.addView(makeTabChip(activity, "👁 معاينة", "preview".equals(activeTab[0]), acc, acc2, s2, border, dim, () -> {
                    commitEditorText(editorRef, currentText);
                    activeTab[0] = "preview";
                    renderRef[0].run();
                }));
            }
            tabRow.addView(makeTabChip(activity, "⌨ الكود", "code".equals(activeTab[0]), acc, acc2, s2, border, dim, () -> {
                commitEditorText(editorRef, currentText);
                activeTab[0] = "code";
                renderRef[0].run();
            }));
            tabRow.addView(makeTabChip(activity, "✎ تعديل", "edit".equals(activeTab[0]), acc, acc2, s2, border, dim, () -> {
                commitEditorText(editorRef, currentText);
                activeTab[0] = "edit";
                renderRef[0].run();
            }));
            if (hasPreview && "preview".equals(activeTab[0])
                    && ("html".equals(artifact.ext) || "htm".equals(artifact.ext)
                    || "css".equals(artifact.ext) || "js".equals(artifact.ext))) {
                tabRow.addView(makeTabChip(activity, phoneFrame[0] ? "⛶ كامل" : "📱 إطار هاتف",
                        phoneFrame[0], acc, acc2, s2, border, dim, () -> {
                            phoneFrame[0] = !phoneFrame[0];
                            renderRef[0].run();
                        }));
            }
            tabRow.addView(makeTabChip(activity, "✏ Mahdi", false, acc, acc2, s2, BuddyTheme.withAlpha(acc, 110), acc, () -> {
                commitEditorText(editorRef, currentText);
                artifact.content = currentText[0];
                dialog.dismiss();
                MahdiEditorSheet.show(activity, projectFiles, artifact, new MahdiEditorSheet.Callbacks() {
                    @Override public void onSaveArtifact(CodeArtifacts.Artifact a, String nc) {
                        a.content = nc;
                        if (callbacks != null) callbacks.onSaveArtifact(a, nc);
                    }
                    @Override public void onAddNewArtifact(CodeArtifacts.Artifact a) {}
                    @Override public void onOpenEmulator(List<CodeArtifacts.Artifact> all, CodeArtifacts.Artifact foc) {
                        HeroesEmulatorSheet.show(activity, all, foc, null);
                    }
                    @Override public void onOpenPackager(List<CodeArtifacts.Artifact> all) {
                        if (callbacks != null) callbacks.onOpenPackager();
                        else ProjectBuildSheet.show(activity, all, "HEROES App", null);
                    }
                    @Override public void onAskAgent(String prompt) {
                        Utils.copy(activity, prompt);
                        Toast.makeText(activity, "📋 تم نسخ الطلب — ألصقه في الدردشة", Toast.LENGTH_SHORT).show();
                    }
                    @Override public void onRequestImportFile() {}
                });
            }));
            tabRow.addView(makeTabChip(activity, "📱 محاكي", false, acc, acc2, s2, border, text, () -> {
                commitEditorText(editorRef, currentText);
                artifact.content = currentText[0];
                dialog.dismiss();
                HeroesEmulatorSheet.show(activity, projectFiles, artifact, null);
            }));
            if ("js".equals(artifact.ext) || "cjs".equals(artifact.ext)
                    || "html".equals(artifact.ext) || "htm".equals(artifact.ext)) {
                tabRow.addView(makeTabChip(activity, AppLocale.t(activity, "✓ Check syntax", "✓ فحص الصياغة"),
                        false, acc, acc2, s2, border, text, () -> {
                    commitEditorText(editorRef, currentText);
                    checkScriptSyntax(activity, currentText[0], artifact.ext, consoleStrip);
                }));
            }
            if (artifact.runnable || !hasPreview) {
                tabRow.addView(makeTabChip(activity, "▶ تشغيل", false, ok, ok, s2, BuddyTheme.withAlpha(ok, 120), ok, () -> {
                    commitEditorText(editorRef, currentText);
                    consoleStrip.setVisibility(View.VISIBLE);
                    consoleStrip.setTextColor(acc);
                    consoleStrip.setText("⏳ جارٍ تشغيل " + artifact.fileName + " عبر UniversalRunner…");
                    final String srcToRun = currentText[0];
                    consoleStrip.setMaxLines(8);
                    SandboxRunUi.run(activity, consoleStrip, artifact.fileName, artifact.ext, srcToRun, "", null, rr -> {
                        consoleStrip.setMaxLines(8);
                        consoleStrip.setTextColor(rr.ok ? ok : danger);
                        consoleStrip.setText((rr.ok ? "✅ " : "❌ ") + rr.engine + " · " + rr.elapsedMs + "ms · exit=" + rr.exitCode
                                + "\n" + SandboxRunUi.lastLines(rr.combinedOutput(), 7));
                        if (!rr.ok) startSelfHeal(activity, artifact, currentText, consoleStrip, editorRef, ok, acc, danger, rebuildRef);
                    });
                }));
            }
        };
        rebuildRef[0] = rebuildTabs;

        renderRef[0] = () -> {
            destroyWeb(webRef);
            editorRef[0] = null;
            bodyHost.removeAllViews();
            consoleStrip.setVisibility(View.GONE);
            consoleStrip.setText("");
            rebuildTabs.run();

            if ("preview".equals(activeTab[0]) && hasPreview) {
                if ("xml".equals(artifact.ext)) {
                    bodyHost.addView(buildAndroidXmlPreview(activity, currentText[0], light, border, text, dim, acc));
                } else if ("json".equals(artifact.ext)) {
                    bodyHost.addView(buildJsonPreview(activity, currentText[0], text, dim, light, ok, danger));
                } else if ("md".equals(artifact.ext) || "markdown".equals(artifact.ext)) {
                    WebView wv = createWebView(activity, bgDeep, consoleStrip, false);
                    webRef[0] = wv;
                    bodyHost.addView(wv, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    wv.loadDataWithBaseURL("https://heroesgpt.local/",
                            markdownToHtml(currentText[0], bgDeep, text, dim, acc, s2, border),
                            "text/html", "UTF-8", null);
                } else {
                    // Merged WebView App / Game / SVG Live Preview
                    CodeArtifacts.Artifact updatedFocus = new CodeArtifacts.Artifact();
                    updatedFocus.id = artifact.id;
                    updatedFocus.fileName = artifact.fileName;
                    updatedFocus.ext = artifact.ext;
                    updatedFocus.content = currentText[0];
                    String merged = addPreviewErrorProbe(CodeArtifacts.mergeWebPreviewHtml(projectFiles, updatedFocus));
                    WebView wv = createWebView(activity, bgDeep, consoleStrip, true);
                    webRef[0] = wv;
                    if (phoneFrame[0]) {
                        FrameLayout wrap = new FrameLayout(activity);
                        wrap.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));
                        FrameLayout bezel = new FrameLayout(activity);
                        bezel.setBackground(BuddyTheme.round(Color.BLACK, BuddyTheme.withAlpha(acc, 160), dp(activity, 22), dp(activity, 2)));
                        bezel.setPadding(dp(activity, 6), dp(activity, 10), dp(activity, 6), dp(activity, 10));
                        bezel.addView(wv, new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                        int wPx = Math.min(dp(activity, 270), activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 64));
                        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(wPx, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
                        wrap.addView(bezel, flp);
                        bodyHost.addView(wrap);
                    } else {
                        bodyHost.addView(wv, new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    }
                    wv.loadDataWithBaseURL("https://heroesgpt.local/", merged, "text/html", "UTF-8", null);
                }
            } else if ("edit".equals(activeTab[0])) {
                ScrollView sv = new ScrollView(activity);
                EditText ed = new EditText(activity);
                ed.setText(currentText[0]);
                ed.setTextColor(text);
                ed.setTextSize(11.5f);
                ed.setTypeface(BuddyTheme.mono(activity));
                ed.setBackgroundColor(Color.TRANSPARENT);
                ed.setGravity(Gravity.TOP | Gravity.START);
                ed.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10));
                ed.setHorizontallyScrolling(false);
                ed.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                ed.setTypeface(BuddyTheme.mono(activity));
                final android.os.Handler highlightHandler = new android.os.Handler(android.os.Looper.getMainLooper());
                final Runnable colorize = () -> {
                    android.text.Editable editable = ed.getText();
                    if (editable == null || editable.length() > 200_000) return;
                    for (ForegroundColorSpan span : editable.getSpans(0, editable.length(), ForegroundColorSpan.class)) editable.removeSpan(span);
                    CharSequence marked = highlight(editable.toString(), text, light);
                    if (marked instanceof Spanned) {
                        Spanned spans = (Spanned) marked;
                        for (ForegroundColorSpan span : spans.getSpans(0, spans.length(), ForegroundColorSpan.class)) {
                            editable.setSpan(new ForegroundColorSpan(span.getForegroundColor()),
                                    spans.getSpanStart(span), spans.getSpanEnd(span), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        }
                    }
                };
                ed.addTextChangedListener(new android.text.TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                        highlightHandler.removeCallbacks(colorize);
                        highlightHandler.postDelayed(colorize, 300);
                    }
                    @Override public void afterTextChanged(android.text.Editable s) {}
                });
                highlightHandler.post(colorize);
                sv.addView(ed, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                editorRef[0] = ed;
                bodyHost.addView(sv);
            } else {
                bodyHost.addView(buildCodeViewer(activity, currentText[0], text, dim, light));
            }
        };
        renderRef[0].run();

        // === Bottom Action Bar (Copy / Save / Build APK / Delete X) ===
        HorizontalScrollView actScroll = new HorizontalScrollView(activity);
        actScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actRow = new LinearLayout(activity);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        actRow.setGravity(Gravity.CENTER_VERTICAL);
        actScroll.addView(actRow);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(activity, 9);

        actRow.addView(makeActionBtn(activity, "📋 نسخ", true, acc, acc2, s2, border, Color.WHITE, () -> {
            commitEditorText(editorRef, currentText);
            Utils.copy(activity, currentText[0]);
            Toast.makeText(activity, "تم نسخ " + artifact.fileName + " ✓", Toast.LENGTH_SHORT).show();
        }));
        if (callbacks != null) {
            actRow.addView(makeActionBtn(activity, "💾 حفظ التعديل", false, s2, s2, s2, border, text, () -> {
                commitEditorText(editorRef, currentText);
                artifact.content = currentText[0];
                artifact.lines = CodeArtifacts.countLines(artifact.content);
                artifact.sizeBytes = artifact.content.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                metaTv.setText(artifact.metaSummary() + " · HEROESGPT");
                callbacks.onSaveArtifact(artifact, currentText[0]);
                Toast.makeText(activity, "تم حفظ " + artifact.fileName + " ✓", Toast.LENGTH_SHORT).show();
            }));
            actRow.addView(makeActionBtn(activity, "🚀 بناء APK / GitHub", false, s2, s2, s2,
                    BuddyTheme.withAlpha(acc, 130), acc, () -> {
                        commitEditorText(editorRef, currentText);
                        artifact.content = currentText[0];
                        callbacks.onSaveArtifact(artifact, currentText[0]);
                        dialog.dismiss();
                        callbacks.onOpenPackager();
                    }));
        }
        actRow.addView(makeActionBtn(activity, "↗ مشاركة", false, s2, s2, s2, border, dim, () -> {
            commitEditorText(editorRef, currentText);
            Intent sh = new Intent(Intent.ACTION_SEND);
            sh.setType("text/plain");
            sh.putExtra(Intent.EXTRA_SUBJECT, artifact.fileName);
            sh.putExtra(Intent.EXTRA_TEXT, currentText[0]);
            try { activity.startActivity(Intent.createChooser(sh, artifact.fileName)); }
            catch (Exception ignored) {}
        }));
        if (callbacks != null) {
            actRow.addView(makeActionBtn(activity, "✕ إلغاء الملف", false, s2, s2, s2,
                    BuddyTheme.withAlpha(danger, 120), danger, () -> {
                        dialog.dismiss();
                        callbacks.onDeleteArtifact(artifact);
                    }));
        }
        root.addView(actScroll, alp);

        dialog.setOnDismissListener(d -> destroyWeb(webRef));
        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, activity, 0.5f, 22);
            w.setGravity(Gravity.CENTER);
            WindowManager.LayoutParams lp = w.getAttributes();
            int sw = activity.getResources().getDisplayMetrics().widthPixels;
            lp.width = sw - dp(activity, 16);
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(lp);
        }
        dialog.show();
    }

    /** Compile classic scripts only; never execute the user's code during this check. */
    @SuppressLint("SetJavaScriptEnabled")
    private static void checkScriptSyntax(Activity activity, String source, String ext, TextView output) {
        WebScriptDiagnostics.Extraction extraction = WebScriptDiagnostics.extract(source, ext);
        output.setVisibility(View.VISIBLE);
        output.setMaxLines(8);
        if (extraction.scripts.isEmpty()) {
            output.setText(AppLocale.t(activity, "No inline classic scripts to check; modules and external files are not checked.",
                    "لا توجد سكربتات مضمنة للفحص؛ لا يشمل الفحص الوحدات أو الملفات الخارجية."));
            return;
        }
        JSONArray items = new JSONArray();
        for (WebScriptDiagnostics.Script script : extraction.scripts) {
            JSONObject item = new JSONObject();
            try { item.put("source", script.source); item.put("line", script.startLine); }
            catch (Exception ignored) { continue; }
            items.put(item);
        }
        WebView validator = new WebView(activity);
        validator.getSettings().setJavaScriptEnabled(true);
        String js = "(function(){var scripts=" + items.toString() + ";var errors=[];"
                + "scripts.forEach(function(s){try{new Function(s.source)}catch(e){errors.push('Script starting at L'+s.line+': '+e.name+': '+e.message)}});"
                + "return JSON.stringify(errors);})()";
        java.util.concurrent.atomic.AtomicBoolean completed = new java.util.concurrent.atomic.AtomicBoolean(false);
        android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable timeout = () -> {
            if (completed.compareAndSet(false, true)) {
                output.setText(AppLocale.t(activity, "Syntax check timed out.", "انتهت مهلة فحص الصياغة."));
                validator.destroy();
            }
        };
        validator.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                if (completed.get()) return;
                try {
                    view.evaluateJavascript(js, value -> {
                        if (!completed.compareAndSet(false, true)) return;
                        handler.removeCallbacks(timeout);
            try {
                JSONArray wrapped = new JSONArray("[" + value + "]");
                JSONArray errors = new JSONArray(wrapped.getString(0));
                if (errors.length() == 0) {
                    output.setText(AppLocale.t(activity, "Classic-script syntax check passed", "اجتاز فحص صياغة السكربتات المضمنة")
                            + " (" + extraction.scripts.size() + "). "
                            + AppLocale.t(activity, "Not a runtime test; skipped modules/external scripts: ", "هذا ليس اختبار تشغيل؛ الوحدات والملفات الخارجية المستثناة: ")
                            + extraction.skipped);
                } else {
                    StringBuilder text = new StringBuilder();
                    for (int i = 0; i < errors.length(); i++) text.append(errors.optString(i)).append('\n');
                    output.setText(text.toString());
                }
            } catch (Exception e) {
                output.setText(AppLocale.t(activity, "Syntax check could not complete: ", "تعذّر إكمال فحص الصياغة: ") + e.getMessage());
                        } finally { validator.destroy(); }
                    });
                } catch (RuntimeException error) {
                    if (completed.compareAndSet(false, true)) {
                        handler.removeCallbacks(timeout);
                        output.setText(AppLocale.t(activity, "Syntax check failed: ", "فشل فحص الصياغة: ") + error.getMessage());
                        validator.destroy();
                    }
                }
            }
        });
        handler.postDelayed(timeout, 10000L);
        validator.loadDataWithBaseURL("https://heroesgpt.local/", "<!doctype html><html></html>", "text/html", "UTF-8", null);
    }

    /** Report async promise failures as well as errors already captured by WebChromeClient. */
    private static String addPreviewErrorProbe(String html) {
        String probe = "<script>window.addEventListener('unhandledrejection',function(e){console.error('Unhandled promise: '+String(e.reason));});</script>";
        Matcher head = Pattern.compile("(?i)<head(?:\\s[^>]*)?>").matcher(html);
        return head.find() ? html.substring(0, head.end()) + probe + html.substring(head.end()) : probe + html;
    }

    private static void commitEditorText(EditText[] editorRef, String[] currentText) {
        if (editorRef[0] != null) {
            currentText[0] = editorRef[0].getText().toString();
        }
    }

    /**
     * v43 — self-healing: when a run fails, the team analyzes, explains (what/why/where),
     * fixes the code, and retests automatically — up to 3 rounds — without stopping.
     */
    private static void startSelfHeal(final Activity activity, final CodeArtifacts.Artifact artifact,
                                      final String[] currentText, final TextView consoleStrip,
                                      final EditText[] editorRef, final int ok, final int acc,
                                      final int danger, final Runnable[] rebuildRef) {
        final String code = currentText[0];
        consoleStrip.setTextColor(acc);
        consoleStrip.setText("🩺 فريق هيروس يحلل الخطأ ويصلحه تلقائيًا…");
        SelfHealing.heal(activity, artifact.fileName, artifact.ext, code, 3,
                new SelfHealing.Loop() {
                    @Override public void onProgress(String stageLine) {
                        consoleStrip.post(() -> consoleStrip.setText(stageLine));
                    }

                    @Override public void onDone(boolean healed, String report, String fixedCode, int attempts) {
                        consoleStrip.post(() -> {
                            if (activity.isFinishing() || activity.isDestroyed()) return;
                            if (healed) {
                                currentText[0] = fixedCode;
                                artifact.content = fixedCode;
                                if (editorRef[0] != null) editorRef[0].setText(fixedCode);
                                consoleStrip.setTextColor(ok);
                                consoleStrip.setText("🩺 " + report);
                                if (rebuildRef != null && rebuildRef[0] != null) rebuildRef[0].run();
                            } else {
                                consoleStrip.setTextColor(danger);
                                consoleStrip.setMaxLines(12);
                                consoleStrip.setText(SelfHealing.formatReport(report, null));
                            }
                        });
                    }
                });
    }

    private static void destroyWeb(WebView[] ref) {
        if (ref[0] != null) {
            try {
                ref[0].stopLoading();
                ref[0].destroy();
            } catch (Throwable ignored) {}
            ref[0] = null;
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private static WebView createWebView(Activity activity, int bgColor, TextView consoleStrip, boolean enableJs) {
        WebView wv = new WebView(activity);
        wv.setBackgroundColor(bgColor);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(enableJs);
        s.setDomStorageEnabled(enableJs);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        wv.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedError(WebView view, android.webkit.WebResourceRequest request,
                                                   android.webkit.WebResourceError error) {
                if (android.os.Build.VERSION.SDK_INT >= 23 && request != null && request.isForMainFrame()) {
                    consoleStrip.setText("Preview failed: " + error.getDescription());
                    consoleStrip.setVisibility(View.VISIBLE);
                }
            }
        });
        if (enableJs) {
            wv.setWebChromeClient(new WebChromeClient() {
                @Override
                public boolean onConsoleMessage(ConsoleMessage cm) {
                    if (cm != null && cm.message() != null) {
                        String prefix = cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR ? "✖ " : "› ";
                        String line = prefix + cm.message() + " (L" + cm.lineNumber() + ")";
                        consoleStrip.post(() -> {
                            String prev = consoleStrip.getText().toString();
                            String next = prev.isEmpty() ? line : prev + "\n" + line;
                            if (next.length() > 400) next = next.substring(next.length() - 400);
                            consoleStrip.setText(next);
                            consoleStrip.setVisibility(View.VISIBLE);
                        });
                    }
                    return true;
                }
            });
        }
        return wv;
    }

    private static View buildCodeViewer(Activity a, String code, int text, int dim, boolean light) {
        String safe = code == null ? "" : code;
        FrameLayout root = new FrameLayout(a);
        ScrollView vScroll = new ScrollView(a);
        HorizontalScrollView hScroll = new HorizontalScrollView(a);
        hScroll.setFillViewport(true);

        final ChromaCodeView chroma = new ChromaCodeView(a);
        chroma.setCode(safe, 2000);
        chroma.setChromaEnabled(true);
        chroma.setActive(true);
        hScroll.addView(chroma, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        vScroll.addView(hScroll, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(vScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Floating sleek Chroma toggle badge in top-right corner
        TextView toggle = new TextView(a);
        toggle.setText("✨ Chroma");
        toggle.setTextSize(9.5f);
        toggle.setTypeface(BuddyTheme.mono(a), Typeface.BOLD);
        toggle.setTextColor(light ? 0xFF6D28D9 : 0xFF67E8F9);
        toggle.setPadding(dp(a, 9), dp(a, 4), dp(a, 9), dp(a, 4));
        toggle.setBackground(BuddyTheme.round(
                BuddyTheme.withAlpha(light ? 0xFFF3E8FF : 0xFF0E1019, 225),
                BuddyTheme.withAlpha(0xFFC084FC, 150), dp(a, 99), Math.max(1, dp(a, 1))));
        BuddyTheme.attachInteractive(toggle, 0.92f);
        toggle.setOnClickListener(v -> {
            boolean next = !chroma.isChromaEnabled();
            chroma.setChromaEnabled(next);
            toggle.setText(next ? "✨ Chroma" : "◻ Classic");
            toggle.setTextColor(next ? (light ? 0xFF6D28D9 : 0xFF67E8F9) : dim);
        });
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        tlp.setMargins(0, dp(a, 8), dp(a, 10), 0);
        root.addView(toggle, tlp);
        return root;
    }

    private static CharSequence highlight(String src, int baseColor, boolean light) {
        SpannableStringBuilder sb = new SpannableStringBuilder(src);
        int kwCol = light ? 0xFF7C3AED : 0xFFC792EA;
        int strCol = light ? 0xFF047857 : 0xFFC3E88D;
        int cmtCol = light ? 0xFF6B7280 : 0xFF6A737D;

        Matcher km = KW_PATTERN.matcher(src);
        while (km.find()) {
            sb.setSpan(new ForegroundColorSpan(kwCol), km.start(), km.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        Matcher sm = STR_PATTERN.matcher(src);
        while (sm.find()) {
            sb.setSpan(new ForegroundColorSpan(strCol), sm.start(), sm.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        Matcher cm = CMT_PATTERN.matcher(src);
        while (cm.find()) {
            sb.setSpan(new ForegroundColorSpan(cmtCol), cm.start(), cm.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    private static View buildJsonPreview(Activity a, String raw, int text, int dim, boolean light, int ok, int danger) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView status = new TextView(a);
        status.setPadding(dp(a, 10), dp(a, 6), dp(a, 10), dp(a, 4));
        status.setTextSize(10.5f);
        status.setTypeface(BuddyTheme.mono(a), Typeface.BOLD);
        String formatted = raw;
        try {
            String t = raw.trim();
            if (t.startsWith("[")) formatted = new JSONArray(t).toString(2);
            else formatted = new JSONObject(t).toString(2);
            status.setText("✓ Valid JSON (" + CodeArtifacts.countLines(formatted) + " lines)");
            status.setTextColor(ok);
        } catch (Exception e) {
            status.setText("⚠ Invalid JSON: " + e.getMessage());
            status.setTextColor(danger);
        }
        box.addView(status);
        box.addView(buildCodeViewer(a, formatted, text, dim, light));
        return box;
    }

    /** Visual simulated phone renderer for Android XML layout files. */
    private static View buildAndroidXmlPreview(Activity a, String xml, boolean light,
                                               int border, int text, int dim, int acc) {
        ScrollView outer = new ScrollView(a);
        outer.setPadding(dp(a, 12), dp(a, 10), dp(a, 12), dp(a, 10));

        LinearLayout phone = new LinearLayout(a);
        phone.setOrientation(LinearLayout.VERTICAL);
        phone.setBackground(BuddyTheme.round(light ? 0xFFFFFFFF : 0xFF12131A,
                BuddyTheme.withAlpha(acc, 140), dp(a, 20), dp(a, 2)));
        phone.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 14));

        TextView bar = new TextView(a);
        bar.setText("📱 Android XML Visual Preview · HEROESGPT");
        bar.setTextColor(dim);
        bar.setTextSize(9.5f);
        bar.setTypeface(BuddyTheme.mono(a));
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(0, 0, 0, dp(a, 8));
        phone.addView(bar);

        int rendered = 0;
        try {
            XmlPullParserFactory f = XmlPullParserFactory.newInstance();
            XmlPullParser p = f.newPullParser();
            p.setInput(new StringReader(xml));
            int ev = p.getEventType();
            while (ev != XmlPullParser.END_DOCUMENT && rendered < 40) {
                if (ev == XmlPullParser.START_TAG) {
                    String tag = p.getName();
                    String shortTag = tag.contains(".") ? tag.substring(tag.lastIndexOf('.') + 1) : tag;
                    String txt = attr(p, "text");
                    String hint = attr(p, "hint");
                    String id = attr(p, "id");
                    if (id != null && id.contains("/")) id = id.substring(id.indexOf('/') + 1);
                    String label = txt != null ? txt : (hint != null ? hint : (id != null ? "@" + id : shortTag));

                    View child = null;
                    if (shortTag.contains("Button")) {
                        Button b = new Button(a);
                        b.setText(label);
                        b.setAllCaps(false);
                        b.setTextColor(Color.WHITE);
                        b.setBackground(BuddyTheme.round(acc, 0, dp(a, 10), 0));
                        b.setPadding(dp(a, 12), dp(a, 6), dp(a, 12), dp(a, 6));
                        child = b;
                    } else if (shortTag.contains("EditText") || shortTag.contains("TextInput")) {
                        EditText et = new EditText(a);
                        et.setHint(label);
                        et.setEnabled(false);
                        et.setTextColor(text);
                        et.setHintTextColor(dim);
                        et.setBackground(BuddyTheme.round(BuddyTheme.surface2(a), border, dp(a, 10), dp(a, 1)));
                        et.setPadding(dp(a, 10), dp(a, 8), dp(a, 10), dp(a, 8));
                        child = et;
                    } else if (shortTag.equals("TextView")) {
                        TextView tv = new TextView(a);
                        tv.setText(label);
                        tv.setTextColor(text);
                        String sz = attr(p, "textSize");
                        if (sz != null) {
                            try { tv.setTextSize(Float.parseFloat(sz.replaceAll("[^0-9.]", ""))); }
                            catch (Exception ignored) {}
                        }
                        child = tv;
                    } else if (shortTag.contains("Switch")) {
                        Switch sw = new Switch(a);
                        sw.setText(label);
                        sw.setTextColor(text);
                        child = sw;
                    } else if (shortTag.contains("CheckBox")) {
                        CheckBox cb = new CheckBox(a);
                        cb.setText(label);
                        cb.setTextColor(text);
                        child = cb;
                    } else if (shortTag.contains("ProgressBar")) {
                        child = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
                        ((ProgressBar) child).setProgress(60);
                    } else if (shortTag.contains("ImageView") || shortTag.contains("WebView")) {
                        TextView ph = new TextView(a);
                        ph.setText("🖼 " + shortTag + (id != null ? " (" + id + ")" : ""));
                        ph.setTextColor(dim);
                        ph.setGravity(Gravity.CENTER);
                        ph.setMinHeight(dp(a, 64));
                        ph.setBackground(BuddyTheme.round(BuddyTheme.surface2(a), border, dp(a, 12), dp(a, 1)));
                        child = ph;
                    }
                    if (child != null) {
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        lp.topMargin = dp(a, 7);
                        phone.addView(child, lp);
                        rendered++;
                    }
                }
                ev = p.next();
            }
        } catch (Exception e) {
            TextView err = new TextView(a);
            err.setText("معاينة XML غير متاحة لهذا الملف (مثال: Manifest أو Resources). استخدم تبويب الكود.\n" + e.getMessage());
            err.setTextColor(dim);
            err.setTextSize(11.5f);
            phone.addView(err);
        }
        if (rendered == 0) {
            TextView note = new TextView(a);
            note.setText("ملف XML إعدادي/موارد (لا يحتوي عناصر شاشة UI). انتقل لتبويب «⌨ الكود» للاطلاع أو التعديل.");
            note.setTextColor(dim);
            note.setTextSize(11.5f);
            note.setGravity(Gravity.CENTER);
            note.setPadding(dp(a, 10), dp(a, 24), dp(a, 10), dp(a, 24));
            phone.addView(note);
        }
        outer.addView(phone);
        return outer;
    }

    private static String attr(XmlPullParser p, String localName) {
        for (int i = 0; i < p.getAttributeCount(); i++) {
            String n = p.getAttributeName(i);
            if (localName.equals(n) || n.endsWith(":" + localName)) return p.getAttributeValue(i);
        }
        return null;
    }

    private static String markdownToHtml(String md, int bg, int text, int dim, int acc, int s2, int border) {
        String esc = md.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        StringBuilder body = new StringBuilder();
        boolean inList = false;
        for (String line : esc.split("\\n")) {
            String t = line.trim();
            if (t.startsWith("### ")) {
                if (inList) { body.append("</ul>"); inList = false; }
                body.append("<h3>").append(inlineMd(t.substring(4))).append("</h3>");
            } else if (t.startsWith("## ")) {
                if (inList) { body.append("</ul>"); inList = false; }
                body.append("<h2>").append(inlineMd(t.substring(3))).append("</h2>");
            } else if (t.startsWith("# ")) {
                if (inList) { body.append("</ul>"); inList = false; }
                body.append("<h1>").append(inlineMd(t.substring(2))).append("</h1>");
            } else if (t.startsWith("- ") || t.startsWith("* ")) {
                if (!inList) { body.append("<ul>"); inList = true; }
                body.append("<li>").append(inlineMd(t.substring(2))).append("</li>");
            } else if (t.equals("---") || t.equals("***")) {
                if (inList) { body.append("</ul>"); inList = false; }
                body.append("<hr/>");
            } else if (t.isEmpty()) {
                if (inList) { body.append("</ul>"); inList = false; }
                body.append("<div style='height:8px'></div>");
            } else {
                if (inList) { body.append("</ul>"); inList = false; }
                body.append("<p>").append(inlineMd(t)).append("</p>");
            }
        }
        if (inList) body.append("</ul>");
        return "<!DOCTYPE html><html dir='auto'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{margin:0;padding:14px;font-family:sans-serif;line-height:1.65;font-size:14px;"
                + "background:" + BuddyTheme.toHex(bg) + ";color:" + BuddyTheme.toHex(text) + ";}"
                + "h1,h2,h3{color:" + BuddyTheme.toHex(acc) + ";margin:12px 0 6px;}h1{font-size:19px;}h2{font-size:16px;}h3{font-size:14.5px;}"
                + "p{margin:4px 0;}ul{padding-inline-start:20px;margin:4px 0;}li{margin:3px 0;}"
                + "code{background:" + BuddyTheme.toHex(s2) + ";padding:1px 5px;border-radius:5px;font-family:monospace;font-size:12.5px;}"
                + "hr{border:none;border-top:1px solid " + BuddyTheme.toHex(border) + ";margin:12px 0;}"
                + "footer{margin-top:16px;font-size:10px;color:" + BuddyTheme.toHex(dim) + ";text-align:center;}</style>"
                + "</head><body>" + body + "<footer>© 2026 HEROESGPT</footer></body></html>";
    }

    private static String inlineMd(String s) {
        s = s.replaceAll("\\*\\*([^*]+)\\*\\*", "<strong>$1</strong>");
        s = s.replaceAll("`([^`]+)`", "<code>$1</code>");
        return s;
    }

    private static TextView makeTabChip(Activity a, String label, boolean selected,
                                        int acc, int acc2, int s2, int border, int dim, Runnable onClick) {
        TextView tv = new TextView(a);
        tv.setText(label);
        tv.setTextSize(11f);
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(selected ? Color.WHITE : dim);
        tv.setTypeface(BuddyTheme.sans(a), selected ? Typeface.BOLD : Typeface.NORMAL);
        tv.setPadding(dp(a, 11), dp(a, 5), dp(a, 11), dp(a, 5));
        tv.setBackground(selected
                ? BuddyTheme.gradientRound(acc, acc2, 0, dp(a, 99), 0)
                : BuddyTheme.round(s2, border, dp(a, 99), dp(a, 1)));
        tv.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(a, 29));
        lp.setMarginEnd(dp(a, 6));
        tv.setLayoutParams(lp);
        return tv;
    }

    private static TextView makeActionBtn(Activity a, String label, boolean primary,
                                          int c1, int c2, int s2, int border, int textCol, Runnable onClick) {
        TextView tv = new TextView(a);
        tv.setText(label);
        tv.setTextSize(11.5f);
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(textCol);
        tv.setTypeface(BuddyTheme.sans(a), primary ? Typeface.BOLD : Typeface.NORMAL);
        tv.setPadding(dp(a, 12), dp(a, 7), dp(a, 12), dp(a, 7));
        tv.setBackground(primary
                ? BuddyTheme.gradientRound(c1, c2, BuddyTheme.withAlpha(0xFFFFFFFF, 55), dp(a, 99), Math.max(1, dp(a, 1)))
                : BuddyTheme.round(s2, border, dp(a, 99), dp(a, 1)));
        tv.setElevation(dp(a, primary ? 3 : 1));
        BuddyTheme.attachInteractive(tv, 0.94f);
        tv.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(a, 34));
        lp.setMarginEnd(dp(a, 6));
        tv.setLayoutParams(lp);
        return tv;
    }

    private static int dp(Activity a, float v) {
        return BuddyTheme.dp(a, v);
    }
}
