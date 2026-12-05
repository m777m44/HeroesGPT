package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** NEXUS Models — مركز كل النماذج المجانية والمصادر المتصلة. */
public class NexusActivity extends Activity {

    private final List<NexusModel> all = new ArrayList<>();
    private final List<NexusModel> shown = new ArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private ModelAdapter adapter;
    private EditText search;
    private TextView stats;
    private TextView status;
    private String filter = "all";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        NexusCatalog.ensureCoreProviders(this);
        build();
        all.clear();
        all.addAll(NexusCatalog.load(this));
        applyFilter();
        refresh(false);
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NexusUi.BG);
        setContentView(root);

        LinearLayout header = NexusUi.row(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(NexusUi.dp(this, 10), NexusUi.dp(this, 10),
                NexusUi.dp(this, 16), NexusUi.dp(this, 8));
        root.addView(header, NexusUi.matchWrap(this));
        header.addView(NexusUi.backButton(this));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(NexusUi.dp(this, 4), 0, 0, 0);
        header.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        titles.addView(NexusUi.text(this, "NEXUS // MODELS", 19, NexusUi.TEXT, true));
        TextView sub = NexusUi.text(this, "MODEL FABRIC · ONE INTELLIGENCE LAYER", 9.5f,
                NexusUi.CYAN, true);
        sub.setLetterSpacing(0.12f);
        titles.addView(sub);

        TextView refresh = NexusUi.text(this, "↻", 25, NexusUi.TEXT, false);
        refresh.setGravity(Gravity.CENTER);
        refresh.setContentDescription("Refresh model catalog");
        refresh.setOnClickListener(v -> refresh(true));
        header.addView(refresh, new LinearLayout.LayoutParams(
                NexusUi.dp(this, 46), NexusUi.dp(this, 46)));

        ScrollView top = new ScrollView(this);
        top.setFillViewport(false);
        top.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(NexusUi.dp(this, 14), 0, NexusUi.dp(this, 14), NexusUi.dp(this, 8));
        top.addView(content);
        root.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.52f));

        FrameLayout hero = new FrameLayout(this);
        hero.setBackground(NexusUi.gradient(0xFF122A49, 0xFF271B4D, 26, this));
        hero.setPadding(NexusUi.dp(this, 20), NexusUi.dp(this, 20),
                NexusUi.dp(this, 20), NexusUi.dp(this, 20));
        content.addView(hero, NexusUi.matchWrap(this));

        LinearLayout heroContent = new LinearLayout(this);
        heroContent.setOrientation(LinearLayout.VERTICAL);
        hero.addView(heroContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView eyebrow = NexusUi.text(this, "HEROESGPT · INTELLIGENCE FABRIC", 10,
                NexusUi.CYAN, true);
        eyebrow.setLetterSpacing(0.13f);
        heroContent.addView(eyebrow);
        TextView headline = NexusUi.text(this, "Every mind.\nOne command center.", 27,
                NexusUi.TEXT, true);
        headline.setPadding(0, NexusUi.dp(this, 9), 0, NexusUi.dp(this, 8));
        heroContent.addView(headline);
        TextView body = NexusUi.text(this,
                "Keyless cloud models, official Puter access, AndroidHarness routing and on-device research — curated into one fast surface.",
                12.5f, NexusUi.MUTED, false);
        heroContent.addView(body);
        stats = NexusUi.text(this, "", 11, NexusUi.MINT, true);
        stats.setPadding(0, NexusUi.dp(this, 13), 0, 0);
        heroContent.addView(stats);

        search = new EditText(this);
        search.setHint("Search model, provider or capability…");
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(NexusUi.TEXT);
        search.setHintTextColor(NexusUi.FAINT);
        search.setPadding(NexusUi.dp(this, 16), NexusUi.dp(this, 13),
                NexusUi.dp(this, 16), NexusUi.dp(this, 13));
        search.setBackground(NexusUi.rounded(NexusUi.SURFACE, 16, this,
                NexusUi.STROKE, 1));
        NexusUi.margins(search, this, 0, 14, 0, 4);
        content.addView(search, NexusUi.matchWrap(this));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { applyFilter(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        HorizontalScrollView chipsScroll = new HorizontalScrollView(this);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = NexusUi.row(this);
        chips.setPadding(0, NexusUi.dp(this, 8), 0, NexusUi.dp(this, 6));
        chipsScroll.addView(chips);
        content.addView(chipsScroll, NexusUi.matchWrap(this));
        addChip(chips, "all", "ALL");
        addChip(chips, "reasoning", "REASONING");
        addChip(chips, "coding", "CODING");
        addChip(chips, "vision", "VISION");
        addChip(chips, "tools", "TOOLS");
        addChip(chips, "puter", "PUTER");

        status = NexusUi.text(this, "Ready", 10.5f, NexusUi.FAINT, false);
        status.setPadding(NexusUi.dp(this, 4), NexusUi.dp(this, 2),
                NexusUi.dp(this, 4), NexusUi.dp(this, 4));
        content.addView(status);

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setSelector(android.R.color.transparent);
        list.setVerticalScrollBarEnabled(false);
        list.setPadding(NexusUi.dp(this, 14), 0, NexusUi.dp(this, 14), NexusUi.dp(this, 20));
        list.setClipToPadding(false);
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.48f));
        adapter = new ModelAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> useModel(shown.get(pos)));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            Utils.copy(this, shown.get(pos).id);
            Toast.makeText(this, "Model ID copied", Toast.LENGTH_SHORT).show();
            return true;
        });
        View empty = NexusUi.text(this, "No models match this filter", 13,
                NexusUi.MUTED, false);
        empty.setPadding(NexusUi.dp(this, 20), NexusUi.dp(this, 30),
                NexusUi.dp(this, 20), NexusUi.dp(this, 30));
        list.setEmptyView(empty);
    }

    private void addChip(LinearLayout parent, String id, String label) {
        TextView chip = NexusUi.text(this, label, 10.5f,
                "all".equals(id) ? NexusUi.BG : NexusUi.MUTED, true);
        chip.setLetterSpacing(0.06f);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(NexusUi.dp(this, 13), NexusUi.dp(this, 8),
                NexusUi.dp(this, 13), NexusUi.dp(this, 8));
        chip.setTag(id);
        chip.setOnClickListener(v -> {
            filter = id;
            for (int i = 0; i < parent.getChildCount(); i++) {
                View child = parent.getChildAt(i);
                boolean selected = child == v;
                child.setBackground(NexusUi.rounded(selected ? NexusUi.CYAN : NexusUi.SURFACE,
                        20, this, selected ? NexusUi.CYAN : NexusUi.STROKE, 1));
                if (child instanceof TextView) {
                    ((TextView) child).setTextColor(selected ? NexusUi.BG : NexusUi.MUTED);
                }
            }
            applyFilter();
        });
        if ("all".equals(id)) {
            chip.setBackground(NexusUi.rounded(NexusUi.CYAN, 20, this,
                    NexusUi.CYAN, 1));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(NexusUi.dp(this, 7));
        parent.addView(chip, lp);
    }

    private void refresh(boolean userRequested) {
        status.setText("Contacting live model catalogs…");
        NexusCatalog.refresh(this, new NexusCatalog.RefreshListener() {
            @Override public void onProgress(String message) { status.setText(message); }
            @Override public void onDone(List<NexusModel> models, String state) {
                if (isFinishing()) return;
                all.clear();
                all.addAll(models);
                applyFilter();
                status.setText(state + " · live catalog cached");
                if (userRequested) Toast.makeText(NexusActivity.this,
                        "NEXUS catalog updated", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void applyFilter() {
        String q = search == null ? "" : search.getText().toString();
        shown.clear();
        shown.addAll(NexusCatalog.filter(all, q, filter));
        if (stats != null) {
            Set<String> providers = new HashSet<>();
            for (NexusModel m : all) providers.add(m.provider);
            stats.setText(all.size() + " MODELS  ·  " + providers.size()
                    + " SOURCES  ·  KEYLESS FIRST");
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        if (status != null && !all.isEmpty() && filter != null) {
            String suffix = shown.size() + " shown · tap USE to activate · long-press to copy ID";
            if (status.getText().toString().startsWith("Contacting")) status.setText(suffix);
            else if (!status.getText().toString().contains("catalog")) status.setText(suffix);
        }
    }

    private void useModel(NexusModel m) {
        if (NexusCatalog.isPuter(m)) {
            Intent i = new Intent(this, PuterActivity.class);
            i.putExtra("model", m.id);
            startActivity(i);
            return;
        }
        NexusCatalog.activate(this, m);
        Toast.makeText(this, "Activated: " + m.id, Toast.LENGTH_SHORT).show();
        Intent i = new Intent(this, ConsoleActivity.class);
        i.putExtra("section", "chat");
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(i);
        finish();
    }

    private void testModel(NexusModel m) {
        if (NexusCatalog.isPuter(m)) { useModel(m); return; }
        AlertDialog progress = new AlertDialog.Builder(this)
                .setTitle("Testing " + m.id)
                .setMessage("Sending a small keyless request…")
                .setNegativeButton(R.string.close, null)
                .show();
        new Thread(() -> {
            try {
                Provider p = m.toProvider();
                if (m.provider.startsWith("Qwen")) p.kind = "qwen_guest";
                String answer = Api.chat(p,
                        "You are a connectivity test. Be concise.",
                        "Reply with NEXUS_OK and your model name.");
                ui.post(() -> {
                    if (isFinishing()) return;
                    progress.setTitle("Connection successful");
                    progress.setMessage(answer);
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (isFinishing()) return;
                    progress.setTitle("Connection failed");
                    progress.setMessage(String.valueOf(e.getMessage()));
                });
            }
        }).start();
    }

    private class ModelAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int position) { return shown.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            NexusModel m = shown.get(position);
            LinearLayout card = NexusUi.card(NexusActivity.this);
            card.setClickable(false);
            LinearLayout.LayoutParams lp = NexusUi.matchWrap(NexusActivity.this);
            lp.setMargins(0, 0, 0, NexusUi.dp(NexusActivity.this, 10));
            card.setLayoutParams(lp);

            LinearLayout top = NexusUi.row(NexusActivity.this);
            card.addView(top, NexusUi.matchWrap(NexusActivity.this));
            LinearLayout identity = new LinearLayout(NexusActivity.this);
            identity.setOrientation(LinearLayout.VERTICAL);
            top.addView(identity, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView name = NexusUi.text(NexusActivity.this, m.id, 15, NexusUi.TEXT, true);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            identity.addView(name);
            TextView provider = NexusUi.text(NexusActivity.this, m.provider, 11,
                    providerColor(m), true);
            provider.setPadding(0, NexusUi.dp(NexusActivity.this, 4), 0, 0);
            identity.addView(provider);

            TextView use = NexusUi.button(NexusActivity.this, "USE", true);
            use.setTextSize(11);
            use.setPadding(NexusUi.dp(NexusActivity.this, 14),
                    NexusUi.dp(NexusActivity.this, 8),
                    NexusUi.dp(NexusActivity.this, 14),
                    NexusUi.dp(NexusActivity.this, 8));
            use.setOnClickListener(v -> useModel(m));
            top.addView(use);

            TextView note = NexusUi.text(NexusActivity.this, m.note, 12, NexusUi.MUTED, false);
            note.setPadding(0, NexusUi.dp(NexusActivity.this, 11), 0,
                    NexusUi.dp(NexusActivity.this, 10));
            card.addView(note);

            LinearLayout badges = NexusUi.row(NexusActivity.this);
            card.addView(badges);
            badges.addView(NexusUi.pill(NexusActivity.this,
                    NexusCatalog.isPuter(m) ? "OFFICIAL" : "KEYLESS",
                    NexusCatalog.isPuter(m) ? NexusUi.GOLD : NexusUi.MINT));
            if (m.reasoning) addBadge(badges, "REASONING", NexusUi.VIOLET);
            if (NexusCatalog.isCoding(m)) addBadge(badges, "CODING", NexusUi.CYAN);
            if (m.vision) addBadge(badges, "VISION", NexusUi.GOLD);
            if (m.tools) addBadge(badges, "TOOLS", NexusUi.MINT);
            if (m.context > 0) {
                addBadge(badges, formatContext(m.context), NexusUi.MUTED);
            }

            if (!NexusCatalog.isPuter(m)) {
                TextView test = NexusUi.text(NexusActivity.this, "TEST CONNECTION  ↗", 10,
                        NexusUi.CYAN, true);
                test.setLetterSpacing(0.06f);
                test.setPadding(0, NexusUi.dp(NexusActivity.this, 13), 0, 0);
                test.setOnClickListener(v -> testModel(m));
                card.addView(test);
            } else {
                TextView test = NexusUi.text(NexusActivity.this,
                        "OPEN SECURE PUTER SESSION  ↗", 10, NexusUi.GOLD, true);
                test.setLetterSpacing(0.06f);
                test.setPadding(0, NexusUi.dp(NexusActivity.this, 13), 0, 0);
                test.setOnClickListener(v -> useModel(m));
                card.addView(test);
            }
            return card;
        }

        private void addBadge(LinearLayout row, String label, int color) {
            TextView p = NexusUi.pill(NexusActivity.this, label, color);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(NexusUi.dp(NexusActivity.this, 5));
            row.addView(p, lp);
        }
    }

    private int providerColor(NexusModel m) {
        if (m.provider.contains("Kilo") || m.provider.contains("Harness")) return NexusUi.CYAN;
        if (m.provider.contains("Puter")) return NexusUi.GOLD;
        if (m.provider.contains("Qwen")) return NexusUi.VIOLET;
        if (m.provider.contains("Pollinations")) return NexusUi.MINT;
        return NexusUi.MUTED;
    }

    private static String formatContext(long n) {
        if (n >= 1000000) return String.format(Locale.US, "%.1fM CTX", n / 1000000.0);
        if (n >= 1000) return Math.round(n / 1000.0) + "K CTX";
        return n + " CTX";
    }
}
