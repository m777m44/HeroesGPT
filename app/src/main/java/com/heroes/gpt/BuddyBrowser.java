package com.heroes.gpt;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Background WebView browser so Heroes All can open, read, and click web pages
 * silently in the background without taking over the user's visible phone screen.
 * All extracted page text is fenced with BuddyUntrusted to mitigate prompt injection.
 */
public final class BuddyBrowser {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static WebView webView;
    private static volatile String currentUrl = "";
    private static volatile String currentTitle = "";

    private BuddyBrowser() {}

    @SuppressLint("SetJavaScriptEnabled")
    private static void ensure(Context c) {
        if (webView != null) return;
        webView = new WebView(c.getApplicationContext());
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        webView.layout(0, 0, 1080, 1920);
    }

    public static String open(Context c, String url) {
        if (url == null || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            return "Error: Only http:// and https:// URLs are allowed.";
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> err = new AtomicReference<>(null);
        MAIN.post(() -> {
            try {
                ensure(c);
                webView.setWebViewClient(new WebViewClient() {
                    @Override
                    public void onPageFinished(WebView view, String loadedUrl) {
                        currentUrl = loadedUrl != null ? loadedUrl : url;
                        currentTitle = view.getTitle() != null ? view.getTitle() : "";
                        latch.countDown();
                    }
                });
                webView.loadUrl(url);
            } catch (Throwable t) {
                err.set(t.getMessage());
                latch.countDown();
            }
        });
        try { latch.await(12, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        if (err.get() != null) return "Error opening page: " + err.get();
        return "✓ Loaded in background browser: " + BuddyUntrusted.line(currentTitle) + " (" + currentUrl + ")";
    }

    public static String readText(Context c) {
        if (webView == null) return "Background browser has no page open yet. Call browser_open first.";
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> text = new AtomicReference<>("");
        MAIN.post(() -> {
            try {
                String js = "(function(){var t=(document.body&&document.body.innerText)||'';" +
                        "var links=Array.from(document.querySelectorAll('a,button,input')).slice(0,40)" +
                        ".map(function(e,i){return '['+(i+1)+'] '+e.tagName.toLowerCase()+': '+(e.innerText||e.value||e.placeholder||e.ariaLabel||'').trim().slice(0,60);}).join('\\n');" +
                        "return (document.title||'')+'\\n---\\n'+t.slice(0,6000)+'\\n---ELEMENTS---\\n'+links;})()";
                webView.evaluateJavascript(js, val -> {
                    text.set(unescapeJs(val));
                    latch.countDown();
                });
            } catch (Throwable t) {
                text.set("Error: " + t.getMessage());
                latch.countDown();
            }
        });
        try { latch.await(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        return BuddyUntrusted.fenced("WEB_PAGE " + currentUrl, text.get());
    }

    public static String click(Context c, String query) {
        if (webView == null) return "Background browser has no page open yet.";
        String safe = (query == null ? "" : query).replace("\\", "\\\\").replace("'", "\\'");
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> res = new AtomicReference<>("Element not found.");
        MAIN.post(() -> {
            try {
                String js = "(function(){var q='" + safe + "'.toLowerCase();" +
                        "var els=Array.from(document.querySelectorAll('a,button,input[type=submit],[role=button]'));" +
                        "for(var i=0;i<els.length;i++){var t=(els[i].innerText||els[i].value||els[i].ariaLabel||'').toLowerCase();" +
                        "if(t.indexOf(q)>=0){els[i].click();return 'Clicked: '+(els[i].innerText||els[i].value||q).trim().slice(0,80);}}" +
                        "return 'Not found: '+q;})()";
                webView.evaluateJavascript(js, val -> {
                    res.set(unescapeJs(val));
                    latch.countDown();
                });
            } catch (Throwable t) {
                res.set("Error: " + t.getMessage());
                latch.countDown();
            }
        });
        try { latch.await(4, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        return res.get();
    }

    private static String unescapeJs(String raw) {
        if (raw == null || "null".equals(raw)) return "";
        String s = raw;
        if (s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2) {
            s = s.substring(1, s.length() - 1);
        }
        return s.replace("\\n", "\n").replace("\\t", "\t").replace("\\\"", "\"").replace("\\\\", "\\");
    }
}
