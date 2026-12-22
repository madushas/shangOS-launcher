package dev.madusha.shangos;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.LruCache;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * The image half of custom tile art, kept beside {@link TileArtStore}'s state machine: decoding a
 * stored tile bounded by the import cap, rendering an imported picture to a 16:9 JPEG tile with a
 * memory-bounded sample, atomically moving it over the old file, and the byte-bounded bitmap cache.
 */
final class TileArtImage {
    private TileArtImage() {}

    /** Holds a full visible grid of custom tiles (~17 bitmaps); only custom-art apps use it. */
    private static final int CACHE_BYTES = 16 * 1024 * 1024;

    static final LruCache<String, Bitmap> CACHE = new BytesCache(CACHE_BYTES);

    private static final class BytesCache extends LruCache<String, Bitmap> {
        BytesCache(int bytes) {
            super(bytes);
        }

        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getAllocationByteCount();
        }
    }

    /** Frees cached bitmaps under memory pressure, keeping the byte-bounded cache honest. */
    static void trim(int level) {
        if (level >= AppRepo.TRIM_BACKGROUND) CACHE.evictAll();
        else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
            CACHE.trimToSize(CACHE.maxSize() / 3);
    }

    /** Decodes the imported picture with a memory-bounded sample and centre-crops it to 16:9. */
    @WorkerThread
    @Nullable
    static Bitmap render(byte[] data, int srcW, int srcH) {
        int[] frame = TileArtFiles.cropAndTarget(srcW, srcH, TileArtFiles.MAX_WIDTH);
        if (frame == null) return null;
        int cropW = frame[0], cropH = frame[1], outW = frame[4], outH = frame[5];
        int sample = 1;
        while (true) {
            int next = sample << 1;
            if (next <= 0) break;
            if (cropW / next < outW || cropH / next < outH) break;
            sample = next;
        }
        while (estimatedPixels(srcW, srcH, sample) > TileArtFiles.MAX_DECODE_PIXELS
                && sample < (1 << 20)) {
            sample <<= 1;
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        o.inScaled = false;
        Bitmap decoded = null;
        Bitmap out = null;
        try {
            decoded = BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (decoded == null) return null;
            int dw = decoded.getWidth(), dh = decoded.getHeight();
            if (dw <= 0 || dh <= 0) return null;
            float ratio = Math.min(dw / (float) outW, dh / (float) outH);
            int cw = Math.max(1, Math.min(dw, Math.round(outW * ratio)));
            int ch = Math.max(1, Math.min(dh, Math.round(outH * ratio)));
            int cx = (dw - cw) / 2, cy = (dh - ch) / 2;
            out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
            canvas.drawBitmap(
                    decoded, new Rect(cx, cy, cx + cw, cy + ch), new Rect(0, 0, outW, outH), paint);
            return out;
        } catch (RuntimeException | OutOfMemoryError e) {
            if (out != null) out.recycle();
            return null;
        } finally {
            if (decoded != null) decoded.recycle();
        }
    }

    private static long estimatedPixels(int w, int h, int sample) {
        long dw = Math.max(1L, ((long) w + sample - 1) / sample);
        long dh = Math.max(1L, ((long) h + sample - 1) / sample);
        return dw * dh;
    }

    @WorkerThread
    static boolean write(Bitmap tile, File temp) {
        boolean ok = false;
        try (FileOutputStream raw = new FileOutputStream(temp);
                BufferedOutputStream out = new BufferedOutputStream(raw)) {
            ok = tile.compress(Bitmap.CompressFormat.JPEG, 90, out);
        } catch (IOException | RuntimeException e) {
            return false;
        }
        if (!ok) return false;
        long length = temp.length();
        return length > 0 && length <= TileArtFiles.MAX_IMPORT_BYTES;
    }

    /** Atomically replaces the target only after a complete temporary file is written. */
    @WorkerThread
    static void moveOver(File temp, File target) throws IOException {
        try {
            Files.move(temp.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    @Nullable
    @WorkerThread
    static Bitmap decodeStored(File file, int targetWidth) {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] data = TileArtFiles.readCapped(in, TileArtFiles.MAX_IMPORT_BYTES);
            if (data == null || data.length == 0) return null;
            return Images.decode(data, targetWidth, Bitmap.Config.ARGB_8888);
        } catch (IOException | RuntimeException e) {
            Dbg.d("tile_art", "decode failed: " + e.getClass().getSimpleName());
            return null;
        }
    }

    static boolean withinImportCap(long bytes) {
        return bytes > 0 && bytes <= TileArtFiles.MAX_IMPORT_BYTES;
    }
}
