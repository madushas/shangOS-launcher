package dev.madusha.shangos;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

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
                    repeat("a", 256),
                    "a." + repeat("b", 254)
                }) {
            assertFalse(String.valueOf(bad), TileArtFiles.validPackage(bad));
        }
        String longest = "a." + repeat("b", 253);
        assertEquals(255, longest.length());
        assertTrue(TileArtFiles.validPackage(longest));
        assertNotNull(TileArtFiles.fileName(longest));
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
        assertFalse(TileArtFiles.isInside(dir, dir.getParentFile()));
    }

    @Test
    public void canonicalPrefixDoesNotAcceptSiblingDirectory() throws Exception {
        File parent = Files.createTempDirectory("tile-art-prefix").toFile();
        File dir = new File(parent, "art");
        File sibling = new File(parent, "art2");
        assertTrue(dir.mkdirs());
        assertTrue(sibling.mkdirs());
        File inside = new File(dir, "x.img");
        File outside = new File(sibling, "x.img");
        assertTrue(inside.createNewFile());
        assertTrue(outside.createNewFile());
        assertTrue(TileArtFiles.isInside(dir, inside));
        assertFalse(TileArtFiles.isInside(dir, outside));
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
    public void readCappedPropagatesIoErrorsAfterPartialRead() {
        InputStream partial =
                new InputStream() {
                    private int calls;

                    @Override
                    public int read() throws IOException {
                        throw new IOException("single");
                    }

                    @Override
                    public int read(byte[] b, int off, int len) throws IOException {
                        if (calls++ == 0) {
                            b[off] = 1;
                            b[off + 1] = 2;
                            return 2;
                        }
                        throw new IOException("boom");
                    }
                };
        try {
            TileArtFiles.readCapped(partial, 16);
            fail("expected IOException");
        } catch (IOException expected) {
            assertEquals("boom", expected.getMessage());
        }
    }

    @Test
    public void boundsRejectHugeAndDegenerateDimensions() {
        assertTrue(TileArtFiles.validBounds(640, 360));
        assertTrue(TileArtFiles.validBounds(4000, 4000));
        assertFalse(TileArtFiles.validBounds(4000, 4001));
        assertFalse(TileArtFiles.validBounds(0, 100));
        assertFalse(TileArtFiles.validBounds(-1, 100));
        assertFalse(TileArtFiles.validBounds(100, 0));
        assertTrue(TileArtFiles.validBounds(TileArtFiles.MAX_SIDE, 1));
        assertTrue(TileArtFiles.validBounds(1, TileArtFiles.MAX_SIDE));
        assertTrue(TileArtFiles.validBounds(640, 25_000)); // exactly MAX_PIXELS = 16,000,000
        assertFalse(TileArtFiles.validBounds(640, 25_001));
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
        assertArrayEquals(new int[] {1, 1, 0, 0, 1, 1}, TileArtFiles.cropAndTarget(1, 1, 640));
        assertArrayEquals(
                new int[] {1920, 1080, 0, 0, 640, 360},
                TileArtFiles.cropAndTarget(1920, 1080, 640));
        assertArrayEquals(
                new int[] {640, 360, 0, 0, 640, 360},
                TileArtFiles.cropAndTarget(640, 360, 640));
        assertArrayEquals(
                new int[] {320, 180, 0, 0, 320, 180},
                TileArtFiles.cropAndTarget(320, 180, 640));
        assertNull(TileArtFiles.cropAndTarget(0, 100, 640));
        assertNull(TileArtFiles.cropAndTarget(100, 100, 0));
    }

    @Test
    public void profileDirectoriesAreCanonicalAndRejectTraversal() throws Exception {
        File root = Files.createTempDirectory("shangos-tile-art").toFile();
        try {
            File me = TileArtFiles.profileDir(root, "me");
            assertNotNull(me);
            assertEquals(new File(root, "me").getCanonicalFile(), me);
            assertEquals(
                    new File(me, TileArtFiles.fileName("com.example.app")).getCanonicalFile(),
                    TileArtFiles.child(me, "com.example.app").getCanonicalFile());
            File kid = TileArtFiles.profileDir(root, "kid_1-a");
            assertNotNull(kid);
            assertNotEquals(me, kid);
            for (String bad :
                    new String[] {null, "", ".", "..", "../me", "me/../kid", "ME", "a.b", "me "}) {
                assertNull(String.valueOf(bad), TileArtFiles.profileDir(root, bad));
            }
            // A symlinked profile directory that resolves outside the root is refused.
            File outside = Files.createTempDirectory("shangos-outside").toFile();
            File link = new File(root, "kid");
            assertTrue(Files.createSymbolicLink(link.toPath(), outside.toPath()) != null);
            assertNull(TileArtFiles.profileDir(root, "kid"));
        } finally {
            RestoreTxn.deleteTree(root);
        }
    }

    @Test
    public void storedFileNamesAreStrictLowercaseHashPlusExtension() {
        assertTrue(TileArtFiles.validFileName(TileArtFiles.fileName("com.example.app")));
        String name = TileArtFiles.fileName("com.example.app");
        assertFalse(TileArtFiles.validFileName(name.toUpperCase(Locale.ROOT)));
        assertFalse(TileArtFiles.validFileName(name.substring(1)));
        assertFalse(TileArtFiles.validFileName("x".repeat(64) + TileArtFiles.EXT));
        assertFalse(TileArtFiles.validFileName("../" + name));
        assertFalse(TileArtFiles.validFileName(null));
    }

    private static String repeat(String s, int n) {
        StringBuilder b = new StringBuilder(n);
        for (int i = 0; i < n; i++) b.append(s);
        return b.toString();
    }
}
