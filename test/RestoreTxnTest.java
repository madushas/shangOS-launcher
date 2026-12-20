package dev.madusha.shangos;

import static org.junit.Assert.*;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class RestoreTxnTest {
    private File base;

    @Before
    public void setUp() throws Exception {
        base = Files.createTempDirectory("shangos-restore-test").toFile();
    }

    @After
    public void tearDown() {
        RestoreTxn.deleteTree(base);
    }

    private static void write(File file, String text) throws IOException {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static void live(File base, String photo, String tileName, String tileText)
            throws IOException {
        if (photo != null) write(new File(base, "photo.jpg"), photo);
        if (tileName != null)
            write(new File(base, TileArtFiles.DIR + "/" + tileName), tileText);
    }

    private static File stage(File base, String txn, String photo, String tileName, String tileText)
            throws IOException {
        File dir = RestoreTxn.stageDir(base, txn);
        assertTrue(dir.mkdirs() || dir.isDirectory());
        if (photo != null) write(new File(dir, "photo.jpg"), photo);
        if (tileName != null)
            write(new File(dir, TileArtFiles.DIR + "/" + tileName), tileText);
        return dir;
    }

    private static RestoreTxn.Faults failAt(String... points) {
        Set<String> fail = new HashSet<>(Arrays.asList(points));
        return point -> {
            if (fail.contains(point)) throw new IOException("injected " + point);
        };
    }

    private static String trackedTxn(File base) throws IOException {
        File dir = new File(base, TileArtFiles.DIR);
        return dir.isDirectory() && new File(dir, "old.img").isFile()
                ? read(new File(dir, "old.img"))
                : null;
    }

    @Test
    public void applyCommitsAndCleansUp() throws Exception {
        String txn = RestoreTxn.newTxn();
        live(base, "old-photo", "old.img", "old-tile");
        File stage = stage(base, txn, "new-photo", "new.img", "new-tile");
        boolean[] committed = {false};
        int[] before = {0}, after = {0};
        RestoreTxn.Hooks hooks =
                new RestoreTxn.Hooks() {
                    @Override
                    public void beforeLiveSwap() {
                        before[0]++;
                    }

                    @Override
                    public void afterLiveSwap() {
                        after[0]++;
                    }
                };
        RestoreTxn.ApplyResult result =
                RestoreTxn.apply(
                        base,
                        txn,
                        stage,
                        () -> {
                            committed[0] = true;
                            return true;
                        },
                        hooks);
        assertTrue(result.ok);
        assertTrue(result.committed);
        assertTrue(result.markerCleared);
        assertTrue(committed[0]);
        assertEquals(1, before[0]);
        assertEquals(1, after[0]);
        assertEquals("new-photo", read(new File(base, "photo.jpg")));
        assertEquals("new-tile", read(new File(base, TileArtFiles.DIR + "/new.img")));
        assertFalse(new File(base, TileArtFiles.DIR + "/old.img").exists());
        assertFalse(RestoreTxn.markerFile(base).exists());
        assertFalse(stage.exists());
        assertFalse(RestoreTxn.rollbackDir(base, txn).exists());
    }

    @Test
    public void missingStageOrExistingMarkerFailsWithoutTouchingLive() throws Exception {
        live(base, "old-photo", "old.img", "old-tile");
        String txn = RestoreTxn.newTxn();
        RestoreTxn.ApplyResult missing =
                RestoreTxn.apply(
                        base,
                        txn,
                        RestoreTxn.stageDir(base, txn),
                        () -> {
                            fail("commit must not run");
                            return true;
                        },
                        RestoreTxn.NO_HOOKS);
        assertFalse(missing.ok);
        assertEquals("old-photo", read(new File(base, "photo.jpg")));
        assertEquals("old-tile", trackedTxn(base));
        assertFalse(RestoreTxn.markerFile(base).exists());

        // A leftover marker blocks a new apply before touching live assets.
        String active = RestoreTxn.newTxn();
        stage(base, active, "x", null, null);
        assertTrue(RestoreTxn.writeMarker(base, new RestoreTxn.Marker(active, RestoreTxn.STAGED)));
        String another = RestoreTxn.newTxn();
        File anotherStage = stage(base, another, "y", null, null);
        RestoreTxn.ApplyResult blocked =
                RestoreTxn.apply(
                        base,
                        another,
                        anotherStage,
                        () -> {
                            fail("commit must not run");
                            return true;
                        },
                        RestoreTxn.NO_HOOKS);
        assertFalse(blocked.ok);
        assertEquals("old-photo", read(new File(base, "photo.jpg")));
        assertEquals("old-tile", trackedTxn(base));
    }

    @Test
    public void markerWriteFailureBeforeSwapLeavesLiveUnchanged() throws Exception {
        String txn = RestoreTxn.newTxn();
        live(base, "old-photo", "old.img", "old-tile");
        File stage = stage(base, txn, "new-photo", "new.img", "new-tile");
        RestoreTxn.ApplyResult result =
                RestoreTxn.apply(
                        base,
                        txn,
                        stage,
                        () -> {
                            fail("commit must not run");
                            return true;
                        },
                        RestoreTxn.NO_HOOKS,
                        failAt("write-marker-staged"));
        assertFalse(result.ok);
        assertTrue(result.rolledBack);
        assertFalse(result.needsRecovery);
        assertEquals("old-photo", read(new File(base, "photo.jpg")));
        assertEquals("old-tile", trackedTxn(base));
        assertFalse(RestoreTxn.markerFile(base).exists());
        assertFalse(stage.exists());
    }

    @Test
    public void copyOldFailureBeforeSwapLeavesLiveUnchangedAndCleansStage() throws Exception {
        String txn = RestoreTxn.newTxn();
        live(base, "old-photo", "old.img", "old-tile");
        File stage = stage(base, txn, "new-photo", "new.img", "new-tile");
        RestoreTxn.ApplyResult result =
                RestoreTxn.apply(
                        base,
                        txn,
                        stage,
                        () -> {
                            fail("commit must not run");
                            return true;
                        },
                        RestoreTxn.NO_HOOKS,
                        failAt("copy-old-tile"));
        assertFalse(result.ok);
        assertTrue(result.rolledBack);
        assertFalse(result.needsRecovery);
        assertEquals("old-photo", read(new File(base, "photo.jpg")));
        assertEquals("old-tile", trackedTxn(base));
        assertFalse(RestoreTxn.markerFile(base).exists());
        assertFalse(stage.exists());
        assertFalse(RestoreTxn.rollbackDir(base, txn).exists());
    }

    @Test
    public void swapFailureRestoresOldAssetsAndCleansEverything() throws Exception {
        String txn = RestoreTxn.newTxn();
        live(base, "old-photo", "old.img", "old-tile");
        File stage = stage(base, txn, "new-photo", "new.img", "new-tile");
        RestoreTxn.ApplyResult result =
                RestoreTxn.apply(
                        base,
                        txn,
                        stage,
                        () -> {
                            fail("commit must not run");
                            return true;
                        },
                        RestoreTxn.NO_HOOKS,
                        failAt("copy-new-photo"));
        assertFalse(result.ok);
        assertTrue(result.rolledBack);
        assertFalse(result.needsRecovery);
        assertEquals("old-photo", read(new File(base, "photo.jpg")));
        assertEquals("old-tile", trackedTxn(base));
        assertFalse(new File(base, TileArtFiles.DIR + "/new.img").exists());
        assertFalse(RestoreTxn.markerFile(base).exists());
        assertFalse(stage.exists());
        assertFalse(RestoreTxn.rollbackDir(base, txn).exists());
    }

    @Test
    public void failureWithNoOldAssetsPreservesAbsence() throws Exception {
        String txn = RestoreTxn.newTxn();
        File stage = stage(base, txn, "new-photo", "new.img", "new-tile");
        RestoreTxn.ApplyResult result =
                RestoreTxn.apply(
                        base,
                        txn,
                        stage,
                        () -> true,
                        RestoreTxn.NO_HOOKS,
                        failAt("after-live-swap"));
        assertFalse(result.ok);
        assertTrue(result.rolledBack);
        assertFalse(new File(base, "photo.jpg").exists());
        assertFalse(new File(base, TileArtFiles.DIR).exists());
        assertFalse(RestoreTxn.markerFile(base).exists());
    }

    @Test
    public void stagedSymlinkEntryIsRejectedAndOldAssetsRestored() throws Exception {
        String txn = RestoreTxn.newTxn();
        live(base, "old-photo", "old.img", "old-tile");
        File stage = stage(base, txn, "new-photo", null, null);
        File stagedTiles = new File(stage, TileArtFiles.DIR);
        assertTrue(stagedTiles.mkdirs());
        Files.createSymbolicLink(
                new File(stagedTiles, "evil.img").toPath(),
                new File(base, "photo.jpg").toPath());
        RestoreTxn.ApplyResult result =
                RestoreTxn.apply(base, txn, stage, () -> true, RestoreTxn.NO_HOOKS);
        assertFalse(result.ok);
        assertTrue(result.rolledBack);
        assertFalse(result.needsRecovery);
        assertEquals("old-photo", read(new File(base, "photo.jpg")));
        assertEquals("old-tile", trackedTxn(base));
        assertFalse(RestoreTxn.markerFile(base).exists());
        assertFalse(stage.exists());
        assertFalse(RestoreTxn.rollbackDir(base, txn).exists());
    }

    @Test
    public void rollbackFailureKeepsMarkerAndRecoveryRestoresOld() throws Exception {
        String txn = RestoreTxn.newTxn();
        live(base, "old-photo", "old.img", "old-tile");
        File stage = stage(base, txn, "new-photo", "new.img", "new-tile");
        RestoreTxn.ApplyResult result =
                RestoreTxn.apply(
                        base,
                        txn,
                        stage,
                        () -> true,
                        RestoreTxn.NO_HOOKS,
                        failAt("copy-new-photo", "rollback-copy-photo"));
        assertFalse(result.ok);
        assertFalse(result.rolledBack);
        assertTrue(result.needsRecovery);
        assertTrue(RestoreTxn.markerFile(base).exists());
        assertTrue(RestoreTxn.rollbackDir(base, txn).isDirectory());
        assertTrue(stage.isDirectory());

        RestoreTxn.RecoverResult recovered = RestoreTxn.recover(base, "", null);
        assertTrue(recovered.hadMarker);
        assertFalse(recovered.committed);
        assertTrue(recovered.restoredOld);
        assertFalse(recovered.needsRecovery);
        assertEquals("old-photo", read(new File(base, "photo.jpg")));
        assertEquals("old-tile", trackedTxn(base));
        assertFalse(new File(base, TileArtFiles.DIR + "/new.img").exists());
        assertFalse(RestoreTxn.markerFile(base).exists());
        assertFalse(stage.exists());
        assertFalse(RestoreTxn.rollbackDir(base, txn).exists());
    }

    @Test
    public void commitFalseOrExceptionRollsBackOldAssets() throws Exception {
        for (boolean throwsException : new boolean[] {false, true}) {
            RestoreTxn.deleteTree(base);
            assertTrue(base.mkdirs());
            String txn = RestoreTxn.newTxn();
            live(base, "old-photo", "old.img", "old-tile");
            File stage = stage(base, txn, "new-photo", "new.img", "new-tile");
            RestoreTxn.Commit commit =
                    () -> {
                        if (throwsException) throw new Exception("disk full");
                        return false;
                    };
            RestoreTxn.ApplyResult result =
                    RestoreTxn.apply(base, txn, stage, commit, RestoreTxn.NO_HOOKS);
            assertFalse(result.ok);
            assertFalse(result.committed);
            assertTrue(result.commitFailed);
            assertTrue(result.rolledBack);
            assertFalse(result.needsRecovery);
            assertEquals("old-photo", read(new File(base, "photo.jpg")));
            assertEquals("old-tile", trackedTxn(base));
            assertFalse(RestoreTxn.markerFile(base).exists());
            assertFalse(stage.exists());
            assertFalse(RestoreTxn.rollbackDir(base, txn).exists());
        }
    }

    @Test
    public void killAfterCommitRecoveryKeepsNewAssetsAndClearsTxn() throws Exception {
        String txn = RestoreTxn.newTxn();
        live(base, "old-photo", "old.img", "old-tile");
        File stage = stage(base, txn, "new-photo", "new.img", "new-tile");
        boolean[] cleared = {false};
        RestoreTxn.Faults kills =
                point -> {
                    if ("after-commit".equals(point)) throw new RestoreTxn.Kill();
                };
        try {
            RestoreTxn.apply(base, txn, stage, () -> true, RestoreTxn.NO_HOOKS, kills);
            fail("simulated kill should escape");
        } catch (RestoreTxn.Kill expected) {
        }
        assertEquals("new-photo", read(new File(base, "photo.jpg")));
        assertEquals("new-tile", read(new File(base, TileArtFiles.DIR + "/new.img")));
        assertTrue(RestoreTxn.markerFile(base).exists());
        assertTrue(RestoreTxn.rollbackDir(base, txn).isDirectory());
        RestoreTxn.RecoverResult recovered =
                RestoreTxn.recover(base, txn, () -> cleared[0] = true);
        assertTrue(recovered.hadMarker);
        assertTrue(recovered.committed);
        assertFalse(recovered.restoredOld);
        assertFalse(recovered.needsRecovery);
        assertTrue(cleared[0]);
        assertEquals("new-photo", read(new File(base, "photo.jpg")));
        assertEquals("new-tile", read(new File(base, TileArtFiles.DIR + "/new.img")));
        assertFalse(new File(base, TileArtFiles.DIR + "/old.img").exists());
        assertFalse(RestoreTxn.markerFile(base).exists());
        assertFalse(stage.exists());
        assertFalse(RestoreTxn.rollbackDir(base, txn).exists());
    }

    @Test
    public void killMidSwapRecoveryRestoresOldAssets() throws Exception {
        String txn = RestoreTxn.newTxn();
        live(base, "old-photo", "old.img", "old-tile");
        File stage = stage(base, txn, "new-photo", "new.img", "new-tile");
        RestoreTxn.Faults kills =
                point -> {
                    if ("copy-new-tile".equals(point)) throw new RestoreTxn.Kill();
                };
        try {
            RestoreTxn.apply(base, txn, stage, () -> true, RestoreTxn.NO_HOOKS, kills);
            fail("simulated kill should escape");
        } catch (RestoreTxn.Kill expected) {
        }
        assertEquals("new-photo", read(new File(base, "photo.jpg")));
        assertEquals(RestoreTxn.SWAPPING, RestoreTxn.readMarker(base).state);
        RestoreTxn.RecoverResult recovered = RestoreTxn.recover(base, "", null);
        assertTrue(recovered.hadMarker);
        assertFalse(recovered.committed);
        assertTrue(recovered.restoredOld);
        assertEquals("old-photo", read(new File(base, "photo.jpg")));
        assertEquals("old-tile", trackedTxn(base));
        assertFalse(new File(base, TileArtFiles.DIR + "/new.img").exists());
        assertFalse(RestoreTxn.markerFile(base).exists());
        assertFalse(stage.exists());
        assertFalse(RestoreTxn.rollbackDir(base, txn).exists());
    }

    @Test
    public void killAfterStagedMarkerLeavesLiveUntouchedOnRecovery() throws Exception {
        String txn = RestoreTxn.newTxn();
        live(base, "old-photo", "old.img", "old-tile");
        File stage = stage(base, txn, "new-photo", "new.img", "new-tile");
        try {
            RestoreTxn.apply(
                    base,
                    txn,
                    stage,
                    () -> true,
                    RestoreTxn.NO_HOOKS,
                    point -> {
                        if ("after-marker-staged".equals(point)) throw new RestoreTxn.Kill();
                    });
            fail("kill expected");
        } catch (RestoreTxn.Kill expected) {
        }
        RestoreTxn.RecoverResult recovered = RestoreTxn.recover(base, "", null);
        assertTrue(recovered.hadMarker);
        assertFalse(recovered.committed);
        assertFalse(recovered.restoredOld);
        assertFalse(recovered.needsRecovery);
        assertEquals("old-photo", read(new File(base, "photo.jpg")));
        assertEquals("old-tile", trackedTxn(base));
        assertFalse(RestoreTxn.markerFile(base).exists());
        assertFalse(stage.exists());
        assertFalse(RestoreTxn.rollbackDir(base, txn).exists());
    }

    @Test
    public void recoveryRetriesAfterFailureAndSweepsOrphansOnly() throws Exception {
        String txn = RestoreTxn.newTxn();
        live(base, "old-photo", "old.img", "old-tile");
        File stage = stage(base, txn, "new-photo", "new.img", "new-tile");
        try {
            RestoreTxn.apply(
                    base,
                    txn,
                    stage,
                    () -> true,
                    RestoreTxn.NO_HOOKS,
                    point -> {
                        if ("copy-new-photo".equals(point)) throw new RestoreTxn.Kill();
                    });
            fail("kill expected");
        } catch (RestoreTxn.Kill expected) {
        }
        RestoreTxn.RecoverResult failed = RestoreTxn.recover(base, "", null, failAt("recover-restore-old"));
        assertTrue(failed.needsRecovery);
        assertTrue(RestoreTxn.markerFile(base).exists());
        RestoreTxn.RecoverResult ok = RestoreTxn.recover(base, "", null);
        assertTrue(ok.restoredOld);
        assertFalse(ok.needsRecovery);
        assertEquals("old-photo", read(new File(base, "photo.jpg")));
        assertEquals("old-tile", trackedTxn(base));
    }

    @Test
    public void recoverySweepsOrphansAndKeepsUnrelatedFiles() throws Exception {
        live(base, "old-photo", null, null);
        write(new File(base, "keep.txt"), "keep");
        write(new File(base, "backup.tmp"), "old");
        File orphanStage = new File(base, RestoreTxn.stageName(RestoreTxn.newTxn()));
        File orphanOld = new File(base, RestoreTxn.oldName(RestoreTxn.newTxn()));
        File orphanTmp = new File(base, RestoreTxn.tempName(RestoreTxn.newTxn()));
        assertTrue(orphanStage.mkdirs());
        assertTrue(orphanOld.mkdirs());
        write(orphanTmp, "temp");
        RestoreTxn.RecoverResult result = RestoreTxn.recover(base, "", null);
        assertFalse(result.hadMarker);
        assertFalse(orphanStage.exists());
        assertFalse(orphanOld.exists());
        assertFalse(orphanTmp.exists());
        assertFalse(new File(base, "backup.tmp").exists());
        assertTrue(new File(base, "keep.txt").isFile());
        assertEquals("old-photo", read(new File(base, "photo.jpg")));
    }

    @Test
    public void discardStageOnlyDeletesOwnUnownedTxn() throws Exception {
        String oldTxn = RestoreTxn.newTxn(), activeTxn = RestoreTxn.newTxn();
        File oldStage = stage(base, oldTxn, "old", null, null);
        File activeStage = stage(base, activeTxn, "new", null, null);
        assertTrue(RestoreTxn.writeMarker(base, new RestoreTxn.Marker(activeTxn, RestoreTxn.STAGED)));
        // A late discard from a destroyed Activity must not touch the newer active stage.
        assertTrue(RestoreTxn.discardStage(base, oldTxn));
        assertFalse(oldStage.exists());
        assertFalse(RestoreTxn.discardStage(base, activeTxn));
        assertTrue(activeStage.isDirectory());
        assertTrue(RestoreTxn.markerFile(base).exists());
        // invalid txn returns false (no path traversal)
        assertFalse(RestoreTxn.discardStage(base, "../evil"));
    }

    @Test
    public void markerParsingIsStrict() throws Exception {
        String txn = RestoreTxn.newTxn();
        String good = RestoreTxn.formatMarker(new RestoreTxn.Marker(txn, RestoreTxn.STAGED));
        assertEquals(txn, RestoreTxn.parseMarker(good).txn);
        assertNull(RestoreTxn.parseMarker(good.substring(0, good.length() - 1)));
        assertNull(RestoreTxn.parseMarker(good.replace("state=staged", "state=other")));
        assertNull(RestoreTxn.parseMarker(good.replace("txn=", "txn=x")));
        assertNull(RestoreTxn.parseMarker("txn=not-a-uuid\nstage=backup_stage_x\nrollback=backup_old_x\nstate=staged\n"));
        assertNull(RestoreTxn.parseMarker(""));
    }
}
