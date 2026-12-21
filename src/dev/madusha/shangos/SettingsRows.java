package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.List;

/**
 * Every row of Settings, in the order they appear: its section, its stable id, its title, whether it
 * is a value or a switch, and when it shows. No View and no Activity, so the list is unit tested
 * (SettingsRowsTest) and read by the website generator (tools/build-site.py, via
 * tools/settings_rows.py): the app, its tests and the website's Settings table are one list.
 *
 * <p>{@link SettingsPages} binds what each row does to its id; {@link SettingsScreen} draws the rows
 * and finds a row by id, so a dialog that returns to Settings names the row ({@code "city"}), not
 * its position, and a row that appears or disappears (see {@link Rule}) moves nothing else.
 * Add a row here first.
 *
 * <p>Format for tools/settings_rows.py: one {@code row(...)} call per row, arguments separated by
 * commas, strings as plain or concatenated literals.
 */
final class SettingsRows {
    private SettingsRows() {}

    /** The sections, in the order of the list on the left. */
    enum Section {
        APPEARANCE("Appearance", "The wallpaper, glass and the greeting on Home."),
        MOTION("Motion and sound", "How things move and sound, and how hard the TV works."),
        HOME("Home", "The weather, widgets and how your apps are arranged."),
        PRIVACY("Privacy", "What shangOS can reach, and what never leaves this TV."),
        SYSTEM("System", "Profiles, locked apps, screen saver, home screen, setup and about.");

        final String title, about;

        Section(String title, String about) {
            this.title = title;
            this.about = about;
        }
    }

    /** A value with a chevron, or a switch bound to a preference. */
    enum Kind {
        VALUE,
        SWITCH
    }

    /** When a row shows. */
    enum Rule {
        ALWAYS,
        /** Two rows of apps have no place beside the panel below Home. */
        ALL_APPS_ON_TAB,
        /** Widgets and Home's two rows belong to the Widgets first Home only. */
        WIDGETS_STYLE,
        /** Content first's row choices belong to the Content first Home only. */
        CONTENT_STYLE,
        /** Wallpaper effects need a TV that can spare the GPU: on Light they are not offered. */
        ANIMATING_TIER,
        /** Debug builds only. */
        DEBUG_BUILD
    }

    /** What decides which rows show. */
    static final class Context {
        final boolean panelBelow, animates, debug, contentHome;

        Context(boolean panelBelow, boolean animates, boolean debug) {
            this(panelBelow, animates, debug, false);
        }

        /** {@code contentHome}: Home is the Content first style (see {@link HomeStyle}). */
        Context(boolean panelBelow, boolean animates, boolean debug, boolean contentHome) {
            this.panelBelow = panelBelow;
            this.animates = animates;
            this.debug = debug;
            this.contentHome = contentHome;
        }
    }

    /** One row of the catalogue. {@code siteText} is null for a row the website does not list. */
    static final class Spec {
        final Section section;
        final String id, title, siteLabel, siteText;
        final Kind kind;
        final Rule rule;

        Spec(
                Section section,
                String id,
                String title,
                Kind kind,
                Rule rule,
                String siteLabel,
                String siteText) {
            this.section = section;
            this.id = id;
            this.title = title;
            this.kind = kind;
            this.rule = rule;
            this.siteLabel = siteLabel;
            this.siteText = siteText;
        }

        boolean visible(Context c) {
            switch (rule) {
                case ALL_APPS_ON_TAB:
                    return !c.panelBelow && !c.contentHome;
                case WIDGETS_STYLE:
                    return !c.contentHome;
                case CONTENT_STYLE:
                    return c.contentHome;
                case ANIMATING_TIER:
                    return c.animates;
                case DEBUG_BUILD:
                    return c.debug;
                default:
                    return true;
            }
        }
    }

    // ---- stable ids: a dialog that returns to Settings names its row with one of these ----

