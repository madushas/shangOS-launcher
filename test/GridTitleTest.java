package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GridTitleTest {
    private static final Words W = TestStrings.words();
    @Test
    public void thePositionIsOneBasedAndNamesTheApp() {
        assertEquals("37 of 142  ·  YouTube", GridTitle.text(W, 36, 142, "YouTube"));
    }

    @Test
    public void theFirstAndLastAppsReadAsOneAndTotal() {
        assertEquals("1 of 142  ·  A", GridTitle.text(W, 0, 142, "A"));
        assertEquals("142 of 142  ·  Z", GridTitle.text(W, 141, 142, "Z"));
    }

    @Test
    public void aListOfOneReadsOneOfOne() {
        assertEquals("1 of 1  ·  Only", GridTitle.text(W, 0, 1, "Only"));
    }

    @Test
    public void withoutANameOnlyThePositionShows() {
        assertEquals("5 of 9", GridTitle.text(W, 4, 9, null));
        assertEquals("5 of 9", GridTitle.text(W, 4, 9, ""));
    }

    @Test
    public void noFocusOrAnEmptyListShowsNothing() {
        assertEquals("", GridTitle.text(W, -1, 142, "X"));
        assertEquals("", GridTitle.text(W, 0, 0, "X"));
        assertEquals("", GridTitle.text(W, 142, 142, "X"));
    }

    @Test
    public void validMeansInsideTheList() {
        assertTrue(GridTitle.valid(0, 1));
        assertTrue(GridTitle.valid(141, 142));
        assertFalse(GridTitle.valid(-1, 5));
        assertFalse(GridTitle.valid(5, 5));
        assertFalse(GridTitle.valid(0, 0));
    }

    @Test
    public void writingReusesTheBuilderAndClearsWhatWasThere() {
        StringBuilder sb = new StringBuilder();
        assertSame(sb, GridTitle.write(W, sb, 99, 100, "Long app name here"));
        assertEquals("100 of 100  ·  Long app name here", sb.toString());
        GridTitle.write(W, sb, 0, 100, "B");
        assertEquals("1 of 100  ·  B", sb.toString());
        GridTitle.write(W, sb, -1, 100, "B");
        assertEquals(0, sb.length());
    }

    @Test
    public void aNameWithADotOrDigitsIsKeptAsIs() {
        assertEquals("2 of 3  ·  4K Player.", GridTitle.text(W, 1, 3, "4K Player."));
    }
}
