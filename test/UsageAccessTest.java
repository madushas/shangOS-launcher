package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** The pure part of the usage reader: local midnight, including a day whose midnight is skipped. */
public class UsageAccessTest {
    @Test
    public void startOfTodayIsLocalMidnight() {
        long now = Instant.parse("2026-06-15T10:20:30Z").toEpochMilli();
        assertEquals(
                Instant.parse("2026-06-15T00:00:00Z").toEpochMilli(),
                UsageAccess.startOfToday(now, ZoneOffset.UTC));
        assertEquals(
                Instant.parse("2026-06-14T22:00:00Z").toEpochMilli(),
                UsageAccess.startOfToday(now, ZoneId.of("Europe/Berlin")));
        assertEquals(0L, UsageAccess.startOfToday(0, ZoneOffset.UTC));
    }

    @Test
    public void aDayWhoseMidnightDoesNotExistStartsAtTheTransition() {
        // Chile springs forward at midnight on 2026-09-06: 00:00 never happens, the day starts
        // 01:00.
        ZoneId santiago = ZoneId.of("America/Santiago");
        long now = Instant.parse("2026-09-06T15:00:00Z").toEpochMilli();
        long start = UsageAccess.startOfToday(now, santiago);
        assertEquals(Instant.parse("2026-09-06T04:00:00Z").toEpochMilli(), start);
        assertEquals(
                LocalDate.of(2026, 9, 6),
                Instant.ofEpochMilli(start).atZone(santiago).toLocalDate());
        assertTrue(start < now);
        // The next day is back to a plain midnight.
        long monday = Instant.parse("2026-09-07T15:00:00Z").toEpochMilli();
        assertEquals(
                Instant.parse("2026-09-07T03:00:00Z").toEpochMilli(),
                UsageAccess.startOfToday(monday, santiago));
    }

    @Test
    public void aMissingZoneIsUnavailable() {
        assertEquals(-1L, UsageAccess.startOfToday(Instant.now().toEpochMilli(), null));
    }
}
