package com.heroes.gpt;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Collections;
import static org.junit.Assert.*;

/** Exercises bundled references, persisted preferences and actual prompt assembly on Android. */
@RunWith(AndroidJUnit4.class)
public final class SkillsIntegrationTest {
    @Test public void referencesRespectSwitchAndAutoMode() {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String oldAuto = Stores.setting(c, "skills_auto");
        String oldDisabled = Stores.setting(c, "skill_references_disabled");
        String oldSkills = Stores.setting(c, "skills_disabled");
        String oldMigration = Stores.setting(c, "skill_references_migrated");
        boolean cancelled = Api.CANCEL.get();
        try {
            Api.CANCEL.set(false);
            Stores.setSetting(c, "skills_auto", "1");
            Stores.setSetting(c, "skill_references_disabled", "");
            Stores.setSetting(c, "skills_disabled", "accessibility");
            Stores.setSetting(c, "skill_references_migrated", "");
            assertTrue("previous opt-out is migrated", SkillsSheet.disabledReferences(c).contains("accessibility"));
            Stores.setSetting(c, "skills_disabled", "");
            Stores.setSetting(c, "skill_references_disabled", "");
            assertTrue("real reference catalog", SkillLibrary.catalog(c).size() >= 1007);
            String active = SkillLibrary.references(c, "unmatchedzzzz", Collections.singletonList("od-design-review"));
            assertTrue("selected document is included", active.contains("skill_reference:od-design-review"));
            Stores.setSetting(c, "skill_references_disabled", "od-design-review");
            assertEquals("disabled document is excluded", "", SkillLibrary.references(c, "unmatchedzzzz", Collections.singletonList("od-design-review")));
            Stores.setSetting(c, "skill_references_disabled", "");
            Stores.setSetting(c, "skills_auto", "0");
            assertEquals("automatic mode off", "", SkillLibrary.references(c, "unmatchedzzzz", Collections.singletonList("od-design-review")));
        } finally {
            Stores.setSetting(c, "skills_auto", oldAuto);
            Stores.setSetting(c, "skill_references_disabled", oldDisabled);
            Stores.setSetting(c, "skills_disabled", oldSkills);
            Stores.setSetting(c, "skill_references_migrated", oldMigration);
            Api.CANCEL.set(cancelled);
        }
    }
}
