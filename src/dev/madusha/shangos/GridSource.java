package dev.madusha.shangos;

import java.util.ArrayList;

/**
 * What an {@link AppGrid} shows and how its order is saved. Apps and the all apps panel use {@link
 * AppsGridSource}; Home uses {@link HomeGridSource} for its mixed app/folder list; the folder panel
 * uses {@link FolderGridSource}. The place tells the app menu whether an item is on Home, in the
 * Apps list, or inside a folder.
 */
interface GridSource {
    String HOME = "home", APPS = "apps", FOLDER = "folder";

    /** The items to show now, in order. */
    ArrayList<GridItem> items();

    /** True once the installed app list is known (until then the grid shows the skeleton). */
    boolean loaded();

    /** What to show when there are no items. */
    String emptyMessage();

    /** True when holding OK can rearrange the items. */
    boolean reorderable();

    /** Saves a grab-and-move: {@code key} ended just before/after {@code overKey}. */
    void moveOver(String key, String overKey, boolean after);

    /** Home, Apps or a folder panel. */
    String place();

    /** The folder open in a folder panel, else null. */
    String folderId();
}
