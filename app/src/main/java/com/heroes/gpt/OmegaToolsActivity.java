package com.heroes.gpt;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

/** Searchable, executable catalog of all OMEGA tools. */
public class OmegaToolsActivity extends Activity {
    private final java.util.List<OmegaTools.Tool> shown = new java.util.ArrayList<>();
    private BaseAdapter adapter;
    private TextView count;
    private String repo = "";
    private String query = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String requested = getIntent().getStringExtra("repo");
        if (requested != null) repo = requested;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NexusUi.BG);
        setContentView(root);

        LinearLayout header = NexusUi.row(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(NexusUi.dp(this, 10), NexusUi.dp(this, 10),
                NexusUi.dp(this, 18), NexusUi.dp(this, 6));
        root.addView(header, NexusUi.matchWrap(this));
        header.addView(NexusUi.backButton(this));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(NexusUi.dp(this, 6), 0, 0, 0);
        header.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        titles.addView(NexusUi.text(this, "TOOL FABRIC", 19, NexusUi.TEXT, true));
        count = NexusUi.text(this, "", 10, NexusUi.CYAN, true);
        titles.addView(count);

        EditText search = new EditText(this);
        search.setHint("Search executable tools");
        search.setSingleLine(true);
        search.setTextColor(NexusUi.TEXT);
        search.setHintTextColor(NexusUi.FAINT);
        search.setTextSize(13);
        search.setPadding(NexusUi.dp(this, 14), NexusUi.dp(this, 11),
                NexusUi.dp(this, 14), NexusUi.dp(this, 11));
        search.setBackground(NexusUi.rounded(NexusUi.SURFACE_2, 14, this, NexusUi.STROKE, 1));
        LinearLayout.LayoutParams slp = NexusUi.matchWrap(this);
        slp.setMargins(NexusUi.dp(this, 14), NexusUi.dp(this, 6),
                NexusUi.dp(this, 14), NexusUi.dp(this, 6));
        root.addView(search, slp);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { query = s.toString(); refresh(); }
        });

        HorizontalScrollView filters = new HorizontalScrollView(this);
        filters.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(NexusUi.dp(this, 14), 0, NexusUi.dp(this, 14), NexusUi.dp(this, 7));
        filters.addView(row);
        root.addView(filters, NexusUi.matchWrap(this));
        String[] repos = {"", OmegaTools.ANDROID_HARNESS, OmegaTools.ECHO, OmegaTools.RCLI,
                OmegaTools.THE_HARNESS, OmegaTools.ROVER, OmegaTools.WEKNORA,
                OmegaTools.FINROBOT, OmegaTools.CURSOR_SECURITY, OmegaTools.PHANTOM, OmegaTools.CORE};
        for (String r : repos) {
            TextView chip = NexusUi.pill(this, r.isEmpty() ? "ALL" : r, r.equals(repo)
                    ? NexusUi.CYAN : NexusUi.MUTED);
            chip.setPadding(NexusUi.dp(this, 11), NexusUi.dp(this, 8),
                    NexusUi.dp(this, 11), NexusUi.dp(this, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(NexusUi.dp(this, 6));
            row.addView(chip, lp);
            chip.setOnClickListener(v -> { repo = r; refresh(); rebuildFilters(row, repos); });
        }

        ListView list = new ListView(this);
        list.setDividerHeight(0);
        list.setPadding(NexusUi.dp(this, 14), 0, NexusUi.dp(this, 14), NexusUi.dp(this, 28));
        list.setClipToPadding(false);
        list.setVerticalScrollBarEnabled(false);
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int position) { return shown.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                OmegaTools.Tool t = shown.get(position);
                LinearLayout card = NexusUi.card(OmegaToolsActivity.this);
                NexusUi.margins(card, OmegaToolsActivity.this, 0, 0, 0, 8);
                TextView badge = NexusUi.text(OmegaToolsActivity.this, t.repo.toUpperCase(), 8.5f,
                        colorFor(t.repo), true);
                badge.setLetterSpacing(0.07f);
                card.addView(badge);
                card.addView(NexusUi.text(OmegaToolsActivity.this, t.name, 14.5f, NexusUi.TEXT, true));
                TextView id = NexusUi.text(OmegaToolsActivity.this, t.id, 10, NexusUi.CYAN, false);
                id.setPadding(0, NexusUi.dp(OmegaToolsActivity.this, 3), 0, 0);
                card.addView(id);
                TextView desc = NexusUi.text(OmegaToolsActivity.this, t.description, 11.5f,
                        NexusUi.MUTED, false);
                desc.setPadding(0, NexusUi.dp(OmegaToolsActivity.this, 5), 0, 0);
                card.addView(desc);
                TextView run = NexusUi.text(OmegaToolsActivity.this, "CONFIGURE & RUN  →", 9.5f,
                        NexusUi.MINT, true);
                run.setPadding(0, NexusUi.dp(OmegaToolsActivity.this, 10), 0, 0);
                card.addView(run);
                return card;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            Intent i = new Intent(this, OmegaToolRunnerActivity.class);
            i.putExtra("tool_id", shown.get(position).id);
            startActivity(i);
        });
        refresh();
    }

    private void rebuildFilters(LinearLayout row, String[] repos) {
        for (int i = 0; i < row.getChildCount(); i++) {
            TextView chip = (TextView) row.getChildAt(i);
            String r = repos[i];
            chip.setTextColor(r.equals(repo) ? NexusUi.CYAN : NexusUi.MUTED);
        }
    }

    private void refresh() {
        shown.clear();
        String q = query.toLowerCase(java.util.Locale.US).trim();
        for (OmegaTools.Tool t : OmegaTools.tools()) {
            if (!repo.isEmpty() && !repo.equals(t.repo)) continue;
            String hay = (t.id + " " + t.name + " " + t.description + " " + t.repo)
                    .toLowerCase(java.util.Locale.US);
            if (!q.isEmpty() && !hay.contains(q)) continue;
            shown.add(t);
        }
        count.setText(shown.size() + " / " + OmegaTools.count() + " EXECUTABLE TOOLS"
                + (repo.isEmpty() ? "" : "  ·  " + repo));
        adapter.notifyDataSetChanged();
    }

    private int colorFor(String repo) {
        switch (repo) {
            case OmegaTools.ANDROID_HARNESS: return NexusUi.CYAN;
            case OmegaTools.ECHO: return NexusUi.MINT;
            case OmegaTools.RCLI: return NexusUi.VIOLET;
            case OmegaTools.THE_HARNESS: return NexusUi.GOLD;
            case OmegaTools.ROVER: return NexusUi.CYAN;
            case OmegaTools.WEKNORA: return NexusUi.MINT;
            case OmegaTools.FINROBOT: return NexusUi.GOLD;
            case OmegaTools.CURSOR_SECURITY: return NexusUi.DANGER;
            case OmegaTools.PHANTOM: return NexusUi.VIOLET;
            default: return NexusUi.MUTED;
        }
    }
}