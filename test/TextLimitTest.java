package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class TextLimitTest {
    private static String limit(
            String source, int start, int end, String dest, int dstart, int dend, int max) {
        CharSequence out = TextLimit.limit(source, start, end, dest, dstart, dend, max);
        return out == null ? null : out.toString();
    }

    @Test
    public void overLimitTrimsOrDropsAndFittingInputIsUntouched() {
        assertEquals("abcd", limit("abcdef", 0, 6, "", 0, 0, 4));
        assertEquals("ab", limit("abcdef", 0, 6, "xy", 2, 2, 4));
        assertEquals("", limit("abc", 0, 3, "abcd", 4, 4, 4));
        assertEquals("", limit("a", 0, 1, "abcdef", 2, 4, 4));
        assertNull(limit("abc", 0, 3, "", 0, 0, 4));
        assertNull(limit("abcd", 0, 4, "", 0, 0, 4));
        assertEquals("", limit("a", 0, 1, "", 0, 0, 0));
        assertEquals("", limit("a", 0, 1, "", 0, 0, -1));
    }

    @Test
    public void astralPairsCountAsOneAndAreNeverSplit() {
        String emoji = "\uD83D\uDE00";
        String two = emoji + emoji;
        assertEquals(1, TextLimit.count(emoji, 0, emoji.length()));
        assertEquals(2, TextLimit.count(two, 0, two.length()));
        assertEquals(0, TextLimit.count(null, 0, 0));
        assertEquals(2, TextLimit.count("a" + two + "b", 1, 5));
        // Three code points limited to two: both astral pairs survive whole.
        assertEquals(two, limit(emoji + emoji + emoji, 0, 6, "", 0, 0, 2));
        // Fits exactly two code points even though it is four UTF-16 units.
        assertNull(limit(two, 0, 4, "", 0, 0, 2));
        // One ASCII letter plus one astral pair, limited to two.
        assertEquals("a" + emoji, limit("a" + two, 0, 5, "", 0, 0, 2));
        // Inserting into a full destination leaves no room, even for an astral pair.
        assertEquals("", limit(emoji, 0, 2, "abcd", 4, 4, 4));
    }

    @Test
    public void replacementSelectionsCountOnlyTheKeptDestinationParts() {
        String dest = "hello world";
        // Replace "world" [6,11) with "there!" at max 11: "hello " takes 6, so 5 fit -> "there".
        assertEquals("there", limit("there!", 0, 6, dest, 6, 11, 11));
        // At max 12 "there!" fits exactly, so the filter keeps the original source (null).
        assertNull(limit("there!", 0, 6, dest, 6, 11, 12));
        // Replace middle "cd" of "abcdef" with "12345" at max 6: room is 2 -> "12".
        assertEquals("12", limit("12345", 0, 5, "abcdef", 2, 4, 6));
        assertEquals("1", limit("12345", 0, 5, "abcdef", 2, 4, 5));
        // Replacing "cd" of "abcdef": the kept parts "ab"+"ef" already use 4, so at max 4 no
        // replacement fits; at max 5 one fits; at max 7 the whole source fits unchanged.
        assertEquals("", limit("ABC", 0, 3, "abcdef", 2, 4, 4));
        assertEquals("A", limit("ABC", 0, 3, "abcdef", 2, 4, 5));
        assertNull(limit("ABC", 0, 3, "abcdef", 2, 4, 7));
        // Replacing the whole destination with astral pairs at max 1 keeps one pair whole.
        String emoji = "\uD83D\uDE00";
        assertEquals(emoji, limit(emoji + emoji, 0, 4, "abcdef", 0, 6, 1));
        assertNull(limit(emoji, 0, 2, "abcdef", 0, 6, 1));
    }
}
