package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

public class OverlayFocusTest {
    @Test
    public void hiddenOrDetachedReturnTargetCannotBeRestored() {
        assertTrue(OverlayFocus.canRestore(true, true));
        assertFalse(OverlayFocus.canRestore(true, false));
        assertFalse(OverlayFocus.canRestore(false, true));
        assertFalse(OverlayFocus.canRestore(false, false));
    }

    @Test
    public void fallbackOnlyWhenNoOverlayOpenedAndNeitherReturnNorFocusIsSafe() {
        // Movie-night hidden opener: attached but not shown -> not restored, focus stranded.
        assertTrue(OverlayFocus.needsFallback(false, false, false));
        // Normal Back restored the opener tile/row.
        assertFalse(OverlayFocus.needsFallback(false, true, false));
        // A safe focused view already exists (or another overlay took focus).
        assertFalse(OverlayFocus.needsFallback(false, false, true));
        // A new overlay opened while the close post was pending: never steal its focus.
        assertFalse(OverlayFocus.needsFallback(true, false, false));
        assertFalse(OverlayFocus.needsFallback(true, true, true));
    }
}
