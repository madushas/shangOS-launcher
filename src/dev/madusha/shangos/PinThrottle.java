package dev.madusha.shangos;

/**
 * Pure failed-attempt throttle for PIN verification in the UI. After {@link #MAX_FAILURES} wrong
 * tries the input is locked for {@link #COOLDOWN_MS}; the caller supplies the clock (uptime millis)
 * so the rule is deterministic and unit tested. This is a launcher-level convenience, not a system
 * security boundary; nothing is persisted.
 */
final class PinThrottle {
    static final int MAX_FAILURES = 5;
    static final long COOLDOWN_MS = 30_000L;

    private final int maxFailures;
    private final long cooldownMs;
    private int failures;
    private long lockedUntil;

    PinThrottle() {
        this(MAX_FAILURES, COOLDOWN_MS);
    }

    PinThrottle(int maxFailures, long cooldownMs) {
        if (maxFailures < 1) throw new IllegalArgumentException("maxFailures");
        if (cooldownMs < 1) throw new IllegalArgumentException("cooldownMs");
        this.maxFailures = maxFailures;
        this.cooldownMs = cooldownMs;
    }

    boolean allowed(long nowMs) {
        return nowMs >= lockedUntil;
    }

    boolean locked(long nowMs) {
        return nowMs < lockedUntil;
    }

    long remainingMs(long nowMs) {
        return nowMs >= lockedUntil ? 0L : lockedUntil - nowMs;
    }

    int remainingSeconds(long nowMs) {
        long ms = remainingMs(nowMs);
        return ms <= 0 ? 0 : (int) ((ms + 999L) / 1000L);
    }

    int failures() {
        return failures;
    }

    /** Records one wrong PIN; the {@code maxFailures}-th starts a cooldown. Ignored while locked. */
    void recordFailure(long nowMs) {
        if (nowMs < lockedUntil) return;
        failures++;
        if (failures >= maxFailures) {
            lockedUntil = nowMs + cooldownMs;
            failures = 0;
        }
    }

    void recordSuccess() {
        failures = 0;
        lockedUntil = 0L;
    }
}
