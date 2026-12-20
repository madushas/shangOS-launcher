package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HomeItemTest {
    @Test
    public void appItemsHaveStableKeysAndKinds() {
        HomeItem a = HomeItem.app("com.example.tv");
        assertEquals(HomeItem.APP, a.kind);
        assertEquals("com.example.tv", a.pkg);
        assertEquals(null, a.folderId);
        assertEquals("a:com.example.tv", a.key());
        assertTrue(a.toString().contains("com.example.tv"));
    }

    @Test
    public void folderItemsHaveStableKeysAndKinds() {
        HomeItem f = HomeItem.folder("favourites-1");
        assertEquals(HomeItem.FOLDER, f.kind);
        assertEquals("favourites-1", f.folderId);
        assertEquals(null, f.pkg);
        assertEquals("f:favourites-1", f.key());
    }

    @Test
    public void equalityAndHashUseKindAndId() {
        assertEquals(HomeItem.app("a"), HomeItem.app("a"));
        assertEquals(HomeItem.app("a").hashCode(), HomeItem.app("a").hashCode());
        assertEquals(HomeItem.folder("x"), HomeItem.folder("x"));
        assertNotEquals(HomeItem.app("a"), HomeItem.app("b"));
        assertNotEquals(HomeItem.app("a"), HomeItem.folder("a"));
        assertFalse(HomeItem.app("a").equals(null));
        assertFalse(HomeItem.app("a").equals("a:com"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void appNeedsAPackage() {
        HomeItem.app(" ");
    }

    @Test(expected = IllegalArgumentException.class)
    public void folderNeedsAValidId() {
        HomeItem.folder("not valid!");
    }
}
