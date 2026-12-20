package dev.madusha.shangos;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.UUID;

/**
 * Pure file transaction for restoring backup assets ({@code photo.jpg} and {@code tile_art/}):
 * unique private operation directories, an atomically written marker file, a complete rollback
 * copy of the live assets before any live change, one prefs-commit callback, and startup recovery
 * that is safe and idempotent across a kill at any step.
 *
 * <p>Marker states: {@code staged} (stage validated and marker written, live still untouched) and
 * {@code swapping} (old assets fully copied to {@code backup_old_<txn>}, live may be changing, and
 * prefs may or may not have committed). Recovery checks whether the prefs transaction key equals
 * the marker id: if it does, the prefs commit happened and the new live assets are kept; otherwise
 * the old assets are restored from {@code backup_old_<txn>}. No Android classes are used.
 */
final class RestoreTxn {
    private RestoreTxn() {}

    static final String MARKER = "backup_txn", MARKER_TMP = "backup_txn.tmp";
    static final String STAGE_PREFIX = "backup_stage_",
            OLD_PREFIX = "backup_old_",
            TMP_PREFIX = "backup_tmp_";
    static final String LEGACY_TEMP = "backup.tmp", LEGACY_STAGE = "backup_stage",
            LEGACY_OLD = "backup_old";
    static final String STAGED = "staged", SWAPPING = "swapping";
    private static final String PHOTO = "photo.jpg";

    /** Simulated process death in tests: not an Exception, so no rollback cleanup runs. */
    static final class Kill extends Error {
        Kill() {
            super("simulated kill");
        }
    }

    interface Faults {
        void hit(String point) throws IOException;
    }

    static final Faults NONE = point -> {};

    interface Commit {
        boolean commit() throws Exception;
    }

    interface Hooks {
        void beforeLiveSwap();

        void afterLiveSwap();
    }

    static final Hooks NO_HOOKS =
            new Hooks() {
                @Override
                public void beforeLiveSwap() {}

                @Override
                public void afterLiveSwap() {}
            };

    static final class Marker {
        final String txn, stage, rollback;
        String state;

        Marker(String txn, String state) {
            this.txn = txn;
            this.stage = stageName(txn);
            this.rollback = oldName(txn);
            this.state = state;
        }
    }

    static final class ApplyResult {
        final boolean ok,
                committed,
                rolledBack,
                needsRecovery,
                commitFailed,
                markerCleared;
        final String error;

        ApplyResult(
                boolean ok,
                boolean committed,
                boolean rolledBack,
                boolean needsRecovery,
                boolean commitFailed,
                boolean markerCleared,
                String error) {
            this.ok = ok;
            this.committed = committed;
            this.rolledBack = rolledBack;
            this.needsRecovery = needsRecovery;
            this.commitFailed = commitFailed;
            this.markerCleared = markerCleared;
            this.error = error;
        }

        static ApplyResult success(boolean markerCleared) {
            return new ApplyResult(true, true, false, !markerCleared, false, markerCleared, null);
        }

        static ApplyResult failed(
                boolean rolledBack,
                boolean needsRecovery,
                boolean commitFailed,
                boolean markerCleared,
                String error) {
            return new ApplyResult(
                    false,
                    false,
                    rolledBack,
                    needsRecovery,
                    commitFailed,
                    markerCleared,
                    error);
        }
    }

    static final class RecoverResult {
        final boolean hadMarker, committed, restoredOld, needsRecovery;

        RecoverResult(
                boolean hadMarker, boolean committed, boolean restoredOld, boolean needsRecovery) {
            this.hadMarker = hadMarker;
            this.committed = committed;
            this.restoredOld = restoredOld;
            this.needsRecovery = needsRecovery;
        }
    }

    // ---- ids, names and marker text ----

    static String newTxn() {
        return UUID.randomUUID().toString();
    }

