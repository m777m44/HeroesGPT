package com.heroes.gpt;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** AndroidHarness-centered Plan / Act / Explore / Review / Swarm agent console. */
public class OmegaAgentActivity extends Activity {
    private static final int REQ_SPEECH = 7104;
    private static final int REQ_AUDIO = 7105;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final String[] modes = {"PLAN", "ACT", "EXPLORE", "REVIEW", "SWARM"};
    private final List<TextView> modeButtons = new ArrayList<>();
    private String mode = "PLAN";
    private String selectedTool = "harness.plan";
    private EditText goal, source, args;
    private TextView output, run, voiceState, toolPicker;
    private TextToSpeech tts;
    private boolean ttsReady, voiceReplies;
    private volatile boolean running;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NexusUi.BG);
        setContentView(root);
        LinearLayout header = NexusUi.row(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(NexusUi.dp(this, 10), NexusUi.dp(this, 10),
                NexusUi.dp(this, 18), NexusUi.dp(this, 7));
        root.addView(header, NexusUi.matchWrap(this));
        header.addView(NexusUi.backButton(this));
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.setPadding(NexusUi.dp(this, 6), 0, 0, 0);
        header.addView(ht, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ht.addView(NexusUi.text(this, "ANDROIDHARNESS CORE", 18, NexusUi.TEXT, true));
        TextView sub = NexusUi.text(this, "PLAN · ACT · EXPLORE · REVIEW · SWARM", 9, NexusUi.CYAN, true);
        sub.setLetterSpacing(0.07f);
        ht.addView(sub);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(NexusUi.dp(this, 14), NexusUi.dp(this, 3),
                NexusUi.dp(this, 14), NexusUi.dp(this, 40));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        content.addView(modeRow, NexusUi.matchWrap(this));
        for (String m : modes) {
            TextView b = NexusUi.button(this, m, false);
            b.setTextSize(9.5f);
            b.setPadding(NexusUi.dp(this, 4), NexusUi.dp(this, 10),
                    NexusUi.dp(this, 4), NexusUi.dp(this, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            lp.setMarginEnd(NexusUi.dp(this, 4));
            modeRow.addView(b, lp);
            b.setOnClickListener(v -> selectMode(m));
            modeButtons.add(b);
        }
        selectMode("PLAN");

        content.addView(label("GOAL / COMMAND"));
        goal = field("Describe the real outcome you want…", true);
        content.addView(goal, NexusUi.matchWrap(this));

        LinearLayout voiceRow = NexusUi.row(this);
        voiceRow.setPadding(0, NexusUi.dp(this, 9), 0, 0);
        content.addView(voiceRow, NexusUi.matchWrap(this));
        smallButton(voiceRow, "🎙 SPEAK", v -> startSpeech());
        voiceState = smallButton(voiceRow, "VOICE REPLY: OFF", v -> toggleTts());
        smallButton(voiceRow, "RESTORE", v -> restoreCheckpoint());

        content.addView(label("ACT TOOL · visible tool id"));
        toolPicker = NexusUi.button(this, selectedTool + "  ▾", false);
        toolPicker.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        content.addView(toolPicker, NexusUi.matchWrap(this));
        toolPicker.setOnClickListener(v -> chooseTool());

        content.addView(label("TOOL ARGUMENTS · JSON object"));
        args = field("{\"key\":\"value\"}", true);
        args.setText("{}");
        content.addView(args, NexusUi.matchWrap(this));

        content.addView(label("REVIEW / SWARM SOURCE · optional"));
        source = field("Paste source for review, or leave empty for goal-only swarm.", true);
        content.addView(source, NexusUi.matchWrap(this));

        run = NexusUi.button(this, "EXECUTE " + mode, true);
        LinearLayout.LayoutParams rlp = NexusUi.matchWrap(this);
        rlp.setMargins(0, NexusUi.dp(this, 16), 0, NexusUi.dp(this, 8));
        content.addView(run, rlp);
        run.setOnClickListener(v -> execute());
        TextView note = NexusUi.text(this,
                "ACT executes the exact tool and JSON shown above. SWARM launches parallel native workers. Every run saves a restorable checkpoint. Voice uses Android's free speech services.",
                11, NexusUi.MUTED, false);
        note.setPadding(0, 0, 0, NexusUi.dp(this, 12));
        content.addView(note);

        output = new TextView(this);
        output.setTextIsSelectable(true);
        output.setTextColor(NexusUi.TEXT);
        output.setTextSize(12);
        output.setTypeface(android.graphics.Typeface.MONOSPACE);
        output.setPadding(NexusUi.dp(this, 14), NexusUi.dp(this, 14),
                NexusUi.dp(this, 14), NexusUi.dp(this, 14));
        output.setBackground(NexusUi.rounded(0xFF080D18, 15, this, NexusUi.STROKE, 1));
        content.addView(output, NexusUi.matchWrap(this));
        output.setText("● READY · AndroidHarness OMEGA runtime\n● " + OmegaTools.count()
                + " registered executable tools\n● " + OmegaTools.sourceFileCount(this)
                + " bundled source files");
        if (getIntent().getBooleanExtra("voice", false)) startSpeech();
    }

    private TextView label(String text) {
        TextView t = NexusUi.text(this, text, 9.5f, NexusUi.MUTED, true);
        t.setLetterSpacing(0.05f);
        t.setPadding(0, NexusUi.dp(this, 12), 0, NexusUi.dp(this, 5));
        return t;
    }

    private EditText field(String hint, boolean multi) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(NexusUi.TEXT);
        e.setHintTextColor(NexusUi.FAINT);
        e.setTextSize(13);
        e.setMinLines(multi ? 3 : 1);
        e.setMaxLines(multi ? 8 : 2);
        e.setGravity(multi ? Gravity.TOP : Gravity.CENTER_VERTICAL);
        e.setSingleLine(!multi);
        e.setPadding(NexusUi.dp(this, 12), NexusUi.dp(this, 11),
                NexusUi.dp(this, 12), NexusUi.dp(this, 11));
        e.setBackground(NexusUi.rounded(NexusUi.SURFACE_2, 13, this, NexusUi.STROKE, 1));
        return e;
    }

    private TextView smallButton(LinearLayout row, String text, View.OnClickListener click) {
        TextView b = NexusUi.button(this, text, false);
        b.setTextSize(9.5f);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMarginEnd(NexusUi.dp(this, 5));
        row.addView(b, lp);
        return b;
    }

    private void selectMode(String m) {
        mode = m;
        for (int i = 0; i < modes.length; i++) {
            TextView b = modeButtons.get(i);
            boolean active = modes[i].equals(m);
            b.setTextColor(active ? NexusUi.BG : NexusUi.TEXT);
            b.setBackground(active ? NexusUi.gradient(NexusUi.CYAN, NexusUi.VIOLET, 13, this)
                    : NexusUi.rounded(NexusUi.SURFACE_2, 13, this, NexusUi.STROKE, 1));
        }
        if (run != null) run.setText("EXECUTE " + mode);
    }

    private void chooseTool() {
        List<OmegaTools.Tool> tools = OmegaTools.tools();
        String[] ids = new String[tools.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = tools.get(i).id;
        new AlertDialog.Builder(this).setTitle("Choose real ACT tool")
                .setItems(ids, (d, which) -> {
                    selectedTool = ids[which];
                    toolPicker.setText(selectedTool + "  ▾");
                    OmegaTools.Tool t = OmegaTools.byId(selectedTool);
                    JSONObject template = new JSONObject();
                    try {
                        for (OmegaTools.Param p : t.params) template.put(p.key, "");
                    } catch (Exception ignored) { }
                    args.setText(template.toString());
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private void execute() {
        if (running) return;
        final String goalText = goal.getText().toString().trim();
        if (goalText.isEmpty() && !"ACT".equals(mode)) {
            goal.setError("Describe a goal");
            return;
        }
        final JSONObject toolArgs;
        try {
            String raw = args.getText().toString().trim();
            toolArgs = raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
        } catch (Exception e) {
            args.setError("Invalid JSON: " + e.getMessage());
            return;
        }
        final String sourceText = source.getText().toString();
        running = true;
        run.setEnabled(false);
        run.setAlpha(0.5f);
        output.setText("● START · mode=" + mode + "\n");
        new Thread(() -> {
            try {
                JSONObject a = new JSONObject();
                String result;
                switch (mode) {
                    case "PLAN":
                        a.put("goal", goalText);
                        result = OmegaTools.run(this, "harness.plan", a);
                        break;
                    case "ACT":
                        a.put("tool", selectedTool).put("args", toolArgs);
                        result = OmegaTools.run(this, "harness.act", a);
                        break;
                    case "EXPLORE":
                        a.put("query", goalText);
                        result = OmegaTools.run(this, "harness.explore", a);
                        break;
                    case "REVIEW":
                        a.put("source", sourceText.isEmpty() ? goalText : sourceText);
                        result = OmegaTools.run(this, "harness.review", a);
                        break;
                    default:
                        a.put("goal", goalText).put("source", sourceText);
                        result = OmegaTools.run(this, "harness.swarm", a);
                        break;
                }
                appendStream(result);
                JSONObject state = new JSONObject().put("mode", mode).put("goal", goalText)
                        .put("tool", selectedTool).put("args", toolArgs).put("result", result)
                        .put("saved_at", OmegaSupport.now());
                OmegaTools.run(this, "harness.checkpoint.save", new JSONObject()
                        .put("name", "omega-" + mode.toLowerCase(Locale.US) + "-"
                                + System.currentTimeMillis())
                        .put("state", state.toString()));
                ui.post(() -> output.append("\n● CHECKPOINT SAVED · resumable"));
                if (voiceReplies) speak(result);
            } catch (Exception e) {
                ui.post(() -> output.append("● ERROR · " + e.getMessage()));
            } finally {
                ui.post(() -> { running = false; run.setEnabled(true); run.setAlpha(1f); });
            }
        }).start();
    }

    private void appendStream(String result) {
        int chunk = 1100;
        for (int i = 0; i < result.length(); i += chunk) {
            String part = result.substring(i, Math.min(result.length(), i + chunk));
            ui.post(() -> output.append(part));
        }
    }

    private void restoreCheckpoint() {
        new Thread(() -> {
            try {
                JSONObject list = new JSONObject(OmegaTools.run(this,
                        "harness.checkpoint.list", new JSONObject()));
                org.json.JSONArray cps = list.optJSONArray("checkpoints");
                if (cps == null || cps.length() == 0) throw new Exception("No checkpoints saved yet.");
                String id = cps.getJSONObject(cps.length() - 1).optString("id");
                String restored = OmegaTools.run(this, "harness.checkpoint.restore",
                        new JSONObject().put("id", id));
                JSONObject cp = new JSONObject(restored);
                String state = cp.optString("state", "");
                ui.post(() -> {
                    output.append("\n● RESTORED · " + id + "\n" + restored);
                    try {
                        JSONObject s = new JSONObject(state);
                        goal.setText(s.optString("goal", ""));
                        selectedTool = s.optString("tool", selectedTool);
                        toolPicker.setText(selectedTool + "  ▾");
                        args.setText(s.optJSONObject("args") == null ? "{}"
                                : s.getJSONObject("args").toString());
                        String m = s.optString("mode", "PLAN");
                        selectMode(m);
                    } catch (Exception ignored) { }
                });
            } catch (Exception e) {
                ui.post(() -> output.append("\n● RESTORE ERROR · " + e.getMessage()));
            }
        }).start();
    }

    private void startSpeech() {
        if (android.os.Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
            return;
        }
        launchSpeech();
    }

    private void launchSpeech() {
        try {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a goal for AndroidHarness");
            startActivityForResult(i, REQ_SPEECH);
        } catch (Exception e) {
            Toast.makeText(this, "No free speech recognizer is available on this device.",
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_AUDIO && grantResults.length > 0
                && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            launchSpeech();
        } else if (requestCode == REQ_AUDIO) {
            Toast.makeText(this, "Microphone permission is required for voice input.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void toggleTts() {
        voiceReplies = !voiceReplies;
        if (voiceReplies && tts == null) {
            tts = new TextToSpeech(getApplicationContext(), status -> {
                ttsReady = status == TextToSpeech.SUCCESS;
                if (ttsReady) tts.setLanguage(Locale.getDefault());
            });
        }
        voiceState.setText(voiceReplies ? "VOICE REPLY: ON" : "VOICE REPLY: OFF");
        voiceState.setTextColor(voiceReplies ? NexusUi.MINT : NexusUi.TEXT);
    }

    private void speak(String text) {
        if (!voiceReplies || tts == null || !ttsReady || text == null) return;
        String clean = text.replaceAll("[{}\\[\\]\\\"`]", " ").replaceAll("\\s+", " ");
        if (clean.length() > 700) clean = clean.substring(0, 700);
        final String spoken = clean;
        ui.post(() -> tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "omega-result"));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_SPEECH || resultCode != RESULT_OK || data == null) return;
        ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (matches == null || matches.isEmpty()) return;
        goal.setText(matches.get(0));
        voiceReplies = true;
        voiceState.setText("VOICE REPLY: ON");
        voiceState.setTextColor(NexusUi.MINT);
        if (tts == null) {
            tts = new TextToSpeech(getApplicationContext(), status -> {
                ttsReady = status == TextToSpeech.SUCCESS;
                if (ttsReady) tts.setLanguage(Locale.getDefault());
            });
        }
        execute();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
