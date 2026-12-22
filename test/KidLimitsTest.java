package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.time.LocalDateTime;

public class KidLimitsTest {
    private static final Words W = TestStrings.words();

    private static LocalDateTime at(int year, int month, int day, int hour, int minute) {
        return LocalDateTime.of(year, month, day, hour, minute, 0);
    }

    private static final LocalDateTime MONDAY = at(2026, 6, 15, 10, 0); // a Monday
    private static final LocalDateTime SATURDAY = at(2026, 6, 20, 10, 0);

    private static KidLimits.Config weekdays(int weekdayMinutes, int weekendMinutes) {
        return new KidLimits.Config(
                weekdayMinutes, weekendMinutes, 0, 0, KidLimits.DEFAULT_WEEKDAY_MASK);
    }

    @Test
    public void codecRoundTripsAndRejectsMalformedText() {
        KidLimits.Config config = new KidLimits.Config(120, 180, 1230, 420, 31);
        String text = KidLimits.encode(config);
        assertEquals("w=120;e=180;d=31;b=1230-420", text);
        assertEquals(config, KidLimits.decode(text));
        assertTrue(KidLimits.isCanonical(text));
        assertEquals("w=60;e=60;d=31", KidLimits.encode(KidLimits.Config.daily(60)));
        assertEquals(
                "bedtime off is omitted",
                "w=1;e=2;d=3",
                KidLimits.encode(new KidLimits.Config(1, 2, 0, 0, 3)));
        assertEquals(KidLimits.Config.OFF, KidLimits.decode(null));
        assertEquals(KidLimits.Config.OFF, KidLimits.decode(""));
        for (String bad :
                new String[] {
                    "bogus",
                    "w=x;e=1;d=1",
                    "w=1;w=2;e=1;d=1",
                    "w=99999",
                    "w=1441",
                    "w=-1",
                    "w=01",
                    "d=128",
                    "d=-1",
                    "b=1",
                    "b=1440-1",
                    "b=1-1440",
                    "b=07-30",
                    "b=1-2-3",
                    "w=1;e=1;d=1;x=2",
                    "w=1;;e=1",
                    "w=1;e=1;d=1;"
                }) {
            assertEquals(bad, KidLimits.Config.OFF, KidLimits.decode(bad));
            assertFalse(bad, KidLimits.isCanonical(bad));
        }
        assertEquals(
                "out-of-range values are rejected, not clamped, by the strict codec",
                KidLimits.Config.OFF,
                KidLimits.decode("w=1441;e=0;d=31"));
    }

    @Test
    public void rawValuesAreClampedToTheirValidRange() {
        KidLimits.Config config = new KidLimits.Config(-5, 5000, -1, 99999, 0xFF);
        assertEquals(0, config.weekdayMinutes);
        assertEquals(KidLimits.MAX_ALLOWANCE, config.weekendMinutes);
        assertEquals(0, config.bedtimeStart);
        assertEquals(1439, config.bedtimeEnd);
        assertEquals(KidLimits.DAYS_MASK, config.weekdayMask);
        assertTrue(config.bedtimeOn());
        assertTrue(config.enabled());
    }

    @Test
    public void nothingConfiguredIsDisabled() {
        assertEquals(
                KidLimits.State.DISABLED,
                KidLimits.evaluate(KidLimits.Config.OFF, MONDAY, 0).state);
        assertEquals(KidLimits.State.DISABLED, KidLimits.evaluate(null, MONDAY, 0).state);
        assertEquals(
                "a mask alone limits nothing",
                KidLimits.State.DISABLED,
                KidLimits.evaluate(weekdays(0, 0), MONDAY, 0).state);
        assertEquals(
                KidLimits.State.DISABLED,
                KidLimits.evaluate(KidLimits.Config.daily(60), null, 0).state);
        KidLimits.Result off = KidLimits.evaluate(KidLimits.Config.OFF, MONDAY, 0);
        assertEquals(-1, off.remainingSeconds);
        assertEquals(-1, off.endsAtMinuteOfDay);
        assertFalse(off.blocked());
    }

    @Test
    public void allowanceUsesTheWeekdayMask() {
        KidLimits.Config config = weekdays(60, 120);
        KidLimits.Result monday = KidLimits.evaluate(config, MONDAY, 10 * 60000L);
        assertEquals(KidLimits.State.ALLOWED, monday.state);
        assertEquals(50 * 60, monday.remainingSeconds);
        assertEquals(50, monday.remainingMinutes());
        assertEquals(-1, monday.endsAtMinuteOfDay);
        assertEquals(120 * 60, KidLimits.evaluate(config, SATURDAY, 0).remainingSeconds);
        assertEquals(
                "mask 0 makes every day a weekend day",
                120,
                KidLimits.allowanceMinutes(config.withWeekdayMask(0), 1));
        assertEquals(60, KidLimits.allowanceMinutes(config, 5));
        assertEquals(120, KidLimits.allowanceMinutes(config, 6));
    }

