package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import org.junit.Test;

/** The pool and layout arithmetic of the recycling tile grid (no Views). */
public class TileGridTest {
    // 150 apps, 5 a row = 30 rows of 200 px in a 700 px window (3.5 rows).
    private final TileSlots slots = new TileSlots(150, 5, 200, 700);

    @Test
    public void thePoolIsTheVisibleSpanPlusTheFocusLead() {
        assertEquals(4 + 1 + TileSlots.FOCUS_LEAD, TileSlots.poolRows(700, 200)); // ceil(3.5) + 1 + 4
        assertEquals(1 + 1 + TileSlots.FOCUS_LEAD, TileSlots.poolRows(200, 200)); // one row exactly
        assertEquals(9, slots.pool);
    }

    @Test
    public void thePoolNeverHasMoreRowsThanTheGridDoes() {
        assertEquals(1, new TileSlots(3, 5, 200, 700).pool);
        assertEquals(2, new TileSlots(6, 5, 200, 700).pool);
        assertEquals(0, new TileSlots(0, 5, 200, 700).pool);
    }

    @Test
    public void aSmallGridKeepsEveryTileAlive() {
        TileSlots small = new TileSlots(40, 5, 200, 700); // 8 rows, pool 9 -> 8
        assertEquals(8, small.pool);
        HashSet<Integer> used = new HashSet<>();
        for (int r = 0; r < small.rows; r++) used.add(small.slot(r));
        assertEquals(8, used.size());
    }

    @Test
    public void keepingThePoolStableLetsLiveFilteringReuseTiles() {
        TileSlots full = new TileSlots(150, 5, 200, 700);
        TileSlots filtered = new TileSlots(3, 5, 200, 700, full.pool);
        assertEquals(full.pool, filtered.pool);
        assertEquals(1, filtered.rows);
        assertEquals(0, filtered.slot(0));
        assertEquals(full.pool, new TileSlots(0, 5, 200, 700, full.pool).pool);
        // A fixed pool never lets two needed rows share a slot while rows <= pool.
        HashSet<Integer> used = new HashSet<>();
        for (int r = 0; r < filtered.rows; r++) assertTrue(used.add(filtered.slot(r)));
    }

    @Test
    public void reusablePoolHandlesZeroResultsReuseAndGrowth() {
        // Existing pool is kept when results shrink or disappear, and when the count fits it.
        assertEquals(9, TileSlots.reusablePool(3, 5, 200, 700, 9));
        assertEquals(9, TileSlots.reusablePool(0, 5, 200, 700, 9));
        assertEquals(9, TileSlots.reusablePool(150, 5, 200, 700, 9));
        // A grid with no built pool or one too small for the new count must rebuild.
        assertEquals(0, TileSlots.reusablePool(3, 5, 200, 700, 0));
        assertEquals(0, TileSlots.reusablePool(6, 5, 200, 700, 1));
        assertEquals(1, TileSlots.reusablePool(3, 5, 200, 700, 1));
        // Zero results then results again reuses the kept pool without sharing row slots.
        int keep = TileSlots.reusablePool(0, 5, 200, 700, 9);
        TileSlots none = new TileSlots(0, 5, 200, 700, keep);
        assertEquals(9, none.pool);
        assertEquals(0, none.rows);
        TileSlots back = new TileSlots(3, 5, 200, 700, keep);
        assertEquals(9, back.pool);
        assertEquals(1, back.rows);
        assertEquals(0, back.slot(0));
    }

    @Test
    public void rowsAreCountedFromTheAppsAndPartlyFilledRowsCount() {
        assertEquals(30, slots.rows);
        assertEquals(31, new TileSlots(151, 5, 200, 700).rows);
        assertEquals(6000, slots.contentHeight());
        assertEquals(0, new TileSlots(0, 5, 200, 700).contentHeight());
    }

    @Test
    public void anIndexIsInItsRowAndRowsAreStackedFromTheTop() {
        assertEquals(0, slots.rowOf(4));
        assertEquals(1, slots.rowOf(5));
        assertEquals(29, slots.rowOf(149));
        assertEquals(0, slots.rowTop(0));
        assertEquals(600, slots.rowTop(3));
    }

    @Test
    public void atTheTopTheFirstRowsShow() {
        assertEquals(0, slots.first(0));
        assertEquals(3, slots.last(0)); // 700 px: rows 0..3 (the fourth is partly shown)
    }

    @Test
    public void whileThePaddingShowsTheFirstRowIsStillRowZero() {
        assertEquals(0, slots.first(-40));
        assertEquals(3, slots.last(-40));
    }

