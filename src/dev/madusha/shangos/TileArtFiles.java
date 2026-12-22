package dev.madusha.shangos;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Pure rules for private custom app tile art: safe package names and hashed file paths, import
 * caps, image bounds and 16:9 cover-crop arithmetic. Android file and bitmap work lives in {@link
 * TileArtStore}.
 */
final class TileArtFiles {
    private TileArtFiles() {}

    /** Folder under the app's private {@code filesDir}. */
    static final String DIR = "tile_art";

    static final String EXT = ".img", TEMP = ".tmp";

    /** Larger imported sources are refused before they are decoded. */
    static final long MAX_IMPORT_BYTES = 4L << 20;

    /** Same cap as {@link Images#MAX_PIXELS}: guards against decompression bombs. */
    static final long MAX_PIXELS = 16_000_000L;

    /** Absurd single dimensions are refused as well as a too-large pixel product. */
    static final int MAX_SIDE = 32_768;

    /** The stored tile cache is at most this wide, 16:9. */
    static final int MAX_WIDTH = 640;

    /** A sampled decode may not allocate more pixels than this (about 16 MB ARGB). */
    static final long MAX_DECODE_PIXELS = 4_000_000L;

    /**
     * True for a safe Android package name: ASCII segments separated by single dots, each starting
     * with a letter, then letters, digits or underscore. Rejects traversal and path characters.
     */
    static boolean validPackage(String pkg) {
        if (pkg == null || pkg.isEmpty() || pkg.length() > 255) return false;
        int start = 0;
        int n = pkg.length();
        for (int i = 0; i <= n; i++) {
            char c = i < n ? pkg.charAt(i) : '.';
            if (c != '.') continue;
            if (i == start) return false;
            if (!isLetter(pkg.charAt(start))) return false;
            for (int j = start + 1; j < i; j++) {
                char d = pkg.charAt(j);
                if (!isLetter(d) && !isDigit(d) && d != '_') return false;
            }
            start = i + 1;
        }
        return true;
    }

    private static boolean isLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    /** The safe hashed file name for {@code pkg}: SHA-256 hex plus {@link #EXT}, or null. */
    static String fileName(String pkg) {
        String hash = hash(pkg);
        return hash == null ? null : hash + EXT;
    }

    /** True for a stored art file name: 64 lowercase hex digits plus {@link #EXT}. */
    static boolean validFileName(String fileName) {
        if (fileName == null || fileName.length() != 64 + EXT.length() || !fileName.endsWith(EXT))
            return false;
        for (int i = 0; i < 64; i++) {
            char c = fileName.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return false;
        }
        return true;
    }

    /**
     * The canonical art directory of one profile under the tile-art root ({@code
     * tile_art/<profileId>}), or null when the id or path is unsafe. Profile ids are the strict
     * {@link Profiles#validId} set, so a directory name can never traverse or escape the root.
     */
    static File profileDir(File root, String profileId) {
        if (root == null || !Profiles.validId(profileId)) return null;
        return canonicalChild(root, profileId);
    }

    private static String hash(String pkg) {
        if (!validPackage(pkg)) return null;
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(pkg.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                out.append(Character.forDigit((b >> 4) & 0xF, 16));
                out.append(Character.forDigit(b & 0xF, 16));
            }
            return out.toString();
        } catch (NoSuchAlgorithmException e) {
            return null;
        }
    }

    /** The target file inside {@code dir}, or null when the package/name is unsafe. */
    static File child(File dir, String pkg) {
        String name = fileName(pkg);
        if (dir == null || name == null) return null;
        return canonicalChild(dir, name);
    }

    /** The temporary file used while importing, beside the target and with the same checks. */
    static File tempChild(File dir, String pkg) {
        String name = fileName(pkg);
        if (dir == null || name == null) return null;
        return canonicalChild(dir, name.substring(0, name.length() - EXT.length()) + TEMP);
    }

    private static File canonicalChild(File dir, String name) {
        try {
            File candidate = new File(dir, name);
            if (!isInside(dir, candidate)) return null;
            return candidate.getCanonicalFile();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** True only when {@code file}'s canonical path is strictly inside {@code dir}. */
    static boolean isInside(File dir, File file) {
        if (dir == null || file == null) return false;
        try {
            String base = dir.getCanonicalPath();
            String path = file.getCanonicalPath();
            String prefix = base.endsWith(File.separator) ? base : base + File.separator;
            return path.startsWith(prefix) && path.length() > prefix.length();
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * Reads {@code in} incrementally, returning null as soon as it would exceed {@code maxBytes}:
     * neither Content-Length nor a URI's claimed size is trusted.
     */
    static byte[] readCapped(InputStream in, long maxBytes) throws IOException {
        if (in == null || maxBytes < 0) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(maxBytes, 8192L));
        byte[] buffer = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (n == 0) continue;
            if (n > maxBytes - total) return null;
            out.write(buffer, 0, n);
            total += n;
        }
        return out.toByteArray();
    }

    /** Positive dimensions within the side and pixel caps: safe to decode. */
    static boolean validBounds(int width, int height) {
        return width > 0
                && height > 0
                && width <= MAX_SIDE
                && height <= MAX_SIDE
                && (long) width * height <= MAX_PIXELS;
    }

    /**
     * Centred 16:9 cover crop and output size, at most {@code maxWidth} wide and never upscaled:
     * {@code {cropW, cropH, cropX, cropY, outW, outH}}, or null for invalid input.
     */
    static int[] cropAndTarget(int width, int height, int maxWidth) {
        if (width <= 0 || height <= 0 || maxWidth <= 0) return null;
        int cropW, cropH;
        if ((long) width * 9 >= (long) height * 16) {
            cropH = height;
            cropW = Math.max(1, Math.min(width, (int) ((long) height * 16 / 9)));
        } else {
            cropW = width;
            cropH = Math.max(1, Math.min(height, (int) ((long) width * 9 / 16)));
        }
        int cropX = (width - cropW) / 2;
        int cropY = (height - cropH) / 2;
        int outW = Math.min(maxWidth, cropW);
        int outH = Math.max(1, Math.min(cropH, (int) ((long) outW * 9 / 16)));
        return new int[] {cropW, cropH, cropX, cropY, outW, outH};
    }
}
