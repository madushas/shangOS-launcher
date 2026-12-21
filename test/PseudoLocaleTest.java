package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * The generated pseudo locale (res/values-en-rXA/strings.xml) covers the same keys and keeps format
 * placeholders, while every visible English text changes.
 */
public class PseudoLocaleTest {
    private static final Pattern PLACEHOLDER =
            Pattern.compile("%(?:%|(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[A-Za-z])");

    private static Map<String, Element> parse(String path) throws Exception {
        NodeList nodes =
                DocumentBuilderFactory.newInstance()
                        .newDocumentBuilder()
                        .parse(new File(path))
                        .getDocumentElement()
                        .getElementsByTagName("*");
        Map<String, Element> out = new HashMap<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element e = (Element) nodes.item(i);
            String name = e.getAttribute("name");
            if (!name.isEmpty()) out.put(e.getTagName() + ":" + name, e);
        }
        return out;
    }

    private static String placeholders(String text) {
        StringBuilder out = new StringBuilder();
        Matcher m = PLACEHOLDER.matcher(text);
        while (m.find()) out.append(m.group()).append('|');
        return out.toString();
    }

    @Test
    public void pseudoLocaleHasEveryKeyPreservesPlaceholdersAndChangesText() throws Exception {
        Map<String, Element> en = parse("res/values/strings.xml");
        Map<String, Element> xa = parse("res/values-en-rXA/strings.xml");
        assertEquals(en.keySet(), xa.keySet());
        int strings = 0, plurals = 0;
        for (Map.Entry<String, Element> entry : en.entrySet()) {
            Element source = entry.getValue();
            Element pseudo = xa.get(entry.getKey());
            if (entry.getKey().startsWith("string:")) {
                strings++;
                String english = source.getTextContent();
                String translated = pseudo.getTextContent();
                if (!english.isEmpty()) {
                    assertFalse(entry.getKey(), english.equals(translated));
                    assertTrue(
                            entry.getKey(), translated.contains("[") && translated.contains("]"));
                }
                assertEquals(entry.getKey(), placeholders(english), placeholders(translated));
            } else if (entry.getKey().startsWith("plurals:")) {
                plurals++;
                NodeList a = source.getElementsByTagName("item");
                NodeList b = pseudo.getElementsByTagName("item");
                assertEquals(entry.getKey(), a.getLength(), b.getLength());
                for (int i = 0; i < a.getLength(); i++) {
                    Element sa = (Element) a.item(i), sb = (Element) b.item(i);
                    assertEquals(sa.getAttribute("quantity"), sb.getAttribute("quantity"));
                    assertFalse(entry.getKey(), sa.getTextContent().equals(sb.getTextContent()));
                    assertEquals(
                            entry.getKey(),
                            placeholders(sa.getTextContent()),
                            placeholders(sb.getTextContent()));
                }
            }
        }
        assertTrue(strings > 100);
        assertTrue(plurals >= 3);
        assertEquals("[Stép %1$d öf %2$d]", xa.get("string:setup_progress").getTextContent());
        assertTrue(xa.get("string:app_name").getTextContent().startsWith("["));
    }
}
