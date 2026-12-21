package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.Random;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Seeded cap and boundary tests for the existing image bounds/stream cap helpers and the backup
 * archive/format parsers (archive total/entry/per-file caps, zip-bomb declared-vs-actual sizes,
 * malformed streams). Icon-pack parsing does not exist in 0.9; it is deferred to 1.0 and its
 * planned caps (bounded XML/size/entries) will get tests alongside that parser when implemented.
 */
public class PropertyCapsTest {
    private static final int ITERATIONS = 150;

    private static class GeneratedStream extends InputStream {
        final long total;
        long pos;

        GeneratedStream(long total) {
            this.total = total;
        }

        @Override
        public int read() {
            if (pos >= total) return -1;
            return (int) (pos++ & 0x7F);
        }

        @Override
        public int read(byte[] b, int off, int len) {
            if (pos >= total) return -1;
            if (len <= 0) return 0;
            int n = (int) Math.min(len, total - pos);
            for (int i = 0; i < n; i++) b[off + i] = (byte) (pos++ & 0x7F);
            return n;
        }
    }

    private static boolean generatedExpected(int width, int height, boolean sideCap) {
        if (width <= 0 || height <= 0) return false;
        if ((long) width * height > Images.MAX_PIXELS) return false;
        if (sideCap && (width > TileArtFiles.MAX_SIDE || height > TileArtFiles.MAX_SIDE))
            return false;
        return true;
    }

    private static int[] boundaryDimension(Random rng) {
        int[] special = {
            Integer.MIN_VALUE,
            -32768,
            -1,
            0,
            1,
            2,
            639,
            640,
            480,
            4000,
            25000,
            25001,
            32767,
            32768,
            32769,
            Integer.MAX_VALUE
        };
        if (rng.nextInt(3) == 0)
            return new int[] {
                special[rng.nextInt(special.length)], special[rng.nextInt(special.length)]
            };
        int width = rng.nextInt(40000) - 2000;
        int height = rng.nextInt(40000) - 2000;
        return new int[] {width, height};
    }

