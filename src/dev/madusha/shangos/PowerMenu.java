package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
import android.provider.Settings;

/**
 * The power button: opens the TV's own power dialog (restart, power off, and whatever the TV
 * offers), which asks for its own confirmation. That needs the shangOS power service turned on in
 * Settings, Accessibility; until then the button explains how.
 */
final class PowerMenu {
    private final Activity activity;
    private final Overlays overlays;

    PowerMenu(Activity activity, Overlays overlays) {
        this.activity = activity;
        this.overlays = overlays;
    }

    void open() {
        if (PowerService.enabled() && PowerService.showPowerDialog()) return;
        if (!PowerService.enabled()) {
            overlays.menu(
                    activity.getString(R.string.power_title),
                    new String[] {
                        activity.getString(R.string.power_turn_on_button),
                        activity.getString(R.string.common_cancel)
                    },
                    -1,
                    choice -> {
                        if (choice == 0) openAccessibility();
                    });
            return;
        }
        overlays.notice(
                activity.getString(R.string.power_title),
                activity.getString(R.string.power_dialog_failed));
    }

    private void openAccessibility() {
        overlays.notice(
                activity.getString(R.string.power_turn_on_button),
                activity.getString(R.string.power_accessibility_body));
        try {
            activity.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (RuntimeException e) {
            // The TV has no accessibility settings page; the notice above says what to do.
        }
    }
}
