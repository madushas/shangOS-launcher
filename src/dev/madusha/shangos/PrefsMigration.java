package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Pure preference schema migration plan (1 -> 5) over a snapshot map. Prefs applies the returned
 * puts/removes in one editor. Schema 4 copies existing personalisation base keys to {@code
 * p.me.<base>} preserving exact typed values, seeds the default "Me" adult profile from those
 * values, sets active_profile and removes the old base keys; global keys are untouched. Schema 5
 * moves the saved photo slot from index 11 to 16 because five calm looks were added before
 * "Your photo" (see {@link #normalizeWallpaper}); every other saved index keeps its meaning.
 */
final class PrefsMigration {
    private PrefsMigration() {}

    static final int SCHEMA = 5;
    private static final int DEFAULT_WALLPAPER = 0;

    /**
     * The old and new index of "Your photo" in Wallpaper.LOOKS: 11 was the last of eleven looks,
     * and five calm looks now sit before it. Keep in step with Wallpaper.LOOKS and
     * Prefs.DEFAULT_WALLPAPER.
     */
    static final int OLD_PHOTO_INDEX = 11, PHOTO_INDEX = 16;

    static final class Plan {
        final TreeMap<String, Object> puts = new TreeMap<>();
        final LinkedHashSet<String> removes = new LinkedHashSet<>();

        void put(String key, Object value) {
            removes.remove(key);
            puts.put(key, value);
        }

        void remove(String key) {
            puts.remove(key);
            removes.add(key);
        }

        boolean isEmpty() {
            return puts.isEmpty() && removes.isEmpty();
        }
    }

    static Plan plan(Words words, int version, Map<String, ?> snapshot) {
        Plan p = new Plan();
        if (version >= SCHEMA) return p;
        HashMap<String, Object> snap = new HashMap<>();
        if (snapshot != null) snap.putAll(snapshot);
        if (version < 1) {
            p.remove("silver_default");
            p.remove("scene_app_packages");
            snap.remove("silver_default");
            snap.remove("scene_app_packages");
        }
        if (version < 2) {
            int wp = intVal(snap.get("wallpaper"), DEFAULT_WALLPAPER);
            if (wp == 8 && Boolean.TRUE.equals(snap.get("photo"))) {
                wp = 11;
                snap.put("wallpaper", wp);
                p.put("wallpaper", wp);
            } else if (wp >= 11) {
                snap.put("wallpaper", DEFAULT_WALLPAPER);
                p.put("wallpaper", DEFAULT_WALLPAPER);
            }
        }
        if (version < 3) {
            Object legacyRows = snap.get("home_rows");
            if (legacyRows instanceof Integer) {
                int rows = Math.max(1, Math.min(2, (Integer) legacyRows));
                p.put("home_layout_rows", rows);
                p.remove("home_rows");
                snap.put("home_layout_rows", rows);
                snap.remove("home_rows");
            }
            if (!snap.containsKey("home_layout") && snap.containsKey("order")) {
                String order = strVal(snap.get("order"), "");
                Set<String> hidden = setVal(snap.get("hidden"));
                List<Folders.Folder> folders = Folders.parse(strVal(snap.get("folders"), ""));
                ArrayList<String> savedOrder =
                        order.isEmpty()
                                ? new ArrayList<>()
                                : new ArrayList<>(Arrays.asList(order.split(",")));
                String layout =
                        HomeLayout.serialize(HomeLayout.fromOrder(savedOrder, hidden, folders));
                p.put("home_layout", layout);
                snap.put("home_layout", layout);
            }
        }
        // Before schema 4 seeds a profile: a seeded default (the first calm look) is not the old
        // photo slot, while a real old base wallpaper 11 is moved first and then seeded.
        for (String key : normalizeWallpaper(words, snap, version < 5)) p.put(key, snap.get(key));
        if (version < 4) migrateProfiles(words, p, snap);
        p.put("v", SCHEMA);
        return p;
    }

    /**
     * Keeps the wallpapers coherent in a settings map. With {@code remapPhoto} (schema below 5)
     * the old photo index 11 becomes {@link #PHOTO_INDEX} in every wallpaper setting and in the
     * canonical profiles registry, since calm looks were inserted before "Your photo"; other
     * indices are unchanged. Then a profile with no live wallpaper key inherits its registry value,
     * so a later rename cannot write a stale registry default over the shown wallpaper. Mutates
     * {@code values} and returns the keys it changed. Shared with {@link RestoreSettings}.
     */
    static Set<String> normalizeWallpaper(
            Words words, Map<String, Object> values, boolean remapPhoto) {
        LinkedHashSet<String> changed = new LinkedHashSet<>();
        if (remapPhoto) {
            for (String key : new ArrayList<>(values.keySet())) {
                if (!"wallpaper".equals(key) && !"wallpaper".equals(ProfileKeys.baseOf(key)))
                    continue;
                Object value = values.get(key);
                if (value instanceof Integer && (Integer) value == OLD_PHOTO_INDEX) {
                    values.put(key, PHOTO_INDEX);
                    changed.add(key);
                }
            }
            Object saved = values.get(ProfileKeys.PROFILES);
            if (saved instanceof String && Profiles.isCanonical(words, (String) saved)) {
                ArrayList<Profiles.Profile> next = new ArrayList<>();
                boolean remapped = false;
                for (Profiles.Profile profile : Profiles.parse(words, (String) saved)) {
                    if (profile != null && profile.wallpaper == OLD_PHOTO_INDEX) {
                        next.add(profile.withWallpaper(PHOTO_INDEX));
                        remapped = true;
                    } else next.add(profile);
                }
                if (remapped) values.put(ProfileKeys.PROFILES, Profiles.encode(words, next));
            }
        }
        Object registry = values.get(ProfileKeys.PROFILES);
        if (registry instanceof String && Profiles.isCanonical(words, (String) registry)) {
            for (Profiles.Profile profile : Profiles.parse(words, (String) registry)) {
                String key = profile == null ? null : ProfileKeys.key(profile.id, "wallpaper");
                if (key == null || values.containsKey(key)) continue;
                values.put(key, profile.wallpaper);
                changed.add(key);
            }
        }
        return changed;
    }

    private static void migrateProfiles(
            Words words, Plan p, Map<String, Object> snap) {
        HashMap<String, Object> base = new HashMap<>();
        for (String key : ProfileKeys.PERSONAL_KEYS) {
            if (!snap.containsKey(key)) continue;
            Object value = snap.get(key);
            base.put(key, value);
            snap.remove(key);
            p.remove(key);
            if (matches(ProfileKeys.typeOf(key), value)) {
                String target = ProfileKeys.key(Profiles.DEFAULT_ID, key);
                p.put(target, value);
                snap.put(target, value);
            }
        }
        Object saved = snap.get(ProfileKeys.PROFILES);
        if (!(saved instanceof String) || ((String) saved).trim().isEmpty()) {
            Profiles.Profile me =
                    new Profiles.Profile(
                            words,
                            Profiles.DEFAULT_ID,
                            Profiles.defaultName(words),
                            Profiles.Kind.ADULT,
                            strVal(base.get("order"), ""),
                            setVal(base.get("hidden")),
                            strVal(base.get("folders"), ""),
                            strVal(base.get("home_style"), null),
                            strVal(base.get("layout_size"), null),
                            intVal(base.get("wallpaper"), Profiles.DEFAULT_WALLPAPER),
                            strVal(base.get("name"), ""));
            String encoded = Profiles.encode(words, Collections.singletonList(me));
            p.put(ProfileKeys.PROFILES, encoded);
            snap.put(ProfileKeys.PROFILES, encoded);
        }
        String meWallpaper = ProfileKeys.key(Profiles.DEFAULT_ID, "wallpaper");
        if (meWallpaper != null && !snap.containsKey(meWallpaper)) {
            p.put(meWallpaper, Profiles.DEFAULT_WALLPAPER);
            snap.put(meWallpaper, Profiles.DEFAULT_WALLPAPER);
        }
        Object active = snap.get(ProfileKeys.ACTIVE_PROFILE);
        if (!(active instanceof String) || !Profiles.validId((String) active)) {
            p.put(ProfileKeys.ACTIVE_PROFILE, Profiles.DEFAULT_ID);
            snap.put(ProfileKeys.ACTIVE_PROFILE, Profiles.DEFAULT_ID);
        }
    }

    private static boolean matches(ProfileKeys.Type type, Object value) {
        if (type == null) return false;
        switch (type) {
            case BOOLEAN:
                return value instanceof Boolean;
            case INTEGER:
                return value instanceof Integer;
            case STRING:
                return value instanceof String;
            default:
                if (!(value instanceof Set)) return false;
                for (Object item : (Set<?>) value) if (!(item instanceof String)) return false;
                return true;
        }
    }

    private static int intVal(Object value, int fallback) {
        return value instanceof Integer ? (Integer) value : fallback;
    }

    private static String strVal(Object value, String fallback) {
        return value instanceof String ? (String) value : fallback;
    }

    private static Set<String> setVal(Object value) {
        HashSet<String> out = new HashSet<>();
        if (value instanceof Set)
            for (Object item : (Set<?>) value) if (item instanceof String) out.add((String) item);
        return out;
    }
}