    @Test
    public void weekdayMaskIsStrictAboutDayNumbers() {
        assertTrue(KidLimits.isWeekday(1, KidLimits.DEFAULT_WEEKDAY_MASK));
        assertTrue(KidLimits.isWeekday(5, KidLimits.DEFAULT_WEEKDAY_MASK));
        assertFalse(KidLimits.isWeekday(6, KidLimits.DEFAULT_WEEKDAY_MASK));
        assertFalse(KidLimits.isWeekday(7, KidLimits.DEFAULT_WEEKDAY_MASK));
        assertTrue(KidLimits.isWeekday(7, KidLimits.DAYS_MASK));
        assertFalse(KidLimits.isWeekday(0, KidLimits.DAYS_MASK));
        assertFalse(KidLimits.isWeekday(8, KidLimits.DAYS_MASK));
    }

    @Test
    public void reachingTheAllowanceBlocksUntilMidnight() {
        KidLimits.Config config = weekdays(60, 60);
        KidLimits.Result usedUp = KidLimits.evaluate(config, at(2026, 6, 15, 22, 0), 60 * 60000L);
        assertEquals(KidLimits.State.DAILY_LIMIT_REACHED, usedUp.state);
        assertTrue(usedUp.blocked());
        assertEquals(1440, usedUp.endsAtMinuteOfDay);
        assertEquals("two hours until midnight", 2 * 3600, usedUp.remainingSeconds);

        KidLimits.Result over = KidLimits.evaluate(config, MONDAY, Long.MAX_VALUE);
        assertEquals(KidLimits.State.DAILY_LIMIT_REACHED, over.state);

        KidLimits.Result justBefore = KidLimits.evaluate(config, MONDAY, 60 * 60000L - 30000L);
        assertEquals(KidLimits.State.ALLOWED, justBefore.state);
        assertEquals(30, justBefore.remainingSeconds);
        assertEquals("a part minute rounds up", 1, justBefore.remainingMinutes());
    }

    @Test
    public void overnightBedtimeWrapsMidnight() {
        KidLimits.Config config =
                new KidLimits.Config(0, 0, 20 * 60 + 30, 7 * 60, KidLimits.DEFAULT_WEEKDAY_MASK);
        assertTrue(config.bedtimeOn());
        assertEquals(
                KidLimits.State.ALLOWED,
                KidLimits.evaluate(config, at(2026, 6, 15, 20, 29), 0).state);
        KidLimits.Result evening = KidLimits.evaluate(config, at(2026, 6, 15, 21, 0), 0);
        assertEquals(KidLimits.State.BEDTIME, evening.state);
        assertTrue(evening.blocked());
        assertEquals(7 * 60, evening.endsAtMinuteOfDay);
        assertEquals(10 * 3600, evening.remainingSeconds);
        assertEquals(
                KidLimits.State.BEDTIME,
                KidLimits.evaluate(config, at(2026, 6, 15, 23, 59), 0).state);
        assertEquals(
                KidLimits.State.BEDTIME,
                KidLimits.evaluate(config, at(2026, 6, 16, 0, 0), 0).state);
        assertEquals(
                KidLimits.State.BEDTIME,
                KidLimits.evaluate(config, at(2026, 6, 16, 6, 59), 0).state);
        assertEquals(
                KidLimits.State.ALLOWED,
                KidLimits.evaluate(config, at(2026, 6, 16, 7, 0), 0).state);
    }

    @Test
    public void sameDayBedtimeAndEqualWindow() {
        KidLimits.Config nap =
                new KidLimits.Config(0, 0, 13 * 60, 14 * 60, KidLimits.DEFAULT_WEEKDAY_MASK);
        assertEquals(
                KidLimits.State.BEDTIME, KidLimits.evaluate(nap, at(2026, 6, 15, 13, 30), 0).state);
        assertEquals(30 * 60, KidLimits.evaluate(nap, at(2026, 6, 15, 13, 30), 0).remainingSeconds);
        assertEquals(
                KidLimits.State.ALLOWED, KidLimits.evaluate(nap, at(2026, 6, 15, 14, 0), 0).state);
        assertEquals(
                KidLimits.State.ALLOWED, KidLimits.evaluate(nap, at(2026, 6, 15, 12, 59), 0).state);
        KidLimits.Config equal =
                new KidLimits.Config(0, 0, 600, 600, KidLimits.DEFAULT_WEEKDAY_MASK);
        assertFalse("equal start and end is an off window", equal.bedtimeOn());
        assertEquals(KidLimits.State.DISABLED, KidLimits.evaluate(equal, MONDAY, 0).state);
    }

    @Test
    public void bedtimeWinsOverTheDailyAllowance() {
        KidLimits.Config config =
                new KidLimits.Config(30, 30, 21 * 60, 7 * 60, KidLimits.DEFAULT_WEEKDAY_MASK);
        assertEquals(
                KidLimits.State.BEDTIME,
                KidLimits.evaluate(config, at(2026, 6, 15, 22, 0), Long.MAX_VALUE).state);
    }

