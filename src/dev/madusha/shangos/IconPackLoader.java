package dev.madusha.shangos;

import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import org.xmlpull.v1.XmlPullParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Installed icon packs: discovery through package queries, the selected pack's bounded {@code
 * appfilter.xml}, and drawable decoding into a byte-bounded cache. It never loads code from a pack
 * (no class loader, no reflection), never writes a file and needs no permission: the pack's own
 * resources are read through {@link PackageManager#getResourcesForApplication}. A missing,
 * uninstalled or broken pack simply yields no icon, so the bundled app icon shows.
 *
 * <p>The selected pack is process state set by {@link #configure} from {@link Prefs}; the Settings
 * row ({@link IconPackSettings}) changes it. {@link AppArt}, {@link FolderTile} and {@link
 * IconStack} ask for an icon while drawing; a miss starts a background read and {@code onLoaded}
 * redraws on the main thread. {@link AppRepo}'s package-change receiver forwards changes so an
 * updated or uninstalled pack is re-read, and {@link Lifecycle} forwards memory trims.
 *
 * <p>A pack's filter is looked for in {@code res/xml} (compiled XML: read with {@link
 * XmlPullParser}, never as text), then {@code res/raw}, then {@code assets} (see {@link
 * IconPackRules#SOURCES}); every path shares {@link IconPackFilter}'s byte, entry and name caps.
 */
final class IconPackLoader {
    private IconPackLoader() {}

    /**
     * Theme intent actions that installed icon packs declare. They are the ADW/Go/Nova/Apex/Zeam/
     * Lawnchair conventions, mirrored exactly in AndroidManifest's {@code <queries>} (package
     * visibility on Android 11+) and checked by {@code tools/verify-claims.sh}.
     */
    static final String ADW_THEME = "org.adw.launcher.THEME";

    static final String GO_THEME = "com.gau.go.launcherex.theme";
    static final String NOVA_THEME = "com.novalauncher.THEME";
    static final String TESLA_THEME = "com.teslacoilsw.launcher.THEME";
    static final String APEX_THEME = "com.anddoes.launcher.THEME";
    static final String ZEAM_THEME = "org.zeam.intent.action.THEME";
    static final String LAWNCHAIR_ICONPACK = "ch.deletescape.lawnchair.ICONPACK";

    static final String[] THEME_ACTIONS = {
        ADW_THEME, GO_THEME, NOVA_THEME, TESLA_THEME, APEX_THEME, ZEAM_THEME, LAWNCHAIR_ICONPACK
    };

    /** Go Launcher also publishes packs as MAIN activities under this category. */
    static final String GO_CATEGORY = GO_THEME;

    /** Decoded pack icons are at most this wide/high: a tile never draws one larger. */
    static final int TARGET_PX = 144;

    /** A pack drawable is read from its resource stream no larger than this. */
    static final long MAX_DRAWABLE_BYTES = 2L << 20;

    /** Refuse absurd intrinsic dimensions before drawing a drawable. */
    static final int MAX_DRAWABLE_SIDE = 4096;

    /** About 100 decoded 144 px icons; only icon-pack users allocate it. */
    static final int CACHE_BYTES = 8 * 1024 * 1024;

    /** One installed pack, as the Settings menu lists it. */
    static final class Pack {
        final String pkg, label;

        Pack(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }

    private static final Object LOCK = new Object();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IO =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread t = new Thread(r, "shangOS icon pack");
                        t.setDaemon(true);
                        t.setPriority(Thread.MIN_PRIORITY + 1);
                        return t;
                    });

    private static final LruCache<String, Bitmap> CACHE = new BytesCache(CACHE_BYTES);
    private static final Set<String> MISSING = new HashSet<>();
    private static final Map<String, Integer> ATTEMPTS = new HashMap<>();
    private static final Map<String, List<Runnable>> WAITING = new HashMap<>();
    private static final List<Runnable> FILTER_WAITING = new ArrayList<>();

    /** Drawing views, weakly: a pack change or trim can ask them to repaint. */
    private static final Map<Runnable, Boolean> OBSERVERS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static String active = "";
    private static IconPackFilter filter = IconPackFilter.empty();
    private static boolean filterLoaded = true, loadingFilter;
    private static int filterGeneration, cacheGeneration;

    private static final class BytesCache extends LruCache<String, Bitmap> {
        BytesCache(int bytes) {
            super(bytes);
        }

        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getAllocationByteCount();
        }
    }

    // ---- Discovery ----

    /** Every installed theme package, by label. Main thread; a few PackageManager queries. */
    static List<Pack> packs(Context context) {
        if (context == null) return Collections.emptyList();
        PackageManager pm = context.getPackageManager();
        LinkedHashMap<String, Pack> found = new LinkedHashMap<>();
        for (String action : THEME_ACTIONS) collect(pm, new Intent(action), found);
        collect(pm, new Intent(Intent.ACTION_MAIN).addCategory(GO_CATEGORY), found);
        ArrayList<Pack> list = new ArrayList<>(found.values());
        Collections.sort(list, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return list;
    }

    private static void collect(PackageManager pm, Intent intent, Map<String, Pack> found) {
        List<ResolveInfo> infos;
        try {
            infos = pm.queryIntentActivities(intent, 0);
        } catch (RuntimeException e) {
            return;
        }
        if (infos == null) return;
        for (ResolveInfo info : infos) {
            if (info == null || info.activityInfo == null) continue;
            String pkg = info.activityInfo.packageName;
            if (!TileArtFiles.validPackage(pkg) || found.containsKey(pkg)) continue;
            if (!hasFilter(pm, pkg)) continue; // a wallpaper-only theme is not an icon pack
            String label = "";
            try {
                CharSequence text = info.loadLabel(pm);
                if (text != null) label = text.toString().trim();
            } catch (RuntimeException ignored) {
                // Fall back to the package name below.
            }
            found.put(pkg, new Pack(pkg, label.isEmpty() ? pkg : label));
        }
    }

    /** True when the package ships an appfilter in any supported place (a theme may have none). */
    private static boolean hasFilter(PackageManager pm, String pkg) {
        try {
            Resources res = pm.getResourcesForApplication(pkg);
            if (res.getIdentifier("appfilter", "xml", pkg) != 0
                    || res.getIdentifier("appfilter", "raw", pkg) != 0) return true;
            for (String name : IconPackRules.ASSET_NAMES)
                try (InputStream in = res.getAssets().open(name)) {
                    if (in != null) return true;
                } catch (IOException ignored) {
                    // try the next asset name
                }
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return false;
        }
        return false;
    }

    /** The installed pack's label, or null when it is not installed (anymore). */
    @Nullable
    static String label(Context context, String pkg) {
        if (context == null || !TileArtFiles.validPackage(pkg)) return null;
        try {
            PackageManager pm = context.getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            CharSequence label = pm.getApplicationLabel(info);
            return label == null ? pkg : label.toString();
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return null;
        }
    }

    // ---- The selected pack ----

    /**
     * Selects {@code pkg} (empty or invalid: none), dropping the previous pack's filter and art.
     * Asking again for the same pack retries only an empty filter (a transient read failure); a
     * usable filter or a read already in flight is left alone.
     */
    static void configure(Context context, String pkg) {
        final String safe = IconPackRules.packageName(pkg);
        final int generation;
        final List<Runnable> waiting, notify;
        synchronized (LOCK) {
            if (safe.equals(active)) {
                if (safe.isEmpty() || loadingFilter || IconPackRules.usable(filter)) return;
            }
            active = safe;
            generation = ++filterGeneration;
            cacheGeneration++;
            filter = IconPackFilter.empty();
            filterLoaded = safe.isEmpty();
            loadingFilter = !safe.isEmpty();
            CACHE.evictAll();
            MISSING.clear();
            ATTEMPTS.clear();
            waiting = IconPackRules.drainWaiting(WAITING);
            notify = new ArrayList<>(FILTER_WAITING);
            FILTER_WAITING.clear();
        }
        postAll(waiting);
        postAll(notify);
        repaintAll();
        if (!safe.isEmpty()) scheduleFilter(context, safe, generation);
    }

    /**
     * A package was added, replaced or removed. The selected pack is re-read; another app's stale
     * pack icons are dropped. Called from {@link AppRepo}'s one receiver.
     */
    static void packageChanged(Context context, String pkg) {
        if (context == null || pkg == null) return;
        String pack;
        synchronized (LOCK) {
            pack = active;
        }
        if (pkg.equals(pack)) {
            configure(context, "");
            configure(context, pack);
        } else {
            forget(pkg);
        }
    }

    /** Checks the selected pack is still installed (after an app-list refresh). */
    static void verify(Context context) {
        String pack;
        synchronized (LOCK) {
            pack = active;
        }
        if (pack.isEmpty()) return;
        try {
            context.getPackageManager().getPackageInfo(pack, 0);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            configure(context, "");
        }
    }

    private static void forget(String pkg) {
        ArrayList<Runnable> done = new ArrayList<>();
        synchronized (LOCK) {
            cacheGeneration++;
            Map<String, Bitmap> cached = CACHE.snapshot();
            if (cached != null)
                for (String key : new ArrayList<>(cached.keySet()))
                    if (key.contains("|" + pkg + "|")) CACHE.remove(key);
            for (String key : new ArrayList<>(MISSING)) if (key.contains("|" + pkg + "|")) MISSING.remove(key);
            for (String key : new ArrayList<>(ATTEMPTS.keySet()))
                if (key.contains("|" + pkg + "|")) ATTEMPTS.remove(key);
            for (String key : new ArrayList<>(WAITING.keySet()))
                if (key.contains("|" + pkg + "|")) {
                    List<Runnable> list = WAITING.remove(key);
                    if (list != null) done.addAll(list);
                }
        }
        postAll(done);
    }

    // ---- Filter loading ----

    private static void scheduleFilter(Context context, String pack, int generation) {
        final Context app = context.getApplicationContext();
        try {
            IO.execute(() -> loadFilterNow(app, pack, generation));
        } catch (RuntimeException e) {
            Dbg.d("icon_pack", "filter request failed: " + e.getClass().getSimpleName());
            finishFilter(generation, IconPackFilter.empty());
        }
    }

    @WorkerThread
    private static void loadFilterNow(Context app, String pack, int generation) {
        IconPackFilter parsed = IconPackFilter.empty();
        try {
            parsed = readFilter(app, pack);
        } catch (RuntimeException | StackOverflowError | OutOfMemoryError e) {
            Dbg.d("icon_pack", "filter unreadable: " + e.getClass().getSimpleName());
        } finally {
            finishFilter(generation, parsed);
        }
    }

    /**
     * The first usable filter among the supported places: {@code res/xml} (compiled XML, read with
     * a pull parser), {@code res/raw} (text) and {@code assets} (text). Every path is capped.
     */
    @WorkerThread
    private static IconPackFilter readFilter(Context app, String pack) {
        Resources res;
        try {
            res = app.getPackageManager().getResourcesForApplication(pack);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return IconPackFilter.empty();
        }
        for (IconPackRules.Source source : IconPackRules.SOURCES) {
            IconPackFilter parsed = null;
            try {
                switch (source) {
                    case XML:
                        int xml = res.getIdentifier("appfilter", "xml", pack);
                        if (xml != 0) parsed = readXml(res, xml);
                        break;
                    case RAW:
                        int raw = res.getIdentifier("appfilter", "raw", pack);
                        if (raw != 0) parsed = readText(res, raw);
                        break;
                    default:
                        parsed = readAssets(res.getAssets());
                }
            } catch (RuntimeException | StackOverflowError e) {
                Dbg.d("icon_pack", "filter source failed: " + e.getClass().getSimpleName());
                parsed = null;
            }
            if (IconPackRules.usable(parsed)) return parsed;
        }
        return IconPackFilter.empty();
    }

    /**
     * Reads a compiled XML resource with {@link XmlPullParser}. Its bytes are binary AXML, so they
     * are never handed to the text parser; {@link IconPackFilter.Entries} applies the same caps and
     * validators as every other source.
     */
    @WorkerThread
    @Nullable
    private static IconPackFilter readXml(Resources res, int id) {
        long length = resourceLength(res, id);
        if (length > IconPackFilter.MAX_BYTES) return null;
        XmlResourceParser parser = null;
        try {
            parser = res.getXml(id);
            return IconPackFilter.read(parser);
        } catch (Exception | StackOverflowError e) {
            Dbg.d("icon_pack", "compiled filter unreadable: " + e.getClass().getSimpleName());
            return null;
        } finally {
            if (parser != null)
                try {
                    parser.close();
                } catch (RuntimeException ignored) {
                }
        }
    }

    /** Declared size of a resource, or -1 when unknown (the entry cap still bounds AXML). */
    private static long resourceLength(Resources res, int id) {
        try (AssetFileDescriptor fd = res.openRawResourceFd(id)) {
            return fd == null ? -1 : fd.getLength();
        } catch (IOException | RuntimeException e) {
            return -1;
        }
    }

    @WorkerThread
    @Nullable
    private static IconPackFilter readText(Resources res, int id) {
        try (InputStream in = res.openRawResource(id)) {
            byte[] data = TileArtFiles.readCapped(in, IconPackFilter.MAX_BYTES);
            return data == null
                    ? null
                    : IconPackFilter.parse(new String(data, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException | StackOverflowError e) {
            return null;
        }
    }

    @WorkerThread
    @Nullable
    private static IconPackFilter readAssets(AssetManager assets) {
        for (String name : IconPackRules.ASSET_NAMES) {
            try (InputStream in = assets.open(name)) {
                byte[] data = TileArtFiles.readCapped(in, IconPackFilter.MAX_BYTES);
                if (data == null) return null;
                IconPackFilter parsed =
                        IconPackFilter.parse(new String(data, StandardCharsets.UTF_8));
                if (IconPackRules.usable(parsed)) return parsed;
            } catch (IOException | RuntimeException | StackOverflowError ignored) {
                // try the next asset name
            }
        }
        return null;
    }

    private static void finishFilter(int generation, IconPackFilter parsed) {
        List<Runnable> done;
        synchronized (LOCK) {
            if (generation != filterGeneration) return;
            filter = parsed;
            filterLoaded = true;
            loadingFilter = false;
            done = new ArrayList<>(FILTER_WAITING);
            FILTER_WAITING.clear();
        }
        postAll(done);
    }

    // ---- Pictures ----

    /**
     * The pack's picture for {@code app} if it is cached; otherwise null and it is decoded in the
     * background, with {@code onLoaded} posted on the main thread when done. Null while the pack's
     * filter is still loading, when the pack does not map the app, or when the drawable is broken.
     */
    @Nullable
    static Bitmap icon(Context context, App app, @Nullable Runnable onLoaded) {
        if (context == null || app == null || app.component == null) return null;
        observe(onLoaded);
        final String activity = app.component.getClassName();
        final String pack, drawable, key;
        final int filterGen, cacheGen;
        boolean startFilter = false;
        synchronized (LOCK) {
            if (active.isEmpty()) return null;
            pack = active;
            filterGen = filterGeneration;
            cacheGen = cacheGeneration;
            if (!filterLoaded) {
                // A view asks again on every draw: keep each callback once.
                if (onLoaded != null && !FILTER_WAITING.contains(onLoaded))
                    FILTER_WAITING.add(onLoaded);
                if (!loadingFilter) {
                    loadingFilter = true;
                    startFilter = true;
                }
                drawable = null;
                key = null;
            } else {
                drawable = filter.drawableFor(app.pkg, activity);
                if (drawable == null) return null;
                key = pack + '|' + app.pkg + '|' + activity;
                Bitmap hit = CACHE.get(key);
                if (hit != null) return hit;
                if (MISSING.contains(key)) return null;
                List<Runnable> list = WAITING.get(key);
                if (list != null) {
                    if (onLoaded != null && !list.contains(onLoaded)) list.add(onLoaded);
                    return null;
                }
                list = new ArrayList<>();
                if (onLoaded != null) list.add(onLoaded);
                WAITING.put(key, list);
            }
        }
        if (startFilter) {
            scheduleFilter(context, pack, filterGen);
            return null;
        }
        final Context appContext = context.getApplicationContext();
        final String pkg = app.pkg;
        try {
            IO.execute(() -> decode(appContext, pack, pkg, activity, drawable, key, cacheGen));
        } catch (RuntimeException e) {
            Dbg.d("icon_pack", "icon request failed: " + e.getClass().getSimpleName());
            List<Runnable> done;
            synchronized (LOCK) {
                done = WAITING.remove(key);
            }
            postAll(done);
        }
        return null;
    }

    @WorkerThread
    private static void decode(
            Context app, String pack, String pkg, String activity, String drawable, String key,
            int cacheGen) {
        Bitmap bitmap = null;
        boolean permanent = false;
        List<Runnable> done;
        try {
            Result result = render(app, pack, drawable);
            if (result != null) {
                bitmap = result.bitmap;
                permanent = result.permanent;
            }
        } catch (RuntimeException | OutOfMemoryError | StackOverflowError e) {
            Dbg.d("icon_pack", "decode failed: " + e.getClass().getSimpleName());
            if (bitmap != null) {
                bitmap.recycle();
                bitmap = null;
            }
        } finally {
            synchronized (LOCK) {
                if (cacheGen == cacheGeneration) {
                    if (bitmap != null) {
                        CACHE.put(key, bitmap);
                        ATTEMPTS.remove(key);
                    } else {
                        int attempts = IconPackRules.nextAttempts(attemptsLocked(key));
                        ATTEMPTS.put(key, attempts);
                        // A transient OOM/read error is retried, then left alone; a trim expires it.
                        if (IconPackRules.rememberFailure(permanent, attempts)) MISSING.add(key);
                    }
                } else if (bitmap != null) {
                    bitmap.recycle();
                }
                done = WAITING.remove(key);
            }
            postAll(done);
        }
    }

    private static int attemptsLocked(String key) {
        Integer attempts = ATTEMPTS.get(key);
        return attempts == null ? -1 : attempts;
    }

    /** A decoded picture, or the reason there is none: a permanent miss or a retryable failure. */
    private static final class Result {
        final Bitmap bitmap;
        final boolean permanent;

        Result(@Nullable Bitmap bitmap, boolean permanent) {
            this.bitmap = bitmap;
            this.permanent = permanent;
        }
    }

    @WorkerThread
    @Nullable
    private static Result render(Context app, String pack, String drawable) {
        PackageManager pm = app.getPackageManager();
        Resources res;
        try {
            res = pm.getResourcesForApplication(pack);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return new Result(null, false); // the pack may be being updated: retryable
        }
        int id;
        try {
            id = res.getIdentifier(drawable, "drawable", pack);
            if (id == 0) id = res.getIdentifier(drawable, "mipmap", pack);
        } catch (RuntimeException e) {
            return new Result(null, false);
        }
        if (id == 0) return new Result(null, true); // the pack has no such drawable
        Bitmap bitmap = null;
        try (InputStream in = res.openRawResource(id)) {
            byte[] data = TileArtFiles.readCapped(in, MAX_DRAWABLE_BYTES);
            if (data != null && data.length > 0)
                bitmap = Images.decode(data, TARGET_PX, Bitmap.Config.ARGB_8888);
        } catch (IOException | RuntimeException ignored) {
            // A vector or other non-bitmap drawable: draw it below instead.
        }
        if (bitmap == null) bitmap = draw(res, id);
        // A broken drawable retries a bounded number of times, then rests as a miss.
        return new Result(scaleDown(bitmap), false);
    }

    /** Draws a non-bitmap (or undecodable) drawable into a fixed-size bitmap, bounds checked. */
    @Nullable
    private static Bitmap draw(Resources res, int id) {
        Drawable drawable;
        try {
            drawable = res.getDrawable(id, null);
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
        if (drawable == null) return null;
        int w = drawable.getIntrinsicWidth(), h = drawable.getIntrinsicHeight();
        if (w > MAX_DRAWABLE_SIDE || h > MAX_DRAWABLE_SIDE) return null;
        if (w > 0 && h > 0 && !Images.validBounds(w, h)) return null;
        Bitmap out = null;
        try {
            out = Bitmap.createBitmap(TARGET_PX, TARGET_PX, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            drawable.setBounds(0, 0, TARGET_PX, TARGET_PX);
            drawable.draw(canvas);
            return out;
        } catch (RuntimeException | OutOfMemoryError e) {
            if (out != null) out.recycle();
            return null;
        }
    }

    /** Keeps a decoded icon inside the cache's small square budget, preserving its aspect. */
    @Nullable
    private static Bitmap scaleDown(Bitmap src) {
        if (src == null) return null;
        int w = src.getWidth(), h = src.getHeight();
        if (w <= 0 || h <= 0) {
            src.recycle();
            return null;
        }
        if (w <= TARGET_PX && h <= TARGET_PX) return src;
        float ratio = Math.min(TARGET_PX / (float) w, TARGET_PX / (float) h);
        int nw = Math.max(1, Math.round(w * ratio)), nh = Math.max(1, Math.round(h * ratio));
        try {
            Bitmap out = Bitmap.createScaledBitmap(src, nw, nh, true);
            if (out != src) src.recycle();
            return out;
        } catch (RuntimeException | OutOfMemoryError e) {
            src.recycle();
            return null;
        }
    }

    /**
     * Frees pack icons under memory pressure (same levels as {@link AppRepo}/{@link TileArtStore})
     * and expires remembered failures, so a transient miss can be tried again. Visible views are
     * asked to repaint and re-request.
     */
    static void trim(int level) {
        synchronized (LOCK) {
            if (level >= AppRepo.TRIM_BACKGROUND) CACHE.evictAll();
            else if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                CACHE.trimToSize(CACHE.maxSize() / 3);
            else return; // a small trim keeps pictures and failures
            MISSING.clear();
            ATTEMPTS.clear();
        }
        repaintAll();
    }

    /** Drops every pack picture so the next draw re-reads the pack (used after a restore). */
    static void invalidateAll() {
        synchronized (LOCK) {
            cacheGeneration++;
            CACHE.evictAll();
            MISSING.clear();
            ATTEMPTS.clear();
        }
        repaintAll();
    }

    /** Remembers a drawing view's redraw callback weakly, so a change can repaint it. */
    private static void observe(@Nullable Runnable callback) {
        if (callback != null) OBSERVERS.put(callback, Boolean.TRUE);
    }

    /** Asks every remembered view to repaint; its next draw re-reads the pack. */
    private static void repaintAll() {
        List<Runnable> views;
        synchronized (OBSERVERS) {
            views = new ArrayList<>(OBSERVERS.keySet());
        }
        postAll(views);
    }

    private static void postAll(@Nullable List<Runnable> done) {
        if (done == null || done.isEmpty()) return;
        final List<Runnable> callbacks = done;
        MAIN.post(
                () -> {
                    for (Runnable r : callbacks) if (r != null) r.run();
                });
    }
}
