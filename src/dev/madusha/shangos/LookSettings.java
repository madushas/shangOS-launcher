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
        return LookPreset.from(prefs.look()).isOled()
                ? ui.string(R.string.look_oled)
                : ui.string(R.string.look_original);
    }

    String lookAbout() {
        return ui.string(R.string.look_about);
    }

    void lookMenu(String row) {
        overlays.menu(
                ui.string(R.string.settings_row_look_title),
                new String[] {ui.string(R.string.look_original), ui.string(R.string.look_oled)},
                LookPreset.index(prefs.look()),
                choice -> {
                    prefs.setLook(LookPreset.key(choice));
                    ui.setLook(LookPreset.from(prefs.look()));
                    reload.accept(row);
                });
    }

    String tileShapeLabel() {
        TileShape shape = TileShape.from(prefs.tileShape());
        int id;
        switch (shape) {
            case SOFT:
                id = R.string.tile_shape_soft;
                break;
            case SQUIRCLE:
                id = R.string.tile_shape_squircle;
                break;
            default:
                id = R.string.tile_shape_standard;
        }
        return ui.string(id);
    }

    String tileShapeAbout() {
        return ui.string(R.string.tile_shape_about);
    }

    void tileShapeMenu(String row) {
        overlays.menu(
                ui.string(R.string.settings_row_tile_shape_title),
                new String[] {
                    ui.string(R.string.tile_shape_soft),
                    ui.string(R.string.tile_shape_standard),
                    ui.string(R.string.tile_shape_squircle)
                },
                TileShape.index(prefs.tileShape()),
                choice -> {
                    prefs.setTileShape(TileShape.key(choice));
                    TileShape.apply(prefs.tileShape());
                    reload.accept(row);
                });
    }
}
