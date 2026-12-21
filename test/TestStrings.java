package dev.madusha.shangos;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Reads the English text from res/values/strings.xml for pure unit tests, so the tests stay free of
 * Android R while still checking the exact wording preserved by the resource-only extraction.
 */
final class TestStrings {
    private static final Map<String, Element> CACHE = new HashMap<>();

    private TestStrings() {}

    private static synchronized Element element(String name) {
        if (CACHE.isEmpty()) {
            try {
                NodeList nodes =
                        DocumentBuilderFactory.newInstance()
                                .newDocumentBuilder()
                                .parse(new File("res/values/strings.xml"))
                                .getDocumentElement()
                                .getElementsByTagName("*");
                for (int i = 0; i < nodes.getLength(); i++) {
                    Element e = (Element) nodes.item(i);
                    String n = e.getAttribute("name");
                    if (!n.isEmpty()) CACHE.put(n, e);
                }
            } catch (Exception e) {
                throw new RuntimeException("cannot read res/values/strings.xml", e);
            }
        }
        Element found = CACHE.get(name);
        if (found == null) throw new IllegalArgumentException("missing string resource: " + name);
        return found;
    }

    /** The text of a {@code <string name="...">} resource. */
    static String get(String name) {
        Element e = element(name);
        if (!"string".equals(e.getTagName()))
            throw new IllegalArgumentException("not a string resource: " + name);
        return e.getTextContent();
    }

    /** The text of a {@code <plurals>} item for {@code quantity} ("one" or "other"). */
    static String plural(String name, String quantity) {
        Element e = element(name);
        if (!"plurals".equals(e.getTagName()))
            throw new IllegalArgumentException("not a plurals resource: " + name);
        NodeList items = e.getElementsByTagName("item");
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            if (quantity.equals(item.getAttribute("quantity"))) return item.getTextContent();
        }
        throw new IllegalArgumentException("missing quantity " + quantity + " in " + name);
    }

    static boolean has(String name) {
        element(name);
        return true;
    }
}
