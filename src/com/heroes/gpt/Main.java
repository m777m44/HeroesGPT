package com.heroes.gpt;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * HEROESGPT demo screen for the no-Gradle build (aapt2 + javac + d8): one pure-SDK activity,
 * no androidx and no R.* resources, so the pipeline can compile it with android.jar alone.
 */
public class Main extends Activity {

    private LinearLayout chatList;
    private EditText input;
    private final List<String> messages = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0E1116"));
        root.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView title = new TextView(this);
        title.setText("HEROESGPT");
        title.setTextSize(22f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.parseColor("#3FD8C2"));
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        chatList = new LinearLayout(this);
        chatList.setOrientation(LinearLayout.VERTICAL);
        chatList.setPadding(0, dp(12), 0, dp(12));
        scroller.addView(chatList, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroller, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        input = new EditText(this);
        input.setHint("اكتب رسالتك…");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.parseColor("#6B7A88"));
        input.setTextSize(15f);
        bar.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button send = new Button(this);
        send.setText("إرسال");
        send.setTextColor(Color.parseColor("#06231F"));
        send.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                send();
            }
        });
        bar.addView(send, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addBubble("مرحبًا! أنا HEROESGPT — هذه شاشة تجربة البناء السريع بدون Gradle.", false);
        setContentView(root);
    }

    private void send() {
        CharSequence text = input.getText();
        if (TextUtils.isEmpty(text)) return;
        String msg = text.toString();
        input.setText("");
        addBubble(msg, true);
        addBubble("وصلت رسالتك ✅ — الوكلاء جاهزون.", false);
    }

    private void addBubble(String text, boolean user) {
        TextView bubble = new TextView(this);
        bubble.setText(text);
        bubble.setTextSize(15f);
        bubble.setPadding(dp(12), dp(8), dp(12), dp(8));
        bubble.setTextColor(user ? Color.parseColor("#06231F") : Color.parseColor("#E8F4F2"));
        bubble.setBackgroundColor(user ? Color.parseColor("#3FD8C2") : Color.parseColor("#1A222B"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        lp.gravity = user ? Gravity.END : Gravity.START;
        bubble.setLayoutParams(lp);
        chatList.addView(bubble);
        chatList.post(new Runnable() {
            @Override public void run() { chatList.requestLayout(); }
        });
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
