package dev.madusha.shangos;

/**
 * The words for "where you were" in a show or film: "Continue: Stranger Things · S4 E3 · 18 min
 * left". Pure, so unit tested; every user-visible word comes from string resources through {@link
 * Words}.
 */
final class Resume {
    private Resume() {}

    /** Android TV's {@code watch_next_type} values. */
    static final int CONTINUE = 0, NEXT = 1, NEW = 2, WATCHLIST = 3;

    /** {@code a · b}, or whichever of the two is not empty. */
    static String join(String a, String b) {
        return a == null || a.isEmpty()
                ? (b == null ? "" : b)
                : b == null || b.isEmpty() ? a : a + " · " + b;
    }

    /** "18 min left", "1 h 5 min left". */
    static String left(Words words, long millis) {
        long m = Math.max(1, millis / 60000);
        if (m < 60) return words.pluralName("resume_min_left", (int) m, m);
        long h = m / 60, rest = m % 60;
        return rest > 0
                ? words.pluralName("resume_hours_minutes_left", (int) h, h, rest)
                : words.pluralName("resume_hours_left", (int) h, h);
    }

    /** "S4 E3", "Episode 3", or empty when the programme has no episode numbers. */
    static String episode(Words words, String season, String episode) {
        boolean s = season != null && !season.isEmpty(), e = episode != null && !episode.isEmpty();
        if (s && e) return words.stringName("resume_episode_code", season, episode);
        return e ? words.stringName("resume_episode_number", episode) : "";
    }

    /** True when the app recorded how far you got. */
    static boolean started(long position, long duration) {
        return duration > 0 && position > 0;
    }

    /** How far you got, 0 to 1, or -1 when unknown. */
    static float progress(long position, long duration) {
        return started(position, duration)
                ? Math.max(.03f, Math.min(1, position / (float) duration))
                : -1;
    }

    /** Empty when started, otherwise the kind of Watch Next entry (Next episode, New, Watchlist). */
    static String state(Words words, int type, boolean started) {
        if (started) return "";
        if (type == NEXT) return words.stringName("resume_next_episode");
        if (type == NEW) return words.stringName("resume_new");
        if (type == WATCHLIST) return words.stringName("resume_watchlist");
        return "";
    }

    /**
     * The hero line for a programme: what it is, which episode and how much is left. Empty when
     * the programme has no title (the caller then says when the app was last opened instead).
     */
    static String line(
            Words words,
            String title,
            String season,
            String episode,
            long position,
            long duration,
            int type) {
        if (title == null || title.isEmpty()) return "";
        boolean started = started(position, duration);
        String lead =
                words.stringName(
                        started || type == CONTINUE
                                ? "resume_continue"
                                : type == NEXT
                                        ? "resume_next_episode"
                                        : type == NEW ? "resume_new" : "resume_watchlist");
        String body =
                join(
                        join(title, episode(words, season, episode)),
                        started ? left(words, duration - position) : "");
        return words.stringName("resume_line", lead, body);
    }
}
