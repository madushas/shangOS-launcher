package dev.madusha.shangos;

import android.app.Activity;

/**
 * Settings → Your name: the shared {@link TextPrompt}, anchored to the top so the field stays
 * above the TV keyboard. The name is kept only in this app's storage on the TV.
 */
final class NameEditor {
    /** What the editor needs from the launcher. */
    interface Host {
        /** Show Settings again with row {@code row} selected. */
        void reload(String row);
    }

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final Host host;

    NameEditor(Activity activity, Ui ui, Prefs prefs, Overlays overlays, Host host) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.host = host;
    }

    /** Opens the editor; when it closes with Save, Settings shows {@code settingsRow} selected. */
    void show(String settingsRow) {
        new TextPrompt(activity, ui, overlays)
                .showTop(
                        ui.string(R.string.settings_row_name_title),
                        ui.string(R.string.name_editor_message),
                        ui.string(R.string.name_editor_hint),
                        prefs.name(),
                        24,
                        ui.string(R.string.common_save),
                        null,
                        text -> {
                            prefs.setName(text);
                            host.reload(settingsRow);
                        });
    }
}
