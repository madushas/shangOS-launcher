package dev.madusha.shangos;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The file work behind backup and restore, always off the main thread. Exports write the validated
 * ZIP to a private temp file and copy it to the SAF document the user chose. Restores copy the
 * chosen document to a private temp file with a streaming 10 MB cap, validate and stage everything
 * in a private directory, and only then (after confirmation) swap assets transactionally and apply
 * the validated settings in one SharedPreferences edit. Any failure before that swap leaves the
 * live settings and assets untouched.
 */
final class BackupIo {
    private BackupIo() {}

    interface ExportCallback {
        void done(boolean ok, String message);
    }

    interface PrepareCallback {
        void done(Staged staged, String message);
    }

    interface ApplyCallback {
        void done(boolean ok, String message);
    }

    /** Validated, staged restore waiting for the user's confirmation. */
    static final class Staged {
        final File dir;
        final Map<String, Object> settings;
        final boolean hasPhoto;
        final int tileArtCount;

        Staged(File dir, Map<String, Object> settings, boolean hasPhoto, int tileArtCount) {
            this.dir = dir;
            this.settings = settings;
            this.hasPhoto = hasPhoto;
            this.tileArtCount = tileArtCount;
        }
    }

    private static final String TEMP = "backup.tmp";
    private static final String STAGE = "backup_stage";
    private static final String ROLLBACK = "backup_old";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final ExecutorService IO =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread t = new Thread(r, "shangOS backup");
                        t.setDaemon(true);
                        t.setPriority(Thread.MIN_PRIORITY + 1);
                        return t;
                    });

    private static void post(Runnable action) {
        MAIN.post(action);
    }

    /** Writes a backup of the whitelisted settings and valid assets to the SAF document {@code uri}. */
    static void export(
            Context context,
            Uri uri,
            Prefs prefs,
            Collection<String> installed,
            String appVersion,
            ExportCallback callback) {
        final Context app = context.getApplicationContext();
        final ArrayList<String> packages = new ArrayList<>();
        if (installed != null) packages.addAll(installed);
        try {
            IO.execute(
                    () -> {
                        String message = null;
                        try {
                            message = exportNow(app, uri, prefs, packages, appVersion);
                        } catch (RuntimeException | OutOfMemoryError e) {
                            Dbg.d("backup", "export failed: " + e.getClass().getSimpleName());
                            message = "Could not back up your settings. Nothing was changed.";
                        }
                        final String error = message;
                        post(() -> callback.done(error == null, error));
                    });
        } catch (RuntimeException e) {
            Dbg.d("backup", "export start failed: " + e.getClass().getSimpleName());
            callback.done(false, "Could not start the backup.");
        }
    }

    /** Copies the SAF document to private temp with the 10 MB cap, validates and stages it. */
    static void prepareRestore(Context context, Uri uri, PrepareCallback callback) {
        final Context app = context.getApplicationContext();
        try {
            IO.execute(
                    () -> {
                        Staged staged = null;
                        String error = null;
                        try {
                            staged = prepareNow(app, uri);
                        } catch (BackupFormat.Invalid e) {
                            error = e.getMessage();
                        } catch (IOException e) {
                            Dbg.d("backup", "restore read failed: " + e.getClass().getSimpleName());
                            error = "Could not read the backup file. It may be damaged or incomplete.";
                        } catch (RuntimeException | OutOfMemoryError e) {
                            Dbg.d(
                                    "backup",
                                    "restore prepare failed: " + e.getClass().getSimpleName());
                            error = "Could not read the backup file.";
                        }
                        final Staged result = staged;
                        final String message = error;
                        post(() -> callback.done(result, message));
                    });
        } catch (RuntimeException e) {
            callback.done(null, "Could not start the restore.");
        }
    }

    /** Applies a previously staged restore after the user confirmed it, transactionally. */
    static void applyRestore(
            Context context,
            Prefs prefs,
            Staged staged,
            Collection<String> installed,
            ApplyCallback callback) {
        final Context app = context.getApplicationContext();
        final ArrayList<String> packages = new ArrayList<>();
        if (installed != null) packages.addAll(installed);
        try {
            IO.execute(
                    () -> {
                        String error = null;
                        try {
                            error = applyNow(app, prefs, staged, packages);
                        } catch (RuntimeException | IOException | OutOfMemoryError e) {
                            Dbg.d("backup", "restore apply failed: " + e.getClass().getSimpleName());
                            error = "Could not restore the backup. Your settings were left unchanged.";
                        }
                        final String message = error;
                        post(() -> callback.done(message == null, message));
                    });
        } catch (RuntimeException e) {
            callback.done(false, "Could not start the restore.");
        }
    }

    /** Deletes a staged restore the user cancelled (off the main thread). */
    static void discard(Context context, Staged staged) {
        if (context == null || staged == null || staged.dir == null) return;
        final File dir = staged.dir;
        try {
            IO.execute(() -> deleteTree(dir));
        } catch (RuntimeException ignored) {
        }
    }

    // ---- export ----

    private static String exportNow(
            Context app, Uri uri, Prefs prefs, Collection<String> installed, String appVersion) {
        File base = app.getFilesDir();
        File temp = new File(base, TEMP);
        cleanWork(base);
        try {
            Map<String, Object> settings = BackupFormat.collect(prefs.backupMap());
            File photoFile = PhotoStore.file(app);
            boolean hasPhoto =
                    prefs.hasPhoto()
                            && photoFile.isFile()
                            && TileArtFiles.isInside(base, photoFile);
            byte[] photo = null;
            if (hasPhoto) {
                long cap = Math.min(BackupFormat.MAX_PHOTO_BYTES, BackupFormat.MAX_ARCHIVE_BYTES);
                if (photoFile.length() <= 0 || photoFile.length() > cap)
                    return "The photo is too large for a backup (10 MB maximum).";
                photo = readFile(photoFile, cap);
                if (photo == null || photo.length == 0)
                    return "Could not read the photo to back it up.";
            }
            if (photo != null) settings.put("photo", Boolean.TRUE);
            else settings.remove("photo");

            TreeMap<String, byte[]> tileArt = new TreeMap<>();
            HashSet<String> expected = new HashSet<>();
            for (String pkg : installed) {
                String name = TileArtFiles.fileName(pkg);
                if (name != null && BackupFormat.validTileArtFileName(name)) expected.add(name);
            }
            long rawBytes = photo == null ? 0 : photo.length;
            File tileDir = new File(base, TileArtFiles.DIR);
            if (!expected.isEmpty() && tileDir.isDirectory() && TileArtFiles.isInside(base, tileDir)) {
                for (String name : expected) {
                    File file = new File(tileDir, name);
                    if (!file.isFile()) continue;
                    if (!TileArtFiles.isInside(tileDir, file))
                        return "Could not back up your tile pictures.";
                    long length = file.length();
                    if (length <= 0 || length > BackupFormat.MAX_TILE_ART_BYTES)
                        return "A tile picture is too large to back up.";
                    if (length > BackupFormat.MAX_ARCHIVE_BYTES - rawBytes)
                        return "The backup is too large (10 MB maximum).";
                    rawBytes += length;
                    byte[] data = readFile(file, BackupFormat.MAX_TILE_ART_BYTES);
                    if (data == null || data.length == 0)
                        return "Could not read a tile picture to back it up.";
                    tileArt.put(BackupFormat.TILE_ENTRY_PREFIX + name, data);
                }
            }

            String settingsText = BackupFormat.encodeSettings(settings);
            ArrayList<String> assets = new ArrayList<>();
            if (photo != null) assets.add(BackupFormat.PHOTO);
            assets.addAll(tileArt.keySet());
            BackupFormat.Manifest manifest =
                    BackupFormat.manifest(
                            appVersion == null ? "" : appVersion, Prefs.SCHEMA, assets);
            try (OutputStream out = new BufferedOutputStream(new FileOutputStream(temp))) {
                BackupFormat.writeArchive(out, manifest, settingsText, photo, tileArt);
            } catch (BackupFormat.Invalid e) {
                return e.getMessage();
            }
            if (!temp.isFile() || temp.length() <= 0 || temp.length() > BackupFormat.MAX_ARCHIVE_BYTES)
                return "The backup is too large.";
            try (InputStream in = new BufferedInputStream(new FileInputStream(temp));
                    OutputStream out = app.getContentResolver().openOutputStream(uri)) {
                if (out == null) return "This TV could not open the file for writing.";
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) if (n > 0) out.write(buffer, 0, n);
                out.flush();
            }
            return null;
        } catch (BackupFormat.Invalid e) {
            return e.getMessage();
        } catch (IOException e) {
            Dbg.d("backup", "export io failed: " + e.getClass().getSimpleName());
            return "Could not write the backup file. Check the storage and try again.";
        } finally {
            deleteTree(temp);
        }
    }

    // ---- restore validate and stage ----

    private static Staged prepareNow(Context app, Uri uri) throws IOException, BackupFormat.Invalid {
        File base = app.getFilesDir();
        File temp = new File(base, TEMP);
        File stage = new File(base, STAGE);
        cleanWork(base);
        boolean ok = false;
        try {
            try (InputStream in = app.getContentResolver().openInputStream(uri);
                    OutputStream out = new BufferedOutputStream(new FileOutputStream(temp))) {
                if (in == null)
                    throw new BackupFormat.Invalid("Could not open the backup file.");
                BackupFormat.copyCapped(in, out, BackupFormat.MAX_ARCHIVE_BYTES);
                out.flush();
            }
            BackupFormat.Archive archive;
            try (InputStream in = new BufferedInputStream(new FileInputStream(temp))) {
                archive = BackupFormat.readArchive(in);
            }
            if (archive.manifest.schema > Prefs.SCHEMA)
                throw new BackupFormat.Invalid(BackupFormat.ERROR_NEWER, true);
            if (archive.photo != null) validatePhoto(archive.photo);
            for (Map.Entry<String, byte[]> e : archive.tileArt.entrySet())
                validateTileArt(e.getValue());

            if (!stage.mkdirs() && !stage.isDirectory()) throw new IOException("stage failed");
            if (!TileArtFiles.isInside(base, stage)) throw new IOException("unsafe stage");
            if (archive.photo != null)
                writeStaged(new File(stage, BackupFormat.PHOTO), archive.photo);
            if (!archive.tileArt.isEmpty()) {
                File stagedTiles = new File(stage, TileArtFiles.DIR);
                if (!stagedTiles.mkdirs() && !stagedTiles.isDirectory())
                    throw new IOException("stage tiles failed");
                if (!TileArtFiles.isInside(stage, stagedTiles))
                    throw new IOException("unsafe stage");
                for (Map.Entry<String, byte[]> e : archive.tileArt.entrySet()) {
                    String fileName =
                            e.getKey().substring(BackupFormat.TILE_ENTRY_PREFIX.length());
                    if (!BackupFormat.validTileArtFileName(fileName))
                        throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
                    File target = new File(stagedTiles, fileName);
                    if (!TileArtFiles.isInside(stagedTiles, target))
                        throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
                    writeStaged(target, e.getValue());
                }
            }
            Staged staged =
                    new Staged(stage, archive.settings, archive.photo != null, archive.tileArt.size());
            ok = true;
            return staged;
        } finally {
            deleteTree(temp);
            if (!ok) deleteTree(stage);
        }
    }

    private static void validatePhoto(byte[] data) throws BackupFormat.Invalid {
        if (data == null
                || data.length == 0
                || data.length > BackupFormat.MAX_PHOTO_BYTES)
            throw new BackupFormat.Invalid("The backup's photo is not a valid picture.");
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (bounds.outWidth <= 0
                    || bounds.outHeight <= 0
                    || (long) bounds.outWidth * bounds.outHeight > Images.MAX_PIXELS)
                throw new BackupFormat.Invalid("The backup's photo is not a valid picture.");
        } catch (RuntimeException e) {
            throw new BackupFormat.Invalid("The backup's photo is not a valid picture.");
        }
    }

    private static void validateTileArt(byte[] data) throws BackupFormat.Invalid {
        if (data == null || data.length == 0 || data.length > BackupFormat.MAX_TILE_ART_BYTES)
            throw new BackupFormat.Invalid("A tile picture in this backup is not a valid picture.");
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (!TileArtFiles.validBounds(bounds.outWidth, bounds.outHeight)
                    || (long) bounds.outWidth * bounds.outHeight > Images.MAX_PIXELS)
                throw new BackupFormat.Invalid(
                        "A tile picture in this backup is not a valid picture.");
        } catch (RuntimeException e) {
            throw new BackupFormat.Invalid("A tile picture in this backup is not a valid picture.");
        }
    }

    private static void writeStaged(File target, byte[] data) throws IOException {
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(target))) {
            out.write(data);
        }
    }

    // ---- restore apply ----

    private static String applyNow(
            Context app, Prefs prefs, Staged staged, Collection<String> installed)
            throws IOException {
        if (staged == null || staged.dir == null)
            return "The backup is no longer available. Choose it again.";
        File base = app.getFilesDir();
        File stage = staged.dir;
        if (!stage.isDirectory() || !TileArtFiles.isInside(base, stage))
            return "The backup is no longer available. Choose it again.";
        File livePhoto = PhotoStore.file(app);
        File liveTile = new File(base, TileArtFiles.DIR);
        if ((livePhoto.exists() && !TileArtFiles.isInside(base, livePhoto))
                || (liveTile.exists() && !TileArtFiles.isInside(base, liveTile)))
            return "Could not restore the backup. Your settings were left unchanged.";

        File rollback = new File(base, ROLLBACK);
        deleteTree(rollback);
        if (!rollback.mkdirs() && !rollback.isDirectory())
            return "Could not restore the backup. Your settings were left unchanged.";
        boolean tileMoved = false, photoMoved = false, newTile = false, newPhoto = false;
        try {
            if (liveTile.exists()) {
                move(liveTile, new File(rollback, TileArtFiles.DIR));
                tileMoved = true;
            }
            if (livePhoto.exists()) {
                move(livePhoto, new File(rollback, BackupFormat.PHOTO));
                photoMoved = true;
            }
            File stagedTiles = new File(stage, TileArtFiles.DIR);
            if (stagedTiles.isDirectory()) {
                if (!TileArtFiles.isInside(stage, stagedTiles)) throw new IOException("unsafe");
                move(stagedTiles, liveTile);
                newTile = true;
            }
            File stagedPhoto = new File(stage, BackupFormat.PHOTO);
            if (stagedPhoto.isFile()) {
                if (!TileArtFiles.isInside(stage, stagedPhoto)) throw new IOException("unsafe");
                move(stagedPhoto, livePhoto);
                newPhoto = true;
            }
            prefs.restoreSettings(staged.settings);
            deleteTree(rollback);
            deleteTree(stage);
            try {
                TileArtStore.invalidateAll();
                TileArtStore.warm(app, installed);
                Runnable changed = PhotoStore.onChanged;
                if (changed != null) changed.run();
            } catch (RuntimeException | OutOfMemoryError ignored) {
                // The files and settings are restored; only memory cache warming failed.
            }
            return null;
        } catch (IOException | RuntimeException e) {
            Dbg.d("backup", "restore rollback: " + e.getClass().getSimpleName());
            boolean rolledBack = false;
            try {
                if (newPhoto) deleteTree(livePhoto);
                if (newTile) deleteTree(liveTile);
                File oldPhoto = new File(rollback, BackupFormat.PHOTO);
                if (photoMoved && oldPhoto.exists()) move(oldPhoto, livePhoto);
                File oldTile = new File(rollback, TileArtFiles.DIR);
                if (tileMoved && oldTile.exists()) move(oldTile, liveTile);
                rolledBack = true;
            } catch (IOException | RuntimeException ignored) {
                // Best effort; if this fails the original assets stay in backup_old.
            }
            if (rolledBack) {
                deleteTree(rollback);
                deleteTree(stage);
            }
            return "Could not restore the backup. Your settings were left unchanged.";
        }
    }

    // ---- file helpers ----

    private static byte[] readFile(File file, long maxBytes) {
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            byte[] data = TileArtFiles.readCapped(in, maxBytes);
            return data != null && data.length > 0 ? data : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void move(File from, File to) throws IOException {
        try {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from.toPath(), to.toPath());
        }
    }

    private static void cleanWork(File base) {
        deleteTree(new File(base, TEMP));
        deleteTree(new File(base, STAGE));
        deleteTree(new File(base, ROLLBACK));
    }

    private static void deleteTree(File file) {
        if (file == null) return;
        try {
            if (Files.isSymbolicLink(file.toPath())) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
                return;
            }
            if (file.isDirectory()) {
                File[] children = file.listFiles();
                if (children != null) for (File child : children) deleteTree(child);
            }
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        } catch (RuntimeException ignored) {
        }
    }
}
