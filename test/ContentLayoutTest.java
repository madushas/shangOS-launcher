package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

public class ContentLayoutTest {
    private static final String[] SIZES = {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY};

    @After
    public void restore() {
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @Test
    public void everySizeKeepsTheHeroUnderTheTabBarAndTheCardsInTheSafeMargin() {
        for (String size : SIZES)
            for (boolean below : new boolean[] {false, true}) {
                Metrics.apply(size);
                String at = size + " below=" + below;
                assertTrue(at, ContentLayout.heroY(below) >= ContentLayout.HERO_TOP_MIN);
                assertTrue(
                        at,
                        ContentLayout.cardsY(below) + ContentLayout.cardH()
                                <= Metrics.SCREEN_H - Metrics.SAFE);
                if (below)
                    assertTrue(
                            at,
                            ContentLayout.cardsY(true) + ContentLayout.cardH()
                                    <= Metrics.SCREEN_H - 32); // clear of AllApps.PEEK_Y (516)
            }
    }

    @Test
    public void theRowsStackFromTheTopDownWithoutOverlapping() {
        for (String size : SIZES)
            for (boolean below : new boolean[] {false, true}) {
                Metrics.apply(size);
                float hero = ContentLayout.heroY(below) + ContentLayout.heroH();
                assertTrue(size, hero <= ContentLayout.appsLabelY(below));
                assertTrue(size, ContentLayout.appsLabelY(below) < ContentLayout.appsY(below));
                float appsEnd = ContentLayout.appsY(below) + ContentLayout.appsH();
                assertTrue(size, appsEnd <= ContentLayout.cardsLabelY(below));
                assertTrue(size, ContentLayout.cardsLabelY(below) < ContentLayout.cardsY(below));
            }
    }

    @Test
    public void contentShelfTilesFitTheRowAndFollowTheLayoutSize() {
        Metrics.apply(Metrics.COMPACT);
        assertEquals(8, ContentLayout.appColumns());
        Metrics.apply(Metrics.COMFORTABLE);
        assertEquals(7, ContentLayout.appColumns());
        Metrics.apply(Metrics.COZY);
        assertEquals(5, ContentLayout.appColumns());
        for (String size : SIZES) {
            Metrics.apply(size);
            assertEquals(
                    Math.round(ContentLayout.appTileW() * 9 / 16f),
                    ContentLayout.appTileH(),
                    .01f);
            float rowWidth =
                    ContentLayout.appColumns() * ContentLayout.appTileW()
                            + (ContentLayout.appColumns() - 1) * ContentLayout.appGap();
            assertTrue(size + " too wide: " + rowWidth, rowWidth <= 960 - 2 * Metrics.INSET + .5f);
        }
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @Test
    public void titlesLeaveRoomForTheFocusedLiftAndTheHeroKeepsItsGap() {
        for (String size : SIZES)
            for (boolean below : new boolean[] {false, true}) {
                Metrics.apply(size);
                String at = size + " below=" + below;
                assertTrue(
                        at,
                        ContentLayout.appsLabelY(below)
                                        + ContentLayout.LABEL_H
                                        + ContentLayout.SECTION_GAP
                                <= ContentLayout.appsY(below)
                                        + ContentLayout.APPS_PAD
                                        - ContentLayout.appFocusOverflow()
                                        + .01f);
                assertTrue(
                        at,
                        ContentLayout.cardsLabelY(below)
                                        + ContentLayout.LABEL_H
                                        + ContentLayout.SECTION_GAP
                                <= ContentLayout.cardsY(below)
                                        - ContentLayout.cardFocusOverflow()
                                        + .01f);
                assertTrue(
                        at,
                        ContentLayout.heroY(below) + ContentLayout.heroH()
                                <= ContentLayout.appsLabelY(below) - ContentLayout.HERO_GAP + .01f);
            }
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @Test
    public void cardsAreSixteenByNineAndNeverWiderThanTheMaximum() {
        for (String size : SIZES) {
            Metrics.apply(size);
            assertTrue(ContentLayout.cardW() <= ContentLayout.CARD_MAX_W);
            assertEquals(ContentLayout.cardW() * 9 / 16f, ContentLayout.cardH(), .5f);
        }
        Metrics.apply(Metrics.COZY);
        assertEquals(ContentLayout.CARD_MAX_W, ContentLayout.cardW(), 0);
    }

    @Test
    public void onlyTheTallestTilesLoseTheDescription() {
        Metrics.apply(Metrics.COMPACT);
        assertTrue(ContentLayout.description());
        Metrics.apply(Metrics.COMFORTABLE);
        assertTrue(ContentLayout.description());
        Metrics.apply(Metrics.COZY);
        assertFalse(ContentLayout.description());
        assertTrue(ContentLayout.heroH() < 130);
    }

    @Test
    public void theRowOfCardsScrollsOnlyAsFarAsItNeedsTo() {
        Metrics.apply(Metrics.COMFORTABLE);
        float step = ContentLayout.cardW() + ContentLayout.CARD_GAP;
        // The first cards fit: nothing scrolls.
        assertEquals(0, ContentLayout.scrollFor(0, 10, 0), 0);
        assertEquals(0, ContentLayout.scrollFor(3, 10, 0), 0);
        // A card past the right margin brings itself into view, exactly at the margin.
        float off = ContentLayout.scrollFor(5, 10, 0);
        assertEquals(
                960 - Metrics.INSET, Metrics.INSET + 5 * step + ContentLayout.cardW() - off, .01f);
        // Going back left, a card that is still in view does not move the row.
        assertEquals(off, ContentLayout.scrollFor(4, 10, off), 0);
        // Back at the start it returns to 0; the last card stops at the end of the row.
        assertEquals(0, ContentLayout.scrollFor(0, 10, off), 0);
        float end = ContentLayout.scrollFor(9, 10, off);
        assertEquals(ContentLayout.railWidth(10) + 2 * Metrics.INSET - 960, end, .01f);
    }

    @Test
    public void fewCardsNeverScroll() {
        Metrics.apply(Metrics.COMFORTABLE);
        for (int i = 0; i < 3; i++) assertEquals(0, ContentLayout.scrollFor(i, 3, 0), 0);
        assertEquals(0, ContentLayout.railWidth(0), 0);
    }
}
