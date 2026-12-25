package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

public class PageDockTest {
    @Test
    public void theCurrentPageIsTheWidePill() {
        assertArrayEquals(new float[] {7, 20, 7}, PageDock.widths(3, 1), 0f);
        assertArrayEquals(new float[] {20}, PageDock.widths(1, 0), 0f);
        assertEquals(0, PageDock.widths(0, 0).length);
    }

    @Test
    public void theDockWidthAddsEveryDotAndGap() {
        // 3 dots (7 + 20 + 7) and 2 gaps of 12.
        assertEquals(58f, PageDock.width(3, 1), 0f);
        assertEquals(20f, PageDock.width(1, 0), 0f);
        assertEquals(0f, PageDock.width(0, 0), 0f);
    }

    @Test
    public void theRowIsCentredAndMirrorsInRtl() {
        float[] ltr = PageDock.offsets(3, 0, 100, false);
        assertEquals(21f, ltr[0], 0f); // (100 - 58) / 2
        assertEquals(53f, ltr[1], 0f); // 21 + 20 + 12
        assertEquals(72f, ltr[2], 0f); // 53 + 7 + 12
        float[] rtl = PageDock.offsets(3, 0, 100, true);
        assertEquals(72f, rtl[0], 0f); // page one at the right edge
        assertEquals(53f, rtl[1], 0f);
        assertEquals(21f, rtl[2], 0f);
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
