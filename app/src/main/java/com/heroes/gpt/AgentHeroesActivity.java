package com.heroes.gpt;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Agent Heroes — تشغيل الفريق المتكامل مع تسليم تلقائي بين الوكلاء. */
public class AgentHeroesActivity extends Activity implements AgentTeam.Listener {

    private final List<AgentTeam.Agent> agents = AgentTeam.defaultTeam();
    private final List<String> outputs = new ArrayList<>();
    private final List<Integer> states = new ArrayList<>();
    private final List<View> rows = new ArrayList<>();
    private LinearLayout roster;
    private TextView status;
    private TextView run;
    private TextView stop;
    private View resultCard;
    private TextView result;
    private EditText goalInput;
    private String currentChatId;
    private boolean running = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashCatcher.install(this);
        try {
            setContentView(R.layout.activity_agent_heroes);
            CrashCatcher.reportIfCrashed(this);
        } catch (Throwable t) {
            CrashCatcher.showErrorScreen(this, t);
            return;
        }
        roster = findViewById(R.id.heroes_roster);
        status = findViewById(R.id.heroes_status);
        run = findViewById(R.id.heroes_run);
        stop = findViewById(R.id.heroes_stop);
        resultCard = findViewById(R.id.heroes_result_card);
        result = findViewById(R.id.heroes_result);
        goalInput = findViewById(R.id.heroes_goal);
        for (int i = 0; i < agents.size(); i++) {
            outputs.add("");
            states.add(0);
        }
        buildRoster();
        findViewById(R.id.heroes_back).setOnClickListener(v -> finish());
        run.setOnClickListener(v -> startTeam());
        stop.setOnClickListener(v -> {
            Api.CANCEL.set(true);
            status.setText("Stopping after the current request…");
        });
        findViewById(R.id.heroes_copy).setOnClickListener(v -> {
            Utils.copy(this, result.getText().toString());
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.heroes_share).setOnClickListener(v -> {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "Agent Heroes delivery");
            send.putExtra(Intent.EXTRA_TEXT, result.getText().toString());
            startActivity(Intent.createChooser(send, "Share delivery"));
        });
        String loadId = getIntent().getStringExtra("chat_id");
        if (loadId != null && !loadId.isEmpty()) loadSaved(loadId);
        String prefill = getIntent().getStringExtra("prefill");
        if (prefill != null && !prefill.trim().isEmpty()) {
            goalInput.setText(prefill);
            goalInput.setSelection(goalInput.getText().length());
            Toast.makeText(this, "Harness brief loaded into Agent Heroes",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void buildRoster() {
        roster.removeAllViews();
        rows.clear();
        for (int i = 0; i < agents.size(); i++) {
            AgentTeam.Agent a = agents.get(i);
            View row = LayoutInflater.from(this).inflate(R.layout.item_agent_hero, roster, false);
            ((TextView) row.findViewById(R.id.agent_emoji)).setText(a.emoji);
            ((TextView) row.findViewById(R.id.agent_name)).setText(a.name);
            ((TextView) row.findViewById(R.id.agent_role)).setText(a.role);
            final int index = i;
            row.setOnClickListener(v -> {
                String text = outputs.get(index);
                if (text == null || text.trim().isEmpty()) {
                    Toast.makeText(this, a.name + " has not produced output yet", Toast.LENGTH_SHORT).show();
                } else {
                    showAgentOutput(a, text);
                }
            });
            row.setAlpha(0f);
            row.setTranslationY(18f);
            row.animate().alpha(1f).translationY(0f).setDuration(260)
                    .setStartDelay(i * 45L).start();
            roster.addView(row);
            rows.add(row);
        }
    }

    private void showAgentOutput(AgentTeam.Agent agent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextIsSelectable(false);
        tv.setTextColor(getColor(R.color.text));
        tv.setTextSize(14);
        tv.setPadding(dp(22), dp(16), dp(22), dp(8));
        ThemeWrapper.dialog(this)
                .setTitle(agent.emoji + " " + agent.name + " · " + agent.role)
                .setView(tv)
                .setNeutralButton(AppLocale.t(this, "Copy", "نسخ"), (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(agent.name, text == null ? "" : text));
                    Toast.makeText(this, AppLocale.t(this, "Copied", "تم النسخ"), Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton(R.string.close, null)
                .show();
    }

    private void startTeam() {
        if (running) return;
        String goal = goalInput.getText().toString().trim();
        if (goal.isEmpty()) {
            goalInput.setError("Describe a task for Agent Heroes");
            return;
        }
        running = true;
        currentChatId = null;
        run.setEnabled(false);
        run.setAlpha(0.5f);
        stop.setVisibility(View.VISIBLE);
        resultCard.setVisibility(View.GONE);
        for (int i = 0; i < agents.size(); i++) {
            outputs.set(i, "");
            states.set(i, 0);
            renderRow(i, "Waiting", 0, null);
        }
        status.setText("Assembling Agent Heroes…");
        AgentTeam.run(this, goal, this);
    }

    private void renderRow(int i, String label, int progress, String preview) {
        if (i < 0 || i >= rows.size()) return;
        View row = rows.get(i);
        TextView state = row.findViewById(R.id.agent_state);
        state.setText(label);
        state.setTextColor(getColor(progress == 2 ? R.color.ok
                : progress == 3 ? R.color.danger
                : progress == 1 ? R.color.accent2 : R.color.text_faint));
        ProgressBar bar = row.findViewById(R.id.agent_progress);
        bar.setVisibility(progress == 1 ? View.VISIBLE : View.GONE);
        if (progress == 1) {
            bar.setIndeterminate(true);
            row.animate().alpha(0.72f).setDuration(420).withEndAction(() ->
                    row.animate().alpha(1f).setDuration(420).start()).start();
        } else {
            bar.setIndeterminate(false);
            row.setAlpha(1f);
        }
        TextView pv = row.findViewById(R.id.agent_preview);
        if (preview != null && !preview.trim().isEmpty()) {
            pv.setVisibility(View.VISIBLE);
            pv.setText(preview.length() > 240 ? preview.substring(0, 240) + "…" : preview);
        } else if (progress == 0) {
            pv.setVisibility(View.GONE);
        }
    }

    @Override
    public void onAgentStart(int index, AgentTeam.Agent agent, int total) {
        states.set(index, 1);
        status.setText("Agent " + (index + 1) + "/" + total + " · " + agent.name + " is thinking…");
        renderRow(index, "Thinking…", 1, "Planning within the " + agent.role + " role…");
    }

    @Override
    public void onAgentPartial(int index, AgentTeam.Agent agent, String text) {
        if (index < 0 || index >= rows.size()) return;
        String tail = text == null ? "" : text;
        if (tail.length() > 220) tail = "…" + tail.substring(tail.length() - 220);
        TextView state = rows.get(index).findViewById(R.id.agent_state);
        state.setText("Working…");
        state.setTextColor(getColor(R.color.accent2));
        TextView pv = rows.get(index).findViewById(R.id.agent_preview);
        pv.setVisibility(View.VISIBLE);
        pv.setText(tail);
    }

    @Override
    public void onAgentDone(int index, AgentTeam.Agent agent, String output, boolean ok) {
        outputs.set(index, output == null ? "" : output);
        states.set(index, ok ? 2 : 3);
        renderRow(index, ok ? "Handed off ✓" : "Failed",
                ok ? 2 : 3, output);
    }

    @Override
    public void onFinished(String finalText, int completed, int total) {
        running = false;
        run.setEnabled(true);
        run.setAlpha(1f);
        stop.setVisibility(View.GONE);
        result.setText(finalText);
        resultCard.setVisibility(View.VISIBLE);
        resultCard.setAlpha(0f);
        resultCard.setTranslationY(20f);
        resultCard.animate().alpha(1f).translationY(0f).setDuration(320).start();
        status.setText("Done · " + completed + "/" + total + " agents completed · saved to history");
        saveRun(finalText);
        ScrollView sv = (ScrollView) resultCard.getParent().getParent();
        sv.postDelayed(() -> sv.fullScroll(View.FOCUS_DOWN), 250);
    }

    private void saveRun(String finalText) {
        String goal = goalInput.getText().toString().trim();
        String title = "Agent Heroes: " + (goal.length() > 28 ? goal.substring(0, 28) + "…" : goal);
        StringBuilder transcript = new StringBuilder("🦸 Agent Heroes\n").append(goal).append("\n\n");
        JSONArray arr = new JSONArray();
        try {
            JSONObject u = new JSONObject();
            u.put("role", "user");
            u.put("text", goal);
            arr.put(u);
            for (int i = 0; i < agents.size(); i++) {
                AgentTeam.Agent a = agents.get(i);
                String out = outputs.get(i);
                if (out == null || out.trim().isEmpty()) continue;
                transcript.append(a.emoji).append(' ').append(a.name).append(" · ")
                        .append(a.role).append("\n").append(out).append("\n\n");
                JSONObject m = new JSONObject();
                m.put("role", "ai");
                m.put("agent", a.name);
                m.put("text", out);
                arr.put(m);
            }
            transcript.append("FINAL DELIVERY\n").append(finalText);
        } catch (Exception ignored) { }
        Stores.SavedChat sc = Stores.upsertChat(this, currentChatId, title,
                transcript.toString(), "agents", arr.toString());
        currentChatId = sc.id;
        MemoryLog.log(this, "chat", "🦸",
                "Agent Heroes: " + goal,
                finalText.length() > 120 ? finalText.substring(0, 120) + "…" : finalText, "");
    }

    private void loadSaved(String id) {
        Stores.SavedChat sc = Stores.loadChat(this, id);
        if (sc == null) return;
        currentChatId = sc.id;
        goalInput.setText(sc.title.replaceFirst("^Agent Heroes: ", ""));
        result.setText(sc.text);
        resultCard.setVisibility(View.VISIBLE);
        status.setText("Saved Agent Heroes session · tap Run to create a new delivery");
        String text = sc.text == null ? "" : sc.text;
        if (text.contains("FINAL DELIVERY\n")) {
            result.setText(text.substring(text.indexOf("FINAL DELIVERY\n") + 15));
        } else {
            result.setText(text);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public void onBackPressed() {
        if (running) {
            Api.CANCEL.set(true);
            Toast.makeText(this, "Stopping Agent Heroes…", Toast.LENGTH_SHORT).show();
        } else {
            super.onBackPressed();
        }
    }
}