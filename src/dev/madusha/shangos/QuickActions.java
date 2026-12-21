package dev.madusha.shangos;

import java.util.ArrayList;

/**
 * Pure action catalogue for the Quick panel (0.9.2). Only actions that work on the current TV are
 * listed: Inputs only when the TV has inputs, Switch profile only when profile switching is wired
 * and available. There are no fake power, volume or sleep controls.
 */
final class QuickActions {
    private QuickActions() {}

    static final String INPUTS = "inputs";
    static final String SCREEN_SAVER = "screen_saver";
    static final String MOVIE_NIGHT = "movie_night";
    static final String SETTINGS = "settings";
    static final String SWITCH_PROFILE = "switch_profile";

    static final String TITLE = "Quick panel";
    static final String SUBTITLE =
            "Only controls that work on this TV. D-pad to choose, OK to run, Back to close.";
    static final String MOVIE_NIGHT_DETAIL =
            "Dim the launcher and hide the top bar. Press Menu to open Quick panel and end it.";
    static final String MOVIE_NIGHT_END_DETAIL =
            "Restore the top bar and wallpaper effects.";
    static final String SCREEN_SAVER_DETAIL =
            "Open the TV's screen saver settings, where you can choose shangOS Ambient or the TV's"
                    + " own screen saver.";
    static final String SETTINGS_DETAIL =
            "Open Settings for appearance, Home, privacy and system choices.";
    static final String INPUTS_DETAIL = "Switch to an HDMI input or Live TV.";
    static final String SWITCH_PROFILE_DETAIL = "Choose another profile.";

    /** True only while the panel is active and its own overlay is still the current one. */
    static boolean isPanelOpen(boolean active, boolean overlayCurrent) {
        return active && overlayCurrent;
    }

    static final class Action {
        final String id, label, value, detail;

        Action(String id, String label, String value, String detail) {
            this.id = id;
            this.label = label;
            this.value = value;
            this.detail = detail;
        }
    }

    /**
     * @param inputCount how many TV inputs were discovered (0 omits Inputs)
     * @param switchProfileAvailable true only when a real profile switcher is wired
     * @param movieNightActive whether movie night is on now (changes label, value and copy)
     */
    static ArrayList<Action> actions(
            int inputCount, boolean switchProfileAvailable, boolean movieNightActive) {
        ArrayList<Action> out = new ArrayList<>();
        if (inputCount > 0)
            out.add(
                    new Action(
                            INPUTS,
                            "Inputs",
                            inputCount == 1 ? "1 input" : inputCount + " inputs",
                            INPUTS_DETAIL));
        out.add(
                new Action(
                        SCREEN_SAVER,
                        "Screen saver",
                        "Open",
                        SCREEN_SAVER_DETAIL));
        out.add(
                new Action(
                        MOVIE_NIGHT,
                        movieNightActive ? "End movie night" : "Movie night",
                        movieNightActive ? "On" : "Off",
                        movieNightActive ? MOVIE_NIGHT_END_DETAIL : MOVIE_NIGHT_DETAIL));
        out.add(new Action(SETTINGS, "Settings", "Open", SETTINGS_DETAIL));
        if (switchProfileAvailable)
            out.add(
                    new Action(
                            SWITCH_PROFILE,
                            "Switch profile",
                            "Open",
                            SWITCH_PROFILE_DETAIL));
        return out;
    }
}
