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
        float statusWidth = 3 * 28f * ChromeLayout.CAPSULE_H / 36f; // muted, VPN and network
        float capsuleFixed = ChromeLayout.capsuleFixedWidth(statusWidth, 46);
        float rightInset = Metrics.INSET;
        for (String layout : new String[] {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY}) {
            Metrics.apply(layout);
            for (boolean appsBelow : new boolean[] {true, false}) {
                float tabBarEnd = Metrics.INSET + (appsBelow ? 190 : 245);
                for (float width : new float[] {960, 1280, 1440}) {
                    float max = ChromeLayout.chipMaxWidth(width, tabBarEnd, capsuleFixed,
                            rightInset);
                    assertTrue(layout + " width " + width, max > 0);
                    assertTrue("capped at " + width, max <= ChromeLayout.CHIP_MAX);
                    assertTrue(
                            "overlap at " + layout + " " + width,
                            tabBarEnd
                                            + max
                                            + capsuleFixed
                                            + rightInset
                                            + ChromeLayout.CHIP_CLEARANCE
                                    <= width + .01f);
                }
            }
        }
    }

    @Test
    public void theQuickPanelButtonFitsTheCapsuleGeometryAtEveryLayoutSize() {
        assertTrue(ChromeLayout.QUICK_PANEL <= ChromeLayout.CAPSULE_H);
        assertTrue(ChromeLayout.QUICK_GLYPH < ChromeLayout.QUICK_PANEL);
        float statusWidth = 3 * 28f * ChromeLayout.CAPSULE_H / 36f;
        float fixed = ChromeLayout.capsuleFixedWidth(statusWidth, 46);
        assertTrue(fixed > 200); // status, clock, quick panel, power and padding
        assertTrue(ChromeLayout.capsuleFixedWidth(0, 0) < fixed);
        for (boolean appsBelow : new boolean[] {true, false}) {
            float tabBarEnd = Metrics.INSET + (appsBelow ? 190 : 245);
            assertTrue(tabBarEnd + fixed + Metrics.INSET <= 960);
            float max = ChromeLayout.chipMaxWidth(960, tabBarEnd, fixed, Metrics.INSET);
            assertTrue(max <= ChromeLayout.CHIP_MAX);
            assertTrue(ChromeLayout.chipFits(max, true, true));
        }
    }

    @Test
    public void theChipRoomIsTheSameInBaseCoordinatesOnAWideStage() {
        float barWidth = 250, capsuleFixed = 450;
        Metrics.apply(Metrics.COMFORTABLE); // the margin follows the layout size
        // 16:9: stage and base are the same.
        float sixteen =
                ChromeLayout.chipMaxWidth(
                        960, Metrics.INSET + barWidth, capsuleFixed, Metrics.INSET);
        // 21:9: a 1280-unit stage with 160-unit side bands; the bar and capsule are both offset,
        // so the room between them is unchanged.
        float baseLeft = 160, ultrawide =
                ChromeLayout.chipMaxWidth(
                        1280,
                        baseLeft + Metrics.INSET + barWidth,
                        capsuleFixed,
                        baseLeft + Metrics.INSET);
        assertEquals(sixteen, ultrawide, 1e-4f);
        assertEquals(144f, sixteen, 1e-3f); // under CHIP_MAX, so the cap does not mask it
        // Subtracting the band from only two of the three inputs overstated the room.
        float mixed =
                ChromeLayout.chipMaxWidth(
                        1280 - baseLeft,
                        baseLeft + Metrics.INSET + barWidth - baseLeft,
                        capsuleFixed,
                        Metrics.INSET);
        assertEquals(ChromeLayout.CHIP_MAX, mixed, 0f);
        assertTrue(mixed > ultrawide);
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
    @Test
    public void theProfileButtonFitsTheCapsuleAndReservesItsSlotAtEveryLayoutSize() {
        assertTrue(ChromeLayout.PROFILE <= ChromeLayout.CAPSULE_H);
        assertTrue(ChromeLayout.PROFILE_TEXT < ChromeLayout.PROFILE);
        assertTrue(ChromeLayout.PROFILE == ChromeLayout.POWER);
        float statusWidth = 3 * 28f * ChromeLayout.CAPSULE_H / 36f;
        float fixed = ChromeLayout.capsuleFixedWidth(statusWidth, 46);
        float withoutProfile = fixed - ChromeLayout.PROFILE - ChromeLayout.ICON_GAP;
        assertTrue(fixed > withoutProfile);
        for (String layout : new String[] {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY}) {
            Metrics.apply(layout);
            for (boolean appsBelow : new boolean[] {true, false}) {
                float tabBarEnd = Metrics.INSET + (appsBelow ? 190 : 245);
                assertTrue(layout + " " + appsBelow, tabBarEnd + fixed + Metrics.INSET <= 960);
                float max = ChromeLayout.chipMaxWidth(960, tabBarEnd, fixed, Metrics.INSET);
                assertTrue(max > 0 && max <= ChromeLayout.CHIP_MAX);
            }
        }
    }

}
