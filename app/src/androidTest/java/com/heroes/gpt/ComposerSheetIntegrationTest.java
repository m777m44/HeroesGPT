package com.heroes.gpt;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;

import static org.junit.Assert.*;

/** Checks that the consolidated + sheet retains the existing project and tool actions. */
@RunWith(AndroidJUnit4.class)
public class ComposerSheetIntegrationTest {
    @Test public void plusShowsToolsAndOldBarsStayHidden() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent intent = new Intent(context, ConsoleActivity.class).putExtra("v28_demo", true);
        try (ActivityScenario<ConsoleActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                assertEquals(View.GONE, activity.findViewById(R.id.con_plugins_bar).getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.con_project_bar).getVisibility());
                assertTrue(activity.findViewById(R.id.con_attach).performClick());
                try {
                    Field field = ConsoleActivity.class.getDeclaredField("activeSheet");
                    field.setAccessible(true);
                    Dialog sheet = (Dialog) field.get(activity);
                    assertNotNull(sheet);
                    assertTrue(sheet.isShowing());
                    for (int id : new int[]{R.id.attach_plugins, R.id.attach_skills,
                            R.id.attach_files, R.id.attach_project_files,
                            R.id.attach_project_preview, R.id.attach_project_build}) {
                        View button = sheet.findViewById(id);
                        assertNotNull(button);
                        assertTrue(button.isClickable());
                        if (button instanceof TextView) assertTrue(((TextView) button).getText().length() > 0);
                    }
                    sheet.dismiss();
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            });
        }
    }
}
