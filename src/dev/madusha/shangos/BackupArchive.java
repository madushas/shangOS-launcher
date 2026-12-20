package dev.madusha.shangos;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Pure ZIP reading and writing for {@link BackupFormat}: entry allowlist, duplicate, traversal and
 * streamed-size checks (never trusting declared sizes), manifest/settings validation and asset
 * consistency. No Android classes.
 */
final class BackupArchive {
    private BackupArchive() {}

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

    private static final class BoundedInput extends InputStream {
        private final InputStream in;
        private final long max;
        private long read;

        BoundedInput(InputStream in, long max) {
            this.in = in;
            this.max = max;
        }

        @Override
        public int read() throws IOException {
            int b = in.read();
            if (b >= 0) {
                read++;
                if (read > max) throw new IOException("archive too large");
            }
            return b;
        }

        @Override
        public int read(byte[] buffer, int off, int len) throws IOException {
            int n = in.read(buffer, off, len);
            if (n > 0) {
                read += n;
                if (read > max) throw new IOException("archive too large");
            }
            return n;
        }

        @Override
        public void close() throws IOException {
            in.close();
        }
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
     * Reads and fully validates a backup archive from {@code in}. Checks entry names, duplicates,
     * entry and total streamed sizes (never declared sizes), manifest, settings and asset
     * consistency; a newer format is rejected as {@link BackupFormat#ERROR_NEWER}.
     */
    static BackupFormat.Archive readArchive(InputStream in)
            throws IOException, BackupFormat.Invalid {
        if (in == null) throw new BackupFormat.Invalid(BackupFormat.ERROR_INVALID);
        long[] total = {0};
        HashSet<String> names = new HashSet<>();
        String manifestText = null;
        String settingsText = null;
        byte[] photo = null;
        TreeMap<String, byte[]> tileArt = new TreeMap<>();
        int entries = 0;
        try (ZipInputStream zip =
                new ZipInputStream(
                        new BufferedInputStream(
                                new BoundedInput(in, BackupFormat.MAX_ARCHIVE_BYTES)))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries++;
                if (entries > BackupFormat.MAX_ENTRIES)
                    throw new BackupFormat.Invalid("This backup has too many files.");
                String name = entry.getName();
                if (name == null || name.isEmpty() || name.startsWith("/") || name.contains("\\"))
                    throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
                if (entry.isDirectory() || name.endsWith("/"))
                    throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
                if (!names.add(name))
                    throw new BackupFormat.Invalid("This backup has duplicate entries.");
                if (BackupFormat.MANIFEST.equals(name)) {
                    if (manifestText != null)
                        throw new BackupFormat.Invalid("This backup has duplicate entries.");
                    byte[] data = readEntry(zip, BackupFormat.MAX_MANIFEST_BYTES, total);
                    manifestText = new String(data, StandardCharsets.UTF_8);
                } else if (BackupFormat.SETTINGS.equals(name)) {
                    if (settingsText != null)
                        throw new BackupFormat.Invalid("This backup has duplicate entries.");
                    byte[] data = readEntry(zip, BackupFormat.MAX_PREFS_BYTES, total);
                    settingsText = new String(data, StandardCharsets.UTF_8);
                } else if (BackupFormat.PHOTO.equals(name)) {
                    if (photo != null)
                        throw new BackupFormat.Invalid("This backup has duplicate entries.");
                    photo = readEntry(zip, BackupFormat.MAX_PHOTO_BYTES, total);
                } else if (BackupFormat.validTileArtEntry(name)) {
                    if (tileArt.containsKey(name))
                        throw new BackupFormat.Invalid("This backup has duplicate entries.");
                    tileArt.put(name, readEntry(zip, BackupFormat.MAX_TILE_ART_BYTES, total));
                } else {
                    throw new BackupFormat.Invalid(BackupFormat.ERROR_UNSAFE);
                }
            }
        }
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

    /**
     * Writes a validated archive. The manifest's assets must exactly match {@code photo} and
     * {@code tileArt}; streamed content and the compressed archive are capped at 10 MB.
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
                        if (written[0] > BackupFormat.MAX_ARCHIVE_BYTES)
                            throw new IOException("archive too large");
                        out.write(b);
                    }

                    @Override
                    public void write(byte[] b, int off, int len) throws IOException {
                        written[0] += len;
                        if (written[0] > BackupFormat.MAX_ARCHIVE_BYTES)
                            throw new IOException("archive too large");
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
        }
    }

    private static void put(ZipOutputStream zip, String name, byte[] data) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        zip.putNextEntry(entry);
        zip.write(data);
        zip.closeEntry();
    }
}
