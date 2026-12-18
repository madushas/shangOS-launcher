package dev.madusha.shangos;

/**
 * Every Home widget, in its default order: its stable id, words, glyph, width and what it needs to
 * be offered. Pure, so the list is unit tested; {@link WidgetBoard} builds the views and decides
 * the Inputs widget's dynamic width.
 */
final class WidgetCatalog {
    private WidgetCatalog() {}

    static final class Spec {
        final String id, title, glyph, about;
        final float width;
        final boolean growable, needsInputs, needsNetwork;

        Spec(
                String id,
                String title,
                String glyph,
                String about,
                float width,
                boolean growable,
                boolean needsInputs,
                boolean needsNetwork) {
            this.id = id;
            this.title = title;
            this.glyph = glyph;
            this.about = about;
            this.width = width;
            this.growable = growable;
            this.needsInputs = needsInputs;
            this.needsNetwork = needsNetwork;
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
                "Up Next",
                "tv",
                "Pick up shows and videos where you left off, and your recent apps.",
                560,
                false,
                false,
                false),
        new Spec(
                "weather",
                "Weather",
                "partly",
                "Off until you turn it on. Contacts open-meteo.com when on.",
                288,
                false,
                false,
                true),
        new Spec(
                "inputs",
                "Inputs",
                "hdmi",
                "Your HDMI devices and live TV: switch to a console or a set-top box in one press.",
                424,
                false,
                true,
                false),
        new Spec(
                "control",
                "Control",
                "gear",
                "Wi-Fi, picture and sound, accessories and settings in one place.",
                424,
                false,
                false,
                false),
        new Spec(
                "music",
                "Now Playing",
                "note",
                "What's playing on this TV, with play, pause and skip.",
                424,
                false,
                false,
                false),
        new Spec(
                "sunmoon",
                "Sun and Moon",
                "partly",
                "Where the sun is between today's sunrise and sunset, and the moon's phase.",
                300,
                true,
                false,
                false),
        new Spec(
                "glance",
                "System",
                "gear",
                "How the network is, and how full the storage and memory are.",
                300,
                true,
                false,
                false),
    };

    static Spec of(String id) {
        for (Spec s : ALL) if (s.id.equals(id)) return s;
        return null;
    }

    static String title(String id) {
        Spec s = of(id);
        return s != null ? s.title : "Control";
    }

    static String glyph(String id) {
        Spec s = of(id);
        return s != null ? s.glyph : "gear";
    }

    static String about(String id) {
        Spec s = of(id);
        return s != null ? s.about : "";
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

    static boolean available(String id, boolean inputs, boolean network) {
        Spec s = of(id);
        return s != null && s.available(inputs, network);
    }
}
