package dev.madusha.shangos;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * All saved settings, typed, with defaults, {@link #SCHEMA} migrations and backup restore. Only
 * class with SharedPreferences and key names. Schema 4 keeps personalisation under {@code
 * p.<id>.<baseKey>} (see {@link ProfileKeys}); schema 5 moves the saved photo slot from 11 to 16
 * (five calm looks were added before it, see {@link PrefsMigration}). Privacy, network,
 * performance, setup, caches and the shared photo stay global.
 */
final class Prefs {
    /** Bump when a key changes meaning, and add a step to {@link #migrate}. */
    static final int SCHEMA = 5;

    static final int DEFAULT_WALLPAPER = Profiles.DEFAULT_WALLPAPER;

    static final int POSTERS_OFF = 0, POSTERS_UNMETERED = 1, POSTERS_ANY = 2;

    /** The strengths of the frosted glass (Settings, Glass strength); see {@link Frost}. */
    static final int GLASS_SOFT = 0, GLASS_MEDIUM = 1, GLASS_DEEP = 2;

    /** Set on a fresh install so later Prefs in the same launch still know it is fresh. */
    private static final String FRESH_INSTALL = "fresh_install";

    private final SharedPreferences sp;
    private final Words words;
    private final boolean priorState;

    Prefs(Words words, SharedPreferences sp) {
        this.sp = sp;
        this.words = words;
        this.priorState = detectPriorState(sp);
        migrate(sp, words);
    }

    boolean hasPriorState() { return priorState; }

    private static boolean detectPriorState(SharedPreferences sp) {
        Map<String, ?> all = sp.getAll();
        if (all == null || all.isEmpty()) {
            sp.edit().putBoolean(FRESH_INSTALL, true).apply();
            return false;
        }
        return !all.containsKey(FRESH_INSTALL);
    }

    static Prefs of(Context context, Words words) {
        return new Prefs(words, context.getSharedPreferences("shangos", Context.MODE_PRIVATE));
    }

    /**
     * Reads the saved language tag without constructing or migrating Prefs (for attachBaseContext).
     */
    static String readLanguage(Context context) {
        if (context == null) return "";
        return LocaleChoice.normalizeTag(
                context.getSharedPreferences("shangos", Context.MODE_PRIVATE)
                        .getString("language", ""),
                Flavor.DEBUG);
    }

    /** Brings older data up to {@link #SCHEMA}; newer data (a downgrade) is left alone. */
    static void migrate(SharedPreferences sp, Words words) {
        int version = sp.getInt("v", 0);
        if (version >= SCHEMA) return;
        PrefsMigration.Plan plan = PrefsMigration.plan(words, version, sp.getAll());
        SharedPreferences.Editor e = sp.edit();
        for (String key : plan.removes) e.remove(key);
        for (Map.Entry<String, Object> entry : plan.puts.entrySet())
            putTyped(e, entry.getKey(), entry.getValue());
        e.apply();
    }

    private static void putTyped(SharedPreferences.Editor e, String key, Object value) {
        if (value instanceof Boolean) e.putBoolean(key, (Boolean) value);
        else if (value instanceof Integer) e.putInt(key, (Integer) value);
        else if (value instanceof String) e.putString(key, (String) value);
        else if (value instanceof Set) {
            HashSet<String> copy = new HashSet<>();
            for (Object item : (Set<?>) value) copy.add((String) item);
            e.putStringSet(key, copy);
        }
    }

    // ---- Switches shown as toggles in Settings (all on unless stated) ----
    static final String CLOCK = "clock",
            MOTION = "motion",
            AMBIENT = "ambient",
            SOUND = "sound",
            STAGE = "stage",
            GLASS = "glass",
            CALM = "calm";

    /** The top-bar Now Playing chip (default on; see Chrome and NowPlayingChip). */
    static final String NOW_PLAYING_CHIP = "now_playing_chip";

    /** The storage key for a base setting in the current active profile namespace. */
    private String pkey(String base) {
        return ProfileKeys.isPersonalKey(base) ? ProfileKeys.key(activeProfile(), base) : base;
    }

    /** Accessibility/comfort, not personalisation: shared by every profile. Details is off. */
    static final String HIGH_CONTRAST = "high_contrast", TEXT_SIZE = "text_size",
            SCREENSAVER_DETAILS = "screensaver_details";

    boolean flag(String key) {
        return flag(key, true);
    }

    /** A switch whose default is {@code def}; High contrast is off until the user turns it on. */
    boolean flag(String key, boolean def) {
        return sp.getBoolean(pkey(key), def);
    }

    void setFlag(String key, boolean on) {
        sp.edit().putBoolean(pkey(key), on).apply();
    }

    String textSize() {
        return sp.getString(TEXT_SIZE, Metrics.TEXT_NORMAL);
    }

    void setTextSize(String size) {
        sp.edit().putString(TEXT_SIZE, size).apply();
    }

    boolean clock() { return flag(CLOCK); }
    boolean motion() { return flag(MOTION); }
    boolean ambient() { return flag(AMBIENT); }
    boolean sound() { return flag(SOUND); }
    boolean stage() { return flag(STAGE); }
    boolean glass() { return flag(GLASS); }
    boolean calm() { return flag(CALM); }
    boolean nowPlayingChip() { return flag(NOW_PLAYING_CHIP); }
    void setNowPlayingChip(boolean on) { setFlag(NOW_PLAYING_CHIP, on); }

    int glassStrength() {
        int strength = sp.getInt(pkey("glass_strength"), GLASS_MEDIUM);
        return Math.max(GLASS_SOFT, Math.min(GLASS_DEEP, strength));
    }

    void setGlassStrength(int strength) {
        sp.edit().putInt(pkey("glass_strength"), strength).apply();
    }

    /** How the Apps tab is ordered: "manual", "az" or "recent" (see AppList). */
    String appsSort() {
        return sp.getString(pkey("apps_sort"), AppList.MANUAL);
    }

    void setAppsSort(String mode) {
        sp.edit().putString(pkey("apps_sort"), mode).apply();
    }

    // ---- Performance ----
    static final int PERF_AUTO = 0, PERF_QUALITY = 1, PERF_LIGHT = 2;
    /** String-resource names for the performance choices, in the order PERF_AUTO..PERF_LIGHT. */
    static final String[] PERF_KEYS = {"performance_auto", "performance_quality", "performance_light"};

    static String[] perfNames(Words words) {
        String[] out = new String[PERF_KEYS.length];
        for (int i = 0; i < out.length; i++) out[i] = words.stringName(PERF_KEYS[i]);
        return out;
    }

    int perf() {
        return Math.max(PERF_AUTO, Math.min(PERF_LIGHT, sp.getInt("perf", PERF_AUTO)));
    }

    void setPerf(int profile) { sp.edit().putInt("perf", profile).apply(); }

    // ---- Network (see Net) ----
    boolean offline() {
        return sp.getBoolean("offline", false);
    }

    void setOffline(boolean on) { sp.edit().putBoolean("offline", on).apply(); }

    /** Weather is opt-in: off until the user turns it on. */
    boolean weather() {
        return sp.getBoolean("weather", false);
    }

    void setWeather(boolean on) { sp.edit().putBoolean("weather", on).apply(); }

    /** Opt-in update check: off until the user chooses Check now (global). */
    boolean updateCheck() { return sp.getBoolean("update_check", false); }

    void setUpdateCheck(boolean on) { sp.edit().putBoolean("update_check", on).apply(); }

    int postersMode() {
        return Math.max(
                POSTERS_OFF, Math.min(POSTERS_ANY, sp.getInt(pkey("posters"), POSTERS_UNMETERED)));
    }

    void setPostersMode(int mode) {
        sp.edit().putInt(pkey("posters"), mode).apply();
    }
    /** Local network activity receipt (global, not backed up; see NetReceipt). */
    String netReceipt() {
        return sp.getString("net_receipt", "");
    }

    synchronized void recordNetReceipt(
            String host, NetReceipt.Kind kind, NetReceipt.Outcome outcome, long time) {
        String value = NetReceipt.record(netReceipt(), host, kind, outcome, time);
        sp.edit().putString("net_receipt", value).apply();
    }

    synchronized void clearNetReceipt() { sp.edit().remove("net_receipt").apply(); }

    // ---- Personal ----
    String name() { return sp.getString(pkey("name"), "").trim(); }

    void setName(String value) { sp.edit().putString(pkey("name"), value.trim()).apply(); }

    int wallpaper() { return sp.getInt(pkey("wallpaper"), DEFAULT_WALLPAPER); }

    void setWallpaper(int index) { sp.edit().putInt(pkey("wallpaper"), index).apply(); }

    /** Settings, Layout size: "compact", "comfortable" or "cozy" (see Metrics). */
    String layoutSize() { return sp.getString(pkey("layout_size"), "comfortable"); }

    void setLayoutSize(String size) { sp.edit().putString(pkey("layout_size"), size).apply(); }

    int previewWidth() { return sp.getInt("preview_width", 0); }

    void setPreviewWidth(int width) { sp.edit().putInt("preview_width", width).apply(); }

    /**
     * How Home is arranged: {@link HomeStyle#WIDGETS} (the default) or {@link HomeStyle#CONTENT}.
     */
    String homeStyle() {
        return HomeStyle.normalize(sp.getString(pkey("home_style"), HomeStyle.WIDGETS));
    }

    void setHomeStyle(String style) {
        sp.edit().putString(pkey("home_style"), HomeStyle.normalize(style)).apply();
    }

    /** All apps below Home on one page (the default), not on an Apps tab (see AllApps). */
    boolean appsBelow() { return sp.getBoolean(pkey("apps_below"), true); }

    void setAppsBelow(boolean below) { sp.edit().putBoolean(pkey("apps_below"), below).apply(); }

    /** Rows of apps on Widgets first Home: 1 (with the widgets above) or 2 (without them). */
    int homeLayoutRows() {
        return Math.max(1, Math.min(2, sp.getInt(pkey("home_layout_rows"), 1)));
    }

    void setHomeLayoutRows(int rows) {
        sp.edit().putInt(pkey("home_layout_rows"), rows).apply();
    }

    // ---- 0.9.1 Look and tile shape (pure enums in LookPreset, TileShape) ----
    String look() {
        return LookPreset.normalize(sp.getString(pkey("look"), LookPreset.ORIGINAL.id));
    }

    void setLook(String look) {
        sp.edit().putString(pkey("look"), LookPreset.normalize(look)).apply();
    }

    String tileShape() {
        return TileShape.normalize(sp.getString(pkey("tile_shape"), TileShape.STANDARD.id));
    }

    void setTileShape(String shape) { setProfileString("tile_shape", TileShape.normalize(shape)); }
    String iconPack() { return sp.getString(pkey("icon_pack"), ""); }
    void setIconPack(String p) { setProfileString("icon_pack", Profiles.validPkg(p) ? p : ""); }

    private void setProfileString(String key, String value) {
        sp.edit().putString(pkey(key), value).apply();
    }

    /**
     * UI language tag: "" system default, a shipped tag ("en", "si", "ta", "es", "de", "fr",
     * "pt-BR", "id"), or a debug-only pseudo tag; see {@link LocaleChoice}.
     */
    String language() {
        return LocaleChoice.normalizeTag(sp.getString("language", ""), Flavor.DEBUG);
    }

    void setLanguage(String tag) {
        sp.edit().putString("language", LocaleChoice.normalizeTag(tag, Flavor.DEBUG)).apply();
    }

    /** Names under the tiles: "focus" (focused tile only) or "always" (dimmed when unfocused). */
    String namesMode() { return sp.getString("names_mode", "focus"); }

    void setNamesMode(String mode) { sp.edit().putString("names_mode", mode).apply(); }

    /** Status icons beside the clock: "all" (network, VPN, muted) or "alerts" (only a problem). */
    String statusMode() { return sp.getString("status_mode", "all"); }

    void setStatusMode(String mode) { sp.edit().putString("status_mode", mode).apply(); }

    /** When shangOS last crashed (comma-separated times); see CrashGuard. */
    String crashes() {
        return sp.getString("crashes", "");
    }

    /** Written at once, not later: the process is about to die. */
    void setCrashes(String times) {
        sp.edit().putString("crashes", times).commit();
    }

    /** True once the shared "Your photo" has been pushed from a computer (see PhotoStore). */
    boolean hasPhoto() { return sp.getBoolean("photo", false); }

    void setHasPhoto(boolean value) { sp.edit().putBoolean("photo", value).apply(); }

    /** "auto", "c" or "f". */
    String tempUnit() {
        return sp.getString("temp_unit", "auto");
    }

    void setTempUnit(String unit) {
        sp.edit().putString("temp_unit", unit).apply();
    }

    // ---- Apps ----
    String order() {
        return sp.getString(pkey("order"), "");
    }

    Set<String> hidden() {
        return new HashSet<>(sp.getStringSet(pkey("hidden"), Collections.emptySet()));
    }

    void setOrderAndHidden(String order, Set<String> hidden) {
        sp.edit().putString(pkey("order"), order).putStringSet(pkey("hidden"), hidden).apply();
    }

    String recent() {
        return sp.getString("recent", "");
    }

    void setRecent(String value) {
        sp.edit().putString("recent", value).apply();
    }

    // ---- 0.9.0 Personal Home ----
    String homeLayout() {
        return sp.getString(pkey("home_layout"), "");
    }

    void setHomeLayout(String value) {
        sp.edit().putString(pkey("home_layout"), value == null ? "" : value).apply();
    }

    String folders() {
        return sp.getString(pkey("folders"), "");
    }

    void setFolders(String value) {
        sp.edit().putString(pkey("folders"), value == null ? "" : value).apply();
    }

    String appNames() {
        return sp.getString(pkey("app_names"), "");
    }

    void setAppNames(String value) {
        sp.edit().putString(pkey("app_names"), value == null ? "" : value).apply();
    }

    String homeRows() {
        return HomeRows.normalize(sp.getString(pkey("home_rows"), ""));
    }

    void setHomeRows(String value) {
        sp.edit().putString(pkey("home_rows"), HomeRows.normalize(value)).apply();
    }

    // ---- Home widgets ----
    String widgetOrder() { return sp.getString(pkey("widget_order"), ""); }
    String widgetOff() { return sp.getString(pkey("widget_off"), ""); }
    String widgetSizes() { return sp.getString(pkey("widget_sizes"), ""); }
    void setWidgetSizes(String sizes) { sp.edit().putString(pkey("widget_sizes"), sizes).apply(); }

    /**
     * {@code order} null leaves the saved order alone (the promo demo must not overwrite the
     * user's).
     */
    void saveWidgets(String order, String off, boolean weather) {
        SharedPreferences.Editor e =
                sp.edit().putString(pkey("widget_off"), off).putBoolean("weather", weather);
        if (order != null) e.putString(pkey("widget_order"), order);
        e.apply();
    }

    // ---- Caches and one-time flags ----
    String placePinned() {
        return sp.getString("place_pinned", "");
    }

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

    boolean setupDone() {
        return sp.getBoolean("setup_done", false);
    }

    void setSetupDone() {
        sp.edit().putBoolean("setup_done", true).remove("setup_step").apply();
    }

    /** False on a fresh install: a stored 0 means Welcome, past the language step. */
    boolean setupStarted() { return sp.contains("setup_step"); }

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

    // ---- Profiles (schema 4; pure model/codec in Profiles) ----
    List<Profiles.Profile> profiles() {
        String saved = sp.getString(ProfileKeys.PROFILES, "");
        List<Profiles.Profile> hydrated =
                ProfileKeys.hydrate(sp.getAll(), Profiles.parse(words, saved), words);
        String encoded = Profiles.encode(words, hydrated);
        if (!encoded.equals(saved)) sp.edit().putString(ProfileKeys.PROFILES, encoded).apply();
        return hydrated;
    }

    void saveProfiles(List<Profiles.Profile> profiles) {
        boolean deliberate = Profiles.isValid(profiles);
        String encoded = Profiles.encode(words, profiles);
        SharedPreferences.Editor e = sp.edit().putString(ProfileKeys.PROFILES, encoded);
        if (deliberate) {
            List<Profiles.Profile> next = Profiles.parse(words, encoded);
            List<Profiles.Profile> old =
                    Profiles.parse(words, sp.getString(ProfileKeys.PROFILES, ""));
            for (Profiles.Profile p : old)
                if (p != null && Profiles.find(next, p.id) == null) {
                    removeProfileKeys(e, p.id);
                    if (p.id.equals(sp.getString(ProfileKeys.ACTIVE_PROFILE, "")))
                        e.putString(ProfileKeys.ACTIVE_PROFILE, Profiles.activeFallback(next));
                }
        }
        e.apply();
    }

    private void removeProfileKeys(SharedPreferences.Editor e, String id) {
        String prefix = ProfileKeys.prefix(id);
        Map<String, ?> all = sp.getAll();
        if (all != null && prefix != null)
            for (String key : all.keySet()) if (key.startsWith(prefix)) e.remove(key);
    }

    /** The active profile id; missing/invalid ids fall back to "me" or another adult. */
    String activeProfile() {
        List<Profiles.Profile> list =
                Profiles.parse(words, sp.getString(ProfileKeys.PROFILES, ""));
        return Profiles.activeId(list, sp.getString(ProfileKeys.ACTIVE_PROFILE, ""));
    }

    void setActiveProfile(String id) {
        if (!Profiles.validId(id) || Profiles.find(profiles(), id) == null) return;
        sp.edit().putString(ProfileKeys.ACTIVE_PROFILE, id).apply();
    }

    Profiles.Profile currentProfile() {
        List<Profiles.Profile> list = profiles();
        Profiles.Profile found = Profiles.find(list, activeProfile());
        return found == null ? Profiles.defaultProfile(words) : found;
    }

    boolean createProfile(Profiles.Profile profile) {
        List<Profiles.Profile> list = profiles();
        if (profile == null
                || !Profiles.validId(profile.id)
                || Profiles.find(list, profile.id) != null
                || list.size() >= Profiles.MAX_PROFILES) return false;
        List<Profiles.Profile> next = Profiles.add(words, list, profile);
        if (next.size() == list.size()) return false;
        SharedPreferences.Editor e =
                sp.edit().putString(ProfileKeys.PROFILES, Profiles.encode(words, next));
        writeProfile(e, profile);
        e.apply();
        return true;
    }

    private static void writeProfile(SharedPreferences.Editor e, Profiles.Profile profile) {
        String[] bases = {
            "order", "hidden", "folders", "home_style", "layout_size", "wallpaper", "name"
        };
        Object[] values = {
            profile.order,
            profile.hidden,
            profile.folders,
            profile.homeStyle,
            profile.layoutSize,
            profile.wallpaper,
            profile.greeting
        };
        for (int i = 0; i < bases.length; i++)
            putTyped(e, ProfileKeys.key(profile.id, bases[i]), values[i]);
    }

    boolean updateProfile(Profiles.Profile updated) {
        List<Profiles.Profile> next = Profiles.update(words, profiles(), updated);
        if (updated == null || !updated.equals(Profiles.find(next, updated.id))) return false;
        SharedPreferences.Editor e =
                sp.edit().putString(ProfileKeys.PROFILES, Profiles.encode(words, next));
        writeProfile(e, updated);
        e.apply();
        return true;
    }

    boolean deleteProfile(String id) {
        List<Profiles.Profile> list = profiles();
        Profiles.Profile target = Profiles.find(list, id);
        if (target == null) return false;
        if (target.kind == Profiles.Kind.ADULT && Profiles.adultCount(list) <= 1) return false;
        List<Profiles.Profile> next = Profiles.delete(words, list, id);
        if (next.size() == list.size()) return false;
        SharedPreferences.Editor e =
                sp.edit().putString(ProfileKeys.PROFILES, Profiles.encode(words, next));
        removeProfileKeys(e, id);
        if (id.equals(sp.getString(ProfileKeys.ACTIVE_PROFILE, "")))
            e.putString(ProfileKeys.ACTIVE_PROFILE, Profiles.activeFallback(next));
        e.apply();
        return true;
    }

    Set<String> kidAllowed() {
        return kidAllowed(activeProfile());
    }

    Set<String> kidAllowed(String id) {
        if (!Profiles.validId(id)) return new HashSet<>();
        return new HashSet<>(
                sp.getStringSet(
                        ProfileKeys.key(id, ProfileKeys.KID_ALLOWED), Collections.emptySet()));
    }

    void setKidAllowed(Set<String> packages) {
        setKidAllowed(activeProfile(), packages);
    }

    void setKidAllowed(String id, Set<String> packages) {
        setProfileSet(id, ProfileKeys.KID_ALLOWED, packages);
    }

    private void setProfileSet(String id, String base, Set<String> packages) {
        if (!Profiles.validId(id)) return;
        sp.edit()
                .putStringSet(ProfileKeys.key(id, base), Profiles.cleanPackages(packages))
                .apply();
    }

    Set<String> lockedApps() {
        return lockedApps(activeProfile());
    }

    Set<String> lockedApps(String id) {
        if (!Profiles.validId(id)) return new HashSet<>();
        return new HashSet<>(
                sp.getStringSet(ProfileKeys.key(id, ProfileKeys.LOCKED), Collections.emptySet()));
    }

    void setLockedApps(Set<String> packages) {
        setLockedApps(activeProfile(), packages);
    }

    void setLockedApps(String id, Set<String> packages) {
        setProfileSet(id, ProfileKeys.LOCKED, packages);
    }

    String pinHash() {
        return pinHash(activeProfile());
    }

    String pinHash(String id) {
        if (!Profiles.validId(id)) return "";
        return sp.getString(ProfileKeys.key(id, ProfileKeys.PIN_HASH), "");
    }

    void setPinHash(String hash) {
        setPinHash(activeProfile(), hash);
    }

    void setPinHash(String id, String hash) {
        if (!Profiles.validId(id)) return;
        String key = ProfileKeys.key(id, ProfileKeys.PIN_HASH);
        if (hash == null || hash.isEmpty()) sp.edit().remove(key).apply();
        else sp.edit().putString(key, hash).apply();
    }

    // ---- 1.0 Kid time limits (per profile; the string is decoded at the boundary by KidLimits) ----
    String kidLimits() { return kidLimits(activeProfile()); }

    String kidLimits(String id) {
        return Profiles.validId(id)
                ? sp.getString(ProfileKeys.key(id, "kid_limits"), "")
                : "";
    }

    void setKidLimits(String v) { setKidLimits(activeProfile(), v); }

    void setKidLimits(String id, String v) {
        if (Profiles.validId(id))
            sp.edit().putString(ProfileKeys.key(id, "kid_limits"), v == null ? "" : v).apply();
    }

    // ---- Local backup/restore and What's new ----
    Map<String, Object> backupMap() {
        profiles();
        HashMap<String, Object> out = new HashMap<>();
        Map<String, ?> all = sp.getAll();
        if (all != null)
            for (Map.Entry<String, ?> e : all.entrySet()) out.put(e.getKey(), e.getValue());
        return out;
    }

    void restoreSettings(Map<String, Object> values) { restoreEditor(values, SCHEMA).apply(); }

    private SharedPreferences.Editor restoreEditor(Map<String, Object> values, int schema) {
        Map<String, Object> normalized = RestoreSettings.once(words, values, schema);
        SharedPreferences.Editor e = sp.edit();
        Map<String, ?> all = sp.getAll();
        if (all != null)
            for (String existing : all.keySet())
                if (BackupFormat.kindOf(existing) != null) e.remove(existing);
        for (String key : BackupFormat.allowedKeys()) e.remove(key);
        for (Map.Entry<String, Object> entry : normalized.entrySet())
            putTyped(e, entry.getKey(), entry.getValue());
        e.putInt("v", SCHEMA);
        return e;
    }

    boolean commitRestore(Map<String, Object> values, String txnId, int schema) {
        if (txnId == null || txnId.isEmpty())
            throw new IllegalArgumentException("missing restore transaction");
        return restoreEditor(values, schema).putString("restore_txn", txnId).commit();
    }

    boolean revertRestore(Map<String, Object> oldValues) {
        return restoreEditor(oldValues, SCHEMA).remove("restore_txn").commit();
    }

    String restoreTransaction() {
        return sp.getString("restore_txn", "");
    }

    void clearRestoreTransaction() {
        sp.edit().remove("restore_txn").commit();
    }

    String lastSeenVersion() {
        return sp.getString("last_seen_version", "");
    }

    void setLastSeenVersion(String version) {
        sp.edit().putString("last_seen_version", version == null ? "" : version).apply();
    }
}
