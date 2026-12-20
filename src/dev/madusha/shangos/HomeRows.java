package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.Arrays;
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
    static String serialize(java.util.List<String> rows) {
        return String.join(",", normalizeList(rows));
    }

    private static ArrayList<String> normalizeList(java.util.List<String> rows) {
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

    /** True when the separate recently-opened-apps row is enabled. */
    static boolean hasRecent(String saved) {
        return parse(saved).contains(RECENT);
    }

    private static boolean known(String row) {
        return CONTINUE.equals(row) || RECENT.equals(row) || APPS.equals(row);
    }
}
