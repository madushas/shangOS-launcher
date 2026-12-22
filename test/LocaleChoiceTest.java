package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Locale;

public class LocaleChoiceTest {
    @Test
    public void releaseOffersOnlySystemAndEnglishAndDebugAddsPseudo() {
        LocaleChoice[] release = LocaleChoice.supported(false);
        assertEquals(2, release.length);
        assertEquals(LocaleChoice.SYSTEM, release[0].tag);
        assertEquals(LocaleChoice.ENGLISH, release[1].tag);
        LocaleChoice[] debug = LocaleChoice.supported(true);
        assertEquals(4, debug.length);
        assertEquals(LocaleChoice.PSEUDO, debug[2].tag);
        assertTrue(debug[2].isPseudo());
        assertEquals(LocaleChoice.RTL, debug[3].tag);
        assertTrue(debug[3].isRtlPseudo());
        assertFalse(debug[3].isPseudo());
        assertFalse(release[1].isPseudo());
    }

    @Test
    public void labelsAreResourcesAndMatchEnglish() {
        for (boolean debug : new boolean[] {false, true}) {
            for (LocaleChoice choice : LocaleChoice.supported(debug)) {
                assertTrue(choice.labelKey(), TestStrings.has(choice.labelKey()));
            }
        }
        assertEquals("System default", TestStrings.get(LocaleChoice.of("", false).labelKey()));
        assertEquals("English", TestStrings.get(LocaleChoice.of("en", false).labelKey()));
        assertEquals("Pseudo (test)", TestStrings.get(LocaleChoice.of("en-XA", true).labelKey()));
        assertEquals(
                "Pseudo RTL (test)", TestStrings.get(LocaleChoice.of("ar-XB", true).labelKey()));
    }

    @Test
    public void tagsNormalizeCaseWhitespaceAndUnknownOrDisabledFallBackToSystem() {
        assertEquals("", LocaleChoice.normalizeTag(null, false));
        assertEquals("", LocaleChoice.normalizeTag("", false));
        assertEquals("", LocaleChoice.normalizeTag("   ", false));
        assertEquals("en", LocaleChoice.normalizeTag("en", false));
        assertEquals("en", LocaleChoice.normalizeTag(" EN ", false));
        assertEquals("", LocaleChoice.normalizeTag("en-XA", false));
        assertEquals("en-XA", LocaleChoice.normalizeTag("en-xa", true));
        assertEquals("en-XA", LocaleChoice.normalizeTag(" en-XA ", true));
        assertEquals("ar-XB", LocaleChoice.normalizeTag("ar-xb", true));
        assertEquals("", LocaleChoice.normalizeTag("ar-XB", false));
        assertEquals("", LocaleChoice.normalizeTag("fr", true));
        assertEquals("", LocaleChoice.normalizeTag("xx-unknown", true));
    }

    @Test
    public void localeMappingMatchesTheChosenTag() {
        assertNull(LocaleChoice.of("", false).locale());
        assertNull(LocaleChoice.of("unknown", true).locale());
        assertEquals(Locale.forLanguageTag("en"), LocaleChoice.of("en", false).locale());
        assertEquals(Locale.forLanguageTag("en-XA"), LocaleChoice.of("en-XA", true).locale());
        // The pseudo tag is a real BCP 47 locale, so resources pick values-en-rXA.
        assertEquals("en", LocaleChoice.of("en-XA", true).locale().getLanguage());
        assertEquals("XA", LocaleChoice.of("en-XA", true).locale().getCountry());
        // The RTL check is a real RTL locale tag, so the platform flips the layout direction.
        assertEquals("ar", LocaleChoice.of("ar-XB", true).locale().getLanguage());
        assertEquals("XB", LocaleChoice.of("ar-XB", true).locale().getCountry());
    }

    @Test
    public void primaryLocaleUsesFirstConfigurationLocaleAndSafeFallback() {
        assertEquals(
                Locale.forLanguageTag("fr-FR"),
                LocaleChoice.primaryLocale(new Locale[] {Locale.forLanguageTag("fr-FR")}, Locale.ROOT));
        assertEquals(
                Locale.forLanguageTag("de"),
                LocaleChoice.primaryLocale(
                        new Locale[] {Locale.forLanguageTag("de"), Locale.forLanguageTag("en")},
                        Locale.ROOT));
        assertEquals(Locale.UK, LocaleChoice.primaryLocale(null, Locale.UK));
        assertEquals(Locale.UK, LocaleChoice.primaryLocale(new Locale[0], Locale.UK));
        assertEquals(Locale.ROOT, LocaleChoice.primaryLocale(null, null));
        assertEquals(Locale.UK, LocaleChoice.primaryLocale(new Locale[] {null}, Locale.UK));
    }

    @Test
    public void indexAndAtFollowTheSupportedOrder() {
        assertEquals(0, LocaleChoice.indexOf("", false));
        assertEquals(1, LocaleChoice.indexOf("en", false));
        assertEquals(0, LocaleChoice.indexOf("en-XA", false));
        assertEquals(2, LocaleChoice.indexOf("en-XA", true));
        assertEquals(3, LocaleChoice.indexOf("ar-XB", true));
        assertEquals(0, LocaleChoice.indexOf("bogus", true));
        assertEquals("", LocaleChoice.at(-3, false).tag);
        assertEquals("en", LocaleChoice.at(99, false).tag);
        assertEquals("ar-XB", LocaleChoice.at(99, true).tag);
        assertEquals("en", LocaleChoice.at(1, true).tag);
    }
}
