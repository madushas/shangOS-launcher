package dev.madusha.shangos;

import java.util.HashMap;

/**
 * Pure failed-attempt throttle for PIN verification in the UI. After {@link #MAX_FAILURES} wrong
 * tries the input is locked for {@link #COOLDOWN_MS}; each further {@link #MAX_FAILURES} failures
 * doubles the lock time up to {@link #MAX_COOLDOWN_MS}. Only a verified correct PIN resets the
 * failures and the backoff stage. The caller supplies the clock (uptime millis) so the rule is
 * deterministic and unit tested.
 *
 * <p>{@link #shared(String)} keeps one instance per profile for the process lifetime, so cancelling
 * or reopening a gate, or recreating the Activity, keeps the failed-attempt history and cooldown.
 * It is in memory only: a force-stop resets it. This is a launcher-level convenience, not a system
 * security boundary; nothing is persisted.
 */
final class PinThrottle {
    static final int MAX_FAILURES = 5;
    static final long COOLDOWN_MS = 30_000L;
    static final long MAX_COOLDOWN_MS = 300_000L;

    private static final HashMap<String, PinThrottle> SHARED = new HashMap<>();

    private final int maxFailures;
    private final long cooldownMs;
    private final long maxCooldownMs;
    private int failures;
    private int lockRounds;
    private long lockedUntil;

    PinThrottle() {
        this(MAX_FAILURES, COOLDOWN_MS, MAX_COOLDOWN_MS);
    }

    PinThrottle(int maxFailures, long cooldownMs) {
        this(maxFailures, cooldownMs, Math.max(cooldownMs, MAX_COOLDOWN_MS));
    }

    PinThrottle(int maxFailures, long cooldownMs, long maxCooldownMs) {
        if (maxFailures < 1) throw new IllegalArgumentException("maxFailures");
        if (cooldownMs < 1) throw new IllegalArgumentException("cooldownMs");
        if (maxCooldownMs < cooldownMs) throw new IllegalArgumentException("maxCooldownMs");
        this.maxFailures = maxFailures;
        this.cooldownMs = cooldownMs;
        this.maxCooldownMs = maxCooldownMs;
    }

    /** The process-wide throttle for {@code key} (for example a profile id); survives recreate. */
    static synchronized PinThrottle shared(String key) {
        String safe = key == null || key.isEmpty() ? "default" : key;
        PinThrottle throttle = SHARED.get(safe);
        if (throttle == null) {
            throttle = new PinThrottle();
            SHARED.put(safe, throttle);
        }
        return throttle;
    }

    synchronized boolean allowed(long nowMs) {
        return nowMs >= lockedUntil;
    }

    synchronized boolean locked(long nowMs) {
        return nowMs < lockedUntil;
    }

    synchronized long remainingMs(long nowMs) {
        return nowMs >= lockedUntil ? 0L : lockedUntil - nowMs;
    }

    synchronized int remainingSeconds(long nowMs) {
        long ms = remainingMs(nowMs);
        return ms <= 0 ? 0 : (int) ((ms + 999L) / 1000L);
    }

    synchronized int failures() {
        return failures;
    }

    /** Records one wrong PIN; the {@code maxFailures}-th starts the next exponential cooldown. */
    synchronized void recordFailure(long nowMs) {
        if (nowMs < lockedUntil) return;
        failures++;
        if (failures >= maxFailures) {
            lockedUntil = nowMs + cooldownForRound(lockRounds);
            failures = 0;
            if (lockRounds < 30) lockRounds++;
        }
    }

    /** Records the result of a completed off-main verify task; failure counts even if stale. */
    synchronized void complete(boolean verified, long nowMs) {
        if (verified) recordSuccess();
        else recordFailure(nowMs);
    }

    synchronized void recordSuccess() {
        failures = 0;
        lockRounds = 0;
        lockedUntil = 0L;
    }

    private long cooldownForRound(int round) {
        long wait = cooldownMs;
        for (int i = 0; i < round && wait < maxCooldownMs; i++) {
            if (wait > maxCooldownMs / 2L) return maxCooldownMs;
            wait *= 2L;
        }
        return Math.min(wait, maxCooldownMs);
    }
}
