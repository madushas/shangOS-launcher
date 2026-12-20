package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Private custom app tile art. Each chosen picture is copied, checked (4 MB stream cap, pixel and
 * dimension bounds) and re-encoded as a 16:9 tile bitmap at most 640 px wide in the app's private
 * {@code filesDir/tile_art/}; the file name is a hash of the package, never a raw path. Any failure
 * removes the temporary file and keeps the previous art. No external storage, permission, provider
 * or network is involved.
 *
 * <p>File work and decoding run only on a private single-thread background executor. {@link
 * #cached}, {@link #has}, {@link #remove}, {@link #clearCache} and {@link #invalidate} touch memory
 * only; {@link #prune} and {@link #importUri} do their I/O off the main thread.
 */
final class TileArtStore {
    private TileArtStore() {}

    /** Result of an import, posted on the main thread. */
    interface Callback {
        void done(boolean ok);
    }

    private static final int CACHE_BYTES = 4 * 1024 * 1024;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final ExecutorService IO =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "shangOS tile art");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY + 1);
                return t;
            });

    private static final LruCache<String, Bitmap> CACHE = new BytesCache(CACHE_BYTES);
    private static final Set<String> PRESENT = ConcurrentHashMap.newKeySet();
    private static final Set<String> ABSENT = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<String, AtomicInteger> VERSIONS =
            new ConcurrentHashMap<>();
    private static final Map<String, List<Runnable>> WAITING = new HashMap<>();

    private static final class BytesCache extends LruCache<String, Bitmap> {
        BytesCache(int bytes) {
            super(bytes);
        }

        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getAllocationByteCount();
        }
    }

    /**
     * True when custom art is known to exist for {@code pkg}. Reads only the in-memory index filled
     * by background probes, imports, removes and pruning; never touches disk on the calling thread.
     */
    static boolean has(Context context, String pkg) {
        return context != null
                && TileArtFiles.validPackage(pkg)
                && (CACHE.get(pkg) != null || PRESENT.contains(pkg));
    }

    /** The decoded tile art if it is in the memory cache; memory only, never disk. */
    @Nullable
    static Bitmap cached(String pkg) {
        if (!TileArtFiles.validPackage(pkg)) return null;
        return CACHE.get(pkg);
    }

    /**
     * Asks for {@code pkg}'s custom art to be decoded off the main thread at no more than {@code
     * targetWidth} (capped at 640) pixels wide. If it is already cached nothing is scheduled.
     * {@code onLoaded} runs on the main thread after a successful decode; missing or unreadable art
     * produces no callback. Stale results are dropped.
     */
    static void request(Context context, String pkg, int targetWidth, Runnable onLoaded) {
        if (context == null || !TileArtFiles.validPackage(pkg)) return;
        if (CACHE.get(pkg) != null) return;
        if (ABSENT.contains(pkg)) return;
        final Context app = context.getApplicationContext();
        final int version = version(pkg);
        final String key = pkg + "@" + version;
        synchronized (WAITING) {
            List<Runnable> list = WAITING.get(key);
            if (list != null) {
                if (onLoaded != null) list.add(onLoaded);
                return;
            }
            list = new ArrayList<>();
            if (onLoaded != null) list.add(onLoaded);
            WAITING.put(key, list);
        }
        final int width = Math.max(1, Math.min(TileArtFiles.MAX_WIDTH, Math.max(1, targetWidth)));
        IO.execute(() -> load(app, pkg, width, version, key));
    }

    private static void load(Context app, String pkg, int targetWidth, int version, String key) {
        File dir = dirFor(app);
        File file = TileArtFiles.child(dir, pkg);
        Bitmap bitmap = null;
        boolean exists = file != null && file.isFile();
        if (exists && TileArtFiles.isInside(dir, file) && withinImportCap(file.length())) {
            bitmap = decodeStored(file, targetWidth);
        }
        boolean current = version(pkg) == version;
        if (current) {
            if (exists) {
                PRESENT.add(pkg);
                ABSENT.remove(pkg);
            } else {
                PRESENT.remove(pkg);
                ABSENT.add(pkg);
            }
        }
        List<Runnable> done;
        synchronized (WAITING) {
            done = WAITING.remove(key);
        }
        if (bitmap != null && current) {
            CACHE.put(pkg, bitmap);
            if (done != null && !done.isEmpty()) {
                MAIN.post(() -> {
                    for (Runnable r : done) r.run();
                });
            }
        } else if (bitmap != null) {
            bitmap.recycle();
        }
    }

    /**
     * Copies a picture chosen in the system picker for {@code pkg} and stores its re-encoded tile
     * cache file atomically. Any failure deletes the temporary file, keeps the old art and calls
     * {@code callback.done(false)} on the main thread; success calls {@code done(true)} after the
     * new file is in place.
     */
    static void importUri(Context context, String pkg, Uri uri, @Nullable Callback callback) {
        if (context == null || uri == null || !TileArtFiles.validPackage(pkg)) {
            if (callback != null) MAIN.post(() -> callback.done(false));
            return;
        }
        final Context app = context.getApplicationContext();
        IO.execute(() -> {
            boolean ok = importNow(app, pkg, uri);
            if (ok) {
                bump(pkg);
                CACHE.remove(pkg);
                PRESENT.add(pkg);
                ABSENT.remove(pkg);
            }
            if (callback != null) MAIN.post(() -> callback.done(ok));
        });
    }

    @WorkerThread
    private static boolean importNow(Context app, String pkg, Uri uri) {
        File dir = dirFor(app);
        if (!dir.isDirectory() && !dir.mkdirs()) return false;
        File target = TileArtFiles.child(dir, pkg);
        File temp = TileArtFiles.tempChild(dir, pkg);
        if (target == null
                || temp == null
                || !TileArtFiles.isInside(dir, target)
                || !TileArtFiles.isInside(dir, temp)) return false;
        Bitmap tile = null;
        boolean moved = false;
        try {
            byte[] data;
            try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                if (in == null) return false;
                data = TileArtFiles.readCapped(in, TileArtFiles.MAX_IMPORT_BYTES);
            }
            if (data == null || data.length == 0) return false;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (!TileArtFiles.validBounds(bounds.outWidth, bounds.outHeight)) return false;
            if ((long) bounds.outWidth * bounds.outHeight > Images.MAX_PIXELS) return false;
            tile = renderTile(data, bounds.outWidth, bounds.outHeight);
            if (tile == null) return false;
            if (!writeTile(tile, temp)) return false;
            if (!TileArtFiles.isInside(dir, temp) || !TileArtFiles.isInside(dir, target))
                return false;
            moveOver(temp, target);
            moved = true;
            return true;
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            Dbg.d("tile_art", "import failed: " + e.getClass().getSimpleName());
            return false;
        } finally {
            if (tile != null) tile.recycle();
            if (!moved) deleteQuietly(dir, temp);
        }
    }

    /** Decodes the imported picture with a memory-bounded sample and centre-crops it to 16:9. */
    @WorkerThread
    @Nullable
    private static Bitmap renderTile(byte[] data, int srcW, int srcH) {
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
    private static boolean writeTile(Bitmap tile, File temp) {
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
    private static void moveOver(File temp, File target) throws IOException {
        try {
            Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Removes {@code pkg}'s stored art (and its memory cache) off the main thread. The cache and
     * presence index are cleared synchronously so a rebuild immediately shows the default art.
     */
    static void remove(Context context, String pkg) {
        if (context == null || !TileArtFiles.validPackage(pkg)) return;
        final Context app = context.getApplicationContext();
        bump(pkg);
        CACHE.remove(pkg);
        PRESENT.remove(pkg);
        ABSENT.add(pkg);
        IO.execute(() -> {
            File dir = dirFor(app);
            deleteQuietly(dir, TileArtFiles.child(dir, pkg));
            deleteQuietly(dir, TileArtFiles.tempChild(dir, pkg));
        });
    }

    /** Drops the cached bitmap for {@code pkg}, invalidating any decode already in flight. */
    static void clearCache(String pkg) {
        if (!TileArtFiles.validPackage(pkg)) return;
        bump(pkg);
        CACHE.remove(pkg);
    }

    /** Drops memory state so the next request rechecks the stored file. */
    static void invalidate(String pkg) {
        if (!TileArtFiles.validPackage(pkg)) return;
        bump(pkg);
        CACHE.remove(pkg);
        PRESENT.remove(pkg);
        ABSENT.remove(pkg);
    }

    /**
     * Deletes stored art and cache entries for packages that are not in {@code installed}. A null
     * or empty installed collection is treated as non-authoritative and changes nothing. Runs off
     * the main thread.
     */
    static void prune(Context context, @Nullable Collection<String> installed) {
        if (context == null || installed == null) return;
        final HashSet<String> keep = new HashSet<>();
        for (String pkg : installed) if (TileArtFiles.validPackage(pkg)) keep.add(pkg);
        if (keep.isEmpty()) return;
        final Context app = context.getApplicationContext();
        IO.execute(() -> pruneNow(app, keep));
    }

    @WorkerThread
    private static void pruneNow(Context app, Set<String> keep) {
        try {
            File dir = dirFor(app);
            HashSet<String> keepNames = new HashSet<>();
            for (String pkg : keep) {
                String name = TileArtFiles.fileName(pkg);
                if (name != null) keepNames.add(name);
            }
            if (dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (!f.isFile() || !TileArtFiles.isInside(dir, f)) continue;
                        if (keepNames.contains(f.getName())) continue;
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            }
            for (String pkg : keep) {
                File target = TileArtFiles.child(dir, pkg);
                boolean exists =
                        target != null && target.isFile() && TileArtFiles.isInside(dir, target);
                if (exists) {
                    PRESENT.add(pkg);
                    ABSENT.remove(pkg);
                } else {
                    boolean had = PRESENT.remove(pkg);
                    if (had || CACHE.remove(pkg) != null) bump(pkg);
                    ABSENT.add(pkg);
                }
            }
            ArrayList<String> stale = new ArrayList<>(PRESENT);
            for (String pkg : stale) {
                if (keep.contains(pkg)) continue;
                bump(pkg);
                CACHE.remove(pkg);
                PRESENT.remove(pkg);
            }
            Map<String, Bitmap> cached = CACHE.snapshot();
            if (cached != null) {
                for (String pkg : new ArrayList<>(cached.keySet())) {
                    if (!keep.contains(pkg)) {
                        bump(pkg);
                        CACHE.remove(pkg);
                    }
                }
            }
        } catch (RuntimeException e) {
            Dbg.d("tile_art", "prune failed: " + e.getClass().getSimpleName());
        }
    }

    @Nullable
    @WorkerThread
    private static Bitmap decodeStored(File file, int targetWidth) {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] data = TileArtFiles.readCapped(in, TileArtFiles.MAX_IMPORT_BYTES);
            if (data == null || data.length == 0) return null;
            return Images.decode(data, targetWidth, Bitmap.Config.ARGB_8888);
        } catch (IOException | RuntimeException e) {
            Dbg.d("tile_art", "decode failed: " + e.getClass().getSimpleName());
            return null;
        }
    }

    private static boolean withinImportCap(long bytes) {
        return bytes > 0 && bytes <= TileArtFiles.MAX_IMPORT_BYTES;
    }

    private static File dirFor(Context app) {
        return new File(app.getFilesDir(), TileArtFiles.DIR);
    }

    private static void deleteQuietly(File dir, @Nullable File file) {
        if (file == null || !TileArtFiles.isInside(dir, file)) return;
        try {
            if (file.isFile()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static int version(String pkg) {
        AtomicInteger v = VERSIONS.get(pkg);
        return v == null ? 0 : v.get();
    }

    private static void bump(String pkg) {
        VERSIONS.computeIfAbsent(pkg, k -> new AtomicInteger()).incrementAndGet();
    }
}
