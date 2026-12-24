package dev.madusha.shangos;

/**
 * Pure visibility/focusability arithmetic for {@link ContentHero}'s expanded and compact title-band
 * states. Compact shows only the source/title/meta and hides the description, primary button,
 * transports and progress from view and focus; expanded restores them for the focused item.
 */
final class ContentHeroState {
    private ContentHeroState() {}

    static boolean descriptionVisible(
            boolean expanded, boolean descriptionLayout, boolean hasDescription) {
        return expanded && descriptionLayout && hasDescription;
    }

    /** The primary action is never hidden: at worst the title band keeps it. */
    static boolean buttonVisible(boolean expanded) {
        return true;
    }

    static boolean controlFocusable(boolean expanded) {
        return true;
    }

    static boolean showPrevious(boolean expanded, boolean nowPlaying, boolean canPrevious) {
        return expanded && nowPlaying && canPrevious;
    }

    static boolean showNext(boolean expanded, boolean nowPlaying, boolean canNext) {
        return expanded && nowPlaying && canNext;
    }

    static boolean infoVisible(boolean expanded) {
        return expanded;
    }

    static boolean progressVisible(boolean expanded, boolean hasProgress) {
        return expanded && hasProgress;
    }

    /** Number of focusable hero controls in left-to-right order: button, then transports. */
    static int controlCount(
            boolean expanded, boolean nowPlaying, boolean canPrevious, boolean canNext) {
        int count = buttonVisible(expanded) ? 1 : 0;
        if (showPrevious(expanded, nowPlaying, canPrevious)) count++;
        if (showNext(expanded, nowPlaying, canNext)) count++;
        return count;
    }
}
