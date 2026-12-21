package dev.madusha.shangos;

/**
 * Pure logic for the opt-in update check (0.9.3): the one fixed GitHub Releases API URL, a strict
 * bounded JSON reader that extracts only the release {@code tag_name} string, and result/reason
 * mapping against the installed version. No Android classes, no network, no UI. The Android runner
 * that calls {@link Net} and shows notices is {@link UpdateSettings}.
 */
final class UpdateCheck {
    private UpdateCheck() {}

    /** The only URL the update check may use (enforced by {@link Net} path policy). */
    static final String LATEST_URL =
            "https://api.github.com/repos/madushas/shangos-launcher/releases/latest";

    /** Response cap for the release JSON (32-64 KB band, small enough to parse cheaply). */
    static final int MAX_RESPONSE_BYTES = 48 * 1024;

    private static final int MAX_DEPTH = 24;

    enum Result {
        UPDATE_AVAILABLE,
        UP_TO_DATE,
        UNAVAILABLE
    }

    enum Reason {
        NONE,
        OFF,
        OFFLINE_BUILD,
        OFFLINE_MODE,
        NETWORK,
        INSTALLED,
        RESPONSE
    }

    static final class Outcome {
        final Result result;
        final Reason reason;

        /** Normalized latest release tag (no leading v, no build metadata), or "" if unknown. */
        final String version;

