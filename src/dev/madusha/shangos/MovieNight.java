package dev.madusha.shangos;

/**
 * Pure Movie night state (0.9.2): session-only, never persisted. A fresh launcher process starts
 * with it off, so Activity recreation always restores the normal top bar and wallpaper effects.
 */
final class MovieNight {
    private boolean active;

    boolean isActive() {
        return active;
    }

    /** Flips the state and returns the new value (true: movie night is on). */
    boolean toggle() {
        active = !active;
        return active;
    }

    /** Ends movie night and restores the normal launcher; returns true when it was active. */
    boolean restore() {
        boolean was = active;
        active = false;
        return was;
    }

    /** True when Menu must be intercepted before focused views (the top bar is hidden). */
    static boolean interceptMenu(boolean movieNightActive, boolean isMenuKey) {
        return movieNightActive && isMenuKey;
    }
}
