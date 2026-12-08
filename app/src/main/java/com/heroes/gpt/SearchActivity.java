package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * HEROESGPT v18.0.0 — Advanced Keyless Multi-Engine Search UI.
 * <p>
 * Showcases 12 free keyless search engines executing in parallel with smooth 60fps
 * animated multi-colored transitions ({@link ChromaTextView} matching {@link ThinkingView}),
 * frosted glassmorphic result cards, instant Copy/Open actions, and full Arabic/English RTL support.
 */
public class SearchActivity extends Activity {

    private final List<SearchEngines.Result> results = new ArrayList<>();
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private ResultAdapter adapter;
    private AuroraBackgroundView aurora;
    private ChromaTextView titleTv;
    private TextView subtitleTv;
    private EditText input;
    private Button goBtn;
    private LinearLayout chipsBox;
    private ChromaTextView statusTv;
    private ThinkingView thinking;
    private ListView listView;
    private View emptyBox;
    private ChromaTextView emptyTitle;
    private TextView emptySub;
    private String selectedEngine = "all";
    private int lastAnimatedCount = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        AppLocale.apply(this);
        setContentView(R.layout.activity_search);
        BuddyTheme.applyWindowBars(this);

        aurora = findViewById(R.id.search_aurora);
        titleTv = findViewById(R.id.search_title);
        subtitleTv = findViewById(R.id.search_subtitle);
        input = findViewById(R.id.search_input);
        goBtn = findViewById(R.id.search_go);
        chipsBox = findViewById(R.id.search_engine_chips);
        statusTv = findViewById(R.id.search_status);
        thinking = findViewById(R.id.search_thinking);
        listView = findViewById(R.id.search_list);
        emptyBox = findViewById(R.id.search_empty);
        emptyTitle = findViewById(R.id.search_empty_title);
        emptySub = findViewById(R.id.search_empty_sub);

        if (aurora != null) {
            aurora.setChatGlassMode(true);
            aurora.setChatSessionSeed("heroes-keyless-search");
        }

        View back = findViewById(R.id.search_back);
        if (back != null) {
            back.setOnClickListener(v -> finish());
            BuddyTheme.attachBounce(back);
        }

        int st = Math.max(1, dp(1));
        View header = findViewById(R.id.search_header);
        if (header != null) {
            header.setBackgroundColor(BuddyTheme.withAlpha(BuddyTheme.bg(this), BuddyTheme.isLight(this) ? 236 : 210));
        }
        input.setBackground(BuddyTheme.round(
                BuddyTheme.withAlpha(BuddyTheme.surface(this), 220),
                BuddyTheme.border(this), dp(14), st));
        input.setTextColor(BuddyTheme.text(this));
        input.setHintTextColor(BuddyTheme.textFaint(this));
        BuddyTheme.attachBounce(goBtn);

        adapter = new ResultAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((p, v, pos, id) -> {
            if (pos >= 0 && pos < results.size()) showResultDialog(results.get(pos));
        });

