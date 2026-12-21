package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.HashSet;

/**
 * Reconciles and persists the saved Home layout, builds the mixed shelf items and cleans stale
 * settings up when the app list changes. Never touches saved data before {@link AppRepo#loaded()}
 * and an authoritative (real non-empty query) list are available, so a transient empty or cached
 * list at start-up cannot wipe the saved order, folders or custom names.
 */
final class HomeData {
    private HomeData() {}

    static ArrayList<String> installed(AppRepo repo) {
        ArrayList<String> out = new ArrayList<>();
        for (App app : repo.apps()) out.add(app.pkg);
        return out;
    }

    private static ArrayList<HomeItem> reconciled(Prefs prefs, AppRepo repo) {
        return HomeLayout.reconcile(
                HomeLayout.parse(prefs.homeLayout()),
                AppOrder.order(repo, prefs),
                prefs.hidden(),
                Folders.parse(prefs.folders()),
                installed(repo));
    }

    /**
     * Reconciles {@code home_layout} with the installed apps, folders and hidden set. Only an
     * authoritative installed list is ever persisted; with a cache-loaded or empty list the saved
     * layout is returned unchanged so nothing destructive is written.
     */
    static ArrayList<HomeItem> reconcile(Prefs prefs, AppRepo repo) {
        ArrayList<HomeItem> saved = HomeLayout.parse(prefs.homeLayout());
        if (!repo.loaded() || !repo.authoritative()) return saved;
        ArrayList<HomeItem> items = reconciled(prefs, repo);
        String next = HomeLayout.serialize(items);
        String raw = prefs.homeLayout();
        if (!next.equals(raw == null ? "" : raw)) prefs.setHomeLayout(next);
        return items;
    }

    /** What the shelf shows now: reconciled for display, without persisting a non-authoritative list. */
    private static ArrayList<HomeItem> displayItems(Prefs prefs, AppRepo repo) {
        if (!repo.loaded()) return HomeLayout.parse(prefs.homeLayout());
        return repo.authoritative() ? reconcile(prefs, repo) : reconciled(prefs, repo);
    }

    /** The Home shelf: reconciled items with custom labels and visible folder members. */
    static ArrayList<GridItem> shelf(Prefs prefs, AppRepo repo) {
        ArrayList<GridItem> out = new ArrayList<>();
        if (!repo.loaded()) return out;
        ArrayList<Folders.Folder> folders = Folders.parse(prefs.folders());
        Profiles.Profile profile = prefs.currentProfile();
        for (HomeItem item : displayItems(prefs, repo)) {
            if (item.kind == HomeItem.APP) {
                if (!ProfileRules.packageVisible(profile, item.pkg, prefs.kidAllowed()))
                    continue;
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
        Profiles.Profile profile = prefs.currentProfile();
        for (String pkg : folder.pkgs) {
            if (!seen.add(pkg) || hidden.contains(pkg)) continue;
            if (!ProfileRules.packageVisible(profile, pkg, prefs.kidAllowed())) continue;
            App app = repo.app(pkg);
            if (app != null) out.add(app);
        }
        return out;
    }

    /** Drops uninstalled apps from names, folders and layout once the app list is authoritative. */
    static void cleanup(Prefs prefs, AppRepo repo) {
        if (!repo.loaded() || !repo.authoritative()) return;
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
