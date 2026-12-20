package dev.madusha.shangos;

/**
 * The corner-shape presets for app tiles, pure so unit tested. Every tile radius is computed from
 * a base design-unit radius (for example {@link Metrics#RADIUS} or {@link
 * Metrics#CONTENT_RADIUS}) with the preset's factor, rounded to a whole unit and never wider than
 * half the shorter side of the surface it is drawn on.
 *
 * <p>{@link #STANDARD} has a factor of 1, so it keeps the original geometry exactly. {@link #SOFT}
 * is a little rounder and {@link #SQUIRCLE} rounds further with a continuous-corner look; the
 * factors stay inside the smallest tile's half-height so no preset turns a tile into a pill.
 */
enum TileShape {
    SOFT("soft", "Soft", 1.25f),
    STANDARD("standard", "Standard", 1f),
    SQUIRCLE("squircle", "Squircle", 1.375f);

    final String id, label;
    final float factor;

    TileShape(String id, String label, float factor) {
        this.id = id;
        this.label = label;
        this.factor = factor;
    }

    private static final String[] KEYS = {SOFT.id, STANDARD.id, SQUIRCLE.id};
    private static final String[] LABELS = {SOFT.label, STANDARD.label, SQUIRCLE.label};

    /** The shape new grids and tiles use; set from Prefs at startup and when the setting changes. */
    private static TileShape current = STANDARD;

    /** A saved id as its stable id; anything unknown falls back to Standard. */
    static String normalize(String id) {
        for (TileShape shape : values()) if (shape.id.equals(id)) return shape.id;
        return STANDARD.id;
    }

    /** The preset for a saved id; anything unknown is Standard. */
    static TileShape from(String id) {
        for (TileShape shape : values()) if (shape.id.equals(normalize(id))) return shape;
        return STANDARD;
    }

    /** Applies a saved id as the current shape (pure static state, reset by the same call). */
    static void apply(String id) {
        current = from(id);
    }

    static TileShape current() {
        return current;
    }

    /** Corner radius in design units for an unshaped base radius, rounded to a whole unit. */
    int radius(int baseRadius) {
        if (baseRadius <= 0) return 0;
        return Math.round(baseRadius * factor);
    }

    float radius(float baseRadius) {
        if (baseRadius <= 0) return 0;
        return Math.round(baseRadius * factor);
    }

    /**
     * The shaped radius, clamped so it never exceeds half of {@code minDimension} (the shorter
     * side of the tile or control it will be drawn on).
     */
    float radius(float baseRadius, float minDimension) {
        float r = radius(baseRadius);
        if (minDimension > 0) r = Math.min(r, minDimension / 2f);
        return Math.max(0, r);
    }

    /** The position of {@code id} in {@link #labels()}. */
    static int index(String id) {
        String normalized = normalize(id);
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(normalized)) return i;
        return 1;
    }

    /** The stable id at {@code index} of {@link #labels()}; out of range is Standard. */
    static String key(int index) {
        return index >= 0 && index < KEYS.length ? KEYS[index] : STANDARD.id;
    }

    static String label(String id) {
        return from(id).label;
    }

    /** The labels for the Tile shape menu, in the order of {@link #key(int)}. */
    static String[] labels() {
        return LABELS.clone();
    }
}