        Outcome(Result result, Reason reason, String version) {
            this.result = result == null ? Result.UNAVAILABLE : result;
            this.reason = reason == null ? Reason.RESPONSE : reason;
            this.version = version == null ? "" : version;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Outcome)) return false;
            Outcome o = (Outcome) other;
            return result == o.result && reason == o.reason && version.equals(o.version);
        }

        @Override
        public int hashCode() {
            return 31 * (31 * result.hashCode() + reason.hashCode()) + version.hashCode();
        }
    }

    /**
     * Extracts and validates the top-level {@code tag_name} string from a GitHub release JSON
     * object. Rejects missing, duplicate, non-string or malformed tags, any malformed JSON, nested
     * depth over {@link #MAX_DEPTH} and input over {@link #MAX_RESPONSE_BYTES}; returns null on
     * every failure. Extra fields are parsed and ignored, but never returned or rendered.
     */
    static String parseTag(String json) {
        if (json == null || json.isEmpty() || json.length() > MAX_RESPONSE_BYTES) return null;
        try {
            return new Json(json).topTag();
        } catch (Bad ignored) {
            return null;
        }
    }

    /** Why a check cannot run, in precedence order; {@link Reason#NONE} means it may fetch. */
    static Reason guard(boolean networkBuild, boolean offlineMode, boolean optedIn) {
        if (!networkBuild) return Reason.OFFLINE_BUILD;
        if (offlineMode) return Reason.OFFLINE_MODE;
        if (!optedIn) return Reason.OFF;
        return Reason.NONE;
    }

    static Outcome unavailable(Reason reason) {
        Reason r = reason == null ? Reason.RESPONSE : reason;
        if (r == Reason.NONE) r = Reason.RESPONSE;
        return new Outcome(Result.UNAVAILABLE, r, "");
    }

    /** Maps a response body (or parse failure) against the installed version without network. */
    static Outcome fromJson(String installedVersion, String json) {
        String latest = parseTag(json);
        if (latest == null) return unavailable(Reason.RESPONSE);
        ReleaseVersion installed = ReleaseVersion.parse(installedVersion);
        if (installed == null) return unavailable(Reason.INSTALLED);
        if (ReleaseVersion.isNewer(installedVersion, latest))
            return new Outcome(Result.UPDATE_AVAILABLE, Reason.NONE, latest);
        return new Outcome(Result.UP_TO_DATE, Reason.NONE, latest);
    }

    /**
     * True if an outcome should still be shown: guard-blocked notices may show even when the
     * preference is off, but a completed/attempted remote check never shows after opt-out.
     */
    static boolean shouldShow(Outcome outcome, boolean optedIn) {
        if (outcome == null) return false;
        if (optedIn) return true;
        if (outcome.result != Result.UNAVAILABLE) return false;
        return outcome.reason == Reason.OFF
                || outcome.reason == Reason.OFFLINE_BUILD
                || outcome.reason == Reason.OFFLINE_MODE;
    }

    /** Full pure decision: guard first, then response mapping. */
    static Outcome check(
            boolean networkBuild,
            boolean offlineMode,
            boolean optedIn,
            String installedVersion,
            String json) {
        Reason blocked = guard(networkBuild, offlineMode, optedIn);
        if (blocked != Reason.NONE) return unavailable(blocked);
        return fromJson(installedVersion, json);
    }

    // ---- strict, bounded JSON reader just large enough for a release object ----

    private static final class Bad extends RuntimeException {
        Bad() {
            super(null, null, false, false);
        }
    }

    private static final Bad BAD = new Bad();

    private static final class Json {
        private final String s;
        private int pos;

        Json(String s) {
            this.s = s;
        }

        String topTag() {
            skipWs();
            if (pos >= s.length() || s.charAt(pos) != '{') throw BAD;
            expect('{');
            skipWs();
            boolean seenTag = false;
            String tag = null;
            if (peek('}')) {
                pos++;
            } else {
                while (true) {
                    skipWs();
                    String key = string();
                    skipWs();
                    expect(':');
                    skipWs();
                    if ("tag_name".equals(key)) {
                        if (seenTag) return null;
                        seenTag = true;
                        if (pos >= s.length() || s.charAt(pos) != '"') throw BAD;
                        tag = string();
                    } else {
                        value(1);
                    }
                    skipWs();
                    if (pos >= s.length()) throw BAD;
                    char c = s.charAt(pos++);
                    if (c == '}') break;
                    if (c != ',') throw BAD;
                }
            }
            skipWs();
            if (pos != s.length()) throw BAD;
            if (!seenTag) return null;
            return ReleaseVersion.normalizeTag(tag);
        }

        private void value(int depth) {
            skipWs();
            if (pos >= s.length()) throw BAD;
            char c = s.charAt(pos);
            if (c == '"') {
                string();
            } else if (c == '{') {
                object(depth);
            } else if (c == '[') {
                array(depth);
            } else if (c == 't') {
                literal("true");
            } else if (c == 'f') {
                literal("false");
            } else if (c == 'n') {
                literal("null");
            } else if (c == '-' || (c >= '0' && c <= '9')) {
                number();
            } else {
                throw BAD;
            }
        }

        private void object(int depth) {
            if (depth > MAX_DEPTH) throw BAD;
            expect('{');
            skipWs();
            if (peek('}')) {
                pos++;
                return;
            }
            while (true) {
                skipWs();
                string();
                skipWs();
                expect(':');
                value(depth + 1);
                skipWs();
                if (pos >= s.length()) throw BAD;
                char c = s.charAt(pos++);
                if (c == '}') return;
                if (c != ',') throw BAD;
            }
        }

        private void array(int depth) {
            if (depth > MAX_DEPTH) throw BAD;
            expect('[');
            skipWs();
            if (peek(']')) {
                pos++;
                return;
            }
            while (true) {
                value(depth + 1);
                skipWs();
                if (pos >= s.length()) throw BAD;
                char c = s.charAt(pos++);
                if (c == ']') return;
                if (c != ',') throw BAD;
            }
        }

        private String string() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return out.toString();
                if (c < 0x20) throw BAD;
                if (c != '\\') {
                    out.append(c);
                    continue;
                }
                if (pos >= s.length()) throw BAD;
                char e = s.charAt(pos++);
                switch (e) {
                    case '"':
                    case '\\':
                    case '/':
                        out.append(e);
                        break;
                    case 'b':
                        out.append('\b');
                        break;
                    case 'f':
                        out.append('\f');
                        break;
                    case 'n':
                        out.append('\n');
                        break;
                    case 'r':
                        out.append('\r');
                        break;
                    case 't':
                        out.append('\t');
                        break;
                    case 'u':
                        int unit = hex4();
                        if (unit >= 0xD800 && unit <= 0xDBFF) {
                            if (pos + 2 > s.length()
                                    || s.charAt(pos) != '\\'
                                    || s.charAt(pos + 1) != 'u') throw BAD;
                            pos += 2;
                            int low = hex4();
                            if (low < 0xDC00 || low > 0xDFFF) throw BAD;
                            out.append((char) unit).append((char) low);
                        } else if (unit >= 0xDC00 && unit <= 0xDFFF) {
                            throw BAD;
                        } else {
                            out.append((char) unit);
                        }
                        break;
                    default:
                        throw BAD;
                }
            }
            throw BAD;
        }

        private int hex4() {
            if (pos + 4 > s.length()) throw BAD;
            int value = 0;
            for (int i = 0; i < 4; i++) {
                char c = s.charAt(pos++);
                int d;
                if (c >= '0' && c <= '9') d = c - '0';
                else if (c >= 'a' && c <= 'f') d = c - 'a' + 10;
                else if (c >= 'A' && c <= 'F') d = c - 'A' + 10;
                else throw BAD;
                value = (value << 4) | d;
            }
            return value;
        }

        private void number() {
            if (pos < s.length() && s.charAt(pos) == '-') pos++;
            if (pos >= s.length()) throw BAD;
            char c = s.charAt(pos);
            if (c == '0') {
                pos++;
            } else if (c >= '1' && c <= '9') {
                pos++;
                while (pos < s.length() && digit(s.charAt(pos))) pos++;
            } else {
                throw BAD;
            }
            if (pos < s.length() && s.charAt(pos) == '.') {
                pos++;
                requireDigits();
            }
            if (pos < s.length() && (s.charAt(pos) == 'e' || s.charAt(pos) == 'E')) {
                pos++;
                if (pos < s.length() && (s.charAt(pos) == '+' || s.charAt(pos) == '-')) pos++;
                requireDigits();
            }
        }

        private void requireDigits() {
            if (pos >= s.length() || !digit(s.charAt(pos))) throw BAD;
            while (pos < s.length() && digit(s.charAt(pos))) pos++;
        }

        private static boolean digit(char c) {
            return c >= '0' && c <= '9';
        }

        private void literal(String word) {
            if (!s.startsWith(word, pos)) throw BAD;
            pos += word.length();
        }

        private void skipWs() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++;
                else return;
            }
        }

        private boolean peek(char c) {
            return pos < s.length() && s.charAt(pos) == c;
        }

        private void expect(char c) {
            if (pos >= s.length() || s.charAt(pos) != c) throw BAD;
            pos++;
        }
    }
}
