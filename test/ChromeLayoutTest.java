package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ChromeLayoutTest {
    @Test
    public void theChipFitsInsideTheCapsuleAndKeepsFullPillRadii() {
        assertTrue(ChromeLayout.CHIP_H <= ChromeLayout.CAPSULE_H);
        assertTrue(ChromeLayout.CHIP_CONTROL <= ChromeLayout.CHIP_H);
        assertTrue(ChromeLayout.CHIP_GLYPH < ChromeLayout.CHIP_CONTROL);
        assertEquals(ChromeLayout.CHIP_H / 2f, ChromeLayout.chipRadius(), 0f);
        assertEquals(ChromeLayout.BAR_H / 2f, ChromeLayout.barRadius(), 0f);
        assertEquals(ChromeLayout.TAB_H / 2f, ChromeLayout.tabRadius(), 0f);
        assertEquals(ChromeLayout.CAPSULE_H / 2f, ChromeLayout.capsuleRadius(), 0f);
    }

    @Test
    public void theChipNeverOverlapsTheTabBarOrLeavesTheScreen() {
        float tabBarEnd = Metrics.INSET + 230; // the three tabs at a typical width
        float capsuleFixed = 200; // status icons, clock, power and capsule padding
        float rightInset = Metrics.INSET;
        for (float width : new float[] {960, 1280, 1440}) {
            float max = ChromeLayout.chipMaxWidth(width, tabBarEnd, capsuleFixed, rightInset);
            assertTrue("width " + width, max > 0);
            assertTrue("capped at " + width, max <= ChromeLayout.CHIP_MAX);
            assertTrue(
                    "overlap at " + width,
                    tabBarEnd + max + capsuleFixed + rightInset + ChromeLayout.CHIP_CLEARANCE
                            <= width + .01f);
        }
    }

    @Test
    public void theChipNeedsAMinimumWidthForItsTitleAndTransports() {
        float bare = ChromeLayout.chipMinWidth(false, false);
        float previous = ChromeLayout.chipMinWidth(true, false);
        float both = ChromeLayout.chipMinWidth(true, true);
        assertTrue(bare > 0);
        assertTrue(previous > bare);
        assertTrue(both > previous);
        assertTrue(ChromeLayout.chipFits(ChromeLayout.CHIP_MAX, true, true));
        assertTrue(ChromeLayout.chipFits(both, true, true));
        assertTrue(!ChromeLayout.chipFits(both - 1f, true, true));
        assertTrue(ChromeLayout.chipFits(both - 1f, true, false));
        assertTrue(!ChromeLayout.chipFits(bare - 1f, false, false));
        assertTrue(!ChromeLayout.chipFits(0, false, false));
        assertTrue(
                !ChromeLayout.chipFits(
                        ChromeLayout.chipMaxWidth(500, 300, 210, 50), true, true));
    }

    @Test
    public void aNarrowerScreenShrinksTheChipAndNoRoomGivesZero() {
        float tabBarEnd = Metrics.INSET + 250, capsuleFixed = 210, rightInset = Metrics.INSET;
        float wide = ChromeLayout.chipMaxWidth(1280, tabBarEnd, capsuleFixed, rightInset);
        float narrow = ChromeLayout.chipMaxWidth(700, tabBarEnd, capsuleFixed, rightInset);
        assertEquals(ChromeLayout.CHIP_MAX, wide, 0f);
        assertTrue(narrow < wide && narrow > 0);
        assertEquals(0f, ChromeLayout.chipMaxWidth(500, tabBarEnd, capsuleFixed, rightInset), 0f);
        assertEquals(0f, ChromeLayout.chipMaxWidth(0, 0, 0, 0), 0f);
    }
}
