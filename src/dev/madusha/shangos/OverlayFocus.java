package dev.madusha.shangos;

/**
 * Pure focus-restore decisions for {@link Overlays}: a saved return view may take focus only when
 * it is attached and shown (Movie night hides the top bar with GONE), and when that restore fails
 * with no overlay open and no safe focused view the overlay host must focus a fallback target
 * (Home/page focus). Unit tested.
 */
final class OverlayFocus {
    private OverlayFocus() {}

    static boolean canRestore(boolean attached, boolean shown) {
        return attached && shown;
    }

    static boolean needsFallback(boolean overlayOpen, boolean returnRestored, boolean focusedSafe) {
        return !overlayOpen && !returnRestored && !focusedSafe;
    }
}
