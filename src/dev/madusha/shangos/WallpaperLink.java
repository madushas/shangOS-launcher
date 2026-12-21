package dev.madusha.shangos;

import android.app.Activity;

/** What the wallpaper asks of the launcher: is it on screen, may it move, which look, day or night. */
final class WallpaperLink implements Wallpaper.Host {
    private final Activity activity;
    private final Prefs prefs;
    private final Feedback feedback;
    private final Performance performance;
    private final DaylightSync daylightSync;
    private final Lifecycle lifecycle;
    private final Navigator navigator;

    WallpaperLink(
            Activity activity,
            Prefs prefs,
            Feedback feedback,
            Performance performance,
            DaylightSync daylightSync,
            Lifecycle lifecycle,
            Navigator navigator) {
        this.activity = activity;
        this.prefs = prefs;
        this.feedback = feedback;
        this.performance = performance;
        this.daylightSync = daylightSync;
        this.lifecycle = lifecycle;
        this.navigator = navigator;
    }

    @Override
    public boolean onScreen() {
        return lifecycle.started() && !navigator.page().equals("settings");
    }

    @Override
    public boolean motion() {
        return feedback.motion();
    }

    @Override
    public boolean stageSetting() {
        return prefs.stage();
    }

    @Override
    public boolean ambientSetting() {
        return prefs.ambient();
    }

    @Override
    public Hardware.Tier tier() {
        return performance.tier();
    }

    @Override
    public long sinceInteractionMillis() {
        return lifecycle.sinceInteractionMillis();
    }

    @Override
    public int savedLook() {
        return Wallpaper.choice(prefs);
    }

    @Override
    public LookPreset look() {
        return LookPreset.from(prefs.look());
    }

    @Override
    public boolean isDay() {
        return daylightSync.isDay();
    }

    @Override
    public boolean destroyed() {
        return activity.isDestroyed();
    }

    @Override
    public boolean dimmed() {
        return navigator.movieNightActive();
    }
}
