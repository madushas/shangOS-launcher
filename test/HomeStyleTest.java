package dev.madusha.shangos;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HomeStyleTest {
    @Test
    public void anythingButContentIsTheOriginalHome() {
        assertEquals(HomeStyle.WIDGETS, HomeStyle.normalize(null));
        assertEquals(HomeStyle.WIDGETS, HomeStyle.normalize(""));
        assertEquals(HomeStyle.WIDGETS, HomeStyle.normalize("nonsense"));
        assertEquals(HomeStyle.WIDGETS, HomeStyle.normalize("widgets"));
        assertEquals(HomeStyle.CONTENT, HomeStyle.normalize("content"));
        assertFalse(HomeStyle.content(null));
        assertTrue(HomeStyle.content("content"));
    }

    @Test
    public void menuPositionsAndKeysAgree() {
        for (int i = 0; i < HomeStyle.labels().length; i++)
            assertEquals(i, HomeStyle.index(HomeStyle.key(i)));
        assertEquals(HomeStyle.WIDGETS, HomeStyle.key(-1));
        assertEquals(HomeStyle.WIDGETS, HomeStyle.key(7));
    }

    @Test
    public void theNamesAreThoseTheUserSees() {
        assertArrayEquals(new String[] {"Widgets first", "Content first"}, HomeStyle.labels());
        assertEquals("Widgets first", HomeStyle.label(null));
        assertEquals("Content first", HomeStyle.label("content"));
    }

    @Test
    public void theListOfNamesIsACopy() {
        HomeStyle.labels()[0] = "changed";
        assertEquals("Widgets first", HomeStyle.labels()[0]);
    }
}
