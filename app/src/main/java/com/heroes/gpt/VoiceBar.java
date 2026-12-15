package com.heroes.gpt;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Locale;

/**
 * v54 (Buddy parity): live voice dictation bar. Tap the mic and a glass bar appears above the
 * input with partial results streaming into the field, plus ⏸/▶ Pause·Resume, ↩️ Undo,
 * 📤 Send and ✕ Cancel — hold the mic for push-to-talk and slide away to cancel.
 * Falls back to the system recognizer dialog when continuous recognition is unavailable.
 */
public final class VoiceBar {

    private final WeakReference<Activity> act;
    private final EditText input;
    private final Runnable onSend;

    private SpeechRecognizer recognizer;
    private LinearLayout bar;
    private TextView status;
    private boolean listening;
    private boolean paused;
    private String beforeText = "";
    private final StringBuilder heard = new StringBuilder();

    private VoiceBar(Activity act, EditText input, Runnable onSend) {
        this.act = new WeakReference<>(act);
        this.input = input;
        this.onSend = onSend;
    }

    /** Opens the live bar; returns false when the device has no continuous recognizer. */
    public static boolean show(Activity act, EditText input, Runnable onSend) {
        if (act == null || input == null || act.isFinishing()) return false;
        if (!SpeechRecognizer.isRecognitionAvailable(act)) return false;
        try {
            new VoiceBar(act, input, onSend).open();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void open() {
        Activity a = act.get();
        dismissBar();
        beforeText = input.getText().toString();
        heard.setLength(0);
        paused = false;

        LinearLayout host = new LinearLayout(a);
        host.setOrientation(LinearLayout.VERTICAL);
        host.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(0xF2160F22);
        bg.setStroke(1, 0x779D4EDD);
        host.setBackground(bg);
        host.setPadding((int) dp(12), (int) dp(8), (int) dp(12), (int) dp(8));

        status = new TextView(a);
        status.setText(AppLocale.isArabic(a) ? "🎙️ تحدّث الآن…" : "🎙️ Speak now…");
        status.setTextColor(0xFFC77DFF);
        status.setTextSize(13f);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setGravity(Gravity.CENTER);
        status.setMaxLines(2);
        host.addView(status, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.addView(chip(row, "⏸", () -> setPaused(!paused)));
        row.addView(chip(row, "↩️", this::undo));
        row.addView(chip(row, "📤", this::sendNow));
        row.addView(chip(row, "✕", this::close));
        host.addView(row);

        android.widget.PopupWindow pw = new android.widget.PopupWindow(host,
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, false);
        pw.setBackgroundDrawable(null);
        bar = host;
        bar.setTag(pw);

        int[] loc = new int[2];
        input.getLocationOnScreen(loc);
        pw.showAtLocation(input, Gravity.BOTTOM, 0,
                a.getResources().getDisplayMetrics().heightPixels - loc[1] + (int) dp(56));
        startListening();
    }

    private TextView chip(LinearLayout row, String label, Runnable r) {
        TextView b = new TextView(row.getContext());
        b.setText(label);
        b.setTextSize(15f);
        b.setTextColor(0xFFF2F2F8);
        b.setPadding((int) dp(14), (int) dp(8), (int) dp(14), (int) dp(8));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(0x339D4EDD);
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins((int) dp(5), 0, (int) dp(5), 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> {
            try { v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); } catch (Throwable ignored) { }
            r.run();
        });
        row.addView(b);
        return b;
    }

    private void setPaused(boolean p) {
        paused = p;
        Activity a = act.get();
        if (a == null) return;
        if (paused) {
            stopRecognizer();
            setStatus(AppLocale.isArabic(a) ? "⏸ متوقف مؤقتًا" : "⏸ Paused");
        } else {
            startListening();
        }
    }

    private void undo() {
        try {
            input.setText(beforeText);
            input.setSelection(input.getText().length());
            heard.setLength(0);
        } catch (Throwable ignored) { }
    }

    private void sendNow() {
        close();
        try {
            String spoken = heard.toString().trim();
            if (!spoken.isEmpty()) {
                String cur = input.getText().toString().trim();
                input.setText(cur.isEmpty() ? spoken : cur + " " + spoken);
                input.setSelection(input.getText().length());
            }
        } catch (Throwable ignored) { }
        if (onSend != null) onSend.run();
    }

    private void close() {
        stopRecognizer();
        dismissBar();
    }

    private void dismissBar() {
        try {
            if (bar != null && bar.getTag() instanceof android.widget.PopupWindow) {
                ((android.widget.PopupWindow) bar.getTag()).dismiss();
            }
        } catch (Throwable ignored) { }
        bar = null;
    }

    private void startListening() {
        Activity a = act.get();
        if (a == null) return;
        try {
            stopRecognizer();
            recognizer = SpeechRecognizer.createSpeechRecognizer(a);
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, AppLocale.isArabic(a) ? "ar" : Locale.getDefault().toString());
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onPartialResults(Bundle partial) { apply(partial, false); }
                @Override public void onResults(Bundle results) { apply(results, true); if (listening) startListening(); }
                @Override public void onError(int err) {
                    if (err == SpeechRecognizer.ERROR_NO_MATCH || err == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        if (listening && !paused) startListening();
                        return;
                    }
                    listening = false;
                    Activity act2 = act.get();
                    if (act2 != null && !act2.isFinishing()) {
                        Toast.makeText(act2, act2.getString(R.string.app_name) + ": voice error " + err, Toast.LENGTH_SHORT).show();
                    }
                    close();
                }
                @Override public void onReadyForSpeech(Bundle params) { listening = true; }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float rmsdB) { }
                @Override public void onBufferReceived(byte[] buffer) { }
                @Override public void onEndOfSpeech() { }
                @Override public void onEvent(int eventType, Bundle params) { }
            });
            recognizer.startListening(i);
            listening = true;
        } catch (Throwable t) {
            listening = false;
        }
    }

    private void apply(Bundle bundle, boolean done) {
        try {
            ArrayList<String> parts = bundle.getStringArrayList(
                    done ? SpeechRecognizer.RESULTS_RECOGNITION : SpeechRecognizer.RESULTS_RECOGNITION);
            ArrayList<String> partials = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            String text = parts != null && !parts.isEmpty() ? parts.get(0)
                    : partials != null && !partials.isEmpty() ? partials.get(0) : null;
            if (text == null || text.isEmpty()) return;
            heard.setLength(0);
            heard.append(beforeText.isEmpty() ? "" : beforeText + " ");
            heard.append(text);
            input.setText(heard.toString());
            input.setSelection(input.getText().length());
            setStatus(text);
        } catch (Throwable ignored) { }
    }

    private void setStatus(String s) {
        try {
            if (status != null) status.setText(s);
        } catch (Throwable ignored) { }
    }

    private void stopRecognizer() {
        try {
            if (recognizer != null) {
                recognizer.stopListening();
                recognizer.destroy();
            }
        } catch (Throwable ignored) { }
        recognizer = null;
        listening = false;
    }

    private float dp(float v) {
        Activity a = act.get();
        return v * (a == null ? 2f : a.getResources().getDisplayMetrics().density);
    }
}
