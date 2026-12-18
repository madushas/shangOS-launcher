package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.FrameLayout;

/** What the first-run guide asks of the launcher: a changed look, a permission, a settings page. */
final class SetupLink implements SetupGuide.Host {
    private final Activity activity;
    private final FrameLayout root;
    private final Prefs prefs;
    private final Performance performance;
    private final PrivacyScreen privacy;
    private final DaylightSync daylightSync;
    private final Navigator navigator;

    SetupLink(
            Activity activity,
            FrameLayout root,
            Prefs prefs,
            Performance performance,
            PrivacyScreen privacy,
            DaylightSync daylightSync,
            Navigator navigator) {
        this.activity = activity;
        this.root = root;
        this.prefs = prefs;
        this.performance = performance;
        this.privacy = privacy;
        this.daylightSync = daylightSync;
        this.navigator = navigator;
    }

    @Override
    public void post(Runnable action) {
        root.post(action);
    }

    @Override
    public String performanceLabel() {
        return performance.label();
    }

    @Override
    public void lookChanged() {
        Wallpaper wallpaper = navigator.wallpaper();
        if (wallpaper != null) wallpaper.update();
    }

    @Override
    public void lookApplied() {
        lookChanged();
        daylightSync.sync(); // the dialog is closed now, so the text colours can follow
    }

    @Override
    public void homeChanged() {
        navigator.refresh();
    }

    @Override
    public void performanceChanged() {
        Wallpaper wallpaper = navigator.wallpaper();
        if (wallpaper != null) wallpaper.syncAmbient();
    }

    @Override
    public void requestListings() {
        // After the system has stopped showing its dialog (denied for good) asking again does
        // nothing, so send the user to this app's permissions page instead of a dead button.
        boolean blocked =
                prefs.askedListings()
                        && !activity.shouldShowRequestPermissionRationale(WatchNext.LISTINGS);
        if (blocked) {
            privacy.openSystem(
                    new Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + activity.getPackageName())));
        } else {
            activity.requestPermissions(new String[] {WatchNext.LISTINGS}, 7);
            prefs.setAskedListings();
        }
    }
}
