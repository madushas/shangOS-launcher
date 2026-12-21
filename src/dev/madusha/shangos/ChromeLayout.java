package dev.madusha.shangos;

/**
 * The responsive metrics of the persistent top chrome (tabs, clock, status and power): design units,
 * so they follow the screen density and display-size text scale, with full-pill radii that stay
 * concentric at every size. Pure, so the clearance over the page is unit tested.
 */
final class ChromeLayout {
    private ChromeLayout() {}

    /** Top inset, bar height, tab height and status capsule height. */
    static final float TOP = 18, BAR_H = 40, TAB_H = 32, CAPSULE_H = 40;

    /** Horizontal padding inside the tab bar and beside the right-hand capsule. */
    static final float BAR_PAD = 4, TAB_PAD_X = 16, CAPSULE_PAD_L = 12, CAPSULE_PAD_R = 8;

    /** Type sizes and controls inside the bar. */
    static final float TAB_TEXT = 14,
            CLOCK_TEXT = 13.5f,
            POWER = 26,
            PROFILE = 26,
            PROFILE_TEXT = 12.5f,
            QUICK_PANEL = 26,
            QUICK_GLYPH = 18,
            ICON_GAP = 6;

    /**
     * The fixed width of the right capsule excluding the chip's own width: padding, status icons,
     * clock, profile button, the quick-panel button, power and all their gaps (including the chip's
     * right gap). The profile button counts even when it is hidden, so the worst-case layout keeps
     * the chip clear of the tab bar and the capsule off the screen edge.
     */
    static float capsuleFixedWidth(float statusWidth, float clockWidth) {
        return CAPSULE_PAD_L
                + CAPSULE_PAD_R
                + ICON_GAP
                + statusWidth
                + ICON_GAP
                + clockWidth
                + ICON_GAP
                + PROFILE
                + ICON_GAP
                + QUICK_PANEL
                + ICON_GAP
                + 4
                + POWER;
    }

    /**
     * The compact Now Playing chip inside the right capsule: height, type, glyphs, transport
     * buttons, padding, gaps, width limit and the clear space it keeps from the tab bar.
     */
    static final float CHIP_H = 28,
            CHIP_TEXT = 12.5f,
            CHIP_GLYPH = 15,
            CHIP_CONTROL = 24,
            CHIP_PAD_X = 8,
            CHIP_GAP = 4,
            CHIP_TITLE_MIN = 36,
            CHIP_MAX = 180,
            CHIP_CLEARANCE = 16;

    /** Full pills: the bar, the selected tab and the status capsule all share the height/2 rule. */
    static float barRadius() {
        return BAR_H / 2f;
    }

    static float tabRadius() {
        return TAB_H / 2f;
    }

    static float capsuleRadius() {
        return CAPSULE_H / 2f;
    }

    static float chipRadius() {
        return CHIP_H / 2f;
    }

    /**
     * The width the chip may take on the top row: what is left between the end of the tab bar and
     * the rest of the capsule, keeping {@link #CHIP_CLEARANCE} clear, and never more than
     * {@link #CHIP_MAX}. Zero when the row has no room for it.
     */
    static float chipMaxWidth(
            float screenWidth, float tabBarEnd, float capsuleFixed, float rightInset) {
        float room = screenWidth - tabBarEnd - capsuleFixed - rightInset - CHIP_CLEARANCE;
        return Math.max(0, Math.min(CHIP_MAX, room));
    }

    /**
     * The narrowest the chip may be with a readable title stub and whichever transports are shown:
     * the padding, glyph, gap and title minimum, plus each transport control and its gap.
     */
    static float chipMinWidth(boolean previous, boolean next) {
        float width = CHIP_PAD_X * 2 + CHIP_GLYPH + CHIP_GAP + CHIP_TITLE_MIN;
        if (previous) width += CHIP_CONTROL + CHIP_GAP;
        if (next) width += CHIP_CONTROL + CHIP_GAP;
        return width;
    }

    /** True when the width left for the chip meets {@link #chipMinWidth} for its controls. */
    static boolean chipFits(float maxWidth, boolean previous, boolean next) {
        return maxWidth >= chipMinWidth(previous, next);
    }

    /** Where the bar ends; pages keep their hero below this. */
    static float bottom() {
        return TOP + BAR_H;
    }
}
