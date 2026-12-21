package dev.madusha.shangos;

import android.content.Context;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.HashSet;

/**
 * Reads Android TV's Watch Next programmes off the main thread for Content first's Continue
 * watching row. Keeps the existing maximum of ten, newest programme per entry, and reports whether
 * the listings permission can still be requested.
 */
final class WatchNextSource {
    private WatchNextSource() {}

    static final int MAX = 10;

    static boolean listings(Context context) {
        return context.checkSelfPermission(WatchNext.LISTINGS) == PackageManager.PERMISSION_GRANTED;
    }

    /** True when the TV has the Watch Next permission at all (a TV without it is never asked). */
    static boolean exists(Context context) {
        try {
            context.getPackageManager().getPermissionInfo(WatchNext.LISTINGS, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /**
     * Adds up to {@link #MAX} programmes to {@code out}, recording each owning package in {@code
     * withPrograms} so the mixed recent apps skip duplicates. Returns true when any were added.
     */
    static boolean add(
            Context context,
            Prefs prefs,
            AppRepo repo,
            ArrayList<ContentItem> out,
            HashSet<String> withPrograms) {
        boolean added = false;
        Profiles.Profile profile = prefs.currentProfile();
        for (WatchNext.Program p : WatchNext.query(context)) {
            if (!ProfileRules.packageVisible(profile, p.pkg, prefs.kidAllowed())) continue;
            App app = repo.app(p.pkg);
            if (app == null) continue;
            out.add(
                    ContentItem.programme(
                            Ui.words(context),
                            String.valueOf(p.id),
                            p.pkg,
                            AppOrder.label(prefs, app),
                            p.title,
                            p.season,
                            p.episode,
                            p.episodeTitle,
                            p.description,
                            p.art(),
                            p.intentUri,
                            p.position,
                            p.duration,
                            p.type));
            withPrograms.add(p.pkg);
            added = true;
            if (out.size() >= MAX) break;
        }
        return added;
    }
}
