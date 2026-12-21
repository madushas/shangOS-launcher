package dev.madusha.shangos;

import java.util.Set;

/**
 * Pure Now Playing copy/visibility decisions shared by {@link NowPlayingWidget}: whether a live
 * session may be shown (Kids see only allowed, non-hidden packages), the neutral hero/copy when a
 * Kid's active session is disallowed (no title, artist or app name leaks), and idle copy that
 * distinguishes no session from a blocked session. Unit tested without Android views.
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

    static String idleTitle(boolean blocked, boolean access) {
        if (blocked) return "Not available in Kids mode";
        return access ? "Nothing playing" : "See what's playing";
    }

    static String idleArtist(boolean blocked, boolean access) {
        if (blocked) return "This profile can't control that app.";
        return access
                ? "Music you play on this TV appears here."
                : "Allow notification access for shangOS.";
    }

    /**
     * The Home hero key, title and line for the widget. A disallowed Kid session always returns
     * the neutral blocked words and never includes the session's title, artist or app name.
     */
    static String[] hero(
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
                "music:blocked", "Not available in Kids mode", "This profile can't control that app."
            };
        if (hasSession)
            return new String[] {
                "music:" + title, title, Resume.join(artist, appName)
            };
        return access
                ? new String[] {
                    "music:none", "Now Playing", "Start music in an app and control it from Home."
                }
                : new String[] {
                    "music:allow",
                    "Now Playing",
                    "Allow notification access so shangOS can show and control the music playing on"
                            + " this TV. shangOS does not read your notifications."
                };
    }
}
