package com.heroes.gpt;

import android.app.Application;
import android.content.Context;

/** حامل سياق التطبيق — يتيح للمكوّنات الثابتة (Api → QwenGuest) الوصول للسياق بأمان. */
public class App extends Application {

    private static volatile Context appContext;

    @Override
    public void onCreate() {
        super.onCreate();
        appContext = getApplicationContext();
        maybeRunSandboxSelfTest();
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