        goBtn.setOnClickListener(v -> runSearch());
        input.setOnEditorActionListener((tv, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runSearch();
                return true;
            }
            return false;
        });

        applyLocalization();
        buildEngineChips();
        updateStatusIdle();

        String qExtra = getIntent() != null ? getIntent().getStringExtra("query") : null;
        if (qExtra != null && !qExtra.trim().isEmpty()) {
            input.setText(qExtra.trim());
            runSearch();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppLocale.apply(this);
        applyLocalization();
        if (aurora != null) aurora.setPaused(false);
    }

    @Override
    protected void onPause() {
        if (aurora != null) aurora.setPaused(true);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        exec.shutdownNow();
        super.onDestroy();
    }

    private void applyLocalization() {
        int keyless = SearchEngines.keylessCount();
        titleTv.setText(AppLocale.t(this, "✦ HEROES Keyless Search", "✦ بحث HEROES المتقدم"));
        subtitleTv.setText(AppLocale.t(this,
                keyless + " free parallel engines · zero API key required",
                keyless + " محرك بحث مجاني متوازٍ · بدون أي مفتاح API"));
        input.setHint(AppLocale.t(this,
                "Search web, code, papers, GitHub, Wiki…",
                "ابحث في الويب، البرمجة، الأبحاث، ويكيبيديا، غيت هاب…"));
        goBtn.setText(AppLocale.t(this, "Search", "بحث"));
        emptyTitle.setText(AppLocale.t(this,
                "✦ " + keyless + " Keyless Search Engines Ready",
                "✦ " + keyless + " محرك بحث مجاني جاهز الآن"));
        emptySub.setText(AppLocale.t(this,
                "DuckDuckGo · SearXNG · Wikipedia · GitHub · StackOverflow · arXiv · Hacker News · Reddit · Wikidata · Crossref · Open Library · npm",
                "دك دك غو · سيركس · ويكيبيديا (عربي/إنجليزي) · غيت هاب · ستاك أوفرفلو · أركايف · هاكر نيوز · ريديت · ويكي بيانات · كروس ريف · المكتبة الحرة · npm"));
        View back = findViewById(R.id.search_back);
        if (back instanceof TextView) {
            ((TextView) back).setText(AppLocale.isArabic(this) ? "›" : "‹");
        }
    }

    private void buildEngineChips() {
        chipsBox.removeAllViews();
        int st = Math.max(1, dp(1));
        int surf = BuddyTheme.withAlpha(BuddyTheme.surface(this), 215);
        int border = BuddyTheme.border(this);
        int text = BuddyTheme.text(this);
        int dim = BuddyTheme.textDim(this);
        boolean ar = AppLocale.isArabic(this);

        for (final SearchEngines.EngineMeta m : SearchEngines.ALL) {
            // Show all 12 keyless engines + any keyed engine the user actually configured
            if (!m.isKeyless() && !SearchEngines.isConfigured(this, m)) continue;

            boolean sel = m.id.equals(selectedEngine);
            TextView chip = new TextView(this);
            String label = ar ? m.nameAr : m.name;
            chip.setText((sel ? "● " : "○ ") + label);
            chip.setTextSize(11.5f);
            chip.setTypeface(Typeface.DEFAULT, sel ? Typeface.BOLD : Typeface.NORMAL);
            chip.setTextColor(sel ? Color.WHITE : (m.isKeyless() ? text : dim));
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            chip.setBackground(BuddyTheme.round(
                    sel ? BuddyTheme.withAlpha(m.accentColor, 200) : surf,
                    sel ? m.accentColor : BuddyTheme.withAlpha(m.accentColor, 85),
                    dp(16), st));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(7));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                selectedEngine = m.id;
                buildEngineChips();
                updateStatusIdle();
                if (input.getText() != null && !input.getText().toString().trim().isEmpty()) {
                    runSearch();
                }
            });
            BuddyTheme.attachBounce(chip);
            chipsBox.addView(chip);
        }
    }

    private void updateStatusIdle() {
        int active = SearchEngines.configuredCount(this);
        statusTv.setChromaActive(true);
        statusTv.setText(AppLocale.t(this,
                "⚡ " + active + " engines active · Mode: " + SearchEngines.labelOf(selectedEngine) + " · Free & Instant",
                "⚡ " + active + " محرك جاهز · الوضع: " + localizedEngineName(selectedEngine) + " · مجاني وسريع"));
    }

    private String localizedEngineName(String id) {
        for (SearchEngines.EngineMeta m : SearchEngines.ALL) {
            if (m.id.equals(id)) return AppLocale.isArabic(this) ? m.nameAr : m.name;
        }
        return id;
    }

    private void runSearch() {
        final String query = input.getText() == null ? "" : input.getText().toString().trim();
        if (query.isEmpty()) {
            Toast.makeText(this, AppLocale.t(this, "Enter a search query", "أدخل عبارة البحث"), Toast.LENGTH_SHORT).show();
            return;
        }
        final String eng = selectedEngine;
        // Shift ambient glassmorphic backdrop subtly to match each unique search topic!
        if (aurora != null) aurora.setChatSessionSeed("search:" + query);

        emptyBox.setVisibility(View.GONE);
        thinking.setVisibility(View.VISIBLE);
        thinking.start(AppLocale.t(this,
                "Scanning " + ("all".equals(eng) ? "keyless search engines" : SearchEngines.labelOf(eng)) + "…",
                "جارٍ البحث المتوازي عبر " + ("all".equals(eng) ? "المحركات المجانية" : localizedEngineName(eng)) + "…"));
        statusTv.setChromaActive(true);
        statusTv.setText(AppLocale.t(this,
                "✦ Aggregating live results for \"" + query + "\"…",
                "✦ جارٍ تجميع وترتيب النتائج الحية لعبارة \"" + query + "\"…"));

        exec.execute(() -> {
            final SearchEngines.SearchResponse resp = SearchEngines.searchDetailed(this, eng, query);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                thinking.stop();
                thinking.setVisibility(View.GONE);
                results.clear();
                results.addAll(resp.results);
                lastAnimatedCount = 0;
                adapter.notifyDataSetChanged();

                if (results.isEmpty()) {
                    emptyBox.setVisibility(View.VISIBLE);
                    emptyTitle.setText(AppLocale.t(this,
                            "No results found for \"" + query + "\"",
                            "لم يتم العثور على نتائج لعبارة \"" + query + "\""));
                    emptySub.setText(AppLocale.t(this,
                            "Check internet connection or try switching to another keyless engine chip above.",
                            "تحقق من الاتصال بالإنترنت أو جرّب محرك بحث مجاني آخر من الأعلى."));
                    statusTv.setText(AppLocale.t(this,
                            "0 results · " + resp.elapsedMs + " ms",
                            "0 نتائج · " + resp.elapsedMs + " مللي ثانية"));
                } else {
                    emptyBox.setVisibility(View.GONE);
                    String engSummary = resp.enginesSucceeded.isEmpty()
                            ? localizedEngineName(eng)
                            : TextUtils.join(" · ", resp.enginesSucceeded.subList(0, Math.min(4, resp.enginesSucceeded.size())));
                    String cacheTag = resp.fromCache ? AppLocale.t(this, " · cached", " · من الذاكرة") : "";
                    statusTv.setChromaActive(true);
                    statusTv.setText(AppLocale.t(this,
                            "✦ " + results.size() + " ranked results (" + resp.elapsedMs + " ms" + cacheTag + ") · " + engSummary,
                            "✦ " + results.size() + " نتيجة مرتّبة (" + resp.elapsedMs + " ms" + cacheTag + ") · " + engSummary));
                    listView.setSelection(0);
                }
            });
        });
    }

    private void showResultDialog(final SearchEngines.Result r) {
        new AlertDialog.Builder(this)
                .setTitle(r.title)
                .setMessage("[" + r.engine + "]\n\n" + (r.snippet == null ? "" : r.snippet) + "\n\n" + r.url)
                .setPositiveButton(AppLocale.t(this, "Open ↗", "فتح ↗"), (d, w) -> openUrl(r.url))
                .setNeutralButton(AppLocale.t(this, "Copy Link", "نسخ الرابط"), (d, w) -> copyText(r.url))
                .setNegativeButton(AppLocale.t(this, "Close", "إغلاق"), null)
                .show();
    }

    private void openUrl(String url) {
        if (url == null || url.trim().isEmpty()) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            Toast.makeText(this, AppLocale.t(this, "Cannot open URL", "تعذّر فتح الرابط"), Toast.LENGTH_SHORT).show();
        }
    }

    private void copyText(String txt) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("url", txt));
        Toast.makeText(this, AppLocale.t(this, "Copied ✓", "تم النسخ ✓"), Toast.LENGTH_SHORT).show();
    }

    private static String extractHost(String url) {
        if (url == null) return "";
        try {
            String h = Uri.parse(url).getHost();
            if (h != null && h.startsWith("www.")) h = h.substring(4);
            return h == null ? url : h;
        } catch (Throwable ignored) {
            return url;
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** Frosted glassmorphic result cards with animated multi-colored ChromaTextView titles! */
    private final class ResultAdapter extends BaseAdapter {
        @Override public int getCount() { return results.size(); }
        @Override public Object getItem(int position) { return results.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            final SearchEngines.Result r = results.get(position);
            int engCol = SearchEngines.accentForEngineName(r.engine);
            int st = Math.max(1, dp(1));
            boolean light = BuddyTheme.isLight(SearchActivity.this);

            LinearLayout card = new LinearLayout(SearchActivity.this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setBackground(BuddyTheme.round(
                    BuddyTheme.withAlpha(BuddyTheme.surface(SearchActivity.this), light ? 236 : 196),
                    BuddyTheme.withAlpha(engCol, light ? 90 : 105),
                    dp(16), st));

            // Top badge row: rank + vibrant engine pill + host
            LinearLayout metaRow = new LinearLayout(SearchActivity.this);
            metaRow.setOrientation(LinearLayout.HORIZONTAL);
            metaRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView badge = new TextView(SearchActivity.this);
            badge.setText("✦ " + (r.engine == null || r.engine.isEmpty() ? "Web" : r.engine));
            badge.setTextSize(10f);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setTextColor(light ? Color.WHITE : engCol);
            badge.setPadding(dp(8), dp(2), dp(8), dp(2));
            badge.setBackground(BuddyTheme.round(
                    BuddyTheme.withAlpha(engCol, light ? 215 : 36),
                    BuddyTheme.withAlpha(engCol, 125),
                    dp(10), st));
            metaRow.addView(badge);

            TextView host = new TextView(SearchActivity.this);
            host.setText("  " + extractHost(r.url));
            host.setTextSize(10.5f);
            host.setTextColor(BuddyTheme.textFaint(SearchActivity.this));
            host.setSingleLine(true);
            host.setEllipsize(TextUtils.TruncateAt.END);
            metaRow.addView(host, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView idx = new TextView(SearchActivity.this);
            idx.setText("#" + (position + 1));
            idx.setTextSize(10f);
            idx.setTypeface(BuddyTheme.mono(SearchActivity.this));
            idx.setTextColor(BuddyTheme.textFaint(SearchActivity.this));
            metaRow.addView(idx);
            card.addView(metaRow);

            // Animated multi-colored flowing title (matches ThinkingView shimmer!)
            ChromaTextView title = new ChromaTextView(SearchActivity.this);
            title.setText(r.title == null || r.title.isEmpty() ? r.url : r.title);
            title.setTextSize(14.5f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setPhaseOffset((position % 7) * 0.14f);
            title.setWaveDurationMs(4200L);
            title.setPadding(0, dp(6), 0, dp(3));
            card.addView(title);

            // Snippet
            if (r.snippet != null && !r.snippet.trim().isEmpty()) {
                TextView snip = new TextView(SearchActivity.this);
                snip.setText(r.snippet.trim());
                snip.setTextSize(12.2f);
                snip.setLineSpacing(0f, 1.25f);
                snip.setMaxLines(3);
                snip.setEllipsize(TextUtils.TruncateAt.END);
                snip.setTextColor(BuddyTheme.text(SearchActivity.this));
                card.addView(snip);
            }

            // Bottom quick action bar (Open ↗ / Copy)
            LinearLayout acts = new LinearLayout(SearchActivity.this);
            acts.setOrientation(LinearLayout.HORIZONTAL);
            acts.setGravity(Gravity.END);
            acts.setPadding(0, dp(8), 0, 0);

            TextView copyBtn = pillBtn(AppLocale.t(SearchActivity.this, "Copy", "نسخ"),
                    BuddyTheme.textDim(SearchActivity.this), BuddyTheme.border(SearchActivity.this));
            copyBtn.setOnClickListener(v -> copyText(r.url));
            acts.addView(copyBtn);

            TextView openBtn = pillBtn(AppLocale.t(SearchActivity.this, "Open ↗", "فتح ↗"),
                    engCol, BuddyTheme.withAlpha(engCol, 130));
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            olp.setMarginStart(dp(6));
            openBtn.setLayoutParams(olp);
            openBtn.setOnClickListener(v -> openUrl(r.url));
            acts.addView(openBtn);
            card.addView(acts);

            // Smooth staggered reveal for newly rendered results
            if (position >= lastAnimatedCount && position < 10) {
                lastAnimatedCount = position + 1;
                card.setAlpha(0f);
                card.setTranslationY(dp(12));
                card.animate().alpha(1f).translationY(0f)
                        .setStartDelay(position * 26L)
                        .setDuration(240L)
                        .setInterpolator(new DecelerateInterpolator(1.8f))
                        .start();
            }
            return card;
        }

        private TextView pillBtn(String label, int fg, int stroke) {
            TextView tv = new TextView(SearchActivity.this);
            tv.setText(label);
            tv.setTextSize(10.5f);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setTextColor(fg);
            tv.setPadding(dp(10), dp(4), dp(10), dp(4));
            tv.setBackground(BuddyTheme.round(
                    BuddyTheme.withAlpha(stroke, 22), stroke, dp(10), Math.max(1, dp(1))));
            BuddyTheme.attachBounce(tv);
            return tv;
        }
    }
}