    static final String WALLPAPER = "wallpaper";
    static final String LOOK = "look";
    static final String NAME = "name";
    static final String CLOCK = "clock";
    static final String NOW_PLAYING_CHIP = "now-playing-chip";
    static final String HOME_STYLE = "home-style";
    static final String SIZE = "size";
    static final String TILE_SHAPE = "tile-shape";
    static final String STATUS = "status";
    static final String ALL_APPS = "all-apps";
    static final String HOME_LAYOUT = "home-layout";
    static final String NAMES = "names";
    static final String PREVIEW_SIZE = "preview-size";
    static final String MOTION = "motion";
    static final String LIVING = "living";
    static final String LIGHTING = "lighting";
    static final String GLASS = "glass";
    static final String GLASS_STRENGTH = "glass-strength";
    static final String CALM = "calm";
    static final String PERFORMANCE = "performance";
    static final String SOUND = "sound";
    static final String WIDGETS = "widgets";
    static final String HOME_ROWS = "home-rows";
    static final String CITY = "city";
    static final String TEMPERATURE = "temperature";
    static final String HOME_SCREEN = "home-screen";
    static final String APPS_ORDER = "apps-order";
    static final String HIDDEN = "hidden";
    static final String PRIVACY = "privacy";
    static final String PROFILE = "profile";
    static final String LOCKED_APPS = "locked-apps";
    static final String SETUP = "setup";
    static final String SCREEN_SAVER = "screensaver";
    static final String BACKUP = "backup";
    static final String DEVICE = "device";
    static final String ABOUT = "about";

    private static final List<Spec> ALL = new ArrayList<>();

    private static void row(
            Section section, String id, String title, Kind kind, Rule rule, String siteLabel,
            String siteText) {
        ALL.add(new Spec(section, id, title, kind, rule, siteLabel, siteText));
    }

