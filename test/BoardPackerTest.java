package dev.madusha.shangos;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class BoardPackerTest {
    @org.junit.Before
    public void baseLayout() {
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @org.junit.After
    public void restoreLayout() {
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @Test
    public void layoutSizesResizeTheWidgetGrid() {
        Metrics.apply(Metrics.COMPACT);
        assertEquals(210f, BoardPacker.cellW(), 0f);
        assertEquals(160f, BoardPacker.cellH(), 0f);
        assertEquals(8f, BoardPacker.gap(), 0f);
        assertEquals(864f, BoardPacker.gridWidth(), .01f);
        assertEquals(328f, BoardPacker.gridHeight(), 0f);
        Metrics.apply(Metrics.COMFORTABLE);
        assertEquals(204f, BoardPacker.cellW(), 0f);
        assertEquals(328f, BoardPacker.gridHeight(), 0f);
        Metrics.apply(Metrics.COZY);
        assertEquals(192f, BoardPacker.cellW(), 0f);
        assertEquals(144f, BoardPacker.cellH(), 0f);
        assertEquals(32f, BoardPacker.gap(), 0f);
        assertEquals(864f, BoardPacker.gridWidth(), .01f);
        assertEquals(320f, BoardPacker.gridHeight(), 0f);
    }

    private static BoardPacker.Item item(String id, BoardPacker.Size size) {
        return new BoardPacker.Item(id, size);
    }

    private static List<BoardPacker.Item> items(BoardPacker.Item... entries) {
        return Arrays.asList(entries);
    }

    @Test
    public void gridGeometryFillsTheRow() {
        assertEquals(4, BoardPacker.COLS);
        assertEquals(2, BoardPacker.ROWS);
        assertEquals(204f, BoardPacker.CELL_W, 0f);
        assertEquals(156f, BoardPacker.CELL_H, 0f);
        assertEquals(16f, BoardPacker.GAP, 0f);
        // 4 cells and 3 gaps are exactly the 864-unit widget row.
        assertEquals(864f, BoardPacker.COLS * BoardPacker.CELL_W + (BoardPacker.COLS - 1) * BoardPacker.GAP, 0f);
        assertEquals(328f, BoardPacker.ROWS * BoardPacker.CELL_H + (BoardPacker.ROWS - 1) * BoardPacker.GAP, 0f);
    }

    @Test
    public void sizesMeasureTheirCells() {
        BoardPacker.Slot s = new BoardPacker.Slot("a", BoardPacker.Size.S, 0, 0);
        BoardPacker.Slot w = new BoardPacker.Slot("b", BoardPacker.Size.W, 1, 0);
        BoardPacker.Slot l = new BoardPacker.Slot("c", BoardPacker.Size.L, 2, 1);
        assertEquals(204f, s.width(), 0f);
        assertEquals(156f, s.height(), 0f);
        assertEquals(424f, w.width(), 0f);
        assertEquals(156f, w.height(), 0f);
        assertEquals(424f, l.width(), 0f);
        assertEquals(328f, l.height(), 0f);
        assertEquals(0f, s.x(), 0f);
        assertEquals(220f, w.x(), 0f);
        assertEquals(1 * 172f, l.y(), 0f);
    }

    @Test
    public void smallCardsFillRowsInOrderAndOverflow() {
        ArrayList<BoardPacker.Item> all = new ArrayList<>();
        for (int i = 0; i < 9; i++) all.add(item("s" + i, BoardPacker.Size.S));
        ArrayList<BoardPacker.Slot> page = BoardPacker.pack(all);
        assertEquals(8, page.size());
        for (int i = 0; i < 4; i++) {
            assertEquals("s" + i, page.get(i).id);
            assertEquals(i, page.get(i).col);
            assertEquals(0, page.get(i).row);
        }
        assertEquals("s4", page.get(4).id);
        assertEquals(0, page.get(4).col);
        assertEquals(1, page.get(4).row);
        assertEquals(3, page.get(7).col);
    }

    @Test
    public void wideCardsTakeTwoCellsAndTheNextCardFillsTheRest() {
        ArrayList<BoardPacker.Slot> page =
                BoardPacker.pack(
                        items(
                                item("w", BoardPacker.Size.W),
                                item("s", BoardPacker.Size.S),
                                item("t", BoardPacker.Size.S)));
        assertEquals(3, page.size());
        assertEquals(0, page.get(0).col);
        assertEquals(2, page.get(1).col);
        assertEquals(3, page.get(2).col);
    }

    @Test
    public void laterCardsFillHolesUnderALargeOne() {
        // L takes both rows of the first two columns; S sits at (2, 0); W then fills (2, 1)-(3, 1)
        // instead of starting a new page.
        ArrayList<BoardPacker.Slot> page =
                BoardPacker.pack(
                        items(
                                item("l", BoardPacker.Size.L),
                                item("s", BoardPacker.Size.S),
                                item("w", BoardPacker.Size.W)));
        assertEquals(3, page.size());
        assertEquals(0, page.get(0).col);
        assertEquals(0, page.get(0).row);
        assertEquals(2, page.get(1).col);
        assertEquals(0, page.get(1).row);
        assertEquals(2, page.get(2).col);
        assertEquals(1, page.get(2).row);
    }

    @Test
    public void packingNeverCentresAGroup() {
        ArrayList<BoardPacker.Slot> one =
                BoardPacker.pack(items(item("only", BoardPacker.Size.S)));
        assertEquals(1, one.size());
        assertEquals(0f, one.get(0).x(), 0f);
        ArrayList<BoardPacker.Slot> wide =
                BoardPacker.pack(items(item("w", BoardPacker.Size.W)));
        assertEquals(0f, wide.get(0).x(), 0f);
    }

    @Test
    public void pagesKeepOrderAndEachPageStartsAtTheFirstColumn() {
        ArrayList<BoardPacker.Item> all = new ArrayList<>();
        for (int i = 0; i < 5; i++) all.add(item("w" + i, BoardPacker.Size.W));
        ArrayList<ArrayList<BoardPacker.Slot>> pages = BoardPacker.pages(all);
        assertEquals(2, pages.size());
        assertEquals(4, pages.get(0).size());
        assertEquals(1, pages.get(1).size());
        assertEquals("w0", pages.get(0).get(0).id);
        assertEquals("w4", pages.get(1).get(0).id);
        assertEquals(0f, pages.get(1).get(0).x(), 0f);
        assertTrue(BoardPacker.pages(new ArrayList<>()).isEmpty());
    }

    @Test
    public void nullEntriesAreSkipped() {
        ArrayList<BoardPacker.Slot> page =
                BoardPacker.pack(Arrays.asList(null, item("s", BoardPacker.Size.S)));
        assertEquals(1, page.size());
        assertEquals("s", page.get(0).id);
    }

    private static BoardPacker.Item flex(
            String id, BoardPacker.Size size, BoardPacker.Size min, BoardPacker.Size max) {
        return new BoardPacker.Item(id, size, min, max);
    }

    private static int cells(java.util.List<BoardPacker.Slot> page) {
        int n = 0;
        for (BoardPacker.Slot slot : page) n += slot.size.cols * slot.size.rows;
        return n;
    }

    /** Default order with Weather on: page one has no hole. */
    @org.junit.Test
    public void aCardShrinksToFillTheLastCell() {
        BoardPacker.Size s = BoardPacker.Size.S, w = BoardPacker.Size.W, l = BoardPacker.Size.L;
        java.util.ArrayList<java.util.ArrayList<BoardPacker.Slot>> pages =
                BoardPacker.pages(
                        java.util.Arrays.asList(
                                flex("upnext", l, l, l),
                                flex("clock", w, s, w),
                                flex("weather", s, s, w),
                                flex("inputs", w, w, w),
                                flex("control", w, s, w),
                                flex("music", w, s, l)));
        org.junit.Assert.assertEquals(8, cells(pages.get(0)));
        org.junit.Assert.assertEquals("inputs", pages.get(1).get(0).id);
    }

    @org.junit.Test
    public void aCardGrowsIntoAHoleUpToItsLargestSize() {
        BoardPacker.Size s = BoardPacker.Size.S, w = BoardPacker.Size.W;
        BoardPacker.Slot slot =
                BoardPacker.pages(java.util.Arrays.asList(flex("weather", s, s, w))).get(0).get(0);
        org.junit.Assert.assertEquals(w, slot.size);
    }
}
