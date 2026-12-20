package dev.madusha.shangos;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * All saved settings, typed, with their defaults. The only class that knows the key names (CI
 * checks this). Settings live in one private file; {@link #SCHEMA} lets future versions migrate old
 * data instead of guessing.
 */
final class Prefs {
    /** Bump when a key changes meaning, and add a step to {@link #migrate}. */
    static final int SCHEMA = 3;

    static final int DEFAULT_WALLPAPER = 0; // Aurora

    /**
     * Where "Your photo" sat in the list of wallpapers when schema 2 was written. A migration must
     * not follow {@code Wallpaper.PHOTO}: that moves whenever a wallpaper is added, and Prefs must
     * stay free of UI classes so the unit tests can compile it.
     */
    private static final int SCHEMA_2_PHOTO = 11;

    static final int POSTERS_OFF = 0, POSTERS_UNMETERED = 1, POSTERS_ANY = 2;

    /** The strengths of the frosted glass (Settings, Glass strength); see {@link Frost}. */
    static final int GLASS_SOFT = 0, GLASS_MEDIUM = 1, GLASS_DEEP = 2;

    /**
     * Set on a genuinely fresh install (empty preference file before this launch) so later
     * {@link Prefs} instances in the same launch (CrashGuard creates one first) still know it is
     * fresh. An existing install from an older version has other keys and no marker.
     */
    private static final String FRESH_INSTALL = "fresh_install";

    private final SharedPreferences sp;
    private final boolean priorState;

    Prefs(SharedPreferences sp) {
        this.sp = sp;
        this.priorState = detectPriorState(sp);
        migrate(sp);
    }

    /**
     * True when this launch found saved state from a previous install/launch before any defaults,
     * marker or migration wrote keys. A fresh install has an empty preference file. Existing
     * installs upgrading from a version without {@code last_seen_version} are prior state, so What's
     * new is shown once instead of being silently suppressed. Must be called before this launch's
     * first writes; the constructor captures and keeps the answer.
     */
    boolean hasPriorState() {
        return priorState;
    }

    private static boolean detectPriorState(SharedPreferences sp) {
        Map<String, ?> all = sp.getAll();
        if (all == null || all.isEmpty()) {
            // Remember this is fresh before migrate stamps v/legacy cleanup, so a second Prefs
            // instance created later in this launch (CrashGuard) still reports fresh.
            sp.edit().putBoolean(FRESH_INSTALL, true).apply();
            return false;
        }
        return !all.containsKey(FRESH_INSTALL);
    }

    static Prefs of(Context context) {
        return new Prefs(context.getSharedPreferences("shangos", Context.MODE_PRIVATE));
    }

    /**
     * Brings data written by an older version up to {@link #SCHEMA}. Newer data (a downgrade) is
     * left alone.
     */
    static void migrate(SharedPreferences sp) {
        int version = sp.getInt("v", 0);
        if (version >= SCHEMA) return;
        SharedPreferences.Editor e = sp.edit();
        if (version < 1)
            e.remove("silver_default").remove("scene_app_packages"); // keys of the upstream project
        if (version < 2) {
            int wp = sp.getInt("wallpaper", DEFAULT_WALLPAPER);
            if (wp == 8 && sp.getBoolean("photo", false)) e.putInt("wallpaper", SCHEMA_2_PHOTO);
            else if (wp >= SCHEMA_2_PHOTO) e.putInt("wallpaper", DEFAULT_WALLPAPER);
        }
        if (version < 3) {
            // Old "home_rows" was an int (1 or 2 rows on Widgets first); it now names the
            // Content first rows string, so move the old value to its own key.
            Object legacyRows = sp.getAll().get("home_rows");
            if (legacyRows instanceof Integer) {
                int rows = Math.max(1, Math.min(2, (Integer) legacyRows));
                e.putInt("home_layout_rows", rows).remove("home_rows");
            }
            if (!sp.contains("home_layout") && sp.contains("order")) {
                String order = sp.getString("order", "");
                Set<String> hidden =
                        new HashSet<>(sp.getStringSet("hidden", Collections.emptySet()));
                List<Folders.Folder> folders = Folders.parse(sp.getString("folders", ""));
                ArrayList<String> savedOrder =
                        order == null
                                ? new ArrayList<>()
                                : new ArrayList<>(Arrays.asList(order.split(",")));
                ArrayList<HomeItem> items = HomeLayout.fromOrder(savedOrder, hidden, folders);
                e.putString("home_layout", HomeLayout.serialize(items));
            }
        }
        e.putInt("v", SCHEMA).apply();
    }

    // ---- Switches shown as toggles in Settings (all on unless stated) ----
    /** Keys the Settings toggle rows use. */
    static final String CLOCK = "clock",
            MOTION = "motion",
            AMBIENT = "ambient",
            SOUND = "sound",
            STAGE = "stage",
            GLASS = "glass",
            CALM = "calm";

    /** The top-bar Now Playing chip (default on; see Chrome and NowPlayingChip). */
    static final String NOW_PLAYING_CHIP = "now_playing_chip";

    boolean flag(String key) {
        return sp.getBoolean(key, true);
    }

    void setFlag(String key, boolean on) {
        sp.edit().putBoolean(key, on).apply();
    }

    boolean clock() {
        return flag(CLOCK);
    }

    /**
     * The user's own switch; the system's animation setting is checked separately by the caller.
     */
    boolean motion() {
        return flag(MOTION);
    }

    boolean ambient() {
        return flag(AMBIENT);
    }

    boolean sound() {
        return flag(SOUND);
    }

    boolean stage() {
        return flag(STAGE);
    }

    boolean glass() {
        return flag(GLASS);
    }

    boolean calm() {
        return flag(CALM);
    }

    boolean nowPlayingChip() {
        return flag(NOW_PLAYING_CHIP);
    }

    void setNowPlayingChip(boolean on) {
        setFlag(NOW_PLAYING_CHIP, on);
    }

    /** How strong the frosted glass looks: GLASS_SOFT, GLASS_MEDIUM (the default) or GLASS_DEEP. */
    int glassStrength() {
        int strength = sp.getInt("glass_strength", GLASS_MEDIUM);
        return Math.max(GLASS_SOFT, Math.min(GLASS_DEEP, strength));
    }

    void setGlassStrength(int strength) {
        sp.edit().putInt("glass_strength", strength).apply();
    }

    /** How the Apps tab is ordered: "manual", "az" or "recent" (see AppList). */
    String appsSort() {
        return sp.getString("apps_sort", AppList.MANUAL);
    }

    void setAppsSort(String mode) {
        sp.edit().putString("apps_sort", mode).apply();
    }

    // ---- Performance ----
    static final int PERF_AUTO = 0, PERF_QUALITY = 1, PERF_LIGHT = 2;
    static final String[] PERF_NAMES = {"Auto", "Quality", "Light"};

    /**
     * Auto picks by the TV's memory; Quality never trades looks for speed; Light keeps the
     * wallpaper still.
     */
    int perf() {
        return Math.max(PERF_AUTO, Math.min(PERF_LIGHT, sp.getInt("perf", PERF_AUTO)));
    }

    void setPerf(int profile) {
        sp.edit().putInt("perf", profile).apply();
    }

    // ---- Network (see Net) ----
    boolean offline() {
        return sp.getBoolean("offline", false);
    }

    void setOffline(boolean on) {
        sp.edit().putBoolean("offline", on).apply();
    }

    /** Weather is opt-in: off until the user turns it on. */
    boolean weather() {
        return sp.getBoolean("weather", false);
    }

    void setWeather(boolean on) {
        sp.edit().putBoolean("weather", on).apply();
    }

    int postersMode() {
        return Math.max(
                POSTERS_OFF, Math.min(POSTERS_ANY, sp.getInt("posters", POSTERS_UNMETERED)));
    }

    void setPostersMode(int mode) {
        sp.edit().putInt("posters", mode).apply();
    }

    // ---- Personal ----
    String name() {
        return sp.getString("name", "").trim();
    }

    void setName(String value) {
        sp.edit().putString("name", value.trim()).apply();
    }

    int wallpaper() {
        return sp.getInt("wallpaper", DEFAULT_WALLPAPER);
    }

    void setWallpaper(int index) {
        sp.edit().putInt("wallpaper", index).apply();
    }

    /** Settings, Layout size: "compact", "comfortable" or "cozy" (see Metrics). */
    String layoutSize() {
        return sp.getString("layout_size", "comfortable");
    }

    void setLayoutSize(String size) {
        sp.edit().putString("layout_size", size).apply();
    }

    /** Debug builds: the width of the screen to pretend to be (1920, 3840), 0 for the real one. */
    int previewWidth() {
        return sp.getInt("preview_width", 0);
    }

    void setPreviewWidth(int width) {
        sp.edit().putInt("preview_width", width).apply();
    }

    /** How Home is arranged: {@link HomeStyle#WIDGETS} (the default) or {@link HomeStyle#CONTENT}. */
    String homeStyle() {
        return HomeStyle.normalize(sp.getString("home_style", HomeStyle.WIDGETS));
    }

    void setHomeStyle(String style) {
        sp.edit().putString("home_style", HomeStyle.normalize(style)).apply();
    }

    /** All apps below Home on one page (the default), not on an Apps tab (see AllApps). */
    boolean appsBelow() {
        return sp.getBoolean("apps_below", true);
    }

    void setAppsBelow(boolean below) {
        sp.edit().putBoolean("apps_below", below).apply();
    }

    /** Rows of apps on Widgets first Home: 1 (with the widgets above) or 2 (without them). */
    int homeLayoutRows() {
        return Math.max(1, Math.min(2, sp.getInt("home_layout_rows", 1)));
    }

    void setHomeLayoutRows(int rows) {
        sp.edit().putInt("home_layout_rows", rows).apply();
    }

    // ---- 0.9.1 Look and tile shape (pure enums in LookPreset, TileShape) ----
    /** The look preset: "original" (the default) or "oled" (OLED / Midnight); unknown is original. */
    String look() {
        return LookPreset.normalize(sp.getString("look", LookPreset.ORIGINAL.id));
    }

    void setLook(String look) {
        sp.edit().putString("look", LookPreset.normalize(look)).apply();
    }

    /** The tile-shape preset: "soft", "standard" (the default) or "squircle"; unknown is standard. */
    String tileShape() {
        return TileShape.normalize(sp.getString("tile_shape", TileShape.STANDARD.id));
    }

    void setTileShape(String shape) {
        sp.edit().putString("tile_shape", TileShape.normalize(shape)).apply();
    }

    /** Names under the tiles: "focus" (focused tile only) or "always" (dimmed when unfocused). */
    String namesMode() {
        return sp.getString("names_mode", "focus");
    }

    void setNamesMode(String mode) {
        sp.edit().putString("names_mode", mode).apply();
    }

    /** Status icons beside the clock: "all" (network, VPN, muted) or "alerts" (only a problem). */
    String statusMode() {
        return sp.getString("status_mode", "all");
    }

    void setStatusMode(String mode) {
        sp.edit().putString("status_mode", mode).apply();
    }

    /** When shangOS last crashed (comma-separated times); see CrashGuard. */
    String crashes() {
        return sp.getString("crashes", "");
    }

    /** Written at once, not later: the process is about to die. */
    void setCrashes(String times) {
        sp.edit().putString("crashes", times).commit();
    }

    /** True once "Your photo" has been pushed from a computer (see PhotoStore). */
    boolean hasPhoto() {
        return sp.getBoolean("photo", false);
    }

    void setHasPhoto(boolean value) {
        sp.edit().putBoolean("photo", value).apply();
    }

    /** "auto", "c" or "f". */
    String tempUnit() {
        return sp.getString("temp_unit", "auto");
    }

    void setTempUnit(String unit) {
        sp.edit().putString("temp_unit", unit).apply();
    }

    // ---- Apps ----
    /** Package names in the user's order, comma separated. */
    String order() {
        return sp.getString("order", "");
    }

    Set<String> hidden() {
        return new HashSet<>(sp.getStringSet("hidden", Collections.emptySet()));
    }

    void setOrderAndHidden(String order, Set<String> hidden) {
        sp.edit().putString("order", order).putStringSet("hidden", hidden).apply();
    }

    /** "package:epochMillis" entries, newest first. */
    String recent() {
        return sp.getString("recent", "");
    }

    void setRecent(String value) {
        sp.edit().putString("recent", value).apply();
    }

    // ---- 0.9.0 Personal Home (pure codecs in HomeLayout, Folders, AppNames, HomeRows) ----
    /** Top-level Home order tokens, newline separated (see HomeLayout). */
    String homeLayout() {
        return sp.getString("home_layout", "");
    }

    void setHomeLayout(String value) {
        sp.edit().putString("home_layout", value == null ? "" : value).apply();
    }

    /** Folders saved string (see Folders); empty when there are none. */
    String folders() {
        return sp.getString("folders", "");
    }

    void setFolders(String value) {
        sp.edit().putString("folders", value == null ? "" : value).apply();
    }

    /** Custom app names saved string (see AppNames); empty when there are none. */
    String appNames() {
        return sp.getString("app_names", "");
    }

    void setAppNames(String value) {
        sp.edit().putString("app_names", value == null ? "" : value).apply();
    }

    /**
     * Content first row ids in order (see HomeRows); absent/empty/malformed values normalize to
     * the default {@code continue,apps}.
     */
    String homeRows() {
        return HomeRows.normalize(sp.getString("home_rows", ""));
    }

    void setHomeRows(String value) {
        sp.edit().putString("home_rows", HomeRows.normalize(value)).apply();
    }

    // ---- Home widgets ----
    String widgetOrder() {
        return sp.getString("widget_order", "");
    }

    String widgetOff() {
        return sp.getString("widget_off", "");
    }

    /**
     * {@code order} null leaves the saved order alone (the promo demo must not overwrite the
     * user's).
     */
    void saveWidgets(String order, String off, boolean weather) {
        SharedPreferences.Editor e =
                sp.edit().putString("widget_off", off).putBoolean("weather", weather);
        if (order != null) e.putString("widget_order", order);
        e.apply();
    }

    // ---- Caches and one-time flags ----
    /** The city pinned in Settings (Places), as JSON; empty for Automatic. */
    String placePinned() {
        return sp.getString("place_pinned", "");
    }

    /** Pins a city (or Automatic for ""); the forecast is then fetched again. */
    void setPlacePinned(String json) {
        sp.edit().putString("place_pinned", json).remove("weather_at").apply();
    }

    String weatherJson() {
        return sp.getString("weather_json", "");
    }

    String weatherKey() {
        return sp.getString("weather_key", "");
    }

    long weatherAt() {
        return sp.getLong("weather_at", 0);
    }

    void setWeatherCache(String json, String key, long at) {
        sp.edit()
                .putString("weather_json", json)
                .putString("weather_key", key)
                .putLong("weather_at", at)
                .apply();
    }

    /** The first-run guide has been finished or skipped. */
    boolean setupDone() {
        return sp.getBoolean("setup_done", false);
    }

    void setSetupDone() {
        sp.edit().putBoolean("setup_done", true).remove("setup_step").apply();
    }

    /**
     * The step the first-run guide was on, so leaving it (by mistake, or for a system page) does
     * not restart it.
     */
    int setupStep() {
        return Math.max(0, sp.getInt("setup_step", 0));
    }

    void setSetupStep(int step) {
        sp.edit().putInt("setup_step", step).apply();
    }

    boolean askedListings() {
        return sp.getBoolean("asked_listings", false);
    }

    void setAskedListings() {
        sp.edit().putBoolean("asked_listings", true).apply();
    }

    // ---- Local backup/restore and What's new ----
    /** A copy of every saved value for {@link BackupFormat#collect}. */
    Map<String, Object> backupMap() {
        HashMap<String, Object> out = new HashMap<>();
        Map<String, ?> all = sp.getAll();
        if (all != null) for (Map.Entry<String, ?> e : all.entrySet()) out.put(e.getKey(), e.getValue());
        return out;
    }

    /**
     * Applies validated backup settings in one edit: every whitelisted key is cleared first and
     * those present in {@code values} are written, so the restored whitelisted state is exact;
     * excluded keys are never touched. The schema marker is kept current. Validation happens
     * before any edit is made, so a rejected map leaves the existing settings untouched.
     */
    void restoreSettings(Map<String, Object> values) {
        restoreEditor(values).apply();
    }

    private SharedPreferences.Editor restoreEditor(Map<String, Object> values) {
        if (values == null) throw new IllegalArgumentException("missing settings");
        for (Map.Entry<String, Object> e : values.entrySet()) {
            String key = e.getKey();
            if (key == null) throw new IllegalArgumentException("missing setting key");
            Object value = e.getValue();
            BackupFormat.Kind kind = BackupFormat.kindOf(key);
            if (kind == null) throw new IllegalArgumentException("not a backup setting: " + key);
            boolean ok;
            switch (kind) {
                case BOOLEAN:
                    ok = value instanceof Boolean;
                    break;
                case INTEGER:
                    ok = value instanceof Integer;
                    break;
                case STRING:
                    ok = value instanceof String;
                    break;
                default:
                    ok = value instanceof Set;
                    if (ok)
                        for (Object item : (Set<?>) value)
                            if (!(item instanceof String)) {
                                ok = false;
                                break;
                            }
                    break;
            }
            if (!ok) throw new IllegalArgumentException("wrong type for " + key);
        }
        SharedPreferences.Editor e = sp.edit();
        for (String key : BackupFormat.allowedKeys()) e.remove(key);
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            switch (BackupFormat.kindOf(key)) {
                case BOOLEAN:
                    e.putBoolean(key, (Boolean) value);
                    break;
                case INTEGER:
                    e.putInt(key, (Integer) value);
                    break;
                case STRING:
                    e.putString(key, (String) value);
                    break;
                default:
                    HashSet<String> set = new HashSet<>();
                    for (Object item : (Set<?>) value) set.add((String) item);
                    e.putStringSet(key, set);
                    break;
            }
        }
        e.putInt("v", SCHEMA);
        return e;
    }

    /**
     * Commits restored settings and the transaction id in ONE editor off the main thread; returns
     * {@link SharedPreferences.Editor#commit()} so the caller only deletes its rollback marker
     * after durable success. The transaction key is excluded from backups and never restored.
     */
    boolean commitRestore(Map<String, Object> values, String txnId) {
        if (txnId == null || txnId.isEmpty())
            throw new IllegalArgumentException("missing restore transaction");
        return restoreEditor(values).putString("restore_txn", txnId).commit();
    }

    /**
     * Best-effort restore of the previous whitelisted settings after a failed commit; removes the
     * transaction key. Returns the commit result.
     */
    boolean revertRestore(Map<String, Object> oldValues) {
        return restoreEditor(oldValues).remove("restore_txn").commit();
    }

    /** Transaction id of an in-progress or recovered restore; empty when none. */
    String restoreTransaction() {
        return sp.getString("restore_txn", "");
    }

    /** Clears the transaction id after its marker is gone (obsolete/stale ids are harmless). */
    void clearRestoreTransaction() {
        sp.edit().remove("restore_txn").commit();
    }

    /**
     * The installed version the user last saw release notes for ("" on a fresh install, or on an
     * existing install upgrading from a version before this key existed; {@link #hasPriorState()}
     * tells those apart).
     */
    String lastSeenVersion() {
        return sp.getString("last_seen_version", "");
    }

    void setLastSeenVersion(String version) {
        sp.edit().putString("last_seen_version", version == null ? "" : version).apply();
    }
}
