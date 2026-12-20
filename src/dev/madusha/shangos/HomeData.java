package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.HashSet;

/**
 * Reconciles and persists the saved Home layout, builds the mixed shelf items and cleans stale
 * settings up when the app list changes. Never touches saved data before {@link AppRepo#loaded()}
 * is true, so a transient empty list at start-up cannot wipe the keyboard order.
 */
final class HomeData {
    private HomeData() {}

    static ArrayList<String> installed(AppRepo repo) {
        ArrayList<String> out = new ArrayList<>();
        for (App app : repo.apps()) out.add(app.pkg);
        return out;
    }

    /** Reconciles {@code home_layout} with the installed apps, folders and hidden set. */
    static ArrayList<HomeItem> reconcile(Prefs prefs, AppRepo repo) {
        if (!repo.loaded()) return HomeLayout.parse(prefs.homeLayout());
        ArrayList<HomeItem> items =
                HomeLayout.reconcile(
                        HomeLayout.parse(prefs.homeLayout()),
                        AppOrder.order(repo, prefs),
                        prefs.hidden(),
                        Folders.parse(prefs.folders()),
                        installed(repo));
        String next = HomeLayout.serialize(items);
        String saved = prefs.homeLayout();
        if (!next.equals(saved == null ? "" : saved)) prefs.setHomeLayout(next);
        return items;
    }

    /** The Home shelf: reconciled items with custom labels and visible folder members. */
    static ArrayList<GridItem> shelf(Prefs prefs, AppRepo repo) {
        ArrayList<GridItem> out = new ArrayList<>();
        if (!repo.loaded()) return out;
        ArrayList<Folders.Folder> folders = Folders.parse(prefs.folders());
        for (HomeItem item : reconcile(prefs, repo)) {
            if (item.kind == HomeItem.APP) {
                App app = repo.app(item.pkg);
                if (app != null) out.add(GridItem.app(app, AppOrder.label(prefs, app)));
            } else {
                Folders.Folder folder = Folders.find(folders, item.folderId);
                if (folder == null) continue;
                ArrayList<App> members = visibleMembers(folder, prefs, repo);
                if (!members.isEmpty()) out.add(GridItem.folder(folder, members));
            }
        }
        return out;
    }

    /** One folder's installed, non-hidden members in member order with custom labels. */
    static ArrayList<GridItem> folderItems(Prefs prefs, AppRepo repo, String folderId) {
        ArrayList<GridItem> out = new ArrayList<>();
        if (!repo.loaded()) return out;
        Folders.Folder folder = Folders.find(Folders.parse(prefs.folders()), folderId);
        if (folder == null) return out;
        for (App app : visibleMembers(folder, prefs, repo))
            out.add(GridItem.app(app, AppOrder.label(prefs, app)));
        return out;
    }

    static ArrayList<App> visibleMembers(Folders.Folder folder, Prefs prefs, AppRepo repo) {
        ArrayList<App> out = new ArrayList<>();
        if (folder == null) return out;
        HashSet<String> hidden = new HashSet<>(prefs.hidden());
        HashSet<String> seen = new HashSet<>();
        for (String pkg : folder.pkgs) {
            if (!seen.add(pkg) || hidden.contains(pkg)) continue;
            App app = repo.app(pkg);
            if (app != null) out.add(app);
        }
        return out;
    }

    /** Drops uninstalled apps from names, folders and layout once the app list is loaded. */
    static void cleanup(Prefs prefs, AppRepo repo) {
        if (!repo.loaded()) return;
        HomeCleanup.Result result =
                HomeCleanup.clean(
                        prefs.appNames(),
                        prefs.folders(),
                        prefs.homeLayout(),
                        AppOrder.order(repo, prefs),
                        prefs.hidden(),
                        installed(repo));
        if (!result.appNames.equals(prefs.appNames())) prefs.setAppNames(result.appNames);
        if (!result.folders.equals(prefs.folders())) prefs.setFolders(result.folders);
        if (!result.homeLayout.equals(prefs.homeLayout())) prefs.setHomeLayout(result.homeLayout);
    }
}
