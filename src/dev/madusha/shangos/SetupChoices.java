package dev.madusha.shangos;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The first-run guide's choices about how Home looks and what it holds: layout size, names on
 * tiles and where all apps live, which apps are on Home, widgets, and the screen saver. Each is the
 * same setting, set the same way, as its row in Settings (it reuses {@link DisplaySettings},
 * and {@link ScreenSaverSettings}); this class only lays them out as guide
 * steps and keeps the choice of Home apps.
 */
final class SetupChoices {
    /** What these steps need from the launcher. */
    interface Host {
        void post(Runnable action);
    }

    private final Activity activity;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Overlays overlays;
    private final ScreenSaverSettings saver;
    private final Host host;

    private final HomePick pick = new HomePick();
    private boolean hideRest;
    /** A layout size or an All apps choice was made: every grid has to be built again. */
    private boolean restart;
    /** The order and hidden set before anything was chosen here, so choices can be undone. */
    private ArrayList<String> baseOrder;

    private Set<String> baseHidden;
    private boolean dirty;

    SetupChoices(
            Activity activity,
            Prefs prefs,
            AppRepo repo,
            Overlays overlays,
            ScreenSaverSettings saver,
            Host host) {
        this.activity = activity;
        this.prefs = prefs;
        this.repo = repo;
        this.overlays = overlays;
        this.saver = saver;
        this.host = host;
    }

    /** True once the list of apps is known and not empty: only then can Home's apps be chosen. */
    boolean hasApps() {
        return !repo.apps().isEmpty();
    }

    /**
     * True once if Home has to start over when the guide closes (a new layout size, or All apps
     * moved): nothing is rebuilt while the guide is open, so no step restarts it half-way.
     */
    boolean takeRestart() {
        boolean was = restart;
        restart = false;
        return was;
    }

    /**
     * True once (until the next change) if something chosen here shows on Home itself, which then
     * has to be built again when the guide closes.
     */
    boolean takeChanged() {
        boolean was = dirty;
        dirty = false;
        return was;
    }

    // ---- Home style ----

    /** Widgets first or Content first: Home is built again when the guide closes. */
    void style(LinearLayout list, ArrayList<View> rows, Runnable again) {
        DisplaySettings display =
                new DisplaySettings(
                        activity,
                        prefs,
                        overlays,
                        row -> {
                            dirty = true;
                            host.post(again);
                        });
        rows.add(
                overlays.valueRow(
                        list,
                        activity.getString(R.string.settings_row_home_style_title),
                        display::styleLabel,
                        () -> display.styleMenu(""),
                        null));
    }

    // ---- Layout size ----

    /** The size applies when the guide closes: Home starts over then ({@link #takeRestart}). */
    void layout(LinearLayout list, ArrayList<View> rows, Runnable again) {
        DisplaySettings display =
                new DisplaySettings(
                        activity,
                        prefs,
                        overlays,
                        row -> {
                            restart = true;
                            host.post(again);
                        });
        rows.add(
                overlays.valueRow(
                        list,
                        activity.getString(R.string.settings_row_size_title),
                        display::sizeLabel,
                        () -> display.sizeMenu(""),
                        null));
    }

    // ---- Names on tiles, and where all apps live ----

    void names(LinearLayout list, ArrayList<View> rows, Runnable again) {
        DisplaySettings display =
                new DisplaySettings(
                        activity,
                        prefs,
                        overlays,
                        row -> {
                            dirty = true;
                            host.post(again);
                        });
        rows.add(
                overlays.valueRow(
                        list,
                        activity.getString(R.string.settings_row_names_title),
                        display::namesLabel,
                        () -> display.namesMenu(""),
                        null));
        rows.add(
                overlays.valueRow(
                        list,
                        activity.getString(R.string.settings_row_all_apps_title),
                        display::allLabel,
                        () ->
                                display.allMenu(
                                        () -> {
                                            restart = true;
                                            host.post(again);
                                        }),
                        null));
    }

    // ---- The apps on Home ----

    void homeRow(LinearLayout list, ArrayList<View> rows, Runnable again) {
        rows.add(
                overlays.valueRow(
                        list,
                        activity.getString(R.string.setup_home_apps_label),
                        () ->
                                pick.count() == 0
                                        ? activity.getString(R.string.setup_home_apps_keep)
                                        : activity.getResources()
                                                .getQuantityString(
                                                        R.plurals.setup_home_apps_chosen,
                                                        pick.count(),
                                                        pick.count()),
                        () -> picker(0, again),
                        null));
        rows.add(
                overlays.valueRow(
                        list,
                        activity.getString(R.string.setup_home_hide_others_label),
                        () ->
                                hideRest
                                        ? activity.getString(R.string.common_on)
                                        : activity.getString(R.string.common_off),
                        () -> {
                            hideRest = !hideRest;
                            commit();
                            host.post(again);
                        },
                        null));
    }

