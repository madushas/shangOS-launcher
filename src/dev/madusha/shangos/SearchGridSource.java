package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.List;

/**
 * The search overlay's apps: every installed app (including ones hidden from Home) matching the
 * current query through {@link AppSearch}, with each app's custom display label. Read-only: it
 * never changes the saved order, hidden set or recents.
 */
final class SearchGridSource implements GridSource {
    private final Prefs prefs;
    private final AppRepo repo;
    private String query = "";
    private ArrayList<GridItem> items = new ArrayList<>();

    SearchGridSource(Prefs prefs, AppRepo repo) {
        this.prefs = prefs;
        this.repo = repo;
        rebuild();
    }

    /** Filters by {@code query}; false when the query did not change. */
    boolean query(String value) {
        String next = value == null ? "" : value;
        if (next.equals(query)) return false;
        query = next;
        rebuild();
        return true;
    }

    /** Re-reads the installed apps for the current query (package changes while open). */
    void rebuild() {
        ArrayList<GridItem> next = new ArrayList<>();
        List<App> apps = repo.apps();
        for (App app : AppSearch.search(apps, query, a -> AppOrder.label(prefs, a)))
            next.add(GridItem.app(app, AppOrder.label(prefs, app)));
        items = next;
    }

    int count() {
        return items.size();
    }

    String query() {
        return query;
    }

    @Override
    public ArrayList<GridItem> items() {
        return items;
    }

    @Override
    public boolean loaded() {
        return repo.loaded();
    }

    @Override
    public String emptyMessage() {
        return SearchState.emptyMessage(query);
    }

    @Override
    public boolean reorderable() {
        return false;
    }

    @Override
    public void moveOver(String key, String overKey, boolean after) {}

    @Override
    public String place() {
        return APPS;
    }

    @Override
    public String folderId() {
        return null;
    }
}
