package dev.madusha.shangos;

import android.app.Activity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Settings, Appearance: the Icon pack row. It lists the installed theme packages
 * ({@link IconPackLoader#packs}) plus None/Clear, saves the choice per profile in {@link Prefs},
 * applies it to {@link IconPackLoader} and reloads Settings at the same row so focus returns
 * there. A pack that is no longer installed shows as "Not installed" and the menu offers None.
 */
final class IconPackSettings {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final Consumer<String> reload;

    IconPackSettings(
            Activity activity, Ui ui, Prefs prefs, Overlays overlays, Consumer<String> reload) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.reload = reload;
    }

    String label() {
        String pkg = prefs.iconPack();
        if (pkg.isEmpty()) return ui.string(R.string.icon_pack_none);
        String name = IconPackLoader.label(activity, pkg);
        return name == null ? ui.string(R.string.icon_pack_missing) : name;
    }

    String about() {
        return ui.string(R.string.icon_pack_about);
    }

    void menu(String row) {
        List<IconPackLoader.Pack> packs = IconPackLoader.packs(activity);
        String current = prefs.iconPack();
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<String> values = new ArrayList<>();
        labels.add(ui.string(current.isEmpty() ? R.string.icon_pack_none : R.string.icon_pack_clear));
        values.add("");
        int selected = 0;
        for (IconPackLoader.Pack pack : packs) {
            if (pack.pkg.equals(current)) selected = labels.size();
            labels.add(pack.label);
            values.add(pack.pkg);
        }
        overlays.menu(
                ui.string(R.string.settings_row_icon_pack_title),
                labels.toArray(new String[0]),
                selected,
                choice -> {
                    String pkg = values.get(choice);
                    prefs.setIconPack(pkg);
                    IconPackLoader.configure(activity, pkg);
                    reload.accept(row);
                });
    }
}
