package dev.madusha.shangos;

import java.util.Set;

/**
 * Pure Now Playing copy/visibility decisions shared by {@link NowPlayingWidget}: whether a live
 * session may be shown (Kids see only allowed, non-hidden packages), the neutral hero/copy when a
 * Kid's active session is disallowed (no title, artist or app name leaks), and idle copy that
 * distinguishes no session from a blocked session. Unit tested without Android views; the words
 * come from string resources through {@link Words}.
 */
final class NowPlayingCopy {
    private NowPlayingCopy() {}

    /** True when the widget should show live media controls/title (or Promo in debug). */
    static boolean hasMedia(
            Profiles.Profile profile,
            boolean hasSession,
            boolean promo,
            String pkg,
            Set<String> kidAllowed) {
        return promo || (hasSession && ProfileRules.mediaAllowed(profile, pkg, kidAllowed));
    }

    /** True when a real session exists but the current profile may not see/control it. */
    static boolean blocked(
            Profiles.Profile profile,
            boolean hasSession,
            boolean promo,
            String pkg,
            Set<String> kidAllowed) {
        return !promo && hasSession && !ProfileRules.mediaAllowed(profile, pkg, kidAllowed);
    }

    static String idleTitle(Words words, boolean blocked, boolean access) {
        if (blocked) return words.stringName("common_not_available_kids_mode");
        return words.stringName(access ? "now_playing_idle_nothing" : "now_playing_idle_see");
    }

    static String idleArtist(Words words, boolean blocked, boolean access) {
        if (blocked) return words.stringName("now_playing_blocked_artist");
        return words.stringName(
                access ? "now_playing_idle_artist_access" : "now_playing_idle_artist_allow");
    }

    /**
     * The Home hero key, title and line for the widget. A disallowed Kid session always returns
     * the neutral blocked words and never includes the session's title, artist or app name.
     */
    static String[] hero(
            Words words,
            Profiles.Profile profile,
            boolean hasSession,
            String pkg,
            Set<String> kidAllowed,
            String title,
            String artist,
            String appName,
            boolean access) {
        if (hasSession && !ProfileRules.mediaAllowed(profile, pkg, kidAllowed))
            return new String[] {
                "music:blocked",
                words.stringName("common_not_available_kids_mode"),
                words.stringName("now_playing_blocked_artist")
            };
        if (hasSession)
            return new String[] {
                "music:" + title, title, Resume.join(artist, appName)
            };
        String nowPlaying = words.stringName("now_playing_title");
        return access
                ? new String[] {
                    "music:none",
                    nowPlaying,
                    words.stringName("now_playing_idle_hero_access")
                }
                : new String[] {
                    "music:allow",
                    nowPlaying,
                    words.stringName("now_playing_idle_hero_allow")
                };
    }
}
