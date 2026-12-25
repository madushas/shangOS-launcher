package dev.madusha.shangos;

import java.util.ArrayList;

/** Home's mixed shelf of app tiles and folder tiles, backed by {@code home_layout} and folders. */
final class HomeGridSource implements GridSource {
    private final Prefs prefs;
    private final AppRepo repo;
    private final Words words;

    HomeGridSource(Prefs prefs, AppRepo repo, Words words) {
        this.prefs = prefs;
        this.words = words;
        this.repo = repo;
    }

    @Override
    public ArrayList<GridItem> items() {
        if (Promo.on) {
            ArrayList<GridItem> out = new ArrayList<>();
            for (App app : Promo.apps(words)) out.add(GridItem.app(app, app.label));
            return out;
        }
        return HomeData.shelf(prefs, repo);
    }

    @Override
    public boolean loaded() {
        return repo.loaded();
    }

    @Override
    public String emptyMessage() {
        return words.stringName(
                prefs.appsBelow()
                        ? "apps_empty_press_down"
                        : "apps_empty_find_tab");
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
