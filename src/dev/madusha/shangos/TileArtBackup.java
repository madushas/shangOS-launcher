package dev.madusha.shangos;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * Pure file mapping between the per-profile tile-art store ({@code tile_art/<profileId>/}) and
 * backup format v1, whose archive entries stay flat ({@code tile_art/<hash>.img}).
 *
 * <p>Export reads only the active profile's files (falling back to an unmigrated 0.9.x shared file).
 * Restore stages the archive under the backup's active profile and merges every other live profile
 * directory into the stage, because {@link RestoreTxn} swaps the whole tile-art tree: without the
 * merge a restore of one profile would delete the others' pictures. Symlinks and paths outside the
 * tile-art root are ignored.
 */
final class TileArtBackup {
    private TileArtBackup() {}

    /**
     * The stored file for one archive entry name: the active profile's copy, else an unmigrated
     * shared 0.9.x file, else null. The caller still checks containment of the returned file.
     */
    static File fileFor(File tileRoot, String profile, String name) {
        if (tileRoot == null || name == null) return null;
        File dir = TileArtFiles.profileDir(tileRoot, profile);
        File file = dir == null ? null : new File(dir, name);
        if (file != null && file.isFile()) return file;
        File legacy = new File(tileRoot, name);
        return legacy.isFile() ? legacy : null;
    }

    /**
     * Copies live tile state into a staged restore tree before the whole-tree swap: every profile
     * directory except {@code owner} is preserved, and unmigrated shared files are attributed to
     * {@code current} unless that is the profile being restored (whose tree the backup replaces).
     */
    static void mergeIntoStage(File base, File stage, String owner, String current)
            throws IOException {
        File live = new File(base, TileArtFiles.DIR);
        if (!live.isDirectory() || !TileArtFiles.isInside(base, live)) return;
        File stagedTiles = new File(stage, TileArtFiles.DIR);
        if (!stagedTiles.isDirectory() && !stagedTiles.mkdirs() && !stagedTiles.isDirectory())
            throw new IOException("could not stage tiles");
        if (!TileArtFiles.isInside(stage, stagedTiles)) throw new IOException("unsafe stage");
        File[] entries = live.listFiles();
        if (entries == null) throw new IOException("could not list tiles");
        // Profile directories first, so a legacy shared file placed in one cannot make the
        // directory itself look present and skip its pictures.
        for (File entry : entries) {
            if (entry == null || !entry.isDirectory() || !TileArtFiles.isInside(live, entry))
                continue;
            try {
                if (Files.isSymbolicLink(entry.toPath())) continue;
            } catch (RuntimeException e) {
                continue;
            }
            String name = entry.getName();
            if (!Profiles.validId(name) || name.equals(owner)) continue;
            File target = TileArtFiles.profileDir(stagedTiles, name);
            if (target == null || target.exists()) continue;
            RestoreTxn.copyDir(entry, target);
        }
        for (File entry : entries) {
            if (entry == null
                    || !entry.isFile()
                    || !TileArtFiles.validFileName(entry.getName())
                    || !TileArtFiles.isInside(live, entry)) continue;
            try {
                if (Files.isSymbolicLink(entry.toPath())) continue;
            } catch (RuntimeException e) {
                continue;
            }
            if (current == null || current.equals(owner)) continue;
            File dir = TileArtFiles.profileDir(stagedTiles, current);
            if (dir == null) continue;
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) continue;
            File target = new File(dir, entry.getName());
            if (target.exists() || !TileArtFiles.isInside(dir, target)) continue;
            RestoreTxn.copyFile(entry, target);
        }
    }
}
