package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import dev.madusha.shangos.SettingsRows.Context;
import dev.madusha.shangos.SettingsRows.Kind;
import dev.madusha.shangos.SettingsRows.Section;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;

/**
 * The rows of Settings as 0.7.1 showed them, written out by hand: the list in the catalogue must
 * stay exactly this, for every combination of what decides which rows show.
 */
public class SettingsRowsTest {
    private static List<String> titles(Section section, boolean below, boolean animates, boolean debug) {
        ArrayList<String> out = new ArrayList<>();
        for (SettingsRows.Spec s :
                SettingsRows.visible(section, new Context(below, animates, debug)))
            out.add(TestStrings.get(s.titleKey));
        return out;
    }

    private static List<String> ids(Section section, boolean below, boolean animates, boolean debug) {
        return ids(section, new Context(below, animates, debug));
    }

    private static List<String> ids(Section section, Context context) {
        ArrayList<String> out = new ArrayList<>();
        for (SettingsRows.Spec s : SettingsRows.visible(section, context)) out.add(s.id);
        return out;
    }

    @Test
    public void theSectionsAndTheirWordsAreThoseOfZeroSevenOne() {
        assertEquals(5, Section.values().length);
        assertEquals(
                Arrays.asList("Appearance", "Motion and sound", "Home", "Privacy", "System"),
                Arrays.asList(
                        TestStrings.get(Section.APPEARANCE.titleKey),
                        TestStrings.get(Section.MOTION.titleKey),
                        TestStrings.get(Section.HOME.titleKey),
                        TestStrings.get(Section.PRIVACY.titleKey),
                        TestStrings.get(Section.SYSTEM.titleKey)));
        assertEquals(
                "The wallpaper, glass and the greeting on Home.",
                TestStrings.get(Section.APPEARANCE.aboutKey));
        assertEquals(
                "How things move and sound, and how hard the TV works.",
                TestStrings.get(Section.MOTION.aboutKey));
        assertEquals(
                "The weather, widgets and how your apps are arranged.",
                TestStrings.get(Section.HOME.aboutKey));
        assertEquals(
                "What shangOS can reach, and what never leaves this TV.",
                TestStrings.get(Section.PRIVACY.aboutKey));
        assertEquals(
                "Profiles, locked apps, screen saver, home screen, setup and about.",
                TestStrings.get(Section.SYSTEM.aboutKey));
    }

    @Test
    public void appearanceWithThePanelBelowHomeHasNoHomeLayout() {
        assertEquals(
                Arrays.asList(
                        "Wallpaper",
                        "Look",
                        "Your name",
                        "Language",
                        "Clock",
                        "Now Playing chip",
                        "Home style",
                        "Layout size",
                        "Tile shape",
                        "Icon pack",
                        "Status icons",
                        "All apps",
                        "Names on tiles",
                        "High contrast",
                        "Text size"),
                titles(Section.APPEARANCE, true, true, false));
    }

    @Test
    public void appearanceWithAllAppsOnATabAddsHomeLayoutBeforeNames() {
        assertEquals(
                Arrays.asList(
                        "Wallpaper",
                        "Look",
                        "Your name",
                        "Language",
                        "Clock",
                        "Now Playing chip",
                        "Home style",
                        "Layout size",
                        "Tile shape",
                        "Icon pack",
                        "Status icons",
                        "All apps",
                        "Home layout",
                        "Names on tiles",
                        "High contrast",
                        "Text size"),
                titles(Section.APPEARANCE, false, true, false));
    }

    @Test
    public void theContentFirstHomeHasNoWidgetsAndNoHomeLayout() {
        Context content = new Context(false, true, false, true);
        ArrayList<String> appearance = new ArrayList<>();
        for (SettingsRows.Spec s : SettingsRows.visible(Section.APPEARANCE, content))
            appearance.add(s.id);
        assertTrue(appearance.contains("home-style"));
        assertFalse(appearance.contains("home-layout"));
        ArrayList<String> home = new ArrayList<>();
        for (SettingsRows.Spec s : SettingsRows.visible(Section.HOME, content)) home.add(s.id);
        assertFalse(home.contains("widgets"));
        assertTrue(home.contains("home-rows"));
        assertEquals(
                "settings_site_home_rows_text", SettingsRows.of("home-rows").siteTextKey);
        // Home rows follows Content first everywhere else (below/tab, any tier/debug combination).
        for (boolean below : new boolean[] {false, true})
            for (boolean animates : new boolean[] {false, true})
                for (boolean debug : new boolean[] {false, true}) {
                    Context c = new Context(below, animates, debug, true);
                    assertTrue(ids(Section.HOME, c).contains("home-rows"));
                    assertFalse(ids(Section.HOME, c).contains("widgets"));
                }
        // The original style, and the three-argument context, keep both and hide Home rows.
        Context widgets = new Context(false, true, false, false);
        assertTrue(SettingsRows.visible(Section.HOME, widgets).contains(SettingsRows.of("widgets")));
        assertFalse(
                ids(Section.HOME, widgets).contains("home-rows"));
        assertTrue(
                SettingsRows.visible(Section.APPEARANCE, widgets)
                        .contains(SettingsRows.of("home-layout")));
    }

