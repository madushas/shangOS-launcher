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
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The file work behind backup and restore, always off the main thread. Exports write the validated
 * ZIP to a uniquely named private temp file and copy it to the SAF document the user chose.
 * Restores copy the chosen document to a unique private temp file with a streaming 10 MB cap,
 * validate and stage everything in a unique private directory, and only then (after confirmation)
 * run the marker-based transaction in {@link RestoreTxn} under the shared {@link AssetGate}: old
 * assets are copied to a rollback directory, live assets swapped, prefs committed in one editor
 * with the transaction key, and rollback/stage/marker removed only after durable success. Startup
 * recovery is safe and idempotent if the process died at any step.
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
        final String txn;
        final File dir;
        final Map<String, Object> settings;
        final boolean hasPhoto;
        final int tileArtCount;

        Staged(
                String txn,
                File dir,
                Map<String, Object> settings,
                boolean hasPhoto,
                int tileArtCount) {
            this.txn = txn;
            this.dir = dir;
            this.settings = settings;
            this.hasPhoto = hasPhoto;
            this.tileArtCount = tileArtCount;
        }
    }

    private static final String MSG_UNCHANGED =
            "Could not restore the backup. Your settings and pictures were left unchanged.";
    private static final String MSG_RESTART =
            "Could not restore the backup. Restart shangOS to finish restoring your previous"
                    + " settings and pictures.";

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

    private static final Object RECOVERY_LOCK = new Object();
    private static boolean recoveryStarted, recoveryDone;
    private static final ArrayList<Runnable> RECOVERY_WAITERS = new ArrayList<>();

    /**
     * Runs startup recovery once per process on the backup queue, before any other backup/restore
     * task, and calls {@code onDone} on the main thread when it is complete. Callers that build UI
     * that reads assets wait for this callback instead of reading pre-recovery/partly swapped
     * files. Later callers in the same process (a recreated Activity) get {@code onDone} posted
     * immediately without running recovery again.
     */
    static void recover(Context context, Prefs prefs, Runnable onDone) {
        if (context == null || prefs == null) {
            if (onDone != null) post(onDone);
            return;
        }
        final Context app = context.getApplicationContext();
        boolean alreadyDone;
        boolean start = false;
        synchronized (RECOVERY_LOCK) {
            alreadyDone = recoveryDone;
            if (!alreadyDone) {
                if (onDone != null) RECOVERY_WAITERS.add(onDone);
                if (!recoveryStarted) {
                    recoveryStarted = true;
                    start = true;
                }
            }
        }
        if (alreadyDone) {
            if (onDone != null) post(onDone);
            return;
        }
        if (!start) return;
        try {
            IO.execute(
                    () -> {
                        try {
                            recoverNow(app, prefs);
                        } catch (RuntimeException e) {
                            Dbg.d(
                                    "backup",
                                    "recovery task failed: " + e.getClass().getSimpleName());
                        } finally {
                            finishRecovery();
                        }
                    });
        } catch (RuntimeException e) {
            Dbg.d("backup", "recovery start failed: " + e.getClass().getSimpleName());
            finishRecovery();
        }
    }

    private static void finishRecovery() {
        final ArrayList<Runnable> waiters;
        synchronized (RECOVERY_LOCK) {
            recoveryDone = true;
            waiters = new ArrayList<>(RECOVERY_WAITERS);
            RECOVERY_WAITERS.clear();
        }
        if (waiters.isEmpty()) return;
        post(
                () -> {
                    for (Runnable waiter : waiters) {
                        try {
                            waiter.run();
                        } catch (RuntimeException e) {
                            Dbg.d(
                                    "backup",
                                    "recovery callback failed: " + e.getClass().getSimpleName());
                        }
                    }
                });
    }

    private static void recoverNow(Context app, Prefs prefs) {
        final boolean restoredOld;
        final boolean committed;
        AssetGate.acquireExclusive();
        try {
            TileArtStore.invalidateAll();
            RestoreTxn.RecoverResult result =
                    RestoreTxn.recover(
                            app.getFilesDir(),
                            prefs.restoreTransaction(),
                            prefs::clearRestoreTransaction);
            AssetGate.bumpExclusive();
            TileArtStore.invalidateAll();
            restoredOld = result.restoredOld;
            committed = result.committed;
            if (result.needsRecovery)
                Dbg.d("backup", "recovery still pending; keeping marker and rollback");
        } catch (IOException | RuntimeException e) {
            Dbg.d("backup", "recovery failed: " + e.getClass().getSimpleName());
            return;
        } finally {
            try {
                AssetGate.bumpExclusive();
                TileArtStore.invalidateAll();
            } catch (RuntimeException ignored) {
            }
            AssetGate.releaseExclusive();
        }
        if (restoredOld || committed) {
            try {
                Runnable changed = PhotoStore.onChanged;
                if (changed != null) changed.run();
            } catch (RuntimeException | OutOfMemoryError ignored) {
            }
        }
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

    /** Copies the SAF document to a unique private temp with the 10 MB cap, validates, stages. */
    static void prepareRestore(
            Context context, Uri uri, Prefs prefs, PrepareCallback callback) {
        final Context app = context.getApplicationContext();
        try {
            IO.execute(
                    () -> {
                        Staged staged = null;
                        String error = null;
                        try {
                            // Recover any unfinished earlier transaction before creating a new
                            // stage (no new stage exists yet, so orphan sweep cannot touch it).
                            if (RestoreTxn.markerFile(app.getFilesDir()).exists())
                                recoverNow(app, prefs);
                            staged = prepareNow(app, uri);
                        } catch (BackupFormat.Invalid e) {
                            error = e.getMessage();
                        } catch (IOException e) {
                            Dbg.d("backup", "restore read failed: " + e.getClass().getSimpleName());
                            error =
                                    "Could not prepare the backup file. It may be damaged,"
                                            + " incomplete or too large.";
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
                            error = MSG_RESTART;
                        }
                        final String message = error;
                        post(() -> callback.done(message == null, message));
                    });
        } catch (RuntimeException e) {
            callback.done(false, "Could not start the restore.");
        }
    }

    /** Deletes only this exact cancelled staged directory unless a marker owns its txn. */
    static void discard(Context context, Staged staged) {
        if (context == null || staged == null || staged.txn == null) return;
        final Context app = context.getApplicationContext();
        final String txn = staged.txn;
        try {
            IO.execute(() -> RestoreTxn.discardStage(app.getFilesDir(), txn));
        } catch (RuntimeException ignored) {
        }
    }

    // ---- export ----

    private static String exportNow(
            Context app, Uri uri, Prefs prefs, Collection<String> installed, String appVersion) {
        File base = app.getFilesDir();
        File temp = RestoreTxn.tempFile(base, RestoreTxn.newTxn());
        if (temp == null) return "Could not back up your settings. Nothing was changed.";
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
                return BackupFormat.ERROR_TOO_LARGE;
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
            RestoreTxn.deleteTree(temp);
        }
    }

    // ---- restore validate and stage ----

    private static Staged prepareNow(Context app, Uri uri)
            throws IOException, BackupFormat.Invalid {
        File base = app.getFilesDir();
        String txn = RestoreTxn.newTxn();
        File temp = RestoreTxn.tempFile(base, txn);
        File stage = RestoreTxn.stageDir(base, txn);
        if (temp == null || stage == null) throw new IOException("bad txn");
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
            BackupFormat.checkSchema(archive.manifest, Prefs.SCHEMA);
            try {
                RestoreSettings.normalize(archive.settings);
            } catch (IllegalArgumentException e) {
                throw new BackupFormat.Invalid(BackupFormat.ERROR_INVALID);
            }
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
                    new Staged(txn, stage, archive.settings, archive.photo != null, archive.tileArt.size());
            ok = true;
            return staged;
        } finally {
            RestoreTxn.deleteTree(temp);
            if (!ok) RestoreTxn.deleteTree(stage);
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
        if (staged == null || staged.txn == null)
            return "The backup is no longer available. Choose it again.";
        File base = app.getFilesDir();
        File expectedStage = RestoreTxn.stageDir(base, staged.txn);
        if (staged.dir == null
                || expectedStage == null
                || !expectedStage.equals(staged.dir)
                || !expectedStage.isDirectory()
                || !TileArtFiles.isInside(base, expectedStage))
            return "The backup is no longer available. Choose it again.";
        if (RestoreTxn.markerFile(base).exists())
            return "A previous restore needs shangOS to restart first.";
        final Map<String, Object> oldSettings = BackupFormat.collect(prefs.backupMap());

        RestoreTxn.ApplyResult result;
        boolean reverted = true;
        AssetGate.acquireExclusive();
        try {
            TileArtStore.invalidateAll();
            AssetGate.bumpExclusive();
            TileArtStore.invalidateAll();
            RestoreTxn.Hooks hooks =
                    new RestoreTxn.Hooks() {
                        @Override
                        public void beforeLiveSwap() {
                            AssetGate.bumpExclusive();
                            TileArtStore.invalidateAll();
                        }

                        @Override
                        public void afterLiveSwap() {
                            AssetGate.bumpExclusive();
                            TileArtStore.invalidateAll();
                        }
                    };
            result =
                    RestoreTxn.apply(
                            base,
                            staged.txn,
                            expectedStage,
                            () -> prefs.commitRestore(staged.settings, staged.txn),
                            hooks);
            if (result.ok) {
                if (result.markerCleared) prefs.clearRestoreTransaction();
            } else if (result.commitFailed && !result.needsRecovery) {
                try {
                    reverted = prefs.revertRestore(oldSettings);
                } catch (RuntimeException e) {
                    reverted = false;
                }
            }
        } finally {
            try {
                AssetGate.bumpExclusive();
                TileArtStore.invalidateAll();
            } catch (RuntimeException ignored) {
            }
            AssetGate.releaseExclusive();
        }
        if (result.ok) {
            try {
                TileArtStore.warm(app, installed);
                Runnable changed = PhotoStore.onChanged;
                if (changed != null) changed.run();
            } catch (RuntimeException | OutOfMemoryError ignored) {
                // Files and settings are restored; only cache warming/repaint failed.
            }
            return null;
        }
        if (result.needsRecovery) return MSG_RESTART;
        if (result.commitFailed && !reverted)
            return "Could not restore the backup. Some settings may not have been restored;"
                    + " restart shangOS to finish.";
        return MSG_UNCHANGED;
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
}
