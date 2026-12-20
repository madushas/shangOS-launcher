package dev.madusha.shangos;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * A scrolling grid of app tiles in a window: Home's row, the Apps tab, or the panel below Home. It
 * owns the tiles, the scrolling ({@link Glide}), which tile has focus and the keys that move
 * between them. What differs between the three is passed in, not remembered here: where the window
 * sits and which apps it shows ({@link GridSpec}), and what the page around it does when focus moves
 * ({@link Page}). A picked-up tile is the business of {@link GrabController}.
 */
final class AppGrid implements GrabController.Grid {
    /** What a grid needs from the launcher. */
    interface Host {
        /** True on a pale wallpaper (dark text). */
        boolean light();

        Wallpaper wallpaper();

        /** Opens {@code app}; {@code origin} (may be null) is the card its window grows out of. */
        void launch(App app, View origin);

        /** The menu to open, move (if {@code move} is not null), hide or inspect the app. */
        void menu(App app, Runnable move);
    }

    /** What the page around the grid does when focus moves in it. */
    interface Page {
        /** Focus arrived on {@code app}. */
        void selected(App app);

        /** Focus left a tile (it may land on another one next). */
        void blurred();

        /** Down on the last row at screen x: true if something below takes the focus. */
        boolean below(int column, float x);

        /** Up from the first row, with the tile's centre at {@code x} (screen pixels). */
        void above(float x);
    }

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Feedback feedback;
    private final Host host;
    private final Selection selection;
    private final GridSpec spec;
    private final Page page;
    private final GrabController grabs;
    private TileGrid tiles;
    private ScrollView scroll;
    private Glide glide;
    private LinearLayout rows;

    /** The app whose tile has focus now, null when focus is elsewhere. */
    private String litPackage;

