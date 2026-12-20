package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Pure edits to the saved Home layout and folders: moving an app into or out of a folder, creating
 * and deleting folders, hiding an app and moving a top-level item to the front. Every method
 * returns new lists; its inputs are never changed.
 */
final class HomeEdits {
    private HomeEdits() {}

    static final class Result {
        final ArrayList<Folders.Folder> folders;
        final ArrayList<HomeItem> items;
        final String focusKey;
        final boolean folderFull, invalidName;

        Result(
                List<Folders.Folder> folders,
                List<HomeItem> items,
                String focusKey,
                boolean folderFull,
                boolean invalidName) {
            this.folders = copyFolders(folders);
            this.items = copyItems(items);
            this.focusKey = focusKey;
            this.folderFull = folderFull;
            this.invalidName = invalidName;
        }
    }

    /** The saved {@code a:}/{@code f:} token for a grid key (app package or {@code f:id}). */
    static String layoutKey(String gridKey) {
        if (gridKey == null) return null;
        return gridKey.startsWith("f:") ? gridKey : "a:" + gridKey;
    }

    /** The grid key for a saved Home item: the package for an app, {@code f:id} for a folder. */
    static String gridKey(HomeItem item) {
        if (item == null) return null;
        return item.kind == HomeItem.FOLDER
                ? item.folderId == null ? null : "f:" + item.folderId
                : item.pkg;
    }

    /**
     * The first unused {@code f1}..{@code f16} id, or null when {@link Folders#MAX_FOLDERS} is
     * reached.
     */
    static String nextFolderId(List<Folders.Folder> folders) {
        if (folders != null && folders.size() >= Folders.MAX_FOLDERS) return null;
        for (int n = 1; n <= Folders.MAX_FOLDERS; n++) {
            String id = "f" + n;
            if (Folders.find(folders, id) == null) return id;
        }
        return null;
    }

    /**
     * Puts {@code pkg} in an existing folder ({@code targetFolderId}) or a new folder named {@code
     * newName}. An app leaving its only folder deletes that empty folder. If the target folder is
     * absent from the layout it takes the app's top-level position, else it is appended; the app's
     * top-level token is removed. {@code focusKey} is the target folder's grid key.
     */
    static Result moveToFolder(
            List<Folders.Folder> folders,
            List<HomeItem> items,
            String pkg,
            String targetFolderId,
            String newName) {
        return moveToFolder(folders, items, pkg, targetFolderId, newName, true);
    }

    /**
     * As {@link #moveToFolder(List, List, String, String, String)}. {@code placeAtAppPosition}
     * controls a newly created folder only: false (from the Apps tab or all apps panel) appends it
     * at Home's end even when the app has a top-level token. An existing folder always takes the
     * app's top-level position when its token exists in {@code items}, else it is appended.
     */
    static Result moveToFolder(
            List<Folders.Folder> folders,
            List<HomeItem> items,
            String pkg,
            String targetFolderId,
            String newName,
            boolean placeAtAppPosition) {
        ArrayList<Folders.Folder> fs = copyFolders(folders);
        ArrayList<HomeItem> list = copyItems(items);
        if (!Folders.validPkg(pkg)) return new Result(fs, list, null, false, false);
        String oldId = Folders.folderOf(fs, pkg);
        String targetId = targetFolderId;
        if (targetId == null) {
            String id = nextFolderId(fs);
            if (id == null) return new Result(fs, list, null, true, false);
            String cleaned = Folders.cleanName(newName);
            if (cleaned == null) return new Result(fs, list, null, false, true);
            fs = Folders.withFolder(fs, id, cleaned, pkg);
            targetId = id;
        } else {
            if (!Folders.validId(targetId) || Folders.find(fs, targetId) == null)
                return new Result(fs, list, null, false, false);
            fs = Folders.addApp(fs, targetId, pkg);
        }
        boolean oldDeleted = false;
        if (oldId != null && !oldId.equals(targetId)) {
            Folders.Folder old = Folders.find(fs, oldId);
            if (old != null && old.pkgs.isEmpty()) {
                fs = Folders.delete(fs, oldId);
                oldDeleted = true;
            }
        }
        HomeItem app = HomeItem.app(pkg);
        int appAt = indexOfKey(list, app.key());
        if (appAt >= 0) list.remove(appAt);
        if (oldDeleted) list = HomeLayout.removeFolder(list, oldId);
        HomeItem target = HomeItem.folder(targetId);
        if (!list.contains(target)) {
            boolean placeAtApp = targetFolderId != null || placeAtAppPosition;
            int at = placeAtApp && appAt >= 0 ? Math.min(appAt, list.size()) : list.size();
            list.add(at, target);
        }
        return new Result(fs, list, GridItem.folderKey(targetId), false, false);
    }

