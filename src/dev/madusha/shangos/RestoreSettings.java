package dev.madusha.shangos;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Pure validation and normalization of a backup settings map before Prefs writes it. Every key must
 * be whitelisted by BackupFormat and carry its exact type. A present {@code profiles} registry must
 * be canonical, {@code active_profile} must be a valid id in that registry, and dynamic {@code
 * p.<id>.<key>} owners must exist in the restored registry. Legacy schema-3 base profile keys are
 * mapped into the restored registry's active adult (or default "Me") namespace; mixing legacy and
 * namespaced profile keys is rejected. A backup written with an older schema keeps the meaning of
 * its saved wallpaper indices: schema 4 and older stored "Your photo" at index 11, which schema 5
 * moved to 15 when four calm looks were added before it. Invalid input throws
 * IllegalArgumentException before any edit is made.
 */
final class RestoreSettings {
    private RestoreSettings() {}

    static TreeMap<String, Object> normalize(Words words, Map<String, Object> values) {
        return normalize(words, values, Prefs.SCHEMA);
    }

    /**
     * {@code schema} is the manifest schema of the backup being restored (already checked against
     * {@link Prefs#SCHEMA}).
     */
    static TreeMap<String, Object> normalize(
            Words words, Map<String, Object> values, int schema) {
        if (values == null) throw new IllegalArgumentException("missing settings");
        for (Map.Entry<String, Object> e : values.entrySet()) {
            String key = e.getKey();
            if (key == null) throw new IllegalArgumentException("missing setting key");
            BackupFormat.Kind kind = BackupFormat.kindOf(key);
            if (kind == null) throw new IllegalArgumentException("not a backup setting: " + key);
            if (!matches(kind, e.getValue()))
                throw new IllegalArgumentException("wrong type for " + key);
        }
        List<Profiles.Profile> registry = null;
        if (values.containsKey(ProfileKeys.PROFILES)) {
            String encoded = (String) values.get(ProfileKeys.PROFILES);
            if (!Profiles.isCanonical(words, encoded))
                throw new IllegalArgumentException("malformed profiles registry");
            registry = Profiles.parse(words, encoded);
        }
        String active = null;
        if (values.containsKey(ProfileKeys.ACTIVE_PROFILE)) {
            active = (String) values.get(ProfileKeys.ACTIVE_PROFILE);
            if (!Profiles.validId(active))
                throw new IllegalArgumentException("malformed active profile id");
            if (registry == null || Profiles.find(registry, active) == null)
                throw new IllegalArgumentException("active profile not in registry");
        }
        boolean namespaced = false;
        boolean legacy = false;
        for (String key : values.keySet()) {
            if (key.startsWith(ProfileKeys.PREFIX)) {
                namespaced = true;
                String owner = ProfileKeys.ownerOf(key);
                if (owner == null) throw new IllegalArgumentException("malformed profile key");
                if (registry == null || Profiles.find(registry, owner) == null)
                    throw new IllegalArgumentException("undeclared profile key: " + key);
            } else if (ProfileKeys.isPersonalKey(key)) {
                legacy = true;
            }
        }
        if (namespaced && legacy)
            throw new IllegalArgumentException("mixed legacy and profile settings");
        String legacyTarget = Profiles.DEFAULT_ID;
        if (legacy && registry != null) legacyTarget = legacyTarget(registry, active);
        TreeMap<String, Object> normalized = new TreeMap<>();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String key = entry.getKey();
            if (legacy && ProfileKeys.isPersonalKey(key)) {
                String target = ProfileKeys.key(legacyTarget, key);
                if (target == null)
                    throw new IllegalArgumentException("invalid legacy profile key");
                normalized.put(target, entry.getValue());
            } else {
                normalized.put(key, entry.getValue());
            }
        }
        if (schema < 5) migrateWallpaperIndex(normalized);
        return normalized;
    }

    /** The schema-4 photo index 11 now means the first calm look: restore it as the photo. */
    private static void migrateWallpaperIndex(TreeMap<String, Object> normalized) {
        for (String key : new java.util.ArrayList<>(normalized.keySet())) {
            if (!"wallpaper".equals(key) && !"wallpaper".equals(ProfileKeys.baseOf(key))) continue;
            Object value = normalized.get(key);
            if (value instanceof Integer && (Integer) value == PrefsMigration.OLD_PHOTO_INDEX)
                normalized.put(key, PrefsMigration.PHOTO_INDEX);
        }
    }

    private static String legacyTarget(List<Profiles.Profile> registry, String active) {
        if (active != null) {
            Profiles.Profile p = Profiles.find(registry, active);
            if (p != null && p.kind == Profiles.Kind.ADULT) return active;
        }
        Profiles.Profile me = Profiles.find(registry, Profiles.DEFAULT_ID);
        if (me != null && me.kind == Profiles.Kind.ADULT) return me.id;
        for (Profiles.Profile p : registry)
            if (p != null && p.kind == Profiles.Kind.ADULT) return p.id;
        return Profiles.DEFAULT_ID;
    }

    private static boolean matches(BackupFormat.Kind kind, Object value) {
        switch (kind) {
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
}
