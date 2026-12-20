package dev.madusha.shangos;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class TileArtFilesTest {
    @Test
    public void capsMatchTheBrief() {
        assertEquals(4L * 1024 * 1024, TileArtFiles.MAX_IMPORT_BYTES);
        assertEquals(16_000_000L, TileArtFiles.MAX_PIXELS);
        assertEquals(640, TileArtFiles.MAX_WIDTH);
    }

    @Test
    public void packageValidationRejectsTraversalAndInvalidNames() {
        assertTrue(TileArtFiles.validPackage("com.example.app"));
        assertTrue(TileArtFiles.validPackage("com.example_2.app"));
        assertTrue(TileArtFiles.validPackage("android"));
        for (String bad :
                new String[] {
                    null,
                    "",
                    ".",
                    "..",
                    "../com.example",
                    "com/example",
                    "com\\example",
                    "com..example",
                    ".com.example",
                    "com.example.",
                    "com.exa mple",
                    "com.example\n",
                    "com.2example",
                    "com.example.2bad",
                    "com.example/../other",
                    "com.exämple",
                    repeat("a", 256)
                }) {
            assertFalse(String.valueOf(bad), TileArtFiles.validPackage(bad));
        }
    }

    @Test
    public void fileNamesAreStableSafeHashesInsideTheDirectory() throws Exception {
        String name = TileArtFiles.fileName("com.example.app");
        assertNotNull(name);
        assertEquals(64 + TileArtFiles.EXT.length(), name.length());
        assertTrue(name.matches("[0-9a-f]{64}\\.img"));
        assertEquals(name, TileArtFiles.fileName("com.example.app"));
        assertNotEquals(name, TileArtFiles.fileName("com.example.other"));
        assertNull(TileArtFiles.fileName("../com.example"));
        assertNull(TileArtFiles.fileName(null));

        File dir = Files.createTempDirectory("tile-art-test").toFile();
        File target = TileArtFiles.child(dir, "com.example.app");
        assertNotNull(target);
        assertNotNull(TileArtFiles.tempChild(dir, "com.example.app"));
        assertTrue(TileArtFiles.isInside(dir, target));
        assertEquals(dir.getCanonicalPath(), target.getParentFile().getCanonicalPath());
        assertTrue(target.getName().endsWith(".img"));
        assertTrue(TileArtFiles.tempChild(dir, "com.example.app").getName().endsWith(".tmp"));
        assertNull(TileArtFiles.child(dir, "../com.example"));
        assertNull(TileArtFiles.tempChild(dir, "com/example"));
        assertFalse(TileArtFiles.isInside(dir, new File(dir.getParentFile(), "outside.img")));
    }

    @Test
    public void readCappedRejectsByStreamLengthNotClaims() throws Exception {
        byte[] four = "abcd".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(four, TileArtFiles.readCapped(new ByteArrayInputStream(four), 4));
        assertNull(TileArtFiles.readCapped(new ByteArrayInputStream(four), 3));
        assertArrayEquals(
                new byte[0], TileArtFiles.readCapped(new ByteArrayInputStream(new byte[0]), 4));
        assertNull(TileArtFiles.readCapped(null, 4));
        // The stream's own available() claim cannot make an oversized read pass.
        ByteArrayInputStream claiming =
                new ByteArrayInputStream("abcdef".getBytes(StandardCharsets.UTF_8)) {
                    @Override
                    public synchronized int available() {
                        return 1;
                    }
                };
        assertNull(TileArtFiles.readCapped(claiming, 4));
    }

    @Test
    public void boundsRejectHugeAndDegenerateDimensions() {
        assertTrue(TileArtFiles.validBounds(640, 360));
        assertTrue(TileArtFiles.validBounds(4000, 4000));
        assertFalse(TileArtFiles.validBounds(4000, 4001));
        assertFalse(TileArtFiles.validBounds(0, 100));
        assertFalse(TileArtFiles.validBounds(-1, 100));
        assertFalse(TileArtFiles.validBounds(100, 0));
        assertFalse(TileArtFiles.validBounds(TileArtFiles.MAX_SIDE + 1, 1));
        assertFalse(TileArtFiles.validBounds(1, TileArtFiles.MAX_SIDE + 1));
    }

    @Test
    public void cropAndTargetIsCentred16by9AndNeverUpscales() {
        int[] landscape = TileArtFiles.cropAndTarget(4000, 3000, 640);
        assertArrayEquals(new int[] {4000, 2250, 0, 375, 640, 360}, landscape);
        int[] square = TileArtFiles.cropAndTarget(100, 100, 640);
        assertArrayEquals(new int[] {100, 56, 0, 22, 100, 56}, square);
        int[] wide = TileArtFiles.cropAndTarget(8000, 400, 640);
        assertArrayEquals(new int[] {711, 400, 3644, 0, 640, 360}, wide);
        int[] portrait = TileArtFiles.cropAndTarget(600, 1200, 640);
        assertArrayEquals(new int[] {600, 337, 0, 431, 600, 337}, portrait);
        assertNull(TileArtFiles.cropAndTarget(0, 100, 640));
        assertNull(TileArtFiles.cropAndTarget(100, 100, 0));
    }

    private static String repeat(String s, int n) {
        StringBuilder b = new StringBuilder(n);
        for (int i = 0; i < n; i++) b.append(s);
        return b.toString();
    }
}
