package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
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

    /**
     * The profile whose art this process shows. Set at UI start and on every profile switch;
     * {@link #activate} clears all memory state when it changes, and every cache/index key carries
     * the profile id so a stale decode can never surface another profile's picture.
     */
    private static volatile String PROFILE = Profiles.DEFAULT_ID;

    /**
     * The profile that inherits 0.9.x shared tile art. Usually an adult even when a Kid is active,
     * so upgrading in Kids mode does not hand an adult's pictures to the Kid.
     */
    private static volatile String LEGACY_OWNER = Profiles.DEFAULT_ID;

    private static final Set<String> PRESENT = new HashSet<>();
    private static final Set<String> ABSENT = new HashSet<>();
    private static final Set<String> BROKEN = new HashSet<>();
    private static final Map<String, Integer> VERSIONS = new HashMap<>();
    private static final Map<String, List<Runnable>> WAITING = new HashMap<>();

    private static String keyOf(String profile, String pkg) { return profile + "/" + pkg; }

    private static String key(String pkg) { return keyOf(PROFILE, pkg); }

    /**
     * Sets the profile whose art is shown. On a change every in-flight decode/import generation is
     * bumped and the presence index and bitmap cache are dropped, so no bitmap, presence answer or
     * pending request from the previous profile can reach the new one. A null/invalid id means the
     * default "me" profile.
     */
    static void activate(String profileId) {
        activate(profileId, profileId);
    }

    /**
     * Sets the profile whose art is shown and the profile that inherits 0.9.x shared files (an
     * adult, see {@link Profiles#legacyArtOwner}). On a profile change every in-flight
     * decode/import generation is bumped and the presence index and bitmap cache are dropped, so
     * no bitmap, presence answer or pending request from the previous profile can reach the new
     * one. Null/invalid ids fall back to the default "me" profile.
     */
    static void activate(String profileId, String legacyOwnerId) {
        String id = Profiles.validId(profileId) ? profileId : Profiles.DEFAULT_ID;
        String legacyOwner =
                Profiles.validId(legacyOwnerId) ? legacyOwnerId : id;
        synchronized (LOCK) {
            LEGACY_OWNER = legacyOwner;
            if (id.equals(PROFILE)) return;
            HashSet<String> keys = new HashSet<>();
            keys.addAll(VERSIONS.keySet());
            keys.addAll(PRESENT);
            keys.addAll(ABSENT);
            keys.addAll(BROKEN);
            Map<String, Bitmap> cached = TileArtImage.CACHE.snapshot();
            if (cached != null) keys.addAll(cached.keySet());
            for (String waitingKey : new ArrayList<>(WAITING.keySet())) {
                int at = waitingKey.indexOf('@');
                if (at > 0) keys.add(waitingKey.substring(0, at));
            }
            for (String k : keys) bumpLocked(k);
            TileArtImage.CACHE.evictAll();
            PRESENT.clear();
            ABSENT.clear();
            BROKEN.clear();
            PROFILE = id;
        }
    }

    /**
     * True when custom art is known to exist for {@code pkg} in the active profile. Reads only the
     * in-memory index warmed off-main for installed packages and kept by imports, removes and
     * pruning; never touches disk on the calling thread.
     */
    static boolean has(Context context, String pkg) {
        if (context == null || !TileArtFiles.validPackage(pkg)) return false;
        synchronized (LOCK) {
            String key = key(pkg);
            return TileArtImage.CACHE.get(key) != null || PRESENT.contains(key);
        }
    }

    /** The decoded tile art if it is in the memory cache; memory only, never disk. */
    @Nullable
    static Bitmap cached(String pkg) {
        if (!TileArtFiles.validPackage(pkg)) return null;
        synchronized (LOCK) {
            return TileArtImage.CACHE.get(key(pkg));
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
        final String profile = PROFILE;
        final String legacyOwner = LEGACY_OWNER;
        final long expectedEpoch = AssetGate.snapshot();
        try {
            IO.execute(() -> warmNow(app, profile, legacyOwner, pkgs, expectedEpoch));
        } catch (RuntimeException e) {
            Dbg.d("tile_art", "warm failed: " + e.getClass().getSimpleName());
        }
    }

    @WorkerThread
    private static void warmNow(
            Context app, String profile, String legacyOwner, List<String> pkgs, long expectedEpoch) {
        // A restore ran first: wait for it and read the restored files (presence only).
        if (!AssetGate.enterShared(expectedEpoch)) AssetGate.enterSharedFresh();
        try {
            TileArtMigration.migrate(app, legacyOwner);
            File dir = dirFor(app, profile);
            HashMap<String, Boolean> exists = new HashMap<>();
            for (String pkg : pkgs) {
                File target = TileArtFiles.child(dir, pkg);
                exists.put(pkg, target != null && target.isFile() && TileArtFiles.isInside(dir, target));
            }
            synchronized (LOCK) {
                for (String pkg : pkgs) {
                    String key = keyOf(profile, pkg);
                    if (Boolean.TRUE.equals(exists.get(pkg))) {
                        PRESENT.add(key);
                        ABSENT.remove(key);
                    } else {
                        boolean had = PRESENT.remove(key);
                        if (TileArtImage.CACHE.remove(key) != null) had = true;
                        ABSENT.add(key);
                        BROKEN.remove(key);
                        if (had) bumpLocked(key);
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
        final String profile = PROFILE;
        final String pkgKey = keyOf(profile, pkg);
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
            if (TileArtImage.CACHE.get(pkgKey) != null) {
                cachedHit = true;
                version = 0;
                key = null;
            } else if (ABSENT.contains(pkgKey) || BROKEN.contains(pkgKey)) {
                return;
            } else {
                cachedHit = false;
                version = versionLocked(pkgKey);
                key = pkgKey + "@" + version;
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
            IO.execute(() -> load(app, profile, pkg, pkgKey, width, version, key, expectedEpoch));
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
            String profile,
            String pkg,
            String pkgKey,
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
                File dir = dirFor(app, profile);
                File file = TileArtFiles.child(dir, pkg);
                exists = file != null && file.isFile() && TileArtFiles.isInside(dir, file);
                if (exists && TileArtImage.withinImportCap(file.length())) bitmap = TileArtImage.decodeStored(file, targetWidth);
            } catch (RuntimeException | OutOfMemoryError e) {
                Dbg.d("tile_art", "load failed: " + e.getClass().getSimpleName());
                if (bitmap != null) { bitmap.recycle(); bitmap = null; }
            }
            List<Runnable> done;
            synchronized (LOCK) {
                if (versionLocked(pkgKey) == version) {
                    if (!exists) {
                        PRESENT.remove(pkgKey); ABSENT.add(pkgKey); BROKEN.remove(pkgKey); TileArtImage.CACHE.remove(pkgKey);
                    } else {
                        PRESENT.add(pkgKey); ABSENT.remove(pkgKey);
                        if (bitmap != null) { BROKEN.remove(pkgKey); TileArtImage.CACHE.put(pkgKey, bitmap); }
                        else { BROKEN.add(pkgKey); TileArtImage.CACHE.remove(pkgKey); }
                    }
                } else if (bitmap != null) {
                    // A remove/invalidate/import/profile switch superseded this decode: drop it.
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
        final String profile = PROFILE;
        final String legacyOwner = LEGACY_OWNER;
        final String pkgKey = keyOf(profile, pkg);
        final long expectedEpoch = AssetGate.snapshot();
        final int expected;
        synchronized (LOCK) {
            // Register in VERSIONS (a bump also supersedes older loads/imports), so invalidateAll
            // always bumps this in-flight import's generation.
            expected = bumpLocked(pkgKey);
        }
        try {
            IO.execute(() -> {
                boolean ok;
                try { ok = importNow(app, profile, legacyOwner, pkg, pkgKey, uri, expected, expectedEpoch); }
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
            Context app,
            String profile,
            String legacyOwner,
            String pkg,
            String pkgKey,
            Uri uri,
            int expected,
            long expectedEpoch) {
        if (!AssetGate.enterShared(expectedEpoch)) return false;
        try {
            TileArtMigration.migrate(app, legacyOwner);
            return importNowLocked(app, profile, pkg, pkgKey, uri, expected);
        } finally {
            AssetGate.exitShared();
        }
    }

    @WorkerThread
    private static boolean importNowLocked(
            Context app, String profile, String pkg, String pkgKey, Uri uri, int expected) {
        File dir = null;
        File temp = null;
        Bitmap tile = null;
        boolean moved = false;
        try {
            dir = dirFor(app, profile);
            if (dir == null) return false;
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
            tile = TileArtImage.render(data, bounds.outWidth, bounds.outHeight);
            if (tile == null) return false;
            if (!TileArtImage.write(tile, temp)) return false;
            if (!TileArtFiles.isInside(dir, temp) || !TileArtFiles.isInside(dir, target))
                return false;
            synchronized (LOCK) {
                if (versionLocked(pkgKey) != expected) return false;
                try {
                    TileArtImage.moveOver(temp, target);
                } catch (IOException e) {
                    Dbg.d("tile_art", "move failed: " + e.getClass().getSimpleName());
                    return false;
                }
                moved = true;
                bumpLocked(pkgKey);
                TileArtImage.CACHE.remove(pkgKey);
                PRESENT.add(pkgKey);
                ABSENT.remove(pkgKey);
                BROKEN.remove(pkgKey);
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

    /**
     * Removes {@code pkg}'s stored art (and its memory cache) off the main thread. The cache is
     * cleared synchronously so a rebuild immediately shows the default art; presence changes only
     * after the delete has completed, matching the real file.
     */
    static void remove(Context context, String pkg) {
        if (context == null || !TileArtFiles.validPackage(pkg)) return;
        final Context app = context.getApplicationContext();
        final String profile = PROFILE;
        final String pkgKey = keyOf(profile, pkg);
        final long expectedEpoch = AssetGate.snapshot();
        final int version;
        synchronized (LOCK) {
            version = bumpLocked(pkgKey);
            TileArtImage.CACHE.remove(pkgKey);
        }
        try {
            IO.execute(() -> deleteFor(app, profile, pkg, pkgKey, version, expectedEpoch));
        } catch (RuntimeException e) {
            Dbg.d("tile_art", "remove failed: " + e.getClass().getSimpleName());
        }
    }

    private static void deleteFor(
            Context app, String profile, String pkg, String pkgKey, int version, long expectedEpoch) {
        if (!AssetGate.enterShared(expectedEpoch)) return;
        try {
            File dir = dirFor(app, profile);
            File target = TileArtFiles.child(dir, pkg);
            deleteQuietly(dir, target);
            deleteQuietly(dir, TileArtFiles.tempChild(dir, pkg));
            boolean exists = target != null && target.isFile() && TileArtFiles.isInside(dir, target);
            synchronized (LOCK) {
                if (versionLocked(pkgKey) != version) return;
                if (exists) { PRESENT.add(pkgKey); ABSENT.remove(pkgKey); }
                else { PRESENT.remove(pkgKey); ABSENT.add(pkgKey); BROKEN.remove(pkgKey); TileArtImage.CACHE.remove(pkgKey); }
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
            String key = key(pkg);
            bumpLocked(key);
            TileArtImage.CACHE.remove(key);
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
            Map<String, Bitmap> cached = TileArtImage.CACHE.snapshot();
            if (cached != null) keys.addAll(cached.keySet());
            for (String waitingKey : new ArrayList<>(WAITING.keySet())) {
                int at = waitingKey.indexOf('@');
                if (at > 0) keys.add(waitingKey.substring(0, at));
            }
            for (String pkg : keys) bumpLocked(pkg);
            TileArtImage.CACHE.evictAll();
            PRESENT.clear();
            ABSENT.clear();
            BROKEN.clear();
        }
    }

    /** Drops memory state so the next request rechecks the stored file. */
    static void invalidate(String pkg) {
        if (!TileArtFiles.validPackage(pkg)) return;
        synchronized (LOCK) {
            String key = key(pkg);
            bumpLocked(key);
            TileArtImage.CACHE.remove(key);
            PRESENT.remove(key);
            ABSENT.remove(key);
            BROKEN.remove(key);
        }
    }

    /**
     * Deletes one profile's stored tile art off the main thread, for a deleted profile or an id
     * about to be reused. Memory entries for that profile are dropped first; the delete runs on the
     * tile-art queue under {@link AssetGate} and is confined to {@code tile_art/<id>}, so other
     * profiles are never touched. A failure leaves the directory for a later retry.
     */
    static void forgetProfile(Context context, String id) {
        if (context == null || !Profiles.validId(id)) return;
        final Context app = context.getApplicationContext();
        final long expectedEpoch = AssetGate.snapshot();
        // Drop every in-memory entry (and supersede in-flight work) before the directory goes, so
        // a reused id can never read the old profile's cached bitmap.
        invalidateAll();
        try {
            IO.execute(() -> TileArtMigration.delete(app, id, expectedEpoch));
        } catch (RuntimeException e) {
            Dbg.d("tile_art", "profile delete failed: " + e.getClass().getSimpleName());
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
        final String profile = PROFILE;
        final String legacyOwner = LEGACY_OWNER;
        final long expectedEpoch = AssetGate.snapshot();
        try {
            IO.execute(() -> pruneNow(app, profile, legacyOwner, keep, expectedEpoch));
        } catch (RuntimeException e) {
            Dbg.d("tile_art", "prune failed: " + e.getClass().getSimpleName());
        }
    }

    @WorkerThread
    private static void pruneNow(
            Context app, String profile, String legacyOwner, Set<String> keep, long expectedEpoch) {
        if (!AssetGate.enterShared(expectedEpoch)) return;
        try {
            TileArtMigration.migrate(app, legacyOwner);
            File root = new File(app.getFilesDir(), TileArtFiles.DIR);
            HashSet<String> keepNames = new HashSet<>();
            for (String pkg : keep) {
                String name = TileArtFiles.fileName(pkg);
                if (name != null) keepNames.add(name);
            }
            // Uninstalled packages are pruned in every profile directory; profile directories
            // themselves are never removed, and a path outside the root is never touched.
            if (root.isDirectory()) {
                File[] entries = root.listFiles();
                if (entries != null)
                    for (File entry : entries) {
                        if (entry.isFile()) {
                            if (TileArtFiles.validFileName(entry.getName())
                                    && TileArtFiles.isInside(root, entry)
                                    && !keepNames.contains(entry.getName()))
                                //noinspection ResultOfMethodCallIgnored
                                entry.delete();
                        } else if (entry.isDirectory()
                                && Profiles.validId(entry.getName())
                                && TileArtFiles.isInside(root, entry)) {
                            File[] files = entry.listFiles();
                            if (files == null) continue;
                            for (File file : files) {
                                if (file.isFile()
                                        && TileArtFiles.isInside(entry, file)
                                        && !keepNames.contains(file.getName()))
                                    //noinspection ResultOfMethodCallIgnored
                                    file.delete();
                            }
                        }
                    }
            }
            File dir = dirFor(app, profile);
            HashMap<String, Boolean> exists = new HashMap<>();
            for (String pkg : keep) {
                File target = TileArtFiles.child(dir, pkg);
                exists.put(pkg, target != null && target.isFile() && TileArtFiles.isInside(dir, target));
            }
            HashSet<String> keepKeys = new HashSet<>();
            for (String pkg : keep) keepKeys.add(keyOf(profile, pkg));
            synchronized (LOCK) {
                for (String pkg : keep) {
                    String key = keyOf(profile, pkg);
                    if (Boolean.TRUE.equals(exists.get(pkg))) { PRESENT.add(key); ABSENT.remove(key); }
                    else {
                        boolean had = PRESENT.remove(key);
                        if (TileArtImage.CACHE.remove(key) != null) had = true;
                        ABSENT.add(key); BROKEN.remove(key);
                        if (had) bumpLocked(key);
                    }
                }
                for (String key : new ArrayList<>(PRESENT)) {
                    if (keepKeys.contains(key)) continue;
                    bumpLocked(key); TileArtImage.CACHE.remove(key);
                    PRESENT.remove(key); ABSENT.remove(key); BROKEN.remove(key);
                }
                for (String key : new ArrayList<>(ABSENT)) if (!keepKeys.contains(key)) ABSENT.remove(key);
                for (String key : new ArrayList<>(BROKEN)) if (!keepKeys.contains(key)) BROKEN.remove(key);
                Map<String, Bitmap> cached = TileArtImage.CACHE.snapshot();
                if (cached != null) for (String key : new ArrayList<>(cached.keySet())) {
                    if (!keepKeys.contains(key)) { bumpLocked(key); TileArtImage.CACHE.remove(key); }
                }
            }
        } catch (RuntimeException | OutOfMemoryError e) {
            Dbg.d("tile_art", "prune failed: " + e.getClass().getSimpleName());
        } finally {
            AssetGate.exitShared();
        }
    }

    private static File dirFor(Context app, String profile) {
        File root = new File(app.getFilesDir(), TileArtFiles.DIR);
        return TileArtFiles.profileDir(root, profile);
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
