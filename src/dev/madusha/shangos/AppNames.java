package dev.madusha.shangos;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure custom app-label map (package -> name), saved as one string with one record per line: {@code
 * pkg|name}. Fields percent-escape {@code % | , CR LF} like {@link Folders}. Invalid and duplicate
 * records are ignored safely (first valid record wins); names are trimmed and limited to 40 visible
 * characters.
 */
final class AppNames {
    private AppNames() {}

    static final int MAX_NAME = 40;

    static LinkedHashMap<String, String> parse(String saved) {
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        if (saved == null || saved.isEmpty()) return out;
        String[] lines = saved.split("\n", -1);
        for (String line : lines) {
            if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
            if (line.isEmpty()) continue;
            int bar = line.indexOf('|');
            if (bar < 0 || line.indexOf('|', bar + 1) >= 0) continue;
            String pkg = unescape(line.substring(0, bar));
            String name = unescape(line.substring(bar + 1));
            if (pkg == null || name == null) continue;
            if (!validPkg(pkg)) continue;
            String cleaned = cleanName(name);
            if (cleaned == null) continue;
            if (!out.containsKey(pkg)) out.put(pkg, cleaned); // first valid wins
        }
        return out;
    }

    static String serialize(Map<String, String> names) {
        if (names == null || names.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Map.Entry<String, String> e : names.entrySet()) {
            String pkg = e.getKey();
            if (!validPkg(pkg) || seen.contains(pkg)) continue;
            String name = cleanName(e.getValue());
            if (name == null) continue;
            seen.add(pkg);
            if (out.length() > 0) out.append('\n');
            out.append(escape(pkg)).append('|').append(escape(name));
        }
        return out.toString();
    }

    /** The custom trimmed name for {@code pkg}, else {@code fallback}. */
    static String label(String saved, String pkg, String fallback) {
        LinkedHashMap<String, String> names = parse(saved);
        if (pkg != null) {
            String custom = names.get(pkg);
            if (custom != null) return custom;
        }
        return fallback;
    }

    /**
     * Sets a custom name: trims it; an empty name clears the entry; a name over 40 visible
     * characters is rejected and the previous entry (if any) is kept. Invalid packages leave the
     * map unchanged.
     */
    static String set(String saved, String pkg, String name) {
        LinkedHashMap<String, String> names = parse(saved);
        if (!validPkg(pkg)) return serialize(names);
        String cleaned = cleanName(name);
        if (cleaned == null) {
            if (name != null && name.trim().isEmpty()) {
                names.remove(pkg);
                return serialize(names);
            }
            if (name == null) {
                names.remove(pkg);
                return serialize(names);
            }
            return serialize(names); // over 40 chars: reject, keep the old value
        }
        names.put(pkg, cleaned);
        return serialize(names);
    }

    static String clear(String saved, String pkg) {
        LinkedHashMap<String, String> names = parse(saved);
        if (pkg != null) names.remove(pkg);
        return serialize(names);
    }

    private static boolean validPkg(String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return false;
        for (int i = 0; i < pkg.length(); ) {
            int cp = pkg.codePointAt(i);
            if (Character.isISOControl(cp)) return false;
            i += Character.charCount(cp);
        }
        return true;
    }

    private static String cleanName(String name) {
        if (name == null) return null;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return null;
        if (trimmed.codePointCount(0, trimmed.length()) > MAX_NAME) return null;
        return trimmed;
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
