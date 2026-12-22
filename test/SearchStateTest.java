package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SearchStateTest {
    private static final Words W = TestStrings.words();
    @Test
    public void countLabelMatchesSingularAndPlural() {
        assertEquals("0 results", SearchState.countLabel(W, 0));
        assertEquals("1 result", SearchState.countLabel(W, 1));
        assertEquals("2 results", SearchState.countLabel(W, 2));
        assertEquals("142 results", SearchState.countLabel(W, 142));
    }

    @Test
    public void emptyMessageIsHonestAndSafeForEveryQuery() {
        assertEquals("Nothing to search yet.", SearchState.emptyMessage(W, null));
        assertEquals("Nothing to search yet.", SearchState.emptyMessage(W, ""));
        assertEquals("Nothing to search yet.", SearchState.emptyMessage(W, "   "));
        assertEquals("No results match \"zzz\"", SearchState.emptyMessage(W, "  zzz  "));
        assertEquals("No results match \"tv!\"", SearchState.emptyMessage(W, "tv!"));
        assertEquals("No results match \"caf\u00E9\"", SearchState.emptyMessage(W, "caf\u00E9"));
        assertEquals("No results match \"" + "\"" + "\"", SearchState.emptyMessage(W, "\""));
        assertEquals("No results match \"a\\b\"", SearchState.emptyMessage(W, "a\\b"));
    }

    @Test
    public void veryLongUnicodeQueryIsBoundedWithoutSplittingCharacters() {
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 200; i++) longText.append("\uD83D\uDE00");
        String message = SearchState.emptyMessage(W, longText.toString());
        assertTrue(message.startsWith("No results match \""));
        assertTrue(message.endsWith("\u2026\""));
        assertTrue(
                message.codePointCount(0, message.length())
                        <= "No results match \"\"".length() + SearchState.MAX_QUERY_SHOWN);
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
        assertEquals("No results match \"" + sixty + "\"", SearchState.emptyMessage(W, sixty));
        String sixtyOne = sixty + "b";
        assertEquals(
                "No results match \"" + sixty.substring(0, 59) + "\u2026\"",
                SearchState.emptyMessage(W, sixtyOne));
    }

    @Test
    public void statusShowsLoadingCountAndLeavesQueryMissesToTheGrid() {
        assertEquals("Loading…", SearchState.status(W, false, "", 0));
        assertEquals("0 results", SearchState.status(W, true, "", 0));
        assertEquals("2 results", SearchState.status(W, true, "tv", 2));
        assertEquals("", SearchState.status(W, true, "zzz", 0));
        assertEquals("1 result", SearchState.status(W, true, "zzz", 1));
    }

    @Test
    public void statusTreatsAPaddedQueryAsItsBoundedWords() {
        StringBuilder pad = new StringBuilder();
        for (int i = 0; i < SearchIndex.MAX_QUERY; i++) pad.append(' ');
        // Leading whitespace is folded away before the query budget, so this is still empty.
        assertEquals("0 results", SearchState.status(W, true, pad + "   ", 0));
        // But real words past a wall of whitespace are not mistaken for an empty query.
        assertEquals("", SearchState.status(W, true, pad + "tv", 0));
    }

    @Test
    public void enterActionLaunchesOneFocusesManyAndStaysOnNone() {
        assertEquals(SearchState.ENTER_STAY, SearchState.enterAction(0));
        assertEquals(SearchState.ENTER_LAUNCH, SearchState.enterAction(1));
        assertEquals(SearchState.ENTER_FOCUS_FIRST, SearchState.enterAction(2));
        assertEquals(SearchState.ENTER_FOCUS_FIRST, SearchState.enterAction(50));
    }

    @Test
    public void groupTitlesNameEveryIndexGroup() {
        assertEquals("Apps", W.stringName(SearchState.groupTitleKey(SearchIndex.GROUP_APPS)));
        assertEquals(
                "Programmes", W.stringName(SearchState.groupTitleKey(SearchIndex.GROUP_PROGRAMMES)));
        assertEquals(
                "Settings and actions",
                W.stringName(SearchState.groupTitleKey(SearchIndex.GROUP_SETTINGS)));
        // An unknown group still gets a readable title instead of null.
        assertEquals("Apps", W.stringName(SearchState.groupTitleKey("other")));
    }
}
