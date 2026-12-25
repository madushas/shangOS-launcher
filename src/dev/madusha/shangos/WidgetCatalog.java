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
        "upnext", "music", "clock", "control", "weather", "inputs"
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
                "clock",
                "widget_title_clock",
                "sun",
                "widget_about_clock",
                424,
                false,
                false,
                false,
                Size.S),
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
                Size.W),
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
                Size.W),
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

    /** The sizes a person can pick. Up Next and Inputs have one that works. */
    static Size[] sizes(String id) {
        if ("upnext".equals(id)) return new Size[] {Size.L};
        if ("inputs".equals(id)) return new Size[] {Size.W};
        if ("music".equals(id)) return new Size[] {Size.S, Size.W, Size.L};
        return new Size[] {Size.S, Size.W};
    }

    /** The stored size of {@code id} in "id:S,id:W", or null when none is valid. */
    static Size chosen(String stored, String id) {
        for (String part : stored.split(",")) {
            String[] kv = part.split(":");
            if (kv.length != 2 || !kv[0].equals(id)) continue;
            for (Size size : sizes(id)) if (size.name().equals(kv[1])) return size;
        }
        return null;
    }

    /** {@code stored} with {@code id} set to {@code size}. */
    static String withSize(String stored, String id, Size size) {
        StringBuilder out = new StringBuilder();
        for (String part : stored.split(","))
            if (!part.isEmpty() && !part.startsWith(id + ":")) out.append(part).append(',');
        return out.append(id).append(':').append(size.name()).toString();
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
