package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.util.Locale;

public class LocaleChoiceTest {
    @Test
    public void releaseOffersTheShippedLanguagesAndDebugAddsPseudo() {
        LocaleChoice[] release = LocaleChoice.supported(false);
        assertEquals(10, release.length);
        String[] tags = {"", "en", "si", "ta", "es", "de", "fr", "pt-BR", "id", "it"};
        for (int i = 0; i < tags.length; i++) assertEquals(tags[i], release[i].tag);
        LocaleChoice[] debug = LocaleChoice.supported(true);
        assertEquals(12, debug.length);
        assertEquals(LocaleChoice.PSEUDO, debug[10].tag);
        assertTrue(debug[10].isPseudo());
        assertEquals(LocaleChoice.RTL, debug[11].tag);
        assertTrue(debug[11].isRtlPseudo());
        assertFalse(debug[11].isPseudo());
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
        assertEquals("Sinhala", TestStrings.get(LocaleChoice.of("si", false).labelKey()));
        assertEquals("Tamil", TestStrings.get(LocaleChoice.of("ta", false).labelKey()));
        assertEquals("Spanish", TestStrings.get(LocaleChoice.of("es", false).labelKey()));
        assertEquals("German", TestStrings.get(LocaleChoice.of("de", false).labelKey()));
        assertEquals("French", TestStrings.get(LocaleChoice.of("fr", false).labelKey()));
        assertEquals(
                "Portuguese (Brazil)", TestStrings.get(LocaleChoice.of("pt-BR", false).labelKey()));
        assertEquals("Indonesian", TestStrings.get(LocaleChoice.of("id", false).labelKey()));
        assertEquals("Italian", TestStrings.get(LocaleChoice.of("it", false).labelKey()));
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
        assertEquals("si", LocaleChoice.normalizeTag("SI", false));
        assertEquals("ta", LocaleChoice.normalizeTag("ta", false));
        assertEquals("es", LocaleChoice.normalizeTag("ES", false));
        assertEquals("de", LocaleChoice.normalizeTag("de", false));
        assertEquals("fr", LocaleChoice.normalizeTag("fr", false));
        assertEquals("pt-BR", LocaleChoice.normalizeTag("pt-br", false));
        assertEquals("pt-BR", LocaleChoice.normalizeTag("PT_br", false));
        assertEquals("id", LocaleChoice.normalizeTag("ID", false));
        assertEquals("it", LocaleChoice.normalizeTag(" IT ", false));
        assertEquals("", LocaleChoice.normalizeTag("en-XA", false));
        assertEquals("en-XA", LocaleChoice.normalizeTag("en-xa", true));
        assertEquals("en-XA", LocaleChoice.normalizeTag(" en-XA ", true));
        assertEquals("ar-XB", LocaleChoice.normalizeTag("ar-xb", true));
        assertEquals("", LocaleChoice.normalizeTag("ar-XB", false));
        assertEquals("", LocaleChoice.normalizeTag("xx-unknown", true));
    }

    @Test
    public void localeMappingMatchesTheChosenTag() {
        assertNull(LocaleChoice.of("", false).locale());
        assertNull(LocaleChoice.of("unknown", true).locale());
        assertEquals(Locale.forLanguageTag("en"), LocaleChoice.of("en", false).locale());
        assertEquals(Locale.forLanguageTag("si"), LocaleChoice.of("si", false).locale());
        assertEquals(Locale.forLanguageTag("ta"), LocaleChoice.of("ta", false).locale());
        assertEquals(Locale.forLanguageTag("pt-BR"), LocaleChoice.of("pt-br", false).locale());
        assertEquals("BR", LocaleChoice.of("pt-BR", false).locale().getCountry());
        assertEquals(Locale.forLanguageTag("id"), LocaleChoice.of("id", false).locale());
        assertEquals(Locale.forLanguageTag("en-XA"), LocaleChoice.of("en-XA", true).locale());
        // The pseudo tag is a real BCP 47 locale, so resources pick values-en-rXA.
        assertEquals("en", LocaleChoice.of("en-XA", true).locale().getLanguage());
        assertEquals("XA", LocaleChoice.of("en-XA", true).locale().getCountry());
        // The RTL check is a real RTL locale tag, so the platform flips the layout direction.
        assertEquals("ar", LocaleChoice.of("ar-XB", true).locale().getLanguage());
        assertEquals("XB", LocaleChoice.of("ar-XB", true).locale().getCountry());
    }

    @Test
    public void everyShippedLanguageHasItsCatalogAndNoWrongIndonesianFolder() {
        String[][] catalogs = {
            {LocaleChoice.ENGLISH, "values"},
            {LocaleChoice.SINHALA, "values-si"},
            {LocaleChoice.TAMIL, "values-ta"},
            {LocaleChoice.SPANISH, "values-es"},
            {LocaleChoice.GERMAN, "values-de"},
            {LocaleChoice.FRENCH, "values-fr"},
            {LocaleChoice.PORTUGUESE_BR, "values-pt-rBR"},
            {LocaleChoice.INDONESIAN, "values-in"},
            {LocaleChoice.ITALIAN, "values-it"},
        };
        for (String[] catalog : catalogs) {
            assertTrue(catalog[0], new File("res/" + catalog[1] + "/strings.xml").isFile());
        }
        // Android canonicalizes Indonesian to "in"; values-id and values-b+id never resolve.
        assertFalse(new File("res/values-id").exists());
        assertFalse(new File("res/values-b+id").exists());
    }

    @Test
    public void onlySinhalaAndTamilUseTheirOwnFont() {
        assertEquals("si", LocaleChoice.script("si"));
        assertEquals("ta", LocaleChoice.script("ta"));
        assertEquals("", LocaleChoice.script("en"));
        assertEquals("", LocaleChoice.script("pt"));
        assertEquals("", LocaleChoice.script("ar"));
        assertEquals("", LocaleChoice.script(""));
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
        assertEquals(2, LocaleChoice.indexOf("si", false));
        assertEquals(7, LocaleChoice.indexOf("pt-br", false));
        assertEquals(0, LocaleChoice.indexOf("en-XA", false));
        assertEquals(10, LocaleChoice.indexOf("en-XA", true));
        assertEquals(11, LocaleChoice.indexOf("ar-XB", true));
        assertEquals(0, LocaleChoice.indexOf("bogus", true));
        assertEquals("", LocaleChoice.at(-3, false).tag);
        assertEquals("it", LocaleChoice.at(99, false).tag);
        assertEquals("ar-XB", LocaleChoice.at(99, true).tag);
        assertEquals("en", LocaleChoice.at(1, true).tag);
    }
}
