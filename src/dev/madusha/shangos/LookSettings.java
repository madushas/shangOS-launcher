package dev.madusha.shangos;

import java.util.function.Consumer;

/**
 * Settings, Appearance: the look preset (Original or OLED / Midnight) and the app tile corner shape
 * (Soft, Standard or Squircle). Choosing one saves its stable id in {@link Prefs}, updates the
 * narrow look/shape state used by {@link Ui} and {@link TileShape}, and reloads Settings at the
 * same row so focus returns there; the next page build and {@code chrome.paint()} pick up the
 * change (the wallpaper updates at once, and OLED draws pure black without a photo).
 */
final class LookSettings {
    private final Prefs prefs;
    private final Ui ui;
    private final Overlays overlays;
    private final Consumer<String> reload;

    LookSettings(Prefs prefs, Ui ui, Overlays overlays, Consumer<String> reload) {
        this.prefs = prefs;
        this.ui = ui;
        this.overlays = overlays;
        this.reload = reload;
    }

    String lookLabel() {
        return LookPreset.label(prefs.look());
    }

    String lookAbout() {
        return "Original shows your wallpaper. OLED / Midnight draws pure black without a photo,"
                + " dims glass and cards and turns the screen saver black, for OLED TVs and dark"
                + " rooms.";
    }

    void lookMenu(String row) {
        overlays.menu(
                "Look",
                LookPreset.labels(),
                LookPreset.index(prefs.look()),
                choice -> {
                    prefs.setLook(LookPreset.key(choice));
                    ui.setLook(LookPreset.from(prefs.look()));
                    reload.accept(row);
                });
    }

    String tileShapeLabel() {
        return TileShape.label(prefs.tileShape());
    }

    String tileShapeAbout() {
        return "The corner shape of app tiles: Soft, Standard (the default) or Squircle. Applies"
                + " to Home, the Apps grid, folders and search; Standard keeps the original shape.";
    }

    void tileShapeMenu(String row) {
        overlays.menu(
                "Tile shape",
                TileShape.labels(),
                TileShape.index(prefs.tileShape()),
                choice -> {
                    prefs.setTileShape(TileShape.key(choice));
                    TileShape.apply(prefs.tileShape());
                    reload.accept(row);
                });
    }
}
