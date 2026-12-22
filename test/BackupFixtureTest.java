package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Pins the committed backup v1 compatibility fixtures from 0.9.1 and 0.9.4. The fixtures are real
 * ZIP files under {@code test/fixtures/} generated deterministically by {@code
 * tools/make-backup-fixtures.py}; this test never regenerates them. Any drift in the frozen format,
 * fixture bytes/settings, whitelist, schema handling or restore mapping fails here.
 */
public class BackupFixtureTest {
    private static final Words W = TestStrings.words();
    private static final String FIXTURE_091 = "backup-v1-0.9.1.zip";
    private static final String FIXTURE_094 = "backup-v1-0.9.4.zip";
    private static final String FIXTURE_094_PHOTO = "backup-v1-0.9.4-photo.zip";
    private static final String TILE_094 =
            "tile_art/d170b2634c3f9c5d4db2a44dd4628148ecdd23dc2323598c96104e0de086e517.img";

    private static Set<String> set(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    private static byte[] fixture(String name) throws IOException {
        return Files.readAllBytes(Paths.get("test", "fixtures", name));
    }

    private static BackupFormat.Archive read(byte[] zip) throws Exception {
        return BackupFormat.readArchive(new ByteArrayInputStream(zip));
    }

    private static LinkedHashMap<String, byte[]> entries(byte[] zip) throws IOException {
        LinkedHashMap<String, byte[]> out = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buf = new byte[1024];
                int n;
                while ((n = in.read(buf)) != -1) if (n > 0) bytes.write(buf, 0, n);
                out.put(entry.getName(), bytes.toByteArray());
            }
        }
        return out;
    }

    private static byte[] zip(LinkedHashMap<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream archive = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                ZipEntry entry = new ZipEntry(e.getKey());
                entry.setTime(0L);
                archive.putNextEntry(entry);
                archive.write(e.getValue());
                archive.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static String entriesText(byte[] zip, String name) throws IOException {
        byte[] data = entries(zip).get(name);
        assertNotNull("fixture entry missing: " + name, data);
        return new String(data, StandardCharsets.UTF_8);
    }

    private static BackupFormat.Invalid assertInvalid(byte[] zip) throws Exception {
        try {
            read(zip);
            fail("archive should have been rejected");
            return null;
        } catch (BackupFormat.Invalid e) {
            return e;
        }
    }

    private static Map<String, Object> expected091() {
        TreeMap<String, Object> m = new TreeMap<>();
        m.put("ambient", true);
        m.put("app_names", "com.example.solo|Solo % 100\ncom.example.two|Two, 2");
        m.put("apps_below", true);
        m.put("apps_sort", "manual");
        m.put("calm", true);
        m.put("clock", true);
        m.put("folders", "fun|Fun % 100|com.example.one,com.example.two");
        m.put("glass", false);
        m.put("glass_strength", 2);
        m.put("hidden", set("com.example.hidden"));
        m.put("home_layout", "f:fun\na:com.example.solo");
        m.put("home_layout_rows", 2);
        m.put("home_rows", "recent,apps");
        m.put("home_style", "content");
        m.put("layout_size", "cozy");
        m.put("look", "oled");
        m.put("motion", false);
        m.put("name", "Ada ✓ 100%");
        m.put("names_mode", "always");
        m.put("now_playing_chip", false);
        m.put("offline", false);
        m.put("order", "com.example.one,com.example.two,com.example.hidden,com.example.solo");
        m.put("perf", 2);
        m.put("photo", false);
        m.put("posters", 1);
        m.put("setup_done", true);
        m.put("sound", true);
        m.put("stage", true);
        m.put("status_mode", "alerts");
        m.put("temp_unit", "c");
        m.put("tile_shape", "squircle");
        m.put("wallpaper", 3);
        m.put("weather", true);
        m.put("widget_off", "music");
        m.put("widget_order", "weather,upnext");
        return m;
    }

    private static String profiles094() {
        return "me|Alex|adult|com.example.one%2Ccom.example.two%2Ccom.example.hidden|"
                + "com.example.hidden|fun%7CFun %25 100%7Ccom.example.one|content|cozy|4|Hello ✓\n"
                + "kid1|Kids|kid|com.kid.one|||widgets|compact|1|Hi";
    }

    private static Map<String, Object> expected094() {
        TreeMap<String, Object> m = new TreeMap<>();
        m.put("active_profile", "me");
        m.put("ambient", true);
        m.put("clock", false);
        m.put("language", "en");
        m.put("motion", true);
        m.put("offline", false);
        m.put("p.kid1.home_style", "widgets");
        m.put("p.kid1.kid_allowed", set("com.kid.one"));
        m.put("p.kid1.layout_size", "compact");
        m.put("p.kid1.locked", set("com.kid.one"));
        m.put("p.kid1.name", "Hi");
        m.put("p.kid1.order", "com.kid.one");
        m.put("p.kid1.wallpaper", 1);
        m.put("p.me.app_names", "com.example.one|One % 100");
        m.put("p.me.apps_below", false);
        m.put("p.me.apps_sort", "az");
        m.put("p.me.calm", true);
        m.put("p.me.folders", "fun|Fun % 100|com.example.one");
        m.put("p.me.glass", false);
        m.put("p.me.glass_strength", 2);
        m.put("p.me.hidden", set("com.example.hidden"));
        m.put("p.me.home_layout", "f:fun\na:com.example.two");
        m.put("p.me.home_layout_rows", 2);
        m.put("p.me.home_rows", "continue,recent,apps");
        m.put("p.me.home_style", "content");
        m.put("p.me.layout_size", "cozy");
        m.put("p.me.look", "oled");
        m.put("p.me.name", "Hello ✓");
        m.put("p.me.now_playing_chip", false);
        m.put("p.me.order", "com.example.one,com.example.two,com.example.hidden");
        m.put("p.me.posters", 1);
        m.put("p.me.tile_shape", "squircle");
        m.put("p.me.wallpaper", 4);
        m.put("p.me.widget_off", "music");
        m.put("p.me.widget_order", "weather,upnext");
        m.put("perf", 1);
        m.put("photo", true);
        m.put("profiles", profiles094());
        m.put("setup_done", true);
        m.put("sound", true);
        m.put("stage", false);
        m.put("status_mode", "all");
        m.put("temp_unit", "auto");
        m.put("update_check", true);
        m.put("weather", true);
        return m;
    }

    @Test
    public void fixture091IsCanonicalSchema3AndRestoresLegacyBaseKeysIntoMe() throws Exception {
        byte[] bytes = fixture(FIXTURE_091);
        BackupFormat.Archive archive = read(bytes);
        assertEquals(1, archive.manifest.format);
        assertEquals("0.9.1", archive.manifest.app);
        assertEquals(3, archive.manifest.schema);
        assertTrue(archive.manifest.assets.isEmpty());
        assertNull(archive.photo);
        assertTrue(archive.tileArt.isEmpty());
        assertEquals(expected091(), archive.settings);
        assertFalse(archive.settings.containsKey("profiles"));
        assertFalse(archive.settings.containsKey("active_profile"));
        BackupFormat.checkSchema(archive.manifest, Prefs.SCHEMA);

        String manifest = entriesText(bytes, BackupFormat.MANIFEST);
        String settings = entriesText(bytes, BackupFormat.SETTINGS);
        assertEquals("format=1\napp=0.9.1\nschema=3\n", manifest);
        assertEquals(settings, BackupFormat.encodeSettings(archive.settings));
        assertEquals(archive.settings, BackupFormat.decodeSettings(settings));

        Map<String, Object> normalized =
                RestoreSettings.normalize(W, archive.settings, archive.manifest.schema);
        assertEquals("f:fun\na:com.example.solo", normalized.get("p.me.home_layout"));
        assertEquals(set("com.example.hidden"), normalized.get("p.me.hidden"));
        assertEquals("oled", normalized.get("p.me.look"));
        assertEquals("squircle", normalized.get("p.me.tile_shape"));
        assertFalse(normalized.containsKey("home_layout"));
        assertFalse(normalized.containsKey("name"));
        assertFalse(normalized.containsKey("order"));
        assertEquals(true, normalized.get("setup_done"));
        assertEquals(2, normalized.get("perf"));

        FakePrefs f = new FakePrefs();
        f.data.put("v", Prefs.SCHEMA);
        f.data.put("p.me.pin_hash", "pbkdf2-sha256$10000$aa$bb");
        f.data.put("restore_txn", "old-txn");
        f.data.put("net_receipt", "old-receipt");
        f.data.put("crashes", "1,2");
        f.data.put("recent", "com.old:7");
        f.data.put("weather_json", "{}");
        f.data.put("weather_key", "key");
        f.data.put("weather_at", 99L);
        f.data.put("place_pinned", "{\"c\":1}");
        f.data.put("asked_listings", true);
        f.data.put("last_seen_version", "0.9.0");
        f.data.put("fresh_install", true);
        Prefs prefs = new Prefs(W, f);
        prefs.restoreSettings(archive.settings);

        assertEquals("Ada ✓ 100%", prefs.name());
        assertEquals(
                "com.example.one,com.example.two,com.example.hidden,com.example.solo",
                prefs.order());
        assertEquals(set("com.example.hidden"), prefs.hidden());
        assertEquals("fun|Fun % 100|com.example.one,com.example.two", prefs.folders());
        assertEquals("com.example.solo|Solo % 100\ncom.example.two|Two, 2", prefs.appNames());
        assertEquals("f:fun\na:com.example.solo", prefs.homeLayout());
        assertEquals(2, prefs.homeLayoutRows());
        assertEquals("recent,apps", prefs.homeRows());
        assertEquals("content", prefs.homeStyle());
        assertEquals("cozy", prefs.layoutSize());
        assertEquals(3, prefs.wallpaper());
        assertEquals("oled", prefs.look());
        assertEquals("squircle", prefs.tileShape());
        assertTrue(prefs.appsBelow());
        assertEquals("manual", prefs.appsSort());
        assertFalse(prefs.glass());
        assertEquals(2, prefs.glassStrength());
        assertTrue(prefs.calm());
        assertFalse(prefs.nowPlayingChip());
        assertEquals("weather,upnext", prefs.widgetOrder());
        assertEquals("music", prefs.widgetOff());
        assertEquals(Prefs.POSTERS_UNMETERED, prefs.postersMode());
        assertTrue(prefs.setupDone());
        assertTrue(prefs.weather());
        assertFalse(prefs.offline());
        assertEquals(2, prefs.perf());
        assertEquals("c", prefs.tempUnit());
        assertEquals("always", prefs.namesMode());
        assertEquals("alerts", prefs.statusMode());
        assertFalse(prefs.motion());
        assertTrue(prefs.sound());
        assertTrue(prefs.stage());
        assertTrue(prefs.ambient());
        assertTrue(prefs.clock());
        assertFalse(prefs.hasPhoto());
        assertEquals("me", prefs.activeProfile());
        assertEquals(1, prefs.profiles().size());

        assertEquals("pbkdf2-sha256$10000$aa$bb", f.getString("p.me.pin_hash", ""));
        assertEquals("old-txn", f.getString("restore_txn", ""));
        assertEquals("old-receipt", f.getString("net_receipt", ""));
        assertEquals("1,2", f.getString("crashes", ""));
        assertEquals("com.old:7", f.getString("recent", ""));
        assertEquals("{}", f.getString("weather_json", ""));
        assertEquals("key", f.getString("weather_key", ""));
        assertEquals(99L, f.getLong("weather_at", 0L));
        assertEquals("{\"c\":1}", f.getString("place_pinned", ""));
        assertTrue(f.getBoolean("asked_listings", false));
        assertEquals("0.9.0", f.getString("last_seen_version", ""));
        assertTrue(f.contains("fresh_install"));
        Map<String, Object> collected = BackupFormat.collect(prefs.backupMap());
        for (String excluded :
                new String[] {
                    "p.me.pin_hash",
                    "restore_txn",
                    "net_receipt",
                    "crashes",
                    "recent",
                    "weather_json",
                    "weather_key",
                    "weather_at",
                    "place_pinned",
                    "asked_listings",
                    "last_seen_version",
                    "fresh_install"
                }) assertFalse(excluded, collected.containsKey(excluded));
    }

    @Test
    public void fixture094IsCanonicalSchema4WithProfilesAndAssets() throws Exception {
        byte[] bytes = fixture(FIXTURE_094);
        BackupFormat.Archive archive = read(bytes);
        assertEquals(1, archive.manifest.format);
        assertEquals("0.9.4", archive.manifest.app);
        assertEquals(4, archive.manifest.schema);
        assertEquals(Arrays.asList(BackupFormat.PHOTO, TILE_094), archive.manifest.assets);
        assertEquals(expected094(), archive.settings);
        assertNotNull(archive.photo);
        assertTrue(archive.photo.length > 0);
        assertEquals(1, archive.tileArt.size());
        assertTrue(archive.tileArt.containsKey(TILE_094));
        assertArrayEquals(archive.photo, archive.tileArt.get(TILE_094));
        BackupFormat.checkSchema(archive.manifest, Prefs.SCHEMA);
        assertTrue(Profiles.isCanonical(W, profiles094()));

        String manifest = entriesText(bytes, BackupFormat.MANIFEST);
        String settings = entriesText(bytes, BackupFormat.SETTINGS);
        assertEquals(
                "format=1\napp=0.9.4\nschema=4\nasset=photo.jpg\nasset=" + TILE_094 + "\n",
                manifest);
        assertEquals(settings, BackupFormat.encodeSettings(archive.settings));
        assertEquals(archive.settings, BackupFormat.decodeSettings(settings));
        for (String key : archive.settings.keySet()) {
            assertFalse(key, key.toLowerCase().contains("pin"));
            assertFalse(
                    key,
                    key.equals("restore_txn")
                            || key.equals("net_receipt")
                            || key.equals("crashes")
                            || key.equals("recent")
                            || key.equals("weather_json")
                            || key.equals("weather_key")
                            || key.equals("weather_at")
                            || key.equals("place_pinned")
                            || key.equals("asked_listings")
                            || key.equals("last_seen_version")
                            || key.equals("fresh_install")
                            || key.equals("v"));
        }

        Map<String, Object> normalized =
                RestoreSettings.normalize(W, archive.settings, archive.manifest.schema);
        assertEquals(archive.settings, normalized);

        FakePrefs f = new FakePrefs();
        f.data.put("v", Prefs.SCHEMA);
        f.data.put("p.me.pin_hash", "me-secret-pin");
        f.data.put("p.kid1.pin_hash", "kid-secret-pin");
        f.data.put("restore_txn", "old-txn");
        f.data.put("net_receipt", "old-receipt");
        f.data.put("crashes", "3,4");
        f.data.put("recent", "com.old:8");
        Prefs prefs = new Prefs(W, f);
        prefs.restoreSettings(normalized);

        assertEquals("me", prefs.activeProfile());
        assertEquals(2, prefs.profiles().size());
        Profiles.Profile me = prefs.currentProfile();
        assertEquals("me", me.id);
        assertEquals("Alex", me.name);
        assertEquals(Profiles.Kind.ADULT, me.kind);
        assertEquals("Hello ✓", prefs.name());
        assertEquals("com.example.one,com.example.two,com.example.hidden", prefs.order());
        assertEquals(set("com.example.hidden"), prefs.hidden());
        assertEquals("fun|Fun % 100|com.example.one", prefs.folders());
        assertEquals("com.example.one|One % 100", prefs.appNames());
        assertEquals("f:fun\na:com.example.two", prefs.homeLayout());
        assertEquals(2, prefs.homeLayoutRows());
        assertEquals("continue,recent,apps", prefs.homeRows());
        assertEquals("content", prefs.homeStyle());
        assertEquals("cozy", prefs.layoutSize());
        assertEquals(4, prefs.wallpaper());
        assertEquals("oled", prefs.look());
        assertEquals("squircle", prefs.tileShape());
        assertFalse(prefs.appsBelow());
        assertEquals("az", prefs.appsSort());
        assertFalse(prefs.glass());
        assertEquals(2, prefs.glassStrength());
        assertTrue(prefs.calm());
        assertFalse(prefs.nowPlayingChip());
        assertEquals("weather,upnext", prefs.widgetOrder());
        assertEquals("music", prefs.widgetOff());
        assertEquals(Prefs.POSTERS_UNMETERED, prefs.postersMode());
        assertEquals("en", prefs.language());
        assertTrue(prefs.updateCheck());
        assertTrue(prefs.hasPhoto());
        assertTrue(prefs.setupDone());
        assertTrue(prefs.weather());
        assertFalse(prefs.offline());
        assertEquals(1, prefs.perf());
        assertTrue(prefs.sound());
        assertFalse(prefs.stage());
        assertTrue(prefs.ambient());
        assertFalse(prefs.clock());
        assertTrue(prefs.motion());
        assertEquals("all", prefs.statusMode());
        assertEquals("auto", prefs.tempUnit());
        assertEquals(profiles094(), f.getString("profiles", ""));

        Profiles.Profile kid = Profiles.find(prefs.profiles(), "kid1");
        assertNotNull(kid);
        assertEquals("Kids", kid.name);
        assertEquals(Profiles.Kind.KID, kid.kind);
        prefs.setActiveProfile("kid1");
        assertEquals("kid1", prefs.activeProfile());
        assertEquals("Hi", prefs.name());
        assertEquals("com.kid.one", prefs.order());
        assertEquals("widgets", prefs.homeStyle());
        assertEquals("compact", prefs.layoutSize());
        assertEquals(1, prefs.wallpaper());
        assertEquals(set("com.kid.one"), prefs.kidAllowed());
        assertEquals(set("com.kid.one"), prefs.lockedApps());

        assertEquals("me-secret-pin", prefs.pinHash("me"));
        assertEquals("kid-secret-pin", prefs.pinHash("kid1"));
        assertEquals("old-txn", f.getString("restore_txn", ""));
        assertEquals("old-receipt", f.getString("net_receipt", ""));
        assertEquals("3,4", f.getString("crashes", ""));
        assertEquals("com.old:8", f.getString("recent", ""));
        Map<String, Object> collected = BackupFormat.collect(prefs.backupMap());
        assertFalse(collected.containsKey("p.me.pin_hash"));
        assertFalse(collected.containsKey("p.kid1.pin_hash"));
        assertTrue(collected.containsKey("p.kid1.kid_allowed"));
        assertTrue(collected.containsKey("p.kid1.locked"));
    }

    @Test
    public void schema4BackupWithSavedPhotoRestoresTheNewPhotoIndex() throws Exception {
        byte[] bytes = fixture(FIXTURE_094_PHOTO);
        BackupFormat.Archive archive = read(bytes);
        assertEquals(1, archive.manifest.format);
        assertEquals("0.9.4", archive.manifest.app);
        assertEquals(4, archive.manifest.schema);
        assertEquals(11, archive.settings.get("p.me.wallpaper"));
        assertNotNull(archive.photo);

        // The backup's schema moves the old photo index 11 to 16 (five calm looks were added
        // before "Your photo"), in the live key and in the registry copy of it.
        Map<String, Object> normalized = RestoreSettings.normalize(W, archive.settings, 4);
        assertEquals(16, normalized.get("p.me.wallpaper"));
        assertEquals(
                16,
                Profiles.find(Profiles.parse(W, (String) normalized.get("profiles")), "me")
                        .wallpaper);

        FakePrefs f = new FakePrefs();
        Prefs prefs = new Prefs(W, f);
        prefs.restoreSettings(normalized);
        assertTrue(prefs.hasPhoto());
        assertEquals(16, prefs.wallpaper());
        assertEquals("me", prefs.activeProfile());
        assertEquals(16, prefs.currentProfile().wallpaper);
        assertTrue(Profiles.isCanonical(W, f.getString(ProfileKeys.PROFILES, "")));

        // The production apply path commits the archive map with the manifest schema: a raw
        // schema-4 map must come out as the photo, not as calm look 11.
        FakePrefs raw = new FakePrefs();
        Prefs committed = new Prefs(W, raw);
        assertTrue(committed.commitRestore(archive.settings, "txn-photo", 4));
        assertTrue(committed.hasPhoto());
        assertEquals(16, committed.wallpaper());
        assertEquals(16, committed.currentProfile().wallpaper);
    }

    @Test
    public void legacySchema3BackupRestoresThroughThePrepareThenCommitSequence() throws Exception {
        BackupFormat.Archive archive = read(fixture(FIXTURE_091));
        assertEquals(3, archive.manifest.schema);
        // prepare validates and stages the normalized map...
        RestoreSettings.Normalized staged =
                RestoreSettings.normalize(W, archive.settings, archive.manifest.schema);
        FakePrefs f = new FakePrefs();
        Prefs prefs = new Prefs(W, f);
        // ...and apply commits it without normalizing a second time (which used to reject the
        // namespaced keys it had just produced as undeclared).
        assertTrue(prefs.commitRestore(staged, "txn-091", archive.manifest.schema));
        assertEquals("Ada ✓ 100%", prefs.name());
        assertEquals(
                "com.example.one,com.example.two,com.example.hidden,com.example.solo",
                prefs.order());
        assertEquals("fun|Fun % 100|com.example.one,com.example.two", prefs.folders());
        assertEquals(3, prefs.wallpaper());
        assertEquals("me", prefs.activeProfile());
    }

    @Test
    public void craftedMutationsOfTheFixturesAreRejectedOrFlaggedNewer() throws Exception {
        byte[] bytes094 = fixture(FIXTURE_094);
        LinkedHashMap<String, byte[]> base = entries(bytes094);
        String manifest = new String(base.get(BackupFormat.MANIFEST), StandardCharsets.UTF_8);
        String settings = new String(base.get(BackupFormat.SETTINGS), StandardCharsets.UTF_8);

        // A future settings schema is rejected by checkSchema as a newer version.
        LinkedHashMap<String, byte[]> newerSchema = new LinkedHashMap<>(base);
        newerSchema.put(
                BackupFormat.MANIFEST,
                manifest.replace("schema=4\n", "schema=6\n").getBytes(StandardCharsets.UTF_8));
        BackupFormat.Archive schema6 = read(zip(newerSchema));
        try {
            BackupFormat.checkSchema(schema6.manifest, Prefs.SCHEMA);
            fail("schema 6 should be rejected as newer");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.newer);
            assertTrue(e.getMessage().contains("newer version"));
        }

        // A future archive format is rejected by readArchive as a newer version.
        LinkedHashMap<String, byte[]> newerFormat = new LinkedHashMap<>(base);
        newerFormat.put(
                BackupFormat.MANIFEST,
                "format=2\napp=9.9.9\nschema=5\n".getBytes(StandardCharsets.UTF_8));
        BackupFormat.Invalid format2 = assertInvalid(zip(newerFormat));
        assertTrue(format2.newer);
        assertTrue(format2.getMessage().contains("newer version"));

        // Crafted settings carrying excluded or unknown keys never reach restore.
        for (String injected :
                new String[] {
                    "p.me.pin_hash=s:deadbeef\n",
                    "p.kid1.pin_hash=s:deadbeef\n",
                    "restore_txn=s:evil\n",
                    "net_receipt=s:entry\n",
                    "crashes=s:1\n",
                    "recent=s:x\n",
                    "weather_json=s:x\n",
                    "asked_listings=b:true\n",
                    "p.me.unknown=s:x\n"
                }) {
            LinkedHashMap<String, byte[]> bad = new LinkedHashMap<>(base);
            bad.put(BackupFormat.SETTINGS, (settings + injected).getBytes(StandardCharsets.UTF_8));
            BackupFormat.Invalid error = assertInvalid(zip(bad));
            assertTrue(injected, error.getMessage().contains("valid"));
            assertFalse(
                    injected,
                    BackupFormat.allowedKey(injected.substring(0, injected.indexOf('='))));
        }

        // An unexpected/traversal archive entry is unsafe.
        LinkedHashMap<String, byte[]> traversal = new LinkedHashMap<>(base);
        traversal.put("../evil", new byte[] {1});
        BackupFormat.Invalid unsafe = assertInvalid(zip(traversal));
        assertTrue(unsafe.getMessage().contains("unsafe"));

        // Structural damage is rejected without throwing anything but the typed errors.
        byte[] truncated = Arrays.copyOf(bytes094, 20);
        try {
            read(truncated);
            fail("truncated fixture should fail");
        } catch (BackupFormat.Invalid | IOException expected) {
        }
        byte[] bytes091 = fixture(FIXTURE_091);
        try {
            read(Arrays.copyOf(bytes091, bytes091.length / 2));
            fail("truncated 0.9.1 fixture should fail");
        } catch (BackupFormat.Invalid | IOException expected) {
        }

        // A 0.9.1 fixture with a newer schema is accepted as schema 3, then rejected by checkSchema
        // when the manifest is changed to a future schema.
        LinkedHashMap<String, byte[]> base091 = entries(bytes091);
        base091.put(
                BackupFormat.MANIFEST,
                "format=1\napp=0.9.1\nschema=6\n".getBytes(StandardCharsets.UTF_8));
        BackupFormat.Archive future091 = read(zip(base091));
        try {
            BackupFormat.checkSchema(future091.manifest, Prefs.SCHEMA);
            fail("fixture with future schema should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.newer);
        }
    }

    @Test
    public void legacy084PrefsMapUpgradesThroughPrefsMigrationToSchema5() {
        FakePrefs f = new FakePrefs();
        f.data.put("v", 2);
        f.data.put("wallpaper", 3);
        f.data.put("photo", false);
        f.data.put("name", "Niluka");
        f.data.put("order", "com.a,com.b,com.hidden");
        f.data.put("hidden", set("com.hidden"));
        f.data.put("home_rows", 2);
        f.data.put("home_style", "widgets");
        f.data.put("layout_size", "compact");
        f.data.put("apps_below", false);
        f.data.put("apps_sort", "az");
        f.data.put("now_playing_chip", false);
        f.data.put("glass", false);
        f.data.put("glass_strength", 1);
        f.data.put("calm", false);
        f.data.put("widget_order", "weather,upnext");
        f.data.put("widget_off", "music");
        f.data.put("posters", 2);
        f.data.put("weather", true);
        f.data.put("offline", false);
        f.data.put("temp_unit", "c");
        f.data.put("perf", 2);
        f.data.put("motion", false);
        f.data.put("sound", false);
        f.data.put("stage", true);
        f.data.put("ambient", true);
        f.data.put("clock", false);
        f.data.put("setup_done", false);
        f.data.put("setup_step", 4);
        f.data.put("asked_listings", true);
        f.data.put("crashes", "100,200");
        f.data.put("recent", "com.a:123");
        f.data.put("weather_json", "{}");
        f.data.put("weather_key", "k");
        f.data.put("weather_at", 99L);
        f.data.put("place_pinned", "{\"c\":1}");
        f.data.put("last_seen_version", "0.8.3");
        f.data.put("silver_default", true);

        PrefsMigration.Plan plan = PrefsMigration.plan(W, 2, new HashMap<>(f.data));
        assertFalse(plan.isEmpty());
        assertEquals(Prefs.SCHEMA, plan.puts.get("v"));
        assertEquals("me", plan.puts.get("active_profile"));
        assertEquals("a:com.a\na:com.b", plan.puts.get("p.me.home_layout"));
        assertEquals(2, plan.puts.get("p.me.home_layout_rows"));
        assertTrue(plan.removes.contains("order"));
        assertTrue(plan.removes.contains("hidden"));
        assertTrue(plan.removes.contains("home_rows"));
        assertFalse(plan.removes.contains("weather"));
        assertFalse(plan.puts.containsKey("weather"));

        Prefs p = new Prefs(W, f);
        assertEquals(Prefs.SCHEMA, f.getInt("v", 0));
        assertEquals("me", f.getString("active_profile", ""));
        assertTrue(Profiles.isCanonical(W, f.getString("profiles", "")));
        Profiles.Profile me = p.currentProfile();
        assertEquals("me", me.id);
        assertEquals("Me", me.name);
        assertEquals(Profiles.Kind.ADULT, me.kind);
        assertEquals("com.a,com.b,com.hidden", me.order);
        assertEquals(set("com.hidden"), me.hidden);
        assertEquals("widgets", me.homeStyle);
        assertEquals("compact", me.layoutSize);
        assertEquals(3, me.wallpaper);
        assertEquals("Niluka", me.greeting);
        assertEquals("Niluka", p.name());
        assertEquals("com.a,com.b,com.hidden", p.order());
        assertEquals(set("com.hidden"), p.hidden());
        assertEquals("a:com.a\na:com.b", p.homeLayout());
        assertEquals(2, p.homeLayoutRows());
        assertEquals("widgets", p.homeStyle());
        assertEquals("compact", p.layoutSize());
        assertEquals(3, p.wallpaper());
        assertFalse(p.appsBelow());
        assertEquals("az", p.appsSort());
        assertFalse(p.nowPlayingChip());
        assertFalse(p.glass());
        assertEquals(1, p.glassStrength());
        assertFalse(p.calm());
        assertEquals("weather,upnext", p.widgetOrder());
        assertEquals("music", p.widgetOff());
        assertEquals(Prefs.POSTERS_ANY, p.postersMode());
        assertTrue(p.weather());
        assertFalse(p.offline());
        assertEquals("c", p.tempUnit());
        assertEquals(2, p.perf());
        assertFalse(p.motion());
        assertFalse(p.sound());
        assertTrue(p.stage());
        assertTrue(p.ambient());
        assertFalse(p.clock());
        assertFalse(p.setupDone());
        assertEquals(4, p.setupStep());
        assertFalse(p.hasPhoto());
        assertEquals("continue,apps", p.homeRows());
        assertEquals("", p.appNames());
        assertEquals("", p.folders());

        for (String removed :
                new String[] {
                    "order",
                    "hidden",
                    "wallpaper",
                    "name",
                    "home_rows",
                    "home_style",
                    "layout_size",
                    "apps_below",
                    "apps_sort",
                    "now_playing_chip",
                    "glass",
                    "glass_strength",
                    "calm",
                    "widget_order",
                    "widget_off",
                    "posters",
                    "home_layout_rows"
                }) assertFalse("base key removed: " + removed, f.contains(removed));

        assertTrue(f.getBoolean("asked_listings", false));
        assertEquals("100,200", f.getString("crashes", ""));
        assertEquals("com.a:123", f.getString("recent", ""));
        assertEquals("{}", f.getString("weather_json", ""));
        assertEquals("k", f.getString("weather_key", ""));
        assertEquals(99L, f.getLong("weather_at", 0L));
        assertEquals("{\"c\":1}", f.getString("place_pinned", ""));
        assertEquals("0.8.3", f.getString("last_seen_version", ""));
        assertTrue(f.contains("silver_default"));
        HashMap<String, Object> after = new HashMap<>(f.data);
        Prefs again = new Prefs(W, f);
        assertEquals("current schema migration is idempotent", after, f.data);
        assertEquals("Niluka", again.name());
    }
}
