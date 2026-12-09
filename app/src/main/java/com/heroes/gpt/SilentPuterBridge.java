package com.heroes.gpt;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * HEROESGPT v18.0.0 — Silent Puter Keyless AI Internal Router.
 * <p>
 * Replaces the separate visible "Puter Keyless AI" UI screen with an invisible, automatic
 * routing backend integrated directly into {@link HeroesAgentsEngine}. When the user already
 * holds a valid official Puter browser cookie session in {@link CookieManager}, this bridge
 * executes keyless {@code puter.ai.chat(...)} calls headlessly as a silent fallback tier —
 * zero visible UI clutter, zero popup interruptions, zero password handling.
 */
public final class SilentPuterBridge {

    private static final String[] AUTO_MODELS = {
            "openai/gpt-4o-mini",
            "google/gemini-3.5-flash-lite",
            "qwen/qwen3-coder"
    };

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile long cooldownUntil = 0L;

    private SilentPuterBridge() {}

    /** A cookie is only a hint; authentication is verified by Puter's SDK during the attempt. */
    public static boolean hasSession() {
        if (System.currentTimeMillis() < cooldownUntil) return false;
        try {
            CookieManager cm = CookieManager.getInstance();
            String c1 = cm.getCookie("https://puter.com");
            String c2 = cm.getCookie("https://api.puter.com");
            return (c1 != null && c1.length() > 16) || (c2 != null && c2.length() > 16);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Attempts a single silent headless Puter AI completion if an official session is available.
     * Never shows dialogs or steals focus; aborts promptly on {@link Api#CANCEL} or timeout.
     */
    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    public static String tryChatSilent(Context ctx, String systemPrompt, String userPrompt, String model)
            throws Exception {
        if (ctx == null || !hasSession()) {
            throw new Exception("Puter silent route unavailable (no active session)");
        }
        if (Api.CANCEL.get()) throw new Exception("GENERATION_STOPPED");

        final String chosenModel = (model == null || model.trim().isEmpty()) ? AUTO_MODELS[0] : model.trim();
        final String combined = (systemPrompt == null || systemPrompt.trim().isEmpty())
                ? (userPrompt == null ? "" : userPrompt)
                : (systemPrompt.trim() + "\n\n---\n" + (userPrompt == null ? "" : userPrompt));

        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<String> replyRef = new AtomicReference<>("");
        final AtomicReference<String> errRef = new AtomicReference<>("");
        final WebView[] holder = {null};
        final java.util.concurrent.atomic.AtomicBoolean finished = new java.util.concurrent.atomic.AtomicBoolean(false);

        final String promptJson = JSONObject.quote(combined);
        final String modelJson = JSONObject.quote(chosenModel);
        final String html = "<!doctype html><html><head><meta charset='utf-8'>"
                + "<script src='https://js.puter.com/v2/'></script></head><body><script>"
                + "(async function(){"
                + "try{"
                + "  if(!window.puter||!puter.auth||!puter.ai){HeroesSilentPuter.onError('puter_unavailable');return;}"
                + "  var ok = await puter.auth.isSignedIn();"
                + "  if(!ok){HeroesSilentPuter.onError('not_signed_in');return;}"
                + "  var r = await puter.ai.chat(" + promptJson + ", {model:" + modelJson + "});"
                + "  var txt = (typeof r==='string')?r:(r&&r.message&&r.message.content?r.message.content:String(r||''));"
                + "  if(Array.isArray(txt)) txt = txt.map(function(x){return x.text||x;}).join('');"
                + "  if(!txt||!txt.trim()){HeroesSilentPuter.onError('empty');return;}"
                + "  HeroesSilentPuter.onDone(String(txt));"
                + "}catch(e){HeroesSilentPuter.onError(String(e&&e.message?e.message:e));}"
                + "})();</script></body></html>";

        MAIN.post(() -> {
            if (finished.get()) return;
            try {
                WebView wv = new WebView(ctx.getApplicationContext());
                holder[0] = wv;
                WebSettings ws = wv.getSettings();
                ws.setJavaScriptEnabled(true);
                ws.setDomStorageEnabled(true);
                CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true);
                wv.setWebViewClient(new WebViewClient());
                wv.addJavascriptInterface(new Object() {
                    @JavascriptInterface public void onDone(String text) {
                        replyRef.set(text == null ? "" : text.trim());
                        latch.countDown();
                    }
                    @JavascriptInterface public void onError(String err) {
                        errRef.set(err == null ? "puter_err" : err);
                        latch.countDown();
                    }
                }, "HeroesSilentPuter");
                wv.loadDataWithBaseURL("https://puter.com/", html, "text/html", "UTF-8", null);
            } catch (Throwable t) {
                errRef.set(String.valueOf(t.getMessage()));
                latch.countDown();
            }
        });

        // Always destroy the WebView, including interruption or timeout before initialization.
        try {
            long deadline = android.os.SystemClock.elapsedRealtime() + 22_000L;
            while (android.os.SystemClock.elapsedRealtime() < deadline) {
                if (Api.CANCEL.get()) break;
                if (latch.await(250L, TimeUnit.MILLISECONDS)) break;
            }
        } finally {
            finished.set(true);
            MAIN.post(() -> {
                if (holder[0] != null) {
                    try {
                        holder[0].stopLoading();
                        holder[0].destroy();
                    } catch (Throwable ignored) {}
                    holder[0] = null;
                }
            });
        }

        if (Api.CANCEL.get()) throw new Exception("GENERATION_STOPPED");
        String out = replyRef.get();
        if (out != null && !out.isEmpty()) return out;

        cooldownUntil = System.currentTimeMillis() + 180_000L;
        String err = errRef.get();
        throw new Exception("Puter silent fallback: " + (err == null || err.isEmpty() ? "timeout" : err));
    }
}
