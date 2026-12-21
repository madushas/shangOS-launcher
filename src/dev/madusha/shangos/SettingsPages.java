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
    private final ProfileLink profiles;
    private final LockedAppsSettings lockedApps;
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
            ProfileLink profiles) {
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
        lockedApps = new LockedAppsSettings(activity, ui, prefs, overlays, profiles.repo(), host::reload);
        homeRows = new HomeRowSettings(prefs, overlays, host::reload);
        look = new LookSettings(prefs, ui, overlays, host::reload);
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
                        () -> Wallpaper.NAMES[style()],
                        () -> wallpaperPicker.show(WALLPAPER),
                        () -> {
                            int cur = style();
                            String desc =
                                    Wallpaper.AUTHORS[cur]
                                            + "\n\n"
                                            + "Eleven wallpapers from around the world — and your"
                                            + " own photo. OK opens the full-screen picker.";
                            return new SettingsRow.Preview(
                                    Wallpaper.THUMBS[cur], Wallpaper.NAMES[cur], desc);
                        }));
        add(
                SettingsRow.value(
                        LOOK,
                        look::lookLabel,
                        () -> look.lookMenu(LOOK),
                        () -> new SettingsRow.Preview(0, "Look", look.lookAbout())));
        add(
                SettingsRow.value(
                        NAME,
                        () -> {
                            String n = prefs.name();
                            return n.isEmpty() ? "Add" : n;
                        },
                        () -> nameEditor.show(NAME),
                        help(
                                0,
                                "Your name",
                                "Home greets this profile by name. It is saved only on this TV.")));
        add(
                SettingsRow.toggle(
                        CLOCK,
                        Prefs.CLOCK,
                        () -> host.clockVisible(prefs.clock()),
                        help(
                                0,
                                "Clock",
                                "Shows the time in the top-right corner of every page.")));
        add(
                SettingsRow.toggle(
                        NOW_PLAYING_CHIP,
                        Prefs.NOW_PLAYING_CHIP,
                        host::nowPlayingChipChanged,
                        help(
                                0,
                                "Now Playing chip",
                                "Shows the track or video playing on this TV in the top bar, with"
                                        + " play, pause, previous and next controls. Needs"
                                        + " notification access.")));
        add(
                SettingsRow.value(
                        HOME_STYLE,
                        display::styleLabel,
                        () -> display.styleMenu(HOME_STYLE),
                        () -> new SettingsRow.Preview(0, "Home style", display.styleAbout())));
        add(
                SettingsRow.value(
                        SIZE,
                        display::sizeLabel,
                        () -> display.sizeMenu(SIZE),
                        () -> new SettingsRow.Preview(0, "Layout size", display.sizeAbout())));
        add(
                SettingsRow.value(
                        TILE_SHAPE,
                        look::tileShapeLabel,
                        () -> look.tileShapeMenu(TILE_SHAPE),
                        () -> new SettingsRow.Preview(0, "Tile shape", look.tileShapeAbout())));
        add(
                SettingsRow.value(
                        STATUS,
                        display::statusLabel,
                        () -> display.statusMenu(STATUS),
                        () -> new SettingsRow.Preview(0, "Status icons", display.statusAbout())));
        add(
                SettingsRow.value(
                        ALL_APPS,
                        display::allLabel,
                        display::allMenu,
                        () -> new SettingsRow.Preview(0, "All apps", display.allAbout())));
        add(
                SettingsRow.value(
                        HOME_LAYOUT,
                        display::homeLabel,
                        () -> display.homeMenu(HOME_LAYOUT),
                        () -> new SettingsRow.Preview(0, "Home layout", display.homeAbout())));
        add(
                SettingsRow.value(
                        NAMES,
                        display::namesLabel,
                        () -> display.namesMenu(NAMES),
                        () -> new SettingsRow.Preview(0, "Names on tiles", display.namesAbout())));
        add(
                SettingsRow.value(
                        PREVIEW_SIZE,
                        display::previewLabel,
                        display::previewMenu,
                        () -> new SettingsRow.Preview(0, "Preview size", display.previewAbout())));
    }

    private void motion() {
        add(
                SettingsRow.toggle(
                        MOTION,
                        Prefs.MOTION,
                        () -> {},
                        help(
                                0,
                                "Fluid motion",
                                "Springy focus, depth and the 3D flight into your TV. Turn"
                                        + " off for a calmer, simpler screen.")));
        add(
                SettingsRow.toggle(
                        LIVING,
                        Prefs.AMBIENT,
                        host::ambientChanged,
                        () ->
                                new SettingsRow.Preview(
                                        Wallpaper.THUMBS[style()],
                                        "Living wallpaper",
                                        "Clouds drift and water moves very slowly. Pauses"
                                                + " whenever an app is open.")));
        add(
                SettingsRow.toggle(
                        LIGHTING,
                        Prefs.STAGE,
                        () -> {},
                        () ->
                                new SettingsRow.Preview(
                                        Wallpaper.THUMBS[style()],
                                        "Room lighting",
                                        "The light behind your apps takes the colour of the one"
                                                + " you are on, and the wallpaper dims a"
                                                + " little.")));
        add(
                SettingsRow.toggle(
                        GLASS,
                        Prefs.GLASS,
                        host::glassChanged,
                        () ->
                                new SettingsRow.Preview(
                                        Wallpaper.THUMBS[style()],
                                        "Frosted glass",
                                        "Bars, cards and menus show a blurred copy of the"
                                                + " wallpaper behind them.")));
        add(
                SettingsRow.value(
                        GLASS_STRENGTH,
                        () -> Frost.NAMES[prefs.glassStrength()],
                        () ->
                                overlays.menu(
                                        "Glass strength",
                                        Frost.NAMES,
                                        prefs.glassStrength(),
                                        choice -> {
                                            prefs.setGlassStrength(choice);
                                            host.glassChanged();
                                            host.reload(GLASS_STRENGTH);
                                        }),
                        () ->
                                new SettingsRow.Preview(
                                        Wallpaper.THUMBS[style()],
                                        "Glass strength",
                                        "How much of the wallpaper shows through the glass:"
                                                + " Soft shows more, Deep less. Needs Frosted"
                                                + " glass to be on.")));
        add(
                SettingsRow.toggle(
                        CALM,
                        Prefs.CALM,
                        () -> {},
                        () ->
                                new SettingsRow.Preview(
                                        Wallpaper.THUMBS[style()],
                                        "Calm mode",
                                        "After a quiet moment the bar and clock fade back so"
                                                + " the wallpaper has the room. Any key brings"
                                                + " them back.")));
        add(
                SettingsRow.value(
                        PERFORMANCE,
                        () -> host.performance().label(),
                        () ->
                                overlays.menu(
                                        "Performance",
                                        Prefs.PERF_NAMES,
                                        prefs.perf(),
                                        choice -> {
                                            prefs.setPerf(choice);
                                            host.reload(PERFORMANCE);
                                            host.ambientChanged();
                                        }),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        "Performance",
                                        "Auto chooses for this TV ("
                                                + Hardware.describe(activity)
                                                + "). Light keeps the wallpaper still, the lightest"
                                                + " and coolest, and hides Living wallpaper, Room"
                                                + " lighting and Frosted glass, which it would"
                                                + " switch off anyway. Balanced and Quality add"
                                                + " them, with slow gliding light that pauses"
                                                + " while you use the remote and after a long"
                                                + " time without a key press.")));
        add(
                SettingsRow.toggle(
                        SOUND,
                        Prefs.SOUND,
                        () -> {},
                        help(
                                0,
                                "Navigation sounds",
                                "Soft, quiet feedback as you move and open apps.")));
    }

    private void home() {
        add(
                SettingsRow.value(
                        WIDGETS,
                        this::widgetSummary,
                        this::widgetEditor,
                        () -> new SettingsRow.Preview(0, "Home widgets", widgetsAbout())));
        add(
                SettingsRow.value(
                        HOME_ROWS,
                        homeRows::label,
                        () -> homeRows.menu(HOME_ROWS),
                        () -> new SettingsRow.Preview(0, "Home rows", homeRows.about())));
        add(
                SettingsRow.value(
                        CITY,
                        weather::cityLabel,
                        () -> weather.pickCity(CITY),
                        () -> new SettingsRow.Preview(0, "City", weather.cityAbout())));
        add(
                SettingsRow.value(
                        TEMPERATURE,
                        weather::unitLabel,
                        () -> weather.unitMenu(TEMPERATURE),
                        () -> new SettingsRow.Preview(0, "Temperature", weather.unitAbout())));
        add(
                SettingsRow.value(
                        HOME_SCREEN,
                        () -> homeScreen.isDefault() ? "shangOS" : "TV default",
                        homeScreen::show,
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        "Home screen",
                                        homeScreen.isDefault()
                                                ? "shangOS opens when you press Home. Choose to"
                                                        + " return to your TV's own home screen."
                                                : "Your TV's own home screen opens when you press"
                                                        + " Home.")));
        add(
                SettingsRow.value(
                        APPS_ORDER,
                        apps::sortLabel,
                        () -> apps.sortMenu(APPS_ORDER),
                        () -> new SettingsRow.Preview(0, "Apps order", apps.sortAbout())));
        add(
                SettingsRow.value(
                        HIDDEN,
                        apps::hiddenLabel,
                        () -> apps.showHidden(HIDDEN),
                        () -> new SettingsRow.Preview(0, "Hidden apps", apps.hiddenAbout())));
    }

    private void privacy() {
        add(
                SettingsRow.value(
                        PRIVACY,
                        () -> PrivacyScreen.summary(prefs),
                        () -> privacy.show(0),
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        "Privacy",
                                        "What "
                                                + activity.getString(R.string.app_name)
                                                + " can reach, which permissions it has, and the"
                                                + " switch that turns the network off.")));
    }

    private void system() {
        add(
                SettingsRow.value(
                        PROFILE,
                        () -> profiles.settings().label(),
                        () -> profiles.settings().open(),
                        () ->
                                new SettingsRow.Preview(
                                        0, "Profile", profiles.settings().about())));
        add(
                SettingsRow.value(
                        LOCKED_APPS,
                        lockedApps::label,
                        () -> lockedApps.open(LOCKED_APPS),
                        () ->
                                new SettingsRow.Preview(
                                        0, "Locked apps", lockedApps.about())));
        add(
                SettingsRow.value(
                        SETUP,
                        setup::progress,
                        () -> setup.show(setup.resumeStep()),
                        help(
                                0,
                                "Setup guide",
                                "Privacy choices, optional permissions and the home screen,"
                                        + " one step at a time.")));
        add(
                SettingsRow.value(
                        SCREEN_SAVER,
                        screenSaver::label,
                        screenSaver::menu,
                        help(
                                0,
                                "Screen saver",
                                "shangOS Ambient: your wallpaper, dimmed and drifting slowly,"
                                        + " with a large clock that changes corner every few"
                                        + " minutes. No network, nothing to allow.")));
        add(
                SettingsRow.value(
                        BACKUP,
                        () -> "",
                        backup::menu,
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        "Backup & restore",
                                        "Save your settings, photo and tile pictures to a local"
                                                + " file, or restore them. No account or network.")));
        add(
                SettingsRow.value(
                        DEVICE,
                        () -> "",
                        () -> activity.startActivity(new Intent(Settings.ACTION_SETTINGS)),
                        help(
                                0,
                                "Device settings",
                                "Network, picture, sound and accounts.")));
        add(
                SettingsRow.value(
                        ABOUT,
                        () -> "",
                        about::show,
                        () ->
                                new SettingsRow.Preview(
                                        0,
                                        "About " + activity.getString(R.string.app_name),
                                        "Version "
                                                + AboutScreen.version(activity)
                                                + " · based on Luma TV (MIT)")));
    }

    private String widgetSummary() {
        boolean inputs = !InputsWidget.list(activity).isEmpty();
        boolean network = Net.enabled(prefs);
        int n = 0;
        for (String id : WidgetCatalog.IDS)
            if (WidgetBoard.on(prefs, id) && WidgetCatalog.available(id, inputs, network)) n++;
        return n == 0 ? "Off" : n + " on";
    }

    private String widgetsAbout() {
        ArrayList<String> names = new ArrayList<>();
        for (String id : WidgetCatalog.IDS) {
            WidgetCatalog.Spec spec = WidgetCatalog.of(id);
            if (spec.needsInputs && InputsWidget.count == 0) continue;
            names.add(
                    id.equals("weather")
                            ? spec.title + " (off until you turn it on)"
                            : spec.title);
        }
        return "Choose what Home shows above your apps: "
                + String.join(", ", names.subList(0, names.size() - 1))
                + (names.size() > 1 ? " and " : "")
                + names.get(names.size() - 1)
                + ", and their order. Left and Right turn the pages.";
    }

    private void widgetEditor() {
        new WidgetEditor(activity, ui, prefs, overlays, screens, SettingsRows.WIDGETS);
    }
}
