package dev.madusha.shangos;

import java.time.LocalDateTime;

/**
 * Pure Kids time-limit rules: a per-kid weekday/weekend allowance, an optional bedtime window and a
 * weekday mask. Kept free of Android classes so it is unit tested.
 *
 * <p>A configuration is five small integers encoded as one canonical string ({@code
 * w=120;e=180;d=31} plus {@code ;b=1230-420} when bedtime is on): weekday allowance minutes,
 * weekend allowance minutes (both 0 = no limit), the weekday mask (bit 0 Monday … bit 6 Sunday) and
 * the bedtime window as minutes since local midnight. Every value is clamped to its valid range; a
 * malformed string decodes to {@link Config#OFF} rather than throwing or locking a child out.
 * Bedtime supports overnight windows (start greater than end) and is off when start equals end.
 *
 * <p>Evaluation takes a local wall-clock {@link LocalDateTime} (so days, weekdays and DST changes
 * follow the device's calendar, never a zone-less epoch hack) and how long the child has already
 * used the device today. Usage is per local day: {@link #usedTodayMillis} discards a cached value
 * from an earlier day and keeps a future one (a backwards clock cannot reset the allowance).
 * Bedtime wins over the daily allowance when both apply, because the clock is the clearer reason.
 *
 * <p>DST is the wall clock's: on a spring-forward day the bedtime window and the weekday are the
 * ones the child sees, while the used time is elapsed foreground time (a 23-hour day still resets
 * at local midnight). The allowance is minutes of real use, not clock arithmetic.
 */
final class KidLimits {
    private KidLimits() {}

    static final int MINUTES_PER_DAY = 24 * 60;
    static final int MAX_ALLOWANCE = MINUTES_PER_DAY;
    static final int DAYS_MASK = 0x7F;
    static final int DEFAULT_WEEKDAY_MASK = 0x1F; // Monday..Friday
    static final int MAX_ENCODED = 64;

    enum State {
        DISABLED,
        ALLOWED,
        DAILY_LIMIT_REACHED,
        BEDTIME
    }

    /** One immutable, always-valid configuration; raw values are clamped on construction. */
    static final class Config {
        static final Config OFF = new Config(0, 0, 0, 0, DEFAULT_WEEKDAY_MASK);

        final int weekdayMinutes;
        final int weekendMinutes;
        final int bedtimeStart;
        final int bedtimeEnd;
        final int weekdayMask;

        Config(
                int weekdayMinutes,
                int weekendMinutes,
                int bedtimeStart,
                int bedtimeEnd,
                int weekdayMask) {
            this.weekdayMinutes = clamp(weekdayMinutes, 0, MAX_ALLOWANCE);
            this.weekendMinutes = clamp(weekendMinutes, 0, MAX_ALLOWANCE);
            this.bedtimeStart = clamp(bedtimeStart, 0, MINUTES_PER_DAY - 1);
            this.bedtimeEnd = clamp(bedtimeEnd, 0, MINUTES_PER_DAY - 1);
            this.weekdayMask = weekdayMask & DAYS_MASK;
        }

        /** The same allowance every day. */
        static Config daily(int minutes) {
            return new Config(minutes, minutes, 0, 0, DEFAULT_WEEKDAY_MASK);
        }

        /** A bedtime window; equal start and end turns it off. */
        Config withBedtime(int start, int end) {
            return new Config(weekdayMinutes, weekendMinutes, start, end, weekdayMask);
        }

        Config withWeekdayMask(int mask) {
            return new Config(weekdayMinutes, weekendMinutes, bedtimeStart, bedtimeEnd, mask);
        }

        boolean bedtimeOn() {
            return bedtimeStart != bedtimeEnd;
        }

