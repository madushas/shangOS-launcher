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

    /**
     * Up Next's relative time: "Just now", "12 min ago", "2 h ago", "Yesterday", "3 days ago".
     * The plural quantity is always the count being formatted (hours use whole hours, not minutes).
     */
    static String upNextAgo(Words words, long now, long then) {
        long m = Math.max(0, (now - then) / MINUTE);
        if (m < 2) return words.stringName("upnext_just_now");
        if (m < 60) return words.pluralName("upnext_min_ago", (int) m, m);
        if (m < 1440) {
            int hours = (int) (m / 60);
            return words.pluralName("upnext_hour_ago", hours, hours);
        }
        long days = m / 1440;
        return days == 1
                ? words.stringName("upnext_yesterday")
                : words.pluralName("upnext_days_ago", (int) days, days);
    }

    /** Up Next's "Opened ..." phrase, using {@link #upNextAgo} and exact singular wording. */
    static String upNextOpened(Words words, long now, long then) {
        long m = Math.max(0, (now - then) / MINUTE);
        if (m < 2) return words.stringName("upnext_opened_just_now");
        if (m < 1440) return words.stringName("upnext_opened_ago", upNextAgo(words, now, then));
        if (m < 2880) return words.stringName("upnext_opened_yesterday");
        return words.stringName("upnext_opened_ago", upNextAgo(words, now, then));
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
