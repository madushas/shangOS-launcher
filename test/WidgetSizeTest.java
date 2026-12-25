package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class WidgetSizeTest {
    @Test
    public void aPickedSizeIsStoredAndReadBack() {
        String s = WidgetCatalog.withSize("", "music", BoardPacker.Size.L);
        s = WidgetCatalog.withSize(s, "clock", BoardPacker.Size.S);
        s = WidgetCatalog.withSize(s, "music", BoardPacker.Size.S);
        assertEquals(BoardPacker.Size.S, WidgetCatalog.chosen(s, "music"));
        assertEquals(BoardPacker.Size.S, WidgetCatalog.chosen(s, "clock"));
    }

    @Test
    public void sizesACardDoesNotSupportAreIgnored() {
        assertNull(WidgetCatalog.chosen("inputs:S,upnext:W,clock:L,x", "inputs"));
        assertNull(WidgetCatalog.chosen("inputs:S,upnext:W,clock:L,x", "upnext"));
        assertNull(WidgetCatalog.chosen("inputs:S,upnext:W,clock:L,x", "clock"));
    }
}