        boolean enabled() {
            return weekdayMinutes > 0 || weekendMinutes > 0 || bedtimeOn();
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Config)) return false;
            Config c = (Config) other;
            return weekdayMinutes == c.weekdayMinutes
                    && weekendMinutes == c.weekendMinutes
                    && bedtimeStart == c.bedtimeStart
                    && bedtimeEnd == c.bedtimeEnd
                    && weekdayMask == c.weekdayMask;
        }

        @Override
        public int hashCode() {
            int h = weekdayMinutes;
            h = 31 * h + weekendMinutes;
            h = 31 * h + bedtimeStart;
            h = 31 * h + bedtimeEnd;
            h = 31 * h + weekdayMask;
            return h;
        }
    }

    /** The evaluated state at one local moment. */
    static final class Result {
        final State state;

        /** Allowance or block seconds left, or -1 when unlimited/unknown. */
        final int remainingSeconds;

        /** Minute of day the current block ends (bedtime end or 1440 at midnight), or -1. */
        final int endsAtMinuteOfDay;

        Result(State state, int remainingSeconds, int endsAtMinuteOfDay) {
            this.state = state;
            this.remainingSeconds = remainingSeconds;
            this.endsAtMinuteOfDay = endsAtMinuteOfDay;
        }

        boolean blocked() {
            return state == State.DAILY_LIMIT_REACHED || state == State.BEDTIME;
        }

        /** Whole minutes left rounded up (0 when none or unknown). */
        int remainingMinutes() {
            if (remainingSeconds <= 0) return 0;
            return (remainingSeconds + 59) / 60;
        }
    }

    // ---- canonical codec ----

    static String encode(Config config) {
        Config c = config == null ? Config.OFF : config;
        StringBuilder out = new StringBuilder();
        out.append("w=").append(c.weekdayMinutes);
        out.append(";e=").append(c.weekendMinutes);
        out.append(";d=").append(c.weekdayMask);
        if (c.bedtimeOn())
            out.append(";b=").append(c.bedtimeStart).append('-').append(c.bedtimeEnd);
        return out.toString();
    }

    /** Strict, safe decode: any malformed field rejects the whole string and returns OFF. */
    static Config decode(String text) {
        if (text == null || text.isEmpty() || text.length() > MAX_ENCODED) return Config.OFF;
        int weekday = 0, weekend = 0, mask = DEFAULT_WEEKDAY_MASK, start = 0, end = 0;
        boolean hasWeekday = false, hasWeekend = false, hasMask = false, hasBedtime = false;
        for (String part : text.split(";", -1)) {
            int eq = part.indexOf('=');
            if (eq <= 0 || eq == part.length() - 1) return Config.OFF;
            String key = part.substring(0, eq);
            String value = part.substring(eq + 1);
            if ("w".equals(key) && !hasWeekday) {
                weekday = number(value);
                if (weekday < 0 || weekday > MAX_ALLOWANCE) return Config.OFF;
                hasWeekday = true;
            } else if ("e".equals(key) && !hasWeekend) {
                weekend = number(value);
                if (weekend < 0 || weekend > MAX_ALLOWANCE) return Config.OFF;
                hasWeekend = true;
            } else if ("d".equals(key) && !hasMask) {
                mask = number(value);
                if (mask < 0 || mask > DAYS_MASK) return Config.OFF;
                hasMask = true;
            } else if ("b".equals(key) && !hasBedtime) {
                int dash = value.indexOf('-');
                if (dash <= 0 || dash != value.lastIndexOf('-') || dash == value.length() - 1)
                    return Config.OFF;
                start = number(value.substring(0, dash));
                end = number(value.substring(dash + 1));
                if (start < 0 || start >= MINUTES_PER_DAY || end < 0 || end >= MINUTES_PER_DAY)
                    return Config.OFF;
                hasBedtime = true;
            } else {
                return Config.OFF;
            }
        }
        return new Config(weekday, weekend, start, end, mask);
    }

    /** True when the text is exactly what {@link #encode} writes for its decoded config. */
    static boolean isCanonical(String text) {
        return text != null && !text.isEmpty() && encode(decode(text)).equals(text);
    }

    /** A non-negative decimal without sign, spaces or redundant leading zeros; -1 when invalid. */
    private static int number(String text) {
        if (text.isEmpty() || text.length() > 4) return -1;
        if (text.length() > 1 && text.charAt(0) == '0') return -1;
        int value = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') return -1;
            value = value * 10 + (c - '0');
        }
        return value;
    }

    // ---- evaluation ----

    /** True when {@code dayOfWeek} (1 = Monday … 7 = Sunday) is inside the weekday mask. */
    static boolean isWeekday(int dayOfWeek, int weekdayMask) {
        if (dayOfWeek < 1 || dayOfWeek > 7) return false;
        return ((weekdayMask & DAYS_MASK) & (1 << (dayOfWeek - 1))) != 0;
    }

    /** The allowance for a day: weekday minutes inside the mask, weekend minutes outside it. */
    static int allowanceMinutes(Config config, int dayOfWeek) {
        Config c = config == null ? Config.OFF : config;
        return isWeekday(dayOfWeek, c.weekdayMask) ? c.weekdayMinutes : c.weekendMinutes;
    }

    /** Evaluates the config at a local wall-clock moment against today's used milliseconds. */
    static Result evaluate(Config config, LocalDateTime now, long usedMillisToday) {
        Config c = config == null ? Config.OFF : config;
        if (now == null || !c.enabled()) return new Result(State.DISABLED, -1, -1);
        int minute = now.getHour() * 60 + now.getMinute();
        int second = now.getSecond();
        if (c.bedtimeOn() && inBedtime(c, minute)) {
            int untilEnd = c.bedtimeEnd - minute;
            if (untilEnd <= 0) untilEnd += MINUTES_PER_DAY;
            int seconds = Math.max(1, untilEnd * 60 - second);
            return new Result(State.BEDTIME, seconds, c.bedtimeEnd);
        }
        int allowance = allowanceMinutes(c, now.getDayOfWeek().getValue());
        if (allowance <= 0) return new Result(State.ALLOWED, -1, -1);
        long usedSeconds = Math.max(0L, usedMillisToday) / 1000L;
        long remaining = allowance * 60L - usedSeconds;
        if (remaining <= 0) {
            int untilMidnight = MINUTES_PER_DAY - minute;
            int seconds = Math.max(1, untilMidnight * 60 - second);
            return new Result(State.DAILY_LIMIT_REACHED, seconds, MINUTES_PER_DAY);
        }
        return new Result(State.ALLOWED, (int) Math.min(Integer.MAX_VALUE, remaining), -1);
    }

    private static boolean inBedtime(Config c, int minute) {
        if (c.bedtimeStart < c.bedtimeEnd) return minute >= c.bedtimeStart && minute < c.bedtimeEnd;
        return minute >= c.bedtimeStart || minute < c.bedtimeEnd;
    }

    /**
     * Today's used milliseconds from a cached reading: a reading from an earlier local day resets
     * to 0 (usage resets at midnight), while a same-day or future-day reading is kept so a
     * backwards clock cannot hand back a fresh allowance.
     */
    static long usedTodayMillis(long usedMillis, long usageEpochDay, long todayEpochDay) {
        if (usedMillis <= 0) return 0;
        return usageEpochDay < todayEpochDay ? 0 : usedMillis;
    }

    /**
     * Today's used millis for enforcement: the cached reading (an earlier day resets to 0, a
     * same-day or future reading is kept so a backwards clock cannot hand back a fresh allowance)
     * plus the foreground time elapsed since that reading. A negative elapsed time adds nothing.
     */
    static long estimatedUsedMillis(
            long usedMillis, long usageEpochDay, long todayEpochDay, long elapsedMillis) {
        if (usageEpochDay < todayEpochDay) return 0;
        return usedTodayMillis(usedMillis, usageEpochDay, todayEpochDay)
                + Math.max(0L, elapsedMillis);
    }

    /** "20:30" for a minute of the day, through the localized clock resource. */
    static String clockText(Words words, int minuteOfDay) {
        if (words == null) return "";
        int minute = clamp(minuteOfDay, 0, MINUTES_PER_DAY - 1);
        return words.stringName("kid_limits_clock", minute / 60, minute % 60);
    }

    // ---- words ----

    /** The user-facing line for a result, through resource names only. */
    static String remainingText(Words words, Result result) {
        if (words == null || result == null) return "";
        switch (result.state) {
            case DISABLED:
                return words.stringName("kid_limits_off");
            case BEDTIME:
                return words.stringName("kid_limits_bedtime");
            case DAILY_LIMIT_REACHED:
                return words.stringName("kid_limits_reached");
            default:
                return allowedText(words, result.remainingSeconds);
        }
    }

    private static String allowedText(Words words, int seconds) {
        if (seconds < 0) return words.stringName("kid_limits_off");
        if (seconds > 0 && seconds < 60) return words.stringName("kid_limits_less_than_minute");
        int minutes = (seconds + 59) / 60;
        if (minutes <= 0) return words.stringName("kid_limits_less_than_minute");
        int hours = minutes / 60;
        int rest = minutes % 60;
        if (hours == 0) return words.pluralName("kid_limits_minutes_left", minutes, minutes);
        if (rest == 0) return words.pluralName("kid_limits_hours_left", hours, hours);
        return words.stringName("kid_limits_hours_minutes_left", hours, rest);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
