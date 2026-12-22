package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The bounded, code-free appfilter.xml parser and its caps. */
public class IconPackFilterTest {
    private static String resources(String body) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n" + body + "\n</resources>\n";
    }

    @Test
    public void capsMatchThePlan() {
        assertEquals(256 * 1024, IconPackFilter.MAX_BYTES);
        assertEquals(5_000, IconPackFilter.MAX_ENTRIES);
        assertEquals(128, IconPackFilter.MAX_NAME);
        assertEquals(512, IconPackFilter.MAX_COMPONENT);
    }

    @Test
    public void emptyFilterMapsNothing() {
        IconPackFilter empty = IconPackFilter.parse(null);
        assertTrue(empty.isEmpty());
        assertEquals(0, empty.packageCount());
        assertEquals(0, empty.componentCount());
        assertNull(empty.drawableFor("com.example.app", "com.example.app.Main"));
        assertTrue(IconPackFilter.parse(resources("")).isEmpty());
    }

    @Test
    public void packageAndComponentEntriesMapToDrawableNames() {
        IconPackFilter f =
                IconPackFilter.parse(
                        resources(
                                "<item package=\"com.example.app\" drawable=\"package_icon\"/>"
                                        + "<item component=\"ComponentInfo{com.example.app/com.example.app.MainActivity}\" drawable=\"main_icon\"/>"
                                        + "<item component=\"ComponentInfo{com.other/com.other.Home}\" drawable=\"other_icon\"/>"));
        assertEquals(1, f.packageCount());
        assertEquals(2, f.componentCount());
        assertEquals("package_icon", f.drawableFor("com.example.app", "com.example.app.Other"));
        assertEquals(
                "main_icon", f.drawableFor("com.example.app", "com.example.app.MainActivity"));
        // The activity entry is only for that activity; another activity uses the package entry.
        assertEquals("other_icon", f.drawableFor("com.other", "com.other.Home"));
        assertNull(f.drawableFor("com.missing", "com.missing.Main"));
        assertNull(f.drawableFor("../com.example", "com.example.Main"));
    }

    @Test
    public void relativeActivityNamesAreResolvedAgainstThePackage() {
        assertEquals(
                "com.example.app.Main",
                IconPackFilter.componentParts("ComponentInfo{com.example.app/.Main}")[1]);
        assertEquals(
                "com.example.app.Main",
                IconPackFilter.componentParts("com.example.app/Main")[1]);
        assertEquals(
                "com.example.app.Main",
                IconPackFilter.componentParts("com.example.app/com.example.app.Main")[1]);
        assertNull(IconPackFilter.componentParts("com.example.app"));
        assertNull(IconPackFilter.componentParts("com.example.app/"));
        assertNull(IconPackFilter.componentParts("/Main"));
        assertNull(IconPackFilter.componentParts("com.example.app/a/b"));
        assertNull(IconPackFilter.componentParts("com.example.app/../Main"));
        assertNull(IconPackFilter.componentParts("com.example.app/.Main}"));
        assertNull(IconPackFilter.componentParts("ComponentInfo{com.example.app/.Main"));
    }

    @Test
    public void duplicatesKeepTheFirstValidEntry() {
        IconPackFilter f =
                IconPackFilter.parse(
                        resources(
                                "<item package=\"com.example.app\" drawable=\"first\"/>"
                                        + "<item package=\"com.example.app\" drawable=\"second\"/>"
                                        + "<item component=\"ComponentInfo{com.example.app/com.example.app.Main}\" drawable=\"one\"/>"
                                        + "<item component=\"ComponentInfo{com.example.app/com.example.app.Main}\" drawable=\"two\"/>"));
        assertEquals("first", f.drawableFor("com.example.app", "com.example.app.Other"));
        assertEquals("one", f.drawableFor("com.example.app", "com.example.app.Main"));
        assertEquals(1, f.packageCount());
        assertEquals(1, f.componentCount());
    }

    @Test
    public void malformedDocumentsYieldAnEmptyFilter() {
        for (String bad :
                new String[] {
                    "<resources><item package=\"com.example.app\" drawable=\"x\"></resources>",
                    "<not-xml",
                    resources("<item package=\"com.example.app\" drawable=\"x\"/>") + "<tail>",
                    "<?xml version=\"1.0\"?><!DOCTYPE resources [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><resources/>",
                    "<resources><item package=\"com.example.app\" drawable=\"&xxe;\"/></resources>"
                }) {
            assertTrue(bad, IconPackFilter.parse(bad).isEmpty());
        }
    }

    @Test
    public void fileSizeCapIsEnforcedBeforeParsing() {
        StringBuilder body = new StringBuilder();
        while (body.length() <= IconPackFilter.MAX_BYTES) {
            body.append("<item package=\"com.example.app\" drawable=\"x\"/>");
        }
        String xml = resources(body.toString());
        assertTrue(xml.length() > IconPackFilter.MAX_BYTES);
        assertTrue(IconPackFilter.parse(xml).isEmpty());
        // Just under the cap still parses.
        StringBuilder small = new StringBuilder();
        while (small.length() + 400 < IconPackFilter.MAX_BYTES) {
            small.append("<item package=\"com.example.app\" drawable=\"x\"/>");
        }
        String under = resources(small.toString());
        assertTrue(under.length() <= IconPackFilter.MAX_BYTES);
        assertEquals(1, IconPackFilter.parse(under).packageCount());
    }

    @Test
    public void entryCapIgnoresTheRest() {
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < IconPackFilter.MAX_ENTRIES + 25; i++) {
            body.append("<item package=\"com.example.p").append(i).append("\" drawable=\"x\"/>");
        }
        IconPackFilter f = IconPackFilter.parse(resources(body.toString()));
        assertEquals(IconPackFilter.MAX_ENTRIES, f.packageCount());
    }

    @Test
    public void hostileOrOversizedNamesAreIgnored() {
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i <= IconPackFilter.MAX_NAME; i++) longName.append('a');
        StringBuilder longComponent = new StringBuilder("ComponentInfo{com.example.app/");
        while (longComponent.length() <= IconPackFilter.MAX_COMPONENT) longComponent.append('a');
        longComponent.append('}');
        IconPackFilter f =
                IconPackFilter.parse(
                        resources(
                                "<item package=\"com.example.app\" drawable=\"../../etc/passwd\"/>"
                                        + "<item package=\"com.example.app\" drawable=\"@drawable/x\"/>"
                                        + "<item package=\"com.example.app\" drawable=\"a/b\"/>"
                                        + "<item package=\"com.example.app\" drawable=\"..\"/>"
                                        + "<item package=\"com.example.app\" drawable=\"x y\"/>"
                                        + "<item package=\"com.example.app\" drawable=\"\"/>"
                                        + "<item package=\"com.example.app\" drawable=\""
                                        + longName
                                        + "\"/>"
                                        + "<item package=\"com.example.app\" drawable=\"ok\"/>"
                                        + "<item package=\"../com.example\" drawable=\"bad\"/>"
                                        + "<item component=\""
                                        + longComponent
                                        + "\" drawable=\"bad\"/>"));
        assertEquals("ok", f.drawableFor("com.example.app", "com.example.app.Main"));
        assertEquals(1, f.packageCount());
        assertEquals(0, f.componentCount());
        assertFalse(IconPackFilter.validDrawable("../../etc/passwd"));
        assertFalse(IconPackFilter.validDrawable("@drawable/x"));
        assertFalse(IconPackFilter.validDrawable("a.b"));
        assertTrue(IconPackFilter.validDrawable("ic_launcher_2"));
    }

    @Test
    public void unknownElementsAndAttributesAreIgnored() {
        IconPackFilter f =
                IconPackFilter.parse(
                        resources(
                                "<meta note=\"ignored\"/>"
                                        + "<item package=\"com.example.app\" drawable=\"ok\" extra=\"ignored\"/>"
                                        + "<item drawable=\"no-key\"/>"
                                        + "<item package=\"com.example.app2\"/>"));
        assertEquals(1, f.packageCount());
        assertEquals("ok", f.drawableFor("com.example.app", null));
    }

    @Test
    public void activityValidationIsBoundedAndCharacterChecked() {
        assertTrue(IconPackFilter.validActivity("com.example.app.MainActivity"));
        assertTrue(IconPackFilter.validActivity("com.example.app.Outer$Inner"));
        assertFalse(IconPackFilter.validActivity(null));
        assertFalse(IconPackFilter.validActivity(""));
        assertFalse(IconPackFilter.validActivity(".Main"));
        assertFalse(IconPackFilter.validActivity("com.example.app.Main."));
        assertFalse(IconPackFilter.validActivity("com.example..Main"));
        assertFalse(IconPackFilter.validActivity("com.example.app.Main/Other"));
        assertFalse(IconPackFilter.validActivity("com.example.app.Main\n"));
        assertFalse(IconPackFilter.validActivity("com.exämple.Main"));
        assertFalse(IconPackFilter.validActivity("2com.example.Main"));
    }
}
