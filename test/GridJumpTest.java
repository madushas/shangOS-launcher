package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class GridJumpTest {
    @Test
    public void oneRowKeepsTheColumn() {
        assertEquals(7, GridJump.next(2, 5, 20, 1));
        assertEquals(2, GridJump.next(7, 5, 20, -1));
    }

    @Test
    public void stopsAtTheFirstAndLastRow() {
        assertEquals(3, GridJump.next(3, 5, 20, -4));
        assertEquals(18, GridJump.next(3, 5, 20, 9));
    }

    @Test
    public void aShortLastRowLandsOnItsLastTile() {
        // 13 tiles in rows of 5: the last row holds 10, 11, 12.
        assertEquals(12, GridJump.next(4, 5, 13, 2));
        assertEquals(11, GridJump.next(1, 5, 13, 2));
    }

    @Test
    public void aHeldKeyMovesMoreRowsAtATime() {
        assertEquals(1, GridJump.rowsFor(0));
        assertEquals(1, GridJump.rowsFor(GridJump.FASTER - 1));
        assertEquals(2, GridJump.rowsFor(GridJump.FASTER));
        assertEquals(3, GridJump.rowsFor(GridJump.FASTEST));
        assertEquals(3, GridJump.rowsFor(500));
    }

    @Test
    public void typingALetterJumpsToTheNextAppThatStartsWithIt() {
        java.util.List<String> names =
                java.util.Arrays.asList("Chrome", "Netflix", "  (Notes)", "Music", "YouTube");
        assertEquals(1, GridJump.nextWithInitial(names, 0, 'n'));
        assertEquals(2, GridJump.nextWithInitial(names, 1, 'N')); // again: the next one
        assertEquals(1, GridJump.nextWithInitial(names, 2, 'n')); // and around
        assertEquals(0, GridJump.nextWithInitial(names, 0, 'c')); // only itself: stays
        assertEquals(-1, GridJump.nextWithInitial(names, 0, 'z'));
        assertEquals(-1, GridJump.nextWithInitial(new java.util.ArrayList<String>(), 0, 'a'));
    }

    @Test
    public void anIndexOutsideTheGridIsRefused() {
        assertEquals(-1, GridJump.next(-1, 5, 20, 1));
        assertEquals(-1, GridJump.next(20, 5, 20, 1));
        assertEquals(-1, GridJump.next(0, 0, 20, 1));
    }
}
