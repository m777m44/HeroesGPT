package com.heroes.gpt;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.ContextThemeWrapper;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class ProjectWebPreviewTest {
    private static CodeArtifacts.Artifact file(String path, String content) {
        CodeArtifacts.Artifact a = new CodeArtifacts.Artifact();
        a.id = path; a.fileName = path; a.content = content;
        return a;
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Test public void servesEntryStylesAndModuleDependencies() throws Exception {
        ProjectWebPreview project = ProjectWebPreview.create(Arrays.asList(
                file("web/index.html", "<html><head><link rel='stylesheet' href='css/app.css'></head><body><div id='app'>Loading</div><script type='module' src='js/main.js'></script></body></html>"),
                file("web/css/app.css", "#app { color: rgb(12, 34, 56); }"),
                file("web/js/main.js", "import {message} from './dep.js'; document.getElementById('app').textContent=message; console.log('PREVIEW_RESULT:'+message+':'+getComputedStyle(document.getElementById('app')).color);"),
                file("web/js/dep.js", "export const message = 'module-ok';")
        ), null);
        assertEquals("web/index.html", project.entry());
        CountDownLatch latch = new CountDownLatch(1);
        String[] result = {""};
        WebView[] web = {null};
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                Context c = new ContextThemeWrapper(InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.AppTheme);
                web[0] = new WebView(c);
                web[0].getSettings().setJavaScriptEnabled(true);
                web[0].setWebViewClient(new ProjectWebClient(project));
                web[0].setWebChromeClient(new WebChromeClient() {
                    @Override public boolean onConsoleMessage(ConsoleMessage message) {
                        if (message.message().startsWith("PREVIEW_RESULT:")) {
                            result[0] = message.message();
                            latch.countDown();
                        }
                        return true;
                    }
                });
                web[0].loadUrl(ProjectWebClient.url(project.entry()));
            });
            assertTrue("module executed", latch.await(20, TimeUnit.SECONDS));
            assertEquals("PREVIEW_RESULT:module-ok:rgb(12, 34, 56)", result[0]);
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                if (web[0] != null) web[0].destroy();
            });
        }
    }
}
