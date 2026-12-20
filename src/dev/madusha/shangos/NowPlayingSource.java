package dev.madusha.shangos;

/** Builds the live Now Playing card for Content first from the shared {@link NowPlayingSession}. */
final class NowPlayingSource {
    private NowPlayingSource() {}

    /** The current session as a card item, or null when there is no live session with a title. */
    static ContentItem item(NowPlayingSession session, Prefs prefs, AppRepo repo) {
        if (session == null || !session.active() || !session.has()) return null;
        String pkg = session.appPackage();
        App app = pkg == null ? null : repo.app(pkg);
        String label = app == null ? "" : AppOrder.label(prefs, app);
        boolean timed = session.duration() > 0;
        return ContentItem.nowPlaying(
                pkg,
                label,
                session.title(),
                session.artist(),
                session.artUri(),
                session.artKey(),
                session.playing(),
                timed ? session.progress() : -1f,
                timed ? session.positionText() : "",
                session.canPrevious(),
                session.canNext());
    }
}
