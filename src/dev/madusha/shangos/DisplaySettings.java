package dev.madusha.shangos;

import android.app.Activity;

import java.util.function.Consumer;

/** Settings, Appearance: home style, layout size and status icons, and in debug builds the preview size. */
final class DisplaySettings {
    private static final String[] SIZES = {"Compact", "Comfortable", "Cozy"};
    private static final String[] SIZE_KEYS = {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY};
    private static final String[] STATUS = {"Always", "Only problems"};
    private static final String[] HOME = {"Widgets and one row", "Two rows of apps"};
    private static final String[] ALL = {"Apps tab", "Below Home"};
    private static final String[] NAMES = {"On focus", "Always"};
    private static final String[] PREVIEWS = {"Real screen", "1080p", "4K"};
    private static final int[] PREVIEW_WIDTHS = {0, 1920, 3840};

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
        return HomeStyle.label(prefs.homeStyle());
    }

    String styleAbout() {
        return HomeStyle.about() + " Both keep your apps; the widgets belong to Widgets first.";
    }

    void styleMenu(String row) {
        overlays.menu(
                "Home style",
                HomeStyle.labels(),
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
        return SIZES[sizeIndex()];
    }

    String sizeAbout() {
        return "How many apps share a row: Compact 6, Comfortable 5, Cozy 4, larger and more spaced"
                + " out, for big screens or sitting far away.";
    }

    void sizeMenu(String row) {
        overlays.menu(
                "Layout size",
                SIZES,
                sizeIndex(),
                choice -> {
                    prefs.setLayoutSize(SIZE_KEYS[choice]);
                    Metrics.apply(SIZE_KEYS[choice]);
                    reload.accept(row);
                });
    }

    String statusLabel() {
        return prefs.statusMode().equals("alerts") ? STATUS[1] : STATUS[0];
    }

    String statusAbout() {
        return "The icons beside the clock: network, VPN and sound muted. Only problems shows"
                + " them when something is wrong (no network, a VPN on, sound muted).";
    }

    void statusMenu(String row) {
        overlays.menu(
                "Status icons",
                STATUS,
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
        return prefs.appsBelow() ? ALL[1] : ALL[0];
    }

    String allAbout() {
        return "Where every app lives. Below Home (the default) puts them under Home: press Down on"
                + " the last row to slide down to them, Up or Back to return, and the Apps tab is"
                + " gone. Apps tab keeps them on a page of their own.";
    }

    void allMenu() {
        allMenu(activity::recreate);
    }

    /** Where all apps live: {@code applied} runs once the choice is saved (Home must start over). */
    void allMenu(Runnable applied) {
        overlays.menu(
                "All apps",
                ALL,
                prefs.appsBelow() ? 1 : 0,
                choice -> {
                    prefs.setAppsBelow(choice == 1);
                    applied.run();
                });
    }

    String homeLabel() {
        return HOME[prefs.homeLayoutRows() - 1];
    }

    String homeAbout() {
        return "What Home shows under the greeting: your widgets with one row of apps (the usual"
                + " Home), or two rows of apps and no widgets. Every app is on the Apps tab (or"
                + " below Home) either way. Not used while All apps is below Home.";
    }

    void homeMenu(String row) {
        overlays.menu(
                "Home layout",
                HOME,
                prefs.homeLayoutRows() - 1,
                choice -> {
                    prefs.setHomeLayoutRows(choice + 1);
                    reload.accept(row);
                });
    }

    String namesLabel() {
        return prefs.namesMode().equals("always") ? NAMES[1] : NAMES[0];
    }

    String namesAbout() {
        return "Names under the app tiles. On focus shows the name of the selected app only;"
                + " Always shows every name, softly, so you can read them from the couch.";
    }

    void namesMenu(String row) {
        overlays.menu(
                "Names on tiles",
                NAMES,
                prefs.namesMode().equals("always") ? 1 : 0,
                choice -> {
                    prefs.setNamesMode(choice == 1 ? "always" : "focus");
                    reload.accept(row);
                });
    }

    String previewLabel() {
        for (int i = 0; i < PREVIEW_WIDTHS.length; i++)
            if (PREVIEW_WIDTHS[i] == prefs.previewWidth()) return PREVIEWS[i];
        return PREVIEWS[0];
    }

    String previewAbout() {
        return "Debug builds only: lays the launcher out at 1080p or 4K and scales it down to this"
                + " screen, to see how a bigger TV would draw it.";
    }

    void previewMenu() {
        overlays.menu(
                "Preview size",
                PREVIEWS,
                java.util.Arrays.binarySearch(PREVIEW_WIDTHS, prefs.previewWidth()),
                choice -> {
                    prefs.setPreviewWidth(PREVIEW_WIDTHS[choice]);
                    activity.recreate();
                });
    }
}
