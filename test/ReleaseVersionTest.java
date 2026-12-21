package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ReleaseVersionTest {
    @Test
    public void majorMinorPatchOrderNaturally() {
        assertTrue(ReleaseVersion.compare("1.0.0", "2.0.0") < 0);
        assertTrue(ReleaseVersion.compare("2.0.0", "1.9.9") > 0);
        assertTrue(ReleaseVersion.compare("1.2.0", "1.10.0") < 0);
        assertTrue(ReleaseVersion.compare("1.2.3", "1.2.4") < 0);
        assertTrue(ReleaseVersion.isNewer("1.2.3", "1.3.0"));
        assertTrue(ReleaseVersion.isNewer("1.2.3", "2.0.0"));
        assertFalse(ReleaseVersion.isNewer("2.0.0", "1.2.3"));
        assertEquals(0, ReleaseVersion.compare("1.2.3", "1.2.3"));
        assertFalse(ReleaseVersion.isNewer("1.2.3", "1.2.3"));
    }

    @Test
    public void prereleaseIsOlderThanTheStableRelease() {
        assertTrue(ReleaseVersion.compare("1.2.3-beta.1", "1.2.3") < 0);
        assertTrue(ReleaseVersion.compare("1.2.3", "1.2.3-beta.1") > 0);
        assertTrue(ReleaseVersion.isNewer("1.2.3-beta.1", "1.2.3"));
        assertFalse(ReleaseVersion.isNewer("1.2.3", "1.2.3-beta.1"));
        assertTrue(ReleaseVersion.compare("1.2.3-alpha.1", "1.2.3-beta.1") < 0);
        assertTrue(ReleaseVersion.compare("1.2.3-alpha", "1.2.3-alpha.1") < 0);
        assertTrue(ReleaseVersion.compare("1.2.3-rc1", "1.2.3-rc2") < 0);
    }

    @Test
    public void prereleaseIdentifiersCompareNumericThenLexical() {
        assertTrue(ReleaseVersion.compare("1.0.0-2", "1.0.0-10") < 0); // numeric 2 < 10
        assertTrue(ReleaseVersion.compare("1.0.0-1", "1.0.0-alpha") < 0); // numeric < lexical
        assertTrue(ReleaseVersion.compare("1.0.0-alpha", "1.0.0-beta") < 0);
        assertTrue(ReleaseVersion.compare("1.0.0-alpha.1", "1.0.0-alpha.beta") < 0);
        assertEquals(0, ReleaseVersion.compare("1.0.0-alpha.1", "1.0.0-alpha.1"));
    }

    @Test
    public void buildMetadataIsIgnored() {
        assertEquals(0, ReleaseVersion.compare("1.2.3+abc", "1.2.3+xyz"));
        assertFalse(ReleaseVersion.isNewer("1.2.3+abc", "1.2.3+xyz"));
        assertFalse(ReleaseVersion.isNewer("1.2.3+xyz", "1.2.3+abc"));
        assertEquals(0, ReleaseVersion.compare("1.2.3-beta+1", "1.2.3-beta+2"));
        assertEquals("1.2.3-beta.1", ReleaseVersion.normalizeTag("1.2.3-beta.1+build.7"));
        assertEquals("1.2.4", ReleaseVersion.normalizeTag("1.2.4+meta"));
    }

    @Test
    public void optionalVPrefixIsAcceptedAndNormalized() {
        assertEquals("1.2.3", ReleaseVersion.normalizeTag("v1.2.3"));
        assertEquals("1.2.3-beta.1", ReleaseVersion.normalizeTag("v1.2.3-beta.1"));
        assertEquals(0, ReleaseVersion.compare("v1.2.3", "1.2.3"));
        assertTrue(ReleaseVersion.isNewer("1.2.3", "v1.2.4"));
        assertTrue(ReleaseVersion.isNewer("v1.2.3", "v1.2.4"));
        assertNotNull(ReleaseVersion.parse("v9.0.0"));
    }

    @Test
    public void malformedAndOversizedInputsFailSafely() {
        String longTag = "v1.2.3-" + "a".repeat(ReleaseVersion.MAX_TAG);
        for (String bad :
                new String[] {
                    null,
                    "",
                    "v",
                    "V1.2.3",
                    "1",
                    "1.2",
                    "1.2.3.4",
                    " 1.2.3",
                    "1.2.3 ",
                    "1.2.3\n",
                    "1.2.3-",
                    "1.2.3-+build",
                    "1.2.3+",
                    "1.2.3+a..b",
                    "1.2.3-.beta",
                    "1.2.3-beta..1",
                    "01.2.3",
                    "1.02.3",
                    "1.2.03",
                    "1.2.3-01",
                    "1.2.3-β",
                    "1.2.3+build!",
                    "1.2.3-01+ok",
                    "1000000000.0.0",
                    "1.2.3.4.5",
                    longTag
                }) {
            assertNull(String.valueOf(bad), ReleaseVersion.parse(bad));
            assertNull(String.valueOf(bad), ReleaseVersion.normalizeTag(bad));
        }
        assertFalse(ReleaseVersion.isNewer("garbage", "1.2.3"));
        assertFalse(ReleaseVersion.isNewer("1.2.3", "garbage"));
        assertFalse(ReleaseVersion.isNewer(null, "1.2.3"));
        assertEquals(0, ReleaseVersion.compare("garbage", "1.2.3"));
        assertEquals(0, ReleaseVersion.compare((ReleaseVersion) null, null));
    }

    @Test
    public void boundsAllowNineDigitComponentsAndRejectTen() {
        ReleaseVersion max = ReleaseVersion.parse("999999999.999999999.999999999");
        assertNotNull(max);
        assertEquals(999999999, max.major);
        assertNotNull(ReleaseVersion.parse("1.2.3-" + "a".repeat(ReleaseVersion.MAX_TAG - 6)));
        assertNull(ReleaseVersion.parse("1000000000.0.0"));
        assertNull(ReleaseVersion.parse("1.2.3-" + "a".repeat(ReleaseVersion.MAX_TAG)));
    }
}
