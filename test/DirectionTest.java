package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DirectionTest {
    @Test
    public void leftToRightKeepsTheKeyAsTheStep() {
        assertEquals(1, Direction.logical(1, false));
        assertEquals(-1, Direction.logical(-1, false));
        assertEquals(1, Direction.mirror(1, false));
    }

    @Test
    public void rightToLeftFlipsOnlyTheHorizontalKeys() {
        // Right is the way back in a mirrored layout, left is forward.
        assertEquals(-1, Direction.logical(1, true));
        assertEquals(1, Direction.logical(-1, true));
        assertEquals(-1, Direction.mirror(1, true));
        assertEquals(1, Direction.mirror(-1, true));
    }

    @Test
    public void aRoundTripIsAlwaysTheIdentity() {
        for (boolean rtl : new boolean[] {false, true})
            for (int step : new int[] {-1, 0, 1})
                assertEquals(step, Direction.logical(Direction.mirror(step, rtl), rtl));
    }
}
