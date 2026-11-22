package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GlideTest {
    @Test
    public void eachFrameClosesAShareOfTheDistanceAndNeverOvershoots() {
        float y = 0;
        for (int frame = 0; frame < 120; frame++) {
            float next = Glide.step(y, 400, 16.7f);
            assertTrue(next >= y && next <= 400);
            y = next;
        }
        assertEquals(400f, y, 0f);
    }

    @Test
    public void aNewTargetKeepsTheCurrentPositionSoNothingJumps() {
        float y = 0;
        for (int frame = 0; frame < 6; frame++) y = Glide.step(y, 300, 16.7f);
        float afterRetarget = Glide.step(y, 100, 16.7f);
        assertTrue(Math.abs(afterRetarget - y) < 60); // a small move, not a restart
        assertTrue(afterRetarget < y); // towards the new target
    }

    @Test
    public void aLongFrameMovesFurtherButStillStopsAtTheTarget() {
        assertTrue(Glide.step(0, 100, 50) > Glide.step(0, 100, 16.7f));
        assertEquals(100f, Glide.step(99.8f, 100, 16.7f), 0f);
    }
}
