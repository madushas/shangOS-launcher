package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

public class PinThrottleTest {
    @Test
    public void cooldownStartsAfterMaxFailuresAndExpiresDeterministically() {
        PinThrottle t = new PinThrottle();
        assertEquals(PinThrottle.MAX_FAILURES, 5);
        assertEquals(PinThrottle.COOLDOWN_MS, 30000L);
        long now = 1000L;
        for (int i = 0; i < PinThrottle.MAX_FAILURES - 1; i++) {
            t.recordFailure(now);
            assertTrue(t.allowed(now));
            assertFalse(t.locked(now));
            assertEquals(i + 1, t.failures());
        }
        t.recordFailure(now);
        assertFalse(t.allowed(now));
        assertTrue(t.locked(now));
        assertEquals(0, t.failures());
        assertEquals(30000L, t.remainingMs(now));
        assertEquals(30, t.remainingSeconds(now));
        assertEquals(1, t.remainingSeconds(now + 29999L));
        assertFalse(t.allowed(now + 29999L));
        assertTrue(t.allowed(now + 30000L));
        assertFalse(t.locked(now + 30000L));
        assertEquals(0, t.remainingSeconds(now + 30000L));
        // Failures during a lock do not extend or count it.
        t.recordFailure(now + 1000L);
        assertEquals(29000L, t.remainingMs(now + 1000L));
        assertEquals(29, t.remainingSeconds(now + 1000L));
        // After the cooldown a fresh set of failures starts from zero.
        t.recordFailure(now + 30000L);
        assertEquals(1, t.failures());
        assertTrue(t.allowed(now + 30000L));
    }

    @Test
    public void successResetsFailuresAndCustomValuesAreHonored() {
        PinThrottle t = new PinThrottle(2, 5000L);
        t.recordFailure(0);
        t.recordSuccess();
        assertEquals(0, t.failures());
        t.recordFailure(10);
        assertTrue(t.allowed(10));
        t.recordFailure(20);
        assertFalse(t.allowed(20));
        assertEquals(5000L, t.remainingMs(20));
        assertTrue(t.allowed(5020));
        try {
            new PinThrottle(0, 1);
            fail("zero max failures");
        } catch (IllegalArgumentException expected) {
        }
        try {
            new PinThrottle(1, 0);
            fail("zero cooldown");
        } catch (IllegalArgumentException expected) {
        }
    }
}
