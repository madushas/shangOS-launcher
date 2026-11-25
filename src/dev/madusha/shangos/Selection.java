package dev.madusha.shangos;

/**
 * The app whose tile gets the focus when a page is built: Home and the Apps tab share one, so
 * coming back from either lands on the same app. The grid below Home keeps a copy of its own.
 */
final class Selection {
    String pkg;

    Selection(String pkg) {
        this.pkg = pkg;
    }

    /** Home starts on the first pinned app again. */
    void reset() {
        pkg = AppOrder.PINNED[0];
    }
}
