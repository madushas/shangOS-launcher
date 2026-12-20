package dev.madusha.shangos;

/**
 * The words and Enter/OK decision of the All apps search overlay. Pure, so empty-query, count,
 * empty-message and very long/punctuation/unicode queries are unit tested.
 */
final class SearchState {
    /** What OK/Enter in the search field does with {@code count} results. */
    static final int ENTER_STAY = 0, ENTER_LAUNCH = 1, ENTER_FOCUS_FIRST = 2;

    static final String LOADING = "Loading apps\u2026";

    /** Longest query shown in the empty message, in code points, before an ellipsis. */
    static final int MAX_QUERY_SHOWN = 60;

    private SearchState() {}

    /** "1 app" or "N apps". */
    static String countLabel(int count) {
        return count == 1 ? "1 app" : count + " apps";
    }

    /** The honest message when there are no results: all apps missing, or no match for a query. */
    static String emptyMessage(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) return "No apps installed.";
        if (q.codePointCount(0, q.length()) > MAX_QUERY_SHOWN)
            q = q.substring(0, q.offsetByCodePoints(0, MAX_QUERY_SHOWN - 1)) + "\u2026";
        return "No apps match \"" + q + "\"";
    }

    /**
     * The header status line: "Loading apps..." while the installed list is read, the result count
     * when there are results (or when the query is empty, including zero apps), and blank when a
     * query has no matches (the grid shows {@link #emptyMessage}).
     */
    static String status(boolean loaded, String query, int count) {
        if (!loaded) return LOADING;
        if (count > 0) return countLabel(count);
        return AppSearch.normalize(query).isEmpty() ? countLabel(0) : "";
    }

    /**
     * OK/Enter in the field: launch a sole result, focus the first result, or stay in the field.
     */
    static int enterAction(int count) {
        if (count <= 0) return ENTER_STAY;
        return count == 1 ? ENTER_LAUNCH : ENTER_FOCUS_FIRST;
    }
}
