package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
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
 * The Home and Apps pages: the greeting, the widget board (Home only) and the grid of app tiles.
 * Owns the tiles, which app is selected and which widget page Home is on, and builds them into the
 * launcher's content frame; the launcher decides when.
 */
final class AppPages {
    /** Apps that come first on a fresh install. */
    static final String[] PINNED = {
        "com.google.android.youtube.tv",
        "com.netflix.ninja",
        "com.amazon.amazonvideo.livingroom",
        "com.disney.disneyplus",
        "com.spotify.tv.android",
        "com.google.android.youtube.tvmusic"
    };

    /** What the pages need from the launcher. */
    interface Host {
        /** True on a pale wallpaper (dark text). */
        boolean light();

        /** True while the launcher is in front. */
        boolean started();

        Wallpaper wallpaper();

        /** The tab bar's tab {@code index}. */
        View tab(int index);

        /** The tab of the page being shown. */
        View pageTab();

        /** Opens {@code app}; {@code origin} (may be null) is the card its window grows out of. */
        void launch(App app, View origin);

        /** Hold OK on a tile: the menu to move, hide or inspect the app. */
        void menu(App app);
    }

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Hero hero;
    private final Feedback feedback;
    private final Host host;
    private final ArrayList<AppTile> tiles = new ArrayList<>();
    private ScrollView scroll;
    private Glide glide;
    private FrameLayout heroView;
    private LinearLayout rows;
    private WidgetBoard board;
    private int homePage;
    private boolean home = true;
    private int homeRows = 1;

    /** The stage of {@link AllApps} this page lives on (all apps below Home); its level is kept. */
    private AllApps stage;

    private int stageLevel;

    /** Set on the grid of the panel below Home: its stage, and no greeting of its own. */
    private AllApps owner;

    private boolean quiet;
    private float tilesY = Metrics.APPS_TILES_Y, viewportH = -1;
    private String selectedPackage = PINNED[0];

    /** The app whose tile has focus now, null when focus is elsewhere. */
    private String litPackage;

    /** The app whose tile is picked up to be moved, null when none is. */
    private String grabbed;

    private boolean moved, ignoreRelease;

