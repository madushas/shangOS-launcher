package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ContentItemTest {
    private static final long MIN = 60000;
    private static final Words W = TestStrings.words();

    private static ContentItem show(long position, long duration, int type, String title) {
        return ContentItem.programme(
                W,
                "7",
                "tv.app",
                "Streamer",
                title,
                "4",
                "3",
                "The Door",
                "A description. ",
                "art",
                "intent:#Intent;end",
                position,
                duration,
                type);
    }

    @Test
    public void aProgrammeInProgressSaysWhereYouAre() {
        ContentItem i = show(30 * MIN, 48 * MIN, Resume.CONTINUE, "Stranger Things");
        assertEquals(ContentItem.PROGRAMME, i.kind);
        assertEquals("Stranger Things", i.title);
        assertEquals("Streamer", i.source);
        assertEquals("S4 E3 · The Door · 18 min left", i.meta);
        assertEquals("18 min left", i.left);
        assertEquals("18 min left", i.caption());
        assertEquals("Resume", i.action);
        assertEquals(30f / 48f, i.progress, .001f);
        assertEquals("A description.", i.description);
        assertEquals("art", i.art);
    }

    @Test
    public void aProgrammeNotStartedSaysWhatKindOfEntryItIs() {
        assertTrue(show(0, 0, Resume.NEXT, "X").meta.endsWith("Next episode"));
        assertTrue(show(0, 0, Resume.NEW, "X").meta.endsWith("New"));
        assertTrue(show(0, 0, Resume.WATCHLIST, "X").meta.endsWith("Watchlist"));
        assertEquals("Watch", show(0, 0, Resume.NEXT, "X").action);
        assertEquals(-1f, show(0, 0, Resume.NEXT, "X").progress, 0);
        assertEquals("Resume", show(0, 0, Resume.CONTINUE, "X").action);
    }

    @Test
    public void withoutATitleTheProgrammeIsTheApp() {
        ContentItem i = show(0, 0, Resume.NEW, "");
        assertEquals("Streamer", i.title);
        assertEquals("", i.source);
        assertEquals("Streamer", show(0, 0, Resume.NEW, null).title);
    }

    @Test
    public void aNullDescriptionIsEmpty() {
        ContentItem i =
                ContentItem.programme(
                W,
                        "1", "p", "A", "T", null, null, null, null, null, null, 0, 0, Resume.NEW);
        assertEquals("", i.description);
        assertEquals("New", i.meta);
        assertNull(i.art);
    }

    @Test
    public void theKeyChangesWhenWhatIsShownChanges() {
        ContentItem a = show(10 * MIN, 48 * MIN, Resume.CONTINUE, "T");
        ContentItem same = show(10 * MIN, 48 * MIN, Resume.CONTINUE, "T");
        ContentItem later = show(20 * MIN, 48 * MIN, Resume.CONTINUE, "T");
        assertEquals(a.key, same.key);
        assertNotEquals(a.key, later.key);
    }

    @Test
    public void aNowPlayingItemCarriesItsStateAndArtistCaption() {
        ContentItem i =
                ContentItem.nowPlaying(
                        W,
                        "com.spotify.tv.android",
                        "Spotify",
                        "Golden Hour",
                        "Nova Lane",
                        null,
                        "b:1:300:Golden Hour",
                        true,
                        .25f,
                        "0:38 / 2:30",
                        true,
                        false);
        assertEquals(ContentItem.NOW_PLAYING, i.kind);
        assertEquals("Spotify", i.source);
        assertEquals("Golden Hour", i.title);
        assertEquals("Nova Lane", i.meta);
        assertEquals("Nova Lane", i.caption());
        assertEquals("Pause", i.action);
        assertTrue(i.playing);
        assertTrue(i.canPrevious);
        assertFalse(i.canNext);
        assertTrue(i.featured());
        ContentItem later =
                ContentItem.nowPlaying(
                        W,
                        "com.spotify.tv.android",
                        "Spotify",
                        "Golden Hour",
                        "Nova Lane",
                        null,
                        "b:1:300:Golden Hour",
                        true,
                        .3f,
                        "0:45 / 2:30",
                        true,
                        false);
        assertEquals(i.key, later.key); // progress ticks do not rebuild the row
        ContentItem paused =
                ContentItem.nowPlaying(
                        W,
                        "com.spotify.tv.android",
                        "Spotify",
                        "Golden Hour",
                        "Nova Lane",
                        null,
                        "b:1:300:Golden Hour",
                        false,
                        0f,
                        "",
                        true,
                        false);
        assertNotEquals(i.key, paused.key);
        assertEquals("Play", paused.action);
    }

    @Test
    public void anAppAndTheAccessCard() {
        ContentItem app = ContentItem.app(W, "p.k", "Plex", "Opened 2 hours ago");
        assertEquals(ContentItem.APP, app.kind);
        assertEquals("Plex", app.title);
        assertEquals("Opened 2 hours ago", app.caption());
        assertEquals("Open", app.action);
        assertEquals(-1f, app.progress, 0);
        ContentItem allow = ContentItem.allow(W);
        assertEquals(ContentItem.ALLOW, allow.kind);
        assertNull(allow.pkg);
        assertEquals("Allow access", allow.action);
        assertTrue(allow.description.contains("Continue watching"));
    }
}
