package dev.madusha.shangos;

import static dev.madusha.shangos.BackPolicy.Action.*;
import static org.junit.Assert.assertEquals;

import org.junit.Before;
import org.junit.Test;

/**
 * One test per row of the Back table (docs/dev/ARCHITECTURE.md, "Back"), plus the order in which the
 * rows win when several apply at once. The rows are those of 0.7.1's {@code handleBack}.
 */
public class BackPolicyTest {
    private BackPolicy.State s;

    @Before
    public void home() {
        s = new BackPolicy.State();
        s.page = "home";
    }

    @Test
    public void row1_aPickedUpTileIsPutDownWhereItIs() {
        s.grabActive = true;
        assertEquals(CANCEL_GRAB, BackPolicy.decide(s));
    }

    @Test
    public void row2_onSettingsARowGoesBackToTheListOfSections() {
        s.page = "settings";
        s.settingsRowFocused = true;
        assertEquals(SETTINGS_TO_SECTIONS, BackPolicy.decide(s));
    }

    @Test
    public void row3_aDialogRightAfterReturningFromASystemPageIgnoresBack() {
        s.overlayOpen = true;
        s.guardActive = true;
        assertEquals(IGNORE, BackPolicy.decide(s));
    }

    @Test
    public void row4_aDialogClosesOnBack() {
        s.overlayOpen = true;
        assertEquals(CLOSE_OVERLAY, BackPolicy.decide(s));
    }

    @Test
    public void row5_appsGoesHome() {
        s.page = "apps";
        assertEquals(SHOW_HOME, BackPolicy.decide(s));
    }

    @Test
    public void row5_settingsFromTheListOfSectionsGoesHome() {
        s.page = "settings";
        s.settingsRowFocused = false;
        assertEquals(SHOW_HOME, BackPolicy.decide(s));
    }

    @Test
    public void row6_widgetsOnALaterPageReturnToTheFirst() {
        s.widgetPage = 2;
        assertEquals(WIDGETS_TO_FIRST_PAGE, BackPolicy.decide(s));
    }

    @Test
    public void row7_withThePanelUpAScrolledGridGoesToItsTop() {
        s.stageLevel = 1;
        s.gridScroll = 240;
        assertEquals(STAGE_GRID_TO_TOP, BackPolicy.decide(s));
    }

    @Test
    public void row8_withThePanelUpAndTheGridAtItsTopThePanelSlidesDown() {
        s.stageLevel = 1;
        s.gridScroll = 0;
        assertEquals(STAGE_DOWN, BackPolicy.decide(s));
    }

    @Test
    public void row9_aScrolledGridOnHomeGoesToItsTop() {
        s.gridScroll = 100;
        assertEquals(GRID_TO_TOP, BackPolicy.decide(s));
    }

    @Test
    public void row10_homeWithNothingToRewindFocusesTheHomeTab() {
        assertEquals(FOCUS_HOME_TAB, BackPolicy.decide(s));
    }

    // ---- which row wins when several apply ----

    @Test
    public void aKidsLimitsLockIgnoresBackOverEverything() {
        s.locked = true;
        s.overlayOpen = true;
        s.grabActive = true;
        s.page = "apps";
        assertEquals(IGNORE, BackPolicy.decide(s));
        s.overlayOpen = false;
        s.grabActive = false;
        assertEquals("the lock stays even with no overlay flag", IGNORE, BackPolicy.decide(s));
    }

    @Test
    public void aPickedUpTileBeatsADialogAndTheOtherPages() {
        s.grabActive = true;
        s.overlayOpen = true;
        s.page = "apps";
        assertEquals(CANCEL_GRAB, BackPolicy.decide(s));
    }

    @Test
    public void aDialogOverSettingsClosesBeforeTheRowGoesBack() {
        s.page = "settings";
        s.settingsRowFocused = true;
        s.overlayOpen = true;
        assertEquals(CLOSE_OVERLAY, BackPolicy.decide(s));
    }

    @Test
    public void theGuardOnlyMattersWhileADialogIsOpen() {
        s.guardActive = true; // nothing open: Back still works
        assertEquals(FOCUS_HOME_TAB, BackPolicy.decide(s));
        s.page = "apps";
        assertEquals(SHOW_HOME, BackPolicy.decide(s));
    }

    @Test
    public void aDialogBeatsGoingHome() {
        s.page = "apps";
        s.overlayOpen = true;
        assertEquals(CLOSE_OVERLAY, BackPolicy.decide(s));
    }

    @Test
    public void withThePanelUpTheWidgetsAreLeftAlone() {
        s.stageLevel = 1;
        s.widgetPage = 3;
        assertEquals(STAGE_DOWN, BackPolicy.decide(s));
    }

    @Test
    public void widgetsRewindBeforeAScrolledGrid() {
        s.widgetPage = 1;
        s.gridScroll = 50;
        assertEquals(WIDGETS_TO_FIRST_PAGE, BackPolicy.decide(s));
    }

    @Test
    public void aSettingsRowOnAnotherPageThanSettingsDoesNotCount() {
        s.page = "apps";
        s.settingsRowFocused = true; // stale: only Settings looks at it
        assertEquals(SHOW_HOME, BackPolicy.decide(s));
    }

    @Test
    public void everyPageNameThatIsNotHomeGoesHome() {
        for (String page : new String[] {"apps", "settings", "anything"}) {
            s.page = page;
            assertEquals(page, SHOW_HOME, BackPolicy.decide(s));
        }
    }
}
