package dev.madusha.shangos;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Pure validation and normalization of a backup settings map before Prefs writes it. Every key must
 * be whitelisted by BackupFormat and carry its exact type; legacy schema 3 base profile keys are
 * mapped into the restored/default active profile namespace. Invalid input throws
 * IllegalArgumentException before any edit is made.
 */
final class RestoreSettings {
    private RestoreSettings() {}

    static TreeMap<String, Object> normalize(Map<String, Object> values) {
        if (values == null) throw new IllegalArgumentException("missing settings");
        for (Map.Entry<String, Object> e : values.entrySet()) {
            String key = e.getKey();
            if (key == null) throw new IllegalArgumentException("missing setting key");
            BackupFormat.Kind kind = BackupFormat.kindOf(key);
            if (kind == null) throw new IllegalArgumentException("not a backup setting: " + key);
            if (!matches(kind, e.getValue()))
                throw new IllegalArgumentException("wrong type for " + key);
        }
        String legacyTarget = Profiles.DEFAULT_ID;
        Object active = values.get(ProfileKeys.ACTIVE_PROFILE);
        if (active instanceof String && Profiles.validId((String) active))
            legacyTarget = (String) active;
        TreeMap<String, Object> normalized = new TreeMap<>();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String key = entry.getKey();
            boolean legacy = !key.startsWith(ProfileKeys.PREFIX) && ProfileKeys.isPersonalKey(key);
            if (legacy) {
                String target = ProfileKeys.key(legacyTarget, key);
                if (!normalized.containsKey(target)) normalized.put(target, entry.getValue());
            } else {
                normalized.put(key, entry.getValue());
            }
        }
        return normalized;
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
