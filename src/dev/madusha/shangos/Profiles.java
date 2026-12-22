package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Pure profile model, safe codec and registry operations. A profile has a stable id ({@code
 * [a-z0-9_-]{1,24}}), a display name (1..40 code points), a {@link Kind} (adult or kid) and
 * isolated personalisation values; the registry always contains at least one adult and at most
 * {@link #MAX_PROFILES}. Saved as one record per line, fields percent-escaped for {@code % | , CR
 * LF}: {@code id|name|kind|order|hidden|folders|homeStyle|layoutSize|wallpaper|greeting}.
 * Malformed, duplicate, unknown-kind or extra records are dropped safely; a registry with no valid
 * adult falls back to the default profile (resource {@code profiles_default_name}, "Me" in English)
 * without touching any stored per-profile keys. User-chosen names, including older stored "Me"
 * defaults, are persisted user data and are not renamed. Fallback names are always passed in
 * through {@link Words} so pure code has no localized literals.
 */
final class Profiles {
    private Profiles() {}

    static final int MAX_PROFILES = 8;
    static final int MAX_NAME = 40;
    static final int MAX_ID = 24;
    static final int MAX_FIELD = 16384;
    static final String DEFAULT_ID = "me";

    /**
     * The wallpaper a profile starts on: the first calm look (see Wallpaper.LOOKS). Kept here
     * because the profile model owns the wallpaper field; {@code Prefs.DEFAULT_WALLPAPER} is the
     * same value and a unit test keeps it in step with the look table.
     */
    static final int DEFAULT_WALLPAPER = 11;

    /** The localized default name seeded for a fresh default profile ("Me" in English). */
    static String defaultName(Words words) {
        return words.stringName("profiles_default_name");
    }

    /** The localized fallback when a non-default profile's stored name is missing or invalid. */
    static String fallbackName(Words words) {
        return words.stringName("profiles_fallback_name");
    }

    private static String fallbackName(Words words, String id) {
        return id != null && DEFAULT_ID.equals(id) ? defaultName(words) : fallbackName(words);
    }

    /**
     * The name to display for a profile: its cleaned stored name, or the localized fallback when
     * the stored value is blank/control-only. Stored user names are never overwritten here.
     */
    static String displayName(Profile profile, Words words) {
        if (profile == null) return fallbackName(words);
        return cleanName(profile.name, fallbackName(words, profile.id));
    }

    enum Kind {
        ADULT("adult"),
        KID("kid");

        final String wire;

        Kind(String wire) {
            this.wire = wire;
        }

        static Kind parse(String text) {
            if (text == null) return null;
            for (Kind kind : values()) if (kind.wire.equals(text)) return kind;
            return null;
        }
    }

    /** One immutable profile; personalisation values are normalized to safe defaults. */
    static final class Profile {
        final String id;
        final String name;
        final Kind kind;
        final String order;
        final Set<String> hidden;
        final String folders;
        final String homeStyle;
        final String layoutSize;
        final int wallpaper;
        final String greeting;

        Profile(Words words, String id, String name, Kind kind) {
            this(
                    words,
                    id,
                    name,
                    kind,
                    "",
                    Collections.emptySet(),
                    "",
                    null,
                    null,
                    DEFAULT_WALLPAPER,
                    "");
        }

        Profile(
                Words words,
                String id,
                String name,
                Kind kind,
                String order,
                Set<String> hidden,
                String folders,
                String homeStyle,
                String layoutSize,
                int wallpaper,
                String greeting) {
            this(
                    id,
                    name,
                    kind,
                    order,
                    hidden,
                    folders,
                    homeStyle,
                    layoutSize,
                    wallpaper,
                    greeting,
                    fallbackName(words, id));
        }

