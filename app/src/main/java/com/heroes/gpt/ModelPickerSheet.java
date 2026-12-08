package com.heroes.gpt;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * HEROESGPT v15.0 — Unified "HEROES AGENTS" All-in-One Hub & Model Picker.
 *
 * Opened from the compact button at the bottom-left beside "+". Unifies:
 *  - HEROES AGENTS flagship all-in-one entity (collaborative multi-agent relay on rate limits:
 *    Cloud/Kilo -> Nemotron 550B -> GLM -> DeepSeek -> Qwen -> ERNIE -> Pollinations -> LLM7,
 *    with automatic code upgrade, WebView/multi-lang test, auto-repair & Gauntlet quality score!)
 *  - Integrated OMEGA internal auto-tools status
 *  - Direct 1-tap Workspace Dock uniting HEROESGPT Studio, Mahdi Editor, Phone Emulator,
 *    HEROES Models, Harness Hub, 14 Cloud/Local CLI Agents, and APK Builder inside ONE interface
 *  - Complete searchable catalog of saved API providers + free keyless models + 14 CLI agents
 *
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class ModelPickerSheet {

    public interface OnSelected {
        void onProviderSelected(String providerId, String displayLabel);
    }

    public interface OnHubAction {
        void onOpenStudio();
        void onOpenEditor();
        void onOpenEmulator();
        void onOpenApkBuilder();
        void onOpenAgentTeam();
        void onImportFile();
    }

    private static final class Row {
        String providerId;                // "auto" (HEROES AGENTS) or saved Provider.id
        NexusModel nexusModel;            // NexusCatalog model
        NadirCloudBridge.AgentEngine cli; // Nadir / MH-Agent CLI agent
        String title;
        String subtitle;
        String tag;
        boolean keyless;
        boolean coding;
        boolean reasoning;
        boolean local;
        boolean saved;
        boolean isCli;
    }

    private ModelPickerSheet() {}

    public static void show(Activity activity, String activeProviderId, OnSelected listener) {
        show(activity, activeProviderId, listener, null);
    }

    public static void show(Activity activity,
                            String activeProviderId,
                            OnSelected listener,
                            OnHubAction hubAction) {
        if (activity == null || activity.isFinishing()) return;

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        int bg = BuddyTheme.surfaceSolid(activity);
        int bgDeep = BuddyTheme.bg(activity);
        int s2 = BuddyTheme.surface2(activity);
        int border = BuddyTheme.border(activity);
        int text = BuddyTheme.text(activity);
        int dim = BuddyTheme.textDim(activity);
        int faint = BuddyTheme.textFaint(activity);
        int acc = BuddyTheme.accent(activity);
        int acc2 = BuddyTheme.accent2(activity);
        int ok = BuddyTheme.ok(activity);
        int st = dp(activity, 1);

        // Build unified list (models + 14 Nadir/MH-Agent CLI engines)
        final List<Row> all = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();

        Row auto = new Row();
        auto.providerId = "auto";
        auto.title = "✦ Heroes All";
        auto.subtitle = "الوكيل الشامل · تبديل وتوزيع تلقائي + فحص + إصلاح + تقييم";
        auto.tag = "ALL-IN-ONE";
        auto.keyless = true;
        auto.coding = true;
        auto.reasoning = true;
        auto.saved = true;
        all.add(auto);
        seenIds.add("auto");

        Set<String> seenGroups = new HashSet<>();
        for (Provider p : Stores.providers(activity)) {
            if (p == null) continue;
            String gk = ProviderLoadBalancer.groupKey(p);
            if (!gk.startsWith("custom:") && !seenGroups.add(gk)) continue;
            Row r = new Row();
            r.providerId = p.id;
            boolean isAutoRoute = p.name != null && p.name.contains("Auto-Routing");
            r.title = isAutoRoute ? p.name
                    : ((p.model == null || p.model.trim().isEmpty()) ? p.name : p.model.trim());
            int kCnt = ProviderLoadBalancer.keyCount(p);
            r.subtitle = ProviderLoadBalancer.statusBadge(p);
            r.tag = isAutoRoute ? "AUTO ↻" : (p.noKeyNeeded ? "FREE" : (kCnt > 0 ? "KEY ✓" : "KEY"));
            r.keyless = p.noKeyNeeded || kCnt > 0;
            r.local = p.base != null && (p.base.contains("127.0.0.1") || p.base.contains("localhost"));
            r.saved = true;
            String low = (r.title + " " + p.name + " " + (p.model == null ? "" : p.model)).toLowerCase(Locale.US);
            r.coding = low.contains("coder") || low.contains("code") || low.contains("sonnet")
                    || low.contains("deepseek") || low.contains("glm") || low.contains("nemotron");
            r.reasoning = low.contains("r1") || low.contains("think") || low.contains("reason")
                    || low.contains("o3") || low.contains("o1") || low.contains("ultra");
            all.add(r);
            seenIds.add(p.id);
        }

        List<NexusModel> catalog = NexusCatalog.load(activity);
        for (NexusModel m : catalog) {
            if (m == null || m.id == null) continue;
            Provider tmp = m.toProvider();
            if (seenIds.contains(tmp.id)) continue;
            Row r = new Row();
            r.nexusModel = m;
            r.title = m.id;
            r.subtitle = m.provider + (m.note != null && !m.note.isEmpty() ? " · " + m.note : "");
            r.keyless = m.keyless;
            r.coding = NexusCatalog.isCoding(m);
            r.reasoning = m.reasoning;
            r.local = NexusCatalog.isLocal(m);
            r.tag = r.local ? "LOCAL" : (m.keyless ? "FREE" : "API");
            all.add(r);
            seenIds.add(tmp.id);
        }

        for (NadirCloudBridge.AgentEngine eng : NadirCloudBridge.ALL_ENGINES) {
            Row r = new Row();
            r.cli = eng;
            r.title = eng.icon + " " + eng.name;
            r.subtitle = eng.role + " · " + eng.license + " (" + eng.defaultModel + ")";
            boolean isCloud = "cloud-cli".equals(eng.runtime);
            r.tag = isCloud ? "CLI ⚡" : "LOCAL";
            r.isCli = true;
            r.coding = true;
            r.keyless = isCloud;
            r.local = !isCloud;
            all.add(r);
        }

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(BuddyTheme.round(bg, border, dp(activity, 20), st));
        root.setPadding(dp(activity, 12), dp(activity, 9), dp(activity, 12), dp(activity, 11));

        // Handle pill
        View handle = new View(activity);
        handle.setBackground(BuddyTheme.round(border, 0, dp(activity, 99), 0));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(activity, 7);
        root.addView(handle, hlp);

        // Header
        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        TextView h1 = new TextView(activity);
        h1.setText("✦ Heroes All (" + all.size() + ")");
        h1.setTextColor(text);
        h1.setTextSize(14f);
        h1.setTypeface(BuddyTheme.sansBold(activity), Typeface.BOLD);
        head.addView(h1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeX = new TextView(activity);
        closeX.setText("✕");
        closeX.setTextColor(text);
        closeX.setTextSize(13f);
        closeX.setGravity(Gravity.CENTER);
        closeX.setBackground(BuddyTheme.round(s2, border, dp(activity, 99), st));
        closeX.setOnClickListener(v -> dialog.dismiss());
        head.addView(closeX, new LinearLayout.LayoutParams(dp(activity, 28), dp(activity, 28)));
        root.addView(head);

        // Featured ALL-IN-ONE HEROES AGENTS Hero Card
        boolean isAutoActive = activeProviderId == null || "auto".equals(activeProviderId);
        LinearLayout heroCard = new LinearLayout(activity);
        heroCard.setOrientation(LinearLayout.VERTICAL);
        heroCard.setPadding(dp(activity, 11), dp(activity, 9), dp(activity, 11), dp(activity, 9));
        heroCard.setBackground(BuddyTheme.round(
                BuddyTheme.withAlpha(acc, isAutoActive ? 34 : 20),
                isAutoActive ? acc : BuddyTheme.withAlpha(acc, 110),
                dp(activity, 14), st));
        heroCard.setContentDescription("NEXUS AUTO"); // CI alias preserved
        LinearLayout.LayoutParams hcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hcLp.topMargin = dp(activity, 6);
        hcLp.bottomMargin = dp(activity, 6);
        heroCard.setLayoutParams(hcLp);

        LinearLayout heroTop = new LinearLayout(activity);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);
        TextView heroTitle = new TextView(activity);
        heroTitle.setText("✦ Heroes All — الكل في واحد");
        heroTitle.setTextColor(text);
        heroTitle.setTextSize(12.5f);
        heroTitle.setTypeface(BuddyTheme.sansBold(activity), Typeface.BOLD);
        heroTop.addView(heroTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView heroBadge = new TextView(activity);
        heroBadge.setText(isAutoActive ? "✓ مفعّل" : "تفعيل");
        heroBadge.setTextColor(Color.WHITE);
        heroBadge.setTextSize(9.5f);
        heroBadge.setTypeface(BuddyTheme.sansBold(activity), Typeface.BOLD);
        heroBadge.setPadding(dp(activity, 8), dp(activity, 3), dp(activity, 8), dp(activity, 3));
        heroBadge.setBackground(BuddyTheme.gradientRound(acc, acc2, 0, dp(activity, 99), 0));
        heroTop.addView(heroBadge);
        heroCard.addView(heroTop);

        TextView heroSub = new TextView(activity);
        heroSub.setText("تعاون تلقائي صامت بين جميع الوكلاء والنماذج · أدوات النظام وHEROES Hub تعمل تلقائيًا في الخلفية · توزيع حمل ذكي وتبديل فوري عند انتهاء اللمت.");
        heroSub.setTextColor(dim);
        heroSub.setTextSize(10f);
        heroSub.setPadding(0, dp(activity, 3), 0, dp(activity, 6));
        heroCard.addView(heroSub);

        heroCard.setOnClickListener(v -> {
            Stores.setSetting(activity, "selected_provider", "auto");
            if (listener != null) listener.onProviderSelected("auto", "Heroes All");
            dialog.dismiss();
        });
        BuddyTheme.attachBounce(heroCard);

        // Unified Studio / Hubs / Editor / Emulator Quick Dock inside HEROES AGENTS!
        HorizontalScrollView dockScroll = new HorizontalScrollView(activity);
        dockScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout dockRow = new LinearLayout(activity);
        dockRow.setOrientation(LinearLayout.HORIZONTAL);
        dockRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        dockRow.addView(hubChip(activity, "🎨 Studio", "HEROESGPT Studio", s2, border, text, st, v -> {
            dialog.dismiss();
            if (hubAction != null) hubAction.onOpenStudio();
        }));
        dockRow.addView(hubGap(activity));
        dockRow.addView(hubChip(activity, "✏ محرر Mahdi", "Mahdi Editor", s2, border, text, st, v -> {
            dialog.dismiss();
            if (hubAction != null) hubAction.onOpenEditor();
        }));
        dockRow.addView(hubGap(activity));
        dockRow.addView(hubChip(activity, "📱 المحاكي", "App Emulator", s2, border, text, st, v -> {
            dialog.dismiss();
            if (hubAction != null) hubAction.onOpenEmulator();
        }));
        dockRow.addView(hubGap(activity));
        dockRow.addView(hubChip(activity, "⚡ النماذج", "NEXUS MODELS", s2, BuddyTheme.withAlpha(acc, 100), acc, st, v -> {
            dialog.dismiss();
            activity.startActivity(new Intent(activity, NexusActivity.class));
        }));
        dockRow.addView(hubGap(activity));
        dockRow.addView(hubChip(activity, "🤖 14 CLI", "Cloud CLI Agents", s2, border, text, st, v -> {
            dialog.dismiss();
            NadirCloudBridge.showCloudAgentsSheet(activity, "", "kilo");
        }));
        dockRow.addView(hubGap(activity));
        dockRow.addView(hubChip(activity, "🦸 10 وكلاء", "Agent Heroes", s2, border, text, st, v -> {
            dialog.dismiss();
            if (hubAction != null) hubAction.onOpenAgentTeam();
            else activity.startActivity(new Intent(activity, AgentHeroesActivity.class));
        }));
        dockRow.addView(hubGap(activity));
        dockRow.addView(hubChip(activity, "🚀 APK", "Build APK", BuddyTheme.withAlpha(ok, 30), BuddyTheme.withAlpha(ok, 120), ok, st, v -> {
            dialog.dismiss();
            if (hubAction != null) hubAction.onOpenApkBuilder();
        }));
        dockRow.addView(hubGap(activity));
        dockRow.addView(hubChip(activity, "📂 فتح ملف", "Open File", s2, border, dim, st, v -> {
            dialog.dismiss();
            if (hubAction != null) hubAction.onImportFile();
        }));
        dockScroll.addView(dockRow);
        heroCard.addView(dockScroll);
        root.addView(heroCard);

        // Search Box
        EditText search = new EditText(activity);
        search.setHint("ابحث عن موديل أو وكيل… (kilo, nemotron, glm, deepseek, claude, aider)");
        search.setTextColor(text);
        search.setHintTextColor(faint);
        search.setTextSize(11.5f);
        search.setSingleLine(true);
        search.setBackground(BuddyTheme.round(bgDeep, border, dp(activity, 12), st));
        search.setPadding(dp(activity, 10), dp(activity, 7), dp(activity, 10), dp(activity, 7));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = dp(activity, 6);
        root.addView(search, slp);

        // Filter Pills
        final String[] activeFilter = {"all"};
        HorizontalScrollView fScroll = new HorizontalScrollView(activity);
        fScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout fRow = new LinearLayout(activity);
        fRow.setOrientation(LinearLayout.HORIZONTAL);
        fScroll.addView(fRow);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.bottomMargin = dp(activity, 6);
        root.addView(fScroll, flp);

        final List<Row> shown = new ArrayList<>();
        ListView list = new ListView(activity);
        list.setDivider(new ColorDrawable(BuddyTheme.withAlpha(border, 90)));
        list.setDividerHeight(dp(activity, 1));
        list.setBackground(BuddyTheme.round(bgDeep, border, dp(activity, 14), st));

        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int pos) { return shown.get(pos); }
            @Override public long getItemId(int pos) { return pos; }

            @Override
            public View getView(int pos, View cv, ViewGroup parent) {
                Row r = shown.get(pos);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));

                boolean isSel = r.providerId != null && r.providerId.equals(activeProviderId);
                if (isSel) row.setBackgroundColor(BuddyTheme.withAlpha(acc, 28));
                if ("auto".equals(r.providerId)) row.setContentDescription("NEXUS AUTO");

                LinearLayout col = new LinearLayout(activity);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView t = new TextView(activity);
                t.setText(r.title);
                t.setTextColor(isSel ? acc : text);
                t.setTextSize(12f);
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setTypeface(r.isCli || "auto".equals(r.providerId)
                        ? BuddyTheme.sansBold(activity) : BuddyTheme.mono(activity),
                        isSel ? Typeface.BOLD : Typeface.NORMAL);
                TextView s = new TextView(activity);
                s.setText(r.subtitle);
                s.setTextColor(dim);
                s.setTextSize(10f);
                s.setSingleLine(true);
                s.setEllipsize(android.text.TextUtils.TruncateAt.END);
                col.addView(t);
                col.addView(s);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView tag = new TextView(activity);
                tag.setText(isSel ? "✓" : r.tag);
                tag.setTextColor(isSel ? Color.WHITE : (r.isCli ? acc : (r.keyless ? ok : dim)));
                tag.setTextSize(9f);
                tag.setTypeface(BuddyTheme.mono(activity), Typeface.BOLD);
                tag.setPadding(dp(activity, 6), dp(activity, 3), dp(activity, 6), dp(activity, 3));
                tag.setBackground(isSel
                        ? BuddyTheme.gradientRound(acc, acc2, 0, dp(activity, 99), 0)
                        : BuddyTheme.round(s2, border, dp(activity, 99), st));
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tlp.setMarginStart(dp(activity, 6));
                row.addView(tag, tlp);
                return row;
            }
        };
        list.setAdapter(adapter);

        Runnable applyFilter = () -> {
            String q = search.getText().toString().trim().toLowerCase(Locale.US);
            String f = activeFilter[0];
            shown.clear();
            for (Row r : all) {
                if ("free".equals(f) && !r.keyless) continue;
                if ("code".equals(f) && !r.coding) continue;
                if ("reason".equals(f) && !r.reasoning) continue;
                if ("cli".equals(f) && !r.isCli) continue;
                if ("saved".equals(f) && !r.saved) continue;
                if ("local".equals(f) && !r.local) continue;
                if (!q.isEmpty()) {
                    String hay = (r.title + " " + r.subtitle + " " + r.tag).toLowerCase(Locale.US);
                    if (!hay.contains(q)) continue;
                }
                shown.add(r);
            }
            adapter.notifyDataSetChanged();
        };

        String[][] filters = {
                {"all", "الكل"},
                {"free", "⚡ مجاني"},
                {"code", "💻 كود"},
                {"reason", "🧠 تفكير"},
                {"cli", "🤖 وكلاء CLI"},
                {"saved", "★ محفوظ"},
                {"local", "🏠 محلي"}
        };
        final Runnable[] renderPills = {null};
        renderPills[0] = () -> {
            fRow.removeAllViews();
            for (int i = 0; i < filters.length; i++) {
                final String fid = filters[i][0];
                boolean sel = fid.equals(activeFilter[0]);
                TextView p = new TextView(activity);
                p.setText(filters[i][1]);
                p.setTextSize(10f);
                p.setTextColor(sel ? Color.WHITE : dim);
                p.setTypeface(BuddyTheme.sans(activity), sel ? Typeface.BOLD : Typeface.NORMAL);
                p.setPadding(dp(activity, 9), dp(activity, 4), dp(activity, 9), dp(activity, 4));
                p.setBackground(sel
                        ? BuddyTheme.gradientRound(acc, acc2, 0, dp(activity, 99), 0)
                        : BuddyTheme.round(s2, border, dp(activity, 99), st));
                p.setOnClickListener(v -> {
                    activeFilter[0] = fid;
                    renderPills[0].run();
                    applyFilter.run();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 25));
                if (i > 0) lp.setMarginStart(dp(activity, 5));
                fRow.addView(p, lp);
            }
        };
        renderPills[0].run();
        applyFilter.run();

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilter.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        list.setOnItemClickListener((parent, view, pos, id) -> {
            if (pos < 0 || pos >= shown.size()) return;
            Row r = shown.get(pos);
            if (r.cli != null) {
                dialog.dismiss();
                NadirCloudBridge.showCloudAgentsSheet(activity, "", r.cli.id);
                return;
            }
            String chosenId;
            String label;
            if (r.nexusModel != null) {
                Provider activated = NexusCatalog.activate(activity, r.nexusModel);
                chosenId = activated != null ? activated.id : "auto";
                label = r.nexusModel.id;
                Toast.makeText(activity, "✓ تم تفعيل: " + label, Toast.LENGTH_SHORT).show();
            } else {
                chosenId = r.providerId;
                label = "auto".equals(chosenId) ? "HEROES AGENTS" : r.title;
            }
            Stores.setSetting(activity, "selected_provider", chosenId);
            if (listener != null) listener.onProviderSelected(chosenId, label);
            dialog.dismiss();
        });

        int listH = Math.max(dp(activity, 170),
                (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.40f));
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, listH));

        // Bottom keys shortcut + OMEGA auto badge + copyright
        LinearLayout foot = new LinearLayout(activity);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(activity, 2), dp(activity, 7), dp(activity, 2), 0);
        TextView keysLink = new TextView(activity);
        keysLink.setText("🔑 مفاتيح API · ⚡ OMEGA مدمج تلقائيًا");
        keysLink.setTextColor(dim);
        keysLink.setTextSize(10f);
        keysLink.setOnClickListener(v -> {
            dialog.dismiss();
            activity.startActivity(new Intent(activity, ProvidersActivity.class));
        });
        foot.addView(keysLink, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cp = new TextView(activity);
        cp.setText("© 2026 HEROESGPT");
        cp.setTextColor(faint);
        cp.setTextSize(9.5f);
        foot.addView(cp);
        root.addView(foot);

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(lp);
        }
        dialog.show();
    }

    private static TextView hubChip(Activity a, String label, String desc,
                                    int fill, int stroke, int txt, int st, View.OnClickListener click) {
        TextView tv = new TextView(a);
        tv.setText(label);
        tv.setContentDescription(desc);
        tv.setTextColor(txt);
        tv.setTextSize(10f);
        tv.setTypeface(BuddyTheme.sansBold(a), Typeface.BOLD);
        tv.setSingleLine(true);
        tv.setPadding(dp(a, 8), dp(a, 4), dp(a, 8), dp(a, 4));
        tv.setBackground(BuddyTheme.round(fill, stroke, dp(a, 99), st));
        tv.setOnClickListener(click);
        BuddyTheme.attachBounce(tv);
        return tv;
    }

    private static View hubGap(Activity a) {
        View v = new View(a);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(a, 5), 1));
        return v;
    }

    private static int dp(Activity a, float v) {
        return BuddyTheme.dp(a, v);
    }
}
