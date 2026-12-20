package dev.madusha.shangos;

import static org.junit.Assert.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;

public class AssetGateTest {
    @Test
    public void snapshotSharedSectionsAndNestedReadLocks() {
        long epoch = AssetGate.snapshot();
        assertTrue(epoch >= 0);
        assertFalse("negative epoch is rejected without taking the gate", AssetGate.enterShared(-1));
        assertTrue(AssetGate.enterShared(epoch));
        try {
            assertEquals("shared section does not bump the epoch", epoch, AssetGate.snapshot());
            assertTrue("nested shared entry is reentrant on the same thread", AssetGate.enterShared(epoch));
            try {
                assertEquals(epoch, AssetGate.snapshot());
            } finally {
                AssetGate.exitShared();
            }
            assertFalse("future epoch is rejected", AssetGate.enterShared(epoch + 1));
        } finally {
            AssetGate.exitShared();
        }
        assertEquals(epoch, AssetGate.snapshot());
    }

    @Test
    public void bumpExclusiveRequiresGateAndExclusiveBumpsEpoch() {
        long before = AssetGate.snapshot();
        assertTrue(before >= 0);
        try {
            AssetGate.bumpExclusive();
            fail("bump without the exclusive gate should throw");
        } catch (IllegalStateException expected) {
        }
        long acquired = AssetGate.acquireExclusive();
        try {
            assertEquals("snapshot is -1 while exclusive is held", -1, AssetGate.snapshot());
            assertFalse("stale epoch fails while exclusive is held", AssetGate.enterShared(before));
            assertFalse(AssetGate.enterShared(acquired));
            assertFalse(AssetGate.enterShared(-1));
            AssetGate.bumpExclusive();
            assertEquals(-1, AssetGate.snapshot());
        } finally {
            AssetGate.releaseExclusive();
        }
        long after = AssetGate.snapshot();
        assertTrue("release bumps the epoch", after > acquired);
        assertFalse("old epoch stays stale", AssetGate.enterShared(before));
        assertFalse(AssetGate.enterShared(acquired));
        assertTrue("new epoch is current", AssetGate.enterShared(after));
        AssetGate.exitShared();
    }

    @Test
    public void exclusiveWaitsForSharedAndStaleWorkerReturnsFalse() throws Exception {
        long before = AssetGate.snapshot();
        long acquired = AssetGate.acquireExclusive();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        AtomicBoolean entered = new AtomicBoolean(true);
        Thread stale =
                new Thread(
                        () -> {
                            started.countDown();
                            entered.set(AssetGate.enterShared(before));
                            done.countDown();
                        });
        try {
            stale.start();
            assertTrue(started.await(2, TimeUnit.SECONDS));
            assertFalse(
                    "shared entry must wait while exclusive is held",
                    done.await(120, TimeUnit.MILLISECONDS));
        } finally {
            AssetGate.releaseExclusive();
        }
        assertTrue(done.await(2, TimeUnit.SECONDS));
        assertFalse("stale worker is rejected after release", entered.get());
        stale.join(2000);
        assertTrue(AssetGate.snapshot() > acquired);
    }

    @Test
    public void enterSharedFreshWaitsForExclusiveAndReturnsNewEpoch() throws Exception {
        AssetGate.snapshot();
        long acquired = AssetGate.acquireExclusive();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        AtomicLong seen = new AtomicLong(-2);
        Thread fresh =
                new Thread(
                        () -> {
                            started.countDown();
                            long epoch = AssetGate.enterSharedFresh();
                            seen.set(epoch);
                            try {
                                if (epoch >= 0) assertEquals(AssetGate.snapshot(), epoch);
                            } finally {
                                AssetGate.exitShared();
                            }
                            done.countDown();
                        });
        try {
            fresh.start();
            assertTrue(started.await(2, TimeUnit.SECONDS));
            assertFalse(
                    "enterSharedFresh must wait for exclusive",
                    done.await(120, TimeUnit.MILLISECONDS));
        } finally {
            AssetGate.releaseExclusive();
        }
        assertTrue(done.await(2, TimeUnit.SECONDS));
        fresh.join(2000);
        assertTrue(seen.get() > acquired);
    }

    @Test
    public void exclusiveWaitsForOuterAndNestedSharedOnAnotherThread() throws Exception {
        long epoch = AssetGate.snapshot();
        assertTrue(AssetGate.enterShared(epoch));
        assertTrue(AssetGate.enterShared(epoch));
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread writer =
                new Thread(
                        () -> {
                            started.countDown();
                            AssetGate.acquireExclusive();
                            try {
                                acquired.countDown();
                                release.await(5, TimeUnit.SECONDS);
                            } catch (InterruptedException ignored) {
                            } finally {
                                AssetGate.releaseExclusive();
                            }
                        });
        try {
            writer.start();
            assertTrue(started.await(2, TimeUnit.SECONDS));
            assertFalse(
                    "exclusive waits for both shared entries",
                    acquired.await(120, TimeUnit.MILLISECONDS));
            AssetGate.exitShared();
            assertFalse(
                    "exclusive waits for the remaining shared entry",
                    acquired.await(120, TimeUnit.MILLISECONDS));
        } finally {
            AssetGate.exitShared();
            if (acquired.getCount() == 0) release.countDown();
        }
        assertTrue(acquired.await(2, TimeUnit.SECONDS));
        release.countDown();
        writer.join(2000);
        assertTrue(AssetGate.snapshot() > epoch);
    }
}