    @Test
    public void aDebugBuildEndsAppearanceWithThePreviewSize() {
        List<String> shown = titles(Section.APPEARANCE, false, true, true);
        assertEquals("Preview size (debug)", shown.get(shown.size() - 1));
        assertEquals(17, shown.size());
        assertEquals(16, titles(Section.APPEARANCE, false, true, false).size());
    }

    @Test
    public void motionOnATvThatAnimatesOffersTheWallpaperEffects() {
        assertEquals(
                Arrays.asList(
                        "Fluid motion",
                        "Living wallpaper",
                        "Room lighting",
                        "Frosted glass",
                        "Glass strength",
                        "Calm mode",
                        "Performance",
                        "Navigation sounds"),
                titles(Section.MOTION, true, true, false));
    }

    @Test
    public void motionOnTheLightTierHidesTheEffects() {
        assertEquals(
                Arrays.asList("Fluid motion", "Calm mode", "Performance", "Navigation sounds"),
                titles(Section.MOTION, true, false, false));
    }

    @Test
    public void homePrivacyAndSystemDoNotDependOnAnything() {
        List<String> home =
                Arrays.asList(
                        "Home widgets",
                        "City",
                        "Temperature",
                        "Home screen",
                        "Apps order",
                        "Hidden apps");
        List<String> system =
                Arrays.asList(
                        "Profile",
                        "Locked apps",
                        "Kids limits",
                        "Setup guide",
                        "Screen saver",
                        "Show details",
                        "Backup & restore",
                        "Device settings",
                        "About shangOS",
                        "Check for updates");
        for (boolean below : new boolean[] {false, true})
            for (boolean animates : new boolean[] {false, true})
                for (boolean debug : new boolean[] {false, true}) {
                    assertEquals(home, titles(Section.HOME, below, animates, debug));
                    assertEquals(
                            Arrays.asList("Privacy and permissions"),
                            titles(Section.PRIVACY, below, animates, debug));
                    assertEquals(system, titles(Section.SYSTEM, below, animates, debug));
                }
    }

    @Test
    public void theSwitchesAreTheOnesZeroSevenOneDrewAsSwitches() {
        HashSet<String> switches = new HashSet<>();
        for (SettingsRows.Spec s : SettingsRows.all()) if (s.kind == Kind.SWITCH) switches.add(s.id);
        assertEquals(
                new HashSet<>(
                        Arrays.asList(
                                "clock",
                                "now-playing-chip",
                                "motion",
                                "living",
                                "lighting",
                                "glass",
                                "calm",
                                "sound",
                                "screensaver-details")),
                switches);
    }

    // ---- ids ----

    @Test
    public void everyRowHasItsOwnIdAndTitle() {
        HashSet<String> ids = new HashSet<>(), titles = new HashSet<>();
        for (SettingsRows.Spec s : SettingsRows.all()) {
            assertTrue(s.id, ids.add(s.id));
            assertTrue(s.titleKey, titles.add(s.titleKey));
            assertTrue(s.titleKey, s.titleKey.matches("[a-z][a-z0-9_]*"));
            assertTrue(s.id, TestStrings.has(s.titleKey));
        }
        assertEquals(43, SettingsRows.all().size());
    }

    @Test
    public void theIdsAreStableAcrossReleases() {
        // Dialogs return to a row by id; renaming one breaks them. Never edit this list, extend it.
        assertEquals(
                Arrays.asList(
                        "wallpaper",
                        "look",
                        "name",
                        "language",
                        "clock",
                        "now-playing-chip",
                        "home-style",
                        "size",
                        "tile-shape",
                        "icon-pack",
                        "status",
                        "all-apps",
                        "home-layout",
                        "names",
                        "high-contrast",
                        "text-size",
                        "preview-size",
                        "motion",
                        "living",
                        "lighting",
                        "glass",
                        "glass-strength",
                        "calm",
                        "performance",
                        "sound",
                        "widgets",
                        "home-rows",
                        "city",
                        "temperature",
                        "home-screen",
                        "apps-order",
                        "hidden",
                        "privacy",
                        "profile",
                        "locked-apps",
                        "kids-limits",
                        "setup",
                        "screensaver",
                        "screensaver-details",
                        "backup",
                        "device",
                        "about",
                        "update-check"),
                allIds());
    }

    private static List<String> allIds() {
        ArrayList<String> out = new ArrayList<>();
        for (SettingsRows.Spec s : SettingsRows.all()) out.add(s.id);
        return out;
    }

