package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AppSearchTest {
    private static App app(String pkg, String label) {
        return new App(pkg, label, null);
    }

    private static List<String> pkgs(List<App> apps) {
        ArrayList<String> out = new ArrayList<>();
        for (App a : apps) out.add(a.pkg);
        return out;
    }

    @Test
    public void normalizeTrimsLowercasesFoldsDiacriticsAndCollapsesSpaces() {
        assertEquals("cafe tv", AppSearch.normalize("  Café   TV \t "));
        assertEquals("ecole", AppSearch.normalize("ÉCOLE"));
        assertEquals("naive", AppSearch.normalize("naïve"));
        assertEquals("a b", AppSearch.normalize("\u00A0a\u2003\u3000b\u00A0"));
        assertEquals("", AppSearch.normalize(null));
        assertEquals("", AppSearch.normalize("   "));
    }

    @Test
    public void scoreRanksStartsWordSubstringAndPackage() {
        assertEquals(0, AppSearch.score("", "anything", "anything"));
        assertEquals(0, AppSearch.score("   ", "anything", "anything"));
        assertEquals(4, AppSearch.score("you", "YouTube", "com.google.yt"));
        assertEquals(4, AppSearch.score("CAFÉ", "cafe", "x"));
        assertEquals(4, AppSearch.score("cafe", "Café TV", "x"));
        assertEquals(3, AppSearch.score("tv", "Apple TV", "x"));
        assertEquals(3, AppSearch.score("tv", "Apple-TV", "x"));
        assertEquals(4, AppSearch.score("apple tv", "Apple   TV", "x"));
        assertEquals(2, AppSearch.score("tube", "YouTube", "x"));
        assertEquals(2, AppSearch.score("ou", "YouTube", "x"));
        assertEquals(1, AppSearch.score("example", "Netflix", "com.example.tv"));
        assertEquals(1, AppSearch.score("tv", "No match", "com.tv.app"));
        assertEquals(-1, AppSearch.score("zzz", "YouTube", "com.google.android.youtube"));
        assertEquals(-1, AppSearch.score("zzz", null, null));
        // Punctuation is kept in the normalized query, so a bare word does not match a suffix.
        assertEquals(1, AppSearch.score("tv-", "TV", "com.tv-"));
        assertEquals(-1, AppSearch.score("tv!", "TV", "com.tv"));
    }

    @Test
    public void searchOrdersByScoreThenLabelThenPackage() {
        List<App> apps =
                Arrays.asList(
                        app("p.tv", "No match label"), // package substring, 1
                        app("z", "Apple TV"), // word start, 3
                        app("a", "TV Guide"), // starts-with, 24/7
                        app("b", "TV"), // starts-with
                        app("c", "tv app"), // starts-with
                        app("d", "YouTube")); // no match
        ArrayList<App> out = AppSearch.search(apps, "tv", a -> a.label);
        assertEquals(Arrays.asList("b", "c", "a", "z", "p.tv"), pkgs(out));
        // Inputs unchanged.
        assertEquals(6, apps.size());
        assertEquals("p.tv", apps.get(0).pkg);
    }

    @Test
    public void searchTieBreaksOnCaseInsensitiveLabelThenPackage() {
        List<App> apps =
                Arrays.asList(
                        app("z.pkg", "apple"),
                        app("b.pkg", "Apple"),
                        app("a.pkg", "Apple"),
                        app("m.pkg", "Banana"));
        ArrayList<App> out = AppSearch.search(apps, "app", a -> a.label);
        assertEquals(Arrays.asList("a.pkg", "b.pkg", "z.pkg"), pkgs(out));
    }

    @Test
    public void emptyOrNullQueryReturnsEverythingSortedByLabel() {
        List<App> apps =
                Arrays.asList(
                        app("b", "banana"),
                        app("a2", "Apple"),
                        app("a1", "apple"),
                        app("c", "Café"));
        List<String> expected = Arrays.asList("a1", "a2", "b", "c");
        assertEquals(expected, pkgs(AppSearch.search(apps, "", a -> a.label)));
        assertEquals(expected, pkgs(AppSearch.search(apps, "   ", a -> a.label)));
        assertEquals(expected, pkgs(AppSearch.search(apps, null, a -> a.label)));
        assertTrue(AppSearch.search(null, "x", a -> a.label).isEmpty());
        assertTrue(AppSearch.search(apps, "zzz", a -> a.label).isEmpty());
    }

    @Test
    public void searchMatchesDiacriticsPackageAndCustomLabels() {
        List<App> apps =
                Arrays.asList(
                        app("com.tv.eclair", "Éclair"),
                        app("com.example.other", "Other"),
                        app("com.example.pkg", "Example"));
        assertEquals(
                Arrays.asList("com.tv.eclair"),
                pkgs(AppSearch.search(apps, "eclair", a -> a.label)));
        assertEquals(
                Arrays.asList("com.tv.eclair"),
                pkgs(AppSearch.search(apps, "ECLAIR", a -> a.label)));
        assertEquals(
                Arrays.asList("com.example.pkg", "com.example.other"),
                pkgs(AppSearch.search(apps, "example", a -> a.label)));

        // Custom labels are what search matches; package still matches too.
        Map<String, String> custom = new HashMap<>();
        custom.put("com.example.other", "Renamed Café");
        ArrayList<App> out =
                AppSearch.search(apps, "cafe", a -> custom.getOrDefault(a.pkg, a.label));
        assertEquals(Arrays.asList("com.example.other"), pkgs(out));
        // Null label from a custom function is treated as empty, not a crash.
        ArrayList<App> noLabel =
                AppSearch.search(
                        Arrays.asList(app("com.findme", null), app("x", "Hit")), "find", a -> null);
        assertEquals(Arrays.asList("com.findme"), pkgs(noLabel));
    }

    @Test
    public void searchNormalizedMatchesSearchAndCallsLabelOncePerApp() {
        List<App> apps =
                Arrays.asList(
                        app("com.tv.eclair", "Éclair"),
                        app("com.example.other", "Other"),
                        app("com.example.pkg", "Example"));
        int[] calls = {0};
        List<App> regular =
                AppSearch.search(
                        apps,
                        "  ÉCLAIR ",
                        a -> {
                            calls[0]++;
                            return a.pkg.equals("com.example.other") ? "Renamed Café" : a.label;
                        });
        assertEquals(apps.size(), calls[0]);
        calls[0] = 0;
        List<App> normalized =
                AppSearch.searchNormalized(
                        apps,
                        AppSearch.normalize("  ÉCLAIR "),
                        a -> {
                            calls[0]++;
                            return a.pkg.equals("com.example.other") ? "Renamed Café" : a.label;
                        });
        assertEquals(apps.size(), calls[0]);
        assertEquals(pkgs(regular), pkgs(normalized));
        assertEquals(Arrays.asList("com.tv.eclair"), pkgs(normalized));
        // A pre-normalized query behaves as its raw form, including whitespace and accents.
        assertEquals(
                pkgs(AppSearch.search(apps, " café ", a -> a.label)),
                pkgs(
                        AppSearch.searchNormalized(
                                apps, AppSearch.normalize(" café "), a -> a.label)));
        assertEquals(
                pkgs(AppSearch.search(apps, "", a -> a.label)),
                pkgs(AppSearch.searchNormalized(apps, AppSearch.normalize(""), a -> a.label)));
    }

    @Test
    public void searchDoesNotTruncateResults() {
        ArrayList<App> apps = new ArrayList<>();
        for (int i = 0; i < 60; i++) apps.add(app("p" + i, "Search " + i));
        assertEquals(60, AppSearch.search(apps, "search", a -> a.label).size());
        assertEquals(60, AppSearch.search(apps, "", a -> a.label).size());
    }
}
