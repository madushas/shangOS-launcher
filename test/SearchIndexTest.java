package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SearchIndexTest {
    private static App app(String pkg, String label) {
        return new App(pkg, label, null);
    }

    private static SearchIndex.Programme programme(
            String id, String pkg, String appLabel, String title, String episode, String intent) {
        return new SearchIndex.Programme(id, pkg, appLabel, title, episode, intent);
    }

    private static SearchIndex.Setting setting(String rowId, String title, String section) {
        return new SearchIndex.Setting(rowId, title, section);
    }

    private static SearchIndex.Action action(String id, String title, String detail) {
        return new SearchIndex.Action(id, title, detail);
    }

    private static SearchIndex.Group group(List<SearchIndex.Group> groups, String id) {
        for (SearchIndex.Group g : groups) if (g.id.equals(id)) return g;
        return null;
    }

    private static List<String> keys(SearchIndex.Group group) {
        ArrayList<String> out = new ArrayList<>();
        if (group != null) for (SearchIndex.Hit hit : group.hits) out.add(hit.key);
        return out;
    }

    @Test
    public void queryFoldsWhitespaceAccentsAndIsBounded() {
        assertEquals("cafe tv", SearchIndex.query("  Café   TV \t "));
        assertEquals("ecole", SearchIndex.query("ÉCOLE"));
        assertEquals("", SearchIndex.query(null));
        assertEquals("", SearchIndex.query("   "));
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 300; i++) longText.append('a');
        assertEquals(SearchIndex.MAX_QUERY, SearchIndex.query(longText.toString()).length());
        // Leading whitespace or combining marks are folded away before the budget is applied.
        StringBuilder pad = new StringBuilder();
        for (int i = 0; i < SearchIndex.MAX_QUERY; i++) pad.append(' ');
        assertEquals("tv", SearchIndex.query(pad + "TV"));
        StringBuilder marks = new StringBuilder();
        for (int i = 0; i < SearchIndex.MAX_QUERY; i++) marks.append("\u0301");
        assertEquals("tv", SearchIndex.query(marks + "tv"));
        StringBuilder emoji = new StringBuilder();
        for (int i = 0; i < 300; i++) emoji.append("\uD83D\uDE00");
        String bounded = SearchIndex.query(emoji.toString());
        assertEquals(SearchIndex.MAX_QUERY, bounded.codePointCount(0, bounded.length()));
        for (int i = 0; i < bounded.length(); i++) {
            char c = bounded.charAt(i);
            if (Character.isHighSurrogate(c)) {
                assertTrue(i + 1 < bounded.length());
                assertTrue(Character.isLowSurrogate(bounded.charAt(i + 1)));
                i++;
            } else assertTrue(!Character.isLowSurrogate(c));
        }
    }

    @Test
    public void groupsKeepTheirOrderAndEmptyOnesAreOmitted() {
        ArrayList<SearchIndex.Group> none = SearchIndex.search(null, null, null, null, null, "x");
        assertTrue(none.isEmpty());

        ArrayList<SearchIndex.Group> onlySettings =
                SearchIndex.search(
                        null,
                        null,
                        null,
                        Arrays.asList(setting("size", "Size", "Appearance")),
                        null,
                        "size");
        assertEquals(1, onlySettings.size());
        assertEquals(SearchIndex.GROUP_SETTINGS, onlySettings.get(0).id);

        ArrayList<SearchIndex.Group> all =
                SearchIndex.search(
                        Arrays.asList(app("com.tv", "TV")),
                        a -> a.label,
                        Arrays.asList(
                                programme(
                                        "1", "com.tv", "TV", "TV Show", "", "intent:#Intent;end")),
                        Arrays.asList(setting("size", "TV size", "Appearance")),
                        Arrays.asList(action("quick_panel", "TV quick panel", "")),
                        "tv");
        assertEquals(3, all.size());
        assertEquals(SearchIndex.GROUP_APPS, all.get(0).id);
        assertEquals(SearchIndex.GROUP_PROGRAMMES, all.get(1).id);
        assertEquals(SearchIndex.GROUP_SETTINGS, all.get(2).id);
    }

    @Test
    public void appHitsKeepAppSearchOrdering() {
        List<App> apps =
                Arrays.asList(
                        app("p.tv", "No match label"),
                        app("z", "Apple TV"),
                        app("a", "TV Guide"),
                        app("b", "TV"),
                        app("c", "tv app"),
                        app("d", "YouTube"));
        List<App> expected = AppSearch.search(apps, "tv", a -> a.label);
        SearchIndex.Group group =
                group(
                        SearchIndex.search(apps, a -> a.label, null, null, null, "tv"),
                        SearchIndex.GROUP_APPS);
        ArrayList<String> want = new ArrayList<>();
        for (App a : expected) want.add("app:" + a.pkg);
        assertEquals(want, keys(group));
    }

    @Test
    public void customLabelsAreMatchedAndShown() {
        List<App> apps =
                Arrays.asList(app("com.example.other", "Other"), app("com.example.pkg", "Example"));
        Map<String, String> custom = new HashMap<>();
        custom.put("com.example.other", "Renamed Café");
        SearchIndex.Group group =
                group(
                        SearchIndex.search(
                                apps,
                                a -> custom.getOrDefault(a.pkg, a.label),
                                null,
                                null,
                                null,
                                "cafe"),
                        SearchIndex.GROUP_APPS);
        assertEquals(Arrays.asList("app:com.example.other"), keys(group));
        assertEquals("Renamed Café", group.hits.get(0).label);
    }

    @Test
    public void programmesMatchTitleEpisodeAndAppLabel() {
        List<SearchIndex.Programme> programmes =
                Arrays.asList(
                        programme(
                                "1",
                                "com.netflix",
                                "Netflix",
                                "Stranger Things",
                                "The Vanishing",
                                "intent:#Intent;end"),
                        programme(
                                "2",
                                "com.yt",
                                "YouTube",
                                "Woodwork",
                                "Building a table",
                                "intent:#Intent;end"));
        assertEquals(
                Arrays.asList("tv:com.netflix:1"),
                keys(
                        group(
                                SearchIndex.search(null, null, programmes, null, null, "stranger"),
                                SearchIndex.GROUP_PROGRAMMES)));
        assertEquals(
                Arrays.asList("tv:com.netflix:1"),
                keys(
                        group(
                                SearchIndex.search(null, null, programmes, null, null, "vanishing"),
                                SearchIndex.GROUP_PROGRAMMES)));
        assertEquals(
                Arrays.asList("tv:com.yt:2"),
                keys(
                        group(
                                SearchIndex.search(null, null, programmes, null, null, "youtube"),
                                SearchIndex.GROUP_PROGRAMMES)));
        SearchIndex.Hit hit =
                group(
                                SearchIndex.search(null, null, programmes, null, null, "woodwork"),
                                SearchIndex.GROUP_PROGRAMMES)
                        .hits
                        .get(0);
        assertEquals("com.yt", hit.pkg);
        assertEquals("intent:#Intent;end", hit.intentUri);
        assertEquals("YouTube Building a table", hit.detail);
    }

    @Test
    public void programmesRankStartsBeforeWordAndSubstring() {
        List<SearchIndex.Programme> programmes =
                Arrays.asList(
                        programme("1", "com.a", "App", "Alpha Show", "", "intent:#Intent;end"),
                        programme("2", "com.b", "App", "Show Beta", "", "intent:#Intent;end"),
                        programme("3", "com.c", "App", "ReShow", "", "intent:#Intent;end"));
        assertEquals(
                Arrays.asList("tv:com.b:2", "tv:com.a:1", "tv:com.c:3"),
                keys(group(SearchIndex.search(null, null, programmes, null, null, "show"), SearchIndex.GROUP_PROGRAMMES)));
    }

    @Test
    public void programmeWithoutPackageIntentOrTitleIsSkipped() {
        List<SearchIndex.Programme> programmes =
                Arrays.asList(
                        null,
                        programme("1", null, "App", "Title", "", "intent:#Intent;end"),
                        programme("2", "com.tv", "App", "Title", "", null),
                        programme("3", "com.tv", "", "", "", "intent:#Intent;end"),
                        programme("4", "com.tv", "App", "Good", "", "intent:#Intent;end"));
        assertEquals(
                Arrays.asList("tv:com.tv:4"),
                keys(
                        group(
                                SearchIndex.search(null, null, programmes, null, null, ""),
                                SearchIndex.GROUP_PROGRAMMES)));
    }

    @Test
    public void settingsAndActionsCarryTheIdsToActOn() {
        List<SearchIndex.Setting> settings =
                Arrays.asList(
                        setting("size", "Tile size", "Appearance"),
                        setting("city", "City", "Home"));
        List<SearchIndex.Action> actions =
                Arrays.asList(
                        action("quick_panel", "Quick panel", "Inputs, screen saver, movie night"));
        List<SearchIndex.Group> groups =
                SearchIndex.search(null, null, null, settings, actions, "quick");
        assertEquals(
                Arrays.asList("act:quick_panel"), keys(group(groups, SearchIndex.GROUP_SETTINGS)));
        assertEquals("quick_panel", group(groups, SearchIndex.GROUP_SETTINGS).hits.get(0).actionId);

        groups = SearchIndex.search(null, null, null, settings, actions, "tile");
        SearchIndex.Hit hit = group(groups, SearchIndex.GROUP_SETTINGS).hits.get(0);
        assertEquals("size", hit.rowId);
        assertEquals("Appearance", hit.detail);
        assertNull(hit.actionId);
    }

    @Test
    public void duplicatesAreShownOnceWithinTheirGroup() {
        List<App> apps = Arrays.asList(app("com.tv", "TV"), app("com.tv", "TV again"));
        List<SearchIndex.Programme> programmes =
                Arrays.asList(
                        programme("1", "com.tv", "TV", "Show", "", "intent:#Intent;end"),
                        programme("1", "com.tv", "TV", "Show", "", "intent:#Intent;end"));
        List<SearchIndex.Setting> settings =
                Arrays.asList(setting("size", "Size", ""), setting("size", "Size again", ""));
        List<SearchIndex.Action> actions =
                Arrays.asList(
                        action("quick_panel", "Quick", ""),
                        action("quick_panel", "Quick again", ""));
        ArrayList<SearchIndex.Group> groups =
                SearchIndex.search(apps, a -> a.label, programmes, settings, actions, "");
        assertEquals(1, group(groups, SearchIndex.GROUP_APPS).hits.size());
        assertEquals(1, group(groups, SearchIndex.GROUP_PROGRAMMES).hits.size());
        assertEquals(2, group(groups, SearchIndex.GROUP_SETTINGS).hits.size());
        assertEquals("act:quick_panel", group(groups, SearchIndex.GROUP_SETTINGS).hits.get(0).key);
        assertEquals("set:size", group(groups, SearchIndex.GROUP_SETTINGS).hits.get(1).key);
    }

    @Test
    public void tiesSortByLabelThenKey() {
        List<SearchIndex.Setting> settings =
                Arrays.asList(
                        setting("b", "Same", ""),
                        setting("a", "Same", ""),
                        setting("c", "Same", ""));
        assertEquals(
                Arrays.asList("set:a", "set:b", "set:c"),
                keys(
                        group(
                                SearchIndex.search(null, null, null, settings, null, "same"),
                                SearchIndex.GROUP_SETTINGS)));
    }

    @Test
    public void noResultCap() {
        ArrayList<App> apps = new ArrayList<>();
        for (int i = 0; i < 200; i++) apps.add(app("p" + i, "Search " + i));
        assertEquals(
                200,
                group(
                                SearchIndex.search(apps, a -> a.label, null, null, null, "search"),
                                SearchIndex.GROUP_APPS)
                        .hits
                        .size());
        assertEquals(
                200,
                group(
                                SearchIndex.search(apps, a -> a.label, null, null, null, ""),
                                SearchIndex.GROUP_APPS)
                        .hits
                        .size());
    }

    @Test
    public void filteredInputsCannotComeBack() {
        // The caller (SearchPanel) removes hidden apps for kids and allowlist misses before
        // searching.
        List<App> allowed = Arrays.asList(app("com.allowed", "Allowed"));
        ArrayList<SearchIndex.Group> groups =
                SearchIndex.search(allowed, a -> a.label, null, null, null, "");
        assertEquals(Arrays.asList("app:com.allowed"), keys(group(groups, SearchIndex.GROUP_APPS)));

        ArrayList<SearchIndex.Group> empty =
                SearchIndex.search(new ArrayList<>(), a -> a.label, null, null, null, "allowed");
        assertNull(group(empty, SearchIndex.GROUP_APPS));
    }

    @Test
    public void malformedEntriesAreSkipped() {
        List<App> apps =
                Arrays.asList(null, app(null, "No package"), app("", "Empty"), app("com.tv", null));
        SearchIndex.Group group =
                group(
                        SearchIndex.search(apps, a -> a.label, null, null, null, ""),
                        SearchIndex.GROUP_APPS);
        assertEquals(Arrays.asList("app:com.tv"), keys(group));
        assertEquals("", group.hits.get(0).label);

        List<SearchIndex.Setting> settings =
                Arrays.asList(
                        null,
                        setting(null, "No id", ""),
                        setting("", "Empty id", ""),
                        setting("ok", null, ""));
        assertEquals(
                Collections.emptyList(),
                keys(
                        group(
                                SearchIndex.search(null, null, null, settings, null, ""),
                                SearchIndex.GROUP_SETTINGS)));
    }

    @Test
    public void nullLabelLookupFallsBackToTheAppLabel() {
        SearchIndex.Group group =
                group(
                        SearchIndex.search(
                                Arrays.asList(app("com.a", "Apple"), app("com.b", null)),
                                null,
                                null,
                                null,
                                null,
                                ""),
                        SearchIndex.GROUP_APPS);
        // A null label sorts first like AppSearch treats it (as ""), then the real label.
        assertEquals(Arrays.asList("app:com.b", "app:com.a"), keys(group));
        assertEquals("", group.hits.get(0).label);
        assertEquals("Apple", group.hits.get(1).label);
    }

    @Test
    public void validSettingsAndActionsSurviveMalformedNeighbours() {
        List<SearchIndex.Setting> settings =
                Arrays.asList(
                        null,
                        setting(null, "No id", ""),
                        setting("ok", "Good row", "Home"),
                        setting("blank", "   ", ""));
        assertEquals(
                Arrays.asList("set:ok"),
                keys(group(SearchIndex.search(null, null, null, settings, null, ""), SearchIndex.GROUP_SETTINGS)));
        List<SearchIndex.Action> actions =
                Arrays.asList(
                        null,
                        action(null, "No id", ""),
                        action("", "Empty id", ""),
                        action("ok", "Good action", ""));
        assertEquals(
                Arrays.asList("act:ok"),
                keys(group(SearchIndex.search(null, null, null, null, actions, ""), SearchIndex.GROUP_SETTINGS)));
    }

    @Test
    public void countAndFirstFollowTheGroupOrder() {
        ArrayList<SearchIndex.Group> groups =
                SearchIndex.search(
                        Arrays.asList(app("com.b", "Banana"), app("com.a", "Apple")),
                        a -> a.label,
                        Arrays.asList(
                                programme(
                                        "1",
                                        "com.tv",
                                        "TV",
                                        "Programme",
                                        "",
                                        "intent:#Intent;end")),
                        Arrays.asList(setting("size", "Size", "")),
                        null,
                        "");
        assertEquals(4, SearchIndex.count(groups));
        assertEquals("app:com.a", SearchIndex.first(groups).key);
        assertEquals(0, SearchIndex.count(null));
        assertNull(SearchIndex.first(Collections.emptyList()));
    }
}
