package dev.madusha.shangos;

import android.app.Activity;

import java.util.function.Consumer;

/** Settings, Appearance: home style, layout size and status icons, and in debug builds the preview size. */
final class DisplaySettings {
    private static final int[] SIZE_LABELS = {
        R.string.display_size_compact, R.string.display_size_comfortable, R.string.display_size_cozy
    };
    private static final String[] SIZE_KEYS = {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY};
    private static final int[] STATUS_LABELS = {
        R.string.display_status_always, R.string.display_status_only_problems
    };
    private static final int[] HOME_LABELS = {
        R.string.display_home_widgets, R.string.display_home_two_rows
    };
    private static final int[] ALL_LABELS = {
        R.string.display_all_apps_tab, R.string.display_all_below_home
    };
    private static final int[] NAMES_LABELS = {
        R.string.display_names_on_focus, R.string.display_names_always
    };
    private static final int[] PREVIEW_LABELS = {
        R.string.display_preview_real,
        R.string.display_preview_1080,
        R.string.display_preview_4k,
        R.string.display_preview_21_9,
        R.string.display_preview_4_3
    };
    // Width only follows the real display's aspect (a resolution preview); a height makes it an
    // aspect preview (21:9, 4:3). Prefs stores the width, the height is looked up here.
    private static final int[] PREVIEW_WIDTHS = {0, 1920, 3840, 2560, 1440};
    private static final int[] PREVIEW_HEIGHTS = {0, 0, 0, 1080, 1080};

    private final Activity activity;
    private final Prefs prefs;
    private final Overlays overlays;
    private final Consumer<String> reload;

    DisplaySettings(Activity activity, Prefs prefs, Overlays overlays, Consumer<String> reload) {
        this.activity = activity;
        this.prefs = prefs;
        this.overlays = overlays;
        this.reload = reload;
    }

    String styleLabel() {
        return activity.getString(
                HomeStyle.content(prefs.homeStyle())
                        ? R.string.home_style_content
                        : R.string.home_style_widgets);
    }

    String styleAbout() {
        return activity.getString(
                R.string.display_style_about, activity.getString(R.string.home_style_about));
    }

    private String[] labels(int[] ids) {
        String[] labels = new String[ids.length];
        for (int i = 0; i < ids.length; i++) labels[i] = activity.getString(ids[i]);
        return labels;
    }

    void styleMenu(String row) {
        overlays.menu(
                activity.getString(R.string.settings_row_home_style_title),
                new String[] {
                    activity.getString(R.string.home_style_widgets),
                    activity.getString(R.string.home_style_content)
                },
                HomeStyle.index(prefs.homeStyle()),
                choice -> {
                    prefs.setHomeStyle(HomeStyle.key(choice));
                    reload.accept(row);
                });
    }

    private int sizeIndex() {
        return Math.max(0, java.util.Arrays.asList(SIZE_KEYS).indexOf(prefs.layoutSize()));
    }

    String sizeLabel() {
        return activity.getString(SIZE_LABELS[sizeIndex()]);
    }

    String sizeAbout() {
        return activity.getString(R.string.display_size_about);
    }

    void sizeMenu(String row) {
        overlays.menu(
                activity.getString(R.string.settings_row_size_title),
                labels(SIZE_LABELS),
                sizeIndex(),
                choice -> {
                    prefs.setLayoutSize(SIZE_KEYS[choice]);
                    Metrics.apply(SIZE_KEYS[choice]);
                    reload.accept(row);
                });
    }

    String statusLabel() {
        return activity.getString(
                prefs.statusMode().equals("alerts") ? STATUS_LABELS[1] : STATUS_LABELS[0]);
    }

    String statusAbout() {
        return activity.getString(R.string.display_status_about);
    }

    void statusMenu(String row) {
        overlays.menu(
                activity.getString(R.string.settings_row_status_title),
                labels(STATUS_LABELS),
                prefs.statusMode().equals("alerts") ? 1 : 0,
                choice -> {
                    prefs.setStatusMode(choice == 1 ? "alerts" : "all");
                    reload.accept(row);
                });
    }

    boolean below() {
        return prefs.appsBelow();
    }

    String allLabel() {
        return activity.getString(prefs.appsBelow() ? ALL_LABELS[1] : ALL_LABELS[0]);
    }

    String allAbout() {
        return activity.getString(R.string.display_all_about);
    }

    void allMenu() {
        allMenu(activity::recreate);
    }

    /** Where all apps live: {@code applied} runs once the choice is saved (Home must start over). */
    void allMenu(Runnable applied) {
        overlays.menu(
                activity.getString(R.string.settings_row_all_apps_title),
                labels(ALL_LABELS),
                prefs.appsBelow() ? 1 : 0,
                choice -> {
                    prefs.setAppsBelow(choice == 1);
                    applied.run();
                });
    }

    String homeLabel() {
        return activity.getString(HOME_LABELS[prefs.homeLayoutRows() - 1]);
    }

    String homeAbout() {
        return activity.getString(R.string.display_home_about);
    }

    void homeMenu(String row) {
        overlays.menu(
                activity.getString(R.string.settings_row_home_layout_title),
                labels(HOME_LABELS),
                prefs.homeLayoutRows() - 1,
                choice -> {
                    prefs.setHomeLayoutRows(choice + 1);
                    reload.accept(row);
                });
    }

    String namesLabel() {
        return activity.getString(
                prefs.namesMode().equals("always") ? NAMES_LABELS[1] : NAMES_LABELS[0]);
    }

    String namesAbout() {
        return activity.getString(R.string.display_names_about);
    }

    void namesMenu(String row) {
        overlays.menu(
                activity.getString(R.string.settings_row_names_title),
                labels(NAMES_LABELS),
                prefs.namesMode().equals("always") ? 1 : 0,
                choice -> {
                    prefs.setNamesMode(choice == 1 ? "always" : "focus");
                    reload.accept(row);
                });
    }

    /** Height of a debug preview width: 0 follows the real display's aspect. */
    static int previewHeight(int width) {
        for (int i = 0; i < PREVIEW_WIDTHS.length; i++)
            if (PREVIEW_WIDTHS[i] == width) return PREVIEW_HEIGHTS[i];
        return 0;
    }

    private int previewIndex() {
        for (int i = 0; i < PREVIEW_WIDTHS.length; i++)
            if (PREVIEW_WIDTHS[i] == prefs.previewWidth()) return i;
        return 0;
    }

    String previewLabel() {
        return activity.getString(PREVIEW_LABELS[previewIndex()]);
    }

    String previewAbout() {
        return activity.getString(R.string.display_preview_about);
    }

    void previewMenu() {
        overlays.menu(
                activity.getString(R.string.display_preview_size_title),
                labels(PREVIEW_LABELS),
                previewIndex(),
                choice -> {
                    prefs.setPreviewWidth(PREVIEW_WIDTHS[choice]);
                    activity.recreate();
                });
    }
}
