package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure top-level Home order: a list of {@link HomeItem}s (apps and folders). Saved as tokens {@code
 * a:<pkg>} and {@code f:<folderId>}, one per line (the parser also accepts commas). Malformed,
 * unknown and duplicate tokens are dropped safely, never thrown.
 */
final class HomeLayout {
    private HomeLayout() {}

    static ArrayList<HomeItem> parse(String saved) {
        ArrayList<HomeItem> out = new ArrayList<>();
        if (saved == null || saved.isEmpty()) return out;
        Set<String> seen = new HashSet<>();
        for (String token : saved.split("[\n,\r]+", -1)) {
            String t = token.trim();
            if (t.isEmpty()) continue;
            HomeItem item = parseToken(t);
            if (item == null) continue;
            if (seen.add(item.key())) out.add(item);
        }
        return out;
    }

    static String serialize(List<HomeItem> items) {
        if (items == null) return "";
        StringBuilder out = new StringBuilder();
        Set<String> seen = new HashSet<>();
        for (HomeItem item : items) {
            if (item == null) continue;
            String key = item.key();
            if (!seen.add(key)) continue;
            if (out.length() > 0) out.append('\n');
            out.append(key);
        }
        return out.toString();
    }

    private static HomeItem parseToken(String token) {
        if (token.startsWith("a:")) {
            String pkg = token.substring(2);
            return Folders.validPkg(pkg) ? HomeItem.app(pkg) : null;
        }
        if (token.startsWith("f:")) {
            String id = token.substring(2);
            return Folders.validId(id) ? HomeItem.folder(id) : null;
        }
        return null;
    }

    /**
     * Schema-3 migration: walks the old flat app order, skipping hidden entries; a package that
     * belongs to a folder emits that folder once at the position of its first (non-hidden) member,
     * otherwise an app item. Empty/duplicate packages are ignored.
     */
    static ArrayList<HomeItem> fromOrder(
            List<String> order, Set<String> hidden, List<Folders.Folder> folders) {
        ArrayList<HomeItem> out = new ArrayList<>();
        if (order == null) return out;
        Set<String> hiddenSet = hidden == null ? new HashSet<>() : hidden;
        Set<String> seenPkgs = new HashSet<>();
        Set<String> seenKeys = new HashSet<>();
        for (String pkg : order) {
            if (!Folders.validPkg(pkg)) continue;
            if (!seenPkgs.add(pkg)) continue;
            if (hiddenSet.contains(pkg)) continue;
            String folderId = Folders.folderOf(folders, pkg);
            HomeItem item =
                    folderId != null && Folders.validId(folderId)
                            ? HomeItem.folder(folderId)
                            : HomeItem.app(pkg);
            if (seenKeys.add(item.key())) out.add(item);
        }
        return out;
    }

    /**
     * Keeps valid items in order: drops apps not installed, hidden or in a folder; drops folders
     * missing or with no installed non-hidden member; removes duplicates. Then appends installed
     * non-hidden non-folder apps not already present, in {@code order} order (then any remaining
     * installed apps in {@code installed} order). Inputs are never changed.
     */
    static ArrayList<HomeItem> reconcile(
            List<HomeItem> items,
            List<String> order,
            Set<String> hidden,
            List<Folders.Folder> folders,
            Collection<String> installed) {
        ArrayList<HomeItem> out = new ArrayList<>();
        Set<String> installedSet = new HashSet<>();
        if (installed != null) for (String pkg : installed) if (pkg != null) installedSet.add(pkg);
        Set<String> hiddenSet = hidden == null ? new HashSet<>() : hidden;
        Set<String> keys = new HashSet<>();
        if (items != null) {
            for (HomeItem item : items) {
                if (item == null) continue;
                if (!keys.add(item.key())) continue;
                if (item.kind == HomeItem.APP) {
                    if (!installedSet.contains(item.pkg)
                            || hiddenSet.contains(item.pkg)
                            || Folders.folderOf(folders, item.pkg) != null) keys.remove(item.key());
                    else out.add(item);
                } else if (item.kind == HomeItem.FOLDER) {
                    if (hasVisibleMember(folders, item.folderId, installedSet, hiddenSet))
                        out.add(item);
                    else keys.remove(item.key());
                }
            }
        }
        ArrayList<String> candidates = new ArrayList<>();
        Set<String> seenCandidates = new HashSet<>();
        if (order != null)
            for (String pkg : order)
                if (Folders.validPkg(pkg) && seenCandidates.add(pkg)) candidates.add(pkg);
        if (installed != null)
            for (String pkg : installed)
                if (Folders.validPkg(pkg) && seenCandidates.add(pkg)) candidates.add(pkg);
        for (String pkg : candidates) {
            if (!installedSet.contains(pkg) || hiddenSet.contains(pkg)) continue;
            if (Folders.folderOf(folders, pkg) != null) continue;
            HomeItem item = HomeItem.app(pkg);
            if (keys.add(item.key())) out.add(item);
        }
        return out;
    }

