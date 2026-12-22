package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.time.LocalDateTime;

public class KidLimitGateTest {
    private static final Words W = TestStrings.words();
    private static final LocalDateTime MONDAY = LocalDateTime.of(2026, 6, 15, 10, 0);
    private static final LocalDateTime SATURDAY = LocalDateTime.of(2026, 6, 20, 10, 0);
    private static final LocalDateTime NIGHT = LocalDateTime.of(2026, 6, 15, 22, 0);

    private static KidLimits.Config weekdays(int weekday, int weekend) {
        return new KidLimits.Config(weekday, weekend, 0, 0, KidLimits.DEFAULT_WEEKDAY_MASK);
    }

    private static KidLimits.Config bedtime(int start, int end) {
        return new KidLimits.Config(0, 0, start, end, KidLimits.DEFAULT_WEEKDAY_MASK);
    }

    private static KidLimitGate.Decision decide(
            KidLimits.Config config,
            LocalDateTime now,
            long used,
            boolean known,
            KidLimitGate.Override override,
            long nowMillis) {
        return KidLimitGate.decide(config, now, used, known, override, nowMillis);
    }

    private static KidLimitGate.Decision decide(KidLimits.Config config, LocalDateTime now) {
        return decide(config, now, 0, true, KidLimitGate.Override.NONE, 1000);
    }

    @Test
    public void nothingConfiguredIsDisabled() {
        assertEquals(KidLimitGate.State.DISABLED, decide(KidLimits.Config.OFF, MONDAY).state);
        assertEquals(KidLimitGate.State.DISABLED, decide(null, MONDAY).state);
        assertEquals(KidLimitGate.State.DISABLED, decide(weekdays(0, 0), MONDAY).state);
        assertFalse(decide(KidLimits.Config.OFF, MONDAY).blocked());
    }

    @Test
    public void allowanceCountsDownAndBlocksAtTheExactLimit() {
        KidLimitGate.Decision allowed =
                decide(weekdays(60, 60), MONDAY, 10 * 60000L, true, KidLimitGate.Override.NONE, 0);
        assertEquals(KidLimitGate.State.ALLOWED, allowed.state);
        assertEquals(50 * 60, allowed.remainingSeconds);
        assertEquals(50, allowed.remainingMinutes());
        assertEquals(-1, allowed.endsAtMinuteOfDay);
        assertFalse(allowed.blocked());

        KidLimitGate.Decision exact =
                decide(weekdays(60, 60), MONDAY, 60 * 60000L, true, KidLimitGate.Override.NONE, 0);
        assertEquals(KidLimitGate.State.BLOCKED_DAILY_LIMIT, exact.state);
        assertTrue(exact.blocked());

        KidLimitGate.Decision oneMsLeft =
                decide(
                        weekdays(60, 60),
                        MONDAY,
                        60 * 60000L - 1,
                        true,
                        KidLimitGate.Override.NONE,
                        0);
        assertEquals(KidLimitGate.State.ALLOWED, oneMsLeft.state);
        assertEquals(1, oneMsLeft.remainingSeconds);
    }

    @Test
    public void weekdayAndWeekendUseTheirOwnAllowance() {
        KidLimits.Config config = weekdays(30, 120);
        assertEquals(
                30 * 60,
                decide(config, MONDAY, 0, true, KidLimitGate.Override.NONE, 0).remainingSeconds);
        assertEquals(
                120 * 60,
                decide(config, SATURDAY, 0, true, KidLimitGate.Override.NONE, 0).remainingSeconds);
    }

    @Test
    public void overnightBedtimeBlocksUntilMorning() {
        KidLimitGate.Decision evening = decide(bedtime(20 * 60 + 30, 7 * 60), NIGHT);
        assertEquals(KidLimitGate.State.BLOCKED_BEDTIME, evening.state);
        assertTrue(evening.blocked());
        assertEquals(7 * 60, evening.endsAtMinuteOfDay);
        assertEquals(9 * 3600, evening.remainingSeconds);
        assertEquals(
                KidLimitGate.State.ALLOWED,
                decide(bedtime(20 * 60 + 30, 7 * 60), LocalDateTime.of(2026, 6, 16, 7, 0)).state);
    }

    @Test
    public void bedtimeWinsOverAnAllowance() {
        KidLimits.Config config = new KidLimits.Config(60, 60, 21 * 60, 7 * 60, 0x7F);
        assertEquals(
                KidLimitGate.State.BLOCKED_BEDTIME,
                decide(config, NIGHT, Long.MAX_VALUE, true, KidLimitGate.Override.NONE, 0).state);
    }

