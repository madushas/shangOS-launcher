package dev.madusha.shangos;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

import org.xml.sax.Attributes;
import org.xml.sax.helpers.DefaultHandler;
import org.xmlpull.v1.XmlPullParser;

/**
 * Pure parser for an icon pack's {@code appfilter.xml}: a bounded, code-free map from an app
 * package (or one of its activities) to the name of a drawable in the pack. It never resolves or
 * loads anything itself; {@link IconPackLoader} reads the file from the pack's own resources and
 * looks the name up.
 *
 * <p>Caps: the document is at most {@link #MAX_BYTES}, at most {@link #MAX_ENTRIES} {@code <item>}
 * elements are considered, and every name and component is length-checked and character-checked.
 * Drawable names are plain resource names (no path, no {@code @}, no dot); package names follow the
 * launcher's strict package rule and activity names are bounded class names. Unknown elements,
 * malformed entries, invalid names and duplicate keys are ignored (the first valid entry for a key
 * wins). A malformed document, a document with a DOCTYPE/ENTITY declaration, or anything over the
 * caps yields {@link #empty()}: the caller falls back to the bundled app icon.
 */
final class IconPackFilter {
    /** Larger appfilter files are refused before parsing. */
    static final int MAX_BYTES = 256 * 1024;

    /** Entries read from one file; the rest are ignored. */
    static final int MAX_ENTRIES = 5_000;

    /** Longest accepted drawable name. */
    static final int MAX_NAME = 128;

    /** Longest accepted package or activity name. */
    static final int MAX_COMPONENT = 512;

    private static final IconPackFilter EMPTY =
            new IconPackFilter(
                    Collections.emptyMap(), Collections.emptyMap());

    private final Map<String, String> byPackage;
    private final Map<String, String> byComponent;

    private IconPackFilter(Map<String, String> byPackage, Map<String, String> byComponent) {
        this.byPackage = byPackage;
        this.byComponent = byComponent;
    }

    /** A filter that maps nothing: no icon pack, or a pack that could not be read. */
    static IconPackFilter empty() {
        return EMPTY;
    }

    boolean isEmpty() {
        return byPackage.isEmpty() && byComponent.isEmpty();
    }

    /** Package entries kept (one per distinct package). */
    int packageCount() {
        return byPackage.size();
    }

    /** Component entries kept (one per distinct package/activity pair). */
    int componentCount() {
        return byComponent.size();
    }

    /**
     * The drawable name for {@code pkg}'s activity: the activity entry first, then the package
     * entry. Null when the pack says nothing about it or the names are invalid.
     */
    String drawableFor(String pkg, String activity) {
        if (!TileArtFiles.validPackage(pkg)) return null;
        if (activity != null && activity.length() <= MAX_COMPONENT) {
            String exact = byComponent.get(pkg + '/' + activity);
            if (exact != null) return exact;
        }
        return byPackage.get(pkg);
    }

    /**
     * The bounded sink both readers feed: the text parser below and {@link IconPackLoader}'s
     * compiled-XML ({@code XmlPullParser}) path. It applies every cap and validator here, so the two
     * paths cannot drift.
     */
    static final class Entries {
        private final Builder builder = new Builder();

        private Entries() {}

        /** One {@code <item>} element; any argument may be null. */
        void item(String component, String pkg, String drawable) {
            builder.add(component, pkg, drawable);
        }

        /** True once {@link #MAX_ENTRIES} items were considered: the reader may stop. */
        boolean full() {
            return builder.seen >= MAX_ENTRIES;
        }

        IconPackFilter build() {
            return builder.build();
        }
    }

    /** A fresh bounded sink. */
    static Entries entries() {
        return new Entries();
    }

    /**
     * Reads {@code <item>} elements from a pull parser: the production path for a pack's compiled
     * {@code res/xml} AXML, and the same loop a deterministic fixture drives in tests. Never throws;
     * caps and validation are {@link Entries}'.
     */
    static IconPackFilter read(XmlPullParser parser) {
        if (parser == null) return EMPTY;
        Entries entries = entries();
        try {
            int type;
            while ((type = parser.next()) != XmlPullParser.END_DOCUMENT) {
                if (type != XmlPullParser.START_TAG) continue;
                if (!"item".equals(parser.getName())) continue;
                entries.item(
                        parser.getAttributeValue(null, "component"),
                        parser.getAttributeValue(null, "package"),
                        parser.getAttributeValue(null, "drawable"));
                if (entries.full()) break;
            }
        } catch (Exception | StackOverflowError e) {
            return EMPTY;
        }
        return entries.build();
    }

