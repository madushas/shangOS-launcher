package dev.madusha.shangos;

import static dev.madusha.shangos.SettingsRows.*;

import android.app.Activity;
import android.content.Intent;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.Supplier;

/**
 * What each row of Settings does. {@link SettingsRows} lists the rows and says which show when;
 * this class gives each one its value, its action and its help, bound by the row's id, and hands
 * {@link SettingsScreen} the rows of a section as {@link SettingsRow}s to draw.
 */
final class SettingsPages {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final ScreenHost screens;
    private final SettingsScreen.Host host;
    private final SetupGuide setup;
    private final AboutScreen about;
    private final PrivacyScreen privacy;
    private final WallpaperPicker wallpaperPicker;
    private final NameEditor nameEditor;
    private final HomeScreen homeScreen;
    private final WeatherSettings weather;
    private final ScreenSaverSettings screenSaver;
    private final BackupSettings backup;
    private final AppsSettings apps;
    private final DisplaySettings display;
    private final HomeRowSettings homeRows;
    private final LookSettings look;
    private final IconPackSettings iconPack;
    private final ProfileLink profiles;
    private final KidLimitSettings kidLimits;
    private final LockedAppsSettings lockedApps;
    private final UpdateSettings updateCheck;
    private final HashMap<String, SettingsRow> byId = new HashMap<>();

