package dev.madusha.shangos;

/**
 * Pure Content first row paging and progress-tick decisions. Rail rows share one slot, so these
 * helpers pick the first/active/next/previous row that actually has cards and decide whether a
 * one-second Now Playing progress tick is needed at all. Kept free of Views so they are unit
 * tested.
 */
final class ContentRows {
    private ContentRows() {}

    /** Index of the first rail with cards, or -1 when every rail is empty. */
    static int firstWithCards(boolean[] hasCards) {
        if (hasCards == null) return -1;
        for (int i = 0; i < hasCards.length; i++) if (hasCards[i]) return i;
        return -1;
    }

    /**
     * Keeps {@code active} when it still has cards, otherwise falls back to the first non-empty.
     */
    static int activeOrFirst(int active, boolean[] hasCards) {
        if (hasCards == null) return -1;
        if (active >= 0 && active < hasCards.length && hasCards[active]) return active;
        return firstWithCards(hasCards);
    }

    /** Next rail after {@code from} with cards, skipping empty rows; -1 when none follows. */
    static int nextWithCards(int from, boolean[] hasCards) {
        if (hasCards == null) return -1;
        for (int i = Math.max(0, from + 1); i < hasCards.length; i++) if (hasCards[i]) return i;
        return -1;
    }

    /** Previous rail before {@code from} with cards, skipping empty rows; -1 when none precedes. */
    static int previousWithCards(int from, boolean[] hasCards) {
        if (hasCards == null) return -1;
        for (int i = Math.min(from - 1, hasCards.length - 1); i >= 0; i--)
            if (hasCards[i]) return i;
        return -1;
    }

    /** True only when a Now Playing progress tick can update something visible. */
    static boolean needsProgressTick(boolean heroNowPlaying, boolean displayedRailHasNowPlaying) {
        return heroNowPlaying || displayedRailHasNowPlaying;
    }

    /**
     * Hero state after Up pages to rail {@code targetRail}: the first/top rail restores the
     * expanded hero, while moving between any lower rails stays compact.
     */
    static boolean railUpExpands(int targetRail) {
        return targetRail == 0;
    }
}
