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

        /** The menu to open, move (if {@code move} is not null), hide or inspect the item. */
        void menu(GridItem item, Runnable move, String place, String folderId);
    }

    /** What the page around the grid does when focus moves in it. */
    interface Page {
        /** Focus arrived on {@code item} (its app is non-null, or it is a folder). */
        void selected(GridItem item);

        /** Focus left a tile (it may land on another one next). */
        void blurred();

        /** Down on the last row at screen x: true if something below takes the focus. */
        boolean below(int column, float x);

        /** Up from the first row, with the tile's centre at {@code x} (screen pixels). */
        void above(float x);

        /** OK on a folder tile: open its panel. */
        void openFolder(Folders.Folder folder);
    }

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Feedback feedback;
    private final Host host;
    private final Selection selection;
    private final GridSpec spec;
    private final GridSource source;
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
            GridSource source,
            Page page) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.feedback = feedback;
        this.host = host;
        this.selection = selection;
        this.spec = spec;
        this.source = source;
        this.page = page;
        grabs =
                new GrabController(
                        this,
                        new GrabController.Host() {
                            public void menu(GridItem item, Runnable move) {
                                host.menu(item, move, source.place(), source.folderId());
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
                        (key, overKey, after) -> source.moveOver(key, overKey, after));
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

    /** (Re)reads the items and shows them, or the message in their place, in the rows. */
    void refresh() {
        showSource(true, false);
    }

    /** Re-reads the items and updates the tiles in place (search); {@code resetScroll} starts at the top. */
    void update(boolean resetScroll) {
        showSource(false, resetScroll);
    }

    private void showSource(boolean rebuild, boolean resetScroll) {
        boolean light = host.light();
        ArrayList<GridItem> list = source.items();
        if (rebuild) rows.removeAllViews();
        int count = 0;
        if (!source.loaded()) {
            if (rows.getChildCount() == 0)
                rows.addView(
                        AppSkeleton.row(activity, ui, light, feedback.motion(), spec),
                        new LinearLayout.LayoutParams(-1, ui.px(spec.rowH())));
        } else if (list.isEmpty()) {
            if (rows.getChildCount() == 1 && rows.getChildAt(0) instanceof TextView)
                ((TextView) rows.getChildAt(0)).setText(source.emptyMessage());
            else {
                rows.removeAllViews();
                rows.addView(ui.text(source.emptyMessage(), 15, Theme.ink(light, 0xBB), "sans-serif"));
            }
        } else {
            count = spec.maxRows == Integer.MAX_VALUE ? list.size() : Math.min(spec.maxRows * spec.columns, list.size());
            if (rows.getChildCount() == 0 || rows.getChildAt(0) != tiles) {
                rows.removeAllViews();
                rows.addView(tiles, new LinearLayout.LayoutParams(-1, -2));
            }
        }
        if (rebuild) tiles.show(list, count);
        else tiles.update(list, count, resetScroll);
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

    /** The selected app, null when it is not in this grid or a folder is selected. */
    App selectedApp() {
        GridItem item = selectedItem();
        return item == null ? null : item.app;
    }

    private GridItem selectedItem() {
        int at = tiles.indexOf(selection.key);
        return at < 0 ? null : tiles.item(at);
    }

    int scrollY() {
        return scroll != null ? scroll.getScrollY() : 0;
    }

    /** Moves the grid window's top edge to design-unit {@code y} (Content first's compact hero). */
    void placeWindow(float y) {
        if (scroll == null) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) scroll.getLayoutParams();
        lp.topMargin = ui.px(y);
        scroll.setLayoutParams(lp);
    }

    boolean grabActive() {
        return grabs.active();
    }

    /** Back puts the tile down where it is. True if one was picked up. */
    boolean cancelGrab() {
        return grabs.cancel();
    }

    // ---- focus ----

    /** Focuses the selected item's tile (app or folder), else the first one. */
    void focusSelected() {
        int at = Math.max(0, tiles.indexOf(selection.key));
        AppTile tile = tiles.ensure(at);
        if (tile != null) tile.requestFocus();
    }

    /** Focuses the tile for {@code key} if present; false when it is gone. */
    boolean focusKey(String key) {
        int at = tiles.indexOf(key);
        AppTile tile = at < 0 ? null : tiles.ensure(at);
        return tile != null && tile.requestFocus();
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
    public int indexOf(String key) {
        return tiles.indexOf(key);
    }

    @Override
    public GridItem itemAt(int index) {
        return tiles.item(index);
    }

    @Override
    public int columns() {
        return spec.columns;
    }

    /** A sorted list of all apps cannot be rearranged by hand; Home and folders say for themselves. */
    @Override
    public boolean reorderable() {
        return source.reorderable() && KidPolicy.canOpenMenu(prefs.currentProfile());
    }

    @Override
    public void lift(String key, boolean on) {
        AppTile t = tiles.tileAt(tiles.indexOf(key));
        if (t != null) t.setGrabbed(on);
    }

    @Override
    public void move(int from, int to) {
        tiles.move(from, to);
    }

    @Override
    public void focus(String key) {
        AppTile t = tiles.ensure(tiles.indexOf(key));
        if (t != null) t.requestFocus();
    }

    @Override
    public void post(String key, Runnable r) {
        AppTile t = tiles.ensure(tiles.indexOf(key));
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
                    for (int i = 0; i < tiles.count(); i++) names.add(tiles.item(i).label);
                    return GridJump.nextWithInitial(names, from, initial);
                }

                public int pageRows() {
                    return spec.pageRows();
                }

                public void selected(GridItem item) {
                    selection.key = item.key;
                    litPackage = item.app == null ? null : item.app.pkg;
                    page.selected(item);
                    if (!spec.content) {
                        if (item.app != null) stageFor(item.app);
                        else host.wallpaper().stageOff();
                    }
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

                public void open(GridItem item, View origin) {
                    if (item.isFolder()) page.openFolder(item.folder);
                    else host.launch(item.app, origin);
                }

                public void menu(GridItem item) {
                    grabs.showMenu(item);
                }

                public void hold(GridItem item) {
                    grabs.hold(item);
                }

                public boolean grabbed(String key) {
                    return grabs.isGrabbed(key);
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
