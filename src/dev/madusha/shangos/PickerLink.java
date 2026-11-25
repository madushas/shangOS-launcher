package dev.madusha.shangos;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;

/** What the wallpaper picker asks of the launcher: the layers to dim and the wallpaper to preview. */
final class PickerLink implements WallpaperPicker.Host {
    private final FrameLayout content;
    private final Chrome chrome;
    private final Navigator navigator;
    private final Activity activity;

    PickerLink(FrameLayout content, Chrome chrome, Navigator navigator, Activity activity) {
        this.content = content;
        this.chrome = chrome;
        this.navigator = navigator;
        this.activity = activity;
    }

    @Override
    public View content() {
        return content;
    }

    @Override
    public View nav() {
        return chrome.bar();
    }

    @Override
    public View shade() {
        return chrome.shade();
    }

    @Override
    public Wallpaper wallpaper() {
        return navigator.wallpaper();
    }

    @Override
    public void reload(String row) {
        navigator.reload(row);
    }

    @Override
    public Activity activity() {
        return activity;
    }
}
