package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

public class KidOverridesTest {
    @Test
    public void grantRunsForItsMinutesAndExpiresExactlyAtTheBoundary() {
        KidOverrides overrides = new KidOverrides();
        overrides.grant("kid", 15, 1000);
        assertEquals(1000 + 15 * 60000L, overrides.expiry("kid", 1000));
        assertEquals(1000 + 15 * 60000L, overrides.expiry("kid", 1000 + 15 * 60000L - 1));
        assertEquals(0, overrides.expiry("kid", 1000 + 15 * 60000L));
        assertEquals("the expired entry is gone", 0, overrides.size());
    }

    @Test
    public void grantingAgainExtendsFromTheRunningExpiryNotFromNow() {
        KidOverrides overrides = new KidOverrides();
        overrides.grant("kid", 15, 1000);
        long first = overrides.expiry("kid", 1000);
        overrides.grant("kid", 15, 2000);
        assertEquals(first + 15 * 60000L, overrides.expiry("kid", 2000));
        KidOverrides backwards = new KidOverrides();
        backwards.grant("kid", 15, 100000);
        long fixed = backwards.expiry("kid", 100000);
        backwards.grant("kid", 15, 500); // the clock moved back
        assertEquals(fixed + 15 * 60000L, backwards.expiry("kid", 500));
    }

    @Test
    public void invalidIdsAndNonPositiveMinutesAreIgnored() {
        KidOverrides overrides = new KidOverrides();
        overrides.grant(null, 15, 0);
        overrides.grant("", 15, 0);
        overrides.grant("Bad Id", 15, 0);
        overrides.grant("kid", 0, 0);
        overrides.grant("kid", -5, 0);
        assertEquals(0, overrides.size());
        assertEquals(0, overrides.expiry(null, 0));
        assertEquals(0, overrides.expiry("not valid", 0));
    }

    @Test
    public void forgetStopsAReusedProfileIdInheritingAnOverride() {
        KidOverrides overrides = new KidOverrides();
        overrides.grant("kid", 15, 1000);
        assertTrue(overrides.expiry("kid", 1000) > 0);
        overrides.forget("kid");
        assertEquals(0, overrides.expiry("kid", 1000));
        overrides.forget(null); // harmless
    }

    @Test
    public void pairsWithTheGate() {
        KidOverrides overrides = new KidOverrides();
        overrides.grant("kid", 15, 0);
        KidLimitGate.Override override =
                KidLimitGate.Override.until(
                        overrides.expiry("kid", 0), KidLimitGate.DEFAULT_OVERRIDE_MINUTES);
        assertTrue(override.active(0));
        assertFalse(override.active(15 * 60000L));
    }
}
