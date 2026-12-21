package dev.madusha.shangos;

/**
 * The two ways Home can be arranged, as the user picks them (first-run guide, Settings,
 * Appearance): <b>Widgets first</b>, the original Home (greeting, widget board, one row of apps),
 * and <b>Content first</b> (what you were watching fills the screen, with your apps and Continue
 * watching under it). Pure, so unit tested; {@link Prefs#homeStyle} stores the key. The labels and
 * about text live in string resources.
 */
final class HomeStyle {
    private HomeStyle() {}

    static final String WIDGETS = "widgets", CONTENT = "content";

    private static final String[] KEYS = {WIDGETS, CONTENT};

    /** A saved key as one of the two styles; anything else is the original Home. */
    static String normalize(String key) {
        return CONTENT.equals(key) ? CONTENT : WIDGETS;
    }

    static boolean content(String key) {
        return CONTENT.equals(key);
    }

    /**
     * The position of {@code key} in the two styles: 0 for Widgets first, 1 for Content first.
     */
    static int index(String key) {
        return content(key) ? 1 : 0;
    }

    /** The key at {@code index}; an index out of range is Widgets first. */
    static String key(int index) {
        return index == 1 ? KEYS[1] : KEYS[0];
    }

    /** The number of choices, one key per index. */
    static int count() {
        return KEYS.length;
    }
}
