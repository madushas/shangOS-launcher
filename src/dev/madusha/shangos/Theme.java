package dev.madusha.shangos;

/**
 * Colour tokens of the design (see docs/dev/DESIGN.md). Every colour a screen uses comes from here,
 * so the look can change in one place. {@code light} is true on a pale wallpaper (Daybreak by
 * day): text turns dark and glass turns white.
 *
 * <p>The look is tvOS-like: neutral grey-black and white, frosted glass over the wallpaper, a white
 * block for what has focus. There is no accent colour; green marks a switch that is on, and
 * nothing else is tinted.
 */
final class Theme {
    private Theme() {}

    /**
     * High contrast (Settings, Appearance): set once at start from the saved choice, like {@link
     * Metrics#apply}. It changes no layout and draws no new work: text keeps at least a strong
     * alpha, glass and panels turn near-opaque, and borders get brighter. The tokens below read it,
     * so every screen follows without knowing it exists.
     */
    private static boolean highContrast;

    static void contrast(boolean on) {
        highContrast = on;
    }

    static boolean highContrast() {
        return highContrast;
    }

    /** The lowest text/icon alpha high contrast allows: faint text is unreadable across a room. */
    static final int CONTRAST_TEXT = 0xE6;

    /** {@code color} with its alpha raised to at least {@code min} (a pure helper). */
    static int atLeast(int color, int min) {
        int alpha = color >>> 24;
        return alpha >= min ? color : (min << 24) | (color & 0xFFFFFF);
    }

    /** The dark ink: text on a pale wallpaper and on a white (focused) fill. A neutral near-black. */
    static final int INK = 0xFF1D1D1F;

    static final int WHITE = 0xFFFFFFFF;

    /** Pure black for the OLED / Midnight look's wallpaper and screen saver. */
    static final int BLACK = 0xFF000000;

    /**
     * A graphic's colour with the given alpha: ink on a pale wallpaper, white elsewhere. Text uses
     * {@link #text}, which high contrast strengthens; a track, meter, divider or arc keeps its
     * alpha here so it stays distinct from what it sits beside.
     */
    static int ink(boolean light, int alpha) {
        return (alpha << 24) | ((light ? INK : WHITE) & 0xFFFFFF);
    }

    /** Text or icon colour: {@link #ink}, raised to a legible alpha in high contrast. */
    static int text(boolean light, int alpha) {
        return highContrast ? atLeast(ink(light, alpha), CONTRAST_TEXT) : ink(light, alpha);
    }

    /** Text on an always-dark panel: {@link #white}, raised in high contrast. */
    static int textWhite(int alpha) {
        return highContrast ? atLeast(white(alpha), CONTRAST_TEXT) : white(alpha);
    }

    /** Secondary text on a focused (white or ink) row: dark ink, raised in high contrast. */
    static int textOnFocus(boolean light, int alpha) {
        int color = (alpha << 24) | (focusInk(light) & 0xFFFFFF);
        return highContrast ? atLeast(color, CONTRAST_TEXT) : color;
    }

    /** White or black at alpha (0..255), for text and washes on the always-dark panels. */
    static int white(int alpha) {
        return (alpha << 24) | 0xFFFFFF;
    }

    static int black(int alpha) {
        return alpha << 24;
    }

    /**
     * Frosted glass on the wallpaper (a card, the tab bar, a widget): the plain fill when frost is
     * off, {@link #veil} over the blurred picture when it is on, and {@link #line} as its edge.
     */
    static int glass(boolean light) {
        return glass(light, false);
    }

    /** {@code oled}: the dim near-black glass of the OLED / Midnight look. */
    static int glass(boolean light, boolean oled) {
        if (highContrast) return light ? 0xF7FFFFFF : oled ? 0xF2000000 : 0xF21C1C1E;
        if (oled) return 0x0CFFFFFF;
        // Smoked glass on a dark wallpaper: a deep charcoal tint, not a milky white veil.
        return light ? 0x8CFFFFFF : 0x9916171C;
    }

    static int veil(boolean light) {
        return veil(light, false);
    }

    static int veil(boolean light, boolean oled) {
        if (highContrast) return light ? 0x1AFFFFFF : 0x0AFFFFFF;
        if (oled) return 0x0AFFFFFF;
        return light ? 0x70FFFFFF : 0xB0101217;
    }

    /** The hairline at the edge of glass: one even line. */
    static int line(boolean light) {
        return line(light, false);
    }

    static int line(boolean light, boolean oled) {
        if (highContrast) return light ? 0x59000000 : 0x66FFFFFF;
        if (oled) return 0x14FFFFFF;
        return light ? 0x14000000 : 0x33FFFFFF;
    }

    /** A focused control: a white pill with dark text, dark with white text on a pale wallpaper. */
    static int focusFill(boolean light) {
        return light ? INK : 0xF5FFFFFF;
    }

    static int focusInk(boolean light) {
        return light ? WHITE : INK;
    }

    /** A control at rest on glass. */
    static int restFill(boolean light) {
        if (highContrast) return light ? 0xFFFFFFFF : 0x3DFFFFFF;
        return light ? 0xE6FFFFFF : 0x2EFFFFFF;
    }

    /**
     * The Content first hero's primary action: solid at rest (the one bright anchor beside the
     * picture), with focus adding lift and shadow rather than changing its fill.
     */
    static int primaryFill(boolean light) {
        return light ? 0xE6FFFFFF : 0xF2FFFFFF;
    }

    static int primaryInk(boolean light) {
        return light ? INK : INK;
    }

