package com.heroes.gpt;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * v45 — Plugin Market UI, the app-side port of dsh-go-market's browsing flow:
 * search the catalog, see the policy verdict per entry (official / blocked /
 * community), and one-click install with verification. Purely programmatic
 * views like the rest of the app's sheets; runs the network work on a
 * background thread and always touches views on the main thread.
 */
final class DshMarketSheet {

    private DshMarketSheet() {}

    static void show(Context c) {
        Dialog d = new Dialog(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(c, 18));
        bg.setColor(Color.parseColor("#141A24"));
        d.getWindow().setBackgroundDrawable(bg);

        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(c, 16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(c);
        title.setText("🛒 سوق إضافات DSH");
        title.setTextSize(17f);
        title.setTypeface(BuddyTheme.sans(c), Typeface.BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        TextView sub = new TextView(c);
        sub.setText("كتالوج dsh-go-market — لقطة أوفلاين + تحديث مباشر، وتحقق سياسة قبل أي تثبيت");
        sub.setTextSize(12f);
        sub.setTextColor(0xFF9AA7B8);
        root.addView(sub);

        LinearLayout searchRow = new LinearLayout(c);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText q = new EditText(c);
        q.setHint("ابحث… (media, agent-team, budget)");
        q.setTextSize(13f);
        q.setTextColor(Color.WHITE);
        q.setHintTextColor(0xFF6B7686);
        searchRow.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button go = new Button(c);
        go.setText("بحث");
        go.setTextSize(12f);
        searchRow.addView(go);
        root.addView(searchRow);

        TextView results = new TextView(c);
        results.setTextSize(12f);
        results.setTypeface(Typeface.MONOSPACE);
        results.setTextColor(0xFFD7E1EE);
        results.setPadding(0, dp(c, 8), 0, dp(c, 8));
        ScrollView sc = new ScrollView(c);
        sc.addView(results);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 320)));

        TextView status = new TextView(c);
        status.setTextSize(12f);
        status.setTextColor(0xFF8AB4F8);
        root.addView(status);

        Runnable[] search = {null};
        search[0] = () -> {
            String query = q.getText().toString().trim();
            status.setText("…يحمّل الكتالوج");
            new Thread(() -> {
                final JSONArray all = DshMarket.catalog(c);
                final StringBuilder sb = new StringBuilder();
                int hits = 0;
                for (int i = 0; i < all.length() && hits < 30; i++) {
                    JSONObject p = all.optJSONObject(i);
                    if (p == null) continue;
                    String hay = (p.optString("name") + " " + p.optJSONObject("title") + " "
                            + p.optJSONObject("summary")).toLowerCase();
                    if (query.isEmpty() || hay.contains(query.toLowerCase())) {
                        hits++;
                        sb.append("• ").append(p.optString("name"))
                                .append(" v").append(p.optString("version", "?"))
                                .append(DshMarket.policyBadge(c, p)).append('\n');
                        JSONObject t = p.optJSONObject("summary");
                        String desc = t == null ? "" : t.optString("en", t.optString("zh", ""));
                        if (desc.length() > 90) desc = desc.substring(0, 90) + "…";
                        if (!desc.isEmpty()) sb.append("   ").append(desc).append('\n');
                    }
                }
                if (hits == 0) sb.append("لا نتائج. ").append(all.length()).append(" حزمة في الكتالوج.");
                android.app.Activity act = act(c);
                if (act != null && !act.isFinishing()) {
                    act.runOnUiThread(() -> {
                        results.setText(sb.toString());
                        status.setText("اضغط مطوّلًا على أي نتيجة لتثبيتها");
                    });
                }
            }, "dsh-market-search").start();
        };
        go.setOnClickListener(v -> search[0].run());
        q.setOnEditorActionListener((v, actionId, event) -> {
            search[0].run();
            return true;
        });
        results.setOnLongClickListener(v -> {
            String text = results.getText().toString();
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("• ([A-Za-z0-9._@/-]+) v").matcher(text);
            String line = "";
            int idx = 0;
            // Long press installs the first visible result; the agent tool covers the rest.
            if (m.find()) line = m.group(1);
            String name = line;
            if (name.isEmpty()) return true;
            status.setText("…يثبّت " + name);
            new Thread(() -> {
                String res = DshMarket.install(c.getApplicationContext(), name);
                android.app.Activity act = act(c);
                if (act != null && !act.isFinishing()) {
                    act.runOnUiThread(() -> status.setText(res.split("\n")[0]));
                }
            }, "dsh-market-install").start();
            return true;
        });

        search[0].run();
        d.setContentView(root, new ViewGroup.LayoutParams(dp(c, 360), ViewGroup.LayoutParams.WRAP_CONTENT));
        d.show();
    }

    private static android.app.Activity act(Context c) {
        return c instanceof android.app.Activity ? (android.app.Activity) c : null;
    }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}
