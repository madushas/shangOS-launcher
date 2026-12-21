package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
import android.provider.Settings;

/** Settings → Screen saver: whether shangOS Ambient is chosen, and how to choose it. */
final class ScreenSaverSettings {
    private final Activity activity;
    private final Overlays overlays;
    private final PrivacyScreen privacy;

    ScreenSaverSettings(Activity activity, Overlays overlays, PrivacyScreen privacy) {
        this.activity = activity;
        this.overlays = overlays;
        this.privacy = privacy;
    }

    /** What the row shows. */
    String label() {
        return active()
                ? activity.getString(R.string.screensaver_name)
                : activity.getString(R.string.screensaver_value_not_set);
    }

    /**
     * True when shangOS Ambient is the TV's chosen screen saver (readable by any app; nothing is
     * requested).
     */
    private boolean active() {
        try {
            String chosen =
                    Settings.Secure.getString(
                            activity.getContentResolver(), "screensaver_components");
            return chosen != null && chosen.contains(activity.getPackageName() + "/");
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Many TVs hide the screen saver choice: offer the system screen, and the computer route that
     * always works.
     */
    private String guidance() {
        return activity.getString(
                R.string.screensaver_guidance, SetupGuide.SETUP_URL.replace("https://", ""));
    }

    /** Opens the TV's screen saver settings directly; unavailable TVs get the guidance notice. */
    void openQuick() {
        try {
            activity.startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
        } catch (RuntimeException e) {
            overlays.notice(activity.getString(R.string.screensaver_name), guidance());
        }
    }

    void menu() {
        overlays.menu(
                activity.getString(R.string.settings_row_screensaver_title),
                new String[] {
                    activity.getString(R.string.screensaver_menu_open),
                    activity.getString(R.string.screensaver_menu_how)
                },
                -1,
                choice -> {
                    if (choice == 0) {
                        privacy.openSystem(new Intent(Settings.ACTION_DREAM_SETTINGS));
                    } else {
                        overlays.notice(activity.getString(R.string.screensaver_name), guidance());
                    }
                });
    }
}
