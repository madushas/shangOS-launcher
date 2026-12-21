package dev.madusha.shangos;

import static org.junit.Assert.*;

import java.util.ArrayList;
import org.junit.Test;

public class QuickActionsTest {
    private static ArrayList<String> ids(ArrayList<QuickActions.Action> actions) {
        ArrayList<String> out = new ArrayList<>();
        for (QuickActions.Action a : actions) out.add(a.id);
        return out;
    }

    private static QuickActions.Action find(ArrayList<QuickActions.Action> list, String id) {
        for (QuickActions.Action a : list) if (id.equals(a.id)) return a;
        return null;
    }

    @Test
    public void orderIsStableAndUnsupportedCapabilitiesAreOmitted() {
        ArrayList<QuickActions.Action> all =
                QuickActions.actions(3, true, false);
        assertEquals(
                java.util.Arrays.asList(
                        QuickActions.INPUTS,
                        QuickActions.SCREEN_SAVER,
                        QuickActions.MOVIE_NIGHT,
                        QuickActions.SETTINGS,
                        QuickActions.SWITCH_PROFILE),
                ids(all));
        ArrayList<QuickActions.Action> stick = QuickActions.actions(0, false, false);
        assertEquals(
                java.util.Arrays.asList(
                        QuickActions.SCREEN_SAVER,
                        QuickActions.MOVIE_NIGHT,
                        QuickActions.SETTINGS),
                ids(stick));
        assertNull(find(stick, QuickActions.INPUTS));
        assertNull(find(stick, QuickActions.SWITCH_PROFILE));
        assertEquals(
                "Only controls that work on this TV. D-pad to choose, OK to run, Back to close.",
                TestStrings.get(QuickActions.SUBTITLE));
    }

    @Test
    public void movieNightChangesLabelValueAndHonestCopyAndNeverPromisesLights() {
        QuickActions.Action on =
                find(QuickActions.actions(0, false, false), QuickActions.MOVIE_NIGHT);
        QuickActions.Action off =
                find(QuickActions.actions(0, false, true), QuickActions.MOVIE_NIGHT);
        assertEquals("Movie night", TestStrings.get(on.labelKey));
        assertEquals("Off", TestStrings.get(on.valueKey));
        String onDetail = TestStrings.get(on.detailKey);
        assertTrue(onDetail.contains("Dim the launcher and hide the top bar"));
        assertTrue(onDetail.contains("Press Menu to open Quick panel and end it"));
        assertFalse(onDetail.toLowerCase().contains("room light"));
        assertEquals("End movie night", TestStrings.get(off.labelKey));
        assertEquals("On", TestStrings.get(off.valueKey));
        assertTrue(TestStrings.get(off.detailKey).toLowerCase().contains("restore"));
    }

    @Test
    public void noFakePowerVolumeOrSleepControls() {
        for (QuickActions.Action a : QuickActions.actions(6, true, false)) {
            String text =
                    (a.id + " " + TestStrings.get(a.labelKey) + " " + TestStrings.get(a.detailKey))
                            .toLowerCase();
            assertFalse(text, text.contains("volume"));
            assertFalse(text, text.contains("sleep"));
            assertFalse(text, text.contains("power"));
        }
    }

    @Test
    public void inputsValueShowsCountAndSwitchProfileIsOnlyWhenAvailable() {
        QuickActions.Action one = find(QuickActions.actions(1, false, false), QuickActions.INPUTS);
        QuickActions.Action three =
                find(QuickActions.actions(3, false, false), QuickActions.INPUTS);
        assertEquals(1, one.valueCount);
        assertEquals(3, three.valueCount);
        assertEquals("1 input", TestStrings.plural(one.valueKey, "one"));
        assertEquals("%1$d inputs", TestStrings.plural(three.valueKey, "other"));
        assertNotNull(find(QuickActions.actions(0, true, false), QuickActions.SWITCH_PROFILE));
        assertNull(find(QuickActions.actions(0, false, false), QuickActions.SWITCH_PROFILE));
    }

    @Test
    public void movieNightInterceptsMenuAndStalePanelStateIsDetected() {
        assertTrue(MovieNight.interceptMenu(true, true));
        assertFalse(MovieNight.interceptMenu(false, true));
        assertFalse(MovieNight.interceptMenu(true, false));
        assertTrue(QuickActions.isPanelOpen(true, true));
        assertFalse(QuickActions.isPanelOpen(true, false));
        assertFalse(QuickActions.isPanelOpen(false, true));
    }

    @Test
    public void movieNightIsSessionOnlyTogglesAndRestores() {
        MovieNight night = new MovieNight();
        assertFalse(night.isActive());
        assertTrue(night.toggle());
        assertTrue(night.isActive());
        assertTrue(night.restore());
        assertFalse(night.isActive());
        assertFalse(night.restore());
        assertTrue(night.toggle());
        MovieNight recreated = new MovieNight();
        assertFalse("a new launcher process starts with movie night off", recreated.isActive());
    }
}
