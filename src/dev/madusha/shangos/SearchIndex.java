package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Unified search over everything the launcher can open from one field: installed apps (label,
 * custom name and package, with {@link AppSearch}'s normalize/score semantics), Watch Next
 * programmes (the show title, episode name and owning app label) and the launcher's own Settings
 * rows and quick actions. Pure: it never touches Android, a View or {@code R}; labels are passed in
 * (the Settings row titles come from their resource names through {@link Words}) and the result
 * carries stable keys ({@code rowId}, {@code actionId}, {@code intentUri}) so the panel maps a hit
 * back to the exact screen or action.
 *
 * <p>Results are grouped in a fixed order (apps, programmes, Settings and actions), ranked
 * deterministically (score, then case-insensitive label, then key), de-duplicated by key and never
 * capped: the panel recycles its rows. Queries are bounded to {@link #MAX_QUERY} code points before
 * normalization, so a pasted wall of text costs the same as a short query. Callers filter their
 * inputs first (Kids allowlist, hidden apps, apps that are gone); an entry that is not in the list
 * can never come back out.
 */
final class SearchIndex {
    static final int KIND_APP = 0, KIND_PROGRAMME = 1, KIND_SETTING = 2, KIND_ACTION = 3;

    static final String GROUP_APPS = "apps";
    static final String GROUP_PROGRAMMES = "programmes";
    static final String GROUP_SETTINGS = "settings";

    /** The longest query matched, in code points; anything after is ignored. */
    static final int MAX_QUERY = 120;

    private SearchIndex() {}

    /** One Watch Next programme, already read off the TV listing cursor. */
    static final class Programme {
        final String id, pkg, appLabel, title, episodeTitle, season, episode, description;
        final String art, intentUri;
        final long engaged;

        Programme(
                String id,
                String pkg,
                String appLabel,
                String title,
                String episodeTitle,
                String season,
                String episode,
                String description,
                String art,
                String intentUri,
                long engaged) {
            this.id = id;
            this.pkg = pkg;
            this.appLabel = appLabel;
            this.title = title;
            this.episodeTitle = episodeTitle;
            this.season = season;
            this.episode = episode;
            this.description = description;
            this.art = art;
            this.intentUri = intentUri;
            this.engaged = engaged;
        }
    }

    /** One Settings row that can be searched, named by its stable id (see {@link SettingsRows}). */
    static final class Setting {
        final String rowId, title, sectionTitle;

        Setting(String rowId, String title, String sectionTitle) {
            this.rowId = rowId;
            this.title = title;
            this.sectionTitle = sectionTitle;
        }
    }

    /** One quick action (Quick panel, Switch profile, ...) with its stable id. */
    static final class Action {
        final String id, title, detail;

        Action(String id, String title, String detail) {
            this.id = id;
            this.title = title;
            this.detail = detail;
        }
    }

    /**
     * One result. Apps carry the {@link App}; everything else carries what the panel needs to act
     * on it (a package and intent URI, a Settings row id or a quick action id).
     */
    static final class Hit {
        final int kind;
        final String group, key, label, detail;
        final String pkg, intentUri, rowId, actionId;
        final App app;
        final int score;

        private Hit(
                int kind,
                String group,
                String key,
                String label,
                String detail,
                String pkg,
                String intentUri,
                String rowId,
                String actionId,
                App app,
                int score) {
            this.kind = kind;
            this.group = group;
            this.key = key;
            this.label = label;
            this.detail = detail == null ? "" : detail;
            this.pkg = pkg;
            this.intentUri = intentUri;
            this.rowId = rowId;
            this.actionId = actionId;
            this.app = app;
            this.score = score;
        }
    }

    /** One non-empty section of the results. */
    static final class Group {
        final String id;
        final ArrayList<Hit> hits;

        Group(String id, ArrayList<Hit> hits) {
            this.id = id;
            this.hits = hits;
        }
    }

    /**
     * The query as it is matched: bounded to {@link #MAX_QUERY} code points, then trimmed,
     * lowercased, accent-folded and whitespace-collapsed exactly like {@link AppSearch#normalize}.
     */
    static String query(String raw) {
        if (raw == null) return "";
        String bounded = raw;
        if (raw.codePointCount(0, raw.length()) > MAX_QUERY)
            bounded = raw.substring(0, raw.offsetByCodePoints(0, MAX_QUERY));
        return AppSearch.normalize(bounded);
    }

    /**
     * Every matching hit, in groups. {@code labelOf} gives an app's visible label (its custom
     * name), and null or malformed entries are skipped rather than shown as blank rows.
     */
    static ArrayList<Group> search(
            List<App> apps,
            Function<App, String> labelOf,
            List<Programme> programmes,
            List<Setting> settings,
            List<Action> actions,
            String rawQuery) {
        String q = query(rawQuery);
        ArrayList<Group> out = new ArrayList<>();
        ArrayList<Hit> appHits = apps(apps, labelOf, q);
        if (!appHits.isEmpty()) out.add(new Group(GROUP_APPS, appHits));
        ArrayList<Hit> programmeHits = programmes(programmes, q);
        if (!programmeHits.isEmpty()) out.add(new Group(GROUP_PROGRAMMES, programmeHits));
        ArrayList<Hit> settingHits = settings(settings, actions, q);
        if (!settingHits.isEmpty()) out.add(new Group(GROUP_SETTINGS, settingHits));
        return out;
    }

    /** How many hits are in {@code groups}. */
    static int count(List<Group> groups) {
        int count = 0;
        if (groups == null) return 0;
        for (Group group : groups) if (group != null) count += group.hits.size();
        return count;
    }

    /** The first hit in the group order, or null. */
    static Hit first(List<Group> groups) {
        if (groups == null) return null;
        for (Group group : groups) {
            if (group != null && !group.hits.isEmpty()) return group.hits.get(0);
        }
        return null;
    }

    private static ArrayList<Hit> apps(List<App> apps, Function<App, String> labelOf, String q) {
        ArrayList<Hit> out = new ArrayList<>();
        if (apps == null) return out;
        // One call per app, shared by matching and by the hit's label.
        Map<App, String> labels = new HashMap<>();
        for (App app : apps) {
            if (app == null) continue;
            String label = labelOf == null ? app.label : labelOf.apply(app);
            labels.put(app, label == null ? "" : label);
        }
        Set<String> seen = new HashSet<>();
        for (App app : AppSearch.searchNormalized(apps, q, labels::get)) {
            if (app == null || app.pkg == null || app.pkg.isEmpty() || !seen.add(app.pkg)) continue;
            out.add(
                    new Hit(
                            KIND_APP,
                            GROUP_APPS,
                            "app:" + app.pkg,
                            labels.get(app),
                            "",
                            app.pkg,
                            null,
                            null,
                            null,
                            app,
                            0));
        }
        return out;
    }

    private static ArrayList<Hit> programmes(List<Programme> programmes, String q) {
        ArrayList<Hit> out = new ArrayList<>();
        if (programmes == null) return out;
        Set<String> seen = new HashSet<>();
        for (Programme p : programmes) {
            if (p == null || p.pkg == null || p.pkg.isEmpty()) continue;
            if (p.intentUri == null || p.intentUri.isEmpty()) continue;
            String title = clean(p.title);
            if (title.isEmpty()) title = clean(p.appLabel);
            if (title.isEmpty()) continue;
            String text = join(title, p.episodeTitle, p.appLabel);
            int score = AppSearch.score(q, text, p.pkg);
            if (score < 0) continue;
            String id = clean(p.id);
            String key = "tv:" + p.pkg + ":" + (id.isEmpty() ? title : id);
            if (!seen.add(key)) continue;
            out.add(
                    new Hit(
                            KIND_PROGRAMME,
                            GROUP_PROGRAMMES,
                            key,
                            title,
                            join(p.appLabel, p.episodeTitle),
                            p.pkg,
                            p.intentUri,
                            null,
                            null,
                            null,
                            score));
        }
        sort(out);
        return out;
    }

    private static ArrayList<Hit> settings(List<Setting> settings, List<Action> actions, String q) {
        ArrayList<Hit> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (settings != null) {
            for (Setting s : settings) {
                if (s == null || s.rowId == null || s.rowId.isEmpty()) continue;
                String title = clean(s.title);
                if (title.isEmpty()) continue;
                int score = AppSearch.score(q, join(title, s.sectionTitle), "");
                if (score < 0 || !seen.add("set:" + s.rowId)) continue;
                out.add(
                        new Hit(
                                KIND_SETTING,
                                GROUP_SETTINGS,
                                "set:" + s.rowId,
                                title,
                                clean(s.sectionTitle),
                                null,
                                null,
                                s.rowId,
                                null,
                                null,
                                score));
            }
        }
        if (actions != null) {
            for (Action a : actions) {
                if (a == null || a.id == null || a.id.isEmpty()) continue;
                String title = clean(a.title);
                if (title.isEmpty()) continue;
                int score = AppSearch.score(q, join(title, a.detail), "");
                if (score < 0 || !seen.add("act:" + a.id)) continue;
                out.add(
                        new Hit(
                                KIND_ACTION,
                                GROUP_SETTINGS,
                                "act:" + a.id,
                                title,
                                clean(a.detail),
                                null,
                                null,
                                null,
                                a.id,
                                null,
                                score));
            }
        }
        sort(out);
        return out;
    }

    private static void sort(ArrayList<Hit> hits) {
        hits.sort((a, b) -> {
            if (a.score != b.score) return Integer.compare(b.score, a.score);
            int byLabel = a.label.compareToIgnoreCase(b.label);
            return byLabel != 0 ? byLabel : a.key.compareTo(b.key);
        });
    }

    private static String join(String... parts) {
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            String text = clean(part);
            if (text.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(text);
        }
        return out.toString();
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }
}
