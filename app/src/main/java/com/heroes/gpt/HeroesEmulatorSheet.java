package com.heroes.gpt;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.ConsoleMessage;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.StringReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Full Interactive App & Multi-Language Emulator for HEROESGPT v15.0 (HEROES AGENTS).
 *
 * Features:
 *  - Virtual Android device bezel with live status bar (clock, HEROES OS, Wi-Fi, battery),
 *    camera notch, and virtual navigation bar (Back, Reload, Console, Virtual Gamepad!)
 *  - Viewport switcher: Small Phone (320dp) · Modern Phone (390dp) · Tablet · Fullscreen
 *  - 3 unified tabs:
 *      1) 📱 Live App Emulator (HTML5/CSS3/JS/Canvas/WebGL/Audio WebView OR Native Android XML visual renderer)
 *      2) 🖥 Multi-Language Runner (45+ languages via UniversalRunner: Python, Java, C, C++, Rust, Go, PHP, Ruby, Bash, SQL…)
 *      3) 🪵 Live Console & JS REPL (real-time errors/warnings/logs + interactive eval)
 *  - Optional on-screen Virtual Gamepad overlay (dispatches real Arrow keys + Space for games like Subway/Racing!)
 *  - Auto-Fix banner that glows whenever a runtime/compiler error occurs -> 1-tap repair with HEROES AGENTS!
 *
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class HeroesEmulatorSheet {

    public interface Callbacks {
        void onAutoFixErrors(String errorReport);
        void onOpenEditor(List<CodeArtifacts.Artifact> allFiles, CodeArtifacts.Artifact focus);
        void onOpenPackager(List<CodeArtifacts.Artifact> allFiles);
        void onRequestImportFile();
    }

    private HeroesEmulatorSheet() {}

    @SuppressLint("SetJavaScriptEnabled")
    public static void show(Activity activity,
                            List<CodeArtifacts.Artifact> projectFiles,
                            CodeArtifacts.Artifact focus,
                            Callbacks callbacks) {
        if (activity == null || activity.isFinishing()) return;
        Dialog dlg = new Dialog(activity);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Handler ui = new Handler(Looper.getMainLooper());

        final List<CodeArtifacts.Artifact> files = projectFiles == null ? new ArrayList<>() : new ArrayList<>(projectFiles);
        CodeArtifacts.Artifact chosen = focus;
        // Project preview starts at a real HTML entry, not whichever source file was last.
        ProjectWebPreview initialProject = ProjectWebPreview.create(files, focus);
        if (initialProject.entry() != null && (focus == null || !("html".equalsIgnoreCase(focus.ext)
                || "htm".equalsIgnoreCase(focus.ext)))) {
            for (CodeArtifacts.Artifact a : files) {
                if (a != null && initialProject.entry().equals(a.fileName)) { chosen = a; break; }
            }
        }
        if (chosen == null && !files.isEmpty()) chosen = files.get(0);
        final CodeArtifacts.Artifact[] activeFile = {chosen};
        final List<String> runtimeErrors = new ArrayList<>();
        final StringBuilder consoleBuf = new StringBuilder();
        final WebView[] webRef = {null};
        final int[] tabMode = {0}; // 0=Live, 1=Runner, 2=Console
        final String[] viewportMode = {"full"}; // full, 320, 390, tablet
        final boolean[] padVisible = {false};

        boolean startsAsWeb = chosen != null && ("html".equals(chosen.ext) || "htm".equals(chosen.ext)
                || "svg".equals(chosen.ext) || "css".equals(chosen.ext) || "md".equals(chosen.ext)
                || ("xml".equals(chosen.ext) && chosen.content != null && chosen.content.contains("schemas.android.com")));
        if (chosen != null && !startsAsWeb) tabMode[0] = 1; // Open CLI runner for Python/Java/C/C++/Go/Rust!

        int bg = BuddyTheme.surfaceSolid(activity);
        int bgDeep = BuddyTheme.bg(activity);
        int s2 = BuddyTheme.surface2(activity);
        int border = BuddyTheme.border(activity);
        int txt = BuddyTheme.text(activity);
        int dim = BuddyTheme.textDim(activity);
        int acc = BuddyTheme.accent(activity);
        int acc2 = BuddyTheme.accent2(activity);
        int ok = BuddyTheme.ok(activity);
        int danger = BuddyTheme.danger(activity);
        int st = dp(activity, 1);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(ThemeWrapper.panelPx(activity, dp(activity, 20), false));
        root.setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), dp(activity, 8));

        // Header
        LinearLayout hdr = new LinearLayout(activity);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        hdr.setPadding(dp(activity, 4), dp(activity, 2), dp(activity, 4), dp(activity, 4));

        TextView title = new TextView(activity);
        title.setText("📱 HEROES Emulator");
        title.setTextColor(txt);
        title.setTextSize(13.5f);
        title.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
        hdr.addView(title);

        TextView errBadge = new TextView(activity);
        errBadge.setText("لم تُرصد أخطاء");
        errBadge.setTextColor(ok);
        errBadge.setTextSize(9.5f);
        errBadge.setTypeface(BuddyTheme.mono(activity), Typeface.BOLD);
        errBadge.setPadding(dp(activity, 7), dp(activity, 2), dp(activity, 7), dp(activity, 2));
        errBadge.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(ok, 28), BuddyTheme.withAlpha(ok, 110), dp(activity, 99), st));
        LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ebLp.leftMargin = dp(activity, 8);
        errBadge.setLayoutParams(ebLp);
        hdr.addView(errBadge);

        View flex = new View(activity);
        hdr.addView(flex, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView btnImport = pill(activity, "📂 فتح", s2, border, dim, st);
        btnImport.setOnClickListener(v -> {
            if (callbacks != null) { dlg.dismiss(); callbacks.onRequestImportFile(); }
        });
        TextView btnClose = pill(activity, "✕", BuddyTheme.withAlpha(danger, 28), BuddyTheme.withAlpha(danger, 100), danger, st);
        btnClose.setOnClickListener(v -> dlg.dismiss());
        hdr.addView(btnImport);
        hdr.addView(gap(activity, 4));
        hdr.addView(btnClose);
        root.addView(hdr);
        TextView previewNotice = new TextView(activity);
        previewNotice.setText(AppLocale.t(activity,
                "Web preview · Native Android code needs a built APK and Android installation.",
                "معاينة ويب · تطبيق Android الأصلي يحتاج بناء APK وتثبيته على Android."));
        previewNotice.setTextColor(dim);
        previewNotice.setTextSize(10f);
        previewNotice.setPadding(dp(activity, 4), 0, dp(activity, 4), dp(activity, 4));
        root.addView(previewNotice);

        // Mode & Viewport strip
        HorizontalScrollView barScroll = new HorizontalScrollView(activity);
        barScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout barRow = new LinearLayout(activity);
        barRow.setOrientation(LinearLayout.HORIZONTAL);
        barRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        barRow.setPadding(dp(activity, 2), dp(activity, 2), dp(activity, 2), dp(activity, 5));

        TextView tLive = pill(activity, "📱 المحاكي", s2, border, txt, st);
        TextView tRun = pill(activity, "🖥 تشغيل (45+ لغة)", s2, border, txt, st);
        TextView tCon = pill(activity, "🪵 Console", s2, border, txt, st);
        TextView vFull = pill(activity, "⛶ كامل", s2, border, dim, st);
        TextView v320 = pill(activity, "320dp", s2, border, dim, st);
        TextView v390 = pill(activity, "390dp", s2, border, dim, st);
        TextView vPad = pill(activity, "🎮 أزرار", s2, border, dim, st);
        for (TextView tv : new TextView[]{tLive, tRun, tCon, vFull, v320, v390, vPad}) {
            barRow.addView(tv);
            barRow.addView(gap(activity, 4));
        }
        barScroll.addView(barRow);
        root.addView(barScroll);

        // Auto-Fix glowing banner (hidden until an error appears)
        TextView fixBanner = new TextView(activity);
        fixBanner.setText("🛠 تم رصد أخطاء — اضغط للإصلاح التلقائي عبر HEROES AGENTS");
        fixBanner.setTextColor(Color.WHITE);
        fixBanner.setTextSize(11f);
        fixBanner.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
        fixBanner.setGravity(Gravity.CENTER);
        fixBanner.setPadding(dp(activity, 10), dp(activity, 7), dp(activity, 10), dp(activity, 7));
        fixBanner.setBackground(BuddyTheme.round(danger, 0, dp(activity, 10), 0));
        fixBanner.setVisibility(View.GONE);
        LinearLayout.LayoutParams fbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fbLp.bottomMargin = dp(activity, 4);
        fixBanner.setLayoutParams(fbLp);
        fixBanner.setOnClickListener(v -> {
            if (callbacks != null && !runtimeErrors.isEmpty()) {
                StringBuilder eb = new StringBuilder();
                for (String e : runtimeErrors) eb.append("- ").append(e).append('\n');
                dlg.dismiss();
                callbacks.onAutoFixErrors(eb.toString());
            }
        });
        root.addView(fixBanner);

        // Main stage host
        FrameLayout stage = new FrameLayout(activity);
        stage.setBackground(BuddyTheme.round(bgDeep, border, dp(activity, 14), st));
        root.addView(stage, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- Pane 0: Virtual Android Device Frame ----
        LinearLayout emuOuter = new LinearLayout(activity);
        emuOuter.setOrientation(LinearLayout.VERTICAL);
        emuOuter.setGravity(Gravity.CENTER);
        emuOuter.setPadding(dp(activity, 4), dp(activity, 4), dp(activity, 4), dp(activity, 4));

        LinearLayout bezel = new LinearLayout(activity);
        bezel.setOrientation(LinearLayout.VERTICAL);
        bezel.setBackground(BuddyTheme.round(0xFF0A0B10, BuddyTheme.withAlpha(acc, 150), dp(activity, 20), dp(activity, 2)));
        bezel.setPadding(dp(activity, 4), dp(activity, 4), dp(activity, 4), dp(activity, 4));

        // Virtual Android status bar
        LinearLayout statusBar = new LinearLayout(activity);
        statusBar.setOrientation(LinearLayout.HORIZONTAL);
        statusBar.setGravity(Gravity.CENTER_VERTICAL);
        statusBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        statusBar.setPadding(dp(activity, 10), dp(activity, 2), dp(activity, 10), dp(activity, 2));
        TextView clk = new TextView(activity);
        clk.setText(new SimpleDateFormat("HH:mm", Locale.US).format(new Date()));
        clk.setTextColor(0xFFD0D4E0);
        clk.setTextSize(9.5f);
        clk.setTypeface(BuddyTheme.mono(activity), Typeface.BOLD);
        statusBar.addView(clk);

        View notchWrap = new View(activity);
        statusBar.addView(notchWrap, new LinearLayout.LayoutParams(0, 1, 1f));
        View notch = new View(activity);
        notch.setBackground(BuddyTheme.round(0xFF1F2433, 0xFF333B55, dp(activity, 99), st));
        statusBar.addView(notch, new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 8)));
        View notchWrap2 = new View(activity);
        statusBar.addView(notchWrap2, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView bat = new TextView(activity);
        bat.setText("5G 🔋100%");
        bat.setTextColor(0xFFD0D4E0);
        bat.setTextSize(8.5f);
        bat.setTypeface(BuddyTheme.mono(activity));
        statusBar.addView(bat);
        bezel.addView(statusBar);

        FrameLayout screenHost = new FrameLayout(activity);
        screenHost.setBackgroundColor(0xFF0E1018);
        bezel.addView(screenHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Optional Virtual Gamepad overlay (dispatches ArrowLeft/Right/Up/Down + Space into WebView!)
        LinearLayout gamepad = new LinearLayout(activity);
        gamepad.setOrientation(LinearLayout.HORIZONTAL);
        gamepad.setGravity(Gravity.CENTER);
        gamepad.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        gamepad.setPadding(dp(activity, 6), dp(activity, 4), dp(activity, 6), dp(activity, 4));
        gamepad.setBackgroundColor(0xDD0B0E17);
        gamepad.setVisibility(View.GONE);
        String[][] keys = {{"◀", "ArrowLeft"}, {"▲", "ArrowUp"}, {"▼", "ArrowDown"}, {"▶", "ArrowRight"}, {"⚡ ACTION", " "}};
        for (final String[] kv : keys) {
            TextView kb = pill(activity, kv[0], s2, BuddyTheme.withAlpha(acc, 130), Color.WHITE, st);
            kb.setPadding(dp(activity, 11), dp(activity, 6), dp(activity, 11), dp(activity, 6));
            kb.setOnClickListener(v -> sendKeyToWebView(webRef[0], kv[1]));
            gamepad.addView(kb);
            gamepad.addView(gap(activity, 5));
        }
        bezel.addView(gamepad);

        // Virtual Android Nav Bar
        LinearLayout navBar = new LinearLayout(activity);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setGravity(Gravity.CENTER);
        navBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        navBar.setPadding(0, dp(activity, 3), 0, dp(activity, 2));
        TextView nBack = navBtn(activity, "◁");
        TextView nReload = navBtn(activity, "⟳");
        TextView nHome = navBtn(activity, "○");
        TextView nPad = navBtn(activity, "🎮");
        navBar.addView(nBack);
        navBar.addView(nReload);
        navBar.addView(nHome);
        navBar.addView(nPad);
        bezel.addView(navBar);

        emuOuter.addView(bezel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        stage.addView(emuOuter);

        // ---- Pane 1: Multi-Language Runner (45+ languages) ----
        LinearLayout runnerPane = new LinearLayout(activity);
        runnerPane.setOrientation(LinearLayout.VERTICAL);
        runnerPane.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10));
        runnerPane.setVisibility(View.GONE);

        TextView rInfo = new TextView(activity);
        rInfo.setTextColor(acc);
        rInfo.setTextSize(11.5f);
        rInfo.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
        rInfo.setText(chosen != null
                ? ("الملف: " + chosen.fileName + " · " + UniversalRunner.languageLabel(chosen.ext))
                : UniversalRunner.summaryBadge());
        runnerPane.addView(rInfo);

        // File selector chips when multiple files exist
        if (files.size() > 1) {
            HorizontalScrollView fsv = new HorizontalScrollView(activity);
            fsv.setHorizontalScrollBarEnabled(false);
            LinearLayout frow = new LinearLayout(activity);
            frow.setOrientation(LinearLayout.HORIZONTAL);
            frow.setPadding(0, dp(activity, 5), 0, dp(activity, 5));
            for (final CodeArtifacts.Artifact fa : files) {
                TextView fc = pill(activity, fa.icon + " " + CodeArtifacts.shortName(fa.fileName), s2, border, txt, st);
                fc.setOnClickListener(v -> {
                    activeFile[0] = fa;
                    rInfo.setText("الملف: " + fa.fileName + " · " + UniversalRunner.languageLabel(fa.ext));
                });
                frow.addView(fc);
                frow.addView(gap(activity, 4));
            }
            fsv.addView(frow);
            runnerPane.addView(fsv);
        }

        EditText stdinEd = new EditText(activity);
        stdinEd.setHint("مدخلات البرنامج stdin (اختياري)…");
        stdinEd.setTextColor(txt);
        stdinEd.setHintTextColor(dim);
        stdinEd.setTextSize(11.5f);
        stdinEd.setTypeface(BuddyTheme.mono(activity));
        stdinEd.setBackground(BuddyTheme.round(s2, border, dp(activity, 10), st));
        stdinEd.setPadding(dp(activity, 10), dp(activity, 7), dp(activity, 10), dp(activity, 7));
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        siLp.topMargin = dp(activity, 6);
        stdinEd.setLayoutParams(siLp);
        runnerPane.addView(stdinEd);

        TextView runNowBtn = new TextView(activity);
        runNowBtn.setText("▶ تشغيل الآن (Linux محلي + سحابة مجانية)");
        runNowBtn.setTextColor(Color.WHITE);
        runNowBtn.setTextSize(12f);
        runNowBtn.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
        runNowBtn.setGravity(Gravity.CENTER);
        runNowBtn.setPadding(dp(activity, 10), dp(activity, 9), dp(activity, 10), dp(activity, 9));
        runNowBtn.setBackground(BuddyTheme.gradientRound(ok, acc2, 0, dp(activity, 99), 0));
        LinearLayout runRow = new LinearLayout(activity);
        runRow.setOrientation(LinearLayout.HORIZONTAL);
        runRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rnLp.topMargin = dp(activity, 6);
        rnLp.bottomMargin = dp(activity, 6);
        runRow.setLayoutParams(rnLp);
        runRow.addView(runNowBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        runRow.addView(gap(activity, 6));
        TextView copyTermBtn = pill(activity, "📋", s2, border, txt, st);
        copyTermBtn.setContentDescription(AppLocale.t(activity, "Copy output", "نسخ المخرجات"));
        runRow.addView(copyTermBtn);
        runnerPane.addView(runRow);

        ScrollView outScroll = new ScrollView(activity);
        outScroll.setBackground(BuddyTheme.round(0xFF05070C, border, dp(activity, 10), st));
        TextView termOut = new TextView(activity);
        termOut.setTextColor(0xFFE2E8F0);
        termOut.setTextSize(11f);
        termOut.setTypeface(BuddyTheme.mono(activity));
        termOut.setTextIsSelectable(false);
        termOut.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10));
        termOut.setText("⚡ " + UniversalRunner.summaryBadge() + "\nاضغط «▶ تشغيل الآن» لتنفيذ الملف مباشرة.");
        copyTermBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("output", termOut.getText()));
            Toast.makeText(activity, AppLocale.t(activity, "Output copied", "تم نسخ المخرجات"), Toast.LENGTH_SHORT).show();
        });
        PinchZoomText.attach(termOut);
        outScroll.addView(termOut);
        runnerPane.addView(outScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        stage.addView(runnerPane);

        // ---- Pane 2: Console & JS REPL ----
        LinearLayout conPane = new LinearLayout(activity);
        conPane.setOrientation(LinearLayout.VERTICAL);
        conPane.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10));
        conPane.setVisibility(View.GONE);

        ScrollView conScroll = new ScrollView(activity);
        conScroll.setBackground(BuddyTheme.round(0xFF05070C, border, dp(activity, 10), st));
        TextView conTv = new TextView(activity);
        conTv.setTextColor(0xFFCBD5E1);
        conTv.setTextSize(10.5f);
        conTv.setTypeface(BuddyTheme.mono(activity));
        conTv.setTextIsSelectable(false);
        conTv.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10));
        conTv.setText("🪵 سجل المحاكي ووحدة تحكم JavaScript جاهز…");
        PinchZoomText.attach(conTv);
        conScroll.addView(conTv);
        conPane.addView(conScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout replRow = new LinearLayout(activity);
        replRow.setOrientation(LinearLayout.HORIZONTAL);
        replRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams rrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rrLp.topMargin = dp(activity, 6);
        replRow.setLayoutParams(rrLp);
        EditText replEd = new EditText(activity);
        replEd.setHint("> eval JS (e.g. document.title)");
        replEd.setTextColor(txt);
        replEd.setHintTextColor(dim);
        replEd.setTextSize(11f);
        replEd.setTypeface(BuddyTheme.mono(activity));
        replEd.setSingleLine(true);
        replEd.setBackground(BuddyTheme.round(s2, border, dp(activity, 8), st));
        replEd.setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), dp(activity, 6));
        TextView replRun = pill(activity, "▶", acc, 0, Color.WHITE, 0);
        replRun.setOnClickListener(v -> {
            String js = replEd.getText().toString().trim();
            if (js.isEmpty() || webRef[0] == null) return;
            replEd.setText("");
            webRef[0].evaluateJavascript(js, val -> {
                consoleBuf.append("> ").append(js).append("\n← ").append(val).append('\n');
                conTv.setText(consoleBuf.toString());
            });
        });
        TextView copyConBtn = pill(activity, "📋", s2, border, txt, st);
        copyConBtn.setContentDescription(AppLocale.t(activity, "Copy console", "نسخ السجل"));
        copyConBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("console", conTv.getText()));
            Toast.makeText(activity, AppLocale.t(activity, "Console copied", "تم نسخ السجل"), Toast.LENGTH_SHORT).show();
        });
        replRow.addView(replEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        replRow.addView(gap(activity, 5));
        replRow.addView(replRun);
        replRow.addView(gap(activity, 5));
        replRow.addView(copyConBtn);
        conPane.addView(replRow);
        stage.addView(conPane);

        // Error tracker updater
        final Runnable refreshErrUi = () -> {
            int n = runtimeErrors.size();
            if (n == 0) {
                errBadge.setText("لم تُرصد أخطاء");
                errBadge.setTextColor(ok);
                errBadge.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(ok, 28), BuddyTheme.withAlpha(ok, 110), dp(activity, 99), st));
                fixBanner.setVisibility(View.GONE);
            } else {
                errBadge.setText("✖ " + n + " خطأ");
                errBadge.setTextColor(danger);
                errBadge.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(danger, 34), danger, dp(activity, 99), st));
                fixBanner.setText("🛠 تم رصد " + n + " خطأ — اضغط للإصلاح التلقائي عبر HEROES AGENTS");
                fixBanner.setVisibility(View.VISIBLE);
            }
            conTv.setText(consoleBuf.length() == 0 ? "🪵 لا توجد رسائل سجل بعد." : consoleBuf.toString());
        };

        // Load content into virtual phone screen
        final Runnable loadLiveScreen = () -> {
            screenHost.removeAllViews();
            if (webRef[0] != null) {
                webRef[0].stopLoading();
                webRef[0].destroy();
                webRef[0] = null;
            }
            runtimeErrors.clear();
            consoleBuf.setLength(0);
            refreshErrUi.run();

            CodeArtifacts.Artifact f = activeFile[0];
            if (f != null && "xml".equals(f.ext) && f.content != null && f.content.contains("schemas.android.com")) {
                screenHost.addView(buildAndroidXmlPreview(activity, f.content, acc, border, txt, dim));
                return;
            }
            final ProjectWebPreview project = ProjectWebPreview.create(files, f);
            String html;
            if (f != null && "md".equals(f.ext)) {
                String body = escHtml(f.content == null ? "" : f.content).replace("\n", "<br>");
                html = "<!DOCTYPE html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
                        + "<style>body{background:#0d1018;color:#f1f5f9;font-family:sans-serif;padding:16px;line-height:1.7;}</style>"
                        + "</head><body>" + body + "</body></html>";
            } else if (project.entry() != null) {
                html = null; // served from the project below; relative modules and styles stay intact
            } else if (!files.isEmpty()) {
                String message = "ambiguous-entry".equals(project.error())
                        ? AppLocale.t(activity, "Multiple entry files: select an HTML file; remove duplicate paths first.",
                            "توجد ملفات تشغيل متعددة؛ اختر ملف HTML وأزل المسارات المكررة أولًا.")
                        : AppLocale.t(activity, "No HTML entry found. Native Android projects require an APK build and installation.",
                            "لم يُعثر على ملف HTML للتشغيل. مشاريع Android الأصلية تحتاج بناء APK وتثبيته.");
                html = "<!DOCTYPE html><html><meta name='viewport' content='width=device-width'><body><p>"
                        + escHtml(message) + "</p></body></html>";
            } else {
                html = "<!DOCTYPE html><html dir='rtl'><head><meta charset='utf-8'></head>"
                        + "<body style='background:#0b0e18;color:#cbd5e1;font-family:sans-serif;display:grid;place-items:center;height:90vh;text-align:center'>"
                        + "<div><h2>📱 HEROES Emulator</h2><p>اطلب من HEROES AGENTS بناء أي تطبيق أو لعبة، أو افتح ملفًا من الهاتف.</p></div></body></html>";
            }

            WebView wv = new WebView(activity);
            webRef[0] = wv;
            WebSettings ws = wv.getSettings();
            ws.setJavaScriptEnabled(true);
            ws.setDomStorageEnabled(true);
            ws.setDatabaseEnabled(true);
            ws.setMediaPlaybackRequiresUserGesture(false);
            ws.setUseWideViewPort(true);
            ws.setLoadWithOverviewMode(true);
            wv.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            wv.setWebChromeClient(new WebChromeClient() {
                @Override public boolean onConsoleMessage(ConsoleMessage cm) {
                    if (cm != null && cm.message() != null) {
                        String lv = cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR ? "ERR"
                                : cm.messageLevel() == ConsoleMessage.MessageLevel.WARNING ? "WRN" : "LOG";
                        String line = "[" + lv + " L" + cm.lineNumber() + "] " + cm.message();
                        consoleBuf.append(line).append('\n');
                        if (cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR && !cm.message().contains("favicon")) {
                            if (!runtimeErrors.contains(line)) runtimeErrors.add(line);
                        }
                        ui.post(refreshErrUi);
                    }
                    return true;
                }
                @Override public boolean onJsAlert(WebView v, String u, String m, JsResult r) {
                    Toast.makeText(activity, m, Toast.LENGTH_SHORT).show();
                    r.confirm();
                    return true;
                }
            });
            wv.setWebViewClient(new ProjectWebClient(project));
            if (html == null) {
                wv.loadUrl(ProjectWebClient.url(project.entry()));
            } else {
                wv.loadDataWithBaseURL("https://" + ProjectWebClient.HOST + "/", html, "text/html", "UTF-8", null);
            }
            screenHost.addView(wv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        };

        final Runnable applyViewport = () -> {
            int maxW = activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 28);
            int targetW = ViewGroup.LayoutParams.MATCH_PARENT;
            if ("320".equals(viewportMode[0])) targetW = Math.min(maxW, dp(activity, 310));
            else if ("390".equals(viewportMode[0])) targetW = Math.min(maxW, dp(activity, 370));
            ViewGroup.LayoutParams lp = bezel.getLayoutParams();
            lp.width = targetW;
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            bezel.setLayoutParams(lp);
        };

        final Runnable switchTabs = () -> {
            emuOuter.setVisibility(tabMode[0] == 0 ? View.VISIBLE : View.GONE);
            runnerPane.setVisibility(tabMode[0] == 1 ? View.VISIBLE : View.GONE);
            conPane.setVisibility(tabMode[0] == 2 ? View.VISIBLE : View.GONE);
            styleTab(activity, tLive, tabMode[0] == 0, acc, acc2, s2, border, txt, st);
            styleTab(activity, tRun, tabMode[0] == 1, acc, acc2, s2, border, txt, st);
            styleTab(activity, tCon, tabMode[0] == 2, acc, acc2, s2, border, txt, st);
        };

        tLive.setOnClickListener(v -> { tabMode[0] = 0; loadLiveScreen.run(); switchTabs.run(); });
        tRun.setOnClickListener(v -> { tabMode[0] = 1; switchTabs.run(); });
        tCon.setOnClickListener(v -> { tabMode[0] = 2; switchTabs.run(); });
        vFull.setOnClickListener(v -> { viewportMode[0] = "full"; applyViewport.run(); });
        v320.setOnClickListener(v -> { viewportMode[0] = "320"; applyViewport.run(); });
        v390.setOnClickListener(v -> { viewportMode[0] = "390"; applyViewport.run(); });
        View.OnClickListener togglePad = v -> {
            padVisible[0] = !padVisible[0];
            gamepad.setVisibility(padVisible[0] ? View.VISIBLE : View.GONE);
            vPad.setTextColor(padVisible[0] ? acc : dim);
        };
        vPad.setOnClickListener(togglePad);
        nPad.setOnClickListener(togglePad);
        nBack.setOnClickListener(v -> { if (webRef[0] != null && webRef[0].canGoBack()) webRef[0].goBack(); });
        nReload.setOnClickListener(v -> loadLiveScreen.run());
        nHome.setOnClickListener(v -> loadLiveScreen.run());

        final String runLabel = "▶ تشغيل الآن (Linux محلي + سحابة مجانية)";
        runNowBtn.setText(runLabel);
        final SandboxRunUi.Session[] runSession = {null};
        runNowBtn.setOnClickListener(v -> {
            if (runSession[0] != null && runSession[0].isRunning()) {
                runSession[0].cancel();
                runNowBtn.setText("⏳ جارٍ الإيقاف…");
                return;
            }
            CodeArtifacts.Artifact f = activeFile[0];
            if (f == null) { Toast.makeText(activity, "لا يوجد ملف محدد", Toast.LENGTH_SHORT).show(); return; }
            final boolean shell = UniversalRunner.isShellExt(UniversalRunner.normalizeExt(f.fileName, f.ext));
            termOut.setTextColor(shell ? 0xFFE2E8F0 : acc);
            termOut.setText("⏳ جارٍ التنفيذ: " + f.fileName + " (" + UniversalRunner.languageLabel(f.ext) + ")…"
                    + (shell ? "\n🐧 " + LinuxSandbox.statusLine(activity) : ""));
            if (shell) runNowBtn.setText("⏹ إيقاف التشغيل");
            else runNowBtn.setEnabled(false);
            String sin = stdinEd.getText().toString();
            runSession[0] = SandboxRunUi.run(activity, termOut, f.fileName, f.ext, f.content, sin, files, r -> {
                runNowBtn.setEnabled(true);
                runNowBtn.setText(runLabel);
                boolean infra = !r.ok && WandboxCompat.isToolchainOrInfraError(r.exitCode, r.engine, r.stderr);
                termOut.setTextColor(r.ok ? 0xFF6EE7B7 : infra ? 0xFFFCD34D : 0xFFFCA5A5);
                termOut.setText((r.ok ? "✅ SUCCESS" : infra ? "⚠️ TOOLCHAIN UNAVAILABLE" : "❌ ERROR") + " · " + r.engine
                        + (r.compiler.isEmpty() ? "" : " [" + r.compiler + "]")
                        + " · " + r.elapsedMs + "ms · exit=" + r.exitCode
                        + "\n────────────────────────\n" + r.combinedOutput()
                        + (r.installHint.isEmpty() ? "" : "\n\n🐧 Linux:\n" + r.installHint));
                if (!r.ok) {
                    String why = r.stderr != null && !r.stderr.isEmpty() ? r.stderr : tailOf(r.stdout, 1200);
                    if (!why.isEmpty() && !infra) {
                        runtimeErrors.clear();
                        runtimeErrors.add("file=" + f.fileName + " · engine=" + r.engine + " · exit=" + r.exitCode
                                + "\n" + why + (r.installHint.isEmpty() ? "" : "\n" + r.installHint));
                        refreshErrUi.run();
                    }
                }
            });
        });
        // Bottom dock
        LinearLayout dock = new LinearLayout(activity);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(activity, 6);
        dock.setLayoutParams(dLp);

        TextView bEdit = pill(activity, "✏ محرر Mahdi", s2, border, txt, st);
        bEdit.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
        bEdit.setOnClickListener(v -> {
            if (callbacks != null) { dlg.dismiss(); callbacks.onOpenEditor(files, activeFile[0]); }
        });
        TextView bRel = pill(activity, "🔄 إعادة تشغيل", s2, border, txt, st);
        bRel.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
        bRel.setOnClickListener(v -> loadLiveScreen.run());
        TextView bApk = pill(activity, "🚀 بناء APK", acc, 0, Color.WHITE, 0);
        bApk.setBackground(BuddyTheme.gradientRound(acc, acc2, 0, dp(activity, 99), 0));
        bApk.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
        bApk.setOnClickListener(v -> {
            if (callbacks != null) callbacks.onOpenPackager(files);
        });
        dock.addView(bEdit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dock.addView(gap(activity, 5));
        dock.addView(bRel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dock.addView(gap(activity, 5));
        dock.addView(bApk, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f));
        root.addView(dock);

        loadLiveScreen.run();
        switchTabs.run();

        dlg.setOnDismissListener(d -> {
            if (runSession[0] != null) runSession[0].cancel();
            if (webRef[0] != null) {
                try { webRef[0].stopLoading(); webRef[0].destroy(); } catch (Throwable ignored) {}
                webRef[0] = null;
            }
        });

        dlg.setContentView(root);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, activity, 0.5f, 22);
            int h = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.95f);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, h);
            w.setGravity(Gravity.CENTER);
        }
        dlg.show();
    }

    private static String tailOf(String s, int max) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() <= max ? t : "…" + t.substring(t.length() - max);
    }

    private static void sendKeyToWebView(WebView wv, String key) {
        if (wv == null) return;
        String kEsc = " ".equals(key) ? " " : key;
        String code = " ".equals(key) ? "Space" : key;
        String js = "(function(){var d={key:'" + kEsc + "',code:'" + code + "',bubbles:true};"
                + "document.dispatchEvent(new KeyboardEvent('keydown',d));"
                + "window.dispatchEvent(new KeyboardEvent('keydown',d));"
                + "setTimeout(function(){document.dispatchEvent(new KeyboardEvent('keyup',d));"
                + "window.dispatchEvent(new KeyboardEvent('keyup',d));},110);})();";
        wv.evaluateJavascript(js, null);
    }

    /** Lightweight visual native Android XML layout renderer inside the emulator screen. */
    private static View buildAndroidXmlPreview(Context c, String xml, int acc, int border, int txt, int dim) {
        ScrollView sv = new ScrollView(c);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(c, 14), dp(c, 14), dp(c, 14), dp(c, 14));
        try {
            XmlPullParserFactory f = XmlPullParserFactory.newInstance();
            f.setNamespaceAware(true);
            XmlPullParser p = f.newPullParser();
            p.setInput(new StringReader(xml));
            int ev = p.getEventType();
            int count = 0;
            while (ev != XmlPullParser.END_DOCUMENT && count < 40) {
                if (ev == XmlPullParser.START_TAG) {
                    String tag = p.getName();
                    String textAttr = p.getAttributeValue("http://schemas.android.com/apk/res/android", "text");
                    String hintAttr = p.getAttributeValue("http://schemas.android.com/apk/res/android", "hint");
                    if ("Button".equals(tag) || tag.endsWith("Button")) {
                        TextView b = new TextView(c);
                        b.setText(textAttr != null ? textAttr : tag);
                        b.setTextColor(Color.WHITE);
                        b.setGravity(Gravity.CENTER);
                        b.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
                        b.setBackground(BuddyTheme.round(acc, 0, dp(c, 12), 0));
                        col.addView(b, marginLp(c, 8));
                        count++;
                    } else if ("EditText".equals(tag) || tag.endsWith("EditText")) {
                        EditText e = new EditText(c);
                        e.setHint(hintAttr != null ? hintAttr : (textAttr != null ? textAttr : "Input"));
                        e.setTextColor(txt);
                        e.setHintTextColor(dim);
                        e.setPadding(dp(c, 12), dp(c, 9), dp(c, 12), dp(c, 9));
                        e.setBackground(BuddyTheme.round(0xFF181C2A, border, dp(c, 10), dp(c, 1)));
                        col.addView(e, marginLp(c, 8));
                        count++;
                    } else if ("TextView".equals(tag) && textAttr != null) {
                        TextView t = new TextView(c);
                        t.setText(textAttr);
                        t.setTextColor(txt);
                        t.setTextSize(14f);
                        col.addView(t, marginLp(c, 6));
                        count++;
                    } else if ("ImageView".equals(tag)) {
                        TextView ph = new TextView(c);
                        ph.setText("🖼️ ImageView");
                        ph.setTextColor(dim);
                        ph.setGravity(Gravity.CENTER);
                        ph.setPadding(dp(c, 12), dp(c, 22), dp(c, 12), dp(c, 22));
                        ph.setBackground(BuddyTheme.round(0xFF161A26, border, dp(c, 12), dp(c, 1)));
                        col.addView(ph, marginLp(c, 8));
                        count++;
                    }
                }
                ev = p.next();
            }
            if (count == 0) {
                TextView ok = new TextView(c);
                ok.setText("✅ ملف XML صالح (لا يحتوي عناصر نصية ظاهرة).");
                ok.setTextColor(dim);
                col.addView(ok);
            }
        } catch (Exception e) {
            TextView err = new TextView(c);
            err.setText("❌ خطأ XML: " + e.getMessage());
            err.setTextColor(0xFFFCA5A5);
            col.addView(err);
        }
        sv.addView(col);
        return sv;
    }

    private static LinearLayout.LayoutParams marginLp(Context c, int bDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, bDp);
        return lp;
    }

    private static void styleTab(Context c, TextView tv, boolean sel, int acc, int acc2, int s2, int br, int txt, int st) {
        tv.setTextColor(sel ? Color.WHITE : txt);
        tv.setBackground(sel ? BuddyTheme.gradientRound(acc, acc2, 0, dp(c, 99), 0)
                : BuddyTheme.round(s2, br, dp(c, 99), st));
    }

    private static TextView navBtn(Context c, String label) {
        TextView tv = new TextView(c);
        tv.setText(label);
        tv.setTextColor(0xFF94A3B8);
        tv.setTextSize(13f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(c, 16), dp(c, 3), dp(c, 16), dp(c, 3));
        return tv;
    }

    private static TextView pill(Context c, String label, int fill, int strokeCol, int txtCol, int st) {
        TextView tv = new TextView(c);
        tv.setText(label);
        tv.setTextColor(txtCol);
        tv.setTextSize(10.5f);
        tv.setTypeface(BuddyTheme.sans(c), Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4));
        tv.setBackground(BuddyTheme.round(fill, strokeCol, dp(c, 99), st));
        return tv;
    }

    private static View gap(Context c, int d) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, d), 1));
        return v;
    }

    private static String escHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static int dp(Context c, float d) { return BuddyTheme.dp(c, d); }
}
