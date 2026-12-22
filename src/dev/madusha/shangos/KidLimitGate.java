package dev.madusha.shangos;

import java.time.LocalDateTime;

/**
 * The pure decision behind Kids time limits: what {@link KidLimits} says now, plus a parent's
 * temporary override. No Android classes, so every boundary is unit tested.
 *
 * <p>An {@link Override} is extra time granted after an adult PIN: it lives only in process memory
 * (see {@code KidLock}), is keyed by profile and expires at a monotonic timestamp, so a force-stop,
 * a reboot or process death loses it exactly as the plan asks. While it is active the child is
 * allowed through even at bedtime or past the daily allowance; at the exact expiry instant it is no
 * longer active and the normal rules apply again.
 *
 * <p>Missing usage data never blocks a child by itself: with {@code usageKnown} false the daily
 * allowance cannot be judged and is treated as allowed, while bedtime (which needs only the clock)
 * still applies. The caller decides whether limits run at all when usage access is not granted.
 */
final class KidLimitGate {
    private KidLimitGate() {}

    /** Minutes a parent unlock grants. */
    static final int DEFAULT_OVERRIDE_MINUTES = 15;

    /** What the gate decided at one moment. */
    enum State {
        ALLOWED,
        BLOCKED_DAILY_LIMIT,
        BLOCKED_BEDTIME,
        DISABLED
    }

    /** A parent's extra time: an expiry on the monotonic clock and how much was granted. */
    static final class Override {
        static final Override NONE = new Override(0, 0);

        final long expiresAtMillis;
        final int minutes;

        Override(long expiresAtMillis, int minutes) {
            this.expiresAtMillis = Math.max(0L, expiresAtMillis);
            this.minutes = Math.max(0, minutes);
        }

        static Override until(long expiresAtMillis, int minutes) {
            return expiresAtMillis <= 0 ? NONE : new Override(expiresAtMillis, minutes);
        }

        boolean active(long nowMillis) {
            return expiresAtMillis > nowMillis;
        }

        /** Whole seconds left, rounded up; 0 when expired. */
        int remainingSeconds(long nowMillis) {
            long left = expiresAtMillis - nowMillis;
            if (left <= 0) return 0;
            return (int) Math.min(Integer.MAX_VALUE, (left + 999) / 1000);
        }

        /** Whole minutes left, rounded up; 0 when expired. */
        int remainingMinutes(long nowMillis) {
            int seconds = remainingSeconds(nowMillis);
            return seconds <= 0 ? 0 : (seconds + 59) / 60;
        }
    }

    /** The evaluated answer: the state and the seconds it lasts. */
    static final class Decision {
        final State state;

        /** Seconds until the block ends or the override runs out, or -1 when unlimited/unknown. */
        final int remainingSeconds;

        /** Minute of day the current block ends (bedtime end or 1440), or -1. */
        final int endsAtMinuteOfDay;

        /** True while a parent override is what allowed this. */
        final boolean overridden;

        Decision(State state, int remainingSeconds, int endsAtMinuteOfDay, boolean overridden) {
            this.state = state;
            this.remainingSeconds = remainingSeconds;
            this.endsAtMinuteOfDay = endsAtMinuteOfDay;
            this.overridden = overridden;
        }

        boolean blocked() {
            return state == State.BLOCKED_DAILY_LIMIT || state == State.BLOCKED_BEDTIME;
        }

        /** Whole minutes left rounded up (0 when none or unknown). */
        int remainingMinutes() {
            if (remainingSeconds <= 0) return 0;
            return (remainingSeconds + 59) / 60;
        }
    }

    /**
     * Decides at local wall-clock {@code now} with today's used millis, whether that usage is
     * known, the parent override (never null; use {@link Override#NONE}) and the monotonic clock
     * the override expires on.
     */
    static Decision decide(
            KidLimits.Config config,
            LocalDateTime now,
            long usedMillisToday,
            boolean usageKnown,
            Override override,
            long nowMillis) {
        KidLimits.Config c = config == null ? KidLimits.Config.OFF : config;
        if (!c.enabled() || now == null) return new Decision(State.DISABLED, -1, -1, false);
        Override o = override == null ? Override.NONE : override;
        if (o.active(nowMillis))
            return new Decision(State.ALLOWED, o.remainingSeconds(nowMillis), -1, true);
        KidLimits.Result result = KidLimits.evaluate(c, now, usedMillisToday);
        switch (result.state) {
            case BEDTIME:
                return new Decision(
                        State.BLOCKED_BEDTIME,
                        result.remainingSeconds,
                        result.endsAtMinuteOfDay,
                        false);
            case DAILY_LIMIT_REACHED:
                if (!usageKnown) // never lock a child out because usage could not be read
                return new Decision(State.ALLOWED, -1, -1, false);
                return new Decision(
                        State.BLOCKED_DAILY_LIMIT,
                        result.remainingSeconds,
                        result.endsAtMinuteOfDay,
                        false);
            case DISABLED:
                return new Decision(State.DISABLED, -1, -1, false);
            case ALLOWED:
            default:
                return new Decision(State.ALLOWED, result.remainingSeconds, -1, false);
        }
    }

    /** The user-facing line for a decision, through resource names only. */
    static String text(Words words, Decision decision) {
        if (words == null || decision == null) return "";
        if (decision.overridden) {
            int minutes = decision.remainingMinutes();
            if (minutes <= 0) minutes = 1;
            return words.pluralName("kid_limits_override_minutes_left", minutes, minutes);
        }
        switch (decision.state) {
            case BLOCKED_BEDTIME:
                return words.stringName("kid_limits_bedtime");
            case BLOCKED_DAILY_LIMIT:
                return words.stringName("kid_limits_reached");
            case DISABLED:
                return words.stringName("kid_limits_off");
            case ALLOWED:
            default:
                return KidLimits.remainingText(
                        words,
                        new KidLimits.Result(
                                KidLimits.State.ALLOWED,
                                decision.remainingSeconds,
                                decision.endsAtMinuteOfDay));
        }
    }
}
