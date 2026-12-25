package dev.madusha.shangos;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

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
    private final Ui ui;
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
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Overlays overlays,
            ScreenSaverSettings saver,
            Host host) {
        this.activity = activity;
        this.ui = ui;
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

    /** Widgets first or Content first: two visual cards, Home is built again when the guide closes. */
    void style(LinearLayout list, ArrayList<View> rows, Runnable again) {
        boolean content = HomeStyle.content(prefs.homeStyle());
        View widgets = optionCard(274, 190, activity.getString(R.string.home_style_widgets),
                !content, SetupVisuals.home(activity, ui, 254, 142, false), () -> {
                    prefs.setHomeStyle(HomeStyle.WIDGETS);
                    dirty = true;
                    host.post(again);
                });
        View contentCard = optionCard(274, 190, activity.getString(R.string.home_style_content),
                content, SetupVisuals.home(activity, ui, 254, 142, true), () -> {
                    prefs.setHomeStyle(HomeStyle.CONTENT);
                    dirty = true;
                    host.post(again);
                });
        addRow(list, 0, 190, 12, rows, content ? contentCard : widgets,
                content ? widgets : contentCard);
    }

    // ---- Layout size ----

    /** The size applies when the guide closes: Home starts over then ({@link #takeRestart}). */
    void layout(LinearLayout list, ArrayList<View> rows, Runnable again) {
        String selected = prefs.layoutSize();
        String[] keys = {Metrics.COMPACT, Metrics.COMFORTABLE, Metrics.COZY};
        int[] labels = {
            R.string.display_size_compact,
            R.string.display_size_comfortable,
            R.string.display_size_cozy
        };
        for (int i = 0; i < keys.length; i++) {
            final String key = keys[i];
            boolean chosen = key.equals(selected);
            View card =
                    SetupVisuals.wideOption(
                            activity,
                            ui,
                            560,
                            68,
                            activity.getString(labels[i]),
                            chosen,
                            key,
                            () -> {
                                prefs.setLayoutSize(key);
                                Metrics.apply(key);
                                restart = true;
                                host.post(again);
                            });
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(ui.px(560), ui.px(68));
            if (i > 0) lp.topMargin = ui.px(8);
            list.addView(card, lp);
            if (chosen) rows.add(card);
        }
        for (int i = 0; i < keys.length; i++) {
            View child = list.getChildAt(i);
            if (!rows.contains(child)) rows.add(child);
        }
    }

    // ---- Names on tiles, and where all apps live ----

    void names(LinearLayout list, ArrayList<View> rows, Runnable again) {
        boolean always = "always".equals(prefs.namesMode());
        View onFocus = optionCard(274, 102, activity.getString(R.string.display_names_on_focus),
                !always, SetupVisuals.names(activity, ui, 254, 54, false), () -> {
                    prefs.setNamesMode("focus");
                    dirty = true;
                    host.post(again);
                });
        View allNames = optionCard(274, 102, activity.getString(R.string.display_names_always),
                always, SetupVisuals.names(activity, ui, 254, 54, true), () -> {
                    prefs.setNamesMode("always");
                    dirty = true;
                    host.post(again);
                });
        addRow(list, 0, 102, 12, rows, always ? allNames : onFocus, always ? onFocus : allNames);
        boolean below = prefs.appsBelow();
        View tab = optionCard(274, 102, activity.getString(R.string.display_all_apps_tab),
                !below, SetupVisuals.allApps(activity, ui, 254, 54, false), () -> {
                    prefs.setAppsBelow(false);
                    restart = true;
                    host.post(again);
                });
        View beneath = optionCard(274, 102, activity.getString(R.string.display_all_below_home),
                below, SetupVisuals.allApps(activity, ui, 254, 54, true), () -> {
                    prefs.setAppsBelow(true);
                    restart = true;
                    host.post(again);
                });
        addRow(list, 10, 102, 12, rows, below ? beneath : tab, below ? tab : beneath);
    }

    private View optionCard(
            float w, float h, String label, boolean selected, FrameLayout art, Runnable pick) {
        return SetupVisuals.option(activity, ui, w, h, label, selected, art, pick);
    }

    /** A horizontal line of option cards; the first card added to {@code rows} takes focus. */
    private void addRow(
            LinearLayout list,
            float topGap,
            float height,
            float gap,
            ArrayList<View> rows,
            View... cards) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        float width = (560 - gap * (cards.length - 1)) / cards.length;
        for (int i = 0; i < cards.length; i++) {
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(ui.px(width), ui.px(height));
            if (i > 0) lp.setMarginStart(ui.px(gap));
            row.addView(cards[i], lp);
            if (!rows.contains(cards[i])) rows.add(cards[i]);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.px(height));
        lp.topMargin = ui.px(topGap);
        list.addView(row, lp);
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

    /** Every app as an icon card, A to Z; tapping one toggles it on Home, keeping the visual grid. */
    private void picker(int focus, Runnable again) {
        List<App> apps = new ArrayList<>(repo.apps());
        apps.sort(
                (a, b) ->
                        AppOrder.label(prefs, a)
                                .compareToIgnoreCase(AppOrder.label(prefs, b)));
        FrameLayout o = overlays.open(Theme.SCRIM);
        overlays.onCancel(() -> host.post(again));
        TextView title =
                ui.text(
                        activity.getString(R.string.setup_home_picker_title),
                        Metrics.DISPLAY,
                        Theme.WHITE,
                        "sans-serif-medium");
        title.setSingleLine(true);
        o.addView(title, ui.pos(860, 46, 48, 34));
        TextView hint =
                ui.text(
                        activity.getString(R.string.setup_step_home_row_body),
                        Metrics.BODY,
                        Theme.textWhite(0xBF),
                        "sans-serif");
        hint.setSingleLine(false);
        hint.setMaxLines(2);
        hint.setEllipsize(android.text.TextUtils.TruncateAt.END);
        o.addView(hint, ui.pos(860, 48, 49, 84));
        FrameLayout viewport = new FrameLayout(activity);
        viewport.setClipChildren(true);
        viewport.setClipToPadding(true);
        o.addView(viewport, ui.pos(864, 320, 48, 132));
        ScrollView sv = new ScrollView(activity);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipChildren(true);
        sv.setClipToPadding(true);
        viewport.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout grid = new LinearLayout(activity);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        sv.addView(grid, new FrameLayout.LayoutParams(-1, -2));
        final int cols = 5, cellW = 164, cellH = 96, gap = 10;
        ArrayList<FrameLayout> cells = new ArrayList<>();
        ArrayList<View> badges = new ArrayList<>();
        for (int start = 0; start < apps.size(); start += cols) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            row.setClipToPadding(false);
            for (int i = start; i < Math.min(apps.size(), start + cols); i++) {
                final App app = apps.get(i);
                FrameLayout cell = new FrameLayout(activity);
                ui.focus(cell);
                cell.setContentDescription(AppOrder.label(prefs, app));
                ImageView icon = new ImageView(activity);
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                Bitmap cached = repo.icon(app, () -> icon.post(() -> {
                    Bitmap loaded = repo.icon(app, null);
                    if (loaded != null) icon.setImageBitmap(loaded);
                }));
                if (cached != null) icon.setImageBitmap(cached);
                cell.addView(icon, ui.pos(48, 48, 14, 10));
                TextView name =
                        ui.text(
                                AppOrder.label(prefs, app),
                                Metrics.CAPTION,
                                Theme.WHITE,
                                "sans-serif-medium");
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                name.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                cell.addView(name, ui.pos(108, 22, 12, 64));
                View badge = new View(activity);
                cell.addView(badge, ui.pos(20, 20, cellW - 26, 8));
                View tick = SetupVisuals.tick(activity, ui, Theme.PANEL_FOCUS_INK);
                cell.addView(tick, ui.pos(12, 12, cellW - 22, 12));
                Runnable paint = () -> {
                    boolean on = pick.has(app.pkg);
                    GradientDrawable bg = ui.shape(Theme.PANEL_ROW, Metrics.CONTROL);
                    bg.setStroke(
                            ui.px(cell.hasFocus() ? 2.2f : on ? 1.6f : 1f),
                            cell.hasFocus()
                                    ? Theme.WHITE
                                    : on ? Theme.white(0xDD) : Theme.white(0x33));
                    cell.setBackground(bg);
                    cell.setElevation(ui.px(cell.hasFocus() ? 8 : 0));
                    badge.setBackground(ui.shape(on ? Theme.PANEL_FOCUS : Theme.white(0x26), 10));
                    tick.setVisibility(on ? View.VISIBLE : View.GONE);
                };
                cell.setTag(paint);
                paint.run();
                cell.setOnFocusChangeListener((v, f) -> paint.run());
                cell.setOnClickListener(v -> {
                    pick.toggle(app.pkg);
                    commit();
                    paint.run();
                    TextView done = doneButton;
                    if (done != null)
                        done.setText(activity.getString(R.string.setup_home_picker_done, pick.count()));
                });
                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(ui.px(cellW), ui.px(cellH));
                if (i > start) lp.setMarginStart(ui.px(gap));
                row.addView(cell, lp);
                cells.add(cell);
            }
            grid.addView(row, new LinearLayout.LayoutParams(-1, ui.px(cellH + gap)));
        }
        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        o.addView(buttons, ui.pos(420, 44, 48, 466));
        doneButton =
                overlays.button(
                        buttons,
                        activity.getString(R.string.setup_home_picker_done, pick.count()),
                        true,
                        () -> {
                            overlays.close(false);
                            host.post(again);
                        });
        host.post(
                () -> {
                    if (!cells.isEmpty()) cells.get(Math.max(0, Math.min(cells.size() - 1, focus))).requestFocus();
                });
    }

    private TextView doneButton;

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
                            () -> widgetPicker(again),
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

    /** Widget choices as visual cards with the widget's own glyph and On/Off state. */
    private void widgetPicker(Runnable again) {
        FrameLayout o = overlays.open(Theme.SCRIM);
        overlays.onCancel(() -> host.post(again));
        TextView title =
                ui.text(
                        activity.getString(R.string.setup_widgets_menu_title),
                        Metrics.DISPLAY,
                        Theme.WHITE,
                        "sans-serif-medium");
        title.setSingleLine(true);
        o.addView(title, ui.pos(860, 46, 48, 34));
        int cols = 3, gap = 12, cellW = 280, cellH = 132;
        ArrayList<FrameLayout> cells = new ArrayList<>();
        for (int start = 0; start < WidgetBoard.IDS.length; start += cols) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            row.setClipToPadding(false);
            for (int i = start; i < Math.min(WidgetBoard.IDS.length, start + cols); i++) {
                final String id = WidgetBoard.IDS[i];
                FrameLayout cell = new FrameLayout(activity);
                ui.focus(cell);
                String name = WidgetBoard.title(Ui.words(activity), id);
                String about = WidgetBoard.about(Ui.words(activity), id);
                cell.setContentDescription(name);
                View glyphWell = new View(activity);
                glyphWell.setBackground(ui.shape(Theme.white(0x14), Metrics.CONTROL));
                cell.addView(glyphWell, ui.pos(42, 42, 14, 14));
                Glyph glyph =
                        new Glyph(activity)
                                .kind(WidgetBoard.glyph(id))
                                .color(Theme.textWhite(0xE6));
                cell.addView(glyph, ui.pos(24, 24, 23, 23));
                TextView heading =
                        ui.text(name, Metrics.BODY, Theme.WHITE, "sans-serif-medium");
                heading.setSingleLine(true);
                heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
                cell.addView(heading, ui.pos(cellW - 84, 24, 66, 16));
                TextView detail =
                        ui.text(about, Metrics.CAPTION, Theme.textWhite(0x99), "sans-serif");
                detail.setSingleLine(false);
                detail.setMaxLines(3);
                detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
                cell.addView(detail, ui.pos(cellW - 84, 54, 66, 42));
                View badge = new View(activity);
                cell.addView(badge, ui.pos(20, 20, cellW - 26, 8));
                View tick = SetupVisuals.tick(activity, ui, Theme.PANEL_FOCUS_INK);
                cell.addView(tick, ui.pos(12, 12, cellW - 22, 12));
                Runnable paint = () -> {
                    boolean on = WidgetBoard.on(prefs, id);
                    GradientDrawable bg = ui.shape(Theme.PANEL_ROW, Metrics.CONTROL);
                    bg.setStroke(
                            ui.px(cell.hasFocus() ? 2.2f : on ? 1.6f : 1f),
                            cell.hasFocus()
                                    ? Theme.WHITE
                                    : on ? Theme.white(0xDD) : Theme.white(0x33));
                    cell.setBackground(bg);
                    cell.setElevation(ui.px(cell.hasFocus() ? 8 : 0));
                    badge.setBackground(ui.shape(on ? Theme.PANEL_FOCUS : Theme.white(0x26), 10));
                    tick.setVisibility(on ? View.VISIBLE : View.GONE);
                };
                cell.setTag(paint);
                cell.setOnFocusChangeListener((v, f) -> paint.run());
                cell.setOnClickListener(v -> {
                    ArrayList<String> order = WidgetBoard.order(prefs);
                    Set<String> off = new HashSet<>();
                    for (String w : WidgetBoard.IDS) {
                        boolean on = WidgetBoard.on(prefs, w);
                        if (w.equals(id)) on = !on;
                        if (!on) off.add(w);
                    }
                    WidgetBoard.save(prefs, order, off);
                    dirty = true;
                    paint.run();
                });
                paint.run();
                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(ui.px(cellW), ui.px(cellH));
                if (i > start) lp.setMarginStart(ui.px(gap));
                row.addView(cell, lp);
                cells.add(cell);
            }
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(-1, ui.px(cellH + gap));
            lp.topMargin = ui.px(start == 0 ? 0 : 0);
            o.addView(row, ui.pos(864, cellH + gap, 48, 96 + (start / cols) * (cellH + gap)));
        }
        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        o.addView(buttons, ui.pos(420, 44, 48, 466));
        overlays.button(
                buttons,
                activity.getString(R.string.common_done),
                true,
                () -> {
                    overlays.close(false);
                    host.post(again);
                });
        host.post(
                () -> {
                    if (!cells.isEmpty()) cells.get(0).requestFocus();
                });
    }


}
