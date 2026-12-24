package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure map of which base preference keys are kept per profile (stored under {@code
 * p.<profileId>.<baseKey>}) and which stay global. Also owns the strict parser for namespaced keys
 * so Prefs migration and BackupFormat validate them the same way.
 *
 * <p>Per-profile personalisation: order, hidden, folders, home_layout, home_layout_rows, home_rows,
 * home_style, layout_size, wallpaper, look, tile_shape, icon_pack, app_names, widget_order,
 * widget_off, posters, now_playing_chip, apps_below, apps_sort, glass, glass_strength, name,
 * calm and the 1.0 kid time-limit string. The icon pack is a package name; a restore to a TV
 * without that pack falls back to the bundled icons. Reserved
 * profile data: kid_allowed, locked and pin_hash (never backed up). Everything else (setup,
 * performance, motion/sound, clock/ambient/stage display, privacy/network, weather caches, recent
 * apps, crashes, schema/version flags, restore transaction and the shared photo file/marker) stays
 * global. Recent apps stay global and are visibility-filtered only (not per-profile isolated):
 * kid-opened apps are recorded in the same TV-wide list and appear in adult recents, while kids see
 * only allowed, non-hidden entries. Custom tile art is stored per profile in {@code
 * filesDir/tile_art/<profileId>/} (not in the preference store); a v1 backup carries the active
 * profile's art as flat entries and restores it into the backup's active profile.
 */
final class ProfileKeys {
    private ProfileKeys() {}

    static final String PREFIX = "p.";
    static final String PROFILES = "profiles";
    static final String ACTIVE_PROFILE = "active_profile";
    static final String PIN_HASH = "pin_hash";
    static final String KID_ALLOWED = "kid_allowed";
    static final String LOCKED = "locked";

    enum Type {
        BOOLEAN,
        INTEGER,
        STRING,
        STRING_SET
    }

    private static final LinkedHashMap<String, Type> PERSONAL = new LinkedHashMap<>();
    private static final LinkedHashMap<String, Type> SCOPED = new LinkedHashMap<>();

    static {
        personal("order", Type.STRING);
        personal("hidden", Type.STRING_SET);
        personal("folders", Type.STRING);
        personal("home_layout", Type.STRING);
        personal("home_layout_rows", Type.INTEGER);
        personal("home_rows", Type.STRING);
        personal("home_style", Type.STRING);
        personal("layout_size", Type.STRING);
        personal("wallpaper", Type.INTEGER);
        personal("look", Type.STRING);
        personal("tile_shape", Type.STRING);
        personal("icon_pack", Type.STRING);
        personal("app_names", Type.STRING);
        personal("widget_order", Type.STRING);
        personal("widget_off", Type.STRING);
        personal("widget_sizes", Type.STRING);
        personal("posters", Type.INTEGER);
        personal("now_playing_chip", Type.BOOLEAN);
        personal("apps_below", Type.BOOLEAN);
        personal("apps_sort", Type.STRING);
        personal("glass", Type.BOOLEAN);
        personal("glass_strength", Type.INTEGER);
        personal("name", Type.STRING);
        personal("calm", Type.BOOLEAN);
        personal("kid_limits", Type.STRING);
        SCOPED.put(PIN_HASH, Type.STRING);
        SCOPED.put(KID_ALLOWED, Type.STRING_SET);
        SCOPED.put(LOCKED, Type.STRING_SET);
    }

    private static void personal(String key, Type type) {
        PERSONAL.put(key, type);
        SCOPED.put(key, type);
    }

    static final Set<String> PERSONAL_KEYS = Collections.unmodifiableSet(PERSONAL.keySet());
    static final Set<String> SCOPED_KEYS = Collections.unmodifiableSet(SCOPED.keySet());

    static boolean isPersonalKey(String base) {
        return base != null && PERSONAL.containsKey(base);
    }

    static boolean isScopedBase(String base) {
        return base != null && SCOPED.containsKey(base);
    }

