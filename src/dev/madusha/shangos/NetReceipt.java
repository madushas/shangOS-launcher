package dev.madusha.shangos;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure, bounded network activity receipt (0.9.2): what host was contacted, what kind of request
 * and how it ended. Never stores a URL path, query, body, token or credential. Recent entries are
 * kept newest first (at most {@link #MAX_ENTRIES}); aggregate counters per host, kind and outcome
 * are kept separately (at most {@link #MAX_AGGREGATES} keys). Serialization is canonical text so
 * malformed or oversized stored input fails safe to an empty receipt and never throws. User-facing
 * labels come from string resources through {@link Words}.
 */
final class NetReceipt {
    static final int MAX_ENTRIES = 30;
    static final int MAX_AGGREGATES = 64;
    static final int MAX_HOST = 80;
    static final int MAX_COUNT = 1_000_000;
    static final int MAX_ENCODED = 16 * 1024;
    static final long MAX_TIME = 253_402_300_799_000L; // 9999-12-31T23:59:59.999Z

    enum Kind {
        IMAGE,
        JSON,
        OTHER
    }

    enum Outcome {
        ALLOWED,
        BLOCKED,
        SUCCESS,
        FAILURE
    }

    static final class Entry {
        final long time;
        final Kind kind;
        final Outcome outcome;
        final String host;

        Entry(long time, Kind kind, Outcome outcome, String host) {
            this.time = time;
            this.kind = kind;
            this.outcome = outcome;
            this.host = host;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Entry)) return false;
            Entry e = (Entry) other;
            return time == e.time && kind == e.kind && outcome == e.outcome && host.equals(e.host);
        }

        @Override
        public int hashCode() {
            int h = Long.hashCode(time);
            h = 31 * h + kind.hashCode();
            h = 31 * h + outcome.hashCode();
            return 31 * h + host.hashCode();
        }
    }

    private final ArrayList<Entry> entries = new ArrayList<>();
    private final LinkedHashMap<String, Integer> counts = new LinkedHashMap<>();

    synchronized int size() {
        return entries.size();
    }

    synchronized List<Entry> entries() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    synchronized int count(String host, Kind kind, Outcome outcome) {
        Integer value = counts.get(key(hostOnly(host), kind == null ? Kind.OTHER : kind,
                outcome == null ? Outcome.FAILURE : outcome));
        return value == null ? 0 : value;
    }

    synchronized void clear() {
        entries.clear();
        counts.clear();
    }

    synchronized void record(String rawHost, Kind kind, Outcome outcome, long time) {
        String host = hostOnly(rawHost);
        Kind k = kind == null ? Kind.OTHER : kind;
        Outcome o = outcome == null ? Outcome.FAILURE : outcome;
        long t = Math.max(0, Math.min(MAX_TIME, time));
        entries.add(0, new Entry(t, k, o, host));
        while (entries.size() > MAX_ENTRIES) entries.remove(entries.size() - 1);
        String key = key(host, k, o);
        Integer previous = counts.get(key);
        if (previous != null) counts.put(key, Math.min(MAX_COUNT, previous + 1));
        else {
            if (counts.size() >= MAX_AGGREGATES) {
                Iterator<String> it = counts.keySet().iterator();
                if (it.hasNext()) {
                    it.next();
                    it.remove();
                }
            }
            counts.put(key, 1);
        }
    }

    synchronized String summary(Words words) {
        if (entries.isEmpty()) return words.stringName("net_receipt_no_activity");
        return words.pluralName("net_receipt_entry_count", entries.size(), entries.size());
    }

    static String summaryOf(Words words, String encoded) {
        return parse(encoded).summary(words);
    }

    static String outcomeLabel(Words words, Outcome outcome) {
        if (outcome == null) return words.stringName("net_receipt_outcome_failure");
        switch (outcome) {
            case ALLOWED:
                return words.stringName("net_receipt_outcome_allowed");
            case BLOCKED:
                return words.stringName("net_receipt_outcome_blocked");
            case SUCCESS:
                return words.stringName("net_receipt_outcome_success");
            default:
                return words.stringName("net_receipt_outcome_failure");
        }
    }

    static String kindLabel(Words words, Kind kind) {
        if (kind == null) return words.stringName("net_receipt_kind_other");
        switch (kind) {
            case IMAGE:
                return words.stringName("net_receipt_kind_image");
            case JSON:
                return words.stringName("net_receipt_kind_json");
            default:
                return words.stringName("net_receipt_kind_other");
        }
    }

    /**
     * Host only: strips scheme, credentials, port, path, query and fragment, lowercases, validates
     * the allowed hostname/address characters and caps the length. Never throws; an unusable host
     * becomes "".
     */
    static String hostOnly(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        int scheme = s.indexOf("://");
        if (scheme >= 0) s = s.substring(scheme + 3);
        int end = s.length();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        s = s.substring(0, end);
        int at = s.lastIndexOf('@');
        if (at >= 0) s = s.substring(at + 1);
        if (s.startsWith("[")) {
            int close = s.indexOf(']');
            if (close < 0) return "";
            s = s.substring(0, close + 1);
        } else {
            int colons = 0;
            for (int i = 0; i < s.length(); i++) if (s.charAt(i) == ':') colons++;
            if (colons == 1) s = s.substring(0, s.indexOf(':'));
        }
        s = s.toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return "";
        for (int i = 0; i < s.length(); i++)
            if (!validHostChar(s.charAt(i))) return "";
        if (s.length() > MAX_HOST) s = s.substring(0, MAX_HOST);
        return s;
    }

    private static boolean validHostChar(char c) {
        return (c >= 'a' && c <= 'z')
                || (c >= '0' && c <= '9')
                || c == '.'
                || c == '-'
                || c == '_'
                || c == ':'
                || c == '['
                || c == ']';
    }

    private static boolean validHost(String host) {
        if (host == null || host.length() > MAX_HOST) return false;
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (!validHostChar(c)) return false;
            if (c >= 'A' && c <= 'Z') return false;
        }
        return true;
    }

    private static String key(String host, Kind kind, Outcome outcome) {
        return host + '\u0000' + kind.name() + '\u0000' + outcome.name();
    }

    private static String[] splitKey(String key) {
        String[] p = key.split("\u0000", -1);
        return p.length == 3 ? p : null;
    }

    synchronized String encode() {
        StringBuilder out = new StringBuilder("r1");
        for (Entry e : entries)
            out.append("\ne\t")
                    .append(e.time)
                    .append('\t')
                    .append(e.kind.name())
                    .append('\t')
                    .append(e.outcome.name())
                    .append('\t')
                    .append(escape(e.host));
        ArrayList<String[]> aggregates = new ArrayList<>();
        for (Map.Entry<String, Integer> c : counts.entrySet()) {
            String[] parts = splitKey(c.getKey());
            if (parts != null) aggregates.add(new String[] {parts[0], parts[1], parts[2],
                    Integer.toString(c.getValue())});
        }
        Collections.sort(
                aggregates,
                Comparator.comparing((String[] a) -> a[0])
                        .thenComparing(a -> a[1])
                        .thenComparing(a -> a[2]));
        for (String[] a : aggregates)
            out.append("\nc\t")
                    .append(a[3])
                    .append('\t')
                    .append(a[1])
                    .append('\t')
                    .append(a[2])
                    .append('\t')
                    .append(escape(a[0]));
        return out.toString();
    }

    /** Adds one entry to an encoded receipt and returns the canonical encoding; never throws. */
    static String record(
            String encoded, String host, Kind kind, Outcome outcome, long time) {
        NetReceipt receipt = parse(encoded);
        receipt.record(host, kind, outcome, time);
        return receipt.encode();
    }

    static NetReceipt parse(String encoded) {
        NetReceipt receipt = new NetReceipt();
        if (encoded == null || encoded.isEmpty()) return receipt;
        if (encoded.length() > MAX_ENCODED || encoded.indexOf('\r') >= 0) return receipt;
        String[] lines = encoded.split("\n", -1);
        if (lines.length == 0 || !"r1".equals(lines[0])) return receipt;
        if (lines.length > 1 + MAX_ENTRIES + MAX_AGGREGATES) return receipt;
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            if (line.isEmpty()) return new NetReceipt();
            String[] p = line.split("\t", -1);
            if (p.length != 5) return new NetReceipt();
            if ("e".equals(p[0])) {
                if (receipt.entries.size() >= MAX_ENTRIES) return new NetReceipt();
                Long time = canonicalLong(p[1], 0, MAX_TIME);
                Kind kind = parseKind(p[2]);
                Outcome outcome = parseOutcome(p[3]);
                String host = unescapeHost(p[4]);
                if (time == null || kind == null || outcome == null || host == null)
                    return new NetReceipt();
                receipt.entries.add(new Entry(time, kind, outcome, host));
            } else if ("c".equals(p[0])) {
                if (receipt.counts.size() >= MAX_AGGREGATES) return new NetReceipt();
                Long count = canonicalLong(p[1], 1, MAX_COUNT);
                Kind kind = parseKind(p[2]);
                Outcome outcome = parseOutcome(p[3]);
                String host = unescapeHost(p[4]);
                if (count == null || kind == null || outcome == null || host == null)
                    return new NetReceipt();
                String key = key(host, kind, outcome);
                if (receipt.counts.containsKey(key)) return new NetReceipt();
                receipt.counts.put(key, count.intValue());
            } else return new NetReceipt();
        }
        return receipt;
    }

    private static Kind parseKind(String value) {
        for (Kind k : Kind.values()) if (k.name().equals(value)) return k;
        return null;
    }

    private static Outcome parseOutcome(String value) {
        for (Outcome o : Outcome.values()) if (o.name().equals(value)) return o;
        return null;
    }

    private static Long canonicalLong(String token, long min, long max) {
        if (token == null || token.isEmpty()) return null;
        for (int i = 0; i < token.length(); i++)
            if (token.charAt(i) < '0' || token.charAt(i) > '9') return null;
        if (token.length() > 1 && token.charAt(0) == '0') return null;
        long value;
        try {
            value = Long.parseLong(token);
        } catch (NumberFormatException e) {
            return null;
        }
        if (value < min || value > max || !Long.toString(value).equals(token)) return null;
        return value;
    }

    private static boolean unreserved(int c) {
        return (c >= 'A' && c <= 'Z')
                || (c >= 'a' && c <= 'z')
                || (c >= '0' && c <= '9')
                || c == '.' || c == '_' || c == '-' || c == '~';
    }

    /** Host characters kept literal so a maximal host never expands past the encoded cap. */
    private static boolean literalHostChar(int c) {
        return unreserved(c) || c == ':' || c == '[' || c == ']';
    }

    private static String escape(String value) {
        if (value == null) return "";
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        StringBuilder out = new StringBuilder(bytes.length);
        for (byte raw : bytes) {
            int b = raw & 255;
            if (literalHostChar(b)) out.append((char) b);
            else {
                out.append('%');
                out.append(Character.toUpperCase(Character.forDigit(b >> 4, 16)));
                out.append(Character.toUpperCase(Character.forDigit(b & 15, 16)));
            }
        }
        return out.toString();
    }

    private static String unescapeHost(String token) {
        if (token == null) return null;
        if (token.length() > MAX_HOST * 3) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c == '%') {
                if (i + 2 >= token.length()) return null;
                int hi = hex(token.charAt(i + 1)), lo = hex(token.charAt(i + 2));
                if (hi < 0 || lo < 0) return null;
                char h1 = token.charAt(i + 1), h2 = token.charAt(i + 2);
                if ((h1 >= 'a' && h1 <= 'f') || (h2 >= 'a' && h2 <= 'f')) return null;
                out.write((hi << 4) | lo);
                i += 2;
            } else {
                if (!literalHostChar(c)) return null;
                out.write((byte) c);
            }
        }
        String host = new String(out.toByteArray(), StandardCharsets.UTF_8);
        if (!escape(host).equals(token)) return null;
        return validHost(host) ? host : null;
    }

    private static int hex(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        return -1;
    }
}
