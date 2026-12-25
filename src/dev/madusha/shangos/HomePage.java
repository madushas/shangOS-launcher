package dev.madusha.shangos;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * The Home page: the greeting, the widget board and Home's row of apps, with all apps on the panel
 * below ({@link AllApps}) when that is switched on. Remembers which widget page Home is on and
 * whether the panel was up, across the rebuilds of the page.
 */
final class HomePage implements AppGrid.Page, HomePageView {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Hero hero;
    private final Feedback feedback;
    private final Pages.Host host;
    private final Selection selection;
    private final Runnable openSearch;
    private final FolderPanel folderPanel;
    private final WidgetBoard.Host boardHost;
    private AppGrid grid;
    private AllApps stage;
    private WidgetBoard board;
    private FrameLayout heroView;
    private int widgetPage, stageLevel;

    HomePage(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Hero hero,
            Feedback feedback,
            Pages.Host host,
            Overlays overlays,
            Selection selection,
            NowPlayingSession session,
            Runnable openSearch) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.hero = hero;
        this.feedback = feedback;
        this.host = host;
        this.selection = selection;
        this.openSearch = openSearch;
        folderPanel = new FolderPanel(activity, ui, prefs, repo, feedback, host, overlays);
        boardHost =
                new BoardLink(
                        activity,
                        ui,
                        prefs,
                        repo,
                        hero,
                        feedback,
                        host,
                        session,
                        new BoardLink.Home() {
                            public View down(float x) {
                                return grid == null ? null : grid.nearestTile(x);
                            }

                            public void pageChanged() {
                                if (board != null) widgetPage = board.index;
                            }
                        });
    }

    // ---- building ----

    /** Adds Home to {@code content}. */
    @Override
    public void build(FrameLayout content) {
        boolean below = prefs.appsBelow();
        int rows = below ? 1 : Metrics.homeRows(prefs.homeLayoutRows());
        FrameLayout page = content;
        if (below) {
            stage =
                    new AllApps(
                            activity,
                            ui,
                            prefs,
                            repo,
                            feedback,
                            host,
                            host.light(),
                            stageLevel,
                            openSearch);
            page = stage.attach(content);
        }
        // Without widgets (or with two rows of apps, which have no room for them), the greeting
        // moves down to sit just above the favourites and the wallpaper stays open above it. With
        // widgets the board is the screen: no greeting and no backdrop, just the 4 x 2 grid and
        // the app dock under it (the widget-first spec).
        ArrayList<ArrayList<BoardPacker.Slot>> layout =
                rows == 1
                        ? WidgetBoard.slotPages(prefs, !InputsWidget.list(activity).isEmpty())
                        : new ArrayList<>();
        boolean widgets = !layout.isEmpty();
        if (widgets) {
            heroView = null;
        } else {
            float heroH = Metrics.homeHeroH(false);
            heroView = hero.build(true, heroH >= Metrics.heroSlotH() - .01f);
            if (!ui.oled() && hero.backdrop() != null)
                page.addView(hero.backdrop(), ui.pos(960, 220, 0, 72));
            page.addView(
                    heroView,
                    ui.pos(
                            960 - 2 * Metrics.side(),
                            heroH,
                            Metrics.side(),
                            Metrics.homeHeroY(rows, false, heroH)));
            if (below && Metrics.homeRowPad(1) >= 12)
                page.addView(
                        AllApps.shelf(ui, host.light()),
                        ui.pos(300, 16, Metrics.INSET + 4, Metrics.HOME_TILES_Y - 8));
        }
        if (widgets) {
            board = new WidgetBoard(activity, boardHost, layout, widgetPage);
            widgetPage = board.index;
            page.addView(board, ui.pos(WidgetBoard.W, WidgetBoard.H, 0, 0));
            board.setActive(host.started());
        }
        grid =
                new AppGrid(
                        activity,
                        ui,
                        prefs,
                        repo,
                        feedback,
                        host,
                        selection,
                        GridSpec.home(rows, widgets),
                        new HomeGridSource(prefs, repo, ui),
                        this);
        grid.build(page);
        if (below) stage.finish(grid, selection.pkg());
    }

    /** The page is about to be rebuilt: stop the tiles and remember what Home was showing. */
    @Override
    public void clear() {
        if (stage != null) {
            stageLevel = stage.level();
            stage.clear();
            stage = null;
        }
        host.wallpaper().stageOff();
        if (grid != null) grid.clear();
        if (board != null) {
            widgetPage = board.index;
            board.clear();
        }
        board = null;
    }

    /** Home pressed on Home: the next build shows Home, not the panel, on the first widget page. */
    @Override
    public void park() {
        stageLevel = 0;
        if (stage != null) stage.park();
        widgetPage = 0;
    }

    /** Forget the widgets, so the next build starts on their first page. */
    @Override
    public void resetWidgets() {
        board = null;
        widgetPage = 0;
    }

    /** See {@link AppGrid#rise}. */
    @Override
    public boolean rise() {
        return grid != null && grid.rise(heroView, board);
    }

    @Override
    public void entering(List<View> out) {
        if (grid != null) grid.entering(out);
    }

    // ---- focus and Back ----

    /** Focuses the selected app's tile, else the first one. */
    @Override
    public void focusFirst() {
        if (stage != null && stage.level() == 1) {
            stage.focus();
            return;
        }
        if (grid != null) grid.focusSelected();
    }

    /** The hero shows the selected app again: it may have been opened since it was last shown. */
    @Override
    public void refreshHero() {
        App app = grid == null ? null : grid.selectedApp();
        if (app != null) hero.select(app);
    }

    /** Home's first widget, or null when there are none. */
    @Override
    public View firstWidget() {
        return board != null ? board.first() : null;
    }

    /** Back: Home's widgets return to their first page. True if that was needed. */
    @Override
    public boolean rewindWidgets() {
        if (stage != null && stage.level() == 1) return false;
        if (board == null || board.index <= 0) return false;
        board.showPage(0);
        return true;
    }

    /** Back: the grid scrolls to its top, or the panel slides down. True if that was needed. */
    @Override
    public boolean rewindGrid() {
        if (stage != null && stage.level() == 1) return stage.back();
        return grid != null && grid.rewind();
    }

    @Override
    public boolean grabActive() {
        return (grid != null && grid.grabActive()) || (stage != null && stage.grabActive());
    }

    /** Back puts the tile down where it is. True if one was picked up. */
    @Override
    public boolean cancelGrab() {
        if (stage != null && stage.cancelGrab()) return true;
        return grid != null && grid.cancelGrab();
    }

    /** 1 while the panel below Home is up, else 0. */
    @Override
    public int level() {
        return stage != null ? stage.level() : 0;
    }

    /** The widget page Home is on (0 is the first, and when there are no widgets). */
    @Override
    public int widgetPage() {
        return board != null ? board.index : 0;
    }

    /** Pixels scrolled in the grid that Back would rewind: the panel's while it is up. */
    @Override
    public int gridScroll() {
        if (stage != null && stage.level() == 1) return stage.gridScroll();
        return grid != null ? grid.scrollY() : 0;
    }

    // ---- lifecycle ----

    /** The launcher is in front again: the widgets update. */
    @Override
    public void resume() {
        if (board != null) {
            board.setActive(true);
            board.refresh();
        }
    }

    @Override
    public void pause() {
        if (grid != null) grid.pause();
        if (stage != null) stage.pause();
        folderPanel.pause();
        if (board != null) board.setActive(false);
    }

    /** A permission was granted or refused: the widgets look again. */
    @Override
    public void refreshWidgets() {
        if (board != null) board.refresh();
    }

    // ---- AppGrid.Page: what Home does when focus moves in its row ----

    @Override
    public void selected(GridItem item) {
        if (stage != null) stage.hint(true);
        if (item.isFolder()) hero.showFolder(item.folder, item.members.size());
        else hero.select(item.app);
    }

    @Override
    public void blurred() {
        if (stage != null) stage.hint(false);
    }

    @Override
    public void openFolder(Folders.Folder folder) {
        folderPanel.open(folder);
    }

    @Override
    public void openFolder(String folderId) {
        Folders.Folder folder = Folders.find(Folders.parse(prefs.folders()), folderId);
        if (folder != null) folderPanel.open(folder);
    }

    @Override
    public boolean below(int column, float x) {
        return stage != null && stage.down(column);
    }

    @Override
    public void above(float x) {
        View above = board == null ? null : board.nearest(x);
        if (above != null) above.requestFocus();
        else if (!host.topBarHidden()) host.pageTab().requestFocus();
    }
}
