package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

/** Compact is packed, Comfortable is normal, Cozy has the most room around things. */
public class DensityTest {
    private static final String[] TIGHT_TO_ROOMY = {
        Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY
    };

    @After
    public void reset() {
        Metrics.apply(Metrics.COMFORTABLE);
    }

    @Test
    public void marginsGapsAndPaddingGrowFromCompactToCozy() {
        float side = 0, space = 0, pad = 0, row = 0;
        for (String size : TIGHT_TO_ROOMY) {
            Metrics.apply(size);
            assertTrue(size, Metrics.side() > side);
            assertTrue(size, Metrics.space() > space);
            assertTrue(size, Metrics.pad() > pad);
            assertTrue(size, Metrics.rowH() - Metrics.tileH > row);
            side = Metrics.side();
            space = Metrics.space();
            pad = Metrics.pad();
            row = Metrics.rowH() - Metrics.tileH;
        }
    }

    @Test
    public void rowsAndTheBoardFillExactlyTheWidthBetweenTheMargins() {
        for (String size : TIGHT_TO_ROOMY) {
            Metrics.apply(size);
            assertEquals(size, 960 - 2 * Metrics.side(), BoardPacker.gridWidth(), .1f);
            float tiles = Metrics.columns * Metrics.tileW + (Metrics.columns - 1) * Metrics.gap;
            assertEquals(size, 960 - 2 * Metrics.INSET, tiles, .1f);
            float dock =
                    Metrics.dockColumns * Metrics.dockTileW
                            + (Metrics.dockColumns - 1) * Metrics.dockGap;
            assertEquals(size, Metrics.DOCK_W, dock, .1f);
        }
    }

    @Test
    public void theBoardSitsBetweenTheTopBarAndTheDockWithRoomForTheDots() {
        for (String size : TIGHT_TO_ROOMY) {
            Metrics.apply(size);
            float bottom = BoardPacker.topY() + BoardPacker.gridHeight();
            float dockTop = Metrics.DOCK_BOTTOM - Metrics.dockTileH;
            assertTrue(size, BoardPacker.topY() >= 70);
            assertTrue(size + " " + (dockTop - bottom), dockTop - bottom >= 12);
        }
    }

    @Test
    public void contentRowsStayOnScreen() {
        for (String size : TIGHT_TO_ROOMY) {
            Metrics.apply(size);
            float apps =
                    ContentLayout.appColumns() * ContentLayout.appTileW()
                            + (ContentLayout.appColumns() - 1) * ContentLayout.appGap();
            assertTrue(size, Metrics.INSET + apps <= 960 - Metrics.INSET + .1f);
            int across = Metrics.COMPACT.equals(size) ? 5 : 4;
            assertTrue(size, Metrics.INSET + ContentLayout.railWidth(across) <= 960 - Metrics.side());
        }
    }
}
