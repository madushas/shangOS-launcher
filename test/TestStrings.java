package dev.madusha.shangos;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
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

    /** The text of a {@code <string name="...">} resource, with aapt escapes decoded. */
    static String get(String name) {
        Element e = element(name);
        if (!"string".equals(e.getTagName()))
            throw new IllegalArgumentException("not a string resource: " + name);
        return unescape(e.getTextContent());
    }

    /** The text of a {@code <plurals>} item for {@code quantity} ("one" or "other"). */
    static String plural(String name, String quantity) {
        Element e = element(name);
        if (!"plurals".equals(e.getTagName()))
            throw new IllegalArgumentException("not a plurals resource: " + name);
        NodeList items = e.getElementsByTagName("item");
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            if (quantity.equals(item.getAttribute("quantity")))
                return unescape(item.getTextContent());
        }
        throw new IllegalArgumentException("missing quantity " + quantity + " in " + name);
    }

    static boolean has(String name) {
        element(name);
        return true;
    }

    /** aapt-style unescape of the backslash escapes used in the English resource file. */
    private static String unescape(String raw) {
        if (raw.indexOf('\\') < 0) return raw;
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c != '\\' || i + 1 >= raw.length()) {
                out.append(c);
                continue;
            }
            char next = raw.charAt(++i);
            switch (next) {
                case 'n':
                    out.append('\n');
                    break;
                case 't':
                    out.append('\t');
                    break;
                case 'u':
                    if (i + 4 < raw.length()) {
                        try {
                            out.append((char) Integer.parseInt(raw.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (NumberFormatException e) {
                            out.append("\\u");
                        }
                    } else out.append("\\u");
                    break;
                default:
                    out.append(next);
                    break;
            }
        }
        return out.toString();
    }

    /** A {@link Words} lookup for pure classes, formatting with the English resource text. */
    static Words words() {
        return new Words() {
            @Override
            public String stringName(String name, Object... args) {
                String value = get(name);
                return args == null || args.length == 0
                        ? value
                        : String.format(Locale.ENGLISH, value, args);
            }

            @Override
            public String pluralName(String name, int quantity, Object... args) {
                String value = plural(name, quantity == 1 ? "one" : "other");
                return args == null || args.length == 0
                        ? value
                        : String.format(Locale.ENGLISH, value, args);
            }
        };
    }
}
