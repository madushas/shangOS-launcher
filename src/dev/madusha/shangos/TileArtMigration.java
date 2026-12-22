package dev.madusha.shangos;

import android.content.Context;

import androidx.annotation.WorkerThread;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * One-time migration of 0.9.x shared tile art ({@code tile_art/<hash>.img}) into a profile's
 * directory, so existing pictures survive the upgrade to per-profile storage.
 *
 * <p>Moves are atomic where the filesystem allows it and never overwrite a profile's newer file:
 * when the profile already has art for that package the legacy copy is removed, and any failure
 * leaves the legacy file untouched for a later retry. Symlinks, unsafe names and paths outside the
 * tile-art root are ignored.
 */
final class TileArtMigration {
    private TileArtMigration() {}

    @WorkerThread
    static void migrate(Context app, String profile) {
        if (app == null) return;
        File root = new File(app.getFilesDir(), TileArtFiles.DIR);
        File dir = TileArtFiles.profileDir(root, profile);
        if (dir == null || !root.isDirectory()) return;
        File[] files = root.listFiles();
        if (files == null) return;
        boolean made = false;
        for (File file : files) {
            if (file == null
                    || !file.isFile()
                    || !TileArtFiles.validFileName(file.getName())
                    || !TileArtFiles.isInside(root, file)) continue;
            try {
                if (Files.isSymbolicLink(file.toPath())) continue;
            } catch (RuntimeException e) {
                continue;
            }
            if (!made) {
                if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) return;
                made = true;
            }
            File target = new File(dir, file.getName());
            if (!TileArtFiles.isInside(dir, target)) continue;
            if (target.isFile()) {
                // The profile already has art for this package: the legacy copy is superseded.
                //noinspection ResultOfMethodCallIgnored
                file.delete();
                continue;
            }
            if (target.exists()) continue;
            try {
                try {
                    Files.move(file.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(file.toPath(), target.toPath());
                }
            } catch (IOException | RuntimeException e) {
                // Leave the legacy file in place; a later warm/prune/import retries safely.
            }
        }
    }
}