    static {
        row(
                Section.APPEARANCE,
                WALLPAPER,
                "Wallpaper",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "A gallery of all eleven looks, with a full-screen preview, and your own photo once "
                + "you add one (from 0.4.5).");
        row(
                Section.APPEARANCE,
                LOOK,
                "Look",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.APPEARANCE,
                NAME,
                "Your name",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "The greeting on Home. Stored only on the TV.");
        row(
                Section.APPEARANCE,
                CLOCK,
                "Clock",
                Kind.SWITCH,
                Rule.ALWAYS,
                null,
                "Show or hide the clock.");
        row(
                Section.APPEARANCE,
                NOW_PLAYING_CHIP,
                "Now Playing chip",
                Kind.SWITCH,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.APPEARANCE,
                HOME_STYLE,
                "Home style",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "Widgets first (the greeting, your widgets and one row of apps) or Content first "
                + "(what you were watching up front, with your apps and Continue watching under "
                + "it) (from 0.8.4).");
        row(
                Section.APPEARANCE,
                SIZE,
                "Layout size",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "How many apps share a row: Compact (6), Comfortable (5) or Cozy (4) (from 0.6.3).");
        row(
                Section.APPEARANCE,
                TILE_SHAPE,
                "Tile shape",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.APPEARANCE,
                STATUS,
                "Status icons",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "The network, VPN and muted icons beside the clock: Always, or Only problems (from "
                + "0.6.3).");
        row(
                Section.APPEARANCE,
                ALL_APPS,
                "All apps",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "Every app on an Apps tab, or on a second panel below Home that Down slides to (from "
                + "0.7.0).");
        row(
                Section.APPEARANCE,
                HOME_LAYOUT,
                "Home layout",
                Kind.VALUE,
                Rule.ALL_APPS_ON_TAB,
                null,
                "Widgets and one row of apps (the usual Home), or two rows of apps without widgets "
                + "(from 0.7.0).");
        row(
                Section.APPEARANCE,
                NAMES,
                "Names on tiles",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "The name under each app tile: only the focused one (On focus), or every one, softly "
                + "(Always) (from 0.7.0).");
        row(
                Section.APPEARANCE,
                PREVIEW_SIZE,
                "Preview size (debug)",
                Kind.VALUE,
                Rule.DEBUG_BUILD,
                null,
                null);
        row(
                Section.MOTION,
                MOTION,
                "Fluid motion",
                Kind.SWITCH,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.MOTION,
                LIVING,
                "Living wallpaper",
                Kind.SWITCH,
                Rule.ANIMATING_TIER,
                null,
                null);
        row(
                Section.MOTION,
                LIGHTING,
                "Room lighting",
                Kind.SWITCH,
                Rule.ANIMATING_TIER,
                null,
                "The coloured light behind the app row (from 0.4.3).");
        row(
                Section.MOTION,
                GLASS,
                "Frosted glass",
                Kind.SWITCH,
                Rule.ANIMATING_TIER,
                null,
                "Bars, cards and menus show a blurred copy of the wallpaper behind them. Off with the "
                + "Light performance level (from 0.5.0).");
        row(
                Section.MOTION,
                GLASS_STRENGTH,
                "Glass strength",
                Kind.VALUE,
                Rule.ANIMATING_TIER,
                null,
                "How much of the wallpaper shows through the glass: Soft, Medium or Deep (from "
                + "0.6.9).");
        row(
                Section.MOTION,
                CALM,
                "Calm mode",
                Kind.SWITCH,
                Rule.ALWAYS,
                null,
                "The tab bar and clock fade back after 20 quiet seconds (from 0.5.0).");
        row(
                Section.MOTION,
                PERFORMANCE,
                "Performance",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "Auto, Quality or Light. Auto chooses Light, Balanced or Quality for this TV; Quality"
                        + " and Light override it.");
        row(
                Section.MOTION,
                SOUND,
                "Navigation sounds",
                Kind.SWITCH,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.HOME,
                WIDGETS,
                "Home widgets",
                Kind.VALUE,
                Rule.WIDGETS_STYLE,
                null,
                "The live widget editor.");
        row(
                Section.HOME,
                HOME_ROWS,
                "Home rows",
                Kind.VALUE,
                Rule.CONTENT_STYLE,
                null,
                null);
        row(
                Section.HOME,
                CITY,
                "City",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "Where the weather and the sunrise are for. Choose your city from a list built into "
                + "the app (also in the first-run setup), or keep Automatic, the main city of your "
                + "TV&rsquo;s time zone. Nothing is looked up and nothing leaves the TV (from 0.4.6).");
        row(
                Section.HOME,
                TEMPERATURE,
                "Temperature",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "Automatic follows the country of the city, or choose Celsius or Fahrenheit.");
        row(
                Section.HOME,
                HOME_SCREEN,
                "Home screen",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.HOME,
                APPS_ORDER,
                "Apps order",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "How the Apps tab is ordered: your own order, A to Z, or recently used (from 0.6.0).");
        row(
                Section.HOME,
                HIDDEN,
                "Hidden apps",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "The apps hidden from Home; choose one to show it again (from 0.6.0).");
        row(
                Section.PRIVACY,
                PRIVACY,
                "Privacy and permissions",
                Kind.VALUE,
                Rule.ALWAYS,
                "Privacy",
                "Switches for weather and posters, a runtime Offline mode, and the signing "
                + "fingerprint of this build.");
        row(
                Section.SYSTEM,
                PROFILE,
                "Profile",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.SYSTEM,
                LOCKED_APPS,
                "Locked apps",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.SYSTEM,
                SETUP,
                "Setup guide",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "Shows the first-run walkthrough again, with a QR code for the setup page.");
        row(
                Section.SYSTEM,
                SCREEN_SAVER,
                "Screen saver",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.SYSTEM,
                BACKUP,
                "Backup & restore",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.SYSTEM,
                DEVICE,
                "Device settings",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.SYSTEM,
                ABOUT,
                "About shangOS",
                Kind.VALUE,
                Rule.ALWAYS,
                "System: About",
                "Version, credits and licences.");
    }

    /** Every row, in order. */
    static List<Spec> all() {
        return ALL;
    }

    /** The row with {@code id}, null if there is none. */
    static Spec of(String id) {
        for (Spec s : ALL) if (s.id.equals(id)) return s;
        return null;
    }

    /** The rows {@code section} shows under {@code context}, in order. */
    static List<Spec> visible(Section section, Context context) {
        ArrayList<Spec> rows = new ArrayList<>();
        for (Spec s : ALL) if (s.section == section && s.visible(context)) rows.add(s);
        return rows;
    }

    /** The name the website gives the row: "Section: Title", or the label the catalogue sets. */
    static String siteLabel(Spec s) {
        return s.siteLabel != null ? s.siteLabel : s.section.title + ": " + s.title;
    }
}
