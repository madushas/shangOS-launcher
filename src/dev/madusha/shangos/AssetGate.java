package dev.madusha.shangos;

import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Shared restore gate and epoch for the private asset stores ({@code TileArtStore},
 * {@code PhotoStore}) and {@link BackupIo}. Asset mutations run their file work and memory commit
 * under a shared read lock after checking they still hold the epoch captured when they started; a
 * backup restore (or startup recovery) takes the exclusive write lock, bumps the epoch before and
 * after the swap, and clears the stores' caches/generations. Any operation started before the
 * restore therefore fails its epoch check instead of recreating old art or a photo afterwards, and
 * operations started during the restore are rejected or wait for the final epoch. Memory-only
 * readers and UI paths never take this lock.
 */
final class AssetGate {
    private AssetGate() {}

    private static final ReentrantReadWriteLock LOCK = new ReentrantReadWriteLock();
    private static final Object STATE = new Object();
    private static long epoch;
    private static boolean restoring;

    /** Current epoch, or -1 while a restore/recovery holds the exclusive gate. */
    static long snapshot() {
        synchronized (STATE) {
            return restoring ? -1 : epoch;
        }
    }

    /** Acquires the exclusive restore gate and bumps the epoch; caller must call {@link #release}. */
    static long acquireExclusive() {
        LOCK.writeLock().lock();
        synchronized (STATE) {
            restoring = true;
            epoch++;
            return epoch;
        }
    }

    /** Bumps the epoch again while the exclusive gate is held (before/after the live swap). */
    static void bumpExclusive() {
        if (!LOCK.isWriteLockedByCurrentThread())
            throw new IllegalStateException("restore gate not held");
        synchronized (STATE) {
            epoch++;
        }
    }

    static void releaseExclusive() {
        synchronized (STATE) {
            epoch++;
            restoring = false;
        }
        LOCK.writeLock().unlock();
    }

    /**
     * Enters a shared asset section only if {@code expectedEpoch} is still current and no restore
     * is running. Returns false (without holding the lock) for a stale or -1 epoch.
     */
    static boolean enterShared(long expectedEpoch) {
        if (expectedEpoch < 0) return false;
        LOCK.readLock().lock();
        boolean ok;
        synchronized (STATE) {
            ok = !restoring && epoch == expectedEpoch;
        }
        if (!ok) LOCK.readLock().unlock();
        return ok;
    }

    static void exitShared() {
        LOCK.readLock().unlock();
    }

    /**
     * Waits for any running restore to finish, then enters a shared section at the current epoch.
     * Used only by presence warming, which may safely re-read restored files after a stale start.
     */
    static long enterSharedFresh() {
        LOCK.readLock().lock();
        synchronized (STATE) {
            return epoch;
        }
    }
}
