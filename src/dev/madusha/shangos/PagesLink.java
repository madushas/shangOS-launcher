package dev.madusha.shangos;

import android.content.Intent;
import android.view.View;

/** What the Home and Apps pages ask of the launcher: colours, focus targets, launching an app. */
final class PagesLink implements Pages.Host {
    private final Navigator navigator;
    private final Lifecycle lifecycle;
    private final Chrome chrome;
    private final AppLauncher launcher;

    PagesLink(Navigator navigator, Lifecycle lifecycle, Chrome chrome, AppLauncher launcher) {
        this.navigator = navigator;
        this.lifecycle = lifecycle;
        this.chrome = chrome;
        this.launcher = launcher;
    }

    @Override
    public boolean light() {
        return navigator.light();
    }

    @Override
    public boolean started() {
        return lifecycle.started();
    }

    @Override
    public Wallpaper wallpaper() {
        return navigator.wallpaper();
    }

    @Override
    public View tab(int index) {
        return chrome.tab(index);
    }

    @Override
    public View pageTab() {
        return chrome.pageTab();
    }

    @Override
    public boolean topBarHidden() {
        return chrome.topBarHidden();
    }

    @Override
    public void launch(App app, View origin) {
        launcher.launch(app, origin);
    }

    @Override
    public void menu(GridItem item, Runnable move, String place, String folderId) {
        launcher.menuItem(item, move, place, folderId);
    }

    @Override
    public void launchIntent(Intent intent, String pkgHint) {
        launcher.launchIntent(intent, pkgHint);
    }

    @Override
    public void openSetting(String rowId) {
        navigator.reload(rowId);
    }

    @Override
    public void openQuickPanel() {
        navigator.quickPanel();
    }

    @Override
    public boolean switchProfileAvailable() {
        return navigator.switchProfileAvailable();
    }

    @Override
    public void switchProfile() {
        navigator.switchProfile();
    }
}
