package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlaybackTest {
    @Test
    public void positionExtrapolatesOnlyWhilePlayingAndClampsToDuration() {
        long pos = Playback.position(true, 10_000, 5_000, 1f, 8_000, 30_000);
        assertEquals(13_000, pos);
        assertEquals(10_000, Playback.position(false, 10_000, 5_000, 1f, 8_000, 30_000));
        assertEquals(30_000, Playback.position(true, 29_000, 5_000, 2f, 8_000, 30_000));
        assertEquals(0, Playback.position(true, -2_000, 0, 1f, 8_000, 30_000));
    }

    @Test
    public void progressAndPairedTextAreSafeWithoutADuration() {
        assertEquals(0f, Playback.progress(10_000, 0), 0f);
        assertEquals(.5f, Playback.progress(10_000, 20_000), 0f);
        assertEquals(1f, Playback.progress(30_000, 20_000), 0f);
        assertEquals("", Playback.paired(10_000, 0));
        assertEquals("0:10 / 0:20", Playback.paired(10_000, 20_000));
        assertEquals("1:02:03", Playback.time(3_723_000));
        assertEquals("0:00", Playback.time(-5_000));
    }

    @Test
    public void nowPlayingProgressIsAValidFraction() {
        float p = Playback.progress(45_000, 180_000);
        assertTrue(p > 0 && p < 1);
        assertFalse(p == 0);
    }
}
