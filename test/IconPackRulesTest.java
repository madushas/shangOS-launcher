package dev.madusha.shangos;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.madusha.shangos.IconPackRules.Picture;
import dev.madusha.shangos.IconPackRules.Source;
import org.junit.Test;

/** The off-device decisions the loader makes: source order, precedence, selection and failures. */
public class IconPackRulesTest {
    @Test
    public void compiledXmlIsTriedBeforeRawAndAssets() {
        assertArrayEquals(
                new Source[] {Source.XML, Source.RAW, Source.ASSETS}, IconPackRules.SOURCES);
        assertArrayEquals(
                new String[] {"appfilter.xml", "appfilter"}, IconPackRules.ASSET_NAMES);
    }

    @Test
    public void precedenceIsCustomThenPackThenBundled() {
        assertEquals(Picture.CUSTOM, IconPackRules.picture(true, true, true));
        assertEquals(Picture.CUSTOM, IconPackRules.picture(true, false, false));
        assertEquals(Picture.PACK, IconPackRules.picture(false, true, true));
        assertEquals(Picture.PACK, IconPackRules.picture(false, true, false));
        assertEquals(Picture.BUNDLED, IconPackRules.picture(false, false, true));
        assertEquals(Picture.NONE, IconPackRules.picture(false, false, false));
    }

    @Test
    public void selectionRefusesInvalidPackagesAndAllowsNone() {
        assertEquals("", IconPackRules.packageName(null));
        assertEquals("", IconPackRules.packageName(""));
        assertEquals("", IconPackRules.packageName("../com.example"));
        assertEquals("", IconPackRules.packageName("com/example"));
        assertEquals("com.example.pack", IconPackRules.packageName("com.example.pack"));
    }

    @Test
    public void onlyANonEmptyFilterIsUsable() {
        assertFalse(IconPackRules.usable(null));
        assertFalse(IconPackRules.usable(IconPackFilter.empty()));
        IconPackFilter.Entries entries = IconPackFilter.entries();
        entries.item(null, "com.example.app", "x");
        assertTrue(IconPackRules.usable(entries.build()));
    }

    @Test
    public void permanentFailuresAreRememberedAndTransientOnesRetryTwice() {
        assertTrue(IconPackRules.rememberFailure(true, 0));
        assertFalse(IconPackRules.rememberFailure(false, -1));
        assertFalse(IconPackRules.rememberFailure(false, 1));
        assertTrue(IconPackRules.rememberFailure(false, 2));
        assertEquals(1, IconPackRules.nextAttempts(-1));
        assertEquals(2, IconPackRules.nextAttempts(1));
        assertEquals(3, IconPackRules.nextAttempts(2));
    }
}
