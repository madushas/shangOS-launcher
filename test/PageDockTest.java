package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

public class PageDockTest {
    @Test
    public void theCurrentPageIsTheWidePill() {
        assertArrayEquals(new float[] {6, 16, 6}, PageDock.widths(3, 1), 0f);
        assertArrayEquals(new float[] {16}, PageDock.widths(1, 0), 0f);
        assertEquals(0, PageDock.widths(0, 0).length);
    }

    @Test
    public void theDockWidthAddsEveryDotAndGap() {
        // 3 dots (6 + 16 + 6) and 2 gaps of 6.
        assertEquals(40f, PageDock.width(3, 1), 0f);
        assertEquals(16f, PageDock.width(1, 0), 0f);
        assertEquals(0f, PageDock.width(0, 0), 0f);
    }

    @Test
    public void theRowIsCentredAndMirrorsInRtl() {
        float[] ltr = PageDock.offsets(3, 0, 100, false);
        assertEquals(30f, ltr[0], 0f); // (100 - 40) / 2
        assertEquals(52f, ltr[1], 0f); // 30 + 16 + 6
        assertEquals(64f, ltr[2], 0f); // 52 + 6 + 6
        float[] rtl = PageDock.offsets(3, 0, 100, true);
        assertEquals(64f, rtl[0], 0f); // page one at the right edge
        assertEquals(52f, rtl[1], 0f);
        assertEquals(30f, rtl[2], 0f);
    }

    @Test
    public void everyDotStaysInsideTheDock() {
        for (int pages = 1; pages <= 8; pages++)
            for (int current = 0; current < pages; current++) {
                float[] offsets = PageDock.offsets(pages, current, 200, false);
                float[] widths = PageDock.widths(pages, current);
                for (int i = 0; i < pages; i++) {
                    assertTrue(offsets[i] >= 0);
                    assertTrue(offsets[i] + widths[i] <= 200);
                }
            }
    }
}