    @Test
    public void usageResetsAtLocalMidnightAndBackwardsClocksDoNot() {
        assertEquals(5000L, KidLimits.usedTodayMillis(5000, 100, 100));
        assertEquals("yesterday's usage resets", 0L, KidLimits.usedTodayMillis(5000, 99, 100));
        assertEquals(
                "future usage is kept (clock moved back)",
                5000L,
                KidLimits.usedTodayMillis(5000, 101, 100));
        assertEquals(0L, KidLimits.usedTodayMillis(-5000, 100, 100));
        assertEquals(0L, KidLimits.usedTodayMillis(0, 100, 100));
    }

    @Test
    public void estimatedUsageKeepsAFutureReadingAndAddsElapsedTime() {
        assertEquals(0L, KidLimits.estimatedUsedMillis(5000, 99, 100, 1000));
        assertEquals(6000L, KidLimits.estimatedUsedMillis(5000, 100, 100, 1000));
        assertEquals(
                "a backwards clock keeps the reading",
                6000L,
                KidLimits.estimatedUsedMillis(5000, 101, 100, 1000));
        assertEquals(
                "negative elapsed adds nothing",
                5000L,
                KidLimits.estimatedUsedMillis(5000, 100, 100, -1000));
        assertEquals(
                "no saved usage still counts foreground time",
                1000L,
                KidLimits.estimatedUsedMillis(0, 100, 100, 1000));
        assertEquals(1000L, KidLimits.estimatedUsedMillis(-5, 100, 100, 1000));
    }

    @Test
    public void clockTextIsLocalizedAndClamped() {
        assertEquals("20:30", KidLimits.clockText(W, 1230));
        assertEquals("00:00", KidLimits.clockText(W, -5));
        assertEquals("23:59", KidLimits.clockText(W, 5000));
        assertEquals("", KidLimits.clockText(null, 0));
    }

    @Test
    public void negativeUsedTimeNeverGrantsExtraAllowance() {
        KidLimits.Result result = KidLimits.evaluate(weekdays(60, 60), MONDAY, -123456L);
        assertEquals(KidLimits.State.ALLOWED, result.state);
        assertEquals(60 * 60, result.remainingSeconds);
    }

    @Test
    public void daylightSavingDaysFollowTheWallClock() {
        // Europe's spring-forward date in 2026; LocalDateTime is wall-clock, so a bedtime window
        // is judged by the clock the child sees, not by elapsed hours.
        KidLimits.Config config =
                new KidLimits.Config(0, 0, 60, 120, KidLimits.DEFAULT_WEEKDAY_MASK);
        assertEquals(
                KidLimits.State.BEDTIME,
                KidLimits.evaluate(config, at(2026, 3, 29, 1, 30), 0).state);
        assertEquals(
                KidLimits.State.ALLOWED,
                KidLimits.evaluate(config, at(2026, 3, 29, 2, 0), 0).state);
        // The fall-back date repeats an hour; the bedtime window is still the wall clock.
        assertEquals(
                KidLimits.State.BEDTIME,
                KidLimits.evaluate(config, at(2026, 10, 25, 1, 30), 0).state);
    }

    @Test
    public void remainingTextUsesStringResources() {
        assertEquals("No time limit", text(KidLimits.Config.OFF, 0));
        assertEquals(
                "Less than a minute left",
                KidLimits.remainingText(W, result(KidLimits.State.ALLOWED, 30)));
        assertEquals(
                "1 minute left", KidLimits.remainingText(W, result(KidLimits.State.ALLOWED, 60)));
        assertEquals(
                "2 minutes left", KidLimits.remainingText(W, result(KidLimits.State.ALLOWED, 90)));
        assertEquals(
                "1 hour left", KidLimits.remainingText(W, result(KidLimits.State.ALLOWED, 3600)));
        assertEquals(
                "1 h 5 min left",
                KidLimits.remainingText(W, result(KidLimits.State.ALLOWED, 3900)));
        assertEquals(
                "Time's up for today",
                KidLimits.remainingText(W, result(KidLimits.State.DAILY_LIMIT_REACHED, 3600)));
        assertEquals("Bedtime", KidLimits.remainingText(W, result(KidLimits.State.BEDTIME, 3600)));
        assertEquals("", KidLimits.remainingText(null, result(KidLimits.State.BEDTIME, 1)));
        assertEquals("", KidLimits.remainingText(W, null));
    }

    private static String text(KidLimits.Config config, long usedMillis) {
        return KidLimits.remainingText(W, KidLimits.evaluate(config, MONDAY, usedMillis));
    }

    private static KidLimits.Result result(KidLimits.State state, int seconds) {
        return new KidLimits.Result(state, seconds, -1);
    }
}
