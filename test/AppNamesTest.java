package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

public class AppNamesTest {
    @Test
    public void roundTripsUnicodeSpacesAndEscapedPunctuation() {
        String saved = "";
        saved = AppNames.set(saved, "com.a", "  Café  TV  ");
        saved = AppNames.set(saved, "com.b", "100% | a,b");
        saved = AppNames.set(saved, "com.c", "line1\nline2");
        assertEquals("Café  TV", AppNames.label(saved, "com.a", "Fallback"));
        assertEquals("100% | a,b", AppNames.label(saved, "com.b", "Fallback"));
        assertEquals("line1\nline2", AppNames.label(saved, "com.c", "Fallback"));
        assertEquals("Fallback", AppNames.label(saved, "com.missing", "Fallback"));
        assertEquals(saved, AppNames.set(saved, "com.a", "Café  TV"));
        assertTrue(saved.contains("%7C"));
        assertTrue(saved.contains("%2C"));
        assertTrue(saved.contains("%25"));
        assertTrue(saved.contains("%0A"));
    }

    @Test
    public void setTrimsClearsAndRejectsNamesOverFortyCharacters() {
        String saved = AppNames.set("", "com.a", "  Old  ");
        assertEquals("Old", AppNames.label(saved, "com.a", "x"));

        // Empty or null clears.
        assertEquals("", AppNames.set(saved, "com.a", "   "));
        assertEquals("", AppNames.set(saved, "com.a", null));
        assertEquals("x", AppNames.label(AppNames.set(saved, "com.a", "  "), "com.a", "x"));

        // 40 code points accepted; 41 rejected and the previous name kept.
        String forty = "é".repeat(40);
        String atLimit = AppNames.set(saved, "com.b", forty);
        assertEquals(forty, AppNames.label(atLimit, "com.b", "x"));
        String fortyOne = "x".repeat(41);
        String rejected = AppNames.set(atLimit, "com.b", fortyOne);
        assertEquals(forty, AppNames.label(rejected, "com.b", "x"));
        assertEquals(atLimit, rejected);

        StringBuilder emoji = new StringBuilder();
        for (int i = 0; i < 40; i++) emoji.append("\uD83D\uDE00");
        assertEquals(
                emoji.toString(),
                AppNames.label(AppNames.set("", "com.e", emoji.toString()), "com.e", "x"));
        assertEquals(
                "Old", AppNames.label(AppNames.set(saved, "com.a", "x".repeat(41)), "com.a", "x"));
    }

    @Test
    public void clearAndInvalidPackagesAreSafe() {
        String saved = AppNames.set("", "com.a", "A");
        assertEquals("", AppNames.clear(saved, "com.a"));
        assertEquals(saved, AppNames.clear(saved, "com.other"));
        assertEquals(saved, AppNames.set(saved, "  ", "Bad"));
        assertEquals(saved, AppNames.set(saved, "bad\npkg", "Bad"));
        assertEquals(saved, AppNames.clear(saved, null));
        assertEquals("fallback", AppNames.label(saved, "  ", "fallback"));
        assertEquals("fallback", AppNames.label(null, "com.a", "fallback"));
    }

    @Test
    public void malformedRecordsAndBadEscapesAreIgnoredAndFirstValidWins() {
        String saved =
                String.join(
                        "\n",
                        "com.a|First",
                        "com.a|Second",
                        "bad%ZZ|Bad",
                        "noseparator",
                        "com.b|x|y",
                        "com.c|" + "z".repeat(41),
                        "com.d|Good",
                        "com.e|Bad%",
                        "com.f|",
                        "%20|Blank");
        LinkedHashMap<String, String> parsed = AppNames.parse(saved);
        assertEquals(2, parsed.size());
        assertEquals("First", parsed.get("com.a"));
        assertEquals("Good", parsed.get("com.d"));
        assertNull(parsed.get("com.e"));
        assertNull(parsed.get("com.f"));
        assertEquals("fallback", AppNames.label(saved, "com.e", "fallback"));

        // A bad record does not affect others when setting a new one.
        String after = AppNames.set(saved, "com.z", "Zed");
        assertEquals("First", AppNames.label(after, "com.a", ""));
        assertEquals("Zed", AppNames.label(after, "com.z", ""));
        assertEquals("", AppNames.serialize(null));
        assertEquals("", AppNames.serialize(new LinkedHashMap<>()));
        assertTrue(AppNames.parse(null).isEmpty());
    }

    @Test
    public void serializeDropsInvalidAndDuplicateMapEntries() {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("bad\npkg", "Nope");
        names.put("com.a", "  A  ");
        names.put("com.b", "x".repeat(41));
        String saved = AppNames.serialize(names);
        LinkedHashMap<String, String> parsed = AppNames.parse(saved);
        assertEquals(1, parsed.size());
        assertEquals("A", parsed.get("com.a"));
    }
}
