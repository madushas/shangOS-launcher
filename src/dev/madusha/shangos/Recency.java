package dev.madusha.shangos;

/**
 * "Opened 2 hours ago": the true line under the focused app, from the times shangOS itself
 * recorded. Pure, so unit tested; the words come from string resources through {@link Words}.
 */
final class Recency {
    private Recency() {}

    private static final long MINUTE = 60_000L, HOUR = 60 * MINUTE, DAY = 24 * HOUR;

    /**
     * When {@code pkg} was last opened from shangOS, or 0 if never. {@code recent} is the saved
     * list: comma-separated {@code package:epochMillis} entries, newest first.
     */
    static long lastOpened(String recent, String pkg) {
        if (recent == null) return 0;
        for (String entry : recent.split(",")) {
            int colon = entry.lastIndexOf(':');
            if (colon <= 0 || !entry.substring(0, colon).equals(pkg)) continue;
            try {
                return Math.max(0, Long.parseLong(entry.substring(colon + 1)));
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }

    static String describe(Words words, long now, long then) {
        if (then <= 0) return words.stringName("recency_never");
        long age = now - then;
        if (age < 0 || age < MINUTE) return words.stringName("recency_just_now");
        if (age < HOUR) {
            int minutes = (int) (age / MINUTE);
            return words.pluralName("recency_minutes", minutes, minutes);
        }
        if (age < DAY) {
            int hours = (int) (age / HOUR);
            return words.pluralName("recency_hours", hours, hours);
        }
        if (age < 2 * DAY) return words.stringName("recency_yesterday");
        if (age < 30 * DAY) {
            int days = (int) (age / DAY);
            return words.pluralName("recency_days", days, days);
        }
        return words.stringName("recency_over_month");
    }
}
