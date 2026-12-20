package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

public class HomeRowsTest {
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
}
