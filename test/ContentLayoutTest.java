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
        Metrics.screenTextScale(1f);
    }

    @Test
    public void theHeroNeverOverlapsTheRowsWhenTextIsEnlarged() {
        for (String size : SIZES)
            for (float scale : new float[] {1f, 1.12f, 1.25f, 1.4375f})
                for (boolean below : new boolean[] {false, true}) {
                    Metrics.apply(size);
                    Metrics.screenTextScale(scale);
                    String at = size + " scale=" + scale + " below=" + below;
                    float h = ContentLayout.heroH(below, true);
                    float y = ContentLayout.heroY(below, true);
                    assertTrue(at, y >= ContentLayout.HERO_TOP_MIN);
                    assertTrue(
                            at,
                            y + h <= ContentLayout.appsLabelY(below) - ContentLayout.HERO_GAP + 1e-3f);
                }
    }

    @Test
    public void heroTextGrowsWithTheTextScaleAndStaysBelowTheChrome() {
        Metrics.apply(Metrics.COMFORTABLE);
        Metrics.screenTextScale(1f);
        assertEquals(ContentLayout.META_Y, ContentLayout.metaY(), 0f);
        assertEquals(ContentLayout.DESC_Y, ContentLayout.descY(), 0f);
        assertEquals(ContentLayout.actionsY(), ContentLayout.descY() + ContentLayout.DESC_H + 4, 0f);
        for (float scale : new float[] {1.12f, 1.25f, 1.4375f}) {
            Metrics.screenTextScale(scale);
            assertEquals(ContentLayout.TITLE_H * scale, ContentLayout.titleH(), 1e-3f);
            assertEquals(ContentLayout.DESC_H * scale, ContentLayout.descH(), 1e-3f);
            // Enlarged text leaves the description out instead of reaching into the chrome.
            assertFalse("scale " + scale, ContentLayout.description());
            for (boolean below : new boolean[] {false, true})
                assertTrue("scale " + scale, ContentLayout.heroY(below) >= ContentLayout.HERO_TOP_MIN);
        }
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
                                    <= Metrics.ALL_APPS_PEEK_Y - ContentLayout.HANDLE_CLEAR);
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
                    Math.round(ContentLayout.appTileW() * 9 / 16f), ContentLayout.appTileH(), .01f);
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
        assertTrue(ContentLayout.cardW() < ContentLayout.CARD_MAX_W);
        assertTrue(ContentLayout.cardGap() > ContentLayout.CARD_GAP);
        Metrics.apply(Metrics.COMPACT);
        assertEquals(160, ContentLayout.cardW(), 0);
        assertEquals(10, ContentLayout.cardGap(), 0);
        Metrics.apply(Metrics.COMFORTABLE);
        assertEquals(ContentLayout.CARD_MAX_W, ContentLayout.cardW(), 0);
    }

    @Test
    public void smallerTilesLeaveRoomForTheDescriptionAtNormalText() {
        for (String size : new String[] {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY}) {
            Metrics.apply(size);
            assertTrue(size, ContentLayout.description());
        }
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @Test
    public void theRowOfCardsScrollsOnlyAsFarAsItNeedsTo() {
        Metrics.apply(Metrics.COMFORTABLE);
        float step = ContentLayout.cardW() + ContentLayout.cardGap();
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
    public void theChromeClearsTheHeroAndUsesConcentricPillRadii() {
        assertTrue(ContentLayout.HERO_TOP_MIN > ChromeLayout.bottom());
        assertEquals(ChromeLayout.BAR_H / 2f, ChromeLayout.barRadius(), 0f);
        assertEquals(ChromeLayout.TAB_H / 2f, ChromeLayout.tabRadius(), 0f);
        assertEquals(ChromeLayout.CAPSULE_H / 2f, ChromeLayout.capsuleRadius(), 0f);
        assertEquals(ChromeLayout.BAR_H, ChromeLayout.CAPSULE_H, 0f);
    }

    @Test
    public void cardOverlayLinesNeverCollideAndStayInsideTheCard() {
        for (String size : SIZES) {
            Metrics.apply(size);
            float title = ContentLayout.cardTitleY(), caption = ContentLayout.cardCaptionY();
            float bar = ContentLayout.cardBarY(), h = ContentLayout.cardH();
            assertTrue(size, title >= 0);
            assertTrue(size, title + ContentLayout.CARD_TITLE_H <= caption);
            assertTrue(size, caption + ContentLayout.CARD_CAPTION_H <= bar);
            assertTrue(size, bar + ContentLayout.CARD_BAR_H <= h);
        }
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @Test
    public void compactActionsCollapseTheEmptyDescriptionBand() {
        assertTrue(ContentLayout.actionsY(false) < ContentLayout.actionsY(true));
        for (String size : SIZES)
            for (boolean below : new boolean[] {false, true}) {
                Metrics.apply(size);
                assertTrue(size, ContentLayout.actionsY(false) <= ContentLayout.actionsY(true));
                assertTrue(
                        ContentLayout.heroY(below) + ContentLayout.actionsY(false)
                                < ContentLayout.heroY(below) + ContentLayout.heroH());
            }
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @Test
    public void theNearestCardFollowsTheTileCentre() {
        // A card sits under the tile centre used for Down, not merely card index == column.
        assertEquals(0, ContentLayout.nearestCard(ContentLayout.appCentre(0), 6));
        // Two app tiles sit over each 204-wide card.
        assertEquals(0, ContentLayout.nearestCard(ContentLayout.appCentre(1), 6));
        int target = ContentLayout.nearestCard(ContentLayout.appCentre(5), 6);
        assertTrue(target > 0 && target < 6);
        assertEquals(3, ContentLayout.nearestCard(ContentLayout.appCentre(6), 6));
        assertEquals(0, ContentLayout.nearestCard(0, 0));
    }

    @Test
    public void fewCardsNeverScroll() {
        Metrics.apply(Metrics.COMFORTABLE);
        for (int i = 0; i < 3; i++) assertEquals(0, ContentLayout.scrollFor(i, 3, 0), 0);
        assertEquals(0, ContentLayout.railWidth(0), 0);
    }

    private static final String[] ROW_COMBOS = {
        "continue,apps",
        "recent,apps",
        "continue,recent,apps",
        "recent,continue,apps",
        "apps",
        null,
        ""
    };

    @Test
    public void everyRowCombinationAndHeroStateFitsWithoutOverlap() {
        for (String size : SIZES)
            for (boolean below : new boolean[] {false, true})
                for (String rows : ROW_COMBOS)
                    for (boolean expanded : new boolean[] {true, false}) {
                        Metrics.apply(size);
                        String at =
                                size
                                        + " below="
                                        + below
                                        + " rows="
                                        + rows
                                        + " expanded="
                                        + expanded;
                        int railRows = HomeRows.railRows(rows).size();
                        assertEquals(at, railRows == 0 ? 0 : 1, ContentLayout.railSlots(railRows));
                        float heroTop = ContentLayout.heroY(below, expanded);
                        float heroBottom = heroTop + ContentLayout.heroH(expanded);
                        assertTrue(at, heroTop >= ContentLayout.HERO_TOP_MIN);
                        assertTrue(at, heroTop > ChromeLayout.bottom());
                        assertTrue(
                                at, heroBottom <= ContentLayout.appsLabelY(below, expanded) + .02f);
                        assertTrue(
                                at,
                                heroBottom
                                        <= ContentLayout.appsLabelY(below, expanded)
                                                - ContentLayout.HERO_GAP
                                                + .05f);
                        assertTrue(
                                at,
                                ContentLayout.appsLabelY(below, expanded)
                                        < ContentLayout.appsY(below, expanded));
                        assertTrue(
                                at,
                                ContentLayout.appsY(below, expanded) + ContentLayout.appsH()
                                        <= ContentLayout.cardsLabelY(below, expanded) + .02f);
                        assertTrue(
                                at,
                                ContentLayout.cardsLabelY(below, expanded)
                                        < ContentLayout.cardsY(below, expanded));
                        float cardsBottom =
                                ContentLayout.cardsY(below, expanded) + ContentLayout.cardH();
                        assertTrue(at, cardsBottom <= Metrics.SCREEN_H - Metrics.SAFE + .02f);
                        if (below)
                            assertTrue(
                                    at,
                                    cardsBottom
                                            <= Metrics.ALL_APPS_PEEK_Y
                                                    - ContentLayout.HANDLE_CLEAR
                                                    + .02f);
                        assertTrue(
                                at,
                                ContentLayout.appsLabelY(below, expanded)
                                                + ContentLayout.LABEL_H
                                                + ContentLayout.SECTION_GAP
                                        <= ContentLayout.appsY(below, expanded)
                                                + ContentLayout.APPS_PAD
                                                - ContentLayout.appFocusOverflow()
                                                + .02f);
                        assertTrue(
                                at,
                                ContentLayout.cardsLabelY(below, expanded)
                                                + ContentLayout.LABEL_H
                                                + ContentLayout.SECTION_GAP
                                        <= ContentLayout.cardsY(below, expanded)
                                                - ContentLayout.cardFocusOverflow()
                                                + .02f);
                    }
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @Test
    public void railSlotsShareOnePagedRowForBothRails() {
        assertEquals(0, ContentLayout.railSlots(0));
        assertEquals(1, ContentLayout.railSlots(1));
        assertEquals(1, ContentLayout.railSlots(2));
    }

    @Test
    public void compactHeroIsATitleBandAndLiftsTheRowsClearOfChrome() {
        for (String size : SIZES)
            for (boolean below : new boolean[] {false, true}) {
                Metrics.apply(size);
                String at = size + " below=" + below;
                assertEquals(at, ContentLayout.compactHeroH(), ContentLayout.heroH(false), 0f);
                // Equal when there is no description: the button stays in both states.
                assertTrue(at, ContentLayout.heroH(false) <= ContentLayout.heroH(true));
                assertEquals(
                        at,
                        ContentLayout.heroY(below, true),
                        ContentLayout.heroY(below, false),
                        0f);
                assertTrue(
                        at,
                        ContentLayout.heroY(below, false) + ContentLayout.compactHeroH()
                                < ContentLayout.appsLabelY(below, false));
                assertEquals(
                        at,
                        ContentLayout.heroY(below, false)
                                + ContentLayout.compactHeroH()
                                + ContentLayout.HERO_GAP,
                        ContentLayout.appsLabelY(below, false),
                        .05f);
                assertTrue(
                        at, ContentLayout.appsY(below, false) <= ContentLayout.appsY(below, true));
                assertTrue(
                        at, ContentLayout.cardsY(below, false) <= ContentLayout.cardsY(below, true));
                assertTrue(
                        at,
                        ContentLayout.heroY(below, false) + ContentLayout.compactHeroH()
                                <= ContentLayout.appsLabelY(below, false));
            }
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @Test
    public void defaultExpandedGeometry() {
        Metrics.apply(Metrics.COMFORTABLE);
        assertEquals(143f, ContentLayout.heroH(true), .01f);
        assertEquals(81.6f, ContentLayout.heroY(false, true), .01f);
        assertEquals(236.6f, ContentLayout.appsLabelY(false, true), .01f);
        assertEquals(258.75f, ContentLayout.appsY(false, true), .01f);
        assertEquals(365.75f, ContentLayout.cardsLabelY(false, true), .01f);
        assertEquals(398f, ContentLayout.cardsY(false, true), .01f);
    }
}
