package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.*;

public class ProfileKeysTest {
    @Test
    public void personalKeysAreNamespacedAndGlobalsStayGlobal() {
        String[] perProfile = {
            "order", "hidden", "folders", "home_layout", "home_layout_rows", "home_rows",
            "home_style", "layout_size", "wallpaper", "look", "tile_shape", "icon_pack", "app_names",
            "widget_order", "widget_off", "posters", "now_playing_chip", "apps_below", "apps_sort",
            "glass", "glass_strength", "name", "calm", "kid_limits"
        };
        for (String key : perProfile) {
            assertTrue(key, ProfileKeys.isPersonalKey(key));
            assertTrue(key, ProfileKeys.isScopedBase(key));
            assertEquals("p.me." + key, ProfileKeys.key("me", key));
            assertTrue(key, ProfileKeys.isBackupBase(key));
        }
        String[] globals = {
            "perf",
            "motion",
            "sound",
            "offline",
            "weather",
            "recent",
            "crashes",
            "v",
            "last_seen_version",
            "profiles",
            "active_profile",
            "fresh_install",
            "restore_txn",
            "setup_done",
            "setup_step",
            "photo",
            "clock",
            "ambient",
            "stage",
            "names_mode",
            "status_mode",
            "temp_unit",
            "preview_width",
            "asked_listings",
            "place_pinned"
        };
        for (String key : globals) {
            assertFalse(key, ProfileKeys.isPersonalKey(key));
            assertFalse(key, ProfileKeys.isScopedBase(key));
        }
        assertTrue(ProfileKeys.isScopedBase("kid_allowed"));
        assertTrue(ProfileKeys.isScopedBase("locked"));
        assertTrue(ProfileKeys.isScopedBase("pin_hash"));
        assertTrue(ProfileKeys.isBackupBase("kid_allowed"));
        assertTrue(ProfileKeys.isBackupBase("locked"));
        assertFalse("PIN hashes are never backup data", ProfileKeys.isBackupBase("pin_hash"));
        assertTrue(ProfileKeys.isPinKey("pin_hash"));
    }

    @Test
    public void namespacedKeyParsingIsStrict() {
        assertEquals("me", ProfileKeys.ownerOf("p.me.order"));
        assertEquals("order", ProfileKeys.baseOf("p.me.order"));
        assertEquals("kid_1-a", ProfileKeys.ownerOf("p.kid_1-a.home_layout"));
        assertEquals("p.kid_1-a.", ProfileKeys.prefix("kid_1-a"));
        assertEquals("p.me.kid_allowed", ProfileKeys.key("me", "kid_allowed"));
        assertEquals("p.me.pin_hash", ProfileKeys.key("me", "pin_hash"));
        assertNull(ProfileKeys.key("ME", "order"));
        assertNull(ProfileKeys.key("", "order"));
        assertNull(ProfileKeys.key("a.b", "order"));
        assertNull(ProfileKeys.key("me", "perf"));
        assertNull(ProfileKeys.key(null, "order"));
        assertNull(ProfileKeys.key("me", null));
        String[] bad = {
            "p.ME.order",
            "p..order",
            "p.me.",
            "p.me",
            "pr.me.order",
            "p.me.unknown",
            "p.me.order.extra",
            "p.me.perf",
            "p.me/order",
            "p.me.order ",
            " p.me.order",
            "p." + new String(new char[25]).replace('\0', 'a') + ".order",
            "order"
        };
        for (String key : bad) {
            assertNull(key, ProfileKeys.ownerOf(key));
            assertNull(key, ProfileKeys.baseOf(key));
        }
    }
}
