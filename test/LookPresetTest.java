package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LookPresetTest {
    @Test
    public void stableIdsLabelsAndSafeFallback() {
        assertEquals("original", LookPreset.ORIGINAL.id);
        assertEquals("oled", LookPreset.OLED.id);
        assertEquals("Original", TestStrings.get("look_original"));
        assertEquals("OLED / Midnight", TestStrings.get("look_oled"));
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
    }
}
