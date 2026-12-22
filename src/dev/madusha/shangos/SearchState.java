package dev.madusha.shangos;

/**
 * The words and Enter/OK decision of the unified search overlay. Pure, so empty-query, count,
 * empty-message, group titles and very long/punctuation/unicode queries are unit tested; the words
 * come from string resources through {@link Words}.
 */
final class SearchState {
    /** What OK/Enter in the search field does with {@code count} results. */
    static final int ENTER_STAY = 0, ENTER_LAUNCH = 1, ENTER_FOCUS_FIRST = 2;

    /** Longest query shown in the empty message, in code points, before an ellipsis. */
    static final int MAX_QUERY_SHOWN = 60;

    private SearchState() {}

    /** "1 result" or "N results". */
    static String countLabel(Words words, int count) {
        return words.pluralName("search_result_count", count, count);
    }

    /** The honest message when there are no results: nothing installed, or no match for a query. */
    static String emptyMessage(Words words, String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) return words.stringName("search_no_apps_installed");
        if (q.codePointCount(0, q.length()) > MAX_QUERY_SHOWN)
            q = q.substring(0, q.offsetByCodePoints(0, MAX_QUERY_SHOWN - 1)) + "\u2026";
        return words.stringName("search_no_match", q);
    }

    /**
     * The header status line: "Loading…" while the installed list is read, the result count when
     * there are results (or when the query is empty, including zero results), and blank when a
     * query has no matches (the list shows {@link #emptyMessage}).
     */
    static String status(Words words, boolean loaded, String query, int count) {
        if (!loaded) return words.stringName("search_loading");
        if (count > 0) return countLabel(words, count);
        // The bounded query is what is matched, so a huge paste cannot turn into "all results".
        return SearchIndex.query(query).isEmpty() ? countLabel(words, 0) : "";
    }

    /** The resource name of the title above a result group (see {@link SearchIndex.Group#id}). */
    static String groupTitleKey(String groupId) {
        if (SearchIndex.GROUP_PROGRAMMES.equals(groupId)) return "search_group_programmes";
        if (SearchIndex.GROUP_SETTINGS.equals(groupId)) return "search_group_settings";
        return "search_group_apps";
    }

    /**
     * OK/Enter in the field: launch a sole result, focus the first result, or stay in the field.
     */
    static int enterAction(int count) {
        if (count <= 0) return ENTER_STAY;
        return count == 1 ? ENTER_LAUNCH : ENTER_FOCUS_FIRST;
    }
}
