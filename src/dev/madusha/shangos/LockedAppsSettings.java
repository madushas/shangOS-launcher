package dev.madusha.shangos;

import android.app.Activity;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Settings, System: Locked apps for the current (adult) profile. OK opens the installed-app
 * checklist; toggles save to {@link Prefs#setLockedApps} and opening a locked app asks for this
 * profile's PIN (with honest guidance in the checklist when no PIN is set). Kid profiles are
 * bounded by their allowed-app list instead, and per-app locks apply to adults only.
 */
final class LockedAppsSettings {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final AppRepo repo;
    private final Consumer<String> reload;

    LockedAppsSettings(
            Activity activity,
            Ui ui,
            Prefs prefs,
            Overlays overlays,
            AppRepo repo,
            Consumer<String> reload) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.repo = repo;
        this.reload = reload;
    }

    String label() {
        int count = 0;
        Set<String> locked = prefs.lockedApps();
        for (String pkg : locked) if (repo.app(pkg) != null) count++;
        return count == 0 ? "None" : count == 1 ? "1 app" : count + " apps";
    }

    String about() {
        return "Choose apps that ask for this profile's PIN before opening. If no PIN is set, set"
                + " one in Settings \u2192 Profile first. Locks apply to adult profiles only; a kid"
                + " profile is limited to its allowed apps.";
    }

    void open(String row) {
        if (!KidPolicy.isAdult(prefs.currentProfile())) {
            overlays.notice(
                    "Not available in Kids mode",
                    "Locked apps are for adult profiles; kids are bounded by their allowed apps.");
            return;
        }
        AppChecklist.open(
                activity,
                ui,
                prefs,
                repo,
                overlays,
                prefs.activeProfile(),
                false,
                () -> {
                    if (reload != null) reload.accept(row);
                });
    }
}
