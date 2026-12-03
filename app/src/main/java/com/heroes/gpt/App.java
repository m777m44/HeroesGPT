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
    }

    public static Context context() {
        return appContext;
    }
}
