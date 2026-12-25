package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MetricsTest {
    private static float rowWidth() {
        return Metrics.columns * Metrics.tileW + (Metrics.columns - 1) * Metrics.gap;
    }

    @Test
    public void everyLayoutSizeFitsTheRowInsideTheMargins() {
        for (String size : new String[] {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY}) {
            Metrics.apply(size);
            assertTrue(
                    size + " too wide: " + rowWidth(),
                    rowWidth() <= 960 - 2 * Metrics.INSET + .5f);
        }
    }

    @Test
    public void tilesKeepSixteenByNineAndCountMatchesTheSize() {
        Metrics.apply(Metrics.COZY);
        assertEquals(4, Metrics.columns);
        assertEquals(Math.round(Metrics.tileW * 9 / 16f), Metrics.tileH, 0.01f);
        Metrics.apply(Metrics.COMPACT);
        assertEquals(6, Metrics.columns);
        Metrics.apply(Metrics.COMFORTABLE);
        assertEquals(5, Metrics.columns);
    }

    @Test
    public void rowPositionRunsFromMinusOneToPlusOneForEveryLayoutSize() {
        for (String size : new String[] {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY}) {
            Metrics.apply(size);
            assertEquals(size, -1f, Metrics.rowPosition(0), 1e-6f);
            assertEquals(size, 1f, Metrics.rowPosition(Metrics.columns - 1), 1e-6f);
            assertEquals(
                    size + " second row starts at the left again",
                    -1f,
                    Metrics.rowPosition(Metrics.columns),
                    1e-6f);
        }
        Metrics.apply(Metrics.COMFORTABLE);
        assertEquals("the middle tile of five is centred", 0f, Metrics.rowPosition(2), 1e-6f);
        assertEquals(-2f, Metrics.fromRowCentre(0), 1e-6f);
    }

    @Test
    public void barsFollowSignalStrength() {
        assertEquals(4, Metrics.bars(-40));
        assertEquals(3, Metrics.bars(-60));
        assertEquals(2, Metrics.bars(-75));
        assertEquals(1, Metrics.bars(-90));
    }

    @Test
    public void cardsAndTilesShareOneCornerRadius() {
        // Up Next shows app tiles on a card: a smaller radius of its own made them look odd.
        assertEquals(Metrics.RADIUS, Metrics.CARD, 0f);
        assertTrue("a control sits inside a card", Metrics.CONTROL < Metrics.CARD);
    }

    @Test
    public void textKeepsItsSizeOnAnAndroidTvAndGrowsOnlyWhenAskedTo() {
        // A TV draws 960 dp across, so one design unit is one dp: nothing changes.
        assertEquals(1f, Metrics.textScale(2f, 2f), 0f); // 1080p, 320 dpi
        assertEquals(1f, Metrics.textScale(4f, 4f), 0f); // 4K, 640 dpi
        assertEquals(1f, Metrics.textScale(1.3333f, 1.33125f), 0f); // 720p stick, 213 dpi: 1.0
        // A bigger Display size means fewer dp across: text grows, but only so far.
        assertEquals(1.1f, Metrics.textScale(2f, 2.2f), 1e-4f);
        assertEquals(Metrics.MAX_TEXT_SCALE, Metrics.textScale(2f, 4f), 0f);
        // A screen with more dp than the design is never shrunk below it.
        assertEquals(1f, Metrics.textScale(2f, 1f), 0f);
        assertEquals(1f, Metrics.textScale(0f, 2f), 0f);
    }

    @Test
    public void textNeverGoesBelowTheFloorAndIsUnchangedFromSeventyTwentyUp() {
        float unit720 = 1280 / 960f;
        assertEquals(14, Metrics.textPx(Metrics.MICRO - .5f, unit720, 1f)); // 10.5 units
        assertEquals(Math.round(Metrics.BODY * unit720), Metrics.textPx(Metrics.BODY, unit720, 1f));
        assertEquals(30, Metrics.textPx(Metrics.BODY, 2f, 1f)); // 1080p
        assertEquals(60, Metrics.textPx(Metrics.BODY, 4f, 1f)); // 4K
        // A small picture (854 px wide, unit 0.89): the caption stays readable.
        assertEquals(Metrics.MIN_TEXT_PX, Metrics.textPx(Metrics.CAPTION, 854 / 960f, 1f));
        assertEquals(33, Metrics.textPx(Metrics.BODY, 2f, 1.1f)); // 15 * 1.1 * 2
    }

    @Test
    public void textSizePresetsMultiplyTheScreenScaleAndStayClamped() {
        try {
            Metrics.applyTextSize(Metrics.TEXT_NORMAL);
            assertEquals(1f, Metrics.textFactor(), 0f);
            assertEquals(1.1f, Metrics.textScale(2f, 2.2f), 1e-4f);
            Metrics.applyTextSize(Metrics.TEXT_LARGE);
            assertEquals(Metrics.TEXT_LARGE_FACTOR, Metrics.textFactor(), 0f);
            assertEquals(1.1f * Metrics.TEXT_LARGE_FACTOR, Metrics.textScale(2f, 2.2f), 1e-4f);
            Metrics.applyTextSize(Metrics.TEXT_XLARGE);
            // A big Display size and Extra large multiply, but never past the safe ceiling.
            float big = Metrics.textScale(2f, 4f);
            assertEquals(Metrics.MAX_TEXT_SCALE * Metrics.TEXT_XLARGE_FACTOR, big, 1e-4f);
            assertTrue(big <= Metrics.MAX_TEXT_SCALE_USER);
            // Boxes follow the whole screen scale (system Display size and Text size), not just
            // the user factor.
            Metrics.screenTextScale(big);
            assertEquals(40 * big, Metrics.rowHeight(40), 1e-4f);
            assertEquals(40 * big, Metrics.textH(40), 1e-4f);
            Metrics.screenTextScale(99f);
            assertEquals(Metrics.MAX_TEXT_SCALE_USER, Metrics.screenTextScale(), 0f);
            assertEquals(1f, Metrics.textScale(0f, 2f), 0f);
            Metrics.applyTextSize("unknown");
            assertEquals(1f, Metrics.textFactor(), 0f);
        } finally {
            Metrics.applyTextSize(Metrics.TEXT_NORMAL);
            Metrics.screenTextScale(1f);
        }
    }

    @Test
    public void theGreetingSlotGrowsWithTextAndNeverReachesTheTiles() {
        try {
            for (float scale : new float[] {1f, 1.12f, 1.25f, 1.4375f}) {
                Metrics.screenTextScale(scale);
                float h = Metrics.heroSlotH();
                assertTrue("slot keeps the old floor", h >= 88f);
                assertEquals(
                        Math.max(88f, Metrics.heroH()), h, 1e-4f);
                for (String size :
                        new String[] {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY}) {
                    Metrics.apply(size);
                    for (int rows : new int[] {1, 2})
                        for (boolean widgets : new boolean[] {false, true}) {
                            String at =
                                    size + " scale=" + scale + " rows=" + rows + " widgets=" + widgets;
                            float slot = Metrics.homeHeroH(widgets);
                            // The date is dropped (the title kept) rather than clipped.
                            assertTrue(
                                    at,
                                    slot == Metrics.heroSlotH() || slot == Metrics.textH(54));
                            float y = Metrics.homeHeroY(rows, widgets, slot);
                            assertTrue(at, y + slot <= Metrics.homeTilesY(rows) + 1e-3f);
                            if (widgets)
                                assertTrue(at, y + slot <= Metrics.WIDGET_ROW_Y + 1e-3f);
                        }
                    float appsY = Metrics.appsHeroY(h);
                    assertTrue(size + " " + scale, appsY >= ChromeLayout.bottom() + 2);
                    assertTrue(
                            size + " " + scale, appsY + h <= Metrics.APPS_TILES_Y - 8 + 1e-3f);
                }
            }
        } finally {
            Metrics.screenTextScale(1f);
            Metrics.apply(Metrics.COMFORTABLE);
        }
    }

    @Test
    public void theTypeScaleOnlyGoesDown() {
        float[] scale = {
            Metrics.DISPLAY,
            Metrics.TITLE,
            Metrics.HEADING,
            Metrics.BODY,
            Metrics.CAPTION,
            Metrics.MICRO
        };
        for (int i = 1; i < scale.length; i++) assertTrue(scale[i] < scale[i - 1]);
    }

    @Test
    public void tileNamesFollowTheTileWidthWithinReadableBounds() {
        Metrics.apply(Metrics.COMFORTABLE);
        assertEquals(13.5f, Metrics.labelSize(), 0f);
        Metrics.apply(Metrics.COMPACT);
        assertEquals(11.5f, Metrics.labelSize(), 0f);
        Metrics.apply(Metrics.COZY);
        assertEquals(11.5f, Metrics.labelSize(), 0f);
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @Test
    public void aNameIsFullOnFocusAndDimmedOnlyWhenNamesAreAlwaysShown() {
        assertEquals(1f, Metrics.nameAlpha(false, true), 0f);
        assertEquals(1f, Metrics.nameAlpha(true, true), 0f);
        assertEquals(0f, Metrics.nameAlpha(false, false), 0f);
        assertEquals(Metrics.NAME_REST, Metrics.nameAlpha(true, false), 0f);
    }

    @Test
    public void tilesAndTheirNamesStayOutOfTheBottomSafeMargin() {
        for (String size : new String[] {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY}) {
            Metrics.apply(size);
            float labelBottom = Metrics.HOME_TILES_Y + Metrics.homeRowPad() + Metrics.tileH + 34;
            assertTrue(size, labelBottom <= Metrics.SCREEN_H - Metrics.SAFE);
        }
        Metrics.apply(Metrics.COZY);
        assertTrue("Cozy keeps normal breathing room above the tiles", Metrics.homeRowPad() >= 12f);
        Metrics.apply(Metrics.COMFORTABLE);
        assertEquals(12f, Metrics.homeRowPad(), 0f);
        assertEquals(313f, Metrics.appsViewportH(), 0f);
    }

    @Test
    public void twoRowsOfTilesEndInsideTheSafeMarginOnEveryLayoutSize() {
        for (String size : new String[] {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY}) {
            Metrics.apply(size);
            float y = Metrics.homeTilesY(2) + Metrics.homeRowPad(2);
            float secondNameBottom = y + Metrics.rowH() + Metrics.tileH + 34;
            assertTrue(size, secondNameBottom <= Metrics.SCREEN_H - Metrics.SAFE + 1);
            assertTrue(size, Metrics.homeHeroY(2, false) + 88 < Metrics.homeTilesY(2));
        }
        Metrics.apply(Metrics.COMFORTABLE);
        assertEquals(Metrics.HOME_TILES_Y, Metrics.homeTilesY(1), 0f);
        assertEquals(272f, Metrics.homeHeroY(1, false), 0f); // as before 0.7.0
        assertEquals(96f, Metrics.homeHeroY(1, true), 0f);
    }

    @Test
    public void homeRowsAreOneOrTwo() {
        assertEquals(1, Metrics.homeRows(0));
        assertEquals(1, Metrics.homeRows(1));
        assertEquals(2, Metrics.homeRows(2));
        assertEquals(2, Metrics.homeRows(9));
    }
    @Test
    public void dockSpacingGrowsFromCompactToCozyAndNeverTouchesOnFocus() {
        float previous = -1;
        for (String size : new String[] {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY}) {
            Metrics.apply(size);
            float focusGrowth = Metrics.dockTileW * .10f;
            float clear = Metrics.dockGap - focusGrowth;
            assertTrue(size + " leaves room between focused tiles: " + clear, clear >= 8f);
            assertTrue(size + " is roomier than the size below it", clear > previous);
            if (Metrics.COZY.equals(size)) {
                assertTrue("Cozy is genuinely airy: " + clear, clear >= 60f);
                assertTrue("Cozy tiles stay readable", Metrics.dockTileW >= 90f);
                assertTrue("Cozy tiles are smaller than comfortable",
                        Metrics.dockTileW < 122f && Metrics.tileW < 140f);
            }
            assertEquals(
                    size + " fills the dock width",
                    Metrics.DOCK_W,
                    Metrics.dockColumns * Metrics.dockTileW
                            + (Metrics.dockColumns - 1) * Metrics.dockGap,
                    .05f);
            previous = clear;
        }
        Metrics.apply(Metrics.COMFORTABLE);
    }

}
