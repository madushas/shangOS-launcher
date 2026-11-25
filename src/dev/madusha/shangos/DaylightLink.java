package dev.madusha.shangos;

import android.widget.FrameLayout;

/** What the sunrise/sunset sync asks of the launcher: in front?, dialog open?, redraw. */
final class DaylightLink implements DaylightSync.Host {
    private final Lifecycle lifecycle;
    private final Overlays overlays;
    private final Navigator navigator;
    private final Feedback feedback;
    private final FrameLayout content;

    DaylightLink(
            Lifecycle lifecycle,
            Overlays overlays,
            Navigator navigator,
            Feedback feedback,
            FrameLayout content) {
        this.lifecycle = lifecycle;
        this.overlays = overlays;
        this.navigator = navigator;
        this.feedback = feedback;
        this.content = content;
    }

    @Override
    public boolean started() {
        return lifecycle.started();
    }

    @Override
    public boolean overlayOpen() {
        return overlays.isOpen();
    }

    @Override
    public boolean light() {
        return navigator.light();
    }

    @Override
    public boolean motion() {
        return feedback.motion();
    }

    @Override
    public FrameLayout content() {
        return content;
    }

    @Override
    public void updateWallpaper() {
        navigator.wallpaper().update();
    }

    @Override
    public void rebuild() {
        navigator.rebuild();
    }
}