    static boolean validTxn(String txn) {
        if (txn == null || txn.length() != 36) return false;
        try {
            UUID parsed = UUID.fromString(txn);
            return txn.equals(parsed.toString());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static String stageName(String txn) {
        return STAGE_PREFIX + txn;
    }

    static String oldName(String txn) {
        return OLD_PREFIX + txn;
    }

    static String tempName(String txn) {
        return TMP_PREFIX + txn;
    }

    static File markerFile(File base) {
        return new File(base, MARKER);
    }

    static File stageDir(File base, String txn) {
        return validTxn(txn) ? new File(base, stageName(txn)) : null;
    }

    static File rollbackDir(File base, String txn) {
        return validTxn(txn) ? new File(base, oldName(txn)) : null;
    }

    static File tempFile(File base, String txn) {
        return validTxn(txn) ? new File(base, tempName(txn)) : null;
    }

    static String formatMarker(Marker marker) throws IOException {
        if (marker == null
                || !validTxn(marker.txn)
                || !marker.stage.equals(stageName(marker.txn))
                || !marker.rollback.equals(oldName(marker.txn))
                || !(STAGED.equals(marker.state) || SWAPPING.equals(marker.state)))
            throw new IOException("bad marker");
        return "txn="
                + marker.txn
                + "\nstage="
                + marker.stage
                + "\nrollback="
                + marker.rollback
                + "\nstate="
                + marker.state
                + "\n";
    }

    static Marker parseMarker(String text) {
        if (text == null || text.isEmpty() || !text.endsWith("\n")) return null;
        String[] lines = text.substring(0, text.length() - 1).split("\n", -1);
        if (lines.length != 4) return null;
        String[] keys = {"txn=", "stage=", "rollback=", "state="};
        String[] values = new String[4];
        for (int i = 0; i < 4; i++) {
            if (!lines[i].startsWith(keys[i])) return null;
            values[i] = lines[i].substring(keys[i].length());
        }
        String txn = values[0];
        if (!validTxn(txn)
                || !values[1].equals(stageName(txn))
                || !values[2].equals(oldName(txn))
                || !(STAGED.equals(values[3]) || SWAPPING.equals(values[3])))
            return null;
        return new Marker(txn, values[3]);
    }

    static boolean writeMarker(File base, Marker marker) {
        if (base == null) return false;
        File temp = new File(base, MARKER_TMP);
        File target = markerFile(base);
        try {
            byte[] data = formatMarker(marker).getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(data);
                out.flush();
                try {
                    out.getFD().sync();
                } catch (IOException ignored) {
                }
            }
            moveReplace(temp, target);
            return target.isFile();
        } catch (IOException | RuntimeException e) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return false;
        }
    }

