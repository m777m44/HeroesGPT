package com.heroes.gpt;

import android.view.View;
import android.content.Context;
import android.view.ContextThemeWrapper;
import android.widget.LinearLayout;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

/** A switch reflects saved credentials, never a speculative UI change. */
@RunWith(AndroidJUnit4.class)
public final class ConnectionsIntegrationTest {
    @Test public void switchOpensDetailsWithoutChangingConnection() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                Context activity = new ContextThemeWrapper(
                        InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.AppTheme);
                String token = OAuthClient.token(activity, "slack");
                String user = OAuthClient.user(activity, "slack");
                String refresh = OAuthClient.refreshToken(activity, "slack");
                try {
                    AtomicInteger calls = new AtomicInteger();
                    OAuthClient.saveToken(activity, "slack", "", "", "");
                    LinearLayout row = (LinearLayout) PluginsSheet.pluginRow(activity,
                            PluginCatalog.byId("slack"), calls::incrementAndGet);
                    GlowSwitch toggle = (GlowSwitch) row.getChildAt(2);
                    assertFalse(toggle.isChecked());
                    assertTrue(toggle.isClickable());
                    toggle.performClick();
                    assertEquals(1, calls.get());
                    assertFalse(toggle.isChecked());
                    assertFalse(OAuthClient.isConnected(activity, "slack"));
                    OAuthClient.saveToken(activity, "slack", "test-token", "tester", "");
                    row = (LinearLayout) PluginsSheet.pluginRow(activity,
                            PluginCatalog.byId("slack"), calls::incrementAndGet);
                    toggle = (GlowSwitch) row.getChildAt(2);
                    assertTrue(toggle.isChecked());
                    toggle.performClick();
                    assertEquals(2, calls.get());
                    assertTrue(toggle.isChecked());
                    assertTrue(OAuthClient.isConnected(activity, "slack"));
                    View rowView = row;
                    rowView.performClick();
                    assertEquals(3, calls.get());
                } finally {
                    OAuthClient.saveToken(activity, "slack", token, user, refresh);
                }
        });
    }
}
