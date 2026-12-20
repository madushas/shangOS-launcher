package dev.madusha.shangos;

import java.util.ArrayList;

/** Home's mixed shelf of app tiles and folder tiles, backed by {@code home_layout} and folders. */
final class HomeGridSource implements GridSource {
    private final Prefs prefs;
    private final AppRepo repo;

    HomeGridSource(Prefs prefs, AppRepo repo) {
        this.prefs = prefs;
        this.repo = repo;
    }

    @Override
    public ArrayList<GridItem> items() {
        return HomeData.shelf(prefs, repo);
    }

    @Override
    public boolean loaded() {
        return repo.loaded();
    }

    @Override
    public String emptyMessage() {
        return prefs.appsBelow()
                ? "Your home is empty. Press Down for all apps."
                : "Your home is empty. Find your apps in the Apps tab.";
    }

    @Override
    public boolean reorderable() {
        return true;
    }

    @Override
    public void moveOver(String key, String overKey, boolean after) {
        ArrayList<HomeItem> items = HomeData.reconcile(prefs, repo);
        ArrayList<HomeItem> next =
                HomeLayout.moveOver(
                        items, HomeEdits.layoutKey(key), HomeEdits.layoutKey(overKey), after);
        prefs.setHomeLayout(HomeLayout.serialize(next));
    }

    @Override
    public String place() {
        return HOME;
    }

    @Override
    public String folderId() {
        return null;
    }
}