    static Marker readMarker(File base) {
        File file = markerFile(base);
        if (!file.isFile()) return null;
        try {
            if (file.length() <= 0 || file.length() > 4096) return null;
            byte[] data = Files.readAllBytes(file.toPath());
            return parseMarker(new String(data, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    // ---- apply ----

    static ApplyResult apply(File base, String txn, File stage, Commit commit, Hooks hooks)
            throws IOException {
        return apply(base, txn, stage, commit, hooks, NONE);
    }

    static ApplyResult apply(
            File base, String txn, File stage, Commit commit, Hooks hooks, Faults faults)
            throws IOException {
        Faults f = faults == null ? NONE : faults;
        Hooks h = hooks == null ? NO_HOOKS : hooks;
        if (base == null
                || !validTxn(txn)
                || stage == null
                || !stageDir(base, txn).equals(stage)
                || markerFile(base).exists())
            return ApplyResult.failed(true, false, false, true, "backup is not ready");
        if (!stage.isDirectory())
            return ApplyResult.failed(true, false, false, true, "staged files are missing");
        Marker marker = new Marker(txn, STAGED);
        File rollback = rollbackDir(base, txn);
        boolean swapping = false;
        try {
            f.hit("write-marker-staged");
            if (!writeMarker(base, marker))
                throw new IOException("could not write restore marker");
            f.hit("after-marker-staged");
            if (rollback.exists() && !deleteTree(rollback))
                throw new IOException("could not clear old rollback directory");
            if (!rollback.mkdirs() && !rollback.isDirectory())
                throw new IOException("could not create rollback directory");
            File livePhoto = livePhoto(base), liveTile = liveTile(base);
            if (livePhoto.exists()) {
                if (!livePhoto.isFile() || isSymlink(livePhoto))
                    throw new IOException("unsafe live photo");
                f.hit("copy-old-photo");
                copyFile(livePhoto, new File(rollback, PHOTO));
                f.hit("after-copy-old-photo");
            }
            if (liveTile.exists()) {
                if (!liveTile.isDirectory() || isSymlink(liveTile))
                    throw new IOException("unsafe live tile directory");
                f.hit("copy-old-tile");
                copyDir(liveTile, new File(rollback, TileArtFiles.DIR));
                f.hit("after-copy-old-tile");
            }
            marker.state = SWAPPING;
            f.hit("write-marker-swapping");
            if (!writeMarker(base, marker))
                throw new IOException("could not update restore marker");
            swapping = true;
            f.hit("after-marker-swapping");
            h.beforeLiveSwap();
            f.hit("delete-live-photo");
            if (livePhoto.exists() && !deleteTree(livePhoto))
                throw new IOException("could not replace photo");
            if (liveTile.exists()) {
                f.hit("delete-live-tile");
                if (!deleteTree(liveTile))
                    throw new IOException("could not replace tile art");
            }
            File stagedPhoto = new File(stage, PHOTO);
            if (stagedPhoto.isFile()) {
                f.hit("copy-new-photo");
                copyFile(stagedPhoto, livePhoto);
            }
            File stagedTile = new File(stage, TileArtFiles.DIR);
            if (stagedTile.isDirectory()) {
                f.hit("copy-new-tile");
                copyDir(stagedTile, liveTile);
            }
            f.hit("after-live-swap");
            h.afterLiveSwap();
        } catch (IOException | RuntimeException e) {
            if (!swapping) {
                boolean markerGone = cleanupStaged(base, stage, rollback, f);
                return ApplyResult.failed(
                        true, !markerGone, false, markerGone, e.getMessage());
            }
            File livePhoto = livePhoto(base), liveTile = liveTile(base);
            try {
                restoreOld(base, rollback, livePhoto, liveTile, f);
            } catch (IOException | RuntimeException rollbackError) {
                return ApplyResult.failed(false, true, false, false, "rollback failed");
            }
            boolean markerGone = cleanupUncommitted(base, stage, rollback, f);
            return ApplyResult.failed(
                    true, !markerGone, false, markerGone, e.getMessage());
        }
        File livePhoto = livePhoto(base), liveTile = liveTile(base);
        boolean committed;
        try {
            committed = commit != null && commit.commit();
        } catch (Exception e) {
            committed = false;
        }
        if (!committed) {
            try {
                restoreOld(base, rollback, livePhoto, liveTile, f);
            } catch (IOException | RuntimeException e) {
                return ApplyResult.failed(false, true, true, false, "rollback failed");
            }
            boolean markerGone = cleanupUncommitted(base, stage, rollback, f);
            return ApplyResult.failed(true, !markerGone, true, markerGone, "commit failed");
        }
        // Committed: keep the new live assets. A simulated kill here leaves marker/rollback for
        // startup recovery, which sees the committed txn key and keeps the new assets.
        f.hit("after-commit");
        boolean markerGone = cleanupCommitted(base, stage, rollback, f);
        return ApplyResult.success(markerGone);
    }

    private static boolean cleanupStaged(
            File base, File stage, File rollback, Faults faults) {
        boolean ok = true;
        ok &= removeWithFault(stage, "cleanup-stage", faults);
        ok &= removeWithFault(rollback, "cleanup-rollback", faults);
        ok &= removeMarkerChecked(base, faults);
        return ok;
    }

    private static boolean cleanupUncommitted(
            File base, File stage, File rollback, Faults faults) {
        removeWithFault(stage, "cleanup-stage", faults);
        boolean markerGone = removeMarkerChecked(base, faults);
        // Keep the rollback copy when its marker could not be cleared so recovery can redo it.
        if (markerGone) removeWithFault(rollback, "cleanup-rollback", faults);
        return markerGone;
    }

    private static boolean cleanupCommitted(
            File base, File stage, File rollback, Faults faults) {
        removeWithFault(rollback, "cleanup-rollback", faults);
        removeWithFault(stage, "cleanup-stage", faults);
        return removeMarkerChecked(base, faults);
    }

    private static boolean removeWithFault(File file, String point, Faults faults) {
        try {
            faults.hit(point);
        } catch (IOException e) {
            return false;
        }
        return deleteTree(file);
    }

    private static boolean removeMarkerChecked(File base, Faults faults) {
        try {
            faults.hit("cleanup-marker");
        } catch (IOException e) {
            return false;
        }
        try {
            Files.deleteIfExists(markerFile(base).toPath());
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return !markerFile(base).exists();
    }

    // ---- recovery ----

    static RecoverResult recover(File base, String committedTxn, Runnable clearTxn)
            throws IOException {
        return recover(base, committedTxn, clearTxn, NONE);
    }

    static RecoverResult recover(
            File base, String committedTxn, Runnable clearTxn, Faults faults)
            throws IOException {
        Faults f = faults == null ? NONE : faults;
        if (base == null) return new RecoverResult(false, false, false, false);
        Marker marker = readMarker(base);
        if (marker == null) {
            if (markerFile(base).exists())
                return new RecoverResult(false, false, false, true);
            sweepOrphans(base, null, f);
            return new RecoverResult(false, false, false, false);
        }
        File stage = new File(base, marker.stage), rollback = new File(base, marker.rollback);
        if (marker.txn.equals(committedTxn)) {
            removeWithFault(rollback, "recover-cleanup-rollback", f);
            removeWithFault(stage, "recover-cleanup-stage", f);
            boolean markerGone = removeMarkerChecked(base, f);
            if (markerGone && clearTxn != null) {
                try {
                    clearTxn.run();
                } catch (RuntimeException ignored) {
                }
            }
            if (markerGone) sweepOrphans(base, null, f);
            return new RecoverResult(true, true, false, !markerGone);
        }
        if (STAGED.equals(marker.state)) {
            removeWithFault(rollback, "recover-cleanup-rollback", f);
            removeWithFault(stage, "recover-cleanup-stage", f);
            boolean markerGone = removeMarkerChecked(base, f);
            if (markerGone) sweepOrphans(base, null, f);
            return new RecoverResult(true, false, false, !markerGone);
        }
        try {
            f.hit("recover-restore-old");
            restoreOld(base, rollback, livePhoto(base), liveTile(base), f);
        } catch (IOException | RuntimeException e) {
            return new RecoverResult(true, false, false, true);
        }
        removeWithFault(stage, "recover-cleanup-stage", f);
        boolean markerGone = removeMarkerChecked(base, f);
        // Keep the rollback copy if the marker could not be cleared, so a retry can redo it.
        if (markerGone) {
            removeWithFault(rollback, "recover-cleanup-rollback", f);
            sweepOrphans(base, null, f);
        }
        return new RecoverResult(true, false, true, !markerGone);
    }

    /** Deletes a cancelled staged restore only when no pending marker owns that exact txn. */
    static boolean discardStage(File base, String txn) {
        if (base == null || !validTxn(txn)) return false;
        Marker marker = readMarker(base);
        if (marker != null && marker.txn.equals(txn)) return false;
        File stage = stageDir(base, txn);
        return stage != null && deleteTree(stage);
    }

    private static void sweepOrphans(File base, Marker active, Faults faults) {
        try {
            faults.hit("sweep-orphans");
        } catch (IOException e) {
            return;
        }
        File[] files = base.listFiles();
        if (files == null) return;
        for (File file : files) {
            String name = file.getName();
            if (MARKER_TMP.equals(name) || LEGACY_TEMP.equals(name)) {
                deleteTree(file);
                continue;
            }
            if (LEGACY_STAGE.equals(name) || LEGACY_OLD.equals(name)) {
                if (file.isDirectory() && !isSymlink(file)) deleteTree(file);
                continue;
            }
            String txn = null;
            if (name.startsWith(STAGE_PREFIX))
                txn = name.substring(STAGE_PREFIX.length());
            else if (name.startsWith(OLD_PREFIX))
                txn = name.substring(OLD_PREFIX.length());
            else if (name.startsWith(TMP_PREFIX) && file.isFile())
                txn = name.substring(TMP_PREFIX.length());
            if (txn == null || !validTxn(txn)) continue;
            if (active != null
                    && (name.equals(active.stage) || name.equals(active.rollback))) continue;
            deleteTree(file);
        }
    }

    // ---- file helpers ----

    static void restoreOld(
            File base, File rollback, File livePhoto, File liveTile, Faults faults)
            throws IOException {
        Faults f = faults == null ? NONE : faults;
        if (rollback == null || !rollback.isDirectory())
            throw new IOException("rollback directory is missing");
        if (!deleteTree(livePhoto) || !deleteTree(liveTile))
            throw new IOException("could not clear live assets");
        File oldPhoto = new File(rollback, PHOTO);
        if (oldPhoto.isFile()) {
            f.hit("rollback-copy-photo");
            copyFile(oldPhoto, livePhoto);
        }
        File oldTile = new File(rollback, TileArtFiles.DIR);
        if (oldTile.isDirectory()) {
            f.hit("rollback-copy-tile");
            copyDir(oldTile, liveTile);
        }
    }

    private static File livePhoto(File base) {
        return new File(base, PHOTO);
    }

    private static File liveTile(File base) {
        return new File(base, TileArtFiles.DIR);
    }

    private static boolean isSymlink(File file) {
        try {
            return Files.isSymbolicLink(file.toPath());
        } catch (RuntimeException e) {
            return true;
        }
    }

    static void copyFile(File from, File to) throws IOException {
        if (!from.isFile() || isSymlink(from)) throw new IOException("bad source file");
        File parent = to.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory())
            throw new IOException("could not create directory");
        if (isSymlink(to)) throw new IOException("bad destination");
        try (InputStream in = Files.newInputStream(from.toPath());
                OutputStream out = new FileOutputStream(to)) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) if (n > 0) out.write(buffer, 0, n);
        }
    }

    static void copyDir(File from, File to) throws IOException {
        if (!from.isDirectory() || isSymlink(from)) throw new IOException("bad source directory");
        if (isSymlink(to)) throw new IOException("bad destination directory");
        if (!to.isDirectory() && !to.mkdirs() && !to.isDirectory())
            throw new IOException("could not create directory");
        File[] children = from.listFiles();
        if (children == null) throw new IOException("could not list directory");
        Arrays.sort(children, (a, b) -> a.getName().compareTo(b.getName()));
        for (File child : children) {
            if (isSymlink(child)) throw new IOException("bad source entry");
            File target = new File(to, child.getName());
            if (child.isDirectory()) copyDir(child, target);
            else if (child.isFile()) copyFile(child, target);
            else throw new IOException("bad source entry");
        }
    }

    static boolean deleteTree(File file) {
        if (file == null) return true;
        try {
            if (!file.exists() && !isSymlink(file)) return true;
            if (isSymlink(file)) return Files.deleteIfExists(file.toPath());
            if (file.isDirectory()) {
                File[] children = file.listFiles();
                if (children != null) {
                    for (File child : children) if (!deleteTree(child)) return false;
                }
            }
            Files.deleteIfExists(file.toPath());
            return !file.exists();
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static void moveReplace(File from, File to) throws IOException {
        try {
            Files.move(
                    from.toPath(),
                    to.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
