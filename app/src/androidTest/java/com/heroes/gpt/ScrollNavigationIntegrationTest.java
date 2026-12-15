package com.heroes.gpt;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.ListView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

/** Actual list and button behavior; does not claim an animation frame-rate measurement. */
@RunWith(AndroidJUnit4.class)
public class ScrollNavigationIntegrationTest {
    private static void waitUntil(ActivityScenario<ConsoleActivity> scenario,
                                  java.util.function.Predicate<ConsoleActivity> condition) throws Exception {
        long deadline = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < deadline) {
            AtomicBoolean met = new AtomicBoolean();
            scenario.onActivity(a -> met.set(condition.test(a)));
            if (met.get()) return;
            Thread.sleep(100);
        }
        fail("Timed out waiting for scroll state");
    }

    @Test public void singleCenteredButtonReturnsToLatest() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent intent = new Intent(context, ConsoleActivity.class).putExtra("v28_demo", true);
        try (ActivityScenario<ConsoleActivity> scenario = ActivityScenario.launch(intent)) {
            waitUntil(scenario, a -> {
                ListView list = a.findViewById(R.id.con_list);
                return list != null && list.getCount() > 0 && list.getHeight() > 0;
            });
            scenario.onActivity(a -> {
                ListView list = a.findViewById(R.id.con_list);
                list.setSelectionFromTop(0, 0);
            });
            waitUntil(scenario, a -> {
                ListView list = a.findViewById(R.id.con_list);
                View down = a.findViewById(R.id.con_scroll_bottom);
                return list.canScrollVertically(1) && down.getVisibility() == View.VISIBLE
                        && down.getAlpha() > .9f;
            });
            scenario.onActivity(a -> {
                ListView list = a.findViewById(R.id.con_list);
                View down = a.findViewById(R.id.con_scroll_bottom);
                int[] listLoc = new int[2], downLoc = new int[2];
                list.getLocationOnScreen(listLoc); down.getLocationOnScreen(downLoc);
                assertEquals(listLoc[0] + list.getWidth() / 2,
                        downLoc[0] + down.getWidth() / 2, 3);
                assertEquals(0, a.getResources().getIdentifier("con_scroll_top", "id", a.getPackageName()));
                assertTrue(down.performClick());
            });
            waitUntil(scenario, a -> {
                ListView list = a.findViewById(R.id.con_list);
                View down = a.findViewById(R.id.con_scroll_bottom);
                return !list.canScrollVertically(1) && down.getVisibility() != View.VISIBLE;
            });
        }
    }
}
