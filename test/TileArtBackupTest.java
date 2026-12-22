package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class TileArtBackupTest {
    private File base;

    @Before
    public void setUp() throws Exception {
        base = Files.createTempDirectory("shangos-tile-backup").toFile();
    }

    @After
    public void tearDown() {
        RestoreTxn.deleteTree(base);
    }

    private static void write(File file, String text) throws Exception {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static String read(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    @Test
    public void exportPrefersTheProfileThenAnUnmigratedLegacyFile() throws Exception {
        File root = new File(base, TileArtFiles.DIR);
        String mine = TileArtFiles.fileName("com.example.mine");
        String shared = TileArtFiles.fileName("com.example.shared");
        write(new File(new File(root, "me"), mine), "me-copy");
        write(new File(root, shared), "legacy-copy");
        assertEquals(
                new File(new File(root, "me"), mine).getCanonicalFile(),
                TileArtBackup.fileFor(root, "me", mine).getCanonicalFile());
        assertEquals(
                new File(root, shared).getCanonicalFile(),
                TileArtBackup.fileFor(root, "me", shared).getCanonicalFile());
        assertNull("another profile's file is never exported as this one",
                TileArtBackup.fileFor(root, "kid", mine));
        assertNull(TileArtBackup.fileFor(root, "me", "../evil.img"));
        assertNull(TileArtBackup.fileFor(null, "me", mine));
    }

    @Test
    public void restoreMergeKeepsEveryOtherProfileAndOnlyReplacesTheOwner() throws Exception {
        File root = new File(base, TileArtFiles.DIR);
        String meOld = TileArtFiles.fileName("com.example.meold");
        String kidArt = TileArtFiles.fileName("com.example.kid");
        String shared = TileArtFiles.fileName("com.example.shared");
        write(new File(new File(root, "me"), meOld), "old-me");
        write(new File(new File(root, "kid"), kidArt), "kid-art");
        write(new File(root, shared), "legacy");

        File stage = new File(base, "stage");
        String meNew = TileArtFiles.fileName("com.example.menew");
        write(new File(new File(new File(stage, TileArtFiles.DIR), "me"), meNew), "restored-me");

        TileArtBackup.mergeIntoStage(base, stage, "me", "kid");

        File stagedRoot = new File(stage, TileArtFiles.DIR);
        assertTrue(new File(new File(stagedRoot, "me"), meNew).isFile());
        assertFalse("the restored profile's old picture is replaced",
                new File(new File(stagedRoot, "me"), meOld).exists());
        assertEquals("kid-art", read(new File(new File(stagedRoot, "kid"), kidArt)));
        assertEquals("a shared 0.9 file is kept with the current profile",
                "legacy", read(new File(new File(stagedRoot, "kid"), shared)));
    }

    private File stagedRoot() { return new File(new File(base, "stage"), TileArtFiles.DIR); }

    @Test
    public void restoringTheCurrentProfileDoesNotKeepItsUnmigratedLegacyFiles() throws Exception {
        File root = new File(base, TileArtFiles.DIR);
        String shared = TileArtFiles.fileName("com.example.shared");
        write(new File(root, shared), "legacy");
        File stage = new File(base, "stage");
        TileArtBackup.mergeIntoStage(base, stage, "me", "me");
        File stagedRoot = new File(stage, TileArtFiles.DIR);
        assertTrue(stagedRoot.isDirectory());
        assertFalse(new File(new File(stagedRoot, "me"), shared).exists());
    }
}
