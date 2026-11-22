package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.HashSet;

/** Which apps to show and in what order: the saved order, the hidden apps and the sort. */
final class AppOrder {
    private AppOrder() {}

    /** The saved order of every app, installed or not. */
    static ArrayList<String> order(AppRepo repo, Prefs prefs) {
        ArrayList<String> installed = new ArrayList<>();
        for (App app : repo.apps()) installed.add(app.pkg);
        return AppList.order(prefs.order(), AppPages.PINNED, installed);
    }

    /** The apps to show: all of them (the grid of all apps) or those not hidden (Home). */
    static ArrayList<App> visible(AppRepo repo, Prefs prefs, boolean all) {
        HashSet<String> installed = new HashSet<>();
        for (App app : repo.apps()) installed.add(app.pkg);
        ArrayList<App> result = new ArrayList<>();
        ArrayList<String> shown =
                AppList.visible(order(repo, prefs), prefs.hidden(), installed, all);
        if (all)
            shown =
                    AppList.sorted(
                            prefs.appsSort(),
                            shown,
                            pkg -> repo.app(pkg) == null ? pkg : repo.app(pkg).label,
                            pkg -> Recency.lastOpened(prefs.recent(), pkg));
        for (String pkg : shown) {
            App app = repo.app(pkg); // the index can be replaced between the two reads
            if (app != null) result.add(app);
        }
        return result;
    }
}
