package com.heroes.gpt;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;

/**
 * Puter.js — ربط رسمي بلا API keys: المستخدم يسجّل الدخول في Puter
 * ويستخدم رصيده/باقته المجانية مباشرة. لا نلمس كلمة المرور ولا نستخرج رموزًا.
 */
public class PuterActivity extends Activity {

    private static final String[] MODELS = {
            "openai/gpt-5.4-nano",
            "z-ai/glm-5.3",
            "qwen/qwen3-coder",
            "google/gemini-3.5-flash-lite",
            "anthropic/claude-sonnet-5-5",
            "openai/gpt-4o-mini"
    };

    private final Handler ui = new Handler(Looper.getMainLooper());
    private WebView web;
    private TextView status;
    private TextView signIn;
    private TextView output;
    private boolean signedIn = false;
    private boolean ready = false;
    private int requestSeq = 0;
    private String lastAnswer = "";

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashCatcher.install(this);
        try {
            setContentView(R.layout.activity_puter);
            CrashCatcher.reportIfCrashed(this);
        } catch (Throwable t) {
            CrashCatcher.showErrorScreen(this, t);
            return;
        }
        status = findViewById(R.id.puter_status);
        signIn = findViewById(R.id.puter_signin);
        output = findViewById(R.id.puter_output);
        web = findViewById(R.id.puter_web);
        configureWeb(web);
        web.addJavascriptInterface(new Bridge(), "HeroesAndroid");
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new BrowserChrome(web));
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);

        Spinner spinner = findViewById(R.id.puter_model);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, MODELS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        ThemeWrapper.spinner(spinner);
        String requestedModel = getIntent().getStringExtra("model");
        if (requestedModel != null && !requestedModel.isEmpty()) {
            for (int i = 0; i < MODELS.length; i++) {
                if (MODELS[i].equals(requestedModel)) {
                    spinner.setSelection(i);
                    break;
                }
            }
        }

        findViewById(R.id.puter_back).setOnClickListener(v -> finish());
        signIn.setOnClickListener(v -> {
            if (!ready) {
                Toast.makeText(this, "Puter is still loading…", Toast.LENGTH_SHORT).show();
                return;
            }
            if (signedIn) eval("window.HeroesPuter.signOut()");
            else eval("window.HeroesPuter.signIn()");
        });
        findViewById(R.id.puter_send).setOnClickListener(v -> sendPrompt());
        findViewById(R.id.puter_copy).setOnClickListener(v -> {
            if (lastAnswer.isEmpty()) return;
            Utils.copy(this, lastAnswer);
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        });

        web.loadDataWithBaseURL("https://puter.com", html(), "text/html", "UTF-8", null);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWeb(WebView w) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setMediaPlaybackRequiresUserGesture(false);
    }

    private String html() {
        return """
                <!doctype html>
                <html><head>
                <meta name='viewport' content='width=device-width,initial-scale=1'>
                <script src='https://js.puter.com/v2/'></script>
                <style>
                html,body{margin:0;background:#242424;color:#A3A09A;font-family:sans-serif}
                body{display:flex;align-items:center;justify-content:center;height:100vh;font-size:13px}
                b{color:#F4F2EE}
                </style></head><body>
                <div><b>Puter secure runtime</b><br>Official SDK · user-authenticated · no app API key</div>
                <script>
                function enc(v){try{return btoa(unescape(encodeURIComponent(v)))}catch(e){return btoa(v)}}
                function plain(r){
                  if(r==null)return '';
                  if(typeof r==='string')return r;
                  if(r.text)return String(r.text);
                  if(r.message&&r.message.content){
                    var c=r.message.content;
                    if(Array.isArray(c))return c.map(function(x){return x.text||''}).join('\n');
                    return String(c);
                  }
                  try{return JSON.stringify(r)}catch(e){return String(r)}
                }
                window.HeroesPuter={
                  init:function(){
                    try{HeroesAndroid.onStatus(enc('Ready'))}catch(e){}
                    this.refresh();
                  },
                  refresh:function(){
                    try{
                      if(puter.auth.isSignedIn()){
                        var u=puter.auth.getUser();
                        Promise.resolve(u).then(function(x){
                          HeroesAndroid.onUser(enc(x&&x.username?x.username:'Puter user'));
                        });
                      }else{
                        HeroesAndroid.onUser(enc(''));
                      }
                    }catch(e){HeroesAndroid.onStatus(enc('Sign in to Puter'))}
                  },
                  signIn:function(){
                    puter.auth.signIn().then(function(){HeroesPuter.refresh()})
                    .catch(function(e){HeroesAndroid.onStatus(enc('Sign-in cancelled'))});
                  },
                  signOut:function(){
                    Promise.resolve(puter.auth.signOut()).then(function(){HeroesPuter.refresh()})
                    .catch(function(e){HeroesPuter.refresh()});
                  },
                  ask:function(id,prompt,model){
                    HeroesAndroid.onBusy(true);
                    puter.ai.chat(prompt,{model:model}).then(function(r){
                      HeroesAndroid.onResult(id,enc(plain(r)));
                    }).catch(function(e){
                      HeroesAndroid.onError(id,enc(e&&e.message?e.message:String(e)));
                    });
                  }
                };
                window.addEventListener('load',function(){HeroesPuter.init()});
                </script></body></html>
                """;
    }

    private void eval(String js) {
        web.evaluateJavascript(js, null);
    }

    private void sendPrompt() {
        if (!ready) {
            Toast.makeText(this, "Puter is still loading…", Toast.LENGTH_SHORT).show();
            return;
        }
        EditText input = findViewById(R.id.puter_prompt);
        String prompt = input.getText().toString().trim();
        if (prompt.isEmpty()) return;
        if (!signedIn) {
            status.setText("Please sign in to use your free Puter allowance");
            eval("window.HeroesPuter.signIn()");
            return;
        }
        String model = (String) ((Spinner) findViewById(R.id.puter_model)).getSelectedItem();
        int id = ++requestSeq;
        output.setText("Thinking with " + model + "…");
        eval("window.HeroesPuter.ask(" + id + "," + JSONObject.quote(prompt) + ","
                + JSONObject.quote(model) + ")");
    }

    private static String decode(String value) {
        try {
            return new String(Base64.decode(value, Base64.DEFAULT), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return value;
        }
    }

    private class Bridge {
        @JavascriptInterface
        public void onStatus(String value) {
            String msg = decode(value);
            ui.post(() -> {
                ready = true;
                status.setText(msg);
            });
        }

        @JavascriptInterface
        public void onUser(String value) {
            String user = decode(value);
            ui.post(() -> {
                signedIn = !user.isEmpty();
                signIn.setText(signedIn ? "Sign out" : "Sign in");
                status.setText(signedIn ? "Connected as " + user + " · free user allowance"
                        : "Signed out · no API key required");
            });
        }

        @JavascriptInterface
        public void onBusy(boolean busy) {
            ui.post(() -> signIn.setEnabled(!busy));
        }

        @JavascriptInterface
        public void onResult(int id, String value) {
            String answer = decode(value);
            ui.post(() -> {
                lastAnswer = answer;
                output.setText(answer);
                signIn.setEnabled(true);
                Stores.saveChat(PuterActivity.this,
                        "Puter: " + (answer.length() > 28 ? answer.substring(0, 28) + "…" : answer),
                        answer);
            });
        }

        @JavascriptInterface
        public void onError(int id, String value) {
            String err = decode(value);
            ui.post(() -> {
                output.setText("⚠️ " + err);
                signIn.setEnabled(true);
            });
        }
    }

    private class BrowserChrome extends WebChromeClient {
        private final WebView parent;
        private Dialog popupDialog;
        private WebView popup;

        BrowserChrome(WebView parent) { this.parent = parent; }

        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture,
                                      android.os.Message resultMsg) {
            popup = new WebView(PuterActivity.this);
            configureWeb(popup);
            popup.setWebViewClient(new WebViewClient());
            popup.setWebChromeClient(new WebChromeClient() {
                @Override public void onCloseWindow(WebView window) {
                    if (popupDialog != null) popupDialog.dismiss();
                }
            });
            popupDialog = new Dialog(PuterActivity.this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            popupDialog.setContentView(popup);
            popupDialog.setOnDismissListener(d -> {
                if (popup != null) {
                    popup.destroy();
                    popup = null;
                }
            });
            popupDialog.show();
            WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
            transport.setWebView(popup);
            resultMsg.sendToTarget();
            return true;
        }

        @Override
        public void onCloseWindow(WebView window) {
            if (popupDialog != null) popupDialog.dismiss();
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.removeJavascriptInterface("HeroesAndroid");
            web.destroy();
        }
        super.onDestroy();
    }
}