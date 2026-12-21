package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;

public class WidgetCatalogTest {
    @Test
    public void idsAreTheDefaultOrderAndUnique() {
        assertEquals(
                Arrays.asList(
                        "upnext", "weather", "inputs", "control", "music", "sunmoon", "glance"),
                Arrays.asList(WidgetCatalog.IDS));
        assertEquals(
                new HashSet<>(Arrays.asList(WidgetCatalog.IDS)).size(), WidgetCatalog.IDS.length);
        for (String id : WidgetCatalog.IDS) {
            WidgetCatalog.Spec spec = WidgetCatalog.of(id);
            assertEquals(id, spec.id);
            assertTrue(TestStrings.get(spec.titleKey).length() > 0);
            assertEquals(TestStrings.get(spec.titleKey), WidgetCatalog.title(TestStrings.words(), id));
            assertTrue(spec.glyph.length() > 0);
            assertTrue(TestStrings.get(spec.aboutKey).length() > 0);
            assertEquals(TestStrings.get(spec.aboutKey), WidgetCatalog.about(TestStrings.words(), id));
            assertTrue(spec.width > 0);
        }
        assertNull(WidgetCatalog.of("nothing"));
    }

    @Test
    public void weatherNeedsTheNetworkAndInputsNeedAInputsTv() {
        assertFalse(WidgetCatalog.available("weather", true, false));
        assertTrue(WidgetCatalog.available("weather", true, true));
        assertFalse(WidgetCatalog.available("inputs", false, true));
        assertTrue(WidgetCatalog.available("inputs", true, true));
        for (String id : new String[] {"upnext", "control", "music", "sunmoon", "glance"})
            assertTrue(id, WidgetCatalog.available(id, false, false));
        assertFalse(WidgetCatalog.available("nothing", true, true));
    }

    @Test
    public void onlySunAndMoonAndGlanceGrow() {
        for (String id : WidgetCatalog.IDS)
            assertEquals(
                    id, id.equals("sunmoon") || id.equals("glance"), WidgetCatalog.growable(id));
        assertEquals(560, WidgetCatalog.width("upnext"), .01f);
        assertEquals(288, WidgetCatalog.width("weather"), .01f);
    }
}
