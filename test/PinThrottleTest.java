package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

public class PinThrottleTest {
    private static void failFive(PinThrottle t, long now) {
        for (int i = 0; i < PinThrottle.MAX_FAILURES; i++) t.recordFailure(now);
    }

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
    public void furtherGroupsDoubleTheCooldownToTheFiveMinuteCap() {
        PinThrottle t = new PinThrottle();
        long now = 0L;
        long[] waits = {30_000L, 60_000L, 120_000L, 240_000L, 300_000L, 300_000L};
        for (long wait : waits) {
            failFive(t, now);
            assertTrue(t.locked(now));
            assertEquals(wait, t.remainingMs(now));
            now += wait;
            assertTrue(t.allowed(now));
        }
    }

    @Test
    public void onlyVerifiedSuccessResetsFailuresAndTheBackoffStage() {
        PinThrottle t = new PinThrottle();
        for (int i = 0; i < 4; i++) t.recordFailure(100);
        assertEquals(4, t.failures());
        t.complete(false, 200); // a completed wrong attempt (even if cancelled/stale) counts
        assertEquals(0, t.failures());
        assertTrue(t.locked(200));
        assertFalse(t.allowed(200));
        // A verified success clears both the lock and the backoff stage.
        t.complete(true, 300);
        assertEquals(0, t.failures());
        assertTrue(t.allowed(300));
        failFive(t, 1000);
        assertEquals(30_000L, t.remainingMs(1000));
        // Success after four failures resets the count, not only the lock.
        PinThrottle fresh = new PinThrottle();
        for (int i = 0; i < 4; i++) fresh.recordFailure(0);
        fresh.recordSuccess();
        assertEquals(0, fresh.failures());
        fresh.recordFailure(10);
        assertEquals(1, fresh.failures());
        assertTrue(fresh.allowed(10));
    }

    @Test
    public void failureRecordingOnStaleCompleteIsNotDroppedAndSuccessResets() {
        PinThrottle t = new PinThrottle();
        // Cancel during PBKDF2 then complete wrong: still counts and locks after five.
        for (int i = 0; i < 4; i++) t.complete(false, 100 + i);
        assertTrue(t.allowed(104));
        t.complete(false, 105);
        assertTrue(t.locked(105));
        assertEquals(30_000L, t.remainingMs(105));
        // Success from a verified task resets even though the gate might be gone/stale.
        t.complete(true, 106);
        assertFalse(t.locked(106));
        assertEquals(0, t.failures());
    }

    @Test
    public void sharedThrottleSurvivesReopenAndRecreateByKey() {
        String key = "test:shared:profile-kid";
        PinThrottle first = PinThrottle.shared(key);
        assertSame(first, PinThrottle.shared(key));
        for (int i = 0; i < 4; i++) first.recordFailure(1000);
        PinThrottle reopened = PinThrottle.shared(key);
        assertEquals(4, reopened.failures());
        reopened.recordFailure(1001);
        assertTrue(reopened.locked(1001));
        assertEquals(30_000L, reopened.remainingMs(1001));
        // A newly constructed/recreated gate's shared lookup stays locked.
        PinThrottle afterRecreate = PinThrottle.shared(key);
        assertSame(first, afterRecreate);
        assertFalse(afterRecreate.allowed(1001));
        // Another key/profile is independent.
        PinThrottle other = PinThrottle.shared("test:shared:profile-adult");
        assertNotSame(first, other);
        assertTrue(other.allowed(1001));
        // Verified success resets the shared instance for later reopens.
        afterRecreate.complete(true, 1010);
        assertTrue(PinThrottle.shared(key).allowed(1010));
        assertEquals(0, PinThrottle.shared(key).failures());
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
        PinThrottle capped = new PinThrottle(1, 1000L, 1500L);
        capped.recordFailure(0);
        assertEquals(1000L, capped.remainingMs(0));
        capped.recordFailure(1000);
        assertEquals(1500L, capped.remainingMs(1000));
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
        try {
            new PinThrottle(1, 100, 50);
            fail("cap below cooldown");
        } catch (IllegalArgumentException expected) {
        }
    }
}
