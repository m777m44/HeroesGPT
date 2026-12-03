package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * v8.3 — شاشة السجل المذكّر: يتذكر كل شيء تم عمله
 * (رفع GitHub، إنشاء مستودعات، نجوم، فروع، محادثات محفوظة، بحث، إنجازات)
 * بتصميم Vibe: بحث + شريط تدرّج + قائمة بأيقونات وأوقات وروابط + مشاركة + مسح.
 */
public class MemoryLogActivity extends Activity {

    private LinearLayout listBox;
    private EditText searchInput;
    private TextView emptyView;
    private TextView statsView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashCatcher.install(this);
        setContentView(R.layout.activity_memory_log);
        listBox = findViewById(R.id.mem_list);
        searchInput = findViewById(R.id.mem_search);
        emptyView = findViewById(R.id.mem_empty);
        statsView = findViewById(R.id.mem_stats);

        findViewById(R.id.mem_back).setOnClickListener(v -> finish());
        findViewById(R.id.mem_clear).setOnClickListener(v -> confirmClear());
        findViewById(R.id.mem_share).setOnClickListener(v -> shareAll());
        searchInput.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c2) { }
            public void onTextChanged(CharSequence s, int a, int b, int c2) { reload(); }
            public void afterTextChanged(android.text.Editable s) { }
        });
        reload();
    }

    private void reload() {
        listBox.removeAllViews();
        List<MemoryLog.Entry> all = MemoryLog.entries(this);
        String q = searchInput.getText().toString().trim().toLowerCase();

        int[] st = MemoryLog.stats(this);
        statsView.setText(getString(R.string.mem_stats_line, st[0], st[1], st[2]));

        int shown = 0;
        for (MemoryLog.Entry e : all) {
            String hay = (e.title + " " + e.detail).toLowerCase();
            if (!q.isEmpty() && !hay.contains(q)) continue;
            listBox.addView(row(e));
            shown++;
        }
        emptyView.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
    }

    private View row(final MemoryLog.Entry e) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, dp(4), 0, dp(4));
        card.setLayoutParams(clp);

        TextView title = new TextView(this);
        title.setText(e.icon + "  " + e.title);
        title.setTextColor(Color.parseColor("#D77757"));
        title.setTextSize(14);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setMaxLines(2);
        card.addView(title);

        if (e.detail != null && !e.detail.isEmpty()) {
            TextView detail = new TextView(this);
            detail.setText(e.detail);
            detail.setTextColor(Color.parseColor("#999999"));
            detail.setTextSize(12);
            detail.setMaxLines(3);
            detail.setPadding(0, dp(2), 0, 0);
            card.addView(detail);
        }

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(4);
        meta.setLayoutParams(mlp);

        TextView time = new TextView(this);
        time.setText(MemoryLog.dateShort(e.time));
        time.setTextColor(Color.parseColor("#777777"));
        time.setTextSize(11);
        meta.addView(time);

        if (e.url != null && !e.url.isEmpty()) {
            TextView link = new TextView(this);
            link.setText(R.string.mem_open_link);
            link.setTextColor(Color.parseColor("#E8A88C"));
            link.setTextSize(11);
            link.setPadding(dp(12), 0, 0, 0);
            link.setOnClickListener(v -> Utils.openUrl(this, e.url));
            meta.addView(link);
        }
        card.addView(meta);

        card.setOnLongClickListener(v -> {
            Utils.copy(this, e.icon + " " + e.title + "\n" + e.detail
                    + "\n" + MemoryLog.dateShort(e.time)
                    + (e.url == null || e.url.isEmpty() ? "" : "\n" + e.url));
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
            return true;
        });
        return card;
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.mem_clear_title)
                .setMessage(R.string.mem_clear_msg)
                .setPositiveButton(R.string.mem_clear_ok, (d, w) -> {
                    MemoryLog.clear(this);
                    reload();
                    Toast.makeText(this, R.string.mem_cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void shareAll() {
        StringBuilder sb = new StringBuilder();
        sb.append("🧠 ").append(getString(R.string.mem_title)).append("\n\n");
        int n = 0;
        for (MemoryLog.Entry e : MemoryLog.entries(this)) {
            if (++n > 200) { sb.append("…"); break; }
            sb.append(e.icon).append(" ").append(e.title)
              .append(" — ").append(MemoryLog.dateShort(e.time)).append("\n");
            if (e.detail != null && !e.detail.isEmpty()) sb.append("   ").append(e.detail).append("\n");
        }
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, sb.toString());
        try {
            startActivity(Intent.createChooser(i, getString(R.string.mem_share)));
        } catch (Exception ex) {
            Toast.makeText(this, R.string.search_no_browser, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
