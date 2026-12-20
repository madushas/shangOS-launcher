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
    static final float TAB_TEXT = 14, CLOCK_TEXT = 13.5f, POWER = 26, ICON_GAP = 6;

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

    /** Where the bar ends; pages keep their hero below this. */
    static float bottom() {
        return TOP + BAR_H;
    }
}
