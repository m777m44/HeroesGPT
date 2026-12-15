package com.heroes.gpt;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

/** Verifies the actual Android view, not the unrelated multi-session acceptance scenario. */
@RunWith(AndroidJUnit4.class)
public class PlanCardIntegrationTest {
    private static void collect(View v, List<ProgressBar> bars, List<String> texts) {
        if (v instanceof ProgressBar) bars.add((ProgressBar) v);
        if (v instanceof TextView) texts.add(((TextView) v).getText().toString());
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), bars, texts);
        }
    }

    @Test public void planCardUsesReportedProgressAndFolds() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            LinearLayout host = new LinearLayout(context);
            Set<String> collapsed = new HashSet<>();
            PlanProgress tracker = new PlanProgress(new String[]{"Analysis", "Optional", "Build"});
            tracker.activate(0, "Architect A");
            tracker.activate(2, "Builder B");
            PlanParser.Plan plan = tracker.plan();
            PlanCardView.bind(host, plan, "test", collapsed, null);

            List<ProgressBar> bars = new ArrayList<>();
            List<String> texts = new ArrayList<>();
            collect(host, bars, texts);
            assertEquals(4, bars.size());
            assertEquals(33, bars.get(0).getProgress());
            assertEquals(100, bars.get(1).getProgress());
            assertEquals(0, bars.get(2).getProgress());
            assertTrue(bars.get(3).isIndeterminate());
            assertTrue(texts.contains("Builder B"));

            collapsed.add("test");
            PlanCardView.bind(host, plan, "test", collapsed, null);
            bars.clear(); texts.clear();
            collect(host, bars, texts);
            assertEquals(1, bars.size());
            assertEquals(33, bars.get(0).getProgress());
            assertFalse(texts.contains("Builder B"));

            PlanCardView.bind(host, null, "test", collapsed, null);
            assertEquals(View.GONE, host.getVisibility());
        });
    }
}