    @Test
    public void aRowThatComesAndGoesMovesNoOtherRowsId() {
        // 0.7.1 found the names row by position (sizeRow + 3 or 4): ids do not shift.
        List<String> with = ids(Section.APPEARANCE, false, true, false);
        List<String> without = ids(Section.APPEARANCE, true, true, false);
        ArrayList<String> expected = new ArrayList<>(with);
        expected.remove("home-layout");
        assertEquals(expected, without);
        assertEquals("text-size", without.get(without.size() - 1));
        assertEquals("text-size", with.get(with.size() - 1));
    }

    @Test
    public void aRowIsFoundByIdOrNotAtAll() {
        assertEquals(
                "Temperature", TestStrings.get(SettingsRows.of(SettingsRows.TEMPERATURE).titleKey));
        assertEquals(Section.SYSTEM, SettingsRows.of(SettingsRows.ABOUT).section);
        assertEquals(Section.PRIVACY, SettingsRows.of(SettingsRows.PRIVACY).section);
        assertNull(SettingsRows.of("nothing"));
        assertNull(SettingsRows.of(null));
    }

    @Test
    public void everyIdConstantNamesAListedRow() {
        for (String id :
                new String[] {
                    SettingsRows.WALLPAPER,
                    SettingsRows.LOOK,
                    SettingsRows.NAME,
                    SettingsRows.LANGUAGE,
                    SettingsRows.NOW_PLAYING_CHIP,
                    SettingsRows.SIZE,
                    SettingsRows.TILE_SHAPE,
                    SettingsRows.STATUS,
                    SettingsRows.HOME_LAYOUT,
                    SettingsRows.NAMES,
                    SettingsRows.GLASS_STRENGTH, SettingsRows.PERFORMANCE, SettingsRows.WIDGETS,
                    SettingsRows.HOME_ROWS, SettingsRows.CITY, SettingsRows.APPS_ORDER,
                    SettingsRows.HIDDEN, SettingsRows.PROFILE, SettingsRows.LOCKED_APPS,
                    SettingsRows.KIDS_LIMITS, SettingsRows.BACKUP, SettingsRows.UPDATE_CHECK
                }) assertNotNull(id, SettingsRows.of(id));
    }

    // ---- the website's table ----

    @Test
    public void theWebsiteListsTheRowsItLists() {
        ArrayList<String> labels = new ArrayList<>();
        for (SettingsRows.Spec s : SettingsRows.all())
            if (s.siteTextKey != null) {
                String title = TestStrings.get(s.titleKey);
                String section = TestStrings.get(s.section.titleKey);
                String label =
                        s.siteLabelKey != null
                                ? TestStrings.get(s.siteLabelKey)
                                : section + ": " + title;
                labels.add(label);
            }
        assertEquals(
                new HashSet<>(
                        Arrays.asList(
                                "Appearance: Wallpaper",
                                "Appearance: Look",
                                "Appearance: Your name",
                                "Appearance: Language",
                                "Appearance: Clock",
                                "Appearance: Now Playing chip",
                                "Appearance: Home style",
                                "Appearance: Layout size",
                                "Appearance: Tile shape",
                                "Appearance: Icon pack",
                                "Appearance: Status icons",
                                "Appearance: All apps",
                                "Appearance: Home layout",
                                "Appearance: Names on tiles",
                                "Appearance: High contrast",
                                "Appearance: Text size",
                                "Motion and sound: Room lighting",
                                "Motion and sound: Frosted glass",
                                "Motion and sound: Glass strength",
                                "Motion and sound: Calm mode",
                                "Motion and sound: Performance",
                                "Home: Home widgets",
                                "Home: Home rows",
                                "Home: City",
                                "Home: Temperature",
                                "Home: Apps order",
                                "Home: Hidden apps",
                                "Privacy",
                                "System: Profile",
                                "System: Locked apps",
                                "System: Kids limits",
                                "System: Setup guide",
                                "System: Show details",
                                "System: Backup & restore",
                                "System: About",
                                "System: Check for updates")),
                new HashSet<>(labels));
        assertEquals(36, labels.size());
        // The nine 0.9 rows are bound to their website strings by the hyphen-to-underscore rule.
        for (String id :
                new String[] {
                    "look",
                    "language",
                    "now-playing-chip",
                    "tile-shape",
                    "home-rows",
                    "profile",
                    "locked-apps",
                    "kids-limits",
                    "backup",
                    "update-check"
                }) {
            SettingsRows.Spec row = SettingsRows.of(id);
            assertNotNull(id, row);
            assertEquals("settings_site_" + id.replace('-', '_') + "_text", row.siteTextKey);
        }
    }

    @Test
    public void everySiteTextIsAWholeSentenceWithoutMarkupFromTheCode() {
        for (SettingsRows.Spec s : SettingsRows.all())
            if (s.siteTextKey != null) {
                String text = TestStrings.get(s.siteTextKey);
                assertTrue(s.id, text.endsWith(".") || text.endsWith(")."));
                assertTrue(s.id, !text.contains("<") && !text.contains("  "));
            }
    }
}
