package dev.madusha.shangos;

import java.util.ArrayList;

/** The installed, non-hidden members of one folder, in folder order, for the folder panel. */
final class FolderGridSource implements GridSource {
    private final Prefs prefs;
    private final AppRepo repo;
    private final Words words;
    private final String folderId;

    FolderGridSource(Prefs prefs, AppRepo repo, Words words, String folderId) {
        this.prefs = prefs;
        this.words = words;
        this.repo = repo;
        this.folderId = folderId;
    }

    @Override
    public ArrayList<GridItem> items() {
        return HomeData.folderItems(prefs, repo, folderId);
    }

    @Override
    public boolean loaded() {
        return repo.loaded();
    }

    @Override
    public String emptyMessage() {
        return words.stringName("folder_empty");
    }

    @Override
    public boolean reorderable() {
        return false;
    }

    @Override
    public void moveOver(String key, String overKey, boolean after) {}

    @Override
    public String place() {
        return FOLDER;
    }

    @Override
    public String folderId() {
        return folderId;
    }
}
