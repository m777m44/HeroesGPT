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
 * HEROESGPT v14 — Unified All-Models Picker Sheet (opened from the compact button next to "+").
 * <p>
 * Combines:
 * - NEXUS AUTO smart routing
 * - All saved user / keys.json providers ({@link Stores#providers(android.content.Context)})
 * - Full {@link NexusCatalog} free, coding, reasoning, OpenCode Zen, Cloudflare, Puter & local models
 * with instant search and category filter pills, designed comfortably for small 320dp screens.
 * <p>
 * © 2026 HEROESGPT. All rights reserved.
 */
public final class ModelPickerSheet {

    public interface OnSelected {
        void onProviderSelected(String providerId, String displayLabel);
    }

    private static final class Row {
        String providerId;      // non-null for Auto or saved Provider
        NexusModel nexusModel;  // non-null for NexusCatalog model
        String title;
        String subtitle;
        String tag;
        boolean keyless;
        boolean coding;
        boolean reasoning;
        boolean local;
        boolean saved;
    }

    private ModelPickerSheet() {}

    public static void show(Activity activity, String activeProviderId, OnSelected listener) {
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
        int st = BuddyTheme.dp(activity, 1);

        // Build unified model list
        final List<Row> all = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();

        Row auto = new Row();
        auto.providerId = "auto";
        auto.title = "NEXUS AUTO";
        auto.subtitle = "توجيه ذكي تلقائي لأفضل موديل متاح بدون مفتاح";
        auto.tag = "AUTO";
        auto.keyless = true;
        auto.saved = true;
        all.add(auto);
        seenIds.add("auto");

        for (Provider p : Stores.providers(activity)) {
            if (p == null) continue;
            Row r = new Row();
            r.providerId = p.id;
            r.title = (p.model == null || p.model.trim().isEmpty()) ? p.name : p.model.trim();
            boolean hasKey = p.key != null && !p.key.trim().isEmpty();
            r.subtitle = p.name + (p.noKeyNeeded ? " · مجاني" : (hasKey ? " · مفتاح جاهز ✓" : " · يحتاج مفتاح"));
            r.tag = p.noKeyNeeded ? "FREE" : (hasKey ? "KEY ✓" : "KEY");
            r.keyless = p.noKeyNeeded || hasKey;
            r.local = p.base != null && (p.base.contains("127.0.0.1") || p.base.contains("localhost"));
            r.saved = true;
            String low = (r.title + " " + p.name).toLowerCase(Locale.US);
            r.coding = low.contains("coder") || low.contains("code") || low.contains("sonnet") || low.contains("deepseek");
            r.reasoning = low.contains("r1") || low.contains("think") || low.contains("reason") || low.contains("o3") || low.contains("o1");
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

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(BuddyTheme.round(bg, border, dp(activity, 20), st));
        root.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 12));

        // Handle pill
        View handle = new View(activity);
        handle.setBackground(BuddyTheme.round(border, 0, dp(activity, 99), 0));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(activity, 8);
        root.addView(handle, hlp);

        // Header
        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView h1 = new TextView(activity);
        h1.setText("🤖 اختيار الموديل (" + all.size() + ")");
        h1.setTextColor(text);
        h1.setTextSize(14.5f);
        h1.setTypeface(BuddyTheme.sans(activity), Typeface.BOLD);
        head.addView(h1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView openNexus = new TextView(activity);
        openNexus.setText("NEXUS ↗");
        openNexus.setTextColor(acc);
        openNexus.setTextSize(10.5f);
        openNexus.setTypeface(BuddyTheme.mono(activity), Typeface.BOLD);
        openNexus.setPadding(dp(activity, 9), dp(activity, 5), dp(activity, 9), dp(activity, 5));
        openNexus.setBackground(BuddyTheme.round(s2, BuddyTheme.withAlpha(acc, 110), dp(activity, 99), st));
        openNexus.setOnClickListener(v -> {
            dialog.dismiss();
            activity.startActivity(new Intent(activity, NexusActivity.class));
        });
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.setMarginEnd(dp(activity, 6));
        head.addView(openNexus, nlp);

        TextView closeX = new TextView(activity);
        closeX.setText("✕");
        closeX.setTextColor(text);
        closeX.setTextSize(13.5f);
        closeX.setGravity(Gravity.CENTER);
        closeX.setBackground(BuddyTheme.round(s2, border, dp(activity, 99), st));
        closeX.setOnClickListener(v -> dialog.dismiss());
        head.addView(closeX, new LinearLayout.LayoutParams(dp(activity, 30), dp(activity, 30)));
        root.addView(head);

        // Search Box
        EditText search = new EditText(activity);
        search.setHint("ابحث عن موديل… (deepseek, claude, gemini, kilo, qwen)");
        search.setTextColor(text);
        search.setHintTextColor(faint);
        search.setTextSize(12f);
        search.setSingleLine(true);
        search.setBackground(BuddyTheme.round(bgDeep, border, dp(activity, 12), st));
        search.setPadding(dp(activity, 11), dp(activity, 8), dp(activity, 11), dp(activity, 8));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(activity, 8);
        slp.bottomMargin = dp(activity, 7);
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
        flp.bottomMargin = dp(activity, 7);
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
                row.setPadding(dp(activity, 11), dp(activity, 9), dp(activity, 11), dp(activity, 9));

                boolean isSel = r.providerId != null && r.providerId.equals(activeProviderId);
                if (isSel) row.setBackgroundColor(BuddyTheme.withAlpha(acc, 28));

                LinearLayout col = new LinearLayout(activity);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView t = new TextView(activity);
                t.setText(r.title);
                t.setTextColor(isSel ? acc : text);
                t.setTextSize(12.5f);
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setTypeface(BuddyTheme.mono(activity), isSel ? Typeface.BOLD : Typeface.NORMAL);
                TextView s = new TextView(activity);
                s.setText(r.subtitle);
                s.setTextColor(dim);
                s.setTextSize(10.5f);
                s.setSingleLine(true);
                s.setEllipsize(android.text.TextUtils.TruncateAt.END);
                col.addView(t);
                col.addView(s);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView tag = new TextView(activity);
                tag.setText(isSel ? "✓" : r.tag);
                tag.setTextColor(isSel ? Color.WHITE : (r.keyless ? ok : dim));
                tag.setTextSize(9.5f);
                tag.setTypeface(BuddyTheme.mono(activity), Typeface.BOLD);
                tag.setPadding(dp(activity, 7), dp(activity, 3), dp(activity, 7), dp(activity, 3));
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
                {"free", "مجاني ✓"},
                {"code", "برمجة"},
                {"reason", "تفكير"},
                {"saved", "مزوّدوك"},
                {"local", "محلي"}
        };
        final Runnable[] renderPills = {null};
        renderPills[0] = () -> {
            fRow.removeAllViews();
            for (int i = 0; i < filters.length; i++) {
                final String fid = filters[i][0];
                boolean sel = fid.equals(activeFilter[0]);
                TextView p = new TextView(activity);
                p.setText(filters[i][1]);
                p.setTextSize(10.5f);
                p.setTextColor(sel ? Color.WHITE : dim);
                p.setTypeface(BuddyTheme.sans(activity), sel ? Typeface.BOLD : Typeface.NORMAL);
                p.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
                p.setBackground(sel
                        ? BuddyTheme.gradientRound(acc, acc2, 0, dp(activity, 99), 0)
                        : BuddyTheme.round(s2, border, dp(activity, 99), st));
                p.setOnClickListener(v -> {
                    activeFilter[0] = fid;
                    renderPills[0].run();
                    applyFilter.run();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 26));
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
            String chosenId;
            String label;
            if (r.nexusModel != null) {
                Provider activated = NexusCatalog.activate(activity, r.nexusModel);
                chosenId = activated != null ? activated.id : "auto";
                label = r.nexusModel.id;
                Toast.makeText(activity, "تم تفعيل: " + label, Toast.LENGTH_SHORT).show();
            } else {
                chosenId = r.providerId;
                label = "auto".equals(chosenId) ? "NEXUS AUTO" : r.title;
            }
            Stores.setSetting(activity, "selected_provider", chosenId);
            if (listener != null) listener.onProviderSelected(chosenId, label);
            dialog.dismiss();
        });

        int listH = Math.max(dp(activity, 200),
                (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.48f));
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, listH));

        // Bottom keys shortcut + copyright
        LinearLayout foot = new LinearLayout(activity);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(activity, 2), dp(activity, 8), dp(activity, 2), 0);
        TextView keysLink = new TextView(activity);
        keysLink.setText("🔑 مفاتيح API (keys.json)");
        keysLink.setTextColor(dim);
        keysLink.setTextSize(10.5f);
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

    private static int dp(Activity a, float v) {
        return BuddyTheme.dp(a, v);
    }
}