    /** Parses {@code xml}; never throws. An empty filter stands for "nothing usable". */
    static IconPackFilter parse(String xml) {
        if (xml == null) return EMPTY;
        byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);
        if (bytes.length == 0 || bytes.length > MAX_BYTES) return EMPTY;
        // Refuse declarations before the parser sees them: no external entities, no expansion.
        String lower = xml.toLowerCase(Locale.ROOT);
        if (lower.contains("<!doctype") || lower.contains("<!entity")) return EMPTY;
        final Entries entries = entries();
        try {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(false);
            feature(factory, XMLConstants.FEATURE_SECURE_PROCESSING, true);
            SAXParser parser = factory.newSAXParser();
            parser.parse(
                    new ByteArrayInputStream(bytes),
                    new DefaultHandler() {
                        @Override
                        public void startElement(
                                String uri, String localName, String qName, Attributes attributes) {
                            if (!"item".equals(qName)) return;
                            entries.item(
                                    attributes.getValue("component"),
                                    attributes.getValue("package"),
                                    attributes.getValue("drawable"));
                        }
                    });
        } catch (Exception | StackOverflowError e) {
            return EMPTY;
        }
        return entries.build();
    }

    private static void feature(SAXParserFactory factory, String name, boolean value) {
        try {
            factory.setFeature(name, value);
        } catch (Exception ignored) {
            // The declaration pre-check above still refuses DOCTYPE/ENTITY input on any parser.
        }
    }

    /** The two bounded key spaces, filled while the document is read. */
    private static final class Builder {
        private final Map<String, String> byPackage = new LinkedHashMap<>();
        private final Map<String, String> byComponent = new LinkedHashMap<>();
        private int seen;

        void add(String component, String pkg, String drawable) {
            if (seen >= MAX_ENTRIES) return;
            seen++;
            if (!validDrawable(drawable)) return;
            if (component != null && component.length() <= MAX_COMPONENT) {
                String[] parts = componentParts(component);
                if (parts != null) byComponent.putIfAbsent(parts[0] + '/' + parts[1], drawable);
            }
            if (TileArtFiles.validPackage(pkg)) byPackage.putIfAbsent(pkg, drawable);
        }

        IconPackFilter build() {
            if (byPackage.isEmpty() && byComponent.isEmpty()) return EMPTY;
            return new IconPackFilter(
                    Collections.unmodifiableMap(byPackage),
                    Collections.unmodifiableMap(byComponent));
        }
    }

    /**
     * Splits {@code ComponentInfo{pkg/activity}} (the braces and prefix optional) into a valid
     * package and full activity class name, resolving {@code .Main} and {@code Main} against the
     * package. Null when malformed.
     */
    static String[] componentParts(String component) {
        if (component == null) return null;
        String text = component.trim();
        if (text.startsWith("ComponentInfo{")) {
            if (!text.endsWith("}")) return null;
            text = text.substring("ComponentInfo{".length(), text.length() - 1);
        }
        int slash = text.indexOf('/');
        if (slash <= 0 || slash != text.lastIndexOf('/')) return null;
        String pkg = text.substring(0, slash);
        String activity = text.substring(slash + 1);
        if (!TileArtFiles.validPackage(pkg)) return null;
        if (activity.startsWith(".")) activity = pkg + activity;
        else if (activity.indexOf('.') < 0) activity = pkg + '.' + activity;
        if (!validActivity(activity)) return null;
        return new String[] {pkg, activity};
    }

    /** True for a bounded, dot-separated class name of letters, digits, {@code _} and {@code $}. */
    static boolean validActivity(String activity) {
        if (activity == null || activity.isEmpty() || activity.length() > MAX_COMPONENT)
            return false;
        if (activity.indexOf("..") >= 0) return false;
        if (activity.charAt(0) == '.' || activity.charAt(activity.length() - 1) == '.')
            return false;
        char first = activity.charAt(0);
        if (!((first >= 'a' && first <= 'z') || (first >= 'A' && first <= 'Z'))) return false;
        for (int i = 0; i < activity.length(); i++) {
            char c = activity.charAt(i);
            boolean ok =
                    (c >= 'a' && c <= 'z')
                            || (c >= 'A' && c <= 'Z')
                            || (c >= '0' && c <= '9')
                            || c == '_'
                            || c == '.'
                            || c == '$';
            if (!ok) return false;
        }
        return true;
    }

    /**
     * True for a bounded plain drawable resource name: a letter or underscore, then letters,
     * digits or underscores. No path separator, dot, {@code @} or whitespace can appear.
     */
    static boolean validDrawable(String name) {
        if (name == null || name.isEmpty() || name.length() > MAX_NAME) return false;
        char first = name.charAt(0);
        if (!((first >= 'a' && first <= 'z')
                || (first >= 'A' && first <= 'Z')
                || first == '_')) return false;
        for (int i = 1; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean ok =
                    (c >= 'a' && c <= 'z')
                            || (c >= 'A' && c <= 'Z')
                            || (c >= '0' && c <= '9')
                            || c == '_';
            if (!ok) return false;
        }
        return true;
    }
}
