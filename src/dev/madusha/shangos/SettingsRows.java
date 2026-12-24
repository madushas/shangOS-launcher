package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.List;

/**
 * Every row of Settings, in the order they appear: its section, its stable id, its title resource
 * name, whether it is a value or a switch, and when it shows. No View and no Activity, so the list
 * is unit tested (SettingsRowsTest) and read by the website generator (tools/build-site.py, via
 * tools/settings_rows.py): the app, its tests and the website's Settings table are one list.
 *
 * <p>{@link SettingsPages} binds what each row does to its id; {@link SettingsScreen} draws the rows
 * and finds a row by id, so a dialog that returns to Settings names the row ({@code "city"}), not
 * its position, and a row that appears or disappears (see {@link Rule}) moves nothing else.
 * Add a row here first.
 *
 * <p>Format for tools/settings_rows.py: one {@code row(...)} call per row, arguments separated by
 * commas; titles, site labels and site text are resource names in res/values/strings.xml (the
 * website reader resolves the English text there), and the {@link Section} enum takes its two
 * resource names too.
 */
final class SettingsRows {
    private SettingsRows() {}

    /** The sections, in the order of the list on the left. */
    enum Section {
        APPEARANCE("settings_section_appearance_title", "settings_section_appearance_about"),
        MOTION("settings_section_motion_title", "settings_section_motion_about"),
        HOME("settings_section_home_title", "settings_section_home_about"),
        PRIVACY("settings_section_privacy_title", "settings_section_privacy_about"),
        SYSTEM("settings_section_system_title", "settings_section_system_about");
        final String titleKey, aboutKey;

