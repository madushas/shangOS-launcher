package dev.madusha.shangos;

/**
 * Every Home widget, in its default order: its stable id, words, glyph, width and what it needs to
 * be offered. Pure, so the list is unit tested; {@link WidgetBoard} builds the views and decides
 * the Inputs widget's dynamic width.
 */
import dev.madusha.shangos.BoardPacker.Size;

final class WidgetCatalog {
    private WidgetCatalog() {}

    static final class Spec {
        final String id, titleKey, glyph, aboutKey;
        final float width;
        final boolean growable, needsInputs, needsNetwork;
        final Size size;

        Spec(
                String id,
                String titleKey,
                String glyph,
                String aboutKey,
                float width,
                boolean growable,
                boolean needsInputs,
                boolean needsNetwork,
                Size size) {
            this.id = id;
            this.titleKey = titleKey;
            this.glyph = glyph;
            this.aboutKey = aboutKey;
            this.width = width;
            this.growable = growable;
            this.needsInputs = needsInputs;
            this.needsNetwork = needsNetwork;
            this.size = size;
        }

        boolean available(boolean inputs, boolean network) {
            return (!needsInputs || inputs) && (!needsNetwork || network);
        }
    }

    /** The widget ids, in default order. */
    static final String[] IDS = {
        "upnext", "weather", "inputs", "control", "music", "sunmoon", "glance"
    };

    private static final Spec[] ALL = {
        new Spec(
                "upnext",
                "widget_title_upnext",
                "tv",
                "widget_about_upnext",
                560,
                false,
                false,
                false,
                Size.L),
        new Spec(
                "weather",
                "widget_title_weather",
                "partly",
                "widget_about_weather",
                288,
                false,
                false,
                true,
                Size.S),
        new Spec(
                "inputs",
                "widget_title_inputs",
                "hdmi",
                "widget_about_inputs",
                424,
                false,
                true,
                false,
                Size.S),
        new Spec(
                "control",
                "widget_title_control",
                "gear",
                "widget_about_control",
                424,
                false,
                false,
                false,
                Size.S),
        new Spec(
                "music",
                "widget_title_music",
                "note",
                "widget_about_music",
                424,
                false,
                false,
                false,
                Size.S),
        new Spec(
                "sunmoon",
                "widget_title_sunmoon",
                "partly",
                "widget_about_sunmoon",
                300,
                true,
                false,
                false,
                Size.S),
        new Spec(
                "glance",
                "widget_title_glance",
                "gear",
                "widget_about_glance",
                300,
                true,
                false,
                false,
                Size.S),
    };

    static Spec of(String id) {
        for (Spec s : ALL) if (s.id.equals(id)) return s;
        return null;
    }

    static String title(Words words, String id) {
        Spec s = of(id);
        return words.stringName(s != null ? s.titleKey : "widget_title_control");
    }

    static String glyph(String id) {
        Spec s = of(id);
        return s != null ? s.glyph : "gear";
    }

    static String about(Words words, String id) {
        Spec s = of(id);
        return s != null ? words.stringName(s.aboutKey) : "";
    }

    /** The card width before the page's spare width is shared (see {@link CardFit}). */
    static float width(String id) {
        Spec s = of(id);
        return s != null ? s.width : 424;
    }

    static boolean growable(String id) {
        Spec s = of(id);
        return s != null && s.growable;
    }

    static Size size(String id) {
        Spec s = of(id);
        return s != null ? s.size : Size.S;
    }

    static boolean available(String id, boolean inputs, boolean network) {
        Spec s = of(id);
        return s != null && s.available(inputs, network);
    }
}
