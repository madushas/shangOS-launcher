package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SearchStateTest {
    @Test
    public void countLabelMatchesSingularAndPlural() {
        assertEquals("0 apps", SearchState.countLabel(0));
        assertEquals("1 app", SearchState.countLabel(1));
        assertEquals("2 apps", SearchState.countLabel(2));
        assertEquals("142 apps", SearchState.countLabel(142));
    }

    @Test
    public void emptyMessageIsHonestAndSafeForEveryQuery() {
        assertEquals("No apps installed.", SearchState.emptyMessage(null));
        assertEquals("No apps installed.", SearchState.emptyMessage(""));
        assertEquals("No apps installed.", SearchState.emptyMessage("   "));
        assertEquals("No apps match \"zzz\"", SearchState.emptyMessage("  zzz  "));
        assertEquals("No apps match \"tv!\"", SearchState.emptyMessage("tv!"));
        assertEquals("No apps match \"caf\u00E9\"", SearchState.emptyMessage("caf\u00E9"));
        assertEquals("No apps match \"" + "\"" + "\"", SearchState.emptyMessage("\""));
        assertEquals("No apps match \"a\\b\"", SearchState.emptyMessage("a\\b"));
    }

    @Test
    public void veryLongUnicodeQueryIsBoundedWithoutSplittingCharacters() {
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 200; i++) longText.append("\uD83D\uDE00");
        String message = SearchState.emptyMessage(longText.toString());
        assertTrue(message.startsWith("No apps match \""));
        assertTrue(message.endsWith("\u2026\""));
        assertTrue(
                message.codePointCount(0, message.length())
                        <= "No apps match \"\"".length() + SearchState.MAX_QUERY_SHOWN);
        // No broken surrogate pairs in the shortened text.
        for (int i = 0; i < message.length(); i++) {
            char c = message.charAt(i);
            if (Character.isHighSurrogate(c)) {
                assertTrue(i + 1 < message.length());
                assertTrue(Character.isLowSurrogate(message.charAt(i + 1)));
                i++;
            } else {
                assertTrue(!Character.isLowSurrogate(c));
            }
        }
    }

    @Test
    public void emptyMessageBoundaryAtSixtyCodePoints() {
        StringBuilder q = new StringBuilder();
        for (int i = 0; i < 60; i++) q.append('a');
        String sixty = q.toString();
        assertEquals("No apps match \"" + sixty + "\"", SearchState.emptyMessage(sixty));
        String sixtyOne = sixty + "b";
        assertEquals(
                "No apps match \"" + sixty.substring(0, 59) + "\u2026\"",
                SearchState.emptyMessage(sixtyOne));
    }

    @Test
    public void statusShowsLoadingCountAndLeavesQueryMissesToTheGrid() {
        assertEquals(SearchState.LOADING, SearchState.status(false, "", 0));
        assertEquals("0 apps", SearchState.status(true, "", 0));
        assertEquals("2 apps", SearchState.status(true, "tv", 2));
        assertEquals("", SearchState.status(true, "zzz", 0));
        assertEquals("1 app", SearchState.status(true, "zzz", 1));
    }

    @Test
    public void enterActionLaunchesOneFocusesManyAndStaysOnNone() {
        assertEquals(SearchState.ENTER_STAY, SearchState.enterAction(0));
        assertEquals(SearchState.ENTER_LAUNCH, SearchState.enterAction(1));
        assertEquals(SearchState.ENTER_FOCUS_FIRST, SearchState.enterAction(2));
        assertEquals(SearchState.ENTER_FOCUS_FIRST, SearchState.enterAction(50));
    }
}
