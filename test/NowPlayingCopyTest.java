package dev.madusha.shangos;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class NowPlayingCopyTest {
    private static final Words W = TestStrings.words();
    private static Profiles.Profile kid() {
        return new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID);
    }

    private static Profiles.Profile adult() {
        return new Profiles.Profile(W, "me", "Me", Profiles.Kind.ADULT);
    }

    @Test
    public void idleKidCopyIsNotTheBlockedMessageAndNoSessionIsAllowed() {
        Profiles.Profile kid = kid();
        Set<String> allowed = new HashSet<>(Collections.singletonList("com.allowed"));
        assertFalse(NowPlayingCopy.hasMedia(kid, false, false, null, allowed));
        assertFalse(NowPlayingCopy.blocked(kid, false, false, null, allowed));
        assertEquals("Nothing playing", NowPlayingCopy.idleTitle(W, false, true));
        assertEquals("Music you play on this TV appears here.", NowPlayingCopy.idleArtist(W, false, true));
        assertEquals("See what's playing", NowPlayingCopy.idleTitle(W, false, false));
        assertEquals("Allow notification access for shangOS.", NowPlayingCopy.idleArtist(W, false, false));
        String[] idle = NowPlayingCopy.hero(W, kid, false, null, allowed, "Song", "Artist", "App", true);
        assertEquals("music:none", idle[0]);
        assertEquals("Now Playing", idle[1]);
        String[] allow = NowPlayingCopy.hero(W, kid, false, null, allowed, "Song", "Artist", "App", false);
        assertEquals("music:allow", allow[0]);
    }

    @Test
    public void disallowedKidSessionIsNeutralInWidgetAndHero() {
        Profiles.Profile kid = kid();
        Set<String> allowed = new HashSet<>(Collections.singletonList("com.allowed"));
        boolean has =
                NowPlayingCopy.hasMedia(kid, true, false, "com.blocked", allowed);
        boolean blocked = NowPlayingCopy.blocked(kid, true, false, "com.blocked", allowed);
        assertFalse(has);
        assertTrue(blocked);
        assertEquals("Not available in Kids mode", NowPlayingCopy.idleTitle(W, blocked, true));
        assertEquals("This profile can't control that app.", NowPlayingCopy.idleArtist(W, blocked, true));
        String[] hero =
                NowPlayingCopy.hero(
                        W,
                        kid, true, "com.blocked", allowed, "Secret song", "Secret artist", "Secret app", true);
        assertEquals("music:blocked", hero[0]);
        assertEquals("Not available in Kids mode", hero[1]);
        assertEquals("This profile can't control that app.", hero[2]);
        for (String part : hero) {
            assertFalse(part, part.contains("Secret"));
        }
    }

    @Test
    public void allowedKidAndAdultSessionsShowMediaAndHero() {
        Profiles.Profile kid = kid();
        Profiles.Profile adult = adult();
        Set<String> allowed = new HashSet<>(Arrays.asList("com.allowed", "com.other"));
        assertTrue(NowPlayingCopy.hasMedia(kid, true, false, "com.allowed", allowed));
        assertFalse(NowPlayingCopy.blocked(kid, true, false, "com.allowed", allowed));
        String[] kidHero =
                NowPlayingCopy.hero(
                        W,
                        kid, true, "com.allowed", allowed, "Song", "Artist", "App", true);
        assertEquals("music:Song", kidHero[0]);
        assertEquals("Song", kidHero[1]);
        assertTrue(kidHero[2].contains("Artist"));
        assertTrue(kidHero[2].contains("App"));
        assertTrue(NowPlayingCopy.hasMedia(adult, true, false, "com.other", Collections.emptySet()));
        assertFalse(NowPlayingCopy.blocked(adult, true, false, null, Collections.emptySet()));
        assertTrue(NowPlayingCopy.hasMedia(kid, true, false, "com.allowed", allowed));
        // Promo (debug) always renders as media, even for a kid.
        assertTrue(NowPlayingCopy.hasMedia(kid, true, true, "com.blocked", allowed));
        assertFalse(NowPlayingCopy.blocked(kid, true, true, "com.blocked", allowed));
    }
}
