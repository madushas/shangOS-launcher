package dev.madusha.shangos;

/**
 * Pure ownership/context decision for asynchronous release-notes callbacks (What's new), kept out
 * of Android code so every stale-callback case is unit tested.
 */
final class NoticeGate {
    private NoticeGate() {}

    /**
     * True when a notice requested from Settings may still open: the Activity is alive and the
     * overlay that asked for it (About) is still the current overlay. A closed or replaced overlay
     * means the user moved on, so the callback must be dropped.
     */
    static boolean allowFromSettings(boolean destroyed, boolean ownerCurrent) {
        return !destroyed && ownerCurrent;
    }

    /**
     * True when the automatic update notice may open now: the Activity is alive, Home is still
     * the page, first-run setup is not auto-showing and no overlay has opened in the meantime.
     */
    static boolean allowAutomatic(
            boolean destroyed, boolean onHome, boolean setupAutoShowing, boolean overlayOpen) {
        return !destroyed && onHome && !setupAutoShowing && !overlayOpen;
    }

    /** Automatic callback check against an eligibility lambda evaluated at show time. */
    static boolean allowAutomaticNow(boolean destroyed, boolean contextStillEligible) {
        return !destroyed && contextStillEligible;
    }
}
