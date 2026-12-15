package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Buddy-styled Setup, Phone Control, Theme, Local Linux/MCP, GGUF Models,
 * Sketchware/APK Builder, Routines, Notification Rules & SQLite Hub for HEROESGPT v12.
 */
public class BuddyControlActivity extends Activity {

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newCachedThreadPool();
    private LinearLayout rootList;
    private TextView envStatusTv;
    private TextView downloadStatusTv;
    private ProgressBar downloadBar;
    private TextView auditTv;
    private boolean showFullToken = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BuddyMcpServer.ensureStarted(this);
        BuddyTheme.applyWindowBars(this);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        BuddyTheme.applyWindowBars(this);
        buildUi();
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    private int dp(float v) { return BuddyTheme.dp(this, v); }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BuddyTheme.bg(this));
        scroll.setFillViewport(true);

        rootList = new LinearLayout(this);
        rootList.setOrientation(LinearLayout.VERTICAL);
        rootList.setPadding(dp(16), dp(14), dp(16), dp(36));
        scroll.addView(rootList);

        // Top bar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, 0, 0, dp(14));

        TextView back = pillBtn("←", false);
        back.setOnClickListener(v -> finish());
        top.addView(back, new LinearLayout.LayoutParams(dp(40), dp(38)));

        ImageView face = new ImageView(this);
        face.setImageResource(R.drawable.bubble_face);
        face.setBackground(BuddyTheme.round(BuddyTheme.accent(this), 0, dp(12), 0));
        face.setPadding(dp(5), dp(5), dp(5), dp(5));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(dp(34), dp(34));
        flp.leftMargin = dp(10);
        top.addView(face, flp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(10);
        TextView h1 = new TextView(this);
        h1.setText("HEROESGPT · Control Hub");
        h1.setTextColor(BuddyTheme.text(this));
        h1.setTextSize(17.5f);
        h1.setTypeface(BuddyTheme.sans(this), Typeface.BOLD);
        TextView sub = new TextView(this);
        sub.setText("v15.0.0 · © 2026 HEROESGPT · HEROES AGENTS Studio");
        sub.setTextColor(BuddyTheme.textDim(this));
        sub.setTextSize(11.5f);
        sub.setTypeface(BuddyTheme.mono(this));
        titleCol.addView(h1);
        titleCol.addView(sub);
        top.addView(titleCol, tlp);

        rootList.addView(top);

        // 1. Setup 5/5 progress card (matching Buddy settings.jpg!)
        addSetupCard();

        // 2. Appearance (Mode + 6 Accents + 4 Surfaces)
        addAppearanceCard();

        // 3. Phone Control & Hard Limits (Accessibility, Floating Bubble, Notifications, Pause, Guard)
        addPhoneControlCard();

        // 4. Local Agent Engine, Linux (Alpine proot) & MCP Server (127.0.0.1:8765)
        addLinuxMcpCard();

        // 5. Local Offline GGUF Models (Gemma 4, Qwen 3.5, Qwen 2.5 Coder, SmolLM2)
        addLocalModelsCard();

        // 6. Sketchware Pro (.swb), On-Phone Android APK & HTML5 Game Builder
        addBuilderCard();

        // 7. Background Mode, Wireless Debugging ADB & Approved Shell
        addBackgroundShellCard();

        // 8. Saved Routines & Notification Rules (SQLite BuddyDb)
        addRoutinesCard();

        // 9. SQLite Sessions, Source Vault (ghorbelhamdi/*) & Quick Links
        addSessionsVaultCard();

        setContentView(scroll);
        refreshEnvAsync();
    }

    private void addSetupCard() {
        boolean hasAcc = BuddyAccessibilityService.isConnected();
        boolean hasOverlay = FloatingBubbleService.canShowOverlay(this);
        boolean hasNotif = BuddyNotificationService.isConnected();
        boolean hasMcp = BuddyMcpServer.isRunning();
        boolean hasModel = true; // keyless free models ready immediately

        int done = (hasAcc ? 1 : 0) + (hasOverlay ? 1 : 0) + (hasNotif ? 1 : 0) + (hasMcp ? 1 : 0) + (hasModel ? 1 : 0);
        LinearLayout card = makeCard();

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText("SETUP · " + done + " / 5 READY");
        t.setTextColor(done == 5 ? BuddyTheme.ok(this) : BuddyTheme.accent(this));
        t.setTextSize(11f);
        t.setLetterSpacing(0.08f);
        t.setTypeface(BuddyTheme.mono(this), Typeface.BOLD);
        hdr.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView dot = new TextView(this);
        dot.setText(hasMcp ? "● MCP :8765" : "○ MCP off");
        dot.setTextColor(hasMcp ? BuddyTheme.ok(this) : BuddyTheme.textFaint(this));
        dot.setTextSize(11f);
        dot.setTypeface(BuddyTheme.mono(this));
        hdr.addView(dot);
        card.addView(hdr);

        // Progress bar
        LinearLayout barTrack = new LinearLayout(this);
        barTrack.setBackground(BuddyTheme.round(BuddyTheme.surface2(this), 0, dp(99), 0));
        View barFill = new View(this);
        barFill.setBackground(BuddyTheme.round(done == 5 ? BuddyTheme.ok(this) : BuddyTheme.accent(this), 0, dp(99), 0));
        barTrack.addView(barFill, new LinearLayout.LayoutParams(0, dp(6), Math.max(0.08f, done / 5f)));
        if (done < 5) {
            barTrack.addView(new View(this), new LinearLayout.LayoutParams(0, dp(6), (5 - done) / 5f));
        }
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(6));
        blp.topMargin = dp(8);
        blp.bottomMargin = dp(10);
        card.addView(barTrack, blp);

        TextView summary = bodyText(
                (hasAcc ? "✓" : "○") + " Accessibility   " +
                (hasOverlay ? "✓" : "○") + " Overlay Bubble   " +
                (hasNotif ? "✓" : "○") + " Notifications   " +
                (hasMcp ? "✓" : "○") + " Local MCP   " +
                "✓ Keyless AI"
        );
        summary.setTypeface(BuddyTheme.mono(this));
        summary.setTextSize(11.5f);
        card.addView(summary);
        rootList.addView(card);
    }

    private void addAppearanceCard() {
        LinearLayout card = makeCard();
        card.addView(sectionTitle("APPEARANCE"));

        // Mode selector: System / Light / Dark
        card.addView(smallLabel("Mode"));
        LinearLayout modeRow = new LinearLayout(this);
        String curMode = BuddyTheme.getMode(this);
        String[][] modes = {{"system", "System"}, {"light", "Light"}, {"dark", "Dark"}};
        for (int i = 0; i < modes.length; i++) {
            final String m = modes[i][0];
            TextView b = pillBtn(modes[i][1], m.equals(curMode));
            b.setOnClickListener(v -> {
                BuddyTheme.setMode(this, m);
                BuddyTheme.applyWindowBars(this);
                buildUi();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
            if (i > 0) lp.leftMargin = dp(6);
            modeRow.addView(b, lp);
        }
        card.addView(modeRow);

        // Accent color circles (#D77757 Coral, #4F8BFF Ocean, Mint, Violet, Rose, Amber)
        card.addView(smallLabel("Accent color"));
        LinearLayout accRow = new LinearLayout(this);
        accRow.setGravity(Gravity.CENTER_VERTICAL);
        int curAcc = BuddyTheme.getAccentIndex(this);
        for (int i = 0; i < BuddyTheme.ACCENTS.length; i++) {
            final int idx = i;
            TextView sw = new TextView(this);
            sw.setGravity(Gravity.CENTER);
            sw.setText(idx == curAcc ? "✓" : "");
            sw.setTextColor(Color.WHITE);
            sw.setTextSize(14f);
            sw.setTypeface(null, Typeface.BOLD);
            sw.setBackground(BuddyTheme.round(
                    BuddyTheme.ACCENTS[i],
                    idx == curAcc ? BuddyTheme.text(this) : 0,
                    dp(99), idx == curAcc ? dp(2) : 0));
            sw.setOnClickListener(v -> {
                BuddyTheme.setAccentIndex(this, idx);
                buildUi();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(38));
            if (i > 0) lp.leftMargin = dp(10);
            accRow.addView(sw, lp);
        }
        card.addView(accRow);

        // v28: the Surface option was removed; surfaces come from the chosen theme.
        TextView openStudio = pillBtn("🎨 Open Theme Studio (" + BuddyTheme.PRESETS.length + " themes · wallpapers · 3D bubbles)", true);
        openStudio.setOnClickListener(v -> ThemeStudioSheet.show(this, () -> {
            BuddyTheme.applyWindowBars(this);
            buildUi();
        }));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(40));
        slp.topMargin = dp(12);
        card.addView(openStudio, slp);

        rootList.addView(card);
    }

    private void addPhoneControlCard() {
        LinearLayout card = makeCard();
        card.addView(sectionTitle("PHONE CONTROL & HARD LIMITS"));

        boolean accOn = BuddyAccessibilityService.isConnected();
        boolean ovOn = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        boolean notifOn = BuddyNotificationService.isConnected();
        boolean bubbleOn = FloatingBubbleService.isRunning();

        card.addView(actionRow(
                "Accessibility Service",
                accOn ? "Connected · can read UI tree, tap, type & scroll" : "Off · tap to enable in Android Accessibility settings",
                accOn ? "ON" : "Enable", accOn,
                () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        ));

        card.addView(actionRow(
                "Display Over Other Apps",
                ovOn ? "Granted · floating bubble works over every app" : "Off · tap to grant overlay permission",
                ovOn ? "ON" : "Grant", ovOn,
                () -> {
                    if (Build.VERSION.SDK_INT >= 23) {
                        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName())));
                    }
                }
        ));

        card.addView(actionRow(
                "Floating Buddy Bubble",
                bubbleOn ? "Running over your apps" : "Launch draggable Heroes All bubble + sheet",
                bubbleOn ? "Hide" : "Launch", bubbleOn,
                () -> {
                    if (FloatingBubbleService.isRunning()) {
                        FloatingBubbleService.stop(this);
                    } else if (!FloatingBubbleService.canShowOverlay(this)) {
                        toast("Grant 'Display over other apps' or enable Accessibility first.");
                        if (Build.VERSION.SDK_INT >= 23) {
                            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        }
                        return;
                    } else {
                        FloatingBubbleService.start(this, false);
                    }
                    main.postDelayed(this::buildUi, 350);
                }
        ));

        card.addView(actionRow(
                "Notification Listener",
                notifOn ? "Connected · replies always ask for your OK" : "Off · tap to read & reply to notifications",
                notifOn ? "ON" : "Enable", notifOn,
                () -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        ));

        // Global strict guard switch
        LinearLayout strictRow = new LinearLayout(this);
        strictRow.setGravity(Gravity.CENTER_VERTICAL);
        strictRow.setPadding(0, dp(10), 0, dp(4));
        LinearLayout sc = new LinearLayout(this);
        sc.setOrientation(LinearLayout.VERTICAL);
        TextView st = new TextView(this);
        st.setText("Strict safety mode (ask before EVERY tap/type)");
        st.setTextColor(BuddyTheme.text(this));
        st.setTextSize(13f);
        TextView sd = new TextView(this);
        sd.setText("Passwords, OTPs, CVVs & payments are ALWAYS hard-blocked regardless.");
        sd.setTextColor(BuddyTheme.textDim(this));
        sd.setTextSize(11.5f);
        sc.addView(st);
        sc.addView(sd);
        strictRow.addView(sc, new LinearLayout.LayoutParams(0, -2, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(BuddyGuard.isGlobalStrict(this));
        sw.setOnCheckedChangeListener((b, chk) -> BuddyGuard.setGlobalStrict(this, chk));
        strictRow.addView(sw);
        card.addView(strictRow);

        // Per-app Guard policy & Emergency Stop buttons
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setPadding(0, dp(10), 0, 0);
        TextView perApp = pillBtn("Per-app rules", false);
        perApp.setOnClickListener(v -> showPerAppRulesDialog());
        TextView pauseBtn = pillBtn(BuddyAccessibilityService.isPaused() ? "Resume control" : "Take back control", false);
        pauseBtn.setOnClickListener(v -> {
            if (BuddyAccessibilityService.isPaused()) {
                BuddyAccessibilityService.setPaused(false);
                toast("Phone control resumed.");
            } else {
                BuddyAccessibilityService.takeBackControl();
                toast("Stopped & paused — you're in control.");
            }
            buildUi();
        });
        btnRow.addView(perApp, new LinearLayout.LayoutParams(0, dp(36), 1f));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        plp.leftMargin = dp(8);
        btnRow.addView(pauseBtn, plp);
        card.addView(btnRow);

        rootList.addView(card);
    }

    private void addLinuxMcpCard() {
        LinearLayout card = makeCard();
        card.addView(sectionTitle("LINUX (ALPINE PROOT) · LOCAL MCP · CLI AGENTS"));

        String token = BuddyMcpServer.getToken(this);
        String masked = showFullToken ? token : (token.substring(0, Math.min(10, token.length())) + "••••••••••••");
        TextView mcpInfo = bodyText(
                "Endpoint: http://127.0.0.1:" + BuddyMcpServer.PORT + "/mcp  (localhost ONLY)\n" +
                "Protocol: Streamable HTTP JSON-RPC 2.0 (2025-06-18)\n" +
                "Token:    " + masked + "\n" +
                "Clients:  Claude Code · Codex · OpenCode · Gemini (Antigravity) · Grok · Copilot · Pi"
        );
        mcpInfo.setTypeface(BuddyTheme.mono(this));
        mcpInfo.setTextSize(11.5f);
        card.addView(mcpInfo);

        LinearLayout row1 = new LinearLayout(this);
        row1.setPadding(0, dp(10), 0, 0);
        TextView copyCfg = pillBtn("Copy MCP Config", true);
        copyCfg.setOnClickListener(v -> {
            copyText("MCP Config", BuddyEnvManager.mcpConfigSnippet(this));
            toast("Copied MCP config for Claude Code / Codex / OpenCode / Gemini / Grok!");
        });
        TextView reveal = pillBtn(showFullToken ? "Mask" : "Show Token", false);
        reveal.setOnClickListener(v -> { showFullToken = !showFullToken; buildUi(); });
        TextView rotate = pillBtn("Rotate", false);
        rotate.setOnClickListener(v -> {
            BuddyMcpServer.rotateToken(this);
            toast("Generated new random 256-bit MCP Bearer token.");
            buildUi();
        });
        row1.addView(copyCfg, new LinearLayout.LayoutParams(0, dp(36), 1.4f));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, dp(36), 0.9f);
        rlp.leftMargin = dp(6);
        row1.addView(reveal, rlp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(36), 0.7f);
        tlp.leftMargin = dp(6);
        row1.addView(rotate, tlp);
        card.addView(row1);

        envStatusTv = bodyText("Scanning local environment…");
        envStatusTv.setTypeface(BuddyTheme.mono(this));
        envStatusTv.setTextSize(11f);
        envStatusTv.setPadding(0, dp(10), 0, dp(8));
        card.addView(envStatusTv);

        LinearLayout row2 = new LinearLayout(this);
        TextView dlAlpine = pillBtn(BuddyEnvManager.isAlpineDownloaded(this) ? "Re-download Alpine" : "Download Alpine Linux", false);
        dlAlpine.setOnClickListener(v -> startDownload("alpine", null));
        TextView rescan = pillBtn("Rescan", false);
        rescan.setOnClickListener(v -> refreshEnvAsync());
        row2.addView(dlAlpine, new LinearLayout.LayoutParams(0, dp(36), 1.5f));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(36), 0.8f);
        slp.leftMargin = dp(8);
        row2.addView(rescan, slp);
        card.addView(row2);

        rootList.addView(card);
    }

    private void addLocalModelsCard() {
        LinearLayout card = makeCard();
        card.addView(sectionTitle("OFFLINE LOCAL MODELS (GGUF · LLAMA.CPP / OLLAMA)"));
        boolean arabic = AppLocale.isArabic(this);
        card.addView(bodyText(arabic
                ? "تنزيل ملفات GGUF إلى مساحة التطبيق. التنزيل وحده لا يثبت خادم الاستدلال أو يشغّله؛ يلزم خادم متوافق وإعداد النموذج. يعتمد استهلاك الذاكرة والسياق على الجهاز."
                : "Download GGUF files to app storage. Downloading a file does not install or start an inference server; a compatible configured runtime is required. Memory and context depend on the device."));
        TextView terms = pillBtn(arabic ? "المصدر والترخيص" : "Source & license", false);
        terms.setOnClickListener(v -> ThemeWrapper.dialog(this)
                .setTitle(arabic ? "Nanbeige: المصدر والترخيص" : "Nanbeige: source and license")
                .setMessage(arabic
                        ? "Nanbeige4.3-3B من Nanbeige؛ توزّع الأوزان الرسمية وفق Apache-2.0. راجع نص الترخيص وشروط النموذج قبل الاستخدام. التنزيل يتطلب الإنترنت وذاكرة تخزين كافية.\nhttps://huggingface.co/Nanbeige/Nanbeige4.3-3B-GGUF"
                        : "Nanbeige4.3-3B by Nanbeige; the official GGUF model card identifies Apache-2.0. Review the license and model terms before use. Downloading requires internet and sufficient storage.\nhttps://huggingface.co/Nanbeige/Nanbeige4.3-3B-GGUF")
                .setPositiveButton(R.string.close, null).show());
        card.addView(terms);


        downloadStatusTv = new TextView(this);
        downloadStatusTv.setTextColor(BuddyTheme.accent(this));
        downloadStatusTv.setTextSize(11.5f);
        downloadStatusTv.setTypeface(BuddyTheme.mono(this));
        downloadStatusTv.setVisibility(View.GONE);
        downloadStatusTv.setPadding(0, dp(8), 0, dp(4));
        card.addView(downloadStatusTv);

        downloadBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        downloadBar.setMax(100);
        downloadBar.setVisibility(View.GONE);
        card.addView(downloadBar, new LinearLayout.LayoutParams(-1, dp(8)));

        for (BuddyEnvManager.LocalModelSpec m : BuddyEnvManager.GGUF_MODELS) {
            boolean done = BuddyEnvManager.isModelDownloaded(this, m);
            card.addView(actionRow(
                    m.name + "  ·  " + m.sizeLabel,
                    m.note + (done ? " · ✓ downloaded" : ""),
                    done ? "Downloaded ✓" : "Download",
                    done,
                    () -> {
                        if (done) {
                            toast("Saved at " + new File(BuddyEnvManager.modelsDir(this), m.filename).getAbsolutePath());
                        } else {
                            startDownload("model", m);
                        }
                    }
            ));
        }
        rootList.addView(card);
    }

    private void addBuilderCard() {
        LinearLayout card = makeCard();
        card.addView(sectionTitle("SKETCHWARE PRO (.SWB) · APK · GAME BUILDER"));
        card.addView(bodyText("Generate real importable Sketchware Pro backups (.swb), standalone plain-Java Android APK projects (Buddy build-apk.sh without Gradle), or instant playable HTML5 games."));

        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(10), 0, 0);
        TextView swb = pillBtn("+ Sketchware .swb", true);
        swb.setOnClickListener(v -> showProjectDialog("sketchware"));
        TextView apk = pillBtn("+ Android APK", false);
        apk.setOnClickListener(v -> showProjectDialog("android"));
        TextView game = pillBtn("+ HTML5 Game", false);
        game.setOnClickListener(v -> showProjectDialog("html5"));
        row.addView(swb, new LinearLayout.LayoutParams(0, dp(36), 1.1f));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(36), 1f);
        lp2.leftMargin = dp(6);
        row.addView(apk, lp2);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(0, dp(36), 1f);
        lp3.leftMargin = dp(6);
        row.addView(game, lp3);
        card.addView(row);

        rootList.addView(card);
    }

    private void addBackgroundShellCard() {
        LinearLayout card = makeCard();
        card.addView(sectionTitle("BACKGROUND MODE · WIRELESS ADB · SHELL"));
        card.addView(bodyText(
                "• Background Browser: Silent WebView reads & clicks web pages without interrupting your screen.\n" +
                "• Hidden Display / Wireless Debugging: On Android 11+, enable Developer Options → Wireless Debugging to pair local ADB tools for secondary virtual display & advanced shell automation.\n" +
                "• Local Shell: Every command ALWAYS requires explicit Approve / Deny / Change before running."
        ));

        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(10), 0, 0);
        TextView devOpts = pillBtn("Developer Options", false);
        devOpts.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            } catch (Throwable t) {
                toast("Enable Developer Options in Android Settings → About phone → tap Build number 7×.");
            }
        });
        TextView runSh = pillBtn("Test Shell (Approved)", false);
        runSh.setOnClickListener(v -> showShellTestDialog());
        row.addView(devOpts, new LinearLayout.LayoutParams(0, dp(36), 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        lp.leftMargin = dp(8);
        row.addView(runSh, lp);
        card.addView(row);

        // Recent audit log
        List<String> logs = BuddyDb.get(this).recentAudit(8);
        auditTv = bodyText(logs.isEmpty() ? "Audit log: no phone actions recorded yet."
                : "Recent audit log:\n" + String.join("\n", logs));
        auditTv.setTypeface(BuddyTheme.mono(this));
        auditTv.setTextSize(10.8f);
        auditTv.setPadding(0, dp(10), 0, 0);
        card.addView(auditTv);

        rootList.addView(card);
    }

    private void addRoutinesCard() {
        LinearLayout card = makeCard();
        card.addView(sectionTitle("SAVED ROUTINES & NOTIFICATION RULES"));
        List<JSONObject> routines = BuddyDb.get(this).listRoutines();
        List<JSONObject> rules = BuddyDb.get(this).listNotifRules();
        card.addView(bodyText("Saved routines: " + routines.size() + "   ·   Notification rules: " + rules.size()));

        for (JSONObject r : routines) {
            String id = r.optString("id");
            String name = r.optString("name");
            String prompt = r.optString("prompt");
            card.addView(actionRow(name, prompt, "Run", false, () -> {
                Intent i = new Intent(this, ConsoleActivity.class);
                i.putExtra("buddy_run_prompt", prompt);
                i.putExtra("buddy_run_team", r.optString("teamMode", "solo"));
                i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(i);
                finish();
            }));
        }

        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(8), 0, 0);
        TextView addRt = pillBtn("+ Add Routine", false);
        addRt.setOnClickListener(v -> showAddRoutineDialog());
        TextView addNr = pillBtn("+ Add Notif Rule", false);
        addNr.setOnClickListener(v -> showAddNotifRuleDialog());
        row.addView(addRt, new LinearLayout.LayoutParams(0, dp(36), 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        lp.leftMargin = dp(8);
        row.addView(addNr, lp);
        card.addView(row);
        rootList.addView(card);
    }

    private void addSessionsVaultCard() {
        LinearLayout card = makeCard();
        card.addView(sectionTitle("SQLITE SESSIONS · KEYS · SOURCE VAULT"));
        int cnt = BuddyDb.get(this).countSessions();
        card.addView(bodyText("Indexed SQLite chats: " + cnt + "  ·  Bundled ghorbelhamdi repos: buddy-android (c59e796) + 4 original repos inside buddy-bundle.tar.xz."));

        LinearLayout row1 = new LinearLayout(this);
        row1.setPadding(0, dp(8), 0, 0);
        TextView exp = pillBtn("Export Sessions JSON", false);
        exp.setOnClickListener(v -> {
            String json = BuddyDb.get(this).exportAllSessionsJson();
            String saved = BuddyAccessibilityService.saveToDownloads(this, "heroes_sessions_" + System.currentTimeMillis() + ".json", json);
            toast(saved);
        });
        TextView keys = pillBtn("API Keys (keys.json)", false);
        keys.setOnClickListener(v -> startActivity(new Intent(this, ProvidersActivity.class)));
        row1.addView(exp, new LinearLayout.LayoutParams(0, dp(36), 1f));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(36), 1f);
        lp1.leftMargin = dp(8);
        row1.addView(keys, lp1);
        card.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setPadding(0, dp(8), 0, 0);
        TextView vault = pillBtn("Browse Source Vault", false);
        vault.setOnClickListener(v -> startActivity(new Intent(this, RepoLibraryActivity.class)));
        TextView upd = pillBtn("Software Update", false);
        upd.setOnClickListener(v -> startActivity(new Intent(this, UpdateActivity.class)));
        // The Source Vault browser is retired as a separate screen (merged into HEROES AGENTS).
        vault.setVisibility(View.GONE);
        row2.addView(vault, new LinearLayout.LayoutParams(0, dp(36), 0f));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(36), 1f);
        row2.addView(upd, lp2);
        card.addView(row2);

        rootList.addView(card);
    }

    // ---- Dialogs & background operations ----

    private void refreshEnvAsync() {
        io.execute(() -> {
            String rep = BuddyEnvManager.environmentReport(this);
            main.post(() -> { if (envStatusTv != null) envStatusTv.setText(rep); });
        });
    }

    private void startDownload(String kind, BuddyEnvManager.LocalModelSpec spec) {
        Api.CANCEL.set(false);
        downloadStatusTv.setVisibility(View.VISIBLE);
        downloadBar.setVisibility(View.VISIBLE);
        downloadBar.setIndeterminate(true);
        io.execute(() -> {
            BuddyEnvManager.ProgressCallback cb = (pct, status) -> main.post(() -> {
                if (downloadStatusTv != null) downloadStatusTv.setText(status);
                if (downloadBar != null) {
                    if (pct >= 0) {
                        downloadBar.setIndeterminate(false);
                        downloadBar.setProgress(pct);
                    } else {
                        downloadBar.setIndeterminate(true);
                    }
                }
            });
            String res = "alpine".equals(kind)
                    ? BuddyEnvManager.downloadAlpineMinirootfs(this, cb)
                    : BuddyEnvManager.downloadGgufModel(this, spec, cb);
            main.post(() -> {
                toast(res);
                refreshEnvAsync();
                if (downloadBar != null) downloadBar.setVisibility(View.GONE);
                if (downloadStatusTv != null) downloadStatusTv.setText(res);
            });
        });
    }

    private void showPerAppRulesDialog() {
        final String[] pkgs = {
                "com.whatsapp", "org.telegram.messenger", "com.google.android.gm",
                "com.google.android.apps.messaging", "com.instagram.android",
                "com.android.vending", "com.amazon.mShop.android.shopping"
        };
        final String[] labels = new String[pkgs.length];
        for (int i = 0; i < pkgs.length; i++) {
            labels[i] = pkgs[i] + "  [" + BuddyGuard.getAppMode(this, pkgs[i]) + "]";
        }
        ThemeWrapper.dialog(this)
                .setTitle("Per-app Hard Limits (tap to cycle)")
                .setItems(labels, (d, which) -> {
                    String cur = BuddyGuard.getAppMode(this, pkgs[which]);
                    String next = BuddyGuard.MODE_RISKY.equals(cur) ? BuddyGuard.MODE_ALWAYS
                            : BuddyGuard.MODE_ALWAYS.equals(cur) ? BuddyGuard.MODE_TRUSTED : BuddyGuard.MODE_RISKY;
                    BuddyGuard.setAppMode(this, pkgs[which], next);
                    toast(pkgs[which] + " → " + next);
                    showPerAppRulesDialog();
                })
                .setPositiveButton("Done", null)
                .show();
    }

    private void showProjectDialog(String kind) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), dp(6));
        EditText nameEt = new EditText(this);
        nameEt.setHint("App / Game Name (e.g. Task Hero)");
        EditText descEt = new EditText(this);
        descEt.setHint("Short description");
        box.addView(nameEt);
        box.addView(descEt);

        String title = "sketchware".equals(kind) ? "New Sketchware Pro (.swb)"
                : "android".equals(kind) ? "New Android APK Project" : "New HTML5 Game";
        ThemeWrapper.dialog(this)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("Generate", (d, w) -> {
                    String nm = nameEt.getText().toString().trim();
                    if (nm.isEmpty()) nm = "Heroes App";
                    String ds = descEt.getText().toString().trim();
                    final String fn = nm;
                    io.execute(() -> {
                        SketchwareBuilder.BuildResult r;
                        if ("sketchware".equals(kind)) {
                            r = SketchwareBuilder.createSketchwareProject(this, fn, "", ds, "", null);
                        } else if ("android".equals(kind)) {
                            r = SketchwareBuilder.createAndroidAppProject(this, fn, "", ds, "");
                        } else {
                            r = SketchwareBuilder.createHtml5App(this, fn, null);
                        }
                        main.post(() -> ThemeWrapper.dialog(this)
                                .setTitle(r.ok ? "Generated ✓" : "Error")
                                .setMessage(r.summary)
                                .setPositiveButton("OK", null)
                                .show());
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showShellTestDialog() {
        EditText et = new EditText(this);
        et.setText("uname -a && ls -la");
        ThemeWrapper.dialog(this)
                .setTitle("Run Sandbox Shell (Approve required)")
                .setMessage("This command runs in app sandbox (/system/bin/sh) after your approval.")
                .setView(et)
                .setPositiveButton("Approve & Run", (d, w) -> {
                    String cmd = et.getText().toString().trim();
                    if (cmd.isEmpty()) return;
                    io.execute(() -> {
                        try {
                            Process p = new ProcessBuilder("/system/bin/sh", "-c", cmd)
                                    .directory(getFilesDir()).redirectErrorStream(true).start();
                            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                            byte[] buf = new byte[4096];
                            int r;
                            try (java.io.InputStream is = p.getInputStream()) {
                                while ((r = is.read(buf)) > 0 && baos.size() < 32768) {
                                    baos.write(buf, 0, r);
                                }
                            }
                            int ec = p.waitFor();
                            String out = new String(baos.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
                            BuddyDb.get(this).logAction("phone_shell", "exit=" + ec + " · " + cmd, ec == 0);
                            main.post(() -> ThemeWrapper.dialog(this)
                                    .setTitle("Exit " + ec)
                                    .setMessage(out.length() > 3000 ? out.substring(0, 3000) + "\n…" : out)
                                    .setPositiveButton("OK", null)
                                    .show());
                        } catch (Throwable t) {
                            main.post(() -> toast("Error: " + t.getMessage()));
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAddRoutineDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));
        EditText nm = new EditText(this);
        nm.setHint("Routine name (e.g. Morning Briefing)");
        EditText pr = new EditText(this);
        pr.setHint("Prompt (e.g. Check notifications, battery, and summarize today's news)");
        box.addView(nm);
        box.addView(pr);
        ThemeWrapper.dialog(this)
                .setTitle("New Saved Routine")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    if (!nm.getText().toString().trim().isEmpty() && !pr.getText().toString().trim().isEmpty()) {
                        BuddyDb.get(this).saveRoutine(null, nm.getText().toString().trim(), pr.getText().toString().trim(), "solo");
                        buildUi();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAddNotifRuleDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));
        EditText app = new EditText(this);
        app.setHint("App package or * (e.g. com.whatsapp)");
        EditText kw = new EditText(this);
        kw.setHint("Keyword filter (optional)");
        EditText ins = new EditText(this);
        ins.setHint("Instruction (always asks approval before replying)");
        box.addView(app);
        box.addView(kw);
        box.addView(ins);
        ThemeWrapper.dialog(this)
                .setTitle("New Notification Rule")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String a = app.getText().toString().trim();
                    String i = ins.getText().toString().trim();
                    if (!i.isEmpty()) {
                        BuddyDb.get(this).saveNotifRule(null, a.isEmpty() ? "*" : a, a.isEmpty() ? "Any app" : a,
                                kw.getText().toString().trim(), i, "ask");
                        buildUi();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---- UI helpers ----

    private LinearLayout makeCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(BuddyTheme.round(BuddyTheme.surface(this), BuddyTheme.border(this), dp(20), dp(1)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView sectionTitle(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(BuddyTheme.accent(this));
        t.setTextSize(10.8f);
        t.setLetterSpacing(0.09f);
        t.setTypeface(BuddyTheme.mono(this), Typeface.BOLD);
        t.setPadding(0, 0, 0, dp(8));
        return t;
    }

    private TextView smallLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(BuddyTheme.textDim(this));
        t.setTextSize(12f);
        t.setPadding(0, dp(10), 0, dp(6));
        return t;
    }

    private TextView bodyText(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(BuddyTheme.textDim(this));
        t.setTextSize(12.5f);
        t.setLineSpacing(dp(2), 1.06f);
        t.setTypeface(BuddyTheme.sans(this));
        return t;
    }

    private View actionRow(String title, String sub, String btnLabel, boolean active, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(BuddyTheme.text(this));
        t.setTextSize(13.5f);
        t.setTypeface(BuddyTheme.sans(this), Typeface.BOLD);
        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(BuddyTheme.textDim(this));
        s.setTextSize(11.5f);
        col.addView(t);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView b = new TextView(this);
        b.setText(btnLabel);
        b.setTextSize(12f);
        b.setTypeface(BuddyTheme.sans(this), Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(7), dp(12), dp(7));
        if (active) {
            b.setTextColor(BuddyTheme.ok(this));
            b.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(BuddyTheme.ok(this), 32),
                    BuddyTheme.withAlpha(BuddyTheme.ok(this), 110), dp(99), dp(1)));
        } else {
            b.setTextColor(Color.WHITE);
            b.setBackground(BuddyTheme.round(BuddyTheme.accent(this), 0, dp(99), 0));
        }
        b.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
        blp.leftMargin = dp(10);
        row.addView(b, blp);
        return row;
    }

    private TextView pillBtn(String text, boolean primary) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(12f);
        b.setTypeface(BuddyTheme.sans(this), primary ? Typeface.BOLD : Typeface.NORMAL);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(10), 0, dp(10), 0);
        if (primary) {
            b.setTextColor(Color.WHITE);
            b.setBackground(BuddyTheme.round(BuddyTheme.accent(this), 0, dp(99), 0));
        } else {
            b.setTextColor(BuddyTheme.text(this));
            b.setBackground(BuddyTheme.round(BuddyTheme.surface2(this), BuddyTheme.border(this), dp(99), dp(1)));
        }
        return b;
    }

    private void copyText(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, text));
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        // v28: the wallpaper picker of the theme sheet reports back here.
        ThemeStudioSheet.handleActivityResult(this, requestCode, resultCode, data, () -> {
            BuddyTheme.applyWindowBars(this);
            buildUi();
        });
    }
}