        private Profile(
                String id,
                String name,
                Kind kind,
                String order,
                Set<String> hidden,
                String folders,
                String homeStyle,
                String layoutSize,
                int wallpaper,
                String greeting,
                String fallbackName) {
            this.id = id;
            this.name = cleanName(name, fallbackName);
            // Unknown/missing kind fails closed to the most restrictive profile kind.
            this.kind = kind == null ? Kind.KID : kind;
            this.order = safeText(order, 4096);
            this.hidden = cleanHidden(hidden);
            this.folders = safeText(folders, MAX_FIELD);
            this.homeStyle = HomeStyle.normalize(homeStyle);
            this.layoutSize = normalizeLayout(layoutSize);
            this.wallpaper = wallpaper < 0 ? 0 : Math.min(wallpaper, 999);
            this.greeting = safeGreeting(greeting);
        }

        Profile withName(String next) {
            return new Profile(
                    id,
                    next,
                    kind,
                    order,
                    hidden,
                    folders,
                    homeStyle,
                    layoutSize,
                    wallpaper,
                    greeting,
                    name);
        }

        Profile withKind(Kind next) {
            if (next == null) return this;
            return new Profile(
                    id,
                    name,
                    next,
                    order,
                    hidden,
                    folders,
                    homeStyle,
                    layoutSize,
                    wallpaper,
                    greeting,
                    name);
        }

