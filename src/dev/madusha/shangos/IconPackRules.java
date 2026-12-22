package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Pure decisions for icon packs: where a pack's appfilter may live and in what order, which picture
 * wins, which package may be selected, and how a failed read is remembered. {@link IconPackLoader}
 * does the Android work; this class is unit tested ({@code IconPackRulesTest}) off-device.
 */
final class IconPackRules {
    private IconPackRules() {}

    /** Where an appfilter may live, in the order the loader tries them. */
    enum Source {
        XML,
        RAW,
        ASSETS
    }

    /** The standard compiled-XML resource first, then raw text, then assets. */
    static final Source[] SOURCES = {Source.XML, Source.RAW, Source.ASSETS};

    /** Asset file names tried under {@code assets/}. */
    static final String[] ASSET_NAMES = {"appfilter.xml", "appfilter"};

    /** What a tile draws, highest precedence first. */
    enum Picture {
        CUSTOM,
        PACK,
        BUNDLED,
        NONE
    }

    /** Custom tile art beats an icon pack, which beats the app's bundled picture. */
    static Picture picture(boolean custom, boolean pack, boolean bundled) {
        if (custom) return Picture.CUSTOM;
        if (pack) return Picture.PACK;
        if (bundled) return Picture.BUNDLED;
        return Picture.NONE;
    }

    /** The package to select: empty for None, and an invalid package name is refused. */
    static String packageName(String pkg) {
        return TileArtFiles.validPackage(pkg) ? pkg : "";
    }

    /** True when a read filter is worth using instead of trying the next source. */
    static boolean usable(IconPackFilter filter) {
        return filter != null && !filter.isEmpty();
    }

    /** A failed picture stays a miss when permanent, or after a bounded number of retries. */
    static boolean rememberFailure(boolean permanent, int attempts) {
        return permanent || attempts >= 2;
    }

    /** The next attempt count after a transient failure. */
    static int nextAttempts(int attempts) {
        return attempts < 0 ? 1 : attempts + 1;
    }

    /** Takes every waiting callback out of {@code map}, to run them after a lock is released. */
    static List<Runnable> drainWaiting(Map<String, List<Runnable>> map) {
        ArrayList<Runnable> out = new ArrayList<>();
        for (List<Runnable> list : map.values()) if (list != null) out.addAll(list);
        map.clear();
        return out;
    }
}