    /** Profile data that may be backed up: personalisation plus kid allowlist and app locks. */
    static boolean isBackupBase(String base) {
        return isPersonalKey(base) || KID_ALLOWED.equals(base) || LOCKED.equals(base);
    }

    static boolean isPinKey(String base) {
        return base != null && base.startsWith("pin");
    }

    static Type typeOf(String base) {
        return base == null ? null : SCOPED.get(base);
    }

    /**
     * Hydrates profiles from the live namespaced preference values (the authoritative settings),
     * falling back to each registry profile's stored field when a key is absent or mistyped.
     */
    static ArrayList<Profiles.Profile> hydrate(
            Map<String, ?> all, List<Profiles.Profile> profiles, Words words) {
        ArrayList<Profiles.Profile> out = new ArrayList<>();
        if (profiles == null) return out;
        for (Profiles.Profile p : profiles) if (p != null) out.add(hydrate(all, p, words));
        return out;
    }

    private static Profiles.Profile hydrate(
            Map<String, ?> all, Profiles.Profile p, Words words) {
        if (all == null) return p;
        String order = string(all, p.id, "order", p.order);
        Set<String> hidden = strings(all, p.id, "hidden", p.hidden);
        String folders = string(all, p.id, "folders", p.folders);
        String homeStyle = string(all, p.id, "home_style", p.homeStyle);
        String layoutSize = string(all, p.id, "layout_size", p.layoutSize);
        int wallpaper = integer(all, p.id, "wallpaper", p.wallpaper);
        String greeting = string(all, p.id, "name", p.greeting);
        return new Profiles.Profile(
                words,
                p.id,
                p.name,
                p.kind,
                order,
                hidden,
                folders,
                homeStyle,
                layoutSize,
                wallpaper,
                greeting);
    }

    private static Object live(Map<String, ?> all, String id, String base) {
        String key = key(id, base);
        return key != null && all.containsKey(key) ? all.get(key) : null;
    }

    private static String string(Map<String, ?> all, String id, String base, String fallback) {
        Object value = live(all, id, base);
        return value instanceof String ? (String) value : fallback;
    }

    private static int integer(Map<String, ?> all, String id, String base, int fallback) {
        Object value = live(all, id, base);
        return value instanceof Integer ? (Integer) value : fallback;
    }

    private static Set<String> strings(
            Map<String, ?> all, String id, String base, Set<String> fallback) {
        Object value = live(all, id, base);
        if (!(value instanceof Set)) return fallback;
        HashSet<String> out = new HashSet<>();
        for (Object item : (Set<?>) value) if (item instanceof String) out.add((String) item);
        return out;
    }

    /** The canonical namespaced key, or null when the id or base key is invalid. */
    static String key(String id, String base) {
        if (!Profiles.validId(id) || !isScopedBase(base)) return null;
        return PREFIX + id + "." + base;
    }

    /** The {@code p.<id>.} prefix for a valid profile id, or null. */
    static String prefix(String id) {
        return Profiles.validId(id) ? PREFIX + id + "." : null;
    }

    /** The profile id of a well-formed {@code p.<id>.<base>} key, or null. */
    static String ownerOf(String key) {
        return parseId(key);
    }

    /** The scoped base key of a well-formed {@code p.<id>.<base>} key, or null. */
    static String baseOf(String key) {
        if (key == null || !key.startsWith(PREFIX)) return null;
        int dot = key.indexOf('.', PREFIX.length());
        if (dot <= PREFIX.length() || dot + 1 >= key.length()) return null;
        String id = key.substring(PREFIX.length(), dot);
        if (!Profiles.validId(id)) return null;
        String base = key.substring(dot + 1);
        return isScopedBase(base) ? base : null;
    }

    private static String parseId(String key) {
        if (key == null || !key.startsWith(PREFIX)) return null;
        int dot = key.indexOf('.', PREFIX.length());
        if (dot <= PREFIX.length() || dot + 1 >= key.length()) return null;
        String id = key.substring(PREFIX.length(), dot);
        if (!Profiles.validId(id)) return null;
        return isScopedBase(key.substring(dot + 1)) ? id : null;
    }
}
