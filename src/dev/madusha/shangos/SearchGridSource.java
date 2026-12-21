package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The search overlay's apps: every installed app (including ones hidden from Home) matching the
 * current query through {@link AppSearch}, with each app's custom display label. Read-only: it
 * never changes the saved order, hidden set or recents.
 */
final class SearchGridSource implements GridSource {
    private final Prefs prefs;
    private final AppRepo repo;
    private final Words words;
    private String query = "";
    private ArrayList<GridItem> items = new ArrayList<>();

    SearchGridSource(Prefs prefs, AppRepo repo, Words words) {
        this.prefs = prefs;
        this.repo = repo;
        this.words = words;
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
        Profiles.Profile profile = prefs.currentProfile();
        List<App> apps = new ArrayList<>();
        for (App app : repo.apps()) {
            if (app == null) continue;
            if (!KidPolicy.isAdult(profile)
                    && !KidPolicy.canLaunch(profile, app.pkg, prefs.kidAllowed())) continue;
            apps.add(app);
        }
        // Parse custom labels once and compute each app's visible label once per rebuild.
        Map<String, String> custom = AppNames.parse(prefs.appNames());
        Map<App, String> labels = new HashMap<>();
        for (App app : apps) {
            if (app == null) continue;
            String label = app.pkg == null ? null : custom.get(app.pkg);
            if (label == null) label = app.label;
            labels.put(app, label == null ? "" : label);
        }
        for (App app :
                AppSearch.searchNormalized(apps, AppSearch.normalize(query), labels::get))
            next.add(GridItem.app(app, labels.get(app)));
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
        return SearchState.emptyMessage(words, query);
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
