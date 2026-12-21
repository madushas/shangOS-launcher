package dev.madusha.shangos;

/**
 * Pure semantic-version parser and comparison for opt-in update checks (0.9.3). Accepts the {@code
 * v} prefix GitHub tags often carry, rejects anything that is not strict ASCII {@code
 * major.minor.patch[-prerelease][+build]}, caps components at 9 digits and tags at 64 characters,
 * ignores build metadata for ordering, and treats a prerelease as older than its stable release.
 * Malformed values fail safely (null or no update).
 */
final class ReleaseVersion {
    static final int MAX_TAG = 64;
    static final int MAX_DIGITS = 9;

    final int major, minor, patch;
    private final String[] pre;
    private final String canonical;

    private ReleaseVersion(int major, int minor, int patch, String[] pre, String canonical) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.pre = pre;
        this.canonical = canonical;
    }

    /** Parses {@code raw}; returns null for null, empty, overlong, non-ASCII or malformed tags. */
    static ReleaseVersion parse(String raw) {
        if (raw == null || raw.isEmpty() || raw.length() > MAX_TAG) return null;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c < 0x21 || c > 0x7e) return null;
        }
        String text = raw.charAt(0) == 'v' ? raw.substring(1) : raw;
        if (text.isEmpty()) return null;

        int plus = text.indexOf('+');
        if (plus >= 0) {
            String build = text.substring(plus + 1);
            if (!validIdentifiers(build, true)) return null;
            text = text.substring(0, plus);
        }
        int dash = text.indexOf('-');
        String[] preParts = null;
        if (dash >= 0) {
            String prerelease = text.substring(dash + 1);
            if (!validIdentifiers(prerelease, false)) return null;
            preParts = prerelease.split("\\.", -1);
            text = text.substring(0, dash);
        }
        String[] core = text.split("\\.", -1);
        if (core.length != 3) return null;
        int[] numbers = new int[3];
        for (int i = 0; i < 3; i++) {
            Integer value = parseNumber(core[i]);
            if (value == null) return null;
            numbers[i] = value;
        }
        String canonical = numbers[0] + "." + numbers[1] + "." + numbers[2];
        if (preParts != null) canonical += "-" + String.join(".", preParts);
        return new ReleaseVersion(numbers[0], numbers[1], numbers[2], preParts, canonical);
    }

    /** Canonical text without a leading v or build metadata, or null when malformed. */
    static String normalizeTag(String raw) {
        ReleaseVersion version = parse(raw);
        return version == null ? null : version.canonical;
    }

    /**
     * True when {@code latest} is newer than {@code current}. Any malformed or null input returns
     * false so a bad tag can never trigger an update notice.
     */
    static boolean isNewer(String current, String latest) {
        ReleaseVersion a = parse(current), b = parse(latest);
        return a != null && b != null && compare(a, b) < 0;
    }

    /** Compares two parsed versions; null values compare equal (fail safe). */
    static int compare(ReleaseVersion a, ReleaseVersion b) {
        if (a == null || b == null) return 0;
        int c = Integer.compare(a.major, b.major);
        if (c == 0) c = Integer.compare(a.minor, b.minor);
        if (c == 0) c = Integer.compare(a.patch, b.patch);
        if (c != 0) return c;
        if (a.pre == null && b.pre == null) return 0;
        if (a.pre == null) return 1;
        if (b.pre == null) return -1;
        int n = Math.min(a.pre.length, b.pre.length);
        for (int i = 0; i < n; i++) {
            c = compareIdentifier(a.pre[i], b.pre[i]);
            if (c != 0) return c;
        }
        return Integer.compare(a.pre.length, b.pre.length);
    }

    /** Compares two version strings; malformed input compares equal (0) and never throws. */
    static int compare(String a, String b) {
        return compare(parse(a), parse(b));
    }

    @Override
    public String toString() {
        return canonical;
    }

    private static int compareIdentifier(String a, String b) {
        boolean an = numeric(a), bn = numeric(b);
        if (an && bn) {
            int byLength = Integer.compare(a.length(), b.length());
            return byLength != 0 ? byLength : a.compareTo(b);
        }
        if (an) return -1;
        if (bn) return 1;
        return a.compareTo(b);
    }

    private static boolean validIdentifiers(String text, boolean build) {
        if (text.isEmpty()) return false;
        String[] parts = text.split("\\.", -1);
        for (String part : parts) {
            if (part.isEmpty()) return false;
            for (int i = 0; i < part.length(); i++) {
                char c = part.charAt(i);
                boolean ok =
                        (c >= '0' && c <= '9')
                                || (c >= 'a' && c <= 'z')
                                || (c >= 'A' && c <= 'Z')
                                || c == '-';
                if (!ok) return false;
            }
            if (!build && numeric(part) && part.length() > 1 && part.charAt(0) == '0') return false;
        }
        return true;
    }

    private static boolean numeric(String text) {
        if (text == null || text.isEmpty()) return false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static Integer parseNumber(String text) {
        if (text == null || text.isEmpty() || text.length() > MAX_DIGITS) return null;
        if (!numeric(text)) return null;
        if (text.length() > 1 && text.charAt(0) == '0') return null;
        int value = 0;
        for (int i = 0; i < text.length(); i++) value = value * 10 + (text.charAt(i) - '0');
        return value;
    }
}
