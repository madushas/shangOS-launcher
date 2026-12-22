package dev.madusha.shangos;

import java.util.HashMap;

/**
 * Process-memory parent overrides for Kids limits: one expiry per profile id on the monotonic clock
 * (see {@link KidLock}). Nothing is persisted, so force-stop, reboot or process death clears it. A
 * profile id can be reused after a delete, so the owner forgets an id when its profile is deleted
 * and when a new profile takes the id. Thread-safe; every method is O(1).
 */
final class KidOverrides {
    private final HashMap<String, Long> expiryByProfile = new HashMap<>();

    /** Adds {@code minutes} from now, or from the current expiry when one is still running. */
    synchronized void grant(String profileId, int minutes, long nowMillis) {
        if (!Profiles.validId(profileId) || minutes <= 0) return;
        Long current = expiryByProfile.get(profileId);
        long from = Math.max(nowMillis, current == null ? 0L : current);
        expiryByProfile.put(profileId, from + minutes * 60000L);
    }

    /** The running expiry, or 0; an expired entry is removed on the way. */
    synchronized long expiry(String profileId, long nowMillis) {
        if (!Profiles.validId(profileId)) return 0;
        Long expiry = expiryByProfile.get(profileId);
        if (expiry == null) return 0;
        if (expiry <= nowMillis) {
            expiryByProfile.remove(profileId);
            return 0;
        }
        return expiry;
    }

    /** Drops an id's override (a deleted profile, or a new profile reusing the id). */
    synchronized void forget(String profileId) {
        if (profileId != null) expiryByProfile.remove(profileId);
    }

    synchronized int size() {
        return expiryByProfile.size();
    }
}
