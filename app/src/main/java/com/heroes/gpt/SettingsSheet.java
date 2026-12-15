package com.heroes.gpt;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Unified, sleek dark Settings Menu (⚙️ top-right corner) for HEROESGPT v16.0.0.
 *
 * Consolidates ALL toolbar actions (Keys/Providers, Search, GitHub/APK Builder,
 * Software Update OTA, Models Catalog, Themes, Floating Bubble, Phone Control/Accessibility,
 * Linux Environment & Sketchware, Mahdi Editor, App Emulator, Inline Studio, Source Vault,
 * Puter AI, Session controls, and Execution Mode) so the main screen stays ultra-clean,
 * minimal, spacious, and clutter-free.
 *
 * Note: HEROES HUB & HEROES Core Tools run silently in the background via
 * HeroesBackgroundEngine and are intentionally excluded as manual buttons.
 *
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class SettingsSheet {

    public interface Callbacks {
        void onNewChat();
        void onOpenThemes();
        void onToggleBubble();
        void onOpenStudio();
        void onOpenEditor();
        void onOpenEmulator();
        void onOpenApkBuilder();
        void onOpenFile();
        void onSaveSession();
        void onExportChat();
        void onClearChat();
        void onModeChanged(String mode);
        default void onLanguageChanged(String lang) {}
        default void onOpenPlugins() {}
        default void onOpenSkills() {}
    }

    private SettingsSheet() {}

    public static void show(Activity act,
                            Updater.Info availableUpdate,
                            Callbacks cb) {
        if (act == null || act.isFinishing()) return;

        Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        int bg = BuddyTheme.surfaceSolid(act);
        int bgDeep = BuddyTheme.bg(act);
        int s2 = BuddyTheme.surface2(act);
        int border = BuddyTheme.border(act);
        int text = BuddyTheme.text(act);
        int dim = BuddyTheme.textDim(act);
        int faint = BuddyTheme.textFaint(act);
        int acc = BuddyTheme.accent(act);
        int acc2 = BuddyTheme.accent2(act);
        int ok = BuddyTheme.ok(act);
        int danger = BuddyTheme.danger(act);
        int st = dp(act, 1);

        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(AppLocale.isArabic(act) ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        root.setBackground(ThemeWrapper.panelPx(act, dp(act, 22), false));
        root.setPadding(dp(act, 14), dp(act, 10), dp(act, 14), dp(act, 12));

        // Top drag handle pill
        View handle = new View(act);
        handle.setBackground(BuddyTheme.round(BuddyTheme.withAlpha(border, 200), 0, dp(act, 99), 0));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(act, 38), dp(act, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(act, 10);
        root.addView(handle, hlp);

        // Header Row (LTR)
        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        LinearLayout titleCol = new LinearLayout(act);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPadding(0, 0, dp(act, 10), 0);
        TextView h1 = new TextView(act);
        h1.setText(AppLocale.t(act, "Settings", "الإعدادات"));
        h1.setGravity(Gravity.LEFT);
        h1.setTextColor(text);
        h1.setTextSize(17.5f);
        h1.setTypeface(BuddyTheme.sansBold(act), Typeface.BOLD);
        titleCol.addView(h1);

        TextView hSub = new TextView(act);
        hSub.setText("v" + Updater.currentVersionName(act) + AppLocale.t(act, " · Unified Heroes All", " · نظام Heroes All الموحّد"));
        hSub.setSingleLine(true);
        hSub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hSub.setTextColor(acc);
        hSub.setTextSize(10.5f);
        hSub.setTypeface(BuddyTheme.mono(act));
        titleCol.addView(hSub);
        head.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Quick + New Chat pill inside header
        TextView newBtn = new TextView(act);
        newBtn.setText(AppLocale.t(act, "＋ New chat", "＋ محادثة جديدة"));
        newBtn.setContentDescription("New chat");
        newBtn.setTextColor(Color.WHITE);
        newBtn.setTextSize(11f);
        newBtn.setTypeface(BuddyTheme.sansBold(act), Typeface.BOLD);
        newBtn.setGravity(Gravity.CENTER);
        newBtn.setPadding(dp(act, 11), dp(act, 6), dp(act, 11), dp(act, 6));
        newBtn.setBackground(BuddyTheme.gradientRound(acc, acc2, 0, dp(act, 99), 0));
        newBtn.setOnClickListener(v -> {
            dialog.dismiss();
            if (cb != null) cb.onNewChat();
        });
        BuddyTheme.attachBounce(newBtn);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(act, 30));
        nlp.rightMargin = dp(act, 8);
        head.addView(newBtn, nlp);

        TextView closeX = new TextView(act);
        closeX.setText("✕");
        closeX.setContentDescription("Close settings");
        closeX.setTextColor(text);
        closeX.setTextSize(13f);
        closeX.setGravity(Gravity.CENTER);
        closeX.setBackground(BuddyTheme.round(s2, border, dp(act, 99), st));
        closeX.setOnClickListener(v -> dialog.dismiss());
        head.addView(closeX, new LinearLayout.LayoutParams(dp(act, 30), dp(act, 30)));
        root.addView(head);

        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(act, 10), 0, dp(act, 4));
        scroll.addView(body);

        // Quick Top Highlight Card: OTA Update available banner (if newer release exists)
        if (availableUpdate != null && Updater.isNewer(act, availableUpdate)) {
            LinearLayout updCard = new LinearLayout(act);
            updCard.setOrientation(LinearLayout.HORIZONTAL);
            updCard.setGravity(Gravity.CENTER_VERTICAL);
            updCard.setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 10));
            updCard.setBackground(BuddyTheme.round(
                    BuddyTheme.withAlpha(acc, 38), acc, dp(act, 14), st));
            TextView ut = new TextView(act);
            ut.setText("🚀 تحديث جديد متاح · v" + availableUpdate.versionName + "\nاضغط للتحميل والتثبيت الداخلي فورًا");
            ut.setTextColor(text);
            ut.setTextSize(11.5f);
            ut.setTypeface(BuddyTheme.sansBold(act), Typeface.BOLD);
            updCard.addView(ut, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView ub = new TextView(act);
            ub.setText("تحديث");
            ub.setTextColor(Color.WHITE);
            ub.setTextSize(11f);
            ub.setTypeface(BuddyTheme.sansBold(act), Typeface.BOLD);
            ub.setPadding(dp(act, 12), dp(act, 6), dp(act, 12), dp(act, 6));
            ub.setBackground(BuddyTheme.round(acc, 0, dp(act, 99), 0));
            updCard.addView(ub);
            updCard.setOnClickListener(v -> {
                dialog.dismiss();
                UpdatePromptSheet.show(act, availableUpdate);
            });
            BuddyTheme.attachBounce(updCard);
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ulp.bottomMargin = dp(act, 10);
            body.addView(updCard, ulp);
        }

        // Quick 3-tile appearance & Buddy overlay bar
        LinearLayout quickRow = new LinearLayout(act);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        quickRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        boolean bubOn = FloatingBubbleService.isRunning();
        boolean accOn = BuddyAccessibilityService.isConnected();

        quickRow.addView(quickTile(act, "✨",
                AppLocale.t(act, "Themes", "المظاهر"),
                AppLocale.t(act, BuddyTheme.PRESETS.length + " styles", BuddyTheme.PRESETS.length + " مظهرًا"), acc, s2, border, text, dim, st, v -> {
            dialog.dismiss();
            if (cb != null) cb.onOpenThemes();
        }));
        quickRow.addView(hGap(act, 7));
        quickRow.addView(quickTile(act, "💬",
                AppLocale.t(act, "Bubble", "الفقاعة"),
                bubOn ? AppLocale.t(act, "ON ●", "مفعّلة ●") : AppLocale.t(act, "Overlay", "عائمة"),
                bubOn ? ok : acc2, s2, bubOn ? ok : border, text, bubOn ? ok : dim, st, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onToggleBubble();
                }));
        quickRow.addView(hGap(act, 7));
        quickRow.addView(quickTile(act, "📱",
                AppLocale.t(act, "Control", "التحكم"),
                accOn ? AppLocale.t(act, "ON ●", "متصل ●") : AppLocale.t(act, "Access", "وصول"),
                accOn ? ok : acc, s2, accOn ? ok : border, text, accOn ? ok : dim, st, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, BuddyControlActivity.class));
                }));
        body.addView(quickRow);

        // v18.0.0 Instant Language Switch (Arabic RTL ⇄ English LTR)
        body.addView(sectionHeader(act, AppLocale.t(act, "LANGUAGE · اللغة", "اللغة · LANGUAGE"), faint));
        LinearLayout secLang = cardBox(act, bgDeep, border, st);
        LinearLayout langRow = new LinearLayout(act);
        langRow.setOrientation(LinearLayout.HORIZONTAL);
        langRow.setGravity(Gravity.CENTER_VERTICAL);
        langRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        langRow.setPadding(dp(act, 10), dp(act, 8), dp(act, 10), dp(act, 8));

        boolean isAr = AppLocale.isArabic(act);
        TextView btnEn = new TextView(act);
        btnEn.setText("🌐 English (LTR)");
        btnEn.setContentDescription("Switch to English");
        btnEn.setTextSize(12f);
        btnEn.setGravity(Gravity.CENTER);
        styleSegPill(act, btnEn, !isAr, acc, s2, border, text, dim, st);

        TextView btnAr = new TextView(act);
        btnAr.setText("🌐 العربية (RTL)");
        btnAr.setContentDescription("Switch to Arabic");
        btnAr.setTextSize(12f);
        btnAr.setGravity(Gravity.CENTER);
        styleSegPill(act, btnAr, isAr, acc, s2, border, text, dim, st);

        btnEn.setOnClickListener(v -> {
            if (!AppLocale.isArabic(act)) return;
            AppLocale.set(act, AppLocale.LANG_EN);
            AppLocale.apply(act);
            dialog.dismiss();
            if (cb != null) cb.onLanguageChanged(AppLocale.LANG_EN);
            Toast.makeText(act, "Language switched to English (LTR) ✓", Toast.LENGTH_SHORT).show();
        });
        btnAr.setOnClickListener(v -> {
            if (AppLocale.isArabic(act)) return;
            AppLocale.set(act, AppLocale.LANG_AR);
            AppLocale.apply(act);
            dialog.dismiss();
            if (cb != null) cb.onLanguageChanged(AppLocale.LANG_AR);
            Toast.makeText(act, "تم تحويل اللغة إلى العربية (RTL) ✓", Toast.LENGTH_SHORT).show();
        });
        BuddyTheme.attachBounce(btnEn);
        BuddyTheme.attachBounce(btnAr);
        LinearLayout.LayoutParams lpEn = new LinearLayout.LayoutParams(0, dp(act, 36), 1f);
        lpEn.setMarginEnd(dp(act, 6));
        langRow.addView(btnEn, lpEn);
        langRow.addView(btnAr, new LinearLayout.LayoutParams(0, dp(act, 36), 1f));
        secLang.addView(langRow);
        body.addView(secLang);

        // Section 1: AI, Keys & Search (Puter Keyless AI removed from UI — routed silently!)
        int provCount = Stores.providers(act).size();
        body.addView(sectionHeader(act, AppLocale.t(act, "AI · KEYS · SEARCH", "الذكاء · المفاتيح · البحث"), faint));
        LinearLayout secAi = cardBox(act, bgDeep, border, st);
        secAi.addView(menuRow(act, "🔑",
                AppLocale.t(act, "Keys & Providers", "المفاتيح والمزوّدات"),
                AppLocale.t(act, provCount + " unified · Smart Auto-Routing",
                        provCount + " مزوّد موحّد · توجيه ذكي تلقائي"),
                "Keys", text, dim, acc, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, ProvidersActivity.class));
                }));
        secAi.addView(divider(act, border));
        secAi.addView(menuRow(act, "⚡",
                AppLocale.t(act, "HEROES Models Catalog", "دليل نماذج HEROES"),
                AppLocale.t(act, "114 models · keyless & flagship", "114 نموذجًا · مجاني ورائد"),
                "NEXUS MODELS", text, dim, acc, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, NexusActivity.class));
                }));
        secAi.addView(divider(act, border));
        secAi.addView(menuRow(act, "🔍",
                AppLocale.t(act, "Keyless Web Search", "البحث المتقدم المجاني"),
                AppLocale.t(act, SearchEngines.keylessCount() + " free parallel engines · no API key",
                        SearchEngines.keylessCount() + " محرك بحث مجاني متوازٍ · بدون مفتاح"),
                "Search", text, dim, ok, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, SearchActivity.class));
                }));
        secAi.addView(divider(act, border));
        secAi.addView(menuRow(act, "🌐",
                AppLocale.t(act, "Accounts & AI Services", "الحسابات وخدمات الذكاء"),
                AppLocale.t(act, "Keyless official sessions", "جلسات رسمية بدون مفاتيح"),
                "Accounts & AI services", text, dim, dim, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, ServicesActivity.class));
                }));
        body.addView(secAi);

        // Section 2: GitHub, Build & Developer Tools (HEROESGPT Studio merged into HEROES AGENTS core!)
        body.addView(sectionHeader(act, AppLocale.t(act, "GITHUB · PLUGINS · SKILLS", "غيت هاب · الإضافات · المهارات"), faint));
        LinearLayout secDev = cardBox(act, bgDeep, border, st);
        secDev.addView(menuRow(act, "🚀",
                AppLocale.t(act, "GitHub & APK Builder", "غيت هاب وبناء APK"),
                AppLocale.t(act, "Fast aapt2+d8 & Gradle cloud builds", "بناء سحابي سريع aapt2+d8 و Gradle"),
                "GitHub", text, dim, acc, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onOpenApkBuilder();
                }));
        // v28: the Linux/MCP/Sketchware centre, the cloud CLI agents, the code editor and the app
        // emulator have no row here any more. The assistant opens them by itself when a request
        // needs one, or when the user asks in the chat ("open the editor").
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "🧩",
                AppLocale.t(act, "Plugins", "الإضافات"),
                AppLocale.t(act, "GitHub, Google Drive, Figma, Notion and more", "GitHub و Google Drive و Figma و Notion وغيرها"),
                "Plugins", text, dim, acc2, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onOpenPlugins();
                }));
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "🧠",
                AppLocale.t(act, "Skills", "المهارات"),
                AppLocale.isArabic(act)
                        ? (SkillCatalog.enabledCount(SkillsSheet.disabled(act)) + " من " + SkillCatalog.size() + " مفعّلة · تُستخدم تلقائيًا")
                        : (SkillCatalog.enabledCount(SkillsSheet.disabled(act)) + " of " + SkillCatalog.size() + " on · used automatically"),
                "Skills", text, dim, ok, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onOpenSkills();
                }));
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "📱",
                AppLocale.t(act, "App permissions (Trust / Smart / Hard)", "أذونات التطبيقات (ثقة / ذكي / صارم)"),
                AppLocale.t(act, "Per-app approval policy for phone control",
                        "سياسة موافقة لكل تطبيق عند تحكّم الوكيل بالهاتف"),
                "App Trust", text, dim, acc2, v -> {
                    dialog.dismiss();
                    showAppTrustManager(act);
                }));
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "🐧",
                AppLocale.t(act, "Linux agents (Claude · Codex · OpenCode · Grok…)", "وكلاء لينكس (Claude · Codex · OpenCode · Grok…)"),
                AppLocale.isArabic(act)
                        ? "ثبّت وكلاء CLI داخل بيئة لينكس PRoot — يعملون عبر buddy-run ويبثّون مباشرة في المحادثة"
                        : "Install on-phone CLI agents inside the PRoot Linux — they stream live via buddy-run",
                "Linux Agents", text, dim, ok, v -> {
                    dialog.dismiss();
                    showLinuxAgentsInstaller(act);
                }));
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "📂",
                AppLocale.t(act, "Open File from Phone", "فتح ملف من الهاتف"),
                AppLocale.t(act, "Inspect, edit or run any code file", "فحص وتعديل وتشغيل أي ملف كود"),
                "Open File", text, dim, dim, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onOpenFile();
                }));
        // The Source Vault library is no longer a separate screen here: it keeps working in
        // the background for HEROES AGENTS (see HeroesBackgroundEngine).
        body.addView(secDev);

        // Section 3: Reasoning Mode & Safety Approvals
        body.addView(sectionHeader(act, AppLocale.t(act, "REASONING & APPROVALS", "نمط التفكير والموافقات"), faint));
        LinearLayout secMode = cardBox(act, bgDeep, border, st);
        LinearLayout seg = new LinearLayout(act);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        seg.setPadding(dp(act, 8), dp(act, 8), dp(act, 8), dp(act, 8));
        final String curMode = Orchestrator.currentMode(act);
        String[][] modes = {
                {Orchestrator.MODE_FAST, AppLocale.t(act, "⚡ Fast", "⚡ سريع")},
                {Orchestrator.MODE_BALANCED, AppLocale.t(act, "⚖️ Balanced", "⚖️ متوازن")},
                {Orchestrator.MODE_DEEP, AppLocale.t(act, "✦ Deep", "✦ عميق")}
        };
        final TextView[] pills = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            final String mKey = modes[i][0];
            TextView p = new TextView(act);
            p.setText(modes[i][1]);
            p.setTextSize(11.5f);
            p.setGravity(Gravity.CENTER);
            boolean active = mKey.equals(curMode);
            styleSegPill(act, p, active, acc, s2, border, text, dim, st);
            p.setOnClickListener(v -> {
                Orchestrator.setMode(act, mKey);
                for (int k = 0; k < 3; k++) {
                    styleSegPill(act, pills[k], k == idx, acc, s2, border, text, dim, st);
                }
                if (cb != null) cb.onModeChanged(mKey);
                Toast.makeText(act, "Mode: " + modes[idx][1], Toast.LENGTH_SHORT).show();
            });
            pills[i] = p;
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(act, 34), 1f);
            if (i > 0) plp.leftMargin = dp(act, 6);
            seg.addView(p, plp);
        }
        secMode.addView(seg);
        secMode.addView(divider(act, border));

        LinearLayout apprRow = new LinearLayout(act);
        apprRow.setOrientation(LinearLayout.HORIZONTAL);
        apprRow.setGravity(Gravity.CENTER_VERTICAL);
        apprRow.setPadding(dp(act, 12), dp(act, 8), dp(act, 12), dp(act, 8));
        LinearLayout apprTxt = new LinearLayout(act);
        apprTxt.setOrientation(LinearLayout.VERTICAL);
        TextView at1 = new TextView(act);
        at1.setText(AppLocale.t(act, "Auto-approve safe actions", "موافقة تلقائية للإجراءات الآمنة"));
        at1.setTextColor(text);
        at1.setTextSize(12.5f);
        apprTxt.addView(at1);
        TextView at2 = new TextView(act);
        at2.setText(AppLocale.t(act, "Destructive actions ALWAYS show Approve/Deny card", "الإجراءات الحساسة تطلب تأكيدًا دائمًا"));
        at2.setTextColor(dim);
        at2.setTextSize(10f);
        apprTxt.addView(at2);
        apprRow.addView(apprTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        GlowSwitch sw = new GlowSwitch(act);
        sw.setChecked("1".equals(Stores.setting(act, "auto_approve")));
        sw.setContentDescription(AppLocale.t(act, "Auto-approve commands", "الموافقة التلقائية على الأوامر"));
        sw.setOnChangeListener((b, ch) -> Stores.setSetting(act, "auto_approve", ch ? "1" : "0"));
        apprRow.addView(sw);
        secMode.addView(apprRow);
        body.addView(secMode);

        // Section 4: Session & OTA Updates
        body.addView(sectionHeader(act, AppLocale.t(act, "SESSION & SOFTWARE UPDATE", "الجلسة وتحديث التطبيق"), faint));
        LinearLayout secSys = cardBox(act, bgDeep, border, st);
        String updSub = (availableUpdate != null && Updater.isNewer(act, availableUpdate))
                ? AppLocale.t(act, "Update ready: v" + availableUpdate.versionName + " · tap to install",
                        "تحديث جاهز: v" + availableUpdate.versionName + " · اضغط للتثبيت")
                : AppLocale.t(act, "Current v" + Updater.currentVersionName(act) + " · GitHub Releases OTA",
                        "الإصدار الحالي v" + Updater.currentVersionName(act) + " · تحديث داخلي عبر GitHub");
        secSys.addView(menuRow(act, "🔄",
                AppLocale.t(act, "Software Update", "تحديث التطبيق"),
                updSub, "Update", text,
                (availableUpdate != null && Updater.isNewer(act, availableUpdate)) ? acc : dim,
                ok, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, UpdateActivity.class));
                }));
        secSys.addView(divider(act, border));
        secSys.addView(menuRow(act, "💾",
                AppLocale.t(act, "Save Conversation", "حفظ المحادثة"),
                AppLocale.t(act, "Persist to encrypted local history", "حفظ في السجل المحلي المشفّر"),
                "Save session", text, dim, dim, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onSaveSession();
                }));
        secSys.addView(divider(act, border));
        secSys.addView(menuRow(act, "📤",
                AppLocale.t(act, "Export Markdown", "تصدير Markdown"),
                AppLocale.t(act, "Share or copy entire thread", "مشاركة أو نسخ المحادثة كاملة"),
                "Export chat", text, dim, dim, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onExportChat();
                }));
        secSys.addView(divider(act, border));
        secSys.addView(menuRow(act, "🗑",
                AppLocale.t(act, "Clear Current Chat", "مسح المحادثة الحالية"),
                AppLocale.t(act, "Start fresh without losing saved history", "بدء محادثة جديدة دون فقدان المحفوظات"),
                "Clear chat", danger, dim, danger, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onClearChat();
                }));
        body.addView(secSys);

        // Quiet read-only background core footer
        TextView bgFoot = new TextView(act);
        bgFoot.setText("● Background: " + HeroesBackgroundEngine.statusSummary()
                + "\n© 2026 HEROESGPT · All rights reserved");
        bgFoot.setTextColor(faint);
        bgFoot.setTextSize(9.5f);
        bgFoot.setTypeface(BuddyTheme.mono(act));
        bgFoot.setGravity(Gravity.CENTER);
        bgFoot.setPadding(dp(act, 8), dp(act, 12), dp(act, 8), dp(act, 4));
        body.addView(bgFoot);

        int maxH = (int) (act.getResources().getDisplayMetrics().heightPixels * 0.78f);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxH));

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            Glass.applyWindow(w, act, 0.5f, 22);
            w.setGravity(Gravity.BOTTOM);
            int width = Math.min(act.getResources().getDisplayMetrics().widthPixels - dp(act, 12),
                    dp(act, 460));
            w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.y = dp(act, 8);
            lp.dimAmount = 0.62f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        dialog.show();

        // Smooth 60fps entrance
        root.setTranslationY(dp(act, 42));
        root.setAlpha(0f);
        root.animate().translationY(0f).alpha(1f).setDuration(240L)
                .setInterpolator(new DecelerateInterpolator(2.0f)).start();
    }

    private static void styleSegPill(Activity act, TextView tv, boolean active, int acc, int s2,
                                     int border, int text, int dim, int st) {
        tv.setTextColor(active ? Color.WHITE : dim);
        tv.setTypeface(BuddyTheme.sans(act), active ? Typeface.BOLD : Typeface.NORMAL);
        tv.setBackground(active
                ? BuddyTheme.round(acc, 0, dp(act, 10), 0)
                : BuddyTheme.round(s2, border, dp(act, 10), st));
    }

    private static View quickTile(Activity act, String icon, String title, String sub,
                                  int tint, int fill, int strokeCol, int text, int subCol,
                                  int st, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(act, 6), dp(act, 9), dp(act, 6), dp(act, 9));
        box.setBackground(BuddyTheme.round(fill, strokeCol, dp(act, 14), st));
        box.setContentDescription(title);

        TextView ic = new TextView(act);
        ic.setText(icon);
        ic.setTextSize(16f);
        ic.setTextColor(tint);
        ic.setGravity(Gravity.CENTER);
        box.addView(ic);

        TextView t = new TextView(act);
        t.setText(title);
        t.setTextColor(text);
        t.setTextSize(11.5f);
        t.setTypeface(BuddyTheme.sansBold(act), Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        box.addView(t);

        TextView s = new TextView(act);
        s.setText(sub);
        s.setTextColor(subCol);
        s.setTextSize(9.5f);
        s.setGravity(Gravity.CENTER);
        box.addView(s);

        box.setOnClickListener(click);
        BuddyTheme.attachBounce(box);
        box.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return box;
    }

    private static View menuRow(Activity act, String icon, String title, String subtitle,
                                String contentDesc, int titleCol, int subCol, int iconTint,
                                View.OnClickListener click) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 10));
        row.setContentDescription(contentDesc);

        TextView ic = new TextView(act);
        ic.setText(icon);
        ic.setTextSize(15f);
        ic.setTextColor(iconTint);
        ic.setGravity(Gravity.CENTER);
        row.addView(ic, new LinearLayout.LayoutParams(dp(act, 28), dp(act, 28)));

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(act, 10), 0, dp(act, 6), 0);
        TextView tv = new TextView(act);
        tv.setText(title);
        tv.setTextColor(titleCol);
        tv.setTextSize(13f);
        tv.setTypeface(BuddyTheme.sansBold(act), Typeface.BOLD);
        col.addView(tv);

        TextView sv = new TextView(act);
        sv.setText(subtitle);
        sv.setTextColor(subCol);
        sv.setTextSize(10.5f);
        col.addView(sv);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView chev = new TextView(act);
        chev.setText("›");
        chev.setTextColor(subCol);
        chev.setTextSize(17f);
        row.addView(chev);

        row.setOnClickListener(click);
        BuddyTheme.attachBounce(row);
        return row;
    }

    /** v54 (Buddy parity): per-app Trust/Smart/Hard permission manager. */
    private static void showAppTrustManager(Activity act) {
        try {
            android.app.Dialog d = new android.app.Dialog(act);
            d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
            LinearLayout box = new LinearLayout(act);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(ThemeWrapper.panelPx(act, dp(act, 20), false));
            box.setPadding(dp(act, 14), dp(act, 12), dp(act, 14), dp(act, 12));

            TextView title = new TextView(act);
            title.setText(AppLocale.t(act, "📱 App permissions", "📱 أذونات التطبيقات"));
            title.setTextColor(BuddyTheme.text(act));
            title.setTextSize(16f);
            title.setTypeface(BuddyTheme.sansBold(act), android.graphics.Typeface.BOLD);
            box.addView(title);

            TextView hint = new TextView(act);
            hint.setText(AppLocale.t(act,
                    "Tap an app to cycle: Trust (never asks) → Smart (asks for risky actions) → Hard (asks every step).",
                    "اضغط على أي تطبيق للتبديل: ثقة (لا يسأل أبدًا) ← ذكي (يسأل عند الحساس فقط) ← صارم (يسأل عند كل خطوة)."));
            hint.setTextColor(BuddyTheme.textDim(act));
            hint.setTextSize(11.5f);
            hint.setPadding(0, dp(act, 6), 0, dp(act, 8));
            box.addView(hint);

            android.widget.ScrollView sc = new android.widget.ScrollView(act);
            LinearLayout list = new LinearLayout(act);
            list.setOrientation(LinearLayout.VERTICAL);
            org.json.JSONArray apps = AppTrustPolicy.knownApps(act);
            boolean any = false;
            for (int i = 0; i < apps.length(); i++) {
                org.json.JSONObject o = apps.optJSONObject(i);
                if (o == null) continue;
                any = true;
                final String pkg = o.optString("package", "");
                TextView row = new TextView(act);
                row.setText(pkg + "\n" + AppTrustPolicy.modeLabel(act, pkg));
                row.setTextColor(BuddyTheme.text(act));
                row.setTextSize(12f);
                row.setPadding(dp(act, 10), dp(act, 8), dp(act, 10), dp(act, 8));
                row.setBackground(BuddyTheme.round(BuddyTheme.surface2(act),
                        BuddyTheme.border(act), dp(act, 12), dp(act, 1)));
                row.setOnClickListener(v -> {
                    AppTrustPolicy.cycle(act, pkg);
                    row.setText(pkg + "\n" + AppTrustPolicy.modeLabel(act, pkg));
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(act, 6);
                list.addView(row, lp);
            }
            if (!any) {
                TextView empty = new TextView(act);
                empty.setText(AppLocale.t(act,
                        "No apps yet — policies appear here after an agent first controls an app.",
                        "لا توجد تطبيقات بعد — تظهر السياسات هنا بعد أول تحكّم من الوكيل بتطبيق."));
                empty.setTextColor(BuddyTheme.textFaint(act));
                empty.setTextSize(12f);
                list.addView(empty);
            }
            sc.addView(list);

            TextView close = new TextView(act);
            close.setText(AppLocale.t(act, "Done", "تم"));
            close.setTextColor(BuddyTheme.accent(act));
            close.setTypeface(BuddyTheme.sansBold(act), android.graphics.Typeface.BOLD);
            close.setGravity(android.view.Gravity.CENTER);
            close.setPadding(0, dp(act, 10), 0, 0);
            close.setOnClickListener(v -> d.dismiss());
            box.addView(sc, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            box.addView(close);
            d.setContentView(box, new ViewGroup.LayoutParams(dp(act, 320), dp(act, 380)));
            d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            d.show();
        } catch (Throwable ignored) { }
    }

    /** v54 (Buddy parity): install on-phone CLI agents inside the PRoot Linux. */
    private static void showLinuxAgentsInstaller(Activity act) {
        try {
            android.app.Dialog d = new android.app.Dialog(act);
            d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
            LinearLayout box = new LinearLayout(act);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(ThemeWrapper.panelPx(act, dp(act, 20), false));
            box.setPadding(dp(act, 14), dp(act, 12), dp(act, 14), dp(act, 12));

            TextView title = new TextView(act);
            title.setText(AppLocale.t(act, "🐧 Linux agents", "🐧 وكلاء لينكس"));
            title.setTextColor(BuddyTheme.text(act));
            title.setTextSize(16f);
            title.setTypeface(BuddyTheme.sansBold(act), android.graphics.Typeface.BOLD);
            box.addView(title);

            TextView hint = new TextView(act);
            hint.setText(AppLocale.t(act,
                    "Installs inside the PRoot Linux (first run downloads Alpine). Agents sign in with your own plans, and every run streams live into the chat via buddy-run.",
                    "التثبيت داخل لينكس PRoot (أول تشغيل ينزّل Alpine). تسجيل الدخول بخططك الخاصة، وكل تشغيل يبثّ حيًا في المحادثة عبر buddy-run."));
            hint.setTextColor(BuddyTheme.textDim(act));
            hint.setTextSize(11.5f);
            hint.setPadding(0, dp(act, 6), 0, dp(act, 8));
            box.addView(hint);

            LinearLayout statusBox = new LinearLayout(act);
            statusBox.setOrientation(LinearLayout.VERTICAL);
            box.addView(statusBox);

            TextView go = new TextView(act);
            go.setText(AppLocale.t(act, "⬇️ Install all agents", "⬇️ تثبيت جميع الوكلاء"));
            go.setTextColor(0xFFFFFFFF);
            go.setTypeface(BuddyTheme.sansBold(act), android.graphics.Typeface.BOLD);
            go.setGravity(android.view.Gravity.CENTER);
            go.setPadding(0, dp(act, 12), 0, dp(act, 4));
            go.setOnClickListener(v -> {
                go.setText(AppLocale.t(act, "⏳ Installing… (2–10 min)", "⏳ جارٍ التثبيت… (2–10 دقائق)"));
                go.setEnabled(false);
                TextView log = new TextView(act);
                log.setTextColor(BuddyTheme.textFaint(act));
                log.setTypeface(BuddyTheme.mono(act));
                log.setTextSize(9.5f);
                statusBox.addView(log);
                new Thread(() -> {
                    LinuxSandbox.Output out = line -> {
                        if (line == null) return;
                        act.runOnUiThread(() -> {
                            if (log.length() > 4000) log.setText("");
                            log.append(line + "\n");
                        });
                    };
                    LinuxSandbox.Exec e = LinuxSandbox.runScript(act,
                            "heroes-agents-install 2>&1; echo EXIT=$?",
                            null, null, 15L * 60_000, out, null);
                    String tail = e.setupError != null ? e.setupError
                            : (e.exitCode == 0 ? "✓ All agents ready" : "exit=" + e.exitCode);
                    act.runOnUiThread(() -> {
                        go.setText(tail);
                        try { BuddyDb.get(act).logAction("linux_agents", "install agents", e.exitCode == 0); } catch (Throwable ignored) { }
                    });
                }, "heroes-agents-install").start();
            });
            box.addView(go);
            d.setContentView(box, new ViewGroup.LayoutParams(dp(act, 320), dp(act, 300)));
            d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            d.show();
        } catch (Throwable ignored) { }
    }

    private static TextView sectionHeader(Activity act, String text, int color) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(9.8f);
        tv.setLetterSpacing(0.11f);
        tv.setTypeface(BuddyTheme.mono(act), Typeface.BOLD);
        tv.setPadding(dp(act, 6), dp(act, 12), dp(act, 6), dp(act, 5));
        return tv;
    }

    private static LinearLayout cardBox(Activity act, int fill, int border, int st) {
        LinearLayout ll = new LinearLayout(act);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setBackground(BuddyTheme.round(fill, border, dp(act, 16), st));
        return ll;
    }

    private static View divider(Activity act, int border) {
        View v = new View(act);
        v.setBackgroundColor(BuddyTheme.withAlpha(border, 120));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 1));
        lp.leftMargin = dp(act, 48);
        v.setLayoutParams(lp);
        return v;
    }

    private static View hGap(Activity act, int dpVal) {
        View v = new View(act);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(act, dpVal), 1));
        return v;
    }

    private static int dp(Activity a, float v) {
        return BuddyTheme.dp(a, v);
    }
}
