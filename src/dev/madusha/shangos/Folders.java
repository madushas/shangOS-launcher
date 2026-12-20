package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure folder model and safe codec. A folder has a stable id, a display name and an ordered list of
 * app packages; an app belongs to at most one folder. Saved as one string with one record per line:
 * {@code id|name|pkg1,pkg2}; fields are percent-escaped for {@code % | , CR LF} so names may
 * contain spaces, unicode and punctuation. Malformed records are dropped, never thrown.
 */
final class Folders {
    private Folders() {}

    static final int MAX_FOLDERS = 16, MAX_NAME = 24, MAX_ID = 24;

    /** One folder. The constructor copies {@code pkgs}; edits return a new Folder. */
    static final class Folder {
        final String id;
        final String name;
        final ArrayList<String> pkgs;

        Folder(String id, String name, List<String> pkgs) {
            this.id = id;
            this.name = name;
            this.pkgs = pkgs == null ? new ArrayList<>() : new ArrayList<>(pkgs);
        }

        Folder withPkgs(List<String> next) {
            return new Folder(id, name, next);
        }

        Folder rename(String nextName) {
            return new Folder(id, nextName, pkgs);
        }
    }

    /** {@code [A-Za-z0-9_-]{1,24}}. */
    static boolean validId(String id) {
        if (id == null || id.isEmpty() || id.length() > MAX_ID) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            boolean ok =
                    (c >= 'a' && c <= 'z')
                            || (c >= 'A' && c <= 'Z')
                            || (c >= '0' && c <= '9')
                            || c == '_'
                            || c == '-';
            if (!ok) return false;
        }
        return true;
    }

    /** Trims and checks 1..24 visible (Unicode code point) characters, with no control chars. */
    static String cleanName(String name) {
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

    static boolean validPkg(String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return false;
        for (int i = 0; i < pkg.length(); ) {
            int cp = pkg.codePointAt(i);
            if (Character.isISOControl(cp)) return false;
            i += Character.charCount(cp);
        }
        return true;
    }

    /** Parses the saved string; invalid, duplicate and over-limit records are dropped safely. */
    static ArrayList<Folder> parse(String saved) {
        ArrayList<Folder> raw = new ArrayList<>();
        if (saved != null && !saved.isEmpty()) {
            String[] lines = saved.split("\n", -1);
            for (String line : lines) {
                if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
                if (line.isEmpty()) continue;
                Folder folder = parseRecord(line);
                if (folder != null) raw.add(folder);
            }
        }
        return sanitize(raw);
    }

    /** Serializes valid folders in canonical form; invalid or duplicate entries are dropped. */
    static String serialize(List<Folder> folders) {
        ArrayList<Folder> clean = sanitize(folders);
        StringBuilder out = new StringBuilder();
        for (Folder f : clean) {
            if (out.length() > 0) out.append('\n');
            out.append(escape(f.id)).append('|').append(escape(f.name)).append('|');
            for (int i = 0; i < f.pkgs.size(); i++) {
                if (i > 0) out.append(',');
                out.append(escape(f.pkgs.get(i)));
            }
        }
        return out.toString();
    }

    private static Folder parseRecord(String line) {
        int first = line.indexOf('|');
        if (first < 0) return null;
        int second = line.indexOf('|', first + 1);
        if (second < 0) return null;
        if (line.indexOf('|', second + 1) >= 0) return null;
        String id = unescape(line.substring(0, first));
        String name = unescape(line.substring(first + 1, second));
        String pkgsField = line.substring(second + 1);
        if (id == null || name == null) return null;
        if (!validId(id)) return null;
        String cleaned = cleanName(name);
        if (cleaned == null) return null;
        ArrayList<String> pkgs = new ArrayList<>();
        if (!pkgsField.isEmpty()) {
            String[] tokens = pkgsField.split(",", -1);
            for (String token : tokens) {
                String pkg = unescape(token);
                if (pkg == null) return null;
                if (validPkg(pkg)) pkgs.add(pkg);
            }
        }
        return new Folder(id, cleaned, pkgs);
    }

    private static ArrayList<Folder> sanitize(List<Folder> folders) {
        ArrayList<Folder> out = new ArrayList<>();
        if (folders == null) return out;
        Set<String> ids = new LinkedHashSet<>();
        Set<String> claimed = new LinkedHashSet<>();
        for (Folder folder : folders) {
            if (folder == null || out.size() >= MAX_FOLDERS) continue;
            if (!validId(folder.id) || ids.contains(folder.id)) continue;
            String name = cleanName(folder.name);
            if (name == null) continue;
            ArrayList<String> pkgs = new ArrayList<>();
            if (folder.pkgs != null) {
                for (String pkg : folder.pkgs) {
                    if (validPkg(pkg) && claimed.add(pkg) && !pkgs.contains(pkg)) pkgs.add(pkg);
                }
            }
            ids.add(folder.id);
            out.add(new Folder(folder.id, name, pkgs));
        }
        return out;
    }

    static Folder find(List<Folder> folders, String id) {
        if (folders == null || id == null) return null;
        for (Folder f : folders) if (f != null && id.equals(f.id)) return f;
        return null;
    }

    /** The id of the folder containing {@code pkg}, or null. */
    static String folderOf(List<Folder> folders, String pkg) {
        if (folders == null || pkg == null) return null;
        for (Folder f : folders) if (f != null && f.pkgs.contains(pkg)) return f.id;
        return null;
    }

    /**
     * Creates a folder with a valid id and name at the end. Returns an unchanged copy if the id
     * exists, the name/id is invalid, or {@link #MAX_FOLDERS} is reached. A valid {@code firstPkg}
     * (when given) is moved out of any other folder first.
     */
    static ArrayList<Folder> withFolder(
            List<Folder> folders, String id, String name, String firstPkg) {
        ArrayList<Folder> out = copy(folders);
        if (out.size() >= MAX_FOLDERS || !validId(id) || find(out, id) != null) return out;
        String cleaned = cleanName(name);
        if (cleaned == null) return out;
        if (validPkg(firstPkg)) {
            for (int i = 0; i < out.size(); i++)
                if (out.get(i).pkgs.contains(firstPkg))
                    out.set(i, out.get(i).withPkgs(without(out.get(i).pkgs, firstPkg)));
        }
        ArrayList<String> pkgs = new ArrayList<>();
        if (validPkg(firstPkg)) pkgs.add(firstPkg);
        out.add(new Folder(id, cleaned, pkgs));
        return out;
    }

    /** Renames a folder; returns a copy unchanged if the folder or name is invalid. */
    static ArrayList<Folder> rename(List<Folder> folders, String id, String name) {
        ArrayList<Folder> out = copy(folders);
        String cleaned = cleanName(name);
        if (cleaned == null) return out;
        for (int i = 0; i < out.size(); i++)
            if (id != null && id.equals(out.get(i).id)) out.set(i, out.get(i).rename(cleaned));
        return out;
    }

    /** Removes a folder. Its apps are not deleted; they simply have no folder. */
    static ArrayList<Folder> delete(List<Folder> folders, String id) {
        ArrayList<Folder> out = copy(folders);
        if (id == null) return out;
        for (int i = out.size() - 1; i >= 0; i--) if (id.equals(out.get(i).id)) out.remove(i);
        return out;
    }

    /** Adds {@code pkg} to a folder, moving it out of any other folder first. */
    static ArrayList<Folder> addApp(List<Folder> folders, String id, String pkg) {
        ArrayList<Folder> out = copy(folders);
        if (!validPkg(pkg) || find(out, id) == null) return out;
        Folder target = find(out, id);
        boolean alreadyThere = target.pkgs.contains(pkg);
        for (int i = 0; i < out.size(); i++) {
            Folder f = out.get(i);
            if (f.pkgs.contains(pkg) && (!id.equals(f.id) || !alreadyThere))
                out.set(i, f.withPkgs(without(f.pkgs, pkg)));
        }
        if (alreadyThere) return out;
        ArrayList<String> next = new ArrayList<>(find(out, id).pkgs);
        next.add(pkg);
        for (int i = 0; i < out.size(); i++)
            if (id.equals(out.get(i).id)) out.set(i, out.get(i).withPkgs(next));
        return out;
    }

    /** Removes a package from whichever folder holds it. */
    static ArrayList<Folder> removeApp(List<Folder> folders, String pkg) {
        ArrayList<Folder> out = copy(folders);
        if (pkg == null) return out;
        for (int i = 0; i < out.size(); i++)
            if (out.get(i).pkgs.contains(pkg))
                out.set(i, out.get(i).withPkgs(without(out.get(i).pkgs, pkg)));
        return out;
    }

    private static ArrayList<Folder> copy(List<Folder> folders) {
        if (folders == null) return new ArrayList<>();
        ArrayList<Folder> out = new ArrayList<>(folders.size());
        for (Folder f : folders) if (f != null) out.add(new Folder(f.id, f.name, f.pkgs));
        return out;
    }

    private static ArrayList<String> without(List<String> pkgs, String remove) {
        ArrayList<String> out = new ArrayList<>();
        for (String pkg : pkgs) if (!remove.equals(pkg)) out.add(pkg);
        return out;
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