        Section(String titleKey, String aboutKey) {
            this.titleKey = titleKey;
            this.aboutKey = aboutKey;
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

    /**
     * One row of the catalogue. The title, site label and site text are stable {@code R.string}
     * resource names, kept pure (no Android R); {@code siteTextKey} is null for a row the website
     * does not list.
     */
    static final class Spec {
        final Section section;
        final String id, titleKey, siteLabelKey, siteTextKey;
        final Kind kind;
        final Rule rule;

        Spec(
                Section section,
                String id,
                String titleKey,
                Kind kind,
                Rule rule,
                String siteLabelKey,
                String siteTextKey) {
            this.section = section;
            this.id = id;
            this.titleKey = titleKey;
            this.kind = kind;
            this.rule = rule;
            this.siteLabelKey = siteLabelKey;
            this.siteTextKey = siteTextKey;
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
    static final String LANGUAGE = "language";
    static final String NAME = "name";
    static final String CLOCK = "clock";
    static final String NOW_PLAYING_CHIP = "now-playing-chip";
    static final String HOME_STYLE = "home-style";
    static final String SIZE = "size";
    static final String TILE_SHAPE = "tile-shape";
    static final String ICON_PACK = "icon-pack";
    static final String STATUS = "status";
    static final String ALL_APPS = "all-apps";
    static final String HOME_LAYOUT = "home-layout";
    static final String NAMES = "names";
    static final String HIGH_CONTRAST = "high-contrast";
    static final String TEXT_SIZE = "text-size";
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
    static final String KIDS_LIMITS = "kids-limits";
    static final String SETUP = "setup";
    static final String SCREEN_SAVER = "screensaver";
    static final String SCREEN_SAVER_DETAILS = "screensaver-details";
    static final String BACKUP = "backup";
    static final String DEVICE = "device";
    static final String ABOUT = "about";
    static final String UPDATE_CHECK = "update-check";

    private static final List<Spec> ALL = new ArrayList<>();

    private static void row(
            Section section,
            String id,
            String titleKey,
            Kind kind,
            Rule rule,
            String siteLabelKey,
            String siteTextKey) {
        ALL.add(new Spec(section, id, titleKey, kind, rule, siteLabelKey, siteTextKey));
    }

    static {
        row(
                Section.APPEARANCE,
                WALLPAPER,
                "settings_row_wallpaper_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_wallpaper_text");
        row(
                Section.APPEARANCE,
                LOOK,
                "settings_row_look_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_look_text");
        row(
                Section.APPEARANCE,
                NAME,
                "settings_row_name_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_name_text");
        row(
                Section.APPEARANCE,
                LANGUAGE,
                "settings_row_language_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_language_text");
        row(
                Section.APPEARANCE,
                CLOCK,
                "settings_row_clock_title",
                Kind.SWITCH,
                Rule.ALWAYS,
                null,
                "settings_site_clock_text");
        row(
                Section.APPEARANCE,
                NOW_PLAYING_CHIP,
                "settings_row_now_playing_chip_title",
                Kind.SWITCH,
                Rule.ALWAYS,
                null,
                "settings_site_now_playing_chip_text");
        row(
                Section.APPEARANCE,
                HOME_STYLE,
                "settings_row_home_style_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_home_style_text");
        row(
                Section.APPEARANCE,
                SIZE,
                "settings_row_size_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_size_text");
        row(
                Section.APPEARANCE,
                TILE_SHAPE,
                "settings_row_tile_shape_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_tile_shape_text");
        row(
                Section.APPEARANCE,
                ICON_PACK,
                "settings_row_icon_pack_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_icon_pack_text");
        row(
                Section.APPEARANCE,
                STATUS,
                "settings_row_status_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_status_text");
        row(
                Section.APPEARANCE,
                ALL_APPS,
                "settings_row_all_apps_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_all_apps_text");
        row(
                Section.APPEARANCE,
                HOME_LAYOUT,
                "settings_row_home_layout_title",
                Kind.VALUE,
                Rule.ALL_APPS_ON_TAB,
                null,
                "settings_site_home_layout_text");
        row(
                Section.APPEARANCE,
                NAMES,
                "settings_row_names_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_names_text");
        row(
                Section.APPEARANCE,
                HIGH_CONTRAST,
                "settings_row_high_contrast_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_high_contrast_text");
        row(
                Section.APPEARANCE,
                TEXT_SIZE,
                "settings_row_text_size_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_text_size_text");
        row(
                Section.APPEARANCE,
                PREVIEW_SIZE,
                "settings_row_preview_size_title",
                Kind.VALUE,
                Rule.DEBUG_BUILD,
                null,
                null);
        row(
                Section.MOTION,
                MOTION,
                "settings_row_motion_title",
                Kind.SWITCH,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.MOTION,
                LIVING,
                "settings_row_living_title",
                Kind.SWITCH,
                Rule.ANIMATING_TIER,
                null,
                null);
        row(
                Section.MOTION,
                LIGHTING,
                "settings_row_lighting_title",
                Kind.SWITCH,
                Rule.ANIMATING_TIER,
                null,
                "settings_site_lighting_text");
        row(
                Section.MOTION,
                GLASS,
                "settings_row_glass_title",
                Kind.SWITCH,
                Rule.ANIMATING_TIER,
                null,
                "settings_site_glass_text");
        row(
                Section.MOTION,
                GLASS_STRENGTH,
                "settings_row_glass_strength_title",
                Kind.VALUE,
                Rule.ANIMATING_TIER,
                null,
                "settings_site_glass_strength_text");
        row(
                Section.MOTION,
                CALM,
                "settings_row_calm_title",
                Kind.SWITCH,
                Rule.ALWAYS,
                null,
                "settings_site_calm_text");
        row(
                Section.MOTION,
                PERFORMANCE,
                "settings_row_performance_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_performance_text");
        row(
                Section.MOTION,
                SOUND,
                "settings_row_sound_title",
                Kind.SWITCH,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.HOME,
                WIDGETS,
                "settings_row_widgets_title",
                Kind.VALUE,
                Rule.WIDGETS_STYLE,
                null,
                "settings_site_widgets_text");
        row(
                Section.HOME,
                HOME_ROWS,
                "settings_row_home_rows_title",
                Kind.VALUE,
                Rule.CONTENT_STYLE,
                null,
                "settings_site_home_rows_text");
        row(
                Section.HOME,
                CITY,
                "settings_row_city_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_city_text");
        row(
                Section.HOME,
                TEMPERATURE,
                "settings_row_temperature_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_temperature_text");
        row(
                Section.HOME,
                HOME_SCREEN,
                "settings_row_home_screen_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.HOME,
                APPS_ORDER,
                "settings_row_apps_order_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_apps_order_text");
        row(
                Section.HOME,
                HIDDEN,
                "settings_row_hidden_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_hidden_text");
        row(
                Section.PRIVACY,
                PRIVACY,
                "settings_row_privacy_title",
                Kind.VALUE,
                Rule.ALWAYS,
                "settings_site_label_privacy",
                "settings_site_privacy_text");
        row(
                Section.SYSTEM,
                PROFILE,
                "settings_row_profile_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_profile_text");
        row(
                Section.SYSTEM,
                LOCKED_APPS,
                "settings_row_locked_apps_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_locked_apps_text");
        row(
                Section.SYSTEM,
                KIDS_LIMITS,
                "settings_row_kids_limits_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_kids_limits_text");
        row(
                Section.SYSTEM,
                SETUP,
                "settings_row_setup_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_setup_text");
        row(
                Section.SYSTEM,
                SCREEN_SAVER,
                "settings_row_screensaver_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.SYSTEM,
                SCREEN_SAVER_DETAILS,
                "settings_row_screensaver_details_title",
                Kind.SWITCH,
                Rule.ALWAYS,
                null,
                "settings_site_screensaver_details_text");
        row(
                Section.SYSTEM,
                BACKUP,
                "settings_row_backup_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_backup_text");
        row(
                Section.SYSTEM,
                DEVICE,
                "settings_row_device_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                null);
        row(
                Section.SYSTEM,
                ABOUT,
                "settings_row_about_title",
                Kind.VALUE,
                Rule.ALWAYS,
                "settings_site_label_about",
                "settings_site_about_text");
        row(
                Section.SYSTEM,
                UPDATE_CHECK,
                "settings_row_update_check_title",
                Kind.VALUE,
                Rule.ALWAYS,
                null,
                "settings_site_update_check_text");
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
}
