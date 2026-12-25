package dev.madusha.shangos;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Process;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * How long apps were in the foreground today, for {@link KidLimits}. Uses the existing optional
 * {@code PACKAGE_USAGE_STATS} grant (the same user-granted access {@link RecentApps} reads): no new
 * permission, no background service, no polling and no per-app list is kept. When the grant is
 * absent or the system throws, the answer is "unavailable" and the limits are off (documented,
 * never a silent zero that would look like a fresh allowance). Blocking: never on the main thread.
 */
final class UsageAccess {
    private UsageAccess() {}

    /** One bounded reading: whether usage access answered, and today's foreground millis. */
    static final class Today {
        static final Today UNAVAILABLE = new Today(false, 0);

        final boolean available;
        final long usedMillis;

        private Today(boolean available, long usedMillis) {
            this.available = available;
            this.usedMillis = usedMillis;
        }

        static Today of(long usedMillis) {
            return new Today(true, Math.max(0L, usedMillis));
        }
    }

    /** True when the user granted usage access (Settings → Special app access → Usage access). */
    @SuppressWarnings("deprecation")
    static boolean granted(Context context) {
        if (context == null) return false;
        try {
            AppOpsManager ops = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
            return ops != null
                    && ops.checkOpNoThrow(
                                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                                    Process.myUid(),
                                    context.getPackageName())
                            == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Sums foreground time from local midnight to now. The window is bounded to today so nothing
     * older leaks in, and the sum is capped at the window length in case the system rounds across
     * the boundary. An empty aggregate map is a real zero (the grant answered, nothing ran), not
     * "unavailable": only a missing grant, missing service or an exception answers unavailable.
     * Blocking: never on the main thread.
     */
    static Today usedToday(Context context) {
        if (context == null || !granted(context)) return Today.UNAVAILABLE;
        long now = System.currentTimeMillis();
        long start = startOfToday(now, ZoneId.systemDefault());
        if (start < 0 || start >= now) return Today.UNAVAILABLE;
        try {
            UsageStatsManager usage =
                    (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usage == null) return Today.UNAVAILABLE;
            long total = 0;
            for (UsageStats stats : usage.queryAndAggregateUsageStats(start, now).values())
                total += Math.max(0L, stats.getTotalTimeInForeground());
            return Today.of(Math.min(total, now - start));
        } catch (RuntimeException e) {
            return Today.UNAVAILABLE;
        }
    }

    /** Local midnight before {@code nowMillis}, or -1 when the zone cannot resolve it. */
    static long startOfToday(long nowMillis, ZoneId zone) {
        if (zone == null) return -1;
        try {
            LocalDate today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();
            return today.atStartOfDay(zone).toInstant().toEpochMilli();
        } catch (RuntimeException e) {
            return -1;
        }
    }
}
