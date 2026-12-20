package dev.madusha.shangos;

import java.util.Locale;

/** Pure playback-time arithmetic and wording shared by the Now Playing widget and Home. */
final class Playback {
    private Playback() {}

    /** The current position: extrapolated while playing (the media state's clock is elapsed ms). */
    static long position(
            boolean playing,
            long statePosition,
            long lastUpdateElapsed,
            float speed,
            long nowElapsed,
            long duration) {
        long p = statePosition;
        if (playing && lastUpdateElapsed > 0)
            p += (long) ((nowElapsed - lastUpdateElapsed) * speed);
        if (duration > 0) p = Math.max(0, Math.min(duration, p));
        else p = Math.max(0, p);
        return p;
    }

    /** Position over duration as a 0..1 fraction, or 0 when there is no duration. */
    static float progress(long position, long duration) {
        return duration <= 0 ? 0 : Math.max(0, Math.min(1, position / (float) duration));
    }

    /** "m:ss" (or "h:mm:ss" past an hour). */
    static String time(long ms) {
        long s = Math.max(0, ms) / 1000;
        return s >= 3600
                ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    /** "m:ss / m:ss" for the now-playing line, or empty when there is no duration. */
    static String paired(long position, long duration) {
        if (duration <= 0) return "";
        long p = Math.max(0, Math.min(duration, position));
        return time(p) + " / " + time(duration);
    }
}
