package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class BackupFormatTest {
    private static final Words W = TestStrings.words();
    private static Set<String> set(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    private static String tileEntry(long seed) {
        return BackupFormat.TILE_ENTRY_PREFIX
                + String.format(Locale.ROOT, "%064x", seed)
                + TileArtFiles.EXT;
    }

    private static Map<String, Object> sampleSettings() {
        TreeMap<String, Object> map = new TreeMap<>();
        ArrayList<Profiles.Profile> profiles = new ArrayList<>();
        profiles.add(new Profiles.Profile(W, "me", "Me", Profiles.Kind.ADULT));
        profiles.add(new Profiles.Profile(W, "kid1", "Kids", Profiles.Kind.KID));
        map.put("active_profile", "me");
        map.put("profiles", Profiles.encode(W, profiles));
        map.put("ambient", Boolean.FALSE);
        map.put("clock", Boolean.FALSE);
        map.put("motion", Boolean.TRUE);
        map.put("names_mode", "always");
        map.put("offline", Boolean.TRUE);
        map.put("perf", 2);
        map.put("photo", Boolean.TRUE);
        map.put("preview_width", 3840);
        map.put("setup_done", Boolean.TRUE);
        map.put("setup_step", 7);
        map.put("sound", Boolean.FALSE);
        map.put("stage", Boolean.FALSE);
        map.put("status_mode", "alerts");
        map.put("temp_unit", "c");
        map.put("update_check", Boolean.TRUE);
        map.put("weather", Boolean.TRUE);
        map.put("p.me.app_names", "pkg|Name\nother|Na=me");
        map.put("p.me.apps_below", Boolean.FALSE);
        map.put("p.me.apps_sort", "az");
        map.put("p.me.calm", Boolean.TRUE);
        map.put("p.me.folders", "f1|Fun % 100\nline2");
        map.put("p.me.glass", Boolean.TRUE);
        map.put("p.me.glass_strength", 2);
        map.put("p.me.hidden", set("pack.one", "pack.two"));
        map.put("p.me.home_layout", "a:one\nf:fun");
        map.put("p.me.home_layout_rows", 2);
        map.put("p.me.home_rows", "continue,recent,apps");
        map.put("p.me.home_style", "content");
        map.put("p.me.layout_size", "cozy");
        map.put("p.me.look", "oled");
        map.put("p.me.name", "Ada\n=100% ✓ 日本語 🚀");
        map.put("p.me.now_playing_chip", Boolean.FALSE);
        map.put("p.me.order", "pkg.one,pkg.two");
        map.put("p.me.posters", 1);
        map.put("p.me.tile_shape", "squircle");
        map.put("p.me.wallpaper", 3);
        map.put("p.me.widget_off", "inputs,music");
        map.put("p.me.widget_order", "weather,upnext");
        map.put("p.kid1.home_style", "widgets");
        map.put("p.kid1.kid_allowed", set("pack.one"));
        map.put("p.kid1.locked", set("pack.two"));
        map.put("p.kid1.name", "Kid ✓");
        map.put("p.kid1.wallpaper", 5);
        return map;
    }

    private static byte[] archive(
            String version,
            int schema,
            String settingsText,
            byte[] photo,
            Map<String, byte[]> tileArt,
            List<String> listedAssets)
            throws Exception {
        BackupFormat.Manifest manifest = BackupFormat.manifest(version, schema, listedAssets);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BackupFormat.writeArchive(out, manifest, settingsText, photo, tileArt);
        return out.toByteArray();
    }

    private static byte[] validArchive(String settingsText, byte[] photo, Map<String, byte[]> tiles)
            throws Exception {
        List<String> assets = new ArrayList<>();
        if (photo != null) assets.add(BackupFormat.PHOTO);
        assets.addAll(tiles.keySet());
        return archive("0.8.4", Prefs.SCHEMA, settingsText, photo, tiles, assets);
    }

    private static byte[] withDuplicateSettingsName(byte[] archive) {
        byte[] from = BackupFormat.SETTINGS.getBytes(StandardCharsets.UTF_8);
        byte[] to = BackupFormat.MANIFEST.getBytes(StandardCharsets.UTF_8);
        byte[] out = archive.clone();
        outer:
        for (int i = 0; i + from.length <= out.length; i++) {
            for (int j = 0; j < from.length; j++) if (out[i + j] != from[j]) continue outer;
            System.arraycopy(to, 0, out, i, to.length);
        }
        return out;
    }

    private static byte[] rawZip(List<String> names, List<byte[]> values) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < names.size(); i++) {
                zip.putNextEntry(new ZipEntry(names.get(i)));
                if (values != null && i < values.size() && values.get(i) != null)
                    zip.write(values.get(i));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static BackupFormat.Invalid assertInvalid(byte[] archive) throws Exception {
        try {
            BackupFormat.readArchive(new ByteArrayInputStream(archive));
            fail("archive should have been rejected");
            return null;
        } catch (BackupFormat.Invalid e) {
            return e;
        }
    }

    // ---- whitelist and settings codec ----

    @Test
    public void whitelistIsExplicitAndExcludesSensitiveOrTransientKeys() {
        HashSet<String> expected =
                new HashSet<>(
                        Arrays.asList(
                                "active_profile",
                                "ambient",
                                "app_names",
                                "apps_below",
                                "apps_sort",
                                "calm",
                                "clock",
                                "folders",
                                "glass",
                                "glass_strength",
                                "high_contrast",
                                "language",
                                "hidden",
                                "home_layout",
                                "home_layout_rows",
                                "home_rows",
                                "home_style",
                                "icon_pack",
                                "layout_size",
                                "look",
                                "motion",
                                "name",
                                "names_mode",
                                "now_playing_chip",
                                "offline",
                                "order",
                                "perf",
                                "photo",
                                "posters",
                                "preview_width",
                                "profiles",
                                "screensaver_details",
                                "setup_done",
                                "setup_step",
                                "sound",
                                "stage",
                                "status_mode",
                                "temp_unit",
                                "text_size",
                                "tile_shape",
                                "update_check",
                                "wallpaper",
                                "weather",
                                "widget_off",
                                "widget_order",
                                "widget_sizes"));
        assertEquals(expected, BackupFormat.allowedKeys());
        assertTrue(BackupFormat.allowedKey("p.me.order"));
        assertEquals(BackupFormat.Kind.BOOLEAN, BackupFormat.kindOf("p.me.glass"));
        assertEquals(BackupFormat.Kind.INTEGER, BackupFormat.kindOf("p.kid-1.wallpaper"));
        assertEquals(BackupFormat.Kind.STRING, BackupFormat.kindOf("p.me.icon_pack"));
        assertEquals(BackupFormat.Kind.STRING_SET, BackupFormat.kindOf("p.kid_1.kid_allowed"));
        assertEquals(BackupFormat.Kind.STRING_SET, BackupFormat.kindOf("p.kid_1.locked"));
        for (String key :
                new String[] {
                    "v", "silver_default", "scene_app_packages", "crashes", "recent",
                    "weather_json", "weather_key", "weather_at", "place_pinned", "asked_listings",
                    "last_seen_version", "pin_hash", "pin", "signing_key", "restore_txn",
                    "fresh_install", "p.me.pin_hash", "p.me.pin", "p.me.pin_code", "p..order",
                    "p.ME.order", "p.me.", "p.me.unknown", "p.me.order.extra", "pr.me.order",
                    "p.me/order", "p.me.perf"
                }) assertFalse(key, BackupFormat.allowedKey(key));
        for (String key :
                new String[] {
                    "p.me.pin_hash",
                    "p.me.pin",
                    "p..order",
                    "p.ME.order",
                    "p.me.",
                    "p.me.unknown",
                    "p.me.order.extra"
                }) assertNull(key, BackupFormat.kindOf(key));

        HashMap<String, Object> all = new HashMap<>(sampleSettings());
        all.put("crashes", "123");
        all.put("recent", "pkg:1");
        all.put("weather_json", "{\"secret\":true}");
        all.put("weather_key", "key");
        all.put("weather_at", 99L);
        all.put("place_pinned", "Colombo");
        all.put("asked_listings", true);
        all.put("last_seen_version", "0.8.3");
        all.put("pin_hash", "deadbeef");
        all.put("p.me.pin_hash", "deadbeef");
        all.put("p.kid1.pin_hash", "deadbeef");
        all.put("signing_key", "secret-key");
        all.put("restore_txn", "active-txn");
        all.put("fresh_install", true);
        all.put("p.Bad.order", "crafted");
        Map<String, Object> collected = BackupFormat.collect(all);
        assertEquals(sampleSettings(), collected);
        for (String forbidden : all.keySet())
            if (!sampleSettings().containsKey(forbidden)) {
                assertFalse(forbidden, collected.containsKey(forbidden));
            }
    }

    @Test
    public void settingsRoundTripHandlesEscapingUnicodeAndEdgeSets() throws Exception {
        Map<String, Object> map = sampleSettings();
        map.put("p.me.hidden", set("pack.one", "a,b", "line\nbreak", "✓ 日本語", ""));
        String text = BackupFormat.encodeSettings(map);
        assertTrue(text.endsWith("\n"));
        assertTrue(text.contains("p.me.name=s:"));
        assertFalse("raw newline inside value", text.contains("Ada\n"));
        assertFalse(text.contains("\r"));
        assertTrue(text.contains("%0A"));
        assertTrue(text.contains("%3D"));
        assertTrue(text.contains("%25"));
        assertFalse(text.contains("✓"));
        Map<String, Object> decoded = BackupFormat.decodeSettings(text);
        assertEquals(map, decoded);
        assertEquals(text, BackupFormat.encodeSettings(decoded));

        Map<String, Object> emptySet = new TreeMap<>();
        emptySet.put("p.me.hidden", new HashSet<String>());
        Map<String, Object> oneEmpty = new TreeMap<>();
        oneEmpty.put("p.me.hidden", set(""));
        String a = BackupFormat.encodeSettings(emptySet);
        String b = BackupFormat.encodeSettings(oneEmpty);
        assertNotEquals(a, b);
        assertEquals(emptySet, BackupFormat.decodeSettings(a));
        assertEquals(oneEmpty, BackupFormat.decodeSettings(b));
        assertEquals(emptySet, BackupFormat.decodeSettings(BackupFormat.encodeSettings(emptySet)));
    }

    @Test
    public void emptySettingsTextIsValid() throws Exception {
        assertTrue(BackupFormat.decodeSettings("").isEmpty());
        assertEquals("", BackupFormat.encodeSettings(new TreeMap<>()));
    }

    @Test
    public void malformedSettingsAreRejected() {
        String[] bad = {
            "name",
            "=s:x\n",
            "name=s:ok\nname=b:true\n",
            "crash=s:x\n",
            "pin_hash=s:x\n",
            "name=i:1\n",
            "clock=b:yes\n",
            "name=s:bad%2\n",
            "name=s:%FF\n",
            "name=s:%3d\n",
            "name=s:%41\n",
            "perf=i:+1\n",
            "perf=i:01\n",
            "\nname=s:a\n",
            "name=s:a\n\n",
            "name=s:a",
            "name=s:a\nclock=b:true\n",
            "name=s:a\r\n",
            "hidden=S:2:a\n",
            "hidden=S:2:b,a\n",
            "hidden=S:2:a,a\n",
            "hidden=S:1:a,b\n",
            "hidden=S:01:a\n",
            "name=é\n",
            "v=i:3\n",
            "p.me.pin_hash=s:deadbeef\n",
            "p.me.pin=s:x\n",
            "p.ME.order=s:a\n",
            "p..order=s:a\n",
            "p.me.unknown=s:a\n",
            "p.me.order.extra=s:a\n",
            "p.me.order=i:1\n",
            "p.me.glass=s:yes\n",
            "p.me/order=s:a\n"
        };
        for (String text : bad) {
            try {
                BackupFormat.decodeSettings(text);
                fail("should reject: " + text.replace("\n", "\\n"));
            } catch (BackupFormat.Invalid expected) {
            }
        }
    }

    @Test
    public void overCapSettingsTextIsRejected() {
        StringBuilder huge = new StringBuilder("p.me.name=s:");
        for (int i = 0; i < BackupFormat.MAX_PREFS_BYTES; i++) huge.append('a');
        try {
            BackupFormat.decodeSettings(huge.toString());
            fail("over-cap decode should fail");
        } catch (BackupFormat.Invalid expected) {
        }
        Map<String, Object> map = new TreeMap<>();
        map.put("p.me.name", huge.substring("p.me.name=s:".length()));
        try {
            BackupFormat.encodeSettings(map);
            fail("over-cap encode should fail");
        } catch (BackupFormat.Invalid expected) {
            assertTrue(expected.getMessage().contains("too large"));
        }
    }

    @Test
    public void encodeRejectsUnknownOrMistypedSettings() {
        Map<String, Object> unknown = new TreeMap<>();
        unknown.put("p.me.pin_hash", "x");
        try {
            BackupFormat.encodeSettings(unknown);
            fail("unknown key should fail");
        } catch (BackupFormat.Invalid expected) {
        }
        Map<String, Object> unknownPin = new TreeMap<>();
        unknownPin.put("pin_hash", "x");
        try {
            BackupFormat.encodeSettings(unknownPin);
            fail("legacy pin key should fail");
        } catch (BackupFormat.Invalid expected) {
        }
        Map<String, Object> wrongType = new TreeMap<>();
        wrongType.put("p.me.glass", "yes");
        try {
            BackupFormat.encodeSettings(wrongType);
            fail("wrong type should fail");
        } catch (BackupFormat.Invalid expected) {
        }
        HashMap<String, Object> nullKey = new HashMap<>();
        nullKey.put(null, "x");
        try {
            BackupFormat.encodeSettings(nullKey);
            fail("null key should fail");
        } catch (BackupFormat.Invalid expected) {
        }
        assertNull(BackupFormat.kindOf(null));
    }

    @Test
    public void schemaNewerThanCurrentIsRejectedAsNewerVersion() throws Exception {
        BackupFormat.Manifest equal =
                BackupFormat.manifest("0.8.4", Prefs.SCHEMA, Collections.emptyList());
        BackupFormat.checkSchema(equal, Prefs.SCHEMA);
        BackupFormat.Manifest newer =
                BackupFormat.manifest("0.9.1", Prefs.SCHEMA + 1, Collections.emptyList());
        try {
            BackupFormat.checkSchema(newer, Prefs.SCHEMA);
            fail("newer schema should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.newer);
            assertTrue(e.getMessage().contains("newer version"));
        }
    }

    // ---- manifest ----

    @Test
    public void manifestRoundTripAndNewerFormatRejected() throws Exception {
        List<String> assets = Arrays.asList(BackupFormat.PHOTO, tileEntry(1), tileEntry(2));
        BackupFormat.Manifest manifest = BackupFormat.manifest("0.8.4-rc1", 3, assets);
        String text = BackupFormat.manifestText(manifest);
        BackupFormat.Manifest parsed = BackupFormat.parseManifest(text);
        assertEquals(1, parsed.format);
        assertEquals("0.8.4-rc1", parsed.app);
        assertEquals(3, parsed.schema);
        assertEquals(new TreeSet<>(assets), new TreeSet<>(parsed.assets));

        try {
            BackupFormat.parseManifest("format=2\napp=1.0.0\nschema=3\n");
            fail("newer format should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.newer);
            assertTrue(e.getMessage().contains("newer version"));
        }
        String[] bad = {
            "",
            "app=1.0.0\nschema=3\n",
            "format=1\nschema=3\n",
            "format=1\napp=1.0.0\n",
            "format=0\napp=1.0.0\nschema=3\n",
            "format=x\napp=1.0.0\nschema=3\n",
            "format=1\napp=1.0.0\napp=1.0.0\nschema=3\n",
            "format=1\napp=1.0.0\nschema=0\n",
            "format=1\napp=1.0.0\nschema=3\nextra=1\n",
            "format=1\napp=1.0.0\nschema=3\nasset=../evil\n",
            "format=1\napp=1.0.0\nschema=3\nasset=photo.jpg\nasset=photo.jpg\n",
            "format=1\napp=s:%FF\nschema=3\n",
            "format=1\napp=1.0.0\nschema=3\n\n",
            "format=1\napp=1.0.0\nschema=3",
            "format=1\nschema=3\napp=1.0.0\n",
            "app=1.0.0\nformat=1\nschema=3\n",
            "format=1\napp=1.0.0\nschema=3\nasset=photo.jpg\nasset=evil.jpg\n",
            "format=1\napp=1.0.0\nschema=3\nasset=tile_art/"
                    + String.format(Locale.ROOT, "%064x", 2L)
                    + ".img\nasset=tile_art/"
                    + String.format(Locale.ROOT, "%064x", 1L)
                    + ".img\n",
            "format=1\napp=1.0.0\nschema=3\r\n"
        };
        for (String textBad : bad) {
            try {
                BackupFormat.parseManifest(textBad);
                fail("manifest should fail: " + textBad.replace("\n", "\\n"));
            } catch (BackupFormat.Invalid expected) {
            }
        }
    }

    @Test
    public void manifestAssetListHasCapsAndSafeNames() {
        ArrayList<String> tooMany = new ArrayList<>();
        for (int i = 0; i < BackupFormat.MAX_ENTRIES - 1; i++) tooMany.add(tileEntry(i + 1));
        try {
            BackupFormat.manifest("0.8.4", 3, tooMany);
            fail("too many assets should fail");
        } catch (BackupFormat.Invalid expected) {
        }
        assertTrue(BackupFormat.validAssetName(BackupFormat.PHOTO));
        assertTrue(BackupFormat.validAssetName(tileEntry(1)));
        for (String bad :
                new String[] {
                    "manifest",
                    "settings",
                    "tile_art/",
                    "tile_art/abc.img",
                    "tile_art/abcdef.img",
                    "tile_art/" + String.format(Locale.ROOT, "%064X", 0xABCDEF1L) + ".img",
                    "tile_art/../evil.img",
                    "tile_art\\evil.img",
                    "/tile_art/" + String.format(Locale.ROOT, "%064x", 1L) + ".img",
                    "evil.jpg",
                    "photo.png",
                    "tile_art/" + String.format(Locale.ROOT, "%064x", 1L) + ".jpg"
                }) assertFalse(bad, BackupFormat.validAssetName(bad));
    }

    // ---- archive round trip and safety ----

    @Test
    public void archiveRoundTripWithAndWithoutAssets() throws Exception {
        String settings = BackupFormat.encodeSettings(sampleSettings());
        byte[] photo = "fake-photo-bytes".getBytes(StandardCharsets.UTF_8);
        TreeMap<String, byte[]> tiles = new TreeMap<>();
        tiles.put(tileEntry(1), new byte[] {1, 2, 3});
        tiles.put(tileEntry(2), new byte[] {4, 5});
        byte[] data = validArchive(settings, photo, tiles);
        BackupFormat.Archive archive = BackupFormat.readArchive(new ByteArrayInputStream(data));
        assertEquals("0.8.4", archive.manifest.app);
        assertEquals(Prefs.SCHEMA, archive.manifest.schema);
        assertEquals(sampleSettings(), archive.settings);
        assertArrayEquals(photo, archive.photo);
        assertEquals(tiles.keySet(), archive.tileArt.keySet());
        assertArrayEquals(new byte[] {1, 2, 3}, archive.tileArt.get(tileEntry(1)));

        Map<String, Object> noPhoto = new TreeMap<>(sampleSettings());
        noPhoto.remove("photo");
        byte[] plain = validArchive(BackupFormat.encodeSettings(noPhoto), null, new TreeMap<>());
        BackupFormat.Archive empty = BackupFormat.readArchive(new ByteArrayInputStream(plain));
        assertNull(empty.photo);
        assertTrue(empty.tileArt.isEmpty());
        assertFalse(empty.settings.containsKey("photo"));
    }

    @Test
    public void archiveManifestAndPhotoMismatchesAreRejected() throws Exception {
        String settings = BackupFormat.encodeSettings(sampleSettings());
        byte[] settingsBytes = settings.getBytes(StandardCharsets.UTF_8);
        byte[] photo = new byte[] {1, 2, 3};
        String tile = tileEntry(1);
        byte[] photoManifest =
                "format=1\napp=0.8.4\nschema=3\nasset=photo.jpg\n".getBytes(StandardCharsets.UTF_8);
        byte[] plainManifest = "format=1\napp=0.8.4\nschema=3\n".getBytes(StandardCharsets.UTF_8);
        // manifest lists photo but archive has none
        byte[] missing =
                rawZip(
                        Arrays.asList(BackupFormat.MANIFEST, BackupFormat.SETTINGS),
                        Arrays.asList(photoManifest, settingsBytes));
        assertTrue(assertInvalid(missing).getMessage().contains("manifest"));
        // manifest omits photo but archive has one
        byte[] extra =
                rawZip(
                        Arrays.asList(
                                BackupFormat.MANIFEST, BackupFormat.SETTINGS, BackupFormat.PHOTO),
                        Arrays.asList(plainManifest, settingsBytes, photo));
        assertTrue(assertInvalid(extra).getMessage().contains("manifest"));
        // manifest omits tile art
        byte[] unlisted =
                rawZip(
                        Arrays.asList(
                                BackupFormat.MANIFEST,
                                BackupFormat.SETTINGS,
                                BackupFormat.PHOTO,
                                tile),
                        Arrays.asList(photoManifest, settingsBytes, photo, new byte[] {2}));
        assertTrue(assertInvalid(unlisted).getMessage().contains("manifest"));
        // tile art entry listed but absent
        byte[] listedManifest =
                ("format=1\napp=0.8.4\nschema=3\nasset=photo.jpg\nasset=" + tile + "\n")
                        .getBytes(StandardCharsets.UTF_8);
        byte[] absent =
                rawZip(
                        Arrays.asList(
                                BackupFormat.MANIFEST, BackupFormat.SETTINGS, BackupFormat.PHOTO),
                        Arrays.asList(listedManifest, settingsBytes, photo));
        assertTrue(assertInvalid(absent).getMessage().contains("manifest"));
        // settings claim a photo, archive lacks it
        byte[] noPhoto =
                rawZip(
                        Arrays.asList(BackupFormat.MANIFEST, BackupFormat.SETTINGS),
                        Arrays.asList(plainManifest, settingsBytes));
        assertTrue(assertInvalid(noPhoto).getMessage().contains("photo"));
        // writeArchive rejects a mismatched manifest too
        Map<String, Object> noPhotoSettings = new TreeMap<>(sampleSettings());
        noPhotoSettings.remove("photo");
        try {
            archive(
                    "0.8.4",
                    3,
                    BackupFormat.encodeSettings(noPhotoSettings),
                    photo,
                    new TreeMap<>(),
                    Collections.emptyList());
            fail("mismatched write should fail");
        } catch (BackupFormat.Invalid expected) {
        }
        try {
            archive("0.8.4", 3, settings, null, new TreeMap<>(), Collections.emptyList());
            fail("photo flag without asset should fail");
        } catch (BackupFormat.Invalid expected) {
        }
    }

    @Test
    public void archiveRejectsTraversalUnexpectedAndMalformedEntries() throws Exception {
        String settings = BackupFormat.encodeSettings(sampleSettings());
        String manifest = "format=1\napp=0.8.4\nschema=3\nasset=photo.jpg\n";
        // Valid archive as a baseline.
        byte[] good = validArchive(settings, new byte[] {1}, new TreeMap<>());
        assertEquals(
                "0.8.4", BackupFormat.readArchive(new ByteArrayInputStream(good)).manifest.app);

        String[] unsafe = {
            "../evil",
            "/abs",
            "tile_art/../evil.img",
            "tile_art\\evil.img",
            "tile_art/",
            "tile_art/notahash.img",
            "tile_art/sub/x.img",
            "evil.txt",
            "foo/bar"
        };
        for (String name : unsafe) {
            byte[] bad =
                    rawZip(
                            Arrays.asList(BackupFormat.MANIFEST, BackupFormat.SETTINGS, name),
                            Arrays.asList(
                                    manifest.getBytes(StandardCharsets.UTF_8),
                                    settings.getBytes(StandardCharsets.UTF_8),
                                    new byte[] {1}));
            BackupFormat.Invalid e = assertInvalid(bad);
            assertTrue(name, e.getMessage().contains("unsafe"));
        }
        // Duplicate entries (patch a valid archive's settings name to manifest).
        byte[] duplicate =
                withDuplicateSettingsName(validArchive("name=s:x\n", null, new TreeMap<>()));
        assertTrue(assertInvalid(duplicate).getMessage().contains("duplicate"));
        // Missing manifest / settings.
        byte[] noManifest =
                rawZip(
                        Collections.singletonList(BackupFormat.SETTINGS),
                        Collections.singletonList(settings.getBytes(StandardCharsets.UTF_8)));
        assertTrue(assertInvalid(noManifest).getMessage().contains("manifest"));
        byte[] noSettings =
                rawZip(
                        Collections.singletonList(BackupFormat.MANIFEST),
                        Collections.singletonList(manifest.getBytes(StandardCharsets.UTF_8)));
        assertTrue(assertInvalid(noSettings).getMessage().contains("settings"));
        // Malformed zip / truncated archive.
        byte[] truncated = Arrays.copyOf(good, good.length / 2);
        try {
            BackupFormat.readArchive(new ByteArrayInputStream(truncated));
            fail("truncated archive should fail");
        } catch (BackupFormat.Invalid | IOException expected) {
        }
        try {
            BackupFormat.readArchive(
                    new ByteArrayInputStream("not a zip".getBytes(StandardCharsets.UTF_8)));
            fail("garbage should fail");
        } catch (BackupFormat.Invalid | IOException expected) {
        }
    }

    @Test
    public void archiveCapsRejectTooManyEntriesAndZipBombs() throws Exception {
        String settings = BackupFormat.encodeSettings(sampleSettings());
        // More than MAX_ENTRIES entries.
        ArrayList<String> names = new ArrayList<>();
        ArrayList<byte[]> values = new ArrayList<>();
        for (int i = 0; i < BackupFormat.MAX_ENTRIES + 1; i++) {
            names.add(tileEntry(i + 1));
            values.add(new byte[] {1});
        }
        BackupFormat.Invalid tooManyError = assertInvalid(rawZip(names, values));
        assertTrue(tooManyError.getMessage().contains("too many"));
        // Manifest and settings over their caps.
        byte[] bigManifest = new byte[BackupFormat.MAX_MANIFEST_BYTES + 1];
        Arrays.fill(bigManifest, (byte) 'a');
        byte[] manifestTooBig =
                rawZip(
                        Arrays.asList(BackupFormat.MANIFEST, BackupFormat.SETTINGS),
                        Arrays.asList(bigManifest, settings.getBytes(StandardCharsets.UTF_8)));
        assertTrue(assertInvalid(manifestTooBig).getMessage().contains("too large"));
        byte[] bigSettings = new byte[BackupFormat.MAX_PREFS_BYTES + 1];
        Arrays.fill(bigSettings, (byte) 'a');
        byte[] settingsTooBig =
                rawZip(
                        Arrays.asList(
                                BackupFormat.MANIFEST, BackupFormat.SETTINGS, BackupFormat.PHOTO),
                        Arrays.asList(
                                "format=1\napp=0.8.4\nschema=3\nasset=photo.jpg\n"
                                        .getBytes(StandardCharsets.UTF_8),
                                bigSettings,
                                new byte[] {1}));
        BackupFormat.Invalid s = assertInvalid(settingsTooBig);
        assertTrue(s.getMessage().contains("too large"));

        // A tile-art entry over its 4 MB per-entry cap.
        String tile = tileEntry(7);
        String tileManifest =
                "format=1\napp=0.8.4\nschema=3\nasset=photo.jpg\nasset=" + tile + "\n";
        byte[] hugeTile = new byte[(int) BackupFormat.MAX_TILE_ART_BYTES + 1];
        byte[] tileTooBig =
                rawZip(
                        Arrays.asList(
                                BackupFormat.MANIFEST,
                                BackupFormat.SETTINGS,
                                BackupFormat.PHOTO,
                                tile),
                        Arrays.asList(
                                tileManifest.getBytes(StandardCharsets.UTF_8),
                                settings.getBytes(StandardCharsets.UTF_8),
                                new byte[] {1},
                                hugeTile));
        assertTrue(assertInvalid(tileTooBig).getMessage().contains("too large"));

        // Zip bomb: compressed small, uncompressed total over 10 MB (photo 8 MB + tile 3 MB).
        String bombManifest =
                "format=1\napp=0.8.4\nschema=3\nasset=photo.jpg\nasset=" + tile + "\n";
        byte[] photo8 = new byte[8 << 20];
        byte[] tile3 = new byte[3 << 20];
        byte[] bomb =
                rawZip(
                        Arrays.asList(
                                BackupFormat.MANIFEST,
                                BackupFormat.SETTINGS,
                                BackupFormat.PHOTO,
                                tile),
                        Arrays.asList(
                                bombManifest.getBytes(StandardCharsets.UTF_8),
                                settings.getBytes(StandardCharsets.UTF_8),
                                photo8,
                                tile3));
        assertTrue("bomb archive stays small", bomb.length < BackupFormat.MAX_ARCHIVE_BYTES);
        BackupFormat.Invalid bombError = assertInvalid(bomb);
        assertTrue(bombError.getMessage().contains("too large"));

        // writeArchive refuses content over the archive cap.
        Map<String, Object> map = new TreeMap<>(sampleSettings());
        try {
            archive(
                    "0.8.4",
                    3,
                    BackupFormat.encodeSettings(map),
                    photo8,
                    new TreeMap<>(Collections.singletonMap(tile, tile3)),
                    Arrays.asList(BackupFormat.PHOTO, tile));
            fail("over-cap write should fail");
        } catch (BackupFormat.Invalid expected) {
            assertTrue(expected.getMessage().contains("too large"));
        }
        // copyCapped enforces the streaming import cap.
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        try {
            BackupFormat.copyCapped(new ByteArrayInputStream(new byte[101]), sink, 100);
            fail("over-cap copy should fail");
        } catch (BackupFormat.Invalid expected) {
            assertTrue(expected.getMessage().contains("too large"));
        }
        sink.reset();
        assertEquals(
                100, BackupFormat.copyCapped(new ByteArrayInputStream(new byte[100]), sink, 100));
    }

    @Test
    public void compressedInputOverCapIsTypedTooLarge() throws Exception {
        byte[] huge = new byte[(int) BackupFormat.MAX_ARCHIVE_BYTES + 1];
        try {
            BackupFormat.readArchive(new ByteArrayInputStream(huge));
            fail("compressed input over cap should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.getMessage().contains("too large"));
        }
    }

    @Test
    public void compressedOutputOverheadOverCapIsTypedTooLarge() throws Exception {
        byte[] photo = new byte[(int) BackupFormat.MAX_ARCHIVE_BYTES - 100];
        new Random(7).nextBytes(photo);
        BackupFormat.Manifest manifest =
                BackupFormat.manifest("0.8.4", Prefs.SCHEMA, Arrays.asList(BackupFormat.PHOTO));
        try {
            BackupFormat.writeArchive(
                    new ByteArrayOutputStream(),
                    manifest,
                    "photo=b:true\n",
                    photo,
                    new TreeMap<>());
            fail("ZIP overhead pushing the archive over the cap should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.getMessage().contains("too large"));
        }
    }

    @Test
    public void crcCorruptionIsRejected() throws Exception {
        byte[] good = validArchive("name=s:x\n", null, new TreeMap<>());
        int eocd = -1;
        for (int i = good.length - 22; i >= 0; i--) {
            if (le32(good, i) == 0x06054b50) {
                eocd = i;
                break;
            }
        }
        assertTrue(eocd >= 0);
        int central = (int) le32(good, eocd + 16);
        assertEquals(0x02014b50L, le32(good, central));
        byte[] corrupt = good.clone();
        corrupt[central + 16] ^= 0x01; // central directory CRC of the first entry
        try {
            BackupFormat.readArchive(new ByteArrayInputStream(corrupt));
            fail("CRC corruption should be rejected");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.getMessage().contains("damaged") || e.getMessage().contains("invalid"));
        }
        // Corrupting actual compressed payload bytes is rejected too (inflate failure or CRC).
        int nameLen = le16(good, 26), extraLen = le16(good, 28);
        byte[] corruptData = good.clone();
        corruptData[30 + nameLen + extraLen + 2] ^= 0x7F;
        try {
            BackupFormat.readArchive(new ByteArrayInputStream(corruptData));
            fail("corrupt entry data should be rejected");
        } catch (BackupFormat.Invalid | IOException e) {
        }
    }

    @Test
    public void symlinkAndNonRegularZipModesAreRejected() throws Exception {
        String settings = BackupFormat.encodeSettings(sampleSettings());
        String manifest = "format=1\napp=0.8.4\nschema=3\nasset=photo.jpg\n";
        for (int mode : new int[] {0120777, 0010644, 0040755}) {
            byte[] archive =
                    rawZipWithModes(
                            new String[] {
                                BackupFormat.MANIFEST, BackupFormat.SETTINGS, BackupFormat.PHOTO
                            },
                            new byte[][] {
                                manifest.getBytes(StandardCharsets.UTF_8),
                                settings.getBytes(StandardCharsets.UTF_8),
                                new byte[] {1, 2, 3}
                            },
                            new int[] {-1, -1, mode});
            BackupFormat.Invalid error = assertInvalid(archive);
            assertTrue(
                    "mode " + Integer.toOctalString(mode), error.getMessage().contains("unsafe"));
        }
        // A regular-file Unix mode is accepted.
        byte[] regular =
                rawZipWithModes(
                        new String[] {BackupFormat.MANIFEST, BackupFormat.SETTINGS},
                        new byte[][] {
                            "format=1\napp=0.8.4\nschema=3\n".getBytes(StandardCharsets.UTF_8),
                            "name=s:x\n".getBytes(StandardCharsets.UTF_8)
                        },
                        new int[] {0100644, 0100644});
        assertEquals(
                "0.8.4", BackupFormat.readArchive(new ByteArrayInputStream(regular)).manifest.app);
    }

    private static int le16(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8);
    }

    private static long le32(byte[] b, int p) {
        return (le16(b, p) & 0xFFFFL) | (((long) le16(b, p + 2)) << 16);
    }

    /** Builds a normal ZIP, then patches each named entry's central-directory Unix mode. */
    private static byte[] rawZipWithModes(String[] names, byte[][] values, int[] modes)
            throws IOException {
        byte[] data = rawZip(Arrays.asList(names), Arrays.asList(values));
        int eocd = -1;
        for (int i = data.length - 22; i >= 0; i--) {
            if (le32(data, i) == 0x06054b50) {
                eocd = i;
                break;
            }
        }
        assertTrue(eocd >= 0);
        int count = le16(data, eocd + 10);
        int p = (int) le32(data, eocd + 20 - 4); // central directory offset
        for (int index = 0; index < count; index++) {
            assertEquals(0x02014b50L, le32(data, p));
            int nameLen = le16(data, p + 28),
                    extraLen = le16(data, p + 30),
                    commentLen = le16(data, p + 32);
            String name = new String(data, p + 46, nameLen, StandardCharsets.UTF_8);
            for (int i = 0; i < names.length; i++) {
                if (!names[i].equals(name) || modes[i] < 0) continue;
                data[p + 5] = 3; // versionMadeBy high byte: Unix
                int mode = modes[i];
                data[p + 38] = 0;
                data[p + 39] = 0;
                data[p + 40] = (byte) (mode & 0xFF);
                data[p + 41] = (byte) ((mode >>> 8) & 0xFF);
            }
            p += 46 + nameLen + extraLen + commentLen;
        }
        return data;
    }

    // ---- restore is atomic and preserves excluded data ----

    @Test
    public void restoreSettingsIsExactForWhitelistedKeysAndPreservesExcludedData() {
        FakePrefs f = new FakePrefs();
        String meRegistry =
                Profiles.encode(W,
                        Collections.singletonList(
                                new Profiles.Profile(W, "me", "Me", Profiles.Kind.ADULT)));
        f.data.put("v", Prefs.SCHEMA);
        f.data.put("profiles", meRegistry);
        f.data.put("active_profile", "me");
        f.data.put("p.me.name", "Old");
        f.data.put("p.me.home_layout", "a:old");
        f.data.put("p.me.folders", "old|Old|x");
        f.data.put("p.me.app_names", "x|X");
        f.data.put("p.me.hidden", set("x"));
        f.data.put("p.me.pin_hash", "secret-pin");
        f.data.put("clock", false);
        f.data.put("photo", true);
        f.data.put("crashes", "1000,2000");
        f.data.put("recent", "pkg:1");
        f.data.put("weather_json", "{\"cached\":1}");
        f.data.put("weather_key", "key");
        f.data.put("weather_at", 123L);
        f.data.put("place_pinned", "{\"city\":\"Colombo\"}");
        f.data.put("asked_listings", true);
        f.data.put("last_seen_version", "0.8.3");
        f.data.put("restore_txn", "old-txn");
        Prefs p = new Prefs(W, f);
        Map<String, Object> backup = new TreeMap<>();
        backup.put("profiles", meRegistry);
        backup.put("active_profile", "me");
        backup.put("p.me.name", "New");
        backup.put("clock", true);
        backup.put("p.me.hidden", set("new.pkg"));
        p.restoreSettings(backup);
        assertEquals("New", f.getString("p.me.name", ""));
        assertTrue(f.getBoolean("clock", false));
        assertEquals(set("new.pkg"), f.getStringSet("p.me.hidden", Collections.emptySet()));
        assertFalse(
                "whitelisted key absent from backup is cleared", f.contains("p.me.home_layout"));
        assertFalse(f.contains("p.me.folders"));
        assertFalse(f.contains("p.me.app_names"));
        assertFalse("photo absent from backup clears the marker", f.contains("photo"));
        assertEquals(
                "excluded PIN hash is never touched",
                "secret-pin",
                f.getString("p.me.pin_hash", ""));
        assertFalse("legacy base keys are not carried", f.contains("name") || f.contains("hidden"));
        assertEquals("excluded crash times kept", "1000,2000", f.getString("crashes", ""));
        assertEquals("recent kept", "pkg:1", f.getString("recent", ""));
        assertEquals("weather cache kept", "{\"cached\":1}", f.getString("weather_json", ""));
        assertEquals("weather key kept", "key", f.getString("weather_key", ""));
        assertEquals("weather time kept", 123L, f.getLong("weather_at", 0));
        assertEquals(
                "pinned city cache kept",
                "{\"city\":\"Colombo\"}",
                f.getString("place_pinned", ""));
        assertTrue(f.getBoolean("asked_listings", false));
        assertEquals("last seen kept", "0.8.3", f.getString("last_seen_version", ""));
        assertEquals(
                "restore transaction kept by generic restore",
                "old-txn",
                f.getString("restore_txn", ""));
        assertEquals("schema kept current", Prefs.SCHEMA, f.getInt("v", 0));
        assertEquals("New", p.name());
    }

    @Test
    public void restoreRejectsExcludedOrMistypedValuesBeforeChangingAnything() {
        FakePrefs f = new FakePrefs();
        f.data.put("v", Prefs.SCHEMA);
        f.data.put("p.me.name", "Keep");
        f.data.put("crashes", "1234");
        Prefs p = new Prefs(W, f);
        HashMap<String, Object> before = new HashMap<>(f.data);
        HashMap<String, Object> excluded = new HashMap<>();
        excluded.put("p.me.name", "Changed");
        excluded.put("crashes", "9999");
        try {
            p.restoreSettings(excluded);
            fail("excluded key should fail");
        } catch (IllegalArgumentException expected) {
        }
        assertEquals(before, f.data);
        HashMap<String, Object> wrong = new HashMap<>();
        wrong.put("p.me.name", "Changed");
        wrong.put("p.me.glass", "yes");
        try {
            p.restoreSettings(wrong);
            fail("wrong type should fail");
        } catch (IllegalArgumentException expected) {
        }
        assertEquals(before, f.data);
        for (String crafted :
                new String[] {
                    "p.me.pin_hash",
                    "p.me.pin",
                    "p.ME.order",
                    "p..order",
                    "p.me.unknown",
                    "p.me.order.extra",
                    "pin_hash"
                }) {
            HashMap<String, Object> bad = new HashMap<>();
            bad.put("p.me.name", "Changed");
            bad.put(crafted, "x");
            try {
                p.restoreSettings(bad);
                fail("crafted key should fail: " + crafted);
            } catch (IllegalArgumentException expected) {
            }
            assertEquals("untouched after " + crafted, before, f.data);
            assertEquals(crafted, null, BackupFormat.kindOf(crafted));
        }
    }

    @Test
    public void failedArchiveValidationLeavesExistingSettingsUntouched() throws Exception {
        FakePrefs f = new FakePrefs();
        f.data.put("v", Prefs.SCHEMA);
        f.data.put(
                "profiles",
                Profiles.encode(W,
                        Collections.singletonList(
                                new Profiles.Profile(W, "me", "Me", Profiles.Kind.ADULT))));
        f.data.put("active_profile", "me");
        f.data.put("p.me.name", "Existing");
        f.data.put("p.me.hidden", set("keep"));
        f.data.put("clock", false);
        f.data.put("recent", "pkg:5");
        Prefs p = new Prefs(W, f);
        HashMap<String, Object> before = new HashMap<>(f.data);
        // Malformed settings text never reaches Prefs.restoreSettings.
        try {
            BackupFormat.decodeSettings("name=s:x\ncrashes=s:y\n");
            fail("excluded key in text should fail");
        } catch (BackupFormat.Invalid expected) {
        }
        // Newer format archive also fails before any restore.
        byte[] newer =
                rawZip(
                        Collections.singletonList(BackupFormat.MANIFEST),
                        Collections.singletonList(
                                "format=2\napp=9.9.9\nschema=3\n"
                                        .getBytes(StandardCharsets.UTF_8)));
        try {
            BackupFormat.readArchive(new ByteArrayInputStream(newer));
            fail("newer format should fail");
        } catch (BackupFormat.Invalid expected) {
            assertTrue(expected.newer);
        }
        // Truncated archive fails before any restore.
        Map<String, Object> noPhoto = new TreeMap<>(sampleSettings());
        noPhoto.remove("photo");
        byte[] truncated =
                Arrays.copyOf(
                        validArchive(BackupFormat.encodeSettings(noPhoto), null, new TreeMap<>()),
                        20);
        try {
            BackupFormat.readArchive(new ByteArrayInputStream(truncated));
            fail("truncated archive should fail");
        } catch (BackupFormat.Invalid | IOException expected) {
        }
        assertEquals("all existing settings and caches untouched", before, f.data);
        assertEquals("Existing", p.name());
    }

    @Test
    public void prefsBackupRoundTripRestoresAccessors() throws Exception {
        FakePrefs sourcePrefs = new FakePrefs();
        Prefs source = new Prefs(W, sourcePrefs);
        source.setName("Alex ✓");
        source.setFlag(Prefs.CLOCK, false);
        source.setWallpaper(5);
        source.setHomeLayout("a:one\nf:fun");
        source.setFolders("fun|Fun|one,two");
        source.setAppNames("one|One");
        source.setAppsSort("az");
        source.setOrderAndHidden("a,b", set("com.c.hidden"));
        source.setWeather(true);
        source.setOffline(true);
        source.setPostersMode(Prefs.POSTERS_ANY);
        source.setTempUnit("c");
        source.setHomeStyle("content");
        source.setHomeRows("recent,apps");
        source.setLayoutSize("cozy");
        source.setLook("oled");
        source.setTileShape("squircle");
        source.setPerf(Prefs.PERF_LIGHT);
        source.setGlassStrength(Prefs.GLASS_DEEP);
        source.setNowPlayingChip(false);
        source.setSetupStep(4);
        source.saveWidgets("weather,upnext", "music", true);
        source.setRecent("pkg:1");
        source.setWeatherCache("{}", "key", 42L);
        source.setPlacePinned("{\"c\":\"x\"}");
        source.setCrashes("111");
        source.setAskedListings();
        source.setLastSeenVersion("0.8.3");
        source.setPinHash("me", "never-backed-up");
        Profiles.Profile kid =
                new Profiles.Profile(W,
                        "kid1",
                        "Kids",
                        Profiles.Kind.KID,
                        "kid-order",
                        set("com.kid.hidden"),
                        "f|Fun|a",
                        "content",
                        "compact",
                        7,
                        "Kid greeting");
        assertTrue(source.createProfile(kid));
        source.setActiveProfile("kid1");
        source.setName("Kid greeting");
        source.setOrderAndHidden("kid-order", set("com.kid.hidden"));
        source.setFolders("fun|Fun|a");
        source.setHomeStyle("content");
        source.setLayoutSize("compact");
        source.setWallpaper(7);
        source.setKidAllowed(set("com.one", "com.two"));
        source.setLockedApps(set("com.one"));
        source.setPinHash("kid1", "kid-pin-never-backed-up");
        source.setActiveProfile("me");

        Map<String, Object> collected = BackupFormat.collect(source.backupMap());
        assertFalse(collected.containsKey("p.me.pin_hash"));
        assertFalse(collected.containsKey("p.kid1.pin_hash"));
        assertTrue(collected.containsKey("p.kid1.order"));
        assertTrue(collected.containsKey("p.kid1.kid_allowed"));
        collected.put("photo", Boolean.FALSE);
        Map<String, Object> decoded =
                BackupFormat.decodeSettings(BackupFormat.encodeSettings(collected));
        FakePrefs destPrefs = new FakePrefs();
        destPrefs.data.put("recent", "old:9");
        destPrefs.data.put("crashes", "999");
        Prefs dest = new Prefs(W, destPrefs);
        dest.restoreSettings(decoded);
        assertEquals("Alex ✓", dest.name());
        assertFalse(dest.clock());
        assertEquals(5, dest.wallpaper());
        assertEquals("a:one\nf:fun", dest.homeLayout());
        assertEquals("fun|Fun|one,two", dest.folders());
        assertEquals("one|One", dest.appNames());
        assertEquals("az", dest.appsSort());
        assertEquals("a,b", dest.order());
        assertEquals(set("com.c.hidden"), dest.hidden());
        assertTrue(dest.weather() && dest.offline());
        assertEquals(Prefs.POSTERS_ANY, dest.postersMode());
        assertEquals("c", dest.tempUnit());
        assertEquals("content", dest.homeStyle());
        assertEquals("recent,apps", dest.homeRows());
        assertEquals("cozy", dest.layoutSize());
        assertEquals("oled", dest.look());
        assertEquals("squircle", dest.tileShape());
        assertEquals(Prefs.PERF_LIGHT, dest.perf());
        assertEquals(Prefs.GLASS_DEEP, dest.glassStrength());
        assertFalse(dest.nowPlayingChip());
        assertEquals(4, dest.setupStep());
        assertEquals("weather,upnext", dest.widgetOrder());
        assertEquals("music", dest.widgetOff());
        assertFalse("excluded recent untouched", "pkg:1".equals(dest.recent()));
        assertEquals("excluded crash times untouched", "999", dest.crashes());
        assertEquals("excluded weather cache untouched", "", dest.weatherJson());
        assertEquals("excluded pinned city untouched", "", dest.placePinned());
        assertEquals("excluded seen version untouched", "", dest.lastSeenVersion());
        assertEquals("PIN hashes never restored", "", dest.pinHash("me"));
        assertEquals("kid PIN never restored", "", dest.pinHash("kid1"));
        Profiles.Profile restoredKid = Profiles.find(dest.profiles(), "kid1");
        assertEquals("kid1", restoredKid.id);
        assertEquals("Kids", restoredKid.name);
        assertEquals(Profiles.Kind.KID, restoredKid.kind);
        assertEquals("me", dest.activeProfile());
        assertEquals("Alex ✓", dest.name());
        dest.setActiveProfile("kid1");
        assertEquals("kid1", dest.activeProfile());
        assertEquals("kid-order", dest.order());
        assertEquals(set("com.kid.hidden"), dest.hidden());
        assertEquals("fun|Fun|a", dest.folders());
        assertEquals("content", dest.homeStyle());
        assertEquals("compact", dest.layoutSize());
        assertEquals(7, dest.wallpaper());
        assertEquals("Kid greeting", dest.name());
        assertEquals(set("com.one", "com.two"), dest.kidAllowed());
        assertEquals(set("com.one"), dest.lockedApps());
        dest.setActiveProfile("me");
        assertEquals("Alex ✓", dest.name());
    }

    @Test
    public void legacySchemaThreeBackupRestoresIntoActiveProfileNamespace() throws Exception {
        Map<String, Object> legacy = new TreeMap<>();
        legacy.put("name", "Old name");
        legacy.put("hidden", set("com.old.pkg"));
        legacy.put("home_layout", "a:old");
        legacy.put("wallpaper", 4);
        legacy.put("clock", false);
        String text = BackupFormat.encodeSettings(legacy);
        Map<String, Object> decoded = BackupFormat.decodeSettings(text);
        FakePrefs destPrefs = new FakePrefs();
        Prefs dest = new Prefs(W, destPrefs);
        dest.restoreSettings(decoded);
        assertEquals("Old name", dest.name());
        assertEquals(set("com.old.pkg"), dest.hidden());
        assertEquals("a:old", dest.homeLayout());
        assertEquals(4, dest.wallpaper());
        assertFalse(dest.clock());
        assertEquals("Old name", destPrefs.getString("p.me.name", ""));
        assertFalse(destPrefs.contains("name"));
        assertEquals(Prefs.SCHEMA, destPrefs.getInt("v", 0));
    }

    @Test
    public void restoreRejectsMalformedProfileStateAndLegacyHybridsBeforeChanges() {
        String meRegistry =
                Profiles.encode(W,
                        Collections.singletonList(
                                new Profiles.Profile(W, "me", "Me", Profiles.Kind.ADULT)));
        String registry =
                Profiles.encode(W,
                        Arrays.asList(
                                new Profiles.Profile(W, "me", "Me", Profiles.Kind.ADULT),
                                new Profiles.Profile(W, "alex", "Alex", Profiles.Kind.ADULT),
                                new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID)));
        String kidOnly = "kid|Kid|kid||||widgets|comfortable|0|";
        StringBuilder overCap = new StringBuilder(meRegistry);
        for (int i = 1; i <= Profiles.MAX_PROFILES + 2; i++)
            overCap.append("\np")
                    .append(i)
                    .append("|P")
                    .append(i)
                    .append("|kid||||widgets|comfortable|0|");
        FakePrefs f = new FakePrefs();
        f.data.put("v", Prefs.SCHEMA);
        f.data.put("profiles", meRegistry);
        f.data.put("active_profile", "me");
        f.data.put("p.me.name", "Keep");
        Prefs p = new Prefs(W, f);
        HashMap<String, Object> before = new HashMap<>(f.data);
        ArrayList<Map<String, Object>> bad = new ArrayList<>();
        bad.add(map("profiles", meRegistry, "active_profile", "ME"));
        bad.add(map("profiles", meRegistry, "active_profile", " me"));
        bad.add(map("profiles", meRegistry, "active_profile", "ghost"));
        bad.add(map("profiles", meRegistry, "active_profile", ""));
        bad.add(map("active_profile", "me"));
        bad.add(map("profiles", "garbage"));
        bad.add(map("profiles", ""));
        bad.add(map("profiles", meRegistry + "\n" + meRegistry));
        bad.add(map("profiles", kidOnly));
        bad.add(map("profiles", overCap.toString()));
        bad.add(map("profiles", 7));
        bad.add(map("p.me.order", "com.a"));
        bad.add(map("profiles", meRegistry, "p.ghost.order", "com.a"));
        bad.add(map("profiles", meRegistry, "p.alex.order", "com.a"));
        bad.add(map("profiles", registry, "active_profile", "alex", "p.kid.order", 3));
        bad.add(map("profiles", registry, "active_profile", "alex", "p.alex.order", 3));
        bad.add(map("profiles", registry, "active_profile", "alex", "p.alex.badkey", "x"));
        bad.add(
                map(
                        "profiles",
                        registry,
                        "active_profile",
                        "alex",
                        "name",
                        "Legacy",
                        "p.alex.order",
                        "com.a"));
        for (Map<String, Object> values : bad) {
            try {
                p.restoreSettings(values);
                fail("should reject: " + values);
            } catch (IllegalArgumentException expected) {
            }
            assertEquals("existing settings untouched", before, f.data);
        }
    }

    private static Map<String, Object> map(Object... pairs) {
        TreeMap<String, Object> out = new TreeMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put((String) pairs[i], pairs[i + 1]);
        return out;
    }

    @Test
    public void legacyKeysMapToRestoredRegistryActiveAdult() {
        String registry =
                Profiles.encode(W,
                        Arrays.asList(
                                new Profiles.Profile(W, "me", "Me", Profiles.Kind.ADULT),
                                new Profiles.Profile(W, "alex", "Alex", Profiles.Kind.ADULT),
                                new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID)));
        Map<String, Object> values =
                map(
                        "profiles",
                        registry,
                        "active_profile",
                        "alex",
                        "name",
                        "Legacy name",
                        "hidden",
                        set("com.legacy.hidden"),
                        "wallpaper",
                        3);
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        p.restoreSettings(values);
        assertEquals("alex", p.activeProfile());
        assertEquals("Alex", p.currentProfile().name);
        assertEquals("Legacy name", p.name());
        assertEquals(set("com.legacy.hidden"), p.hidden());
        assertEquals(3, p.wallpaper());
        assertEquals("Legacy name", f.getString("p.alex.name", ""));
        assertFalse(f.contains("p.me.name"));
        assertFalse(f.contains("name"));
        // With a kid active, legacy personalisation still maps to the restored adult profile.
        String kidActive =
                Profiles.encode(W,
                        Arrays.asList(
                                new Profiles.Profile(W, "me", "Me", Profiles.Kind.ADULT),
                                new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID)));
        Map<String, Object> kidValues =
                map("profiles", kidActive, "active_profile", "kid", "name", "Family greeting");
        FakePrefs g = new FakePrefs();
        Prefs q = new Prefs(W, g);
        q.restoreSettings(kidValues);
        assertEquals("kid", q.activeProfile());
        assertEquals("Family greeting", g.getString("p.me.name", ""));
        assertFalse(g.contains("p.kid.name"));
        q.setActiveProfile("me");
        assertEquals("Family greeting", q.name());
    }

    @Test
    public void languageSettingIsWhitelistedAndRoundTrips() throws Exception {
        assertEquals(BackupFormat.Kind.STRING, BackupFormat.kindOf("language"));
        FakePrefs f = new FakePrefs();
        Prefs p = new Prefs(W, f);
        p.setLanguage("en");
        Map<String, Object> out = BackupFormat.collect(p.backupMap());
        assertEquals("en", out.get("language"));
        Map<String, Object> decoded = BackupFormat.decodeSettings(BackupFormat.encodeSettings(out));
        assertEquals("en", decoded.get("language"));
        Map<String, Object> unknown = new HashMap<>();
        unknown.put("language", "xx-unknown");
        Map<String, Object> back =
                BackupFormat.decodeSettings(BackupFormat.encodeSettings(unknown));
        assertEquals("xx-unknown", back.get("language"));
        Prefs restored = new Prefs(W, new FakePrefs());
        restored.restoreSettings(back);
        assertEquals("", restored.language());
        Map<String, Object> english = new HashMap<>();
        english.put("language", "en");
        Prefs restoredEnglish = new Prefs(W, new FakePrefs());
        restoredEnglish.restoreSettings(english);
        assertEquals("en", restoredEnglish.language());
        Map<String, Object> pseudo = new HashMap<>();
        pseudo.put("language", "en-XA");
        Prefs restoredPseudo = new Prefs(W, new FakePrefs());
        restoredPseudo.restoreSettings(pseudo);
        assertEquals("pseudo stays debug-only and falls back to system in release", "", restoredPseudo.language());
    }

    @Test
    public void kidLimitsKeysRoundTripAndOldBackupsStillRestore() throws Exception {
        String limits = KidLimits.encode(new KidLimits.Config(60, 120, 1230, 420, 31));
        assertTrue(BackupFormat.allowedKey("p.kid1.kid_limits"));
        assertEquals(BackupFormat.Kind.STRING, BackupFormat.kindOf("p.kid1.kid_limits"));
        assertEquals(BackupFormat.Kind.STRING, BackupFormat.kindOf("p.me.kid_limits"));
        assertFalse(BackupFormat.allowedKey("p.me.kid_limits_extra"));
        Map<String, Object> settings = sampleSettings();
        settings.put("p.kid1.kid_limits", limits);
        String text = BackupFormat.encodeSettings(settings);
        assertEquals(settings, BackupFormat.decodeSettings(text));

        // A backup made before the limits existed still parses and restores without inventing them.
        Map<String, Object> oldSettings = sampleSettings();
        oldSettings.put("photo", Boolean.FALSE);
        byte[] old = validArchive(BackupFormat.encodeSettings(oldSettings), null, new LinkedHashMap<>());
        BackupFormat.Archive archive = BackupFormat.readArchive(new ByteArrayInputStream(old));
        assertFalse(archive.settings.containsKey("p.kid1.kid_limits"));
        FakePrefs f = new FakePrefs();
        f.data.put("v", Prefs.SCHEMA);
        Prefs prefs = new Prefs(W, f);
        assertTrue(prefs.createProfile(new Profiles.Profile(W, "kid1", "Kids", Profiles.Kind.KID)));
        prefs.setActiveProfile("kid1");
        prefs.setKidLimits(limits);
        assertEquals(limits, prefs.kidLimits());
        prefs.restoreSettings(archive.settings);
        prefs.setActiveProfile("kid1");
        assertEquals("an old backup leaves no limits behind", "", prefs.kidLimits());
    }

    @Test
    public void tileArtOwnerIsTheBackupsActiveProfileOrTheCurrentOne() {
        Map<String, Object> withActive = new HashMap<>();
        withActive.put("active_profile", "kid1");
        assertEquals("kid1", BackupFormat.tileOwner(withActive, "me"));
        assertEquals("me", BackupFormat.tileOwner(new HashMap<>(), "me"));
        assertEquals("me", BackupFormat.tileOwner(null, "me"));
        Map<String, Object> badActive = new HashMap<>();
        badActive.put("active_profile", "../evil");
        assertEquals("kid1", BackupFormat.tileOwner(badActive, "kid1"));
        Map<String, Object> wrongType = new HashMap<>();
        wrongType.put("active_profile", 3);
        assertEquals("kid1", BackupFormat.tileOwner(wrongType, "kid1"));
        assertEquals("me", BackupFormat.tileOwner(new HashMap<>(), "BAD ID"));
        assertEquals("me", BackupFormat.tileOwner(new HashMap<>(), null));
    }
}
