package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.*;

public class PrefsTest {
    @Test
    public void freshInstallDefaults() {
        Prefs p = new Prefs(new FakePrefs());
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
    }

    @Test
    public void lookAndTileShapeRoundTripAndUnknownValuesFallBackSafely() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(f);
        p.setLook("oled");
        p.setTileShape("squircle");
        assertEquals("oled", p.look());
        assertEquals("squircle", p.tileShape());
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
        Prefs p = new Prefs(f);
        assertEquals(Prefs.GLASS_MEDIUM, p.glassStrength());
        p.setGlassStrength(Prefs.GLASS_DEEP);
        assertEquals(Prefs.GLASS_DEEP, p.glassStrength());
        f.data.put("glass_strength", 42);
        assertEquals(Prefs.GLASS_DEEP, p.glassStrength());
        f.data.put("glass_strength", -3);
        assertEquals(Prefs.GLASS_SOFT, p.glassStrength());
    }

    @Test
    public void postersModeIsClamped() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(f);
        f.data.put("posters", 99);
        assertEquals(Prefs.POSTERS_ANY, p.postersMode());
        f.data.put("posters", -5);
        assertEquals(Prefs.POSTERS_OFF, p.postersMode());
    }

    @Test
    public void migrationDropsUpstreamKeysOnceAndStampsTheSchema() {
        FakePrefs f = new FakePrefs();
        f.data.put("silver_default", true);
        f.data.put("scene_app_packages", "x");
        f.data.put("name", "Sam");
        new Prefs(f);
        assertFalse(f.contains("silver_default"));
        assertFalse(f.contains("scene_app_packages"));
        assertEquals("user data untouched", "Sam", f.getString("name", ""));
        assertEquals(Prefs.SCHEMA, f.getInt("v", 0));
    }

    @Test
    public void schemaTwoMovesTheOldPhotoSlotAndDropsOutOfRangeChoices() {
        FakePrefs withPhoto = new FakePrefs();
        withPhoto.data.put("v", 1);
        withPhoto.data.put("wallpaper", 8);
        withPhoto.data.put("photo", true);
        assertEquals(11, new Prefs(withPhoto).wallpaper());

        FakePrefs outOfRange = new FakePrefs();
        outOfRange.data.put("v", 1);
        outOfRange.data.put("wallpaper", 12);
        assertEquals(Prefs.DEFAULT_WALLPAPER, new Prefs(outOfRange).wallpaper());

        FakePrefs ordinary = new FakePrefs();
        ordinary.data.put("v", 1);
        ordinary.data.put("wallpaper", 3);
        assertEquals("a normal choice is kept", 3, new Prefs(ordinary).wallpaper());
    }

    @Test
    public void aNewerSchemaIsNotDowngraded() {
        FakePrefs f = new FakePrefs();
        f.data.put("v", Prefs.SCHEMA + 5);
        f.data.put("silver_default", true);
        new Prefs(f);
        assertEquals(Prefs.SCHEMA + 5, f.getInt("v", 0));
        assertTrue("later versions' data is left alone", f.contains("silver_default"));
    }

    @Test
    public void roundTrips() {
        Prefs p = new Prefs(new FakePrefs());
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
        Prefs p = new Prefs(new FakePrefs());
        p.setOrderAndHidden("", new HashSet<>(Arrays.asList("x")));
        Set<String> h = p.hidden();
        h.add("y");
        assertEquals(1, p.hidden().size());
    }

    @Test
    public void saveWidgetsKeepsTheOrderWhenNull() {
        Prefs p = new Prefs(new FakePrefs());
        p.saveWidgets("weather,upnext", "music", true);
        assertEquals("weather,upnext", p.widgetOrder());
        p.saveWidgets(null, "", false);
        assertEquals("order untouched", "weather,upnext", p.widgetOrder());
        assertFalse(p.weather());
    }

    @Test
    public void setupGuideRemembersItsStepUntilFinished() {
        Prefs p = new Prefs(new FakePrefs());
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
        assertEquals(0, new Prefs(f).setupStep());
    }

    @Test
    public void allAppsAreBelowHomeUntilTheUserWantsAnAppsTab() {
        Prefs prefs = new Prefs(new FakePrefs());
        assertEquals(true, prefs.appsBelow());
        prefs.setAppsBelow(false);
        assertEquals(false, prefs.appsBelow());
        assertEquals(1, prefs.homeLayoutRows());
    }

    @Test
    public void schemaThreeAccessorsRoundTrip() {
        Prefs p = new Prefs(new FakePrefs());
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
        new Prefs(f);
        assertEquals(Prefs.SCHEMA, f.getInt("v", 0));
        assertEquals("a:a\nf:f\na:b", f.getString("home_layout", ""));
        assertEquals("order untouched", "a,h,x,b", f.getString("order", ""));
        assertEquals(Collections.singleton("h"), f.getStringSet("hidden", Collections.emptySet()));
        assertEquals("folders untouched", folders, f.getString("folders", ""));
    }

    @Test
    public void schemaThreeMigrationLeavesAnExistingLayoutAndHandlesNoOrder() {
        FakePrefs existing = new FakePrefs();
        existing.data.put("v", 2);
        existing.data.put("order", "a");
        existing.data.put("home_layout", "f:saved");
        new Prefs(existing);
        assertEquals("f:saved", existing.getString("home_layout", ""));

        FakePrefs noOrder = new FakePrefs();
        noOrder.data.put("v", 2);
        new Prefs(noOrder);
        assertEquals(Prefs.SCHEMA, noOrder.getInt("v", 0));
        assertEquals("", noOrder.getString("home_layout", ""));
        assertEquals("continue,apps", new Prefs(noOrder).homeRows());

        FakePrefs emptyOrder = new FakePrefs();
        emptyOrder.data.put("v", 2);
        emptyOrder.data.put("order", "");
        new Prefs(emptyOrder);
        assertEquals("", emptyOrder.getString("home_layout", ""));
        assertEquals(Prefs.SCHEMA, emptyOrder.getInt("v", 0));

        FakePrefs badFolders = new FakePrefs();
        badFolders.data.put("v", 2);
        badFolders.data.put("order", "a,z,,b");
        badFolders.data.put("folders", "bad%ZZ|Bad|x\nok|Good|z");
        new Prefs(badFolders);
        assertEquals("a:a\nf:ok\na:b", badFolders.getString("home_layout", ""));
    }

    @Test
    public void schemaThreeMigratesTheLegacyIntegerHomeRowsSetting() {
        FakePrefs f = new FakePrefs();
        f.data.put("v", 2);
        f.data.put("home_rows", 2);
        new Prefs(f);
        assertEquals(Prefs.SCHEMA, f.getInt("v", 0));
        assertFalse(f.contains("home_rows"));
        assertEquals(2, f.getInt("home_layout_rows", 0));
        Prefs p = new Prefs(f);
        assertEquals("new default rows string", "continue,apps", p.homeRows());
        assertEquals(2, p.homeLayoutRows());

        FakePrefs clamp = new FakePrefs();
        clamp.data.put("v", 2);
        clamp.data.put("home_rows", 9);
        assertEquals(2, new Prefs(clamp).homeLayoutRows());

        FakePrefs untouched = new FakePrefs();
        untouched.data.put("v", 2);
        untouched.data.put("home_rows", "recent,apps");
        Prefs q = new Prefs(untouched);
        assertEquals("already the new shape is kept", "recent,apps", q.homeRows());
        assertEquals(1, q.homeLayoutRows());
    }

    @Test
    public void homeIsWidgetsFirstUntilTheUserPicksContentFirst() {
        Prefs prefs = new Prefs(new FakePrefs());
        assertEquals(HomeStyle.WIDGETS, prefs.homeStyle());
        prefs.setHomeStyle(HomeStyle.CONTENT);
        assertEquals(HomeStyle.CONTENT, prefs.homeStyle());
        prefs.setHomeStyle("nonsense");
        assertEquals(HomeStyle.WIDGETS, prefs.homeStyle());
    }

    @Test
    public void lastSeenVersionDefaultsEmptyAndRoundTrips() {
        Prefs p = new Prefs(new FakePrefs());
        assertEquals("", p.lastSeenVersion());
        p.setLastSeenVersion("0.8.4");
        assertEquals("0.8.4", p.lastSeenVersion());
        p.setLastSeenVersion(null);
        assertEquals("", p.lastSeenVersion());
    }

    @Test
    public void priorStateDistinguishesFreshFromExistingInstall() {
        FakePrefs fresh = new FakePrefs();
        Prefs first = new Prefs(fresh);
        assertFalse("empty prefs file is a fresh install", first.hasPriorState());
        assertTrue(fresh.contains("fresh_install"));
        assertEquals("", first.lastSeenVersion());
        // CrashGuard creates a Prefs first, MainActivity a second: both see fresh.
        Prefs second = new Prefs(fresh);
        assertFalse("same-launch second Prefs is still fresh", second.hasPriorState());

        FakePrefs existing = new FakePrefs();
        existing.data.put("v", Prefs.SCHEMA);
        existing.data.put("setup_done", true);
        Prefs upgraded = new Prefs(existing);
        assertTrue("existing install with no last_seen_version is prior state", upgraded.hasPriorState());
        assertFalse(existing.contains("fresh_install"));
        assertEquals("", upgraded.lastSeenVersion());

        FakePrefs legacy = new FakePrefs();
        legacy.data.put("silver_default", true);
        assertTrue(new Prefs(legacy).hasPriorState());
    }

    @Test
    public void restoreTransactionIsExcludedAndCommittedCleared() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(f);
        assertEquals("", p.restoreTransaction());
        Map<String, Object> values = new HashMap<>();
        values.put("name", "Ada");
        assertTrue(p.commitRestore(values, "txn-123"));
        assertEquals("txn-123", p.restoreTransaction());
        assertEquals("Ada", p.name());
        assertFalse("restore_txn never appears in backup collection", BackupFormat.collect(p.backupMap()).containsKey("restore_txn"));
        // Generic restoreSettings does not touch the excluded transaction key.
        p.restoreSettings(new HashMap<>());
        assertEquals("txn-123", p.restoreTransaction());
        p.clearRestoreTransaction();
        assertEquals("", p.restoreTransaction());
        assertTrue(p.commitRestore(values, "txn-456"));
        Map<String, Object> old = new HashMap<>();
        old.put("name", "Old");
        assertTrue(p.revertRestore(old));
        assertEquals("", p.restoreTransaction());
        assertEquals("Old", p.name());
        try {
            p.commitRestore(values, "");
            fail("empty transaction id should fail");
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void restoreSettingsRejectsNullKey() {
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(f);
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
}
