package dev.madusha.shangos;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Pure app search and filtering for the All apps search overlay. Queries and labels are trimmed,
 * lowercased, accent-folded and whitespace-collapsed before matching; matches are ordered by score
 * then case-insensitive label then package. No result cap (the tile grid recycles its views).
 */
final class AppSearch {
    private AppSearch() {}

    /** Trim, lowercase (Locale.ROOT), fold diacritics and collapse whitespace; null becomes "". */
    static String normalize(String query) {
        if (query == null) return "";
        String lower = query.toLowerCase(Locale.ROOT).trim();
        if (lower.isEmpty()) return "";
        String decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD);
        StringBuilder out = new StringBuilder(decomposed.length());
        boolean pendingSpace = false;
        for (int i = 0; i < decomposed.length(); ) {
            int cp = decomposed.codePointAt(i);
            i += Character.charCount(cp);
            int type = Character.getType(cp);
            if (type == Character.NON_SPACING_MARK
                    || type == Character.COMBINING_SPACING_MARK
                    || type == Character.ENCLOSING_MARK) continue;
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                if (out.length() > 0) pendingSpace = true;
                continue;
            }
            if (pendingSpace) {
                out.append(' ');
                pendingSpace = false;
            }
            out.appendCodePoint(cp);
        }
        return out.toString();
    }

    /**
     * Match score for already or un-normalized inputs: -1 no match; 0 empty query; 1 package
     * substring; 2 label substring; 3 label word start; 4 label starts with.
     */
    static int score(String query, String label, String pkg) {
        return scoreNormalized(normalize(query), label, pkg);
    }

    /** Match score for a query already passed through {@link #normalize}. */
    private static int scoreNormalized(String q, String label, String pkg) {
        if (q.isEmpty()) return 0;
        String l = normalize(label);
        if (l.startsWith(q)) return 4;
        if (hasWordStart(l, q)) return 3;
        if (l.contains(q)) return 2;
        String p = normalize(pkg);
        if (p.contains(q)) return 1;
        return -1;
    }

    private static boolean hasWordStart(String text, String query) {
        int from = 0;
        while (from <= text.length() - query.length()) {
            int at = text.indexOf(query, from);
            if (at < 0) return false;
            if (at > 0) {
                int before = text.codePointBefore(at);
                if (!Character.isLetterOrDigit(before)) return true;
            }
            from = at + 1;
        }
        return false;
    }

    /**
     * Apps matching {@code query} sorted by score (best first), then case-insensitive label, then
     * package. An empty query returns every app sorted by label. Does not mutate its input.
     */
    static ArrayList<App> search(List<App> apps, String query, Function<App, String> labelOf) {
        return searchNormalized(apps, normalize(query), labelOf);
    }

    /**
     * Like {@link #search}, with {@code normalizedQuery} already passed through {@link #normalize}
     * so a live search does not normalize the query once per app.
     */
    static ArrayList<App> searchNormalized(
            List<App> apps, String normalizedQuery, Function<App, String> labelOf) {
        ArrayList<App> out = new ArrayList<>();
        if (apps == null) return out;
        String q = normalizedQuery == null ? "" : normalizedQuery;
        ArrayList<Scored> hits = new ArrayList<>();
        for (App app : apps) {
            if (app == null) continue;
            String label = labelOf == null ? app.label : labelOf.apply(app);
            if (label == null) label = "";
            String pkg = app.pkg == null ? "" : app.pkg;
            int score = scoreNormalized(q, label, pkg);
            if (score >= 0) hits.add(new Scored(app, score, label));
        }
        hits.sort(
                (a, b) -> {
                    if (a.score != b.score) return Integer.compare(b.score, a.score);
                    int byLabel = a.label.compareToIgnoreCase(b.label);
                    if (byLabel != 0) return byLabel;
                    return a.app.pkg == null
                            ? (b.app.pkg == null ? 0 : -1)
                            : (b.app.pkg == null ? 1 : a.app.pkg.compareTo(b.app.pkg));
                });
        for (Scored hit : hits) out.add(hit.app);
        return out;
    }

    private static final class Scored {
        final App app;
        final int score;
        final String label;

        Scored(App app, int score, String label) {
            this.app = app;
            this.score = score;
            this.label = label;
        }
    }
}
