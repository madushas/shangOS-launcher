package dev.madusha.shangos;

/**
 * One thing the Content first Home can show in its hero and its Continue watching row: a programme
 * to resume or start (from Android TV's Watch Next list), an app (when there is nothing to resume),
 * or the card that asks for access to that list. Only words and numbers, so the wording is unit
 * tested; the views are {@link ContentHero} and {@link WatchRail}.
 */
final class ContentItem {
    static final int PROGRAMME = 0, APP = 1, ALLOW = 2;

    final int kind;

    /** A key that changes when the item or what it says changes: the hero fades only then. */
    final String key;

    /** The app it belongs to ({@code null} for the access card). */
    final String pkg;

    /** What it is called, the app it is in (empty when the title is the app's own name). */
    final String title, source;

    /** The line under the title: episode, how much is left, or when the app was last opened. */
    final String meta;

    /** The few sentences about it, or empty. */
    final String description;

    /** The picture's link (a programme only), the intent that resumes it, or null. */
    final String art, intentUri;

    /** How far you got, 0 to 1, or -1; and the words for what is left. */
    final float progress;

    final String left;

    /** What the main button says. */
    final String action;

    private ContentItem(
            int kind,
            String key,
            String pkg,
            String title,
            String source,
            String meta,
            String description,
            String art,
            String intentUri,
            float progress,
            String left,
            String action) {
        this.kind = kind;
        this.key = key;
        this.pkg = pkg;
        this.title = title;
        this.source = source;
        this.meta = meta;
        this.description = description == null ? "" : description.trim();
        this.art = art;
        this.intentUri = intentUri;
        this.progress = progress;
        this.left = left;
        this.action = action;
    }

    /**
     * A programme from Watch Next in {@code appLabel}'s app. Without a title it is the app (so the
     * card is never blank); the line under the title says the episode and its name, or what kind of
     * entry it is (next episode, new, watchlist) when you have not started it.
     */
    static ContentItem programme(
            String id,
            String pkg,
            String appLabel,
            String title,
            String season,
            String episode,
            String episodeTitle,
            String description,
            String art,
            String intentUri,
            long position,
            long duration,
            int type) {
        boolean started = Resume.started(position, duration);
        String left = started ? Resume.left(duration - position) : "";
        String state =
                started
                        ? ""
                        : type == Resume.NEXT
                                ? "Next episode"
                                : type == Resume.NEW
                                        ? "New"
                                        : type == Resume.WATCHLIST ? "Watchlist" : "";
        String number = Resume.episode(season, episode);
        String meta = Resume.join(Resume.join(number, episodeTitle), Resume.join(state, left));
        boolean named = title != null && !title.isEmpty();
        return new ContentItem(
                PROGRAMME,
                "tv:" + id + ":" + left + ":" + meta,
                pkg,
                named ? title : appLabel,
                named ? appLabel : "",
                meta,
                description,
                art,
                intentUri,
                Resume.progress(position, duration),
                left,
                started || type == Resume.CONTINUE ? "Resume" : "Watch");
    }

    /** An app with nothing to resume: its name and when it was last opened ({@code opened}). */
    static ContentItem app(String pkg, String label, String opened) {
        return new ContentItem(
                APP,
                "app:" + pkg + ":" + opened,
                pkg,
                label,
                "",
                opened,
                "",
                null,
                null,
                -1,
                "",
                "Open");
    }

    /** The card that asks to read the Continue watching list. */
    static ContentItem allow() {
        return new ContentItem(
                ALLOW,
                "allow",
                null,
                "Continue watching",
                "",
                "Allow access",
                "Allow shangOS to read the Continue watching list that your apps share with"
                        + " Android TV.",
                null,
                null,
                -1,
                "",
                "Allow access");
    }

    /** The words on a card under its title: how much is left, or the meta line. */
    String caption() {
        return left.isEmpty() ? meta : left;
    }
}
