package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LookPresetTest {
    @Test
    public void stableIdsLabelsAndSafeFallback() {
        assertEquals("original", LookPreset.ORIGINAL.id);
        assertEquals("Original", LookPreset.ORIGINAL.label);
        assertEquals("oled", LookPreset.OLED.id);
        assertEquals("OLED / Midnight", LookPreset.OLED.label);
        assertEquals("original", LookPreset.normalize(null));
        assertEquals("original", LookPreset.normalize("midnight"));
        assertEquals("oled", LookPreset.normalize("oled"));
        assertEquals(LookPreset.ORIGINAL, LookPreset.from("nonsense"));
        assertEquals(LookPreset.OLED, LookPreset.from("oled"));
        assertFalse(LookPreset.ORIGINAL.isOled());
        assertTrue(LookPreset.OLED.isOled());
        assertEquals(0, LookPreset.index("original"));
        assertEquals(1, LookPreset.index("oled"));
        assertEquals("oled", LookPreset.key(1));
        assertEquals("original", LookPreset.key(7));
        assertEquals("OLED / Midnight", LookPreset.label("oled"));
        assertEquals("Original", LookPreset.label("bogus"));
        String[] labels = LookPreset.labels();
        assertEquals(2, labels.length);
        assertEquals("Original", labels[0]);
        assertEquals("OLED / Midnight", labels[1]);
    }
}