    /**
     * Dialogs, menus and editors are always dark, whatever the wallpaper, and nearly opaque (the
     * blurred picture shows only faintly through): the fill, its veil over frost, and its edge.
     */
    static final int PANEL = 0xF51C1C1E, PANEL_VEIL = 0xF01C1C1E, PANEL_LINE = 0x24FFFFFF;

    /** The same panels on the OLED / Midnight look: near-opaque pure black with a faint edge. */
    static final int OLED_PANEL = 0xFA000000, OLED_PANEL_VEIL = 0xF5000000, OLED_PANEL_LINE =
            0x1FFFFFFF;

    /** Full-screen overlays and surfaces on OLED / Midnight: near-opaque/pure black. */
    static final int OLED_FULL_PANEL = 0xFA000000, OLED_SURFACE = 0xFF0C0C0C;

    static int panel(boolean oled) {
        if (highContrast) return oled ? BLACK : 0xFF1C1C1E;
        return oled ? OLED_PANEL : PANEL;
    }

    static int panelVeil(boolean oled) {
        if (highContrast) return oled ? BLACK : 0xFF1C1C1E;
        return oled ? OLED_PANEL_VEIL : PANEL_VEIL;
    }

    static int panelLine(boolean oled) {
        if (highContrast) return 0x66FFFFFF;
        return oled ? OLED_PANEL_LINE : PANEL_LINE;
    }

    /** The first-run guide's flat backdrop (pure black on OLED / Midnight). */
    static int backdrop(boolean oled) {
        return oled ? BLACK : BACKDROP;
    }

    /** A card/surface on the flat guide or a content card fallback. */
    static int surface(boolean oled) {
        return oled ? OLED_SURFACE : SURFACE;
    }

    /** A full-screen overlay (Privacy, Licences, Search, folder, What's new). */
    static int fullPanel(boolean oled) {
        return oled ? OLED_FULL_PANEL : FULL_PANEL;
    }

    /** Dim behind a dialog; the deeper one of settings dialogs; the full-screen panels. */
    static final int SCRIM = 0xA6000000, SCRIM_DEEP = 0xB3000000, FULL_PANEL = 0xF20B0B0D;

    /** The shade behind Settings, and its lighter version on a pale wallpaper. */
    static final int SHADE = 0x80000000, SHADE_LIGHT = 0x73F2F2F5;

    /** Movie night's static veil over the launcher; the top bar hides at the same time. */
    static final int MOVIE_VEIL = 0xA6000000;

    /** The widget board's page dots, bright for the current page. */
    static final int DOT_ON = 0xE6FFFFFF, DOT_OFF = 0x47FFFFFF;
    static final int DOT_ON_LIGHT = 0xD91D1D1F, DOT_OFF_LIGHT = 0x401D1D1F;

    /** A widget card's fill and hairline on a dark or pale wallpaper. */
    static int widgetFill(boolean light) {
        return widgetFill(light, false);
    }

    static int widgetFill(boolean light, boolean oled) {
        if (highContrast) return light ? 0xFFFFFFFF : oled ? 0xF2000000 : 0xF21C1C1E;
        if (oled) return 0x0CFFFFFF;
        return light ? 0xF2FFFFFF : 0xB81A1C21;
    }

    static int widgetLine(boolean light) {
        return widgetLine(light, false);
    }

    static int widgetLine(boolean light, boolean oled) {
        if (highContrast) return light ? 0x66000000 : 0xE6FFFFFF;
        if (oled) return 0x99FFFFFF;
        return light ? 0x33000000 : 0x80FFFFFF;
    }

    /** A tile stack's back disc; the amber status warning; the sun and moon illustrations. */
    static final int CHIP = 0xFF2C2C2E, WARNING = 0xFFFFB84D;
    static final int SUN = 0xFFFFC857, MOON = 0xFFF2EEDD;

    /** The first-run guide: its flat backdrop and the card the choices sit on (opaque). */
    static final int BACKDROP = 0xFF111113, SURFACE = 0xFF1C1C1E;

    /** A focused row inside a dark panel; a resting row; text on the focused one. */
    static final int PANEL_FOCUS = 0xFAFFFFFF, PANEL_ROW = 0x14FFFFFF, PANEL_FOCUS_INK = INK;

    /** The second line of text on a row, on a dark panel and on a focused (white) one. */
    static final int DETAIL = 0xB3FFFFFF, DETAIL_ON_FOCUS = 0xFF5E5E63;

    /**
     * A row's second line: the usual dim white (dark grey on the focused white row), but in high
     * contrast fully legible on both.
     */
    static int detail(boolean onFocus, boolean light) {
        if (highContrast) return onFocus ? focusInk(light) : ink(light, 0xFF);
        return onFocus ? DETAIL_ON_FOCUS : DETAIL;
    }

    /** The main button of a guide step: brighter glass than the others (which are {@link #PANEL_ROW}). */
    static final int BUTTON_MAIN = 0x3DFFFFFF;

    /** A switch that is on; off on a dark panel, and off on a focused (white) row. */
    static final int ON = 0xFF34C759, OFF = 0x33FFFFFF, OFF_ON_FOCUS = 0x2E1D1D1F;

    /** The knob of a switch, and the blue of an input widget's toggle. */
    static final int KNOB = WHITE, BLUE = 0xFF0A84FF;

    /** A switch that is off on the focused (white) row: faint as usual, clear in high contrast. */
    static int offOnFocus() {
        return highContrast ? 0x661D1D1F : OFF_ON_FOCUS;
    }
}