    @Test
    public void scrolledPartwayTheRowsAreThoseCrossingTheWindow() {
        assertEquals(2, slots.first(450)); // row 2 spans 400..600
        assertEquals(5, slots.last(450)); // 450..1149: row 5 spans 1000..1200
        assertEquals(2, slots.first(400));
        assertEquals(5, slots.last(400)); // 400..1099
        assertEquals(1, slots.first(399));
    }

    @Test
    public void atTheBottomTheLastRowIsTheLastShown() {
        int bottom = slots.contentHeight() - 700;
        assertEquals(29, slots.last(bottom));
        assertEquals(29, slots.last(bottom + 500)); // past the end is clamped
        assertEquals(26, slots.first(bottom));
    }

    @Test
    public void aRowKeepsItsSlotAcrossTheWholeRing() {
        for (int r = 0; r < slots.rows; r++) {
            assertEquals(r % 9, slots.slot(r));
            assertEquals(slots.slot(r), slots.slot(r + 9));
        }
    }

    /**
     * The property the pool rests on: at every scroll position, the rows showing and one row within
     * focus-lead reach of the window (where focus may be) never share a slot.
     */
    @Test
    public void noTwoRowsNeededAtOnceShareASlot() {
        for (int y = -50; y <= slots.contentHeight(); y += 37) {
            int first = slots.first(y), last = slots.last(y);
            for (int focus = 0; focus < slots.rows; focus++) {
                if (!slots.reachable(focus, y)) continue;
                HashSet<Integer> used = new HashSet<>();
                for (int r = first; r <= last; r++) assertTrue(used.add(slots.slot(r)));
                if (focus < first || focus > last)
                    assertTrue("y=" + y + " focus=" + focus, used.add(slots.slot(focus)));
            }
        }
    }

    @Test
    public void theVisibleSpanNeverExceedsThePool() {
        for (int y = -50; y <= slots.contentHeight() + 200; y += 13)
            assertTrue(slots.last(y) - slots.first(y) + 1 <= slots.pool - TileSlots.FOCUS_LEAD);
    }

    @Test
    public void aRowJustBeyondTheWindowIsReachableAndAFarOneIsNot() {
        assertTrue(slots.reachable(3 + TileSlots.FOCUS_LEAD, 0));
        assertFalse(slots.reachable(3 + TileSlots.FOCUS_LEAD + 1, 0));
        assertTrue(slots.reachable(0, 0));
        assertTrue(slots.reachable(10, 1200)); // first 6 - 4 = 2 .. last 9 + 4
        assertFalse(slots.reachable(1, 1200));
    }

    @Test
    public void aReachableRowNeedsNoRunway() {
        assertEquals(0, slots.runway(5, 0));
        assertEquals(1234, slots.runway(8, 1234));
    }

    @Test
    public void aFarRowDownIsScrolledToWithinReachOfTheWindow() {
        int to = slots.runway(29, 0);
        assertTrue(slots.reachable(29, to));
        assertTrue(to > 0);
        // The row is left FOCUS_LEAD - 1 rows beyond the last one shown, so the glide is short.
        assertEquals(29 - (TileSlots.FOCUS_LEAD - 1), slots.last(to));
    }

    @Test
    public void aFarRowUpIsScrolledToToo() {
        int to = slots.runway(0, 5000);
        assertTrue(slots.reachable(0, to));
        assertEquals(0 + (TileSlots.FOCUS_LEAD - 1), slots.first(to));
    }

    @Test
    public void theRunwayStaysInsideTheContent() {
        for (int row = 0; row < slots.rows; row++)
            for (int y = 0; y <= slots.contentHeight() - 700; y += 311) { // real scroll positions
                int to = slots.runway(row, y);
                assertTrue(to >= 0 && to <= slots.contentHeight() - 700);
                assertTrue(slots.reachable(row, to));
            }
    }

    @Test
    public void rotateMovesOneElementAndShiftsTheOnesBetween() {
        ArrayList<String> l = new ArrayList<>(Arrays.asList("a", "b", "c", "d", "e"));
        TileSlots.rotate(l, 1, 3);
        assertEquals(Arrays.asList("a", "c", "d", "b", "e"), l);
        TileSlots.rotate(l, 3, 0);
        assertEquals(Arrays.asList("b", "a", "c", "d", "e"), l);
        TileSlots.rotate(l, 2, 2);
        assertEquals(Arrays.asList("b", "a", "c", "d", "e"), l);
    }

    @Test
    public void rotateAgreesWithTheSavedOrderRule() {
        // moving "b" over "d" (after it) in the saved order is the same as moving it from 1 to 3
        ArrayList<String> order = new ArrayList<>(Arrays.asList("a", "b", "c", "d", "e"));
        ArrayList<String> grid = new ArrayList<>(order);
        AppList.Edit edit = AppList.moveOver(order, new HashSet<>(), "b", "d", true);
        TileSlots.rotate(grid, 1, 3);
        assertEquals(edit.order, grid);
    }
}
