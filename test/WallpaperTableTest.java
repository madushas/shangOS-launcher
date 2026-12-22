package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guards the numbers that live in several places: the look table in {@code Wallpaper} (Android, so
 * not compiled here) is read as source text and checked against the pure defaults and the schema-5
 * photo slot. If a calm look is added, reordered or removed, this fails until every index is
 * updated together.
 */
public class WallpaperTableTest {
    private static final Words W = TestStrings.words();

    private static List<String> lookNameKeys() throws Exception {
        String source =
                new String(
                        Files.readAllBytes(
                                Paths.get("src", "dev", "madusha", "shangos", "Wallpaper.java")),
                        StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("\"(wallpaper_[a-z_]+)\"").matcher(source);
        List<String> names = new ArrayList<>();
        while (m.find()) if (!m.group(1).endsWith("_credit")) names.add(m.group(1));
        return names;
    }

    @Test
    public void lookTableMatchesTheDefaultAndTheSchemaFivePhotoSlot() throws Exception {
        List<String> names = lookNameKeys();
        assertEquals("eleven scenes + five calm looks + your photo", 17, names.size());
        assertEquals(
                Arrays.asList(
                        "wallpaper_calm_hush",
                        "wallpaper_calm_slate",
                        "wallpaper_calm_dusk",
                        "wallpaper_calm_moss",
                        "wallpaper_calm_drift"),
                names.subList(11, 16));
        assertEquals("wallpaper_your_photo", names.get(16));

        assertEquals("the default is the first calm look", 11, Prefs.DEFAULT_WALLPAPER);
        assertEquals(Prefs.DEFAULT_WALLPAPER, Profiles.DEFAULT_WALLPAPER);
        assertEquals(11, PrefsMigration.OLD_PHOTO_INDEX);
        assertEquals("the photo is the last look", 16, PrefsMigration.PHOTO_INDEX);
    }

    @Test
    public void defaultProfileStartsOnTheSameWallpaperAsPrefs() {
        assertEquals(Prefs.DEFAULT_WALLPAPER, Profiles.defaultProfile(W).wallpaper);
        assertEquals(
                Prefs.DEFAULT_WALLPAPER,
                new Profiles.Profile(W, "kid", "Kid", Profiles.Kind.KID).wallpaper);
    }
}