    @Test
    public void imageAndTileArtBoundsAndCapsSeeded() throws Exception {
        assertEquals(16_000_000L, Images.MAX_PIXELS);
        assertEquals(TileArtFiles.MAX_PIXELS, Images.MAX_PIXELS);
        Random rng = new Random(0x1A46E5L);
        for (int iter = 0; iter < 2 * ITERATIONS; iter++) {
            int[] p = boundaryDimension(rng);
            int width = p[0], height = p[1];
            assertEquals(
                    width + "x" + height,
                    generatedExpected(width, height, false),
                    Images.validBounds(width, height));
            assertEquals(
                    width + "x" + height,
                    generatedExpected(width, height, true),
                    TileArtFiles.validBounds(width, height));
        }
        assertTrue(Images.validBounds(1, (int) Images.MAX_PIXELS));
        assertFalse(Images.validBounds(1, (int) Images.MAX_PIXELS + 1));
        assertFalse(Images.validBounds(Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertFalse(Images.validBounds(0, 1));
        assertFalse(Images.validBounds(1, 0));
        assertFalse(Images.validBounds(-1, 1));
        assertTrue(TileArtFiles.validBounds(640, 25_000));
        assertFalse(TileArtFiles.validBounds(640, 25_001));
        assertFalse(TileArtFiles.validBounds(TileArtFiles.MAX_SIDE + 1, 1));
        assertFalse(TileArtFiles.validBounds(1, TileArtFiles.MAX_SIDE + 1));

        // readCapped honours streamed length, not declarations, across random small caps/streams.
        for (int iter = 0; iter < ITERATIONS; iter++) {
            int cap = rng.nextInt(2048);
            long length = rng.nextInt(cap + 200);
            GeneratedStream in = new GeneratedStream(length);
            byte[] data = TileArtFiles.readCapped(in, cap);
            if (length <= cap) {
                assertNotNull("length " + length + " cap " + cap, data);
                assertEquals(length, data.length);
                for (int i = 0; i < data.length; i++) assertEquals((byte) (i & 0x7F), data[i]);
            } else {
                assertNull("length " + length + " cap " + cap, data);
            }
        }
        assertNull(TileArtFiles.readCapped(new GeneratedStream(1), -1));
        assertNull(TileArtFiles.readCapped(null, 10));
        assertArrayEquals(new byte[0], TileArtFiles.readCapped(new GeneratedStream(0), 0));
        // The exact 4 MB import cap is accepted; one byte more is refused without trusting
        // available()/Content-Length claims.
        byte[] atCap =
                TileArtFiles.readCapped(
                        new GeneratedStream(TileArtFiles.MAX_IMPORT_BYTES),
                        TileArtFiles.MAX_IMPORT_BYTES);
        assertNotNull(atCap);
        assertEquals(TileArtFiles.MAX_IMPORT_BYTES, atCap.length);
        assertNull(
                TileArtFiles.readCapped(
                        new GeneratedStream(TileArtFiles.MAX_IMPORT_BYTES + 1),
                        TileArtFiles.MAX_IMPORT_BYTES));
        InputStream claimingOver =
                new GeneratedStream(100) {
                    @Override
                    public synchronized int available() {
                        return 1;
                    }
                };
        assertNull(TileArtFiles.readCapped(claimingOver, 99));
        InputStream claimingAt =
                new GeneratedStream(100) {
                    @Override
                    public synchronized int available() {
                        return 1;
                    }
                };
        assertEquals(100, TileArtFiles.readCapped(claimingAt, 100).length);
    }

    private static byte[] rawZip(String[] names, byte[][] values) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < names.length; i++) {
                zip.putNextEntry(new ZipEntry(names[i]));
                if (values[i] != null) zip.write(values[i]);
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static int le16(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8);
    }

    private static long le32(byte[] b, int p) {
        return (le16(b, p) & 0xFFFFL) | (((long) le16(b, p + 2)) << 16);
    }

    private static void put32(byte[] b, int p, long value) {
        for (int i = 0; i < 4; i++) b[p + i] = (byte) ((value >>> (8 * i)) & 0xFF);
    }

    /**
     * Patches a central-directory entry's declared uncompressed size, leaving the payload alone.
     */
    private static byte[] patchCentralUncompressedSize(
            byte[] archive, String entryName, long size) {
        int eocd = -1;
        for (int i = archive.length - 22; i >= 0; i--) {
            if (le32(archive, i) == 101010256L) {
                int comment = le16(archive, i + 20);
                if (i + 22 + comment == archive.length) {
                    eocd = i;
                    break;
                }
            }
        }
        assertTrue("EOCD missing", eocd >= 0);
        int count = le16(archive, eocd + 10);
        int p = (int) le32(archive, eocd + 16);
        for (int index = 0; index < count; index++) {
            assertEquals(33639248L, le32(archive, p));
            int nameLen = le16(archive, p + 28);
            int extraLen = le16(archive, p + 30);
            int commentLen = le16(archive, p + 32);
            String name = new String(archive, p + 46, nameLen, StandardCharsets.UTF_8);
            if (entryName.equals(name)) {
                put32(archive, p + 24, size);
                return archive;
            }
            p += 46 + nameLen + extraLen + commentLen;
        }
        fail("entry not found: " + entryName);
        return archive;
    }

    @Test
    public void backupFormatAndArchiveCapsSeeded() throws Exception {
        assertEquals(1, BackupFormat.FORMAT);
        assertEquals(10L << 20, BackupFormat.MAX_ARCHIVE_BYTES);
        assertEquals(50, BackupFormat.MAX_ENTRIES);
        assertEquals(64 * 1024, BackupFormat.MAX_PREFS_BYTES);
        assertEquals(16 * 1024, BackupFormat.MAX_MANIFEST_BYTES);
        assertEquals(24L << 20, BackupFormat.MAX_PHOTO_BYTES);
        assertEquals(4L << 20, BackupFormat.MAX_TILE_ART_BYTES);
        assertEquals(TileArtFiles.MAX_IMPORT_BYTES, BackupFormat.MAX_TILE_ART_BYTES);
        Random rng = new Random(0xCA95L);

        // Settings text: exactly MAX_PREFS_BYTES is accepted, one byte more is rejected.
        String prefix = "p.me.name=s:";
        int exactLen = BackupFormat.MAX_PREFS_BYTES - prefix.length() - 1;
        TreeMap<String, Object> exact = new TreeMap<>();
        exact.put("p.me.name", "a".repeat(exactLen));
        String text = BackupFormat.encodeSettings(exact);
        assertEquals(BackupFormat.MAX_PREFS_BYTES, text.length());
        assertEquals(exact, BackupFormat.decodeSettings(text));
        TreeMap<String, Object> over = new TreeMap<>();
        over.put("p.me.name", "a".repeat(exactLen + 1));
        try {
            BackupFormat.encodeSettings(over);
            fail("settings one byte over cap should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.getMessage().contains("too large"));
        }
        for (int iter = 0; iter < 20; iter++) {
            String huge = "a".repeat(BackupFormat.MAX_PREFS_BYTES + 1 + rng.nextInt(100));
            try {
                BackupFormat.decodeSettings(huge);
                fail("over-cap settings text should fail");
            } catch (BackupFormat.Invalid e) {
            }
            try {
                BackupFormat.parseManifest(huge);
                fail("over-cap manifest should fail");
            } catch (BackupFormat.Invalid e) {
            }
        }

        // Manifest asset count cap: 48 assets allowed (with manifest + settings = 50 entries),
        // 49 asset lines rejected.
        ArrayList<String> assets = new ArrayList<>();
        for (int i = 0; i < BackupFormat.MAX_ENTRIES - 2; i++)
            assets.add(
                    BackupFormat.TILE_ENTRY_PREFIX
                            + String.format(Locale.ROOT, "%064x", i + 1L)
                            + TileArtFiles.EXT);
        BackupFormat.Manifest maxManifest = BackupFormat.manifest("0.9.4", Prefs.SCHEMA, assets);
        assertEquals(
                BackupFormat.MAX_ENTRIES - 2,
                BackupFormat.parseManifest(BackupFormat.manifestText(maxManifest)).assets.size());
        ArrayList<String> tooManyAssets = new ArrayList<>(assets);
        tooManyAssets.add(BackupFormat.PHOTO);
        try {
            BackupFormat.manifest("0.9.4", Prefs.SCHEMA, tooManyAssets);
            fail("49 assets should fail");
        } catch (BackupFormat.Invalid e) {
        }
        StringBuilder manyLines = new StringBuilder("format=1\napp=1\nschema=4\n");
        for (int i = 0; i < BackupFormat.MAX_ENTRIES - 1; i++)
            manyLines
                    .append("asset=")
                    .append(
                            BackupFormat.TILE_ENTRY_PREFIX
                                    + String.format(Locale.ROOT, "%064x", i + 1L)
                                    + TileArtFiles.EXT)
                    .append('\n');
        try {
            BackupFormat.parseManifest(manyLines.toString());
            fail("49 asset lines should fail");
        } catch (BackupFormat.Invalid expected) {
        }

        // Archive entry count cap (randomly 51..60 entries) is rejected before allocation.
        for (int iter = 0; iter < 10; iter++) {
            int entries = BackupFormat.MAX_ENTRIES + 1 + rng.nextInt(10);
            String[] names = new String[entries];
            byte[][] values = new byte[entries][];
            for (int i = 0; i < entries; i++) {
                names[i] =
                        BackupFormat.TILE_ENTRY_PREFIX
                                + String.format(Locale.ROOT, "%064x", i + 1L)
                                + TileArtFiles.EXT;
                values[i] = new byte[] {1};
            }
            try {
                BackupFormat.readArchive(new ByteArrayInputStream(rawZip(names, values)));
                fail("too many entries should fail");
            } catch (BackupFormat.Invalid e) {
                assertTrue(e.getMessage().contains("too many"));
            }
        }

        // Archive total cap via a lazy stream and copyCapped, without a huge source allocation.
        try {
            BackupFormat.copyCapped(
                    new GeneratedStream(BackupFormat.MAX_ARCHIVE_BYTES + 1),
                    new OutputStream() {
                        @Override
                        public void write(int b) {}

                        @Override
                        public void write(byte[] b, int off, int len) {}
                    },
                    BackupFormat.MAX_ARCHIVE_BYTES);
            fail("copyCapped over archive cap should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.getMessage().contains("too large"));
        }
        try {
            BackupFormat.readArchive(new GeneratedStream(BackupFormat.MAX_ARCHIVE_BYTES + 1));
            fail("readArchive over archive cap should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.getMessage().contains("too large"));
        }
        try {
            BackupFormat.readArchive(new GeneratedStream(BackupFormat.MAX_ARCHIVE_BYTES - 1));
            fail("garbage under the cap should be damaged");
        } catch (BackupFormat.Invalid | IOException expected) {
        }

        // Zip-bomb-like: highly compressed zeros whose total uncompressed size exceeds the archive
        // cap; the compressed archive is tiny, so declared compressed size cannot excuse it.
        String photoManifest = "format=1\napp=1\nschema=4\nasset=photo.jpg\n";
        byte[] photoBomb = new byte[11 << 20];
        byte[] bomb =
                rawZip(
                        new String[] {
                            BackupFormat.MANIFEST, BackupFormat.SETTINGS, BackupFormat.PHOTO
                        },
                        new byte[][] {
                            photoManifest.getBytes(StandardCharsets.UTF_8),
                            "photo=b:true\n".getBytes(StandardCharsets.UTF_8),
                            photoBomb
                        });
        assertTrue("compressed bomb is tiny", bomb.length < 1024 * 1024);
        try {
            BackupFormat.readArchive(new ByteArrayInputStream(bomb));
            fail("zip bomb over archive cap should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.getMessage().contains("too large"));
        }

        // A 5 MB tile-art entry compresses well under the archive cap but over the 4 MB tile cap.
        String tile =
                BackupFormat.TILE_ENTRY_PREFIX
                        + String.format(Locale.ROOT, "%064x", 9L)
                        + TileArtFiles.EXT;
        byte[] tileBomb =
                rawZip(
                        new String[] {BackupFormat.MANIFEST, BackupFormat.SETTINGS, tile},
                        new byte[][] {
                            ("format=1\napp=1\nschema=4\nasset=" + tile + "\n")
                                    .getBytes(StandardCharsets.UTF_8),
                            new byte[0],
                            new byte[5 << 20]
                        });
        assertTrue(tileBomb.length < 1024 * 1024);
        try {
            BackupFormat.readArchive(new ByteArrayInputStream(tileBomb));
            fail("tile over per-entry cap should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.getMessage().contains("too large"));
        }

        // Declared-vs-actual central-directory size mismatches are rejected after streaming.
        byte[] smallZeros =
                rawZip(
                        new String[] {BackupFormat.MANIFEST, BackupFormat.SETTINGS},
                        new byte[][] {
                            "format=1\napp=1\nschema=4\n".getBytes(StandardCharsets.UTF_8),
                            "clock=b:true\n".getBytes(StandardCharsets.UTF_8)
                        });
        for (long declared : new long[] {1L, 1_000_000L}) {
            byte[] patched =
                    patchCentralUncompressedSize(
                            smallZeros.clone(), BackupFormat.SETTINGS, declared);
            try {
                BackupFormat.readArchive(new ByteArrayInputStream(patched));
                fail("declared size " + declared + " should mismatch actual");
            } catch (BackupFormat.Invalid e) {
                assertTrue(
                        e.getMessage().contains("damaged") || e.getMessage().contains("invalid"));
            }
        }

        // Photo cap in writeArchive: one byte over 24 MB is rejected before writing.
        String photoSettings = "photo=b:true\n";
        BackupFormat.Manifest photoManifestObj =
                BackupFormat.manifest(
                        "0.9.4", Prefs.SCHEMA, Collections.singletonList(BackupFormat.PHOTO));
        try {
            BackupFormat.writeArchive(
                    new ByteArrayOutputStream(),
                    photoManifestObj,
                    photoSettings,
                    new byte[(int) BackupFormat.MAX_PHOTO_BYTES + 1],
                    new TreeMap<>());
            fail("photo over 24 MB cap should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.getMessage().contains("too large"));
        }
        // Tile-art cap in writeArchive: one byte over 4 MB is rejected.
        BackupFormat.Manifest tileManifestObj =
                BackupFormat.manifest("0.9.4", Prefs.SCHEMA, Collections.singletonList(tile));
        try {
            BackupFormat.writeArchive(
                    new ByteArrayOutputStream(),
                    tileManifestObj,
                    "",
                    null,
                    Collections.singletonMap(
                            tile, new byte[(int) BackupFormat.MAX_TILE_ART_BYTES + 1]));
            fail("tile over 4 MB cap should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.getMessage().contains("too large"));
        }
        // content over the 10 MB archive cap is rejected even when each asset is under its cap.
        try {
            BackupFormat.writeArchive(
                    new ByteArrayOutputStream(),
                    BackupFormat.manifest(
                            "0.9.4", Prefs.SCHEMA, Collections.singletonList(BackupFormat.PHOTO)),
                    photoSettings,
                    new byte[(int) BackupFormat.MAX_ARCHIVE_BYTES + 1],
                    new TreeMap<>());
            fail("archive content over 10 MB cap should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.getMessage().contains("too large"));
        }
    }
}
