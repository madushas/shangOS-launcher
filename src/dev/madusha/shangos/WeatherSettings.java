package dev.madusha.shangos;

import android.content.Context;

import java.util.function.Consumer;

/**
 * Settings → City and Temperature: the words and menus of the rows. Choosing the city is {@link
 * CityPicker}, shared with setup.
 */
final class WeatherSettings {
    private static final int[] UNIT_LABELS = {
        R.string.weather_unit_auto, R.string.weather_unit_c, R.string.weather_unit_f
    };
    private static final String[] UNIT_KEYS = {"auto", "c", "f"};

    private final Context context;
    private final Prefs prefs;
    private final Overlays overlays;
    private final CityPicker cities;
    private final Consumer<String> reload;

    /** {@code reload} shows Settings again with a row selected. */
    WeatherSettings(
            Context context,
            Prefs prefs,
            Overlays overlays,
            CityPicker cities,
            Consumer<String> reload) {
        this.context = context;
        this.prefs = prefs;
        this.overlays = overlays;
        this.cities = cities;
        this.reload = reload;
    }

    private int unitIndex() {
        String u = prefs.tempUnit();
        return u.equals("c") ? 1 : u.equals("f") ? 2 : 0;
    }

    String unitLabel() {
        return context.getString(UNIT_LABELS[unitIndex()]);
    }

    String unitAbout() {
        return context.getString(R.string.weather_unit_about);
    }

    private String[] unitLabels() {
        String[] labels = new String[UNIT_LABELS.length];
        for (int i = 0; i < labels.length; i++) labels[i] = context.getString(UNIT_LABELS[i]);
        return labels;
    }

    void unitMenu(String settingsRow) {
        overlays.menu(
                context.getString(R.string.settings_row_temperature_title),
                unitLabels(),
                unitIndex(),
                choice -> {
                    prefs.setTempUnit(UNIT_KEYS[choice]);
                    reload.accept(settingsRow);
                });
    }

    String cityLabel() {
        return cities.label();
    }

    String cityAbout() {
        return cities.about();
    }

    void pickCity(String settingsRow) {
        cities.show(() -> reload.accept(settingsRow));
    }
}
