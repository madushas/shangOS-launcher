package dev.madusha.shangos;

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
        for (int i = 0; i < HomeStyle.count(); i++)
            assertEquals(i, HomeStyle.index(HomeStyle.key(i)));
        assertEquals(HomeStyle.WIDGETS, HomeStyle.key(-1));
        assertEquals(HomeStyle.WIDGETS, HomeStyle.key(7));
        assertEquals(2, HomeStyle.count());
    }

    @Test
    public void theNamesAreInResources() {
        assertEquals("Widgets first", TestStrings.get("home_style_widgets"));
        assertEquals("Content first", TestStrings.get("home_style_content"));
    }

    @Test
    public void eachStyleHasAStableKeyAndOrder() {
        assertEquals("widgets", HomeStyle.key(0));
        assertEquals("content", HomeStyle.key(1));
        assertEquals(HomeStyle.WIDGETS, HomeStyle.normalize(HomeStyle.key(0)));
        assertEquals(HomeStyle.CONTENT, HomeStyle.normalize(HomeStyle.key(1)));
    }
}