    AppPages(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Hero hero,
            Feedback feedback,
            Host host) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.hero = hero;
        this.feedback = feedback;
        this.host = host;
    }

    // ---- which apps, in what order ----

    /** The saved order of every app, installed or not. */
    ArrayList<String> order() {
        return AppOrder.order(repo, prefs);
    }

    /** The apps to show: all of them (the grid of all apps) or those not hidden (Home). */
    ArrayList<App> visibleApps(boolean all) {
        return AppOrder.visible(repo, prefs, all);
    }

    // ---- selection ----

    /** The app whose tile gets focus when a page is shown. */
    void select(String pkg) {
        selectedPackage = pkg;
    }

    /** Home starts on the first pinned app again. */
    void selectDefault() {
        selectedPackage = PINNED[0];
        stageLevel = 0;
        if (stage != null) stage.park();
    }

    // ---- building ----

    /** A page is about to be rebuilt: stop the tiles and remember which widget page Home is on. */
    void clear() {
        grabbed = null;
        litPackage = null;
        if (stage != null) {
            stageLevel = stage.level();
            stage.clear();
            stage = null;
        }
        host.wallpaper().stageOff();
        for (AppTile tile : tiles) tile.movement.stop();
        if (board != null) homePage = board.index;
        board = null;
        tiles.clear();
        if (glide != null) glide.stop();
    }

    /** Adds the Home ({@code onHome}) or Apps page to {@code content}. */
    void build(FrameLayout content, boolean onHome) {
        home = onHome;
        boolean below = home && prefs.appsBelow();
        homeRows = home && !below ? Metrics.homeRows(prefs.homeRows()) : 1;
        FrameLayout page = content;
        if (below) {
            stage = new AllApps(activity, ui, repo, feedback, this, host.light(), stageLevel);
            page = stage.attach(content);
        }
        // Without widgets (or with two rows of apps, which have no room for them), the greeting
        // moves down to sit just above the favourites and the wallpaper stays open above it.
        ArrayList<ArrayList<String>> layout =
                home && homeRows == 1
                        ? WidgetBoard.pages(prefs, !InputsWidget.list(activity).isEmpty())
                        : new ArrayList<>();
        if (!quiet) {
            FrameLayout heroView = hero.build(home);
            if (hero.backdrop() != null) page.addView(hero.backdrop(), ui.pos(960, 220, 0, 72));
            page.addView(
                    heroView,
                    ui.pos(
                            864,
                            88,
                            48,
                            home ? Metrics.homeHeroY(homeRows, !layout.isEmpty()) : 100));
            this.heroView = heroView;
        }
        if (home && !layout.isEmpty()) {
            board = new WidgetBoard(activity, boardHost, layout, homePage);
            homePage = board.index;
            page.addView(board, ui.pos(WidgetBoard.W, WidgetBoard.H, 0, 0));
            board.setActive(host.started());
        }
        scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.setClipChildren(quiet); // the panel below Home is a window: rows end at its edges
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        glide = new Glide(scroll);
        rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setClipChildren(false);
        rows.setClipToPadding(false);
        rows.setPadding(
                ui.px(Metrics.INSET),
                ui.px(home ? Metrics.homeRowPad(homeRows) : 10),
                ui.px(Metrics.INSET),
                ui.px(30));
        scroll.addView(rows, new ScrollView.LayoutParams(-1, -2));
        if (below && Metrics.homeRowPad(1) >= 12)
            page.addView(
                    AllApps.shelf(ui, host.light()),
                    ui.pos(300, 16, Metrics.INSET + 4, Metrics.HOME_TILES_Y - 8));
        page.addView(
                scroll,
                ui.pos(
                        960,
                        home ? Metrics.homeViewportH(homeRows) : viewportH(),
                        0,
                        home ? Metrics.homeTilesY(homeRows) : tilesY));
        fillTiles();
        if (below) stage.finish(selectedPackage);
    }

    private float viewportH() {
        return viewportH > 0 ? viewportH : Metrics.appsViewportH();
    }

    // ---- the panel below Home ----

    /** A grid for {@link AllApps}: the same page, built as the Apps page, without a greeting. */
    AppPages sibling(AllApps owner, float y, float height) {
        AppPages grid = new AppPages(activity, ui, prefs, repo, hero, feedback, host);
        grid.owner = owner;
        grid.quiet = true;
        grid.tilesY = y;
        grid.viewportH = height;
        return grid;
    }

    /** The tiles are made again (the order may have changed in the grid below). */
    void refreshTiles() {
        fillTiles();
    }

    /** Focuses tile {@code i} (the last if fewer), grid at the top; false if there are none. */
    boolean focusIndex(int i) {
        if (tiles.isEmpty()) return false;
        glide.stop();
        scroll.scrollTo(0, 0);
        return tiles.get(Math.min(Math.max(0, i), tiles.size() - 1)).requestFocus();
    }

    /** The index of the focused tile, -1 if none. */
    int focusedIndex() {
        for (AppTile t : tiles) if (t.hasFocus()) return t.index;
        return -1;
    }


    /** (Re)creates the tiles, or the message in their place, in the rows. */
    private void fillTiles() {
        boolean light = host.light();
        rows.removeAllViews();
        tiles.clear();
        ArrayList<App> list = visibleApps(!home);
        if (!repo.loaded()) {
            rows.addView(
                    AppSkeleton.row(activity, ui, light, feedback.motion()),
                    new LinearLayout.LayoutParams(-1, ui.px(Metrics.rowH())));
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
            int count = home ? Math.min(homeRows * Metrics.columns, list.size()) : list.size();
            for (int start = 0; start < count; start += Metrics.columns) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                row.setGravity(Gravity.TOP);
                for (int i = start; i < Math.min(start + Metrics.columns, count); i++) {
                    AppTile tile = new AppTile(activity, ui, repo, tileHost, list.get(i), i);
                    LinearLayout.LayoutParams tp =
                            new LinearLayout.LayoutParams(
                                    ui.px(Metrics.tileW), ui.px(Metrics.tileH + 32));
                    if (i > start) tp.leftMargin = ui.px(Metrics.gap);
                    row.addView(tile, tp);
                    tiles.add(tile);
                }
                rows.addView(row, new LinearLayout.LayoutParams(-1, ui.px(Metrics.rowH())));
            }
        }
    }


    /**
     * The first time the apps appear after the launcher starts: the greeting, the widgets and then
     * the tiles rise into place one after another. False when there are no tiles to show yet.
     */
    boolean rise() {
        if (tiles.isEmpty() || heroView == null) return false;
        ArrayList<View> views = new ArrayList<>();
        views.add(heroView);
        views.addAll(tiles);
        Rise.play(ui, views, board);
        return true;
    }

    /** The views that slide in with the page: the messages and the tiles. */
    List<View> entering() {
        ArrayList<View> views = new ArrayList<>();
        for (int i = 0; i < rows.getChildCount(); i++)
            if (rows.getChildAt(i) instanceof TextView) views.add(rows.getChildAt(i));
        views.addAll(tiles);
        return views;
    }

    // ---- focus ----

    /** Focuses the selected app's tile, else the first one. */
    void focusFirst() {
        if (stage != null && stage.level() == 1) {
            stage.focus();
            return;
        }
        for (AppTile tile : tiles)
            if (tile.app.pkg.equals(selectedPackage)) {
                tile.requestFocus();
                return;
            }
        if (!tiles.isEmpty()) tiles.get(0).requestFocus();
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

    /** The hero shows the selected app again: it may have been opened since it was last shown. */
    void refreshHero() {
        for (AppTile tile : tiles)
            if (tile.app.pkg.equals(selectedPackage)) {
                hero.select(tile.app);
                return;
            }
    }

    /** Home's first widget, or null when there are none. */
    View firstWidget() {
        return board != null ? board.first() : null;
    }

    /** Back: Home's widgets return to their first page. True if that was needed. */
    boolean rewindWidgets() {
        if (stage != null && stage.level() == 1) return false;
        if (board == null || board.index <= 0) return false;
        board.showPage(0);
        return true;
    }

    /** Back: the grid scrolls to its top and the first tile is focused. True if that was needed. */
    boolean rewindGrid() {
        if (stage != null && stage.level() == 1) return stage.back();
        if (scroll == null || scroll.getScrollY() <= 0) return false;
        glide.to(0);
        if (!tiles.isEmpty()) tiles.get(0).requestFocus();
        return true;
    }

    private AppTile nearestTile(float x) {
        AppTile best = null;
        float d = Float.MAX_VALUE;
        int[] l = new int[2];
        for (AppTile t : tiles) {
            if (t.index >= Metrics.columns) break;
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

    // ---- picking a tile up to move it ----

    private AppTile tile(String pkg) {
        for (AppTile t : tiles) if (t.app.pkg.equals(pkg)) return t;
        return null;
    }

    private void grab(App app) {
        AppTile t = tile(app.pkg);
        if (t == null) return;
        if (!home && !AppList.MANUAL.equals(prefs.appsSort())) {
            host.menu(app); // a sorted Apps tab cannot be rearranged by hand
            return;
        }
        grabbed = app.pkg;
        moved = false;
        ignoreRelease = true; // the release of this very press must not put it down
        t.setGrabbed(true);
        feedback.click();
    }

    /** Moves the picked-up tile {@code step} places (a row is COLUMNS), if there is room. */
    private void move(int step) {
        AppTile t = tile(grabbed);
        if (t == null) return;
        int to = tiles.indexOf(t) + step;
        if (to < 0 || to >= tiles.size()) return;
        AppList.Edit edit =
                AppList.moveOver(
                        order(), prefs.hidden(), grabbed, tiles.get(to).app.pkg, step > 0);
        prefs.setOrderAndHidden(edit.orderCsv(), edit.hidden);
        moved = true;
        boolean sideways = Math.abs(step) == 1;
        feedback.moved(sideways ? step : 0, sideways ? 0 : step / Metrics.columns);
        for (AppTile old : tiles) old.movement.stop();
        fillTiles();
        AppTile next = tile(grabbed);
        if (next != null) {
            next.requestFocus();
            next.setGrabbed(true);
        }
        feedback.step(to);
    }

    /** OK: puts the tile down; put down where it was picked up, the app's menu opens instead. */
    private void release() {
        if (ignoreRelease) {
            ignoreRelease = false;
            return;
        }
        finishGrab(true);
    }

    /** Back puts the tile down where it is. True if one was picked up. */
    boolean cancelGrab() {
        if (stage != null && stage.cancelGrab()) return true;
        if (grabbed == null) return false;
        finishGrab(false);
        return true;
    }

    private void finishGrab(boolean menuIfUnmoved) {
        AppTile t = tile(grabbed);
        grabbed = null;
        if (t == null) return;
        t.setGrabbed(false);
        if (!moved && menuIfUnmoved) host.menu(t.app);
        else feedback.click();
    }

    // ---- lifecycle ----

    /** The launcher is in front again: the widgets update. */
    void resume() {
        if (board != null) {
            board.setActive(true);
            board.refresh();
        }
    }

    void pause() {
        grabbed = null;
        if (stage != null) stage.pause();
        if (board != null) board.setActive(false);
        for (AppTile tile : tiles) tile.movement.snap();
    }

    /** A permission was granted or refused: the widgets look again. */
    void refreshWidgets() {
        if (board != null) board.refresh();
    }

    /** Home shows its first widget page next time (Home pressed on Home). */
    void firstWidgetPage() {
        homePage = 0;
    }

    /** Forget the widgets, so the next build starts on their first page. */
    void resetWidgets() {
        board = null;
        homePage = 0;
    }

    // ---- what the tiles and the widgets ask of the launcher ----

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
                    return tiles.size();
                }

                public int find(char initial, int from) {
                    ArrayList<String> names = new ArrayList<>();
                    for (AppTile t : tiles) names.add(t.app.label);
                    return GridJump.nextWithInitial(names, from, initial);
                }

                public int pageRows() {
                    if (home) return homeRows;
                    return Math.max(1, (int) (viewportH() / Metrics.rowH()));
                }

                public void selected(App app) {
                    selectedPackage = app.pkg;
                    litPackage = app.pkg;
                    if (stage != null) stage.hint(true);
                    if (!quiet) hero.select(app);
                    stageFor(app);
                }

                public boolean names() {
                    return quiet || prefs.namesMode().equals("always");
                }

                public void blurred() {
                    if (stage != null) stage.hint(false);
                    litPackage = null;
                    host.wallpaper().stageOff();
                }

                public void follow(int index) {
                    host.wallpaper().follow(index);
                }

                public void reveal(AppTile t) {
                    int row = ((View) t.getParent()).getTop() + t.getTop();
                    glide.reveal(row - ui.px(14), row + t.getHeight() + ui.px(5));
                }

                public void scrollToTop() {
                    glide.to(0);
                }

                public void launch(App app, View origin) {
                    host.launch(app, origin);
                }

                public void menu(App app) {
                    host.menu(app);
                }

                public void hold(App app) {
                    grab(app);
                }

                public boolean grabbed(App app) {
                    return app.pkg.equals(grabbed);
                }

                public void nudge(int step) {
                    move(step);
                }

                public void drop() {
                    release();
                }

                public boolean below(int column) {
                    return stage != null && stage.down(column);
                }

                public void above(float x) {
                    if (owner != null) {
                        owner.up();
                        return;
                    }
                    View above = !home || board == null ? null : board.nearest(x);
                    if (above != null) above.requestFocus();
                    else host.pageTab().requestFocus();
                }

                public void moveTo(int next, int directionX, int directionY) {
                    feedback.moved(directionX, directionY);
                    feedback.step(next);
                    tiles.get(next).requestFocus();
                }
            };

    /**
     * What the Home widgets need from the launcher: sizes, colours, sounds, the hero line and app
     * details.
     */
    private final WidgetBoard.Host boardHost =
            new WidgetBoard.Host() {
                public float unit() {
                    return ui.unit;
                }

                public Frost frost() {
                    return ui.frost;
                }

                public boolean light() {
                    return host.light();
                }

                public boolean motion() {
                    return feedback.motion();
                }

                public void step(int index) {
                    feedback.step(index);
                }

                public void open() {
                    feedback.click();
                }

                public void hero(String key, String title, String detail) {
                    hero.widget(key, title, detail);
                }

                public View up() {
                    return host.tab(0);
                }

                public View down(float x) {
                    return nearestTile(x);
                }

                public void pageChanged(int direction) {
                    if (board != null) homePage = board.index;
                }

                public App app(String pkg) {
                    return repo.app(pkg);
                }

                public View art(String pkg) {
                    App a = repo.app(pkg);
                    return a == null ? null : new AppArt(activity, ui, repo, a);
                }

                public void launch(String pkg) {
                    App a = repo.app(pkg);
                    if (a != null) host.launch(a, null);
                    else
                        Toast.makeText(activity, "This app is not installed.", Toast.LENGTH_SHORT)
                                .show();
                }

                public void start(Intent intent) {
                    try {
                        activity.startActivity(intent, Motion.instant(activity));
                    } catch (RuntimeException e) {
                        Toast.makeText(
                                        activity,
                                        "This can't be opened on this TV.",
                                        Toast.LENGTH_SHORT)
                                .show();
                    }
                }

                public Prefs prefs() {
                    return prefs;
                }

                public Activity activity() {
                    return activity;
                }
            };
}
