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
import java.util.List;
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
        final int schema;
        final boolean hasPhoto;
        final int tileArtCount;
        /** Profile that owns the restored tile art (the backup's active profile). */
        final String tileProfile;

        Staged(
                String txn,
                File dir,
                Map<String, Object> settings,
                int schema,
                boolean hasPhoto,
                int tileArtCount,
                String tileProfile) {
            this.txn = txn;
            this.dir = dir;
            this.settings = settings;
            this.schema = schema;
            this.hasPhoto = hasPhoto;
            this.tileArtCount = tileArtCount;
            this.tileProfile = tileProfile;
        }
    }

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
            invalidateArt();
            RestoreTxn.RecoverResult result =
                    RestoreTxn.recover(
                            app.getFilesDir(),
                            prefs.restoreTransaction(),
                            prefs::clearRestoreTransaction);
            AssetGate.bumpExclusive();
            invalidateArt();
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
                invalidateArt();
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
            IO.execute(() -> {
                final Context ui = AppLocale.wrap(app);
                String message = null;
                try {
                    message = exportNow(app, ui, uri, prefs, packages, appVersion);
                } catch (RuntimeException | OutOfMemoryError e) {
                    Dbg.d("backup", "export failed: " + e.getClass().getSimpleName());
                    message = ui.getString(R.string.backup_io_export_failed);
                }
                final String error = message;
                post(() -> callback.done(error == null, error));
            });
        } catch (RuntimeException e) {
            Dbg.d("backup", "export start failed: " + e.getClass().getSimpleName());
            callback.done(false, context.getString(R.string.backup_io_export_start_failed));
        }
    }

    /** Copies the SAF document to a unique private temp with the 10 MB cap, validates, stages. */
    static void prepareRestore(
            Context context, Uri uri, Prefs prefs, PrepareCallback callback) {
        final Context app = context.getApplicationContext();
        try {
            IO.execute(() -> {
                final Context ui = AppLocale.wrap(app);
                Staged staged = null;
                String error = null;
                try {
                    // Recover any unfinished earlier transaction before creating a new
                    // stage (no new stage exists yet, so orphan sweep cannot touch it).
                    if (RestoreTxn.markerFile(app.getFilesDir()).exists()) recoverNow(app, prefs);
                    staged = prepareNow(app, ui, uri, prefs);
                } catch (BackupFormat.Invalid e) {
                    error = localize(ui, e.getMessage());
                } catch (IOException e) {
                    Dbg.d("backup", "restore read failed: " + e.getClass().getSimpleName());
                    error = ui.getString(R.string.backup_io_prepare_failed);
                } catch (RuntimeException | OutOfMemoryError e) {
                    Dbg.d("backup", "restore prepare failed: " + e.getClass().getSimpleName());
                    error = ui.getString(R.string.backup_io_read_failed);
                }
                final Staged result = staged;
                final String message = error;
                post(() -> callback.done(result, message));
            });
        } catch (RuntimeException e) {
            callback.done(null, context.getString(R.string.backup_io_restore_start_failed));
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
            IO.execute(() -> {
                final Context ui = AppLocale.wrap(app);
                String error = null;
                try {
                    error = applyNow(app, ui, prefs, staged, packages);
                } catch (RuntimeException | IOException | OutOfMemoryError e) {
                    Dbg.d("backup", "restore apply failed: " + e.getClass().getSimpleName());
                    error = ui.getString(R.string.backup_io_restart);
                }
                final String message = error;
                post(() -> callback.done(message == null, message));
            });
        } catch (RuntimeException e) {
            callback.done(false, context.getString(R.string.backup_io_restore_start_failed));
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
            Context app,
            Context ui,
            Uri uri,
            Prefs prefs,
            Collection<String> installed,
            String appVersion) {
        File base = app.getFilesDir();
        File temp = RestoreTxn.tempFile(base, RestoreTxn.newTxn());
        if (temp == null) return ui.getString(R.string.backup_io_export_failed);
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
                    return ui.getString(R.string.backup_io_photo_large);
                photo = readFile(photoFile, cap);
                if (photo == null || photo.length == 0)
                    return ui.getString(R.string.backup_io_photo_read);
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
            File tileRoot = new File(base, TileArtFiles.DIR);
            String activeProfile = prefs.activeProfile();
            String legacyOwner = Profiles.legacyArtOwner(prefs.profiles(), activeProfile);
            // The v1 archive keeps flat tile_art/<hash>.img entries. A backup carries the active
            // profile's pictures; switch profile and back up again for another profile's art.
            if (!expected.isEmpty() && tileRoot.isDirectory()
                    && TileArtFiles.isInside(base, tileRoot)) {
                for (String name : expected) {
                    File file = TileArtBackup.fileFor(tileRoot, activeProfile, legacyOwner, name);
                    if (file == null || !file.isFile()) continue;
                    File parent = file.getParentFile();
                    if (parent == null || !TileArtFiles.isInside(parent, file))
                        return ui.getString(R.string.backup_io_tiles_failed);
                    long length = file.length();
                    if (length <= 0 || length > BackupFormat.MAX_TILE_ART_BYTES)
                        return ui.getString(R.string.backup_io_tile_large);
                    if (length > BackupFormat.MAX_ARCHIVE_BYTES - rawBytes)
                        return ui.getString(R.string.backup_io_too_large);
                    rawBytes += length;
                    byte[] data = readFile(file, BackupFormat.MAX_TILE_ART_BYTES);
                    if (data == null || data.length == 0)
                        return ui.getString(R.string.backup_io_tile_read);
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
                return localize(ui, e.getMessage());
            }
            if (!temp.isFile() || temp.length() <= 0 || temp.length() > BackupFormat.MAX_ARCHIVE_BYTES)
                return localize(ui, BackupFormat.ERROR_TOO_LARGE);
            try (InputStream in = new BufferedInputStream(new FileInputStream(temp));
                    OutputStream out = app.getContentResolver().openOutputStream(uri)) {
                if (out == null) return ui.getString(R.string.backup_io_file_write_open);
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) if (n > 0) out.write(buffer, 0, n);
                out.flush();
            }
            return null;
        } catch (BackupFormat.Invalid e) {
            return localize(ui, e.getMessage());
        } catch (IOException e) {
            Dbg.d("backup", "export io failed: " + e.getClass().getSimpleName());
            return ui.getString(R.string.backup_io_write_failed);
        } finally {
            RestoreTxn.deleteTree(temp);
        }
    }

    // ---- restore validate and stage ----

    private static Staged prepareNow(Context app, Context ui, Uri uri, Prefs prefs)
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
                    throw new BackupFormat.Invalid(ui.getString(R.string.backup_io_open_failed));
                BackupFormat.copyCapped(in, out, BackupFormat.MAX_ARCHIVE_BYTES);
                out.flush();
            }
            BackupFormat.Archive archive;
            try (InputStream in = new BufferedInputStream(new FileInputStream(temp))) {
                archive = BackupFormat.readArchive(in);
            }
            BackupFormat.checkSchema(archive.manifest, Prefs.SCHEMA);
            Map<String, Object> settings;
            try {
                settings =
                        RestoreSettings.normalize(
                                Ui.words(ui), archive.settings, archive.manifest.schema);
            } catch (IllegalArgumentException e) {
                throw new BackupFormat.Invalid(BackupFormat.ERROR_INVALID);
            }
            if (archive.photo != null) validatePhoto(ui, archive.photo);
            for (Map.Entry<String, byte[]> e : archive.tileArt.entrySet())
                validateTileArt(ui, e.getValue());

            if (!stage.mkdirs() && !stage.isDirectory()) throw new IOException("stage failed");
            if (!TileArtFiles.isInside(base, stage)) throw new IOException("unsafe stage");
            if (archive.photo != null)
                writeStaged(new File(stage, BackupFormat.PHOTO), archive.photo);
            String tileProfile =
                    BackupFormat.tileOwner(
                            settings,
                            Profiles.legacyArtOwner(prefs.profiles(), prefs.activeProfile()));
            Object registryText = settings.get(ProfileKeys.PROFILES);
            if (registryText instanceof String)
                tileProfile =
                        Profiles.activeId(
                                Profiles.parse(Ui.words(ui), (String) registryText), tileProfile);
            if (!archive.tileArt.isEmpty()) {
                File stagedTiles = new File(stage, TileArtFiles.DIR);
                if (!stagedTiles.mkdirs() && !stagedTiles.isDirectory())
                    throw new IOException("stage tiles failed");
                if (!TileArtFiles.isInside(stage, stagedTiles))
                    throw new IOException("unsafe stage");
                File stagedProfile = TileArtFiles.profileDir(stagedTiles, tileProfile);
                if (stagedProfile == null
                        || (!stagedProfile.mkdirs() && !stagedProfile.isDirectory()))
                    throw new IOException("stage tiles failed");
                if (!TileArtFiles.isInside(stagedTiles, stagedProfile))
                    throw new IOException("unsafe stage");
                for (Map.Entry<String, byte[]> e : archive.tileArt.entrySet()) {
                    String fileName =
                            e.getKey().substring(BackupFormat.TILE_ENTRY_PREFIX.length());
                    if (!BackupFormat.validTileArtFileName(fileName))
                        throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
                    File target = new File(stagedProfile, fileName);
                    if (!TileArtFiles.isInside(stagedProfile, target))
                        throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
                    writeStaged(target, e.getValue());
                }
            }
            Staged staged =
                    new Staged(
                            txn,
                            stage,
                            settings,
                            archive.manifest.schema,
                            archive.photo != null,
                            archive.tileArt.size(),
                            tileProfile);
            ok = true;
            return staged;
        } finally {
            RestoreTxn.deleteTree(temp);
            if (!ok) RestoreTxn.deleteTree(stage);
        }
    }

    private static void validatePhoto(Context ui, byte[] data) throws BackupFormat.Invalid {
        if (data == null || data.length == 0 || data.length > BackupFormat.MAX_PHOTO_BYTES)
            throw new BackupFormat.Invalid(ui.getString(R.string.backup_io_photo_invalid));
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (bounds.outWidth <= 0
                    || bounds.outHeight <= 0
                    || (long) bounds.outWidth * bounds.outHeight > Images.MAX_PIXELS)
                throw new BackupFormat.Invalid(ui.getString(R.string.backup_io_photo_invalid));
        } catch (RuntimeException e) {
            throw new BackupFormat.Invalid(ui.getString(R.string.backup_io_photo_invalid));
        }
    }

    private static void validateTileArt(Context ui, byte[] data) throws BackupFormat.Invalid {
        if (data == null || data.length == 0 || data.length > BackupFormat.MAX_TILE_ART_BYTES)
            throw new BackupFormat.Invalid(ui.getString(R.string.backup_io_tile_invalid));
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (!TileArtFiles.validBounds(bounds.outWidth, bounds.outHeight)
                    || (long) bounds.outWidth * bounds.outHeight > Images.MAX_PIXELS)
                throw new BackupFormat.Invalid(ui.getString(R.string.backup_io_tile_invalid));
        } catch (RuntimeException e) {
            throw new BackupFormat.Invalid(ui.getString(R.string.backup_io_tile_invalid));
        }
    }

    private static void writeStaged(File target, byte[] data) throws IOException {
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(target))) {
            out.write(data);
        }
    }

    // ---- restore apply ----

    private static String applyNow(
            Context app, Context ui, Prefs prefs, Staged staged, Collection<String> installed)
            throws IOException {
        if (staged == null || staged.txn == null)
            return ui.getString(R.string.backup_io_unavailable);
        File base = app.getFilesDir();
        File expectedStage = RestoreTxn.stageDir(base, staged.txn);
        if (staged.dir == null
                || expectedStage == null
                || !expectedStage.equals(staged.dir)
                || !expectedStage.isDirectory()
                || !TileArtFiles.isInside(base, expectedStage))
            return ui.getString(R.string.backup_io_unavailable);
        if (RestoreTxn.markerFile(base).exists())
            return ui.getString(R.string.backup_io_restart_first);
        final Map<String, Object> oldSettings = BackupFormat.collect(prefs.backupMap());

        RestoreTxn.ApplyResult result;
        boolean reverted = true;
        AssetGate.acquireExclusive();
        try {
            invalidateArt();
            AssetGate.bumpExclusive();
            invalidateArt();
            try {
                HashSet<String> live = new HashSet<>();
                Object savedRegistry = staged.settings.get(ProfileKeys.PROFILES);
                List<Profiles.Profile> registry =
                        savedRegistry instanceof String
                                ? Profiles.parse(Ui.words(ui), (String) savedRegistry)
                                : prefs.profiles();
                for (Profiles.Profile p : registry) if (p != null) live.add(p.id);
                // The restore target stays even if a malformed/legacy registry disagrees; every
                // other directory must belong to a live profile or it is dropped.
                live.add(staged.tileProfile);
                String legacyOwner =
                        Profiles.legacyArtOwner(registry, prefs.activeProfile());
                TileArtBackup.mergeIntoStage(
                        base, staged.dir, staged.tileProfile, legacyOwner, live);
            } catch (IOException e) {
                Dbg.d("backup", "tile merge failed: " + e.getClass().getSimpleName());
                return ui.getString(R.string.backup_io_unchanged);
            }
            RestoreTxn.Hooks hooks =
                    new RestoreTxn.Hooks() {
                        @Override
                        public void beforeLiveSwap() {
                            AssetGate.bumpExclusive();
                            invalidateArt();
                        }

                        @Override
                        public void afterLiveSwap() {
                            AssetGate.bumpExclusive();
                            invalidateArt();
                        }
                    };
            result =
                    RestoreTxn.apply(
                            base,
                            staged.txn,
                            expectedStage,
                            () -> prefs.commitRestore(staged.settings, staged.txn, staged.schema),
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
                invalidateArt();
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
        if (result.needsRecovery) return ui.getString(R.string.backup_io_restart);
        if (result.commitFailed && !reverted) return ui.getString(R.string.backup_io_partial);
        return ui.getString(R.string.backup_io_unchanged);
    }

    /**
     * Known BackupFormat messages (pure constants) as localized text; other messages pass through.
     */
    static String localize(Context context, String message) {
        if (message == null) return null;
        if (BackupFormat.ERROR_INVALID.equals(message))
            return context.getString(R.string.backup_error_invalid);
        if (BackupFormat.ERROR_NEWER.equals(message))
            return context.getString(R.string.backup_error_newer);
        if (BackupFormat.ERROR_TOO_LARGE.equals(message))
            return context.getString(R.string.backup_error_archive_too_large);
        if (BackupFormat.ERROR_UNSAFE.equals(message))
            return context.getString(R.string.backup_error_unsafe);
        // BackupArchive keeps pure exception-message contracts for tests; localize at the surface here.
        if ("This backup is damaged or incomplete.".equals(message))
            return context.getString(R.string.backup_archive_damaged);
        if ("This backup has too many files.".equals(message))
            return context.getString(R.string.backup_archive_too_many_files);
        if ("This backup has duplicate entries.".equals(message))
            return context.getString(R.string.backup_archive_duplicate_entries);
        if ("A file in this backup is too large.".equals(message))
            return context.getString(R.string.backup_archive_file_too_large);
        if ("This backup is missing its manifest.".equals(message))
            return context.getString(R.string.backup_archive_missing_manifest);
        if ("This backup is missing its settings.".equals(message))
            return context.getString(R.string.backup_archive_missing_settings);
        if ("This backup's files do not match its manifest.".equals(message))
            return context.getString(R.string.backup_archive_files_mismatch_this);
        if ("The backup's files do not match its manifest.".equals(message))
            return context.getString(R.string.backup_archive_files_mismatch_the);
        if ("This backup's photo does not match its settings.".equals(message))
            return context.getString(R.string.backup_archive_photo_mismatch_this);
        if ("The backup's photo does not match its settings.".equals(message))
            return context.getString(R.string.backup_archive_photo_mismatch_the);
        return message;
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

    /** After a restore or recovery: every asset cache re-reads the files that are on disk now. */
    private static void invalidateArt() {
        TileArtStore.invalidateAll();
        IconPackLoader.invalidateAll();
    }
}
