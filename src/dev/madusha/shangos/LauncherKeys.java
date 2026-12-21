package dev.madusha.shangos;

import android.view.KeyEvent;

/**
 * Activity-level key routing for the launcher (0.9.2): while Movie night hides the top bar, Menu
 * is intercepted before focused tiles can open their app menus, so Quick panel is always reachable;
 * when Movie night is off, Search and Menu are handled only after focused views decline them.
 */
final class LauncherKeys {
    private LauncherKeys() {}

    static boolean movieNightMenu(Navigator navigator, KeyEvent event) {
        if (navigator == null
                || !MovieNight.interceptMenu(
                        navigator.movieNightActive(),
                        event.getKeyCode() == KeyEvent.KEYCODE_MENU)) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0)
            navigator.quickPanel();
        return true;
    }

    static boolean onKeyDown(Navigator navigator, int keyCode, KeyEvent event) {
        if (navigator == null || event.getRepeatCount() != 0) return false;
        if (keyCode == KeyEvent.KEYCODE_SEARCH) return navigator.searchKey();
        return keyCode == KeyEvent.KEYCODE_MENU && navigator.quickPanel();
    }
}
