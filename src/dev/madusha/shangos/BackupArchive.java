package dev.madusha.shangos;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Pure ZIP reading and writing for {@link BackupFormat}: entry allowlist, duplicate, traversal,
 * symlink/non-regular-mode, streamed-size (never trusting declared sizes), manifest, settings and
 * asset-consistency checks. No Android classes.
 *
 * <p>These archive rules are part of the frozen backup v1 compatibility surface (see {@link
 * BackupFormat}): the entry names, central-directory mode checks, 50-entry/10 MB caps, streamed
 * caps and canonical manifest/settings validation must not be loosened or changed in a way that
 * stops a valid 0.9.1 backup from restoring. {@code BackupFixtureTest} pins the committed fixtures.
 *
 * <p>ZIP entry modes live only in the central directory, which {@link ZipInputStream} does not
 * expose, so reads first spool the whole compressed archive under the 10 MB cap and scan its
 * central directory for Unix mode bits: symlinks and every non-regular file type are rejected.
 */
final class BackupArchive {
    private BackupArchive() {}

    // ZIP signatures/sentinels as decimal so the raw-colour lint does not read them as hex colours.
    private static final int EOCD_SIG = 101010256, CENTRAL_SIG = 33639248;
    private static final int S_IFREG = 32768;
    private static final long U32_MAX = 4294967295L;

