package dev.madusha.shangos;

import android.content.ComponentCallbacks2;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Private custom app tile art. Each chosen picture is copied, checked (4 MB stream cap, pixel and
 * dimension bounds) and re-encoded as a 16:9 tile bitmap at most 640 px wide in the app's private
 * {@code filesDir/tile_art/}; the file name is a hash of the package, never a raw path. Any failure
 * removes the temporary file and keeps the previous art. No external storage, permission, provider
 * or network is involved.
 *
 * <p>File work and decoding run only on a private single-thread background executor. All
 * per-package state transitions (presence index, cache, generations and waiting callbacks) and the
 * final commit of an import share one lock; imports recheck their captured generation before
 * atomically replacing a file, so a stale decode or superseded import can never repopulate cache
 * or presence after a remove/invalidate. {@link #cached}, {@link #has}, {@link #remove}, {@link
 * #clearCache} and {@link #invalidate} touch memory only on the calling thread; {@link #prune},
 * {@link #warm}, {@link #importUri} and {@link #request} do their I/O off main.
 */
final class TileArtStore {
    private TileArtStore() {}

    /** Result of an import, posted on the main thread. */
    interface Callback {
        void done(boolean ok);
    }

    /** Holds a full visible grid of custom tiles (~17 bitmaps); only custom-art apps use it. */
    private static final int CACHE_BYTES = 16 * 1024 * 1024;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final ExecutorService IO =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "shangOS tile art");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY + 1);
                return t;
            });

    /** Guards presence/generations/waiting and cache transitions, and serializes import commits. */
    private static final Object LOCK = new Object();

    private static final LruCache<String, Bitmap> CACHE = new BytesCache(CACHE_BYTES);
    private static final Set<String> PRESENT = new HashSet<>();
    private static final Set<String> ABSENT = new HashSet<>();
    private static final Set<String> BROKEN = new HashSet<>();
    private static final Map<String, Integer> VERSIONS = new HashMap<>();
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
     * True when custom art is known to exist for {@code pkg}. Reads only the in-memory index warmed
     * off-main for installed packages and kept by imports, removes and pruning; never touches disk
     * on the calling thread.
     */
    static boolean has(Context context, String pkg) {
        if (context == null || !TileArtFiles.validPackage(pkg)) return false;
        synchronized (LOCK) {
            return CACHE.get(pkg) != null || PRESENT.contains(pkg);
        }
    }

    /** The decoded tile art if it is in the memory cache; memory only, never disk. */
    @Nullable
    static Bitmap cached(String pkg) {
        if (!TileArtFiles.validPackage(pkg)) return null;
        synchronized (LOCK) {
            return CACHE.get(pkg);
        }
    }

    /**
     * Resolves stored-file presence for {@code installed} off the main thread, so synchronous menu
     * checks of {@link #has} see accurate Reset visibility without touching disk on main. A null or
     * empty collection does nothing; invalid package names are skipped. Runs on the tile-art IO
     * queue alongside imports/removes/prunes.
     */
    static void warm(Context context, @Nullable Collection<String> installed) {
        if (context == null || installed == null) return;
        final HashSet<String> seen = new HashSet<>();
        final ArrayList<String> pkgs = new ArrayList<>();
        for (String pkg : installed) {
            if (TileArtFiles.validPackage(pkg) && seen.add(pkg)) pkgs.add(pkg);
        }
        if (pkgs.isEmpty()) return;
        final Context app = context.getApplicationContext();
        final long expectedEpoch = AssetGate.snapshot();
        try {
            IO.execute(() -> warmNow(app, pkgs, expectedEpoch));
        } catch (RuntimeException e) {
            Dbg.d("tile_art", "warm failed: " + e.getClass().getSimpleName());
        }
    }

    @WorkerThread
    private static void warmNow(Context app, List<String> pkgs, long expectedEpoch) {
        // A restore ran first: wait for it and read the restored files (presence only).
        if (!AssetGate.enterShared(expectedEpoch)) AssetGate.enterSharedFresh();
        try {
            File dir = dirFor(app);
            HashMap<String, Boolean> exists = new HashMap<>();
            for (String pkg : pkgs) {
                File target = TileArtFiles.child(dir, pkg);
                exists.put(pkg, target != null && target.isFile() && TileArtFiles.isInside(dir, target));
            }
            synchronized (LOCK) {
                for (String pkg : pkgs) {
                    if (Boolean.TRUE.equals(exists.get(pkg))) {
                        PRESENT.add(pkg);
                        ABSENT.remove(pkg);
                    } else {
                        boolean had = PRESENT.remove(pkg);
                        if (CACHE.remove(pkg) != null) had = true;
                        ABSENT.add(pkg);
                        BROKEN.remove(pkg);
                        if (had) bumpLocked(pkg);
                    }
                }
            }
        } catch (RuntimeException | OutOfMemoryError e) {
            Dbg.d("tile_art", "warm failed: " + e.getClass().getSimpleName());
        } finally {
            AssetGate.exitShared();
        }
    }

    /**
     * Asks for {@code pkg}'s custom art to be decoded off the main thread at no more than {@code
     * targetWidth} (capped at 640) pixels wide. If it is already cached, known absent or known
     * undecodable nothing is scheduled. {@code onLoaded} runs on the main thread when the decode
     * finishes (success, missing or a superseded decode), so callers can always clear their latch.
     */
    static void request(Context context, String pkg, int targetWidth, Runnable onLoaded) {
        if (context == null || !TileArtFiles.validPackage(pkg)) return;
        final Context app = context.getApplicationContext();
        final int width =
                Math.max(1, Math.min(TileArtFiles.MAX_WIDTH, Math.max(1, targetWidth)));
        final boolean cachedHit;
        final int version;
        final String key;
        final long expectedEpoch = AssetGate.snapshot();
        if (expectedEpoch < 0) {
            // A restore or startup recovery holds the exclusive gate: defer on the tile-art IO
            // queue until it releases, then ask again on the main thread. Never post a failed
            // callback while the gate is held (AppArt would redraw and request in a spin).
            try {
                IO.execute(
                        () -> {
                            AssetGate.enterSharedFresh();
                            AssetGate.exitShared();
                            post(() -> request(app, pkg, targetWidth, onLoaded));
                        });
            } catch (RuntimeException e) {
                Dbg.d("tile_art", "request defer failed: " + e.getClass().getSimpleName());
            }
            return;
        }
        synchronized (LOCK) {
            if (CACHE.get(pkg) != null) {
                cachedHit = true;
                version = 0;
                key = null;
            } else if (ABSENT.contains(pkg) || BROKEN.contains(pkg)) {
                return;
            } else {
                cachedHit = false;
                version = versionLocked(pkg);
                key = pkg + "@" + version;
                List<Runnable> list = WAITING.get(key);
                if (list != null) {
                    if (onLoaded != null) list.add(onLoaded);
                    return;
                }
                list = new ArrayList<>();
                if (onLoaded != null) list.add(onLoaded);
                WAITING.put(key, list);
            }
        }
        if (cachedHit) {
            post(onLoaded);
            return;
        }
        try {
            IO.execute(() -> load(app, pkg, width, version, key, expectedEpoch));
        } catch (RuntimeException e) {
            Dbg.d("tile_art", "request failed: " + e.getClass().getSimpleName());
            List<Runnable> done;
            synchronized (LOCK) {
                done = WAITING.remove(key);
            }
            postAll(done);
        }
    }

    private static void load(
            Context app,
            String pkg,
            int targetWidth,
            int version,
            String key,
            long expectedEpoch) {
        if (!AssetGate.enterShared(expectedEpoch)) {
            List<Runnable> done;
            synchronized (LOCK) {
                done = WAITING.remove(key);
            }
            postAll(done);
            return;
        }
        try {
            Bitmap bitmap = null;
            boolean exists = false;
            try {
                File dir = dirFor(app);
                File file = TileArtFiles.child(dir, pkg);
                exists = file != null && file.isFile() && TileArtFiles.isInside(dir, file);
                if (exists && withinImportCap(file.length())) bitmap = decodeStored(file, targetWidth);
            } catch (RuntimeException | OutOfMemoryError e) {
                Dbg.d("tile_art", "load failed: " + e.getClass().getSimpleName());
                if (bitmap != null) { bitmap.recycle(); bitmap = null; }
            }
            List<Runnable> done;
            synchronized (LOCK) {
                if (versionLocked(pkg) == version) {
                    if (!exists) {
                        PRESENT.remove(pkg); ABSENT.add(pkg); BROKEN.remove(pkg); CACHE.remove(pkg);
                    } else {
                        PRESENT.add(pkg); ABSENT.remove(pkg);
                        if (bitmap != null) { BROKEN.remove(pkg); CACHE.put(pkg, bitmap); }
                        else { BROKEN.add(pkg); CACHE.remove(pkg); }
                    }
                } else if (bitmap != null) {
                    // A remove/invalidate/import superseded this decode: drop it, never repopulate.
                    bitmap.recycle();
                }
                done = WAITING.remove(key);
            }
            postAll(done);
        } finally {
            AssetGate.exitShared();
        }
    }

    /**
     * Copies a picture chosen in the system picker for {@code pkg} and stores its re-encoded tile
     * cache file atomically. Any failure deletes the temporary file, keeps the old art and calls
     * {@code callback.done(false)} on the main thread; success calls {@code done(true)} after the
     * new file is committed. An import superseded by a remove/invalidate/import before its commit
     * is discarded and reports failure.
     */
    static void importUri(Context context, String pkg, Uri uri, @Nullable Callback callback) {
        if (context == null || uri == null || !TileArtFiles.validPackage(pkg)) {
            notifyImport(callback, false);
            return;
        }
        final Context app = context.getApplicationContext();
        final long expectedEpoch = AssetGate.snapshot();
        final int expected;
        synchronized (LOCK) {
            // Register in VERSIONS (a bump also supersedes older loads/imports), so invalidateAll
            // always bumps this in-flight import's generation.
            expected = bumpLocked(pkg);
        }
        try {
            IO.execute(() -> {
                boolean ok;
                try { ok = importNow(app, pkg, uri, expected, expectedEpoch); }
                catch (RuntimeException | OutOfMemoryError e) {
                    Dbg.d("tile_art", "import failed: " + e.getClass().getSimpleName());
                    ok = false;
                }
                notifyImport(callback, ok);
            });
        } catch (RuntimeException e) {
            Dbg.d("tile_art", "import failed: " + e.getClass().getSimpleName());
            notifyImport(callback, false);
        }
    }

    @WorkerThread
    private static boolean importNow(
            Context app, String pkg, Uri uri, int expected, long expectedEpoch) {
        if (!AssetGate.enterShared(expectedEpoch)) return false;
        try {
            return importNowLocked(app, pkg, uri, expected);
        } finally {
            AssetGate.exitShared();
        }
    }

    @WorkerThread
    private static boolean importNowLocked(Context app, String pkg, Uri uri, int expected) {
        File dir = null;
        File temp = null;
        Bitmap tile = null;
        boolean moved = false;
        try {
            dir = dirFor(app);
            if (!dir.isDirectory() && !dir.mkdirs()) return false;
            File target = TileArtFiles.child(dir, pkg);
            temp = TileArtFiles.tempChild(dir, pkg);
            if (target == null || temp == null || !TileArtFiles.isInside(dir, target)
                    || !TileArtFiles.isInside(dir, temp)) return false;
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
            synchronized (LOCK) {
                if (versionLocked(pkg) != expected) return false;
                try {
                    moveOver(temp, target);
                } catch (IOException e) {
                    Dbg.d("tile_art", "move failed: " + e.getClass().getSimpleName());
                    return false;
                }
                moved = true;
                bumpLocked(pkg);
                CACHE.remove(pkg);
                PRESENT.add(pkg);
                ABSENT.remove(pkg);
                BROKEN.remove(pkg);
            }
            return true;
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            Dbg.d("tile_art", "import failed: " + e.getClass().getSimpleName());
            return false;
        } finally {
            if (tile != null) tile.recycle();
            if (!moved && dir != null && temp != null) deleteQuietly(dir, temp);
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
            Files.move(temp.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Removes {@code pkg}'s stored art (and its memory cache) off the main thread. The cache is
     * cleared synchronously so a rebuild immediately shows the default art; presence changes only
     * after the delete has completed, matching the real file.
     */
    static void remove(Context context, String pkg) {
        if (context == null || !TileArtFiles.validPackage(pkg)) return;
        final Context app = context.getApplicationContext();
        final long expectedEpoch = AssetGate.snapshot();
        final int version;
        synchronized (LOCK) {
            version = bumpLocked(pkg);
            CACHE.remove(pkg);
        }
        try {
            IO.execute(() -> deleteFor(app, pkg, version, expectedEpoch));
        } catch (RuntimeException e) {
            Dbg.d("tile_art", "remove failed: " + e.getClass().getSimpleName());
        }
    }

    private static void deleteFor(Context app, String pkg, int version, long expectedEpoch) {
        if (!AssetGate.enterShared(expectedEpoch)) return;
        try {
            File dir = dirFor(app);
            File target = TileArtFiles.child(dir, pkg);
            deleteQuietly(dir, target);
            deleteQuietly(dir, TileArtFiles.tempChild(dir, pkg));
            boolean exists = target != null && target.isFile() && TileArtFiles.isInside(dir, target);
            synchronized (LOCK) {
                if (versionLocked(pkg) != version) return;
                if (exists) { PRESENT.add(pkg); ABSENT.remove(pkg); }
                else { PRESENT.remove(pkg); ABSENT.add(pkg); BROKEN.remove(pkg); CACHE.remove(pkg); }
            }
        } catch (RuntimeException | OutOfMemoryError e) {
            Dbg.d("tile_art", "remove failed: " + e.getClass().getSimpleName());
        } finally {
            AssetGate.exitShared();
        }
    }

    /** Drops the cached bitmap for {@code pkg}, invalidating any decode already in flight. */
    static void clearCache(String pkg) {
        if (!TileArtFiles.validPackage(pkg)) return;
        synchronized (LOCK) {
            bumpLocked(pkg);
            CACHE.remove(pkg);
        }
    }

    /**
     * Drops all memory presence and cache state so every stored file and in-flight decode is
     * rechecked; used after a backup restore replaced the tile-art files.
     */
    static void invalidateAll() {
        synchronized (LOCK) {
            HashSet<String> keys = new HashSet<>();
            keys.addAll(VERSIONS.keySet());
            keys.addAll(PRESENT);
            keys.addAll(ABSENT);
            keys.addAll(BROKEN);
            Map<String, Bitmap> cached = CACHE.snapshot();
            if (cached != null) keys.addAll(cached.keySet());
            for (String waitingKey : new ArrayList<>(WAITING.keySet())) {
                int at = waitingKey.indexOf('@');
                if (at > 0) keys.add(waitingKey.substring(0, at));
            }
            for (String pkg : keys) bumpLocked(pkg);
            CACHE.evictAll();
            PRESENT.clear();
            ABSENT.clear();
            BROKEN.clear();
        }
    }

    /** Drops memory state so the next request rechecks the stored file. */
    static void invalidate(String pkg) {
        if (!TileArtFiles.validPackage(pkg)) return;
        synchronized (LOCK) {
            bumpLocked(pkg);
            CACHE.remove(pkg);
            PRESENT.remove(pkg);
            ABSENT.remove(pkg);
            BROKEN.remove(pkg);
        }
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
        final long expectedEpoch = AssetGate.snapshot();
        try {
            IO.execute(() -> pruneNow(app, keep, expectedEpoch));
        } catch (RuntimeException e) {
            Dbg.d("tile_art", "prune failed: " + e.getClass().getSimpleName());
        }
    }

    @WorkerThread
    private static void pruneNow(Context app, Set<String> keep, long expectedEpoch) {
        if (!AssetGate.enterShared(expectedEpoch)) return;
        try {
            File dir = dirFor(app);
            HashSet<String> keepNames = new HashSet<>();
            for (String pkg : keep) {
                String name = TileArtFiles.fileName(pkg);
                if (name != null) keepNames.add(name);
            }
            if (dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) for (File f : files) {
                    if (f.isFile() && TileArtFiles.isInside(dir, f) && !keepNames.contains(f.getName()))
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                }
            }
            HashMap<String, Boolean> exists = new HashMap<>();
            for (String pkg : keep) {
                File target = TileArtFiles.child(dir, pkg);
                exists.put(pkg, target != null && target.isFile() && TileArtFiles.isInside(dir, target));
            }
            synchronized (LOCK) {
                for (String pkg : keep) {
                    if (Boolean.TRUE.equals(exists.get(pkg))) { PRESENT.add(pkg); ABSENT.remove(pkg); }
                    else {
                        boolean had = PRESENT.remove(pkg);
                        if (CACHE.remove(pkg) != null) had = true;
                        ABSENT.add(pkg); BROKEN.remove(pkg);
                        if (had) bumpLocked(pkg);
                    }
                }
                for (String pkg : new ArrayList<>(PRESENT)) {
                    if (keep.contains(pkg)) continue;
                    bumpLocked(pkg); CACHE.remove(pkg);
                    PRESENT.remove(pkg); ABSENT.remove(pkg); BROKEN.remove(pkg);
                }
                for (String pkg : new ArrayList<>(ABSENT)) if (!keep.contains(pkg)) ABSENT.remove(pkg);
                for (String pkg : new ArrayList<>(BROKEN)) if (!keep.contains(pkg)) BROKEN.remove(pkg);
                Map<String, Bitmap> cached = CACHE.snapshot();
                if (cached != null) for (String pkg : new ArrayList<>(cached.keySet())) {
                    if (!keep.contains(pkg)) { bumpLocked(pkg); CACHE.remove(pkg); }
                }
            }
        } catch (RuntimeException | OutOfMemoryError e) {
            Dbg.d("tile_art", "prune failed: " + e.getClass().getSimpleName());
        } finally {
            AssetGate.exitShared();
        }
    }

    /** Frees custom art bitmaps under memory pressure, keeping the byte-bounded cache honest. */
    static void trim(int level) {
        synchronized (LOCK) {
            if (level >= AppRepo.TRIM_BACKGROUND) CACHE.evictAll();
            else if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                CACHE.trimToSize(CACHE.maxSize() / 3);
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

    private static int versionLocked(String pkg) {
        Integer v = VERSIONS.get(pkg);
        return v == null ? 0 : v;
    }

    private static int bumpLocked(String pkg) {
        int next = versionLocked(pkg) + 1;
        VERSIONS.put(pkg, next);
        return next;
    }

    private static void notifyImport(@Nullable Callback callback, boolean ok) {
        if (callback != null) MAIN.post(() -> callback.done(ok));
    }

    private static void post(@Nullable Runnable callback) {
        if (callback != null) MAIN.post(callback);
    }

    private static void postAll(@Nullable List<Runnable> done) {
        if (done == null || done.isEmpty()) return;
        final List<Runnable> callbacks = done;
        MAIN.post(
                () -> {
                    for (Runnable r : callbacks) r.run();
                });
    }
}
