package dev.madusha.shangos;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Process;

import java.util.ArrayList;
import java.util.Collections;

/**
 * Apps used most recently, newest first: usage access when granted, else shangOS's own record of
 * the apps it opened. Shared by the Up Next widget and the Continue watching row so the two cannot
 * disagree. Blocking: never on the main thread.
 */
final class RecentApps {
    private RecentApps() {}

    /** One app and when it was last used (epoch millis), or 0 when unknown. */
    static final class Entry {
        final String pkg;
        final long at;

        Entry(String pkg, long at) {
            this.pkg = pkg;
            this.at = at;
        }
    }

    /** Recently used apps, newest first. Blocking: never on the main thread. */
    @SuppressWarnings("deprecation")
    static ArrayList<Entry> list(Context context, Prefs prefs) {
        ArrayList<Entry> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        try {
            AppOpsManager ops = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
            if (ops.checkOpNoThrow(
                            AppOpsManager.OPSTR_GET_USAGE_STATS,
                            Process.myUid(),
                            context.getPackageName())
                    == AppOpsManager.MODE_ALLOWED) {
                UsageStatsManager usage =
                        (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
                ArrayList<UsageStats> stats =
                        new ArrayList<>(
                                usage.queryAndAggregateUsageStats(now - 14L * 86400000L, now)
                                        .values());
                Collections.sort(
                        stats, (a, b) -> Long.compare(b.getLastTimeUsed(), a.getLastTimeUsed()));
                for (UsageStats s : stats) {
                    String pkg = s.getPackageName();
                    if (s.getTotalTimeInForeground() < 15000 || skip(context, pkg)) continue;
                    out.add(new Entry(pkg, s.getLastTimeUsed()));
                }
            }
        } catch (RuntimeException ignored) {
        }
        for (String entry : prefs.recent().split(",")) {
            String[] f = entry.split(":");
            if (f.length != 2 || hasPackage(out, f[0]) || skip(context, f[0])) continue;
            try {
                long at = Long.parseLong(f[1]);
                int i = 0;
                while (i < out.size() && out.get(i).at > at) i++;
                out.add(i, new Entry(f[0], at));
            } catch (NumberFormatException ignored) {
            }
        }
        Profiles.Profile profile = prefs.currentProfile();
        if (!KidPolicy.isAdult(profile)) {
            ArrayList<Entry> allowed = new ArrayList<>();
            for (Entry e : out)
                if (KidPolicy.canLaunch(profile, e.pkg, prefs.kidAllowed())) allowed.add(e);
            return allowed;
        }
        return out;
    }

    private static boolean hasPackage(ArrayList<Entry> entries, String pkg) {
        for (Entry e : entries) if (e.pkg.equals(pkg)) return true;
        return false;
    }

    private static boolean skip(Context c, String pkg) {
        return pkg.equals(c.getPackageName())
                || pkg.startsWith("com.android.")
                || pkg.startsWith("com.google.android.tv")
                || pkg.equals("com.google.android.katniss")
                || pkg.contains("launcher")
                || pkg.contains("setupwraith");
    }
}
