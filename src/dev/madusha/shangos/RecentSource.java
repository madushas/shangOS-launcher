package dev.madusha.shangos;

import android.content.Context;

import java.util.ArrayList;
import java.util.Set;

/**
 * Builds recently opened app cards off the main thread from {@link RecentApps}, newest first,
 * without repeating an app already shown as a programme in the same row. Keeps the existing six-app
 * limit and combined ten-card ceiling shared with Watch Next.
 */
final class RecentSource {
    private RecentSource() {}

    static final int RECENT = 6, MAX = 10;

    /**
     * Adds up to {@link #RECENT} recent apps to {@code out}, skipping packages in {@code skip} and
     * never pushing a row past {@link #MAX} cards.
     */
    static void add(
            Context context,
            Prefs prefs,
            AppRepo repo,
            ArrayList<ContentItem> out,
            Set<String> skip) {
        long now = System.currentTimeMillis();
        int added = 0;
        if (Promo.on) {
            Words words = Ui.words(context);
            String opened = words.stringName("recent_recently_used");
            for (App app : Promo.apps(words)) {
                if (out.size() >= MAX || added >= RECENT) break;
                if (skip.contains(app.pkg)) continue;
                out.add(ContentItem.app(words, app.pkg, app.label, opened));
                added++;
            }
            return;
        }
        for (RecentApps.Entry entry : RecentApps.list(context, prefs)) {
            if (out.size() >= MAX || added >= RECENT) break;
            if (skip.contains(entry.pkg)) continue;
            if (!ProfileRules.packageVisible(
                    prefs.currentProfile(), entry.pkg, prefs.kidAllowed())) continue;
            App app = repo.app(entry.pkg);
            if (app == null) continue;
            Words words = Ui.words(context);
            String opened =
                    entry.at > 0
                            ? Recency.describe(words, now, entry.at)
                            : words.stringName("recent_recently_used");
            out.add(ContentItem.app(words, app.pkg, AppOrder.label(prefs, app), opened));
            added++;
        }
    }
}
