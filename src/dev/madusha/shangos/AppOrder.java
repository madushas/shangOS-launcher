package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.HashSet;

/** Which apps to show and in what order: the saved order, the hidden apps and the sort. */
final class AppOrder {
    /** Apps that come first on a fresh install. */
    static final String[] PINNED = {
        "com.google.android.youtube.tv",
        "com.netflix.ninja",
        "com.amazon.amazonvideo.livingroom",
        "com.disney.disneyplus",
        "com.spotify.tv.android",
        "com.google.android.youtube.tvmusic"
    };

    private AppOrder() {}

    /** The user-visible name of {@code app}: its custom name, else the package manager's label. */
    static String label(Prefs prefs, App app) {
        return app == null ? "" : AppNames.label(prefs.appNames(), app.pkg, app.label);
    }

    /** The user-visible label for {@code pkg}, with {@code fallback} when no custom name is set. */
    static String label(Prefs prefs, String pkg, String fallback) {
        return AppNames.label(prefs.appNames(), pkg, fallback);
    }

    /** The saved order of every app, installed or not. */
    static ArrayList<String> order(AppRepo repo, Prefs prefs) {
        ArrayList<String> installed = new ArrayList<>();
        for (App app : repo.apps()) installed.add(app.pkg);
        return AppList.order(prefs.order(), PINNED, installed);
    }

    /** The apps to show: all of them (the grid of all apps) or those not hidden (Home). */
    static ArrayList<App> visible(AppRepo repo, Prefs prefs, boolean all) {
        HashSet<String> installed = new HashSet<>();
        for (App app : repo.apps()) installed.add(app.pkg);
        ArrayList<App> result = new ArrayList<>();
        ArrayList<String> shown =
                AppList.visible(order(repo, prefs), prefs.hidden(), installed, all);
        Profiles.Profile profile = prefs.currentProfile();
        if (!KidPolicy.isAdult(profile)) {
            ArrayList<String> allowed = new ArrayList<>();
            for (String pkg : shown)
                if (KidPolicy.canLaunch(profile, pkg, prefs.kidAllowed())) allowed.add(pkg);
            shown = allowed;
        }
        if (all)
            shown =
                    AppList.sorted(
                            prefs.appsSort(),
                            shown,
                            pkg -> {
                                App app = repo.app(pkg);
                                return app == null ? pkg : label(prefs, app);
                            },
                            pkg -> Recency.lastOpened(prefs.recent(), pkg));
        for (String pkg : shown) {
            App app = repo.app(pkg); // the index can be replaced between the two reads
            if (app != null) result.add(app);
        }
        return result;
    }

    /** Saves the order with {@code pkg} put just before (or, {@code after}, just after) {@code over}. */
    static void moveOver(AppRepo repo, Prefs prefs, String pkg, String over, boolean after) {
        AppList.Edit edit = AppList.moveOver(order(repo, prefs), prefs.hidden(), pkg, over, after);
        prefs.setOrderAndHidden(edit.orderCsv(), edit.hidden);
    }
}
