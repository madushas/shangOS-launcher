package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Pure configuration of the Content first rows. Available ids are {@link #CONTINUE} (Now Playing
 * and programmes), {@link #RECENT} (recently opened apps) and {@link #APPS} (the app shelf); the
 * default {@code continue,apps} keeps the 0.8.4 look. Saved comma-separated; {@code apps} is always
 * required and ordering of the enabled rows is preserved.
 */
final class HomeRows {
    private HomeRows() {}

    static final String CONTINUE = "continue", RECENT = "recent", APPS = "apps";

    static ArrayList<String> defaultRows() {
        return new ArrayList<>(Arrays.asList(CONTINUE, APPS));
    }

    /** Trimmed, lowercased, unknown/duplicates dropped; empty/null use the default. */
    static ArrayList<String> parse(String saved) {
        if (saved == null || saved.trim().isEmpty()) return defaultRows();
        ArrayList<String> out = new ArrayList<>();
        for (String part : saved.split("[,\n\r]+")) {
            String row = part.trim().toLowerCase(Locale.ROOT);
            if (!known(row) || out.contains(row)) continue;
            out.add(row);
        }
        if (!out.contains(APPS)) out.add(APPS);
        return out;
    }

    /** Canonical comma-separated form; null/empty means the default rows. */
    static String serialize(List<String> rows) {
        return String.join(",", normalizeList(rows));
    }

    private static ArrayList<String> normalizeList(List<String> rows) {
        if (rows == null || rows.isEmpty()) return defaultRows();
        ArrayList<String> out = new ArrayList<>();
        for (String raw : rows) {
            if (raw == null) continue;
            String row = raw.trim().toLowerCase(Locale.ROOT);
            if (!known(row) || out.contains(row)) continue;
            out.add(row);
        }
        if (!out.contains(APPS)) out.add(APPS);
        return out;
    }

    static String normalize(String saved) {
        return serialize(parse(saved));
    }

    /** The enabled rows in order (always includes {@link #APPS}). */
    static ArrayList<String> rows(String saved) {
        return parse(saved);
    }

    /** The enabled card-rail rows in saved order ({@link #CONTINUE} / {@link #RECENT}). */
    static ArrayList<String> railRows(String saved) {
        ArrayList<String> out = new ArrayList<>();
        for (String row : parse(saved))
            if (CONTINUE.equals(row) || RECENT.equals(row)) out.add(row);
        return out;
    }

    /** True when the Continue watching row is enabled. */
    static boolean hasContinue(String saved) {
        return parse(saved).contains(CONTINUE);
    }

    /** True when the separate recently-opened-apps row is enabled. */
    static boolean hasRecent(String saved) {
        return parse(saved).contains(RECENT);
    }

    /** True when both card rails exist, so their vertical order can be swapped. */
    static boolean canSwap(String saved) {
        ArrayList<String> rows = parse(saved);
        return rows.contains(CONTINUE) && rows.contains(RECENT);
    }

    /**
     * Returns {@code saved} with rail {@code row} enabled or disabled. Disabling removes its token
     * ({@code apps} can never be removed). Enabling inserts it right before {@code apps}, which
     * keeps the existing order and makes {@code continue,apps} plus recently become {@code
     * continue,recent,apps}; an already-enabled row keeps its place.
     */
    static String enabled(String saved, String row, boolean on) {
        if (!CONTINUE.equals(row) && !RECENT.equals(row)) return normalize(saved);
        ArrayList<String> rows = parse(saved);
        if (on) {
            if (rows.contains(row)) return serialize(rows);
            int at = rows.indexOf(APPS);
            rows.add(at < 0 ? rows.size() : at, row);
            return serialize(rows);
        }
        rows.remove(row);
        return serialize(rows);
    }

    /** Swaps the positions of {@link #CONTINUE} and {@link #RECENT} when both are enabled. */
    static String swapRails(String saved) {
        ArrayList<String> rows = parse(saved);
        int a = rows.indexOf(CONTINUE), b = rows.indexOf(RECENT);
        if (a >= 0 && b >= 0) {
            rows.set(a, RECENT);
            rows.set(b, CONTINUE);
        }
        return serialize(rows);
    }

    /** The default rows ({@code continue,apps}) as their canonical saved string. */
    static String reset() {
        return serialize(defaultRows());
    }

    /**
     * Human summary of the enabled rows in order, e.g. "Continue + Apps" or "Continue + Recently +
     * Apps" (Settings, Home rows).
     */
    static String summary(Words words, String saved) {
        String out = "";
        for (String row : parse(saved)) {
            String label =
                    words.stringName(
                            CONTINUE.equals(row)
                                    ? "home_rows_name_continue"
                                    : RECENT.equals(row)
                                            ? "home_rows_name_recent"
                                            : "home_rows_name_apps");
            out = out.isEmpty() ? label : words.stringName("home_rows_summary_join", out, label);
        }
        return out;
    }

    private static boolean known(String row) {
        return CONTINUE.equals(row) || RECENT.equals(row) || APPS.equals(row);
    }
}
