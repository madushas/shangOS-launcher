package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Deterministic seeded property tests for the pure codecs and policy rules. Fixed seeds and modest
 * iteration counts keep these fast and reproducible; no Android UI or R dependencies.
 */
public class PropertyCodecsTest {
    private static final int ITERATIONS = 150;

    private static final int[] TEXT_POINTS = {
        'a', 'Z', '0', '9', '%', '|', ',', '\n', '\r', '\t', ' ', '=', ':', ';', '/', '\\', '-',
        '_', '.', '~', '!', '\'', '"', '\0', '\u00E9', '\u2713', '\u65E5', 0x1F680
    };
    private static final int[] NAME_POINTS = {
        'a', 'Z', '0', '9', '%', '|', ',', ' ', '=', ':', ';', '/', '-', '_', '.', '~', '!', '\'',
        '"', '\u00E9', '\u2713', '\u65E5', 0x1F680
    };

    private static String text(Random rng, int maxCodePoints, int[] points) {
        int n = rng.nextInt(maxCodePoints + 1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < n; i++) out.appendCodePoint(points[rng.nextInt(points.length)]);
        return out.toString();
    }

    private static String randomString(Random rng, int maxCodePoints) {
        return text(rng, maxCodePoints, TEXT_POINTS);
    }

    private static String randomName(Random rng, int maxCodePoints) {
        int n = 1 + rng.nextInt(maxCodePoints);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < n; i++) {
            int cp;
            do cp = NAME_POINTS[rng.nextInt(NAME_POINTS.length)];
            while (i == 0 || i == n - 1 ? Character.isWhitespace(cp) : false);
            out.appendCodePoint(cp);
        }
        return out.toString();
    }

    private static String randomId(Random rng, int length) {
        String alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < length; i++)
            out.append(alphabet.charAt(rng.nextInt(alphabet.length())));
        return out.toString();
    }

    private static String randomPkg(Random rng, boolean homeLayoutSafe) {
        String base =
                homeLayoutSafe
                        ? "abcdefghijklmnopqrstuvwxyz0123456789.-_"
                        : "abcdefghijklmnopqrstuvwxyz0123456789.-_%|, \u00E9\u2713\u65E5";
        int len = 1 + rng.nextInt(20);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < len; i++) {
            int cp = base.codePointAt(0);
            int index = rng.nextInt(base.codePointCount(0, base.length()));
            cp = base.codePointAt(base.offsetByCodePoints(0, index));
            if (i == 0 || i == len - 1) {
                while (Character.isWhitespace(cp) || Character.isISOControl(cp)) {
                    index = rng.nextInt(base.codePointCount(0, base.length()));
                    cp = base.codePointAt(base.offsetByCodePoints(0, index));
                }
            }
            out.appendCodePoint(cp);
        }
        String pkg = out.toString().trim();
        if (pkg.isEmpty() || !Folders.validPkg(pkg)) return "pkg" + rng.nextInt(1000);
        if (homeLayoutSafe && (pkg.contains(",") || pkg.contains("\n") || pkg.contains("\r")))
            return "pkg" + rng.nextInt(1000);
        return pkg;
    }

    private static Set<String> set(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    private static List<Folders.Folder> randomFolders(Random rng, int maxFolders) {
        int count = rng.nextInt(maxFolders + 1);
        ArrayList<Folders.Folder> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        Set<String> claimed = new HashSet<>();
        for (int i = 0; i < count; i++) {
            String id = randomId(rng, 1 + rng.nextInt(Folders.MAX_ID));
            while (!ids.add(id)) id = randomId(rng, 1 + rng.nextInt(Folders.MAX_ID));
            String name = randomName(rng, Folders.MAX_NAME);
            ArrayList<String> pkgs = new ArrayList<>();
            int n = rng.nextInt(5);
            for (int j = 0; j < n; j++) {
                String pkg = randomPkg(rng, false);
                if (claimed.add(pkg)) pkgs.add(pkg);
            }
            out.add(new Folders.Folder(id, name, pkgs));
        }
        return out;
    }

    // ---- Folders ----

    @Test
    public void foldersSeededRoundTripAndIdentity() {
        Random rng = new Random(0x0F01D3EL);
        for (int iter = 0; iter < ITERATIONS; iter++) {
            List<Folders.Folder> input = randomFolders(rng, Folders.MAX_FOLDERS);
            String encoded = Folders.serialize(input);
            ArrayList<Folders.Folder> parsed = Folders.parse(encoded);
            assertEquals(input.size(), parsed.size());
            for (int i = 0; i < input.size(); i++) {
                assertEquals(input.get(i).id, parsed.get(i).id);
                assertEquals(input.get(i).name, parsed.get(i).name);
                assertEquals(input.get(i).pkgs, parsed.get(i).pkgs);
            }
            assertEquals(encoded, Folders.serialize(parsed));
            assertEquals(encoded, Folders.serialize(Folders.parse(Folders.serialize(parsed))));
        }
    }

    @Test
    public void foldersMalformedTruncatedAndCapsNeverCrash() {
        Random rng = new Random(0x0F01D3FL);
        String alphabet = "%|,\n\r09aAfF -_/:\\✓";
        for (int iter = 0; iter < ITERATIONS; iter++) {
            int len = rng.nextInt(80);
            StringBuilder bad = new StringBuilder();
            for (int i = 0; i < len; i++)
                bad.append(alphabet.charAt(rng.nextInt(alphabet.length())));
            ArrayList<Folders.Folder> parsed = Folders.parse(bad.toString());
            String canonical = Folders.serialize(parsed);
            assertEquals(canonical, Folders.serialize(Folders.parse(canonical)));
            assertTrue(parsed.size() <= Folders.MAX_FOLDERS);
            Set<String> ids = new HashSet<>();
            Set<String> pkgs = new HashSet<>();
            for (Folders.Folder folder : parsed) {
                assertTrue(Folders.validId(folder.id));
                assertTrue(ids.add(folder.id));
                assertNotNull(Folders.cleanName(folder.name));
                for (String pkg : folder.pkgs) {
                    assertTrue(Folders.validPkg(pkg));
                    assertTrue("one folder per package", pkgs.add(pkg));
                }
            }
            List<Folders.Folder> valid = randomFolders(rng, 4);
            String good = Folders.serialize(valid);
            if (!good.isEmpty()) {
                String truncated = good.substring(0, rng.nextInt(good.length()));
                String truncatedCanonical = Folders.serialize(Folders.parse(truncated));
                assertEquals(
                        truncatedCanonical, Folders.serialize(Folders.parse(truncatedCanonical)));
            }
        }
        // Over-cap input keeps only MAX_FOLDERS; duplicate ids and packages are dropped safely.
        ArrayList<Folders.Folder> many = new ArrayList<>();
        for (int i = 0; i < Folders.MAX_FOLDERS + 5; i++)
            many.add(new Folders.Folder("f" + i, "N" + i, Arrays.asList("pkg." + i)));
        assertEquals(Folders.MAX_FOLDERS, Folders.parse(Folders.serialize(many)).size());
        ArrayList<Folders.Folder> duplicates = new ArrayList<>();
        duplicates.add(new Folders.Folder("f", "One", Arrays.asList("com.a", "com.b")));
        duplicates.add(new Folders.Folder("f", "Two", Arrays.asList("com.c")));
        duplicates.add(new Folders.Folder("g", "Two", Arrays.asList("com.a", "com.a")));
        String encoded = Folders.serialize(duplicates);
        ArrayList<Folders.Folder> parsed = Folders.parse(encoded);
        assertEquals(2, parsed.size());
        assertEquals("One", parsed.get(0).name);
        assertEquals(Arrays.asList("com.a", "com.b"), parsed.get(0).pkgs);
        assertEquals("Two", parsed.get(1).name);
        assertTrue(parsed.get(1).pkgs.isEmpty());
        assertNull(Folders.cleanName("x".repeat(Folders.MAX_NAME + 1)));
        assertNull(Folders.cleanName("bad\nname"));
        assertEquals("trimmed", Folders.cleanName("  trimmed  "));
    }

    // ---- AppNames ----

    @Test
    public void appNamesSeededRoundTripCapsAndInvalidClearing() {
        Random rng = new Random(0x0A99E5EL);
        for (int iter = 0; iter < ITERATIONS; iter++) {
            LinkedHashMap<String, String> map = new LinkedHashMap<>();
            int count = rng.nextInt(8);
            for (int i = 0; i < count; i++) {
                String pkg = randomPkg(rng, false);
                if (map.containsKey(pkg)) continue;
                map.put(pkg, randomName(rng, AppNames.MAX_NAME));
            }
            String encoded = AppNames.serialize(map);
            LinkedHashMap<String, String> parsed = AppNames.parse(encoded);
            assertEquals(map, parsed);
            assertEquals(encoded, AppNames.serialize(parsed));
            for (Map.Entry<String, String> e : map.entrySet()) {
                assertEquals(e.getValue(), AppNames.label(encoded, e.getKey(), "fallback"));
            }
            assertEquals("fallback", AppNames.label(encoded, "not.installed.pkg", "fallback"));

            String saved = encoded;
            String pkg = "com.example.app";
            String overLong = "N".repeat(AppNames.MAX_NAME + 1);
            String withOld = AppNames.set(saved, pkg, "Old");
            assertEquals(withOld, AppNames.set(withOld, pkg, overLong));
            assertEquals("Old", AppNames.parse(withOld).get(pkg));
            assertEquals(AppNames.clear(withOld, pkg), AppNames.set(withOld, pkg, "   "));
            assertEquals(withOld, AppNames.set(withOld, "bad\npkg", "X"));
            String trimmed = AppNames.set(withOld, pkg, "  New  ");
            assertEquals("New", AppNames.parse(trimmed).get(pkg));
            String cleared = AppNames.clear(trimmed, pkg);
            assertFalse(AppNames.parse(cleared).containsKey(pkg));
            assertEquals(cleared, AppNames.set(cleared, pkg, ""));
        }
        for (int iter = 0; iter < ITERATIONS; iter++) {
            String bad = randomString(rng, 60);
            LinkedHashMap<String, String> parsed = AppNames.parse(bad);
            String canonical = AppNames.serialize(parsed);
            assertEquals(canonical, AppNames.serialize(AppNames.parse(canonical)));
        }
        // Duplicate records: first valid record wins; malformed records are ignored.
        LinkedHashMap<String, String> first = AppNames.parse("com.a|First\ncom.a|Second\nbad");
        assertEquals("First", first.get("com.a"));
        assertEquals(1, first.size());
    }

    // ---- HomeLayout / HomeRows ----

    @Test
    public void homeLayoutSeededTokenRoundTripOrderAndMalformedSafety() {
        Random rng = new Random(0x0A0E1A7L);
        for (int iter = 0; iter < ITERATIONS; iter++) {
            ArrayList<HomeItem> items = new ArrayList<>();
            Set<String> keys = new HashSet<>();
            int count = rng.nextInt(15);
            for (int i = 0; i < count; i++) {
                HomeItem item =
                        rng.nextInt(3) == 0
                                ? HomeItem.folder(randomId(rng, 1 + rng.nextInt(12)))
                                : HomeItem.app(randomPkg(rng, true));
                if (keys.add(item.key())) items.add(item);
            }
            String encoded = HomeLayout.serialize(items);
            ArrayList<HomeItem> parsed = HomeLayout.parse(encoded);
            assertEquals(items, parsed);
            assertEquals(encoded, HomeLayout.serialize(parsed));
            // The parser also accepts comma separators and drops duplicates/invalid tokens.
            String messy = encoded.replace('\n', ',') + ",bad,,a:,f:bad id,a:" + "com.x";
            ArrayList<HomeItem> messyParsed = HomeLayout.parse(messy);
            assertEquals(
                    HomeLayout.serialize(messyParsed),
                    HomeLayout.serialize(HomeLayout.parse(HomeLayout.serialize(messyParsed))));
            assertTrue(messyParsed.contains(HomeItem.app("com.x")));
        }
        String alphabet = "af:,|\n\r% -0123456789AZ";
        for (int iter = 0; iter < ITERATIONS; iter++) {
            int len = rng.nextInt(100);
            StringBuilder bad = new StringBuilder();
            for (int i = 0; i < len; i++)
                bad.append(alphabet.charAt(rng.nextInt(alphabet.length())));
            ArrayList<HomeItem> parsed = HomeLayout.parse(bad.toString());
            String canonical = HomeLayout.serialize(parsed);
            assertEquals(canonical, HomeLayout.serialize(HomeLayout.parse(canonical)));
            Set<String> keys = new HashSet<>();
            for (HomeItem item : parsed) assertTrue(keys.add(item.key()));
        }
        // Large input and duplicate/null entries are bounded/dropped without crashing.
        ArrayList<HomeItem> huge = new ArrayList<>();
        for (int i = 0; i < 2000; i++) huge.add(HomeItem.app("com.example." + (i % 50)));
        assertEquals(50, HomeLayout.parse(HomeLayout.serialize(huge)).size());
        assertTrue(HomeLayout.serialize(Arrays.asList(null, null)).isEmpty());
    }

    @Test
    public void homeRowsSeededNormalizationAlwaysKeepsAppsOnce() {
        Random rng = new Random(0x0A0E9A7L);
        String alphabet = "continue,recent,appsCONTINUE RECENT APPS\n\r,unknown";
        for (int iter = 0; iter < ITERATIONS; iter++) {
            int len = rng.nextInt(40);
            StringBuilder raw = new StringBuilder();
            for (int i = 0; i < len; i++)
                raw.append(alphabet.charAt(rng.nextInt(alphabet.length())));
            String normalized = HomeRows.normalize(raw.toString());
            ArrayList<String> rows = HomeRows.rows(raw.toString());
            assertTrue(rows.contains(HomeRows.APPS));
            assertEquals(rows.size(), new LinkedHashSet<>(rows).size());
            assertTrue(rows.size() <= 3);
            for (String row : rows)
                assertTrue(
                        row.equals(HomeRows.CONTINUE)
                                || row.equals(HomeRows.RECENT)
                                || row.equals(HomeRows.APPS));
            assertEquals(normalized, HomeRows.normalize(normalized));
            assertEquals(normalized, HomeRows.serialize(rows));
            assertTrue(HomeRows.hasContinue(normalized) == rows.contains(HomeRows.CONTINUE));
            assertTrue(HomeRows.hasRecent(normalized) == rows.contains(HomeRows.RECENT));
            String swapped = HomeRows.swapRails(normalized);
            assertEquals(swapped, HomeRows.swapRails(swapped));
            String toggled =
                    HomeRows.enabled(normalized, HomeRows.RECENT, !HomeRows.hasRecent(normalized));
            assertEquals(!HomeRows.hasRecent(normalized), HomeRows.hasRecent(toggled));
            assertTrue(HomeRows.hasContinue(HomeRows.enabled(normalized, HomeRows.CONTINUE, true)));
            assertTrue(
                    HomeRows.hasContinue(HomeRows.enabled(normalized, HomeRows.CONTINUE, false))
                            == false);
        }
        assertEquals("continue,apps", HomeRows.normalize(""));
        assertEquals("apps", HomeRows.normalize("bogus"));
        assertEquals("recent,continue,apps", HomeRows.normalize("recent,continue"));
    }

    // ---- BackupFormat settings and manifest codecs ----

    private static Object randomValue(Random rng, BackupFormat.Kind kind) {
        switch (kind) {
            case BOOLEAN:
                return rng.nextBoolean();
            case INTEGER:
                int[] values = {0, 1, -1, 2, 7, Integer.MAX_VALUE, Integer.MIN_VALUE};
                return values[rng.nextInt(values.length)];
            case STRING:
                return randomString(rng, 40);
            case STRING_SET:
                int n = rng.nextInt(6);
                Set<String> set = new HashSet<>();
                for (int i = 0; i < n; i++) set.add(randomString(rng, 12));
                return set;
            default:
                throw new AssertionError(kind);
        }
    }

    private static List<String> backupKeyPool() {
        ArrayList<String> keys = new ArrayList<>(BackupFormat.allowedKeys());
        String[] ids = {"me", "kid1", "a_b", "x-9", "abc"};
        ArrayList<String> bases = new ArrayList<>(ProfileKeys.PERSONAL_KEYS);
        bases.add(ProfileKeys.KID_ALLOWED);
        bases.add(ProfileKeys.LOCKED);
        for (String id : ids)
            for (String base : bases) {
                String key = ProfileKeys.key(id, base);
                assertNotNull(key);
                keys.add(key);
            }
        return keys;
    }

    @Test
    public void backupFormatSettingsSeededRoundTripAndCanonicalRejection() throws Exception {
        Random rng = new Random(0xBACF0E1L);
        List<String> pool = backupKeyPool();
        for (int iter = 0; iter < ITERATIONS; iter++) {
            TreeMap<String, Object> map = new TreeMap<>();
            int count = rng.nextInt(9);
            for (int i = 0; i < count; i++) {
                String key = pool.get(rng.nextInt(pool.size()));
                BackupFormat.Kind kind = BackupFormat.kindOf(key);
                assertNotNull(key, kind);
                map.put(key, randomValue(rng, kind));
            }
            String encoded = BackupFormat.encodeSettings(map);
            if (map.isEmpty()) assertEquals("", encoded);
            else assertTrue(encoded.endsWith("\n"));
            Map<String, Object> decoded = BackupFormat.decodeSettings(encoded);
            assertEquals(map, decoded);
            assertEquals(encoded, BackupFormat.encodeSettings(decoded));
        }
        // Empty text is valid; unknown or mistyped keys cannot encode.
        assertTrue(BackupFormat.decodeSettings("").isEmpty());
        assertEquals("", BackupFormat.encodeSettings(new TreeMap<>()));
        for (String key :
                new String[] {
                    "pin_hash",
                    "restore_txn",
                    "net_receipt",
                    "crashes",
                    "weather_json",
                    "p.me.pin_hash",
                    "p.me.pin",
                    "p.me.unknown"
                }) {
            TreeMap<String, Object> bad = new TreeMap<>();
            bad.put(key, "x");
            try {
                BackupFormat.encodeSettings(bad);
                fail("should reject key " + key);
            } catch (BackupFormat.Invalid expected) {
            }
        }
        // Oversized encoding/decoding is rejected deterministically.
        TreeMap<String, Object> huge = new TreeMap<>();
        huge.put("p.me.name", "a".repeat(BackupFormat.MAX_PREFS_BYTES + rng.nextInt(40) + 1));
        try {
            BackupFormat.encodeSettings(huge);
            fail("over-cap settings should fail");
        } catch (BackupFormat.Invalid expected) {
            assertTrue(expected.getMessage().contains("too large"));
        }
        for (int iter = 0; iter < 30; iter++) {
            String over = "a".repeat(BackupFormat.MAX_PREFS_BYTES + 1 + rng.nextInt(64));
            try {
                BackupFormat.decodeSettings(over);
                fail("over-cap decode should fail");
            } catch (BackupFormat.Invalid expected) {
            }
        }
        // Random garbage and corrupted canonical text never throws unexpected errors; valid
        // results can only be canonical text whose re-encoding is byte-identical.
        for (int iter = 0; iter < ITERATIONS; iter++) {
            String garbage = randomString(rng, 120);
            try {
                Map<String, Object> decoded = BackupFormat.decodeSettings(garbage);
                assertEquals(garbage, BackupFormat.encodeSettings(decoded));
            } catch (BackupFormat.Invalid expected) {
            }
            TreeMap<String, Object> map = new TreeMap<>();
            map.put("p.me.name", randomString(rng, 20));
            String canonical = BackupFormat.encodeSettings(map);
            String corrupted = corruptSettings(rng, canonical);
            try {
                Map<String, Object> decoded = BackupFormat.decodeSettings(corrupted);
                assertEquals(corrupted, BackupFormat.encodeSettings(decoded));
            } catch (BackupFormat.Invalid expected) {
            }
        }
        // Seeded deterministic invalid mutations are always rejected.
        for (int iter = 0; iter < ITERATIONS; iter++) {
            TreeMap<String, Object> map = new TreeMap<>();
            map.put("p.me.name", randomName(rng, 12));
            map.put("p.me.glass", rng.nextBoolean());
            map.put("p.me.wallpaper", rng.nextInt(20));
            map.put("p.me.hidden", set(randomPkg(rng, false), randomPkg(rng, false)));
            String canonical = BackupFormat.encodeSettings(map);
            String invalid = guaranteedInvalidSettings(rng, canonical);
            try {
                BackupFormat.decodeSettings(invalid);
                fail("should reject invalid settings: " + invalid);
            } catch (BackupFormat.Invalid expected) {
            }
        }
    }

    private static String corruptSettings(Random rng, String text) {
        if (text.isEmpty()) return text;
        int at = rng.nextInt(text.length());
        char replacement = "ab01=%\n,|:é".charAt(rng.nextInt(10));
        return text.substring(0, at) + replacement + text.substring(at + 1);
    }

    private static String guaranteedInvalidSettings(Random rng, String text) {
        String[] firstLine = text.isEmpty() ? new String[] {"p.me.name=s:a"} : text.split("\n");
        switch (rng.nextInt(7)) {
            case 0:
                return text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
            case 1:
                return text + "\n";
            case 2:
                return text + "unknown=s:x\n";
            case 3:
                return text + "é\n";
            case 4:
                return text.isEmpty() ? "p.me.name=s:%2\n" : text + firstLine[0] + "\n";
            case 5:
                return text.replace("=b:", "=s:").replace("=i:", "=b:").replace("=s:", "=i:");
            default:
                return text + "p.me.name=s:%G1\n";
        }
    }

    @Test
    public void backupFormatManifestSeededRoundTripAndCorruptionRejection() throws Exception {
        Random rng = new Random(0xA1F35E7L);
        for (int iter = 0; iter < ITERATIONS; iter++) {
            ArrayList<String> assets = new ArrayList<>();
            if (rng.nextBoolean()) assets.add(BackupFormat.PHOTO);
            int tiles = rng.nextInt(5);
            for (int i = 0; i < tiles; i++)
                assets.add(
                        BackupFormat.TILE_ENTRY_PREFIX
                                + String.format(
                                        java.util.Locale.ROOT,
                                        "%064x",
                                        rng.nextLong() & Long.MAX_VALUE)
                                + TileArtFiles.EXT);
            String app = randomName(rng, 20).replace('\n', 'x').replace('\r', 'x');
            int schema = 1 + rng.nextInt(6);
            BackupFormat.Manifest manifest = BackupFormat.manifest(app, schema, assets);
            String text = BackupFormat.manifestText(manifest);
            BackupFormat.Manifest parsed = BackupFormat.parseManifest(text);
            assertEquals(1, parsed.format);
            assertEquals(app, parsed.app);
            assertEquals(schema, parsed.schema);
            assertEquals(new java.util.TreeSet<>(assets), new java.util.TreeSet<>(parsed.assets));
            assertEquals(text, BackupFormat.manifestText(parsed));
        }
        for (int iter = 0; iter < ITERATIONS; iter++) {
            String garbage = randomString(rng, 100);
            try {
                BackupFormat.Manifest parsed = BackupFormat.parseManifest(garbage);
                assertEquals(garbage, BackupFormat.manifestText(parsed));
            } catch (BackupFormat.Invalid expected) {
            }
        }
        for (String bad :
                new String[] {
                    "",
                    "format=1\napp=1\nschema=4",
                    "format=1\nschema=4\napp=1\n",
                    "format=1\napp=1\nschema=0\n",
                    "format=2\napp=1\nschema=4\n",
                    "format=1\napp=1\nschema=4\nasset=photo.jpg\nasset=photo.jpg\n",
                    "format=1\napp=1\nschema=4\nasset=../evil\n",
                    "format=1\napp=1\nschema=4\nextra=1\n",
                    "format=1\napp=1\nschema=4\r\n"
                }) {
            try {
                BackupFormat.parseManifest(bad);
                fail("manifest should be rejected: " + bad.replace("\n", "\\n"));
            } catch (BackupFormat.Invalid expected) {
            }
        }
        ArrayList<String> tooMany = new ArrayList<>();
        for (int i = 0; i < BackupFormat.MAX_ENTRIES - 1; i++)
            tooMany.add(
                    BackupFormat.TILE_ENTRY_PREFIX
                            + String.format(java.util.Locale.ROOT, "%064x", i + 1)
                            + TileArtFiles.EXT);
        try {
            BackupFormat.manifest("1.0.0", 4, tooMany);
            fail("too many assets should fail");
        } catch (BackupFormat.Invalid expected) {
        }
        String big = "a".repeat(BackupFormat.MAX_MANIFEST_BYTES + 1);
        try {
            BackupFormat.parseManifest(big);
            fail("oversized manifest should fail");
        } catch (BackupFormat.Invalid expected) {
        }
        try {
            BackupFormat.parseManifest("format=2\napp=1\nschema=4\n");
            fail("newer format should fail");
        } catch (BackupFormat.Invalid e) {
            assertTrue(e.newer);
        }
    }

    private static byte[] rawZip(List<String> names, List<byte[]> values) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < names.size(); i++) {
                zip.putNextEntry(new ZipEntry(names.get(i)));
                zip.write(values.get(i));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    @Test
    public void backupArchiveSeededBadNamesAreRejectedDeterministically() throws Exception {
        Random rng = new Random(0xBA0A3C4L);
        String alphabet = "/\\%. til_art0123456789abcdefAF_-";
        String manifest = "format=1\napp=1.0.0\nschema=4\n";
        String settings = "clock=b:true\n";
        List<String> badNames = new ArrayList<>();
        for (String bad :
                new String[] {
                    "../evil",
                    "/abs",
                    "tile_art/../evil.img",
                    "tile_art\\evil.img",
                    "tile_art/",
                    "tile_art/abc.img",
                    "evil.txt",
                    "foo/bar",
                    "photo.jpg/",
                    "manifest/",
                    "a\u0000b",
                    "a//b",
                    "tile_art/" + "A".repeat(64) + ".img"
                }) badNames.add(bad);
        while (badNames.size() < 80) {
            int len = 1 + rng.nextInt(50);
            StringBuilder name = new StringBuilder();
            for (int i = 0; i < len; i++)
                name.append(alphabet.charAt(rng.nextInt(alphabet.length())));
            String candidate = name.toString();
            if (candidate.equals(BackupFormat.MANIFEST)
                    || candidate.equals(BackupFormat.SETTINGS)
                    || candidate.equals(BackupFormat.PHOTO)
                    || BackupFormat.validAssetName(candidate)) continue;
            badNames.add(candidate);
        }
        for (String bad : badNames) {
            byte[] archive =
                    rawZip(
                            Arrays.asList(BackupFormat.MANIFEST, BackupFormat.SETTINGS, bad),
                            Arrays.asList(
                                    manifest.getBytes(StandardCharsets.UTF_8),
                                    settings.getBytes(StandardCharsets.UTF_8),
                                    new byte[] {1}));
            String first = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    BackupFormat.readArchive(new ByteArrayInputStream(archive));
                    fail("bad entry accepted: " + bad);
                } catch (BackupFormat.Invalid e) {
                    if (first == null) first = e.getMessage();
                    else assertEquals("deterministic rejection for " + bad, first, e.getMessage());
                }
            }
            assertNotNull(first);
        }
        for (int iter = 0; iter < ITERATIONS; iter++) {
            StringBuilder candidate = new StringBuilder();
            int len = rng.nextInt(90);
            for (int i = 0; i < len; i++)
                candidate.append(alphabet.charAt(rng.nextInt(alphabet.length())));
            String name = candidate.toString();
            boolean valid = BackupFormat.validAssetName(name);
            boolean pattern =
                    "photo.jpg".equals(name) || name.matches("tile_art/[0-9a-f]{64}\\.img");
            assertEquals(name, pattern, valid);
        }
    }

    // ---- ReleaseVersion ----

    private static final String[] NUMERIC_IDS = {"0", "1", "2", "9", "10", "42", "100"};
    private static final String[] LEXICAL_IDS = {"alpha", "beta", "rc1", "a-b", "Z", "x1"};
    private static final String[] CORE_NUMBERS = {
        "0", "1", "2", "7", "9", "10", "42", "999", "999999999"
    };

    private static String validTag(Random rng) {
        String major = CORE_NUMBERS[rng.nextInt(CORE_NUMBERS.length)];
        String minor = CORE_NUMBERS[rng.nextInt(CORE_NUMBERS.length)];
        String patch = CORE_NUMBERS[rng.nextInt(CORE_NUMBERS.length)];
        StringBuilder out = new StringBuilder();
        if (rng.nextInt(3) == 0) out.append('v');
        out.append(major).append('.').append(minor).append('.').append(patch);
        if (rng.nextInt(2) == 0) {
            out.append('-');
            int parts = 1 + rng.nextInt(3);
            for (int i = 0; i < parts; i++) {
                if (i > 0) out.append('.');
                if (rng.nextInt(2) == 0) out.append(NUMERIC_IDS[rng.nextInt(NUMERIC_IDS.length)]);
                else out.append(LEXICAL_IDS[rng.nextInt(LEXICAL_IDS.length)]);
            }
        }
        if (rng.nextInt(3) == 0) {
            StringBuilder build = new StringBuilder("+");
            int parts = 1 + rng.nextInt(2);
            for (int i = 0; i < parts; i++) {
                if (i > 0) build.append('.');
                build.append(((i + rng.nextInt(3)) % 2 == 0 ? "build" : "001") + rng.nextInt(9));
            }
            if (out.length() + build.length() <= ReleaseVersion.MAX_TAG) out.append(build);
        }
        return out.toString();
    }

    private static int sign(int value) {
        return Integer.compare(value, 0);
    }

    @Test
    public void releaseVersionSeededOrderLawsAndMalformedRejection() {
        Random rng = new Random(0x5E1EA5EL);
        ArrayList<String> valid = new ArrayList<>();
        String[] cores = {"0.0.0", "0.0.1", "0.1.0", "1.0.0", "1.2.3", "2.0.0", "10.0.0"};
        for (int iter = 0; iter < 3 * ITERATIONS; iter++) {
            String tag = validTag(rng);
            ReleaseVersion parsed = ReleaseVersion.parse(tag);
            assertNotNull(tag, parsed);
            String normalized = ReleaseVersion.normalizeTag(tag);
            assertNotNull(normalized);
            assertEquals(normalized, parsed.toString());
            assertEquals(normalized, ReleaseVersion.normalizeTag(normalized));
            assertEquals(normalized, ReleaseVersion.normalizeTag(ReleaseVersion.normalizeTag(tag)));
            assertTrue(
                    "normalize identity/idempotence",
                    normalized.equals(ReleaseVersion.normalizeTag(normalized)));
            assertEquals(0, ReleaseVersion.compare(parsed, ReleaseVersion.parse(tag)));
            if (valid.size() < 30) valid.add(tag);
            // Prerelease sanity: a prerelease sorts before the same core's stable release.
            int dash = tag.indexOf('-');
            if (dash > 0) {
                String core = tag.startsWith("v") ? tag.substring(1, dash) : tag.substring(0, dash);
                assertTrue(tag, ReleaseVersion.compare(tag, core) < 0);
                assertTrue(tag, ReleaseVersion.isNewer(tag, core));
            }
            // Build metadata is ignored in ordering and normalization.
            int plus = tag.indexOf('+');
            if (plus > 0) {
                String withoutBuild = tag.substring(0, plus);
                assertEquals(normalized, ReleaseVersion.normalizeTag(withoutBuild));
                assertEquals(0, ReleaseVersion.compare(tag, withoutBuild));
            }
        }
        // Reflexivity, antisymmetry and sampled transitivity.
        for (String a : valid) {
            assertEquals(a, 0, ReleaseVersion.compare(a, a));
            for (String b : valid) {
                int ab = ReleaseVersion.compare(a, b);
                int ba = ReleaseVersion.compare(b, a);
                assertEquals(a + " vs " + b, sign(ab), -sign(ba));
            }
        }
        for (int iter = 0; iter < 300; iter++) {
            String a = valid.get(rng.nextInt(valid.size()));
            String b = valid.get(rng.nextInt(valid.size()));
            String c = valid.get(rng.nextInt(valid.size()));
            if (ReleaseVersion.compare(a, b) <= 0 && ReleaseVersion.compare(b, c) <= 0)
                assertTrue(a + " <= " + b + " <= " + c, ReleaseVersion.compare(a, c) <= 0);
        }
        // Explicit prerelease ordering sanity on random cores.
        for (int iter = 0; iter < ITERATIONS; iter++) {
            String stable = cores[rng.nextInt(cores.length)];
            String pre = stable + "-" + NUMERIC_IDS[rng.nextInt(NUMERIC_IDS.length)];
            assertTrue(stable, ReleaseVersion.compare(pre, stable) < 0);
            String lexical = stable + "-" + LEXICAL_IDS[rng.nextInt(LEXICAL_IDS.length)];
            assertTrue(ReleaseVersion.isNewer(lexical, stable));
            assertFalse(ReleaseVersion.isNewer(stable, lexical));
            assertTrue(ReleaseVersion.compare(stable + "-2", stable + "-10") < 0);
            assertTrue(ReleaseVersion.compare(stable + "-1", stable + "-alpha") < 0);
        }

        String[] malformed = {
            null,
            "",
            "v",
            "V1.2.3",
            "1",
            "1.2",
            "1.2.3.4",
            " 1.2.3",
            "1.2.3 ",
            "1.2.3\n",
            "1.2.3-",
            "1.2.3-+build",
            "1.2.3+",
            "1.2.3+a..b",
            "1.2.3-.beta",
            "1.2.3-beta..1",
            "01.2.3",
            "1.02.3",
            "1.2.03",
            "1.2.3-01",
            "1.2.3-β",
            "1.2.3+build!",
            "1.2.3-01+ok",
            "1000000000.0.0",
            "v1.2.3-" + "a".repeat(ReleaseVersion.MAX_TAG)
        };
        for (String bad : malformed) {
            assertNull(String.valueOf(bad), ReleaseVersion.parse(bad));
            assertNull(String.valueOf(bad), ReleaseVersion.normalizeTag(bad));
            assertFalse(ReleaseVersion.isNewer(bad, "1.0.0"));
            assertFalse(ReleaseVersion.isNewer("1.0.0", bad));
            assertEquals(0, ReleaseVersion.compare("1.0.0", bad));
        }
        String alphabet = "0123456789.-+vaA!_ \t\nü";
        for (int iter = 0; iter < ITERATIONS * 2; iter++) {
            int len = rng.nextInt(30);
            StringBuilder candidate = new StringBuilder();
            for (int i = 0; i < len; i++)
                candidate.append(alphabet.charAt(rng.nextInt(alphabet.length())));
            String raw = candidate.toString();
            ReleaseVersion parsed = ReleaseVersion.parse(raw);
            String normalized = ReleaseVersion.normalizeTag(raw);
            if (parsed == null) {
                assertNull(raw, normalized);
            } else {
                assertNotNull(raw, normalized);
                assertEquals(normalized, parsed.toString());
                assertEquals(normalized, ReleaseVersion.normalizeTag(normalized));
            }
        }
    }

    // ---- Net URL rules ----

    private static final Net.Resolver FAKE_PUBLIC =
            host ->
                    new InetAddress[] {
                        InetAddress.getByName(
                                host.equals("private.example") ? "192.0.2.1" : "93.184.216.34")
                    };

    private static final Net.Resolver FAKE_MIXED =
            host ->
                    new InetAddress[] {
                        InetAddress.getByName(
                                host.equals("private.example") ? "192.0.2.1" : "93.184.216.34"),
                        InetAddress.getByName(
                                host.equals("mixed.example") ? "192.0.2.1" : "93.184.216.34")
                    };

    private static boolean expectedAllowed(
            String scheme,
            String auth,
            String host,
            String port,
            String path,
            String query,
            String fragment,
            Net.Kind kind) {
        boolean https = scheme.equalsIgnoreCase("https");
        boolean noCredentials = auth.isEmpty();
        boolean portOk = port.isEmpty() || port.equals(":443");
        boolean publicHost = !host.equals("private.example");
        if (!https || !noCredentials || !portOk || !publicHost) return false;
        if (kind != Net.Kind.JSON) return true;
        if (!fragment.isEmpty()) return false;
        if (path.contains("%")) return false;
        if (host.equalsIgnoreCase("api.open-meteo.com")) return path.equals("/v1/forecast");
        if (host.equalsIgnoreCase("api.github.com"))
            return path.equals("/repos/madushas/shangos-launcher/releases/latest")
                    && query.isEmpty();
        return false;
    }

    @Test
    public void netUrlRulesSeededPolicyAndRedirectSafety() {
        Random rng = new Random(0x0E7A11L);
        String[] schemes = {"https", "https", "https", "HTTPS", "http", "ftp"};
        String[] states = {"", "", "", "user:pass@", "user@"};
        String[] hosts = {
            "api.open-meteo.com",
            "API.OPEN-METEO.COM",
            "api.github.com",
            "api.github.com.",
            "api.open-meteo.com.evil.example.com",
            "evil.example.com",
            "public.example",
            "private.example",
            "mixed.example"
        };
        String[] ports = {"", "", "", ":443", ":8443", ":80"};
        String[] paths = {
            "/v1/forecast",
            "/repos/madushas/shangos-launcher/releases/latest",
            "/v1/%66orecast",
            "/v1/../v1/forecast",
            "/v1/forecast/",
            "/repos/madushas/shangos-launcher/releases/other",
            "/",
            "/images/a%2Fb.jpg",
            "/images/../a.jpg",
            "/image.jpg"
        };
        String[] queries = {"", "", "", "?x=1", "?a=%20"};
        String[] fragments = {"", "", "", "", "#frag"};

        for (int iter = 0; iter < 3 * ITERATIONS; iter++) {
            String scheme = schemes[rng.nextInt(schemes.length)];
            String auth = states[rng.nextInt(states.length)];
            String host = hosts[rng.nextInt(hosts.length)];
            String port = ports[rng.nextInt(ports.length)];
            String path = paths[rng.nextInt(paths.length)];
            String query = queries[rng.nextInt(queries.length)];
            String fragment = fragments[rng.nextInt(fragments.length)];
            String url = scheme + "://" + auth + host + port + path + query + fragment;
            Net.Kind kind = rng.nextBoolean() ? Net.Kind.JSON : Net.Kind.IMAGE;
            boolean expected =
                    expectedAllowed(scheme, auth, host, port, path, query, fragment, kind);
            try {
                URL checked = Net.check(url, kind, FAKE_PUBLIC);
                if (!expected) fail("should be blocked: " + url + " (" + kind + ")");
                assertNotNull(checked);
                assertEquals(
                        url,
                        host.toLowerCase(java.util.Locale.ROOT),
                        checked.getHost().toLowerCase(java.util.Locale.ROOT));
            } catch (IOException e) {
                if (expected) fail(url + " (" + kind + ") should have been allowed: " + e);
            }
            if (host.equals("mixed.example")) {
                try {
                    Net.check(url, kind, FAKE_MIXED);
                    fail("mixed private/public DNS answer must be blocked: " + url);
                } catch (IOException expectedError) {
                }
            }
        }
        // Malformed URLs never crash; they are rejected as Blocked/other IOException.
        for (String bad :
                new String[] {
                    null,
                    "",
                    "not a url",
                    "https://[bad",
                    "https://user@:443/a",
                    "https:///path",
                    "https://example.com/" + "a".repeat(2100)
                }) {
            try {
                Net.check(bad, Net.Kind.IMAGE, FAKE_PUBLIC);
                fail("malformed URL accepted: " + bad);
            } catch (IOException expected) {
            }
        }
        // Direct pure path policy: exact hosts and exact case-sensitive paths only.
        String[] pathHosts = {
            "api.open-meteo.com", "API.OPEN-METEO.COM", "api.github.com", "other.example", null
        };
        String[] pathValues = {
            "/v1/forecast",
            Net.GITHUB_LATEST_PATH,
            "/v1/forecast?x=1",
            "/repos/madushas/shangos-launcher/releases/other",
            "/V1/forecast",
            "/v1/forecast/",
            null
        };
        for (int iter = 0; iter < ITERATIONS; iter++) {
            String host = pathHosts[rng.nextInt(pathHosts.length)];
            String path = pathValues[rng.nextInt(pathValues.length)];
            boolean expected;
            if (host == null || path == null) expected = false;
            else if (host.equalsIgnoreCase("api.github.com"))
                expected = Net.GITHUB_LATEST_PATH.equals(path);
            else if (host.equalsIgnoreCase("api.open-meteo.com"))
                expected = "/v1/forecast".equals(path);
            else expected = false;
            assertEquals(host + " " + path, expected, Net.jsonPathAllowed(host, path));
        }
        for (int iter = 0; iter < ITERATIONS; iter++) {
            String origin = hosts[rng.nextInt(hosts.length)];
            String next = hosts[rng.nextInt(hosts.length)];
            assertTrue(Net.redirectHostAllowed(Net.Kind.IMAGE, origin, next));
            boolean same = origin != null && origin.equalsIgnoreCase(next);
            assertEquals(
                    origin + " -> " + next,
                    same,
                    Net.redirectHostAllowed(Net.Kind.JSON, origin, next));
        }
        assertTrue(Net.redirectHostAllowed(Net.Kind.IMAGE, null, null));
        assertFalse(Net.redirectHostAllowed(Net.Kind.JSON, null, "api.github.com"));
        assertTrue(Net.jsonPathAllowed("api.open-meteo.com", "/v1/forecast"));
        assertFalse(Net.jsonPathAllowed("api.open-meteo.com", "/v1/%66orecast"));
        assertTrue(Net.jsonPathAllowed("api.github.com", Net.GITHUB_LATEST_PATH));
        assertFalse(Net.jsonPathAllowed("api.github.com", Net.GITHUB_LATEST_PATH + "/"));
    }
}
