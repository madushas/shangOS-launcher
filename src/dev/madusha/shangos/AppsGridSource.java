package dev.madusha.shangos;

import java.util.ArrayList;

/** The flat app list of the Apps tab and the all apps panel below Home. */
final class AppsGridSource implements GridSource {
    private final Prefs prefs;
    private final AppRepo repo;
    private final Words words;
    private final boolean all;

    AppsGridSource(Prefs prefs, AppRepo repo, Words words, boolean all) {
        this.prefs = prefs;
        this.words = words;
        this.repo = repo;
        this.all = all;
    }

    @Override
    public ArrayList<GridItem> items() {
        ArrayList<GridItem> out = new ArrayList<>();
        if (Promo.on) {
            for (App app : Promo.apps(words)) out.add(GridItem.app(app, app.label));
            return out;
        }
        for (App app : AppOrder.visible(repo, prefs, all))
            out.add(GridItem.app(app, AppOrder.label(prefs, app)));
        return out;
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
        return !all || AppList.MANUAL.equals(prefs.appsSort());
    }

    @Override
    public void moveOver(String key, String overKey, boolean after) {
        AppOrder.moveOver(repo, prefs, key, overKey, after);
    }

    @Override
    public String place() {
        return APPS;
    }

    @Override
    public String folderId() {
        return null;
    }
}
