package dev.madusha.shangos;

/**
 * The tile whose focus is remembered when a page is built: Home and the Apps tab share one, so
 * coming back from either lands on the same app. A Home folder tile is remembered by its {@code
 * f:id} key; an app by its package name. The grid below Home keeps a copy of its own.
 */
final class Selection {
    String key;

    Selection(String key) {
        this.key = key;
    }

    /** The selected app's package, or null when a folder tile is selected. */
    String pkg() {
        return key == null || key.startsWith("f:") ? null : key;
    }

    /** Home starts on the first pinned app again. */
    void reset() {
        key = AppOrder.PINNED[0];
    }
}
