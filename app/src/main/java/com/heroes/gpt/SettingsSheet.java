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
import android.widget.Switch;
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
        root.setBackground(BuddyTheme.round(bg, border, dp(act, 22), st));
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
        TextView h1 = new TextView(act);
        h1.setText("Settings");
        h1.setTextColor(text);
        h1.setTextSize(17.5f);
        h1.setTypeface(BuddyTheme.sansBold(act), Typeface.BOLD);
        titleCol.addView(h1);

        TextView hSub = new TextView(act);
        hSub.setText("v" + Updater.currentVersionName(act) + " · Heroes All");
        hSub.setSingleLine(true);
        hSub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hSub.setTextColor(acc);
        hSub.setTextSize(10.5f);
        hSub.setTypeface(BuddyTheme.mono(act));
        titleCol.addView(hSub);
        head.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Quick + New Chat pill inside header
        TextView newBtn = new TextView(act);
        newBtn.setText("＋ New chat");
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

        quickRow.addView(quickTile(act, "✨", "Themes", "24 styles", acc, s2, border, text, dim, st, v -> {
            dialog.dismiss();
            if (cb != null) cb.onOpenThemes();
        }));
        quickRow.addView(hGap(act, 7));
        quickRow.addView(quickTile(act, "💬", "Bubble", bubOn ? "ON ●" : "Overlay",
                bubOn ? ok : acc2, s2, bubOn ? ok : border, text, bubOn ? ok : dim, st, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onToggleBubble();
                }));
        quickRow.addView(hGap(act, 7));
        quickRow.addView(quickTile(act, "📱", "Control", accOn ? "ON ●" : "Access",
                accOn ? ok : acc, s2, accOn ? ok : border, text, accOn ? ok : dim, st, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, BuddyControlActivity.class));
                }));
        body.addView(quickRow);

        // Section 1: AI, Keys & Search
        int provCount = Stores.providers(act).size();
        body.addView(sectionHeader(act, "AI · KEYS · SEARCH", faint));
        LinearLayout secAi = cardBox(act, bgDeep, border, st);
        secAi.addView(menuRow(act, "🔑", "Keys & Providers",
                provCount + " unified · Pollinations Auto-Routing", "Keys", text, dim, acc, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, ProvidersActivity.class));
                }));
        secAi.addView(divider(act, border));
        secAi.addView(menuRow(act, "⚡", "HEROES Models Catalog",
                "114 models · keyless & flagship", "NEXUS MODELS", text, dim, acc, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, NexusActivity.class));
                }));
        secAi.addView(divider(act, border));
        secAi.addView(menuRow(act, "🔍", "Web Search",
                "9 live search engines", "Search", text, dim, ok, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, SearchActivity.class));
                }));
        secAi.addView(divider(act, border));
        secAi.addView(menuRow(act, "🌐", "Accounts & AI Services",
                "Keyless official sessions", "Accounts & AI services", text, dim, dim, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, ServicesActivity.class));
                }));
        secAi.addView(divider(act, border));
        secAi.addView(menuRow(act, "☁️", "Puter Keyless AI",
                "Official Puter browser runtime", "Puter Keyless AI", text, dim, dim, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, PuterActivity.class));
                }));
        body.addView(secAi);

        // Section 2: GitHub, Build & Developer Studio
        body.addView(sectionHeader(act, "GITHUB · LINUX · STUDIO", faint));
        LinearLayout secDev = cardBox(act, bgDeep, border, st);
        secDev.addView(menuRow(act, "🚀", "GitHub & APK Builder",
                "Fast aapt2+d8 & Gradle cloud builds", "GitHub", text, dim, acc, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onOpenApkBuilder();
                }));
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "🐧", "Linux, MCP & Sketchware",
                "Local agents, Accessibility & .swb export", "Linux Environment", text, dim, ok, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, BuddyControlActivity.class));
                }));
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "🤖", "Cloud CLI Agents (14)",
                "Kilo, Aider, Codex, Claude Code & local MH", "Cloud CLI", text, dim, acc2, v -> {
                    dialog.dismiss();
                    NadirCloudBridge.showCloudAgentsSheet(act, "", "kilo");
                }));
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "✏", "Mahdi Code Editor",
                "Multi-tab · 50 languages · 20 offline tools", "Mahdi Editor", text, dim, acc, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onOpenEditor();
                }));
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "📱", "Interactive App Emulator",
                "Phone bezel · Gamepad · 45+ lang runner", "App Emulator", text, dim, dim, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onOpenEmulator();
                }));
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "🎨", "HEROESGPT Inline Studio",
                "Embedded web IDE workspace", "Inline Studio", text, dim, dim, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onOpenStudio();
                }));
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "📂", "Open File from Phone",
                "Inspect, edit or run any code file", "Open File", text, dim, dim, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onOpenFile();
                }));
        secDev.addView(divider(act, border));
        secDev.addView(menuRow(act, "📦", "Source Vault (130 Repos)",
                "Offline bundled code library", "Source Vault", text, dim, dim, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, RepoLibraryActivity.class));
                }));
        body.addView(secDev);

        // Section 3: Reasoning Mode & Safety Approvals
        body.addView(sectionHeader(act, "REASONING & APPROVALS", faint));
        LinearLayout secMode = cardBox(act, bgDeep, border, st);
        LinearLayout seg = new LinearLayout(act);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        seg.setPadding(dp(act, 8), dp(act, 8), dp(act, 8), dp(act, 8));
        final String curMode = Orchestrator.currentMode(act);
        String[][] modes = {
                {Orchestrator.MODE_FAST, "⚡ Fast"},
                {Orchestrator.MODE_BALANCED, "⚖️ Balanced"},
                {Orchestrator.MODE_DEEP, "✦ Deep"}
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
        at1.setText("Auto-approve safe actions");
        at1.setTextColor(text);
        at1.setTextSize(12.5f);
        apprTxt.addView(at1);
        TextView at2 = new TextView(act);
        at2.setText("Destructive actions ALWAYS show Approve/Deny card");
        at2.setTextColor(dim);
        at2.setTextSize(10f);
        apprTxt.addView(at2);
        apprRow.addView(apprTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(act);
        sw.setChecked("1".equals(Stores.setting(act, "auto_approve")));
        sw.setOnCheckedChangeListener((b, ch) -> Stores.setSetting(act, "auto_approve", ch ? "1" : "0"));
        apprRow.addView(sw);
        secMode.addView(apprRow);
        body.addView(secMode);

        // Section 4: Session & OTA Updates
        body.addView(sectionHeader(act, "SESSION & SOFTWARE UPDATE", faint));
        LinearLayout secSys = cardBox(act, bgDeep, border, st);
        String updSub = (availableUpdate != null && Updater.isNewer(act, availableUpdate))
                ? ("Update ready: v" + availableUpdate.versionName + " · tap to install")
                : ("Current v" + Updater.currentVersionName(act) + " · GitHub Releases OTA");
        secSys.addView(menuRow(act, "🔄", "Software Update",
                updSub, "Update", text,
                (availableUpdate != null && Updater.isNewer(act, availableUpdate)) ? acc : dim,
                ok, v -> {
                    dialog.dismiss();
                    act.startActivity(new Intent(act, UpdateActivity.class));
                }));
        secSys.addView(divider(act, border));
        secSys.addView(menuRow(act, "💾", "Save Conversation",
                "Persist to encrypted local history", "Save session", text, dim, dim, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onSaveSession();
                }));
        secSys.addView(divider(act, border));
        secSys.addView(menuRow(act, "📤", "Export Markdown",
                "Share or copy entire thread", "Export chat", text, dim, dim, v -> {
                    dialog.dismiss();
                    if (cb != null) cb.onExportChat();
                }));
        secSys.addView(divider(act, border));
        secSys.addView(menuRow(act, "🗑", "Clear Current Chat",
                "Start fresh without losing saved history", "Clear chat", danger, dim, danger, v -> {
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