    AppGrid(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Feedback feedback,
            Host host,
            Selection selection,
            GridSpec spec,
            Page page) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.feedback = feedback;
        this.host = host;
        this.selection = selection;
        this.spec = spec;
        this.page = page;
        grabs =
                new GrabController(
                        this,
                        new GrabController.Host() {
                            public void menu(App app, Runnable move) {
                                host.menu(app, move);
                            }

                            public void click() {
                                feedback.click();
                            }

                            public void moved(int directionX, int directionY) {
                                feedback.moved(directionX, directionY);
                            }

                            public void step(int index) {
                                feedback.step(index);
                            }

                            public void instruct() {
                                Toast.makeText(
                                                activity,
                                                "Arrows move it, OK puts it down.",
                                                Toast.LENGTH_SHORT)
                                        .show();
                            }
                        },
                        (pkg, over, after) -> AppOrder.moveOver(repo, prefs, pkg, over, after));
    }

    // ---- building ----

    /** Adds the window to {@code parent} and makes the tiles. */
    void build(FrameLayout parent) {
        scroll = new CalmScroll(activity);
        scroll.setFillViewport(false);
        scroll.setClipChildren(spec.window);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        glide = new Glide(scroll);
        rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setClipChildren(false);
        rows.setClipToPadding(false);
        rows.setPadding(ui.px(Metrics.INSET), ui.px(spec.padTop), ui.px(Metrics.INSET), ui.px(30));
        scroll.addView(rows, new ScrollView.LayoutParams(-1, -2));
        tiles =
                new TileGrid(
                        activity,
                        ui,
                        repo,
                        tileHost,
                        spec,
                        scroll,
                        glide,
                        ui.px(spec.padTop),
                        ui.px(spec.height));
        parent.addView(scroll, ui.pos(960, spec.height, 0, spec.y));
        refresh();
    }

    /** The grid is going away or being built again: motion and picked-up state stop. */
    void clear() {
        grabs.reset();
        litPackage = null;
        if (tiles != null) tiles.stopMotion();
        if (glide != null) glide.stop();
    }

    /** The launcher went behind another app. */
    void pause() {
        grabs.reset();
        if (tiles != null) tiles.snapMotion();
    }

    /** (Re)reads the apps and shows them, or the message in their place, in the rows. */
    void refresh() {
        boolean light = host.light();
        rows.removeAllViews();
        ArrayList<App> list = AppOrder.visible(repo, prefs, spec.all);
        int count = 0;
        if (!repo.loaded()) {
            rows.addView(
                    AppSkeleton.row(activity, ui, light, feedback.motion(), spec),
                    new LinearLayout.LayoutParams(-1, ui.px(spec.rowH())));
        } else if (list.isEmpty()) {
            rows.addView(
                    ui.text(
                            prefs.appsBelow()
                                    ? "Your home is empty. Press Down for all apps."
                                    : "Your home is empty. Find your apps in the Apps tab.",
                            15,
                            Theme.ink(light, 0xBB),
                            "sans-serif"));
        } else {
            count =
                    spec.maxRows == Integer.MAX_VALUE
                            ? list.size()
                            : Math.min(spec.maxRows * spec.columns, list.size());
            rows.addView(tiles, new LinearLayout.LayoutParams(-1, -2));
        }
        tiles.show(list, count);
    }

    // ---- what the page reads ----

    /** The views that slide in with the page: the messages and the tiles on screen. */
    void entering(List<View> out) {
        for (int i = 0; i < rows.getChildCount(); i++)
            if (rows.getChildAt(i) instanceof TextView) out.add(rows.getChildAt(i));
        tiles.shown(out);
    }

    /**
     * The first time the apps appear after the launcher starts: {@code lead} (the greeting), the
     * widgets and then the tiles rise into place one after another. False when there is nothing to
     * show yet.
     */
    boolean rise(View lead, WidgetBoard board) {
        if (tiles.count() == 0 || lead == null) return false;
        ArrayList<View> views = new ArrayList<>();
        views.add(lead);
        tiles.shown(views);
        Rise.play(ui, views, board);
        return true;
    }

    /** The selected app, null when it is not in this grid. */
    App selectedApp() {
        int at = tiles.indexOf(selection.pkg);
        return at < 0 ? null : tiles.app(at);
    }

    int scrollY() {
        return scroll != null ? scroll.getScrollY() : 0;
    }

    boolean grabActive() {
        return grabs.active();
    }

    /** Back puts the tile down where it is. True if one was picked up. */
    boolean cancelGrab() {
        return grabs.cancel();
    }

    // ---- focus ----

    /** Focuses the selected app's tile, else the first one. */
    void focusSelected() {
        int at = Math.max(0, tiles.indexOf(selection.pkg));
        AppTile tile = tiles.ensure(at);
        if (tile != null) tile.requestFocus();
    }

    /** Focuses the tile in column {@code column} of the first row (clamped); false if none. */
    boolean focusColumn(int column) {
        return focusIndex(Math.max(0, Math.min(column, spec.columns - 1)));
    }

    /** Focuses tile {@code i} (the last if fewer), grid at the top; false if there are none. */
    boolean focusIndex(int i) {
        if (tiles.count() == 0) return false;
        glide.stop();
        scroll.scrollTo(0, 0);
        return tiles.ensure(Math.min(Math.max(0, i), tiles.count() - 1)).requestFocus();
    }

    /** The index of the focused tile, -1 if none. */
    int focusedIndex() {
        return tiles.focusedIndex();
    }

    /** Back: scrolls to the top and focuses the first tile. True if it was scrolled. */
    boolean rewind() {
        if (scroll == null || scroll.getScrollY() <= 0) return false;
        AppTile first = tiles.ensure(0);
        glide.to(0);
        if (first != null) first.requestFocus();
        return true;
    }

    /** The first-row tile nearest {@code x} (screen pixels): where Down from a widget lands. */
    AppTile nearestTile(float x) {
        AppTile best = null;
        float d = Float.MAX_VALUE;
        int[] l = new int[2];
        for (int i = 0; i < Math.min(spec.columns, tiles.count()); i++) {
            AppTile t = tiles.ensure(i);
            t.getLocationOnScreen(l);
            float e = Math.abs(l[0] + t.getWidth() / 2f - x);
            if (e < d) {
                d = e;
                best = t;
            }
        }
        if (best != null) feedback.moved(0, 1);
        return best;
    }

    /** The room takes the colour of the focused app (its icon's, once that has been read). */
    private void stageFor(App app) {
        int accent =
                repo.accent(
                        app,
                        () -> {
                            if (app.pkg.equals(litPackage)) stageFor(app);
                        });
        host.wallpaper().stage(accent == Tint.NEUTRAL ? 0 : accent);
    }

    // ---- GrabController.Grid ----

    @Override
    public int size() {
        return tiles.count();
    }

    @Override
    public int indexOf(String pkg) {
        return tiles.indexOf(pkg);
    }

    @Override
    public App appAt(int index) {
        return tiles.app(index);
    }

    @Override
    public int columns() {
        return spec.columns;
    }

    /** A sorted list of all apps cannot be rearranged by hand. */
    @Override
    public boolean reorderable() {
        return !spec.all || AppList.MANUAL.equals(prefs.appsSort());
    }

    @Override
    public void lift(String pkg, boolean on) {
        AppTile t = tiles.tileAt(tiles.indexOf(pkg));
        if (t != null) t.setGrabbed(on);
    }

    @Override
    public void move(int from, int to) {
        tiles.move(from, to);
    }

    @Override
    public void focus(String pkg) {
        AppTile t = tiles.ensure(tiles.indexOf(pkg));
        if (t != null) t.requestFocus();
    }

    @Override
    public void post(String pkg, Runnable r) {
        AppTile t = tiles.ensure(tiles.indexOf(pkg));
        if (t != null) t.post(r);
    }

    // ---- what the tiles ask ----

    private final AppTile.Host tileHost =
            new AppTile.Host() {
                public boolean motion() {
                    return feedback.motion();
                }

                public boolean light() {
                    return host.light();
                }

                public int directionX() {
                    return feedback.directionX();
                }

                public int directionY() {
                    return feedback.directionY();
                }

                public int count() {
                    return tiles.count();
                }

                public int find(char initial, int from) {
                    ArrayList<String> names = new ArrayList<>();
                    for (int i = 0; i < tiles.count(); i++) names.add(tiles.app(i).label);
                    return GridJump.nextWithInitial(names, from, initial);
                }

                public int pageRows() {
                    return spec.pageRows();
                }

                public void selected(App app) {
                    selection.pkg = app.pkg;
                    litPackage = app.pkg;
                    page.selected(app);
                    if (!spec.content) stageFor(app);
                }

                public boolean names() {
                    return spec.names || prefs.namesMode().equals("always");
                }

                public void blurred() {
                    page.blurred();
                    tiles.setFocusRow(-1);
                    litPackage = null;
                    host.wallpaper().stageOff();
                }

                public void follow(int index) {
                    tiles.setFocusRow(index / spec.columns);
                    host.wallpaper().follow(index, spec.columns);
                }

                public void reveal(AppTile t) {
                    int row = ((View) t.getParent()).getTop() + tiles.getTop() + t.getTop();
                    int ahead = ui.px(spec.rowH() * .45f); // half of the next row shows
                    glide.reveal(row - ui.px(14) - ahead, row + t.getHeight() + ui.px(5) + ahead);
                }

                public void scrollToTop() {
                    glide.to(0);
                }

                public void launch(App app, View origin) {
                    host.launch(app, origin);
                }

                public void menu(App app) {
                    grabs.showMenu(app);
                }

                public void hold(App app) {
                    grabs.hold(app);
                }

                public boolean grabbed(App app) {
                    return grabs.isGrabbed(app.pkg);
                }

                public void nudge(int step) {
                    grabs.nudge(step);
                }

                public void drop() {
                    grabs.release();
                }

                public boolean below(int column, float x) {
                    return page.below(column, x);
                }

                public void above(float x) {
                    page.above(x);
                }

                public void moveTo(int next, int directionX, int directionY) {
                    feedback.moved(directionX, directionY);
                    feedback.step(next);
                    tiles.ensure(next).requestFocus();
                }
            };
}
