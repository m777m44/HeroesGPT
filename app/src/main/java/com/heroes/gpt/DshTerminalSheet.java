package com.heroes.gpt;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * v45 — terminal UI sheet, a clean-room port of dsh-TUI's in-app experience:
 * the pixel whale header, a live TPS gauge, streaming thought lines fed by
 * DshStatusLine, and a rewind that steps the transcript back (the
 * double-Esc rewind of dsh-TUI, as a button). Purely programmatic views.
 */
final class DshTerminalSheet {

    private DshTerminalSheet() {}

    private static final String[] WHALE = {
            "　　ㅤㅤㅤ      ⣤⣤⣤⣤⣤⣤⣤⣤⣤⣤⣤⣤⣤",
            "　　ㅤㅤㅤ    ⣿⣿⣿⣿⣿⣿⣿⣿⣿⣿⣿⣿⣿⣿⣿⣿",
            "　　ㅤㅤㅤ   ⣿⣿⣿⣿ WHALE TERMINAL ⣿⣿⣿",
            "　　ㅤㅤㅤ    ⣿⣿ DSH · HEROES ⣿⣿"
    };

    static void show(Context c) {
        Dialog d = new Dialog(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(c, 18));
        bg.setColor(Color.parseColor("#0B0F14"));
        d.getWindow().setBackgroundDrawable(bg);

        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(c, 14);
        root.setPadding(pad, pad, pad, pad);

        TextView whale = new TextView(c);
        StringBuilder sb = new StringBuilder();
        for (String line : WHALE) sb.append(line).append('\n');
        whale.setText(sb.toString());
        whale.setTextSize(10f);
        whale.setTypeface(Typeface.MONOSPACE);
        whale.setTextColor(Color.parseColor("#4B6FFF"));
        whale.setGravity(Gravity.CENTER);
        root.addView(whale);

        TextView gauge = new TextView(c);
        gauge.setText("⚡ TPS — · ⏱ 0ث · 🔧 جاهز");
        gauge.setTextSize(11f);
        gauge.setTypeface(Typeface.MONOSPACE);
        gauge.setTextColor(Color.parseColor("#39D98A"));
        root.addView(gauge);

        TextView term = new TextView(c);
        term.setTextSize(11f);
        term.setTypeface(Typeface.MONOSPACE);
        term.setTextColor(Color.parseColor("#D7E1EE"));
        term.setText("dsh-tui ▸ جاهز — جلسة الدمج تعمل، الأفكار المتدفقة تظهر هنا.\n");
        ScrollView sc = new ScrollView(c);
        sc.addView(term);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 300)));

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button rewind = new Button(c);
        rewind.setText("⏪ تراجع (Esc×2)");
        rewind.setTextSize(11f);
        row.addView(rewind, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button clear = new Button(c);
        clear.setText("مسح");
        clear.setTextSize(11f);
        row.addView(clear, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row);

        final Deque<String> lines = new ArrayDeque<>();
        final String[] snapshot = {term.getText().toString()};
        Runnable repaint = () -> {
            StringBuilder b = new StringBuilder("dsh-tui ▸\n");
            for (String l : lines) b.append(l).append('\n');
            term.setText(b.toString());
        };
        rewind.setOnClickListener(v -> {
            int drop = Math.min(4, lines.size());
            for (int i = 0; i < drop; i++) lines.pollLast();
            repaint.run();
        });
        clear.setOnClickListener(v -> {
            lines.clear();
            snapshot[0] = "dsh-tui ▸\n";
            repaint.run();
        });

        android.os.Handler h = new android.os.Handler(c.getMainLooper());
        final boolean[] alive = {true};
        Runnable poll = new Runnable() {
            @Override public void run() {
                if (!alive[0]) return;
                String status = DshStatusLine.render();
                if (!status.isEmpty()) {
                    gauge.setText(status.replace("🔧", "🔧").replace("💭", "💭"));
                }
                String tail = DshStatusLine.render();
                String last = lines.peekLast();
                if (tail != null && !tail.isEmpty() && !tail.equals(last)) {
                    lines.addLast(tail);
                    while (lines.size() > 120) lines.pollFirst();
                    repaint.run();
                }
                h.postDelayed(this, 700L);
            }
        };
        h.postDelayed(poll, 400L);
        d.setOnDismissListener(dialog -> alive[0] = false);

        d.setContentView(root, new ViewGroup.LayoutParams(dp(c, 380), ViewGroup.LayoutParams.WRAP_CONTENT));
        d.show();
    }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}
