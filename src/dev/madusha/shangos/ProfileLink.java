package dev.madusha.shangos;

import android.app.Activity;
import android.view.View;

/**
 * What the profile screens ask of the launcher: open the switcher or Settings' Profile row, verify a
 * PIN through the shared {@link ProfileGate}, and switch profiles safely. Switching stops the media
 * session (so Now Playing surfaces don't leak a previous profile's app), clears focused views before
 * the page is replaced, saves the active profile through {@link Prefs#setActiveProfile}, activates
 * that profile's tile-art cache and recreates the Activity (which clears the page, focuses Home,
 * and rebuilds every profile-scoped setting and visibility view and the Now Playing observers). Used
 * by the Quick panel, the top-bar profile button, Settings and the PIN gate without adding methods
 * to MainActivity.
 */
final class ProfileLink implements ProfileSwitch.Host, ProfileSettings.Host, KidLock.Host {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final AppRepo repo;
    private final Navigator navigator;
    private final NowPlayingSession session;
    private final ProfileGate gate;
    private final ProfileSettings settings;

    ProfileLink(
            Activity activity,
            Ui ui,
            Prefs prefs,
            Overlays overlays,
            AppRepo repo,
            Navigator navigator,
            NowPlayingSession session,
            KidLimitSettings kidLimits) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.repo = repo;
        this.navigator = navigator;
        this.session = session;
        this.gate = new ProfileGate(activity, ui, prefs, overlays);
        this.settings = new ProfileSettings(activity, ui, prefs, overlays, this, kidLimits);
    }

    ProfileSettings settings() {
        return settings;
    }

    /** Opens the switcher unless another overlay took over meanwhile (e.g. a PIN gate). */
    @Override
    public void openSwitch() {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        if (overlays.isOpen()) return;
        Profiles.Profile current = prefs.currentProfile();
        if (!ProfileRules.canOpenProfileSwitch(current)) {
            overlays.notice(
                    ui.string(R.string.profile_switch_title),
                    ui.string(R.string.profile_link_unavailable));
            return;
        }
        new ProfileSwitch(activity, ui, prefs, overlays, this).open();
    }

    @Override
    public void verify(
            String profileId, String actionTitle, Runnable onVerified, Runnable onCancel) {
        gate.verify(profileId, actionTitle, onVerified, onCancel);
    }

    @Override
    public void switchTo(String profileId) {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        Profiles.Profile target = Profiles.find(prefs.profiles(), profileId);
        if (target == null) return;
        overlays.close(false);
        View focus = activity.getCurrentFocus();
        if (focus != null) focus.clearFocus();
        session.stop();
        prefs.setActiveProfile(profileId);
        TileArtStore.activate(
                profileId, Profiles.legacyArtOwner(prefs.profiles(), profileId));
        activity.recreate();
    }

    @Override
    public void openProfileSettings() {
        overlays.close(false);
        navigator.reload(SettingsRows.PROFILE);
    }

    @Override
    public AppRepo repo() {
        return repo;
    }

    @Override
    public void recreate() {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        overlays.close(false);
        View focus = activity.getCurrentFocus();
        if (focus != null) focus.clearFocus();
        session.stop();
        activity.recreate();
    }

    @Override
    public void reloadSettingsRow() {
        navigator.reload(SettingsRows.PROFILE);
    }

    @Override
    public void profileChanged() {
        navigator.profileChanged();
    }
}
