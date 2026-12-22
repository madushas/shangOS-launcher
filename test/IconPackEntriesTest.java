package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;
import org.xmlpull.v1.XmlPullParser;

/**
 * The bounded sink the compiled-XML (AXML) reader feeds: it is the same cap and validator path as
 * the text parser, so an entry sequence from either reader is judged identically.
 */
public class IconPackEntriesTest {
    @Test
    public void entriesApplyTheSameMappingAsTheTextParser() {
        IconPackFilter.Entries entries = IconPackFilter.entries();
        entries.item("ComponentInfo{com.example.app/com.example.app.Main}", "com.example.app", "main");
        entries.item(null, "com.example.pkg", "first_package");
        entries.item(null, "com.example.pkg", "second_package");
        IconPackFilter f = entries.build();
        assertEquals(2, f.packageCount());
        assertEquals(1, f.componentCount());
        assertEquals("main", f.drawableFor("com.example.app", "com.example.app.Main"));
        assertEquals("first_package", f.drawableFor("com.example.pkg", "com.example.pkg.Other"));
    }

    @Test
    public void entriesIgnoreHostileNamesAndInvalidPackages() {
        IconPackFilter.Entries entries = IconPackFilter.entries();
        entries.item("ComponentInfo{com.example.app/../../etc}", "../com.example", "../../x");
        entries.item(null, "../com.example", "ok_name");
        entries.item(null, "com.example.app", "@drawable/x");
        entries.item(null, "com.example.app", "good_name");
        IconPackFilter f = entries.build();
        assertEquals(1, f.packageCount());
        assertEquals(0, f.componentCount());
        assertEquals("good_name", f.drawableFor("com.example.app", null));
        assertNull(f.drawableFor("../com.example", null));
    }

    @Test
    public void entriesStopAtTheEntryCap() {
        IconPackFilter.Entries entries = IconPackFilter.entries();
        for (int i = 0; i < IconPackFilter.MAX_ENTRIES; i++) {
            assertFalse(entries.full());
            entries.item(null, "com.example.p" + i, "x");
        }
        assertTrue(entries.full());
        entries.item(null, "com.example.extra", "x");
        IconPackFilter f = entries.build();
        assertEquals(IconPackFilter.MAX_ENTRIES, f.packageCount());
        assertNull(f.drawableFor("com.example.extra", null));
    }

    @Test
    public void emptyEntriesBuildTheEmptyFilter() {
        assertTrue(IconPackFilter.entries().build().isEmpty());
    }

    @Test
    public void thePullParserLoopReadsTheSameItemsAsCompiledXml() {
        Object[][] events = {
            {XmlPullParser.START_TAG, "resources", null},
            {
                XmlPullParser.START_TAG,
                "item",
                attrs(
                        "component",
                        "ComponentInfo{com.example.app/com.example.app.Main}",
                        "drawable",
                        "main")
            },
            {XmlPullParser.START_TAG, "item", attrs("package", "com.example.pkg", "drawable", "pkg")},
            {XmlPullParser.START_TAG, "item", attrs("package", "../bad", "drawable", "bad")},
            {XmlPullParser.START_TAG, "other", attrs("package", "com.example.ignored")},
            {XmlPullParser.END_TAG, "resources", null},
            {XmlPullParser.END_DOCUMENT, null, null},
        };
        IconPackFilter f = IconPackFilter.read(parser(events));
        assertEquals(1, f.packageCount());
        assertEquals(1, f.componentCount());
        assertEquals("main", f.drawableFor("com.example.app", "com.example.app.Main"));
        assertEquals("pkg", f.drawableFor("com.example.pkg", null));
        assertNull(f.drawableFor("../bad", null));
    }

    @Test
    public void aThrowingPullParserYieldsTheEmptyFilter() {
        XmlPullParser broken =
                (XmlPullParser)
                        Proxy.newProxyInstance(
                                XmlPullParser.class.getClassLoader(),
                                new Class<?>[] {XmlPullParser.class},
                                (proxy, method, args) -> {
                                    if (method.getName().equals("next"))
                                        throw new IllegalStateException("bad AXML");
                                    return defaultValue(proxy, method, args);
                                });
        assertTrue(IconPackFilter.read(broken).isEmpty());
        assertTrue(IconPackFilter.read(null).isEmpty());
    }

    /** A deterministic XmlPullParser over {@code {type, tag, attributes}} events. */
    @SuppressWarnings("unchecked")
    private static XmlPullParser parser(final Object[][] events) {
        final int[] at = {-1};
        return (XmlPullParser)
                Proxy.newProxyInstance(
                        XmlPullParser.class.getClassLoader(),
                        new Class<?>[] {XmlPullParser.class},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "next":
                                    if (at[0] + 1 < events.length) at[0]++;
                                    return events[Math.max(0, at[0])][0];
                                case "getName":
                                    return at[0] < 0 ? null : events[at[0]][1];
                                case "getAttributeValue":
                                    Map<String, String> attributes =
                                            at[0] < 0
                                                    ? null
                                                    : (Map<String, String>) events[at[0]][2];
                                    return attributes == null ? null : attributes.get(args[1]);
                                default:
                                    return defaultValue(proxy, method, args);
                            }
                        });
    }

    private static Map<String, String> attrs(String... pairs) {
        HashMap<String, String> out = new HashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) out.put(pairs[i], pairs[i + 1]);
        return out;
    }

    private static Object defaultValue(Object proxy, java.lang.reflect.Method method, Object[] args) {
        switch (method.getName()) {
            case "toString":
                return "fixture parser";
            case "hashCode":
                return System.identityHashCode(proxy);
            case "equals":
                return proxy == args[0];
            default:
                Class<?> type = method.getReturnType();
                if (type == boolean.class) return false;
                if (type == int.class) return 0;
                return null;
        }
    }
}
