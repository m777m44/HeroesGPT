package com.heroes.gpt;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/** Dynamic, type-aware runner for a single real OMEGA tool. */
public class OmegaToolRunnerActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Map<String, EditText> inputs = new LinkedHashMap<>();
    private OmegaTools.Tool tool;
    private TextView output;
    private TextView run;
    private volatile boolean running;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        tool = OmegaTools.byId(getIntent().getStringExtra("tool_id"));
        if (tool == null) { finish(); return; }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NexusUi.BG);
        setContentView(root);
        LinearLayout header = NexusUi.row(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(NexusUi.dp(this, 10), NexusUi.dp(this, 10),
                NexusUi.dp(this, 18), NexusUi.dp(this, 8));
        root.addView(header, NexusUi.matchWrap(this));
        header.addView(NexusUi.backButton(this));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(NexusUi.dp(this, 6), 0, 0, 0);
        header.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        titles.addView(NexusUi.text(this, tool.name, 17, NexusUi.TEXT, true));
        TextView id = NexusUi.text(this, tool.repo + "  ·  " + tool.id, 9.5f, NexusUi.CYAN, true);
        id.setPadding(0, NexusUi.dp(this, 3), 0, 0);
        titles.addView(id);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(NexusUi.dp(this, 14), NexusUi.dp(this, 4),
                NexusUi.dp(this, 14), NexusUi.dp(this, 40));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        TextView desc = NexusUi.text(this, tool.description, 12.5f, NexusUi.MUTED, false);
        desc.setPadding(0, 0, 0, NexusUi.dp(this, 12));
        content.addView(desc);
        String prefillPath = getIntent().getStringExtra("path");
        for (OmegaTools.Param p : tool.params) {
            TextView label = NexusUi.text(this, p.key.toUpperCase()
                    + (p.required ? "  *" : ""), 9.5f,
                    p.required ? NexusUi.CYAN : NexusUi.MUTED, true);
            label.setLetterSpacing(0.05f);
            label.setPadding(0, NexusUi.dp(this, 9), 0, NexusUi.dp(this, 5));
            content.addView(label);
            EditText input = new EditText(this);
            input.setHint(p.hint);
            input.setTextColor(NexusUi.TEXT);
            input.setHintTextColor(NexusUi.FAINT);
            input.setTextSize(13);
            input.setMinLines(p.multiline ? 4 : 1);
            input.setMaxLines(p.multiline ? 9 : 2);
            input.setGravity(p.multiline ? Gravity.TOP : Gravity.CENTER_VERTICAL);
            input.setSingleLine(!p.multiline);
            input.setPadding(NexusUi.dp(this, 12), NexusUi.dp(this, 11),
                    NexusUi.dp(this, 12), NexusUi.dp(this, 11));
            input.setBackground(NexusUi.rounded(NexusUi.SURFACE_2, 13, this, NexusUi.STROKE, 1));
            if (p.key.equals("path") && prefillPath != null) input.setText(prefillPath);
            if (p.key.equals("args")) input.setText("{}");
            content.addView(input, NexusUi.matchWrap(this));
            inputs.put(p.key, input);
        }
        if (tool.params.isEmpty()) {
            content.addView(NexusUi.text(this, "This tool needs no input. Tap RUN to execute it now.",
                    12, NexusUi.MINT, false));
        }

        run = NexusUi.button(this, "RUN REAL TOOL", true);
        LinearLayout.LayoutParams rlp = NexusUi.matchWrap(this);
        rlp.setMargins(0, NexusUi.dp(this, 16), 0, NexusUi.dp(this, 8));
        content.addView(run, rlp);
        run.setOnClickListener(v -> execute());

        LinearLayout outputActions = NexusUi.row(this);
        content.addView(outputActions, NexusUi.matchWrap(this));
        smallAction(outputActions, "COPY OUTPUT", v -> {
            String text = output.getText().toString();
            if (text.isEmpty()) return;
            Utils.copy(this, text);
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        });
        smallAction(outputActions, "SHARE", v -> {
            String text = output.getText().toString();
            if (text.isEmpty()) return;
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, tool.name);
            send.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(send, "Share tool output"));
        });

        output = new TextView(this);
        output.setTextIsSelectable(true);
        output.setTextColor(NexusUi.TEXT);
        output.setTextSize(12);
        output.setTypeface(android.graphics.Typeface.MONOSPACE);
        output.setLineSpacing(NexusUi.dp(this, 2), 1.05f);
        output.setPadding(NexusUi.dp(this, 14), NexusUi.dp(this, 14),
                NexusUi.dp(this, 14), NexusUi.dp(this, 14));
        output.setBackground(NexusUi.rounded(0xFF080D18, 15, this, NexusUi.STROKE, 1));
        LinearLayout.LayoutParams olp = NexusUi.matchWrap(this);
        olp.setMargins(0, NexusUi.dp(this, 12), 0, 0);
        content.addView(output, olp);
        output.setText("● READY · no request has run yet");
    }

    private void smallAction(LinearLayout row, String label, View.OnClickListener click) {
        TextView b = NexusUi.button(this, label, false);
        b.setTextSize(10);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMarginEnd(NexusUi.dp(this, 6));
        row.addView(b, lp);
    }

    private void execute() {
        if (running) return;
        final JSONObject args = new JSONObject();
        try {
            for (OmegaTools.Param p : tool.params) {
                String v = inputs.get(p.key).getText().toString();
                if (p.required && v.trim().isEmpty()) {
                    inputs.get(p.key).setError("Required: " + p.key);
                    return;
                }
                if (!v.isEmpty()) args.put(p.key, v);
            }
        } catch (Exception e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        running = true;
        run.setEnabled(false);
        run.setAlpha(0.5f);
        output.setText("● START · " + tool.id + "\n");
        new Thread(() -> {
            try {
                String result = OmegaTools.run(this, tool.id, args);
                String shown = result.length() > 350000 ? result.substring(0, 350000)
                        + "\n\n… Preview limit reached; full operation completed." : result;
                ui.post(() -> output.append("● TOOL_RESULT · bytes=" + result.length() + "\n"));
                int chunk = 1200;
                for (int i = 0; i < shown.length(); i += chunk) {
                    final String part = shown.substring(i, Math.min(shown.length(), i + chunk));
                    ui.post(() -> output.append(part));
                }
                ui.post(() -> output.append("\n● DONE · " + tool.id));
            } catch (Exception e) {
                ui.post(() -> output.append("● ERROR · " + e.getMessage()));
            } finally {
                ui.post(() -> { running = false; run.setEnabled(true); run.setAlpha(1f); });
            }
        }).start();
    }
}
