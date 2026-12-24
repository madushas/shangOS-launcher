package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.*;

public class PrefsTest {
    private static final Words W = TestStrings.words();
    @Test
    public void freshInstallDefaults() {
        Prefs p = new Prefs(W, new FakePrefs());
        assertTrue(p.clock() && p.motion() && p.ambient() && p.sound());
        assertFalse("weather is opt-in", p.weather());
        assertFalse(p.offline());
        assertEquals(Prefs.POSTERS_UNMETERED, p.postersMode());
        assertEquals(Prefs.DEFAULT_WALLPAPER, p.wallpaper());
        assertEquals("auto", p.tempUnit());
        assertEquals("", p.name());
        assertTrue(p.hidden().isEmpty());
        assertFalse(p.askedListings());
        assertEquals("", p.homeLayout());
        assertEquals("", p.folders());
        assertEquals("", p.appNames());
        assertEquals("continue,apps", p.homeRows());
        assertTrue(p.nowPlayingChip());
        assertEquals(1, p.homeLayoutRows());
        assertEquals("original", p.look());
        assertEquals("standard", p.tileShape());
        assertEquals("", p.iconPack());
        assertEquals("", p.language());
    }

    @Test
    public void lookAndTileShapeRoundTripAndUnknownValuesFallBackSafely() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        p.setLook("oled");
        p.setTileShape("squircle");
        p.setIconPack("com.example.pack");
        assertEquals("oled", p.look());
        assertEquals("squircle", p.tileShape());
        assertEquals("com.example.pack", p.iconPack());
        p.setIconPack("../bad pack");
        assertEquals("", p.iconPack());
        p.setLook("nonsense");
        p.setTileShape("nonsense");
        assertEquals("original", p.look());
        assertEquals("standard", p.tileShape());
        f.data.put("look", "midnight");
        f.data.put("tile_shape", "round");
        assertEquals("original", p.look());
        assertEquals("standard", p.tileShape());
        Map<String, Object> restored = new HashMap<>();
        restored.put("look", "unknown-look");
        restored.put("tile_shape", "unknown-shape");
        p.restoreSettings(restored);
        assertEquals("original", p.look());
        assertEquals("standard", p.tileShape());
    }

    @Test
    public void glassStrengthDefaultsToMediumAndIsClamped() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        assertEquals(Prefs.GLASS_MEDIUM, p.glassStrength());
        p.setGlassStrength(Prefs.GLASS_DEEP);
        assertEquals(Prefs.GLASS_DEEP, p.glassStrength());
        f.data.put("p.me.glass_strength", 42);
        assertEquals(Prefs.GLASS_DEEP, p.glassStrength());
        f.data.put("p.me.glass_strength", -3);
        assertEquals(Prefs.GLASS_SOFT, p.glassStrength());
    }

    @Test
    public void postersModeIsClamped() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        f.data.put("p.me.posters", 99);
        assertEquals(Prefs.POSTERS_ANY, p.postersMode());
        f.data.put("p.me.posters", -5);
        assertEquals(Prefs.POSTERS_OFF, p.postersMode());
    }

    @Test
    public void migrationDropsUpstreamKeysOnceAndStampsTheSchema() {
        FakePrefs f = new FakePrefs();
        f.data.put("silver_default", true);
        f.data.put("scene_app_packages", "x");
        f.data.put("name", "Sam");
        new Prefs(W, f);
        assertFalse(f.contains("silver_default"));
        assertFalse(f.contains("scene_app_packages"));
        assertEquals("user data untouched", "Sam", f.getString("p.me.name", ""));
        assertFalse(f.contains("name"));
        assertEquals(Prefs.SCHEMA, f.getInt("v", 0));
        assertEquals("me", f.getString("active_profile", ""));
        assertEquals("Me", new Prefs(W, f).profiles().get(0).name);
    }

    @Test
    public void schemaTwoMovesTheOldPhotoSlotAndDropsOutOfRangeChoices() {
        FakePrefs withPhoto = new FakePrefs();
        withPhoto.data.put("v", 1);
        withPhoto.data.put("wallpaper", 8);
        withPhoto.data.put("photo", true);
        // The v1 photo slot 8 became 11 in schema 2, and schema 5 moved it to 16.
        assertEquals(16, new Prefs(W, withPhoto).wallpaper());

        FakePrefs outOfRange = new FakePrefs();
        outOfRange.data.put("v", 1);
        outOfRange.data.put("wallpaper", 12);
        assertEquals("an out-of-range v1 choice falls back to Aurora", 0, new Prefs(W, outOfRange).wallpaper());

        FakePrefs ordinary = new FakePrefs();
        ordinary.data.put("v", 1);
        ordinary.data.put("wallpaper", 3);
        assertEquals("a normal choice is kept", 3, new Prefs(W, ordinary).wallpaper());
    }

    @Test
    public void schemaFiveMovesTheSavedPhotoIndexAndKeepsOtherChoices() {
        FakePrefs photo = new FakePrefs();
        photo.data.put("v", 4);
        photo.data.put("p.me.wallpaper", 11);
        photo.data.put("photo", true);
        assertEquals(16, new Prefs(W, photo).wallpaper());
        assertEquals(16, photo.getInt("p.me.wallpaper", -1));

        FakePrefs kidPhoto = new FakePrefs();
        kidPhoto.data.put("v", 4);
        kidPhoto.data.put("p.me.wallpaper", 11);
        kidPhoto.data.put("p.kid.wallpaper", 11);
        new Prefs(W, kidPhoto);
        assertEquals("every profile namespace moves", 16, kidPhoto.getInt("p.kid.wallpaper", -1));

        FakePrefs scenic = new FakePrefs();
        scenic.data.put("v", 4);
        scenic.data.put("p.me.wallpaper", 7);
        assertEquals("other saved looks keep their meaning", 7, new Prefs(W, scenic).wallpaper());
        assertEquals(7, scenic.getInt("p.me.wallpaper", -1));
    }

    @Test
    public void defaultAndNewProfilesKeepTheDefaultWallpaperWhenRenamedOrCreated() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        assertEquals(Prefs.DEFAULT_WALLPAPER, p.wallpaper());
        assertEquals(p.wallpaper(), p.currentProfile().wallpaper);
        assertTrue(p.updateProfile(p.currentProfile().withName("Renamed")));
        assertEquals(
                "renaming must not write the old Aurora default",
                Prefs.DEFAULT_WALLPAPER,
                p.wallpaper());
        assertEquals(p.wallpaper(), p.currentProfile().wallpaper);
        assertTrue(p.createProfile(new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID)));
        p.setActiveProfile("kid");
        assertEquals("a new profile starts on the default", Prefs.DEFAULT_WALLPAPER, p.wallpaper());
        assertEquals(p.wallpaper(), p.currentProfile().wallpaper);
    }

    @Test
    public void aNewerSchemaIsNotDowngraded() {
        FakePrefs f = new FakePrefs();
        f.data.put("v", Prefs.SCHEMA + 5);
        f.data.put("silver_default", true);
        new Prefs(W, f);
        assertEquals(Prefs.SCHEMA + 5, f.getInt("v", 0));
        assertTrue("later versions' data is left alone", f.contains("silver_default"));
    }

    @Test
    public void roundTrips() {
        Prefs p = new Prefs(W, new FakePrefs());
        p.setName("  Alex ");
        assertEquals("Alex", p.name());
        p.setFlag(Prefs.MOTION, false);
        assertFalse(p.motion());
        assertTrue(p.clock());
        p.setWeather(true);
        p.setOffline(true);
        assertTrue(p.weather() && p.offline());
        p.setOrderAndHidden("a,b", new HashSet<>(Arrays.asList("c")));
        assertEquals("a,b", p.order());
        assertEquals(Collections.singleton("c"), p.hidden());
        p.setWeatherCache("{}", "1.00,2.00C", 42L);
        assertEquals("{}", p.weatherJson());
        assertEquals("1.00,2.00C", p.weatherKey());
        assertEquals(42L, p.weatherAt());
    }

    @Test
    public void hiddenIsACopy() {
        Prefs p = new Prefs(W, new FakePrefs());
        p.setOrderAndHidden("", new HashSet<>(Arrays.asList("x")));
        Set<String> h = p.hidden();
        h.add("y");
        assertEquals(1, p.hidden().size());
    }

    @Test
    public void saveWidgetsKeepsTheOrderWhenNull() {
        Prefs p = new Prefs(W, new FakePrefs());
        p.saveWidgets("weather,upnext", "music", true);
        assertEquals("weather,upnext", p.widgetOrder());
        p.saveWidgets(null, "", false);
        assertEquals("order untouched", "weather,upnext", p.widgetOrder());
        assertFalse(p.weather());
    }

    @Test
    public void setupGuideRemembersItsStepUntilFinished() {
        Prefs p = new Prefs(W, new FakePrefs());
        assertEquals("fresh install starts at the first step", 0, p.setupStep());
        p.setSetupStep(2);
        assertEquals(2, p.setupStep());
        assertFalse(p.setupDone());
        p.setSetupDone();
        assertTrue(p.setupDone());
        assertEquals("finishing clears the saved step", 0, p.setupStep());
    }

    @Test
    public void setupStepCannotBeNegative() {
        FakePrefs f = new FakePrefs();
        f.data.put("setup_step", -4);
        assertEquals(0, new Prefs(W, f).setupStep());
    }

    @Test
    public void allAppsAreBelowHomeUntilTheUserWantsAnAppsTab() {
        Prefs prefs = new Prefs(W, new FakePrefs());
        assertEquals(true, prefs.appsBelow());
        prefs.setAppsBelow(false);
        assertEquals(false, prefs.appsBelow());
        assertEquals(1, prefs.homeLayoutRows());
    }

    @Test
    public void schemaThreeAccessorsRoundTrip() {
        Prefs p = new Prefs(W, new FakePrefs());
        p.setHomeLayout("a:one\nf:fun");
        assertEquals("a:one\nf:fun", p.homeLayout());
        p.setFolders("fun|Fun|one,two");
        assertEquals("fun|Fun|one,two", p.folders());
        p.setAppNames("one|One");
        assertEquals("one|One", p.appNames());
        p.setHomeRows("recENT,apps");
        assertEquals("recent,apps", p.homeRows());
        p.setHomeLayout(null);
        p.setFolders(null);
        p.setAppNames(null);
        assertEquals("", p.homeLayout());
        assertEquals("", p.folders());
        assertEquals("", p.appNames());
        assertTrue(p.flag(Prefs.NOW_PLAYING_CHIP));
        p.setNowPlayingChip(false);
        assertFalse(p.nowPlayingChip());
        assertFalse(p.flag(Prefs.NOW_PLAYING_CHIP));
        p.setHomeRows("bogus");
        assertEquals("apps", p.homeRows());
    }

    @Test
    public void schemaThreeMigrationSeedsLayoutKeepsOrderHiddenAndFolders() {
        FakePrefs f = new FakePrefs();
        f.data.put("v", 2);
        f.data.put("order", "a,h,x,b");
        f.data.put("hidden", new HashSet<>(Arrays.asList("h")));
        String folders =
                Folders.serialize(
                        Collections.singletonList(
                                new Folders.Folder("f", "F", Arrays.asList("x"))));
        f.data.put("folders", folders);
        new Prefs(W, f);
        assertEquals(Prefs.SCHEMA, f.getInt("v", 0));
        assertEquals("a:a\nf:f\na:b", f.getString("p.me.home_layout", ""));
        assertEquals("order untouched", "a,h,x,b", f.getString("p.me.order", ""));
        assertEquals(
                Collections.singleton("h"), f.getStringSet("p.me.hidden", Collections.emptySet()));
        assertEquals("folders untouched", folders, f.getString("p.me.folders", ""));
        assertFalse(f.contains("home_layout"));
        assertFalse(f.contains("order"));
    }

    @Test
    public void schemaThreeMigrationLeavesAnExistingLayoutAndHandlesNoOrder() {
        FakePrefs existing = new FakePrefs();
        existing.data.put("v", 2);
        existing.data.put("order", "a");
        existing.data.put("home_layout", "f:saved");
        new Prefs(W, existing);
        assertEquals("f:saved", existing.getString("p.me.home_layout", ""));

        FakePrefs noOrder = new FakePrefs();
        noOrder.data.put("v", 2);
        new Prefs(W, noOrder);
        assertEquals(Prefs.SCHEMA, noOrder.getInt("v", 0));
        assertEquals("", noOrder.getString("p.me.home_layout", ""));
        assertEquals("continue,apps", new Prefs(W, noOrder).homeRows());

        FakePrefs emptyOrder = new FakePrefs();
        emptyOrder.data.put("v", 2);
        emptyOrder.data.put("order", "");
        new Prefs(W, emptyOrder);
        assertEquals("", emptyOrder.getString("p.me.home_layout", ""));
        assertEquals(Prefs.SCHEMA, emptyOrder.getInt("v", 0));

        FakePrefs badFolders = new FakePrefs();
        badFolders.data.put("v", 2);
        badFolders.data.put("order", "a,z,,b");
        badFolders.data.put("folders", "bad%ZZ|Bad|x\nok|Good|z");
        new Prefs(W, badFolders);
        assertEquals("a:a\nf:ok\na:b", badFolders.getString("p.me.home_layout", ""));
    }

    @Test
    public void schemaThreeMigratesTheLegacyIntegerHomeRowsSetting() {
        FakePrefs f = new FakePrefs();
        f.data.put("v", 2);
        f.data.put("home_rows", 2);
        new Prefs(W, f);
        assertEquals(Prefs.SCHEMA, f.getInt("v", 0));
        assertFalse(f.contains("home_rows"));
        assertEquals(2, f.getInt("p.me.home_layout_rows", 0));
        Prefs p = new Prefs(W, f);
        assertEquals("new default rows string", "continue,apps", p.homeRows());
        assertEquals(2, p.homeLayoutRows());

        FakePrefs clamp = new FakePrefs();
        clamp.data.put("v", 2);
        clamp.data.put("home_rows", 9);
        assertEquals(2, new Prefs(W, clamp).homeLayoutRows());

        FakePrefs untouched = new FakePrefs();
        untouched.data.put("v", 2);
        untouched.data.put("home_rows", "recent,apps");
        Prefs q = new Prefs(W, untouched);
        assertEquals("already the new shape is kept", "recent,apps", q.homeRows());
        assertEquals(1, q.homeLayoutRows());
    }

    @Test
    public void homeIsWidgetsFirstUntilTheUserPicksContentFirst() {
        Prefs prefs = new Prefs(W, new FakePrefs());
        assertEquals(HomeStyle.WIDGETS, prefs.homeStyle());
        prefs.setHomeStyle(HomeStyle.CONTENT);
        assertEquals(HomeStyle.CONTENT, prefs.homeStyle());
        prefs.setHomeStyle("nonsense");
        assertEquals(HomeStyle.WIDGETS, prefs.homeStyle());
    }

    @Test
    public void lastSeenVersionDefaultsEmptyAndRoundTrips() {
        Prefs p = new Prefs(W, new FakePrefs());
        assertEquals("", p.lastSeenVersion());
        p.setLastSeenVersion("0.8.4");
        assertEquals("0.8.4", p.lastSeenVersion());
        p.setLastSeenVersion(null);
        assertEquals("", p.lastSeenVersion());
    }

    @Test
    public void priorStateDistinguishesFreshFromExistingInstall() {
        FakePrefs fresh = new FakePrefs();
        Prefs first = new Prefs(W, fresh);
        assertFalse("empty prefs file is a fresh install", first.hasPriorState());
        assertTrue(fresh.contains("fresh_install"));
        assertEquals("", first.lastSeenVersion());
        // CrashGuard creates a Prefs first, MainActivity a second: both see fresh.
        Prefs second = new Prefs(W, fresh);
        assertFalse("same-launch second Prefs is still fresh", second.hasPriorState());

        FakePrefs existing = new FakePrefs();
        existing.data.put("v", Prefs.SCHEMA);
        existing.data.put("setup_done", true);
        Prefs upgraded = new Prefs(W, existing);
        assertTrue(
                "existing install with no last_seen_version is prior state",
                upgraded.hasPriorState());
        assertFalse(existing.contains("fresh_install"));
        assertEquals("", upgraded.lastSeenVersion());

        FakePrefs legacy = new FakePrefs();
        legacy.data.put("silver_default", true);
        assertTrue(new Prefs(W, legacy).hasPriorState());
    }

    @Test
    public void restoreTransactionIsExcludedAndCommittedCleared() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        assertEquals("", p.restoreTransaction());
        Map<String, Object> values = new HashMap<>();
        values.put("name", "Ada");
        assertTrue(p.commitRestore(values, "txn-123", Prefs.SCHEMA));
        assertEquals("txn-123", p.restoreTransaction());
        assertEquals("Ada", p.name());
        assertFalse(
                "restore_txn never appears in backup collection",
                BackupFormat.collect(p.backupMap()).containsKey("restore_txn"));
        // Generic restoreSettings does not touch the excluded transaction key.
        p.restoreSettings(new HashMap<>());
        assertEquals("txn-123", p.restoreTransaction());
        p.clearRestoreTransaction();
        assertEquals("", p.restoreTransaction());
        assertTrue(p.commitRestore(values, "txn-456", Prefs.SCHEMA));
        Map<String, Object> old = new HashMap<>();
        old.put("name", "Old");
        assertTrue(p.revertRestore(old));
        assertEquals("", p.restoreTransaction());
        assertEquals("Old", p.name());
        try {
            p.commitRestore(values, "", Prefs.SCHEMA);
            fail("empty transaction id should fail");
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void restoreSettingsRejectsNullKey() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        Map<String, Object> values = new HashMap<>();
        values.put(null, "x");
        HashMap<String, Object> before = new HashMap<>(f.data);
        try {
            p.restoreSettings(values);
            fail("null key should be rejected");
        } catch (IllegalArgumentException expected) {
        }
        assertEquals(before, f.data);
    }

    @Test
    public void schemaFourMigrationNamespacesPersonalisationAndKeepsGlobals() {
        FakePrefs f = new FakePrefs();
        f.data.put("v", 3);
        f.data.put("order", "a,b");
        f.data.put("hidden", new HashSet<>(Arrays.asList("h", "j")));
        f.data.put("folders", "fun|Fun % 100\nline|a,b");
        f.data.put("home_layout", "a:a\nf:fun\na:b");
        f.data.put("home_layout_rows", 2);
        f.data.put("home_rows", "recent,apps");
        f.data.put("home_style", "content");
        f.data.put("layout_size", "cozy");
        f.data.put("wallpaper", 3);
        f.data.put("look", "oled");
        f.data.put("tile_shape", "squircle");
        f.data.put("icon_pack", "com.example.pack");
        f.data.put("app_names", "a|Alpha");
        f.data.put("widget_order", "weather,upnext");
        f.data.put("widget_off", "music");
        f.data.put("posters", 2);
        f.data.put("now_playing_chip", false);
        f.data.put("apps_below", false);
        f.data.put("apps_sort", "az");
        f.data.put("glass", false);
        f.data.put("glass_strength", 2);
        f.data.put("name", "Alex");
        f.data.put("calm", false);
        // Globals stay at the base keys.
        f.data.put("perf", 2);
        f.data.put("motion", false);
        f.data.put("sound", false);
        f.data.put("offline", true);
        f.data.put("weather", true);
        f.data.put("recent", "pkg:1");
        f.data.put("crashes", "123");
        f.data.put("setup_done", true);
        f.data.put("setup_step", 4);
        f.data.put("photo", true);
        f.data.put("last_seen_version", "0.9.1");
        f.data.put("weather_json", "{}");
        f.data.put("place_pinned", "{\"c\":\"x\"}");
        Prefs p = new Prefs(W, f);
        assertEquals(Prefs.SCHEMA, f.getInt("v", 0));
        assertEquals("me", f.getString("active_profile", ""));
        assertEquals("me", p.activeProfile());
        assertEquals(Profiles.Kind.ADULT, p.currentProfile().kind);
        assertEquals("Me", p.currentProfile().name);
        Profiles.Profile seeded = Profiles.find(p.profiles(), "me");
        assertEquals("Alex", seeded.greeting);
        assertEquals("a,b", seeded.order);
        for (String key : ProfileKeys.PERSONAL_KEYS) {
            if (key.equals("kid_limits") || key.equals("widget_sizes")) continue; // 1.0 additive keys: no legacy base value
            assertTrue(key, f.contains("p.me." + key));
            assertFalse("base key removed: " + key, f.contains(key));
        }
        assertEquals("a,b", f.getString("p.me.order", ""));
        assertEquals(
                new HashSet<>(Arrays.asList("h", "j")),
                f.getStringSet("p.me.hidden", Collections.emptySet()));
        assertEquals("fun|Fun % 100\nline|a,b", f.getString("p.me.folders", ""));
        assertEquals("a:a\nf:fun\na:b", f.getString("p.me.home_layout", ""));
        assertEquals(2, f.getInt("p.me.home_layout_rows", 0));
        assertEquals("recent,apps", f.getString("p.me.home_rows", ""));
        assertEquals("content", f.getString("p.me.home_style", ""));
        assertEquals("cozy", f.getString("p.me.layout_size", ""));
        assertEquals(3, f.getInt("p.me.wallpaper", 0));
        assertEquals("oled", f.getString("p.me.look", ""));
        assertEquals("squircle", f.getString("p.me.tile_shape", ""));
        assertEquals("com.example.pack", f.getString("p.me.icon_pack", ""));
        assertEquals("a|Alpha", f.getString("p.me.app_names", ""));
        assertEquals("weather,upnext", f.getString("p.me.widget_order", ""));
        assertEquals("music", f.getString("p.me.widget_off", ""));
        assertEquals(2, f.getInt("p.me.posters", 0));
        assertFalse(f.getBoolean("p.me.now_playing_chip", true));
        assertFalse(f.getBoolean("p.me.apps_below", true));
        assertEquals("az", f.getString("p.me.apps_sort", ""));
        assertFalse(f.getBoolean("p.me.glass", true));
        assertEquals(2, f.getInt("p.me.glass_strength", 0));
        assertEquals("Alex", f.getString("p.me.name", ""));
        assertFalse(f.getBoolean("p.me.calm", true));
        // Accessors resolve the active namespace transparently.
        assertEquals("Alex", p.name());
        assertEquals("az", p.appsSort());
        assertFalse(p.glass());
        assertFalse(p.calm());
        assertEquals("recent,apps", p.homeRows());
        // Globals are untouched and still read from their own keys.
        assertEquals(2, f.getInt("perf", 0));
        assertFalse(p.motion());
        assertTrue(p.offline() && p.weather());
        assertEquals("pkg:1", p.recent());
        assertEquals("123", p.crashes());
        assertTrue(p.setupDone());
        assertEquals(4, p.setupStep());
        assertTrue(p.hasPhoto());
        assertEquals("0.9.1", p.lastSeenVersion());
        assertEquals("{}", p.weatherJson());
        assertEquals("{\"c\":\"x\"}", p.placePinned());
        // A second Prefs sees the current schema and changes nothing (idempotent).
        HashMap<String, Object> before = new HashMap<>(f.data);
        Prefs again = new Prefs(W, f);
        assertEquals(before, f.data);
        assertEquals("Alex", again.name());
    }

    @Test
    public void freshInstallSeedsDefaultMeProfileCleanly() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        assertEquals(Prefs.SCHEMA, f.getInt("v", 0));
        assertEquals("me", f.getString("active_profile", ""));
        List<Profiles.Profile> list = p.profiles();
        assertEquals(1, list.size());
        assertEquals("me", list.get(0).id);
        assertEquals("Me", list.get(0).name);
        assertEquals(Profiles.Kind.ADULT, list.get(0).kind);
        assertEquals("me", p.activeProfile());
        assertEquals("Me", p.currentProfile().name);
        assertEquals("", p.name());
        assertEquals(Prefs.DEFAULT_WALLPAPER, p.wallpaper());
        assertTrue(p.hidden().isEmpty());
    }

    @Test
    public void malformedProfileRegistryFallsBackWithoutWipingPerProfileKeys() {
        FakePrefs f = new FakePrefs();
        f.data.put("v", Prefs.SCHEMA);
        f.data.put("profiles", "garbage\nkid|Kid|kid|||widgets|comfortable|0|");
        f.data.put("active_profile", "ghost\n");
        f.data.put("p.me.order", "kept,order");
        f.data.put("p.me.wallpaper", 2);
        f.data.put("p.kid.order", "kid-order");
        Prefs p = new Prefs(W, f);
        assertEquals("me", p.activeProfile());
        assertEquals(Profiles.Kind.ADULT, p.currentProfile().kind);
        assertEquals("me", p.profiles().get(0).id);
        assertEquals("kept,order", p.order());
        assertEquals(2, p.wallpaper());
        assertEquals("kept,order", p.currentProfile().order);
        assertTrue(f.contains("p.me.order"));
        assertTrue(f.contains("p.kid.order"));
        assertEquals("kid-order", f.getString("p.kid.order", ""));
        String repaired = f.getString("profiles", "");
        assertTrue(
                "hydration normalizes malformed registry without wiping keys",
                Profiles.isCanonical(W, repaired));
        assertEquals("me", Profiles.find(Profiles.parse(W, repaired), "me").id);
        f.data.put("active_profile", "missing-id");
        assertEquals("me", p.activeProfile());
    }

    @Test
    public void profileApiIsolatesSettingsAndGuardsLastAdult() {
        Prefs p = new Prefs(W, new FakePrefs());
        p.setName("Dad");
        p.setOrderAndHidden("a,b", new HashSet<>(Arrays.asList("c")));
        p.setWallpaper(4);
        p.setLook("oled");
        p.setAppsBelow(false);
        p.setNowPlayingChip(false);
        p.setGlassStrength(Prefs.GLASS_DEEP);
        Profiles.Profile kid =
                new Profiles.Profile(W,
                        "kid",
                        "Kids",
                        Profiles.Kind.KID,
                        "x",
                        Collections.singleton("com.y.hidden"),
                        "f|F|x",
                        "content",
                        "cozy",
                        1,
                        "Hi kids");
        assertTrue(p.createProfile(kid));
        assertFalse("duplicate id rejected", p.createProfile(kid));
        assertFalse(
                "invalid id rejected",
                p.createProfile(new Profiles.Profile(W, "Bad", "Bad", Profiles.Kind.KID)));
        p.setActiveProfile("kid");
        assertEquals("kid", p.activeProfile());
        assertEquals("Hi kids", p.name());
        assertEquals("x", p.order());
        assertEquals(Collections.singleton("com.y.hidden"), p.hidden());
        assertEquals(1, p.wallpaper());
        assertEquals("original", p.look());
        assertTrue("default for new profile", p.appsBelow());
        assertTrue(p.nowPlayingChip());
        assertEquals(Prefs.GLASS_MEDIUM, p.glassStrength());
        p.setWallpaper(6);
        p.setName("Kid greeting");
        p.setActiveProfile("me");
        assertEquals("Dad", p.name());
        assertEquals("a,b", p.order());
        assertEquals(4, p.wallpaper());
        assertEquals("oled", p.look());
        assertFalse(p.appsBelow());
        p.setActiveProfile("kid");
        assertEquals("Kid greeting", p.name());
        assertEquals(6, p.wallpaper());
        p.setActiveProfile("not-there");
        assertEquals("still kid", "kid", p.activeProfile());
        // Last adult cannot be demoted or deleted.
        Profiles.Profile kidNow = Profiles.find(p.profiles(), "kid");
        assertFalse(p.updateProfile(new Profiles.Profile(W, "me", "Me", Profiles.Kind.KID)));
        assertFalse(p.deleteProfile("me"));
        assertTrue(p.deleteProfile("kid"));
        assertEquals(1, p.profiles().size());
        assertEquals("me", p.profiles().get(0).id);
        assertFalse("active deleted fallback never leaves no adult", p.deleteProfile("me"));
        assertTrue(p.updateProfile(new Profiles.Profile(W, "me", "Renamed", Profiles.Kind.ADULT)));
        assertEquals("Renamed", p.currentProfile().name);
        assertNotNull(kidNow);
    }

    @Test
    public void profilesHydrateFromLiveSettingsAndRegistryStaysCoherent() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        p.setName("Dad");
        p.setOrderAndHidden("com.a,com.b", new HashSet<>(Arrays.asList("com.dad.hidden")));
        p.setFolders("f|F|com.a");
        p.setHomeStyle("content");
        p.setLayoutSize("cozy");
        p.setWallpaper(4);
        Profiles.Profile kid =
                new Profiles.Profile(W,
                        "kid",
                        "Kids",
                        Profiles.Kind.KID,
                        "com.kid.a",
                        Collections.singleton("com.kid.hidden"),
                        "k|Kid|com.kid.a",
                        "widgets",
                        "compact",
                        2,
                        "Hey kid");
        assertTrue(p.createProfile(kid));
        p.setActiveProfile("kid");
        p.setOrderAndHidden("com.kid.a,com.kid.b", new HashSet<>(Arrays.asList("com.hidden.app")));
        p.setName("Hi kid");
        p.setFolders("k|Kid2|com.kid.a");
        p.setHomeStyle("content");
        p.setLayoutSize("cozy");
        p.setWallpaper(6);
        Profiles.Profile current = p.currentProfile();
        assertEquals("kid", current.id);
        assertEquals("com.kid.a,com.kid.b", current.order);
        assertTrue(
                "hiding a kid app is reflected in the hydrated profile",
                current.hidden.contains("com.hidden.app"));
        assertEquals("k|Kid2|com.kid.a", current.folders);
        assertEquals(HomeStyle.CONTENT, current.homeStyle);
        assertEquals("cozy", current.layoutSize);
        assertEquals(6, current.wallpaper);
        assertEquals("Hi kid", current.greeting);
        Set<String> kidAllowed = new HashSet<>(Arrays.asList("com.hidden.app", "com.kid.a"));
        assertTrue(
                KidPolicy.visibleApps(
                                current, kidAllowed, Arrays.asList("com.hidden.app", "com.kid.a"))
                        .contains("com.kid.a"));
        assertFalse(
                KidPolicy.visibleApps(
                                current, kidAllowed, Arrays.asList("com.hidden.app", "com.kid.a"))
                        .contains("com.hidden.app"));
        String stored = f.getString("profiles", "");
        assertTrue(Profiles.isCanonical(W, stored));
        assertEquals(stored, Profiles.encode(W, p.profiles()));
        Map<String, Object> backup = p.backupMap();
        assertEquals(stored, backup.get("profiles"));
        Profiles.Profile fromBackup =
                Profiles.find(Profiles.parse(W, (String) backup.get("profiles")), "kid");
        assertEquals(current, fromBackup);
        // Changing live personalisation again rewrites the registry on hydration/save.
        p.setWallpaper(8);
        p.setName("Later");
        assertEquals(8, p.currentProfile().wallpaper);
        assertEquals("Later", p.currentProfile().greeting);
        assertEquals(
                p.currentProfile(),
                Profiles.find(Profiles.parse(W, f.getString("profiles", "")), "kid"));
    }

    @Test
    public void updateProfileAppliesPersonalizationAndRenamePreservesIt() {
        Prefs p = new Prefs(W, new FakePrefs());
        assertTrue(p.createProfile(new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID)));
        p.setActiveProfile("kid");
        Profiles.Profile updated =
                new Profiles.Profile(W,
                        "kid",
                        "Teen",
                        Profiles.Kind.KID,
                        "com.new.a",
                        Collections.singleton("com.new.hidden"),
                        "f|Fun|com.new.a",
                        "content",
                        "cozy",
                        9,
                        "Hello");
        assertTrue(p.updateProfile(updated));
        assertEquals("com.new.a", p.order());
        assertEquals(Collections.singleton("com.new.hidden"), p.hidden());
        assertEquals("f|Fun|com.new.a", p.folders());
        assertEquals("content", p.homeStyle());
        assertEquals("cozy", p.layoutSize());
        assertEquals(9, p.wallpaper());
        assertEquals("Hello", p.name());
        assertEquals(updated, p.currentProfile());
        Profiles.Profile renamed =
                Profiles.find(Profiles.rename(W, p.profiles(), "kid", "Renamed"), "kid");
        assertTrue(p.updateProfile(renamed));
        assertEquals("Renamed", p.currentProfile().name);
        assertEquals("com.new.a", p.order());
        assertEquals(Collections.singleton("com.new.hidden"), p.hidden());
        assertEquals("f|Fun|com.new.a", p.folders());
        assertEquals("content", p.homeStyle());
        assertEquals("cozy", p.layoutSize());
        assertEquals(9, p.wallpaper());
        assertEquals("Hello", p.name());
    }

    @Test
    public void saveProfilesCleansRemovedProfileKeysAndFallbackDoesNotWipe() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        assertTrue(p.createProfile(new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID)));
        p.setActiveProfile("kid");
        p.setName("Kid greeting");
        p.setOrderAndHidden("com.kid.a", Collections.singleton("com.kid.hidden"));
        p.setKidAllowed("kid", Collections.singleton("com.allowed.app"));
        p.setLockedApps("kid", Collections.singleton("com.locked.app"));
        p.setPinHash("kid", "secret-hash");
        p.saveProfiles(Profiles.defaultRegistry(W));
        assertNull(Profiles.find(p.profiles(), "kid"));
        assertEquals("me", p.activeProfile());
        assertEquals("active fallback rewritten", "me", f.getString("active_profile", ""));
        for (String key : new ArrayList<>(f.data.keySet()))
            assertFalse(key, key.startsWith("p.kid."));
        assertFalse(f.contains("p.kid.pin_hash"));
        // Recreating the id starts clean, with no inherited allowlist, lock or PIN, and does not
        // become active just because its old id was active before saveProfiles removed it.
        assertTrue(p.createProfile(new Profiles.Profile(W, "kid", "New Kid", Profiles.Kind.KID)));
        assertEquals("recreated id is not active", "me", p.activeProfile());
        p.setActiveProfile("kid");
        assertEquals("New Kid", p.currentProfile().name);
        assertEquals("", p.name());
        assertEquals(Collections.emptySet(), p.kidAllowed());
        assertEquals(Collections.emptySet(), p.lockedApps());
        assertEquals("", p.pinHash());
        // Malformed/empty save lists fall back to the default registry without wiping data.
        p.setActiveProfile("me");
        p.setName("Keep me");
        p.setKidAllowed("me", Collections.singleton("com.keep.app"));
        p.saveProfiles(Collections.emptyList());
        assertEquals("Keep me", f.getString("p.me.name", ""));
        assertEquals(Collections.singleton("com.keep.app"), p.kidAllowed("me"));
        assertEquals("Keep me", p.currentProfile().greeting);
        p.saveProfiles(
                Collections.singletonList(new Profiles.Profile(W, "only", "Only", Profiles.Kind.KID)));
        assertEquals("Keep me", f.getString("p.me.name", ""));
        assertEquals("me", p.activeProfile());
    }

    @Test
    public void deletingProfileClearsItsNamespacedKeysAndFallsBackActive() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        Profiles.Profile alex = new Profiles.Profile(W, "alex", "Alex", Profiles.Kind.ADULT);
        assertTrue(p.createProfile(alex));
        p.setActiveProfile("alex");
        p.setName("Alex greeting");
        p.setOrderAndHidden("p,q", Collections.singleton("r"));
        p.setKidAllowed("alex", Collections.singleton("com.allowed"));
        p.setLockedApps("alex", Collections.singleton("com.locked"));
        p.setPinHash("alex", "pbkdf2-sha256$10000$aa$bb");
        assertTrue(f.contains("p.alex.pin_hash"));
        assertTrue(p.deleteProfile("alex"));
        assertEquals("me", p.activeProfile());
        assertNull(Profiles.find(p.profiles(), "alex"));
        for (String key : new ArrayList<>(f.data.keySet()))
            assertFalse(key, key.startsWith("p.alex."));
        assertEquals("", p.name());
    }

    @Test
    public void netReceiptIsGlobalPersistedClearedAndExcludedFromBackup() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        p.recordNetReceipt(
                "https://user:pass@example.com/secret?token=abc",
                NetReceipt.Kind.IMAGE,
                NetReceipt.Outcome.ALLOWED,
                1700000000000L);
        assertTrue(f.contains("net_receipt"));
        assertTrue(p.netReceipt().contains("example.com"));
        assertFalse(p.netReceipt().contains("secret"));
        assertFalse(p.netReceipt().contains("token"));
        assertFalse(p.netReceipt().contains("user"));
        assertEquals(1, NetReceipt.parse(p.netReceipt()).size());
        // Global: recording while a kid profile is active still uses the single global key.
        assertTrue(p.createProfile(new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID)));
        p.setActiveProfile("kid");
        p.recordNetReceipt("api.open-meteo.com", NetReceipt.Kind.JSON,
                NetReceipt.Outcome.SUCCESS, 1700000001000L);
        assertEquals(2, NetReceipt.parse(p.netReceipt()).size());
        assertFalse(f.contains("p.kid.net_receipt"));
        p.setActiveProfile("me");
        // Backup whitelist excludes it and restore leaves the local receipt untouched.
        assertFalse(BackupFormat.allowedKey("net_receipt"));
        assertNull(BackupFormat.kindOf("net_receipt"));
        Map<String, Object> backup = BackupFormat.collect(p.backupMap());
        assertFalse(backup.containsKey("net_receipt"));
        p.restoreSettings(backup);
        assertEquals(2, NetReceipt.parse(p.netReceipt()).size());
        p.clearNetReceipt();
        assertFalse(f.contains("net_receipt"));
        assertEquals("", p.netReceipt());
    }

    @Test
    public void kidAllowedLockedAndPinStorageValidateAndPinIsNotBackedUp() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        p.setKidAllowed(new HashSet<>(Arrays.asList("com.a", "com.b", "bad\npkg", "", null)));
        assertEquals(new HashSet<>(Arrays.asList("com.a", "com.b")), p.kidAllowed());
        assertEquals(
                new HashSet<>(Arrays.asList("com.a", "com.b")),
                f.getStringSet("p.me.kid_allowed", Collections.emptySet()));
        Set<String> copy = p.kidAllowed();
        copy.add("com.z");
        assertEquals(2, p.kidAllowed().size());
        p.setLockedApps(new HashSet<>(Arrays.asList("com.a", "bad\npkg")));
        assertEquals(Collections.singleton("com.a"), p.lockedApps());
        assertEquals(
                Collections.singleton("com.a"),
                f.getStringSet("p.me.locked", Collections.emptySet()));
        p.setPinHash("pbkdf2-sha256$10000$aa$bb");
        assertEquals("pbkdf2-sha256$10000$aa$bb", p.pinHash());
        assertEquals("pbkdf2-sha256$10000$aa$bb", f.getString("p.me.pin_hash", ""));
        assertTrue(p.kidAllowed("Bad").isEmpty());
        assertTrue(p.lockedApps("bad.id").isEmpty());
        assertEquals("", p.pinHash(null));
        p.setKidAllowed("Bad", Collections.singleton("com.x"));
        p.setLockedApps("Bad", Collections.singleton("com.x"));
        p.setPinHash("Bad", "x");
        assertFalse(f.contains("p.Bad.kid_allowed"));
        p.setPinHash(null);
        assertEquals("", p.pinHash());
        assertFalse(f.contains("p.me.pin_hash"));
        p.setPinHash("secret-hash");
        Map<String, Object> backup = BackupFormat.collect(p.backupMap());
        assertFalse("PIN hashes never enter backups", backup.containsKey("p.me.pin_hash"));
        assertTrue(backup.containsKey("profiles"));
        assertTrue(backup.containsKey("active_profile"));
        assertTrue(backup.containsKey("p.me.kid_allowed"));
        assertTrue(backup.containsKey("p.me.locked"));
        assertNull(BackupFormat.kindOf("p.me.pin_hash"));
    }

    @Test
    public void languageDefaultsToSystemNormalizesAndFallsBackSafely() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        assertEquals("", p.language());
        p.setLanguage("en");
        assertEquals("en", p.language());
        assertEquals("en", f.getString("language", ""));
        p.setLanguage(" EN ");
        assertEquals("en", p.language());
        p.setLanguage("en-XA");
        assertEquals("pseudo is debug-only, so release falls back", "", p.language());
        p.setLanguage("not-a-language");
        assertEquals("", p.language());
        f.data.put("language", "xx");
        assertEquals("", p.language());
        f.data.put("language", "pt-br");
        assertEquals("pt-BR", p.language());
        f.data.put("language", "si");
        assertEquals("si", p.language());
        f.data.put("language", "en");
        assertEquals("en", p.language());
    }

    @Test
    public void freshProfileDefaultNameUsesTheLocalizedResource() {
        final Words pseudo =
                new Words() {
                    @Override
                    public String stringName(String name, Object... args) {
                        if ("profiles_default_name".equals(name)) return "[Me-pseudo]";
                        if ("profiles_fallback_name".equals(name)) return "[Profile-pseudo]";
                        return TestStrings.words().stringName(name, args);
                    }

                    @Override
                    public String pluralName(String name, int quantity, Object... args) {
                        return TestStrings.words().pluralName(name, quantity, args);
                    }
                };
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(pseudo, f);
        assertEquals("[Me-pseudo]", p.profiles().get(0).name);
        assertTrue(f.getString("profiles", "").contains("[Me-pseudo]"));
        // Existing stored user names (including an old stored "Me") stay user data.
        FakePrefs old = new FakePrefs();
        old.data.put("v", Prefs.SCHEMA);
        old.data.put("profiles", "me|Me|adult||||widgets|comfortable|0|");
        old.data.put("active_profile", "me");
        assertEquals("Me", new Prefs(pseudo, old).profiles().get(0).name);
    }

    @Test
    public void updateCheckIsGlobalOffByDefaultAndBackedUp() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        assertFalse(p.updateCheck());
        assertFalse(f.contains("update_check"));
        p.setUpdateCheck(true);
        assertTrue(p.updateCheck());
        assertTrue(f.getBoolean("update_check", false));
        assertTrue(p.createProfile(new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID)));
        p.setActiveProfile("kid");
        assertTrue("update_check is global, not per profile", p.updateCheck());
        assertFalse(f.contains("p.kid.update_check"));
        p.setActiveProfile("me");
        assertEquals(BackupFormat.Kind.BOOLEAN, BackupFormat.kindOf("update_check"));
        assertTrue(BackupFormat.allowedKey("update_check"));
        Map<String, Object> backup = BackupFormat.collect(p.backupMap());
        assertTrue(backup.containsKey("update_check"));
        assertEquals(Boolean.TRUE, backup.get("update_check"));
        p.setUpdateCheck(false);
        p.restoreSettings(backup);
        assertTrue(p.updateCheck());
    }

    @Test
    public void kidLimitsArePerProfileBackedUpAndCleaned() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        assertEquals("no limits by default", "", p.kidLimits());
        KidLimits.Config saved = new KidLimits.Config(60, 120, 1230, 420, 31);
        String encoded = KidLimits.encode(saved);
        p.setKidLimits(encoded);
        assertEquals(encoded, p.kidLimits());
        assertEquals(encoded, f.getString("p.me.kid_limits", ""));
        assertEquals(saved, KidLimits.decode(p.kidLimits()));
        assertTrue(p.createProfile(new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID)));
        p.setActiveProfile("kid");
        assertEquals("a new profile starts with no limits", "", p.kidLimits());
        p.setKidLimits(KidLimits.encode(KidLimits.Config.daily(30)));
        assertEquals(30, KidLimits.decode(p.kidLimits()).weekdayMinutes);
        p.setActiveProfile("me");
        assertEquals(saved, KidLimits.decode(p.kidLimits()));
        assertTrue(BackupFormat.allowedKey("p.me.kid_limits"));
        assertEquals(BackupFormat.Kind.STRING, BackupFormat.kindOf("p.kid.kid_limits"));
        Map<String, Object> backup = BackupFormat.collect(p.backupMap());
        assertTrue(backup.containsKey("p.me.kid_limits"));
        assertTrue(backup.containsKey("p.kid.kid_limits"));
        p.setKidLimits("");
        p.restoreSettings(backup);
        assertEquals("limits survive a backup round trip", saved, KidLimits.decode(p.kidLimits()));
        p.setKidLimits(null);
        assertEquals("null clears", "", p.kidLimits());
        p.setKidLimits(encoded);
        assertTrue(p.deleteProfile("kid"));
        assertFalse("deleting a profile removes its limits", f.contains("p.kid.kid_limits"));
        f.data.put("p.me.kid_limits", "garbage");
        assertEquals(KidLimits.Config.OFF, KidLimits.decode(p.kidLimits()));
    }

    @Test
    public void personalisationFoldersWallpaperAndLocksAreIsolatedPerProfile() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        assertTrue(p.createProfile(new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID)));

        p.setFolders("fun|Fun|com.a,com.b");
        p.setWallpaper(3);
        p.setName("Adult");
        p.setOrderAndHidden("com.a,com.b", new HashSet<>(Arrays.asList("com.b")));
        p.setAppNames("com.a|Alpha");
        p.setKidAllowed(Collections.singleton("com.a"));
        p.setPinHash("adult-hash");

        p.setActiveProfile("kid");
        assertEquals("a kid profile never inherits an adult's folders", "", p.folders());
        assertEquals(Prefs.DEFAULT_WALLPAPER, p.wallpaper());
        assertEquals("", p.name());
        assertEquals("", p.order());
        assertTrue(p.hidden().isEmpty());
        assertEquals("", p.appNames());
        assertTrue(p.kidAllowed().isEmpty());
        assertEquals("", p.pinHash());

        p.setFolders("kid|Kid|com.c");
        p.setWallpaper(1);
        assertEquals("kid|Kid|com.c", p.folders());
        assertEquals(1, p.wallpaper());
        assertEquals("fun|Fun|com.a,com.b", f.getString("p.me.folders", ""));
        assertEquals(3, f.getInt("p.me.wallpaper", 0));
        assertFalse(f.getString("p.kid.folders", "").contains("com.a"));

        p.setActiveProfile("me");
        assertEquals("fun|Fun|com.a,com.b", p.folders());
        assertEquals(3, p.wallpaper());
        assertEquals("Adult", p.name());
        assertEquals("com.a,com.b", p.order());
        assertEquals(new HashSet<>(Arrays.asList("com.b")), p.hidden());
        assertEquals("com.a|Alpha", p.appNames());
        assertEquals(Collections.singleton("com.a"), p.kidAllowed());
        assertEquals("adult-hash", p.pinHash());

        // Recents stay one TV-wide list (visibility-filtered), unlike the per-profile keys above.
        p.setRecent("com.a:1");
        p.setActiveProfile("kid");
        assertEquals("com.a:1", p.recent());
    }
}