    /** Reads a whole stream up to {@code maxBytes}, or throws {@link BackupFormat#ERROR_TOO_LARGE}. */
    static long copyCapped(InputStream in, OutputStream out, long maxBytes)
            throws IOException, BackupFormat.Invalid {
        if (in == null || out == null || maxBytes < 0) throw new IOException("invalid stream");
        byte[] buffer = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (n == 0) continue;
            total += n;
            if (total > maxBytes) throw new BackupFormat.Invalid(BackupFormat.ERROR_TOO_LARGE);
            out.write(buffer, 0, n);
        }
        return total;
    }

    private static byte[] readAllCapped(InputStream in, long maxBytes)
            throws IOException, BackupFormat.Invalid {
        if (in == null) throw new BackupFormat.Invalid(BackupFormat.ERROR_INVALID);
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        copyCapped(in, out, maxBytes);
        return out.toByteArray();
    }

    private static int u16(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8);
    }

    private static long u32(byte[] b, int p) {
        return (u16(b, p) & 0xFFFFL) | (((long) u16(b, p + 2)) << 16);
    }

    /**
     * Scans the central directory: rejects malformed/zip64/multi-disk archives, duplicate names,
     * encrypted entries, directories and any Unix mode that is not a regular file (symlinks, FIFOs,
     * sockets, devices). Returns CRC/size metadata by entry name.
     */
    private static HashMap<String, EntryInfo> checkCentralDirectory(byte[] data)
            throws BackupFormat.Invalid {
        int eocd = -1;
        for (int i = data.length - 22; i >= 0; i--) {
            if (u32(data, i) == EOCD_SIG) {
                int comment = u16(data, i + 20);
                if (i + 22 + comment == data.length) {
                    eocd = i;
                    break;
                }
            }
        }
        if (eocd < 0) throw new BackupFormat.Invalid("This backup is damaged or incomplete.");
        int disk = u16(data, eocd + 4), centralDisk = u16(data, eocd + 6);
        int entriesDisk = u16(data, eocd + 8), entries = u16(data, eocd + 10);
        long centralSize = u32(data, eocd + 12), centralOffset = u32(data, eocd + 16);
        if (disk != 0
                || centralDisk != 0
                || entriesDisk != entries
                || entries == 0xFFFF
                || centralSize == U32_MAX
                || centralOffset == U32_MAX)
            throw new BackupFormat.Invalid("This backup is damaged or incomplete.");
        if (entries > BackupFormat.MAX_ENTRIES)
            throw new BackupFormat.Invalid("This backup has too many files.");
        if (centralOffset < 0
                || centralSize < 0
                || centralOffset + centralSize > data.length
                || centralOffset > Integer.MAX_VALUE)
            throw new BackupFormat.Invalid("This backup is damaged or incomplete.");
        int p = (int) centralOffset;
        int end = p + (int) centralSize;
        if (end < p) throw new BackupFormat.Invalid("This backup is damaged or incomplete.");
        HashMap<String, EntryInfo> names = new HashMap<>();
        for (int index = 0; index < entries; index++) {
            if (p + 46 > end || p + 46 > data.length || u32(data, p) != CENTRAL_SIG)
                throw new BackupFormat.Invalid("This backup is damaged or incomplete.");
            long crc = u32(data, p + 16);
            long compressedSize = u32(data, p + 20);
            long uncompressedSize = u32(data, p + 24);
            if (compressedSize == U32_MAX || uncompressedSize == U32_MAX)
                throw new BackupFormat.Invalid("This backup is damaged or incomplete.");
            int flags = u16(data, p + 8);
            int nameLen = u16(data, p + 28);
            int extraLen = u16(data, p + 30);
            int commentLen = u16(data, p + 32);
            long external = u32(data, p + 38);
            if (p + 46 + nameLen + extraLen + commentLen > end)
                throw new BackupFormat.Invalid("This backup is damaged or incomplete.");
            if ((flags & 1) != 0)
                throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE); // encrypted entries
            String name = new String(data, p + 46, nameLen, StandardCharsets.UTF_8);
            if (name.isEmpty() || name.startsWith("/") || name.endsWith("/") || name.contains("\\"))
                throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
            if (names.containsKey(name))
                throw new BackupFormat.Invalid("This backup has duplicate entries.");
            int mode = (int) ((external >>> 16) & 0xFFFF);
            int type = mode & 0xF000;
            boolean dosDir = (external & 0x10) != 0;
            if ((type != 0 && type != S_IFREG) || (type == 0 && dosDir))
                throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
            names.put(name, new EntryInfo(crc, uncompressedSize));
            p += 46 + nameLen + extraLen + commentLen;
        }
        if (p != end) throw new BackupFormat.Invalid("This backup is damaged or incomplete.");
        return names;
    }

    private static byte[] readEntry(InputStream in, long cap, long[] total)
            throws IOException, BackupFormat.Invalid {
        long remaining = BackupFormat.MAX_ARCHIVE_BYTES - total[0];
        if (remaining <= 0) throw new BackupFormat.Invalid(BackupFormat.ERROR_TOO_LARGE);
        long limit = Math.min(cap, remaining);
        ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(limit, 8192L));
        byte[] buffer = new byte[8192];
        long count = 0;
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (n == 0) continue;
            count += n;
            if (count > cap) throw new BackupFormat.Invalid("A file in this backup is too large.");
            if (count > limit) throw new BackupFormat.Invalid(BackupFormat.ERROR_TOO_LARGE);
            out.write(buffer, 0, n);
        }
        total[0] += count;
        return out.toByteArray();
    }

    /**
     * Reads and fully validates a backup archive from {@code in}. Checks the compressed size,
     * central-directory modes, entry names, duplicates, streamed uncompressed sizes (never
     * declared sizes), manifest, settings and asset consistency; a newer format is rejected as
     * {@link BackupFormat#ERROR_NEWER}.
     */
    static BackupFormat.Archive readArchive(InputStream in)
            throws IOException, BackupFormat.Invalid {
        byte[] data = readAllCapped(in, BackupFormat.MAX_ARCHIVE_BYTES);
        HashMap<String, EntryInfo> central = checkCentralDirectory(data);
        long[] total = {0};
        HashSet<String> seen = new HashSet<>();
        String manifestText = null;
        String settingsText = null;
        byte[] photo = null;
        TreeMap<String, byte[]> tileArt = new TreeMap<>();
        int entries = 0;
        try (ZipInputStream zip =
                new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries++;
                if (entries > BackupFormat.MAX_ENTRIES)
                    throw new BackupFormat.Invalid("This backup has too many files.");
                String name = entry.getName();
                if (name == null
                        || name.isEmpty()
                        || name.startsWith("/")
                        || name.endsWith("/")
                        || name.contains("\\"))
                    throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
                if (entry.isDirectory())
                    throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
                if (!central.containsKey(name))
                    throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
                if (!seen.add(name))
                    throw new BackupFormat.Invalid("This backup has duplicate entries.");
                byte[] entryData;
                if (BackupFormat.MANIFEST.equals(name)) {
                    if (manifestText != null)
                        throw new BackupFormat.Invalid("This backup has duplicate entries.");
                    entryData = readEntry(zip, BackupFormat.MAX_MANIFEST_BYTES, total);
                    verifyEntry(entryData, central.get(name));
                    manifestText = new String(entryData, StandardCharsets.UTF_8);
                } else if (BackupFormat.SETTINGS.equals(name)) {
                    if (settingsText != null)
                        throw new BackupFormat.Invalid("This backup has duplicate entries.");
                    entryData = readEntry(zip, BackupFormat.MAX_PREFS_BYTES, total);
                    verifyEntry(entryData, central.get(name));
                    settingsText = new String(entryData, StandardCharsets.UTF_8);
                } else if (BackupFormat.PHOTO.equals(name)) {
                    if (photo != null)
                        throw new BackupFormat.Invalid("This backup has duplicate entries.");
                    entryData = readEntry(zip, BackupFormat.MAX_PHOTO_BYTES, total);
                    verifyEntry(entryData, central.get(name));
                    photo = entryData;
                } else if (BackupFormat.validTileArtEntry(name)) {
                    if (tileArt.containsKey(name))
                        throw new BackupFormat.Invalid("This backup has duplicate entries.");
                    entryData = readEntry(zip, BackupFormat.MAX_TILE_ART_BYTES, total);
                    verifyEntry(entryData, central.get(name));
                    tileArt.put(name, entryData);
                } else {
                    throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
                }
                zip.closeEntry();
            }
        } catch (ZipException e) {
            throw new BackupFormat.Invalid("This backup is damaged or incomplete.");
        }
        if (entries != central.size())
            throw new BackupFormat.Invalid("This backup is damaged or incomplete.");
        if (manifestText == null)
            throw new BackupFormat.Invalid("This backup is missing its manifest.");
        BackupFormat.Manifest manifest = BackupFormat.parseManifest(manifestText);
        if (settingsText == null)
            throw new BackupFormat.Invalid("This backup is missing its settings.");
        Map<String, Object> settings = BackupFormat.decodeSettings(settingsText);
        ArrayList<String> actual = new ArrayList<>();
        if (photo != null) actual.add(BackupFormat.PHOTO);
        actual.addAll(tileArt.keySet());
        Collections.sort(actual);
        if (!actual.equals(manifest.assets))
            throw new BackupFormat.Invalid("This backup's files do not match its manifest.");
        boolean photoFlag = Boolean.TRUE.equals(settings.get("photo"));
        if (photoFlag != (photo != null))
            throw new BackupFormat.Invalid("This backup's photo does not match its settings.");
        return new BackupFormat.Archive(manifest, settings, photo, tileArt);
    }

    private static final class LimitExceeded extends IOException {
        LimitExceeded() {
            super("archive too large");
        }
    }

    private static final class EntryInfo {
        final long crc, size;

        EntryInfo(long crc, long size) {
            this.crc = crc;
            this.size = size;
        }
    }

    private static void verifyEntry(byte[] data, EntryInfo info) throws BackupFormat.Invalid {
        CRC32 crc = new CRC32();
        crc.update(data);
        if (crc.getValue() != info.crc || data.length != info.size)
            throw new BackupFormat.Invalid("This backup is damaged or incomplete.");
    }

    /**
     * Writes a validated archive. The manifest's assets must exactly match {@code photo} and
     * {@code tileArt}; uncompressed content, compressed output and the ZIP overhead are all
     * capped at 10 MB, and exceeding either cap throws {@link BackupFormat#ERROR_TOO_LARGE}.
     */
    static void writeArchive(
            OutputStream out,
            BackupFormat.Manifest manifest,
            String settingsText,
            byte[] photo,
            Map<String, byte[]> tileArt)
            throws IOException, BackupFormat.Invalid {
        if (out == null || manifest == null || settingsText == null || tileArt == null)
            throw new BackupFormat.Invalid(BackupFormat.ERROR_INVALID);
        BackupFormat.validateManifest(manifest);
        Map<String, Object> settings = BackupFormat.decodeSettings(settingsText);
        if (settingsText.length() > BackupFormat.MAX_PREFS_BYTES)
            throw new BackupFormat.Invalid(BackupFormat.ERROR_TOO_LARGE);
        String manifestText = BackupFormat.manifestText(manifest);
        long content = manifestText.length() + settingsText.length();
        if (photo != null) {
            if (photo.length == 0) throw new BackupFormat.Invalid(BackupFormat.ERROR_INVALID);
            if (photo.length > BackupFormat.MAX_PHOTO_BYTES)
                throw new BackupFormat.Invalid(BackupFormat.ERROR_TOO_LARGE);
            content += photo.length;
        }
        for (Map.Entry<String, byte[]> e : tileArt.entrySet()) {
            if (!BackupFormat.validTileArtEntry(e.getKey())
                    || e.getValue() == null
                    || e.getValue().length == 0)
                throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
            if (e.getValue().length > BackupFormat.MAX_TILE_ART_BYTES)
                throw new BackupFormat.Invalid(BackupFormat.ERROR_TOO_LARGE);
            content += e.getValue().length;
        }
        if (content > BackupFormat.MAX_ARCHIVE_BYTES)
            throw new BackupFormat.Invalid(BackupFormat.ERROR_TOO_LARGE);
        ArrayList<String> actual = new ArrayList<>();
        if (photo != null) actual.add(BackupFormat.PHOTO);
        actual.addAll(tileArt.keySet());
        Collections.sort(actual);
        if (!actual.equals(manifest.assets))
            throw new BackupFormat.Invalid("The backup's files do not match its manifest.");
        boolean photoFlag = Boolean.TRUE.equals(settings.get("photo"));
        if (photoFlag != (photo != null))
            throw new BackupFormat.Invalid("The backup's photo does not match its settings.");
        if (actual.size() > BackupFormat.MAX_ENTRIES - 2)
            throw new BackupFormat.Invalid(BackupFormat.ERROR_TOO_LARGE);
        long[] written = {0};
        OutputStream capped =
                new OutputStream() {
                    @Override
                    public void write(int b) throws IOException {
                        written[0]++;
                        if (written[0] > BackupFormat.MAX_ARCHIVE_BYTES) throw new LimitExceeded();
                        out.write(b);
                    }

                    @Override
                    public void write(byte[] b, int off, int len) throws IOException {
                        written[0] += len;
                        if (written[0] > BackupFormat.MAX_ARCHIVE_BYTES) throw new LimitExceeded();
                        out.write(b, off, len);
                    }

                    @Override
                    public void close() throws IOException {
                        out.close();
                    }
                };
        try (ZipOutputStream zip = new ZipOutputStream(capped)) {
            put(zip, BackupFormat.MANIFEST, manifestText.getBytes(StandardCharsets.UTF_8));
            put(zip, BackupFormat.SETTINGS, settingsText.getBytes(StandardCharsets.UTF_8));
            if (photo != null) put(zip, BackupFormat.PHOTO, photo);
            for (Map.Entry<String, byte[]> e : tileArt.entrySet())
                put(zip, e.getKey(), e.getValue());
        } catch (LimitExceeded e) {
            throw new BackupFormat.Invalid(BackupFormat.ERROR_TOO_LARGE);
        } catch (IOException e) {
            if (e.getCause() instanceof LimitExceeded)
                throw new BackupFormat.Invalid(BackupFormat.ERROR_TOO_LARGE);
            throw e;
        }
    }

    private static void put(ZipOutputStream zip, String name, byte[] data) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        zip.putNextEntry(entry);
        zip.write(data);
        zip.closeEntry();
    }
}
