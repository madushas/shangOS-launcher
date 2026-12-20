package dev.madusha.shangos;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import org.junit.Test;

public class SetupPlanTest {
    @Test
    public void everyStepAppearsOnceInTheOrder() {
        HashSet<Integer> seen = new HashSet<>();
        for (int id : SetupPlan.ORDER) assertTrue("duplicate " + id, seen.add(id));
        assertEquals(12, seen.size());
        for (int id = 0; id <= 11; id++) assertTrue("missing " + id, seen.contains(id));
    }

    @Test
    public void theIdsOfTheOldGuideAreUnchanged() {
        // 0.8.0 and before stored these numbers; an unfinished guide must resume on the same step.
        assertEquals(0, SetupPlan.WELCOME);
        assertEquals(1, SetupPlan.LOOK);
        assertEquals(2, SetupPlan.PERFORMANCE);
        assertEquals(3, SetupPlan.PRIVACY);
        assertEquals(4, SetupPlan.PLACE);
        assertEquals(5, SetupPlan.PERMISSIONS);
        assertEquals(6, SetupPlan.HOME);
    }

    @Test
    public void startsWithWelcomeAndEndsWithHome() {
        int[] s = SetupPlan.steps(true);
        assertEquals(SetupPlan.WELCOME, s[0]);
        assertEquals(SetupPlan.HOME, s[s.length - 1]);
    }

    @Test
    public void theHomeRowStepNeedsApps() {
        assertEquals(12, SetupPlan.steps(true).length);
        int[] without = SetupPlan.steps(false);
        assertEquals(11, without.length);
        for (int id : without) assertTrue(id != SetupPlan.HOME_ROW);
    }

    @Test
    public void withoutAppsTheOtherStepsKeepTheirOrder() {
        assertArrayEquals(
                new int[] {
                    SetupPlan.WELCOME, SetupPlan.LOOK, SetupPlan.STYLE, SetupPlan.LAYOUT,
                    SetupPlan.NAMES, SetupPlan.EXTRAS, SetupPlan.PERFORMANCE, SetupPlan.PRIVACY, SetupPlan.PLACE,
                    SetupPlan.PERMISSIONS, SetupPlan.HOME
                },
                SetupPlan.steps(false));
    }

    @Test
    public void resumeFindsTheSavedStepWhereverItNowIs() {
        int[] s = SetupPlan.steps(true);
        for (int i = 0; i < s.length; i++) assertEquals(i, SetupPlan.resume(s, s[i]));
        // 0.8.0 stored 5 (Permissions) as "the sixth step"; it is the tenth now, by id.
        assertEquals(10, SetupPlan.resume(s, 5));
    }

    @Test
    public void aStepThatIsLeftOutIsPassedOverNotReplayed() {
        int[] s = SetupPlan.steps(false);
        int at = SetupPlan.resume(s, SetupPlan.HOME_ROW);
        assertEquals(SetupPlan.EXTRAS, s[at]);
    }

    @Test
    public void anUnknownOrFreshIdStartsAtTheFirstStep() {
        int[] s = SetupPlan.steps(true);
        assertEquals(0, SetupPlan.resume(s, 0));
        assertEquals(0, SetupPlan.resume(s, 99));
        assertEquals(0, SetupPlan.resume(s, -1));
    }

    @Test
    public void progressIsOneBased() {
        assertEquals("Step 1 of 11", SetupPlan.progress(0, 11));
        assertEquals("Step 11 of 11", SetupPlan.progress(10, 11));
    }
}