    SettingsPages(
            Activity activity,
            Ui ui,
            Prefs prefs,
            Overlays overlays,
            ScreenHost screens,
            SettingsScreen.Host host,
            SetupGuide setup,
            AboutScreen about,
            PrivacyScreen privacy,
            WallpaperPicker wallpaperPicker,
            NameEditor nameEditor,
            HomeScreen homeScreen,
            WeatherSettings weather,
            ScreenSaverSettings screenSaver,
            BackupSettings backup,
            AppsSettings apps,
            DisplaySettings display,
            ProfileLink profiles,
            KidLimitSettings kidLimits) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.screens = screens;
        this.host = host;
        this.setup = setup;
        this.about = about;
        this.privacy = privacy;
        this.wallpaperPicker = wallpaperPicker;
        this.nameEditor = nameEditor;
        this.homeScreen = homeScreen;
        this.weather = weather;
        this.screenSaver = screenSaver;
        this.backup = backup;
        this.apps = apps;
        this.display = display;
        this.profiles = profiles;
        this.kidLimits = kidLimits;
        lockedApps =
                new LockedAppsSettings(
                        activity, ui, prefs, overlays, profiles.repo(), host::reload);
        homeRows = new HomeRowSettings(activity, prefs, overlays, host::reload);
        updateCheck = new UpdateSettings(activity, ui, prefs, overlays);
        look = new LookSettings(prefs, ui, overlays, host::reload);
        iconPack = new IconPackSettings(activity, ui, prefs, overlays, host::reload);
        appearance();
        motion();
        home();
        privacy();
        system();
        for (SettingsRows.Spec spec : SettingsRows.all())
            if (!byId.containsKey(spec.id))
                throw new IllegalStateException("SettingsRows lists " + spec.id + ", nothing binds it");
    }

    /** The rows {@code section} shows now, in order. */
    List<SettingsRow> rows(SettingsRows.Section section) {
        SettingsRows.Context context =
                new SettingsRows.Context(
                        display.below(),
                        host.performance().tier().animates(),
                        Flavor.DEBUG,
                        HomeStyle.content(prefs.homeStyle()));
        ArrayList<SettingsRow> rows = new ArrayList<>();
        for (SettingsRows.Spec spec : SettingsRows.visible(section, context))
            rows.add(byId.get(spec.id));
        return rows;
    }

    private void add(SettingsRow row) {
        byId.put(row.id, row);
    }

    private static Supplier<SettingsRow.Preview> help(int thumb, String title, String body) {
        return () -> new SettingsRow.Preview(thumb, title, body);
    }

    private int style() {
        return Wallpaper.choice(prefs);
    }

    private void appearance() {
        add(
                SettingsRow.value(
                        WALLPAPER,
                        () -> Wallpaper.name(ui, style()),
                        () -> wallpaperPicker.show(WALLPAPER),
                        () -> {
                            int cur = style();
                            String desc =
                                    ui.string(
                                            R.string.settings_wallpaper_preview,
                                            Wallpaper.author(ui, cur),
                                            ui.string(R.string.settings_wallpaper_about));
                            return new SettingsRow.Preview(
                                    Wallpaper.THUMBS[cur], Wallpaper.name(ui, cur), desc);
                        }));
        add(
                SettingsRow.value(
                        LOOK,
                        look::lookLabel,
                        () -> look.lookMenu(LOOK),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_look_title),
                                        look.lookAbout())));
        add(
                SettingsRow.value(
                        NAME,
                        () -> {
                            String n = prefs.name();
                            return n.isEmpty() ? ui.string(R.string.common_add) : n;
                        },
                        () -> nameEditor.show(NAME),
                        help(
                                0,
                                ui.string(R.string.settings_row_name_title),
                                ui.string(R.string.settings_name_about))));
        add(
                SettingsRow.toggle(
                        CLOCK,
                        Prefs.CLOCK,
                        () -> host.clockVisible(prefs.clock()),
                        help(
                                0,
                                ui.string(R.string.settings_row_clock_title),
                                ui.string(R.string.settings_clock_about))));
        add(
                SettingsRow.value(
                        LANGUAGE,
                        () ->
                                ui.stringName(
                                        LocaleChoice.of(prefs.language(), Flavor.DEBUG).labelKey()),
                        () -> pickLanguage(LANGUAGE),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_language_title),
                                        ui.string(R.string.settings_language_about))));
        add(
                SettingsRow.toggle(
                        NOW_PLAYING_CHIP,
                        Prefs.NOW_PLAYING_CHIP,
                        host::nowPlayingChipChanged,
                        help(
                                0,
                                ui.string(R.string.settings_row_now_playing_chip_title),
                                ui.string(R.string.settings_now_playing_chip_about))));
        add(
                SettingsRow.value(
                        HOME_STYLE,
                        display::styleLabel,
                        () -> display.styleMenu(HOME_STYLE),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_home_style_title),
                                        display.styleAbout())));
        add(
                SettingsRow.value(
                        SIZE,
                        display::sizeLabel,
                        () -> display.sizeMenu(SIZE),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_size_title),
                                        display.sizeAbout())));
        add(
                SettingsRow.value(
                        TILE_SHAPE,
                        look::tileShapeLabel,
                        () -> look.tileShapeMenu(TILE_SHAPE),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_tile_shape_title),
                                        look.tileShapeAbout())));
        add(
                SettingsRow.value(
                        ICON_PACK,
                        iconPack::label,
                        () -> iconPack.menu(ICON_PACK),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_icon_pack_title),
                                        iconPack.about())));
        add(
                SettingsRow.value(
                        STATUS,
                        display::statusLabel,
                        () -> display.statusMenu(STATUS),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_status_title),
                                        display.statusAbout())));
        add(
                SettingsRow.value(
                        ALL_APPS,
                        display::allLabel,
                        display::allMenu,
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_all_apps_title),
                                        display.allAbout())));
        add(
                SettingsRow.value(
                        HOME_LAYOUT,
                        display::homeLabel,
                        () -> display.homeMenu(HOME_LAYOUT),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_home_layout_title),
                                        display.homeAbout())));
        add(
                SettingsRow.value(
                        NAMES,
                        display::namesLabel,
                        () -> display.namesMenu(NAMES),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_names_title),
                                        display.namesAbout())));
        add(
                SettingsRow.value(
                        HIGH_CONTRAST,
                        display::contrastLabel,
                        () -> display.contrastMenu(HIGH_CONTRAST),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_high_contrast_title),
                                        display.contrastAbout())));
        add(
                SettingsRow.value(
                        TEXT_SIZE,
                        display::textLabel,
                        () -> display.textMenu(TEXT_SIZE),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_text_size_title),
                                        display.textAbout())));
        add(
                SettingsRow.value(
                        PREVIEW_SIZE,
                        display::previewLabel,
                        display::previewMenu,
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.display_preview_size_title),
                                        display.previewAbout())));
    }

    private void motion() {
        add(
                SettingsRow.toggle(
                        MOTION,
                        Prefs.MOTION,
                        () -> {},
                        help(
                                0,
                                ui.string(R.string.settings_row_motion_title),
                                ui.string(R.string.settings_motion_about))));
        add(
                SettingsRow.toggle(
                        LIVING,
                        Prefs.AMBIENT,
                        host::ambientChanged,
                        () ->
                                new SettingsRow.Preview(
                                        Wallpaper.THUMBS[style()],
                                        ui.string(R.string.settings_row_living_title),
                                        ui.string(R.string.settings_living_about))));
        add(
                SettingsRow.toggle(
                        LIGHTING,
                        Prefs.STAGE,
                        () -> {},
                        () ->
                                new SettingsRow.Preview(
                                        Wallpaper.THUMBS[style()],
                                        ui.string(R.string.settings_row_lighting_title),
                                        ui.string(R.string.settings_lighting_about))));
        add(
                SettingsRow.toggle(
                        GLASS,
                        Prefs.GLASS,
                        host::glassChanged,
                        () ->
                                new SettingsRow.Preview(
                                        Wallpaper.THUMBS[style()],
                                        ui.string(R.string.settings_row_glass_title),
                                        ui.string(R.string.settings_glass_about))));
        add(
                SettingsRow.value(
                        GLASS_STRENGTH,
                        () -> Frost.name(ui, prefs.glassStrength()),
                        () ->
                                overlays.menu(
                                        ui.string(R.string.settings_row_glass_strength_title),
                                        Frost.names(ui),
                                        prefs.glassStrength(),
                                        choice -> {
                                            prefs.setGlassStrength(choice);
                                            host.glassChanged();
                                            host.reload(GLASS_STRENGTH);
                                        }),
                        () ->
                                new SettingsRow.Preview(
                                        Wallpaper.THUMBS[style()],
                                        ui.string(R.string.settings_row_glass_strength_title),
                                        ui.string(R.string.settings_glass_strength_about))));
        add(
                SettingsRow.toggle(
                        CALM,
                        Prefs.CALM,
                        () -> {},
                        () ->
                                new SettingsRow.Preview(
                                        Wallpaper.THUMBS[style()],
                                        ui.string(R.string.settings_row_calm_title),
                                        ui.string(R.string.settings_calm_about))));
        add(
                SettingsRow.value(
                        PERFORMANCE,
                        () -> host.performance().label(),
                        () ->
                                overlays.menu(
                                        ui.string(R.string.settings_row_performance_title),
                                        Prefs.perfNames(ui),
                                        prefs.perf(),
                                        choice -> {
                                            prefs.setPerf(choice);
                                            host.reload(PERFORMANCE);
                                            host.ambientChanged();
                                        }),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_performance_title),
                                        ui.string(
                                                R.string.settings_performance_about,
                                                HardwareInfo.describe(activity)))));
        add(
                SettingsRow.toggle(
                        SOUND,
                        Prefs.SOUND,
                        () -> {},
                        help(
                                0,
                                ui.string(R.string.settings_row_sound_title),
                                ui.string(R.string.settings_sound_about))));
    }

    private void home() {
        add(
                SettingsRow.value(
                        WIDGETS,
                        this::widgetSummary,
                        this::widgetEditor,
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_widgets_title),
                                        widgetsAbout())));
        add(
                SettingsRow.value(
                        HOME_ROWS,
                        homeRows::label,
                        () -> homeRows.menu(HOME_ROWS),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_home_rows_title),
                                        homeRows.about())));
        add(
                SettingsRow.value(
                        CITY,
                        weather::cityLabel,
                        () -> weather.pickCity(CITY),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_city_title),
                                        weather.cityAbout())));
        add(
                SettingsRow.value(
                        TEMPERATURE,
                        weather::unitLabel,
                        () -> weather.unitMenu(TEMPERATURE),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_temperature_title),
                                        weather.unitAbout())));
        add(
                SettingsRow.value(
                        HOME_SCREEN,
                        () ->
                                homeScreen.isDefault()
                                        ? ui.string(R.string.settings_home_screen_value_shangos)
                                        : ui.string(R.string.settings_home_screen_value_tv),
                        homeScreen::show,
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_home_screen_title),
                                        ui.string(
                                                homeScreen.isDefault()
                                                        ? R.string
                                                                .settings_home_screen_about_default
                                                        : R.string
                                                                .settings_home_screen_about_tv))));
        add(
                SettingsRow.value(
                        APPS_ORDER,
                        apps::sortLabel,
                        () -> apps.sortMenu(APPS_ORDER),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_apps_order_title),
                                        apps.sortAbout())));
        add(
                SettingsRow.value(
                        HIDDEN,
                        apps::hiddenLabel,
                        () -> apps.showHidden(HIDDEN),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_hidden_title),
                                        apps.hiddenAbout())));
    }

    private void privacy() {
        add(
                SettingsRow.value(
                        PRIVACY,
                        () -> PrivacyScreen.summary(activity, prefs),
                        () -> privacy.show(0),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.privacy_title),
                                        ui.string(
                                                R.string.settings_privacy_about,
                                                ui.string(R.string.app_name)))));
    }

    private void system() {
        add(
                SettingsRow.value(
                        PROFILE,
                        () -> profiles.settings().label(),
                        () -> profiles.settings().open(),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_profile_title),
                                        profiles.settings().about())));
        add(
                SettingsRow.value(
                        LOCKED_APPS,
                        lockedApps::label,
                        () -> lockedApps.open(LOCKED_APPS),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_locked_apps_title),
                                        lockedApps.about())));
        add(
                SettingsRow.value(
                        KIDS_LIMITS,
                        kidLimits::label,
                        kidLimits::open,
                        help(
                                0,
                                ui.string(R.string.settings_row_kids_limits_title),
                                kidLimits.about())));
        add(
                SettingsRow.value(
                        SETUP,
                        setup::progress,
                        () -> setup.show(setup.resumeStep()),
                        help(
                                0,
                                ui.string(R.string.settings_row_setup_title),
                                ui.string(R.string.settings_setup_about))));
        add(
                SettingsRow.value(
                        SCREEN_SAVER,
                        screenSaver::label,
                        screenSaver::menu,
                        help(
                                0,
                                ui.string(R.string.settings_row_screensaver_title),
                                ui.string(R.string.settings_screen_saver_about))));
        add(
                SettingsRow.toggle(
                        SCREEN_SAVER_DETAILS,
                        Prefs.SCREENSAVER_DETAILS,
                        () -> {},
                        help(
                                0,
                                ui.string(R.string.settings_row_screensaver_details_title),
                                ui.string(R.string.settings_screen_saver_details_about))));
        add(
                SettingsRow.value(
                        BACKUP,
                        () -> "",
                        backup::menu,
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(R.string.settings_row_backup_title),
                                        ui.string(R.string.settings_backup_about))));
        add(
                SettingsRow.value(
                        DEVICE,
                        () -> "",
                        () -> activity.startActivity(new Intent(Settings.ACTION_SETTINGS)),
                        help(
                                0,
                                ui.string(R.string.settings_row_device_title),
                                ui.string(R.string.settings_device_about))));
        add(
                SettingsRow.value(
                        ABOUT,
                        () -> "",
                        about::show,
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        ui.string(
                                                R.string.settings_about_preview_title,
                                                ui.string(R.string.app_name)),
                                        ui.string(
                                                R.string.settings_about_about,
                                                AboutScreen.version(activity)))));
        add(
                SettingsRow.value(
                        UPDATE_CHECK,
                        updateCheck::label,
                        () -> updateCheck.menu(host::reload, UPDATE_CHECK),
                        help(
                                0,
                                ui.string(R.string.settings_row_update_check_title),
                                updateCheck.about())));
    }

    private String widgetSummary() {
        boolean inputs = !InputsWidget.list(activity).isEmpty();
        boolean network = Net.enabled(prefs);
        int n = 0;
        for (String id : WidgetCatalog.IDS)
            if (WidgetBoard.on(prefs, id) && WidgetCatalog.available(id, inputs, network)) n++;
        return n == 0
                ? ui.string(R.string.common_off)
                : ui.string(R.string.settings_widgets_on_count, n);
    }

    private String widgetsAbout() {
        ArrayList<String> names = new ArrayList<>();
        for (String id : WidgetCatalog.IDS) {
            WidgetCatalog.Spec spec = WidgetCatalog.of(id);
            if (spec.needsInputs && InputsWidget.count == 0) continue;
            names.add(
                    id.equals("weather")
                            ? ui.string(R.string.settings_widget_weather_off, WidgetBoard.title(ui, id))
                            : WidgetBoard.title(ui, id));
        }
        return ui.string(R.string.settings_widgets_about, joinAnd(names));
    }

    private String joinAnd(List<String> names) {
        if (names.size() == 1) return names.get(0);
        String head = String.join(", ", names.subList(0, names.size() - 1));
        return ui.string(R.string.settings_list_pair, head, names.get(names.size() - 1));
    }

    private void pickLanguage(String row) {
        LocaleChoice[] choices = LocaleChoice.supported(Flavor.DEBUG);
        String[] labels = new String[choices.length];
        for (int i = 0; i < choices.length; i++) labels[i] = ui.stringName(choices[i].labelKey());
        overlays.menu(
                ui.string(R.string.settings_row_language_title),
                labels,
                LocaleChoice.indexOf(prefs.language(), Flavor.DEBUG),
                choice -> {
                    prefs.setLanguage(choices[choice].tag);
                    AppLocale.apply(activity, prefs);
                    activity.getIntent().putExtra("reopen_settings_row", row);
                    activity.recreate();
                });
    }

    private void widgetEditor() {
        new WidgetEditor(activity, ui, prefs, overlays, screens, SettingsRows.WIDGETS);
    }
}
