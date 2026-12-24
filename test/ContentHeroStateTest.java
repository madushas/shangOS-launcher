package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ContentHeroStateTest {
    @Test
    public void compactHidesDescriptionActionsTransportsAndProgressFromViewAndFocus() {
        assertFalse(ContentHeroState.descriptionVisible(false, true, true));
        // The button is never hidden: it stays visible (and focusable) in the compact band.
        assertTrue(ContentHeroState.buttonVisible(false));
        assertTrue(ContentHeroState.controlFocusable(false));
        assertFalse(ContentHeroState.showPrevious(false, true, true));
        assertFalse(ContentHeroState.showNext(false, true, true));
        assertFalse(ContentHeroState.infoVisible(false));
        assertFalse(ContentHeroState.progressVisible(false, true));
        assertEquals(1, ContentHeroState.controlCount(false, true, true, true));
    }

    @Test
    public void expandedShowsWhatTheItemAndLayoutHave() {
        assertTrue(ContentHeroState.descriptionVisible(true, true, true));
        assertFalse(ContentHeroState.descriptionVisible(true, false, true));
        assertFalse(ContentHeroState.descriptionVisible(true, true, false));
        assertTrue(ContentHeroState.buttonVisible(true));
        assertTrue(ContentHeroState.controlFocusable(true));
        assertTrue(ContentHeroState.infoVisible(true));
        assertTrue(ContentHeroState.progressVisible(true, true));
        assertFalse(ContentHeroState.progressVisible(true, false));
    }

    @Test
    public void expandedControlCountIsButtonThenAvailableTransports() {
        assertEquals(1, ContentHeroState.controlCount(true, false, false, false));
        assertEquals(1, ContentHeroState.controlCount(true, true, false, false));
        assertEquals(2, ContentHeroState.controlCount(true, true, true, false));
        assertEquals(2, ContentHeroState.controlCount(true, true, false, true));
        assertEquals(3, ContentHeroState.controlCount(true, true, true, true));
        // Non-now-playing items never get transports even if flags claim they can.
        assertEquals(1, ContentHeroState.controlCount(true, false, true, true));
        assertFalse(ContentHeroState.showPrevious(true, false, true));
        assertFalse(ContentHeroState.showNext(true, false, true));
    }
}