    private static boolean hasVisibleMember(
            List<Folders.Folder> folders,
            String folderId,
            Set<String> installed,
            Set<String> hidden) {
        Folders.Folder folder = Folders.find(folders, folderId);
        if (folder == null) return false;
        for (String pkg : folder.pkgs)
            if (installed.contains(pkg) && !hidden.contains(pkg)) return true;
        return false;
    }

    /**
     * Moves the item with {@code movingKey} over {@code targetKey}, like {@link AppList#moveOver}.
     */
    static ArrayList<HomeItem> moveOver(
            List<HomeItem> items, String movingKey, String targetKey, boolean forward) {
        ArrayList<HomeItem> out = new ArrayList<>();
        if (items == null) return out;
        out.addAll(items);
        if (movingKey == null || targetKey == null || movingKey.equals(targetKey)) return out;
        int moving = indexOfKey(out, movingKey);
        int target = indexOfKey(out, targetKey);
        if (moving < 0 || target < 0) return out;
        HomeItem item = out.remove(moving);
        int at = indexOfKey(out, targetKey);
        out.add(forward ? at + 1 : at, item);
        return out;
    }

    private static int indexOfKey(List<HomeItem> items, String key) {
        for (int i = 0; i < items.size(); i++) {
            HomeItem item = items.get(i);
            if (item != null && key.equals(item.key())) return i;
        }
        return -1;
    }

    static ArrayList<HomeItem> removeApp(List<HomeItem> items, String pkg) {
        ArrayList<HomeItem> out = new ArrayList<>();
        if (items == null) return out;
        String key = pkg == null ? null : "a:" + pkg;
        for (HomeItem item : items) if (item != null && !item.key().equals(key)) out.add(item);
        return out;
    }

    /** Appends a folder item if absent; an invalid id or existing folder returns a copy. */
    static ArrayList<HomeItem> ensureFolder(List<HomeItem> items, String folderId) {
        ArrayList<HomeItem> out = new ArrayList<>();
        if (items != null) out.addAll(items);
        if (!Folders.validId(folderId)) return out;
        HomeItem folder = HomeItem.folder(folderId);
        if (out.contains(folder)) return out;
        out.add(folder);
        return out;
    }

    static ArrayList<HomeItem> removeFolder(List<HomeItem> items, String folderId) {
        ArrayList<HomeItem> out = new ArrayList<>();
        if (items == null) return out;
        HomeItem folder = Folders.validId(folderId) ? HomeItem.folder(folderId) : null;
        for (HomeItem item : items) if (item != null && !item.equals(folder)) out.add(item);
        return out;
    }

    /**
     * Removes the folder item and places its non-hidden member apps at the same position, in {@code
     * memberPkgs} order, skipping hidden, invalid and duplicate apps. If the folder is not in the
     * list the items are returned as a copy.
     */
    static ArrayList<HomeItem> replaceFolderWithApps(
            List<HomeItem> items, String folderId, List<String> memberPkgs, Set<String> hidden) {
        ArrayList<HomeItem> out = new ArrayList<>();
        if (items == null) return out;
        if (!Folders.validId(folderId)) {
            out.addAll(items);
            return out;
        }
        HomeItem folder = HomeItem.folder(folderId);
        if (!items.contains(folder)) {
            out.addAll(items);
            return out;
        }
        Set<String> hiddenSet = hidden == null ? new HashSet<>() : hidden;
        Set<String> present = new HashSet<>();
        for (HomeItem item : items)
            if (item != null && !folder.equals(item)) present.add(item.key());
        boolean placed = false;
        for (HomeItem item : items) {
            if (item == null) continue;
            if (!folder.equals(item)) {
                out.add(item);
                continue;
            }
            if (placed) continue;
            placed = true;
            if (memberPkgs != null) {
                for (String pkg : memberPkgs) {
                    if (!Folders.validPkg(pkg) || hiddenSet.contains(pkg)) continue;
                    HomeItem app = HomeItem.app(pkg);
                    if (present.add(app.key())) out.add(app);
                }
            }
        }
        return out;
    }
}
