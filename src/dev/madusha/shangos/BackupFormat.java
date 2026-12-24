package dev.madusha.shangos;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Pure backup format v1: manifest, settings text and optional assets in one standard ZIP. No
 * Android classes or third-party libraries.
 *
 * <p><b>Frozen compatibility surface for 1.0</b> (backup format v1; backups written by 0.9.1 must
 * keep restoring in 1.0.0): ZIP entry names are exactly {@code manifest}, {@code settings}, {@code
 * photo.jpg} and {@code tile_art/<64 lowercase hex>.img} (plus no directories, symlinks or other
 * file types); the manifest is canonical {@code format=1}, {@code app=...}, {@code schema=N}, then
 * sorted {@code asset=...} lines; settings are canonical sorted {@code key=type:value} lines with
 * types {@code b/i/s/S}, UTF-8 percent-encoding and one trailing newline; schema up to {@link
 * Prefs#SCHEMA} is accepted and a newer schema/format is rejected as a newer version; legacy
 * schema-3 base keys map into the profile namespace via {@link RestoreSettings}; PIN/restore_txn/
 * caches/unknown keys are excluded; caps are 10 MB archive, 50 entries, 64 KB settings, 16 KB
 * manifest, 24 MB photo and 4 MB tile art; archive parsing rejects traversal, duplicates, symlinks,
 * non-regular entries and streamed size overruns, and restore is atomic. Fixture compatibility is
 * pinned by {@code test/BackupFixtureTest.java}.
 *
 * <p><b>Included settings</b> (an explicit whitelist; keys not in the list are never written or
 * read): appearance (wallpaper, look, photo marker, glass strength, name, layout size, tile shape,
 * high contrast, text size, status icons, names on tiles, home style, All apps place, Home layout
 * rows, Home layout, folders,
 * app names, Home rows, widgets order/off), all-apps order/hidden, motion/sound/performance (flags,
 * performance, clock, Now Playing chip, calm), weather/city/temperature preferences and network
 * preferences (weather, posters, offline, update check, temperature unit), setup progress
 * (setup_done, setup_step), the debug preview width, and schema 4 profiles: the {@code profiles}
 * registry, {@code active_profile}, and dynamic
 * namespaced personalisation keys {@code p.<validId>.<profileKey>} (see {@link ProfileKeys},
 * including kid_allowed, locked and the 1.0 kid time-limit string). Older v1 backups with the
 * pre-schema-4 base keys are still
 * accepted and restored into the active/default profile namespace.
 *
 * <p><b>Downgrades are not supported.</b> A backup made by a later build that adds a personalisation
 * key (for example {@code p.<id>.icon_pack}) is rejected by an older build as an invalid backup
 * (unknown key), not reported as a newer version: the schema marker is not bumped for a new
 * personal key and the format stays frozen. Restore on the same or a newer version.
 *
 * <p><b>Excluded</b>: all PIN hashes ({@code pin_hash} and any {@code p.*.pin*}), signing keys
 * (never in prefs), recent apps ({@code recent}), weather/city caches ({@code weather_json}, {@code
 * weather_key}, {@code weather_at}, {@code place_pinned}), crash guard times ({@code crashes}), raw
 * permission grants and the permission-prompt flag ({@code asked_listings}), the schema marker and
 * legacy keys ({@code v}, {@code silver_default}, {@code scene_app_packages}), the What's new
 * bookkeeping ({@code last_seen_version}), profile-prefix malformed/unknown keys and any
 * unknown/future key. A crafted backup containing one is rejected before anything is applied.
 *
 * <p><b>Canonical settings text</b>: one {@code key=type:value} line per setting, sorted by key,
 * newline separated. Values are UTF-8 percent-encoded (uppercase hex; unreserved characters {@code
 * A-Za-z0-9._-~} literal), so newlines, {@code =}, {@code %} and Unicode are safe. A string set is
 * {@code S:<count>:<element>,...} with elements sorted and each element percent-encoded (commas
 * therefore cannot occur inside an element). The text is capped at 64 KB; non-empty text must end
 * with one newline and keys must be in ascending order. Duplicate keys, unknown keys, the wrong
 * type, malformed escapes and non-canonical encodings are rejected.
 */
final class BackupFormat {
    private BackupFormat() {}

    /** Format written by this class. */
    static final int FORMAT = 1;

    /** Largest archive file accepted or produced. */
    static final long MAX_ARCHIVE_BYTES = 10L << 20;

    /** Largest number of ZIP entries (manifest, settings and all assets). */
    static final int MAX_ENTRIES = 50;

    /** Largest settings text. */
    static final int MAX_PREFS_BYTES = 64 * 1024;

    /** Largest manifest text. */
    static final int MAX_MANIFEST_BYTES = 16 * 1024;

    /** Per-entry caps; the archive cap above still applies to the total. */
    static final long MAX_PHOTO_BYTES = 24L << 20;

    static final long MAX_TILE_ART_BYTES = TileArtFiles.MAX_IMPORT_BYTES;

    static final String MANIFEST = "manifest", SETTINGS = "settings";
    static final String PHOTO = "photo.jpg";
    static final String TILE_ENTRY_PREFIX = TileArtFiles.DIR + "/";

    static final String ERROR_NEWER = "This backup was made by a newer version of shangOS.";
    static final String ERROR_INVALID = "This file is not a valid shangOS backup.";
    static final String ERROR_TOO_LARGE = "This backup is too large.";
    static final String ERROR_UNSAFE = "This backup contains an unsafe file name.";

    /** Invalid backup text or archive; {@code newer} marks a format from a later version. */
    static final class Invalid extends Exception {
        final boolean newer;

        Invalid(String message) {
            this(message, false);
        }

        Invalid(String message, boolean newer) {
            super(message);
            this.newer = newer;
        }
    }

    enum Kind {
        BOOLEAN,
        INTEGER,
        STRING,
        STRING_SET
    }

    /** Every key a v1 backup may contain, and its required preference value type. */
    private static final TreeMap<String, Kind> ALLOWED = new TreeMap<>();

    static {
        ALLOWED.put("active_profile", Kind.STRING);
        ALLOWED.put("ambient", Kind.BOOLEAN);
        ALLOWED.put("app_names", Kind.STRING);
        ALLOWED.put("apps_below", Kind.BOOLEAN);
        ALLOWED.put("apps_sort", Kind.STRING);
        ALLOWED.put("calm", Kind.BOOLEAN);
        ALLOWED.put("clock", Kind.BOOLEAN);
        ALLOWED.put("folders", Kind.STRING);
        ALLOWED.put("glass", Kind.BOOLEAN);
        ALLOWED.put("glass_strength", Kind.INTEGER);
        ALLOWED.put("hidden", Kind.STRING_SET);
        // 1.0 display comfort: global (not per profile), additive keys with their defaults.
        ALLOWED.put("high_contrast", Kind.BOOLEAN);
        ALLOWED.put("home_layout", Kind.STRING);
        ALLOWED.put("home_layout_rows", Kind.INTEGER);
        ALLOWED.put("home_rows", Kind.STRING);
        ALLOWED.put("home_style", Kind.STRING);
        // 1.0: a per-profile key; older builds reject it as invalid rather than "newer" (see above).
        ALLOWED.put("icon_pack", Kind.STRING);
        ALLOWED.put("language", Kind.STRING);
        ALLOWED.put("layout_size", Kind.STRING);
        ALLOWED.put("look", Kind.STRING);
        ALLOWED.put("motion", Kind.BOOLEAN);
        ALLOWED.put("name", Kind.STRING);
        ALLOWED.put("names_mode", Kind.STRING);
        ALLOWED.put("now_playing_chip", Kind.BOOLEAN);
        ALLOWED.put("offline", Kind.BOOLEAN);
        ALLOWED.put("order", Kind.STRING);
        ALLOWED.put("perf", Kind.INTEGER);
        ALLOWED.put("photo", Kind.BOOLEAN);
        ALLOWED.put("posters", Kind.INTEGER);
        ALLOWED.put("preview_width", Kind.INTEGER);
        ALLOWED.put("profiles", Kind.STRING);
        ALLOWED.put("setup_done", Kind.BOOLEAN);
        ALLOWED.put("setup_step", Kind.INTEGER);
        ALLOWED.put("screensaver_details", Kind.BOOLEAN);
        ALLOWED.put("sound", Kind.BOOLEAN);
        ALLOWED.put("stage", Kind.BOOLEAN);
        ALLOWED.put("status_mode", Kind.STRING);
        ALLOWED.put("temp_unit", Kind.STRING);
        ALLOWED.put("text_size", Kind.STRING);
        ALLOWED.put("tile_shape", Kind.STRING);
        ALLOWED.put("update_check", Kind.BOOLEAN);
        ALLOWED.put("wallpaper", Kind.INTEGER);
        ALLOWED.put("weather", Kind.BOOLEAN);
        ALLOWED.put("widget_off", Kind.STRING);
        ALLOWED.put("widget_sizes", Kind.STRING);
        ALLOWED.put("widget_order", Kind.STRING);
    }

    static Set<String> allowedKeys() {
        return Collections.unmodifiableSet(ALLOWED.keySet());
    }

    static boolean allowedKey(String key) {
        return key != null && kindOf(key) != null;
    }

    static Kind kindOf(String key) {
        if (key == null) return null;
        Kind fixed = ALLOWED.get(key);
        if (fixed != null) return fixed;
        String base = ProfileKeys.baseOf(key);
        if (base == null || !ProfileKeys.isBackupBase(base)) return null;
        ProfileKeys.Type type = ProfileKeys.typeOf(base);
        if (type == null) return null;
        switch (type) {
            case BOOLEAN:
                return Kind.BOOLEAN;
            case INTEGER:
                return Kind.INTEGER;
            case STRING:
                return Kind.STRING;
            case STRING_SET:
                return Kind.STRING_SET;
            default:
                return null;
        }
    }

    private static boolean matches(Kind kind, Object value) {
        switch (kind) {
            case BOOLEAN:
                return value instanceof Boolean;
            case INTEGER:
                return value instanceof Integer;
            case STRING:
                return value instanceof String;
            case STRING_SET:
                if (!(value instanceof Set)) return false;
                for (Object o : (Set<?>) value) if (!(o instanceof String)) return false;
                return true;
            default:
                return false;
        }
    }

    /** Keeps only whitelisted, correctly typed values from a shared-preferences map. */
    static Map<String, Object> collect(Map<String, ?> all) {
        TreeMap<String, Object> out = new TreeMap<>();
        if (all == null) return out;
        for (Map.Entry<String, ?> e : all.entrySet()) {
            String key = e.getKey();
            Kind kind = kindOf(key);
            if (kind == null) continue;
            Object value = e.getValue();
            if (!matches(kind, value)) continue;
            if (kind == Kind.STRING_SET) {
                HashSet<String> copy = new HashSet<>();
                for (Object item : (Set<?>) value) copy.add((String) item);
                value = copy;
            }
            out.put(key, value);
        }
        return out;
    }

    // ---- canonical text codec ----

    private static boolean unreserved(int c) {
        return (c >= 'A' && c <= 'Z')
                || (c >= 'a' && c <= 'z')
                || (c >= '0' && c <= '9')
                || c == '.'
                || c == '_'
                || c == '-'
                || c == '~';
    }

    private static String utf8(String value) throws Invalid {
        if (value == null) throw new Invalid(ERROR_INVALID);
        try {
            ByteBuffer buffer =
                    StandardCharsets.UTF_8
                            .newEncoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT)
                            .encode(java.nio.CharBuffer.wrap(value));
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            return encodeBytes(bytes);
        } catch (CharacterCodingException e) {
            throw new Invalid(ERROR_INVALID);
        }
    }

    private static String encodeBytes(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length);
        for (byte b : bytes) {
            int c = b & 0xFF;
            if (unreserved(c)) out.append((char) c);
            else {
                out.append('%');
                out.append(Character.toUpperCase(Character.forDigit((c >> 4) & 0xF, 16)));
                out.append(Character.toUpperCase(Character.forDigit(c & 0xF, 16)));
            }
        }
        return out.toString();
    }

    private static int hexDigit(char c) throws Invalid {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        throw new Invalid(ERROR_INVALID);
    }

    private static String decode(String encoded) throws Invalid {
        if (encoded == null) throw new Invalid(ERROR_INVALID);
        ByteArrayOutputStream out = new ByteArrayOutputStream(encoded.length());
        for (int i = 0; i < encoded.length(); ) {
            char c = encoded.charAt(i);
            if (c == '%') {
                if (i + 2 >= encoded.length()) throw new Invalid(ERROR_INVALID);
                int hi = hexDigit(encoded.charAt(i + 1));
                int lo = hexDigit(encoded.charAt(i + 2));
                out.write((hi << 4) | lo);
                i += 3;
            } else if (c < 128 && unreserved(c)) {
                out.write(c);
                i++;
            } else {
                throw new Invalid(ERROR_INVALID);
            }
        }
        String value;
        try {
            CharsetDecoder decoder =
                    StandardCharsets.UTF_8
                            .newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT);
            value = decoder.decode(ByteBuffer.wrap(out.toByteArray())).toString();
        } catch (CharacterCodingException e) {
            throw new Invalid(ERROR_INVALID);
        }
        if (!utf8(value).equals(encoded)) throw new Invalid(ERROR_INVALID);
        return value;
    }

    private static String typeTag(Kind kind) {
        switch (kind) {
            case BOOLEAN:
                return "b";
            case INTEGER:
                return "i";
            case STRING:
                return "s";
            default:
                return "S";
        }
    }

    private static String encodeValue(Kind kind, Object value) throws Invalid {
        switch (kind) {
            case BOOLEAN:
                return "b:" + ((Boolean) value ? "true" : "false");
            case INTEGER:
                return "i:" + value;
            case STRING:
                return "s:" + utf8((String) value);
            case STRING_SET:
                {
                    TreeSet<String> sorted = new TreeSet<>();
                    for (Object o : (Set<?>) value) {
                        if (!(o instanceof String)) throw new Invalid(ERROR_INVALID);
                        sorted.add((String) o);
                    }
                    StringBuilder out = new StringBuilder();
                    out.append("S:").append(sorted.size()).append(':');
                    boolean first = true;
                    for (String item : sorted) {
                        if (!first) out.append(',');
                        out.append(utf8(item));
                        first = false;
                    }
                    return out.toString();
                }
            default:
                throw new Invalid(ERROR_INVALID);
        }
    }

    private static int parseNonNegative(String text) throws Invalid {
        if (text == null || text.isEmpty()) throw new Invalid(ERROR_INVALID);
        int value = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') throw new Invalid(ERROR_INVALID);
            int digit = c - '0';
            if (value > (Integer.MAX_VALUE - digit) / 10) throw new Invalid(ERROR_INVALID);
            value = value * 10 + digit;
        }
        return value;
    }

    /** Encodes a valid whitelisted settings map as canonical text (<= 64 KB). */
    static String encodeSettings(Map<String, ?> settings) throws Invalid {
        if (settings == null) throw new Invalid(ERROR_INVALID);
        for (Map.Entry<String, ?> e : settings.entrySet()) {
            String key = e.getKey();
            Kind kind = kindOf(key);
            if (kind == null || !matches(kind, e.getValue())) throw new Invalid(ERROR_INVALID);
        }
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Object> e : new TreeMap<String, Object>(settings).entrySet()) {
            String key = e.getKey();
            Kind kind = kindOf(key);
            out.append(key).append('=').append(encodeValue(kind, e.getValue())).append('\n');
            if (out.length() > MAX_PREFS_BYTES) throw new Invalid(ERROR_TOO_LARGE);
        }
        return out.toString();
    }

    /** Parses canonical settings text; rejects malformed, duplicate, unknown or over-cap data. */
    static Map<String, Object> decodeSettings(String text) throws Invalid {
        if (text == null || text.length() > MAX_PREFS_BYTES) throw new Invalid(ERROR_INVALID);
        for (int i = 0; i < text.length(); i++)
            if (text.charAt(i) >= 128) throw new Invalid(ERROR_INVALID);
        TreeMap<String, Object> out = new TreeMap<>();
        if (text.isEmpty()) return out;
        if (!text.endsWith("\n")) throw new Invalid(ERROR_INVALID);
        String previousKey = null;
        int start = 0;
        while (start < text.length()) {
            int end = text.indexOf('\n', start);
            if (end < 0) throw new Invalid(ERROR_INVALID);
            String line = text.substring(start, end);
            if (line.isEmpty()) throw new Invalid(ERROR_INVALID);
            int eq = line.indexOf('=');
            if (eq <= 0) throw new Invalid(ERROR_INVALID);
            String key = line.substring(0, eq);
            Kind kind = kindOf(key);
            if (kind == null) throw new Invalid(ERROR_INVALID);
            if (previousKey != null && key.compareTo(previousKey) <= 0)
                throw new Invalid(ERROR_INVALID);
            previousKey = key;
            String value = line.substring(eq + 1);
            if (value.length() < 2
                    || value.charAt(1) != ':'
                    || value.charAt(0) != typeTag(kind).charAt(0)) throw new Invalid(ERROR_INVALID);
            String rest = value.substring(2);
            Object parsed;
            switch (kind) {
                case BOOLEAN:
                    if ("true".equals(rest)) parsed = Boolean.TRUE;
                    else if ("false".equals(rest)) parsed = Boolean.FALSE;
                    else throw new Invalid(ERROR_INVALID);
                    break;
                case INTEGER:
                    try {
                        parsed = Integer.parseInt(rest);
                    } catch (NumberFormatException e) {
                        throw new Invalid(ERROR_INVALID);
                    }
                    // Re-encoding rejects "+1", "-0" or leading zeros.
                    if (!("i:" + parsed).equals(value)) throw new Invalid(ERROR_INVALID);
                    break;
                case STRING:
                    parsed = decode(rest);
                    break;
                case STRING_SET:
                    {
                        int colon = rest.indexOf(':');
                        if (colon < 0) throw new Invalid(ERROR_INVALID);
                        int count = parseNonNegative(rest.substring(0, colon));
                        if (!Integer.toString(count).equals(rest.substring(0, colon)))
                            throw new Invalid(ERROR_INVALID);
                        String body = rest.substring(colon + 1);
                        LinkedHashMap<String, Boolean> items = new LinkedHashMap<>();
                        String previous = null;
                        if (count == 0) {
                            if (!body.isEmpty()) throw new Invalid(ERROR_INVALID);
                        } else {
                            String[] parts = body.split(",", -1);
                            if (parts.length != count) throw new Invalid(ERROR_INVALID);
                            for (String part : parts) {
                                String item = decode(part);
                                if (items.put(item, Boolean.TRUE) != null)
                                    throw new Invalid(ERROR_INVALID);
                                if (previous != null && item.compareTo(previous) <= 0)
                                    throw new Invalid(ERROR_INVALID);
                                previous = item;
                            }
                        }
                        parsed = new HashSet<>(items.keySet());
                        break;
                    }
                default:
                    throw new Invalid(ERROR_INVALID);
            }
            out.put(key, parsed);
            start = end + 1;
        }
        return out;
    }

    /** Encodes manifest lines (format, app, schema and sorted asset entries). */
    static String manifestText(Manifest manifest) throws Invalid {
        validateManifest(manifest);
        StringBuilder out = new StringBuilder();
        out.append("format=").append(FORMAT).append('\n');
        out.append("app=").append(utf8(manifest.app)).append('\n');
        out.append("schema=").append(manifest.schema).append('\n');
        for (String asset : manifest.assets) out.append("asset=").append(asset).append('\n');
        if (out.length() > MAX_MANIFEST_BYTES) throw new Invalid(ERROR_TOO_LARGE);
        return out.toString();
    }

    static void validateManifest(Manifest manifest) throws Invalid {
        if (manifest == null
                || manifest.format != FORMAT
                || manifest.schema <= 0
                || manifest.app == null) throw new Invalid(ERROR_INVALID);
        if (manifest.app.length() > 256) throw new Invalid(ERROR_INVALID);
        if (manifest.assets.size() > MAX_ENTRIES - 2) throw new Invalid(ERROR_INVALID);
        HashSet<String> seen = new HashSet<>();
        for (String asset : manifest.assets) {
            if (!validAssetName(asset) || !seen.add(asset)) throw new Invalid(ERROR_UNSAFE);
        }
    }

    /**
     * Parses and strictly validates a canonical manifest: one trailing newline, lines in the order
     * format, app, schema, then sorted asset entries. A newer format is rejected with {@link
     * #ERROR_NEWER}.
     */
    static Manifest parseManifest(String text) throws Invalid {
        if (text == null || text.isEmpty() || text.length() > MAX_MANIFEST_BYTES)
            throw new Invalid(ERROR_INVALID);
        for (int i = 0; i < text.length(); i++)
            if (text.charAt(i) >= 128) throw new Invalid(ERROR_INVALID);
        if (!text.endsWith("\n")) throw new Invalid(ERROR_INVALID);
        int format = -1, schema = -1, expected = 0; // 0 format, 1 app, 2 schema, 3 asset
        String app = null, previousAsset = null;
        TreeSet<String> assets = new TreeSet<>();
        int start = 0;
        while (start < text.length()) {
            int end = text.indexOf('\n', start);
            if (end < 0) throw new Invalid(ERROR_INVALID);
            String line = text.substring(start, end);
            if (line.isEmpty()) throw new Invalid(ERROR_INVALID);
            int eq = line.indexOf('=');
            if (eq <= 0) throw new Invalid(ERROR_INVALID);
            String key = line.substring(0, eq), value = line.substring(eq + 1);
            switch (key) {
                case "format":
                    if (expected != 0) throw new Invalid(ERROR_INVALID);
                    format = parseNonNegative(value);
                    if (!Integer.toString(format).equals(value)) throw new Invalid(ERROR_INVALID);
                    if (format > FORMAT) throw new Invalid(ERROR_NEWER, true);
                    if (format != FORMAT) throw new Invalid(ERROR_INVALID);
                    expected = 1;
                    break;
                case "app":
                    if (expected != 1) throw new Invalid(ERROR_INVALID);
                    app = decode(value);
                    expected = 2;
                    break;
                case "schema":
                    if (expected != 2) throw new Invalid(ERROR_INVALID);
                    schema = parseNonNegative(value);
                    if (schema <= 0 || !Integer.toString(schema).equals(value))
                        throw new Invalid(ERROR_INVALID);
                    expected = 3;
                    break;
                case "asset":
                    if (expected < 3) throw new Invalid(ERROR_INVALID);
                    if (!validAssetName(value)) throw new Invalid(ERROR_UNSAFE);
                    if (previousAsset != null && value.compareTo(previousAsset) <= 0)
                        throw new Invalid(ERROR_INVALID);
                    if (!assets.add(value)) throw new Invalid(ERROR_INVALID);
                    expected = 4;
                    previousAsset = value;
                    break;
                default:
                    throw new Invalid(ERROR_INVALID);
            }
            start = end + 1;
        }
        if (format != FORMAT || app == null || schema <= 0) throw new Invalid(ERROR_INVALID);
        if (assets.size() > MAX_ENTRIES - 2) throw new Invalid(ERROR_INVALID);
        ArrayList<String> list = new ArrayList<>(assets);
        return new Manifest(FORMAT, app, schema, list);
    }

    /** Rejects a backup written with a newer settings schema than this build understands. */
    static void checkSchema(Manifest manifest, int currentSchema) throws Invalid {
        if (manifest == null) throw new Invalid(ERROR_INVALID);
        if (manifest.schema > currentSchema) throw new Invalid(ERROR_NEWER, true);
    }

    static final class Manifest {
        final int format, schema;
        final String app;
        final List<String> assets;

        private Manifest(int format, String app, int schema, List<String> assets) {
            this.format = format;
            this.app = app;
            this.schema = schema;
            this.assets = Collections.unmodifiableList(new ArrayList<>(assets));
        }
    }

    static Manifest manifest(String appVersion, int schema, List<String> assets) throws Invalid {
        if (appVersion == null || schema <= 0 || assets == null) throw new Invalid(ERROR_INVALID);
        TreeSet<String> sorted = new TreeSet<>();
        for (String asset : assets) {
            if (!validAssetName(asset) || !sorted.add(asset)) throw new Invalid(ERROR_UNSAFE);
        }
        if (sorted.size() > MAX_ENTRIES - 2) throw new Invalid(ERROR_INVALID);
        Manifest manifest = new Manifest(FORMAT, appVersion, schema, new ArrayList<>(sorted));
        validateManifest(manifest);
        return manifest;
    }

    static boolean validTileArtFileName(String fileName) {
        return TileArtFiles.validFileName(fileName);
    }

    static boolean validTileArtEntry(String name) {
        return name != null
                && name.startsWith(TILE_ENTRY_PREFIX)
                && validTileArtFileName(name.substring(TILE_ENTRY_PREFIX.length()));
    }

    static boolean validAssetName(String name) {
        return PHOTO.equals(name) || validTileArtEntry(name);
    }

    /**
     * The profile that owns tile art restored from a v1 archive: the backup's active profile when
     * it is valid, else {@code fallback} (the legacy-art owner, usually an adult). A backup's flat
     * {@code tile_art/<hash>.img} entries are applied to this one profile only.
     */
    static String tileOwner(Map<String, Object> settings, String fallback) {
        if (settings != null) {
            Object active = settings.get(ProfileKeys.ACTIVE_PROFILE);
            if (active instanceof String && Profiles.validId((String) active))
                return (String) active;
        }
        return Profiles.validId(fallback) ? fallback : Profiles.DEFAULT_ID;
    }

    // ---- archive IO lives in BackupArchive; these keep the format's package API ----

    /** Reads a whole stream up to {@code maxBytes}, or throws {@link #ERROR_TOO_LARGE}. */
    static long copyCapped(InputStream in, OutputStream out, long maxBytes)
            throws IOException, Invalid {
        return BackupArchive.copyCapped(in, out, maxBytes);
    }

    /** Reads and fully validates a backup archive; see {@link BackupArchive#readArchive}. */
    static Archive readArchive(InputStream in) throws IOException, Invalid {
        return BackupArchive.readArchive(in);
    }

    /** Writes a validated archive; see {@link BackupArchive#writeArchive}. */
    static void writeArchive(
            OutputStream out,
            Manifest manifest,
            String settingsText,
            byte[] photo,
            Map<String, byte[]> tileArt)
            throws IOException, Invalid {
        BackupArchive.writeArchive(out, manifest, settingsText, photo, tileArt);
    }

    static final class Archive {
        final Manifest manifest;
        final Map<String, Object> settings;
        final byte[] photo;
        final Map<String, byte[]> tileArt;

        Archive(
                Manifest manifest,
                Map<String, Object> settings,
                byte[] photo,
                Map<String, byte[]> tileArt) {
            this.manifest = manifest;
            this.settings = Collections.unmodifiableMap(new TreeMap<>(settings));
            this.photo = photo;
            this.tileArt = Collections.unmodifiableMap(new TreeMap<>(tileArt));
        }
    }
}
