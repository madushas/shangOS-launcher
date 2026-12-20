package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.List;

/**
 * One item in a tile grid: an app or a folder. Pure data, no Android views: app keys are the
 * package name, folder keys are {@code "f:" + id}. The label is the name the user sees (a custom
 * app name or the folder's name).
 */
final class GridItem {
    final String key, label;
    final App app;
    final Folders.Folder folder;
    final ArrayList<App> members;

    private GridItem(String key, String label, App app, Folders.Folder folder, List<App> members) {
        this.key = key;
        this.label = label == null ? "" : label;
        this.app = app;
        this.folder = folder;
        ArrayList<App> copy = new ArrayList<>();
        if (members != null) {
            for (App member : members) if (member != null) copy.add(member);
        }
        this.members = copy;
    }

    static GridItem app(App app, String label) {
        return new GridItem(app.pkg, label == null ? app.label : label, app, null, null);
    }

    static GridItem folder(Folders.Folder folder, List<App> members) {
        return new GridItem(folderKey(folder.id), folder.name, null, folder, members);
    }

    static String folderKey(String folderId) {
        return "f:" + folderId;
    }

    boolean isFolder() {
        return folder != null;
    }
}
