package dev.madusha.shangos;

import android.view.View;
import android.widget.FrameLayout;

/** What the Settings page asks of the launcher: colours, the clock, the wallpaper, glass, reload. */
final class SettingsLink implements SettingsScreen.Host {
    private final FrameLayout content;
    private final Chrome chrome;
    private final Navigator navigator;
    private final Ui ui;
    private final Prefs prefs;
    private final Performance performance;

    SettingsLink(
            FrameLayout content,
            Chrome chrome,
            Navigator navigator,
            Ui ui,
            Prefs prefs,
            Performance performance) {
        this.content = content;
        this.chrome = chrome;
        this.navigator = navigator;
        this.ui = ui;
        this.prefs = prefs;
        this.performance = performance;
    }

    @Override
    public boolean light() {
        return navigator.light();
    }

    @Override
    public FrameLayout content() {
        return content;
    }

    @Override
    public View settingsTab() {
        // The tab bar has two tabs when all apps are below Home, so Settings is not always
        // index 2.
        return chrome.pageTab();
    }

    @Override
    public boolean topBarHidden() {
        return chrome.topBarHidden();
    }

    @Override
    public void clockVisible(boolean visible) {
        chrome.setClockVisible(visible);
    }

    @Override
    public void nowPlayingChipChanged() {
        chrome.refreshNowPlayingChip();
    }

    @Override
    public void ambientChanged() {
        navigator.wallpaper().syncAmbient();
    }

    @Override
    public void glassChanged() {
        ui.frost.setEnabled(prefs.glass() && performance.tier() != Hardware.Tier.LIGHT);
    }

    @Override
    public void reload(String row) {
        navigator.reload(row);
    }

    @Override
    public Performance performance() {
        return performance;
    }
}
