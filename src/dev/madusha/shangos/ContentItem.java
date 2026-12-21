package dev.madusha.shangos;

/**
 * One thing the Content first Home can show in its hero and its card row: a programme to resume or
 * start (from Android TV's Watch Next list), a live now-playing media session, an app, or the card
 * that asks for access to the Watch Next list. Only words and numbers, so the wording is unit
 * tested; the views are {@link ContentHero} and {@link WatchRail}. User-visible words come from
 * string resources through {@link Words}.
 */
final class ContentItem {
    static final int PROGRAMME = 0, APP = 1, ALLOW = 2, NOW_PLAYING = 3, FOLDER = 4;

    final int kind;

    /** A key that changes when the item or what it says changes: the hero fades only then. */
    final String key;

    /** The app it belongs to ({@code null} for the access card or a folder). */
    final String pkg;

    /** The folder shown by a {@link #FOLDER} item, else null. */
    final String folderId;

    /** What it is called, the app it is in (empty when the title is the app's own name). */
    final String title, source;

    /** The line under the title: episode, how much is left, or when the app was last opened. */
    final String meta;

    /** The few sentences about it, or empty. */
    final String description;

    /** The picture's link, or null; {@link #artKey} names any session artwork. */
    final String art, artKey, intentUri;

    /** How far you got, 0 to 1, or -1; and the words for what is left / elapsed over duration. */
    final float progress;

    final String left;

    /** What the main button says. */
    final String action;

    /** Live media-session state: playing, and which transport actions are available. */
    final boolean playing, canPrevious, canNext;

    private ContentItem(
            int kind,
            String key,
            String pkg,
            String title,
            String source,
            String meta,
            String description,
            String art,
            String artKey,
            String intentUri,
            float progress,
            String left,
            String action,
            boolean playing,
            boolean canPrevious,
            boolean canNext,
            String folderId) {
        this.kind = kind;
        this.key = key;
        this.pkg = pkg;
        this.folderId = folderId;
        this.title = title;
        this.source = source;
        this.meta = meta;
        this.description = description == null ? "" : description.trim();
        this.art = art;
        this.artKey = artKey == null ? "" : artKey;
        this.intentUri = intentUri;
        this.progress = progress;
        this.left = left;
        this.action = action;
        this.playing = playing;
        this.canPrevious = canPrevious;
        this.canNext = canNext;
    }

    /**
     * A programme from Watch Next in {@code appLabel}'s app. Without a title it is the app (so the
     * card is never blank); the line under the title says the episode and its name, or what kind of
     * entry it is (next episode, new, watchlist) when you have not started it.
     */
    static ContentItem programme(
            Words words,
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
        String left = started ? Resume.left(words, duration - position) : "";
        String state = Resume.state(words, type, started);
        String number = Resume.episode(words, season, episode);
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
                "",
                intentUri,
                Resume.progress(position, duration),
                left,
                words.stringName(
                        started || type == Resume.CONTINUE
                                ? "content_action_resume"
                                : "content_action_watch"),
                false,
                false,
                false,
                null);
    }

    /**
     * A live now-playing session: {@code title} is the track, {@code artist} its line and
     * {@code appLabel} the app it plays in. The key deliberately omits the ticking position text,
     * so progress updates do not rebuild the row.
     */
    static ContentItem nowPlaying(
            Words words,
            String pkg,
            String appLabel,
            String title,
            String artist,
            String artUri,
            String artKey,
            boolean playing,
            float progress,
            String left,
            boolean canPrevious,
            boolean canNext) {
        String key =
                "np:"
                        + pkg
                        + ":"
                        + title
                        + ":"
                        + artist
                        + ":"
                        + artKey
                        + ":"
                        + playing
                        + ":"
                        + canPrevious
                        + ":"
                        + canNext;
        return new ContentItem(
                NOW_PLAYING,
                key,
                pkg,
                title,
                appLabel,
                artist,
                "",
                artUri,
                artKey,
                null,
                progress,
                left,
                words.stringName(playing ? "content_action_pause" : "content_action_play"),
                playing,
                canPrevious,
                canNext,
                null);
    }

    /** An app with nothing to resume: its name and when it was last opened ({@code opened}). */
    static ContentItem app(Words words, String pkg, String label, String opened) {
        return new ContentItem(
                APP,
                "app:" + pkg + ":" + opened,
                pkg,
                label,
                "",
                opened,
                "",
                null,
                "",
                null,
                -1,
                "",
                words.stringName("common_open"),
                false,
                false,
                false,
                null);
    }

    /** A folder tile with focus on Content first: its name, app count and Open action. */
    static ContentItem folder(Words words, String folderId, String label, int count) {
        return new ContentItem(
                FOLDER,
                "folder:" + folderId + ":" + count,
                null,
                label,
                "",
                words.pluralName("common_app_count", count, count),
                "",
                null,
                "",
                null,
                -1,
                "",
                words.stringName("common_open"),
                false,
                false,
                false,
                folderId);
    }

    /** The card that asks to read the Continue watching list. */
    static ContentItem allow(Words words) {
        return new ContentItem(
                ALLOW,
                "allow",
                null,
                words.stringName("content_continue_watching"),
                "",
                words.stringName("common_allow_access"),
                words.stringName("content_allow_description"),
                null,
                "",
                null,
                -1,
                "",
                words.stringName("common_allow_access"),
                false,
                false,
                false,
                null);
    }

    /** The words on a card under its title: how much is left, the meta line, or the artist. */
    String caption() {
        if (kind == NOW_PLAYING) return meta;
        return left.isEmpty() ? meta : left;
    }

    /** True when this item is content that should be preferred on launch over an app tile. */
    boolean featured() {
        return kind == NOW_PLAYING || kind == PROGRAMME;
    }
}
