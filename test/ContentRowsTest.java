package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ContentRowsTest {
    @Test
    public void firstAndActiveSkipEmptyRows() {
        boolean[] cards = {false, true, false, true};
        assertEquals(1, ContentRows.firstWithCards(cards));
        assertEquals(1, ContentRows.activeOrFirst(-1, cards));
        assertEquals(3, ContentRows.activeOrFirst(3, cards));
        // An active row that became empty falls back to the first non-empty row.
        assertEquals(1, ContentRows.activeOrFirst(0, cards));
        assertEquals(1, ContentRows.activeOrFirst(2, cards));
        assertEquals(1, ContentRows.activeOrFirst(99, cards));
        assertEquals(-1, ContentRows.firstWithCards(new boolean[] {false, false}));
        assertEquals(-1, ContentRows.firstWithCards(new boolean[0]));
        assertEquals(-1, ContentRows.firstWithCards(null));
        assertEquals(-1, ContentRows.activeOrFirst(0, new boolean[0]));
        assertEquals(-1, ContentRows.activeOrFirst(0, null));
    }

    @Test
    public void nextAndPreviousPagingSkipEmptyRowsAndStopAtTheEnds() {
        boolean[] cards = {true, false, false, true, false, true};
        assertEquals(3, ContentRows.nextWithCards(0, cards));
        assertEquals(5, ContentRows.nextWithCards(3, cards));
        assertEquals(-1, ContentRows.nextWithCards(5, cards));
        assertEquals(-1, ContentRows.nextWithCards(99, cards));
        assertEquals(3, ContentRows.previousWithCards(5, cards));
        assertEquals(0, ContentRows.previousWithCards(3, cards));
        assertEquals(-1, ContentRows.previousWithCards(0, cards));
        assertEquals(-1, ContentRows.previousWithCards(-1, cards));
        assertEquals(-1, ContentRows.nextWithCards(0, null));
        assertEquals(-1, ContentRows.previousWithCards(0, null));
        // Singular rows: no neighbours either way.
        boolean[] one = {true};
        assertEquals(-1, ContentRows.nextWithCards(0, one));
        assertEquals(-1, ContentRows.previousWithCards(0, one));
    }

    @Test
    public void pagingUpExpandsOnlyOnTheTopRail() {
        assertTrue(ContentRows.railUpExpands(0));
        assertFalse(ContentRows.railUpExpands(1));
        assertFalse(ContentRows.railUpExpands(2));
    }

    @Test
    public void progressTickOnlyWhenSomethingVisibleUsesNowPlaying() {
        assertFalse(ContentRows.needsProgressTick(false, false));
        assertTrue(ContentRows.needsProgressTick(true, false));
        assertTrue(ContentRows.needsProgressTick(false, true));
        assertTrue(ContentRows.needsProgressTick(true, true));
    }
}