    /** A list of every app, A to Z; choosing one adds it to Home (or takes it off) and opens again. */
    private void picker(int focus, Runnable again) {
        List<App> apps = new ArrayList<>(repo.apps());
        apps.sort(
                (a, b) ->
                        AppOrder.label(prefs, a)
                                .compareToIgnoreCase(AppOrder.label(prefs, b)));
        String[] items = new String[apps.size() + 1];
        items[0] = activity.getString(R.string.setup_home_picker_done, pick.count());
        for (int i = 0; i < apps.size(); i++)
            items[i + 1] =
                    (pick.has(apps.get(i).pkg) ? "✓  " : "      ")
                            + AppOrder.label(prefs, apps.get(i));
        overlays.menu(
                activity.getString(R.string.setup_home_picker_title),
                items,
                focus,
                choice -> {
                    if (choice == 0) {
                        host.post(again);
                        return;
                    }
                    pick.toggle(apps.get(choice - 1).pkg);
                    commit();
                    host.post(() -> picker(choice, again));
                });
    }

    /** Saves the choice on top of what there was before: choosing nothing puts that back. */
    private void commit() {
        if (baseOrder == null) {
            baseOrder = AppOrder.order(repo, prefs);
            baseHidden = new HashSet<>(prefs.hidden());
        }
        Set<String> installed = new HashSet<>();
        for (App app : repo.apps()) installed.add(app.pkg);
        AppList.Edit edit = pick.apply(baseOrder, baseHidden, installed, hideRest);
        prefs.setOrderAndHidden(edit.orderCsv(), edit.hidden);
        ArrayList<HomeItem> layout =
                HomeLayout.fromOrder(edit.order, edit.hidden, Folders.parse(prefs.folders()));
        prefs.setHomeLayout(HomeLayout.serialize(layout));
        dirty = true;
    }

    // ---- Widgets and the screen saver ----

    void extras(LinearLayout list, ArrayList<View> rows, Runnable again) {
        boolean widgets = !HomeStyle.content(prefs.homeStyle());
        if (widgets)
            rows.add(
                    overlays.valueRow(
                            list,
                            activity.getString(R.string.setup_extras_widgets_label),
                            () -> {
                                int on = 0;
                                for (String id : WidgetBoard.IDS)
                                    if (WidgetBoard.on(prefs, id)) on++;
                                return activity.getString(R.string.settings_widgets_on_count, on);
                            },
                            () -> widgets(0, again),
                            null));
        if (widgets && !prefs.appsBelow()) {
            DisplaySettings display =
                    new DisplaySettings(
                            activity,
                            prefs,
                            overlays,
                            row -> {
                                dirty = true;
                                host.post(again);
                            });
            rows.add(
                    overlays.valueRow(
                            list,
                            activity.getString(R.string.settings_row_home_layout_title),
                            display::homeLabel,
                            () -> display.homeMenu(""),
                            null));
        }
        rows.add(
                overlays.valueRow(
                        list,
                        activity.getString(R.string.settings_row_screensaver_title),
                        saver::label,
                        saver::menu,
                        null));
    }

    /** Every widget by name with a tick when it is on; choosing one flips it. No pictures. */
    private void widgets(int focus, Runnable again) {
        String[] ids = WidgetBoard.IDS;
        String[] items = new String[ids.length + 1];
        items[0] = activity.getString(R.string.common_done);
        for (int i = 0; i < ids.length; i++)
            items[i + 1] =
                    (WidgetBoard.on(prefs, ids[i]) ? "✓  " : "      ")
                            + WidgetBoard.title(Ui.words(activity), ids[i]);
        overlays.menu(
                activity.getString(R.string.setup_widgets_menu_title),
                items,
                focus,
                choice -> {
                    if (choice == 0) {
                        host.post(again);
                        return;
                    }
                    Set<String> off = new HashSet<>();
                    for (int i = 0; i < ids.length; i++) {
                        boolean on = WidgetBoard.on(prefs, ids[i]);
                        if (i == choice - 1) on = !on;
                        if (!on) off.add(ids[i]);
                    }
                    WidgetBoard.save(prefs, WidgetBoard.order(prefs), off);
                    dirty = true;
                    host.post(() -> widgets(choice, again));
                });
    }
}
