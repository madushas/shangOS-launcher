package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

public class HomeRowsTest {
    private static final Words W = TestStrings.words();
    @Test
    public void defaultsPreserveThe084Look() {
        assertEquals(Arrays.asList(HomeRows.CONTINUE, HomeRows.APPS), HomeRows.defaultRows());
        assertEquals("continue,apps", HomeRows.normalize(null));
        assertEquals("continue,apps", HomeRows.normalize(""));
        assertEquals("continue,apps", HomeRows.normalize("   "));
        assertEquals("continue,apps", HomeRows.serialize(HomeRows.defaultRows()));
        assertFalse(HomeRows.hasRecent(null));
    }

    @Test
    public void parseTrimsLowercasesDropsUnknownAndDuplicatesAndKeepsOrder() {
        assertEquals(
                Arrays.asList("recent", "continue", "apps"),
                HomeRows.parse(" RECENT , Continue , recent, bogus, apps "));
        assertEquals(Arrays.asList("apps", "continue"), HomeRows.parse("apps,continue,apps"));
        assertEquals(Arrays.asList("continue", "apps"), HomeRows.rows("continue\ncontinue"));
    }

    @Test
    public void appsIsAlwaysRequiredAndNullEmptyUseTheDefault() {
        assertEquals(Collections.singletonList("apps"), HomeRows.parse("bogus"));
        assertEquals(Collections.singletonList("apps"), HomeRows.parse(" , "));
        assertEquals(Arrays.asList("recent", "apps"), HomeRows.parse("recent"));
        assertEquals(Arrays.asList("recent", "apps"), HomeRows.rows("recent"));
        assertEquals("recent,apps", HomeRows.normalize("recent"));
        assertEquals("apps", HomeRows.normalize("nothing"));
        assertEquals(HomeRows.defaultRows(), HomeRows.parse(null));
        assertEquals(HomeRows.defaultRows(), HomeRows.parse(""));
    }

    @Test
    public void recentToggleAndSerialization() {
        assertTrue(HomeRows.hasRecent("recent,apps"));
        assertTrue(HomeRows.hasRecent("continue,recent,apps"));
        assertFalse(HomeRows.hasRecent("continue,apps"));
        assertEquals(
                "continue,recent,apps", HomeRows.serialize(Arrays.asList("continue", "recent")));
        assertEquals("apps,continue", HomeRows.serialize(Arrays.asList("apps", "continue")));
        assertEquals("continue,apps", HomeRows.serialize(null));
        assertEquals("continue,apps", HomeRows.serialize(Collections.emptyList()));
        assertEquals("recent,apps", HomeRows.serialize(Arrays.asList("recent", "bogus", "RECENT")));
        assertEquals("apps", HomeRows.serialize(Arrays.asList("bogus")));
    }

    @Test
    public void returnedListsAreFreshCopies() {
        ArrayList<String> d = HomeRows.defaultRows();
        d.add("recent");
        assertEquals(2, HomeRows.defaultRows().size());
        ArrayList<String> rows = HomeRows.parse("recent,apps");
        rows.clear();
        assertEquals(2, HomeRows.parse("recent,apps").size());
    }

    @Test
    public void railRowsKeepOnlyCardRowsInSavedOrder() {
        assertEquals(Collections.singletonList("continue"), HomeRows.railRows("continue,apps"));
        assertEquals(Collections.singletonList("recent"), HomeRows.railRows("recent,apps"));
        assertEquals(
                Arrays.asList("recent", "continue"), HomeRows.railRows("apps,recent,continue"));
        assertEquals(
                Arrays.asList("continue", "recent"), HomeRows.railRows("continue,apps,recent"));
        assertEquals(Collections.emptyList(), HomeRows.railRows("apps"));
        assertTrue(HomeRows.hasContinue("continue,apps"));
        assertTrue(HomeRows.hasContinue("recent,continue,apps"));
        assertFalse(HomeRows.hasContinue("recent,apps"));
    }

    @Test
    public void enablingInsertsBeforeAppsAndDisablingRemovesOnlyThatRail() {
        assertEquals("continue,recent,apps", HomeRows.enabled("continue,apps", "recent", true));
        assertEquals("recent,apps", HomeRows.enabled("apps", "recent", true));
        assertEquals("recent,continue,apps", HomeRows.enabled("recent,apps", "continue", true));
        // Already enabled keeps its place.
        assertEquals(
                "recent,continue,apps", HomeRows.enabled("recent,continue,apps", "recent", true));
        // Disabling removes the token; apps stays required and can never be removed.
        assertEquals("continue,apps", HomeRows.enabled("continue,recent,apps", "recent", false));
        assertEquals("recent,apps", HomeRows.enabled("continue,recent,apps", "continue", false));
        assertEquals("apps", HomeRows.enabled("continue,apps", "continue", false));
        assertEquals("continue,apps", HomeRows.enabled("continue,apps", "apps", false));
        assertEquals("continue,apps", HomeRows.enabled("continue,apps", "bogus", true));
    }

    @Test
    public void railsSwapOnlyWhenBothAreEnabledAndResetReturnsTheDefault() {
        assertTrue(HomeRows.canSwap("continue,recent,apps"));
        assertTrue(HomeRows.canSwap("recent,apps,continue"));
        assertFalse(HomeRows.canSwap("continue,apps"));
        assertFalse(HomeRows.canSwap("recent,apps"));
        assertEquals("recent,continue,apps", HomeRows.swapRails("continue,recent,apps"));
        assertEquals("continue,recent,apps", HomeRows.swapRails("recent,continue,apps"));
        assertEquals("recent,apps,continue", HomeRows.swapRails("continue,apps,recent"));
        assertEquals("continue,apps", HomeRows.swapRails("continue,apps"));
        assertEquals("recent,apps", HomeRows.swapRails("recent,apps"));
        assertEquals("continue,apps", HomeRows.reset());
    }

    @Test
    public void summaryListsEnabledRowsInOrder() {
        assertEquals("Continue + Apps", HomeRows.summary(W, "continue,apps"));
        assertEquals("Continue + Recently + Apps", HomeRows.summary(W, "continue,recent,apps"));
        assertEquals("Recently + Apps", HomeRows.summary(W, "recent,apps"));
        assertEquals("Recently + Continue + Apps", HomeRows.summary(W, "recent,continue,apps"));
        assertEquals("Apps", HomeRows.summary(W, "apps"));
        assertEquals("Continue + Apps", HomeRows.summary(W, null));
        assertEquals("Continue + Apps", HomeRows.summary(W, ""));
        assertEquals("Continue + Apps", HomeRows.summary(W, "   "));
        assertEquals("Apps + Continue + Recently", HomeRows.summary(W, "apps,continue,recent,apps"));
    }
}
