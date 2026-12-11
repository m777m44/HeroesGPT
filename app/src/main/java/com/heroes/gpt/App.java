package com.heroes.gpt;

import android.app.Application;
import android.content.Context;

/** حامل سياق التطبيق — يتيح للمكوّنات الثابتة (Api → QwenGuest) الوصول للسياق بأمان. */
public class App extends Application {

    private static volatile Context appContext;

    @Override
    public void onCreate() {
        // v32: the DNS fallback asks the network, so it is never used on the UI thread.
        DnsFallback.mustNotBlock = () -> android.os.Looper.myLooper() == android.os.Looper.getMainLooper();
        super.onCreate();
        appContext = getApplicationContext();
        maybeRunSandboxSelfTest();
        sealStoredSecrets();
    }

    /**
     * v31: credentials saved by older versions (sign-in tokens, client secrets, MCP server
     * tokens) are encrypted with a key in the Android Keystore, off the main thread.
     */
    private void sealStoredSecrets() {
        try {
            Thread t = new Thread(() -> {
                try {
                    Stores.sealLegacySecrets(getApplicationContext());
                } catch (Throwable ignored) {
                }
            }, "heroes-seal-secrets");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
        } catch (Throwable ignored) {
        }
    }

    /**
     * CI hook (debuggable builds only): when {@code files/sandbox-selftest.request} exists the
     * Linux sandbox is exercised end-to-end and a report is written next to it. Release builds
     * never enter this path.
     */
    private void maybeRunSandboxSelfTest() {
        try {
            boolean debuggable = (getApplicationInfo().flags
                    & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            if (!debuggable) return;
            final java.io.File request = new java.io.File(getFilesDir(), "sandbox-selftest.request");
            if (!request.exists()) return;
            if (!request.delete()) return;
            Thread t = new Thread(() -> {
                try {
                    LinuxSandbox.selfTest(getApplicationContext());
                } catch (Throwable ignored) {
                }
            }, "heroes-sandbox-selftest");
            t.setDaemon(true);
            t.start();
        } catch (Throwable ignored) {
        }
    }

    public static Context context() {
        return appContext;
    }
}
