package dev.madusha.shangos;

/**
 * The saved look of the launcher: {@link #ORIGINAL} keeps the wallpaper and glass as they were,
 * and {@link #OLED} ("OLED / Midnight") draws a pure black background without a photo, dims glass
 * and cards and makes the screen saver pure black. Pure, so unit tested; {@link Prefs#look} stores
 * the stable id.
 */
enum LookPreset {
    ORIGINAL("original", "Original"),
    OLED("oled", "OLED / Midnight");

    final String id, label;

    LookPreset(String id, String label) {
        this.id = id;
        this.label = label;
    }

    private static final String[] KEYS = {ORIGINAL.id, OLED.id};
    private static final String[] LABELS = {ORIGINAL.label, OLED.label};

    /** A saved id as its stable id; anything unknown falls back to the original look. */
    static String normalize(String id) {
        return OLED.id.equals(id) ? OLED.id : ORIGINAL.id;
    }

    /** The preset for a saved id; anything unknown is the original look. */
    static LookPreset from(String id) {
        return OLED.id.equals(normalize(id)) ? OLED : ORIGINAL;
    }

    boolean isOled() {
        return this == OLED;
    }

    /** The position of {@code id} in {@link #labels()}. */
    static int index(String id) {
        return OLED.id.equals(normalize(id)) ? 1 : 0;
    }

    /** The stable id at {@code index} of {@link #labels()}. */
    static String key(int index) {
        return index == 1 ? KEYS[1] : KEYS[0];
    }

    static String label(String id) {
        return from(id).label;
    }

    /** The labels for the Look menu, in the order of {@link #key(int)}. */
    static String[] labels() {
        return LABELS.clone();
    }
}
