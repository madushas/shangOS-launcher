package dev.madusha.shangos;

import java.util.Objects;

/**
 * One top-level item on Home: an app or a folder. Immutable, pure Java; the key is stable for saved
 * layout, focus and tests.
 */
final class HomeItem {
    static final int APP = 0, FOLDER = 1;

    final int kind;
    final String pkg;
    final String folderId;

    private HomeItem(int kind, String pkg, String folderId) {
        this.kind = kind;
        this.pkg = pkg;
        this.folderId = folderId;
    }

    static HomeItem app(String pkg) {
        if (pkg == null || pkg.trim().isEmpty())
            throw new IllegalArgumentException("empty package name");
        return new HomeItem(APP, pkg, null);
    }

    static HomeItem folder(String folderId) {
        if (!Folders.validId(folderId)) throw new IllegalArgumentException("invalid folder id");
        return new HomeItem(FOLDER, null, folderId);
    }

    /** {@code "a:" + pkg} for an app, {@code "f:" + folderId} for a folder. */
    String key() {
        return kind == APP ? "a:" + pkg : "f:" + folderId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof HomeItem)) return false;
        HomeItem other = (HomeItem) o;
        if (kind != other.kind) return false;
        return Objects.equals(pkg, other.pkg) && Objects.equals(folderId, other.folderId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, pkg, folderId);
    }

    @Override
    public String toString() {
        return key();
    }
}
