package dev.madusha.shangos;

import java.util.ArrayList;

/**
 * Pure action catalogue for the Quick panel (0.9.2). Only actions that work on the current TV are
 * listed: Inputs only when the TV has inputs, Switch profile only when profile switching is wired
 * and available. There are no fake power, volume or sleep controls. Text is carried as stable
 * {@code R.string} resource names, so the catalogue stays testable without Android.
 */
final class QuickActions {
    private QuickActions() {}

    static final String INPUTS = "inputs";
    static final String SCREEN_SAVER = "screen_saver";
    static final String MOVIE_NIGHT = "movie_night";
    static final String SETTINGS = "settings";
    static final String SWITCH_PROFILE = "switch_profile";

    static final String TITLE = "quick_panel_title";
    static final String SUBTITLE = "quick_panel_subtitle";
    static final String MOVIE_NIGHT_DETAIL = "quick_movie_night_detail";
    static final String MOVIE_NIGHT_END_DETAIL = "quick_movie_night_end_detail";
    static final String SCREEN_SAVER_DETAIL = "quick_screen_saver_detail";
    static final String SETTINGS_DETAIL = "quick_settings_detail";
    static final String INPUTS_DETAIL = "quick_inputs_detail";
    static final String SWITCH_PROFILE_DETAIL = "quick_switch_profile_detail";

    /** True only while the panel is active and its own overlay is still the current one. */
    static boolean isPanelOpen(boolean active, boolean overlayCurrent) {
        return active && overlayCurrent;
    }

    static final class Action {
        final String id, labelKey, valueKey, detailKey;

        /** For plural values: the count and quantity; -1 for a plain string value. */
        final int valueCount;

        Action(String id, String labelKey, String valueKey, String detailKey, int valueCount) {
            this.id = id;
            this.labelKey = labelKey;
            this.valueKey = valueKey;
            this.detailKey = detailKey;
            this.valueCount = valueCount;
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
                            "quick_inputs_label",
                            "quick_inputs_count",
                            INPUTS_DETAIL,
                            inputCount));
        out.add(
                new Action(
                        SCREEN_SAVER,
                        "quick_screen_saver_label",
                        "common_open",
                        SCREEN_SAVER_DETAIL,
                        -1));
        out.add(
                new Action(
                        MOVIE_NIGHT,
                        movieNightActive
                                ? "quick_movie_night_end_label"
                                : "quick_movie_night_label",
                        movieNightActive ? "common_on" : "common_off",
                        movieNightActive ? MOVIE_NIGHT_END_DETAIL : MOVIE_NIGHT_DETAIL,
                        -1));
        out.add(new Action(SETTINGS, "quick_settings_label", "common_open", SETTINGS_DETAIL, -1));
        if (switchProfileAvailable)
            out.add(
                    new Action(
                            SWITCH_PROFILE,
                            "quick_switch_profile_label",
                            "common_open",
                            SWITCH_PROFILE_DETAIL,
                            -1));
        return out;
    }
}