    @Test
    public void missingUsageNeverBlocksByItselfButBedtimeStillDoes() {
        KidLimitGate.Decision unknown =
                decide(
                        weekdays(60, 60),
                        MONDAY,
                        10 * 3600000L,
                        false,
                        KidLimitGate.Override.NONE,
                        0);
        assertEquals(
                "unknown usage cannot prove the limit was reached",
                KidLimitGate.State.ALLOWED,
                unknown.state);
        assertEquals(-1, unknown.remainingSeconds);
        assertEquals(
                KidLimitGate.State.BLOCKED_BEDTIME,
                decide(bedtime(20 * 60, 7 * 60), NIGHT, 0, false, KidLimitGate.Override.NONE, 0)
                        .state);
    }

    @Test
    public void negativeUsageNeverGrantsExtraAllowance() {
        KidLimitGate.Decision result =
                decide(weekdays(60, 60), MONDAY, -5000L, true, KidLimitGate.Override.NONE, 0);
        assertEquals(KidLimitGate.State.ALLOWED, result.state);
        assertEquals(60 * 60, result.remainingSeconds);
    }

    @Test
    public void usageFromYesterdayResetsAtMidnight() {
        long today = 20000;
        long yesterdayUsed = 10 * 3600000L;
        long used = KidLimits.usedTodayMillis(yesterdayUsed, today - 1, today);
        assertEquals(0, used);
        assertEquals(
                KidLimitGate.State.ALLOWED,
                decide(weekdays(60, 60), MONDAY, used, true, KidLimitGate.Override.NONE, 0).state);
    }

    @Test
    public void overrideAllowsThroughLimitAndBedtimeUntilItExpires() {
        KidLimitGate.Override override = KidLimitGate.Override.until(5000, 15);
        assertEquals(15, override.minutes);
        assertTrue(override.active(4999));
        assertFalse("the expiry instant is already over", override.active(5000));
        assertEquals(1, override.remainingSeconds(4999));
        assertEquals(0, override.remainingSeconds(5000));
        assertEquals(1, override.remainingMinutes(0));

        KidLimits.Config both = new KidLimits.Config(60, 60, 21 * 60, 7 * 60, 0x7F);
        KidLimitGate.Decision during = decide(both, NIGHT, Long.MAX_VALUE, true, override, 1000);
        assertEquals(KidLimitGate.State.ALLOWED, during.state);
        assertTrue(during.overridden);
        assertFalse(during.blocked());
        assertEquals(4, during.remainingSeconds);
        assertEquals(1, during.remainingMinutes());

        KidLimitGate.Decision after = decide(both, NIGHT, Long.MAX_VALUE, true, override, 5000);
        assertEquals(KidLimitGate.State.BLOCKED_BEDTIME, after.state);
        assertFalse(after.overridden);
    }

    @Test
    public void overrideBoundariesAndFormatting() {
        assertEquals(KidLimitGate.Override.NONE, KidLimitGate.Override.until(0, 15));
        assertEquals(0, KidLimitGate.Override.until(-1, 15).expiresAtMillis);
        assertEquals(15, KidLimitGate.Override.until(100, 15).minutes);
        KidLimitGate.Override negativeMinutes = KidLimitGate.Override.until(100, -15);
        assertEquals(0, negativeMinutes.minutes);
        assertTrue(negativeMinutes.active(99));

        KidLimitGate.Decision d = decide(weekdays(0, 0), MONDAY);
        assertEquals("No time limit", KidLimitGate.text(W, d));
        assertEquals("", KidLimitGate.text(null, d));
        assertEquals("", KidLimitGate.text(W, null));

        KidLimitGate.Decision overridden =
                decide(
                        weekdays(60, 60),
                        MONDAY,
                        0,
                        true,
                        KidLimitGate.Override.until(15 * 60000L, 15),
                        0);
        assertEquals("15 minutes of extra time left", KidLimitGate.text(W, overridden));
        KidLimitGate.Decision oneMinute =
                decide(weekdays(60, 60), MONDAY, 0, true, KidLimitGate.Override.until(30, 15), 0);
        assertEquals("1 minute of extra time left", KidLimitGate.text(W, oneMinute));
        KidLimitGate.Decision expired =
                decide(weekdays(60, 60), MONDAY, 0, true, KidLimitGate.Override.until(30, 15), 30);
        assertEquals("1 hour left", KidLimitGate.text(W, expired));
    }
}
