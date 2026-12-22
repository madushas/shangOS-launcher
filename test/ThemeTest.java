package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ThemeTest {
    /** The colour {@code top} (ARGB) shows as over the opaque colour {@code under}, as RGB. */
    private static int over(int top, int under) {
        int a = top >>> 24;
        int r = ((top >> 16 & 255) * a + (under >> 16 & 255) * (255 - a)) / 255;
        int g = ((top >> 8 & 255) * a + (under >> 8 & 255) * (255 - a)) / 255;
        int b = ((top & 255) * a + (under & 255) * (255 - a)) / 255;
        return r << 16 | g << 8 | b;
    }

    private static double channel(int v) {
        double c = v / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static double luminance(int rgb) {
        return 0.2126 * channel(rgb >> 16 & 255)
                + 0.7152 * channel(rgb >> 8 & 255)
                + 0.0722 * channel(rgb & 255);
    }

    /** WCAG contrast ratio of two opaque colours. */
    private static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static final int WHITE = Theme.WHITE & 0xFFFFFF, INK = Theme.INK & 0xFFFFFF;

    @Test
    public void inkOnAFocusedWhiteRowIsReadable() {
        int fill = over(Theme.PANEL_FOCUS, 0x000000);
        assertTrue(contrast(Theme.PANEL_FOCUS_INK & 0xFFFFFF, fill) >= 12);
        assertTrue(contrast(Theme.DETAIL_ON_FOCUS & 0xFFFFFF, fill) >= 4.5);
    }

    @Test
    public void whiteTextOnADarkPanelIsReadable() {
        int panel = over(Theme.PANEL, 0x000000);
        assertTrue(contrast(WHITE, panel) >= 12);
        assertTrue(contrast(over(Theme.DETAIL, panel), panel) >= 7);
    }

    @Test
    public void whiteTextOnTheGuidesSurfacesIsReadable() {
        assertTrue(contrast(WHITE, Theme.BACKDROP & 0xFFFFFF) >= 12);
        assertTrue(contrast(WHITE, Theme.SURFACE & 0xFFFFFF) >= 12);
        assertTrue(contrast(over(Theme.DETAIL, Theme.SURFACE), Theme.SURFACE & 0xFFFFFF) >= 7);
        assertEquals(0xFF, Theme.BACKDROP >>> 24);
        assertEquals(0xFF, Theme.SURFACE >>> 24);
    }

    @Test
    public void aFocusedControlReadsOnBothKindsOfWallpaper() {
        assertTrue(contrast(Theme.focusInk(true) & 0xFFFFFF, Theme.focusFill(true) & 0xFFFFFF) >= 12);
        assertTrue(contrast(Theme.focusInk(false) & 0xFFFFFF, over(Theme.focusFill(false), 0)) >= 12);
    }

    @Test
    public void theHeroPrimaryActionReadsOnBothKindsOfWallpaperAndChangesOnFocus() {
        assertTrue(
                contrast(
                                Theme.primaryInk(true) & 0xFFFFFF,
                                over(Theme.primaryFill(true), 0))
                        >= 12);
        assertTrue(
                contrast(
                                Theme.primaryInk(false) & 0xFFFFFF,
                                over(Theme.primaryFill(false), 0))
                        >= 12);
        // On a pale wallpaper the focused fill is ink (dark block, white text), distinct from rest.
        assertTrue(Theme.primaryFill(true) != Theme.focusFill(true));
    }

    @Test
    public void aPanelIsNearlyOpaque() {
        // Menus and dialogs were see-through enough to read badly over a busy wallpaper.
        assertTrue((Theme.PANEL >>> 24) >= 0xF0);
        assertTrue((Theme.PANEL_VEIL >>> 24) >= 0xF0);
    }

    @Test
    public void movieNightVeilIsAStaticDarkWash() {
        assertEquals(0xA6, Theme.MOVIE_VEIL >>> 24);
        assertEquals(0, Theme.MOVIE_VEIL & 0xFFFFFF);
        assertTrue(luminance(over(Theme.MOVIE_VEIL, 0xFFFFFF)) < luminance(0xFFFFFF));
    }

    @Test
    public void inkIsDarkOpaqueAndNeutral() {
        assertEquals(0xFF, Theme.INK >>> 24);
        assertTrue(luminance(INK) < 0.02);
        assertEquals(Theme.INK >> 16 & 255, Theme.INK >> 8 & 255);
    }

    @Test
    public void inkTakesItsAlphaAndTurnsDarkOnAPaleWallpaper() {
        assertEquals(0x80FFFFFF, Theme.ink(false, 0x80));
        assertEquals(0x801D1D1F, Theme.ink(true, 0x80));
    }

    @Test
    public void aSwitchIsGreenWhenOnAndFaintWhenOff() {
        assertTrue((Theme.ON >> 8 & 255) > (Theme.ON >> 16 & 255));
        assertTrue((Theme.ON >> 8 & 255) > (Theme.ON & 255));
        assertTrue((Theme.OFF >>> 24) < 0x80);
    }

    @Test
    public void theKnobCanBeSeenOnEveryTrack() {
        int panel = over(Theme.PANEL, 0x000000);
        assertTrue(contrast(Theme.KNOB & 0xFFFFFF, Theme.ON & 0xFFFFFF) >= 2);
        assertTrue(contrast(Theme.KNOB & 0xFFFFFF, over(Theme.OFF, panel)) >= 4.5);
    }

    /** The surfaces are neutral greys: no blue or violet cast (that look was dropped in 0.8.1). */
    @Test
    public void surfacesAreNeutralNotBlueOrViolet() {
        int[] tones = {Theme.INK, Theme.PANEL, Theme.SURFACE, Theme.BACKDROP};
        for (int c : tones) {
            int r = c >> 16 & 255, b = c & 255;
            assertTrue("blue cast in " + Integer.toHexString(c), b - r <= 4);
        }
    }

    @Test
    public void aTileAndAGlassSurfaceShareOneRadiusAndAControlIsSquarer() {
        assertEquals(Metrics.RADIUS, Metrics.CARD, 0f);
        assertTrue(Metrics.CONTROL < Metrics.CARD);
    }

    @Test
    public void highContrastStrengthensTextAndBordersButNotGraphics() {
        int track = Theme.ink(false, 0x33), divider = Theme.ink(false, 0x1F);
        int edge = Theme.line(false);
        try {
            Theme.contrast(true);
            assertTrue(Theme.highContrast());
            // Text and icons are raised to a legible alpha ...
            assertEquals(0xE6FFFFFF, Theme.text(false, 0x33));
            assertEquals(0xE6FFFFFF, Theme.textWhite(0x33));
            assertEquals(0xE6FFFFFF, Theme.text(false, 0x80));
            // ... but a switch track, progress track, divider or arc keeps its own alpha, so the
            // white knob and the progress fill stay distinct from it.
            assertEquals(track, Theme.ink(false, 0x33));
            assertEquals(divider, Theme.ink(false, 0x1F));
            assertTrue((Theme.KNOB >>> 24) > (Theme.ink(false, 0x33) >>> 24));
            // Borders and panels do get stronger.
            assertTrue((Theme.line(false) >>> 24) > (edge >>> 24));
            assertEquals(0xFF, Theme.panel(false) >>> 24);
            assertEquals(0xFF, Theme.panel(true) >>> 24);
            assertTrue((Theme.glass(false) >>> 24) >= 0xF0);
            assertTrue((Theme.widgetLine(false) >>> 24) >= 0xE0);
            assertTrue(Theme.detail(false, false) != Theme.DETAIL);
            assertTrue(Theme.offOnFocus() != 0x2E1D1D1F);
        } finally {
            Theme.contrast(false);
        }
        assertEquals(track, Theme.ink(false, 0x33)); // back to the usual tokens
        assertEquals(edge, Theme.line(false));
        assertFalse(Theme.highContrast());
    }

    @Test
    public void atLeastOnlyRaisesAlpha() {
        assertEquals(0xE6FFFFFF, Theme.atLeast(0xE6FFFFFF, 0xE6));
        assertEquals(0xE6FFFFFF, Theme.atLeast(0x40FFFFFF, 0xE6));
        assertEquals(0xFF1D1D1F, Theme.atLeast(Theme.INK, 0xE6));
    }

    @Test
    public void oledBlackIsPureBlackAndItsGlassIsDimmerThanTheDarkLook() {
        assertEquals(0xFF000000, Theme.BLACK);
        assertEquals(0, Theme.BLACK & 0xFFFFFF);
        assertTrue(contrast(WHITE, Theme.BLACK & 0xFFFFFF) >= 20);
        assertTrue((Theme.glass(false, true) >>> 24) < (Theme.glass(false, false) >>> 24));
        assertTrue((Theme.veil(false, true) >>> 24) < (Theme.veil(false, false) >>> 24));
        assertTrue((Theme.line(false, true) >>> 24) < (Theme.line(false, false) >>> 24));
        assertTrue(
                luminance(over(Theme.glass(false, true), 0))
                        < luminance(over(Theme.glass(false, false), 0)));
        assertTrue(
                luminance(over(Theme.veil(false, true), 0))
                        < luminance(over(Theme.veil(false, false), 0)));
        assertTrue(
                luminance(over(Theme.widgetFill(false, true), 0))
                        < luminance(over(Theme.widgetFill(false, false), 0)));
        assertEquals(Theme.OLED_PANEL, Theme.panel(true));
        assertEquals(0xFA, Theme.OLED_PANEL >>> 24);
        assertTrue((Theme.OLED_PANEL & 0xFFFFFF) == 0);
        assertTrue((Theme.OLED_PANEL_VEIL >>> 24) >= 0xF0);
    }

    @Test
    public void oledPanelsFullScreensBackdropsAndSurfacesAreNearBlackAndReadable() {
        assertEquals(Theme.BACKDROP, Theme.backdrop(false));
        assertEquals(Theme.BLACK, Theme.backdrop(true));
        assertEquals(Theme.SURFACE, Theme.surface(false));
        assertEquals(Theme.FULL_PANEL, Theme.fullPanel(false));
        assertTrue(luminance(Theme.surface(true) & 0xFFFFFF) < luminance(Theme.SURFACE & 0xFFFFFF));
        assertTrue((Theme.fullPanel(true) >>> 24) >= 0xF0);
        assertTrue((Theme.fullPanel(true) & 0xFFFFFF) == 0);
        int full = over(Theme.fullPanel(true), Theme.BLACK & 0xFFFFFF);
        assertTrue(contrast(WHITE, full) >= 12);
        assertTrue(contrast(over(Theme.DETAIL, full), full) >= 7);
        int surface = Theme.surface(true) & 0xFFFFFF;
        assertTrue(contrast(WHITE, surface) >= 12);
        assertTrue(contrast(over(Theme.DETAIL, surface), surface) >= 7);
    }

    @Test
    public void whiteAndDetailTextReadOnOledSurfaces() {
        int black = Theme.BLACK & 0xFFFFFF;
        int glass = over(Theme.glass(false, true), black);
        int panel = over(Theme.panel(true), black);
        assertTrue(contrast(WHITE, glass) >= 12);
        assertTrue(contrast(over(Theme.ink(false, 0xFF), glass), glass) >= 12);
        assertTrue(contrast(over(Theme.ink(false, 0xCC), glass), glass) >= 7);
        assertTrue(contrast(over(Theme.ink(false, 0xB3), glass), glass) >= 4.5);
        assertTrue(contrast(WHITE, panel) >= 12);
        assertTrue(contrast(over(Theme.DETAIL, panel), panel) >= 7);
        assertTrue(contrast(Theme.focusInk(false) & 0xFFFFFF, over(Theme.focusFill(false), 0)) >= 12);
        assertTrue(contrast(Theme.primaryInk(false) & 0xFFFFFF, over(Theme.primaryFill(false), 0)) >= 12);
    }
}