    /**
     * Takes {@code pkg} out of its folder. If the folder becomes empty it is deleted; the app gets
     * a top-level item at the folder's old position (or just after the folder when it remains).
     */
    static Result removeFromFolder(List<Folders.Folder> folders, List<HomeItem> items, String pkg) {
        ArrayList<Folders.Folder> fs = copyFolders(folders);
        ArrayList<HomeItem> list = copyItems(items);
        if (!Folders.validPkg(pkg)) return new Result(fs, list, null, false, false);
        String oldId = Folders.folderOf(fs, pkg);
        HomeItem app = HomeItem.app(pkg);
        if (oldId == null) {
            if (!list.contains(app)) list.add(app);
            return new Result(fs, list, pkg, false, false);
        }
        int folderAt = indexOfKey(list, HomeItem.folder(oldId).key());
        fs = Folders.removeApp(fs, pkg);
        Folders.Folder old = Folders.find(fs, oldId);
        boolean empty = old == null || old.pkgs.isEmpty();
        if (empty) {
            fs = Folders.delete(fs, oldId);
            list = HomeLayout.removeFolder(list, oldId);
        }
        if (!list.contains(app)) {
            int at;
            if (empty) {
                at = folderAt >= 0 ? Math.min(folderAt, list.size()) : list.size();
            } else {
                int folderStill = indexOfKey(list, HomeItem.folder(oldId).key());
                at = folderStill >= 0 ? folderStill + 1 : list.size();
            }
            list.add(at, app);
        }
        return new Result(fs, list, pkg, false, false);
    }

    /**
     * Deletes a folder and returns its installed, non-hidden member apps to Home at the folder's
     * position, in member order, via {@link HomeLayout#replaceFolderWithApps}. {@code focusKey} is
     * the item now at that position (or the nearest/first remaining item), or null when empty.
     */
    static Result deleteFolder(
            List<Folders.Folder> folders,
            List<HomeItem> items,
            String folderId,
            Set<String> hidden,
            Collection<String> installed) {
        ArrayList<Folders.Folder> fs = copyFolders(folders);
        ArrayList<HomeItem> list = copyItems(items);
        Folders.Folder folder = Folders.find(fs, folderId);
        if (folder == null) return new Result(fs, list, null, false, false);
        int at = indexOfKey(list, HomeItem.folder(folderId).key());
        ArrayList<String> members = new ArrayList<>();
        for (String pkg : folder.pkgs) {
            if (installed != null && !installed.contains(pkg)) continue;
            if (!members.contains(pkg)) members.add(pkg);
        }
        ArrayList<HomeItem> next =
                HomeLayout.replaceFolderWithApps(list, folderId, members, hidden);
        fs = Folders.delete(fs, folderId);
        String focus = null;
        if (!next.isEmpty()) {
            int target = at >= 0 ? at : 0;
            target = Math.max(0, Math.min(target, next.size() - 1));
            focus = gridKey(next.get(target));
        }
        return new Result(fs, next, focus, false, false);
    }

    /** Moves the top-level app or folder with grid key {@code itemKey} to the front. */
    static ArrayList<HomeItem> moveFirst(List<HomeItem> items, String itemKey) {
        ArrayList<HomeItem> out = copyItems(items);
        int at = indexOfKey(out, layoutKey(itemKey));
        if (at > 0) {
            HomeItem item = out.remove(at);
            out.add(0, item);
        }
        return out;
    }

    /**
     * Hides {@code pkg}: removes its folder membership, deletes the folder if it becomes empty
     * (with its layout token), and removes any top-level app token.
     */
    static Result hideApp(List<Folders.Folder> folders, List<HomeItem> items, String pkg) {
        ArrayList<Folders.Folder> fs = copyFolders(folders);
        ArrayList<HomeItem> list = copyItems(items);
        if (!Folders.validPkg(pkg)) return new Result(fs, list, null, false, false);
        String oldId = Folders.folderOf(fs, pkg);
        if (oldId != null) {
            fs = Folders.removeApp(fs, pkg);
            Folders.Folder old = Folders.find(fs, oldId);
            if (old == null || old.pkgs.isEmpty()) {
                fs = Folders.delete(fs, oldId);
                list = HomeLayout.removeFolder(list, oldId);
            }
        }
        list = HomeLayout.removeApp(list, pkg);
        return new Result(fs, list, pkg, false, false);
    }

    /** Shows {@code pkg} on Home again: strips any stale folder membership first. */
    static Result showApp(List<Folders.Folder> folders, List<HomeItem> items, String pkg) {
        ArrayList<Folders.Folder> fs = copyFolders(folders);
        ArrayList<HomeItem> list = copyItems(items);
        if (!Folders.validPkg(pkg)) return new Result(fs, list, null, false, false);
        String oldId = Folders.folderOf(fs, pkg);
        if (oldId != null) {
            fs = Folders.removeApp(fs, pkg);
            Folders.Folder old = Folders.find(fs, oldId);
            if (old == null || old.pkgs.isEmpty()) {
                fs = Folders.delete(fs, oldId);
                list = HomeLayout.removeFolder(list, oldId);
            }
        }
        return new Result(fs, list, pkg, false, false);
    }

    private static int indexOfKey(List<HomeItem> items, String key) {
        if (items == null || key == null) return -1;
        for (int i = 0; i < items.size(); i++) {
            HomeItem item = items.get(i);
            if (item != null && key.equals(item.key())) return i;
        }
        return -1;
    }

    private static ArrayList<Folders.Folder> copyFolders(List<Folders.Folder> folders) {
        ArrayList<Folders.Folder> out = new ArrayList<>();
        if (folders != null) {
            for (Folders.Folder f : folders) {
                if (f != null) out.add(new Folders.Folder(f.id, f.name, f.pkgs));
            }
        }
        return out;
    }

    private static ArrayList<HomeItem> copyItems(List<HomeItem> items) {
        ArrayList<HomeItem> out = new ArrayList<>();
        if (items != null) for (HomeItem item : items) if (item != null) out.add(item);
        return out;
    }
}