        Profile withWallpaper(int next) {
            return new Profile(
                    id,
                    name,
                    kind,
                    order,
                    hidden,
                    folders,
                    homeStyle,
                    layoutSize,
                    next,
                    greeting,
                    name);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Profile)) return false;
            Profile p = (Profile) other;
            return wallpaper == p.wallpaper
                    && eq(id, p.id)
                    && eq(name, p.name)
                    && kind == p.kind
                    && eq(order, p.order)
                    && hidden.equals(p.hidden)
                    && eq(folders, p.folders)
                    && eq(homeStyle, p.homeStyle)
                    && eq(layoutSize, p.layoutSize)
                    && eq(greeting, p.greeting);
        }

        @Override
        public int hashCode() {
            int h = id == null ? 0 : id.hashCode();
            h = 31 * h + (name == null ? 0 : name.hashCode());
            h = 31 * h + kind.hashCode();
            h = 31 * h + (order == null ? 0 : order.hashCode());
            h = 31 * h + hidden.hashCode();
            h = 31 * h + (folders == null ? 0 : folders.hashCode());
            h = 31 * h + (homeStyle == null ? 0 : homeStyle.hashCode());
            h = 31 * h + (layoutSize == null ? 0 : layoutSize.hashCode());
            h = 31 * h + wallpaper;
            h = 31 * h + (greeting == null ? 0 : greeting.hashCode());
            return h;
        }
    }

    /** The safe active-profile fallback after a removal: "me" or another adult, else "me". */
    static String activeFallback(List<Profile> next) {
        Profile me = find(next, DEFAULT_ID);
        if (me != null && me.kind == Kind.ADULT) return me.id;
        if (next != null)
            for (Profile p : next) if (p != null && p.kind == Kind.ADULT) return p.id;
        return DEFAULT_ID;
    }

    /**
     * The profile that inherits 0.9.x shared tile art on upgrade: the active profile when it is an
     * adult, else the default "me" adult, else the first adult, else the active/default id. Shared
     * art was made by whoever set it, so a Kid who happens to be active must not receive it.
     */
    static String legacyArtOwner(List<Profile> profiles, String active) {
        Profile current = find(profiles, active);
        if (current != null && current.kind == Kind.ADULT) return current.id;
        Profile me = find(profiles, DEFAULT_ID);
        if (me != null && me.kind == Kind.ADULT) return me.id;
        if (profiles != null)
            for (Profile p : profiles) if (p != null && p.kind == Kind.ADULT) return p.id;
        return validId(active) ? active : DEFAULT_ID;
    }

    /** The active profile id when valid and present, else {@link #activeFallback}. */
    static String activeId(List<Profile> list, String saved) {
        if (validId(saved) && find(list, saved) != null) return saved;
        return activeFallback(list);
    }

    private static boolean eq(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    /** {@code [a-z0-9_-]{1,24}}; no dots, slashes, whitespace, control or uppercase. */
    static boolean validId(String id) {
        if (id == null || id.isEmpty() || id.length() > MAX_ID) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-'))
                return false;
        }
        return true;
    }

    /**
     * Strict Android package name: 2..255 characters as dot-separated non-empty segments, each
     * starting with an ASCII letter followed by ASCII letters, digits or underscores. No
     * whitespace, slashes, queries, punctuation or trailing/empty segments.
     */
    static boolean validPkg(String pkg) {
        if (pkg == null || pkg.length() < 3 || pkg.length() > 255) return false;
        int segments = 0;
        int start = 0;
        for (int i = 0; i <= pkg.length(); i++) {
            if (i < pkg.length() && pkg.charAt(i) != '.') continue;
            if (i == start) return false;
            char first = pkg.charAt(start);
            if (!isAsciiLetter(first)) return false;
            for (int j = start + 1; j < i; j++) if (!isPkgPart(pkg.charAt(j))) return false;
            segments++;
            start = i + 1;
        }
        return segments >= 2;
    }

    private static boolean isAsciiLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static boolean isPkgPart(char c) {
        return isAsciiLetter(c) || (c >= '0' && c <= '9') || c == '_';
    }

    /** Trims and bounds a name to 1..40 code points without control characters. */
    static String cleanName(String name, String fallback) {
        if (name == null) return fallback;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return fallback;
        int count = 0;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < trimmed.length(); ) {
            int cp = trimmed.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isISOControl(cp)) return fallback;
            if (count < MAX_NAME) out.appendCodePoint(cp);
            count++;
        }
        return out.length() == 0 ? fallback : out.toString();
    }

    private static String cleanName(String name) {
        if (name == null) return null;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return null;
        if (trimmed.codePointCount(0, trimmed.length()) > MAX_NAME) return null;
        for (int i = 0; i < trimmed.length(); ) {
            int cp = trimmed.codePointAt(i);
            if (Character.isISOControl(cp)) return null;
            i += Character.charCount(cp);
        }
        return trimmed;
    }

    private static String normalizeLayout(String size) {
        if (Metrics.COMPACT.equals(size)
                || Metrics.COMFORTABLE.equals(size)
                || Metrics.COZY.equals(size)) return size;
        return Metrics.COMFORTABLE;
    }

    private static String safeText(String value, int max) {
        if (value == null || value.length() > max) return "";
        return value;
    }

    private static String safeGreeting(String value) {
        if (value == null) return "";
        String trimmed = value.trim();
        if (trimmed.length() > 256) return "";
        if (trimmed.codePointCount(0, trimmed.length()) > 64) return "";
        return trimmed;
    }

    private static Set<String> cleanHidden(Set<String> hidden) {
        if (hidden == null || hidden.isEmpty()) return Collections.emptySet();
        TreeSet<String> sorted = new TreeSet<>();
        for (String pkg : hidden) if (validPkg(pkg)) sorted.add(pkg);
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String pkg : sorted) {
            if (out.size() >= 512) break;
            out.add(pkg);
        }
        return Collections.unmodifiableSet(out);
    }

    /** A fresh default adult profile, id "me", localized name from {@link Words}. */
    static Profile defaultProfile(Words words) {
        return new Profile(words, DEFAULT_ID, defaultName(words), Kind.ADULT);
    }

    static ArrayList<Profile> defaultRegistry(Words words) {
        ArrayList<Profile> out = new ArrayList<>();
        out.add(defaultProfile(words));
        return out;
    }

    /** True when a saved registry is already canonical (strict, no dropped/duplicate records). */
    static boolean isCanonical(Words words, String saved) {
        if (saved == null || saved.isEmpty()) return false;
        return encode(words, parse(words, saved)).equals(saved);
    }

    /**
     * True when a list is a valid registry: unique valid ids, 1..MAX profiles, at least one adult.
     */
    static boolean isValid(List<Profile> profiles) {
        if (profiles == null || profiles.isEmpty() || profiles.size() > MAX_PROFILES) return false;
        Set<String> ids = new HashSet<>();
        boolean adult = false;
        for (Profile p : profiles) {
            if (p == null || p.kind == null || !validId(p.id) || !ids.add(p.id)) return false;
            if (p.kind == Kind.ADULT) adult = true;
        }
        return adult;
    }

    /** Parses a registry; malformed/duplicate/unknown-kind/over-cap records are dropped. */
    static ArrayList<Profile> parse(Words words, String saved) {
        if (saved == null || saved.isEmpty()) return defaultRegistry(words);
        ArrayList<Profile> raw = new ArrayList<>();
        for (String line : saved.split("\n", -1)) {
            if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
            if (line.isEmpty()) continue;
            Profile profile = parseRecord(words, line);
            if (profile != null) raw.add(profile);
        }
        return sanitize(words, raw);
    }

    /**
     * Encodes the valid profiles canonically; an invalid list falls back to the default registry.
     */
    static String encode(Words words, List<Profile> profiles) {
        ArrayList<Profile> clean = sanitize(words, profiles);
        StringBuilder out = new StringBuilder();
        for (Profile p : clean) {
            if (out.length() > 0) out.append('\n');
            out.append(escape(p.id))
                    .append('|')
                    .append(escape(p.name))
                    .append('|')
                    .append(p.kind.wire)
                    .append('|')
                    .append(escape(p.order))
                    .append('|');
            boolean first = true;
            for (String pkg : p.hidden) {
                if (!first) out.append(',');
                out.append(escape(pkg));
                first = false;
            }
            out.append('|')
                    .append(escape(p.folders))
                    .append('|')
                    .append(escape(p.homeStyle))
                    .append('|')
                    .append(escape(p.layoutSize))
                    .append('|')
                    .append(p.wallpaper)
                    .append('|')
                    .append(escape(p.greeting));
        }
        return out.toString();
    }

    private static ArrayList<Profile> sanitize(Words words, List<Profile> profiles) {
        ArrayList<Profile> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        boolean adult = false;
        if (profiles != null) {
            for (Profile p : profiles) {
                if (p == null || out.size() >= MAX_PROFILES) continue;
                if (!validId(p.id) || !ids.add(p.id)) continue;
                out.add(p);
                if (p.kind == Kind.ADULT) adult = true;
            }
        }
        if (!adult) return defaultRegistry(words);
        return out;
    }

    private static Profile parseRecord(Words words, String line) {
        String[] fields = line.split("\\|", -1);
        if (fields.length != 10) return null;
        String id = unescape(fields[0]);
        String name = unescape(fields[1]);
        String kindText = fields[2];
        String order = unescape(fields[3]);
        String hiddenField = fields[4];
        String folders = unescape(fields[5]);
        String homeStyle = unescape(fields[6]);
        String layoutSize = unescape(fields[7]);
        String greeting = unescape(fields[9]);
        if (id == null
                || name == null
                || order == null
                || folders == null
                || homeStyle == null
                || layoutSize == null
                || greeting == null) return null;
        if (!validId(id)) return null;
        Kind kind = Kind.parse(kindText);
        if (kind == null) return null;
        int wallpaper;
        if (fields[8].isEmpty() || fields[8].length() > 9) return null;
        for (int i = 0; i < fields[8].length(); i++) {
            char c = fields[8].charAt(i);
            if (c < '0' || c > '9') return null;
        }
        try {
            wallpaper = Integer.parseInt(fields[8]);
        } catch (NumberFormatException e) {
            return null;
        }
        LinkedHashSet<String> hidden = new LinkedHashSet<>();
        if (!hiddenField.isEmpty()) {
            for (String token : hiddenField.split(",", -1)) {
                String pkg = unescape(token);
                if (pkg == null) return null;
                if (validPkg(pkg)) hidden.add(pkg);
            }
        }
        return new Profile(
                words,
                id,
                name,
                kind,
                order,
                hidden,
                folders,
                homeStyle,
                layoutSize,
                wallpaper,
                greeting);
    }

    static Profile find(List<Profile> profiles, String id) {
        if (profiles == null || id == null) return null;
        for (Profile p : profiles) if (p != null && id.equals(p.id)) return p;
        return null;
    }

    /** Valid, de-duplicated packages from an allowlist or lock set. */
    static Set<String> cleanPackages(Set<String> packages) {
        HashSet<String> clean = new HashSet<>();
        if (packages != null) for (String pkg : packages) if (validPkg(pkg)) clean.add(pkg);
        return clean;
    }

    /** Appends a valid, unique profile; returns an unchanged copy on any invalid/over-cap add. */
    static ArrayList<Profile> add(Words words, List<Profile> profiles, Profile profile) {
        ArrayList<Profile> out = sanitize(words, profiles);
        if (profile == null || out.size() >= MAX_PROFILES) return out;
        if (!validId(profile.id) || find(out, profile.id) != null) return out;
        out.add(profile);
        return out;
    }

    /** Renames a profile; invalid id/name leaves the registry unchanged. */
    static ArrayList<Profile> rename(Words words, List<Profile> profiles, String id, String name) {
        ArrayList<Profile> out = sanitize(words, profiles);
        String cleaned = cleanName(name);
        if (cleaned == null) return out;
        for (int i = 0; i < out.size(); i++)
            if (id != null && id.equals(out.get(i).id)) out.set(i, out.get(i).withName(cleaned));
        return out;
    }

    /** Deletes a profile; refuses to remove the last adult, leaving the registry unchanged. */
    static ArrayList<Profile> delete(Words words, List<Profile> profiles, String id) {
        ArrayList<Profile> out = sanitize(words, profiles);
        Profile target = find(out, id);
        if (target == null) return out;
        if (target.kind == Kind.ADULT && adultCount(out) <= 1) return out;
        out.remove(target);
        if (adultCount(out) == 0) return sanitize(words, out);
        return out;
    }

    /** Updates a profile's fields/kind; refuses unknown ids and removing the last adult. */
    static ArrayList<Profile> update(Words words, List<Profile> profiles, Profile updated) {
        ArrayList<Profile> out = sanitize(words, profiles);
        if (updated == null || !validId(updated.id)) return out;
        int index = -1;
        for (int i = 0; i < out.size(); i++) if (updated.id.equals(out.get(i).id)) index = i;
        if (index < 0) return out;
        if (out.get(index).kind == Kind.ADULT && updated.kind == Kind.KID && adultCount(out) <= 1)
            return out;
        out.set(index, updated);
        return out;
    }

    /** Changes one profile's kind through {@link #update}, keeping the last-adult invariant. */
    static ArrayList<Profile> setKind(Words words, List<Profile> profiles, String id, Kind kind) {
        ArrayList<Profile> out = sanitize(words, profiles);
        Profile target = find(out, id);
        if (target == null || kind == null) return out;
        return update(words, out, target.withKind(kind));
    }

    static int adultCount(List<Profile> profiles) {
        int count = 0;
        if (profiles != null)
            for (Profile p : profiles) if (p != null && p.kind == Kind.ADULT) count++;
        return count;
    }

    private static String escape(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '%') out.append("%25");
            else if (cp == '|') out.append("%7C");
            else if (cp == '\n') out.append("%0A");
            else if (cp == '\r') out.append("%0D");
            else if (cp == ',') out.append("%2C");
            else out.appendCodePoint(cp);
        }
        return out.toString();
    }

    private static String unescape(String s) {
        if (s == null) return null;
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '%') {
                out.append(c);
                continue;
            }
            if (i + 2 >= s.length()) return null;
            int hi = hex(s.charAt(i + 1));
            int lo = hex(s.charAt(i + 2));
            if (hi < 0 || lo < 0) return null;
            out.append((char) ((hi << 4) | lo));
            i += 2;
        }
        return out.toString();
    }

    private static int hex(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }
}
