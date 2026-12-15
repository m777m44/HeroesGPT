package com.heroes.gpt;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * v45 — live work status line, a clean-room port of working-activity's
 * contract: one line at the bottom of the chat showing the current tool,
 * elapsed time, tokens/second and the model's latest thought fragment.
 * State is a process-wide singleton fed from AgentTools and the DSH engine;
 * any number of views can attach and every attach re-renders immediately.
 */
final class DshStatusLine {
    private static final Object LOCK = new Object();
    private static final Deque<String> THOUGHTS = new ArrayDeque<>();
    private static volatile String tool = "";
    private static volatile String detail = "";
    private static volatile long startedAt;
    private static volatile long lastTokensPerSecond;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private DshStatusLine() {}

    // ---------------------------------------------------------------- state

    /** Called right before a tool runs. */
    static void begin(String toolName) {
        synchronized (LOCK) {
            tool = toolName == null ? "" : toolName;
            detail = "";
            startedAt = System.currentTimeMillis();
        }
        notifyViews();
    }

    /** Called after a tool completes; keeps the line as a trailing status. */
    static void end(String toolName, boolean ok, long elapsedMs) {
        synchronized (LOCK) {
            tool = toolName == null ? "" : toolName;
            detail = (ok ? "أتمّ" : "أخفق") + " في " + (elapsedMs / 1000) + "ث";
        }
        notifyViews();
    }

    /** Free-form push from engines (DSH sessions, market installs…). */
    static void push(String toolName, String text) {
        synchronized (LOCK) {
            tool = toolName == null ? "" : toolName;
            detail = text == null ? "" : text;
            if (startedAt == 0) startedAt = System.currentTimeMillis();
        }
        notifyViews();
    }

    /** Feed one streamed output line; the tail becomes the thought display. */
    static void feed(String line) {
        if (line == null || line.trim().isEmpty()) return;
        synchronized (LOCK) {
            THOUGHTS.addLast(line.trim());
            while (THOUGHTS.size() > 6) THOUGHTS.removeFirst();
        }
        notifyViews();
    }

    /** TPS gauge update (tokens per second), as in dsh-TUI's live gauge. */
    static void tps(long tokensPerSecond) {
        lastTokensPerSecond = Math.max(0, tokensPerSecond);
        notifyViews();
    }

    static String render() {
        synchronized (LOCK) {
            long s = startedAt == 0 ? 0 : (System.currentTimeMillis() - startedAt) / 1000L;
            StringBuilder sb = new StringBuilder();
            if (!tool.isEmpty()) sb.append("🔧 ").append(tool);
            if (s > 0) sb.append(" · ⏱ ").append(s).append('ث');
            if (lastTokensPerSecond > 0) sb.append(" · ⚡ ").append(lastTokensPerSecond).append(" t/s");
            if (!detail.isEmpty()) sb.append(" · ").append(detail);
            String tail = THOUGHTS.peekLast();
            if (tail != null && sb.length() > 0) {
                String t = tail.length() > 80 ? tail.substring(0, 80) + "…" : tail;
                sb.append("  💭 ").append(t);
            }
            return sb.length() == 0 ? "" : sb.toString();
        }
    }

    // ----------------------------------------------------------------- view

    private static final java.util.concurrent.CopyOnWriteArrayList<TextView> VIEWS =
            new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final Runnable TICK = new Runnable() {
        @Override public void run() {
            notifyViews();
            MAIN.postDelayed(this, 1000L);
        }
    };
    private static boolean ticking;

    /** Builds the status line for the bottom of the chat (working-activity). */
    static LinearLayout view(Context c) {
        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(c, 12), dp(c, 4), dp(c, 12), dp(c, 4));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(c, 10));
        bg.setColor(0x14000000);
        bar.setBackground(bg);
        TextView tv = new TextView(c);
        tv.setTextSize(11f);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextColor(Color.parseColor("#8AB4F8"));
        bar.addView(tv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        VIEWS.add(tv);
        String initial = render();
        tv.setText(initial);
        bar.setVisibility(initial.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        synchronized (LOCK) {
            if (!ticking) {
                ticking = true;
                MAIN.postDelayed(TICK, 1000L);
            }
        }
        return bar;
    }

    private static void notifyViews() {
        MAIN.post(() -> {
            String s = render();
            for (TextView tv : VIEWS) {
                if (tv.isAttachedToWindow()) {
                    tv.setText(s);
                    if (tv.getParent() instanceof android.view.View) {
                        ((android.view.View) tv.getParent()).setVisibility(
                                s.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
                    }
                }
            }
        });
    }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}
